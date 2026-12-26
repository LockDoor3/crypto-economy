package com.sss.cryptoeconomy;

import java.io.InputStream;
import java.util.Objects;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** Test actual compiled screen entry points without opening the game. */
public final class LaptopNavigationWiringTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static ClassNode read(String owner)throws Exception{
        var node=new ClassNode();
        try(InputStream in=LaptopNavigationWiringTest.class.getResourceAsStream("/"+owner+".class")){
            new ClassReader(Objects.requireNonNull(in)).accept(node,0);
        }
        return node;
    }
    private static boolean invokes(String owner,String method,String target,String name)throws Exception{
        for(var m:read(owner).methods)if(m.name.equals(method))
            for(var i:m.instructions)if(i instanceof MethodInsnNode c&&c.owner.equals(target)&&c.name.equals(name))return true;
        return false;
    }
    /** Follow the actual factory's nested Button constructor, not the compiler's $N numbering. */
    private static boolean paintsControl(String owner,String factory,String target,String paint)throws Exception{
        for(var method:read(owner).methods)if(method.name.equals(factory))
            for(var ins:method.instructions)if(ins instanceof MethodInsnNode c
                    &&c.name.equals("<init>")&&c.owner.startsWith(owner+"$")){
                var control=read(c.owner);
                if(control.superName.equals("net/minecraft/client/gui/components/Button")
                        &&invokes(c.owner,"extractContents",target,paint))return true;
            }
        return false;
    }
    public static void main(String[] args)throws Exception{
        String screen="com/sss/cryptoeconomy/LaptopScreen",nav="com/sss/cryptoeconomy/client/MenuNavigationPress";
        for(String route:new String[]{"requestApp","requestTheme","requestBalancePosition"})
            check(invokes(screen,route,nav,"request"),route+" must queue actual visible navigation");
        check(invokes(screen,"extractRenderState",nav,"rendered"),"press is observed after actual render");
        check(invokes(screen,"containerTick",nav,"tick"),"menu tick progresses deferred navigation");
        for(String route:new String[]{"init","removed","keyPressed"})check(invokes(screen,route,nav,"cancel"),route+" clears stale navigation");
        check(invokes(screen,"ready",nav,"pending"),"duplicate navigation blocked");
        check(paintsControl(screen,"app",nav,"pressed"),"home app face is visibly pressed until transition");
        String picker="com/sss/cryptoeconomy/LaptopThemePicker";
        String style="com/sss/cryptoeconomy/client/EconomyStyle",transition="com/sss/cryptoeconomy/client/ThemeTransition";
        check(invokes(picker,"<init>",picker,"closeButton"),"settings header uses close button");
        check(paintsControl(picker,"closeButton",style,"headerClose"),"back button paints the shared centered animated X");
        check(invokes(picker,"selectTheme",style,"setTheme")&&invokes(picker,"selectTheme",transition,"retarget"),"configuration and visual transition both wired");
        check(invokes(screen,"extractRenderState",style,"swapSettingsFrame")&&invokes(screen,"extractRenderState",picker,"visualFrame"),"actual settings render scopes visual transition");
        check(invokes(picker,"<init>","com/sss/cryptoeconomy/LaptopThemeLayout","fit"),"all preference rows use measured frame");
        String shop="com/sss/cryptoeconomy/LaptopShopScreen",toolbar="com/sss/cryptoeconomy/LaptopShopToolbar";
        check(invokes(shop,"toolbar","com/sss/cryptoeconomy/LaptopShopToolbar","fit"),"real shared toolbar geometry");
        check(invokes(shop,"drawHeader",toolbar,"balanceRight"),"balance actual draw anchored to sort edge");
        check(invokes(shop,"searchBox",toolbar,"searchX"),"actual search widget uses shared left anchor");
        check(invokes(shop,"layoutGrid",shop,"alignSearchWidget"),"late catalogue refresh updates physical widget bounds");
        System.out.println("PASS: actual navigation guard, forced press, responsive theme/shop layout wiring");
    }
}
