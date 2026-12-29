package com.sss.cryptoexchange.client;

import com.sss.cryptoeconomy.NumericInput;
import com.sss.cryptoexchange.CryptoExchange;
import com.sss.cryptoexchange.economy.ExchangeRates;
import com.sss.cryptoexchange.economy.SpotMath;
import com.sss.cryptoexchange.economy.MarketAsset;
import com.sss.cryptoexchange.economy.FuturesMath;
import com.sss.cryptoexchange.network.ExchangeWire;
import com.sss.cryptoexchange.economy.TransferTerms;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import com.sss.cryptoexchange.economy.ExchangeMenu;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.world.entity.player.Inventory;
import com.mojang.blaze3d.platform.InputConstants;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleConsumer;
import java.util.function.Function;

import com.sss.cryptoeconomy.client.EconomyStyle;
import com.sss.gambling.GamblingTheme;

import static com.sss.cryptoexchange.client.CompactAmounts.USDT_SUFFIX;
import static com.sss.cryptoexchange.client.ExchangePreferences.*;
import static com.sss.cryptoexchange.client.ExchangeTheme.*;
import static com.sss.cryptoexchange.network.ExchangeWire.Query;

public final class ExchangeScreen extends Screen implements MenuAccess<ExchangeMenu>, com.sss.cryptoeconomy.client.UiEditBridge.Page, com.sss.cryptoeconomy.client.ShopIconResolution{
    private enum Lower { POSITIONS, ORDERS }
    private record Choice(Component label, Runnable action, int color, boolean serverChoice) {
        Choice(Component label, Runnable action, int color) { this(label, action, color, false); }
    }
    private long confirmationReadyAt;
    private long lastAccountRequest;
    private boolean accountRequested, accountRefreshQueued;
    private static final long ACCOUNT_REFRESH_GAP = java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(
            com.sss.cryptoexchange.economy.ExchangeQueries.QUERY_COOLDOWN_MS + 50L);
    private boolean choiceReady(Choice choice) {
        return !choice.serverChoice() || System.nanoTime() - confirmationReadyAt >= 0;
    }
    private record PickerTarget(Area area, MarketAsset asset) {}
    private record Dialog(Component description, List<Choice> choices, Function<String, String> inputAction) {}

    private static final int MARKET_ROW = 27, MARKET_DRAWER_CHROME = 44;
    private static final int HEADER_TOP = EconomyStyle.HEADER_TOP, HEADER_GAP = 8, HEADER_RIGHT_INSET = EconomyStyle.HEADER_RIGHT;
    private static final int HEADER_DIVIDER_Y = ExchangeSimpleLayout.HEADER_DIVIDER_Y;
    private static final int SECTION_CONTROL_INSET = com.sss.cryptoeconomy.LaptopLayoutGrid.PAD, SECTION_CONTROL_HEIGHT = 18,
            SECTION_CONTROL_GAP = com.sss.cryptoeconomy.LaptopLayoutGrid.GAP;
    private static final int CHART_TOOL_TOP = SECTION_CONTROL_INSET, CHART_TOOL_HEIGHT = 16;
    private static final int CHART_TOOL_ROW = CHART_TOOL_HEIGHT + 3, CHART_TOOL_BOTTOM = 4;
    private static final int HEADER_CONTROL_HEIGHT = EconomyStyle.HEADER_HEIGHT,
            HEADER_CLOSE_WIDTH = EconomyStyle.HEADER_CLOSE_WIDTH, HEADER_CLOSE_GAP = EconomyStyle.HEADER_GAP;
    private static final long QUOTE_TTL = 10_000_000_000L;
    private static final String KEY = "gui.crypto_exchange.";
    private static String usdtPreview(BigDecimal amount) {
        return amount == null ? "-" : CompactAmounts.moneyFull(amount) + " USDT";
    }

