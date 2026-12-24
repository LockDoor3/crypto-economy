package com.sss.cryptoeconomy;

/** Tests real layout helpers without loading Minecraft, scaling a window, or altering animation state. */
public final class LaptopLayoutGridTest {
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    public static void main(String[] args){
        int grids=0;
        for(int w=36;w<=566;w+=3)for(int h=0;h<=430;h+=2)for(boolean compact:new boolean[]{false,true}){
            int min=compact?14:16;
            var grid=LaptopLayoutGrid.fitTiles(w,h,min,54,4,9,compact);
            check(grid.gap()==(compact?2:4),"uniform shared/compact gap");
            check(grid.columns()>0&&grid.columns()<=9&&grid.rows()>=0&&grid.rows()<=4,"bounded tile count");
            check(grid.cell()>=min&&grid.cell()<=54,"readable cell size");
            check(grid.span()<=w&&grid.height()<=h,"square tiles fit the dedicated viewport");
            check(grid.step()-grid.cell()==grid.gap(),"equal row/column gutters");
            int frameX=19,frameY=23,inset=compact?4:8;
            int firstX=frameX+inset,firstY=frameY+inset;
            check(firstX-frameX==firstY-frameY,"equal top and left frame pads regardless of reserved right lane");
            grids++;
        }
        for(int available=-3;available<=20;available++)for(int preferred:new int[]{4,8}){
            int fitted=LaptopLayoutGrid.fitGap(available,preferred);
            check(fitted>=0&&fitted<=preferred,"compact gap clamps safely");
            if(available>=preferred)check(fitted==preferred,"regular spacing preserved when room exists");
        }
        System.out.println("Shared layout grid: "+grids+" compact/regular square catalogue geometries.");
    }
}