package com.sss.gambling;

import java.text.NumberFormat;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import static com.sss.gambling.GamblingCards.Box;
import static com.sss.gambling.GamblingTheme.*;
import static com.sss.gambling.LotteryRules.*;
import static com.sss.gambling.LotteryView.*;

final class LotteryPaytable {
    static final Symbol[] ORDINARY = {Symbol.COAL, Symbol.AMETHYST, Symbol.COPPER, Symbol.IRON, Symbol.LAPIS,
        Symbol.NUGGET, Symbol.GOLD, Symbol.DIAMOND, Symbol.EMERALD, Symbol.NETHERITE, Symbol.STAR};
    private static final int[] LUCKY_ORDER = {0, 1, 2, 3, 5, 4, 6, 7};
    private int scroll, maximum;
    private final com.sss.cryptoeconomy.SmoothScrollPosition scrollMotion=new com.sss.cryptoeconomy.SmoothScrollPosition();
    private int displayedScroll;
    private double hoverChance;
    private Component hoverLabel;

    void reset() { scroll = 0; maximum = 0; scrollMotion.snap(0); displayedScroll=0; }
    void scroll(double delta) {
        scroll = Math.max(0, Math.min(maximum, scroll - (int) Math.signum(delta) * 28));
    }

    private static String chance(double value, boolean full) {
        var formatter = NumberFormat.getPercentInstance(java.util.Locale.US);
        formatter.setMaximumFractionDigits(full ? 14 : 4);
        if (!full && value > 0 && value < .0000005) return String.format(java.util.Locale.US, "%.3e%%", value * 100);
        return formatter.format(value);
    }