    private static final Identifier LOGO = Identifier.fromNamespaceAndPath(CryptoExchange.RESOURCE_ID, "textures/gui/logo.png");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter HISTORY_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());
    private static final String[] HISTORY_HEADERS = {"history_date", "history_type", "history_action", "history_currency", "history_amount"};
    private static final int[] HISTORY_COLUMNS = {0, 24, 43, 68, 78, 100};
    private final ExchangeMenu exchangeMenu;
    private final int menu;
    private final ExchangeChart chart = new ExchangeChart();
    private final PortfolioRing portfolioRing = new PortfolioRing();
    private boolean closing, returnToLaptop, homeRequestSent;
    private final ExchangeChart.ChartText chartText = new ExchangeChart.ChartText() {
        @Override public int width(String value) { return textWidth(value, false); }
        @Override public boolean modernFont() { return false; }
        @Override public void draw(GuiGraphicsExtractor graphics, String value, int x, int y, int maxWidth, int color) {
            fitText(graphics, value, x, y, maxWidth, color);
        }
    };
    private final java.util.Map<Area, Double> directButtonHover = new java.util.HashMap<>();
    private final java.util.Set<Area> drawnDirectButtons = new java.util.HashSet<>();
    private int portfolioPeriod = 3;
    private PortfolioAnalytics.Market statisticsMarket = PortfolioAnalytics.Market.ALL;
    private int statisticsPeriod = 4;
    private int portfolioHistoryAt;
    private com.sss.mining.MiningStatistics.Summary miningStats;
    private List<ExchangeWire.ShopTotals> shopStats=List.of();
    private boolean portfolioHistoryLoaded;
    private List<ExchangeWire.History> portfolioHistory = List.of();
    private PortfolioAnalytics.Summary statisticsSummary;
    private int distributionScroll, spotAssetScroll, futuresAssetScroll, spotOrderScroll, futuresOrderScroll;
    private boolean expandedPortfolioLists;
    private ExchangeWire.Holding detailHolding;
    private ExchangeWire.Position detailPosition;
    private boolean editingFuturesOrder;
    private record PortfolioTarget(Area area, Runnable action) {}
    private final List<PortfolioTarget> portfolioTargets = new ArrayList<>();
    private enum ListPane { MARKETS, ORDERS, POSITIONS, HISTORY, ASSETS, FUTURES_ASSETS, SPOT_PORTFOLIO_ORDERS, FUTURES_PORTFOLIO_ORDERS, STATISTICS, LEGEND, CURRENCIES, MODAL }
    private final EnumMap<ListPane, ListScroll> scrollBars = new EnumMap<>(ListPane.class);
    private final List<ListScroll> visibleLists = new ArrayList<>();
    private record ClosingOrder(ExchangeWire.Order row, int index, boolean futures, long started) {}
    private String pendingCancel;
    private int pendingCancelSince, pendingOrderIndex;
    private ExchangeWire.Order pendingOrder;
    private boolean cancelAcknowledged, pendingFutures;
    private ClosingOrder closingOrder;
    private Area orderBody;
    private final List<OrderTarget> orderTargets = new ArrayList<>();
    private record OrderTarget(ExchangeWire.Order order, Area row, Area cancel) {}
    private record PositionTarget(String id, Area row, Area close) {}
    private final List<PositionTarget> positionTargets = new ArrayList<>();
    private Area positionBody;
    private static final String[] POSITION_HEADINGS = {"table_asset", "direction", "leverage", "margin",
            "size_label", "entry", "liquidation", "P&L", "close"};
    private static final int[] POSITION_COLUMNS = {0, 8, 22, 29, 42, 57, 71, 87, 100};
    private final java.util.Map<String, Double> orderHover = new java.util.HashMap<>();
    private static final int ORDER_ROW = 19;
    private static final int[] ORDER_COLUMNS = {0, 10, 35, 60, 75, 85, 100};
    private final EnumMap<MarketAsset, ExchangeWire.Quote> spot = new EnumMap<>(MarketAsset.class);
    private final EnumMap<MarketAsset, ExchangeWire.Quote> future = new EnumMap<>(MarketAsset.class);
    private ExchangePreferences prefs = ExchangePreferences.load();
    private ExchangeWire.Account account;
    private ExchangeWire.Health health;
    private List<ExchangeWire.History> history = List.of();
    private List<ExchangeWire.Holding> ownedAssets = List.of();
    private final List<PickerTarget> marketPickerTargets = new ArrayList<>();
    private final List<PickerTarget> currencyPickerTargets = new ArrayList<>();
    private Tab tab = prefs.currentTab();
    private static final Tab[] SIMPLE_TABS = {Tab.PORTFOLIO,Tab.HISTORY,Tab.SETTINGS};
    private int simpleWalletScroll, simplePicker;
    private final WalletFrameCache simpleWalletData = new WalletFrameCache();
    private boolean simpleTradeForm, simpleTradeFromChart;
    private java.util.function.Predicate<String> localSettingInput;
    private SimpleRange simpleRange=SimpleRange.DAY;
    private Sort sort = Sort.NAME;
    private Lower lower = Lower.ORDERS;
    private HistoryFilter filter = HistoryFilter.ALL;
    private Area window, quoteBar, chartPanel, chartPlot, trade, lowerPanel, content;
    private ExchangeField amount, threshold, stop, take, search, modalInput, modalSecond, spotTotal;
    private boolean spotByTotal, updatingSpot;
    private String spotTotalText = "";
    private AbstractButton drawerSort;
    private AbstractSliderButton modalSlider;
    private enum CashForm { NONE, TRANSFER }
    private CashForm cashForm = CashForm.NONE;
    private MarketAsset transferAsset, modalCoin;
    private ExchangeWire.Order editingOrder;
    private boolean currencyPicker;
    private int currencyScroll, modalScroll;
    private boolean assetDetails, leverageForm, settingsMenu;
    private String candleState = "WAITING";
    private boolean chartDrag, chartMoved, axisMoved;
    private ExchangeChart.ScaleAxis axisDrag;
    private double axisStart;
    private record AxisClick(ExchangeChart.ScaleAxis axis, long time, double x, double y) {}
    private AxisClick lastAxisClick;
    private final double[] marketHover = new double[MarketAsset.values().length];
    private final double[] favoriteGlow = new double[MarketAsset.values().length];
    private double frameStep;
    private static final int PROTECTION_HEIGHT = 44, PANEL_GAP = 6;
    private static final int FUTURES_PREVIEW_HEIGHT = 91, MIN_FUTURES_PREVIEW_HEIGHT = 63;
    private static final int CARD_FRAME = 0xff494060;
    private int leverageThumb, protectionY, futuresControlsBottom;
    private BigDecimal stopReturn, takeReturn, modalReturn;
    private boolean updatingProtection, protectionForm, protectionForStop;
    private ExchangeWire.Position protectingPosition;
    private static final String[] STOP_OPTIONS = {"-0.01", "-0.05", "-0.1", "-0.25", "-0.5"};
    private static final String[] TAKE_OPTIONS = {"0.1", "0.25", "0.5", "1", "2"};
    private record FutureInput(BigDecimal margin, BigDecimal entry, int leverage, boolean longSide) {}
    private FutureInput previewInput;
    private FuturePreview cachedPreview;
    private static final BigDecimal MIN_TRADE_USDT = BigDecimal.valueOf(5);
    private record TradeLimit(BigDecimal inputCap, BigDecimal coinCap, boolean exceeded, boolean canSubmit) {}
    private static final TradeLimit UNKNOWN_LIMIT = new TradeLimit(null, null, false, false);
    private TradeLimit tradeLimit = UNKNOWN_LIMIT;
    private record FuturePreview(BigDecimal margin, BigDecimal entry, BigDecimal size,
                                 BigDecimal quantity, BigDecimal liquidation, boolean longSide) {}
    private Area usdtBadge, tradeSubmitArea;
    private final GamblingTheme.UsdtBadge balanceDisplay = new GamblingTheme.UsdtBadge();
    private Dialog dialog;
    private boolean welcome;
    private int focusedModalChoice = -1;
    private final java.util.Map<Area, EconomyStyle.Motion> buttonMotion = new java.util.HashMap<>();
    private final java.util.Map<Area,String> navigationKeys=new java.util.HashMap<>();
    private final com.sss.cryptoeconomy.client.MenuNavigationPress navigation=new com.sss.cryptoeconomy.client.MenuNavigationPress(()->minecraft!=null&&minecraft.gui.screen()==this);
    private boolean navigationAvailable(){return valid()&&!closing&&!welcome&&dialog==null;}
    private Runnable navigationAction(Area area,String key,Runnable action){
        navigationKeys.put(area,key);
        return ()->navigation.request(key,this::navigationAvailable,action);
    }

    // Header controls are rebuilt by switchTab; their brief press must outlive the widgets.
    private final java.util.EnumMap<Tab, EconomyStyle.Motion> tabMotion = new java.util.EnumMap<>(Tab.class);
    private Component statusText, modalError;
    private int statusUntil, tick, historyRetryAt, loadedPortfolioPeriod;
    private boolean accountUnavailable, historyLoaded, historyUnavailable;
    private boolean buying = true, fullscreen, drawer, candlePending, portfolioStats;
    private int candleRequested, lastChart, drawerScroll, bodyScroll, saveAt;
    private long drawerTime = System.nanoTime(), spotNanos, futuresNanos;
    private double drawerProgress;
    private String kind = "market", selectedPosition, selectedOrder, searchText = "", amountText = "";
    private String thresholdText = "", stopText = "", takeText = "";
    private Component exactTooltip;
    private Component historyTooltip;
    // Internal presentation tag: only authoritative numeric fields, never player/building names.
    private static final String HISTORY_MONEY_STYLE = "crypto_exchange:history_amount";
    private int mouseX, mouseY;
    private List<MarketAsset> drawerRows;

    ExchangeScreen(ExchangeMenu menu, Inventory inventory, Component title) {
        super(title);
        this.exchangeMenu = menu;
        this.menu = menu.containerId;
        restoreViewDetails();
    }

    private void restoreViewDetails() {
        simpleRange=prefs.simpleRange; sort=prefs.sort; filter=prefs.historyFilter;
        portfolioPeriod=prefs.portfolioPeriod; statisticsPeriod=prefs.statisticsPeriod;
        statisticsMarket=prefs.statisticsMarket; portfolioStats=prefs.portfolioStats;
        lower=futures()?Lower.POSITIONS:Lower.ORDERS;
        restoreTradeSelectors();
    }

    private void restoreTradeSelectors(){
        buying=futures()?prefs.futuresBuying:prefs.spotBuying;
        kind=simpleMode() || staticMarket() ? "market"
                : ExchangePreferences.validKind(futures()?prefs.futuresKind:prefs.spotKind,futures(),buying);
    }

    private void rememberView() {
        prefs.visit(tab); prefs.simpleRange=simpleRange; prefs.sort=sort; prefs.historyFilter=filter;
        prefs.portfolioPeriod=portfolioPeriod; prefs.statisticsPeriod=statisticsPeriod;
        prefs.statisticsMarket=statisticsMarket; prefs.portfolioStats=portfolioStats;
        if (trading()) {
            if (futures()) prefs.futuresBuying=buying; else prefs.spotBuying=buying;
            if (!simpleMode() && !staticMarket()) {
                if (futures()) prefs.futuresKind=kind; else prefs.spotKind=kind;
            }
        }
    }

    @Override public ExchangeMenu getMenu() { return exchangeMenu; }

    static net.minecraft.network.chat.MutableComponent label(String suffix, Object... args) { return Component.translatable(KEY + suffix, args); }
    ExchangePreferences preferences() { return prefs; }

    @Override
    protected void init() {
        navigation.cancel();
        if (minecraft.player == null) return;
        welcome = prefs.advancedView && !prefs.welcomed.contains(minecraft.player.getUUID().toString());
        rememberForm();
        layout();
        buildWidgets();
        if (cashForm != CashForm.NONE) createCashFields(modalInput == null ? "" : modalInput.getValue(),
                modalSecond == null ? "" : modalSecond.getValue());
        else if (editingOrder != null || dialog != null && dialog.inputAction() != null) createModalInput();
        if (modalSlider != null) createLeverageSlider();
        if (tick == 0) {
            if (tab == Tab.HISTORY && !historyLoaded && historyRetryAt == 0) requestHistory();
            request(Query.QUOTES, 0);
            request(Query.ACCOUNT, 0);
        }
    }

    private void layout() {
        buttonMotion.clear();
        axisDrag = null;
        lastAxisClick = null;
        chartDrag = false;
        chart.clearLevelHits();
        int w = simpleMode()?com.sss.gambling.GamblingTheme.standardWindowWidth(width):Math.min(1100,(int)(width*.95));
        int h = simpleMode()?ExchangeSimpleLayout.tallWindowHeight(height,com.sss.gambling.GamblingTheme.standardWindowHeight(height)):Math.min(660,(int)(height*.92));
        window = new Area((width - w) / 2, (height - h) / 2, w, h);
        int quoteGap = h < 265 ? 4 : 6;
        content = box(ExchangeSimpleLayout.contentFrame(new ExchangeSimpleLayout.Box(window.x(),window.y(),w,h),simpleMode()));
        int y = content.y();
        int actionWidth = fullscreen ? 0 : Math.min(225, Math.max(96, w / 4));
        int chartWidth = content.width() - (fullscreen ? 0 : actionWidth + 6);
        int lowerMinimum = h >= 233 ? 65 : 59;
        int quoteHeight = h < 265 ? 27 : 34;
        int bottomHeight = fullscreen ? 0 : ExchangeSimpleLayout.tradingLowerHeight(
                Math.max(lowerMinimum, Math.min(101, h / 5)),content.height(),quoteHeight,quoteGap);
        quoteBar = new Area(content.x(), y, chartWidth, quoteHeight);
        chartPanel = new Area(content.x(), y + quoteHeight + quoteGap, chartWidth,
                Math.max(36, content.height() - quoteHeight - quoteGap - bottomHeight - (fullscreen ? 0 : 5)));
        int toolbar = CHART_TOOL_TOP + CHART_TOOL_HEIGHT + CHART_TOOL_BOTTOM
                + (chartPanel.width() < 288 ? CHART_TOOL_ROW : 0);
        chartPlot = new Area(chartPanel.x() + 8, chartPanel.y() + toolbar, chartPanel.width() - 15,
                Math.max(0, chartPanel.height() - toolbar - 5));
        trade = new Area(content.right() - actionWidth, y, actionWidth, content.height());
        lowerPanel = new Area(content.x(), chartPanel.bottom() + 5, chartWidth, bottomHeight);
        chart.preferredTimeSlots(simpleMode()&&trading()?simpleRange.candles:86);
        if(simpleMode()&&trading()){
            trade=box(ExchangeSimpleLayout.settings(simpleContent()));
            var coin=simpleCoinLayout();
            quoteBar=box(coin.quote());
            chartPanel=box(coin.chart());
            chartPlot=simpleTradeForm?new Area(0,0,0,0):box(coin.plot());
            lowerPanel=new Area(0,0,0,0);
        }
    }

    private void buildWidgets() {
        navigationKeys.clear();
        clearWidgets();
        visibleLists.clear();
        positionTargets.clear();
        if (trading() && shortMarketDrawer()) drawerProgress = drawer ? 1 : 0;
        amount = threshold = stop = take = search = spotTotal = null;
        drawerSort = null;
        tradeSubmitArea = null;
        int x = window.x(), y = window.y();
        var close = new Area(window.right() - HEADER_RIGHT_INSET - HEADER_CLOSE_WIDTH, y + HEADER_TOP,
                HEADER_CLOSE_WIDTH, HEADER_CONTROL_HEIGHT);
        addHeaderClose(close);
        int badgeRight = close.x() - HEADER_CLOSE_GAP;
        if(simpleMode()){
            int titleWidth=font.width(simpleTabLabel(tab));
            // Reserve the measured free header area, not an arbitrary 151-pixel balance cap.
            int titleRight=trading()?window.x()+32+titleWidth:window.x()+window.width()/2+(titleWidth+1)/2;
            int reserve=Math.min(Math.max(54,window.width()*2/3),Math.max(47,badgeRight-titleRight-6));
            usdtBadge=new Area(Math.max(window.x()+20,badgeRight-reserve),close.y(),
                    Math.max(0,Math.min(reserve,badgeRight-window.x()-20)),close.height());
            buildSimpleWidgets();
            return;
        }
        int tabStart = x + (window.width() < 480 ? 41 : Math.max(80,40+font.width(label("open"))+8));
        int tabCount = Tab.values().length, tabGap = 4;
        int tabGaps = (tabCount - 1) * tabGap;
        int remaining = Math.max(0, badgeRight - tabStart - HEADER_GAP - tabGaps);
        int desiredWallet = Math.min(274, Math.max(94, window.width() * 3 / 8));
        int walletReserve = Math.min(desiredWallet, Math.max(0, remaining - (window.width()>=480?24:13) * tabCount));
        int tabWidth = Math.min(110, (remaining - walletReserve) / tabCount);
        int badgeLeft = tabStart + tabCount * tabWidth + tabGaps + HEADER_GAP;
        usdtBadge = new Area(badgeLeft, close.y(), Math.max(0, badgeRight - badgeLeft), close.height());
        for (Tab value : Tab.values()) {
            if (tabWidth <= 0) break;
            Area tabArea=new Area(tabStart + value.ordinal() * (tabWidth + tabGap), close.y() - 1, tabWidth, 20);
            button(tabArea,label(key(value)), null, VIOLET,navigationAction(tabArea,"advanced_tab/"+value.name(),()->switchTab(value)), () -> value != Tab.FUTURES || !staticMarket(),
                    () -> tab == value, false, tabMotion.computeIfAbsent(value, ignored -> new EconomyStyle.Motion()));
        }
        if (trading()) {
            buildChartWidgets();
            if (!fullscreen) {
                buildTradeWidgets();
                if (!drawer || !shortMarketDrawer()) buildLowerWidgets();
            }
        } else if (tab == Tab.SETTINGS) {
            buildSettings();
        } else if (tab == Tab.PORTFOLIO) {
            buildPortfolio();
        } else {
            buildHistory();
        }
    }

    public String layoutPreviewPage(){return (simpleMode()?"simple-":"advanced-")+tab.name()+"-"+(buying?"buy":"sell")+(dialog==null?"":"-dialog")+(simpleTradeForm?"-trade":"")+(assetDetails?"-asset":"")+(settingsMenu?"-settings":"")+(portfolioStats?"-stats":"");}
    private boolean simpleMode(){return !prefs.advancedView;}
    private boolean compactSimpleChrome(){return window!=null&&window.height()<200;}
    private ExchangeSimpleLayout.Box simpleContent(){return new ExchangeSimpleLayout.Box(content.x(),content.y(),content.width(),content.height());}
    private static Area box(ExchangeSimpleLayout.Box area){return new Area(area.x(),area.y(),area.width(),area.height());}

    private Component simpleTabLabel(Tab value){
        return switch(value){
            case PORTFOLIO -> label("simple_wallet");
            case HISTORY -> label("simple_activity");
            case SETTINGS -> label("settings");
            default -> Component.literal(prefs.asset.displayName()+" / "+prefs.asset.name());
        };
    }

    private void updateMode(){
        navigation.cancel();
        rememberView();
        Tab destination=prefs.switchMode();
        // Open only the destination's last browsing page, never a draft/confirmation.
        simpleTradeForm=simpleTradeFromChart=spotByTotal=false;
        simplePicker=0;
        amountText=thresholdText=spotTotalText=stopText=takeText="";
        stopReturn=takeReturn=null;
        if(simpleMode()) welcome=false;
        drawer=fullscreen=false;
        drawerProgress=0;
        axisDrag=null;
        chartDrag=false;
        clearBackgroundFocus();
        scrollBars.values().forEach(ListScroll::release);
        switchTab(destination==Tab.FUTURES && staticMarket() ? Tab.SPOT : destination);
    }

    private Area advancedModeBox(){
        return box(simpleSettingsFooter().mode());
    }

    private void addModeSetting(){
        Area mode=advancedModeBox();
        button(mode,label(simpleMode()?"simple_enable_advanced":"simple_enable_basic"),
                "simple_mode_help",false,VIOLET,navigationAction(mode,"settings_mode",this::updateMode));
    }

    private void buildSimpleWidgets(){
        var nav=ExchangeSimpleLayout.navigation(simpleContent(),
                content.bottom()+ExchangeSimpleLayout.navigationGap(compactSimpleChrome()),compactSimpleChrome());
        for(int i=0;i<SIMPLE_TABS.length;i++){
            Tab dest=SIMPLE_TABS[i];
            var area=box(nav.get(i));
            if(area.width()<1)continue;
            button(area,simpleTabLabel(dest),null,VIOLET,navigationAction(area,"simple_tab/"+dest.name(),()->{
                if(dest==Tab.PORTFOLIO&&tab==dest&&simplePicker!=0){simplePicker=0;simpleWalletScroll=0;refreshWidgets();}
                else switchTab(dest);
            }),()->true,()->tab==dest||dest==Tab.PORTFOLIO&&trading(),false,
                    tabMotion.computeIfAbsent(dest,ignored->new EconomyStyle.Motion()));
        }
        if(tab==Tab.PORTFOLIO)buildSimpleWallet();
        else if(tab==Tab.HISTORY)buildHistory();
        else if(tab==Tab.SETTINGS)buildSimpleSettings();
        else if(simpleTradeForm)buildSimpleTrade();
        else buildSimpleChart();
    }

    private ExchangeSimpleLayout.SettingsFooter simpleSettingsFooter(){
        return ExchangeSimpleLayout.settingsFooter(simpleContent(),simpleMode());
    }

    private void buildSimpleSettings(){
        var footer=simpleSettingsFooter();
        if(footer.mode().width()>0&&footer.mode().height()>0){
            addModeSetting();
            button(box(footer.reset()),label("defaults"),null,false,VIOLET,this::restoreSimpleSettings);
        }
        var sections=ExchangeSimpleLayout.settingsSections(ExchangeSimpleLayout.settingsPanel(simpleContent()),!simpleMode());
        int p=ExchangeSimpleLayout.SETTINGS_PAD;
        if(sections.compact().height()>0){
            var frame=sections.compact();
            if(frame.height()>=2*p+12&&frame.width()>2*p+12)
                button(new Area(frame.x()+p,frame.y()+p,frame.width()-2*p,frame.height()-2*p),
                        label("settings"),null,false,VIOLET,this::openSimpleSettingsMenu);
            return;
        }
        if(sections.display().height()==0)return;
        var controls=ExchangeSimpleLayout.settingsControls(sections);
        var display=controls.displayToggles();
        button(box(display.get(0)),label(prefs.notifications?"notifications_on":"notifications_off"),
                null,prefs.notifications,VIOLET,()->{prefs.notifications=!prefs.notifications;refreshWidgets();});
        slider(box(controls.duration()),()->label("duration",prefs.notificationSeconds).getString(),
                (prefs.notificationSeconds-2)/8.0,v->prefs.notificationSeconds=2+(int)Math.round(v*8));

        var chart=controls.chartToggles();
        simpleChartToggle(box(chart.get(0)),"trade_markers",prefs.tradeMarkers,()->prefs.tradeMarkers=!prefs.tradeMarkers);
        simpleChartToggle(box(chart.get(1)),"chart_grid",prefs.chartGrid,()->prefs.chartGrid=!prefs.chartGrid);
        simpleChartToggle(box(chart.get(2)),"crosshair",prefs.crosshair,()->prefs.crosshair=!prefs.crosshair);
        simpleChartToggle(box(chart.get(3)),"current_price_line",prefs.currentPriceLine,
                ()->prefs.currentPriceLine=!prefs.currentPriceLine);
        for(int i=0;i<REFRESH_SECONDS.length;i++){
            int seconds=REFRESH_SECONDS[i];
            button(box(controls.rates().get(i)),Component.literal(seconds+"s"),null,
                    prefs.refreshSeconds==seconds,VIOLET,()->{prefs.refreshSeconds=seconds;refreshWidgets();});
        }
    }

    private void restoreSimpleSettings(){
        var old=prefs;
        prefs=new ExchangePreferences();
        prefs.advancedView=old.advancedView;
        // Audio has no user-facing control here; resetting visible settings must not change it.
        prefs.interfaceSounds=old.interfaceSounds;
        prefs.soundVolume=old.soundVolume;
        prefs.welcomed.addAll(old.welcomed);
        prefs.favorites.addAll(old.favorites);
        restoreViewDetails();
        refreshWidgets();
    }

    private void openSimpleSettingsMenu(){
        var choices=new ArrayList<Choice>();
        choices.add(simpleSettingChoice("notifications",prefs.notifications,()->prefs.notifications=!prefs.notifications));
        choices.add(new Choice(label("duration",prefs.notificationSeconds),()->simpleNumberSetting("duration",prefs.notificationSeconds,
                v->v>=2&&v<=10,v->prefs.notificationSeconds=v),VIOLET));
        choices.add(new Choice(label("chart_refresh"),()->simpleNumberSetting("chart_refresh",prefs.refreshSeconds,
                v->java.util.Arrays.stream(REFRESH_SECONDS).anyMatch(t->t==v),v->prefs.refreshSeconds=v),VIOLET));
        choices.add(simpleSettingChoice("trade_markers",prefs.tradeMarkers,()->prefs.tradeMarkers=!prefs.tradeMarkers));
        choices.add(simpleSettingChoice("chart_grid",prefs.chartGrid,()->prefs.chartGrid=!prefs.chartGrid));
        choices.add(simpleSettingChoice("crosshair",prefs.crosshair,()->prefs.crosshair=!prefs.crosshair));
        choices.add(simpleSettingChoice("current_price_line",prefs.currentPriceLine,()->prefs.currentPriceLine=!prefs.currentPriceLine));
        showDialog(new Dialog(label("settings"),choices,null));
        settingsMenu=true;
    }

    private Choice simpleSettingChoice(String key,boolean value,Runnable action){
        return new Choice(label(key).append(" · ").append(label(value?"on":"off")),()->{
            action.run();
            dismiss();
            refreshWidgets();
        },VIOLET);
    }

    private void simpleNumberSetting(String key,int current,java.util.function.IntPredicate valid,java.util.function.IntConsumer apply){
        prompt(label(key,current),unused->null,Integer.toString(current));
        localSettingInput=raw->{
            try{
                int value=Integer.parseInt(raw);
                if(!valid.test(value))return false;
                apply.accept(value);
                return true;
            }catch(NumberFormatException error){return false;}
        };
    }

    private void simpleChartToggle(Area box,String key,boolean active,Runnable action){
        button(box,label(key).append(" · ").append(label(active?"on":"off")),key,active,VIOLET,
                ()->{action.run();refreshWidgets();});
    }

    private void renderSimpleSettings(GuiGraphicsExtractor graphics){
        var sections=ExchangeSimpleLayout.settingsSections(ExchangeSimpleLayout.settingsPanel(simpleContent()),!simpleMode());
        if(sections.compact().height()>0){
            pixelFrame(graphics,box(sections.compact()),CARD_FRAME,CHART);
            return;
        }
        if(sections.display().height()==0)return;
        var display=box(sections.display()); var chart=box(sections.charts());
        int p=ExchangeSimpleLayout.SETTINGS_PAD;
        pixelFrame(graphics,display,CARD_FRAME,CHART);
        pixelFrame(graphics,chart,CARD_FRAME,CHART);
        pixelFrame(graphics,box(sections.refresh()),CARD_FRAME,CHART);
        text(graphics,label("notifications"),display.x()+p,display.y()+p,display.width()-2*p,TEXT,true);
        text(graphics,label("charts"),chart.x()+p,chart.y()+p,chart.width()-2*p,TEXT,true);
        var refresh=ExchangeSimpleLayout.settingsControls(sections).refreshLabel();
        text(graphics,label("chart_refresh"),refresh.x(),refresh.y(),refresh.width(),0xffffffff,true);
        if(sections.market().height()>0){
            var market=box(sections.market());
            pixelFrame(graphics,market,CARD_FRAME,CHART);
            text(graphics,label("market_data"),market.x()+p,market.y()+p,market.width()-2*p,TEXT,true);
            renderMarketSettingsStatus(graphics,market,box(ExchangeSimpleLayout.settingsMarketStatus(sections)));
        }
    }

    private void buildSimpleWallet(){
        var wallet=ExchangeSimpleLayout.wallet(simpleContent());
        var actions=wallet.actions();
        if(actions.get(0).height()<13)return;
        if(simplePicker!=0){
            button(new Area(wallet.hero().x(),actions.get(0).y(),wallet.hero().width(),actions.get(0).height()),
                    label("simple_back"),null,false,VIOLET,()->selectSimplePicker(0));
            return;
        }
        button(box(actions.get(0)),label("send"),null,false,BLUE,this::transfer);
        button(box(actions.get(1)),label("buy"),null,false,GREEN,()->selectSimplePicker(1));
        button(box(actions.get(2)),label("sell"),null,false,RED,()->selectSimplePicker(-1));
    }

    private void selectSimplePicker(int side){
        simplePicker=side;
        simpleWalletScroll=0;
        var scroll=bar(ListPane.ASSETS);
        scroll.release();
        refreshWidgets();
    }

    private void renderSimpleWallet(GuiGraphicsExtractor graphics){
        var layout=ExchangeSimpleLayout.wallet(simpleContent());
        var hero=box(layout.hero());
        var a=box(layout.assets());
        int framePad=ExchangeSimpleLayout.sectionGap(content.height());
        int inset=a.height()<36?2:framePad;
        var view=new Area(a.x()+framePad,a.y()+inset,a.width()-2*framePad,a.height()-2*inset);
        int row=layout.rowHeight();
        var data=simpleWalletData.resolve(account,spot,spotNanos,QUOTE_TTL,prefs.favorites,simplePicker,
                row,font.lineHeight,framePad,view.height()>=row+font.lineHeight+4,System.nanoTime(),System.currentTimeMillis());
        pixelFrame(graphics,hero,CARD_FRAME,CHART);
        var textLayout=ExchangeSimpleLayout.walletText(layout.hero(),font.lineHeight);
        if(simplePicker!=0&&hero.height()>=font.lineHeight+2){
            String title=label(simplePicker>0?"simple_choose_buy":"simple_choose_sell").getString();
            centerScaled(graphics,title,hero.x()+hero.width()/2,hero.y()+(hero.height()-font.lineHeight)/2,
                    hero.width()-2*ExchangeSimpleLayout.FRAME_PAD,1F,themed(simplePicker>0?GREEN:RED),false);
        }else if(simplePicker==0&&hero.height()>=15){
            var titleBox=box(textLayout.title());
            var valueBox=box(textLayout.amount());
            var hourBox=box(textLayout.hour());
            var walletValue=data.value();
            var total=walletValue.amount();
            boolean partial=walletValue.partial();
            Component title=label(partial?"simple_equity_partial":"equity_total");
            if(titleBox.height()>0) walletCentered(graphics,title,titleBox,MUTED);
                String value=total!=null?CompactAmounts.usdt(CompactAmounts.portfolioMoney(total)):"—";
                walletAmount(graphics,valueBox,value);
                if(valueBox.contains(mouseX,mouseY)||titleBox.contains(mouseX,mouseY)){
                    if(partial&&total!=null)exactTooltip=Component.literal(CompactAmounts.usdt(CompactAmounts.moneyFull(total)))
                            .append("\n").append(label("simple_equity_partial_tip"));
                    else hoverMoney(valueBox,total,USDT_SUFFIX);
                }
                if(hourBox.height()>0){
                    ExchangeWalletHour.Change change=account==null||partial?null:
                            data.hour();
                    String delta=change==null?"—":signedMoney(change.amount())+" USDT"
                            +(change.percent()==null?"":" ("+signedPercent(change.percent())+"%)");
                    walletCentered(graphics,label("simple_last_hour").append("  "+delta),hourBox,
                            change==null?MUTED:signColor(change.amount()));
                    if(change==null && hourBox.contains(mouseX,mouseY))exactTooltip=label(partial?"simple_equity_partial_tip":"simple_no_hour");
                }
        }
        if(a.height()<10||a.width()<20)return;
        pixelFrame(graphics,a,CARD_FRAME,CHART);
        var scroll=bar(ListPane.ASSETS);
        var rows=data.rows();
        visibleLists.add(scroll);
        scroll.shopStyle(true);
        var body=scroll.update(view,rows.height(),1,simpleWalletScroll,value->simpleWalletScroll=value,prefs.animationSpeed,row);
        if(rows.items().isEmpty()){
            displayDataState(graphics,body,3,account!=null,accountUnavailable,"no_spot_assets");
            return;
        }
        graphics.enableScissor(body.x(),body.y(),body.right(),body.bottom());
        try{
            for(var item:rows.items()){
                int y=body.y()+item.start()-scroll.first();
                if(y>=body.bottom())break;
                if(y+item.height()<=body.y())continue;
                if(item.entry()==null){
                    int titleY=y+item.height()-font.lineHeight-4;
                    text(graphics,label(item.pinnedHeader()?"simple_pinned":"assets"),
                            body.x(),titleY,body.width(),TEXT,true);
                    continue;
                }
                var entry=item.entry();
                MarketAsset asset=entry.asset();
                var quote=entry.data();
                var cell=new Area(body.x(),y,body.width(),row-1);
                boolean hover=body.contains(mouseX,mouseY)&&cell.contains(mouseX,mouseY);
                boolean selectable=WalletAssetOrder.selectable(simplePicker<0,entry.quantity());
                var p=EconomyStyle.theme();
                EconomyStyle.panel(graphics,cell.x(),cell.y(),cell.width(),cell.height(),
                        hover&&selectable?EconomyStyle.mix(p.panel(),p.accent(),.16f):p.panel(),0);
                int iconSize=Math.min(17,cell.height()-3);
                simpleCoinIcon(graphics,asset,cell.x()+4,cell.y()+(cell.height()-iconSize)/2,iconSize);
                int x=cell.x()+24, split=cell.x()+cell.width()*61/100;
                int right=cell.right()-framePad;
                int nameY=cell.y()+Math.max(0,(cell.height()-2*font.lineHeight)/2), detailY=nameY+font.lineHeight;
                text(graphics,Component.literal(asset.displayName()),x,nameY,split-x-4,selectable?TEXT:MUTED,true);
                var cached=quote==null?staleSpotDisplay(asset):null;
                var displayed=quote!=null?quote.price():cached!=null?cached.price():null;
                String unit=displayed==null?"—":(cached==null?"":"~")+CompactAmounts.usdt(CompactAmounts.quoteNumber(displayed));
                String move=quote==null||quote.change()==null?"":"   "+CompactAmounts.format(quote.change(),2)+"%";
                int statWidth=split-x-4;
                int changeWidth=move.isEmpty()||statWidth<68?0:Math.min(statWidth/2,textWidth(move,false)+2);
                fitText(graphics,unit,x,detailY,statWidth-changeWidth,MUTED);
                if(changeWidth>0) simpleRight(graphics,move.trim(),split-4-changeWidth,split-4,detailY,signColor(quote.change()));
                var shown=entry.quantity();
                String qty=shown==null?"-":CompactAmounts.compactQuantity(shown)+" "+asset.name();
                String value=entry.value()==null?"-":CompactAmounts.usdt(CompactAmounts.money(entry.value()));
                simpleRight(graphics,value,split,right,nameY,TEXT);
                simpleRight(graphics,qty,split,right,detailY,MUTED);
                int top=Math.max(body.y(),cell.y()), end=Math.min(body.bottom(),cell.bottom());
                if(selectable&&end>top)portfolioTargets.add(new PortfolioTarget(new Area(cell.x(),top,cell.width(),end-top),
                        ()->openSimpleCoin(asset,simplePicker)));
                if(hover){
                    var tip=Component.literal(asset.displayName()+" ("+asset.name()+")");
                    if(shown!=null)tip.append("\n").append(label(simplePicker<0?"simple_sell_available":"quantity"))
                            .append(": "+CompactAmounts.groupedExact(shown)+" "+asset.name());
                    if(entry.value()!=null)tip.append("\n").append(label("total")).append(": "+CompactAmounts.exact(entry.value())+" USDT");
                    if(quote!=null)tip.append("\n").append(label("price")).append(": "+CompactAmounts.exact(quote.price())+" USDT");
                    else if(cached!=null)tip.append("\n").append(label("price")).append(": "+CompactAmounts.exact(cached.price())+" USDT")
                            .append("\n").append(staleSpotLabel(cached));
                    exactTooltip=tip;
                }
            }
        }finally{graphics.disableScissor();}
        scroll.render(graphics,mouseX,mouseY);
    }

    private void walletCentered(GuiGraphicsExtractor graphics,Component title,Area bounds,int color){
        int width=Math.min(bounds.width(),font.width(title));
        text(graphics,title,bounds.x()+(bounds.width()-width)/2,bounds.y(),width,color,false);
    }

    private void walletAmount(GuiGraphicsExtractor graphics,Area bounds,String value){
        if(bounds.width()<=0||bounds.height()<font.lineHeight)return;
        int pixels=textWidth(value,false);
        float scale=Math.min(1.82F,Math.min(bounds.width()/(float)Math.max(1,pixels),
                bounds.height()/(float)(font.lineHeight+1)));
        graphics.pose().pushMatrix();
        graphics.pose().translate(bounds.x()+Math.max(0,(bounds.width()-scale*pixels)/2F),
                bounds.y()+Math.max(0,(bounds.height()-scale*font.lineHeight)/2F));
        graphics.pose().scale(scale,scale);
        text(graphics,Component.literal(value),0,0,pixels+1,TEXT,false);
        graphics.pose().popMatrix();
    }

    private static String signedMoney(BigDecimal value){
        return (value.signum()>0?"+":"")+CompactAmounts.money(value);
    }
    private static String signedPercent(BigDecimal value){
        return (value.signum()>0?"+":"")+CompactAmounts.format(value,2);
    }

    private void simpleCoinIcon(GuiGraphicsExtractor g,MarketAsset asset,int x,int y,int size){
        if(CoinAtlas.hasIcon(asset.name()))CoinAtlas.draw(g,asset.name(),x,y,size);
        else{
            var p=EconomyStyle.theme();
            EconomyStyle.panel(g,x,y,size,size,p.inset(),p.border());
            text(g,Component.literal(asset.name().substring(0,1)),x+4,y+3,size-7,TEXT,true);
        }
    }

    private void simpleRight(GuiGraphicsExtractor graphics,String line,int left,int right,int y,int color){
        int w=Math.min(right-left,textWidth(line,false));
        if(w>0)fitText(graphics,line,right-w,y,w,color);
    }

    private void openSimpleCoin(MarketAsset asset,int action){
        rememberForm();
        amount=threshold=spotTotal=null;
        amountText=thresholdText=spotTotalText="";
        spotByTotal=false;
        kind="market";
        simplePicker=0;
        simpleTradeFromChart=action!=0&&tab==Tab.SPOT&&!simpleTradeForm;
        simpleTradeForm=action!=0;
        if(action!=0) prefs.spotBuying=action>0;
        buying=prefs.spotBuying;
        prefs.asset=asset;
        if(tab!=Tab.SPOT)switchTab(Tab.SPOT);
        else {layout();changeChart();}
        preferencesChanged();
    }

    private ExchangeSimpleLayout.Coin simpleCoinLayout(){
        return ExchangeSimpleLayout.coin(new ExchangeSimpleLayout.Box(trade.x(),trade.y(),trade.width(),trade.height()),
                SimpleRange.values().length);
    }

    private void buildSimpleChart(){
        if(trade.height()<45)return;
        var layout=simpleCoinLayout();
        var ranges=SimpleRange.values();
        for(int i=0;i<ranges.length;i++){
            SimpleRange range=ranges[i];
            var slot=layout.ranges().get(i);
            if(slot.height()<13||slot.width()<1)continue;
            button(box(slot),label("simple_range_"+key(range)),null,
                    simpleRange==range,VIOLET,()->{simpleRange=range;chart.preferredTimeSlots(range.candles);changeChart();});
        }
        Area pin=box(layout.pin());
        if(pin.width()>=28&&pin.height()>=13)
            button(pin,
                    label(prefs.favorites.contains(prefs.asset)?"simple_unpin":"simple_pin"),null,
                    prefs.favorites.contains(prefs.asset),VIOLET,()->{
                        if(!prefs.favorites.remove(prefs.asset))prefs.favorites.add(prefs.asset);
                        drawerRows=null;
                        refreshWidgets();
                    });
        var actions=layout.actions();
        button(box(actions.get(0)),label("simple_back"),null,false,VIOLET,this::simpleBack);
        button(box(actions.get(1)),label("buy"),null,false,GREEN,()->openSimpleCoin(prefs.asset,1));
        button(box(actions.get(2)),label("sell"),null,false,RED,()->openSimpleCoin(prefs.asset,-1));
    }

    private void renderSimpleCoin(GuiGraphicsExtractor graphics,int mx,int my){
        if(simpleTradeForm){
            Area form=simpleFormArea();
            pixelFrame(graphics,form,CARD_FRAME,CHART);
            Component restriction=simpleTradeReason(simpleRestriction());
            var notice=box(simpleTradeGeometry().notice());
            if(restriction!=null){
                int tint=simpleRestriction()==SimpleSpotCheck.Reason.ENTER_AMOUNT?MUTED:ORANGE;
                if(notice.height()>=6)centerScaled(graphics,restriction.getString(),notice.x()+notice.width()/2,
                        notice.y(),notice.width()-10,Math.min(1F,notice.height()/9F),themed(tint),false);
                if(notice.contains(mx,my)||tradeSubmitArea!=null&&tradeSubmitArea.contains(mx,my))exactTooltip=restriction;
            }
            var geometry=simpleTradeGeometry();
            var title=box(geometry.title());
            if(title.height()>0)centerScaled(graphics,label(buying?"buy":"sell").append(" · "+prefs.asset.name()).getString(),
                    title.x()+title.width()/2,title.y(),title.width(),1F,themed(buying?GREEN:RED),true);
            renderAvailableTrade(graphics,box(geometry.available()));
            return;
        }
        if(quoteBar.height()>14){
            pixelFrame(graphics,quoteBar,CARD_FRAME,CHART);
            var geometry=simpleQuoteGeometry();
            var icon=geometry.icon();
            int captionY=quoteBar.y()+(quoteBar.height()-font.lineHeight)/2;
            if(icon.width()>0)simpleCoinIcon(graphics,prefs.asset,icon.x(),icon.y(),icon.width());
            var current=quote();
            var cached=current==null?staleSpotDisplay(prefs.asset):null;
            var price=current!=null?current.price():cached!=null?cached.price():null;
            var change=geometry.change();
            numberText(graphics,box(geometry.price()),0,price,USDT_SUFFIX,current==null?MUTED:TEXT,false);
            if(current!=null&&current.change()!=null&&geometry.price().width()+change.width()>=64)
                simpleRight(graphics,signedPercent(current.change())+"%",change.x(),change.right(),captionY,signColor(current.change()));
            else if(cached!=null){
                simpleRight(graphics,staleSpotLabel(cached).getString(),change.x(),change.right(),captionY,MUTED);
                if(quoteBar.contains(mx,my))exactTooltip=staleSpotLabel(cached);
            }
        }
        var info=box(simpleCoinLayout().info());
        if(info.height()>0){
            boolean compact=info.height()<18;
            int p=ExchangeSimpleLayout.sectionGap(trade.height());
            pixelFrame(graphics,info,CARD_FRAME,CHART);
            var current=quote();
            var owned=holding(prefs.asset);
            int half=info.width()/2, y=info.y()+(compact?2:5);
            String available=account==null?"—":CompactAmounts.compactQuantity(owned==null?BigDecimal.ZERO:owned.free())+" "+prefs.asset.name();
            if(compact){
                var cached=current==null?staleSpotDisplay(prefs.asset):null;
                var currentPrice=current!=null?current.price():cached!=null?cached.price():null;
                if(cached!=null&&info.contains(mx,my))exactTooltip=Component.literal(CompactAmounts.exact(cached.price())+USDT_SUFFIX)
                        .append("\n").append(staleSpotLabel(cached));
                text(graphics,label("price").append(": "+(currentPrice==null?"—":(cached==null?"":"~")+CompactAmounts.usdt(CompactAmounts.quoteNumber(currentPrice)))),
                        info.x()+p,y,info.width()-2*p,MUTED,false);
            }else{
                text(graphics,label("free").append(": "+available),info.x()+p,y,half-2*p,MUTED,false);
                var high=current==null?null:current.high();
                text(graphics,label("high").append(": "+(high==null?"—":CompactAmounts.usdt(CompactAmounts.quoteNumber(high)))),
                        info.x()+half+p,y,info.width()-half-2*p,MUTED,false);
            }
        }
        if(chartPanel.height()<12)return;
        surface(graphics,chartPanel,CHART);
        if(chart.hasData()&&chartPlot.height()<20){
            text(graphics,label("simple_chart_compact"),chartPanel.x()+6,chartPanel.y()+1,chartPanel.width()-12,MUTED,false);
            return;
        }
        if(chart.hasData()){
            var current=quote();
            boolean covered=dialog!=null||welcome;
            var tip=chart.render(graphics,chartText,chartPlot,covered?-1:mx,covered?-1:my,prefs,chartInterval(),
                    current==null||frozenMarket()?null:current.price(),List.of(),List.of());
            if(tip!=null)exactTooltip=tip;
            if(frozenMarket())text(graphics,staticMarketLabel(),chartPanel.x()+6,chartPanel.y()+5,
                    chartPanel.width()-12,MUTED,false);
        }else{
            var raw=spot.get(prefs.asset);
            boolean unavailable=raw!=null&&(raw.status().equals("DELISTED")||raw.status().equals("PAUSED"));
            var cached=staleSpotDisplay(prefs.asset);
            Component status=staticMarket()?staticMarketLabel():unavailable?label("pair_unavailable")
                    :candlePending?label("loading_chart"):cached!=null?staleSpotLabel(cached)
                    :quote()!=null?label(candleState.equals("LIVE")?"loading_chart":healthKey(candleState)):marketStatus();
            text(graphics,status,chartPanel.x()+6,chartPanel.y()+5,chartPanel.width()-12,unavailable?ORANGE:MUTED,false);
        }
    }

    private ExchangeSimpleLayout.CoinQuote simpleQuoteGeometry(){
        return ExchangeSimpleLayout.coinQuote(new ExchangeSimpleLayout.Box(
                quoteBar.x(),quoteBar.y(),quoteBar.width(),quoteBar.height()));
    }

    private boolean simpleCoinInfoHit(double x,double y){
        if(!simpleMode()||!trading())return false;
        if(!simpleTradeForm&&simpleQuoteGeometry().infoTarget().contains(x,y))return true;
        return ExchangeSimpleLayout.coinHeaderInfoTarget(
                new ExchangeSimpleLayout.Box(window.x(),window.y(),window.width(),window.height()),
                usdtBadge.x(),font.width(simpleTabLabel(tab))).contains(x,y);
    }

    private ExchangeSimpleLayout.TradeForm simpleTradeGeometry(){
        return ExchangeSimpleLayout.tradeForm(new ExchangeSimpleLayout.Box(trade.x(),trade.y(),trade.width(),trade.height()));
    }

    private Area simpleFormArea(){return box(simpleTradeGeometry().form());}

    private SimpleSpotCheck.Reason simpleRestriction(){
        var held=holding(prefs.asset);
        var primary=spotByTotal?spotTotal:amount;
        return SimpleSpotCheck.check(buying,frozenMarket(),spotTradePrice(),
                primary==null?null:amountValue(primary.getValue()),amount==null?null:amountValue(amount.getValue()),
                account==null?null:account.free(),held==null?null:held.free(),held==null?null:held.availableSupply());
    }

    private Component simpleTradeReason(SimpleSpotCheck.Reason reason){
        return switch(reason){
            case READY -> null;
            case FROZEN -> label("market_frozen");
            case WAIT_MARKET -> label("market_unavailable");
            case WAIT_ACCOUNT -> label("simple_trade_wallet_wait");
            case ENTER_AMOUNT -> label("simple_trade_enter_amount");
            case BELOW_MIN -> label("simple_trade_minimum",CompactAmounts.exact(ExchangeRates.MIN_SPOT_TRADE_USDT));
            case FUNDS -> label("transfer_insufficient");
            case COINS -> label("simple_trade_not_enough_coins",prefs.asset.name());
            case SUPPLY -> label("simple_trade_supply",prefs.asset.name());
            case SIZE_LIMIT -> label("trade_limit_exceeded");
        };
    }

    private void buildSimpleTrade(){
        var layout=simpleTradeGeometry();
        if(layout.actions().isEmpty())return;
        if(layout.actions().size()==1){
            button(box(layout.actions().get(0)),label("simple_back"),null,false,VIOLET,this::simpleBack);
            return;
        }
        // Keep the exact market quote used by the existing spot model, even in a tiny window.
        if(layout.price().height()>0){
            threshold=field(box(layout.price()),label("price"),"");
            ((ExchangeField)threshold).setUnit("USDT");
            ((ExchangeField)threshold).setInformation();
        }else threshold=new ExchangeField(font,new Area(layout.form().x(),layout.form().y(),1,1),label("price"));
        threshold.setEditable(false);
        buildSpotAmount(box(layout.quantity()));
        buildSpotPortions(layout.portions());
        buildSpotTotal(box(layout.total()));
        button(box(layout.actions().get(0)),label("simple_back"),null,false,VIOLET,this::simpleBack);
        tradeSubmitArea=box(layout.actions().get(1));
        button(tradeSubmitArea,label(buying?"buy":"sell"),null,buying?GREEN:RED,this::trade,
                ()->simpleRestriction()==SimpleSpotCheck.Reason.READY,()->true,true);
        syncSpotForm();
    }

    private void buildSpotAmount(Area area){
        amount=field(area,label("quantity"),amountText);
        amount.setFilter(ExchangeScreen::amountInput);
        ((ExchangeField)amount).setUnit(prefs.asset.name());
        ((ExchangeField)amount).setInvalid(()->tradeLimit.exceeded()&&!spotByTotal);
        amount.setResponder(value->{if(!updatingSpot)spotByTotal=false;syncSpotForm();});
    }

    private void buildSpotPortions(List<ExchangeSimpleLayout.Box> cells){
        int[] portions={10,25,50,75,100};
        for(int i=0;i<cells.size();i++){
            int portion=portions[i];
            button(box(cells.get(i)),Component.literal(portion==100?"MAX":portion+"%"),null,false,VIOLET,
                    ()->setPortion(portion),()->tradeLimit.inputCap()!=null&&tradeLimit.inputCap().signum()>0);
        }
    }

    private void buildSpotTotal(Area area){
        spotTotal=field(area,label("total"),spotTotalText);
        spotTotal.setFilter(ExchangeScreen::amountInput);
        ((ExchangeField)spotTotal).setUnit("USDT");
        ((ExchangeField)spotTotal).setInvalid(()->tradeLimit.exceeded()&&spotByTotal);
        spotTotal.setResponder(value->{if(!updatingSpot)spotByTotal=true;syncSpotForm();});
    }

    private void simpleBack(){
        if(simplePicker!=0&&tab==Tab.PORTFOLIO){selectSimplePicker(0);return;}
        if(simpleTradeForm&&trading()&&simpleTradeFromChart){openSimpleCoin(prefs.asset,0);return;}
        switchTab(Tab.PORTFOLIO);
    }

    private static String key(Enum<?> value) { return value.name().toLowerCase(Locale.ROOT); }
    private boolean trading() { return tab == Tab.SPOT || tab == Tab.FUTURES; }
    private boolean futures() { return tab == Tab.FUTURES; }

    private boolean frozenMarket(){return health!=null&&"FROZEN".equals(health.spot());}
    private boolean disabledMarket() { return health!=null&&"STATIC".equals(health.spot()); }
    private boolean staticMarket() { return frozenMarket()||disabledMarket(); }

    private Component staticMarketLabel() {
        if(frozenMarket())return label("market_frozen");
        return Component.translatable("crypto_economy.exchange.offline_mode");
    }

    private void switchTab(Tab next) {
        navigation.cancel();
        if (tab == next || next == Tab.FUTURES && staticMarket()) return;
        rememberForm();
        tab = next;
        if(simpleMode()){
            scrollBars.values().forEach(ListScroll::release);
            simpleWalletScroll=0;
            if(next!=Tab.SPOT){simplePicker=0;simpleTradeForm=false;simpleTradeFromChart=false;}
        }
        if (next == Tab.PORTFOLIO) {
            expandedPortfolioLists = false;
            portfolioRing.reset();
            portfolioHistoryAt = tick + 20;
        }
        selectedOrder = null;
        bodyScroll = drawerScroll = 0;
        historyRetryAt = 0;
        lower = next == Tab.FUTURES ? Lower.POSITIONS : Lower.ORDERS;
        drawer = fullscreen = false;
        restoreTradeSelectors();
        chart.clear();
        axisDrag = null;
        lastAxisClick = null;
        candlePending = false;
        candleState = "WAITING";
        layout();
        buildWidgets();
        distributionScroll = 0;
        request(Query.QUOTES, 0);
        request(Query.ACCOUNT, 0);
        if (next == Tab.HISTORY) requestHistory();
        preferencesChanged();
    }

    private void buildChartWidgets() {
        button(new Area(quoteBar.x() + 7, quoteBar.y() + (quoteBar.height() - 18) / 2, 65, 18), label("markets"), null,
                drawer, VIOLET, () -> {
                    rememberForm();
                    drawer = !drawer;
                    marketPickerTargets.clear();
                    buildWidgets();
                });
        int x = chartPanel.x() + 8;
        int y = chartPanel.y() + CHART_TOOL_TOP;
        boolean toolsSeparate = chartPanel.width() < 288;
        int intervalWidth = Math.max(6, Math.min(34, (chartPanel.width() - (toolsSeparate ? 15 : 110)) / ExchangeChart.INTERVALS.size()));
        for (String interval : ExchangeChart.INTERVALS) {
            button(new Area(x, y, intervalWidth - (intervalWidth >= 14 ? 3 : 1), CHART_TOOL_HEIGHT), Component.literal(interval), null, prefs.interval.equals(interval),
                    VIOLET, () -> { prefs.interval = interval; changeChart(); });
            x += intervalWidth;
        }
        int toolsY = toolsSeparate ? y + CHART_TOOL_ROW : y;
        if (toolsY != y) x = chartPanel.x() + 8;
        chartTool(x + 7, toolsY, "◈", "chart_type", prefs.line, () -> { prefs.line = !prefs.line; refreshWidgets(); });
        chartTool(x + 24, toolsY, "▥", "volume_bars", prefs.volumeBars, () -> { prefs.volumeBars = !prefs.volumeBars; refreshWidgets(); });
        button(new Area(x + 41, toolsY, 16, 16), Component.literal("↕"), "auto_scale", false, VIOLET,
                () -> {
                    prefs.autoScale = chart.hasManualPriceScale() || !prefs.autoScale;
                    chart.resetPriceScale();
                    preferencesChanged();
                }, () -> true, () -> prefs.autoScale && !chart.hasManualPriceScale());
        chartTool(x + 58, toolsY, "↶", "reset_view", false, chart::reset);
        chartTool(x + 75, toolsY, "□", "fullscreen", fullscreen, () -> {
            fullscreen = !fullscreen;
            rememberForm();
            layout();
            buildWidgets();
        });
        button(marketInfoArea(), label("info_button"), "asset_info",
                false, BLUE, this::assetInfo);
        if (drawer && drawerWidth() >= 80) {
            int sortWidth = Math.min(70, (drawerWidth() - 24) / 2);
            search = field(new Area(chartPlot.x() + 8, chartPlot.y() + 6, drawerWidth() - sortWidth - 24, 17),
                    label("search"), searchText);
            search.setResponder(value -> { searchText = value; drawerScroll = 0; drawerRows = null; });
            drawerSort = button(new Area(chartPlot.x() + drawerWidth() - sortWidth - 8, chartPlot.y() + 6, sortWidth, 17), label("sort_" + key(sort)),
                    "sort", false, VIOLET, () -> {
                        sort = Sort.values()[(sort.ordinal() + 1) % Sort.values().length];
                        drawerRows = null;
                        drawerScroll = 0;
                        refreshWidgets();
                    });
        }
    }

    private void chartTool(int x, int y, String icon, String name, boolean selected, Runnable action) {
        button(new Area(x, y, 16, 16), Component.literal(icon), name, selected, VIOLET, action);
    }

    private int tradeButtonHeight() { return trade.height() >= 230 ? 34 : trade.height() >= 185 ? 25 : 20; }

    private ExchangeSimpleLayout.SpotForm spotGeometry(){
        return ExchangeSimpleLayout.spotForm(new ExchangeSimpleLayout.Box(trade.x(),trade.y(),trade.width(),trade.height()));
    }

    private void buildSpotWidgets(){
        var g=spotGeometry();
        if(g.sides().isEmpty())return;
        tradeSideButton(box(g.sides().get(0)),label("buy"),buying,true,()->{buying=true;if(!kind.equals("limit"))kind="market";refreshWidgets();});
        tradeSideButton(box(g.sides().get(1)),label("sell"),!buying,false,()->{buying=false;refreshWidgets();});
        button(box(g.kind()),label(kind),"order_type",false,VIOLET,this::changeKind,()->!staticMarket());
        boolean market=kind.equals("market");
        threshold=field(box(g.price()),label(market||kind.equals("limit")?"price":"threshold"),market?"":thresholdText);
        threshold.setFilter(ExchangeScreen::decimalInput);
        threshold.setEditable(!market);
        if(market)((ExchangeField)threshold).setInformation();
        if(market||kind.equals("limit"))((ExchangeField)threshold).setUnit("USDT");
        threshold.setResponder(value->syncSpotForm());
        buildSpotAmount(box(g.quantity()));
        buildSpotPortions(g.portions());
        buildSpotTotal(box(g.total()));
        leverageThumb=protectionY=futuresControlsBottom=0;
        tradeSubmitArea=box(g.submit());
        button(tradeSubmitArea,label(buying?"buy":"sell"),null,buying?GREEN:RED,this::trade,
                ()->!frozenMarket()&&tradeLimit.canSubmit(),()->true,true);
        syncSpotForm();
    }

    private void buildTradeWidgets() {
        if(!futures()){buildSpotWidgets();return;}
        int x = trade.x() + 7, y = trade.y() + 7, w = trade.width() - 14;
        int half = w / 2;
        int buttonHeight = tradeButtonHeight();
        int actionY = trade.bottom() - buttonHeight - 5;
        boolean compact = trade.height() < 215;
        if (!futures()) y += compact ? 13 : 17;
        tradeSideButton(new Area(x, y, half - 2, buttonHeight), label(futures() ? "long" : "buy"),
                buying, true, () -> { buying = true; if (!kind.equals("limit")) kind = "market"; refreshWidgets(); });
        tradeSideButton(new Area(x + half, y, w - half, buttonHeight), label(futures() ? "short" : "sell"),
                !buying, false, () -> { buying = false; refreshWidgets(); });
        y += buttonHeight + 3;
        int fieldHeight = trade.height() < 185 ? 12 : compact ? 14 : 18;
        button(new Area(x, y, w, fieldHeight), label(kind), "order_type", false, VIOLET, this::changeKind, () -> !staticMarket());
        y += fieldHeight + 3;
        if (!futures() || !kind.equals("market")) {
            boolean market = kind.equals("market");
            threshold = field(new Area(x, y, w, fieldHeight), label(market || kind.equals("limit") ? (futures() ? "price_usdt" : "price") : "threshold"),
                    market ? "" : thresholdText);
            threshold.setFilter(ExchangeScreen::decimalInput);
            threshold.setEditable(!market);
            if (market) ((ExchangeField) threshold).setInformation();
            if (!futures() && (market || kind.equals("limit"))) ((ExchangeField) threshold).setUnit("USDT");
            threshold.setResponder(value -> { syncSpotForm(); syncProtection(); });
            y += fieldHeight + 3;
        }
        amount = field(new Area(x, y, w, fieldHeight), label(futures() ? "margin" : "quantity"), amountText);
        amount.setFilter(ExchangeScreen::amountInput);
        ((ExchangeField) amount).setInvalid(() -> tradeLimit.exceeded() && (futures() || !spotByTotal));
        amount.setResponder(value -> { if (!updatingSpot) spotByTotal = false; syncSpotForm(); syncProtection(); });
        y += fieldHeight + 3;
        var portionCells=ExchangeSimpleLayout.columns(new ExchangeSimpleLayout.Box(x,y,w,14),5,2);
        int[] portions = {10, 25, 50, 75, 100};
        for (int i = 0; i < portions.length; i++) {
            int portion = portions[i];
            button(box(portionCells.get(i)),
                    Component.literal(portion == 100 ? "MAX" : portion + "%"), null, false, VIOLET,
                    () -> setPortion(portion), () -> tradeLimit.inputCap() != null && tradeLimit.inputCap().signum() > 0);
        }
        y += futures() ? 14 + PANEL_GAP : 18;
        leverageThumb = protectionY = 0;
        futuresControlsBottom = y;
        if (!futures()) {
            spotTotal = field(new Area(x, y + (compact ? 0 : 5), w, fieldHeight), label("total"), spotTotalText);
            spotTotal.setFilter(ExchangeScreen::amountInput);
            ((ExchangeField) spotTotal).setUnit("USDT");
            ((ExchangeField) spotTotal).setInvalid(() -> tradeLimit.exceeded() && spotByTotal);
            spotTotal.setResponder(value -> { if (!updatingSpot) spotByTotal = true; syncSpotForm(); });
            syncSpotForm();
        } else if (y + 68 + PANEL_GAP + 17 <= actionY) {
            leverageThumb = y;
            prefs.leverage=Math.min(prefs.leverage,leverageMax());
            int[] presets = {1,2,5,25,50,75,100,125};
            int cell = (w - 10) / 4;
            int start=x+(w-4*cell)/2;
            for (int index = 0; index < presets.length; index++) {
                int value = presets[index];
                button(new Area(start+index%4*cell, y + 17 + index/4*15, cell - 1, 14),
                        Component.literal(value + "×"), null, false, VIOLET,
                        () -> { prefs.leverage = value; refreshWidgets(); }, () -> true, () -> prefs.leverage == value);
            }
            boolean extra=exchangeAchievement();
            if(extra)button(new Area(start+3*cell,y+48,cell-1,14),Component.literal("150×"),null,false,VIOLET,
                ()->{prefs.leverage=150;refreshWidgets();},()->true,()->prefs.leverage==150);
            slider(new Area(start, y + 48, extra?3*cell-4:4*cell-1, 15), () -> prefs.leverage + "×", (Math.min(prefs.leverage,leverageMax()) - 1) / (double)(leverageMax()-1),
                    value -> { prefs.leverage = 1 + (int) Math.round(value * (leverageMax()-1)); syncProtection(); });
            buildOrOpenProtection(x, y + 68 + PANEL_GAP, w, actionY);
        } else if (y + 14 < actionY) {
            button(new Area(x, y, w, 14), Component.literal(prefs.leverage + "×"), "leverage",
                    false, VIOLET, this::leverageDialog);
            buildOrOpenProtection(x, y + 17, w, actionY);
        }
        syncProtection();
        tradeSubmitArea = new Area(x, actionY, w, buttonHeight);
        button(tradeSubmitArea, label(futures() ? buying ? "open_long" : "open_short"
                : buying ? "buy" : "sell"), null, buying ? GREEN : RED, this::trade,
                () -> !frozenMarket()&&tradeLimit.canSubmit(), () -> true, true);
    }

    private void buildOrOpenProtection(int x, int y, int width, int actionY) {
        futuresControlsBottom = y;
        int inlineHeight = 2 * PROTECTION_HEIGHT + PANEL_GAP;
        if (y + inlineHeight + 7 + MIN_FUTURES_PREVIEW_HEIGHT <= actionY) {
            protectionY = y;
            stop = protectionField(x, y, width, true);
            take = protectionField(x, y + PROTECTION_HEIGHT + PANEL_GAP, width, false);
            futuresControlsBottom = y + inlineHeight;
        } else if (y + 17 < actionY) {
            int half = width / 2;
            button(new Area(x, y, half - 2, 15), label("stop_loss"), null, false, VIOLET, () -> openProtection(null, true));
            button(new Area(x + half, y, width - half, 15), label("take_profit"), null, false, VIOLET, () -> openProtection(null, false));
            futuresControlsBottom = y + 16;
        }
    }

    private ExchangeField protectionField(int x, int y, int width, boolean stopRule) {
        var field = field(new Area(x + 5, y + 13, width - 10, 14), label("price_usdt"), stopRule ? stopText : takeText);
        field.setFilter(ExchangeScreen::decimalInput);
        field.setResponder(value -> {
            if (!updatingProtection) {
                if (stopRule) stopReturn = null;
                else takeReturn = null;
            }
        });
        int cell = (width - 10) / 5;
        for (int index = 0; index < 5; index++) {
            BigDecimal target = option(stopRule, index);
            button(new Area(x + 5 + index * cell, y + 28, cell - 1, 12), optionLabel(stopRule, target), null, false,
                    VIOLET, () -> {
                        if (stopRule) stopReturn = target;
                        else takeReturn = target;
                        syncProtection();
                    }, () -> entryTrigger(futurePreview(), stopRule, target) != null,
                    () -> target.equals(stopRule ? stopReturn : takeReturn));
        }
        return field;
    }

    private static BigDecimal option(boolean stopRule, int index) {
        return new BigDecimal((stopRule ? STOP_OPTIONS : TAKE_OPTIONS)[index]);
    }

    private static Component optionLabel(boolean stopRule, BigDecimal value) {
        var shown = stopRule ? value.movePointRight(2) : BigDecimal.ONE.add(value);
        return Component.literal(CompactAmounts.groupedExact(shown) + (stopRule ? "%" : "×"));
    }

    private BigDecimal futuresEntryPrice() {
        if (kind.equals("limit")) {
            var value = threshold == null ? null : decimalValue(threshold.getValue());
            return positive(value) ? value : null;
        }
        var current = quote();
        return current == null ? null : current.price();
    }

    private FuturePreview futurePreview() {
        if (!futures() || amount == null) return null;
        BigDecimal margin = amountValue(amount.getValue());
        BigDecimal entry = futuresEntryPrice();
        if (!positive(margin) || entry == null) return null;
        var input = new FutureInput(margin, entry, prefs.leverage, buying);
        if (input.equals(previewInput)) return cachedPreview;
        previewInput = input;
        cachedPreview = null;
        if (margin.compareTo(MIN_TRADE_USDT) < 0
                || margin.compareTo(ExchangeRates.MAX_FUTURES_MARGIN_USDT) > 0) return null;
        BigDecimal size = margin.multiply(BigDecimal.valueOf(prefs.leverage));
        BigDecimal quantity = FuturesMath.quantity(size, entry);
        if (quantity.signum() == 0) return null;
        cachedPreview = new FuturePreview(margin, entry, size, quantity,
                FuturesMath.liquidation(quantity.multiply(entry), margin, quantity, buying), buying);
        return cachedPreview;
    }

    private static BigDecimal trigger(FuturePreview position, boolean stopRule, BigDecimal roi) {
        if (position == null || roi == null) return null;
        var value = FuturesMath.target(position.entry(), position.margin(), position.quantity(), roi, position.longSide());
        if (value.signum() <= 0 || stopRule && (position.longSide() ? value.compareTo(position.liquidation()) <= 0
                : value.compareTo(position.liquidation()) >= 0)) return null;
        int direction = value.compareTo(position.entry());
        return (direction > 0) == (position.longSide() != stopRule) && direction != 0 ? value : null;
    }

    private BigDecimal entryTrigger(FuturePreview preview, boolean stopRule, BigDecimal roi) {
        BigDecimal value = trigger(preview, stopRule, roi);
        if (value == null || kind.equals("limit")) return value;
        var current = quote();
        if (current == null || current.mark() == null) return null;
        int comparison = value.compareTo(current.mark());
        return comparison != 0 && (comparison > 0) == (preview.longSide() != stopRule) ? value : null;
    }

    private void syncProtection() {
        if (!futures() || updatingProtection || stopReturn == null && takeReturn == null) return;
        updatingProtection = true;
        try {
            var preview = futurePreview();
            if (stopReturn != null) {
                var value = entryTrigger(preview, true, stopReturn);
                stopText = value == null ? "" : value.toPlainString();
                if (stop != null) updateField(stop, stopText);
            }
            if (takeReturn != null) {
                var value = entryTrigger(preview, false, takeReturn);
                takeText = value == null ? "" : value.toPlainString();
                if (take != null) updateField(take, takeText);
            }
        } finally {
            updatingProtection = false;
        }
    }

    private BigDecimal spotTradePrice() {
        var current = quote();
        if (current == null) return null;
        if (!kind.equals("limit")) return current.price();
        var value = threshold == null ? null : decimalValue(threshold.getValue());
            return positive(value) ? value : null;
    }

    private void syncSpotForm() {
        if (updatingSpot || futures() || spotTotal == null || amount == null || threshold == null) return;
        updatingSpot = true;
        try {
            var current = quote();
            if (kind.equals("market")) updateField(threshold, current == null ? "" : CompactAmounts.exact(current.price()));
            var rate = spotTradePrice();
            var source = spotByTotal ? spotTotal : amount;
            var target = spotByTotal ? amount : spotTotal;
            var input = amountValue(source.getValue());
            if (rate == null || !positive(input)) updateField(target, "");
            else {
                var calculated = spotByTotal ? input.divide(rate, 8, RoundingMode.DOWN)
                        : SpotMath.settle(input.multiply(rate),buying);
                String rendered = CompactAmounts.exact(calculated);
                updateField(target, amountInput(rendered) ? rendered : "");
            }
        } finally {
            updatingSpot = false;
        }
    }

    private static void updateField(ExchangeField field, String value) {
        if (!value.equals(field.getValue())) field.setValue(value);
    }

    private static boolean amountInput(String value) { return numericInput(value, 25, 8); }
    private static BigDecimal amountValue(String value) { return numericValue(value, 25, 8); }

    private void buildLowerWidgets() {
        int x = lowerPanel.x() + lowerInset(), y = lowerPanel.y() + lowerTabsTop();
        int gap = SECTION_CONTROL_GAP;
        int w = Math.max(42, (lowerPanel.width() - 2 * lowerInset()) / 5);
        int height = lowerTabsHeight();
        if (futures()) {
            button(new Area(x, y, w - gap, height), label("positions"), null, lower == Lower.POSITIONS,
                    VIOLET, () -> chooseLower(Lower.POSITIONS));
        } else {
            button(new Area(x, y, w - gap, height), label("orders"), null, lower == Lower.ORDERS,
                    VIOLET, () -> chooseLower(Lower.ORDERS));
        }
        button(new Area(x + w, y, w - gap, height), label("recent"), null, false,
                VIOLET, this::openMarketHistory);
    }

    private void openMarketHistory() {
        // Set the filter before switchTab builds the history widgets and sends the single history request.
        selectHistoryFilter(futures() ? HistoryFilter.FUT : HistoryFilter.SPT);
        switchTab(Tab.HISTORY);
    }

    private void selectHistoryFilter(HistoryFilter next) {
        filter = next;
        history = List.of();
        historyLoaded = historyUnavailable = false;
        bodyScroll = 0;
    }

    private void chooseLower(Lower visible) {
        lower = visible;
        bodyScroll = 0;
        refreshWidgets();
    }

    private void buildPortfolio() {
        int x = content.x() + SECTION_CONTROL_INSET, y = content.y() + SECTION_CONTROL_INSET;
        int w = Math.min(110, (content.width() - 2 * SECTION_CONTROL_INSET - 3 * SECTION_CONTROL_GAP) / 3);
        button(new Area(x, y, w, SECTION_CONTROL_HEIGHT), label("assets"), null,
                !portfolioStats, VIOLET, () -> {
                    if (!portfolioStats && compactPortfolioLists()) expandedPortfolioLists = !expandedPortfolioLists;
                    if (portfolioStats) portfolioRing.reset();
                    portfolioStats = false;
                    bodyScroll = 0;
                    refreshWidgets();
                });
        button(new Area(x + w + SECTION_CONTROL_GAP, y, w, SECTION_CONTROL_HEIGHT), label("statistics"), null,
                portfolioStats, VIOLET, () -> {
                    portfolioStats = true;
                    if (statisticsMarket == PortfolioAnalytics.Market.ALL) { request(Query.MINING_STATS, 0); request(Query.SHOP_STATS, 0); }
                    portfolioHistoryAt = tick;
                    refreshStatistics();
                    expandedPortfolioLists = false;
                    bodyScroll = 0;
                    refreshWidgets();
                });
        Area futuresFunds = gridCard(portfolioCards(), 3, 4, portfolioCardHeight());
        int transferLeft = Math.max(futuresFunds.x(), x + 2 * (w + SECTION_CONTROL_GAP));
        // Align with the futures metric column unless an unusually narrow window clips the second tab.
        int transferWidth = Math.max(1, futuresFunds.right() - transferLeft);
        button(new Area(transferLeft, y, transferWidth, SECTION_CONTROL_HEIGHT), label("transfer"), null, false, BLUE, this::transfer);
        if (portfolioStats) buildStatisticsFilters();
        if (!portfolioStats && !(expandedPortfolioLists && compactPortfolioLists())) {
            Area graph = portfolioGraph();
            int cell = (graph.width() - 10) / 4;
            for (int index = 0; index < 4; index++) {
                int value = index + 1;
                button(new Area(graph.x() + 5 + index * cell, graph.y() + 15, cell - 2, 15),
                        label("period_" + value), null, portfolioPeriod == value, VIOLET,
                        () -> { portfolioPeriod = value; refreshWidgets(); request(Query.ACCOUNT, 0); });
            }
        }
    }

    private void buildStatisticsFilters() {
        int x = content.x() + 8, y = content.y() + 31, width = content.width() - 16;
        int gap = 3;
        int buttonWidth = Math.min(87, (width - 5 * gap - 6) / 7);
        if (buttonWidth < 1) return;
        int cell = buttonWidth + gap;
        int rightGroup = x + width - 4 * buttonWidth - 3 * gap;
        for (var market : PortfolioAnalytics.Market.values()) {
            button(new Area(x + market.ordinal() * cell, y, buttonWidth, 15),
                    label(market == PortfolioAnalytics.Market.ALL ? "filter_all" : key(market)), null,
                    statisticsMarket == market, VIOLET, () -> {
                        statisticsMarket = market;
                        if (market == PortfolioAnalytics.Market.ALL) { request(Query.MINING_STATS, 0); request(Query.SHOP_STATS, 0); }
                        refreshStatisticsFilter();
                    });
        }
        for (int i = 0; i < 4; i++) {
            int period = i + 1;
            button(new Area(rightGroup + i * cell, y, buttonWidth, 15), label("period_" + period), null,
                    statisticsPeriod == period, VIOLET, () -> {
                        statisticsPeriod = period;
                        refreshStatisticsFilter();
                    });
        }
    }

    private void refreshStatisticsFilter() {
        bodyScroll = 0;
        refreshStatistics();
        refreshWidgets();
    }

    private static boolean miningCredit(ExchangeWire.History row) { return "MINING_CREDIT".equals(row.operation()); }

    private static Component miningPayoutLabel() {
        return Component.translatableWithFallback("gui.crypto_exchange.filter_min", "Mining payout");
    }

    private static Component historyFilterLabel(HistoryFilter filter) {
        return filter == HistoryFilter.MIN ? miningPayoutLabel() : label("filter_" + key(filter));
    }

    private static final int HISTORY_FILTER_GAP = SECTION_CONTROL_GAP;
    private static final int HISTORY_FILTER_ROW = SECTION_CONTROL_HEIGHT + HISTORY_FILTER_GAP;

    private int historyFilterColumns() {
        int count = HistoryFilter.values().length;
        int available = Math.max(0, content.width() - 16);
        if(simpleMode())return available>=300?3:available>=102?2:1;
        int comfortable = 45;
        for (HistoryFilter candidate : HistoryFilter.values()) {
            int labelWidth = textWidth(historyFilterLabel(candidate).getString(), false);
            comfortable = Math.max(comfortable, Math.min(98, (labelWidth * 4 + 4) / 5 + 9));
        }
        if (available >= count * comfortable + (count - 1) * HISTORY_FILTER_GAP) return count;
        return Math.max(1, Math.min(3, (available + HISTORY_FILTER_GAP) / (36 + HISTORY_FILTER_GAP)));
    }

    private void buildHistory() {
        int inset=simpleMode()?ExchangeSimpleLayout.sectionGap(content.height()):SECTION_CONTROL_INSET;
        int gap=simpleMode()?inset:HISTORY_FILTER_GAP, rowHeight=SECTION_CONTROL_HEIGHT+gap;
        int y=content.y()+inset, x=content.x()+inset;
        int available=content.width()-2*inset, columns=historyFilterColumns();
        if (available < 1) return;
        if(simpleMode()&&ExchangeSimpleLayout.compactActivity(content.height())){
            button(new Area(x,y,available,SECTION_CONTROL_HEIGHT),
                    historyFilterLabel(filter).copy().append("  ···"),"simple_activity_filter",false,VIOLET,this::openSimpleHistoryFilters);
            requestHistory();
            return;
        }
        int width = (available - (columns - 1) * gap) / columns;
        HistoryFilter[] filters = HistoryFilter.values();
        if(simpleMode()){
            button(new Area(x,y,available,SECTION_CONTROL_HEIGHT),historyFilterLabel(HistoryFilter.ALL),null,
                    filter==HistoryFilter.ALL,VIOLET,()->{selectHistoryFilter(HistoryFilter.ALL);refreshWidgets();});
            y+=rowHeight;
        }
        for (int first = simpleMode()?1:0; first < filters.length; first += columns) {
            int end = Math.min(first + columns, filters.length);
            int count = end - first, rowWidth = count * width + (count - 1) * gap;
            int left = first == 0 ? x : x + (available - rowWidth) / 2;
            for (int i = first; i < end; i++) {
                HistoryFilter category = filters[i];
                Component caption = historyFilterLabel(category);
                String tooltip = textWidth(caption.getString(), false) > width - 6 ? "filter_" + key(category) : null;
                int start = left + (i - first) * (width + gap);
                int filterWidth=width;
                if(simpleMode()){
                    int usable=available-(columns-1)*gap;
                    int at=i-first;
                    start=x+usable*at/columns+gap*at;
                    filterWidth=usable*(at+1)/columns-usable*at/columns;
                }
                button(new Area(start, y, filterWidth, SECTION_CONTROL_HEIGHT), caption, tooltip,
                        filter == category, VIOLET, () -> {
                            if (category == filter) return;
                            selectHistoryFilter(category);
                            refreshWidgets();
                            requestHistory();
                        });
            }
            y += rowHeight;
        }
    }

    private static final int[] REFRESH_SECONDS = {1, 2, 3, 4, 5, 10, 15, 30, 60};

    private void buildSettings() {buildSimpleSettings();}

    private void refreshWidgets() {
        rememberForm();
        buildWidgets();
        preferencesChanged();
    }

    private void preferencesChanged() { rememberView(); saveAt = tick + 12; }

    private boolean lastExchangeAchievement;
    private static boolean exchangeAchievement(){return com.sss.cryptoeconomy.AchievementClientState.hasNetherite(com.sss.cryptoeconomy.achievement.AchievementRules.Category.EXCHANGE);}
    private static int leverageMax(){return exchangeAchievement()?150:125;}
    private static int[] leveragePresets(){return exchangeAchievement()?new int[]{1,2,5,25,50,75,100,125,150}:new int[]{1,2,5,25,50,75,100,125};}
    private void leverageDialog() {
        var options = java.util.Arrays.stream(leveragePresets()).mapToObj(value ->
                new Choice(Component.literal(value + "×"), () -> {
                    prefs.leverage = value;
                    dismiss();
                    refreshWidgets();
                }, VIOLET)).toList();
        showDialog(new Dialog(label("leverage_heading"), options, null));
        leverageForm=true;
        createLeverageSlider();
    }

    private void createLeverageSlider() {
        Area area = modalBox();
        modalSlider = makeSlider(new Area(area.x() + 12, area.y() + 24, area.width() - 24, 16),
                () -> prefs.leverage + "×", (Math.min(prefs.leverage,leverageMax()) - 1) / (double)(leverageMax()-1),
                value -> prefs.leverage = 1 + (int) Math.round(value * (leverageMax()-1)));
    }

    private void rememberForm() {
        if (amount != null) amountText = amount.getValue();
        if (threshold != null && !kind.equals("market")) thresholdText = threshold.getValue();
        if (spotTotal != null) spotTotalText = spotTotal.getValue();
        if (stop != null) stopText = stop.getValue();
        if (take != null) takeText = take.getValue();
    }

    private ExchangeField field(Area box, Component hint, String value) {
        var widget = new ExchangeField(font, box, hint);
        widget.setMaxLength(46);
        widget.setTextColor(TEXT);
        widget.setHint(hint);
        widget.setTooltip(Tooltip.create(hint));
        widget.setValue(value);
        return addRenderableWidget(widget);
    }

    private static boolean decimalInput(String value) { return numericInput(value, 25, 24); }
    private static BigDecimal decimalValue(String value) { return numericValue(value, 25, 24); }

    private static boolean numericInput(String value, int wholeDigits, int fractionDigits) {
        if (!NumericInput.accepts(value, false)) return false;
        if (NumericInput.hasSuffix(value)) return numericValue(value, wholeDigits, fractionDigits) != null;
        int split = Math.max(value.indexOf('.'), value.indexOf(','));
        return split < 0 ? value.length() <= wholeDigits
                : split <= wholeDigits && value.length() - split - 1 <= fractionDigits;
    }

    private static BigDecimal numericValue(String text, int wholeDigits, int fractionDigits) {
        var parsed = NumericInput.parse(text, false);
        if (parsed == null) return null;
        var exact = parsed.stripTrailingZeros();
        return exact.scale() <= fractionDigits && (long) exact.precision() - exact.scale() <= wholeDigits
                ? exact : null;
    }

    @Override
    public void tick() {
        tick++;
        if (saveAt != 0 && tick >= saveAt) { saveAt = 0; prefs.save(); }
        if (!valid()) {
            if (minecraft.player != null && minecraft.player.containerMenu == exchangeMenu) minecraft.player.closeContainer();
            navigation.cancel();
            minecraft.gui.setScreen(null);
            return;
        }
        navigation.tick();
        if (closing) return;
        boolean perk=exchangeAchievement();if(lastExchangeAchievement!=perk){lastExchangeAchievement=perk;prefs.leverage=Math.min(prefs.leverage,leverageMax());refreshWidgets();}
        if (tick % 20 == 0) { request(Query.QUOTES, 0); if (tab == Tab.SPOT) syncSpotForm(); }
        if (tick % 40 == 0 || accountRefreshQueued) request(Query.ACCOUNT, 0);
        if (!simpleMode() && tab == Tab.PORTFOLIO && portfolioStats && statisticsMarket == PortfolioAnalytics.Market.ALL
                && tick % 40 == 0) request(Query.MINING_STATS, 0);
        if (!simpleMode() && tab == Tab.PORTFOLIO && portfolioStats && statisticsMarket == PortfolioAnalytics.Market.ALL
                && tick % 100 == 0) request(Query.SHOP_STATS, 0);
        if (!simpleMode() && tab == Tab.PORTFOLIO) {
            if (tick >= portfolioHistoryAt) {
                portfolioHistoryAt = tick + 400;
                request(Query.HISTORY, 0);
            }
        }
        if (tab == Tab.HISTORY && historyRetryAt != 0 && tick >= historyRetryAt) requestHistory();
        if (pendingCancel != null && tick - pendingCancelSince > 120) pendingCancel = null;
        if (candlePending && tick - candleRequested > 120) candlePending = false;
        if (trading() && !candlePending && chart.needsOlder()
                && (candleState.equals("LIVE") || tick - candleRequested >= 100)) requestCandles(chart.oldest());
        if (trading() && !chartDrag && axisDrag == null && !chart.viewingHistory() && !candlePending
                && tick - lastChart >= (chart.hasData() ? prefs.refreshSeconds * 20 : 20)) {
            requestCandles(0);
        }
    }

    private void finishClose() {
        if (minecraft.player != null && minecraft.player.containerMenu == exchangeMenu) {
            if (returnToLaptop && minecraft.gameMode != null) {
                if (!homeRequestSent) {
                    homeRequestSent = true;
                    minecraft.gameMode.handleInventoryButtonClick(menu, com.sss.cryptoeconomy.LaptopOrigin.HOME_BUTTON);
                }
            } else minecraft.player.closeContainer();
        } else minecraft.gui.setScreen(null);
    }

    private boolean valid() {
        return minecraft != null && minecraft.player != null && minecraft.player.containerMenu == exchangeMenu
                && exchangeMenu.stillValid(minecraft.player);
    }

    private String historyInterval() { return filter == HistoryFilter.ALL ? "ALL_UI" : filter.name(); }

    private void request(Query query, long offset) {
        if (closing || !valid()) return;
        if (query == Query.ACCOUNT) {
            long now = System.nanoTime();
            if (accountRequested && now - lastAccountRequest < ACCOUNT_REFRESH_GAP) {
                accountRefreshQueued = true;
                return;
            }
            // Coalesce rapid refreshes; use current asset and period when the read actually goes out.
            accountRequested = true;
            accountRefreshQueued = false;
            lastAccountRequest = now;
        }
        String interval = query != Query.HISTORY ? chartInterval()
                : tab == Tab.HISTORY ? historyInterval() : tab == Tab.PORTFOLIO ? "ALL" : chartInterval();
        ExchangeWire.request(new ExchangeWire.Request(menu, query, prefs.asset, interval,
                query == Query.ACCOUNT && tab == Tab.PORTFOLIO && offset == 0 ? accountPeriod() : offset,
                !staticMarket() && (futures() || query == Query.QUOTES && !simpleMode() && tab == Tab.PORTFOLIO && (tick / 20) % 2 == 1)));
    }

    private int accountPeriod(){return simpleMode()?5:portfolioPeriod;}
    private String chartInterval(){return simpleMode()&&trading()?simpleRange.interval:prefs.interval;}

    private void requestCandles(long before) {
        if (!candlePending && canLoadCandles() && tick - candleRequested >= 20) {
            candleRequested = lastChart = tick;
            candlePending = true;
            request(Query.CANDLES, before);
        }
    }

    public void receive(ExchangeWire.Reply message) {
        if (message.menu() != menu || !valid()) return;
        switch (message.query()) {
            case MINING_STATS -> miningStats = message.miningStats();
            case SHOP_STATS -> {if(message.shopStats()!=null&&message.shopStats().size()==4)shopStats=List.copyOf(message.shopStats());}
            case QUOTES -> {
                boolean wasDisabled = disabledMarket();
                boolean wasFrozen = frozenMarket();
                health = message.health();
                // Explicitly disabled Live Crypto resets its market view. A temporary
                // provider outage keeps this exact asset/interval's confirmed history
                // and scroll/scale state, including a currently open futures chart.
                if (wasDisabled != disabledMarket()) {
                    dismiss();
                    chart.clear();
                    spot.clear();
                    simpleWalletData.invalidate();
                    future.clear();
                    candlePending = false;
                    candleState = "WAITING";
                    axisDrag = null;
                    lastAxisClick = null;
                    lastChart = tick - 20;
                    if (disabledMarket()) {
                        kind = "market";
                        selectedOrder = selectedPosition = null;
                        if (futures()) switchTab(Tab.SPOT);
                        else refreshWidgets();
                    }
                } else if (wasFrozen != frozenMarket()) {
                    // No fabricated candles, no clearing a valid chart, no mode
                    // switch. Request scheduling remains guarded by canLoadCandles.
                    candlePending = false;
                    candleState = frozenMarket() ? "OFFLINE" : "WAITING";
                    lastChart = tick - 20;
                }
                var values = message.futures() ? future : spot;
                values.clear();
                message.quotes().forEach(value -> values.put(value.asset(), value));
                drawerRows = null;
                if (message.futures()) futuresNanos = System.nanoTime();
                else spotNanos = System.nanoTime();
                if (tab == Tab.SPOT) syncSpotForm();
                else if (futures()) syncProtection();
                if (message.futures() == futures()) {
                    if (trading() && !chart.hasData()) requestCandles(0);
                }
            }
            case ACCOUNT -> {
                if (tab != Tab.PORTFOLIO || message.offset() == accountPeriod()) {
                    updateAccount(message.account());
                    loadedPortfolioPeriod = (int) message.offset();
                }
            }
            case HISTORY -> {
                if (tab == Tab.PORTFOLIO && message.interval().equals("ALL") && message.offset() == 0) {
                    portfolioHistoryLoaded = message.history() != null;
                    if (portfolioHistoryLoaded) portfolioHistory = message.history();
                    else portfolioHistoryAt = tick + 100;
                    refreshStatistics();
                } else if (tab == Tab.HISTORY && message.interval().equals(historyInterval()) && message.offset() == 0) {
                    historyUnavailable = message.history() == null;
                    if (!historyUnavailable) {
                        history = filter == HistoryFilter.MIN
                                ? message.history().stream().filter(ExchangeScreen::miningCredit).toList()
                                : message.history();
                        historyLoaded = true;
                    }
                    historyRetryAt = historyUnavailable ? tick + 100 : 0;
                }
            }
            case CANDLES -> {
                if (!staticMarket() && message.asset() == prefs.asset && message.interval().equals(chartInterval())
                        && trading() && message.futures() == futures()) {
                    candlePending = false;
                    candleState = message.candleState() == null ? "API_ERROR" : message.candleState();
                    chart.merge(message.candles(), message.offset() != 0);
                    if (message.offset() > 0 && message.candles().isEmpty() && candleState.equals("LIVE")) chart.historyEnd();
                }
            }
        }
    }

    private void refreshStatistics() {
        int days = switch (statisticsPeriod) { case 1 -> 1; case 2 -> 7; case 3 -> 30; default -> 0; };
        long cutoff = days == 0 ? Long.MIN_VALUE : System.currentTimeMillis() - days * PortfolioAnalytics.DAY;
        statisticsSummary = portfolioHistoryLoaded
                ? PortfolioAnalytics.summarize(portfolioHistory, statisticsMarket, cutoff) : null;
    }

    private void updateAccount(ExchangeWire.Account next) {
        if (pendingCancel != null && cancelAcknowledged && account != null && next != null) {
            var current = pendingFutures ? next.futuresOrders() : next.spotOrders();
            if (current.stream().noneMatch(order -> order.id().equals(pendingCancel))) {
                closingOrder = new ClosingOrder(pendingOrder, pendingOrderIndex, pendingFutures, System.nanoTime());
                if (pendingCancel.equals(selectedOrder)) selectedOrder = null;
                pendingCancel = null;
            }
        }
        account = next;
        accountUnavailable = next == null;
        ownedAssets = next == null ? List.of() : next.holdings().stream().filter(row -> row.total().signum() > 0).toList();
        var availableOrders = orders();
        orderHover.keySet().removeIf(id -> availableOrders.stream().noneMatch(row -> row.id().equals(id)));
    }

    private static boolean isCancellation(Component message, String id) {
        if (message.getContents() instanceof TranslatableContents content
                && (content.getKey().endsWith(".order_cancelled") || content.getKey().endsWith(".limit_cancelled"))
                && content.getArgs().length == 1 && id.equals(content.getArgs()[0])) return true;
        return message.getSiblings().stream().anyMatch(child -> isCancellation(child, id));
    }

    private void requestCancel(ExchangeWire.Order row, boolean futureOrder) {
        if (pendingCancel != null) return;
        pendingCancel = row.id();
        pendingOrder = row;
        pendingOrderIndex = Math.max(0, (futureOrder ? account.futuresOrders() : account.spotOrders()).indexOf(row));
        pendingFutures = futureOrder;
        pendingCancelSince = tick;
        cancelAcknowledged = false;
        send((futureOrder ? "futures limit " : "order ") + "cancel " + row.id());
    }

    public void notice(ExchangeWire.Notice notice) {
        if (notice.menu() != menu || closing) return;
        if (notice.text().getContents() instanceof TranslatableContents message
                && message.getKey().equals(com.sss.cryptoexchange.economy.ExchangeQueries.ACTION_BUSY_KEY)) {
            if (pendingCancel != null && !cancelAcknowledged) pendingCancel = null;
            toast(notice.text());
            return;
        }
        if (pendingCancel != null && !cancelAcknowledged) {
            cancelAcknowledged = isCancellation(notice.text(), pendingCancel);
            if (!cancelAcknowledged) pendingCancel = null;
        }
        var buttons = new ArrayList<Choice>();
        collectChoices(notice.text(), buttons);
        if (!buttons.isEmpty()) {
            // The server already processed the preview. From this point one full action window
            // also works when client/server clocks or network latency differ.
            confirmationReadyAt = System.nanoTime() + java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(
                    com.sss.cryptoexchange.economy.ExchangeQueries.ACTION_COOLDOWN_MS);
            if (buttons.size() == 1) buttons.add(new Choice(label("cancel"), this::dismiss, MUTED));
            var description = withoutButtons(notice.text()).copy();
            showDialog(new Dialog(description, buttons, null));
            modalCoin = confirmationCoin(notice.text());
        } else {
            toast(withoutButtons(notice.text()));
            request(Query.ACCOUNT, 0);
            if (tab == Tab.HISTORY) requestHistory();
            if (tab == Tab.PORTFOLIO) portfolioHistoryAt = Math.min(portfolioHistoryAt, tick + 20);
        }
    }

    private void collectChoices(Component component, List<Choice> buttons) {
        ClickEvent click = component.getStyle().getClickEvent();
        if (click instanceof ClickEvent.RunCommand run) {
            String command = run.command();
            if (command.matches(com.sss.cryptoeconomy.CryptoEconomyCommands.CRYPTO_CLICK_PREFIX + "(?:futures (?:confirm|decline)|transfer_confirm) [0-9a-f-]{36}")) {
                buttons.add(new Choice(label(command.contains("decline") ? "cancel" : "confirm"), () -> {
                    dismiss();
                    send(command.substring(com.sss.cryptoeconomy.CryptoEconomyCommands.CRYPTO_CLICK_PREFIX.length()));
                }, command.contains("decline") ? RED : GREEN, true));
            }
            return;
        }
        if (component.getContents() instanceof TranslatableContents contents) {
            for (Object value : contents.getArgs()) if (value instanceof Component child) collectChoices(child, buttons);
        }
        component.getSiblings().forEach(child -> collectChoices(child, buttons));
    }

    private static MarketAsset confirmationCoin(Component text) {
        if (text.getContents() instanceof TranslatableContents data) {
            if (data.getKey().endsWith(".futures.summary") && data.getArgs().length > 1) {
                try { return MarketAsset.valueOf(data.getArgs()[1].toString()); }
                catch (IllegalArgumentException ignored) { return null; }
            }
            for (Object argument : data.getArgs()) {
                if (argument instanceof Component child) {
                    MarketAsset asset = confirmationCoin(child);
                    if (asset != null) return asset;
                }
            }
        }
        return null;
    }

    private static Component withoutButtons(Component text) {
        if (text.getStyle().getClickEvent() != null) return Component.empty();
        var result = text.plainCopy().withStyle(text.getStyle());
        if (text.getContents() instanceof TranslatableContents data) {
            Object[] args = data.getArgs().clone();
            for (int i = 0; i < args.length; i++) {
                if (args[i] instanceof Component component) args[i] = withoutButtons(component);
            }
            String key = data.getKey();
            if (key.endsWith(".futures.summary")) {
                result = Component.literal(args[1] + " · ").append((Component) args[2]).append(" · " + args[3] + "×\n")
                        .append(label("margin")).append(" " + moneyArgument(args[4]) + " USDT  ·  ")
                        .append(label("notional", moneyArgument(args[5]))).append("\n")
                        .append(label("entry")).append(" " + quoteArgument(args[6]) + "  ·  ")
                        .append(label("liquidation")).append(" " + quoteArgument(args[7]));
            } else if (key.endsWith(".futures.closed")) {
                result = label("position_result", moneyArgument(args[1]), moneyArgument(args[2]));
            } else if (key.endsWith(".futures.close_preview")) {
                result = Component.translatable(key, args[0]).append("\n").append(label("no_fee"));
            } else if (key.endsWith(".futures.open_preview") || key.endsWith(".futures.limit_preview")) {
                result = label("price_warning").append("\n").append((Component) args[0]);
            } else if (key.endsWith(".futures.close_estimate")) {
                result = Component.literal("\n").append(label("position_result", moneyArgument(args[1]), moneyArgument(args[2])));
            } else if (key.equals(KEY + "transfer_gross") || key.equals(KEY + "transfer_fee") || key.equals(KEY + "transfer_net")) {
                String amount = args[0].toString();
                if (amount.endsWith(" USDT")) amount = moneyArgument(amount.substring(0, amount.length() - 5)) + " USDT";
                result = Component.translatable(key, amount).withStyle(text.getStyle());
            } else if (key.equals("chat.crypto_exchange.transfer_confirm") || key.endsWith(".spot_bought") || key.endsWith(".spot_sold")) {
                int amount = key.equals("chat.crypto_exchange.transfer_confirm") ? 1 : 2;
                args[amount] = moneyArgument(args[amount]);
                result = Component.translatable(key, args).withStyle(text.getStyle());
            } else if (key.endsWith(".futures.rules")) {
                result = Component.literal("\n").append(label("stop")).append(" " + args[0] + "  ·  ")
                        .append(label("take")).append(" " + args[1] + "  ·  " + args[2]);
            } else if (key.endsWith(".futures.long") || key.endsWith(".futures.short")) {
                result = label(key.substring(key.lastIndexOf('.') + 1));
            } else if (key.endsWith(".spot_failed") || key.endsWith(".futures.invalid")) {
                result = label("trade_rejected");
            } else if (key.endsWith(".order_saved") || key.endsWith(".order_cancelled")
                    || key.endsWith(".futures.limit_saved") || key.endsWith(".futures.limit_cancelled")
                    || key.endsWith(".futures.protected")) {
                result = label("change_saved");
            } else {
                result = Component.translatable(key, args).withStyle(text.getStyle());
            }
        }
        for (Component child : text.getSiblings()) result.append(withoutButtons(child));
        return result;
    }

    private static String moneyArgument(Object value) {
        String raw = value instanceof Component component ? component.getString() : value.toString();
        try {
            String amount = CompactAmounts.moneyFull(new BigDecimal(raw));
            return raw.startsWith("+") ? "+" + amount : amount;
        } catch (NumberFormatException ignored) {
            return raw;
        }
    }

    private static String quoteArgument(Object value) {
        try { return CompactAmounts.previewQuote(new BigDecimal(value.toString())); }
        catch (NumberFormatException ignored) { return value.toString(); }
    }

    private void send(String command) {
        if (valid() && !closing) {
            ExchangeWire.action(new ExchangeWire.Action(menu, command));
            playSound();
        }
    }

    private void trade() {
        if(frozenMarket()){toast(label("market_frozen"));return;}
        if (staticMarket() && (futures() || !"market".equals(kind))) return;
        boolean simple= simpleMode()&&simpleTradeForm&&!futures();
        if(simple){
            var reason=simpleTradeReason(simpleRestriction());
            if(reason!=null){toast(reason);return;}
        }
        var limits = calculateTradeLimit();
        if (!simple&&!limits.canSubmit()) {
            toast(label(limits.exceeded() ? "trade_limit_exceeded"
                    : quote() == null ? "market_unavailable" : "invalid_amount"));
            return;
        }
        rememberForm();
        BigDecimal orderAmount = amountValue(amountText);
        BigDecimal orderThreshold = kind.equals("market") ? null : decimalValue(thresholdText);
        if (!positive(orderAmount) || !kind.equals("market") && !positive(orderThreshold)) {
            toast(label("invalid_amount"));
            return;
        }
        String amountArgument = orderAmount.toPlainString();
        String thresholdArgument = orderThreshold == null ? "" : orderThreshold.toPlainString();
        String asset = prefs.asset.name();
        if (futures()) {
            String basic = asset + (buying ? " long " : " short ") + amountArgument + " " + prefs.leverage;
            var preview = futurePreview();
            if (preview == null || !validProtectionInput(stopText, stopReturn) || !validProtectionInput(takeText, takeReturn)
                    || stopReturn != null && entryTrigger(preview, true, stopReturn) == null
                    || takeReturn != null && entryTrigger(preview, false, takeReturn) == null) {
                toast(label("invalid_trigger"));
                return;
            }
            String stopValue = protectionArgument(stopText, stopReturn);
            String takeValue = protectionArgument(takeText, takeReturn);
            String protection = stopValue.equals("0") && takeValue.equals("0") ? "" : " protection " + stopValue + " " + takeValue;
            send(kind.equals("limit") ? "futures limit create " + basic + " " + thresholdArgument + protection
                    : "futures open " + basic + protection);
        } else if (kind.equals("market")) {
            send("spot " + (buying ? "buy " : "sell ") + asset + " " + amountArgument);
        } else {
            send("order create " + asset + " " + kind + (buying ? " buy " : " sell ") + amountArgument + " " + thresholdArgument);
        }
    }

    private static boolean validProtectionInput(String text, BigDecimal relative) {
        return relative != null || text.isBlank() || decimalValue(text) != null;
    }

    private static String protectionArgument(String text, BigDecimal relative) {
        if (relative != null) return "r" + relative.toPlainString();
        var value = decimalValue(text);
        return positive(value) ? value.toPlainString() : "0";
    }

    private void changeKind() {
        if (staticMarket()) return;
        List<String> choices = futures() || buying ? List.of("market", "limit")
                : List.of("market", "limit", "stop_loss", "take_profit", "trailing_absolute", "trailing_percent");
        var buttons = choices.stream().map(choice -> new Choice(label(choice), () -> {
            kind = choice;
            dismiss();
            refreshWidgets();
        }, VIOLET)).toList();
        showDialog(new Dialog(label("order_type"), buttons, null));
    }

    private TradeLimit calculateTradeLimit() {
        if (account == null || amount == null) return UNKNOWN_LIMIT;
        BigDecimal fieldAmount = amountValue(amount.getValue());
        BigDecimal entered = positive(fieldAmount) ? fieldAmount : BigDecimal.ZERO;
        if (futures()) {
            var capacity = account.futuresCapacity();
            var entry = futuresEntryPrice();
            if (capacity == null || entry == null) return UNKNOWN_LIMIT;
            int rules = (stopReturn != null || positive(decimalValue(stop == null ? stopText : stop.getValue())) ? 1 : 0)
                    + (takeReturn != null || positive(decimalValue(take == null ? takeText : take.getValue())) ? 1 : 0);
            boolean limitOrder = kind.equals("limit");
            int needed = limitOrder ? Math.max(1, rules) : rules;
            boolean available = (limitOrder || capacity.positionSpace()) && needed <= capacity.orderSlots()
                    && capacity.margin().compareTo(MIN_TRADE_USDT) >= 0;
            BigDecimal margin = available ? capacity.margin() : BigDecimal.ZERO;
            BigDecimal coins = FuturesMath.quantity(margin.multiply(BigDecimal.valueOf(prefs.leverage)), entry);
            boolean exceeded = entered.compareTo(margin) > 0;
            return new TradeLimit(margin, coins, exceeded, !exceeded && quote() != null
                    && entered.compareTo(MIN_TRADE_USDT) >= 0 && futurePreview() != null);
        }
        var rate = spotTradePrice();
        var held = holding(prefs.asset);
        if (rate == null || held == null || buying && held.availableSupply() == null) return UNKNOWN_LIMIT;
        BigDecimal cap = buying ? SpotMath.buyQuantityCap(account.free(),rate).min(held.availableSupply()) : held.free();
        cap = cap.min(ExchangeRates.MAX_TOKEN_QUANTITY).max(BigDecimal.ZERO).setScale(8, RoundingMode.DOWN);
        if (cap.multiply(rate).compareTo(ExchangeRates.MIN_SPOT_TRADE_USDT) < 0) cap = BigDecimal.ZERO;
        var total = spotByTotal && spotTotal != null ? amountValue(spotTotal.getValue()) : null;
        if (positive(total)) entered = total.divide(rate, 8, RoundingMode.DOWN);
        boolean exceeded = entered.compareTo(cap) > 0;
        return new TradeLimit(cap, cap, exceeded, !exceeded && positive(fieldAmount)
                && fieldAmount.multiply(rate).compareTo(ExchangeRates.MIN_SPOT_TRADE_USDT) >= 0);
    }

    private void setPortion(int percent) {
        var cap = calculateTradeLimit().inputCap();
        if (cap == null || cap.signum() <= 0) return;
        spotByTotal = false;
        updateField(amount, CompactAmounts.exact(cap.multiply(BigDecimal.valueOf(percent)).movePointLeft(2).setScale(8, RoundingMode.DOWN)));
        syncSpotForm();
    }

    private void transfer() {
        showDialog(new Dialog(label("transfer"), List.of(), null));
        transferAsset = null;
        cashForm = CashForm.TRANSFER;
        createCashFields("", "");
    }

    private void createCashFields(String primary, String secondary) {
        Area area = modalBox();
        var simple=simpleMode()&&cashForm==CashForm.TRANSFER?simpleTransfer(area):null;
        if (cashForm == CashForm.TRANSFER) {
            Area recipient=simple==null?new Area(area.x()+12,area.y()+55,area.width()-24,17):box(simple.recipient());
            modalSecond = new ExchangeField(font, recipient, label("recipient"));
            modalSecond.setMaxLength(16);
            modalSecond.setFilter(value -> value.matches("[A-Za-z0-9_]{0,16}"));
            modalSecond.setValue(secondary);
        }
        String unit = cashForm == CashForm.TRANSFER && transferAsset != null ? transferAsset.name() : "USDT";
        Area amountArea=simple==null?new Area(area.x()+12,area.y()+75,area.width()-24,19):box(simple.amount());
        modalInput=new ExchangeField(font,amountArea,label("amount_unit",unit));
        int wholeDigits = cashWholeDigits();
        modalInput.setMaxLength(wholeDigits + 9);
        modalInput.setFilter(value -> numericInput(value, wholeDigits, 8));
        modalInput.setValue(primary);
        modalInput.setFocused(modalSecond == null);
        if (modalSecond != null) modalSecond.setFocused(true);
    }

    private BigDecimal cashMaximum() {
        return transferAsset == null ? ExchangeRates.MAX_USDT : ExchangeRates.MAX_TOKEN_QUANTITY;
    }

    private int cashWholeDigits() { return cashMaximum().toBigIntegerExact().toString().length(); }

    private BigDecimal cashValue(String value) {
        var parsed = numericValue(value, cashWholeDigits(), 8);
        return parsed != null && parsed.compareTo(cashMaximum()) <= 0 ? parsed : null;
    }

    private void submitCash() {
        modalError = null;
        BigDecimal amount = cashValue(modalInput.getValue());
        if (!positive(amount)) { modalError = label("invalid_amount"); return; }
        if (cashForm == CashForm.TRANSFER) {
            var available = transferAvailable();
            if (available == null || amount.compareTo(available) > 0) {
                modalError = label(available == null ? "unavailable" : "transfer_insufficient");
                return;
            }
            String name = modalSecond.getValue();
            if (name.isEmpty()) { modalError = label("recipient"); return; }
            String argument = amount.toPlainString();
            String command = transferAsset == null ? "transfer " + name + " " + argument
                    : "transfer_asset " + name + " " + transferAsset.name() + " " + argument;
            dismiss();
            send(command);
        }
    }

    private void sellAll(MarketAsset asset) {
        var holding = holding(asset);
        if (holding == null || holding.free().signum() <= 0) { toast(label("nothing_to_sell")); return; }
        if (holding.free().compareTo(ExchangeRates.MAX_TOKEN_QUANTITY) > 0) {
            toast(label("trade_limit_exceeded"));
            return;
        }
        send("spot sell " + holding.asset().name() + " " + holding.free().stripTrailingZeros().toPlainString());
    }

    private void manageAsset(ExchangeWire.Holding item) {
        var asset = item.asset();
        showDialog(new Dialog(Component.empty(), List.of(
                new Choice(label("buy"), () -> openAssetChart(asset, Tab.SPOT, true), GREEN),
                new Choice(label("sell"), () -> openAssetChart(asset, Tab.SPOT, false), RED),
                new Choice(label("sell_all"), () -> { dismiss(); sellAll(asset); }, RED),
                new Choice(label("open_chart"), () -> openAssetChart(asset, Tab.SPOT, true), VIOLET)), null));
        modalCoin = asset;
        detailHolding = item;
    }

    private void openAssetChart(MarketAsset asset, Tab destination, boolean buy) {
        if (destination == Tab.FUTURES && staticMarket()) return;
        dismiss();
        prefs.asset = asset;
        if (destination == Tab.FUTURES) prefs.futuresBuying=buy; else prefs.spotBuying=buy;
        if (tab == destination) restoreTradeSelectors();
        if (tab == destination) {
            String positionId = selectedPosition;
            changeChart();
            selectedPosition = positionId;
        }
        else {
            switchTab(destination);
            preferencesChanged();
        }
    }

    private void managePosition(ExchangeWire.Position position) {
        if (staticMarket()) return;
        String id = position.id();
        var actions = new ArrayList<Choice>();
        actions.add(new Choice(label("close_position"), () -> { dismiss(); send("futures close " + id); }, ORANGE));
        actions.add(new Choice(label("increase"), () -> prompt(label("increase"), value -> {
            var margin = amountValue(value);
            return positive(margin) ? "futures increase " + id + " " + margin.toPlainString() : null;
        }, ""), BLUE));
        actions.add(new Choice(label("add_margin"), () -> prompt(label("add_margin"), value -> {
            var margin = amountValue(value);
            return positive(margin) ? "futures margin " + id + " " + margin.toPlainString() : null;
        }, ""), VIOLET));
        for (String rule : List.of("stop_loss", "take_profit", "trailing_absolute", "trailing_percent")) {
            actions.add(new Choice(label(rule), () -> editProtection(position, rule), MUTED));
        }
        actions.add(new Choice(label("open_chart"),
                () -> openAssetChart(position.asset(), Tab.FUTURES, position.side().equals("LONG")), VIOLET));
        showDialog(new Dialog(Component.empty(), actions, null));
        modalCoin = position.asset();
        detailPosition = position;
    }

    private void manageOrder(ExchangeWire.Order order, boolean futureOrder) {
        if (staticMarket()) return;
        selectedOrder = order.id();
        showDialog(new Dialog(label("manage_order", order.asset().name()), List.of(
                new Choice(label("edit"), () -> editOrder(order, futureOrder), BLUE),
                new Choice(label("close"), () -> { dismiss(); requestCancel(order, futureOrder); }, RED)), null));
    }

    private void editProtection(ExchangeWire.Position position, String rule) {
        if (rule.equals("stop_loss") || rule.equals("take_profit")) {
            openProtection(position, rule.equals("stop_loss"));
            return;
        }
        prompt(label("protection_value", label(rule)), value -> {
            var threshold = decimalValue(value);
            return threshold != null ? "futures protect " + position.id() + " " + rule + " " + threshold.toPlainString() : null;
        }, "");
    }

    private void openProtection(ExchangeWire.Position position, boolean stopRule) {
        showDialog(new Dialog(label(stopRule ? "stop_loss" : "take_profit"), List.of(), value ->
                position == null || !validProtectionInput(value, modalReturn) ? null
                        : "futures protect " + position.id() + (stopRule ? " stop_loss " : " take_profit ")
                        + protectionArgument(value, modalReturn)));
        protectingPosition = position;
        protectionForm = true;
        protectionForStop = stopRule;
        createModalInput();
        var value = position == null ? stopRule ? stopText : takeText
                : CompactAmounts.exact(stopRule ? position.stop() : position.take());
        updateField(modalInput, value);
        modalReturn = position == null ? stopRule ? stopReturn : takeReturn : null;
    }

    private FuturePreview protectionPreview() {
        var position = protectingPosition;
        if (position == null) return futurePreview();
        return new FuturePreview(position.margin(), position.entry(), position.size(), position.quantity(),
                position.liquidation(), position.side().equals("LONG"));
    }

    private BigDecimal modalTrigger(BigDecimal roi) {
        if (protectingPosition == null) return entryTrigger(protectionPreview(), protectionForStop, roi);
        BigDecimal value = trigger(protectionPreview(), protectionForStop, roi);
        if (value == null) return null;
        var current = freshRow(protectingPosition.asset(), true);
        if (current == null || current.mark() == null) return value;
        boolean greater = protectingPosition.side().equals("LONG") != protectionForStop;
        return current.mark().compareTo(value) == 0 || (value.compareTo(current.mark()) > 0) != greater ? null : value;
    }

    private Area protectionQuick(Area area, int index) {
        int width = (area.width() - 22) / 5;
        return new Area(area.x() + 11 + index * width, modalInput.getY() - 18, width - 2, 14);
    }

    private void editOrder(ExchangeWire.Order order, boolean futureOrder) {
        if (staticMarket()) return;
        showDialog(new Dialog(label("manage_order", order.asset().name()), List.of(), null));
        editingOrder = order;
        editingFuturesOrder = futureOrder;
        createModalInput();
        modalInput.setValue(CompactAmounts.exact(order.amount()));
        modalSecond.setValue(CompactAmounts.exact(order.trigger()));
    }

    private void prompt(Component description, Function<String, String> action, String initial) {
        showDialog(new Dialog(description, List.of(), action));
        if (modalInput != null) modalInput.setValue(initial);
    }

    private void assetInfo() {
        showDialog(new Dialog(label("asset_info"), List.of(new Choice(label("close"), this::dismiss, VIOLET)), null));
        assetDetails = true;
    }

    private void renderAssetInfo(GuiGraphicsExtractor graphics, Area area) {
        var asset = prefs.asset;
        var row = marketRows().get(asset);
        var quote = quote();
        var holding = holding(asset);
        int pad = 8, gap = 6, quoteHeight = 15, cardGap = 4;
        int bodyTop = area.y() + pad;
        int bodyBottom = choiceBox(area, 0, 1).y() - pad;
        int room = bodyBottom - bodyTop;
        if (room < 78 || area.width() < 100) return;
        int compactGap = room < 104 ? 4 : gap;
        int cardHeight = Math.min(28, Math.max(20, (room - 46) / 3));
        int identityHeight = room - 2 * compactGap - quoteHeight - 2 * cardHeight - cardGap;
        int center = area.x() + area.width() / 2;
        int identityWidth = Math.min(218, area.width() - 2 * pad);
        var title = Component.literal(asset.displayName() + " · " + asset.name());
        Area identity = new Area(center - identityWidth / 2, bodyTop, identityWidth, identityHeight);
        pixelFrame(graphics, identity, CARD_FRAME, CHART);
        if (identityHeight >= 42) {
            int icon = Math.min(34, identityHeight - 19);
            CoinAtlas.draw(graphics, asset.name(), center - icon / 2, bodyTop + 4, icon);
            centerScaled(graphics, title.getString(), center, bodyTop + icon + 7, identityWidth - 12, 1F, TEXT, true);
        } else {
            int icon = Math.max(8, Math.min(20, identityHeight - 6));
            int titleWidth = Math.min(identityWidth - icon - 16, textWidth(title.getString(), true));
            int start = center - (icon + 5 + titleWidth) / 2;
            CoinAtlas.draw(graphics, asset.name(), start, bodyTop + (identityHeight - icon) / 2, icon);
            text(graphics, title, start + icon + 5, bodyTop + (identityHeight - 9) / 2, titleWidth, TEXT, true);
        }
        int quoteY = identity.bottom() + compactGap;
        int half = identityWidth / 2;
        Area priceBox = new Area(identity.x(), quoteY, half - 2, quoteHeight);
        Area changeBox = new Area(center + 3, quoteY, half - 3, quoteHeight);
        graphics.fill(center, quoteY + 2, center + 1, quoteY + quoteHeight - 2, themed(LINE));
        var cached = quote == null ? staleMarketDisplay(asset, futures()) : null;
        numberText(graphics, priceBox, 2, quote != null ? quote.price() : cached == null ? null : cached.price(),
                USDT_SUFFIX, cached == null ? BLUE : MUTED, true);
        var change = quote == null ? null : quote.change();
        if (cached != null) {
            text(graphics, staleSpotLabel(cached), changeBox.x() + 4,
                    changeBox.y() + (quoteHeight - 9) / 2, changeBox.width() - 8, MUTED, false);
            if (priceBox.contains(mouseX, mouseY) || changeBox.contains(mouseX, mouseY))
                exactTooltip = Component.literal(CompactAmounts.exact(cached.price()) + USDT_SUFFIX)
                        .append("\n").append(staleSpotLabel(cached));
        } else {
            fitText(graphics, CompactAmounts.money(change) + (change == null ? "" : "%"),
                    changeBox.x() + 4, changeBox.y() + (quoteHeight - 9) / 2, changeBox.width() - 8, signColor(change));
            hoverExact(changeBox, change, "%");
        }
        int cardsY = quoteY + quoteHeight + compactGap;
        String[] names = {"cap", "volume", "high", "low", "supply", "world", "supply_free", "own"};
        BigDecimal[] values = {row == null ? null : row.cap(), quote == null ? null : quote.volume(),
                quote == null ? null : quote.high(), quote == null ? null : quote.low(), row == null ? null : row.supply(),
                holding == null ? null : holding.worldTotal(), holding == null ? null : holding.availableSupply(),
                holding == null ? null : holding.total()};
        int cardsWidth = area.width() - 2 * pad;
        int usableWidth = cardsWidth - 3 * cardGap;
        for (int i = 0; i < names.length; i++) {
            int col = i % 4;
            int left = usableWidth * col / 4, right = usableWidth * (col + 1) / 4;
            Area card = new Area(area.x() + pad + left + col * cardGap,
                    cardsY + (i / 4) * (cardHeight + cardGap), right - left, cardHeight);
            int color = i >= 5 ? VIOLET : i == 2 ? GREEN : i == 3 ? RED : TEXT;
            if (i == 0) metric(graphics, card, label(names[i]), values[i], color, " USD");
            else {
                pixelFrame(graphics, card, CARD_FRAME, 0xff20223b);
                fitText(graphics, label(names[i]).getString(), card.x()+5, card.y()+3, card.width()-10, MUTED);
                numberText(graphics, new Area(card.x(), card.y() + 11, card.width(), 12), 6, values[i], i == 2 || i == 3 ? USDT_SUFFIX : "", color, false);
                hoverExact(card, values[i], i == 2 || i == 3 ? USDT_SUFFIX : "");
            }
        }
    }

    private void requestHistory() {
        request(Query.HISTORY, 0);
        historyRetryAt = tick + 40;
    }

    private void changeChart() {
        chart.clear();
        axisDrag = null;
        lastAxisClick = null;
        selectedPosition = selectedOrder = null;
        candlePending = false;
        drawerRows = null;
        candleState = "WAITING";
        lastChart = tick - 20;
        drawer = false;
        refreshWidgets();
    }

    private ExchangeWire.Holding holding(MarketAsset market) {
        if (account == null) return null;
        return account.holdings().stream().filter(item -> item.asset() == market).findFirst().orElse(null);
    }

    private ExchangeWire.Position position(String id) {
        if (account == null) return null;
        return account.positions().stream().filter(row -> row.id().equals(id)).findFirst().orElse(null);
    }

    private List<ExchangeWire.Order> orders() {
        return account == null ? List.of() : futures() ? account.futuresOrders() : account.spotOrders();
    }

    private EnumMap<MarketAsset, ExchangeWire.Quote> marketRows() { return futures() ? future : spot; }

    private ExchangeWire.Quote quote() {
        return freshRow(prefs.asset, futures());
    }

    private ExchangeWire.Quote freshRow(MarketAsset asset, boolean futuresMode) {
        long now = System.nanoTime();
        var row = (futuresMode ? future : spot).get(asset);
        long received = futuresMode ? futuresNanos : spotNanos;
        return !(futuresMode && frozenMarket()) && received != 0 && row != null && row.price() != null
                && now - received + row.ageMillis() * 1_000_000L <= QUOTE_TTL ? row : null;
    }

    private ExchangeWire.LastSpotDisplay staleSpotDisplay(MarketAsset asset) {
        return staleMarketDisplay(asset, false);
    }

    // Informational price only; execution always goes through freshRow and the server.
    private ExchangeWire.LastSpotDisplay staleMarketDisplay(MarketAsset asset, boolean futuresMode) {
        long received = futuresMode ? futuresNanos : spotNanos;
        if (disabledMarket() || (!futuresMode && frozenMarket()) || received == 0) return null;
        var raw = (futuresMode ? future : spot).get(asset);
        if (raw == null || !"TRADING".equals(raw.status())) return null;
        long elapsed = Math.max(0, (System.nanoTime() - received) / 1_000_000L);
        if (raw.price() != null) return new ExchangeWire.LastSpotDisplay(raw.price(), raw.ageMillis() + elapsed);
        var saved = raw.lastSpot();
        if (saved == null || saved.ageMillis() == null) return saved;
        return new ExchangeWire.LastSpotDisplay(saved.price(), saved.ageMillis() + elapsed);
    }

    private static Component staleSpotLabel(ExchangeWire.LastSpotDisplay quote) {
        return quote.ageMillis() == null ? label("market_last_unknown")
                : Component.translatable("gui.crypto_exchange.market_last_age", quote.ageMillis() / 1000);
    }

    private boolean canLoadCandles() {
        if (staticMarket() || simpleMode()&&simpleTradeForm) return false;
        var row = marketRows().get(prefs.asset);
        return row != null && row.status().equals("TRADING");
    }

    private static String price(BigDecimal value) { return CompactAmounts.quoteNumber(value); }
    private static boolean positive(BigDecimal value) {
        return value != null && value.signum() > 0;
    }

    // The background is composed explicitly before the frame. Screen.render renders it again
    // in 1.21.1 unless overridden, which would blur already-painted menu content.
    @Override public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partial) {}

    @Override
    @SuppressWarnings("deprecation")
    public void extractRenderState(GuiGraphicsExtractor graphics, int mx, int my, float partial) {
        if (window == null) return;
        
        extractBlurredBackground(graphics);
        EconomyStyle.worldBackdrop(graphics, width, height, 1F);
        drawFrame(graphics, closing ? -1 : mx, closing ? -1 : my, partial);
        navigation.rendered();
    }

    private void drawFrame(GuiGraphicsExtractor graphics, int mx, int my, float partial) {
        visibleLists.clear();
        orderTargets.clear();
        portfolioTargets.clear();
        positionTargets.clear();
        marketPickerTargets.clear();
        currencyPickerTargets.clear();
        positionBody = null;
        mouseX = mx;
        mouseY = my;
        exactTooltip = null;
        historyTooltip = null;
        tradeLimit = trading() && !fullscreen ? calculateTradeLimit() : UNKNOWN_LIMIT;
        long now = System.nanoTime();
        double elapsed = Math.max(0, Math.min(.05, (now - drawerTime) / 1_000_000_000.0));
        drawerTime = now;
        double step = elapsed * prefs.animationSpeed * 6;
        frameStep = step;
        // In the short layout the market overlay replaces the lower controls, so switch atomically.
        drawerProgress = shortMarketDrawer() ? (drawer ? 1 : 0)
                : drawer ? Math.min(1, drawerProgress + step) : Math.max(0, drawerProgress - step);
        drawnDirectButtons.clear();
        EconomyStyle.window(graphics, window.x(), window.y(), window.width(), window.height());
        renderHeader(graphics);
        if (trading()) {
            if(simpleMode())renderSimpleCoin(graphics,mx,my);
            else renderTrading(graphics,mx,my);
        } else {
            surface(graphics, content, PANEL);
            if (tab == Tab.PORTFOLIO) {if(simpleMode())renderSimpleWallet(graphics);else renderPortfolio(graphics);}
            else if (tab == Tab.HISTORY) {
                renderHistory(graphics, history, content, bodyScroll);
            }
            else {if(simpleMode())renderSimpleSettings(graphics);else renderSettings(graphics);}
        }
        renderFooter(graphics);
        if (search != null) search.setVisible(drawerProgress >= .9);
        if (drawerSort != null) drawerSort.visible = drawerProgress >= .9;
        boolean modal = welcome || dialog != null;
        super.extractRenderState(graphics, modal ? -1 : mx, modal ? -1 : my, partial);
        renderBalances(graphics);
        if (statusText != null && tick < statusUntil && dialog == null && !welcome && !simpleMode()) {
            Area notice = new Area(window.x() + 9, window.bottom()-36, window.width() - 18, 17);
            surface(graphics, notice, PANEL);
            text(graphics, statusText, notice.x() + 5, notice.y() + 4, notice.width() - 10, TEXT, false);
        }
        if (modal) {
            // Complete the font batch before the higher-Z translucent scrim; otherwise
            // queued badge digits can fail depth testing behind the already drawn scrim.
            
            exactTooltip = null;
            renderDialog(graphics, mx, my, partial);
        }
        else if (exactTooltip != null) drawTooltip(graphics, exactTooltip, mx, my);
        directButtonHover.keySet().retainAll(drawnDirectButtons);
    }

    private void renderHeader(GuiGraphicsExtractor graphics) {
        int x = window.x() + 7, y = window.y() + 4;
        if(simpleMode()){
            if(trading()){
                simpleCoinIcon(graphics,prefs.asset,x+2,y+4,18);
                text(graphics,simpleTabLabel(tab),x+25,y+9,usdtBadge.x()-x-30,TEXT,true);
            }else{
                var a=ExchangeSimpleLayout.centeredHeader(
                        new ExchangeSimpleLayout.Box(window.x(),window.y(),window.width(),window.height()),usdtBadge.x(),y+9);
                walletCentered(graphics,simpleTabLabel(tab),box(a),TEXT);
            }
            graphics.horizontalLine(window.x()+2,window.right()-3,window.y()+HEADER_DIVIDER_Y,themed(LINE));
            return;
        }
        
        if (!CoinAtlas.drawShape(graphics, LOGO, x, y, 28)) {
            graphics.blit(LOGO, x, y, x + 28, y + 28, 0F, 1F, 0F, 1F);
        }
        if (window.width() >= 480) {
            text(graphics, label("open"), x + 32, y + 10, Math.max(0,40+font.width(label("open"))+8-43), TEXT, true);
        }
        graphics.horizontalLine(window.x() + 2, window.right() - 3, window.y() + HEADER_DIVIDER_Y, themed(LINE));
    }

    private void renderBalances(GuiGraphicsExtractor graphics) {
        if (usdtBadge == null) return;
        BigDecimal free = account == null ? null : account.free();
        var drawn = balanceDisplay.renderNamed(graphics, font, free, minecraft.getLanguageManager().getSelected(),
                usdtBadge.right(), usdtBadge.y(), usdtBadge.width());
        if (drawn != null) hoverMoney(new Area(drawn.x(), drawn.y(), drawn.w(), drawn.h()), free, USDT_SUFFIX);
    }

    private void fitText(GuiGraphicsExtractor graphics, String value, int x, int y, int max, int color) {
        fitText(graphics, value, x, y, max, color, 1F);
    }

    private void fitText(GuiGraphicsExtractor graphics, String value, int x, int y, int max, int color, float maxScale) {
        if (max <= 0) return;
        int length = textWidth(value, false);
        float scale = Math.min(maxScale, max / (float) Math.max(1, length));
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y + (1 - scale) * 4);
        graphics.pose().scale(scale, scale);
        text(graphics, Component.literal(value), 0, 0, length + 1, color, false);
        graphics.pose().popMatrix();
    }

    private void numberText(GuiGraphicsExtractor graphics, Area box, int padding, BigDecimal number, String unit, int color, boolean right) {
        int max = box.width() - padding - 4;
        if (max <= 0) return;
        boolean usdt=USDT_SUFFIX.equals(unit);
        String value = CompactAmounts.withUnit(usdt?CompactAmounts.quoteNumber(number):CompactAmounts.groupedExact(number), unit);
        if(usdt&&number!=null&&number.abs().compareTo(BigDecimal.valueOf(1000))>=0&&textWidth(value,false)>max)
            value=CompactAmounts.withUnit(CompactAmounts.compactMoney(number),unit);
        for (int precision = 8; !usdt && number != null && textWidth(value, false) > max && precision >= 1; precision--) {
            value = CompactAmounts.withUnit(CompactAmounts.format(number, precision), unit);
            if (textWidth(value, false) <= max) break;
        }
        int length = textWidth(value, false);
        int x = right ? box.right() - 4 - Math.min(length, max) : box.x() + padding;
        int y = box.y() + (box.height() - 9) / 2;
        fitText(graphics, value, x, y, max, color);
        hoverExact(box, number, unit);
    }

    private void moneyText(GuiGraphicsExtractor graphics, Area box, BigDecimal amount, String unit, int color, boolean right) {
        int width = box.width() - 6;
        if (width <= 0) return;
        String suffix = unit.isEmpty() ? USDT_SUFFIX : unit;
        String value = CompactAmounts.withUnit(CompactAmounts.money(amount), suffix);
        int left = right ? box.right() - 3 - Math.min(width, textWidth(value, false)) : box.x() + 3;
        fitText(graphics, value, left, box.y() + (box.height() - 9) / 2, width, color);
        hoverMoney(box, amount, suffix);
    }

    private void hoverMoney(Area area, BigDecimal amount, String unit) {
        if (area.contains(mouseX, mouseY) && amount != null) {
            String full = CompactAmounts.moneyFull(amount);
            exactTooltip = Component.literal(CompactAmounts.withUnit(full, unit));
        }
    }

    private Area marketInfoArea() {
        return new Area(quoteBar.right() - 49, quoteBar.y() + (quoteBar.height() - 18) / 2, 43, 18);
    }

    private void renderTrading(GuiGraphicsExtractor graphics, int mx, int my) {
        surface(graphics, quoteBar, PANEL);
        int x = quoteBar.x() + 78, y = quoteBar.y() + 7;
        int availableRight = marketInfoArea().x() - 4;
        int pairX = x + 18, inlinePriceX = x + 101;
        int inlinePriceWidth = Math.min(76, availableRight - inlinePriceX);
        boolean inline = inlinePriceWidth >= 48;
        CoinAtlas.draw(graphics, prefs.asset.name(), x, y, 15);
        fitText(graphics, prefs.asset.name() + "/USDT", pairX, y + (inline ? 2 : 0),
                Math.min(76, availableRight - pairX), TEXT);
        var quote = quote();
        Area price = inline ? new Area(inlinePriceX, y - 2, inlinePriceWidth, 17)
                : new Area(pairX, quoteBar.bottom() - 12, Math.max(0, availableRight - pairX), 12);
        var stale = quote == null ? staleMarketDisplay(prefs.asset, futures()) : null;
        var displayedPrice = quote != null ? quote.price() : stale == null ? null : stale.price();
        numberText(graphics, price, 0, displayedPrice, USDT_SUFFIX, quote == null ? MUTED : GREEN, false);
        if (stale != null && price.contains(mx, my)) {
            exactTooltip = Component.literal(CompactAmounts.exact(stale.price()) + USDT_SUFFIX)
                    .append(" · ").append(staleSpotLabel(stale));
        } else if (quote != null) hoverExact(price, quote.price(), USDT_SUFFIX);
        int start = x + 178;
        int cell = (availableRight - start) / 4;
        if (inline && cell >= 32 && quote != null) {
            int statsY = Math.min(y, quoteBar.bottom() - 22);
            int color = quote.change() != null && quote.change().signum() < 0 ? RED : GREEN;
            marketStat(graphics, start, statsY, cell, "change", quote.change(), "%", color);
            marketStat(graphics, start + cell, statsY, cell, "high", quote.high(), USDT_SUFFIX, TEXT);
            marketStat(graphics, start + cell * 2, statsY, cell, "low", quote.low(), USDT_SUFFIX, TEXT);
            marketStat(graphics, start + cell * 3, statsY, cell, "volume", quote.volume(), "", TEXT);
        }
        surface(graphics, chartPanel, CHART);
        if (chart.hasData() && chartPlot.height() >= 20) {
            boolean covered = shownDrawer().contains(mx, my) || dialog != null || welcome;
            var markerTooltip = chart.render(graphics, chartText, chartPlot, covered ? -1 : mx, covered ? -1 : my, prefs,
                    quote == null || frozenMarket() ? null : quote.price(), tradingLines(), !futures() && account != null && account.markerAsset() == prefs.asset
                            ? account.markers() : List.of());
            if (markerTooltip != null) exactTooltip = markerTooltip;
        }
        if (frozenMarket() || quote == null || !chart.hasData()) {
            var raw = marketRows().get(prefs.asset);
            boolean pairUnavailable = raw != null && (raw.status().equals("DELISTED") || raw.status().equals("PAUSED"));
            Component reason = staticMarket() ? staticMarketLabel() : pairUnavailable ? label("pair_unavailable")
                    : quote != null ? label(candlePending ? "loading_chart" : candleState.equals("LIVE") ? "loading_chart" : healthKey(candleState))
                    : stale != null ? staleSpotLabel(stale) : canLoadCandles() ? label("market_stale") : marketStatus();
            int messageY = chart.hasData() ? chartPlot.y() + 6 : chartPlot.y() + chartPlot.height() / 2;
            text(graphics, reason, chartPlot.x() + 7, messageY, chartPlot.width() - 12, MUTED, false);
        }
        if (!fullscreen) {
            surface(graphics, trade, PANEL);
            if (futures() && leverageThumb > 0) {
                Area block = new Area(trade.x() + 7, leverageThumb, trade.width() - 14, 68);
                pixelFrame(graphics, block, CARD_FRAME, CHART);
                String selected = prefs.leverage + "×";
                int valueWidth = textWidth(selected, true);
                fitText(graphics, label("leverage_heading").getString(), block.x() + 5, block.y() + 5, block.width() - valueWidth - 15, MUTED);
                text(graphics, Component.literal(selected), block.right() - valueWidth - 5, block.y() + 5, valueWidth, TEXT, true);
            }
            if (futures() && protectionY > 0) {
                for (int index = 0; index < 2; index++) {
                    Area block = new Area(trade.x() + 7, protectionY + index * (PROTECTION_HEIGHT + PANEL_GAP),
                            trade.width() - 14, PROTECTION_HEIGHT);
                    pixelFrame(graphics, block, CARD_FRAME, CHART);
                    fitText(graphics, label(index == 0 ? "stop_loss" : "take_profit").getString(),
                            block.x() + 5, block.y() + 3, block.width() - 10, MUTED);
                }
            }
            renderTradePreview(graphics);
            if (!drawer || !shortMarketDrawer()) renderLower(graphics);
        }
        if (drawerProgress > 0) renderDrawer(graphics);
    }

    private void renderTradePreview(GuiGraphicsExtractor graphics) {
        if (!futures()) {
            if (spotTotal == null) return;
            var geometry=spotGeometry();
            var owned=holding(prefs.asset);
            Area balance=box(geometry.balance());
            if(balance.height()>0){
                CoinAtlas.draw(graphics,prefs.asset.name(),balance.x(),balance.y()-1,11);
                BigDecimal available=owned==null?account==null?null:BigDecimal.ZERO:owned.free();
                String caption=prefs.asset.name()+" · "+label("available_balance",CompactAmounts.compactQuantity(available)).getString();
                Area labelArea=new Area(balance.x()+14,balance.y(),balance.width()-14,balance.height());
                fitText(graphics,caption,labelArea.x(),labelArea.y(),labelArea.width(),MUTED);
                hoverExact(balance,available," "+prefs.asset.name());
            }
            renderAvailableTrade(graphics,box(geometry.available()));
            Area warning=box(geometry.warning());
            if(warning.height()>0&&tradeLimit.exceeded())centerScaled(graphics,label("trade_limit_exceeded").getString(),
                    warning.x()+warning.width()/2,warning.y(),warning.width(),1F,RED,false);
            Area card=box(geometry.preview());
            if(card.height()<20)return;
            pixelFrame(graphics,card,CARD_FRAME,CHART);
            int right = Math.min(69, card.width() / 3);
            int labelX = card.x() + 6, labelY = card.y() + 3;
            int labelWidth = card.width() - right - 8;
            var rate = spotTradePrice();
            var entered = amountValue(amount.getValue());
            BigDecimal total = rate == null || !positive(entered) ? null : entered.multiply(rate);
            String value = total == null ? "—" : CompactAmounts.money(total) + " USDT";
            int amountY = card.bottom() - 13;
            if (amountY - labelY >= font.lineHeight) {
                text(graphics, label("estimated_label"), labelX, labelY, labelWidth, MUTED, false);
                fitText(graphics, value, labelX, amountY, labelWidth, TEXT);
            } else {
                int row = (card.height() - 5) / 2;
                float scale = Math.min(1F, (row - 1F) / font.lineHeight);
                fitText(graphics, label("estimated_label").getString(), labelX, labelY, labelWidth, MUTED, scale);
                fitText(graphics, value, labelX, labelY + row, labelWidth, TEXT, scale);
            }
            CoinAtlas.draw(graphics, prefs.asset.name(), card.right() - right + 1, card.y() + (card.height() - 13) / 2, 13);
            fitText(graphics, prefs.asset.name(), card.right() - right + 17, card.y() + (card.height() - 9) / 2, right - 21, VIOLET);
            hoverMoney(card, total, " USDT");
            return;
        }
        var preview = futurePreview();
        int bottom = trade.bottom() - tradeButtonHeight() - 8;
        int top = Math.max(futuresControlsBottom + 4, bottom - FUTURES_PREVIEW_HEIGHT);
        if (bottom - top < MIN_FUTURES_PREVIEW_HEIGHT) {
            int lineY = bottom - font.lineHeight;
            if (lineY >= futuresControlsBottom + 1) {
                Area limit = new Area(trade.x() + 7, lineY, trade.width() - 14, font.lineHeight);
                renderTradeLimitLine(graphics, limit, label("trade_max_short").append(": " + tradeLimitCoins()), false);
            }
            return;
        }
        Area card = new Area(trade.x() + 7, top, trade.width() - 14, bottom - top);
        pixelFrame(graphics, card, CARD_FRAME, CHART);
        String[] keys = {"margin", "leverage_heading", "size_label", "entry", "liquidation", "trade_max_short"};
        String[] values = {usdtPreview(preview == null ? null : preview.margin()), prefs.leverage + "×",
                usdtPreview(preview == null ? null : preview.size()), CompactAmounts.previewQuote(preview == null ? null : preview.entry()),
                CompactAmounts.previewQuote(preview == null ? null : preview.liquidation()), tradeLimitCoins()};
        int line = font.lineHeight;
        int padding = Math.min(7, Math.max(2, (card.height() - keys.length * line) / 2));
        int lastOffset = card.height() - 2 * padding - line;
        int valueX = card.x() + card.width() * 47 / 100;
        for (int index = 0; index < keys.length; index++) {
            int y = card.y() + padding + index * lastOffset / (keys.length - 1);
            fitText(graphics, label(keys[index]).getString(), card.x() + 8, y, valueX - card.x() - 13, MUTED);
            fitText(graphics, values[index], valueX, y, card.right() - valueX - 8, index == 4 ? ORANGE : TEXT);
            if (index == keys.length - 1) {
                hoverExact(new Area(card.x(), y, card.width(), line), tradeLimit.coinCap(), " " + prefs.asset.name());
            }
        }
    }

    private String tradeLimitCoins() {
        var maximum = tradeLimit.coinCap();
        return maximum == null ? "—" : CompactAmounts.maximumQuantity(maximum) + " " + prefs.asset.name();
    }

    private void renderTradeLimitLine(GuiGraphicsExtractor graphics, Area area, net.minecraft.network.chat.MutableComponent line, boolean inlineWarning) {
        if (inlineWarning) line.append(" · ").append(label("trade_limit_exceeded"));
        centerScaled(graphics, line.getString(), trade.x() + trade.width() / 2, area.y(),
                area.width(), 1F, inlineWarning ? RED : MUTED, false);
        hoverExact(area, tradeLimit.coinCap(), " " + prefs.asset.name());
    }

    private void renderAvailableTrade(GuiGraphicsExtractor graphics,Area area){
        if(area.width()<12||area.height()<9)return;
        boolean exceeded=tradeLimit.exceeded();
        com.sss.gambling.EconomyInputStyle.frame(graphics,area.x(),area.y(),area.width(),area.height(),false,false,exceeded);
        int pad=6,inner=area.width()-2*pad,at=area.y()+(area.height()-font.lineHeight)/2;
        String title=label("trade_max_short").getString();
        BigDecimal cap=tradeLimit.coinCap();
        String exact=cap==null?"-":CompactAmounts.groupedExact(cap)+" "+prefs.asset.name();
        String value=textWidth(exact,false)<=inner*3/5?exact:tradeLimitCoins();
        int right=Math.min(inner*3/5,Math.max(textWidth(value,false),inner/2));
        int left=Math.max(0,inner-right-4);
        fitText(graphics,title,area.x()+pad,at,left,exceeded?RED:MUTED);
        int width=Math.min(right,textWidth(value,false));
        fitText(graphics,value,area.right()-pad-width,at,right,exceeded?RED:TEXT);
        hoverExact(area,cap," "+prefs.asset.name());
        if(exceeded&&area.contains(mouseX,mouseY))
            exactTooltip=label("trade_limit_exceeded").append(" · "+exact);
        if(exceeded&&!simpleMode()&&tradeSubmitArea!=null&&tradeSubmitArea.contains(mouseX,mouseY))
            exactTooltip=label("trade_limit_exceeded");
    }

    private void marketStat(GuiGraphicsExtractor graphics, int x, int y, int width, String key, BigDecimal value, String unit, int color) {
        fitText(graphics, label(key).getString(), x, y, width - 4, MUTED);
        Area box = new Area(x, y + 10, width - 3, 13);
        if (key.equals("change")) fitText(graphics, CompactAmounts.withUnit(CompactAmounts.money(value), unit),
                box.x(), box.y() + 2, box.width(), color);
        else numberText(graphics, box, 0, value, value == null ? "" : unit, color, false);
        hoverExact(box, value, unit);
    }

    private List<ExchangeChart.TradingLine> tradingLines() {
        var lines = new ArrayList<ExchangeChart.TradingLine>();
        if (futures() && account != null) {
            for (var position : account.positions()) {
                if (position.asset() != prefs.asset) continue;
                addLine(lines, "entry", position.entry(), BLUE, null);
                addLine(lines, "liquidation", position.liquidation(), ORANGE, null);
                addLine(lines, "stop_loss", position.stop(), RED, () -> editProtection(position, "stop_loss"));
                addLine(lines, "take_profit", position.take(), GREEN, () -> editProtection(position, "take_profit"));
            }
        }
        for (var order : orders()) {
            if (order.asset() == prefs.asset) addLine(lines, "order_price", order.trigger(), VIOLET, () -> manageOrder(order, futures()));
        }
        return lines;
    }

    private static void addLine(List<ExchangeChart.TradingLine> lines, String key, BigDecimal value, int color, Runnable edit) {
        if (value != null && value.signum() > 0) {
            String display = key.equals("liquidation") ? CompactAmounts.previewQuote(value) : price(value);
            lines.add(new ExchangeChart.TradingLine(label(key).append("  " + display), value, color, edit));
        }
    }

    private ListScroll bar(ListPane pane) { return scrollBars.computeIfAbsent(pane, unused -> new ListScroll()); }

    private Area setupScroll(ListScroll bar, Area area, int count, int rowHeight, int offset, java.util.function.IntConsumer setOffset) {
        visibleLists.add(bar);
        bar.shopStyle(simpleMode());
        return bar.update(area, count, rowHeight, offset, setOffset, prefs.animationSpeed);
    }

    private void renderLower(GuiGraphicsExtractor graphics) {
        surface(graphics, lowerPanel, PANEL);
        Area body = lowerBody();
        if (account == null) {
            displayDataState(graphics, body, 2, false, accountUnavailable, "no_positions");
            return;
        }
        if (lower == Lower.POSITIONS) {
            renderPositionTable(graphics, body);
        } else {
            renderOrderRows(graphics, body);
        }
    }

    private void renderPositionTable(GuiGraphicsExtractor graphics, Area body) {
        if (body.height() < 13) return;
        var positions = account.positions();
        var scroll = bar(ListPane.POSITIONS);
        Area list = new Area(body.x(), body.y() + 13, body.width(), body.height() - 13);
        Area area = setupScroll(scroll, list, positions.size(), ORDER_ROW, bodyScroll, value -> bodyScroll = value);
        positionBody = area;
        Area header = new Area(area.x(), body.y(), area.width(), 12);
        Component closeLabel = label("close");
        int closeWidth = Math.min(Math.max(area.width() / 9, textWidth(closeLabel.getString(), false) + 12),
                Math.max(21, area.width() / 5));
        for (int column = 0; column < POSITION_HEADINGS.length; column++) {
            Area cell = positionCell(header, column, closeWidth);
            String key = POSITION_HEADINGS[column];
            Component title = key.equals("P&L") ? Component.literal(key) : label(key);
            String name = title.getString();
            fitText(graphics, name, cell.x() + 2, cell.y() + 1, cell.width() - 4, MUTED);
            if (cell.contains(mouseX, mouseY) && textWidth(name, false) > cell.width() - 4) exactTooltip = title;
        }
        graphics.horizontalLine(header.x(), header.right() - 1, header.bottom(), themed(LINE));
        if (positions.isEmpty()) {
            displayDataState(graphics, area, 3, true, false, "no_positions");
            return;
        }
        graphics.enableScissor(area.x(), area.y(), area.right(), area.bottom());
        for (int index = scroll.first(); index < positions.size(); index++) {
            int y = area.y() + (index - scroll.first()) * ORDER_ROW - scroll.displacement();
            if (y >= area.bottom()) break;
            var position = positions.get(index);
            Area tile = new Area(area.x(), y, area.width(), ORDER_ROW - 1);
            Area close = positionCell(tile, POSITION_HEADINGS.length - 1, closeWidth).inset(2);
            boolean hovered = area.contains(mouseX, mouseY) && tile.contains(mouseX, mouseY) && dialog == null && !welcome;
            int base = position.id().equals(selectedPosition) ? 0xff2c2850 : 0xff1b2339;
            rounded(graphics, tile, 4, hovered ? mix(base, VIOLET, .18) : base);
            String[] values = {position.asset().name(), label(position.side().toLowerCase(Locale.ROOT)).getString(),
                    position.leverage() + "×", CompactAmounts.usdt(CompactAmounts.money(position.margin())),
                    CompactAmounts.usdt(CompactAmounts.money(position.size())), CompactAmounts.previewQuote(position.entry()),
                    CompactAmounts.previewQuote(position.liquidation()), CompactAmounts.usdt(CompactAmounts.money(position.unrealized()))};
            for (int column = 0; column < values.length; column++) {
                Area cell = positionCell(tile, column, closeWidth);
                int color = switch (column) {
                    case 0 -> TEXT;
                    case 1 -> position.side().equals("LONG") ? GREEN : RED;
                    case 7 -> signColor(position.unrealized());
                    default -> MUTED;
                };
                fitText(graphics, values[column], cell.x() + 2, tile.y() + 4, cell.width() - 4, color);
            }
            paintButton(graphics, close, closeLabel, false, RED,
                    hovered && close.contains(mouseX, mouseY) && dialog == null && !welcome, false);
            if (hovered && !close.contains(mouseX, mouseY)) {
                positionTooltip(position);
                hoverMoney(positionCell(tile, 3, closeWidth), position.margin(), " USDT");
                hoverMoney(positionCell(tile, 4, closeWidth), position.size(), " USDT");
            }
            positionTargets.add(new PositionTarget(position.id(), tile, close));
        }
        graphics.disableScissor();
        scroll.render(graphics, mouseX, mouseY);
    }

    private static Area positionCell(Area row, int column, int closeWidth) {
        int dataWidth = row.width() - closeWidth;
        if (column == POSITION_COLUMNS.length - 1) {
            return new Area(row.x() + dataWidth, row.y(), closeWidth, row.height());
        }
        int start = dataWidth * POSITION_COLUMNS[column] / 100;
        int end = dataWidth * POSITION_COLUMNS[column + 1] / 100;
        return new Area(row.x() + start, row.y(), end - start, row.height());
    }

    private void positionTooltip(ExchangeWire.Position position) {
        exactTooltip = label("exact_position", CompactAmounts.previewQuote(position.entry()),
                CompactAmounts.previewQuote(position.liquidation()), CompactAmounts.usdt(CompactAmounts.moneyFull(position.unrealized())));
    }

    private int lowerInset() { return SECTION_CONTROL_INSET; }
    private int lowerTabsTop() { return SECTION_CONTROL_INSET; }
    private int lowerTabsHeight() { return lowerPanel.height() >= 64 ? SECTION_CONTROL_HEIGHT : 15; }
    private int lowerBodyTop() { return lowerTabsTop() + lowerTabsHeight() + 5; }

    private Area lowerBody() {
        int inset = lowerInset(), offset = lowerBodyTop();
        return new Area(lowerPanel.x() + inset, lowerPanel.y() + offset,
                lowerPanel.width() - 2 * inset, lowerPanel.height() - offset - 4);
    }

    private void renderOrderRows(GuiGraphicsExtractor graphics, Area body) {
        if (body.height() < 12) return;
        var rows = orders();
        long now = System.nanoTime();
        double remaining = closingOrder == null ? 0 : 1 - (now - closingOrder.started()) * prefs.animationSpeed / 225_000_000.0;
        if (remaining <= 0) closingOrder = null;
        var exiting = closingOrder != null && closingOrder.futures() == futures() ? closingOrder : null;
        int renderedCount = rows.size() + (exiting == null ? 0 : 1);
        Area list = new Area(body.x(), body.y() + 13, body.width(), Math.max(0, body.height() - 13));
        var scroll = bar(ListPane.ORDERS);
        Area area = setupScroll(scroll, list, renderedCount, ORDER_ROW, bodyScroll, value -> bodyScroll = value);
        orderBody = area;
        Area header = new Area(body.x(), body.y(), area.width(), 12);
        String[] headings = {"assets", futures() ? "margin" : "quantity", "price", "direction", "order_type", "close"};
        for (int column = 0; column < headings.length; column++) {
            Area cell = orderCell(header, column);
            fitText(graphics, label(headings[column]).getString(), cell.x() + 2, header.y() + 1, cell.width() - 4, MUTED);
        }
        graphics.horizontalLine(header.x(), header.right() - 1, header.bottom(), themed(LINE));
        if (renderedCount == 0) {
            text(graphics, label("no_orders"), area.x() + 5, area.y() + 3, area.width() - 10, MUTED, false);
            return;
        }
        graphics.enableScissor(area.x(), area.y(), area.right(), area.bottom());
        int gap = exiting == null ? -1 : Math.min(exiting.index(), rows.size());
        int hidden = exiting == null ? 0 : ORDER_ROW - Math.max(1, (int) Math.round(ORDER_ROW * remaining));
        for (int index = scroll.first(); index < renderedCount; index++) {
            boolean removed = index == gap;
            int y = area.y() + (index - scroll.first()) * ORDER_ROW - scroll.displacement()
                    - (gap >= scroll.first() && index > gap ? hidden : 0);
            if (y >= area.bottom()) break;
            var order = removed ? exiting.row() : rows.get(index - (gap >= 0 && index > gap ? 1 : 0));
            Area tile = new Area(area.x(), y, area.width(), ORDER_ROW - (removed ? hidden : 0));
            if (removed) {
                graphics.enableScissor(tile.x(), tile.y(), tile.right(), tile.bottom());
                renderOrderRow(graphics, tile, order, true, remaining);
                graphics.disableScissor();
            } else {
                renderOrderRow(graphics, tile, order, false, 1);
                orderTargets.add(new OrderTarget(order, tile, orderCell(tile, 5).inset(2)));
            }
        }
        graphics.disableScissor();
        scroll.render(graphics, mouseX, mouseY);
    }

    private static Area orderCell(Area row, int column) {
        int start = row.width() * ORDER_COLUMNS[column] / 100;
        int end = row.width() * ORDER_COLUMNS[column + 1] / 100;
        return new Area(row.x() + start, row.y(), end - start, row.height());
    }

    private void renderOrderRow(GuiGraphicsExtractor graphics, Area tile, ExchangeWire.Order order, boolean exiting, double alpha) {
        boolean hovered = !exiting && orderBody.contains(mouseX, mouseY) && tile.contains(mouseX, mouseY);
        double motion = exiting ? 0 : animate(orderHover.getOrDefault(order.id(), 0.0), hovered);
        if (!exiting) orderHover.put(order.id(), motion);
        int base = order.id().equals(selectedOrder) ? 0xff2c2850 : 0xff1b2339;
        rounded(graphics, new Area(tile.x(), tile.y(), tile.width(), Math.max(1, tile.height() - 1)),
                4, tint(mix(base, VIOLET, motion * .2), (int) (alpha * 255)));
        boolean buy = order.side().equals("BUY") || order.side().equals("LONG");
        String[] values = {order.asset().name(), CompactAmounts.groupedExact(order.amount()),
                CompactAmounts.quote(order.trigger()),
                label(order.side().toLowerCase(Locale.ROOT)).getString(),
                label(order.kind().toLowerCase(Locale.ROOT)).getString()};
        for (int column = 0; column < values.length; column++) {
            Area cell = orderCell(tile, column);
            int color = column == 3 ? buy ? GREEN : RED : column == 0 ? TEXT : MUTED;
            fitText(graphics, values[column], cell.x() + 2, tile.y() + 5, cell.width() - 4, color);
        }
        if (!exiting) {
            Area close = orderCell(tile, 5).inset(2);
            paintButton(graphics, close, label("close"), false, RED,
                    close.contains(mouseX, mouseY) ? motion : 0, false, pendingCancel == null);
        }
        if (hovered) exactTooltip = label("exact_order", CompactAmounts.groupedExact(order.amount()),
                CompactAmounts.quoteNumber(order.trigger()));
    }

    private List<MarketAsset> filteredAssets() {
        if (drawerRows != null) return drawerRows;
        String filter = searchText.toLowerCase(Locale.ROOT).trim();
        var quotes = marketRows();
        Comparator<MarketAsset> compare = switch (sort) {
            case NAME -> Comparator.comparing(MarketAsset::displayName);
            case PRICE -> Comparator.comparing(asset -> number(quotes.get(asset), ExchangeWire.Quote::price), Comparator.reverseOrder());
            case CHANGE -> Comparator.comparing(asset -> number(quotes.get(asset), ExchangeWire.Quote::change), Comparator.reverseOrder());
            case VOLUME -> Comparator.comparing(asset -> number(quotes.get(asset), ExchangeWire.Quote::volume), Comparator.reverseOrder());
        };
        drawerRows = java.util.Arrays.stream(MarketAsset.values())
                .filter(asset -> asset.displayName().toLowerCase(Locale.ROOT).contains(filter) || key(asset).contains(filter))
                .sorted(Comparator.comparing((MarketAsset asset) -> !prefs.favorites.contains(asset)).thenComparing(compare)).toList();
        return drawerRows;
    }

    private static BigDecimal number(ExchangeWire.Quote quote, Function<ExchangeWire.Quote, BigDecimal> value) {
        if (quote == null) return BigDecimal.ZERO;
        BigDecimal result = value.apply(quote);
        return result == null ? BigDecimal.ZERO : result;
    }

    private int drawerWidth() { return Math.max(0, Math.min(330, chartPlot.width() - 2)); }
    private boolean shortMarketDrawer() {
        return !fullscreen && chartPlot.height() + 9 < MARKET_DRAWER_CHROME + MARKET_ROW;
    }

    private Area drawerBox() {
        int base = chartPlot.height() + 9;
        int available = Math.max(0, lowerPanel.bottom() - chartPlot.y() - 1);
        int desired = shortMarketDrawer() ? Math.max(base, MARKET_DRAWER_CHROME + 2 * MARKET_ROW) : base;
        return new Area(chartPlot.x(), chartPlot.y(), drawerWidth(), Math.min(desired, available));
    }

    private Area drawerBody(Area area) {
        return new Area(area.x() + 5, area.y() + MARKET_DRAWER_CHROME - 5, area.width() - 10, area.height() - MARKET_DRAWER_CHROME);
    }

    private Area shownDrawer() {
        Area area = drawerBox();
        int width = (int) (area.width() * (1 - Math.pow(1 - drawerProgress, 3)));
        return new Area(area.x(), area.y(), width, area.height());
    }

    private void renderDrawer(GuiGraphicsExtractor graphics) {
        Area area = drawerBox();
        Area shown = shownDrawer();
        if (shown.width() <= 0 || shown.height() <= 0) return;
        graphics.enableScissor(shown.x(), shown.y(), shown.right(), shown.bottom());
        surface(graphics, area, PANEL);
        text(graphics, label("market_columns"), area.x() + 9, area.y() + 28, area.width() - 18, MUTED, false);
        Area body = drawerBody(area);
        if (body.height() > 0) {
            var rows = filteredAssets();
            var bar = bar(ListPane.MARKETS);
            if (drawer && drawerProgress >= .9) {
                body = setupScroll(bar, body, rows.size(), MARKET_ROW, drawerScroll, value -> drawerScroll = value);
            }
            graphics.enableScissor(body.x(), body.y(), body.right(), body.bottom());
            for (int offset = 0; offset <= body.height() / MARKET_ROW + 1 && bar.first() + offset < rows.size(); offset++) {
                int index = bar.first() + offset;
                var asset = rows.get(index);
                var quote = freshRow(asset, futures());
                int y = body.y() + offset * MARKET_ROW - bar.displacement();
                var row = new Area(body.x() + 1, y + 1, body.width() - 2, MARKET_ROW - 2);
                if (drawer && drawerProgress >= .9) addPickerTarget(marketPickerTargets, row, clipPickerRow(body, shown), asset);
                int ordinal = asset.ordinal();
                boolean favorite = prefs.favorites.contains(asset);
                marketHover[ordinal] = animate(marketHover[ordinal],
                        drawer && shown.contains(mouseX, mouseY) && body.contains(mouseX, mouseY) && row.contains(mouseX, mouseY));
                favoriteGlow[ordinal] = animate(favoriteGlow[ordinal], favorite);
                rounded(graphics, row, 5, mix(asset == prefs.asset ? 0xff2d2950 : (index % 2 == 0 ? 0xff171d33 : 0xff1b223a),
                        0xff38315a, marketHover[ordinal]));
                text(graphics, Component.literal(favorite ? "★" : "☆"), body.x() + 4, y + 9, 11,
                        mix(MUTED, VIOLET, favoriteGlow[ordinal]), false);
                CoinAtlas.draw(graphics, asset.name(), body.x() + 17, y + 6, 15);
                text(graphics, Component.literal(asset.name()), body.x() + 36, y + 4, body.width() - 106, TEXT, true);
                text(graphics, Component.literal(asset.displayName()), body.x() + 36, y + 15, body.width() - 106, MUTED, false);
                var stale = quote == null ? staleMarketDisplay(asset, futures()) : null;
                numberText(graphics, new Area(body.right() - 72, y + 2, 70, 12), 2,
                        quote != null ? quote.price() : stale == null ? null : stale.price(), USDT_SUFFIX,
                        stale == null ? TEXT : MUTED, true);
                BigDecimal change = quote == null ? null : quote.change();
                String percent = CompactAmounts.money(change) + (change == null ? "" : "%");
                int percentWidth = Math.min(64, textWidth(percent, false));
                fitText(graphics, percent, body.right() - percentWidth - 5, y + 15, percentWidth, signColor(change));
                if (drawer && shown.contains(mouseX, mouseY)
                        && body.contains(mouseX, mouseY) && row.contains(mouseX, mouseY)) {
                    if (quote != null) hoverExact(row, quote.price(), " USDT");
                    else if (stale != null) exactTooltip = Component.literal(CompactAmounts.exact(stale.price()) + USDT_SUFFIX)
                            .append(" · ").append(staleSpotLabel(stale));
                }
            }
            graphics.disableScissor();
            if (drawer) bar.render(graphics, mouseX, mouseY);
        }
        graphics.disableScissor();
    }

    private double animate(double current, boolean target) {
        return target ? Math.min(1, current + frameStep) : Math.max(0, current - frameStep);
    }

    private void renderFooter(GuiGraphicsExtractor graphics) {
        int divider = window.bottom() - ExchangeSimpleLayout.FOOTER_DIVIDER_INSET;
        int y = divider + 3;
        graphics.horizontalLine(window.x() + 2, window.right() - 3, divider, themed(LINE));
        String status = marketStatusKey();
        int right = window.right() - 8;
        int statusWidth=right-window.x()-8;
        Component feed=staticMarket()?staticMarketLabel():label(status);
        int noticeStart=window.x()+8+Math.min(statusWidth/2,textWidth(feed.getString(),false)+12);
        boolean hasNotice=simpleMode()&&statusText!=null&&tick<statusUntil&&dialog==null&&!welcome;
        text(graphics,feed,window.x()+8,y,hasNotice?noticeStart-window.x()-13:statusWidth,
                status.equals("connected")?GREEN:MUTED,false);
        if(hasNotice){
            text(graphics,statusText,noticeStart,y,window.x()+8+statusWidth-noticeStart,TEXT,false);
            if(mouseY>=y&&mouseY<y+10&&mouseX>=noticeStart&&mouseX<window.x()+8+statusWidth)exactTooltip=statusText;
        }
    }

    private void renderSettings(GuiGraphicsExtractor graphics){renderSimpleSettings(graphics);}

    private void renderMarketSettingsStatus(GuiGraphicsExtractor graphics,Area market,Area statusBox){
        var status = staticMarket() ? staticMarketLabel() : Component.literal("Binance ").append(label("spot")).append(" ").append(health(health == null ? "WAITING" : health.spot()))
                .append(" · ").append(label("futures")).append(" ").append(health(health == null ? "WAITING" : health.futures()))
                .append(" · CoinGecko ").append(health(health == null ? "WAITING" : health.supply()));
        fitText(graphics,status.getString(),statusBox.x(),statusBox.y(),statusBox.width(),MUTED);
        if (market.contains(mouseX, mouseY)) exactTooltip = status;
    }

    private static Component health(String state) {
        return label(switch (state) {
            case "LIVE" -> "provider_connected";
            case "RATE_LIMIT" -> "provider_limit";
            case "API_ERROR" -> "provider_error";
            case "OFFLINE" -> "provider_offline";
            case "RETRYING" -> "provider_retrying";
            case "PAIR" -> "pair_unavailable";
            default -> "provider_waiting";
        });
    }

    private Component marketStatus() {
        return staticMarket() ? staticMarketLabel() : label(marketStatusKey());
    }

    private String marketStatusKey() {
        if (health == null) return "market_loading";
        boolean connected = trading() ? futures() ? health.futuresFresh() : health.spotFresh()
                : health.spotFresh() || health.futuresFresh();
        if (connected) {
            var row = marketRows().get(prefs.asset);
            return trading() && quote() == null && row != null && "TRADING".equals(row.status())
                    ? "market_stale" : "connected";
        }
        return healthKey(futures() ? health.futures() : health.spot());
    }

    private static String healthKey(String state) {
        return switch (state) {
            case "LIVE" -> "market_stale";
            case "RATE_LIMIT" -> "market_limit";
            case "API_ERROR" -> "market_api_error";
            case "OFFLINE" -> "market_offline";
            case "RETRYING" -> "market_reconnecting";
            case "PAIR" -> "pair_unavailable";
            default -> "market_waiting";
        };
    }

    private void renderPortfolio(GuiGraphicsExtractor graphics) {
        if (account == null) {
            displayDataState(graphics, content, 32, false, accountUnavailable, "no_positions");
            return;
        }
        if (portfolioStats) {
            renderStatistics(graphics);
            return;
        }
        Area grid = portfolioCards();
        var valuesNow = account.portfolio();
        BigDecimal[] values = {account.equity(), account.free(), valuesNow == null ? null : valuesNow.spot(),
                valuesNow == null ? null : valuesNow.futures(), account.stats().unrealized(),
                valuesNow == null ? null : valuesNow.reserved(), account.pending(), account.stats().realized()};
        String[] labels = {"equity_total", "free", "spot_value", "futures_value", "unrealized", "reserved", "pending", "realized"};
        for (int index = 0; index < labels.length; index++) {
            Area card = gridCard(grid, index, 4, portfolioCardHeight());
            if(index==0 || index==1){
                String full=index==0?CompactAmounts.portfolioMoney(values[index]):values[index]==null?CompactAmounts.moneyFull(null):
                        com.sss.cryptoeconomy.BalanceAmounts.badge(values[index],minecraft.getLanguageManager().getSelected(),
                                (key, value) -> net.minecraft.network.chat.Component.translatable(key, value).getString());
                metricValue(graphics,card,label(labels[index]),values[index],TEXT,USDT_SUFFIX,full);
            } else metric(graphics, card, label(labels[index]), values[index], index == 4 || index == 7 ? signColor(values[index]) : TEXT);
        }
        Area graph = portfolioGraph();
        Area distribution = distributionArea(graph);
        surface(graphics, graph, CHART);
        surface(graphics, distribution, CHART);
        text(graphics, label("equity_history").append(" · USDT"), graph.x() + 6, graph.y() + 4, graph.width() - 12, MUTED, true);
        if (loadedPortfolioPeriod != portfolioPeriod) {
            displayDataState(graphics, graph, 37, false, false, "no_snapshots");
        } else if (account.series().size() < 2) {
            text(graphics, label("no_snapshots"), graph.x() + 6, graph.y() + 37, graph.width() - 12, MUTED, false);
        } else {
            var tip = chart.renderPortfolio(graphics, chartText,
                    new Area(graph.x() + 4, graph.y() + 31, graph.width() - 8, graph.height() - 32),
                    account.series(), mouseX, mouseY);
            if (tip != null) exactTooltip = tip;
        }
        renderDistribution(graphics, distribution);

        Area body = portfolioBody();
        if (body.height() < 15) return;
        int leftWidth = (body.width() - 6) / 2;
        renderPortfolioColumn(graphics, new Area(body.x(), body.y(), leftWidth, body.height()), false);
        renderPortfolioColumn(graphics, new Area(body.x() + leftWidth + 6, body.y(), body.width() - leftWidth - 6, body.height()), true);
    }

    private void renderPortfolioColumn(GuiGraphicsExtractor graphics, Area column, boolean futureColumn) {
        pixelFrame(graphics, column, CARD_FRAME, PANEL);
        var title = label(futureColumn ? "futures" : "spot");
        if (compactPortfolioLists()) title.append(expandedPortfolioLists ? " ▾" : " ▴");
        text(graphics, title, column.x() + 6, column.y() + 4, column.width() - 12, TEXT, true);
        if(column.height()>=96){
            int middle=column.y()+column.height()/2;
            graphics.horizontalLine(column.x()+7,column.right()-8,middle,themed(LINE));
            text(graphics,label(futureColumn?"positions":"assets"),column.x()+8,column.y()+15,column.width()-16,MUTED,true);
            text(graphics,label("orders"),column.x()+8,middle+4,column.width()-16,MUTED,true);
            renderPortfolioSection(graphics,new Area(column.x()+4,column.y()+28,column.width()-8,middle-column.y()-30),futureColumn,false);
            renderPortfolioSection(graphics,new Area(column.x()+4,middle+15,column.width()-8,column.bottom()-middle-18),futureColumn,true);
            return;
        }
        // Keep the expandable compact list usable when two rows cannot fit side by side.
        var holdings = portfolioHoldings();
        var positions = account.positions();
        var orders = futureColumn ? account.futuresOrders() : account.spotOrders();
        int assets = futureColumn ? positions.size() : holdings.size();
        int orderHeading = 1 + Math.max(1, assets);
        int count = orderHeading + 1 + Math.max(1, orders.size());
        var scroll = bar(futureColumn ? ListPane.FUTURES_ASSETS : ListPane.ASSETS);
        int rowHeight = 17;
        int viewportHeight = Math.max(0, column.height() - 18);
        if (viewportHeight <= 0) return;
        var body = setupScroll(scroll, new Area(column.x() + 4, column.y() + 15, column.width() - 8,
                        viewportHeight), count, rowHeight,
                futureColumn ? futuresAssetScroll : spotAssetScroll, value -> {
                    if (futureColumn) futuresAssetScroll = value;
                    else spotAssetScroll = value;
                });
        graphics.enableScissor(body.x(), body.y(), body.right(), body.bottom());
        int y = body.y() - scroll.displacement();
        for (int i = scroll.first(); i < count && y < body.bottom(); i++, y += rowHeight) {
            Area tile = new Area(body.x(), y, body.width(), rowHeight - 1);
            boolean hover = body.contains(mouseX, mouseY) && tile.contains(mouseX, mouseY);
            if (i == 0 || i == orderHeading) {
                graphics.horizontalLine(tile.x() + 3, tile.right() - 4, tile.bottom() - 1, themed(LINE));
                text(graphics, label(i == orderHeading ? "orders" : futureColumn ? "positions" : "assets"),
                        tile.x() + 4, y + 3, tile.width() - 8, MUTED, true);
            } else if ((i < orderHeading && assets == 0) || (i > orderHeading && orders.isEmpty())) {
                text(graphics, label(i > orderHeading ? "no_orders" : futureColumn ? "no_positions" : "no_spot_assets"),
                        tile.x() + 4, y + 3, tile.width() - 8, MUTED, false);
            } else if (i > orderHeading) {
                var order = orders.get(i - orderHeading - 1);
                boolean positiveSide = order.side().equals("BUY") || order.side().equals("LONG");
                portfolioRow(graphics, body, tile, i, order.asset(), label(order.side().toLowerCase(Locale.ROOT)).getString()
                                + " · " + label(order.kind().toLowerCase(Locale.ROOT)).getString(),
                        CompactAmounts.previewQuote(order.trigger()), positiveSide ? GREEN : RED, TEXT,
                        () -> manageOrder(order, futureColumn));
                if (hover) exactTooltip = label("exact_order", CompactAmounts.groupedExact(order.amount()), CompactAmounts.previewQuote(order.trigger()));
            } else if (futureColumn) {
                var position = positions.get(i - 1);
                boolean longSide = position.side().equals("LONG");
                portfolioRow(graphics, body, tile, i, position.asset(),
                        label(longSide ? "long" : "short").getString() + " · " + position.leverage() + "×",
                        moneyValue(position.unrealized()), longSide ? GREEN : RED, signColor(position.unrealized()), () -> {
                            selectedPosition = position.id();
                            managePosition(position);
                        });
                if (hover) positionTooltip(position);
            } else {
                var holding = holdings.get(i - 1);
                var quote = freshRow(holding.asset(), false);
                var value = quote == null ? null : quote.price().multiply(holding.total());
                portfolioRow(graphics, body, tile, i, holding.asset(), CompactAmounts.compactQuantity(holding.total()),
                        CompactAmounts.usdt(CompactAmounts.money(value)), MUTED, TEXT, () -> manageAsset(holding));
                if (hover) exactTooltip = label("exact_holding", CompactAmounts.groupedExact(holding.total()), CompactAmounts.groupedExact(holding.free()));
            }
        }
        graphics.disableScissor();
        scroll.render(graphics, mouseX, mouseY);
    }

    private void renderPortfolioSection(GuiGraphicsExtractor graphics,Area viewport,boolean futures,boolean ordersSection){
        if(viewport.width()<=0||viewport.height()<=0)return;
        var holdings=portfolioHoldings();
        var positions=account.positions();
        var orders=futures?account.futuresOrders():account.spotOrders();
        int count=ordersSection?orders.size():futures?positions.size():holdings.size();
        var pane=ordersSection?(futures?ListPane.FUTURES_PORTFOLIO_ORDERS:ListPane.SPOT_PORTFOLIO_ORDERS)
                :(futures?ListPane.FUTURES_ASSETS:ListPane.ASSETS);
        int requested=ordersSection?(futures?futuresOrderScroll:spotOrderScroll):(futures?futuresAssetScroll:spotAssetScroll);
        final int rowHeight=17;
        var scroll=bar(pane);
        var body=setupScroll(scroll,viewport,count,rowHeight,requested,value->{
            if(ordersSection){if(futures)futuresOrderScroll=value;else spotOrderScroll=value;}
            else if(futures)futuresAssetScroll=value;else spotAssetScroll=value;
        });
        graphics.enableScissor(body.x(),body.y(),body.right(),body.bottom());
        try{
            if(count==0){
                text(graphics,label(ordersSection?"no_orders":futures?"no_positions":"no_spot_assets"),
                        body.x()+4,body.y()+3,body.width()-8,MUTED,false);
                return;
            }
            int y=body.y()-scroll.displacement();
            for(int i=scroll.first();i<count&&y<body.bottom();i++,y+=rowHeight){
                var tile=new Area(body.x(),y,body.width(),rowHeight-1);
                boolean hover=body.contains(mouseX,mouseY)&&tile.contains(mouseX,mouseY);
                if(ordersSection){
                    var order=orders.get(i);
                    boolean positive=order.side().equals("BUY")||order.side().equals("LONG");
                    portfolioRow(graphics,body,tile,i,order.asset(),label(order.side().toLowerCase(Locale.ROOT)).getString()
                                    +" · "+label(order.kind().toLowerCase(Locale.ROOT)).getString(),
                            CompactAmounts.previewQuote(order.trigger()),positive?GREEN:RED,TEXT,()->manageOrder(order,futures));
                    if(hover)exactTooltip=label("exact_order",CompactAmounts.groupedExact(order.amount()),CompactAmounts.previewQuote(order.trigger()));
                }else if(futures){
                    var position=positions.get(i);
                    boolean longSide=position.side().equals("LONG");
                    portfolioRow(graphics,body,tile,i,position.asset(),label(longSide?"long":"short").getString()
                                    +" · "+position.leverage()+"×",
                            moneyValue(position.unrealized()),longSide?GREEN:RED,signColor(position.unrealized()),()->{
                                selectedPosition=position.id();
                                managePosition(position);
                            });
                    if(hover)positionTooltip(position);
                }else{
                    var holding=holdings.get(i);
                    var quote=freshRow(holding.asset(),false);
                    var value=quote==null?null:quote.price().multiply(holding.total());
                    portfolioRow(graphics,body,tile,i,holding.asset(),CompactAmounts.compactQuantity(holding.total()),
                            CompactAmounts.usdt(CompactAmounts.money(value)),MUTED,TEXT,()->manageAsset(holding));
                    if(hover)exactTooltip=label("exact_holding",CompactAmounts.groupedExact(holding.total()),CompactAmounts.groupedExact(holding.free()));
                }
            }
        }finally{
            graphics.disableScissor();
            scroll.render(graphics,mouseX,mouseY);
        }
    }

    private void portfolioRow(GuiGraphicsExtractor graphics, Area body, Area tile, int index, MarketAsset asset,
                              String detail, String value, int detailColor, int valueColor, Runnable action) {
        boolean hover = body.contains(mouseX, mouseY) && tile.contains(mouseX, mouseY);
        rounded(graphics, tile, 4, hover ? 0xff38315a : index % 2 == 0 ? 0xff1d233b : 0xff181f33);
        CoinAtlas.draw(graphics, asset.name(), tile.x() + 4, tile.y() + 2, 12);
        int width = tile.width() - 22;
        int detailX = tile.x() + 19 + width * 45 / 100;
        int valueX = tile.x() + 19 + width * 73 / 100;
        String name = asset.name() + " · " + asset.displayName();
        fitText(graphics, name, tile.x() + 19, tile.y() + 4, detailX - tile.x() - 22, TEXT);
        fitText(graphics, detail, detailX, tile.y() + 4, valueX - detailX - 3, detailColor);
        int valueWidth = Math.min(tile.right() - 4 - valueX, textWidth(value, false));
        fitText(graphics, value, tile.right() - 4 - valueWidth, tile.y() + 4, valueWidth, valueColor);
        int top = Math.max(body.y(), tile.y()), bottom = Math.min(body.bottom(), tile.bottom());
        portfolioTargets.add(new PortfolioTarget(new Area(tile.x(), top, tile.width(), bottom - top), action));
    }

    private List<ExchangeWire.Holding> portfolioHoldings() {
        return ownedAssets;
    }

    private int portfolioCardHeight() { return content.height() < 190 ? 23 : 28; }

    private Area portfolioCards() {
        return new Area(content.x() + 8, content.y() + 30, content.width() - 16, portfolioCardHeight() * 2 + 3);
    }

    private Area portfolioGraph() {
        return new Area(content.x() + 8, portfolioCards().bottom() + 4, (content.width() - 21) * 3 / 5,
                Math.max(content.height() < 190 ? 54 : 63, Math.min(178, (content.height() - 83) / 2)));
    }

    private boolean compactPortfolioLists() {
        return content.bottom() - portfolioGraph().bottom() - 10 < 96;
    }

    private Area portfolioBody() {
        int y = expandedPortfolioLists && compactPortfolioLists() ? portfolioCards().bottom() + 4 : portfolioGraph().bottom() + 5;
        return new Area(content.x() + 8, y, content.width() - 16, Math.max(0, content.bottom() - y - 5));
    }

    private static Area gridCard(Area area, int index, int columns, int height) {
        int width = Math.max(12, area.width() / columns);
        return new Area(area.x() + index % columns * width, area.y() + index / columns * (height + 3), width - 3, height);
    }

    private void metric(GuiGraphicsExtractor graphics, Area area, Component title, BigDecimal value, int color) {
        metric(graphics, area, title, value, color, "");
    }

    private void metric(GuiGraphicsExtractor graphics, Area area, Component title, BigDecimal value, int color, String unit) {
        metricValue(graphics,area,title,value,color,unit.isEmpty()?USDT_SUFFIX:unit,CompactAmounts.money(value));
    }

    private void metricValue(GuiGraphicsExtractor graphics, Area area, Component title, BigDecimal value, int color, String suffix, String shown) {
        pixelFrame(graphics, area, CARD_FRAME, 0xff20223b);
        fitText(graphics, title.getString(), area.x() + 6, area.y() + 3, area.width() - 12, MUTED);
        fitText(graphics, CompactAmounts.withUnit(shown, suffix),
                area.x() + 6, area.y() + 12, area.width() - 12, color);
        hoverMoney(area, value, suffix);
    }

    private void centerScaled(GuiGraphicsExtractor graphics, String value, int center, int y, int max, float requested, int color, boolean bold) {
        int width = Math.max(1, textWidth(value, bold));
        float scale = Math.min(requested, max / (float) width);
        if (scale <= 0) return;
        graphics.pose().pushMatrix();
        graphics.pose().translate(center - width * scale / 2, y);
        graphics.pose().scale(scale, scale);
        text(graphics, Component.literal(value), 0, 0, width + 1, color, bold);
        graphics.pose().popMatrix();
    }

    private Area distributionArea(Area graph) {
        return new Area(graph.right() + 5, graph.y(), content.right() - graph.right() - 13, graph.height());
    }

    private void renderDistribution(GuiGraphicsExtractor graphics, Area area) {
        text(graphics, label("allocation"), area.x() + 6, area.y() + 4, area.width() - 12, MUTED, true);
        if (account.partial()) {
            text(graphics, label("market_stale"), area.x() + 6, area.y() + 19, area.width() - 12, MUTED, false);
            return;
        }
        var segments = portfolioRing.update(account.allocation(), account.equity(), prefs.animationSpeed);
        // Keep enough room for a three-column legend; stack beneath the ring only when height permits.
        boolean stack = area.width() < 150 && area.height() >= 96;
        int ringSpace = stack ? area.width() / 4 : Math.max(12, (area.width() - 122) / 2);
        int verticalLimit = (area.height() - (stack ? 61 : 22)) / 2;
        int radius = Math.max(12, Math.min(verticalLimit, Math.min(area.width() / 4, ringSpace)));
        int cx = stack ? area.x() + area.width() / 2 : area.x() + radius + 5;
        int cy = area.y() + 15 + radius;
        portfolioRing.render(graphics, cx, cy, radius);
        int center = Math.max(10, (int) (radius * 1.26));
        renderRingTotal(graphics, cx, cy, radius, center);
        hoverMoney(new Area(cx - center / 2, cy - radius / 2, center, radius), account.equity(), " USDT");
        PortfolioRing.Segment hovered = portfolioRing.hover(cx, cy, radius, mouseX, mouseY);

        int x = stack ? area.x() + 6 : cx + radius + 7;
        int startY = stack ? cy + radius + 5 : area.y() + 18;
        int width = area.right() - x - 5, height = area.bottom() - startY - 3;
        if (width > 18 && height > 0) {
            var bar = bar(ListPane.LEGEND);
            Area legend = setupScroll(bar, new Area(x, startY, width, height),
                    segments.size(), 21, distributionScroll, value -> distributionScroll = value);
            graphics.enableScissor(legend.x(), legend.y(), legend.right(), legend.bottom());
            int y = legend.y() - bar.displacement();
            for (int index = bar.first(); index < segments.size() && y < legend.bottom(); index++, y += 21) {
                var segment = segments.get(index);
                Area row = new Area(legend.x(), y, legend.width(), 19);
                boolean over = legend.contains(mouseX, mouseY) && row.contains(mouseX, mouseY);
                renderAllocationRow(graphics, row, segment, index, over);
                if (over) hovered = segment;
            }
            graphics.disableScissor();
            bar.render(graphics, mouseX, mouseY);
        }
        if (hovered != null) exactTooltip = label("allocation_line", allocationName(hovered.entry().name()),
                CompactAmounts.moneyFull(hovered.entry().value()), CompactAmounts.money(hovered.percentage()));
    }

    private void renderAllocationRow(GuiGraphicsExtractor graphics, Area row, PortfolioRing.Segment segment, int index, boolean hover) {
        rounded(graphics, row, 4, hover ? 0xff38315a : index % 2 == 0 ? 0xff1d233b : 0xff181f33);
        int available = row.width() - 10;
        if (available < 20) return;
        int shareWidth = Math.min(42, Math.max(11, available / 5));
        int nameWidth = Math.min(available - shareWidth - 8, Math.min(86, Math.max(13, available / 3)));
        int valueWidth = available - nameWidth - shareWidth;
        int x = row.x() + 5;
        int textY = row.y() + (row.height() - font.lineHeight) / 2;
        String name = segment.entry().name();
        int icon = available < 55 ? 7 : 10;
        int iconY = row.y() + (row.height() - icon) / 2;
        if (name.equals("futures") || name.equals("reserved")) {
            rounded(graphics, new Area(x, iconY + 1, icon - 2, icon - 2), 3, segment.baseColor());
        } else CoinAtlas.draw(graphics, name, x, iconY, icon);
        fitText(graphics, allocationName(name).getString(), x + icon + 2, textY, nameWidth - icon - 4, TEXT);

        int valueX = x + nameWidth, shareX = valueX + valueWidth;
        if (available >= 56) {
            graphics.verticalLine(valueX, row.y() + 4, row.bottom() - 5, themed(LINE));
            graphics.verticalLine(shareX, row.y() + 4, row.bottom() - 5, themed(LINE));
        }
        String value = CompactAmounts.money(segment.entry().value()) + " USDT";
        if (textWidth(value, false) > valueWidth - 5) value = CompactAmounts.compactMoney(segment.entry().value()) + " USDT";
        allocationRightText(graphics, value, valueX + 3, valueWidth - 6, textY, TEXT);
        allocationRightText(graphics, CompactAmounts.money(segment.percentage()) + "%", shareX + 3, shareWidth - 4, textY, MUTED);
    }

    private void allocationRightText(GuiGraphicsExtractor graphics, String value, int x, int width, int y, int color) {
        int drawn = Math.min(width, textWidth(value, false));
        fitText(graphics, value, x + width - drawn, y, drawn, color);
    }

    private void renderRingTotal(GuiGraphicsExtractor graphics, int x, int y, int radius, int maxWidth) {
        String amount = CompactAmounts.portfolioMoney(portfolioRing.total()), unit = "USDT";
        var amountBounds = ringTextBounds(amount, true);
        var unitBounds = ringTextBounds(unit, false);
        float amountScale = Math.min(Math.min(1.8F, radius / 14F), maxWidth / (float) Math.max(1, textWidth(amount, true)));
        float unitScale = Math.min(Math.min(.83F, radius / 16F), maxWidth / (float) Math.max(1, textWidth(unit, false)));
        int gap = Math.max(1, radius / 10);
        float fit = Math.min(1F, (radius * 1.12F - gap) / (amountBounds.height() * amountScale + unitBounds.height() * unitScale));
        amountScale *= fit;
        unitScale *= fit;
        float height = amountBounds.height() * amountScale + gap + unitBounds.height() * unitScale;
        float top = y - height / 2;
        graphics.pose().pushMatrix();
        graphics.pose().translate(0, top - amountBounds.top() * amountScale);
        centerScaled(graphics, amount, x, 0, maxWidth, amountScale, GREEN, true);
        graphics.pose().popMatrix();
        graphics.pose().pushMatrix();
        graphics.pose().translate(0, top + amountBounds.height() * amountScale + gap - unitBounds.top() * unitScale);
        centerScaled(graphics, unit, x, 0, maxWidth, unitScale, MUTED, false);
        graphics.pose().popMatrix();
    }

    private record TextBounds(float top, float height) {}

    private TextBounds ringTextBounds(String value, boolean bold) {
        return new TextBounds(0, font.lineHeight);
    }

    private static Component allocationName(String name) {
        return name.equals("futures") || name.equals("reserved") ? label(name) : Component.literal(name);
    }

    private record StatMetric(String key, String value, String unit, String exact, int color) {}
    private record StatGroup(String key, List<StatMetric> metrics) {}

    private void renderStatistics(GuiGraphicsExtractor graphics) {
        var lifetime = statisticsPeriod == 4 && statisticsMarket == PortfolioAnalytics.Market.ALL ? account.stats() : null;
        var summary = statisticsSummary;
        BigDecimal realized = lifetime != null ? lifetime.realized() : summary == null ? null : summary.realized();
        BigDecimal unrealized = statisticsPeriod == 4 ? unrealizedByMarket(statisticsMarket) : null;
        BigDecimal total = unrealized == null || realized == null ? null : realized.add(unrealized);
        long wins = lifetime != null ? lifetime.wins() : summary == null ? -1 : summary.wins();
        long exits = lifetime != null ? lifetime.exits() : summary == null ? -1 : summary.exits();
        BigDecimal winRate = wins < 0 || exits < 1 ? null : PortfolioAnalytics.divide(
                BigDecimal.valueOf(wins).movePointRight(2), BigDecimal.valueOf(exits));

        BigDecimal fees = lifetime != null ? lifetime.legacyFees() && lifetime.fees().signum() == 0 ? null : lifetime.fees()
                : summary == null ? null : summary.fees();
        List<StatGroup> groups = new java.util.ArrayList<>(List.of(
                new StatGroup("account_overview", List.of(
                        stat("deposits", lifetime != null ? lifetime.deposits() : summary == null ? null : summary.deposits(), " USDT", VIOLET),
                        stat("withdrawals", lifetime != null ? lifetime.withdrawals() : summary == null ? null : summary.withdrawals(), " USDT", VIOLET),
                        stat(lifetime != null && lifetime.legacyFees() && fees != null ? "fees_known" : "fees", fees, " USDT", VIOLET),
                        stat("turnover", lifetime != null ? lifetime.turnover() : summary == null ? null : summary.turnover(), " USDT", VIOLET))),
                new StatGroup("profit_loss", List.of(
                        pnlStat("realized", realized), pnlStat("unrealized", unrealized), pnlStat("total_pnl", total),
                        pnlStat("best_trade", summary == null ? null : summary.best()),
                        pnlStat("worst_trade", summary == null ? null : summary.worst()),
                        pnlStat("average_profit", summary == null ? null : summary.averageProfit()),
                        pnlStat("average_loss", summary == null ? null : summary.averageLoss()),
                        stat("profit_factor", summary == null ? null : summary.profitFactor(), "", VIOLET))),
                new StatGroup("trading_performance", List.of(
                        statCount("trade_count", lifetime != null ? lifetime.trades() : summary == null ? -1 : summary.trades(), VIOLET),
                        stat("win_rate", winRate, "%", VIOLET),
                        statCount("liquidations", lifetime != null ? lifetime.liquidations() : summary == null ? -1 : summary.liquidations(), VIOLET),
                        new StatMetric("long_short_ratio", summary == null ? null : summary.longShort(), "", null, VIOLET)))));
        if (statisticsMarket == PortfolioAnalytics.Market.ALL) groups.add(new StatGroup("mining_stats", List.of(
                        miningStat("mining_estimate_10s", miningStats == null ? null : miningStats.tenSeconds()),
                        miningStat("mining_estimate_hour", miningStats == null ? null : miningStats.hourly()),
                        miningStat("mining_total", miningStats == null ? null : miningStats.totalMined()))));
        if(statisticsMarket==PortfolioAnalytics.Market.ALL){
            var totals=shopStats.size()==4?shopStats.get(Math.max(0,Math.min(3,statisticsPeriod-1))):null;
            groups.add(new StatGroup("shop_stats",List.of(
                    stat("shop_sale_total",totals==null?null:totals.received()," USDT",GREEN),
                    stat("shop_purchase_total",totals==null?null:totals.spent()," USDT",RED))));
            groups.add(new StatGroup("filter_realty",List.of(
                    stat("realty_spent",totals==null?null:totals.realtySpent()," USDT",RED))));
        }

        int width = Math.min(832, content.width() - 16), height = content.height() - 57;
        if (width < 46 || height <= 0) return;
        Area view = new Area(content.x() + (content.width() - width) / 2, content.y() + 52, width, height);
        // Reserve room for the scrollbar before deciding how many readable cards fit.
        int innerWidth = width - 9 - 14;
        int columns = innerWidth >= 450 ? 4 : innerWidth >= 285 ? 3 : 2;
        int cardHeight = height >= 145 ? 54 : height >= 86 ? 46 : 40;
        int gap = 6, row = cardHeight + gap, step = Math.min(15, height);
        int totalHeight = groups.stream().mapToInt(group -> statisticsGroupHeight(group, columns, row) + gap).sum();
        var scroll = bar(ListPane.STATISTICS);
        Area body = setupScroll(scroll, view, (totalHeight + step - 1) / step, step, bodyScroll, value -> bodyScroll = value);
        graphics.enableScissor(body.x(), body.y(), body.right(), body.bottom());
        try {
            int top = body.y() - scroll.first() * step - scroll.displacement();
            var palette = EconomyStyle.theme();
            for (var group : groups) {
                int groupHeight = statisticsGroupHeight(group, columns, row);
                if (top < body.bottom() && top + groupHeight > body.y()) {
                    Area panel = new Area(body.x(), top, body.width(), groupHeight);
                    EconomyStyle.panel(graphics, panel.x(), panel.y(), panel.width(), panel.height(), palette.panel(), palette.border());
                    text(graphics, label(group.key()), panel.x() + 8, top + 5, panel.width() - 16, TEXT, true);
                    int gridX = panel.x() + 7, gridY = top + 19;
                    int gridWidth = Math.max(0, panel.width() - 14 - (columns - 1) * gap);
                    for (int i = 0; i < group.metrics().size(); i++) {
                        int column = i % columns, left = gridWidth * column / columns;
                        int right = gridWidth * (column + 1) / columns;
                        Area card = new Area(gridX + left + column * gap, gridY + i / columns * row, right - left, cardHeight);
                        if (card.y() >= body.bottom() || card.bottom() <= body.y()) continue;
                        var item = group.metrics().get(i);
                        Component caption = label(item.key());
                        String value = item.value() == null ? label("stat_na").getString() : item.value();
                        String unit = item.value() == null ? "" : item.unit();
                        GamblingTheme.portfolioStatCard(graphics, font, card.x(), card.y(), card.width(), card.height(),
                                caption, statisticsIcon(item.key()), value, unit, themed(item.value() == null ? MUTED : item.color()));
                        if (body.contains(mouseX, mouseY) && card.contains(mouseX, mouseY) && item.value() != null) {
                            exactTooltip = caption.copy().append(" · ").append(item.exact() == null ? item.value() : item.exact());
                        }
                    }
                }
                top += groupHeight + gap;
            }
        } finally { graphics.disableScissor(); }
        scroll.render(graphics, mouseX, mouseY);
    }

    private static int statisticsGroupHeight(StatGroup group, int columns, int row) {
        return 21 + (group.metrics().size() + columns - 1) / columns * row;
    }

    private static String statisticsIcon(String key) {
        return switch (key) {
            case "deposits", "best_trade", "average_profit" -> "+";
            case "withdrawals", "worst_trade", "average_loss" -> "−";
            case "win_rate", "profit_factor" -> "%";
            case "long_short_ratio" -> "↔";
            case "trade_count", "liquidations" -> "#";
            default -> "◇";
        };
    }

    private BigDecimal unrealizedByMarket(PortfolioAnalytics.Market market) {
        if (market == PortfolioAnalytics.Market.ALL) return account.stats().unrealized();
        BigDecimal futuresPnl = BigDecimal.ZERO;
        for (var position : account.positions()) {
            if (position.unrealized() == null) return null;
            futuresPnl = futuresPnl.add(position.unrealized());
        }
        if (market == PortfolioAnalytics.Market.FUTURES) return futuresPnl;
        BigDecimal unrealized = account.stats().unrealized();
        return unrealized == null ? null : unrealized.subtract(futuresPnl);
    }

    private static StatMetric miningStat(String key, BigDecimal value) {
        if (value != null && value.signum() > 0 && value.compareTo(new BigDecimal("0.01")) < 0)
            return new StatMetric(key, "<0.01", "USDT", value.round(new java.math.MathContext(8))
                    .stripTrailingZeros().toPlainString() + " USDT", GREEN);
        return stat(key, value, " USDT", signColor(value));
    }

    private static StatMetric pnlStat(String key, BigDecimal value) {
        return stat(key, value, " USDT", signColor(value));
    }

    private static StatMetric stat(String key, BigDecimal value, String unit, int color) {
        return new StatMetric(key, value == null ? null : CompactAmounts.money(value), unit.strip(),
                value == null ? null : CompactAmounts.moneyFull(value) + unit, color);
    }

    private static StatMetric statCount(String key, long count, int color) {
        return new StatMetric(key, count < 0 ? null : CompactAmounts.groupedExact(BigDecimal.valueOf(count)), "", null, color);
    }

    private static int signColor(BigDecimal value) {
        return value == null || value.signum() == 0 ? MUTED : value.signum() < 0 ? RED : GREEN;
    }

    private void openSimpleHistoryFilters(){
        var choices=new ArrayList<Choice>();
        for(var category:HistoryFilter.values())
            choices.add(new Choice(historyFilterLabel(category),()->{
                dismiss();
                if(category!=filter){selectHistoryFilter(category);refreshWidgets();}
            },category==filter?GREEN:VIOLET));
        showDialog(new Dialog(label("simple_activity_filter"),choices,null));
    }

    private void renderHistory(GuiGraphicsExtractor graphics, List<ExchangeWire.History> rows, Area area, int scroll) {
        int columns=historyFilterColumns(), count=HistoryFilter.values().length;
        int filterRows=simpleMode()?(ExchangeSimpleLayout.compactActivity(area.height())?1:1+(count-1+columns-1)/columns):(count+columns-1)/columns;
        int inset=simpleMode()?ExchangeSimpleLayout.sectionGap(area.height()):SECTION_CONTROL_INSET;
        int gap=simpleMode()?inset:HISTORY_FILTER_GAP;
        int headingY=area.y()+inset+SECTION_CONTROL_HEIGHT+(simpleMode()?gap:6)
                +Math.max(0,filterRows-1)*(SECTION_CONTROL_HEIGHT+gap);
        int top = headingY + 13;
        if (area.bottom() <= top + 1) return;
        boolean unavailable = historyUnavailable;
        var bar = bar(ListPane.HISTORY);
        int side=simpleMode()?inset:5, bottom=simpleMode()?inset:2;
        if(simpleMode()&&area.bottom()-top-bottom<=0)return;
        Area body=setupScroll(bar,new Area(area.x()+side,top,area.width()-2*side,area.bottom()-top-bottom),
                unavailable?0:rows.size(),21,scroll,value->bodyScroll=value);
        Area heading = new Area(body.x(), headingY, body.width(), 12);
        for (int column = 0; column < HISTORY_HEADERS.length; column++) {
            Area cell = historyCell(heading, column);
            String title = label(simpleMode()&&column==2&&cell.width()<108?"simple_history_action":HISTORY_HEADERS[column]).getString();
            if (column == 3) {
                centerScaled(graphics, title, historyCellCenter(cell), headingY + 1, cell.width() - 8, 1F, MUTED, false);
            } else if (column == 4) {
                historyRightText(graphics, cell, headingY + 1, title, MUTED);
            } else fitText(graphics, title, cell.x() + 4, headingY + 1, cell.width() - 8, MUTED);
        }
        graphics.horizontalLine(heading.x(), heading.right() - 1, top - 1, themed(LINE));
        if (unavailable || rows.isEmpty()) {
            displayDataState(graphics, body, 3, historyLoaded, unavailable,
                    filter == HistoryFilter.MIN ? "no_mining_payouts" : "no_history");
            return;
        }
        graphics.enableScissor(body.x(), body.y(), body.right(), body.bottom());
        for (int offset = 0; bar.first() + offset < rows.size() && offset * 21 - bar.displacement() < body.height(); offset++) {
            var item = rows.get(bar.first() + offset);
            int y = top + offset * 21 - bar.displacement();
            Area tile = new Area(body.x(), y, body.width(), 19);
            rounded(graphics, tile, 5, item.alternate() ? 0xff242840 : 0xff181f33);
            var date = Instant.ofEpochMilli(item.time());
            boolean transfer = item.operation().equals("TRANSFER") || item.operation().equals("SPOT_TRANSFER");
            boolean mining = miningCredit(item);
            boolean cheats = HistoryAction.isCheats(item.operation());
            boolean buy = item.operation().equals("SPOT_BUY");
            boolean spot = buy || item.operation().equals("SPOT_SELL");
            boolean shopPurchase = item.operation().equals("SHOP_PURCHASE");
            boolean shop = shopPurchase || item.operation().equals("SHOP_SALE");
            boolean realtyPurchase = item.operation().equals("REALTY_PURCHASE");
            boolean realty = realtyPurchase || item.operation().equals("REALTY_REFUND");
            String type = realty ? label("filter_realty").getString() : mining ? Component.translatableWithFallback("gui.crypto_exchange.history_mining_type","Mining").getString() : shop ? label("filter_shop").getString() : transfer ? label("transfer").getString() : spot ? label("spot").getString()
                    : item.operation().equals("FUT_LIMIT") || item.operation().equals("SPOT_ORDER")
                            ? label("history_order_type").getString() : human(item.operation());
            String action = cheats ? Component.translatableWithFallback("gui.crypto_exchange.history_cheats", "Cheats").getString()
                    : mining ? miningPayoutLabel().getString() : transfer ? java.util.Objects.toString(item.counterparty(), "—")
                    : (spot || shop) ? label((buy || shopPurchase) ? "history_purchase" : "history_sale").getString() : "—";
            if (realty) action = label(realtyPurchase ? "history_purchase" : "history_refund").getString();
            int actionColor = cheats ? ORANGE : mining ? GREEN : (spot || shop || realty) ? ((buy || shopPurchase || realtyPurchase) ? RED : GREEN) : TEXT;
            historyText(graphics, tile, 0, simpleMode()&&historyCell(tile,0).width()<99?SIMPLE_HISTORY_TIME.format(date):TIME.format(date), MUTED);
            String ticker = mining ? null : item.tradeAsset() != null ? item.tradeAsset().name() : switch (item.operation()) {
                case "TRANSFER", "SPOT_TRANSFER", "BUY_USDT", "SELL_USDT", "SPOT_ORDER" -> item.currency();
                default -> null;
            };
            renderHistoryType(graphics, historyCell(tile, 1), type, spot ? null : ticker);
            var sold = item.soldItem();
            var shownItem = soldItemStack(sold);
            String soldName = sold == null ? null : shownItem.isEmpty() ? sold.id() : shownItem.getHoverName().getString();
            if (spot && ticker != null) renderSpotHistoryAction(graphics, historyCell(tile, 2), action, actionColor, ticker);
            else if (sold == null) historyText(graphics, tile, 2, action, actionColor);
            else renderShopItem(graphics, historyCell(tile, 2), action, actionColor, shownItem, soldName, sold.quantity());
            Area unit = historyCell(tile, 3);
            if (item.currency() == null) {
                centerScaled(graphics, "—", historyCellCenter(unit), y + 5, unit.width() - 8, 1F, MUTED, false);
            } else if (!CoinAtlas.hasIcon(item.currency())) {
                centerScaled(graphics, item.currency(), historyCellCenter(unit), y + 5, unit.width() - 8, 1F, TEXT, false);
            } else CoinAtlas.draw(graphics, item.currency(), historyCellCenter(unit) - 6, y + 3, 12);
            historyRightText(graphics, historyCell(tile, 4), y + 5, historyAmount(item, false), signColor(item.amount()));
            if (body.contains(mouseX, mouseY) && tile.contains(mouseX, mouseY)) {
                var typeLine = historyDetail("history_type", type);
                if (cheats || spot || shop || realty) {
                    typeLine.append(" • ").append(Component.literal(action).withStyle(style -> style.withColor(actionColor & 0xffffff)));
                }
                var tip = historyDetail("history_date", HISTORY_TIME.format(date)).append("\n").append(typeLine);
                var reason = historyReason(item);
                if (reason != null) tip.append("\n\n").append(reason);
                if (transfer && item.counterparty() != null && !item.counterparty().isBlank())
                    tip.append("\n\n").append(historyDetail(item.amount().signum() < 0 ? "history_recipient" : "history_sender", item.counterparty()));
                historyTooltip = tip;
                if(mining){
                    var symbol=com.sss.cryptoeconomy.client.MiningValueTooltip.asset(item.currency());
                    var quote=symbol==null?null:this.spot.get(symbol);
                    tip.append("\n\n").append(action).append("\n").append(historySignedAmount(item));
                    var details = CompactAmounts.miningTooltip(item.currency(), item.amount(), quote == null ? null : quote.price());
                    tip.append("\n").append(markHistoryMoney(details.get(2)));
                    exactTooltip=tip;
                    continue;
                }
                if (realty && item.buildingName() != null && !item.buildingName().isBlank()) {
                    tip.append("\n").append(historyDetail("history_building", item.buildingName()));
                }
                if (sold != null) tip.append("\n\n").append(soldName).append(" \u00d7").append(Integer.toString(sold.quantity()));
                if (spot && item.tradeAsset() != null && item.tradeQuantity() != null) {
                    String quantity = CompactAmounts.groupedExact(item.tradeQuantity()) + " " + item.tradeAsset().name();
                    tip.append("\n\n").append(label(buy ? "history_bought" : "history_sold").append(": ").append(markHistoryMoney(Component.literal(quantity))));
                }
                tip.append("\n").append(historySignedAmount(item));
                if (item.operation().equals("SPOT_TRANSFER")) {
                    tip.append("\n").append(label("history_value", item.usdtValue() == null ? "—"
                            : markHistoryMoney(Component.literal(CompactAmounts.moneyFull(item.usdtValue()) + " USDT"))));
                }
                if (item.operation().startsWith("FUT_") && item.profit() != null) {
                    tip.append("\n").append(label("history_payout")).append(": ").append(
                            markHistoryMoney(Component.literal(CompactAmounts.historyMoney(item.amount(),true) + " USDT")));
                    var pnl = item.profit();
                    var pnlLine = label("history_pnl").append(": ").append(
                            markHistoryMoney(Component.literal(CompactAmounts.signedHistoryMoney(pnl) + " USDT")));
                    tip.append("\n").append(pnlLine.withStyle(style -> style.withColor(themed(signColor(pnl)) & 0xffffff)));
                }
                exactTooltip = tip;
            }
        }
        graphics.disableScissor();
        bar.render(graphics, mouseX, mouseY);
    }

    private static net.minecraft.network.chat.MutableComponent markHistoryMoney(Component value) {
        return value.copy().withStyle(style -> style.withInsertion(HISTORY_MONEY_STYLE));
    }

    private Component historySignedAmount(ExchangeWire.History item) {
        return label("history_amount").append(": ")
                .append(markHistoryMoney(Component.literal(historyAmount(item, true)))
                        .withStyle(style -> style.withColor(themed(signColor(item.amount())) & 0xffffff)));
    }

    private static Component historyReason(ExchangeWire.History item) {
        var reason = item.reason();
        if (reason == null) return null;
        return switch (reason.kind()) {
            case "build", "fee", "cancelled", "skipped" -> label("history_reason_" + reason.kind());
            case "speed" -> {
                var from = historySpeedName(reason.previousSpeed());
                var to = historySpeedName(reason.nextSpeed());
                yield from != null && to != null ? label("history_reason_speed_pair", from, to)
                        : to != null ? label("history_reason_speed_target", to) : label("history_reason_speed");
            }
            default -> null;
        };
    }

    private static Component historySpeedName(String mode) {
        if (mode == null) return null;
        return switch (mode) {
            case "SLOW", "NORMAL", "FAST", "VERY_FAST", "INSTANT" -> label("history_speed_" + mode.toLowerCase(Locale.ROOT));
            default -> null;
        };
    }

    private static net.minecraft.world.item.ItemStack soldItemStack(ExchangeWire.SoldItem sold) {
        if (sold == null || sold.id() == null) return net.minecraft.world.item.ItemStack.EMPTY;
        var id = net.minecraft.resources.Identifier.tryParse(sold.id());
        if (id == null) return net.minecraft.world.item.ItemStack.EMPTY;
        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        return item == null || item == net.minecraft.world.item.Items.AIR
                ? net.minecraft.world.item.ItemStack.EMPTY : new net.minecraft.world.item.ItemStack(item);
    }

    private void renderShopItem(GuiGraphicsExtractor graphics, Area cell, String action, int color,
                                net.minecraft.world.item.ItemStack stack, String name, int count) {
        int x = cell.x() + 4, y = cell.y() + 5, width = cell.width() - 8;
        String quantity = "\u00d7" + count;
        int qtyWidth = Math.min(textWidth(quantity, false), Math.max(0, width / 4));
        int icon = stack.isEmpty() ? 0 : 12;
        int prefixWidth = width - qtyWidth - icon - (icon == 0 ? 0 : 3) - 3 - 14;
        if (qtyWidth == 0 || prefixWidth < historyActionSeparatorWidth() + 14) {
            fitText(graphics, action, x, y, width, color);
            return;
        }
        x = renderHistoryActionPrefix(graphics, action, color, x, y, prefixWidth);
        if (icon != 0) {
            graphics.pose().pushMatrix();
            try {
                graphics.pose().translate(x, cell.y() + 3);
                graphics.pose().scale(.75f, .75f);
                graphics.item(stack, 0, 0);
            } finally { graphics.pose().popMatrix(); }
            x += icon + 3;
        }
        int qtyX = cell.right() - 4 - qtyWidth;
        fitText(graphics, name, x, y, qtyX - x - 3, TEXT);
        fitText(graphics, quantity, qtyX, y, qtyWidth, MUTED);
    }

    private static final String HISTORY_ACTION_SEPARATOR = "\u2022";
    private static final int HISTORY_ACTION_GAP = 3;

    private int historyActionSeparatorWidth() {
        return textWidth(HISTORY_ACTION_SEPARATOR, false) + 2 * HISTORY_ACTION_GAP;
    }

    private int renderHistoryActionPrefix(GuiGraphicsExtractor graphics, String action, int color, int x, int y, int width) {
        int actionWidth = Math.min(textWidth(action, false), width - historyActionSeparatorWidth());
        fitText(graphics, action, x, y, actionWidth, color);
        int muted = themed(MUTED);
        int gray = ((muted >> 16 & 255) * 3 + (muted >> 8 & 255) * 6 + (muted & 255)) / 10;
        com.sss.cryptoeconomy.client.UiEditBridge.drawString(graphics,font, HISTORY_ACTION_SEPARATOR, x + actionWidth + HISTORY_ACTION_GAP, y,
                (muted & 0xff000000) | gray * 0x010101, false);
        return x + actionWidth + historyActionSeparatorWidth();
    }

    private void renderSpotHistoryAction(GuiGraphicsExtractor graphics, Area cell, String action, int color, String ticker) {
        int x = cell.x() + 4, y = cell.y() + 5, width = cell.width() - 8;
        int icon = CoinAtlas.hasIcon(ticker) ? 12 : 0;
        int iconWidth = icon == 0 ? 0 : icon + HISTORY_ACTION_GAP;
        int labelRoom = width - historyActionSeparatorWidth() - iconWidth;
        if (labelRoom < 23) {
            fitText(graphics, action, x, y, width, color);
            return;
        }
        int tickerWidth = Math.min(textWidth(ticker, false), labelRoom - 14);
        x = renderHistoryActionPrefix(graphics, action, color, x, y, width - iconWidth - tickerWidth);
        if (icon != 0) CoinAtlas.draw(graphics, ticker, x, cell.y() + (cell.height() - icon) / 2, icon);
        x += iconWidth;
        fitText(graphics, ticker, x, y, cell.right() - 4 - x, TEXT);
    }

    private void renderHistoryType(GuiGraphicsExtractor graphics, Area cell, String type, String ticker) {
        int x = cell.x() + 4, y = cell.y() + 5, width = cell.width() - 8;
        int icon = 12, gap = 3;
        String separator = "•";
        int dotWidth = textWidth(separator, false);
        int fixed = dotWidth + icon + 3 * gap;
        if (ticker == null || width < fixed + 4 || simpleMode()&&width<75) {
            fitText(graphics, type, x, y, width, TEXT);
            return;
        }
        int typeWidth = textWidth(type, false);
        int tickerWidth = Math.min(textWidth(ticker, false), width - fixed - Math.min(typeWidth, width / 5));
        if (tickerWidth <= 0) tickerWidth = 1;
        int shownType = Math.min(typeWidth, width - fixed - tickerWidth);
        fitText(graphics, type, x, y, shownType, TEXT);
        x += shownType + gap;
        fitText(graphics, separator, x, y, dotWidth, MUTED);
        x += dotWidth + gap;
        CoinAtlas.draw(graphics, ticker, x, cell.y() + (cell.height() - icon) / 2, icon);
        fitText(graphics, ticker, x + icon + gap, y, tickerWidth, TEXT);
    }

    private static final int[] SIMPLE_HISTORY_COLUMNS={0,21,41,68,82,100};
    private static final java.time.format.DateTimeFormatter SIMPLE_HISTORY_TIME=java.time.format.DateTimeFormatter.ofPattern("dd.MM HH:mm")
            .withZone(java.time.ZoneId.systemDefault());
    private Area historyCell(Area row, int column) {
        var divisions=simpleMode()?SIMPLE_HISTORY_COLUMNS:HISTORY_COLUMNS;
        int start = row.width() * divisions[column] / 100;
        int end = row.width() * divisions[column + 1] / 100;
        return new Area(row.x() + start, row.y(), end - start, row.height());
    }

    private static int historyCellCenter(Area cell) { return cell.x() + cell.width() / 2; }

    private void historyRightText(GuiGraphicsExtractor graphics, Area cell, int y, String text, int color) {
        int width = Math.min(textWidth(text, false), cell.width() - 8);
        fitText(graphics, text, cell.right() - width - 4, y, width, color);
    }

    private void historyText(GuiGraphicsExtractor graphics, Area row, int column, String value, int color) {
        Area cell = historyCell(row, column);
        fitText(graphics, value, cell.x() + 4, row.y() + 5, cell.width() - 8, color);
    }

    private static net.minecraft.network.chat.MutableComponent historyDetail(String key, String value) {
        return label(key).append(": ").append(value);
    }

    private static String historyAmount(ExchangeWire.History item, boolean exact) {
        boolean usdt = "USDT".equals(item.currency());
        BigDecimal absolute = item.amount().abs();
        String number = usdt ? CompactAmounts.historyMoney(absolute, exact)
                : exact || miningCredit(item) ? CompactAmounts.groupedExact(absolute) : CompactAmounts.compactQuantity(absolute);
        String sign = item.amount().signum() == 0 ? "" : item.amount().signum() < 0 ? "−" : "+";
        if (exact) return sign + number + (item.currency() == null ? "" : " " + item.currency());
        return sign + number + (usdt ? USDT_SUFFIX : "");
    }


    private void displayDataState(GuiGraphicsExtractor graphics, Area area, int top, boolean loaded, boolean unavailable, String empty) {
        if (area.height() < top + 9) return;
        text(graphics, label(unavailable ? "unavailable" : loaded ? empty : "loading_exchange"),
                area.x() + 8, area.y() + top, area.width() - 16, MUTED, false);
    }

    private static String human(String operation) {
        String key = KEY + "operation." + operation.toLowerCase(Locale.ROOT);
        if (net.minecraft.locale.Language.getInstance().has(key)) return Component.translatable(key).getString();
        return operation.replace('_', ' ');
    }

    private static String formatted(net.minecraft.util.FormattedCharSequence sequence) {
        var result = new StringBuilder();
        sequence.accept((index, style, codePoint) -> { result.appendCodePoint(codePoint); return true; });
        return result.toString();
    }

    private int textWidth(String value, boolean bold) {
        return font.width(value);
    }

    private void text(GuiGraphicsExtractor graphics, Component value, int x, int y, int max, int color, boolean bold) {
        if (max <= 0) return;
        String string = value.getString();
        if (string.isEmpty()) return;
        color = themed(color);
        if (font.width(value) <= max) com.sss.cryptoeconomy.client.UiEditBridge.drawString(graphics,font, value, x, y, color, false);
        else com.sss.cryptoeconomy.client.UiEditBridge.drawString(graphics,font, font.plainSubstrByWidth(string, Math.max(1, max - 7)) + "…", x, y, color, false);
    }

    private record TooltipSpan(String text, int color, int width, String icon) {}

    private void addTooltipSpan(List<TooltipSpan> line, String value, int color, boolean money) {
        var parts=CompactAmounts.inlineMoney(value,money,CoinAtlas::hasIcon);
        String unit=parts.ticker();
        if (unit==null) {
            line.add(new TooltipSpan(value,color,textWidth(value,false),null));
            return;
        }
        String prefix = parts.prefix();
        line.add(new TooltipSpan(prefix,color,textWidth(prefix,false),null));
        line.add(new TooltipSpan(unit,color,12+textWidth(unit,false),unit));
    }

    private void drawTooltip(GuiGraphicsExtractor graphics, Component message, int mx, int my) {
        if(simpleMode()&&window!=null&&message!=historyTooltip){
            drawSimpleTooltip(graphics,message,mx,my);
            return;
        }
        List<List<TooltipSpan>> lines = new ArrayList<>();
        lines.add(new ArrayList<>());
        message.visit((style, value) -> {
            int color = style.getColor() == null ? TEXT : 0xff000000 | style.getColor().getValue();
            String[] parts = value.split("\\R", -1);
            for (int i = 0; i < parts.length; i++) {
                if (i > 0) lines.add(new ArrayList<>());
                if (!parts[i].isEmpty()) {
                    addTooltipSpan(lines.get(lines.size()-1), parts[i], color, HISTORY_MONEY_STYLE.equals(style.getInsertion()));
                }
            }
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        int[] widths = lines.stream().mapToInt(line -> line.stream().mapToInt(TooltipSpan::width).sum()).toArray();
        int width = Math.min(this.width - 8,
                java.util.Arrays.stream(widths).max().orElse(0) + 14);
        int lineHeight = font.lineHeight + 2;
        int tooltipHeight = 6 + lines.size() * lineHeight;
        int x = Math.max(4, Math.min(mx + 12, this.width - width - 4));
        int y = Math.max(4, Math.min(my - tooltipHeight - 3, height - tooltipHeight - 4));
        if (simpleMode() && window != null) {
            var bounds = ExchangeSimpleLayout.tooltip(new ExchangeSimpleLayout.Box(window.x(),window.y(),window.width(),window.height()),
                    this.width,height,mx,my,width,tooltipHeight);
            x=bounds.x(); y=bounds.y(); width=bounds.width(); tooltipHeight=bounds.height();
        }
        if(width<=14||tooltipHeight<=6) return;
        graphics.pose().pushMatrix();
        graphics.nextStratum();
        surface(graphics, new Area(x, y, width, tooltipHeight), CHART);
        graphics.enableScissor(x+4,y+2,x+width-4,y+tooltipHeight-2);
        for (int i = 0; i < lines.size(); i++) {
            float scale = Math.min(1F, (width - 14) / (float) Math.max(1, widths[i]));
            graphics.pose().pushMatrix();
            graphics.pose().translate(x + 7, y + 3 + i * lineHeight + (1 - scale) * 4);
            graphics.pose().scale(scale, scale);
            int left = 0;
            for (var span : lines.get(i)) {
                int pad = span.icon()==null ? 0 : 12;
                if(pad!=0) CoinAtlas.draw(graphics,span.icon(),left,-1,10);
                text(graphics, Component.literal(span.text()), left+pad, 0, span.width()-pad+1, span.color(), false);
                left += span.width();
            }
            graphics.pose().popMatrix();
        }
        graphics.disableScissor();
        graphics.pose().popMatrix();
    }

    private void drawSimpleTooltip(GuiGraphicsExtractor graphics,Component message,int mx,int my){
        int max=Math.min(218,Math.min(width,window.width())-20);
        if(max<=0)return;
        var lines=font.split(message,max);
        int lineHeight=font.lineHeight+2;
        int slots=Math.max(0,(Math.min(height,window.height())-18)/lineHeight);
        int limit=Math.min(lines.size(),slots);
        if(limit==0)return;
        int mw=0;
        for(int i=0;i<limit;i++)mw=Math.max(mw,font.width(lines.get(i)));
        var bounds=ExchangeSimpleLayout.tooltip(new ExchangeSimpleLayout.Box(window.x(),window.y(),window.width(),window.height()),
                width,height,mx,my,Math.min(max+12,mw+12),limit*lineHeight+8);
        graphics.pose().pushMatrix();
        graphics.nextStratum();
        surface(graphics,box(bounds),CHART);
        graphics.enableScissor(bounds.x()+4,bounds.y()+3,bounds.right()-4,bounds.bottom()-3);
        try{
            int y=bounds.y()+4;
            for(int i=0;i<limit;i++){
                com.sss.cryptoeconomy.client.UiEditBridge.drawString(graphics,font,lines.get(i),bounds.x()+6,y,EconomyStyle.theme().text(),false);
                y+=lineHeight;
            }
        }finally{
            graphics.disableScissor();
            graphics.pose().popMatrix();
        }
    }

    private void hoverExact(Area area, BigDecimal amount, String unit) {
        if (area.contains(mouseX, mouseY) && amount != null) {
            exactTooltip = Component.literal(CompactAmounts.withUnit(USDT_SUFFIX.equals(unit)?(simpleMode()?CompactAmounts.exact(amount):CompactAmounts.quoteNumber(amount)):CompactAmounts.groupedExact(amount), unit));
        }
    }

    private void toast(Component text) {
        statusText = text;
        statusUntil = tick + prefs.notificationSeconds * 20;
    }

    private void clearBackgroundFocus() {
        if (getFocused() != null) getFocused().setFocused(false);
        setFocused(null);
        setDragging(false);
    }

    private void resetModalInteraction() {
        focusedModalChoice = -1;
        clearBackgroundFocus();
        scrollBars.values().forEach(ListScroll::release);
        if (chartDrag) chart.finishPan();
        chartDrag = chartMoved = false;
        axisDrag = null;
        lastAxisClick = null;
        buttonMotion.clear();
    }

    private void showDialog(Dialog dialog) {
        localSettingInput=null;
        resetModalInteraction();
        this.dialog = dialog;
        leverageForm = settingsMenu = false;
        protectionForm = false;
        protectingPosition = null;
        modalReturn = null;
        editingOrder = null;
        currencyPicker = false;
        currencyScroll = modalScroll = 0;
        modalError = null;
        cashForm = CashForm.NONE;
        modalCoin = null;
        assetDetails = false;
        detailHolding = null;
        detailPosition = null;
        modalInput = modalSecond = null;
        modalSlider = null;
        if (dialog.inputAction() != null) createModalInput();
    }

    private void createModalInput() {
        Area area = modalBox();
        String first = modalInput == null ? "" : modalInput.getValue();
        String second = modalSecond == null ? "" : modalSecond.getValue();
        int buttons = choiceBox(area, 0, 2).y();
        int x = area.x() + 11, width = area.width() - 22;
        modalInput = new ExchangeField(font, new Area(x, buttons - (editingOrder == null ? 43 : 65), width, 18),
                editingOrder == null ? label(protectionForm ? "price_usdt" : "input") : label(editingFuturesOrder ? "margin" : "quantity"));
        modalInput.setMaxLength(50);
        modalInput.setFilter(editingOrder == null ? ExchangeScreen::decimalInput : ExchangeScreen::amountInput);
        modalInput.setValue(first);
        modalInput.setFocused(true);
        if (protectionForm) modalInput.setResponder(value -> { if (!updatingProtection) modalReturn = null; });
        if (editingOrder != null) {
            modalSecond = new ExchangeField(font, new Area(x, buttons - 43, width, 18), label("threshold"));
            modalSecond.setMaxLength(50);
            modalSecond.setFilter(ExchangeScreen::decimalInput);
            modalSecond.setValue(second);
        }
    }

    private Area modalBox() {
        int w = Math.min(418, window.width() - 26);
        if (!welcome && hasPortfolioDetails()) {
            int h = Math.min(window.height() - 12, detailPosition == null ? 145 : 304);
            return new Area(window.x() + (window.width() - w) / 2, window.y() + (window.height() - h) / 2, w, h);
        }
        if (!welcome && assetDetails) {
            int h = Math.min(window.height() - 12, 186);
            return new Area(window.x() + (window.width() - w) / 2, window.y() + (window.height() - h) / 2, w, h);
        }
        if (!welcome && cashForm != CashForm.NONE) {
            int h=Math.min(window.height()-12,simpleMode()?ExchangeSimpleLayout.TRANSFER_HEIGHT
                    +ExchangeSimpleLayout.pickerExtra(simplePickerRows()):190);
            return new Area(window.x() + (window.width() - w) / 2, window.y() + (window.height() - h) / 2, w, h);
        }
        Component message = welcome ? label("welcome_text") : dialog.description();
        int lines = font.split(message, w - 28).size();
        int choices = welcome ? 1 : dialog.inputAction() != null || editingOrder != null ? 2 : dialog.choices().size();
        int h = Math.min(window.height() - 14, Math.max(70, (welcome ? 34 : settingsMenu ? 23 : 32) + (protectionForm ? 20 : 0) + (modalCoin != null ? 26 : 0) + (leverageForm ? 21 : 0) + Math.min(lines, 10) * 11
                + ((choices + 1) / 2) * 21 + (editingOrder != null ? 65 : dialog != null && dialog.inputAction() != null ? 43 : 0)));
        return new Area(window.x() + (window.width() - w) / 2, window.y() + (window.height() - h) / 2, w, h);
    }

    private void acknowledgeWelcome() {
        welcome = false;
        if (minecraft.player != null && prefs.welcomed.add(minecraft.player.getUUID().toString())) prefs.save();
    }

    private List<Choice> dialogChoices() {
        if (welcome) return List.of(new Choice(label("continue"), this::acknowledgeWelcome, VIOLET));
        if (cashForm != CashForm.NONE) return List.of(
                new Choice(label("submit_transfer"), this::submitCash, GREEN),
                new Choice(label("cancel"), this::dismiss, MUTED));
        if (dialog.inputAction() == null && editingOrder == null) return dialog.choices();
        return List.of(new Choice(label("confirm"), this::submitPrompt, GREEN), new Choice(label("cancel"), this::dismiss, MUTED));
    }

    private int choiceColumns(Area dialogBox, int total) {
        return total == 1 ? 1 : hasPortfolioDetails() && dialogBox.width() >= 230 && total > 4 ? 3 : 2;
    }

    private Area choiceBox(Area dialogBox, int index, int total) {
        if(simpleMode()&&cashForm==CashForm.TRANSFER&&total==2)
            return box(simpleTransfer(dialogBox).actions().get(index));
        if(assetDetails && total==1) return new Area(dialogBox.x()+8,dialogBox.bottom()-30,dialogBox.width()-16,18);
        int columns = choiceColumns(dialogBox, total);
        int w = (dialogBox.width() - 22 - (columns - 1) * 5) / columns;
        int rows = (total + columns - 1) / columns;
        return new Area(dialogBox.x() + 11 + (index % columns) * (w + 5),
                dialogBox.bottom() - 9 - (rows - index / columns) * 21, w, 18);
    }

    private void renderDialog(GuiGraphicsExtractor graphics, int mx, int my, float partial) {
        graphics.pose().pushMatrix();
        graphics.nextStratum();
        int shade = 0x9a000000; // Same dimming as the Gambling information popup.
        graphics.fill(window.x(), window.y(), window.right(), window.bottom(), shade);
        Area area = modalBox();
        surface(graphics, area, PANEL);
        if (cashForm != CashForm.NONE) {
            renderCash(graphics, area, mx, my, partial);
            graphics.pose().popMatrix();
            return;
        }
        if (assetDetails) {
            renderAssetInfo(graphics, area);
            Area close = choiceBox(area, 0, 1);
            paintButton(graphics, close, label("close"), focusedModalChoice == 0, VIOLET, close.contains(mx, my), false);
            graphics.pose().popMatrix();
            if (exactTooltip != null) drawTooltip(graphics, exactTooltip, mx, my);
            return;
        }
        if (welcome) modalTitle(graphics, area, label("welcome_title"), area.y() + 9, VIOLET);
        var description = welcome ? label("welcome_text") : dialog.description();
        int y = area.y() + (welcome ? 22 : 10);
        if (modalCoin != null) {
            String name = modalCoin.displayName() + (hasPortfolioDetails() ? " · " + modalCoin.name() : "");
            int nameWidth = Math.min(textWidth(name, true), area.width() - 48);
            int start = area.x() + (area.width() - 25 - nameWidth) / 2;
            CoinAtlas.draw(graphics, modalCoin.name(), start, y, 20);
            fitText(graphics, name, start + 25, y + 6, nameWidth, TEXT);
            y += 26;
        }
        var choices = dialogChoices();
        int bottom = modalInput != null ? modalInput.getY() - (protectionForm ? 20 : 0) : choiceBox(area, 0, Math.max(1, choices.size())).y() - 2;
        if (hasPortfolioDetails()) renderPortfolioDetails(graphics, area, y, bottom);
        else renderDialogDescription(graphics, area, description, y, bottom);
        if (protectionForm) {
            for (int index = 0; index < 5; index++) {
                var option = option(protectionForStop, index);
                Area quick = protectionQuick(area, index);
                paintButton(graphics, quick, optionLabel(protectionForStop, option), option.equals(modalReturn), VIOLET,
                        quick.contains(mx, my) ? 1 : 0, false, modalTrigger(option) != null);
            }
        }
        if (modalInput != null) modalInput.extractRenderState(graphics, mx, my, partial);
        if (modalSecond != null) modalSecond.extractRenderState(graphics, mx, my, partial);
        if (modalError != null) text(graphics, modalError, area.x() + 11, choiceBox(area, 0, 2).y() - 17,
                area.width() - 22, RED, false);
        if (modalSlider != null) modalSlider.extractRenderState(graphics, mx, my, partial);
        for (int i = 0; i < choices.size(); i++) {
            var choice = choices.get(i);
            Area box = choiceBox(area, i, choices.size());
            if (choiceReady(choice)) {
                paintButton(graphics, box, choice.label(), focusedModalChoice == i, choice.color(), box.contains(mx, my), false);
            } else {
                paintButton(graphics, box, choice.label(), false, choice.color(), 0.0, false, false);
            }
        }
        graphics.pose().popMatrix();
    }

    private boolean hasPortfolioDetails() { return detailHolding != null || detailPosition != null; }

    private record DetailValue(String label, String value, int color) {}

    private void renderPortfolioDetails(GuiGraphicsExtractor graphics, Area area, int y, int bottom) {
        List<List<DetailValue>> groups;
        if (detailHolding != null) {
            var latest = holding(detailHolding.asset());
            var item = latest == null ? detailHolding : latest;
            var quote = freshRow(item.asset(), false);
            groups = List.of(List.of(
                    new DetailValue("total", CompactAmounts.groupedExact(item.total()), TEXT),
                    new DetailValue("available", CompactAmounts.groupedExact(item.free()), TEXT),
                    new DetailValue("reserved", CompactAmounts.groupedExact(item.total().subtract(item.free())), TEXT),
                    new DetailValue("current_value", moneyValue(quote == null ? null : quote.price().multiply(item.total())), TEXT)));
        } else {
            var latest = position(detailPosition.id());
            var item = latest == null ? detailPosition : latest;
            var quote = freshRow(item.asset(), true);
            boolean longSide = item.side().equals("LONG");
            BigDecimal roe = item.unrealized() == null || item.margin().signum() == 0 ? null
                    : item.unrealized().movePointRight(2).divide(item.margin(), 2, RoundingMode.HALF_UP);
            groups = List.of(
                    List.of(new DetailValue("direction", label(longSide ? "long" : "short").getString(), longSide ? GREEN : RED),
                            new DetailValue("margin_type", label("isolated").getString(), TEXT),
                            new DetailValue("margin", moneyValue(item.margin()), TEXT),
                            new DetailValue("leverage", item.leverage() + "×", TEXT),
                            new DetailValue("size_label", moneyValue(item.size()), TEXT),
                            new DetailValue("pnl", moneyValue(item.unrealized()), signColor(item.unrealized())),
                            new DetailValue("roe", CompactAmounts.groupedExact(roe) + (roe == null ? "" : "%"), signColor(roe))),
                    List.of(new DetailValue("entry", CompactAmounts.previewQuote(item.entry()), TEXT),
                            new DetailValue("current_price", CompactAmounts.previewQuote(quote == null ? null : quote.mark()), TEXT),
                            new DetailValue("liquidation", CompactAmounts.previewQuote(item.liquidation()), ORANGE)),
                    List.of(new DetailValue("stop_loss", protectionPrice(item.stop()), TEXT),
                            new DetailValue("take_profit", protectionPrice(item.take()), TEXT),
                            new DetailValue("trailing_stop", label("unavailable").getString(), MUTED)));
        }
        int rowHeight = 14;
        int rows = groups.stream().mapToInt(List::size).sum() + groups.size() - 1;
        var scroll = bar(ListPane.MODAL);
        Area body = setupScroll(scroll, new Area(area.x() + 11, y, area.width() - 22, Math.max(1, bottom - y)),
                rows, rowHeight, modalScroll, value -> modalScroll = value);
        graphics.enableScissor(body.x(), body.y(), body.right(), body.bottom());
        int top = body.y() - scroll.first() * rowHeight - scroll.displacement();
        for (var group : groups) {
            pixelFrame(graphics, new Area(body.x(), top, body.width(), group.size() * rowHeight), CARD_FRAME, CHART);
            for (var value : group) {
                int middle = body.x() + body.width() / 2;
                fitText(graphics, label(value.label()).getString(), body.x() + 5, top + 3, middle - body.x() - 8, MUTED);
                fitText(graphics, value.value(), middle, top + 3, body.right() - middle - 5, value.color());
                top += rowHeight;
            }
            top += rowHeight;
        }
        graphics.disableScissor();
        scroll.render(graphics, mouseX, mouseY);
    }

    private static String protectionPrice(BigDecimal value) {
        return value == null || value.signum() <= 0 ? "—" : CompactAmounts.previewQuote(value);
    }

    private static String moneyValue(BigDecimal value) {
        return value == null ? "—" : CompactAmounts.moneyFull(value) + " USDT";
    }

    private void renderDialogDescription(GuiGraphicsExtractor graphics, Area area, Component description, int y, int bottom) {
        int wrap = area.width() - 28;
        var lines = font.split(description, wrap);
        int firstLineEnd = description.getString().indexOf('\n');
        String title = firstLineEnd < 0 ? description.getString() : description.getString().substring(0, firstLineEnd);
        int titleLines = welcome ? 0 : font.split(Component.literal(title), wrap).size();
        var scroll = bar(ListPane.MODAL);
        var body = setupScroll(scroll, new Area(area.x() + 10, y, area.width() - 20, Math.max(1, bottom - y)),
                lines.size(), 11, modalScroll, value -> modalScroll = value);
        graphics.enableScissor(body.x(), body.y(), body.right(), body.bottom());
        int lineY = y - scroll.displacement();
        for (int i = scroll.first(); i < lines.size() && lineY < body.bottom(); i++, lineY += 11) {
            Component line = Component.literal(formatted(lines.get(i)));
            if (i < titleLines) modalTitle(graphics, area, line, lineY, TEXT);
            else text(graphics, line, body.x() + 1, lineY, body.width() - 2, TEXT, false);
        }
        graphics.disableScissor();
        scroll.render(graphics, mouseX, mouseY);
    }

    private ExchangeField activeModalField() {
        return modalSecond != null && modalSecond.isFocused() ? modalSecond : modalInput;
    }

    private int simplePickerRows() {
        return !currencyPicker ? 0 : ExchangeSimpleLayout.pickerRows(1+portfolioHoldings().size(),window.height()-12);
    }

    private ExchangeSimpleLayout.Transfer simpleTransfer(Area area){
        return ExchangeSimpleLayout.transfer(new ExchangeSimpleLayout.Box(area.x(),area.y(),area.width(),area.height()),simplePickerRows());
    }

    private Area directionBox(Area area) {
        if(simpleMode())return box(simpleTransfer(area).currency());
        return new Area(area.x() + 12, area.y() + 25, area.width() - 24, 18);
    }

    private void renderCash(GuiGraphicsExtractor graphics, Area area, int mx, int my, float partial) {
        var layout=simpleMode()?simpleTransfer(area):null;
        int titleY=layout==null?area.y()+10:layout.title().y();
        modalTitle(graphics,area,dialog.description(),titleY,TEXT);
        Area direction=layout==null?directionBox(area):box(layout.currency());
        paintButton(graphics, direction, Component.literal(transferTicker() + " ▾"), currencyPicker, BLUE,
                direction.contains(mx, my), false);
        Component availability = label("available_balance", formattedTransferAmount(transferAvailable()));
        if(layout==null)text(graphics,modalError==null?availability:modalError,area.x()+12,area.y()+45,area.width()-24,
                modalError==null?MUTED:RED,false);
        else {
            var available=layout.available();
            if(!currencyPicker)fitText(graphics,(modalError==null?availability:modalError).getString(),available.x(),available.y(),
                    available.width(),modalError==null?MUTED:RED);
            alignTransferField(modalSecond,layout.recipient());
            alignTransferField(modalInput,layout.amount());
        }
        renderTransferFees(graphics, area);
        modalSecond.extractRenderState(graphics, mx, my, partial);
        modalInput.extractRenderState(graphics, mx, my, partial);
        List<Choice> choices = dialogChoices();
        for (int index = 0; index < choices.size(); index++) {
            Choice choice = choices.get(index);
            Area button = choiceBox(area, index, choices.size());
            paintButton(graphics, button, choice.label(), false, choice.color(), button.contains(mx, my), false);
        }
        if (currencyPicker) renderCurrencies(graphics, area, mx, my);
    }
    private static void alignTransferField(ExchangeField field,ExchangeSimpleLayout.Box slot){
        field.setX(slot.x()); field.setY(slot.y());
        field.setWidth(slot.width()); field.setHeight(slot.height());
    }
    private String transferTicker() { return transferAsset == null ? "USDT" : transferAsset.name(); }

    private void modalTitle(GuiGraphicsExtractor graphics, Area area, Component title, int y, int color) {
        centerScaled(graphics, title.getString(), area.x() + area.width() / 2, y, area.width() - 30, 1F, color, true);
    }

    private String formattedTransferAmount(BigDecimal amount) {
        if (amount == null) return "—";
        String value = transferAsset == null ? CompactAmounts.moneyFull(amount) : CompactAmounts.groupedExact(amount);
        return value + " " + transferTicker();
    }

    private void renderTransferFees(GuiGraphicsExtractor graphics, Area area) {
        int top=area.y()+96;
        Area panel=simpleMode()?box(simpleTransfer(area).fees()):new Area(area.x()+12,top,area.width()-24,
                Math.min(39,choiceBox(area,0,2).y()-top-3));
        if(panel.height()<15)return;
        top=panel.y();
        pixelFrame(graphics, panel, CARD_FRAME, CHART);
        var entered = cashValue(modalInput.getValue());
        var terms = positive(entered) ? TransferTerms.of(entered, transferAsset,exchangeAchievement()) : null;
        int perRow=(panel.height()-6)/3;
        int px=simpleMode()?ExchangeSimpleLayout.sectionGap(area.height()):5;
        int py=simpleMode()?(panel.height()-3*perRow)/2:3;
        float scale=Math.min(1F,perRow/(float)font.lineHeight);
        fitText(graphics,label("transfer_gross",formattedTransferAmount(terms==null?null:terms.gross())).getString(),
                panel.x()+px,top+py,panel.width()-2*px,TEXT,scale);
        fitText(graphics,label("transfer_fee",formattedTransferAmount(terms==null?null:terms.fee())).getString(),
                panel.x()+px,top+py+perRow,panel.width()-2*px,ORANGE,scale);
        fitText(graphics,label("transfer_net",formattedTransferAmount(terms==null?null:terms.net())).getString(),
                panel.x()+px,top+py+2*perRow,panel.width()-2*px,GREEN,scale);
    }

    private BigDecimal transferAvailable() {
        if (account == null) return null;
        if (transferAsset == null) return account.free();
        var asset = holding(transferAsset);
        return asset == null ? BigDecimal.ZERO : asset.free();
    }

    private static Area clipPickerRow(Area row, Area viewport) {
        int left = Math.max(row.x(), viewport.x()), top = Math.max(row.y(), viewport.y());
        int right = Math.min(row.right(), viewport.right()), bottom = Math.min(row.bottom(), viewport.bottom());
        return new Area(left, top, Math.max(0, right - left), Math.max(0, bottom - top));
    }

    private static void addPickerTarget(List<PickerTarget> targets, Area row, Area viewport, MarketAsset asset) {
        var visible = clipPickerRow(row, viewport);
        if (visible.width() > 0 && visible.height() > 0) targets.add(new PickerTarget(visible, asset));
    }

    private Area currencyOption(Area area, int index) {
        if(simpleMode()){
            var layout=simpleTransfer(area);
            var list=layout.available();
            return new Area(list.x()+1,list.y()+1+index*16,list.width()-2,16);
        }
        return new Area(area.x() + 13, area.y() + 45 + index * 16, area.width() - 26, 16);
    }

    private void renderCurrencies(GuiGraphicsExtractor graphics, Area area, int mx, int my) {
        var holdings = account == null ? List.<ExchangeWire.Holding>of() : portfolioHoldings();
        int currencyCount = 1 + holdings.size();
        int count = simpleMode()?simplePickerRows():Math.min(5, currencyCount);
        Area first = currencyOption(area, 0);
        graphics.pose().pushMatrix();
        graphics.nextStratum();
        surface(graphics, new Area(first.x() - 1, first.y() - 1, first.width() + 2, count * 16 + 2), CHART);
        var bar = bar(ListPane.CURRENCIES);
        Area list = setupScroll(bar, new Area(first.x(), first.y(), first.width(), count * 16), currencyCount, 16,
                currencyScroll, value -> currencyScroll = value);
        graphics.enableScissor(list.x(), list.y(), list.right(), list.bottom());
        for (int index = 0; index <= count && index + bar.first() < currencyCount; index++) {
            int value = bar.first() + index;
            var asset = value == 0 ? null : holdings.get(value - 1).asset();
            String ticker = asset == null ? "USDT" : asset.name();
            var row = new Area(list.x(), list.y() + index * 16 - bar.displacement(), list.width(), 16);
            addPickerTarget(currencyPickerTargets, row, list, asset);
            if (row.contains(mx, my)) rounded(graphics, row, 4, 0xff282d4d);
            CoinAtlas.draw(graphics, ticker, row.x() + 4, row.y() + 3, 10);
            text(graphics, Component.literal(ticker), row.x() + 20, row.y() + 4, row.width() - 24, TEXT, false);
            BigDecimal available = value == 0 ? account == null ? null : account.free() : holdings.get(value - 1).free();
            var balanceCell = new Area(row.x() + row.width() / 2, row.y(), row.width() / 2, row.height());
            if (value == 0) moneyText(graphics, balanceCell, available, " USDT", MUTED, true);
            else numberText(graphics, balanceCell, 0, available, "", MUTED, true);
        }
        graphics.disableScissor();
        bar.render(graphics, mx, my);
        graphics.pose().popMatrix();
    }

    private void submitPrompt() {
        String value = modalInput == null ? "" : modalInput.getValue().trim();
        if(localSettingInput!=null){
            if(!localSettingInput.test(value)){modalError=label("simple_invalid_setting");return;}
            dismiss();
            refreshWidgets();
            return;
        }
        if (protectionForm && protectingPosition == null) {
            if (!validProtectionInput(value, modalReturn)) { modalError = label("invalid_trigger"); return; }
            if (protectionForStop) { stopText = value; stopReturn = modalReturn; }
            else { takeText = value; takeReturn = modalReturn; }
            dismiss();
            syncProtection();
            return;
        }
        String command;
        if (editingOrder != null) {
            var quantity = amountValue(value);
            var trigger = decimalValue(modalSecond.getValue());
            if (!positive(quantity)) { modalError = label("invalid_quantity"); return; }
            if (!positive(trigger)) { modalError = label("invalid_trigger"); return; }
            command = (editingFuturesOrder ? "futures limit " : "order ") + "edit " + editingOrder.id()
                    + " " + quantity.toPlainString() + " " + trigger.toPlainString();
        } else command = dialog.inputAction().apply(value);
        if (command == null) { modalError = label("invalid_amount"); return; }
        dismiss();
        send(command);
    }

    private void dismiss() {
        localSettingInput=null;
        resetModalInteraction();
        dialog = null;
        modalError = null;
        protectionForm = false;
        protectingPosition = null;
        modalReturn = null;
        editingOrder = null;
        currencyPicker = false;
        modalSlider = null;
        modalInput = modalSecond = null;
        modalCoin = null;
        assetDetails = false;
        detailHolding = null;
        detailPosition = null;
        cashForm = CashForm.NONE;
    }

    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        double x=event.x(), y=event.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(event.button());
        if(navigation.pending())return true;
        if (closing) return true;
        var axis = button == 0 && trading() && chart.hasData() && chartPlot.height() >= 20
                && dialog == null && !welcome && !shownDrawer().contains(x, y) ? ExchangeChart.axisAt(chartPlot, x, y) : null;
        if (axis == null) lastAxisClick = null;
        if (welcome || dialog != null) {
            focusedModalChoice = -1;
            var box = modalBox();
            var choices = dialogChoices();
            if (protectionForm && button == 0) {
                for (int index = 0; index < 5; index++) {
                    if (!protectionQuick(box, index).contains(x, y)) continue;
                    BigDecimal option = option(protectionForStop, index);
                    BigDecimal target = modalTrigger(option);
                    if (target != null) {
                        updateField(modalInput, target.toPlainString());
                        modalReturn = option;
                        playSound();
                    }
                    return true;
                }
            }
            if (button == 0 && visibleLists.contains(bar(ListPane.MODAL)) && bar(ListPane.MODAL).click(x, y)) return true;
            if (modalSlider != null && modalSlider.mouseClicked(event, doubleClick)) {
                modalSlider.setFocused(true);
                return true;
            }
            if (cashForm == CashForm.TRANSFER && button == 0) {
                if (directionBox(box).contains(x, y)) {
                    currencyPicker = !currencyPicker;
                    currencyPickerTargets.clear();
                    return true;
                }
                if (currencyPicker) {
                    var bar = bar(ListPane.CURRENCIES);
                    if (!currencyPickerTargets.isEmpty() && visibleLists.contains(bar) && bar.click(x, y)) return true;
                    for (var target : currencyPickerTargets) {
                        if (!target.area().contains(x, y)) continue;
                        String recipient = modalSecond.getValue();
                        transferAsset = target.asset();
                        createCashFields("", recipient);
                        modalError = null;
                        break;
                    }
                    currencyPicker = false;
                    currencyPickerTargets.clear();
                    return true;
                }
            }
            if (modalInput != null && modalInput.mouseClicked(event, doubleClick)) {
                modalInput.setFocused(true);
                if (modalSecond != null) modalSecond.setFocused(false);
                return true;
            }
            if (modalSecond != null && modalSecond.mouseClicked(event, doubleClick)) {
                modalSecond.setFocused(true);
                modalInput.setFocused(false);
                return true;
            }
            for (int i = 0; i < choices.size(); i++) {
                if (button == 0 && choiceBox(box, i, choices.size()).contains(x, y)) {
                    if (!choiceReady(choices.get(i))) return true;
                    playSound();
                    choices.get(i).action().run();
                    return true;
                }
            }
            return true;
        }
        if (!simpleMode() && trading() && shownDrawer().contains(x, y)) {
            if (button == 0) clickMarketDrawer(event,doubleClick);
            return true;
        }
        if (super.mouseClicked(event, doubleClick)) {
            if (dialog != null) clearBackgroundFocus();
            return true;
        }
        if (button != 0) return false;
        if (simpleCoinInfoHit(x,y)) {
            playSound();
            assetInfo();
            return true;
        }
        for (int i = visibleLists.size() - 1; i >= 0; i--) {
            if (visibleLists.get(i).click(x, y)) return true;
        }
        if (axis != null) {
            clearBackgroundFocus();
            axisDrag = axis;
            axisStart = axis == ExchangeChart.ScaleAxis.PRICE ? y : x;
            axisMoved = false;
            return true;
        }
        if (trading() && chartPlot.contains(x, y)) {
            chartDrag = true;
            chartMoved = false;
            return true;
        }
        if(simpleMode()&&tab==Tab.PORTFOLIO){
            for(var target:portfolioTargets)if(target.area().contains(x,y)){
                playSound();
                target.action().run();
                return true;
            }
            return false;
        }
        if (!simpleMode() && trading() && !fullscreen && lowerBody().contains(x, y) && account != null) {
            if (lower == Lower.POSITIONS && positionBody != null && positionBody.contains(x, y)) {
                for (var target : positionTargets) {
                    if (!target.row().contains(x, y)) continue;
                    var row = position(target.id());
                    if (row == null) return true;
                    selectedPosition = row.id();
                    selectedOrder = null;
                    if (target.close().contains(x, y)) send("futures close " + row.id());
                    else managePosition(row);
                    return true;
                }
            }
            if (lower == Lower.ORDERS && orderBody != null && orderBody.contains(x, y)) {
                for (var target : orderTargets) {
                    if (!target.row().contains(x, y)) continue;
                    if (target.cancel().contains(x, y)) requestCancel(target.order(), futures());
                    else manageOrder(target.order(), futures());
                    return true;
                }
            }
        } else if (tab == Tab.PORTFOLIO && !portfolioStats && portfolioBody().contains(x, y)) {
            if (compactPortfolioLists() && y < portfolioBody().y() + 15) {
                expandedPortfolioLists = !expandedPortfolioLists;
                playSound();
                refreshWidgets();
                return true;
            }
            for (var target : portfolioTargets) {
                if (!target.area().contains(x, y)) continue;
                playSound();
                target.action().run();
                break;
            }
            return true;
        }
        return false;
    }

    private void clickMarketDrawer(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        double x=event.x(),y=event.y();
        if (!drawer || drawerProgress < .9) return;
        if (search != null && search.mouseClicked(event,doubleClick)) {
            setFocused(search);
            search.setFocused(true);
            setDragging(true);
            return;
        }
        if (drawerSort != null && drawerSort.mouseClicked(event,doubleClick)) return;
        var list = bar(ListPane.MARKETS);
        if (visibleLists.contains(list) && list.click(x, y)) return;
        // Quote updates may reorder the next frame, but cannot change the asset that was just drawn.
        for (var target : marketPickerTargets) {
            if (!target.area().contains(x, y)) continue;
            var asset = target.asset();
            if (x < target.area().x() + 15) {
                if (!prefs.favorites.remove(asset)) prefs.favorites.add(asset);
                drawerRows = null;
                preferencesChanged();
            } else {
                prefs.asset = asset;
                changeChart();
            }
            playSound();
            return;
        }
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontalDelta, double delta) {
        if(navigation.pending())return true;
        if (closing || axisDrag != null) return true;
        if (welcome || dialog != null) {
            if (currencyPicker) bar(ListPane.CURRENCIES).wheel(x, y, delta);
            else if (visibleLists.contains(bar(ListPane.MODAL))) bar(ListPane.MODAL).wheel(x, y, delta);
            return true;
        }
        if (!simpleMode() && tab == Tab.PORTFOLIO && !portfolioStats && !expandedPortfolioLists
                && compactPortfolioLists() && portfolioBody().contains(x, y)) {
            expandedPortfolioLists = true;
            refreshWidgets();
            return true;
        }
        if (!simpleMode() && trading() && shownDrawer().contains(x, y)) {
            var list = bar(ListPane.MARKETS);
            if (drawer && drawerProgress >= .9 && visibleLists.contains(list)) list.wheel(x, y, delta);
            return true;
        }
        for (int i = visibleLists.size() - 1; i >= 0; i--) {
            if (visibleLists.get(i).wheel(x, y, delta)) return true;
        }
        if (trading() && chartPlot.contains(x, y)) {
            if (prefs.tradeMarkers && minecraft.hasShiftDown() && chart.scrollMarker(x, y, delta)) return true;
            chart.zoom(delta);
            return true;
        }
        if (!simpleMode() && tab == Tab.PORTFOLIO && !portfolioStats && distributionArea(portfolioGraph()).contains(x, y)) {
            distributionScroll = Math.max(0, Math.min(22, distributionScroll + (delta < 0 ? 1 : -1)));
            return true;
        }
        if (tab == Tab.PORTFOLIO && portfolioStats && content.contains(x, y)) return true;
        if ((!trading() && content.contains(x, y)) || (trading() && !fullscreen && lowerPanel.contains(x, y))) {
            int max = tab == Tab.HISTORY ? history.size() : tab == Tab.PORTFOLIO && account != null
                    ? ownedAssets.size() + account.positions().size()
                    : lower == Lower.POSITIONS && account != null ? account.positions().size()
                    : orders().size();
            bodyScroll = Math.max(0, Math.min(Math.max(0, max - 1), bodyScroll + (delta < 0 ? 1 : -1)));
            return true;
        }
        return super.mouseScrolled(x, y, horizontalDelta, delta);
    }

    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dx, double dy) {
        double x=event.x(), y=event.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(event.button());
        if(navigation.pending())return true;
        if (closing) return true;
        if (dialog != null || welcome) {
            if (button == 0) {
                var modalList = bar(currencyPicker ? ListPane.CURRENCIES : ListPane.MODAL);
                if (visibleLists.contains(modalList) && modalList.drag(y)) return true;
            }
            if (modalSlider != null && modalSlider.isFocused()) return modalSlider.mouseDragged(event, dx, dy);
            if (!currencyPicker && activeModalField() != null) return activeModalField().mouseDragged(event, dx, dy);
            return true;
        }
        if (button == 0) for (ListScroll bar : visibleLists) if (bar.drag(y)) return true;
        if (axisDrag != null && button == 0) {
            double current = axisDrag == ExchangeChart.ScaleAxis.PRICE ? y : x;
            double change = axisMoved ? (axisDrag == ExchangeChart.ScaleAxis.PRICE ? dy : dx) : current - axisStart;
            if (axisMoved || Math.abs(change) >= 2) {
                axisMoved = true;
                if (axisDrag == ExchangeChart.ScaleAxis.PRICE) chart.scalePrice(change);
                else chart.scaleTime(change);
            }
            return true;
        }
        if (chartDrag && button == 0) {
            chartMoved |= dx != 0 || dy != 0;
            chart.pan(dx, ExchangeChart.plotArea(chartPlot).width());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
        double x=event.x(), y=event.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(event.button());
        if(navigation.pending())return true;
        if (closing) return true;
        if (button == 0) scrollBars.values().forEach(ListScroll::release);
        if (modalSlider != null && modalSlider.isFocused()) modalSlider.setFocused(false);
        if (button == 0 && axisDrag != null) {
            finishAxisDrag(x, y);
            return true;
        }
        if (button == 0 && chartDrag) {
            chartDrag = false;
            chart.finishPan();
            if (!chartMoved && dialog == null && !welcome && !shownDrawer().contains(x, y)) chart.clickLine(chartPlot, x, y);
            return true;
        }
        return super.mouseReleased(event);
    }

    private void finishAxisDrag(double x, double y) {
        var axis = axisDrag;
        axisDrag = null;
        if (axisMoved || ExchangeChart.axisAt(chartPlot, x, y) != axis || shownDrawer().contains(x, y)) {
            lastAxisClick = null;
            return;
        }
        long now = System.nanoTime();
        if (lastAxisClick != null && lastAxisClick.axis() == axis && now - lastAxisClick.time() < 350_000_000L
                && Math.abs(lastAxisClick.x() - x) <= 5 && Math.abs(lastAxisClick.y() - y) <= 5) {
            lastAxisClick = null;
            if (axis == ExchangeChart.ScaleAxis.TIME) chart.resetTimeScale();
            else {
                chart.resetPriceScale();
                prefs.autoScale = true;
                preferencesChanged();
            }
        } else lastAxisClick = new AxisClick(axis, now, x, y);
    }

    @Override public boolean charTyped(net.minecraft.client.input.CharacterEvent event) {
        if(navigation.pending())return true;
        if (closing) return true;
        if (currencyPicker) return true;
        if (welcome || dialog != null) {
            var field = activeModalField();
            return field != null && field.charTyped(event);
        }
        return super.charTyped(event);
    }

    @Override public boolean preeditUpdated(net.minecraft.client.input.PreeditEvent event) {
        if(navigation.pending() || closing || currencyPicker)return true;
        if(welcome || dialog!=null){
            var field=activeModalField();
            return field!=null && field.preeditUpdated(event);
        }
        return super.preeditUpdated(event);
    }

    private boolean keyPressedModalChoice(int key, int modifiers) {
        var choices = dialogChoices();
        int count = choices.size();
        if (count == 0) return false;
        if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER || key == InputConstants.KEY_SPACE) {
            if (focusedModalChoice < 0 || focusedModalChoice >= count) return false;
            if (!choiceReady(choices.get(focusedModalChoice))) return true;
            playSound();
            choices.get(focusedModalChoice).action().run();
            return true;
        }

        int index = focusedModalChoice >= count ? -1 : focusedModalChoice;
        int columns = choiceColumns(modalBox(), count);
        boolean reverse = (modifiers & InputConstants.MOD_SHIFT) != 0;
        focusedModalChoice = switch (key) {
            case InputConstants.KEY_TAB -> index < 0 ? (reverse ? count - 1 : 0)
                    : Math.floorMod(index + (reverse ? -1 : 1), count);
            case InputConstants.KEY_LEFT -> Math.max(0, index - 1);
            case InputConstants.KEY_RIGHT -> Math.min(count - 1, index + 1);
            case InputConstants.KEY_UP -> index < 0 ? 0 : (index >= columns ? index - columns : index);
            case InputConstants.KEY_DOWN -> index < 0 ? 0
                    : (index / columns < (count - 1) / columns ? Math.min(count - 1, index + columns) : index);
            default -> index;
        };
        return key == InputConstants.KEY_TAB || key == InputConstants.KEY_LEFT || key == InputConstants.KEY_RIGHT
                || key == InputConstants.KEY_UP || key == InputConstants.KEY_DOWN;
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        int key=event.key(), modifiers=event.modifiers();
        if(navigation.pending())return true;
        if (key == InputConstants.KEY_ESCAPE) {
            if(currencyPicker)currencyPicker=false;
            else if(!exchangeMenu.fromLaptop()&&!closing&&!welcome&&dialog==null&&simpleMode()&&(trading()||simplePicker!=0))simpleBack();
            else onClose();
            return true;
        }
        if (closing) return true;
        if (currencyPicker) {
            if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) currencyPicker = false;
            return true;
        }
        if (welcome || dialog != null) {
            if ((key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) && (welcome || modalInput != null)) {
                if (welcome) acknowledgeWelcome();
                else if (cashForm != CashForm.NONE) submitCash();
                else submitPrompt();
                return true;
            }
            if (!welcome && modalInput == null && keyPressedModalChoice(key, modifiers)) return true;
            if (key == InputConstants.KEY_TAB && modalSecond != null) {
                boolean primary = modalInput.isFocused();
                modalInput.setFocused(!primary);
                modalSecond.setFocused(primary);
                return true;
            }
            var field = activeModalField();
            return field != null && field.keyPressed(event);
        }
        return super.keyPressed(event);
    }

    @Override public void onClose() {
        if (closing||navigation.pending()) return;
        if (welcome) {
            acknowledgeWelcome();
            return;
        } else if (dialog != null) {
            dismiss();
            return;
        } else if (!exchangeMenu.fromLaptop() && drawer) {
            drawer = false;
            refreshWidgets();
            return;
        } else if (!exchangeMenu.fromLaptop() && fullscreen) {
            fullscreen = false;
            layout();
            refreshWidgets();
            return;
        }
        beginClose();
    }

    private void beginClose() {
        navigation.cancel();
        if (closing) return;
        returnToLaptop = exchangeMenu.fromLaptop();
        resetModalInteraction();
        closing = true;
        finishClose();
    }

    @Override public void removed() {
        navigation.cancel();
        rememberView();
        prefs.save();
        super.removed();
    }

    @Override public boolean isPauseScreen() { return false; }

    private void playSound() {
        if (prefs.interfaceSounds && prefs.soundVolume > 0) {
            minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                    SoundEvents.UI_BUTTON_CLICK.value(), 1.0F, prefs.soundVolume / 100F));
        }
    }

    private AbstractButton button(Area area, Component label, String tooltip, boolean active, int accent, Runnable callback) {
        return button(area, label, tooltip, active, accent, callback, () -> true);
    }

    private AbstractButton button(Area area, Component label, String tooltip, boolean selected, int accent, Runnable callback,
                        java.util.function.BooleanSupplier enabled) {
        return button(area, label, tooltip, selected, accent, callback, enabled, () -> selected);
    }

    private AbstractButton button(Area area, Component label, String tooltip, boolean selected, int accent, Runnable callback,
                        java.util.function.BooleanSupplier enabled, java.util.function.BooleanSupplier selection) {
        return button(area, label, tooltip, accent, callback, enabled, selection);
    }

    private AbstractButton button(Area area, Component label, String tooltip, int accent, Runnable callback,
                                  java.util.function.BooleanSupplier enabled, java.util.function.BooleanSupplier selection) {
        return button(area, label, tooltip, accent, callback, enabled, selection, false);
    }

    private void addHeaderClose(Area area) {
        var widget = new AbstractButton(area.x(), area.y(), area.width(), area.height(), label("close")) {
            private final EconomyStyle.Motion motion = new EconomyStyle.Motion();

            @Override public void onPress(net.minecraft.client.input.InputWithModifiers input) {
                if(navigation.request("header_close",ExchangeScreen.this::navigationAvailable,ExchangeScreen.this::beginClose))motion.press();
            }

            @Override protected void extractContents(GuiGraphicsExtractor graphics, int x, int y, float partial) {
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(graphics,"widget",getX(),getY(),getWidth(),getHeight())) {
                boolean available = dialog == null && !welcome && !closing;
                motion.update(available && isHoveredOrFocused());
                float depression = available ? (navigation.pressed("header_close")?1F:motion.depression()) : 0F;
                EconomyStyle.headerClose(graphics, area.x(), area.y(), area.width(), area.height(),
                        true, motion.hover(), depression);
            
        }}

            @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
            @Override public void playDownSound(net.minecraft.client.sounds.SoundManager sounds) { ExchangeScreen.this.playSound(); }
        };
        widget.setTooltip(Tooltip.create(label("close")));
        addRenderableWidget(widget);
    }

    private void tradeSideButton(Area area, Component label, boolean selected, boolean positive, Runnable callback) {
        button(area, label, null, positive ? GREEN : RED, callback, () -> true, () -> selected, true);
    }

    private AbstractButton button(Area area, Component label, String tooltip, int accent, Runnable callback,
                                  java.util.function.BooleanSupplier enabled, java.util.function.BooleanSupplier selection,
                                  boolean tradeSide) {
        return button(area, label, tooltip, accent, callback, enabled, selection, tradeSide, null);
    }

    private AbstractButton button(Area area, Component label, String tooltip, int accent, Runnable callback,
                                  java.util.function.BooleanSupplier enabled, java.util.function.BooleanSupplier selection,
                                  boolean tradeSide, EconomyStyle.Motion persistentMotion) {
        var widget = new AbstractButton(area.x(), area.y(), area.width(), area.height(), label) {
            private EconomyStyle.Motion motion() {
                return persistentMotion != null ? persistentMotion : buttonMotion.computeIfAbsent(area, ignored -> new EconomyStyle.Motion());
            }

            @Override public void onPress(net.minecraft.client.input.InputWithModifiers input) {
                if (!enabled.getAsBoolean()) return;
                motion().press();
                callback.run();
            }

            @Override protected void extractContents(GuiGraphicsExtractor graphics, int x, int y, float partial) {
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.widget(graphics,getX(),getY(),getWidth(),getHeight(),tooltip!=null&&(tooltip.equals("chart_type")||tooltip.equals("volume_bars")||tooltip.equals("auto_scale")||tooltip.equals("reset_view")||tooltip.equals("fullscreen")))) {
                active = enabled.getAsBoolean();
                boolean dimmed = dialog != null || welcome;
                var motion = motion();
                motion.update(active && !dimmed && isHoveredOrFocused());
                boolean selected = active && selection.getAsBoolean();
                float depression = active && !dimmed ? (navigation.pending()&&navigation.pressed(navigationKeys.get(area))?1F:motion.depression()) : 0f;
                int color;
                if (tradeSide) {
                    color = paintTradeSide(graphics, area, accent == GREEN, selected, active, motion.hover(), depression);
                } else if (persistentMotion != null) {
                    // Only the header tabs carry persistent motion; their chrome is unchanged.
                    color = GamblingTheme.economyButton(graphics,area.x(),area.y(),area.width(),area.height(),
                            active,selected,motion.hover(),depression,buttonAccent(accent));
                } else {
                    color = GamblingTheme.economyPanelButton(graphics,area.x(),area.y(),area.width(),area.height(),
                            active,selected,motion.hover(),depression,buttonAccent(accent));
                }
                drawButtonLabel(graphics, area, getMessage(), color, selected, depression);
            
        }}
            @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
            @Override public void playDownSound(net.minecraft.client.sounds.SoundManager sounds) { ExchangeScreen.this.playSound(); }
        };
        if (tooltip != null) widget.setTooltip(Tooltip.create(label(tooltip)));
        return addRenderableWidget(widget);
    }

    private void renderSettingsTrack(GuiGraphicsExtractor graphics, Area area, int thumb, Component caption, boolean pointed) {
        boolean compact = area.height() < 15;
        int trackHeight = compact ? 2 : 4, radius = compact ? 2 : 4;
        int centerY = area.bottom() - (compact ? 3 : 5);
        int trackY = centerY - trackHeight / 2;
        int left = area.x() + 3;
        rounded(graphics, new Area(left, trackY, area.width() - 6, trackHeight), trackHeight / 2, LINE);
        rounded(graphics, new Area(left, trackY, thumb - left + trackHeight / 2, trackHeight), trackHeight / 2, VIOLET);
        if (pointed && !compact) rounded(graphics,
                new Area(thumb - 5, centerY - 5, 10, 10), 5, tint(VIOLET, 61));
        rounded(graphics, new Area(thumb - radius, centerY - radius, radius * 2, radius * 2), radius, TEXT);
        rounded(graphics, new Area(thumb - radius + 1, centerY - radius + 1, radius * 2 - 2, radius * 2 - 2), radius - 1, VIOLET);
        int labelRoom = Math.max(1, centerY - radius - area.y() - 1);
        int maxWidth = area.width() - 10;
        if (maxWidth <= 0) return;
        float scale = Math.min(1F, Math.min(labelRoom / 9F,
                maxWidth / (float) Math.max(1, textWidth(caption.getString(), false))));
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(area.x() + 6, area.y());
            graphics.pose().scale(scale, scale);
            text(graphics, caption, 0, 0, (int) Math.ceil(maxWidth / scale), TEXT, false);
        } finally {
            graphics.pose().popMatrix();
        }
    }

    private void slider(Area area, java.util.function.Supplier<String> valueText, double value, DoubleConsumer update) {
        addRenderableWidget(makeSlider(area, valueText, value, update, true));
    }

    private AbstractSliderButton makeSlider(Area area, java.util.function.Supplier<String> valueText, double value, DoubleConsumer update) {
        return makeSlider(area, valueText, value, update, false);
    }

    private AbstractSliderButton makeSlider(Area area, java.util.function.Supplier<String> valueText, double value,
                                            DoubleConsumer update, boolean settingsTrack) {
        return new AbstractSliderButton(area.x(), area.y(), area.width(), area.height(),
                Component.literal(valueText.get()), value) {
            @Override protected void updateMessage() { setMessage(Component.literal(valueText.get())); }
            @Override protected void applyValue() { update.accept(this.value); preferencesChanged(); }
            @Override public void extractWidgetRenderState(GuiGraphicsExtractor graphics, int x, int y, float partial) {
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(graphics,"widget",getX(),getY(),getWidth(),getHeight())) {
                int thumb = area.x() + 5 + (int) ((area.width() - 10) * this.value);
                if (settingsTrack) {
                    renderSettingsTrack(graphics, area, thumb, getMessage(), isHoveredOrFocused());
                    return;
                }
                int trackY = area.bottom() - 5;
                rounded(graphics, new Area(area.x() + 3, trackY, area.width() - 6, 4), 2, LINE);
                rounded(graphics, new Area(area.x() + 3, trackY, thumb - area.x() - 1, 4), 2, VIOLET);
                if (isHoveredOrFocused()) rounded(graphics, new Area(thumb - 6, trackY - 4, 12, 12), 6, tint(VIOLET, 61));
                rounded(graphics, new Area(thumb - 4, trackY - 2, 8, 8), 4, TEXT);
                rounded(graphics, new Area(thumb - 3, trackY - 1, 6, 6), 3, VIOLET);
                text(graphics, getMessage(), area.x() + 6, area.y(), area.width() - 10, TEXT, false);
            
        }}
        };
    }

    private void paintButton(GuiGraphicsExtractor graphics, Area area, Component label, boolean selected, int accent,
                             boolean hover, boolean pressed) {
        drawnDirectButtons.add(area);
        double progress = animate(directButtonHover.getOrDefault(area, 0.0), hover);
        directButtonHover.put(area, progress);
        paintButton(graphics, area, label, selected, accent, progress, pressed, true);
    }

    private void paintButton(GuiGraphicsExtractor graphics, Area area, Component label, boolean selected, int accent,
                             double hover, boolean pressed, boolean enabled) {
        int color = GamblingTheme.economyPanelButton(graphics,area.x(),area.y(),area.width(),area.height(),
                enabled,selected,(float) EconomyStyle.ease(hover),pressed ? 1f : 0f,buttonAccent(accent));
        drawButtonLabel(graphics, area, label, color, selected, pressed ? 1 : 0);
    }

    private static int paintTradeSide(GuiGraphicsExtractor graphics, Area area, boolean positive, boolean selected,
                                      boolean enabled, float hover, float depression) {
        if (area.width() <= 0 || area.height() <= 0) return 0xffffffff;
        var colors = TradeActionColors.of(positive, selected, enabled);
        int face = enabled ? EconomyStyle.mix(colors.face(), colors.hoverFace(), hover * .6f) : colors.face();
        int depth = EconomyStyle.buttonDepth(area.width(), area.height());
        int shift = Math.round(depression * Math.max(0, depth - 1));
        EconomyStyle.panel(graphics, area.x(), area.y(), area.width(), area.height(), colors.shadow(), colors.shadow());
        EconomyStyle.panel(graphics, area.x(), area.y() + shift, area.width(), area.height() - depth, face, colors.edge());
        return colors.ink();
    }

    private static int buttonAccent(int accent) {
        return accent == GREEN || accent == RED || accent == ORANGE ? themed(accent) : 0;
    }

    private void drawButtonLabel(GuiGraphicsExtractor graphics, Area area, Component label, int color, boolean selected, float depression) {
        int depth = EconomyStyle.buttonDepth(area.width(), area.height());
        centerScaled(graphics, label.getString(), area.x() + area.width() / 2,
                area.y() + (area.height() - depth - 9) / 2 + Math.round(depression * Math.max(0, depth - 1)),
                area.width() - 6, area.height() >= 30 ? 1.17F : 1F, color, selected);
    }
}
