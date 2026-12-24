package com.sss.gambling;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

final class GamblingNetwork {
    static final int STATUS = 0, CRASH = 1, ROULETTE = 2, UPGRADER = 3, MINES = 4, CASES = 5, SLOTS = 6, LOTTERY = 7, PLINKO = 8;
    static final int CASH_OUT = 15, MINE_REVEAL = 8, MINE_CASH_OUT = 9, SLOTS_NEXT = 10, SLOTS_ACK = 11, MINE_RANDOM = 12;
    static final int LOTTERY_SCRATCH = 13, LOTTERY_AUTO = 14, LOTTERY_REBUY = 16, SLOTS_QUOTE = 17, CLOSE_GUI = 18, PLINKO_DROP = 19, PLINKO_MASS = 20;
    static final int HISTORY_PER_GAME = 100;
    static final int HISTORY_LIMIT = PLINKO * HISTORY_PER_GAME;
    static final int EMC_DECIMAL_LENGTH = 32767;
    private static final class PacketDefaults {
        private static final UUID NO_ROUND = new UUID(0, 0);
    }

    static final UUID EMPTY = PacketDefaults.NO_ROUND;
    // Roulette choice IDs 0/1 now mean red/black, not even/odd.
    private static final String PROTOCOL = "26";
    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> payloadType(String path) {
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(GamblingApp.LEGACY_ID, "main/" + path));
    }

    record Request(int action, int menu, UUID token, long wager, long target, int choice, UUID mineRound, LotteryScratch scratch) implements CustomPacketPayload {
        static final Type<Request> TYPE = payloadType("request");
        static final StreamCodec<FriendlyByteBuf, Request> CODEC = StreamCodec.ofMember(Request::write, Request::read);
        @Override public Type<Request> type() { return TYPE; }
        Request(int action, int menu, UUID token, long wager, long target, int choice, UUID mineRound) {
            this(action, menu, token, wager, target, choice, mineRound, null);
        }

        Request(int action, int menu, UUID token, long wager, long target, int choice) {
            this(action, menu, token, wager, target, choice, PacketDefaults.NO_ROUND);
        }
        void write(FriendlyByteBuf b) {
            b.writeByte(action).writeInt(menu);
            b.writeUUID(token);
            b.writeLong(wager).writeLong(target).writeByte(choice);
            if (hasRound(action)) b.writeUUID(mineRound);
            if (action == LOTTERY_SCRATCH) {
                for (int row = 0; row < LotteryScratch.SIZE; row++) b.writeLong(scratch.row(row));
            }
        }

        static Request read(FriendlyByteBuf b) {
            int action = b.readUnsignedByte(), menu = b.readInt();
            UUID token = b.readUUID();
            long wager = b.readLong(), target = b.readLong();
            int choice = b.readUnsignedByte();
            UUID round = hasRound(action) ? b.readUUID() : PacketDefaults.NO_ROUND;
            LotteryScratch scratch = null;
            if (action == LOTTERY_SCRATCH) {
                long[] rows = new long[LotteryScratch.SIZE];
                for (int row = 0; row < rows.length; row++) rows[row] = b.readLong();
                scratch = new LotteryScratch(rows);
            }
            return new Request(action, menu, token, wager, target, choice, round, scratch);
        }

        private static boolean hasRound(int action) {
            return action == MINE_RANDOM || action == LOTTERY_SCRATCH || action == LOTTERY_AUTO || action == LOTTERY_REBUY;
        }
    }

    record Limits(int rtp, long min, long max, int rouletteCap, int enabled) {
        boolean allows(int game) { return (enabled & (1 << (game - 1))) != 0; }

        void write(FriendlyByteBuf b) {
            b.writeInt(rtp).writeLong(min).writeLong(max);
            b.writeInt(rouletteCap).writeByte(enabled);
        }

        static Limits read(FriendlyByteBuf b) {
            return new Limits(b.readInt(), b.readLong(), b.readLong(),
                    b.readInt(), b.readUnsignedByte());
        }
    }

    record Result(UUID id, int game, long wager, long payout, int detail, long minesReachedPayout,
                  long completedAt, int finalCrash, int rouletteChoice) {
        static final long UNKNOWN_MINES_PAYOUT = -1;
        static final int UNKNOWN_CRASH_POINT = -1;
        static final int UNKNOWN_ROULETTE_CHOICE = -1;
        private static final String ROULETTE_CHOICE_TAG = "rouletteChoice";

        Result {
            rouletteChoice = normalizeRouletteChoice(game, rouletteChoice);
        }

        Result(UUID id, int game, long wager, long payout, int detail) {
            this(id, game, wager, payout, detail, UNKNOWN_MINES_PAYOUT);
        }

        Result(UUID id, int game, long wager, long payout, int detail, long minesReachedPayout) {
            this(id, game, wager, payout, detail, minesReachedPayout, 0);
        }

        Result(UUID id, int game, long wager, long payout, int detail, long minesReachedPayout, long completedAt) {
            this(id, game, wager, payout, detail, minesReachedPayout, completedAt, UNKNOWN_CRASH_POINT);
        }

        Result(UUID id, int game, long wager, long payout, int detail, long minesReachedPayout,
               long completedAt, int finalCrash) {
            this(id, game, wager, payout, detail, minesReachedPayout, completedAt, finalCrash, UNKNOWN_ROULETTE_CHOICE);
        }

        static Result roulette(UUID id, long wager, long payout, int number, int choice) {
            return new Result(id, ROULETTE, wager, payout, number, UNKNOWN_MINES_PAYOUT, 0, UNKNOWN_CRASH_POINT, choice);
        }

        void storeRouletteChoice(CompoundTag tag) {
            if (rouletteChoice != UNKNOWN_ROULETTE_CHOICE) tag.putInt(ROULETTE_CHOICE_TAG, rouletteChoice);
        }

        static int loadRouletteChoice(CompoundTag tag) {
            if (!com.sss.cryptoeconomy.PortNbt.contains(tag,ROULETTE_CHOICE_TAG, Tag.TAG_INT)) return UNKNOWN_ROULETTE_CHOICE;
            return normalizeRouletteChoice(tag.getIntOr("game", 0), tag.getIntOr(ROULETTE_CHOICE_TAG, 0));
        }

        private static int normalizeRouletteChoice(int game, int choice) {
            return game == ROULETTE && choice >= 0 && choice < GamblingRules.ROULETTE_CHOICES
                    ? choice : UNKNOWN_ROULETTE_CHOICE;
        }

        boolean crashCashout() { return game == CRASH && payout > 0 && detail >= 100; }

        int outcome() {
            if (game == MINES) return payout > 0 ? 1 : -1;
            return Long.compare(payout, wager);
        }

        double minesMultiplier() {
            if (wager <= 0) return Double.NaN;
            if (minesReachedPayout >= 0) return (double) minesReachedPayout / wager;
            if (payout > 0) return (double) payout / wager;
            return detail == 0 ? 1 : Double.NaN;
        }

        void write(FriendlyByteBuf b) {
            b.writeUUID(id);
            b.writeByte(game).writeLong(wager).writeLong(payout).writeInt(detail).writeLong(minesReachedPayout)
                    .writeLong(completedAt).writeInt(finalCrash).writeByte(rouletteChoice);
        }
        static Result read(FriendlyByteBuf b) {
            return new Result(b.readUUID(), b.readUnsignedByte(), b.readLong(), b.readLong(), b.readInt(), b.readLong(),
                    b.readLong(), b.readInt(), b.readByte());
        }
    }

    record MineBoard(int count, int revealed, int exploded, int visibleMines, long wager, long payout,
                     boolean active, UUID roundId) {
        static final MineBoard EMPTY = new MineBoard(0, 0, -1, 0, 0, 0, false, PacketDefaults.NO_ROUND);

        MineBoard {
            if (active) {
                exploded = -1;
                visibleMines = 0;
            }
        }

        MineBoard settled(long payout, int explodedCell, int mineMask, boolean committed) {
            // Show a finished board after payment or a recorded mine hit, never during a live/failed round.
            boolean revealMines = committed && (payout > 0 || explodedCell >= 0);
            return new MineBoard(count, revealed, revealMines ? explodedCell : -1,
                    revealMines ? mineMask : 0, wager, payout, false, PacketDefaults.NO_ROUND);
        }
    }

    record Totals(String turnover, String paid, String net, long rounds, long wins, long losses, boolean partial) {
        void write(FriendlyByteBuf b) {
            b.writeUtf(turnover, EMC_DECIMAL_LENGTH).writeUtf(paid, EMC_DECIMAL_LENGTH).writeUtf(net, EMC_DECIMAL_LENGTH);
            b.writeLong(rounds).writeLong(wins).writeLong(losses).writeBoolean(partial);
        }

        static Totals read(FriendlyByteBuf b) {
            return new Totals(b.readUtf(EMC_DECIMAL_LENGTH), b.readUtf(EMC_DECIMAL_LENGTH), b.readUtf(EMC_DECIMAL_LENGTH),
                    b.readLong(), b.readLong(), b.readLong(), b.readBoolean());
        }
    }

    record State(int menu, UUID token, String balance, Limits limits, int crashTime,
                 int cap, long wager, String status, long played, long wins, String net,
                 String turnover, String paid, boolean partialTotals, List<Result> history, MineBoard mines,
                 List<Totals> gameTotals, CasesStatistics casesStats, boolean betReady, CompoundTag slots, CompoundTag lottery, CompoundTag plinko) implements CustomPacketPayload {
        static final Type<State> TYPE = payloadType("state");
        static final StreamCodec<FriendlyByteBuf, State> CODEC = StreamCodec.ofMember(State::write, State::read);
        @Override public Type<State> type() { return TYPE; }
        State(int menu, UUID token, String balance, Limits limits, int crashTime, int cap, long wager,
              String status, long played, long wins, String net, String turnover, String paid, boolean partialTotals,
              List<Result> history, MineBoard mines, List<Totals> gameTotals, CasesStatistics casesStats,
              boolean betReady, CompoundTag slots, CompoundTag lottery) {
            this(menu, token, balance, limits, crashTime, cap, wager, status, played, wins, net, turnover, paid,
                    partialTotals, history, mines, gameTotals, casesStats, betReady, slots, lottery, new CompoundTag());
        }
        void write(FriendlyByteBuf b) {
            b.writeInt(menu);
            b.writeUUID(token).writeUtf(balance, EMC_DECIMAL_LENGTH);
            limits.write(b);
            b.writeInt(crashTime).writeInt(cap).writeLong(wager);
            b.writeUtf(status, 64);
            b.writeLong(played).writeLong(wins);
            b.writeUtf(net, EMC_DECIMAL_LENGTH).writeUtf(turnover, EMC_DECIMAL_LENGTH).writeUtf(paid, EMC_DECIMAL_LENGTH);
            b.writeBoolean(partialTotals);
            b.writeVarInt(history.size());
            history.forEach(result -> result.write(b));
            b.writeByte(mines.count()).writeInt(mines.revealed()).writeByte(mines.exploded()); b.writeInt(mines.visibleMines());
            b.writeLong(mines.wager()).writeLong(mines.payout()).writeBoolean(mines.active());
            b.writeUUID(mines.roundId());
            gameTotals.forEach(total -> total.write(b));
            for (int i = gameTotals.size(); i <= PLINKO; i++) new Totals("0", "0", "0", 0, 0, 0, false).write(b);
            casesStats.write(b);
            b.writeBoolean(betReady);
            b.writeNbt(slots);
            b.writeNbt(lottery);
            b.writeNbt(plinko);
        }

        static State read(FriendlyByteBuf b) {
            int menu = b.readInt();
            UUID token = b.readUUID();
            String balance = b.readUtf(EMC_DECIMAL_LENGTH);
            Limits limits = Limits.read(b);
            int crash = b.readInt(), cap = b.readInt();
            long wager = b.readLong();
            String status = b.readUtf(64);
            long played = b.readLong(), wins = b.readLong();
            String net = b.readUtf(EMC_DECIMAL_LENGTH);
            String turnover = b.readUtf(EMC_DECIMAL_LENGTH), paid = b.readUtf(EMC_DECIMAL_LENGTH);
            boolean partial = b.readBoolean();
            int count = b.readVarInt();
            if (count < 0 || count > HISTORY_LIMIT) throw new IllegalArgumentException("Invalid history length");
            List<Result> history = new ArrayList<>(count);
            for (int i = 0; i < count; i++) history.add(Result.read(b));
            MineBoard mines = new MineBoard(b.readUnsignedByte(), b.readInt(), b.readByte(), b.readInt(),
                    b.readLong(), b.readLong(), b.readBoolean(), b.readUUID());
            List<Totals> totals = new ArrayList<>(PLINKO + 1);
            for (int i = 0; i <= PLINKO; i++) totals.add(Totals.read(b));
            return new State(menu, token, balance, limits, crash, cap, wager, status, played, wins, net,
                    turnover, paid, partial, history, mines, totals, CasesStatistics.read(b), b.readBoolean(), b.readNbt(), b.readNbt(), b.readNbt());
        }
    }

    /** Preserve the previous reserved access packet without using the values. */
    private record LegacyAccess() implements CustomPacketPayload {
        static final Type<LegacyAccess> TYPE = payloadType("legacy_access");
        static final StreamCodec<FriendlyByteBuf, LegacyAccess> CODEC = StreamCodec.of(
                (buf, ignored) -> buf.writeBoolean(false).writeBoolean(false), buf -> {
                    buf.readBoolean();
                    buf.readBoolean();
                    return new LegacyAccess();
                });
        @Override public Type<LegacyAccess> type() { return TYPE; }
    }

    static void register(RegisterPayloadHandlersEvent event) {
        // Required and versioned, with NeoForge's default main-thread dispatch.
        var registrar = event.registrar(PROTOCOL);
        registrar.playToServer(Request.TYPE, Request.CODEC, (request, context) -> {
            if (context.player() instanceof ServerPlayer player) GamblingServer.handle(player, request);
        });
        registrar.playToClient(State.TYPE, State.CODEC, (state, context) -> GamblingClient.receive(state));
        registrar.playToClient(LegacyAccess.TYPE, LegacyAccess.CODEC, (legacy, context) -> {});
    }

    static void request(Request request) { net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(request); }
    static void reply(ServerPlayer player, State state) { PacketDistributor.sendToPlayer(player, state); }
}
