package com.sss.gambling;

import com.mojang.blaze3d.systems.RenderSystem;
import java.math.BigInteger;
import java.util.Locale;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static com.sss.gambling.GamblingTheme.*;
import static com.sss.gambling.CasesRules.*;

final class CasesView {
    private static final int REEL_START = 12, LANDING = REEL_START + 32;
    private static final int RESULT_FADE_MS = 340, COUNTUP_MS = 780, RESULT_EXIT_MS = 250;
    private static final int RESULT_HEIGHT = 136, FINANCIAL_DIVIDER = 106;
    private static final ItemStack[] ITEMS = {
            Items.COPPER_INGOT.getDefaultInstance(), Items.IRON_INGOT.getDefaultInstance(),
            Items.GOLD_INGOT.getDefaultInstance(), Items.DIAMOND.getDefaultInstance(), Items.EMERALD.getDefaultInstance(),
            Items.NETHERITE_INGOT.getDefaultInstance(), Items.NETHER_STAR.getDefaultInstance()
    };
    private static final String[] RARITIES = {"common", "uncommon", "rare", "epic", "mythic", "legendary", "divine", "supreme"};
    private static final int[] ACCENTS = {0xFFE69A63, 0xFFDDE5EF, 0xFFFFD447, 0xFF42E5FF, 0xFF49F59A, 0xFFD1A0FF, 0xFFF2DFC5, 0xFFFFF1DC};
    private static final int[] DARK = {0xFF38291F, 0xFF343A43, 0xFF42371D, 0xFF193A4C, 0xFF193E2E, 0xFF39294E, 0xFF3D352C, 0xFF483F35};
    private static final int[] LIGHT = {0xFFF9E8DB, 0xFFE5EAF0, 0xFFFAEFD2, 0xFFD9EDF3, 0xFFDBF0E3, 0xFFEFE4F9, 0xFFF5EBDD, 0xFFFFF4E4};
    private static final int[] LIGHT_RARITY = {0xFF874523, 0xFF49576B, 0xFF785400, 0xFF176582, 0xFF166B45, 0xFF6D3E99, 0xFF785936, 0xFF654C37};
    private static final String[][] LABELS = Difficulty.ALL.stream()
            .map(d -> d.drops.stream().map(drop -> multiplier(drop.multiplier())).toArray(String[]::new))
            .toArray(String[][]::new);
    private final int[] reel = new int[LANDING + REEL_START + 1];
    private Difficulty reelDifficulty;
    private Outcome landing;
    private String landingLabel;
    private double startOffset, landingOffset;
    private long started = -1;
    private int spinSoundCard = -1;
    private int spinDuration = SpinAnimation.NORMAL_MS;
    private GamblingNetwork.Result visibleResult;
    private long visibleAge, particleAge, visibleSince = -1;
    private boolean suppressBurst;
    private ExitResult exiting;

    private record ExitResult(GamblingNetwork.Result result, long age, long particleAge) {}

    private record ResultLayout(float center, int top, int width, int height) {
        float scale() { return Math.min(1.30f, height / (float) RESULT_HEIGHT); }
        float origin(float zoom) { return top + (height - RESULT_HEIGHT * scale() * zoom) / 2; }
        float divider(float zoom) { return origin(zoom) + FINANCIAL_DIVIDER * scale() * zoom; }
        float dividerSpan() { return Math.min(width / scale(), 295); }
    }

    static final class LandingMotion {
        private LandingMotion() {}

        static double fraction(UUID id) {
            // Local decoration only: the server's item and payout have already been selected.
            long bits=id.getMostSignificantBits() ^ Long.rotateLeft(id.getLeastSignificantBits(), 31);
            bits=(bits ^ (bits >>> 30))*0xBF58476D1CE4E5B9L;
            bits=(bits ^ (bits >>> 27))*0x94D049BB133111EBL;
            double signed=((bits ^ (bits >>> 31)) >>> 11)*0x1.0p-52-1;
            double distance=Math.abs(signed);
            // Mostly toward the center, with about one in five stops along the near-edge band.
            double spread=distance<.80 ? .76*Math.pow(distance/.80,1.35) : .85+.15*(distance-.80)/.20;
            return Math.copySign(spread,signed);
        }

