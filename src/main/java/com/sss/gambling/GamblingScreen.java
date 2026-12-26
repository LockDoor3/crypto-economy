package com.sss.gambling;

import com.sss.cryptoeconomy.LaptopGamblingMenu;
import com.sss.cryptoeconomy.LaptopOrigin;
import com.sss.cryptoeconomy.LaptopLayoutGrid;

import com.sss.cryptoeconomy.client.EconomyStyle;

import java.math.BigInteger;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.util.Util;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import com.sss.cryptoeconomy.client.ValidatedEditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.common.ModConfigSpec;

import static com.sss.gambling.GamblingNetwork.*;
import static com.sss.gambling.GamblingTheme.*;

class GamblingScreen extends Screen implements com.sss.cryptoeconomy.client.UiEditBridge.Page, com.sss.cryptoeconomy.client.ShopIconResolution{
    private final com.sss.cryptoeconomy.client.MenuNavigationPress menuNavigation = new com.sss.cryptoeconomy.client.MenuNavigationPress(
            () -> minecraft != null && minecraft.gui.screen() == this && menuPresent() && !com.sss.cryptoeconomy.client.UiEditBridge.previewing(this));
    private int rouletteDuration = SpinAnimation.NORMAL_MS;
    private static final int HISTORY_ROW = 22;
    private static final int SHORT_NUMERIC_INPUT_LENGTH = 24;
    private int upgradeDuration = SpinAnimation.NORMAL_MS;
    private static final int UPGRADE_RESULT_HOLD = 1600;
    private static final long CASE_SPIN_SOUND_INTERVAL_MS = 70;
    private static final String[] UPGRADE_GRADES = {"very_low", "low", "medium", "high", "very_high"};
    private static final int ROULETTE_POCKETS = 37;
    private static final int CRASH_INITIAL_CEILING = 4;
    private static final int[] CRASH_GRID_STEPS = {1, 2, 5, 10, 20, 25, 50, 100, 200, 250};
    private static final String[] SECTIONS = {"home", "crash", "roulette", "upgrader", "mines", "cases", "slots", "lottery", "plinko", "history", "stats", "settings"};
    private static final String[] CHOICES = {"red", "black", "zero", "dozen.first", "dozen.second", "dozen.third"};
    private static final int[] UPGRADE_PRESETS = {15, 20, 50, 100};
    private static final int[] CHANCES = {30, 50, 70}, AUTO_PRESETS = {120, 150, 200, 500, 1000};
    private static final int[] MINE_PRESETS = {1, 3, 5, 10}, MINE_INTERVALS = {1000, 750, 500};
    private static final String[] MINE_SPEEDS = {"slow", "normal", "fast"};
    private static final int ACTION_HEIGHT = 24, ACTION_INSET = 6;
    private static final int RANDOM_TILE_HEIGHT = 22;
    private static final int HISTORY = 9, STATS = 10, SETTINGS = 11;
    private final int menuId;
    private final LaptopGamblingMenu laptopMenu;
    private boolean returnToLaptop, homeRequestSent;
    private int lastLaptopDisplayButton=-1;
    private long closing, changed = Util.getMillis(), polled, received, sent, balanceAt;
    private BigInteger balanceFrom = BigInteger.ZERO, balanceTo = BigInteger.ZERO;
    private final BalanceDisplay balanceDisplay = new BalanceDisplay();
    private GamblingLayout layout;
    private GamblingLayout.Transition resizeTransition;
    private GamblingButton closeButton, fullscreenButton;
    private boolean initialized;
    private boolean balanceHovered;
    private int panX, panY;
    private BigInteger balanceTooltipValue;
    private int balanceTooltipWidth;
    private List<FormattedCharSequence> balanceTooltipLines = List.of();
    private int section, choice, scroll;
    private int homeInfoGame, displayedGames, displayedContinuation;
    private List<GamblingButton> homeInformation = List.of();
    private HomeInfoLayout homeInfoLayout;
    private int x, y, w, h, side, body, bodyWidth, bottom;
    private String wagerText = "", targetText = "", autoDraft, message = "";
    private State state;
    private State visible;
    private final RoundReveal roundReveal = new RoundReveal();
    private CrashPlayback crashPlayback;
    private final BigWinParticles bigWinParticles = new BigWinParticles();
    private final BigWinParticles achievementWinParticles=new BigWinParticles();
    private boolean settingsWinPerk;
    private static boolean winAchievement(){return com.sss.cryptoeconomy.AchievementClientState.hasNetherite(com.sss.cryptoeconomy.achievement.AchievementRules.Category.GAMBLING);}
    private static boolean achievementEffects(){return winAchievement()&&GamblingConfig.NETHERITE_WIN_EFFECTS.get();}
    private List<Result> historyByTime = List.of();
    private List<Result> filteredHistorySource, filteredHistoryRows=List.of();
    private int filteredGame, filteredLotteryTab;
    private SimpleSoundInstance resultSound;
    private SimpleSoundInstance caseSpinSound;
    private long caseSpinSoundAt = -1;
    private final ResultGlowAnimation resultGlow = new ResultGlowAnimation();
    private ValidatedEditBox wager, target;
    private ValidatedEditBox autoField;
    // Coalesce continuous slider/text edits, including exits without mouse release or a bet.
    private boolean clientPreferenceDirty;

    private void changePreference(ModConfigSpec.IntValue option, int value) {
        if (option.get() == value) return;
        option.set(value);
        clientPreferenceDirty = true;
    }

    private void flushPreferences() {
        if (!clientPreferenceDirty) return;
        try {
            GamblingConfig.saveClient();
            clientPreferenceDirty = false;
        } catch (RuntimeException error) {
            com.mojang.logging.LogUtils.getLogger().warn("Could not save edited Crypto Economy client preferences", error);
        }
    }
    private GamblingButton play;
    private GamblingButton autoToggle;
    private final MineAutoOpen mineAuto = new MineAutoOpen();
    private ValidatedEditBox mineOpenField;
    private GamblingButton mineOpenToggle, mineOpenAction, mineRandomButton;
    private final GamblingButton[] mineOpenPresets = new GamblingButton[MINE_PRESETS.length];
    private final GamblingButton[] mineOpenSpeeds = new GamblingButton[MINE_SPEEDS.length];
    private boolean mineOpenEnabled;
    private String mineOpenCount = "3";
    private int mineOpenSpeed = 1;
    private long mineVisualReadyAt;
    private BetAmountControl betAmount;
    private final GamblingButton[] filters = new GamblingButton[PLINKO + 1];
    private final GamblingButton[] chanceButtons = new GamblingButton[CHANCES.length];
    private final GamblingButton[] upgradeButtons = new GamblingButton[UPGRADE_PRESETS.length];
    private final GamblingButton[] rouletteChoices = new GamblingButton[CHOICES.length];
    private final GamblingButton[] autoButtons = new GamblingButton[AUTO_PRESETS.length];
    private int selectedChance = -1;
    private final GamblingButton[] mineTiles = new GamblingButton[GamblingRules.MINE_CELLS];
    private final GamblingButton[] navigation = new GamblingButton[SECTIONS.length];
    private static final int GAME_FRAME_TOP = 34, GAME_BODY_TOP = 58, GAME_INSET = 8;
    private static final int HISTORY_SHORTCUT_SIZE = 17, HISTORY_HEADER_GAP = 4;
    private final RoundHistoryBar roundHistory = new RoundHistoryBar();

    private int centeredGameHeaderY(int controlHeight) {
        return centeredGameHeaderY(y, controlHeight);
    }

    private static int centeredGameHeaderY(int windowY, int controlHeight) {
        return windowY + GAME_FRAME_TOP + (GAME_BODY_TOP - GAME_FRAME_TOP - controlHeight) / 2;
    }

    static int sectionTitleY(int section, int windowY) {
        return section >= CRASH && section <= PLINKO
                ? centeredGameHeaderY(windowY, RoundHistoryBar.HEIGHT) + 4
                : windowY + 44;
    }

    private int gameHistoryShortcutX() {
        return body + bodyWidth - GAME_INSET - HISTORY_SHORTCUT_SIZE;
    }
    private final SlotsView slotsView = new SlotsView();
    private final SlotsStatsView slotsStats = new SlotsStatsView();
    private final LotteryView lottery = new LotteryView();
    private final LotteryPanels lotteryStats = new LotteryPanels();
    private GamblingButton lotteryAuto, lotteryType, lotteryPaytable;
    private int lotteryStatsTab, lotteryHistoryTab;
    private final PlinkoView plinko = new PlinkoView();
    private RowsSlider plinkoSlider;
    private GamblingButton plinkoPrevious, plinkoNext, plinkoMass;
    private ValidatedEditBox plinkoPurchase;
    private String plinkoWagerText = "";
    private int purchaseRows, purchaseDifficulty;

    private String lotteryWagerText = UsdtAmounts.input(1000L);
    private long lotterySent;
    private GamblingButton slotsAutoButton, slotsBuyButton, slotsSpeed;
    private static final int SLOT_ACTION_HEIGHT = ACTION_HEIGHT;
    private int homeTarget;
    private long homeSelectAt;
    private long slotsSoundAt;
    private boolean slotsSoundPlaying;
    private final CasesView casesView = new CasesView();
    private final GamblingButton[] caseChoices = new GamblingButton[CasesRules.Difficulty.ALL.size()];
    private GamblingButton animationSpeed;
    private CasesRules.Difficulty caseDifficulty = CasesRules.Difficulty.EASY;
    private int requestedCaseDuration, rouletteSoundStep, upgradeSoundStep;
    private boolean caseDrops, caseWasLocked, crashPlaybackWasLocked, crashSkipButton;
    private int previousSection;
    private int historyFilter;
    private int statsFilter, casesStatsTab, detailsStatsScroll, detailsStatsMaxScroll;
    private int settingsScroll, settingsExtent, casesQualityHeading;
    private int settingsBaseWidth, settingsBaseExtent, qualityOffset;
    private final List<SettingRow> settingsRows = new ArrayList<>();

    private static final class SettingRow {
        final AbstractWidget control;
        final Component note;
        final int horizontal, span, gap, vertical, originalLines;
        int wrapAt;
        List<FormattedCharSequence> lines;

        SettingRow(AbstractWidget control, Component note, int horizontal, int span, int gap, int vertical,
                   List<FormattedCharSequence> lines) {
            this.control = control;
            this.note = note;
            this.horizontal = horizontal;
            this.span = span;
            this.gap = gap;
            this.vertical = vertical;
            this.lines = lines;
            originalLines = lines.size();
            wrapAt = control.getWidth();
        }
    }
    private float navIndicatorY = Float.NaN, navIndicatorFrom;
    private static final int NUMBER_BADGE_PAD = 2, NUMBER_BADGE_GAP = 3;
    private List<FormattedCharSequence> tooltipLines = List.of();
    private RouletteTooltipBadge rouletteTooltipBadge;
    private record RouletteTooltipBadge(int row, int number) {
        String text() { return Integer.toString(number); }
    }
    private ClientTooltipPositioner tooltipPositioner = DefaultTooltipPositioner.INSTANCE;
    private boolean tooltipFromFocus;
    private CasesTooltip casesTooltip;
    private int mineCount = 3;
    private MineSlider mineSlider;
    private HistorySlider historySlider;
    private Result lastCrash;
    private double rouletteSpinFrom, rouletteSpinTo, rouletteRestRotation;
    private long rouletteSpinAt;
    private Result rouletteCard;
    private long rouletteShownAt, rouletteHiddenAt;
    private long upgradeSpinAt;
    private long dialFrame, crashFrame, crashColorAt;
    private double upgradeChanceAtBet, dialChance, dialPointer = 0.5, spinFrom, spinTo;
    private boolean upgradeWon, crashWasRunning;
    private double crashVisual = 100, crashCeiling = CRASH_INITIAL_CEILING;
    private int crashColorFrom = palette().accentText(), crashColorTo = crashColorFrom;

    GamblingScreen(int menuId) { this(menuId, null); }

    GamblingScreen(int menuId, LaptopGamblingMenu laptopMenu) {
        this(menuId, laptopMenu, 0);
    }

    GamblingScreen(int menuId, LaptopGamblingMenu laptopMenu, int initialSection) {
        super(t("open"));
        this.section = this.previousSection = initialSection;
        this.menuId = menuId;
        this.laptopMenu = laptopMenu;
    }

    int selectedSection() { return section; }

    int headerSublineY() { return y + 22; }

    long actionPresentationDelay(long now) { return slotsView.delay(now); }

    boolean idleForContextSwitch() {
        long now = Util.getMillis();
        return closing == 0 && sent == 0 && roundReveal.pending() == null && !running()
                && !mineBoard().active() && !casesView.locked(now) && !caseDrops && !plinkoDialogVisible()
                && !plinko.busy(now) && !slotsView.active() && !slotsView.modal(now) && !slotsView.locked(now)
                && !lottery.active() && !lottery.modal() && !lottery.busy(now);
    }

    Limits currentLimits() { return state == null ? null : state.limits(); }

    void dispatch(Request request) { GamblingNetwork.request(request); }

    void acceptRemote(State incoming) { accept(incoming); }

    boolean menuPresent() {
        return minecraft.player != null && minecraft.player.containerMenu ==
                (laptopMenu == null ? minecraft.player.inventoryMenu : laptopMenu);
    }

    private static Component t(String key, Object... values) {
        return Component.translatable("gambling." + key, values);
    }

    @Override
    protected void init() {
        menuNavigation.cancel();
        resizeTransition = null;
        applyLayout(GamblingLayout.target(width, height, fullscreen()));
        rebuild();
        if (!initialized) {
            initialized = true;
            request(STATUS);
        }
    }

    private static boolean fullscreen() { return GamblingConfig.FULLSCREEN_UI.get(); }

    private void applyLayout(GamblingLayout next) {
        layout = next;
        w = Math.max(GamblingLayout.MIN_CONTENT_WIDTH, next.width());
        h = Math.max(GamblingLayout.MIN_CONTENT_HEIGHT, next.height());
        panX = Math.min(panX, w - next.width());
        panY = Math.min(panY, h - next.height());
        x = next.x() - panX;
        y = next.y() - panY;
        side = next.sidebar();
        body = x + side + 2 * GAP;
        bodyWidth = x + w - GAP - body;
        bottom = y + h - 14;
    }

    private boolean compactViewport() { return w > layout.width() || h > layout.height(); }

    private boolean insideViewport(double mx, double my) {
        return mx >= layout.x() && mx < layout.x() + layout.width()
                && my >= layout.y() && my < layout.y() + layout.height();
    }

    private boolean panViewport(double mx, double my, double wheel) {
        if (!compactViewport() || !insideViewport(mx, my) || wheel == 0) return false;
        int oldX = x, oldY = y, step = -24 * (int) Math.signum(wheel);
        boolean horizontal = net.minecraft.client.Minecraft.getInstance().hasShiftDown() && w > layout.width() || h == layout.height();
        boolean ownScroll = section == SETTINGS || section == HISTORY || section == STATS;
        if (ownScroll && !net.minecraft.client.Minecraft.getInstance().hasShiftDown() && mx >= body) return false;
        if (horizontal) panX = Math.max(0, Math.min(w - layout.width(), panX + step));
        else panY = Math.max(0, Math.min(h - layout.height(), panY + step));
        applyLayout(layout);
        for (var child : children()) {
            if (child instanceof AbstractWidget control) {
                control.setX(control.getX() + x - oldX);
                control.setY(control.getY() + y - oldY);
            }
        }
        if (section == SETTINGS) layoutSettings();
        navIndicatorY = navigation[section].getY();
        navIndicatorFrom = navIndicatorY;
        return true;
    }

    private GamblingSidebarLayout sidebarLayout() { return new GamblingSidebarLayout(x + GAP, y + 34, side, h - 42); }

    private int navigationY(int index) {
        var sidebar = sidebarLayout();
        if (index >= HISTORY) return sidebar.utilityY(index - HISTORY);
        int before = displayedGames & ((1 << Math.max(0, index - 1)) - 1);
        return sidebar.gameY(index == 0 ? 0 : 1 + Integer.bitCount(before));
    }

    private int homeInfoY() { return bottom - 55; }

    private GamblingCards.Box homeGrid() {
        int top = y + 72;
        return new GamblingCards.Box(body + 8, top, bodyWidth - 16, homeInfoY() - top - 6);
    }

    private GamblingCards.Box slotsBoard() {
        int left = body + 8, top = y + 58;
        return new GamblingCards.Box(left, top, crashControlsX() - left - 6, Math.max(50, bottom - top - 49));
    }

    private Component fullscreenLabel() {
        return t("settings.fullscreen", t(fullscreen() ? "auto.on" : "auto.off"));
    }

    private void toggleFullscreen() {
        var option = GamblingConfig.FULLSCREEN_UI;
        boolean next = !option.get();
        option.set(next);
        GamblingConfig.saveClient();
        fullscreenButton.setMessage(fullscreenLabel());
        resizeTransition = GamblingLayout.Transition.begin(layout, GamblingLayout.target(width, height, next),
                Util.getMillis(), resizeTransition != null);
    }

    private void animateLayout(long now) {
        if (resizeTransition == null) return;
        var next = resizeTransition.at(width, height, now);
        if (!next.equals(layout)) {
            applyLayout(next);
            closeButton.setX(x + w - 27);
            closeButton.setY(y + 7);
            for (int i = 0; i < navigation.length; i++) {
                var nav = navigation[i];
                nav.setX(sidebarLayout().buttonX());
                nav.setY(navigationY(i));
                nav.setWidth(sidebarLayout().buttonWidth());
                nav.setHeight(sidebarLayout().buttonHeight());
            }
            navIndicatorY = navigation[section].getY();
            layoutSettings();
        }
        if (resizeTransition.finished(now)) resizeTransition = null;
    }

    private void rebuild() {
        flushPreferences();
        if (wager != null) {
            if (lotteryType != null) lotteryWagerText = wager.getValue();
            else if (plinkoSlider != null) plinkoWagerText = wager.getValue();
            else wagerText = wager.getValue();
        }
        lotteryType = null;
        plinkoSlider = null;
        if (target != null) targetText = target.getValue();
        if (autoField != null) autoDraft = autoField.getValue();
        wager = target = null;
        autoField = null;
        mineOpenField = null;
        betAmount = null;
        play = animationSpeed = null;
        mineSlider = null;
        mineRandomButton = null;
        historySlider = null;
        settingsRows.clear();
        homeInformation = List.of();
        homeInfoLayout = null;
        clearWidgets();
        setFocused(null);
        closeButton = button(x + w - 27, y + 7, 19, 18, Component.literal("×"), false, ()->queueNavigation("close",this::onClose)).menuPress(()->menuNavigation.pressed("close"));
        closeButton.closeGlyph();
        closeButton.setTooltip(Tooltip.create(t("close")));
        var sidebar = sidebarLayout();
        for (int i = 0; i < SECTIONS.length; i++) {
            int index = i;
            int row = navigationY(i);
            var nav = button(sidebar.buttonX(), row, sidebar.buttonWidth(), sidebar.buttonHeight(),
                    t(SECTIONS[i]), section == i, () -> queueNavigation("section-"+index, () -> {
                        if (index == HISTORY) openHistory(0);
                        else select(index);
                    })).menuPress(()->menuNavigation.pressed("section-"+index));
            nav.setIcon(i);
            nav.enableHeldHoverPulse();
            nav.visible = i == 0 || i >= HISTORY || homeGameVisible(i);
            // The navigation frame gate already painted the press. Retain its release and
            // held-hover latch through the rebuild instead of starting another pulse.
            nav.inheritPress(navigation[i]);
            navigation[i] = nav;
            nav.setTooltip(Tooltip.create(t(SECTIONS[i])));
        }
        if (section == SETTINGS) buildSettings();
        if (section == 0) {
            var grid = homeGrid();
            int count = Integer.bitCount(displayedGames), cellIndex = 0;
            var information = new ArrayList<GamblingButton>(count);
            for (int game = CRASH; game <= PLINKO; game++) {
                if (!homeGameVisible(game)) continue;
                int index = game;
                var cell = GamblingCards.homeCell(grid, count, cellIndex++);
                var card = button(cell.x(), cell.y(), cell.w(), cell.h(), t(SECTIONS[game]), false, () -> {
                    if (homeTarget != 0) return;
                    homeTarget = index;
                    homeSelectAt = Util.getMillis() + 105;
                });
                card.card(game, (displayedContinuation & gameBit(game)) == 0 ? null : t("home.finish_round"));
                var info = new GamblingButton(cell.x() + 3, cell.y() + 3, 17, 15, t("home.info"), false,
                        ignored -> {
                            homeTarget = 0;
                            homeInfoGame = index;
                            setFocused(null);
                        });
                info.info(card);
                info.setTooltip(Tooltip.create(t("home.info")));
                information.add(info);
            }
            // Keep information controls above the card face. Clicks in their rectangles are intercepted first.
            for (var info : information) addRenderableWidget(info);
            homeInformation = information;
        }
        if (section == HISTORY || section == STATS) buildFilters();
        if (section == HISTORY) {
            historySlider = addRenderableWidget(new HistorySlider(body + bodyWidth - 16, historyTop(), historyRows() * HISTORY_ROW - 3));
            historySlider.sync();
        }
        if (section < CRASH || section > PLINKO) return;
        if (section == PLINKO) {
            buildPlinko();
            updatePlay();
            return;
        }
        if (section == LOTTERY) {
            buildLottery();
            updatePlay();
            return;
        }
        if (section == SLOTS) {
            buildSlots();
            updatePlay();
            return;
        }
        button(gameHistoryShortcutX(), centeredGameHeaderY(HISTORY_SHORTCUT_SIZE),
                HISTORY_SHORTCUT_SIZE, HISTORY_SHORTCUT_SIZE, Component.literal("↶"), false, () -> queueNavigation("game-history",()->openHistory(section)))
                .menuPress(()->menuNavigation.pressed("game-history")).symbolOnly().setTooltip(Tooltip.create(t("history")));
        if (section == CRASH || section == MINES) {
            int right = crashControlsX(), rightWidth = body + bodyWidth - 8 - right;
            betAmount = new BetAmountControl();
            play = button(stakeX(), actionY(), stakeWidth(), ACTION_HEIGHT, t("play"), true,
                    () -> {
                        if (section == CRASH && crashSkipButton) {
                            crashPlayback = null;
                            updatePlay();
                        } else {
                            request(section == MINES ? (mineBoard().active() ? MINE_CASH_OUT : MINES) : (running() ? CASH_OUT : CRASH));
                        }
                    });
            play.fitLabel();
            if (section == MINES) {
                buildMines(right, rightWidth);
                buildMineAutoControls();
            } else buildAutoControls();
        } else if (section == CASES) {
            buildCases();
        } else if (section == ROULETTE) {
            int right = stakeX(), rightWidth = stakeWidth();
            betAmount = new BetAmountControl();
            var wheel = rouletteLayout();
            int choiceWidth = quickWidth(wheel.choicesWidth(), ROULETTE_CHOICE_COLUMNS, ROULETTE_CHOICE_GAP);
            for (int i = 0; i < CHOICES.length; i++) {
                int index = i, column = i % ROULETTE_CHOICE_COLUMNS, row = i / ROULETTE_CHOICE_COLUMNS;
                var option = raisedButton(
                        wheel.choicesX() + quickOffset(wheel.choicesWidth(), ROULETTE_CHOICE_COLUMNS, column, ROULETTE_CHOICE_GAP),
                        wheel.choicesY() + row * (wheel.choiceHeight() + ROULETTE_CHOICE_GAP),
                        choiceWidth, wheel.choiceHeight(), t(CHOICES[i]), () -> { choice = index; updatePlay(); });

                option.framedSelection(switch (i) {
                    case 0 -> 0xff9f3045;
                    case 1 -> 0xff303137;
                    case 2 -> 0xff1d6543;
                    default -> 0;
                });
                option.fitLabel();
                option.setTooltip(Tooltip.create(t(CHOICES[i])));
                rouletteChoices[i] = option;
            }
            buildAnimationAction(right, rightWidth, ROULETTE, t("play"), () -> request(ROULETTE));
        } else {
            int right = stakeX(), room = stakeWidth();
            betAmount = new BetAmountControl();
            var shortcuts = upgradeShortcuts();
            target = input(right, shortcuts.targetY(), room, "target", targetText, false, shortcuts.targetHeight());

            for (int i = 0; i < CHANCES.length; i++) {
                int index = i;
                var label = Component.literal(CHANCES[i] + "%");
                chanceButtons[i] = raisedButton(right+quickOffset(room,3,i,LaptopLayoutGrid.GAP),shortcuts.chanceY(),
                        quickWidth(room,3,LaptopLayoutGrid.GAP), shortcuts.rowHeight(), label, () -> applyChance(index));
                chanceButtons[i].fitLabel();
                chanceButtons[i].setTooltip(Tooltip.create(t("upgrade.shortcuts.chance").copy().append(": ").append(label)));
            }
            for (int i = 0; i < UPGRADE_PRESETS.length; i++) {
                int multiplier = UPGRADE_PRESETS[i];
                String label = multiplier == 15 ? "×1.5" : "×" + multiplier / 10;
                upgradeButtons[i] = raisedButton(right+quickOffset(room,4,i,LaptopLayoutGrid.GAP),shortcuts.multiplierY(),
                        quickWidth(room,4,LaptopLayoutGrid.GAP), shortcuts.rowHeight(), Component.literal(label),
                        () -> applyUpgradePreset(multiplier));
                upgradeButtons[i].fitLabel();
                upgradeButtons[i].setTooltip(Tooltip.create(t("upgrade.shortcuts.multiplier").copy().append(": ").append(label)));
            }
            buildAnimationAction(right, room, UPGRADER, t("play"), () -> request(UPGRADER));
        }
        updatePlay();
    }

