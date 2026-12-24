package com.sss.cryptoeconomy.realty;

import java.lang.reflect.*;
import java.math.BigInteger;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

public final class RealtyInventorySupplyTest {
    public static void main(String[] args) throws Exception {
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        field(Bootstrap.class,"isBootstrapped").setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var ore=Blocks.DEEPSLATE_REDSTONE_ORE.defaultBlockState();
        String id="minecraft:deepslate_redstone_ore";
        var pos=new BlockPos(0,64,0);
        var cells=List.of(new LitematicReader.Cell(pos,ore),new LitematicReader.Cell(pos.east(),Blocks.STONE.defaultBlockState()));
        var quote=RealtyQuote.calculateInventoryDetailed(cells,100,(item,n)->item==Items.STONE?BigInteger.valueOf(9):null);
        check(quote.quote().materials()==9 && quote.quote().stockBlocks().equals(Set.of(id))
                && quote.quote().unavailable().isEmpty() && quote.cellCents().get(pos)==100,"inventory cell pays labor only");
        var priced=RealtyQuote.calculateInventoryDetailed(cells,100,(item,n)->BigInteger.valueOf(9));
        check(priced.quote().materials()==18 && priced.quote().stockBlocks().isEmpty(),"priced block never touches inventory");
        var itemless=RealtyQuote.calculateInventoryDetailed(List.of(new LitematicReader.Cell(pos,Blocks.ATTACHED_MELON_STEM.defaultBlockState())),100,(item,n)->null);
        check(itemless.quote().unavailable().size()==1&&itemless.quote().stockBlocks().isEmpty(),"unsupported itemless states still blocked");
        check(RealtyInventoryMaterials.item(Blocks.CHEST.defaultBlockState())==null,"block entity items are not implicitly consumed");

        var inv=new Inventory(null,new net.minecraft.world.entity.EntityEquipment());
        var forge=new CompoundTag();
        var order=UUID.randomUUID();
        var own=Items.DEEPSLATE_REDSTONE_ORE;
        check(RealtyInventoryMaterials.available(inv,own)==0 && RealtyInventoryMaterials.reserved(forge,own)==0,"missing stock waits");
        var renamed=new ItemStack(own,3);net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA,renamed,tag->tag.putBoolean("tagged",true));
        inv.setItem(0,renamed);
        inv.setItem(1,new ItemStack(own,4));
        inv.setItem(2,new ItemStack(own,2));
        check(RealtyInventoryMaterials.available(inv,own)==6 && RealtyInventoryMaterials.reserved(forge,own)==0,
                "inventory is not automatically reserved; tagged items are unavailable");
        check(RealtyInventoryMaterials.deposit(inv,own,forge,5)==5
                && RealtyInventoryMaterials.available(inv,own)==1 && renamed.getCount()==3
                && RealtyInventoryMaterials.reserved(forge,own)==5,"exact capped deposit across untagged stacks");
        var savedPlayer=forge.copy();
        RealtyInventoryMaterials.consumeReserved(own,savedPlayer,order,0,1);
        RealtyInventoryMaterials.consumeReserved(own,savedPlayer,order,0,1);
        check(RealtyInventoryMaterials.reserved(savedPlayer,own)==4 && RealtyInventoryMaterials.available(inv,own)==1
                && RealtyInventoryMaterials.receiptState(savedPlayer,order,0,own,1)==RealtyInventoryMaterials.PlacementReceipt.EXACT,
                "placement pays once from persisted reserve, not inventory");
        check(RealtyInventoryMaterials.receiptState(savedPlayer,order,0,own,1)==RealtyInventoryMaterials.PlacementReceipt.EXACT
                && RealtyInventoryMaterials.receiptState(savedPlayer,order,0,null,0)==RealtyInventoryMaterials.PlacementReceipt.AMBIGUOUS
                && RealtyInventoryMaterials.receiptState(savedPlayer,order,1,own,1)==RealtyInventoryMaterials.PlacementReceipt.NONE,
                "a persisted receipt covers only its exact inventory-backed cell");
        // Actual CompoundTag round-trip: a replay must match the material and unit count as well as the stable ID.
        var wire=new java.io.ByteArrayOutputStream();
        NbtIo.writeCompressed(savedPlayer,wire);
        var reloaded=NbtIo.readCompressed(new java.io.ByteArrayInputStream(wire.toByteArray()),net.minecraft.nbt.NbtAccounter.create(16L*1024*1024));
        int unitsBefore=RealtyInventoryMaterials.reserved(reloaded,own);
        for (var otherItem:List.of(own,Items.STONE)) {
            int claimed=otherItem==own ? 2 : 1;
            check(RealtyInventoryMaterials.receiptState(reloaded,order,0,otherItem,claimed)==RealtyInventoryMaterials.PlacementReceipt.AMBIGUOUS,
                    "changed item/units cannot reuse the same receipt");
            try {
                RealtyInventoryMaterials.consumeReserved(otherItem,reloaded,order,0,claimed);
                throw new AssertionError("mismatched terms cannot be accepted");
            } catch (IllegalStateException expected) { }
        }
        check(reloaded.equals(savedPlayer) && RealtyInventoryMaterials.reserved(reloaded,own)==unitsBefore,"mismatched receipts never mutate NBT");
        var old=reloaded.copy();
        var legacy=old.getCompoundOrEmpty(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG).getCompoundOrEmpty("CryptoEconomyRealtyInventory");
        legacy.remove("item");legacy.remove("units");
        check(RealtyInventoryMaterials.receiptState(old,order,0,own,1)==RealtyInventoryMaterials.PlacementReceipt.AMBIGUOUS
                && RealtyInventoryMaterials.receiptState(old,order,1,own,1)==RealtyInventoryMaterials.PlacementReceipt.NONE,
                "old pending receipts require review; old completed prefixes remain readable");
        check(RealtyBuild.paidPlacementVisible(ore,ore,false)
                && !RealtyBuild.paidPlacementVisible(ore,Blocks.AIR.defaultBlockState(),false)
                && !RealtyBuild.paidPlacementVisible(ore,Blocks.STONE.defaultBlockState(),false)
                && !RealtyBuild.paidPlacementVisible(ore,ore,true),
                "only an observed matching placed state without unexpected block-entity data can settle a paid step");
        var ranked=forge.copy();
        RealtyInventoryMaterials.consumeReserved(own,ranked,order,3,1);
        check(RealtyInventoryMaterials.receiptState(ranked,order,1,own,1)==RealtyInventoryMaterials.PlacementReceipt.AMBIGUOUS
                , "an ahead receipt never covers an earlier cell");
        var malformed=forge.copy();
        var persisted=malformed.getCompoundOrEmpty(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG);
        persisted.putString("CryptoEconomyRealtyInventory","broken");
        check(RealtyInventoryMaterials.receiptState(malformed,order,0,own,1)==RealtyInventoryMaterials.PlacementReceipt.AMBIGUOUS,
                "a present wrong-type checkpoint is not an absent receipt");
        var missingUuid=new CompoundTag();
        missingUuid.putString("order","broken");
        missingUuid.putInt("step",0);
        persisted.put("CryptoEconomyRealtyInventory",missingUuid);
        check(RealtyInventoryMaterials.receiptState(malformed,order,0,null,0)==RealtyInventoryMaterials.PlacementReceipt.AMBIGUOUS,
                "a damaged UUID cannot authorize a non-stock step in a stock order");
        check(RealtyInventoryMaterials.receiptState(forge,order,0,own,1)==RealtyInventoryMaterials.PlacementReceipt.NONE,
                "no checkpoint is ordinary unpaid stock");
        int frozen=RealtyInventoryMaterials.reserved(ranked,own);
        try {
            RealtyInventoryMaterials.consumeReserved(own,ranked,order,1,1);
            throw new AssertionError("ambiguous receipt must reject reserve debit");
        } catch (IllegalStateException expected) {
            check(RealtyInventoryMaterials.reserved(ranked,own)==frozen,"blocked debit leaves reservation unchanged");
        }
        var other=UUID.randomUUID();
        check(RealtyInventoryMaterials.reserved(savedPlayer,Items.STONE)==0
                && RealtyInventoryMaterials.receiptState(savedPlayer,other,0,own,1)==RealtyInventoryMaterials.PlacementReceipt.NONE,
                "item balances and placement receipts are isolated");
        RealtyInventoryMaterials.consumeReserved(own,savedPlayer,other,0,1);
        check(RealtyInventoryMaterials.reserved(savedPlayer,own)==3
                && RealtyInventoryMaterials.deposit(inv,own,savedPlayer,10)==1
                && RealtyInventoryMaterials.reserved(savedPlayer,own)==4
                && RealtyInventoryMaterials.deposit(inv,own,savedPlayer,1)==0,
                "a later order can use leftover balance; deposits cannot exceed inventory");

