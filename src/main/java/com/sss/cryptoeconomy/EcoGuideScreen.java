package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.client.EconomyScrollbar;
import com.sss.cryptoeconomy.client.EconomyStyle;
import com.sss.cryptoeconomy.client.MenuNavigationPress;
import com.sss.cryptoeconomy.client.MenuCloseKeys;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.neoforged.fml.ModList;
import net.minecraft.core.registries.BuiltInRegistries;

/** Standalone client guide. Reads only guide text, items and the current world's recipes. */
public final class EcoGuideScreen extends Screen implements com.sss.cryptoeconomy.client.ShopIconResolution{
    private static final int BAR=18, TOOL=17, ROW=11, PAD=5, SCROLL_BAR=EconomyScrollbar.WIDTH;
    private static final int NAV=150, TAB=15, READING=420, WIDE=READING+NAV;
    private static final Identifier COMPACT_FONT = Identifier.fromNamespaceAndPath("minecraft","uniform");
    private static final int TEXT=0xFFCECFD1, DIM=0xFFA8ADB2, LINK=0xFF48D8E6, BRIGHT=0xFFF3F5F6;
    private static final String HOME="home";
    private enum Tool { SEARCH, BACK, FORWARD, WIDTH, CLOSE }
    private enum Drag { NONE, INDEX, ARTICLE }
    private record Visit(String id, int scroll) {}
    private record IndexRow(String id, String group, Component name, ItemStack icon, int depth, boolean folder) {}
    private interface Element { int y(); int h(); }
    private record TextLine(int y,int h,int indent,FormattedCharSequence text) implements Element {}
    private record PageLink(int y,int h,String id,GuideLabel label,ItemStack icon) implements Element {
        int endX(){return 13+label.width();}
    }

    /** The same fitted glyphs define the rendered string, underline, mouse and keyboard target. */
    record GuideLabel(FormattedCharSequence visible,int width,boolean clipped) {
        static GuideLabel fit(Font font,Component styled,int max) {
            var full=styled.getVisualOrderText();
            int width=font.width(full);
            if(width<=max)return new GuideLabel(full,width,false);
            var marker=FormattedText.of("\u2026",styled.getStyle());
            int markerWidth=font.width(marker);
            if(max<=0||markerWidth>max)return new GuideLabel(FormattedCharSequence.EMPTY,0,true);
            var prefix=font.substrByWidth(styled,max-markerWidth);
            var visible=Language.getInstance().getVisualOrder(FormattedText.composite(prefix,marker));
            return new GuideLabel(visible,font.width(visible),true);
        }
    }
    private record Section(int y,int h,List<FormattedCharSequence> lines,int underline) implements Element {}
    private record RecipeBox(int y,int h,Identifier item,List<Recipe<?>> options,int index) implements Element {}
    private record ArticleTarget(int x,int y,int w,int h,String link,RecipeBox recipe) {
        boolean sameAction(ArticleTarget other){
            return link!=null?link.equals(other.link):other.recipe!=null&&recipe.item().equals(other.recipe.item());
        }
    }
    private record PictureRow(int y,int h,List<EcoGuidePages.Icon> icons,int size) implements Element {}
    private record TableRow(int y,int h,List<List<FormattedCharSequence>> cells,int[] edges,int row) implements Element {}

    private final Screen returnScreen;
    private final Map<String,EcoGuideContent.Page> pages=new LinkedHashMap<>();
    private final Map<String,EcoGuidePages.Article> articles=new HashMap<>();
    private final Map<String,List<EcoGuideContent.Page>> groups=new LinkedHashMap<>();
    private final Map<String,String> searchIndex=new HashMap<>();
    private final Set<String> folded=new HashSet<>();
    private final List<Visit> back=new ArrayList<>(), forward=new ArrayList<>();
    private final List<IndexRow> index=new ArrayList<>();
    private final List<Element> article=new ArrayList<>();
    private final List<ArticleTarget> articleTargets=new ArrayList<>();
    private final Map<Identifier,List<Recipe<?>>> recipeCache=new HashMap<>();
    private final Map<Identifier,Integer> recipeChoice=new HashMap<>();
    private String current;
    private String query="";
    private boolean fullWidth=true, searching, narrowPinned;
    private long navFrame;
    private float openness;
    private EditBox search;
    private Drag drag=Drag.NONE;
    private final GuideScrollMotion indexMotion=new GuideScrollMotion(),articleMotion=new GuideScrollMotion();
    private final EconomyStyle.Motion closeMotion=new EconomyStyle.Motion();
    private final MenuNavigationPress closeNavigation=new MenuNavigationPress(()->minecraft!=null&&minecraft.gui.screen()==this,()->com.sss.cryptoeconomy.client.GuiInput.held(0));
    private int grabOffset, indexScroll, articleScroll, docHeight, toolbarFocus=-1, indexFocus=-1, indexTop;
    private boolean navKeyboard;
    private int articleFocus=-1;
    private int layoutY, articleLayoutWidth;
    private boolean narrowDocked;

    public EcoGuideScreen(Screen returnScreen,String initialPage) {
        super(Component.literal("Crypto Economy"));
        this.returnScreen=returnScreen;
        Minecraft mc=Minecraft.getInstance();
        for(var p:EcoGuideContent.pages())addPage(p,EcoGuidePages.load(mc,p.id()),!HOME.equals(p.id()));
        Component games=Component.translatable("guide.crypto_economy.category.games");
        for(String id:EcoGuidePages.GAMES){
            var article=EcoGuidePages.load(mc,id);
            if(article!=null)addPage(new EcoGuideContent.Page(id,games,article.icon(),article.title(),List.of(),List.of()),article,true);
        }
        for(String category:EcoGuidePages.CATEGORIES){
            String id="category-"+category;
            var article=EcoGuidePages.load(mc,id);
            if(article!=null)addPage(new EcoGuideContent.Page(id,article.title(),article.icon(),article.title(),List.of(),List.of()),article,false);
        }
        current=initialPage!=null&&pages.containsKey(initialPage)?initialPage:
                pages.containsKey(HOME)?HOME:pages.keySet().stream().findFirst().orElse("");
    }

