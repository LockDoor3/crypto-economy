package com.sss.cryptoeconomy;

import com.sss.mining.MiningOwnerTooltip;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

/** Jade discovers this class only when Jade is present; its API is compile-only. */
@WailaPlugin("crypto_economy")
public final class JadeOwnerPlugin implements IWailaPlugin {
    static final ResourceLocation UID = new ResourceLocation("crypto_economy", "device_owner");
    static final String DATA_KEY = UID.toString();

    private static List<Class<? extends Block>> blockTypes() {
        // Rack is the superclass shared by Basic, ASIC and both Server Miner halves.
        return List.of(MarketInterfaceBlock.class, MeMarketInterfaceBlock.class, MiningOwnerTooltip.blockClass());
    }

    @Override public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(ServerProvider.INSTANCE, MarketInterfaceEntity.class);
        registration.registerBlockDataProvider(ServerProvider.INSTANCE, MeMarketInterfaceEntity.class);
        for (var entity : MiningOwnerTooltip.entityClasses()) registration.registerBlockDataProvider(ServerProvider.INSTANCE, entity);
    }

    @Override public void registerClient(IWailaClientRegistration registration) {
        for (var block : blockTypes()) registration.registerBlockComponent(ClientProvider.INSTANCE, block);
    }

    // Since 1.21.6, Jade requires separate common data providers and client providers.
    enum ServerProvider implements IServerDataProvider<BlockAccessor> {
        INSTANCE;
        @Override public ResourceLocation getUid() { return UID; }
        @Override public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            data.remove(DATA_KEY);
            if (!(accessor.getLevel() instanceof ServerLevel level)) return;
            String value = BlockOwnerTooltip.wireLabel(level, accessor.getPosition(), accessor.getBlockEntity());
            if (value != null) data.putString(DATA_KEY, value);
        }
    }

    enum ClientProvider implements IBlockComponentProvider {
        INSTANCE;
        @Override public ResourceLocation getUid() { return UID; }
        @Override public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            if (!accessor.isServerConnected()) return;
            CompoundTag data = accessor.getServerData();
            if (data == null) return;
            var line = BlockOwnerTooltip.component(data.getString(DATA_KEY));
            if (line != null) tooltip.add(line);
        }
    }
}