        static double position(int start,int destination,double from,double to,int cardWidth,int pitch,double elapsed,int duration) {
            // The six-pixel margin excludes the rounded corners, and is based on the visible card, not the pitch.
            double safeRadius=Math.max(0,cardWidth*.5-6)/Math.max(1,pitch);
            double a=start+from*safeRadius, b=destination+to*safeRadius;
            if(elapsed<=0)return a;
            if(elapsed>=1)return b;
            return a+(b-a)*progress(elapsed,duration);
        }

        static double progress(double elapsed,int duration) {
            return SpinAnimation.reelProgress(elapsed, duration);
        }

        static float cardCenter(float pointer,int index,double position,int pitch) {
            return (float)(pointer+(index-position)*pitch);
        }
    }

    record PointerLayout(int trackHeight, float cardCenter, float markerY) {
        private static final float GLOW_REACH = 10, FRAME_GAP = 2, CARD_GAP = 2;
        private static final float MAX_POP = 1.5f;

        static float cardScale(float phase,float pulse,float peak) {
            // The adjustment blends pulse toward one without ever exceeding it.
            return 1 + peak * (pulse + .18f * phase * (1 - pulse));
        }

        static PointerLayout at(int trackY,int cardHeight,int panelHeight) {
            // Reserve room for the entire glow below the biggest winning card, even in compact mode.
            int markerLane = (int) Math.ceil(2 * GLOW_REACH + FRAME_GAP + CARD_GAP + 2);
            int trackHeight = (int) Math.ceil(cardHeight * MAX_POP)
                    + Math.max(markerLane, Math.min(28, panelHeight / 8));
            float markerY = trackY + trackHeight - GLOW_REACH - FRAME_GAP;
            float cardLimit = markerY - GLOW_REACH - CARD_GAP - cardHeight * MAX_POP / 2;
            float cardCenter = Math.min(trackY + trackHeight / 2f + 1, cardLimit);
            return new PointerLayout(trackHeight, cardCenter, markerY);
        }

        float leaderStart(int cardHeight,float scale) {
            return cardCenter + cardHeight * scale / 2 + 1;
        }

        float leaderEnd() {
            return markerY - 5;
        }
    }

    void show(GamblingNetwork.Result result) {
        leave();
        suppressBurst = true;
        started = -1;
        landing = result == null ? null : Outcome.decode(result.detail());
        startOffset = 0;
        landingOffset = landing == null ? 0 : LandingMotion.fraction(result.id());
        if (landing == null) return;
        landingLabel = multiplier(landing.multiplier());
        fill(landing.difficulty(), 0);
        reel[LANDING] = landing.item();
    }

    void start(GamblingNetwork.Result result, long now, int duration) {
        exiting = visibleResult == null || visibleResult.id().equals(result.id())
                ? null : new ExitResult(visibleResult, visibleAge, particleAge);
        visibleResult = null;
        visibleSince = -1;
        suppressBurst = false;
        var outcome = Outcome.decode(result.detail());
        int preserved = 0;
        startOffset = 0;
        if (reelDifficulty == outcome.difficulty()) {
            // Carry the previous viewport, including its fractional offset, into the next spin.
            if (landing != null) {
                System.arraycopy(reel, LANDING - REEL_START, reel, 0, REEL_START * 2 + 1);
                startOffset = landingOffset;
            }
            preserved = REEL_START * 2 + 1;
        }
        fill(outcome.difficulty(), preserved);
        landing = outcome;
        landingOffset = LandingMotion.fraction(result.id());
        landingLabel = multiplier(outcome.multiplier());
        reel[LANDING] = outcome.item();
        spinSoundCard = REEL_START;
        spinDuration = duration;
        started = now;
    }

    boolean locked(long now) { return started >= 0 && now - started < spinDuration; }

    void leave() {
        if (visibleResult != null) suppressBurst = true;
        visibleResult = null;
        visibleSince = -1;
        exiting = null;
        spinSoundCard = -1;
    }

    private void fill(Difficulty difficulty, int from) {
        reelDifficulty = difficulty;
        var rng = ThreadLocalRandom.current();
        for (int i = from; i < reel.length; i++) reel[i] = difficulty.pick(rng);
    }

