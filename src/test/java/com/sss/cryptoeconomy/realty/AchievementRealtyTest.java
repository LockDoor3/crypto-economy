package com.sss.cryptoeconomy.realty;

import java.io.DataInputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;

public final class AchievementRealtyTest {
    private static int checks;
    private static void ok(boolean b, String why) { if (!b) throw new AssertionError(why); checks++; }
    private static void totals(RealtyOrderHistory history, long count, long cents, String why) {
        var actual = history.achievementTotals();
        ok(actual.completed() == count && actual.spent().equals(BigInteger.valueOf(cents)), why + ": " + actual);
    }
    private static RealtyBuild.Order row(String name, String status, int placed, int blocks, long spent, long refund) {
        return new RealtyBuild.Order(UUID.randomUUID(), name, status, placed, blocks, spent+refund, spent, refund,
                2,-1,0,0,-1,-1,0,0);
    }
    private static CompoundTag read(Path path) throws IOException {
        try (var in = new DataInputStream(new GZIPInputStream(Files.newInputStream(path)))) {
            return NbtIo.read(in, new NbtAccounter(2L * 1024 * 1024));
        }
    }
    private static void invalid(Checked action, String why) throws Exception {
        try { action.run(); } catch(IOException expected) { checks++; return; }
        throw new AssertionError(why);
    }
    private interface Checked { void run() throws Exception; }
    private static void checkHistory(Path dir) throws Exception {
        var owner=UUID.randomUUID(); var other=UUID.randomUUID();
        var history=RealtyOrderHistory.open(dir, owner);
        var full=row("ho-oh-pokemon-statue-2","completed",103561,103561,1_553_528_579L,0);
        var partial=row("Converted Schematic","completed_partial",45365,45652,668_453_546L,4_260_159L);
        var skipped=row("Already satisfied","completed_partial",0,6,0,1_000);
        var cancelled=row("Stopped","cancelled",1,2,900,100);
        history.record(full); history.record(partial); history.record(partial);
        history.record(skipped); history.record(cancelled);
        totals(history,2,2_221_982_125L,"net spent adds both actual payments, excludes refunds/cancel/full skip/retry");
        totals(RealtyOrderHistory.open(dir,other),0,0,"per-owner totals");
        invalid(()->RealtyOrderHistory.open(dir,owner).record(row("Active","running",2,3,200,100)), "open order accepted");
        invalid(()->RealtyOrderHistory.open(dir,owner).record(row("Failed","failed",1,2,100,100)), "failed order accepted");

        // Simulate the player's old save: the full receipt has been removed from the bounded list,
        // but the legacy full-only lifetime total survived. The partial receipt is still present.
        ok(history.remove(full.id()),"delete visible full");
        Path file=dir.resolve(owner+".dat"); var old=read(file);
        old.remove("achievementPolicy");
        old.putLong("achievementCompleted",1); old.putString("achievementSpent","1553528579");
        NbtIo.writeCompressed(old,file.toFile()); var oldBytes=Files.readAllBytes(file);
        totals(RealtyOrderHistory.open(dir,owner),2,2_221_982_125L,"old lifetime full plus visible partial");
        history=RealtyOrderHistory.open(dir,owner); history.record(partial);
        totals(history,2,2_221_982_125L,"reopen and replay cannot add partial twice");
        ok(Arrays.equals(oldBytes,Files.readAllBytes(file)),"migration/replay read-only until next commit");
        ok(history.remove(partial.id()),"delete only remaining payable receipt");
        ok(read(file).getInt("achievementPolicy")==2,"policy and totals persisted in one file");
        totals(RealtyOrderHistory.open(dir,owner),2,2_221_982_125L,"marked reopen after deletion");
        totals(RealtyOrderHistory.open(dir,owner),2,2_221_982_125L,"marked reopen twice");

        // Exercise real bounded-list pruning and another net-positive receipt after migration.
        var next=row("Second partial","completed_partial",2,3,37,11);
        history.record(next);
        for (int i=0;i<200;i++) history.record(row("Excluded "+i,"cancelled",0,1,0,100));
        ok(history.recent().size()==200 && history.find(next.id())==null,"old receipt evicted");
        totals(RealtyOrderHistory.open(dir,owner),3,2_221_982_162L,"lifetime sum survives 200-row cap and restart");

        // Older files with no counters should reconstruct from the visible list, not from a guessed baseline.
        var before=RealtyOrderHistory.open(dir,other);
        before.record(full);before.record(partial);before.record(cancelled);before.record(skipped);
        var otherFile=dir.resolve(other+".dat");var bare=read(otherFile);
        bare.remove("achievementPolicy");bare.remove("achievementSpent");bare.remove("achievementCompleted");
        NbtIo.writeCompressed(bare,otherFile.toFile());
        totals(RealtyOrderHistory.open(dir,other),2,2_221_982_125L,"pre-counter save rebuild");
        bare.putLong("achievementCompleted",0);bare.putString("achievementSpent","0");NbtIo.writeCompressed(bare,otherFile.toFile());
        invalid(()->RealtyOrderHistory.open(dir,other),"undercounted legacy full totals accepted");
        bare.putInt("achievementPolicy",3);NbtIo.writeCompressed(bare,otherFile.toFile());
        invalid(()->RealtyOrderHistory.open(dir,other),"unknown future achievement policy accepted");
    }

    // Optional real receipt from disk, never opened for writing. All mutations exercise a private copy.
    private static void checkCopy(Path original, Path dir) throws Exception {
        var base=original.getFileName().toString();
        var owner=UUID.fromString(base.substring(0,base.length()-4));
        var target=dir.resolve(base); Files.copy(original,target);
        var history=RealtyOrderHistory.open(dir,owner);
        var partial=history.recent().stream().filter(o->"completed_partial".equals(o.status())
                        &&o.placed()==45365&&o.spent()==668_453_546L&&o.refund()==4_260_159L)
                .findFirst().orElseThrow();
        totals(history,2,2_221_982_125L,"actual player data");
        history=RealtyOrderHistory.open(dir,owner); history.record(partial);
        totals(history,2,2_221_982_125L,"actual reopen + replay");
        ok(history.remove(partial.id()),"remove actual receipt from test copy only");
        totals(RealtyOrderHistory.open(dir,owner),2,2_221_982_125L,"actual reopen after row removal");
    }
    public static void main(String[] args) throws Exception {
        long[] rate={200,500,2500,6500,14000},normal={500,1500,3500,7500,15000};
        for(var mode:RealtySpeed.values()){
            ok(mode.cents(true)==rate[mode.ordinal()]&&mode.cents()==normal[mode.ordinal()],"exact rate");
            ok(mode.matchesFrozenRate(mode.cents(true)),"accepted stored perk rate");
        }
        var dir=Files.createTempDirectory("achievement-realty-");
        try {
            checkHistory(dir);
            if(args.length==1) checkCopy(Path.of(args[0]),dir);
        } finally {
            try(var files=Files.list(dir)){for(var file:files.toList())Files.delete(file);}
            Files.delete(dir);
        }
        System.out.println("AchievementRealtyTest PASS: "+checks+" checks; tariffs, net receipts, legacy migration, retention"
                +(args.length==1?", real-world copy = 2 builds / 22,219,821.25 USDT":""));
    }
}

