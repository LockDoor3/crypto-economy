package com.sss.gambling;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.registries.DeferredHolder;

import static com.sss.gambling.GamblingCards.Box;
import static com.sss.gambling.GamblingTheme.*;
import static com.sss.gambling.LotteryRules.*;
import static com.sss.gambling.LotteryLayout.brushArea;
import static com.sss.gambling.LotteryLayout.cell;
import static com.sss.gambling.LotteryLayout.ticketBox;

final class LotteryView {
    enum Dialog { TYPES, PAYTABLE, RESULT, HISTORY }

    record Stroke(int cell, LotteryScratch mask) {}
    private record Dust(float x, float y, float vx, float vy, float size, int color, long born, int life, int cell) {}
    private record Cue(DeferredHolder<SoundEvent, SoundEvent> sound, float volume, long at) {}

    static final int BLUE = 0xff81c4f6, PURPLE = 0xffd5a5fb, GOLD = 0xffffd477;
    private static final int[] CONFETTI = {GOLD, 0xff7be5ab, PURPLE, 0xffffffff, 0xffff777a};
    private static final ItemStack[] STACKS = Arrays.stream(new Item[]{Items.COAL, Items.COPPER_INGOT, Items.IRON_INGOT,
        Items.GOLD_INGOT, Items.EMERALD, Items.DIAMOND, Items.GOLDEN_APPLE, Items.NETHER_STAR, Items.NETHERITE_INGOT,
        Items.HEART_OF_THE_SEA, Items.TNT, Items.AMETHYST_SHARD, Items.LAPIS_LAZULI, Items.GOLD_NUGGET}).map(ItemStack::new).toArray(ItemStack[]::new);
    private static final int[] COLORS = {0xffb1b8c5, 0xfff3a277, 0xffdde1eb, GOLD, 0xff70eba1, 0xff83e3ff,
        0xffffbe60, 0xfff6dcff, 0xffd6b3ef, BLUE, 0xffff696a, 0xffc7a2ef, 0xff759bff, 0xffedc365};

    private CompoundTag ticket = new CompoundTag(), previous = new CompoundTag();
    private UUID id;
    private final LotteryCanvas canvas = new LotteryCanvas();
    private final LotteryScratch[] pending = masks(), awaiting = masks(), confirmedMasks = masks();
    private final long[] revealedAt = new long[15];

    private static LotteryScratch[] masks() {
        LotteryScratch[] result = new LotteryScratch[15];
        Arrays.setAll(result, i -> new LotteryScratch());
        return result;
    }

    void beginFrame(){canvas.beginFrame();}
    void dispose() { canvas.close(); }
    private final ArrayList<Integer> queue = new ArrayList<>(15);
    private final ArrayList<Dust> particles = new ArrayList<>(100);
    private final ArrayList<SimpleSoundInstance> sounds = new ArrayList<>(8);
    private final ArrayList<Cue> cues = new ArrayList<>(6);
    private SimpleSoundInstance scratchSound;
    private long boughtAt, convertedAt, resultAt, effectAt, nextAuto, nextScratchSound, lastScratch, lastFx;
    private long autoAt, completeAt;
    private LotteryScratch autoBefore = new LotteryScratch();
    private int autoCell = -1, usedCell = -1;
    private long nextStrokeAt;
    private boolean automatic, dragging, resultPending;
    private double mouseX, mouseY;
    private Dialog dialog;
    private boolean repeatPending;
    private String repeatError = "";
    private CompoundTag viewed;
    private final LotteryPanels panels = new LotteryPanels();

    static Component t(String key, Object... args) { return Component.translatable("gambling.lottery." + key, args); }
    static Component name(Type type) { return t(type == Type.LUCKY ? "lucky" : "treasure"); }
    static Component item(int symbol) { return STACKS[symbol].getHoverName(); }
    static int accent(Type type) { return type == Type.LUCKY ? BLUE : PURPLE; }

    Type type() {
        return active() ? LotteryState.type(ticket) : Type.fromId(GamblingConfig.LOTTERY_TYPE.get());
    }

    private CompoundTag displayed() {
        return com.sss.cryptoeconomy.PortNbt.hasUuid(ticket,"id") && LotteryState.type(ticket) == type() ? ticket : new CompoundTag();
    }

    boolean active() { return com.sss.cryptoeconomy.PortNbt.hasUuid(ticket,"id") && !ticket.getBooleanOr("complete",false); }
    boolean played() { return displayed().getBooleanOr("complete",false); }
    boolean automatic() { return automatic; }
    boolean modal() { return dialog != null; }
    boolean hasQueuedStroke() { return !queue.isEmpty() || usedCell >= 0; }
    boolean busy(long now) { return boughtAt != 0 && now - boughtAt < 460 || resultPending || modal(); }
    UUID id() { return id; }
    long price() { return active() ? ticket.getLongOr("price",0L) : 0; }

