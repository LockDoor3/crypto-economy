package com.sss.mining;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.sss.cryptoeconomy.PortNbt;
import com.sss.cryptoeconomy.UnifiedConfig;
import net.minecraft.SharedConstants;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.util.ProblemReporter;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.neoforged.neoforge.network.connection.ConnectionType;
import io.netty.buffer.Unpooled;

public final class AchievementMiningOverflowTest {
    private static void ok(boolean b,String why){if(!b)throw new AssertionError(why);}
    public static void main(String[] args)throws Exception{
        com.sss.cryptoeconomy.realty.PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var items=(MappedRegistry<Item>)BuiltInRegistries.ITEM;items.unfreeze(false);
        var speed=new UpgradeCard(6);Registry.register(items,Mining.id("upgrade_speed"),speed);
        Rules.contribute();var config=UnifiedConfig.serverBuilder().build();MiningTestConfig.load(config,CommentedConfig.inMemory());
        var blocks=(MappedRegistry<Block>)BuiltInRegistries.BLOCK;blocks.unfreeze(false);
        var basic=new Rack();var rack=new ServerRack();var asic=new Rack(true);
        Registry.register(blocks,Mining.id("basic_mining_rig"),basic);Registry.register(blocks,Mining.id("server_mining_rig"),rack);Registry.register(blocks,Mining.id("asic_rock"),asic);
        var types=(MappedRegistry<BlockEntityType<?>>)BuiltInRegistries.BLOCK_ENTITY_TYPE;types.unfreeze(false);
        Registry.register(types,Mining.id("basic_mining_rig"),new BlockEntityType<>(Rig::new,basic,rack,asic));
        var lookup=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
        com.sss.cryptoeconomy.realty.PortRealtyBootstrap.bindTestItems(lookup,speed);
        var rig=(Rig)rack.newBlockEntity(BlockPos.ZERO,rack.defaultBlockState());
        var storage=rig.io.slots;
        for(int count=64;count<=128;count++){
            storage.setStackInSlot(6,new ItemStack(speed,count));
            var writer=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,lookup);
            storage.writeLegacy(writer,new ListTag());var saved=writer.buildResult();
            var row=PortNbt.list(saved,"Items",Tag.TAG_COMPOUND).getCompoundOrEmpty(0);
            ok(row.getIntOr("SpeedOverflow",0)==Math.max(0,count-96),"encoded overflow "+count);
            ok(row.getIntOr("count",1)<=99,"legal native stack count");
            var container=new CompoundTag();container.put("Items",saved);
            var migrated=UpgradeInventory.load(container,r->!MiningStackData.parse(lookup,r).isEmpty());
            storage.readLegacy(lookup,MiningStackData.inventory(migrated.installed()));
            ok(storage.getStackInSlot(6).getCount()==count,"exact persistent speed count "+count);
        }
        // Uninstall in normal inventory-sized stacks; disabling the bonus must not delete excess.
        ok(storage.extractItem(6,64,false).getCount()==64,"first extracted stack");
        ok(storage.extractItem(6,64,false).getCount()==64&&storage.getStackInSlot(6).isEmpty(),"second extracted stack, nothing duplicated");
        // A negotiated NeoForge registry is required for the trusted menu stream; the native fixture tests that path separately.
        ok(MiningSpeedTiers.powerPercent(128,2,true)>MiningSpeedTiers.powerPercent(96,2,true),"extra server cards increase energy");
        System.out.println("AchievementMiningOverflowTest passed: 65 native counts, migration and extraction conservation");
    }
}
