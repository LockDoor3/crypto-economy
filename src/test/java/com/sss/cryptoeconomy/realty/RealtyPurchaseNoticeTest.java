package com.sss.cryptoeconomy.realty;

import java.util.List;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

public final class RealtyPurchaseNoticeTest {
    public static void main(String[] args) throws Exception {
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        var bootstrapped = Bootstrap.class.getDeclaredField("isBootstrapped");
        bootstrapped.setAccessible(true);
        bootstrapped.setBoolean(null, true);
        BuiltInRegistries.bootStrap();
        var id = UUID.randomUUID();
        var quote = new RealtyQuote.Quote(24_170, 100, 1, List.of(), 10, 0, List.of(), 10_000);
        var jobType = Class.forName(RealtyBuild.class.getName() + "$Job");
        var ctor = jobType.getDeclaredConstructor(UUID.class, UUID.class, ResourceKey.class, boolean.class,
                long.class, List.class, String.class, long.class, long.class, boolean.class, boolean.class,
                RealtyPlacementRange.class, long.class, boolean.class);
        ctor.setAccessible(true);
        var anchor = new BlockPos(10, 65, 20);
        var step = new RealtyBuild.Step(anchor, Blocks.COBBLESTONE.defaultBlockState(),
                Blocks.STONE.defaultBlockState(), quote.baseTotal(), quote.replacement());
        var job = ctor.newInstance(id, UUID.randomUUID(), Level.OVERWORLD, false, quote.baseTotal(),
                List.of(step), RealtyBuild.cleanName(" A castle "), 0L, quote.labor(), true, true,
                new RealtyPlacementRange(anchor, 200), quote.orderFee(), true);
        var accepted = RealtyBuild.class.getDeclaredMethod("purchased", jobType, RealtyQuote.Quote.class);
        accepted.setAccessible(true);
        var response = (RealtyBuild.Result)accepted.invoke(null, job, quote);
        var notice = response.purchase();
        if (!response.accepted() || notice == null || !id.equals(notice.request())
                || !"A castle".equals(notice.name()) || notice.cents() != 34_280)
            throw new AssertionError("Purchase notice does not match the confirmed quote");
        var settled = RealtyBuild.class.getDeclaredMethod("result", jobType, String.class);
        settled.setAccessible(true);
        if (((RealtyBuild.Result)settled.invoke(null, job, "started")).purchase() != null
                || new RealtyBuild.Result(true, "completed", 1, 1).purchase() != null
                || RealtyBuild.reject("quote_changed").purchase() != null)
            throw new AssertionError("An old result or refusal would trigger another animation");
        System.out.println("Only a new accepted order carries a notice with the exact quoted price.");
    }
}
