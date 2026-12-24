package com.sss.gambling;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import static com.sss.gambling.GamblingTheme.*;

final class PlinkoView {
    static final int CORAL = 0xffe17e72;
    private static final int[] CENTER = {0xff0f82be, 0xff16a85e, 0xffbb4699, 0xffdd671d};
    private static final int[] EDGE = {0xffa4edff, 0xffb6ffba, 0xffffbce6, 0xffffdb6d};
    private static final String[] DIFFICULTY = {"low", "medium", "high", "expert"};
    private record Drop(UUID id, long start, long stake, int rows, int difficulty, int[] paths, int[] units) {}
    record Layout(float center, float top, float dx, float dy, int bottom, int rows) {
        float pegX(int row, int slot) { return center + (slot - row / 2f) * dx; }
        float pegY(int row) { return top + dy * row; }
        float cellX(int slot) { return pegX(rows, slot); }
    }

    private CompoundTag state = new CompoundTag();
    private final List<Drop> drops = new ArrayList<>();
    private final long[] landed = new long[PlinkoRules.MAX_ROWS + 1];
    private final long[] displayed = new long[PlinkoRules.MAX_ROWS + 1];
    private final long[] bounced = new long[(PlinkoRules.MAX_ROWS * (PlinkoRules.MAX_ROWS + 1)) / 2];
    private UUID newest;
    private final Set<UUID> observed = new HashSet<>();
    private CompoundTag summary;
    private long newestAt, lastSound, acceptedAt, difficultyAt, burstAt;
    private int burstLevel, lastDifficulty, nextBigWin;
    private SimpleSoundInstance sound;
    private final Hover cellHover = new Hover(), barHover = new Hover();
    private UUID distributionRound;
    private Distribution resultDistribution;

    private static final class Hover {
        private int index = -1;
        private long updated;
        private float opacity;

        void update(int next, long now) {
            if (next >= 0 && next != index) {
                index = next;
                opacity = 0;
                updated = now;
            }
            float step = Math.min(1, Math.max(0, now - updated) / 140f);
            opacity = next < 0 ? Math.max(0, opacity - step) : Math.min(1, opacity + step);
            updated = now;
        }

        void reset() { index = -1; opacity = 0; }
    }

    private static float rowScale(GuiGraphicsExtractor g, int room, int widest) {
        var pose = g.pose();
        double pixelsPerUnit = Minecraft.getInstance().getWindow().getGuiScale() * Math.hypot(pose.m00(), pose.m01());
        return labelScale(room, widest, pixelsPerUnit);
    }

    static float labelScale(int room, int widest, double pixelsPerUnit) {
        double fit = Math.min(1, (double) Math.max(1, room) / Math.max(1, widest));
        if (fit == 1 || pixelsPerUnit <= 0) return (float) fit;
        double wholePixels = Math.floor(fit * pixelsPerUnit);
        return (float) (wholePixels >= 1 ? wholePixels / pixelsPerUnit : fit);
    }

    private static void rowLabel(GuiGraphicsExtractor g, Font font, String text, float center, int top, float scale, int ink) {
        g.pose().pushMatrix();
        try {
            g.pose().translate((float)(center - font.width(text) * scale / 2),(float)(top));
            g.pose().scale((float)(scale),(float)(scale));
            g.text(font, text, 0, 0,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(ink), false);
        } finally {
            g.pose().popMatrix();
        }
    }

    static GamblingCards.Box tipBounds(GamblingCards.Box bounds, int x, int anchorTop, int anchorBottom, int w, int h) {
        int left = Math.max(bounds.x() + 2, Math.min(x - w / 2, bounds.x() + bounds.w() - w - 2));
        int top = anchorTop - h - 5;
        if (top < bounds.y() + 2) top = Math.min(anchorBottom + 5, bounds.y() + bounds.h() - h - 2);
        return new GamblingCards.Box(left, Math.max(bounds.y() + 2, top), w, h);
    }

