package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.client.OwnedPanelWidgets;

import com.sss.cryptoeconomy.client.EconomyStyle;
import com.sss.cryptoeconomy.client.GuiMesh;
import com.sss.cryptoeconomy.client.UiEditBridge;
import net.minecraft.client.Minecraft;
import static com.sss.cryptoeconomy.MiningPayoutLayout.*;
import com.sss.cryptoeconomy.client.MiningValueTooltip;
import com.sss.cryptoexchange.client.CoinAtlas;
import com.sss.cryptoexchange.client.CompactAmounts;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = CryptoEconomy.ID, value = Dist.CLIENT)
public final class MiningPayoutScreen extends AbstractContainerScreen<MiningPayoutMenu> implements com.sss.cryptoeconomy.client.UiEditBridge.Page, OwnedPanelWidgets.Owner {
    private final OwnedPanelWidgets ownedPanelWidgets=new OwnedPanelWidgets();
    @Override public OwnedPanelWidgets ownedPanelWidgets(){return ownedPanelWidgets;}

    private final com.sss.cryptoeconomy.client.MenuNavigationPress menuNavigation = new com.sss.cryptoeconomy.client.MenuNavigationPress(
            () -> minecraft != null && minecraft.gui.screen() == this && !com.sss.cryptoeconomy.client.UiEditBridge.previewing(this),()->com.sss.cryptoeconomy.client.GuiInput.held(0));
    private static final int WINDOW_WIDTH=WIDTH;
    private static final int HEADER_X = 11, HEADER_Y = EconomyStyle.HEADER_TOP,
            HEADER_SIZE = EconomyStyle.HEADER_HEIGHT, HEADER_GAP = EconomyStyle.HEADER_GAP;
    private static final int CLOSE_X = WINDOW_WIDTH - EconomyStyle.HEADER_RIGHT - EconomyStyle.HEADER_CLOSE_WIDTH;
    private static final int COUNTDOWN_X = 158, COUNTDOWN_WIDTH = CLOSE_X - HEADER_GAP - COUNTDOWN_X;
    private static final int HEADER_TEXT_Y = HEADER_Y + (HEADER_SIZE - 8) / 2;
    private static final int QUEUED_Y = HEADER_Y + HEADER_SIZE + 1;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM HH:mm").withZone(ZoneId.systemDefault());
    private List<MiningPayoutMenu.Entry> shownHistory = List.of();
    private static final int SCROLL_TOP=ROW_TOP;
    private boolean historyOpen, draggingHistory;
    private int offset, dragAnchor;
    private Button backButton;
    private final SmoothScrollPosition historyMotion=new SmoothScrollPosition();

