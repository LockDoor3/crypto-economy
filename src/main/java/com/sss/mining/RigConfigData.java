package com.sss.mining;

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
            if(recipient!=null)out.putUUID("Recipient",recipient);
            return out;
        }
    }

    private RigConfigData(){}

    static Settings read(CompoundTag raw,int coinCount){
        if(raw==null||!raw.contains("Version",Tag.TAG_INT)||raw.getInt("Version")!=SCHEMA
                ||!raw.contains("Block",Tag.TAG_STRING)||!raw.contains("Redstone",Tag.TAG_INT)
                ||!raw.contains("Coin",Tag.TAG_INT)||!raw.contains("Name",Tag.TAG_STRING)
                ||!raw.contains("Public",Tag.TAG_BYTE)||raw.getByte("Public")<0||raw.getByte("Public")>1
                ||raw.contains("On")&&(!raw.contains("On",Tag.TAG_BYTE)||raw.getByte("On")<0||raw.getByte("On")>1)
                ||raw.contains("Recipient")&&!raw.hasUUID("Recipient"))return null;
        var settings=new Settings(Kind.read(raw.getString("Block")),raw.getInt("Redstone"),
                raw.getBoolean("Public"),raw.getInt("Coin"),raw.hasUUID("Recipient")?raw.getUUID("Recipient"):null,
                raw.getString("Name"),raw.contains("On")?raw.getBoolean("On"):null);
        return settings.valid(coinCount)?settings:null;
    }
}
