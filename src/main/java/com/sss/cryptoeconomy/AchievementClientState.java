package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.achievement.AchievementRules.Category;
import net.minecraft.client.Minecraft;

/** Presentation cache only. Economic privileges are checked server-side again at execution. */
@net.neoforged.fml.common.EventBusSubscriber(modid=CryptoEconomy.ID,value=net.neoforged.api.distmarker.Dist.CLIENT)
public final class AchievementClientState {
    private AchievementClientState(){}
    private static AchievementWire.State state;
    private static AchievementWire.Reply reply;
    @net.neoforged.bus.api.SubscribeEvent public static void disconnect(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event){state=null;reply=null;}
    static void accept(AchievementWire.State s){
        state=s;com.sss.gambling.GamblingTheme.enforceNetheriteAccess(s.enabled()&&(s.mask()&(1<<4))!=0);
    }
    static void accept(AchievementWire.Reply r){reply=r;}
    private static boolean current(){var snapshot=state;if(snapshot==null)return false;var client=Minecraft.getInstance();var p=client==null?null:client.player;return p!=null&&p.getUUID().equals(snapshot.owner());}
    public static boolean enabled(){return current()&&state.enabled();}
    public static int visible(){return enabled()?state.visible():0;}
    static int earnedMask(){return current()?state.mask():0;}
    public static boolean hasNetherite(Category category){
        return enabled()&&(visible()&(1<<category.ordinal()))!=0&&(state.mask()&(1<<(category.ordinal()*5+4)))!=0;
    }
    static AchievementProgress.Snapshot take(java.util.UUID nonce){
        return reply!=null&&reply.nonce().equals(nonce)?reply.value():null;
    }
}
