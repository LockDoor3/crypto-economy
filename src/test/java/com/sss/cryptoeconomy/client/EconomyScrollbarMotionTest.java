package com.sss.cryptoeconomy.client;

import com.sss.cryptoeconomy.SmoothScrollPosition;

public final class EconomyScrollbarMotionTest {
    private static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args){
        check(EconomyScrollbar.WIDTH==7);
        int cases=0;
        for(int total=0;total<=200;total++)for(int first=0;first<=total;first++)
            for(int shift=0;shift<14;shift++){
                int height=124,face=12,step=14;
                int count=EconomyScrollbar.visibleRows(total,first,shift,step,height);
                for(int y=-1;y<=height;y++){
                    int actual=EconomyScrollbar.rowAt(y,shift,step,face,height);
                    if(y<0||y>=height)check(actual==-1);
                    else if((y+shift)%step>=face)check(actual==-1);
                    else {check(actual==(y+shift)/step);if(first+actual<total)check(actual<count);}
                }
                cases++;
            }
        check(EconomyScrollbar.clampTop(10,100,Integer.MAX_VALUE,20)==90);
        check(EconomyScrollbar.clampTop(10,100,Integer.MIN_VALUE,20)==10);
        var motion=new SmoothScrollPosition();long t=1_000_000_000L;
        motion.update(0,100,t);motion.update(10,100,t+35_000_000L);
        check(motion.position()>0&&motion.position()<10);
        motion.update(20,100,t+70_000_000L);check(motion.position()<20);
        motion.drag(99.5,100,t+75_000_000L);check(motion.first()==99&&motion.displacement(14)==7);
        motion.update(8,8,t+80_000_000L);check(motion.position()==8);
        motion.update(0,0,t+85_000_000L);check(motion.position()==0);
        System.out.println("Catalogue rail and clipped smooth history viewport: "+cases+" cases");
    }
}
