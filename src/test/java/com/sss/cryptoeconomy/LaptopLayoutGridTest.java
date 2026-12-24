package com.sss.cryptoeconomy;

/** Test the shared spacing and actual responsive shop grid at every representative viewport. */
public final class LaptopLayoutGridTest {
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    public static void main(String[] args){
        check(LaptopLayoutGrid.UNIT==4&&LaptopLayoutGrid.GAP==4&&LaptopLayoutGrid.PAD==8,"shared lattice");
        check(LaptopLayoutGrid.after(37)==41&&LaptopLayoutGrid.inset(37)==45&&LaptopLayoutGrid.row(37,3,16)==97,"relative, not absolute snapping");
        int grids=0;
        for(int w=105;w<=566;w++)for(int h=0;h<=350;h++){
            int available=h-16,pad=LaptopShopTileGrid.padding(available),gap=LaptopShopTileGrid.topGap(available);
            int x=13,searchBottom=17,top=searchBottom+gap,bottom=searchBottom+h;
            var grid=LaptopShopTileGrid.fit(x,top,x+w,bottom,pad,16);
            check(grid.x()-x==grid.y()-top&&grid.x()-x==pad,"same exact left/top frame padding");
            check(pad>=0&&pad<=8&&gap>=0&&gap<=4,"bounded compact fallback");
            if(available>=12)check(pad==8&&gap==4,"full size frame uses 8px inset and 4px header gap");
            if(grid.rows()>0){
                int last=grid.columns()-1;
                check(grid.tileX(0)==grid.x()+(grid.horizontalSlack()>LaptopLayoutGrid.PAD?grid.horizontalSlack()/2:0)
                        &&grid.tileY(0)==grid.y(),"full grid anchors to frame; only unavoidable excess width centers");
                check(grid.tileX(last)+grid.tile()<=grid.scrollbarX()-LaptopLayoutGrid.GAP,"tile and scrollbar lanes never overlap");
                check(grid.viewportBottom()<=bottom,"all visible complete rows fit");
                check(grid.scrollbarX()+LaptopShopTileGrid.SCROLLBAR_WIDTH<=x+w-pad,"scrollbar stays inside frame");
                if(grid.columns()>1)check(grid.tileX(1)-grid.tileX(0)-grid.tile()==grid.gap(),"equal tile column gaps");
                if(grid.rows()>1)check(grid.tileY(grid.columns())-grid.tileY(0)-grid.tile()==4,"equal nominal 4px row gap");
                check(grid.columns()>0&&grid.columns()<=9&&grid.rows()<=4,"preserve row and column limits");
            }
            grids++;
        }
        for(int available=-3;available<=20;available++)for(int preferred:new int[]{4,8}){
            int fitted=LaptopLayoutGrid.fitGap(available,preferred);
            check(fitted>=0&&fitted<=preferred,"compact gap clamps safely");
            if(available>=preferred)check(fitted==preferred,"regular spacing preserved when room exists");
        }
        System.out.println("Shared layout grid: "+grids+" responsive square catalogue geometries.");
    }
}
