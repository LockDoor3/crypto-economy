package com.sss.cryptoeconomy.realty;
import java.math.BigInteger;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;

/** Exercise the exact inventory gate, reservation and placement receipt called by RealtyBuild.tick. */
public final class RealtyAutomaticStockTest {
 static void check(boolean yes,String why){if(!yes)throw new AssertionError(why);}
 public static void main(String[] args)throws Exception{
    PortRealtyBootstrap.prepare();
    SharedConstants.tryDetectVersion();var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);BuiltInRegistries.bootStrap();
    PortRealtyBootstrap.bindTestItems(net.minecraft.data.registries.VanillaRegistries.createWorldLookup(),
            Items.COBBLESTONE_SLAB, Items.DIRT, Items.DIAMOND);
    var slab=Items.COBBLESTONE_SLAB;var single=Blocks.COBBLESTONE_SLAB.defaultBlockState();var doubled=single.setValue(BlockStateProperties.SLAB_TYPE,SlabType.DOUBLE);
    var cells=List.of(new LitematicReader.Cell(BlockPos.ZERO,doubled),new LitematicReader.Cell(BlockPos.ZERO.east(),single));
    var quote=RealtyQuote.calculateInventoryDetailed(cells,100,(item,n)->null).quote();
    check(quote.stockBlocks().equals(Set.of("minecraft:cobblestone_slab"))&&quote.materials()==0&&quote.blocks()==2,"unpriced slab stock quote pays labor only");
    check(RealtyQuote.calculateInventoryDetailed(cells,100,(item,n)->BigInteger.valueOf(n)).quote().stockBlocks().isEmpty(),"priced slabs never use auto stock");
    check(RealtyBlockMaterial.units(doubled)==2&&RealtyBlockMaterial.units(single)==1,"exact slab quantities");
    var inv=new Inventory(null,new net.minecraft.world.entity.EntityEquipment());var data=new CompoundTag();var order=UUID.randomUUID();
    inv.setItem(0,new ItemStack(slab,1));
    var altered=new ItemStack(slab,8);net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA,altered,tag->tag.putBoolean("guard",true));
    inv.setItem(1,altered);inv.setItem(40,new ItemStack(Items.DIRT,11));
    check(!RealtyInventoryMaterials.canSupply(inv,slab,data,2)&&data.isEmpty(),"insufficient exact double, preview pure");
    check(RealtyInventoryMaterials.reserveForPlacement(inv,slab,data,2)==null&&inv.getItem(0).getCount()==1,"insufficient does not reserve a partial cell");
    inv.setItem(2,new ItemStack(slab,2));
    int[] before=RealtyInventorySync.counts(inv);
    check(RealtyInventoryMaterials.canSupply(inv,slab,data,2)&&data.isEmpty()&&inv.getItem(0).getCount()==1,"availability check never transfers");
    var transfer=RealtyInventoryMaterials.reserveForPlacement(inv,slab,data,2);
    check(transfer!=null&&transfer.changed()&&RealtyInventoryMaterials.reserved(data,slab)==2&&inv.getItem(0).isEmpty()&&inv.getItem(2).getCount()==1,"exact auto deposit from multiple stacks");
    check(RealtyInventorySync.changed(inv,before).size()==2,"both changed slots synchronize");
    check(transfer.rollback(inv,data)&&RealtyInventoryMaterials.reserved(data,slab)==0&&inv.getItem(0).getCount()==1&&inv.getItem(2).getCount()==2,"failed unplaced step returns exact items");
    transfer=RealtyInventoryMaterials.reserveForPlacement(inv,slab,data,2);
    RealtyInventoryMaterials.consumeReserved(slab,data,order,0,2);
    var persisted=data.copy();
    check(RealtyInventoryMaterials.receiptState(persisted,order,0,slab,2)==RealtyInventoryMaterials.PlacementReceipt.EXACT,"reconnect exact receipt");
    RealtyInventoryMaterials.consumeReserved(slab,persisted,order,0,2);
    check(RealtyInventoryMaterials.reserved(persisted,slab)==0&&!transfer.rollback(inv,data)&&inv.getItem(2).getCount()==1,"receipt replay or rollback cannot return consumed units");
    transfer=RealtyInventoryMaterials.reserveForPlacement(inv,slab,persisted,1);
    check(transfer!=null&&inv.getItem(2).isEmpty(),"single step uses remaining unit");
    RealtyInventoryMaterials.consumeReserved(slab,persisted,order,1,1);
    check(RealtyInventoryMaterials.reserveForPlacement(inv,slab,persisted,1)==null&&altered.getCount()==8&&inv.getItem(40).getCount()==11,"partial availability consumed exact units without touching altered items");
    inv.setItem(3,new ItemStack(slab,3));
    check(RealtyInventoryMaterials.deposit(inv,slab,persisted,1)==1,"manual reserve existing stock");
    transfer=RealtyInventoryMaterials.reserveForPlacement(inv,slab,persisted,2);
    check(transfer!=null&&inv.getItem(3).getCount()==1&&RealtyInventoryMaterials.reserved(persisted,slab)==2,"only one extra when prior reserve already has one");
    check(transfer.rollback(inv,persisted)&&inv.getItem(3).getCount()==2&&RealtyInventoryMaterials.reserved(persisted,slab)==1,"rollback preserves manual reserve");
    var alias=new ItemStack(slab,1);inv=new Inventory(null,new net.minecraft.world.entity.EntityEquipment());inv.setItem(0,alias);inv.setItem(1,alias);
    check(!RealtyInventoryMaterials.canSupply(inv,slab,new CompoundTag(),1),"aliased stack not automatically debited");
    var bad=new CompoundTag();bad.putString(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG,"bad");
    check(RealtyInventoryMaterials.reserveForPlacement(inv,slab,bad,1)==null,"malformed reserve rejected");
    inv=new Inventory(null,new net.minecraft.world.entity.EntityEquipment());data=new CompoundTag();inv.setItem(0,new ItemStack(slab,2));
    transfer=RealtyInventoryMaterials.reserveForPlacement(inv,slab,data,2);inv.setItem(0,new ItemStack(Items.DIAMOND,1));
    check(!transfer.rollback(inv,data)&&RealtyInventoryMaterials.reserved(data,slab)==2&&inv.getItem(0).is(Items.DIAMOND),"callback-mutated slot preserved; reserve never duplicated");
    System.out.println("Automatic stock placement checks passed: exact slab units, partial supply, rollback, protected items, prior reserve, reconnect receipt, no duplicate payment.");
 }
}