    private void addPage(EcoGuideContent.Page fallback,EcoGuidePages.Article article,boolean indexed){
        var p=article==null?fallback:new EcoGuideContent.Page(fallback.id(),fallback.category(),
                article.icon().isEmpty()?fallback.icon():article.icon(),article.title(),fallback.paragraphs(),fallback.recipes());
        if(pages.putIfAbsent(p.id(),p)!=null)return;
        if(indexed)groups.computeIfAbsent(p.category().getString(),ignored->new ArrayList<>()).add(p);
        StringBuilder text=new StringBuilder(p.title().getString()).append(' ').append(p.category().getString());
        if(article!=null){
            articles.put(p.id(),article);
            for(var block:article.blocks()){
                if(block instanceof EcoGuidePages.Prose prose)text.append(' ').append(prose.text().getString());
                else if(block instanceof EcoGuidePages.Heading heading)text.append(' ').append(heading.text().getString());
                else if(block instanceof EcoGuidePages.Table table)
                    for(var row:table.rows())for(var cell:row)text.append(' ').append(cell.getString());
            }
        }else for(var paragraph:p.paragraphs())text.append(' ').append(paragraph.getString());
        searchIndex.put(p.id(),text.toString().toLowerCase(Locale.ROOT));
    }

    private static Component ui(String key,String fallback,Object... args){
        return Component.translatableWithFallback("crypto_economy.guide.ui."+key,fallback,args);
    }
    private static Component toolName(Tool t) {
        return switch(t) {
            case SEARCH -> ui("search","Search"); case BACK -> ui("back","Back");
            case FORWARD -> ui("forward","Forward"); case WIDTH -> ui("reading_width","Toggle reading width");
            case CLOSE -> Component.translatable("gui.close");
        };
    }

    @Override protected void init(){
        closeNavigation.cancel();drag=Drag.NONE;
        narrowDocked=!wide()&&(searching||narrowPinned||navKeyboard);
        openness=wide()||narrowDocked?1f:0f; navFrame=System.nanoTime();
        search=new EditBox(font,frameLeft()+4,BAR+3,expandedNavWidth()-9,14,ui("search_hint","Search the guide"));
        search.setMaxLength(100);
        search.setHint(ui("search_hint","Search the guide"));
        search.setValue(query);
        search.setResponder(value->{query=value;indexScroll=indexMotion.jump(0,maxIndex());indexFocus=-1;rebuildIndex();});
        search.setCanLoseFocus(true);
        search.setVisible(searching);
        addWidget(search); // manually rendered inside the contents pane, but still narratable/focusable
        if(searching){setFocused(search);articleFocus=-1;}
        if(toolbarFocus==Tool.WIDTH.ordinal()&&!enabled(Tool.WIDTH))toolbarFocus=-1;
        rebuildIndex();
        rebuildArticle();
        revealCurrentIndex();
    }

    private static Component compact(Component text){
        return Component.empty().withStyle(Style.EMPTY.withFont(new net.minecraft.network.chat.FontDescription.Resource(COMPACT_FONT))).append(text);
    }
    private boolean wide(){return width>=WIDE;}
    private int frameLeft(){return fullWidth?0:Math.max(0,(width-WIDE)/2);}
    private int frameRight(){return fullWidth?width:Math.min(width,frameLeft()+WIDE);}
    private boolean canToggleWidth(){return width>WIDE;}
    private int expandedNavWidth(){return wide()?NAV:Math.min(NAV,Math.max(TAB+6,frameRight()-frameLeft()-170));}
    private int navWidth(){return wide()?NAV:TAB+Math.round((expandedNavWidth()-TAB)*openness);}
    private int navRight(){return frameLeft()+navWidth();}
    private int docX(){return frameLeft()+(wide()||narrowDocked?expandedNavWidth():TAB)+PAD;}
    private int docTop(){return BAR+PAD;}
    private int docWidth(){return Math.max(24,frameRight()-docX()-PAD-SCROLL_BAR);}
    private void updateNav(double mx,double my){
        long now=System.nanoTime();
        boolean hover=mx>=frameLeft()&&mx<navRight()&&my>=BAR;
        boolean show=wide()||narrowPinned||searching||navKeyboard||hover||drag==Drag.INDEX;
        float dt=Mth.clamp((now-navFrame)/100_000_000f,0f,1f);
        openness=Mth.clamp(openness+(show?dt:-dt),0f,1f);
        // Reserve the complete sidebar while it is visible. Reflow once, not every animation frame.
        narrowDocked=!wide()&&(show||openness>0f);
        navFrame=now;
        if(docWidth()!=articleLayoutWidth)rebuildArticle();
    }
    private int docView(){return Math.max(1,height-docTop()-2);}
    private int indexView(){return Math.max(1,height-indexTop-2);}
    private int maxIndex(){return Math.max(0,index.size()*ROW-indexView());}
    private int maxArticle(){return Math.max(0,docHeight-docView());}
    private static int clampScroll(int value,int upper){return Mth.clamp(value,0,Math.max(0,upper));}

    private void rebuildIndex(){
        indexTop=BAR+(searching?21:2);
        index.clear();
        String needle=query.strip().toLowerCase(Locale.ROOT);
        EcoGuideContent.Page home=pages.get(HOME);
        if(home!=null && (needle.isEmpty()||searchIndex.get(HOME).contains(needle)))
            index.add(new IndexRow(HOME,"",home.title(),home.icon(),0,false));
        for(var group:groups.entrySet()){
            List<EcoGuideContent.Page> matching=group.getValue().stream()
                    .filter(p->needle.isEmpty()||searchIndex.get(p.id()).contains(needle)).toList();
            if(matching.isEmpty())continue;
            var first=matching.get(0);
            index.add(new IndexRow(null,group.getKey(),first.category(),first.icon(),0,true));
            if(!needle.isEmpty()||!folded.contains(group.getKey()))
                for(var page:matching)
                    index.add(new IndexRow(page.id(),group.getKey(),page.title(),page.icon(),1,false));
        }
        indexScroll=indexMotion.jump(indexScroll,maxIndex());
        if(indexFocus>=index.size())indexFocus=-1;
    }

