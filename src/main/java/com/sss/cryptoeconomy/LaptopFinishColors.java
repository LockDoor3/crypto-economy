package com.sss.cryptoeconomy;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.bus.api.SubscribeEvent;

@net.neoforged.fml.common.EventBusSubscriber(modid=CryptoEconomy.ID,value=Dist.CLIENT)
public final class LaptopFinishColors {
    private static final int CASING=0, ACCENT=1, FIRST_METAL=2, FIRST_DETAIL=16;
    static final int KEYCAP_FACE=FIRST_DETAIL+7, ACCENT_KEYCAP_FACE=FIRST_DETAIL+10;
    private record Metal(int originalMaximum,int gold,int dyedShade) {}
    private record Detail(int original,int gold,boolean accent) {}

    // The rebaked atlas stretches each source channel to 255. In ordinary finishes
    // undo that gain in the tint; gold uses the brighter atlas for readable highlights.
    private static final Metal[] METALS={
        new Metal(0xc3d2de, 0xfac450, 0xf5f5f5), // case
        new Metal(0x9cb1ba, 0xf4bc53, 0xececec), // deck
        new Metal(0xe4ffff, 0xffd579, 0xfafafa), // lid
        new Metal(0x7e8d93, 0xffc75d, 0xdadada), // back
    };
    // White mask lets gold brighten its caps and trackpad. Keep exact old hardware colors
    // (or the old accent mask times the current dye) when the finish is not gold.
    private static final Detail[] DETAILS={
        new Detail(0x232728, 0xe3e6ee, false),
        new Detail(0x222729, 0xd3d7df, false),
        new Detail(0x222729, 0xe3e6ee, false),
        new Detail(0x5a6264, 0xe4e7ed, false),
        new Detail(0x363d3e, 0xf8f8fa, false),
        new Detail(0x343b3d, 0xe3e6ee, false),
        new Detail(0x242a2c, 0xe3e6ee, false),
        new Detail(0x505759, 0xf8f8fa, false),
        new Detail(0x505455, 0xe3e6ee, true),
        new Detail(0x787a80, 0xe3e6ee, true),
        new Detail(0x9fa7a5, 0xf8f8fa, true),
    };

    @SubscribeEvent public static void blockColors(RegisterColorHandlersEvent.BlockTintSources event){
        var sources=new java.util.ArrayList<net.minecraft.client.color.block.BlockTintSource>();
        for(int i=0;i<27;i++){
            final int index=i;
            sources.add(new net.minecraft.client.color.block.BlockTintSource(){
                @Override public int color(net.minecraft.world.level.block.state.BlockState state){return tint(LaptopFinish.UNDYED,false,index);}
                @Override public int colorInWorld(net.minecraft.world.level.block.state.BlockState state,net.minecraft.client.renderer.block.BlockAndTintGetter level,net.minecraft.core.BlockPos pos){
                    if(level.getBlockEntity(pos) instanceof LaptopFinish finish)return tint(finish.color(),finish.goldEnabled(),index);
                    return color(state);
                }
            });
        }
        event.register(java.util.List.copyOf(sources),CryptoEconomy.LAPTOP_BLOCK.get());
    }
    @SubscribeEvent public static void itemColors(RegisterColorHandlersEvent.ItemTintSources event){
        event.register(net.minecraft.resources.Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"laptop_tint"),FinishTint.CODEC);
    }
    public record FinishTint(int index,boolean component) implements net.minecraft.client.color.item.ItemTintSource {
        static final com.mojang.serialization.MapCodec<FinishTint> CODEC=com.mojang.serialization.codecs.RecordCodecBuilder.mapCodec(instance->instance.group(
            com.mojang.serialization.Codec.intRange(0,26).fieldOf("index").forGetter(FinishTint::index),
            com.mojang.serialization.Codec.BOOL.optionalFieldOf("component",false).forGetter(FinishTint::component)).apply(instance,FinishTint::new));
        @Override public int calculate(net.minecraft.world.item.ItemStack stack,net.minecraft.client.multiplayer.ClientLevel level,net.minecraft.world.entity.LivingEntity entity){
            return component?componentItemTint(stack,index):laptopItemTint(stack,index);
        }
        @Override public com.mojang.serialization.MapCodec<FinishTint> type(){return CODEC;}
    }

    // Since 1.21 the item renderer extracts alpha from the returned ARGB tint, unlike
    // the block renderer which still consumes RGB. Keep the established finish palette
    // and make all item tints opaque; the texture itself retains its own transparency.
    static int laptopItemTint(net.minecraft.world.item.ItemStack stack,int index){
        return net.minecraft.util.ARGB.opaque(LaptopItemLighting.isLightTint(index)
                ?LaptopItemLighting.lightTint(index):tint(LaptopFinish.fromItem(stack),LaptopFinish.goldFromItem(stack),index));
    }
    static int componentItemTint(net.minecraft.world.item.ItemStack stack,int index){
        return net.minecraft.util.ARGB.opaque(tint(LaptopFinish.UNDYED,false,index));
    }

    /** The closed gold lid keeps its normal baked white mark, never the emissive overlay. */
    static boolean goldLogoEmits(boolean gold,boolean lidOpen,boolean modelReady){
        return gold&&lidOpen&&modelReady;
    }

    static int tint(int dye,int index){return tint(dye,false,index);}

    static int tint(int dye,boolean gold,int index){
        int metalIndex=index-FIRST_METAL;
        if(metalIndex>=0&&metalIndex<METALS.length){
            Metal metal=METALS[metalIndex];
            if(gold)return metal.gold();
            // Vivid paint uses the neutral gain of the atlas; keep the exact factory and black finishes.
            int shade=dye==LaptopFinish.UNDYED||black(dye)?metal.originalMaximum():metal.dyedShade();
            return multiply(casing(dye),shade);
        }
        int detailIndex=index-FIRST_DETAIL;
        if(detailIndex>=0&&detailIndex<DETAILS.length){
            Detail detail=DETAILS[detailIndex];
            if(gold)return detail.gold();
            return detail.accent()?multiply(detail.original(),accent(dye)):detail.original();
        }
        if(index==ACCENT)return gold?0xe4a844:accent(dye);
        if(index==CASING)return gold?0xeeb647:casing(dye);
        return -1;
    }

    private static int casing(int dye){
        if(dye==LaptopFinish.UNDYED)return 0x555555;
        if(black(dye))return 0x303030;
        int r=dye>>16&255,g=dye>>8&255,b=dye&255;
        int hi=Math.max(r,Math.max(g,b)),lo=Math.min(r,Math.min(g,b));
        if(lo>=220&&hi-lo<=20)return 0xfafafa;
        return (paint(r)<<16)|(paint(g)<<8)|paint(b);
    }
    private static int accent(int dye){return dye==LaptopFinish.UNDYED?0x408060:dye;}
    private static int paint(int channel){return (channel*88+255*12+50)/100;}
    private static boolean black(int dye){
        int r=dye>>16&255,g=dye>>8&255,b=dye&255;
        int hi=Math.max(r,Math.max(g,b)),lo=Math.min(r,Math.min(g,b));
        return hi<=48&&hi-lo<=12;
    }
    private static int multiply(int a,int b){
        return (channel(a>>16,b>>16)<<16)|(channel(a>>8,b>>8)<<8)|channel(a,b);
    }
    private static int channel(int a,int b){return ((a&255)*(b&255)+127)/255;}
}