    private int actionY(){return stakeLayout().actionY();}

    private void buildCases() {
        int right = stakeX(), room = stakeWidth();
        betAmount = new BetAmountControl();
        for (var difficulty : CasesRules.Difficulty.ALL) {
            int i = difficulty.ordinal();
            var label = t(difficulty.key());
            caseChoices[i] = raisedButton(right+quickOffset(room,caseChoices.length,i,LaptopLayoutGrid.GAP),casesDifficultyY(),
                    quickWidth(room,caseChoices.length,LaptopLayoutGrid.GAP), h < 240 ? 15 : 18, label, () -> {
                        if (stakeLocked()) return;
                        caseDifficulty = difficulty;
                        updatePlay();
                    });
            caseChoices[i].fitLabel();
            caseChoices[i].setTooltip(Tooltip.create(label));
        }
        var drops = raisedButton(right, actionY() - 21, room, 17, t("cases.drops"), () -> {
            setFocused(null);
            casesView.openDrops(caseDifficulty);
            caseDrops = true;
        });
        drops.fitLabel();
        buildAnimationAction(right, room, CASES, t("cases.open"), () -> request(CASES, caseDifficulty.ordinal()));
    }

    private int casesDifficultyY() { return stakeLayout().casesDifficultyY(font.lineHeight); }

    private static ModConfigSpec.BooleanValue fastOption(int game) {
        return switch (game) {
            case CASES -> GamblingConfig.CASES_FAST;
            case ROULETTE -> GamblingConfig.ROULETTE_FAST;
            case UPGRADER -> GamblingConfig.UPGRADER_FAST;
            default -> throw new IllegalArgumentException("Invalid animation game");
        };
    }

    private static int animationDuration(int game) {
        return SpinAnimation.duration(fastOption(game).get());
    }

    private void buildAnimationAction(int left, int width, int game, Component label, Runnable action) {
        int gap = LaptopLayoutGrid.GAP;
        play = button(left, actionY(), width - ACTION_HEIGHT - gap, ACTION_HEIGHT, label, true, action);
        play.fitLabel();
        var option = fastOption(game);
        animationSpeed = button(left + width - ACTION_HEIGHT, actionY(), ACTION_HEIGHT, ACTION_HEIGHT,
                t("animation.speed"), false, () -> {
                    option.set(!option.get());
                    GamblingConfig.saveClient();
                    updateAnimationSpeed(game);
                });
        animationSpeed.lightning();
        updateAnimationSpeed(game);
    }

    private void updateAnimationSpeed(int game) {
        boolean fast = fastOption(game).get();
        animationSpeed.selected(fast);
        animationSpeed.setTooltip(Tooltip.create(t(fast ? "animation.fast" : "animation.normal")));
    }

    private static final int ROULETTE_CHOICE_HEIGHT = 26, ROULETTE_CHOICE_GAP = LaptopLayoutGrid.GAP, ROULETTE_CHOICE_COLUMNS = 3;

    private record RouletteLayout(int centerX, int centerY, int diameter, int choicesX, int choicesY,
                                  int choicesWidth, int choiceHeight) {}

    private RouletteLayout rouletteLayout() {
        int left = body + 8, panelTop = y + 58, panelWidth = crashControlsX() - left - 6;
        int centerX = left + panelWidth / 2;
        // Use two pixels of the existing bottom padding for the wider row gap, not the wheel.
        int contentTop = panelTop + 12, contentBottom = bottom - 4;
        int rows = (CHOICES.length + ROULETTE_CHOICE_COLUMNS - 1) / ROULETTE_CHOICE_COLUMNS;
        int choiceHeight = Math.min(ROULETTE_CHOICE_HEIGHT,
                23 + Math.max(0, h - GamblingLayout.MIN_CONTENT_HEIGHT) / 6);
        int buttonsHeight = rows * choiceHeight + (rows - 1) * ROULETTE_CHOICE_GAP;
        int wheelGap = 6;
        int preferredDiameter = (int) (124f * Math.min(fullscreen() ? 3.2f : 1.5f,
                Math.min(panelWidth - 8, bottom - panelTop - 8) / 150f));
        int maxDiameter = Math.max(0, contentBottom - contentTop - buttonsHeight - wheelGap);
        int diameter = Math.max(0, Math.min(preferredDiameter, maxDiameter));
        int groupTop = contentTop + (maxDiameter - diameter) / 2;
        int choicesWidth = Math.min(panelWidth - 12, Math.max(111, diameter));
        return new RouletteLayout(centerX, groupTop + diameter / 2, diameter, centerX - choicesWidth / 2,
                groupTop + diameter + wheelGap, choicesWidth, choiceHeight);
    }

    private GamblingStakeLayout.UpgraderShortcuts upgradeShortcuts(){return stakeLayout().upgrader();}

    private void buildFilters() {
        int filterWidth = bodyWidth - 16;
        boolean stats = section == STATS;
        for (int game = 0; game <= PLINKO; game++) {
            int index = game;
            var name = t(game == 0 ? "history.all" : SECTIONS[game]);
            var cell = GamblingCards.rowCell(body + 8, y + 58, filterWidth, 19, PLINKO + 1, 2, game);
            var filter = raisedButton(cell.x(), cell.y(), cell.w(), cell.h(), name, () -> {
                if (!stats) openHistory(index);
                else if (statsFilter != index) {
                    statsFilter = index;
                    detailsStatsScroll = 0;
                    if (index == SLOTS) { slotsStats.best = false; slotsStats.reset(); }
                    rebuild();
                }
            });
            filters[game] = filter;
            filter.setTooltip(Tooltip.create(name));
        }
        if (stats && statsFilter == CASES) {
            int width = bodyWidth - 16;
            String[] tabs = {"cases.stats.overview", "cases.stats.rarity", "cases.stats.difficulty"};
            for (int i = 0; i < tabs.length; i++) {
                int tab = i;
                var cell = GamblingCards.rowCell(body + 8, y + 81, width, 17, tabs.length, 2, i);
                var name = t(tabs[i]);
                var button = raisedButton(cell.x(), cell.y(), cell.w(), cell.h(), name, () -> {
                    casesStatsTab = tab;
                    detailsStatsScroll = 0;
                    rebuild();
                });
                button.selected(casesStatsTab == i);
                button.navigation(casesStatsTab == i ? 1 : 0);
                button.setTooltip(Tooltip.create(name));
            }
        } else if (stats && statsFilter == SLOTS) {
            slotsStatsToggle(y + 81, t("cases.stats.overview"), SlotsView.t("stats.best_wins"), slotsStats.best, best -> {
                slotsStats.best = best;
                slotsStats.reset();
                rebuild();
            });
            if (slotsStats.best) slotsStatsToggle(y + 102, SlotsView.t("stats.by_multiplier"),
                    SlotsView.t("stats.by_payout"), slotsStats.byPayout, byPayout -> {
                        slotsStats.byPayout = byPayout;
                        slotsStats.reset();
                        rebuild();
                    });
        }
        if (stats && statsFilter == LOTTERY || !stats && historyFilter == LOTTERY) {
            int room = bodyWidth - 16;
            int tab = stats ? lotteryStatsTab : lotteryHistoryTab;
            Component[] labels = {LotteryView.t("all"), LotteryView.name(LotteryRules.Type.LUCKY),
                LotteryView.name(LotteryRules.Type.TREASURE)};
            for (int i = 0; i < 3; i++) {
                int index = i;
                var cell = GamblingCards.rowCell(body + 8, y + 81, room, 17, labels.length, 2, i);
                var control = raisedButton(cell.x(), cell.y(), cell.w(), cell.h(), labels[i], () -> {
                    if (stats) {
                        lotteryStatsTab = index;
                        lotteryStats.reset();
                    } else lotteryHistoryTab = index;
                    scroll = 0; historyMotion.snap(0);
                    rebuild();
                });
                control.fitLabel();
                control.selected(i == tab);
                control.navigation(i == tab ? 1 : 0);
            }
        }
        updateFilters();
    }

    private void slotsStatsToggle(int top, Component left, Component right, boolean second,
                                  java.util.function.Consumer<Boolean> select) {
        int room = bodyWidth - 16;
        for (int i = 0; i < 2; i++) {
            boolean choice = i == 1;
            var cell = GamblingCards.rowCell(body + 8, top, room, 17, 2, 2, i);
            Component name = choice ? right : left;
            var button = raisedButton(cell.x(), cell.y(), cell.w(), cell.h(), name, () -> select.accept(choice));
            button.selected(second == choice);
            button.navigation(second == choice ? 1 : 0);
            button.fitLabel();
        }
    }

    private void updateFilters() {
        int selected = section == STATS ? statsFilter : historyFilter;
        for (int i = 0; i < filters.length; i++) {
            if (filters[i] != null) filters[i].selected(selected == i);
        }
    }

    private int settingsTop() { return y + 58; }
    private int settingsBottom() { return y + h - 13; }
    private int settingsMaxScroll() { return Math.max(0, settingsExtent - (settingsBottom() - settingsTop())); }

    private void buildSettings() {
        settingsWinPerk=winAchievement();
        int x = body + 8, width = Math.max(1, bodyWidth - 22), top = settingsTop();
        settingsBaseWidth = width;
        fullscreenButton = new GamblingButton(x, top, width, 19, fullscreenLabel(), false, b -> toggleFullscreen());
        fullscreenButton.raised();
        fullscreenButton.fitLabel();
        fullscreenButton.setTooltip(Tooltip.create(t("settings.fullscreen.hint")));
        addSettingRow(fullscreenButton, null, 0);
        int soundsTop=top+25;
        if(winAchievement()){
            var effects=new GamblingButton(x,soundsTop,width,20,t(GamblingConfig.NETHERITE_WIN_EFFECTS.get()?"settings.netherite_on":"settings.netherite_off"),true,b->{
                var option=GamblingConfig.NETHERITE_WIN_EFFECTS;option.set(!option.get());GamblingConfig.saveClient();
                if(!option.get())achievementWinParticles.clear();b.setMessage(t(option.get()?"settings.netherite_on":"settings.netherite_off"));
            });
            effects.raised();effects.fitLabel();addSettingRow(effects,null,0);soundsTop+=25;
        }
        var sounds = new GamblingButton(x, soundsTop, width, 20, t(GamblingConfig.RESULT_SOUNDS.get() ? "sound.on" : "sound.off"),
                true, b -> {
            var option = GamblingConfig.RESULT_SOUNDS;
            option.set(!option.get());
            if (!option.get()) stopResultSound();
            GamblingConfig.saveClient();
            b.setMessage(t(option.get() ? "sound.on" : "sound.off"));
        });
        int row = setting(sounds, "settings.sound.hint");
        row = setting(new SettingSlider(x, row, width, GamblingConfig.RESULT_VOLUME, 0, 100, "settings.volume"), "settings.volume.hint");
        qualityOffset = row - top;
        row = casesSetting(x, row + font.lineHeight + 4, width, "quality", GamblingConfig.CasesQuality.values(), GamblingConfig.CASES_QUALITY);
        settingsBaseExtent = row - top;
        layoutSettings();
    }

    private int settingsNoteStep() { return font.lineHeight + 2; }

    private SettingRow addSettingRow(AbstractWidget control, Component note, int gap) {
        var text = note == null ? List.<FormattedCharSequence>of() : font.split(note, Math.max(1, control.getWidth() - 8));
        var row = new SettingRow(addWidget(control), note, control.getX() - body - 8,
                control.getWidth() + gap, gap, control.getY() - settingsTop(), text);
        settingsRows.add(row);
        return row;
    }

    private void layoutSettings() {
        int left = body + 8, top = settingsTop(), width = Math.max(1, bodyWidth - 22);
        int delta = 0, qualityShift = 0;
        for (var row : settingsRows) {
            var control = row.control;
            int start = row.horizontal * width / settingsBaseWidth;
            int end = (row.horizontal + row.span) * width / settingsBaseWidth;
            int span = Math.max(1, end - start - row.gap);
            control.setX(left + start);
            control.setY(top + row.vertical + delta);
            control.setWidth(span);
            if (row.note != null && span != row.wrapAt) {
                row.lines = font.split(row.note, Math.max(1, span - 8));
                row.wrapAt = span;
            }
            int shift = (row.lines.size() - row.originalLines) * settingsNoteStep();
            delta += shift;
            if (row.vertical < qualityOffset) qualityShift += shift;
        }
        settingsExtent = settingsBaseExtent + delta;
        settingsScroll = Math.min(settingsScroll, settingsMaxScroll());
        casesQualityHeading = top + qualityOffset + qualityShift - settingsScroll;
        for (var row : settingsRows) {
            var control = row.control;
            control.setY(control.getY() - settingsScroll);
            control.visible = control.getY() + control.getHeight() > top && control.getY() < settingsBottom();
        }
    }

    private <E extends Enum<E>> int casesSetting(int x, int row, int width, String key, E[] values,
                                                  ModConfigSpec.EnumValue<E> option) {
        for (int i = 0; i < values.length; i++) {
            E value = values[i];
            var cell = GamblingCards.rowCell(x, row, width, 18, values.length, 3, i);
            var button = new GamblingButton(cell.x(), cell.y(), cell.w(), cell.h(),
                    t("cases.settings." + key + "." + value.name().toLowerCase(Locale.ROOT)), false, b -> {
                option.set(value);
                GamblingConfig.saveClient();
                rebuild();
            });
            button.raised();
            button.selected(option.get() == value);
            button.navigation(option.get() == value ? 1 : 0);
            button.visible = row + button.getHeight() > settingsTop() && row < settingsBottom();
            addSettingRow(button, null, i + 1 == values.length ? 0 : 3);
        }
        return row + 24;
    }

    private int setting(AbstractWidget control, String key) {
        var row = addSettingRow(control, t(key), 0);
        return control.getY() + control.getHeight() + 11 + row.lines.size() * settingsNoteStep();
    }

    private int mineRandomY() { return stakeLayout().mineRandomY(); }

    /** Shared with the board backdrop so the tile grid is centred inside the visible frame. */
    private GamblingCards.Box minesBoard() {
        int left = body + 8, top = y + 58;
        return new GamblingCards.Box(left, top, crashControlsX() - left - 6, autoY() - top - 5);
    }

    private void buildMines(int right, int rightWidth) {
        mineSlider = addRenderableWidget(new MineSlider(stakeX(), stakeLayout().nextY(), stakeWidth()));
        var random = t("mines.open_random");
        mineRandomButton = raisedButton(stakeX(), mineRandomY(), stakeWidth(), RANDOM_TILE_HEIGHT,
                random, () -> request(MINE_RANDOM, 0));
        mineRandomButton.wrapLabel();
        mineRandomButton.setTooltip(Tooltip.create(random));
        mineRandomButton.active = false;
        var board = minesBoard();
        var tiles = MinesBoardLayout.fit(board.w(), board.h(), fullscreen());
        for (int i = 0; i < mineTiles.length; i++) {
            int index = i;
            mineTiles[i] = button(board.x() + tiles.x(i), board.y() + tiles.y(i), tiles.cell(), tiles.cell(),
                    Component.empty(), false, () -> {
                        if (!mineAuto.active()) request(MINE_REVEAL, index);
                    });
        }
    }

    private final class MineSlider extends AbstractSliderButton {
        MineSlider(int x, int y, int width) {
            super(x, y, width, GamblingTheme.MINES_SLIDER_HEIGHT, Component.empty(), (mineCount - 1) / 23.0);
            updateMessage();
        }

        @Override protected void updateMessage() { setMessage(t("mines.count", mineCount)); }

        @Override protected void applyValue() {
            mineCount = 1 + (int) Math.round(value * 23);
            updateMessage();
        }