    boolean draw(GuiGraphics g, Font font, int x, int y, int w, int h, Difficulty selected,
                 GamblingNetwork.Result result, long now, boolean expanded) {
        insetPanel(g, x, y, w, h, palette().background);
        if (landing == null && reelDifficulty != selected) fill(selected, 0);
        if (reelDifficulty == null || w < 60 || h < 90) return false;
        long elapsed = started < 0 ? COUNTUP_MS + RESULT_FADE_MS
                : Math.max(0, now - started - spinDuration);
        double progress = started < 0 ? 1 : Math.max(0, Math.min(1, (now - started) / (double) spinDuration));
        int pitch = Math.max(33, Math.min(expanded ? 112 : 70, (w - 12) / 5));
        int cardW = pitch * 4 / 5 - 2;
        double position = landing == null ? REEL_START : LandingMotion.position(
                REEL_START, LANDING, startOffset, landingOffset, cardW, pitch, progress, spinDuration);
        int centerCard = (int) Math.round(position);
        boolean crossed = started >= 0 && progress < 1 && spinSoundCard >= 0
                && centerCard > spinSoundCard && centerCard < LANDING;
        spinSoundCard = centerCard;
        int maxHeight = expanded ? Math.max(60, Math.min(102, Math.round(cardW * 1.38f))) : 60;
        int cardH = Math.min(maxHeight, Math.max(24, Math.round((h - 88) * .33f)));
        int trackX = x + 5, trackY = y + 7, trackW = w - 10;
        var pointerLayout = PointerLayout.at(trackY, cardH, h);
        int trackH = pointerLayout.trackHeight(), trackBottom = trackY + trackH;
        float center = x + w / 2f, middle = pointerLayout.cardCenter();
        float pointerY = pointerLayout.markerY();
        float winningCenter = LandingMotion.cardCenter(center, LANDING, position, pitch);
        boolean settled = landing != null && progress == 1;
        float scale = 1, focus = 0;
        if (settled) {
            int tier = landing.item();
            float t = started < 0 ? 1 : Math.min(1, elapsed / (float) POP_MS);
            float pulse = (float) Math.sin(Math.PI * t);
            float peak = tier >= DIVINE ? .50f : tier == 5 ? .20f : .10f;
            scale = PointerLayout.cardScale(t, pulse, peak);
            focus = .24f + pulse * .76f;
        }
        int first = Math.max(0, (int) Math.floor(position - w / (2.0 * pitch)) - 1);
        int last = Math.min(reel.length - 1, (int) Math.ceil(position + w / (2.0 * pitch)) + 1);
        CasesEffects.track(g, trackX, trackY, trackW, trackH);
        float leaderStart = pointerLayout.leaderStart(cardH, scale);
        GamblingShapes.rect(g, center - .5f, leaderStart, 1,
                pointerLayout.leaderEnd() - leaderStart, .20f, palette().text);
        g.enableScissor(trackX + 4, trackY + 2, trackX + trackW - 4, trackBottom - 2);
        try {
            if (settled) card(g, font, winningCenter, middle, cardW, cardH, LANDING, scale, focus, true, now);
            for (int i = first; i <= last; i++) {
                if (!settled || i != LANDING) {
                    card(g, font, LandingMotion.cardCenter(center, i, position, pitch), middle, cardW, cardH, i, 1, 0, false, now);
                }
            }
            if (settled) card(g, font, winningCenter, middle, cardW, cardH, LANDING, scale, focus, false, now);
            g.enableScissor(trackX + 4, trackY + 6, trackX + trackW - 4, trackBottom - 6);
            try {
                CasesEffects.fadeEdges(g, trackX, trackY, trackW, trackH);
            } finally {
                g.disableScissor();
            }
        } finally {
            g.disableScissor();
        }
        int resultTop = trackBottom + 2;
        var layout = new ResultLayout(center, resultTop, w - 18, y + h - resultTop - 5);
        if (exiting != null && now - started >= RESULT_EXIT_MS) exiting = null;
        if (layout.height <= 0) {
            pointer(g, center, pointerY, locked(now) ? reelDifficulty : selected);
            return crossed;
        }
        if (result != null && settled) {
            visibleResult = result;
            visibleAge = elapsed;
            if (visibleSince < 0) visibleSince = now;
            int item = landing.item();
            particleAge = item >= DIVINE ? now - visibleSince : suppressBurst ? -1 : elapsed;
            frameParticles(g, font, layout, trackX, trackBottom, trackW, item, particleAge, particleAge, 1, 1);
            pointer(g, center, pointerY, selected);
            drawResult(g, font, layout, result, elapsed, 0, 1, 1, false);
        } else {
            long exitAge = now - started;
            if (exiting != null) {
                float fade = exitProgress(exitAge);
                float zoom = 1 - .15f * fade;
                int item = Outcome.decode(exiting.result.detail()).item();
                if (exiting.particleAge >= 0) {
                    frameParticles(g, font, layout, trackX, trackBottom, trackW, item,
                            exiting.particleAge + exitAge, exiting.particleAge, 1 - fade, zoom);
                }
                drawResult(g, font, layout, exiting.result, exiting.age, exitAge, 1 - fade, zoom, true);
            }
            pointer(g, center, pointerY, locked(now) ? reelDifficulty : selected);
        }
        return crossed;
    }

