package com.sss.cryptoeconomy;

import java.util.ArrayList;
import java.util.List;

/** Same Shop lock and halo pixels, coalesced into immutable horizontal color runs. */
final class ShopLockRaster {
    static final int FILTER_GLYPH_SIZE=7;
    private static final int[] LARGE={0b0011100,0b0100010,0b0100010,0b1111111,0b1110111,0b1110111,0b1111111};
    private static final int[] SMALL={0b01110,0b01010,0b11111,0b11011,0b11111};
    private static final List<Span> LARGE_SPANS=build(LARGE,FILTER_GLYPH_SIZE,2);
    private static final List<Span> OPEN_LARGE_SPANS=buildOpenLarge();
    private static final List<Span> SMALL_SPANS=build(SMALL,5,1);

    // Ink 1/2 is near/far translucent halo, ink 3 is the opaque lock.
    record Span(int from,int to,int row,int ink){}

    /** Place the toolbar glyph on the painted face; the bottom shadow is never part of its center. */
    record Origin(float x,float y){}
    static Origin filterOrigin(int x,int y,int w,int h,int depth,float faceOffset){
        return new Origin(x+(w-FILTER_GLYPH_SIZE)*.5f,y+faceOffset+(h-depth-FILTER_GLYPH_SIZE)*.5f);
    }

    static List<Span> spans(boolean small){return small?SMALL_SPANS:LARGE_SPANS;}
    static List<Span> filterSpans(boolean open){return open?OPEN_LARGE_SPANS:LARGE_SPANS;}

    private static List<Span> buildOpenLarge(){
        int[] open=LARGE.clone();
        open[2]&=~0b0000010; // Lift the right shackle leg, retaining the shared lock body.
        return build(open,FILTER_GLYPH_SIZE,2);
    }

    private static boolean pixel(int[] mask,int size,int x,int y){
        return x>=0&&x<size&&y>=0&&y<mask.length&&(mask[y]&(1<<(size-1-x)))!=0;
    }

    private static int ink(int[] mask,int size,int reach,int x,int y){
        if(pixel(mask,size,x,y))return 3;
        if(size==5?x==2&&(y==1||y==3):x==3&&(y==4||y==5))return 0;
        int closest=reach+1;
        for(int dy=-reach;dy<=reach;dy++)for(int dx=-reach;dx<=reach;dx++){
            int distance=Math.abs(dx)+Math.abs(dy);
            if(distance<closest&&pixel(mask,size,x+dx,y+dy))closest=distance;
        }
        return closest<=reach?closest:0;
    }

    private static List<Span> build(int[] mask,int size,int reach){
        var spans=new ArrayList<Span>();
        for(int y=-reach;y<mask.length+reach;y++){
            int from=-reach, previous=0;
            for(int x=-reach;x<=size+reach;x++){
                int next=x==size+reach?0:ink(mask,size,reach,x,y);
                if(next==previous)continue;
                if(previous!=0)spans.add(new Span(from,x,y,previous));
                from=x;
                previous=next;
            }
        }
        return List.copyOf(spans);
    }

    private ShopLockRaster(){}
}
