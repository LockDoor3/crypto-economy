package com.sss.cryptoeconomy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

/**
 * Offline smoke against the actual exploded mod directory used by Forge, not a fallback JAR.
 * Checks all four UI action IDs and server handlers plus their nested UI/data classes.
 * Does not bootstrap Forge or simulate a successful live Minecraft login.
 */
public final class LaptopRouteOutputsTest {
    private static final String CORE="com/sss/cryptoeconomy/", GAMES="com/sss/gambling/",
            EXCHANGE="com/sss/cryptoexchange/";
    private static final String HOME=CORE+"LaptopScreen", MENU=CORE+"LaptopMenu";
    private record Route(int id,String owner,String method,String... classes) {}
    private static final List<Route> ROUTES=List.of(
        new Route(102,EXCHANGE+"economy/ExchangeMenu","open",EXCHANGE+"economy/ExchangeMenu",EXCHANGE+"client/ExchangeScreen"),
        new Route(103,GAMES+"GamblingServer","openLaptop",CORE+"LaptopGamblingMenu",GAMES+"GamblingScreen",GAMES+"GamblingClient"),
        new Route(104,CORE+"MiningPayoutMenu","open",CORE+"MiningPayoutMenu",CORE+"MiningPayoutScreen"),
        new Route(105,MENU,"openShop",MENU,CORE+"LaptopShopScreen")
    );
    public static void main(String[] args) throws Exception {
        if(args.length!=1)throw new IllegalArgumentException("Expected exploded mod classes directory");
        Path root=Path.of(args[0]);
        ClassNode home=read(root,HOME), menu=read(root,MENU);
        var init=find(home,"init");
        List<Integer> ids=List.of(102,103,104,105);
        boolean clientIds=false;
        for(var ins:init.instructions) if(ins.getOpcode()==Opcodes.NEWARRAY){
            var v=ins; var values=new ArrayList<Integer>();
            for(int i=0;i<ids.size();i++){
                v=next(v); if(v==null||v.getOpcode()!=Opcodes.DUP)break;
                v=next(v); if(value(v)!=i)break;
                v=next(v); values.add(value(v));
                v=next(v); if(v==null||v.getOpcode()!=Opcodes.IASTORE){values.clear();break;}
            }
            if(values.equals(ids))clientIds=true;
        }
        check(clientIds,"Launcher controls do not expose the four expected wire IDs in app order");
        check(calls(find(home,"click"),"net/minecraft/client/multiplayer/MultiPlayerGameMode","handleInventoryButtonClick"),"Missing client menu-button sender");
        check(calls(find(home,"click"),MENU,"gamblingAppEnabled"),"Hidden Gambling is not guarded on the client");
        check(calls(find(home,"syncControls"),MENU,"gamblingAppEnabled"),"Launcher does not use synced Gambling visibility");
        check(calls(find(menu,"broadcastChanges"),MENU,"updateGamblingApp"),"Open launcher does not refresh Gambling visibility");
        check(calls(find(menu,"updateGamblingApp"),GAMES+"GamblingApp","laptopAppEnabled"),"Menu does not read the server's master toggle");
        var dispatch=find(menu,"clickMenuButton");
        Set<String> seen=new HashSet<>();
        requireTree(root,HOME,seen);
        for(Route route:ROUTES){
            boolean bound=false,masterGuard=false;
            for(var ins:dispatch.instructions)if(ins instanceof JumpInsnNode guard&&guard.getOpcode()==Opcodes.IF_ICMPNE){
                var comparison=prev(guard);
                if(value(comparison)!=route.id)continue;
                for(var call=guard.getNext();call!=null&&call!=guard.label;call=call.getNext())
                    if(call instanceof MethodInsnNode m&&m.getOpcode()==Opcodes.INVOKESTATIC){
                        if(m.owner.equals(GAMES+"GamblingApp")&&m.name.equals("laptopAppEnabled"))masterGuard=true;
                        if(m.owner.equals(route.owner)&&m.name.equals(route.method)){
                            bound=true;
                            if(route.id==103)check(masterGuard,"Gambling route can open before checking the master toggle");
                        }
                    }
            }
            check(bound,"Server button "+route.id+" not bound to "+route.owner+"."+route.method);
            for(String name:route.classes)requireTree(root,name,seen);
        }
        check(!calls(find(menu,"openLauncher","(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/core/BlockPos;Z)V"),CORE+"LaptopCatalog","snapshot"),"Launcher eagerly builds the shop catalogue");
        check(calls(find(menu,"openShop"),CORE+"LaptopCatalog","snapshot"),"Shop fails to request its catalogue");
        System.out.println("PASS: four launcher wire routes, synced Gambling visibility, lazy shop catalogue, "+seen.size()+" class files in "+root);
    }
    private static void requireTree(Path root,String name,Set<String> seen)throws IOException {
        if(!seen.add(name))return;
        var c=read(root,name);
        for(var member:c.innerClasses)if(member.name.startsWith(name+"$"))requireTree(root,member.name,seen);
    }
    private static ClassNode read(Path root,String name)throws IOException{
        var file=root.resolve(name+".class");check(Files.isRegularFile(file),"Missing running mod class: "+name);
        var c=new ClassNode();new ClassReader(Files.readAllBytes(file)).accept(c,ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
        return c;
    }
    private static MethodNode find(ClassNode c,String name,String... desc){
        return c.methods.stream().filter(m->m.name.equals(name)&&(desc.length==0||m.desc.equals(desc[0]))).findFirst().orElseThrow(()->new AssertionError(c.name+"."+name));
    }
    private static boolean calls(MethodNode method,String owner,String name){
        for(var i:method.instructions)if(i instanceof MethodInsnNode m&&m.owner.equals(owner)&&m.name.equals(name))return true;
        return false;
    }
    private static AbstractInsnNode prev(AbstractInsnNode i){if(i!=null)i=i.getPrevious();while(i!=null&&i.getOpcode()<0)i=i.getPrevious();return i;}
    private static AbstractInsnNode next(AbstractInsnNode i){if(i!=null)i=i.getNext();while(i!=null&&i.getOpcode()<0)i=i.getNext();return i;}
    private static int value(AbstractInsnNode i){
        if(i instanceof IntInsnNode n)return n.operand;
        return i!=null&&i.getOpcode()>=Opcodes.ICONST_M1&&i.getOpcode()<=Opcodes.ICONST_5?i.getOpcode()-Opcodes.ICONST_0:Integer.MIN_VALUE;
    }
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
}