    private static float exitProgress(long elapsed) {
        float t = Math.max(0, Math.min(1, elapsed / (float) RESULT_EXIT_MS));
        return t * t * (3 - 2 * t);
    }

    private static void frameParticles(GuiGraphics g, Font font, ResultLayout layout, int trackX,
                                       int trackBottom, int trackWidth, int item, long age, long emitUntil,
                                       float fade, float zoom) {
        float divider = layout.divider(zoom);
        if (item < 4 || age < 0 || fade <= 0 || divider <= trackBottom + 6) return;
        float textWidth = Math.max(font.width(itemName(item)), font.width(rarity(item))) * .60f;
        g.enableScissor(trackX, trackBottom - 4, trackX + trackWidth, (int) Math.ceil(divider));
        try {
            float resultScale = layout.scale() * zoom;
            CasesEffects.frameParticles(g, layout.center, trackBottom, layout.dividerSpan() * resultScale,
                    layout.origin(zoom), resultScale, divider, textWidth, item, age, emitUntil, fade);
        } finally {
            g.disableScissor();
        }
    }

    private void card(GuiGraphics g, Font font, float x, float y, int w, int h, int index,
                      float scale, float flash, boolean glowOnly, long now) {
        int item = reel[index];
        String label = landing != null && index == LANDING ? landingLabel : LABELS[reelDifficulty.ordinal()][item];
        g.pose().pushPose();
        try {
            g.pose().translate(x, y, 0);
            g.pose().scale(scale, scale, 1);
            float left = -w / 2f, top = -h / 2f;
            if (glowOnly || flash == 0) CasesEffects.cardGlow(g, left, top, w, h, item, flash);
            if (glowOnly) return;
            int edge = flash == 0 ? border(item) : CasesEffects.selectedBorder(item, border(item), flash);
            GamblingShapes.outline(g, left, top, w, h, 5, edge, surface(item));
            CasesEffects.shine(g, left, top, w, h, item, flash, now);
            float labelScale = Math.min(1.35f, 1 + Math.max(0, h - 55) / 110f);
            int caption = (int) Math.ceil(font.lineHeight * labelScale) + 5;
            float iconSize = GamblingVisualLayout.caseIconSize(w, h, caption);
            if (iconSize > 0) scaledItem(g, item, 0, top + 2 + (h - caption - 2) / 2f, iconSize / 16, 1);
            centered(g, font, label, 0, top + h - caption + 1, w - 8, labelScale, cardText());
        } finally {
            g.pose().popPose();
        }
    }