    void draw(GuiGraphicsExtractor g, Font font, Box b, Type type, int mx, int my, long minimum) {
        hoverLabel = null;
        var p = palette();
        int max = type.maximum * UNITS;
        Box header = new Box(b.x(), b.y(), b.w() - 3, 34);
        Component[] metrics = {t("min_price"), t("rtp"), t("maximum_label")};
        String[] values = {UsdtAmounts.exact(minimum) + " USDT", chance(theoreticalRtp(type), false), multiple(max)};
        for (int i = 0; i < metrics.length; i++) {
            Box tile = GamblingCards.cell(header, 3, 1, 5, i);
            GamblingShapes.outline(g, tile.x(), tile.y(), tile.w(), tile.h(), 6, mix(p.border, p.accent, i == 1 ? .55f : .23f), p.inset());
            GamblingCards.text(g, font, metrics[i], tile.center(), tile.y() + 5, tile.w() - 7, .85f, p.secondaryText());
            GamblingCards.text(g, font, Component.literal(values[i]), tile.center(), tile.y() + 18, tile.w() - 8, 1.21f, p.accentText());
            if (i == 1 && tile.contains(mx, my)) tooltip(metrics[i], theoreticalRtp(type));
        }

        boolean lucky = type == Type.LUCKY;
        Box body = new Box(b.x(), b.y() + 40, b.w() - 8, b.h() - 40);
        Component rules = t(lucky ? "lucky_rules" : "treasure_rules");
        Component detail = t(lucky ? "zero_bonus" : "treasure_caps");
        Component heart = t("heart_rule");
        Component tnt = t("tnt_rules");
        int ruleHeight = paragraphHeight(font, body.w(), rules), detailHeight = paragraphHeight(font, body.w(), detail);
        int tail = lucky ? 59 + detailHeight : detailHeight + 129 + paragraphHeight(font, body.w(), heart)
            + paragraphHeight(font, body.w(), tnt);
        int rows = lucky ? LUCKY_ORDER.length : ORDINARY.length;
        maximum = Math.max(0, ruleHeight + 5 + 21 + rows * 20 + tail - body.h());
        scroll = Math.min(scroll, maximum);
        scrollMotion.update(scroll,maximum,System.nanoTime());
        displayedScroll=(int)Math.round(scrollMotion.position());
        g.enableScissor(body.x(), body.y(), body.x() + body.w(), body.y() + body.h());
        try {
            int y = body.y() - displayedScroll;
            paragraph(g, font, new Box(body.x(), y, body.w(), ruleHeight), rules);
            y += ruleHeight + 5;
            drawColumns(g, font, new Box(body.x(), y, body.w(), 19), lucky);
            y += 21;
            for (int row = 0; row < rows; row++, y += 20) {
                if (y + 20 <= body.y() || y >= body.y() + body.h()) continue;
                int symbol = lucky ? LUCKY_ORDER[row] : ORDINARY[row].ordinal();
                drawRow(g, font, new Box(body.x(), y, body.w(), 18), symbol, lucky, row,
                    body.contains(mx, my) ? mx : -1, my);
            }
            if (lucky) {
                GamblingCards.text(g, font, t("bonus_odds"), body.center(), y + 5, body.w() - 8, 1, p.text);
                for (int i = 0; i < LUCKY_BONUS.length; i++) {
                    var box = GamblingCards.cell(new Box(body.x(), y + 20, body.w(), 32), 5, 1, 4, i);
                    bonus(g, font, box, LUCKY_BONUS[i], (double) LUCKY_BONUS_WEIGHTS[i] / SCALE, mx, my, body);
                }
                paragraph(g, font, new Box(body.x(), y + 56, body.w(), detailHeight), detail);
            } else {
                paragraph(g, font, new Box(body.x(), y + 3, body.w(), detailHeight), detail);
                y += detailHeight + 7;
                y = special(g, font, body, y, Symbol.HEART, heart, mx, my);
                GamblingCards.text(g, font, t("heart_odds"), body.center(), y + 4, body.w() - 8, .83f, p.secondaryText());
                for (int i = 0; i < HEART_FACTORS.length; i++) {
                    var box = GamblingCards.cell(new Box(body.x(), y + 17, body.w(), 31), 3, 1, 4, i);
                    bonus(g, font, box, HEART_FACTORS[i] * 100, (double) HEART_WEIGHTS[i] / SCALE, mx, my, body);
                }
                special(g, font, body, y + 53, Symbol.TNT, tnt, mx, my);
            }
        } finally { g.disableScissor(); }
        if (maximum > 0) {
            int thumb = Math.max(10, body.h() * body.h() / (body.h() + maximum));
            int x = body.x() + body.w() + 1;
            int y = body.y() + (body.h() - thumb) * displayedScroll / maximum;
            com.sss.cryptoeconomy.client.EconomyScrollbar.draw(g,GamblingTheme.economyPalette(null),x,body.y(),7,body.h(),y,thumb,false);
        }
        if (hoverLabel != null) {
            
            g.setTooltipForNextFrame(font, hoverLabel.copy().append(" · ").append(chance(hoverChance, true)), mx, my);
        }
    }

    private static int paragraphHeight(Font font, int width, Component text) {
        return font.split(text, Math.max(10, width - 12)).size() * 9 + 9;
    }

    private static void paragraph(GuiGraphicsExtractor g, Font font, Box b, Component text) {
        GamblingShapes.rect(g, b.x(), b.y(), b.w(), b.h(), 5, palette().inset());
        g.textWithWordWrap(font,text,b.x() + 6,b.y() + 4,b.w() - 12,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(palette().secondaryText()));
    }

    private static Box col(Box row, boolean lucky, int i) {
        int[] widths = lucky ? new int[]{0, 42, 64, 76, 88, 100} : new int[]{0, 55, 80, 100};
        int l = row.w() * widths[i] / 100, r = row.w() * widths[i + 1] / 100;
        return new Box(row.x() + l, row.y(), r - l, row.h());
    }

    private static void drawColumns(GuiGraphicsExtractor g, Font font, Box b, boolean lucky) {
        GamblingShapes.rect(g, b.x(), b.y(), b.w(), b.h(), 4, palette().card);
        Component[] heads = lucky ? new Component[]{t("column_item"), t("column_chance"), t("matches", 3), t("matches", 4), t("matches", 5)}
            : new Component[]{t("column_item"), t("column_chance"), t("column_payout")};
        for (int i = 0; i < heads.length; i++) {
            Box tile = col(b, lucky, i);
            cellText(g, font, tile, heads[i], palette().secondaryText());
        }
    }

