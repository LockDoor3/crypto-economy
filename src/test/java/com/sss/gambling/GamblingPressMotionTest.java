package com.sss.gambling;

import com.mojang.blaze3d.platform.InputConstants;
import com.sss.cryptoeconomy.client.GuiInput;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** No world, client instance, account or game action. Assert one native button callback and
 * the complete visual trajectory through the real sidebar replacement wiring. */
public final class GamblingPressMotionTest {
    private static int checks;
    private static void must(boolean v,String info){checks++;if(!v)throw new AssertionError(info);}
    private static void standard(){
        // Identical 46 ms exponential smoothing and 70 ms hold to the Shop's EconomyStyle.Motion.
        for(int frameInterval:new int[]{1,4,8,11,16,33,50,80}){
            var motion=new GamblingPressMotion(0);motion.press(0,false);
            float reference=0;long frame=0;boolean releasing=false;
            for(long now=frameInterval;now<=1000;now+=frameInterval){
                float dt=(float)-Math.expm1(-(now-frame)/46d);
                float next=reference+((now<70?1f:0f)-reference)*dt;
                float result=motion.update(now,false);
                must(result==next,"standard button curve");
                if(now>=70){
                    must(result<=reference,"ordinary press has one release");
                    releasing=true;
                }else must(result>=reference,"ordinary press has one attack");
                reference=next;frame=now;
            }
            must(releasing&&reference<1e-6f,"standard press settles");
        }
    }
    private static void navigation(){
        for(boolean mouse:new boolean[]{false,true})for(boolean heldAfter:new boolean[]{false,true})
            for(int frameInterval:new int[]{1,4,8,11,16,25,33,50,85,110})
                for(int rebuildAt:new int[]{85,100,125,170,250,450}){
                    var motion=new GamblingPressMotion(0);motion.press(0,mouse);
                    long t=0;float last=motion.update(0,true);
                    for(;t<rebuildAt;t+=frameInterval){
                        motion.held(mouse,mouse,t);
                        must(motion.update(t,true)==1f,"queued action stays down");
                    }
                    t=rebuildAt;
                    var rebuilt=new GamblingPressMotion(t);rebuilt.inherit(motion);
                    for(;t<=rebuildAt+1000;t+=frameInterval){
                        // No secondary held-hover entrance on the replacement widget.
                        // A physical keyboard activation with an unrelated mouse gesture is
                        // not simulated as the same original press.
                        rebuilt.held(mouse,mouse&&heldAfter,t);
                        float v=rebuilt.update(t,false);
                        must(v<=last,"release is monotonic across rebuild; no second dip");
                        last=v;
                    }
                    must(last<1e-6,"replacement fully releases even while still holding");
                }
        var a=new GamblingPressMotion(0);
        // Actual held-entry feedback remains available for moving between nav tiles while
        // holding the mouse. Neither branch dispatches an action.
        a.held(false,true,1);must(a.update(1,false)==0,"outside");
        a.held(true,true,10);must(a.update(30,false)>0,"first held hover");
        float released=a.update(200,false);
        a.held(true,true,250);must(a.update(260,false)<=released,"holding tab does not repeat");
        a.held(false,true,300);a.held(true,true,320);
        must(a.update(340,false)>released,"re-enter can pulse once");
        a.held(true,false,360);a.press(500,true);
        must(a.update(520,false)>0,"a later real physical click is independent");
    }
    private static void nativeButton()throws Exception{
        var field=GamblingButton.class.getDeclaredField("pressMotion");field.setAccessible(true);
        var count=new AtomicInteger();
        var key=new KeyEvent(InputConstants.KEY_RETURN,0,0);
        for(int type=0;type<12;type++){
            var original=new GamblingButton(0,0,60,20,Component.literal("test"),false,b->count.incrementAndGet());
            original.enableHeldHoverPulse();original.setIcon(type);
            int before=count.get();
            original.onPress(GuiInput.leftClick(8,8));must(count.get()==before+1,"native mouse action exactly once");
            original.onPress(key);must(count.get()==before+2,"native keyboard action exactly once");
            // Internal held mouse observations and inheritance must not invoke the action.
            original.updateHeldHoverPulse(8,8,true,100);
            var replacement=new GamblingButton(0,0,60,20,Component.literal("test"),true,b->count.incrementAndGet());
            replacement.enableHeldHoverPulse();replacement.inheritPress(original);
            replacement.updateHeldHoverPulse(8,8,true,185);
            must(count.get()==before+2,"replacement/held cannot call the action");
        }
        var blocked=new GamblingButton(0,0,60,20,Component.literal("test"),false,b->count.incrementAndGet());
        blocked.enableHeldHoverPulse();blocked.active=false;
        int before=count.get();
        must(!blocked.mouseClicked(GuiInput.leftClick(8,8),false),"disabled mouse rejected");
        must(!blocked.keyPressed(key),"disabled keyboard rejected");
        blocked.updateHeldHoverPulse(8,8,true,100);
        var motion=(GamblingPressMotion)field.get(blocked);
        must(motion.update(150,false)==0f&&count.get()==before,"disabled does not emit a new pulse or action");
        blocked.active=true;blocked.visible=false;
        must(!blocked.mouseClicked(GuiInput.leftClick(8,8),false),"hidden mouse rejected");
        must(!blocked.keyPressed(key),"hidden keyboard rejected");
    }
    private static ClassNode read(String owner)throws Exception{
        try(var in=GamblingPressMotionTest.class.getResourceAsStream("/"+owner+".class")){
            var node=new ClassNode();new ClassReader(Objects.requireNonNull(in)).accept(node,0);return node;
        }
    }
    private static int calls(String owner,String method,String target,String name)throws Exception{
        int count=0;
        for(var m:read(owner).methods)if(m.name.equals(method))
            for(var ins:m.instructions)if(ins instanceof MethodInsnNode c&&c.owner.equals(target)&&c.name.equals(name))count++;
        return count;
    }
    private static void wiring()throws Exception{
        String base="com/sss/gambling/",screen=base+"GamblingScreen",button=base+"GamblingButton",motion=base+"GamblingPressMotion";
        String nav="com/sss/cryptoeconomy/client/MenuNavigationPress";
        must(calls(screen,"rebuild",button,"inheritPress")==1,"actual rebuilt navigation copies visual state");
        must(calls(screen,"select",button,"depress")==0,"selection does not synthesize the second press");
        must(calls(button,"onPress",motion,"press")==1&&calls(button,"onPress","net/minecraft/client/gui/components/Button","onPress")==1,"one animation and unchanged Button action");
        must(calls(button,"extractContents",motion,"update")==1,"every button shape uses a single curve");
        must(calls(button,"updateHeldHoverPulse",motion,"held")==1,"held hover only observes the visual gesture");
        must(calls(screen,"queueNavigation",nav,"request")==1&&calls(screen,"requestMainClose",nav,"requestClose")==1
                &&calls(screen,"modalClose",nav,"requestClose")==1
                &&calls(screen,"requestMainClose",nav,"closeNow")==1&&calls(screen,"modalClose",nav,"closeNow")==1
                &&calls(screen,"mouseReleased",nav,"releaseClose")==1
                &&calls(screen,"extractRenderState",nav,"rendered")==3&&calls(screen,"tick",nav,"tick")==1,
                "ordinary navigation preserved; actual close uses hold/release or immediate keyboard, not a frame gate");
        must(calls(screen,"keyPressed","com/sss/cryptoeconomy/client/MenuCloseKeys","accept")==1
                &&calls(screen,"keyPressed",screen,"requestCurrentClose")==1,"keyboard uses same guarded close path exactly once");
    }
    public static void main(String[] args)throws Exception{
        standard();navigation();nativeButton();wiring();
        System.out.println("GamblingPressMotionTest: "+checks+" checks passed.");
    }
}
