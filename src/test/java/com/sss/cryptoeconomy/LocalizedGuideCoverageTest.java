package com.sss.cryptoeconomy;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

/**
 * Headless release gate for the fifteen additional languages.
 * Uses packaged runtime resources, the bundled fallback GuideME-compatible parser,
 * and Minecraft's native language JSON reader; never accepts English fallback for a
 * missing localized page or translation key. Does not launch Minecraft or a window.
 */
public final class LocalizedGuideCoverageTest {
    private static final String ROOT="/assets/crypto_economy/guides/crypto_economy/guide/";
    private static final List<String> LOCALES=List.of(
        "cs_cz","de_de","es_es","fr_fr","id_id","it_it","ja_jp","ko_kr",
        "nl_nl","pl_pl","pt_br","tr_tr","uk_ua","zh_cn","zh_tw");
    private static final List<String> PAGES=List.of(
        "achievements","asic","basic_miner","cases","cassette","category-exchange","category-games",
        "category-hardware","category-laptop","category-mining","category-realty","category-shop",
        "components","config_card","crash","exchange","exchange_futures","exchange_history",
        "exchange_portfolio","exchange_spot","games","games_profile","gpu","index","laptop",
        "lottery","market","mines","payouts","plinko","realty","realty_errors","realty_import",
        "realty_prices","realty_settings","roulette","server_miner","shop","slots","upgrader","upgrades");
    private static final Map<String,Integer> EXPECTED_KEYS=Map.of(
        "crypto_economy",1045,"crypto_exchange",437,"crypto_mining",87,"gambling",448);
    private static final Pattern LINK=Pattern.compile("\\]\\(([a-z0-9_-]+\\.md)\\)");
    private static final Pattern FORMAT=Pattern.compile("%(?:[1-9]\\d*\\$)?s|%%|§.");

    private static void must(boolean condition,String message) {
        if(!condition)throw new AssertionError(message);
    }

    private static InputStream required(String path) {
        InputStream resource=LocalizedGuideCoverageTest.class.getResourceAsStream(path);
        if(resource==null)throw new AssertionError("Missing packaged resource (no fallback): "+path);
        return resource;
    }

    private static List<String> lines(String path)throws Exception {
        try(var in=required(path)) {
            String content=new String(in.readAllBytes(),StandardCharsets.UTF_8);
            must(content.length()<=65_536,"Guide too large for native reader: "+path);
            must(!content.contains("\uFFFD"),"Malformed UTF-8: "+path);
            return content.lines().map(String::strip).toList();
        }
    }

    private static Map<String,String> labels(String namespace,String locale)throws Exception {
        final String path="/assets/"+namespace+"/lang/"+locale+".json";
        Map<String,String> map=new LinkedHashMap<>();
        try(var in=required(path)) {
            Language.loadFromJson(in,(key,value)->{
                must(!map.containsKey(key),"Repeated native language entry: "+path+" "+key);
                must(value!=null&&!value.contains("\uFFFD"),"Invalid native language entry: "+path+" "+key);
                map.put(key,value);
            });
        }
        must(map.size()==EXPECTED_KEYS.get(namespace),"Wrong key count: "+path+" = "+map.size());
        return map;
    }

    private static Map<String,Integer> formatTokens(String value) {
        Map<String,Integer> counts=new TreeMap<>();
        var matcher=FORMAT.matcher(value);
        while(matcher.find())counts.merge(matcher.group(),1,Integer::sum);
        return counts;
    }

    private static Map<String,Integer> links(List<String> lines,String localePrefix) {
        Map<String,Integer> targets=new TreeMap<>();
        for(String line:lines) {
            var matcher=LINK.matcher(line);
            while(matcher.find()) {
                String name=matcher.group(1);
                // No fallback even when the ordinary runtime would use English.
                must(LocalizedGuideCoverageTest.class.getResource(ROOT+localePrefix+name)!=null,
                    "Unreachable localized link: "+localePrefix+name);
                targets.merge(name,1,Integer::sum);
            }
        }
        return targets;
    }