    private static void pointer(GuiGraphics g, float x, float y, Difficulty difficulty) {
        var theme = palette();
        int sides = switch (difficulty) { case EASY -> 3; case MEDIUM -> 4; case HARD -> 6; };
        GamblingShapes.glow(g, x - 5, y - 5, 10, 10, 5, theme.accent,
                (theme.flat() ? .38f : .63f) * CasesEffects.qualityGlow());
        double radius = 6, ratio = 1 / Math.cos(Math.PI / sides);
        double inner = radius - 1.28 * ratio, outer = radius + .46 * ratio;
        GamblingMesh.draw(g, mesh -> {
            var center = new GamblingMesh.Point(x, y);
            double start = -Math.PI / 2;
            int clear = GamblingMesh.alpha(theme.text, 0);
            for (int i = 0; i < sides; i++) {
                double a = start + i * Math.PI * 2 / sides;
                double b = start + (i + 1) * Math.PI * 2 / sides;
                var aa = vertex(center, a, radius);
                var bb = vertex(center, b, radius);
                var ia = vertex(center, a, inner);
                var ib = vertex(center, b, inner);
                mesh.quad(aa, theme.text, bb, theme.text, vertex(center, b, outer), clear, vertex(center, a, outer), clear);
                mesh.quad(aa, theme.text, bb, theme.text, ib, theme.text, ia, theme.text);
                var fa = vertex(center, a, inner - .45 * ratio);
                var fb = vertex(center, b, inner - .45 * ratio);
                mesh.quad(ia, theme.text, ib, theme.text, fb, theme.accent, fa, theme.accent);
                mesh.triangle(center, fa, fb, theme.accent);
            }
        });
    }

    private static GamblingMesh.Point vertex(GamblingMesh.Point center, double angle, double radius) {
        return new GamblingMesh.Point(center.x() + Math.cos(angle) * radius, center.y() + Math.sin(angle) * radius);
    }

    private static void drawResult(GuiGraphics g, Font font, ResultLayout layout,
                                   GamblingNetwork.Result result, long elapsed, long exitAge,
                                   float fade, float zoom, boolean exact) {
        var outcome = Outcome.decode(result.detail());
        var theme = palette();
        float circle = reveal(elapsed, 0), icon = reveal(elapsed, 40);
        float description = reveal(elapsed, 80), money = reveal(elapsed, 125);
        if (circle * fade <= .02f) return;
        int item = outcome.item();
        long net = result.payout() - result.wager();
        float scale = layout.scale();
        g.pose().pushPose();
        try {
            g.pose().translate(layout.center, layout.origin(zoom), 0);
            g.pose().scale(scale * zoom, scale * zoom, 1);
            double seconds = (elapsed + exitAge) / 1000.0;
            float radius = 24 * (.78f + .22f * circle) + (float) Math.sin(seconds * 2.3) * .55f;
            CasesEffects.medal(g, item, 34, radius, seconds, circle * fade);
            if (icon * fade > .02f) scaledItem(g, item, 0, 34, 2.2f * (.82f + .18f * icon), icon * fade);
            float width = layout.width / scale;
            description *= fade;
            if (description > .02f) {
                centered(g, font, itemName(item).getString(), 0, 69, width, 1.15f, faded(theme.text, description));
                centered(g, font, rarity(item).getString(), 0, 81, width, 1, faded(rarityText(item), description));
                centered(g, font, multiplier(outcome.multiplier()), 0, 92, width, 1.45f, faded(theme.text, description));
            }
            float opacity = money * fade;
            if (opacity > .02f) {
                int ink = net > 0 ? theme.winText() : net < 0 ? theme.loss() : theme.secondaryText();
                long payoutCount = exact ? result.payout() : animatedAmount(result.payout(), elapsed - 125);
                long netCount = exact ? net : animatedAmount(net, elapsed - 125);
                String payoutText = GamblingScreen.format(payoutCount) + " USDT";
                String netText = GamblingScreen.signed(BigInteger.valueOf(netCount)) + " USDT";
                String payoutLabel = t("cases.payout_label").getString();
                String netLabel = t("stats.label.net").getString();
                float moneyScale = 1.04f + .16f * money;
                float span = layout.dividerSpan(), column = span / 2 - 7;
                boolean stacked = column < Math.max(font.width(GamblingScreen.format(result.payout()) + " USDT"),
                        font.width(GamblingScreen.signed(BigInteger.valueOf(net)) + " USDT"));
                GamblingShapes.rect(g, -span / 2, FINANCIAL_DIVIDER, span, 1, .2f, faded(theme.border, opacity));
                if (net >= 0) {
                    GamblingShapes.glow(g, -span / 2, 110, span, 24, 6, ink, .12f * opacity * CasesEffects.qualityGlow());
                }
                int labelInk = faded(theme.secondaryText(), opacity);
                if (stacked) {
                    centered(g, font, payoutLabel + " · " + payoutText, 0, 110, width, moneyScale, faded(theme.text, opacity));
                    centered(g, font, netLabel + " · " + netText, 0, 123, width, moneyScale, faded(ink, opacity));
                } else {
                    centered(g, font, payoutLabel, -span / 4, 111, column, 1, labelInk);
                    centered(g, font, netLabel, span / 4, 111, column, 1, labelInk);
                    centered(g, font, payoutText, -span / 4, 122, column, moneyScale, faded(theme.text, opacity));
                    centered(g, font, netText, span / 4, 122, column, moneyScale, faded(ink, opacity));
                }
            }
        } finally {
            g.pose().popPose();
        }
    }

