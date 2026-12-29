package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.client.OwnedPanelWidgets;

import com.sss.cryptoeconomy.DiagnosticProbe;

import com.sss.cryptoeconomy.LaptopOrigin;
import com.sss.cryptoeconomy.ShopMaterialPrice;
import com.sss.cryptoeconomy.client.EconomyEditBox;
import com.sss.cryptoeconomy.client.EconomyStyle;
import com.sss.cryptoexchange.economy.RealtyAccess;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;

import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.EmptyBlockGetter;

/** The local file catalogue never sends a purchase request or changes the world. */
public final class RealtyCatalogScreen extends Screen implements OwnedPanelWidgets.Owner {
    private final OwnedPanelWidgets ownedPanelWidgets=new OwnedPanelWidgets();
    @Override public OwnedPanelWidgets ownedPanelWidgets(){return ownedPanelWidgets;}

    private final com.sss.cryptoeconomy.client.MenuNavigationPress menuNavigation = new com.sss.cryptoeconomy.client.MenuNavigationPress(
            () -> minecraft != null && minecraft.gui.screen() == this && !com.sss.cryptoeconomy.client.UiEditBridge.previewing(this),()->com.sss.cryptoeconomy.client.GuiInput.held(0));
    private static final String SCHEMATICS = "schematics/crypto_economy";
    private static final int MAX_FILES = 512;
    private static final long PRICE_DWELL_MS = 140, FILE_RECHECK_MS = 1250;
    private static final ThreadPoolExecutor SCHEMATIC_IO = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(4), task -> {
                var thread = new Thread(task, "crypto-economy-schematic-io");
                thread.setDaemon(true);
                return thread;
            });

    private static <T> CompletableFuture<T> loadSchematic(Supplier<T> read) {
        try {
            return CompletableFuture.supplyAsync(read, SCHEMATIC_IO);
        } catch (RejectedExecutionException busy) {
            return CompletableFuture.failedFuture(busy); // UI retries without queuing an unbounded stale backlog
        }
    }
    private static final int ACCENT = 0xff4cbaa8;
    private static final int INSET = RealtyBrowserLayout.INSET;
    private static final int CARD_PRICE_BATCH = 3, CARD_MATERIAL_LIMIT = 1024;
    private static final int GRID_PAD=com.sss.cryptoeconomy.LaptopLayoutGrid.GAP, CARD_GAP=com.sss.cryptoeconomy.LaptopLayoutGrid.GAP,
            SCROLLBAR_WIDTH=RealtyScrollbar.WIDTH,SCROLLBAR_GAP=2;
    private final Screen back;
    private List<Entry> entries = List.of();
    private List<Entry> filtered = List.of();
    private final List<Card> cards = new ArrayList<>();
    private final IdentityHashMap<Button, Component> controlTips = new IdentityHashMap<>();
    private boolean started, listing, selecting, russian, limited;
    private String filter = "";
    private Component status = Component.empty();
    private int x, y, w, h, gridTop, gridHeight, columns, cardHeight;
    private RealtyBrowserLayout layout;
    private double scrollPixels, scrollbarGrab;
    private Button headerCloseButton;
    private final com.sss.cryptoeconomy.SmoothScrollPosition cardMotion=new com.sss.cryptoeconomy.SmoothScrollPosition();
    private double scrollTarget;
    private int firstVisible = -1, lastVisible = -1;
    private boolean draggingScroll, inspecting;
    private int inspectRetryTicks, limitPollTicks;
    private RealtyLimits catalogueLimits = RealtyLimits.DEFAULT;
    private volatile long viewportVersion;
    private long indexVersion, selectionVersion;
    private EconomyEditBox search;
    private HoverEstimate hoverEstimate;
    private boolean estimating; // separate hover file revalidation
    private boolean pricingCards;
    private long nextCardPriceAt;
    private final RealtyHeader header=new RealtyHeader();
    RealtyHeader header(){return header;}

    private record CardPriceRequest(Entry entry, Summary summary) {}
    private record CardPrice(long revision, Summary summary, RealtyCardPrice value) {}

    private static final class HoverEstimate {
        final Entry entry;
        final MinecraftServer server;
        final ClientLevel level;
        final LocalPlayer player;
        final long readyAt;
        long nextProbeAt, revision = -1;
        Summary priced;
        RealtyTooltip.CatalogueEstimate line;

        HoverEstimate(Entry entry, MinecraftServer server, ClientLevel level, LocalPlayer player, long readyAt) {
            this.entry = entry; this.server = server; this.level = level; this.player = player; this.readyAt = readyAt;
        }

        boolean matches(Minecraft client, Entry entry) {
            return this.entry == entry && client.getSingleplayerServer() == server
                    && client.level == level && client.player == player;
        }
    }


    public RealtyCatalogScreen() { this(null); }

    public RealtyCatalogScreen(Screen back) {
        super(Component.translatable("crypto_economy.achievement.category.realty"));
        this.back = back;
    }

    @Override public Component getTitle() {
        return words("Недвижимость", "Realty");
    }

    @Override protected void init() {
        ownedPanelWidgets.begin(children());
        try{
            menuNavigation.cancel();
            if(catalogCenter==null&&minecraft!=null&&minecraft.player!=null)catalogCenter=minecraft.player.position();
            russian = minecraft.getLanguageManager().getSelected().startsWith("ru");
            refreshImportPolicy();
            cards.clear();
            controlTips.clear();
            search = null;headerCloseButton=null;
            draggingScroll = false;
            layout = RealtyBrowserLayout.fit(width, height);
            x = layout.x(); y = layout.y(); w = layout.width(); h = layout.height();
            if (w < 148 || h < 128) return;
            int end = x + w - INSET;
            Component closeTip = words("Назад", "Back");
            var close = new Button(x + w - EconomyStyle.HEADER_RIGHT - EconomyStyle.HEADER_CLOSE_WIDTH,
                    y + EconomyStyle.HEADER_TOP, EconomyStyle.HEADER_CLOSE_WIDTH, EconomyStyle.HEADER_HEIGHT,
                    closeTip, button -> queueClose(), text -> text.get()) {
                private final EconomyStyle.Motion motion = new EconomyStyle.Motion();
                @Override public void onPress(net.minecraft.client.input.InputWithModifiers ceInput){
                if(ceInput instanceof net.minecraft.client.input.MouseButtonEvent){motion.press();super.onPress(ceInput);}else menuNavigation.closeNow("close",RealtyCatalogScreen.this::returnHome);
            }
                @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float partial) {
            try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"widget",getX(),getY(),getWidth(),getHeight())) {
                    motion.update(active && isHoveredOrFocused());
                    EconomyStyle.headerClose(g, getX(), getY(), getWidth(), getHeight(), active, motion.hover(), menuNavigation.closeDepression("close",motion.depression()));
            
            }}
            };
            controlTips.put(close, closeTip);
            headerCloseButton=addRenderableWidget(close);
            int searchY = y + 31, controlH = 18;
            int reloadW = Math.min(82, Math.max(46, font.width(words("Обновить", "Refresh")) + 13));
            int folderW = Math.min(70, Math.max(38, font.width(words("Папка", "Folder")) + 13));
            int folderX=end-reloadW-com.sss.cryptoeconomy.LaptopLayoutGrid.GAP-folderW;
            int searchW=folderX-com.sss.cryptoeconomy.LaptopLayoutGrid.GAP-x-INSET;
            if (searchW >= 34) {
                search = new EconomyEditBox(font, x + INSET, searchY, searchW, controlH, words("Поиск по файлам", "Search files"));
                search.setMaxLength(120);
                search.setHint(words("Поиск по файлам", "Search files"));
                search.setValue(filter);
                search.setResponder(value -> { filter = value; resetCardMotion(); draggingScroll = false; rebuildCards(); });
                addRenderableWidget(search);
            }
            control(folderX, searchY, folderW, controlH, words("Папка", "Folder"),
                    words("Открыть папку схем", "Open the schematic folder"), this::openFolder);
            control(end - reloadW, searchY, reloadW, controlH, words("Обновить", "Refresh"),
                    words("Найти добавленные файлы", "Find newly added files"), this::reload);

            control(layout.footerX(), layout.footerY(), RealtyBrowserLayout.FOOTER_BUTTON_WIDTH, RealtyBrowserLayout.FOOTER_BUTTON_HEIGHT, words("Мои постройки", "My builds"),
                    words("История строительства", "Build history"), () -> minecraft.gui.setScreen(new RealtyOrdersScreen(this)),"orders");
            gridTop = layout.bodyTop();
            gridHeight = layout.bodyBottom() - gridTop;
            columns = w >= 410 ? 3 : w >= 206 ? 2 : 1;
            // Height is based on the full grid, so reserving a rail never shifts the scroll threshold.
            cardHeight = cardHeight(viewportHeight(),cardGrid(false).columnWidth(0));
            rebuildCards();
            if (!started) reload();
        }finally{
            ownedPanelWidgets.finish(children(),w<148||h<128?null:new OwnedPanelWidgets.Bounds(x,y,w,h));
        }
    }

    // Background is submitted explicitly before foreground. Never request a second blur.
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float partial) {}

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        sampleCardMotion();
        extractBlurredBackground(g);
        EconomyStyle.worldBackdrop(g, width, height);
        if (w < 148 || h < 128) {
            hoverEstimate = null;
            com.sss.cryptoeconomy.client.UiEditBridge.drawCenteredString(g,font, words("Уменьши масштаб интерфейса", "Reduce GUI scale"), width / 2, height / 2, 0xffeeeeee);
            return;
        }
        var palette = EconomyStyle.theme();
        EconomyStyle.window(g, x, y, w, h);
        var balanceHint=header.draw(g,font,getTitle().getString(),x,y,w,mx,my,minecraft);
        EconomyStyle.panel(g, x + INSET, gridTop, w - 2 * INSET, gridHeight, palette.inset(), palette.border());
        if (!cards.isEmpty()) {
            g.enableScissor(gridLeft(), viewportTop(), viewportRight(), viewportTop() + viewportHeight());
            try {
                boolean pointed = insideCards(mx, my) && !draggingScroll;
                for (var card : cards) card.extractRenderState(g, pointed ? mx : -1, pointed ? my : -1, partial);
            } finally {
                g.disableScissor();
            }
            drawScrollbar(g, palette, mx, my);
        }
        if (cards.isEmpty()) {
            String title = listing ? word("Сканирую папку схем…", "Scanning for schematics…")
                    : entries.isEmpty() ? word("Здесь будут твои постройки", "Your buildings will appear here")
                    : word("Ничего не найдено", "No matches");
            String detail = listing ? "" : entries.isEmpty()
                    ? estimateText("supported_files").getString()
                    : word("Попробуй другое название", "Try a different name");

            int labelHeight = font.lineHeight, lineGap = 2;
            boolean showDetail = !detail.isEmpty() && gridHeight >= 2 * labelHeight + lineGap + 4;
            int blockHeight = showDetail ? 2 * labelHeight + lineGap : labelHeight;
            int textY = gridTop + (gridHeight - blockHeight) / 2;
            drawClipped(g, title, x + w / 2, textY, w - 30, palette.text(), true);
            if (showDetail)
                drawClipped(g, detail, x + w / 2, textY + labelHeight + lineGap, w - 32, palette.muted(), true);
        }

        String footer = !status.getString().isBlank() ? status.getString()
                : selecting ? word("Загружаю схему…", "Loading schematic…")
                : listing ? word("Поиск файлов…", "Finding files…")
                : filtered.size()
                        + (limited ? "+" : "") + " " + word("схем", "schematics");
        drawClipped(g, footer, layout.centerX(), layout.counterY(), w - 28, palette.muted(), true);
        super.extractRenderState(g, mx, my, partial);
        if(balanceHint.isEmpty())drawCatalogTooltip(g, mx, my);
        else RealtyTooltip.draw(g,font,balanceHint,mx,my,width,height);
        menuNavigation.rendered();
    }

    private void drawCatalogTooltip(GuiGraphicsExtractor g, int mx, int my) {
        if (draggingScroll) { hoverEstimate = null; return; }
        if (insideCards(mx, my)) for (var card : cards) {
            if (mx >= card.getX() && mx < card.getX() + card.getWidth()
                    && my >= card.getY() && my < card.getY() + card.getHeight()) {
                drawCardTooltip(g, card, mx, my);
                return;
            }
        }
        for (var widget : children()) {
            if (widget instanceof Button button && controlTips.containsKey(button) && button.isMouseOver(mx, my)) {
                hoverEstimate = null;
                RealtyTooltip.draw(g, font, List.of(controlTips.get(button)), mx, my, width, height);
                return;
            }
        }
        if (minecraft.getLastInputType().isKeyboard() && getFocused() instanceof Card card && card.isFocused()) {
            int anchorY = Math.max(viewportTop(), Math.min(viewportTop() + viewportHeight(), card.getY() + card.getHeight() / 2));
            drawCardTooltip(g, card, card.getX() + card.getWidth() / 2, anchorY);
            return;
        }
        hoverEstimate = null;
        if (minecraft.getLastInputType().isKeyboard() && getFocused() instanceof Button button
                && button.isFocused() && controlTips.containsKey(button)) {
            RealtyTooltip.draw(g, font, List.of(controlTips.get(button)),
                    button.getX() + button.getWidth() / 2, button.getY(), width, height);
        }
    }

    private void drawCardTooltip(GuiGraphicsExtractor g, Card card, int x, int y) {
        var line = updateHoverEstimate(card.entry);
        if (card.entry.error != null) {
            RealtyTooltip.draw(g, font, card.hint, x, y, width, height);
            return;
        }
        var meta = card.entry.summary == null
                ? estimateText("format_only",card.entry.format.extension())
                : estimateText("format_dimensions",card.entry.format.extension(),card.entry.summary.dimensions());
        var preview = estimateText(card.entry.summary == null ? "open_schematic" : "quote_preview");
        var priced=cardPrice(card.entry);
        if(priced!=null&&(line==null||!line.hasAmount()))
            line=describeEstimate(new RealtyQuote.MaterialEstimate(priced.materials(),priced.complete()));
        var author=card.entry.summary==null?null:RealtyTooltip.catalogueAuthor(card.entry.summary.author());
        RealtyTooltip.drawCatalogue(g,font,card.hint.get(0),card.hint.get(1),meta,author,preview,line,priced,
                priceInk(priced,EconomyStyle.theme()),x,y,width,height);
    }

    private static Component estimateText(String state, Object... args) {
        return Component.translatable("crypto_economy.realty.catalog_materials_" + state, args);
    }

    private static RealtyTooltip.CatalogueEstimate estimateStatus(String state) {
        return new RealtyTooltip.CatalogueEstimate(estimateText(state), null, false);
    }

    private RealtyTooltip.CatalogueEstimate updateHoverEstimate(Entry entry) {
        if (listing || entry.error != null) { hoverEstimate = null; return null; }
        var server = minecraft.getSingleplayerServer();
        if(RealtyRemoteClient.multiplayer()){
            if(entry.cardPrice==null)return estimateStatus("loading");
            var bill=entry.cardPrice.value();if(bill==null)return estimateStatus("unavailable");return describeEstimate(new RealtyQuote.MaterialEstimate(bill.materials(),bill.complete()));
        }
        if (server == null || minecraft.level == null || minecraft.player == null) {
            hoverEstimate = null;
            return estimateStatus("unavailable");
        }
        long now = Util.getMillis();
        if (hoverEstimate == null || !hoverEstimate.matches(minecraft, entry))
            hoverEstimate = new HoverEstimate(entry, server, minecraft.level, minecraft.player, now + PRICE_DWELL_MS);
        var hover = hoverEstimate;
        long revision = ShopMaterialPrice.revision();
        if (hover.revision != revision) {
            hover.revision = revision;
            hover.line = null;
            hover.priced = null;
            hover.nextProbeAt = 0;
        }
        if (!estimating && !selecting && entry.summary != null && now >= hover.readyAt && now >= hover.nextProbeAt)
            probeEstimate(hover, revision);
        return hover.line == null ? estimateStatus("loading") : hover.line;
    }

    private boolean stillInterested(HoverEstimate hover, long revision) {
        return hoverEstimate == hover && minecraft.gui.screen() == this && !listing && hover.matches(minecraft, hover.entry)
                && ShopMaterialPrice.revision() == revision;
    }

    private void finishEstimate(HoverEstimate hover, long revision, Summary summary, RealtyTooltip.CatalogueEstimate line) {
        estimating = false;
        if (!stillInterested(hover, revision)) return;
        hover.priced = summary;
        hover.line = line;
        hover.nextProbeAt = Util.getMillis() + FILE_RECHECK_MS;
    }

    private void probeEstimate(HoverEstimate hover, long revision) {
        estimating = true;
        var cached = hover.entry.summary;
        var limits = catalogueLimits;
        Minecraft client = minecraft;
        loadSchematic(() -> {
            try { return Summary.read(hover.entry.path, cached, limits); }
            catch (IOException | RuntimeException e) { throw new IllegalStateException(e); }
        }).whenComplete((summary, fileError) -> client.execute(() -> {
            if (!stillInterested(hover, revision)) { estimating = false; return; }
            if (summary == null || fileError != null) {
                var limit = LitematicReader.reportedLimit(fileError);
                String problem = SchemeImports.visibleProblem(fileError);
                if (limit != null || problem != null) {
                    DiagnosticProbe.reject("realty","preview_import",SchemeImports.diagnosticReason(fileError,"invalid_or_unreadable_schematic"));
                    hover.entry.error = "import";
                    hover.entry.sizeLimit = limit;
                    hover.entry.importProblem = problem;
                    updateCardDescription(hover.entry);
                    estimating = false;
                    hoverEstimate = null;
                } else {
                    if(!(fileError instanceof java.util.concurrent.RejectedExecutionException)
                            && !(fileError!=null&&fileError.getCause() instanceof java.util.concurrent.RejectedExecutionException)){
                        hover.entry.summary=null;
                        hover.entry.cardPrice=null;
                        updateCardDescription(hover.entry);
                        inspectRetryTicks=Math.max(15,inspectRetryTicks);
                    }
                    finishEstimate(hover, revision, null, estimateStatus("unavailable"));
                }
                return;
            }
            if (summary != cached) {
                hover.entry.summary = summary;
                updateCardDescription(hover.entry);
            }
            if (hover.priced == summary && hover.line != null) {
                finishEstimate(hover, revision, summary, hover.line);
                return; // same file and prices: only a cheap background metadata check
            }
            hover.line = null;
            var materials = summary.materials();
            if (materials == null) {
                finishEstimate(hover, revision, summary, estimateStatus("unavailable"));
                return;
            }
            var owner = hover.player.getUUID();
            var dimension = hover.level.dimension();
            hover.server.submit(() -> {
                var player = hover.server.getPlayerList().getPlayer(owner);
                if (ShopMaterialPrice.revision() != revision || !RealtyAccess.supported(player)
                        || !player.level().dimension().equals(dimension)) return null;
                return estimateCardMaterials(materials,ShopMaterialPrice.realtyBatch(hover.server));
            }).whenComplete((value, priceError) -> client.execute(() -> {
                if (priceError != null || value == null)
                    finishEstimate(hover, revision, null, estimateStatus("unavailable"));
                else {
                    if(stillInterested(hover,revision)&&hover.entry.summary==summary)
                        hover.entry.cardPrice=new CardPrice(revision,summary,makeCardPrice(summary,value));
                    finishEstimate(hover,revision,summary,describeEstimate(value));
                }
            }));
        }));
    }

    private static RealtyCardPrice makeCardPrice(Summary summary,RealtyQuote.MaterialEstimate estimate) {
        return summary.blocks()==0?null
                :RealtyCardPrice.normal(estimate.knownCents(),estimate.complete(),summary.blocks(),com.sss.cryptoeconomy.AchievementClientState.hasNetherite(com.sss.cryptoeconomy.achievement.AchievementRules.Category.REALTY));
    }

    private RealtyCardPrice cardPrice(Entry entry) {
        var current=entry.cardPrice;
        return current!=null&&current.revision()==ShopMaterialPrice.revision()&&current.summary()==entry.summary
                ?current.value():null;
    }

    private static RealtyQuote.MaterialEstimate estimateCardMaterials(RealtyQuote.MaterialBill bill,
            java.util.function.BiFunction<net.minecraft.world.item.Item,Integer,java.math.BigInteger> price){
        if(bill==null||bill.items().size()+bill.special().size()+(bill.lavaCells()>0?1:0)>CARD_MATERIAL_LIMIT)
            return new RealtyQuote.MaterialEstimate(java.math.BigInteger.ZERO,false);
        return bill.estimate(price);
    }

    private int priceInk(RealtyCardPrice price, EconomyStyle.Palette palette) {
        if (price == null) return palette.muted();
        return switch (price.tone(header.available(minecraft))) {
            case NEUTRAL -> palette.muted();
            case ESTIMATE -> palette.light() ? 0xff984200 : 0xffffb35a;
            case SHORTFALL -> palette.negative();
            case AFFORDABLE -> palette.positive();
        };
    }

    private void priceVisibleCards() {
        if(pricingCards||listing||selecting||minecraft.gui.screen()!=this||Util.getMillis()<nextCardPriceAt)return;
        var client=minecraft;
        var server=client.getSingleplayerServer();
        var level=client.level;
        var player=client.player;
        if((server==null&&!RealtyRemoteClient.multiplayer())||level==null||player==null)return;
        long revision=ShopMaterialPrice.revision();
        var requests=cards.stream().map(card->card.entry)
                .filter(entry->entry.summary!=null&&entry.error==null&&
                        (entry.cardPrice==null||entry.cardPrice.revision()!=revision||entry.cardPrice.summary()!=entry.summary))
                .limit(CARD_PRICE_BATCH).map(entry->new CardPriceRequest(entry,entry.summary)).toList();
        if(requests.isEmpty())return;
        pricingCards=true;
        nextCardPriceAt=Util.getMillis()+300;
        if(RealtyRemoteClient.multiplayer()){
            var req=requests.get(0);var m=req.summary().materials();
            if(m==null||m.items().size()+m.special().size()+(m.lavaCells()>0?1:0)>CARD_MATERIAL_LIMIT){
                req.entry().cardPrice=new CardPrice(revision,req.summary(),makeCardPrice(req.summary(),new RealtyQuote.MaterialEstimate(BigInteger.ZERO,false)));pricingCards=false;return;}
            RealtyRemoteClient.request(RealtyMultiplayer.Op.CARD,b->RealtyRemoteCards.encode(b,m),b->
                new RealtyQuote.MaterialEstimate(new BigInteger(b.readUtf(96)),b.readBoolean())).whenComplete((v,e)->{
                pricingCards=false;if(e==null&&client.gui.screen()==this&&req.entry().summary==req.summary())req.entry().cardPrice=new CardPrice(revision,req.summary(),makeCardPrice(req.summary(),v));});return;
        }
        var id=player.getUUID();
        var dimension=level.dimension();
        server.submit(()->{
            var owner=server.getPlayerList().getPlayer(id);
            if(ShopMaterialPrice.revision()!=revision||!RealtyAccess.supported(owner)
                    ||!owner.level().dimension().equals(dimension))return List.<CardPrice>of();
            var prices=new ArrayList<CardPrice>(requests.size());
            var price=ShopMaterialPrice.realtyBatch(server);
            for(var req:requests){
                var value=estimateCardMaterials(req.summary().materials(),price);
                prices.add(new CardPrice(revision,req.summary(),makeCardPrice(req.summary(),value)));
            }
            return List.copyOf(prices);
        }).whenComplete((prices,error)->client.execute(()->{
            pricingCards=false;
            if(error!=null){nextCardPriceAt=Util.getMillis()+1500;return;}
            if(client.gui.screen()!=this||client.level!=level||client.player!=player
                    ||ShopMaterialPrice.revision()!=revision||prices.size()!=requests.size())return;
            for(int i=0;i<requests.size();i++){
                var req=requests.get(i);
                if(req.entry().summary==req.summary())req.entry().cardPrice=prices.get(i);
            }
        }));
    }

    private static RealtyTooltip.CatalogueEstimate describeEstimate(RealtyQuote.MaterialEstimate estimate) {
        if (!estimate.complete() && estimate.knownCents().signum() == 0) return estimateStatus("unpriced");
        var amount = RealtyCardPrice.exact(estimate.knownCents());
        return new RealtyTooltip.CatalogueEstimate(estimateText("amount", amount), estimate.complete() ? null : estimateText("partial_note"), true);
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void onClose() {
        menuNavigation.cancel(); returnHome(); }

    private void queueClose(){
        menuNavigation.requestClose("close",this::returnHome);
    }

    void returnHome() {
        menuNavigation.cancel();
        selectionVersion++;
        selecting = false;
        var detached=detachedLaptop;
        var client=minecraft;
        if(client==null)return;
        if(remoteDetached&&RealtyRemoteClient.multiplayer()){client.gui.setScreen(null);RealtyRemoteClient.request(RealtyMultiplayer.Op.HOME,b->{},b->true);return;}
        if(detached==null){RealtyHome.attached(client,back);return;}
        var server=client.getSingleplayerServer();
        var owner=client.player==null?null:client.player.getUUID();
        client.gui.setScreen(null);
        if(server!=null&&owner!=null)server.execute(()->{
            var player=server.getPlayerList().getPlayer(owner);
            if(player!=null)detached.reopenAfterRealty(player);
        });
    }

    @Override public boolean mouseScrolled(double mx, double my, double horizontal, double amount) {
        if(menuNavigation.pressed("close"))return true;
        if (amount != 0 && insideGrid(mx, my) && maxScroll() > 0) {
            wheelCardScroll(scrollTarget - amount * Math.max(16, rowStep() / 2.0));
            return true;
        }
        return super.mouseScrolled(mx, my, horizontal, amount);
    }

    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent ceInput, boolean ceDouble) {double mx=ceInput.x(),my=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(menuNavigation.pressed("close"))return true;
        if (button == 0 && maxScroll() > 0 && overTrack(mx, my)) {
            int thumbTop = thumbY(), thumbHeight = thumbHeight();
            scrollbarGrab = my >= thumbTop && my < thumbTop + thumbHeight ? my - thumbTop : thumbHeight / 2.0;
            draggingScroll = true;
            dragThumb(my);
            return true;
        }
        return super.mouseClicked(ceInput,ceDouble);
    }

    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent ceInput, double dx, double dy) {double mx=ceInput.x(),my=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(menuNavigation.pressed("close"))return true;
        if (button == 0 && draggingScroll) {
            dragThumb(my);
            return true;
        }
        return super.mouseDragged(ceInput,dx,dy);
    }

    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent ceInput) {double mx=ceInput.x(),my=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button())==0&&menuNavigation.releaseClose(headerCloseButton!=null&&headerCloseButton.isMouseOver(ceInput.x(),ceInput.y())))return true;
        if (button == 0 && draggingScroll) {
            draggingScroll = false;
            return true;
        }
        return super.mouseReleased(ceInput);
    }

    @Override public void removed() {
        menuNavigation.cancel();
        hoverEstimate = null;
        draggingScroll = false;
        ++viewportVersion;
        super.removed();
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent ceInput) {int key=ceInput.key(),scan=ceInput.keycode(),modifiers=ceInput.modifiers();
        if((key==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE||(com.sss.cryptoeconomy.client.MenuCloseKeys.inventory(minecraft,ceInput)&&!com.sss.cryptoeconomy.client.MenuCloseKeys.textFocused(this)))){
            if(com.sss.cryptoeconomy.client.MenuCloseKeys.accept(key)){if(fits())menuNavigation.closeNow("close",this::returnHome);else onClose();}
            return true;
        }
        if(menuNavigation.pressed("close"))return true;
        if(w>=148&&h>=128&&header.copyHovered(minecraft,ceInput))return true;
        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_F5) { reload(); return true; }
        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_PAGEUP || key == com.mojang.blaze3d.platform.InputConstants.KEY_PAGEDOWN) {
            if (maxScroll() > 0) {
                scrollTo(scrollPixels + (key == com.mojang.blaze3d.platform.InputConstants.KEY_PAGEUP ? -1 : 1) * viewportHeight());
                return true;
            }
        }
        if (getFocused() instanceof Card focused) {
            int current = filtered.indexOf(focused.entry);
            int next = switch (key) {
                case com.mojang.blaze3d.platform.InputConstants.KEY_UP -> current - columns;
                case com.mojang.blaze3d.platform.InputConstants.KEY_DOWN -> current + columns;
                case com.mojang.blaze3d.platform.InputConstants.KEY_LEFT -> current - 1;
                case com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT -> current + 1;
                case com.mojang.blaze3d.platform.InputConstants.KEY_HOME -> 0;
                case com.mojang.blaze3d.platform.InputConstants.KEY_END -> filtered.size() - 1;
                default -> current;
            };
            next = Math.max(0, Math.min(filtered.size() - 1, next));
            if (next != current) { focusCard(next); return true; }
        }
        return super.keyPressed(ceInput);
    }

    static int panelHeight(int screenHeight) {
        return RealtyBrowserLayout.panelHeight(screenHeight);
    }

    static int cardHeight(int viewportHeight,int width) {
        return RealtyCardLayout.height(viewportHeight,width,CARD_GAP);
    }

    private boolean fits() { return w >= 148 && h >= 128; }
    private int viewportTop() { return gridTop + GRID_PAD; }
    private int viewportHeight() { return Math.max(0, gridHeight - 2 * GRID_PAD); }
    private RealtyCatalogGrid cardGrid(boolean scrolls) {
        return new RealtyCatalogGrid(x + INSET + GRID_PAD,
                x + w - INSET - GRID_PAD, columns, CARD_GAP, scrolls ? SCROLLBAR_WIDTH + SCROLLBAR_GAP : 0);
    }
    private int viewportRight() { return maxScroll() > 0 ? trackX() - SCROLLBAR_GAP : x + w - INSET - GRID_PAD; }
    private int gridLeft() { return x + INSET + GRID_PAD; }
    private int rowStep() { return Math.max(1, cardHeight + CARD_GAP); }
    private int contentHeight() {
        int count = columns < 1 ? 0 : (filtered.size() + columns - 1) / columns;
        return count == 0 ? 0 : count * rowStep() - CARD_GAP;
    }
    private int maxScroll() { return Math.max(0, contentHeight() - viewportHeight()); }
    private int trackX() { return x + w - INSET - GRID_PAD - SCROLLBAR_WIDTH; }

    private boolean insideGrid(double mx, double my) {
        return fits() && mx >= x + INSET && mx < x + w - INSET && my >= gridTop && my < gridTop + gridHeight;
    }
    private boolean insideCards(double mx, double my) {
        return fits() && mx >= gridLeft() && mx < viewportRight()
                && my >= viewportTop() && my < viewportTop() + viewportHeight();
    }
    private boolean overTrack(double mx, double my) {
        return fits() && mx >= trackX() && mx < trackX() + SCROLLBAR_WIDTH
                && my >= viewportTop() && my < viewportTop() + viewportHeight();
    }
    private int thumbHeight() {
        return Math.min(viewportHeight(), Math.max(7,
                (int)Math.round(viewportHeight() * (double)viewportHeight() / Math.max(1, contentHeight()))));
    }
    private int thumbY() {
        return viewportTop() + (int)Math.round((viewportHeight() - thumbHeight()) * scrollPixels / Math.max(1, maxScroll()));
    }
    private void drawScrollbar(GuiGraphicsExtractor g, EconomyStyle.Palette p, int mx, int my) {
        if (maxScroll() <= 0) return;
        int top = thumbY(), height = thumbHeight(), x = trackX();
        boolean over = mx >= x + 1 && mx < x + SCROLLBAR_WIDTH - 1 && my >= top && my < top + height;
        RealtyScrollbar.draw(g, p, x, viewportTop(), viewportHeight(), top, height, draggingScroll || over);
    }
    private void dragThumb(double mouseY) {
        int travel = viewportHeight() - thumbHeight();
        if (travel > 0) scrollTo(maxScroll() * (mouseY - viewportTop() - scrollbarGrab) / travel);
    }
    private void resetCardMotion(){scrollTarget=0;scrollPixels=0;cardMotion.snap(0);}
    private void wheelCardScroll(double next){
        scrollTarget=Math.max(0,Math.min(maxScroll(),next));
    }
    private void sampleCardMotion(){
        if(draggingScroll||!fits())return;
        scrollTarget=Math.max(0,Math.min(maxScroll(),scrollTarget));
        cardMotion.update((int)Math.round(scrollTarget),maxScroll(),System.nanoTime());
        double next=cardMotion.position();
        if(Math.round(scrollPixels)!=Math.round(next)){
            scrollPixels=next;updateVisibleCards(false);
        }else scrollPixels=next;
    }
    private void scrollTo(double next) {
        double updated=Math.max(0,Math.min(maxScroll(),next));
        scrollTarget=(int)Math.round(updated);
        cardMotion.drag(updated,maxScroll(),System.nanoTime());
        if (Math.round(scrollPixels)!=Math.round(updated)) {
            scrollPixels=updated;updateVisibleCards(false);
        }else scrollPixels=updated;
    }

    private void focusCard(int index) {
        int top = (index / columns) * rowStep(), bottom = top + cardHeight;
        if (top < scrollPixels) scrollTo(top);
        else if (bottom > scrollPixels + viewportHeight()) scrollTo(bottom - viewportHeight());
        Entry target = filtered.get(index);
        for (var card : cards) if (card.entry == target && card.active) {
            setFocused(card);
            card.setFocused(true);
            return;
        }
    }

    private void rebuildCards() {
        String query = filter.strip().toLowerCase(Locale.ROOT);
        filtered = entries.stream().filter(entry -> entry.searchText().contains(query)).toList();
        scrollTarget=Math.min(scrollTarget,maxScroll());
        scrollPixels = Math.min(scrollPixels, maxScroll());
        if(cardMotion.position()>maxScroll())cardMotion.drag(scrollPixels,maxScroll(),System.nanoTime());
        if (fits()) updateVisibleCards(true);
    }

    private void updateVisibleCards(boolean force) {
        int offset = (int)Math.round(scrollPixels);
        int start = Math.min(filtered.size(), (offset + CARD_GAP) / rowStep() * columns);
        int end = Math.min(filtered.size(), ((offset + viewportHeight() - 1) / rowStep() + 1) * columns);
        if (!force && firstVisible == start && lastVisible == end) {
            for (int i = start; i < end; i++) cards.get(i - start).setY(viewportTop() + i / columns * rowStep() - offset);
            return;
        }
        var focused = getFocused() instanceof Card card ? card.entry : null;
        if (focused != null) setFocused(null);
        for (var card : cards) removeWidget(card);
        cards.clear();
        firstVisible = start;
        lastVisible = end;
        ++viewportVersion;
        var grid = cardGrid(maxScroll() > 0);
        for (int i = start; i < end; i++) {
            var entry = filtered.get(i);
            int column = i % columns;
            int py = viewportTop() + i / columns * rowStep() - offset;
            var card = addWidget(new Card(entry, grid.columnX(column), py, grid.columnWidth(column)));
            cards.add(card);
            if (entry == focused && card.active) {
                setFocused(card);
                card.setFocused(true);
            }
        }
        inspectVisible();
    }

    private void reload() {
        if (w < 148 || h < 128 || listing) return;
        started = true;
        listing = true;
        hoverEstimate = null;
        status = Component.empty();
        long version = ++indexVersion;
        ++viewportVersion;
        ++selectionVersion;
        selecting = false;
        refreshCardActions();
        Path game = minecraft.gameDirectory.toPath();
        Minecraft client = minecraft;
        CompletableFuture.supplyAsync(() -> {
            try {
                Path dir = directory(game);
                try (var contents = Files.list(dir)) {
                    List<Entry> found = contents
                            .filter(path -> RealtyFileFormat.from(path)!=null)
                            .filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                            .limit(MAX_FILES + 1L).map(Entry::new).sorted(Comparator.comparing(Entry::searchText)).toList();
                    return new Listing(found.subList(0, Math.min(MAX_FILES, found.size())), found.size() > MAX_FILES);
                }
            } catch (IOException | RuntimeException e) {
                throw new IllegalStateException(e);
            }
        }, Util.backgroundExecutor()).whenComplete((result, error) -> client.execute(() -> {
            if (version != indexVersion) return;
            listing = false;
            refreshCardActions();
            if (error != null) {
                status = words("Папка схем недоступна", "The schematic folder is unavailable");
                inspectVisible();
                return;
            }
            entries = result.entries();
            limited = result.limited();
            resetCardMotion();
            if (client.gui.screen() == this) rebuildCards();
        }));
    }

    @Override public void tick() {
        menuNavigation.tick();
        if (minecraft == null || minecraft.gui.screen() != this) return;
        super.tick();
        if (++limitPollTicks >= 20) {
            limitPollTicks = 0;
            if (refreshImportPolicy()) {
                refreshCardActions();
                inspectVisible();
            }
        }
        if (inspectRetryTicks > 0 && --inspectRetryTicks == 0) inspectVisible();
        header.refresh(minecraft);
        priceVisibleCards();
    }

    private boolean refreshImportPolicy() {
        var integrated = minecraft == null ? null : minecraft.getSingleplayerServer();
        var active = integrated != null && !integrated.isPublished() && minecraft.player != null
                && minecraft.hasSingleplayerServer() ? RealtyLimits.snapshot() : RealtyLimits.DEFAULT;
        if(RealtyRemoteClient.multiplayer())active=RealtyRemoteClient.limits;
        if (active.sameImportAs(catalogueLimits)) { catalogueLimits = active; return false; }
        catalogueLimits = active;
        ++viewportVersion;
        ++selectionVersion;
        selecting = false;
        hoverEstimate = null;
        status = Component.empty();
        for (var entry : entries) {
            entry.summary = null;
            entry.error = null;
            entry.sizeLimit = null;
            entry.importProblem = null;
        }
        return true;
    }

    private void inspectVisible() {
        if (inspecting || selecting || listing || inspectRetryTicks != 0 || minecraft.gui.screen() != this) return;
        var visible = cards.stream().map(card -> card.entry)
                .filter(entry -> entry.summary == null && entry.error == null).limit(1).toList();
        if (visible.isEmpty()) return;
        inspecting = true;
        long epoch = viewportVersion;
        var limits = catalogueLimits;
        Minecraft client = minecraft;
        loadSchematic(() -> {
            for (var entry : visible) {
                if (epoch != viewportVersion) return null;
                try {
                    Summary summary = Summary.read(entry.path, null, limits);
                    client.execute(() -> {
                        if (epoch != viewportVersion || !limits.sameImportAs(catalogueLimits)) return;
                        entry.summary = summary;
                        if (client.gui.screen() == this) updateCardDescription(entry);
                    });
                } catch (IOException | RuntimeException e) {
                    client.execute(() -> {
                        if (epoch != viewportVersion || !limits.sameImportAs(catalogueLimits)) return;
                        DiagnosticProbe.reject("realty","catalog_import",SchemeImports.diagnosticReason(e,"invalid_or_unreadable_schematic"));
                        entry.error = "import";
                        entry.sizeLimit = LitematicReader.reportedLimit(e);
                        entry.importProblem = SchemeImports.visibleProblem(e);
                        if (client.gui.screen() == this) updateCardDescription(entry);
                    });
                }
            }
            return null;
        }).whenComplete((unused, failure) -> client.execute(() -> {
            inspecting = false;
            if (client.gui.screen() != this) return;
            if (failure instanceof RejectedExecutionException) inspectRetryTicks = 10;
            else if (failure == null) inspectVisible();
        }));
    }

    private void refreshCardActions() {
        for (var card : cards) card.describe();
    }

    private void updateCardDescription(Entry entry) {
        for (var card : cards) if (card.entry == entry) card.describe();
    }

    private boolean remoteDetached;
    private void chooseRemote(Entry entry,long version){
        var c=minecraft;var local=c.player;var world=c.level;
        if(local==null||world==null){selecting=false;refreshCardActions();return;}
        var facing=local.getDirection();var target=c.hitResult instanceof net.minecraft.world.phys.BlockHitResult h
                &&h.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK?h.getBlockPos().relative(h.getDirection()):local.blockPosition().relative(facing,6);
        var limits=catalogueLimits;
        record Grid(LitematicReader.Blueprint source,byte[] content){}
        record Selected(LitematicReader.Blueprint bp,RealtyRemoteClient.Handle handle){}
        java.util.function.BooleanSupplier live=()->version==selectionVersion&&c.gui.screen()==this&&c.player==local&&c.level==world;
        loadSchematic(()->{try{var bp=RealtyImportCache.read(entry.path,limits,true).blueprint();return new Grid(bp,RealtyGridTransfer.encode(bp,limits));}
            catch(java.io.IOException err){throw new java.util.concurrent.CompletionException(err);}})
        .thenCompose(g->c.submit(()->RealtyRemoteClient.select(g.source(),g.content(),live).thenApply(h->new Selected(g.source(),h))).thenCompose(v->v))
        .whenComplete((r,error)->c.execute(()->{
            if(!live.getAsBoolean())return;selecting=false;refreshCardActions();
            if(error!=null||r==null){
                DiagnosticProbe.reject("realty","remote_import",SchemeImports.diagnosticReason(error,"read_encode_or_transfer_failed"));
                status=Component.translatable("crypto_economy.realty.unavailable");return;
            }
            var h=r.handle();var initial=h.view().range.contains(h.target())?h.target():target;
            if(!remoteDetached){remoteDetached=true;local.closeContainer();}
            var screen=new RealtyPlacementScreen(this,r.bp(),h.view(),initial,facing);screen.remoteHandle=h;c.gui.setScreen(screen);
        }));
    }
    private LaptopOrigin detachedLaptop;
    private net.minecraft.world.phys.Vec3 catalogCenter;
    private record PendingPlacement(RealtyBuild.Offer offer, LaptopOrigin laptop) {}
    private record Selection(LitematicReader.Blueprint blueprint, RealtyBuild.Offer offer, LaptopOrigin laptop) {}

    private void choose(Entry entry) {
        if (selecting || listing || entry.error != null) return;
        selecting = true;
        refreshCardActions();
        status = Component.empty();
        long version = ++selectionVersion;
        Minecraft client = minecraft;
        if(RealtyRemoteClient.multiplayer()){chooseRemote(entry,version);return;}
        var server = client.getSingleplayerServer();
        if (server == null || client.player == null || !client.hasSingleplayerServer()) {
            selecting = false;
            refreshCardActions();
            status = Component.translatable("crypto_economy.realty.local_only");
            return;
        }
        var owner = client.player.getUUID();
        var dimension = client.player.level().dimension();
        var facing = client.player.getDirection();
        var priorOrigin=detachedLaptop;
        var openedAt=catalogCenter==null?client.player.position():catalogCenter;
        var target = client.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit
                && hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
                ? hit.getBlockPos().relative(hit.getDirection()) : client.player.blockPosition().relative(facing, 6);
        // Dispatch at Buy, before the file read; a slow file, moving player or reopened screen cannot shift the origin.
        var offer = server.submit(() -> {
            var player = server.getPlayerList().getPlayer(owner);
            if (player == null || !player.level().dimension().equals(dimension)) return null;
            var laptop=priorOrigin==null?LaptopOrigin.captureRealty(player):priorOrigin;
            if(laptop!=null&&!laptop.valid(player))return null;
            var center=laptop==null?openedAt:laptop.realtyPreviewCenter(openedAt);
            var pending = RealtyBuild.beginOffer(player,center);
            return pending == null ? null : new PendingPlacement(pending,laptop);
        });
        offer.thenCompose(pending -> {
            if (pending == null) return CompletableFuture.completedFuture(new Selection(null, null, null));
            return loadSchematic(() -> {
                try {
                    return RealtyImportCache.read(entry.path, pending.offer().limits, true).blueprint();
                } catch (IOException | RuntimeException e) {
                    throw new IllegalStateException(e);
                }
            }).thenCompose(blueprint -> server.submit(() -> new Selection(blueprint,
                    RealtyBuild.bindOriginal(server.getPlayerList().getPlayer(owner), pending.offer(), blueprint),
                    pending.laptop())));
        }).whenComplete((selection, error) -> client.execute(() -> {
            if (version != selectionVersion) return;
            selecting = false;
            refreshCardActions();
            if (client.gui.screen() != this) return;
            if (error != null) {
                DiagnosticProbe.reject("realty","select_import",SchemeImports.diagnosticReason(error,"invalid_or_unreadable_schematic"));
                if (error instanceof RejectedExecutionException || error.getCause() instanceof RejectedExecutionException) {
                    status = Component.translatable("crypto_economy.realty.import_busy");
                    return;
                }
                entry.error = "import";
                entry.sizeLimit = LitematicReader.reportedLimit(error);
                entry.importProblem = SchemeImports.visibleProblem(error);
                updateCardDescription(entry);
                if (entry.importProblem != null && entry.sizeLimit == null) {
                    status = Component.literal(entry.importProblem);
                    return;
                }
                if (entry.sizeLimit != null) {
                    status = RealtySizeNotice.title();
                    return;
                }
                status = words("Не удалось открыть схему", "Couldn't open this schematic");
                return;
            }
            if (selection.offer() == null || client.player == null || !owner.equals(client.player.getUUID())
                    || !dimension.equals(client.player.level().dimension())) {
                DiagnosticProbe.reject("realty","select_import","selection_expired");
                status = Component.translatable("crypto_economy.realty.selection_expired");
                return;
            }
            var range = selection.offer().range;
            var laptop=selection.laptop();
            var point=laptop==null?null:laptop.realtyPlacementAnchor();
            var initial = range.contains(point) ? point : target;
            if(laptop!=null&&detachedLaptop==null){
                detachedLaptop=laptop;
                // The normal server container is only valid near the laptop. Close it before free movement.
                client.player.closeContainer();
            }
            client.gui.setScreen(new RealtyPlacementScreen(this, selection.blueprint(), selection.offer(), initial, facing));
        }));
    }

    private void openFolder() {
        try {
            com.mojang.blaze3d.Blaze3D.openPath(directory(minecraft.gameDirectory.toPath()));
        } catch (IOException | RuntimeException e) {
            status = words("Не удалось открыть папку схем", "Couldn't open the schematic folder");
        }
    }

    private static Path directory(Path game) throws IOException {
        Path parent = game.toRealPath();
        for (String segment : SCHEMATICS.split("/")) {
            Path child = parent.resolve(segment);
            try {
                Files.createDirectory(child);
            } catch (FileAlreadyExistsException ignored) {
                // Refuse the symlink/ordinary-file case below.
            }
            if (!Files.isDirectory(child, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Not a schematic directory");
            parent = child;
        }
        return parent;
    }

    private Button control(int bx, int by, int bw, int bh, Component label, Component tip, Runnable action) {
        return control(bx,by,bw,bh,label,tip,action,null);
    }
    private Button control(int bx,int by,int bw,int bh,Component label,Component tip,Runnable action,String navigationKey){
        var control = new Button(bx, by, bw, bh, label, button -> {
            if(navigationKey==null)action.run();else if(menuNavigation.request(navigationKey,action)){
                ++selectionVersion;selecting=false;
            }
        }, text -> text.get()) {
            final EconomyStyle.Motion motion = new EconomyStyle.Motion();
            @Override public void onPress(net.minecraft.client.input.InputWithModifiers ceInput) { motion.press(); super.onPress(ceInput); }
            @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float partial) {
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"widget",getX(),getY(),getWidth(),getHeight())) {
                if(navigationKey!=null&&menuNavigation.pressed(navigationKey))motion.press();
                motion.update(active && isHoveredOrFocused());
                int ink = EconomyStyle.button(g, getX(), getY(), width, height, false, active, motion);
                int depth = EconomyStyle.buttonDepth(width, height);
                drawClipped(g, getMessage().getString(), getX() + width / 2,
                        getY() + (height - depth - 8) / 2 + Math.round(com.sss.gambling.GamblingTheme.economyButtonOffset(width,height,active,motion.depression())),
                        width - 6, ink, true);
            
        }}
        };
        controlTips.put(control, tip);
        return addRenderableWidget(control);
    }

    private String word(String ru, String en) { return net.minecraft.locale.Language.getInstance().getOrDefault("crypto_economy.realty.localized."+Integer.toUnsignedString((ru+"|"+en).hashCode(),16),russian ? ru : en); }
    private Component words(String ru, String en) { return Component.literal(word(ru, en)); }

    private void drawClipped(GuiGraphicsExtractor g, String value, int sx, int sy, int maxWidth, int color, boolean centered) {
        if (maxWidth <= 0 || value.isEmpty()) return;
        String shown = value;
        if (font.width(value) > maxWidth) {
            int room = maxWidth - font.width("…");
            if (room < 1) return;
            shown = font.plainSubstrByWidth(value, room) + "…";
        }
        com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font, shown, centered ? sx - font.width(shown) / 2 : sx, sy, color, false);
    }

    private void drawCardPrice(GuiGraphicsExtractor g,RealtyCardPrice price,int center,int y,int room,int color){
        if(room<=0)return;
        String line=price==null?"\u2014":!price.withinOrderLimit()
                ?words("\u0412\u044b\u0448\u0435 \u043b\u0438\u043c\u0438\u0442\u0430","Over limit").getString():price.cardLabel(russian);
        int pixels=font.width(line);
        if(pixels>room&&price!=null){
            line=russian?line.replace("\u00a0","").replace("\u202f",""):line.replace(",","");
            pixels=font.width(line);
        }
        if(pixels<=room){
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,line,center-pixels/2,y,color,false);
            return;
        }
        float scale=room/(float)pixels;
        g.pose().pushMatrix();
        try{
            g.pose().translate((float)(center),(float)(y+(font.lineHeight-font.lineHeight*scale)/2));
            g.pose().scale((float)(scale),(float)(scale));
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,line,-pixels/2,0,color,false);
        }finally{g.pose().popMatrix();}
    }

    private final class Card extends Button {
        private final Entry entry;
        private List<Component> hint = List.of();
        private final EconomyStyle.Motion motion = new EconomyStyle.Motion();

        Card(Entry entry, int bx, int by, int cardWidth) {
            super(bx, by, cardWidth, cardHeight, Component.literal(entry.title()),
                    b -> menuNavigation.request("schematic/"+entry.filename(),()->!listing&&!selecting&&entry.error==null&&filtered.contains(entry),()->choose(entry)), text -> text.get());
            this.entry = entry;
            describe();
        }

        void describe() {
            setMessage(Component.literal(entry.title()));
            active = !listing && !selecting && entry.error == null;
            String detail = entry.error != null
                    ? word("Файл повреждён или содержит неподдерживаемые блоки", "Invalid file or unsupported blocks")
                    : entry.summary == null ? word("Открыть схему", "Open schematic")
                    : entry.summary.dimensions() + "  ·  " + word("Смета и предпросмотр", "Quote and preview");
            if (entry.sizeLimit != null) {
                hint = List.of(Component.literal(entry.title()), Component.literal(entry.filename()),
                        RealtySizeNotice.title().copy().withStyle(net.minecraft.ChatFormatting.RED),
                        RealtySizeNotice.forImport(entry.sizeLimit));
            } else if (entry.importProblem != null) {
                hint = List.of(Component.literal(entry.title()), Component.literal(entry.filename()),
                        estimateText("format_only", entry.format.extension()),
                        Component.literal(entry.importProblem).withStyle(net.minecraft.ChatFormatting.RED));
            } else hint = List.of(Component.literal(entry.title()), Component.literal(entry.filename()),
                    Component.literal(detail));
        }

        @Override public void updateWidgetNarration(NarrationElementOutput output) {
            super.updateWidgetNarration(output);
            for (int i = 1; i < hint.size(); i++) output.add(NarratedElementType.HINT, hint.get(i));
            var price = cardPrice(entry);
            if(price!=null){
                var caption=price.withinOrderLimit()
                        ? Component.translatable("crypto_economy.realty.catalog_card_"+(price.complete()?"total":"total_partial"),
                            RealtyCardPrice.format(price.total(),russian,false))
                        : Component.translatable("crypto_economy.realty.catalog_card_over_limit");
                output.add(NarratedElementType.HINT,caption);
            }
            var estimate = hoverEstimate;
            if (estimate != null && estimate.entry == entry && estimate.line != null
                    && stillInterested(estimate, estimate.revision))
                output.add(NarratedElementType.HINT, estimate.line.narration());
        }

        @Override public boolean isMouseOver(double mx, double my) {
            return insideCards(mx, my) && super.isMouseOver(mx, my);
        }

        @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event,boolean doubleClick) {
            return !draggingScroll && insideCards(event.x(),event.y()) && super.mouseClicked(event,doubleClick);
        }

        @Override public void onPress(net.minecraft.client.input.InputWithModifiers ceInput) { motion.press(); super.onPress(ceInput); }

        @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float partial) {
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"widget",getX(),getY(),getWidth(),getHeight())) {
            var p = EconomyStyle.theme();
            if(menuNavigation.pressed("schematic/"+entry.filename()))motion.press();
            motion.update(active && isHoveredOrFocused());
            int cardX = getX(), cardY = getY();
            int offset = Math.round(com.sss.gambling.GamblingTheme.economyButtonOffset(width,height,active,motion.depression()));
            int top = cardY + offset;
            EconomyStyle.button(g, cardX, cardY, width, height, false, active, motion, ACCENT);
            var info = entry.summary;
            var geometry=RealtyCardLayout.fit(width,height,font.lineHeight);
            if(geometry.previewHeight()>0){
                int px=cardX+(width-geometry.previewWidth())/2;
                EconomyStyle.panel(g,px,top+4,geometry.previewWidth(),geometry.previewHeight(),p.inset(),p.border());
                if(info!=null)info.thumb().draw(g,px+3,top+7,geometry.previewWidth()-6,geometry.previewHeight()-6);
                else drawClipped(g,entry.error==null?"-":"!",cardX+width/2,
                        top+4+(geometry.previewHeight()-font.lineHeight)/2,width-18,p.muted(),true);
            }
            int center=cardX+width/2, room=width-18;
            if(geometry.titleY()>=0)drawClipped(g,entry.title(),center,top+geometry.titleY(),room,p.text(),true);
            if(geometry.dimensionsY()>=0){
                String dims=entry.error!=null?word("\u041d\u0435\u0434\u043e\u0441\u0442\u0443\u043f\u043d\u0430","Unavailable"):info==null?"-":info.dimensions();
                drawClipped(g,dims,center,top+geometry.dimensionsY(),room,p.muted(),true);
            }
            var shown=cardPrice(entry);
            if(geometry.priceY()>=0)
                drawCardPrice(g,shown,center,top+geometry.priceY(),room,priceInk(shown,p));
            if(active&&geometry.buyY()>=0)
                drawClipped(g,word("\u041a\u0443\u043f\u0438\u0442\u044c","Buy"),center,top+geometry.buyY(),room,p.accent(),true);

        
        }}
    }

    private static final class Entry {
        final Path path;
        final String file;
        final RealtyFileFormat format;
        Summary summary;
        CardPrice cardPrice;
        String error;
        LitematicReader.SizeLimit sizeLimit;
        String importProblem;

        Entry(Path path) {
            this.path = path;
            String name = path.getFileName().toString();
            this.format = java.util.Objects.requireNonNull(RealtyFileFormat.from(path));
            this.file = clean(name.substring(0, name.length() - format.extension().length()), "Schematic");
        }

        String title() { return summary == null ? file : summary.name(); }
        String filename() { return file + format.extension(); }
        String searchText() { return filename().toLowerCase(Locale.ROOT); }
    }

    private static String clean(String value, String fallback) {
        StringBuilder safe = new StringBuilder();
        value.codePoints().filter(c -> !Character.isISOControl(c) && Character.getType(c) != Character.FORMAT && c != '§')
                .limit(112).forEach(safe::appendCodePoint);
        String result = safe.toString().strip();
        return result.isEmpty() ? fallback : result;
    }

    private record Listing(List<Entry> entries, boolean limited) {}
    private record FileVersion(FileTime modified, FileTime created, long size, Object key) {
        static FileVersion of(Path path) throws IOException {
            var attrs = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            if (!attrs.isRegularFile()) throw new IOException("Not a schematic file");
            return new FileVersion(attrs.lastModifiedTime(), attrs.creationTime(), attrs.size(), attrs.fileKey());
        }
    }

    private record Summary(String name, String author, String dimensions, int blocks, Thumbnail thumb,
                           FileVersion version, RealtyLimits limits, RealtyQuote.MaterialBill materials) {
        static Summary read(Path path, Summary cached) throws IOException {
            return read(path, cached, RealtyLimits.DEFAULT);
        }

        static Summary read(Path path, Summary cached, RealtyLimits limits) throws IOException {
            var version = FileVersion.of(path);
            if (cached != null && cached.version().equals(version) && limits.sameImportAs(cached.limits())) return cached;
            var parsed = RealtyImportCache.read(path, limits, false);
            if (!FileVersion.of(path).equals(version)) throw new IOException("Schematic changed during import");
            return of(parsed.blueprint(), version, limits, parsed.materials());
        }

        private static Summary of(LitematicReader.Blueprint blueprint, FileVersion version, RealtyLimits limits, RealtyQuote.MaterialBill materials) {
            if (blueprint.cells().isEmpty()) return new Summary(clean(blueprint.name(), "litematic"), blueprint.author(), "0", 0,
                    Thumbnail.EMPTY, version, limits, materials);
            int hi = Integer.MAX_VALUE, lo = Integer.MIN_VALUE;
            int[] bounds = {hi, hi, hi, lo, lo, lo};
            blueprint.visitSolids((x, y, z, state) -> {
                bounds[0] = Math.min(bounds[0], x); bounds[1] = Math.min(bounds[1], y); bounds[2] = Math.min(bounds[2], z);
                bounds[3] = Math.max(bounds[3], x); bounds[4] = Math.max(bounds[4], y); bounds[5] = Math.max(bounds[5], z);
            });
            int lx = bounds[0], ly = bounds[1], lz = bounds[2];
            int sx = Math.addExact(Math.subtractExact(bounds[3], lx), 1);
            int sy = Math.addExact(Math.subtractExact(bounds[4], ly), 1);
            int sz = Math.addExact(Math.subtractExact(bounds[5], lz), 1);
            var thumb = Thumbnail.of(blueprint, lx, ly, lz, sx, sy, sz);
            return new Summary(clean(blueprint.name(), "litematic"), blueprint.author(), sx + " × " + sy + " × " + sz, blueprint.cells().size(), thumb, version, limits, materials);
        }
    }

    /** Bounded native-colour voxel silhouettes; only the currently visible page is decoded. */
    private record Thumbnail(List<Face> faces, float left, float top, float width, float height) {
        private static final int EDGE = 14;
        private static final Thumbnail EMPTY = new Thumbnail(List.of(), 0, 0, 1, 1);
        private static final int TOP = 0, WEST = 1, EAST = 2;

        static Thumbnail of(LitematicReader.Blueprint bp, int lx, int ly, int lz, int sx, int sy, int sz) {
            int longest = Math.max(sx, Math.max(sy, sz));
            int step = 1 + (longest - 1) / EDGE;
            int[] voxels = new int[EDGE * EDGE * EDGE];
            bp.visitSolids((x, y, z, state) -> {
                int index = idx((x - lx) / step, (y - ly) / step, (z - lz) / step);
                if (voxels[index] != 0) return;
                try {
                    int rgb = state.getMapColor(EmptyBlockGetter.INSTANCE, new BlockPos(x, y, z)).col;
                    voxels[index] = 0xff000000 | (rgb == 0 ? 0x777e89 : rgb);
                } catch (RuntimeException e) {
                    voxels[index] = 0xff777e89;
                }
            });
            List<Face> faces = new ArrayList<>();
            for (int y = 0; y < EDGE; y++) for (int z = 0; z < EDGE; z++) for (int x = 0; x < EDGE; x++) {
                int color = voxels[idx(x, y, z)];
                if (color == 0) continue;
                float px = 2 * (x - z), py = x + z - 2 * y;
                int depth = x + z + y;
                if (y + 1 >= EDGE || voxels[idx(x, y + 1, z)] == 0)
                    faces.add(new Face(px, py, depth, TOP, tint(color, 1.10f)));
                if (z + 1 >= EDGE || voxels[idx(x, y, z + 1)] == 0)
                    faces.add(new Face(px, py, depth, WEST, tint(color, .84f)));
                if (x + 1 >= EDGE || voxels[idx(x + 1, y, z)] == 0)
                    faces.add(new Face(px, py, depth, EAST, tint(color, .66f)));
            }
            if (faces.isEmpty()) return EMPTY;
            faces.sort(Comparator.comparingInt(Face::depth));
            float a = Float.POSITIVE_INFINITY, b = Float.POSITIVE_INFINITY;
            float right = Float.NEGATIVE_INFINITY, bottom = Float.NEGATIVE_INFINITY;
            for (var face : faces) {
                a = Math.min(a, face.x - 2);
                b = Math.min(b, face.y - 2);
                right = Math.max(right, face.x + 2);
                bottom = Math.max(bottom, face.y + 2);
            }
            return new Thumbnail(List.copyOf(faces), a, b, right - a, bottom - b);
        }

        private static int idx(int x, int y, int z) { return x + EDGE * (y + EDGE * z); }

        private static int tint(int rgb, float scale) {
            return 0xff000000 | (Math.min(255, Math.round((rgb >> 16 & 255) * scale)) << 16)
                    | (Math.min(255, Math.round((rgb >> 8 & 255) * scale)) << 8)
                    | Math.min(255, Math.round((rgb & 255) * scale));
        }

        void draw(GuiGraphicsExtractor g, int x, int y, int w, int h) {
            if (faces.isEmpty() || w < 1 || h < 1) return;
            float s = Math.min(w / width, h / height);
            float ox = x + (w - width * s) / 2 - left * s;
            float oy = y + (h - height * s) / 2 - top * s;
            var buffer = com.sss.cryptoeconomy.client.GuiMesh.colored(g);
            for (var face : faces) {
                float px = ox + face.x * s, py = oy + face.y * s;
                switch (face.side) {
                    case TOP -> {
                        vertex(buffer, px, py - 2 * s, face.color);
                        vertex(buffer, px - 2 * s, py - s, face.color);
                        vertex(buffer, px, py, face.color);
                        vertex(buffer, px + 2 * s, py - s, face.color);
                    }
                    case WEST -> {
                        vertex(buffer, px - 2 * s, py - s, face.color);
                        vertex(buffer, px - 2 * s, py + s, face.color);
                        vertex(buffer, px, py + 2 * s, face.color);
                        vertex(buffer, px, py, face.color);
                    }
                    case EAST -> {
                        vertex(buffer, px, py, face.color);
                        vertex(buffer, px, py + 2 * s, face.color);
                        vertex(buffer, px + 2 * s, py + s, face.color);
                        vertex(buffer, px + 2 * s, py - s, face.color);
                    }
                    default -> throw new IllegalStateException("unknown thumbnail face");
                }
            }
            
            buffer.draw();
        }

        private static void vertex(com.sss.cryptoeconomy.client.GuiMesh out,float x,float y,int color){out.vertex(x,y,color|0xff000000);}

    }

    private record Face(float x, float y, int depth, int side, int color) {}
}