    void open(Dialog next) {
        if (next == Dialog.TYPES && active()) return;
        release();
        panels.reset();
        dialog = next;
    }

    void drawDialog(GuiGraphicsExtractor g, Font font, int width, int height, int mx, int my, long now, long minimum, boolean mayBuy, boolean closePressed) {
        CompoundTag item = viewed == null ? ticket : viewed;
        panels.dialog(this, g, font, width, height, mx, my, now, dialog,
            dialog == Dialog.HISTORY || dialog == Dialog.RESULT ? LotteryState.type(item) : type(), item, repeatPending, repeatError, minimum, mayBuy,closePressed);
    }

    Dialog closeToken(){return dialog;}
    boolean canClose(){return dialog!=null&&!repeatPending;}
    boolean closeHit(int width,int height,double mx,double my){return canClose()&&panels.closeHit(dialog,width,height,mx,my);}

    void clickDialog(int width, int height, double mx, double my, Runnable repeat) {
        if (repeatPending) return;
        int choice = panels.choose(dialog, width, height, mx, my);
        if (choice == LotteryPanels.REPEAT) { repeat.run(); return; }
        if (choice >= 0 && !active()) {
            GamblingConfig.LOTTERY_TYPE.set(choice);
            GamblingConfig.saveClient();
            dismiss();
        } else if (choice == -2) dismiss();
    }

    void scrollDialog(double delta) {
        if (dialog == Dialog.PAYTABLE) panels.scrollPaytable(delta);
    }

    void history(CompoundTag snapshot, UUID historyId) {
        for (Tag n : com.sss.cryptoeconomy.PortNbt.list(snapshot,"history",Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag)n;
            if (com.sss.cryptoeconomy.PortNbt.hasUuid(entry,"id") && com.sss.cryptoeconomy.PortNbt.uuid(entry,"id").equals(historyId)) {
                open(Dialog.HISTORY);
                viewed = entry;
                return;
            }
        }
    }

    void dismiss() { dialog = null; viewed = null; repeatError = ""; }
    void requestRepeat() { repeatPending = true; repeatError = ""; }
    void repeatTimedOut() {
        if (repeatPending) { repeatPending = false; repeatError = "stale"; }
    }
    void toggleAuto() {
        if (!automatic) release();
        automatic = !automatic;
    }

    void leave() {
        release();
        automatic = false;
        convertedAt = 0;
        resultPending = false;
        effectAt = 0;
        dismiss();
        var manager = Minecraft.getInstance().getSoundManager();
        sounds.forEach(manager::stop);
        sounds.clear();
        cues.clear();
    }