        var none=RealtyInventoryMaterials.PlacementReceipt.NONE;
        var exact=RealtyInventoryMaterials.PlacementReceipt.EXACT;
        check(RealtyBuild.unprovenStockAfter(true,true,none,ore,ore),"reloaded stock matches after, no debit: hold");
        check(!RealtyBuild.unprovenStockAfter(false,true,none,ore,ore),"fresh order keeps obstruction semantics");
        check(!RealtyBuild.unprovenStockAfter(true,false,none,ore,ore),"purchased cell is unaffected");
        check(!RealtyBuild.unprovenStockAfter(true,true,exact,ore,ore),"paid proof uses existing exact recovery path");
        check(!RealtyBuild.unprovenStockAfter(true,true,none,ore,Blocks.AIR.defaultBlockState()),"untouched head is not quarantined");
        walletCapacity(own);

        var t=Files.createTempDirectory("realty-stock-test-");
        try {
            checkpoint(t.resolve("small"),3,id,order);
            checkpoint(t.resolve("packed"),4100,id,order);
            slabCheckpoint(t.resolve("slab-small"),39);
            slabCheckpoint(t.resolve("slab-packed"),4100);
        } finally {
            try(var f=Files.walk(t)){for(var path:f.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(path);}
        }
        check(new RealtyOrderTiming().read(order,"waiting_materials",0,3,1,500,500).phase()==RealtyOrderTiming.Phase.PAUSED,
                "UI does not project an ETA when stock is empty");
        System.out.println("Inventory-backed quote, stock selection, no replay debit, waiting state and packed/compact resume passed.");
    }
    private static void walletCapacity(net.minecraft.world.item.Item item) {
        check(RealtyInventoryMaterials.CAPACITY==17_280,"exact per-item cap");
        var inv=new Inventory(null,new net.minecraft.world.entity.EntityEquipment());
        var forge=new CompoundTag();
        for(int batch=0;batch<10;batch++){
            for(int i=0;i<27;i++)inv.setItem(i,new ItemStack(item,64));
            check(RealtyInventoryMaterials.deposit(inv,item,forge,18_000)==27*64,"fill in valid inventory batches");
        }
        check(RealtyInventoryMaterials.reserved(forge,item)==17_280
                && RealtyInventoryMaterials.remainingCapacity(forge,item)==0,"full persisted wallet");
        inv.setItem(0,new ItemStack(item,3));
        check(RealtyInventoryMaterials.deposit(inv,item,forge,3)==0 && inv.getItem(0).getCount()==3,
                "full balance does not take inventory");
        var saved=forge.copy();
        RealtyInventoryMaterials.consumeReserved(item,saved,UUID.randomUUID(),0,1);
        check(RealtyInventoryMaterials.remainingCapacity(saved,item)==1
                && RealtyInventoryMaterials.deposit(inv,item,saved,3)==1 && inv.getItem(0).getCount()==2
                && RealtyInventoryMaterials.reserved(saved,item)==17_280,"can refill only what the order consumed");
        inv.setItem(1,new ItemStack(Items.STONE,3));
        check(RealtyInventoryMaterials.deposit(inv,Items.STONE,saved,3)==3,"cap is independent per material");
        var wallet=saved.getCompoundOrEmpty(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG)
                .getCompoundOrEmpty("CryptoEconomyRealtyReserves");
        String key=BuiltInRegistries.ITEM.getKey(item).toString();
        wallet.putInt(key,17_281);
        check(RealtyInventoryMaterials.reserved(saved,item)==0 && RealtyInventoryMaterials.remainingCapacity(saved,item)==0
                && RealtyInventoryMaterials.deposit(inv,item,saved,2)==0 && inv.getItem(0).getCount()==2
                && wallet.getIntOr(key,0)==17_281,"invalid counts are locked, not overwritten");
    }
    private static void slabCheckpoint(java.nio.file.Path dir,int size) throws Exception {
        Files.createDirectory(dir);
        var single=Blocks.STONE_BRICK_SLAB.defaultBlockState();
        var doubled=single.setValue(net.minecraft.world.level.block.SlabBlock.TYPE,
                net.minecraft.world.level.block.state.properties.SlabType.DOUBLE);
        var cells=new ArrayList<LitematicReader.Cell>();
        var plan=new ArrayList<RealtyBuild.Step>();
        for(int i=0;i<size;i++){
            var state=i<13?doubled:i<39?single:Blocks.STONE.defaultBlockState();
            var pos=new BlockPos(i%73,64,i/73);
            if(i<39)cells.add(new LitematicReader.Cell(pos,state));
            plan.add(new RealtyBuild.Step(pos,Blocks.AIR.defaultBlockState(),state,i<39?100:109,0));
        }
        var quote=RealtyQuote.calculateInventoryDetailed(cells,100,(item,n)->null).quote();
        var slab=Items.STONE_BRICK_SLAB;
        String id="minecraft:stone_brick_slab";
        check(quote.blocks()==39 && quote.unavailable().isEmpty() && quote.stockBlocks().equals(Set.of(id))
                && quote.materials()==0,"39 unpaid slab placements are supported, labor only");
        int units=cells.stream().mapToInt(cell->RealtyBlockMaterial.units(cell.state())).sum();
        check(units==52,"26 singles plus 13 doubles need exactly 52 material units");
        var inv=new Inventory(null,new net.minecraft.world.entity.EntityEquipment());
        var forge=new CompoundTag();
        var request=UUID.randomUUID();
        inv.setItem(0,new ItemStack(slab,64));
        check(RealtyInventoryMaterials.deposit(inv,slab,forge,units)==52 && inv.getItem(0).getCount()==12,
                "a 64-stack covers 52 units and keeps 12 in inventory");
        RealtyInventoryMaterials.consumeReserved(slab,forge,request,0,2);
        RealtyInventoryMaterials.consumeReserved(slab,forge,request,0,2);
        check(RealtyInventoryMaterials.reserved(forge,slab)==50,"double cell consumes exactly two once");

        Class<?> job=type("Job"),store=type("Store");
        Object order=ctor(job,UUID.class,UUID.class,ResourceKey.class,boolean.class,long.class,List.class,String.class,
                long.class,long.class,boolean.class,boolean.class,RealtyPlacementRange.class,long.class,boolean.class)
                .newInstance(request,UUID.randomUUID(),Level.OVERWORLD,false,100L*size+9L*(size-39),plan,"Slabs",1L,100L,
                        false,true,new RealtyPlacementRange(new BlockPos(0,64,0),200),0L,true);
        var block=Blocks.STONE_BRICK_SLAB;
        var blockType=net.minecraft.world.level.block.Block.class;
        var remaining=method(job,"stockRemaining",blockType);
        method(job,"useStock",Set.class).invoke(order,Set.of(id));
        check((int)remaining.invoke(order,block)==52,"stock requirement counts units");
        method(job,"advance").invoke(order);
        var file=dir.resolve("queue.dat");
        var writer=ctor(store,java.nio.file.Path.class).newInstance(file);
        method(store,"write",job).invoke(writer,order);
        check(NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.create(256L*1024*1024)).getIntOr("version",0)==12,"multi-unit stock prevents costly downgrade");
        var loaded=field(store,"job").get(ctor(store,java.nio.file.Path.class).newInstance(file));
        check(loaded!=null && (int)remaining.invoke(loaded,block)==50,"exact unit prefix restored");
        var budget=new java.util.HashMap<net.minecraft.world.level.block.Block,Integer>();
        budget.put(block,1);
        field(job,"skipBudget").set(loaded,budget);
        var skip=method(job,"trySkip",blockType,int.class);
        check(!(boolean)skip.invoke(loaded,block,0),"one unit of skip authorization cannot cover a two-unit deficit");
        check((boolean)skip.invoke(loaded,block,1),"a whole double cell can be skipped with authorization for its one-unit deficit");
        var progress=(RealtyBuild.Order)method(job,"order",String.class).invoke(loaded,"cancelled");
        check(progress.placed()==1 && progress.spent()==100 && (int)remaining.invoke(loaded,block)==48,
                "skipped double costs nothing, does not consume any stock, and decrements two outstanding units");
        method(store,"write",job).invoke(writer,loaded);
        var recovered=field(store,"job").get(ctor(store,java.nio.file.Path.class).newInstance(file));
        check(recovered!=null && (int)remaining.invoke(recovered,block)==48,"skipped unit count restored");
    }
    private static void checkpoint(java.nio.file.Path dir,int size,String id,UUID request) throws Exception {
        Files.createDirectory(dir);
        var file=dir.resolve("queue.dat");
        var plans=new ArrayList<RealtyBuild.Step>();
        for(int i=0;i<size;i++){
            boolean ore=i%2==0;
            plans.add(new RealtyBuild.Step(new BlockPos(i%73,64,i/73),Blocks.AIR.defaultBlockState(),
                    (ore?Blocks.DEEPSLATE_REDSTONE_ORE:Blocks.STONE).defaultBlockState(),ore?100:109,0));
        }
        Class<?> job=type("Job"),store=type("Store");
        long total=100L*size+9L*(size/2);
        Object order=ctor(job,UUID.class,UUID.class,ResourceKey.class,boolean.class,long.class,List.class,String.class,
                long.class,long.class,boolean.class,boolean.class,RealtyPlacementRange.class,long.class,boolean.class)
                .newInstance(request,UUID.randomUUID(),Level.OVERWORLD,false,total,plans,"Stock",1L,100L,false,true,
                        new RealtyPlacementRange(new BlockPos(0,64,0),200),0L,true);
        method(job,"useStock",Set.class).invoke(order,Set.of(id));
        method(job,"advance").invoke(order);
        var original=ctor(store,java.nio.file.Path.class).newInstance(file);
        method(store,"write",job).invoke(original,order);
        check(NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.create(256L*1024*1024)).getIntOr("version",0)==8,"new queue version preserves stock terms");
        var reloaded=field(store,"job").get(ctor(store,java.nio.file.Path.class).newInstance(file));
        check(reloaded!=null && field(job,"stockItems").get(reloaded).equals(Map.of(Blocks.DEEPSLATE_REDSTONE_ORE,Items.DEEPSLATE_REDSTONE_ORE))
                && field(job,"cursor").getInt(reloaded)==1,"stock plan and exact cursor restored");
        var row=(RealtyBuild.Order)method(job,"order",String.class).invoke(reloaded,"cancelled");
        check(row.spent()==100 && row.refund()==total-100,"refund excludes only performed labor; no material cash charge");

        method(job,"advance").invoke(reloaded);
        // A separate reopen freezes the actual stock head without altering the normal skip test below.
        var frozen=field(store,"job").get(ctor(store,java.nio.file.Path.class).newInstance(file));
        method(job,"advance").invoke(frozen);
        field(job,"funded").setBoolean(frozen,true);
        var receipt=RealtyInventoryMaterials.PlacementReceipt.NONE;
        var mark=method(RealtyBuild.class,"markUnprovenStock",job,RealtyInventoryMaterials.PlacementReceipt.class,
                net.minecraft.world.level.block.state.BlockState.class);
        check(!(boolean)mark.invoke(null,frozen,receipt,Blocks.AIR.defaultBlockState()),"verified before state is unchanged");
        check((boolean)mark.invoke(null,frozen,receipt,Blocks.DEEPSLATE_REDSTONE_ORE.defaultBlockState()),"actual loaded stock head is frozen");
        check((boolean)mark.invoke(null,frozen,receipt,Blocks.STONE.defaultBlockState()),"later world edit cannot clear an observed conflict");
        var publish=method(RealtyBuild.class,"publishHold",store,job,java.util.function.BooleanSupplier.class);
        var holdStore=ctor(store,java.nio.file.Path.class).newInstance(file);
        try {
            publish.invoke(null,holdStore,frozen,(java.util.function.BooleanSupplier)()->false);
            throw new AssertionError("failed world save cannot publish an advanced cursor");
        } catch(java.lang.reflect.InvocationTargetException expected) {
            check(expected.getCause() instanceof java.io.IOException && !field(job,"holdPublished").getBoolean(frozen)
                    && field(job,"holdStep").getInt(frozen)==2,"failed hold remains in memory and needs retry");
        }
        publish.invoke(null,holdStore,frozen,(java.util.function.BooleanSupplier)()->true);
        var heldTag=NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.create(256L*1024*1024));
        check(heldTag.getIntOr("version",0)==13 && heldTag.getIntOr("stockHold",0)==2,"quarantine rejects unsafe downgrade");
        var locked=field(store,"job").get(ctor(store,java.nio.file.Path.class).newInstance(file));
        check(locked!=null && field(job,"holdPublished").getBoolean(locked) && field(job,"holdStep").getInt(locked)==2
                && field(job,"cursor").getInt(locked)==2,"new process keeps the exact held step");
        check((boolean)method(RealtyBuild.class,"observeRestoredStock",job,net.minecraft.server.level.ServerPlayer.class,
                RealtyInventoryMaterials.PlacementReceipt.class).invoke(null,locked,null,receipt),"held settlement requires neither chunk nor online owner");
        publish.invoke(null,holdStore,locked,(java.util.function.BooleanSupplier)()->{throw new AssertionError("already durable");});
        var invalid=heldTag.copy();
        invalid.putInt("stockHold",1);
        NbtIo.writeCompressed(invalid,file);
        var invalidStore=ctor(store,java.nio.file.Path.class).newInstance(file);
        check(!field(store,"healthy").getBoolean(invalidStore),"wrong disputed cursor closes the store, not the order");
        method(store,"write",job).invoke(original,order); // restore the independent ordinary test fixture
        var budget=new java.util.HashMap<net.minecraft.world.level.block.Block,Integer>();
        budget.put(Blocks.DEEPSLATE_REDSTONE_ORE,1);
        field(job,"skipBudget").set(reloaded,budget);
        check(!(boolean)method(job,"trySkip",net.minecraft.world.level.block.Block.class,int.class).invoke(reloaded,Blocks.STONE,0),
                "a purchased operation cannot be skipped by an ore confirmation");
        check((boolean)method(job,"trySkip",net.minecraft.world.level.block.Block.class,int.class).invoke(reloaded,Blocks.DEEPSLATE_REDSTONE_ORE,0),
                "one authorized missing inventory cell can be skipped");
        var partial=(RealtyBuild.Order)method(job,"order",String.class).invoke(reloaded,"completed_partial");
        check(partial.placed()==2 && partial.spent()==209 && partial.refund()==total-209,"skip advances without consuming stock, labor or a fee");
        method(store,"write",job).invoke(original,reloaded);
        check(NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.create(256L*1024*1024)).getIntOr("version",0)==10,"skip state has a downgrade-safe manifest");
        var resumed=field(store,"job").get(ctor(store,java.nio.file.Path.class).newInstance(file));
        check(resumed!=null && field(job,"cursor").getInt(resumed)==3,"skip history restores cursor after restart");
        check(partial.equals(method(job,"order",String.class).invoke(resumed,"completed_partial")),
                "packed and compact skip checkpoints recover the same spent and refund exactly");
    }
    private static Class<?> type(String name){return java.util.Arrays.stream(RealtyBuild.class.getDeclaredClasses()).filter(c->c.getSimpleName().equals(name)).findFirst().orElseThrow();}
    private static Field field(Class<?> c,String n)throws Exception{var f=c.getDeclaredField(n);f.setAccessible(true);return f;}
    private static Method method(Class<?> c,String n,Class<?>...p)throws Exception{var m=c.getDeclaredMethod(n,p);m.setAccessible(true);return m;}
    private static Constructor<?> ctor(Class<?> c,Class<?>...p)throws Exception{var m=c.getDeclaredConstructor(p);m.setAccessible(true);return m;}
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
}
