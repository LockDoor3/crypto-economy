package com.sss.cryptoeconomy;
import java.io.InputStream;
import java.util.Objects;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** Verify the compiled achievement screen uses the shared menu navigation press. */
public final class AchievementCloseWiringTest {
    private static final String SCREEN="com/sss/cryptoeconomy/AchievementScreen",NAV="com/sss/cryptoeconomy/client/MenuNavigationPress",STYLE="com/sss/cryptoeconomy/client/EconomyStyle";
    private static int checks;
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    private static ClassNode read(String type)throws Exception{
        var node=new ClassNode();
        try(InputStream in=AchievementCloseWiringTest.class.getResourceAsStream("/"+type+".class")){
            new ClassReader(Objects.requireNonNull(in)).accept(node,0);
        }
        return node;
    }
    private static int calls(ClassNode type,String method,String target,String name){
        int count=0;
        for(var m:type.methods)if(m.name.equals(method))
            for(var i:m.instructions)if(i instanceof MethodInsnNode c&&c.owner.equals(target)&&c.name.equals(name))count++;
        return count;
    }
    public static void main(String[] args)throws Exception{
        var screen=read(SCREEN);
        check(calls(screen,"queueClose",NAV,"requestClose")==1,"one queued close path");
        check(calls(screen,"tick",NAV,"tick")==1,"tick pumps close");
        check(calls(screen,"extractRenderState",NAV,"rendered")==2,"both compact and normal draws acknowledge visual press");
        for(String route:new String[]{"init","removed","onClose","leave"})
            check(calls(screen,route,NAV,"cancel")==1,route+" cancels pending action");
        for(String route:new String[]{"mouseClicked","mouseScrolled","keyPressed"})
            check(calls(screen,route,NAV,"pending")==1,route+" blocks competing navigation");
        boolean found=false;
        for(var m:screen.methods)if(m.name.equals("init"))
            for(var ins:m.instructions)if(ins instanceof MethodInsnNode c&&c.name.equals("<init>")&&c.owner.startsWith(SCREEN+"$")){
                var child=read(c.owner);
                if(calls(child,"extractContents",STYLE,"headerClose")>0){
                    found=true;
                    check(calls(child,"extractContents",NAV,"closeDepression")==1,"actual close uses visible animated depression");
                    check(calls(child,"onPress",STYLE+"$Motion","press")==1,"native button activates shared press motion");
                }
            }
        check(found,"actual close widget found");
        System.out.println("AchievementCloseWiringTest PASS: "+checks+" checks; actual compiled screen and header wiring.");
    }
}
