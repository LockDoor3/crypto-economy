package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.client.OwnedPanelWidgets;

import com.sss.cryptoeconomy.client.EconomyStyle;
import com.sss.gambling.GamblingTheme;
import net.minecraft.util.Util;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid=CryptoEconomy.ID,value=Dist.CLIENT)
public final class MarketInterfaceScreen extends AbstractContainerScreen<MarketInterfaceMenu> implements com.sss.cryptoeconomy.client.ShopIconResolution, OwnedPanelWidgets.Owner {
    private final OwnedPanelWidgets ownedPanelWidgets=new OwnedPanelWidgets();
    @Override public OwnedPanelWidgets ownedPanelWidgets(){return ownedPanelWidgets;}

    private Button sale,buy,less,more;
    private MarketInterfaceLayout layout;
    private final MarketSaleAnimation saleAnimation=new MarketSaleAnimation();
    private final MarketSaleAnimation purchaseAnimation=new MarketSaleAnimation();
    private long frameTime;
    MarketInterfaceScreen(MarketInterfaceMenu menu,Inventory inventory,Component title){
        super(menu,inventory,title,MarketInterfaceLayout.WIDTH,menu.advanced?232:209);
    }
    @SubscribeEvent public static void register(RegisterMenuScreensEvent event){
        {
            event.register(CryptoEconomy.MARKET_MENU.get(),MarketInterfaceScreen::new);
            event.register(CryptoEconomy.ADVANCED_MARKET_MENU.get(),MarketInterfaceScreen::new);
        }
    }
    @Override protected void init(){
        ownedPanelWidgets.begin(children());
        try{
            super.init();
            int lanes=MarketSlotLayout.lanes(menu.advanced);
            var inputFirst=menu.slots.get(0);
            var inputLast=menu.slots.get(lanes-1);
            var outputFirst=menu.slots.get(lanes);
            var outputLast=menu.slots.get(2*lanes-1);
            var inventoryFirst=menu.slots.get(2*lanes+1);
            layout=MarketInterfaceLayout.fromSlots(inputFirst.x,inputLast.x,outputFirst.x,outputLast.x,
                    Math.max(inputLast.y,outputLast.y),inventoryFirst.y);
            sale=toggle(layout.sellX(),"sell_off",MarketInterfaceEntity.SELL);
            buy=toggle(layout.buyX(),"buy_off",MarketInterfaceEntity.BUY);
            less=stockControl(layout.lessX(),"less",false,MarketInterfaceEntity.LESS);
            more=stockControl(layout.moreX(),"more",true,MarketInterfaceEntity.MORE);
            refresh();
        }finally{
            ownedPanelWidgets.finish(children(),leftPos,topPos,imageWidth,imageHeight);
        }
    }
    private Button toggle(int x,String name,int action){
        return addRenderableWidget(EconomyStyle.widget(leftPos+x,topPos+layout.toggleY(),
                MarketInterfaceLayout.TOGGLE_WIDTH,MarketInterfaceLayout.BUTTON_HEIGHT,label(name),
                b->pressControl(action)));
    }
    private Button stockControl(int x,String name,boolean plus,int action){
        return addRenderableWidget(new Button(leftPos+x,topPos+layout.stockY(),
                MarketInterfaceLayout.STOCK_WIDTH,MarketInterfaceLayout.BUTTON_HEIGHT,label(name),
                b->pressControl(action),narration->narration.get()){
            private final EconomyStyle.Motion motion=new EconomyStyle.Motion();

            @Override public void onPress(net.minecraft.client.input.InputWithModifiers ceInput) {
                motion.press();
                super.onPress(ceInput);
            }

            @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float partialTick){
                motion.update(active&&isHoveredOrFocused());
                float press=motion.depression();
                int ink=GamblingTheme.economyButton(g,getX(),getY(),getWidth(),getHeight(),
                        active,false,motion.hover(),press,0);
                int depth=EconomyStyle.buttonDepth(getWidth(),getHeight());
                int travel=active?Math.round(press*Math.max(0,depth-(EconomyStyle.theme().light()?0:1))):0;
                // Draw both signs on the same pixel center; their translations remain available to narration.
                int cx=getX()+getWidth()/2,cy=getY()+(getHeight()-depth)/2+travel;
                g.fill(cx-3,cy-1,cx+3,cy+1,ink);
                if(plus)g.fill(cx-1,cy-3,cx+1,cy+3,ink);
            }
        });
    }
    private void pressControl(int id){
        if(minecraft==null||minecraft.gameMode==null)return;
        int action=id;
        if(net.minecraft.client.Minecraft.getInstance().hasShiftDown()){
            if(id==MarketInterfaceEntity.MORE)action=MarketInterfaceEntity.MAX_STOCK;
            if(id==MarketInterfaceEntity.LESS)action=MarketInterfaceEntity.MIN_STOCK;
        }
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action);
    }
    private void refresh(){
        sale.setMessage(label(menu.setting(0)!=0?"sell_on":"sell_off"));
        buy.setMessage(label(menu.setting(1)!=0?"buy_on":"buy_off"));
        buy.active=menu.hasTemplate();
        less.active=more.active=menu.mayAdjustStock();
    }
    @Override protected void containerTick(){super.containerTick();refresh();}
    private static Component label(String leaf,Object... args){return Component.translatable("crypto_economy.market."+leaf,args);}
    private void centered(GuiGraphicsExtractor g,Component text,int x,int y,int color){
        if(font.width(text)>imageWidth-16)text=Component.literal(font.plainSubstrByWidth(text.getString(),imageWidth-22)+"…");
        EconomyStyle.label(g,font,text,leftPos+x-font.width(text)/2,topPos+y,color);
    }
    // The inherited render() calls this hook before slots/widgets; skip its duplicate vanilla menu tint.
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float partial) {}

    private void renderBg(GuiGraphicsExtractor g,float delta,int mouseX,int mouseY){
        var theme=EconomyStyle.theme();
        if(!MarketTradePlateLayout.compact(topPos)) drawTradePlate(g,frameTime);
        EconomyStyle.window(g,leftPos,topPos,imageWidth,imageHeight);
        // The menu owns every hitbox. Draw its border from the same coordinates on both tiers.
        for(var slot:menu.slots)cell(g,slot.x-1,slot.y-1,theme);
        centered(g,title,108,MarketTradePlateLayout.titleOffset(topPos),theme.text());
        centered(g,label("input"),layout.inputCenter(),30,theme.muted());
        centered(g,label("sample"),108,menu.advanced?46:30,theme.muted());
        centered(g,label("output"),layout.outputCenter(),30,theme.muted());
        centered(g,label("target",menu.setting(2)),108,
                layout.stockY()+(MarketInterfaceLayout.BUTTON_HEIGHT-font.lineHeight)/2,theme.text());
        String hint=hintKey();
        if(hint!=null){
            Component full=label(hint);
            Component brief=label(hint+"_short");
            centered(g,font.width(full)<=imageWidth-16?full:brief,108,hintOffset(),menu.showSampleWarning()?theme.negative():theme.muted());
        }
    }
    private String hintKey(){
        if(menu.showSampleWarning())return "sample_unresearched";
        return switch(menu.buyStatus()){
            case 1->"unfunded";
            case 2->"blocked";
            case 3->"unavailable";
            case MarketInterfaceEntity.TRADE_HELD->"recovery_hold";
            default->menu.hasTemplate()?null:"choose";
        };
    }
    private int hintOffset(){return layout.hintY(font.lineHeight);}
    private void cell(GuiGraphicsExtractor g,int x,int y,EconomyStyle.Palette theme){
        int left=leftPos+x,top=topPos+y;
        g.fill(left,top,left+18,top+18,theme.border());
        g.fill(left+1,top+1,left+17,top+17,theme.inset());
        if(theme.light()){
            // Single-pixel lower/right rim keeps adjacent inventory cells distinct.
            int rim=theme.button();
            g.fill(left+1,top+17,left+18,top+18,rim);
            g.fill(left+17,top+1,left+18,top+17,rim);
        }
    }
    @Override protected void extractLabels(GuiGraphicsExtractor g,int mouseX,int mouseY){}
    @Override protected void extractTooltip(GuiGraphicsExtractor g,int x,int y) {}

    @Override public void extractRenderState(GuiGraphicsExtractor g,int mouseX,int mouseY,float delta){
        frameTime=Util.getMillis();
        saleAnimation.add(menu.takeTradeNotice(false),frameTime);
        purchaseAnimation.add(menu.takeTradeNotice(true),frameTime);
        
        extractBlurredBackground(g);
        EconomyStyle.worldBackdrop(g,width,height);
        renderBg(g,delta,mouseX,mouseY);
        super.extractRenderState(g,mouseX,mouseY,delta);
        drawTradeNotice(g,frameTime);
        String hint=hintKey();
        var sample=menu.sampleSlot();
        int slotX=leftPos+sample.x,slotY=topPos+sample.y;
        if(menu.showSampleWarning()&&mouseX>=slotX-1&&mouseX<slotX+17&&mouseY>=slotY-1&&mouseY<slotY+17){
            g.setTooltipForNextFrame(font,font.split(label("sample_unresearched"),Math.max(1,Math.min(imageWidth-16,width-16))),mouseX,mouseY);
            return;
        }
        int hintY=topPos+hintOffset();
        if(hint!=null&&mouseX>=leftPos+8&&mouseX<leftPos+imageWidth-8
                &&mouseY>=hintY&&mouseY<hintY+font.lineHeight){
            Component full=label(hint);
            if(font.width(full)>imageWidth-16){
                g.setTooltipForNextFrame(font,font.split(full,Math.min(imageWidth-16,width-16)),mouseX,mouseY);
                return;
            }
        }
        super.extractTooltip(g,mouseX,mouseY);
    }
    private int tradeAlpha(long now){
        return Math.max(saleAnimation.alpha(now),purchaseAnimation.alpha(now));
    }
    private void drawTradeNotice(GuiGraphicsExtractor g,long now){
        int credit=saleAnimation.alpha(now), debit=purchaseAnimation.alpha(now);
        if(Math.max(credit,debit)<8)return;
        if(MarketTradePlateLayout.compact(topPos)) drawTradePlate(g,now);
        int x=leftPos+imageWidth/2, y=MarketTradePlateLayout.plateY(topPos)+2;
        int available=tradePlateWidth(now)-14;
        var theme=EconomyStyle.theme();
        if(credit>=8&&debit>=8){
            drawTradeAmount(g,saleAnimation,false,now,x-available/4-2,y,available/2-5,theme.positive(),credit);
            drawTradeAmount(g,purchaseAnimation,true,now,x+available/4+2,y,available/2-5,theme.negative(),debit);
        }else if(credit>=8){
            drawTradeAmount(g,saleAnimation,false,now,x,y,available,theme.positive(),credit);
        }else{
            drawTradeAmount(g,purchaseAnimation,true,now,x,y,available,theme.negative(),debit);
        }
    }
    private void drawTradeAmount(GuiGraphicsExtractor g,MarketSaleAnimation animation,boolean purchase,long now,
            int x,int y,int available,int color,int alpha){
        String amount=MarketSaleAnimation.label(animation.cents(now),purchase);
        float scale=Math.min(1f,(float)available/Math.max(1,font.width(amount)));
        g.pose().pushMatrix();
        g.pose().translate((float)(x),(float)(y));
        g.pose().scale((float)(scale),(float)(scale));
        g.text(font,amount,-font.width(amount)/2,0,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(EconomyStyle.alpha(color,alpha)),!EconomyStyle.theme().light());
        g.pose().popMatrix();
    }
    private int tradePlateWidth(long now){
        int credit=saleAnimation.alpha(now)>=8?font.width(MarketSaleAnimation.label(saleAnimation.target(),false)):0;
        int debit=purchaseAnimation.alpha(now)>=8?font.width(MarketSaleAnimation.label(purchaseAnimation.target(),true)):0;
        int text=credit>0&&debit>0?2*Math.max(credit,debit)+10:Math.max(credit,debit);
        return Math.min(imageWidth-16,Math.max(100,text+16));
    }
    private void drawTradePlate(GuiGraphicsExtractor g,long now){
        int alpha=tradeAlpha(now);
        if(alpha<8)return;
        var theme=EconomyStyle.theme();
        int w=tradePlateWidth(now), x=leftPos+(imageWidth-w)/2;
        int color=EconomyStyle.mix(theme.window(),0xFF000000,theme.light()?0.09f:0.14f);
        EconomyStyle.panel(g,x,MarketTradePlateLayout.plateY(topPos),w,MarketTradePlateLayout.HEIGHT,EconomyStyle.alpha(color,alpha),0);
    }
}
