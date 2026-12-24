package com.sss.gambling;

import java.util.List;
import java.util.ArrayList;
import java.util.Locale;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import static com.sss.gambling.GamblingNetwork.*;
import static com.sss.gambling.GamblingTheme.*;

final class RoundHistoryBar {
    private static final int GAP = 3;
    static final int HEIGHT = 16;
    private static final float HISTORY_EDGE_FADE = .125f;
    private List<Result> results = List.of();
    private int game = -1;
    private long changed;

    void accept(State previous, State next, long now) {
        if (previous == null || previous.played() == next.played() || next.history().isEmpty()) return;
        changed = now;
        game = -1;
    }

    Result draw(GuiGraphicsExtractor g, Font font, State state, int section, int left, int top, int width,
                int mx, int my, long now, boolean animate, int panelOpacity) {
        if (state == null || width < 18) return null;
        if (game != section) {
            game = section;
            results = state.history().stream().filter(result -> result.game() == section)
                    .filter(result -> result.game() != UPGRADER || result.detail() >= 2)
                    .filter(result -> result.game() != CRASH || result.detail() >= 0)
                    .toList();
        }
        if (results.isEmpty()) return null;
        int right = left + width;
        int newest = chipWidth(font, label(results.get(0)), section, width);
        boolean recentGame = !state.history().isEmpty() && state.history().get(0).game() == section;
        float offset = animate && recentGame ? (float) ((newest + GAP) * (1 - ease((now - changed) / 165.0))) : 0;
        float edge = right + offset;
        boolean overflow = false;
        Result hovered = null;
        g.enableScissor(left, top, right, top + HEIGHT);
        try {
            for (Result result : results) {
                if (edge <= left) {
                    overflow = true;
                    break;
                }
                String label = label(result);
                int chip = chipWidth(font, label, section, width);
                float x = edge - chip;
                edge = x - GAP;
                if (x < left) overflow = true;
                if (x >= right) continue;
                int inset = 0;
                if (section == CASES) {
                    int item = CasesRules.Outcome.decode(result.detail()).item();
                    GamblingShapes.outline(g, x, top, chip, HEIGHT, HEIGHT / 2f, CasesView.border(item), CasesView.surface(item));
                    g.pose().pushMatrix();
                    try {
                        g.pose().translate((float)(x + 4),(float)(top + 3));
                        g.pose().scale((float)(.625f),(float)(.625f));
                        CasesView.item(g, item, 0, 0);
                    } finally {
                        g.pose().popMatrix();
                    }
                    inset = 13;
                } else {
                    GamblingShapes.rect(g, x, top, chip, HEIGHT, HEIGHT / 2f, color(result));
                }
                String text = font.plainSubstrByWidth(label, chip - inset - 4);
                g.text(font,text,(int) (x + (chip + inset - font.width(text)) / 2f),top + 4,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(section == CASES ? CasesView.cardText() : textColor(result)),false);
                if (mx >= Math.max(left, x) && mx < Math.min(right, x + chip)
                        && my >= top && my < top + HEIGHT) hovered = result;
            }
            if (overflow) {
                float fade = Math.min(width * HISTORY_EDGE_FADE, Math.max(0, width - newest - GAP));
                int surface = palette().panel;
                g.pose().pushMatrix();
                try {
                    // Finish the item batches and cover their own model depth as well as that of the chips.
                    
                    g.nextStratum();
                    GamblingShapes.gradient(g, left, top - 1, fade, HEIGHT + 2, 0,
                            GamblingMesh.alpha(surface, panelOpacity), GamblingMesh.alpha(surface, 0), true);
                } finally {
                    g.pose().popMatrix();
                }
            }
        } finally {
            g.disableScissor();
        }
        return hovered;
    }

    private static int chipWidth(Font font, String label, int section, int available) {
        return Math.min(available, Math.max(21, font.width(label) + (section == CASES ? 20 : 8)));
    }

    private static String label(Result result) {
        return switch (result.game()) {
            case CRASH -> result.detail() < 0 ? "—" : multiple(result.detail() / 100.0);
            case ROULETTE -> Integer.toString(result.detail());
            case UPGRADER -> result.detail() < 2 ? "—"
                    : String.format(Locale.ROOT, "%.2f%%", (result.detail() - 2) / 10_000.0);
            case MINES -> minesLabel(result);
            case CASES -> CasesView.multiplier(CasesRules.Outcome.decode(result.detail()).multiplier());
            case SLOTS -> multiple(result.detail() / 100.0);
            default -> multiple((double) result.payout() / result.wager());
        };
    }

    static String minesLabel(Result result) {
        double value = result.minesMultiplier();
        return Double.isNaN(value) ? "—" : multiple(value);
    }

    private static String multiple(double value) {
        return String.format(Locale.ROOT, "%.2f×", value);
    }

    private static int color(Result r) {
        var theme = palette();
        return r.outcome() > 0 ? theme.winSurface() : r.outcome() < 0 ? theme.lossSurface() : theme.raised();
    }

    private static int textColor(Result r) {
        var theme = palette();
        return r.outcome() > 0 ? theme.winChipText() : r.outcome() < 0 ? theme.lossChipText() : theme.raisedText();
    }

    record Tooltip(List<Component> lines, int numberBadgeRow) {}

    static List<Component> tooltip(Result r) {
        return tooltip(r, false).lines();
    }

    static Tooltip tooltip(Result r, boolean inlineNumberBadge) {
        boolean badge = inlineNumberBadge && r.game() == ROULETTE && r.detail() >= 0 && r.detail() <= 36;
        int badgeRow = -1;
        String outcome = r.outcome() > 0 ? "success" : r.outcome() == 0 ? "round.even" : "loss";
        Component detail = switch (r.game()) {
            case ROULETTE -> badge ? Component.literal(t("round.number", "").getString().stripTrailing())
                    : t("round.number", label(r));
            case UPGRADER -> r.detail() < 2 ? t("round.unknown") : t("chance", label(r));
            default -> t("round.multiplier", label(r));
        };
        List<Component> lines = new ArrayList<>();
        lines.add(t("round.wager", GamblingScreen.format(r.wager())));
        if (r.game() == ROULETTE) lines.add(t("round.choice", GamblingScreen.rouletteChoiceName(r.rouletteChoice())));
        if (r.game() == CRASH) {
            lines.add(t("round.cashout_multiplier", r.crashCashout() ? label(r) : "—"));
            lines.add(t("round.final_crash_multiplier", r.finalCrash() < 0 ? "—" : multiple(r.finalCrash() / 100.0)));
        } else {
            lines.add(t("round.result", t(outcome)));
            if (badge) badgeRow = lines.size();
            lines.add(detail);
        }
        if (r.game() == ROULETTE) lines.add(t("round.multiplier", multiple((double) r.payout() / r.wager())));
        lines.add(t("round.paid", GamblingScreen.format(r.payout())));
        lines.add(t("net", GamblingScreen.signed(java.math.BigInteger.valueOf(r.payout() - r.wager()))));
        if (r.game() == CRASH && r.completedAt() > 0) lines.add(Component.literal(roundDate(r.completedAt())));
        return new Tooltip(List.copyOf(lines), badgeRow);
    }

    static String roundDate(long completedAt) {
        return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
                .withLocale(GamblingClient.locale()).withZone(ZoneId.systemDefault())
                .format(Instant.ofEpochMilli(completedAt));
    }

    private static Component t(String key, Object... args) {
        return Component.translatable("gambling." + key, args);
    }
}

