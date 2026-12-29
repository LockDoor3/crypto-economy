package com.sss.mining;

import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;

public final class RigConfigDataTest {
    public static void main(String[] args) {
        final int coins=9;
        var recipient=new UUID(12,34);
        check(RigConfigData.read(null,coins)==null,"No data must be blank");
        check(RigConfigData.read(new CompoundTag(),coins)==null,"Empty payload must be blank");
        for(var kind:RigConfigData.Kind.values()){
            var settings=new RigConfigData.Settings(kind,2,true,8,recipient,"Dev",true);
            var stored=settings.encode();
            check(stored.getAllKeys().equals(Set.of("Version","Block","Redstone","Public","Coin","Recipient","Name","On")),
                    "Stored settings include non-configuration fields");
            check(settings.equals(RigConfigData.read(stored,coins)),"Valid configuration must roundtrip");
            check(kind.descriptionId().startsWith("block.crypto_economy."),"Source must have a local block label");
            for(boolean enabled:new boolean[]{false,true}){
                var data=new RigConfigData.Settings(kind,1,false,0,recipient,"Dev",enabled);
                var decoded=RigConfigData.read(data.encode(),coins);
                check(data.equals(decoded),"Both switch states must roundtrip");
                check(decoded.enabledOr(!enabled)==enabled&&decoded.enabledOr(enabled)==enabled,"Copied switch must override either destination");
            }
            var legacy=stored.copy();
            legacy.remove("On");
            var old=RigConfigData.read(legacy,coins);
            check(old!=null&&old.enabled()==null,"Legacy card remains valid without On");
            check(!old.enabledOr(false)&&old.enabledOr(true),"Legacy card preserves either destination state");
            check(!old.encode().contains("On"),"Legacy reserialization must not manufacture a switch state");
            for(byte invalid:new byte[]{-1,2,127}){
                var malformed=stored.copy();malformed.putByte("On",invalid);
                check(RigConfigData.read(malformed,coins)==null,"Invalid switch byte must reject the card");
            }
            var wrongType=stored.copy();wrongType.putInt("On",1);
            check(RigConfigData.read(wrongType,coins)==null,"Wrong switch type must reject the card");
            wrongType=stored.copy();wrongType.putString("On","true");
            check(RigConfigData.read(wrongType,coins)==null,"Text switch must reject the card");
            var bad=stored.copy();
            bad.putString("Block","other_rig");
            check(RigConfigData.read(bad,coins)==null,"Unknown block kind must be blank");
            bad=stored.copy();
            bad.putInt("Redstone",3);
            check(RigConfigData.read(bad,coins)==null,"Invalid redstone mode must be blank");
            bad=stored.copy();
            bad.putInt("Coin",coins);
            check(RigConfigData.read(bad,coins)==null,"Invalid coin must be blank");
            bad=stored.copy();
            bad.putString("Recipient",recipient.toString());
            check(RigConfigData.read(bad,coins)==null,"Invalid UUID payload must be blank");
            bad=stored.copy();
            bad.putByte("Public",(byte)2);
            check(RigConfigData.read(bad,coins)==null,"Invalid security flag must be blank");
            bad=stored.copy();
            bad.remove("Name");
            check(RigConfigData.read(bad,coins)==null,"Partial payload must be blank");
        }
        var noRecipient=new RigConfigData.Settings(RigConfigData.Kind.BASIC,0,false,0,null,"",false);
        check(!noRecipient.encode().contains("Recipient"),"Unassigned recipient gets no placeholder ID");
        check(noRecipient.equals(RigConfigData.read(noRecipient.encode(),coins)),
                "Unassigned recipient is safe to transfer");
        System.out.println("PASS: Configuration cards preserve true/false, legacy switch, strict validation and type-specific settings.");
    }
    private static void check(boolean passed,String error){
        if(!passed)throw new AssertionError(error);
    }
}
