package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.client.EconomyStyle;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/** The Exchange tooltip's palette and frame, with readable wrapping for native GUI text. */
final class RealtyTooltip {
    private static final int EDGE = 4, PAD_X = 7, PAD_Y = 3, MAX_WIDTH = 236;
    private static final FormattedCharSequence ELLIPSIS = FormattedCharSequence.forward("…", Style.EMPTY);
    private RealtyTooltip() {}

    static void draw(GuiGraphicsExtractor g, Font font, List<Component> lines, int anchorX, int anchorY,
                     int screenWidth, int screenHeight) {
        int maxLineWidth = Math.min(MAX_WIDTH, screenWidth - 2 * EDGE) - 2 * PAD_X;
        int lineHeight = font.lineHeight + 2;
        int lineLimit = (screenHeight - 2 * EDGE - 2 * PAD_Y) / lineHeight;
        if (lines.isEmpty() || maxLineWidth < 10 || lineLimit < 1) return;

        int total = 0;
        var wrapped = new ArrayList<List<FormattedCharSequence>>();
        for (int i = 0; i < Math.min(lineLimit, lines.size()); i++) {
            var group = font.split(lines.get(i), maxLineWidth);
            if (group.isEmpty()) group = List.of(FormattedCharSequence.EMPTY);
            wrapped.add(group);
            total += group.size();
        }

        // Shorten oversized groups first so every field has a row in compact windows.
        int[] limit = wrapped.stream().mapToInt(List::size).toArray();
        while (total > lineLimit) {
            int longest = 0;
            for (int i = 1; i < limit.length; i++) if (limit[i] >= limit[longest]) longest = i;
            --limit[longest];
            --total;
        }
        var palette = EconomyStyle.theme();
        var rows = new ArrayList<Row>(total);
        int widest = 0;
        for (int i = 0; i < wrapped.size(); i++) {
            var group = wrapped.get(i);
            for (int row = 0; row < limit[i]; row++) {
                var text = group.get(row);
                boolean truncated = row == limit[i] - 1
                        && (limit[i] < group.size() || i == wrapped.size() - 1 && wrapped.size() < lines.size());
                if (truncated) text = addEllipsis(font, text, maxLineWidth);
                widest = Math.max(widest, Math.min(maxLineWidth, font.width(text)));
                rows.add(new Row(text, i == 0 ? palette.text() : palette.muted()));
            }
        }

        int panelWidth = widest + 2 * PAD_X, panelHeight = rows.size() * lineHeight + 2 * PAD_Y;
        int left = anchorX + 12;
        if (left + panelWidth > screenWidth - EDGE && anchorX - panelWidth - 12 >= EDGE) left = anchorX - panelWidth - 12;
        int top = anchorY - panelHeight - 3;
        if (top < EDGE && anchorY + 9 + panelHeight <= screenHeight - EDGE) top = anchorY + 9;
        left = Math.max(EDGE, Math.min(left, screenWidth - EDGE - panelWidth));
        top = Math.max(EDGE, Math.min(top, screenHeight - EDGE - panelHeight));
        g.pose().pushMatrix();
        try {
            g.nextStratum();
            EconomyStyle.panel(g, left, top, panelWidth, panelHeight, palette.inset(), palette.border());
            for (int i = 0; i < rows.size(); i++) {
                var row = rows.get(i);
                g.text(font, row.text(), left + PAD_X, top + PAD_Y + i * lineHeight, com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(row.color()), false);
            }
        } finally {
            g.pose().popMatrix();
        }
    }

    /** Dedicated catalogue visual treatment; controls and error tips keep their original renderer. */
    record CatalogueEstimate(Component value, Component note, boolean hasAmount) {
        Component narration() {
            if (!hasAmount) return value;
            var spoken = Component.translatable("crypto_economy.realty.catalog_materials_label")
                    .append(": ").append(value);
            return note == null ? spoken : spoken.append(". ").append(note);
        }
    }

