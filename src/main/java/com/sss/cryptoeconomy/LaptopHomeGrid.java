package com.sss.cryptoeconomy;

/** Fixed home cards measured inside the drawn application body, without touching header/HUD controls. */
record LaptopHomeGrid(int bodyInset,int bodyTop,int bodyWidth,int bodyHeight,int pad,int appTop,int roomW,
                      int heightForApps,int gap,int columns,int rows,int unitW,int unitH,int roomH,int realtyHeight) {
    static LaptopHomeGrid fit(int width,int height,int headerHeight,boolean compact){
        int inset=compact?Math.max(3,Math.min(LaptopLayoutGrid.GAP,width/20)):LaptopLayoutGrid.PAD;
        int inner=compact?Math.max(2,Math.min(LaptopLayoutGrid.GAP,width/25)):LaptopLayoutGrid.PAD;
        int pad=inset+inner,bodyTop=headerHeight+(compact?LaptopLayoutGrid.GAP/2:LaptopLayoutGrid.GAP);
        int appTop=bodyTop+inner,roomW=width-2*pad,heightForApps=height-pad-appTop;
        int gap=compact&&heightForApps<64?LaptopLayoutGrid.GAP/2:LaptopLayoutGrid.GAP;
        int columns=roomW<135&&heightForApps>=5*12+4*gap?1:2,rows=4/columns;
        int unitW=(roomW-(columns-1)*gap)/columns,unitH=(heightForApps-rows*gap)/(rows+1);
        int roomH=rows*unitH+(rows-1)*gap,realtyHeight=heightForApps-roomH-gap;
        return new LaptopHomeGrid(inset,bodyTop,width-2*inset,height-inset-bodyTop,pad,appTop,roomW,heightForApps,
                gap,columns,rows,unitW,unitH,roomH,realtyHeight);
    }
    boolean fits(){return unitW>=26&&unitH>=12;}
    int appX(int col){return pad+col*(unitW+gap);}
    int appY(int row){return appTop+row*(unitH+gap);}
    int appWidth(int col){return col==columns-1?roomW-(appX(col)-pad):unitW;}
    int appHeight(int row){return row==rows-1?roomH-(appY(row)-appTop):unitH;}
    int realtyY(){return appTop+roomH+gap;}
    int expandedHeight(){return columns==1?2*unitH+gap:unitH;}
}