    private static void drawResultAmount(GuiGraphics g, Font font, int x, int width, String label, String value,
                                         int ink, float opacity) {
        var p = palette();
        GamblingShapes.outline(g, x, 109, width, 27, 6, faded(mix(p.border, ink, .31f), opacity),
                faded(mix(p.panel, ink, .10f), opacity));
        int midpoint = x + width / 2;
        centered(g, font, label, midpoint, 113, width - 8, .91f, faded(p.secondaryText(), opacity));
        centered(g, font, value, midpoint, 124, width - 8, 1.13f, faded(ink, opacity));
    }

    private static float reveal(long elapsed, int delay) {
        return (float) ease((elapsed - delay) / (double) (RESULT_FADE_MS - delay));
    }

    static long animatedAmount(long target, long elapsed) {
        if (elapsed >= COUNTUP_MS) return target;
        long steps = (long) (10_000 * ease(elapsed / (double) COUNTUP_MS));
        // Split the multiplication so even a value near Long.MAX_VALUE stays in range.
        return (target / 10_000) * steps + (target % 10_000) * steps / 10_000;
    }

    private static int faded(int color, float visibility) {
        return GamblingMesh.alpha(color, Math.round(255 * visibility));
    }

    private Difficulty previewDifficulty = Difficulty.EASY;
    private final float[] dropHover = new float[ITEM_COUNT];
    private long dropsFrame;

    void openDrops(Difficulty difficulty) {
        previewDifficulty = difficulty;
        java.util.Arrays.fill(dropHover, 0);
        dropsFrame = 0;
    }

    private static GamblingCards.Box dropBounds(int width, int height) {
        int w = Math.min(544, width - 18), h = Math.min(258, height - 16);
        return new GamblingCards.Box((width - w) / 2, (height - h) / 2, w, h);
    }

    private static GamblingCards.Box dropClose(GamblingCards.Box b) {
        return new GamblingCards.Box(b.x() + b.w() - 23, b.y() + 5, 17, 16);
    }

    private static GamblingCards.Box difficultyTab(GamblingCards.Box b, int i) {
        return GamblingCards.cell(new GamblingCards.Box(b.x() + 8, b.y() + 25, b.w() - 16, 18), 3, 1, 4, i);
    }

    boolean clickDrops(double mx, double my, int width, int height) {
        var b = dropBounds(width, height);
        if (dropClose(b).contains(mx, my)) return true;
        for (int i = 0; i < Difficulty.ALL.size(); i++) {
            if (difficultyTab(b, i).contains(mx, my)) previewDifficulty = Difficulty.ALL.get(i);
        }
        return false;
    }

