package com.sss.mining;

import com.sss.cryptoeconomy.client.OwnedPanelWidgets;
import com.sss.cryptoeconomy.client.EconomyStyle;
import com.sss.cryptoeconomy.client.MenuNavigationPress;
import com.sss.cryptoeconomy.client.MenuCloseKeys;

import net.minecraft.client.gui.*;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import java.util.List;
import net.minecraft.resources.Identifier;
import static com.sss.mining.Mining.tr;

final class RigScreen extends AbstractContainerScreen<Panel> implements com.sss.cryptoeconomy.client.ShopIconResolution, OwnedPanelWidgets.Owner {
    private final OwnedPanelWidgets ownedPanelWidgets=new OwnedPanelWidgets();
    @Override public OwnedPanelWidgets ownedPanelWidgets(){return ownedPanelWidgets;}

    final Rig r;
    Button run,coin,mods,red,apply;
    EditBox name;
    boolean drop;
    private boolean initializeRecipient=true;
    private static final int COIN_X=28,COIN_Y=16,COIN_WIDTH=56,COIN_BUTTON_HEIGHT=18,COIN_ROW_HEIGHT=14;
    private static final int COIN_LIST_Y=COIN_Y+COIN_BUTTON_HEIGHT;
    private int coinAt(double x,double y){
        double px=x-leftPos-COIN_X,py=y-topPos-COIN_LIST_Y;
        return px>=0&&px<COIN_WIDTH&&py>=0&&py<COIN_ROW_HEIGHT*Rules.COINS.length?(int)(py/COIN_ROW_HEIGHT):-1;
    }
    int selected=-1;
    int screenTicks, progressTick, progressSample;
    float renderPartial;
    Button security;
    private static final Identifier DIGITAL=localGui("button_digital");
    private static final Identifier INVENTORY_SLOTS=Identifier.fromNamespaceAndPath("minecraft","textures/gui/container/inventory.png");
    private boolean upgradesOpen(){return menu.upgrades;}
    private final EconomyStyle.Motion upgradeCloseMotion=new EconomyStyle.Motion();
    private final MenuNavigationPress upgradeCloseNavigation=new MenuNavigationPress(()->minecraft!=null&&minecraft.player!=null&&minecraft.player.containerMenu==menu&&minecraft.gui.screen()==this,()->com.sss.cryptoeconomy.client.GuiInput.held(0));
    private boolean upgradeCloseSent;
    private boolean closingUpgrade(){return upgradesOpen()&&(upgradeCloseNavigation.pending()||upgradeCloseSent);}
    private void queueUpgradeClose(){
        upgradeCloseNavigation.requestClose("close",this::upgradesOpen,this::sendUpgradeClose);
    }
    private void closeUpgradeNow(){upgradeCloseNavigation.closeNow("close",this::upgradesOpen,this::sendUpgradeClose);}
    private void sendUpgradeClose(){
        if(!upgradesOpen()||upgradeCloseSent)return;
        upgradeCloseSent=true;movingWindow=false;request(2);
    }
    private void tickUpgradeClose(){
        if(!upgradesOpen()){upgradeCloseNavigation.cancel();upgradeCloseSent=false;}
        else if(minecraft==null||!minecraft.isWindowActive())upgradeCloseNavigation.cancel();
    }
    private static final int WINDOW_W=156, WINDOW_H=100;
    private static int rememberedWindowX=42,rememberedWindowY=24;
    private int windowX=42,windowY=24;
    private boolean movingWindow;
    private double dragX,dragY;
    private void moveUpgradeWindow(int x,int y){
        windowX=Math.max(-leftPos,Math.min(x,width-leftPos-WINDOW_W));
        windowY=Math.max(-topPos,Math.min(y,height-topPos-WINDOW_H));
        menu.positionUpgradeSlots(windowX,windowY);
    }
    private boolean overUpgradeWindow(double x,double y){
        double u=x-leftPos-windowX,v=y-topPos-windowY;
        return upgradesOpen()&&u>=0&&u<WINDOW_W&&v>=0&&v<WINDOW_H;
    }
    private net.minecraft.world.inventory.Slot popupSlotAt(double x,double y){
        for(int i=9;i<=10;i++){
            var slot=menu.slots.get(i);
            if(isHovering(slot.x,slot.y,16,16,x,y))return slot;
        }
        return null;
    }
    @Override protected boolean hasClickedOutside(double x,double y,int left,int top){
        return !overUpgradeWindow(x,y)&&super.hasClickedOutside(x,y,left,top);
    }
    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent ceInput, double dx, double dy) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(closingUpgrade())return true;
        if(movingWindow&&upgradesOpen()&&button==0){
            moveUpgradeWindow((int)Math.round(x-leftPos-dragX),(int)Math.round(y-topPos-dragY));
            rememberedWindowX=windowX;rememberedWindowY=windowY;
            return true;
        }
        menu.popupHitTest=overUpgradeWindow(x,y);
        try{return super.mouseDragged(ceInput,dx,dy);}
        finally{menu.popupHitTest=false;}
    }
    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent ceInput) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(upgradeCloseNavigation.pending()){if(button==0)upgradeCloseNavigation.releaseClose(closeButton(x-leftPos-windowX,y-topPos-windowY));return true;}
        if(closingUpgrade())return true;
        if(movingWindow&&button==0){movingWindow=false;return true;}
        menu.popupHitTest=overUpgradeWindow(x,y);
        try{return super.mouseReleased(ceInput);}
        finally{menu.popupHitTest=false;}
    }
    private static final int CLOSE_X=6,CLOSE_Y=4,CLOSE_SIZE=12;
    private static final int ROW_TOP=20, ROW_HEIGHT=14;
    private static final int SUPPORT_X=65, SUPPORT_Y=73, SUPPORT_STEP=20, CARD_SIZE=16;
    private static final int[] UPGRADE_COLORS={0xff5eb9e1,0xff75dc9a,0xffb48df2};
    private static final String[] UPGRADE_TYPES={"speed","energy","muffling"};
    private Component accessName(){
        return Component.translatableWithFallback(r.publicAccess?"crypto_mining.security.public":
            "crypto_mining.security.private",r.publicAccess?"Public":"Private");
    }
    private Component upgradeName(int i){return tr("upgrade."+UPGRADE_TYPES[i]);}
    private ItemStack supportedItem(int i){return new ItemStack(Mining.upgradeCard(6+i));}
    private void panel(GuiGraphicsExtractor g,int width,int height){
        for(int i=0;i<2;i++)for(int j=0;j<2;j++)
            g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,BASE,i*width/2,j*height/2,i*(256-width/2),j*(256-height/2),width/2,height/2,256,256);
    }
    private void popupButton(GuiGraphicsExtractor g,Identifier tex,int x,int y,int w,int h,int state){
        for(int i=0;i<2;i++)for(int j=0;j<2;j++)
            g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,tex,x+i*w/2,y+j*h/2,ixUv(i,w),state*20+j*(20-h/2),w/2,h/2,200,60);
    }
    private static int ixUv(int column,int width){return column*(200-width/2);}
    private boolean closeButton(double x,double y){return x>=CLOSE_X&&x<CLOSE_X+CLOSE_SIZE&&y>=CLOSE_Y&&y<CLOSE_Y+CLOSE_SIZE;}
    private static int supportX(int i){return SUPPORT_X+i*SUPPORT_STEP;}
    private static int supportAt(int x,int y){
        if(y<SUPPORT_Y||y>=SUPPORT_Y+CARD_SIZE)return -1;
        for(int i=0;i<UPGRADE_TYPES.length;i++)if(x>=supportX(i)&&x<supportX(i)+CARD_SIZE)return i;
        return -1;
    }
    private static void upgradeGlyph(GuiGraphicsExtractor g,int x,int y,boolean open){
        int ink=open?0xff7c909c:0xffe6f4fb;
        for(int i=0;i<4;i++){
            g.fill(x+8-i,y+5+i,x+10-i,y+6+i,ink);
            g.fill(x+8+i,y+5+i,x+10+i,y+6+i,ink);
        }
        g.fill(x+8,y+7,x+10,y+13,ink);
    }
    private static void closeGlyph(GuiGraphicsExtractor g,int x,int y,int ink){
        for(int i=0;i<5;i++){
            g.fill(x+i,y+i,x+i+1,y+i+1,ink);
            if(i!=2)g.fill(x+4-i,y+i,x+5-i,y+i+1,ink);
        }
    }
    private static void flowArrow(GuiGraphicsExtractor g,int x,int y,int ink,float filled){
        for(int row=0;row<10&&row<filled;row++){
            int half=row<5?1:9-row;
            float fraction=Math.min(1,filled-row);
            if(fraction>=1)g.fill(x+4-half,y+row,x+5+half,y+row+1,ink);
            else{
                g.pose().pushMatrix();
                g.pose().translate((float)(x),(float)(y+row));
                g.pose().scale((float)(1),(float)(fraction));
                g.fill(4-half,0,5+half,1,ink);
                g.pose().popMatrix();
            }
        }
    }
    private void installArrow(GuiGraphicsExtractor g){
        flowArrow(g,138,39,0xff566473,10);
        if(!r.canChangeUpgrades()||progressSample<=0)return;
        float p=Math.min(1f,(progressSample+Math.min(1f,screenTicks-progressTick+renderPartial))/20f);
        flowArrow(g,138,39,0xff65d99e,p*10);
    }
    void window(GuiGraphicsExtractor g,int mx,int my){
        g.pose().pushMatrix();
        // Keep the popup above the rig inventory and below carried items and tooltips.
        g.nextStratum();g.pose().translate((float)(windowX),(float)(windowY));
        g.pose().scale((float)(1),(float)(1));
        g.fill(1,2,WINDOW_W+2,WINDOW_H+3,0x64080d14);
        panel(g,WINDOW_W,WINDOW_H);
        upgradeCloseMotion.update(closeButton(mx,my));
        float push=upgradeCloseNavigation.closeDepression("close",0f);
        popupButton(g,BUTTON,CLOSE_X,CLOSE_Y,CLOSE_SIZE,CLOSE_SIZE,upgradeCloseMotion.hover()>.45f||push>.45f?2:1);
        closeGlyph(g,CLOSE_X+4,CLOSE_Y+3+Math.round(push),0xff23303c);
        String title=tr("upgrades").getString();
        fit(g,title,Math.max(20,78-font.width(title)/2),6,116,0xff404040);
        box(g,6,18,66,50,0xff4c5864,true);
        box(g,72,18,59,50,0xff152329,true);
        box(g,6,69,125,25,0xff566471,true);
        fit(g,tr("upgrade.supported").getString(),10,77,51,0xfff0f3f5);
        for(int i=0;i<UPGRADE_TYPES.length;i++){
            int x=supportX(i);
            g.fill(x-1,SUPPORT_Y-1,x+CARD_SIZE+1,SUPPORT_Y+CARD_SIZE+1,
                supportAt(mx,my)==i?0xffb4c6d3:0xff8797a6);
            g.fill(x,SUPPORT_Y,x+CARD_SIZE,SUPPORT_Y+CARD_SIZE,0xff2b3642);
            g.item(supportedItem(i),x,SUPPORT_Y);
        }
        int row=0;
        if(selected>=0&&r.slot(selected+6).isEmpty())selected=-1;
        for(int i=0;i<UPGRADE_TYPES.length;i++){
            var stack=r.slot(6+i);
            if(stack.isEmpty())continue;
            int y=ROW_TOP+ROW_HEIGHT*row++;
            boolean hovered=mx>=8&&mx<70&&my>=y&&my<y+ROW_HEIGHT;
            boolean picked=i==selected;
            int tint=UPGRADE_COLORS[i];
            g.fill(8,y,70,y+ROW_HEIGHT-1,picked?tint:hovered?0xff5e6f7d:0xff384551);
            g.fill(9,y+1,69,y+ROW_HEIGHT-2,picked?0xff24313f:hovered?0xff495b69:0xff34414d);
            g.fill(9,y+1,11,y+ROW_HEIGHT-2,tint);
            g.pose().pushMatrix();
            g.pose().translate((float)(12),(float)(y+2));
            g.pose().scale((float)(.625f),(float)(.625f));
            g.item(stack,0,0);
            g.pose().popMatrix();
            fit(g,upgradeName(i).getString(),23,y+2,44,0xffedf5f9);
        }
        if(selected<0)fit(g,tr("upgrade.no_selection").getString(),75,22,53,0xffa5bcc6);
        else{
            int slot=6+selected;
            fit(g,upgradeName(selected).getString(),75,22,53,UPGRADE_COLORS[selected]);
            fit(g,tr("upgrade.count",r.slot(slot).getCount(),r.upgradeLimit(slot)).getString(),75,31,53,0xffb2efcc);
            String multiplier=upgradeEffect(selected);
            if(!multiplier.isEmpty()){
                var number=Component.literal(multiplier);
                int color=slot==UpgradeCard.FIRST?MiningSpeedTiers.effectColor(r.upgrades(slot)):0;
                if(color!=0)number.withStyle(style->style.withColor(color));
                fit(g,tr("upgrade.effect",number),75,40,53,0xffb2efcc);
            }
        }
        boolean removeEnabled=selected>=0&&r.canChangeUpgrades();
        boolean hot=removeEnabled&&mx>=73&&mx<129&&my>=54&&my<66;
        int green=!removeEnabled?0xff537f67:hot?0xffb6ffcf:0xff62e69b;
        popupButton(g,DIGITAL,73,54,56,12,!removeEnabled?0:hot?2:1);
        String removeText=tr("upgrade.remove").getString();
        int textWidth=Math.min(50,font.width(removeText));
        fit(g,removeText,73+(56-textWidth)/2,56,50,green);
        installArrow(g);
        flowArrow(g,138,60,0xff566473,10);
        for(int i=0;i<2;i++){
            int y=19+i*55;
            box(g,134,y-1,18,18,0xff56616d,true);
            var stack=menu.slots.get(9+i).getItem();
            if(stack.isEmpty()){
                int color=0xff8493a3,px=139,py=y+4;
                g.outline(px,py,8,8,color);
                g.fill(px+2,py+3,px+6,py+4,color);
                g.fill(px+2,py+5,px+5,py+6,color);
            }
            // Staging items (including quick-craft previews) are drawn once by the native slot extractor.
        }
        g.pose().popMatrix();
    }
    RigScreen(Panel m,Inventory inv,Component title){
        super(m,inv,title,240,218);r=m.rig;
    }
    void request(int action){
        Wire.request(new Wire.Request(menu.containerId,action,name.getValue()));
    }
    private static Identifier localGui(String path){return Mining.id("textures/gui/compat/"+path+".png");}
    static final Identifier HOLDER=localGui("holder_right"),BUTTON=localGui("button"),BASE=localGui("base");
    static final Identifier[] RED={localGui("redstone_control_disabled"),localGui("redstone_control_high"),localGui("redstone_control_low")};
    static final Identifier PUBLIC=localGui("public"),PRIVATE=localGui("private");
    static final Identifier CHECK=localGui("button/checkmark"),DOWN=localGui("button/down"),
        ON=localGui("button/toggle"),OFF=localGui("button/toggle_flipped");
    Button add(int x,int y,int w,int a){
        return addRenderableWidget(new Button(leftPos+x,topPos+y,w,18,Component.empty(),
            b->{if(a==-1)drop=!drop;else request(a);},label->label.get()){
            public void extractContents(GuiGraphicsExtractor g,int mx,int my,float pt){
                boolean lit=active&&isHovered;
                int bx=getX(),by=getY(),v=!active&&a!=21?0:lit?40:20;
                if(a==1||a==2||a==21){
                    int tint=a==1?0xffff384d:a==21?0xffffad70:0xffffffff;
                    g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,HOLDER,bx-4,by-4,0,0,26,4,26,9,tint);
                    g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,HOLDER,bx-4,by,0f,4f,26,18,26,1,26,9,tint);
                    g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,HOLDER,bx-4,by+18,0,5,26,4,26,9,tint);

                }
                for(int i=0;i<2;i++)for(int j=0;j<2;j++)
                    g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,BUTTON,bx+i*w/2,by+j*9,i*(200-w/2),v+j*11,w/2,9,200,60);
                if(a==2){
                    upgradeGlyph(g,bx,by,upgradesOpen());
                }else{
                    var icon=switch(a){
                        case 1->RED[r.mode];case 21->r.publicAccess?PUBLIC:PRIVATE;case 12->CHECK;case -1->DOWN;
                        default->r.enabled?ON:OFF;
                    };
                    int size=a==12?12:a==-1?14:18;
                    int tint=a==12&&!isHovered?0xff99b3ad:0xffffffff;
                    g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,icon,bx+(a==-1?w-16:(w-size)/2),by+(18-size)/2,0,0,size,size,size,size,tint);

                }
                if(a==-1)g.text(font,getMessage(),bx+6,by+5,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(active?0xffffffff:0xffaaaaaa));
            }
        });
    }
    @Override protected void rebuildWidgets(){
        boolean restoreRecipientFocus=name!=null&&name.isFocused();
        super.rebuildWidgets();
        if(restoreRecipientFocus&&!r.enabled&&!upgradesOpen()&&!drop)setFocused(name);
    }
    @Override protected void init(){
        upgradeCloseNavigation.cancel();if(!upgradesOpen())upgradeCloseSent=false;
        ownedPanelWidgets.begin(children());
        try{
            super.init();
            moveUpgradeWindow(rememberedWindowX,rememberedWindowY);
            if(name==null){
                name=new EditBox(font,leftPos+10,topPos+90,104,14,tr("recipient",""));
                name.setMaxLength(16);name.setHint(tr("recipient",""));
                name.setResponder(value->{if(!value.isEmpty())initializeRecipient=false;});
            }else{
                // Reuse the edit box so resizing keeps the draft, caret and selection.
                name.setX(leftPos+10);name.setY(topPos+90);
            }
            addRenderableWidget(name);
            coin=add(COIN_X,COIN_Y,COIN_WIDTH,-1);run=add(214,88,18,0);
            mods=add(244,10,18,2);security=add(244,37,18,21);red=add(244,182,18,1);apply=add(117,88,18,12);
            apply.setMessage(tr("apply"));
            mods.setMessage(tr("upgrades"));
            update();
        }finally{
            ownedPanelWidgets.finish(children(),leftPos,topPos,imageWidth,imageHeight);
        }
    }
    void update(){
        if(initializeRecipient&&!r.name.isEmpty()){
            initializeRecipient=false;
            name.setValue(r.name);
        }
        if(progressSample!=menu.progress){progressSample=menu.progress;progressTick=screenTicks;}
        security.setMessage(accessName());
        var access=accessName().copy().withStyle(r.publicAccess?net.minecraft.ChatFormatting.GREEN:net.minecraft.ChatFormatting.RED);
        security.setTooltip(Tooltip.create(tr("security.tooltip",access)));
        security.active=menu.canManageSecurity&&!upgradesOpen();
        run.setMessage(tr(r.enabled?"stop":"start"));
        run.setTooltip(Tooltip.create(run.getMessage()));
        coin.setMessage(Component.literal(Rules.COINS[r.coin]));
        red.setMessage(tr("mode"+r.mode));
        red.setTooltip(Tooltip.create(tr("mode"+r.mode)));
        mods.active=!upgradesOpen();
        mods.setTooltip(upgradesOpen()?null:Tooltip.create(tr("upgrades")));
        apply.visible=!upgradesOpen();
        if(upgradesOpen()){
            security.setTooltip(null);run.setTooltip(null);red.setTooltip(null);
        }
        if(r.enabled||upgradesOpen())drop=false;
        if(upgradesOpen()){name.setFocused(false);setFocused(null);}
        else{selected=-1;movingWindow=false;}
        run.active=red.active=!upgradesOpen();
        name.active=!upgradesOpen();
        name.setEditable(!r.enabled&&!upgradesOpen());
        coin.active=apply.active=!r.enabled&&!upgradesOpen();
    }
    protected void containerTick(){tickUpgradeClose();screenTicks++;}
    public boolean keyPressed(net.minecraft.client.input.KeyEvent ceInput) {int key=ceInput.key(),scan=ceInput.keycode(),mods=ceInput.modifiers();
        boolean escape=key==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE;
        boolean inventory=MenuCloseKeys.inventory(minecraft,ceInput);
        boolean focusedText=name!=null&&name.isFocused()||MenuCloseKeys.textFocused(this);
        if(upgradesOpen()&&upgradeCloseSent){if(escape||inventory)MenuCloseKeys.accept(key);return true;}
        if(upgradesOpen()&&(escape||inventory&&!focusedText)){
            if(MenuCloseKeys.accept(key))closeUpgradeNow();
            return true;
        }
        if(closingUpgrade())return true;
        if(drop){
            // Do not pass inventory hotkeys through the dropdown to covered slots.
            if(escape&&MenuCloseKeys.accept(key))drop=false;
            return true;
        }
        if(name.isFocused()&&!escape){
            if(key==257)request(12);
            else name.keyPressed(ceInput);
            return true;
        }
        if((escape||inventory&&!focusedText)&&!MenuCloseKeys.accept(key))return true;
        return super.keyPressed(ceInput);
    }
    private String upgradeEffect(int type){
        int n=r.upgrades(6+type);
        int percent=switch(type){
            case 0->100+n*Rules.speed.get();
            case 1->Math.max(1,100-n*Rules.saving.get());
            default->0;
        };
        return type==2?"":java.math.BigDecimal.valueOf(percent,2).stripTrailingZeros().toPlainString()+"x";
    }
    private int upgradeAt(double x,double y){
        if(x<8||x>=70||y<ROW_TOP||y>=ROW_TOP+UPGRADE_TYPES.length*ROW_HEIGHT)return -1;
        int row=(int)(y-ROW_TOP)/ROW_HEIGHT;
        for(int i=0;i<UPGRADE_TYPES.length;i++)if(!r.slot(i+6).isEmpty()&&row--==0)return i;
        return -1;
    }
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent ceInput, boolean ceDouble) {double x=ceInput.x(),y=ceInput.y(); int b=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(closingUpgrade())return true;
        if(upgradesOpen()){
            double u=x-leftPos-windowX,v=y-topPos-windowY;
            if(closeButton(u,v)){if(b==0)queueUpgradeClose();return true;}
            if(b==0&&u>=0&&u<WINDOW_W&&v>=0&&v<18){movingWindow=true;dragX=u;dragY=v;return true;}
            if(u>=73&&u<129&&v>=54&&v<66&&selected>=0){
                if(b==0&&r.canChangeUpgrades())request((net.minecraft.client.Minecraft.getInstance().hasShiftDown()?33:30)+selected);return true;
            }
            if(u>=6&&u<72&&v>=18&&v<68){
                if(b==0)selected=upgradeAt(u,v);
                return true;
            }
            if(overUpgradeWindow(x,y)){
                hoveredSlot=popupSlotAt(x,y);
                if(hoveredSlot==null)return true;
                menu.popupHitTest=true;
                try{return super.mouseClicked(ceInput,ceDouble);}
                finally{menu.popupHitTest=false;}
            }
        }
        if(drop){
            int i=coinAt(x,y);
            if(b==0&&i>=0)request(3+i);
            drop=false;return true;
        }
        return super.mouseClicked(ceInput,ceDouble);
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double amount){return closingUpgrade()||super.mouseScrolled(x,y,horizontal,amount);}
    @Override public boolean charTyped(net.minecraft.client.input.CharacterEvent input){return closingUpgrade()||super.charTyped(input);}
    @Override public void removed(){upgradeCloseNavigation.cancel();super.removed();}
    void box(GuiGraphicsExtractor g,int x,int y,int w,int h,int fill,boolean inset){
        g.fill(x,y,x+w,y+h,inset?0xff444b54:0xfff0f3f5);
        g.fill(x+1,y+1,x+w,y+h,inset?0xffeff5f5:0xff424952);
        g.fill(x+1,y+1,x+w-1,y+h-1,fill);
    }
    @Override public void extractBackground(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float partial){
        renderPartial=partial;
        // Match native container screens: transparent in-world gradient before the panel, not over it.
        super.extractBackground(graphics,mouseX,mouseY,partial);
        renderBg(graphics,partial,mouseX,mouseY);
    }
    private void renderBg(GuiGraphicsExtractor g,float pt,int mx,int my){
        g.pose().pushMatrix();g.pose().translate((float)(leftPos),(float)(topPos));
        panel(g,240,218);
        box(g,7,16,10,61,0xff15242b,true);
        int height=(int)Math.min(57,57L*r.io.energy/r.capacity());
        g.fill(9,75-height,15,75,0xff42d780);g.fill(10,75-height,11,75,0xff9bf3ab);
        for(int y=23;y<75;y+=7)g.fill(9,y,12,y+1,0x990c2424);
        box(g,89,16,144,61,0xff152329,true);
        // Use the ordinary inventory slot tile, not a darker imitation. Slot behavior stays in Panel.
        for(var slot:menu.slots)
            if(slot.isActive()&&slot.index!=9&&slot.index!=10)
                g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,INVENTORY_SLOTS,slot.x-1,slot.y-1,7,83,18,18,256,256);
        g.pose().popMatrix();
    }
    private void fit(GuiGraphicsExtractor g,Component text,int x,int y,int max,int color){
        float scale=Math.min(1f,(float)max/Math.max(1,font.width(text)));
        g.pose().pushMatrix();g.pose().translate((float)(x),(float)(y));g.pose().scale((float)(scale),(float)(scale));
        g.text(font,text,0,0,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(color),false);g.pose().popMatrix();
    }
    void fit(GuiGraphicsExtractor g,String text,int x,int y,int max,int color){
        float scale=Math.min(1f,(float)max/Math.max(1,font.width(text)));
        g.pose().pushMatrix();g.pose().translate((float)(x),(float)(y));g.pose().scale((float)(scale),(float)(scale));
        g.text(font,text,0,0,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(color),false);g.pose().popMatrix();
    }
    protected void extractLabels(GuiGraphicsExtractor g,int x,int y){
        String heading=title.getString();
        fit(g,heading,Math.max(8,(imageWidth-font.width(heading))/2),5,224,r.asic()?0xff805817:0xff21633d);
        fit(g,playerInventoryTitle.getString(),39,127,155,0xff454545);
        int color=r.status==5?0xff095b38:r.status>=3?0xff885100:0xff872424;
        fit(g,tr("state"+Math.max(0,r.status)).getString(),9,108,220,color);
        if(menu.queued)fit(g,tr("pending").getString(),9,117,220,0xff543e26);
        int count=r.count;
        var rate=MiningRateDisplay.forTenSeconds(Rules.rate(r.coin),r.hash);
        String period=tr("ten_seconds").getString();
        String[] lines={java.math.BigDecimal.valueOf(r.hash,2).stripTrailingZeros().toPlainString()+" MH/s"+(r.asic()?"":"     "+count+"/6 "+(r.serverRack()?tr("modules").getString():"GPU")),
            (r.status==5?r.power:0)+" FE/t",
            MiningRateDisplay.coin(rate)+" "+Rules.COINS[r.coin]+period,
            Client.usdForTenSeconds(r.coin,rate)+" USDT"+period,tr("next",Math.max(0,Rules.seconds.get()-r.progress/20)).getString()};
        for(int i=0;i<5;i++)fit(g,lines[i],95,20+11*i,132,i==2?0xff73f5b1:0xffcee0ea);
        int c=!name.getValue().equalsIgnoreCase(r.name)?0xff606a72:new int[]{0xffbb2626,0xffecbd38,0xff149955}[menu.online];
        fit(g,run.getMessage().getString(),150,93,61,0xff29333f);
        g.fill(138,94,144,100,c);
        if(r.asic()){
            g.pose().pushMatrix();
            g.pose().translate((float)(42),(float)(41));
            g.pose().scale((float)(1.75f),(float)(1.75f));
            g.item(new net.minecraft.world.item.ItemStack(r.getBlockState().getBlock()),0,0);
            g.pose().popMatrix();
        }
    }
    private static boolean stagingSlot(net.minecraft.world.inventory.Slot slot){return slot.index==9||slot.index==10;}
    @Override protected void extractSlots(GuiGraphicsExtractor graphics,int mouseX,int mouseY){
        // The base inventory must finish in the lower stratum. Popup staging slots are handled later.
        for(var slot:menu.slots)if(slot.isActive()&&!stagingSlot(slot))super.extractSlot(graphics,slot,mouseX,mouseY);
    }
    private static final Identifier SLOT_HIGHLIGHT_BACK=Identifier.withDefaultNamespace("container/slot_highlight_back");
    private static final Identifier SLOT_HIGHLIGHT_FRONT=Identifier.withDefaultNamespace("container/slot_highlight_front");
    private void popupHighlight(GuiGraphicsExtractor g,net.minecraft.world.inventory.Slot slot,Identifier texture){
        if(slot!=null&&stagingSlot(slot)&&slot.isHighlightable())
            g.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,texture,slot.x-4,slot.y-4,24,24);
    }
    @Override public void extractContents(GuiGraphicsExtractor g,int mx,int my,float pt){
        // Native extraction submits labels, all ordinary slots and highlights first. A new stratum
        // then covers them with the draggable window; native carried-item extraction still follows.
        super.extractContents(g,mx,my,pt);
        if(upgradesOpen()){
            if(overUpgradeWindow(mx,my))hoveredSlot=popupSlotAt(mx,my);
            g.pose().pushMatrix();
            g.pose().translate((float)leftPos,(float)topPos);
            window(g,mx-leftPos-windowX,my-topPos-windowY);
            g.nextStratum();
            popupHighlight(g,hoveredSlot,SLOT_HIGHLIGHT_BACK);
            for(int i=9;i<=10;i++){
                var slot=menu.slots.get(i);
                if(slot.isActive())super.extractSlot(g,slot,mx,my);
            }
            popupHighlight(g,hoveredSlot,SLOT_HIGHLIGHT_FRONT);
            g.pose().popMatrix();
        }else if(drop){
            hoveredSlot=null;
            extractCoinDropdown(g,mx,my);
        }
    }
    private void extractCoinDropdown(GuiGraphicsExtractor g,int mx,int my){
        g.pose().pushMatrix();g.nextStratum();g.pose().translate((float)(leftPos+COIN_X),(float)(topPos+COIN_LIST_Y));
        int hot=coinAt(mx,my),listHeight=COIN_ROW_HEIGHT*Rules.COINS.length;
        for(int i=0;i<Rules.COINS.length;i++){
            int y=i*COIN_ROW_HEIGHT;
            g.fill(0,y,COIN_WIDTH,y+COIN_ROW_HEIGHT,i==hot?0xff31535b:i==r.coin?0xff223d43:0xff17242b);
            g.text(font,Rules.COINS[i],6,y+3,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(i==r.coin?0xff95e6ce:0xffe6f4fb),false);
        }
        g.outline(0,0,COIN_WIDTH,listHeight,0xff427a70);
        g.pose().popMatrix();
    }
    @Override protected void extractTooltip(GuiGraphicsExtractor g,int x,int y) {}
    public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float pt){
        if(!upgradesOpen()){upgradeCloseNavigation.cancel();upgradeCloseSent=false;}
        renderPartial=pt;
        super.extractRenderState(g,mx,my,pt);
        if(overUpgradeWindow(mx,my)){
            // The modal slot selection is resolved after the lower inventory extraction.
            hoveredSlot=popupSlotAt(mx,my);
            int u=mx-leftPos-windowX,v=my-topPos-windowY;
            int index=upgradeAt(u,v),supported=supportAt(u,v);
            if(index>=0){
                int slot=6+index;
                g.setComponentTooltipForNextFrame(font,List.of(upgradeName(index),
                    tr("upgrade.count",r.slot(slot).getCount(),r.upgradeLimit(slot))),mx,my);
            }else if(closeButton(u,v)){
                g.setTooltipForNextFrame(font,tr("upgrade.close"),mx,my);
            }else if(supported>=0){
                var title=supportedItem(supported).getHoverName().copy().withStyle(net.minecraft.ChatFormatting.YELLOW);
                g.setComponentTooltipForNextFrame(font,List.of(title,tr("upgrade."+UPGRADE_TYPES[supported]+".description")),mx,my);
            }else if(u>=73&&u<129&&v>=54&&v<66)g.setTooltipForNextFrame(font,tr("upgrade.remove_hint"),mx,my);
            else super.extractTooltip(g,mx,my);
        }else if(drop){
            hoveredSlot=null;
        }else if(isHovering(7,16,10,61,mx,my)){
            int cap=r.capacity(),e=r.io.energy;
            g.setComponentTooltipForNextFrame(font,List.of(Component.literal(e+" / "+cap+" FE"),Component.literal((r.status==5?r.power:0)+" FE/t"),Component.literal(100L*e/cap+"%")),mx,my);
        }else super.extractTooltip(g,mx,my);
    }
}