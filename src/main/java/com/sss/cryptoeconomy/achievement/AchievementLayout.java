package com.sss.cryptoeconomy.achievement;

import java.util.ArrayList;
import java.util.List;

/** Pure layout of the Apps-style category launcher and its separate five-tier dialog. */
public final class AchievementLayout {
    private AchievementLayout() {}
    public record Card(int index,int x,int y,int width,int height) {}

    /** All modal rectangles are absolute scaled GUI pixels. Card face slots below are card-local. */
    public record Rect(int x,int y,int width,int height) {
        public int right(){return x+width;}
        public int bottom(){return y+height;}
    }
    public record Modal(Rect panel,Rect body,Rect details,List<Card> cards,int first,int maxFirst,int columns) {}
    /** Y=-1 means that the compact face omits that line; the selected card still has its full detail panel. */
    public record Face(int lockY,int lockSize,int iconY,int iconSize,int tierY,int titleY,int footerY,int barY) {}
    private static final int GRID=4, PAD=8, HEADER=32, TIERS=5;
    private static int clamp(int x,int lo,int hi){return Math.max(lo,Math.min(x,hi));}
    private static Rect centeredPanel(int sw,int sh,int targetW,int targetH,int extraSideMargin){
        int outer=sw>=320&&sh>=200?PAD:GRID;
        int w=Math.max(0,Math.min(targetW,sw-2*(outer+extraSideMargin))),h=Math.max(0,Math.min(targetH,sh-2*outer));
        return new Rect((sw-w)/2,(sh-h)/2,w,h);
    }
    private static int inset(Rect p){return p.width()>=256&&p.height()>=188?PAD:GRID;}
    private static Rect body(Rect p,int inset,int below){
        int top=Math.min(HEADER,p.height());
        return new Rect(p.x()+Math.min(inset,p.width()/2),p.y()+top,
                Math.max(0,p.width()-2*inset),Math.max(0,p.height()-top-inset-below));
    }
    /** Launcher overview: incomplete rows stay centered and no header/tab row is charged to the grid. */
    public static Modal overview(int screenW,int screenH,int count,int firstRow){
        var panel=centeredPanel(screenW,screenH,440,292,screenW>=272?8:4);
        int inset=inset(panel),n=clamp(count,0,6);
        var body=body(panel,inset,0);
        int innerW=Math.max(0,body.width()-2*inset),innerH=Math.max(0,body.height()-2*inset);
        int cols=Math.max(1,Math.min(Math.max(1,n),Math.min(3,(innerW+GRID)/(76+GRID))));
        int rows=(n+cols-1)/cols;
        int visible=Math.min(rows,Math.max(1,(innerH+GRID)/(66+GRID)));
        int max=Math.max(0,rows-visible),first=clamp(firstRow,0,max);
        var cards=new ArrayList<Card>(6);
        if(visible>0&&innerW>0&&innerH>0){
            int w=Math.min(136,(innerW-GRID*(cols-1))/cols);
            int h=Math.min(116,(innerH-GRID*(visible-1))/visible);
            int top=body.y()+(body.height()-(visible*h+(visible-1)*GRID))/2;
            for(int r=0;r<visible;r++){
                int start=(first+r)*cols,here=Math.min(cols,n-start);
                int left=body.x()+(body.width()-(here*w+(here-1)*GRID))/2;
                for(int c=0;c<here;c++)cards.add(new Card(start+c,left+c*(w+GRID),top+r*(h+GRID),w,h));
            }
        }
        return new Modal(panel,body,new Rect(panel.x()+panel.width()/2,body.bottom(),0,0),List.copyOf(cards),first,max,cols);
    }
    /** Five portrait cards left to right, fixed details below. firstTier slides a contiguous
     * window only when the GUI cannot hold five legible columns (never wraps the sequence). */
    public static Modal category(int screenW,int screenH,int firstTier){
        var panel=centeredPanel(screenW,screenH,508,304,0);
        int inset=inset(panel),free=Math.max(0,panel.height()-HEADER-inset);
        int detailH=Math.min(clamp(((panel.height()+8)/3/GRID)*GRID,44,88),free/2);
        int sep=Math.min(free-detailH,inset==PAD?8:4);
        var body=body(panel,inset,detailH+sep);
        int innerW=Math.max(0,body.width()-2*inset),innerH=Math.max(0,body.height()-2*inset);
        // 50 logical px is enough for the native 320px-wide GUI. Narrower custom viewports page sideways.
        int cols=clamp((innerW+GRID)/(50+GRID),1,TIERS),max=TIERS-cols,first=clamp(firstTier,0,max);
        var cards=new ArrayList<Card>(TIERS);
        if(innerW>0&&innerH>0){
            int h=Math.min(168,innerH);
            // On exceptionally short windows never stretch a portrait card sideways. At the smallest
            // sizes preserve a 50px readable title instead; complete labels remain in the anchored detail panel.
            int w=Math.max(1,Math.min((innerW-(cols-1)*GRID)/cols,Math.min(108,Math.max(50,h-8))));
            int left=body.x()+(body.width()-(cols*w+(cols-1)*GRID))/2;
            int top=body.y()+(body.height()-h)/2;
            for(int i=0;i<cols;i++)cards.add(new Card(first+i,left+i*(w+GRID),top,w,h));
        }
        // The end pointers touch the centers of the actual cards, not the edges of a fixed-width tooltip.
        // Leave the 9px corner radius, 5px shoulder and 2px safety margin clear on either side.
        int detailW=body.width();
        if(cards.size()>1){
            var firstCard=cards.get(0);var lastCard=cards.get(cards.size()-1);
            int span=lastCard.x()+lastCard.width()/2-firstCard.x()-firstCard.width()/2;
            detailW=Math.min(body.width(),Math.max(Math.min(160,body.width()),span+32));
        }
        var details=new Rect(body.x()+(body.width()-detailW)/2,body.bottom()+sep,detailW,detailH);
        return new Modal(panel,body,details,List.copyOf(cards),first,max,cols);
    }
    /** Separate lock, emblem, material label, achievement title, percentage and 4px progress
     * track. No animation moves these anchors. Empty compact slots give their space to the emblem. */
    public static Face face(int width,int height,boolean tierCard){
        return face(width,height,tierCard,false);
    }
    public static Face face(int width,int height,boolean tierCard,boolean twoLineTitle){
        int p=height>=86?PAD:GRID;
        int size=(tierCard?height>=25:height>=66)?(height>=76?7:5):0;
        int lockY=size==0?0:(size==7?6:4),afterLock=size==0?p:lockY+size+(size==7?2:1)+GRID;
        int bar=height>=38?height-p-2-GRID:-1,footer=height>=66?bar-11:-1;
        int textEnd=footer>=0?footer-3:bar>=0?bar-3:height-3;
        int title=textEnd>=12?textEnd-(twoLineTitle&&height>=116?19:9):-1,tier=tierCard&&height>=94?title-12:-1;
        int artEnd=tier>=0?tier-GRID:title>=0?title-3:height-3;
        int available=Math.max(0,artEnd-afterLock);
        int icon=Math.max(0,Math.min(tierCard?68:64,Math.min(width-2*p,available)));
        if(icon<9)icon=0;
        return new Face(lockY,size,afterLock+(available-icon)/2,icon,tier,title,footer,bar);
    }

}
