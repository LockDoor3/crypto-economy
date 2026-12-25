package com.sss.mining;

import com.sss.cryptoeconomy.CryptoEconomy;
import com.sss.cryptoeconomy.client.NativeBlockAtlas;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import com.mojang.math.Axis;
import com.sss.cryptoeconomy.MiningPayoutMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import java.math.BigDecimal;
import java.util.*;

@net.neoforged.fml.common.EventBusSubscriber(modid=CryptoEconomy.ID,value=Dist.CLIENT)
public final class Client {
    private static CompoundTag prices=new CompoundTag();
    @net.neoforged.fml.common.EventBusSubscriber(modid=CryptoEconomy.ID,value=Dist.CLIENT)
    public static final class ConnectionEvents {
        @SubscribeEvent public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event){
            prices=new CompoundTag();
        }
    }
    private record Configured() implements net.minecraft.client.renderer.item.properties.conditional.ConditionalItemModelProperty {
        static final com.mojang.serialization.MapCodec<Configured> CODEC=com.mojang.serialization.MapCodec.unit(new Configured());
        @Override public boolean get(net.minecraft.world.item.ItemStack stack,net.minecraft.client.multiplayer.ClientLevel level,net.minecraft.world.entity.LivingEntity entity,int seed,net.minecraft.world.item.ItemDisplayContext context){return RigConfigCard.configured(stack);}
        @Override public com.mojang.serialization.MapCodec<Configured> type(){return CODEC;}
    }
    @SubscribeEvent public static void configured(RegisterConditionalItemModelPropertyEvent event){event.register(Mining.id("configured"),Configured.CODEC);}
    @SubscribeEvent public static void registerMenus(RegisterMenuScreensEvent event){event.register(Mining.MENU.get(),RigScreen::new);}
    @SubscribeEvent public static void extraModels(ModelEvent.RegisterStandalone event){RackBakedModel.register(event);}
    @SubscribeEvent public static void bake(ModelEvent.ModifyBakingResult event){
        RackBakedModel.bake(event);GpuItemRotorModel.install(event);RackItemContentsModel.install(event);
    }
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers e){
        e.registerBlockEntityRenderer(Mining.TYPE.get(),context->new Display());
    }
    static void receiveRules(Wire.MiningRules rules,net.minecraft.network.Connection sender){
        var client=Minecraft.getInstance();
        if(client.getSingleplayerServer()==null&&client.getConnection()!=null&&client.getConnection().getConnection()==sender)
            com.sss.cryptoeconomy.MiningPayoutSettings.acceptRemoteMicros(rules.micros(),rules.enabled());
    }
    static void receive(Wire.Update msg){
        var mc=Minecraft.getInstance();
        var t=msg.data();
        if(t==null)return;
        if(msg.menu()==-2){prices=t;return;}
        if(msg.menu()==-1){Profile.open(t);return;}
        if(mc.player==null)return;
        if(mc.player.containerMenu instanceof MiningPayoutMenu payout){
            if(payout.containerId==msg.menu())payout.receiveUpdate(t);
            return;
        }
        if(!(mc.player.containerMenu instanceof Panel m)||m.containerId!=msg.menu())return;
        Rig r=m.rig;
        r.io.energy=t.getIntOr("Energy",0);r.status=t.getIntOr("Status",0);r.progress=t.getIntOr("Ticks",0);
        r.acceptAchievementLimits(t.getIntOr("SpeedLimit",-1),t.getIntOr("Capacity",-1));
        r.enabled=t.getBooleanOr("On",false);r.mode=t.getIntOr("Mode",0);r.coin=t.getIntOr("Coin",0);
        r.name=t.getStringOr("Name","");m.online=t.getIntOr("Online",0);
        r.power=t.getIntOr("Power",0);r.count=t.getIntOr("Count",0);r.hash=t.getLongOr("Hash",0);
        m.progress=t.getIntOr("Install",0);m.queued=t.getBooleanOr("Queued",false);m.canManageSecurity=t.getBooleanOr("OwnerAccess",false);r.publicAccess=t.getBooleanOr("Public",false);
        m.upgrades=t.getBooleanOr("Upgrades",false);
        if(mc.gui.screen() instanceof RigScreen screen)screen.update();
    }
    static String usdForTenSeconds(int i,BigDecimal value){
        String p=prices.getStringOr(Rules.COINS[i],"");
        return p.isEmpty()?"-":MiningRateDisplay.usdt(value.multiply(new BigDecimal(p)));
    }
    static void details(List<Component> out,int mh){
        var gray=net.minecraft.ChatFormatting.GRAY;
        if(!Minecraft.getInstance().hasShiftDown()){out.add(Mining.tr("shift").copy().withStyle(gray));return;}
        var font=Minecraft.getInstance().font;
        String coin=Mining.tr("tooltip.coin").getString(), mined=Mining.tr("tooltip.mined_10s").getString();
        String profit=Mining.tr("tooltip.profit_10s").getString();
        String[] qty=new String[Rules.COINS.length], revenue=new String[Rules.COINS.length];
        int coinWidth=font.width(coin), qtyWidth=font.width(mined), profitWidth=font.width(profit);
        for(int i=0;i<Rules.COINS.length;i++){
            var n=MiningRateDisplay.forTenSeconds(Rules.rate(i),mh*100L);
            qty[i]=MiningRateDisplay.tooltipCoin(n);revenue[i]=usdForTenSeconds(i,n);
            coinWidth=Math.max(coinWidth,font.width(Rules.COINS[i]));
            qtyWidth=Math.max(qtyWidth,font.width(qty[i]));
            profitWidth=Math.max(profitWidth,font.width(revenue[i]));
        }
        int gap=font.width("   "), space=Math.max(1,font.width(" "));
        out.add(Component.empty());
        out.add(Component.literal(coin+pad(coinWidth+gap-font.width(coin),space)
            +pad(qtyWidth-font.width(mined),space)+mined+"   "
            +pad(profitWidth-font.width(profit),space)+profit).withStyle(gray));
        for(int i=0;i<Rules.COINS.length;i++){
            out.add(Component.literal(Rules.COINS[i]).withStyle(net.minecraft.ChatFormatting.AQUA)
                .append(Component.literal(pad(coinWidth+gap-font.width(Rules.COINS[i])+qtyWidth-font.width(qty[i]),space)+qty[i]).withStyle(net.minecraft.ChatFormatting.WHITE))
                .append(Component.literal("   "+pad(profitWidth-font.width(revenue[i]),space)+revenue[i])
                    .withStyle(revenue[i].equals("-")?net.minecraft.ChatFormatting.DARK_GRAY:net.minecraft.ChatFormatting.GREEN)));
        }
    }
    private static String pad(int pixels,int space){
        return " ".repeat(Math.max(0,(pixels+space/2)/space));
    }
    static class Display implements BlockEntityRenderer<Rig,Display.State> {
        private static final float[] BLADES=GpuRotorShape.BLADES;
        private static final float[] CASSETTE_BLADES=GpuRotorShape.CASSETTE;
        private static final net.minecraft.resources.Identifier CASSETTE_IDLE=Mining.id("block/mining_gpu/gpu_module_170hx_mounted_off");
        private static final net.minecraft.resources.Identifier CASSETTE_ACTIVE=Mining.id("block/mining_gpu/gpu_module_170hx_mounted_on");
        private static final float ASIC_AND_SERVER_FAN_DEGREES_PER_TICK=11f;
        private static final float BASE_FAN_SPEED_SCALE=1.30f;

        private void fans(PoseStack pose,VertexConsumer consumer,int light,int overlay,
                          TextureAtlasSprite sprite,float angle){
            float bladeU=sprite.getU(8.625f/16f),bladeV=sprite.getV(8.375f/16f);
            float hubU=sprite.getU(8.625f/16f),hubV=sprite.getV(8.625f/16f);
            float darkU=sprite.getU(8.375f/16f),darkV=sprite.getV(8.625f/16f);
            pose.pushPose();
            pose.scale(1/16f,1/16f,1/16f);
            for(int rotor=-1;rotor<=1;rotor+=2){
                pose.pushPose();
                pose.translate(rotor*3.5,.5,2.03);
                var frame=pose.last();
                // Conceal only the stationary blades. The colored housing remains in the chunk mesh.
                emit(consumer,frame,-2.5f,-1.5f,0,darkU,darkV,255,light,overlay);
                emit(consumer,frame, 2.5f,-1.5f,0,darkU,darkV,255,light,overlay);
                emit(consumer,frame, 2.5f, 1.5f,0,darkU,darkV,255,light,overlay);
                emit(consumer,frame,-2.5f, 1.5f,0,darkU,darkV,255,light,overlay);
                emit(consumer,frame,-1.5f,-2.5f,0,darkU,darkV,255,light,overlay);
                emit(consumer,frame, 1.5f,-2.5f,0,darkU,darkV,255,light,overlay);
                emit(consumer,frame, 1.5f,-1.5f,0,darkU,darkV,255,light,overlay);
                emit(consumer,frame,-1.5f,-1.5f,0,darkU,darkV,255,light,overlay);
                emit(consumer,frame,-1.5f, 1.5f,0,darkU,darkV,255,light,overlay);
                emit(consumer,frame, 1.5f, 1.5f,0,darkU,darkV,255,light,overlay);
                emit(consumer,frame, 1.5f, 2.5f,0,darkU,darkV,255,light,overlay);
                emit(consumer,frame,-1.5f, 2.5f,0,darkU,darkV,255,light,overlay);
                pose.rotateDegrees(Axis.ZP,angle);
                var spinning=pose.last();
                for(int j=0;j<BLADES.length;j+=2)
                    emit(consumer,spinning,BLADES[j],BLADES[j+1],.01f,bladeU,bladeV,j%8<4?195:245,light,overlay);
                // The single orange centre texel stays fixed as the rotor turns.
                emit(consumer,frame,-.5f,-.5f,.025f,hubU,hubV,255,light,overlay);
                emit(consumer,frame, .5f,-.5f,.025f,hubU,hubV,255,light,overlay);
                emit(consumer,frame, .5f, .5f,.025f,hubU,hubV,255,light,overlay);
                emit(consumer,frame,-.5f, .5f,.025f,hubU,hubV,255,light,overlay);
                pose.popPose();
            }
            pose.popPose();
        }

        private void emit(VertexConsumer target,PoseStack.Pose matrix,float x,float y,float z,
                          float u,float v,int shade,int light,int overlay){
            target.addVertex(matrix,x,y,z).setColor(shade,shade,shade,255)
                .setUv(u,v).setOverlay(overlay).setLight(light).setNormal(matrix,0,0,1);
        }

        private void cassetteFans(PoseStack pose,VertexConsumer target,TextureAtlasSprite sprite,float angle,int light,int overlay){
            float u=sprite.getU(7.5f/16f),v=sprite.getV(6.5f/16f);
            for(int fan=0;fan<2;fan++){
                pose.pushPose();
                pose.translate((fan==0?-2.5:2.5)/16.0,.5/16.0,1.0/512);
                pose.scale(1/16f,1/16f,1/16f);
                pose.rotateDegrees(Axis.ZP,angle);
                var hub=pose.last();
                for(int j=0;j<CASSETTE_BLADES.length;j+=2){
                    emit(target,hub,CASSETTE_BLADES[j],CASSETTE_BLADES[j+1],0,u,v,j%8<4?235:255,light,overlay);
                }
                emit(target,hub,-.30f,-.30f,.02f,u,v,245,light,overlay);
                emit(target,hub, .30f,-.30f,.02f,u,v,245,light,overlay);
                emit(target,hub, .30f, .30f,.02f,u,v,245,light,overlay);
                emit(target,hub,-.30f, .30f,.02f,u,v,245,light,overlay);
                pose.popPose();
            }
        }
        private void positionCard(PoseStack pose,int slot){
            pose.translate((slot%3-1)*5/16.0,(slot<3?11:4)/16.0,1/16.0);
            pose.rotateDegrees(Axis.YP,90);
        }

        @Override public net.minecraft.world.phys.AABB getRenderBoundingBox(Rig rig){
            var box=new net.minecraft.world.phys.AABB(rig.getBlockPos());return rig.serverRack()?box.expandTowards(0,1,0):box;
        }
        @Override public boolean shouldRender(Rig rig,Vec3 camera){
            return (rig.asic()||rig.renderedCards!=0) && BlockEntityRenderer.super.shouldRender(rig,camera);
        }

        @Override public int getViewDistance(){return 12;}

        static final class State extends BlockEntityRenderState {
            boolean asic,server,world;
            Direction facing;
            int packed,running,upperLight,lowerLight;
            final float[] angles=new float[6];
        }
        @Override public State createRenderState(){return new State();}
        @Override public void extractRenderState(Rig rig,State s,float partial,Vec3 camera,ModelFeatureRenderer.CrumblingOverlay breaking){
            BlockEntityRenderer.super.extractRenderState(rig,s,partial,camera,breaking);
            var world=rig.getLevel();s.asic=rig.asic();s.server=rig.serverRack();s.world=world!=null;s.packed=rig.renderedCards;s.running=rig.runningFans;
            s.facing=rig.getBlockState().getValue(Rack.FACE);s.upperLight=s.lowerLight=s.lightCoords;
            double now=world==null?0:world.getGameTime()+partial,elapsed=rig.fanClock<0?0:now-rig.fanClock;rig.fanClock=now;
            float spin=(elapsed>0&&elapsed<=5?(float)elapsed:0)*BASE_FAN_SPEED_SCALE*rig.fanSpeedMultiplier;
            if(s.asic){if(world!=null&&rig.getBlockState().getValue(Rack.LED)==2)rig.fanAngles[0]=(rig.fanAngles[0]+spin*ASIC_AND_SERVER_FAN_DEGREES_PER_TICK)%360;}
            else for(int i=0;i<6;i++)if(RackModelData.card(s.packed,i)>0&&(rig.runningFans&(1<<i))!=0)rig.fanAngles[i]=(rig.fanAngles[i]+spin*(s.server?ASIC_AND_SERVER_FAN_DEGREES_PER_TICK:7))%360;
            if(s.server&&world!=null){var front=rig.getBlockPos().relative(s.facing);s.upperLight=LightCoordsUtil.getLightCoords(world,front.above());s.lowerLight=LightCoordsUtil.getLightCoords(world,front);}
            System.arraycopy(rig.fanAngles,0,s.angles,0,s.angles.length);
        }
        @Override public void submit(State s,PoseStack pose,SubmitNodeCollector nodes,CameraRenderState camera){
            final int light=s.lightCoords,overlay=net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY;
            int packed=s.packed,running=s.running;boolean asic=s.asic,server=s.server,world=s.world;float[] angles=s.angles.clone();
            int upperLight=s.upperLight,lowerLight=s.lowerLight;Direction facing=s.facing;
            if(!asic&&packed==0)return;
            var atlas=server?NativeBlockAtlas.blocks(Minecraft.getInstance().getAtlasManager()):null;
            var idle=server?NativeBlockAtlas.sprite(atlas,CASSETTE_IDLE):null;var active=server?NativeBlockAtlas.sprite(atlas,CASSETTE_ACTIVE):null;
            pose.pushPose();pose.translate(.5,0,.5);pose.rotateDegrees(Axis.YP,-facing.toYRot());
            nodes.submitCustomGeometry(pose,net.minecraft.client.renderer.rendertype.RenderTypes.entityCutout(TextureAtlas.LOCATION_BLOCKS),(matrix,target)->{
                var local=new PoseStack();local.last().set(matrix);
                if(asic){var sprite=RackBakedModel.fanTexture(6);if(sprite==null)return;local.translate(0,7.5/16.0,.502-2.03/16.0);fans(local,target,light,overlay,sprite,angles[0]);return;}
                if(server){for(int i=0;i<6;i++)if(RackModelData.card(packed,i)==7){
                    var sprite=(running&(1<<i))!=0?active:idle;if(sprite==null)continue;int socketLight=i<3?upperLight:lowerLight;local.pushPose();local.translate(0,(i<3?1:0)+(13-(i%3)*5)/16.0,.3125);
                    if(!world){var frame=local.last();emit(target,frame,-.5f,-.5f,0,sprite.getU0(),sprite.getV1(),255,socketLight,overlay);emit(target,frame,.5f,-.5f,0,sprite.getU1(),sprite.getV1(),255,socketLight,overlay);emit(target,frame,.5f,.5f,0,sprite.getU1(),sprite.getV0(),255,socketLight,overlay);emit(target,frame,-.5f,.5f,0,sprite.getU0(),sprite.getV0(),255,socketLight,overlay);}
                    cassetteFans(local,target,sprite,angles[i],socketLight,overlay);local.popPose();
                }return;}
                for(int slot=0;slot<6;slot++){int card=RackModelData.card(packed,slot);if(card<=0)continue;var sprite=RackBakedModel.fanTexture(card);if(sprite==null)continue;local.pushPose();positionCard(local,slot);fans(local,target,light,overlay,sprite,angles[slot]);local.popPose();}
            });pose.popPose();
        }

    }
    static void sound(Rig rig){MiningHumClient.sample(rig);}
}
