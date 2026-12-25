package com.sss.cryptoeconomy.achievement;

import java.util.ArrayList;
import java.util.List;

/** Four-pixel card rhythm, centered incomplete rows, bounded scrolling at small GUI scales. */
public record AchievementLayout(int tabsTop,int tabHeight,int tabColumns,int tabsRows,int bodyTop,int bodyBottom,
                                int scrollRow,int maxScrollRow,int frameInset,int cardInset,int verticalInset,List<Card> cards) {
    public record Card(int index,int x,int y,int width,int height){}
    public record Tooltip(int x,int y,int width,int height){}
    /** Mouse-relative placement, clamped to the SCREEN rather than the hovered widget's dimensions. */
    public static Tooltip tooltip(int screenW,int screenH,int mouseX,int mouseY,int desiredW,int desiredH){
        int w=Math.min(desiredW,Math.max(1,screenW-8)),h=Math.min(desiredH,Math.max(1,screenH-8));
        int x=mouseX+10,y=mouseY+10;
        if(x+w>screenW-4)x=mouseX-w-10;
        if(y+h>screenH-4)y=mouseY-h-10;
        return new Tooltip(Math.max(4,Math.min(screenW-w-4,x)),Math.max(4,Math.min(screenH-h-4,y)),w,h);
    }
    public record CardContent(int iconSize,int iconY,int titleY,int footerY,int lockSize,int lockY,boolean full){}
    /** Like the launcher, a centered emblem is followed by its caption underneath.
     * Reserve a separate strip for progress, and two pixels for the raised face's depth. */
    public static CardContent content(int w,int h){
        // Reserve the same centered Shop lock row for every tier so earned/locked
        // emblems and titles stay aligned. Only a locked tier actually renders it.
        int lockSize=h>=80?7:5,lockY=h>=80?5:3;
        int lockEnd=lockY+lockSize+(lockSize==7?2:1);
        if(h<42)return new CardContent(0,0,Math.max(lockEnd+2,(h-10)/2),h-4,lockSize,lockY,false);
        int footerY=h-17;
        int titleY=footerY-13;
        int iconStart=lockEnd+3,available=Math.max(0,titleY-3-iconStart);
        int iconSize=Math.max(0,Math.min(48,Math.min(w-20,available)));
        if(iconSize<9)iconSize=0;
        int iconY=iconStart+Math.max(0,(available-iconSize)/2);
        return new CardContent(iconSize,iconY,titleY,footerY,lockSize,lockY,true);
    }
    public static AchievementLayout fit(int width,int height,int categories,int cardCount,int requestedScroll){
        int gap=4,pad=8,span=width-2*pad,n=Math.max(1,categories+1);
        boolean compact=height<174||width<300;
        int tabHeight=compact?14:18,tabsTop=compact?28:34;
        int tabColumns=width>=360?n:Math.min(n,4),tabRows=(n+tabColumns-1)/tabColumns;
        int bodyTop=tabsTop+tabRows*(tabHeight+gap)+4,bodyBottom=height-(compact?17:24);
        // The same eight-pixel outer and inner frame as Choose Apps; on very small screens
        // narrow only the inner margins so the content remains scrollable.
        int frameInset=pad,cardInset=compact?4:8;
        int bodyHeight=Math.max(0,bodyBottom-bodyTop);
        int verticalInset=Math.min(cardInset,Math.max(0,(bodyHeight-22)/2));
        int room=Math.max(0,bodyHeight-2*verticalInset);
        int gridWidth=width-2*(frameInset+cardInset);
        if(cardCount<=0||room<22)return new AchievementLayout(tabsTop,tabHeight,tabColumns,tabRows,bodyTop,bodyBottom,0,0,frameInset,cardInset,verticalInset,List.of());
        int cols=Math.min(width>=225?3:2,cardCount),rows=(cardCount+cols-1)/cols;
        int visibleRows=Math.min(rows,Math.max(1,(room+gap)/(52+gap)));
        int maxScroll=Math.max(0,rows-visibleRows),scroll=Math.max(0,Math.min(maxScroll,requestedScroll));
        int cellW=(gridWidth-(cols-1)*gap)/cols;
        int cellH=Math.min(106,(room-(visibleRows-1)*gap)/visibleRows);
        int top=bodyTop+verticalInset+(room-(cellH*visibleRows+gap*(visibleRows-1)))/2;
        var cards=new ArrayList<Card>();
        for(int i=scroll*cols;i<Math.min(cardCount,(scroll+visibleRows)*cols);i++){
            int row=i/cols,col=i%cols,inRow=Math.min(cols,cardCount-row*cols);
            int start=(width-(inRow*cellW+(inRow-1)*gap))/2;
            cards.add(new Card(i,start+col*(cellW+gap),top+(row-scroll)*(cellH+gap),cellW,cellH));
        }
        return new AchievementLayout(tabsTop,tabHeight,tabColumns,tabRows,bodyTop,bodyBottom,scroll,maxScroll,frameInset,cardInset,verticalInset,List.copyOf(cards));
    }
}
