package com.sss.cryptoeconomy;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHighlightEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Keep the real inclined lid's silhouette separate from the axis-aligned mouse-picking shape. */
@Mod.EventBusSubscriber(modid=CryptoEconomy.ID,bus=Mod.EventBusSubscriber.Bus.FORGE,value=Dist.CLIENT)
public final class LaptopOutline {
    private static final double PIXEL=1.0/16.0;
    private static final double PAD=.006; // Model pixels; keep the line just outside the rendered face.
    // These are the baked laptop's lid pivot and tilt, not the envelope of the stepped picking shape.
    private static final double HINGE_Y=1.30,HINGE_BACK=11.90;
    private static final double TILT_COS=Math.cos(Math.PI/8),TILT_SIN=Math.sin(Math.PI/8);
    private static final Prism[] BASE=new Prism[Direction.values().length];
    private static final Prism[] LID=new Prism[Direction.values().length];

    static {
        for(Direction facing:Direction.Plane.HORIZONTAL){
            BASE[facing.ordinal()]=new Prism(facing,false,.68,0,1.70,15.32,.81,12.29);
            LID[facing.ordinal()]=new Prism(facing,true,.68,1.30,11.65,15.32,11.16,12.15);
        }
    }

    private LaptopOutline(){}

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void onBlockHighlight(RenderHighlightEvent.Block event){
        var level=Minecraft.getInstance().level;
        if(level==null)return;
        var pos=event.getTarget().getBlockPos();
        var state=level.getBlockState(pos);
        // Keep the ordinary outline for the closed laptop and all other blocks.
        if(!LaptopBlock.isOpen(state)||!level.getWorldBorder().isWithinBounds(pos))return;
        int facing=state.getValue(HorizontalDirectionalBlock.FACING).ordinal();
        Vec3 camera=event.getCamera().getPosition();
        Vec3 relativeCamera=camera.subtract(pos.getX(),pos.getY(),pos.getZ());
        var buffer=event.getMultiBufferSource().getBuffer(RenderType.lines());
        var pose=event.getPoseStack();
        pose.pushPose();
        try{
            pose.translate(-relativeCamera.x,-relativeCamera.y,-relativeCamera.z);
            BASE[facing].draw(buffer,pose.last(),relativeCamera);
            LID[facing].draw(buffer,pose.last(),relativeCamera);
        }finally{
            pose.popPose();
        }
        event.setCanceled(true);
    }

    private static final class Prism {
        private final Vec3[] corners=new Vec3[8];
        private final Vec3[] faceCenters=new Vec3[6];
        private final Vec3[] axes=new Vec3[3];

        private Prism(Direction facing,boolean lid,double x0,double y0,double z0,double x1,double y1,double z1){
            for(int i=0;i<8;i++){
                double x=(i&1)==0?x0-PAD:x1+PAD;
                double y=(i&2)==0?y0-PAD:y1+PAD;
                double z=(i&4)==0?z0-PAD:z1+PAD;
                if(lid){
                    double localY=y-HINGE_Y,localZ=z-HINGE_BACK;
                    y=HINGE_Y+localY*TILT_COS-localZ*TILT_SIN;
                    z=HINGE_BACK+localY*TILT_SIN+localZ*TILT_COS;
                }
                corners[i]=orient(facing,x,y,z);
            }
            for(int axis=0;axis<3;axis++){
                int bit=1<<axis;
                axes[axis]=corners[bit].subtract(corners[0]).normalize();
                faceCenters[2*axis]=corners[0].add(corners[7^bit]).scale(.5);
                faceCenters[2*axis+1]=corners[bit].add(corners[7]).scale(.5);
            }
        }

        private void draw(VertexConsumer consumer,PoseStack.Pose pose,Vec3 camera){
            int visible=0;
            for(int i=0;i<6;i++){
                var center=faceCenters[i];
                var axis=axes[i/2];
                double side=(camera.x-center.x)*axis.x+(camera.y-center.y)*axis.y+(camera.z-center.z)*axis.z;
                if(((i&1)==0&&side<0)||((i&1)!=0&&side>0))visible|=1<<i;
            }
            for(int axis=0;axis<3;axis++){
                int bit=1<<axis,adjacent1=(axis+1)%3,adjacent2=(axis+2)%3;
                for(int i=0;i<8;i++){
                    if((i&bit)!=0)continue;
                    int face1=2*adjacent1+((i>>adjacent1)&1);
                    int face2=2*adjacent2+((i>>adjacent2)&1);
                    // A true silhouette edge borders one visible face and one away-facing face.
                    // This avoids crossed lines and a double border through the lid from above.
                    if(((visible>>face1)&1)==((visible>>face2)&1))continue;
                    lineVertex(consumer,pose,corners[i],axes[axis]);
                    lineVertex(consumer,pose,corners[i|bit],axes[axis]);
                }
            }
        }
    }

    private static Vec3 orient(Direction facing,double x,double y,double z){
        return switch(facing){
            case EAST->new Vec3((16-z)*PIXEL,y*PIXEL,x*PIXEL);
            case SOUTH->new Vec3((16-x)*PIXEL,y*PIXEL,(16-z)*PIXEL);
            case WEST->new Vec3(z*PIXEL,y*PIXEL,(16-x)*PIXEL);
            default->new Vec3(x*PIXEL,y*PIXEL,z*PIXEL);
        };
    }

    private static void lineVertex(VertexConsumer consumer,PoseStack.Pose pose,Vec3 point,Vec3 normal){
        consumer.vertex(pose.pose(),(float)point.x,(float)point.y,(float)point.z)
                .color(0,0,0,102)
                .normal(pose.normal(),(float)normal.x,(float)normal.y,(float)normal.z).endVertex();
    }
}
