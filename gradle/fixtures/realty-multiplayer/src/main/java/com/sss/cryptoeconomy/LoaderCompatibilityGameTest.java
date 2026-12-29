package com.sss.cryptoeconomy;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder("crypto_economy")
@PrefixGameTestTemplate(false)
public final class LoaderCompatibilityGameTest {
    @GameTest(template="empty",batch="loader_compatibility",timeoutTicks=300)
    public static void verifyMarketCompatibility(GameTestHelper h) throws Exception {
        for (String id : new String[]{"market_interface","advanced_market_interface","me_market_interface"}) {
            var block = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("crypto_economy", id));
            h.assertTrue(block != null && block.defaultBlockState().getPistonPushReaction() == PushReaction.BLOCK, "Piston protected: " + id);
        }
        var owner = new ServerPlayer(h.getLevel().getServer(),h.getLevel(),new GameProfile(UUID.randomUUID(),"CompatOwner"));
        var visitor = new ServerPlayer(h.getLevel().getServer(),h.getLevel(),new GameProfile(UUID.randomUUID(),"CompatVisitor"));
        h.assertTrue(MarketBlockAccess.mayBreak(owner.getUUID(), owner.getUUID()) && !MarketBlockAccess.mayBreak(owner.getUUID(), visitor.getUUID()), "Owner vs visitor, unchanged policy");
        var type = PlayerInteractEvent.LeftClickBlock.class;
        try {
            var getAction=type.getMethod("getAction");
            var actionType=getAction.getReturnType();
            var ctor=type.getConstructor(net.minecraft.world.entity.player.Player.class,BlockPos.class,Direction.class,actionType);
            for(Object action: actionType.getEnumConstants()) {
                var event=ctor.newInstance(owner,BlockPos.ZERO,Direction.UP,action);
                h.assertTrue(ForgeMiningCompat.isStart(event)==((Enum<?>)action).name().equals("START"), "Modern exact mining action filter " + action);
            }
        } catch(NoSuchMethodException legacy) {
            var ctor=type.getConstructor(net.minecraft.world.entity.player.Player.class,BlockPos.class,Direction.class);
            h.assertTrue(ForgeMiningCompat.isStart(ctor.newInstance(owner,BlockPos.ZERO,Direction.UP)), "Legacy no-action event remains protected");
        }
        h.succeed();
    }
}
