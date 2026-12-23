package com.sss.cryptoeconomy;

import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.ForgeConfigSpec;

public final class ShopViewPersistenceTest {
    public static void main(String[] args) throws Exception {
        Path dir=Files.createTempDirectory("eco-shop-view-");
        Path file=dir.resolve("view.toml"), player=dir.resolve("player.dat");
        try {
            var wanted=new ShopViewPreferences.View(0,true,"minecraft:building_blocks");
            var defaults=new ShopViewPreferences.View(2,false,"");
            for(int cycle=0;cycle<3;cycle++){
                var builder=new ForgeConfigSpec.Builder();
                var prefs=new ShopViewPreferences.Store(builder);
                var spec=builder.build();
                try(var cfg=CommentedFileConfig.builder(file).sync().build()){
                    cfg.load();
                    spec.setConfig(cfg);
                    check(prefs.read().equals(cycle==1?wanted:defaults),"new client reads correct preferences: "+cycle);
                    // A recreated screen and a fresh Forge config object must agree.
                    if(cycle!=2)prefs.save(cycle==0?wanted:defaults,spec::save);
                    spec.setConfig(null);
                }
            }
            var persistent=new CompoundTag();
            var other=new CompoundTag();other.putString("keep","yes");
            persistent.put(Player.PERSISTED_NBT_TAG,other);
            for(boolean value:new boolean[]{false,true}){
                LaptopMenu.writeAutoDepositPreference(persistent,value);
                NbtIo.writeCompressed(persistent,player.toFile());
                persistent=NbtIo.readCompressed(player.toFile());
                var reloaded=persistent.getCompound(Player.PERSISTED_NBT_TAG);
                check(LaptopMenu.autoDepositPreference(reloaded)==value,"Auto restored from disk");
                check(reloaded.getString("keep").equals("yes"),"neighboring settings are preserved");
            }
        } finally {
            Files.deleteIfExists(file);Files.deleteIfExists(player);Files.deleteIfExists(dir);
        }
        System.out.println("Shop view TOML survives fresh client config; player Auto NBT survives both toggles.");
    }
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
