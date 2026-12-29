package com.sss.cryptoeconomy;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Sale-only allowlist for inert bookkeeping, not a general NBT scrubber. */
final class ShopServiceMetadata {
    private static final Set<String> EMPTY_CONTAINERS=Set.of("shulker_box","chest","trapped_chest","barrel","hopper","dispenser","dropper");
    private static final String NBT_MARKER="(+NBT)";
    private ShopServiceMetadata(){}

    static boolean valid(ItemStack stack,String key,Tag value){
        return switch(key){
            case "ForgeCaps" -> value instanceof CompoundTag tag&&tag.isEmpty();
            case "HideFlags" -> value instanceof IntTag flags&&flags.getAsInt()>=0&&flags.getAsInt()<=255;
            case "display" -> cosmeticDisplay(value);
            case "BlockEntityTag" -> emptyContainer(stack,value);
            default -> false;
        };
    }

    private static boolean emptyContainer(ItemStack stack,Tag value){
        if(!(value instanceof CompoundTag tag)||!(stack.getItem() instanceof BlockItem item))return false;
        // Only known vanilla containers, even when a mod registers a lookalike block/item.
        if(!BuiltInRegistries.ITEM.getKey(item).getNamespace().equals("minecraft")
                ||!BuiltInRegistries.BLOCK.getKey(item.getBlock()).getNamespace().equals("minecraft"))return false;
        boolean matchingType=false;
        for(String path:EMPTY_CONTAINERS){
            var id=new ResourceLocation("minecraft",path);
            BlockEntityType<?> type=BuiltInRegistries.BLOCK_ENTITY_TYPE.get(id);
            if(type!=null&&type.isValid(item.getBlock().defaultBlockState())){
                if(tag.contains("id")&&(!tag.contains("id",Tag.TAG_STRING)||!id.toString().equals(tag.getString("id"))))continue;
                matchingType=true;
                break;
            }
        }
        if(!matchingType)return false;
        for(String key:tag.getAllKeys()){
            Tag field=tag.get(key);
            if(key.equals("id"))continue; // Exact, compatible vanilla type established above.
            if(key.equals("Items")&&field instanceof ListTag items&&items.isEmpty())continue;
            if(key.equals("ForgeCaps")&&field instanceof CompoundTag caps&&caps.isEmpty())continue;
            return false; // Loot, locks, contents, capabilities, mod fields and malformed tags.
        }
        return true;
    }

    private static boolean cosmeticDisplay(Tag value){
        if(!(value instanceof CompoundTag display))return false;
        if(display.isEmpty())return true;
        if(display.size()!=1||!(display.get("Lore") instanceof ListTag lore))return false;
        return lore.isEmpty()||lore.size()==1&&lore.get(0) instanceof StringTag line&&marker(line.getAsString());
    }

    private static boolean marker(String line){
        if(NBT_MARKER.equals(line))return true; // Some tools serialize the literal directly.
        if(line.length()>128)return false;
        try{
            JsonElement json=JsonParser.parseString(line);
            if(json.isJsonPrimitive())return json.getAsJsonPrimitive().isString()&&NBT_MARKER.equals(json.getAsString());
            if(!json.isJsonObject())return false;
            var object=json.getAsJsonObject();
            var text=object.get("text");
            return object.size()==1&&text!=null&&text.isJsonPrimitive()&&text.getAsJsonPrimitive().isString()
                    &&NBT_MARKER.equals(text.getAsString());
        }catch(RuntimeException malformed){return false;}
    }
}
