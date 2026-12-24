package com.sss.gambling;

import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Display-only readout for the current roulette stake, not the last round's result. */
final class RouletteStakeSummary {
    static final int HEIGHT=27;
    private static final int PAD=5, TOP_GAP=9, PAYOUT_GAP=5;
    private static final float MIN_LABEL_SCALE=.74f;

    private RouletteStakeSummary() {}

    static void draw(GuiGraphicsExtractor g,Font font,int x,int y,int width,String odds,String multiplier,
                     String exactPayout,String compactPayout) {
        if(width<=2*PAD)return;
        var theme=GamblingTheme.palette();
        int fill=theme.flat()?theme.panel:GamblingTheme.mix(theme.input,theme.panel,.24f);
        int edge=theme.flat()?theme.border:GamblingTheme.mix(theme.inputBorder(),theme.accent,.15f);
        GamblingShapes.outline(g,x,y,width,HEIGHT,GamblingShapes.INPUT,edge,fill);

        int left=x+PAD,right=x+width-PAD,room=right-left;
        int splitY=y+13;
        GamblingShapes.rect(g,left,splitY,room,1,.5f,edge);
        Component chance=chance(odds),multiple=multiple(multiplier);
        int topRoom=Math.max(2,room-TOP_GAP);
        if(font.width(chance)+font.width(multiple)>topRoom/MIN_LABEL_SCALE)
            chance=Component.literal(odds);
        if(font.width(chance)+font.width(multiple)>topRoom/MIN_LABEL_SCALE)
            multiple=Component.literal(multiplier);
        int chanceWidth=Math.max(1,font.width(chance)),multipleWidth=Math.max(1,font.width(multiple));
        int chanceRoom=Math.max(1,Math.min(topRoom-1,Math.round(topRoom*chanceWidth/(float)(chanceWidth+multipleWidth))));
        int middle=left+chanceRoom+TOP_GAP/2;
        fit(g,font,chance,left,middle-TOP_GAP/2,y+2,theme.secondaryText(),false);
        if(middle>left && middle<right)
            GamblingShapes.rect(g,middle,y+3,1,7,.5f,edge);
        fit(g,font,multiple,middle+TOP_GAP-TOP_GAP/2,right,y+2,theme.secondaryText(),true);

        Component label=payoutLabel();
        int labelWidth=font.width(label);
        Component amount=Component.literal(font.width(exactPayout)+labelWidth+PAYOUT_GAP<=room?exactPayout:compactPayout);
        int amountWidth=Math.max(1,font.width(amount));
        int payoutRoom=Math.max(2,room-PAYOUT_GAP);
        int labelRoom=Math.max(1,Math.min(payoutRoom-1,Math.round(payoutRoom*labelWidth/(float)(labelWidth+amountWidth))));
        fit(g,font,label,left,left+labelRoom,y+15,theme.secondaryText(),false);
        fit(g,font,amount,left+labelRoom+PAYOUT_GAP,right,y+15,theme.accent,true);
    }

    static List<Component> details(String odds,String multiplier,String exactPayout) {
        return List.of(chance(odds),multiple(multiplier),payoutLabel().append(": ").append(exactPayout));
    }

    private static Component chance(String odds) {
        return Component.translatable("gambling.chance",odds);
    }

    private static Component multiple(String multiplier) {
        return Component.translatable("gambling.round.multiplier",multiplier);
    }

    private static net.minecraft.network.chat.MutableComponent payoutLabel() {
        return Component.translatable("gambling.cases.payout_label");
    }

    private static void fit(GuiGraphicsExtractor g,Font font,Component value,int left,int right,int y,int ink,boolean alignRight) {
        if(right<=left)return;
        int width=font.width(value);
        if(width<=0)return;
        float scale=Math.min(1,(right-left)/(float)width);
        float start=alignRight?right-width*scale:left;
        g.pose().pushMatrix();
        try {
            g.pose().translate((float)(start),(float)(y+(font.lineHeight-font.lineHeight*scale)/2));
            g.pose().scale((float)(scale),(float)(scale));
            g.text(font,value,0,0,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(ink),false);
        } finally {
            g.pose().popMatrix();
        }
    }
}