        @Override public void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"widget",getX(),getY(),getWidth(),getHeight())) {
            GamblingTheme.drawMinesSlider(g,font,getX(),getY(),width,height,getMessage(),value,active);
        
        }}

        void sync() {
            value = (mineCount - 1) / 23.0;
            updateMessage();
        }
    }

    private MineBoard mineBoard() { return visible == null ? MineBoard.EMPTY : visible.mines(); }

    private final class SettingSlider extends AbstractSliderButton {
        private final ModConfigSpec.IntValue option;
        private final int min, max;
        private final Component label;
        private double displayed;
        private long painted;

        SettingSlider(int x, int y, int width, ModConfigSpec.IntValue option, int min, int max, String label) {
            super(x, y, width, 24, t(label), (option.get() - min) / (double) (max - min));
            this.option = option;
            this.min = min;
            this.max = max;
            this.label = t(label);
            displayed = value;
            updateMessage();
        }

        private Component measure() {
            return min == 0 ? Component.literal(option.get() + "%")
                    : t("settings.seconds", String.format(Locale.ROOT, "%.1f", option.get() / 10.0));
        }

        @Override protected void updateMessage() {
            if (option != null) setMessage(label.copy().append(" ").append(measure()));
        }

        @Override protected void applyValue() {
            changePreference(option, min + (int) Math.round(value * (max - min)));
        }

        @Override public void onRelease(net.minecraft.client.input.MouseButtonEvent ceInput) {double x=ceInput.x(),y=ceInput.y();
            super.onRelease(ceInput);
            flushPreferences();
        }

        @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent ceInput) {int key=ceInput.key(),scan=ceInput.keycode(),modifiers=ceInput.modifiers();
            int step = switch (key) {
                case com.mojang.blaze3d.platform.InputConstants.KEY_LEFT, com.mojang.blaze3d.platform.InputConstants.KEY_DOWN -> -1;
                case com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT, com.mojang.blaze3d.platform.InputConstants.KEY_UP -> 1;
                default -> 0;
            };
            if (step == 0) return super.keyPressed(ceInput);
            int next = Math.max(min, Math.min(max, option.get() + step));
            value = (next - min) / (double) (max - min);
            applyValue();
            updateMessage();
            flushPreferences();
            return true;
        }

        @Override public void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"widget",getX(),getY(),getWidth(),getHeight())) {
            long now = Util.getMillis();
            double target = (option.get() - min) / (double) (max - min);
            displayed += (target - displayed) * -Math.expm1(-(now - painted) / 60.0);
            painted = now;
            panel(g, getX(), getY(), width, height, palette().card);
            String units = measure().getString();
            int space = font.width(units);
            draw(g, label.getString(), getX() + 7, getY() + 4, palette().text, width - space - 19);
            GamblingTheme.drawText(g, font, units, getX() + width - space - 7, getY() + 4, palette().accentText());
            float trackX = getX() + 8, trackY = getY() + 17, track = width - 16;
            float filled = (float) (track * displayed);
            GamblingShapes.rect(g, trackX, trackY, track, 3, 1.5f, palette().background);
            if (filled > 0) GamblingShapes.rect(g, trackX, trackY, filled, 3, 1.5f, palette().motionFill());
            if (isHoveredOrFocused()) GamblingShapes.glow(g, trackX + filled - 3, trackY - 2, 7, 7, 4, palette().accent, .55f);
            GamblingShapes.rect(g, trackX + filled - 3, trackY - 2, 7, 7, 4, palette().accentText());
        
        }}
    }

    private void drawSettings(GuiGraphicsExtractor g, int mx, int my, float partial) {
        int left = body + 8, right = body + bodyWidth - 7;
        int top = settingsTop(), bottom = settingsBottom();
        g.enableScissor(left - 1, top, right, bottom);
        try {
            draw(g, t("cases.settings.quality").getString(),
                    left, casesQualityHeading, palette().accentText(), right - left);
            for (var row : settingsRows) {
                var widget = row.control;
                widget.extractRenderState(g, mx, my >= top && my < bottom ? my : -1, partial);
                int textY = widget.getY() + widget.getHeight() + 4;
                for (var line : row.lines) {
                    GamblingTheme.drawText(g, font, line, left + 4, textY, palette().secondaryText());
                    textY += font.lineHeight + 2;
                }
            }
        } finally {
            g.disableScissor();
        }
        if (settingsMaxScroll() != 0) {
            int track = bottom - top;
            int thumb = Math.max(12, track * track / settingsExtent);
            panel(g, right - 4, top, 4, track, palette().background);
            int offset = (track - thumb) * settingsScroll / settingsMaxScroll();
            panel(g, right - 4, top + offset, 4, thumb, palette().secondaryText());
        }
    }

    private List<Result> filteredHistory() {
        if (visible == null) return List.of();
        if(historyFilter==0)return historyByTime;
        if(filteredHistorySource!=historyByTime || filteredGame!=historyFilter || filteredLotteryTab!=lotteryHistoryTab){
            filteredGame=historyFilter;
            filteredLotteryTab=lotteryHistoryTab;
            filteredHistorySource=historyByTime;
            filteredHistoryRows=historyByTime.stream().filter(r -> r.game() == historyFilter
                    && (historyFilter != LOTTERY || lotteryHistoryTab == 0 || r.detail() == lotteryHistoryTab - 1)).toList();
        }
        return filteredHistoryRows;
    }

    private void openHistory(int filter) {
        boolean rebuildTabs = (historyFilter == LOTTERY) != (filter == LOTTERY);
        historyFilter = filter;
        if (section != HISTORY) select(HISTORY);
        else if (rebuildTabs) { scroll = 0; historyMotion.snap(0); rebuild(); }
        else {
            scroll = 0; historyMotion.snap(0);
            historySlider.sync();
            updateFilters();
        }
    }

    private int maxScroll() {
        return Math.max(0, filteredHistory().size() - historyRows());
    }

    private final com.sss.cryptoeconomy.SmoothScrollPosition historyMotion=new com.sss.cryptoeconomy.SmoothScrollPosition();

    private final class HistorySlider extends AbstractSliderButton {
        private double grab;
        HistorySlider(int x, int y, int height) {
            super(x, y, 8, height, t("history.scroll"), 0);
        }

        @Override protected void updateMessage() {}

        @Override protected void applyValue() { scroll = (int) Math.round(value * maxScroll()); }

        void sync() {
            int max = maxScroll();
            scroll = Math.min(scroll, max);
            visible = active = max > 0;
            value = active ? (double) scroll / max : 0;
            if(!active)historyMotion.snap(0);
        }

        private int thumb() {
            return !active ? height : Math.min(height,Math.max(12,height*historyRows()/filteredHistory().size()));
        }

        private int thumbY(){
            return getY()+(int)Math.round(historyMotion.position()*(height-thumb())/Math.max(1,maxScroll()));
        }

        private void move(double mouseY) {
            value = Math.max(0, Math.min(1, (mouseY - getY() - grab) / Math.max(1, height - thumb())));
            applyValue();
            historyMotion.snap(scroll);
        }

        @Override public void onClick(net.minecraft.client.input.MouseButtonEvent ceInput, boolean ceDouble) {double mx=ceInput.x(),my=ceInput.y();
            int top=thumbY();
            grab=my>=top&&my<top+thumb()?my-top:thumb()/2.0;
            move(my);
        }
        @Override protected void onDrag(net.minecraft.client.input.MouseButtonEvent ceInput, double dx, double dy) {double mx=ceInput.x(),my=ceInput.y(); move(my); }

        @Override public void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"widget",getX(),getY(),getWidth(),getHeight())) {
            panel(g, getX(), getY(), width, height, palette().background);
            int start = thumbY();
            panel(g, getX() + 1, start, width - 2, thumb(), isHoveredOrFocused() && active ? palette().accent : palette().border);
        
        }}
    }

    private GamblingButton button(int x, int y, int w, int h, Component label, boolean primary, Runnable action) {
        return addRenderableWidget(new GamblingButton(x, y, w, h, label, primary, button -> action.run()));
    }

    private GamblingButton raisedButton(int x, int y, int w, int h, Component label, Runnable action) {
        var button = button(x, y, w, h, label, false, action);
        button.raised();
        return button;
    }

    private static int quickOffset(int width, int count, int index) { return quickOffset(width, count, index, 2); }

    private static int quickOffset(int width, int count, int index, int gap) {
        int pitch = quickWidth(width, count, gap) + gap;
        return (width + gap - pitch * count) / 2 + index * pitch;
    }

    private static int quickWidth(int width, int count) { return quickWidth(width, count, 2); }

    private static int quickWidth(int width, int count, int gap) { return (width + gap) / count - gap; }

    // Shared stake-column geometry for the side panels.
    private GamblingStakeLayout stakeLayout(){return new GamblingStakeLayout(y,h);}
    private int stakePadding(){return LaptopLayoutGrid.PAD;}
    private int stakeX(){return LaptopLayoutGrid.inset(crashControlsX());}
    private int stakeY(){return stakeLayout().fieldY();}
    private int stakeQuickY(){return stakeLayout().quickY();}
    private int stakeQuickHeight(){return GamblingStakeLayout.QUICK_HEIGHT;}
    private int stakeWidth() { return body + bodyWidth - 8 - stakePadding() - stakeX(); }
    private void drawStakeCaption(GuiGraphicsExtractor g, Component caption) {
        String label = caption.getString();
        String suffix = "(USDT)";
        if (label.endsWith(suffix)) label = label.substring(0, label.length() - suffix.length()).stripTrailing();
        draw(g, label, stakeX(), stakeLayout().fieldCaptionY(font.lineHeight), palette().text, stakeWidth());
    }

    private final class BetAmountControl {
        private final GamblingButton[] quick = new GamblingButton[3];

        BetAmountControl() { this(wagerText); }

        BetAmountControl(String text) {
            int x = stakeX(), y = stakeY(), width = stakeWidth();
            wager = input(x,y,width,section==LOTTERY?"lottery.price":"stake",text,false,GamblingStakeLayout.FIELD_HEIGHT);
            wager.setHint(Component.literal("USDT"));
            Component[] labels = {Component.literal("½"), Component.literal("2×"), t("max")};

            int quickTop = stakeQuickY();
            for (int i = 0; i < quick.length; i++) {
                int mode = i;
                quick[i] = raisedButton(x+quickOffset(width,3,i,LaptopLayoutGrid.GAP),quickTop,quickWidth(width,3,LaptopLayoutGrid.GAP),
                        stakeQuickHeight(), labels[i], () -> change(mode));

                quick[i].setTooltip(Tooltip.create(labels[i]));
            }
        }

        private void change(int mode) {
            if (state == null || stakeLocked()) return;
            long max = panelWagerLimit();
            long minimum = minimumWager();
            if (max < minimum) return;
            long amount = number(wager);
            long next = mode == 0 ? amount / 2 : mode == 2 || amount > max / 2 ? max : amount * 2;
            wager.setValue(UsdtAmounts.input(Math.max(minimum, Math.min(max, next))));
        }

        void refresh(boolean locked) {
            wager.setEditable(!locked);
            for (var button : quick) button.active = !locked && state != null && panelWagerLimit() >= minimumWager();
        }
    }

    private ValidatedEditBox input(int x, int y, int w, String name, String text) {
        return input(x, y, w, name, text, false);
    }

    private ValidatedEditBox input(int x, int y, int w, String name, String text, boolean multiplier) {
        return input(x, y, w, name, text, multiplier, 19);
    }

    private ValidatedEditBox input(int x, int y, int w, String name, String text, boolean multiplier, int boxHeight) {
        int horizontalInset = 6, verticalInset = (boxHeight - 9) / 2;
        ValidatedEditBox box = new ValidatedEditBox(font, x + horizontalInset, y + verticalInset, w - 2 * horizontalInset, 9, t(name)) {
            private boolean editable = true;

            private int fieldX() { return getX() - horizontalInset; }
            private int fieldY() { return getY() - verticalInset; }

            @Override public boolean isMouseOver(double mx, double my) {
                return active && visible && mx >= fieldX() && mx < fieldX() + getWidth() + 2 * horizontalInset
                        && my >= fieldY() && my < fieldY() + boxHeight;
            }

            @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent ceInput, boolean ceDouble) {double mx=ceInput.x(),my=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
                if (!isMouseOver(mx, my)) return false;
                // Keep ValidatedEditBox's glyph layout and caret behavior while accepting clicks on its padding.
                return super.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(Math.max(getX(), Math.min(mx, getX() + getWidth() - 0.01)),Math.max(getY(), Math.min(my, getY() + getHeight() - 0.01)),ceInput.buttonInfo()),ceDouble);
            }

            @Override public void setEditable(boolean editable) {
                this.editable = editable;
                super.setEditable(editable);
            }

            @Override public void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"widget",getX(),getY(),getWidth(),getHeight())) {
                var theme = palette();
                int fieldWidth = getWidth() + 2 * horizontalInset;
                boolean invalid = editable && !getValue().isEmpty() && invalidInput(name, getValue());
                if (theme.flat()) {
                    boolean focused = editable && isFocused();
                    int edge = !editable ? theme.border : invalid ? theme.loss() : focused ? theme.accent : theme.inputBorder();
                    int fill = !editable ? theme.disabled() : invalid ? mix(theme.input, theme.lossSurface(), .31f)
                            : focused ? mix(theme.input, theme.hover, .17f) : theme.input;
                    GamblingShapes.outline(g, fieldX(), fieldY(), fieldWidth, boxHeight, GamblingShapes.INPUT, edge, fill);
                } else {
                    GamblingShapes.outline(g, fieldX(), fieldY(), fieldWidth, boxHeight, GamblingShapes.INPUT,
                            invalid ? theme.loss() : isFocused() ? theme.accent : theme.inputBorder(),
                            editable ? theme.input : mix(theme.input, theme.disabled(), .35f));
                }
                setTextColor(theme.text);
                setTextColorUneditable(theme.secondaryText());
                super.extractWidgetRenderState(new GamblingInputGraphics(g, theme, getValue().isEmpty()), mx, my, partial);
            
        }}
        };
        box.setBordered(false);
        box.setMaxLength(multiplier || name.equals("mines.auto.count") ? SHORT_NUMERIC_INPUT_LENGTH : 64);
        box.setFilter(UsdtAmounts::accepts);
        Component hint=t(name);
        String hintText=hint.getString();
        int hintWidth=Math.max(1,w-12);
        if(font.width(hintText)>hintWidth){
            String ellipsis=Character.toString(0x2026);
            hint=Component.literal(font.plainSubstrByWidth(hintText,Math.max(0,hintWidth-font.width(ellipsis)))+ellipsis);
        }
        box.setHint(hint);
        box.setTooltip(Tooltip.create(t(name)));
        box.setValue(text);
        box.setResponder(value -> {
            if (multiplier && !stakeLocked()) {
                int accepted = GamblingRules.parseCrashAutoTarget(value);
                if (accepted > 0) changePreference(autoTarget(), accepted);
            }
            updatePlay();
        });
        return addRenderableWidget(box);
    }

    private boolean invalidInput(String name, String value) {
        if (name.equals("auto.target")) return GamblingRules.parseCrashAutoTarget(value) < 0;
        if (name.equals("mines.auto.count")) {
            int count = GamblingRules.parseMineOpenCount(value);
            return count < 1 || count > GamblingRules.MINE_CELLS;
        }
        long amount = Math.max(0,UsdtAmounts.parse(value));
        return switch (name) {
            case "target" -> amount <= number(wager) || state != null && amount > upgradeLimit(number(wager));
            default -> amount == 0 || state != null && (amount < minimumWager() || amount > panelWagerLimit());
        };
    }

    private int historyTop() { return y + (historyFilter == LOTTERY ? 102 : 83); }

    private GamblingCards.Box lotteryBoard() {
        int left = body + 8, top = y + 58;
        return new GamblingCards.Box(left, top, crashControlsX() - left - 6, bottom - top);
    }

    private int plinkoRows() {
        var lock = plinko.lock();
        return lock == null ? GamblingConfig.PLINKO_ROWS.get() : lock.getIntOr("rows",0);
    }

    private int plinkoDifficulty() {
        var lock = plinko.lock();
        return lock == null ? GamblingConfig.PLINKO_DIFFICULTY.get() : lock.getIntOr("difficulty",0);
    }

    private long plinkoLimit(int rows, int difficulty, boolean mass) {
        return state == null ? 0 : PlinkoRules.maximumStake(state.limits().max(), balanceTo,
                PlinkoState.reserved(state.plinko()), rows, difficulty, mass);
    }

    private boolean plinkoReady() {
        long now = Util.getMillis();
        return state != null && state.betReady() && state.limits().allows(PLINKO) && sent == 0 && closing == 0
                && !mineBoard().active() && !slotsView.active() && !lottery.active() && !running()
                && roundReveal.pending() == null && !casesView.locked(now) && !slotsView.locked(now) && !crashPlaying(now);
    }

    private void buildPlinko() {
        int left=stakeX(),room=stakeWidth();
        var lock = plinko.lock();
        betAmount = new BetAmountControl(lock == null ? plinkoWagerText : UsdtAmounts.input(lock.getLongOr("stake",0L)));
        plinkoSlider = addRenderableWidget(new RowsSlider(left,stakeLayout().nextY(),room));
        plinkoPrevious = raisedButton(left,stakeLayout().difficultyY(),18,GamblingStakeLayout.DIFFICULTY_HEIGHT, Component.literal("‹"), () -> changePlinkoDifficulty(-1)).symbolOnly();
        plinkoNext = raisedButton(left+room-18,stakeLayout().difficultyY(),18,GamblingStakeLayout.DIFFICULTY_HEIGHT, Component.literal("›"), () -> changePlinkoDifficulty(1)).symbolOnly();
        plinkoMass = new GamblingButton(left, actionY() - 29, room, 26, PlinkoView.t("mass"), false,
                b -> openPlinkoPurchase(number(wager), plinkoRows(), plinkoDifficulty())) {
            @Override public void extractContents(GuiGraphicsExtractor g, int mx, int my, float partial) {
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"widget",getX(),getY(),getWidth(),getHeight())) {
                var p = palette();
                int fill = mix(p.card, PlinkoView.CORAL, active ? (isHoveredOrFocused() ? .54f : .37f) : .15f);
                GamblingShapes.rect(g, getX(), getY() + 3, width, height - 3, 5, mix(p.raisedDepth(), fill, .32f));
                GamblingShapes.outline(g, getX(), getY(), width, height - 3, 5, mix(p.border, PlinkoView.CORAL, .46f), fill);
                GamblingCards.text(g, font, getMessage(), getX() + width / 2, getY() + 3, width - 5, 1, p.text);
                GamblingCards.text(g, font, PlinkoView.t("cost_99"), getX() + width / 2, getY() + 13, width - 5, .82f, p.secondaryText());
            
        }}
        };
        addRenderableWidget(plinkoMass);
        play = button(left, actionY(), room, ACTION_HEIGHT, PlinkoView.t("launch"), true,
                () -> sendPlinko(false, number(wager), plinkoRows(), plinkoDifficulty()));
        play.fitLabel();
        raisedButton(body + 8, bottom - 19, 39, 19, Component.literal("↶"), () -> queueNavigation("plinko-history",()->openHistory(PLINKO))).menuPress(()->menuNavigation.pressed("plinko-history"))
                .symbolOnly().setTooltip(Tooltip.create(t("history")));
    }

    private final class RowsSlider extends AbstractSliderButton {
        RowsSlider(int left, int top, int room) {
            super(left, top, room, 18, Component.empty(), (plinkoRows() - PlinkoRules.MIN_ROWS)
                    / (double) (PlinkoRules.MAX_ROWS - PlinkoRules.MIN_ROWS));
            updateMessage();
        }

        @Override protected void updateMessage() { setMessage(PlinkoView.t("rows", plinkoRows())); }

        @Override protected void applyValue() {
            if (stakeLocked()) return;
            GamblingConfig.PLINKO_ROWS.set(PlinkoRules.MIN_ROWS
                    + (int) Math.round(value * (PlinkoRules.MAX_ROWS - PlinkoRules.MIN_ROWS)));
            GamblingConfig.saveClient();
            updatePlay();
        }

        @Override public void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"widget",getX(),getY(),getWidth(),getHeight())) {
            renderCountSlider(g, getX(), getY(), width, height, getMessage(),
                    (plinkoRows() - PlinkoRules.MIN_ROWS) / (double) (PlinkoRules.MAX_ROWS - PlinkoRules.MIN_ROWS), active);
        
        }}
    }

    private void renderCountSlider(GuiGraphicsExtractor g, int left, int top, int room, int height,
                                   Component caption, double value, boolean active) {
        var p = palette();
        panel(g, left, top, room, height, p.card);
        int trackX = left + 8, trackY = top + height - 6, trackWidth = room - 16;
        int end = trackX + (int) Math.round(trackWidth * value);
        g.fill(trackX, trackY, trackX + trackWidth, trackY + 2, p.background);
        g.fill(trackX, trackY, end, trackY + 2, p.motionFill());
        panel(g, end - 3, trackY - 2, 7, 6, active ? p.accent : p.secondaryText());
        GamblingCards.text(g, font, caption, left + room / 2, top + 2, room - 4, 1, p.text);
    }

    private void changePlinkoDifficulty(int step) {
        if (stakeLocked()) return;
        int last = plinkoDifficulty(), next = last + step;
        if (!PlinkoRules.valid(plinkoRows(), next)) return;
        plinko.changeDifficulty(last, Util.getMillis());
        GamblingConfig.PLINKO_DIFFICULTY.set(next);
        GamblingConfig.saveClient();
        updatePlay();
    }

    private void updatePlinko(long now, boolean locked) {
        long stake = number(wager);
        play.active = plinkoReady() && plinko.canDrop(now) && stake >= minimumWager() && stake <= panelWagerLimit();
        plinkoMass.active = !locked && plinkoReady() && plinkoLimit(plinkoRows(), plinkoDifficulty(), true) >= minimumWager();
        plinkoSlider.active = !locked;
        plinkoSlider.updateMessage();
        plinkoPrevious.active = !locked && plinkoDifficulty() > 0;
        plinkoNext.active = !locked && plinkoDifficulty() + 1 < PlinkoRules.DIFFICULTIES;
    }

    private void sendPlinko(boolean mass, long stake, int rows, int difficulty) {
        long now = Util.getMillis();
        if (!plinkoReady() || !plinko.canDrop(now) || mass && plinko.busy(now) || minecraft.getConnection() == null
                || stake < minimumWager() || stake > plinkoLimit(rows, difficulty, mass)) return;
        sent = now;
        message = "";
        dispatch(new Request(mass ? PLINKO_MASS : PLINKO_DROP, menuId, state.token(), stake, 0,
                rows * PlinkoRules.DIFFICULTIES + difficulty));
        updatePlay();
    }

    private void drawPlinko(GuiGraphicsExtractor g, int mx, int my, long now) {
        int left=body+LaptopLayoutGrid.PAD,right=crashControlsX(),top=y+GamblingStakeLayout.PANEL_TOP,room=stakeWidth();
        insetPanel(g,right,top,room+2*stakePadding(),bottom-top,palette().background);
        drawStakeCaption(g, t("stake"));
        plinko.drawDifficulty(g,font,new GamblingCards.Box(stakeX()+18+LaptopLayoutGrid.GAP,stakeLayout().difficultyY(),
                room-2*(18+LaptopLayoutGrid.GAP),GamblingStakeLayout.DIFFICULTY_HEIGHT),plinkoDifficulty(),now);
        plinko.recent(g, font, new GamblingCards.Box(left, top, 39, bottom - top - 22), now);
        var field = new GamblingCards.Box(left + 44, top, right - left - 49, bottom - top);
        plinko.draw(g, font, field, visiblePlinkoBounds(field), plinkoRows(), plinkoDifficulty(), number(wager),
                plinkoPurchase == null && plinko.summary() == null ? mx : -1, my, now);
        long stake = number(wager);
        if (state != null && !stakeLocked() && !wager.getValue().isBlank() && (stake < minimumWager() || stake > panelWagerLimit())) {
            var reason = stake < minimumWager() ? PlinkoView.t("minimum", format(minimumWager()))
                    : PlinkoView.t("maximum", format(panelWagerLimit()));
            int afterDifficulty=LaptopLayoutGrid.after(stakeLayout().difficultyY()+GamblingStakeLayout.DIFFICULTY_HEIGHT);
            int reasonY=afterDifficulty+font.lineHeight+LaptopLayoutGrid.GAP<=actionY()-29?afterDifficulty:y+46;
            GamblingCards.text(g,font,reason,stakeX()+room/2,reasonY,room,.9f,palette().loss());
        }
    }

    private GamblingCards.Box visiblePlinkoBounds(GamblingCards.Box box) {
        if (!compactViewport()) return box;
        int left = Math.max(box.x(), layout.x()), top = Math.max(box.y(), layout.y());
        int right = Math.min(box.x() + box.w(), layout.x() + layout.width());
        int lower = Math.min(box.y() + box.h(), layout.y() + layout.height());
        return new GamblingCards.Box(left, top, Math.max(0, right - left), Math.max(0, lower - top));
    }

    private record PlinkoDialogLayout(GamblingCards.Box box, boolean centered) {}

    private PlinkoDialogLayout plinkoDialog() {
        if (plinkoPurchase == null && section == PLINKO) {
            var pane = new GamblingCards.Box(crashControlsX(), y + 58, body + bodyWidth - 8 - crashControlsX(), bottom - y - 58);
            if (fitsPlinkoSummary(pane, layout)) return new PlinkoDialogLayout(pane, false);
        }
        // In compact view a result pane can lie outside the visible window, and the modal owns scrolling.
        return new PlinkoDialogLayout(plinkoDialogForPurchase(), true);
    }

    private static boolean fitsPlinkoSummary(GamblingCards.Box pane, GamblingLayout viewport) {
        return pane.x() >= viewport.x() && pane.y() >= viewport.y()
                && pane.x() + pane.w() <= viewport.x() + viewport.width()
                && pane.y() + pane.h() <= viewport.y() + viewport.height();
    }

    private boolean plinkoDialogVisible() {
        return plinkoPurchase != null || plinko.summary() != null && (section == PLINKO || section == HISTORY);
    }

    private void openPlinkoPurchase(long stake, int rows, int difficulty) {
        if (!plinkoReady() || plinko.busy(Util.getMillis())) return;
        purchaseRows = rows;
        purchaseDifficulty = difficulty;
        var field = plinkoPurchaseField(plinkoDialogForPurchase());
        message = "";
        plinkoPurchase = new ValidatedEditBox(font, field.x(), field.y(), field.w(), field.h(), t("stake"));
        plinkoPurchase.setBordered(false);
        plinkoPurchase.setMaxLength(64);
        plinkoPurchase.setFilter(UsdtAmounts::accepts);
        plinkoPurchase.setValue(stake > 0 ? UsdtAmounts.input(stake) : "");
        plinkoPurchase.setFocused(false);
        plinkoPurchase.setResponder(value -> { if (sent == 0) message = ""; });
        setFocused(null);
        plinko.closeSummary();
    }

    private GamblingCards.Box plinkoDialogForPurchase() {
        int room = Math.min(256, width - 20), tall = Math.min(218, height - 16);
        return new GamblingCards.Box((width - room) / 2, (height - tall) / 2, room, tall);
    }

    private static GamblingCards.Box plinkoPurchaseField(GamblingCards.Box box) {
        return new GamblingCards.Box(box.x() + 13, box.y() + box.h() - 72, Math.max(1, box.w() - 26), 10);
    }

    private void resizePlinkoPurchase() {
        if (plinkoPurchase == null) return;
        var field = plinkoPurchaseField(plinkoDialogForPurchase());
        plinkoPurchase.setX(field.x());
        plinkoPurchase.setY(field.y());
        plinkoPurchase.setWidth(field.w());
    }

    private boolean canRepeatPlinko(long now) {
        return plinkoReady() && !plinko.busy(now) && (section != HISTORY || homeGameVisible(PLINKO));
    }

    private GamblingCards.Box plinkoConfirm(GamblingCards.Box box, boolean right) {
        int room = (box.w() - 19) / 2;
        return new GamblingCards.Box(box.x() + 7 + (right ? room + 5 : 0), box.y() + box.h() - 25, room, 19);
    }

    private GamblingCards.Box plinkoQuick(GamblingCards.Box box, int mode) {
        return GamblingCards.cell(new GamblingCards.Box(box.x() + 7, box.y() + box.h() - 60, box.w() - 14, 14), 3, 1, 3, mode);
    }

    private void plinkoDialogButton(GuiGraphicsExtractor g, GamblingCards.Box box, Component label, int mx, int my, boolean active) {
        var p = palette();
        int fill = active ? mix(p.card, PlinkoView.CORAL, box.contains(mx, my) ? .65f : .36f) : p.disabled();
        GamblingShapes.outline(g, box.x(), box.y(), box.w(), box.h(), 5, p.border, fill);
        GamblingCards.text(g, font, label, box.center(), box.y() + (box.h() - 8) / 2, box.w() - 3, 1, active ? p.text : p.secondaryText());
    }

    private void drawPlinkoDialog(GuiGraphicsExtractor g, int mx, int my, float partial, long now) {
        var p = palette();
        var dialog = plinkoDialog();
        var box = dialog.box();
        int left = box.x() + 7, room = box.w() - 14, center = box.center(), floor = box.y() + box.h();
        g.pose().pushMatrix();
        g.nextStratum();
        boolean buying = plinkoPurchase != null;
        if (dialog.centered()) g.fill(0, 0, width, height, 0xb0000000);
        GamblingShapes.outline(g, box.x(), box.y(), box.w(), box.h(), 8, mix(p.border, PlinkoView.CORAL, .65f), p.panel);
        if (buying) {
            GamblingCards.text(g, font, PlinkoView.t("mass"), center, box.y() + 9, room, 1.15f, p.text);
            GamblingCards.text(g, font, PlinkoView.t("mass_description"), center, floor - 103, room, .9f, p.secondaryText());
            PlinkoView.demo(g, new GamblingCards.Box(left, box.y() + 23, room, Math.max(20, box.h() - 133)), now, purchaseDifficulty);
            GamblingCards.text(g, font, t("stake"), center, floor - 89, room, .85f, p.text);
            GamblingShapes.outline(g, left, floor - 77, room, 16, 5, plinkoPurchase.isFocused() ? p.accent : p.inputBorder(), p.input);
            plinkoPurchase.setTextColor(p.text);
            plinkoPurchase.extractRenderState(g, mx, my, partial);
            for (int i = 0; i < 3; i++)
                plinkoDialogButton(g, plinkoQuick(box, i), i == 2 ? t("max") : Component.literal(i == 0 ? "½" : "2×"), mx, my, sent == 0);
            long stake = number(plinkoPurchase), limit = plinkoLimit(purchaseRows, purchaseDifficulty, true);
            boolean valid = state != null && stake >= minimumWager() && stake <= limit;
            var cost = BigInteger.valueOf(stake).multiply(BigInteger.valueOf(PlinkoRules.MASS_COST));
            var label = valid ? PlinkoView.t("cost", format(cost)) : state != null && stake < minimumWager()
                    ? PlinkoView.t("minimum", format(minimumWager())) : PlinkoView.t("maximum", format(limit));
            if (!message.isEmpty()) label = t("status." + message, format(SlotsRules.MIN_BUY));
            GamblingCards.text(g, font, label, center, floor - 40, room, 1, valid && message.isEmpty() ? p.text : p.loss());
            plinkoDialogButton(g, plinkoConfirm(box, false), Component.translatable("gui.cancel"), mx, my, sent == 0);
            plinkoDialogButton(g, plinkoConfirm(box, true), Component.translatable("gui.yes"), mx, my, valid && plinkoReady());
        } else {
            var round = plinko.summary();
            long paid = round.getLongOr("payout",0L), cost = round.getLongOr("cost",0L), net = paid - cost;
            boolean mass = PlinkoState.mass(round);
            float headerScale = plinkoSummaryHeaderScale(box.h());
            GamblingCards.text(g, font, PlinkoView.t(mass ? "mass" : "launch"), center,
                    box.y() + Math.round(7 * headerScale), room, headerScale, p.text);
            GamblingCards.text(g, font, t("cases.payout_label"), center,
                    box.y() + Math.round(21 * headerScale), room, .85f * headerScale, p.secondaryText());
            GamblingCards.text(g, font, Component.literal(format(paid) + " USDT"), center,
                    box.y() + Math.round(33 * headerScale), room, 1.45f * headerScale, p.text);
            GamblingCards.text(g, font, PlinkoView.t("cost", format(cost)), center,
                    box.y() + Math.round(50 * headerScale), room, .9f * headerScale, p.secondaryText());
            GamblingCards.text(g, font, Component.literal(signed(BigInteger.valueOf(net)) + " USDT  ·  " + PlinkoView.ratio(paid, cost)),
                    center, box.y() + Math.round(62 * headerScale), room, headerScale, net > 0 ? p.winText() : net < 0 ? p.loss() : p.text);
            GamblingCards.text(g, font, PlinkoView.t("ball_count", com.sss.cryptoeconomy.PortNbt.intArray(round,"paths").length), center,
                    box.y() + Math.round(74 * headerScale), room, .85f * headerScale, p.secondaryText());
            var done = plinkoConfirm(box, false);
            plinkoDialogButton(g, done, Component.translatable("gui.done"), mx, my, true);
            if (mass) plinkoDialogButton(g, plinkoConfirm(box, true), PlinkoView.t("repeat"), mx, my, canRepeatPlinko(now));
            int graphTop = box.y() + Math.round(86 * headerScale), graphHeight = done.y() - 4 - graphTop;
            if (graphHeight >= 23) {
                var bounds = dialog.centered() ? box : visiblePlinkoBounds(box);
                plinko.distribution(g, font, new GamblingCards.Box(left, graphTop, room, graphHeight),
                        bounds, round, bounds.contains(mx, my) ? mx : -1, my, now);
            }
        }
        g.pose().popMatrix();
    }

    private static float plinkoSummaryHeaderScale(int height) {
        return Math.max(.18f, Math.min(1, (height - 53f) / 86f));
    }

    private void clickPlinkoDialog(double mx, double my) {
        var box = plinkoDialog().box();
        if (plinkoPurchase == null) {
            if (plinkoConfirm(box, false).contains(mx, my)) plinko.closeSummary();
            else if (plinkoConfirm(box, true).contains(mx, my) && PlinkoState.mass(plinko.summary())
                    && canRepeatPlinko(Util.getMillis())) {
                var round = plinko.summary();
                if (section == HISTORY) select(PLINKO);
                if (section == PLINKO) openPlinkoPurchase(round.getLongOr("stake",0L), round.getIntOr("rows",0), round.getIntOr("difficulty",0));
            }
            return;
        }
        if (sent != 0) return;
        if (plinkoConfirm(box, false).contains(mx, my)) { plinkoPurchase = null; return; }
        if (plinkoConfirm(box, true).contains(mx, my)) {
            sendPlinko(true, number(plinkoPurchase), purchaseRows, purchaseDifficulty);
            return;
        }
        for (int i = 0; i < 3; i++) {
            if (!plinkoQuick(box, i).contains(mx, my)) continue;
            long max = plinkoLimit(purchaseRows, purchaseDifficulty, true), stake = number(plinkoPurchase);
            if (state != null && max >= minimumWager()) {
                long next = i == 0 ? Math.min(max, stake / 2) : i == 2 || stake > max / 2 ? max : stake * 2;
                plinkoPurchase.setValue(UsdtAmounts.input(Math.max(minimumWager(), next)));
                message = "";
            }
            return;
        }
        plinkoPurchase.setFocused(plinkoPurchase.mouseClicked(com.sss.cryptoeconomy.client.GuiInput.leftClick(mx,my),false));
    }

    private void drawPlinkoStats(GuiGraphicsExtractor g, int left, int top, int room, int mx, int my) {
        int columns = room >= 320 ? 3 : 2;
        int rows = 12 / columns;
        int available = bottom - top;
        int cardHeight = Math.max(32, Math.min(54, (available - 30 - rows * 6) / (rows + 1)));
        int content = (rows + 1) * cardHeight + rows * 6 + 30;
        detailsStatsMaxScroll = Math.max(0, content - available);
        detailsStatsScroll = Math.min(detailsStatsScroll, detailsStatsMaxScroll);
        int usable = room - (detailsStatsMaxScroll > 0 ? 8 : 0);
        g.enableScissor(left, top, left + usable, bottom);
        try {
            drawStatistics(g, left, top - detailsStatsScroll, usable, mx, my >= top && my < bottom ? my : -1,
                    columns, cardHeight);
        } finally {
            g.disableScissor();
        }
        drawStatsScrollbar(g, left + room - 5, top, bottom, content);
    }
    private void buildLottery() {
        int left=stakeX(),room=stakeWidth();
        betAmount = new BetAmountControl(lottery.active() ? UsdtAmounts.input(lottery.price()) : lotteryWagerText);
        int typeHeight=stakeLayout().lotteryTypeHeight();
        lotteryType=raisedButton(left,stakeLayout().nextY(),room,typeHeight, LotteryView.t("type"),
            () -> lottery.open(LotteryView.Dialog.TYPES));
        lotteryType.fitLabel();
        lotteryPaytable = raisedButton(left,stakeLayout().lotteryPaytableY(),room,18, LotteryView.t("paytable"),
            () -> lottery.open(LotteryView.Dialog.PAYTABLE));
        lotteryPaytable.fitLabel();
        lotteryAuto = raisedButton(left, actionY() - 20, room, 17, Component.empty(), lottery::toggleAuto);
        lotteryAuto.fitLabel();
        play = button(left, actionY(), room, ACTION_HEIGHT, LotteryView.t("buy"), true, () -> request(LOTTERY, lottery.type().ordinal()));
        play.fitLabel();
        lotteryPaytable.setTooltip(Tooltip.create(LotteryView.t("minimum",
            UsdtAmounts.exact(state == null ? LotteryRules.MIN_PRICE : minimumWager()))));
    }

    private void tickLottery(long now) {
        boolean shown = section == LOTTERY && closing == 0;
        lottery.tick(now, shown);
        if (state == null || minecraft.getConnection() == null) return;
        if (lotterySent != 0 && now - lotterySent > 2200 && received > lotterySent) {
            lottery.retry();
            lottery.repeatTimedOut();
            lotterySent = 0;
            sent = 0;
        }
        if (sent == 0 && lotterySent == 0 && !running() && !mineBoard().active() && !slotsView.active()) {
            var stroke = lottery.nextStroke();
            if (stroke != null) {
                sendLottery(LOTTERY_SCRATCH, stroke.cell(), stroke.mask(), now);
            } else if (shown && !menuNavigation.pending() && lottery.nextAuto(now)) {
                sendLottery(LOTTERY_AUTO, 0, null, now);
            }
        }
        if (shown) updatePlay();
    }

    private void repeatLottery() {
        if (state == null || !state.limits().allows(LOTTERY) || sent != 0 || !state.betReady()
                || closing != 0 || minecraft.getConnection() == null) return;
        lottery.requestRepeat();
        sendLottery(LOTTERY_REBUY, 0, null, Util.getMillis());
    }

    private void sendLottery(int action, int cell, LotteryScratch mask, long now) {
        lotterySent = sent = now;
        message = "";
        dispatch(new Request(action, menuId, state.token(), 0, 0, cell, lottery.id(), mask));
    }

    private int slotsProgressY() {
        return stakeLayout().slotsProgressY();
    }

    private void buildSlots() {
        int left=stakeX(),room=stakeWidth();
        betAmount = new BetAmountControl();
        int row=stakeLayout().nextY(),half=quickWidth(room,2,LaptopLayoutGrid.GAP);
        slotsAutoButton = raisedButton(left, row, half, 16, Component.empty(), () -> {
            if (slotsView.auto()) slotsView.stopPaid();
            else slotsView.open(SlotsView.Dialog.AUTO);
            updatePlay();
        });
        slotsAutoButton.fitLabel();
        slotsBuyButton = raisedButton(left + room - half, row, half, 16, SlotsView.t("buy"),
                () -> { slotsView.stopPaid(); slotsView.open(SlotsView.Dialog.BUY); });
        slotsBuyButton.fitLabel();
        var paytable=raisedButton(left,stakeLayout().slotsPaytableY(),room,GamblingStakeLayout.SLOT_ROW_HEIGHT,SlotsView.t("paytable"),
                () -> slotsView.open(SlotsView.Dialog.PAYTABLE));
        paytable.fitLabel();
        paytable.setTooltip(Tooltip.create(SlotsView.t("paytable")));
        slotsBuyButton.setTooltip(Tooltip.create(SlotsView.t("buy")));
        slotsAutoButton.setTooltip(Tooltip.create(SlotsView.t("autoplay_tooltip")));
        int bottomRow = bottom - ACTION_INSET - SLOT_ACTION_HEIGHT;
        play = button(left, bottomRow, room - SLOT_ACTION_HEIGHT - 4, SLOT_ACTION_HEIGHT,
                SlotsView.t("spin"), true, this::spinSlots);
        play.fitLabel();
        slotsSpeed = button(left + room - SLOT_ACTION_HEIGHT, bottomRow, SLOT_ACTION_HEIGHT, SLOT_ACTION_HEIGHT,
                SlotsView.t("speed"), false, () -> { slotsView.speed = 1 - slotsView.speed; updateSlotsSpeed(); });
        slotsSpeed.lightning();
        updateSlotsSpeed();
    }

    private void updateSlotsSpeed() {
        boolean fast = slotsView.speed == 1;
        slotsSpeed.selected(fast);
        Component caption = SlotsView.t(fast ? "instant" : "normal");
        slotsSpeed.setTooltip(Tooltip.create(caption));
        slotsSpeed.setMessage(caption);
    }

    private void spinSlots() {
        if (closing != 0) return;
        updatePlay();
        if (play == null || !play.active) return;
        if (slotsView.active()) {
            slotsView.continuing = true;
            request(SLOTS_NEXT, 0);
        } else startSlots();
    }

    private void startSlots() {
        if (slotsView.needsReset(number(wager), 0)) {
            slotsView.stop();
            slotsView.open(SlotsView.Dialog.RESET);
            return;
        }
        request(SLOTS, 0);
    }

    private void clickSlotsDialog(int action) {
        if (action < 0) request(SLOTS_ACK, 0);
        else request(SLOTS, action);
    }

    private void cancelSlotsDialog() {
        if (slotsView.cancelReset() && wager != null) wager.setValue(UsdtAmounts.input(slotsView.progressWager()));
    }

    private int slotsStatsTop() { return y + (slotsStats.best ? 123 : 102); }

    private void drawSlotsStats(GuiGraphicsExtractor g, int x, int w, int mx, int my) {
        var tooltip = slotsStats.draw(g, font, visible, x, slotsStatsTop(), w, bottom, mx, my);
        if (!tooltip.isEmpty()) setTooltipForNextRenderPass(tooltip.stream()
                .flatMap(row -> font.split(row, Math.min(256, width - 18)).stream()).toList(),
                DefaultTooltipPositioner.INSTANCE, false);
    }

    private static int gameBit(int game) { return 1 << (game - CRASH); }

    private boolean homeGameVisible(int game) { return (displayedGames & gameBit(game)) != 0; }

    private void updateGameAvailability(long now) {
        if (state == null) return;
        int enabled = state.limits().enabled();
        slotsView.paidControls(state.limits().allows(SLOTS));
        int paid = (running() ? gameBit(CRASH) : 0)
                | (mineBoard().active() ? gameBit(MINES) : 0)
                | (slotsView.active() ? gameBit(SLOTS) : 0)
                | (lottery.active() ? gameBit(LOTTERY) : 0)
                | (plinko.busy(now) || section == PLINKO && plinko.summary() != null ? gameBit(PLINKO) : 0);
        int visible = enabled | paid, continuation = paid & ~enabled;
        boolean changed = visible != displayedGames || continuation != displayedContinuation;
        displayedGames = visible;
        displayedContinuation = continuation;
        if (homeTarget != 0 && !homeGameVisible(homeTarget)) homeTarget = 0;
        if (homeInfoGame != 0 && !homeGameVisible(homeInfoGame)) homeInfoGame = 0;
        if (changed) {
            int previousY = navigation[section].getY();
            for (int i = CRASH; i <= PLINKO; i++) {
                navigation[i].visible = homeGameVisible(i);
                navigation[i].setY(navigationY(i));
            }
            int shift = navigation[section].getY() - previousY;
            if (!Float.isNaN(navIndicatorY)) navIndicatorY += shift;
            navIndicatorFrom += shift;
        }
        if (section >= CRASH && section <= PLINKO && !homeGameVisible(section)
                && sent == 0 && roundReveal.pending() == null && !crashPlaying(now)
                && (section != SLOTS || !slotsView.locked(now) && !slotsView.modal(now))
                && (section != LOTTERY || !lottery.busy(now))) {
            select(0);
        } else if (changed && section == 0) {
            rebuild();
        }
    }

    private void queueNavigation(String key,Runnable action) {
        int from=section;
        if(menuNavigation.request(key,()->closing==0&&section==from&&homeInfoGame==0&&!plinkoDialogVisible()
                &&!caseDrops&&!lottery.modal()&&(section!=SLOTS||!slotsView.modal(Util.getMillis())),action))
            homeTarget=0; // supersede an earlier home-card transition, never dispatch it after Back
    }

    private void select(int index) {
        if (section == index || index >= CRASH && index <= PLINKO && !homeGameVisible(index)) return;
        homeInfoGame = 0;
        homeTarget = 0;
        if (section == LOTTERY) lottery.leave();
        if (section == PLINKO || section == HISTORY) plinko.leave();
        if (section == SLOTS) {
            slotsView.leave();
            stopCaseSpinSound();
        }
        if (section == CASES) casesView.leave();
        if (section == CASES || section == ROULETTE || section == UPGRADER) stopCaseSpinSound();
        mineAuto.stop();
        previousSection = section;
        navIndicatorFrom = Float.isNaN(navIndicatorY) ? navigation[section].getY() : navIndicatorY;
        section = index;
        if (section == PLINKO && state != null) plinko.accept(state.plinko(), received, true);
        scroll = 0; historyMotion.snap(0);
        changed = Util.getMillis();
        rebuild();
    }

    private static long number(ValidatedEditBox box) {
        return box == null ? 0 : Math.max(0,UsdtAmounts.parse(box.getValue()));
    }

    private int crashControlsX() {
        return body + bodyWidth - 8 - layout.controls();
    }

    private long panelWagerLimit() {
        if (state == null) return 0;
        if (section == PLINKO) return plinkoLimit(plinkoRows(), plinkoDifficulty(), false);
        return GamblingWagers.maximum(state.limits(), section, wagerChoice(), balanceTo);
    }

    private int wagerChoice() {
        return switch (section) {
            case CASES -> caseDifficulty.ordinal();
            case MINES -> mineCount;
            case LOTTERY -> lottery.type().ordinal();
            default -> choice;
        };
    }

    private long minimumWager() {
        if (section == SLOTS) return Math.max(SlotsRules.MIN_WAGER, state.limits().min());
        return section == LOTTERY ? Math.max(LotteryRules.MIN_PRICE, state.limits().min()) : state.limits().min();
    }

    private boolean stakeLocked() {
        return section == PLINKO && plinko.busy(Util.getMillis()) || section == LOTTERY && lottery.active() || running() || mineBoard().active() || sent != 0 || roundReveal.pending() != null
                || slotsView.active() || slotsView.locked(Util.getMillis())
                || casesView.locked(Util.getMillis()) || crashPlaying(Util.getMillis());
    }

    private int autoY() { return bottom - (section == MINES ? 77 : 55); }

    private ModConfigSpec.BooleanValue autoEnabled() {
        return GamblingConfig.CRASH_AUTO;
    }

    private ModConfigSpec.IntValue autoTarget() {
        return GamblingConfig.CRASH_AUTO_TARGET;
    }

    private static String autoText(int target) {
        return BigDecimal.valueOf(target, 2).stripTrailingZeros().toPlainString();
    }

    private void buildAutoControls() {
        int left = body + 8, width = crashControlsX() - left - 6, top = autoY();
        int inset = left + 5, inner = width - 10;
        int inputWidth = Math.max(22, (inner - 12) / 2);
        int toggleWidth = inner - inputWidth - 12;
        autoToggle = raisedButton(inset, top + 13, toggleWidth, 17, t("auto"), () -> {
            var option = autoEnabled();
            option.set(!option.get());
            GamblingConfig.saveClient();
            updatePlay();
        });
        autoToggle.setTooltip(Tooltip.create(t("auto.hint")));
        autoField = input(inset + inner - inputWidth - 8, top + 12, inputWidth, "auto.target",
                autoDraft == null ? autoText(autoTarget().get()) : autoDraft, true);
        for (int i = 0; i < AUTO_PRESETS.length; i++) {
            int preset = AUTO_PRESETS[i];
            autoButtons[i] = raisedButton(inset + quickOffset(inner, 5, i), top + 33, quickWidth(inner, 5),
                    18, Component.literal(autoText(preset) + "×"), () -> {
                        autoField.setValue(autoText(preset));
                        flushPreferences();
                    });
        }
    }

    private void buildMineAutoControls() {
        int left = body + 13, width = crashControlsX() - left - 11, top = autoY();
        int toggleWidth = Math.min(51, width / 3);
        mineOpenToggle = raisedButton(left + width - toggleWidth, top + 4, toggleWidth, 15, t("auto.off"), () -> {
            mineOpenEnabled = !mineOpenEnabled;
            if (!mineOpenEnabled) mineAuto.stop();
            updatePlay();
        });
        int field = Math.max(23, width / 5);
        mineOpenField = input(left, top + 20, field, "mines.auto.count", mineOpenCount);
        mineOpenField.setResponder(text -> {
            mineOpenCount = text;
            updatePlay();
        });
        int presets = width - field - 3;
        for (int i = 0; i < MINE_PRESETS.length; i++) {
            int count = MINE_PRESETS[i];
            mineOpenPresets[i] = raisedButton(left + field + 3 + quickOffset(presets, 4, i), top + 21,
                    quickWidth(presets, 4), 17, Component.literal(Integer.toString(count)),
                    () -> mineOpenField.setValue(Integer.toString(count)));
        }
        for (int i = 0; i < MINE_SPEEDS.length; i++) {
            int index = i;
            mineOpenSpeeds[i] = raisedButton(left + quickOffset(width, 3, i), top + 41, quickWidth(width, 3), 15,
                    t("mines.auto." + MINE_SPEEDS[i]), () -> { mineOpenSpeed = index; updatePlay(); });
        }
        mineOpenAction = button(left, top + 59, width, 16, t("mines.auto.open", 0), true, () -> {
            if (mineAuto.active()) mineAuto.stop();
            else {
                var board = mineBoard();
                if (board.active() && sent == 0 && mineOpenEnabled) {
                    mineAuto.start(mineOpenAmount(), closedCells(board), MINE_INTERVALS[mineOpenSpeed], Util.getMillis());
                }
            }
            updatePlay();
        });
        mineOpenAction.fitLabel();
    }

    private static int closedCells(MineBoard board) {
        return GamblingRules.MINE_CELLS - Integer.bitCount(board.revealed());
    }

    private int mineOpenAmount() {
        return Math.max(0, Math.min(GamblingRules.MINE_CELLS, GamblingRules.parseMineOpenCount(mineOpenCount)));
    }

    private void tickMineAuto(long now) {
        if (section != MINES || closing != 0 || !mineOpenEnabled || state == null || !state.mines().active()) {
            mineAuto.stop();
            return;
        }
        if (sent != 0 || roundReveal.pending() != null || now < mineVisualReadyAt) return;
        int cell = mineAuto.next(state.mines().revealed(), now, ThreadLocalRandom.current());
        if (cell >= 0) request(MINE_REVEAL, cell);
    }

    private void applyChance(int index) {
        long amount = GamblingRules.upgradeTarget(number(wager), CHANCES[index], state.limits().rtp());
        if (amount == 0) return;
        selectedChance = index;
        target.setValue(UsdtAmounts.input(amount));
    }

    private void applyUpgradePreset(int multiplier) {
        long stake = number(wager);
        if (!stakeLocked() && stake > 0 && stake < Long.MAX_VALUE) {
            selectedChance = -1;
            target.setValue(UsdtAmounts.input(GamblingRules.cappedPayout(stake, multiplier, 10)));
        }
    }

    private void request(int action) {
        request(action, action == MINES ? mineCount : choice);
    }

    private void request(int action, int selection) {
        long now = Util.getMillis();
        if (closing != 0 || minecraft.getConnection() == null) return;
        if (action != STATUS && (state == null || sent != 0 || roundReveal.pending() != null
                || casesView.locked(now) || crashPlaying(now) || slotsView.locked(now))) return;
        if (action >= CRASH && action <= LOTTERY && !state.limits().allows(action)) return;
        if (action == SLOTS_QUOTE && !state.limits().allows(SLOTS)) return;
        if (action == LOTTERY && (section != LOTTERY || play == null || !play.active || lottery.active())) return;
        if (action >= CRASH && action <= SLOTS_NEXT && action != CASH_OUT && action != MINE_REVEAL
                && action != MINE_CASH_OUT && !state.betReady()) return;
        long chosen = action == UPGRADER ? number(target) : action == SLOTS_QUOTE && slotsView.repeatPurchase() ? 1 : 0;
        long stake = action == SLOTS_QUOTE || action == SLOTS && slotsView.confirmingBuy()
            ? slotsView.quotedWager() : number(wager);
        if (action == CRASH) {
            chosen = autoEnabled().get() ? GamblingRules.parseCrashAutoTarget(autoField.getValue()) : 0;
            if (!GamblingRules.validAutoTarget(chosen)) return;
            GamblingConfig.saveClient();
        }
        UUID mineRound = EMPTY;
        if (action == MINE_RANDOM) {
            MineBoard board = mineBoard();
            if (section != MINES || !canOpenMine(board) || EMPTY.equals(board.roundId())
                    || closedCells(board) == 0 || caseDrops) return;
            mineRound = board.roundId();
        }
        if (action == CASES) requestedCaseDuration = animationDuration(CASES);
        if (action == ROULETTE) rouletteDuration = animationDuration(ROULETTE);
        if (action == UPGRADER) upgradeDuration = animationDuration(UPGRADER);
        if (action == MINE_CASH_OUT) mineAuto.stop();
        if (action == ROULETTE) {
            rouletteHiddenAt = now;
        }
        if (action == STATUS) polled = now;
        else {
            sent = now;
            message = "";
        }
        if (action == UPGRADER) {
            upgradeChanceAtBet = GamblingRules.upgradeChance(number(wager), number(target), state.limits().rtp());
        }
        dispatch(new Request(action, menuId, state == null ? EMPTY : state.token(),
                stake, chosen, selection, mineRound));
        updatePlay();
    }

    void accept(State incoming) {
        if (incoming.menu() != menuId || closing != 0 && !lottery.hasQueuedStroke()) return;
        long now = Util.getMillis();
        State previous = state;
        if (previous != null && incoming.played() < previous.played()) return;
        boolean backgroundPlinko = incoming.status().equals("plinko_result");
        plinko.accept(incoming.plinko(), now, section == PLINKO && closing == 0);
        int plinkoWin = plinko.takeBigWin();
        if (plinkoWin > 0) bigWinParticles.start(now, plinkoWin);
        boolean lotteryReply = !incoming.status().equals("ready") && !backgroundPlinko;
        if (lotteryReply) lotterySent = 0;
        lottery.accept(incoming.lottery(), incoming.status(), section == LOTTERY && closing == 0, now);
        boolean slotsAction = incoming.status().equals("slots_rolled") || incoming.status().equals("slots_bought");
        if (section == SLOTS && sent != 0 && !slotsAction && !backgroundPlinko && !List.of("ready", "slots_ack", "slots_quote").contains(incoming.status()))
            slotsView.stop();
        slotsView.accept(incoming.slots(), section == SLOTS && slotsAction, now);
        if (section == SLOTS && !backgroundPlinko) slotsView.purchaseReply(incoming.status());
        if (incoming.crashTime() >= 0 && (previous == null || previous.crashTime() < 0)) {
            crashPlayback = null;
            crashFrame = 0;
        }
        if(previous!=null&&achievementEffects()&&closing==0&&(section==LOTTERY||section==PLINKO)){
            var prior=new java.util.HashSet<UUID>();for(var result:previous.history())prior.add(result.id());
            if(incoming.history().stream().anyMatch(r->r.game()==section&&!prior.contains(r.id())&&r.payout()>r.wager()))achievementWinParticles.startThemed(now);
        }
        Result latest = incoming.history().isEmpty() ? null : incoming.history().get(0);
        if (previous == null) {
            roundReveal.sync(incoming.history());
            casesView.show(lastResult(incoming, CASES));
            var previousSpin = lastResult(incoming, ROULETTE);
            if (previousSpin != null) {
                rouletteRestRotation = RouletteWheel.landingRotation(previousSpin.detail(), previousSpin.id());
                rouletteCard = previousSpin;
            }
        } else if (latest != null && latest.game() != LOTTERY && latest.game() != PLINKO && roundReveal.pending() == null
                && (previous.history().isEmpty() || !latest.id().equals(previous.history().get(0).id()))) {
            stageResult(latest, now);
        }
        if (!incoming.status().equals("ready") && !backgroundPlinko) {
            sent = 0;
            message = GamblingFeedback.forPlayer(incoming.status());
            if (rouletteHiddenAt != 0 && !spinning(now) && roundReveal.pending() == null
                    && !List.of("result", "running", "slots_rolled", "slots_bought", "slots_ack", "slots_quote",
                "lottery_bought", "lottery_scratch", "lottery_result").contains(incoming.status())) rouletteHiddenAt = 0;
        }
        if (incoming.status().equals("plinko_started")) plinkoPurchase = null;
        if (section == PLINKO && plinko.lock() != null && wager != null) wager.setValue(UsdtAmounts.input(plinko.lock().getLongOr("stake",0L)));
        boolean rejected = !backgroundPlinko && !List.of("ready", "running", "result").contains(incoming.status());
        mineAuto.confirm(incoming.mines().active(), incoming.mines().revealed(), rejected, now);
        state = incoming;
        if (section == LOTTERY && wager != null && lottery.active() && number(wager) != lottery.price()) {
            wager.setValue(UsdtAmounts.input(lottery.price()));
        }
        if (section == SLOTS && wager != null && slotsView.active() && number(wager) != incoming.slots().getLongOr("wager",0L)) {
            wager.setValue(UsdtAmounts.input(incoming.slots().getLongOr("wager",0L)));
        }
        if (incoming.mines().active()) mineCount = incoming.mines().count();
        received = now;
        if (roundReveal.pending() == null) present(incoming, now);
        else revealIfReady(now);
        updateGameAvailability(now);
        updatePlay();
    }

    private void stageResult(Result result, long now) {

        int duration = switch (result.game()) {
            case ROULETTE -> rouletteDuration;
            case UPGRADER -> upgradeDuration;
            case CASES -> requestedCaseDuration == 0 ? animationDuration(CASES) : requestedCaseDuration;
            case SLOTS -> (int) slotsView.delay(now);
            case CRASH -> 0;
            default -> 180;
        };
        if (!roundReveal.stage(result, now + duration)) return;
        if (result.game() == CASES) {
            casesView.start(result, now, duration);
            requestedCaseDuration = 0;
        }
        if (result.game() == CRASH) {
            crashPlayback = result.crashCashout() && result.finalCrash() >= result.detail()
                    ? CrashPlayback.begin(now, section == CRASH && crashFrame != 0 ? crashVisual : result.detail(),
                            result.finalCrash()) : null;
        }
        if (result.game() == ROULETTE) {
            if (rouletteHiddenAt == 0) rouletteHiddenAt = now;
            rouletteSpinFrom = rouletteRestRotation;
            rouletteRestRotation = RouletteWheel.landingRotation(result.detail(), result.id());
            double delta = rouletteRestRotation - rouletteSpinFrom;
            rouletteSpinTo = rouletteSpinFrom + 720.0 + delta + (delta < 0 ? 360.0 : 0.0);
            rouletteSpinAt = now;
            rouletteSoundStep = rouletteMotionStep(rouletteSpinFrom);
        }
        if (result.game() == UPGRADER) {
            if (result.detail() >= 2) upgradeChanceAtBet = (result.detail() - 2) / 1_000_000.0;
            double fraction = ThreadLocalRandom.current().nextDouble(0.12, 0.88);
            upgradeWon = result.payout() > 0;
            double position = upgradeWon ? upgradeChanceAtBet * fraction
                    : upgradeChanceAtBet + (1 - upgradeChanceAtBet) * fraction;
            spinFrom = dialPointer;
            double delta = (0.5 - upgradeChanceAtBet / 2 + position) - spinFrom;
            spinTo = spinFrom + 2 + delta - Math.floor(delta);
            upgradeSpinAt = now;
            upgradeSoundStep = (int) Math.floor(spinFrom * GamblingPlots.DIAL_MARKS);
        }
    }

    private void present(State snapshot, long now) {
        BigInteger balance = new BigInteger(snapshot.balance());
        if (visible == null || !balance.equals(balanceTo)) {
            balanceFrom = visible == null ? balance : animatedBalance(now);
            balanceTo = balance;
            balanceAt = now;
        }
        roundHistory.accept(visible, snapshot, now);
        if (section == MINES && mineBoard().active()) {
            int newlyRevealed = snapshot.mines().revealed() & ~mineBoard().revealed();
            if (newlyRevealed != 0) mineVisualReadyAt = now + MineAutoOpen.TILE_ANIMATION_MS;
            for (int i = 0; i < mineTiles.length; i++) {
                if ((newlyRevealed & (1 << i)) != 0) mineTiles[i].pulse(now, MineAutoOpen.TILE_ANIMATION_MS);
            }
            if (snapshot.mines().exploded() >= 0) mineTiles[snapshot.mines().exploded()].pulse(now, MineAutoOpen.TILE_ANIMATION_MS);
        }
        visible = snapshot;
        historyByTime = snapshot.history().stream().sorted(Comparator.comparingLong(Result::completedAt).reversed()).toList();
        lastCrash = lastResult(snapshot, CRASH);
        if (historySlider != null) historySlider.sync();
    }

    private void revealIfReady(long now) {
        if (closing != 0) return;
        var result = roundReveal.reveal(now, true);
        if (result == null) return;
        if (result.game() == CASES) stopCaseSpinSound();
        playResultSound(result);
        if (result.game() != SLOTS && GamblingSounds.isBigWin(result.wager(), result.payout())) bigWinParticles.start(now);
        if(achievementEffects()&&result.payout()>result.wager())achievementWinParticles.startThemed(now);
        present(state, now);
        resultGlow.start(result, now);
        if (result.game() == ROULETTE) {
            rouletteCard = result;
            rouletteShownAt = now;
            rouletteHiddenAt = 0;
        }
        updatePlay();
    }

    private void playResultSound(Result result) {
        if (closing != 0 || !GamblingConfig.RESULT_SOUNDS.get() || GamblingConfig.RESULT_VOLUME.get() == 0) return;
        var sound = result.game() == CASES && CasesRules.isExactStakeReturn(result.detail(), result.wager(), result.payout())
                ? GamblingSounds.WIN : GamblingSounds.result(result.wager(), result.payout());
        if (sound == null || result.game() == SLOTS && sound == GamblingSounds.LOSE) return;
        stopResultSound();
        resultSound = SimpleSoundInstance.forUI(sound.get(), 1, GamblingConfig.RESULT_VOLUME.get() / 100f);
        minecraft.getSoundManager().play(resultSound);
    }

    private void stopResultSound() {
        if (resultSound == null) return;
        minecraft.getSoundManager().stop(resultSound);
        resultSound = null;
    }

    private void playCaseSpinSound(long now) { playCaseSpinSound(now, 1); }

    private void playCaseSpinSound(long now, float gain) {
        int volume = GamblingConfig.RESULT_VOLUME.get();
        if (closing != 0 || section == SLOTS && !GamblingConfig.CASES_SPIN_SOUND.get() || volume == 0
                || caseSpinSoundAt >= 0 && now - caseSpinSoundAt < CASE_SPIN_SOUND_INTERVAL_MS) return;
        stopCaseSpinSound();
        caseSpinSoundAt = now;
        caseSpinSound = SimpleSoundInstance.forUI(GamblingSounds.SPIN.get(), 1, volume / 100f * .65f * gain);
        minecraft.getSoundManager().play(caseSpinSound);
    }

    private void stopCaseSpinSound() {
        if (caseSpinSound == null) return;
        minecraft.getSoundManager().stop(caseSpinSound);
        caseSpinSound = null;
    }

    public String layoutPreviewPage(){return "section-"+section;}
    public boolean canPreviewLayout(){
        long now=Util.getMillis();
        return state!=null&&state.betReady()&&closing==0&&homeTarget==0&&sent==0&&lotterySent==0
                &&roundReveal.pending()==null&&!running()&&!crashPlaying(now)&&!mineBoard().active()&&!mineAuto.active()
                &&!lottery.automatic()&&!lottery.hasQueuedStroke()&&!lottery.active()&&!slotsView.active()&&!slotsView.auto()
                &&!plinko.active()&&!casesView.locked(now)&&!spinning(now)&&!upgradeSpinning(now);
    }
    private boolean running() { return state != null && state.crashTime() >= 0; }

    private boolean crashPlaying(long now) { return crashPlayback != null && crashPlayback.playing(now); }

    private String betButtonText(String defaultKey) {
        return state != null && state.limits().allows(section) && !running() && !mineBoard().active()
                && (!state.betReady() || crashPlaying(Util.getMillis())) ? "bet.waiting" : defaultKey;
    }

    private static Result lastResult(State snapshot, int game) {
        return snapshot.history().stream().filter(result -> result.game() == game).findFirst().orElse(null);
    }

    private boolean spinning(long now) {
        return rouletteSpinAt != 0 && now - rouletteSpinAt < rouletteDuration;
    }

    private boolean upgradeSpinning(long now) {
        return upgradeSpinAt != 0 && now - upgradeSpinAt < upgradeDuration;
    }

    private long upgradeLimit(long stake) {
        return GamblingRules.upgradePayoutLimit(stake, state.limits().rtp());
    }

    private void updatePlay() {
        if (play == null) return;
        boolean locked = stakeLocked();
        long now = Util.getMillis();
        if (betAmount != null) betAmount.refresh(locked);
        if (animationSpeed != null) animationSpeed.active = !locked;
        if (section == PLINKO) { updatePlinko(now, locked); return; }
        if (section == LOTTERY) {
            boolean available = state != null && state.betReady() && sent == 0 && !locked && !lottery.busy(now)
                && state.limits().allows(LOTTERY) && closing == 0;
            long price = number(wager);
            play.active = available && price >= minimumWager() && price <= panelWagerLimit();
            play.setMessage(LotteryView.t(lottery.played() ? "buy_again" : "buy"));
            lotteryType.setMessage(LotteryView.name(lottery.type()));
            lotteryType.active = !lottery.active() && !lottery.busy(now) && sent == 0;
            lotteryType.setTooltip(Tooltip.create(LotteryView.t("type")));
            lotteryAuto.active = lottery.automatic() || lottery.active() && !lottery.busy(now);
            lotteryAuto.setMessage(LotteryView.t(lottery.automatic() ? "stop" :
                lottery.type() == LotteryRules.Type.LUCKY ? "scratch_all" : "random"));
            lotteryPaytable.active = !lottery.automatic() && !lottery.busy(now);
            return;
        }
        if (section == SLOTS) {
            boolean available = state != null && state.betReady() && (state.limits().allows(SLOTS) || slotsView.active())
                    && sent == 0 && !running() && !mineBoard().active() && roundReveal.pending() == null
                    && !slotsView.locked(now) && !slotsView.modal(now) && (slotsView.active() || !lottery.active());
            play.active = available && (slotsView.active() || number(wager) >= minimumWager() && number(wager) <= panelWagerLimit());
            play.setMessage(SlotsView.t(slotsView.active() ? "resume" : "spin"));
            slotsAutoButton.active = slotsView.auto() || available && !slotsView.active();
            slotsAutoButton.setMessage(slotsView.auto()
                    ? Component.literal("↻ " + (slotsView.autoRemaining < 0 ? "∞" : slotsView.autoRemaining))
                    : SlotsView.t("auto"));
            slotsBuyButton.active = available && !slotsView.active();
            slotsSpeed.active = !slotsView.locked(now) && !slotsView.modal(now) && sent == 0;
            return;
        }
        boolean canSkipCrash = section == CRASH && crashPlaying(now);
        crashSkipButton = canSkipCrash;
        play.active = canSkipCrash || state != null && !slotsView.active() && !slotsView.locked(now) && roundReveal.pending() == null && sent == 0 && !casesView.locked(now)
                && !crashPlaying(now)
                && (section == CRASH && running()
                || state.betReady() && !running() && !mineBoard().active() && state.limits().allows(section));
        if (play.active && state != null && !running() && !mineBoard().active() && !canSkipCrash) {
            long stake = number(wager);
            play.active = stake >= minimumWager() && stake <= panelWagerLimit();
        }
        play.setMessage(t(canSkipCrash ? "crash.skip" : section == CRASH && running() ? "cashout"
                : betButtonText(section == CASES ? "cases.open" : "play")));
        if (autoField != null) {
            boolean enabled = autoEnabled().get();
            boolean canChange = !locked && state != null;
            int selected = GamblingRules.parseCrashAutoTarget(autoField.getValue());
            autoToggle.active = canChange;
            autoToggle.selected(enabled);
            autoToggle.setMessage(t(enabled ? "auto.on" : "auto.off"));
            autoField.setEditable(canChange && enabled);
            for (int i = 0; i < autoButtons.length; i++) {
                autoButtons[i].active = canChange && enabled;
                autoButtons[i].selected(enabled && selected == AUTO_PRESETS[i]);
            }
            if (!canSkipCrash && !locked && enabled && state != null
                    && selected <= 0) {
                play.active = false;
                play.setTooltip(Tooltip.create(t("status.auto")));
            } else play.setTooltip(null);
        }
        if (section == MINES) {
            updateMines();
            return;
        }
        if (section == CASES) {
            for (int i = 0; i < caseChoices.length; i++) {
                caseChoices[i].active = !locked;
                caseChoices[i].selected(i == caseDifficulty.ordinal());
            }
            if (state != null) {
                long stake = number(wager);
                play.active &= stake >= minimumWager();
            }
            return;
        }
        if (section == ROULETTE) {
            for (int i = 0; i < rouletteChoices.length; i++) {
                rouletteChoices[i].active = !locked;
                rouletteChoices[i].selected(choice == i);
            }
            if (spinning(Util.getMillis())) play.active = false;
        }
        if (section == UPGRADER) {
            target.setEditable(!locked);
            for (var preset : upgradeButtons) preset.active = !locked;
            long stake = number(wager), payout = number(target);
            int match = -1;
            for (int i = 0; i < CHANCES.length; i++) {
                long preset = state == null ? 0 : GamblingRules.upgradeTarget(stake, CHANCES[i], state.limits().rtp());
                chanceButtons[i].active = !locked && preset > 0;
                if (preset > 0 && payout == preset && (match < 0 || i == selectedChance)) match = i;
            }
            selectedChance = match;
            for (int i = 0; i < CHANCES.length; i++) chanceButtons[i].selected(i == match);
        }
        if (section == UPGRADER && state != null) {
            long stake = number(wager), payout = number(target);
            play.active &= payout > stake && payout <= upgradeLimit(stake);
            play.active &= !upgradeSpinning(Util.getMillis());
        }
    }

    private boolean canOpenMine(MineBoard board) {
        return board.active() && !mineAuto.active() && roundReveal.pending() == null && sent == 0;
    }

    private void updateMines() {
        MineBoard board = mineBoard();
        mineSlider.active = !stakeLocked();
        if (board.active()) mineSlider.sync();
        if (board.active()) play.active = roundReveal.pending() == null && sent == 0 && board.revealed() != 0;
        String multiplier = board.wager() == 0 || board.active() && board.revealed() == 0
                ? "1.00×" : String.format(Locale.ROOT, "%.2f×", (double) board.payout() / board.wager());
        play.setMessage(board.active() ? t("mines.take", multiplier) : t(betButtonText("play")));
        if (board.active()) play.setTooltip(Tooltip.create(t(board.revealed() != 0 ? "cashout" : "status.mine_pick")));
        for (int i = 0; i < mineTiles.length; i++) {
            boolean safe = (board.revealed() & (1 << i)) != 0;
            boolean exploded = board.exploded() == i;
            boolean mine = (board.visibleMines() & (1 << i)) != 0;
            GamblingButton tile = mineTiles[i];
            tile.active = canOpenMine(board) && !safe;
            tile.setMessage(Component.literal(safe ? "+" : exploded ? "!" : mine ? "×" : ""));
            tile.setTileColor(safe ? palette().safeTile() : exploded ? palette().explodedTile() : mine ? palette().mineTile() : palette().raised());
        }
        mineRandomButton.active = canOpenMine(board) && !EMPTY.equals(board.roundId()) && closedCells(board) > 0
                && !caseDrops;
        boolean busy = mineAuto.active();
        int amount = board.active() ? Math.min(mineOpenAmount(), closedCells(board)) : mineOpenAmount();
        mineOpenToggle.setMessage(t(mineOpenEnabled ? "auto.on" : "auto.off"));
        mineOpenToggle.selected(mineOpenEnabled);
        mineOpenField.setEditable(mineOpenEnabled && !busy);
        for (int i = 0; i < mineOpenPresets.length; i++) {
            mineOpenPresets[i].active = mineOpenEnabled && !busy;
            mineOpenPresets[i].selected(mineOpenEnabled && mineOpenAmount() == MINE_PRESETS[i]);
        }
        for (int i = 0; i < mineOpenSpeeds.length; i++) {
            mineOpenSpeeds[i].active = mineOpenEnabled && !busy;
            mineOpenSpeeds[i].selected(mineOpenEnabled && mineOpenSpeed == i);
        }
        mineOpenAction.active = busy || mineOpenEnabled && board.active() && amount > 0
                && sent == 0 && roundReveal.pending() == null;
        mineOpenAction.setMessage(busy ? t("mines.auto.stop") : t("mines.auto.open", amount));
    }

    @Override
    public void tick() {
        menuNavigation.tick();
        if (minecraft == null || minecraft.gui.screen() != this) return;
        long now = Util.getMillis();
        if (!menuPresent()) {
            minecraft.gui.setScreen(null);
            return;
        }
        if (com.sss.cryptoeconomy.client.UiEditBridge.previewing(this)) return;
        if(section==SETTINGS&&settingsWinPerk!=winAchievement())rebuild();
        if (section == 0 && closing == 0 && homeTarget != 0 && now >= homeSelectAt) select(homeTarget);
        if (laptopMenu!=null&&closing==0&&minecraft.gameMode!=null) {
            int button=LaptopGamblingMenu.displayButton(section);
            if(button!=lastLaptopDisplayButton){
                lastLaptopDisplayButton=button;
                minecraft.gameMode.handleInventoryButtonClick(menuId,button);
            }
        }
        revealIfReady(now);
        if (now - polled >= (sent != 0 && now - sent > 2000 ? 250 : running() ? 350 : 1000)) request(STATUS);
        updateGameAvailability(now);
        if(!menuNavigation.pending())tickMineAuto(now);
        tickLottery(now);
        if (section == PLINKO) {

            updatePlay();
        }
        if (section == SLOTS && closing == 0) {
            slotsView.tick(now);
            if (slotsView.wantsQuote() && state != null && state.limits().allows(SLOTS) && state.betReady() && sent == 0
                    && roundReveal.pending() == null && !slotsView.locked(now)
                    && !casesView.locked(now) && !crashPlaying(now) && minecraft.getConnection() != null) {
                slotsView.quoteSent();
                request(SLOTS_QUOTE, slotsView.buy);
            }
            updatePlay();
            if (slotsView.reels(now) && now >= slotsSoundAt) {
                playCaseSpinSound(now, .65f);
                slotsSoundPlaying = true;
                slotsSoundAt = now + 180;
            } else if (slotsSoundPlaying && !slotsView.reels(now)) {
                stopCaseSpinSound();
                slotsSoundPlaying = false;
            }
            if (!menuNavigation.pending() && play != null && play.active && !slotsView.modal(now)) {
                if (slotsView.active() && slotsView.continuing) request(SLOTS_NEXT, 0);
                else if (!slotsView.active() && slotsView.auto()) startSlots();
            }
        }
        boolean caseLocked = casesView.locked(now);
        if (caseWasLocked != caseLocked) {
            caseWasLocked = caseLocked;
            updatePlay();
        }
        boolean crashLocked = crashPlaying(now);
        if (crashPlaybackWasLocked != crashLocked) {
            crashPlaybackWasLocked = crashLocked;
            updatePlay();
        }
        if (rouletteSpinAt != 0 && !spinning(now)) {
            if (now - rouletteSpinAt >= rouletteDuration) rouletteSpinAt = 0;
            updatePlay();
        }
        if (upgradeSpinAt != 0 && !upgradeSpinning(now)) {
            if (now - upgradeSpinAt >= (upgradeDuration + UPGRADE_RESULT_HOLD)) upgradeSpinAt = 0;
            updatePlay();
        }




    }

    @Override
    public void resize(int width, int height) {
        lottery.release();
        var focus = getFocused();
        int input = focus == wager && wager != null ? 1 : focus == target && target != null ? 2
                : focus == autoField && autoField != null ? 3 : focus == mineOpenField && mineOpenField != null ? 4 : 0;
        ValidatedEditBox oldInput = input == 0 ? null : (ValidatedEditBox) focus;
        int cursor = oldInput == null ? 0 : oldInput.getCursorPosition();
        int highlight = cursor;
        if (oldInput != null && !oldInput.getHighlighted().isEmpty()) {
            // Recover the selection anchor by temporarily moving the caret.
            oldInput.setCursorPosition(0);
            highlight = oldInput.getHighlighted().length();
            oldInput.setCursorPosition(cursor);
        }
        var previousTiles = section == MINES ? mineTiles.clone() : null;
        super.resize(width,height);
        resizePlinkoPurchase();
        if (previousTiles != null) {
            for (int i = 0; i < mineTiles.length; i++) mineTiles[i].copyPulse(previousTiles[i]);
        }
        ValidatedEditBox restored = switch (input) {
            case 1 -> wager; case 2 -> target; case 3 -> autoField; case 4 -> mineOpenField; default -> null;
        };
        if (restored != null && restored.isActive()) {
            setFocused(restored);
            restored.setCursorPosition(cursor);
            restored.setHighlightPos(highlight);
        }
    }

    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float partial) {}

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        lottery.beginFrame();
        // Blur the world only, before any custom panel, widget or modal is painted.
        if (minecraft.level != null) extractBlurredBackground(g);
        tooltipLines = List.of();
        casesTooltip = null;
        rouletteTooltipBadge = null;
        tooltipFromFocus = false;
        long now = Util.getMillis();
        balanceHovered = false;
        animateLayout(now);
        revealIfReady(now);
        boolean anim = true;
        if (closing != 0) {
            // Keep the laptop backdrop while the server hands the client the next menu.
            if (returnToLaptop) EconomyStyle.worldBackdrop(g, width, height);
            if (lottery.hasQueuedStroke() && now - closing < 1800) return;
            finishClose();
            return;
        }

        g.pose().pushMatrix();
        g.nextStratum();
        EconomyStyle.worldBackdrop(g, width, height);
        boolean clip = compactViewport();
        if (clip) g.enableScissor(layout.x(), layout.y(), layout.x() + layout.width(), layout.y() + layout.height());
        int hoverX = !clip || insideViewport(mx, my) ? mx : -1;
        int hoverY = hoverX == -1 ? -1 : my;
        try {
            drawWindow(g, homeInfoGame == 0 ? hoverX : -1, homeInfoGame == 0 ? hoverY : -1, partial, now, anim);
        } finally {
            if (clip) g.disableScissor();
            g.pose().popMatrix();
        }
        if (homeInfoGame != 0) {
            flushOverlay(g);
            drawHomeInformation(g, mx, my);
            return;
        }
        if (plinkoDialogVisible()) {
            flushOverlay(g);
            drawPlinkoDialog(g, mx, my, partial, now);
            return;
        }
        if (caseDrops) {
            flushOverlay(g);
            casesTooltip = casesView.drawDrops(g, font, width, height, mx, my, now);
            tooltipLines = List.of();
        }
        if (lottery.modal()) {
            flushOverlay(g);
            lottery.drawDialog(g, font, width, height, mx, my, now,
                state == null ? LotteryRules.MIN_PRICE : Math.max(LotteryRules.MIN_PRICE, state.limits().min()),
                state != null && state.limits().allows(LOTTERY));
        } else if (section == SLOTS && slotsView.modal(now)) {
            flushOverlay(g);
            slotsView.drawDialog(g, font, width, height, mx, my, number(wager), now);
        } else if (casesTooltip != null || !tooltipLines.isEmpty()) drawTooltip(g, mx, my);
        menuNavigation.rendered();
    }

    private void drawWindow(GuiGraphicsExtractor g, int mx, int my, float partial, long now, boolean anim) {
        bigWinParticles.draw(g, now, x, y, w, h, width, height, 1);
        if(achievementEffects())achievementWinParticles.draw(g,now,x,y,w,h,width,height,1);else achievementWinParticles.clear();
        if (section == SLOTS) slotsView.perimeter(g,x,y,w,h,now);
        if (section == LOTTERY) lottery.perimeter(g, x, y, w, h, now);
        EconomyStyle.window(g, x, y, w, h);
        var sidebar = sidebarLayout();
        panel(g, body, y + GAME_FRAME_TOP, bodyWidth, h - 42, palette().panel);
        drawHeader(g, mx, my, now);
        int divider = sidebar.dividerY();
        g.horizontalLine(sidebar.buttonX(), sidebar.buttonX() + sidebar.buttonWidth() - 1, divider, palette().border);
        drawContent(g, now, anim, mx, my);
        if (section >= CRASH && section <= CASES) {
            int barLeft = body + GAME_INSET + font.width(t(SECTIONS[section])) + HISTORY_HEADER_GAP;
            int barWidth = gameHistoryShortcutX() - HISTORY_HEADER_GAP - barLeft;
            var hovered = roundHistory.draw(g, font, visible, section, barLeft,
                    centeredGameHeaderY(RoundHistoryBar.HEIGHT), barWidth,
                    mx, my, now, anim, 255);
            if (hovered != null) showRoundTooltip(hovered);
        }
        float nav = anim ? (float) ease((now - changed) / 155.0) : 1;
        boolean leftHeld = homeInfoGame == 0 && !plinkoDialogVisible() && !caseDrops
                && !lottery.modal() && (section != SLOTS || !slotsView.modal(now))
                && resizeTransition == null && mx >= 0
                && com.sss.cryptoeconomy.client.GuiInput.held(0);
        for (int i = 0; i < navigation.length; i++) {
            navigation[i].updateHeldHoverPulse(mx, my, leftHeld, now);
            navigation[i].navigation(i == section ? previousSection == section ? 1 : nav : i == previousSection ? 1 - nav : 0);
        }
        // Screen.render would render/blur the background a second time in 1.21.1.
        for (var widget : renderables) widget.extractRenderState(g, mx, my, partial);
        if (section == SETTINGS) drawSettings(g, mx, my, partial);
        var selected = navigation[section];
        navIndicatorY = previousSection == section || Float.isNaN(navIndicatorY)
                ? selected.getY() : navIndicatorFrom + (selected.getY() - navIndicatorFrom) * nav;
        if (selected.visible) {
            GamblingShapes.rect(g, selected.getX() - 1, navIndicatorY + 2, 5, selected.getHeight() - 7,
                    2.5f, palette().navGlow());
            GamblingShapes.rect(g, selected.getX(), navIndicatorY + 3, 2, selected.getHeight() - 9, 1, palette().navMarker());
        }
    }

    private void drawHeader(GuiGraphicsExtractor g, int mx, int my, long now) {
        var p = palette();
        int right = x + w - 33, top = y + 7, baseline = y + 12;
        int labelWidth = font.width("USDT");
        int textLeft = x + 10;
        int titleRoom = Math.max(0, right - textLeft - labelWidth - BalanceDisplay.LABEL_GAP - 41);
        String name = title.getString();
        int titleWidth = font.width(name);
        if (titleWidth > titleRoom) {
            name = titleRoom > 10 ? truncate(name, titleRoom) : "";
            titleWidth = font.width(name);
        }
        GamblingTheme.drawText(g, font, name, textLeft, baseline, p.text);
        int budget = Math.max(0, right - textLeft - titleWidth - 10 - labelWidth - BalanceDisplay.LABEL_GAP);
        BigInteger actual = visible == null ? null : balanceTo;
        BigInteger animated = actual == null ? null : actual.bitLength() > 256 || balanceFrom.bitLength() > 256
                ? actual : animatedBalance(now);
        var badge = balanceDisplay.shopGamblingFrame(actual, animated, minecraft.getLanguageManager().getSelected(), font::width, right, budget, now);
        if (right - badge.left() < BalanceDisplay.PAD * 2) return;

        GamblingTheme.paintBalance(g, font, badge.number(), badge.left(), top, right);
        balanceHovered = actual != null && badge.contains(mx, my, top);
        if (balanceHovered) balanceTooltip(actual);
    }

    private void balanceTooltip(BigInteger actual) {
        if (!actual.equals(balanceTooltipValue) || balanceTooltipWidth != width) {
            String exact = balanceDisplay.exact();
            String text = exact.length() <= 460 ? exact + " USDT" : exact.substring(0, 68) + " … "
                    + exact.substring(exact.length() - 44) + " USDT";
            var lines = new ArrayList<>(font.split(Component.literal(text), Math.max(50, Math.min(420, width - 22))));
            if (exact.length() > 460)
                lines.addAll(font.split(t("balance.copy"), Math.max(50, Math.min(420, width - 22))));
            balanceTooltipValue = actual;
            balanceTooltipWidth = width;
            balanceTooltipLines = List.copyOf(lines);
        }
        setTooltipForNextRenderPass(balanceTooltipLines, DefaultTooltipPositioner.INSTANCE, false);
    }

    public void setTooltipForNextRenderPass(List<FormattedCharSequence> lines, ClientTooltipPositioner positioner,
                                            boolean focused) {
        if (tooltipFromFocus && !focused) return;
        rouletteTooltipBadge = null;
        tooltipLines = lines;
        tooltipPositioner = positioner;
        tooltipFromFocus = focused;
    }

    private void drawTooltip(GuiGraphicsExtractor g, int mx, int my) {
        flushOverlay(g);
        var info = casesTooltip;
        List<FormattedCharSequence> header = List.of();
        var lines = tooltipLines;
        int headerHeight = 0;
        if (info != null) {
            int wrap = Math.min(250, width - 22);
            var title = new ArrayList<>(font.split(CasesView.itemName(info.item()), wrap - 20));
            title.addAll(font.split(CasesView.rarity(info.item()).copy()
                    .withStyle(style -> style.withColor(CasesView.rarityText(info.item()))), wrap - 20));
            header = title;
            headerHeight = Math.max(19, header.size() * 11) + 6;
            lines = info.details().stream().flatMap(line -> font.split(line, wrap).stream()).toList();
        }
        var badge = info == null && rouletteTooltipBadge != null && rouletteTooltipBadge.row() < lines.size()
                ? rouletteTooltipBadge : null;
        int w = lines.stream().mapToInt(font::width).max().orElse(0);
        if (info != null) w = Math.max(w, 22 + header.stream().mapToInt(font::width).max().orElse(0));
        int badgeWidth = badge == null ? 0 : font.width(badge.text()) + 2 * NUMBER_BADGE_PAD;
        int badgeHeight = font.lineHeight + 2 * NUMBER_BADGE_PAD;
        int badgeRowHeight = Math.max(11, badgeHeight + 2);
        if (badge != null)
            w = Math.max(w, font.width(lines.get(badge.row())) + NUMBER_BADGE_GAP + badgeWidth);
        int h = headerHeight + lines.size() * 11 - 2 + (badge == null ? 0 : badgeRowHeight - 11);
        float scale = Math.min(1, Math.min((width - 16f) / Math.max(1, w), (height - 16f) / Math.max(1, h)));
        int fittedW = (int) Math.ceil(w * scale), fittedH = (int) Math.ceil(h * scale);
        var positioner = info == null ? tooltipPositioner : DefaultTooltipPositioner.INSTANCE;
        var position = positioner.positionTooltip(width, height, mx, my, fittedW, fittedH);
        int x = Math.max(5, Math.min(width - fittedW - 5, position.x()));
        int y = Math.max(5, Math.min(height - fittedH - 5, position.y()));
        g.pose().pushMatrix();
        try {
            g.nextStratum();g.pose().translate((float)(x),(float)(y));
            g.pose().scale((float)(scale),(float)(scale));
            int edge = info == null ? palette().tooltipBorder()
                    : mix(palette().tooltipBorder(), CasesView.border(info.item()), .44f);
            GamblingShapes.outline(g, -4, -4, w + 8, h + 8, 5, edge, palette().tooltip());
            if (info != null) {
                CasesView.item(g, info.item(), 1, 1);
                for (int i = 0; i < header.size(); i++) drawText(g, font, header.get(i), 22, i * 11, palette().text);
                g.horizontalLine(0, w - 1, headerHeight - 4, edge);
            }
            int rowY = headerHeight;
            for (int i = 0; i < lines.size(); i++) {
                var line = lines.get(i);
                if (badge != null && i == badge.row()) {
                    int boxX = font.width(line) + NUMBER_BADGE_GAP;
                    int textY = rowY + NUMBER_BADGE_PAD;
                    GamblingShapes.outline(g, boxX, rowY, badgeWidth, badgeHeight, 3,
                            rouletteBadgeEdge(badge.number()), palette().tooltip());
                    GamblingTheme.drawText(g, font, line, 0, textY, palette().text);
                    GamblingTheme.drawText(g, font, badge.text(), boxX + NUMBER_BADGE_PAD, textY, palette().text);
                    rowY += badgeRowHeight;
                } else {
                    GamblingTheme.drawText(g, font, line, 0, rowY, palette().text);
                    rowY += 11;
                }
            }
            
        } finally {
            g.pose().popMatrix();
        }
    }

    private static int rouletteBadgeEdge(int number) {
        boolean light = palette().flat();
        if (number == 0) return light ? 0xff377454 : 0xff68ba93;
        if (GamblingRules.rouletteIsRed(number)) return light ? 0xff9f4053 : 0xffdf7886;
        return light ? 0xff505963 : 0xff7c8591;
    }

    private static void flushOverlay(GuiGraphicsExtractor g) {g.nextStratum();}

    private void drawContent(GuiGraphicsExtractor g, long now, boolean anim, int mx, int my) {
        int left = body + 8, top = y + 44, room = bodyWidth - 16;
        double blend = anim ? ease((now - changed) / (double) TRANSITION) : 1;
        int text = mix(palette().secondaryText(), palette().text, (float) blend);
        if (section != 0) {
            int titleY = sectionTitleY(section, y);
            draw(g, t(SECTIONS[section]).getString(), left, titleY, text, room);
        }

        if (section == 0) {
            drawHome(g, left, top, room);
        } else if (section == CRASH) {
            boolean running = running();
            Result cashout = !running && lastCrash != null && lastCrash.crashCashout() ? lastCrash : null;
            boolean crashed = !running && lastCrash != null && lastCrash.payout() == 0;
            int at = running ? Math.min(state.cap(), GamblingRules.crashAt(state.crashTime() + now - received))
                    : lastCrash != null && lastCrash.detail() >= 0 ? lastCrash.detail() : 100;
            int targetColor = crashed ? palette().loss() : cashout != null
                    ? palette().win() : palette().accentText();
            int color = crashColor(now, targetColor, anim);
            int right = crashControlsX(), panelWidth = left + room - right;
            int cardTop = top + 14;
            crashChart(g, left, cardTop, right - left - 6, autoY() - cardTop - 5, at, color, cashout, now, anim);
            insetPanel(g, right, cardTop, panelWidth, bottom - cardTop, palette().background);
            drawStakeCaption(g, t("stake"));
            long estimated = cashout != null ? cashout.payout()
                    : running ? GamblingRules.multiply(state.wager(), at, 100) : initialPayout();
            drawPayout(g,stakeX(),stakeWidth(),estimated,cashout,mx,my,actionY(),stakeLayout().nextY());
            drawAutoPanel(g, left, right - left - 6);
        } else if (section == MINES) {
            int right = crashControlsX(), panelWidth = left + room - right, cardTop = top + 14;
            var gridFrame = minesBoard();
            GamblingShapes.glow(g, gridFrame.x(), gridFrame.y(), gridFrame.w(), gridFrame.h(), GamblingShapes.PANEL,
                    resultGlow.color(), resultGlow.amount(MINES, now, anim));
            insetPanel(g, gridFrame.x(), gridFrame.y(), gridFrame.w(), gridFrame.h(), palette().board());
            insetPanel(g, right, cardTop, panelWidth, bottom - cardTop, palette().background);
            drawStakeCaption(g, t("stake"));
            MineBoard board = mineBoard();
            drawPayout(g,stakeX(),stakeWidth(),board.active()?board.payout():initialPayout(),
                    null,mx,my,mineRandomY(),stakeLayout().minePayoutY());
            drawMineAutoPanel(g, gridFrame.x(), gridFrame.w());
        } else if (section == CASES) {
            int right = crashControlsX(), controlsWidth = left + room - right, cardTop = top + 14;
            insetPanel(g, right, cardTop, controlsWidth, bottom - cardTop, palette().background);
            drawStakeCaption(g, t("stake"));
            draw(g,t("cases.difficulty").getString(),stakeX(),stakeLayout().nextCaptionY(),palette().secondaryText(),stakeWidth());
            if (casesView.draw(g, font, left, cardTop, right - left - 6, bottom - cardTop, caseDifficulty,
                    visible == null ? null : lastResult(visible, CASES), now, fullscreen())) {
                playCaseSpinSound(now);
            }
        } else if (section == ROULETTE) {
            drawRoulettePage(g, left, top, room, mx, my, now);
        } else if (section == UPGRADER) {
            int right = crashControlsX(), controlsWidth = left + room - right;
            insetPanel(g, right, top + 14, controlsWidth, bottom - top - 14, palette().background);
            drawStakeCaption(g, t("stake"));
            var shortcuts = upgradeShortcuts();
            int shortcutsX=stakeX(),shortcutsWidth=stakeWidth();
            GamblingCards.text(g, font, t("target"), shortcutsX + shortcutsWidth / 2, shortcuts.targetTitleY(),
                    shortcutsWidth, Math.min(1, shortcuts.targetTitleHeight() / (float) font.lineHeight), palette().text);
            drawUpgradeLimit(g, shortcutsX, shortcutsWidth, mx, my, shortcuts);
            float titleScale = Math.min(.88f, shortcuts.titleHeight() / (float) font.lineHeight);
            centered(g, t("upgrade.shortcuts.chance").getString(), shortcutsX + shortcutsWidth / 2,
                    shortcuts.chanceTitleY(), titleScale, shortcutsWidth - 4, palette().secondaryText());
            centered(g, t("upgrade.shortcuts.multiplier").getString(), shortcutsX + shortcutsWidth / 2,
                    shortcuts.multiplierTitleY(), titleScale, shortcutsWidth - 4, palette().secondaryText());
            drawUpgrader(g, left, top + 14, right - left - 6, bottom, now, anim);
        } else if (section == SLOTS) {
            int right = crashControlsX(), cardTop = top + 14;
            insetPanel(g,right,cardTop,left+room-right,bottom-cardTop,palette().background);
            drawStakeCaption(g, t("stake"));
            int progressY=slotsProgressY(),progressWidth=stakeWidth();
            boolean rightHasDetail = bottom - ACTION_INSET - SLOT_ACTION_HEIGHT - progressY >= 49;
            var board = slotsBoard();
            slotsView.draw(g, font, board.x(), board.y(), board.w(), board.h(), now, !rightHasDetail);
            slotsView.drawProgress(g,font,stakeX(),progressY,progressWidth,rightHasDetail,now);
            Component progressTip=slotsView.progressTooltip(stakeX(),progressY,progressWidth,mx,my);
            if (progressTip != null) setTooltipForNextRenderPass(font.split(progressTip, Math.min(220, width - 16)),
                    DefaultTooltipPositioner.INSTANCE, false);
        } else if (section == PLINKO) {
            drawPlinko(g, mx, my, now);
        } else if (section == LOTTERY) {
            int right = crashControlsX(), cardTop = top + 14;
            insetPanel(g, right, cardTop, left + room - right, bottom - cardTop, palette().background);
            drawStakeCaption(g, LotteryView.t("price"));
            int minY=LaptopLayoutGrid.after(stakeLayout().lotteryPaytableY()+18);
            if(minY+font.lineHeight+LaptopLayoutGrid.GAP<=actionY()-20)GamblingCards.text(g,font,
                LotteryView.t("minimum",UsdtAmounts.exact(state==null?LotteryRules.MIN_PRICE:minimumWager())),
                stakeX()+stakeWidth()/2,minY,stakeWidth(),.9f,palette().secondaryText());
            lottery.draw(g, font, lotteryBoard(), now);
        } else if (section == HISTORY) {
            int rows = historyRows();
            historyMotion.update(scroll,maxScroll(),System.nanoTime());
            int first=historyMotion.first(),shift=historyMotion.displacement(HISTORY_ROW);
            drawHistory(g,left,historyTop(),room-13,rows,first,shift,mx,my);
            var results = filteredHistory();
            if (!results.isEmpty()) {
                draw(g, t("history.range", first + 1, Math.min(results.size(), first + rows),
                        results.size()).getString(), left, y + h - 21, palette().secondaryText(), room);
            }
        } else if (section == STATS && visible != null) {
            if (statsFilter == CASES) drawCasesStatistics(g, left, top + 59, room, mx, my);
            else if (statsFilter == SLOTS) drawSlotsStats(g, left, room, mx, my);
            else if (statsFilter == PLINKO) drawPlinkoStats(g, left, top + 39, room, mx, my);
            else if (statsFilter == LOTTERY) lotteryStats.statistics(g, font, visible.lottery().getCompoundOrEmpty("stats"),
                lotteryStatsTab, new GamblingCards.Box(left, y + 102, room, bottom - y - 102));
            else drawStatistics(g, left, top + 39, room, mx, my);
        }

        if (section < CRASH || section > PLINKO) return;
        int footer = y + 24;
        if (state == null) {
            draw(g, t("connecting").getString(), left, footer + 1, palette().secondaryText(), room);
        } else if (section == SLOTS && lottery.active() && !slotsView.active()) {
            draw(g, t("status.lottery_active").getString(), left, footer + 1, palette().warning(), room);
        } else if (section != SLOTS && slotsView.active()) {
            draw(g,t("status.slots_resume").getString(),left,footer+1,palette().warning(),room);
        } else if (section == ROULETTE && spinning(now)) {
            draw(g, t("roulette.spinning").getString(), left, footer + 1, palette().accent, room);
        } else if (section == UPGRADER && upgradeSpinning(now)) {
            draw(g, t("upgrade.rolling").getString(), left, footer + 1, palette().accent, room);
        } else if (!message.isEmpty()) {
            int ink = switch (message) {
                case "mine_pick", "stale", "auto" -> palette().warning();
                default -> palette().loss();
            };
            draw(g, t("status." + message, format(SlotsRules.MIN_BUY)).getString(), left, footer + 1, ink, room);
        }
    }

    private void drawHistory(GuiGraphicsExtractor g, int left, int y, int room, int rows, int offset, int shift, int mx, int my) {
        List<Result> list = filteredHistory();
        if (list.isEmpty()) draw(g, t(historyFilter == 0 ? "empty" : "history.empty.game").getString(), left, y, palette().secondaryText(), room);
        int end=y+rows*HISTORY_ROW-3;
        boolean inside=my>=y&&my<end;
        g.enableScissor(left,y,left+room,end);
        try{
        for (int i=offset;i<Math.min(list.size(),offset+rows+(shift>3?1:0));i++) {
            Result r = list.get(i);
            var plinkoRound = r.game() == PLINKO ? PlinkoState.find(PlinkoState.history(visible.plinko()), r.id()) : null;
            String detail = switch (r.game()) {
                case CRASH -> r.detail() < 0 ? "—" : multiple(r.detail());
                case ROULETTE -> "#" + r.detail();
                case SLOTS -> multiple(r.detail());
                case PLINKO -> PlinkoView.t("history_detail", r.detail() >> 2, PlinkoView.difficulty(r.detail() & 3)).getString()
                        + " · " + PlinkoView.ratio(r.payout(), r.wager());
                case LOTTERY -> LotteryView.name(LotteryRules.Type.fromId(r.detail())).getString();
                case MINES -> RoundHistoryBar.minesLabel(r) + "  ·  " + t("mines.safe", r.detail()).getString();
                case CASES -> {
                    var drop = CasesRules.Outcome.decode(r.detail());
                    yield CasesView.multiplier(drop.multiplier()) + " · " + CasesView.itemName(drop.item()).getString()
                            + " · " + t(drop.difficulty().key()).getString();
                }
                default -> t(r.payout() > 0 ? "success" : "loss").getString();
            };
            long delta = r.payout() - r.wager();
            int row = y + HISTORY_ROW * (i - offset) - shift;
            boolean openTicket = inside && (r.game() == LOTTERY || plinkoRound != null) && mx >= left && mx < left + room && my >= row && my < row + HISTORY_ROW - 3;
            insetPanel(g, left, row, room, HISTORY_ROW - 3, openTicket ? palette().hover
                : i % 2 == 0 ? palette().background : palette().card);
            if (openTicket) setTooltipForNextRenderPass(font.split(plinkoRound == null ? LotteryView.t("history_view")
                : PlinkoView.t("ball_count", com.sss.cryptoeconomy.PortNbt.intArray(plinkoRound,"paths").length), Math.min(160, width - 16)),
                DefaultTooltipPositioner.INSTANCE, false);
            String change = signed(BigInteger.valueOf(delta)) + " USDT";
            int changeWidth = Math.min(room / 2, font.width(change));
            draw(g, t(SECTIONS[r.game()]).getString() + " " + detail + "  •  " + format(r.wager()),
                    left + 5, row + 6, palette().text, room - changeWidth - 16);
            int ink = delta < 0 ? palette().loss() : palette().flat()
                    ? delta == 0 ? palette().secondaryText() : palette().winText() : palette().accentText();
            draw(g, change, left + room - changeWidth - 5, row + 6, ink, changeWidth);
            if (inside && (r.game() == CASES || r.game() == CRASH || r.game() == SLOTS) && mx >= left && mx < left + room
                    && my >= row && my < row + HISTORY_ROW - 3) {
                showRoundTooltip(r);
            }
        }
        }finally{g.disableScissor();}
    }

    private void showRoundTooltip(Result result) {
        if (result.game() == CASES) {
            casesTooltip = CasesTooltip.history(result);
        } else {
            if (tooltipFromFocus) return;
            int wrap = Math.max(1, Math.min(260, width - 16));
            var tooltip = RoundHistoryBar.tooltip(result, true);
            int badgeIndex = tooltip.numberBadgeRow();
            if (badgeIndex < 0) {
                setTooltipForNextRenderPass(tooltip.lines().stream()
                        .flatMap(line -> font.split(line, wrap).stream()).toList(),
                        DefaultTooltipPositioner.INSTANCE, false);
                return;
            }
            int badgeRoom = font.width(Integer.toString(result.detail())) + 2 * NUMBER_BADGE_PAD + NUMBER_BADGE_GAP;
            var lines = new ArrayList<FormattedCharSequence>();
            int badgeRow = -1;
            for (int i = 0; i < tooltip.lines().size(); i++) {
                int room = i == badgeIndex ? Math.max(24, wrap - badgeRoom) : wrap;
                var wrapped = font.split(tooltip.lines().get(i), room);
                lines.addAll(wrapped);
                if (i == badgeIndex) {
                    if (wrapped.isEmpty()) lines.add(Component.empty().getVisualOrderText());
                    badgeRow = lines.size() - 1;
                }
            }
            setTooltipForNextRenderPass(lines, DefaultTooltipPositioner.INSTANCE, false);
            rouletteTooltipBadge = new RouletteTooltipBadge(badgeRow, result.detail());
        }
    }

    private void drawHome(GuiGraphicsExtractor g, int left, int top, int room) {
        centered(g, getTitle().getString(), left + room / 2, top - 2, 1.35f, room, palette().text);
        if (palette().flat()) {
            int center = left + room / 2;
            int titleHalf = Math.round(font.width(getTitle().getString()) * 1.35f / 2);
            int length = Math.min(48, room / 2 - titleHalf - 15);
            if (length >= 7) {
                GamblingShapes.rect(g, center - titleHalf - 9 - length, top + 3, length, 1, .5f, palette().border);
                GamblingShapes.rect(g, center + titleHalf + 9, top + 3, length, 1, .5f, palette().border);
            }
            GamblingCards.text(g, font, t("home.subtitle"), center, top + 17, room, 1, palette().secondaryText());
        } else {
            draw(g, t("home.subtitle").getString(), left, top + 17, palette().secondaryText(), room);
        }
        if (displayedGames == 0) {
            var grid = homeGrid();
            var empty = font.split(t(state == null ? "config.loading" : "home.no_games"), Math.max(1, room - 20));
            int lineY = grid.y() + (grid.h() - empty.size() * font.lineHeight) / 2;
            for (var line : empty) {
                GamblingTheme.drawText(g, font, line, left + (room - font.width(line)) / 2, lineY, palette().secondaryText());
                lineY += font.lineHeight;
            }
        }
        int info = homeInfoY();
        insetPanel(g, left, info, room, 54, palette().background);
        draw(g, t("emc.shortcuts").getString(), left + 6, info + 4, palette().text, room - 12);
        String[] shortcuts = {"k", "m", "b", "t"};
        for (int i = 0; i < shortcuts.length; i++) {
            var cell = GamblingCards.rowCell(left + 6, info + 15, room - 12, 14, shortcuts.length, 3, i);
            if (palette().flat()) {
                GamblingShapes.rect(g, cell.x(), cell.y() + 1, cell.w(), cell.h(), 5, palette().raisedDepth());
                GamblingShapes.outline(g, cell.x(), cell.y(), cell.w(), cell.h(), 5, palette().border,
                        mix(palette().card, palette().panel, .50f));
            } else insetPanel(g, cell.x(), cell.y(), cell.w(), cell.h(), palette().card);
            GamblingCards.text(g, font, t("home.shortcut." + shortcuts[i]), cell.center(),
                    info + 18, cell.w() - 3, 1, palette().secondaryText());
        }
        GamblingCards.text(g, font, t("home.combine"), left + room / 2, info + 33, room - 12, 1, palette().secondaryText());
        GamblingCards.text(g, font, t("home.example"), left + room / 2, info + 43, room - 12, 1, palette().accent);
    }

    private static final int HOME_INFO_BODY_TOP = 43;
    private static final int HOME_INFO_CLOSE_HEIGHT = 19, HOME_INFO_CLOSE_INSET = 7;

    private record HomeInfoContent(int width, int height, int blurbHeight, int rulesTitleY,
                                   List<FormattedCharSequence> description,
                                   List<List<FormattedCharSequence>> rules) {}

    private record HomeInfoLayout(int game, int width, int height, HomeInfoContent content,
                                  double left, double top, float scale) {
        GamblingCards.Box close() {
            return new GamblingCards.Box(10, content.height() - HOME_INFO_CLOSE_INSET - HOME_INFO_CLOSE_HEIGHT,
                    content.width() - 20, HOME_INFO_CLOSE_HEIGHT);
        }

        boolean closeContains(double x, double y) {
            return close().contains((x - left) / scale, (y - top) / scale);
        }
    }

    private HomeInfoContent measureHomeInformation(Component blurb, String[] paragraphs, int dialogWidth) {
        // Match the actual insets of the blurb and the bulleted rule lines below.
        var description = font.split(blurb, dialogWidth - 38);
        int blurbHeight = 10 + font.lineHeight * description.size();
        int titleY = HOME_INFO_BODY_TOP + blurbHeight + 5;
        int lineY = titleY + font.lineHeight + 2;
        var rules = new ArrayList<List<FormattedCharSequence>>();
        for (String paragraph : paragraphs) {
            if (paragraph.isBlank()) continue;
            var lines = font.split(Component.literal(paragraph.strip()), dialogWidth - 36);
            if (!rules.isEmpty()) lineY += 4;
            rules.add(lines);
            lineY += lines.size() * (font.lineHeight + 1);
        }
        int dialogHeight = lineY + 8 + HOME_INFO_CLOSE_HEIGHT + HOME_INFO_CLOSE_INSET;
        return new HomeInfoContent(dialogWidth, dialogHeight, blurbHeight, titleY, description, rules);
    }

    private HomeInfoLayout homeInfoLayout() {
        if (homeInfoLayout != null && homeInfoLayout.game() == homeInfoGame
                && homeInfoLayout.width() == width && homeInfoLayout.height() == height) return homeInfoLayout;

        int availableWidth = Math.max(1, width - 2 * Math.min(9, width / 12));
        int availableHeight = Math.max(1, height - 2 * Math.min(8, height / 12));
        var blurb = t("card." + SECTIONS[homeInfoGame]);
        String[] paragraphs = homeRules(homeInfoGame).getString()
                .split("(?<=[.!?])\\s+|(?<=[\\u3002\\uFF01\\uFF1F])\\s*|\\R+");
        int preferred = Math.max(155, Math.min(availableWidth, 300));
        var best = measureHomeInformation(blurb, paragraphs, preferred);
        float scale = homeInfoScale(best, availableWidth, availableHeight);
        // Keep normal-size text wherever widening fits it. Only shrink when no candidate fits;
        // very short viewports can benefit from slightly wider wrapping even at subpixel scale.
        for (int candidate = preferred; scale < 1f && candidate < 490; ) {
            int limit = candidate < availableWidth ? Math.min(490, availableWidth) : 490;
            candidate = Math.min(limit, candidate + 24);
            var measured = measureHomeInformation(blurb, paragraphs, candidate);
            float next = homeInfoScale(measured, availableWidth, availableHeight);
            if (next > scale) {
                best = measured;
                scale = next;
            }
        }
        homeInfoLayout = new HomeInfoLayout(homeInfoGame, width, height, best,
                (width - best.width() * (double) scale) / 2, (height - best.height() * (double) scale) / 2, scale);
        return homeInfoLayout;
    }

    private static float homeInfoScale(HomeInfoContent content, int width, int height) {
        return Math.min(1f, Math.min(width / (float) content.width(), height / (float) content.height()));
    }

    private void drawHomeInformation(GuiGraphicsExtractor g, int mx, int my) {
        var info = homeInfoLayout();
        var content = info.content();
        var p = palette();
        int game = homeInfoGame, accent = GamblingCards.gameColor(game);
        int edge = mix(p.dialogBorder(), accent, .42f);
        g.pose().pushMatrix();
        try {
            g.nextStratum();
            g.fill(0, 0, width, height, 0x9a000000);
            g.pose().translate((float)(info.left()),(float)(info.top()));
            g.pose().scale((float)(info.scale()),(float)(info.scale()));
            GamblingShapes.outline(g, 0, 0, content.width(), content.height(), 8, edge, p.panel);
            int headerLeft = 13, headerTop = 11;
            GamblingButton.gameIcon(g, game, headerLeft, headerTop, 18);
            draw(g, t(SECTIONS[game]).getString(), headerLeft + 29, headerTop + 5, p.text, content.width() - 56);
            GamblingShapes.rect(g, headerLeft, headerTop + 24, content.width() - 26, 1, .5f, edge);

            GamblingShapes.rect(g, headerLeft, HOME_INFO_BODY_TOP, content.width() - 26, content.blurbHeight(), 5,
                    mix(p.inset(), accent, p.flat() ? .10f : .16f));
            int lineY = HOME_INFO_BODY_TOP + 5;
            for (var line : content.description()) {
                GamblingTheme.drawText(g, font, line, headerLeft + 6, lineY, p.secondaryText());
                lineY += font.lineHeight;
            }
            draw(g, t("home.modal_rules").getString(), headerLeft + 3, content.rulesTitleY(),
                    GamblingCards.textAccent(accent), content.width() - 32);
            lineY = content.rulesTitleY() + font.lineHeight + 2;
            for (var paragraph : content.rules()) {
                GamblingShapes.rect(g, headerLeft + 1, lineY + 3, 3, 3, 1.5f, edge);
                for (var line : paragraph) {
                    GamblingTheme.drawText(g, font, line, headerLeft + 10, lineY, p.text);
                    lineY += font.lineHeight + 1;
                }
                lineY += 4;
            }
            GamblingCards.buttonFace(g, font, info.close(), t("home.modal_close"), accent, true,
                    info.closeContains(mx, my) ? 1 : 0);
        } finally {
            g.pose().popMatrix();
        }
    }

    private static Component homeRules(int game) {
        return switch (game) {
            case CRASH -> t("home.rules.crash", GamblingRules.CRASH_MAX_MULTIPLIER / 100);
            case ROULETTE -> t("home.rules.roulette");
            case UPGRADER -> t("home.rules.upgrader");
            case MINES -> t("home.rules.mines", GamblingRules.MINE_CELLS - 1);
            case CASES -> t("home.rules.cases", CasesRules.Difficulty.ALL.size(), CasesRules.ITEM_COUNT,
                    CasesRules.Difficulty.HARD.drops.get(CasesRules.SUPREME).multiplier() / 100);
            case SLOTS -> t("home.rules.slots", SlotsRules.MAX_WIN);
            case PLINKO -> t("home.rules.plinko");
            case LOTTERY -> t("home.rules.lottery", LotteryRules.Type.LUCKY.maximum, LotteryRules.Type.TREASURE.maximum);
            default -> Component.empty();
        };
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontalAmount, double amount) {
        if (homeInfoGame != 0) return true;
        if (plinkoDialogVisible()) return true;
        if (lottery.modal()) { lottery.scrollDialog(amount); return true; }
        if (caseDrops) return true;
        if (section == SLOTS && slotsView.modal(Util.getMillis())) {
            slotsView.scrollDialog(amount);
            return true;
        }
        if (panViewport(mx, my, amount)) return true;
        if (compactViewport() && !insideViewport(mx, my)) return true;
        if (section == STATS && statsFilter == SLOTS && mx >= body && mx < body + bodyWidth
                && my >= slotsStatsTop() && my < bottom) {
            slotsStats.scroll(amount);
            return true;
        }
        if (section == SETTINGS && mx >= body && mx < body + bodyWidth && my >= settingsTop() && my < settingsBottom()) {
            settingsScroll = Math.max(0, Math.min(settingsMaxScroll(), settingsScroll - (int) Math.signum(amount) * 24));
            layoutSettings();
            return true;
        }
        if (section == HISTORY && state != null && mx >= body && mx < body + bodyWidth
                && my >= y + 34 && my < y + h - 8) {
            scroll = Math.max(0, Math.min(maxScroll(), scroll - (int)Math.signum(amount)));
            if (historySlider != null) historySlider.sync();
            return true;
        }
        if (section == STATS && statsFilter == LOTTERY && mx >= body && mx < body + bodyWidth
                && my >= y + 102 && my < bottom) {
            lotteryStats.scroll(amount);
            return true;
        }
        if (section == STATS && (statsFilter == CASES || statsFilter == PLINKO) && mx >= body && mx < body + bodyWidth
                && my >= y + (statsFilter == PLINKO ? 83 : 103) && my < bottom) {
            detailsStatsScroll = Math.max(0, Math.min(detailsStatsMaxScroll, detailsStatsScroll - (int) Math.signum(amount) * 24));
            return true;
        }
        return super.mouseScrolled(mx, my, horizontalAmount, amount);
    }

    private int historyRows() {
        return Math.max(1, (h - (historyTop() - y) - 25) / HISTORY_ROW);
    }

    private void drawRoulettePage(GuiGraphicsExtractor g, int left, int top, int room, int mx, int my, long now) {
        int right = crashControlsX(), cardTop = top + 14;
        int centerRoom = right - left - 6, controls = left + room - right;
        int panelHeight = bottom - cardTop;
        RouletteBackdrop.draw(g, left, cardTop, centerRoom, panelHeight);
        insetPanel(g, right, cardTop, controls, panelHeight, palette().background);
        drawStakeCaption(g, t("stake"));

        var wheel = rouletteLayout();
        if (wheel.diameter() > 0) {
            drawRouletteWheel(g, wheel.centerX(), wheel.centerY(), wheel.diameter(), now);
            drawRouletteResult(g, wheel, mx, my, now);
        }

        if (state != null) {
            long bet = Math.min(number(wager), GamblingWagers.maximum(state.limits(), ROULETTE, choice, null));
            int pockets = GamblingRules.rouletteWinningPockets(choice);
            String odds = percent(pockets / 37.0);
            double coefficient = state.limits().rtp() * 37.0 / (GamblingRules.SCALE * pockets);
            String multiplier = String.format(Locale.ROOT, "%.2f\u00d7", coefficient);
            BigInteger payout = BigInteger.valueOf(GamblingRules.roulettePayout(bet, state.limits().rtp(), choice));
            String amount = UsdtAmounts.exact(payout) + " USDT";
            String compactAmount = UsdtAmounts.compact(payout) + " USDT";
            int summaryX = stakeX(), summaryWidth = stakeWidth();
            int summaryY=stakeLayout().nextY();
            RouletteStakeSummary.draw(g, font, summaryX, summaryY, summaryWidth, odds, multiplier, amount, compactAmount);
            if (mx >= summaryX && mx < summaryX + summaryWidth && my >= summaryY
                    && my < summaryY + RouletteStakeSummary.HEIGHT) {
                int wrap = Math.max(1, Math.min(260, width - 16));
                setTooltipForNextRenderPass(RouletteStakeSummary.details(odds, multiplier, amount).stream()
                        .flatMap(line -> font.split(line, wrap).stream()).toList(), DefaultTooltipPositioner.INSTANCE, false);
            }
        }
    }

    private void drawRouletteWheel(GuiGraphicsExtractor g, int centerX, int centerY, int diameter, long now) {
        boolean moving = spinning(now);
        double rotation = moving
                ? rouletteSpinFrom + (rouletteSpinTo - rouletteSpinFrom)
                        * SpinAnimation.reelProgress((now - rouletteSpinAt) / (double) rouletteDuration, rouletteDuration)
                : rouletteRestRotation;
        int step = rouletteMotionStep(rotation);
        if (moving && step != rouletteSoundStep) {
            rouletteSoundStep = step;
            playCaseSpinSound(now, .65f);
        }
        int glow = 0;
        if (rouletteCard != null) {
            int outcome = rouletteCard.outcome();
            int color = outcome > 0 ? palette().win() : outcome < 0 ? palette().loss() : 0;
            float strength = RouletteWheel.pointerGlowStrength(now, rouletteShownAt, rouletteHiddenAt);
            glow = GamblingMesh.alpha(color, Math.round((color >>> 24) * strength));
        }

        RouletteWheel.render(g, font, centerX, centerY, diameter, rotation, glow);
    }

    private static int rouletteMotionStep(double degrees) {
        return (int) Math.floor(degrees * ROULETTE_POCKETS / 360.0 + .5);
    }

    private int crashColor(long now, int target, boolean animated) {
        float progress = animated ? (float) ease((now - crashColorAt) / 260.0) : 1;
        int current = mix(crashColorFrom, crashColorTo, progress);
        if (target == crashColorTo) return current;
        crashColorFrom = current;
        crashColorTo = target;
        crashColorAt = now;
        return animated ? current : target;
    }

    private static double crashCeilingTarget(double multiplier, int step) {
        if (step > 2) return step * 4;
        // Open up headroom before the curve reaches 4x, without snapping from 4x to 8x.
        double zoom = Math.max(0, Math.min(1, (multiplier - 3) / 3));
        double blend = zoom * zoom * (3 - 2 * zoom);
        return CRASH_INITIAL_CEILING + (8 - CRASH_INITIAL_CEILING) * blend;
    }

    private void crashChart(GuiGraphicsExtractor g, int x, int y, int w, int h, int at, int color, Result cashout,
                            long now, boolean animated) {
        insetPanel(g, x, y, w, h, palette().flat() ? palette().inset() : palette().background);
        boolean active = running();
        boolean continued = cashout != null && cashout.finalCrash() >= cashout.detail();
        boolean reset = !animated || crashFrame == 0 || active && !crashWasRunning;
        double frameBlend = reset ? 1 : -Math.expm1(-Math.max(0, now - crashFrame) / 55.0);
        if (continued) {
            crashVisual = crashPlayback == null ? cashout.finalCrash() : crashPlayback.multiplier(now);
        } else if (reset) {
            crashVisual = at;
        } else {
            crashVisual += (at - crashVisual) * frameBlend;
        }
        crashWasRunning = active;
        crashFrame = now;

        double multiplier = Math.max(1, crashVisual / 100);
        int maxMultiplier = GamblingRules.CRASH_MAX_MULTIPLIER / GamblingRules.HUNDREDTHS;
        double scaleMultiplier = continued ? multiplier : Math.max(multiplier, at / 100.0);
        double requiredStep = (scaleMultiplier - 1) / 3;
        int step = maxMultiplier / 4;
        for (int candidate : CRASH_GRID_STEPS) {
            if (candidate < requiredStep) continue;
            step = candidate;
            break;
        }
        double targetCeiling = crashCeilingTarget(scaleMultiplier, step);
        crashCeiling = reset ? targetCeiling : crashCeiling + (targetCeiling - crashCeiling) * frameBlend;
        double ceiling = Math.min(maxMultiplier, Math.max(multiplier + .01, crashCeiling));
        int x0 = x + Math.max(30, font.width("x" + maxMultiplier) + 10), x1 = x + w - 8, y0 = y + h - 8;
        if (x1 <= x0 || h <= 16) return;
        int plotHeight = h - 16;
        int lastLine = step == 1 ? CRASH_INITIAL_CEILING - 1 : 4;
        for (int i = 0; i <= lastLine; i++) {
            int value = step == 1 ? 1 + i : i == 0 ? 1 : i * step;
            double height = (value - 1) / (ceiling - 1);
            if (height > 1.01) continue;
            int lineY = y0 - (int) Math.round(plotHeight * Math.min(1, height));
            g.horizontalLine(x0, x1, lineY, palette().chartGrid());
            GamblingTheme.drawText(g, font, "x" + value, x + 5, lineY - 4, palette().secondaryText());
        }
        double end = Math.log(multiplier) / Math.log(ceiling);
        float glow = continued ? 0 : resultGlow.amount(CRASH, now, animated);
        int postColor = mix(palette().secondaryText(), palette().accentText(), .25f);
        int trace = continued ? palette().accentText() : color;
        if (palette().flat()) {
            if (active || continued || cashout == null && at == 100) trace = mix(trace, palette().text, .48f);
            postColor = mix(postColor, palette().text, .45f);
        }
        double split = continued ? Math.log(cashout.detail() / 100.0) / Math.log(ceiling) : -1;
        g.enableScissor(x0 - 6, y + 2, x + w - 2, y + h - 2);
        try {
            GamblingPlots.curve(g, x0, y0, x1 - x0, plotHeight, ceiling, end, trace,
                    resultGlow.color(), glow, split, postColor);
        } finally {
            g.disableScissor();
        }

        int center = x + w / 2;
        String label = multiple(continued ? (int) Math.floor(crashVisual + 1e-8) : at);
        float limit = fullscreen() ? Math.min(4.3f, 2.4f + Math.max(0, Math.min(w - 180, h - 105)) / 165f) : 2.4f;
        float labelScale = Math.min(limit, (float) (w - 18) / font.width(label));
        double labelEdge = center + font.width(label) * labelScale / 2 + 7;
        double edgeFraction = Math.min(end, Math.max(0, (labelEdge - x0) / Math.max(1, x1 - x0)));
        int labelY = (int) Math.min(y + h / 2 - 10, GamblingPlots.curveY(y0, plotHeight, ceiling, edgeFraction)
                - labelScale * font.lineHeight - 6);
        if (continued) color = postColor;
        if (palette().flat() && (active || continued || cashout == null && at == 100))
            color = mix(color, palette().text, .70f);
        glowingText(g, label, center, Math.max(y + 3, labelY), labelScale, w - 18, color,
                glow > 0 ? resultGlow.color() : color, 0.45f + glow * 0.75f);
    }

    private void drawUpgrader(GuiGraphicsExtractor g, int left, int top, int width, int controls, long now, boolean anim) {
        long stake = number(wager), targetPayout = number(target);
        double chance = state != null && stake > 0 && targetPayout > stake
                ? GamblingRules.upgradeChance(stake, targetPayout, state.limits().rtp()) : 0;
        long elapsed = now - upgradeSpinAt;
        boolean showingRoll = upgradeSpinAt != 0 && elapsed < (upgradeDuration + UPGRADE_RESULT_HOLD);
        boolean spinning = showingRoll && anim && elapsed < upgradeDuration;
        boolean result = showingRoll && !spinning && roundReveal.pending() == null;
        double shownChance = showingRoll ? upgradeChanceAtBet : chance;
        if (!anim || dialFrame == 0) dialChance = shownChance;
        else dialChance += (shownChance - dialChance) * -Math.expm1(-(now - dialFrame) / 85.0);
        if (Math.abs(dialChance - shownChance) < 0.000001) dialChance = shownChance;
        dialFrame = now;

        int grade = GamblingRules.upgradeGrade(shownChance);
        int color = palette().risk(grade);
        int resultColor = upgradeWon ? palette().win() : palette().loss();
        double spinProgress = anim ? Math.min(1, elapsed / (double) upgradeDuration) : 1;
        int radius = 62;
        float wheelScale = Math.min(fullscreen() ? 3.2f : 1.5f, Math.min(width - 8, controls - top - 8) / 150f);
        float cx = left + width / 2f, cy = top + (controls - top) / 2f;
        if (wheelScale > 0) {
            if (showingRoll) {
                double eased = SpinAnimation.progress(spinProgress);
                dialPointer = spinFrom + (spinTo - spinFrom) * eased;
                int step = (int) Math.floor(dialPointer * GamblingPlots.DIAL_MARKS);
                if (spinning && step != upgradeSoundStep) {
                    upgradeSoundStep = step;
                    playCaseSpinSound(now, .50f);
                }
            } else {
                dialPointer = 0.5 + dialChance / 2;
            }
            double resultAge = anim ? Math.max(0, elapsed - upgradeDuration) : 400;
            float tint = result ? (float) ease(resultAge / 360.0) : 0;
            float flash = result ? resultGlow.amount(UPGRADER, now, anim) : 0;
            g.pose().pushMatrix();
            g.pose().translate((float)(cx),(float)(cy));
            g.pose().scale((float)(wheelScale),(float)(wheelScale));
            try {
                GamblingPlots.dial(g, 0, 0, radius, dialChance, dialPointer, resultColor, flash);
                if (!showingRoll && (target == null || target.getValue().isBlank())) {
                    centered(g, t("upgrade.enter_target").getString(), 0, -font.lineHeight / 2,
                            1.05f, radius * 2 - 24, palette().secondaryText());
                    return;
                }

                float scale = 1.95f * (1 + flash * 0.19f);
                int ink = mix(palette().text, resultColor, tint);
                int glow = result ? mix(color, resultColor, tint) : color;
                glowingText(g, percent(showingRoll ? shownChance : dialChance), 0, -11, scale, radius * 2 - 24,
                        ink, glow, 0.42f + flash * 0.52f);
                String status = spinning ? "upgrade.rolling" : result ? (upgradeWon ? "success" : "loss")
                        : "upgrade.grade." + UPGRADE_GRADES[grade];
                if (result) glowingText(g, t(status).getString(), 0, 8, 1, radius * 2 - 21, ink, resultColor, .20f + flash * .23f);
                else centered(g, t(status).getString(), 0, 8, 1f, radius * 2 - 21, color);
            } finally {
                g.pose().popMatrix();
            }
        }
    }

    private void glowingText(GuiGraphicsExtractor g, String label, int x, int y, float size, int width,
                             int ink, int glow, float strength) {
        int measured = Math.max(1, font.width(label));
        float scale = Math.min(size, (float) width / measured);
        g.pose().pushMatrix();
        try {
            g.pose().translate((float)(x),(float)(y));
            int glowColor = GamblingMesh.alpha(glow, (int) (strength * 28));
            for (int i = 0; i < 8; i++) {
                double angle = i * Math.PI / 4;
                g.pose().pushMatrix();
                g.pose().translate((float)(1.05 * Math.cos(angle)),(float)(1.05 * Math.sin(angle)));
                g.pose().scale((float)(scale),(float)(scale));
                com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font, label, -measured / 2, 0, glowColor, false);
                g.pose().popMatrix();
            }
            g.pose().scale((float)(scale),(float)(scale));
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font, label, -measured / 2, 0, ink, false);
        } finally {
            g.pose().popMatrix();
        }
    }

    private void drawCasesStatistics(GuiGraphicsExtractor g, int x, int top, int room, int mx, int my) {
        CasesStatistics stats = visible.casesStats();
        int foot = stats.partial() ? 14 : 0;
        int limit = bottom - foot;
        int columns = room >= 300 ? 3 : 2;
        int content = switch (casesStatsTab) {
            case 1 -> CasesRules.ITEM_COUNT * 22;
            case 2 -> 3 * 52;
            default -> ((9 + columns - 1) / columns) * 44 + 30;
        };
        detailsStatsMaxScroll = Math.max(0, content - (limit - top));
        detailsStatsScroll = Math.min(detailsStatsScroll, detailsStatsMaxScroll);
        int contentY = top - detailsStatsScroll;
        g.enableScissor(x, top, x + room, limit);
        try {
            if (casesStatsTab == 1) drawCasesRarities(g, x, contentY, room, stats);
            else if (casesStatsTab == 2) drawCasesDifficulties(g, x, contentY, room, stats, mx, my >= top && my < limit ? my : -1);
            else drawStatistics(g, x, contentY, room, mx, my >= top && my < limit ? my : -1);
        } finally {
            g.disableScissor();
        }
        // The narrow rail fits the existing 8-unit inset without shortening the card grid.
        drawStatsScrollbar(g, x + room + 2, top, limit, content);
        if (stats.partial()) draw(g, t("cases.stats.partial").getString(), x, limit + 3, palette().secondaryText(), room);
    }

    private void drawStatsScrollbar(GuiGraphicsExtractor g, int x, int top, int end, int content) {
        if (detailsStatsMaxScroll == 0) return;
        int track = end - top;
        int thumb = Math.max(8, track * track / content);
        GamblingShapes.rect(g, x, top, 4, track, 2, palette().inset());
        GamblingShapes.rect(g, x, top + (track - thumb) * detailsStatsScroll / detailsStatsMaxScroll,
                4, thumb, 2, palette().border);
    }
    private void drawCasesRarities(GuiGraphicsExtractor g, int x, int y, int width, CasesStatistics stats) {
        long total = Math.max(stats.rounds(), visible.gameTotals().get(CASES).rounds());
        int labelWidth = Math.min(92, width / 3), barWidth = width - labelWidth - 57;
        for (int item = 0; item < stats.drops().size(); item++) {
            int row = y + item * 22;
            long count = stats.drops().get(item);
            insetPanel(g, x, row, width, 20, palette().background);
            CasesView.item(g, item, x + 3, row + 2);
            draw(g, CasesView.rarity(item).getString(), x + 23, row + 6, CasesView.rarityText(item), labelWidth - 3);
            int barX = x + labelWidth + 23;
            if (barWidth > 0) {
                GamblingShapes.rect(g, barX, row + 7, barWidth, 6, 3, palette().card);
                float fill = total == 0 ? 0 : (float) Math.min(barWidth, count * (double) barWidth / total);
                if (fill > 0) GamblingShapes.rect(g, barX, row + 7, fill, 6, 3, CasesView.border(item));
            }
            String value = EmcFormatter.exact(count);
            draw(g, value, x + width - 5 - Math.min(30, font.width(value)), row + 6, palette().text, 30);
        }
    }

    private void drawCasesDifficulties(GuiGraphicsExtractor g, int x, int y, int width, CasesStatistics stats, int mx, int my) {
        for (var difficulty : CasesRules.Difficulty.ALL) {
            var totals = stats.difficulties().get(difficulty.ordinal());
            BigInteger net = totals.paid().subtract(totals.wagered());
            int ink = net.signum() > 0 ? palette().winText() : net.signum() < 0 ? palette().loss() : palette().secondaryText();
            int top = y + difficulty.ordinal() * 52, left = x + 6, column = (width - 16) / 2;
            insetPanel(g, x, top, width, 48, palette().background);
            draw(g, t(difficulty.key()).getString(), left, top + 5, palette().accent, width - 12);
            String best = totals.rounds() == 0 ? "—" : CasesView.multiplier(totals.best());
            draw(g, t("cases.stats.opened").getString() + " · " + EmcFormatter.exact(totals.rounds()), left, top + 17, palette().text, column);
            draw(g, t("round.multiplier", best).getString(), left + column + 4, top + 17, palette().text, column);
            draw(g, t("round.wager", shortEmc(totals.wagered())).getString(), left, top + 28, palette().secondaryText(), column);
            draw(g, t("round.paid", shortEmc(totals.paid())).getString(), left + column + 4, top + 28, palette().secondaryText(), column);
            draw(g, t("net", (net.signum() > 0 ? "+" : "") + shortEmc(net)).getString(), left, top + 39, ink, width - 12);
            if (mx >= x && mx < x + width && my >= top && my < top + 48) {
                var lines = List.of(t("round.wager", format(totals.wagered())), t("round.paid", format(totals.paid())),
                        t("net", signed(net)));
                setTooltipForNextRenderPass(lines.stream().flatMap(line -> font.split(line, Math.min(260, this.width - 16)).stream())
                        .toList(), DefaultTooltipPositioner.INSTANCE, false);
            }
        }
    }

    private String shortEmc(BigInteger amount) {
        return UsdtAmounts.compact(amount);
    }

    private record StatCard(Component label, String icon, String value, BigInteger emc, boolean signed, int color) {
        StatCard(Component label, String icon, String value, int color) {
            this(label, icon, value, null, false, color);
        }

        StatCard(Component label, String icon, BigInteger amount, boolean signed, int color) {
            this(label, icon, (signed && amount.signum() > 0 ? "+" : "") + format(amount) + " USDT", amount, signed, color);
        }
    }

    private void drawStatistics(GuiGraphicsExtractor g, int x, int y, int width, int mx, int my) {
        boolean cases = statsFilter == CASES;
        int columns = width >= (cases ? 292 : 320) ? 3 : 2;
        int rows = ((cases ? 9 : 6) + columns - 1) / columns;
        boolean partial = visible.gameTotals().get(statsFilter).partial();
        int cardHeight = cases ? 38 : Math.min(54, (h - 133 - (partial ? 13 : 0)) / rows);
        drawStatistics(g, x, y, width, mx, my, columns, cardHeight);
    }

    private void drawStatistics(GuiGraphicsExtractor g, int x, int y, int room, int mx, int my, int columns, int cardHeight) {
        Totals stats = visible.gameTotals().get(statsFilter);
        BigInteger turnover = new BigInteger(stats.turnover()), paid = new BigInteger(stats.paid()), net = new BigInteger(stats.net());
        double wins = stats.rounds() == 0 ? 0 : (double) stats.wins() / stats.rounds();
        var p = palette();
        int netColor = net.signum() > 0 ? p.winText() : net.signum() < 0 ? p.loss() : p.text;
        var cards = new ArrayList<>(List.of(
                new StatCard(t("stats.label.turnover"), "↔", turnover, false, p.accent),
                new StatCard(t("stats.label.paid"), "↓", paid, false, p.accent),
                new StatCard(t("stats.label.net"), "±", net, true, netColor),
                new StatCard(t("stats.label.rounds"), "#", EmcFormatter.exact(stats.rounds()), p.text),
                new StatCard(t("stats.label.wins"), "+", EmcFormatter.exact(stats.wins()), p.winText()),
                new StatCard(t("stats.label.rate"), "%", statsFilter == PLINKO && stats.rounds() == 0 ? "—" : percent(wins), p.winText())));
        if (statsFilter == CASES) {
            var cases = visible.casesStats();
            cards.add(new StatCard(t("cases.stats.opened"), "#", EmcFormatter.exact(Math.max(stats.rounds(), cases.rounds())), p.text));
            cards.add(new StatCard(t("cases.stats.best"), "×", cases.rounds() == 0 ? "—" : CasesView.multiplier(cases.best()), p.accent));
            cards.add(new StatCard(t("cases.stats.biggest"), "↓", BigInteger.valueOf(cases.biggestPayout()), false, p.accent));
        }
        if (statsFilter == PLINKO) {
            var plinkoStats = visible.plinko().getCompoundOrEmpty("stats");
            cards.add(new StatCard(PlinkoView.t("balls"), "#", EmcFormatter.exact(plinkoStats.getLongOr("balls",0L)), p.text));
            cards.add(new StatCard(PlinkoView.t("single"), "•", EmcFormatter.exact(plinkoStats.getLongOr("single",0L)), p.text));
            cards.add(new StatCard(PlinkoView.t("mass_rounds"), "+", EmcFormatter.exact(plinkoStats.getLongOr("mass",0L)), p.text));
            cards.add(new StatCard(PlinkoView.t("best_ball"), "×", plinkoStats.getIntOr("bestBall",0) == 0 ? "—"
                    : PlinkoView.ratio(plinkoStats.getIntOr("bestBall",0), 10), p.accent));
            cards.add(new StatCard(PlinkoView.t("best_mass"), "×", plinkoStats.getLongOr("bestCost",0L) == 0 ? "—"
                    : PlinkoView.ratio(plinkoStats.getLongOr("bestPaid",0L), plinkoStats.getLongOr("bestCost",0L)), p.accent));
            cards.add(new StatCard(PlinkoView.t("maximum_paid"), "↓", BigInteger.valueOf(plinkoStats.getLongOr("max",0L)), false, p.accent));
        }
        int gap = 6;
        for (int i = 0; i < cards.size(); i++) {
            var box = GamblingCards.rowCell(x, y + i / columns * (cardHeight + gap), room, cardHeight, columns, gap, i % columns);
            drawStatCard(g, box, cards.get(i), mx, my, statsFilter == CASES || statsFilter == PLINKO);
        }
        int barY = y + ((cards.size() + columns - 1) / columns) * (cardHeight + gap) + 1;
        drawWinLossBar(g, x, barY, room, stats, wins);
        if (statsFilter == PLINKO) {
            String rtp = turnover.signum() == 0 ? "—" : new BigDecimal(paid.multiply(BigInteger.valueOf(100)))
                    .divide(new BigDecimal(turnover), 2, java.math.RoundingMode.HALF_UP).toPlainString() + "%";
            drawStatCard(g, new GamblingCards.Box(x, barY + 29, room, cardHeight),
                    new StatCard(t("lottery.personal_rtp"), "%", rtp, p.accent), mx, my, true);
        } else if (stats.partial() && statsFilter != CASES) {
            draw(g, t(statsFilter == 0 ? "stats.partial.all" : "stats.partial.game").getString(),
                    x, barY + 25, p.secondaryText(), room);
        }
    }

    private void drawStatCard(GuiGraphicsExtractor g, GamblingCards.Box box, StatCard card, int mx, int my, boolean fitLabel) {
        var p = palette();
        insetPanel(g, box.x(), box.y(), box.w(), box.h(), p.background);
        boolean roomy = box.h() >= 40;
        int labelY = box.y() + (roomy ? 5 : 3);
        drawText(g, font, card.icon(), box.x() + 6, labelY, card.color());
        String name = card.label().getString();
        int labelWidth = box.w() - 22;
        if (fitLabel && font.width(name) > labelWidth) {
            float scale = labelWidth / (float) Math.max(1, font.width(name));
            g.pose().pushMatrix();
            try {
                g.pose().translate((float)(box.x() + 17),(float)(labelY));
                g.pose().scale((float)(scale),(float)(scale));
                drawText(g, font, name, 0, 0, p.secondaryText());
            } finally { g.pose().popMatrix(); }
        } else {
            draw(g, name, box.x() + 17, labelY, p.secondaryText(), labelWidth);
        }
        String value = card.value();
        if (card.emc() != null) {
            value = (card.signed() && card.emc().signum() > 0 ? "+" : "") + shortEmc(card.emc());
            centered(g, "USDT", box.center(), box.y() + (roomy ? 34 : 22),
                    roomy ? .60f : .53f, box.w() - 12, p.secondaryText());
        }
        centered(g, value, box.center(), box.y() + (roomy ? 19 : 12), roomy ? 1.5f : 1.05f, box.w() - 12, card.color());
        if (box.contains(mx, my)) {
            setTooltipForNextRenderPass(font.split(Component.literal(name + " · " + card.value()), Math.min(260, this.width - 16)),
                    DefaultTooltipPositioner.INSTANCE, false);
        }
    }

    private void drawWinLossBar(GuiGraphicsExtractor g, int x, int barY, int room, Totals stats, double wins) {
        var p = palette();
        double losses = stats.rounds() == 0 ? 0 : (double) stats.losses() / stats.rounds();
        GamblingShapes.rect(g, x, barY, room, 8, 4, p.card);
        int winWidth = (int) Math.round(wins * room), loseWidth = (int) Math.round(losses * room);
        statsSegment(g, x, barY, room, x, x + winWidth, p.winBar());
        statsSegment(g, x, barY, room, x + winWidth, Math.min(x + room, x + winWidth + loseWidth), p.lossBar());
        draw(g, t("wins", EmcFormatter.exact(stats.wins())).getString(), x, barY + 13, p.winText(), room / 2);
        String lossesText = t("stats.losses", (stats.partial() && statsFilter == 0 ? "≥" : "") + EmcFormatter.exact(stats.losses())).getString();
        draw(g, lossesText, x + room / 2, barY + 13, p.loss(), room - room / 2);
    }
    private static void statsSegment(GuiGraphicsExtractor g, int x, int y, int width, int from, int to, int color) {
        if (to <= from) return;
        g.enableScissor(from, y - 1, to, y + 9);
        try {
            GamblingShapes.rect(g, x, y, width, 8, 4, color);
        } finally {
            g.disableScissor();
        }
    }


    private void exactTooltip(BigInteger value, boolean signed) {
        String exact = (signed && value.signum() > 0 ? "+" : "") + UsdtAmounts.exact(value);
        setTooltipForNextRenderPass(font.split(Component.literal(exact + " USDT"), Math.max(80, width - 24)),
                DefaultTooltipPositioner.INSTANCE, false);
    }

    private long initialPayout() {
        long amount = number(wager);
        int factor = autoField != null && autoEnabled().get() ? GamblingRules.parseCrashAutoTarget(autoField.getValue()) : -1;
        return factor > 0 ? GamblingRules.cappedPayout(amount, factor, 100) : amount;
    }

    private void drawPayout(GuiGraphicsExtractor g, int x, int width, long emc, Result cashout, int mx, int my,
                            int below, int minimumTop) {
        int center = x + width / 2;
        int titleHeight = font.lineHeight;
        var title = font.split(t(cashout == null ? "potential" : "cases.payout_label"), width - 8);
        int standardControls=GamblingLayout.target(this.width,height,false).controls()-2*LaptopLayoutGrid.PAD;
        int digitsScale=Math.min(width,standardControls)>=105?2:1;
        int cardHeight=2*LaptopLayoutGrid.GAP+title.size()*titleHeight+font.lineHeight*(digitsScale+1)+5;
        int y=minimumTop,available=below-stakeLayout().gap()-minimumTop;
        if(available<=0)return;
        // Anchor the payout at the same next-section boundary as the other games. Compact mines has room for two scaled lines.
        if(cardHeight>available){
            var exact=BigInteger.valueOf(emc);
            String amount=UsdtAmounts.exact(exact)+" USDT";
            if(font.width(amount)>width-2*LaptopLayoutGrid.GAP)amount=UsdtAmounts.compact(exact)+" USDT";
            insetPanel(g,x,y,width,available,palette().panel);
            float scale=Math.min(1f,Math.max(0f,(available-6f)/(2*font.lineHeight)));
            if(scale>=.65f){
                centered(g,t(cashout==null?"potential":"cases.payout_label").getString(),center,y+2,scale,width-8,palette().secondaryText());
                centered(g,amount,center,y+available-Math.round(scale*font.lineHeight)-2,scale,width-8,palette().winText());
            }else if(available>=font.lineHeight+2){
                centered(g,amount,center,y+(available-font.lineHeight)/2,1,width-8,palette().winText());
            }
            if(mx>=x&&mx<x+width&&my>=y&&my<y+available){if(cashout==null)exactTooltip(exact,false);else showRoundTooltip(cashout);}
            return;
        }
        insetPanel(g,x,y,width,cardHeight,palette().panel);
        int textY=y+stakeLayout().gap();
        for (var line : title) {
            GamblingTheme.drawText(g, font, line, center - font.width(line) / 2, textY, palette().secondaryText());
            textY += titleHeight;
        }
        textY += 2;
        BigInteger value = BigInteger.valueOf(emc);
        String amount = UsdtAmounts.exact(value);
        if (font.width(amount) > width - 8) amount = UsdtAmounts.compact(value);
        if (font.width(amount) * digitsScale > width - 8) digitsScale = 1;
        centered(g, amount, center, textY, digitsScale, Math.max(1, width - 8), palette().win());
        GamblingTheme.drawCentered(g, font, "USDT", center, y + cardHeight - font.lineHeight - 4, palette().secondaryText());
        if (mx >= x && mx < x + width && my >= y && my < y + cardHeight) {
            if (cashout == null) exactTooltip(value, false);
            else showRoundTooltip(cashout);
        }
    }

    private void drawAutoPanel(GuiGraphicsExtractor g, int x, int width) {
        insetPanel(g, x, autoY(), width, bottom - autoY(), palette().background);
        draw(g, t("auto").getString(), x + 5, autoY() + 2, palette().secondaryText(), width - 10);
        GamblingTheme.drawText(g, font, "×", x + width - 12, autoY() + 17, autoEnabled().get() ? palette().text : palette().secondaryText());
    }

    private void drawMineAutoPanel(GuiGraphicsExtractor g, int x, int width) {
        insetPanel(g, x, autoY(), width, bottom - autoY(), palette().background);
        String title = t("mines.auto.title").getString();
        int space = mineOpenToggle.getX() - x - 9;
        centered(g, title, x + 5 + space / 2, autoY() + 8, 1, space, palette().secondaryText());
    }

    private void drawUpgradeLimit(GuiGraphicsExtractor g, int x, int width, int mx,int my,GamblingStakeLayout.UpgraderShortcuts shortcuts) {
        int y = shortcuts.limitY(), height = shortcuts.limitHeight();
        insetPanel(g, x, y, width, height, palette().panel);
        BigInteger amount = state == null ? BigInteger.ZERO : BigInteger.valueOf(upgradeLimit(number(wager)));
        String text = state == null ? "—" : UsdtAmounts.compact(amount) + " USDT";
        int ink = number(target) > 0 && BigInteger.valueOf(number(target)).compareTo(amount) > 0 ? palette().loss() : palette().accentText();
        if (height < 14) {
            centered(g, t("max").getString() + " " + text, x + width / 2,
                    y + 1, (height - 2f) / font.lineHeight, width - 8, ink);
        } else {
            String title = t("upgrade.limit.label").getString();
            int lowerLine = height / 2;
            centered(g, title, x + width / 2, y + 1,
                    Math.min(.92f, (lowerLine - 1f) / font.lineHeight), width - 8, palette().secondaryText());
            centered(g, text, x + width / 2, y + lowerLine,
                    Math.min(1, (height - lowerLine - 1f) / font.lineHeight), width - 8, ink);
        }
        if (state != null && mx >= x && mx < x + width && my >= y && my < y + height) exactTooltip(amount, false);
    }

    private void drawRouletteResult(GuiGraphicsExtractor g, RouletteLayout wheel, int mx, int my, long now) {
        if (rouletteCard == null || wheel.diameter() < 20 || spinning(now)) return;
        double hide = rouletteHiddenAt == 0 ? 1 : 1 - ease((now - rouletteHiddenAt) / 160.0);
        if (hide <= 0) return;
        long age = rouletteShownAt == 0 ? 1000 : now - rouletteShownAt;
        var theme = palette();
        int ink = rouletteCard.outcome() > 0 ? theme.winText()
                : rouletteCard.outcome() < 0 ? theme.loss() : theme.secondaryText();

        int centerX = wheel.centerX(), centerY = wheel.centerY();
        // Keep both text rows inside the rounded inner hub, away from the pocket labels.
        double radius = wheel.diameter() * .153;
        String number = Integer.toString(rouletteCard.detail());
        BigInteger delta = BigInteger.valueOf(rouletteCard.payout()).subtract(BigInteger.valueOf(rouletteCard.wager()));
        String exact = signed(delta), net = exact + " USDT";
        int numberWidth = Math.max(1, (int) (radius * 1.72));
        int netWidth = Math.max(1, (int) (radius * 1.50));
        if (font.width(net) > netWidth / .70f) {
            net = exact;
            String compact = (delta.signum() > 0 ? "+" : "") + UsdtAmounts.compact(delta);
            if (font.width(net) > netWidth / .57f && font.width(compact) < font.width(net)) net = compact;
        }
        int unitHeight = Math.max(1, font.lineHeight - 1);
        float numberScale = (float) Math.min(fullscreen() ? 3.5 : 2.65, radius * .84 / unitHeight);
        numberScale = Math.min(numberScale, numberWidth / (float) Math.max(1, font.width(number)));
        float netScale = (float) Math.min(fullscreen() ? 1.20 : 1, radius * .64 / unitHeight);
        netScale = Math.min(netScale, netWidth / (float) Math.max(1, font.width(net)));
        float gap = (float) Math.max(1, radius * .09);
        float numberTop = centerY - (unitHeight * (numberScale + netScale) + gap) / 2;
        float netTop = numberTop + unitHeight * numberScale + gap;

        resultText(g, number, centerX, numberTop, numberScale, numberWidth, ink, hide * ease(age / 200.0));
        resultText(g, net, centerX, netTop, netScale, netWidth, ink, hide * ease((age - 180) / 200.0));
        if (rouletteHiddenAt == 0 && Math.hypot(mx - centerX, my - centerY) < radius) {
            int wrap = Math.max(1, Math.min(260, width - 16));
            setTooltipForNextRenderPass(List.of(t("round.number", number), t("net", exact)).stream()
                    .flatMap(line -> font.split(line, wrap).stream()).toList(), DefaultTooltipPositioner.INSTANCE, false);
        }
    }

    private void resultText(GuiGraphicsExtractor g, String text, int x, float y, float scale, int width, int ink, double opacity) {
        int alpha = (int) (255 * opacity);
        if (alpha < 5 || scale <= 0) return;
        int measured = Math.max(1, font.width(text));
        float fitted = Math.min(scale, width / (float) measured);
        g.pose().pushMatrix();
        try {
            g.pose().translate((float)(x - measured * fitted / 2),(float)(y));
            g.pose().scale((float)(fitted),(float)(fitted));
            GamblingTheme.drawText(g, font, text, 0, 0, GamblingMesh.alpha(ink, alpha));
        } finally { g.pose().popMatrix(); }
    }

    private void centered(GuiGraphicsExtractor g, String text, int x, int y, float maxScale, int maxWidth, int color) {
        int measured = Math.max(1, font.width(text));
        float scale = Math.min(maxScale, (float) maxWidth / measured);
        g.pose().pushMatrix();
        g.pose().translate((float)(x),(float)(y));
        g.pose().scale((float)(scale),(float)(scale));
        GamblingTheme.drawText(g, font, text, -measured / 2, 0, color);
        g.pose().popMatrix();
    }

    private BigInteger animatedBalance(long now) {
        return GamblingTheme.interpolateBalance(balanceFrom,balanceTo,balanceAt,now);
    }

    private void draw(GuiGraphicsExtractor g, String text, int x, int y, int color, int max) {
        GamblingTheme.drawText(g, font, truncate(text, max), x, y, color);
    }

    private String truncate(String text, int max) {
        return font.width(text) <= max ? text : font.plainSubstrByWidth(text, Math.max(0, max - 7)) + "…";
    }

    static Component rouletteChoiceName(int choice) {
        return t(choice >= 0 && choice < CHOICES.length ? CHOICES[choice] : "round.choice_missing");
    }

    static String format(Number value) { return UsdtAmounts.exact(value); }
    static String signed(BigInteger value) { return (value.signum() > 0 ? "+" : "") + format(value); }
    private static String multiple(int at) { return String.format(Locale.ROOT, "%.2f×", at / 100.0); }
    private static String percent(double n) { return String.format(Locale.US, "%.2f%%", n * 100); }

    static boolean canDismissPlinkoSummary(boolean closing, boolean purchase, boolean visiblePoint,
            boolean resultPoint, int button, java.util.function.BooleanSupplier enabledControl) {
        return !closing && !purchase && button == 0 && visiblePoint && !resultPoint && enabledControl.getAsBoolean();
    }

    /** A settled result is informational, not a transaction modal. Only a genuinely visible,
        enabled control outside the result may dismiss it and receive the very same click. */
    private boolean dismissPlinkoForControl(double mx, double my, int button) {
        if (!canDismissPlinkoSummary(closing != 0, plinkoPurchase != null,
                !compactViewport() || insideViewport(mx, my), plinkoDialog().box().contains(mx, my), button,
                () -> children().stream().anyMatch(child -> child instanceof AbstractWidget control
                    && control.visible && control.active && control.isMouseOver(mx, my)))) return false;
        plinko.closeSummary();
        updatePlay();
        return true;
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent ceInput, boolean ceDouble) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if (plinkoDialogVisible() && !dismissPlinkoForControl(x, y, button)) {
            if (button == 0) clickPlinkoDialog(x, y);
            return true;
        }
        if (homeInfoGame != 0) {
            if (button == 0 && homeInfoLayout().closeContains(x, y)) homeInfoGame = 0;
            return true;
        }
        if (resizeTransition != null && !closeButton.isMouseOver(x, y)
                && (fullscreenButton == null || !fullscreenButton.visible || !fullscreenButton.isMouseOver(x, y)
                    || y < settingsTop() || y >= settingsBottom())) return true;
        if (lottery.modal()) {
            if (button == 0) lottery.clickDialog(width, height, x, y, this::repeatLottery);
            return true;
        }
        if (section == SLOTS && slotsView.modal(Util.getMillis())) {
            if (button == 0) slotsView.click(font, x,y,width,height,number(wager),Util.getMillis(),state != null && state.betReady() && sent == 0, this::clickSlotsDialog, this::cancelSlotsDialog);
            return true;
        }
        if (caseDrops) {
            if (button == 0 && casesView.clickDrops(x, y, width, height)) caseDrops = false;
            return true;
        }
        if (compactViewport() && !insideViewport(x, y)) return true;
        if (section == 0 && button == 0 && closing == 0) {
            for (var info : homeInformation) {
                if (info.mouseClicked(ceInput,ceDouble)) return true;
            }
        }
        if (section == LOTTERY && button == 0 && closing == 0) {
            if (lottery.begin(x, y, LotteryLayout.brushArea(lotteryBoard()), Util.getMillis())) {
                setFocused(null);
                return true;
            }
        }
        if (section == HISTORY && button == 0 && visible != null && x >= body + 8 && x < body + bodyWidth - 21
                && y >= historyTop() && y < historyTop() + historyRows() * HISTORY_ROW - 3) {
            int rowOffset = (int)(y - historyTop())+historyMotion.displacement(HISTORY_ROW);
            if (rowOffset % HISTORY_ROW >= HISTORY_ROW - 3) return true;
            int index = historyMotion.first()+rowOffset/HISTORY_ROW;
            List<Result> entries = filteredHistory();
            if (index < entries.size() && entries.get(index).game() == PLINKO) {
                plinko.history(entries.get(index).id());
                return true;
            }
            if (index < entries.size() && entries.get(index).game() == LOTTERY) {
                lottery.history(visible.lottery(), entries.get(index).id());
                return true;
            }
        }
        if (section == SLOTS && button == 0 && slotsBoard().contains(x, y)) {
            spinSlots();
            return true;
        }
        if (section == SETTINGS && x >= body && x < body + bodyWidth && y >= this.y + 34
                && (y < settingsTop() || y >= settingsBottom())) return false;
        return closing == 0 && super.mouseClicked(ceInput,ceDouble);
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent ceInput, double dx, double dy) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if (button == 0 && section == LOTTERY && closing == 0 && resizeTransition == null
                && (!compactViewport() || insideViewport(x, y))
                && lottery.drag(x, y, LotteryLayout.brushArea(lotteryBoard()), Util.getMillis())) return true;
        return super.mouseDragged(ceInput,dx,dy);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent ceInput) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if (button == 0 && lottery.release()) return true;
        return super.mouseReleased(ceInput);
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent ceInput) {int key=ceInput.key(),scan=ceInput.keycode(),modifiers=ceInput.modifiers();
        if (plinkoDialogVisible()) {
            if (key == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) onClose();
            else if (plinkoPurchase != null) plinkoPurchase.keyPressed(ceInput);
            return true;
        }
        if (homeInfoGame != 0) {
            if (key == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE || key == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN) homeInfoGame = 0;
            return true;
        }
        if (lottery.modal()) {
            if (key == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) lottery.dismiss();
            return true;
        }
        if (resizeTransition != null && getFocused() != fullscreenButton
                && key != com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) return true;
        if (section == SLOTS && slotsView.modal(Util.getMillis())) {
            if (key == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) cancelSlotsDialog();
            return true;
        }
        if (!caseDrops && balanceHovered && !(getFocused() instanceof ValidatedEditBox)
                && key == com.mojang.blaze3d.platform.InputConstants.KEY_C && net.minecraft.client.Minecraft.getInstance().hasControlDown()) {
            minecraft.keyboardHandler.setClipboard(UsdtAmounts.input(balanceTo));
            return true;
        }
        if (compactViewport() && getFocused() instanceof AbstractWidget control
                && !insideViewport(control.getX() + control.getWidth() / 2d, control.getY() + control.getHeight() / 2d)
                && key != com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
            setFocused(null);
            return true;
        }
        if (section == SLOTS && wager != null && wager.isFocused() && !slotsView.active()
                && play != null && play.active
                && (key == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN || key == com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER)) {
            startSlots();
            return true;
        }
        if (!caseDrops) return super.keyPressed(ceInput);
        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) caseDrops = false;
        return true;
    }

    @Override public boolean charTyped(net.minecraft.client.input.CharacterEvent ceInput) {int value=ceInput.codepoint();
        if (plinkoPurchase != null) return plinkoPurchase.charTyped(ceInput);
        if (plinkoDialogVisible()) return true;
        return homeInfoGame != 0 || lottery.modal() || caseDrops || section == SLOTS && slotsView.modal(Util.getMillis()) || super.charTyped(ceInput);
    }

    @Override
    public void onClose() {
        menuNavigation.cancel();
        if (plinkoPurchase != null) { plinkoPurchase = null; return; }
        if (plinkoDialogVisible()) { plinko.closeSummary(); return; }
        if (homeInfoGame != 0) { homeInfoGame = 0; return; }
        if (lottery.modal()) { lottery.dismiss(); return; }
        lottery.leave();
        if (caseDrops) {
            caseDrops = false;
            return;
        }
        mineAuto.stop();
        slotsView.leave();
        stopResultSound();
        stopCaseSpinSound();
        if (closing == 0) {
            returnToLaptop = laptopMenu != null;
            closing = Util.getMillis();
            if (!lottery.hasQueuedStroke()) finishClose();
        }
    }

    void finishClose() {
        if (laptopMenu != null && minecraft.player != null && minecraft.player.containerMenu == laptopMenu) {
            if (returnToLaptop && minecraft.gameMode != null) {
                if (!homeRequestSent) {
                    homeRequestSent = true;
                    minecraft.gameMode.handleInventoryButtonClick(menuId, LaptopOrigin.HOME_BUTTON);
                }
            } else minecraft.player.closeContainer();
        } else minecraft.gui.setScreen(null);
    }

    @Override
    public void removed() {
        menuNavigation.cancel();
        flushPreferences();
        if (state != null && minecraft.getConnection() != null)
            dispatch(new Request(CLOSE_GUI, menuId, state.token(), 0, 0, 0));
        lottery.leave();
        lottery.dispose();
        mineAuto.stop();
        casesView.leave();
        slotsView.leave();
        bigWinParticles.clear();achievementWinParticles.clear();
        stopResultSound();
        stopCaseSpinSound();
    }

    @Override
    public boolean isPauseScreen() { return false; }
}