    void accept(CompoundTag snapshot, String status, boolean animate, long now) {
        if (repeatPending && !status.equals("ready")) {
            repeatPending = false;
            if (status.equals("lottery_bought")) dismiss();
            else repeatError = status;
        }
        CompoundTag next = snapshot.getCompoundOrEmpty("active");
        var past = com.sss.cryptoeconomy.PortNbt.list(snapshot,"history",Tag.TAG_COMPOUND);
        if (!com.sss.cryptoeconomy.PortNbt.hasUuid(next,"id") && !past.isEmpty()) next = past.getCompoundOrEmpty(0);
        UUID nextId = com.sss.cryptoeconomy.PortNbt.hasUuid(next,"id") ? com.sss.cryptoeconomy.PortNbt.uuid(next,"id") : null;
        if (nextId == null) return;
        boolean newTicket = !nextId.equals(id);
        if (newTicket) {
            previous = displayed();
            for (int i = 0; i < pending.length; i++) {
                pending[i].clear();
                awaiting[i].clear();
                confirmedMasks[i].clear();
            }
            Arrays.fill(revealedAt, 0);
            queue.clear();
            id = nextId;
            usedCell = autoCell = -1;
            completeAt = 0;
            convertedAt = 0;
            if (animate && status.equals("lottery_bought")) {
                boughtAt = now;
                play(GamblingSounds.LOTTERY_PURCHASE, 1);
            }
        }
        if (usedCell >= 0 && !status.equals("ready")) {
            if (status.equals("wait") || status.equals("stale")) retry();
            else {
                if (next.getBooleanOr("complete",false) && !newTicket) confirmedMasks[usedCell].merge(awaiting[usedCell]);
                awaiting[usedCell].clear();
                usedCell = -1;
            }
        }
        int revealed = next.getIntOr("revealed",0), prior = newTicket ? 0 : ticket.getIntOr("revealed",0);
        int additions = revealed & ~prior;
        boolean finished = next.getBooleanOr("complete",false) && (newTicket || !ticket.getBooleanOr("complete",false));
        if (animate && !newTicket && additions != 0) {
            int cell = Integer.numberOfTrailingZeros(additions);
            var me = LotteryState.type(next);
            int sym = com.sss.cryptoeconomy.PortNbt.intArray(next,"cells")[cell];
            if (automatic) {
                autoCell = cell;
                autoAt = now;
                autoBefore = confirmedMasks[cell];
                nextAuto = now + 145;
                stopScratch();
                scratchSound = play(GamblingSounds.LOTTERY_SCRATCH, .60f);
                lastScratch = now + 65;
            }
            long at = now + (automatic ? 145 : 0);
            revealedAt[cell] = at;
            cue(GamblingSounds.LOTTERY_REVEAL, automatic ? .38f : .60f, at);
            int strength = 1;
            if (me == Type.TREASURE && sym == Symbol.HEART.ordinal()) {
                cue(GamblingSounds.LOTTERY_HEART, .76f, at + 35);
                convertedAt = at + 800;
                strength = 3;
            } else if (me == Type.TREASURE && sym == Symbol.TNT.ordinal()) {
                cue(GamblingSounds.LOTTERY_TNT, .78f, at + 35);
                strength = 3;
            } else if (me == Type.LUCKY && cell == 5 && next.getIntOr("bonus",0) > 0) {
                cue(GamblingSounds.LOTTERY_MULTIPLIER, .96f, at + 55);
                strength = 2;
            } else if (me == Type.LUCKY && cell < 5
                    && outcome(me, next, revealed).baseHundredths() > outcome(me, ticket, prior).baseHundredths()) {
                cue(GamblingSounds.LOTTERY_MATCH, .75f, at + 50);
                strength = 2;
            }
            emitCell(me, cell, sym, strength, at);
        }
        if (finished) {
            automatic = false;
            queue.clear();
            if (animate && !newTicket && status.equals("lottery_result")) {
                resultPending = true;
                completeAt = now;
                resultAt = Math.max(now + (LotteryState.type(next) == Type.TREASURE ? 360 : 220), convertedAt + 70);
                for (int i = 0; i < revealedAt.length; i++) {
                    if (revealedAt[i] > 0 && com.sss.cryptoeconomy.PortNbt.intArray(next,"cells").length > i
                            && com.sss.cryptoeconomy.PortNbt.intArray(next,"cells")[i] == Symbol.TNT.ordinal()) {
                        resultAt = Math.max(resultAt, revealedAt[i] + 450);
                    }
                }
            }
        }
        ticket = next;
        if (!ticket.getBooleanOr("complete",false) || newTicket) {
            for (int i = 0; i < LotteryState.type(ticket).cells; i++) confirmedMasks[i] = LotteryState.mask(ticket, i);
        }
        int selected = next.getIntOr("selected",0);
        queue.removeIf(cell -> (revealed & 1 << cell) != 0
            || LotteryState.type(ticket).picks == Integer.bitCount(selected) && (selected & 1 << cell) == 0);
    }

    void tick(long now, boolean shown) {
        if (scratchSound != null && now - lastScratch > 80) stopScratch();
        if (shown) cues.removeIf(cue -> {
            if (cue.at() > now) return false;
            play(cue.sound(), cue.volume());
            return true;
        });
        if (convertedAt != 0 && now >= convertedAt) {
            if (shown) play(GamblingSounds.LOTTERY_MULTIPLIER, .96f);
            convertedAt = 0;
        }
        if (resultPending && now >= resultAt && shown) {
            resultPending = false;
            effectAt = now;
            if (ticket.getBooleanOr("max",false)) play(GamblingSounds.LOTTERY_MAX_WIN, 1);
            else play(GamblingSounds.result(ticket.getLongOr("price",0L), ticket.getLongOr("payout",0L)), .95f);
            open(Dialog.RESULT);
        }
    }

    boolean nextAuto(long now) {
        if (!automatic || !active() || busy(now) || now < nextAuto || hasQueuedStroke()) return false;
        nextAuto = now + 150;
        return true;
    }

    void retry() {
        if (usedCell < 0) return;
        pending[usedCell].merge(awaiting[usedCell]);
        queue.remove(Integer.valueOf(usedCell));
        queue.add(0, usedCell);
        awaiting[usedCell].clear();
        usedCell = -1;
    }

    Stroke nextStroke() {
        long now = net.minecraft.util.Util.getMillis();
        if (!active() || usedCell >= 0 || queue.isEmpty() || now < nextStrokeAt) return null;
        nextStrokeAt = now + 100;
        int cell = queue.remove(0);
        LotteryScratch bits = pending[cell];
        pending[cell] = new LotteryScratch();
        awaiting[cell] = bits;
        usedCell = cell;
        return new Stroke(cell, bits);
    }

    boolean begin(double x, double y, Box area, long now) {
        if (!area.contains(x, y) || !active() || automatic || busy(now)) return false;
        dragging = true;
        mouseX = x;
        mouseY = y;
        scratch(x, y, area, now, false);
        return true;
    }

