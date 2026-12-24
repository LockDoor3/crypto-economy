package com.sss.cryptoeconomy.realty;

import java.io.InputStream;
import java.util.Objects;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import com.sss.cryptoeconomy.client.NativeBlockAtlas;
import net.minecraft.data.AtlasIds;
import net.minecraft.client.renderer.texture.TextureAtlas;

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
    private static boolean reads(ClassNode node,String method,String target,String name){
        for(var m:node.methods)if(m.name.equals(method))for(var i:m.instructions)
            if(i instanceof FieldInsnNode f&&f.owner.equals(target)&&f.name.equals(name))return true;
        return false;
    }
    private static float signed(float[] a,float[] b,float[] c){return (b[0]-a[0])*(c[1]-a[1])-(b[1]-a[1])*(c[0]-a[0]);}
    private static void windingRegression() throws Exception {
        var pipeline=net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED;
        check(pipeline.isCull()&&net.minecraft.client.renderer.RenderPipelines.GUI.isCull(),"actual native GUI pipelines enable culling");
        check(pipeline.getPrimitiveTopology()==com.mojang.renderpearl.api.pipeline.PrimitiveTopology.QUADS,"native quad topology");
        var nativeVertices=new java.util.ArrayList<float[]>();
        var consumer=(com.mojang.blaze3d.vertex.VertexConsumer)java.lang.reflect.Proxy.newProxyInstance(
            RealtySpeedCardWiringTest.class.getClassLoader(),new Class<?>[]{com.mojang.blaze3d.vertex.VertexConsumer.class},(p,m,a)->{
                if(m.getName().equals("addVertexWith2DPose"))nativeVertices.add(new float[]{(float)a[1],(float)a[2]});
                return p;
            });
        var blit=new net.minecraft.client.renderer.state.gui.BlitRenderState(pipeline,net.minecraft.client.gui.render.TextureSetup.noTexture(),new org.joml.Matrix3x2f(),0,0,10,10,0,1,0,1,-1,null);
        blit.buildVertices(consumer);
        check(nativeVertices.size()==4&&signed(nativeVertices.get(0),nativeVertices.get(1),nativeVertices.get(2))<0,"actual vanilla BlitRenderState requires negative screen winding");
        int[] counts=new int[4];float[][] corners=new float[4][4];int[] at={0};
        RealtySpeedPreviewRenderer.VertexSink sink=(x,y,u,v,color)->{
            float[] c=corners[at[0]++];c[0]=x;c[1]=y;c[2]=u;c[3]=v;check(color==0xFFAABBCC,"face shading unchanged");
        };
        for(int rate:new int[]{0,4,10,50,200})for(int step=0;step<=512;step++){
            long elapsed=rate==0?0:((step*RealtySpeedPreview.SECOND+rate-1)/rate);
            RealtySpeedPreview.visit(rate,elapsed,(f,drop)->{
                at[0]=0;float ox=40,oy=35-drop*2.75f,scale=2.75f;
                RealtySpeedPreviewRenderer.emitFace(sink,f,ox,oy,scale,.1f,.8f,.2f,.9f,0xFFAABBCC);
                check(at[0]==4&&signed(corners[0],corners[1],corners[2])<0&&signed(corners[2],corners[3],corners[0])<0,"both triangles of every projected quad front-facing");
                float[][] expected={{f.ax(),f.ay(),.1f,.2f},{f.bx(),f.by(),.8f,.2f},{f.cx(),f.cy(),.8f,.9f},{f.dx(),f.dy(),.1f,.9f}};
                for(var want:expected){boolean found=false;for(var actual:corners)found|=Math.abs(actual[0]-(ox+want[0]*scale))<.0001f&&Math.abs(actual[1]-(oy+want[1]*scale))<.0001f&&actual[2]==want[2]&&actual[3]==want[3];check(found,"geometry remains paired with original UVs");}
                if(rate==0)counts[f.floor()?0:f.shade()>220?3:f.shade()>175?1:2]++;
            });
            if(rate==0)break;
        }
        check(java.util.Arrays.equals(counts,new int[]{1,64,64,64}),"complete cube emits neutral floor and all three 8x8 exposed sides");
        System.out.println("PASS: native cull winding, all animation stages, floor and all three cube faces with preserved texture coordinates.");
    }
    public static void main(String[] args)throws Exception{
        var placement=read(P+"RealtyPlacementScreen");var orders=read(P+"RealtyOrdersScreen");
        check(invokes(placement,"init",P+"RealtySpeedLayout","option"),"pre-start actual widget bounds use shared cards");
        check(invokes(orders,"addSpeedDialogButtons",P+"RealtySpeedLayout","option"),"live order actual widget bounds use shared cards");
        check(invokes(read(P+"RealtyPlacementScreen$PlacementButton"),"extractContents",P+"RealtyPlacementScreen","renderSpeedButton"),"pre-start actual button uses shared visuals");
        boolean live=false;
        for(var inner:orders.innerClasses)if(inner.name.startsWith(P+"RealtyOrdersScreen$")&&inner.name.substring((P+"RealtyOrdersScreen$").length()).matches("[0-9]+"))
            live|=invokes(read(inner.name),"extractContents",P+"RealtyPlacementScreen","renderSpeedButton");
        check(live,"live order actual button uses same visuals");
        check(invokes(placement,"renderSpeedButton",P+"RealtySpeedLayout","preview")&&invokes(placement,"renderSpeedButton",P+"RealtySpeedPreviewRenderer","draw"),"picker actual card invokes cached preview renderer");
        check(invokes(placement,"renderSpeedButton",P+"RealtySpeedGlow","draw"),"both actual dialogs use rounded inside glow");
        check(!invokes(placement,"renderSpeedButton","net/minecraft/client/gui/GuiGraphicsExtractor","outline"),"no rectangular outline can cover rounded preview corners");
        var render=read(P+"RealtySpeedPreviewRenderer");
        check(invokes(render,"draw","net/minecraft/client/Minecraft","getAtlasManager"),"runtime vanilla stone atlas, no embedded texture copy");
        check(invokes(render,"draw",P+"RealtySpeedPreview","visit"),"actual native mesh only emits cached exposed faces and bounded falls");
        check(invokes(render,"draw","com/sss/cryptoeconomy/client/GuiMesh","draw"),"single textured mesh draw per visible card");
        String helper="com/sss/cryptoeconomy/client/NativeBlockAtlas";
        String manager="net/minecraft/client/resources/model/sprite/AtlasManager";
        String textureAtlas="net/minecraft/client/renderer/texture/TextureAtlas";
        var nativeManager=read(manager);var atlasHelper=read(helper);
        check(AtlasIds.BLOCKS.toString().equals("minecraft:blocks"),"native block atlas definition ID");
        check(!AtlasIds.BLOCKS.equals(TextureAtlas.LOCATION_BLOCKS),"texture location is NOT a native atlas ID");
        check(reads(nativeManager,"<clinit>","net/minecraft/data/AtlasIds","BLOCKS")&&reads(nativeManager,"<clinit>",textureAtlas,"LOCATION_BLOCKS"),"native manager registers distinct definition and texture IDs");
        check(reads(nativeManager,"getAtlasOrThrow",manager,"atlasById"),"native lookup uses definition map");
        check(reads(atlasHelper,"blocks","net/minecraft/data/AtlasIds","BLOCKS")&&!reads(atlasHelper,"blocks",textureAtlas,"LOCATION_BLOCKS")&&invokes(atlasHelper,"blocks",manager,"getAtlasOrThrow"),"compiled common lookup passes actual definition ID");
        check(invokes(render,"draw",helper,"blocks")&&invokes(render,"draw",helper,"sprite")&&invokes(render,"draw",helper,"texture")&&invokes(render,"draw",P+"RealtySpeedPreviewRenderer","drawFallback"),"actual picker handles unavailable sprite/texture with animated fallback");
        check(invokes(render,"drawFallback",P+"RealtySpeedPreview","visit")&&invokes(render,"drawFallback","com/sss/cryptoeconomy/client/GuiMesh","draw"),"fallback keeps cached animation geometry");
        check(NativeBlockAtlas.blocks(null)==null&&NativeBlockAtlas.sprite(null,AtlasIds.BLOCKS)==null&&NativeBlockAtlas.texture(null)==null,"unavailable atlas does not crash");
        check(RealtySpeedPreviewRenderer.shaded(0xFFA010,255)==0xFFFFA010&&RealtySpeedPreviewRenderer.shaded(0xFFFFFF,0)==0xFF000000&&RealtySpeedPreviewRenderer.shaded(0x804020,128)==0xFF402010,"fallback shade preserves alpha and color channels");
        var miner=read("com/sss/mining/Client$Display");
        check(invokes(miner,"submit",helper,"blocks")&&invokes(miner,"submit",helper,"sprite")&&!invokes(miner,"submit",manager,"getAtlasOrThrow"),"mining renderer uses shared noncrashing definition lookup");
        check(reads(miner,"submit",textureAtlas,"LOCATION_BLOCKS"),"texture binding still uses the GPU texture path");
        for(var m:render.methods)for(var i:m.instructions)if(i instanceof MethodInsnNode call){
            check(!call.owner.startsWith("net/minecraft/world/")&&!call.owner.startsWith("net/minecraft/network/")&&!call.owner.equals(P+"RealtyBuild"),"pure client preview has no world/packet/real build call");
        }
        windingRegression();
        System.out.println("PASS: both native speed dialogs share card bounds and the runtime cached textured renderer; no game world or network call.");
    }
}
