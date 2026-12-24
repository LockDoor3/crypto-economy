package com.sss.mining;

import com.sss.cryptoeconomy.PortNbt;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** World-wide receipt identity ownership. A copied rig never inherits the source's unpaid work. */
final class MiningIdentity {
    private MiningIdentity(){}
    private static String key(UUID id){return "rig_site_"+id;}
    private static String checkpoint(UUID id){return "rig_"+id;}
    record Binding(UUID id,long sequence,boolean reset,boolean changed,boolean separated){}
    static boolean matches(CompoundTag data,UUID serial,String site){
        var b=data.getCompoundOrEmpty(key(serial));
        return PortNbt.contains(b,"Site",Tag.TAG_STRING)&&site.equals(b.getStringOr("Site",""))&&!b.getBooleanOr("Released",false);
    }
    static Binding bind(CompoundTag data,UUID serial,String site,long sequence,CompoundTag pending,boolean placed){
        var entry=data.getCompoundOrEmpty(key(serial));
        boolean unbound=!data.contains(key(serial));
        boolean same=matches(data,serial,site);
        // Only normal server-side block-item placement can claim a released identity, and
        // only if the lifted item's unpublished production exactly matches the source.
        boolean moved=placed&&entry.getBooleanOr("Released",false)&&PortNbt.contains(entry,"Pending",Tag.TAG_COMPOUND)
                &&entry.getCompoundOrEmpty("Pending").equals(pending);
        UUID id=serial;
        boolean separated=!(unbound||same||moved);
        if(separated){
            int salt=0;
            do {
                id=UUID.nameUUIDFromBytes(("crypto_economy:rig-copy:"+serial+"|"+site+"|"+salt++)
                        .getBytes(StandardCharsets.UTF_8));
            } while(data.contains(key(id))&&!matches(data,id,site));
        }
        boolean changed=!matches(data,id,site);
        if(changed){
            var next=new CompoundTag();next.putString("Site",site);data.put(key(id),next);
        }
        long paidCheckpoint=Math.max(0,data.getLongOr(checkpoint(id),0L));
        // A stale native chunk/item may predate an already accepted sequence. Do not
        // revive its partial period. Replayed copies converge on the same ID/checkpoint.
        // On first migration of an existing paid serial, no saved site proves which old
        // physical rig is the original. Even an equal checkpoint cannot prove its
        // open period belongs to that rig. Keep previous credits, clear that uncertainty.
        boolean reset=separated||sequence<paidCheckpoint||(unbound&&PortNbt.contains(data,checkpoint(serial),Tag.TAG_LONG));
        // For a migrated original that had advanced beyond an accepted receipt (e.g.
        // a rejected due), never move its sequence backwards.
        return new Binding(id,separated?paidCheckpoint:Math.max(paidCheckpoint,Math.max(0,sequence)),reset,changed,separated);
    }
    static boolean release(CompoundTag data,UUID id,String site,CompoundTag pending){
        if(!matches(data,id,site))return false;
        var entry=data.getCompoundOrEmpty(key(id));
        entry.putBoolean("Released",true);entry.put("Pending",pending.copy());return true;
    }
    static boolean canRecord(CompoundTag data,UUID serial,String site,long sequence){
        return matches(data,serial,site)&&sequence>data.getLongOr(checkpoint(serial),0L);
    }
}
