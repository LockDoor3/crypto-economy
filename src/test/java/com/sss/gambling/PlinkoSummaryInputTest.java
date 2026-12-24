package com.sss.gambling;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** Tests the real click policy; purchases never fall through and result dismissal has no settlement side effect. */
public final class PlinkoSummaryInputTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        int checks=0;
        for(int mask=0;mask<32;mask++)for(int button=0;button<3;button++){
            boolean closing=(mask&1)!=0,purchase=(mask&2)!=0,visible=(mask&4)!=0,result=(mask&8)!=0,hit=(mask&16)!=0;
            int[] consulted={0};
            boolean allowed=GamblingScreen.canDismissPlinkoSummary(closing,purchase,visible,result,button,()->{consulted[0]++;return hit;});
            boolean candidate=!closing&&!purchase&&visible&&!result&&button==0;
            check(allowed==(candidate&&hit),"only an exposed enabled control dismisses a settled result");
            check(consulted[0]==(candidate?1:0),"no hit tests on purchase or covered/invalid input");checks+=2;
        }
        var node=new ClassNode();try(var in=PlinkoSummaryInputTest.class.getResourceAsStream("/com/sss/gambling/GamblingScreen.class")){new ClassReader(in).accept(node,0);}
        var handler=node.methods.stream().filter(m->m.name.equals("mouseClicked")&&m.desc.equals("(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z")).findFirst().orElseThrow();
        int dismiss=-1,dialog=-1,delegate=-1,i=0;
        for(var ins:handler.instructions){if(ins instanceof MethodInsnNode call){
            if(call.name.equals("dismissPlinkoForControl"))dismiss=i;
            if(call.name.equals("clickPlinkoDialog"))dialog=i;
            if(call.name.equals("mouseClicked")&&call.owner.equals("net/minecraft/client/gui/screens/Screen"))delegate=i;
        }i++;}
        check(dismiss>=0&&dialog>dismiss&&delegate>dialog,"native handler dismisses before forwarding the original click");
        var helper=node.methods.stream().filter(m->m.name.equals("dismissPlinkoForControl")).findFirst().orElseThrow();
        int closes=0,refreshes=0;
        for(var ins:helper.instructions)if(ins instanceof MethodInsnNode call){
            if(call.name.equals("closeSummary"))closes++;
            if(call.name.equals("updatePlay"))refreshes++;
            check(!call.name.equals("dispatch")&&!call.name.equals("sendPlinko")&&!call.name.equals("clickPlinkoDialog"),"dismissal must not place or settle a wager");
        }
        check(closes==1&&refreshes==1,"one local result close and control refresh");
        System.out.println("Plinko summary input PASS: "+checks+" guard checks, actual click routing, no transaction side effect.");
    }
}
