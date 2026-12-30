package com.sss.cryptoexchange.economy;

import net.minecraft.server.MinecraftServer;

/** Republish the active main balance to HUD observers after a durable membership/settings change. */
public final class TeamExchangeBalances {
    private TeamExchangeBalances(){}
    public static void refresh(MinecraftServer server){
        var world=EconomyLifecycle.get(server);
        if(world!=null)world.submit(ledger->{world.hudFeed.sampleAll(ledger);return null;});
    }
}