    private static void anchoredTip(GuiGraphicsExtractor g, Font font, GamblingCards.Box bounds, GamblingCards.Box anchor,
                                    float opacity, Component... lines) {
        if (opacity < .025f || bounds.w() < 18) return;
        var p = palette();
        int widest = Arrays.stream(lines).mapToInt(font::width).max().orElse(0);
        int h = lines.length * 11 + 6, w = Math.min(bounds.w() - 4, widest + 12);
        if (bounds.h() < h + 4) return;
        double targetX = anchor.x() + anchor.w() / 2.0;
        if (targetX < bounds.x() || targetX > bounds.x() + bounds.w()
                || anchor.y() < bounds.y() || anchor.y() + anchor.h() > bounds.y() + bounds.h()) return;
        var box = tipBounds(bounds, (int) Math.round(targetX), anchor.y(), anchor.y() + anchor.h(), w, h);
        boolean above = box.y() + box.h() <= anchor.y();
        int baseY = above ? box.y() + box.h() - 1 : box.y() + 1;
        int tipY = above ? anchor.y() : anchor.y() + anchor.h();
        double baseX = Math.max(box.x() + 8, Math.min(targetX, box.x() + box.w() - 8));
        int alpha = Math.round(255 * opacity);
        int fill = GamblingMesh.alpha(p.tooltip(), alpha), edge = GamblingMesh.alpha(p.tooltipBorder(), alpha);
        GamblingShapes.outline(g, box.x(), box.y(), w, h, 5, edge, fill);
        if (above ? tipY > baseY : tipY < baseY) {
            GamblingMesh.draw(g, mesh -> {
                var tip = new GamblingMesh.Point(targetX, tipY);
                mesh.triangle(new GamblingMesh.Point(baseX - 5, baseY), new GamblingMesh.Point(baseX + 5, baseY), tip, edge);
                mesh.triangle(new GamblingMesh.Point(baseX - 3.5, baseY), new GamblingMesh.Point(baseX + 3.5, baseY),
                        new GamblingMesh.Point(targetX, tipY + (above ? -1 : 1)), fill);
            });
        }
        for (int i = 0; i < lines.length; i++) {
            int ink = i == lines.length - 1 ? p.winText() : p.secondaryText();
            GamblingCards.text(g, font, lines[i], box.center(), box.y() + 4 + i * 11, w - 10, 1,
                    GamblingMesh.alpha(ink, alpha));
        }
    }

    static Component t(String key, Object... args) { return Component.translatable("gambling.plinko." + key, args); }
    static Component difficulty(int difficulty) { return t(DIFFICULTY[difficulty]); }
    static int tone(int difficulty, int rows, int slot) {
        float distance = Math.abs(slot - rows * .5f) / (rows * .5f);
        return mix(CENTER[difficulty], EDGE[difficulty], distance * distance);
    }

    static int cellFill(int difficulty, int rows, int slot, float impact) {
        return mix(tone(difficulty, rows, slot), 0xff101519, .61f - impact * .05f);
    }

    static String label(int units) {
        return units >= 10_000 ? BigDecimal.valueOf(units, 4).setScale(1, RoundingMode.HALF_UP)
                .stripTrailingZeros().toPlainString() + "K" : BigDecimal.valueOf(units, 1).stripTrailingZeros().toPlainString();
    }

    static String ratio(long payout, long cost) {
        return (cost == 0 ? BigDecimal.ZERO : BigDecimal.valueOf(payout).divide(BigDecimal.valueOf(cost), 2, RoundingMode.HALF_UP))
                .stripTrailingZeros().toPlainString() + "×";
    }

