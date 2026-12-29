package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.client.OwnedPanelWidgets;

import com.sss.cryptoeconomy.achievement.AchievementLayout;
import com.sss.cryptoeconomy.achievement.AchievementRules;
import com.sss.cryptoeconomy.achievement.AchievementDisplayProgress;
import com.sss.cryptoeconomy.achievement.AchievementRules.Category;
import com.sss.cryptoeconomy.achievement.AchievementRules.Tier;
import com.sss.cryptoeconomy.client.EconomyStyle;
import com.sss.cryptoeconomy.client.MenuNavigationPress;
import com.sss.cryptoeconomy.client.UiEditBridge;
import com.sss.gambling.GamblingTheme;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.MouseButtonEvent;

/** The overview and its category sheet share native, focusable controls. Only the server awards a tier. */
final class AchievementScreen extends Screen implements OwnedPanelWidgets.Owner {
    private final OwnedPanelWidgets ownedPanelWidgets=new OwnedPanelWidgets();
    @Override public OwnedPanelWidgets ownedPanelWidgets(){return ownedPanelWidgets;}

    private static final String PREFIX="crypto_economy.achievement.";
    private static final Category[] CATEGORIES=Category.values();
    private static final Tier[] TIERS=Tier.values();
    private static final Identifier[] ICONS={iconId("wallet"),iconId("realty"),iconId("shop"),iconId("mining_payouts"),iconId("exchange"),iconId("gambling")};
    // The launcher toolbar still uses its own tiny trophy, not the General wallet.
    private static final String[] CUP={"##.....##","#########","#.#####.#","#.#####.#",".#######.","..#####..","....#....","....#....","..#####.."};
    private static final Component ALL_TITLE=t("title"),CLOSE=t("close"),LOADING=t("loading"),DASH=Component.literal("\u2014"),COMPACT_HINT=t("reduce_scale");
    private static final Component[] COUNTS=new Component[6];
    static {
        for(int i=0;i<COUNTS.length;i++)COUNTS[i]=Component.literal(i+"/5");
    }
    private final LaptopScreen parent;
    private final LaptopMenu menu;
    private final List<Category> visibleCategories=new ArrayList<>(6);
    private final List<CardButton> cards=new ArrayList<>(6);
    private AchievementLayout.Modal layout;
    private Category selected;
    private Tier pinned;
    private int visible=-1,earnedMask,ticks,requestedAt=-100,first,overviewFirst;
    private long openedAt=-1,frameTime,pointerAt=-1;
    private int deltaY,shownTier=-1;
    private float pointerX;
    private float visibility=1;
    private UUID nonce;
    private AchievementProgress.Snapshot snapshot;
    private List<AchievementRules.Card> evaluated=AchievementRules.evaluate(AchievementRules.Stats.empty());
    private Button close;
    private final MenuNavigationPress closeNavigation=new MenuNavigationPress(this::closeContext,()->com.sss.cryptoeconomy.client.GuiInput.held(0));
    private boolean fits;
    private Component heading=ALL_TITLE,completion=LOADING;

