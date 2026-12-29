package com.sss.gambling;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import static com.sss.gambling.GamblingNetwork.*;
import static com.sss.gambling.GamblingTheme.*;
import static com.sss.gambling.GamblingScreenText.percent;
import static com.sss.gambling.GamblingScreenText.t;

/** Renders the shared game statistics from a snapshot. Never mutates the snapshot. */
final class GamblingStatisticsGrid {
    private final Consumer<List<FormattedCharSequence>> tooltip;

    GamblingStatisticsGrid(Consumer<List<FormattedCharSequence>> tooltip) {
        this.tooltip = tooltip;
    }

    private record StatCard(Component label, String icon, String value, BigInteger emc, boolean signed, int color) {
        StatCard(Component label, String icon, String value, int color) {
            this(label, icon, value, null, false, color);
        }

        StatCard(Component label, String icon, BigInteger amount, boolean signed, int color) {
            this(label, icon, (signed && amount.signum() > 0 ? "+" : "") + UsdtAmounts.exact(amount) + " USDT", amount, signed, color);
        }
    }

    void draw(GuiGraphicsExtractor g, Font font, State visible, int statsFilter, int screenWidth,
              int x, int y, int width, int mx, int my, int screenHeight) {
        boolean cases = statsFilter == CASES;
        int columns = width >= (cases ? 292 : 320) ? 3 : 2;
        int rows = ((cases ? 9 : 6) + columns - 1) / columns;
        boolean partial = visible.gameTotals().get(statsFilter).partial();
        int cardHeight = cases ? 38 : Math.min(54, (screenHeight - 133 - (partial ? 13 : 0)) / rows);
        draw(g, font, visible, statsFilter, screenWidth, x, y, width, mx, my, columns, cardHeight);
    }

    void draw(GuiGraphicsExtractor g, Font font, State visible, int statsFilter, int screenWidth,
              int x, int y, int room, int mx, int my, int columns, int cardHeight) {
        Totals stats = visible.gameTotals().get(statsFilter);
        BigInteger turnover = new BigInteger(stats.turnover()), paid = new BigInteger(stats.paid()), net = new BigInteger(stats.net());
        double wins = stats.rounds() == 0 ? 0 : (double) stats.wins() / stats.rounds();
        var p = palette();
        int netColor = net.signum() > 0 ? p.winText() : net.signum() < 0 ? p.loss() : p.text;
        var cards = new ArrayList<>(List.of(
                new StatCard(t("stats.label.turnover"), "↔", turnover, false, p.accent),
                new StatCard(t("stats.label.paid"), "↓", paid, false, p.accent),
                new StatCard(t("stats.label.net"), "±", net, true, netColor),
                new StatCard(t("stats.label.rounds"), "#", EmcFormatter.exact(stats.rounds()), p.text),
                new StatCard(t("stats.label.wins"), "+", EmcFormatter.exact(stats.wins()), p.winText()),
                new StatCard(t("stats.label.rate"), "%", statsFilter == PLINKO && stats.rounds() == 0 ? "—" : percent(wins), p.winText())));
        if (statsFilter == CASES) {
            var cases = visible.casesStats();
            cards.add(new StatCard(t("cases.stats.opened"), "#", EmcFormatter.exact(Math.max(stats.rounds(), cases.rounds())), p.text));
            cards.add(new StatCard(t("cases.stats.best"), "×", cases.rounds() == 0 ? "—" : CasesView.multiplier(cases.best()), p.accent));
            cards.add(new StatCard(t("cases.stats.biggest"), "↓", BigInteger.valueOf(cases.biggestPayout()), false, p.accent));
        }
        if (statsFilter == PLINKO) {
            var plinkoStats = visible.plinko().getCompoundOrEmpty("stats");
            cards.add(new StatCard(PlinkoView.t("balls"), "#", EmcFormatter.exact(plinkoStats.getLongOr("balls",0L)), p.text));
            cards.add(new StatCard(PlinkoView.t("single"), "•", EmcFormatter.exact(plinkoStats.getLongOr("single",0L)), p.text));
            cards.add(new StatCard(PlinkoView.t("mass_rounds"), "+", EmcFormatter.exact(plinkoStats.getLongOr("mass",0L)), p.text));
            cards.add(new StatCard(PlinkoView.t("best_ball"), "×", plinkoStats.getIntOr("bestBall",0) == 0 ? "—"
                    : PlinkoView.ratio(plinkoStats.getIntOr("bestBall",0), 10), p.accent));
            cards.add(new StatCard(PlinkoView.t("best_mass"), "×", plinkoStats.getLongOr("bestCost",0L) == 0 ? "—"
                    : PlinkoView.ratio(plinkoStats.getLongOr("bestPaid",0L), plinkoStats.getLongOr("bestCost",0L)), p.accent));
            cards.add(new StatCard(PlinkoView.t("maximum_paid"), "↓", BigInteger.valueOf(plinkoStats.getLongOr("max",0L)), false, p.accent));
        }
        int gap = 6;
        for (int i = 0; i < cards.size(); i++) {
            var box = GamblingCards.rowCell(x, y + i / columns * (cardHeight + gap), room, cardHeight, columns, gap, i % columns);
            drawStatCard(g, font, screenWidth, box, cards.get(i), mx, my, statsFilter == CASES || statsFilter == PLINKO);
        }
        int barY = y + ((cards.size() + columns - 1) / columns) * (cardHeight + gap) + 1;
        drawWinLossBar(g, font, statsFilter, x, barY, room, stats, wins);
        if (statsFilter == PLINKO) {
            String rtp = turnover.signum() == 0 ? "—" : new BigDecimal(paid.multiply(BigInteger.valueOf(100)))
                    .divide(new BigDecimal(turnover), 2, java.math.RoundingMode.HALF_UP).toPlainString() + "%";
            drawStatCard(g, font, screenWidth, new GamblingCards.Box(x, barY + 29, room, cardHeight),
                    new StatCard(t("lottery.personal_rtp"), "%", rtp, p.accent), mx, my, true);
        } else if (stats.partial() && statsFilter != CASES) {
            GamblingScreenText.draw(g, font, t(statsFilter == 0 ? "stats.partial.all" : "stats.partial.game").getString(),
                    x, barY + 25, p.secondaryText(), room);
        }
    }

