package com.sss.cryptoeconomy.mixin;

import com.sss.cryptoeconomy.ConfigMigration;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Forge loads SERVER TOMLs before posting ServerAboutToStartEvent. */
@Mixin(value = ServerLifecycleHooks.class, remap = false)
public abstract class ServerConfigMigrationMixin {
    @Inject(method = "handleServerAboutToStart(Lnet/minecraft/server/MinecraftServer;)V",
            at = @At("HEAD"), remap = false, require = 1)
    private static void cryptoEconomy$beforeServerConfigs(MinecraftServer server, CallbackInfo callback) {
        ConfigMigration.beforeServerConfigLoad(server);
    }
}