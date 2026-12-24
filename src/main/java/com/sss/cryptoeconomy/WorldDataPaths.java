package com.sss.cryptoeconomy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Only mod-owned world files. Minecraft-managed SavedData stays in data/ with its canonical key. */
public final class WorldDataPaths {
    private static final String DIRECTORY="crypto_economy";
    public static final String JOURNAL="crypto_exchange-usdt.journal";
    public static final String MARKET_SUPPLY="crypto_exchange-market-supply.json";
    public static final String LAST_SPOT="crypto_exchange-last-spot.json";
    public static final String PORTFOLIO="crypto_exchange-portfolio";
    public static final String MINING_CLAIMS_ID="crypto_economy/mining_claims";
    private static final String LEGACY_MINING_CLAIMS="crypto_economy_mining_claims.dat";
    private record Entry(String oldName,String name,boolean directory){}
    private record Move(Path source,Path target){}
    private static final List<Entry> ENTRIES=List.of(
            new Entry("projecte_crypto-usdt.journal",JOURNAL,false),
            new Entry("projecte_crypto-market-supply.json",MARKET_SUPPLY,false),
            new Entry("projecte_crypto-last-spot.json",LAST_SPOT,false),
            new Entry("projecte_crypto-portfolio",PORTFOLIO,true),
            new Entry("projecte_crypto-market-supply.json.tmp",MARKET_SUPPLY+".tmp",false),
            new Entry("projecte_crypto-last-spot.json.tmp",LAST_SPOT+".tmp",false),
            new Entry("crypto_economy-realty-job.dat","crypto_economy-realty-job.dat",false),
            new Entry("crypto_economy-realty-job.dat.plan","crypto_economy-realty-job.dat.plan",false),
            new Entry("crypto_economy-realty-history","crypto_economy-realty-history",true),
            new Entry("crypto-economy-config-rollback","crypto-economy-config-rollback",true));
    private WorldDataPaths(){}

    public static Path directory(Path worldRoot){return worldRoot.resolve(DIRECTORY);}
    public static Path prepare(Path root) throws IOException{return prepare(root,id->false);}

    /** Called under Minecraft's world lock before any of the stores or their caches are opened.
     * First validate the complete move set. If interrupted after a rename, the next start
     * recognises that destination and continues; never choose between independent copies. */
    public static Path prepare(Path root,Predicate<String> separatelyLoaded) throws IOException{
        Path dir=directory(root);
        if(!Files.isDirectory(root))throw new IOException("Missing world directory: "+root);
        if(present(dir))validate(dir,true);
        var moves=new ArrayList<Move>();
        for(var e:ENTRIES){
            Path target=dir.resolve(e.name());
            Path oldRoot=root.resolve(e.oldName());
            boolean renamed=!e.name().equals(e.oldName());
            if(renamed&&separatelyLoaded.test("projecte_crypto")&&present(oldRoot))
                throw new IOException("Cannot determine ownership of legacy exchange file with standalone mod loaded: "+oldRoot);
            plan(target,e.directory(),renamed?List.of(oldRoot,dir.resolve(e.oldName())):List.of(oldRoot),moves);
        }
        // 26.3 stores global SavedData as data/<namespace>/<path>.dat. Vanilla's own file fix
        // only migrates named vanilla keys; validate all our old aliases before moving any file.
        Path data=root.resolve("data");
        Path namespaced=data.resolve(DIRECTORY);
        if(present(data)){
            validate(data,true);
            if(present(namespaced))validate(namespaced,true);
            Path minecraft=data.resolve("minecraft");
            if(present(minecraft))validate(minecraft,true);
            Path old=data.resolve("project_mining_claims.dat");
            Path olderNamespaced=minecraft.resolve("project_mining_claims.dat");
            if(separatelyLoaded.test("project_mining")&&(present(old)||present(olderNamespaced)))
                throw new IOException("Cannot determine ownership of mining claims with standalone mod loaded: "+old);
            plan(data.resolve(MINING_CLAIMS_ID+".dat"),false,List.of(old,data.resolve(LEGACY_MINING_CLAIMS),
                    olderNamespaced,minecraft.resolve(LEGACY_MINING_CLAIMS)),moves);
            plan(namespaced.resolve("market_unlocks.dat"),false,List.of(data.resolve("crypto_economy_market_unlocks.dat"),
                    minecraft.resolve("crypto_economy_market_unlocks.dat")),moves);
            plan(namespaced.resolve("shop_receipt_items.dat"),false,List.of(data.resolve("crypto_economy_shop_receipt_items.dat"),
                    minecraft.resolve("crypto_economy_shop_receipt_items.dat")),moves);
        }
        if(!present(dir))Files.createDirectory(dir);
        if(moves.stream().anyMatch(move->namespaced.equals(move.target().getParent()))&&!present(namespaced))
            Files.createDirectory(namespaced);
        for(var move:moves){
            if(present(move.target()))throw new IOException("Migration target already exists: "+move.target());
            // All participants honour the server world lock. No copy/delete fallback.
            Files.move(move.source(),move.target(),StandardCopyOption.ATOMIC_MOVE);
        }
        return dir;
    }
    private static void plan(Path target,boolean directory,List<Path> aliases,List<Move> moves) throws IOException{
        Path found=null;
        if(present(target)){validate(target,directory);found=target;}
        for(Path alias:aliases){
            if(!present(alias))continue;
            validate(alias,directory);
            if(found!=null)throw new IOException("Conflicting Crypto Economy world data: "+found+" and "+alias);
            found=alias;
        }
        if(found!=null&&!found.equals(target))moves.add(new Move(found,target));
    }
    private static boolean present(Path path) throws IOException{
        if(Files.exists(path, LinkOption.NOFOLLOW_LINKS))return true;
        if(Files.notExists(path,LinkOption.NOFOLLOW_LINKS))return false;
        throw new IOException("Cannot determine Crypto Economy file state: "+path);
    }
    private static void validate(Path path,boolean directory) throws IOException{
        if(!(directory?Files.isDirectory(path,LinkOption.NOFOLLOW_LINKS):Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)))
            throw new IOException("Unexpected Crypto Economy file type: "+path);
    }
}
