package com.sss.cryptoeconomy;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.*;
import net.minecraft.world.level.block.ShulkerBoxBlock;

/** Positive allowlist for strictly empty vanilla container bookkeeping and harmless visual markers.
 * Used ONLY after checking the canonical price component against the item defaults. */
final class ShopSafeServiceMetadata {
    private ShopSafeServiceMetadata() {}

    static boolean component(ItemStack stack,DataComponentType<?> type,Object value){
        if(type==DataComponents.LORE&&value instanceof ItemLore lore)
            return lore.lines().isEmpty()||lore.lines().size()==1
                    &&Component.literal("(+NBT)").equals(lore.lines().getFirst());
        String id=emptyContainerId(stack);
        if(id==null)return false;
        if(type==DataComponents.CONTAINER&&value instanceof ItemContainerContents contents)
            return !contents.nonEmptyItems().iterator().hasNext();
        if(type==DataComponents.BLOCK_ENTITY_DATA&&value instanceof TypedEntityData<?> data)
            return data.type() instanceof net.minecraft.world.level.block.entity.BlockEntityType<?> blockType
                    &&id.equals(String.valueOf(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(blockType)))
                    &&!data.contains("id")&&emptyBlockTag(data.copyTagWithoutId(),id,false);
        return false;
    }

    static boolean legacy(ItemStack stack,String key,Tag value){
        if(key.equals("ForgeCaps"))return value instanceof CompoundTag caps&&caps.isEmpty();
        if(key.equals("HideFlags"))return value instanceof IntTag flags&&flags.intValue()>=0&&flags.intValue()<=255;
        if(key.equals("display")&&value instanceof CompoundTag display){
            if(display.isEmpty())return true;
            return display.size()==1&&display.get("Lore") instanceof ListTag lore
                    &&(lore.isEmpty()||lore.size()==1&&lore.get(0) instanceof StringTag line&&marker(line.value()));
        }
        String id=emptyContainerId(stack);
        return id!=null&&key.equals("BlockEntityTag")&&value instanceof CompoundTag block
                &&(!block.contains("id")||StringTag.valueOf(id).equals(block.get("id")))
                &&emptyBlockTag(block,id,false);
    }

    private static boolean marker(String line){
        if("(+NBT)".equals(line))return true;
        if(line.length()>128)return false;
        try{
            JsonElement json=JsonParser.parseString(line);
            if(json.isJsonPrimitive())return json.getAsJsonPrimitive().isString()&&"(+NBT)".equals(json.getAsString());
            if(!json.isJsonObject())return false;
            var object=json.getAsJsonObject();var text=object.get("text");
            return object.size()==1&&text!=null&&text.isJsonPrimitive()&&text.getAsJsonPrimitive().isString()
                    &&"(+NBT)".equals(text.getAsString());
        }catch(RuntimeException malformed){return false;}
    }

    private static boolean emptyBlockTag(CompoundTag tag,String id,boolean requireId){
        if(requireId&&!StringTag.valueOf(id).equals(tag.get("id")))return false;
        for(String key:tag.keySet()){
            Tag value=tag.get(key);
            switch(key){
                case "id":
                    if(!StringTag.valueOf(id).equals(value))return false;
                    break;
                case "Items":
                    if(!(value instanceof ListTag items)||!items.isEmpty())return false;
                    break;
                case "ForgeCaps":
                    if(!(value instanceof CompoundTag caps)||!caps.isEmpty())return false;
                    break;
                default: return false;
            }
        }
        return true;
    }

    private static boolean vanilla(ItemStack stack){
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals("minecraft");
    }

    // Only item forms with known vanilla storage semantics. Never authorize a generic modded container.
    private static String emptyContainerId(ItemStack stack){
        if(!vanilla(stack)||!(stack.getItem() instanceof BlockItem block)
                ||!BuiltInRegistries.BLOCK.getKey(block.getBlock()).getNamespace().equals("minecraft"))return null;
        if(block.getBlock() instanceof ShulkerBoxBlock)return "minecraft:shulker_box";
        String path=BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return switch(path){
            case "chest","trapped_chest" -> "minecraft:"+path;
            case "barrel","hopper","dispenser","dropper" -> "minecraft:"+path;
            default -> null;
        };
    }
}
