package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.client.OwnedPanelWidgets;

import com.sss.cryptoeconomy.SmoothScrollPosition;
import com.sss.cryptoeconomy.realty.RealtyOrdersCodec.Op;
import com.sss.cryptoeconomy.client.EconomyStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The game server alone owns the order history and cancellation/refund state. */
public final class RealtyOrdersScreen extends Screen implements OwnedPanelWidgets.Owner {
    private final OwnedPanelWidgets ownedPanelWidgets=new OwnedPanelWidgets();
    @Override public OwnedPanelWidgets ownedPanelWidgets(){return ownedPanelWidgets;}

    private final com.sss.cryptoeconomy.client.MenuNavigationPress menuNavigation = new com.sss.cryptoeconomy.client.MenuNavigationPress(
            () -> minecraft != null && minecraft.gui.screen() == this && !com.sss.cryptoeconomy.client.UiEditBridge.previewing(this),()->com.sss.cryptoeconomy.client.GuiInput.held(0));
    private static final int PAD = RealtyBrowserLayout.INSET, ROW_GAP = 4, ROW_HEIGHT = 32, ROW_STEP = ROW_HEIGHT + ROW_GAP;
    private static final int LIST_INSET = 4;
    private static final int SCROLLBAR_WIDTH = RealtyScrollbar.WIDTH, SCROLLBAR_GAP = 2;
    private static final int DETAIL_CARD_INSET = RealtyOrderDetailLayout.PANEL_INSET;
    private static final String RUNNING = "in_progress";
    private final Screen back;
    private final RealtyHeader header;
    RealtyHeader header(){return header;}
    private List<Component> pointerTooltip=List.of();
    private Button closeButton;
    private List<RealtyBuild.Order> orders = List.of();
    private final SmoothScrollPosition orderPosition = new SmoothScrollPosition(), detailPosition = new SmoothScrollPosition();
    private final List<OrderRow> orderRows = new ArrayList<>();
    private Button refreshButton;
    private boolean draggingOrders, draggingDetail;
    private double orderGrab, detailGrab;
    private record ScrollBox(int x, int y, int w, int h) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }
    private UUID selected, materialsAvailableFor;
    private final java.util.Map<Button, Component> footerHints = new java.util.IdentityHashMap<>();
    private boolean russian, confirm, loading, cancelling, changingPause, available;
    private long revision;
    private int x, y, w, h, firstRow, ticks, detailScroll;
    private RealtyBrowserLayout layout;
    private final RealtyOrderTiming timing = new RealtyOrderTiming();
    private record DetailLine(String text, Long cents, int color, Component note) {
        DetailLine(String text, Long cents, int color) { this(text, cents, color, null); }
    }
    private String notice = "";
    private boolean speedDialog, speedLoading, speedApplying;
    private long speedPreviewStart,speedPreviewElapsed;
    private boolean deleteDialog, deleting, deleteFailed;
    private UUID speedTicket;
    private RealtyBuild.SpeedChangeQuote speedQuote;
    private RealtySpeedSnapshot speedSnapshot;
    private long speedSnapshotReceived;
    private RealtySpeed speedTarget,speedCurrent;
    private Component speedNotice;

    public RealtyOrdersScreen(Screen back) {
        super(Component.translatable("crypto_economy.realty.access_orders"));
        this.back = back;
        this.header=back instanceof RealtyCatalogScreen catalog?catalog.header():new RealtyHeader();
    }

    @Override public Component getTitle() { return label("Мои постройки", "My builds"); }
    @Override public boolean isPauseScreen() { return false; }

    @Override protected void init() {
        ownedPanelWidgets.begin(children());
        try{
            menuNavigation.cancel();
            russian = minecraft.getLanguageManager().getSelected().startsWith("ru");
            layout = RealtyBrowserLayout.fit(width, height);
            x = layout.x(); y = layout.y(); w = layout.width(); h = layout.height();
            draggingOrders = draggingDetail = false;
            orderPosition.snap(Math.min(firstRow, maxOrderScroll()));
            rebuild();
            refresh();
        }finally{
            if(fits()&&speedDialog&&speedTarget==null){
                var speedPanel=RealtySpeedLayout.of(width,height);
                ownedPanelWidgets.finish(children(),speedPanel.x(),speedPanel.y(),speedPanel.width(),speedPanel.height());
            }else ownedPanelWidgets.finish(children(),!fits()?null:new OwnedPanelWidgets.Bounds(x,y,w,h));
        }
    }

    private boolean fits() { return w >= 151 && h >= 145; }
    private int listTop() { return listFrameTop() + LIST_INSET; }
    private int footer() { return layout.footerY(); }
    private int listFrameTop() { return layout.bodyTop(); }
    private int listFrameBottom() { return layout.bodyBottom(); }
    private int detailTop() { return y + 31; }
    private int visibleRows() { return Math.max(1, (listFrameBottom() - LIST_INSET - listTop() + ROW_GAP) / ROW_STEP); }
    private int listBottom() { return listTop() + visibleRows() * ROW_STEP - ROW_GAP; }
    private int maxOrderScroll() { return Math.max(0, orders.size() - visibleRows()); }
    private boolean orderViewportContains(double mx, double my) {
        return mx >= x + PAD + LIST_INSET && mx < x + w - PAD - LIST_INSET
                && my >= listTop() && my < listBottom();
    }

    private ScrollBox orderTrack() {
        return new ScrollBox(x + w - PAD - LIST_INSET - SCROLLBAR_WIDTH,
                listTop(), SCROLLBAR_WIDTH, listBottom() - listTop());
    }

    private ScrollBox orderThumb(ScrollBox track) {
        int thumbHeight = Math.min(track.h(), Math.max(7,
                (int)Math.round(track.h() * visibleRows() / (double)Math.max(1, orders.size()))));
        int offset = (int)Math.round((track.h() - thumbHeight) * orderPosition.position() / Math.max(1, maxOrderScroll()));
        return new ScrollBox(track.x() + 1, track.y() + offset, track.w() - 2, thumbHeight);
    }

    private void drawOrderScrollbar(GuiGraphicsExtractor g, int mx, int my, EconomyStyle.Palette theme) {
        if (maxOrderScroll() == 0) return;
        var track = orderTrack();
        var thumb = orderThumb(track);
        RealtyScrollbar.draw(g, theme, track.x(), track.y(), track.h(), thumb.y(), thumb.h(),
                draggingOrders || thumb.contains(mx, my));
    }

    private void syncOrderRows() {
        int shift = orderPosition.first() * ROW_STEP + orderPosition.displacement(ROW_STEP);
        int limit = listBottom();
        for (int i = 0; i < orderRows.size(); i++) {
            var row = orderRows.get(i);
            int yy = listTop() + i * ROW_STEP - shift;
            row.setY(yy);
            row.visible = yy < limit && yy + ROW_HEIGHT > listTop();
            if (!row.visible && getFocused() == row) setFocused(null);
        }
    }

    private void changeOrderScroll(int next) {
        firstRow = Math.max(0, Math.min(maxOrderScroll(), next));
    }

    private void dragOrders(double mouseY) {
        var track = orderTrack();
        int travel = track.h() - orderThumb(track).h();
        if (travel <= 0) return;
        double ratio = Math.max(0, Math.min(1, (mouseY - track.y() - orderGrab) / travel));
        double target=ratio*maxOrderScroll();
        changeOrderScroll((int)Math.round(target));
        orderPosition.drag(target,maxOrderScroll(),System.nanoTime());
        syncOrderRows();
    }

    private void rebuild() {
        UUID focusId = getFocused() instanceof OrderRow row ? row.id : null;
        Component focusName = getFocused() instanceof Button button ? button.getMessage() : null;
        setFocused(null);
        clearWidgets();
        orderRows.clear();
        footerHints.clear();
        refreshButton = null;
        closeButton = null;
        if (!fits()) return;

        if (speedDialog) { addSpeedDialogButtons(); return; }
        if (deleteDialog) { addDeleteDialogButtons(); return; }
        int end = x + w - PAD, foot = footer();
        addHeaderClose();
        if (selected == null) {
            changeOrderScroll(firstRow);
            if (orderPosition.position() > maxOrderScroll()) orderPosition.snap(firstRow);
            if (maxOrderScroll() == 0) draggingOrders = false;
            refreshButton = button(layout.footerX(), foot, RealtyBrowserLayout.FOOTER_BUTTON_WIDTH, "Обновить", "Refresh", false, this::refresh);
            updateRefreshButton();
            int rail = maxOrderScroll() > 0 ? SCROLLBAR_WIDTH + SCROLLBAR_GAP : 0;
            int cardWidth = w - 2 * (PAD + LIST_INSET) - rail;
            for (var order : orders)
                orderRows.add(addRenderableWidget(new OrderRow(order, x + PAD + LIST_INSET, listTop(), cardWidth)));
            syncOrderRows();
        } else {
            var order = find(selected);
            if (!confirm && !cancelling && order != null) {
                buildDetailFooter(foot, order, selected.equals(materialsAvailableFor));
            } else {
                int availableWidth = w - 2 * PAD - 6, half = availableWidth / 2;
                Button backButton = confirm ? button(x + PAD, foot, half, "Назад", "Back", false, this::leaveDetails,"details-back")
                        : button(x + PAD, foot, half, "К списку", "Orders", false, this::leaveDetails,"details-back");
                backButton.active = !cancelling;
                if (order != null && isRunning(order)) {
                    Button action = confirm ? button(end - (availableWidth - half), foot, availableWidth - half,
                            "Подтвердить", "Confirm", true, this::cancel)
                            : button(end - (availableWidth - half), foot, availableWidth - half,
                            "Отменить стройку", "Cancel build", false, this::showConfirmation,"cancel-dialog");
                    action.active = !cancelling;
                }
            }
        }
        for (var widget : children()) {
            if (focusId != null && widget instanceof OrderRow row && row.visible && focusId.equals(row.id)) {
                setFocused(row); row.setFocused(true); break;
            }
            if (focusId == null && focusName != null && widget instanceof Button button
                    && button.active && focusName.equals(button.getMessage())) {
                setFocused(button); button.setFocused(true); break;
            }
        }
    }

    private record Action(Component title,Component compact,Runnable perform,String navigationKey){
        Action(Component title,Component compact,Runnable perform){this(title,compact,perform,null);}
    }
    private void buildDetailFooter(int foot, RealtyBuild.Order order, boolean hasMaterials) {
        if (showsSpeedAction(order)) {
            boolean roomy = RealtyOrderDetailLayout.hasUpgradeFooter(h);
            int buttonWidth = roomy ? Math.min(132, w - 2 * PAD) : 65;
            int buttonX = roomy ? x + (w - buttonWidth) / 2 : x + w - PAD - DETAIL_CARD_INSET - buttonWidth;
            int buttonY = roomy ? foot - 22 : detailTop() + 3;
            var speedButton = footerButton(buttonX, buttonY, buttonWidth, roomy ? 18 : 15,
                    detailsText("speed_open"), detailsText("speed_open"), this::openSpeedDialog,"speed-dialog");
            speedButton.active = !changingPause && hasSpeedAction(order);
            if (!speedButton.active && !"paused_by_player".equals(order.status()))
                footerHints.put(speedButton, detailsText("speed_pause_first"));
        }
        var buttons=new ArrayList<Action>(4);
        buttons.add(new Action(label("К списку","Orders"),label("Назад","Back"),this::leaveDetails,"details-back"));
        if(hasMaterials)buttons.add(new Action(detailsText("materials"),detailsText("materials_compact"),this::openMaterials,"materials"));
        if(isRunning(order)){
            if(hasMaterials)buttons.add(new Action(detailsText("missing_stock"),detailsText("missing_stock_short"),this::openMissingMaterials,"missing"));
            boolean resume="paused_by_player".equals(order.status());
            buttons.add(new Action(detailsText(resume?"resume":"pause"),detailsText(resume?"resume_compact":"pause_compact"),
                    ()->requestPause(!resume)));
            buttons.add(new Action(label("Отменить стройку","Cancel build"),label("Отмена","Cancel"),this::showConfirmation,"cancel-dialog"));
        }
        if (isTerminal(order))
            buttons.add(new Action(label("Удалить постройку", "Delete build"),
                    label("Удалить", "Delete"), this::openDeleteDialog,"delete-dialog"));
        for(int i=0;i<buttons.size();i++){
            var rect=RealtyOrderDetailLayout.action(w,PAD,buttons.size(),i);
            var button=buttons.get(i);
            footerButton(x+rect.left(),foot,rect.width(),18,button.title(),button.compact(),button.perform(),button.navigationKey());
        }
    }

    private static boolean isTerminal(RealtyBuild.Order order) {
        return order != null && ("completed".equals(order.status()) || "completed_partial".equals(order.status()) || "cancelled".equals(order.status()));
    }

    private void openDeleteDialog() {
        if (speedDialog || deleteDialog || !isTerminal(find(selected))) return;
        deleteDialog = true;
        deleting = deleteFailed = false;
        draggingDetail = false;
        ++revision;
        loading = false;
        rebuild();
    }

    private void dismissDeleteDialog() {
        if (deleting) return;
        deleteDialog = deleteFailed = false;
        rebuild();
        refresh();
    }

    private void deleteHistoryOrder() {
        if (!deleteDialog || deleting || !isTerminal(find(selected))) return;
        var client = minecraft;
        if (!RealtyOrdersRemote.ready(client)) {
            deleteFailed = true;
            return;
        }
        UUID orderId = selected;
        long request = ++revision;
        deleting = true;
        deleteFailed = false;
        rebuild();
        RealtyOrdersRemote.call(this,Op.DELETE,orderId,null,null,r->{
            boolean removed=r.ok;
            if (request != revision || client.gui.screen() != this) return;
            deleting = false;
            deleteFailed = !removed;
            if (removed) {
                orders = orders.stream().filter(order -> !orderId.equals(order.id())).toList();
                selected = materialsAvailableFor = null;
                deleteDialog = false;
                draggingOrders = false;
                timing.reset();
            }
            rebuild();
            if (removed) refresh();
        });
    }

    private void addDeleteDialogButtons() {
        var box = RealtyOrderDetailLayout.speedDialog(x, y, w, h);
        var cancel = RealtyOrderDetailLayout.action(box.width(), PAD, 2, 0);
        var okay = RealtyOrderDetailLayout.action(box.width(), PAD, 2, 1);
        var backLabel = label("Назад", "Back");
        var deleteLabel = label("Удалить", "Delete");
        footerButton(box.x() + cancel.left(), box.footer(), cancel.width(),18, backLabel, backLabel,
                this::dismissDeleteDialog,"delete-back").active = !deleting;
        footerButton(box.x() + okay.left(), box.footer(), okay.width(), deleteLabel, deleteLabel,
                this::deleteHistoryOrder).active = !deleting;
    }

    private void drawDeleteDialog(GuiGraphicsExtractor g, EconomyStyle.Palette p, RealtyBuild.Order order, int mx, int my) {
        var box = RealtyOrderDetailLayout.speedDialog(x, y, w, h);
        g.fill(x, y, x + w, y + h, p.light() ? 0x6024364a : 0x90000000);
        EconomyStyle.panel(g, box.x(), box.y(), box.width(), box.height(), p.panel(), p.border());
        int cx = box.x() + box.width() / 2, textWidth = box.width() - 2 * PAD;
        center(g, say("Удалить из истории?", "Delete from history?"), cx, box.y() + 8, textWidth, p.negative());
        if (order != null) center(g, safe(order.name()), cx, box.y() + 22, textWidth, p.text());
        center(g, say("Блоки останутся в мире.", "Blocks stay in the world."), cx, box.y() + 40, textWidth, p.muted());
        center(g, say("Платежи не изменятся.", "Payments are unchanged."), cx, box.y() + 54, textWidth, p.muted());
        if (deleteFailed || deleting) {
            var message = deleteFailed ? label("Не удалось удалить запись.", "Could not delete the entry.")
                    : label("Удаляю запись…", "Deleting the entry…");
            center(g, message.getString(), cx, box.toneRow(), textWidth, deleteFailed ? p.negative() : p.muted());
            if (mx >= box.x() + PAD && mx < box.x() + box.width() - PAD
                    && my >= box.toneRow() && my < box.toneRow() + font.lineHeight
                    && font.width(message) > textWidth) pointerTooltip = List.of(message);
        }
    }

    private static boolean canOfferSpeed(RealtyBuild.Order order) {
        return order != null && order.canAccelerate();
    }

    private boolean showsSpeedAction(RealtyBuild.Order order) {
        return order != null && isRunning(order) && !confirm && !cancelling;
    }

    private boolean hasSpeedAction(RealtyBuild.Order order) {
        return showsSpeedAction(order) && "paused_by_player".equals(order.status()) && canOfferSpeed(order);
    }

    private void openSpeedDialog() {
        if (speedDialog || changingPause || !hasSpeedAction(find(selected))) return;
        speedDialog = true;
        speedPreviewStart=System.nanoTime();speedPreviewElapsed=0;
        speedNotice = null;
        speedTarget=speedCurrent=null;
        refreshSpeedQuote();
    }

    private void dismissSpeedDialog() {
        if (speedApplying) return;
        ++revision;
        speedDialog = speedLoading = false;
        speedTarget=speedCurrent=null;
        speedQuote = null;
        speedNotice = null;
        loading = false;
        rebuild();
        refresh();
    }

    private void refreshSpeedQuote() {
        if (!speedDialog || speedApplying || selected == null) return;
        Minecraft client = minecraft;
        speedQuote = null;speedTicket=null;
        if(speedTarget==null)speedSnapshot=null;
        if (!RealtyOrdersRemote.ready(client)) {
            speedLoading = false;
            speedNotice = detailsText("speed_unavailable");
            rebuild();
            return;
        }
        UUID orderId = selected;
        var target=speedTarget;
        long request = ++revision;
        speedLoading = true;
        loading = false;
        rebuild();
        RealtyOrdersRemote.call(this,Op.QUOTE,orderId,target,null,r->{
            var active=r.speed;var quoted=r.quote;
            if (revision != request || !speedDialog || client.gui.screen() != this
                    || !orderId.equals(selected)) return;
            speedLoading = false;
            speedCurrent=active;speedTicket=r.ticket;
            if(target==null){speedSnapshot=r.speedSnapshot;speedSnapshotReceived=System.nanoTime();}
            speedQuote = quoted;
            if(target!=null&&quoted==null&&speedNotice==null)speedNotice=detailsText("speed_unavailable");
            rebuild();
        });
    }

    private void confirmSpeed() {
        var quote = speedQuote;
        if (!speedDialog || speedLoading || speedApplying || quote == null || !quote.affordable() || selected == null) return;
        Minecraft client = minecraft;
        if (!RealtyOrdersRemote.ready(client)) return;
        UUID orderId = selected;
        long request = ++revision;
        speedApplying = true;
        speedNotice = null;
        rebuild();
        RealtyOrdersRemote.call(this,Op.RETUNE,orderId,null,speedTicket,r->{
            var snapshot=r.orders;
            if (revision != request || !speedDialog || client.gui.screen() != this
                    || !orderId.equals(selected)) return;
            speedApplying = false;
            if (snapshot != null) orders = snapshot;
            String code = r.code;
            if ("speed_upgraded".equals(code) || "speed_pending".equals(code)) {
                speedDialog = false;
                speedQuote = null;
                speedNotice = null;
                notice = detailsText("speed_result_" + code).getString();
                timing.reset();
                rebuild();
                refresh();
            } else {
                speedNotice = detailsText("speed_result_" + code);
                refreshSpeedQuote(); // do not reuse a quote after any failed confirmation
            }
        });
    }

    private void addSpeedDialogButtons() {
        if(speedTarget==null){
            var picker=RealtySpeedLayout.of(width,height);
            for(var mode:RealtySpeed.values()){
                var card=picker.option(mode.ordinal());
                speedOption(card.x(),card.y(),card.width(),card.height(),RealtyPlacementScreen.modeLabel(mode),mode,()->{
                            speedTarget=mode;speedNotice=null;refreshSpeedQuote();
                        });
            }
            speedOption(picker.innerX(),picker.backY(),picker.innerWidth(),RealtySpeedLayout.BACK_HEIGHT,
                    Component.translatable("crypto_economy.realty.back"),null,()->queueOrderNavigation("speed-back",this::dismissSpeedDialog));
            return;
        }
        var box = RealtyOrderDetailLayout.speedDialog(x, y, w, h);
        var cancel = RealtyOrderDetailLayout.action(box.width(), PAD, 2, 0);
        var okay = RealtyOrderDetailLayout.action(box.width(), PAD, 2, 1);
        footerButton(box.x() + cancel.left(), box.footer(), cancel.width(),18, detailsText("speed_cancel"),
                detailsText("speed_cancel"), ()->{speedTarget=null;speedQuote=null;speedNotice=null;speedPreviewStart=System.nanoTime();speedPreviewElapsed=0;refreshSpeedQuote();},"speed-quote-back").active = !speedApplying;
        footerButton(box.x() + okay.left(), box.footer(), okay.width(), detailsText("speed_confirm"),
                detailsText("speed_confirm"), this::confirmSpeed).active =
                !speedLoading && !speedApplying && speedQuote != null && speedQuote.affordable();
    }

    private void speedOption(int x,int y,int w,int h,Component caption,RealtySpeed mode,Runnable click){
        boolean selected=mode!=null&&mode==speedCurrent;
        var narration=selected?caption.copy().append(" ").append(detailsText("speed_current")):caption;
        var button=new Button(x,y,w,h,caption,b->click.run(),n->narration.copy()){
            private final EconomyStyle.Motion motion=new EconomyStyle.Motion();
            @Override public void onPress(net.minecraft.client.input.InputWithModifiers ceInput) {motion.press();super.onPress(ceInput);}
            @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float partialTick){
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"widget",getX(),getY(),getWidth(),getHeight())) {
                if(mode==null&&menuNavigation.pressed("speed-back"))motion.press();
                motion.update(active&&isHoveredOrFocused());
                RealtyPlacementScreen.renderSpeedButton(g,font,this,mode,selected,active||selected,motion,russian,speedPreviewElapsed);
                if(mode!=null&&(isHovered()||pointerTooltip.isEmpty()&&isFocused()&&minecraft.getLastInputType().isKeyboard()))
                    pointerTooltip=RealtySpeedHint.lines(mode,speedSnapshot,speedSnapshotReceived,true);
            
        }}
        };
        button.active=mode==null||!speedLoading&&!selected;
        addRenderableWidget(button);
    }

    private void drawSpeedDialog(GuiGraphicsExtractor g, EconomyStyle.Palette p, int mx, int my) {
        g.fill(x, y, x + w, y + h, p.light() ? 0x6024364a : 0x90000000);
        var box = RealtyOrderDetailLayout.speedDialog(x, y, w, h);
        EconomyStyle.panel(g, box.x(), box.y(), box.width(), box.height(), p.panel(), p.border());
        int cx = box.x() + box.width() / 2;
        center(g, detailsText("speed_title").getString(), cx, box.y() + 7, box.width() - 2 * PAD, p.text());
        var quote = speedQuote;
        if (quote != null) {
            speedPriceRow(g, p, box, 0, "speed_before", quote.before(), p.text(), mx, my);
            speedPriceRow(g, p, box, 1, "speed_after", quote.after(), p.text(), mx, my);
            speedDetailRow(g,p,box,2,detailsText("speed_estimated_time").getString(),
                    timeValue(quote.estimateMillis(),true).getString(),p.text(),mx,my);
            int separator = box.line(3) - 3;
            g.fill(box.x() + PAD, separator, box.x() + box.width() - PAD, separator + 1, p.border());
            long delta=quote.delta();
            speedPriceRow(g,p,box,3,delta<0?"speed_refund":delta>0?"speed_extra":"speed_no_delta",
                    Math.abs(delta),delta<0?p.positive():delta>0?p.negative():p.muted(),mx,my);
        }
        Component message = speedApplying ? detailsText("speed_applying") : speedLoading ? detailsText("speed_loading")
                : speedNotice != null ? speedNotice : quote == null ? detailsText("speed_unavailable")
                : detailsText(quote.affordable() ? "speed_stays_paused" : "speed_insufficient");
        int tone = quote != null && !quote.affordable() ? p.negative() : p.muted();
        drawScaled(g, message.getString(), box.x() + PAD, box.toneRow(), box.width() - 2 * PAD, tone, 1);
        if (mx >= box.x() + PAD && mx < box.x() + box.width() - PAD
                && my >= box.toneRow() && my < box.toneRow() + font.lineHeight
                && font.width(message) > box.width() - 2 * PAD)
            pointerTooltip = List.of(message);
    }

    private void speedPriceRow(GuiGraphicsExtractor g, EconomyStyle.Palette p, RealtyOrderDetailLayout.SpeedDialog box,
                               int row, String key, long cents, int color, int mx, int my) {
        String value = (key.equals("speed_refund")?"+":key.equals("speed_extra")?"-":"") + RealtyCardPrice.exact(cents) + " USDT";
        speedDetailRow(g,p,box,row,detailsText(key).getString(),value,color,mx,my);
    }

    private void speedDetailRow(GuiGraphicsExtractor g,EconomyStyle.Palette p,RealtyOrderDetailLayout.SpeedDialog box,
                                int row,String name,String value,int color,int mx,int my){
        int yy = box.line(row), left = box.x() + PAD, right = box.x() + box.width() - PAD;
        int available = right - left, valueWidth = Math.min(available * 5 / 8, font.width(value));
        drawScaled(g, name, left, yy, available - valueWidth - 5, p.text(), 0);
        // Keep the entire exact surcharge readable even on the minimum-width layout.
        float scale = Math.min(1f, valueWidth / (float) Math.max(1, font.width(value)));
        g.pose().pushMatrix();
        try {
            g.pose().translate((float)(right - font.width(value) * scale),(float)(yy + (1f - scale) * font.lineHeight / 2f));
            g.pose().scale((float)(scale),(float)(scale));
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font, value, 0, 0, color, false);
        } finally { g.pose().popMatrix(); }
        if (mx >= left && mx < right && my >= yy && my < yy + font.lineHeight)
            pointerTooltip = List.of(Component.literal(name), Component.literal(value));
    }

    private void requestPause(boolean paused) {
        var order=find(selected);
        if(changingPause||cancelling||confirm||order==null||!isRunning(order)
                ||"paused_by_player".equals(order.status())==paused)return;
        var client=minecraft;
        if(!RealtyOrdersRemote.ready(client))return;
        UUID orderId=order.id();long request=++revision;
        changingPause=true;loading=false;notice="";rebuild();
        RealtyOrdersRemote.call(this,paused?Op.PAUSE:Op.RESUME,orderId,null,null,r->{
            var snapshot=r.orders;boolean accepted=r.ok;
            if(request!=revision)return;
            changingPause=false;
            if(client.gui.screen()!=this)return;
            if(snapshot!=null)orders=snapshot;
            if(!accepted)notice=detailsText("pause_unavailable").getString();
            timing.reset();rebuild();refresh();
        });
    }

    private Button footerButton(int x, int y, int w, Component title, Component compact, Runnable click) {
        return footerButton(x,y,w,18,title,compact,click);
    }

    private Button footerButton(int x,int y,int w,int height,Component title,Component compact,Runnable click){
        return footerButton(x,y,w,height,title,compact,click,null);
    }
    private Button footerButton(int x,int y,int w,int height,Component title,Component compact,Runnable click,String navigationKey){
        Component caption=font.width(title)<=w-6?title:compact;
        var button=new Button(x,y,w,height,caption,b->{if(navigationKey==null)click.run();else queueOrderNavigation(navigationKey,click);},n->title.copy()){
            private final EconomyStyle.Motion motion = new EconomyStyle.Motion();
            @Override public void onPress(net.minecraft.client.input.InputWithModifiers ceInput) { motion.press(); super.onPress(ceInput); }
            @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"widget",getX(),getY(),getWidth(),getHeight())) {
                if(navigationKey!=null&&menuNavigation.pressed(navigationKey))motion.press();
                motion.update(active && isHoveredOrFocused());
                int ink = EconomyStyle.button(g, getX(), getY(), getWidth(), getHeight(), false, active, motion);
                int depth = EconomyStyle.buttonDepth(getWidth(), getHeight());
                int offset = Math.round(com.sss.gambling.GamblingTheme.economyButtonOffset(
                        getWidth(), getHeight(), active, motion.depression()));
                drawScaled(g, getMessage().getString(), getX() + 3, getY() + (getHeight() - depth - font.lineHeight) / 2 + offset,
                        getWidth() - 6, ink, 1);
            
        }}
        };
        button.active=!changingPause;
        footerHints.put(button, title);
        return addRenderableWidget(button);
    }

    private void openMissingMaterials(){openMissingMaterials(selected);}

    private void openMissingMaterials(UUID id) {
        var order=find(id);
        if(order==null||!isRunning(order)||confirm||cancelling||changingPause)return;
        ++revision;
        loading=false;
        minecraft.gui.setScreen(new RealtyMissingMaterialsScreen(this,order.id()));
    }

    private void openMaterials() {
        var order = find(selected);
        if (order == null || confirm || cancelling || changingPause || !selected.equals(materialsAvailableFor)) return;
        // An in-flight history refresh must not keep the retained screen "loading" after Back.
        ++revision;
        loading = false;
        minecraft.gui.setScreen(new RealtyMaterialsScreen(this, order.id(), safe(order.name())));
    }

    private void updateRefreshButton() {
        if (refreshButton != null) refreshButton.active = !loading && !cancelling;
    }

    private RealtyBuild.Order find(UUID id) {
        if (id == null) return null;
        for (var order : orders) if (id.equals(order.id())) return order;
        return null;
    }

    private static boolean isRunning(RealtyBuild.Order order) { return RealtyOrderTiming.isBuilding(order.status()); }

    private void open(UUID id) {
        if (find(id) == null) return;
        selected = id;
        materialsAvailableFor = null;
        draggingOrders = false;
        orderPosition.snap(firstRow);
        detailScroll = 0;
        detailPosition.snap(0);
        timing.reset();
        confirm = false;
        notice = "";
        rebuild();
        refresh();
    }

    private void showConfirmation() {
        var order = find(selected);
        if (order == null || !isRunning(order)) return;
        confirm = true;
        notice = "";
        rebuild();
        refresh();
    }

    private void queueOrderNavigation(String key,Runnable action){
        UUID before=selected;boolean priorConfirm=confirm,priorSpeed=speedDialog,priorDelete=deleteDialog;
        java.util.function.BooleanSupplier valid=()->java.util.Objects.equals(before,selected)&&priorConfirm==confirm&&
                priorSpeed==speedDialog&&priorDelete==deleteDialog&&!cancelling&&!changingPause;
        if(key.equals("close"))menuNavigation.requestClose(key,valid,action);
        else menuNavigation.request(key,valid,action);
    }

    private void leaveDetails() {
        if (cancelling || changingPause) return;
        draggingDetail = false;
        if (confirm) confirm = false;
        else selected = null;
        notice = "";
        rebuild();
    }

    @Override public void onClose() {
        menuNavigation.cancel();
        if (speedDialog) dismissSpeedDialog();
        else if (deleteDialog) dismissDeleteDialog();
        else if (confirm) leaveDetails();
        else returnHome();
    }

    void returnHome() {
        menuNavigation.cancel();
        if (cancelling || changingPause || minecraft == null) return;
        if (back instanceof RealtyCatalogScreen catalog) catalog.returnHome();
        else if (back instanceof RealtyAccessScreen access) access.onClose();
        else RealtyHome.attached(minecraft, back);
    }

    @Override public void removed() {
        menuNavigation.cancel();
        ++revision;loading=false;speedLoading=false;
        super.removed();
    }

    @Override public void tick() {
        menuNavigation.tick();
        if (minecraft == null || minecraft.gui.screen() != this) return;
        super.tick();
        if(fits()&&!speedDialog&&!deleteDialog)header.refresh(minecraft);
        if (++ticks % 24 == 0) refresh();
        if(speedDialog&&speedTarget==null&&!speedLoading&&!speedApplying&&ticks%400==0)refreshSpeedQuote();
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent ceInput) {int key=ceInput.key(),scan=ceInput.keycode(),mods=ceInput.modifiers();
        if((key==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE||(com.sss.cryptoeconomy.client.MenuCloseKeys.inventory(minecraft,ceInput)&&!com.sss.cryptoeconomy.client.MenuCloseKeys.textFocused(this)))){
            if(com.sss.cryptoeconomy.client.MenuCloseKeys.accept(key)){if(!fits()||speedDialog||deleteDialog)onClose();else if(closeButton!=null&&closeButton.visible&&closeButton.active)menuNavigation.closeNow("close",()->!cancelling&&!changingPause,this::onClose);}
            return true;
        }
        if(menuNavigation.pressed("close"))return true;
        if (speedDialog) {
            if (key == com.mojang.blaze3d.platform.InputConstants.KEY_F5) { if (!speedLoading) refreshSpeedQuote(); return true; }
            return super.keyPressed(ceInput);
        }
        if (deleteDialog) return super.keyPressed(ceInput);
        if(fits()&&header.copyHovered(minecraft,ceInput))return true;
        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_F5) { refresh(); return true; }
        if (selected == null) {
            if (key == com.mojang.blaze3d.platform.InputConstants.KEY_PAGEUP) { changeOrderScroll(firstRow - visibleRows()); return true; }
            if (key == com.mojang.blaze3d.platform.InputConstants.KEY_PAGEDOWN) { changeOrderScroll(firstRow + visibleRows()); return true; }
            if (key == com.mojang.blaze3d.platform.InputConstants.KEY_HOME) { changeOrderScroll(0); return true; }
            if (key == com.mojang.blaze3d.platform.InputConstants.KEY_END) { changeOrderScroll(maxOrderScroll()); return true; }
        }
        if (selected != null && (key == com.mojang.blaze3d.platform.InputConstants.KEY_PAGEUP || key == com.mojang.blaze3d.platform.InputConstants.KEY_PAGEDOWN)) {
            var order = find(selected);
            if (order != null) scrollDetail(order, key == com.mojang.blaze3d.platform.InputConstants.KEY_PAGEUP ? -visibleDetailRows() : visibleDetailRows());
            return true;
        }
        return super.keyPressed(ceInput);
    }

    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent ceInput, boolean ceDouble) {double mx=ceInput.x(),my=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(menuNavigation.pressed("close"))return true;
        if (speedDialog || deleteDialog) return super.mouseClicked(ceInput,ceDouble);
        if (button==0 && fits() && selected!=null && !confirm) {
            var order=find(selected);
            if(order!=null&&"waiting_materials".equals(order.status())
                    &&waitingPill(x+PAD+5,detailTop()+18,w-2*PAD,order).contains(mx,my)){
                openMissingMaterials(selected);return true;
            }
        }
        if (button == 0 && fits() && selected == null && maxOrderScroll() > 0) {
            var track = orderTrack();
            if (track.contains(mx, my)) {
                var thumb = orderThumb(track);
                orderGrab = thumb.contains(mx, my) ? my - thumb.y() : thumb.h() / 2.0;
                draggingOrders = true;
                dragOrders(my);
                return true;
            }
        }
        if (button == 0 && fits() && selected != null) {
            var order = find(selected);
            var layout = detailLayout();
            var track = financeTrack(layout);
            if (order != null && track.contains(mx, my)) {
                int rows = detailLines(order).size();
                if (layout.maxScroll(rows) > 0) {
                    var thumb = financeThumb(track, layout, rows);
                    detailGrab = thumb.contains(mx, my) ? my - thumb.y() : thumb.h() / 2.0;
                    draggingDetail = true;
                    dragDetail(my);
                    return true;
                }
            }
        }
        return super.mouseClicked(ceInput,ceDouble);
    }

    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent ceInput, double dx, double dy) {double mx=ceInput.x(),my=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(menuNavigation.pressed("close"))return true;
        if (button == 0 && draggingOrders) {
            if (maxOrderScroll() > 0) dragOrders(my);
            return true;
        }
        if (button == 0 && draggingDetail) {
            if (selected != null) dragDetail(my);
            return true;
        }
        return super.mouseDragged(ceInput,dx,dy);
    }

    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent ceInput) {double mx=ceInput.x(),my=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button())==0&&menuNavigation.releaseClose(closeButton!=null&&closeButton.isMouseOver(ceInput.x(),ceInput.y())))return true;
        if (button == 0 && (draggingOrders || draggingDetail)) {
            long now=System.nanoTime();
            if(draggingOrders) orderPosition.drag(orderPosition.position(),maxOrderScroll(),now);
            if(draggingDetail) {
                var order=find(selected);
                if(order!=null)detailPosition.drag(detailPosition.position(),detailLayout().maxScroll(detailLines(order).size()),now);
            }
            draggingOrders = draggingDetail = false;
            return true;
        }
        return super.mouseReleased(ceInput);
    }

    @Override public boolean mouseScrolled(double mx, double my, double horizontal, double amount) {
        if(menuNavigation.pressed("close"))return true;
        if (speedDialog || deleteDialog) return true;
        if (selected == null && maxOrderScroll() > 0 && amount != 0 && orderViewportContains(mx, my)) {
            changeOrderScroll(firstRow + (amount < 0 ? 1 : -1));
            return true;
        }
        if (selected != null && amount != 0 && mx >= x + PAD && mx < x + w - PAD
                && my >= listTop() && my < footer() - 3) {
            var order = find(selected);
            if (order != null) scrollDetail(order, amount > 0 ? -1 : 1);
            return true;
        }
        return super.mouseScrolled(mx, my, horizontal, amount);
    }

    private void refresh() {
        if (speedDialog || deleteDialog || loading || cancelling || changingPause || minecraft == null || !fits()) return;
        Minecraft client = minecraft;
        if (!RealtyOrdersRemote.ready(client)) {
            if (available || !orders.isEmpty()) {
                available = false;
                orders = List.of();
                selected = materialsAvailableFor = null;
                confirm = false;
                rebuild();
            }
            return;
        }
        available = true;
        loading = true;
        updateRefreshButton();
        UUID requestedMaterials = selected;
        long revisionAtRequest = ++revision;
        RealtyOrdersRemote.call(this,Op.LIST,requestedMaterials,null,null,r->{
            var snapshot=r.orders;boolean unavailable=!r.ok||snapshot==null;
            UUID availableMaterials=r.hasMaterials?requestedMaterials:null;
            if (revision != revisionAtRequest || client.gui.screen() != this) return;
            loading = false;
            updateRefreshButton();
            boolean materialsChanged = java.util.Objects.equals(selected, requestedMaterials)
                    && !java.util.Objects.equals(materialsAvailableFor, availableMaterials);
            if (materialsChanged) materialsAvailableFor = availableMaterials;
            if (unavailable) {
                available = false;
                orders = List.of();
                selected = materialsAvailableFor = null;
                confirm = false;
                rebuild();
            } else if (!snapshot.equals(orders)) {
                UUID anchor = selected == null && !draggingOrders && firstRow > 0 && firstRow < orders.size()
                        ? orders.get(firstRow).id() : null;
                orders = snapshot;
                if (anchor != null) {
                    for (int i = 0; i < orders.size(); i++) {
                        if (!anchor.equals(orders.get(i).id())) continue;
                        if (i != firstRow) {
                            changeOrderScroll(i);
                            orderPosition.snap(firstRow);
                        }
                        break;
                    }
                }
                var order = find(selected);
                if (selected != null && order == null) selected = materialsAvailableFor = null;
                if (order == null || !isRunning(order)) confirm = false;
                if(order!=null&&"waiting_recovery".equals(order.status()))speedDialog=false;
                rebuild();
            } else if (materialsChanged) {
                rebuild();
            }
        });
    }

    private void cancel() {
        var order = find(selected);
        if (cancelling || !confirm || order == null || !isRunning(order)) return;
        Minecraft client = minecraft;
        if (!RealtyOrdersRemote.ready(client)) return;
        UUID orderId = order.id();
        cancelling = true;
        loading = false;
        long revisionAtRequest = ++revision;
        rebuild();
        RealtyOrdersRemote.call(this,Op.CANCEL,orderId,null,null,r->{
            String resultCode=r.ok?r.code:"unavailable";var snapshot=r.orders;
            if (revision != revisionAtRequest || client.gui.screen() != this) return;
            cancelling = false;
            confirm = false;
            if (snapshot != null) orders = snapshot;
            notice = switch (resultCode) {
                case "cancelled" -> say("Стройка отменена", "Build cancelled");
                case "speed_pending" -> detailsText("speed_result_speed_pending").getString();
        case "refund_pending" -> say("Возврат обрабатывается", "Refund is processing");
                default -> say("Статус изменился. Обновляю список", "Status changed. Refreshing orders");
            };
            rebuild();
            refresh();
        });
    }

    // Background is submitted explicitly before foreground. Never request a second blur.
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float partial) {}

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
        extractBlurredBackground(g);
        pointerTooltip=List.of();
        EconomyStyle.worldBackdrop(g, width, height);
        if (!fits()) {
            com.sss.cryptoeconomy.client.UiEditBridge.drawCenteredString(g,font, label("Уменьши масштаб интерфейса", "Reduce GUI scale"), width / 2, height / 2, 0xffeeeeee);
            return;
        }
        if(speedDialog&&speedTarget==null){
            if(speedPreviewStart==0)speedPreviewStart=System.nanoTime();
            speedPreviewElapsed=Math.max(0,System.nanoTime()-speedPreviewStart);
            RealtyPlacementScreen.renderSpeedWindow(g,font,RealtySpeedLayout.of(width,height));
            super.extractRenderState(g,mx,my,partialTick);
            RealtyTooltip.draw(g,font,pointerTooltip,mx,my,width,height);
            menuNavigation.rendered();
            return;
        }
        var p = EconomyStyle.theme();
        EconomyStyle.window(g, x, y, w, h);
        var balanceHint=header.draw(g,font,getTitle().getString(),x,y,w,mx,my,minecraft);
        var order = find(selected);
        if (order == null) {
            if(!draggingOrders) orderPosition.update(firstRow, maxOrderScroll(), System.nanoTime());
            syncOrderRows();
            int top = listFrameTop();
            EconomyStyle.panel(g, x + PAD, top, w - 2 * PAD, listFrameBottom() - top, p.inset(), p.border());
            drawOrderScrollbar(g, mx, my, p);
            if (orders.isEmpty()) {
                String msg = !available ? say("Доступно только в своём мире", "Available only in your own world")
                        : loading ? say("Загружаю список", "Loading orders")
                        : say("Здесь будет история строительства", "Your build history will appear here");
                center(g, msg, x + w / 2, (top + listFrameBottom() - font.lineHeight) / 2, w - 28, p.muted());
            }
            String counter = orders.isEmpty() ? say("0 заказов", "0 orders")
                    : (firstRow + 1) + "–" + Math.min(orders.size(), firstRow + visibleRows())
                        + say(" из ", " of ") + orders.size();
            center(g, counter, layout.centerX(), layout.counterY(), w - 30, p.muted());
        } else {
            detail(g, order, mx, my);
        }
        if (speedDialog) {
            pointerTooltip = List.of();
            drawSpeedDialog(g, p, mx, my);
        } else if (deleteDialog) {
            pointerTooltip = List.of();
            drawDeleteDialog(g, p, order, mx, my);
        }
        super.extractRenderState(g, mx, my, partialTick);
        int tx=mx,ty=my;
        if(pointerTooltip.isEmpty()&&!speedDialog&&!deleteDialog&&!balanceHint.isEmpty())pointerTooltip=balanceHint;
        if(pointerTooltip.isEmpty()&&closeButton!=null&&closeButton.isHovered()){
            pointerTooltip=List.of(closeButton.getMessage());
        }
        if (pointerTooltip.isEmpty() && selected != null) {
            for (var entry : footerHints.entrySet()) {
                if (entry.getKey().isHoveredOrFocused()) {
                    pointerTooltip = List.of(entry.getValue());
                    tx = entry.getKey().getX() + entry.getKey().getWidth() / 2;
                    ty = entry.getKey().getY();
                    break;
                }
            }
        }
        if(pointerTooltip.isEmpty()&&getFocused() instanceof OrderRow row&&row.isFocused()){
            pointerTooltip=row.tooltip();
            tx=row.getX()+row.getWidth()/2;
            ty=Math.max(listTop(),row.getY()+row.getHeight()/2);
        }
        RealtyTooltip.draw(g,font,pointerTooltip,tx,ty,width,height);
        menuNavigation.rendered();
    }

    private ScrollBox waitingPill(int left,int top,int width,RealtyBuild.Order order){
        return new ScrollBox(left,top,Math.min(RealtyOrderDetailLayout.orderTrack(width).statusWidth(),
                font.width(displayStatus(order))+8),13);
    }

    private void drawWaitingPill(GuiGraphicsExtractor g,ScrollBox box,RealtyBuild.Order order,int mx,int my){
        var p=EconomyStyle.theme(); int orange=statusColor(order);
        boolean hover=box.contains(mx,my);
        EconomyStyle.panel(g,box.x(),box.y(),box.w(),box.h(),EconomyStyle.mix(p.inset(),orange,hover?.28f:.16f),orange);
        center(g,displayStatus(order),box.x()+box.w()/2,box.y()+2,box.w()-6,orange);
        if(hover)pointerTooltip=List.of(detailsText("missing_stock"));
    }

    private void detail(GuiGraphicsExtractor g, RealtyBuild.Order order, int mx, int my) {
        var p = EconomyStyle.theme();
        int left = x + PAD, top = detailTop(), iw = w - 2 * PAD;
        EconomyStyle.panel(g, left, top, iw, RealtyOrderDetailLayout.detailBottom(detailContentFooter()) - top,
                p.inset(), p.border());
        String name = safe(order.name());
        int nameArea = iw - (showsSpeedAction(order) && !RealtyOrderDetailLayout.hasUpgradeFooter(h) ? 69 : 0);
        center(g, name, left + nameArea / 2, top + 8, nameArea - 20, p.text());
        if (font.width(name) > nameArea - 20 && mx >= left + 10 && mx < left + nameArea - 10
                && my >= top + 8 && my < top + 8 + font.lineHeight) {
            pointerTooltip=List.of(Component.literal(name));
        }
        String state = displayStatus(order);
        String progress = order.placed() + " / " + order.blocks() + " " + say("блоков", "blocks");
        int stateW = Math.min(iw * 2 / 5, font.width(state));
        int progressW = iw - stateW - 17;
        String display = font.width(progress) * .74f <= progressW
                ? progress : order.placed() + "/" + order.blocks();
        if("waiting_materials".equals(order.status()))drawWaitingPill(g,waitingPill(left+5,top+18,iw,order),order,mx,my);
        else drawScaled(g, state, left + 6, top + 20, stateW, statusColor(order), 0);
        drawScaled(g, display, left + iw - progressW - 6, top + 20, progressW, p.muted(), 2);
        if (mx >= left + 6 && mx < left + iw - 6 && my >= top + 20 && my < top + 20 + font.lineHeight)
            if(!"waiting_materials".equals(order.status())||!waitingPill(left+5,top+18,iw,order).contains(mx,my))
                pointerTooltip = List.of(Component.literal(state), Component.literal(progress));
        var layout = detailLayout();
        int trackY = Math.min(top + 32, layout.timeY() - 3), inner = iw - 12;
        g.fill(left + 6, trackY, left + 6 + inner, trackY + 2, p.border());
        int fill=RealtyOrderDetailLayout.progressFill(inner,order.placed(),order.blocks(),RealtyBuild.successfulStatus(order.status()));
        if (fill > 0) g.fill(left + 6, trackY, left + 6 + fill, trackY + 2, statusColor(order));

        var times = timing.read(order.id(), order.status(), order.placed(), order.blocks(), order.timeMs(),
                System.currentTimeMillis(), Util.getMillis());
        drawTiming(g, p, left, iw, layout, times, mx, my);
        drawFinance(g, p, left, iw, layout, detailLines(order), mx, my);
    }

    private int detailContentFooter() {
        return RealtyOrderDetailLayout.upgradeContentFooter(footer(), h, showsSpeedAction(find(selected)));
    }

    private RealtyOrderDetailLayout detailLayout() {
        return RealtyOrderDetailLayout.forWindow(detailTop(), detailContentFooter(), h, font.lineHeight);
    }

    private int visibleDetailRows() { return Math.max(1, detailLayout().visibleRows()); }

    private void scrollDetail(RealtyBuild.Order order,int by) {
        detailScroll=Math.max(0,Math.min(detailScroll+by,detailLayout().maxScroll(detailLines(order).size())));
    }

    private static Component detailsText(String key, Object... args) {
        return Component.translatable("crypto_economy.realty.order_detail." + key, args);
    }

    static Component timeValue(long millis, boolean approximate) {
        if (millis < 0) return Component.literal("\u2014");
        var duration = RealtyOrderTiming.duration(millis, approximate);
        var text = detailsText("time_" + duration.unit().name().toLowerCase(java.util.Locale.ROOT), duration.count())
                .copy();
        if (duration.tail() > 0) text.append(" ").append(detailsText("time_"
                + duration.tailUnit().name().toLowerCase(java.util.Locale.ROOT), duration.tail()));
        return text;
    }

    private void drawTiming(GuiGraphicsExtractor g, EconomyStyle.Palette p, int left, int width,
                            RealtyOrderDetailLayout layout, RealtyOrderTiming.View times, int mx, int my) {
        var first = RealtyOrderDetailLayout.timingCell(width, 0);
        var second = RealtyOrderDetailLayout.timingCell(width, 1);
        int y = layout.timeY(), h = layout.timeHeight();
        var leftCaption = detailsText("elapsed");
        var elapsed = timeValue(times.elapsedMs(), false);
        var leftHint = detailsText(times.elapsedMs() < 0 ? "elapsed_unknown" : "elapsed_hint");
        drawTimeCard(g, p, new ScrollBox(left + first.left(), y, first.width(), h), leftCaption, elapsed, leftHint, null, null,
                times.elapsedMs() < 0 ? p.muted() : p.text(), mx, my);

        var rightCaption = detailsText("remaining");
        var rightValue = switch (times.phase()) {
            case ESTIMATE -> timeValue(times.remainingMs(), true);
            case ESTIMATING -> detailsText("estimating");
            case WAITING -> detailsText("waiting");
            case PAUSED -> detailsText("status_paused");
            case FINISHING -> detailsText("finishing");
            case UNAVAILABLE -> timeValue(RealtyOrderTiming.UNKNOWN, false);
        };
        var rightHint = switch (times.phase()) {
            case ESTIMATE -> detailsText("estimate_hint");
            case ESTIMATING -> detailsText("estimating_hint");
            case WAITING -> detailsText("waiting_hint");
            case PAUSED -> detailsText("paused_hint");
            case FINISHING, UNAVAILABLE -> Component.empty();
        };
        drawTimeCard(g, p, new ScrollBox(left + second.left(), y, second.width(), h),
                rightCaption, rightValue, rightHint, detailsText("remaining_compact"),
                times.phase() == RealtyOrderTiming.Phase.WAITING ? detailsText("waiting_compact") : null,
                times.phase() == RealtyOrderTiming.Phase.ESTIMATE ? p.accent() : p.muted(), mx, my);
    }

    private void drawTimeCard(GuiGraphicsExtractor g, EconomyStyle.Palette p, ScrollBox card, Component caption,
                              Component value, Component hint, Component shortCaption, Component shortValue,
                              int valueColor, int mx, int my) {
        EconomyStyle.panel(g, card.x(), card.y(), card.w(), card.h(), p.panel(), p.border());
        int gap = card.h() >= 24 ? 2 : 0;
        int cy = card.y() + Math.max(1, (card.h() - font.lineHeight * 2 - gap) / 2), room = card.w() - 8;
        String cap = shortCaption != null && font.width(caption) * .74f > room
                ? shortCaption.getString() : caption.getString();
        String shown = shortValue != null && font.width(value) * .74f > room
                ? shortValue.getString() : value.getString();
        drawScaled(g, cap, card.x() + 4, cy, room, p.muted(), 1);
        drawScaled(g, shown, card.x() + 4, cy + font.lineHeight + gap, room, valueColor, 1);
        if (card.contains(mx, my)) pointerTooltip = hint.getString().isBlank()
                ? List.of(caption, value) : List.of(caption, value, hint);
    }

    private void drawFinance(GuiGraphicsExtractor g, EconomyStyle.Palette p, int left, int width,
                             RealtyOrderDetailLayout layout, List<DetailLine> lines, int mx, int my) {
        int x = left + DETAIL_CARD_INSET, w = width - 2 * DETAIL_CARD_INSET;
        EconomyStyle.panel(g, x, layout.financeY(), w, layout.financeBottom() - layout.financeY(),
                p.panel(), EconomyStyle.mix(p.border(), p.accent(), .20f));
        int visible = layout.visibleRows(), maxScroll = layout.maxScroll(lines.size());
        detailScroll = Math.min(detailScroll, maxScroll);
        if(!draggingDetail) detailPosition.update(detailScroll,maxScroll,System.nanoTime());
        int outer = layout.contentInset(), leftEdge = x + outer;
        int rightEdge = x + w - outer - (maxScroll > 0 ? SCROLLBAR_WIDTH + SCROLLBAR_GAP : 0);
        int bandWidth = rightEdge - leftEdge;
        int textLeft = leftEdge + 4, textWidth = bandWidth - 8;
        int headFill = EconomyStyle.mix(p.panel(), p.accent(), p.light() ? .14f : .19f);
        g.fill(leftEdge, layout.headTop(), rightEdge, layout.rowsY(), headFill);
        drawScaled(g, detailsText("costs").getString(), textLeft, layout.headingY(), textWidth, p.accent(), 0);
        if (visible == 0) return;
        int evenFill = EconomyStyle.mix(p.panel(), p.accent(), p.light() ? .045f : .065f);
        int oddFill = EconomyStyle.mix(p.panel(), p.accent(), p.light() ? .09f : .125f);
        int first=detailPosition.first(), shift=detailPosition.displacement(layout.step());
        int rowsEnd=layout.rowsY()+visible*layout.step();
        boolean hover = my>=layout.rowsY()&&my<rowsEnd;
        g.enableScissor(leftEdge,layout.rowsY(),rightEdge,rowsEnd);
        try {
            for (int i=0; i<Math.min(visible+(shift>0?1:0),lines.size()-first); i++) {
                var line=lines.get(i+first);
                int rowY=layout.rowTop(i)-shift, yy=layout.rowTextY(i,font.lineHeight)-shift;
                g.fill(leftEdge,rowY,rightEdge,rowY+layout.step(),(i+first)%2==0?evenFill:oddFill);
                if(line.cents()==null){
                    drawScaled(g,line.text(),textLeft,yy,textWidth,line.color(),0);
                    if(hover&&mx>=textLeft&&mx<textLeft+textWidth&&my>=rowY&&my<rowY+layout.step())
                        pointerTooltip=List.of(Component.literal(line.text()));
                }else moneyRow(g,mx,hover?my:Integer.MIN_VALUE,textLeft,yy,textWidth,line);
            }
        }finally{g.disableScissor();}
        if (maxScroll > 0) {
            var track = financeTrack(layout);
            var thumb = financeThumb(track, layout, lines.size());
            RealtyScrollbar.draw(g, p, track.x(), track.y(), track.h(), thumb.y(), thumb.h(),
                    draggingDetail || thumb.contains(mx, my));
        }
    }

    private ScrollBox financeTrack(RealtyOrderDetailLayout layout) {
        return new ScrollBox(x + w - PAD - DETAIL_CARD_INSET - layout.contentInset() - SCROLLBAR_WIDTH,
                layout.rowsY(), SCROLLBAR_WIDTH, layout.rowsBottom() - layout.rowsY());
    }

    private ScrollBox financeThumb(ScrollBox track, RealtyOrderDetailLayout layout, int rows) {
        int height = Math.min(track.h(), Math.max(7, track.h() * layout.visibleRows() / Math.max(1, rows)));
        int max = Math.max(1, layout.maxScroll(rows));
        int offset = (int)Math.round((track.h() - height) * Math.min(detailPosition.position(), max) / max);
        return new ScrollBox(track.x() + 1, track.y() + offset, track.w() - 2, height);
    }

    private void dragDetail(double mouseY) {
        var order = find(selected);
        if (order == null) return;
        var layout = detailLayout();
        var track = financeTrack(layout);
        int rows = detailLines(order).size(), max = layout.maxScroll(rows);
        int travel = track.h() - financeThumb(track, layout, rows).h();
        if (max <= 0 || travel <= 0) return;
        double fraction = Math.max(0, Math.min(1, (mouseY - track.y() - detailGrab) / travel));
        double target=fraction*max;
        detailScroll = (int)Math.round(target);
        detailPosition.drag(target,max,System.nanoTime());
    }

    // Terminal receipts are archived only after the wallet confirms the refund.
    static boolean hasSettledRefund(String status) {
        return "cancelled".equals(status) || "completed_partial".equals(status);
    }

    private List<DetailLine> detailLines(RealtyBuild.Order order) {
        var p=EconomyStyle.theme();
        var rows=new java.util.ArrayList<DetailLine>();
        boolean finalPrice="completed".equals(order.status())&&order.refund()==0;
        if (order.laborRate() > 0) {
            rows.add(new DetailLine(say("Работа (смета)", "Labor (quoted)"), order.plannedLabor(), p.text()));
        } else {
            rows.add(new DetailLine(say("Работа: нет данных", "Labor: not recorded"), null, p.muted()));
        }
        if (order.plannedReplacement() >= 0)
            rows.add(new DetailLine(finalPrice ? say("Замена", "Replacement")
                    : say("Замена (смета)", "Replacement (quoted)"), order.plannedReplacement(), p.accent()));
        if (!finalPrice && order.laborRate() > 0)
            rows.add(new DetailLine(say("Работа (факт)", "Labor (spent)"), order.spentLabor(), p.text()));
        if (!finalPrice && order.spentReplacement() >= 0)
            rows.add(new DetailLine(say("Замена (факт)", "Replacement (spent)"), order.spentReplacement(), p.accent()));
        if (order.orderFee() > 0) {
            boolean spent = order.orderFeeSpent() > 0;
            boolean stillQuoted = !spent && isRunning(order);
            long fee = stillQuoted ? order.orderFee() : order.orderFeeSpent();
            var hint = detailsText(spent ? "order_fee_earned" : stillQuoted ? "order_fee_first_block" : "order_fee_not_earned");
            rows.add(new DetailLine(detailsText(stillQuoted ? "order_fee_quoted" : "order_fee").getString(),
                    fee, stillQuoted ? p.accent() : p.text(), hint));
            // In compact GUIs keep the full note available by hovering the fee, rather than clipping it.
            if (font.width(hint) * .74f <= w - 42)
                rows.add(new DetailLine(hint.getString(), null, p.muted()));
        }
        rows.add(new DetailLine(say("Списано", "Charged"), order.charged(), p.text()));
        rows.add(new DetailLine(say("Потрачено", "Spent"), order.spent(), p.text()));
        boolean recovery="waiting_recovery".equals(order.status());
        if (!finalPrice&&!recovery) {
            String refundLabel = (hasSettledRefund(order.status())||"completed".equals(order.status())) ? say("Возвращено", "Refunded")
                    : "refund_pending".equals(order.status()) ? say("К возврату", "Refund due")
                    : say("Вернётся ≈", "Est. refund");
            rows.add(new DetailLine(refundLabel, order.refund(), p.positive()));
        }
        String detail = cancelling ? say("Отменяю стройку", "Cancelling build")
                : !notice.isEmpty() ? notice
                : confirm ? order.plannedReplacement()>0 ? say("Уже сделанные изменения останутся", "Changes already made will stay")
                    : say("Поставленные блоки останутся", "Placed blocks will stay")
                : "";
        if (recovery) rows.add(new DetailLine(detailsText("recovery_hint").getString(),null,statusColor(order)));
        if (!detail.isEmpty()) rows.add(new DetailLine(detail, null, p.muted()));
        if (confirm && !cancelling)
            rows.add(new DetailLine(say("Возврат зависит от прогресса на момент отмены",
                    "Refund is based on progress when cancellation runs"),null,p.muted()));
        return rows;
    }

    private void moneyRow(GuiGraphicsExtractor g, int mx, int my, int left, int yy, int width, DetailLine line) {
        String name = line.text(), value = RealtyCardPrice.exact(line.cents()) + " USDT";
        int room = width - 5, tw = Math.min(room * 3 / 5, font.width(value));
        drawScaled(g, name, left, yy, room - tw, EconomyStyle.theme().muted(), 0);
        drawScaled(g, value, left + width - tw, yy, tw, line.color(), 2);
        if (mx >= left && mx < left + width && my >= yy && my < yy + font.lineHeight
                && (line.note() != null || font.width(value) > tw || font.width(name) > room - tw)) {
            pointerTooltip = line.note() == null ? List.of(Component.literal(name), Component.literal(value))
                    : List.of(Component.literal(name), Component.literal(value), line.note());
        }
    }

    /** Keeps the original column edges and uses a tooltip when a compact row needs truncation. */
    private void drawScaled(GuiGraphicsExtractor g, String text, int x, int y, int width, int color, int alignment) {
        if (width <= 0) return;
        float scale = Math.max(.74f, Math.min(1f, width / (float)Math.max(1, font.width(text))));
        String shown = fit(text, (int)Math.floor(width / scale));
        float drawnWidth = font.width(shown) * scale;
        float left = alignment == 1 ? x + (width - drawnWidth) / 2 : alignment == 2 ? x + width - drawnWidth : x;
        g.pose().pushMatrix();
        try {
            g.pose().translate((float)(left),(float)(y + (font.lineHeight - font.lineHeight * scale) / 2));
            g.pose().scale((float)(scale),(float)(scale));
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font, shown, 0, 0, color, false);
        } finally { g.pose().popMatrix(); }
    }

    private String displayStatus(RealtyBuild.Order order) {
        return switch (order.status()) {
            case RUNNING -> say("Строится", "Building");
            case "waiting" -> detailsText("status_waiting").getString();
            case "paused_by_player" -> detailsText("status_paused").getString();
            case "waiting_materials" -> say("Ожидает материалы", "Waiting for materials");
            case "waiting_terrain" -> detailsText("status_waiting_terrain").getString();
            case "waiting_dimension" -> detailsText("status_waiting_dimension").getString();
            case "waiting_recovery" -> detailsText("status_waiting_recovery").getString();
            case "waiting_obstacle" -> detailsText("status_waiting_obstacle").getString();
            case "waiting_space" -> detailsText("status_waiting_space").getString();
            case "clearing" -> detailsText("status_clearing").getString();
            case "completed", "completed_partial" -> say("Готово", "Completed");
            case "cancelled" -> say("Отменено", "Cancelled");
            case "speed_pending" -> detailsText("speed_result_speed_pending").getString();
            case "refund_pending" -> say("Ожидает возврата", "Refund pending");
            default -> say("Неизвестный статус", "Unknown status");
        };
    }

    private int statusColor(RealtyBuild.Order order) {
        var p = EconomyStyle.theme();
        return switch (order.status()) {
            case "completed", "completed_partial" -> p.positive();
            case "waiting_materials", "waiting_terrain", "waiting_obstacle", "waiting_space", "waiting_dimension", "waiting_recovery" -> p.light() ? 0xff924000 : 0xffffb454;
            case RUNNING, "waiting", "clearing", "paused_by_player", "speed_pending", "refund_pending" -> p.accent();
            default -> p.muted();
        };
    }

    private void addHeaderClose() {
        Component caption = label("Закрыть", "Close");
        var close = new Button(x + w - EconomyStyle.HEADER_RIGHT - EconomyStyle.HEADER_CLOSE_WIDTH,
                y + EconomyStyle.HEADER_TOP, EconomyStyle.HEADER_CLOSE_WIDTH, EconomyStyle.HEADER_HEIGHT,
                caption, button -> queueOrderNavigation("close",this::onClose), narration -> narration.get()) {
            private final EconomyStyle.Motion motion = new EconomyStyle.Motion();
            @Override public void onPress(net.minecraft.client.input.InputWithModifiers ceInput){
                if(ceInput instanceof net.minecraft.client.input.MouseButtonEvent){motion.press();super.onPress(ceInput);}else menuNavigation.closeNow("close",()->!cancelling&&!changingPause,RealtyOrdersScreen.this::onClose);
            }
            @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"widget",getX(),getY(),getWidth(),getHeight())) {
                motion.update(active && isHoveredOrFocused());
                EconomyStyle.headerClose(g, getX(), getY(), getWidth(), getHeight(),
                        active, motion.hover(), menuNavigation.closeDepression("close",motion.depression()));
            
        }}
        };
        close.active = !cancelling && !changingPause;
        closeButton=close;
        addRenderableWidget(close);
    }

    private Button button(int x,int y,int w,String ru,String en,boolean chosen,Runnable click){
        return button(x,y,w,ru,en,chosen,click,null);
    }
    private Button button(int x,int y,int w,String ru,String en,boolean chosen,Runnable click,String navigationKey){
        Component title=label(ru,en);
        var button=navigationKey==null?EconomyStyle.widget(x,y,w,18,title,chosen,b->click.run())
                :EconomyStyle.navigationWidget(x,y,w,18,title,b->queueOrderNavigation(navigationKey,click),()->menuNavigation.pressed(navigationKey));
        return addRenderableWidget(button);
    }

    private String say(String ru, String en) { return net.minecraft.locale.Language.getInstance().getOrDefault("crypto_economy.realty.localized."+Integer.toUnsignedString((ru+"|"+en).hashCode(),16),russian ? ru : en); }
    private Component label(String ru, String en) { return Component.literal(say(ru, en)); }

    private static String safe(String value) {
        if (value == null) return "";
        StringBuilder safe = new StringBuilder();
        value.codePoints().filter(c -> !Character.isISOControl(c) && Character.getType(c) != Character.FORMAT && c != '§')
                .limit(128).forEach(safe::appendCodePoint);
        return safe.toString().strip();
    }

    private String fit(String s, int w) {
        if (w <= 0 || s.isEmpty()) return "";
        if (font.width(s) <= w) return s;
        int reserve = font.width("…");
        return w > reserve ? font.plainSubstrByWidth(s, w - reserve) + "…" : "";
    }

    private void clip(GuiGraphicsExtractor g, String s, int x, int y, int w, int color) {
        com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font, fit(s, w), x, y, color, false);
    }

    private void center(GuiGraphicsExtractor g, String s, int center, int y, int w, int color) {
        String shown = fit(s, w);
        com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font, shown, center - font.width(shown) / 2, y, color, false);
    }

    private final class OrderRow extends Button {
        private final EconomyStyle.Motion motion = new EconomyStyle.Motion();
        private final UUID id;

        OrderRow(RealtyBuild.Order order, int bx, int by, int bw) {
            super(bx, by, bw, ROW_HEIGHT, Component.literal(safe(order.name())),
                    button -> queueOrderNavigation("order/"+order.id(),()->open(order.id())), narration -> narration.get());
            id = order.id();
        }

        private List<Component> tooltip(){
            var order=find(id);
            if(order==null)return List.of();
            return List.of(Component.literal(safe(order.name())),Component.literal(
                    displayStatus(order)+" \u00b7 "+order.placed()+" / "+order.blocks()));
        }

        @Override public void onPress(net.minecraft.client.input.InputWithModifiers ceInput) { motion.press(); super.onPress(ceInput); }

        @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent ceInput, boolean ceDouble) {double mx=ceInput.x(),my=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
            if (speedDialog || deleteDialog) return super.mouseClicked(ceInput,ceDouble);
            var order=find(id);
            if(button==0&&order!=null&&"waiting_materials".equals(order.status())
                    &&orderViewportContains(mx,my)&&waitingPill(getX()+5,getY()+16,width,order).contains(mx,my)){
                queueOrderNavigation("order-missing/"+id,()->openMissingMaterials(id));return true;
            }
            return orderViewportContains(mx, my) && super.mouseClicked(ceInput,ceDouble);
        }

        @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"widget",getX(),getY(),getWidth(),getHeight())) {
            var order = find(id);
            if (order == null) return;
            // Hide both pixels and hover behavior for the fraction of a scrolling card outside the list.
            isHovered &= orderViewportContains(mx, my);
            if(isHovered)pointerTooltip=tooltip();
            g.enableScissor(getX(), listTop(), getX() + width, listBottom());
            try {
                if(menuNavigation.pressed("order/"+id)||menuNavigation.pressed("order-missing/"+id))motion.press();
                motion.update(active && isHoveredOrFocused());
                int ink = EconomyStyle.button(g, getX(), getY(), width, height, false, active, motion);
                int press = Math.round(motion.depression() * Math.max(0, EconomyStyle.buttonDepth(width, height) - 1));
                int left = getX() + 6, right = getX() + width - 6, top = getY() + 6 + press;
                boolean complete=RealtyBuild.successfulStatus(order.status());
                var track=RealtyOrderDetailLayout.orderTrack(width);
                String state=displayStatus(order),progress=order.placed()+" / "+(complete?order.placed():order.blocks());
                int inkStatus = statusColor(order);
                center(g, getMessage().getString(), getX() + track.center(), top, width - 20, ink);
                if("waiting_materials".equals(order.status())) {
                    var tag=waitingPill(getX()+5,getY()+16,width,order);
                    drawWaitingPill(g,tag,order,mx,my);
                } else clip(g,state,left,top+12,track.statusWidth(),inkStatus);
                drawScaled(g,progress,right-track.endCountWidth(),top+12,track.endCountWidth(),EconomyStyle.theme().muted(),2);
                int trackX=getX()+track.left(),trackRight=getX()+track.right(),trackY=top+15;
                if(track.width()>0)g.fill(trackX,trackY,trackRight,trackY+2,EconomyStyle.theme().border());
                int done=RealtyOrderDetailLayout.progressFill(track.width(),order.placed(),order.blocks(),complete);
                if (done > 0) g.fill(trackX, trackY, trackX + done, trackY + 2, inkStatus);
            } finally {
                g.disableScissor();
            }
        
        }}
    }
}