    void accept(CompoundTag snapshot, long now, boolean shown) {
        var history = PlinkoState.history(snapshot);
        long serverTime = snapshot.getLongOr("serverTime",0L);
        state = snapshot;
        if (shown) {
            for (var tag : PlinkoState.active(snapshot)) {
                CompoundTag round = (CompoundTag) tag;
                UUID id = com.sss.cryptoeconomy.PortNbt.uuid(round,"id");
                if (!observed.add(id)) continue;
                long age = Math.max(0, serverTime - round.getLongOr("started",0L));
                drops.add(new Drop(id, now - age, round.getLongOr("stake",0L), round.getIntOr("rows",0),
                        round.getIntOr("difficulty",0), com.sss.cryptoeconomy.PortNbt.intArray(round,"paths"), com.sss.cryptoeconomy.PortNbt.intArray(round,"multipliers")));
                acceptedAt = Math.max(acceptedAt, now - age);
            }
        }
        if (history.isEmpty()) return;
        var last = history.getCompoundOrEmpty(0);
        UUID id = com.sss.cryptoeconomy.PortNbt.uuid(last,"id");
        boolean justFinished = shown && (observed.remove(id) || newest != null && !newest.equals(id));
        if (PlinkoState.active(snapshot).isEmpty()) observed.clear();
        if (justFinished && !id.equals(newest)) {
            newestAt = now;
            if (PlinkoState.mass(last)) summary = last;
            burstLevel = PlinkoState.mass(last) ? PlinkoRules.intensity(last.getLongOr("payout",0L), last.getLongOr("cost",0L))
                : PlinkoRules.intensity(com.sss.cryptoeconomy.PortNbt.intArray(last,"multipliers")[0], 10);
            if (burstLevel != 0) {
                burstAt = now;
                nextBigWin = burstLevel;
            }
        }
        newest = id;
    }

    int takeBigWin() {
        int intensity = nextBigWin;
        nextBigWin = 0;
        return intensity;
    }
    boolean canDrop(long now) {
        var active = PlinkoState.active(state);
        return (active.isEmpty() || !PlinkoState.mass(active.getCompoundOrEmpty(0)))
                && active.size() < PlinkoRules.SINGLE_LIMIT && now - acceptedAt >= PlinkoRules.INTERVAL_MS;
    }
    boolean active() { return !PlinkoState.active(state).isEmpty(); }
    boolean busy(long now) { return active() || !drops.isEmpty() || now - acceptedAt < PlinkoRules.INTERVAL_MS; }
    CompoundTag lock() { return active() ? PlinkoState.active(state).getCompoundOrEmpty(0) : null; }
    CompoundTag summary() { return summary; }
    void closeSummary() { summary = null; barHover.reset(); }
    void history(UUID id) { barHover.reset(); summary = PlinkoState.find(PlinkoState.history(state), id); }
    void leave() { drops.clear(); observed.clear(); cellHover.reset(); closeSummary(); }
    void changeDifficulty(int last, long now) { lastDifficulty = last; difficultyAt = now; cellHover.reset(); }

    void drawDifficulty(GuiGraphicsExtractor g, Font font, GamblingCards.Box box, int value, long now) {
        var p = palette();
        float t = (float) Math.min(1, Math.max(0, (now - difficultyAt) / 160.0));
        int a = tone(lastDifficulty, 8, 1), b = tone(value, 8, 1);
        int color = mix(a, b, t);
        GamblingShapes.outline(g, box.x(), box.y(), box.w(), box.h(), 5,
                mix(p.border, color, .42f), mix(p.card, color, .15f));
        if (t < 1) GamblingCards.text(g, font, difficulty(lastDifficulty), box.center(), box.y() + 5 - (int) (t * 3),
                box.w() - 3, 1, GamblingMesh.alpha(p.text, (int) (255 * (1 - t))));
        GamblingCards.text(g, font, difficulty(value), box.center(), box.y() + 5 + (int) ((1 - t) * 3),
                box.w() - 3, 1, GamblingMesh.alpha(p.text, (int) (255 * t)));
    }

    private static Layout layout(GamblingCards.Box field, int rows) {
        float dx = (field.w() - 12f) / (rows + 1), dy = (field.h() - 36f) / rows;
        return new Layout(field.center(), field.y() + 13, dx, dy, field.y() + field.h() - 19, rows);
    }

    private static void circle(GuiGraphicsExtractor g, float x, float y, float radius, int color) {
        GamblingShapes.rect(g, x - radius, y - radius, 2 * radius, 2 * radius, radius, color);
    }

    private static void circle(GamblingMesh mesh, float x, float y, float radius, int color) {
        mesh.arc(x, y, 0, radius, 0, 1, .32, 10, angle -> color);
    }

