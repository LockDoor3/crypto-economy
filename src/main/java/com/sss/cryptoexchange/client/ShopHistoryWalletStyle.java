package com.sss.cryptoexchange.client;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import static com.sss.cryptoexchange.client.ExchangeNoticePresentation.label;
import static com.sss.cryptoexchange.client.ExchangeTheme.*;

/** The Shop keeps its own history layout but uses the Wallet's row skin and rich tooltip. */
public final class ShopHistoryWalletStyle {
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneId.systemDefault());
    private ShopHistoryWalletStyle(){}

    public static void row(GuiGraphicsExtractor graphics,int x,int y,int width,int height,
                           boolean alternate,boolean pointed){
        if(width<=0||height<=0)return;
        // Exact wallet activity-row palette and radius; the Shop retains its native hover treatment.
        int color=pointed?com.sss.cryptoeconomy.client.EconomyStyle.theme().hover()
                :alternate?0xff242840:0xff181f33;
        roundedCell(graphics,new Area(x,y,width,height),5,color);
    }

    /** Client-only ordered union of the two already bounded groups; never re-groups or queries. */
    public static java.util.List<com.sss.cryptoeconomy.ShopHistory.Row> allRows(com.sss.cryptoeconomy.ShopHistory.Result data){
        var rows=new java.util.ArrayList<com.sss.cryptoeconomy.ShopHistory.Row>(data.purchases().size()+data.sales().size());
        rows.addAll(data.purchases());rows.addAll(data.sales());
        rows.sort(java.util.Comparator.comparingLong(com.sss.cryptoeconomy.ShopHistory.Row::time).reversed()
                .thenComparing(row->!row.purchase())
                .thenComparing(com.sss.cryptoeconomy.ShopHistory.Row::item)
                .thenComparing(com.sss.cryptoeconomy.ShopHistory.Row::quantity)
                .thenComparing(com.sss.cryptoeconomy.ShopHistory.Row::cents));
        return java.util.List.copyOf(rows);
    }

    record UnitPrice(BigInteger cents,boolean approximate){}
    /** Weighted historical unit price, rounded half-up to whole cents only when necessary. */
    static UnitPrice averageUnitPrice(BigInteger totalCents,BigInteger quantity){
        if(totalCents==null||quantity==null||totalCents.signum()<0||quantity.signum()<=0)
            throw new IllegalArgumentException("Invalid shop history total");
        var parts=totalCents.divideAndRemainder(quantity);
        boolean approximate=parts[1].signum()!=0;
        var rounded=parts[1].shiftLeft(1).compareTo(quantity)>=0?parts[0].add(BigInteger.ONE):parts[0];
        return new UnitPrice(rounded,approximate);
    }

    static Component message(long time,boolean purchase,String item,BigInteger quantity,BigInteger cents){
        var unsigned=new BigDecimal(cents,2);
        var amount=purchase?unsigned.negate():unsigned;
        int actionInk=purchase?RED:GREEN;
        var operation=label("history_type").append(": ").append(label("filter_shop"))
                .append(" \u2022 ").append(label(purchase?"history_purchase":"history_sale")
                        .withStyle(style->style.withColor(actionInk&0xffffff)));
        var signed=Component.literal(CompactAmounts.signedHistoryMoney(amount)+" USDT")
                .withStyle(style->style.withInsertion(ExchangeTooltipRenderer.HISTORY_MONEY_STYLE)
                        .withColor(themed(ExchangeStatisticsModel.signColor(amount))&0xffffff));
        var unit=averageUnitPrice(cents,quantity);
        var unitMoney=Component.literal((unit.approximate()?"\u2248 ":"")+CompactAmounts.moneyFull(new BigDecimal(unit.cents(),2))+" USDT")
                .withStyle(style->style.withInsertion(ExchangeTooltipRenderer.HISTORY_MONEY_STYLE));
        return label("history_date").append(": ").append(DATE.format(Instant.ofEpochMilli(time)))
                .append("\n").append(operation).append("\n\n").append(item).append(" \u00d7")
                .append(quantity.toString()).append("\n").append(Component.translatable("crypto_economy.shop.history_average_unit_price"))
                .append(": ").append(unitMoney).append("\n").append(label("history_amount")).append(": ").append(signed);
    }

    /** Same themed wallet tooltip surface for short, explicitly separated row labels. */
    public static void rowTooltip(Font font,GuiGraphicsExtractor graphics,java.util.List<Component> lines,int mouseX,int mouseY,
                                  int screenWidth,int screenHeight,int panelX,int panelY,int panelWidth,int panelHeight){
        ExchangeTooltipRenderer.drawSimpleLines(font,graphics,lines,mouseX,mouseY,screenWidth,screenHeight,
                new Area(panelX,panelY,panelWidth,panelHeight));
    }

    public static void tooltip(Font font,GuiGraphicsExtractor graphics,int mouseX,int mouseY,
                               int screenWidth,int screenHeight,int panelX,int panelY,int panelWidth,int panelHeight,
                               long time,boolean purchase,String item,BigInteger quantity,BigInteger cents){
        ExchangeTooltipRenderer.draw(font,graphics,message(time,purchase,item,quantity,cents),
                mouseX,mouseY,screenWidth,screenHeight,new Area(panelX,panelY,panelWidth,panelHeight),true,true);
    }
}