    private void revealCurrentIndex(){
        if(indexView()<ROW)return;
        for(int i=0;i<index.size();i++)if(current.equals(index.get(i).id())){ensureIndexVisible(i);break;}
    }
    private void ensureIndexVisible(int i){
        int y=i*ROW;
        if(y<indexScroll)indexScroll=y;
        else if(y+ROW>indexScroll+indexView())indexScroll=y+ROW-indexView();
        indexScroll=indexMotion.jump(indexScroll,maxIndex());
    }

    private void paragraph(Component text){
        for(var line:font.split(compact(text),docWidth())){
            article.add(new TextLine(layoutY,font.lineHeight+1,0,line));layoutY+=font.lineHeight+1;
        }
        layoutY+=4;
    }
    private void section(Component label){
        var lines=font.split(label.copy().withStyle(net.minecraft.ChatFormatting.BOLD),docWidth());
        if(lines.isEmpty())return;
        int lineHeight=font.lineHeight+1;
        int h=Math.max(ROW+5,lines.size()*lineHeight+5);
        int underline=lines.stream().mapToInt(line->font.width(line)).max().orElse(0);
        article.add(new Section(layoutY,h,List.copyOf(lines),Math.min(docWidth(),underline)));layoutY+=h;
    }
    private List<Recipe<?>> recipes(Identifier id){
        if(minecraft==null||minecraft.level==null)return List.of();
        return recipeCache.computeIfAbsent(id,key->List.copyOf(EcoGuideRecipes.find(minecraft,key)));
    }
    private void addRecipe(Identifier output){
        List<Recipe<?>> options=recipes(output);
        if(options.isEmpty())return;
        int selected=clampScroll(recipeChoice.getOrDefault(output,0),options.size()-1);
        int h=Math.max(1,EcoGuideRecipes.height(options.get(selected)))+(options.size()>1?ROW+1:0);
        article.add(new RecipeBox(layoutY,h,output,options,selected));
        layoutY+=h+5;
    }

    private void addTable(EcoGuidePages.Table table){
        int columns=table.rows().get(0).size();
        int[] edges=new int[columns+1];
        for(int i=1;i<=columns;i++)edges[i]=docWidth()*i/columns;
        int row=0;
        for(var cells:table.rows()){
            if(cells.size()!=columns)continue;
            List<List<FormattedCharSequence>> wrapped=new ArrayList<>();
            int maxLines=1;
            for(int i=0;i<columns;i++){
                Component value=row==0?cells.get(i).copy().withStyle(net.minecraft.ChatFormatting.BOLD):cells.get(i);
                var lines=font.split(compact(value),Math.max(1,edges[i+1]-edges[i]-8));
                wrapped.add(lines);maxLines=Math.max(maxLines,lines.size());
            }
            int h=maxLines*(font.lineHeight+1)+7;
            article.add(new TableRow(layoutY,h,wrapped,edges,row++));
            layoutY+=h;
        }
        layoutY+=5;
    }

    private void addArticle(EcoGuidePages.Article page){
        Set<Identifier> addedRecipes=new HashSet<>();
        for(var block:page.blocks()){
            if(block instanceof EcoGuidePages.Prose p)paragraph(p.text());
            else if(block instanceof EcoGuidePages.Heading h)section(h.text());
            else if(block instanceof EcoGuidePages.Recipe r&&addedRecipes.add(r.item()))addRecipe(r.item());
            else if(block instanceof EcoGuidePages.Table t)addTable(t);
            else if(block instanceof EcoGuidePages.Picture p){
                int maxSize=p.icons().stream().mapToInt(EcoGuidePages.Icon::size).max().orElse(16);
                int size=Math.min(maxSize,Math.max(1,docWidth()/p.icons().size()-4));
                article.add(new PictureRow(layoutY,size+4,p.icons(),size));layoutY+=size+7;
            }
        }
        // Keep the installed world's recipes discoverable even if a resource pack omitted the recipe tags.
        var metadata=pages.get(current);
        if(metadata!=null)for(var output:metadata.recipes())if(addedRecipes.add(output))addRecipe(output);
    }

    /** Called on recipe/datapack refresh; no registry scans in a render tick. */
    public void recipesChanged(){
        recipeCache.clear();
        if(font!=null)rebuildArticle();
    }
    private void rebuildArticle(){
        article.clear();layoutY=1;articleLayoutWidth=docWidth();
        var page=pages.get(current);
        var shared=articles.get(current);
        if(shared!=null)addArticle(shared);
        else if(page!=null){
            var prose=page.paragraphs();
            if(!prose.isEmpty())paragraph(prose.get(0));
            new LinkedHashSet<>(page.recipes()).forEach(this::addRecipe);
            for(int i=1;i<prose.size();i++)paragraph(prose.get(i));
            if(HOME.equals(current)){
                for(var group:groups.values()){
                    if(group.isEmpty())continue;
                    section(group.get(0).category());
                    for(var child:group){
                        var label=GuideLabel.fit(font,compact(child.title()),docWidth()-13);
                        article.add(new PageLink(layoutY,ROW+1,child.id(),label,child.icon()));layoutY+=ROW+1;
                    }
                    layoutY+=4;
                }
            }
        }
        docHeight=layoutY+3;
        articleScroll=articleMotion.jump(articleScroll,maxArticle());
        rebuildArticleTargets();
        var target=focusedArticle();
        if(target!=null)ensureArticleVisible(target);
    }

    private void rebuildArticleTargets(){
        int previous=articleFocus;
        ArticleTarget old=focusedArticle();
        articleTargets.clear();
        for(Element e:article){
            if(e instanceof PageLink l){
                articleTargets.add(new ArticleTarget(0,l.y(),l.endX(),l.h(),l.id(),null));
            }else if(e instanceof TextLine l){
                addLinkTargets(l.text(),l.indent(),l.y(),docWidth()-l.indent());
            }else if(e instanceof TableRow t){
                for(int line=0;line<(t.h()-7)/(font.lineHeight+1);line++){
                    for(int i=0;i<t.cells().size();i++){
                        if(line<t.cells().get(i).size())addLinkTargets(t.cells().get(i).get(line),
                                t.edges()[i]+4,t.y()+4+line*(font.lineHeight+1),t.edges()[i+1]-t.edges()[i]-8);
                    }
                }
            }else if(e instanceof RecipeBox b&&b.options().size()>1){
                articleTargets.add(new ArticleTarget(0,b.y(),Math.min(docWidth(),font.width(recipeSelector(b))),ROW+1,null,b));
            }
        }
        // Keep the focused action as the article reflows or a recipe card changes height.
        articleFocus=-1;
        if(old==null)return;
        for(int i=0;i<articleTargets.size();i++){
            if(old.sameAction(articleTargets.get(i))&&(articleFocus<0||
                    Math.abs(i-previous)<Math.abs(articleFocus-previous)))articleFocus=i;
        }
    }