    boolean drag(double x, double y, Box area, long now) {
        if (!dragging || !active() || automatic || busy(now)) return false;
        double dx = x - mouseX, dy = y - mouseY;
        double brush = Math.max(1, cell(ticketBox(area, type()), type(), 0).w() / 36d);
        int steps = Math.max(1, Math.min(1500, (int) Math.ceil(Math.hypot(dx, dy) / brush)));
        for (int j = 1; j <= steps; j++) scratch(mouseX + dx * j / steps, mouseY + dy * j / steps, area, now, dx != 0 || dy != 0);
        mouseX = x;
        mouseY = y;
        return true;
    }

    boolean release() {
        boolean was = dragging;
        dragging = false;
        stopScratch();
        return was;
    }

    private void scratch(double x, double y, Box area, long now, boolean moving) {
        if (!area.contains(x, y)) return;
        Type type = type();
        Box board = ticketBox(area, type);
        int confirmed = ticket.getIntOr("selected",0), picked = confirmed, revealed = ticket.getIntOr("revealed",0);
        for (int c = 0; c < type.cells; c++) if (!pending[c].empty() || !awaiting[c].empty()) picked |= 1 << c;
        for (int c = 0; c < type.cells; c++) {
            int bit = 1 << c;
            if ((revealed & bit) != 0 || type == Type.LUCKY && c == 5 && (revealed & 31) != 31) continue;
            if ((picked & bit) == 0 && Integer.bitCount(picked) >= type.picks) continue;
            Box box = cell(board, type, c);
            if (!box.contains(x, y)) continue;
            double u = (x - box.x()) / box.w(), v = (y - box.y()) / box.h();
            boolean round = type == Type.LUCKY;
            if (LotteryScratch.distance(u, v, round) > 0) continue;
            if (!pending[c].stamp(u, v, round, confirmedMasks[c], awaiting[c])) return;
            if (!queue.contains(c)) queue.add(c);
            if (moving) {
                lastScratch = now;
                if (now >= nextScratchSound) {
                    stopScratch();
                    scratchSound = play(GamblingSounds.LOTTERY_SCRATCH, .83f);
                    nextScratchSound = now + 130;
                }
                addDust((float) ((x - board.x()) / board.w()), (float) ((y - board.y()) / board.h()),
                    type == Type.LUCKY ? 0xffccdbea : 0xffd6bde9, 2, now, -1);
            }
            return;
        }
    }

    private void stopScratch() {
        if (scratchSound == null) return;
        Minecraft.getInstance().getSoundManager().stop(scratchSound);
        scratchSound = null;
    }

    private void cue(DeferredHolder<SoundEvent, SoundEvent> sound, float volume, long at) {
        if (cues.size() < 12) cues.add(new Cue(sound, volume, at));
    }

    private SimpleSoundInstance play(DeferredHolder<SoundEvent, SoundEvent> sound, float volume) {
        if (sound == null || !GamblingConfig.RESULT_SOUNDS.get() || GamblingConfig.RESULT_VOLUME.get() == 0) return null;
        var manager = Minecraft.getInstance().getSoundManager();
        sounds.removeIf(clip -> !manager.isActive(clip));
        if (sounds.size() >= 8) manager.stop(sounds.remove(0));
        SimpleSoundInstance clip = SimpleSoundInstance.forUI(sound.get(), 1, volume * GamblingConfig.RESULT_VOLUME.get() / 100);
        manager.play(clip);
        sounds.add(clip);
        return clip;
    }



    private void emitCell(Type type, int index, int symbol, int strength, long now) {
        Box ref = ticketBox(new Box(0, 0, 420, 290), type);
        Box tile = cell(ref, type, index);
        addDust((tile.center() - ref.x()) / (float) ref.w(), (tile.y() + tile.h() * .5f) / ref.h(),
            symbol < 0 ? accent(type) : COLORS[symbol], strength * 5, now,
            type == Type.TREASURE && (symbol == Symbol.TNT.ordinal() || symbol == Symbol.HEART.ordinal()) ? index : -1);
    }

    private void addDust(float x, float y, int color, int count, long now, int cell) {
        if (low()) return;
        var rng = ThreadLocalRandom.current();
        for (int i = 0; i < count && particles.size() < 96; i++) {
            particles.add(new Dust(x, y, rng.nextFloat(-.20f, .20f), rng.nextFloat(-.25f, -.06f),
                rng.nextFloat(.35f, 1.1f), color, now, rng.nextInt(260, cell < 0 ? 680 : 470), cell));
        }
    }

