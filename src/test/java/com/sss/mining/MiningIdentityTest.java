package com.sss.mining;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;

public final class MiningIdentityTest {
    private static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
    private static CompoundTag work(long sequence,String value){
        var t=new CompoundTag();t.putLong("Seq",sequence);t.putString("Work",value);t.putInt("Ticks",80);
        t.putString("Kind","server");return t;
    }
    private static String site(int n){return "minecraft:overworld|"+n+"|server";}
    private static UUID original(){return UUID.fromString("64bfa382-b9cb-4fa2-8639-9da172c9cde0");}
    public static void main(String[] args){
        copies();restarts();move();stale();production();
        System.out.println("Five identity regression groups passed: 505 copies, distinct dimensions/restart, verified move, stale receipts, exact 100/504 rig yield.");
    }
    private static void copies(){
        var data=new CompoundTag();UUID old=original();
        data.putLong("rig_"+old,6);
        var all=new HashSet<UUID>();
        for(int i=0;i<505;i++){
            var r=MiningIdentity.bind(data,old,site(i),i<441?4:6,work(4,"2500000"),false);
            check(all.add(r.id()),"each physical rig gets an independent receipt stream");
            check(r.reset(),"legacy stale sequence or copied partial period must be cleared");
            check(r.separated()==(i!=0),"only one original");
            long next=r.sequence()+1;
            check(MiningIdentity.canRecord(data,r.id(),site(i),next),"new production accepted");
            data.putLong("rig_"+r.id(),next);
            check(!MiningIdentity.canRecord(data,r.id(),site(i),next),"same receipt rejected");
        }
        check(all.size()==505&&data.getLongOr("rig_"+old,0L)==7,"all 505 independently accrue without historical sequence reset");
        check(!MiningIdentity.canRecord(data,old,site(5),7),"wrong physical owner cannot submit receipt");
    }
    private static void restarts(){
        UUID old=original();var data=new CompoundTag();
        MiningIdentity.bind(data,old,site(10),0,work(0,"0"),false);
        var clone=MiningIdentity.bind(data,old,"minecraft:the_nether|10|server",0,work(0,"5"),false);
        check(clone.separated()&&clone.reset(),"same XYZ different dimension is distinct");
        data.putLong("rig_"+clone.id(),8);
        data=data.copy(); // NBT reload preserves authority
        var restored=MiningIdentity.bind(data,clone.id(),"minecraft:the_nether|10|server",8,work(8,"12"),false);
        check(!restored.reset()&&!restored.changed()&&restored.id().equals(clone.id()),"restart preserves valid pending period");
        var oldNative=MiningIdentity.bind(data,old,"minecraft:the_nether|10|server",0,work(0,"5"),false);
        check(oldNative.id().equals(clone.id())&&oldNative.sequence()==8&&oldNative.reset(),"crash between ID binding and native chunk save recovers same ID, no old work");
    }
    private static void move(){
        var data=new CompoundTag();UUID old=original();var evidence=work(7,"12345");
        MiningIdentity.bind(data,old,site(1),7,evidence,false);data.putLong("rig_"+old,7);
        check(!MiningIdentity.release(data,old,site(2),evidence),"a copied block cannot release the source");
        check(MiningIdentity.release(data,old,site(1),evidence),"remove actual block");
        var tampered=MiningIdentity.bind(data,old,site(3),7,work(7,"999999"),true);
        check(tampered.reset()&&!tampered.id().equals(old),"altered partial work cannot consume release");
        var editor=MiningIdentity.bind(data,old,site(4),7,evidence,false);
        check(editor.reset()&&!editor.id().equals(old),"plain editor copy cannot consume a release");
        var moved=MiningIdentity.bind(data,old,site(5),7,evidence,true);
        check(moved.id().equals(old)&&!moved.reset()&&moved.sequence()==7,"normal move preserves earned unpublished work");
        var repeat=MiningIdentity.bind(data,old,site(6),7,evidence,true);
        check(repeat.reset()&&!repeat.id().equals(old),"release consumed exactly once");
        check(!MiningIdentity.canRecord(data,old,site(1),8),"old location can't claim");
        check(MiningIdentity.canRecord(data,old,site(5),8),"new location may claim");
        var reopened=data.copy();
        check(!MiningIdentity.bind(reopened,old,site(5),7,evidence,false).reset(),"moved identity survives reload");
        check(MiningIdentity.release(reopened,editor.id(),site(4),work(0,"0")),"copy can itself move");
        var movedCopy=MiningIdentity.bind(reopened,editor.id(),site(7),0,work(0,"0"),true);
        var copyAtOldSite=MiningIdentity.bind(reopened,old,site(4),7,evidence,false);
        check(movedCopy.id().equals(editor.id())&&!copyAtOldSite.id().equals(editor.id()),"do not steal deterministic ID after its legitimate move");
    }
    private static void stale(){
        var data=new CompoundTag();var id=original();data.putLong("rig_"+id,19);
        var binding=MiningIdentity.bind(data,id,site(20),8,work(8,"400"),false);
        check(binding.sequence()==19&&binding.reset(),"old saved sequence cannot replay production");
        check(!MiningIdentity.canRecord(data,id,site(20),19),"paid checkpoint not replayed");
        check(MiningIdentity.canRecord(data,id,site(20),20),"next real interval accepted");
        check(!MiningIdentity.canRecord(data,id,site(21),20),"other coordinate does not own receipt");
        var equal=new CompoundTag();equal.putLong("rig_"+id,19);
        var firstCopy=MiningIdentity.bind(equal,id,site(21),19,work(19,"9000"),false);
        check(firstCopy.reset()&&firstCopy.sequence()==19,"first legacy copy with equal sequence cannot retain unverified pending work");
        var ahead=new CompoundTag();ahead.putLong("rig_"+id,19);
        check(MiningIdentity.bind(ahead,id,site(22),25,work(25,"9000"),false).sequence()==25,"migration does not decrease uncredited sequence");
        var fresh=MiningIdentity.bind(new CompoundTag(),id,site(23),0,work(0,"99"),false);
        check(!fresh.reset(),"a new unbound identity without earlier receipts retains its first period");
    }
    private static void production(){
        long hash100=6L*729*292;
        var rate=new BigDecimal("4000");
        var ten=Yield.hourly(rate,hash100).divide(BigDecimal.valueOf(360));
        check(ten.compareTo(new BigDecimal("4434.75"))==0,"actual 96-speed six cassette rig");
        check(ten.multiply(BigDecimal.valueOf(100)).compareTo(new BigDecimal("443475"))==0,"100 rig yield");
        check(ten.multiply(BigDecimal.valueOf(504)).compareTo(new BigDecimal("2235114"))==0,"504 powered rigs");
    }
}
