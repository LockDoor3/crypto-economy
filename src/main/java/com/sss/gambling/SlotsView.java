package com.sss.gambling;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static com.sss.gambling.GamblingTheme.*;
import static com.sss.gambling.SlotsRules.*;

final class SlotsView {
    private static final int CREAM = 0xfff0d7b4, CYAN = 0xff72dbff, VIOLET = 0xffc49afa;
    private static final int LINE_REVEAL = 250, LINE_HOLD = 70, FALL_PHASE = 310, NOTICE_PHASE = 900;
    private static final int SHOWN_LINES = 4;
    private static final int[] AUTOPLAY = {10, 25, 50, 75, 100, 250, 500, 1000, -1};
    private static final ItemStack[] STACKS = {new ItemStack(Items.COPPER_INGOT), new ItemStack(Items.IRON_INGOT),
            new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.DIAMOND), new ItemStack(Items.EMERALD),
            new ItemStack(Items.NETHERITE_INGOT), new ItemStack(Items.GOLDEN_APPLE),
            new ItemStack(Items.ENCHANTED_GOLDEN_APPLE), new ItemStack(Items.TOTEM_OF_UNDYING),
            new ItemStack(Items.NETHER_STAR), new ItemStack(Items.HEART_OF_THE_SEA)};
    enum Dialog { AUTO, BUY, BUY_CONFIRM, RESET, PAYTABLE }
    private Dialog dialog;
    private long buyPressedAt;
    private long quotedWager;
    private boolean repeatPurchase, quoteSent, quoteReady, submitting, paidControls = true;
    private String purchaseError = "";
    private final SlotsLinePreview linePreview = new SlotsLinePreview();
    private int dialogScroll, dialogScrollMax, displayedDialogScroll;
    private final com.sss.cryptoeconomy.SmoothScrollPosition dialogMotion=new com.sss.cryptoeconomy.SmoothScrollPosition();
    private CompoundTag state = new CompoundTag();
    private UUID round;
    private boolean keepProgress;
    private int sequence, animationSpeed;
    private int[] before = initialBoard();
    private List<CompoundTag> frames = List.of();
    private List<List<CoinMove>> coinMoves = List.of();
    private long started, visualStarted, end, summaryAt;
    private int[] stageStarts = new int[0];
    private long lastSpinPayout, cascadeTotal, winUntil;
    private int nextEffect, winTier = 1, effectCells;
    private final SlotsEffects winEffects = new SlotsEffects(), bonusEffects = new SlotsEffects();
    private int bonusColorMode = BONUS;
    private final int[] visibleProgress = new int[2];
    private final long[][] progressAt = new long[2][3];
    private int[] shownBoard = initialBoard();
    private final SlotsBonusFlight bonusFlights = new SlotsBonusFlight();
    private record FlightGrid(float x, float y, float cw, float rh, float size) {}
    private FlightGrid flightGrid;
    private long flightNow;
    int speed, autoCount = 10, autoRemaining, buy, tab;
    boolean stopOnBonus, continuing;

    void accept(CompoundTag snapshot, boolean animate, long now) {
        UUID id = com.sss.cryptoeconomy.PortNbt.hasUuid(snapshot,"id") ? com.sss.cryptoeconomy.PortNbt.uuid(snapshot,"id") : null;
        int spin = snapshot.getIntOr("spins",0);
        if (id != null && (!id.equals(round) || spin != sequence)) {
            keepProgress = snapshot.getLongOr("wager",0L) == state.getLongOr("wager",0L);
            before = SlotsState.board(state);
            round = id;
            sequence = spin;
            frames = SlotsState.steps(snapshot);
            int playedMode = snapshot.getIntOr("previousMode",0);
            coinMoves = frames.stream().map(step -> coinMoves(step, playedMode)).toList();
            boolean purchased = snapshot.getIntOr("buy",0) > 0 && spin == 0;
            started = animate && !purchased ? now : 0;
            visualStarted = animate && !purchased ? System.nanoTime() : 0;
            animationSpeed = speed;
            lastSpinPayout = frames.stream().mapToLong(step -> step.getLongOr("payout",0L)).sum();
            cascadeTotal = snapshot.getLongOr("payout",0L) - lastSpinPayout;
            nextEffect = animate ? 0 : frames.size();
            boolean entry = enteringBonus(snapshot);
            int cascades = 0;
            stageStarts = new int[frames.size()];
            for (int i = 0; i < frames.size(); i++) {
                stageStarts[i] = cascades;
                cascades += winDuration(i);
                if (i + 1 < frames.size()) cascades += FALL_PHASE;
            }
            bonusFlights.accept(state, snapshot, frames, animate, visualStarted / 1_000_000L
                    + SlotsMotion.duration(animationSpeed) + cascades,
                    GamblingConfig.CASES_QUALITY.get() == GamblingConfig.CasesQuality.LOW);
            end = !animate ? 0 : purchased ? now + NOTICE_PHASE
                    : now + SlotsMotion.duration(animationSpeed) + cascades
                        + (entry || snapshot.getIntOr("secondAdded",0) > 0 ? NOTICE_PHASE : 0);
            summaryAt = end;
            if (animate && snapshot.getIntOr("buy",0) == 0 && spin == 1 && autoRemaining > 0) autoRemaining--;
            if (animate && activeSnapshot(snapshot) && (!entry || !stopOnBonus || snapshot.getIntOr("buy",0) > 0)) continuing = true;
            if (animate && entry && stopOnBonus && snapshot.getIntOr("buy",0) == 0 || snapshot.getBooleanOr("maxWin",false)) stop();
        }
        state = snapshot;
    }

    private static boolean enteringBonus(CompoundTag state) {
        return state.getIntOr("mode",0) >= BONUS && state.getIntOr("mode",0) > state.getIntOr("previousMode",0);
    }

    private static boolean activeSnapshot(CompoundTag state) { return state.getBooleanOr("active",false); }
    boolean active() { return activeSnapshot(state); }
    boolean locked(long now) { return now < end; }
    boolean reels(long now) { return started != 0 && now - started < SlotsMotion.duration(animationSpeed); }
    boolean summary(long now) {
        return !locked(now) && SlotsPurchase.hasSummary(state);
    }
    boolean modal(long now) { return dialog != null || summary(now); }
    long delay(long now) { return Math.max(0, end - now); }
    void stopPaid() { autoRemaining = 0; }

    void paidControls(boolean enabled) {
        paidControls = enabled;
        if (!enabled) {
            stopPaid();
            if (dialog != null && dialog != Dialog.PAYTABLE) close();
        }
    }

    private boolean mayRepeat() {
        return paidControls && SlotsPurchase.repeatOffer(state) > 0;
    }
    void stop() { stopPaid(); continuing = false; }
    void leave() { stop(); dialog = null; nextEffect = frames.size(); winUntil = 0; bonusFlights.leave(); }
    void open(Dialog next) {
        dialog = next;
        if (next != Dialog.BUY_CONFIRM) repeatPurchase = false;
        quoteSent = quoteReady = submitting = false;
        purchaseError = "";
        buyPressedAt = 0;
        dialogScroll = 0; dialogMotion.snap(0); displayedDialogScroll=0;
        dialogScrollMax = 0;
    }
    boolean cancelReset() {
        boolean reset = dialog == Dialog.RESET;
        close();
        return reset;
    }
    long progressWager() { return state.getLongOr("wager",0L); }

    void scrollDialog(double amount) {
        dialogScroll = Math.max(0, Math.min(dialogScrollMax, dialogScroll - (int) Math.signum(amount) * 25));
    }
    void close() {
        dialog = null;
        buyPressedAt = 0;
        repeatPurchase = false;
        quoteSent = quoteReady = submitting = false;
        purchaseError = "";
    }

    boolean wantsQuote() { return dialog == Dialog.BUY_CONFIRM && !quoteSent; }
    void quoteSent() { quoteSent = true; }
    boolean repeatPurchase() { return repeatPurchase; }
    long quotedWager() { return quotedWager; }
    boolean confirmingBuy() { return dialog == Dialog.BUY_CONFIRM; }

    void purchaseReply(String status) {
        if (dialog != Dialog.BUY_CONFIRM || status.equals("ready")) return;
        submitting = false;
        if (status.equals("slots_bought")) close();
        else if (status.equals("slots_quote")) {
            quoteReady = true;
            purchaseError = "";
        } else if (status.equals("wait")) {
            quoteSent = false;
            quoteReady = false;
        } else {
            quoteReady = false;
            purchaseError = status;
        }
    }

    private void repeat() {
        int offer = SlotsPurchase.repeatOffer(state);
        if (offer == 0) return;
        stop();
        buy = offer;
        quotedWager = state.getLongOr("wager",0L);
        repeatPurchase = true;
        open(Dialog.BUY_CONFIRM);
    }

    void tick(long now) {
        if (dialog == Dialog.BUY && buyPressedAt != 0 && now - buyPressedAt >= 130) open(Dialog.BUY_CONFIRM);
    }
    boolean auto() { return autoRemaining != 0; }
    boolean needsReset(long wager, int offer) {
        int[] board = SlotsState.board(state);
        return (offer > 0 || state.getLongOr("wager",0L) != wager)
                && (count(board, SCATTER) > 0 || count(board, SUPER_SCATTER) > 0);
    }

    private int coinTime(int stage) {
        return coinMoves.get(stage).size() * SlotsMotion.tokenDuration(animationSpeed);
    }

    private int winDuration(int stage) {
        int lines = Math.min(SHOWN_LINES, com.sss.cryptoeconomy.PortNbt.intArray(frames.get(stage),"lines").length);
        int time = lines == 0 ? 0 : Math.max(410, lines * (LINE_REVEAL + LINE_HOLD));
        return Math.max(time, coinTime(stage) + (lines == 0 ? 0 : 280));
    }

    private record CoinMove(int cell, int code, int before, int after, boolean additive) {}
    private record CoinFlight(CoinMove move, float travel, float flash, boolean landed) {}

    private static List<CoinMove> coinMoves(CompoundTag step, int mode) {
        int mask = step.getIntOr("activated",0);
        if (mask == 0) return List.of();
        int[] board = SlotsState.board(step);
        var moves = new ArrayList<CoinMove>(Integer.bitCount(mask));
        int product = step.getIntOr("multiplierBefore",0);
        for (int cells = mask; cells != 0; cells &= cells - 1) {
            int cell = Integer.numberOfTrailingZeros(cells);
            int next = applyBoost(product, board[cell], mode);
            moves.add(new CoinMove(cell, board[cell], product, next, mode == BONUS));
            product = next;
        }
        return List.copyOf(moves);
    }

    private CoinFlight coinFlight(Stage stage) {
        int duration = SlotsMotion.tokenDuration(animationSpeed);
        int travelTime = SlotsMotion.tokenTravel(animationSpeed), age = stage.age() % duration;
        float t = Math.min(1, age / (float) travelTime);
        float travel = t * t * (3 - 2 * t);
        boolean landed = age >= travelTime;
        float flash = landed ? (duration - age) / (float) (duration - travelTime) : 0;
        return new CoinFlight(coinMoves.get(stage.index()).get(stage.age() / duration), travel, flash, landed);
    }

    private record Stage(int index, int age, int winTime) {}

    private Stage stageAt(long age) {
        int time = (int) Math.max(0, age - SlotsMotion.duration(animationSpeed));
        for (int i = 0; i < frames.size(); i++) {
            int winTime = winDuration(i);
            int duration = winTime + (i + 1 < frames.size() ? FALL_PHASE : 0);
            if (time < duration) return new Stage(i, time, winTime);
            time -= duration;
        }
        return null;
    }

    void draw(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, long now, boolean compact) {
        var p = palette();
        int mode = state.getIntOr("mode",0), previous = state.getIntOr("previousMode",0);
        boolean bonus = active() && mode >= BONUS;
        int rim = bonus ? mix(p.border, mode == SUPER ? CYAN : CREAM, .58f) : p.border;
        long nano = System.nanoTime();
        flightNow = nano / 1_000_000L;
        double visualAge = visualStarted == 0 ? 0 : (nano - visualStarted) / 1_000_000.0;
        long age = (long) visualAge;
        while (visualStarted != 0 && nextEffect < frames.size()
                && age >= SlotsMotion.duration(animationSpeed) + stageStarts[nextEffect]) {
            var paid = frames.get(nextEffect++);
            cascadeTotal += paid.getLongOr("payout",0L);
            int[] lines = com.sss.cryptoeconomy.PortNbt.intArray(paid,"lines");
            if (lines.length != 0) {
                winUntil = now + 1450;
                winTier = SlotsEffects.intensity(cascadeTotal, state.getLongOr("wager",0L));
                effectCells = lineCells(lines);
            }
        }
        winEffects.update(now, now < winUntil, winTier, false, false, effectCells);
        winEffects.frame(g, x, y, w, h, GamblingShapes.PANEL, p.winGlow(), now);
        GamblingShapes.outline(g, x, y, w, h, GamblingShapes.PANEL, rim, p.inset());
        boolean rolling = visualStarted != 0 && visualAge < SlotsMotion.duration(animationSpeed);
        var stage = locked(now) && !rolling ? stageAt(age) : null;
        var step = stage == null ? null : frames.get(stage.index());
        boolean falling = stage != null && stage.age() >= stage.winTime();
        boolean notice = locked(now) && !rolling && stage == null
                && (enteringBonus(state) || state.getIntOr("secondAdded",0) > 0);
        int[] terminal = SlotsState.board(state);
        var lastFrame = frames.isEmpty() ? null : frames.get(frames.size() - 1);
        int[] board = rolling && !frames.isEmpty() ? SlotsState.board(frames.get(0))
                : step != null ? SlotsState.board(step)
                : notice && lastFrame != null ? SlotsState.board(lastFrame) : terminal;
        if (notice && lastFrame != null) board = withConsumedBoosts(board, lastFrame.getIntOr("activated",0));
        int[] next = falling ? SlotsState.board(frames.get(stage.index() + 1)) : board;
        int shownStage = rolling ? 0 : stage == null ? frames.size() - 1 : stage.index();
        CoinFlight flight = stage != null && stage.age() < coinTime(stage.index()) ? coinFlight(stage) : null;
        int reelMode = locked(now) && !notice ? previous : mode;
        boolean reset = sequence == 1 && state.getIntOr("buy",0) == 0 && !keepProgress;
        int hiddenCoins = step == null ? 0 : step.getIntOr("activated",0);
        if (flight != null) hiddenCoins &= (1 << (flight.move().cell() + 1)) - 1;
        board = withConsumedBoosts(board, hiddenCoins);
        if (notice) {
            int flying = bonusFlights.hiddenMask(round, sequence, flightNow);
            if (flying != 0) {
                board = board.clone();
                for (int cells = flying; cells != 0; cells &= cells - 1)
                    board[Integer.numberOfTrailingZeros(cells)] = -1;
            }
        }
        int[] anchors = rolling ? before : board;
        shownBoard = board;
        if (rolling) {
            shownBoard = reset ? initialBoard() : before.clone();
            for (int col = 0; col < COLS; col++) {
                if (SlotsMotion.progress(animationSpeed, visualAge, col) >= 1)
                    System.arraycopy(board, col * ROWS, shownBoard, col * ROWS, ROWS);
            }
        }


        float cw = (w - 8) / (float) COLS, rh = (h - 8) / (float) ROWS;
        float originX = x + 4, originY = y + 4;
        float size = Math.min(cw, rh) * .73f;
        flightGrid = new FlightGrid(originX, originY, cw, rh, size);
        int[] lines = step == null || falling ? new int[0] : com.sss.cryptoeconomy.PortNbt.intArray(step,"lines");
        int currentLine = lines.length == 0 ? -1 : Math.min(lines.length - 1,
                stage.age() * lines.length / Math.max(1, stage.winTime()));
        int winningCells = lineCells(lines);
        int removed = falling ? step.getIntOr("removed",0) : 0;
        int stars = count(shownBoard, SCATTER), hearts = count(shownBoard, SUPER_SCATTER);
        g.enableScissor(x + 3, y + 4, x + w - 3, y + h - 4);
        try {
            for (int col = 0; col < COLS; col++) {
                int columnX = Math.round(originX + col * cw);
                if (col % 2 == 1) g.fill(columnX, y + 4, Math.round(p.flat() ? originX + (col + 1) * cw : columnX + cw), y + h - 4,
                        mix(p.inset(), p.border, p.flat() ? .15f : .10f));
                if (col != 0) g.verticalLine(columnX, y + 4, y + h - 5, p.border);
            }
            int shade = mix(p.inset(), p.shadow(), p.flat() ? .17f : .45f);


            for (int col = 0; col < COLS; col++) {
                float cx = originX + (col + .5f) * cw;
                int base = col * ROWS;
                double travel = rolling ? SlotsMotion.progress(animationSpeed, visualAge, col) : 1;
                if (rolling && travel > 0 && travel < 1 || falling) {
                    int first = 0;
                    while (first < ROWS) {
                        if (isAnchor(anchors, next, base + first, reelMode, reset)) {
                            int code = next[base + first];
                            long appeared = rolling ? -1 : arrivalAge(code, base + first, shownStage, age, reset);
                            drawCell(g, font, code, cx, originY + (first + .5f) * rh, cw, rh, size, reelMode, now,
                                    code == SCATTER ? stars : hearts, appeared);
                            first++;
                            continue;
                        }
                        int last = first + 1;
                        while (last < ROWS && !isAnchor(anchors, next, base + last, reelMode, reset)) last++;
                        float from = originY + first * rh, to = originY + last * rh;
                        boolean partial = first != 0 || last != ROWS;
                        if (partial) g.enableScissor(Math.round(cx - cw / 2), Math.round(from),
                                Math.round(cx + cw / 2), Math.round(to));
                        try {
                            if (falling) drawFall(g, font, next, base, first, last, removed,
                                    cx, originY, rh, size, (visualAge - SlotsMotion.duration(animationSpeed) - stageStarts[stage.index()] - stage.winTime()) / FALL_PHASE);
                            else drawReel(g, font, board, base, first, last, col,
                                    cx, originY, rh, size, travel, reset);

                        } finally { if (partial) g.disableScissor(); }
                        first = last;
                    }
                } else {
                    int[] visible = travel == 0 ? reset ? shownBoard : before : board;
                    for (int row = 0; row < ROWS; row++) {
                        int cell = base + row, code = visible[cell];
                         float cy = originY + (row + .5f) * rh;
                        boolean hit = (winningCells & 1 << cell) != 0;
                        if (hit) GamblingShapes.outline(g, cx - cw * .42f, cy - rh * .43f, cw * .84f, rh * .86f,
                                4, p.winText(), mix(p.inset(), p.winText(), .17f));
                        long appeared = travel == 1 ? arrivalAge(code, cell, shownStage, age, reset) : -1;
                        drawCell(g, font, code, cx, cy, cw, rh, size * (hit ? 1.12f : 1), reelMode, now,
                                code == SCATTER ? stars : hearts, appeared);
                    }
                }
            }

            // Finish item batches before drawing text and paylines in front of vanilla item depth.
            
            g.pose().pushMatrix();
            try {
                g.nextStratum();
                edgeFade(g, originX, originY, w - 8, h - 8, Math.min(9, rh * .23f), shade, p.flat() ? 55 : 105);
                if (currentLine >= 0) {
                    drawPaylines(g, lines, originX, originY, cw, rh, p.winText());
                    line(g, LINES.get(lines[currentLine]).cells(), originX, originY, cw, rh, p.winText(),
                            Math.min(1, stage.age() / (float) LINE_REVEAL), 1.2 * Math.max(.80, Math.min(1.48, Math.min(cw, rh) / 46d)));
                }
                winEffects.particles(g, x, y, w, h, now);
                if (step != null && !falling && step.getLongOr("payout",0L) > 0) {
                    int payoutAge = stage.age() - coinTime(stage.index());
                    if (payoutAge >= 0 && payoutAge < 410)
                        winCaption(g, font, x, y, w, step.getLongOr("payout",0L), payoutAge);
                }

                if (notice) drawNotice(g, font, x, y, w, h, mode);
                
            } finally { g.pose().popMatrix(); }
        } finally { g.disableScissor(); }

        int multiplier = step != null ? Math.max(1, step.getIntOr("multiplier",0))
                : rolling && previous == SUPER && !frames.isEmpty()
                    ? Math.max(1, frames.get(0).getIntOr("multiplierBefore",0)) : SlotsState.superMultiplier(state);
        int indicatorX = x + w * 3 / 4;
        drawPayout(g, font, x, y + h + 3, w, stage, rolling, compact);
        var moves = stage == null ? List.<CoinMove>of() : coinMoves.get(stage.index());
        int landed = landedCoins(stage, flight, moves.size());
        CoinMove equation = moves.isEmpty() ? null : moves.get(Math.max(0, landed - 1));
        drawMultiplier(g, font, indicatorX, y + h + 31, w / 2 - 7, multiplier, equation, landed > 0,
                flight == null ? 0 : flight.flash());
        if (flight != null && !flight.landed()) {
            g.pose().pushMatrix();
            try {
                g.nextStratum();
                flyCoin(g, font, flight, originX, originY, cw, rh, size, indicatorX, y + h + 37);
                
            } finally { g.pose().popMatrix(); }
        }
    }


    private static int[] withConsumedBoosts(int[] board, int mask) {
        if (mask == 0) return board;
        int[] shown = board.clone();
        for (int cells = mask; cells != 0; cells &= cells - 1) {
            int cell = Integer.numberOfTrailingZeros(cells);
            shown[cell] = boostedWild(board[cell]) ? WILD : -1;
        }
        return shown;
    }

    private int landedCoins(Stage stage, CoinFlight flight, int count) {
        if (flight == null) return count;
        return stage.age() / SlotsMotion.tokenDuration(animationSpeed) + (flight.landed() ? 1 : 0);
    }

    private static boolean isAnchor(int[] source, int[] target, int cell, int mode, boolean reset) {
        return !reset && sticky(source[cell], mode) && source[cell] == target[cell];
    }

    private void drawReel(GuiGraphicsExtractor g, Font font, int[] target, int base, int first, int last, int col,
                          float x, float y, float rh, float size, double t, boolean reset) {
        double travel = SlotsMotion.travel(t);
        int top = first - (int) Math.floor(travel) - 1;
        for (int strip = top; strip <= top + last - first + 1; strip++) {
            int code;
            if (strip >= first && strip < last) code = reset ? (3 * (base + strip) + col) % 5 : before[base + strip];
            else if (strip + SlotsMotion.REEL_ROWS >= first && strip + SlotsMotion.REEL_ROWS < last) code = target[base + strip + SlotsMotion.REEL_ROWS];
            else code = Math.floorMod(strip + col * 3, 8);
            float center = y + (float) (strip + travel + .5) * rh;
            drawSymbol(g, font, code, x, center, size);
        }
    }

    private static void drawFall(GuiGraphicsExtractor g, Font font, int[] target, int base, int first,
                                 int last, int removed, float x, float y, float rh, float size,
                                 double progress) {
        float t = (float) Math.max(0, Math.min(1, progress));
        int[] origins = SlotsMotion.fallOrigins(removed >>> base, first, last);
        float fall = t * t * (3 - 2 * t);
        for (int row = first; row < last; row++) {
            int from = origins[row - first];
            float center = y + (from + (row - from) * fall + .5f) * rh;
            drawSymbol(g, font, target[base + row], x, center, size);
        }
    }

    private static void edgeFade(GuiGraphicsExtractor g, float x, float y, float w, float h, float band, int color, int alpha) {
        if (band <= 0) return;
        double radius = Math.max(0, Math.min(band, GamblingShapes.PANEL - 5));
        GamblingMesh.draw(g, mesh -> {
            for (int i = 0; i < 10; i++) {
                double a = band * i / 10, b = band * (i + 1) / 10;
                double leftA = insetAt(a, radius), leftB = insetAt(b, radius);
                int ca = GamblingMesh.alpha(color, alpha * (10 - i) / 10);
                int cb = GamblingMesh.alpha(color, alpha * (9 - i) / 10);
                for (int side = 0; side < 2; side++) {
                    double ya = side == 0 ? y + a : y + h - a, yb = side == 0 ? y + b : y + h - b;
                    mesh.quad(new GamblingMesh.Point(x + leftA, ya), ca, new GamblingMesh.Point(x + w - leftA, ya), ca,
                            new GamblingMesh.Point(x + w - leftB, yb), cb, new GamblingMesh.Point(x + leftB, yb), cb);
                }
            }
        });
    }

    private static double insetAt(double y, double radius) {
        return y >= radius ? 0 : radius - Math.sqrt(y * (2 * radius - y));
    }

    private long arrivalAge(int code, int cell, int index, long age, boolean reset) {
        if (started == 0 || code < 5 || code > SUPER_SCATTER || index < 0
                || SlotsState.board(frames.get(index))[cell] != code) return -1;
        if (code == SCATTER || code == SUPER_SCATTER) {
            while (index > 0 && SlotsState.board(frames.get(index - 1))[cell] == code) index--;
        } else if (index > 0) {
            var previous = frames.get(index - 1);
            if (SlotsState.board(previous)[cell] == code && (previous.getIntOr("removed",0) & 1 << cell) == 0) return -1;
        }
        if (index == 0 && !reset && before[cell] == code && sticky(code, BASE)) return -1;
        return age - (index == 0 ? SlotsMotion.endAt(animationSpeed, cell / ROWS)
                : SlotsMotion.duration(animationSpeed) + stageStarts[index]);
    }



    private static void winCaption(GuiGraphicsExtractor g, Font font, int x, int y, int w, long amount, int age) {
        float t = Math.min(1, age / 410f);
        float fade = Math.min(1, Math.min(age / 65f, (1 - t) * 3f));
        int ink = palette().winText();
        int center = x + w / 2, top = Math.round(y + 17 - t * 9);
        if (fade <= .02f) return;
        GamblingShapes.rect(g, center - Math.min(78, w / 2 - 4), top - 4, Math.min(156, w - 8), 18, 5,
                GamblingMesh.alpha(palette().inset(), (int) (208 * fade)));
        centered(g, font, "+" + GamblingScreen.format(amount) + " USDT", center, top, Math.min(146, w - 12),
                .86f + .30f * Math.min(1, age / 100f), GamblingMesh.alpha(ink, (int) (255 * fade)));
    }

    private static void flyCoin(GuiGraphicsExtractor g, Font font, CoinFlight flight, float x, float y, float cw, float rh,
                                float size, int destinationX, int destinationY) {
        var move = flight.move();
        float t = flight.travel();
        float fromX = x + (move.cell() / ROWS + .5f) * cw, fromY = y + (move.cell() % ROWS + .5f) * rh;
        float px = fromX + (destinationX - fromX) * t;
        float py = fromY + (destinationY - fromY) * t - 13 * (float) Math.sin(Math.PI * t);
        drawSymbol(g, font, move.code(), px, py, size + (Math.min(size, 17) - size) * t);
    }

    private static void drawMultiplier(GuiGraphicsExtractor g, Font font, int center, int y, int width, int product,
                                       CoinMove equation, boolean landed, float flash) {
        var p = palette();
        String label;
        if (equation == null) label = t("special_multiplier").getString() + " " + product + "×";
        else {
            int value = boost(equation.code());
            String operator = equation.additive() ? " + " : " × ";
            label = equation.before() == 0 ? value + "×" : equation.before() + "×" + operator + value + "×";
            if (landed && equation.before() != 0) {
                label += " → " + equation.after() + "×";
                if (!equation.additive() && equation.before() * value > equation.after())
                    label += " (" + tCommon("max").getString() + ")";
            }
        }
        float scale = .88f + .12f * flash;
        int pill = Math.min(width, (int) Math.ceil(font.width(label) * scale) + 10);
        if (flash > 0) GamblingShapes.glow(g, center - pill / 2f, y, pill, 13, 6, p.accent, flash * .45f);
        GamblingShapes.outline(g, center - pill / 2f, y, pill, 13, 6,
                mix(p.border, p.accent, .40f + .60f * flash), mix(p.inset(), p.accent, .08f + .20f * flash));
        centered(g, font, label, center, y + 3, pill - 7, scale, mix(p.text, p.accent, .25f + .25f * flash));
    }

    private void drawNotice(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, int mode) {
        var p = palette();
        boolean entry = enteringBonus(state), superBonus = entry && mode == SUPER;
        int color = bonusColor(superBonus);
        GamblingShapes.outline(g, x + 7, y + h / 2 - 20, w - 14, 40, 6, mix(p.border, color, .6f), p.inset());
        centered(g, font, t(entry ? superBonus ? "super" : "bonus" : "second").getString(),
                x + w / 2, y + h / 2 - 12, w - 18, 1.3f, color);
        centered(g, font, t("free_left", entry ? state.getIntOr("remaining",0) : state.getIntOr("secondAdded",0)).getString(),
                x + w / 2, y + h / 2 + 6, w - 18, 1, p.text);
    }

    private void drawPayout(GuiGraphicsExtractor g, Font font, int x, int y, int w, Stage stage, boolean rolling,
                            boolean compact) {
        long total = state.getLongOr("payout",0L);
        long shown = rolling || stage != null ? total - lastSpinPayout : total;
        if (stage != null) {
            for (int i = 0; i < stage.index(); i++) shown += frames.get(i).getLongOr("payout",0L);
            long cascade = frames.get(stage.index()).getLongOr("payout",0L);
            double time = Math.max(0, Math.min(1, (stage.age() - coinTime(stage.index())) / 280.0));
            shown += time >= 1 ? cascade : (long) (cascade * time * (2 - time));
        }
        var p = palette();
        int center = x + w / 2;
        g.horizontalLine(x + 3, x + w - 4, y, p.border);
        centered(g, font, t("round_win").getString(), center, y + 4, w - 12, .85f, p.secondaryText());
        String finalAmount = GamblingScreen.format(total) + " USDT";
        float amountScale = Math.min(1.38f, (w - 12) / (float) Math.max(1, font.width(finalAmount)));
        centered(g, font, GamblingScreen.format(shown) + " USDT", center, y + 14, w - 12,
                amountScale, shown > 0 ? p.winText() : p.text);
        String ratio = ratio(shown, state.getLongOr("wager",0L));
        int ratioX = x + w / 4;
        int pill = Math.min(w / 2 - 7, font.width(ratio) + 15);
        GamblingShapes.outline(g, ratioX - pill / 2f, y + 28, pill, 13, 6, p.border,
                GamblingMesh.alpha(mix(p.panel, p.inset(), .55f), 206));
        centered(g, font, ratio, ratioX, y + 31, pill - 9, .88f, p.text);
        String detail = compact ? bonusDetail() : "";
        if (!detail.isEmpty()) centered(g, font, detail, center, y + 43, w - 12, .72f, p.secondaryText());
    }

    private static String appendDetail(String caption, String detail) {
        if (detail.isEmpty()) return caption;
        return caption.isEmpty() ? detail : caption + " · " + detail;
    }

    private static int lineCells(int[] lines) {
        int mask = 0;
        for (int line : lines) for (int cell : LINES.get(line).cells()) mask |= 1 << cell;
        return mask;
    }

    private static void drawPaylines(GuiGraphicsExtractor g, int[] lines, float x, float y, float cw, float rh, int color) {
        int ink = GamblingMesh.alpha(color, Math.max(30, 130 / Math.max(1, lines.length / 2)));
        double radius = .48 * Math.max(.80, Math.min(1.48, Math.min(cw, rh) / 46d));
        GamblingMesh.draw(g, mesh -> {
            for (int index : lines) {
                int[] cells = LINES.get(index).cells();
                for (int i = 1; i < cells.length; i++) {
                    int a = cells[i - 1], b = cells[i];
                    double ax = x + (a / ROWS + .5) * cw, ay = y + (a % ROWS + .5) * rh;
                    double bx = x + (b / ROWS + .5) * cw, by = y + (b % ROWS + .5) * rh;
                    double length = Math.hypot(bx - ax, by - ay);
                    double nx = radius * (ay - by) / length, ny = radius * (bx - ax) / length;
                    mesh.quad(new GamblingMesh.Point(ax + nx, ay + ny), ink, new GamblingMesh.Point(bx + nx, by + ny),
                            ink, new GamblingMesh.Point(bx - nx, by - ny), ink, new GamblingMesh.Point(ax - nx, ay - ny), ink);
                }
            }
        });
    }

    private record LinePoint(GamblingMesh.Point center, double nx, double ny) {
        GamblingMesh.Point at(double distance) {
            return new GamblingMesh.Point(center.x() + nx * distance, center.y() + ny * distance);
        }
    }

    private static void line(GuiGraphicsExtractor g, int[] cells, float x, float y, float cw, float rh, int color, float reveal) {
        line(g, cells, x, y, cw, rh, color, reveal, 1);
    }

    static void line(GuiGraphicsExtractor g, int[] cells, float x, float y, float cw, float rh, int color, float reveal, double size) {
        if (reveal <= 0) return;
        // Interpolate through each paid cell. Use a horizontal tangent at changes in row direction.
        int segments = (cells.length - 1) * 12;
        int visible = Math.max(1, (int) Math.ceil(segments * reveal));
        LinePoint[] curve = new LinePoint[visible + 1];
        for (int i = 0; i <= visible; i++) {
            double progress = Math.min(reveal, i / (double) segments) * (cells.length - 1);
            int k = Math.min(cells.length - 2, (int) progress);
            double t = progress - k;
            int a = cells[k] % ROWS, b = cells[k + 1] % ROWS, run = cells[k + 1] / ROWS - cells[k] / ROWS;
            double m0 = slope(cells, k);
            double m1 = slope(cells, k + 1);
            double row = a + t * (m0 + t * (3 * (b - a) - 2 * m0 - m1 + t * (2 * (a - b) + m0 + m1)));
            double dy = rh * (m0 + t * (6 * (b - a) - 4 * m0 - 2 * m1 + t * (6 * (a - b) + 3 * (m0 + m1))));
            double dx = run * cw;
            double length = Math.hypot(dx, dy);
            curve[i] = new LinePoint(new GamblingMesh.Point(x + (cells[k] / ROWS + .5 + run * t) * cw,
                    y + (row + .5) * rh), -dy / length, dx / length);
        }
        boolean glow = size >= .5 && GamblingConfig.CASES_QUALITY.get() != GamblingConfig.CasesQuality.LOW;
        double[] radii = glow ? new double[]{1.05 * size, 1.65 * size, 4.1 * size} : new double[]{1.05 * size, 1.65 * size};
        int[] inks = glow ? new int[]{color, GamblingMesh.alpha(color, 76), GamblingMesh.alpha(color, 0)}
                : new int[]{color, GamblingMesh.alpha(color, 0)};
        GamblingMesh.draw(g, mesh -> {
            for (int i = 1; i < curve.length; i++) {
                LinePoint a = curve[i - 1], b = curve[i];
                mesh.quad(a.at(-radii[0]), color, b.at(-radii[0]), color, b.at(radii[0]), color, a.at(radii[0]), color);
                for (int side = -1; side <= 1; side += 2) {
                    for (int j = 1; j < radii.length; j++) {
                        double inner = side * radii[j - 1], outer = side * radii[j];
                        mesh.quad(a.at(inner), inks[j - 1], b.at(inner), inks[j - 1],
                                b.at(outer), inks[j], a.at(outer), inks[j]);
                    }
                }
            }
            lineCap(mesh, curve[0], radii, inks, true);
            lineCap(mesh, curve[curve.length - 1], radii, inks, false);
        });
    }

    private static int slope(int[] cells, int i) {
        int current = cells[i] % ROWS;
        if (i == 0) return cells[1] % ROWS - current;
        if (i == cells.length - 1) return current - cells[i - 1] % ROWS;
        int before = current - cells[i - 1] % ROWS, after = cells[i + 1] % ROWS - current;
        return before * after <= 0 ? 0 : Integer.signum(before) * Math.min(Math.abs(before), Math.abs(after));
    }

    private static void lineCap(GamblingMesh mesh, LinePoint p, double[] radii, int[] inks, boolean start) {
        double angle = Math.atan2(p.nx(), -p.ny()) / (2 * Math.PI) + (start ? 0 : .5);
        for (int i = 0; i < 10; i++) {
            double a = angle + i * .05, b = a + .05;
            double x = p.center().x(), y = p.center().y();
            mesh.triangle(p.center(), GamblingMesh.polar(x, y, radii[0], a), GamblingMesh.polar(x, y, radii[0], b), inks[0]);
            for (int j = 1; j < radii.length; j++)
                mesh.radialQuad(x, y, radii[j - 1], radii[j], a, b, inks[j - 1], inks[j - 1], inks[j], inks[j]);
        }
    }

    private static int bonusColor(boolean superBonus) {
        if (palette().flat()) return superBonus ? 0xff14617a : 0xff84531f;
        return superBonus ? CYAN : CREAM;
    }

    private static void drawCell(GuiGraphicsExtractor g, Font font, int code, float x, float y, float cw, float rh,
                                 float size, int mode, long now, int copies, long age) {
        boolean scatter = code == SCATTER || code == SUPER_SCATTER;
        var quality = GamblingConfig.CASES_QUALITY.get();
        boolean decorated = quality != GamblingConfig.CasesQuality.LOW;
        float phase = age >= 0 ? Math.min(1, age / 280f) : 1;
        float pulse = (float) Math.sin(Math.PI * phase);
        int color = scatter ? bonusColor(code == SUPER_SCATTER) : code == TOTEM ? 0xffbade79 : CREAM;
        if (scatter) {
            float growth = 1 - (1 - phase) * (1 - phase) * (1 - phase);
            float width = size + (cw - 2.4f - size) * growth;
            float height = size + (rh - 2.4f - size) * growth;
            float glow = (float) (.18 + .04 * Math.sin(now / 310.0) + (copies > 1 ? .07 : 0)) + .29f * pulse;
            if (decorated) GamblingShapes.glow(g, x - width / 2, y - height / 2, width, height, 5, color, glow);
            GamblingShapes.outline(g, x - width / 2, y - height / 2, width, height, 5, color,
                    mix(palette().inset(), color, .17f + .07f * pulse));
        }
        if (scatter && decorated && copies > 0) {
            float orbit = size * .51f;
            GamblingMesh.draw(g, mesh -> {
                double angle = (now % 4900) / 4900.0;
                for (int i = 0; i < 2; i++)
                    CasesEffects.particle(mesh, GamblingMesh.polar(x, y, orbit, angle + i * .5), .55, .8,
                            bonusColor(code == SUPER_SCATTER), (int) (72 + 33 * Math.sin(angle * Math.PI * 2)));
            });
        }
        if (wild(code) && sticky(code, mode))
            GamblingShapes.outline(g, x - size / 2, y - size / 2, size, size, 4,
                    mix(palette().border, wildColor(code), .42f), palette().inset());
        if (pulse > .01f && (scatter || code >= 5 && code <= TOTEM)) {
            if (decorated) drawLanding(g, x, y, size, phase, pulse, color, scatter,
                    quality == GamblingConfig.CasesQuality.HIGH ? 4 : 2);
            size *= 1 + .11f * pulse;
        }
        drawSymbol(g, font, code, x, y, size);
    }

    private static void drawLanding(GuiGraphicsExtractor g, float x, float y, float size, float phase, float pulse,
                                    int ink, boolean scatter, int count) {
        GamblingShapes.glow(g, x - size / 2, y - size / 2, size, size, 6, ink, pulse * .53f);
        GamblingMesh.draw(g, mesh -> {
            float radius = size * (.30f + .30f * phase);
            if (scatter) mesh.arc(x, y, radius, radius + .8, 0, 1, .6,
                    turn -> GamblingMesh.alpha(ink, (int) (135 * pulse)));
            for (int i = 0; i < count; i++)
                CasesEffects.particle(mesh, GamblingMesh.polar(x, y, radius * (1 + .12 * (i % 2)), i * .38197 + .17),
                        .65, .9, ink, (int) (144 * pulse));
        });
    }

    private static int coinInk(int code) {
        return coin(code) >= 25 ? CREAM : coin(code) >= 10 ? CYAN : 0xff76dfa7;
    }

    private static int wildColor(int code) {
        return switch (code) {
            case BOOST_WILD -> palette().flat() ? 0xff147747 : 0xff76dfa7;
            case BOOST_WILD + 2 -> palette().flat() ? 0xff80570d : 0xffffce70;
            default -> palette().flat() ? 0xff7442aa : VIOLET;
        };
    }

    static void drawSymbol(GuiGraphicsExtractor g, Font font, int code, float x, float y, float size) {
        if (code < STACKS.length && code >= 0) {
            drawItem(g, code, x, y, size);
        } else if (code >= WILD) {
            float radius = size * .5f;
            boolean diamond = wild(code);
            int color = diamond ? wildColor(code) : coinInk(code);
            int sides = diamond ? 4 : 32;
            if (diamond && GamblingConfig.CASES_QUALITY.get() != GamblingConfig.CasesQuality.LOW)
                GamblingShapes.glow(g, x - radius * .68f, y - radius * .68f, radius * 1.36f, radius * 1.36f,
                        4, color, CasesEffects.qualityGlow() * (boostedWild(code) ? .55f : .20f));
            GamblingMesh.draw(g, mesh -> {
                for (int i = 0; i < sides; i++) {
                    double a = i / (double)sides, b = (i+1) / (double)sides;
                    var center = new GamblingMesh.Point(x, y);
                    int face = mix(palette().inset(), color, diamond ? (i == 0 || i == 3 ? .36f : .23f) : .30f);
                    mesh.triangle(center, GamblingMesh.polar(x,y,radius,a), GamblingMesh.polar(x,y,radius,b), face);
                    if (diamond) {
                        int inner = mix(face, color, .32f);
                        mesh.radialQuad(x, y, radius * .72, radius * .77, a, b, inner, inner, inner, inner);
                    }
                    int rim = !diamond && i % 2 == 0 ? mix(color, palette().inset(), .3f) : color;
                    mesh.radialQuad(x, y, radius * .85, radius, a, b, rim, rim, rim, rim);
                }
            });
            centered(g, font, code == WILD ? t("wild").getString() : boost(code) + "×", Math.round(x),
                    (int)y - 3, (int)size * 4 / 5, .82f, color);
        }
    }

    private static void drawItem(GuiGraphicsExtractor g, int code, float x, float y, float size) {
        var pose = g.pose();
        pose.pushMatrix();
        try {
            pose.translate(x, y);
            pose.scale(size / 16, size / 16);
            g.fakeItem(STACKS[code], -8, -8);
        } finally { pose.popMatrix(); }
    }

    void drawProgress(GuiGraphicsExtractor g, Font font, int x, int y, int room, boolean showDetail, long now) {
        updateProgress(0, count(shownBoard, SCATTER), now);
        updateProgress(1, count(shownBoard, SUPER_SCATTER), now);
        var p = palette();
        int mode = state.getIntOr("mode",0);
        String detail = showDetail ? bonusDetail() : "";
        int height = detail.isEmpty() ? 32 : 43;
        int tone = mode >= BONUS ? bonusColor(mode == SUPER) : p.accent;
        var events = bonusFlights.active(flightNow);
        float bonusFlash = 0, superFlash = 0;
        for (var event : events) {
            if (event.mode() == SUPER) superFlash = Math.max(superFlash, event.glow(flightNow));
            else bonusFlash = Math.max(bonusFlash, event.glow(flightNow));
        }
        boolean reduced = GamblingConfig.CASES_QUALITY.get() == GamblingConfig.CasesQuality.LOW;
        float flash = Math.max(bonusFlash, superFlash);
        int flashInk = bonusColor(superFlash > bonusFlash);
        if (!reduced) {
            GamblingShapes.softGlow(g, x, y, room, height, 7, tone, 2.5f, 2, .38f);
            if (flash > .01f) GamblingShapes.softGlow(g, x, y, room, height, 7, flashInk, 5, 3, .92f * flash);
        }
        GamblingShapes.outline(g, x, y, room, height, 7,
                mix(mix(p.border, tone, .30f), flashInk, flash * .8f), p.inset());
        for (int row = 0; row < 2; row++)
            drawProgressRow(g, font, x + 3, y + 4 + row * 12, room - 6, row, now,
                    row == 0 ? bonusFlash : superFlash);
        if (!detail.isEmpty()) centered(g, font, detail, x + room / 2, y + 30, room - 4, .88f,
                mode == SUPER ? bonusColor(true) : p.secondaryText());
        drawBonusFlights(g, events, x, y, room, reduced);
    }

    private void drawBonusFlights(GuiGraphicsExtractor g, List<SlotsBonusFlight.Activation> events,
                                  int x, int y, int room, boolean reduced) {
        if (flightGrid == null || events.isEmpty()) return;
        var grid = flightGrid;
        // Outside the reels' scissor and above the progress frame; the card coordinates follow the live layout.
        g.nextStratum();
        for (var event : events) {
            int row = event.mode() == SUPER ? 1 : 0;
            float targetY = y + 10 + row * 12;
            for (int i = 0; i < event.symbols().size(); i++) {
                long start = event.starts(i);
                if (flightNow < start || flightNow >= start + event.travelMs()) continue;
                var symbol = event.symbols().get(i);
                float fromX = grid.x() + (symbol.cell() / ROWS + .5f) * grid.cw();
                float fromY = grid.y() + (symbol.cell() % ROWS + .5f) * grid.rh();
                float targetX = x + room - 37 + (i % 3) * 6;
                float t = event.travel(i, flightNow);
                float px = fromX + (targetX - fromX) * t;
                float lift = reduced ? 0 : Math.min(17, grid.rh() * .55f);
                float py = fromY + (targetY - fromY) * t - lift * (float)Math.sin(Math.PI * t);
                float size = grid.size() + (4.5f - grid.size()) * t;
                int color = bonusColor(symbol.code() == SUPER_SCATTER);
                if (!reduced) {
                    float power = .20f + .56f * (float)Math.sin(Math.PI * t);
                    GamblingShapes.softGlow(g, px - size / 2, py - size / 2, size, size,
                            size / 2, color, 3, 2, power);
                }
                drawItem(g, symbol.code(), px, py, size);
            }
        }
    }

    private String bonusDetail() {
        int count = FreeSpinCounter.available(state);
        if (count == 0) return "";
        String spins = t("free_left", count).getString();
        return state.getIntOr("mode",0) >= BONUS ? spins : appendDetail(t("second").getString(), spins);
    }

    /** The counter is a view of the remaining award, irrespective of how a round started. */
    static final class FreeSpinCounter {
        private FreeSpinCounter() {}

        static int available(CompoundTag snapshot) {
            String countName = snapshot.getIntOr("mode",0) >= BONUS ? "remaining" : "second";
            return Math.max(0, snapshot.getIntOr(countName,0));
        }
    }

    private void updateProgress(int type, int count, long now) {
        int next = Math.min(3, count);
        int old = visibleProgress[type];
        for (int i = Math.min(old, next); i < Math.max(old, next); i++) progressAt[type][i] = i < next ? now : 0;
        visibleProgress[type] = next;
    }

    private void drawProgressRow(GuiGraphicsExtractor g, Font font, int x, int y, int room, int type, long now, float flash) {
        boolean isSuper = type == 1;
        var p = palette();
        int ink = bonusColor(isSuper);
        int number = visibleProgress[type];
        int textRoom = room - 51;
        if (flash > .01f) {
            GamblingShapes.outline(g, x, y, room, 11, 3, mix(p.border, ink, flash * .87f),
                    mix(p.inset(), ink, flash * .18f));
        }
        drawItem(g, isSuper ? SUPER_SCATTER : SCATTER, x + 6, y + 5.5f, 10);
        centered(g, font, t(isSuper ? "super" : "bonus").getString(),
                x + 14 + textRoom / 2, y + 2, textRoom, .85f, mix(p.text, ink, flash * .7f));
        for (int i = 0; i < 3; i++) {
            int px = x + room - 36 + i * 6;
            float fresh = Math.max(0, 1 - (now - progressAt[type][i]) / 450f);
            int fill = i < number ? mix(ink, p.text, fresh * .48f) : mix(p.border, ink, flash * .58f);
            if (i < number && fresh > 0 && GamblingConfig.CASES_QUALITY.get() != GamblingConfig.CasesQuality.LOW)
                GamblingShapes.glow(g, px, y + 4, 4, 4, 2, ink, fresh * .65f);
            GamblingShapes.rect(g, px, y + 4, 4, 4, 2, fill);
        }
        centered(g, font, number + "/3", x + room - 9, y + 2, 17, .85f, ink);
    }

    Component progressTooltip(int x, int y, int room, int mx, int my) {
        if (!hit(mx, my, x, y + 4, room, 24)) return null;
        boolean isSuper = my >= y + 16;
        int progress = count(SlotsState.board(state), isSuper ? SUPER_SCATTER : SCATTER);
        var label = t(isSuper ? "super" : "bonus").copy().append(" · " + progress + "/3");
        if (progress > 0 && progressWager() > 0)
            label.append("\n").append(t("accumulated", GamblingScreen.format(progressWager())));
        return label.append("\n").append(t(isSuper ? "super_progress_tip" : "bonus_progress_tip"));
    }

    void perimeter(GuiGraphicsExtractor g, int x, int y, int w, int h, long now) {
        int mode = state.getIntOr("mode",0);
        boolean emitting = mode >= BONUS && (active() || locked(now) && state.getIntOr("previousMode",0) >= BONUS);
        if (emitting) bonusColorMode = mode;
        boolean superBonus = bonusColorMode == SUPER;
        bonusEffects.update(now, emitting, 1, true, superBonus, 0);
        bonusEffects.frame(g, x, y, w, h, GamblingShapes.WINDOW, bonusColor(superBonus), now);
        bonusEffects.particles(g, x, y, w, h, now);
    }

    void drawDialog(GuiGraphicsExtractor g, Font font, int width, int height, int mx, int my, long wager, long now, boolean closePressed) {
        boolean summary = dialog == null && summary(now);
        if (!summary && dialog == null) return;
        if (dialog == Dialog.BUY_CONFIRM) wager = quotedWager;
        var bounds = bounds(font, width, height, summary, wager);
        int x = bounds.x(), y = bounds.y(), w = bounds.w(), h = bounds.h();
        var p = palette();
        g.pose().pushMatrix();
        try {
            g.nextStratum();
            g.fill(0,0,width,height,0x99000000);
            int completed = state.getIntOr("completed",0);
            int color = summary ? bonusColor(!state.getBooleanOr("maxWin",false) && completed == SUPER) : p.accent;
            GamblingShapes.outline(g, x,y,w,h,8,color,p.panel);
            if (summary) {
                if (state.getBooleanOr("maxWin",false) && GamblingConfig.CASES_QUALITY.get() != GamblingConfig.CasesQuality.LOW) {
                    int particles = GamblingConfig.CASES_QUALITY.get() == GamblingConfig.CasesQuality.HIGH ? 36 : 16;
                    double age = Math.max(0, now - summaryAt) / 1700.0;
                    GamblingMesh.draw(g, mesh -> {
                        for (int i = 0; i < particles; i++) {
                            double angle = i * 2.399963;
                            double drift = 5 + 15 * ((age + i * .12) % 1);
                            double px = x + w / 2.0 + Math.cos(angle) * (w * .47 + drift);
                            double py = y + h / 2.0 + Math.sin(angle) * (h * .46 + drift);
                            int opacity = (int)(210 * (1 - (age + i * .12) % 1));
                            CasesEffects.particle(mesh,new GamblingMesh.Point(px,py),.8+i%4*.23,2.1,CREAM,opacity);
                        }
                    });
                }
                centered(g,font,t(state.getBooleanOr("maxWin",false) ? "max_win" : state.getIntOr("completed",0) == SUPER
                        ? "super_complete" : "bonus_complete").getString(),x+w/2,y+24,w-18,1.7f,color);
                long total = state.getBooleanOr("maxWin",false) ? state.getLongOr("payout",0L) : state.getLongOr("payout",0L) - state.getLongOr("bonusStart",0L);
                double progress = summaryAt == 0 ? 1 : Math.max(0,Math.min(1,(now-summaryAt)/850.0));
                long shown = (long)(total * (1 - (1-progress) * (1-progress)));
                centered(g,font,GamblingScreen.format(shown) + " USDT",x+w/2,y+66,w-18,1.65f,p.text);
                centered(g,font,ratio(total,state.getLongOr("wager",0L)),x+w/2,y+91,w-18,1.2f,color);
                if (completed >= BONUS) {
                    int top = y + 106, bottom = summaryButton(bounds, mayRepeat() ? 1 : 0).y() - 4;
                    if (bottom - top >= 28) drawSummaryItem(g, x + w / 2f, (top + bottom) / 2f,
                            (bottom - top) / 2f - 3, completed == SUPER, now);
                }
                if (mayRepeat())
                    GamblingCards.modalButton(g, font, summaryButton(bounds, 1), LotteryView.t("buy_again"), true, false, mx, my, false);
                GamblingCards.modalButton(g, font, summaryButton(bounds, 0), t("continue"), true, true, mx, my, false);
                return;
            }
            GamblingCards.closeButton(g,closeBox(bounds),!submitting,closeBox(bounds).contains(mx,my)?1:0,closePressed?1:0);
            centered(g,font,t(switch(dialog) {case AUTO -> "number"; case BUY,BUY_CONFIRM -> "buy"; case RESET -> "reset"; case PAYTABLE -> "paytable";})
                    .getString(),x+w/2,y+10,w-48,1,p.text);
            if (dialog == Dialog.AUTO) {
                for (int i = 0; i < AUTOPLAY.length; i++) {
                    int value = AUTOPLAY[i];
                    GamblingCards.modalButton(g, font, presetButton(bounds, i),
                            Component.literal(value == -1 ? "∞" : String.valueOf(value)), true, value == autoCount, mx, my, false);
                }
                GamblingCards.modalButton(g, font, new GamblingCards.Box(x+12,y+108,w-24,20),
                        t("stop_on_bonus", tCommon(stopOnBonus ? "auto.on" : "auto.off")), true, stopOnBonus, mx, my, false);
                GamblingCards.modalButton(g, font, new GamblingCards.Box(x+12,y+h-30,w-24,20),
                        t("start_auto"), true, true, mx, my, false);
            } else if (dialog == Dialog.BUY) {
                drawBuyCards(g, font, bounds, mx, my, wager, now);
            } else if (dialog == Dialog.RESET || dialog == Dialog.BUY_CONFIRM) {
                drawConfirmation(g, font, bounds, wager, mx, my);
            } else {
                String[] tabs = {"symbols","paylines","special","rules"};
                int cw=(w-20)/tabs.length;
                for (int i=0;i<tabs.length;i++) tile(g,font,x+10+i*cw,y+24,cw-2,18,t(tabs[i]),i==tab);
                if (tab==0) {
                    drawSymbolTable(g, font, x, y, w, h, width, height, mx, my);
                } else if (tab==1) {
                    linePreview.draw(g, font, new GamblingCards.Box(x, y, w, h), mx, my);
                } else {
                    drawPaytableGuide(g, font, bounds);
                }
            }
        } finally {
            
            g.pose().popMatrix();
        }
    }

    private void drawSummaryItem(GuiGraphicsExtractor g, float x, float center, float room, boolean superBonus, long now) {
        var quality = GamblingConfig.CASES_QUALITY.get();
        boolean decorated = quality != GamblingConfig.CasesQuality.LOW;
        double age = summaryAt == 0 ? 1 : Math.max(0, now - summaryAt) / 1000.0;
        double intro = Math.min(1, age / .55);
        double grow = .62 + .38 * intro * (2 - intro);
        float y = center + (decorated ? (float) Math.sin(age * 3.9) * 1.5f : 0);
        double radius = Math.min(21, room * .69) * grow * (decorated ? 1 + .035 * Math.sin(age * 4.7) : 1);
        int color = bonusColor(superBonus);
        int glow = superBonus ? CYAN : CREAM;
        if (decorated) GamblingShapes.glow(g, x - (float)radius, y - (float)radius, (float)radius * 2,
                (float)radius * 2, (float)radius, glow, superBonus ? .67f : .45f);
        GamblingMesh.draw(g, mesh -> {
            mesh.arc(x, y, 0, radius, 0, 1, .6, turn -> mix(palette().inset(), color, .16f));
            mesh.arc(x, y, radius - 1, radius, 0, 1, .65, turn -> GamblingMesh.alpha(color, 155));
            if (!decorated) return;
            if (superBonus) mesh.arc(x, y, radius + 1.8, radius + 2.45, age * .13, .48, .55,
                    turn -> GamblingMesh.alpha(glow, (int) (135 * Math.sin(Math.PI * turn))));
            int particles = quality == GamblingConfig.CasesQuality.HIGH ? (superBonus ? 14 : 10) : 6;
            for (int i = 0; i < particles; i++) {
                double phase = (age * .65 + i / (double) particles) % 1;
                double orbit = radius + 3 + Math.min(5, room - radius - 5) * phase;
                CasesEffects.particle(mesh, GamblingMesh.polar(x, y, orbit, i * .38197 + age * .06),
                        .65 + i % 3 * .26, 1.1, i % 3 == 0 ? 0xfff8fbff : glow,
                        (int) (140 * intro * Math.sin(Math.PI * phase)));
            }
        });
        drawItem(g, superBonus ? SUPER_SCATTER : SCATTER, x, y, (float) (radius * 1.58));
    }

    private static void drawSymbolTable(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h,
                                        int screenWidth, int screenHeight, int mx, int my) {
        var p = palette();
        int pill = Math.min(53, (w - 54) / 4);
        int six = x + w - 11 - pill, five = six - pill - 5;
        int nameX = x + 32, nameWidth = five - 7 - nameX;
        centered(g, font, "5", five + pill / 2, y + 47, pill, 1, p.secondaryText());
        centered(g, font, "6", six + pill / 2, y + 47, pill, 1, p.secondaryText());

        int rowHeight = Math.min(16, (h - 65) / HORIZONTAL.length);
        Component hovered = null;
        for (int i = 0; i < HORIZONTAL.length; i++) {
            int row = y + 60 + i * rowHeight;
            int baseline = row + (rowHeight - 8) / 2;
            Component name = STACKS[i].getHoverName();
            boolean cropped = font.width(name) > nameWidth;
            String label = cropped ? font.plainSubstrByWidth(name.getString(), Math.max(0, nameWidth - font.width("…"))) + "…"
                    : name.getString();
            drawItem(g, i, x + 19, row + rowHeight / 2f, Math.min(13, rowHeight));
            g.enableScissor(nameX, row, nameX + Math.max(0, nameWidth), row + rowHeight);
            try {
                drawText(g, font, label, nameX, baseline, p.text);
            } finally { g.disableScissor(); }
            drawPayPill(g, font, five, row, pill, rowHeight - 2, VERTICAL[i]);
            drawPayPill(g, font, six, row, pill, rowHeight - 2, HORIZONTAL[i]);
            if (cropped && hit(mx, my, x + 12, row, five - x - 14, rowHeight)) hovered = name;
        }

        if (hovered != null) {
            
            g.pose().pushMatrix();
            try {
                g.nextStratum();
                var lines = font.split(hovered, Math.min(222, screenWidth - 16));
                int boxW = lines.stream().mapToInt(font::width).max().orElse(0) + 10;
                int boxH = lines.size() * 11 + 7;
                int left = Math.max(3, Math.min(mx + 10, screenWidth - boxW - 3));
                int top = my + boxH + 10 < screenHeight ? my + 10 : Math.max(3, my - boxH - 5);
                GamblingShapes.outline(g, left, top, boxW, boxH, 5, p.tooltipBorder(), p.tooltip());
                for (int i = 0; i < lines.size(); i++)
                    g.text(font, lines.get(i), left + 5, top + 5 + i * 11,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(p.text), !p.flat());
                
            } finally { g.pose().popMatrix(); }
        }
    }

    private static void drawPayPill(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, int amount) {
        var p = palette();
        GamblingShapes.outline(g, x, y, w, h, 4, p.border, p.inset());
        centered(g, font, ratio(amount, UNIT), x + w / 2, y + (h - 7) / 2, w - 8, .87f, p.text);
    }

    private void drawBuyCards(GuiGraphicsExtractor g, Font font, DialogBounds bounds, int mx, int my, long wager, long now) {
        var p = palette();
        boolean enabled = wager >= MIN_BUY && wager <= MAX_WAGER;
        for (int i = 0; i < BUYS.size(); i++) {
            var offer = BUYS.get(i);
            var card = buyCard(bounds, i);
            boolean featured = offer.mode() == SUPER;
            int accent = bonusColor(featured);
            float hover = enabled && card.contains(mx, my) ? 1 : 0;
            float press = buyPressedAt != 0 && buy == i + 1
                    ? Math.max(0, 1 - (now - buyPressedAt) / 130f) : 0;
            int shift = Math.round(2 * press);
            GamblingCards.frame(g, card, accent, hover, press, featured, now, i + 7);
            int designHeight = Math.max(100, card.h());
            float scale = Math.min(1, card.h() / (float) designHeight);
            int room = Math.max(12, (int) ((card.w() - 10) / scale));
            g.pose().pushMatrix();
            try {
                g.pose().translate((float)(card.center()),(float)(card.y()));
                g.pose().scale((float)(scale),(float)(scale));
                int ink = GamblingCards.textAccent(accent);
                GamblingCards.text(g, font, t(featured ? "super" : "bonus"), 0, 8, room, 1.08f, ink);
                int buyY = designHeight - 23;
                int detailsY = buyY - 38;
                float size = Math.min(38, Math.min(room, detailsY - 21));
                float itemY = (18 + detailsY) / 2f + shift;
                if (featured && GamblingConfig.CASES_QUALITY.get() != GamblingConfig.CasesQuality.LOW)
                    GamblingShapes.glow(g, -size / 3, itemY - size / 3, size * 2 / 3, size * 2 / 3,
                            size / 2, accent, .40f + .26f * hover);
                drawItem(g, featured ? SUPER_SCATTER : SCATTER, 0, itemY, size);
                GamblingCards.text(g, font, t("free_left", offer.spins()), 0, detailsY, room, .92f, p.secondaryText());
                GamblingCards.text(g, font, Component.literal(ratio(offer.costHundredths(), UNIT)), 0,
                        detailsY + 11, room, 1, ink);
                String costText = enabled ? GamblingScreen.format(cost(wager, i + 1)) + " USDT" : "—";
                GamblingCards.text(g, font, Component.literal(costText), 0, detailsY + 23, room,
                        1.12f, enabled ? p.text : p.secondaryText());
                int buttonWidth = Math.min(88, room);
                GamblingCards.buttonFace(g, font, new GamblingCards.Box(-buttonWidth / 2, buyY + shift,
                        buttonWidth, 17), t("buy"), accent, enabled, hover);
            } finally { g.pose().popMatrix(); }
        }
        centered(g, font, t("buy_min", GamblingScreen.format(MIN_BUY)).getString(),
                bounds.x() + bounds.w() / 2, bounds.y() + bounds.h() - 16, bounds.w() - 18, .9f, p.secondaryText());
    }

    private static GamblingCards.Box buyCard(DialogBounds dialog, int index) {
        var row = new GamblingCards.Box(dialog.x() + 11, dialog.y() + 30, dialog.w() - 22, dialog.h() - 52);
        return GamblingCards.cell(row, 3, 1, 6, index);
    }

    private record DialogBounds(int x, int y, int w, int h) {}

    private static GamblingCards.Box closeBox(DialogBounds b) {
        return GamblingCards.modalClose(new GamblingCards.Box(b.x(), b.y(), b.w(), b.h()));
    }

    private static GamblingCards.Box presetButton(DialogBounds b, int i) {
        return SlotsAutoplayLayout.preset(b.x() + 12, b.y() + 29, b.w() - 24, i);
    }

    private static GamblingCards.Box summaryButton(DialogBounds b, int row) {
        return new GamblingCards.Box(b.x() + 12, b.y() + b.h() - 12 - 20 - row * 24, b.w() - 24, 20);
    }

    private static GamblingCards.Box confirmButton(DialogBounds b, int i) {
        return GamblingCards.rowCell(b.x() + 12, b.y() + b.h() - 27, b.w() - 24, 19, 2, 4, i);
    }
    private record GuideCard(int icon, Component title, Component text, int color) {}

    private DialogBounds bounds(Font font, int width, int height, boolean summary, long wager) {
        int w = Math.min(!summary && (dialog == Dialog.BUY || dialog == Dialog.PAYTABLE && tab == 1) ? 422 : 296, width - 18);
        int h = summary && mayRepeat() ? 230 : 206;
        if (!summary) {
            h = switch (dialog) {
                case AUTO -> 164;
                case BUY -> 195;
                case PAYTABLE -> tab == 1 ? 320 : 215;
                case RESET, BUY_CONFIRM -> {
                    boolean reset = dialog == Dialog.RESET;
                    boolean warning = reset || needsReset(wager, buy);
                    int progress = warning ? 50 + textHeight(font, t("reset_warning"), w - 45) : 0;
                    int detail = reset ? 37 : 61 + textHeight(font, t("buy_notice"), w - 38);
                    yield 57 + progress + detail;
                }
            };
        }
        h = Math.min(h, height - 14);
        return new DialogBounds((width - w) / 2, (height - h) / 2, w, h);
    }

    private static int textHeight(Font font, Component text, int width) {
        return font.split(text, width).size() * 11;
    }

    private void drawConfirmation(GuiGraphicsExtractor g, Font font, DialogBounds b, long wager, int mx, int my) {
        var p = palette();
        int x = b.x() + 12, w = b.w() - 24, y = b.y() + 25;
        int footer = confirmButton(b, 0).y();
        boolean reset = dialog == Dialog.RESET;
        boolean warning = reset || needsReset(wager, buy);
        int scrollTop = y;
        int clipBottom = footer - (reset ? 5 : 17);
        int desired = (reset ? 37 : 61 + textHeight(font, t("buy_notice"), b.w() - 38))
                + (warning ? 50 + textHeight(font, t("reset_warning"), b.w() - 45) : 0);
        beginScroll(g, x, y, w, clipBottom, desired);
        try {
            y -= displayedDialogScroll;
            if (reset) {
                int half = (w - 6) / 2;
                wagerCard(g, font, x, y, half, t("previous_bet"), progressWager());
                wagerCard(g, font, x + w - half, y, half, t("new_bet"), wager);
                y += 37;
            } else {
                var offer = BUYS.get(buy - 1);
                boolean superBonus = offer.mode() == SUPER;
                int color = bonusColor(superBonus);
                GamblingShapes.rect(g, x, y, w, 53, 6, p.inset());
                drawItem(g, superBonus ? SUPER_SCATTER : SCATTER, x + 14, y + 11, 12);
                centered(g, font, t(superBonus ? "super" : "bonus").getString() + " #" + buy,
                        x + w / 2, y + 5, w - 40, 1, color);
                centered(g, font, GamblingScreen.format(cost(wager, buy)) + " USDT",
                        x + w / 2, y + 16, w - 12, 1.36f, p.text);
                centered(g, font, t("free_left", offer.spins()).getString() + " · " + ratio(offer.costHundredths(), UNIT),
                        x + w / 2, y + 31, w - 12, .87f, p.secondaryText());
                centered(g, font, tCommon("round.wager", GamblingScreen.format(wager)).getString(),
                        x + w / 2, y + 41, w - 12, .85f, p.secondaryText());
                y = paragraph(g, font, t("buy_notice"), x + 7, y + 57, w - 14, p.secondaryText()) + 4;
            }
            if (warning) {
                int[] board = SlotsState.board(state);
                y = progressCard(g, font, x, y, w, false, count(board, SCATTER));
                y = progressCard(g, font, x, y, w, true, count(board, SUPER_SCATTER));
                int boxHeight = textHeight(font, t("reset_warning"), w - 21) + 8;
                GamblingShapes.outline(g, x, y, w, boxHeight, 5, mix(p.border, p.warning(), .62f), p.inset());
                paragraph(g, font, t("reset_warning"), x + 10, y + 4, w - 21, p.warning());
            }
        } finally { g.disableScissor(); }
        scrollThumb(g, x + w + 3, scrollTop, clipBottom);
        if (!reset && !purchaseError.isEmpty())
            GamblingCards.text(g, font, tCommon("status." + purchaseError, GamblingScreen.format(MIN_BUY)), b.x() + b.w() / 2,
                footer - 13, w - 4, .92f, p.loss());
        GamblingCards.modalButton(g, font, confirmButton(b, 0), t("cancel"), !submitting, false, mx, my, false);
        GamblingCards.modalButton(g, font, confirmButton(b, 1), t("confirm"), reset || quoteReady && !submitting, true, mx, my, false);
    }

    private static void wagerCard(GuiGraphicsExtractor g, Font font, int x, int y, int w, Component label, long wager) {
        var p = palette();
        GamblingShapes.rect(g, x, y, w, 30, 5, p.inset());
        centered(g, font, label.getString(), x + w / 2, y + 4, w - 8, .87f, p.secondaryText());
        centered(g, font, wager > 0 ? GamblingScreen.format(wager) + " USDT" : "—",
                x + w / 2, y + 16, w - 8, 1, p.text);
    }

    private int progressCard(GuiGraphicsExtractor g, Font font, int x, int y, int w, boolean superBonus, int count) {
        var p = palette();
        int color = bonusColor(superBonus);
        GamblingShapes.rect(g, x, y, w, 19, 5, p.inset());
        drawItem(g, superBonus ? SUPER_SCATTER : SCATTER, x + 10, y + 9.5f, 10);
        String label = t(superBonus ? "super" : "bonus").getString() + " · " + count + "/3";
        if (count > 0 && progressWager() > 0)
            label += " · " + t("accumulated", GamblingScreen.format(progressWager())).getString();
        centered(g, font, label, x + 20 + (w - 24) / 2, y + 6, w - 24, .85f, color);
        return y + 21;
    }

    private static String wildChance(int index) {
        return String.format(java.util.Locale.US, "%.2f", WILD_TICKETS[index] / 100.0);
    }

    private List<GuideCard> guide() {
        if (tab == 2) return List.of(
                new GuideCard(WILD, t("wild"), t("special_wild"), VIOLET),
                new GuideCard(BOOST_WILD + 1, t("wild"), t("special_wild_boost",
                        wildChance(0), wildChance(1), wildChance(2)), wildColor(BOOST_WILD + 1)),
                new GuideCard(TOKEN + 1, t("special_multiplier"), t("special_coin", SUPER_MULTIPLIER_CAP), palette().accent),
                new GuideCard(TOTEM, STACKS[TOTEM].getHoverName(), t("special_totem"), palette().accent),
                new GuideCard(SCATTER, STACKS[SCATTER].getHoverName(), t("special_star"), bonusColor(false)),
                new GuideCard(SUPER_SCATTER, STACKS[SUPER_SCATTER].getHoverName(), t("special_heart"), bonusColor(true)));
        return List.of(
                new GuideCard(SCATTER, t("bonus"), t("bonus_progress_tip"), bonusColor(false)),
                new GuideCard(SUPER_SCATTER, t("super"), t("super_progress_tip"), bonusColor(true)),
                new GuideCard(-1, t("rules"), t("rules_hint", ROUND_CASCADES, MAX_BONUS_SPINS, MAX_WIN), palette().accent),
                new GuideCard(-1, Component.literal("RTP"), t("rtp", String.format(java.util.Locale.US, "%.2f%% (±%.2f)", 99.14, .26)), palette().accent));
    }

    private void drawPaytableGuide(GuiGraphicsExtractor g, Font font, DialogBounds b) {
        int x = b.x() + 10, w = b.w() - 25, top = b.y() + 47, bottom = b.y() + b.h() - 8;
        var cards = guide();
        int total = cards.stream().mapToInt(card -> 19 + textHeight(font, card.text(), w - 38)).sum();
        Component note = t("coin_table_note");
        if (tab == 2) total += 53 + textHeight(font, note, w - 12) + COINS.length * 22;
        beginScroll(g, x, top, w, bottom, total);
        int y = top - displayedDialogScroll;
        var p = palette();
        try {
            for (var card : cards) {
                int height = 16 + textHeight(font, card.text(), w - 38);
                if (y + height > top && y < bottom) {
                    GamblingShapes.rect(g, x, y, w, height, 5, p.inset());
                    if (card.icon() >= 0) drawSymbol(g, font, card.icon(), x + 16, y + 16, 16);
                    centered(g, font, card.title().getString(), x + 32 + (w - 38) / 2, y + 4, w - 38, .95f, card.color());
                    paragraph(g, font, card.text(), x + 32, y + 15, w - 38, p.text);
                }
                y += height + 3;
            }
            if (tab == 2) {
                if (y + 22 > top && y < bottom) {
                    var previews = new GamblingCards.Box(x, y, w, 22);
                    for (int i = 0; i < WILD_TICKETS.length; i++) {
                        var cell = GamblingCards.cell(previews, 3, 1, 4, i);
                        int code = BOOST_WILD + i;
                        GamblingShapes.outline(g, cell.x(), cell.y(), cell.w(), cell.h(), 5,
                                mix(p.border, wildColor(code), .48f), p.inset());
                        drawSymbol(g, font, code, cell.center(), cell.y() + 11, 20);
                    }
                }
                y += 25;
                centered(g, font, t("special_multiplier").getString(), x + w / 2, y + 3, w - 12, 1, p.accent);
                y = paragraph(g, font, note, x + 6, y + 15, w - 12, p.secondaryText());
                int col = (w - 22) / 4;
                String[] modes = {"stats.ordinary", "second", "bonus", "super"};
                for (int i = 0; i < modes.length; i++)
                    centered(g, font, t(modes[i]).getString(), x + 22 + col * i + col / 2, y + 3,
                            col - 2, .72f, p.secondaryText());
                y += 13;
                for (int i = 0; i < COINS.length; i++, y += 22) {
                    if (y + 22 <= top || y >= bottom) continue;
                    GamblingShapes.rect(g, x, y, w, 20, 4, p.inset());
                    drawSymbol(g, font, TOKEN + i, x + 11, y + 10, 15);
                    for (int mode = BASE; mode <= SUPER; mode++) {
                        double chance = WEIGHTS[mode][TOKEN] * coinTickets(i) / 100_000.0;
                        String value = String.format(java.util.Locale.US, "%.5f%%", chance);
                        centered(g, font, value, x + 22 + col * mode + col / 2, y + 7, col - 3, .81f, p.text);
                    }
                }
            }
        } finally { g.disableScissor(); }
        scrollThumb(g, b.x() + b.w() - 8, top, bottom);
    }

    private static int paragraph(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int width, int color) {
        for (var line : font.split(text, width)) {
            drawText(g, font, line, x, y, color);
            y += 11;
        }
        return y;
    }

    private void beginScroll(GuiGraphicsExtractor g, int x, int top, int w, int bottom, int content) {
        dialogScrollMax = Math.max(0, content - Math.max(0, bottom - top));
        dialogScroll = Math.min(dialogScroll, dialogScrollMax);
        dialogMotion.update(dialogScroll,dialogScrollMax,System.nanoTime());
        displayedDialogScroll=(int)Math.round(dialogMotion.position());
        g.enableScissor(x, top, x + w, Math.max(top, bottom));
    }

    private void scrollThumb(GuiGraphicsExtractor g, int x, int top, int bottom) {
        if (dialogScrollMax <= 0 || bottom <= top) return;
        int h = bottom - top;
        int thumb = Math.min(h, Math.max(8, h * h / (h + dialogScrollMax)));
        com.sss.cryptoeconomy.client.EconomyScrollbar.draw(g,GamblingTheme.economyPalette(null),x - 2,top,7,h,top + (h - thumb) * displayedDialogScroll / dialogScrollMax,thumb,false);
    }

    Dialog closeToken(){return dialog;}
    boolean canClose(){return dialog!=null&&!submitting;}
    boolean closeHit(Font font,double mx,double my,int width,int height,long wager){
        if(!canClose())return false;
        if(dialog==Dialog.BUY_CONFIRM)wager=quotedWager;
        return closeBox(bounds(font,width,height,false,wager)).contains(mx,my);
    }

    boolean click(Font font, double mx,double my,int width,int height,long wager,long now, boolean canSend, IntConsumer send, Runnable cancel) {
        boolean summary = dialog == null && summary(now);
        if (!summary && dialog == null) return false;
        if (dialog == Dialog.BUY_CONFIRM) wager = quotedWager;
        var bounds = bounds(font, width, height, summary, wager);
        int x = bounds.x(), y = bounds.y(), w = bounds.w(), h = bounds.h();
        if (summary) {
            if (canSend && summaryButton(bounds, 0).contains(mx, my)) send.accept(-1);
            else if (canSend && mayRepeat() && summaryButton(bounds, 1).contains(mx, my)) repeat();
            return true;
        }
        if (submitting) return true;
        if(closeBox(bounds).contains(mx,my)){cancel.run();return true;}
        if(dialog==Dialog.AUTO){
            for(int i=0;i<AUTOPLAY.length;i++)
                if(presetButton(bounds,i).contains(mx,my)) autoCount=AUTOPLAY[i];
            if(hit(mx,my,x+12,y+108,w-24,20))stopOnBonus=!stopOnBonus;
            if(hit(mx,my,x+12,y+h-30,w-24,20)){autoRemaining=autoCount;close();}
        } else if(dialog==Dialog.BUY){
            if (buyPressedAt == 0 && wager >= MIN_BUY && wager <= MAX_WAGER) {
                for (int i = 0; i < BUYS.size(); i++) {
                    if (!buyCard(bounds, i).contains(mx, my)) continue;
                    buy = i + 1;
                    quotedWager = wager;
                    buyPressedAt = now;
                    break;
                }
            }
        } else if(dialog==Dialog.RESET || dialog==Dialog.BUY_CONFIRM){
            if (confirmButton(bounds, 0).contains(mx, my)) cancel.run();
            else if (canSend && confirmButton(bounds, 1).contains(mx, my)) {
                if (dialog == Dialog.RESET) {
                    close();
                    send.accept(4);
                } else if (quoteReady) {
                    submitting = true;
                    send.accept(buy | 4);
                }
            }
        } else {
            int cw=(w-20)/4;
                        for (int i = 0; i < 4; i++) if (hit(mx,my,x+10+i*cw,y+24,cw-2,18) && tab != i) {
                tab = i;
                dialogScroll = 0; dialogMotion.snap(0); displayedDialogScroll=0;
                dialogScrollMax = 0;
            }
            if (tab == 1) linePreview.click(new GamblingCards.Box(x, y, w, h), mx, my);
        }
        return true;
    }

    private static boolean hit(double mx,double my,int x,int y,int w,int h){return mx>=x&&mx<x+w&&my>=y&&my<y+h;}
    private static void tile(GuiGraphicsExtractor g,Font f,int x,int y,int w,int h,Component label,boolean primary){
        var p=palette();
        GamblingShapes.rect(g,x,y,w,h,5,primary?p.primary():p.raised());
        centered(g,f,label.getString(),x+w/2,y+(h-8)/2,w-5,1,primary?p.primaryText():p.text);
    }
    static void centered(GuiGraphicsExtractor g,Font font,String text,int x,int y,int width,float scale,int color){
        float factor=Math.min(scale,width/(float)Math.max(1,font.width(text)));
        if(factor<=0)return;
        g.pose().pushMatrix();
        try {
            g.pose().translate((float)(x),(float)(y));
            g.pose().scale((float)(factor),(float)(factor));
            drawCentered(g,font,text,0,0,color);
        } finally {g.pose().popMatrix();}
    }
    static String ratio(long amount,long wager){return wager<=0?"0.00×":String.format(java.util.Locale.US,"%.2f×",amount/(double)wager);}
    static Component t(String key,Object... values){return Component.translatable("gambling.slots."+key,values);}
    private static Component tCommon(String key, Object... args){return Component.translatable("gambling."+key,args);}
}
