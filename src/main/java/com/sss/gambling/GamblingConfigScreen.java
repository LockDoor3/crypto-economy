package com.sss.gambling;

import com.sss.cryptoeconomy.CryptoEconomy;
import com.sss.cryptoeconomy.NumericInput;
import com.sss.cryptoeconomy.MiningPayoutSettings;
import com.sss.cryptoeconomy.RealtyAccessSettings;
import com.sss.cryptoeconomy.SmoothScrollPosition;
import com.sss.cryptoeconomy.UnifiedConfig;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import com.sss.cryptoeconomy.client.ValidatedEditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.loading.FMLConfig;
import net.neoforged.fml.loading.FMLPaths;

@EventBusSubscriber(modid = CryptoEconomy.ID, value = Dist.CLIENT)
public final class GamblingConfigScreen extends Screen {
    private static final String[] GAMES = {"crash", "roulette", "upgrader", "mines", "cases", "slots", "lottery", "plinko"};
    private static final int ROW = 25, TOP = 45, SECTION_GAP = 12;
    private static final int MASTER_INDEX = 0, FIRST_GAME_INDEX = 1, PUBLIC_INDEX = FIRST_GAME_INDEX + GAMES.length;
    private static final int LIVE_CRYPTO_INDEX = PUBLIC_INDEX + 1, REALTY_FEE_INDEX = LIVE_CRYPTO_INDEX + 1,
            REALTY_APP_INDEX = REALTY_FEE_INDEX + 1, ACHIEVEMENT_INDEX=REALTY_APP_INDEX+1;
    private static final int ACCESS_ROW = PUBLIC_INDEX + 1, WAGERS_ROW = ACCESS_ROW + 3;
    private static final int REALTY_ROW = WAGERS_ROW + 4;
    private static final int MINING_ROW = REALTY_ROW + 3 + RealtyInput.values().length;
    private static final int ACHIEVEMENT_ROW=MINING_ROW+3;
    private static final int CONTENT_HEIGHT = (ACHIEVEMENT_ROW + 2) * ROW + 5 * SECTION_GAP;
    private static final int RULE_COLOR = 0xff30363d;
    private final Screen parent;
    private final IntegratedServer server;
    private final Path template;
    private final boolean remote;
    private final List<ModConfigSpec.BooleanValue> options = serverToggles();
    private final boolean[] toggles = new boolean[options.size()];
    private String min, max, miningRate="1";
    private boolean miningEnabled=true;
    private final String[] realtyValues = new String[RealtyInput.values().length];

    private enum RealtyInput {
        PRICE("realty_price", RealtyAccessSettings.MAX_PRICE_CENTS),
        CHANGES("realty_max_changes", RealtyAccessSettings.MAX_CHANGES),
        SCAN("realty_max_site", RealtyAccessSettings.MAX_SCAN_CELLS),
        SCHEME("realty_max_scheme", RealtyAccessSettings.MAX_SCHEME_CELLS),
        COMPRESSED("realty_max_compressed", RealtyAccessSettings.MAX_COMPRESSED_BYTES / RealtyAccessSettings.MIB),
        DECODED("realty_max_decoded", RealtyAccessSettings.MAX_DECODED_BYTES / RealtyAccessSettings.MIB),
        RADIUS("realty_max_radius", RealtyAccessSettings.MAX_RADIUS);

        final String key;
        final long limit;
        RealtyInput(String key, long limit) { this.key = key; this.limit = limit; }
        int row() { return REALTY_ROW + 3 + ordinal(); }

        String value(RealtyAccessSettings.Settings settings) {
            return switch (this) {
                case PRICE -> UsdtAmounts.input(settings.priceCents());
                case CHANGES -> Integer.toString(settings.maxChanges());
                case SCAN -> Integer.toString(settings.maxScanCells());
                case SCHEME -> Integer.toString(settings.maxSchemeCells());
                case COMPRESSED -> Long.toString(settings.maxCompressedBytes() / RealtyAccessSettings.MIB);
                case DECODED -> Long.toString(settings.maxDecodedBytes() / RealtyAccessSettings.MIB);
                case RADIUS -> Integer.toString(settings.maxRadius());
            };
        }

        long parse(String text) {
            try {
                var parsed = this == PRICE ? null : NumericInput.parse(text, false);
                long value = this == PRICE ? UsdtAmounts.parse(text) : parsed == null ? -1 : parsed.longValueExact();
                return value > 0 && value <= limit ? value : -1;
            } catch (ArithmeticException badNumber) {
                return -1;
            }
        }

