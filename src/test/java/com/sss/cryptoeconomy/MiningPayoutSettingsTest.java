package com.sss.cryptoeconomy;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;

public final class MiningPayoutSettingsTest{
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static BigDecimal d(String x){return new BigDecimal(x);}
    public static void main(String[] args)throws Exception{
        check(MiningPayoutSettings.enabled()&&MiningPayoutSettings.multiplier()==BigDecimal.ONE,"unloaded defaults");
        for(String bad:new String[]{"","1k","-1","0","0.099999","100.000001","1.0000001","NaN","Infinity","1e4"})
            check(MiningPayoutSettings.parse(bad)==null,"invalid: "+bad);
        for(String good:new String[]{"0,1","1.0000000","1,250001","100"})
            check(MiningPayoutSettings.parse(good)!=null,"valid: "+good);
        var spec=UnifiedConfig.serverBuilder().build();
        var field=UnifiedConfig.class.getDeclaredField("serverSpec");field.setAccessible(true);
        var previous=field.get(null);
        var file=Files.createTempFile("eco-mining-multiplier-", ".toml");
        try{
            field.set(null,spec);
            try(var config=CommentedFileConfig.builder(file).sync().build()){
                config.load();PortConfigFixture.bind(spec,config,file);
                check(MiningPayoutSettings.enabled()&&MiningPayoutSettings.multiplier().compareTo(BigDecimal.ONE)==0,"old world defaults");
                MiningPayoutSettings.save(d("2.123456"),false,spec::save);
                var value=MiningPayoutSettings.multiplier();
                check(!MiningPayoutSettings.enabled()&&value.compareTo(d("2.123456"))==0&&value==MiningPayoutSettings.multiplier(),"edited, cached");
                try{
                    MiningPayoutSettings.save(d("2.5"),true,()->{
                        check(!MiningPayoutSettings.enabled()&&MiningPayoutSettings.multiplier()==value,"not published before save");
                        throw new IllegalStateException("write failed");
                    });throw new AssertionError("write accepted");
                }catch(IllegalStateException expected){}
                check(!MiningPayoutSettings.enabled()&&MiningPayoutSettings.multiplier()==value,"rollback");
            }
            try(var config=CommentedFileConfig.builder(file).sync().build()){
                config.load();PortConfigFixture.bind(spec,config,file);
                check(!MiningPayoutSettings.enabled()&&MiningPayoutSettings.multiplier().equals(d("2.123456")),"reload actual TOML");
                MiningPayoutSettings.save(null,true,spec::save);
                check(MiningPayoutSettings.enabled()&&MiningPayoutSettings.multiplier().equals(d("2.123456")),"toggle preserves multiplier");
                MiningPayoutSettings.save(BigDecimal.ONE,null,spec::save);
                check(MiningPayoutSettings.multiplier().compareTo(BigDecimal.ONE)==0,"default reset");
            }
            var template=CommentedConfig.inMemory();
            MiningPayoutSettings.writeEnabled(template,false);MiningPayoutSettings.writeTemplate(template,d("0.100001"));
            check(!MiningPayoutSettings.templateEnabled(template)&&MiningPayoutSettings.readTemplate(template).equals(d("0.100001")),"new world template");
            PortConfigFixture.bind(spec,template);
            MiningPayoutSettings.acceptRemoteMicros(1_250_000,true);
            check(MiningPayoutSettings.enabled()&&MiningPayoutSettings.multiplier().equals(d("1.25")),"remote mirror");
            MiningPayoutSettings.acceptRemoteMicros(-10,false);
            check(MiningPayoutSettings.enabled()&&MiningPayoutSettings.multiplier().equals(d("1.25")),"invalid wire value ignored");
            template.set("mining.payoutMultiplier",Double.NaN);
            check(MiningPayoutSettings.readTemplate(template).compareTo(BigDecimal.ONE)==0,"non-finite TOML");
            String commands=Files.readString(Path.of("src/main/java/com/sss/cryptoeconomy/CryptoEconomyCommands.java"));
            check(commands.contains("literal(\"mining\").requires(source->source.hasPermission(2))"),"server admin only command registration");
            System.out.println("Mining server settings: ranges, command guard, save/rollback, toggle, template, reload, mirror and reset passed.");
        }finally{spec.acceptConfig(null);field.set(null,previous);Files.deleteIfExists(file);}
    }
}