    CasesTooltip drawDrops(GuiGraphics g, Font font, int width, int height, int mx, int my, long now) {
        var theme = palette();
        var b = dropBounds(width, height);
        float dt = dropsFrame == 0 ? 1 : (float) -Math.expm1(-(now - dropsFrame) / 85d);
        dropsFrame = now;
        int hovered = -1;
        g.fill(0, 0, width, height, 0xA0000000);
        GamblingShapes.outline(g, b.x(), b.y(), b.w(), b.h(), GamblingShapes.PANEL, theme.dialogBorder(), theme.panel);
        GamblingCards.text(g, font, t("cases.drops"), b.center(), b.y() + 8, b.w() - 51, 1.12f, theme.text);
        var close = dropClose(b);
        GamblingCards.buttonFace(g, font, close, Component.literal("×"), theme.accent, true, close.contains(mx, my) ? 1 : 0);
        for (int i = 0; i < Difficulty.ALL.size(); i++) {
            Difficulty option = Difficulty.ALL.get(i);
            var button = difficultyTab(b, i);
            float hover = button.contains(mx, my) ? 1f : 0f;
            int color = option == previewDifficulty ? theme.accent : theme.border;
            GamblingCards.buttonFace(g, font, button, t(option.key()), color, true, hover);
        }
        var grid = new GamblingCards.Box(b.x() + 8, b.y() + 49, b.w() - 16, b.h() - 57);
        boolean effects = GamblingConfig.CASES_QUALITY.get() != GamblingConfig.CasesQuality.LOW;
        for (int i = 0; i < ITEM_COUNT; i++) {
            var c = GamblingCards.cell(grid, 4, 2, 7, i);
            if (c.contains(mx, my)) hovered = i;
            dropHover[i] += ((hovered == i ? 1 : 0) - dropHover[i]) * dt;
            float hover = dropHover[i];
            int inset = 2;
            var panel = new GamblingCards.Box(c.x() + inset, c.y() + inset, c.w() - inset * 2, c.h() - inset * 2);
            g.enableScissor(c.x(), c.y(), c.x() + c.w(), c.y() + c.h());
            g.pose().pushPose();
            try {
                float zoom = 1 + Math.min(.045f, 4f / Math.max(panel.w(), panel.h())) * hover;
                g.pose().translate(panel.center(), panel.y() + panel.h() / 2f, 0);
                g.pose().scale(zoom, zoom, 1);
                g.pose().translate(-panel.center(), -panel.y() - panel.h() / 2f, 0);
                drawDropCard(g, font, panel, i, effects, hover, now);
            } finally {
                g.pose().popPose();
                g.disableScissor();
            }
        }
        if (hovered < 0) return null;
        return new CasesTooltip(hovered, List.of(t("cases.difficulty_label", t(previewDifficulty.key())),
            t("round.multiplier", multiplier(previewDifficulty.drops.get(hovered).multiplier()))));
    }

    private void drawDropCard(GuiGraphics g, Font font, GamblingCards.Box b, int tier, boolean effects, float hover, long now) {
        var p = palette();
        int tone = border(tier);
        if (effects && tier >= 3) {
            float pulse = tier >= 4 ? .5f + .5f * (float) Math.sin(now / 580d + tier) : .5f;
            GamblingShapes.softGlow(g, b.x(), b.y(), b.w(), b.h(), 7, tone,
                tier == SUPREME ? 4 : 2.8f, tier == SUPREME ? 4 : 2, .30f + .33f * pulse + .40f * hover);
        }
        GamblingShapes.outline(g, b.x(), b.y(), b.w(), b.h(), 7, mix(tone, p.text, .15f * hover),
            mix(surface(tier), p.panel, .22f - .16f * hover));
        if (effects && tier >= 5) GamblingCards.sweep(g, b, 7, now / 4200d + tier * .16,
            tier == SUPREME ? 0xffffe7a0 : rarityText(tier), hover, 15, tier >= DIVINE ? 1 : .65f);
        if (effects && tier >= DIVINE && GamblingConfig.CASES_QUALITY.get() == GamblingConfig.CasesQuality.HIGH) {
            int budget = tier == SUPREME ? 9 : 5;
            GamblingMesh.draw(g, mesh -> {
                for (int i = 0; i < budget; i++) {
                    double time = now / 2500d + i * .23;
                    double age = time - Math.floor(time);
                    float px = b.x() + (float)(.11 + .78 * ((i * .38197) % 1)) * b.w();
                    float py = b.y() + b.h() * (.44f - (float) age * .28f);
                    CasesEffects.particle(mesh, new GamblingMesh.Point(px, py), .75, 1.65,
                        tier == SUPREME ? 0xffffde86 : tone, (int) (120 * Math.sin(age * Math.PI)));
                }
            });
        }
        int pillHeight = Math.min(17, Math.max(12, b.h() / 5));
        int bottom = b.y() + b.h() - pillHeight - 4;
        int title = bottom - 22;
        int itemRoom = Math.max(12, title - b.y() - 4);
        int size = Math.min(45, Math.min(b.w() - 14, itemRoom - 2));
        scaledItem(g, tier, b.center(), b.y() + (itemRoom + 1) / 2f, size / 16f, 1);
        g.flush();
        GamblingCards.text(g, font, itemName(tier), b.center(), title + 1, b.w() - 8, 1.02f, cardText());
        GamblingCards.text(g, font, rarity(tier), b.center(), title + 11, b.w() - 8, .91f, rarityText(tier));
        var pill = new GamblingCards.Box(b.x() + 5, bottom, b.w() - 10, pillHeight);
        GamblingCards.buttonFace(g, font, pill, Component.literal(multiplier(previewDifficulty.drops.get(tier).multiplier())),
            tone, true, 0);
    }

