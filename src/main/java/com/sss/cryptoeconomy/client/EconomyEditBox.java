package com.sss.cryptoeconomy.client;

import com.sss.gambling.EconomyInputStyle;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import com.sss.cryptoeconomy.client.ValidatedEditBox;
import net.minecraft.network.chat.Component;

/** Ordinary Minecraft editing and full outer hit-box, with the Gambling input treatment. */
public class EconomyEditBox extends ValidatedEditBox {
    private boolean editable = true;

    public EconomyEditBox(Font font, int x, int y, int width, int height, Component label) {
        super(font, x, y, width, height, label);
        setBordered(false);
    }

    private int inset() { return Math.min(6, Math.max(0, (getWidth() - 3) / 2)); }

    @Override public int getInnerWidth() { return Math.max(1, getWidth() - 2 * inset()); }

    @Override public void setEditable(boolean editable) {
        this.editable = editable;
        super.setEditable(editable);
    }

    @Override public void onClick(net.minecraft.client.input.MouseButtonEvent ceInput, boolean ceDouble) {double x=ceInput.x(),y=ceInput.y();
        super.onClick(new net.minecraft.client.input.MouseButtonEvent(Math.max(getX(), x - inset()),y,ceInput.buttonInfo()),ceDouble);
    }

    @Override public int getScreenX(int index) { return super.getScreenX(index) + inset(); }

    @Override public void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"widget",getX(),getY(),getWidth(),getHeight())) {
        if (!isVisible()) return;
        EconomyInputStyle.frame(g, getX(), getY(), getWidth(), getHeight(), isFocused(), editable, false);
        setTextColor(EconomyInputStyle.textColor());
        setTextColorUneditable(EconomyInputStyle.hintColor());
        g.pose().pushMatrix();
        try {
            g.pose().translate((float)(inset()),(float)((getHeight() - 9) / 2));
            super.extractWidgetRenderState(EconomyInputStyle.textGraphics(g, getValue().isEmpty()), mx, my, partial);
        } finally {
            g.pose().popMatrix();
        }
    
        }}
}
