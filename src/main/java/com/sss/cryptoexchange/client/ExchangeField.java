package com.sss.cryptoexchange.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;
import com.sss.gambling.EconomyInputStyle;

import static com.sss.cryptoexchange.client.ExchangeTheme.*;

/** Minecraft edits the value. The exchange measures and draws its own text, caret and selection. */
final class ExchangeField extends EditBox {
    private final Font font;
    private final Component hint;
    private long caretSince = System.nanoTime();
    private boolean editable = true;
    private int highlightPosition, scroll, mouseAnchor;
    private String unit = "";
    private boolean information;
    private java.util.function.BooleanSupplier invalid = () -> false;
    private String observedValue;
    private java.util.function.Predicate<String> filter = value -> true;
    private int maximumLength = 32;
    private net.minecraft.client.gui.components.IMEPreeditOverlay preedit;

    @Override public boolean preeditUpdated(net.minecraft.client.input.PreeditEvent event) {
        preedit = event == null ? null : new net.minecraft.client.gui.components.IMEPreeditOverlay(event,font,10);
        return true;
    }

    @Override public void setFocused(boolean focused) {
        super.setFocused(focused);
        if(!focused) preedit=null;
    }

    void setFilter(java.util.function.Predicate<String> filter) { this.filter = java.util.Objects.requireNonNull(filter); }

    @Override public void setMaxLength(int length) {
        maximumLength = length;
        super.setMaxLength(length);
    }

    @Override public void setValue(String value) {
        if (filter == null || filter.test(value)) super.setValue(value);
    }

    @Override public void insertText(String input) {
        String value = getValue();
        int start=Math.min(getCursorPosition(),highlightPosition),end=Math.max(getCursorPosition(),highlightPosition);
        start=Math.max(0,Math.min(start,value.length())); end=Math.max(start,Math.min(end,value.length()));
        int room=maximumLength-value.length()+(end-start);
        if(room<=0)return;
        String text=net.minecraft.util.StringUtil.filterText(input);
        if(text.length()>room){
            if(Character.isHighSurrogate(text.charAt(room-1)))room--;
            text=text.substring(0,room);
        }
        if(filter.test(value.substring(0,start)+text+value.substring(end)))super.insertText(input);
    }

    @Override public void deleteCharsToPos(int position) {
        String value=getValue();
        int cursor=Math.max(0, Math.min(getCursorPosition(),value.length()));
        int mark=Math.max(0, Math.min(highlightPosition,value.length()));
        int target=mark!=cursor?mark:Math.max(0,Math.min(position,value.length()));
        if(filter.test(value.substring(0,Math.min(cursor,target))+value.substring(Math.max(cursor,target))))
            super.deleteCharsToPos(position);
    }

    ExchangeField(Font font, Area box, Component hint) {
        super(font, box.x(), box.y(), box.width(), box.height(), hint);
        this.font = font;
        this.hint = hint;
        setBordered(false);
    }

    @Override public void setEditable(boolean editable) {
        this.editable = editable;
        super.setEditable(editable);
    }

    @Override public void setResponder(Consumer<String> responder) {
        observedValue = getValue();
        super.setResponder(responder == null ? null : unused -> {
            String current = getValue();
            if (current.equals(observedValue)) return;
            observedValue = current;
            responder.accept(current);
        });
    }

    @Override public void setHighlightPos(int position) {
        super.setHighlightPos(position);
        highlightPosition = Math.max(0, Math.min(getValue().length(), position));
        caretSince = System.nanoTime();
    }

    @Override public void setCursorPosition(int position) {
        super.setCursorPosition(position);
        caretSince = System.nanoTime();
    }

