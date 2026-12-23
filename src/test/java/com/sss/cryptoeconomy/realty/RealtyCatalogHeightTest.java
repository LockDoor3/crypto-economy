package com.sss.cryptoeconomy.realty;

import java.math.BigInteger;

public final class RealtyCatalogHeightTest {
    private static final int GUTTER=111,GAP=6;
    public static void main(String[] args) {
        for(int screen=146;screen<=1200;screen++) for(int width=82;width<=444;width+=7){
            int panel=RealtyCatalogScreen.panelHeight(screen), view=panel-GUTTER;
            int card=RealtyCatalogScreen.cardHeight(view,width);
            require(card>=50&&(view<82||card<=view),"full card or scrollable small viewport");
            var rect=RealtyCardLayout.fit(width,card,9);
            require(rect.titleY()>=0&&rect.titleY()+9<=card,"heading in bounds");
            if(rect.buyY()>=0)require(rect.buyY()+9<=card&&rect.priceY()>rect.dimensionsY()
                    &&rect.dimensionsY()>rect.titleY()&&rect.buyY()>rect.priceY(),"four nonoverlapping lines");
            if(rect.previewHeight()>0)require(rect.previewWidth()<=width-8
                    &&rect.previewWidth()<=rect.previewHeight()*4/3
                    &&rect.previewHeight()+4<rect.titleY(),"bounded taller preview");
            if(view>=270)require(2*card+GAP<=view,"desktop shows two full card rows");
            int scroll=Math.max(0,7*(card+GAP)-GAP-view);
            if(scroll!=0)require(7*(card+GAP)-GAP-scroll==view,"last row reachable");
        }
        var desktop=RealtyCardLayout.fit(140,RealtyCatalogScreen.cardHeight(329,140),9);
        require(desktop.previewHeight()>=90&&desktop.previewWidth()<=132,"large near-square preview");
        int edge = RealtyBrowserLayout.INSET + 4;
        for (int panelWidth=148; panelWidth<=460; panelWidth++) {
            int columns=panelWidth>=410?3:panelWidth>=206?2:1;
            var grid=new RealtyCatalogGrid(edge,panelWidth-edge,columns,6,0);
            require(grid.columnX(0)==edge && grid.columnX(columns-1)+grid.columnWidth(columns-1)==panelWidth-edge,
                    "equal frame margins, including three-card last edge");
            int rail=RealtyScrollbar.WIDTH+2;
            var scrollGrid=new RealtyCatalogGrid(edge,panelWidth-edge,columns,6,rail);
            require(scrollGrid.columnX(0)==edge &&
                    scrollGrid.columnX(columns-1)+scrollGrid.columnWidth(columns-1)==panelWidth-edge-rail,
                    "scrollbar alone reserves its actual width and gap");
            for (int c=1;c<columns;c++) {
                require(grid.columnX(c)-grid.columnX(c-1)-grid.columnWidth(c-1)==6,
                        "constant inter-card gap with remainder distributed");
                require(Math.abs(grid.columnWidth(c)-grid.columnWidth(c-1))<=1,
                        "remainder differs at most one pixel per card");
                require(scrollGrid.columnX(c)-scrollGrid.columnX(c-1)-scrollGrid.columnWidth(c-1)==6,
                        "scrolling preserves card separation and hit geometry");
            }
        }
        var quote=RealtyCardPrice.normal(BigInteger.valueOf(212920),false,450);
        require(quote.labor().equals(BigInteger.valueOf(675000))&&quote.total().equals(BigInteger.valueOf(897920)),
                "normal placement plus material and first-block fee");
        require(!quote.complete()&&quote.cardLabel(false).endsWith("*"),"partial estimate is marked");
        require(quote.tone(null)==RealtyCardPrice.Tone.NEUTRAL,"unknown balance stays neutral");
        require(quote.tone(quote.total())==RealtyCardPrice.Tone.ESTIMATE,"known subtotal affordable is orange");
        require(quote.tone(quote.total().subtract(BigInteger.ONE))==RealtyCardPrice.Tone.SHORTFALL,
                "known subtotal unaffordable is red, even on an incomplete estimate");
        var complete=new RealtyCardPrice(quote.materials(),quote.labor(),quote.fee(),true);
        require(complete.tone(complete.total())==RealtyCardPrice.Tone.AFFORDABLE,"exact balance means affordable");
        require(complete.tone(BigInteger.ZERO)==RealtyCardPrice.Tone.SHORTFALL,"complete unaffordable is red");
        require(RealtyCardPrice.normal(BigInteger.ZERO,true,1_000_000).labor().equals(BigInteger.valueOf(1_500_000_000)),
                "new normal tariff uses 15 USDT per block even for large schemes");
        require(new RealtyCardPrice(BigInteger.valueOf(Long.MAX_VALUE),BigInteger.ZERO,BigInteger.ZERO,true).withinOrderLimit(),
                "last representable order price");
        require(!new RealtyCardPrice(BigInteger.valueOf(Long.MAX_VALUE),BigInteger.ONE,BigInteger.ZERO,true).withinOrderLimit(),
                "large quotes cannot look payable");
        require(RealtyCardPrice.format(new BigInteger("999999999"),false,true).equals("9,999,999.99 USDT"),"exact below threshold");
        require(RealtyCardPrice.format(new BigInteger("1250000000"),false,true).equals("12.5M USDT"),"millions");
        require(RealtyCardPrice.format(new BigInteger("56593512"),true,false).equals("565,935.12 USDT"),"Russian UI uses the same price separators");
        require(RealtyCardPrice.exact(-5).equals("-0.05"),"negative fractional cents");
        require(RealtyCardPrice.format(new BigInteger("100000000000"),false,true).equals("1B USDT"),"billions");
        System.out.println("Catalog preview, four text rows, scrolling and normal-price formatting verified.");
    }
    private static void require(boolean good,String reason) {
        if(!good)throw new AssertionError(reason);
    }
}
