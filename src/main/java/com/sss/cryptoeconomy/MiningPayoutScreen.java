package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.client.OwnedPanelWidgets;

import com.sss.cryptoeconomy.client.EconomyStyle;
import com.sss.cryptoeconomy.client.MiningValueTooltip;
import com.sss.cryptoexchange.client.CoinAtlas;
import com.sss.cryptoexchange.client.CompactAmounts;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = CryptoEconomy.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class MiningPayoutScreen extends AbstractContainerScreen<MiningPayoutMenu> implements com.sss.cryptoeconomy.client.UiEditBridge.Page, OwnedPanelWidgets.Owner {
    private final OwnedPanelWidgets ownedPanelWidgets=new OwnedPanelWidgets();
    @Override public OwnedPanelWidgets ownedPanelWidgets(){return ownedPanelWidgets;}

    private final com.sss.cryptoeconomy.client.MenuNavigationPress menuNavigation = new com.sss.cryptoeconomy.client.MenuNavigationPress(
            () -> minecraft != null && minecraft.screen == this && !com.sss.cryptoeconomy.client.UiEditBridge.previewing(this),()->com.sss.cryptoeconomy.client.MenuCloseKeys.pointerHeld(minecraft));
    private static final int ROWS = MiningPayoutLayout.ROWS, ROW_HEIGHT = MiningPayoutLayout.ROW_STEP;
    // Dense nine-row list: preserve row count, using an intentional half-unit gap.
    private static final int ROW_FACE_HEIGHT=MiningPayoutLayout.ROW_FACE_HEIGHT;
    private static final int LIST_TOP = MiningPayoutLayout.LIST_TOP, LIST_BOTTOM = MiningPayoutLayout.LIST_BOTTOM, FOOTER_Y = MiningPayoutLayout.FOOTER_Y;
    private static final int WINDOW_WIDTH = 308;
    private static final int FRAME_LEFT=LaptopLayoutGrid.PAD, FRAME_RIGHT=WINDOW_WIDTH-LaptopLayoutGrid.PAD;
    private static final int FRAME_COLUMN=(FRAME_RIGHT-FRAME_LEFT-LaptopLayoutGrid.GAP)/2;
    private static final int FRAME_SECOND=FRAME_LEFT+FRAME_COLUMN+LaptopLayoutGrid.GAP;
    private static final int ROW_LEFT=FRAME_LEFT+LaptopLayoutGrid.GAP, ROW_RIGHT=FRAME_RIGHT-LaptopLayoutGrid.GAP;
    private static final int ROW_FIRST_RIGHT=FRAME_LEFT+FRAME_COLUMN-LaptopLayoutGrid.GAP, ROW_SECOND=FRAME_SECOND+LaptopLayoutGrid.GAP;
    private static final int LABEL_INSET=2;
    private static final int HEADER_X = 11, HEADER_Y = EconomyStyle.HEADER_TOP,
            HEADER_SIZE = EconomyStyle.HEADER_HEIGHT, HEADER_GAP = EconomyStyle.HEADER_GAP;
    private static final int CLOSE_X = WINDOW_WIDTH - EconomyStyle.HEADER_RIGHT - EconomyStyle.HEADER_CLOSE_WIDTH;
    private static final int COUNTDOWN_X = 158, COUNTDOWN_WIDTH = CLOSE_X - HEADER_GAP - COUNTDOWN_X;
    private static final int HEADER_TEXT_Y = HEADER_Y + (HEADER_SIZE - 8) / 2;
    private static final int QUEUED_Y = HEADER_Y + HEADER_SIZE + 1;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM HH:mm").withZone(ZoneId.systemDefault());
    private List<MiningPayoutMenu.Entry> shownHistory = List.of();
    private static final int SCROLL_WIDTH = com.sss.cryptoeconomy.client.EconomyScrollbar.WIDTH, SCROLL_X = ROW_RIGHT-SCROLL_WIDTH, SCROLL_TOP = MiningPayoutLayout.ROW_TOP;
    private static final int SCROLL_HEIGHT = (ROWS-1) * ROW_HEIGHT + ROW_FACE_HEIGHT;
    private boolean historyOpen, draggingHistory;
    private int offset, dragAnchor;
    private Button backButton;
    private final SmoothScrollPosition historyMotion=new SmoothScrollPosition();

    MiningPayoutScreen(MiningPayoutMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = WINDOW_WIDTH;
        imageHeight = MiningPayoutLayout.HEIGHT;
    }

    @SubscribeEvent public static void register(FMLClientSetupEvent event) {
        event.enqueueWork(() -> MenuScreens.register(CryptoEconomy.PAYOUT_MENU.get(), MiningPayoutScreen::new));
    }

    @Override protected void init() {
        ownedPanelWidgets.begin(children());
        try{
            menuNavigation.cancel();
            super.init();
            backButton=addRenderableWidget(backIcon());
            addRenderableWidget(EconomyStyle.navigationWidget(leftPos + FRAME_LEFT, topPos + FOOTER_Y, 84, 18,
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

            @Override public void onClick(double x,double y){menuNavigation.requestClose("back",()->request(MiningPayoutMenu.BACK));}
            @Override public void onPress(){menuNavigation.closeNow("back",()->request(MiningPayoutMenu.BACK));
            }

            @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"widget",getX(),getY(),getWidth(),getHeight())) {
                motion.update(active && isHoveredOrFocused());
                EconomyStyle.headerClose(g,getX(),getY(),width,height,active,
                        motion.hover(),menuNavigation.closeDepression("back",0f));
            
        }}
        };
        button.setTooltip(Tooltip.create(back));
        return button;
    }

    @Override protected void containerTick() {
        menuNavigation.tick();
        if (minecraft == null || minecraft.screen != this) return;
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

    @Override public boolean keyPressed(int key,int scan,int mods){
        if((key==256||(com.sss.cryptoeconomy.client.MenuCloseKeys.inventory(minecraft,key,scan)&&!com.sss.cryptoeconomy.client.MenuCloseKeys.textFocused(this)))){
            if(com.sss.cryptoeconomy.client.MenuCloseKeys.accept(key))menuNavigation.closeNow("back",()->request(MiningPayoutMenu.BACK));
            return true;
        }
        if(menuNavigation.pressed("back"))return true;
        return super.keyPressed(key,scan,mods);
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
    private int historyShift(){return historyMotion.displacement(ROW_HEIGHT);}
    private int historyDrawCount(){return com.sss.cryptoeconomy.client.EconomyScrollbar.visibleRows(shownHistory.size(),historyFirst(),historyShift(),ROW_HEIGHT,SCROLL_HEIGHT);}
    private int historyRowAt(int y){return com.sss.cryptoeconomy.client.EconomyScrollbar.rowAt(y,historyShift(),ROW_HEIGHT,ROW_FACE_HEIGHT,SCROLL_HEIGHT);}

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

    @Override public boolean mouseClicked(double x,double y,int button) {
        if(menuNavigation.pressed("back"))return true;
        if(button==0&&onHistoryTrack(x,y)){
            int local=(int)(y-topPos-SCROLL_TOP), thumbY=thumbOffset(), thumbH=thumbHeight();
            dragAnchor=local>=thumbY&&local<thumbY+thumbH?local-thumbY:thumbH/2;
            draggingHistory=true;
            dragHistoryTo(y);
            return true;
        }
        return super.mouseClicked(x,y,button);
    }

    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if(menuNavigation.pressed("back"))return true;
        if(button==0&&draggingHistory){
            dragHistoryTo(y);
            return true;
        }
        return super.mouseDragged(x,y,button,dx,dy);
    }

    @Override public boolean mouseReleased(double x,double y,int button) {
        if(button==0&&menuNavigation.releaseClose(backButton!=null&&backButton.isMouseOver(x,y)))return true;
        if(button==0&&draggingHistory){
            draggingHistory=false;
            return true;
        }
        return super.mouseReleased(x,y,button);
    }

    @Override public boolean mouseScrolled(double x, double y, double direction) {
        if(menuNavigation.pressed("back"))return true;
        if (historyOpen && x >= leftPos + FRAME_LEFT && x < leftPos + FRAME_RIGHT
            && y >= topPos + SCROLL_TOP && y < topPos + LIST_BOTTOM) {
            if(direction!=0)scroll((int)Math.copySign(Math.max(1,Math.min(ROWS,Math.abs(direction))),-direction));
            return true;
        }
        return super.mouseScrolled(x, y, direction);
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        var p = EconomyStyle.theme();
        EconomyStyle.window(g, leftPos, topPos, imageWidth, imageHeight);
        if (historyOpen) EconomyStyle.panel(g, leftPos + FRAME_LEFT, topPos + LIST_TOP, FRAME_RIGHT-FRAME_LEFT, LIST_BOTTOM-LIST_TOP, p.panel(), p.border());
        else for (int x : new int[]{FRAME_LEFT, FRAME_SECOND}) EconomyStyle.panel(g, leftPos+x, topPos+LIST_TOP, FRAME_COLUMN, LIST_BOTTOM-LIST_TOP, p.panel(), p.border());
        var snapshot = menu.snapshot();
        int badgeEdge = snapshot.active() ? EconomyStyle.mix(p.border(), p.accent(), .5f) : p.border();
        EconomyStyle.panel(g, leftPos + COUNTDOWN_X, topPos + HEADER_Y,
                COUNTDOWN_WIDTH, HEADER_SIZE, p.inset(), badgeEdge);
        if (snapshot.queued()) {
            int warn = warning(p);
            int badge = EconomyStyle.mix(p.panel(), warn, .13f);
            int badgeWidth = Math.min(imageWidth - 20, font.width(text("queued", "Earlier payout pending")) + 12);
            EconomyStyle.panel(g, leftPos + 9, topPos + QUEUED_Y, badgeWidth, 10, badge,
                EconomyStyle.mix(p.border(), warn, .38f));
        }

        int count = historyOpen ? historyDrawCount() : Math.min(ROWS, snapshot.totals().size());
        if(historyOpen)g.enableScissor(leftPos+ROW_LEFT,topPos+SCROLL_TOP,leftPos+historyRowRight(),topPos+SCROLL_TOP+SCROLL_HEIGHT);
        try {
        for (int i = 0; i < count; i++) {
            int y = topPos + SCROLL_TOP + i * ROW_HEIGHT - (historyOpen?historyShift():0);
            int row = ((historyOpen?i+historyFirst():i) & 1) == 0 ? p.inset() : EconomyStyle.mix(p.panel(), p.inset(), .48f);
            if (historyOpen) {
                int rowRight=historyRowRight();
                boolean hover = mouseX >= leftPos + ROW_LEFT && mouseX < leftPos + rowRight && mouseY >= y && mouseY < y + ROW_FACE_HEIGHT;
                int fill = hover ? EconomyStyle.mix(row,p.hover(),.45f) : row;
                payoutRow(g,leftPos+ROW_LEFT,y,rowRight-ROW_LEFT,historyRowAt(mouseY-topPos-SCROLL_TOP)==i?fill:row,i,count);
            } else {
                payoutRow(g,leftPos+ROW_LEFT,y,ROW_FIRST_RIGHT-ROW_LEFT,row,i,count);
                payoutRow(g,leftPos+ROW_SECOND,y,ROW_RIGHT-ROW_SECOND,row,i,count);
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
    private static void payoutRow(GuiGraphics g,int x,int y,int w,int color,int row,int count) {
        int upper=MiningPayoutLayout.rowCornerRadius(row,count,true),lower=MiningPayoutLayout.rowCornerRadius(row,count,false);
        if(com.sss.cryptoeconomy.client.UiEditBridge.observing())com.sss.cryptoeconomy.client.UiEditBridge.paintBox(g,"panel",x,y,w,ROW_FACE_HEIGHT,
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

    private static void drawPayoutRow(GuiGraphics g,int x,int y,int w,int color,int upper,int lower) {
        if(w<=0)return;
        if(upper==0&&lower==0) {
            g.fill(x,y,x+w,y+ROW_FACE_HEIGHT,color);
            return;
        }
        // Render smooth outer four-pixel curves with the same physical-pixel feather
        // as the shared panel. A zero radius leaves the corresponding corners square.
        float scale=(float)(net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale()*Math.abs(g.pose().last().pose().m00()));
        float feather=.6f/Math.max(1f,scale);
        var mesh=AchievementMesh.colored(g,ROW_POINTS*8);
        float mx=x+w/2f,my=y+ROW_FACE_HEIGHT/2f;
        int clear=color&0xffffff;
        for(int i=0;i<ROW_POINTS;i++) {
            int j=(i+1)%ROW_POINTS, a=i/ROW_ARC_POINTS,b=j/ROW_ARC_POINTS;
            float r=Math.min(a==0||a==3?upper:lower,Math.min(w,ROW_FACE_HEIGHT)/2f);
            float s=Math.min(b==0||b==3?upper:lower,Math.min(w,ROW_FACE_HEIGHT)/2f);
            float ax=x+(a<2?w-r:r),ay=y+(a==0||a==3?r:ROW_FACE_HEIGHT-r);
            float bx=x+(b<2?w-s:s),by=y+(b==0||b==3?s:ROW_FACE_HEIGHT-s);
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

    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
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
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font, queued, 15, QUEUED_Y + 1, warning(p), false);
        }
        if (!historyOpen) {
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,font.plainSubstrByWidth(text("this_minute","This minute").getString(),FRAME_COLUMN-2*LaptopLayoutGrid.GAP),ROW_LEFT,MiningPayoutLayout.HEADING_Y,p.muted(),false);
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,font.plainSubstrByWidth(text("credited_lifetime","Credited · all time").getString(),FRAME_COLUMN-2*LaptopLayoutGrid.GAP),ROW_SECOND,MiningPayoutLayout.HEADING_Y,p.muted(),false);
            var totals = snapshot.totals();
            for (int i = 0; i < Math.min(ROWS,totals.size()); i++) {
                var total = totals.get(i);
                int y = MiningPayoutLayout.rowY(i,0),textY=MiningPayoutLayout.textY(y);
                currency(g,total.asset(),ROW_LEFT+LABEL_INSET,y,p.text());
                right(g,total.amount(),ROW_FIRST_RIGHT-LABEL_INSET,93,textY,p.text());
                currency(g,total.asset(),ROW_SECOND+LABEL_INSET,y,p.text());
                right(g,total.credited(),ROW_RIGHT-LABEL_INSET,93,textY,p.positive());
            }
            return;
        }
        Component historyTitle = snapshot.previousMinute() ? text("last_minute_history","Previous minute") : text("history","Mining history");
        com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,font.plainSubstrByWidth(historyTitle.getString(),ROW_RIGHT-ROW_LEFT),ROW_LEFT,MiningPayoutLayout.HEADING_Y,p.muted(),false);
        var entries = shownHistory;
        if (entries.isEmpty()) com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font, text("empty", "Nothing mined yet"), ROW_LEFT+LABEL_INSET, MiningPayoutLayout.textY(SCROLL_TOP), p.muted(), false);
        g.enableScissor(leftPos+ROW_LEFT,topPos+SCROLL_TOP,leftPos+historyRowRight(),topPos+SCROLL_TOP+SCROLL_HEIGHT);
        try {
        for (int i = 0; i < historyDrawCount(); i++) {
            var entry = entries.get(i + historyFirst());
            int y = MiningPayoutLayout.rowY(i,historyShift()),textY=MiningPayoutLayout.textY(y);
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font, DATE.format(Instant.ofEpochMilli(entry.time())), ROW_LEFT+LABEL_INSET, textY, p.muted(), false);
            currency(g,entry.asset(),126,y,p.text());
            right(g,entry.amount(),historyRowRight()-LABEL_INSET,110,textY,p.positive());
        }
        }finally{g.disableScissor();}
    }

    private void currency(GuiGraphics g,String asset,int x,int y,int color){
        if(CoinAtlas.hasIcon(asset))CoinAtlas.draw(g,asset,x,MiningPayoutLayout.iconY(y),MiningPayoutLayout.COIN_SIZE);
        else com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,asset,x,MiningPayoutLayout.textY(y),color,false);
    }

    private int historyRowRight(){return maxHistoryOffset()>0?SCROLL_X-LaptopLayoutGrid.GAP:ROW_RIGHT;}

    private List<Component> payoutTooltip(int mx,int my){
        int x=mx-leftPos,y=my-topPos-SCROLL_TOP;
        int index=historyOpen?historyRowAt(y):(y<0||y>=ROWS*ROW_HEIGHT||y%ROW_HEIGHT>=ROW_FACE_HEIGHT?-1:y/ROW_HEIGHT);
        if(index<0)return List.of();
        var totals=menu.snapshot().totals();
        String symbol,amount,price;
        if(historyOpen){
            if(x<ROW_LEFT||x>=historyRowRight()||index+historyFirst()>=shownHistory.size())return List.of();
            var row=shownHistory.get(index+historyFirst());
            symbol=row.asset(); amount=row.amount();
            price=totals.stream().filter(total->total.asset().equals(symbol)).map(MiningPayoutMenu.Total::spotPrice).findFirst().orElse("-");
        }else{
            boolean credited=x>=ROW_SECOND&&x<ROW_RIGHT;
            if(index>=totals.size()||(!credited&&(x<ROW_LEFT||x>=ROW_FIRST_RIGHT)))return List.of();
            var row=totals.get(index);
            symbol=row.asset(); amount=credited?row.credited():row.amount();price=row.spotPrice();
        }
        return CompactAmounts.miningTooltip(symbol,MiningValueTooltip.number(amount),MiningValueTooltip.number(price));
    }

    private static int warning(EconomyStyle.Palette p) {
        return p.light() ? 0xff64400f : 0xffffb578;
    }

    private void right(GuiGraphics g, String value, int right, int width, int y, int color) {
        value = CompactAmounts.groupedText(value);
        String shown = font.plainSubstrByWidth(value, width);
        if (!shown.equals(value)) shown = font.plainSubstrByWidth(value, width - font.width("...")) + "...";
        com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font, shown, right - font.width(shown), y, color, false);
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        if(!draggingHistory)historyMotion.update(offset,maxHistoryOffset(),System.nanoTime());
        EconomyStyle.worldBackdrop(g, width, height);
        super.render(g, mouseX, mouseY, partial);
        var lines=payoutTooltip(mouseX,mouseY);
        if(!lines.isEmpty())g.renderComponentTooltip(font,lines,mouseX,mouseY);
        menuNavigation.rendered();
    }
    @Override public void removed(){menuNavigation.cancel();super.removed();}
}
