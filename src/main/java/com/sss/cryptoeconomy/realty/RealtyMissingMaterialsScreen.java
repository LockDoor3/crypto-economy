package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.client.OwnedPanelWidgets;

import com.sss.cryptoeconomy.realty.RealtyOrdersCodec.Op;

import com.sss.cryptoeconomy.client.EconomyStyle;
import com.sss.gambling.GamblingTheme;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

final class RealtyMissingMaterialsScreen extends Screen implements com.sss.cryptoeconomy.client.ShopIconResolution, OwnedPanelWidgets.Owner {
    private final OwnedPanelWidgets ownedPanelWidgets=new OwnedPanelWidgets();
    @Override public OwnedPanelWidgets ownedPanelWidgets(){return ownedPanelWidgets;}

    private final com.sss.cryptoeconomy.client.MenuNavigationPress menuNavigation = new com.sss.cryptoeconomy.client.MenuNavigationPress(
            () -> minecraft != null && minecraft.gui.screen() == this && !com.sss.cryptoeconomy.client.UiEditBridge.previewing(this));
    private static final int PAD=7, INSET=4, SCROLL_GAP=3, ROW=23, BUTTON=18;
    private static final String KEY="crypto_economy.realty.order_detail.";
    private final Screen parent;
    private final UUID order;
    private final RealtyMaterialsScroll wheel=new RealtyMaterialsScroll();
    private List<RealtyBuild.MissingMaterial> rows=List.of();
    private UUID missingTicket;
    private ModalLayout layout;

    record ModalLayout(int x,int y,int width,int height){
        static ModalLayout fit(int screenWidth,int screenHeight){
            int w=Math.min(392,Math.max(0,screenWidth-16)),h=Math.min(244,Math.max(0,screenHeight-16));
            return new ModalLayout((screenWidth-w)/2,(screenHeight-h)/2,w,h);
        }
        int footer(){return y+height-PAD-BUTTON;}
        boolean stackedFooter(){return height>=166&&width>=200;}
        int bookmarkY(){return stackedFooter()?footer()-BUTTON-PAD:footer();}
        int actionX(int index,int columns){
            return listLeft()+index*PAD+(listRight()-listLeft()-(columns-1)*PAD)*index/columns;
        }
        int actionWidth(int index,int columns){return actionX(index+1,columns)-actionX(index,columns)-PAD;}
        int listLeft(){return x+PAD;}
        int listRight(){return x+width-PAD;}
        int trackX(){return listRight()-INSET-RealtyScrollbar.WIDTH;}
        int rowRight(){return trackX()-SCROLL_GAP;}
        int listFrameTop(){return y+24;}
        boolean columnHeader(){return height>=135;}
        int listTop(){return listFrameTop()+(columnHeader()?19:INSET);}
        int noteHeight(){return height>=194?33:height>=107?23:0;}
        int noteY(){return bookmarkY()-PAD-noteHeight();}
        int listBottom(){return Math.max(listTop(),noteY()-(noteHeight()>0?PAD:0)-INSET);}
    }
    private Button back, skip, bookmarks, deposit;
    private boolean depositing;
    private Component bookmarkNotice;
    private int scroll, refreshTicks, generation, thumbGrab;
    private boolean loading, loaded, applying, changed, draggingThumb, bookmarkUnavailable;

    RealtyMissingMaterialsScreen(Screen parent,UUID order){
        super(t("missing_stock"));
        this.parent=parent;
        this.order=order;
    }

    private static Component t(String key,Object... values){return Component.translatable(KEY+key,values);}
    @Override public boolean isPauseScreen(){return false;}

    @Override protected void init(){
        ownedPanelWidgets.begin(children());
        try{
            menuNavigation.cancel();
            layout=ModalLayout.fit(width,height);
            draggingThumb=false;
            int x=layout.listLeft(),w=layout.listRight()-x,y=layout.footer();
            if(w>=60&&layout.height()>=65){
                if(layout.stackedFooter()){
                    back=footerButton(0,2,y,"skip_cancel",b->onClose());
                    skip=footerButton(1,2,y,"skip_stock",b->select());
                    bookmarks=footerButton(0,2,layout.bookmarkY(),w>=300?"bookmark_missing":"bookmark_short",b->bookmark());
                    deposit=footerButton(1,2,layout.bookmarkY(),"deposit_stock",b->deposit());
                }else{
                    back=footerButton(0,4,y,"skip_back",b->onClose());
                    bookmarks=footerButton(1,4,y,"bookmark_short",b->bookmark());
                    skip=footerButton(2,4,y,"skip_stock_short",b->select());
                    deposit=footerButton(3,4,y,"deposit_short",b->deposit());
                }
            }else{back=skip=bookmarks=deposit=null;}
            scroll=wheel.limit(maxScroll());
            sync();
            refresh();
        }finally{
            ownedPanelWidgets.finish(children(),layout==null||layout.width()<52||layout.height()<65?null:new OwnedPanelWidgets.Bounds(layout.x(),layout.y(),layout.width(),layout.height()));
        }
    }

