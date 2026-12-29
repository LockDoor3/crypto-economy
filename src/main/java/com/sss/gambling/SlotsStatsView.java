package com.sss.gambling;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static com.sss.gambling.GamblingTheme.*;
import static com.sss.gambling.SlotsView.t;

final class SlotsStatsView {
    private static final String[] COUNTERS = {"rounds", "spins", "free", "cascades", "bonus", "super", "bought", "second", "max",
            "turnover", "paid", "net", "best", "largest", "personal_rtp"};
    private static final int CARD_HEIGHT = 36, CARD_GAP = 6, RTP_HEIGHT = 50;
    private static final BigDecimal BREAK_EVEN = BigDecimal.valueOf(100);
    private static final String[] SYMBOLS = {"#", "↻", "↻", "≋", "✦", "◆", "+", "↻", "★", "↔", "↓", "±", "×", "↓"};
    private static final int[] MEDALS = {0xffffcd68, 0xffcbd6e3, 0xffd49b75};
    private static final class Icons {
        static final ItemStack STAR = new ItemStack(Items.NETHER_STAR);
        static final ItemStack HEART = new ItemStack(Items.HEART_OF_THE_SEA);
        static final ItemStack TOTEM = new ItemStack(Items.TOTEM_OF_UNDYING);
    }
    boolean best, byPayout;
    private int scroll, maximum;
    private final com.sss.cryptoeconomy.SmoothScrollPosition scrollMotion=new com.sss.cryptoeconomy.SmoothScrollPosition();
    private int displayedScroll;

    void reset() { scroll = 0; maximum = 0; scrollMotion.snap(0); displayedScroll=0; }

    void scroll(double delta) {
        scroll = Math.max(0, Math.min(maximum, scroll - (int) Math.signum(delta) * 28));
    }

    List<Component> draw(GuiGraphicsExtractor g, Font font, GamblingNetwork.State data, int x, int top, int w, int bottom, int mx, int my) {
        if (bottom <= top) return List.of();
        var rows = best ? SlotsRankings.read(data.slots().getCompoundOrEmpty(SlotsRankings.KEY), byPayout) : List.<SlotsRankings.Win>of();
        int columns = w >= 300 ? 3 : 2;
        int cards = COUNTERS.length - 1;
        int gridHeight = ((cards + columns - 1) / columns) * (CARD_HEIGHT + CARD_GAP) - CARD_GAP;
        int content = best ? rows.size() * 29 : gridHeight + CARD_GAP + RTP_HEIGHT;
        int view = bottom - top;
        maximum = Math.max(0, content - view);
        scroll = Math.min(scroll, maximum);
        scrollMotion.update(scroll,maximum,System.nanoTime());
        displayedScroll=(int)Math.round(scrollMotion.position());
        int room = w - (maximum > 0 ? 8 : 0);
        List<Component> hover;
        g.enableScissor(x, top, x + room, bottom);
        try {
            int mouseY = my >= top && my < bottom ? my : -1;
            hover = best ? drawWins(g, font, rows, x, top - displayedScroll, room, mx, mouseY, top, bottom)
                    : overview(g, font, data, x, top - displayedScroll, room, mx, mouseY, columns, gridHeight);
        } finally { g.disableScissor(); }
        if (maximum > 0) {
            var p = palette();
            int thumb = Math.max(12, view * view / content);
            com.sss.cryptoeconomy.client.EconomyScrollbar.draw(g,GamblingTheme.economyPalette(null),x + w - 7,top,7,view,top + (view - thumb) * displayedScroll / maximum,thumb,false);
        }
        return hover;
    }

