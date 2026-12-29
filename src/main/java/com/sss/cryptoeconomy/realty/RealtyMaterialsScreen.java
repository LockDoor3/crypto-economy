package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.client.OwnedPanelWidgets;

import com.sss.cryptoeconomy.client.EconomyStyle;
import com.sss.cryptoeconomy.realty.RealtyListPreferences.Sort;
import com.sss.cryptoeconomy.realty.RealtyListPreferences.Study;
import com.sss.gambling.GamblingTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.text.Collator;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

final class RealtyMaterialsScreen extends Screen implements com.sss.cryptoeconomy.client.ShopIconResolution, OwnedPanelWidgets.Owner {
    private final OwnedPanelWidgets ownedPanelWidgets=new OwnedPanelWidgets();
    @Override public OwnedPanelWidgets ownedPanelWidgets(){return ownedPanelWidgets;}

    private final com.sss.cryptoeconomy.client.MenuNavigationPress menuNavigation = new com.sss.cryptoeconomy.client.MenuNavigationPress(
            () -> minecraft != null && minecraft.gui.screen() == this && !com.sss.cryptoeconomy.client.UiEditBridge.previewing(this),()->com.sss.cryptoeconomy.client.GuiInput.held(0));
    private static final int ROW_HEIGHT = 23;
    private static final int HEADER_HEIGHT = 22;
    private static final int SUMMARY_HEIGHT = 32;
    private static final int SUMMARY_GAP = 4;
    private static final int WAITING_STRIP = 22;
    private static final int LABEL_INSET = 6;
    private static final int SCROLL_GAP = 3, GUTTER = SCROLL_GAP + RealtyScrollbar.WIDTH;
    private static final int PADDING = 8, FRAME_INSET = 4;
    private static final int MIN_GUI_WIDTH = 260, MIN_GUI_HEIGHT = 158;
    private static final int FILTER_ROW = 23;
    private static final int FOOTER_GAP = RealtyMaterialHiding.GRID;

    private final Screen back;
    private final RealtyHeader header;
    private final RealtyPlacementScreen placement;
    private final UUID orderId;
    private final String orderName;
    private Button closeButton, bookmarksButton, bulkButton;
    private boolean bulkLimitNotice, hasBulkCandidate;
    private Study study;
    private final Map<Study,Button> studyFilters = new java.util.EnumMap<>(Study.class);
    private Component bookmarkNotice;
    private boolean bookmarkUnavailable, inlineFilters;
    private RealtyOrderMaterials.Snapshot orderData;
    private Map<Identifier, RealtyOrderMaterials.Row> orderPrices = Map.of();
    private List<BigInteger> totals = List.of();
    private boolean orderLoading, orderRead, pollOrder = true;
    private int orderTicks;
    private long orderRevision;
    private static final int INVENTORY_REFRESH_TICKS=20;
    private long inventoryRevision;
    private int inventoryTicks;
    private boolean inventoryLoading;
    private Map<Item,Integer> inventoryCounts, appliedInventoryCounts;
    private List<RealtyPlacementData.MaterialRow> appliedPlacementRows;
    private UUID materialsTicket;
    private OrderMark orderMark;
    private record OrderMark(String status, int placed, int blocks) {}
    private RealtyBuild.WaitingOrderItem waitingItem;
    private java.util.Set<Identifier> orderUnstudied=java.util.Set.of();
    private Map<Identifier,Integer> stockShortages=Map.of();
    private record OrderReply(OrderMark mark, boolean changed, RealtyOrderMaterials.Snapshot data,
                              RealtyBuild.WaitingOrderItem waitingItem, Map<Identifier,Integer> stockShortages, java.util.Set<Identifier> unstudied) {}
    private record Summary(String label, String price, Component note) {}
    private List<RealtyPlacementData.MaterialRow> snapshot = List.of();
    private List<RealtyPlacementData.MaterialRow> sorted = List.of();
    private Sort sort;
    private boolean ascending;
    private boolean ru;
    private int panelX, panelY, panelWidth, panelHeight;
    private int tableX, tableY, tableWidth, listTop, listBottom, scroll;
    private ListFrame listFrame;
    private boolean draggingThumb;
    private int thumbGrab;
    private final RealtyMaterialsScroll wheel = new RealtyMaterialsScroll();
    private RealtyPlacementData.MaterialRowKey focusedRow;

    record ListFrame(int x, int y, int width, int height, int tableX, int tableWidth, int listTop,
                     int listBottom, int summaryWidth) {
        static ListFrame of(int panelX, int panelY, int panelWidth, int panelHeight) {
            return of(panelX,panelY,panelWidth,panelHeight,false);
        }

        static ListFrame of(int panelX,int panelY,int panelWidth,int panelHeight,boolean filters) {
            return of(panelX,panelY,panelWidth,panelHeight,filters,false);
        }

        static int waitingStrip(int panelHeight, boolean waiting) {
            int oneRowMinimum = 28 + SUMMARY_HEIGHT + SUMMARY_GAP + HEADER_HEIGHT + 3 + 37 + ROW_HEIGHT;
            return waiting && panelHeight >= oneRowMinimum + WAITING_STRIP ? WAITING_STRIP : 0;
        }

        static ListFrame of(int panelX,int panelY,int panelWidth,int panelHeight,boolean filters,boolean waiting) {
            int x = panelX + PADDING, width = Math.max(1, panelWidth - 2 * PADDING);
            int y = panelY + 28 + SUMMARY_HEIGHT + SUMMARY_GAP + (filters?FILTER_ROW:0);
            int listTop = y + HEADER_HEIGHT + 3 + (filters?0:waitingStrip(panelHeight,waiting));
            int footer = panelY + panelHeight - 28;
            int alignedBottom = footer - PADDING - FRAME_INSET;
            // Keep a full row in the smallest supported window.
            int listBottom = Math.max(listTop, Math.max(alignedBottom, Math.min(listTop + ROW_HEIGHT, footer - 9)));
            return new ListFrame(x, y, width, listBottom + FRAME_INSET - y,
                    x + FRAME_INSET, Math.max(1, width - 2 * FRAME_INSET - GUTTER),
                    listTop, listBottom, width);
        }
    }

    RealtyMaterialsScreen(RealtyPlacementScreen back) {
        super(Component.translatable("crypto_economy.realty.catalog_materials_label"));
        this.back = this.placement = back;
        this.header=back.materialsHeader();
        orderId = null;
        orderName = "";
        restoreListPreferences();
    }

    RealtyMaterialsScreen(RealtyOrdersScreen back, UUID orderId, String name) {
        super(detailText("materials"));
        this.back = back;
        this.header=back.header();
        this.placement = null;
        this.orderId = orderId;
        this.orderName = name;
        restoreListPreferences();
    }

    private void restoreListPreferences() {
        var saved = RealtyListPreferences.local().read(orderView());
        sort = saved.sort();
        ascending = saved.ascending();
        study = saved.study();
    }

    private boolean orderView() { return orderId != null; }

    private static Component detailText(String key) {
        return Component.translatable("crypto_economy.realty.order_detail." + key);
    }