    private Button footerButton(int index,int columns,int y,String key,Button.OnPress action){
        if (key.equals("skip_cancel")||key.equals("skip_back"))
            return addRenderableWidget(EconomyStyle.navigationWidget(layout.actionX(index,columns),y,
                    layout.actionWidth(index,columns),BUTTON,t(key),b->menuNavigation.requestClose("back",()->!applying,()->action.onPress(b)),()->menuNavigation.pressed("back")));
        return addRenderableWidget(EconomyStyle.widget(layout.actionX(index,columns),y,
                layout.actionWidth(index,columns),BUTTON,t(key),action));
    }

    @Override public void tick(){
        menuNavigation.tick();
        if (minecraft == null || minecraft.gui.screen() != this) return;
        if(++refreshTicks>=24){refreshTicks=0;if(!applying)refresh();}
    }

    private void refresh(){
        var mc=minecraft;
        if(!RealtyOrdersRemote.ready(mc)||loading||applying)return;
        int request=++generation;
        loading=true;
        RealtyOrdersRemote.call(this,Op.MISSING,order,null,null,r->{
            if(mc.gui.screen()!=this||request!=generation)return;
            loading=false;loaded=r.ok;rows=r.missing;missingTicket=r.ticket;
            dragIfNeeded();
            scroll=wheel.limit(maxScroll());sync();
        });
    }

    private void dragIfNeeded(){if(maxScroll()==0)draggingThumb=false;}

    private void select(){
        if(!loaded||rows.isEmpty()||applying||visibleHeight()<ROW)return;
        var mc=minecraft;
        if(!RealtyOrdersRemote.ready(mc))return;
        ++generation;loading=false;applying=true;sync();
        RealtyOrdersRemote.call(this,Op.SKIP,order,null,missingTicket,r->{
            boolean accepted=r.ok;
            if(mc.gui.screen()!=this)return;
            applying=false;
            if(accepted){onClose();return;}
            changed=true;loaded=false;sync();refresh();
        });
    }

    private void deposit(){
        if(!loaded||applying||visibleHeight()<ROW||!canDeposit())return;
        var mc=minecraft;
        if(!RealtyOrdersRemote.ready(mc))return;
        int request=++generation;
        loading=false;applying=true;depositing=true;sync();
        RealtyOrdersRemote.call(this,Op.DEPOSIT,order,null,missingTicket,r->{
            boolean deposited=r.ok;
            if(mc.gui.screen()!=this||request!=generation)return;
            applying=false;depositing=false;changed=!deposited;loaded=false;
            sync();refresh();
        });
    }

    private void bookmark(){
        if(!loaded||applying||rows.isEmpty()||bookmarkUnavailable)return;
        var items=new LinkedHashSet<net.minecraft.world.item.Item>();
        for(var row:rows)if(row.count()>0)items.add(row.item());
        var result=RealtyJeiBookmarks.add(items);
        bookmarkUnavailable=!result.available();
        bookmarkNotice=bookmarkUnavailable?t("bookmark_unavailable"):
                t("bookmark_result",result.added(),result.existing(),result.skipped());
        sync();
    }

    private boolean canDeposit(){
        return rows.stream().anyMatch(row->row.depositable()>0);
    }

    private static boolean reserveFull(RealtyBuild.MissingMaterial row){
        return !row.needsStudy()&&row.count()>0&&row.capacity()==0;
    }

    private void sync(){
        if(skip==null)return;
        skip.active=loaded&&!applying&&rows.stream().anyMatch(r->!r.needsStudy())&&visibleHeight()>=ROW;
        skip.setMessage(t(applying&&!depositing?"skip_pending":layout.stackedFooter()?"skip_stock":"skip_stock_short"));
        deposit.active=loaded&&!applying&&visibleHeight()>=ROW&&canDeposit();
        deposit.setMessage(t(depositing?"deposit_pending":layout.stackedFooter()?"deposit_stock":"deposit_short"));
        back.active=!applying;
        bookmarks.active=!bookmarkUnavailable&&RealtyJeiBookmarks.isLoaded()&&loaded&&!applying&&!rows.isEmpty();
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent ceInput) {int key=ceInput.key();
        if(menuNavigation.pressed("back")){if((key==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE||(com.sss.cryptoeconomy.client.MenuCloseKeys.inventory(minecraft,ceInput)&&!com.sss.cryptoeconomy.client.MenuCloseKeys.textFocused(this))))com.sss.cryptoeconomy.client.MenuCloseKeys.accept(key);return true;}
        if((key==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE||(com.sss.cryptoeconomy.client.MenuCloseKeys.inventory(minecraft,ceInput)&&!com.sss.cryptoeconomy.client.MenuCloseKeys.textFocused(this)))){
            if(com.sss.cryptoeconomy.client.MenuCloseKeys.accept(key)){if(back==null)onClose();else if(back.visible&&back.active&&!applying)menuNavigation.requestClose("back",()->!applying,this::onClose);}
            return true;
        }
        return super.keyPressed(ceInput);
    }

