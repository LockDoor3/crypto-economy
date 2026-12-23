package com.sss.cryptoeconomy;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.*;
import java.util.UUID;

/** Exercises production file IO and state transitions with process restarts (fresh store objects).
 * No player worlds, ledger commands or game client are used. */
public final class ShopRecoveryJournalTest {
    static final UUID PLAYER=new UUID(1,1), A=new UUID(1,2), B=new UUID(1,3), C=new UUID(1,4);
    static final BigInteger CENTS=BigInteger.valueOf(17);
    static final String ITEM="minecraft:stone";
    static void ok(boolean b){if(!b)throw new AssertionError();}
    static ShopRecoveryJournal j(Path p){return new ShopRecoveryJournal(p,PLAYER);}
    static boolean begin(ShopRecoveryJournal s,UUID marker,UUID id)throws Exception{
        return s.begin(marker,id,ShopRecoveryJournal.Kind.SALE,CENTS,ITEM,4);
    }
    static void io(Throwing f)throws Exception{try{f.run();throw new AssertionError("IO failure expected");}catch(IOException expected){}}
    @FunctionalInterface interface Throwing{void run()throws Exception;}
    public static void main(String[] args)throws Exception{
        Path p=Files.createTempDirectory("ce-shop-checkpoint-test-");
        try{
            var s=j(p);
            ok(ShopRecoveryJournal.ready(s.read(),null));
            ok(!ShopRecoveryJournal.ready(s.read(),A));
            ok(begin(s,null,A));
            ok(!begin(j(p),null,B)); // a restart cannot replace an outstanding intent
            ok(!j(p).canSeal(B,A)); ok(!j(p).markSealed(B));
            ok(!j(p).finish(A,A)); // a player marker alone does not prove custody was verified
            ok(j(p).canSeal(null,A));ok(j(p).markSealed(A));
            ok(!j(p).matches(null,A,ShopRecoveryJournal.Phase.SEALED)); // stale integrated host
            ok(!j(p).matches(A,B,ShopRecoveryJournal.Phase.SEALED));
            ok(!j(p).finish(null,A)); ok(j(p).finish(A,A));ok(!j(p).finish(A,A));
            ok(ShopRecoveryJournal.ready(j(p).read(),A));
            ok(!ShopRecoveryJournal.ready(j(p).read(),null)); // committed witness remains
            ok(!begin(j(p),null,B));ok(!begin(j(p),A,A));
            ok(begin(j(p),A,B)); ok(!j(p).abortUntouched(B,B));ok(j(p).abortUntouched(A,B));
            ok(ShopRecoveryJournal.ready(j(p).read(),A)); ok(!begin(j(p),A,B));ok(begin(j(p),A,C));
            Path file=p.resolve("shop-recovery").resolve(PLAYER+".bin");
            byte[] good=Files.readAllBytes(file);
            var expected=j(p).read();ok(expected.owner().equals(PLAYER)&&expected.cents().equals(CENTS)&&expected.count()==4);
            var other=new ShopRecoveryJournal(p,B);
            Path alt=file.resolveSibling(B+".bin"); Files.write(alt,good);
            io(()->other.read()); // changed filename cannot transfer ownership
            Files.write(file,new byte[]{1,2,3});
            io(()->j(p).read());io(()->begin(j(p),null,B)); // damaged intent never becomes an empty account
            Files.write(file,good);Path tmp=file.resolveSibling(PLAYER+".new");Files.write(tmp,new byte[]{0});
            io(()->j(p).read());Files.delete(tmp);
            good[good.length-1]^=1;Files.write(file,good);io(()->j(p).read());
            System.out.println("ShopRecoveryJournalTest passed (durable phases, actor, stale host, corruption, interruption)");
        }finally{
            // Only local fixtures created in this test, never a project save.
            Path d=p.resolve("shop-recovery");
            if(Files.isDirectory(d))try(var ls=Files.list(d)){for(Path f:ls.toList())Files.deleteIfExists(f);}
            Files.deleteIfExists(d);Files.deleteIfExists(p);
        }
    }
}