    private static boolean low() { return GamblingConfig.CASES_QUALITY.get() == GamblingConfig.CasesQuality.LOW; }
    private static float smooth(double t) { return (float) GamblingLayout.ease(t); }
    static int multiplierColor(int bonus) {
        return switch (bonus) {
            case 150 -> 0xff8aecae;
            case 200 -> BLUE;
            case 500 -> PURPLE;
            case 1000 -> GOLD;
            default -> 0xffadb7c8;
        };
    }

    static String multiple(int units) {
        String text = java.math.BigDecimal.valueOf(units).divide(java.math.BigDecimal.valueOf(UNITS))
            .stripTrailingZeros().toPlainString();
        return text + "×";
    }

    static LotteryRules.Outcome outcome(Type type, CompoundTag ticket, int revealed) {
        return evaluate(type, com.sss.cryptoeconomy.PortNbt.intArray(ticket,"cells"), revealed, ticket.getIntOr("bonus",0), ticket.getIntOr("revision",0));
    }

    private static Component equation(Outcome outcome) {
        String terms = multiple(outcome.baseHundredths() * 4);
        if (outcome.bonusHundredths() > 0) terms += " × " + multiple(outcome.bonusHundredths() * 4).replace("×", "");
        for (int i = 0; i < outcome.tnt(); i++) terms += " × " + multiple(200).replace("×", "");
        return Component.literal(terms + " → " + multiple(outcome.units()));
    }

    static int symbolColor(int symbol, boolean lucky) {
        if (lucky && symbol == Symbol.EMERALD.ordinal()) return 0xff70eba1;
        if (lucky && symbol == Symbol.DIAMOND.ordinal()) return 0xff7dd9f5;
        return COLORS[symbol];
    }

    void draw(GuiGraphicsExtractor g, Font font, Box area, long now) {
        GamblingShapes.rect(g, area.x(), area.y(), area.w(), area.h(), 8, palette().inset());
        Box place = ticketBox(brushArea(area), type());
        var shown = displayed();
        if (type() == Type.TREASURE) {
            int selection = shown.getIntOr("selected",0), revealed = shown.getIntOr("revealed",0);
            progress(g, font, new Box(area.x() + 8, area.y() + 4, area.w() / 2 - 11, 13),
                t("selected", Integer.bitCount(selection)), Integer.bitCount(selection));
            progress(g, font, new Box(area.center() + 3, area.y() + 4, area.w() / 2 - 11, 13),
                t("revealed", Integer.bitCount(revealed)), Integer.bitCount(revealed));
        }
        g.enableScissor(area.x() + 1, area.y() + 19, area.x() + area.w() - 1, area.y() + area.h() - 39);
        try {
            float transition = boughtAt == 0 ? 1 : smooth((now - boughtAt) / 460d);
            if (transition < 1 && com.sss.cryptoeconomy.PortNbt.hasUuid(previous,"id")) {
                drawTicket(g, font, moved(place, transition * area.w(), 1 - transition * .06f),
                    LotteryState.type(previous), previous, false, now);
            }
            drawTicket(g, font, moved(place, (transition - 1) * area.w(), .91f + transition * .09f),
                type(), shown, true, now);
            particles.removeIf(p -> now - p.born() > p.life());
            if (!low() && !particles.isEmpty()) {
                GamblingMesh.draw(g, mesh -> {
                    for (Dust p : particles) {
                        float at = (now - p.born()) / (float) p.life();
                        if (at < 0 || at >= 1) continue;
                        var point = new GamblingMesh.Point(place.x() + (p.x() + p.vx() * at) * place.w(),
                            place.y() + (p.y() + p.vy() * at + .24 * at * at) * place.h());
                        if (p.cell() >= 0) {
                            Box local = cell(place, type(), p.cell());
                            if (point.x() < local.x() + 3 || point.x() > local.x() + local.w() - 3
                                    || point.y() < local.y() + 3 || point.y() > local.y() + local.h() - 3) continue;
                        }
                        CasesEffects.particle(mesh, point, p.size(), 1.4f, p.color(), (int) (180 * (1 - at)));
                    }
                });
            }
        } finally { g.disableScissor(); }
        if (com.sss.cryptoeconomy.PortNbt.hasUuid(shown,"id")) {
            int revealed = shown.getIntOr("revealed",0), onScreen = revealed;
            int[] symbols = com.sss.cryptoeconomy.PortNbt.intArray(shown,"cells");
            for (int i = 0; i < symbols.length; i++) {
                if (now < revealedAt[i] || shown.getIntOr("type",0) == Type.TREASURE.ordinal()
                        && symbols[i] == Symbol.HEART.ordinal() && convertedAt > now) onScreen &= ~(1 << i);
            }
            var out = outcome(type(), shown, onScreen);
            long price = shown.getLongOr("price",0L);
            boolean settled = shown.getBooleanOr("complete",false) && revealed == onScreen;
            long paid = settled ? shown.getLongOr("payout",0L) : out.payout(price);
            summary(g, font, new Box(area.x() + 5, area.y() + area.h() - 37, area.w() - 10, 32),
                out, price, paid, settled);
        }
    }



