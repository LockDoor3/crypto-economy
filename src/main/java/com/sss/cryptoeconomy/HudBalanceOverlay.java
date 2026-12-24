package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.client.EconomyStyle;
import com.sss.cryptoeconomy.client.BalanceMotion;
import java.math.BigDecimal;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/** Optional local HUD showing only this connection's server-authoritative available balance. */
@EventBusSubscriber(modid=CryptoEconomy.ID,value=Dist.CLIENT)
final class HudBalanceOverlay {
    private static final int FLAT_PAD_X=3, FLAT_PAD_Y=2, ROUNDED_PAD_X=7, ROUNDED_PAD_Y=4;
    private static final int BACKDROP=0x66000000, LABEL=0xff70dca0, TEXT=0xfff5f5f5;
    private static Object connection;
    private static boolean enabled;
    private static final HudWorkBudget POLLING=new HudWorkBudget();
    private static final HudWorkBudget.LayoutCache<Layout> LAYOUT=new HudWorkBudget.LayoutCache<>();
    private static final Component LABEL_TEXT=Component.translatable("crypto_economy.laptop.hud_balance_label");

    @EventBusSubscriber(modid=CryptoEconomy.ID,value=Dist.CLIENT)
    public static final class Resources {
        @SubscribeEvent public static void register(net.neoforged.neoforge.client.event.AddClientReloadListenersEvent event){
            event.addListener(net.minecraft.resources.Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"hud_balance_font_cache"),(net.minecraft.server.packs.resources.ResourceManagerReloadListener) manager->LAYOUT.clear());
        }
    }
    private static final BalanceMotion BALANCE = new BalanceMotion();
    private static int generation;
    private static boolean requested;
    static void accept(int requestGeneration,BigDecimal amount){
        if(requestGeneration==generation&&amount!=null&&enabled&&connection!=null&&connection==Minecraft.getInstance().getConnection()){
            POLLING.received();
            BALANCE.accept(amount.setScale(2,java.math.RoundingMode.DOWN),Util.getMillis());
        }
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event){

        var mc=Minecraft.getInstance();
        boolean show=CryptoEconomy.SHOW_BALANCE_HUD.get();
        if(connection!=mc.getConnection()||show!=enabled){
            if(requested&&!show&&connection!=null&&connection==mc.getConnection())ShopWire.watchHudBalance(false,generation);
            generation++;
            requested=false;
            connection=mc.getConnection();
            enabled=show;
            POLLING.reset();
            LAYOUT.clear();
            BALANCE.accept(null,Util.getMillis());
        }
        if(!enabled||connection==null||mc.player==null||mc.level==null)return;
        // The position editor still draws the balance even while F1 hides the in-world HUD.
        boolean visible=!mc.gui.hud.isHidden()||LaptopClientSettings.isBalancePlacementScreen(mc.gui.screen());
        if(!visible&&requested){
            ShopWire.watchHudBalance(false,generation++);
            requested=false;
            POLLING.reset();
            BALANCE.accept(null,Util.getMillis());
        } else if(POLLING.poll(visible)){
            requested=true;
            ShopWire.watchHudBalance(true,generation);
        }
    }

    private static boolean rounded(){
        return CryptoEconomy.BALANCE_HUD_STYLE.get()==CryptoEconomy.BalanceHudStyle.CRYPTO_ECONOMY;
    }

    static Component styleName(){
        return Component.literal(rounded()?"Crypto Economy":"Minecraft");
    }

    static Component styleLabel(){
        return Component.translatable("crypto_economy.laptop.hud_style",styleName());
    }

    static void cycleStyle(){
        CryptoEconomy.BALANCE_HUD_STYLE.set(rounded()?CryptoEconomy.BalanceHudStyle.MINECRAFT:
                CryptoEconomy.BalanceHudStyle.CRYPTO_ECONOMY);
        UnifiedConfig.clientSpec().save();
    }

    static int savedX(){return CryptoEconomy.BALANCE_HUD_X.get();}
    static int savedY(){return CryptoEconomy.BALANCE_HUD_Y.get();}

    static void savePosition(int x,int y){
        x=Math.max(0,x);
        y=Math.max(0,y);
        if(savedX()==x&&savedY()==y)return;
        CryptoEconomy.BALANCE_HUD_X.set(x);
        CryptoEconomy.BALANCE_HUD_Y.set(y);
        UnifiedConfig.clientSpec().save();
    }

    /** Snapshot shared by the actual overlay, its settings preview and drag hit testing. */
    record Layout(int x,int y,int width,int height,float scale,int panelWidth,int panelHeight,
                  boolean rounded,int padX,int padY,Font font,Component label,String amountLine,int amountX){
        boolean contains(double mx,double my){
            return mx>=x&&mx<x+width&&my>=y&&my<y+height;
        }

        void draw(GuiGraphicsExtractor g){
            g.pose().pushMatrix();
            try{
                g.pose().translate((float)(x),(float)(y));
                g.pose().scale((float)(scale),(float)(scale));
                if(rounded){
                    var palette=EconomyStyle.theme();
                    int fill=EconomyStyle.alpha(EconomyStyle.mix(palette.window(),palette.panel(),.32f),231);
                    int edge=EconomyStyle.alpha(EconomyStyle.mix(palette.border(),palette.accent(),.30f),
                            palette.light()?196:168);
                    // The internal one-pixel margin keeps the rounded edge's feather inside the drag box.
                    EconomyStyle.panel(g,1,1,panelWidth-2,panelHeight-2,fill,edge);
                    int textY=padY+1;
                    g.text(font,label,padX,textY,palette.positive(),!palette.light());
                    g.text(font,amountLine,amountX,textY,palette.text(),!palette.light());
                }else{
                    g.fill(0,0,panelWidth,panelHeight,BACKDROP);
                    g.text(font,label,padX,padY,LABEL,true);
                    g.text(font,amountLine,amountX,padY,TEXT,true);
                }
            }finally{g.pose().popMatrix();}
        }
    }

    static Layout layout(int screenWidth,int screenHeight,int requestedX,int requestedY){
        var mc=Minecraft.getInstance();
        var font=mc.font;
        var language=net.minecraft.locale.Language.getInstance();
        BigDecimal value=connection==mc.getConnection()?BALANCE.amountAt(Util.getMillis()):null;
        boolean rounded=rounded();
        int styleFlags=(rounded?1:0)|(mc.options.forceUnicodeFont().get()?2:0);
        Layout hit=LAYOUT.get(value,font,language,screenWidth,screenHeight,requestedX,requestedY,styleFlags);
        if(hit!=null)return hit;
        var label=LABEL_TEXT;
        String amount=value!=null?ShopPriceDisplay.balanceDollars(value):"...";
        String amountLine=" "+amount;
        int padX=rounded?ROUNDED_PAD_X:FLAT_PAD_X,padY=rounded?ROUNDED_PAD_Y:FLAT_PAD_Y;
        int amountX=padX+font.width(label);
        int panelWidth=amountX+font.width(amountLine)+padX+1; // Includes the text shadow.
        int panelHeight=font.lineHeight+2*padY+1;
        int w=Math.max(1,screenWidth),h=Math.max(1,screenHeight);
        float scale=Math.min(1f,Math.min((float)w/panelWidth,(float)h/panelHeight));
        int width=Math.min(w,(int)Math.ceil(panelWidth*scale));
        int height=Math.min(h,(int)Math.ceil(panelHeight*scale));
        int x=Math.max(0,Math.min(requestedX,w-width)),y=Math.max(0,Math.min(requestedY,h-height));
        return LAYOUT.put(new Layout(x,y,width,height,scale,panelWidth,panelHeight,rounded,padX,padY,font,label,amountLine,amountX),
                value,font,language,screenWidth,screenHeight,requestedX,requestedY,styleFlags);
    }

    /** The editor draws its own preview; keep the game HUD out of its coordinate canvas. */
    @SubscribeEvent public static void hideHudForPositionEditor(RenderGuiEvent.Pre event){
        if(LaptopClientSettings.isBalancePlacementScreen(Minecraft.getInstance().gui.screen()))event.setCanceled(true);
    }

    @SubscribeEvent public static void render(RenderGuiEvent.Post event){
        var mc=Minecraft.getInstance();
        var screen=mc.gui.screen();
        if(!shouldRender(mc)||LaptopClientSettings.isBalancePlacementScreen(screen))return;
        // Forge draws the HUD before the active Screen. Let the real screen
        // cover or shade it, rather than drawing a second, artificially dimmed copy.
        paintHud(mc,event.getGuiGraphics());
    }

    private static boolean shouldRender(Minecraft mc){
        return enabled&&connection!=null&&connection==mc.getConnection()&&mc.player!=null&&mc.level!=null
                &&!mc.gui.hud.isHidden();
    }

    private static void paintHud(Minecraft mc,GuiGraphicsExtractor g){
        var window=mc.getWindow();
        layout(window.getGuiScaledWidth(),window.getGuiScaledHeight(),savedX(),savedY()).draw(g);
    }
}
