package com.sss.cryptoeconomy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

public final class MarketBlockAccessTest {
    public static void main(String[] args) throws Exception {
        var owner=UUID.randomUUID();
        var visitor=UUID.randomUUID();
        check(MarketBlockAccess.mayBreak(owner,owner),"owner");
        check(!MarketBlockAccess.mayBreak(owner,visitor),"another player's block");
        check(MarketBlockAccess.mayBreak(null,visitor),"recover an unowned block");
        check(!MarketBlockAccess.mayBreak(owner,null),"no player");
        var root=Path.of("src/main");
        var java=root.resolve("java/com/sss/cryptoeconomy");
        var block=Files.readString(java.resolve("MarketInterfaceBlock.java"));
        var entity=Files.readString(java.resolve("MarketInterfaceEntity.java"));
        var tags=Files.readString(root.resolve("resources/data/minecraft/tags/block/mineable/pickaxe.json"));
        var mod=Files.readString(java.resolve("CryptoEconomy.java"));
        check(block.contains("market.isOwner(user)")&&block.contains("market.hasPendingTrade()||!market.canBreak(player)"),"owner checks");
        check(block.contains("sendSystemMessage(ownerLine(market,player),true)"),"show owner before mining");
        check(entity.contains("putString(\"OwnerName\"")&&entity.contains("getStringOr(\"OwnerName\", \"\")"),"store owner's name");
        check(tags.contains("crypto_economy:market_interface")&&tags.contains("crypto_economy:advanced_market_interface")
                &&mod.contains("new MarketInterfaceBlock(1.5f,")&&!block.contains("requiresCorrectToolForDrops"),"pickaxe speed and hand drops");
        System.out.println("Market block owner, mining controls and resource checks passed");
    }
    private static void check(boolean value,String what){
        if(!value)throw new AssertionError(what);
    }
}
