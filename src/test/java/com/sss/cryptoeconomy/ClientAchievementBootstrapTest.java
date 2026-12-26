package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.achievement.AchievementRules;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** No client or player exists: bootstrap-only code must not access their personal reward. */
public final class ClientAchievementBootstrapTest {
    public static void main(String[] args)throws Exception{
        if(AchievementClientState.enabled()||AchievementClientState.hasNetherite(AchievementRules.Category.REALTY))throw new AssertionError("Early client state exposed reward");
        // Simulate a reply that arrives after two 40-tick retries, then late duplicates on a reopened screen.
        var request=AchievementClientState.expect(null);
        for(int i=0;i<2;i++)if(!request.equals(AchievementClientState.expect(request)))throw new AssertionError("slow request lost its nonce");
        var expected=new AchievementProgress.Snapshot(1,AchievementRules.Stats.empty(),false);
        var other=new AchievementProgress.Snapshot(0,AchievementRules.Stats.empty(),true);
        AchievementClientState.accept(new AchievementWire.Reply(request,expected));
        AchievementClientState.accept(new AchievementWire.Reply(java.util.UUID.randomUUID(),other));
        AchievementClientState.accept(new AchievementWire.Reply(request,other));
        if(AchievementClientState.take(request)!=expected||AchievementClientState.take(request)!=null)throw new AssertionError("lost delayed response or repeated consumption");
        var closed=AchievementClientState.expect(null);
        var reopened=AchievementClientState.expect(null);
        AchievementClientState.accept(new AchievementWire.Reply(reopened,expected));
        AchievementClientState.accept(new AchievementWire.Reply(closed,other));
        if(AchievementClientState.take(closed)!=null||AchievementClientState.take(reopened)!=expected)throw new AssertionError("stale screen displaced current response");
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