    @Override public void onClose(){
        menuNavigation.cancel();
        if(!applying&&minecraft!=null){++generation;loading=false;minecraft.gui.setScreen(parent);}
    }

    private int visibleHeight(){return layout.listBottom()-layout.listTop();}
    private int maxScroll(){return visibleHeight()<=0?0:Math.max(0,rows.size()*ROW-visibleHeight());}
    private int thumbHeight(){
        int view=visibleHeight();
        return Math.min(view,Math.max(12,Math.round(view*(view/(float)(rows.size()*ROW)))));
    }
    private int thumbTop(){
        int travel=Math.max(0,visibleHeight()-thumbHeight());
        return layout.listTop()+Math.round(travel*(scroll/(float)Math.max(1,maxScroll())));
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal, double delta){
        if(menuNavigation.pressed("back"))return true;
        if(x>=layout.listLeft()&&x<layout.listRight()&&y>=layout.listTop()&&y<layout.listBottom()&&delta!=0){
            if(!draggingThumb)wheel.move(-delta*2*ROW,System.nanoTime(),maxScroll());
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, delta);
    }
    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent ceInput, boolean ceDouble) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(menuNavigation.pressed("back"))return true;
        if(button==0&&maxScroll()>0&&x>=layout.trackX()&&x<layout.trackX()+RealtyScrollbar.WIDTH
                &&y>=layout.listTop()&&y<layout.listBottom()){
            int top=thumbTop(),h=thumbHeight();
            thumbGrab=y>=top&&y<top+h?(int)(y-top):h/2;
            draggingThumb=true;
            dragThumb(y);
            return true;
        }
        return super.mouseClicked(ceInput,ceDouble);
    }
    private void dragThumb(double y){
        int travel=visibleHeight()-thumbHeight();
        if(travel>0)scroll=wheel.jump((int)Math.round(maxScroll()*(y-layout.listTop()-thumbGrab)/travel),maxScroll());
    }
    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent ceInput, double dx, double dy) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(menuNavigation.pressed("back"))return true;
        if(button==0&&draggingThumb){dragThumb(y);return true;}
        return super.mouseDragged(ceInput,dx,dy);
    }
    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent ceInput) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(button==0&&draggingThumb){draggingThumb=false;return true;}
        return super.mouseReleased(ceInput);
    }

    // Background is submitted explicitly before foreground. Never request a second blur.
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float partial) {}

    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float partial){
        extractBlurredBackground(g);
        EconomyStyle.worldBackdrop(g,width,height);
        var p=EconomyStyle.theme();
        int x=layout.x(),y=layout.y(),w=layout.width(),h=layout.height(),inner=Math.max(0,w-2*PAD);
        if(w<52||h<65)return;
        EconomyStyle.window(g,x,y,w,h,1f);
        com.sss.cryptoeconomy.client.UiEditBridge.drawCenteredString(g,font,font.plainSubstrByWidth(title.getString(),inner),x+w/2,y+9,p.text());
        var data=rows;
        int orange=p.light()?0xff923a00:0xffffb454;
        int listTop=layout.listTop(),listBottom=layout.listBottom(),rowLeft=layout.listLeft()+INSET;
        int rowRight=layout.rowRight(),countRight=rowRight-6;
        if(visibleHeight()>0&&rowRight>rowLeft){
            EconomyStyle.panel(g,layout.listLeft(),layout.listFrameTop(),inner,
                    listBottom+INSET-layout.listFrameTop(),p.panel(),p.border());
            if(layout.columnHeader()){
                String amount=t("missing_column_count").getString();
                int start=rowLeft+5;
                com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,font.plainSubstrByWidth(t("missing_column_item").getString(),
                        Math.max(0,countRight-font.width(amount)-9-start)),start,listTop-14,p.text(),false);
                com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,amount,countRight-font.width(amount),listTop-14,p.text(),false);
                g.fill(rowLeft,listTop-1,layout.listRight()-INSET,listTop,p.border());
            }
            scroll=wheel.sample(System.nanoTime(),maxScroll());
            g.enableScissor(rowLeft,listTop,rowRight,listBottom);
            try{
                if(data.isEmpty())com.sss.cryptoeconomy.client.UiEditBridge.drawCenteredString(g,font,font.plainSubstrByWidth(t(loaded?"skip_none":"skip_pending").getString(),
                        Math.max(0,rowRight-rowLeft-8)),(rowLeft+rowRight)/2,listTop+6,p.muted());
                int first=scroll/ROW,last=Math.min(data.size(),first+visibleHeight()/ROW+2);
                for(int i=first;i<last;i++){
                    var row=data.get(i);int top=listTop+i*ROW-scroll;
                    boolean hovered=mx>=rowLeft&&mx<rowRight&&my>=Math.max(top,listTop)&&my<Math.min(top+ROW,listBottom);
                    if(hovered)g.fill(rowLeft,top,rowRight,top+ROW-1,EconomyStyle.mix(p.panel(),p.accent(),.16f));
                    if(rowRight-rowLeft>38)g.item(new ItemStack(row.item()),rowLeft+4,top+3);
                    int base=top+(ROW-font.lineHeight)/2,start=rowLeft+23;
                    String count=row.needsStudy()?t("study_row",row.count()).getString():row.reserved()+"/"+row.required();
                    com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,count,countRight-font.width(count),base,orange,false);
                    com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,font.plainSubstrByWidth(row.item().getDefaultInstance().getHoverName().getString(),
                            Math.max(0,countRight-font.width(count)-6-start)),start,base,p.text(),false);
                    g.fill(rowLeft+2,top+ROW-1,rowRight-2,top+ROW,p.border());
                }
            }finally{g.disableScissor();}
            if(maxScroll()>0){
                int tx=layout.trackX(),ty=thumbTop(),th=thumbHeight();
                boolean over=mx>=tx+1&&mx<tx+RealtyScrollbar.WIDTH-1&&my>=ty&&my<ty+th;
                RealtyScrollbar.draw(g,p,tx,listTop,visibleHeight(),ty,th,draggingThumb||over);
            }
        }
        boolean capacityReached=loaded&&!applying&&data.stream().anyMatch(RealtyMissingMaterialsScreen::reserveFull);
        boolean waitingForCapacity=capacityReached&&!canDeposit();
        var note=waitingForCapacity?t("deposit_capacity",RealtyInventoryMaterials.CAPACITY):
                t(changed?"skip_stale":data.stream().anyMatch(RealtyBuild.MissingMaterial::needsStudy)?"study_hint":"skip_notice");
        int noteY=layout.noteY();
        if(layout.noteHeight()>0){
            GamblingTheme.economyNoticePanel(g,x+PAD,noteY,inner,layout.noteHeight());
            var lines=font.split(note,Math.max(1,inner-12));
            int count=Math.min(lines.size(),Math.max(1,(layout.noteHeight()-4)/font.lineHeight));
            int lineY=noteY+(layout.noteHeight()-count*font.lineHeight)/2;
            for(int i=0;i<count;i++)com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,lines.get(i),x+PAD+6,lineY+i*font.lineHeight,changed||waitingForCapacity?orange:p.muted(),false);
        }
        super.extractRenderState(g,mx,my,partial);
        if(deposit!=null&&over(deposit,mx,my)){
            var hint=capacityReached
                    ?List.of(t("deposit_stock"),t("deposit_hint"),t("deposit_capacity",RealtyInventoryMaterials.CAPACITY))
                    :List.of(t("deposit_stock"),t("deposit_hint"));
            RealtyTooltip.draw(g,font,hint,mx,my,width,height);
        }else if(bookmarks!=null&&over(bookmarks,mx,my)){
            var hint=t("bookmark_missing");
            var status=bookmarkNotice!=null?bookmarkNotice:!RealtyJeiBookmarks.isLoaded()?t("bookmark_unavailable"):null;
            RealtyTooltip.draw(g,font,status==null?List.of(hint):List.of(hint,status),mx,my,width,height);
        }else if((skip!=null&&over(skip,mx,my))||(layout.noteHeight()>0&&mx>=x+PAD&&mx<x+w-PAD&&my>=noteY&&my<noteY+layout.noteHeight()))
            RealtyTooltip.draw(g,font,List.of(note),mx,my,width,height);
        menuNavigation.rendered();
    }

    private static boolean over(Button button,int x,int y){
        return x>=button.getX()&&x<button.getX()+button.getWidth()&&y>=button.getY()&&y<button.getY()+button.getHeight();
    }
    @Override public void removed(){menuNavigation.cancel();super.removed();}
}