    MiningPayoutScreen(MiningPayoutMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WINDOW_WIDTH, HEIGHT);
    }

    @SubscribeEvent public static void register(RegisterMenuScreensEvent event) {
        event.register(CryptoEconomy.PAYOUT_MENU.get(), MiningPayoutScreen::new);
    }

    @Override protected void init() {
        ownedPanelWidgets.begin(children());
        try{
            menuNavigation.cancel();
            super.init();
            backButton=addRenderableWidget(backIcon());
            addRenderableWidget(EconomyStyle.navigationWidget(leftPos+LEFT_CARD,topPos+FOOTER_Y, 84, 18,
                historyButtonLabel(), b -> menuNavigation.request("history",()->{historyOpen = !historyOpen; draggingHistory = false; b.setMessage(historyButtonLabel()); scroll(0); historyMotion.snap(offset);}),()->menuNavigation.pressed("history")));
            updateHistory();
        }finally{
            ownedPanelWidgets.finish(children(),leftPos,topPos,imageWidth,imageHeight);
        }
    }

    private Button backIcon() {
        Component back = text("back", "Back");
        Button button = new Button(leftPos + CLOSE_X, topPos + HEADER_Y, EconomyStyle.HEADER_CLOSE_WIDTH,
                HEADER_SIZE, back, ignored -> menuNavigation.requestClose("back",()->request(MiningPayoutMenu.BACK)), name -> name.get()) {
            private final EconomyStyle.Motion motion = new EconomyStyle.Motion();

            @Override public void onPress(net.minecraft.client.input.InputWithModifiers ceInput){
                if(ceInput instanceof net.minecraft.client.input.MouseButtonEvent){motion.press();super.onPress(ceInput);}else menuNavigation.closeNow("back",()->request(MiningPayoutMenu.BACK));
            }

            @Override protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"widget",getX(),getY(),getWidth(),getHeight())) {
                motion.update(active && isHoveredOrFocused());
                EconomyStyle.headerClose(g,getX(),getY(),width,height,active,
                        motion.hover(),menuNavigation.closeDepression("back",motion.depression()));
            
        }}
        };
        button.setTooltip(Tooltip.create(back));
        return button;
    }

    @Override protected void containerTick() {
        menuNavigation.tick();
        if (minecraft == null || minecraft.gui.screen() != this) return;
        super.containerTick();
        updateHistory();
    }

    private void updateHistory() {
        var now = menu.snapshot().history();
        if (!now.equals(shownHistory)) {
            int oldOffset=offset;
            if (offset > 0 && offset < shownHistory.size()) {
                int anchor = now.indexOf(shownHistory.get(offset));
                if (anchor >= 0) offset = anchor;
            }
            shownHistory = now;
            // Keep the viewport anchored to the same entry when a new payout is inserted.
            if(offset!=oldOffset)historyMotion.drag(historyMotion.position()+offset-oldOffset,maxHistoryOffset(),System.nanoTime());
        }
        scroll(0);
    }

    private static Component text(String key, String fallback, Object... arguments) {
        return Component.translatableWithFallback("crypto_economy.mining_payout." + key, fallback, arguments);
    }

    public String layoutPreviewPage(){return historyOpen?"history":"payout";}
    private Component historyButtonLabel() {
        return historyOpen ? text("overview","Overview") : text("details_history","History");
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent ceInput) {int key=ceInput.key(),scan=ceInput.keycode(),mods=ceInput.modifiers();
        if((key==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE||(com.sss.cryptoeconomy.client.MenuCloseKeys.inventory(minecraft,ceInput)&&!com.sss.cryptoeconomy.client.MenuCloseKeys.textFocused(this)))){
            if(com.sss.cryptoeconomy.client.MenuCloseKeys.accept(key))menuNavigation.closeNow("back",()->request(MiningPayoutMenu.BACK));
            return true;
        }
        if(menuNavigation.pressed("back"))return true;
        return super.keyPressed(ceInput);
    }

    private void request(int action) {
        if (minecraft != null && minecraft.gameMode != null && minecraft.player != null && minecraft.player.containerMenu == menu)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    private int maxHistoryOffset() { return Math.max(0, shownHistory.size() - ROWS); }

    private void scroll(int by) {
        offset = Math.max(0, Math.min(maxHistoryOffset(), offset + by));
        if(historyMotion.position()>maxHistoryOffset())historyMotion.drag(maxHistoryOffset(),maxHistoryOffset(),System.nanoTime());
        if (maxHistoryOffset() == 0) draggingHistory = false;
    }

    private int historyFirst(){return historyMotion.first();}
    private int historyShift(){return historyMotion.displacement(ROW_STEP);}
    private int historyDrawCount(){return com.sss.cryptoeconomy.client.EconomyScrollbar.visibleRows(shownHistory.size(),historyFirst(),historyShift(),ROW_STEP,SCROLL_HEIGHT);}
    private int historyRowAt(int y){return com.sss.cryptoeconomy.client.EconomyScrollbar.rowAt(y,historyShift(),ROW_STEP,ROW_HEIGHT,SCROLL_HEIGHT);}

    private int thumbHeight() {
        return Math.max(10, SCROLL_HEIGHT * ROWS / Math.max(ROWS, shownHistory.size()));
    }

    private int thumbOffset() {
        return maxHistoryOffset() == 0 ? 0
            : (int)Math.round((SCROLL_HEIGHT - thumbHeight()) * historyMotion.position() / maxHistoryOffset());
    }

    private boolean onHistoryTrack(double x,double y) {
        return historyOpen && maxHistoryOffset() > 0
            && x >= leftPos + SCROLL_X && x < leftPos + SCROLL_X + SCROLL_WIDTH
            && y >= topPos + SCROLL_TOP && y < topPos + SCROLL_TOP + SCROLL_HEIGHT;
    }

    private void dragHistoryTo(double y) {
        double travel=Math.max(1,SCROLL_HEIGHT-thumbHeight());
        double fraction=(y-topPos-SCROLL_TOP-dragAnchor)/travel;
        double target=Math.max(0,Math.min(1,fraction))*maxHistoryOffset();
        offset=(int)Math.round(target);
        historyMotion.drag(target,maxHistoryOffset(),System.nanoTime());
    }

    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent ceInput, boolean ceDouble) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(menuNavigation.pressed("back"))return true;
        if(button==0&&onHistoryTrack(x,y)){
            int local=(int)(y-topPos-SCROLL_TOP), thumbY=thumbOffset(), thumbH=thumbHeight();
            dragAnchor=local>=thumbY&&local<thumbY+thumbH?local-thumbY:thumbH/2;
            draggingHistory=true;
            dragHistoryTo(y);
            return true;
        }
        return super.mouseClicked(ceInput,ceDouble);
    }

    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent ceInput, double dx, double dy) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(menuNavigation.pressed("back"))return true;
        if(button==0&&draggingHistory){
            dragHistoryTo(y);
            return true;
        }
        return super.mouseDragged(ceInput,dx,dy);
    }

    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent ceInput) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button())==0&&menuNavigation.releaseClose(backButton!=null&&backButton.isMouseOver(ceInput.x(),ceInput.y())))return true;
        if(button==0&&draggingHistory){
            draggingHistory=false;
            return true;
        }
        return super.mouseReleased(ceInput);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal,double direction) {
        if(menuNavigation.pressed("back"))return true;
        if(historyOpen&&x>=leftPos+LEFT_CARD&&x<leftPos+imageWidth-PAD
                &&y>=topPos+ROW_TOP&&y<topPos+LIST_BOTTOM){
            if(direction!=0)scroll((int)Math.copySign(Math.max(1,Math.min(ROWS,Math.abs(direction))),-direction));
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, direction);
    }

    // The inherited render() calls this hook before slots/widgets; skip its duplicate vanilla menu tint.
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float partial) {}

    private void renderBg(GuiGraphicsExtractor g, float partial, int mouseX, int mouseY) {
        var p = EconomyStyle.theme();
        EconomyStyle.window(g, leftPos, topPos, imageWidth, imageHeight);
        if(historyOpen)EconomyStyle.panel(g,leftPos+LEFT_CARD,topPos+LIST_TOP,WIDTH-2*PAD,LIST_BOTTOM-LIST_TOP,p.panel(),p.border());
        else for(int x:new int[]{LEFT_CARD,RIGHT_CARD})EconomyStyle.panel(g,leftPos+x,topPos+LIST_TOP,CARD_WIDTH,LIST_BOTTOM-LIST_TOP,p.panel(),p.border());
        var snapshot = menu.snapshot();
        int badgeEdge = snapshot.active() ? EconomyStyle.mix(p.border(), p.accent(), .5f) : p.border();
        EconomyStyle.panel(g, leftPos + COUNTDOWN_X, topPos + HEADER_Y,
                COUNTDOWN_WIDTH, HEADER_SIZE, p.inset(), badgeEdge);
        if (snapshot.queued()) {
            int warn = warning(p);
            int badge = EconomyStyle.mix(p.panel(), warn, .13f);
            int badgeWidth = Math.min(imageWidth - 20, font.width(text("queued", "Earlier payout pending")) + 12);
            EconomyStyle.panel(g,leftPos+LEFT_CARD,topPos+QUEUED_Y,badgeWidth,10,badge,
                EconomyStyle.mix(p.border(), warn, .38f));
        }

        int count = historyOpen ? historyDrawCount() : visibleRows(snapshot.totals().size(),0);
        if(historyOpen)g.enableScissor(leftPos+LEFT_ROW,topPos+SCROLL_TOP,leftPos+historyRight(maxHistoryOffset()>0),topPos+SCROLL_TOP+SCROLL_HEIGHT);
        try {
        for (int i = 0; i < count; i++) {
            int y=topPos+rowY(i,historyOpen?historyShift():0);
            int row = ((historyOpen?i+historyFirst():i) & 1) == 0 ? p.inset() : EconomyStyle.mix(p.panel(), p.inset(), .48f);
            if (historyOpen) {
                int rowRight=historyRight(maxHistoryOffset()>0);
                boolean hover=rowX(mouseX-leftPos,LEFT_ROW,rowRight)&&mouseY>=y&&mouseY<y+ROW_HEIGHT;
                int fill=hover?EconomyStyle.mix(row,p.hover(),.45f):row;
                payoutRow(g,leftPos+LEFT_ROW,y,rowRight-LEFT_ROW,historyRowAt(mouseY-topPos-SCROLL_TOP)==i?fill:row,i,count);
            } else {
                payoutRow(g,leftPos+LEFT_ROW,y,ROW_WIDTH,row,i,count);
                payoutRow(g,leftPos+RIGHT_ROW,y,ROW_WIDTH,row,i,count);
            }
        }
        }finally{if(historyOpen)g.disableScissor();}
        if(historyOpen&&maxHistoryOffset()>0){
            int x=leftPos+SCROLL_X,y=topPos+SCROLL_TOP;
            int thumbTop=y+thumbOffset(),thumbH=thumbHeight();
            boolean over=mouseX>=x+1&&mouseX<x+SCROLL_WIDTH-1&&mouseY>=thumbTop&&mouseY<thumbTop+thumbH;
            com.sss.cryptoeconomy.client.EconomyScrollbar.draw(g,p,x,y,SCROLL_WIDTH,SCROLL_HEIGHT,thumbTop,thumbH,draggingHistory||over);
        }
    }

    /** Both payout columns and the visible history viewport use the same end caps.
     * Every row is still a separate color/hitbox and diagnostics panel. */
    private static void payoutRow(GuiGraphicsExtractor g,int x,int y,int w,int color,int row,int count) {
        int upper=rowCornerRadius(row,count,true),lower=rowCornerRadius(row,count,false);
        if(UiEditBridge.observing())UiEditBridge.paintBox(g,"panel",x,y,w,ROW_HEIGHT,
                ()->drawPayoutRow(g,x,y,w,color,upper,lower));
        else drawPayoutRow(g,x,y,w,color,upper,lower);
    }

    private static final int ROW_CORNER_STEPS=8,ROW_ARC_POINTS=ROW_CORNER_STEPS+1;
    private static final int ROW_POINTS=4*ROW_ARC_POINTS;
    private static final float[] ROW_NX=new float[ROW_POINTS], ROW_NY=new float[ROW_POINTS];
    static {
        for(int i=0;i<ROW_POINTS;i++) {
            double angle=(i/ROW_ARC_POINTS-1+(i%ROW_ARC_POINTS)/(double)ROW_CORNER_STEPS)*Math.PI/2;
            ROW_NX[i]=(float)Math.cos(angle);
            ROW_NY[i]=(float)Math.sin(angle);
        }
    }

    private static void drawPayoutRow(GuiGraphicsExtractor g,int x,int y,int w,int color,int upper,int lower) {
        if(w<=0)return;
        if(upper==0&&lower==0) {
            g.fill(x,y,x+w,y+ROW_HEIGHT,color);
            return;
        }
        // Render smooth outer four-pixel curves with the same physical-pixel feather
        // as the shared panel. A zero radius leaves the corresponding corners square.
        float scale=(float)(Minecraft.getInstance().getWindow().getGuiScale()*Math.abs(g.pose().m00()));
        float feather=.6f/Math.max(1f,scale);
        var mesh=GuiMesh.colored(g,ROW_POINTS*8);
        float mx=x+w/2f,my=y+ROW_HEIGHT/2f;
        int clear=color&0xffffff;
        for(int i=0;i<ROW_POINTS;i++) {
            int j=(i+1)%ROW_POINTS, a=i/ROW_ARC_POINTS,b=j/ROW_ARC_POINTS;
            float r=Math.min(a==0||a==3?upper:lower,Math.min(w,ROW_HEIGHT)/2f);
            float s=Math.min(b==0||b==3?upper:lower,Math.min(w,ROW_HEIGHT)/2f);
            float ax=x+(a<2?w-r:r),ay=y+(a==0||a==3?r:ROW_HEIGHT-r);
            float bx=x+(b<2?w-s:s),by=y+(b==0||b==3?s:ROW_HEIGHT-s);
            float inR=Math.max(0,r-feather),outR=r+(r==0?0:feather);
            float inS=Math.max(0,s-feather),outS=s+(s==0?0:feather);
            float ix=ax+ROW_NX[i]*inR,iy=ay+ROW_NY[i]*inR;
            float jx=bx+ROW_NX[j]*inS,jy=by+ROW_NY[j]*inS;
            mesh.triangle(mx,my,color,jx,jy,color,ix,iy,color);
            if(r>0||s>0)mesh.quad(ix,iy,color,jx,jy,color,
                    bx+ROW_NX[j]*outS,by+ROW_NY[j]*outS,clear,
                    ax+ROW_NX[i]*outR,ay+ROW_NY[i]*outR,clear);
        }
        mesh.draw();
    }

    @Override protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        var p = EconomyStyle.theme();
        int titleWidth = COUNTDOWN_X - HEADER_X - HEADER_GAP;
        com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font, font.plainSubstrByWidth(title.getString(), titleWidth), HEADER_X, HEADER_TEXT_Y, p.text(), false);
        var snapshot = menu.snapshot();
        Component countdown = snapshot.active()
            ? text("payout_in", "Next batch in %s s", snapshot.remaining())
            : text("waiting", "Waiting for mining");
        String label = font.plainSubstrByWidth(countdown.getString(), COUNTDOWN_WIDTH - 10);
        com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font, label, COUNTDOWN_X + (COUNTDOWN_WIDTH - font.width(label)) / 2, HEADER_TEXT_Y,
            snapshot.active() ? p.accent() : p.muted(), false);
        if (snapshot.queued()) {
            String queued = font.plainSubstrByWidth(text("queued", "Earlier payout pending").getString(), imageWidth - 32);
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,queued,LEFT_ROW,QUEUED_Y+1,warning(p),false);
        }
        if (!historyOpen) {
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,font.plainSubstrByWidth(text("this_minute","This minute").getString(),ROW_WIDTH),LEFT_ROW,HEADING_Y,p.muted(),false);
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,font.plainSubstrByWidth(text("credited_lifetime","Credited В· all time").getString(),ROW_WIDTH),RIGHT_ROW,HEADING_Y,p.muted(),false);
            var totals = snapshot.totals();
            for (int i = 0; i < Math.min(ROWS,totals.size()); i++) {
                var total = totals.get(i);
                int y=rowY(i,0),textY=textY(y);
                currency(g,total.asset(),LEFT_ROW+GAP,y,p.text());
                right(g,total.amount(),LEFT_ROW+ROW_WIDTH-GAP,93,textY,p.text());
                currency(g,total.asset(),RIGHT_ROW+GAP,y,p.text());
                right(g,total.credited(),RIGHT_ROW+ROW_WIDTH-GAP,93,textY,p.positive());
            }
            return;
        }
        Component historyTitle = snapshot.previousMinute() ? text("last_minute_history","Previous minute") : text("history","Mining history");
        com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,font.plainSubstrByWidth(historyTitle.getString(),HISTORY_RIGHT-LEFT_ROW),LEFT_ROW,HEADING_Y,p.muted(),false);
        var entries = shownHistory;
        if (entries.isEmpty()) com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,text("empty","Nothing mined yet"),LEFT_ROW+GAP,textY(ROW_TOP),p.muted(),false);
        g.enableScissor(LEFT_ROW,SCROLL_TOP,historyRight(maxHistoryOffset()>0),SCROLL_TOP+SCROLL_HEIGHT);
        try {
        for (int i = 0; i < historyDrawCount(); i++) {
            var entry = entries.get(i + historyFirst());
            int y=rowY(i,historyShift()),textY=textY(y);
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,DATE.format(Instant.ofEpochMilli(entry.time())),LEFT_ROW+GAP,textY,p.muted(),false);
            currency(g,entry.asset(),126,y,p.text());
            right(g,entry.amount(),historyRight(maxHistoryOffset()>0)-GAP,110,textY,p.positive());
        }
        }finally{g.disableScissor();}
    }

    private void currency(GuiGraphicsExtractor g,String asset,int x,int rowY,int color){
        if(CoinAtlas.hasIcon(asset))CoinAtlas.draw(g,asset,x,iconY(rowY),COIN_SIZE);
        else com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,asset,x,textY(rowY),color,false);
    }

    private List<Component> payoutTooltip(int mx,int my){
        int x=mx-leftPos,index=historyOpen?historyRowAt(my-topPos-SCROLL_TOP):rowIndex(my-topPos);
        if(index<0)return List.of();
        var totals=menu.snapshot().totals();
        String symbol,amount,price;
        if(historyOpen){
            if(!rowX(x,LEFT_ROW,historyRight(maxHistoryOffset()>0))||index+historyFirst()>=shownHistory.size())return List.of();
            var row=shownHistory.get(index+historyFirst());
            symbol=row.asset(); amount=row.amount();
            price=totals.stream().filter(total->total.asset().equals(symbol)).map(MiningPayoutMenu.Total::spotPrice).findFirst().orElse("-");
        }else{
            boolean credited=rowX(x,RIGHT_ROW,RIGHT_ROW+ROW_WIDTH);
            if(index>=totals.size()||(!credited&&!rowX(x,LEFT_ROW,LEFT_ROW+ROW_WIDTH)))return List.of();
            var row=totals.get(index);
            symbol=row.asset(); amount=credited?row.credited():row.amount();price=row.spotPrice();
        }
        return CompactAmounts.miningTooltip(symbol,MiningValueTooltip.number(amount),MiningValueTooltip.number(price));
    }

    private static int warning(EconomyStyle.Palette p) {
        return p.light() ? 0xff64400f : 0xffffb578;
    }

    private void right(GuiGraphicsExtractor g, String value, int right, int width, int y, int color) {
        value = CompactAmounts.groupedText(value);
        String shown = font.plainSubstrByWidth(value, width);
        if (!shown.equals(value)) shown = font.plainSubstrByWidth(value, width - font.width("...")) + "...";
        com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font, shown, right - font.width(shown), y, color, false);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        if(!draggingHistory)historyMotion.update(offset,maxHistoryOffset(),System.nanoTime());
        
        extractBlurredBackground(g);
        EconomyStyle.worldBackdrop(g, width, height);
        renderBg(g,partial,mouseX,mouseY);
        super.extractRenderState(g, mouseX, mouseY, partial);
        var lines=payoutTooltip(mouseX,mouseY);
        if(!lines.isEmpty())g.setComponentTooltipForNextFrame(font,lines,mouseX,mouseY);
        menuNavigation.rendered();
    }
    @Override public void removed(){menuNavigation.cancel();super.removed();}
}
