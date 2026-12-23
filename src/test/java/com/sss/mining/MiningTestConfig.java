package com.sss.mining;
import net.neoforged.neoforge.common.ModConfigSpec;
import com.electronwill.nightconfig.core.CommentedConfig;
/** Use actual NeoForge loaded configs in isolated tests. */
final class MiningTestConfig {
    static void load(ModConfigSpec spec,CommentedConfig data){
        com.sss.cryptoeconomy.PortConfigFixture.bind(spec,data);
    }
}
