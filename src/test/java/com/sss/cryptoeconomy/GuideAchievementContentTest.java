package com.sss.cryptoeconomy;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/** Tests both resource languages through the real bundled GuideME-compatible parser. */
public final class GuideAchievementContentTest {
    private static final String ROOT="/assets/crypto_economy/guides/crypto_economy/guide/";
    private static void must(boolean v,String info){if(!v)throw new AssertionError(info);}
    private static List<String> lines(String path)throws Exception{
        try(var in=Objects.requireNonNull(GuideAchievementContentTest.class.getResourceAsStream(ROOT+path),path);
            var reader=new BufferedReader(new InputStreamReader(in,StandardCharsets.UTF_8))){return reader.lines().map(String::strip).toList();}
    }
    public static void main(String[] args)throws Exception{
        com.sss.cryptoeconomy.realty.PortRealtyBootstrap.prepare();net.minecraft.SharedConstants.tryDetectVersion();var boot=net.minecraft.server.Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);net.minecraft.core.registries.BuiltInRegistries.bootStrap(); var registry=net.minecraft.data.registries.VanillaRegistries.createWorldLookup(); var ids=java.util.List.of("book","quartz","redstone","iron_ingot","redstone_torch","paper","furnace","iron_block","blast_furnace","gold_nugget","emerald","hopper","gold_ingot","blaze_rod","chest","bricks","compass","barrier","firework_star","netherite_ingot","anvil","clock","firework_rocket","slime_ball","tnt"); var items=ids.stream().map(id->net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.Identifier.parse("minecraft:"+id)).orElseThrow()).toArray(net.minecraft.world.item.Item[]::new); com.sss.cryptoeconomy.realty.PortRealtyBootstrap.bindTestItems(registry,items);
        var entry=EcoGuideContent.pages().stream().filter(p->p.id().equals("achievements")).toList();
        must(entry.size()==1&&!entry.get(0).icon().isEmpty(),"Achievement article in the native fallback index");
        Method parse=EcoGuidePages.class.getDeclaredMethod("parse",List.class);parse.setAccessible(true);
        var links=Pattern.compile("\\]\\(([a-z0-9_-]+\\.md)\\)");
        int rows=0, articles=0;
        for(String locale:List.of("","_ru_ru/")){
            var words=locale.isEmpty()?List.of("Copper","Iron","Gold","Diamond","Netherite"):List.of("Медный","Железный","Золотой","Алмазный","Незеритовый");
            var raw=lines(locale+"achievements.md");
            var article=(EcoGuidePages.Article)parse.invoke(null,raw);
            must(article!=null&&!article.icon().isEmpty(),"Localized article parsed with native item image");
            var tables=article.blocks().stream().filter(b->b instanceof EcoGuidePages.Table).map(b->(EcoGuidePages.Table)b).toList();
            must(tables.size()==6,"Six achievement category tables: "+locale);
            for(var table:tables){must(table.rows().size()==6,"Five tier rows plus table header");for(int i=0;i<5;i++){must(table.rows().get(i+1).get(0).getString().equals(words.get(i)),"Ordered tier label");must(!table.rows().get(i+1).get(1).getString().isBlank(),"Actual visible requirement");rows++;}}
            for(String page:List.of("achievements","asic","basic_miner","cases","cassette","category-exchange","category-games","category-hardware","category-laptop","category-mining","category-realty","category-shop","components","config_card","crash","exchange","exchange_futures","exchange_history","exchange_portfolio","exchange_spot","games","games_profile","gpu","index","laptop","lottery","market","mines","payouts","plinko","realty","realty_errors","realty_import","realty_prices","realty_settings","roulette","server_miner","shop","slots","upgrader","upgrades")){
                var text=lines(locale+page+".md");must(parse.invoke(null,text)!=null,"Native parser could not load "+locale+page);articles++;
                if(List.of("index","category-laptop","laptop").contains(page))must(text.stream().anyMatch(x->x.contains("(achievements.md)")),"Clickable achievement link "+page);
                for(String line:text){var matcher=links.matcher(line);while(matcher.find()){String target=matcher.group(1);must(GuideAchievementContentTest.class.getResource(ROOT+locale+target)!=null||GuideAchievementContentTest.class.getResource(ROOT+target)!=null,"Broken guide link "+target);}}
            }
        }
        System.out.println("GuideAchievementContentTest PASS: "+rows+" rendered localized tier rows, "+articles+" native parsed pages and reachable guide index");
    }
}