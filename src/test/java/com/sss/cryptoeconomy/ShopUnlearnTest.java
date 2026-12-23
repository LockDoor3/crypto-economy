package com.sss.cryptoeconomy;

import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

public final class ShopUnlearnTest {
    public static void main(String[] args) {
        final String key=CryptoEconomy.ID+"_studied_items";
        final String canonical=CryptoEconomy.ID+":server_mining_rig", legacy="project_mining:server_mining_rig";
        var first=new CompoundTag();var other=new CompoundTag();
        var profile=new CompoundTag();profile.putInt("other_data",42);
        var learned=new CompoundTag();learned.putBoolean(canonical,true);learned.putBoolean(legacy,true);
        learned.putBoolean("minecraft:stone",true);learned.putBoolean("example:old_item",true);
        profile.put(key,learned);first.put(Player.PERSISTED_NBT_TAG,profile);
        ShopResearch.grantIds(other,List.of(canonical));
        var index=new CompoundTag();
        check(ShopResearch.updateMarketMirror(index,"first",learned),"initial offline mirror");
        check(ShopResearch.updateMarketMirror(index,"other",other.getCompound(Player.PERSISTED_NBT_TAG).getCompound(key)),
                "independent second owner's offline mirror");
        check(ShopResearch.revokeIds(first,canonical)==1&&ShopResearch.revokeIds(first,canonical)==0,
                "canonical and legacy aliases count once and removal is idempotent");
        var unlocks=first.getCompound(Player.PERSISTED_NBT_TAG).getCompound(key);
        check(!unlocks.contains(canonical)&&!unlocks.contains(legacy)&&unlocks.getBoolean("minecraft:stone"),"only selected item removed");
        check(ShopResearch.updateMarketMirror(index,"first",unlocks)&&!index.getCompound("first").contains(legacy),"revocation reaches offline mirror");
        check(ShopResearch.missingMaterialIds(first,List.of(ResourceLocation.parse(canonical))).count()==1,"construction reads the revocation");
        check(ShopResearch.revokeIds(first,null)==2&&ShopResearch.revokeIds(first,null)==0,"wildcard clears current and old catalogue records");
        check(first.getCompound(Player.PERSISTED_NBT_TAG).getInt("other_data")==42
                &&other.getCompound(Player.PERSISTED_NBT_TAG).getCompound(key).getBoolean(canonical),"unrelated data and players stay intact");
        check(ShopResearch.updateMarketMirror(index,"first",new CompoundTag())&&!index.contains("first")
                &&index.getCompound("other").getBoolean(canonical),"wildcard clears only this offline owner's mirror");
        check(ShopResearch.grantIds(first,List.of(canonical))==1,"item can be learned again");
        System.out.println("Shop unlearn: individual, wildcard, aliases, independent owners and offline mirror passed.");
    }
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
