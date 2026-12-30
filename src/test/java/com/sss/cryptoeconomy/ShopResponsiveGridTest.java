package com.sss.cryptoeconomy;
import java.nio.file.Files;
import java.nio.file.Path;
import com.sss.cryptoeconomy.client.EconomyStyle;

/** Viewport matrix through the actual fitter that drives LaptopShopScreen tileBoxes and hit testing. */
public final class ShopResponsiveGridTest {
    static void check(boolean yes,String why){if(!yes)throw new AssertionError(why);}
    record Frame(int left,int top,int right,int bottom,int pad,int min){}
    // Same panel/inventory/header/rail formulas used by LaptopShopScreen; menu slots are never moved.
    static Frame viewport(int width,int height){
        int edgeX=height<202?3:Math.min(12,Math.max(3,width/24));
        int edgeY=Math.min(10,Math.max(3,(height-240)/16+3));
        int panelWidth=Math.max(1,Math.min(566,width-2*edgeX)),panelHeight=Math.max(1,Math.min(430,height-2*edgeY));
        int panelX=(width-panelWidth)/2,panelY=(height-panelHeight)/2;
        boolean compact=panelX<68;
        int gap=compact?(height<202?3:7):LaptopLayoutGrid.PAD+3+ShopInventoryFrame.BOTTOM-LaptopMenu.INVENTORY_HEIGHT;
        int topPos=ShopInventoryFrame.inventoryTop(panelY+panelHeight,gap);
        int density=Math.max(0,Math.min(10,(panelHeight-250)/12));
        boolean sideFooter=height<202&&panelWidth>=300;
        int footerTop=topPos-(sideFooter?14:25+Math.min(3,density/3));
        int saleFeedback=Math.min(topPos+LaptopMenu.SALE_SLOT_Y-1-8,footerTop-7);
        int bottom=Math.min(footerTop-(sideFooter?1:4),saleFeedback-1);
        int searchTop=panelY+EconomyStyle.HEADER_TOP+EconomyStyle.HEADER_HEIGHT+5+Math.min(3,density/2);
        int searchBottom=searchTop+EconomyStyle.HEADER_HEIGHT;
        int min=height<202?14:16,free=bottom-searchBottom-min;
        int pad=LaptopShopTileGrid.padding(free),top=searchBottom+LaptopShopTileGrid.topGap(free);
        boolean joined=!compact&&panelWidth>=105&&panelHeight>=95
                && panelY+panelHeight-LaptopLayoutGrid.PAD-pad-(top+pad)>=20;
        int left=joined?panelX-6+pad+LaptopLayoutGrid.PAD:panelX;
        int right=panelX+panelWidth-(joined?LaptopLayoutGrid.PAD:0);
        return new Frame(left,top,right,bottom,pad,min);
    }
    static LaptopShopTileGrid fit(Frame f){return LaptopShopTileGrid.fit(f.left,f.top,f.right,f.bottom,f.pad,f.min);}
    static LaptopShopTileGrid old(Frame f){
        int x=f.left+f.pad,y=f.top+f.pad,scroll=f.right-f.pad-LaptopShopTileGrid.SCROLLBAR_WIDTH;
        int width=Math.max(0,scroll-LaptopLayoutGrid.GAP-x),height=Math.max(0,f.bottom-y);
        int gap=Math.max(1,LaptopLayoutGrid.fitGap(height-f.min,LaptopLayoutGrid.GAP));
        int rows=width<f.min?0:Math.min(4,(height+gap)/(f.min+gap));
        int maxByHeight=rows==0?f.min:(height-(rows-1)*gap)/rows;
        int maxByWidth=Math.max(f.min,(width-2*gap)/3);
        int tile=Math.min(54,Math.min(maxByHeight,maxByWidth));
        int cols=Math.min(9,Math.max(1,(width+gap)/(tile+gap)));
        return new LaptopShopTileGrid(x,y,width,tile,rows,cols,gap,scroll);
    }
    static void report(int scale,int cols,int rows,int size){
        int w=(2560+scale-1)/scale,h=(1440+scale-1)/scale;
        var f=viewport(w,h);var b=old(f);var a=fit(f);
        check(a.columns()==cols&&a.rows()==rows&&a.tile()==size,"full viewport "+scale);
        check(a.tileX(0)==a.x()&&a.tileY(0)==a.y(),"representative viewport preserves exact top-left inset");
        check(a.horizontalSlack()<=8,"representative viewport fills tile lane up to scrollbar");
        System.out.printf("%dx %dx%d (lane %dx%d): before %dx%d @%d, unused %d; after %dx%d @%d, unused %d%n",
                scale,w,h,a.width(),f.bottom-a.y(),b.columns(),b.rows(),b.tile(),b.horizontalSlack(),a.columns(),a.rows(),a.tile(),a.horizontalSlack());
    }
    private static org.objectweb.asm.tree.ClassNode nativeClass(String name)throws Exception{
        var node=new org.objectweb.asm.tree.ClassNode();
        try(var in=ShopResponsiveGridTest.class.getResourceAsStream("/"+name+".class")){
            new org.objectweb.asm.ClassReader(java.util.Objects.requireNonNull(in)).accept(node,0);
        }
        return node;
    }
    private static void iconResolution()throws Exception{
        int checks=0;
        for(int guiScale=1;guiScale<=12;guiScale++)
            for(int count:new int[]{1,8,36,64,100,200,500,1000,10000,Integer.MAX_VALUE})
                for(double scale:new double[]{.5,1,1.04,1.1,1.5,2,2.5,3,4,8,64})
                    for(int limit:new int[]{512,1024,2048,4096,8192}){
                        int normal=16*guiScale;
                        var actual=com.sss.cryptoeconomy.client.ShopIconResolution.choose(normal,count,
                                com.sss.cryptoeconomy.client.ShopIconResolution.desiredMultiplier(scale),
                                (slot,needed)->Math.min(limit,Math.max(512,
                                        net.minecraft.util.Mth.smallestEncompassingPowerOfTwo(
                                                net.minecraft.util.Mth.smallestSquareSide(needed+needed/2)*slot))));
                        if(scale<=com.sss.cryptoeconomy.client.ShopIconResolution.ENLARGED)
                            check(!actual.improved(),"normal inventory/small sprites remain native");
                        if(actual.improved()){
                            int side=actual.side(),slot=actual.slot();
                            check(slot>=normal*2&&slot<=normal*8&&side<=Math.min(limit,2048)
                                    &&(long)(side/slot)*(side/slot)>=count+count/2L
                                    &&(long)side*side*8<=32L*1024*1024,"bounded additional color/depth atlas, all enlarged IDs fit");
                        }
                        checks++;
                    }
        var demand=new com.sss.cryptoeconomy.client.ShopIconResolution.Demand();
        java.util.concurrent.atomic.AtomicInteger selections=new java.util.concurrent.atomic.AtomicInteger();
        java.util.function.IntBinaryOperator calc=(slot,count)->{
            selections.incrementAndGet();
            return Math.max(512,net.minecraft.util.Mth.smallestEncompassingPowerOfTwo(
                    net.minecraft.util.Mth.smallestSquareSide(count+count/2)*slot));
        };
        var first=demand.observe(48,36,4,calc);
        int allocated=selections.get();
        for(int i=0;i<2000;i++){
            check(first.equals(demand.observe(48,8+i%29,2+i%3,calc)),"animation/count fluctuations keep warm demand");
        }
        check(selections.get()==allocated,"no policy recomputation for smaller transient content");
        check(demand.observe(48,512,8,calc).improved()==false,"too many large items fall back safely");
        demand.reset();
        check(demand.observe(48,36,4,calc).equals(first),"new page releases peak demand");
        for(int s=3;s<=5;s++){
            var p=com.sss.cryptoeconomy.client.ShopIconResolution.choose(16*s,s==3?36:s==4?18:8,4,calc);
            check(p.improved()&&p.slot()>=s*40,"large visible catalogue sprites get more native raster pixels at "+s+"x");
            System.out.println("Detailed icon atlas "+s+"x, "+(s==3?36:s==4?18:8)+" enlarged identities: "+p.slot()+"px slots in "+p.side()+"px atlas.");
        }
        for(int n=0;n<360;n++){
            double rad=Math.toRadians(n);
            float c=(float)Math.cos(rad),s=(float)Math.sin(rad);
            check(Math.abs(com.sss.cryptoeconomy.client.ShopIconResolution.displayedScale(2*c,2*s,-2*s,2*c)-2)<.00001,"rotation preserves actual item scale");
        }
        check(Math.abs(com.sss.cryptoeconomy.client.ShopIconResolution.displayedScale(3,0,0,1)-3)<.00001,
                "anisotropic transform uses largest rendered axis");
        check(com.sss.cryptoeconomy.client.ShopIconResolution.smoothModel(true,192,48,2.5),"supersampled 3-D blit can smooth");
        check(!com.sss.cryptoeconomy.client.ShopIconResolution.smoothModel(false,192,48,2.5)&&
                !com.sss.cryptoeconomy.client.ShopIconResolution.smoothModel(true,96,48,2.5)&&
                !com.sss.cryptoeconomy.client.ShopIconResolution.smoothModel(true,192,48,1),"never smooth regular or flat sprites or inadequate samples");

        var renderer=nativeClass("net/minecraft/client/gui/render/GuiRenderer");
        var expected=java.util.Map.of(
            "prepareItemElements","()V","prepareItemAtlas","(Ljava/util/Set;I)Lnet/minecraft/client/gui/render/GuiItemAtlas;",
            "submitBlitFromItemAtlas","(Lnet/minecraft/client/renderer/state/gui/GuiItemRenderState;Lnet/minecraft/client/gui/render/GuiItemAtlas$SlotView;)V",
            "endFrame","()V","invalidateItemAtlas","()V","close","()V");
        for(var e:expected.entrySet())check(renderer.methods.stream().filter(m->m.name.equals(e.getKey())
                &&m.desc.equals(e.getValue())).count()==1,"unique native hook "+e.getKey());
        boolean nativeNearest=false;
        for(var m:renderer.methods)for(var i:m.instructions)
            if(m.name.equals("submitBlitFromItemAtlas")&&i instanceof org.objectweb.asm.tree.FieldInsnNode f&&f.name.equals("NEAREST"))nativeNearest=true;
        check(nativeNearest,"ordinary native blits retain NEAREST");
        String[] classes={"com/sss/cryptoeconomy/LaptopShopScreen","com/sss/cryptoeconomy/LaptopScreen",
                "com/sss/cryptoeconomy/MarketInterfaceScreen","com/sss/cryptoeconomy/EcoGuideScreen",
                "com/sss/gambling/GamblingScreen","com/sss/mining/RigScreen",
                "com/sss/cryptoexchange/client/ExchangeScreen","com/sss/cryptoeconomy/realty/RealtyMaterialsScreen",
                "com/sss/cryptoeconomy/realty/RealtyMissingMaterialsScreen"};
        for(String name:classes)check(nativeClass(name).interfaces.contains("com/sss/cryptoeconomy/client/ShopIconResolution"),
                "opt-in item quality screen "+name);
        var mixin=nativeClass("com/sss/cryptoeconomy/mixin/ShopItemAtlasMixin");
        var hooks=new java.util.HashSet<String>();boolean scope=false,atlas=false,linear=false;
        for(var m:mixin.methods){
            if(m.visibleAnnotations!=null)for(var annotation:m.visibleAnnotations)if(annotation.desc.endsWith("/Inject;")){
                boolean optional=false;
                for(int n=0;n<annotation.values.size();n+=2){
                    if(annotation.values.get(n).equals("require")&&annotation.values.get(n+1).equals(0))optional=true;
                    if(annotation.values.get(n).equals("method"))hooks.addAll((java.util.List<String>)annotation.values.get(n+1));
                }
                check(optional,"optional version-dependent hook");
            }
            for(var i:m.instructions){
                if(i instanceof org.objectweb.asm.tree.TypeInsnNode t&&t.getOpcode()==org.objectweb.asm.Opcodes.INSTANCEOF&&t.desc.equals("com/sss/cryptoeconomy/client/ShopIconResolution"))scope=true;
                if(i instanceof org.objectweb.asm.tree.MethodInsnNode c&&c.owner.equals("net/minecraft/client/gui/render/GuiItemAtlas")&&c.name.equals("getOrUpdate"))atlas=true;
                if(i instanceof org.objectweb.asm.tree.FieldInsnNode f&&f.name.equals("LINEAR"))linear=true;
            }
        }
        check(hooks.equals(expected.keySet())&&scope&&atlas&&linear,"screen-scoped native lifecycle and model blit wiring");
        System.out.println("Adaptive item atlas: "+checks+" scale/identity/device cases; 2000 animation frames; native ASM targets, lifecycle, renderer scope and sampler checked.");
    }
    public static void main(String[] args)throws Exception{
        iconResolution();
        report(3,9,4,54);report(4,9,2,56);report(5,8,1,54);
        int cases=0,contents=0;
        for(int w=105;w<=566;w++)for(int h=0;h<=350;h++)for(int min:new int[]{14,16}){
            int pad=LaptopShopTileGrid.padding(h-min),top=17+LaptopShopTileGrid.topGap(h-min);
            var g=fit(new Frame(13,top,13+w,17+h,pad,min));
            check(g.gap()==4&&g.x()==13+pad&&g.y()==top+pad,"stable laptop grid anchor and nominal gap");
            if(g.rows()>0){
                check(g.rows()<=4&&g.columns()>=1&&g.columns()<=9&&g.tile()>=min,"bounded square rows and columns");
                check(g.tileX(g.columns()-1)+g.tile()<=g.scrollbarX()-4,"dedicated scrollbar lane");
                check(g.viewportBottom()<=17+h,"complete rows fit vertically");
                int usableHeight=17+h-g.y();
                if(g.width()>=35&&usableHeight>=35)check(g.tile()>=35,"readable tile when space allows");
                if(g.horizontalSlack()<=8)check(g.tileX(0)==g.x(),"preserve original left inset");
                else check(Math.abs(g.tileX(0)-g.x()-(g.scrollbarX()-4-g.tileX(g.columns()-1)-g.tile()))<=1,"unavoidable unused width symmetrically split");
                for(int col=1;col<g.columns();col++)check(g.tileX(col)-g.tileX(col-1)==g.tile()+4,"column pitch");
                for(int row=1;row<=g.rows();row++)check(g.tileY(row*g.columns())-g.tileY((row-1)*g.columns())==g.tile()+4,"row pitch incl fractional scrolling extra row");
            }
            cases++;
        }
        for(int tile=14;tile<=56;tile++)for(int depth:new int[]{0,1,3})for(int line:new int[]{8,9,10}){
            var c=LaptopShopTileGrid.content(tile,depth,line);
            check(c.iconX()>=0&&c.iconX()+c.iconSize()<=tile&&c.iconY()>=1
                    &&c.iconY()+c.iconSize()<=c.faceHeight()-c.priceBand(),"icon and price never overlap");
            if(c.priceVisible())check(c.iconSize()>=6&&c.priceBand()>=line+1,"readable minimum price+icon");
            if(tile>=35)check(c.priceVisible()&&c.iconSize()>=16,"normal cards show both full icon and price");
            contents++;
        }
        for(int depth:new int[]{0,1,3})for(int press=0;press<=depth;press++){
            var bounds=new ShopDialogGeometry.Rect(23,31,16,15);
            var icon=LaptopShopToolbar.categoryGlyph(bounds.x(),bounds.y(),bounds.w(),bounds.h(),depth,press);
            check(icon.x()-bounds.x()==bounds.right()-icon.right(),"category menu icon horizontally centered");
            check(Math.abs((icon.y()-bounds.y()-press)-(bounds.y()+bounds.h()-depth+press-icon.y()-icon.h()))<=1,"category menu icon centered on animated face");
            check(icon.w()==6&&icon.h()==5&&icon.y()>=bounds.y()&&icon.y()+icon.h()<=bounds.y()+bounds.h(),"three compact bars remain inside control");
        }
        String shop=Files.readString(Path.of("src/main/java/com/sss/cryptoeconomy/LaptopShopScreen.java"));
        check(shop.contains("drawCategoryToggle(g,mx,my);")&&shop.contains("LaptopShopToolbar.categoryGlyph(b.x(),b.y(),b.w(),b.h(),EconomyStyle.buttonDepth(b.w(),b.h()),Math.round(controlOffset(key,b,true)))")&&shop.contains("g.fill(glyph.x(),y,glyph.right(),y+1,color)"),"compact category rail uses centered pixel icon and native press offset");
        // The 26.3 NeoForge accessors are also what third-party overlays use for exclusion bounds.
        var base=net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class;
        for(String name:new String[]{"getLeftPos","getTopPos","getImageWidth","getImageHeight"}){
            check(base.getMethod(name).getReturnType()==int.class&&LaptopShopScreen.class.getMethod(name).getDeclaringClass()==LaptopShopScreen.class,
                    "shop overrides real native accessor "+name);
        }
        check(shop.contains("getLeftPos(){return outerLeft();}")&&shop.contains("getTopPos(){return panelY;}")
                &&shop.contains("getImageWidth(){return right()-outerLeft();}")&&shop.contains("getImageHeight(){return panelHeight;}"),
                "native bounds contain the visible catalogue and side rail");
        for(String name:new String[]{"getImageWidth","getImageHeight"}){
            check(LaptopScreen.class.getMethod(name).getDeclaringClass()==LaptopScreen.class,"home reports its responsive "+name);
        }
        check(shop.contains("LaptopShopTileGrid.fit(pane.x(),pane.y(),pane.right(),gridBottom(),gridPadding(),minimumTile())")
                &&shop.contains("new Rect(grid.tileX(i),grid.tileY(i),tile,tile)"),"actual rendered native tile boxes use fitter");
        check(shop.contains("double dx=mouseX-first.x(),dy=mouseY-first.y()+gridShift()")
                &&shop.contains("tileBox(i).has(mouseX,mouseY)"),"same slots used by native mouse hit test");
        check(shop.contains("catalogueVisible()&&rows>0?Math.max")&&shop.contains("new Rect[rows==0?0:columns*(rows+1)]"),"empty compact viewport can't index ghost rows");
        check(shop.contains("if(content.priceVisible())drawTilePrice")&&shop.contains("stack.getCount()>1||!tileContent().priceVisible()"),"compact price is available in actual hover tooltip");
        System.out.println("Responsive Shop: "+cases+" geometries, "+contents+" icon/price cases, actual native tile hit/tooltip route.");
    }
}