    private static EcoGuidePages.Article parse(Method method,List<String> lines,String path)throws Exception {
        must(lines.size()>2&&lines.get(0).equals("---")&&lines.subList(1,lines.size()).contains("---"),
            "Missing metadata boundary: "+path);
        var article=(EcoGuidePages.Article)method.invoke(null,lines);
        must(article!=null&&!article.title().getString().isBlank()&&!article.blocks().isEmpty(),
            "Native guide parse failed: "+path);
        return article;
    }

    // Same rendered block sequence, table dimensions, recipe IDs and known item-image
    // presence as the English baseline. Offline registries may omit mod-owned icons;
    // those must agree with the baseline rather than being asserted registered here.
    private static List<String> shape(EcoGuidePages.Article article) {
        List<String> shape=new ArrayList<>();
        shape.add("article-icon:"+!article.icon().isEmpty());
        for(var block:article.blocks()) {
            if(block instanceof EcoGuidePages.Table table) {
                shape.add("table:"+table.rows().stream().map(row->Integer.toString(row.size())).toList());
                for(var row:table.rows()) shape.add("cells-blank:"+row.stream().map(c->c.getString().isBlank()).toList());
            } else if(block instanceof EcoGuidePages.Recipe recipe) {
                shape.add("recipe:"+recipe.item());
            } else if(block instanceof EcoGuidePages.Picture picture) {
                shape.add("picture:"+picture.icons().stream().map(icon->icon.size()+":"+icon.item().getItem()).toList());
            } else if(block instanceof EcoGuidePages.Prose prose) {
                must(!prose.text().getString().isBlank(),"Empty native prose");
                shape.add("prose");
            } else if(block instanceof EcoGuidePages.Heading heading) {
                must(!heading.text().getString().isBlank(),"Empty native heading");
                shape.add("heading");
            } else {
                throw new AssertionError("Unknown native block: "+block);
            }
        }
        return shape;
    }

    private static void checkTierTable(EcoGuidePages.Article article,Map<String,String> economy,String locale) {
        var words=List.of("copper","iron","gold","diamond","netherite").stream()
            .map(t->economy.get("crypto_economy.achievement.tier."+t)).toList();
        var tables=article.blocks().stream().filter(b->b instanceof EcoGuidePages.Table)
            .map(b->(EcoGuidePages.Table)b).toList();
        must(tables.size()==6&&!article.icon().isEmpty(),"Six native achievement tables and item image: "+locale);
        for(var table:tables) {
            must(table.rows().size()==6,"Five tier rows plus table header: "+locale);
            for(int i=0;i<5;i++) {
                var row=table.rows().get(i+1);
                must(row.size()==2&&!row.get(0).getString().isBlank()&&!row.get(1).getString().isBlank(),
                    "Missing achievement tier or requirement: "+locale+" "+i);
                // The localized noun can legitimately be inflected for a table cell
                // (e.g. Polish, Ukrainian); enforce a common non-empty ordered tier
                // sequence across all six tables, not string identity to the UI.
                must(words.get(i)!=null&&!words.get(i).isBlank(),"Missing UI tier label: "+locale+" "+i);
                must(row.get(0).getString().equals(tables.get(0).rows().get(i+1).get(0).getString()),
                    "Inconsistent ordered native tier labels: "+locale+" "+i);
            }
        }
        must(new TreeSet<>(tables.get(0).rows().subList(1,6).stream()
            .map(row->row.get(0).getString()).toList()).size()==5,"Duplicated tier labels: "+locale);
    }

    public static void main(String[] args)throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        var boot=net.minecraft.server.Bootstrap.class.getDeclaredField("isBootstrapped");
        boot.setAccessible(true);
        boot.setBoolean(null,true);
        net.minecraft.core.registries.BuiltInRegistries.bootStrap();

