package com.sss.cryptoeconomy.realty;

import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Simulated server and client inventories; vanilla -2 packet addresses the raw inventory. */
public final class RealtyInventorySyncTest {
    public static void main(String[] args) throws Exception {
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        var field=Bootstrap.class.getDeclaredField("isBootstrapped");field.setAccessible(true);field.setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var server=new Inventory(null,new net.minecraft.world.entity.EntityEquipment());
        var client=new Inventory(null,new net.minecraft.world.entity.EntityEquipment());
        var data=new CompoundTag();
        var slab=Items.STONE_BRICK_SLAB;
        server.setItem(14,new ItemStack(slab,64));
        server.setItem(5,new ItemStack(Items.DIRT,37));
        client.setItem(14,server.getItem(14).copy());
        client.setItem(5,server.getItem(5).copy());
        var before=RealtyInventorySync.counts(server);
        check(RealtyInventoryMaterials.deposit(server,slab,data,52)==52,"52 removed on the server");
        check(RealtyInventoryMaterials.reserved(data,slab)==52&&server.getItem(14).getCount()==12,"server debit and reserve exact");
        var packets=RealtyInventorySync.changed(server,before);
        check(packets.size()==1,"only the changed slot is synchronized");
        var packet=packets.get(0);
        check(packet.getContainerId()==-2&&packet.getSlot()==14&&packet.getItem().getCount()==12,
                "vanilla raw inventory target, independent of menu");
        client.setItem(packet.getSlot(),packet.getItem().copy());
        check(client.getItem(14).getCount()==12&&client.getItem(5).getCount()==37,"client immediately matches server");
        before=RealtyInventorySync.counts(server);
        // Build consumes wallet reserve, not items a second time.
        UUID order=UUID.randomUUID();
        RealtyInventoryMaterials.consumeReserved(slab,data,order,0,2);
        RealtyInventoryMaterials.consumeReserved(slab,data,order,0,2);
        check(RealtyInventoryMaterials.reserved(data,slab)==50&&server.getItem(14).getCount()==12
                &&RealtyInventorySync.changed(server,before).isEmpty(),"placement and replay do not touch inventory or send updates");
        // Across main inventory and off-hand, empty stacks also receive the correct raw slots.
        server.setItem(0,new ItemStack(slab,10));server.setItem(40,new ItemStack(slab,4));
        before=RealtyInventorySync.counts(server);
        check(RealtyInventoryMaterials.deposit(server,slab,data,26)==26,"exact multi-slot debit");
        packets=RealtyInventorySync.changed(server,before);
        check(packets.size()==3&&packets.get(0).getSlot()==0&&packets.get(1).getSlot()==14&&packets.get(2).getSlot()==40
                &&packets.stream().allMatch(p->p.getContainerId()==-2&&p.getItem().isEmpty()),"clear every changed slot including off hand");
        check(RealtyInventorySync.changed(server,RealtyInventorySync.counts(server)).isEmpty(),"no redundant packets");
        System.out.println("64 -> 12 immediately, exact changed slots, empty/offhand, no second debit or redundant packets passed.");
    }
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
}