    private static Box moved(Box b, float dx, float scale) {
        int w = Math.round(b.w() * scale), h = Math.round(b.h() * scale);
        return new Box(b.center() - w / 2 + Math.round(dx), b.y() + (b.h() - h) / 2, w, h);
    }

    private static void progress(GuiGraphicsExtractor g, Font font, Box box, Component text, int count) {
        GamblingCards.text(g, font, text, box.center(), box.y(), box.w(), .9f, palette().secondaryText());
        GamblingShapes.rect(g, box.x(), box.y() + 10, box.w(), 3, 1.5f, palette().border);
        if (count > 0) GamblingShapes.rect(g, box.x(), box.y() + 10, box.w() * count / 5f, 3, 1.5f, palette().accent);
    }

    static void summary(GuiGraphicsExtractor g, Font font, Box area, Outcome out, long price, long pay, boolean settled) {
        long net = pay - price;
        var p = palette();
        int netColor = net == 0 ? p.secondaryText() : net > 0 ? p.winText() : p.loss();
        Component[] headers = {settled ? Component.translatable("gambling.cases.payout_label") : t("estimate_label"),
            equation(out), Component.translatable("gambling.stats.label.net")};
        String[] values = {emcAmount(pay), multiple(out.units()), (net > 0 ? "+" : "") + emcAmount(net)};
        int[] colors = {p.text, p.accentText(), netColor};
        for (int i = 0; i < 3; i++) {
            Box b = GamblingCards.cell(area, 3, 1, 4, i);
            int tone = i == 1 ? p.accent : colors[i];
            if (i == 1 && !low()) GamblingShapes.softGlow(g, b.x(), b.y(), b.w(), b.h(), 6, tone, 2.8f, 2, .55f);
            int edge = mix(p.border, tone, i == 1 ? .55f : p.flat() ? .34f : .23f);
            int surface = p.flat() ? mix(p.panel, tone, i == 1 ? .17f : i == 2 ? .11f : .05f)
                    : mix(p.inset(), tone, i == 1 ? .15f : .07f);
            GamblingShapes.outline(g, b.x(), b.y(), b.w(), b.h(), 6, edge, surface);
            GamblingCards.text(g, font, headers[i], b.center(), b.y() + (i == 1 ? 21 : 5), b.w() - 7, .85f, p.secondaryText());
            GamblingCards.text(g, font, Component.literal(values[i]), b.center(), b.y() + (i == 1 ? 5 : 17),
                b.w() - 7, i == 1 ? 1.45f : 1.12f, colors[i]);
        }
    }

    private static String emcAmount(long value) {
        return UsdtAmounts.compact(java.math.BigInteger.valueOf(value)) + " USDT";
    }

