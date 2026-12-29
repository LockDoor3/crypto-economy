package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.ShopDialogGeometry.Rect;

/** Shared shop grid, responsive panel and one permanent scrollbar lane. */
final class TeamLayout {
    enum Tab{ FRIENDS, ONLINE, INVITES, SETTINGS }
    static Tab initialTab(boolean inTeam,boolean incoming){return incoming?Tab.INVITES:inTeam?Tab.FRIENDS:Tab.ONLINE;}
    static final int PAD=LaptopLayoutGrid.PAD,GAP=LaptopLayoutGrid.GAP,TAB=18,STEP=36,ROW=34;
    final Rect panel,tabs,list,track,body;
    final int footerY,visible,maximum;
    final boolean fits;
    TeamLayout(int width,int height,int reserved,int total){
        int w=Math.max(1,Math.min(440,width-16)),h=Math.max(1,Math.min(312,height-16));
        panel=new Rect((width-w)/2,(height-h)/2,w,h);
        int x=panel.x()+PAD, y=panel.y()+30, inner=Math.max(0,w-2*PAD);
        tabs=new Rect(x,y,inner,TAB);
        int top=y+TAB+GAP+reserved;
        footerY=panel.y()+h-22;
        int listHeight=Math.max(0,footerY-GAP-top);
        list=new Rect(x,top,inner,listHeight);
        int px=x+GAP,py=top+GAP,available=Math.max(0,listHeight-2*GAP);
        visible=Math.max(0,(available+2)/STEP);
        int viewport=visible==0?0:visible*STEP-2;
        maximum=Math.max(0,total-Math.max(1,visible));
        int lane=LaptopShopTileGrid.SCROLLBAR_WIDTH;
        int trackX=list.right()-GAP-lane;
        body=new Rect(px,py,Math.max(0,trackX-GAP-px),viewport);
        track=new Rect(trackX,py,lane,viewport);
        fits=w>=190&&h>=124&&visible>0&&body.w()>=132;
    }
    Rect tab(int i,int count){int span=tabs.w()+GAP;int x=tabs.x()+span*i/count;return new Rect(x,tabs.y(),span*(i+1)/count-span*i/count-GAP,TAB);}
    Rect row(int local,int displacement){return new Rect(body.x(),body.y()+local*STEP-displacement,body.w(),ROW);}
    int shown(int first,int displacement,int total){return Math.max(0,Math.min(visible+(displacement>2?1:0),total-first));}
    static Rect action(Rect row,int i,int count){int w=Math.min(70,Math.max(42,(row.w()-90-(count+1)*GAP)/Math.max(1,count)));return new Rect(row.right()-GAP-(count-i)*(w+GAP)+GAP,row.y()+3,w,TAB);}
    Rect thumb(int total,double position){int h=Math.max(0,Math.min(track.h(),Math.max(7,(int)Math.round(track.h()*visible/(double)Math.max(1,total)))));int off=(int)Math.round((track.h()-h)*position/Math.max(1,maximum));return new Rect(track.x()+1,track.y()+off,Math.max(0,track.w()-2),h);}
}
