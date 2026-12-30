package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.client.OwnedPanelWidgets;

import com.sss.cryptoeconomy.ShopDialogGeometry.Rect;
import com.sss.cryptoeconomy.client.EconomyEditBox;
import com.sss.cryptoeconomy.client.EconomyStyle;
import com.sss.cryptoeconomy.client.HoverPressPulse;
import com.sss.cryptoeconomy.client.MenuNavigationPress;
import com.sss.cryptoeconomy.client.MenuCloseKeys;
import com.sss.gambling.GamblingTheme;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.minecraft.util.Util;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.fml.ModList;
import net.minecraft.core.registries.BuiltInRegistries;

/** The catalogue occupies square tiles; only the quantity overlay can confirm a purchase. */
final class LaptopShopScreen extends AbstractContainerScreen<LaptopMenu> implements com.sss.cryptoeconomy.client.UiEditBridge.Page, com.sss.cryptoeconomy.client.ShopIconResolution, OwnedPanelWidgets.Owner {
    private final OwnedPanelWidgets ownedPanelWidgets=new OwnedPanelWidgets();
    @Override public OwnedPanelWidgets ownedPanelWidgets(){return ownedPanelWidgets;}

    private static final int PAD=LaptopLayoutGrid.PAD, TARGET_ROWS=LaptopShopTileGrid.TARGET_ROWS, MIN_TILE=16, MAX_COLUMNS=LaptopShopTileGrid.MAX_COLUMNS;
    private static final int[] PRESETS={1,8,16,32,64};
    private static final ShopDialogGeometry DIALOG=new ShopDialogGeometry(PRESETS.length,GamblingTheme.MINES_SLIDER_HEIGHT);
    private static final int MAX_VISIBLE=MAX_COLUMNS*(TARGET_ROWS+1);
    private static final String[] TILE_CONTROLS=new String[MAX_VISIBLE];
    private static final BigDecimal COMPACT_PRICE=BigDecimal.valueOf(1_000_000);
    static{for(int i=0;i<MAX_VISIBLE;i++)TILE_CONTROLS[i]="tile"+i;}
    private final Inventory inventory;
    private final MenuNavigationPress menuNavigation=new MenuNavigationPress(this::currentBackContext,()->com.sss.cryptoeconomy.client.GuiInput.held(0));
    private long nextBackAt;
    private final GamblingTheme.UsdtBadge balanceBadge=GamblingTheme.UsdtBadge.shopGambling();
    private final HashMap<String,EconomyStyle.Motion> motionByControl=new HashMap<>();
    private final HashMap<String,HoverPressPulse> heldControls=new HashMap<>();
    private EditBox search;
    private enum HistoryTab { ALL, PURCHASES, SALES }
    private static final HistoryTab[] HISTORY_TABS=HistoryTab.values();
    private boolean historyOpen;
    private final ShopHistoryKeys historyKeys=new ShopHistoryKeys();
    private HistoryTab selectedHistoryTab=HistoryTab.ALL;
    private ShopHistory.Result historyRowsSource;
    private List<ShopHistory.Row> historyAllRows=List.of();
    private int historyOffset;
    private final SmoothScrollPosition historyPosition=new SmoothScrollPosition();
    private boolean historyDragging;
    private double historyGrab;
    private final java.util.IdentityHashMap<ShopHistory.Row,HistoryRowView> historyViews=new java.util.IdentityHashMap<>();
    private record HistoryRowView(ItemStack stack,Component name,Component quantity,Component money,Component date){}


    private Button closeButton, studyFilterButton;
    private Tooltip closeTooltip, studyFilterTooltip;
    private boolean studiedOnly;
    private static final int TOOLBAR_GAP=LaptopLayoutGrid.GAP, TOOLBAR_COMPACT_GAP=2, TOOLBAR_MIN_SEARCH=28;
    private String query="";
    private List<LaptopCatalog.Offer> offersSeen;
    private boolean miningEnabledSeen;
    private List<Entry> all=List.of(),matches=List.of();
    private TilePrice[] tilePrices=new TilePrice[0];
    private Rect[] tileBoxes=new Rect[0];
    private final float[] tileLift=new float[MAX_VISIBLE];
    private final boolean[] tileLearned=new boolean[MAX_VISIBLE];
    private final ShopStudyLock[] tileLocks=new ShopStudyLock[MAX_VISIBLE];
    private final int[] tilePriceInk=new int[MAX_VISIBLE];
    private int scrollRow,columns=1,rows=1,tile=28,sort=2,keyboardTile=-1,quantity=1;
    private long learnedSeen=-1;
    private final SmoothScrollPosition gridPosition=new SmoothScrollPosition(), categoryPosition=new SmoothScrollPosition();
    private int panelX,panelY,panelWidth,panelHeight;
    private int gridGap=6;
    private List<Category> categories=List.of();
    private CreativeModeTab selectedCategory;
    private String preferredCategory;
    private int categoryOffset;
    private double categoryGrab, categoryMarker=-1;
    private double categoryMarkerFrom;
    private long categoryMarkerAt;
    private int categoryMarkerTarget=-1;
    private static final int CATEGORY_BUTTON_GAP=LaptopLayoutGrid.GAP;
    private static final long CATEGORY_MARKER_MS=155;
    private long categoryHoverSince,categorySelectionSince;
    private int hoveredCategory=-1,marqueeSelectedCategory=-1;
    private static final int INVENTORY_JOINED_PAD=3, JOINED_FRAME_GAP=LaptopLayoutGrid.PAD, SCROLLBAR_WIDTH=LaptopShopTileGrid.SCROLLBAR_WIDTH, SCROLLBAR_GAP=2;
    private boolean draggingCategories,categoryDrawer;
    private record Category(CreativeModeTab tab,Component name,ItemStack icon,java.util.Set<Item> items){}
    private Entry detail;
    private LaptopMenu.StudyQuote studyQuote,dismissedDepositQuote;
    private ShopDialogFocus dialogFocus=ShopDialogFocus.NONE;
    private boolean dragging,draggingScroll,drewSellAction;
    private double scrollGrab;
    private static final long BULK_CLICK_MS=450;
    private int bulkCandidate=-1;
    private long bulkStarted;
    private ItemStack bulkSample=ItemStack.EMPTY;
    private boolean bulkRelease;
    private long studyRequested=Long.MIN_VALUE;
    private final ShopSaleFeedback saleFeedback=new ShopSaleFeedback();

    private record Entry(int serverId,LaptopCatalog.Offer offer,ShopSearch.Fields fields,BigInteger unitCents){
        BigInteger cardCents(){return unitCents.signum()>0?unitCents:offer.cents();}
        int cardUnits(){return unitCents.signum()>0?1:offer.stack().getCount();}
    }
    private record TilePrice(FormattedCharSequence text,int width){}

    LaptopShopScreen(LaptopMenu menu,Inventory inventory,Component title){
        super(menu,inventory,title,LaptopMenu.INVENTORY_WIDTH,LaptopMenu.INVENTORY_HEIGHT);
        this.inventory=inventory;
        var view=ShopViewPreferences.live().read();
        sort=view.sort();
        studiedOnly=view.studiedOnly();
        preferredCategory=view.category();
    }

    public String layoutPreviewPage(){return historyOpen?"history":detail!=null?"detail":categoryDrawer?"category":"catalog";}
    public boolean canPreviewLayout(){return !historyOpen&&!dragging&&!draggingScroll&&!draggingCategories&&!bulkRelease&&!backInputBlocked();}
    private static String categoryKey(CreativeModeTab tab){
        if(tab==null)return "";
        var key=net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
        return key==null?"":key.toString();
    }

    private void saveCatalogueView(){
        ShopViewPreferences.live().save(new ShopViewPreferences.View(sort,studiedOnly,preferredCategory),
                ()->UnifiedConfig.clientSpec().save());
    }

