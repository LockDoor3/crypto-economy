package com.sss.mining;

import com.mojang.serialization.Dynamic;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import java.util.function.Consumer;

/** Mining's durable fields remain custom item data; changes replace the immutable component. */
final class MiningStackData {
    private MiningStackData(){}
    static CompoundTag tag(ItemStack stack){return stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();}
    static void update(ItemStack stack,Consumer<CompoundTag> change){CustomData.update(DataComponents.CUSTOM_DATA,stack,change);}
    static void remove(ItemStack stack,String key){update(stack,t->t.remove(key));}
    static CompoundTag blockEntity(ItemStack stack){var d=stack.get(DataComponents.BLOCK_ENTITY_DATA);return d==null?null:d.copyTag();}
    static void copyCustom(ItemStack from,ItemStack to){var d=from.get(DataComponents.CUSTOM_DATA);if(d==null)to.remove(DataComponents.CUSTOM_DATA);else to.set(DataComponents.CUSTOM_DATA,d);}
    static CompoundTag normalize(CompoundTag old){
        var canonical=MiningSaveIds.item(old);
        if(!canonical.contains("Count",Tag.TAG_ANY_NUMERIC)||canonical.contains("count"))return canonical;
        // Item stacks embedded in custom mining NBT are not known to vanilla chunk DFU schemas.
        var converted=DataFixers.getDataFixer().update(References.ITEM_STACK,new Dynamic<>(NbtOps.INSTANCE,canonical),3465,
                SharedConstants.getCurrentVersion().getDataVersion().getVersion()).getValue();
        if(converted instanceof CompoundTag tag){
            if(canonical.contains("Slot",Tag.TAG_ANY_NUMERIC))tag.putInt("Slot",canonical.getInt("Slot"));
            return tag;
        }
        return canonical;
    }
    static ItemStack parse(HolderLookup.Provider lookup,CompoundTag row){return ItemStack.parseOptional(lookup,normalize(row));}
    static CompoundTag inventory(CompoundTag data){
        var copy=data.copy();var list=copy.getList("Items",Tag.TAG_COMPOUND);
        for(int i=0;i<list.size();i++)list.set(i,normalize(list.getCompound(i)));
        return copy;
    }
}
