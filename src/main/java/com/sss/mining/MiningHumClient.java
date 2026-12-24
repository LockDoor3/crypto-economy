package com.sss.mining;

import com.sss.cryptoeconomy.CryptoEconomy;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/** Client-thread only, bounded positional hum mix; no references to mined block entities. */
@EventBusSubscriber(modid=CryptoEconomy.ID,bus=EventBusSubscriber.Bus.GAME,value=Dist.CLIENT)
public final class MiningHumClient {
    private static final MiningHumMixer MIX=new MiningHumMixer();
    private static final MiningHumMixer.Voices<Loop> VOICES=new MiningHumMixer.Voices<>(new MiningHumMixer.Voices.Backend<>() {
        @Override public Loop start(double x,double y,double z,float volume){
            var loop=new Loop(x,y,z,volume);
            Minecraft.getInstance().getSoundManager().play(loop);
            return loop;
        }
        @Override public boolean active(Loop voice){
            return !voice.isStopped()&&Minecraft.getInstance().getSoundManager().isActive(voice);
        }
        @Override public void update(Loop voice,double x,double y,double z,float volume){voice.update(x,y,z,volume);}
        @Override public void stop(Loop voice){
            voice.retire();
            Minecraft.getInstance().getSoundManager().stop(voice);
        }
    });
    private static ClientLevel level;
    private static boolean sampling;

    @SubscribeEvent public static void onClientTickPre(ClientTickEvent.Pre event){before();}
    @SubscribeEvent public static void onClientTickPost(ClientTickEvent.Post event){after();}
    @SubscribeEvent public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event){clear();level=null;}

    private static void clear(){sampling=false;MIX.reset();VOICES.clear();}
    private static void before(){
        var mc=Minecraft.getInstance();
        if(level!=mc.level){clear();level=mc.level;}
        sampling=false;
        if(level==null||mc.player==null){clear();return;}
        if(mc.options.getSoundSourceVolume(SoundSource.MASTER)<=0f||
                mc.options.getSoundSourceVolume(SoundSource.BLOCKS)<=0f){clear();return;}
        // Paused integrated worlds do not tick their block entities: retain the paused sound state.
        if(mc.isPaused())return;
        MIX.begin(mc.player.getX(),mc.player.getY(),mc.player.getZ());
        sampling=true;
    }
    static void sample(Rig rig){
        if(!sampling||rig.volume<=0||rig.getLevel()!=level||rig.isRemoved())return;
        var pos=rig.getBlockPos();
        MIX.offer(pos.asLong(),pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,rig.volume);
    }
    private static void after(){
        if(!sampling)return;
        sampling=false;
        var mc=Minecraft.getInstance();
        if(level!=mc.level||mc.player==null){clear();level=mc.level;return;}
        MIX.finish();VOICES.reconcile(MIX);
    }
    // Small safe diagnostic counters for isolated performance fixtures; no gameplay uses them.
    static int soundEntries(){return VOICES.size();}
    static int activeSounds(){return VOICES.activeCount();}
    private static final class Loop extends AbstractTickableSoundInstance {
        Loop(double x,double y,double z,float volume){
            super(Mining.HUM.get(),SoundSource.BLOCKS,RandomSource.create());
            looping=true;update(x,y,z,volume);
        }
        void update(double x,double y,double z,float volume){this.x=x;this.y=y;this.z=z;this.volume=volume;}
        void retire(){stop();}
        @Override public void tick(){} // All updates are coalesced by the client mixer.
    }
}
