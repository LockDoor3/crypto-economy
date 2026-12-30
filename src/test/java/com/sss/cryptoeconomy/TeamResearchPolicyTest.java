package com.sss.cryptoeconomy;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

/** Dynamic borrowed access is never personal progress and includes only proved owner records. */
public final class TeamResearchPolicyTest {
    private static int assertions;
    private static void check(boolean value,String description){
        if(!value)throw new AssertionError(description);
        assertions++;
    }
    public static void main(String[] args){
        var alice=UUID.randomUUID();
        var bob=UUID.randomUUID();
        var other=UUID.randomUUID();
        var verified=new CompoundTag();
        var a=new CompoundTag();a.putBoolean("minecraft:stone",true);
        var b=new CompoundTag();b.putBoolean("project_mining:rtx_2060_ti",true);b.putBoolean("minecraft:stone",true);b.putBoolean("minecraft:diamond",false);
        var c=new CompoundTag();c.putBoolean("minecraft:dirt",true);
        verified.put(alice.toString(),a);verified.put(bob.toString(),b);verified.put(other.toString(),c);
        var before=verified.copy();
        check(ShopResearch.borrowedIds(verified,alice,List.of(alice,bob)).equals(Set.of("crypto_economy:rtx_2060_super","minecraft:stone")),"shared verified canonical union only");
        check(ShopResearch.borrowedIds(verified,bob,List.of(alice,bob)).equals(Set.of("minecraft:stone")),"other member not self");
        check(ShopResearch.borrowedIds(verified,alice,List.of(alice)).isEmpty(),"toggle off or departure");
        check(ShopResearch.borrowedIds(verified,other,List.of(other)).isEmpty(),"unrelated member cannot borrow");
        check(ShopResearch.borrowedIds(verified,alice,List.of(alice,UUID.randomUUID())).isEmpty(),"unverified peer cannot donate");
        check(verified.equals(before),"lookup did not change verified records");
        var personal=new CompoundTag();
        ShopResearch.grantIds(personal,List.of("minecraft:stone"));
        check(!personal.getCompound(Player.PERSISTED_NBT_TAG).getCompound(CryptoEconomy.ID+"_studied_items").contains("crypto_economy:rtx_2060_super"),"borrowed progress is not permanently copied");
        b.remove("project_mining:rtx_2060_ti");
        check(ShopResearch.borrowedIds(verified,alice,List.of(alice,bob)).equals(Set.of("minecraft:stone")),"revoke or departing peer removes only corresponding shared entitlement");
        var own=ShopResearch.missingMaterialIds(personal,List.of(new net.minecraft.resources.ResourceLocation("minecraft:stone"),new net.minecraft.resources.ResourceLocation("crypto_economy:rtx_2060_super")));
        check(own.count()==1,"personal study and achievements not modified by borrowed items");
        var mask=new java.util.BitSet();
        check(LaptopMenu.applyResearchMask(mask,0,4,0b0001)&&mask.cardinality()==1,"initial learned bit");
        check(LaptopMenu.applyResearchMask(mask,0,4,0b0010)&&mask.cardinality()==1&&!mask.get(0)&&mask.get(1),"equal-count replacement still invalidates studied filter");
        check(!LaptopMenu.applyResearchMask(mask,0,4,0b0010),"identical mask does not invalidate");
        check(LaptopMenu.applyResearchMask(mask,0,4,0)&&mask.isEmpty(),"revocation clears learned state");
        var raw=new CompoundTag();raw.putBoolean("project_mining:rtx_2060_ti",true);raw.putBoolean("minecraft:stone",true);
        var eligible=ShopResearch.withoutPending(raw,Set.of("crypto_economy:rtx_2060_super"));
        check(!eligible.contains("project_mining:rtx_2060_ti")&&eligible.getBoolean("minecraft:stone"),"pending canonical alias withheld");
        check(raw.getBoolean("project_mining:rtx_2060_ti"),"raw native proof remains untouched");
        System.out.println("Team research policy: "+assertions+" checks passed.");
    }
}
