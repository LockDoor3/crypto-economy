package com.sss.mining;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.sss.cryptoeconomy.MiningPayoutSettings;
import com.sss.cryptoeconomy.UnifiedConfig;
import java.math.BigDecimal;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.common.ModConfigSpec;

/** In-memory server settings and the real saved claim envelope, including an OFF-state save/reload. */
public final class MiningServerSuspensionTest {
    private static void check(boolean yes,String reason){if(!yes)throw new AssertionError(reason);}
    private static Claims load(CompoundTag t)throws Exception{
        var ctor=Claims.class.getDeclaredConstructor(CompoundTag.class);ctor.setAccessible(true);return ctor.newInstance(t);
    }
    public static void main(String[] args)throws Exception{
        com.sss.cryptoeconomy.realty.PortRealtyBootstrap.prepare();
        net.minecraft.SharedConstants.tryDetectVersion();
        var boot=net.minecraft.server.Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        net.minecraft.core.registries.BuiltInRegistries.bootStrap();
        Rules.contribute();MiningPayoutSettings.enabled();
        var spec=UnifiedConfig.serverBuilder().build();var field=UnifiedConfig.class.getDeclaredField("serverSpec");
        field.setAccessible(true);field.set(null,spec);var config=CommentedConfig.inMemory();MiningTestConfig.load(spec,config);
        var owner=UUID.randomUUID();var root=new CompoundTag();var a=new CompoundTag();a.putBoolean("MinuteSchema",true);
        a.putLong("MinuteStarted",100);a.putString("BTC","4");a.putString("Ready_BTC","3");a.putString("Paid_BTC","2");
        var minute=new CompoundTag();minute.putString("BTC","1");a.put("MinuteCoins",minute);root.put(owner.toString(),a);
        var claims=load(root);
        check(Rig.idleState(false,true)==0&&Rig.idleState(true,true)<0,"manual switch remains independent");
        var rate=Rules.rate(0);
        MiningPayoutSettings.save(new BigDecimal("2"),false,()->{});
        check(Rig.idleState(true,MiningPayoutSettings.enabled())==8&&Rig.idleState(false,false)==0&&Rules.rate(0).signum()==0,"no production or forecast while off");
        check(!claims.payoutClock(400,false)&&claims.view(owner,10000).getIntOr("MinuteSeconds",0)==45,"frozen at fifteen seconds");
        var before=claims.save(new CompoundTag(),null);var restored=load(before.copy());
        check(!restored.payoutClock(80000,false)&&before.equals(restored.save(new CompoundTag(),null)),"a restart while off doesn't advance payloads");
        check(restored.pending(owner,"BTC")&&restored.outstandingSupply().size()==1,"existing supply reservations survive");
        MiningPayoutSettings.save(null,true,()->{});
        check(restored.payoutClock(80020,true)&&restored.view(owner,80020).getIntOr("MinuteSeconds",0)==45,"open minute resumes at exact remaining delay");
        check(Rules.rate(0).compareTo(rate.multiply(BigDecimal.valueOf(2)))==0,"only newly produced rate doubles");
        var resumed=restored.save(new CompoundTag(),null).getCompoundOrEmpty(owner.toString());
        check(resumed.getStringOr("BTC","").equals("4")&&resumed.getStringOr("Ready_BTC","").equals("3")
            &&resumed.getStringOr("Paid_BTC","").equals("2")&&resumed.getCompoundOrEmpty("MinuteCoins").equals(minute),"old amounts preserved verbatim");
        check(restored.payoutClock(80021,true)&&restored.view(owner,80620).getIntOr("MinuteSeconds",0)==15,"no double clock shift");
        System.out.println("PASS: user switch, policy pause, saved open minute, ready/paid and outstanding, restart and one-time resume.");
    }
}
