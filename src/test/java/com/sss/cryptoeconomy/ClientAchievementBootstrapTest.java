package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.achievement.AchievementRules;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** No client or player exists: bootstrap-only code must not access their personal reward. */
public final class ClientAchievementBootstrapTest {
    public static void main(String[] args)throws Exception{
        if(AchievementClientState.enabled()||AchievementClientState.hasNetherite(AchievementRules.Category.REALTY))throw new AssertionError("Early client state exposed reward");
        var node=new ClassNode();try(var in=ClientAchievementBootstrapTest.class.getResourceAsStream("/com/sss/cryptoeconomy/realty/RealtyPlacementScreen.class")){new ClassReader(in).accept(node,0);}
        int calls=0;
        for(var method:node.methods)for(var ins:method.instructions)if(ins instanceof MethodInsnNode call&&call.owner.endsWith("/RealtySpeed")&&call.name.equals("clientCents")){
            if(!java.util.Set.of("speedPrice","materialLaborRate","speedCardPrice").contains(method.name))throw new AssertionError("Client perk used during early init: "+method.name);
            calls++;
        }
        if(calls!=3)throw new AssertionError("Missing runtime tariff routes");
        System.out.println("ClientAchievementBootstrapTest PASS: early state safe, runtime-only personal tariffs");
    }
}