    private void addLinkTargets(FormattedCharSequence text,int x,int y,int maxWidth){
        if(maxWidth<=0||text.accept((index,style,codepoint)->guideLink(style)==null))return;
        float[] position={0,0};
        String[] active={null};
        text.accept((index,style,codepoint)->{
            String link=guideLink(style);
            if(!java.util.Objects.equals(link,active[0])){
                addLinkTarget(active[0],x,y,maxWidth,position[1],position[0]);
                active[0]=link;
                position[1]=position[0];
            }
            position[0]+=font.getSplitter().stringWidth(FormattedCharSequence.codepoint(codepoint,style));
            return position[0]<maxWidth;
        });
        addLinkTarget(active[0],x,y,maxWidth,position[1],position[0]);
    }

    private void addLinkTarget(String id,int x,int y,int maxWidth,float from,float to){
        int left=Mth.floor(from),right=Math.min(maxWidth,Mth.ceil(to));
        if(id!=null&&right>left)articleTargets.add(new ArticleTarget(x+left,y,right-left,font.lineHeight+1,id,null));
    }

    private ArticleTarget focusedArticle(){
        return articleFocus<0||articleFocus>=articleTargets.size()?null:articleTargets.get(articleFocus);
    }

    private void ensureArticleVisible(ArticleTarget target){
        if(target.y()<articleScroll)articleScroll=target.y();
        else if(target.y()+target.h()>articleScroll+docView())articleScroll=target.y()+target.h()-docView();
        articleScroll=articleMotion.jump(articleScroll,maxArticle());
    }

    private static String recipeSelector(RecipeBox box){return "<   >   "+(box.index()+1)+"/"+box.options().size();}

    private void cycleRecipe(RecipeBox b,int step){
        recipeChoice.put(b.item(),Math.floorMod(b.index()+step,b.options().size()));
        rebuildArticle();
    }

    private void navigate(String id,boolean remember,int at){
        if(!pages.containsKey(id))return;
        if(remember && current.equals(id))return;
        if(remember){back.add(new Visit(current,articleScroll));if(back.size()>96)back.remove(0);forward.clear();}
        current=id;articleFocus=-1;articleScroll=at;folded.remove(pages.get(id).category().getString());
        rebuildIndex();rebuildArticle();revealCurrentIndex();
    }
    private void history(boolean next){
        var from=next?forward:back;var to=next?back:forward;
        if(from.isEmpty())return;
        Visit v=from.remove(from.size()-1);to.add(new Visit(current,articleScroll));navigate(v.id(),false,v.scroll());
    }
    private void toggleSearch(){
        searching=!searching;
        if(searching)openness=1f;
        if(search!=null){
            search.setX(frameLeft()+4);search.setWidth(expandedNavWidth()-9);search.setVisible(searching);
            if(searching){setFocused(search);search.setFocused(true);}
            else{search.setValue("");search.setFocused(false);setFocused(null);}
        }
        navKeyboard=false;toolbarFocus=-1;articleFocus=-1;rebuildIndex();rebuildArticle();
    }
    private void toggleWidth(){
        if(!canToggleWidth())return;
        fullWidth=!fullWidth;
        if(search!=null)search.setX(frameLeft()+4);
        rebuildIndex();rebuildArticle();
    }
    private void activate(Tool t){
        switch(t){case SEARCH->toggleSearch();case BACK->history(false);case FORWARD->history(true);
        case WIDTH->toggleWidth();case CLOSE->closeNow();}
    }
    private void queueClose(){closeNavigation.requestClose("close",this::onClose);}
    private void closeNow(){closeNavigation.closeNow("close",this::onClose);}
    private boolean enabled(Tool t){
        return switch(t){
            case BACK->!back.isEmpty();
            case FORWARD->!forward.isEmpty();
            case WIDTH->canToggleWidth();
            default->true;
        };
    }
    private int toolX(Tool t){return frameRight()-(Tool.values().length-t.ordinal())*TOOL-1;}
    private Tool toolbarAt(double x,double y){
        if(y<0||y>=BAR)return null;
        for(Tool t:Tool.values())if(x>=toolX(t)&&x<toolX(t)+TOOL)return t;
        return null;
    }
    private void clickIndex(int i){
        if(i<0||i>=index.size())return;
        IndexRow r=index.get(i);
        if(r.folder()){
            if(!query.isBlank())return;
            if(!folded.add(r.group()))folded.remove(r.group());
            rebuildIndex();return;
        }
        navigate(r.id(),true,0);
    }
    private int indexAt(double x,double y){
        if(navWidth()<TAB+6||x<frameLeft()||x>=navRight()-SCROLL_BAR||y<indexTop||y>=indexTop+indexView())return -1;
        int i=((int)y-indexTop+indexScroll)/ROW;
        return i>=0&&i<index.size()?i:-1;
    }