    void drawTicket(GuiGraphicsExtractor g, Font font, Box b, Type type, CompoundTag shown, boolean live, long now) {
        boolean lucky = type == Type.LUCKY;
        int frame = lucky ? 0xfff5dc8e : 0xffd9b8f5;
        int top = lucky ? 0xff4b8cbf : 0xff7458a0;
        int bottom = lucky ? 0xff244d77 : 0xff3d2c61;
        GamblingShapes.rect(g, b.x() + 2, b.y() + 4, b.w(), b.h(), 7, 0x66000000);
        GamblingShapes.outline(g, b.x(), b.y(), b.w(), b.h(), 7, frame, bottom);
        GamblingShapes.gradient(g, b.x() + 2, b.y() + 2, b.w() - 4, b.h() - 4, 6, top, bottom, false);
        if (b.w() < 15 || b.h() < 12) return;
        rays(g, b, lucky, frame);
        ticketText(g, font, name(type), b.center(), b.y() + b.h() * .072f, b.w() * .89f, b.h() * .104f, frame);
        ticketText(g, font, t(lucky ? "lucky_caption" : "treasure_caption"), b.center(), b.y() + b.h() * .211f,
            b.w() * .90f, b.h() * .038f, 0xffeef0ff);
        if (lucky) {
            float x = b.x() + b.w() * .655f, y = b.y() + b.h() * .30f;
            GamblingShapes.outline(g, x, y, b.w() * .30f, b.h() * .56f, 5, frame, 0xff1a4064);
            ticketText(g, font, t("bonus"), b.x() + b.w() * .806f, y + b.h() * .057f, b.w() * .26f, b.h() * .052f, frame);
        }
        int[] symbols = com.sss.cryptoeconomy.PortNbt.intArray(shown,"cells");
        boolean complete = shown.getBooleanOr("complete",false);
        int selected = shown.getIntOr("selected",0), revealed = shown.getIntOr("revealed",0);
        int matching = lucky && symbols.length == type.cells ? outcome(type, shown, revealed).symbol() : -1;
        for (int i = 0; i < type.cells; i++) {
            Box tile = cell(b, type, i);
            int bit = 1 << i, symbol = i < symbols.length ? symbols[i] : -1;
            boolean found = (revealed & bit) != 0;
            boolean matchingTile = lucky ? i < 5 && matching > 0 && matching == symbol : found && symbol > 0;
            int tint = symbol < 0 ? accent(type) : symbolColor(symbol, lucky);
            long age = live && revealedAt[i] != 0 ? now - revealedAt[i] : 2000;
            boolean dull = complete && (selected & bit) == 0;
            boolean disabled = lucky ? i == 5 && (revealed & 31) != 31
                : Integer.bitCount(selected) >= 5 && (selected & bit) == 0;
            float radius = lucky ? tile.w() / 2f : Math.min(5, tile.w() * .14f);
            if ((matchingTile || symbol == Symbol.HEART.ordinal() && found || lucky && i == 5 && found) && !dull) {
                glowCell(g, tile, radius, tint, age);
            }
            GamblingShapes.outline(g, tile.x(), tile.y(), tile.w(), tile.h(), radius,
                matchingTile ? tint : mix(tint, bottom, .44f), mix(bottom, tint, .12f));
            g.enableScissor(tile.x(), tile.y(), tile.x() + tile.w(), tile.y() + tile.h());
            try {
                drawSymbol(g, font, tile, type, i, symbol, shown.getIntOr("bonus",0), found, age, dull);
                boolean autoSweep = live && autoCell == i && now - autoAt < 145;
                if (autoSweep) found = false;
                float cover = dull ? (live && completeAt > 0 ? 1 - smooth((now - completeAt) / 350d) : 0)
                    : found ? 1 - smooth(age / 155d) : 1;
                if (cover > 0 && !(live && autoCell == i && !autoSweep)) {
                    LotteryScratch mask = live && (selected & bit) != 0
                        ? new LotteryScratch(confirmedMasks[i].copyRows()) : new LotteryScratch();
                    if (autoSweep) {
                        mask = new LotteryScratch(autoBefore.copyRows());
                        mask.sweep((now - autoAt) / 145d, lucky);
                    } else if (live && (selected & bit) != 0 && !found) {
                        mask.merge(awaiting[i]);
                        mask.merge(pending[i]);
                    }
                    int slot = i + (lucky ? 0 : 15) + (live ? 0 : 30);
                    canvas.foil(g, tile, lucky, disabled, slot, mask, cover);
                    if (mask.empty() && cover > .85f) {
                        ticketText(g, font, Component.literal(disabled ? "–" : "?"), tile.center(),
                            tile.y() + tile.h() * .33f, tile.w() * .8f, tile.h() * .34f, 0xfffaf5ff);
                    }
                }
                if (dull) {
                    GamblingShapes.rect(g, tile.x(), tile.y(), tile.w(), tile.h(), radius, 0x990f0b22);
                }
            } finally { g.disableScissor(); }
        }
    }

    private static void rays(GuiGraphicsExtractor g, Box b, boolean lucky, int frame) {
        if (low()) return;
        g.enableScissor(b.x() + 3, b.y() + 3, b.x() + b.w() - 3, b.y() + b.h() - 3);
        try {
            GamblingMesh.draw(g, mesh -> {
                var center = new GamblingMesh.Point(b.x() + b.w() * .48, b.y() + b.h() * .62);
                for (int i = 0; i < 20; i++) {
                    if (lucky) {
                        double phase = i / 20d;
                        mesh.triangle(center, GamblingMesh.polar(center.x(), center.y(), b.w(), phase),
                            GamblingMesh.polar(center.x(), center.y(), b.w(), phase + .016), GamblingMesh.alpha(frame, 24));
                    } else {
                        float x = b.x() + (i * 83 % 101) * b.w() / 101f;
                        float y = b.y() + (i * 47 % 59) * b.h() / 59f;
                        mesh.triangle(new GamblingMesh.Point(x - 3, y), new GamblingMesh.Point(x + 3, y),
                            new GamblingMesh.Point(x, y - 3), GamblingMesh.alpha(frame, 46));
                    }
                }
            });
        } finally { g.disableScissor(); }
    }

    private static void glowCell(GuiGraphicsExtractor g, Box tile, float radius, int color, long age) {
        if (!low()) {
            float intensity = .50f + .30f * (1 - smooth(age / 1100d));
            GamblingShapes.softGlow(g, tile.x(), tile.y(), tile.w(), tile.h(), radius,
                color, 3, 3, intensity);
        }
    }