    static float[] ball(Layout board, int path, int rows, double elapsed, int seed) {
        double total = Math.max(0, Math.min(1, elapsed / PlinkoRules.duration(rows))) * (rows + 1);
        int row = Math.min(rows, (int) total);
        double t = Math.min(1, total - row);
        int prior = row == 0 ? 0 : Integer.bitCount(path & ((1 << (row - 1)) - 1));
        float dx = board.dx(), dy = board.dy();
        if (row == 0) {
            float spread = (((seed >>> 3) & 31) - 15) / 110f;
            return new float[]{board.center() + dx * spread * (float) (1 - t), board.top() - dy * (float) (.67 * (1 - t * t))};
        }
        float x = board.pegX(row - 1, prior), y = board.pegY(row - 1);
        boolean right = ((path >> (row - 1)) & 1) != 0;
        double drift = t + .18 * Math.sin(Math.PI * t);
        float finalY = row == rows ? board.bottom() - 1 : y + dy;
        double arc = .10 + ((seed ^ path ^ row * 73) & 7) * .014;
        float fall = (float) (t * t - arc * Math.sin(Math.PI * t));
        return new float[]{x + dx * (right ? .5f : -.5f) * (float) drift, y + (finalY - y) * fall};
    }

    void draw(GuiGraphicsExtractor g, Font font, GamblingCards.Box field, GamblingCards.Box tooltipBounds, int rows, int difficulty, long stake,
              int mx, int my, long now) {
        var p = palette();
        var board = layout(field, rows);
        var quality = GamblingConfig.CASES_QUALITY.get();
        boolean effects = quality != GamblingConfig.CasesQuality.LOW;
        float burst = burstLevel == 0 ? 0 : Math.max(0, 1 - (now - burstAt) / 2300f);
        if (effects && burst > 0) {
            int color = burstLevel == 3 ? tone((int) (now / 180 % 4), rows, 0) : tone(difficulty, rows, 0);
            GamblingShapes.softGlow(g, field.x(), field.y(), field.w(), field.h(), 7, color,
                    2 + burstLevel * 2, Math.min(4, burstLevel + 1), (.3f + burstLevel * .35f) * burst);
        }
        GamblingShapes.outline(g, field.x(), field.y(), field.w(), field.h(), 7, p.border, p.inset());
        for (int i = drops.size() - 1; i >= 0; i--) {
            Drop drop = drops.get(i);
            if (drop.rows() != rows || drop.difficulty() != difficulty) continue;
            long time = now - drop.start();
            long previous = (lastFrame == 0 ? now - 1 : lastFrame) - drop.start();
            for (int j = 0; j < drop.paths().length; j++) {
                long age = time - j * PlinkoRules.STAGGER_MS;
                long before = previous - j * PlinkoRules.STAGGER_MS;
                int duration = PlinkoRules.duration(rows);
                if (age >= duration && before < duration) {
                    int slot = PlinkoRules.slot(drop.paths()[j]);
                    long paid = PlinkoRules.payout(drop.stake(), drop.units()[j]);
                    displayed[slot] = now - landed[slot] > 420 ? paid : Math.min(Long.MAX_VALUE - paid, displayed[slot]) + paid;
                    landed[slot] = now;
                    sound(now);
                }
                if (age >= 0 && age < duration && effects) {
                    int step = (int) (age * (rows + 1) / duration);
                    if (step > 0 && step != (int) (before * (rows + 1) / duration)) {
                        int row = step - 1, peg = Integer.bitCount(drop.paths()[j] & ((1 << row) - 1));
                        bounced[row * (row + 1) / 2 + peg] = now;
                    }
                }
            }
            if (time >= PlinkoRules.duration(rows) + (drop.paths().length - 1) * PlinkoRules.STAGGER_MS) drops.remove(i);
        }
        lastFrame = now;
        int ballColor = tone(difficulty, rows, 0);
        float radius = Math.max(.85f, Math.min(3.2f, Math.min(board.dx(), board.dy()) * .24f));
        int tileWidth = Math.max(1, (int) board.dx() - 1);
        var labels = new String[rows + 1];
        for (int slot = 0; slot <= rows; slot++) labels[slot] = label(PlinkoRules.units(rows, difficulty, slot));
        float labelSize = rowScale(g, Math.max(1, tileWidth - 2), Arrays.stream(labels).mapToInt(font::width).max().orElse(1));
        int hovered = -1;
        g.enableScissor(field.x() + 2, field.y() + 2, field.x() + field.w() - 2, field.y() + field.h() - 2);
        try {
            GamblingMesh.draw(g, mesh -> {
                for (int row = 0; row < rows; row++) for (int peg = 0; peg <= row; peg++) {
                    float x = board.pegX(row, peg), y = board.pegY(row);
                    float pulse = effects ? Math.max(0, 1 - (now - bounced[row * (row + 1) / 2 + peg]) / 330f) : 0;
                    if (pulse > 0) {
                        circle(mesh, x, y, radius + 1, GamblingMesh.alpha(ballColor, (int) (82 * pulse)));
                        if (quality == GamblingConfig.CasesQuality.HIGH) {
                            float travel = (1 - pulse) * radius * 2.4f;
                            float contactY = y - radius * .67f;
                            int spark = GamblingMesh.alpha(ballColor, (int) (145 * pulse));
                            circle(mesh, x - travel, contactY - travel * .72f, radius * .45f, spark);
                            circle(mesh, x + travel, contactY - travel * .72f, radius * .45f, spark);
                        }
                    }
                    circle(mesh, x, y, radius * .67f, mix(p.secondaryText(), ballColor, pulse * .55f));
                }
                for (Drop drop : drops) {
                    if (drop.rows() != rows || drop.difficulty() != difficulty) continue;
                    for (int j = 0; j < drop.paths().length; j++) {
                        long age = now - drop.start() - j * PlinkoRules.STAGGER_MS;
                        if (age < 0 || age >= PlinkoRules.duration(rows)) continue;
                        int seed = drop.id().hashCode() + j * 523;
                        if (effects && age > 28) {
                            float[] trail = ball(board, drop.paths()[j], rows, age - 28, seed);
                            circle(mesh, trail[0], trail[1] - radius, radius * .8f, GamblingMesh.alpha(ballColor, 58));
                        }
                        float[] position = ball(board, drop.paths()[j], rows, age, seed);
                        float ballX = position[0], ballY = position[1] - radius;
                        if (effects) CasesEffects.particle(mesh, new GamblingMesh.Point(ballX, ballY),
                                radius, radius * (quality == GamblingConfig.CasesQuality.HIGH ? .85f : .45f), ballColor, 86);
                        circle(mesh, ballX, ballY, radius * 1.07f, ballColor);
                        circle(mesh, ballX, ballY - radius * .25f, radius * .36f, 0xfffaf2df);
                    }
                }
            });
            for (int i = 0; i <= rows; i++) {
                int color = tone(difficulty, rows, i);
                float impact = Math.max(0, 1 - (now - landed[i]) / 550f);
                int tileX = Math.round(board.cellX(i) - tileWidth / 2f);
                int tileY = board.bottom() + Math.round(2 * impact);
                if (effects && impact > 0) GamblingShapes.softGlow(g, tileX, tileY, tileWidth, 13, 3, color, 2, 2, impact);
                int fill = cellFill(difficulty, rows, i, impact);
                GamblingShapes.rect(g, tileX, tileY, tileWidth, 13, 3, fill);
                rowLabel(g, font, labels[i], tileX + tileWidth / 2f, tileY + Math.round((13 - 8 * labelSize) / 2),
                        labelSize, 0xffffffff);
                if (impact > 0 && (i % 2 == 0 || displayed[i] < 1000 && (!active() || !PlinkoState.mass(PlinkoState.active(state).getCompoundOrEmpty(0))))) {
                    String net = UsdtAmounts.exact(displayed[i]);
                    GamblingCards.text(g, font, Component.literal(net), tileX + tileWidth / 2, tileY - 5 - (int) (13 * (1 - impact)),
                            tileWidth, .74f, GamblingMesh.alpha(p.winText(), (int) (impact * 255)));
                }
                // Keep the hit box and tooltip anchor stable during the landing bounce.
                if (mx >= tileX && mx < tileX + tileWidth && my >= board.bottom() && my < board.bottom() + 15) hovered = i;
            }
        } finally { g.disableScissor(); }
        cellHover.update(stake > 0 ? hovered : -1, now);
        int slot = cellHover.index;
        if (slot >= 0 && slot <= rows) {
            int units = PlinkoRules.units(rows, difficulty, slot);
            BigInteger payout = BigInteger.valueOf(stake).multiply(BigInteger.valueOf(units)).divide(BigInteger.TEN);
            var anchor = new GamblingCards.Box(Math.round(board.cellX(slot) - tileWidth / 2f), board.bottom(), tileWidth, 13);
            anchoredTip(g, font, tooltipBounds, anchor, cellHover.opacity,
                    t("ball_payout"), Component.literal(UsdtAmounts.exact(payout) + " USDT"));
        }
    }
    private long lastFrame;

