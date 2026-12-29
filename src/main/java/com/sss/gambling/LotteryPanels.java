package com.sss.gambling;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import static com.sss.gambling.GamblingCards.Box;
import static com.sss.gambling.GamblingTheme.*;
import static com.sss.gambling.LotteryRules.*;
import static com.sss.gambling.LotteryView.*;
import static com.sss.gambling.LotteryLayout.ticketBox;

final class LotteryPanels {
    private static final String[] STATS = {"bought", "complete", "profit", "loss", "refund", "turnover", "paid",
        "net_total", "best", "best_payout", "big", "max_win"};
    private static final String[] ICONS = {"#", "✓", "+", "−", "=", "↔", "↓", "±", "×", "↓", "★", "◆"};
    static final int REPEAT = -3;
    private static final List<Symbol> TREASURES = java.util.stream.Stream.concat(
        java.util.Arrays.stream(LotteryPaytable.ORDINARY), java.util.stream.Stream.of(Symbol.HEART, Symbol.TNT)).toList();
    private final LotteryPaytable paytable = new LotteryPaytable();
    private int scroll, maximum;
    private final com.sss.cryptoeconomy.SmoothScrollPosition scrollMotion=new com.sss.cryptoeconomy.SmoothScrollPosition();
    private int displayedScroll;

    void scroll(double delta) { scroll = Math.max(0, Math.min(maximum, scroll - (int) Math.signum(delta) * 22)); }
    void reset() { scroll = 0; paytable.reset(); scrollMotion.snap(0); displayedScroll=0; }
    void scrollPaytable(double delta) { paytable.scroll(delta); }

    private static Box modal(int sw, int sh, int desiredWidth, int desiredHeight) {
        int w = Math.max(1, Math.min(sw - 12, desiredWidth)), h = Math.max(1, Math.min(sh - 12, desiredHeight));
        return new Box((sw - w) / 2, (sh - h) / 2, w, h);
    }

    private static Box inside(Box b) { return new Box(b.x() + 8, b.y() + 27, b.w() - 16, b.h() - 35); }

    private static Box choice(Box modal, int i) { return GamblingCards.cell(inside(modal), 2, 1, 7, i); }

    private static Box close(Box modal) { return GamblingCards.modalClose(modal); }

    Box dialogBox(LotteryView.Dialog dialog, int width, int height) {
        return switch (dialog) {
            case TYPES -> modal(width, height, 360, 202);
            case PAYTABLE -> modal(width, height, 535, 438);
            case RESULT, HISTORY -> modal(width, height, 435, 335);
        };
    }

    boolean closeHit(LotteryView.Dialog dialog,int width,int height,double mx,double my){return close(dialogBox(dialog,width,height)).contains(mx,my);}

    int choose(LotteryView.Dialog dialog, int width, int height, double mx, double my) {
        Box b = dialogBox(dialog, width, height);
        if (close(b).contains(mx, my) || !b.contains(mx, my)) return -2;
        if (dialog == LotteryView.Dialog.RESULT || dialog == LotteryView.Dialog.HISTORY) {
            if (resultButton(b, 0).contains(mx, my)) return -2;
            if (dialog == LotteryView.Dialog.RESULT && resultButton(b, 1).contains(mx, my)) return REPEAT;
        }
        if (dialog == LotteryView.Dialog.TYPES) {
            for (int i = 0; i < 2; i++) if (choice(b, i).contains(mx, my)) return i;
        }
        return -1;
    }

    void dialog(LotteryView view, GuiGraphicsExtractor g, Font font, int width, int height, int mx, int my, long now,
                LotteryView.Dialog dialog, Type type, CompoundTag ticket, boolean pending, String error, long minimum, boolean mayBuy, boolean closePressed) {
        g.fill(0, 0, width, height, 0xb9000000);
        Box b = dialogBox(dialog, width, height);
        GamblingShapes.outline(g, b.x(), b.y(), b.w(), b.h(), 8, palette().accent, palette().panel);
        Component heading = switch (dialog) {
            case TYPES -> t("type");
            case PAYTABLE -> t("paytable_title", name(type));
            case RESULT, HISTORY -> name(type);
        };
        GamblingCards.text(g, font, heading, b.center(), b.y() + 8, b.w() - 54, 1.1f, palette().text);
        Box close = close(b);
        GamblingCards.closeButton(g,close,!pending,close.contains(mx,my)?1:0,closePressed?1:0);
        switch (dialog) {
            case TYPES -> drawTypes(view, g, font, b, mx, my, now);
            case PAYTABLE -> paytable.draw(g, font, inside(b), type, mx, my, minimum);
            case RESULT, HISTORY -> drawResult(view, g, font, b, ticket, type, dialog, now, mx, my, pending, error, mayBuy);
        }
    }

