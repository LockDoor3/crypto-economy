package com.sss.cryptoeconomy.mixin;
import net.minecraft.client.player.ClientInput;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
/** Client-only movement vector for the Realty preview camera's native SDL movement. */
@Mixin(ClientInput.class)
public interface ClientInputAccessor {
    @Accessor("moveVector") void cryptoEconomy$setMoveVector(Vec2 value);
}
