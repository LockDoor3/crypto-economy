package com.sss.cryptoeconomy;
import com.sss.cryptoeconomy.achievement.AchievementRules.Category;
import net.minecraftforge.common.ForgeConfigSpec;
public final class AchievementSettings {
    private AchievementSettings(){}
    private static final ForgeConfigSpec.BooleanValue ENABLED=UnifiedConfig.serverBuilder()
            .comment("Show achievements and activate personal rewards. Progress continues while disabled.")
            .define(java.util.List.of("achievements","enabled"),true);
    static void contributeConfig(){}
    public static boolean templateEnabled(com.electronwill.nightconfig.core.UnmodifiableConfig c){return !Boolean.FALSE.equals(c.get(ENABLED.getPath()));}
    public static void writeEnabled(com.electronwill.nightconfig.core.Config c,boolean value){c.set(ENABLED.getPath(),value);}
    public static void setEnabled(boolean value){var spec=UnifiedConfig.serverSpec();if(spec==null||!spec.isLoaded())throw new IllegalStateException("World config unavailable");boolean prior=ENABLED.get();try{ENABLED.set(value);spec.save();}catch(RuntimeException failure){ENABLED.set(prior);throw failure;}}
    public static net.minecraftforge.common.ForgeConfigSpec.BooleanValue configValue(){return ENABLED;}
    public static boolean enabled(){var spec=UnifiedConfig.serverSpec();return spec==null||!spec.isLoaded()||ENABLED.get();}
    public static int visibleCategories(){
        int mask=(1<<Category.values().length)-1;
        if(!RealtyAccessSettings.appEnabled())mask&=~(1<<Category.REALTY.ordinal());
        if(!MiningPayoutSettings.enabled())mask&=~(1<<Category.MINING.ordinal());
        if(!com.sss.gambling.GamblingApp.laptopAppEnabled())mask&=~(1<<Category.GAMBLING.ordinal());
        return mask;
    }
}
