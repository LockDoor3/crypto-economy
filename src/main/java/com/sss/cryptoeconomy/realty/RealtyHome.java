package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.LaptopOrigin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;

/** Restores an attached launcher only while its exact container and server origin are still valid. */
final class RealtyHome {
    private RealtyHome() {}

    static void attached(Minecraft client, Screen launcher) {
        if(client==null)return;
        var leaving=client.gui.screen();
        var player=client.player;
        var server=client.getSingleplayerServer();
        if(RealtyRemoteClient.multiplayer()&&player!=null&&launcher instanceof MenuAccess<?> a&&player.containerMenu==a.getMenu()){
            client.gui.setScreen(launcher);return; // exact server container is still open; server validates subsequent actions
        }
        if(player==null||server==null||!(launcher instanceof MenuAccess<?> access)
                ||player.containerMenu!=access.getMenu()){
            client.gui.setScreen(null);
            return;
        }
        var owner=player.getUUID();
        int menuId=access.getMenu().containerId;
        server.submit(()->{
            var viewer=server.getPlayerList().getPlayer(owner);
            return viewer!=null&&viewer.containerMenu.containerId==menuId&&LaptopOrigin.captureRealty(viewer)!=null;
        }).whenComplete((valid,error)->client.execute(()->{
            if(client.gui.screen()!=leaving||client.player!=player)return;
            if(error==null&&Boolean.TRUE.equals(valid)&&player.containerMenu==access.getMenu())client.gui.setScreen(launcher);
            else {player.closeContainer();client.gui.setScreen(null);}
        }));
    }
}
