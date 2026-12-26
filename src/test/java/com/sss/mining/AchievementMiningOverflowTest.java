package com.sss.mining;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.sss.cryptoeconomy.UnifiedConfig;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.registries.*;

/** Exercises the installed-card save format, owner identity and native inventory stack conservation. */
public final class AchievementMiningOverflowTest {
    private static void check(boolean value,String what){if(!value)throw new AssertionError(what);}
    public static void main(String[] args)throws Exception{
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.Map.of());
        SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var items=(MappedRegistry<Item>)BuiltInRegistries.ITEM;
        items.unfreeze();
        var gpu=new Gpu(5);var cassette=new Gpu(5,3,true);
        Registry.register(items,Mining.id("cmp_170hx"),gpu);Registry.register(items,Mining.id("gpu_module_170hx"),cassette);
        var speed=new UpgradeCard(6);Registry.register(items,Mining.id("upgrade_speed"),speed);
        Rules.contribute();var config=UnifiedConfig.serverBuilder().build();var memory=CommentedConfig.inMemory();MiningTestConfig.load(config,memory);

        var blocks=(MappedRegistry<Block>)BuiltInRegistries.BLOCK;
        blocks.unfreeze();
        var basic=new Rack();var server=new ServerRack();
        var asic=new Rack(true);
        Registry.register(blocks,Mining.id("basic_mining_rig"),basic);Registry.register(blocks,Mining.id("server_mining_rig"),server);
        Registry.register(blocks,Mining.id("asic_rock"),asic);
        var types=(MappedRegistry<BlockEntityType<?>>)BuiltInRegistries.BLOCK_ENTITY_TYPE;types.unfreeze();
        Registry.register(types,Mining.id("basic_mining_rig"),BlockEntityType.Builder.of(Rig::new,basic,server,asic).build(null));
        Registry.register(types,Mining.id("server_miner_item_port"),BlockEntityType.Builder.of(ServerRackTop::new,server).build(null));

        var a=(Rig)basic.newBlockEntity(BlockPos.ZERO,basic.defaultBlockState());
        var b=(Rig)server.newBlockEntity(BlockPos.ZERO,server.defaultBlockState());
        var c=(Rig)asic.newBlockEntity(BlockPos.ZERO,asic.defaultBlockState());
        var lookup=net.minecraft.data.registries.VanillaRegistries.createLookup();
        java.util.UUID original=java.util.UUID.randomUUID(),recipient=java.util.UUID.randomUUID();
        for(int n=64;n<=128;n++){
            b.owner=original;b.recipient=recipient;b.io.slots.setStackInSlot(6,new ItemStack(speed,n));
            var saved=new net.minecraft.nbt.CompoundTag();b.saveAdditional(saved,lookup);
            var envelope=saved.getCompound("Items");var row=envelope.getList("Items",10).getCompound(0);
            check(row.getInt("SpeedOverflow")==Math.max(0,n-96),"correct overflow: "+n);
            check(InstalledSpeedData.base(6,b.slot(6)).getCount()==Math.min(n,96),"network count");
            check(b.slot(6).getCount()==n,"snapshot must not mutate server inventory");
            var another=(Rig)server.newBlockEntity(BlockPos.ZERO,server.defaultBlockState());another.loadAdditional(saved,lookup);
            check(original.equals(another.owner)&&recipient.equals(another.recipient),"owner and recipient confused after reinstall");
            check(another.slot(6).getCount()==n,"roundtrip "+n);check(another.upgrades(6)==Math.min(96,n),"no perk, extra installed cards must be dormant");
            int first=another.io.slots.extractItem(6,64,false).getCount(),second=another.io.slots.extractItem(6,64,false).getCount();
            check(first+second==n&&another.slot(6).isEmpty(),"conservation on removal");
            if(n==128){
                String field="SpeedOverflow";row.putInt(field,33);check(InstalledSpeedData.read(lookup,row).getCount()==96,"unbounded overflow");
                row.putInt(field,32);row.putInt("Slot",7);check(InstalledSpeedData.read(lookup,row).getCount()==96,"overflow confined to speed slot");
            }
        }
        check(a.upgradeLimit(6)==64&&b.upgradeLimit(6)==96&&c.upgradeLimit(6)==64,"non-perk baseline limits");
        check(MiningSpeedTiers.powerPercent(128,2)>MiningSpeedTiers.powerPercent(96,2),"extra cards must draw extra energy");
        // The block entity decodes NBT before it has a level or access to the owner's achievements.
        int ordinary=Rig.capacity(false,true),extended=ordinary;
        check(ordinary==150000&&Rig.capacity(false,false)==35000&&Rig.capacity(true,false)==20000,"exact battery defaults");
        b.owner=original;b.io.energy=extended;
        var snapshot=new net.minecraft.nbt.CompoundTag();b.saveAdditional(snapshot,lookup);
        var recovered=(Rig)server.newBlockEntity(BlockPos.ZERO,server.defaultBlockState());recovered.loadAdditional(snapshot,lookup);
        check(recovered.io.energy==extended,"detached reload lost Netherite rack energy: "+recovered.io.energy+" / "+extended);
        check(recovered.visibleStoredEnergy()==ordinary,"detached capability must report full charge");
        recovered.resolveStoredEnergy(extended);
        check(recovered.io.energy==extended,"same capacity keeps the stored charge");
        recovered.readStoredEnergy(Integer.MAX_VALUE);
        check(recovered.io.energy==extended,"input cannot exceed physically possible storage");
        recovered.owner=java.util.UUID.randomUUID();recovered.resolveStoredEnergy(recovered.capacity());
        check(recovered.io.energy==ordinary,"ownership must not affect capacity");
        recovered.readStoredEnergy(-1);
        check(recovered.io.energy==0,"negative stored energy rejected");
        recovered.readStoredEnergy(1);
        check(recovered.io.energy==1,"ordinary stored charge changed");
        check(MiningSpeedTiers.powerPercent(65,2)==233&&MiningSpeedTiers.powerPercent(80,2)==308
                &&MiningSpeedTiers.powerPercent(81,2)==318&&MiningSpeedTiers.powerPercent(96,2)==468
                &&MiningSpeedTiers.powerPercent(128,2)==788,"stepped energy curve for all three miner kinds");
        check(Yield.power(200,MiningSpeedTiers.powerPercent(64,2),0)==456&&Yield.power(200,MiningSpeedTiers.powerPercent(96,2),0)==936,"ASIC FE/t at old and new caps");
        check(Yield.power(4520,MiningSpeedTiers.powerPercent(64,2),0)==10306&&Yield.power(4520,MiningSpeedTiers.powerPercent(96,2),0)==21154,"basic rig full load FE/t");
        System.out.println("AchievementMiningOverflowTest passed: 65 native rig NBT + owner/recipient + exact extraction + bounded packets.");
    }
}