    private void drawTypes(LotteryView view, GuiGraphicsExtractor g, Font font, Box b, int mx, int my, long now) {
        for (int i = 0; i < 2; i++) {
            Type type = Type.fromId(i);
            Box c = choice(b, i);
            float hover = c.contains(mx, my) ? 1 : 0;
            GamblingCards.frame(g, c, accent(type), hover, 0, type == Type.TREASURE, now, i);
            GamblingCards.text(g, font, name(type), c.center(), c.y() + 7, c.w() - 12, 1.15f, palette().text);
            Box shot = ticketBox(new Box(c.x() + 10, c.y() + 18, c.w() - 20, c.h() - 68), type);
            view.drawTicket(g, font, shot, type, new CompoundTag(), false, now);
            GamblingCards.text(g, font, t(type == Type.LUCKY ? "lucky_caption" : "treasure_caption"),
                c.center(), c.y() + c.h() - 44, c.w() - 12, 1, palette().text);
            GamblingCards.text(g, font, t("maximum", multiple(type.maximum * UNITS)),
                c.center(), c.y() + c.h() - 32, c.w() - 12, 1, GamblingCards.textAccent(accent(type)));
            action(g, font, new Box(c.x() + 7, c.y() + c.h() - 24, c.w() - 14, 18),
                t("select"), true, hover == 1, true);
        }
    }

    private static Box resultButton(Box b, int row) {
        return new Box(b.x() + 8, b.y() + b.h() - 26 - row * 22, b.w() - 16, 18);
    }

    private static void drawResult(LotteryView view, GuiGraphicsExtractor g, Font font, Box b, CompoundTag ticket, Type type,
                                   LotteryView.Dialog dialog, long now, int mx, int my, boolean pending, String error, boolean mayBuy) {
        boolean history = dialog == LotteryView.Dialog.HISTORY;
        boolean max = ticket.getBooleanOr("max",false), big = ticket.getBooleanOr("big",false);
        int color = max ? GOLD : big ? GamblingCards.textAccent(GOLD) : palette().accentText();
        int top = b.y() + (max || big ? 34 : 24);
        if (max || big) GamblingCards.text(g, font, t(max ? "max_win" : "big"), b.center(), b.y() + 20, b.w() - 18, 1.04f, color);
        Box action = resultButton(b, history ? 0 : 1);
        int infoBottom = action.y() - (history ? 6 : 16);
        int infoHeight = history ? 53 : 42;
        Box info = new Box(b.x() + 8, infoBottom - infoHeight, b.w() - 16, infoHeight);
        Box shot = ticketBox(new Box(b.x() + 12, top, b.w() - 24, Math.max(1, info.y() - top - 8)), type);
        view.drawTicket(g, font, shot, type, ticket, false, now);
        GamblingShapes.outline(g, info.x(), info.y(), info.w(), info.h(), 7, palette().border, palette().inset());
        if (history && ticket.getLongOr("completedAt",0L) > 0) {
            var date = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
                .withLocale(GamblingClient.locale()).withZone(ZoneId.systemDefault());
            GamblingCards.text(g, font, Component.literal(date.format(Instant.ofEpochMilli(ticket.getLongOr("completedAt",0L)))),
                info.center(), info.y() + 4, info.w() - 12, .87f, palette().secondaryText());
        }
        var values = new Outcome(ticket.getIntOr("units",0), ticket.getIntOr("base",0), ticket.getIntOr("factor",0),
            ticket.getIntOr("tnt",0), ticket.getIntOr("match",0), ticket.getIntOr("symbol",0));
        summary(g, font, new Box(info.x() + 4, info.y() + (history ? 15 : 4), info.w() - 8, 34),
            values, ticket.getLongOr("price",0L), ticket.getLongOr("payout",0L), true);
        if (!history) {
            if (!error.isEmpty()) GamblingCards.text(g, font, Component.translatable("gambling.status." + error),
                b.center(), action.y() - 12, b.w() - 16, .92f, palette().loss());
            GamblingCards.modalButton(g, font, action, t("buy_again"), mayBuy && !pending, true, mx, my, false);
        }
        Box proceed = resultButton(b, 0);
        GamblingCards.modalButton(g, font, proceed, t(history ? "close" : "continue"), !pending, false, mx, my, false);
    }

