package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.achievement.AchievementRules;
import java.math.BigInteger;
import java.util.UUID;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.nbt.CompoundTag;

public final class AchievementStateWireTest {
    private static void ok(boolean b,String why){if(!b)throw new AssertionError(why);}
    public static void main(String[] args)throws Exception{
        var storeType=Class.forName("com.sss.cryptoeconomy.AchievementProgress$Store");
        var ctor=storeType.getDeclaredConstructor();ctor.setAccessible(true);
        var grant=storeType.getDeclaredMethod("grant",UUID.class,AchievementRules.Category.class,AchievementRules.Tier.class);grant.setAccessible(true);
        var mask=storeType.getDeclaredMethod("mask",UUID.class);mask.setAccessible(true);
        var save=storeType.getDeclaredMethod("save",CompoundTag.class);save.setAccessible(true);
        var reload=storeType.getDeclaredConstructor(CompoundTag.class);reload.setAccessible(true);
        var a=UUID.randomUUID();var b=UUID.randomUUID();var store=ctor.newInstance();
        ok((boolean)grant.invoke(store,a,AchievementRules.Category.EXCHANGE,AchievementRules.Tier.NETHERITE),"first grant");
        ok(!(boolean)grant.invoke(store,a,AchievementRules.Category.EXCHANGE,AchievementRules.Tier.NETHERITE),"idempotent grant");
        ok((int)mask.invoke(store,b)==0,"other player not unlocked");
        var restored=reload.newInstance(save.invoke(store,new CompoundTag()));
        ok((int)mask.invoke(restored,a)==(31<<20)&&(int)mask.invoke(restored,b)==0,"saved bits and ownership");
        var legacy=new CompoundTag();legacy.putInt(a.toString(),(1<<20)|(1<<24));legacy.putInt(b.toString(),31);
        var migrated=reload.newInstance(legacy);
        ok((int)mask.invoke(migrated,a)==(1<<20),"old out-of-order tier repaired");
        ok((int)mask.invoke(migrated,b)==31,"legitimate complete category preserved");
        ok(((net.minecraft.world.level.saveddata.SavedData)migrated).isDirty(),"migration is persisted");
        // A Forge SimpleChannel requires the real event-bus transformer. Its codec roundtrip is
        // exercised inside NativeAchievementTreeGameTest, never faked in a plain javac runtime.
        System.out.println("AchievementStateWireTest passed: two UUIDs, replay, migration and save/reload; codec checked by native Forge fixture");
    }
}
