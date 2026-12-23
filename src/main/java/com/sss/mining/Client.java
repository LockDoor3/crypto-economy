package com.sss.mining;

import com.sss.cryptoeconomy.CryptoEconomy;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.phys.Vec3;
import com.mojang.math.Axis;
import com.sss.cryptoeconomy.MiningPayoutMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import java.math.BigDecimal;
import java.util.*;

@net.neoforged.fml.common.EventBusSubscriber(modid=CryptoEconomy.ID,bus=net.neoforged.fml.common.EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class Client {
    private static CompoundTag prices=new CompoundTag();
    @net.neoforged.fml.common.EventBusSubscriber(modid=CryptoEconomy.ID,bus=net.neoforged.fml.common.EventBusSubscriber.Bus.GAME,value=Dist.CLIENT)
    public static final class ConnectionEvents {
        @SubscribeEvent public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event){
            prices=new CompoundTag();
        }
    }
    @SubscribeEvent public static void menus(FMLClientSetupEvent e){
        e.enqueueWork(()->{

            net.minecraft.client.renderer.item.ItemProperties.register(Mining.CONFIGURATION_CARD.get(),Mining.id("configured"),
                    (stack,level,entity,seed)->RigConfigCard.configured(stack)?1f:0f);
        });
    }
    @SubscribeEvent public static void registerMenus(RegisterMenuScreensEvent event){event.register(Mining.MENU.get(),RigScreen::new);}
    @SubscribeEvent public static void extraModels(ModelEvent.RegisterAdditional event){
        for(String gpu:Rules.GPUS)event.register(net.minecraft.client.resources.model.ModelResourceLocation.standalone(Mining.id("running/"+gpu)));
        event.register(net.minecraft.client.resources.model.ModelResourceLocation.standalone(Mining.id("item/gpu_module_170hx_mounted")));
        event.register(net.minecraft.client.resources.model.ModelResourceLocation.standalone(Mining.id("item/gpu_module_170hx_mounted_on")));
        event.register(net.minecraft.client.resources.model.ModelResourceLocation.standalone(Mining.id("block/server_cassette_off")));
        event.register(net.minecraft.client.resources.model.ModelResourceLocation.standalone(Mining.id("block/server_cassette_on")));
    }
    @SubscribeEvent public static void bake(ModelEvent.ModifyBakingResult event){
        RackBakedModel.bake(event.getModels());
        GpuItemRotorModel.install(event.getModels());
        RackItemContentsModel.install(event.getModels());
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
        r.io.energy=t.getInt("Energy");r.status=t.getInt("Status");r.progress=t.getInt("Ticks");
        r.enabled=t.getBoolean("On");r.mode=t.getInt("Mode");r.coin=t.getInt("Coin");
        r.name=t.getString("Name");m.online=t.getInt("Online");
        r.power=t.getInt("Power");r.count=t.getInt("Count");r.hash=t.getLong("Hash");
        m.progress=t.getInt("Install");m.queued=t.getBoolean("Queued");m.canManageSecurity=t.getBoolean("OwnerAccess");r.publicAccess=t.getBoolean("Public");
        m.upgrades=t.getBoolean("Upgrades");
        if(mc.screen instanceof RigScreen screen)screen.update();
    }
    static String usdForTenSeconds(int i,BigDecimal value){
        String p=prices.getString(Rules.COINS[i]);
        return p.isEmpty()?"вЂ”":MiningRateDisplay.usdt(value.multiply(new BigDecimal(p)));
    }
    static void details(List<Component> out,int mh){
        var gray=net.minecraft.ChatFormatting.GRAY;
        if(!Screen.hasShiftDown()){out.add(Mining.tr("shift").copy().withStyle(gray));return;}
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
    static class Display implements BlockEntityRenderer<Rig> {
        private static final float[] BLADES=GpuRotorShape.BLADES;
        private static final float[] CASSETTE_BLADES=GpuRotorShape.CASSETTE;
        private static final net.minecraft.resources.ResourceLocation CASSETTE_IDLE=Mining.id("item/gpu_module_170hx_mounted_off");
        private static final net.minecraft.resources.ResourceLocation CASSETTE_ACTIVE=Mining.id("item/gpu_module_170hx_mounted_on");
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
                pose.mulPose(Axis.ZP.rotationDegrees(angle));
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
                pose.mulPose(Axis.ZP.rotationDegrees(angle));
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
            pose.mulPose(Axis.YP.rotationDegrees(90));
        }

        @Override public net.minecraft.world.phys.AABB getRenderBoundingBox(Rig rig){
            var box=new net.minecraft.world.phys.AABB(rig.getBlockPos());return rig.serverRack()?box.expandTowards(0,1,0):box;
        }
        @Override public boolean shouldRender(Rig rig,Vec3 camera){
            return (rig.asic()||rig.renderedCards!=0) && BlockEntityRenderer.super.shouldRender(rig,camera);
        }

        @Override public int getViewDistance(){return 12;}

        @Override public void render(Rig rig,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
            var world=rig.getLevel();
            double now=world==null?0:world.getGameTime()+partial;
            double elapsed=rig.fanClock<0?0:now-rig.fanClock;
            rig.fanClock=now;
            // Skip catch-up after the rig was out of view. Speed changes never reset the blade phase.
            float spin=(elapsed>0&&elapsed<=5?(float)elapsed:0)*BASE_FAN_SPEED_SCALE*rig.fanSpeedMultiplier;
            if(rig.asic()){
                var sprite=RackBakedModel.fanTexture(6);
                if(sprite==null)return;
                if(rig.getBlockState().getValue(Rack.LED)==2&&rig.getLevel()!=null)
                    rig.fanAngles[0]=(rig.fanAngles[0]+spin*ASIC_AND_SERVER_FAN_DEGREES_PER_TICK)%360;
                pose.pushPose();pose.translate(.5,0,.5);
                pose.mulPose(Axis.YP.rotationDegrees(-rig.getBlockState().getValue(Rack.FACE).toYRot()));
                pose.translate(0,7.5/16.0,.502-2.03/16.0);
                fans(pose,buffers.getBuffer(Sheets.cutoutBlockSheet()),light,overlay,sprite,rig.fanAngles[0]);
                pose.popPose();return;
            }
            if(rig.serverRack()){
                if(rig.renderedCards==0)return;
                var mc=Minecraft.getInstance();
                var atlas=mc.getTextureAtlas(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS);
                var idle=atlas.apply(CASSETTE_IDLE);
                var active=atlas.apply(CASSETTE_ACTIVE);
                var facing=rig.getBlockState().getValue(Rack.FACE);
                var target=buffers.getBuffer(Sheets.cutoutBlockSheet());
                pose.pushPose();pose.translate(.5,0,.5);
                pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
                // The three sockets in each row sample exactly the same world block.
                final var front=world==null?null:rig.getBlockPos().relative(facing);
                int upperLight=-1,lowerLight=-1;
                for(int i=0;i<6;i++)if(RackModelData.card(rig.renderedCards,i)==7){
                    boolean mining=(rig.runningFans&(1<<i))!=0;
                    var sprite=mining?active:idle;
                    if(mining)rig.fanAngles[i]=(rig.fanAngles[i]+spin*ASIC_AND_SERVER_FAN_DEGREES_PER_TICK)%360;
                    int socketLight=light;
                    if(front!=null){
                        if(i<3){
                            if(upperLight<0)upperLight=LevelRenderer.getLightColor(world,front.above());
                            socketLight=upperLight;
                        }else{
                            if(lowerLight<0)lowerLight=LevelRenderer.getLightColor(world,front);
                            socketLight=lowerLight;
                        }
                    }
                    pose.pushPose();
                    pose.translate(0,(i<3?1:0)+(13-(i%3)*5)/16.0,.3125);
                    if(world==null){
                        var matrix=pose.last();
                        emit(target,matrix,-.5f,-.5f,0,sprite.getU0(),sprite.getV1(),255,socketLight,overlay);
                        emit(target,matrix,.5f,-.5f,0,sprite.getU1(),sprite.getV1(),255,socketLight,overlay);
                        emit(target,matrix,.5f,.5f,0,sprite.getU1(),sprite.getV0(),255,socketLight,overlay);
                        emit(target,matrix,-.5f,.5f,0,sprite.getU0(),sprite.getV0(),255,socketLight,overlay);
                    }
                    cassetteFans(pose,target,sprite,rig.fanAngles[i],socketLight,overlay);
                    pose.popPose();
                }
                pose.popPose();return;
            }
            int visible=0;
            for(int i=0;i<6;i++)if(RackModelData.card(rig.renderedCards,i)>0)visible|=1<<i;
            if(visible==0)return;
            var facing=rig.getBlockState().getValue(Rack.FACE);

            var target=buffers.getBuffer(Sheets.cutoutBlockSheet());
            pose.pushPose();
            pose.translate(.5,0,.5);
            pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
            while(visible!=0){
                int slot=Integer.numberOfTrailingZeros(visible);
                visible &= visible-1;
                if((rig.runningFans & (1<<slot))!=0)rig.fanAngles[slot]=(rig.fanAngles[slot]+spin*7)%360;
                float angle=rig.fanAngles[slot];
                var sprite=RackBakedModel.fanTexture(RackModelData.card(rig.renderedCards,slot));
                if(sprite==null)continue;
                pose.pushPose();
                positionCard(pose,slot);
                fans(pose,target,light,overlay,sprite,angle);
                pose.popPose();
            }
            pose.popPose();
        }

    }
    private static final Map<Rig,Loop> sounds=new IdentityHashMap<>();
    static void sound(Rig r){
        var mc=Minecraft.getInstance();
        if(r.volume>0&&!sounds.containsKey(r)&&mc.player!=null&&mc.player.distanceToSqr(r.getBlockPos().getCenter())<256){
            Loop loop=new Loop(r);sounds.put(r,loop);mc.getSoundManager().play(loop);
        }
    }
    static class Loop extends AbstractTickableSoundInstance {
        final Rig rig;
        Loop(Rig r){
            super(Mining.HUM.get(),SoundSource.BLOCKS,net.minecraft.util.RandomSource.create());
            rig=r;looping=true;volume=r.volume*.1f;
            var center=r.getBlockPos().getCenter();x=center.x;y=center.y;z=center.z;
        }
        public void tick(){
            var mc=Minecraft.getInstance();
            if(rig.isRemoved()||rig.volume==0||mc.level!=rig.getLevel()||mc.player==null||mc.player.distanceToSqr(x,y,z)>256){
                sounds.remove(rig);stop();
            }else volume=rig.volume*.1f;
        }
    }
}