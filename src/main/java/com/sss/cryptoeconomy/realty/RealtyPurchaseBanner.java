package com.sss.cryptoeconomy.realty;

import com.mojang.math.Axis;
import com.sss.cryptoeconomy.CryptoEconomy;
import com.sss.cryptoeconomy.client.EconomyStyle;
import java.util.LinkedHashSet;
import java.util.UUID;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/** Local HUD acknowledgment of a completed construction; never sends or changes payments. */
@EventBusSubscriber(modid = CryptoEconomy.ID, value = Dist.CLIENT)
public final class RealtyPurchaseBanner {
    private static ClientPacketListener connection;
    private static final LinkedHashSet<UUID> RECEIVED = new LinkedHashSet<>();
    private static Banner active;
    private record Banner(String name, long cents, String price, long start) {}

    private RealtyPurchaseBanner() {}

    public static void show(Minecraft client, UUID request, String name, long cents) {
        syncConnection(client);
        if (connection == null || request == null || name == null || name.isBlank()
                || cents < 0 || client.player == null || client.level == null || !RECEIVED.add(request)) return;
        if (RECEIVED.size() > 256) RECEIVED.remove(RECEIVED.iterator().next());
        active = new Banner(RealtyPurchaseMotion.title(name), cents, formatPrice(cents), -1);
    }

    private static void syncConnection(Minecraft client) {
        if (client.getConnection() != connection || client.level == null) {
            connection = client.getConnection();
            active = null;
            RECEIVED.clear();
        }
    }

    @SubscribeEvent
    public static void clearOnDisconnect(ClientTickEvent.Post event) {
        syncConnection(Minecraft.getInstance());
    }

    @SubscribeEvent
    public static void render(RenderGuiEvent.Post event) {
        Minecraft client=Minecraft.getInstance();
        if(client.gui.screen()==null)draw(client,event.getGuiGraphics());
    }

    @SubscribeEvent
    public static void renderRealtyOverlay(ScreenEvent.Render.Post event){
        var screen=event.getScreen();
        if(screen instanceof RealtyOrdersScreen||screen instanceof RealtyMaterialsScreen
                ||screen instanceof RealtyMissingMaterialsScreen||screen instanceof RealtyCatalogScreen
                ||screen instanceof RealtyPlacementScreen){
            var graphics=event.getGuiGraphics();
            graphics.pose().pushMatrix();
            try{
                graphics.nextStratum();
                draw(Minecraft.getInstance(),graphics);
            }finally{graphics.pose().popMatrix();}
        }
    }