    private static final int[] SEARCH={0x38,0x44,0x44,0x38,0x08,0x04,0x02},
            BACK={0x10,0x20,0x7E,0x7E,0x20,0x10,0},NEXT={0x08,0x04,0x7E,0x7E,0x04,0x08,0},
            TOGGLE={0x42,0x66,0x7E,0x7E,0x66,0x42,0},CLOSE={0x42,0x24,0x18,0x18,0x24,0x42,0};
    private static void icon(GuiGraphicsExtractor g,Tool t,int x,int y,int c){
        int[] mask=switch(t){case SEARCH->SEARCH;case BACK->BACK;case FORWARD->NEXT;case WIDTH->TOGGLE;case CLOSE->CLOSE;};
        for(int j=0;j<mask.length;j++)for(int i=0;i<8;i++)if((mask[j]&(0x80>>>i))!=0)g.fill(x+i,y+j,x+i+1,y+j+1,c);
    }
    private static void miniature(GuiGraphicsExtractor g,ItemStack item,int x,int y,int size){
        if(item==null||item.isEmpty())return;
        var pose=g.pose();pose.pushMatrix();
        try { pose.translate(x,y);pose.scale(size/16f,size/16f);g.item(item,0,0); } finally { pose.popMatrix(); }
    }
    private boolean clippedLabel(GuiGraphicsExtractor g,Component text,int x,int y,int max,int color,boolean bold){
        var styled=bold?text.copy().withStyle(ChatFormatting.BOLD):compact(text);
        var label=GuideLabel.fit(font,styled,max);
        if(label.width()>0)g.text(font,label.visible(),x,y,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(color),false);
        return label.clipped();
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float partial){
        // Fixed guide palette, with the game scene left visible underneath. No laptop theme or blur.
        g.fillGradient(0,0,width,height,0xD41F2227,0xC5202326);
        updateNav(mx,my);
        long frame=System.nanoTime();
        indexScroll=indexMotion.step(maxIndex(),frame);
        articleScroll=articleMotion.step(maxArticle(),frame);
        int start=frameLeft(),end=frameRight(),nav=navWidth(),edge=navRight();
        g.fill(start,BAR,edge,height,0x63070D12);
        g.fill(start,0,end,BAR,0xD012181F);g.horizontalLine(start,end-1,BAR-1,0xFF747C80);
        var page=pages.get(current);
        if(page!=null)clippedLabel(g,page.title(),start+5,4,toolX(Tool.SEARCH)-start-9,BRIGHT,true);
        Tool hot=toolbarAt(mx,my);
        for(Tool t:Tool.values()){
            boolean on=enabled(t), hover=hot==t && on;
            int x=toolX(t);
            if(t==Tool.CLOSE){
                closeMotion.update(hover||toolbarFocus==t.ordinal());
                float press=closeNavigation.closeDepression("close",0f);
                int alpha=Math.round(160*closeMotion.hover());
                if(alpha>0||press>0)g.fill(x,1,x+TOOL-1,BAR-1,EconomyStyle.mix(EconomyStyle.alpha(0xFF4B5661,alpha),0xCF303A42,press));
                icon(g,t,x+(TOOL-8)/2,(BAR-7)/2+Math.round(press),EconomyStyle.mix(0xFFB8BDC3,0xFFFFFFFF,closeMotion.hover()));
            }else{
                if(hover||toolbarFocus==t.ordinal())g.fill(x,1,x+TOOL-1,BAR-1,0xA04B5661);
                icon(g,t,x+(TOOL-8)/2,(BAR-7)/2,on?(hover?0xFFFFFFFF:0xFFB8BDC3):0xFF555B60);
            }
        }

        Component hoverLabel=null;ItemStack hovered=ItemStack.EMPTY;
        if(nav>TAB+5){
            if(searching&&search!=null)search.extractRenderState(g,mx,my,partial);
            g.enableScissor(start,indexTop,edge-SCROLL_BAR,indexTop+indexView());
            try{
                if(index.isEmpty())clippedLabel(g,ui("no_results","No pages found"),start+4,indexTop+2,nav-8,DIM,false);
                int pointed=indexAt(mx,my), first=indexScroll/ROW;
                for(int i=first;i<index.size();i++){
                    int y=indexTop+i*ROW-indexScroll;if(y>=indexTop+indexView())break;
                    var r=index.get(i);boolean active=current.equals(r.id());
                    if(active || i==pointed || navKeyboard&&i==indexFocus)
                        g.fill(start,y,edge-SCROLL_BAR,y+ROW,active?0xBD302F2B:0x70404950);
                    int x=start+3+r.depth()*7;
                    if(r.folder()){
                        boolean expanded=!query.isBlank()||!folded.contains(r.group());
                        for(int k=0;k<3;k++){
                            if(expanded)g.fill(x+k,y+3+k,x+5-k,y+4+k,0xFFA9B1B6);
                            else g.fill(x+k,y+2+k,x+k+1,y+7-k,0xFFA9B1B6);
                        }
                    }
                    x+=6;miniature(g,r.icon(),x,y+1,9);x+=11;
                    boolean clipped=clippedLabel(g,r.name(),x,y+1,edge-SCROLL_BAR-x-1,active?LINK:r.folder()?BRIGHT:TEXT,false);
                    if(i==pointed&&clipped)hoverLabel=r.name();
                }
            }finally{g.disableScissor();}
            scrollbar(g,edge-SCROLL_BAR,indexTop,indexView(),index.size()*ROW,indexScroll,drag==Drag.INDEX||mx>=edge-SCROLL_BAR&&mx<edge&&my>=indexTop&&my<indexTop+indexView());
        }else{
            for(int i=0;i<3;i++)g.fill(start+4,BAR+5+i*3,start+11,BAR+6+i*3,0xFF929BA1);
        }

        int dx=docX(),top=docTop();boolean inside=mx>=Math.max(dx,edge)&&mx<end-SCROLL_BAR&&my>=top&&my<top+docView();
        g.enableScissor(edge,top,end-SCROLL_BAR,top+docView());
        try{
            for(Element e:article){
                int y=top+e.y()-articleScroll;
                if(y+e.h()<=top)continue;if(y>=top+docView())break;
                if(e instanceof TextLine l){g.text(font,l.text(),dx+l.indent(),y,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(TEXT),false);}
                else if(e instanceof Section s){
                    int rowY=y;
                    for(var line:s.lines()){
                        g.text(font,line,dx,rowY,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(BRIGHT),false);
                        rowY+=font.lineHeight+1;
                    }
                    if(s.underline()>0)g.horizontalLine(dx,dx+s.underline()-1,rowY,0xFF9A9DA1);
                }else if(e instanceof PictureRow p){
                    for(int i=0;i<p.icons().size();i++){
                        var icon=p.icons().get(i);
                        int size=Math.min(p.size(),icon.size());
                        int x=dx+i*(p.size()+4);
                        miniature(g,icon.item(),x,y,size);
                        if(inside&&mx>=x&&mx<x+size&&my>=y&&my<y+size)hovered=icon.item();
                    }
                }else if(e instanceof TableRow t){
                    renderTableRow(g,t,dx,y);
                }else if(e instanceof PageLink l){
                    boolean over=inside&&my>=y&&my<y+l.h()&&mx<dx+l.endX();
                    miniature(g,l.icon(),dx,y,10);
                    if(l.label().width()>0)g.text(font,l.label().visible(),dx+13,y+1,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(over?BRIGHT:LINK),false);
                    if(over&&l.label().width()>0)g.horizontalLine(dx+13,dx+l.endX()-1,y+font.lineHeight+1,BRIGHT);
                }else if(e instanceof RecipeBox b&&minecraft!=null&&minecraft.level!=null){
                    Recipe<?> recipe=b.options().get(b.index());
                    if(b.options().size()>1){
                        g.text(font,recipeSelector(b),dx,y,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(LINK),false);y+=ROW+1;
                    }
                    var access=minecraft.level.registryAccess();
                    EcoGuideRecipes.draw(g,font,dx,y,inside?mx:-10000,inside?my:-10000,recipe,access);
                    if(inside){
                        var pick=EcoGuideRecipes.hovered(dx,y,mx,my,recipe,access);
                        if(pick!=null&&!pick.isEmpty())hovered=pick;
                    }
                }
            }
            var target=focusedArticle();
            if(target!=null){
                int y=top+target.y()-articleScroll+target.h()-1;
                g.horizontalLine(dx+target.x(),dx+target.x()+target.w()-1,y,BRIGHT);
            }
        }finally{g.disableScissor();}
        scrollbar(g,end-SCROLL_BAR,top,docView(),docHeight,articleScroll,drag==Drag.ARTICLE||mx>=end-SCROLL_BAR&&mx<end&&my>=top&&my<top+docView());
        // Tooltips belong to the entire screen, not to the scissored article or transformed item slots.
        if(hot!=null)hoverLabel=hot==Tool.WIDTH&&!canToggleWidth()?
                ui("reading_width_unavailable","Reading width already fits this window"):toolName(hot);
        if(!hovered.isEmpty())renderRecipeTooltip(g,hovered,mx,my);
        else if(hoverLabel!=null)g.setTooltipForNextFrame(font,hoverLabel,mx,my);
    }

