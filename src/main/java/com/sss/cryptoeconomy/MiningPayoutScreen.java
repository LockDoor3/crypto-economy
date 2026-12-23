package com.sss.cryptoeconomy;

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
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = CryptoEconomy.ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class MiningPayoutScreen extends AbstractContainerScreen<MiningPayoutMenu> {
    private static final int ROWS = 9, FIRST_ROW = 57, ROW_HEIGHT = 14;
    private static final int LIST_BOTTOM = 185, FOOTER_Y = 192;
    private static final int WINDOW_WIDTH = 308;
    private static final int HEADER_X = 11, HEADER_Y = EconomyStyle.HEADER_TOP,
            HEADER_SIZE = EconomyStyle.HEADER_HEIGHT, HEADER_GAP = EconomyStyle.HEADER_GAP;
    private static final int CLOSE_X = WINDOW_WIDTH - EconomyStyle.HEADER_RIGHT - EconomyStyle.HEADER_CLOSE_WIDTH;
    private static final int COUNTDOWN_X = 158, COUNTDOWN_WIDTH = CLOSE_X - HEADER_GAP - COUNTDOWN_X;
    private static final int HEADER_TEXT_Y = HEADER_Y + (HEADER_SIZE - 8) / 2;
    private static final int QUEUED_Y = HEADER_Y + HEADER_SIZE + 1;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM HH:mm").withZone(ZoneId.systemDefault());
    private List<MiningPayoutMenu.Entry> shownHistory = List.of();
    private static final int SCROLL_X = 290, SCROLL_WIDTH = 6, SCROLL_TOP = FIRST_ROW - 2;
    private static final int SCROLL_HEIGHT = ROWS * ROW_HEIGHT - 1;
    private boolean historyOpen, draggingHistory;
    private int offset, dragAnchor;

    MiningPayoutScreen(MiningPayoutMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = WINDOW_WIDTH;
        imageHeight = 218;
    }

    @SubscribeEvent public static void register(RegisterMenuScreensEvent event) {
        event.register(CryptoEconomy.PAYOUT_MENU.get(), MiningPayoutScreen::new);
    }

    @Override protected void init() {
        super.init();
        addRenderableWidget(backIcon());
        addRenderableWidget(EconomyStyle.widget(leftPos + 10, topPos + FOOTER_Y, 84, 18,
            historyButtonLabel(), b -> {historyOpen = !historyOpen; draggingHistory = false; b.setMessage(historyButtonLabel()); scroll(0);}));
        updateHistory();
    }

    private Button backIcon() {
        Component back = text("back", "Back");
        Button button = new Button(leftPos + CLOSE_X, topPos + HEADER_Y, EconomyStyle.HEADER_CLOSE_WIDTH,
                HEADER_SIZE, back, ignored -> request(MiningPayoutMenu.BACK), name -> name.get()) {
            private final EconomyStyle.Motion motion = new EconomyStyle.Motion();

            @Override public void onPress() {
                motion.press();
                super.onPress();
            }

            @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
                motion.update(active && isHoveredOrFocused());
                EconomyStyle.headerClose(g,getX(),getY(),width,height,active,
                        motion.hover(),motion.depression());
            }
        };
        button.setTooltip(Tooltip.create(back));
        return button;
    }

    @Override protected void containerTick() {
        super.containerTick();
        updateHistory();
    }

    private void updateHistory() {
        var now = menu.snapshot().history();
        if (!now.equals(shownHistory)) {
            if (offset > 0 && offset < shownHistory.size()) {
                int anchor = now.indexOf(shownHistory.get(offset));
                if (anchor >= 0) offset = anchor;
            }
            shownHistory = now;
        }
        scroll(0);
    }

    private static Component text(String key, String fallback, Object... arguments) {
        return Component.translatableWithFallback("crypto_economy.mining_payout." + key, fallback, arguments);
    }

    private Component historyButtonLabel() {
        return historyOpen ? text("overview","Overview") : text("details_history","History");
    }

    @Override public boolean keyPressed(int key,int scan,int mods){
        if(key==org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE){
            request(MiningPayoutMenu.BACK);
            return true;
        }
        return super.keyPressed(key,scan,mods);
    }

    private void request(int action) {
        if (minecraft != null && minecraft.gameMode != null && minecraft.player != null && minecraft.player.containerMenu == menu)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    private int maxHistoryOffset() { return Math.max(0, shownHistory.size() - ROWS); }

    private void scroll(int by) {
        offset = Math.max(0, Math.min(maxHistoryOffset(), offset + by));
        if (maxHistoryOffset() == 0) draggingHistory = false;
    }

    private int thumbHeight() {
        return Math.max(10, SCROLL_HEIGHT * ROWS / Math.max(ROWS, shownHistory.size()));
    }

    private int thumbOffset() {
        return maxHistoryOffset() == 0 ? 0
            : Math.round((SCROLL_HEIGHT - thumbHeight()) * (offset / (float) maxHistoryOffset()));
    }

    private boolean onHistoryTrack(double x,double y) {
        return historyOpen && maxHistoryOffset() > 0
            && x >= leftPos + SCROLL_X && x < leftPos + SCROLL_X + SCROLL_WIDTH
            && y >= topPos + SCROLL_TOP && y < topPos + SCROLL_TOP + SCROLL_HEIGHT;
    }

    private void dragHistoryTo(double y) {
        double travel=Math.max(1,SCROLL_HEIGHT-thumbHeight());
        double fraction=(y-topPos-SCROLL_TOP-dragAnchor)/travel;
        offset=(int)Math.round(Math.max(0,Math.min(1,fraction))*maxHistoryOffset());
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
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
        if(button==0&&draggingHistory){
            dragHistoryTo(y);
            return true;
        }
        return super.mouseDragged(x,y,button,dx,dy);
    }

    @Override public boolean mouseReleased(double x,double y,int button) {
        if(button==0&&draggingHistory){
            draggingHistory=false;
            return true;
        }
        return super.mouseReleased(x,y,button);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal,double direction) {
        if (historyOpen && x >= leftPos + 9 && x < leftPos + imageWidth - 9
            && y >= topPos + FIRST_ROW - 3 && y < topPos + LIST_BOTTOM) {
            if(direction!=0)scroll((int)Math.copySign(Math.max(1,Math.min(ROWS,Math.abs(direction))),-direction));
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, direction);
    }

    // The inherited render() calls this hook before slots/widgets; skip its duplicate vanilla menu tint.
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float partial) { renderBg(g,partial,mx,my); }

    @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        var p = EconomyStyle.theme();
        EconomyStyle.window(g, leftPos, topPos, imageWidth, imageHeight);
        if (historyOpen) EconomyStyle.panel(g, leftPos + 9, topPos + 37, 290, LIST_BOTTOM - 37, p.panel(), p.border());
        else for (int x : new int[]{9, 156}) EconomyStyle.panel(g, leftPos + x, topPos + 37, 143, LIST_BOTTOM - 37, p.panel(), p.border());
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

        int count = historyOpen ? Math.min(ROWS, Math.max(0, shownHistory.size() - offset)) : Math.min(ROWS, snapshot.totals().size());
        for (int i = 0; i < count; i++) {
            int y = topPos + FIRST_ROW - 2 + i * ROW_HEIGHT;
            int row = (i & 1) == 0 ? p.inset() : EconomyStyle.mix(p.panel(), p.inset(), .48f);
            if (historyOpen) {
                int rowRight=maxHistoryOffset()>0?SCROLL_X-3:297;
                boolean hover = mouseX >= leftPos + 11 && mouseX < leftPos + rowRight && mouseY >= y && mouseY < y + ROW_HEIGHT - 1;
                int fill = hover ? EconomyStyle.mix(row,p.hover(),.45f) : row;
                EconomyStyle.panel(g,leftPos + 11,y,rowRight-11,ROW_HEIGHT - 1,fill,fill);
            } else {
                EconomyStyle.panel(g,leftPos + 11,y,139,ROW_HEIGHT - 1,row,row);
                EconomyStyle.panel(g,leftPos + 158,y,139,ROW_HEIGHT - 1,row,row);
            }
        }
        if(historyOpen&&maxHistoryOffset()>0){
            int x=leftPos+SCROLL_X,y=topPos+SCROLL_TOP;
            EconomyStyle.panel(g,x,y,SCROLL_WIDTH,SCROLL_HEIGHT,p.inset(),p.border());
            int thumb=draggingHistory||onHistoryTrack(mouseX,mouseY)?p.accent():p.muted();
            EconomyStyle.panel(g,x+1,y+thumbOffset(),SCROLL_WIDTH-2,thumbHeight(),thumb,thumb);
        }
    }

    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        var p = EconomyStyle.theme();
        int titleWidth = COUNTDOWN_X - HEADER_X - HEADER_GAP;
        g.drawString(font, font.plainSubstrByWidth(title.getString(), titleWidth), HEADER_X, HEADER_TEXT_Y, p.text(), false);
        var snapshot = menu.snapshot();
        Component countdown = snapshot.active()
            ? text("payout_in", "Next batch in %s s", snapshot.remaining())
            : text("waiting", "Waiting for mining");
        String label = font.plainSubstrByWidth(countdown.getString(), COUNTDOWN_WIDTH - 10);
        g.drawString(font, label, COUNTDOWN_X + (COUNTDOWN_WIDTH - font.width(label)) / 2, HEADER_TEXT_Y,
            snapshot.active() ? p.accent() : p.muted(), false);
        if (snapshot.queued()) {
            String queued = font.plainSubstrByWidth(text("queued", "Earlier payout pending").getString(), imageWidth - 32);
            g.drawString(font, queued, 15, QUEUED_Y + 1, warning(p), false);
        }
        if (!historyOpen) {
            g.drawString(font,font.plainSubstrByWidth(text("this_minute","This minute").getString(),133),14,43,p.muted(),false);
            g.drawString(font,font.plainSubstrByWidth(text("credited_lifetime","Credited В· all time").getString(),133),161,43,p.muted(),false);
            var totals = snapshot.totals();
            for (int i = 0; i < Math.min(ROWS,totals.size()); i++) {
                var total = totals.get(i);
                int y = FIRST_ROW + i * ROW_HEIGHT;
                currency(g,total.asset(),15,y,p.text());
                right(g,total.amount(),146,93,y,p.text());
                currency(g,total.asset(),162,y,p.text());
                right(g,total.credited(),293,93,y,p.positive());
            }
            return;
        }
        Component historyTitle = snapshot.previousMinute() ? text("last_minute_history","Previous minute") : text("history","Mining history");
        g.drawString(font,font.plainSubstrByWidth(historyTitle.getString(),277),14,43,p.muted(),false);
        var entries = shownHistory;
        if (entries.isEmpty()) g.drawString(font, text("empty", "Nothing mined yet"), 15, FIRST_ROW, p.muted(), false);
        for (int i = 0; i < ROWS && i + offset < entries.size(); i++) {
            var entry = entries.get(i + offset);
            int y = FIRST_ROW + i * ROW_HEIGHT;
            g.drawString(font, DATE.format(Instant.ofEpochMilli(entry.time())), 15, y, p.muted(), false);
            currency(g,entry.asset(),126,y,p.text());
            right(g,entry.amount(),maxHistoryOffset()>0?SCROLL_X-7:293,110,y,p.positive());
        }
    }

    private void currency(GuiGraphics g,String asset,int x,int y,int color){
        if(CoinAtlas.hasIcon(asset))CoinAtlas.draw(g,asset,x,y-1,11);
        else g.drawString(font,asset,x,y,color,false);
    }

    private List<Component> payoutTooltip(int mx,int my){
        int x=mx-leftPos,y=my-topPos-FIRST_ROW+2;
        if(y<0||y>=ROWS*ROW_HEIGHT||y%ROW_HEIGHT>=ROW_HEIGHT-1)return List.of();
        int index=y/ROW_HEIGHT;
        var totals=menu.snapshot().totals();
        String symbol,amount,price;
        if(historyOpen){
            if(x<11||x>=(maxHistoryOffset()>0?SCROLL_X-3:297)||index+offset>=shownHistory.size())return List.of();
            var row=shownHistory.get(index+offset);
            symbol=row.asset(); amount=row.amount();
            price=totals.stream().filter(total->total.asset().equals(symbol)).map(MiningPayoutMenu.Total::spotPrice).findFirst().orElse("-");
        }else{
            boolean credited=x>=158&&x<297;
            if(index>=totals.size()||(!credited&&(x<11||x>=150)))return List.of();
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
        g.drawString(font, shown, right - font.width(shown), y, color, false);
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.flush();
        renderBlurredBackground(partial);
        EconomyStyle.worldBackdrop(g, width, height);
        super.render(g, mouseX, mouseY, partial);
        var lines=payoutTooltip(mouseX,mouseY);
        if(!lines.isEmpty())g.renderComponentTooltip(font,lines,mouseX,mouseY);
    }
}
