package com.sss.cryptoexchange.client;

import com.sss.cryptoeconomy.client.EconomyStyle;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

import static com.sss.cryptoexchange.client.ExchangeTheme.*;

/** Draws compact and rich wallet tooltips in their existing viewport and theme. */
final class ExchangeTooltipRenderer {
    private ExchangeTooltipRenderer() {}

    static final String HISTORY_MONEY_STYLE = "crypto_exchange:history_amount";

    static void text(Font font, GuiGraphicsExtractor graphics, Component value, int x, int y, int max, int color) {
        if (max <= 0) return;
        String string = value.getString();
        if (string.isEmpty()) return;
        color = themed(color);
        if (font.width(value) <= max) com.sss.cryptoeconomy.client.UiEditBridge.drawString(graphics,font, value, x, y, color, false);
        else com.sss.cryptoeconomy.client.UiEditBridge.drawString(graphics,font, font.plainSubstrByWidth(string, Math.max(1, max - 7)) + "…", x, y, color, false);
    }

    private record TooltipSpan(String text, int color, int width, String icon) {}

    private static void addTooltipSpan(Font font, List<TooltipSpan> line, String value, int color, boolean money) {
        var parts=CompactAmounts.inlineMoney(value,money,CoinAtlas::hasIcon);
        String unit=parts.ticker();
        if (unit==null) {
            line.add(new TooltipSpan(value,color,font.width(value),null));
            return;
        }
        String prefix = parts.prefix();
        line.add(new TooltipSpan(prefix,color,font.width(prefix),null));
        line.add(new TooltipSpan(unit,color,12+font.width(unit),unit));
    }

    static void draw(Font font, GuiGraphicsExtractor graphics, Component message, int mx, int my,
                     int screenWidth, int height, Area window, boolean simple, boolean history) {
        if(simple&&window!=null&&!history){
            drawSimpleTooltip(font, graphics, message, mx, my, screenWidth, height, window);
            return;
        }
        List<List<TooltipSpan>> lines = new ArrayList<>();
        lines.add(new ArrayList<>());
        message.visit((style, value) -> {
            int color = style.getColor() == null ? TEXT : 0xff000000 | style.getColor().getValue();
            String[] parts = value.split("\\R", -1);
            for (int i = 0; i < parts.length; i++) {
                if (i > 0) lines.add(new ArrayList<>());
                if (!parts[i].isEmpty()) {
                    addTooltipSpan(font, lines.get(lines.size()-1), parts[i], color, HISTORY_MONEY_STYLE.equals(style.getInsertion()));
                }
            }
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        int[] widths = lines.stream().mapToInt(line -> line.stream().mapToInt(TooltipSpan::width).sum()).toArray();
        int width = Math.min(screenWidth - 8,
                java.util.Arrays.stream(widths).max().orElse(0) + 14);
        int lineHeight = font.lineHeight + 2;
        int tooltipHeight = 6 + lines.size() * lineHeight;
        int x = Math.max(4, Math.min(mx + 12, screenWidth - width - 4));
        int y = Math.max(4, Math.min(my - tooltipHeight - 3, height - tooltipHeight - 4));
        if (simple && window != null) {
            var bounds = ExchangeSimpleLayout.tooltip(new ExchangeSimpleLayout.Box(window.x(),window.y(),window.width(),window.height()),
                    screenWidth,height,mx,my,width,tooltipHeight);
            x=bounds.x(); y=bounds.y(); width=bounds.width(); tooltipHeight=bounds.height();
        }
        if(width<=14||tooltipHeight<=6) return;
        graphics.pose().pushMatrix();
        graphics.nextStratum();
        surface(graphics, new Area(x, y, width, tooltipHeight), CHART);
        graphics.enableScissor(x+4,y+2,x+width-4,y+tooltipHeight-2);
        for (int i = 0; i < lines.size(); i++) {
            float scale = Math.min(1F, (width - 14) / (float) Math.max(1, widths[i]));
            graphics.pose().pushMatrix();
            graphics.pose().translate(x + 7, y + 3 + i * lineHeight + (1 - scale) * 4);
            graphics.pose().scale(scale, scale);
            int left = 0;
            for (var span : lines.get(i)) {
                int pad = span.icon()==null ? 0 : 12;
                if(pad!=0) CoinAtlas.draw(graphics,span.icon(),left,-1,10);
                text(font, graphics, Component.literal(span.text()), left+pad, 0, span.width()-pad+1, span.color());
                left += span.width();
            }
            graphics.pose().popMatrix();
        }
        graphics.disableScissor();
        graphics.pose().popMatrix();
    }

    private static void drawSimpleTooltip(Font font, GuiGraphicsExtractor graphics, Component message, int mx, int my,
                                          int width, int height, Area window) {
        drawSimpleLines(font,graphics,List.of(message),mx,my,width,height,window);
    }

    /** Separate components represent logical lines without embedding newline glyphs. */
    static void drawSimpleLines(Font font, GuiGraphicsExtractor graphics, List<Component> messages, int mx, int my,
                                int width, int height, Area window) {
        int max=Math.min(218,Math.min(width,window.width())-20);
        if(max<=0)return;
        var lines=new ArrayList<net.minecraft.util.FormattedCharSequence>();
        for(Component message:messages)lines.addAll(font.split(message,max));
        int lineHeight=font.lineHeight+2;
        int slots=Math.max(0,(Math.min(height,window.height())-18)/lineHeight);
        int limit=Math.min(lines.size(),slots);
        if(limit==0)return;
        int mw=0;
        for(int i=0;i<limit;i++)mw=Math.max(mw,font.width(lines.get(i)));
        var bounds=ExchangeSimpleLayout.tooltip(new ExchangeSimpleLayout.Box(window.x(),window.y(),window.width(),window.height()),
                width,height,mx,my,Math.min(max+12,mw+12),limit*lineHeight+8);
        graphics.pose().pushMatrix();
        graphics.nextStratum();
        surface(graphics,new Area(bounds.x(), bounds.y(), bounds.width(), bounds.height()),CHART);
        graphics.enableScissor(bounds.x()+4,bounds.y()+3,bounds.right()-4,bounds.bottom()-3);
        try{
            int y=bounds.y()+4;
            for(int i=0;i<limit;i++){
                com.sss.cryptoeconomy.client.UiEditBridge.drawString(graphics,font,lines.get(i),bounds.x()+6,y,EconomyStyle.theme().text(),false);
                y+=lineHeight;
            }
        }finally{
            graphics.disableScissor();
            graphics.pose().popMatrix();
        }
    }
}