    static Component catalogueAuthor(String author){
        String safe=SchematicAuthor.sanitize(author);
        return safe.isEmpty()?null:Component.translatable("crypto_economy.realty.catalog_author",Component.literal(safe));
    }

    static void drawCatalogue(GuiGraphicsExtractor g, Font font, Component title, Component file, Component metadata,
                              Component author,Component preview, CatalogueEstimate estimate, RealtyCardPrice price, int totalInk, int anchorX, int anchorY,
                              int screenWidth, int screenHeight) {
        int maxLineWidth = Math.min(MAX_WIDTH + 30, screenWidth - 2 * EDGE) - 2 * PAD_X;
        if (maxLineWidth < 16 || screenHeight < 2 * EDGE + 2 * PAD_Y + font.lineHeight) return;
        var palette = EconomyStyle.theme();
        var rows = new ArrayList<CatalogueRow>(7);
        rows.add(new CatalogueRow(title.copy().withStyle(Style.EMPTY.withBold(true)), palette.text(), 0, false));
        rows.add(new CatalogueRow(file, palette.muted(), 4, false));
        rows.add(new CatalogueRow(metadata, palette.muted(), 0, false));
        if(author!=null)rows.add(new CatalogueRow(author,palette.muted(),0,false));
        rows.add(new CatalogueRow(preview, palette.accent(), 1, false));
        if (estimate != null) {
            Component value = estimate.value();
            boolean exactWidth = false;
            if (estimate.hasAmount()) {
                var amount = value.copy().withStyle(Style.EMPTY.withColor(palette.positive() & 0x00ffffff).withBold(true));
                var label = Component.translatable("crypto_economy.realty.catalog_materials_label");
                var joined = label.copy().append(": ").append(amount);
                if (font.width(joined) <= maxLineWidth) {
                    value = joined;
                } else {
                    rows.add(new CatalogueRow(label, palette.muted(), 6, true));
                    value = amount;
                    exactWidth = true;
                }
            }
            rows.add(new CatalogueRow(value, palette.muted(), exactWidth ? 0 : 6, !exactWidth, exactWidth));
            if (estimate.note() != null) rows.add(new CatalogueRow(estimate.note(), palette.muted(), 0, false));
        }
        if(price!=null){
            boolean ru=net.minecraft.client.Minecraft.getInstance().getLanguageManager().getSelected().startsWith("ru");
            rows.add(cardPriceRow("placement",price.labor(),ru,palette.muted(),0,false));
            if(price.fee().signum()>0)rows.add(cardPriceRow("fee",price.fee(),ru,palette.muted(),0,false));
            if(price.withinOrderLimit())rows.add(cardPriceRow(price.complete()?"total":"total_partial",price.total(),ru,
                    totalInk,6,true));
            else rows.add(new CatalogueRow(Component.translatable("crypto_economy.realty.catalog_card_over_limit"),
                    palette.muted(),6,true));
        }
        int pitch = font.lineHeight + 2;
        int panelHeight = catalogueHeight(rows, pitch);
        while (panelHeight > screenHeight - 2 * EDGE && rows.size() > 1) {
            rows.remove(price!=null&&rows.size()>2?1:rows.size()-1);
            panelHeight = catalogueHeight(rows,pitch);
        }
        if (panelHeight > screenHeight - 2 * EDGE) return;
        var display = new ArrayList<FormattedCharSequence>(rows.size());
        int widest = 0;
        for (var row : rows) {
            if (row.exactWidth()) {
                var full = row.text().getVisualOrderText();
                display.add(full);
                widest = Math.max(widest, Math.min(maxLineWidth, font.width(full)));
                continue;
            }
            var group = font.split(row.text(), maxLineWidth);
            var first = group.isEmpty() ? FormattedCharSequence.EMPTY : group.get(0);
            if (group.size() > 1) first = addEllipsis(font, first, maxLineWidth, CATALOGUE_ELLIPSIS);
            display.add(first);
            widest = Math.max(widest, Math.min(maxLineWidth, font.width(first)));
        }
        int panelWidth = Math.min(maxLineWidth, Math.max(widest, 120)) + 2 * PAD_X;
        int left = anchorX + 12;
        if (left + panelWidth > screenWidth - EDGE && anchorX - panelWidth - 12 >= EDGE) left = anchorX - panelWidth - 12;
        int top = anchorY - panelHeight - 3;
        if (top < EDGE && anchorY + 9 + panelHeight <= screenHeight - EDGE) top = anchorY + 9;
        left = Math.max(EDGE, Math.min(left, screenWidth - EDGE - panelWidth));
        top = Math.max(EDGE, Math.min(top, screenHeight - EDGE - panelHeight));
        g.pose().pushMatrix();
        try {
            g.nextStratum();
            EconomyStyle.panel(g, left, top, panelWidth, panelHeight, palette.inset(), palette.border());
            int y = top + PAD_Y + 1;
            for (int i = 0; i < rows.size(); i++) {
                var row = rows.get(i);
                y += row.gap();
                if (row.line()) g.fill(left + PAD_X, y - 4, left + panelWidth - PAD_X, y - 3,
                        EconomyStyle.alpha(EconomyStyle.mix(palette.border(), palette.accent(), .20f), 150));
                var text = display.get(i);
                if (row.exactWidth() && font.width(text) > maxLineWidth) {
                    g.pose().pushMatrix();
                    try {
                        g.pose().translate((float)(left + PAD_X),(float)(y));
                        g.pose().scale((float)(maxLineWidth / (float) font.width(text)),(float)(1));
                        g.text(font, text, 0, 0, com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(row.color()), false);
                    } finally {
                        g.pose().popMatrix();
                    }
                } else {
                    g.text(font, text, left + PAD_X, y, com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(row.color()), false);
                }
                y += pitch;
            }
        } finally {
            g.pose().popMatrix();
        }
    }

