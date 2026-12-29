package com.sss.cryptoexchange.client;

import com.sss.cryptoeconomy.client.EconomyScrollbar;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import static com.sss.cryptoexchange.client.ExchangeTheme.Area;

public final class WalletCellScrollTest {
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        int cases=0;
        for(int width=62;width<=1100;width++){
            Area content=new Area(10,20,width,200);
            var view=StatisticsViewport.fit(content);
            int oldWidth=Math.min(832,width-16),oldLeft=content.x()+(width-oldWidth)/2;
            check(view!=null&&view.contentWidth()==oldWidth,"Preserve former unscrolled card width");
            check(view.scrollArea().right()<=content.right()&&oldLeft-view.scrollArea().x()>=0&&oldLeft-view.scrollArea().x()<=3,
                    "Use available outer margin; at most 3px stable shift");
            AtomicInteger selected=new AtomicInteger();
            var scroll=new ListScroll();
            Area fits=scroll.updateReserved(view.scrollArea(),1,15,0,selected::set,1,StatisticsViewport.LANE);
            Area over=scroll.updateReserved(view.scrollArea(),200,15,0,selected::set,1,StatisticsViewport.LANE);
            check(fits.equals(over)&&over.width()==oldWidth,"All/Spot/Futures cards never shrink when track appears");
            check(view.scrollArea().right()-over.right()==StatisticsViewport.LANE,"Independent 7px track plus 4px gap");
            cases++;
        }
        AtomicInteger target=new AtomicInteger();
        var scroll=new ListScroll();
        Area pane=new Area(10,20,200,100);
        check(scroll.update(pane,1,20,0,target::set,1).equals(pane),"Other list: no scrollbar means no width change");
        var body=scroll.update(pane,20,20,0,target::set,1);
        check(body.width()==191,"Other list preserves existing nine-pixel lane");
        check(scroll.wheel(body.x(),body.y(),-1)&&target.get()==1,"Wheel retains exact one-row request");
        check(!scroll.click(pane.right()-EconomyScrollbar.WIDTH-1,pane.y()),"Track hitbox starts at native width");
        check(scroll.click(pane.right()-1,pane.y()+pane.height()-1)&&target.get()==15&&scroll.first()==15,"Canonical track drag reaches exact bottom");
        scroll.release();check(!scroll.drag(0),"Release stops drag");
        scroll.update(pane,20,20,15,target::set,1);
        check(scroll.wheel(body.x(),body.y(),1)&&target.get()==14,"Wheel retains reverse motion");
        Path root=Path.of("src/main/java/com/sss");
        String exchange=Files.readString(root.resolve("cryptoexchange/client/ExchangeScreen.java"));
        String theme=Files.readString(root.resolve("cryptoexchange/client/ExchangeTheme.java"));
        String history=Files.readString(root.resolve("cryptoexchange/client/ShopHistoryWalletStyle.java"));
        String shapes=Files.readString(root.resolve("gambling/GamblingShapes.java"));
        String gambling=Files.readString(root.resolve("gambling/GamblingTheme.java"));
        String rail=Files.readString(root.resolve("cryptoexchange/client/ListScroll.java"));
        check(exchange.split("roundedCell\\(", -1).length-1==7,"Actual seven Wallet cell backgrounds use AA");
        check(exchange.contains("4, tint(mix(base, VIOLET, motion * .2), (int) (alpha * 255))"),"Animated exiting-order opacity preserved");
        check(exchange.contains("rounded(graphics, new Area(left, trackY"),"Slider geometry remains untouched");
        check(history.contains("roundedCell(graphics,new Area(x,y,width,height),5,color)"),"History uses same cell AA");
        check(theme.contains("Math.min(radius,Math.min(box.width(),box.height())/2)")&&theme.contains("int ink=themed(color)")&&
                theme.contains("GamblingTheme.economyRoundedCell(graphics,box.x(),box.y(),box.width(),box.height(),r,ink)"),
                "Nominal bounds, existing radius and palette passed to shared AA");
        int cellStart=shapes.indexOf("static void cell("),cellEnd=shapes.indexOf("static void gradient(",cellStart);
        String cell=shapes.substring(cellStart,cellEnd);
        check(cell.contains("emit(g,x,y,w,h,radius,color,color,false)")&&!cell.contains("flush("),"AA cells reuse batched mesh without per-cell explicit flush");
        check(shapes.contains("1.2f / Math.max(1, scale)")&&shapes.contains("a & 0xFFFFFF"),"Physical scale-aware transparent feather");
        check(gambling.contains("GamblingShapes.cell(g,x,y,w,h,radius,color)"),"Actual existing mesh used by wallet and shop");
        check(rail.contains("EconomyScrollbar.draw(graphics,EconomyStyle.theme()")&&!rail.contains("shopStyle"),"All wallet lists use one shop scrollbar painter");
        System.out.println("Wallet cell AA, fixed statistics lane, native scrollbar behavior: "+cases+" viewport widths and routing checks.");
    }
}
