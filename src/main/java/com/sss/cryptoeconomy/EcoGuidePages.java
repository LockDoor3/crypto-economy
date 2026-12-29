package com.sss.cryptoeconomy;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;

/** Reads the small Markdown subset used by the bundled guide, without requiring GuideME. */
final class EcoGuidePages {
    private EcoGuidePages() {}

    static final List<String> GAMES = List.of("crash","mines","roulette","upgrader","cases","slots","lottery","plinko","games_profile");
    static final List<String> CATEGORIES = List.of("laptop","hardware","mining","shop","exchange","realty","games");
    static final String LINK_PREFIX = "guide://page/";
    private static final String ROOT = "guides/crypto_economy/guide/";
    private static final Pattern ATTRIBUTE = Pattern.compile("\\bid=\"([^\"]+)\"");
    private static final Pattern SCALE = Pattern.compile("\\bscale=\"([123])\"");
    private static final Pattern INLINE = Pattern.compile("\\[([^]]+)]\\(([a-z0-9_-]+)\\.md\\)|\\*\\*([^*]+)\\*\\*|[\u0060]([^\u0060]+)[\u0060]");

    sealed interface Block permits Prose, Heading, Recipe, Picture, Table {}
    record Prose(Component text) implements Block {}
    record Heading(Component text) implements Block {}
    record Recipe(ResourceLocation item) implements Block {}
    record Icon(ItemStack item, int size) {}
    record Picture(List<Icon> icons) implements Block {}
    record Table(List<List<Component>> rows) implements Block {}
    record Article(Component title, ItemStack icon, List<Block> blocks) {}

    static Article load(Minecraft mc,String id) {
        if(mc==null)return null;
        String filename=("home".equals(id)?"index":id)+".md";
        String selected=mc.getLanguageManager().getSelected();
        String localized=selected!=null && selected.matches("[a-z]{2,3}_[a-z]{2,3}") && !"en_us".equals(selected) ? "_"+selected+"/" : "";
        Article article=read(mc,localized+filename);
        return article==null&&!localized.isEmpty()?read(mc,filename):article;
    }

    private static Article read(Minecraft mc,String path) {
        var resource=mc.getResourceManager().getResource(ResourceLocation.fromNamespaceAndPath("crypto_economy",ROOT+path));
        if(resource.isEmpty())return null;
        try(var reader=resource.get().openAsReader()) {
            List<String> lines=new ArrayList<>();
            String line;int chars=0;
            while((line=reader.readLine())!=null) {
                chars+=line.length()+1;
                if(chars>65_536)return null;
                lines.add(line.strip());
            }
            return parse(lines);
        } catch(IOException unavailable) {
            return null;
        }
    }

    private static Article parse(List<String> lines) {
        if(lines.isEmpty()||!lines.get(0).equals("---"))return null;
        Component title=Component.empty();ItemStack icon=ItemStack.EMPTY;
        int offset=1;
        for(;offset<lines.size()&&!lines.get(offset).equals("---");offset++) {
            String line=lines.get(offset);
            if(line.startsWith("title: "))title=Component.literal(headerValue(line));
            if(line.startsWith("icon: "))icon=stack(ResourceLocation.tryParse(headerValue(line)));
        }
        List<Block> blocks=new ArrayList<>();
        for(int i=offset+1;i<lines.size();i++) {
            String line=lines.get(i);
            if(line.isEmpty()||line.startsWith("# "))continue;
            if(line.startsWith("## "))blocks.add(new Heading(inline(line.substring(3))));
            else if(line.startsWith("<RecipesFor ")) {
                ResourceLocation item=tagId(line);
                if(item!=null)blocks.add(new Recipe(item));
            } else if(line.startsWith("<ItemImage ")) {
                Icon item=picture(line);
                if(item!=null)blocks.add(new Picture(List.of(item)));
            } else if(line.equals("<Row>")) {
                List<Icon> icons=new ArrayList<>();
                while(i+1<lines.size()&&!lines.get(i+1).equals("</Row>")) {
                    String child=lines.get(++i);
                    if(child.startsWith("<ItemImage ")) {
                        Icon item=picture(child);
                        if(item!=null)icons.add(item);
                    }
                }
                if(i+1<lines.size())i++;
                if(!icons.isEmpty())blocks.add(new Picture(List.copyOf(icons)));
            } else if(line.length()>=2&&line.startsWith("|")&&line.endsWith("|")) {
                List<List<Component>> rows=new ArrayList<>();
                do {
                    String[] cells=line.substring(1,line.length()-1).split("\\|",-1);
                    if(cells.length>=2&&cells.length<=4) {
                        List<Component> columns=new ArrayList<>();
                        boolean separator=true;
                        for(String cell:cells) {
                            String text=cell.strip();
                            separator&=text.matches(":?-{3,}:?");
                            columns.add(inline(text));
                        }
                        if(!separator)rows.add(List.copyOf(columns));
                    }
                    if(i+1>=lines.size())break;
                    line=lines.get(i+1);
                    if(line.length()<2||!line.startsWith("|")||!line.endsWith("|"))break;
                    i++;
                } while(true);
                if(!rows.isEmpty())blocks.add(new Table(List.copyOf(rows)));
            } else if(!line.startsWith("<")) {
                blocks.add(new Prose(inline(line.startsWith("- ")?"\u2022 "+line.substring(2):line)));
            }
        }
        return title.getString().isBlank()||blocks.isEmpty()?null:new Article(title,icon,List.copyOf(blocks));
    }

    private static String headerValue(String line) {
        String value=line.substring(line.indexOf(':')+1).strip();
        return value.length()>=2&&value.startsWith("\"")&&value.endsWith("\"")?value.substring(1,value.length()-1):value;
    }

    private static Component inline(String line) {
        Matcher matcher=INLINE.matcher(line);
        MutableComponent text=Component.empty();
        int tail=0;
        while(matcher.find()) {
            if(matcher.start()>tail)text.append(line.substring(tail,matcher.start()));
            if(matcher.group(1)!=null) {
                String target=matcher.group(2).equals("index")?"home":matcher.group(2);
                text.append(Component.literal(matcher.group(1)).withStyle(s->s.withColor(0x40D8E9).withUnderlined(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL,LINK_PREFIX+target))));
            } else if(matcher.group(3)!=null)text.append(Component.literal(matcher.group(3)).withStyle(s->s.withBold(true)));
            else text.append(Component.literal(matcher.group(4)));
            tail=matcher.end();
        }
        if(tail<line.length())text.append(line.substring(tail));
        return text;
    }

    private static ResourceLocation tagId(String line) {
        Matcher id=ATTRIBUTE.matcher(line);
        return id.find()?ResourceLocation.tryParse(id.group(1)):null;
    }

    private static Icon picture(String line) {
        ItemStack item=stack(tagId(line));
        Matcher scale=SCALE.matcher(line);
        int size=scale.find()?16*Integer.parseInt(scale.group(1)):16;
        return item.isEmpty()?null:new Icon(item,size);
    }

    private static ItemStack stack(ResourceLocation id) {
        var item=id==null?null:BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        return item==null?ItemStack.EMPTY:new ItemStack(item);
    }
}
