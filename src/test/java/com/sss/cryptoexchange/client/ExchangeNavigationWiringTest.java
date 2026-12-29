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
            if(invokes(view,"onPress",SCREEN,"queueHeaderClose"))header|=invokes(view,"onClick",SCREEN,"queueHeaderClose")&&invokes(view,"renderWidget",NAV,"closeDepression");
            if(invokes(view,"onPress","java/lang/Runnable","run"))generic|=invokes(view,"renderWidget",NAV,"pressed")&&!invokes(view,"onPress",NAV,"request");
        }
        check(header&&invokes(screen,"queueHeaderClose",NAV,"requestClose")&&invokes(screen,"queueHeaderClose",NAV,"closeNow")&&invokes(screen,"mouseReleased",NAV,"releaseClose")&&invokes(screen,"onClose",SCREEN,"queueHeaderClose"),"actual header press, synchronous release, and immediate keyboard close");
        check(generic,"generic trade/business widget remains immediately invoked, only explicitly wrapped navigation delays");
        for(String route:new String[]{"buildSimpleSettings","renderSimpleSettings"})
            for(String geometry:new String[]{"settingsPanel","settingsSections","settingsControls"})
                check(invokes(screen,route,LAYOUT,geometry),route+" shares actual geometry "+geometry);
        check(invokes(screen,"buildSettings",SCREEN,"buildSimpleSettings")&&invokes(screen,"renderSettings",SCREEN,"renderSimpleSettings"),"advanced draw and hit widgets use exactly the same common geometry");
        check(invokes(screen,"renderSimpleSettings",SCREEN,"renderMarketSettingsStatus"),"advanced market data status retained when it fits");
        for(var m:screen.methods)if(m.name.equals("buildSimpleSettings")||m.name.equals("openSimpleSettingsMenu")||m.name.startsWith("lambda$buildSimpleSettings")||m.name.startsWith("lambda$openSimpleSettingsMenu"))
            for(var i:m.instructions)if(i instanceof org.objectweb.asm.tree.FieldInsnNode f)check(!f.name.equals("interfaceSounds"),"no hidden sound control in any settings entry point");
        for(String field:new String[]{"interfaceSounds","soundVolume"}){
            boolean read=false,write=false;
            for(var m:screen.methods)if(m.name.equals("restoreSimpleSettings"))for(var i:m.instructions)
                if(i instanceof org.objectweb.asm.tree.FieldInsnNode f&&f.name.equals(field)){
                    read|=f.getOpcode()==org.objectweb.asm.Opcodes.GETFIELD;
                    write|=f.getOpcode()==org.objectweb.asm.Opcodes.PUTFIELD;
                }
            check(read&&write,"reset preserves hidden audio preference "+field);
        }
        boolean exactWhite=false;
        for(var m:screen.methods)if(m.name.equals("renderSimpleSettings"))for(var i:m.instructions)
            if(i instanceof org.objectweb.asm.tree.LdcInsnNode constant&&"chart_refresh".equals(constant.cst)){
                for(var after=i.getNext();after!=null;after=after.getNext()){
                    if(after.getOpcode()==org.objectweb.asm.Opcodes.ICONST_M1)exactWhite=true;
                    if(after instanceof MethodInsnNode call&&call.owner.equals(SCREEN)&&call.name.equals("text"))break;
                }
            }
        check(exactWhite,"refresh heading is explicit white, not a mutable theme text token");
        System.out.println("Exchange navigation: compiled header/mode/tab press, immediate generic actions, actual shared settings geometry.");
    }
}
