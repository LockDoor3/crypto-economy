package com.sss.cryptoeconomy;

import com.mojang.logging.LogUtils;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.minecraft.world.item.ItemStack;

/** Optional AE2 PUBLIC capability adapter. No AE classes are linked unless AE2 is present. */
final class MeMarketAeIntegration {
    private static final org.slf4j.Logger LOG = LogUtils.getLogger();
    private MeMarketAeIntegration() {}

    @SuppressWarnings("unchecked")
    static void register(RegisterCapabilitiesEvent event) {
        if (!ModList.get().isLoaded("ae2")) return;
        try {
            Class<?> api = Class.forName("appeng.api.storage.MEStorage");
            Class<?> caps = Class.forName("appeng.api.AECapabilities");
            Class<?> itemKey = Class.forName("appeng.api.stacks.AEItemKey");
            Class<?> key = Class.forName("appeng.api.stacks.AEKey");
            Class<?> counter = Class.forName("appeng.api.stacks.KeyCounter");
            Class<?> action = Class.forName("appeng.api.config.Actionable");
            var binding = new Binding(api, itemKey, itemKey.getMethod("of", ItemStack.class),
                    itemKey.getMethod("toStack"), counter.getMethod("add", key, long.class), action.getMethod("isSimulate"));
            var capability = (BlockCapability<Object, Direction>)caps.getField("ME_STORAGE").get(null);
            if (capability == null) return;
            event.registerBlockEntity(capability, CryptoEconomy.ME_MARKET_ENTITY.get(),
                    (entity, direction) -> entity.isRemoved() ? null : entity.aeStorage(() -> binding.create(entity)));
            LOG.info("ME Market Interface: optional AE2 ME_STORAGE enabled");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException unavailable) {
            LOG.warn("ME Market Interface: optional AE2 ME_STORAGE unavailable; using standard item capability", unavailable);
        }
    }

    private record Binding(Class<?> api, Class<?> itemKey, Method fromResource, Method toResource,
                           Method add, Method simulate) {
        Object create(MeMarketInterfaceEntity entity) {
            try {
                return Proxy.newProxyInstance(api.getClassLoader(), new Class<?>[]{api},
                        (proxy, method, rawArgs) -> invoke(entity, proxy, method, rawArgs));
            } catch (LinkageError | RuntimeException unavailable) {
                LOG.warn("ME Market Interface: cannot create optional AE2 view", unavailable);
                return null;
            }
        }

        Object invoke(MeMarketInterfaceEntity entity, Object proxy, Method method, Object[] args) throws Throwable {
            String name = method.getName();
            return switch (name) {
                case "equals" -> proxy == args[0];
                case "hashCode" -> System.identityHashCode(proxy);
                case "toString" -> "Crypto Economy ME Market Interface";
                case "getDescription" -> Component.translatable("block.crypto_economy.me_market_interface");
                case "insert" -> 0L;
                case "extract" -> {
                    if (args == null || args.length != 4 || args[2] == null || !itemKey.isInstance(args[0])
                            || !(args[1] instanceof Number amount) || amount.longValue() <= 0) yield 0L;
                    MeMarketKey resource;
                    boolean preview;
                    try {
                        resource = MeMarketKey.of((ItemStack)toResource.invoke(args[0]));
                        preview = (boolean)simulate.invoke(args[2]);
                    } catch (ReflectiveOperationException | ClassCastException unavailable) { yield 0L; }
                    // Simulation has no durable hold, mutation, or transaction callbacks.
                    yield entity.aeExtract(resource, amount.longValue(), preview);
                }
                case "getAvailableStacks" -> {
                    if (args == null || args.length == 0) yield InvocationHandler.invokeDefault(proxy, method, args);
                    try {
                        for (var entry : entity.availableStacks().entrySet()) {
                            Object aeKey = fromResource.invoke(null, entry.getKey().toStack());
                            if (aeKey != null) add.invoke(args[0], aeKey, entry.getValue());
                        }
                    } catch (ReflectiveOperationException | ClassCastException unavailable) {
                        LOG.debug("ME Market Interface: AE2 catalogue view unavailable", unavailable);
                    }
                    yield null;
                }
                case "getEstimatedStackCount" -> entity.availableStacks().size();
                default -> {
                    if (method.isDefault()) yield InvocationHandler.invokeDefault(proxy, method, args);
                    throw new UnsupportedOperationException("Unsupported AE2 storage API: " + name);
                }
            };
        }
    }
}
