package com.sss.cryptoeconomy;

import com.mojang.logging.LogUtils;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.ModList;

/** Optional AE2 15.x storage capability, discovered only when installed. No mod dependency. */
final class MeMarketAeIntegration {
    private static final org.slf4j.Logger LOG = LogUtils.getLogger();
    private static volatile Binding binding;
    private static boolean attempted;
    private MeMarketAeIntegration() {}

    private static synchronized Binding binding() {
        if (attempted) return binding;
        attempted = true;
        if (!ModList.get().isLoaded("ae2")) return null;
        try {
            Class<?> api = Class.forName("appeng.api.storage.MEStorage");
            Class<?> caps = Class.forName("appeng.capabilities.Capabilities");
            Class<?> itemKey = Class.forName("appeng.api.stacks.AEItemKey");
            Class<?> key = Class.forName("appeng.api.stacks.AEKey");
            Class<?> counter = Class.forName("appeng.api.stacks.KeyCounter");
            Class<?> action = Class.forName("appeng.api.config.Actionable");
            var capability = (Capability<?>)caps.getField("STORAGE").get(null);
            if (capability == null) return null;
            binding = new Binding(capability, api, itemKey, itemKey.getMethod("of", ItemStack.class),
                    itemKey.getMethod("toStack"), counter.getMethod("add", key, long.class), action.getMethod("isSimulate"));
            LOG.info("ME Market Interface: optional AE2 15.x STORAGE enabled");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException unavailable) {
            LOG.warn("ME Market Interface: optional AE2 STORAGE unavailable; using Forge item handler", unavailable);
        }
        return binding;
    }

    static boolean matches(Capability<?> cap) {
        Binding found = binding();
        return found != null && found.capability() == cap;
    }

    static Object create(MeMarketInterfaceEntity entity) {
        Binding found = binding();
        return found == null ? null : found.create(entity);
    }

    private record Binding(Capability<?> capability, Class<?> api, Class<?> itemKey, Method fromStack,
                           Method toStack, Method add, Method simulate) {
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
                    ItemStack stack;
                    boolean preview;
                    try {
                        stack = (ItemStack)toStack.invoke(args[0]);
                        preview = (boolean)simulate.invoke(args[2]);
                    } catch (ReflectiveOperationException | ClassCastException unavailable) { yield 0L; }
                    yield entity.aeExtract(stack, amount.longValue(), preview);
                }
                case "getAvailableStacks" -> {
                    if (args == null || args.length == 0) yield InvocationHandler.invokeDefault(proxy, method, args);
                    try {
                        for (var entry : entity.availableStacks()) {
                            Object aeKey = fromStack.invoke(null, entry.stack());
                            if (aeKey != null) add.invoke(args[0], aeKey, entry.count());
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