    private void drawStatCard(GuiGraphicsExtractor g, Font font, int screenWidth, GamblingCards.Box box, StatCard card, int mx, int my, boolean fitLabel) {
        var p = palette();
        insetPanel(g, box.x(), box.y(), box.w(), box.h(), p.background);
        boolean roomy = box.h() >= 40;
        int labelY = box.y() + (roomy ? 5 : 3);
        drawText(g, font, card.icon(), box.x() + 6, labelY, card.color());
        String name = card.label().getString();
        int labelWidth = box.w() - 22;
        if (fitLabel && font.width(name) > labelWidth) {
            float scale = labelWidth / (float) Math.max(1, font.width(name));
            g.pose().pushMatrix();
            try {
                g.pose().translate((float)(box.x() + 17),(float)(labelY));
                g.pose().scale((float)(scale),(float)(scale));
                drawText(g, font, name, 0, 0, p.secondaryText());
            } finally { g.pose().popMatrix(); }
        } else {
            GamblingScreenText.draw(g, font, name, box.x() + 17, labelY, p.secondaryText(), labelWidth);
        }
        String value = card.value();
        if (card.emc() != null) {
            value = (card.signed() && card.emc().signum() > 0 ? "+" : "") + UsdtAmounts.compact(card.emc());
            GamblingScreenText.centered(g, font, "USDT", box.center(), box.y() + (roomy ? 34 : 22),
                    roomy ? .60f : .53f, box.w() - 12, p.secondaryText());
        }
        GamblingScreenText.centered(g, font, value, box.center(), box.y() + (roomy ? 19 : 12), roomy ? 1.5f : 1.05f, box.w() - 12, card.color());
        if (box.contains(mx, my)) {
            tooltip.accept(font.split(Component.literal(name + " · " + card.value()), Math.min(260, screenWidth - 16)));
        }
    }

    private static void drawWinLossBar(GuiGraphicsExtractor g, Font font, int statsFilter, int x, int barY, int room, Totals stats, double wins) {
        var p = palette();
        double losses = stats.rounds() == 0 ? 0 : (double) stats.losses() / stats.rounds();
        GamblingShapes.rect(g, x, barY, room, 8, 4, p.card);
        int winWidth = (int) Math.round(wins * room), loseWidth = (int) Math.round(losses * room);
        statsSegment(g, x, barY, room, x, x + winWidth, p.winBar());
        statsSegment(g, x, barY, room, x + winWidth, Math.min(x + room, x + winWidth + loseWidth), p.lossBar());
        GamblingScreenText.draw(g, font, t("wins", EmcFormatter.exact(stats.wins())).getString(), x, barY + 13, p.winText(), room / 2);
        String lossesText = t("stats.losses", (stats.partial() && statsFilter == 0 ? "≥" : "") + EmcFormatter.exact(stats.losses())).getString();
        GamblingScreenText.draw(g, font, lossesText, x + room / 2, barY + 13, p.loss(), room - room / 2);
    }

    private static void statsSegment(GuiGraphicsExtractor g, int x, int y, int width, int from, int to, int color) {
        if (to <= from) return;
        g.enableScissor(from, y - 1, to, y + 9);
        try {
            GamblingShapes.rect(g, x, y, width, 8, 4, color);
        } finally {
            g.disableScissor();
        }
    }
}
