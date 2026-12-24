package com.sss.cryptoeconomy;

/** Responsive geometry for the settings card and its aligned three preference rows. */
record LaptopThemeLayout(int frameInset,int cardInset,int frameTop,int frameHeight,int cardTop,int cardHeight,
                         int columns,int rows,int cardGap,int toggleHeight,int toggleGap,int footerY,int backTop,int backHeight,
                         int width,int height) {
    static LaptopThemeLayout fit(int width,int height,int lineHeight,int themeCount){
        boolean tight=height<124,compact=height<165;
        int outer=width<280?LaptopLayoutGrid.GAP:LaptopLayoutGrid.PAD;
        int inner=compact||width<280?LaptopLayoutGrid.GAP:6;
        int cardInset=outer+inner,cardWidth=Math.max(1,width-2*cardInset);
        int cardGap=tight?2:LaptopLayoutGrid.GAP;
        int fitting=Math.max(1,(cardWidth+cardGap)/(30+cardGap));
        int columns=fitting>=themeCount?themeCount:fitting>=2?2:1,rows=(themeCount+columns-1)/columns;
        int toggleHeight=tight?12:compact?14:18,toggleGap=compact?2:LaptopLayoutGrid.GAP;
        int header=tight?20:compact?22:29;
        int cardTop=compact?Math.max(lineHeight+2,tight?11:13):Math.max(lineHeight+6,16);
        int bottom=compact?(tight?2:4):6;
        int footerY=height-lineHeight-(tight?1:3);
        int room=footerY-header-cardTop-bottom-3*(toggleHeight+toggleGap)-Math.max(1,toggleGap)-(rows-1)*cardGap;
        int rowHeight=Math.max(1,Math.min(34,Math.floorDiv(room,rows)));
        int frameHeight=cardTop+rows*rowHeight+(rows-1)*cardGap+bottom;
        return new LaptopThemeLayout(outer,cardInset,header,frameHeight,cardTop,rowHeight,columns,rows,cardGap,
                toggleHeight,toggleGap,footerY,tight?3:compact?4:6,tight?14:compact?16:18,width,height);
    }
    int frameWidth(){return Math.max(1,width-2*frameInset);}
    int frameRight(){return width-frameInset;}
    int cardWidth(){return Math.max(1,width-2*cardInset);}
    int cardX(int col){int strips=cardWidth()-(columns-1)*cardGap;return cardInset+strips*col/columns+col*cardGap;}
    int cardW(int col){int strips=cardWidth()-(columns-1)*cardGap;return strips*(col+1)/columns-strips*col/columns;}
    int cardY(int row){return frameTop+cardTop+row*(cardHeight+cardGap);}
    int toggleY(int row){return frameTop+frameHeight+toggleGap+row*(toggleHeight+toggleGap);}
    int balanceWidth(){return Math.max(1,frameWidth()-toggleHeight-toggleGap);}
    int gearX(){return frameRight()-toggleHeight;}
}