    static void action(GuiGraphicsExtractor g, Font font, Box b, Component label, boolean enabled, boolean hover, boolean primary) {
        action(g, font, b, label, enabled, hover ? 1 : 0, 0, primary);
    }

    static void action(GuiGraphicsExtractor g, Font font, Box b, Component label, boolean enabled, float hover, float press, boolean primary) {
        var p = palette();
        int tone = primary ? p.accent : mix(p.border, p.accent, .33f);
        if (enabled && hover > 0 && GamblingConfig.CASES_QUALITY.get() != GamblingConfig.CasesQuality.LOW) {
            GamblingShapes.softGlow(g, b.x(), b.y(), b.w(), b.h(), 5, p.accent, 2.8f, 2, .60f * hover);
        }
        int shift = Math.round(press * 2);
        Box face = new Box(b.x(), b.y() + shift, b.w(), b.h() - shift);
        GamblingCards.buttonFace(g, font, face, label, tone, enabled, hover);
    }



    private record Metric(Component label, Component value, int color, String icon) {}

    void statistics(GuiGraphicsExtractor g, Font font, CompoundTag stats, int tab, Box b) {
        CompoundTag lucky = stats.getCompoundOrEmpty("0"), treasure = stats.getCompoundOrEmpty("1");
        CompoundTag one = tab == 2 ? treasure : lucky;
        CompoundTag two = tab == 0 ? treasure : new CompoundTag();
        BigInteger spent = LotteryState.amount(one, "spent").add(LotteryState.amount(two, "spent"));
        BigInteger paid = LotteryState.amount(one, "paid").add(LotteryState.amount(two, "paid"));
        BigInteger turnover = LotteryState.amount(one, "turnover").add(LotteryState.amount(two, "turnover"));
        BigInteger net = paid.subtract(turnover);
        BigDecimal ratio = spent.signum() == 0 ? BigDecimal.ZERO : new BigDecimal(paid).divide(new BigDecimal(spent), MathContext.DECIMAL128);
        List<Metric> metrics = new ArrayList<>();
        for (int i = 0; i < STATS.length; i++) {
            String key = STATS[i];
            BigInteger n = LotteryState.amount(one, key).add(LotteryState.amount(two, key));
            String v = switch (key) {
                case "net_total" -> (net.signum() > 0 ? "+" : "") + emc(net);
                case "turnover", "paid" -> emc(n);
                case "best_payout" -> emc(BigInteger.valueOf(Math.max(one.getLongOr("bestPayout",0L), two.getLongOr("bestPayout",0L))));
                case "best" -> multiple(Math.max(one.getIntOr("bestUnits",0), two.getIntOr("bestUnits",0)));
                default -> EmcFormatter.exact(n);
            };
            int color = switch (key) {
                case "profit" -> palette().winText();
                case "loss" -> palette().loss();
                case "net_total" -> net.signum() == 0 ? palette().secondaryText() : net.signum() > 0 ? palette().winText() : palette().loss();
                default -> palette().accentText();
            };
            Component caption = key.equals("turnover") ? Component.translatable("gambling.stats.label.turnover") : t(key);
            metrics.add(new Metric(caption, Component.literal(v), color, ICONS[i]));
        }
        int cols = b.w() >= 310 ? 3 : 2;
        int line = 33, gridHeight = ((metrics.size() + cols - 1) / cols) * line;
        List<Metric> details = new ArrayList<>();
        BigInteger completed = LotteryState.amount(one, "complete");
        if (tab == 1) {
            for (int i = 3; i <= 5; i++) details.add(extra(t("matches", i), one, "match_" + i, "×"));
            for (Symbol symbol : LUCKY_SYMBOLS) details.add(frequency(item(symbol.ordinal()), one, "symbol_" + symbol.ordinal(), "#", completed));
            for (int bonus : LUCKY_BONUS) details.add(frequency(t("bonus_label", multiple(bonus * 4)), one, "bonus_" + bonus, "◆", completed));
        } else if (tab == 2) {
            for (String key : new String[]{"treasures", "tnt", "hearts"}) details.add(extra(t(key), one, key, "#"));
            BigInteger opened = LotteryState.amount(one, "treasures"), hearts = LotteryState.amount(one, "hearts");
            for (Symbol symbol : TREASURES) details.add(frequency(item(symbol.ordinal()), one, "symbol_" + symbol.ordinal(), "#", opened));
            for (int bonus : HEART_FACTORS) details.add(frequency(t("bonus_label", multiple(bonus * UNITS)),
                one, "bonus_" + bonus * 100, "◆", hearts));
        }
        int detailHeight = (details.size() + cols - 1) / cols * line;
        maximum = Math.max(0, gridHeight + 42 + (details.isEmpty() ? 0 : detailHeight + 16) - b.h());
        scroll = Math.min(scroll, maximum);
        scrollMotion.update(scroll,maximum,System.nanoTime());
        displayedScroll=(int)Math.round(scrollMotion.position());
        g.enableScissor(b.x(), b.y(), b.x() + b.w(), b.y() + b.h());
        try {
            int top = b.y() - displayedScroll;
            cards(g, font, metrics, b, top, gridHeight, cols, line);
            Box rtp = new Box(b.x(), top + gridHeight, b.w() - 8, 40);
            GamblingShapes.rect(g, rtp.x(), rtp.y(), rtp.w(), rtp.h(), 7, palette().inset());
            GamblingCards.text(g, font, t("personal_rtp"), rtp.center(), rtp.y() + 4, rtp.w() - 14, .95f, palette().text);
            String percentage = String.format(java.util.Locale.US, "%.2f%%", ratio.movePointRight(2));
            GamblingCards.text(g, font, Component.literal(spent.signum() == 0 ? "—" : percentage),
                rtp.center(), rtp.y() + 15, rtp.w() - 14, 1f, palette().accentText());
            double range = Math.max(1, Math.ceil(ratio.doubleValue()));
            int left = rtp.x() + 10, room = rtp.w() - 20, y = rtp.y() + 29;
            float filled = (float) Math.min(1, ratio.doubleValue() / range) * room;
            GamblingShapes.rect(g, left, y, room, 5, 2, palette().border);
            if (filled > 0) GamblingShapes.rect(g, left, y, filled, 5, 2, ratio.compareTo(BigDecimal.ONE) >= 0 ? palette().win() : palette().accent);
            if (range > 1) g.fill(left + (int)(room / range), y - 1, left + (int)(room / range) + 1, y + 6, palette().text);
            if (!details.isEmpty()) {
                GamblingCards.text(g, font, t(tab == 1 ? "lucky_details" : "treasure_details"), b.center(),
                    rtp.y() + 47, rtp.w() - 12, 1, palette().text);
                cards(g, font, details, b, rtp.y() + 58, detailHeight, cols, line);
            }
        } finally { g.disableScissor(); }
        scrollMark(g, b);
    }

