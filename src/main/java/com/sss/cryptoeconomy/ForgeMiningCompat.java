package com.sss.cryptoeconomy;

import java.lang.reflect.Method;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

/** The oldest Forge 47 event exposes no action; enforce mining protection on all packets there.
 * Newer Forge exposes an Action enum, preserving the original START-only behavior. */
final class ForgeMiningCompat {
    private static final Method GET_ACTION = findAction();
    private ForgeMiningCompat() {}
    private static Method findAction() {
        try { return PlayerInteractEvent.LeftClickBlock.class.getMethod("getAction"); }
        catch (NoSuchMethodException absent) { return null; }
    }
    static boolean isStart(PlayerInteractEvent.LeftClickBlock event) {
        if (GET_ACTION == null) return true;
        try { return GET_ACTION.invoke(event) instanceof Enum<?> action && action.name().equals("START"); }
        catch (ReflectiveOperationException error) { return true; } // Never skip the owner check on an unknown API.
    }
}
