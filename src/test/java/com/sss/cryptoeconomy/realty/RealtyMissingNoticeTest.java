package com.sss.cryptoeconomy.realty;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.Items;

public final class RealtyMissingNoticeTest {
    public static void main(String[] args) throws Exception {
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        var f=Bootstrap.class.getDeclaredField("isBootstrapped");f.setAccessible(true);f.setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var slab=new RealtyBuild.MissingMaterial(Blocks.STONE_BRICK_SLAB,Items.STONE_BRICK_SLAB,52,0,52,64,17280);
        var ore=new RealtyBuild.MissingMaterial(Blocks.DEEPSLATE_REDSTONE_ORE,Items.DEEPSLATE_REDSTONE_ORE,3,0,3,0,17280);
        var met=new RealtyBuild.MissingMaterial(Blocks.STONE,Items.STONE,0,10,10,0,17270);
        var notices=RealtyMissingNotice.messages(List.of(slab,ore,met));
        check(notices.size()==1,"two shortages in the same private notice");
        String text=notices.get(0).getString();
        check(text.contains(new net.minecraft.world.item.ItemStack(slab.item()).getHoverName().getString())&&text.contains("52")
                &&text.contains(new net.minecraft.world.item.ItemStack(ore.item()).getHoverName().getString())&&text.contains("3")
                &&!text.contains(" ×0"),"both actual names and counts; no met material");
        check(RealtyMissingNotice.messages(List.of(met)).isEmpty(),"nothing missing means no notice");
        check(RealtyMissingNotice.messages(List.of(slab)).size()==1,"single shortage retained");
        var many=new ArrayList<RealtyBuild.MissingMaterial>();
        for(int i=1;i<=19;i++)many.add(new RealtyBuild.MissingMaterial(Blocks.STONE,Items.STONE,i,0,i,0,17280));
        check(RealtyMissingNotice.messages(many).size()==3,"bounded chat pieces, never silently omit rows");
        System.out.println("Both missing materials and exact counts reported; no zero rows, large summaries bounded.");
    }
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
}