    private void sound(long now) {
        int volume = GamblingConfig.RESULT_VOLUME.get();
        if (now - lastSound < 90 || volume <= 0 || !GamblingConfig.RESULT_SOUNDS.get()) return;
        var manager = Minecraft.getInstance().getSoundManager();
        if (sound != null) manager.stop(sound);
        sound = SimpleSoundInstance.forUI(GamblingSounds.LOTTERY_MULTIPLIER.get(), 1, volume / 100f * .48f);
        manager.play(sound);
        lastSound = now;
    }

    void recent(GuiGraphicsExtractor g, Font font, GamblingCards.Box box, long now) {
        var p = palette();
        g.enableScissor(box.x(), box.y(), box.x() + box.w(), box.y() + box.h());
        try {
            var history = PlinkoState.history(state);
            int overflow = (int) (16 * Math.max(0, 1 - (now - newestAt) / 185f));
            int count = Math.min(history.size(), box.h() / 16 + 2);
            String[] labels = new String[count];
            for (int i = 0; i < count; i++) {
                var round = history.getCompoundOrEmpty(i);
                labels[i] = PlinkoState.mass(round) ? ratio(round.getLongOr("payout",0L), round.getLongOr("cost",0L))
                        : ratio(com.sss.cryptoeconomy.PortNbt.intArray(round,"multipliers")[0], 10);
            }
            float labelSize = rowScale(g, box.w() - 3, Arrays.stream(labels).mapToInt(font::width).max().orElse(1));
            for (int i = 0; i < count; i++) {
                var round = history.getCompoundOrEmpty(i);
                long payout = round.getLongOr("payout",0L), cost = round.getLongOr("cost",0L);
                int y = box.y() + i * 16 - overflow;
                int background = payout > cost ? p.winSurface() : payout < cost ? p.lossSurface() : p.card;
                int color = payout > cost ? p.winChipText() : payout < cost ? p.lossChipText() : p.text;
                GamblingShapes.rect(g, box.x(), y, box.w(), 14, 5, background);
                rowLabel(g, font, labels[i], box.x() + box.w() / 2f, y + Math.round((14 - 8 * labelSize) / 2), labelSize, color);
            }
            
            GamblingShapes.gradient(g, box.x(), box.y() + box.h() - 18, box.w(), 18, 0,
                    GamblingMesh.alpha(p.panel, 0), p.panel, false);
        } finally { g.disableScissor(); }
    }

