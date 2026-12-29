package com.sss.gambling;

import com.sss.cryptoexchange.economy.GameWallet.ReceiptStatus;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.zip.CRC32;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/**
 * The authoritative per-world, per-player Gambling checkpoint. No wallet mutation
 * is sent until the exact before/after gambling subtrees and operation are forced.
 * A committed subtree already contains all history, rankings and lifetime counters.
 * The player NBT is only a mirror; neither its autosave nor bounded history is a
 * transaction marker. All operations run on the server thread under the world lock.
 */
final class GamblingRoundJournal {
    private static final int MAGIC = 0x43475231, VERSION = 1, MAX_BYTES = 16 * 1024 * 1024;
    static final String MARKER = "roundJournalV1";
    static final String SEQUENCE = "roundJournalSequence";
    interface Wallet extends LotteryWalletRecovery.Ledger {
        default boolean abort(UUID round){return true;} // legacy fixtures have no team obligation
    }
    enum Outcome { COMMITTED, ABORTED, RETRY }
    record Op(UUID id, String phase, long debit, long credit, long priorStake) {
        static Op stake(UUID id, long debit) { return new Op(id, "stake", debit, 0, 0); }
        static Op instant(UUID id, long debit, long credit) { return new Op(id, "terminal", debit, credit, 0); }
        static Op terminal(UUID id, long credit, long priorStake) { return new Op(id, "terminal", 0, credit, priorStake); }
        boolean valid() {
            if (id == null || debit < 0 || credit < 0 || priorStake < 0) return false;
            if ("stake".equals(phase)) return debit > 0 && credit == 0 && priorStake == 0;
            return "terminal".equals(phase) && ((debit > 0 && priorStake == 0) || (debit == 0 && priorStake > 0));
        }
    }
    record Entry(CompoundTag before, CompoundTag after, Op op) {
        static Entry committed(CompoundTag state) { return new Entry(state, null, null); }
    }
    record Recovery(CompoundTag state, Outcome outcome) {}

