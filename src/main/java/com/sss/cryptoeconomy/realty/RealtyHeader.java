package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.client.EconomyStyle;
import com.sss.cryptoeconomy.client.UiEditBridge;
import com.sss.cryptoexchange.economy.GameWallet;
import com.sss.cryptoexchange.economy.RealtyAccess;
import com.sss.gambling.GamblingTheme;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

/** Same read-only wallet polling as catalog affordability. Retained throughout one Realty navigation. */
final class RealtyHeader {
    private static final long POLL_MS=1_000;
    private ClientLevel level;
    private LocalPlayer player;
    private long revision,nextBalanceAt;
    private boolean readingBalance;
    private BigInteger available;
    private GamblingTheme.UsdtBadge badge=new GamblingTheme.UsdtBadge();
    private Screen drawnScreen;
    private GamblingTheme.UsdtBadge.Bounds drawnBounds;
    private int drawnWidth,drawnHeight;

    private void bind(Minecraft client) {
        if(level==client.level&&player==client.player)return;
        level=client.level;
        player=client.player;
        revision++;
        readingBalance=false;
        nextBalanceAt=0;
        available=null;
        drawnScreen=null;drawnBounds=null;
        badge=new GamblingTheme.UsdtBadge();
    }

    BigInteger available(Minecraft client) {
        if(client==null)return null;
        bind(client);
        return available;
    }

    void refresh(Minecraft client) {
        if(client==null)return;
        bind(client);
        if(readingBalance||level==null||player==null)return;
        var server=client.getSingleplayerServer();
        boolean remote=RealtyRemoteClient.multiplayer();
        if(!remote&&(server==null||server.isPublished())){
            setAvailable(null);
            return;
        }
        long now=Util.getMillis();
        if(now<nextBalanceAt)return;
        nextBalanceAt=now+POLL_MS;
        readingBalance=true;
        long request=++revision;
        var world=level;
        var local=player;
        CompletableFuture<BigInteger> future;
        if(remote){
            future=RealtyRemoteClient.request(RealtyMultiplayer.Op.BALANCE,b->{},b->{
                var amount=new BigInteger(b.readUtf(64));
                RealtyRemoteClient.limits=RealtyMultiplayer.limits(b);
                return amount;
            });
        }else{
            var ownerId=local.getUUID();
            var dimension=world.dimension();
            future=server.submit(()-> {
                var owner=server.getPlayerList().getPlayer(ownerId);
                return RealtyAccess.supported(owner)&&owner.level().dimension().equals(dimension)
                        ?GameWallet.availableAsync(server,ownerId):CompletableFuture.<BigDecimal>completedFuture(null);
            }).thenCompose(pending->pending).thenApply(balance->balance==null?null:
                    balance.movePointRight(2).setScale(0,RoundingMode.DOWN).toBigIntegerExact());
        }
        future.whenComplete((amount,error)->client.execute(()->{
            if(request!=revision)return;
            readingBalance=false;
            bind(client);
            if(request!=revision||player!=local||level!=world)return;
            setAvailable(error==null?amount:null);
        }));
    }

    private void setAvailable(BigInteger value){
        // Never animate between another wallet/stale failed value and a newly valid balance.
        if(value==null&&available!=null)badge=new GamblingTheme.UsdtBadge();
        available=value;
    }

    boolean copyHovered(Minecraft client,KeyEvent input){
        if(client==null||input.key()!=InputConstants.KEY_C||!input.hasControlDown()
                ||input.hasShiftDown()||input.hasAltDown())return false;
        var active=client.gui.screen();
        var amount=available(client);
        if(active==null||active.getFocused() instanceof EditBox||UiEditBridge.previewing(active)
                ||drawnBounds==null||drawnScreen!=active)return false;
        var win=client.getWindow();
        if(drawnWidth!=win.getGuiScaledWidth()||drawnHeight!=win.getGuiScaledHeight())return false;
        double mx=client.mouseHandler.getScaledXPos(win),my=client.mouseHandler.getScaledYPos(win);
        var bounds=drawnBounds;
        boolean hovered=mx>=bounds.x()&&my>=bounds.y()&&mx<bounds.x()+bounds.w()&&my<bounds.y()+bounds.h();
        String exact=RealtyHeaderLayout.copyValue(amount,true,false,true,hovered);
        if(exact==null)return false;
        client.keyboardHandler.setClipboard(exact);
        return true;
    }

    List<Component> draw(GuiGraphicsExtractor g,Font font,String title,int x,int y,int w,int mx,int my,Minecraft client){
        var amount=available(client);
        drawnScreen=null;drawnBounds=null;
        int minimum=font.width("USDT")+8+2*GamblingTheme.AMOUNT_FRAME_PADDING+font.width("9.99e99");
        var layout=RealtyHeaderLayout.of(x,w,font.width(title),minimum,EconomyStyle.HEADER_RIGHT,
                EconomyStyle.HEADER_CLOSE_WIDTH,EconomyStyle.HEADER_GAP,8);
        var p=EconomyStyle.theme();
        String shown=title;
        if(font.width(shown)>layout.titleWidth()){
            int room=layout.titleWidth()-font.width(":");
            shown=room>0?font.plainSubstrByWidth(title,room)+":":"";
        }
        if(!shown.isEmpty())UiEditBridge.drawString(g,font,shown,layout.titleCenter()-font.width(shown)/2,
                y+EconomyStyle.HEADER_TOP+5,p.text(),false);
        if(layout.badgeWidth()<minimum)return List.of();
        int top=y+EconomyStyle.HEADER_TOP;
        var bounds=amount==null?badge.render(g,font,null,layout.badgeRight(),top,layout.badgeWidth()):
                badge.renderAnimated(g,font,amount,layout.badgeRight(),top,layout.badgeWidth());
        if(bounds!=null&&amount!=null&&client!=null){
            drawnScreen=client.gui.screen();drawnBounds=bounds;
            drawnWidth=client.getWindow().getGuiScaledWidth();drawnHeight=client.getWindow().getGuiScaledHeight();
        }
        if(bounds!=null&&amount!=null&&mx>=bounds.x()&&my>=bounds.y()&&mx<bounds.x()+bounds.w()&&my<bounds.y()+bounds.h()){
            String exact=badge.exactAmount();
            return List.of(Component.literal(exact+" USDT"));
        }
        return List.of();
    }
}
