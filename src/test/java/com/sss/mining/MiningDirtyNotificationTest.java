package com.sss.mining;

import org.objectweb.asm.*;
import java.util.*;
import java.io.*;

/** Verifies the two native Minecraft save paths and the mining call-site boundaries. */
public final class MiningDirtyNotificationTest {
    private static final String P="com/sss/mining/";
    private static final String LEVEL="net/minecraft/world/level/Level";
    private static final String BE="net/minecraft/world/level/block/entity/BlockEntity";
    private static void check(boolean yes,String reason){if(!yes)throw new AssertionError(reason);}
    private static Map<String,Set<String>> methods(String owner)throws IOException{
        var all=new HashMap<String,Set<String>>();
        try(var in=MiningDirtyNotificationTest.class.getClassLoader().getResourceAsStream(owner+".class")){
            if(in==null)throw new IOException(owner);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9){
                @Override public MethodVisitor visitMethod(int access,String name,String desc,String sig,String[] ex){
                    var calls=new HashSet<String>();all.put(name+desc,calls);
                    return new MethodVisitor(Opcodes.ASM9){
                        @Override public void visitMethodInsn(int op,String host,String called,String d,boolean itf){calls.add(host+"."+called+d);}
                    };
                }
            },ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
        }
        return all;
    }
    private static boolean invokes(Set<String> calls,String name){return calls!=null&&calls.stream().anyMatch(s->s.contains("."+name+"("));}
    public static void main(String[] args)throws Exception{
        var nativeChanged=methods(BE).get("setChanged(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V");
        check(invokes(nativeChanged,"blockEntityChanged")&&invokes(nativeChanged,"updateNeighbourForOutputSignal"),"native dirty path changed");
        check(invokes(methods(LEVEL).get("blockEntityChanged(Lnet/minecraft/core/BlockPos;)V"),"markUnsaved"),"routine path must mark chunk unsaved");
        for(String rack:List.of("Rack","ServerRack")){
            var methods=methods(P+rack);
            check(methods.keySet().stream().noneMatch(n->n.startsWith("hasAnalogOutputSignal(")||n.startsWith("getAnalogOutputSignal(")),"rack now implements analog output: "+rack);
        }
        var rig=methods(P+"Rig");
        var routine=rig.get("markProgressDirty()V");
        check(invokes(routine,"hasAnalogOutputSignal")&&invokes(routine,"blockEntityChanged")&&invokes(routine,"setChanged"),"routine dirty only bypasses redundant neighbor updates when no analog output exists");
        var tick=rig.get("tick()V");
        check(invokes(tick,"markProgressDirty")&&invokes(tick,"setChanged")&&invokes(tick,"changed")&&invokes(tick,"settle"),"tick must retain visible transition, exhaustion and settlement paths");
        for(String method:List.of("changed()V","settle()V","installTick()V"))
            check(invokes(rig.get(method),"setChanged"),"full notification retained "+method);
        var feed=methods(P+"Ports$2").get("insert(ILnet/neoforged/neoforge/transfer/transaction/TransactionContext;)I");
        check(invokes(feed,"updateSnapshots")&&!invokes(feed,"setChanged")&&!invokes(feed,"markProgressDirty"),"uncommitted energy transfer only journals");
        var commit=methods(P+"Ports$1").get("onRootCommit(Ljava/lang/Integer;)V");
        check(invokes(commit,"markProgressDirty")&&!invokes(commit,"setChanged"),"committed energy receipt uses routine dirty path");
        check(invokes(methods(P+"RigSlots").get("onContentsChanged(ILnet/minecraft/world/item/ItemStack;)V"),"changed"),"inventory keeps full notification");
        System.out.println("PASS: actual native chunk-dirty semantics, no analog override, guarded progress path and existing full-notification call sites.");
    }
}