        Component rangeHint() {
            return label("range_hint", this == PRICE ? UsdtAmounts.input(1) : "1",
                    this == PRICE ? UsdtAmounts.input(limit) : Long.toString(limit));
        }
    }

    private void readRealty(RealtyAccessSettings.Settings result) {
        toggles[REALTY_FEE_INDEX] = result.feeEnabled();
        toggles[REALTY_APP_INDEX] = result.appEnabled();
        for (var field : RealtyInput.values()) realtyValues[field.ordinal()] = field.value(result);
    }

    private RealtyAccessSettings.Settings realtyDraft() {
        var values = new long[realtyValues.length];
        for (var field : RealtyInput.values()) {
            long value = field.parse(realtyValues[field.ordinal()]);
            if (value < 1) return null;
            values[field.ordinal()] = value;
        }
        return new RealtyAccessSettings.Settings(toggles[REALTY_FEE_INDEX], values[0], (int) values[1],
                (int) values[2], (int) values[3], values[4] * RealtyAccessSettings.MIB,
                values[5] * RealtyAccessSettings.MIB, (int) values[6], toggles[REALTY_APP_INDEX]);
    }
    private int scroll, renderedScroll, left, contentWidth;
    private double scrollbarGrab;
    private boolean draggingScrollbar;
    private final SmoothScrollPosition scrollPosition = new SmoothScrollPosition();
    private final List<ScrollWidget> scrollWidgets = new ArrayList<>();
    private record ScrollWidget(AbstractWidget widget, int row) {}
    private Button save;
    private Component problem;
    private boolean loading, saving, resetWhenReady;

    @SubscribeEvent
    public static void register(FMLClientSetupEvent event) {
        ModList.get().getModContainerById(CryptoEconomy.ID).orElseThrow().registerExtensionPoint(IConfigScreenFactory.class,
                (IConfigScreenFactory) (container, parent) -> new GamblingConfigPicker(parent));
    }

    GamblingConfigScreen(Minecraft client, Screen parent) {
        this(client, parent, false);
    }