    private final Path parent;
    private final UUID owner;
    GamblingRoundJournal(Path parent, UUID owner) { this.parent = parent; this.owner = owner; }
    private Path dir() { return parent.resolve("gambling-rounds"); }
    private Path file() { return dir().resolve(owner + ".bin"); }
    private Path temp() { return dir().resolve(owner + ".new"); }
    private static boolean present(Path p) throws IOException {
        if (Files.exists(p, NOFOLLOW_LINKS)) return true;
        if (Files.notExists(p, NOFOLLOW_LINKS)) return false;
        throw new IOException("Cannot inspect Gambling checkpoint " + p);
    }
    private void directory(boolean create) throws IOException {
        if (!Files.isDirectory(parent, NOFOLLOW_LINKS)) throw new IOException("Invalid economy data directory");
        if (!present(dir()) && create) Files.createDirectory(dir());
        if (present(dir()) && !Files.isDirectory(dir(), NOFOLLOW_LINKS)) throw new IOException("Invalid Gambling directory");
    }
    Entry read(boolean previouslyJournaled) throws IOException {
        directory(false);
        if (!present(dir()) || !present(file())) {
            if (previouslyJournaled) throw new IOException("Missing authoritative Gambling checkpoint");
            // An unrenamed first temp cannot have caused any wallet operation.
            if (present(dir())) preserveTemp();
            return null;
        }
        if (!Files.isRegularFile(file(), NOFOLLOW_LINKS)) throw new IOException("Invalid Gambling checkpoint type");
        byte[] all;
        try (InputStream in = Files.newInputStream(file(), StandardOpenOption.READ, NOFOLLOW_LINKS)) {
            all = in.readNBytes(MAX_BYTES + 1);
        }
        if (all.length < 26 || all.length > MAX_BYTES) throw new IOException("Invalid Gambling checkpoint length");
        CRC32 crc = new CRC32();
        crc.update(all, 0, all.length - 4);
        if ((int)crc.getValue() != ByteBuffer.wrap(all, all.length - 4, 4).getInt())
            throw new IOException("Damaged Gambling checkpoint (checksum)");
        Entry entry;
        try (var in = new DataInputStream(new ByteArrayInputStream(all, 0, all.length - 4))) {
            if (in.readInt() != MAGIC || in.readUnsignedByte() != VERSION || !owner.equals(readUuid(in)))
                throw new IOException("Unknown Gambling checkpoint format or owner");
            boolean pending = in.readBoolean();
            var before = readTag(in);
            if (pending) {
                var op = new Op(readUuid(in), in.readUTF(), in.readLong(), in.readLong(), in.readLong());
                if (!op.valid()) throw new IOException("Invalid Gambling operation");
                entry = new Entry(before, readTag(in), op);
            } else entry = Entry.committed(before);
            if (in.read() != -1) throw new IOException("Trailing Gambling checkpoint data");
        } catch (RuntimeException malformed) {
            throw new IOException("Malformed Gambling checkpoint", malformed);
        }
        // The atomic rename, not a leftover temp, decides durable intent/commit.
        // Preserve interrupted writes for diagnostics and replay the authoritative file.
        preserveTemp();
        return entry;
    }
    private void preserveTemp() throws IOException {
        if (!present(temp())) return;
        if (!Files.isRegularFile(temp(), NOFOLLOW_LINKS)) throw new IOException("Invalid interrupted checkpoint type");
        Files.move(temp(), dir().resolve(owner + ".interrupted-" + UUID.randomUUID()), StandardCopyOption.ATOMIC_MOVE);
    }
    private static CompoundTag readTag(DataInputStream in) throws IOException {
        return NbtIo.read(in, NbtAccounter.create(64L * 1024 * 1024));
    }
    private static UUID readUuid(DataInputStream in) throws IOException { return new UUID(in.readLong(), in.readLong()); }
    private static void writeUuid(DataOutputStream out, UUID id) throws IOException {
        out.writeLong(id.getMostSignificantBits()); out.writeLong(id.getLeastSignificantBits());
    }
    void write(Entry entry) throws IOException {
        if (entry == null || entry.before == null || (entry.op == null) != (entry.after == null)
                || (entry.op != null && !entry.op.valid())) throw new IOException("Invalid Gambling checkpoint");
        directory(true);
        var body = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(body)) {
            out.writeInt(MAGIC); out.writeByte(VERSION); writeUuid(out, owner);
            out.writeBoolean(entry.op != null);
            NbtIo.write(entry.before, out);
            if (entry.op != null) {
                var op = entry.op;
                writeUuid(out, op.id); out.writeUTF(op.phase);
                out.writeLong(op.debit); out.writeLong(op.credit); out.writeLong(op.priorStake);
                NbtIo.write(entry.after, out);
            }
            if (body.size() > MAX_BYTES - 4) throw new IOException("Gambling checkpoint too large");
            CRC32 crc = new CRC32(); crc.update(body.toByteArray()); out.writeInt((int)crc.getValue());
        }
        try (var f = FileChannel.open(temp(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE, NOFOLLOW_LINKS)) {
            var b = ByteBuffer.wrap(body.toByteArray());
            while (b.hasRemaining()) f.write(b);
            f.force(true);
        }
        Files.move(temp(), file(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        if (!"\\".equals(File.separator)) {
            try (var f = FileChannel.open(dir(), StandardOpenOption.READ)) { f.force(true); }
        }
        // Java cannot directory-fsync on Windows. The protocol is process-crash safe;
        // arbitrary disk/power corruption and independently rolled back files fail closed.
    }

    static void validateMirror(CompoundTag mirror, Entry current) throws IOException {
        if (mirror.getLongOr(SEQUENCE, 0L) > current.before.getLongOr(SEQUENCE, 0L))
            throw new IOException("Gambling journal is older than its saved player mirror");
    }

    Recovery resolve(Entry entry, Wallet wallet, boolean newRequest) throws IOException {
        if (entry.op == null) return new Recovery(entry.before, Outcome.COMMITTED);
        var op = entry.op;
        ReceiptStatus receipt = wallet.status(op.id, op.phase);
        if (receipt == ReceiptStatus.UNAVAILABLE) return new Recovery(entry.before, Outcome.RETRY);
        // No stake, no terminal payout; also verify the exact stake amount via
        // the wallet's idempotent change operation, never create a missing stake.
        if (op.priorStake > 0) {
            if (wallet.status(op.id, "stake") != ReceiptStatus.APPLIED
                    || !wallet.change(op.id, "stake", op.priorStake, 0))
                return new Recovery(entry.before, Outcome.RETRY);
        }
        // If a server died before a new bet's debit, don't start it on login.
        if (receipt == ReceiptStatus.ABSENT && op.debit > 0 && !newRequest) {
            if(!wallet.abort(op.id))return new Recovery(entry.before,Outcome.RETRY);
            write(Entry.committed(entry.before));
            return new Recovery(entry.before, Outcome.ABORTED);
        }
        // Reissuing an APPLIED operation is also the exact-amount/owner check.
        if (!wallet.change(op.id, op.phase, op.debit, op.credit)) {
            if (op.debit > 0 && wallet.status(op.id, op.phase) == ReceiptStatus.ABSENT) {
                if(!wallet.abort(op.id))return new Recovery(entry.before,Outcome.RETRY);
                write(Entry.committed(entry.before));
                return new Recovery(entry.before, Outcome.ABORTED);
            }
            return new Recovery(entry.before, Outcome.RETRY);
        }
        write(Entry.committed(entry.after));
        return new Recovery(entry.after, Outcome.COMMITTED);
    }

    Recovery apply(CompoundTag before, CompoundTag after, Op op, Wallet wallet) throws IOException {
        var current = read(true);
        if (current == null || current.op != null || current.before.getLongOr(SEQUENCE, 0L) != before.getLongOr(SEQUENCE, 0L))
            throw new IOException("Gambling checkpoint changed before transaction");
        after.putLong(SEQUENCE, Math.addExact(before.getLongOr(SEQUENCE, 0L), 1L));
        // With no wallet operation this is a substantial, player-visible state
        // transition (e.g. revealed Lottery cell or next paid Slots spin).
        if (op == null) {
            write(Entry.committed(after));
            return new Recovery(after, Outcome.COMMITTED);
        }
        var intent = new Entry(before, after, op);
        write(intent);
        return resolve(intent, wallet, true);
    }

    /** Normal close is durable even if a stake receipt cannot presently be read.
     * Transform only unresolved Crash/Mines candidates, never a decided result. */
    void markClosed(boolean previouslyJournaled, UnaryOperator<CompoundTag> close) throws IOException {
        var entry = read(previouslyJournaled);
        if (entry == null) return;
        var before = close.apply(entry.before.copy());
        var after = entry.after == null ? null : close.apply(entry.after.copy());
        if (!before.equals(entry.before) || (after != null && !after.equals(entry.after)))
            write(new Entry(before, after, entry.op));
    }
}