    private void drawRow(GuiGraphicsExtractor g, Font font, Box row, int symbol, boolean lucky, int index, int mx, int my) {
        var p = palette();
        int tone = symbolColor(symbol, lucky);
        GamblingShapes.rect(g, row.x(), row.y(), row.w(), row.h(), 5, index % 2 == 0 ? p.inset() : p.card);
        Box name = col(row, lucky, 0), probability = col(row, lucky, 1);
        drawItem(g, symbol, name.x() + 11, name.y() + name.h() / 2f, 13);
        cellText(g, font, new Box(name.x() + 20, name.y(), name.w() - 20, name.h()), item(symbol), p.text);
        double value = lucky ? (double) LUCKY_WEIGHTS[symbol] / SCALE : treasureMarginal(Symbol.values()[symbol]);
        cellText(g, font, probability, Component.literal(chance(value, false)), p.accentText());
        if (probability.contains(mx, my)) tooltip(item(symbol), value);
        int base = (lucky ? LUCKY_BASE[symbol] : treasureValue(symbol)) * 4;
        for (int i = 0; i < (lucky ? 3 : 1); i++) {
            var c = col(row, lucky, i + 2);
            var pill = new Box(c.x() + 2, c.y() + 2, c.w() - 4, c.h() - 4);
            GamblingCards.buttonFace(g, font, pill, Component.literal(multiple(base * (i + 1))), tone, true, 0);
        }
    }

    private int special(GuiGraphicsExtractor g, Font font, Box body, int y, Symbol symbol, Component text, int mx, int my) {
        var p = palette();
        boolean heart = symbol == Symbol.HEART;
        int idx = symbol.ordinal(), tone = symbolColor(idx, false);
        int rulesHeight = paragraphHeight(font, body.w() - 10, text);
        Box b = new Box(body.x(), y, body.w(), 33 + rulesHeight);
        GamblingShapes.outline(g, b.x(), b.y(), b.w(), b.h(), 6, mix(p.border, tone, .48f), p.inset());
        drawItem(g, idx, b.x() + 13, y + 12, 14);
        Component heading = heart ? item(idx) : item(idx).copy().append(" · −50%");
        GamblingCards.text(g, font, heading, b.center(), y + 5, b.w() - 42, 1.03f, p.text);
        double find = discovery(symbol);
        Box odds = new Box(b.x() + 5, y + 19, b.w() - 10, 13);
        cellText(g, font, odds, t("found_chance", chance(find, false)), GamblingCards.textAccent(tone));
        if (body.contains(mx, my) && odds.contains(mx, my)) tooltip(item(idx), find);
        paragraph(g, font, new Box(b.x() + 4, y + 31, b.w() - 8, rulesHeight), text);
        return b.y() + b.h();
    }

    private void bonus(GuiGraphicsExtractor g, Font font, Box b, int bonus, double odds, int mx, int my, Box clip) {
        int color = multiplierColor(bonus);
        var p = palette();
        GamblingShapes.outline(g, b.x(), b.y(), b.w(), b.h(), 5, mix(p.border, color, .50f), mix(p.inset(), color, .13f));
        GamblingCards.text(g, font, Component.literal(multiple(bonus * 4)), b.center(), b.y() + 5, b.w() - 4, 1.12f,
            GamblingCards.textAccent(color));
        GamblingCards.text(g, font, Component.literal(chance(odds, false)), b.center(), b.y() + 18, b.w() - 4, .88f, p.secondaryText());
        if (clip.contains(mx, my) && b.contains(mx, my)) tooltip(Component.literal(multiple(bonus * 4)), odds);
    }

    private static void cellText(GuiGraphicsExtractor g, Font font, Box b, Component text, int color) {
        GamblingCards.text(g, font, text, b.center(), b.y() + (b.h() - 8) / 2, b.w() - 6, .95f, color);
    }

    private void tooltip(Component label, double odds) {
        hoverLabel = label;
        hoverChance = odds;
    }
}
