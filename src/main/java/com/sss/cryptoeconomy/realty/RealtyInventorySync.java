package com.sss.cryptoeconomy.realty;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.world.entity.player.Inventory;

/** Server-authoritative vanilla player's inventory updates, independent of the current menu's slots. */
final class RealtyInventorySync {
    private RealtyInventorySync() {}

    static int[] counts(Inventory inventory) {
        int[] counts=new int[inventory.getContainerSize()];
        for(int i=0;i<counts.length;i++)counts[i]=inventory.getItem(i).getCount();
        return counts;
    }

    /** Reservation only shrinks stacks. Vanilla container -2 updates raw Inventory indices
     * even if the notebook menu has no inventory slots.
     */
    static List<ClientboundContainerSetSlotPacket> changed(Inventory inventory,int[] before) {
        var packets=new ArrayList<ClientboundContainerSetSlotPacket>();
        for(int i=0;i<before.length;i++){
            var stack=inventory.getItem(i);
            if(stack.getCount()!=before[i])
                packets.add(new ClientboundContainerSetSlotPacket(-2,0,i,stack.copy()));
        }
        return packets;
    }
}