    GamblingConfigScreen(Minecraft client, Screen parent, boolean confirmedReset) {
        super(label("server_configuration"));
        resetWhenReady = confirmedReset;
        this.parent = parent;
        server = client.getSingleplayerServer();
        remote = server == null && client.getConnection() != null;
        template = FMLPaths.GAMEDIR.get().resolve(FMLConfig.defaultConfigPath())
                .resolve(UnifiedConfig.SERVER_FILE);
        if (remote) return;
        if (server != null) {
            loading = true;
            server.execute(() -> {
                for (int i = 0; i < options.size(); i++) toggles[i] = options.get(i).get();
                String minimum = UsdtAmounts.input(GamblingConfig.MIN.get());
                String maximum = UsdtAmounts.input(GamblingConfig.MAX.get());
                var realty = RealtyAccessSettings.snapshot();
                String rate=MiningPayoutSettings.multiplier().toPlainString();
                boolean mine=MiningPayoutSettings.enabled();
                client.execute(() -> {
                    readRealty(realty);
                    miningRate=rate;miningEnabled=mine;
                    min = minimum;
                    max = maximum;
                    loading = false;
                    if (client.gui.screen() == this) rebuild();
                });
            });
        } else {
            for (int i = 0; i < options.size(); i++) toggles[i] = options.get(i).getDefault();
            min = defaultWagerText(false);
            max = defaultWagerText(true);
            readRealty(RealtyAccessSettings.defaults());
            if (Files.isRegularFile(template,java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                try (var config = CommentedFileConfig.builder(template).sync().build()) {
                    config.load();
                    for (int i = 0; i < options.size(); i++) {
                        Object value = config.get(options.get(i).getPath());
                        if (value instanceof Boolean enabled) toggles[i] = enabled;
                    }
                    Object minimum = config.get(GamblingConfig.MIN.getPath());
                    Object maximum = config.get(GamblingConfig.MAX.getPath());
                    if (minimum instanceof Number n) min = UsdtAmounts.input(n.longValue());
                    if (maximum instanceof Number n) max = UsdtAmounts.input(n.longValue());
                    readRealty(RealtyAccessSettings.readTemplate(config));
                    miningRate=MiningPayoutSettings.readTemplate(config).toPlainString();
                    miningEnabled=MiningPayoutSettings.templateEnabled(config);
                } catch (RuntimeException error) {
                    problem = label("io_error");
                    LogUtils.getLogger().warn("Could not read gambling defaults", error);
                }
            }
        }
    }

    private static List<ModConfigSpec.BooleanValue> serverToggles() {
        var choices = new ArrayList<ModConfigSpec.BooleanValue>(REALTY_APP_INDEX + 1);
        choices.add(GamblingConfig.LAPTOP_APP);
        choices.addAll(GamblingConfig.gameToggles());
        choices.add(GamblingConfig.PUBLIC_GUI);
        choices.add(com.sss.cryptoexchange.ExchangeConfig.LIVE_CRYPTO);
        choices.add(RealtyAccessSettings.FEE_ENABLED);
        choices.add(RealtyAccessSettings.APP_ENABLED);
        choices.add(com.sss.cryptoeconomy.AchievementSettings.configValue());
        return List.copyOf(choices);
    }

    private static Component label(String key, Object... args) {
        return Component.translatable("gambling.config." + key, args);
    }

    private static String defaultWagerText(boolean upper) {
        return UsdtAmounts.input((upper ? GamblingConfig.MAX : GamblingConfig.MIN).getDefault());
    }

    @Override protected void init() { rebuild(); }

    @Override public void tick() {
        super.tick();
        // Vanilla ValidatedEditBox now derives cursor blinking from time during rendering.
        if (!resetWhenReady || loading) return;
        resetWhenReady = false;
        // The picker already confirmed intent; load successfully before changing anything.
        if (remote || problem != null) return;
        for (int i = 0; i < options.size(); i++) toggles[i] = options.get(i).getDefault();
        min = defaultWagerText(false);
        max = defaultWagerText(true);
        readRealty(RealtyAccessSettings.defaults());
        miningRate=MiningPayoutSettings.DEFAULT.toPlainString();
        miningEnabled=true;
        rebuild();
        save();
    }

    private boolean serverSettingsVisible() { return !remote && !loading; }
    private int bottom() { return height - (serverSettingsVisible() ? 58 : 36); }

    private int lineWidth() { return Math.max(1, contentWidth - 7); }
    private int maxScroll() { return Math.max(0, CONTENT_HEIGHT - Math.max(0, bottom() - TOP)); }

    private void rebuild() {
        clearWidgets();
        scrollWidgets.clear();
        draggingScrollbar = false;
        setFocused(null);
        left = Math.max(8, (width - 360) / 2);
        contentWidth = width - 2 * left;
        scroll = Mth.clamp(scroll, 0, maxScroll());
        scrollPosition.snap(Mth.clamp(renderedScroll, 0, maxScroll()));
        renderedScroll = scrollPosition.first();
        save = null;
        int footerWidth = Math.max(1, Math.min(serverSettingsVisible()
                ? Math.max(114, Math.max(font.width(label("save")), font.width(Component.translatable("gui.back"))) + 12)
                : 114, width / 2 - 9));
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), button -> onClose())
                .bounds(width / 2 + 3, height - 27, footerWidth, 20).build());
        if (!serverSettingsVisible()) return;
        save = addRenderableWidget(Button.builder(label("save"), button -> save())
                .bounds(width / 2 - footerWidth - 3, height - 27, footerWidth, 20).build());
        for (int i = 0; i < toggles.length; i++) {
            int index = i, row = toggleRow(i);
            var toggle = addScrollWidget(row, Button.builder(toggleText(i), button -> {
                toggles[index] = !toggles[index];
                button.setMessage(toggleText(index));
            }).createNarration(ignored -> Component.translatable("options.generic_value", toggleName(index), toggleText(index)))
                    .bounds(toggleX(), rowY(row), toggleWidth(), 20).build());
            toggle.setTooltip(Tooltip.create(toggleHint(i)));
        }
        limitField(WAGERS_ROW + 1, false);
        limitField(WAGERS_ROW + 2, true);
        for (var field : RealtyInput.values()) realtyField(field);
        int row=MINING_ROW+1;
        var toggle=addScrollWidget(row,Button.builder(miningToggle(),button->{
            miningEnabled=!miningEnabled;button.setMessage(miningToggle());
        }).createNarration(unused->Component.translatable("options.generic_value",label("mining_enabled"),miningToggle()))
                .bounds(toggleX(),rowY(row),toggleWidth(),20).build());
        toggle.setTooltip(Tooltip.create(label("mining_enabled_hint")));
        numericField(MINING_ROW+2,label("mining_multiplier"),miningRate,MiningPayoutSettings.DEFAULT.toPlainString(),
                label("mining_multiplier_hint"),value->miningRate=value,value->MiningPayoutSettings.parse(value)!=null);
        positionScrollWidgets();
        validate();
    }

    private <T extends AbstractWidget> T addScrollWidget(int row, T widget) {
        scrollWidgets.add(new ScrollWidget(widget, row));
        return addRenderableWidget(widget);
    }

    private void positionScrollWidgets() {
        for (var entry : scrollWidgets) {
            var widget = entry.widget();
            widget.setY(rowY(entry.row()));
            widget.visible = rowVisible(entry.row());
            if (!widget.visible && getFocused() == widget) setFocused(null);
        }
    }

    private void updateScrollPosition(long now) {
        if (!serverSettingsVisible()) return;
        scrollPosition.update(scroll, maxScroll(), now);
        int next = (int)Math.round(scrollPosition.position());
        if (next != renderedScroll) {
            renderedScroll = next;
            positionScrollWidgets();
        }
    }

    private Component toggleText(int index) {
        boolean enabled = toggles[index];
        return Component.translatable(enabled ? "options.on" : "options.off")
                .withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.RED);
    }

    private Component miningToggle(){
        return Component.translatable(miningEnabled?"options.on":"options.off")
                .withStyle(miningEnabled?ChatFormatting.GREEN:ChatFormatting.RED);
    }

    private static Component toggleName(int index) {
        if (index == MASTER_INDEX) return Component.translatable("gambling.open");
        if (index == PUBLIC_INDEX) return label("public");
        if (index == LIVE_CRYPTO_INDEX) return label("live_crypto");
        if(index==ACHIEVEMENT_INDEX)return label("achievements_enabled");
        if (index == REALTY_APP_INDEX) return label("realty_app_enabled");
        if (index == REALTY_FEE_INDEX) return label("realty_access_fee");
        return Component.translatable("gambling." + GAMES[index - FIRST_GAME_INDEX]);
    }

    private static Component toggleHint(int index) {
        if(index==ACHIEVEMENT_INDEX)return label("achievements_hint");
        if (index == REALTY_APP_INDEX) return label("realty_app_enabled_hint");
        if (index == REALTY_FEE_INDEX) return label("realty_access_fee_toggle_hint");
        return label(index == MASTER_INDEX ? "laptop_app_hint" :
                index == PUBLIC_INDEX ? "public_hint" : index == LIVE_CRYPTO_INDEX ? "live_crypto_hint" : "toggle_hint");
    }

    private static int toggleRow(int index) {
        if(index==ACHIEVEMENT_INDEX)return ACHIEVEMENT_ROW+1;
        if (index == REALTY_APP_INDEX) return REALTY_ROW + 1;
        if (index == REALTY_FEE_INDEX) return REALTY_ROW + 2;
        if (index == LIVE_CRYPTO_INDEX) return ACCESS_ROW + 2;
        if (index == PUBLIC_INDEX) return ACCESS_ROW + 1;
        return index + 1;
    }
    private int toggleWidth() { return Math.max(12, Math.min(92, (contentWidth - 7) / 3)); }
    private int toggleX() { return left + contentWidth - 7 - toggleWidth(); }

    private int rowY(int row) {
        int gaps = (row >= ACCESS_ROW ? SECTION_GAP : 0) + (row >= WAGERS_ROW ? SECTION_GAP : 0)
                + (row >= REALTY_ROW ? SECTION_GAP : 0) + (row >= MINING_ROW ? SECTION_GAP : 0)+(row>=ACHIEVEMENT_ROW?SECTION_GAP:0);
        return TOP + row * ROW + gaps - renderedScroll;
    }
    private boolean rowVisible(int row) { return rowY(row) >= TOP && rowY(row) + 20 <= bottom(); }

    private void limitField(int row, boolean upper) {
        Component name = label(upper ? "maximum" : "minimum");
        int fieldX = left + Math.min(contentWidth / 3, font.width(name) + 6);
        int resetWidth = Math.max(44, Math.min(contentWidth / 3, font.width(label("reset")) + 12));
        int resetX = left + contentWidth - 7 - resetWidth;
        var field = new ValidatedEditBox(font, fieldX, rowY(row), Math.max(12, resetX - fieldX - 5), 20, name);
        field.setBordered(true);
        field.setMaxLength(128);
        field.setFilter(value -> NumericInput.accepts(value, false));
        field.setValue(upper ? max : min);
        field.setResponder(value -> {
            if (upper) max = value;
            else min = value;
            validate();
        });
        field.setTooltip(Tooltip.create(label("limit_hint")));
        addScrollWidget(row, field);
        addScrollWidget(row, Button.builder(label("reset"), button -> field.setValue(defaultWagerText(upper)))
                .bounds(resetX, rowY(row), resetWidth, 20).build());
    }

    private void realtyField(RealtyInput kind) {
        numericField(kind.row(),label(kind.key),realtyValues[kind.ordinal()],kind.value(RealtyAccessSettings.defaults()),
                kind.rangeHint(),value->realtyValues[kind.ordinal()]=value,value->kind.parse(value)>0);
    }

    private void numericField(int row,Component name,String current,String defaultValue,Component hint,
            java.util.function.Consumer<String> edit,java.util.function.Predicate<String> validValue){
        int fieldX = left + Math.max(12, contentWidth * 50 / 100);
        int resetWidth = Math.max(36, Math.min(contentWidth / 4, font.width(label("reset")) + 12));
        int resetX = left + contentWidth - 7 - resetWidth;
        var field = new ValidatedEditBox(font, fieldX, rowY(row), Math.max(1, resetX - fieldX - 5), 20, name);
        field.setMaxLength(32);
        field.setFilter(value -> NumericInput.accepts(value, false));
        field.setValue(current);
        field.setResponder(value -> {
            edit.accept(value);
            field.setTextColor(validValue.test(value) ? 0xffe0e0e0 : 0xffff7e76);
            validate();
        });
        field.setTextColor(validValue.test(field.getValue()) ? 0xffe0e0e0 : 0xffff7e76);
        field.setTooltip(Tooltip.create(hint));
        addScrollWidget(row, field);
        Button reset = addScrollWidget(row, Button.builder(label("reset"),
                button -> field.setValue(defaultValue))
                .bounds(resetX, rowY(row), resetWidth, 20).build());
        reset.setTooltip(Tooltip.create(label("reset_tooltip")));
    }

    private boolean valid() {
        return GamblingConfig.validWagerLimits(UsdtAmounts.parse(min), UsdtAmounts.parse(max));
    }

    private void validate() {
        if (save != null) save.active = !saving && problem == null && valid() && realtyDraft() != null && MiningPayoutSettings.parse(miningRate)!=null;
    }

    private void save() {
        if (remote || saving || !valid()) return;
        var realty = realtyDraft();
        var mining=MiningPayoutSettings.parse(miningRate);
        if (realty == null || mining==null) return;
        boolean enableMining=miningEnabled;
        long minimum = UsdtAmounts.parse(min), maximum = UsdtAmounts.parse(max);
        boolean[] selected = toggles.clone();
        if (server != null) {
            saving = true;
            validate();
            Minecraft client = minecraft;
            server.execute(() -> {
                try {
                    // The world uses this same spec for command changes and for all wager checks.
                    if (client.getSingleplayerServer() != server) throw new IllegalStateException("World closed");
                    GamblingConfig.setWagerLimits(minimum, maximum);
                    boolean accessChanged=GamblingConfig.PUBLIC_GUI.get()!=selected[PUBLIC_INDEX];
                    for (int i = 0; i < selected.length; i++)
                        if (i != LIVE_CRYPTO_INDEX && i != REALTY_FEE_INDEX && i != REALTY_APP_INDEX) options.get(i).set(selected[i]);
                    if(accessChanged)for(var player:server.getPlayerList().getPlayers())server.getCommands().sendCommands(player);
                    com.sss.cryptoexchange.economy.EconomyLifecycle.changeConfig(server, selected[LIVE_CRYPTO_INDEX], realty,mining,enableMining)
                            .whenComplete((unused,error)->client.execute(()->{
                                if(client.gui.screen()!=this)return;
                                if(error==null)onClose();
                                else{
                                    saving=false;
                                    problem=label("io_error");
                                    validate();
                                }
                            }));
                } catch (RuntimeException error) {
                    LogUtils.getLogger().warn("Could not save gambling world configuration", error);
                    client.execute(() -> {
                        saving = false;
                        problem = label("io_error");
                        validate();
                    });
                }
            });
            return;
        }
        try {
            com.sss.cryptoeconomy.ConfigMigration.safeConfigDirectory(template.getParent().getParent());
            if(Files.exists(template,java.nio.file.LinkOption.NOFOLLOW_LINKS) && !Files.isRegularFile(template,java.nio.file.LinkOption.NOFOLLOW_LINKS))throw new java.io.IOException("Unsafe Crypto Economy template");
            Files.createDirectories(template.getParent());
            try (var config = CommentedFileConfig.builder(template).sync().build()) {
                config.load();
                config.set(GamblingConfig.MIN.getPath(), minimum);
                config.set(GamblingConfig.MAX.getPath(), maximum);
                for (int i = 0; i < selected.length; i++)
                    if (i != REALTY_FEE_INDEX && i != REALTY_APP_INDEX) config.set(options.get(i).getPath(), selected[i]);
                RealtyAccessSettings.writeTemplate(config, realty);
                MiningPayoutSettings.writeTemplate(config,mining);
                MiningPayoutSettings.writeEnabled(config,enableMining);
                config.save();
            }
            onClose();
        } catch (RuntimeException | IOException error) {
            LogUtils.getLogger().warn("Could not save gambling defaults", error);
            problem = label("io_error");
            validate();
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontalAmount, double amount) {
        if (!serverSettingsVisible() || amount == 0 || y < TOP || y >= bottom() || maxScroll() == 0)
            return super.mouseScrolled(x, y, horizontalAmount, amount);
        int step = Math.max(1, Math.min(ROW, bottom() - TOP - 19));
        scroll = Mth.clamp(scroll - (int) Math.signum(amount) * step, 0, maxScroll());
        return true;
    }

    private int scrollbarX() { return left + contentWidth - 7; }

    private int thumbHeight(int visible) {
        return Math.min(visible, Math.max(8, visible * visible / CONTENT_HEIGHT));
    }

    private int thumbOffset(int visible, int thumb, int maximum) {
        return (int)Math.round((visible - thumb) * scrollPosition.position() / Math.max(1, maximum));
    }

    private boolean scrollbarHit(double x, double y) {
        return serverSettingsVisible() && maxScroll() > 0 && bottom() > TOP
                && x >= scrollbarX() && x < left + contentWidth && y >= TOP && y < bottom();
    }

    private void dragScrollbar(double mouseY) {
        int visible = bottom() - TOP, maximum = maxScroll();
        int travel = visible - thumbHeight(visible);
        if (maximum <= 0 || travel <= 0) return;
        scroll = Mth.clamp((int)Math.round(maximum * (mouseY - TOP - scrollbarGrab) / travel), 0, maximum);
        scrollPosition.snap(scroll);
        updateScrollPosition(System.nanoTime());
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent ceInput, boolean ceDouble) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if (button == 0 && scrollbarHit(x, y)) {
            int visible = bottom() - TOP, thumb = thumbHeight(visible);
            int thumbTop = TOP + thumbOffset(visible, thumb, maxScroll());
            scrollbarGrab = y >= thumbTop && y < thumbTop + thumb ? y - thumbTop : thumb / 2.0;
            draggingScrollbar = true;
            dragScrollbar(y);
            return true;
        }
        return super.mouseClicked(ceInput,ceDouble);
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent ceInput, double dx, double dy) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if (button == 0 && draggingScrollbar) {
            dragScrollbar(y);
            return true;
        }
        return super.mouseDragged(ceInput,dx,dy);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent ceInput) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if (button == 0 && draggingScrollbar) {
            draggingScrollbar = false;
            return true;
        }
        return super.mouseReleased(ceInput);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float partial) {
        updateScrollPosition(System.nanoTime());
        GamblingConfigPicker.centerHeading(g, font, title, 8, width - 16, 10, 0xffffff);
        Component scope = label(remote ? "remote" : loading ? "loading" : server != null ? "world" : "defaults");
        g.centeredText(font,font.plainSubstrByWidth(scope.getString(), width - 16),width / 2,24,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(0xcacaca));
        if (serverSettingsVisible()) {
            heading(g, 0, label("games"));
            heading(g, ACCESS_ROW, label("access"));
            heading(g, WAGERS_ROW, label("wagers"));
            heading(g, REALTY_ROW, label("realty"));
            heading(g, MINING_ROW,label("mining"));
            heading(g,ACHIEVEMENT_ROW,label("achievements"));
            drawRowLabel(g,MINING_ROW+1,label("mining_enabled"),toggleX()-left-6);
            drawRowLabel(g,MINING_ROW+2,label("mining_multiplier"),contentWidth/2-5);
            for (var field : RealtyInput.values())
                drawRowLabel(g,field.row(),label(field.key),contentWidth/2-5);
            int labelWidth = toggleX() - left - 6;
            for (int i = 0; i < toggles.length; i++)
                drawRowLabel(g,toggleRow(i),toggleName(i),labelWidth);
            drawRowLabel(g,WAGERS_ROW+1,label("minimum"),contentWidth/3-3);
            drawRowLabel(g,WAGERS_ROW+2,label("maximum"),contentWidth/3-3);
            if (rowVisible(WAGERS_ROW + 3)) g.text(font,font.plainSubstrByWidth(label("unlimited").getString(), lineWidth()),left,rowY(WAGERS_ROW + 3),com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(0xcacaca));
            Component note = problem != null ? problem : !valid() ? label("invalid")
                    : realtyDraft() == null ? label("realty_invalid") : MiningPayoutSettings.parse(miningRate)==null?label("mining_multiplier_hint"):null;
            if (note != null) {
                var lines = font.split(note, Math.max(1, width - 16));
                for (int i = 0; i < Math.min(3, lines.size()); i++) {
                    g.text(font,lines.get(i),8,bottom() + 2 + i * font.lineHeight,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(0xffffb95b));
                }
            }
        }
        int visible = bottom() - TOP;
        int maxScroll = maxScroll();
        if (serverSettingsVisible() && visible > 0 && maxScroll > 0) {
            int thumb = thumbHeight(visible);
            int offset = thumbOffset(visible, thumb, maxScroll);
            com.sss.cryptoeconomy.client.EconomyScrollbar.draw(g,GamblingTheme.economyPalette(null),scrollbarX(),TOP,7,visible,TOP + offset,thumb,draggingScrollbar);
        }
        // Screen.render would render/blur the background a second time in 1.21.1.
        for (var widget : renderables) widget.extractRenderState(g, x, y, partial);
    }

    /** Keep labels on the same row and font, but wrap long translations before the field. */
    private void drawRowLabel(GuiGraphicsExtractor g,int row,Component name,int available) {
        if(!rowVisible(row))return;
        int max=Math.max(1,available);
        if(font.width(name)<=max){
            g.text(font,name,left,rowY(row)+(20-font.lineHeight)/2,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(0xffffff));
            return;
        }
        var lines=font.split(name,max);
        if(lines.size()<=2 && lines.size()*font.lineHeight<=20){
            int y=rowY(row)+(20-lines.size()*font.lineHeight)/2;
            for(var line:lines){g.text(font,line,left,y,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(0xffffff));y+=font.lineHeight;}
            return;
        }
        // Extremely narrow windows cannot fit even two lines; indicate truncation.
        int ellipsis=font.width("…");
        if(max>=ellipsis)g.text(font,font.plainSubstrByWidth(name.getString(),max-ellipsis)+"…",left,rowY(row)+(20-font.lineHeight)/2,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(0xffffff));
    }

    private void heading(GuiGraphicsExtractor g, int row, Component name) {
        if (!rowVisible(row)) return;
        int y = rowY(row);
        GamblingConfigPicker.centerHeading(g, font, name, left, lineWidth(), y + 3, 0xffeeeeee);
        g.fill(left, y + 17, left + lineWidth(), y + 18, RULE_COLOR);
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent ceInput){
        boolean inventory=com.sss.cryptoeconomy.client.MenuCloseKeys.inventory(minecraft,ceInput);
        boolean textFocused=com.sss.cryptoeconomy.client.MenuCloseKeys.textFocused(this);
        if(ceInput.key()==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE||inventory&&!textFocused){
            if(com.sss.cryptoeconomy.client.MenuCloseKeys.accept(ceInput.key()))onClose();
            return true;
        }
        boolean handled=super.keyPressed(ceInput);
        return handled||inventory&&textFocused;
    }
    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