    private static List<Component> overview(GuiGraphicsExtractor g, Font font, GamblingNetwork.State data,
                                            int x, int y, int w, int mx, int my, int columns, int gridHeight) {
        var p = palette();
        var slots = data.slots().getCompoundOrEmpty("statistics");
        var total = data.gameTotals().get(GamblingNetwork.SLOTS);
        BigInteger spent = new BigInteger(total.turnover()), paid = new BigInteger(total.paid());
        BigInteger net = paid.subtract(spent);
        BigInteger largest = BigInteger.valueOf(slots.getLongOr("largest",0L));
        BigInteger[] amounts = {spent, paid, net, null, largest};
        var grid = new GamblingCards.Box(x, y, w, gridHeight);
        int cards = COUNTERS.length - 1, rows = (cards + columns - 1) / columns;
        List<Component> tooltip = List.of();
        for (int i = 0; i < cards; i++) {
            var card = GamblingCards.cell(grid, columns, rows, CARD_GAP, i);
            var label = t("stats." + COUNTERS[i]);
            int counterCount = SlotsState.COUNTERS.length;
            BigInteger emc = i < counterCount ? null : amounts[i - counterCount];
            String value = i < counterCount ? EmcFormatter.exact(slots.getLongOr(COUNTERS[i],0L))
                    : emc == null ? SlotsView.ratio(slots.getLongOr("best",0L), SlotsRules.UNIT) : shortEmc(emc);
            if (i == 11 && net.signum() > 0) value = "+" + value;
            int color = i == 11 ? net.signum() < 0 ? p.loss() : net.signum() > 0 ? p.winText() : p.text
                    : i >= counterCount ? p.accentText() : p.text;
            insetPanel(g, card.x(), card.y(), card.w(), card.h(), p.background);
            drawText(g, font, SYMBOLS[i], card.x() + 6, card.y() + 4, color);
            fit(g, font, label.getString(), card.x() + 17, card.y() + 4, card.w() - 23, p.secondaryText());
            SlotsView.centered(g, font, value, card.center(), card.y() + (emc == null ? 18 : 15),
                    card.w() - 12, 1.15f, color);
            if (emc != null) SlotsView.centered(g, font, "USDT", card.center(), card.y() + 27,
                    card.w() - 12, .65f, p.secondaryText());
            if (card.contains(mx, my)) tooltip = List.of(label,
                    Component.literal(emc == null ? value : (i == 11 ? GamblingScreen.signed(emc)
                            : GamblingScreen.format(emc)) + " USDT"));
        }

        int top = y + gridHeight + CARD_GAP;
        var rtp = percent(paid, spent);
        int tint = rtp == null || paid.equals(spent) ? p.accentText()
                : paid.compareTo(spent) > 0 ? p.winText() : p.loss();
        insetPanel(g, x, top, w, RTP_HEIGHT, p.background);
        drawText(g, font, "%", x + 6, top + 5, tint);
        fit(g, font, t("stats.personal_rtp").getString(), x + 17, top + 5, w - 24, p.secondaryText());
        SlotsView.centered(g, font, rtp == null ? "—" : formatPercent(rtp), x + w / 2, top + 14,
                w / 2 - 8, 1.08f, tint);
        int barX = x + 7, barY = top + 27, barW = w - 14;
        BigDecimal cap = rtp == null ? BigDecimal.valueOf(200) : rtpScale(rtp);
        GamblingShapes.rect(g, barX, barY, barW, 6, 3, p.card);
        int baseline = rtpPixels(BREAK_EVEN, cap, barW);
        if (rtp != null) {
            int fill = rtpPixels(rtp, cap, barW);
            GamblingShapes.rect(g, barX, barY, fill, 6, 3,
                    rtp.compareTo(BREAK_EVEN) < 0 ? p.lossBar() : p.winBar());
        }
        g.fill(barX + baseline, barY - 1, barX + baseline + 1, barY + 7, p.secondaryText());
        drawText(g, font, "0%", barX, barY + 10, p.secondaryText());
        SlotsView.centered(g, font, "100%", barX + baseline, barY + 10, 30, .8f, p.secondaryText());
        right(g, font, cap.toPlainString() + "%", barX + barW, barY + 10, Math.max(20, barW / 3), p.secondaryText());
        return hit(mx, my, x, top, w, RTP_HEIGHT) ? List.of(t("stats.rtp_tip")) : tooltip;
    }

    static BigDecimal rtpScale(BigDecimal rtp) {
        return rtp.add(BigDecimal.ONE).divide(BREAK_EVEN, 0, RoundingMode.CEILING)
                .multiply(BREAK_EVEN).max(BigDecimal.valueOf(200));
    }

    static int rtpPixels(BigDecimal rtp, BigDecimal scale, int width) {
        int half = width / 2;
        if (rtp.compareTo(BREAK_EVEN) <= 0)
            return rtp.multiply(BigDecimal.valueOf(half)).divide(BREAK_EVEN, 0, RoundingMode.DOWN).intValueExact();
        return half + rtp.subtract(BREAK_EVEN).multiply(BigDecimal.valueOf(width - half))
                .divide(scale.subtract(BREAK_EVEN), 0, RoundingMode.DOWN).intValueExact();
    }

    static BigDecimal percent(BigInteger paid, BigInteger spent) {
        return spent.signum() <= 0 ? null : new BigDecimal(paid.multiply(BigInteger.valueOf(100)))
                .divide(new BigDecimal(spent), 2, RoundingMode.HALF_UP);
    }

    private static String formatPercent(BigDecimal rtp) {
        var formatter = NumberFormat.getNumberInstance(java.util.Locale.US);
        formatter.setMinimumFractionDigits(2);
        formatter.setMaximumFractionDigits(2);
        return formatter.format(rtp) + "%";
    }

