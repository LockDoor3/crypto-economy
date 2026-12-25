package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.achievement.AchievementRules;
import com.sss.cryptoeconomy.achievement.AchievementLayout;
import com.sss.cryptoeconomy.achievement.AchievementRules.Category;
import com.sss.cryptoeconomy.achievement.AchievementRules.Tier;
import com.sss.cryptoeconomy.client.EconomyStyle;
import com.sss.cryptoeconomy.client.UiEditBridge;
import com.sss.gambling.GamblingTheme;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

/** Native laptop achievements. Only the server snapshot can color a tier as earned. */
final class AchievementScreen extends Screen {
    private static final String PREFIX="crypto_economy.achievement.";
    private static final int[] TIER_COLORS={0xffc78a60,0xffc9d0d5,0xffffd063,0xff65dbe7,0xffb788e6};
    private static final int[] CATEGORY_COLORS={0xffc7b1ea,0xffdfbd57,0xffba8550,0xff43a484,0xff469cdb,0xff8a70ce};
    private static final String[] ICONS={"","realty","shop","mining_payouts","exchange","gambling"};
    private static final String[] CUP={"##.....##","#########","#.#####.#","#.#####.#",".#######.","..#####..","....#....","....#....","..#####.."};
    private final LaptopScreen parent;
    private final LaptopMenu menu;
    private Category selected;
    private int visible=-1,ticks,requestedAt=-100;
    private int x,y,w,h,bodyTop,bodyBottom,bodyInset,scrollRow,maxScrollRow;
    private UUID nonce;
    private AchievementProgress.Snapshot snapshot;
    private List<AchievementRules.Card> evaluated=AchievementRules.evaluate(AchievementRules.Stats.empty());
    private final List<CardButton> cards=new ArrayList<>();
    private boolean fits;
    AchievementScreen(LaptopScreen parent,LaptopMenu menu){super(t("title"));this.parent=parent;this.menu=menu;}
    static Component t(String key,Object... values){return Component.translatable(PREFIX+key,values);}
    private static String key(Enum<?> value){return value.name().toLowerCase(Locale.ROOT);}
    private static Component category(Category c){return t("category."+key(c));}
    private static Component title(Category c,Tier tier){return t(key(c)+"."+key(tier));}
    private boolean shown(Category c){return (visible&(1<<c.ordinal()))!=0;}
    private int mask(){return AchievementRules.sequentialMask(AchievementClientState.earnedMask()|(snapshot==null?0:snapshot.mask()));}
    private List<AchievementRules.Card> policy(){return evaluated;}
    @Override public boolean isPauseScreen(){return false;}
    @Override public void onClose(){
        if(minecraft!=null&&minecraft.player!=null&&minecraft.player.containerMenu==menu)minecraft.gui.setScreen(parent);
        else if(minecraft!=null)minecraft.gui.setScreen(null);
    }
    private void request(){if(minecraft!=null&&minecraft.player!=null&&minecraft.player.containerMenu==menu){nonce=UUID.randomUUID();requestedAt=ticks;AchievementWire.request(menu,nonce);}}
    @Override protected void init(){
        visible=AchievementClientState.visible();if(selected!=null&&!shown(selected))selected=null;
        w=Math.min(440,width-16);h=Math.min(312,height-16);x=(width-w)/2;y=(height-h)/2;
        fits=w>=176&&h>=122;cards.clear();if(!fits)return;
        var close=addRenderableWidget(new Button(x+w-27,y+7,19,18,t("close"),b->onClose(),n->n.get()){
            final EconomyStyle.Motion motion=new EconomyStyle.Motion();
            @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float partial){
                motion.update(isHoveredOrFocused());EconomyStyle.headerClose(g,getX(),getY(),getWidth(),getHeight(),true,motion.hover(),motion.depression());
            }
        });
        close.setTooltip(Tooltip.create(t("close")));
        List<Category> categories=new ArrayList<>();for(var c:Category.values())if(shown(c))categories.add(c);
        var layout=AchievementLayout.fit(w,h,categories.size(),selected==null?categories.size():5,scrollRow);
        int n=categories.size()+1,columns=layout.tabColumns();
        int pad=8,gap=4,tabH=layout.tabHeight(),span=w-2*pad;
        for(int i=0;i<n;i++){
            int row=i/columns,col=i%columns,count=Math.min(columns,n-row*columns);
            int cell=(span-(columns-1)*gap)/columns,offset=(span-(count*cell+(count-1)*gap))/2;
            Category c=i==0?null:categories.get(i-1);
            addRenderableWidget(EconomyStyle.widget(x+pad+offset+col*(cell+gap),y+layout.tabsTop()+row*(tabH+gap),cell,tabH,
                c==null?t("all"):category(c),selected==c,b->{selected=c;scrollRow=0;rebuildWidgets();}));
        }
        bodyTop=y+layout.bodyTop();bodyBottom=y+layout.bodyBottom();bodyInset=layout.frameInset();scrollRow=layout.scrollRow();maxScrollRow=layout.maxScrollRow();
        for(var b:layout.cards()){
            int i=b.index();var card=new CardButton(x+b.x(),y+b.y(),b.width(),b.height(),
                selected==null?categories.get(i):selected,selected==null?null:Tier.values()[i]);
            cards.add(addRenderableWidget(card));
        }
        if(nonce==null)request();
    }
    @Override public boolean mouseScrolled(double mx,double my,double horizontal,double amount){
        if(amount!=0&&maxScrollRow>0&&my>=bodyTop&&my<bodyBottom){int next=Math.max(0,Math.min(maxScrollRow,scrollRow-(int)Math.signum(amount)));if(next!=scrollRow){scrollRow=next;rebuildWidgets();}return true;}
        return super.mouseScrolled(mx,my,horizontal,amount);
    }
    @Override public void tick(){
        ticks++;
        if(!AchievementClientState.enabled()||minecraft==null||minecraft.player==null||minecraft.player.containerMenu!=menu){onClose();return;}
        if(visible!=AchievementClientState.visible()){rebuildWidgets();}
        var fresh=nonce==null?null:AchievementClientState.take(nonce);
        if(fresh!=null){snapshot=fresh;evaluated=AchievementRules.evaluate(fresh.stats());nonce=null;}
        if(ticks-requestedAt>=40)request();
        for(var c:cards)c.active=c.tier==null||c.earned();
    }
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float partial){}
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float partial){
        extractBlurredBackground(g);EconomyStyle.worldBackdrop(g,width,height);
        var p=EconomyStyle.theme();
        if(!fits){UiEditBridge.drawCenteredString(g,font,t("reduce_scale"),width/2,height/2,p.text());return;}
        EconomyStyle.window(g,x,y,w,h);
        centered(g,t("title"),x+w/2,y+11,w-64,p.text(),1f);
        int all=0,total=0;for(var c:Category.values())if(shown(c)){all+=Integer.bitCount((mask()>>(c.ordinal()*5))&31);total+=5;}
        centered(g,snapshot==null?t("loading"):t("completion",all,total),x+w/2,y+22,w-20,p.muted(),.84f);
        // Match Choose Apps exactly: all cards live on one rounded, recessed body.
        EconomyStyle.panel(g,x+bodyInset,bodyTop,w-2*bodyInset,bodyBottom-bodyTop,p.panel(),p.panel());
        super.extractRenderState(g,mx,my,partial);
        if(maxScrollRow>0){
            int trackTop=bodyTop+4,track=Math.max(1,bodyBottom-bodyTop-8),thumb=Math.max(5,track/(maxScrollRow+1));
            int at=trackTop+(track-thumb)*scrollRow/maxScrollRow,rx=x+w-bodyInset-3;
            GamblingTheme.economyRoundedBar(g,rx,trackTop,2,track,p.inset());
            GamblingTheme.economyRoundedBar(g,rx,at,2,thumb,p.accent());
        }
        if(snapshot!=null&&selected==Category.MINING&&snapshot.miningPartial())
            centered(g,t("mining_partial"),x+w/2,y+h-15,w-16,p.muted(),.75f);
        else if(selected!=null)centered(g,t("reward."+key(selected)),x+w/2,y+h-15,w-16,p.muted(),.78f);
        for(var c:cards)if(c.tier!=null&&mx>=c.getX()&&mx<c.getX()+c.getWidth()&&my>=c.getY()&&my<c.getY()+c.getHeight()){
            g.nextStratum();c.details(g,mx,my);break;
        }
    }
    private void centered(GuiGraphicsExtractor g,Component text,int center,int y,int room,int color,float cap){
        float scale=Math.min(cap,Math.max(1,room)/(float)Math.max(1,font.width(text)));
        g.pose().pushMatrix();g.pose().translate((float)center,(float)y);g.pose().scale(scale,scale);
        UiEditBridge.drawString(g,font,text,-font.width(text)/2,0,color,!EconomyStyle.theme().light());g.pose().popMatrix();
    }
    static void trophy(GuiGraphicsExtractor g,int x,int y,int size,int color){
        for(int j=0;j<CUP.length;j++)for(int i=0;i<CUP[j].length();i++)if(CUP[j].charAt(i)=='#')
            g.fill(x+i*size/9,y+j*size/9,x+(i+1)*size/9,y+(j+1)*size/9,color);
    }
    private void icon(GuiGraphicsExtractor g,Category c,int x,int y,int size,int tint){
        if(size<9)return;
        if(c==Category.GENERAL){
            var p=EconomyStyle.theme();
            EconomyStyle.panel(g,x,y,size,size,EconomyStyle.mix(p.inset(),tint,.09f),EconomyStyle.mix(p.border(),tint,.16f));
            int symbol=Math.max(9,Math.round(size*.57f));
            trophy(g,x+(size-symbol)/2,y+(size-symbol)/2,symbol,tint);
        }else g.blit(RenderPipelines.GUI_TEXTURED,Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"textures/gui/achievement_icons/"+ICONS[c.ordinal()]+".png"),
            x,y,0f,0f,size,size,256,256,256,256,tint);
    }
    private static void progressBar(GuiGraphicsExtractor g,int x,int y,int w,int h,int progress,int ink){
        if(w<=0||h<=0)return;
        GamblingTheme.economyRoundedBar(g,x,y,w,h,EconomyStyle.theme().inset());
        int filled=(int)((long)w*Math.max(0,Math.min(10000,progress))/10000);
        if(filled>0)GamblingTheme.economyRoundedBar(g,x,y,filled,h,ink);
    }
    private static String fraction(AchievementRules.Requirement requirement){
        var m=requirement.metric();
        return switch(m){
            case WEALTH,BUILD_SPENT,MINING_USDT,TRADING_PROFIT,CRYPTO_VALUE,BEST_NET_WIN,ALL_GAMES_BEST_NET_WIN,GAMBLING_TURNOVER ->
                new BigDecimal(requirement.current(),2).stripTrailingZeros().toPlainString()+" / "+new BigDecimal(requirement.target(),2).stripTrailingZeros().toPlainString()+" USDT";
            case BEST_WIN_MULTIPLIER -> new BigDecimal(requirement.current(),2).stripTrailingZeros().toPlainString()+"x / "+new BigDecimal(requirement.target(),2).stripTrailingZeros().toPlainString()+"x";
            default -> requirement.current()+" / "+requirement.target();
        };
    }
    private final class CardButton extends Button {
        final Category c;final Tier tier;
        final EconomyStyle.Motion motion=new EconomyStyle.Motion();
        private long clicked=-1;
        CardButton(int x,int y,int w,int h,Category c,Tier tier){
            super(x,y,w,h,tier==null?category(c):title(c,tier),b->{},n->n.get());this.c=c;this.tier=tier;
            this.active=tier==null||earned();
        }
        boolean earned(){return tier!=null&&(mask()&(1<<(c.ordinal()*5+tier.ordinal())))!=0;}
        AchievementRules.Card rule(){return policy().get(c.ordinal()*5+tier.ordinal());}
        @Override public void onPress(net.minecraft.client.input.InputWithModifiers input){
            if(tier==null){selected=c;scrollRow=0;rebuildWidgets();}
            else if(earned()){motion.press();clicked=Util.getMillis();}
        }
        @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float partial){
            int bx=getX(),baseY=getY(),bw=getWidth(),bh=getHeight();var p=EconomyStyle.theme();
            boolean hot=mx>=bx&&mx<bx+bw&&my>=baseY&&my<baseY+bh;
            boolean unlocked=earned(),overview=tier==null;
            motion.update(hot&&(overview||unlocked));
            float hover=motion.hover();
            int by=baseY+Math.round(motion.depression()*2f);
            int tint=overview?EconomyStyle.mix(CATEGORY_COLORS[c.ordinal()],p.accent(),.16f):unlocked?TIER_COLORS[tier.ordinal()]:p.muted();
            int count=overview?Integer.bitCount((mask()>>(c.ordinal()*5))&31):0;
            float time=clicked<0?1:Math.min(1,(Util.getMillis()-clicked)/850f);
            float flash=unlocked&&time<1?(float)Math.sin(time*Math.PI):0;
            float energy=unlocked?(tier.ordinal()+1)/5f:overview?.65f:0;
            // The same raised card construction, body tint and two-pixel depth as LaptopScreen.app.
            int edge=EconomyStyle.mix(p.border(),tint,overview||unlocked?.34f+.40f*hover+flash*.12f:.14f);
            int face=EconomyStyle.mix(p.button(),tint,overview||unlocked?.11f+energy*.07f+.13f*hover+flash*.08f:.025f);
            int depth=EconomyStyle.mix(p.inset(),tint,overview||unlocked?.15f:.05f);
            EconomyStyle.panel(g,bx,baseY+2,bw,bh-2,depth,depth);
            EconomyStyle.panel(g,bx,by,bw,bh-2,face,edge);
            var content=AchievementLayout.content(bw,bh);
            int center=bx+bw/2;
            if(!overview&&!unlocked){
                // Exactly the Shop raster, core and halo colors, centered in a reserved top row.
                boolean tiny=content.lockSize()==5;
                LaptopShopScreen.drawShopLock(g,center-content.lockSize()/2,by+content.lockY(),
                        ShopLockRaster.spans(tiny),LaptopShopScreen.studyLockInk(p.light(),false),p.light());
            }
            if(!content.full()){
                centered(g,overview?category(c):title(c,tier),center,by+content.titleY(),bw-12,overview||unlocked?p.text():p.muted(),.92f);
                return;
            }
            int size=content.iconSize(), iconY=by+content.iconY();
            if(size>=9){
                // Centered badge animation: a breathing, tier-colored rounded halo, not a square flash.
                int cy=iconY+size/2;
                float scale=1f+hover*.035f+flash*.075f;
                int drawSize=Math.min(size+2,Math.round(size*scale));
                int drawX=center-drawSize/2,drawY=cy-drawSize/2;
                if(unlocked||overview){
                    float reach=Math.min(6f+flash*1.5f,Math.min(drawY-by-3,by+content.titleY()-drawY-drawSize-3));
                    reach=Math.min(reach,Math.min(drawX-bx-4,bx+bw-drawX-drawSize-4));
                    GamblingTheme.achievementIconGlow(g,drawX,drawY,drawSize,tint,reach,.42f+energy*.50f+hover*.8f+flash*1.25f);
                }
                icon(g,c,drawX,drawY,drawSize,tint);
                if((unlocked||overview)&&size>=26){
                    // Slow hover glints and a short outward tier-colored burst. Keep them outside
                    // the emblem, inside the card face and above the caption at every scale.
                    int sparkleCount=flash>0?4+tier.ordinal():hover>.2f?3:0;
                    if(GamblingTheme.reducedGlow())sparkleCount=Math.min(sparkleCount,3);
                    double turn=flash>0?time*2.7:Util.getMillis()/1350.0+c.ordinal()*.83;
                    for(int i=0;i<sparkleCount;i++){
                        double angle=turn+i*2*Math.PI/sparkleCount;
                        double dx=Math.cos(angle),dy=Math.sin(angle);
                        float radius=(float)((drawSize/2f+2+(flash>0?time*5:0))/Math.max(Math.abs(dx),Math.abs(dy)));
                        int sx=center+Math.round((float)dx*radius),sy=cy+Math.round((float)dy*radius);
                        float fade=flash>0?flash:hover*(.6f+.4f*(float)Math.sin(turn*2+i));
                        int opacity=Math.round((flash>0?220:112)*fade);
                        if(sx>=bx+8&&sx<=bx+bw-8&&sy>=by+6&&sy<=by+content.titleY()-5&&opacity>0){
                            int ink=EconomyStyle.alpha(tint,opacity);
                            g.fill(sx-2,sy,sx+3,sy+1,ink);g.fill(sx,sy-2,sx+1,sy+3,ink);
                            g.fill(sx,sy,sx+1,sy+1,EconomyStyle.alpha(0xffffffff,opacity));
                        }
                    }
                }
            }
            // Text belongs below the icon, exactly like the Apps chooser.
            centered(g,overview?category(c):title(c,tier),center,by+content.titleY(),bw-14,overview||unlocked?p.text():p.muted(),.98f);
            int footer=by+content.footerY();
            if((unlocked||overview&&count==5)&&bw>=70&&bh>=62){
                int badgeX=bx+bw-13,badgeY=by+7;
                int ink=EconomyStyle.mix(tint,p.positive(),.42f);
                // Small completed mark, kept clear from the larger central emblem.
                g.fill(badgeX,badgeY+3,badgeX+2,badgeY+5,ink);
                g.fill(badgeX+2,badgeY+4,badgeX+4,badgeY+6,ink);
                g.fill(badgeX+4,badgeY+2,badgeX+6,badgeY+4,ink);
                g.fill(badgeX+6,badgeY,badgeX+8,badgeY+2,ink);
            }
            if(overview){
                // Five material-colored milestones make each category readable at a glance.
                int pipW=Math.max(6,Math.min(18,(bw-36)/5)),gap=3,total=pipW*5+gap*4;
                int start=center-total/2;
                for(int i=0;i<5;i++){
                    int color=i<count?TIER_COLORS[i]:p.inset();
                    GamblingTheme.economyRoundedBar(g,start+i*(pipW+gap),footer+8,pipW,4,color);
                }
                centered(g,Component.literal(count+"/5"),center,footer,bw-12,count==5?tint:p.muted(),.79f);
            }else{
                boolean ready=AchievementRules.prerequisite(mask(),c,tier);
                int progress=unlocked?10000:rule().progress();
                Component footerText=t("tier."+key(tier)).copy().append("  ·  "+(ready||unlocked?progress/100+"%":"—"));
                centered(g,footerText,center,footer,bw-12,unlocked?tint:p.muted(),.76f);
                progressBar(g,bx+9,footer+8,bw-18,4,ready||unlocked?progress:0,p.positive());
            }
        }
        void details(GuiGraphicsExtractor g,int mx,int my){
            var rule=rule();var p=EconomyStyle.theme();
            boolean blocked=!earned()&&!AchievementRules.prerequisite(mask(),c,tier);
            int desiredHeight=19+rule.requirements().size()*27+(tier==Tier.NETHERITE?12:0)+(blocked?12:0);
            var bounds=AchievementLayout.tooltip(AchievementScreen.this.width,AchievementScreen.this.height,mx,my,200,desiredHeight);
            int tx=bounds.x(),ty=bounds.y(),tw=bounds.width(),th=bounds.height();
            EconomyStyle.panel(g,tx,ty,tw,th,p.window(),p.border());
            centered(g,earned()?t("earned"):title(c,tier),tx+tw/2,ty+4,tw-8,earned()?p.positive():p.text(),.92f);
            int yy=ty+15;
            if(blocked){centered(g,t("previous_tier"),tx+tw/2,yy,tw-8,p.muted(),.8f);yy+=12;}
            for(var req:rule.requirements()){
                centered(g,t("metric."+key(req.metric())),tx+tw/2,yy,tw-8,p.text(),.8f);
                centered(g,Component.literal(fraction(req)),tx+tw/2,yy+9,tw-8,p.muted(),.76f);
                progressBar(g,tx+5,yy+19,tw-10,4,req.progress(),p.positive());yy+=27;
            }
            if(tier==Tier.NETHERITE)centered(g,t("reward."+key(c)),tx+tw/2,yy,tw-8,p.muted(),.70f);
        }
    }
}