    private static CatalogueRow cardPriceRow(String key,java.math.BigInteger value,boolean ru,int color,int gap,boolean separator){
        var line=Component.translatable("crypto_economy.realty.catalog_card_"+key,RealtyCardPrice.format(value,ru,false));
        return new CatalogueRow(line,color,gap,separator,true);
    }

    private static int catalogueHeight(List<CatalogueRow> rows, int pitch) {
        return rows.size() * pitch + 2 * PAD_Y + 2 + rows.stream().mapToInt(CatalogueRow::gap).sum();
    }

    private record CatalogueRow(Component text, int color, int gap, boolean line, boolean exactWidth) {
        CatalogueRow(Component text, int color, int gap, boolean line) { this(text, color, gap, line, false); }
    }
    private static final FormattedCharSequence CATALOGUE_ELLIPSIS = FormattedCharSequence.forward("\u2026", Style.EMPTY);

    static FormattedCharSequence placementContinuation(Font font,FormattedCharSequence text,int width) {
        return addEllipsis(font,text,width,CATALOGUE_ELLIPSIS);
    }

    private static FormattedCharSequence addEllipsis(Font font, FormattedCharSequence text, int width) {
        return addEllipsis(font, text, width, ELLIPSIS);
    }

    private static FormattedCharSequence addEllipsis(Font font, FormattedCharSequence text, int width,
                                                     FormattedCharSequence ellipsis) {
        int remaining = width - font.width(ellipsis);
        if (remaining <= 0) return ellipsis;
        if (font.width(text) <= remaining) return FormattedCharSequence.composite(text, ellipsis);
        // Keep the visual order and the original style of the part that fits.
        var prefix = new ArrayList<FormattedCharSequence>();
        text.accept((index, style, codepoint) -> {
            var glyph = FormattedCharSequence.codepoint(codepoint, style);
            prefix.add(glyph);
            if (font.width(FormattedCharSequence.composite(prefix)) <= remaining) return true;
            prefix.remove(prefix.size() - 1);
            return false;
        });
        prefix.add(ellipsis);
        return FormattedCharSequence.composite(prefix);
    }

    private record Row(FormattedCharSequence text, int color) {}
}
