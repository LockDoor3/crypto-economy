package com.sss.mining;

import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import java.util.List;

final class Gpu extends Item {
    private static final ChatFormatting[] TIER_COLORS={
        ChatFormatting.GREEN,ChatFormatting.GOLD,ChatFormatting.GOLD,
        ChatFormatting.BLUE,ChatFormatting.BLUE,ChatFormatting.LIGHT_PURPLE
    };
    final int index;
    final int multiplier;
    final boolean module;
    Gpu(int index){this(index,1,false);}
    Gpu(int index,int multiplier,boolean module){
        super(new Properties().setNoRepair());
        this.index=index;this.multiplier=multiplier;this.module=module;
    }
    int hashRate(){return Rules.hash[index].get()*multiplier;}
    int energyRate(){return Rules.fe[index].get()*multiplier;}
    @Override public Component getName(ItemStack stack){
        return super.getName(stack).copy().withStyle(TIER_COLORS[index]);
    }
    // Work is written by the rig as a nonnegative long. Missing means new;
    // a damaged or foreign encoding is not evidence that the hardware is unused.
    private static long rawWear(ItemStack stack){
        // CustomData is immutable. Read only the single field without making a full NBT copy.
        // Never mutate or expose the internal tag; writes remain through MiningStackData.update.
        var value=stack.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                net.minecraft.world.item.component.CustomData.EMPTY).getUnsafe().get("Work");
        if(value==null)return 0L;
        return value instanceof net.minecraft.nbt.LongTag wear ? wear.getAsLong() : -1L;
    }
    static boolean validWear(ItemStack stack){return rawWear(stack)>=0L;}
    static long wear(ItemStack stack){
        long value=rawWear(stack);
        return value>=0L ? value : Long.MAX_VALUE;
    }
    long max(){return 2000L*Rules.life[index].get();}
    boolean good(ItemStack s){return wear(s)<max();}
    // Never use vanilla damage, repair recipes or break callbacks.
    @Override public boolean isBarVisible(ItemStack s){return wear(s)>0;}
    @Override public int getBarWidth(ItemStack s){
        long max=max(),left=Math.max(0,max-wear(s));
        return left==0?0:Math.max(1,(int)Math.round(13.0*left/max));
    }
    @Override public int getBarColor(ItemStack s){return net.minecraft.util.Mth.hsvToRgb(getBarWidth(s)/39f,1,1);}
    @Override public boolean isEnchantable(ItemStack s){return false;}
    @Override public boolean isBookEnchantable(ItemStack s,ItemStack book){return false;}
    // This method is an override on later NeoForge builds; 21.1.1 has no such hook.
    public boolean supportsEnchantment(ItemStack s,net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> e){return false;}
    @Override public void appendHoverText(ItemStack s,Item.TooltipContext context,List<Component> out,TooltipFlag f){
        Level level=context.level();
        if(level==null||!Rules.configLoaded())return;
        long left=Math.max(0,max()-wear(s));
        int mh=hashRate();
        if(left==0)out.add(Mining.tr("broken").copy().withStyle(ChatFormatting.RED));
        out.add(Component.literal(mh+" MH/s   "+energyRate()+" FE/t"));
        long percent=100*left/max();
        int color=percent>60?0x55FF55:percent>=30?0xFFAA00:0xFF5555;
        String condition=left>0&&percent==0?"<1%":percent+"%";
        out.add(Mining.tr("life",Component.literal(condition).withStyle(style->style.withColor(color))));
        out.add(Mining.tr("durability",(left+1999)/2000));
        if(level.isClientSide)Client.details(out,mh);
    }
}
