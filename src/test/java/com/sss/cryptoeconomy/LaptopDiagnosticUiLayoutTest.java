package com.sss.cryptoeconomy;

/** Test the exact shared anchors, including the diagnostic screenshot's logical geometry. */
public final class LaptopDiagnosticUiLayoutTest {
    private static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    public static void main(String[] args){
        int cases=0;
        for(int w=118;w<=440;w++)for(int h=110;h<=312;h++)for(int line:new int[]{9,10,12}){
            var l=LaptopThemeLayout.fit(w,h,line,4);
            check(l.frameInset()+l.frameWidth()==l.frameRight(),"outer frame symmetric");
            check(l.cardX(0)-l.frameInset()==l.cardInset()-l.frameInset(),"card left inset");
            int last=l.columns()-1;
            check(l.frameRight()-(l.cardX(last)+l.cardW(last))==l.cardInset()-l.frameInset(),"card right inset");
            for(int col=0;col<last;col++)check(l.cardX(col+1)-(l.cardX(col)+l.cardW(col))==l.cardGap(),"equal card gaps");
            check(l.cardHeight()>0&&l.cardY(l.rows()-1)+l.cardHeight()<=l.frameTop()+l.frameHeight(),"cards inside frame");
            check(l.toggleY(0)-(l.frameTop()+l.frameHeight())==l.toggleGap(),"frame/row gap");
            for(int row=0;row<2;row++)check(l.toggleY(row+1)-(l.toggleY(row)+l.toggleHeight())==l.toggleGap(),"equal vertical gaps");
            check(l.frameInset()+l.balanceWidth()+l.toggleGap()==l.gearX(),"balance/gear gap");
            check(l.gearX()+l.toggleHeight()==l.frameRight(),"gear aligns with outer frame");
            check(l.toggleY(2)+l.toggleHeight()<l.footerY(),"rows do not overlap footer");
            check(l.backTop()+l.backHeight()<=l.frameTop(),"back stays above frame");
            cases++;
        }
        var normal=LaptopThemeLayout.fit(440,312,9,4);
        check(normal.frameInset()==8&&normal.frameWidth()==424,"diagnostic home frame x428..852 unchanged");
        check(normal.toggleY(0)==89&&normal.toggleGap()==4,"consistent standard rows relative to frame");
        int toolbarCases=0;
        for(int width=105;width<=566;width++){
            int panelX=30,iconX=panelX+width-8-19,gap=width<180?2:4;
            for(int left:new int[]{panelX,panelX+8,panelX+10}){
                var t=LaptopShopToolbar.fit(left,iconX,width,gap,28);
                check(t.searchX()==left&&t.searchWidth()>0&&t.sortWidth()>0,"toolbar anchored to actual pane");
                check(t.searchX()+t.searchWidth()+gap==t.sortX(),"consistent search/sort gap");
                check(t.sortX()+t.sortWidth()==t.balanceRight()&&t.balanceRight()+gap==iconX,"balance, sort, close/lock exact common edge");
                toolbarCases++;
            }
        }
        var screenshot=LaptopShopToolbar.fit(367,896,566,4,28);
        check(screenshot.searchX()==367&&screenshot.searchWidth()==406&&screenshot.balanceRight()==892,
                "diagnostic screenshot aligns to real pane, not rounded editor draft");
        System.out.println("PASS: "+cases+" settings geometries and "+toolbarCases+" toolbar anchors");
    }
}
