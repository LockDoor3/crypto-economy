package com.sss.cryptoeconomy;

public final class LaptopLayoutGridTest {
    public static void main(String[] args){
        check(LaptopLayoutGrid.UNIT==4&&LaptopLayoutGrid.GAP==4&&LaptopLayoutGrid.PAD==8,"shared lattice");
        check(LaptopLayoutGrid.after(37)==41&&LaptopLayoutGrid.inset(37)==45&&LaptopLayoutGrid.row(37,3,16)==97,"relative, not absolute snapping");
        int shops=0,homes=0;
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
            shops++;
        }
        for(int w=80;w<=440;w++)for(int h=80;h<=312;h++){
            boolean compact=w<338||h<191;
            int header=compact?Math.min(43,Math.max(16,h/4)):62;
            var g=LaptopHomeGrid.fit(w,h,header,compact);
            if(!g.fits())continue;
            int inner=g.pad()-g.bodyInset();
            check(g.appX(0)-g.bodyInset()==inner&&g.appY(0)-g.bodyTop()==inner,"home left/top inner pad");
            check(g.appX(g.columns()-1)+g.appWidth(g.columns()-1)==w-g.pad(),"equal right inner pad");
            check(g.realtyY()+g.realtyHeight()==h-g.pad(),"equal bottom inner pad");
            for(int row=0;row<g.rows()-1;row++)check(g.appY(row+1)-g.appY(row)-g.appHeight(row)==g.gap(),"home row gap");
            for(int col=0;col<g.columns()-1;col++)check(g.appX(col+1)-g.appX(col)-g.appWidth(col)==g.gap(),"home column gap");
            check(g.realtyY()-g.appY(g.rows()-1)-g.appHeight(g.rows()-1)==g.gap(),"realty card gap");
            if(!compact)check(g.bodyInset()==8&&inner==8&&g.gap()==4,"regular body and app grid lattice");
            homes++;
        }
        check(MiningPayoutLayout.LEFT_CARD==8&&MiningPayoutLayout.WIDTH-MiningPayoutLayout.RIGHT_CARD-MiningPayoutLayout.CARD_WIDTH==8,"payout outer edges");
        check(MiningPayoutLayout.RIGHT_CARD-MiningPayoutLayout.LEFT_CARD-MiningPayoutLayout.CARD_WIDTH==4,"payout columns share gap");
        for(int i=0;i<MiningPayoutLayout.ROWS;i++){
            int top=MiningPayoutLayout.ROW_TOP+i*MiningPayoutLayout.ROW_STEP;
            check(MiningPayoutLayout.rowIndex(top)==i&&MiningPayoutLayout.rowIndex(top+MiningPayoutLayout.ROW_HEIGHT-1)==i,"hover matches drawn row");
            check(MiningPayoutLayout.rowIndex(top+MiningPayoutLayout.ROW_HEIGHT)==-1,"gutters are not clickable");
        }
        check(MiningPayoutLayout.historyRight(true)+LaptopLayoutGrid.GAP==MiningPayoutLayout.SCROLL_X,"independent history scroll lane");
        System.out.println("Shared grid: "+shops+" shop geometries, "+homes+" home geometries, mining row hit checks.");
    }
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
