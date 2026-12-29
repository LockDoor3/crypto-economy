package com.sss.cryptoeconomy;

import com.sss.mining.MiningItemWear;
import java.util.Objects;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;

/** Price comparison for SALES only. The real stack, its capabilities and escrow evidence
 * are never normalized, merged or replaced. Study samples and purchased goods use exact identity. */
final class ShopSaleEligibility {
    private ShopSaleEligibility(){}

    static boolean damaged(ItemStack stack){
        if(stack==null||stack.isEmpty())return false;
        var tag=stack.getTag();
        // Vanilla isDamaged ignores Unbreakable; Forge items can also report damage from capabilities.
        if(stack.isDamaged()||stack.getDamageValue()!=0)return true;
        if(tag!=null&&tag.contains("Damage")&&!(tag.get("Damage") instanceof IntTag d&&d.getAsInt()==0))return true;
        return tag!=null&&tag.contains("Work")&&MiningItemWear.tracked(stack.getItem())
                &&!(tag.get("Work") instanceof LongTag work&&work.getAsLong()==0L);
    }
    static boolean matches(ItemStack actual,ItemStack canonical){
        if(actual==null||canonical==null||actual.isEmpty()||canonical.isEmpty()||!actual.is(canonical.getItem())
                ||damaged(actual)||damaged(canonical))return false;
        if(ItemStack.isSameItemSameTags(actual,canonical))return true;
        if(!actual.areCapsCompatible(canonical))return false;
        CompoundTag a=actual.getTag(),b=canonical.getTag();
        if(a!=null)for(String key:a.getAllKeys()){
            Tag v=a.get(key),want=b==null?null:b.get(key);
            if(Objects.equals(v,want))continue;
            // Do not ignore a different explicitly priced variant.
            if(want!=null||!unpricedMetadata(actual,key,v))return false;
        }
        if(b!=null)for(String key:b.getAllKeys()){
            if(a!=null&&a.contains(key))continue;
            if(!zeroWear(canonical,key,b.get(key)))return false;
        }
        return true;
    }
    private static boolean unpricedMetadata(ItemStack stack,String key,Tag value){
        if(zeroWear(stack,key,value)||MarketItemOwner.valid(stack,key,value))return true;
        if(ShopServiceMetadata.valid(stack,key,value))return true;
        // Anvil enchantment/repair leaves this standard non-price field on a fully repaired tool/book.
        if(key.equals("RepairCost"))return value instanceof IntTag cost&&cost.getAsInt()>=0;
        if(!key.equals("Enchantments")&&!(key.equals("StoredEnchantments")&&stack.getItem() instanceof EnchantedBookItem))return false;
        if(!(value instanceof ListTag list)||list.size()>256||(!list.isEmpty()&&list.getElementType()!=Tag.TAG_COMPOUND))return false;
        for(int i=0;i<list.size();i++){
            CompoundTag e=list.getCompound(i);
            if(e.size()!=2||!e.contains("id",Tag.TAG_STRING)||e.getString("id").isEmpty()||e.getString("id").length()>256
                    ||ResourceLocation.tryParse(e.getString("id"))==null)return false;
            Tag lvl=e.get("lvl");
            if(!(lvl instanceof ShortTag||lvl instanceof IntTag||lvl instanceof ByteTag)
                    ||e.getInt("lvl")<1||e.getInt("lvl")>32767)return false;
        }
        return true;
    }
    private static boolean zeroWear(ItemStack stack,String key,Tag value){
        return key.equals("Damage")&&stack.getItem().isDamageable(stack)&&value instanceof IntTag d&&d.getAsInt()==0
                ||key.equals("Work")&&MiningItemWear.tracked(stack.getItem())&&value instanceof LongTag w&&w.getAsLong()==0L;
    }
}
