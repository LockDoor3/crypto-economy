package com.sss.cryptoeconomy;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

public final class ShopLearnCommandTest {
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        var bootstrapped=Bootstrap.class.getDeclaredField("isBootstrapped");
        bootstrapped.setAccessible(true);
        bootstrapped.setBoolean(null,true);
        PortVanillaFixtures.prepareOfflineLoader();
        BuiltInRegistries.bootStrap();
        var build=CommandBuildContext.simple(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY),FeatureFlags.DEFAULT_FLAGS);
        var method=CryptoEconomyCommands.class.getDeclaredMethod("shopTree",CommandBuildContext.class);
        method.setAccessible(true);
        var dispatcher=new CommandDispatcher<CommandSourceStack>();
        @SuppressWarnings("unchecked")
        var builder=(LiteralArgumentBuilder<CommandSourceStack>)method.invoke(null,build);
        var shop=dispatcher.register(builder);
        var learn=shop.getChild("learn");
        if(learn==null||learn.getChild("*")==null||learn.getChild("*").getCommand()==null
                ||learn.getChild("item")==null||learn.getChild("item").getCommand()==null||shop.getChild("setprice")==null)
            throw new AssertionError("Study or price command missing");
        var wildcard=new com.mojang.brigadier.StringReader("*");
        if(learn.getRelevantNodes(wildcard).stream().noneMatch(n->n==learn.getChild("*")))
            throw new AssertionError("Brigadier does not resolve the wildcard literal");
        var console=new CommandSourceStack(CommandSource.NULL,Vec3.ZERO,Vec2.ZERO,null,4,"test",Component.empty(),null,null);
        var unlearn=shop.getChild("unlearn");
        if(unlearn==null||learn.canUse(console)||unlearn.canUse(console))
            throw new AssertionError("Research commands require a player acting for their own profile");
        var ordinary=new CommandSourceStack(CommandSource.NULL,Vec3.ZERO,Vec2.ZERO,null,0,"guest",Component.empty(),null,null);
        if(learn.canUse(ordinary)||unlearn.canUse(ordinary)||shop.getChild("setprice").canUse(ordinary))
            throw new AssertionError("Unprivileged command context may not manage the shop");
        if(!shop.getChild("setprice").canUse(console))
            throw new AssertionError("Administrative command permission must remain independent of shop research");

        var forge=new CompoundTag();
        var persisted=new CompoundTag();
        persisted.putString("keep","unchanged");
        forge.put(Player.PERSISTED_NBT_TAG,persisted);
        var targets=List.of("minecraft:stone","minecraft:diamond","minecraft:stone");
        if(ShopResearch.grantIds(forge,targets)!=2||ShopResearch.grantIds(forge,targets)!=0)
            throw new AssertionError("Bulk study does not deduplicate or repeat safely");
        if(ShopResearch.grantIds(forge,List.of("minecraft:podzol"))!=1)
            throw new AssertionError("Single item study failed");
        var result=forge.getCompound(Player.PERSISTED_NBT_TAG);
        var known=result.getCompound(CryptoEconomy.ID+"_studied_items");
        if(!"unchanged".equals(result.getString("keep"))||!known.getBoolean("minecraft:stone")
                ||!known.getBoolean("minecraft:diamond")||!known.getBoolean("minecraft:podzol")||known.size()!=3)
            throw new AssertionError("Existing player data or learned items were lost");
        System.out.println("Shop learn tree, wildcard, player-only admission and idempotent saved unlocks passed.");
    }
}