    AchievementScreen(LaptopScreen parent,LaptopMenu menu){super(ALL_TITLE);this.parent=parent;this.menu=menu;}
    static Component t(String key,Object... values){return Component.translatable(PREFIX+key,values);}
    private static String key(Enum<?> value){return value.name().toLowerCase(Locale.ROOT);}
    private static Identifier iconId(String name){return Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"textures/gui/achievement_icons/"+name+".png");}
    private static Component category(Category c){return t("category."+key(c));}
    private static Component title(Category c,Tier tier){return t(key(c)+"."+key(tier));}
    private boolean shown(Category c){return (visible&(1<<c.ordinal()))!=0;}
    private int count(Category c){return Integer.bitCount((earnedMask>>>(c.ordinal()*5))&31);}
    private boolean sessionOpen(){return minecraft!=null&&minecraft.player!=null&&minecraft.player.containerMenu==menu;}

    @Override public boolean isPauseScreen(){return false;}
    private boolean closeContext(){return sessionOpen()&&minecraft.gui.screen()==this&&AchievementClientState.enabled();}
    private void queueClose(){
        final Category from=selected;
        closeNavigation.requestClose("close",()->selected==from,this::onClose);
    }
    private void closeNow(){
        final Category from=selected;
        closeNavigation.closeNow("close",()->selected==from,this::onClose);
    }
    @Override public void removed(){closeNavigation.cancel();super.removed();}
    private void leave(){closeNavigation.cancel();if(minecraft!=null)minecraft.gui.setScreen(sessionOpen()?parent:null);}
    @Override public void onClose(){
        closeNavigation.cancel();
        if(selected==null||!sessionOpen()||!AchievementClientState.enabled()){leave();return;}
        Category was=selected;
        selected=null;pinned=null;first=overviewFirst;openedAt=Util.getMillis();rebuildWidgets();
        if(keyboard())for(CardButton b:cards)if(b.c==was){setFocused(b);break;}
    }
    private boolean keyboard(){return minecraft!=null&&minecraft.getLastInputType().isKeyboard();}
    private void openCategory(Category category){
        overviewFirst=first;selected=category;pinned=TIERS[Math.min(TIERS.length-1,count(category))];
        first=0;openedAt=Util.getMillis();rebuildWidgets();
        // On very small viewports the current (or final earned) tier might start on the next page.
        if(!cards.isEmpty()&&card(pinned.ordinal())==null){first=pinned.ordinal();rebuildWidgets();}
        if(keyboard()){CardButton current=card(pinned.ordinal());if(current!=null)setFocused(current);}
    }
    private void request(){if(sessionOpen()){nonce=AchievementClientState.expect(nonce);requestedAt=ticks;AchievementWire.request(menu,nonce);}}
    @Override protected void init(){
        ownedPanelWidgets.begin(children());
        try{
            closeNavigation.cancel();
            visible=AchievementClientState.visible();
            if(selected!=null&&!shown(selected)){selected=null;pinned=null;first=overviewFirst;}
            visibleCategories.clear();
            for(Category c:CATEGORIES)if(shown(c))visibleCategories.add(c);
            layout=selected==null?AchievementLayout.overview(width,height,visibleCategories.size(),first):AchievementLayout.category(width,height,first);
            first=layout.first();cards.clear();shownTier=-1;pointerAt=-1;pointerX=0;
            var panel=layout.panel();
            fits=panel.width()>=160&&panel.height()>=106&&(selected==null&&visibleCategories.isEmpty()||!layout.cards().isEmpty());
            heading=selected==null?ALL_TITLE:category(selected);
            earnedMask=readMask();
            // Keep X and Escape operational even when the remaining content cannot fit.
            close=addRenderableWidget(new Button(panel.right()-EconomyStyle.HEADER_RIGHT-EconomyStyle.HEADER_CLOSE_WIDTH,
                    panel.y()+EconomyStyle.HEADER_TOP,EconomyStyle.HEADER_CLOSE_WIDTH,EconomyStyle.HEADER_HEIGHT,CLOSE,b->queueClose(),n->n.get()){
                final EconomyStyle.Motion motion=new EconomyStyle.Motion();
                @Override public void onPress(net.minecraft.client.input.InputWithModifiers input){
                if(input instanceof net.minecraft.client.input.MouseButtonEvent){motion.press();super.onPress(input);}else closeNow();
            }
                @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float partial){
                    motion.update(isHoveredOrFocused());EconomyStyle.headerClose(g,getX(),getY(),getWidth(),getHeight(),true,motion.hover(),
                        closeNavigation.closeDepression("close",motion.depression()));
                }
            });
            // Keep the five icon, material and progress baselines identical. Only reserve a second
            // caption line when this locale actually needs it, and only on a tall enough card.
            boolean twoLineTitles=false;
            if(fits&&selected!=null&&!layout.cards().isEmpty()&&layout.cards().get(0).height()>=116){
                int room=layout.cards().get(0).width()-12;
                for(Tier tier:TIERS)if(titleBreak(title(selected,tier),room)>0){twoLineTitles=true;break;}
            }
            if(fits)for(var b:layout.cards()){
                int i=b.index();
                var card=new CardButton(i,b.x(),b.y(),b.width(),b.height(),
                    selected==null?visibleCategories.get(i):selected,selected==null?null:TIERS[i],twoLineTitles);
                cards.add(addRenderableWidget(card));
            }
            refresh();
            if(nonce==null&&snapshot==null)request();
        }finally{
            var ownedPanel=layout==null?null:layout.panel();
            ownedPanelWidgets.finish(children(),ownedPanel==null?null:new OwnedPanelWidgets.Bounds(ownedPanel.x(),ownedPanel.y(),ownedPanel.width(),ownedPanel.height()));
        }
    }
    private int readMask(){return AchievementRules.sequentialMask(AchievementClientState.earnedMask()|(snapshot==null?0:snapshot.mask()));}
    private void refresh(){
        int done=0,total=0;
        if(selected==null){for(Category c:visibleCategories){done+=count(c);total+=5;}}
        else{done=count(selected);total=5;}
        completion=snapshot==null?LOADING:t("completion",done,total);
        for(CardButton b:cards)b.refresh();
    }
    @Override public void tick(){
        ticks++;
        if(!sessionOpen()||!AchievementClientState.enabled()){leave();return;}
        if(visible!=AchievementClientState.visible())rebuildWidgets();
        var fresh=nonce==null?null:AchievementClientState.take(nonce);
        if(fresh!=null){snapshot=fresh;evaluated=AchievementRules.evaluate(fresh.stats());nonce=null;}
        int next=readMask();
        if(fresh!=null||next!=earnedMask){earnedMask=next;refresh();}
        if(ticks-requestedAt>=40)request();
        closeNavigation.tick();
    }
    private boolean page(int change){
        if(!fits||layout.maxFirst()==0)return false;
        int next=Math.clamp(first+change,0,layout.maxFirst());
        if(next==first)return false;
        first=next;rebuildWidgets();return true;
    }
    @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubled){
        return closeNavigation.pending()||super.mouseClicked(event,doubled);
    }
    @Override public boolean mouseScrolled(double mx,double my,double horizontal,double vertical){
        if(closeNavigation.pending())return true;
        if(fits&&layout.maxFirst()>0){
            var bounds=layout.body();
            boolean inside=mx>=bounds.x()&&mx<bounds.x()+bounds.width()&&my>=bounds.y()+deltaY&&my<bounds.y()+deltaY+bounds.height();
            double amount=horizontal!=0?horizontal:vertical;
            if(inside&&amount!=0){page(-(int)Math.signum(amount));return true;}
        }
        return super.mouseScrolled(mx,my,horizontal,vertical);
    }
    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event){
        if(com.sss.cryptoeconomy.client.GuiInput.legacyButton(event.button())==0&&closeNavigation.releaseClose(close!=null&&close.isMouseOver(event.x(),event.y())))return true;
        return super.mouseReleased(event);
    }

    @Override public boolean keyPressed(KeyEvent event){
        int k=event.key();
        if(k==InputConstants.KEY_ESCAPE||(com.sss.cryptoeconomy.client.MenuCloseKeys.inventory(minecraft,event)&&!com.sss.cryptoeconomy.client.MenuCloseKeys.textFocused(this))){
            if(com.sss.cryptoeconomy.client.MenuCloseKeys.accept(k))closeNow();return true;
        }
        if(closeNavigation.pending())return true;
        if(layout!=null&&layout.maxFirst()>0){
            if(k==InputConstants.KEY_PAGEUP||k==InputConstants.KEY_PAGEDOWN){
                boolean changed=page(k==InputConstants.KEY_PAGEUP?-1:1);
                if(changed&&!cards.isEmpty())setFocused(cards.get(0));
                if(changed)return true;
            }
            if(getFocused() instanceof CardButton b){
                int sign=selected!=null?(k==InputConstants.KEY_LEFT?-1:k==InputConstants.KEY_RIGHT?1:0):
                    (k==InputConstants.KEY_UP?-1:k==InputConstants.KEY_DOWN?1:0);
                if(sign!=0){
                    int index=b.index+sign*(selected!=null?1:layout.columns());
                    int size=selected!=null?TIERS.length:visibleCategories.size();
                    if(index>=0&&index<size&&card(index)==null&&page(sign)){
                        CardButton next=card(index);if(next!=null)setFocused(next);return true;
                    }
                }
            }
        }
        return super.keyPressed(event);
    }
    private CardButton card(int index){for(int i=0;i<cards.size();i++){CardButton b=cards.get(i);if(b.index==index)return b;}return null;}
    private CardButton preview(int mx,int my){
        if(keyboard()&&getFocused() instanceof CardButton b&&b.tier!=null)return b;
        for(int i=0;i<cards.size();i++){CardButton b=cards.get(i);if(b.contains(mx,my))return b;}
        CardButton b=pinned==null?null:card(pinned.ordinal());
        return b!=null?b:cards.isEmpty()?null:cards.get(0);
    }
    private static float smooth(long age,int duration){
        float v=Math.max(0,Math.min(1,age/(float)duration));return v*v*(3f-2f*v);
    }
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float partial){}
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float partial){
        extractBlurredBackground(g);EconomyStyle.worldBackdrop(g,width,height);
        var p=EconomyStyle.theme();var panel=layout.panel();var body=layout.body();
        frameTime=Util.getMillis();
        float entered=openedAt<0?1:smooth(frameTime-openedAt,200);
        visibility=entered;deltaY=Math.round((1-entered)*8);
        int px=panel.x(),py=panel.y()+deltaY,pw=panel.width(),ph=panel.height();
        close.setY(py+EconomyStyle.HEADER_TOP);
        for(int i=0;i<cards.size();i++){CardButton b=cards.get(i);b.setY(b.homeY+deltaY);}
        EconomyStyle.window(g,px,py,pw,ph,.84f+.16f*entered);
        centered(g,heading,px+pw/2,py+8,pw-72,p.text(),1f);
        if(!fits){
            centered(g,COMPACT_HINT,px+pw/2,py+ph/2,pw-16,p.muted(),.9f);
            super.extractRenderState(g,mx,my,partial);closeNavigation.rendered();return;
        }
        centered(g,completion,px+pw/2,py+20,pw-64,p.muted(),1f);
        EconomyStyle.panel(g,body.x(),body.y()+deltaY,body.width(),body.height(),p.panel(),p.panel());
        CardButton target=selected==null?null:preview(mx,my);
        shownTier=target==null?-1:target.index;
        super.extractRenderState(g,mx,my,partial);
        if(target!=null){
            var d=layout.details();int dx=d.x(),dy=d.y()+deltaY;
            // The sheet stays lit while crossing adjacent cards. Only the pointer glides;
            // double-drawing translucent sheets made the whole lower panel visibly blink on a sweep.
            float ease=pointerAt<0?1f:(float)-Math.expm1(-Math.max(0,frameTime-pointerAt)/46.0);
            pointerX+=(target.centerX()-pointerX)*ease;pointerAt=frameTime;
            AchievementDetailPanel.draw(g,font,dx,dy,d.width(),d.height(),pointerX,target.detail,entered);
            if(target.detail==null)centered(g,LOADING,dx+d.width()/2,dy+d.height()/2-4,d.width()-16,p.muted(),.84f);
        }
        if(layout.maxFirst()>0)scrollHint(g,body,p);
        closeNavigation.rendered();
    }
    private void scrollHint(GuiGraphicsExtractor g,AchievementLayout.Rect body,EconomyStyle.Palette p){
        boolean horizontal=selected!=null;int stepCount=layout.maxFirst()+1;
        int track=horizontal?body.width()-8:body.height()-8,thumb=Math.max(4,track/stepCount);
        if(track<8)return;
        int offset=(track-thumb)*first/layout.maxFirst();
        if(horizontal){
            int x=body.x()+4,y=body.y()+deltaY+body.height()-3;
            GamblingTheme.economyRoundedBar(g,x,y,track,2,p.inset());GamblingTheme.economyRoundedBar(g,x+offset,y,thumb,2,p.accent());
        }else{
            int x=body.x()+body.width()-3,y=body.y()+deltaY+4;
            GamblingTheme.economyRoundedBar(g,x,y,2,track,p.inset());GamblingTheme.economyRoundedBar(g,x,y+offset,2,thumb,p.accent());
        }
    }
    /** Pick a real word boundary rather than turning a long localized caption into microscopic text. */
    private int titleBreak(Component caption,int room){
        if(font.width(caption)*.9f<=room)return -1;
        String s=caption.getString();int best=-1,narrowest=Integer.MAX_VALUE;
        for(int i=1;i<s.length()-1;i++)if(s.charAt(i)==' '){
            int max=Math.max(font.width(s.substring(0,i)),font.width(s.substring(i+1)));
            if(max<narrowest){narrowest=max;best=i;}
        }
        return best;
    }
    private void centered(GuiGraphicsExtractor g,Component text,int center,int y,int room,int color,float cap){
        int tw=font.width(text);float scale=Math.min(cap,Math.max(1,room)/(float)Math.max(1,tw));
        g.pose().pushMatrix();g.pose().translate((float)center,(float)y);g.pose().scale(scale,scale);
        UiEditBridge.drawString(g,font,text,-tw/2,0,color,!EconomyStyle.theme().light());g.pose().popMatrix();
    }
    static void trophy(GuiGraphicsExtractor g,int x,int y,int size,int color){
        for(int j=0;j<CUP.length;j++)for(int i=0;i<CUP[j].length();i++)if(CUP[j].charAt(i)=='#')
            g.fill(x+i*size/9,y+j*size/9,x+(i+1)*size/9,y+(j+1)*size/9,color);
    }
    private static void icon(GuiGraphicsExtractor g,Category c,int x,int y,int size,int tint){
        if(size>=9)g.blit(RenderPipelines.GUI_TEXTURED,ICONS[c.ordinal()],x,y,0f,0f,size,size,256,256,256,256,tint);
    }
    private static void progressBar(GuiGraphicsExtractor g,int x,int y,int w,int progress,int ink){
        if(w<=0)return;
        GamblingTheme.economyRoundedBar(g,x,y,w,4,EconomyStyle.theme().inset());
        int filled=w*Math.clamp(progress,0,10000)/10000;
        if(filled>0)GamblingTheme.economyRoundedBar(g,x,y,filled,4,ink);
    }

    private final class CardButton extends Button {
        final Category c;
        final Tier tier;
        final int index,homeY,seed;
        final Component caption,material,lineOne,lineTwo;
        final boolean twoLineTitles;
        final AchievementLayout.Face face;
        final EconomyStyle.Motion motion=new EconomyStyle.Motion(),previewMotion=new EconomyStyle.Motion();
        private int milestones;
        private AchievementDisplayProgress.Summary progress;
        private Component footer=DASH,compactFooter=DASH;
        private boolean earned,ready;
        private AchievementDetailPanel.Model detail;
        private long clicked=-1;
        private final AchievementCardMotion.ParticleClock particleClock=new AchievementCardMotion.ParticleClock();
        CardButton(int index,int x,int y,int w,int h,Category c,Tier tier,boolean twoLineTitles){
            super(x,y,w,h,tier==null?category(c):title(c,tier),b->{},n->n.get());
            this.index=index;this.c=c;this.tier=tier;homeY=y;caption=getMessage();
            material=tier==null?null:t("tier."+key(tier));this.twoLineTitles=twoLineTitles;
            face=AchievementLayout.face(w,h,tier!=null,twoLineTitles);seed=11+c.ordinal()*7+(tier==null?0:tier.ordinal()+1);
            int br=twoLineTitles?titleBreak(caption,w-12):-1;
            String name=br<0?"":caption.getString();
            lineOne=br<0?caption:Component.literal(name.substring(0,br));
            lineTwo=br<0?null:Component.literal(name.substring(br+1));
        }
        void refresh(){
            milestones=count(c);if(tier==null)return;
            var rule=evaluated.get(c.ordinal()*TIERS.length+tier.ordinal());
            earned=(earnedMask&(1<<(c.ordinal()*TIERS.length+tier.ordinal())))!=0;
            ready=AchievementRules.prerequisite(earnedMask,c,tier);
            Locale locale=minecraft==null?Locale.US:Locale.forLanguageTag(minecraft.getLanguageManager().getSelected().replace('_','-'));
            var supply=snapshot==null?null:snapshot.supply();
            progress=AchievementDisplayProgress.summarize(rule,supply,earned);
            footer=(!earned&&snapshot==null)||!progress.known()?DASH:Component.literal(AchievementDisplayProgress.percent(progress.basisPoints(),progress.belowPrecision(),locale));
            compactFooter=footer;
            if((earned||snapshot!=null)&&progress.known()&&progress.conditions().size()>1){
                // Full localized label for normal widths and narration; preserve readable digits
                // on the narrow tier cards instead of shrinking long locale labels to tiny text.
                compactFooter=footer.copy().append(" \u00b7 ").append(progress.completed()+"/"+progress.conditions().size());
                footer=footer.copy().append(" \u00b7 ").append(t("conditions_completed",progress.completed(),progress.conditions().size()));
            }else if(!earned&&snapshot!=null&&c==Category.EXCHANGE&&tier==Tier.NETHERITE&&supply!=null&&supply.known()&&!supply.symbol().isEmpty()){
                footer=Component.literal(supply.symbol()+" \u00b7 ").append(footer);
            }
            detail=snapshot==null?null:AchievementDetailPanel.model(rule,earned,ready,snapshot.miningPartial()&&c==Category.MINING,locale,supply);
            // Locked cards remain available for keyboard preview; activation can never grant a tier.
            var narration=material.copy().append(": ").append(caption).append(", ").append(footer);
            if(earned||!ready)narration.append(", ").append(earned?t("earned"):t("previous_tier"));
            setMessage(narration);
        }
        int centerX(){return getX()+getWidth()/2;}
        boolean contains(int mx,int my){return mx>=getX()&&mx<getX()+getWidth()&&my>=getY()&&my<getY()+getHeight();}
        @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubled){
            return (tier==null||earned)&&super.mouseClicked(event,doubled);
        }
        @Override public boolean keyPressed(KeyEvent event){return (tier==null||earned)&&super.keyPressed(event);}
        @Override public void onPress(InputWithModifiers input){
            if(tier==null){openCategory(c);return;}
            if(!earned)return;
            pinned=tier;
            long now=Util.getMillis();
            particleClock.press(now);
            if(clicked<0||now-clicked>=500)clicked=now;
        }
        @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float partial){
            int x=getX(),y=getY(),w=getWidth(),h=getHeight(),cx=centerX();var p=EconomyStyle.theme();
            boolean overview=tier==null,hot=contains(mx,my)||keyboard()&&isFocused();
            motion.update(hot);
            float hover=motion.hover();
            long age=clicked<0?-1:frameTime-clicked;
            float flash=earned?AchievementCardFx.clickEnvelope(age):0;
            boolean bright=AchievementCardPalette.bright(tier,milestones,earned);
            int tint=AchievementCardPalette.tint(p,tier,milestones,earned);
            boolean previewed=!overview&&index==shownTier;
            previewMotion.update(previewed);
            int edge=AchievementCardPalette.edge(p,tint,bright,hover,flash,previewMotion.hover());
            int faceInk=AchievementCardPalette.face(p,tint,bright,hover,flash);
            int depth=AchievementCardPalette.depth(p,tint,bright);
            EconomyStyle.panel(g,x,y+2,w,h-2,depth,depth);
            EconomyStyle.panel(g,x,y,w,h-2,faceInk,edge);

            int size=face.iconSize(),ix=(x+(w-size)/2),iy=y+face.iconY();
            if(size>=9&&bright){
                // Emission originates at the cell's lower lip. Ink, labels and all status marks sit above it.
                AchievementCardFx.draw(g,x,y,w,h-2,tint,overview?1:tier.ordinal(),seed,frameTime,age,hover,visibility,
                          c.ordinal(),ix,iy,size,overview?frameTime:particleClock.time(frameTime));
            }
            // Fixed-size artwork and scoped glyph-only halo: the dark badge and its border never glow.
            icon(g,c,ix,iy,size,tint);
            if(bright)AchievementGlyphGlow.draw(g,c,ix,iy,size,tint,hover,flash,visibility);
            int s=face.lockSize();
            if(s>0){
                int sx=x+(w-s)/2,sy=y+face.lockY();
                if(earned||overview&&milestones==5)AchievementSheetInk.check(g,sx,sy,s,p.positive());
                else if(!overview)LaptopShopScreen.drawShopLock(g,sx,sy,ShopLockRaster.spans(s==5),LaptopShopScreen.studyLockInk(p.light(),false),p.light());
            }
            int room=w-12;
            if(!overview&&face.tierY()>=0)centered(g,material,cx,y+face.tierY(),room,AchievementTierColors.argb(tier),1f);
            if(face.titleY()>=0){
                int yTitle=y+face.titleY(),ink=bright?p.text():p.muted();
                centered(g,lineOne,cx,yTitle+(twoLineTitles&&lineTwo==null?5:0),room,ink,1f);
                if(lineTwo!=null)centered(g,lineTwo,cx,yTitle+10,room,ink,1f);
            }
            if(face.footerY()>=0)centered(g,overview?COUNTS[milestones]:(font.width(footer)*.80f<=room?footer:compactFooter),cx,y+face.footerY(),room,tint,1f);
            if(face.barY()>=0){
                int baseline=y+face.barY();
                if(overview){
                    int gap=4,pip=Math.max(2,Math.min(16,(w-16-gap*4)/5)),start=cx-(pip*5+gap*4)/2;
                    for(int i=0;i<5;i++)GamblingTheme.economyRoundedBar(g,start+i*(pip+gap),baseline,pip,4,i<milestones?AchievementTierColors.argb(i):p.inset());
                }else if(progress!=null){
                    int n=progress.conditions().size(), gap=n>1?2:0, available=Math.max(0,w-16-gap*(n-1));
                    for(int i=0;i<n;i++){
                        int from=available*i/n,to=available*(i+1)/n;
                        progressBar(g,x+8+from+i*gap,baseline,to-from,snapshot==null&&!earned?0:progress.conditions().get(i).basisPoints(),p.positive());
                    }
                }
            }
        }
    }
}
