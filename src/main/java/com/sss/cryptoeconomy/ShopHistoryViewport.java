package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.ShopDialogGeometry.Rect;

/** History uses the catalogue's independent scrollbar lane and a pixel-aligned clipped row viewport. */
record ShopHistoryViewport(Rect body,Rect track,int visible,int maximum) {
    static final int STEP=24, ROW_GAP=2, HEIGHT=STEP-ROW_GAP;

    static ShopHistoryViewport fit(Rect frame,int total){
        int pad=Math.min(LaptopShopTileGrid.padding(frame.h()-STEP),
                Math.max(0,(frame.w()-LaptopShopTileGrid.SCROLL_LANE-1)/2));
        int available=Math.max(0,frame.h()-2*pad);
        int visible=Math.max(0,(available+ROW_GAP)/STEP);
        int height=visible==0?0:visible*STEP-ROW_GAP;
        int maximum=Math.max(0,total-Math.max(1,visible));
        int x=frame.x()+pad,y=frame.y()+pad;
        int trackX=frame.right()-pad-LaptopShopTileGrid.SCROLLBAR_WIDTH;
        int right=maximum>0?trackX-LaptopLayoutGrid.GAP:frame.right()-pad;
        return new ShopHistoryViewport(new Rect(x,y,Math.max(0,right-x),height),
                new Rect(trackX,y,LaptopShopTileGrid.SCROLLBAR_WIDTH,height),visible,maximum);
    }

    Rect row(int local,int displacement){
        return new Rect(body.x(),body.y()+local*STEP-displacement,body.w(),HEIGHT);
    }

    int shown(int first,int displacement,int total){
        return Math.max(0,Math.min(visible+(displacement>ROW_GAP?1:0),total-first));
    }

    boolean hovered(int local,int displacement,double x,double y){
        return body.has(x,y)&&row(local,displacement).has(x,y);
    }
}
