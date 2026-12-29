package com.sss.mining;

import com.sss.cryptoeconomy.PortNbt;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** The local configuration-card payload and only values that it can transfer. */
final class RigConfigData {
    static final String TAG="MiningConfiguration";
    private static final int SCHEMA=1;

    enum Kind {
        BASIC("basic_mining_rig"), SERVER("server_mining_rig"), ASIC("asic_rock");
        private final String path;
        Kind(String path){this.path=path;}
        String descriptionId(){return "block."+MiningIds.ID+"."+path;}
        static Kind read(String path){
            for(var kind:values())if(kind.path.equals(path))return kind;
            return null;
        }
    }

    record Settings(Kind kind,int mode,boolean publicAccess,int coin,UUID recipient,String name,Boolean enabled){
        boolean valid(int coinCount){
            return kind!=null&&mode>=0&&mode<=2&&coin>=0&&coin<coinCount&&name!=null&&name.length()<=16;
        }
        // null means a legacy card that did not record the power switch.
        boolean enabledOr(boolean current){return enabled==null?current:enabled;}
        CompoundTag encode(){
            var out=new CompoundTag();
            out.putInt("Version",SCHEMA);
            out.putString("Block",kind.path);
            out.putInt("Redstone",mode);
            out.putBoolean("Public",publicAccess);
            out.putInt("Coin",coin);
            out.putString("Name",name);
            if(enabled!=null)out.putBoolean("On",enabled);
            if(recipient!=null)PortNbt.putUuid(out,"Recipient",recipient);
            return out;
        }
    }

    private RigConfigData(){}

    static Settings read(CompoundTag raw,int coinCount){
        if(raw==null||!PortNbt.contains(raw,"Version",Tag.TAG_INT)||raw.getIntOr("Version",0)!=SCHEMA
                ||!PortNbt.contains(raw,"Block",Tag.TAG_STRING)||!PortNbt.contains(raw,"Redstone",Tag.TAG_INT)
                ||!PortNbt.contains(raw,"Coin",Tag.TAG_INT)||!PortNbt.contains(raw,"Name",Tag.TAG_STRING)
                ||!PortNbt.contains(raw,"Public",Tag.TAG_BYTE)||raw.getByteOr("Public",(byte)0)<0||raw.getByteOr("Public",(byte)0)>1
                ||raw.contains("On")&&(!PortNbt.contains(raw,"On",Tag.TAG_BYTE)||raw.getByteOr("On",(byte)0)<0||raw.getByteOr("On",(byte)0)>1)
                ||raw.contains("Recipient")&&!PortNbt.hasUuid(raw,"Recipient"))return null;
        var settings=new Settings(Kind.read(raw.getStringOr("Block","")),raw.getIntOr("Redstone",0),
                raw.getBooleanOr("Public",false),raw.getIntOr("Coin",0),PortNbt.hasUuid(raw,"Recipient")?PortNbt.uuid(raw,"Recipient"):null,
                raw.getStringOr("Name",""),raw.contains("On")?raw.getBooleanOr("On",false):null);
        return settings.valid(coinCount)?settings:null;
    }
}
