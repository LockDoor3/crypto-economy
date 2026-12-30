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
    public static void main(String[] args)throws Exception{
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
        check(shop.contains("LaptopShopTileGrid.fit(pane.x(),pane.y(),pane.right(),gridBottom(),gridPadding(),minimumTile())")
                &&shop.contains("new Rect(grid.tileX(i),grid.tileY(i),tile,tile)"),"actual rendered native tile boxes use fitter");
        check(shop.contains("double dx=mouseX-first.x(),dy=mouseY-first.y()+gridShift()")
                &&shop.contains("tileBox(i).has(mouseX,mouseY)"),"same slots used by native mouse hit test");
        check(shop.contains("catalogueVisible()&&rows>0?Math.max")&&shop.contains("new Rect[rows==0?0:columns*(rows+1)]"),"empty compact viewport can't index ghost rows");
        check(shop.contains("if(content.priceVisible())drawTilePrice")&&shop.contains("stack.getCount()>1||!tileContent().priceVisible()"),"compact price is available in actual hover tooltip");
        System.out.println("Responsive Shop: "+cases+" geometries, "+contents+" icon/price cases, actual native tile hit/tooltip route.");
    }
}