        Method parser=EcoGuidePages.class.getDeclaredMethod("parse",List.class);
        parser.setAccessible(true);
        must(LOCALES.size()==15&&PAGES.size()==41,"Fixture coverage changed unexpectedly");
        Map<String,List<String>> baselineShape=new LinkedHashMap<>();
        Map<String,Map<String,Integer>> baselineLinks=new LinkedHashMap<>();
        Map<String,Map<String,String>> baselineLabels=new LinkedHashMap<>();
        for(String page:PAGES) {
            String path=ROOT+page+".md";
            var text=lines(path);
            baselineShape.put(page,shape(parse(parser,text,path)));
            baselineLinks.put(page,links(text,""));
        }
        for(String namespace:EXPECTED_KEYS.keySet())baselineLabels.put(namespace,labels(namespace,"en_us"));
        var teams=baselineLabels.get("crypto_economy").keySet().stream().filter(k->k.startsWith("gui.crypto_economy.teams.")).collect(java.util.stream.Collectors.toUnmodifiableSet());
        must(teams.size()==71,"Expected 71 Teams labels");
        try(var in=required("/assets/crypto_economy/lang/ru_ru.json")){
            Map<String,String> russian=new LinkedHashMap<>();Language.loadFromJson(in,russian::put);
            must(russian.keySet().stream().filter(k->k.startsWith("gui.crypto_economy.teams.")).collect(java.util.stream.Collectors.toUnmodifiableSet()).equals(teams),"Russian Teams key set");
            for(String key:teams)must(formatTokens(baselineLabels.get("crypto_economy").get(key)).equals(formatTokens(russian.get(key))),"Native Russian Teams format tokens: "+key);
        }


        int pages=0,keys=0,files=0,tierRows=0;
        var previous=Language.getInstance();
        try {
            for(String locale:LOCALES) {
                Map<String,String> merged=new LinkedHashMap<>();
                Map<String,String> economy=null;
                for(String namespace:EXPECTED_KEYS.keySet()) {
                    var current=labels(namespace,locale);
                    var english=baselineLabels.get(namespace);
                    var missing=new TreeSet<>(english.keySet());missing.removeAll(current.keySet());
                    var extra=new TreeSet<>(current.keySet());extra.removeAll(english.keySet());
                    must(missing.isEmpty()&&extra.isEmpty(),
                        locale+"/"+namespace+" missing="+missing+" extra="+extra);
                    for(String key:english.keySet()) {
                        must(english.get(key).isBlank()||!current.get(key).isBlank(),
                            "Empty translation: "+locale+"/"+namespace+"/"+key);
                        must(formatTokens(english.get(key)).equals(formatTokens(current.get(key))),
                            "Native format tokens changed: "+locale+"/"+namespace+"/"+key);
                    }
                    if(namespace.equals("crypto_economy"))economy=current;
                    merged.putAll(current); keys+=current.size();files++;
                }

                // Minecraft resolves a real UI translation via its native Language
                // instance, not via a JSON-only assertion or English fallback.
                var nativeLabels=merged;
                Language.inject(new Language(){
                    @Override public String getOrDefault(String key,String fallback){return nativeLabels.getOrDefault(key,fallback);}
                    @Override public boolean has(String key){return nativeLabels.containsKey(key);}
                    @Override public boolean isDefaultRightToLeft(){return false;}
                    @Override public FormattedCharSequence getVisualOrder(FormattedText text){return FormattedCharSequence.EMPTY;}
                });
                must(Component.translatable("crypto_economy.achievement.title").getString()
                    .equals(economy.get("crypto_economy.achievement.title")),"Native localized title: "+locale);
                must(Component.translatable("crypto_economy.achievement.reward_line","CE_TEST_REWARD").getString()
                    .contains("CE_TEST_REWARD"),"Native localized reward format: "+locale);

                String prefix="_"+locale+"/";
                for(String page:PAGES) {
                    String path=ROOT+prefix+page+".md";
                    var text=lines(path);
                    var article=parse(parser,text,path);
                    must(shape(article).equals(baselineShape.get(page)),"Native guide structure differs: "+path);
                    must(links(text,prefix).equals(baselineLinks.get(page)),"Localized links differ: "+path);
                    if(page.equals("achievements")) {checkTierTable(article,economy,locale);tierRows+=30;}
                    pages++;
                }
                System.out.println("Localized guide coverage "+locale+": 41 native pages / 2,017 native language keys");
            }
        }finally{Language.inject(previous);}
        must(pages==615&&files==60&&keys==30_255&&tierRows==450,"Unexpected test totals");
        System.out.println("LocalizedGuideCoverageTest PASS: "+pages+" localized native pages, "+files+
            " native language files, "+keys+" language entries, "+tierRows+" rendered tier rows");
    }
}
