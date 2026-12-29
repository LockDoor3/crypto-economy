package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.client.OwnedPanelWidgets;

import com.sss.cryptoeconomy.CryptoEconomy;
import com.sss.cryptoeconomy.client.BalanceMotion;
import com.sss.cryptoeconomy.client.EconomyStyle;
import com.sss.cryptoexchange.client.CompactAmounts;
import com.sss.cryptoexchange.economy.RealtyAccess;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Local-world entry check. Only the dedicated confirmation control can request a payment. */
public final class RealtyAccessScreen extends Screen implements OwnedPanelWidgets.Owner {
    private final OwnedPanelWidgets ownedPanelWidgets=new OwnedPanelWidgets();
    @Override public OwnedPanelWidgets ownedPanelWidgets(){return ownedPanelWidgets;}

    private final com.sss.cryptoeconomy.client.MenuNavigationPress menuNavigation = new com.sss.cryptoeconomy.client.MenuNavigationPress(
            () -> minecraft != null && minecraft.gui.screen() == this && !com.sss.cryptoeconomy.client.UiEditBridge.previewing(this),()->com.sss.cryptoeconomy.client.GuiInput.held(0));
    private static final Identifier HOUSE = Identifier.fromNamespaceAndPath(CryptoEconomy.ID,
            "textures/gui/laptop_apps/realty.png");
    private static final int GOLD = 0xffdfbd57, POLL_TICKS = 40, TIMEOUT_TICKS = 240;
    private final Screen laptop;
    private Layout layout;
    private View view;
    private final BalanceMotion balanceMotion = new BalanceMotion();
    private Button close, back, pay, orders, refresh;
    private int revision, ticks, started;
    private boolean checking, confirming;
    private String notice;

    private record View(RealtyAccess.Status status, boolean hasOrders) {}
    private record Reply(View view, String code) {}
    private record Layout(int x,int y,int w,int h,boolean tight) {
        static Layout calculate(int width,int height) {
            if(width<186||height<176)return null;
            int w=Math.min(326,width-12), h=Math.min(248,height-12);
            return new Layout((width-w)/2,(height-h)/2,w,h,w<224||h<218);
        }
        int pad(){return tight?10:17;}
        int buttonH(){return tight?16:19;}
        int bodyY(){return y+(tight?35:43);}
        int heroH(){return tight?36:78;}
        int footerY(){return y+h-(tight?10:14)-buttonH();}
        int orderY(){return footerY()-buttonH()-4;}
    }

    public RealtyAccessScreen(Screen laptop) {
        super(t("title"));
        this.laptop=laptop;
    }

    private static Component t(String key,Object... values) {
        return Component.translatable("crypto_economy.realty."+key,values);
    }

    private static String money(BigInteger cents) {
        return CompactAmounts.moneyFull(new BigDecimal(cents,2))+" USDT";
    }

    @Override public boolean isPauseScreen(){return false;}