    private void renderTableRow(GuiGraphicsExtractor g,TableRow row,int x,int y){
        int right=x+row.edges()[row.edges().length-1];
        int background=row.row()==0?0xff3d4651:(row.row()%2==0?0xff2b323b:0xff262d35);
        g.fill(x,y,right,y+row.h(),background);
        g.fill(x,y+row.h()-1,right,y+row.h(),0xff4b5660);
        for(int i=0;i<row.cells().size();i++){
            int left=x+row.edges()[i],lineY=y+4;
            if(i>0)g.fill(left,y,left+1,y+row.h()-1,0xff4b5660);
            for(var line:row.cells().get(i)){
                g.text(font,line,left+4,lineY,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(row.row()==0?BRIGHT:TEXT),false);
                lineY+=font.lineHeight+1;
            }
        }
    }

    /** Keep vanilla/modded tooltip lines and image; add guide metadata even with F3+H off. */
    private void renderRecipeTooltip(GuiGraphicsExtractor g,ItemStack stack,int x,int y){
        List<Component> lines=new ArrayList<>(Screen.getTooltipFromItem(minecraft,stack));
        Identifier id=BuiltInRegistries.ITEM.getKey(stack.getItem());
        if(id!=null){
            String key=id.toString();
            if(lines.stream().noneMatch(line->key.equalsIgnoreCase(line.getString().strip())))
                lines.add(Component.literal(key).withStyle(ChatFormatting.DARK_GRAY));
            String source=ModList.get().getModContainerById(id.getNamespace())
                    .map(container->container.getModInfo().getDisplayName())
                    .orElse(id.getNamespace().equals("minecraft")?"Minecraft":id.getNamespace());
            if(!source.isBlank() && lines.stream().noneMatch(line->source.equalsIgnoreCase(line.getString().strip())))
                lines.add(Component.literal(source).withStyle(ChatFormatting.BLUE,ChatFormatting.ITALIC));
        }
        // Pass the real stack to Forge so GatherComponents/Pre and item-specific tooltips keep working.
        g.setTooltipForNextFrame(font,lines,stack.getTooltipImage(),stack,x,y);
    }