    // The preview has no payout tiles: fit an equilateral peg lattice, including ball entry and exit,
    // instead of stretching the live board independently to the width and height of the banner.
    static Layout previewLayout(GamblingCards.Box field, int rows) {
        float rise = .8660254f, lead = .67f;
        float dx = Math.min(Math.max(1f, field.w() - 8f) / rows,
                Math.max(1f, field.h() - 8f) / ((rows + lead) * rise));
        float dy = dx * rise;
        float entryY = field.y() + (field.h() - (rows + lead) * dy) / 2;
        float top = entryY + lead * dy;
        return new Layout(field.x() + field.w() / 2f, top, dx, dy, Math.round(top + rows * dy) + 1, rows);
    }

    static void demo(GuiGraphicsExtractor g, GamblingCards.Box box, long now, int difficulty) {
        int rows = 8;
        var board = previewLayout(box, rows);
        var p = palette();
        GamblingShapes.outline(g, box.x(), box.y(), box.w(), box.h(), 6, p.border, p.inset());
        for (int i = 0; i < rows; i++) for (int j = 0; j <= i; j++)
            circle(g, board.pegX(i, j), board.pegY(i), .9f, p.secondaryText());
        long serial = now / 500;
        for (int j = 0; j < 5; j++) {
            long age = now % 500 + j * 500;
            if (age >= PlinkoRules.duration(rows)) continue;
            int path = (int) ((serial - j) * 193) & 255;
            float[] position = ball(board, path, rows, age, (int) serial);
            circle(g, position[0], position[1], 1.65f, tone(difficulty, rows, 0));
        }
    }