    private static void fitted(GuiGraphics g, Font font, String text, int x, int y, int width, int ink) {
        int textWidth = font.width(text);
        if (width <= 0 || textWidth <= 0) return;
        float scale = Math.min(1, width / (float) textWidth);
        g.pose().pushPose();
        try {
            g.pose().translate(x, y, 0);
            g.pose().scale(scale, scale, 1);
            drawText(g, font, text, 0, 0, ink);
        } finally {
            g.pose().popPose();
        }
    }

    private static void centered(GuiGraphics g, Font font, String text, float x, float y,
                                 float width, float preferredScale, int ink) {
        int textWidth = font.width(text);
        if (textWidth <= 0 || width <= 0) return;
        float scale = Math.min(preferredScale, width / textWidth);
        g.pose().pushPose();
        try {
            g.pose().translate(x - textWidth * scale / 2, y, 0);
            g.pose().scale(scale, scale, 1);
            drawText(g, font, text, 0, 0, ink);
        } finally {
            g.pose().popPose();
        }
    }

    private static void scaledItem(GuiGraphics g, int tier, float x, float y, float scale, float visibility) {
        g.pose().pushPose();
        float[] shaderColor = RenderSystem.getShaderColor();
        float red = shaderColor[0], green = shaderColor[1], blue = shaderColor[2], opacity = shaderColor[3];
        try {
            g.pose().translate(x, y, 0);
            g.pose().scale(scale, scale, 1);
            if (visibility < 1) {
                g.flush();
                RenderSystem.setShaderColor(red, green, blue, opacity * visibility);
            }
            item(g, tier, -8, -8);
            if (visibility < 1) g.flush();
        } finally {
            if (visibility < 1) RenderSystem.setShaderColor(red, green, blue, opacity);
            g.pose().popPose();
        }
    }

    static int accent(int item) { return ACCENTS[item]; }
    static int surface(int item) { return (palette().flat() ? LIGHT : DARK)[item]; }
    static int border(int item) {
        if (!palette().flat()) return ACCENTS[item];
        if (item == SUPREME) return 0xFF9B8168;
        return item == DIVINE ? 0xFFA98C68 : mix(ACCENTS[item], DARK[item], .5f);
    }
    static int rarityText(int item) { return (palette().flat() ? LIGHT_RARITY : ACCENTS)[item]; }
    static int cardText() { return palette().flat() ? palette().text : 0xFFF6F4FC; }
    static void item(GuiGraphics g, int tier, int x, int y) {
        if (tier != SUPREME) {
            g.renderFakeItem(ITEMS[tier], x, y);
            return;
        }
        star(g, x + 8, y + 4.2f);
        star(g, x + 3.9f, y + 11);
        star(g, x + 12.1f, y + 11);
    }

    private static void star(GuiGraphics g, float x, float y) {
        g.pose().pushPose();
        try {
            g.pose().translate(x, y, 0);
            g.pose().scale(.48f, .48f, 1);
            g.renderFakeItem(ITEMS[DIVINE], -8, -8);
        } finally {
            g.pose().popPose();
        }
    }

    static Component itemName(int tier) {
        return tier == SUPREME ? t("cases.triple_nether_star") : ITEMS[tier].getHoverName();
    }
    static Component rarity(int tier) { return t("cases.rarity." + RARITIES[tier]); }
    static String multiplier(int value) { return String.format(Locale.ROOT, "%.2f×", value / 100.0); }
    static Component t(String key, Object... args) { return Component.translatable("gambling." + key, args); }
}
