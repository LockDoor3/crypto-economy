package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.client.EconomyStyle;
import com.sss.gambling.GamblingTheme;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import com.sss.cryptoeconomy.client.ValidatedEditBox;
import net.minecraft.network.chat.Component;

/** Edits a full-screen HUD position without closing the laptop's server menu. */
final class LaptopBalancePosition {
    private static final String LANG="crypto_economy.laptop.hud_position_";
    private static final Component TITLE=Component.translatable(LANG+"title");
    private static final Component BOLD_TITLE=TITLE.copy().withStyle(ChatFormatting.BOLD);
    private static final int PANEL=0xea181818, EDGE=0xff606060, TEXT=0xffffffff, HINT=0xffb0b0b0;
    private final Font font;
    private final int width,height,panelX,panelWidth,panelHeight;
    private final boolean separateReset,insideLaptop;
    private final PositionField xField,yField;
    private final Button cancelButton,resetButton,doneButton;
    private final List<AbstractWidget> widgets;
    private int panelY,x,y,grabX,grabY;
    private static final int CAPTION_Y=27; // after the hint; leave space for the text shadow
    private int fieldOffset(){ return CAPTION_Y+font.lineHeight+4; }
    private int firstButtonOffset(){ return fieldOffset()+19+5; }
    private boolean dragging;

    LaptopBalancePosition(Font font,int width,int height,Runnable done,Runnable cancel,boolean insideLaptop){
        this.font=font;
        this.insideLaptop=insideLaptop;
        this.width=width;
        this.height=height;
        panelWidth=Math.min(260,Math.max(100,width-12));
        panelX=(width-panelWidth)/2;
        int left=panelX+8,gap=6,fieldWidth=(panelWidth-16-gap)/2;
        int rightFieldWidth=panelWidth-16-gap-fieldWidth;
        xField=new PositionField(font,left,fieldWidth,Component.literal("X"));
        yField=new PositionField(font,left+fieldWidth+gap,rightFieldWidth,Component.literal("Y"));
        var cancelLabel=Component.translatable(LANG+"cancel");
        var resetLabel=Component.translatable("controls.reset");
        var doneLabel=Component.translatable(LANG+"done");
        int tripletSpace=panelWidth-16-2*gap,tripletWidth=tripletSpace/3,remainder=tripletSpace%3;
        separateReset=Math.max(font.width(resetLabel),Math.max(font.width(cancelLabel),font.width(doneLabel)))>tripletWidth-6;
        panelHeight=firstButtonOffset()+(separateReset?22:0)+17+5;
        // Put the indivisible pixels into widths, not into the equal inter-button gaps.
        int sideWidth=tripletWidth+(remainder==2?1:0);
        int middleWidth=tripletWidth+(remainder==1?1:0);
        int cancelWidth=separateReset?fieldWidth:sideWidth;
        int doneWidth=separateReset?rightFieldWidth:sideWidth;
        int resetWidth=separateReset?Math.min(96,panelWidth-16):middleWidth;
        int resetX=separateReset?panelX+(panelWidth-resetWidth)/2:left+cancelWidth+gap;
        cancelButton=actionButton(cancelLabel,left,cancelWidth,cancel);
        resetButton=actionButton(resetLabel,resetX,resetWidth,
                ()->open(CryptoEconomy.BALANCE_HUD_DEFAULT_INSET,CryptoEconomy.BALANCE_HUD_DEFAULT_INSET));
        doneButton=actionButton(doneLabel,panelX+panelWidth-8-doneWidth,doneWidth,()->{if(validDrafts())done.run();});
        widgets=separateReset?List.of(xField,yField,resetButton,cancelButton,doneButton):
                List.of(xField,yField,cancelButton,resetButton,doneButton);
        xField.setResponder(v->editCoordinate(v,true));
        yField.setResponder(v->editCoordinate(v,false));
        show(false);
    }

    private boolean paintBlue(){return insideLaptop&&EconomyStyle.currentTheme()==EconomyStyle.Theme.BLUE;}

