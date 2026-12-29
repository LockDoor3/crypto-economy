package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.ShopDialogGeometry.Rect;

public final class ShopHistoryViewportTest {
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    public static void main(String[] args){
        int cases=0;
        for(int w=89;w<=566;w+=3)for(int h=20;h<=430;h+=3)for(int total:new int[]{0,1,10,100,200}){
            Rect frame=new Rect(7,11,w,h);
            var view=ShopHistoryViewport.fit(frame,total);
            Rect body=view.body(),track=view.track();
            int left=body.x()-frame.x(),right=frame.right()-track.right();
            check(left==right,"Symmetric catalogue padding");
            check(track.w()==LaptopShopTileGrid.SCROLLBAR_WIDTH,"Catalogue scrollbar width");
            check(body.right()==(view.maximum()>0?track.x()-LaptopLayoutGrid.GAP:frame.right()-left),"No unused row lane beyond reserved scroll gap");
            check(body.y()==track.y()&&body.h()==track.h(),"Track and clipped rows share viewport");
            check(body.y()>=frame.y()&&body.y()+body.h()<=frame.y()+frame.h(),"Rows never extend past frame");
            if(view.visible()>0){
                for(int shift=0;shift<ShopHistoryViewport.STEP;shift++){
                    var row=view.row(0,shift);
                    if(row.y()+row.h()>body.y())check(view.hovered(0,shift,body.x(),Math.max(row.y(),body.y())),"Moving row hover follows visible pixels");
                    check(!view.hovered(0,shift,body.x(),row.y()+row.h()),"Gap never triggers tooltip");
                    check(!view.hovered(0,shift,body.x(),body.y()-1),"Clipped pixels never trigger tooltip");
                    check(view.shown(0,shift,total)<=view.visible()+1,"Only one entering row");
                }
            }
            cases++;
        }
        var position=new SmoothScrollPosition();position.update(0,100,1_000_000L);
        position.update(1,100,36_000_000L);
        check(position.position()>0&&position.position()<1,"Wheel moves fractionally with existing 70ms response");
        check(position.displacement(ShopHistoryViewport.STEP)>0,"Pixel displacement used during animation");
        position.drag(99.5,100,50_000_000L);
        check(position.first()==99&&position.displacement(ShopHistoryViewport.STEP)==12,"Fractional thumb drag");
        System.out.println("Shop History catalogue scrollbar, clipped hover and layout: "+cases+" viewport cases.");
    }
}