    @Override public void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partial) {
        var box = new Area(getX(), getY(), getWidth(), getHeight());
        boolean error = invalid.getAsBoolean();
        boolean enabled = active && editable && !information;
        int valueColor = error ? EconomyInputStyle.errorColor()
                : enabled ? EconomyInputStyle.textColor() : EconomyInputStyle.hintColor();
        EconomyInputStyle.frame(graphics, box.x(), box.y(), box.width(), box.height(),
                isFocused(), enabled, error);

        int y = box.y() + (box.height() - 9) / 2;
        int x = box.x() + 6;
        int inner = getInnerWidth();
        if (inner <= 0) return;
        String value = getValue();
        int cursor = Math.min(value.length(), getCursorPosition());
        updateScroll(value, cursor, inner);
        if (!unit.isEmpty()) {
            int width = measure(unit);
            draw(graphics, unit, box.right() - width - 6, y, width + 1, EconomyInputStyle.hintColor());
        }
        graphics.enableScissor(x, box.y() + 1, x + inner, box.bottom() - 1);
        try {
            if (value.isEmpty()) draw(graphics, hint.getString(), x, y, inner, EconomyInputStyle.hintColor());
            else {
                int end = lastVisible(value, inner);
                int mark = Math.max(scroll, Math.min(end, highlightPosition));
                int caret = Math.max(scroll, Math.min(end, cursor));
                if (mark != caret && isFocused()) {
                    int first = x + measure(value.substring(scroll, Math.min(mark, caret)));
                    int last = x + measure(value.substring(scroll, Math.max(mark, caret)));
                    graphics.fill(first, y - 1, Math.max(first + 1, last), y + 10, EconomyInputStyle.selectionColor());
                }
                draw(graphics, value.substring(scroll, end), x, y, inner + 1, valueColor);
            }
            if (enabled && isFocused() && ((System.nanoTime() - caretSince) / 500_000_000L & 1L) == 0) {
                int caret = Math.min(x + inner - 1, x + measure(value.substring(scroll, cursor)));
                graphics.fill(caret, y - 1, caret + 1, y + 10, EconomyInputStyle.textColor());
            }
        } finally {
            graphics.disableScissor();
        }
        if(enabled && isFocused()) {
            int caret=Math.min(x+inner-1,x+measure(value.substring(scroll,cursor)));
            if(preedit==null) net.minecraft.client.Minecraft.getInstance().textInputManager().setTextInputArea(caret,y,caret+1,y+10);
            else { preedit.updateInputPosition(caret,y); graphics.setPreeditOverlay(preedit); }
        }
    }

    @Override public void onClick(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        double x=event.x();
        int target = positionAt(x);
        if (!event.hasShiftDown()) setHighlightPos(target);
        mouseAnchor = highlightPosition;
        setCursorPosition(target);
    }

    @Override protected void onDrag(net.minecraft.client.input.MouseButtonEvent event, double dx, double dy) {
        double x=event.x();
        setCursorPosition(positionAt(x));
        setHighlightPos(mouseAnchor);
    }

    private int positionAt(double coordinate) {
        String value = getValue();
        updateScroll(value, getCursorPosition(), getInnerWidth());
        double relative = coordinate - getX() - 6;
        int end = lastVisible(value, getInnerWidth());
        int position = scroll, previous = 0;
        while (position < end) {
            int next = value.offsetByCodePoints(position, 1);
            int width = measure(value.substring(scroll, next));
            if (relative < (previous + width) / 2.0) break;
            position = next;
            previous = width;
        }
        return position;
    }

    private void updateScroll(String value, int cursor, int width) {
        scroll = Math.min(scroll, Math.min(cursor, value.length()));
        while (scroll < cursor && measure(value.substring(scroll, cursor)) >= width) {
            scroll = Math.min(cursor, value.offsetByCodePoints(scroll, 1));
        }
    }

    private int lastVisible(String value, int width) {
        int end = scroll;
        while (end < value.length()) {
            int next = value.offsetByCodePoints(end, 1);
            if (measure(value.substring(scroll, next)) > width) break;
            end = next;
        }
        return end;
    }

    private int measure(String value) {
        return font.width(value);
    }

    private void draw(GuiGraphicsExtractor graphics, String value, int x, int y, int width, int color) {
        graphics.text(font, font.plainSubstrByWidth(value, width), x, y,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(color), false);
    }

    void setUnit(String unit) { this.unit = unit; }

    void setInvalid(java.util.function.BooleanSupplier invalid) { this.invalid = invalid; }

    void setInformation() {
        information = true;
        setEditable(false);
    }

    @Override public int getInnerWidth() {
        int suffix = unit == null || unit.isEmpty() ? 0 : measure(unit) + 6;
        return Math.max(1, getWidth() - 12 - suffix);
    }
}
