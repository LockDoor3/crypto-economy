package com.sss.cryptoexchange.client;

import java.io.InputStream;
import java.util.Objects;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** Compiled real Exchange screen wiring. No Minecraft client launch or simulated economy action. */
public final class ExchangeNavigationWiringTest {
    private static final String SCREEN="com/sss/cryptoexchange/client/ExchangeScreen";
    private static final String NAV="com/sss/cryptoeconomy/client/MenuNavigationPress";
    private static final String LAYOUT="com/sss/cryptoexchange/client/ExchangeSimpleLayout";
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static ClassNode read(String owner)throws Exception{
        var node=new ClassNode();
        try(InputStream in=ExchangeNavigationWiringTest.class.getResourceAsStream("/"+owner+".class")){
            new ClassReader(Objects.requireNonNull(in)).accept(node,0);
        }
        return node;
    }
    private static boolean invokes(ClassNode node,String method,String target,String name){
        for(var m:node.methods)if(m.name.equals(method)||m.name.startsWith(method+"$"))
            for(var i:m.instructions)if(i instanceof MethodInsnNode c&&c.owner.equals(target)&&c.name.equals(name))return true;
        return false;
    }
    public static void main(String[] args)throws Exception{
        var screen=read(SCREEN);
        for(String route:new String[]{"addModeSetting","buildSimpleWidgets","buildWidgets"})
            check(invokes(screen,route,SCREEN,"navigationAction"),route+" wraps only navigation callback");
        check(invokes(screen,"lambda$navigationAction",NAV,"request"),"navigation callback actually schedules visible press");
        check(invokes(screen,"render",NAV,"rendered")&&invokes(screen,"tick",NAV,"tick"),"navigation progresses after actual frame and native screen ticks");
        for(String route:new String[]{"init","removed","beginClose","switchTab","updateMode"})check(invokes(screen,route,NAV,"cancel"),route+" clears stale press");
        for(String route:new String[]{"mouseClicked","mouseDragged","mouseReleased","mouseScrolled","keyPressed","charTyped"})
            check(invokes(screen,route,NAV,"pending"),route+" blocks underlying actions during a navigation press");
        boolean header=false,generic=false;
        for(var inner:screen.innerClasses){
            if(!inner.name.startsWith(SCREEN+"$")||!inner.name.substring(SCREEN.length()+1).matches("[0-9]+"))continue;
            var view=read(inner.name);
            if(invokes(view,"onPress",NAV,"request"))header|=invokes(view,"renderWidget",NAV,"pressed");
            if(invokes(view,"onPress","java/lang/Runnable","run"))generic|=invokes(view,"renderWidget",NAV,"pressed")&&!invokes(view,"onPress",NAV,"request");
        }
        check(header,"actual header close visibly presses before transition");
        check(generic,"generic trade/business widget remains immediately invoked, only explicitly wrapped navigation delays");
        for(String route:new String[]{"buildSimpleSettings","renderSimpleSettings"})
            for(String geometry:new String[]{"settingsPanel","settingsSections","settingsControls"})
                check(invokes(screen,route,LAYOUT,geometry),route+" shares actual geometry "+geometry);
        check(invokes(screen,"settingsGroup",LAYOUT,"advancedSettingsGroup")&&invokes(screen,"settingsCell",LAYOUT,"advancedSettingsCell"),"advanced draw and hit widgets share common geometry");
        System.out.println("Exchange navigation: compiled header/mode/tab press, immediate generic actions, actual shared settings geometry.");
    }
}
