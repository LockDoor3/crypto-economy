package com.sss.cryptoeconomy.realty;

import com.mojang.math.Axis;
import com.sss.cryptoeconomy.CryptoEconomy;
import com.sss.cryptoeconomy.client.EconomyStyle;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Local HUD acknowledgment of a completed construction; never sends or changes payments. */
@Mod.EventBusSubscriber(modid = CryptoEconomy.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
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
    public static void clearOnDisconnect(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) syncConnection(Minecraft.getInstance());
    }

    @SubscribeEvent
    public static void render(RenderGuiEvent.Post event) {
        Minecraft client=Minecraft.getInstance();
        if(client.screen==null)draw(client,event.getGuiGraphics());
    }

    @SubscribeEvent
    public static void renderRealtyOverlay(ScreenEvent.Render.Post event){
        var screen=event.getScreen();
        if(screen instanceof RealtyOrdersScreen||screen instanceof RealtyMaterialsScreen
                ||screen instanceof RealtyMissingMaterialsScreen||screen instanceof RealtyCatalogScreen
                ||screen instanceof RealtyPlacementScreen){
            var graphics=event.getGuiGraphics();
            graphics.pose().pushPose();
            try{
                graphics.pose().translate(0,0,500);
                draw(Minecraft.getInstance(),graphics);
            }finally{graphics.pose().popPose();}
        }
    }

    private static void draw(Minecraft client,GuiGraphics g){
        if(active==null)return;
        syncConnection(client);
        var banner = active;
        if (banner == null) return;
        long now = Util.getMillis();
        if (banner.start() >= 0 && now - banner.start() >= RealtyPurchaseMotion.DURATION_MS) {
            active = null;
            return;
        }
        if(client.options.hideGui||client.player==null)return;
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
        g.pose().pushPose();
        try {
            g.pose().translate(layout.centerX(), layout.y(), 0);
            g.pose().scale(layout.scale(), layout.scale(), 1);
            g.pose().pushPose();
            try {
                g.pose().scale(titleLine.titleScale(),titleLine.titleScale(),1);
                // Integer font positioning otherwise shifts odd-width text half a font pixel right.
                g.pose().translate(-.5f*(measuredName&1),0,0);
                drawString(g, font, name, 0, 0xffffff, frame.alpha());
            } finally { g.pose().popPose(); }
            if (dividerReach > 0) drawDivider(g, font.lineHeight + 3, dividerReach,titleLine.verticalScale(),rgb, frame.alpha(),
                    millionGlow,RealtyPurchaseMotion.glowSweep(age));
            long cents = RealtyPurchaseMotion.animatedCents(banner.cents(), age);
            String amount = cents == banner.cents() ? banner.price() : formatPrice(cents);
            int priceY=font.lineHeight+7+frame.priceOffset();
            float priceAlpha=frame.alpha()*frame.priceAlpha();
            int priceColor=RealtyPurchaseMotion.priceColor(banner.cents(),age);
            g.pose().pushPose();
            try {
                g.pose().translate(-.5f*(font.width(amount)&1),0,0);
                if(millionGlow>0)drawPriceGlow(g,font,amount,priceY,priceColor,priceAlpha*millionGlow);
                drawString(g, font, amount, priceY,
                        EconomyStyle.mix(priceColor,0xffffff,millionGlow*.20f), priceAlpha);
            } finally { g.pose().popPose(); }
        } finally {
            g.pose().popPose();
        }
    }

    private static void drawString(GuiGraphics g, Font font, String title, int y, int rgb, float alpha) {
        int opacity = Math.round(alpha * 255);
        // Font treats alpha values 0 to 3 as fully opaque.
        if (opacity > 3 && !title.isEmpty())
            g.drawString(font, title, -font.width(title) / 2, y, EconomyStyle.alpha(rgb, opacity), true);
    }

    private static void drawPriceGlow(GuiGraphics g,Font font,String amount,int y,int rgb,float strength) {
        int opacity=Math.round(50*strength);
        if(opacity<=3)return;
        int color=EconomyStyle.alpha(rgb,opacity);
        int x=-font.width(amount)/2;
        g.drawString(font,amount,x-1,y,color,false);
        g.drawString(font,amount,x+1,y,color,false);
        g.drawString(font,amount,x,y-1,color,false);
        g.drawString(font,amount,x,y+1,color,false);
    }

    private static void drawDivider(GuiGraphics g, int y, float halfLength,float verticalScale,int rgb, float alpha,
                                    float glow,float sweep) {
        int reach=Math.max(1,(int)Math.ceil(halfLength));
        int core=EconomyStyle.mix(rgb,0xffffff,glow*.18f);
        int clear = EconomyStyle.alpha(core, 0);
        int middle = EconomyStyle.alpha(core, Math.round((225+30*glow) * alpha));
        g.pose().pushPose();
        try {
            g.pose().translate(0, y, 0);
            // A two-pixel core with one darker feather above and below, at any HUD/GUI scale.
            // Horizontal subpixel scale keeps the length tied to the exact measured font width.
            g.pose().scale(halfLength/reach,verticalScale,1);
            g.pose().mulPose(Axis.ZP.rotationDegrees(-90));
            g.drawManaged(() -> {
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
            });
        } finally {
            g.pose().popPose();
        }
    }

    static String formatPrice(long cents) {
        return "$"+RealtyCardPrice.exact(cents);
    }
}