    record Distribution(int[] hits, long[] paidBySlot) {
        static Distribution from(CompoundTag round) {
            int rows = round.getIntOr("rows",0);
            int[] hits = new int[rows + 1];
            long[] paidBySlot = new long[rows + 1];
            int[] paths = com.sss.cryptoeconomy.PortNbt.intArray(round,"paths"), units = com.sss.cryptoeconomy.PortNbt.intArray(round,"multipliers");
            long stake = round.getLongOr("stake",0L);
            // Saved paths, stake and multipliers reproduce the server's rounding for each ball.
            for (int i = 0; i < paths.length; i++) {
                int slot = PlinkoRules.slot(paths[i]);
                hits[slot]++;
                paidBySlot[slot] += PlinkoRules.payout(stake, units[i]);
            }
            return new Distribution(hits, paidBySlot);
        }
    }
    void distribution(GuiGraphicsExtractor g, Font font, GamblingCards.Box box, GamblingCards.Box tooltipBounds,
                      CompoundTag round, int mx, int my, long now) {
        int rows = round.getIntOr("rows",0), difficulty = round.getIntOr("difficulty",0);
        UUID id = com.sss.cryptoeconomy.PortNbt.uuid(round,"id");
        if (!id.equals(distributionRound)) {
            distributionRound = id;
            resultDistribution = Distribution.from(round);
            barHover.reset();
        }
        int[] hits = resultDistribution.hits();
        int peak = Arrays.stream(hits).max().orElse(1);
        int bottom = box.y() + box.h() - 11;
        int narrowest = Math.max(1, box.w() / hits.length - 1);
        int widest = Arrays.stream(hits).mapToObj(Integer::toString).mapToInt(font::width).max().orElse(1);
        float labelSize = rowScale(g, narrowest, widest);
        int hovered = -1;
        var bars = new GamblingCards.Box[hits.length];
        for (int i = 0; i < hits.length; i++) {
            int x = box.x() + i * box.w() / hits.length;
            int w = Math.max(1, box.x() + (i + 1) * box.w() / hits.length - x - 1);
            int bar = (box.h() - 22) * hits[i] / Math.max(1, peak);
            bars[i] = new GamblingCards.Box(x, bottom - bar, w, bar);
            if (mx >= x && mx < x + w && my >= bottom - bar && my < bottom + 11) hovered = i;
        }
        barHover.update(hovered, now);
        var p = palette();
        for (int i = 0; i < bars.length; i++) {
            var bar = bars[i];
            int color = tone(difficulty, rows, i);
            float hover = i == barHover.index ? barHover.opacity : 0;
            if (bar.h() > 0) {
                if (hover > .025f) GamblingShapes.softGlow(g, bar.x(), bar.y(), bar.w(), bar.h(), 2, color, 3, 2, hover);
                GamblingShapes.rect(g, bar.x(), bar.y(), bar.w(), bar.h(), 2, mix(color, 0xffffffff, .26f * hover));
            }
            rowLabel(g, font, Integer.toString(hits[i]), bar.x() + bar.w() / 2f, bottom + 2, labelSize, p.text);
        }
        int slot = barHover.index;
        if (slot >= 0 && barHover.opacity >= .025f) {
            int units = PlinkoRules.units(rows, difficulty, slot);
            // Both the history dialog and the live result panel use this chart.
            // Finish their text batches before compositing an opaque tooltip in front.
            
            g.pose().pushMatrix();
            try {
                g.nextStratum();
                anchoredTip(g, font, tooltipBounds, bars[slot], 1f, Component.literal(ratio(units, 10)),
                        t("ball_count", hits[slot]), Component.literal(UsdtAmounts.exact(resultDistribution.paidBySlot()[slot]) + " USDT"));
                
            } finally {
                g.pose().popMatrix();
            }
        }
    }
}