    private static List<Component> drawWins(GuiGraphicsExtractor g, Font font, List<SlotsRankings.Win> rows, int x, int y,
                                            int w, int mx, int my, int top, int bottom) {
        var p = palette();
        if (rows.isEmpty()) {
            SlotsView.centered(g, font, t("stats.best_empty").getString(), x + w / 2, y + 12, w - 10, 1, p.secondaryText());
            return List.of();
        }
        List<Component> hover = List.of();
        for (int i = 0; i < rows.size(); i++) {
            int row = y + i * 29;
            if (row + 25 <= top || row >= bottom) continue;
            var win = rows.get(i);
            boolean hovered = hit(mx, my, x, row, w, 25);
            int badge = i < MEDALS.length ? (p.flat() ? mix(MEDALS[i], 0xff342626, .65f) : MEDALS[i]) : p.secondaryText();
            int split = Math.max(38, w * 56 / 100);
            int title = win.maxWin() ? badge : p.text;
            int surface = hovered ? mix(p.inset(), p.accent, .10f) : p.inset();
            if (win.maxWin()) {
                int gold = p.flat() ? 0xff886428 : MEDALS[0];
                if (GamblingConfig.CASES_QUALITY.get() != GamblingConfig.CasesQuality.LOW)
                    GamblingShapes.glow(g, x + 1, row + 1, w - 2, 23, 5, gold, .32f);
                GamblingShapes.outline(g, x, row, w, 25, 5, mix(p.border, gold, .62f), surface);
                title = gold;
            } else GamblingShapes.rect(g, x, row, w, 25, 5, surface);
            fit(g, font, "#" + (i + 1), x + 5, row + 8, 24, badge);
            ItemStack icon = win.superBonus() ? Icons.HEART : win.bonus() ? Icons.STAR : win.secondChance() ? Icons.TOTEM : ItemStack.EMPTY;
            int start = 29;
            if (split > 78 && !icon.isEmpty()) {
                g.fakeItem(icon, x + 25, row + 5);
                start += 14;
            }
            fit(g, font, (win.maxWin() ? t("max_win").getString() + " · " : "") + type(win).getString(),
                    x + start, row + 4, split - start - 3, title);
            String wager = Component.translatable("gambling.round.wager", shortEmc(BigInteger.valueOf(win.wager()))).getString();
            fit(g, font, wager, x + start, row + 14, split - start - 3, p.secondaryText());
            right(g, font, amount(BigInteger.valueOf(win.payout())), x + w - 6, row + 4, w - split - 9, p.winText());
            right(g, font, SlotsView.ratio(win.payout(), win.wager()), x + w - 6, row + 14, w - split - 9, p.text);
            if (hovered) hover = winTooltip(win);
        }
        return hover;
    }

    private static List<Component> winTooltip(SlotsRankings.Win win) {
        List<Component> rows = new ArrayList<>();
        rows.add(type(win));
        rows.add(Component.translatable("gambling.round.wager", GamblingScreen.format(win.wager())));
        rows.add(t("stats.entry_cost", GamblingScreen.format(win.spent())));
        rows.add(Component.translatable("gambling.round.paid", GamblingScreen.format(win.payout())));
        rows.add(Component.translatable("gambling.net", GamblingScreen.signed(BigInteger.valueOf(win.net()))));
        rows.add(Component.translatable("gambling.round.multiplier", SlotsView.ratio(win.payout(), win.wager())));
        if (win.buy() > 0) rows.add(t("buy").copy().append(" #" + win.buy()));
        if (win.bonus() && win.superBonus()) rows.add(t("bonus").copy().append(" → ").append(t("super")));
        if (win.secondChance() && (win.bonus() || win.superBonus())) rows.add(t("second"));
        if (win.maxWin()) rows.add(t("max_win"));
        if (win.completedAt() > 0) rows.add(Component.literal(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
                .withLocale(GamblingClient.locale()).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(win.completedAt()))));
        return rows;
    }

    private static Component type(SlotsRankings.Win win) {
        return t(win.superBonus() ? "super" : win.bonus() ? "bonus" : win.secondChance() ? "second" : "stats.ordinary");
    }

    private static String amount(BigInteger value) {
        return shortEmc(value) + " USDT";
    }

    private static String shortEmc(BigInteger value) {
        return UsdtAmounts.compact(value);
    }

    private static void right(GuiGraphicsExtractor g, Font font, String text, int x, int y, int room, int color) {
        fit(g, font, text, x - Math.min(room, font.width(text)), y, room, color);
    }

    private static void fit(GuiGraphicsExtractor g, Font font, String text, int x, int y, int room, int color) {
        if (room <= 0) return;
        float scale = Math.min(1, room / (float) Math.max(1, font.width(text)));
        g.pose().pushMatrix();
        try {
            g.pose().translate((float)(x),(float)(y));
            g.pose().scale((float)(scale),(float)(scale));
            drawText(g, font, text, 0, 0, color);
        } finally { g.pose().popMatrix(); }
    }

    private static boolean hit(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