    private Button actionButton(Component label,int x,int width,Runnable action){
        if(!insideLaptop)return Button.builder(label,b->action.run()).bounds(x,0,width,17).build();
        return new Button(x,0,width,17,label,b->action.run(),narration->narration.get()){
            private final EconomyStyle.Motion motion=new EconomyStyle.Motion();

            @Override public void onPress(net.minecraft.client.input.InputWithModifiers ceInput) {
                if(paintBlue())motion.press();
                super.onPress(ceInput);
            }

            @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float partial){
                if(!paintBlue()){extractDefaultSprite(g);extractDefaultLabel(g.textRendererForWidget(this,net.minecraft.client.gui.GuiGraphicsExtractor.HoveredTextEffects.NONE));return;}
                motion.update(active&&isHoveredOrFocused());
                float press=active?motion.depression():0;
                int w=getWidth(),h=getHeight();
                int color=GamblingTheme.economyPanelButton(g,getX(),getY(),w,h,active,false,motion.hover(),press,0);
                String text=font.plainSubstrByWidth(getMessage().getString(),w-6);
                int y=getY()+(h-EconomyStyle.buttonDepth(w,h)-font.lineHeight)/2
                        +Math.round(GamblingTheme.economyButtonOffset(w,h,active,press));
                g.text(font,text,getX()+(w-font.width(text))/2,y,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(color),true);
            }
        };
    }

    List<AbstractWidget> widgets(){return widgets;}
    void open(int oldX,int oldY){
        var preview=HudBalanceOverlay.layout(width,height,oldX,oldY);
        updateFields(preview.x(),preview.y());
        placePanel();
    }
    void apply(){
        if(!validDrafts())return;
        var preview=layout();
        HudBalanceOverlay.savePosition(preview.x(),preview.y());
    }
    int x(){return x;}
    int y(){return y;}
    void show(boolean visible){
        if(!visible)dragging=false;
        for(var widget:widgets){
            widget.visible=visible;
            widget.active=visible;
            if(!visible)widget.setFocused(false);
        }
        doneButton.active=visible&&validDrafts();
    }

    private static Integer coordinate(String text){
        var value=NumericInput.parse(text,false);
        if(value==null)return null;
        try{return value.intValueExact();}
        catch(ArithmeticException fractionalOrOverflow){return null;}
    }

    private void editCoordinate(String draft,boolean horizontal){
        Integer value=coordinate(draft);
        if(value==null)return;
        if(horizontal)x=value;
        else y=value;
        if(!dragging)placePanel();
    }

    private boolean validDrafts(){
        String horizontal=xField.getValue(),vertical=yField.getValue();
        return (horizontal.isEmpty()||coordinate(horizontal)!=null)
                &&(vertical.isEmpty()||coordinate(vertical)!=null);
    }

    private void updateFields(int x,int y){
        this.x=x;
        this.y=y;
        xField.setValue(Integer.toString(x));
        yField.setValue(Integer.toString(y));
    }
    private HudBalanceOverlay.Layout layout(){return HudBalanceOverlay.layout(width,height,x,y);}

    private void placePanel(){
        int bottom=Math.max(2,height-panelHeight-5);
        var preview=layout();
        boolean overlaps=preview.y()+preview.height()>bottom&&preview.x()<panelX+panelWidth
                &&preview.x()+preview.width()>panelX;
        panelY=overlaps?3:bottom;
        xField.setY(panelY+fieldOffset());
        yField.setY(panelY+fieldOffset());
        resetButton.setY(panelY+firstButtonOffset());
        int actionY=panelY+firstButtonOffset()+(separateReset?22:0);
        cancelButton.setY(actionY);
        doneButton.setY(actionY);
    }

    boolean startDrag(double mouseX,double mouseY){
        for(var widget:widgets)if(widget.isMouseOver(mouseX,mouseY))return false;
        var preview=layout();
        if(!preview.contains(mouseX,mouseY))return false;
        dragging=true;
        grabX=(int)Math.floor(mouseX)-preview.x();
        grabY=(int)Math.floor(mouseY)-preview.y();
        return true;
    }
    boolean drag(double mouseX,double mouseY){
        if(!dragging)return false;
        var preview=HudBalanceOverlay.layout(width,height,(int)Math.floor(mouseX)-grabX,(int)Math.floor(mouseY)-grabY);
        updateFields(preview.x(),preview.y());
        return true;
    }
    boolean endDrag(){
        if(!dragging)return false;
        dragging=false;
        placePanel();
        return true;
    }
    void confirmFields(){
        if(!validDrafts())return;
        var preview=layout();
        updateFields(preview.x(),preview.y());
        placePanel();
    }

    void render(GuiGraphicsExtractor g){
        // Keep the controls legible even when the preview crosses the panel during a drag.
        layout().draw(g);
        g.fill(panelX+1,panelY+1,panelX+panelWidth-1,panelY+panelHeight-1,PANEL);
        g.outline(panelX,panelY,panelWidth,panelHeight,EDGE);
        int captionWidth=panelWidth-14;
        if(font.width(BOLD_TITLE)<=captionWidth)
            g.centeredText(font,BOLD_TITLE,width/2,panelY+6,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(TEXT));
        else
            g.centeredText(font,font.plainSubstrByWidth(TITLE.getString(),captionWidth),width/2,panelY+6,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(TEXT));
        var hint=font.plainSubstrByWidth(Component.translatable(LANG+"hint").getString(),captionWidth);
        g.centeredText(font,hint,width/2,panelY+17,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(HINT));
        g.text(font,"X",xField.getX(),panelY+CAPTION_Y,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(TEXT),true);
        g.text(font,"Y",yField.getX(),panelY+CAPTION_Y,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(TEXT),true);
    }

    private static final class PositionField extends ValidatedEditBox {
        PositionField(Font font,int x,int width,Component label){
            super(font,x,0,width,19,label);
            setBordered(true);
            setMaxLength(20);
            setFilter(v->NumericInput.accepts(v,false));
            setHint(label);
        }
    }
}