    @Override protected void init(){
        ownedPanelWidgets.begin(children());
        try{
            menuNavigation.cancel();
            layout=Layout.calculate(width,height);
            if(layout!=null){
                var l=layout;
                int pad=l.pad(), left=l.x()+pad, right=l.x()+l.w()-pad, foot=l.footerY(), h=l.buttonH();
                int half=(right-left-6)/2, actionX=left+half+6, actionW=right-actionX;
                Component closeLabel=t("back");
                close=addRenderableWidget(new Button(l.x()+l.w()-EconomyStyle.HEADER_RIGHT-EconomyStyle.HEADER_CLOSE_WIDTH,
                        l.y()+EconomyStyle.HEADER_TOP,EconomyStyle.HEADER_CLOSE_WIDTH,EconomyStyle.HEADER_HEIGHT,
                        closeLabel,b->menuNavigation.requestClose("close",()->!confirming,this::onClose),narration->narration.get()){
                    private final EconomyStyle.Motion motion=new EconomyStyle.Motion();
                    @Override public void onPress(net.minecraft.client.input.InputWithModifiers ceInput){
                if(ceInput instanceof net.minecraft.client.input.MouseButtonEvent){motion.press();super.onPress(ceInput);}else menuNavigation.closeNow("close",()->!confirming,RealtyAccessScreen.this::onClose);
            }
                    @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float partial){
            try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"widget",getX(),getY(),getWidth(),getHeight())) {
                        motion.update(active&&isHoveredOrFocused());
                        EconomyStyle.headerClose(g,getX(),getY(),getWidth(),getHeight(),
                                active,motion.hover(),menuNavigation.closeDepression("close",motion.depression()));
                
            }}
                });
                back=addRenderableWidget(EconomyStyle.navigationWidget(left,foot,half,h,t("back"),b->menuNavigation.request("back",()->!confirming,this::onClose),()->menuNavigation.pressed("back")));
                pay=addRenderableWidget(EconomyStyle.widget(actionX,foot,actionW,h,t("access_pay"),true,b->purchase()));
                refresh=addRenderableWidget(EconomyStyle.widget(actionX,foot,actionW,h,t("access_refresh"),b->request(false)));
                orders=addRenderableWidget(EconomyStyle.navigationWidget(left,l.orderY(),right-left,h,t("access_orders"),b->menuNavigation.request("orders",()->!confirming,this::openOrders),()->menuNavigation.pressed("orders")));
                syncControls();
            }
            if(!checking&&!confirming)request(false);
        }finally{
            ownedPanelWidgets.finish(children(),layout==null?null:new OwnedPanelWidgets.Bounds(layout.x(),layout.y(),layout.w(),layout.h()));
        }
    }

    private boolean offer(){
        return view!=null&&view.status().available()&&!view.status().unlocked();
    }

    private BigInteger price(){ return BigInteger.valueOf(view.status().priceCents()); }

    private boolean affordable(){
        return offer()&&view.status().balanceCents().compareTo(price())>=0;
    }

    private void syncControls(){
        if(layout==null||back==null)return;
        close.active=back.active=!confirming;
        pay.visible=offer();
        pay.active=pay.visible&&affordable()&&!confirming;
        refresh.visible=!offer()&&!checking&&!confirming;
        refresh.active=refresh.visible;
        orders.visible=view!=null&&view.hasOrders();
        orders.active=orders.visible&&!confirming;
        if(getFocused() instanceof Button b&&(!b.active||!b.visible))setFocused(null);
    }

    private void purchase(){
        if(confirming||!affordable())return;
        request(true);
    }

    private void openOrders(){
        if(!confirming&&view!=null&&view.hasOrders()&&minecraft!=null)
            minecraft.gui.setScreen(new RealtyOrdersScreen(this));
    }

    private void request(boolean buy){
        if(confirming||(!buy&&checking))return;
        Minecraft client=minecraft;
        var server=client==null?null:client.getSingleplayerServer();
        if(client==null||client.player==null||(!RealtyRemoteClient.multiplayer()&&(server==null||!client.hasSingleplayerServer()))){
            view=null;balanceMotion.accept(null,Util.getMillis());notice="local_only";syncControls();return;
        }
        var owner=client.player.getUUID();
        long confirmedCents=buy?view.status().priceCents():0;
        java.util.UUID confirmedTeam=buy?view.status().fundingTeam():null;
        int at=++revision;
        checking=!buy;
        confirming=buy;
        started=ticks;
        if(buy)notice=null;
        syncControls();
        if(RealtyRemoteClient.multiplayer()){
            RealtyRemoteClient.request(RealtyMultiplayer.Op.ACCESS,b->{b.writeBoolean(buy);b.writeLong(confirmedCents);b.writeBoolean(confirmedTeam!=null);if(confirmedTeam!=null)b.writeUUID(confirmedTeam);},b->{
                var st=new RealtyAccess.Status(b.readBoolean(),b.readBoolean(),new BigInteger(b.readUtf(64)),b.readLong(),b.readBoolean()?b.readUUID():null);
                var v=new View(st,b.readBoolean());var code=b.readUtf(64);RealtyRemoteClient.limits=RealtyMultiplayer.limits(b);return new Reply(v,code);
            }).whenComplete((v,e)->{if(at==revision&&client.gui.screen()==this&&client.player!=null&&client.player.getUUID().equals(owner))
                apply(e==null?v:new Reply(null,"unavailable"),client);});return;
        }
        server.execute(()->{
            Reply reply;
            try{
                var player=server.getPlayerList().getPlayer(owner);
                if(player==null)reply=new Reply(null,"unavailable");
                else if(buy){
                    var result=RealtyAccess.confirm(player,confirmedCents,confirmedTeam);
                    reply=new Reply(snapshot(player,result.status()),result.code());
                }else reply=new Reply(snapshot(player,RealtyAccess.status(player)),null);
            }catch(RuntimeException failure){
                com.mojang.logging.LogUtils.getLogger().warn("Realty access check failed",failure);
                reply=new Reply(null,"unavailable");
            }
            Reply resolved=reply;
            client.execute(()->{
                if(at!=revision||client.gui.screen()!=this||client.getSingleplayerServer()!=server||client.player==null
                        ||!client.player.getUUID().equals(owner))return;
                apply(resolved,client);
            });
        });
    }

    private void apply(Reply resolved,Minecraft client){
                checking=confirming=false;
                view=resolved.view();
                balanceMotion.accept(view==null?null:new BigDecimal(view.status().balanceCents(),2),Util.getMillis());
                if(view!=null&&view.status().available()&&view.status().unlocked()){
                    client.gui.setScreen(new RealtyCatalogScreen(laptop));
                    return;
                }
                if(view==null||!view.status().available()||"unavailable".equals(resolved.code()))notice="access_unavailable";
                else if("price_changed".equals(resolved.code())||(offer()&&"access_price_changed".equals(notice)))
                    notice="access_price_changed";
                else if("insufficient_funds".equals(resolved.code())||!affordable())notice="low_balance";
                else notice=null;
                syncControls();
    }

    private static View snapshot(net.minecraft.server.level.ServerPlayer player,RealtyAccess.Status status){
        return new View(status,!status.unlocked()&&!RealtyBuild.orders(player).isEmpty());
    }

    @Override public void tick(){
        menuNavigation.tick();
        if (minecraft == null || minecraft.gui.screen() != this) return;
        ++ticks;
        if((checking||confirming)&&ticks-started>=TIMEOUT_TICKS){
            ++revision;checking=confirming=false;view=null;notice="access_unavailable";syncControls();
        }
        if(!checking&&!confirming&&ticks%POLL_TICKS==0)request(false);
    }

    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event,boolean doubleClick){
        if(menuNavigation.pressed("close"))return true;
        return super.mouseClicked(event,doubleClick);
    }

    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event){
        if(com.sss.cryptoeconomy.client.GuiInput.legacyButton(event.button())==0&&menuNavigation.releaseClose(close!=null&&close.isMouseOver(event.x(),event.y())))return true;
        return super.mouseReleased(event);
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent ceInput) {int key=ceInput.key();
        if((key==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE||(com.sss.cryptoeconomy.client.MenuCloseKeys.inventory(minecraft,ceInput)&&!com.sss.cryptoeconomy.client.MenuCloseKeys.textFocused(this)))){
            if(com.sss.cryptoeconomy.client.MenuCloseKeys.accept(key)){if(layout==null)onClose();else if(!confirming&&close!=null&&close.visible&&close.active)menuNavigation.closeNow("close",()->!confirming,this::onClose);}
            return true;
        }
        if(menuNavigation.pressed("close"))return true;
        return super.keyPressed(ceInput);
    }

    @Override public void onClose(){
        menuNavigation.cancel();
        if(!confirming)RealtyHome.attached(minecraft,laptop);
    }

    @Override public void removed(){
        menuNavigation.cancel();
        ++revision;
        checking=confirming=false;
        super.removed();
    }

    // Background is submitted explicitly before foreground. Never request a second blur.
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float partial) {}

    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float partial){
        extractBlurredBackground(g);
        EconomyStyle.worldBackdrop(g,width,height);
        if(layout==null){
            int overlayText = EconomyStyle.theme().text();
            com.sss.cryptoeconomy.client.UiEditBridge.drawCenteredString(g,font,t("reduce_scale"),width/2,height/2,overlayText);
            return;
        }
        var l=layout;
        var theme=EconomyStyle.theme();
        EconomyStyle.window(g,l.x(),l.y(),l.w(),l.h());
        int cx=l.x()+l.w()/2, middle=l.w()-2*l.pad();
        var header=font.split(offer()?t("access_title"):t("title"),l.w()-64);
        int headingY=l.y()+(header.size()>1?9:13);
        for(int i=0;i<Math.min(2,header.size());i++)
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,header.get(i),cx-font.width(header.get(i))/2,headingY+i*10,theme.text(),false);

        int heroX=l.x()+l.pad(), heroY=l.bodyY(), hh=l.heroH(), icon=hh-(l.tight()?8:13);
        int border=EconomyStyle.mix(theme.border(),GOLD,theme.light()?.40f:.56f);
        EconomyStyle.panel(g,heroX,heroY,middle,hh,EconomyStyle.mix(theme.inset(),GOLD,theme.light()?.05f:.11f),border);
        int iconX=offer()?heroX+(l.tight()?5:9):cx-icon/2;
        Component tip=null;
        g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,HOUSE,iconX,heroY+(hh-icon)/2,0F,0F,icon,icon,64,64,64,64);
        if(offer()){
            int textX=iconX+icon+(l.tight()?6:14);
            int room=heroX+middle-textX-6, base=heroY+(l.tight()?3:12);
            line(g,t("access_price"),textX,base,room,theme.muted(),1f,false);
            line(g,Component.literal(money(price())),textX,base+(l.tight()?10:14),room,
                    affordable()?EconomyStyle.mix(theme.text(),GOLD,theme.light()?.23f:.72f):theme.negative(),l.tight()?1f:1.28f,false);
            var animatedBalance=balanceMotion.amountAt(Util.getMillis());
            line(g,t("access_balance",money(animatedBalance==null?view.status().balanceCents():
                    animatedBalance.unscaledValue())),textX,base+(l.tight()?20:39),room,
                    affordable()?theme.positive():theme.negative(),1f,false);
            if(mx>=textX&&mx<heroX+middle&&my>=base+(l.tight()?20:39)&&my<heroY+hh&&
                    font.width(t("access_balance",money(view.status().balanceCents())))>room)
                tip=t("access_balance",money(view.status().balanceCents()));
        }

        int info=heroY+hh+6;
        if(offer()){
            line(g,t("access_once"),cx,info,middle,theme.text(),1f,true);
            line(g,t("access_builds_separate"),cx,info+11,middle,theme.muted(),1f,true);
        }
        String infoKey=confirming?"access_paying":checking&&!offer()?"access_checking":notice;
        if(infoKey!=null)
            line(g,t(infoKey),cx,info+(offer()?23:0),middle,notice==null?theme.muted():theme.negative(),1f,true);
        super.extractRenderState(g,mx,my,partial);
        if(over(pay,mx,my))tip=paymentHint();
        else if(over(close,mx,my))tip=close.getMessage();
        int tx=mx,ty=my;
        if(tip==null&&getFocused() instanceof Button b&&b.visible){
            if(b==pay&&offer())tip=paymentHint();
            else if(b==close)tip=close.getMessage();
            tx=b.getX()+b.getWidth()/2;
            ty=b.getY()+b.getHeight()/2;
        }
        if(tip!=null)RealtyTooltip.draw(g,font,List.of(tip),tx,ty,width,height);
        menuNavigation.rendered();
    }

    private Component paymentHint(){
        return affordable()?t("access_pay_hint",money(price()))
                :t("access_missing",money(price().subtract(view.status().balanceCents())));
    }

    private static boolean over(Button b,int mx,int my){
        return b!=null&&b.visible&&mx>=b.getX()&&mx<b.getX()+b.getWidth()
                &&my>=b.getY()&&my<b.getY()+b.getHeight();
    }

    private void line(GuiGraphicsExtractor g,Component text,int x,int y,int max,int ink,float scale,boolean center){
        String full=text.getString();
        int measured=font.width(full);
        scale=Math.min(scale,Math.max(.74f,max/(float)Math.max(1,measured)));
        float effective=max/scale;
        String display=measured<=effective?full:font.plainSubstrByWidth(full,
                Math.max(1,(int)effective-font.width(":")))+":";
        g.pose().pushMatrix();
        try{
            g.pose().translate((float)(x),(float)(y));
            g.pose().scale((float)(scale),(float)(scale));
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,display,center?-font.width(display)/2:0,0,ink,false);
        }finally{g.pose().popMatrix();}
    }
}