    @Override protected void init(){
        ownedPanelWidgets.begin(children());
        try{
            menuNavigation.cancel();
            int edgeX=height<202?3:Math.min(12,Math.max(3,width/24));
            int edgeY=Math.min(10,Math.max(3,(height-240)/16+3));
            panelWidth=Math.max(1,Math.min(566,width-2*edgeX));
            panelHeight=Math.max(1,Math.min(430,height-2*edgeY));
            panelX=(width-panelWidth)/2;
            panelY=(height-panelHeight)/2;
            super.init();
            // Vanilla uses these as the fixed coordinates of the real inventory Slots.
            // Our themed shop panel uses the independent and responsive panel rectangle.
            leftPos=(width-imageWidth)/2;
            // Measure joined-pane padding from the decorative border, not the vanilla slot area.
            int inventoryBottomGap=compactCategoryRail()?(height<202?3:7):
                    JOINED_FRAME_GAP+INVENTORY_JOINED_PAD+ShopInventoryFrame.BOTTOM-LaptopMenu.INVENTORY_HEIGHT;
            topPos=ShopInventoryFrame.inventoryTop(panelY+panelHeight,inventoryBottomGap);
            search=null;
            closeButton=null;
            studyFilterButton=null;
            tilePrices=new TilePrice[all.size()];
            if(!catalogueVisible())return;
            layoutGrid();
            Rect input=searchBox();
            search=new EconomyEditBox(font,input.x(),input.y(),input.w(),input.h(),translate("search"));
            search.setHint(translate("search"));
            search.setMaxLength(120);
            search.setValue(query);
            search.setResponder(value->{query=value;scrollRow=0;keyboardTile=-1;refilter();});
            addRenderableWidget(search);
            Rect filter=studyFilterBox();
            studyFilterButton=addRenderableWidget(new Button(filter.x(),filter.y(),filter.w(),filter.h(),studyFilterAction(),
                    button->{if(!hasDialog())toggleStudyFilter();},narration->narration.get()){
                private final EconomyStyle.Motion motion=new EconomyStyle.Motion();
                @Override public void onPress(net.minecraft.client.input.InputWithModifiers ceInput) {
                    motion.press();
                    super.onPress(ceInput);
                }
                @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float partial){
            try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"widget",getX(),getY(),getWidth(),getHeight())) {
                    motion.update(active&&isHoveredOrFocused());
                    float press=active?motion.depression():0;
                    GamblingTheme.economyButton(g,getX(),getY(),getWidth(),getHeight(),true,studiedOnly,
                            active?motion.hover():0,press,0);
                    var origin=ShopLockRaster.filterOrigin(getX(),getY(),getWidth(),getHeight(),
                            EconomyStyle.buttonDepth(getWidth(),getHeight()),
                            GamblingTheme.economyButtonOffset(getWidth(),getHeight(),true,press));
                    boolean light=EconomyStyle.theme().light();
                    g.pose().pushMatrix();
                    try {
                        // Preserve fractional travel in the rounded raised theme; flat themes already round their face.
                        g.pose().translate((float)(origin.x()),(float)(origin.y()));
                        drawShopLock(g,0,0,ShopLockRaster.filterSpans(studiedOnly),studyLockInk(light,studiedOnly),light);
                    } finally {g.pose().popMatrix();}
            
            }}
            });
            studyFilterTooltip=Tooltip.create(studyFilterAction());
            studyFilterButton.setTooltip(studyFilterTooltip);
            Rect close=closeBox();
            Component backLabel=Component.translatable("gui.back");
            closeButton=addRenderableWidget(new Button(close.x(),close.y(),close.w(),close.h(),backLabel,
                    button->{},narration->narration.get()){
                private final EconomyStyle.Motion motion=new EconomyStyle.Motion();
                @Override public void onPress(net.minecraft.client.input.InputWithModifiers ceInput) {
                    queueClose(false,ceInput instanceof net.minecraft.client.input.MouseButtonEvent);
                }
                @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float partial){
            try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"widget",getX(),getY(),getWidth(),getHeight())) {
                    motion.update(active&&isHoveredOrFocused());
                    EconomyStyle.headerClose(g,getX(),getY(),getWidth(),getHeight(),menu.getCarried().isEmpty(),
                            active?motion.hover():0,active?(menuNavigation.closeDepression("back",0f)):0);
            
            }}
            });
            closeTooltip=Tooltip.create(backLabel);
            closeButton.setTooltip(closeTooltip);
        }finally{
            ownedPanelWidgets.finish(children(),outerLeft(),panelY,right()-outerLeft(),panelHeight);
        }
    }

    private void layoutGrid(){
        int firstVisible=scrollRow*columns;
        var pane=shopPane();
        var grid=LaptopShopTileGrid.fit(pane.x(),pane.y(),pane.right(),gridBottom(),gridPadding(),minimumTile());
        if(grid.tile()!=tile)java.util.Arrays.fill(tilePrices,null);
        tile=grid.tile();columns=grid.columns();rows=grid.rows();gridGap=grid.gap();
        tileBoxes=new Rect[rows==0?0:columns*(rows+1)];
        for(int i=0;i<tileBoxes.length;i++)tileBoxes[i]=new Rect(grid.tileX(i),grid.tileY(i),tile,tile);
        scrollRow=Math.min(maxScroll(),firstVisible/columns);
        gridPosition.snap(scrollRow);
        keyboardTile=-1;
        draggingScroll=false;
        categoryOffset=Math.min(categoryOffset,maxCategoryOffset());
        categoryPosition.snap(categoryOffset);
        hoveredCategory=marqueeSelectedCategory=-1;
        draggingCategories=false;
        alignSearchWidget();
    }

    private boolean canOpenHistory(){
        return !hasDialog()&&!backInputBlocked()&&!dragging&&!draggingScroll&&!draggingCategories
                &&!bulkRelease&&menu.getCarried().isEmpty();
    }

    private void openHistory(){
        blurSearch();setFocused(null);clearBulkGesture();
        historyOpen=true;selectedHistoryTab=HistoryTab.ALL;resetHistoryScroll();
        menu.requestShopHistory();playShopClick();
    }

    private void closeHistory(){historyOpen=false;resetHistoryScroll();setFocused(null);}

    private Rect historyTab(HistoryTab tab){
        int tabWidth=Math.max(1,(panelWidth-2*PAD-2*TOOLBAR_GAP)/3);
        int left=panelX+(panelWidth-3*tabWidth-2*TOOLBAR_GAP)/2;
        return new Rect(left+tab.ordinal()*(tabWidth+TOOLBAR_GAP),searchTop(),
                tabWidth,EconomyStyle.HEADER_HEIGHT);
    }

    private Rect historyList(){
        int top=historyTab(HistoryTab.ALL).y()+historyTab(HistoryTab.ALL).h()+PAD+(historyPartial()?font.lineHeight+4:0);
        return new Rect(panelX+PAD,top,Math.max(1,panelWidth-2*PAD),Math.max(1,bottom()-PAD-top));
    }

    private boolean historyPartial(){return menu.shopHistory()!=null&&menu.shopHistory().partial();}

    private List<ShopHistory.Row> historyRows(){
        var data=menu.shopHistory();
        if(data==null)return List.of();
        if(historyRowsSource!=data){
            historyRowsSource=data;historyViews.clear();
            historyAllRows=com.sss.cryptoexchange.client.ShopHistoryWalletStyle.allRows(data);
        }
        return switch(selectedHistoryTab){case PURCHASES->data.purchases();case SALES->data.sales();case ALL->historyAllRows;};
    }

    private ShopHistoryViewport historyViewport(){return ShopHistoryViewport.fit(historyList(),historyRows().size());}
    private int historyVisible(){return historyViewport().visible();}
    private int historyMaxOffset(){return historyViewport().maximum();}
    private void resetHistoryScroll(){historyOffset=0;historyPosition.snap(0);historyDragging=false;}
    private void historyScroll(int amount){
        historyDragging=false;
        historyOffset=Math.max(0,Math.min(historyMaxOffset(),historyOffset+amount));
    }
    private Rect historyThumb(ShopHistoryViewport view,int total){
        return scrollbarThumb(view.track(),view.visible(),total,historyPosition.position(),view.maximum());
    }
    private void dragHistoryScroll(double y){
        var view=historyViewport();
        if(view.maximum()<=0)return;
        var thumb=historyThumb(view,historyRows().size());
        int travel=view.track().h()-thumb.h();
        if(travel<=0)return;
        double ratio=(y-view.track().y()-historyGrab)/travel;
        double target=Math.max(0,Math.min(1,ratio))*view.maximum();
        historyOffset=(int)Math.round(target);
        historyPosition.drag(target,view.maximum(),System.nanoTime());
    }

    private void historyClick(double x,double y){
        if(closeBox().has(x,y)){queueClose(true,true);return;}
        for(HistoryTab tab:HISTORY_TABS)if(historyTab(tab).has(x,y)){
            if(tab!=selectedHistoryTab){selectedHistoryTab=tab;resetHistoryScroll();playShopClick();}
            else if(menu.shopHistoryReceived()){resetHistoryScroll();menu.requestShopHistory();}
            return;
        }
        if(menu.shopHistoryReceived()&&menu.shopHistory()==null&&historyList().has(x,y)){
            menu.requestShopHistory();return;
        }
        var view=historyViewport();
        if(view.maximum()>0&&view.track().has(x,y)){
            var thumb=historyThumb(view,historyRows().size());
            historyGrab=thumb.has(x,y)?y-thumb.y():thumb.h()*.5;
            historyDragging=true;
            dragHistoryScroll(y);
        }
    }

    private void historyKey(ShopHistoryKeys.Action action){
        switch(action){
            case CLOSE -> queueClose(true,false);
            case DOWN -> historyScroll(1);
            case UP -> historyScroll(-1);
            case PAGE_UP -> historyScroll(-Math.max(1,historyVisible()));
            case PAGE_DOWN -> historyScroll(Math.max(1,historyVisible()));
            case LEFT,RIGHT -> {selectedHistoryTab=HISTORY_TABS[Math.floorMod(selectedHistoryTab.ordinal()+
                    (action==ShopHistoryKeys.Action.RIGHT?1:-1),HISTORY_TABS.length)];resetHistoryScroll();playShopClick();}
            default -> { }
        }
    }

    private static ItemStack historyItem(ShopHistory.Row row){
        var key=net.minecraft.resources.Identifier.tryParse(row.item());
        if(key==null||!BuiltInRegistries.ITEM.containsKey(key))return ItemStack.EMPTY;
        var item=BuiltInRegistries.ITEM.getValue(key);
        return item==null?ItemStack.EMPTY:new ItemStack(item);
    }

    private static String historyDate(long millis){
        return java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
                .withZone(java.time.ZoneId.systemDefault()).format(java.time.Instant.ofEpochMilli(millis));
    }

    private HistoryRowView historyView(ShopHistory.Row row){
        return historyViews.computeIfAbsent(row,value->{
            ItemStack stack=historyItem(value);
            Component name=stack.isEmpty()?Component.literal(value.item()):stack.getHoverName();
            return new HistoryRowView(stack,name,Component.literal("×"+value.quantity()),
                    Component.literal((value.purchase()?"-":"+")+dollars(value.cents())),
                    Component.literal(historyDate(value.time())));
        });
    }

    private void renderHistory(GuiGraphicsExtractor g,int x,int y,float partial){
        var theme=EconomyStyle.theme();
        EconomyStyle.worldBackdrop(g,width,height);
        EconomyStyle.window(g,panelX,panelY,panelWidth,panelHeight);
        Rect close=closeBox();
        // Reuse the catalogue's native close widget, including its animated glyph,
        // press/hover treatment, tooltip and exact registered rectangle.
        if(closeButton!=null){
            closeButton.active=menu.getCarried().isEmpty();
            closeButton.setTooltip(closeTooltip);
            closeButton.extractRenderState(g,x,y,partial);
        }else EconomyStyle.headerClose(g,close.x(),close.y(),close.w(),close.h(),true,close.has(x,y)?1:0,menuNavigation.closeDepression("back",0));
        fit(g,translate("history"),panelX+PAD,close.x()-PAD,headerY(),theme.text(),0);
        button(g,"historyAll",historyTab(HistoryTab.ALL),translate("category_all"),x,y,selectedHistoryTab==HistoryTab.ALL,true);
        button(g,"historyPurchase",historyTab(HistoryTab.PURCHASES),translate("history_purchases"),x,y,selectedHistoryTab==HistoryTab.PURCHASES,true);
        button(g,"historySale",historyTab(HistoryTab.SALES),translate("history_sales"),x,y,selectedHistoryTab==HistoryTab.SALES,true);
        Rect list=historyList();
        if(historyPartial()){
            Component warning=translate("history_partial");
            Rect notice=new Rect(list.x(),list.y()-font.lineHeight-4,list.w(),font.lineHeight+4);
            fit(g,warning,notice.x()+2,notice.right()-2,notice.y()+1,theme.muted(),1);
            if(notice.has(x,y))g.setTooltipForNextFrame(font,warning,x,y);
        }
        EconomyStyle.panel(g,list.x(),list.y(),list.w(),list.h(),theme.panel(),theme.border());
        List<ShopHistory.Row> rows=historyRows();
        var view=ShopHistoryViewport.fit(list,rows.size());
        if(rows.isEmpty()||view.visible()==0){
            String key=!menu.shopHistoryReceived()?"loading":menu.shopHistory()==null?"history_retry":rows.isEmpty()?"history_empty":"grow_window";
            fit(g,translate(key),list.x()+4,list.right()-4,list.y()+4,theme.muted(),1);
            return;
        }
        historyOffset=Math.max(0,Math.min(historyOffset,view.maximum()));
        long now=System.nanoTime();
        if(historyDragging)historyPosition.drag(historyPosition.position(),view.maximum(),now);
        else historyPosition.update(historyOffset,view.maximum(),now);
        int first=historyPosition.first(),shift=historyPosition.displacement(ShopHistoryViewport.STEP);
        int count=view.shown(first,shift,rows.size());
        Rect body=view.body();
        ShopHistory.Row hoveredHistory=null;
        String hoveredHistoryName=null;
        g.enableScissor(body.x(),body.y(),body.right(),body.y()+body.h());
        try{
            for(int i=0;i<count;i++){
                var row=rows.get(first+i);
                Rect box=view.row(i,shift);
                int top=box.y(),right=box.right();
                boolean pointed=!historyDragging&&view.hovered(i,shift,x,y);
                com.sss.cryptoexchange.client.ShopHistoryWalletStyle.row(g,box.x(),box.y(),box.w(),box.h(),
                        ((first+i)&1)==1,pointed);
                var presentation=historyView(row);
                if(!presentation.stack().isEmpty())renderIcon(g,presentation.stack(),box.x()+4,top+4,16);
                int text=box.x()+23;
                int split=text+Math.max(0,(right-text)/2);
                fit(g,presentation.name(),text,split-3,top+2,theme.text(),0);
                fit(g,presentation.money(),split,right-4,top+2,row.purchase()?theme.negative():theme.positive(),2);
                fit(g,presentation.quantity(),text,split-3,top+13,theme.muted(),0);
                fit(g,presentation.date(),split,right-4,top+13,theme.muted(),2);
                if(pointed){hoveredHistory=row;hoveredHistoryName=presentation.name().getString();}
            }
        }finally{g.disableScissor();}
        if(view.maximum()>0){
            Rect thumb=historyThumb(view,rows.size());
            drawScrollbar(g,theme,view.track(),thumb,historyDragging||thumb.has(x,y));
        }
        if(hoveredHistory!=null)com.sss.cryptoexchange.client.ShopHistoryWalletStyle.tooltip(font,g,x,y,width,height,
                panelX,panelY,panelWidth,panelHeight,hoveredHistory.time(),hoveredHistory.purchase(),
                hoveredHistoryName,hoveredHistory.quantity(),hoveredHistory.cents());
    }

    /** Categories arrive asynchronously; the actual EditBox and its click rectangle must agree. */
    private void alignSearchWidget(){
        if(search==null)return;
        Rect input=searchBox();
        if(search.getX()!=input.x())search.setX(input.x());
        if(search.getY()!=input.y())search.setY(input.y());
        if(search.getWidth()!=input.w())search.setWidth(input.w());
        if(search.getHeight()!=input.h())search.setHeight(input.h());
    }

    private static Component translate(String key,Object... values){
        return Component.translatable("crypto_economy.shop."+key,values);
    }

    private static String dollars(BigInteger cents){
        return ShopPriceDisplay.dollars(new BigDecimal(cents,2));
    }

    private static Supplier<String> once(Supplier<String> make){
        return new Supplier<>(){
            private String value;
            @Override public String get(){if(value==null)value=make.get();return value;}
        };
    }

    private void updateOffers(){
        if(!menu.offersReady()||offersSeen==menu.offers())return;
        offersSeen=menu.offers();
        miningEnabledSeen=menu.miningEquipmentEnabled();
        var out=new ArrayList<Entry>(offersSeen.size());
        for(int id=0;id<offersSeen.size();id++){
            var offer=offersSeen.get(id);
            ItemStack stack=offer.stack();
            var key=BuiltInRegistries.ITEM.getKey(stack.getItem());
            String namespace=key==null?"":key.getNamespace();
            String modName=switch(namespace){
                case com.sss.cryptoexchange.CryptoExchange.RESOURCE_ID, com.sss.cryptoexchange.CryptoExchange.LEGACY_ID -> "Crypto Economy: Exchange";
                case com.sss.gambling.GamblingApp.RESOURCE_ID, com.sss.gambling.GamblingApp.LEGACY_ID -> "Crypto Economy: Games";
                default -> ModList.get().getModContainerById(namespace)
                        .map(container->container.getModInfo().getDisplayName()).orElse(namespace);
            };
            Supplier<String> tags=once(()->ShopSearch.normalize(stack.typeHolder().tags()
                    .map(tag->tag.location().toString()).collect(Collectors.joining("\n"))));
            Supplier<String> tooltip=once(()->{
                try{
                    return ShopSearch.normalize(stack.getTooltipLines(net.minecraft.world.item.Item.TooltipContext.of(minecraft==null?null:minecraft.level),minecraft==null?null:minecraft.player,
                            TooltipFlag.Default.NORMAL).stream().map(Component::getString).collect(Collectors.joining("\n")));
                }catch(RuntimeException malformedModTooltip){return "";}
            });
            out.add(new Entry(id,offer,new ShopSearch.Fields(ShopSearch.normalize(stack.getHoverName().getString()),
                    ShopSearch.normalize(namespace+"\n"+modName),key==null?"":key.toString(),tags,tooltip),menu.quickPurchasePrice(id)));
        }
        all=List.copyOf(out);
        tilePrices=new TilePrice[all.size()];
        rebuildCategories();
        layoutGrid();
        learnedSeen=menu.learnedRevision();
        refilter();
    }

    // Never renumber entries when a module is disabled. A pending click must not
    // select the replacement tile in a grid the player has not yet seen rendered.
    private boolean miningVisibilityChanged(){
        return offersSeen!=null&&miningEnabledSeen!=menu.miningEquipmentEnabled();
    }

    private void refreshMiningVisibility(){
        if(!miningVisibilityChanged())return;
        miningEnabledSeen=menu.miningEquipmentEnabled();
        clearBulkGesture();
        draggingScroll=draggingCategories=false;
        rebuildCategories();
        refilter();
        layoutGrid();
    }

    private void refreshLearnedOrder(){
        long learned=menu.learnedRevision();
        if(!menu.offersReady()||learnedSeen==learned)return;
        int focused=keyboardTile>=0&&keyboardTile<shown()?entry(keyboardTile).serverId():-1;
        learnedSeen=learned;
        refilter();
        keyboardTile=-1;
        if(focused>=0)for(int i=0;i<shown();i++){
            if(entry(i).serverId()==focused){keyboardTile=i;break;}
        }
    }

    private void rebuildCategories(){
        var priced=new HashSet<Item>();
        for(var entry:all)if(!menu.offerBlocked(entry.serverId())&&entry.offer().cents().signum()>0)
            priced.add(entry.offer().stack().getItem());
        var tabs=new ArrayList<Category>();
        tabs.add(new Category(null,translate("category_all"),new ItemStack(Items.COMPASS),java.util.Set.of()));
        var connection=minecraft==null?null:minecraft.getConnection();
        if(connection!=null&&!priced.isEmpty())try{
            CreativeModeTabs.tryRebuildTabContents(connection.enabledFeatures(),
                    minecraft.player!=null&&minecraft.player.canUseGameMasterBlocks(),connection.registryAccess());
            for(var tab:CreativeModeTabs.tabs()){
                if(tab.getType()!=CreativeModeTab.Type.CATEGORY)continue;
                var items=new HashSet<Item>();
                for(var stack:tab.getDisplayItems())if(priced.contains(stack.getItem()))items.add(stack.getItem());
                if(!items.isEmpty()){
                    var icon=tab.getIconItem();
                    if(MiningEquipmentTrade.blocked(icon,miningEnabledSeen))icon=new ItemStack(Items.COMPASS);
                    tabs.add(new Category(tab,tab.getDisplayName(),icon,java.util.Set.copyOf(items)));
                }
            }
        }catch(RuntimeException invalidCreativeTab){
            com.mojang.logging.LogUtils.getLogger().warn("Could not read all creative shop categories",invalidCreativeTab);
        }
        categories=List.copyOf(tabs);
        categoryMarker=-1;
        categoryMarkerTarget=-1;
        // Only resolve against the active server's actual tabs. A missing mod does not erase the preference.
        selectedCategory=null;
        if(!preferredCategory.isEmpty())for(int i=1;i<categories.size();i++){
            var tab=categories.get(i).tab();
            if(preferredCategory.equals(categoryKey(tab))){
                selectedCategory=tab;
                if(i<categoryOffset)categoryOffset=i;
                else if(i>=categoryOffset+categorySlots())categoryOffset=Math.max(0,i-categorySlots()+1);
                break;
            }
        }
    }

    private void refilter(){
        var category=categories.stream().filter(tab->tab.tab()==selectedCategory).findFirst().orElse(null);
        var filter=ShopSearch.parse(query);
        Collator localized=Collator.getInstance(languageLocale());
        localized.setStrength(Collator.PRIMARY);
        Comparator<Entry> name=(a,b)->localized.compare(a.fields().name(),b.fields().name());
        Comparator<Entry> cost=Comparator.comparing(Entry::cardCents);
        Comparator<Entry> order=switch(sort){
            case 1->cost.thenComparing(name);
            case 2->cost.reversed().thenComparing(name);
            default->name;
        };
        Comparator<Entry> learnedFirst=Comparator.comparingInt(entry->menu.isStudied(entry.serverId())?0:1);
        matches=all.stream().filter(entry->!menu.offerBlocked(entry.serverId()))
                .filter(entry->category==null||category.tab()==null||category.items().contains(entry.offer().stack().getItem()))
                .filter(entry->!studiedOnly||menu.isStudied(entry.serverId()))
                .filter(entry->filter.test(entry.fields()))
                .sorted(learnedFirst.thenComparing(order).thenComparingInt(Entry::serverId)).toList();
        scrollRow=Math.min(scrollRow,maxScroll());
        gridPosition.snap(scrollRow);
    }

    private java.util.Locale languageLocale(){
        if(minecraft==null)return java.util.Locale.ROOT;
        return java.util.Locale.forLanguageTag(minecraft.getLanguageManager().getSelected().replace('_','-'));
    }

    private int totalRows(){return (matches.size()+columns-1)/columns;}
    private int maxScroll(){return Math.max(0,totalRows()-rows);}
    private int firstVisible(){return gridPosition.first()*columns;}
    private int gridShift(){return gridPosition.displacement(tile+gridGap);}
    private Rect tileBox(int i){
        var b=tileBoxes[i];
        return new Rect(b.x(),b.y()-gridShift(),b.w(),b.h());
    }
    private boolean catalogueVisible(){return panelWidth>=105&&panelHeight>=95;}
    private int shown(){return catalogueVisible()&&rows>0?Math.max(0,Math.min(columns*(rows+(gridShift()>gridGap?1:0)),matches.size()-firstVisible())):0;}
    private Entry entry(int local){return matches.get(firstVisible()+local);}
    private int right(){return panelX+panelWidth;}
    private int bottom(){return panelY+panelHeight;}
    private int densityPad(){return Math.max(0,Math.min(10,(panelHeight-250)/12));}
    private int headerY(){return closeBox().y()+5;}
    private int searchTop(){
        Rect close=closeBox();
        return close.y()+close.h()+5+Math.min(3,densityPad()/2);
    }
    private int minimumTile(){return height<202?14:MIN_TILE;}
    private int searchBottom(){return searchTop()+EconomyStyle.HEADER_HEIGHT;}
    private int gridFreeSpace(){return gridBottom()-searchBottom()-minimumTile();}
    private int gridPadding(){return LaptopShopTileGrid.padding(gridFreeSpace());}
    private int gridPaneTop(){return LaptopLayoutGrid.after(searchBottom(),LaptopShopTileGrid.topGap(gridFreeSpace()));}
    private int gridTop(){return gridPaneTop()+gridPadding();}
    private Rect shopPane(){
        int left=joinedCategoryRail()?categoryArea().right()+JOINED_FRAME_GAP:panelX;
        int edge=right()-(joinedCategoryRail()?JOINED_FRAME_GAP:0);
        int top=gridPaneTop();
        return new Rect(left,top,Math.max(0,edge-left),Math.max(0,bottom()-JOINED_FRAME_GAP-top));
    }
    private boolean sideFooter(){return height<202&&panelWidth>=300;}
    private int footerTop(){return topPos-(sideFooter()?14:25+Math.min(3,densityPad()/3));}
    private int saleFeedbackY(){return Math.min(depositBox().y()-8,footerTop()-7);}
    private int gridBottom(){return Math.min(footerTop()-(sideFooter()?1:4),saleFeedbackY()-1);}
    private int inventoryFrameTop(){return topPos+ShopInventoryFrame.TOP;}

    private int toolbarGap(){return panelWidth<180?TOOLBAR_COMPACT_GAP:TOOLBAR_GAP;}
    private Rect historyBox(){
        if(joinedCategoryRail()){
            Rect all=categoryBox(0);
            return new Rect(all.x(),searchTop(),all.w(),EconomyStyle.HEADER_HEIGHT);
        }
        // The narrow drawer layout has no external left rail. Reserve space in the toolbar,
        // keeping a usable search field and the existing sort and close controls.
        int max=Math.max(1,closeBox().x()-(panelX+PAD)-3*toolbarGap()-TOOLBAR_MIN_SEARCH-18);
        int desired=categoryWidth()-(categoryOverflow()?SCROLLBAR_WIDTH+SCROLLBAR_GAP:0);
        return new Rect(panelX+PAD,searchTop(),Math.min(Math.max(32,desired),max),EconomyStyle.HEADER_HEIGHT);
    }
    private int toolbarLeft(){return joinedCategoryRail()?shopPane().x():historyBox().right()+toolbarGap();}
    private LaptopShopToolbar toolbar(){return LaptopShopToolbar.fit(toolbarLeft(),closeBox().x(),panelWidth,toolbarGap(),TOOLBAR_MIN_SEARCH);}
    private Rect searchBox(){
        var t=toolbar();
        return new Rect(t.searchX(),searchTop(),t.searchWidth(),EconomyStyle.HEADER_HEIGHT);
    }
    private Rect sortBox(){
        var t=toolbar();
        return new Rect(t.sortX(),searchTop(),t.sortWidth(),EconomyStyle.HEADER_HEIGHT);
    }
    private Rect studyFilterBox(){
        Rect close=closeBox();
        return new Rect(close.x(),searchTop(),close.w(),close.h());
    }
    private Rect closeBox(){
        return new Rect(right()-EconomyStyle.HEADER_RIGHT-EconomyStyle.HEADER_CLOSE_WIDTH,
                panelY+EconomyStyle.HEADER_TOP,EconomyStyle.HEADER_CLOSE_WIDTH,EconomyStyle.HEADER_HEIGHT);
    }
    private int gridLeft(){return shopPane().x()+gridPadding();}
    private int gridWidth(){return Math.max(0,shopPane().right()-gridPadding()-LaptopShopTileGrid.SCROLL_LANE-gridLeft());}
    private boolean hasScrollbar(){return rows>0&&maxScroll()>0;}
    private Rect scrollTrack(){
        return new Rect(shopPane().right()-gridPadding()-SCROLLBAR_WIDTH,gridTop(),SCROLLBAR_WIDTH,Math.max(1,rows*tile+(rows-1)*gridGap));
    }
    private Rect scrollThumb(){
        return scrollbarThumb(scrollTrack(),rows,totalRows(),gridPosition.position(),maxScroll());
    }
    private int categoryMinStep(){return height<202?18:20;}
    private int categoryRoom(){
        return Math.max(0,(compactCategoryRail()?gridBottom():bottom()-JOINED_FRAME_GAP-gridPadding())-gridTop());
    }
    private int categoryStep(){
        int base=categoryMinStep();
        if(compactCategoryRail()||categories.isEmpty())return base;
        int fitted=Math.max(1,Math.min(categories.size(),categoryRoom()/base));
        return Math.max(base,Math.min(32,categoryRoom()/fitted));
    }
    private boolean compactCategoryRail(){return panelX<68;}
    private boolean categoryRailVisible(){return !compactCategoryRail()||categoryDrawer;}
    private int categoryX(){return compactCategoryRail()?panelX+PAD:panelX-categoryWidth()-6;}
    private Rect categoryToggle(){return new Rect(panelX+PAD,headerY()-3,16,15);}
    private int categoryWidth(){
        if(categories.isEmpty()||panelWidth<105||categoryRoom()<categoryMinStep())return 0;
        return compactCategoryRail()?Math.min(126,panelWidth-2*PAD):Math.min(126,panelX-24);
    }
    private boolean joinedCategoryRail(){return catalogueVisible()&&!compactCategoryRail()&&categoryWidth()>0;}
    private int outerLeft(){return joinedCategoryRail()?categoryArea().x()-JOINED_FRAME_GAP:panelX;}
    private int categoryCapacity(){return categoryWidth()==0?0:categoryRoom()/categoryStep();}
    private boolean categoryOverflow(){return categoryCapacity()>0&&categories.size()>categoryCapacity();}
    private int categorySlots(){return categoryCapacity();}
    private int maxCategoryOffset(){return Math.max(0,categories.size()-categorySlots());}
    private int visibleCategories(){
        return Math.max(0,Math.min(categorySlots()+(categoryShift()>CATEGORY_BUTTON_GAP?1:0),categories.size()-categoryPosition.first()));
    }
    private int categoryShift(){return categoryPosition.displacement(categoryStep());}
    private int categoryViewportBottom(){return gridTop()+Math.min(categorySlots(),categories.size())*categoryStep()-CATEGORY_BUTTON_GAP;}
    private boolean categoryHit(int row,double x,double y){
        return y>=gridTop()&&y<categoryViewportBottom()&&categoryBox(row).has(x,y);
    }
    private Rect categoryBox(int row){return new Rect(categoryX(),gridTop()+row*categoryStep()-categoryShift(),categoryWidth()-(categoryOverflow()?SCROLLBAR_WIDTH+SCROLLBAR_GAP:0),categoryStep()-CATEGORY_BUTTON_GAP);}
    private Rect categoryArea(){
        int contentHeight=compactCategoryRail()?Math.max(0,categoryViewportBottom()-gridTop()):categoryRoom();
        int pad=gridPadding();
        return new Rect(categoryX()-pad,gridPaneTop(),categoryWidth()+2*pad,contentHeight+2*pad);
    }
    private Rect categoryTrack(){return new Rect(categoryX()+categoryWidth()-SCROLLBAR_WIDTH,gridTop(),SCROLLBAR_WIDTH,categorySlots()*categoryStep()-CATEGORY_BUTTON_GAP);}
    private Rect categoryThumb(){
        return scrollbarThumb(categoryTrack(),categorySlots(),categories.size(),categoryPosition.position(),maxCategoryOffset());
    }
    private static Rect scrollbarThumb(Rect track,int visible,int total,double selected,int max){
        int height=Math.min(track.h(),Math.max(7,(int)Math.round(track.h()*visible/(double)Math.max(1,total))));
        int offset=(int)Math.round((track.h()-height)*(selected/(double)Math.max(1,max)));
        return new Rect(track.x()+1,track.y()+offset,track.w()-2,height);
    }
    private static void drawScrollbar(GuiGraphicsExtractor g,EconomyStyle.Palette theme,Rect track,Rect thumb,boolean active){
        com.sss.cryptoeconomy.client.EconomyScrollbar.draw(g,theme,
                track.x(),track.y(),track.w(),track.h(),thumb.y(),thumb.h(),active);
    }
    private void dragCategoryScroll(double mouseY){
        Rect track=categoryTrack();
        int travel=Math.max(1,track.h()-categoryThumb().h());
        double fraction=Math.max(0,Math.min(1,(mouseY-track.y()-categoryGrab)/travel));
        setCategoryOffset((int)Math.round(fraction*maxCategoryOffset()));
        categoryPosition.snap(categoryOffset);
    }
    private void scrollCategories(int amount){setCategoryOffset(categoryOffset+amount);}
    private void setCategoryOffset(int next){
        next=Math.max(0,Math.min(maxCategoryOffset(),next));
        if(next!=categoryOffset)hoveredCategory=-1;
        categoryOffset=next;
    }
    private void drawCategories(GuiGraphicsExtractor g,int mx,int my){
        if(categoryWidth()==0)return;
        if(compactCategoryRail()){
            drawCategoryToggle(g,mx,my);
            if(!categoryDrawer){hoveredCategory=-1;return;}
        }
        var theme=EconomyStyle.theme();
        Rect area=categoryArea();
        if(compactCategoryRail())
            EconomyStyle.panel(g,area.x(),area.y(),area.w(),area.h(),theme.window(),theme.border());
        long now=Util.getMillis();
        int hover=-1,target=0;
        for(int i=0;i<categories.size();i++)if(categories.get(i).tab()==selectedCategory){target=i;break;}
        if(!hasDialog()){
            for(int i=0;i<visibleCategories();i++)if(categoryHit(i,mx,my)){hover=categoryPosition.first()+i;break;}
        }
        if(hover!=hoveredCategory){hoveredCategory=hover;categoryHoverSince=now;}
        if(target!=marqueeSelectedCategory){marqueeSelectedCategory=target;categorySelectionSince=now;}
        g.enableScissor(categoryX(),gridTop(),categoryX()+categoryWidth(),categoryViewportBottom());
        try{
        for(int i=0;i<visibleCategories();i++){
            int index=categoryPosition.first()+i;
            var category=categories.get(index);
            var b=categoryBox(i);
            String key="category"+index; try(var layoutPart=com.sss.cryptoeconomy.client.UiEditBridge.namedWidget(g,"shop.control/"+key,b.x(),b.y(),b.w(),b.h(),b.w()<44)){
            int color=paintCategoryButton(g,key,b,mx,my,category.tab()==selectedCategory);
            g.pose().pushMatrix();
            try{
                g.pose().translate((float)(0),(float)(Math.round(controlOffset(key,b,true))));
                boolean labeled=b.w()>=44;
                int face=b.h()-EconomyStyle.buttonDepth(b.w(),b.h());
                renderIcon(g,category.icon(),b.x()+(labeled?7:Math.max(5,(b.w()-11)/2)),b.y()+Math.max(0,(face-11)/2),11);
                long elapsed=index==target?now-categorySelectionSince:index==hover?now-categoryHoverSince:0;
                if(labeled)drawCategoryLabel(g,category.name(),b,face,color,elapsed);
            }finally{g.pose().popMatrix();}}
        }
        }finally{g.disableScissor();}
        if(categorySlots()==0)return;
        if(categoryMarker<0){
            categoryMarker=categoryMarkerFrom=target;
            categoryMarkerTarget=target;
            categoryMarkerAt=now;
        }else if(target!=categoryMarkerTarget){
            categoryMarkerFrom=categoryMarker;
            categoryMarkerAt=now;
            categoryMarkerTarget=target;
        }
        double slide=GamblingTheme.ease((now-categoryMarkerAt)/(double)CATEGORY_MARKER_MS);
        categoryMarker=categoryMarkerFrom+(categoryMarkerTarget-categoryMarkerFrom)*slide;
        float markerY=(float)(gridTop()+(categoryMarker-categoryPosition.first())*categoryStep()-categoryShift());
        if(visibleCategories()>0){
            Rect first=categoryBox(0);
            g.enableScissor(first.x()-1,gridTop(),first.right(),categoryViewportBottom());
            try{GamblingTheme.economyNavigationMarker(g,first.x(),markerY,first.h());}
            finally{g.disableScissor();}
        }
        if(categoryOverflow()){
            Rect track=categoryTrack(),thumb=categoryThumb();
            drawScrollbar(g,theme,track,thumb,draggingCategories||thumb.has(mx,my));
        }
    }

    private void drawCategoryLabel(GuiGraphicsExtractor g,Component name,Rect button,int face,int color,long elapsed){
        int left=button.x()+21,right=button.right()-4;
        if(right<=left)return;
        int y=button.y()+Math.max(0,(face-font.lineHeight)/2);
        var text=name.getVisualOrderText();
        int excess=font.width(text)-(right-left);
        if(excess<=0){com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,text,left,y,color,false);return;}
        long pause=950, travel=Math.max(400,excess*40L);
        long phase=Math.floorMod(elapsed,2*(pause+travel));
        double p=phase<pause?0:phase<pause+travel?(phase-pause)/(double)travel:
                 phase<2*pause+travel?1:1-(phase-2*pause-travel)/(double)travel;
        p=p*p*(3-2*p);
        g.enableScissor(left,button.y(),right,button.y()+button.h());
        g.pose().pushMatrix();
        try{
            g.pose().translate((float)(-Math.round(excess*p)),(float)(0));
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,text,left,y,color,false);
        }finally{
            g.pose().popMatrix();
            g.disableScissor();
        }
    }

    private Rect depositBox(){
        return new Rect(leftPos+LaptopMenu.SALE_SLOT_X-1,topPos+LaptopMenu.SALE_SLOT_Y-1,18,18);
    }
    private Rect depositActionBox(){
        Rect slot=depositBox();
        int x=slot.right()+4;
        int available=Math.max(1,right()-PAD-x);
        int reserveAuto=Math.min(18,Math.max(1,(available-4)/2));
        return new Rect(x,slot.y()+1,Math.min(69,Math.max(1,available-reserveAuto-4)),16);
    }

    private Rect depositAutoBox(){
        Rect action=depositActionBox();
        int x=action.right()+4;
        return new Rect(x,action.y(),Math.min(18,Math.max(1,right()-PAD-x)),action.h());
    }
    private int tileAt(double mouseX,double mouseY){
        int count=shown();
        if(count==0)return -1;
        Rect first=tileBoxes[0];
        if(mouseY<gridTop()||mouseY>=scrollTrack().y()+scrollTrack().h())return -1;
        double dx=mouseX-first.x(),dy=mouseY-first.y()+gridShift();
        if(dx<0||dy<0)return -1;
        int step=tile+gridGap;
        int col=(int)(dx/step),row=(int)(dy/step);
        if(col>=columns||row>rows)return -1;
        int i=row*columns+col;
        return i<count&&tileBox(i).has(mouseX,mouseY)?i:-1;
    }

    private Rect detailBox(){
        return DIALOG.detailBox(width,height,headerY(),inventoryFrameTop(),isStudyDialog());
    }

    private BigInteger cost(Entry entry,int amount){
        return entry.offer().cents().multiply(BigInteger.valueOf(amount));
    }
    private boolean affordable(Entry entry,int amount){
        return menu.balance().compareTo(cost(entry,amount))>=0;
    }
    private boolean fits(Entry entry,int amount){
        var stack=entry.offer().stack();
        return LaptopMenu.inventoryCapacity(inventory,stack)>=stack.getCount()*amount;
    }
    private boolean available(Entry entry,int amount){
        return !menu.offerBlocked(entry.serverId())&&menu.isStudied(entry.serverId())&&affordable(entry,amount)&&fits(entry,amount);
    }

    private boolean studyPending(){
        return studyRequested!=Long.MIN_VALUE&&System.nanoTime()-studyRequested<1_000_000_000L;
    }

    private boolean canActOnDeposit(){
        return !menu.deposited().isEmpty()&&menu.getCarried().isEmpty()
                &&(menu.depositStudied()?menu.depositUnitPrice().signum()>0:menu.quoteDepositStudy()!=null);
    }

    private boolean hasDialog(){return detail!=null||studyQuote!=null;}

    private boolean isStudyDialog(){
        return studyQuote!=null||detail!=null&&!menu.isStudied(detail.serverId());
    }

    private boolean cashOnlyStudy(LaptopMenu.StudyQuote quote){
        int id=quote!=null?quote.offerId():detail!=null?detail.serverId():-1;
        return id>=0&&menu.isCashStudyOffer(id);
    }

    private void closeDialog(){
        if(studyQuote!=null&&studyQuote.deposit())dismissedDepositQuote=studyQuote;
        detail=null;
        studyQuote=null;
        dialogFocus=ShopDialogFocus.NONE;
        dragging=false;
        studyRequested=Long.MIN_VALUE;
    }

    private static boolean sameStudyQuote(LaptopMenu.StudyQuote a,LaptopMenu.StudyQuote b){
        return java.util.Objects.equals(a,b);
    }

    private void startDepositStudy(LaptopMenu.StudyQuote quote){
        if(quote==null||!quote.deposit())return;
        detail=null;
        studyQuote=quote;
        dialogFocus=ShopDialogFocus.NONE;
        studyRequested=Long.MIN_VALUE;
        dragging=false;
        draggingScroll=false;
        draggingCategories=false;
        blurSearch();
    }

    private void updateStudyDialog(){
        if(detail!=null&&menu.offerBlocked(detail.serverId())||studyQuote!=null&&menu.offerBlocked(studyQuote.offerId())){
            closeDialog();
            quickNotice("mining_disabled");
        }
        if(studyQuote!=null&&!studyQuote.deposit()&&menu.isStudied(studyQuote.offerId()))closeDialog();
        LaptopMenu.StudyQuote prompt=menu.takeAutoStudyPrompt();
        if(prompt==null&&dismissedDepositQuote==null&&(studyQuote==null||!studyQuote.deposit()))return;
        LaptopMenu.StudyQuote current=menu.quoteDepositStudy();
        if(!sameStudyQuote(dismissedDepositQuote,current))dismissedDepositQuote=null;
        if(studyQuote!=null&&studyQuote.deposit()&&!sameStudyQuote(studyQuote,current))closeDialog();
        if(prompt!=null&&menu.isAutoDeposit()&&!hasDialog()&&sameStudyQuote(prompt,current)
                &&!sameStudyQuote(prompt,dismissedDepositQuote))startDepositStudy(prompt);
    }

    private void focusSearch(){
        setFocused(search);
        search.setFocused(true);
    }

    private void blurSearch(){
        if(search==null)return;
        search.setFocused(false);
        if(getFocused()==search)setFocused(null);
    }

    private void open(Entry item){
        if(menu.offerBlocked(item.serverId())){quickNotice("mining_disabled");return;}
        detail=item;
        dialogFocus=ShopDialogFocus.NONE;
        studyQuote=menu.isStudied(item.serverId())?null:menu.quoteStudy(item.serverId());
        quantity=1;
        studyRequested=Long.MIN_VALUE;
        blurSearch();
    }
    private void activateCard(Entry item){
        if(menu.offerBlocked(item.serverId())){quickNotice("mining_disabled");return;}
        if(!menu.isStudied(item.serverId())||net.minecraft.client.Minecraft.getInstance().hasControlDown()){
            open(item);
            return;
        }
        int offer=item.serverId();
        if(net.minecraft.client.Minecraft.getInstance().hasShiftDown()){
            buyAffordableStack(item);
            return;
        }
        BigInteger cents=menu.quickPurchasePrice(offer);
        if(cents.signum()<=0){
            quickNotice(item.offer().cents().signum()>0?"quick_stack_or_bundle":"quick_bundle");
        }else if(menu.canQuickPurchase(offer,false)){
            menu.requestQuickPurchase(offer,false);
        }else{
            quickNotice(menu.balance().compareTo(cents)<0?"insufficient":"no_space");
        }
    }

    private void buyAffordableStack(Entry entry){
        var offer=entry.offer();
        ItemStack stack=offer.stack();
        BigInteger minimum=ShopPurchasePreview.quickLotPrice(offer.cents(),stack.getCount());
        switch(ShopPurchasePreview.tone(true,menu.balance(),minimum)){
            case UNKNOWN->{quickNotice("quick_bundle");return;}
            case UNAFFORDABLE->{quickNotice("insufficient");return;}
            case AFFORDABLE->{}
        }
        int id=entry.serverId();
        if(menu.canQuickPurchase(id,true))menu.requestQuickPurchase(id,true);
        else quickNotice("no_space");
    }

    private void quickNotice(String key){
        if(minecraft!=null&&minecraft.player!=null)
            minecraft.player.sendOverlayMessage(translate(key));
    }

    private boolean currentBackContext(){
        return minecraft!=null&&minecraft.gui.screen()==this&&minecraft.gameMode!=null&&minecraft.player!=null
                &&minecraft.player.containerMenu==menu&&!com.sss.cryptoeconomy.client.UiEditBridge.previewing(this);
    }

    private boolean backWaiting(){return Util.getMillis()<nextBackAt;}
    private boolean backInputBlocked(){return menuNavigation.pending()||backWaiting();}

    private void queueClose(boolean sound,boolean pointer){
        if(hasDialog()||!menu.getCarried().isEmpty()||backWaiting())return;
        boolean wasHistory=historyOpen;
        java.util.function.BooleanSupplier valid=()->historyOpen==wasHistory&&!hasDialog()&&menu.getCarried().isEmpty()&&!backWaiting();
        Runnable action=wasHistory?this::closeHistory:this::back;
        if(!pointer)menuNavigation.cancel();
        boolean accepted=pointer?menuNavigation.requestClose("back",valid,action):menuNavigation.closeNow("back",valid,action);
        if(accepted&&sound)playShopClick();
    }

    private void back(){
        menuNavigation.cancel();
        clearBulkGesture();
        if(currentBackContext()&&!backWaiting()){
            // Keep the accepted navigation isolated until the old menu is replaced by the server.
            // If it is rejected or delayed the normal control becomes usable again.
            nextBackAt=Util.getMillis()+220;
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId,LaptopMenu.BACK);
        }
    }

    @Override protected void containerTick(){super.containerTick();menuNavigation.tick();}
    @Override public void removed(){menuNavigation.cancel();super.removed();}
    @Override public void onClose(){menuNavigation.cancel();super.onClose();}
    private void changeScroll(int requestedRow){
        int next=Math.max(0,Math.min(maxScroll(),requestedRow));
        if(next==scrollRow)return;
        scrollRow=next;
        keyboardTile=-1;
    }

    private void dragScroll(double y){
        Rect track=scrollTrack(),thumb=scrollThumb();
        int travel=track.h()-thumb.h();
        if(travel<=0)return;
        double ratio=(y-track.y()-scrollGrab)/travel;
        changeScroll((int)Math.round(Math.max(0,Math.min(1,ratio))*maxScroll()));
        gridPosition.snap(scrollRow);
    }
    private Component studyFilterAction(){return translate(studiedOnly?"show_all":"show_studied");}

    private void toggleStudyFilter(){
        blurSearch();
        studiedOnly=!studiedOnly;
        saveCatalogueView();
        scrollRow=0;
        keyboardTile=-1;
        refilter();
        var action=studyFilterAction();
        studyFilterButton.setMessage(action);
        studyFilterTooltip=Tooltip.create(action);
        studyFilterButton.setTooltip(studyFilterTooltip);
    }

    static int studyLockInk(boolean light,boolean ready){
        return ready?(light?0xff204d37:0xff59de96):(light?0xff79273a:0xffff6377);
    }

    static void drawShopLock(GuiGraphicsExtractor g,int x,int y,List<ShopLockRaster.Span> spans,int core,boolean light){
        int near=EconomyStyle.alpha(core,light?44:68),far=EconomyStyle.alpha(core,light?13:24);
        for(ShopLockRaster.Span span:spans){
            int color=switch(span.ink()){case 1->near;case 2->far;default->core;};
            g.fill(x+span.from(),y+span.row(),x+span.to(),y+span.row()+1,color);
        }
    }

    private void playShopClick(){
        if(minecraft!=null)minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK,1.0F));
    }

    private void cycleSort(){
        playShopClick();
        sort=(sort+1)%3;
        saveCatalogueView();
        motionByControl.computeIfAbsent("sort",unused->new EconomyStyle.Motion()).press();
        scrollRow=0;
        keyboardTile=-1;
        refilter();
    }
    private void setQuantity(double x,Rect slider){
        quantity=1+(int)Math.round(63*GamblingTheme.minesSliderFraction(x,slider.x(),slider.w()));
    }

    private void clearBulkGesture(){
        bulkCandidate=-1;
        bulkSample=ItemStack.EMPTY;
    }

    /** The same native slot callback is used by normal Shift-click and standard inventory helpers. */
    private boolean quickInventoryClick(Slot slot,int index,ContainerInput type){
        if(type!=ContainerInput.QUICK_MOVE||!ShopQuickMoves.inventorySlot(index)||slot==null
                ||slot!=menu.slots.get(index))return false;
        if(hasDialog()||!menu.offersReady())return true;
        if(!menu.requestQuickInventorySale(index))return false;
        blurSearch();
        return true;
    }
    @Override protected void slotClicked(Slot slot,int slotId,int button,ContainerInput type){
        if(historyOpen||backInputBlocked())return;
        if(!quickInventoryClick(slot,slotId,type))super.slotClicked(slot,slotId,button,type);
    }

    private boolean bulkClick(double x,double y,int button){
        if(hasDialog()||button!=0||!net.minecraft.client.Minecraft.getInstance().hasShiftDown()
                ||!menu.getCarried().isEmpty()){
            clearBulkGesture();
            return false;
        }
        int hit=-1;
        for(int i=0;i<36;i++){
            var slot=menu.slots.get(i);
            if(isHovering(slot.x,slot.y,16,16,x,y)){hit=i;break;}
        }
        if(hit<0){clearBulkGesture();return false;}
        var current=menu.slots.get(hit).getItem();
        if(!menu.offersReady()&&!current.isEmpty()){
            clearBulkGesture();
            bulkRelease=true;
            return true;
        }
        long now=Util.getMillis();
        if(hit==bulkCandidate&&now-bulkStarted<BULK_CLICK_MS
                &&(current.isEmpty()||ItemStack.matches(current,bulkSample))){
            clearBulkGesture();
            bulkRelease=true;
            menu.requestQuickInventorySweep(hit);
            blurSearch();
            return true;
        }
        clearBulkGesture();
        if(menu.bulkOffer(current)<0||!quickInventoryClick(menu.slots.get(hit),hit,ContainerInput.QUICK_MOVE))return false;
        // The first click is sent now, without waiting to see if another click follows.
        // Its slot may be empty when the second click arrives after the sale sync.
        bulkCandidate=hit;
        bulkStarted=now;
        bulkSample=current.copy();
        bulkRelease=true;
        return true;
    }
    private void activateDialogAction(ShopDialogFocus action){
        if(action==ShopDialogFocus.NONE)return;
        if(action==ShopDialogFocus.CANCEL){
            if(!isStudyDialog()||!studyPending())closeDialog();
        }else if(isStudyDialog()){
            boolean stack=action==ShopDialogFocus.STACK;
            if(studyQuote!=null&&!studyPending()&&(stack
                    ?!cashOnlyStudy(studyQuote)&&menu.canConfirmStackStudy(studyQuote)
                    :menu.canConfirmStudy(studyQuote))){
                menu.confirmStudy(studyQuote,stack);
                studyRequested=System.nanoTime();
            }
        }else if(action==ShopDialogFocus.PRIMARY&&available(detail,quantity)){
            menu.requestPurchase(detail.serverId(),quantity);
            closeDialog();
        }
    }

    private Rect dialogActionBox(Rect p,ShopDialogFocus action){
        return switch(action){
            case NONE->null;
            case CANCEL->isStudyDialog()?DIALOG.studyCancelBox(p):DIALOG.cancelBox(p);
            case PRIMARY->!isStudyDialog()?DIALOG.buyBox(p)
                    :cashOnlyStudy(studyQuote)?DIALOG.videoCardPaymentBox(p):DIALOG.studyMethodBox(p,false);
            case STACK->isStudyDialog()&&!cashOnlyStudy(studyQuote)?DIALOG.studyMethodBox(p,true):null;
        };
    }

    private void renderDialogFocus(GuiGraphicsExtractor g,Rect p,EconomyStyle.Palette palette){
        Rect box=dialogActionBox(p,dialogFocus);
        if(box!=null)g.outline(box.x()-1,box.y()-1,box.w()+2,box.h()+2,palette.text());
    }

    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent ceInput, boolean ceDouble) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(historyOpen){
            if(menuNavigation.pending())return true;
            if(button==0){
                if(closeButton!=null&&closeBox().has(x,y))closeButton.mouseClicked(ceInput,ceDouble);
                else historyClick(x,y);
            }
            return true;
        }
        if(backInputBlocked()||miningVisibilityChanged())return true;
        if(!hasDialog()&&button==0&&catalogueVisible()&&historyBox().has(x,y)){
            if(canOpenHistory())openHistory();
            return true;
        }
        if(bulkClick(x,y,button))return true;
        if(hasDialog()){
            if(button==0){
                Rect p=detailBox();
                dialogFocus=ShopDialogFocus.NONE;
                if(dialogActionBox(p,ShopDialogFocus.CANCEL).has(x,y)){
                    activateDialogAction(ShopDialogFocus.CANCEL);
                }else if(dialogActionBox(p,ShopDialogFocus.PRIMARY).has(x,y)){
                    activateDialogAction(ShopDialogFocus.PRIMARY);
                }else if(isStudyDialog()){
                    Rect stack=dialogActionBox(p,ShopDialogFocus.STACK);
                    if(stack!=null&&stack.has(x,y))activateDialogAction(ShopDialogFocus.STACK);
                }else if(DIALOG.sliderBox(p).has(x,y)){
                    dragging=true;
                    setQuantity(x,DIALOG.sliderBox(p));
                }else for(int i=0;i<PRESETS.length;i++){
                    if(DIALOG.presetBox(p,i).has(x,y)&&available(detail,PRESETS[i])){quantity=PRESETS[i];break;}
                }
            }
            return true;
        }
        if(button==0&&catalogueVisible()){
            if(search!=null&&searchBox().has(x,y)){
                focusSearch();
                search.mouseClicked(ceInput,ceDouble);
                return true;
            }
            blurSearch();
            if(depositAutoBox().has(x,y)){
                menu.requestAutoDeposit(!menu.isAutoDeposit());
                return true;
            }
            if(depositActionBox().has(x,y)){
                if(canActOnDeposit()){
                    if(menu.depositStudied()){
                        // A just-acknowledged Learn may change eligibility before
                        // the Sell label has actually been drawn under this click.
                        if(!drewSellAction)return true;
                        menu.requestDepositAction(menu.deposited().getCount());
                    }else startDepositStudy(menu.quoteDepositStudy());
                }
                return true;
            }
            if(studyFilterButton!=null&&studyFilterBox().has(x,y)){
                if(studyFilterButton.mouseClicked(ceInput,ceDouble))setFocused(studyFilterButton);
                return true;
            }
            if(sortBox().has(x,y)){cycleSort();return true;}
            if(compactCategoryRail()&&categoryWidth()>0&&categoryToggle().has(x,y)){
                categoryDrawer=!categoryDrawer;
                draggingCategories=false;
                return true;
            }
            if(categoryWidth()>0&&categoryRailVisible()&&categoryArea().has(x,y)){
                for(int i=0;i<visibleCategories();i++)if(categoryHit(i,x,y)){
                    int index=categoryPosition.first()+i;
                    playShopClick();
                    motionByControl.computeIfAbsent("category"+index,unused->new EconomyStyle.Motion()).press();
                    selectedCategory=categories.get(index).tab();
                    preferredCategory=categoryKey(selectedCategory);
                    saveCatalogueView();
                    categoryDrawer=false;
                    scrollRow=0;
                    keyboardTile=-1;
                    refilter();
                    return true;
                }
                if(categoryOverflow()&&categoryTrack().has(x,y)){
                    Rect thumb=categoryThumb();
                    categoryGrab=thumb.has(x,y)?y-thumb.y():thumb.h()*.5;
                    draggingCategories=true;
                    dragCategoryScroll(y);
                }
                return true;
            }
            if(closeButton!=null&&closeBox().has(x,y)){
                if(closeButton.mouseClicked(ceInput,ceDouble))setFocused(closeButton);
                return true;
            }
            if(hasScrollbar()&&scrollTrack().has(x,y)){
                Rect thumb=scrollThumb();
                scrollGrab=thumb.has(x,y)?y-thumb.y():thumb.h()*.5;
                draggingScroll=true;
                dragScroll(y);
                return true;
            }
            int pointedTile=tileAt(x,y);
            if(pointedTile>=0){activateCard(entry(pointedTile));return true;}
        }
        return super.mouseClicked(ceInput,ceDouble);
    }

    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent ceInput, double dx, double dy) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(historyOpen){if(!menuNavigation.pending()&&historyDragging&&button==0)dragHistoryScroll(y);return true;}
        if(backInputBlocked()||miningVisibilityChanged())return true;
        if(hasDialog()){
            if(!isStudyDialog()&&dragging&&button==0)setQuantity(x,DIALOG.sliderBox(detailBox()));
            return true;
        }
        if(draggingCategories&&button==0){dragCategoryScroll(y);return true;}
        if(draggingScroll&&button==0){dragScroll(y);return true;}
        return super.mouseDragged(ceInput,dx,dy);
    }

    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent ceInput) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(button==0&&menuNavigation.releaseClose(closeBox().has(x,y)))return true;
        if(historyOpen){if(button==0)historyDragging=false;return true;}
        if(backInputBlocked()){
            if(button==0){bulkRelease=false;dragging=draggingScroll=draggingCategories=false;}
            return true;
        }
        if(bulkRelease&&button==0){bulkRelease=false;return true;}
        if(hasDialog()){dragging=false;return true;}
        if(draggingCategories&&button==0){draggingCategories=false;return true;}
        if(draggingScroll&&button==0){draggingScroll=false;return true;}
        return super.mouseReleased(ceInput);
    }

    @Override public boolean mouseScrolled(double x,double y,double horizontal,double delta){
        if(historyOpen){
            if(menuNavigation.pending())return true;
            var view=historyViewport();
            if(delta!=0&&(view.body().has(x,y)||view.track().has(x,y)))historyScroll(delta>0?-1:1);
            return true;
        }
        if(backInputBlocked()||miningVisibilityChanged())return true;
        if(hasDialog())return true;
        if(categoryWidth()>0&&categoryRailVisible()&&categoryArea().has(x,y)&&delta!=0){
            scrollCategories(delta>0?-1:1);
            return true;
        }
        if(x>=gridLeft()&&x<shopPane().right()-gridPadding()&&y>=gridTop()&&y<gridBottom()&&delta!=0){
            changeScroll(scrollRow+(delta>0?-1:1));
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, delta);
    }

    @Override public boolean keyReleased(net.minecraft.client.input.KeyEvent ceInput) {int key=ceInput.key(),scan=ceInput.keycode(),mods=ceInput.modifiers();
        if(historyKeys.release(key)||historyOpen)return true;
        if(key==com.mojang.blaze3d.platform.InputConstants.KEY_LSHIFT||key==com.mojang.blaze3d.platform.InputConstants.KEY_RSHIFT)clearBulkGesture();
        if(backInputBlocked())return true;
        return super.keyReleased(ceInput);
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent ceInput) {int key=ceInput.key(),scan=ceInput.keycode(),mods=ceInput.modifiers();
        boolean inventoryClose=MenuCloseKeys.inventory(minecraft,ceInput);
        var historyAction=historyKeys.press(historyOpen,key,historyOpen&&inventoryClose);
        if(historyAction!=ShopHistoryKeys.Action.PASS){
            boolean accepted=historyAction!=ShopHistoryKeys.Action.CLOSE||MenuCloseKeys.accept(key);
            if(accepted&&(historyAction==ShopHistoryKeys.Action.CLOSE||!menuNavigation.pending()))historyKey(historyAction);
            return true;
        }
        if(backInputBlocked()){
            // Keyboard close takes effect immediately even if the pointer was armed.
            if(key==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE||(inventoryClose&&(search==null||!search.isFocused()))){
                if(MenuCloseKeys.accept(key)&&menuNavigation.pressed("back"))queueClose(true,false);
            }
            return true;
        }
        if(miningVisibilityChanged())return true;
        // Keep Minecraft's offhand binding; a hand swap breaks the double-click gesture.
        if(minecraft!=null&&minecraft.options.keySwapOffhand.matches(ceInput))clearBulkGesture();
        if(hasDialog()){
            if(key==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE)activateDialogAction(ShopDialogFocus.CANCEL);
            else if(key==com.mojang.blaze3d.platform.InputConstants.KEY_TAB){
                dialogFocus=dialogFocus.next((mods&com.mojang.blaze3d.platform.InputConstants.MOD_SHIFT)!=0,isStudyDialog()&&!cashOnlyStudy(studyQuote));
            }else if(key==com.mojang.blaze3d.platform.InputConstants.KEY_RETURN||key==com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER||key==com.mojang.blaze3d.platform.InputConstants.KEY_SPACE){
                activateDialogAction(dialogFocus);
            }else if(detail!=null&&!isStudyDialog()){
                if(key==com.mojang.blaze3d.platform.InputConstants.KEY_LEFT||key==com.mojang.blaze3d.platform.InputConstants.KEY_DOWN)quantity=Math.max(1,quantity-1);
                if(key==com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT||key==com.mojang.blaze3d.platform.InputConstants.KEY_UP)quantity=Math.min(64,quantity+1);
            }
            return true;
        }
        if(key==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE||(inventoryClose&&(search==null||!search.isFocused()))){
            if(MenuCloseKeys.accept(key))queueClose(true,false);
            return true;
        }
        if(compactCategoryRail()&&categoryDrawer){
            switch(key){
                case com.mojang.blaze3d.platform.InputConstants.KEY_UP->{scrollCategories(-1);return true;}
                case com.mojang.blaze3d.platform.InputConstants.KEY_DOWN->{scrollCategories(1);return true;}
                case com.mojang.blaze3d.platform.InputConstants.KEY_PAGEUP->{scrollCategories(-categorySlots());return true;}
                case com.mojang.blaze3d.platform.InputConstants.KEY_PAGEDOWN->{scrollCategories(categorySlots());return true;}
                case com.mojang.blaze3d.platform.InputConstants.KEY_RETURN,com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER,com.mojang.blaze3d.platform.InputConstants.KEY_LEFT,com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT->{return true;}
            }
        }
        if(key==com.mojang.blaze3d.platform.InputConstants.KEY_S&&(mods&com.mojang.blaze3d.platform.InputConstants.MOD_ALT)!=0){
            cycleSort();
            return true;
        }
        if(search!=null&&key==com.mojang.blaze3d.platform.InputConstants.KEY_F&&(mods&com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL)!=0){
            focusSearch();
            return true;
        }
        if(key==com.mojang.blaze3d.platform.InputConstants.KEY_PAGEUP||key==com.mojang.blaze3d.platform.InputConstants.KEY_PAGEDOWN){
            changeScroll(scrollRow+(key==com.mojang.blaze3d.platform.InputConstants.KEY_PAGEUP?-rows:rows));
            return true;
        }
        if(studyFilterButton!=null&&studyFilterButton.isFocused()&&studyFilterButton.keyPressed(ceInput))return true;
        if(closeButton!=null&&closeButton.isFocused()&&closeButton.keyPressed(ceInput))return true;
        if(search!=null&&search.isFocused()&&key!=com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE&&key!=com.mojang.blaze3d.platform.InputConstants.KEY_TAB){
            // GLFW posts printable text separately. Handle edits and swallow the
            // inventory binding here, before AbstractContainerScreen can close us.
            boolean edited=search.keyPressed(ceInput);
            return edited||(minecraft!=null&&minecraft.options.keyInventory.matches(ceInput));
        }
        if(search==null||!search.isFocused()){
            int step=switch(key){
                case com.mojang.blaze3d.platform.InputConstants.KEY_LEFT->-1;
                case com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT->1;
                case com.mojang.blaze3d.platform.InputConstants.KEY_UP->-columns;
                case com.mojang.blaze3d.platform.InputConstants.KEY_DOWN->columns;
                default->0;
            };
            if(step!=0&&shown()>0){keyboardTile=keyboardTile<0?0:Math.max(0,Math.min(shown()-1,keyboardTile+step));return true;}
            if((key==com.mojang.blaze3d.platform.InputConstants.KEY_RETURN||key==com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER)&&keyboardTile>=0&&keyboardTile<shown()){
                open(entry(keyboardTile));return true;
            }
        }
        return super.keyPressed(ceInput);
    }

    @Override public boolean charTyped(net.minecraft.client.input.CharacterEvent ceInput) {int value=ceInput.codepoint();
        if(historyOpen||historyKeys.closeHeld())return true;
        if(backInputBlocked()||miningVisibilityChanged())return true;
        if(hasDialog())return true;
        if(search!=null&&search.isFocused())return search.charTyped(ceInput);
        return super.charTyped(ceInput);
    }

    // Render non-wrapping labels in bounded regions so long names/prices do not overlap.
    private void fit(GuiGraphicsExtractor g,Component text,int left,int right,int y,int color,int align){
        fitHeight(g,text,left,right,y,font.lineHeight,color,align);
    }

    private String boundedText(String text,int width){
        if(width<=0)return "";
        if(font.width(text)<=width)return text;
        String suffix="\u2026";
        int room=width-font.width(suffix);
        return room>0?font.plainSubstrByWidth(text,room)+suffix:
                font.plainSubstrByWidth(text,width);
    }

    private void fitHeight(GuiGraphicsExtractor g,Component text,int left,int right,int y,int lineHeight,int color,int align){
        if(right<=left)return;
        if(font.width(text)>right-left)text=Component.literal(boundedText(text.getString(),right-left));
        fitHeight(g,text.getVisualOrderText(),font.width(text),left,right,y,lineHeight,color,align);
    }

    private void fitHeight(GuiGraphicsExtractor g,FormattedCharSequence text,int textWidth,int left,int right,int y,
                           int lineHeight,int color,int align){
        if(right<=left||textWidth<=0||textWidth>right-left)return;
        int start=align==2?right-textWidth:align==1?(left+right-textWidth)/2:left;
        com.sss.cryptoeconomy.client.UiEditBridge.drawAlignedString(g,font,text,start,y+(lineHeight-font.lineHeight)/2,color,false,left,y,right-left,lineHeight,align,textWidth);
    }
    private boolean mouseDown(){
        return minecraft!=null&&com.sss.cryptoeconomy.client.GuiInput.held(0);
    }

    private int paintCategoryButton(GuiGraphicsExtractor g,String key,Rect b,int mx,int my,boolean selected){
        var motion=buttonMotion(key,b,mx,my,true);
        return GamblingTheme.economySidebarButton(g,b.x(),b.y(),b.w(),b.h(),selected,motion.hover(),motion.depression());
    }

    private int paintButton(GuiGraphicsExtractor g,String key,Rect b,int mx,int my,boolean selected,boolean enabled){
        return EconomyStyle.button(g,b.x(),b.y(),b.w(),b.h(),selected,enabled,buttonMotion(key,b,mx,my,enabled));
    }

    private EconomyStyle.Motion buttonMotion(String key,Rect b,int mx,int my,boolean enabled){
        boolean over=b.has(mx,my);
        var motion=motionByControl.computeIfAbsent(key,unused->new EconomyStyle.Motion());
        // Cosmetic only: entering a control with LMB held never invokes its click action.
        if(heldControls.computeIfAbsent(key,unused->new HoverPressPulse())
                .update(over&&enabled,mouseDown()))motion.press();
        motion.update(over&&enabled);
        return motion;
    }

    private void drawCategoryToggle(GuiGraphicsExtractor g,int mx,int my){
        String key="categoryToggle";Rect b=categoryToggle();
        try(var layoutPart=com.sss.cryptoeconomy.client.UiEditBridge.namedWidget(g,"shop.control/"+key,b.x(),b.y(),b.w(),b.h(),true)){
            int color=paintButton(g,key,b,mx,my,categoryDrawer,true);
            var glyph=LaptopShopToolbar.categoryGlyph(b.x(),b.y(),b.w(),b.h(),EconomyStyle.buttonDepth(b.w(),b.h()),Math.round(controlOffset(key,b,true)));
            for(int y=glyph.y();y<glyph.y()+glyph.h();y+=2)g.fill(glyph.x(),y,glyph.right(),y+1,color);
        }
    }

    private void button(GuiGraphicsExtractor g,String key,Rect b,Component label,int mx,int my,boolean selected,boolean enabled){
        try (var layoutPart=com.sss.cryptoeconomy.client.UiEditBridge.namedWidget(g,"shop.control/"+key,b.x(),b.y(),b.w(),b.h(),key.equals("categoryToggle"))) {
        int color=paintButton(g,key,b,mx,my,selected,enabled);
        g.pose().pushMatrix();
        try{
            g.pose().translate((float)(0),(float)(Math.round(controlOffset(key,b,enabled))));
            int faceHeight=b.h()-EconomyStyle.buttonDepth(b.w(),b.h());
            fit(g,label,b.x()+3,b.right()-3,b.y()+(faceHeight-font.lineHeight)/2,color,1);
        }finally{g.pose().popMatrix();}
    
        }}

    private float controlOffset(String key,Rect b,boolean enabled){
        return GamblingTheme.economyButtonOffset(b.w(),b.h(),enabled,ShopStudyPriceLayout.depression(motionByControl.get(key)));
    }

    private void renderIcon(GuiGraphicsExtractor g,ItemStack stack,int x,int y,int size){
        try (var layoutPart=com.sss.cryptoeconomy.client.UiEditBridge.box(g,"icon",x,y,size,size)) {
        g.pose().pushMatrix();
        g.pose().translate((float)(x),(float)(y));
        g.pose().scale((float)(size/16f),(float)(size/16f));
        g.item(stack,0,0);
        g.pose().popMatrix();
    
        }}

    private TilePrice tilePrice(Entry entry){
        TilePrice cached=tilePrices[entry.serverId()];
        if(cached!=null)return cached;
        BigDecimal offered=new BigDecimal(entry.cardCents(),2);
        String display;
        int width;
        if(offered.compareTo(COMPACT_PRICE)<0){
            display=ShopPriceDisplay.dollars(offered);
            width=font.width(display);
            if(width<=tile-2)return tilePrices[entry.serverId()]=
                    new TilePrice(Component.literal(display).getVisualOrderText(),width);
        }
        display=ShopPriceDisplay.compactDollars(offered);
        var text=Component.literal(display).getVisualOrderText();
        return tilePrices[entry.serverId()]=new TilePrice(text,font.width(text));
    }

    private void drawTilePrice(GuiGraphicsExtractor g,TilePrice price,int left,int right,int y,int height,int color){
        if(price.width()<=0||right<=left||height<=0)return;
        float scale=Math.min(1f,Math.min((float)(right-left)/price.width(),(float)height/font.lineHeight));
        if(scale==1f){
            fitHeight(g,price.text(),price.width(),left,right,y,height,color,1);
            return;
        }
        g.pose().pushMatrix();
        try{
            g.pose().translate((float)(left+(right-left-price.width()*scale)*.5f),(float)(y+(height-font.lineHeight*scale)*.5f));
            g.pose().scale((float)(scale),(float)(scale));
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,price.text(),0,0,color,false);
        }finally{g.pose().popMatrix();}
    }

    private LaptopShopTileGrid.Content tileContent(){
        return LaptopShopTileGrid.content(tile,EconomyStyle.buttonDepth(tile,tile),font.lineHeight);
    }

    @SuppressWarnings("deprecation") // GuiGraphicsExtractor exposes its managed batch here.
    private void drawTiles(GuiGraphicsExtractor g,EconomyStyle.Palette theme,int count,int mx,int my){
        int first=firstVisible();
        BigInteger balance=menu.balance();
        int dim=theme.light()?theme.muted():0xffa8a8a8;
        var content=tileContent();
        int faceHeight=content.faceHeight(),priceBand=content.priceBand(),size=content.iconSize();
        int iconX=content.iconX(),iconY=content.iconY();
        for(int i=0;i<count;i++){
            Entry item=matches.get(first+i);
            Rect b=tileBox(i);
            boolean learned=menu.isStudied(item.serverId());
            var tone=ShopPurchasePreview.tone(learned&&!menu.offerBlocked(item.serverId()),balance,item.cardCents());
            boolean enabled=tone==ShopPurchasePreview.Tone.AFFORDABLE;
            tileLearned[i]=learned;
            if(!learned)tileLocks[i]=menu.studyLock(item.serverId());
            tilePriceInk[i]=switch(tone){
                case AFFORDABLE->theme.positive();
                case UNAFFORDABLE->theme.negative();
                case UNKNOWN->dim;
            };
            String key=TILE_CONTROLS[i];
            paintButton(g,key,b,mx,my,i==keyboardTile,enabled);
            float lift=controlOffset(key,b,enabled);
            tileLift[i]=lift;
            g.pose().pushMatrix();
            try{
                g.pose().translate((float)(0),(float)(lift));
                // Keep the normal per-item model path (including Forge custom models and glint).
                renderIcon(g,item.offer().stack(),b.x()+iconX,b.y()+iconY,size);
            }finally{g.pose().popMatrix();}
        }
        // Render without item-model flushes between labels or between lock marks.
        // Price z, quick-purchase feedback z and lock z keep their original layering.
        ((Runnable)(()->{
            for(int i=0;i<count;i++){
                Entry item=matches.get(first+i);
                Rect b=tileBox(i);
                boolean learned=tileLearned[i];
                g.pose().pushMatrix();
                try{
                    g.pose().translate((float)(0),(float)(Math.round(tileLift[i])));
                    if(content.priceVisible())drawTilePrice(g,tilePrice(item),b.x()+1,b.right()-1,b.y()+faceHeight-priceBand,
                            priceBand-1,tilePriceInk[i]);
                    int bought=learned?menu.justBoughtCount(item.serverId()):0;
                    if(bought>0){
                        g.nextStratum();
                        fitHeight(g,Component.literal("+"+bought),b.x()+1,b.right()-1,b.y()+1,
                                Math.min(9,content.priceVisible()?priceBand:faceHeight),theme.positive(),0);
                    }
                }finally{g.pose().popMatrix();}
            }
            boolean tiny=tile<27;
            int red=studyLockInk(theme.light(),false);
            int green=studyLockInk(theme.light(),true);
            int amber=theme.light()?0xff69410d:0xffffad55;
            g.pose().pushMatrix();
            try{
                g.nextStratum();
                for(int i=0;i<count;i++)if(!tileLearned[i]){
                    Rect b=tileBox(i);
                    int x=b.right()-(tiny?6:11),y=b.y()+(tiny?1:3);
                    // Locked tiles are disabled and therefore have zero press offset.
                    int core=switch(tileLocks[i]){case READY->green;case PAYMENT, PREREQUISITE->amber;case BLOCKED->red;};
                    drawShopLock(g,x,y,ShopLockRaster.spans(tiny),core,theme.light());
                }
            }finally{g.pose().popMatrix();}
        })).run();
    }

    // The inherited render() calls this hook before slots/widgets; skip its duplicate vanilla menu tint.
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float partial) {}

    private void renderBg(GuiGraphicsExtractor g,float partial,int mx,int my){
        var theme=EconomyStyle.theme();
        int frameLeft=outerLeft();
        EconomyStyle.window(g,frameLeft,panelY,right()-frameLeft,panelHeight);
        if(joinedCategoryRail()){
            Rect rail=categoryArea();
            int paneHeight=bottom()-JOINED_FRAME_GAP-rail.y();
            Rect shop=shopPane();
            EconomyStyle.panel(g,rail.x(),rail.y(),rail.w(),paneHeight,theme.panel(),0);
            EconomyStyle.panel(g,shop.x(),shop.y(),shop.w(),shop.h(),theme.panel(),0);
        }
        drawInventoryPanel(g,theme);
        if(!catalogueVisible())return;
        if(hasDialog()){mx=-1;my=-1;}
        button(g,"history",historyBox(),translate("history"),mx,my,false,canOpenHistory());
        button(g,"sort",sortBox(),translate("sort_"+sort),mx,my,false,true);
        int visible=shown();
        if(visible==0){
            Component msg=translate(rows==0?"grow_window":!menu.offersReady()?"loading":all.isEmpty()?"empty":"no_matches");
            if(gridBottom()-gridTop()>=font.lineHeight)
                fit(g,msg,gridLeft(),gridLeft()+gridWidth(),gridTop()+2,theme.muted(),1);
        }else{
            Rect track=scrollTrack();
            boolean mouseInside=mx>=gridLeft()&&mx<gridLeft()+gridWidth()&&my>=gridTop()&&my<track.y()+track.h();
            g.enableScissor(gridLeft(),gridTop(),gridLeft()+gridWidth(),track.y()+track.h());
            try{drawTiles(g,theme,visible,mouseInside?mx:-1,mouseInside?my:-1);}
            finally{g.disableScissor();}
        }
        if(hasScrollbar()){
            Rect track=scrollTrack(),thumb=scrollThumb();
            drawScrollbar(g,theme,track,thumb,draggingScroll||thumb.has(mx,my));
        }
        drawDeposit(g,theme,mx,my);
        drawSaleFeedback(g,theme);
        if(compactCategoryRail()&&hasDialog())return;
        if(compactCategoryRail()&&categoryDrawer){
            
            g.pose().pushMatrix();
            try{
                // Leave the drawer above the catalogue locks (320), but below tooltips.
                g.nextStratum();
                g.pose().scale((float)(1),(float)(1));
                drawCategories(g,mx,my);
                
            }finally{g.pose().popMatrix();}
        }else drawCategories(g,mx,my);
    }

    private void collectCreditedSales(){
        for(BigInteger amount;(amount=menu.takeCreditedSale())!=null;)saleFeedback.record(amount);
        if(saleFeedback.hasPending()&&!hasDialog())saleFeedback.present(Util.getMillis());
    }

    private void drawSaleFeedback(GuiGraphicsExtractor g,EconomyStyle.Palette theme){
        if(hasDialog())return;
        int alpha=saleFeedback.alpha(Util.getMillis(),EconomyStyle::ease);
        if(alpha<8)return;
        Rect slot=depositBox();
        int center=slot.x()+slot.w()/2;
        int radius=Math.min(84,Math.min(center-panelX-PAD,right()-PAD-center));
        fitHeight(g,Component.literal("+"+dollars(saleFeedback.amount())),center-radius,center+radius,
                saleFeedbackY(),7,EconomyStyle.alpha(theme.positive(),alpha),1);
    }

    private void drawDeposit(GuiGraphicsExtractor g,EconomyStyle.Palette theme,int mx,int my){
        Rect slot=depositBox();
        ItemStack stack=menu.deposited();
        boolean populated=!stack.isEmpty(),learned=populated&&menu.depositStudied();
        drewSellAction=learned;
        BigInteger unit=populated?menu.depositUnitPrice():BigInteger.ZERO;
        BigInteger studyFee=!populated||learned?BigInteger.ZERO:menu.depositStudyFee();
        boolean study=populated&&!learned&&studyFee.signum()>0;
        boolean studyNeeded=populated&&!learned&&unit.signum()>0&&menu.quoteDepositStudy()==null;
        drawInventoryCell(g,slot.x(),slot.y(),theme);
        int labelRight=slot.x()-4;
        int labelLeft=Math.max(panelX+PAD,labelRight-102);
        Component caption=!populated?translate("deposit_title"):
                study?translate("deposit_study_caption"):translate("deposit_quantity",stack.getCount());
        Component amount=!populated?translate("deposit_empty"):MiningEquipmentTrade.blocked(stack,menu.miningEquipmentEnabled())?translate("mining_disabled"):
                studyNeeded?translate("study_required"):
                study?Component.literal(dollars(studyFee)):
                unit.signum()>0?Component.literal(dollars(unit.multiply(BigInteger.valueOf(stack.getCount())))):
                translate(ShopSaleEligibility.damaged(stack)?"damaged_not_for_sale":"deposit_no_price");
        fitHeight(g,caption,labelLeft,labelRight,slot.y()+1,8,theme.text(),2);
        fitHeight(g,amount,labelLeft,labelRight,slot.y()+9,8,
                studyNeeded?theme.muted():study||unit.signum()>0?theme.positive():theme.muted(),2);
        button(g,"deposit",depositActionBox(),translate(study?"study":"sell"),mx,my,false,canActOnDeposit());
        boolean auto=menu.isAutoDeposit();
        Rect autoBox=depositAutoBox();
        try(var layoutPart=com.sss.cryptoeconomy.client.UiEditBridge.namedWidget(g,"shop.control/deposit_auto",autoBox.x(),autoBox.y(),autoBox.w(),autoBox.h(),true)){paintButton(g,"deposit_auto",autoBox,mx,my,auto,true);
        if(autoBox.w()>=7){
            int faceHeight=autoBox.h()-EconomyStyle.buttonDepth(autoBox.w(),autoBox.h());
            int x=autoBox.x()+(autoBox.w()-7)/2,y=autoBox.y()+(faceHeight-8)/2;
            g.pose().pushMatrix();
            try{
                g.pose().translate((float)(0),(float)(controlOffset("deposit_auto",autoBox,true)));
                GamblingTheme.economyBolt(g,x,y,auto?theme.accent():theme.muted(),theme.button(),auto);
            }finally{g.pose().popMatrix();}
        }}
    }


    private static void drawInventoryCell(GuiGraphicsExtractor g,int x,int y,EconomyStyle.Palette theme){
        g.fill(x,y,x+18,y+18,theme.border());
        g.fill(x+1,y+1,x+17,y+17,theme.inset());
    }

    private void drawInventoryPanel(GuiGraphicsExtractor g,EconomyStyle.Palette theme){
        if(width<LaptopMenu.INVENTORY_WIDTH)return;
        EconomyStyle.panel(g,leftPos,inventoryFrameTop(),LaptopMenu.INVENTORY_WIDTH,ShopInventoryFrame.HEIGHT,
                theme.panel(),theme.border());
        ((Runnable)(()->{
            for(int row=0;row<4;row++){
                for(int col=0;col<9;col++){
                    int x=leftPos+ShopInventoryFrame.cellX(col);
                    int y=topPos+ShopInventoryFrame.cellY(row);
                    drawInventoryCell(g,x,y,theme);
                }
            }
        })).run();
    }

    private GamblingTheme.UsdtBadge.Bounds drawHeader(GuiGraphicsExtractor g){
        if(panelWidth<105||panelHeight<95)return null;
        var theme=EconomyStyle.theme();
        int titleLeft=compactCategoryRail()&&categoryWidth()>0?categoryToggle().right()+4:joinedCategoryRail()?categoryX():panelX+PAD;
        Rect close=closeBox();
        int balanceRight=toolbar().balanceRight();
        int badgeMinimum=font.width("USDT")+8+14+font.width("0.00");
        int titleRight=Math.min(titleLeft+font.width(title),balanceRight-badgeMinimum-10);
        if(titleRight>titleLeft)fit(g,title,titleLeft,titleRight,headerY(),theme.text(),0);
        // Give the balance whatever width the measured title does not need, without overlap.
        int balanceLeft=titleRight>titleLeft?titleRight+10:titleLeft;
        return balanceBadge.renderAnimated(g,font,menu.balance(),balanceRight,close.y(),Math.max(0,balanceRight-balanceLeft));
    }

    private void renderStudy(GuiGraphicsExtractor g,Rect p,EconomyStyle.Palette theme,int mx,int my){
        var quote=studyQuote;
        ItemStack sample=quote==null?detail.offer().stack():quote.deposit()?menu.deposited():menu.offers().get(quote.offerId()).stack();
        boolean compact=DIALOG.compactStudy(p),pending=studyPending();
        boolean cash=menu.canConfirmStudy(quote);
        int labelX=p.x()+12,labelRight=p.right()-12;
        fit(g,translate("study_title"),labelX,labelRight,p.y()+(compact?5:8),theme.text(),1);
        Rect item=DIALOG.studyItemBox(p);
        EconomyStyle.panel(g,item.x(),item.y(),item.w(),item.h(),theme.inset(),theme.border());
        int iconSize=DIALOG.studyItemIconSize(p);
        renderIcon(g,sample,item.x()+(item.w()-iconSize)/2,item.y()+3,iconSize);
        int nameWidth=Math.min(162,item.w()-10),nameLeft=item.x()+(item.w()-nameWidth)/2;
        drawStudyValue(g,sample.getHoverName(),nameLeft,nameLeft+nameWidth,item.y()+iconSize+5,theme.text());
        int researchId=quote!=null?quote.offerId():detail!=null?detail.serverId():-1;
        ItemStack prerequisite=menu.missingStudyPrerequisite(researchId);
        if(!prerequisite.isEmpty()){
            Rect notice=DIALOG.videoCardPaymentBox(p);
            GamblingTheme.economyNoticePanel(g,notice.x(),notice.y(),notice.w(),notice.h());
            int icon=16, iconX=notice.right()-icon-7, left=notice.x()+6;
            var message=LaptopMenu.studyPrerequisiteMessage(prerequisite,false);
            int textWidth=Math.max(1,iconX-left-5), line=font.lineHeight;
            int capacity=Math.max(1,(notice.h()-5)/line);
            var lines=font.split(message,textWidth);
            if(lines.size()>capacity)lines=font.split(LaptopMenu.studyPrerequisiteMessage(prerequisite,true),textWidth);
            int shown=Math.min(lines.size(),capacity);
            int y=notice.y()+(notice.h()-shown*line)/2;
            for(int i=0;i<shown;i++)com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,lines.get(i),left,y+i*line,theme.muted(),false);
            renderIcon(g,prerequisite,iconX,notice.y()+(notice.h()-icon)/2,icon);
            var price=translate("study_gpu_cost",dollars(menu.studyFee(researchId)));
            int start=notice.y()+notice.h(),end=DIALOG.studyCancelBox(p).y();
            int priceY=ShopStudyPriceLayout.center(start,end,GamblingTheme.AMOUNT_FRAME_HEIGHT);
            if(priceY>=start&&priceY+GamblingTheme.AMOUNT_FRAME_HEIGHT<=end)
                drawStudyAmountChip(g,notice,priceY,price,theme.text());
            button(g,"cancel",DIALOG.studyCancelBox(p),Component.translatable("gui.cancel"),mx,my,false,true);
            if(notice.has(mx,my))g.setTooltipForNextFrame(font,message,mx,my);
            return;
        }
        if(cashOnlyStudy(quote)){
            Component cost=quote==null?translate("study_price_unavailable"):
                    translate("study_gpu_cost",dollars(quote.fee()));
            boolean insufficient=quote!=null&&menu.balance().compareTo(quote.fee())<0;
            Component status=quote==null?Component.empty():translate(insufficient
                    ?"insufficient":cash?"study_method_ready":"study_price_unavailable");
            int statusInk=insufficient?theme.negative():cash?theme.positive():theme.muted();
            drawFramedStudyMethod(g,DIALOG.videoCardPaymentBox(p),translate("study_gpu_button"),
                    cost,status,statusInk,cash&&!pending,mx,my,theme);
            fitHeight(g,translate("study_gpu_no_item"),labelX,labelRight,DIALOG.studyPriceBox(p).y(),
                    8,theme.muted(),1);
            button(g,"cancel",DIALOG.studyCancelBox(p),pending?translate("study_wait"):Component.translatable("gui.cancel"),mx,my,false,!pending);
            return;
        }
        boolean stack=menu.canConfirmStackStudy(quote);
        int max=menu.studyStackSize(quote),owned=menu.studyStackAvailable(quote);
        Component cashCost=quote==null?translate("study_price_unavailable"):translate("study_sample_plus",dollars(quote.fee()));
        boolean insufficient=quote!=null&&menu.balance().compareTo(quote.fee())<0;
        Component cashStatus=quote==null?Component.empty():translate(insufficient?"insufficient":cash?"study_method_ready":"study_one_missing");
        int cashInk=insufficient?theme.negative():cash?theme.positive():theme.muted();
        drawStudyMethod(g,DIALOG.studyMethodBox(p,false),"study_cash",translate("study_method_cash"),cashCost,cashStatus,cashInk,cash&&!pending,mx,my,theme);
        Component stackCost=max>1?translate("study_stack_price",max):translate("study_stack_unavailable");
        Component stock=max>1?translate("study_owned",Math.min(owned,max),max):Component.empty();
        int stockInk=max<=1?theme.muted():owned>=max?theme.positive():theme.negative();
        drawStudyMethod(g,DIALOG.studyMethodBox(p,true),"study_stack",translate("study_method_stack"),stackCost,stock,stockInk,stack&&!pending,mx,my,theme);
        int offerId=quote==null?detail.serverId():quote.offerId();
        if(offerId>=0&&offerId<menu.offers().size()){
            var offer=menu.offers().get(offerId);
            String nextPrice=dollars(offer.cents());
            Component price=offer.stack().getCount()==1?translate("study_future_price",nextPrice):
                    translate("study_future_bundle",offer.stack().getCount(),nextPrice);
            Rect priceCard=DIALOG.studyPriceBox(p);
            if(priceCard.y()+priceCard.h()<=DIALOG.studyCancelBox(p).y()){
                EconomyStyle.panel(g,priceCard.x(),priceCard.y(),priceCard.w(),priceCard.h(),theme.inset(),theme.border());
                drawStudyValue(g,price,priceCard.x()+8,priceCard.right()-8,
                        priceCard.y()+(priceCard.h()-font.lineHeight)/2,theme.text());
            }
        }
        button(g,"cancel",DIALOG.studyCancelBox(p),pending?translate("study_wait"):Component.translatable("gui.cancel"),mx,my,false,!pending);
    }

    private void drawStudyValue(GuiGraphicsExtractor g,Component text,int left,int right,int y,int ink){
        int measured=font.width(text),available=right-left;
        if(measured<=0||available<=0)return;
        float scale=Math.min(1f,(float)available/measured);
        g.pose().pushMatrix();
        try{
            g.pose().translate((float)(left+(available-measured*scale)/2f),(float)(y+(font.lineHeight-font.lineHeight*scale)/2f));
            g.pose().scale((float)(scale),(float)(scale));
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,text,0,0,ink,false);
        }finally{g.pose().popMatrix();}
    }

    private void drawStudyAmountChip(GuiGraphicsExtractor g,Rect bounds,int y,Component cost,int ink){
        int pad=GamblingTheme.AMOUNT_FRAME_PADDING;
        int widest=Math.max(1,bounds.w()-12);
        int width=ShopStudyPriceLayout.paddedWidth(font.width(cost),pad,widest);
        int x=ShopStudyPriceLayout.center(bounds.x(),bounds.right(),width);
        int h=GamblingTheme.AMOUNT_FRAME_HEIGHT;
        GamblingTheme.economyAmountFrame(g,x,y,width);
        drawStudyValue(g,cost,x+pad,x+width-pad,y+(h-font.lineHeight)/2,ink);
    }

    private void drawFramedStudyMethod(GuiGraphicsExtractor g,Rect box,Component title,Component cost,Component status,
                                      int statusInk,boolean enabled,int mx,int my,EconomyStyle.Palette theme){
        String key="study_cash";
        int h=GamblingTheme.AMOUNT_FRAME_HEIGHT,line=font.lineHeight;
        int faceBottom=box.y()+box.h()-EconomyStyle.buttonDepth(box.w(),box.h());
        int color=paintButton(g,key,box,mx,my,false,enabled);
        int shift=Math.round(controlOffset(key,box,enabled));
        int gap=ShopStudyPriceLayout.rowGap(faceBottom-box.y(),line,h);
        if(gap<0){
            drawStudyMethodContent(g,box,title,cost,status,statusInk,enabled,color,shift,theme);
            return;
        }
        boolean hasStatus=font.width(status)>0;
        int group=line+gap+h+(hasStatus?line+gap:0);
        int top=ShopStudyPriceLayout.center(box.y(),faceBottom,group)+shift;
        drawStudyValue(g,title,box.x()+6,box.right()-6,top,color);
        drawStudyAmountChip(g,box,top+line+gap,cost,enabled?theme.positive():theme.text());
        if(hasStatus)drawStudyValue(g,status,box.x()+6,box.right()-6,top+line+2*gap+h,statusInk);
    }

    private void drawStudyMethod(GuiGraphicsExtractor g,Rect box,String key,Component title,Component cost,Component status,
                                 int statusInk,boolean enabled,int mx,int my,EconomyStyle.Palette theme){
        int color=paintButton(g,key,box,mx,my,false,enabled);
        drawStudyMethodContent(g,box,title,cost,status,statusInk,enabled,color,
                Math.round(controlOffset(key,box,enabled)),theme);
    }

    private void drawStudyMethodContent(GuiGraphicsExtractor g,Rect box,Component title,Component cost,Component status,
                                        int statusInk,boolean enabled,int color,int shift,EconomyStyle.Palette theme){
        g.pose().pushMatrix();
        try{
            g.pose().translate((float)(0),(float)(shift));
            int line=font.lineHeight,face=box.h()-EconomyStyle.buttonDepth(box.w(),box.h());
            int left=box.x()+4,right=box.right()-4,available=right-left;
            int width=font.width(status),statusRows=width>0?1:0;
            List<FormattedCharSequence> wrapped=null;
            if(width>available&&available>0&&face>=4*line+2){
                var split=font.split(status,available);
                if(split.size()==2){wrapped=split;statusRows=2;}
            }
            int gap=ShopStudyPriceLayout.textGap(face,line,statusRows);
            int top=box.y()+ShopStudyPriceLayout.textTop(face,line,statusRows);
            fitHeight(g,title,left,right,top,line,color,1);
            drawStudyValue(g,cost,left,right,top+line+gap,enabled?theme.positive():theme.text());
            if(statusRows>0){
                int y=top+2*(line+gap);
                if(wrapped==null)drawStudyValue(g,status,left,right,y,statusInk);
                else for(var row:wrapped){
                    com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,row,left+(available-font.width(row))/2,y,statusInk,false);
                    y+=line;
                }
            }
        }finally{g.pose().popMatrix();}
    }

    private void drawQuantitySlider(GuiGraphicsExtractor g,Rect slider,Component label){
        int height=Math.min(slider.h(),GamblingTheme.MINES_SLIDER_HEIGHT);
        int y=slider.y()+(slider.h()-height)/2;
        var readable=font.width(label)<=slider.w()-4?label:Component.literal(boundedText(label.getString(),slider.w()-4));
        GamblingTheme.drawMinesSlider(g,font,slider.x(),y,slider.w(),height,readable,(quantity-1)/63.0,true);
    }

    private void renderDetails(GuiGraphicsExtractor g,int mx,int my){
        var palette=EconomyStyle.theme();
        Rect p=detailBox(),bar=DIALOG.sliderBox(p);
        g.pose().pushMatrix();
        g.nextStratum();
        if(isStudyDialog()){
            g.fill(0,0,width,height,palette.light()?EconomyStyle.alpha(palette.text(),84):0x99000000);
            if(palette.light()){
                EconomyStyle.window(g,p.x(),p.y(),p.w(),p.h());
            }else{
                EconomyStyle.panel(g,p.x()-2,p.y()+2,p.w()+4,p.h()+4,0x44000000,0);
                EconomyStyle.panel(g,p.x(),p.y()+3,p.w(),p.h(),0x60000000,0);
            }
            int edge=palette.light()?EconomyStyle.mix(palette.border(),palette.accent(),.16f)
                    :EconomyStyle.mix(palette.border(),palette.text(),.55f);
            EconomyStyle.panel(g,p.x(),p.y(),p.w(),p.h(),palette.panel(),edge);
            renderStudy(g,p,palette,mx,my);
            renderDialogFocus(g,p,palette);
            g.pose().popMatrix();
            return;
        }
        g.fill(0,0,width,height,palette.light()?EconomyStyle.alpha(palette.text(),62):0x77000000);
        EconomyStyle.window(g,p.x(),p.y(),p.w(),p.h());
        var stack=detail.offer().stack();
        boolean headerIcon=p.h()>=137;
        if(headerIcon)renderIcon(g,stack,p.x()+12,p.y()+8,16);
        fit(g,stack.getHoverName(),p.x()+(headerIcon?32:10),p.right()-10,
                p.y()+(p.h()<113?5:9),palette.text(),1);
        int units=stack.getCount()*quantity;
        Component qty=stack.getCount()==1?translate("quantity",quantity):translate("packs",quantity,units);
        drawQuantitySlider(g,bar,qty);
        // All presets share this frame's inventory. Click handlers still validate live capacity.
        int capacity=LaptopMenu.inventoryCapacity(inventory,stack);
        for(int i=0;i<PRESETS.length;i++)
            button(g,"preset"+i,DIALOG.presetBox(p,i),Component.literal(Integer.toString(PRESETS[i])),
                    mx,my,quantity==PRESETS[i],affordable(detail,PRESETS[i])&&capacity>=stack.getCount()*PRESETS[i]);
        BigInteger exactTotal=cost(detail,quantity);
        var totalTone=ShopPurchasePreview.tone(true,menu.balance(),exactTotal);
        boolean money=totalTone==ShopPurchasePreview.Tone.AFFORDABLE,space=capacity>=units;
        var total=translate("total",dollars(exactTotal));
        var rows=DIALOG.purchaseRows(p);
        int pillW=Math.min(p.w()-2*ShopDialogGeometry.DETAIL_INSET,Math.max(108,font.width(total)+20));
        boolean warning=!money||!space;
        int groupY=rows.totalY(warning?font.lineHeight:0);
        Rect pill=new Rect(p.x()+(p.w()-pillW)/2,p.y()+groupY,pillW,rows.totalH());
        EconomyStyle.panel(g,pill.x(),pill.y(),pill.w(),pill.h(),palette.inset(),palette.border());
        fit(g,total,pill.x()+7,pill.right()-7,pill.y()+(pill.h()-font.lineHeight)/2,
                switch(totalTone){
                    case AFFORDABLE->palette.positive();
                    case UNAFFORDABLE->palette.negative();
                    case UNKNOWN->palette.muted();
                },1);
        if(warning){
            int warnY=pill.y()+pill.h()+1;
            fitHeight(g,translate(money?"no_space":"insufficient"),p.x()+ShopDialogGeometry.DETAIL_INSET,p.right()-ShopDialogGeometry.DETAIL_INSET,
                    warnY,font.lineHeight,palette.negative(),1);
        }
        button(g,"cancel",DIALOG.cancelBox(p),Component.translatable("gui.cancel"),mx,my,false,true);
        button(g,"buy",DIALOG.buyBox(p),translate("buy"),mx,my,true,money&&space);
        renderDialogFocus(g,p,palette);
        g.pose().popMatrix();
    }

    @Override protected void extractLabels(GuiGraphicsExtractor g,int x,int y){}

    // Expose the full panel to JEI and other Forge HUD overlays without becoming dependent on them.
    // Native overlay bounds describe the visible panel, not the smaller inventory inside it.
    @Override public int getLeftPos(){return outerLeft();}
    @Override public int getTopPos(){return panelY;}
    @Override public int getImageWidth(){return right()-outerLeft();}
    @Override public int getImageHeight(){return panelHeight;}

    @Override protected boolean hasClickedOutside(double x,double y,int left,int top){
        return x<outerLeft()||x>=right()||y<panelY||y>=bottom();
    }

    @Override protected void extractTooltip(GuiGraphicsExtractor g,int x,int y) {}

    @Override public void extractRenderState(GuiGraphicsExtractor g,int x,int y,float partial){
        if(historyOpen){extractBlurredBackground(g);renderHistory(g,x,y,partial);return;}
        if(bulkCandidate>=0&&Util.getMillis()-bulkStarted>=BULK_CLICK_MS)clearBulkGesture();
        updateOffers();
        refreshMiningVisibility();
        refreshLearnedOrder();
        long now=System.nanoTime();
        gridPosition.update(scrollRow,maxScroll(),now);
        categoryPosition.update(categoryOffset,maxCategoryOffset(),now);
        updateStudyDialog();
        collectCreditedSales();
        boolean modal=hasDialog();
        // Keep the toolbar beneath the modal scrim; only suspend input, hover and global widget tooltips.
        if(closeButton!=null){
            closeButton.active=!modal&&menu.getCarried().isEmpty();
            closeButton.setTooltip(modal?null:closeTooltip);
        }
        if(studyFilterButton!=null){
            studyFilterButton.active=!modal;
            studyFilterButton.setTooltip(modal?null:studyFilterTooltip);
        }
        
        extractBlurredBackground(g);
        EconomyStyle.worldBackdrop(g,width,height);
        renderBg(g,partial,x,y);
        super.extractRenderState(g,x,y,partial);
        var balanceBounds=drawHeader(g);
        if(minecraft==null||minecraft.gui.screen()!=this)return;
        if(modal){
            // The title and balance belong to the background, not the modal layer.
            
            g.nextStratum();
            renderDetails(g,x,y);
            return;
        }
        if(balanceBounds!=null&&new Rect(balanceBounds.x(),balanceBounds.y(),balanceBounds.w(),balanceBounds.h()).has(x,y)){
            g.setTooltipForNextFrame(font,Component.literal(balanceBadge.exactAmount()+" USDT"),x,y);
            return;
        }
        if(historyBox().has(x,y)){g.setTooltipForNextFrame(font,translate("history"),x,y);return;}
        if(search!=null&&searchBox().has(x,y)&&!search.isFocused()){
            g.setTooltipForNextFrame(font,translate("search_help"),x,y);
            return;
        }
        if(compactCategoryRail()&&categoryWidth()>0&&categoryToggle().has(x,y)){
            g.setTooltipForNextFrame(font,translate("category_menu"),x,y);
            return;
        }
        if(categoryWidth()>0&&categoryRailVisible()&&categoryArea().has(x,y)){
            for(int i=0;i<visibleCategories();i++)if(categoryHit(i,x,y)){
                g.setTooltipForNextFrame(font,categories.get(categoryPosition.first()+i).name(),x,y);
                return;
            }
            return;
        }
        if(sortBox().has(x,y)){
            g.setTooltipForNextFrame(font,translate("sort_shortcut"),x,y);
            return;
        }
        int pointedTile=tileAt(x,y);
        if(pointedTile>=0){
            Entry item=entry(pointedTile);
            ItemStack stack=item.offer().stack();
            if(minecraft!=null){
                var tooltip=new ArrayList<>(getTooltipFromItem(minecraft,stack));
                if(stack.getCount()>1||!tileContent().priceVisible()){
                    String price=dollars(item.cardCents());
                    tooltip.add(item.cardUnits()==1?translate("study_future_price",price)
                            :translate("study_future_bundle",item.cardUnits(),price));
                }
                if(menu.offerBlocked(item.serverId()))tooltip.add(translate("mining_disabled").copy().withStyle(net.minecraft.ChatFormatting.GRAY));
                else if(menu.isStudied(item.serverId())){
                    boolean unit=item.unitCents().signum()>0;
                    if(ShopPurchasePreview.tone(true,menu.balance(),item.cardCents())==ShopPurchasePreview.Tone.UNAFFORDABLE)
                        tooltip.add(Component.empty().append(translate("insufficient")).withStyle(net.minecraft.ChatFormatting.RED));
                    if(unit)tooltip.add(translate("quick_clicks"));
                    if(item.offer().cents().signum()>0&&stack.getCount()<=Math.min(64,stack.getMaxStackSize()))
                        tooltip.add(translate("quick_shift"));
                    tooltip.add(translate(unit?"quick_quantity":"quick_bundle"));
                }
                g.setTooltipForNextFrame(font,tooltip,stack.getTooltipImage(),stack,x,y);
            }else g.setTooltipForNextFrame(font,stack,x,y);
            return;
        }
        if(depositBox().has(x,y)&&menu.deposited().isEmpty()){
            g.setTooltipForNextFrame(font,translate("deposit_help"),x,y);
            return;
        }
        if(depositAutoBox().has(x,y)){
            g.setTooltipForNextFrame(font,List.of(translate(menu.isAutoDeposit()?"auto_on":"auto_off"),
                    translate("auto_scope"),translate("auto_rule"),translate("auto_no_leftovers")),
                    java.util.Optional.empty(),x,y);
            return;
        }
        if(depositActionBox().has(x,y)&&!menu.deposited().isEmpty()){
            ItemStack stack=menu.deposited();
            if(MiningEquipmentTrade.blocked(stack,menu.miningEquipmentEnabled())){g.setTooltipForNextFrame(font,translate("mining_disabled"),x,y);return;}
            BigInteger unit=menu.depositUnitPrice();
            var research=menu.quoteDepositStudy();
            if(research!=null){
                int required=menu.studyStackSize(research);
                var cost=dollars(research.fee());
                g.setTooltipForNextFrame(font,required>1?translate("deposit_study_help",cost,required)
                        :translate("deposit_study_sample_only",cost),x,y);
            }else if(unit.signum()>0&&!menu.depositStudied())
                g.setTooltipForNextFrame(font,translate("study_required"),x,y);
            else if(unit.signum()>0)
                g.setTooltipForNextFrame(font,translate("deposit_sell_quote",stack.getCount(),
                        dollars(unit.multiply(BigInteger.valueOf(stack.getCount())))),x,y);
            else g.setTooltipForNextFrame(font,translate(ShopSaleEligibility.damaged(stack)?"damaged_not_for_sale":"deposit_no_price"),x,y);
            return;
        }
        super.extractTooltip(g,x,y);
    }
}
