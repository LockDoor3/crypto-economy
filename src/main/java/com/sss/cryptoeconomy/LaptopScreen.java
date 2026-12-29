package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.client.OwnedPanelWidgets;

import com.mojang.math.Axis;
import com.sss.cryptoeconomy.client.EconomyStyle;
import com.sss.cryptoeconomy.client.MenuNavigationPress;
import com.sss.gambling.GamblingTheme;
import java.util.ArrayList;
import java.util.List;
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
public final class LaptopScreen extends AbstractContainerScreen<LaptopMenu> implements com.sss.cryptoeconomy.client.UiEditBridge.Page, com.sss.cryptoeconomy.client.ShopIconResolution, OwnedPanelWidgets.Owner {
    private final OwnedPanelWidgets ownedPanelWidgets=new OwnedPanelWidgets();
    @Override public OwnedPanelWidgets ownedPanelWidgets(){return ownedPanelWidgets;}

    private static final net.minecraft.resources.Identifier[] APP_ICONS={
        net.minecraft.resources.Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"textures/gui/laptop_apps/exchange.png"),
        net.minecraft.resources.Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"textures/gui/laptop_apps/gambling.png"),
        net.minecraft.resources.Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"textures/gui/laptop_apps/mining_payouts.png"),
        net.minecraft.resources.Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"textures/gui/laptop_apps/shop.png"),
        net.minecraft.resources.Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"textures/gui/laptop_apps/realty.png")
    };
    private static final int PANEL_WIDTH=440,PANEL_HEIGHT=312,SUBTITLE_OFFSET=14;
    // Match the accent family of the Gambling home cards.
    private static final int[] APP_COLORS={0xff469cdb,0xff8a70ce,0xff43a484,0xffba8550,0xffdfbd57};
    private final List<Button> apps=new ArrayList<>(4);
    private final LaptopAppGlyphGlow[] appGlows={new LaptopAppGlyphGlow(),new LaptopAppGlyphGlow(),
            new LaptopAppGlyphGlow(),new LaptopAppGlyphGlow(),new LaptopAppGlyphGlow()};
    private final MenuNavigationPress navigation=new MenuNavigationPress(()->minecraft!=null&&minecraft.gui.screen()==this
            &&!com.sss.cryptoeconomy.client.UiEditBridge.previewing(this),()->com.sss.cryptoeconomy.client.GuiInput.held(0));
    private long nextActionAt;
    private int headerHeight,pad;
    private int imageWidth=PANEL_WIDTH,imageHeight=PANEL_HEIGHT;
    private boolean compact, themesOpen;
    private Button themeSettings,achievementButton,teamButton,expandedExchange,realty;
    private Boolean teamTooltipMultiplayer;
    private boolean generalAchievement;
    private int appIconCellHeight,appIconCellWidth;
    private LaptopThemePicker themePicker;
    private boolean returnedFromRealty;
    private LaptopDividerStyle dividerStyle;

    LaptopScreen(LaptopMenu menu,Inventory inventory,Component title){
        super(menu,inventory,title,PANEL_WIDTH,PANEL_HEIGHT);
        dividerStyle=CryptoEconomy.LAPTOP_DIVIDER_STYLE.get()
                .onLaptopOpen(menu.startup, java.util.concurrent.ThreadLocalRandom.current());
        imageWidth=PANEL_WIDTH;imageHeight=PANEL_HEIGHT;
    }

    @SubscribeEvent public static void register(RegisterMenuScreensEvent event){
        event.<LaptopMenu,AbstractContainerScreen<LaptopMenu>>register(
                CryptoEconomy.LAPTOP_MENU.get(),(menu,inventory,title)->menu.shop
                        ?new LaptopShopScreen(menu,inventory,title):new LaptopScreen(menu,inventory,title));
    }

    // 26.3 stores fixed constructor dimensions; the actual laptop shrinks on smaller viewports.
    @Override public int getImageWidth(){return imageWidth;}
    @Override public int getImageHeight(){return imageHeight;}
    @Override protected boolean hasClickedOutside(double x,double y,int left,int top){
        return x<left||y<top||x>=left+imageWidth||y>=top+imageHeight;
    }

    @Override protected void init(){
        ownedPanelWidgets.begin(children());
        try{
            navigation.cancel();
            if(returnedFromRealty){
                returnedFromRealty=false;
                if(minecraft!=null&&minecraft.gameMode!=null&&minecraft.player!=null&&minecraft.player.containerMenu==menu)
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId,LaptopMenu.DESKTOP_DISPLAY);
            }
            int margin=Math.min(12,Math.max(0,Math.min(width,height)/20));
            imageWidth=Math.max(1,Math.min(PANEL_WIDTH,width-2*margin));
            imageHeight=Math.max(1,Math.min(PANEL_HEIGHT,height-2*margin));
            super.init();
            leftPos=(width-imageWidth)/2;topPos=(height-imageHeight)/2;
            apps.clear();
            for(var glow:appGlows)glow.reset();
            expandedExchange=null;
            realty=null;
            compact=imageWidth<338||imageHeight<191;
            headerHeight=compact?Math.min(43,Math.max(16,imageHeight/4)):62;
            var grid=LaptopHomeGrid.fit(imageWidth,imageHeight,headerHeight,compact);
            pad=grid.pad();
            themeSettings=null;achievementButton=null;teamButton=null;teamTooltipMultiplayer=null;
            generalAchievement=AchievementClientState.hasNetherite(com.sss.cryptoeconomy.achievement.AchievementRules.Category.GENERAL);
            themePicker=null;
            if(imageWidth>=118&&imageHeight>=110){
                themeSettings=addRenderableWidget(LaptopThemePicker.settingsButton(
                        leftPos+imageWidth-EconomyStyle.HEADER_RIGHT-EconomyStyle.HEADER_CLOSE_WIDTH,
                        topPos+EconomyStyle.HEADER_TOP,()->requestTheme(true),()->navigation.pressed(LaptopThemePicker.OPEN_SETTINGS)));
                var awardTitle=AchievementScreen.t("title");
                achievementButton=addRenderableWidget(new Button(themeSettings.getX()-EconomyStyle.HEADER_GAP-EconomyStyle.HEADER_CLOSE_WIDTH,
                    themeSettings.getY(),EconomyStyle.HEADER_CLOSE_WIDTH,EconomyStyle.HEADER_HEIGHT,awardTitle,b->{
                        if(ready()&&menuAvailable()&&AchievementClientState.enabled()&&!themesOpen)
                            navigation.request("laptop.achievement",()->menuAvailable()&&AchievementClientState.enabled(),()->minecraft.gui.setScreen(new AchievementScreen(this,menu)));
                    },n->n.get()){
                        private final EconomyStyle.Motion motion=new EconomyStyle.Motion();
                        @Override public void onPress(net.minecraft.client.input.InputWithModifiers input){motion.press();super.onPress(input);}
                        @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float partial){
                            motion.update(active&&isHoveredOrFocused());int color=EconomyStyle.button(g,getX(),getY(),getWidth(),getHeight(),false,active,motion);
                            int shift=Math.round(motion.depression()*2f);AchievementScreen.trophy(g,getX()+(getWidth()-9)/2,getY()+(getHeight()-11)/2+shift,9,color);
                        }
                    });
                achievementButton.setTooltip(net.minecraft.client.gui.components.Tooltip.create(awardTitle));
                // The social launcher shares the native achievement header geometry and motion.
                if(imageWidth>=174){
                    var teamTitle=TeamScreen.t("title");
                    teamButton=addRenderableWidget(new Button(achievementButton.getX()-EconomyStyle.HEADER_GAP-EconomyStyle.HEADER_CLOSE_WIDTH,
                            themeSettings.getY(),EconomyStyle.HEADER_CLOSE_WIDTH,EconomyStyle.HEADER_HEIGHT,teamTitle,b->{
                        if(ready()&&menuAvailable()&&teamScope()&&!themesOpen)
                            navigation.request("laptop.teams",()->menuAvailable()&&teamScope()&&!themesOpen,()->minecraft.gui.setScreen(new TeamScreen(this,menu)));
                    },n->n.get()){
                        private final EconomyStyle.Motion motion=new EconomyStyle.Motion();
                        @Override public void onPress(net.minecraft.client.input.InputWithModifiers input){motion.press();super.onPress(input);}
                        @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float partial){
                            motion.update(active&&isHoveredOrFocused());int color=EconomyStyle.button(g,getX(),getY(),getWidth(),getHeight(),false,active,motion);
                            int shift=Math.round(motion.depression()*2f);TeamScreen.glyph(g,getX()+(getWidth()-9)/2,getY()+(getHeight()-11)/2+shift,9,color);
                        }
                    });
                    // Set context-dependent tooltip in syncControls (also handles LAN publishing).
                }

                themePicker=new LaptopThemePicker(font,leftPos,topPos,imageWidth,imageHeight,()->requestTheme(false),this::closeThemeNow,this::requestBalancePosition,navigation);
                for(var control:themePicker.widgets())addRenderableWidget(control);
            }else{
                themesOpen=false;
            }
            syncControls();
            if(!grid.fits())return;
            int columns=grid.columns(),roomW=grid.roomW();
            int y=topPos+grid.appTop();
            appIconCellHeight=grid.unitH();
            appIconCellWidth=grid.unitW();
            int[] actions={LaptopMenu.EXCHANGE,LaptopMenu.GAMES,LaptopMenu.PAYOUT,LaptopMenu.SHOP};
            String[] keys={"exchange","gambling","payout","shop"};
            for(int i=0;i<actions.length;i++){
                int col=i%columns,row=i/columns;
                apps.add(addRenderableWidget(app(leftPos+grid.appX(col),topPos+grid.appY(row),grid.appWidth(col),grid.appHeight(row),
                        actions[i],APP_COLORS[i],i,Component.translatable("crypto_economy.laptop."+keys[i]))));
            }
            realty=addRenderableWidget(app(leftPos+pad,topPos+grid.realtyY(),roomW,grid.realtyHeight(),
                    APP_COLORS[4],4,Component.translatable("crypto_economy.realty.title"),()->{
                        if(ready()&&!themesOpen&&minecraft!=null&&menu.realtyAppEnabled()){
                            if(minecraft.gameMode!=null)
                                minecraft.gameMode.handleInventoryButtonClick(menu.containerId,LaptopMenu.REALTY_DISPLAY);
                            returnedFromRealty=true;
                            minecraft.gui.setScreen(new com.sss.cryptoeconomy.realty.RealtyAccessScreen(this));
                        }
                    }));
            // Fill exactly the two top cells; in the one-column fallback those cells stack vertically.
            int expandedHeight=grid.expandedHeight();
            expandedExchange=addRenderableWidget(app(leftPos+pad,y,roomW,expandedHeight,
                    actions[0],APP_COLORS[0],0,Component.translatable("crypto_economy.laptop."+keys[0])));
            syncControls();
        }finally{
            ownedPanelWidgets.finish(children(),imageWidth<4||imageHeight<4?null:new OwnedPanelWidgets.Bounds(leftPos,topPos,imageWidth,imageHeight));
        }
    }

    private boolean teamScope(){return minecraft!=null&&minecraft.isMultiplayerServer();}
    private boolean menuAvailable(){return minecraft!=null&&minecraft.gameMode!=null&&minecraft.player!=null&&minecraft.player.containerMenu==menu;}
    private void requestTheme(boolean open){
        if(!ready()||themesOpen==open||themePicker==null)return;
        String key=open?LaptopThemePicker.OPEN_SETTINGS:LaptopThemePicker.BACK;
        if(open)navigation.request(key,()->menuAvailable()&&themesOpen!=open&&themePicker!=null,()->setThemesOpen(open));
        else navigation.requestClose(key,()->menuAvailable()&&themesOpen&&themePicker!=null,()->setThemesOpen(false));
    }
    private void closeThemeNow(){
        if(themesOpen&&themePicker!=null)navigation.closeNow(LaptopThemePicker.BACK,()->menuAvailable()&&themesOpen&&themePicker!=null,()->setThemesOpen(false));
    }
    private void requestBalancePosition(){
        if(!ready()||!themesOpen)return;
        navigation.request(LaptopThemePicker.HUD_POSITION,()->menuAvailable()&&themesOpen,this::openBalancePosition);
    }
    private static String appKey(int icon){return "laptop.app."+icon;}
    private void requestApp(int icon,Runnable open){
        if(!ready()||themesOpen)return;
        navigation.request(appKey(icon),()->menuAvailable()&&!themesOpen
                &&(icon!=1||menu.gamblingAppEnabled())&&(icon!=4||menu.realtyAppEnabled()),open);
    }

    private void setThemesOpen(boolean open){
        if(open&&(!ready()||themePicker==null))return;
        themesOpen=open;
        syncControls();
    }

    private void openBalancePosition(){
        if(!themesOpen||!ready()||minecraft==null)return;
        setFocused(null);
        LaptopClientSettings.openPlacement(minecraft,this);
    }

    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent ceInput, boolean ceDouble) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(navigation.pending())return true;
        if(themesOpen&&themePicker!=null&&ready()&&themePicker.clickCredit(x,y,button))
            return true;
        if(!themesOpen&&ready()&&button==0){
            var band=appDivider();
            if(band!=null&&band.contains(x,y)){
                dividerStyle=dividerStyle.next();
                CryptoEconomy.LAPTOP_DIVIDER_STYLE.set(dividerStyle);
                UnifiedConfig.clientSpec().save();
                return true; // local effect only: no widget, sound, or menu packet
            }
        }
        return super.mouseClicked(ceInput,ceDouble);
    }

    private void syncControls(){
        boolean interactive=ready()||navigation.pending();
        boolean showGambling=menu.gamblingAppEnabled();
        if(themesOpen){for(var glow:appGlows)glow.reset();}
        else if(!showGambling)appGlows[1].reset();
        for(int i=0;i<apps.size();i++){
            var button=apps.get(i);
            button.visible=!themesOpen&&(showGambling||i>=2);
            button.active=button.visible&&interactive;
        }
        if(realty!=null){
            realty.visible=!themesOpen;
            realty.active=realty.visible&&interactive&&menu.realtyAppEnabled();
        }
        if(expandedExchange!=null){
            expandedExchange.visible=!themesOpen&&!showGambling;
            expandedExchange.active=expandedExchange.visible&&interactive;
        }
        if(themeSettings!=null){
            themeSettings.visible=!themesOpen&&interactive;
            themeSettings.active=themeSettings.visible;
        }
        if(achievementButton!=null){achievementButton.visible=!themesOpen&&interactive&&AchievementClientState.enabled();achievementButton.active=achievementButton.visible;}
        if(teamButton!=null){
            // Achievement visibility can change while the laptop is open; close the empty slot.
            teamButton.setX(themeSettings.getX()-EconomyStyle.HEADER_GAP-EconomyStyle.HEADER_CLOSE_WIDTH
                    -(AchievementClientState.enabled()?EconomyStyle.HEADER_CLOSE_WIDTH+EconomyStyle.HEADER_GAP:0));
            teamButton.visible=!themesOpen&&interactive;
            boolean multiplayer=teamScope();teamButton.active=teamButton.visible&&multiplayer;
            if(teamTooltipMultiplayer==null||teamTooltipMultiplayer!=multiplayer){
                teamTooltipMultiplayer=multiplayer;
                teamButton.setTooltip(net.minecraft.client.gui.components.Tooltip.create(TeamScreen.t(multiplayer?"title":"multiplayer_only")));
            }
        }
        if(themePicker!=null)themePicker.show(themesOpen,interactive);
    }

    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event){
        if(com.sss.cryptoeconomy.client.GuiInput.legacyButton(event.button())==0&&navigation.releaseClose(themesOpen&&themePicker!=null&&themePicker.closeHit(event.x(),event.y())))return true;
        return super.mouseReleased(event);
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent ceInput) {int key=ceInput.key(),scanCode=ceInput.keycode(),modifiers=ceInput.modifiers();
        boolean closeKey=(key==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE||(com.sss.cryptoeconomy.client.MenuCloseKeys.inventory(minecraft,ceInput)&&!com.sss.cryptoeconomy.client.MenuCloseKeys.textFocused(this)));
        if(navigation.pending()&&!closeKey)return true;
        if(closeKey){
            if(!com.sss.cryptoeconomy.client.MenuCloseKeys.accept(key))return true;
            if(themesOpen&&themePicker!=null){closeThemeNow();return true;}
            navigation.cancel();
        }
        return super.keyPressed(ceInput);
    }

    public String layoutPreviewPage(){return themesOpen?"theme":"home";}
    private boolean ready(){
        return !navigation.pending()&&Util.getMillis()>=nextActionAt;
    }

    private void click(int action){
        if(themesOpen||!ready()||minecraft==null||minecraft.gameMode==null
                ||action==LaptopMenu.GAMES&&!menu.gamblingAppEnabled())return;
        nextActionAt=Util.getMillis()+220;
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action);
    }

    private Button app(int x,int y,int w,int h,int action,int accent,int icon,Component label){
        return app(x,y,w,h,accent,icon,label,()->click(action));
    }

    private Button app(int x,int y,int w,int h,int accent,int icon,Component label,Runnable open){
        var button=new Button(x,y,w,h,label,b->requestApp(icon,open),narration->narration.get()){
            private final EconomyStyle.Motion motion=new EconomyStyle.Motion();

            @Override public void onPress(net.minecraft.client.input.InputWithModifiers ceInput) {
                motion.press();
                appGlows[icon].press(Util.getMillis());
                super.onPress(ceInput);
            }
            @Override public void extractContents(GuiGraphicsExtractor g,int mx,int my,float partial){
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"widget",getX(),getY(),getWidth(),getHeight())) {
                var palette=EconomyStyle.theme();
                motion.update(active&&isHoveredOrFocused());
                float hover=motion.hover();
                float depression=navigation.pressed(appKey(icon))?1f:motion.depression();
                int bx=getX(),baseY=getY(),by=baseY+Math.round(depression*2f);
                boolean disabledRealty=icon==4&&!menu.realtyAppEnabled();
                long now=Util.getMillis();
                boolean glowEnabled=active&&!disabledRealty;
                int tint=disabledRealty?palette.muted():EconomyStyle.mix(accent,palette.accent(),.16f);
                int caption=disabledRealty?palette.muted():palette.text();
                int edge=EconomyStyle.mix(palette.border(),tint,.34f+.40f*hover);
                int face=EconomyStyle.mix(palette.button(),tint,.11f+.13f*hover);
                int depth=EconomyStyle.mix(palette.inset(),tint,.15f);
                EconomyStyle.panel(g,bx,baseY+2,w,h-2,depth,depth);
                EconomyStyle.panel(g,bx,by,w,h-2,face,edge);
                int iconHeight=Math.min(h,appIconCellHeight);
                int iconWidth=Math.min(w,appIconCellWidth);
                if(compact||iconHeight<44){
                    int size=LaptopAppIconLayout.compact(iconHeight,w,font.width(label));
                    int ty=by+(h-font.lineHeight)/2;
                    if(w<54){
                        label(g,label,bx+w/2,ty,w-8,caption,true);
                    }else{
                        int ix=bx+5;
                        boolean sampled=drawIcon(g,ix,by+(h-size)/2,size,icon);
                        appGlows[icon].draw(g,ix,by+(h-size)/2,size,icon,accent,hover,glowEnabled,sampled,now);
                        boolean arrow=w>=86;
                        label(g,label,ix+size+5,ty,w-size-(arrow?24:14),caption,false);
                        if(arrow)chevron(g,bx+w-9,by+h/2,EconomyStyle.mix(palette.muted(),palette.text(),hover));
                    }
                }else{
                    var placed=LaptopAppIconLayout.vertical(w,h,iconWidth,iconHeight,font.lineHeight);
                    boolean sampled=drawIcon(g,bx+placed.x(),by+placed.y(),placed.size(),icon);
                    appGlows[icon].draw(g,bx+placed.x(),by+placed.y(),placed.size(),icon,accent,hover,glowEnabled,sampled,now);
                    label(g,label,bx+w/2,by+placed.labelY(),Math.max(1,w-14),caption,true);
                }
            
        }}
        };
        button.active=ready();
        return button;
    }

    private static void chevron(GuiGraphicsExtractor g,int x,int y,int color){
        g.fill(x,y-2,x+1,y+3,color);
        g.fill(x+1,y-1,x+2,y+2,color);
        g.fill(x+2,y,x+3,y+1,color);
    }

    private static boolean drawIcon(GuiGraphicsExtractor g,int x,int y,int size,int kind){
        var icon = APP_ICONS[kind];
        if(com.sss.cryptoexchange.client.CoinAtlas.drawMenuIcon(g,icon,x,y,size))return true;
        g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,icon,x,y,0F,0F,size,size,64,64,64,64);
        return false;
    }

    private void label(GuiGraphicsExtractor g,Component text,int x,int y,int room,int color,boolean center){
        float scale=Math.min(1f,room/(float)Math.max(1,font.width(text)));
        g.pose().pushMatrix();g.pose().translate((float)(x),(float)(y));g.pose().scale((float)(scale),(float)(scale));
        com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,text,center?-font.width(text)/2:0,0,color,!EconomyStyle.theme().light());
        g.pose().popMatrix();
    }

    // The inherited render() calls this hook before slots/widgets; skip its duplicate vanilla menu tint.
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float partial) {}

    private void renderBg(GuiGraphicsExtractor g,float partial,int mouseX,int mouseY){
        if(imageWidth<4||imageHeight<4)return;
        var palette=EconomyStyle.theme();
        int x=leftPos,y=topPos;
        if(themesOpen&&themePicker!=null)themePicker.renderCelebration(g);
        EconomyStyle.window(g,x,y,imageWidth,imageHeight,1f);
        if(themesOpen&&themePicker!=null){
            themePicker.render(g);
            return;
        }
        var grid=LaptopHomeGrid.fit(imageWidth,imageHeight,headerHeight,compact);
        if(grid.bodyWidth()>=4&&grid.bodyHeight()>=4)
            EconomyStyle.panel(g,x+grid.bodyInset(),y+grid.bodyTop(),grid.bodyWidth(),grid.bodyHeight(),palette.panel(),palette.panel());
        renderAppDivider(g,palette);
    }

    private int labelTop(boolean subtitle){
        return Math.max(5,(headerHeight-font.lineHeight)/2-(subtitle?6:0));
    }

    private LaptopDividerStyle.Band appDivider(){
        if(headerHeight<32||apps.isEmpty())return null;
        int subtitleBottom=topPos+labelTop(true)+SUBTITLE_OFFSET+font.lineHeight+1;
        return LaptopDividerStyle.Band.of(leftPos,imageWidth,pad,subtitleBottom,apps.get(0).getY());
    }

    private void renderAppDivider(GuiGraphicsExtractor g,EconomyStyle.Palette palette){
        var band=appDivider();
        if(band==null)return;
        int left=band.left(),y=band.y(),span=band.span();
        int radius=Math.min(30,Math.max(9,span/8));
        boolean reduced=GamblingTheme.reducedGlow();
        float phase=(Util.getMillis()%5200L)/5200f;
        int peak=radius+Math.round((span-2*radius)*phase);
        float envelope=palette.light()||reduced?0f:(float)Math.sin(Math.PI*phase);
        int baseColor=EconomyStyle.mix(palette.border(),palette.accent(),.52f);

        g.pose().pushMatrix();
        try{
            g.pose().translate((float)(left),(float)(y));
            // Turn GuiGraphicsExtractor' vertical gradient into a horizontal, softly tapered band.
            g.pose().rotate((float)Math.toRadians(-90));
            ((Runnable)(()->{
                if(dividerStyle!=LaptopDividerStyle.THEME){
                    drawSecretDivider(g,palette,span,radius,phase,peak,reduced);
                    return;
                }
                dividerBand(g,-1,0,0,span/2,span,baseColor,palette.light()?113:123);
                if(envelope>0){
                    dividerBand(g,-2,1,peak-radius,peak,peak+radius,palette.accent(),Math.round(envelope*28));
                    dividerBand(g,-1,0,peak-radius,peak,peak+radius,palette.accent(),Math.round(envelope*109));
                }
            })).run();
        }finally{g.pose().popMatrix();}
    }

    private void drawSecretDivider(GuiGraphicsExtractor g,EconomyStyle.Palette p,int span,int radius,float phase,int peak,boolean reduced){
        if(dividerStyle==LaptopDividerStyle.RGB){
            int bands=24;
            float offset=reduced?0:phase;
            for(int i=0;i<bands;i++){
                int start=span*i/bands,end=span*(i+1)/bands;
                float from=start/(float)span,to=end/(float)span;
                int a=net.minecraft.util.Mth.hsvToRgb((offset+from)%1f,.62f,1f);
                int b=net.minecraft.util.Mth.hsvToRgb((offset+to)%1f,.62f,1f);
                float softA=LaptopDividerStyle.edgeFade(from),softB=LaptopDividerStyle.edgeFade(to);
                float shineA=reduced?0:LaptopDividerStyle.highlight(start,peak,radius,phase);
                float shineB=reduced?0:LaptopDividerStyle.highlight(end,peak,radius,phase);
                g.fillGradient(-3,start,2,end,EconomyStyle.alpha(a,Math.round(softA*shineA*15)),
                        EconomyStyle.alpha(b,Math.round(softB*shineB*15)));
                g.fillGradient(-2,start,1,end,EconomyStyle.alpha(a,Math.round(softA*(13+33*shineA))),
                        EconomyStyle.alpha(b,Math.round(softB*(13+33*shineB))));
                a=EconomyStyle.mix(a,0xffffff,.22f*shineA);b=EconomyStyle.mix(b,0xffffff,.22f*shineB);
                g.fillGradient(-1,start,0,end,EconomyStyle.alpha(a,Math.round(softA*(154+74*shineA))),
                        EconomyStyle.alpha(b,Math.round(softB*(154+74*shineB))));
            }
            return;
        }
        boolean white=dividerStyle==LaptopDividerStyle.WHITE;
        int core=white?0xffffff:0xff484f, glow=white?0xffffff:0xffa43b;
        if(white&&p.light())dividerBand(g,-2,1,0,span/2,span,p.border(),110);
        dividerBand(g,-2,1,0,span/2,span,glow,reduced?18:39);
        dividerBand(g,-1,0,0,span/2,span,core,white?225:211);
        if(!reduced){
            int alpha=Math.round(80f*(float)Math.sin(Math.PI*phase));
            dividerBand(g,-3,2,peak-radius,peak,peak+radius,glow,alpha/3);
            // Keep the red line red; only the outer light warms towards orange.
            dividerBand(g,-2,1,peak-radius,peak,peak+radius,glow,white?alpha:alpha/2);
            if(!white)dividerBand(g,-1,0,0,span/2,span,core,207);
        }
    }

    private static void dividerBand(GuiGraphicsExtractor g,int row0,int row1,int start,int peak,int end,int rgb,int opacity){
        int clear=EconomyStyle.alpha(rgb,0),bright=EconomyStyle.alpha(rgb,opacity);
        g.fillGradient(row0,start,row1,peak,clear,bright);
        g.fillGradient(row0,peak,row1,end,bright,clear);
    }

    @Override protected void extractLabels(GuiGraphicsExtractor g,int mouseX,int mouseY){
        if(themesOpen||imageWidth<20||imageHeight<24)return;
        boolean subtitle=headerHeight>=32;
        int top=labelTop(subtitle);
        // Keep the original label gutter when switching to the 19 px header control.
        int reserve=themeSettings==null?0:EconomyStyle.HEADER_CLOSE_WIDTH+4+(AchievementClientState.enabled()?EconomyStyle.HEADER_CLOSE_WIDTH+EconomyStyle.HEADER_GAP:0);
        int fullReserve=reserve+(teamButton!=null?EconomyStyle.HEADER_CLOSE_WIDTH+EconomyStyle.HEADER_GAP:0);
        int width=Math.max(1,imageWidth-2*(pad+fullReserve));
        boolean centered=width>=72||teamButton==null;
        if(!centered)width=Math.max(1,teamButton.getX()-leftPos-pad-4);
        int titleX=centered?imageWidth/2:pad;
        var palette=EconomyStyle.theme();
        label(g,Component.translatable("crypto_economy.laptop.title"),titleX,top,width,palette.text(),centered);
        if(subtitle)label(g,Component.translatable("crypto_economy.laptop.subtitle"),titleX,top+SUBTITLE_OFFSET,width,palette.muted(),centered);
    }

    @Override protected void containerTick(){super.containerTick();navigation.tick();
        if(!navigation.pending()&&generalAchievement!=AchievementClientState.hasNetherite(com.sss.cryptoeconomy.achievement.AchievementRules.Category.GENERAL))rebuildWidgets();
    }
    @Override public void removed(){navigation.cancel();super.removed();}

    @Override public void extractRenderState(GuiGraphicsExtractor g,int x,int y,float partial){
        
        extractBlurredBackground(g);
        EconomyStyle.worldBackdrop(g,width,height);
        syncControls();
        if(getFocused() instanceof Button focused&&!focused.visible){
            if(themesOpen&&themePicker!=null)setFocused(themePicker.initialFocus());
            else if(focused==expandedExchange&&!apps.isEmpty())setFocused(apps.get(0));
            else if(expandedExchange!=null&&expandedExchange.visible&&apps.contains(focused))setFocused(expandedExchange);
            else setFocused(themeSettings);
        }
        // The global preference is already applied; only this settings screen's paint interpolates.
        var previous=EconomyStyle.swapSettingsFrame(themesOpen&&themePicker!=null?themePicker.visualFrame():null);
        try{renderBg(g,partial,x,y);super.extractRenderState(g,x,y,partial);}
        finally{EconomyStyle.swapSettingsFrame(previous);}
        if(realty!=null&&realty.visible&&realty.isHovered()
                &&menu.realtyAppDisabledByServer()){
            g.setTooltipForNextFrame(font,Component.translatable("crypto_economy.realty.disabled_on_server"),x,y);
        }
        navigation.rendered();
    }
}