    private static void cards(GuiGraphicsExtractor g, Font font, List<Metric> metrics, Box b, int top, int height, int cols, int line) {
        int rows = height / line;
        for (int i = 0; i < metrics.size(); i++) {
            Box box = GamblingCards.cell(new Box(b.x(), top, b.w() - 8, height - 4), cols, rows, 4, i);
            if (box.y() + box.h() <= b.y() || box.y() >= b.y() + b.h()) continue;
            Metric m = metrics.get(i);
            GamblingShapes.rect(g, box.x(), box.y(), box.w(), box.h(), 7, palette().inset());
            GamblingCards.text(g, font, Component.literal(m.icon()).append(" ").append(m.label()),
                box.center(), box.y() + 3, box.w() - 10, .95f, palette().secondaryText());
            GamblingCards.text(g, font, m.value(), box.center(), box.y() + 14, box.w() - 10, 1f, m.color());
        }
    }

    private static Metric extra(Component label, CompoundTag stats, String key, String icon) {
        return new Metric(label, Component.literal(EmcFormatter.exact(LotteryState.amount(stats, key))), palette().accentText(), icon);
    }

    private static Metric frequency(Component label, CompoundTag stats, String key, String icon, BigInteger sample) {
        BigInteger count = LotteryState.amount(stats, key);
        if (sample.signum() == 0) return extra(label, stats, key, icon);
        BigDecimal probability = new BigDecimal(count).divide(new BigDecimal(sample), MathContext.DECIMAL128);
        String percent = String.format(java.util.Locale.US, "%.2f%%", probability.movePointRight(2));
        String value = EmcFormatter.exact(count) + " · " + percent;
        return new Metric(label, Component.literal(value), palette().accentText(), icon);
    }

    private static String emc(BigInteger n) {
        return UsdtAmounts.compact(n) + " USDT";
    }

    private void scrollMark(GuiGraphicsExtractor g, Box b) {
        if (maximum == 0) return;
        int size = Math.max(8, b.h() * b.h() / (b.h() + maximum));
        int pos = (b.h() - size) * displayedScroll / maximum;
        com.sss.cryptoeconomy.client.EconomyScrollbar.draw(g,GamblingTheme.economyPalette(null),b.x() + b.w() - 7,b.y(),7,b.h(),b.y() + pos,size,false);
    }
}
