package com.sss.cryptoeconomy;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.regex.Pattern;
import net.minecraft.locale.Language;

/** Native 26.3 guide parser and language loader; fails, never silently skips missing locale files. */
public final class LocalizedGuideCoverageTest {
    private static final String ROOT="/assets/crypto_economy/guides/crypto_economy/guide/";
    private static final String[] MODULES={"crypto_economy","crypto_exchange","crypto_mining","gambling"};
    private static final String[] EXTRA={"de_de","es_es","fr_fr","it_it","ja_jp","ko_kr","nl_nl","pl_pl","pt_br","tr_tr","uk_ua","zh_cn","zh_tw","cs_cz","id_id"};
    private static final Pattern LINK=Pattern.compile("\\]\\(([^)]+)\\)");
    private static final Pattern TAG=Pattern.compile("<[^>]+>");
    private static final Pattern CODE=Pattern.compile("\u0060([^\u0060]+)\u0060");
    private static final Pattern FORMAT=Pattern.compile("%(?:[1-9]\\d*\\$)?s|%%");
    private static final Pattern STYLE=Pattern.compile("\u00a7.");
    private static void must(boolean v,String info){if(!v)throw new AssertionError(info);}
    private static Map<String,Integer> matches(Pattern p,String text){
        Map<String,Integer> out=new TreeMap<>();
        var m=p.matcher(text);while(m.find())out.merge(m.group(),1,Integer::sum);return out;
    }
    private static InputStream resource(String path){
        return Objects.requireNonNull(LocalizedGuideCoverageTest.class.getResourceAsStream(path),"Missing locale resource "+path);
    }
    private static String text(String path)throws Exception{
        try(var in=resource(path)){return new String(in.readAllBytes(),StandardCharsets.UTF_8);}
    }
    private static Map<String,String> language(String module,String locale)throws Exception{
        Map<String,String> data=new HashMap<>();
        try(var in=resource("/assets/"+module+"/lang/"+locale+".json")){
            Language.loadFromJson(in,(k,v)->{must(data.putIfAbsent(k,v)==null,"Duplicate key "+module+"/"+locale+"/"+k);});
        }
        must(!data.isEmpty(),"Empty native language "+module+"/"+locale);return data;
    }
    private static List<String> signature(EcoGuidePages.Article a){
        List<String> out=new ArrayList<>();
        for(var block:a.blocks()){
            if(block instanceof EcoGuidePages.Table t)out.add("Table"+t.rows().stream().map(List::size).toList());
            else if(block instanceof EcoGuidePages.Recipe r)out.add("Recipe:"+r.item());
            else if(block instanceof EcoGuidePages.Picture p)out.add("Picture:"+p.icons().stream().map(i->i.size()).toList());
            else out.add(block.getClass().getSimpleName());
        }
        return out;
    }
    private static void bootstrap()throws Exception{
        com.sss.cryptoeconomy.realty.PortRealtyBootstrap.prepare();
        net.minecraft.SharedConstants.tryDetectVersion();
        var boot=net.minecraft.server.Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        net.minecraft.core.registries.BuiltInRegistries.bootStrap();
        var registry=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
        var ids=List.of("book","quartz","redstone","iron_ingot","redstone_torch","paper","furnace","iron_block","blast_furnace",
                "gold_nugget","emerald","hopper","gold_ingot","blaze_rod","chest","bricks","compass","barrier","firework_star","netherite_ingot","anvil","clock","firework_rocket","slime_ball","tnt");
        var items=ids.stream().map(id->net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.Identifier.parse("minecraft:"+id)).orElseThrow()).toArray(net.minecraft.world.item.Item[]::new);
        com.sss.cryptoeconomy.realty.PortRealtyBootstrap.bindTestItems(registry,items);
    }
    private static EcoGuidePages.Article parse(Method method,String content,String label)throws Exception{
        must(content.length()<65536,"Guide too long "+label);
        var article=(EcoGuidePages.Article)method.invoke(null,content.lines().map(String::strip).toList());
        must(article!=null&&!article.title().getString().isBlank()&&!article.blocks().isEmpty(),"Native article missing title/body "+label);
        return article;
    }
    public static void main(String[] args)throws Exception{
        bootstrap();
        var method=EcoGuidePages.class.getDeclaredMethod("parse",List.class);method.setAccessible(true);
        var locales=new ArrayList<String>();locales.add("ru_ru");
        if(args.length==0||!"--base-only".equals(args[0]))locales.addAll(List.of(EXTRA));
        Path guide=Path.of("src/main/resources/assets/crypto_economy/guides/crypto_economy/guide");
        List<String> pages;
        try(var files=Files.list(guide)){pages=files.filter(f->f.getFileName().toString().endsWith(".md")).map(f->f.getFileName().toString()).sorted().toList();}
        must(pages.size()==41,"Expected 41 pages, found "+pages.size());
        int parsed=0, keys=0;
        for(String page:pages){
            String en=text(ROOT+page);var original=parse(method,en,page);parsed++;
            for(String locale:locales){
                String label=locale+"/"+page, tr=text(ROOT+"_"+locale+"/"+page);
                var got=parse(method,tr,label);parsed++;
                // RU predates machine-translated fixtures; preserve old native pages without applying new exact-structure contract.
                if(!"ru_ru".equals(locale)){
                    must(!en.equals(tr),"Identical EN page "+label);
                    must(matches(LINK,en).equals(matches(LINK,tr)),"Changed link targets "+label);
                    must(matches(TAG,en).equals(matches(TAG,tr)),"Changed tags "+label);
                    must(matches(CODE,en).equals(matches(CODE,tr)),"Changed code spans "+label);
                    must(signature(original).equals(signature(got)),"Native parsed block geometry changed "+label);
                }
                var links=LINK.matcher(tr);
                while(links.find()){
                    String target=links.group(1);
                    if(target.matches("[a-z0-9_-]+\\.md"))
                        must(LocalizedGuideCoverageTest.class.getResource(ROOT+"_"+locale+"/"+target)!=null,"Missing localized link "+label+" -> "+target);
                }
            }
        }
        for(String module:MODULES){
            var en=language(module,"en_us");
            int expected=Map.of("crypto_economy",1045,"crypto_exchange",437,"crypto_mining",87,"gambling",448).get(module);
            must(en.size()==expected,"Incorrect native EN key count "+module+": "+en.size());
            String teamsPrefix="gui.crypto_economy.teams.";
            var teams=en.keySet().stream().filter(k->k.startsWith(teamsPrefix)).collect(java.util.stream.Collectors.toUnmodifiableSet());
            if("crypto_economy".equals(module))must(teams.size()==71,"Incorrect native Teams key count: "+teams.size());
            for(String locale:locales){
                var tr=language(module,locale);
                must(tr.keySet().containsAll(en.keySet()),"Missing native language keys "+module+"/"+locale);
                if("crypto_economy".equals(module))must(tr.keySet().stream().filter(k->k.startsWith(teamsPrefix)).collect(java.util.stream.Collectors.toUnmodifiableSet()).equals(teams),"Incorrect native Teams key set "+locale);
                if(!"ru_ru".equals(locale)) must(tr.keySet().equals(en.keySet()) && tr.size()==expected,"Incorrect native locale key set "+module+"/"+locale);
                for(var entry:en.entrySet()){
                    String k=entry.getKey(),value=tr.get(k);
                    must(!value.isBlank(),"Blank "+module+"/"+locale+"/"+k);
                    if(!"ru_ru".equals(locale)||k.startsWith(teamsPrefix)){
                        must(matches(FORMAT,entry.getValue()).equals(matches(FORMAT,value)),"Format mismatch "+module+"/"+locale+"/"+k);
                        must(matches(STYLE,entry.getValue()).equals(matches(STYLE,value)),"Style mismatch "+module+"/"+locale+"/"+k);
                    }
                    keys++;
                }
            }
        }
        System.out.println("PASS: native guide parsed "+parsed+" pages; native Language loaded and checked "+keys+" locale entries; locales="+locales);
    }
}