    private static int thumbSize(int view,int total){
        return Math.min(view,Math.max(10,(int)((long)view*view/Math.max(1,total))));
    }
    private static int thumbY(int view,int total,int scroll){
        return (int)((long)(view-thumbSize(view,total))*scroll/Math.max(1,total-view));
    }
    // Keep the guide's established neutral palette; reuse the shop's scrollbar geometry and shading.
    private static final EconomyStyle.Palette SCROLL_PALETTE=new EconomyStyle.Palette(false,
            0xff202326,0xff34383d,0xff2a2c30,0xff858b8f,0xffa0a7ad,0xff747c80,0xff929ba1,0xff555b60,
            TEXT,DIM,0xff747c80,0xff858b8f,0xff6ba98a,0xffb46868,0xff12181f);
    private static void scrollbar(GuiGraphicsExtractor g,int x,int top,int view,int total,int scroll,boolean active){
        if(total<=view||view<=0)return;
        EconomyScrollbar.draw(g,SCROLL_PALETTE,x,top,SCROLL_BAR,view,top+thumbY(view,total,scroll),thumbSize(view,total),active);
    }
    private boolean beginDrag(Drag which,int mouseY){
        int top=which==Drag.INDEX?indexTop:docTop(),view=which==Drag.INDEX?indexView():docView();
        int total=which==Drag.INDEX?index.size()*ROW:docHeight, scroll=which==Drag.INDEX?indexScroll:articleScroll;
        if(total<=view||mouseY<top||mouseY>=top+view)return false;
        int n=thumbSize(view,total), relative=mouseY-top-thumbY(view,total,scroll);
        drag=which;grabOffset=relative>=0&&relative<n?relative:n/2;dragTo(mouseY);return true;
    }
    private void dragTo(double y){
        if(drag==Drag.NONE)return;
        boolean idx=drag==Drag.INDEX;int top=idx?indexTop:docTop(),view=idx?indexView():docView();
        int total=idx?index.size()*ROW:docHeight,max=Math.max(0,total-view);
        int v=clampScroll((int)Math.round((y-top-grabOffset)*max/Math.max(1,view-thumbSize(view,total))),max);
        if(idx)indexScroll=indexMotion.jump(v,maxIndex());else articleScroll=articleMotion.jump(v,maxArticle());
    }
    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent ceInput, double dx, double dy) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(closeNavigation.pending())return true;
        if(button==0&&drag!=Drag.NONE){dragTo(y);return true;}
        return super.mouseDragged(ceInput,dx,dy);
    }
    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent ceInput) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(closeNavigation.pending()){if(button==0)closeNavigation.releaseClose(toolbarAt(x,y)==Tool.CLOSE);return true;}
        if(button==0&&drag!=Drag.NONE){drag=Drag.NONE;return true;}
        return super.mouseReleased(ceInput);
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double amount){
        if(closeNavigation.pending())return true;
        if(y<BAR||x<frameLeft()||x>=frameRight())return false;
        int delta=(int)Math.round(-amount*ROW*3);
        if(drag!=Drag.NONE)return true;
        long now=System.nanoTime();
        if(x<navRight())indexMotion.wheel(delta,maxIndex(),now);
        else articleMotion.wheel(delta,maxArticle(),now);
        return true;
    }
    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent ceInput, boolean ceDouble) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(closeNavigation.pending())return true;
        if(button==3){history(false);return true;}if(button==4){history(true);return true;}
        if(button!=0||x<frameLeft()||x>=frameRight())return false;
        navKeyboard=false;toolbarFocus=-1;articleFocus=-1;
        Tool tool=toolbarAt(x,y);
        if(tool!=null){if(enabled(tool)){if(tool==Tool.CLOSE)queueClose();else activate(tool);}return true;}
        if(searching&&search!=null){
            if(search.mouseClicked(ceInput,ceDouble)){setFocused(search);return true;}
            search.setFocused(false);setFocused(null);
        }
        int edge=navRight();
        if(!wide()&&x<frameLeft()+TAB&&y>=BAR&&(!narrowPinned&&openness<.2f||y<indexTop)){
            narrowPinned=!narrowPinned;return true;
        }
        if(navWidth()>=TAB+6&&x>=edge-SCROLL_BAR&&x<edge&&beginDrag(Drag.INDEX,(int)y))return true;
        if(x>=frameRight()-SCROLL_BAR&&beginDrag(Drag.ARTICLE,(int)y))return true;
        int row=indexAt(x,y);
        if(row>=0){clickIndex(row);return true;}
        if(y<docTop()||y>=docTop()+docView()||x<Math.max(docX(),edge)||x>=frameRight()-SCROLL_BAR)return false;
        int localY=(int)y-docTop()+articleScroll,localX=(int)x-docX();
        for(Element e:article){
            if(localY<e.y())break;if(localY>=e.y()+e.h())continue;
            if(e instanceof PageLink l&&localX<l.endX()){navigate(l.id(),true,0);return true;}
            if(e instanceof TextLine l&&openLink(l.text(),localX-l.indent()))return true;
            if(e instanceof TableRow t){
                int lineY=localY-e.y()-4;
                if(lineY>=0&&lineY%(font.lineHeight+1)<font.lineHeight){
                    int line=lineY/(font.lineHeight+1);
                    for(int i=0;i<t.cells().size();i++){
                        int xInCell=localX-t.edges()[i]-4;
                        if(xInCell>=0&&localX<t.edges()[i+1]-4&&line<t.cells().get(i).size()
                                &&openLink(t.cells().get(i).get(line),xInCell))return true;
                    }
                }
            }
            if(e instanceof RecipeBox b && b.options().size()>1 && localY-e.y()<ROW+1){
                int step=localX<8?-1:localX>=font.width("<   ")&&localX<font.width("<   >")+3?1:0;
                if(step!=0){cycleRecipe(b,step);return true;}
            }
            if(e instanceof RecipeBox b&&minecraft!=null&&minecraft.level!=null){
                int cardY=docTop()+e.y()-articleScroll+(b.options().size()>1?ROW+1:0);
                ItemStack stack=EcoGuideRecipes.hovered(docX(),cardY,(int)x,(int)y,b.options().get(b.index()),minecraft.level.registryAccess());
                String id=EcoGuideContent.pageFor(stack);
                if(id!=null&&!id.equals(current)){navigate(id,true,0);return true;}
            }
            break;
        }
        return false;
    }

    private boolean openLink(FormattedCharSequence text,int x){
        if(x<0||x>=font.width(text))return false;
        String id=guideLink(styleAtWidth(font,text,x));
        if(id==null)return false;
        navigate(id,true,0);
        return true;
    }

    /** Hit-test the same visual-order styled glyph advances as the native font. */
    static Style styleAtWidth(Font font,FormattedCharSequence text,int x){
        if(x<0)return null;
        float[] width={0};Style[] hit={null};
        text.accept((position,style,codepoint)->{
            width[0]+=font.getSplitter().stringWidth(FormattedCharSequence.codepoint(codepoint,style));
            if(x<width[0]){hit[0]=style;return false;}
            return true;
        });
        return hit[0];
    }

    private String guideLink(Style style){
        ClickEvent click=style==null?null:style.getClickEvent();
        if(!(click instanceof ClickEvent.OpenUrl link))return null;
        String value=link.uri().toString();
        if(!value.startsWith(EcoGuidePages.LINK_PREFIX))return null;
        String id=value.substring(EcoGuidePages.LINK_PREFIX.length());
        return pages.containsKey(id)?id:null;
    }

    private void tabFocus(){
        if(search!=null&&search.isFocused()){search.setFocused(false);setFocused(null);}
        int nav=Tool.values().length, firstArticle=nav+1, count=firstArticle+articleTargets.size();
        int step=net.minecraft.client.Minecraft.getInstance().hasShiftDown()?-1:1;
        int idx=articleFocus>=0?firstArticle+articleFocus:navKeyboard?nav:toolbarFocus;
        if(idx<0)idx=step<0?0:count-1;
        do{idx=Math.floorMod(idx+step,count);}
        while((idx<nav&&!enabled(Tool.values()[idx]))||(idx==nav&&index.isEmpty()));
        navKeyboard=idx==nav;
        toolbarFocus=idx<nav?idx:-1;
        articleFocus=idx>=firstArticle?idx-firstArticle:-1;
        if(navKeyboard&&indexFocus<0){indexFocus=0;ensureIndexVisible(0);}
        var target=focusedArticle();
        if(target!=null)ensureArticleVisible(target);
    }

    @Override protected void updateNarratedWidget(NarrationElementOutput out){
        var target=focusedArticle();
        if(search!=null&&search.isFocused()){super.updateNarratedWidget(out);return;}
        var widget=out.nest();
        if(target!=null){
            if(target.recipe()!=null){
                var recipe=target.recipe();
                widget.add(NarratedElementType.TITLE,ui("recipe_position","Recipe %s of %s",
                        recipe.index()+1,recipe.options().size()));
                widget.add(NarratedElementType.USAGE,ui("recipe_keys","Use left or right to switch recipes"));
            }else widget.add(NarratedElementType.TITLE,ui("page_link","Link: %s",pages.get(target.link()).title()));
        }else if(navKeyboard&&indexFocus>=0&&indexFocus<index.size()){
            widget.add(NarratedElementType.TITLE,index.get(indexFocus).name());
        }else if(toolbarFocus>=0){
            widget.add(NarratedElementType.TITLE,toolName(Tool.values()[toolbarFocus]));
        }else super.updateNarratedWidget(out);
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent ceInput) {int key=ceInput.key(),scan=ceInput.keycode(),mods=ceInput.modifiers();
        boolean escape=key==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE;
        boolean inventory=MenuCloseKeys.inventory(minecraft,ceInput);
        boolean focusedText=searching&&search!=null&&search.isFocused()||MenuCloseKeys.textFocused(this);
        if(escape){
            if(MenuCloseKeys.accept(key)){if(searching){closeNavigation.cancel();toggleSearch();}else closeNow();}
            return true;
        }
        if(inventory&&!focusedText){if(MenuCloseKeys.accept(key))closeNow();return true;}
        if(closeNavigation.pending())return true;
        if(net.minecraft.client.Minecraft.getInstance().hasControlDown()&&key==com.mojang.blaze3d.platform.InputConstants.KEY_F){
            if(!searching)toggleSearch();
            else {navKeyboard=false;toolbarFocus=-1;articleFocus=-1;setFocused(search);}
            return true;
        }
        if(net.minecraft.client.Minecraft.getInstance().hasAltDown()&&(key==com.mojang.blaze3d.platform.InputConstants.KEY_LEFT||key==com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT)){history(key==com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT);return true;}
        if(searching&&search!=null&&search.isFocused()){
            if(key==com.mojang.blaze3d.platform.InputConstants.KEY_RETURN||key==com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER){
                for(int i=0;i<index.size();i++)if(!index.get(i).folder()){clickIndex(i);break;}
                search.setFocused(false);setFocused(null);return true;
            }
            if(key!=com.mojang.blaze3d.platform.InputConstants.KEY_TAB && search.keyPressed(ceInput))return true;
        }
        if(key==com.mojang.blaze3d.platform.InputConstants.KEY_TAB){tabFocus();return true;}
        var target=focusedArticle();
        if(target!=null&&target.recipe()!=null&&(key==com.mojang.blaze3d.platform.InputConstants.KEY_LEFT||key==com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT)){
            cycleRecipe(target.recipe(),key==com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT?1:-1);return true;
        }
        if(key==com.mojang.blaze3d.platform.InputConstants.KEY_RETURN||key==com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER||key==com.mojang.blaze3d.platform.InputConstants.KEY_SPACE){
            if(target!=null){
                if(target.recipe()!=null)cycleRecipe(target.recipe(),1);
                else navigate(target.link(),true,0);
                return true;
            }
            if(navKeyboard){clickIndex(indexFocus);return true;}
            if(toolbarFocus>=0){Tool t=Tool.values()[toolbarFocus];if(enabled(t))activate(t);return true;}
        }
        if(key==com.mojang.blaze3d.platform.InputConstants.KEY_UP||key==com.mojang.blaze3d.platform.InputConstants.KEY_DOWN){
            int dir=key==com.mojang.blaze3d.platform.InputConstants.KEY_DOWN?1:-1;
            if(navKeyboard){indexFocus=clampScroll(indexFocus+dir,index.size()-1);ensureIndexVisible(indexFocus);}
            else articleScroll=articleMotion.jump(articleScroll+dir*ROW,maxArticle());
            return true;
        }
        if(key==com.mojang.blaze3d.platform.InputConstants.KEY_PAGEUP||key==com.mojang.blaze3d.platform.InputConstants.KEY_PAGEDOWN){
            articleScroll=articleMotion.jump(articleScroll+(key==com.mojang.blaze3d.platform.InputConstants.KEY_PAGEDOWN?1:-1)*Math.max(ROW,docView()-ROW),maxArticle());return true;
        }
        if(key==com.mojang.blaze3d.platform.InputConstants.KEY_HOME||key==com.mojang.blaze3d.platform.InputConstants.KEY_END){articleScroll=articleMotion.jump(key==com.mojang.blaze3d.platform.InputConstants.KEY_HOME?0:maxArticle(),maxArticle());return true;}
        if(key==com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE){history(false);return true;}
        return super.keyPressed(ceInput);
    }
    @Override public boolean charTyped(net.minecraft.client.input.CharacterEvent ceInput) {int c=ceInput.codepoint();
        if(closeNavigation.pending())return true;
        return searching&&search!=null&&search.isFocused()&&search.charTyped(ceInput);
    }
    @Override public void tick(){if(minecraft==null||!minecraft.isWindowActive())closeNavigation.cancel();}
    @Override public boolean isPauseScreen(){return false;}
    @Override public void removed(){closeNavigation.cancel();super.removed();}
    @Override public void onClose(){
        closeNavigation.cancel();
        if(minecraft==null)return;
        if(minecraft.gui.screen()!=this)return;
        // EcoGuideInput opens a Forge GUI layer, preserving the original server container.
        minecraft.gui.popScreenLayer();
        if(minecraft.gui.screen()==returnScreen && returnScreen instanceof AbstractContainerScreen<?> inv &&
                (minecraft.player==null||minecraft.player.containerMenu!=inv.getMenu())){
            minecraft.gui.setScreen(null);
        }
    }
}
