package com.sss.cryptoexchange.economy;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/** Standalone cross-process black-box check for the wallet boundary; never opens a Minecraft save.
 * The external inventory is represented by a marker. Its own persistence is NOT a wallet guarantee.
 */
public final class MeMarketCrashRecoveryTest {
    private static final UUID OWNER = UUID.fromString("5b900000-0000-4000-8000-000000000001");
    private static final UUID OTHER = UUID.fromString("5b900000-0000-4000-8000-000000000002");
    private static final MeMarketWallet.Price UNIT = new MeMarketWallet.Price(BigInteger.valueOf(100), 1);
    private static final List<String> CASES = List.of("before", "after", "completed", "interleaved", "cancelled");
    private static final String CHILD_GATE = "CRYPTO_ECONOMY_TEST_CHILD";
    private static int checks;

    public static void main(String[] args) throws Exception {
        if (args.length == 3 && "--unclosed-ledgers".equals(args[0])) {
            // The abrupt stop belongs ONLY to this process, launched with a one-use token by the test.
            if (!args[2].equals(System.getenv(CHILD_GATE))) throw new IllegalStateException("Not a fixture child");
            writeInChild(Path.of(args[1]));
            return;
        }
        if (args.length != 0) throw new IllegalArgumentException("Unexpected arguments");
        Path root = Files.createTempDirectory("ce-me-restart-");
        try {
            String token = UUID.randomUUID().toString();
            String javaBinary = Path.of(System.getProperty("java.home"),"bin",
                    System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java").toString();
            String cp = Arrays.stream(System.getProperty("java.class.path").split(java.util.regex.Pattern.quote(java.io.File.pathSeparator),-1))
                    .map(p -> Path.of(p).toAbsolutePath().normalize().toString())
                    .collect(java.util.stream.Collectors.joining(java.io.File.pathSeparator));
            var pb = new ProcessBuilder(javaBinary, "-Xmx192m", "-XX:ActiveProcessorCount=2", "-cp",
                    cp, MeMarketCrashRecoveryTest.class.getName(),
                    "--unclosed-ledgers", root.toString(), token).directory(root.toFile())
                    .redirectErrorStream(true).redirectOutput(root.resolve("child.log").toFile());
            pb.environment().put(CHILD_GATE, token);
            Process child = pb.start();
            try {
                check(child.waitFor(50, TimeUnit.SECONDS), "fixture child timed out");
                String childLog = Files.readString(root.resolve("child.log"));
                check(child.exitValue() == 29 && childLog.contains("ME wallet crash child PASS"), "fixture child failed: " + childLog);
                System.out.print(childLog);
            } finally {
                if (child.isAlive()) { child.destroyForcibly(); child.waitFor(10, TimeUnit.SECONDS); }
            }

            for (String name : List.of("before", "after")) {
                Path file = root.resolve(name + ".wal");
                boolean delivered = Files.exists(root.resolve(name + ".destination"));
                check(delivered == name.equals("after"), "test-side recipient marker");
                try (var ledger = new UsdtLedger(file)) {
                    expect(ledger, 1000, 600, 0, 1);
                    var held = ledger.meRecovery().getFirst();
                    check(held.owner().equals(OWNER) && held.cents().intValueExact() == 400
                            && held.details().startsWith("4|"), "recovered hold identity and amount");
                    long size = Files.size(file);
                    check(ledger.meRecover(held.hold(), delivered), "manual decision");
                    check(Files.size(file) > size, "operator resolution was recorded, not silently erased");
                    check(!ledger.meRecover(held.hold(), delivered) && !ledger.meRecover(held.hold(), !delivered),
                            "repeat and opposite commands cannot settle twice");
                }
                try (var ledger = new UsdtLedger(file)) {
                    int paid = delivered ? 600 : 1000;
                    expect(ledger, paid, paid, delivered ? 1 : 0, 0);
                }
            }
            try (var ledger = new UsdtLedger(root.resolve("completed.wal"))) { expect(ledger, 600, 600, 1, 0); }
            try (var ledger = new UsdtLedger(root.resolve("interleaved.wal"))) {
                expect(ledger, 1000, 1000, 0, 0);
                check(ledger.meBudget(OTHER).cents().equals(BigInteger.valueOf(700)), "unrelated credit survived");
            }
            try (var ledger = new UsdtLedger(root.resolve("cancelled.wal"))) { expect(ledger, 1000, 1000, 0, 0); }

            Path capture = root.resolve("completed.wal");
            byte[] raw = Files.readAllBytes(capture);
            Path torn = root.resolve("torn.wal");
            Files.write(torn, Arrays.copyOf(raw,raw.length-1), StandardOpenOption.CREATE_NEW);
            try (var ledger = new UsdtLedger(torn)) { expect(ledger, 1000, 600, 0, 1); }
            Path corrupt = root.resolve("corrupt.wal");
            raw[raw.length-1] ^= 1;
            Files.write(corrupt, raw, StandardOpenOption.CREATE_NEW);
            boolean rejected = false;
            try (var unused = new UsdtLedger(corrupt)) { /* constructor must reject a complete damaged record */ }
            catch (IOException expected) { rejected = true; }
            check(rejected && Arrays.equals(raw, Files.readAllBytes(corrupt)), "corrupt full frame rejected, retained");
            System.out.println("ME wallet crash/recovery PASS: " + checks + " parent assertions");
        } finally {
            // The path is freshly created by this invocation, and Files.walk doesn't follow symlinks.
            List<Path> created;
            try (Stream<Path> paths = Files.walk(root)) { created = paths.sorted(java.util.Comparator.reverseOrder()).toList(); }
            for (Path path : created) if (path.startsWith(root)) Files.deleteIfExists(path);
        }
    }

    private static void writeInChild(Path root) throws Exception {
        // Keep ledgers live until process exit, preventing a GC close from changing the boundary.
        var open = new ArrayList<UsdtLedger>();
        for (String name : CASES) {
            var ledger = new UsdtLedger(root.resolve(name + ".wal"));
            open.add(ledger);
            ledger.apply(UUID.randomUUID(), UsdtLedger.Operation.GIVE, OWNER, null, BigDecimal.TEN);
            long before = Files.size(root.resolve(name + ".wal"));
            var held = ledger.meReserve(OWNER, UNIT, 4, "minecraft:stone sample-world");
            check(held != null && !ledger.meRecover(held.id(), false), "live hold not administrable");
            if (name.equals("after"))
                Files.writeString(root.resolve("after.destination"), "received=4", StandardOpenOption.CREATE_NEW);
            if (name.equals("completed")) check(ledger.meFinish(held, true), "captured");
            if (name.equals("interleaved")) {
                ledger.apply(UUID.randomUUID(), UsdtLedger.Operation.GIVE, OTHER, null, BigDecimal.valueOf(7));
                check(ledger.meFinish(held, false), "intervening commit preserved");
            }
            if (name.equals("cancelled")) {
                check(ledger.meFinish(held, false), "normal abort");
                check(Files.size(root.resolve(name + ".wal")) == before, "proven live cancelled tail removed");
                check(!ledger.meFinish(held, true), "aborted receipt cannot become paid");
                check(ledger.meBudget(OWNER).cents().equals(BigInteger.valueOf(1000)), "live abort released once");
            }
        }
        java.lang.ref.Reference.reachabilityFence(open);
        System.out.println("ME wallet crash child PASS: " + checks + " assertions");
        System.out.flush();
        Runtime.getRuntime().halt(29);
    }

    private static void expect(UsdtLedger ledger,int gross,int free,long purchases,int disputed) {
        check(ledger.balance(OWNER).available().movePointRight(2).intValueExact() == gross, "gross balance");
        check(ledger.meBudget(OWNER).cents().intValueExact() == free, "spendable cents");
        check(ledger.history(OWNER,0,20).stream()
                .filter(row -> row.operation() == UsdtLedger.Operation.SHOP_PURCHASE).count() == purchases, "purchase count");
        check(ledger.meRecovery().size() == disputed, "disputed holds");
    }
    private static void check(boolean ok,String message) {
        if (!ok) throw new AssertionError(message);
        checks++;
    }
}
