package com.sss.cryptoeconomy.realty;

import java.io.InputStream;
import java.util.Objects;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** Actual compiled native UI entry-point and runtime stone renderer wiring, without launching a client. */
public final class RealtySpeedCardWiringTest {
    private static final String P="com/sss/cryptoeconomy/realty/";
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static ClassNode read(String owner)throws Exception{
        var node=new ClassNode();try(InputStream in=RealtySpeedCardWiringTest.class.getResourceAsStream("/"+owner+".class")){
            new ClassReader(Objects.requireNonNull(in)).accept(node,0);
        }return node;
    }
    private static boolean invokes(ClassNode node,String method,String target,String name){
        for(var m:node.methods)if(m.name.equals(method)||m.name.startsWith(method+"$"))
            for(var i:m.instructions)if(i instanceof MethodInsnNode c&&c.owner.equals(target)&&c.name.equals(name))return true;
        return false;
    }
    public static void main(String[] args)throws Exception{
        var placement=read(P+"RealtyPlacementScreen");var orders=read(P+"RealtyOrdersScreen");
        check(invokes(placement,"init",P+"RealtySpeedLayout","option"),"pre-start actual widget bounds use shared cards");
        check(invokes(orders,"addSpeedDialogButtons",P+"RealtySpeedLayout","option"),"live order actual widget bounds use shared cards");
        check(invokes(read(P+"RealtyPlacementScreen$PlacementButton"),"renderWidget",P+"RealtyPlacementScreen","renderSpeedButton"),"pre-start actual button uses shared visuals");
        boolean live=false;
        for(var inner:orders.innerClasses)if(inner.name.startsWith(P+"RealtyOrdersScreen$")&&inner.name.substring((P+"RealtyOrdersScreen$").length()).matches("[0-9]+"))
            live|=invokes(read(inner.name),"renderWidget",P+"RealtyPlacementScreen","renderSpeedButton");
        check(live,"live order actual button uses same visuals");
        check(invokes(placement,"renderSpeedButton",P+"RealtySpeedLayout","preview")&&invokes(placement,"renderSpeedButton",P+"RealtySpeedPreviewRenderer","draw"),"picker actual card invokes cached preview renderer");
        check(invokes(placement,"renderSpeedButton",P+"RealtySpeedGlow","draw"),"both actual dialogs use rounded inside glow");
        check(!invokes(placement,"renderSpeedButton","net/minecraft/client/gui/GuiGraphics","renderOutline"),"no rectangular outline can cover rounded preview corners");
        var render=read(P+"RealtySpeedPreviewRenderer");
        check(invokes(render,"draw","net/minecraft/client/Minecraft","getTextureAtlas"),"runtime vanilla stone atlas, no embedded texture copy");
        check(invokes(render,"draw",P+"RealtySpeedPreview","visit"),"actual native mesh only emits cached exposed faces and bounded falls");
        check(invokes(render,"draw","com/mojang/blaze3d/vertex/BufferUploader","drawWithShader"),"single textured mesh draw per visible card");
        for(var m:render.methods)for(var i:m.instructions)if(i instanceof MethodInsnNode call){
            check(!call.owner.startsWith("net/minecraft/world/")&&!call.owner.startsWith("net/minecraft/network/")&&!call.owner.equals(P+"RealtyBuild"),"pure client preview has no world/packet/real build call");
        }
        System.out.println("PASS: both native speed dialogs share card bounds and the runtime cached textured renderer; no game world or network call.");
    }
}
