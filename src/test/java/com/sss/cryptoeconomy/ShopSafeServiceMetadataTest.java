package com.sss.cryptoeconomy;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BlockEntityTypes;
import java.util.List;

public final class ShopSafeServiceMetadataTest {
    private static int cases;
    private static void expect(ItemStack actual,ItemStack canonical,boolean expected,String label){
        var a=PortVanillaFixtures.saved(actual);
        var b=PortVanillaFixtures.saved(canonical);
        if(ShopSaleEligibility.matches(actual,canonical)!=expected)
            throw new AssertionError(label+" actual="+a+" canonical="+b);
        if(!a.equals(PortVanillaFixtures.saved(actual))||!b.equals(PortVanillaFixtures.saved(canonical)))
            throw new AssertionError("price match changed stack: "+label);
        cases++;
    }
    private static CompoundTag entity(String id){
        var tag=new CompoundTag();tag.putString("id",id);return tag;
    }
    private static ItemStack legacy(Item item,CompoundTag block){
        var stack=new ItemStack(item);
        PortVanillaFixtures.custom(stack,tag->tag.put("BlockEntityTag",block));return stack;
    }
    private static void nativeData(ItemStack stack,BlockEntityType<?> type,CompoundTag tag){
        stack.set(DataComponents.BLOCK_ENTITY_DATA,TypedEntityData.of(type,tag));
    }
    public static void main(String[] args)throws Exception{
        com.sss.cryptoeconomy.realty.PortRealtyBootstrap.prepare();
        net.minecraft.SharedConstants.tryDetectVersion();
        var boot=net.minecraft.server.Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        net.minecraft.core.registries.BuiltInRegistries.bootStrap();

        Item blueShulker=net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse("minecraft:blue_shulker_box"));
        var lookup=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
        com.sss.cryptoeconomy.realty.PortRealtyBootstrap.bindTestItems(lookup,blueShulker,Items.CHEST,Items.TRAPPED_CHEST,Items.BARREL,Items.HOPPER,Items.DISPENSER,Items.DROPPER,Items.FURNACE,Items.STONE,Items.DIAMOND,Items.DIAMOND_PICKAXE);
        PortVanillaFixtures.useRegistryLookup(lookup);
        ItemStack shulker=new ItemStack(blueShulker);
        var empty=entity("minecraft:shulker_box");empty.put("ForgeCaps",new CompoundTag());
        var actual=legacy(blueShulker,empty);
        PortVanillaFixtures.custom(actual,tag->{
            var display=new CompoundTag();var lore=new ListTag();lore.add(StringTag.valueOf("(+NBT)"));
            display.put("Lore",lore);tag.put("display",display);
        });
        expect(actual,shulker,true,"observed Forge marker and empty data");
        var jsonMarker=actual.copy();PortVanillaFixtures.custom(jsonMarker,tag->{
            var display=new CompoundTag();var lines=new ListTag();
            lines.add(StringTag.valueOf("{\"text\":\"(+NBT)\"}"));display.put("Lore",lines);tag.put("display",display);
        });
        expect(jsonMarker,shulker,true,"literal JSON marker");
        var payload=actual.copy();PortVanillaFixtures.custom(payload,tag->{
            var display=new CompoundTag();var lines=new ListTag();
            lines.add(StringTag.valueOf("{\"text\":\"(+NBT)\",\"extra\":[\"payload\"]}"));display.put("Lore",lines);tag.put("display",display);
        });
        expect(payload,shulker,false,"marker JSON with extra payload");
        empty.put("Items",new ListTag());
        expect(legacy(blueShulker,empty),shulker,true,"explicit empty storage list");
        for(var item:List.of(Items.CHEST,Items.TRAPPED_CHEST,Items.BARREL,Items.HOPPER,Items.DISPENSER,Items.DROPPER)){
            String path=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).getPath();
            var tag=entity("minecraft:"+path);tag.put("Items",new ListTag());
            expect(legacy(item,tag),new ItemStack(item),true,"other standard vanilla storage "+item);
        }
        for(String key:List.of("LootTable","Lock","CustomName","Energy","unknown")){
            var extra=empty.copy();extra.putString(key,"payload");
            expect(legacy(blueShulker,extra),shulker,false,key+" not ignored");
        }
        var caps=empty.copy();var cap=new CompoundTag();cap.putInt("energy",1);caps.put("ForgeCaps",cap);
        expect(legacy(blueShulker,caps),shulker,false,"nonempty caps");
        var filled=empty.copy();var items=new ListTag();var item=new CompoundTag();item.putString("id","minecraft:diamond");items.add(item);filled.put("Items",items);
        expect(legacy(blueShulker,filled),shulker,false,"legacy contents");
        var malformed=empty.copy();malformed.putString("Items","empty");
        expect(legacy(blueShulker,malformed),shulker,false,"malformed contents");
        expect(legacy(blueShulker,entity("minecraft:chest")),shulker,false,"mismatched container id");
        expect(legacy(blueShulker,new CompoundTag()),shulker,true,"missing legacy id on known empty container");
        var badId=new CompoundTag();badId.putInt("id",1);
        expect(legacy(blueShulker,badId),shulker,false,"malformed container id");
        expect(legacy(Items.FURNACE,new CompoundTag()),new ItemStack(Items.FURNACE),false,"other functional block not allowlisted");
        expect(legacy(Items.STONE,empty),new ItemStack(Items.STONE),false,"not a container");
        var nativeEmpty=new CompoundTag();
        nativeEmpty.put("ForgeCaps",new CompoundTag());
        var nativeStack=shulker.copy();nativeData(nativeStack,BlockEntityTypes.SHULKER_BOX,nativeEmpty);
        nativeStack.set(DataComponents.LORE,new ItemLore(List.of(Component.literal("(+NBT)"))));
        nativeStack.set(DataComponents.CONTAINER,ItemContainerContents.EMPTY);
        expect(nativeStack,shulker,true,"native empty container and lore");
        var nativeFilled=nativeStack.copy();nativeFilled.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND))));
        expect(nativeFilled,shulker,false,"actual native contents");
        var nativeUnknown=nativeStack.copy();var data=nativeEmpty.copy();data.putInt("unknown",1);
        nativeData(nativeUnknown,BlockEntityTypes.SHULKER_BOX,data);
        expect(nativeUnknown,shulker,false,"unknown native block data");
        var nativeMismatch=shulker.copy();nativeData(nativeMismatch,BlockEntityTypes.CHEST,new CompoundTag());
        expect(nativeMismatch,shulker,false,"native mismatched type");
        var stone=new ItemStack(Items.STONE);var visible=stone.copy();
        PortVanillaFixtures.custom(visible,t->t.putInt("HideFlags",63));
        expect(visible,stone,true,"valid cosmetic HideFlags");
        PortVanillaFixtures.custom(visible,t->t.putInt("HideFlags",256));
        expect(visible,stone,false,"unknown flag bit");
        var lore=stone.copy();lore.set(DataComponents.LORE,new ItemLore(List.of(Component.literal("special variant"))));
        expect(lore,stone,false,"unrelated lore");
        var explicit=lore.copy();expect(explicit,lore,true,"exact priced lore");
        expect(stone,lore,false,"no collapsing distinct canonical lore");
        var damaged=new ItemStack(Items.DIAMOND_PICKAXE);damaged.setDamageValue(1);
        PortVanillaFixtures.custom(damaged,t->t.putInt("HideFlags",63));
        expect(damaged,new ItemStack(Items.DIAMOND_PICKAXE),false,"visual metadata cannot bypass damage");
        var unknown=actual.copy();PortVanillaFixtures.custom(unknown,t->t.putString("priceVariant","A"));
        expect(unknown,shulker,false,"unknown alongside safe tags");
        expect(unknown.copy(),unknown,true,"exact explicitly priced variant unchanged");
        System.out.println("Safe sale service metadata: "+cases+" native stack checks; no mutation.");
    }
}
