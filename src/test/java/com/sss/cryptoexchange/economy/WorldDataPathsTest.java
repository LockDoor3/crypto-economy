package com.sss.cryptoexchange.economy;

import com.sss.cryptoeconomy.WorldDataPaths;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtAccounter;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Tests only disposable saves: no server, user config, local world or network. */
public final class WorldDataPathsTest {
    private static final String OLD="projecte_crypto-";
    public static void main(String[] args) throws Exception {
        Path tmp=Files.createTempDirectory("crypto-world-layout-");
        try{
            Path fresh=Files.createDirectory(tmp.resolve("fresh"));
            Path freshDir=WorldDataPaths.prepare(fresh);
            check(freshDir.equals(fresh.resolve("crypto_economy")),"one canonical world directory");
            try(var x=Files.list(fresh)){check(x.toList().equals(List.of(freshDir)),"fresh top-level contents");}
            try(var x=Files.list(freshDir)){check(x.findAny().isEmpty(),"no placeholder wallet or market files");}
            check(WorldDataPaths.prepare(fresh).equals(freshDir),"fresh repeat");

            // Both historical layouts and one partially completed mixed layout.
            for(int layout=0;layout<3;layout++){
                Path world=Files.createDirectory(tmp.resolve("layout"+layout));
                Path target=Files.createDirectory(WorldDataPaths.directory(world));
                Path previous=layout==0?world:target;
                Path journal=previous.resolve(OLD+"usdt.journal");
                UUID a=UUID.randomUUID(),b=UUID.randomUUID(),receipt=UUID.randomUUID();
                try(var ledger=new UsdtLedger(journal)){
                    ledger.apply(UUID.randomUUID(),UsdtLedger.Operation.GIVE,a,null,new BigDecimal("100.23"));
                    ledger.apply(receipt,UsdtLedger.Operation.TRANSFER,a,b,new BigDecimal("37.12"));
                }
                byte[] original=Files.readAllBytes(journal);
                var suffixes=List.of("market-supply.json","last-spot.json","market-supply.json.tmp","last-spot.json.tmp",
                        "portfolio/"+a+".txt","portfolio/"+b+".tmp");
                for(String f:suffixes)write(previous.resolve(OLD+f),f);
                if(layout==2){
                    Files.move(journal,target.resolve(WorldDataPaths.JOURNAL));
                    Files.move(previous.resolve(OLD+"last-spot.json"),world.resolve(OLD+"last-spot.json"));
                }
                for(String f:List.of("crypto_economy-realty-job.dat","crypto_economy-realty-job.dat.plan",
                        "crypto_economy-realty-history/materials/job.rmat","crypto-economy-config-rollback/server/legacy.toml"))write(world.resolve(f),f);
                var vanilla=List.of("level.dat","playerdata/user.dat","data/another_mod.dat","serverconfig/crypto_economy-server.toml","another_mod/other.dat");
                for(String f:vanilla)write(world.resolve(f),f);
                write(target.resolve("reports/missing_usdt.json"),"existing report");
                Path oldUnlocks=world.resolve(layout==0?"data/crypto_economy_market_unlocks.dat":"data/minecraft/crypto_economy_market_unlocks.dat");
                Path oldReceipts=world.resolve("data/crypto_economy_shop_receipt_items.dat");
                write(oldUnlocks,"unlock proof");write(oldReceipts,"receipt history");
                Path oldClaims=world.resolve("data/project_mining_claims.dat");
                CompoundTag wrapper=new CompoundTag(),data=new CompoundTag(),owner=new CompoundTag();
                owner.putString("Paid_ETH","34.1200");owner.putString("ETH","57.93");data.put(a.toString(),owner);wrapper.put("data",data);
                NbtIo.writeCompressed(wrapper, oldClaims);byte[] claimsBytes=Files.readAllBytes(oldClaims);
                for(int pass=0;pass<2;pass++)check(WorldDataPaths.prepare(world).equals(target),"migration/repeated start");
                Path actualJournal=target.resolve(WorldDataPaths.JOURNAL);
                check(Arrays.equals(original,Files.readAllBytes(actualJournal)),"byte-exact real journal migration");
                try(var ledger=new UsdtLedger(actualJournal)){
                    check(ledger.balance(a).available().compareTo(new BigDecimal("63.11"))==0,"restored payer");
                    check(ledger.balance(b).available().compareTo(new BigDecimal("37.12"))==0,"restored recipient");
                    check(!ledger.apply(receipt,UsdtLedger.Operation.TRANSFER,a,b,new BigDecimal("37.12")),"receipt not replayed");
                }
                for(String f:suffixes)check(Files.readString(target.resolve("crypto_exchange-"+f)).equals(f),"preserved "+f);
                for(String f:vanilla)check(Files.readString(world.resolve(f)).equals(f),"unrelated data untouched "+f);
                for(String f:List.of("crypto_economy-realty-job.dat","crypto_economy-realty-job.dat.plan",
                        "crypto_economy-realty-history/materials/job.rmat","crypto-economy-config-rollback/server/legacy.toml"))
                    check(Files.readString(target.resolve(f)).equals(f)&&!Files.exists(world.resolve(f)),"unrenamed owned data "+f);
                Path newClaims=world.resolve("data/"+WorldDataPaths.MINING_CLAIMS_ID+".dat");
                check(!Files.exists(oldClaims)&&Arrays.equals(claimsBytes,Files.readAllBytes(newClaims)),"byte-exact claims migration");
                check(!Files.exists(oldUnlocks)&&Files.readString(world.resolve("data/crypto_economy/market_unlocks.dat")).equals("unlock proof"),"unlock migration");
                check(!Files.exists(oldReceipts)&&Files.readString(world.resolve("data/crypto_economy/shop_receipt_items.dat")).equals("receipt history"),"receipt migration");
                check(NbtIo.readCompressed(newClaims, NbtAccounter.unlimitedHeap()).equals(wrapper),"actual saved NBT checkpoints preserved");
                check(Files.readString(target.resolve("reports/missing_usdt.json")).equals("existing report"),"existing report kept");
                try(var paths=Files.walk(world)){
                    check(paths.noneMatch(p->p.getFileName().toString().startsWith(OLD)),"no old exchange names left");
                }
            }
            // Every pair of journal locations conflicts, even identical contents; no early moves.
            for(int left=0;left<2;left++)for(int right=left+1;right<3;right++){
                var world=Files.createDirectory(tmp.resolve("clash"+left+right));var d=WorldDataPaths.directory(world);
                var paths=List.of(world.resolve(OLD+"usdt.journal"),d.resolve(OLD+"usdt.journal"),d.resolve(WorldDataPaths.JOURNAL));
                write(paths.get(left),"same");write(paths.get(right),"same");reject(world);
                check(Files.readString(paths.get(left)).equals("same")&&Files.readString(paths.get(right)).equals("same"),"no overwrite");
            }
            var late=Files.createDirectory(tmp.resolve("late"));
            write(late.resolve(OLD+"usdt.journal"),"journal");
            write(late.resolve("data/project_mining_claims.dat"),"old");write(late.resolve("data/"+WorldDataPaths.MINING_CLAIMS_ID+".dat"),"new");
            reject(late);check(Files.readString(late.resolve(OLD+"usdt.journal")).equals("journal"),"late conflict preflight is nonmutating");
            var currentClaims=Files.createDirectory(tmp.resolve("currentClaims"));
            write(currentClaims.resolve("data/crypto_economy_mining_claims.dat"),"current legacy claims");
            WorldDataPaths.prepare(currentClaims);
            check(Files.readString(currentClaims.resolve("data/"+WorldDataPaths.MINING_CLAIMS_ID+".dat")).equals("current legacy claims"),"current claims migrated");
            var unlockConflict=Files.createDirectory(tmp.resolve("unlockConflict"));
            write(unlockConflict.resolve("data/crypto_economy_market_unlocks.dat"),"old");
            write(unlockConflict.resolve("data/crypto_economy/market_unlocks.dat"),"new");
            reject(unlockConflict);
            check(Files.readString(unlockConflict.resolve("data/crypto_economy_market_unlocks.dat")).equals("old"),"conflicting unlocks unchanged");
            var external=Files.createDirectory(tmp.resolve("external"));
            write(external.resolve("data/project_mining_claims.dat"),"belongs to standalone");
            try{WorldDataPaths.prepare(external,"project_mining"::equals);throw new AssertionError("ambiguous standalone claim");}catch(IOException expected){}
            check(Files.readString(external.resolve("data/project_mining_claims.dat")).equals("belongs to standalone"),"foreign claims preserved");
            var wrong=Files.createDirectory(tmp.resolve("wrong"));Files.createDirectory(wrong.resolve(OLD+"usdt.journal"));reject(wrong);
            var wrongDir=Files.createDirectory(tmp.resolve("wrongdir"));write(WorldDataPaths.directory(wrongDir),"not directory");reject(wrongDir);
            System.out.println("World layout: fresh, both legacy layouts, interrupted/resumed, byte-exact ledger and mining claims, ownership and collision tests passed.");
        }finally{
            try(var paths=Files.walk(tmp)){for(Path p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}
        }
    }
    private static void write(Path path,String value)throws IOException{Files.createDirectories(path.getParent());Files.writeString(path,value);}
    private static void reject(Path path)throws IOException{try{WorldDataPaths.prepare(path);throw new AssertionError("expected conflict");}catch(IOException expected){}}
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
}
