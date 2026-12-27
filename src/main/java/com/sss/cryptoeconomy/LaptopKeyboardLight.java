package com.sss.cryptoeconomy;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;

import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.NeoForgeRenderTypes;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/** Client-only details: keyboard light, gold logo, and the laptop's screen progress strip. */
@EventBusSubscriber(modid=CryptoEconomy.ID,value=Dist.CLIENT)
public final class LaptopKeyboardLight implements BlockEntityRenderer<LaptopFinish,LaptopKeyboardLight.State> {
    private static final Identifier MASK=Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"textures/entity/laptop_light.png");
    private static final RenderType EMISSIVE=RenderTypes.entityTranslucentEmissive(MASK);
    // Use the baked logo's exact silhouette on the open gold lid only.
    private static final Identifier LOGO_MASK=Identifier.fromNamespaceAndPath(
            CryptoEconomy.ID,"textures/block/laptop_brand_mark.png");
    // Vanilla "emissive" still applies diffuse normal lighting. The open rear face tilts
    // down, so use Forge's unlit entity shader with the full-bright lightmap for this face.
    private static final RenderType OPEN_LOGO_UNLIT=NeoForgeRenderTypes.getEntityUnlitTranslucent(LOGO_MASK);
    private static final RenderType SCREEN_UNLIT=NeoForgeRenderTypes.getEntityUnlitTranslucent(
            Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"textures/entity/laptop_screen_mask.png"));
    private static final java.util.Map<LaptopDisplayApp,RenderType> APP_DISPLAYS=appDisplays();
    private static final float UNIT=1f/16f;
    private static final float Y=.828f*UNIT; // Above the .81 deck and below the 1.015 keycaps.
    private final LaptopKeyboardStrips keyboardStrips=new LaptopKeyboardStrips();
    private static final long CYCLE_TICKS=160, LOGO_CYCLE=106, LOGO_SWEEP_TICKS=62;
    private static final float LOGO_TILT=.30f;
    private static final float[] GLINT_OFFSET={-.255f,-.155f,-.075f,-.027f,.022f,.075f,.15f};
    private static final float[] GLINT_STRENGTH={0,.18f,.61f,.96f,1,.41f,0};
    private static final float LOGO_LEFT=5.4f, LOGO_RIGHT=10.6f, LOGO_BIAS=.018f;

    private static java.util.Map<LaptopDisplayApp,RenderType> appDisplays(){
        var result=new java.util.EnumMap<LaptopDisplayApp,RenderType>(LaptopDisplayApp.class);
        result.put(LaptopDisplayApp.EXCHANGE,appTexture(CryptoEconomy.ID,"laptop_apps/exchange"));
        result.put(LaptopDisplayApp.GAMBLING,appTexture(CryptoEconomy.ID,"laptop_apps/gambling"));
        result.put(LaptopDisplayApp.MINING,appTexture(CryptoEconomy.ID,"laptop_apps/mining_payouts"));
        result.put(LaptopDisplayApp.SHOP,appTexture(CryptoEconomy.ID,"laptop_apps/shop"));
        result.put(LaptopDisplayApp.REALTY,appTexture(CryptoEconomy.ID,"laptop_apps/realty"));
        for(var game:new LaptopDisplayApp[]{LaptopDisplayApp.CRASH,LaptopDisplayApp.ROULETTE,LaptopDisplayApp.UPGRADER,
                LaptopDisplayApp.MINES,LaptopDisplayApp.CASES,LaptopDisplayApp.SLOTS,LaptopDisplayApp.LOTTERY,LaptopDisplayApp.PLINKO}){
            result.put(game,appTexture(com.sss.gambling.GamblingApp.RESOURCE_ID,
                    "game_cards/"+game.name().toLowerCase(java.util.Locale.ROOT)));
        }
        return java.util.Map.copyOf(result);
    }

    private static RenderType appTexture(String namespace,String sprite){
        return NeoForgeRenderTypes.getEntityUnlitTranslucent(Identifier.fromNamespaceAndPath(namespace,"textures/gui/"+sprite+".png"));
    }

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event){
        event.registerBlockEntityRenderer(CryptoEconomy.LAPTOP_FINISH.get(),context->new LaptopKeyboardLight());
    }
    private static boolean lit(LaptopFinish finish){
        return finish.rgbEnabled()&&LaptopBlock.isOpen(finish.getBlockState());
    }
    private static boolean goldLogoVisible(LaptopFinish finish){
        return LaptopFinishColors.goldLogoEmits(finish.goldEnabled(),LaptopBlock.isOpen(finish.getBlockState()),finish.lidOverlayReady());
    }
    private static boolean animatingScreen(LaptopFinish finish){
        if(!LaptopBlock.isOpen(finish.getBlockState()))return false;
        int power=finish.getBlockState().getValue(LaptopBlock.POWER);
        return (power==LaptopScreenCycle.BOOT||power==LaptopScreenCycle.SHUTDOWN)&&finish.lidOverlayReady();
    }
    private static boolean showingApp(LaptopFinish finish){
        var state=finish.getBlockState();
        return LaptopBlock.isOpen(state)&&state.getValue(LaptopBlock.POWER)==LaptopScreenCycle.ON
                &&finish.displayApp()!=LaptopDisplayApp.DESKTOP&&finish.lidOverlayReady();
    }

    @Override public int getViewDistance(){return 24;}
    @Override public boolean shouldRender(LaptopFinish finish,Vec3 camera){
        return (lit(finish)||goldLogoVisible(finish)||animatingScreen(finish)||showingApp(finish))
                &&BlockEntityRenderer.super.shouldRender(finish,camera);
    }

    public static final class State extends BlockEntityRenderState {
        boolean keyboard,logo,screen,shutdown;
        int rotation;
        float phase,progress,time;
        LaptopDisplayApp app=LaptopDisplayApp.DESKTOP;
    }
    @Override public State createRenderState(){return new State();}
    @Override public void extractRenderState(LaptopFinish finish,State state,float partialTick,Vec3 camera,ModelFeatureRenderer.CrumblingOverlay breakProgress){
        BlockEntityRenderer.super.extractRenderState(finish,state,partialTick,camera,breakProgress);
        var level=finish.getLevel();
        state.keyboard=level!=null&&lit(finish);state.logo=level!=null&&goldLogoVisible(finish);state.screen=level!=null&&animatingScreen(finish);
        state.app=level!=null&&showingApp(finish)?finish.displayApp():LaptopDisplayApp.DESKTOP;
        Direction facing=finish.getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        state.rotation=switch(facing){case EAST->-90;case SOUTH->180;case WEST->90;default->0;};
        state.phase=level==null?0:((level.getGameTime()%CYCLE_TICKS)+partialTick)/CYCLE_TICKS;
        state.time=level==null?0:level.getGameTime()%LOGO_CYCLE+partialTick;
        state.progress=state.screen?finish.screenProgress(partialTick):0;
        state.shutdown=finish.getBlockState().getValue(LaptopBlock.POWER)==LaptopScreenCycle.SHUTDOWN;
    }
    private static PoseStack copy(PoseStack.Pose matrix){var pose=new PoseStack();pose.last().set(matrix);return pose;}
    @Override public void submit(State s,PoseStack pose,SubmitNodeCollector nodes,CameraRenderState camera){
        if(!s.keyboard&&!s.logo&&!s.screen&&s.app==LaptopDisplayApp.DESKTOP)return;
        pose.pushPose();
        if(s.rotation!=0){pose.translate(.5,0,.5);pose.rotateDegrees(Axis.YP,s.rotation);pose.translate(-.5,0,-.5);}
        if(s.keyboard){float phase=s.phase;nodes.submitCustomGeometry(pose,EMISSIVE,(frame,target)->{
            keyboardStrips.update(phase);for(int i=0;i<keyboardStrips.size();i++)strip(target,frame,keyboardStrips.key(i),keyboardStrips.rgb(i));
        });}
        if(s.screen){float progress=s.progress;boolean shutdown=s.shutdown;
            nodes.submitCustomGeometry(pose,SCREEN_UNLIT,(matrix,target)->drawScreenProgress(copy(matrix),target,progress,shutdown));}
        if(s.app!=LaptopDisplayApp.DESKTOP)drawScreenApp(pose,nodes,s.app);
        if(s.logo){float time=s.time;nodes.submitCustomGeometry(pose,OPEN_LOGO_UNLIT,(matrix,target)->drawLogo(copy(matrix),target,true,time));}
        pose.popPose();
    }
    private static void drawScreenApp(PoseStack pose,SubmitNodeCollector nodes,LaptopDisplayApp app){
        var icon=APP_DISPLAYS.get(app);if(icon==null)return;
        pose.pushPose();
        pose.translate(LaptopDisplayGeometry.CENTER_X*UNIT,LaptopDisplayGeometry.ORIGIN_Y*UNIT,LaptopDisplayGeometry.ORIGIN_Z*UNIT);
        pose.rotateDegrees(Axis.XP,LaptopDisplayGeometry.TILT);
        pose.translate(-LaptopDisplayGeometry.CENTER_X*UNIT,-LaptopDisplayGeometry.ORIGIN_Y*UNIT,-LaptopDisplayGeometry.ORIGIN_Z*UNIT);
        nodes.submitCustomGeometry(pose,SCREEN_UNLIT,(frame,target)->displayQuad(target,frame,LaptopDisplayGeometry.EDGE_X,LaptopDisplayGeometry.EDGE_Y,LaptopDisplayGeometry.PANEL_Z,.5f,.5f,.5f,.5f,0x141820));
        boolean centered=app==LaptopDisplayApp.REALTY;
        nodes.submitCustomGeometry(pose,icon,(frame,target)->displayQuad(target,frame,LaptopDisplayGeometry.ICON_HALF,LaptopDisplayGeometry.ICON_HALF,LaptopDisplayGeometry.ICON_Z,LaptopDisplayGeometry.U_MIN,LaptopDisplayGeometry.U_MAX,LaptopDisplayGeometry.vMin(centered),LaptopDisplayGeometry.vMax(centered),0xffffff));
        pose.popPose();
    }

    private static void displayQuad(VertexConsumer target,PoseStack.Pose frame,float halfX,float halfY,float z,
                                    float uMin,float uMax,float vMin,float vMax,int rgb){
        for(int i=0;i<4;i++){
            // Seen from the north, larger world x is the viewer's left (avoid mirroring).
            boolean worldLeft=i==0||i==3, top=i<2;
            float x=LaptopDisplayGeometry.CENTER_X+(worldLeft?-halfX:halfX);
            float y=LaptopDisplayGeometry.CENTER_Y+(top?halfY:-halfY);
            target.addVertex(frame.pose(),x*UNIT,y*UNIT,z*UNIT)
                    .setColor(rgb>>16&255,rgb>>8&255,rgb&255,255).setUv(worldLeft?uMax:uMin,top?vMin:vMax)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT)
                    .setNormal(frame,0,0,-1);
        }
    }

    private static void drawScreenProgress(PoseStack pose,VertexConsumer target,float progress,boolean shutdown){
        // The small progress strip is on the same rotated north face as the baked screen.
        pose.pushPose();
        pose.translate(8*UNIT,1.3f*UNIT,11.9f*UNIT);
        pose.rotateDegrees(Axis.XP,22.5f);
        pose.translate(-8*UNIT,-1.3f*UNIT,-11.9f*UNIT);
        // Keep the original baked boot/shutdown artwork entirely untouched.
        // The opaque fill replaces the left portion of the track. Never draw
        // two overlapping coplanar rectangles (the visible depth flicker).
        float split=LaptopDisplayGeometry.barSplit(progress,shutdown);
        if(split<LaptopDisplayGeometry.BAR_RIGHT)
            screenStrip(target,pose.last(),split,LaptopDisplayGeometry.BAR_RIGHT,0x405063,150);
        if(split>LaptopDisplayGeometry.BAR_LEFT)
            screenStrip(target,pose.last(),LaptopDisplayGeometry.BAR_LEFT,split,shutdown?0xffbd83:0x9deaff,255);
        pose.popPose();
    }

    private static void screenStrip(VertexConsumer target,PoseStack.Pose frame,float left,float right,int rgb,int a){
        for(int i=0;i<4;i++){
            float x=(i==0||i==3)?left:right,y=i<2?LaptopDisplayGeometry.BAR_TOP:LaptopDisplayGeometry.BAR_BOTTOM;
            target.addVertex(frame.pose(),x*UNIT,y*UNIT,LaptopDisplayGeometry.BAR_Z*UNIT)
                    .setColor(rgb>>16&255,rgb>>8&255,rgb&255,a).setUv(.5f,.5f)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT)
                    .setNormal(frame,0,0,-1);
        }
    }

    private static void drawLogo(PoseStack pose,VertexConsumer target,boolean open,float time){
        // Exactly the #brand_mark faces from laptop_{off,boot,on,closed}.json, biased outward.
        if(open){
            pose.pushPose();
            pose.translate(8*UNIT,1.3f*UNIT,11.9f*UNIT);
            pose.rotateDegrees(Axis.XP,22.5f);
            pose.translate(-8*UNIT,-1.3f*UNIT,-11.9f*UNIT);
        }
        var frame=pose.last();
        if(time>=LOGO_SWEEP_TICKS){
            logoQuad(target,frame,open,0,1,0,1,0,1,0,1,0,0);
        }else{
            // Brightness stays opaque and full-bright. Only a narrow warm-white band moves across the white mask.
            float center=Mth.lerp(time/LOGO_SWEEP_TICKS,-.32f,1.43f);
            float start=center+GLINT_OFFSET[0],end=center+GLINT_OFFSET[GLINT_OFFSET.length-1];
            logoBand(target,frame,open,-1,start,0,0);
            for(int i=1;i<GLINT_OFFSET.length;i++)
                logoBand(target,frame,open,center+GLINT_OFFSET[i-1],center+GLINT_OFFSET[i],
                        GLINT_STRENGTH[i-1],GLINT_STRENGTH[i]);
            logoBand(target,frame,open,end,2,0,0);
        }
        if(open)pose.popPose();
    }

    /** Tessellate a diagonal color band against the unit UV rectangle, then use the exact logo alpha. */
    private static void logoBand(VertexConsumer target,PoseStack.Pose frame,boolean open,
                                 float min,float max,float strengthMin,float strengthMax){
        for(float v=0;v<1;){
            float next=1;
            next=logoCut(v,next,.5f+min/LOGO_TILT);
            next=logoCut(v,next,.5f+(min-1)/LOGO_TILT);
            next=logoCut(v,next,.5f+max/LOGO_TILT);
            next=logoCut(v,next,.5f+(max-1)/LOGO_TILT);
            float leftTop=bandU(min,v),rightTop=bandU(max,v);
            float leftBottom=bandU(min,next),rightBottom=bandU(max,next);
            if(rightTop>leftTop||rightBottom>leftBottom)
                logoQuad(target,frame,open,v,next,leftTop,rightTop,leftBottom,rightBottom,
                        min,max,strengthMin,strengthMax);
            v=next;
        }
    }

    private static float logoCut(float current,float end,float cut){
        return cut>current&&cut<end?cut:end;
    }

    private static float bandU(float band,float v){
        return Mth.clamp(band-LOGO_TILT*(v-.5f),0,1);
    }

    private static void logoQuad(VertexConsumer target,PoseStack.Pose frame,boolean open,float top,float bottom,
                                 float leftTop,float rightTop,float leftBottom,float rightBottom,
                                 float min,float max,float strengthMin,float strengthMax){
        logoVertex(target,frame,open,leftTop,top,min,max,strengthMin,strengthMax);
        logoVertex(target,frame,open,leftBottom,bottom,min,max,strengthMin,strengthMax);
        logoVertex(target,frame,open,rightBottom,bottom,min,max,strengthMin,strengthMax);
        logoVertex(target,frame,open,rightTop,top,min,max,strengthMin,strengthMax);
    }

    private static void logoVertex(VertexConsumer target,PoseStack.Pose frame,boolean open,float u,float v,
                                   float min,float max,float strengthMin,float strengthMax){
        float gold=strengthMin==strengthMax?strengthMin:Mth.lerp(
                Mth.clamp((u+LOGO_TILT*(v-.5f)-min)/(max-min),0,1),strengthMin,strengthMax);
        float x=Mth.lerp(u,LOGO_LEFT,LOGO_RIGHT);
        float y=open?Mth.lerp(v,8.83f,3.63f):1.61f+LOGO_BIAS;
        float z=open?12.21f+LOGO_BIAS:Mth.lerp(v,4.48f,9.68f);
        // Match the flat white baked open logo between sweeps and the existing warm
        // highlight (255,244,213) at the peak. The closed-lid palette is unchanged.
        int green=open?Math.round(255-11*gold):Math.round(253-9*gold);
        int blue=open?Math.round(255-42*gold):Math.round(248-35*gold);
        target.addVertex(frame.pose(),x*UNIT,y*UNIT,z*UNIT)
                .setColor(255,green,blue,255).setUv(u,v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT)
                .setNormal(frame,0,open?0:1,open?1:0);
    }

    private static void strip(VertexConsumer target,PoseStack.Pose frame,LaptopKeyboardStrips.Key key,int rgb){
        float left=key.left(),right=key.right(),nearKey=key.nearKey(),outer=key.outer();
        // Start just under the cap, falling softly to transparent on the deck gap.
        point(target,frame,left,nearKey,0,1,rgb,225);
        point(target,frame,right,nearKey,1,1,rgb,225);
        point(target,frame,right,outer,1,0,rgb,0);
        point(target,frame,left,outer,0,0,rgb,0);
    }
    private static void point(VertexConsumer target,PoseStack.Pose frame,
                              float x,float z,int u,int v,int rgb,int alpha){
        target.addVertex(frame.pose(),x,Y,z)
                .setColor((rgb>>>16)&255,(rgb>>>8)&255,rgb&255,alpha).setUv(u,v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT)
                .setNormal(frame,0,1,0);
    }
}
