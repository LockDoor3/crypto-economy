package com.sss.cryptoeconomy;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import com.mojang.logging.LogUtils;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraftforge.fml.loading.FMLPaths;

/** Server-only, whole-file validated global item price overrides. World offers are still higher priority. */
final class ShopPriceOverrides {
    private static final int MAX_BYTES=1_048_576;
    private static final Map<MinecraftServer,Map<Item,BigInteger>> PRICES=new WeakHashMap<>();
    private static final org.slf4j.Logger LOG=LogUtils.getLogger();
    private static final String DEFAULT_FILE="""
            # Crypto Economy | Custom shop prices / Пользовательские цены магазина
            # Remove the leading # from an example or add your own line below.
            # Уберите # перед примером или добавьте свою строку ниже.
            # Format / Формат: "namespace:item_id" = "USDT decimal"
            # Use positive amounts with a dot and up to two decimals, in quotes.
            # Положительная сумма в USDT, точка, до двух знаков после точки, в кавычках.
            # Applies to one item, not one stack. Existing world /setprice offers take priority.
            # Цена за один предмет, не стак. Цены /setprice конкретного мира имеют приоритет.
            # This does not recalculate other recipe-based prices; default prices stay untouched.
            # Другие цены на основе рецептов не пересчитываются; остальные цены не меняются.
            # The server reads this file when starting and on /reload. A client cannot set server prices.
            # Сервер читает файл при запуске и /reload. Клиент не может менять серверные цены.
            # Invalid changes are rejected as a whole; previous valid prices stay in effect until restart.
            # Ошибка в файле отклоняет все изменения; до перезапуска действуют предыдущие корректные цены.
            [prices]
            # "minecraft:glow_ink_sac" = "4.00"
            # "minecraft:carrot" = "0.64"
            # "minecraft:diamond" = "81.92"
            """;
    private ShopPriceOverrides() {}

    static Path path(){return FMLPaths.CONFIGDIR.get().resolve(CryptoEconomy.ID).resolve("shop_prices.toml");}
    static synchronized Map<Item,BigInteger> snapshot(MinecraftServer server){return PRICES.getOrDefault(server,Map.of());}
    static boolean reload(MinecraftServer server){return reload(server,path());}

    /** Testable path while preserving the exact production parser and authoritative snapshot. */
    static synchronized boolean reload(MinecraftServer server,Path file){
        try{
            file=file.toAbsolutePath().normalize();
            Path directory=file.getParent(),parent=directory.getParent();
            ConfigMigration.safeConfigDirectory(parent);
            verifyDirectory(parent);
            if(Files.notExists(directory,LinkOption.NOFOLLOW_LINKS)){
                try{Files.createDirectory(directory);}catch(FileAlreadyExistsException concurrent){/* Verify below. */}
            }
            verifyDirectory(directory);
            // CREATE_NEW is essential: never replace an existing user's file, even concurrently.
            try{Files.writeString(file,DEFAULT_FILE,StandardCharsets.UTF_8,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);}
            catch(FileAlreadyExistsException alreadyPresent){/* Preserve user edits. */}
            if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS))throw new IOException("Not a regular price file");
            byte[] data;
            try(var stream=Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS)){data=stream.readNBytes(MAX_BYTES+1);}
            if(data.length>MAX_BYTES)throw new IOException("Price file exceeds "+MAX_BYTES+" bytes");
            var next=parse(data);
            var previous=PRICES.getOrDefault(server,Map.of());
            PRICES.put(server,next);
            if(!previous.equals(next))ShopMaterialPrice.pricesChanged();
            LOG.info("Crypto Economy loaded {} custom shop prices from {}",next.size(),file);
            return true;
        }catch(IOException|RuntimeException invalid){
            LOG.warn("Crypto Economy rejected shop price file {}; keeping {} previous valid overrides (restart with an invalid file uses defaults). Nothing was overwritten: {}",file,PRICES.getOrDefault(server,Map.of()).size(),invalid.getMessage());
            return false;
        }
    }

    private static void verifyDirectory(Path directory)throws IOException{
        if(!Files.isDirectory(directory,LinkOption.NOFOLLOW_LINKS)||
                !directory.toRealPath().equals(directory.toRealPath(LinkOption.NOFOLLOW_LINKS)))
            throw new IOException("Refusing redirected price directory: "+directory);
    }

    static Map<Item,BigInteger> parse(byte[] bytes){
        if(bytes.length>MAX_BYTES)throw new IllegalArgumentException("Price file too large");
        var root=new TomlParser().parse(new InputStreamReader(new ByteArrayInputStream(bytes),StandardCharsets.UTF_8.newDecoder()));
        if(!root.valueMap().keySet().equals(java.util.Set.of("prices"))||!(root.valueMap().get("prices") instanceof UnmodifiableConfig table))
            throw new IllegalArgumentException("Expected exactly one [prices] table");
        if(table.valueMap().size()>16384)throw new IllegalArgumentException("Too many price entries");
        var prices=new HashMap<Item,BigInteger>();
        for(var entry:table.valueMap().entrySet()){
            String key=entry.getKey();
            var id=key.length()<=256&&key.contains(":")?ResourceLocation.tryParse(key):null;
            if(id==null||!id.toString().equals(key))throw new IllegalArgumentException("Invalid complete item ID: "+key);
            var item=BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            if(item==null||item==Items.AIR)throw new IllegalArgumentException("Unknown or empty item: "+key);
            if(ShopPriceEligibility.unpricedItem(item))throw new IllegalArgumentException("Item is excluded from pricing: "+key);
            var amount=entry.getValue() instanceof String value?ShopPriceLimits.parseUsdtCents(value):null;
            if(amount==null)throw new IllegalArgumentException("Expected positive USDT value with at most two decimals in quotes for "+key);
            if(prices.putIfAbsent(item,amount)!=null)throw new IllegalArgumentException("Duplicate item: "+key);
        }
        return Map.copyOf(prices);
    }
}