    @Override protected void init() {
        ownedPanelWidgets.begin(children());
        try{
            menuNavigation.cancel();
            ru = minecraft.getLanguageManager().getSelected().startsWith("ru");
            draggingThumb = false;
            panelWidth = Math.max(1, Math.min(610, width - 18));
            panelHeight = Math.max(1, Math.min(428, height - 8));
            panelX = (width - panelWidth) / 2;
            panelY = (height - panelHeight) / 2;
            studyFilters.clear();
            bookmarksButton = bulkButton = null;
            inlineFilters=!orderView()&&panelHeight<174;
            layoutTable();
            boolean actions=!orderView()&&fits();
            var footer=RealtyMaterialHiding.Footer.of(panelX,panelWidth);
            int buttonWidth = actions?footer.backWidth():Math.min(126,Math.max(1,panelWidth-2*PADDING));
            int footerY=panelY+panelHeight-28;
            int backX=actions?footer.backX():panelX+(panelWidth-buttonWidth)/2;
            addRenderableWidget(EconomyStyle.navigationWidget(backX,footerY,buttonWidth,20,
                    Component.literal(local("Назад", "Back")), b -> menuNavigation.request("back",this::backToMaterialsParent),()->menuNavigation.pressed("back")));
            if(actions) {
                int actionWidth=footer.actionWidth();
                bulkButton=addRenderableWidget(EconomyStyle.widget(footer.bulkX(),footerY,actionWidth,20,
                        bulkLabel(actionWidth),b->toggleBulk()));
                Component bookmarkLabel=materialText("bookmark");
                if(font.width(bookmarkLabel)>actionWidth-8)bookmarkLabel=Component.literal("JEI");
                bookmarksButton=addRenderableWidget(EconomyStyle.widget(footer.bookmarkX(),footerY,actionWidth,20,
                        bookmarkLabel,b->bookmarkUnstudied()));
                int tabsY=inlineFilters?panelY+5:tableY-FILTER_ROW;
                int tabsAvailable=Math.min(270,panelWidth-2*PADDING-(inlineFilters?34:0))-2*FOOTER_GAP;
                int i=0;
                for(var filter:Study.values()){
                    int x=panelX+PADDING+tabsAvailable*i/3+i*FOOTER_GAP;
                    int w=tabsAvailable*(i+1)/3-tabsAvailable*i/3;
                    studyFilters.put(filter,addRenderableWidget(EconomyStyle.widget(x,tabsY,w,19,
                            studyLabel(filter),b->setStudy(filter))));
                    i++;
                }
            }
            if (fits()) addHeaderClose();
            if (orderView()) refreshOrder();
            else {
                placement.refreshMaterials();
                syncRows();
                refreshInventory();
            }
            resort();
        }finally{
            ownedPanelWidgets.finish(children(),panelX,panelY,panelWidth,panelHeight);
        }
    }

    private void layoutTable() {
        listFrame = ListFrame.of(panelX, panelY, panelWidth, panelHeight,!orderView()&&fits()&&!inlineFilters,waitingItem!=null);
        tableX = listFrame.tableX();
        tableY = listFrame.y();
        tableWidth = listFrame.tableWidth();
        listTop = listFrame.listTop();
        listBottom = listFrame.listBottom();
    }