    private static void draw(Minecraft client,GuiGraphicsExtractor g){
        if(active==null)return;
        syncConnection(client);
        var banner = active;
        if (banner == null) return;
        long now = Util.getMillis();
        if (banner.start() >= 0 && now - banner.start() >= RealtyPurchaseMotion.DURATION_MS) {
            active = null;
            return;
        }
        if(client.gui.hud.isHidden()||client.player==null)return;
        var font=client.font;
        var layout=RealtyPurchaseMotion.layout(g.guiWidth(),g.guiHeight(),font.lineHeight,font.width(banner.price()));
        if(layout.scale()<=0)return;
        if(banner.start()<0){
            banner=new Banner(banner.name(),banner.cents(),banner.price(),now);
            active=banner;
            client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP,1f,1f));
        }
        long age=now-banner.start();
        var frame=RealtyPurchaseMotion.frame(age);
        float millionGlow=RealtyPurchaseMotion.millionGlow(banner.cents(),age);
        if(frame.alpha()<.02f)return;
        String name = banner.name();
        int measuredName=font.width(name);
        var titleLine=RealtyPurchaseMotion.titleLine(measuredName,layout,g.guiWidth(),client.getWindow().getGuiScale());
        float dividerReach=titleLine.halfLength()*frame.line();
        var palette = EconomyStyle.theme();
        int rgb = EconomyStyle.mix(palette.border(), palette.accent(), .72f);
        g.pose().pushMatrix();
        try {
            g.pose().translate((float)(layout.centerX()),(float)(layout.y()));
            g.pose().scale((float)(layout.scale()),(float)(layout.scale()));
            g.pose().pushMatrix();
            try {
                g.pose().scale((float)(titleLine.titleScale()),(float)(titleLine.titleScale()));
                // Integer font positioning otherwise shifts odd-width text half a font pixel right.
                g.pose().translate((float)(-.5f*(measuredName&1)),(float)(0));
                drawString(g, font, name, 0, 0xffffff, frame.alpha());
            } finally { g.pose().popMatrix(); }
            if (dividerReach > 0) drawDivider(g, font.lineHeight + 3, dividerReach,titleLine.verticalScale(),rgb, frame.alpha(),
                    millionGlow,RealtyPurchaseMotion.glowSweep(age));
            long cents = RealtyPurchaseMotion.animatedCents(banner.cents(), age);
            String amount = cents == banner.cents() ? banner.price() : formatPrice(cents);
            int priceY=font.lineHeight+7+frame.priceOffset();
            float priceAlpha=frame.alpha()*frame.priceAlpha();
            int priceColor=RealtyPurchaseMotion.priceColor(banner.cents(),age);
            g.pose().pushMatrix();
            try {
                g.pose().translate((float)(-.5f*(font.width(amount)&1)),(float)(0));
                if(millionGlow>0)drawPriceGlow(g,font,amount,priceY,priceColor,priceAlpha*millionGlow);
                drawString(g, font, amount, priceY,
                        EconomyStyle.mix(priceColor,0xffffff,millionGlow*.20f), priceAlpha);
            } finally { g.pose().popMatrix(); }
        } finally {
            g.pose().popMatrix();
        }
    }

    private static void drawString(GuiGraphicsExtractor g, Font font, String title, int y, int rgb, float alpha) {
        int opacity = Math.round(alpha * 255);
        // Font treats alpha values 0 to 3 as fully opaque.
        if (opacity > 3 && !title.isEmpty())
            g.text(font, title, -font.width(title) / 2, y, EconomyStyle.alpha(rgb, opacity), true);
    }

    private static void drawPriceGlow(GuiGraphicsExtractor g,Font font,String amount,int y,int rgb,float strength) {
        int opacity=Math.round(50*strength);
        if(opacity<=3)return;
        int color=EconomyStyle.alpha(rgb,opacity);
        int x=-font.width(amount)/2;
        g.text(font,amount,x-1,y,color,false);
        g.text(font,amount,x+1,y,color,false);
        g.text(font,amount,x,y-1,color,false);
        g.text(font,amount,x,y+1,color,false);
    }

    private static void drawDivider(GuiGraphicsExtractor g, int y, float halfLength,float verticalScale,int rgb, float alpha,
                                    float glow,float sweep) {
        int reach=Math.max(1,(int)Math.ceil(halfLength));
        int core=EconomyStyle.mix(rgb,0xffffff,glow*.18f);
        int clear = EconomyStyle.alpha(core, 0);
        int middle = EconomyStyle.alpha(core, Math.round((225+30*glow) * alpha));
        g.pose().pushMatrix();
        try {
            g.pose().translate((float)(0),(float)(y));
            // A two-pixel core with one darker feather above and below, at any HUD/GUI scale.
            // Horizontal subpixel scale keeps the length tied to the exact measured font width.
            g.pose().scale((float)(halfLength/reach),(float)(verticalScale));
            g.pose().rotate((float)Math.toRadians(-90));
            ((Runnable)(() -> {
                if(glow>0){
                    int center=Math.round(sweep*reach);
                    int radius=Math.max(2,reach/4);
                    int left=Math.max(-reach,center-radius),right=Math.min(reach,center+radius);
                    int halo=EconomyStyle.alpha(core,Math.round(75*alpha*glow));
                    if(left<center)g.fillGradient(-1,left,3,center,clear,halo);
                    if(center<right)g.fillGradient(-1,center,3,right,halo,clear);
                }
                int feather=EconomyStyle.alpha(EconomyStyle.mix(core,0x000000,.24f),
                        Math.round((80+30*glow)*alpha));
                g.fillGradient(-1,-reach,0,0,clear,feather);
                g.fillGradient(-1,0,0,reach,feather,clear);
                g.fillGradient(2,-reach,3,0,clear,feather);
                g.fillGradient(2,0,3,reach,feather,clear);
                g.fillGradient(0, -reach, 2, 0, clear, middle);
                g.fillGradient(0, 0, 2, reach, middle, clear);
                if(glow>0){
                    int center=Math.round(sweep*reach);
                    int radius=Math.max(2,reach/5);
                    int left=Math.max(-reach,center-radius),right=Math.min(reach,center+radius);
                    int shine=EconomyStyle.alpha(EconomyStyle.mix(core,0xffffff,.50f),Math.round(200*alpha*glow));
                    if(left<center)g.fillGradient(0,left,2,center,clear,shine);
                    if(center<right)g.fillGradient(0,center,2,right,shine,clear);
                }
            })).run();
        } finally {
            g.pose().popMatrix();
        }
    }

    static String formatPrice(long cents) {
        return "$"+RealtyCardPrice.exact(cents);
    }
}