    private void drawSymbol(GuiGraphicsExtractor g, Font font, Box tile, Type type, int index, int symbol, int bonus,
                                   boolean revealed, long age, boolean dull) {
        if (type == Type.LUCKY && index == 5) {
            ticketText(g, font, Component.literal(multiple(bonus * 4)), tile.center(), tile.y() + tile.h() * .37f,
                tile.w() * .76f, tile.h() * .27f, multiplierColor(bonus));
            return;
        }
        if (symbol < 0) return;
        if (type == Type.TREASURE && symbol == Symbol.HEART.ordinal() && revealed && age >= 800) {
            ticketText(g, font, Component.literal(bonus > 0 ? multiple(bonus * 4) : "♥"), tile.center(),
                tile.y() + tile.h() * .40f, tile.w() * .85f, tile.h() * .27f, multiplierColor(bonus));
            return;
        }
        float dx = 0, dy = 0;
        if (revealed && symbol == Symbol.TNT.ordinal() && age < 450) {
            dx = (float) Math.sin(age / 19d) * (1 - smooth(age / 450d)) * tile.w() * .12f;
            if (!low()) GamblingShapes.rect(g, tile.x(), tile.y(), tile.w(), tile.h(), 4,
                GamblingMesh.alpha(COLORS[symbol], (int) (90 * (1 - smooth(age / 450d)))));
        }
        if (revealed && symbol == Symbol.HEART.ordinal() && age < 800) {
            dx = (float) Math.sin(age / 27d) * tile.w() * .075f;
            dy = tile.h() * smooth((age - 480) / 320d);
        }
        int size = Math.max(1, Math.round(tile.h() * (type == Type.LUCKY ? .69f : .57f)));
        drawItem(g, symbol, tile.center() + dx, tile.y() + tile.h() * (type == Type.LUCKY ? .5f : .40f) + dy, size);
        if (type == Type.TREASURE && symbol != Symbol.HEART.ordinal() && (revealed || dull)) {
            String label = symbol == Symbol.TNT.ordinal() ? "−50%" : multiple(treasureValue(symbol) * 4);
            ticketText(g, font, Component.literal(label), tile.center(), tile.y() + tile.h() * .72f,
                tile.w() * .9f, tile.h() * .20f, COLORS[symbol]);
        }
    }

    static void drawItem(GuiGraphicsExtractor g, int symbol, float cx, float cy, int size) {
        g.pose().pushMatrix();
        try {
            g.pose().translate((float)(cx - size / 2f),(float)(cy - size / 2f));
            g.pose().scale((float)(size / 16f),(float)(size / 16f));
            g.item(STACKS[symbol], 0, 0);
            
        } finally { g.pose().popMatrix(); }
    }

    private void ticketText(GuiGraphicsExtractor g, Font font, Component component, float center, float top, float room, float height, int color) {
        canvas.text(g, font, component, center, top, room, height, color);
    }

    void perimeter(GuiGraphicsExtractor g, int x, int y, int w, int h, long now) {
        int units = ticket.getIntOr("units",0);
        if (effectAt == 0 || units <= 0 || low()) return;
        float age = (now - effectAt) / 1000f;
        float amp = smooth(age / 1.15f) * (1 - smooth((age - 1.40f) / 1.30f));
        if (amp <= 0) return;
        int level = ticket.getBooleanOr("max",false) ? 15 : units >= 1000 * UNITS ? 10 : units >= 500 * UNITS ? 5
            : units >= 100 * UNITS ? 3 : units >= 50 * UNITS ? 2 : 1;
        if (level < 2) return;
        Box b = new Box(x + 1, y + 1, w - 2, h - 2);
        int glow = mix(GOLD, palette().accent, .18f);
        GamblingShapes.softGlow(g, b.x(), b.y(), b.w(), b.h(), GamblingShapes.WINDOW, glow,
            4 + level * .6f, level >= 10 ? 5 : 3, amp * (.50f + level * .075f));
        if (level >= 10) GamblingCards.sweep(g, b, GamblingShapes.WINDOW, age * .43, GOLD, .7f, 24, amp);
        int count = Math.min(75, 12 + level * 4);
        GamblingMesh.draw(g, mesh -> {
            for (int i = 0; i < count; i++) {
                float travel = age - i % 12 * .096f;
                if (travel <= 0 || travel >= 1.55f) continue;
                float phase = travel / 1.55f, at = (i * 73 % 109) / 109f;
                float drift = 2 + (10 + level * .75f) * phase;
                int side = i % 4;
                double sx = side == 0 ? x - drift : side == 1 ? x + w + drift : x + at * w;
                double sy = side == 2 ? y - drift : side == 3 ? y + h + drift : y + at * h;
                int color = level >= 10 ? CONFETTI[i % CONFETTI.length] : glow;
                int power = (int) (255 * amp * smooth(phase * 7) * (1 - phase));
                CasesEffects.particle(mesh, new GamblingMesh.Point(sx, sy), 1 + .055f * level, 2.8f, color, power);
            }
        });
    }
}