    @Override public void tick() {
        menuNavigation.tick();
        if (minecraft == null || minecraft.gui.screen() != this) return;
        if(fits()&&!inlineFilters&&(waitingItem==null||ListFrame.waitingStrip(panelHeight,true)>0))header.refresh(minecraft);
        if (orderView()) {
            if (++orderTicks % 24 == 0) refreshOrder();
        } else {
            syncRows();
            if(++inventoryTicks>=INVENTORY_REFRESH_TICKS){
                inventoryTicks=0;
                refreshInventory();
            }
            updateStudyControls();
        }
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void onClose() {
        menuNavigation.cancel();
        ++orderRevision;
        orderLoading = false;
        if (back instanceof RealtyPlacementScreen) { minecraft.gui.setScreen(back); }
        else if (back instanceof RealtyOrdersScreen orders) orders.returnHome();
    }

    private void backToMaterialsParent() {
        ++orderRevision;
        orderLoading = false;
        minecraft.gui.setScreen(back);
    }

    private void addHeaderClose() {
        var label = detailText("close");
        closeButton = addRenderableWidget(new Button(panelX + panelWidth - EconomyStyle.HEADER_RIGHT - EconomyStyle.HEADER_CLOSE_WIDTH,
                panelY + EconomyStyle.HEADER_TOP, EconomyStyle.HEADER_CLOSE_WIDTH, EconomyStyle.HEADER_HEIGHT,
                label, b -> menuNavigation.requestClose("close",this::onClose), n -> n.get()) {
            private final EconomyStyle.Motion motion = new EconomyStyle.Motion();
            @Override public void onPress(net.minecraft.client.input.InputWithModifiers ceInput){
                if(ceInput instanceof net.minecraft.client.input.MouseButtonEvent){motion.press();super.onPress(ceInput);}else menuNavigation.closeNow("close",RealtyMaterialsScreen.this::onClose);
            }
            @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"widget",getX(),getY(),getWidth(),getHeight())) {
                motion.update(active && isHoveredOrFocused());
                EconomyStyle.headerClose(g, getX(), getY(), getWidth(), getHeight(), active, motion.hover(), menuNavigation.closeDepression("close",motion.depression()));
            
        }}
        });
    }

    private boolean fits() { return width >= MIN_GUI_WIDTH && height >= MIN_GUI_HEIGHT; }

    private void refreshOrder() {
        if (orderLoading || orderRead && !pollOrder || minecraft == null || !fits()) return;
        Minecraft client = minecraft;
        if (!RealtyOrdersRemote.ready(client)) return;
        long revision=++orderRevision;
        orderLoading=true;
        RealtyOrdersRemote.call(this,RealtyOrdersCodec.Op.MATERIALS,orderId,null,materialsTicket,r->{
            if (orderRevision!=revision || client.gui.screen()!=this) return;
            if(!r.ok){orderLoading=false;pollOrder=true;materialsTicket=null;return;}
            materialsTicket=r.ticket;
            var mark=r.mark==null?null:new OrderMark(r.mark.state(),r.mark.placed(),r.mark.blocks());
            var result=new OrderReply(mark,r.changed,r.materials,r.waiting,r.shortages,r.unstudied);
            orderLoading = false;
            orderRead = true;
            orderMark = result.mark();
            stockShortages=result.stockShortages();orderUnstudied=result.unstudied();
            pollOrder = orderMark != null && (RealtyOrderTiming.isBuilding(orderMark.status())
                    || "refund_pending".equals(orderMark.status()));
            if ((waitingItem == null) != (result.waitingItem() == null)) {
                waitingItem = result.waitingItem();
                draggingThumb = false;
                layoutTable();
                scroll = wheel.limit(maxScroll());
            } else waitingItem = result.waitingItem();
            if (result.changed()) applyOrderData(result.data());
        });
    }

    private void applyOrderData(RealtyOrderMaterials.Snapshot data) {
        if (java.util.Objects.equals(orderData, data)) return;
        orderData = data;
        var rows = new ArrayList<RealtyPlacementData.MaterialRow>();
        var indexed = new HashMap<Identifier, RealtyOrderMaterials.Row>();
        BigInteger planned = BigInteger.ZERO, spent = BigInteger.ZERO, remaining = BigInteger.ZERO;
        if (data != null) {
            for (var entry : data.rows()) {
                var block = BuiltInRegistries.BLOCK.getOptional(entry.id()).orElse(null);
                Component name = block == null ? Component.literal(entry.id().toString()) : block.getName();
                ItemStack icon = block == null ? ItemStack.EMPTY : new ItemStack(block == Blocks.WATER ? Items.WATER_BUCKET
                        : block == Blocks.LAVA ? Items.LAVA_BUCKET : block == Blocks.POWDER_SNOW ? Items.POWDER_SNOW_BUCKET
                        : block == Blocks.FIRE || block == Blocks.SOUL_FIRE ? Items.FLINT_AND_STEEL : block.asItem());
                rows.add(new RealtyPlacementData.MaterialRow(entry.id(), name, icon, entry.planned(),
                        entry.placed(), entry.remaining(), entry.spentCents(), false));
                indexed.put(entry.id(), entry);
                planned = planned.add(BigInteger.valueOf(entry.plannedCents()));
                spent = spent.add(BigInteger.valueOf(entry.spentCents()));
                remaining = remaining.add(BigInteger.valueOf(entry.remainingCents()));
            }
        }
        orderPrices = Map.copyOf(indexed);
        totals = data == null ? List.of() : List.of(planned, spent, remaining);
        updateRows(List.copyOf(rows));
    }

    @Override public void removed(){
        menuNavigation.cancel();
        super.removed();
        ++inventoryRevision;++orderRevision;orderLoading=false;
        inventoryLoading=false;
    }

    private void refreshInventory(){
        Minecraft client=minecraft;
        if(inventoryLoading||client==null||client.gui.screen()!=this||!fits())return;
        var server=client.getSingleplayerServer();
        var localPlayer=client.player;
        if(localPlayer==null)return;
        if(RealtyRemoteClient.multiplayer()){
            // Vanilla synchronizes the player's slots. This is display-only, never an input to a purchase.
            var counts=plainInventoryCounts(localPlayer.getInventory());
            if(!counts.equals(inventoryCounts)){inventoryCounts=counts;syncRows();}
            return;
        }
        if(server==null)return;
        UUID owner=localPlayer.getUUID();
        long revision=++inventoryRevision;
        inventoryLoading=true;
        server.execute(()->{
            var player=server.getPlayerList().getPlayer(owner);
            Map<Item,Integer> result=player==null?null:plainInventoryCounts(player.getInventory());
            client.execute(()->{
                if(inventoryRevision!=revision||client.gui.screen()!=this)return;
                inventoryLoading=false;
                if(result==null||client.getSingleplayerServer()!=server||client.player!=localPlayer)return;
                if(!result.equals(inventoryCounts)){
                    inventoryCounts=result;
                    syncRows();
                }
            });
        });
    }

    static Map<Item,Integer> plainInventoryCounts(Inventory inventory){
        var counts=new HashMap<Item,Integer>();
        for(int i=0;i<inventory.getContainerSize();i++){
            var stack=inventory.getItem(i);
            if(RealtyInventoryMaterials.matching(stack,stack.getItem()))
                counts.merge(stack.getItem(),stack.getCount(),Integer::sum);
        }
        return Map.copyOf(counts);
    }

    private void syncRows() {
        var rows=placement.materialRows();
        if(rows==appliedPlacementRows&&inventoryCounts==appliedInventoryCounts)return;
        appliedPlacementRows=rows;
        appliedInventoryCounts=inventoryCounts;
        if(inventoryCounts==null){updateRows(rows);return;}
        var current=new ArrayList<RealtyPlacementData.MaterialRow>(rows.size());
        for(var row:rows)current.add(row.fromInventory()
                ?row.withAvailable(inventoryCounts.getOrDefault(row.icon().getItem(),0)):row);
        updateRows(current);
    }

    private Component studyLabel(Study filter) {
        return Component.literal(switch(filter){
            case ALL->local("Все", "All");
            case LEARNED->local("Изучено", "Studied");
            case UNLEARNED->local("Не изучено", "Unstudied");
        });
    }

    private void setStudy(Study filter) {
        RealtyListPreferences.local().setStudy(filter);
        study=filter;
        focusedRow=null;
        resort();
        setScroll(0);
    }

    private static Component materialText(String key){
        return Component.translatable("crypto_economy.realty.materials."+key);
    }

    static boolean unavailable(RealtyPlacementData.MaterialRow row){
        return RealtyMaterialHiding.unavailable(row.cents(),!row.unstudied().isEmpty());
    }

    private static boolean bulkEligible(RealtyPlacementData.MaterialRow row){
        return RealtyMaterialHiding.bulkEligible(row.cents(),!row.unstudied().isEmpty(),selectableMaterial(row.key()),row.hidden());
    }

    private Component bulkLabel(int width){
        String key=placement.bulkMaterialsHidden()?"bulk_restore":"bulk_hide";
        Component full=materialText(key);
        return font.width(full)<=width-8?full:materialText(key+"_short");
    }

    private void toggleBulk(){
        if(placement==null||(!placement.bulkMaterialsHidden()&&placement.materialsLoading()))return;
        var ids=new java.util.HashSet<Identifier>();
        if(!placement.bulkMaterialsHidden())for(var row:snapshot)
            if(bulkEligible(row))ids.add(row.id());
        bulkLimitNotice=!placement.toggleBulkMaterials(ids);
        if(!bulkLimitNotice)bulkButton.setMessage(bulkLabel(bulkButton.getWidth()));
        syncRows();
        updateStudyControls();
    }

    private void updateStudyControls() {
        if(bulkButton!=null){
            bulkButton.active=placement.bulkMaterialsHidden()||(!placement.materialsLoading()&&hasBulkCandidate);
        }
        for(var entry:studyFilters.entrySet())entry.getValue().active=entry.getKey()!=study;
        if(bookmarksButton!=null)bookmarksButton.active=!bookmarkUnavailable&&RealtyJeiBookmarks.isLoaded()
                &&snapshot.stream().anyMatch(row->!row.hidden()&&!row.unstudied().isEmpty());
    }

    private void bookmarkUnstudied() {
        var items=new java.util.LinkedHashSet<net.minecraft.world.item.Item>();
        for(var row:snapshot)if(!row.hidden())items.addAll(row.unstudied());
        var result=RealtyJeiBookmarks.add(items);
        if(!result.available()) {
            bookmarkUnavailable=true;
            bookmarkNotice=Component.literal(local("Закладки JEI недоступны", "JEI bookmarks unavailable"));
        } else {
            bookmarkNotice=Component.literal(local("Добавлено: ", "Added: ")+result.added()
                    +local(" • Уже в избранном: ", " • Already bookmarked: ")+result.existing()
                    +(result.skipped()==0?"":local(" • Пропущено: ", " • Skipped: ")+result.skipped()));
        }
        updateStudyControls();
    }

    private void updateRows(List<RealtyPlacementData.MaterialRow> current) {
        if (current.equals(snapshot)) return;
        snapshot = List.copyOf(current);
        hasBulkCandidate=!orderView()&&snapshot.stream().anyMatch(RealtyMaterialsScreen::bulkEligible);
        resort();
        if (focusedRow != null && sorted.stream().noneMatch(r -> r.key().equals(focusedRow))) focusedRow = null;
    }

    private void resort() {
        Collator names = Collator.getInstance(Locale.forLanguageTag(minecraft.getLanguageManager().getSelected().replace('_','-')));
        Comparator<RealtyPlacementData.MaterialRow> byName =
                Comparator.comparing(row -> row.name().getString(), names);
        Comparator<RealtyPlacementData.MaterialRow> numeric = switch (sort) {
            case NAME -> byName;
            case TOTAL -> Comparator.comparingInt(RealtyPlacementData.MaterialRow::total);
            case MISSING -> Comparator.comparingInt(RealtyPlacementData.MaterialRow::missing);
            case AVAILABLE -> Comparator.comparingInt(RealtyPlacementData.MaterialRow::available);
            case PRICE -> Comparator.comparing(RealtyPlacementData.MaterialRow::cents,
                    Comparator.nullsLast(ascending ? Comparator.<Long>naturalOrder() : Comparator.<Long>reverseOrder()));
        };
        if (sort != Sort.PRICE && !ascending) numeric = numeric.reversed();
        var rows = new ArrayList<RealtyPlacementData.MaterialRow>();
        for(var row:snapshot){
            if(study==Study.LEARNED&&(!row.studyRequired()||unavailable(row)))continue;
            if(study==Study.UNLEARNED&&!unavailable(row))continue;
            rows.add(row);
        }
        rows.sort(numeric.thenComparing(byName).thenComparing(row -> row.id().toString()));
        sorted = List.copyOf(rows);
        scroll = wheel.limit(maxScroll());
        updateStudyControls();
    }

    private record Column(int left, int width) {
        int right() { return left + width; }
        boolean contains(double x) { return x >= left && x < right(); }
    }

    private Column[] columns() {
        int[] stops = orderView() ? (tableWidth < 300 ? new int[]{0, 30, 43, 56, 71, 100}
                : new int[]{0, 36, 48, 60, 74, 100})
                : tableWidth < 300 ? new int[]{0, 27, 39, 54, 69, 86, 100}
                : new int[]{0, 27, 35, 51, 65, 85, 100};
        var columns = new Column[stops.length - 1];
        for (int i = 0; i < columns.length; i++) {
            int from = tableWidth * stops[i] / 100;
            columns[i] = new Column(tableX + from, tableWidth * stops[i + 1] / 100 - from);
        }
        return columns;
    }

    private String label(Sort field) {
        if (orderView() && field != Sort.NAME) return detailText(switch (field) {
            case TOTAL -> "planned";
            case MISSING -> tableWidth < 280 ? "installed_compact" : "installed";
            case AVAILABLE -> tableWidth < 280 ? "left_compact" : "left";
            case PRICE -> "spent_price";
            default -> throw new IllegalStateException();
        }).getString();
        return switch (field) {
            case NAME -> local("Название", "Name");
            case TOTAL -> local("Всего", "Total");
            case MISSING -> local("Пропущено", "Missing");
            case AVAILABLE -> local("Доступно", "Available");
            case PRICE -> local("Цена", "Price");
        };
    }

    // Background is submitted explicitly before foreground. Never request a second blur.
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float partial) {}

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
        extractBlurredBackground(g);
        var theme = EconomyStyle.theme();
        scroll = wheel.sample(System.nanoTime(), maxScroll());
        // Blur the world before submitting the translucent inset scrim.
        g.fill(0, 0, width, height, 0x66000000);
        EconomyStyle.window(g, panelX, panelY, panelWidth, panelHeight);
        if (!fits()) {
            Component message = Component.translatable("crypto_economy.realty.reduce_scale");
            fit(g, message.getString(), panelX + PADDING, panelWidth - 2 * PADDING,
                    panelY + panelHeight / 2 - font.lineHeight, theme.text(), true);
            super.extractRenderState(g, mx, my, partialTick);
            menuNavigation.rendered();
            return;
        }
        String heading = !orderView() && placement.largeMaterials() ? local("Материалы схемы", "Schematic materials") : orderView() ? detailText("materials").getString() : local("Материалы", "Materials");
        if (orderView() && !orderName.isEmpty()) heading += " \u00b7 " + orderName;
        int reserve = EconomyStyle.HEADER_CLOSE_WIDTH + EconomyStyle.HEADER_RIGHT + 4;
        int waitStrip=ListFrame.waitingStrip(panelHeight,waitingItem!=null);
        List<Component> balanceHint=List.of();
        if(!inlineFilters && (waitingItem==null||waitStrip>0))
            balanceHint=header.draw(g,font,heading,panelX,panelY,panelWidth,mx,my,minecraft);
        int summaryY = panelY + 28;
        var columns = columns();
        // Match Exchange's leverage popup: one continuous rounded surface for the header, rows and rail.
        EconomyStyle.panel(g, listFrame.x(), listFrame.y(), listFrame.width(), listFrame.height(),
                theme.panel(), theme.border());
        g.fill(tableX, listTop - 1, listFrame.x() + listFrame.width() - FRAME_INSET, listTop,
                EconomyStyle.alpha(theme.border(), 150));
        List<Component> tooltip = paintSummary(g, theme, summaryY, mx, my);
        if (tooltip == null && orderView() && mx >= panelX + reserve && mx < panelX + panelWidth - reserve
                && my >= panelY + 9 && my < panelY + 23)
            tooltip = List.of(Component.literal(heading));
        if (waitingItem != null) {
            var badge = waitingBadge();
            int orange = 0xff000000|materialWarningColor();
            EconomyStyle.panel(g,badge.x(),badge.y(),badge.w(),badge.h(),
                    EconomyStyle.mix(theme.inset(),orange,.17f),orange);
            if(badge.w()>44)g.item(new ItemStack(waitingItem.item()),badge.x()+3,badge.y()+1);
            int left=badge.x()+(badge.w()>44?22:4);
            var label=Component.translatable("crypto_economy.realty.order_detail.waiting_badge").getString();
            var name=waitingItem.item().getDefaultInstance().getHoverName().getString()+" ×"+waitingItem.count();
            int statusWidth=Math.min(font.width(label),Math.max(0,badge.w()/3));
            int right=badge.x()+badge.w()-5;
            fit(g,name,left,Math.max(0,right-statusWidth-5-left),badge.y()+5,theme.text(),false);
            fit(g,label,right-statusWidth,statusWidth,badge.y()+5,orange,true);
            if(mx>=badge.x()&&mx<badge.x()+badge.w()&&my>=badge.y()&&my<badge.y()+badge.h())
                tooltip = List.of(Component.literal(heading),Component.literal(label+": "+name),
                        Component.translatable("crypto_economy.realty.order_detail.missing_stock"));
        }
        for (int i = 0; i < Sort.values().length; i++) {
            var field = Sort.values()[i];
            var col = columns[i];
            boolean over = col.contains(mx) && my >= tableY && my < tableY + HEADER_HEIGHT;
            String label = field==Sort.PRICE&&!orderView()?Component.translatable("crypto_economy.realty.materials_scheme_price_short").getString():label(field);
            String suffix = sort == field ? ascending ? " ▲" : " ▼" : "";
            int inset = i == 0 ? LABEL_INSET : 2;
            fit(g, label + suffix, col.left() + inset, col.width() - 2 * inset,
                    tableY + (HEADER_HEIGHT - font.lineHeight) / 2, sort == field || over ? theme.accent() : theme.text(), i != 0);
            if (over&&field==Sort.PRICE&&!orderView()) tooltip = List.of(Component.translatable("crypto_economy.realty.materials_scheme_price"));
            else if (over) tooltip = List.of(Component.literal(label), Component.literal(local("Нажмите для сортировки", "Click to sort")));
        }

        if (listBottom > listTop && tableWidth > 0) {
            int first = Math.max(0, scroll / ROW_HEIGHT);
            int last = Math.min(sorted.size(), first + (listBottom - listTop) / ROW_HEIGHT + 2);
            int pointerRow = rowAt(mx, my);
            g.enableScissor(tableX, listTop, tableX + tableWidth, listBottom);
            try {
                for (int i = first; i < last; i++) {
                    int y = listTop + i * ROW_HEIGHT - scroll;
                    var row = sorted.get(i);
                    drawRow(g, row, columns, y, i == pointerRow, row.key().equals(focusedRow),
                            !orderView() && i == pointerRow && columns[5].contains(mx));
                }
                if (sorted.isEmpty()) {
                    String empty = orderView() ? detailText(orderLoading && orderData == null ? "materials_loading"
                            : orderData == null ? "materials_unavailable" : "materials_empty").getString()
                            : study!=Study.ALL&&!snapshot.isEmpty()?local("Нет материалов в этой категории", "No materials in this category")
                            : local("Нет данных о материалах", "No material data");
                    fit(g, empty, tableX, tableWidth, listTop + 6, theme.text(), true);
                }
            } finally {
                g.disableScissor();
            }
            if (pointerRow >= 0) tooltip = tooltip(sorted.get(pointerRow));
            drawScroll(g, mx, my);
        }
        super.extractRenderState(g, mx, my, partialTick);
        if (tooltip == null && closeButton != null && closeButton.isHoveredOrFocused())
            tooltip = List.of(closeButton.getMessage());
        if(tooltip==null&&bulkButton!=null&&mx>=bulkButton.getX()&&mx<bulkButton.getX()+bulkButton.getWidth()
                &&my>=bulkButton.getY()&&my<bulkButton.getY()+bulkButton.getHeight())
            tooltip=bulkLimitNotice?List.of(materialText("bulk_limit_1"),materialText("bulk_limit_2"))
                    :List.of(materialText(placement.bulkMaterialsHidden()?"bulk_restore_hint_1":"bulk_hide_hint_1"),
                    materialText(placement.bulkMaterialsHidden()?"bulk_restore_hint_2":"bulk_hide_hint_2"));
        if(tooltip==null&&bookmarksButton!=null&&mx>=bookmarksButton.getX()
                &&mx<bookmarksButton.getX()+bookmarksButton.getWidth()&&my>=bookmarksButton.getY()
                &&my<bookmarksButton.getY()+bookmarksButton.getHeight()){
            var hint=Component.literal(local("Сохраняет неизученные материалы в закладки JEI", "Saves unstudied materials to JEI bookmarks"));
            if(!RealtyJeiBookmarks.isLoaded())tooltip=List.of(hint,Component.literal(local("JEI не установлен", "JEI is not installed")));
            else tooltip=bookmarkNotice==null?List.of(hint):List.of(hint,bookmarkNotice);
        }
        if(!balanceHint.isEmpty())tooltip=balanceHint;
        if (tooltip != null) RealtyTooltip.draw(g, font, tooltip, mx, my, width, height);
        menuNavigation.rendered();
    }

    private List<Component> paintSummary(GuiGraphicsExtractor g, EconomyStyle.Palette theme, int y, int mx, int my) {
        List<Summary> summaries;
        if (orderView()) {
            if (totals.isEmpty()) {
                var absent = orderLoading ? "\u2026" : "\u2014";
                summaries = List.of(new Summary(detailText("planned_value").getString(), absent, null),
                        new Summary(detailText("spent_value").getString(), absent, null),
                        new Summary(detailText("left_value").getString(), absent, null));
            } else {
                summaries = List.of(orderSummary("planned_value", 0), orderSummary("spent_value", 1),
                        orderSummary("left_value", 2));
            }
        } else {
            String laborLabel = Component.translatable("crypto_economy.realty.materials_placement_cost").getString();
            String laborValue = placement.materialsLoading() ? "\u2026"
                    : placement.materialsLabor() != null ? price(placement.materialsLabor())
                    : Component.translatable("crypto_economy.realty.unavailable").getString();
            String feeValue = placement.materialsLoading() ? "\u2026" : placement.materialsOrderFee() == null
                    ? "\u2014" : price(placement.materialsOrderFee());
            boolean quotedFee = placement.materialsOrderFee() != null && placement.materialsOrderFee() > 0;
            Component feeNote = Component.translatable("crypto_economy.realty.order_fee_when");
            String feeLabel = quotedFee
                    ? Component.translatable("crypto_economy.realty.order_fee_preview_label").getString()
                    : detailText("order_fee").getString();
            String siteMaterialValue = placement.materialsLoading() ? "\u2026" : placement.siteMaterialsCost()==null
                    ? "\u2014" : price(placement.siteMaterialsCost());
            summaries = List.of(new Summary(Component.translatable("crypto_economy.realty.materials_site_price").getString(),
                            siteMaterialValue, null), new Summary(laborLabel, laborValue,
                            Component.translatable("crypto_economy.realty.materials_placement_cost_hint")),
                    new Summary(feeLabel, feeValue, feeNote));
        }
        int count = summaries.size(), totalW = listFrame.summaryWidth() - (count - 1) * SUMMARY_GAP;
        int textY = y + (SUMMARY_HEIGHT - 2 * font.lineHeight - 2) / 2;
        List<Component> tooltip = null;
        for (int i = 0; i < count; i++) {
            var cell = summaries.get(i);
            int x = listFrame.x() + totalW * i / count + i * SUMMARY_GAP, w = totalW * (i + 1) / count - totalW * i / count;
            EconomyStyle.panel(g, x, y, w, SUMMARY_HEIGHT, theme.inset(), theme.border());
            fit(g, cell.label(), x + LABEL_INSET, w - 2 * LABEL_INSET, textY, theme.text(), true);
            fit(g, cell.price(), x + LABEL_INSET, w - 2 * LABEL_INSET, textY + font.lineHeight + 2, theme.accent(), true);
            if (mx >= x && mx < x + w && my >= y && my < y + SUMMARY_HEIGHT) {
                var exact = Component.literal(cell.label() + ": " + cell.price());
                tooltip = cell.note() == null ? List.of(exact) : List.of(exact, cell.note());
            }
        }
        return tooltip;
    }

    private Summary orderSummary(String key, int index) {
        String value = RealtyCardPrice.exact(totals.get(index));
        return new Summary(detailText(key).getString(), value + " USDT", detailText("costs_hint"));
    }

    private void drawRow(GuiGraphicsExtractor g, RealtyPlacementData.MaterialRow row, Column[] columns, int y,
                         boolean hovered, boolean focused, boolean actionHovered) {
        var theme = EconomyStyle.theme();
        int background = hovered || focused ? EconomyStyle.mix(theme.panel(), theme.accent(), .17f) : theme.panel();
        if (hovered || focused)
            EconomyStyle.panel(g, tableX, y, tableWidth, ROW_HEIGHT - 2, background,
                    focused ? theme.accent() : 0);
        g.fill(tableX + 2, y + ROW_HEIGHT - 1, tableX + tableWidth - 2, y + ROW_HEIGHT,
                EconomyStyle.alpha(theme.border(), theme.light() ? 94 : 110));
        int textColor = row.hidden() ? EconomyStyle.mix(theme.text(), theme.inset(), .38f) : theme.text();
        int baseline = y + (ROW_HEIGHT - 1 - font.lineHeight) / 2;
        Column name = columns[0];
        if(row.part()==RealtyPlacementData.MaterialPart.UNKNOWN){
            // Removed/unsupported block IDs are descriptive only, with no purchasable material or labor.
            int warning=materialWarningColor();
            fit(g,row.name().getString(),name.left()+3,name.width()-6,y+2,warning,false);
            fit(g,local("Недоступный блок","Unavailable block"),name.left()+3,name.width()-6,y+2+font.lineHeight+1,warning,false);
            fit(g,RealtyMaterialsScroll.count(row.total(),ru),columns[1].left()+1,columns[1].width()-2,baseline,warning,true);
            for(int col=2;col<=4;col++)fit(g,"—",columns[col].left()+1,columns[col].width()-2,baseline,warning,true);
            return;
        }
        if (!row.icon().isEmpty() && name.width() >= 26) g.item(row.icon(), name.left() + 3, y + 3);
        int nameStart = name.width() >= 26 ? 22 : 3;
        boolean pendingStudy=orderView()?orderUnstudied.contains(row.id()):!row.unstudied().isEmpty();
        int statusWidth = !pendingStudy&&!orderView()&&row.studyRequired()?8:0;
        String label=row.name().getString();int space=name.width()-nameStart-2-statusWidth;
        // Never shrink just this item's name to near-illegible glyphs: the tooltip retains the complete name.
        if(space>font.width("…")&&space<font.width(label)*.82f)
            label=font.plainSubstrByWidth(label,space-font.width("…"))+"…";
        fit(g,label,name.left()+nameStart,space,pendingStudy?y+2:baseline,textColor,false);
        if(pendingStudy)fit(g,studyLabel(Study.UNLEARNED).getString(),name.left()+nameStart,space,y+2+font.lineHeight+1,materialWarningColor(),false);
        if(statusWidth!=0){
            int x=name.right()-6,dotY=baseline+2;
            int color=row.unstudied().isEmpty()&&!orderUnstudied.contains(row.id())?theme.positive():materialWarningColor();
            g.fill(x,dotY,x+3,dotY+3,0xff000000|color);
        }
        fit(g, RealtyMaterialsScroll.count(row.total(), ru), columns[1].left() + 1, columns[1].width() - 2, baseline, textColor, true);
        fit(g, row.missing()<0?"\u2014":RealtyMaterialsScroll.count(row.missing(), ru), columns[2].left() + 1, columns[2].width() - 2, baseline, textColor, true);
        fit(g, RealtyMaterialsScroll.count(row.available(), ru), columns[3].left() + 1, columns[3].width() - 2, baseline, textColor, true);
        boolean inventoryReady=!orderView()&&row.inventoryReady();
        boolean miningOff=!orderView()&&com.sss.cryptoeconomy.MiningEquipmentTrade.blocked(row.icon());
        boolean freeWater=freeWater(row);
        int amountColor = freeWater?theme.positive():miningOff?materialWarningColor():inventoryReady?theme.positive():
                row.cents() == null ? (orderView() ? theme.negative() : materialWarningColor()) : theme.text();
        if (row.hidden()) amountColor = EconomyStyle.mix(amountColor, theme.inset(), .38f);
        String amountText=freeWater?freeLabel().getString():miningOff?Component.translatable("crypto_economy.realty.materials_not_for_sale").getString()
                :inventoryReady?stockReadyLabel().getString()
                :row.cents()==null?price(null):RealtyMaterialsScroll.price(row.cents(),ru,price(row.cents()));
        fit(g, amountText, columns[4].left() + 1, columns[4].width() - 2, baseline, amountColor, true);
        if (orderView()) return;
        Column action = columns[5];
        int actionWidth = action.width() - 4;
        if (actionWidth > 0) {
            int actionY = y + 2, actionHeight = ROW_HEIGHT - 6;
            int ink = theme.text(), labelY = baseline;
            if (EconomyStyle.currentTheme() == EconomyStyle.Theme.BLUE) {
                ink = GamblingTheme.economySidebarButton(g, action.left() + 2, actionY, actionWidth, actionHeight,
                        false, actionHovered ? 1f : 0f, 0f);
                labelY = actionY + (actionHeight - EconomyStyle.buttonDepth(actionWidth, actionHeight) - font.lineHeight) / 2;
            } else EconomyStyle.panel(g, action.left() + 2, actionY, actionWidth, actionHeight,
                    EconomyStyle.mix(background, theme.accent(), .19f), theme.border());
            fit(g, row.hidden() ? local("Вернуть", "Restore") : local("Скрыть", "Hide"),
                    action.left() + 4, action.width() - 8, labelY, ink, true);
        }
    }

    private List<Component> tooltip(RealtyPlacementData.MaterialRow row) {
        if(row.part()==RealtyPlacementData.MaterialPart.UNKNOWN)return List.of(row.name(),
                Component.literal(label(Sort.TOTAL)+": "+row.total()),
                Component.literal(local("Недоступный блок в этой версии Minecraft. Исключён из строительства и стоимости.",
                        "Unavailable block in this Minecraft version. Excluded from construction and its price."))
                        .withStyle(style->style.withColor(materialWarningColor())));
        if (orderView()) return orderTooltip(row);
        var tip = new ArrayList<Component>(6);
        tip.add(row.name());
        tip.add(Component.literal(label(Sort.TOTAL) + ": " + row.total()));
        tip.add(Component.literal(label(Sort.MISSING) + ": " + (row.missing()<0?"\u2014":Integer.toString(row.missing()))));
        if(row.missing()<0)tip.add(Component.literal(local("Количество взято из схемы; пропуски на участке здесь не подсчитываются.",
                "Counts are from the schematic; missing blocks on the site are not counted in this view.")));
        tip.add(Component.literal(label(Sort.AVAILABLE) + ": " + row.available()));
        if(row.studyRequired())tip.add(studyLabel(row.unstudied().isEmpty()?Study.LEARNED:Study.UNLEARNED)
                .copy().withStyle(style->style.withColor(row.unstudied().isEmpty()?EconomyStyle.theme().positive()&0xffffff:materialWarningColor())));
        boolean miningOff=com.sss.cryptoeconomy.MiningEquipmentTrade.blocked(row.icon());
        var amount = freeWater(row)?freeLabel().withStyle(style->style.withColor(EconomyStyle.theme().positive()&0xffffff)):miningOff?Component.translatable("crypto_economy.realty.materials_not_for_sale")
                :row.inventoryReady()?stockReadyLabel():Component.literal(price(row.cents()));
        if (row.cents() == null) amount.withStyle(style -> style.withColor(row.inventoryReady()
                ? EconomyStyle.theme().positive()&0xffffff : materialWarningColor()));
        tip.add(Component.translatable("crypto_economy.realty.materials_scheme_price").append(": ").append(amount));
        if(miningOff)tip.add(Component.translatable("crypto_economy.shop.mining_disabled")
                .withStyle(style->style.withColor(materialWarningColor())));
        if(row.pairName()!=null){
            tip.add(Component.literal(local("\u0426\u0435\u043d\u0430 \u0437\u0430 1 \u0448\u0442.: ", "Price for one: ") + price(row.unitCents())));
            tip.add(Component.literal(local("\u0412 \u043f\u0430\u0440\u0435: ", "Paired with: ")).append(row.pairName()));
            tip.add(Component.literal(local("\u0413\u043e\u0440\u0448\u043e\u043a \u0438 \u0440\u0430\u0441\u0442\u0435\u043d\u0438\u0435 \u0441\u043a\u0440\u044b\u0432\u0430\u044e\u0442\u0441\u044f \u0438 \u0432\u043e\u0437\u0432\u0440\u0430\u0449\u0430\u044e\u0442\u0441\u044f \u0432\u043c\u0435\u0441\u0442\u0435.", "The pot and plant are hidden and restored together.")));
        }
        if (row.cents() == null && !row.hidden()) {
            int warning = materialWarningColor();
            tip.add(Component.literal(local(
                    "Доступно — сколько у вас в инвентаре.",
                    "Available is how many you carry.")).withStyle(style -> style.withColor(warning)));
            tip.add(Component.translatable("crypto_economy.realty."+(
                    row.fromInventory()?"materials_deposit_hint":"materials_unsupported_inventory"))
                    .withStyle(style->style.withColor(warning)));
            if(row.fromInventory()&&!row.inventoryReady())
                tip.add(Component.translatable("crypto_economy.realty.materials_stock_short")
                        .withStyle(style->style.withColor(warning)));
            tip.add(Component.literal(local(
                    "Скройте этот блок, чтобы продолжить без него.",
                    "Hide this block to continue without it.")).withStyle(style -> style.withColor(warning)));
        }
        long rate = placement.materialLaborRate();
        Long labor = placement.rowPlacementLabor(row);
        if(!row.includesLabor())tip.add(Component.literal(local("\u0423\u043a\u043b\u0430\u0434\u043a\u0430 \u0443\u0447\u0442\u0435\u043d\u0430 \u0432 \u0441\u0442\u0440\u043e\u043a\u0435 \u0433\u043e\u0440\u0448\u043a\u0430.", "Placement labor is listed on the pot row.")));
        else tip.add(Component.literal(local("\u0423\u043a\u043b\u0430\u0434\u043a\u0430", "Placement labor") + ": " + (labor==null?"\u2014":price(labor))
                + (row.hidden() ? "" : " (" + price(rate) + local(" \u0437\u0430 \u0431\u043b\u043e\u043a", " per block") + ")")));
        if (row.hidden()) tip.add(Component.literal(local("Скрыто. Нажмите «Вернуть».", "Hidden. Click Restore.")));
        return tip;
    }

    private boolean freeWater(RealtyPlacementData.MaterialRow row){
        if(!row.icon().is(Items.WATER_BUCKET)||!row.id().equals(BuiltInRegistries.BLOCK.getKey(Blocks.WATER)))return false;
        // A legacy order may not have spent its first cent yet; its original planned price wins.
        if(orderView()){var frozen=orderPrices.get(row.id());return frozen!=null&&frozen.plannedCents()==0;}
        return row.cents()!=null&&row.cents()==0L;
    }
    private static net.minecraft.network.chat.MutableComponent freeLabel(){
        return Component.translatable("crypto_economy.realty.materials_free");
    }

    private static net.minecraft.network.chat.MutableComponent stockReadyLabel(){
        return Component.translatable("crypto_economy.realty.materials_stock_ready");
    }

    private static int materialWarningColor() {
        return EconomyStyle.theme().light() ? 0x914500 : 0xFFB454;
    }

    private List<Component> orderTooltip(RealtyPlacementData.MaterialRow row) {
        var data = orderPrices.get(row.id());
        if (data == null) return List.of(row.name());
        var lines=new ArrayList<Component>(7);java.util.Collections.addAll(lines,row.name(), tooltipValue("planned", data.planned()),
                tooltipValue("installed", data.placed()), tooltipValue("left", data.remaining()),
                tooltipValue("planned_value", price(data.plannedCents())), tooltipValue("spent_value", price(data.spentCents())),
                tooltipValue("left_value", price(data.remainingCents())));
        if(orderUnstudied.contains(row.id()))lines.add(studyLabel(Study.UNLEARNED));
        Integer shortage=stockShortages.get(row.id());
        if(shortage!=null)lines.add(tooltipValue("stock_shortage",shortage));
        return List.copyOf(lines);
    }

    private static Component tooltipValue(String key, Object value) {
        return detailText(key).copy().append(": ").append(String.valueOf(value));
    }

    private String price(Long cents) {
        if (cents == null) return local("Без цены", "No price");
        return RealtyCardPrice.exact(cents) + " USDT";
    }

    private void fit(GuiGraphicsExtractor g, String value, int x, int w, int y, int color, boolean center) {
        if (w <= 1 || value.isEmpty()) return;
        int measured = font.width(value);
        int start = center ? x + w / 2 : x;
        if (measured <= w) {
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font, value, center ? start - measured / 2 : start, y, color, false);
            return;
        }
        float scale = w / (float) measured;
        if (scale >= .62f) {
            g.pose().pushMatrix();
            try {
                g.pose().translate((float)(start),(float)(y + (font.lineHeight * (1f - scale)) / 2f));
                g.pose().scale((float)(scale),(float)(scale));
                com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font, value, center ? -measured / 2 : 0, 0, color, false);
            } finally {
                g.pose().popMatrix();
            }
        } else {
            String end = "…";
            if (w < font.width(end)) return;
            String cut = font.plainSubstrByWidth(value, w - font.width(end)) + end;
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font, cut, center ? start - font.width(cut) / 2 : start, y, color, false);
        }
    }

    private int rowAt(double x, double y) {
        if (x < tableX || x >= tableX + tableWidth || y < listTop || y >= listBottom) return -1;
        int offset = (int) (y - listTop) + scroll;
        int index = offset / ROW_HEIGHT;
        return index < sorted.size() && offset % ROW_HEIGHT < ROW_HEIGHT - 2 ? index : -1;
    }

    private int maxScroll() {
        return Math.max(0, sorted.size() * ROW_HEIGHT - Math.max(0, listBottom - listTop));
    }

    private void setScroll(int pos) { scroll = wheel.jump(pos, maxScroll()); }

    private int thumbHeight() {
        int view = listBottom - listTop;
        return Math.min(view, Math.max(12, Math.round(view * (view / (float) (sorted.size() * ROW_HEIGHT)))));
    }

    private int thumbTop() {
        int travel = Math.max(0, listBottom - listTop - thumbHeight());
        return listTop + Math.round(travel * (scroll / (float) maxScroll()));
    }

    private int scrollTrackX() { return tableX + tableWidth + SCROLL_GAP; }

    private void drawScroll(GuiGraphicsExtractor g, int mx, int my) {
        if (maxScroll() <= 0) return;
        int x = scrollTrackX(), thumb = thumbTop(), height = thumbHeight();
        boolean over = mx >= x + 1 && mx < x + RealtyScrollbar.WIDTH - 1 && my >= thumb && my < thumb + height;
        RealtyScrollbar.draw(g, EconomyStyle.theme(), x, listTop, listBottom - listTop, thumb, height,
                draggingThumb || over);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double delta) {
        if(menuNavigation.pressed("close"))return true;
        if (!fits()) return super.mouseScrolled(x, y, horizontal, delta);
        if (x < tableX || x >= tableX + tableWidth + GUTTER || y < listTop || y >= listBottom) {
            return super.mouseScrolled(x, y, horizontal, delta);
        }
        if (delta != 0 && !draggingThumb) wheel.move(-delta * 2 * ROW_HEIGHT, System.nanoTime(), maxScroll());
        return true;
    }

    private record WaitingBadge(int x,int y,int w,int h) {}

    private WaitingBadge waitingBadge(){
        if(ListFrame.waitingStrip(panelHeight,true)>0)
            return new WaitingBadge(tableX,tableY+HEADER_HEIGHT+2,tableWidth,18);
        int reserve=EconomyStyle.HEADER_CLOSE_WIDTH+EconomyStyle.HEADER_RIGHT+4;
        return new WaitingBadge(panelX+reserve,panelY+6,Math.max(0,panelWidth-2*reserve),18);
    }

    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent ceInput, boolean ceDouble) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(menuNavigation.pressed("close"))return true;
        if (!fits()) return super.mouseClicked(ceInput,ceDouble);
        if (button != 0) return super.mouseClicked(ceInput,ceDouble);
        if(waitingItem!=null&&orderId!=null&&minecraft!=null){
            var badge=waitingBadge();
            if(x>=badge.x()&&x<badge.x()+badge.w()&&y>=badge.y()&&y<badge.y()+badge.h()){
                minecraft.gui.setScreen(new RealtyMissingMaterialsScreen(this,orderId));
                return true;
            }
        }
        var cols = columns();
        if (y >= tableY && y < tableY + HEADER_HEIGHT) {
            for (int i = 0; i < Sort.values().length; i++) {
                if (!cols[i].contains(x)) continue;
                Sort next = Sort.values()[i];
                ascending = sort == next ? !ascending : next == Sort.NAME;
                sort = next;
                RealtyListPreferences.local().setSort(orderView(), sort, ascending);
                resort();
                return true;
            }
        }
        if (maxScroll() > 0 && x >= scrollTrackX() && x < scrollTrackX() + RealtyScrollbar.WIDTH
                && y >= listTop && y < listBottom) {
            int top = thumbTop(), h = thumbHeight();
            thumbGrab = y >= top && y < top + h ? (int) (y - top) : h / 2;
            draggingThumb = true;
            dragThumb(y);
            return true;
        }
        int index = rowAt(x, y);
        if (index >= 0) {
            if(!selectableMaterial(sorted.get(index).key()))return true;
            setFocused(null);
            focusedRow = sorted.get(index).key();
            if (!orderView() && cols[5].contains(x)) changeVisibility(focusedRow);
            return true;
        }
        return super.mouseClicked(ceInput,ceDouble);
    }

    private void dragThumb(double y) {
        int travel = listBottom - listTop - thumbHeight();
        if (travel > 0) setScroll((int) Math.round(maxScroll() * (y - listTop - thumbGrab) / travel));
    }

    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent ceInput, double dx, double dy) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(menuNavigation.pressed("close"))return true;
        if (draggingThumb && button == 0) { dragThumb(y); return true; }
        return super.mouseDragged(ceInput,dx,dy);
    }

    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent ceInput) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button())==0&&menuNavigation.releaseClose(closeButton!=null&&closeButton.isMouseOver(ceInput.x(),ceInput.y())))return true;
        if (draggingThumb && button == 0) { draggingThumb = false; return true; }
        return super.mouseReleased(ceInput);
    }

    static boolean selectableMaterial(RealtyPlacementData.MaterialRowKey key){return key!=null&&key.part()!=RealtyPlacementData.MaterialPart.UNKNOWN;}

    private void changeVisibility(RealtyPlacementData.MaterialRowKey key) {
        if(!selectableMaterial(key))return;
        bulkLimitNotice=!placement.toggleMaterial(key.block());
        syncRows();
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent ceInput) {int key=ceInput.key(),scan=ceInput.keycode(),modifiers=ceInput.modifiers();
        if((key==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE||(com.sss.cryptoeconomy.client.MenuCloseKeys.inventory(minecraft,ceInput)&&!com.sss.cryptoeconomy.client.MenuCloseKeys.textFocused(this)))){
            if(com.sss.cryptoeconomy.client.MenuCloseKeys.accept(key)){if(fits()&&closeButton!=null&&closeButton.visible&&closeButton.active)menuNavigation.closeNow("close",this::onClose);else if(!fits())onClose();}
            return true;
        }
        if(menuNavigation.pressed("close"))return true;
        if (!fits()) return super.keyPressed(ceInput);
        if(!inlineFilters&&(waitingItem==null||ListFrame.waitingStrip(panelHeight,true)>0)
                &&header.copyHovered(minecraft,ceInput))return true;
        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_UP || key == com.mojang.blaze3d.platform.InputConstants.KEY_DOWN || key == com.mojang.blaze3d.platform.InputConstants.KEY_PAGEUP
                || key == com.mojang.blaze3d.platform.InputConstants.KEY_PAGEDOWN || key == com.mojang.blaze3d.platform.InputConstants.KEY_HOME || key == com.mojang.blaze3d.platform.InputConstants.KEY_END) {
            if (sorted.isEmpty()) return true;
            int current = -1;
            for (int i = 0; i < sorted.size(); i++) if (sorted.get(i).key().equals(focusedRow)) { current = i; break; }
            int page = Math.max(1, (listBottom - listTop) / ROW_HEIGHT);
            int next = switch (key) {
                case com.mojang.blaze3d.platform.InputConstants.KEY_UP -> current - 1;
                case com.mojang.blaze3d.platform.InputConstants.KEY_DOWN -> current + 1;
                case com.mojang.blaze3d.platform.InputConstants.KEY_PAGEUP -> current - page;
                case com.mojang.blaze3d.platform.InputConstants.KEY_PAGEDOWN -> current + page;
                case com.mojang.blaze3d.platform.InputConstants.KEY_HOME -> 0;
                default -> sorted.size() - 1;
            };
            next = Math.max(0, Math.min(sorted.size() - 1, next));
            int step=(key==com.mojang.blaze3d.platform.InputConstants.KEY_UP||key==com.mojang.blaze3d.platform.InputConstants.KEY_PAGEUP||key==com.mojang.blaze3d.platform.InputConstants.KEY_END)?-1:1;
            int scanIndex=next;
            while(scanIndex>=0&&scanIndex<sorted.size()&&!selectableMaterial(sorted.get(scanIndex).key()))scanIndex+=step;
            if(scanIndex<0||scanIndex>=sorted.size()){
                scanIndex=next-step;while(scanIndex>=0&&scanIndex<sorted.size()&&!selectableMaterial(sorted.get(scanIndex).key()))scanIndex-=step;
            }
            if(scanIndex<0||scanIndex>=sorted.size())return true;
            next=scanIndex;
            setFocused(null);
            focusedRow = sorted.get(next).key();
            int y = next * ROW_HEIGHT;
            setScroll(scroll); // Direct keyboard navigation cancels pending wheel motion.
            if (y < scroll) setScroll(y);
            else if (y + ROW_HEIGHT > scroll + listBottom - listTop) setScroll(y + ROW_HEIGHT - (listBottom - listTop));
            return true;
        }
        if (!orderView() && (key == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN || key == com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER || key == com.mojang.blaze3d.platform.InputConstants.KEY_SPACE)
                && focusedRow != null && getFocused() == null) {
            changeVisibility(focusedRow);
            return true;
        }
        return super.keyPressed(ceInput);
    }

    private String local(String russian, String english) { return net.minecraft.locale.Language.getInstance().getOrDefault("crypto_economy.realty.localized."+Integer.toUnsignedString((russian+"|"+english).hashCode(),16),ru ? russian : english); }
}
