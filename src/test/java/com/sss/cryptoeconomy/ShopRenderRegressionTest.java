package com.sss.cryptoeconomy;

import java.math.BigInteger;

/** Source-only Shop checks: full legacy lock raster equivalence and exact safe quantity selection. */
public final class ShopRenderRegressionTest {
    public static void main(String[] args){
        checkSmoothScroll();
        check(ShopStudyLock.choose(true,false,false,false,true)==ShopStudyLock.READY,"full stack does not require money");
        check(ShopStudyLock.choose(true,false,true,true,false)==ShopStudyLock.READY,"sample and funds unlock a normal item");
        check(ShopStudyLock.choose(true,false,true,false,false)==ShopStudyLock.BLOCKED,"funds alone do not unlock an ordinary item");
        check(ShopStudyLock.choose(true,true,true,false,false)==ShopStudyLock.READY,"funded payment-only study is ready");
        check(ShopStudyLock.choose(true,true,false,true,true)==ShopStudyLock.PAYMENT,"cash-only study without funds keeps its dedicated lock");
        check(ShopStudyLock.choose(false,true,true,true,true)==ShopStudyLock.BLOCKED,"prerequisite blocks every research route");
        checkLock(false,new int[]{28,34,34,127,119,119,127},7,2,91,49);
        checkLock(true,new int[]{14,10,31,27,31},5,1,37,19);
        var star=BigInteger.valueOf(130_000);
        check(ShopPurchasePreview.tone(true,BigInteger.valueOf(50_000),star)==ShopPurchasePreview.Tone.UNAFFORDABLE,
                "$500 must be insufficient for $1300");
        check(ShopPurchasePreview.tone(true,star,star)==ShopPurchasePreview.Tone.AFFORDABLE,"exact balance");
        check(ShopPurchasePreview.tone(true,star.subtract(BigInteger.ONE),star)==ShopPurchasePreview.Tone.UNAFFORDABLE,
                "one cent below");
        check(ShopPurchasePreview.tone(false,star,star)==ShopPurchasePreview.Tone.UNKNOWN,"unstudied");
        check(ShopPurchasePreview.tone(true,null,star)==ShopPurchasePreview.Tone.UNKNOWN,"missing wallet");
        check(ShopPurchasePreview.tone(true,BigInteger.ZERO,star)==ShopPurchasePreview.Tone.UNAFFORDABLE,"zero wallet");
        check(ShopPurchasePreview.tone(true,star,BigInteger.ZERO)==ShopPurchasePreview.Tone.UNKNOWN,"missing offer");
        max(2_000_000L,100_000,1,64,200,20);
        max(1_999_999L,100_000,1,64,200,19);
        max(10_000_000L,100_000,1,64,200,64);
        max(10_000_000L,100_000,1,16,200,16);
        max(10_000_000L,100_000,1,1,200,1);
        max(2_000_000L,100_000,1,64,12,12);
        max(99_999,100_000,1,64,200,0);
        max(100_000,100_000,1,64,0,0);
        max(1_000,17,3,16,14,4); // 4 full bundles (12 items); no sub-cent partial unit.
        max(1_000,17,3,16,2,0);
        max(1_000,0,1,64,200,0);
        maxQuick(300,800,8,64,64,3);
        maxQuick(1_000,800,8,64,64,10);
        maxQuick(8_000,800,8,64,3,3);
        maxQuick(6_400,800,8,64,100,64);
        maxQuick(10_000,800,8,16,24,16);
        maxQuick(0,800,8,64,64,0);
        maxQuick(99,800,8,64,64,0);
        maxQuick(1_000,17,3,16,14,12);
        maxQuick(16,17,3,16,14,0);
        maxQuick(17,17,3,16,14,3);
        maxQuick(1_000,17,3,16,2,0);
        maxQuick(1_000,1,1,1,12,1);
        maxQuick(1_000,0,8,64,64,0);
        checkDialogFocus();
        check(ShopPurchasePreview.maxBundles(BigInteger.TEN.pow(24),BigInteger.ONE,1,64,4096,64)==64,"huge wallet");
        check(ShopPurchasePreview.maxBundles(null,star,1,64,64,64)==0,"missing wallet cannot buy");
        System.out.println("Shop regression checks passed: 91 -> 49/37 -> 19 lock fills, exact affordability and 0/1/16/20/64 limits.");
    }

    private static void checkSmoothScroll(){
        var motion=new SmoothScrollPosition();
        motion.update(0,12,0);
        motion.update(1,12,16_000_000L);
        check(motion.first()==0&&motion.displacement(60)>0&&motion.displacement(60)<60,"first wheel frame moves by pixels, not a row");
        motion.update(2,12,32_000_000L);
        check(motion.position()>0&&motion.position()<2,"wheel bursts keep easing");
        motion.update(0,12,48_000_000L);
        double reversed=motion.position();
        motion.update(0,12,64_000_000L);
        check(motion.position()<reversed&&motion.position()>0,"reverse smoothly");
        motion.update(0,12,200_000_000L);
        check(motion.position()==0,"exact rest position");
        motion.snap(12);
        check(motion.first()==12&&motion.displacement(60)==0,"thumb drag lands exactly");
        motion.update(12,0,216_000_000L);
        check(motion.position()==0,"a filtered list that fits clears its scroll position");
    }
    private static void max(long balance,long price,int bundle,int stack,int inventory,int expected){
        int actual=ShopPurchasePreview.maxBundles(BigInteger.valueOf(balance),BigInteger.valueOf(price),bundle,stack,inventory,64);
        check(actual==expected,"max bundles: expected "+expected+", got "+actual);
    }

    private static void maxQuick(long balance,long price,int bundle,int stack,int inventory,int expected){
        int actual=ShopPurchasePreview.maxQuickItems(BigInteger.valueOf(balance),BigInteger.valueOf(price),bundle,stack,inventory);
        check(actual==expected,"max quick items: expected "+expected+", got "+actual);
    }

    private static void checkDialogFocus(){
        var none=ShopDialogFocus.NONE;
        var cancel=ShopDialogFocus.CANCEL;
        var primary=ShopDialogFocus.PRIMARY;
        var stack=ShopDialogFocus.STACK;
        check(none.next(false,false)==cancel,"purchase first Tab focuses Cancel");
        check(cancel.next(false,false)==primary&&primary.next(false,false)==cancel,"purchase Tab wraps");
        check(none.next(true,false)==primary&&primary.next(true,false)==cancel,"purchase Shift+Tab");
        check(none.next(true,true)==stack,"study Shift+Tab selects stack");
        check(primary.next(false,true)==stack&&stack.next(false,true)==cancel,"study Tab visits both payment methods");
        check(stack.next(true,true)==primary&&cancel.next(true,true)==stack,"study reverse navigation");
    }

    private static boolean pixel(int[] mask,int size,int x,int y){
        return x>=0&&x<size&&y>=0&&y<mask.length&&(mask[y]&(1<<(size-1-x)))!=0;
    }

    private static int legacyInk(boolean tiny,int[] mask,int size,int x,int y){
        if(pixel(mask,size,x,y))return 3;
        if(tiny){
            if(x==2&&(y==1||y==3))return 0;
            return pixel(mask,size,x-1,y)||pixel(mask,size,x+1,y)||pixel(mask,size,x,y-1)||pixel(mask,size,x,y+1)?1:0;
        }
        if(x==3&&(y==4||y==5))return 0;
        int closest=3;
        for(int dy=-2;dy<=2;dy++)for(int dx=-2;dx<=2;dx++){
            int distance=Math.abs(dx)+Math.abs(dy);
            if(distance<closest&&pixel(mask,size,x+dx,y+dy))closest=distance;
        }
        return closest<3?closest:0;
    }

    private static void checkLock(boolean tiny,int[] mask,int size,int reach,int oldFills,int newFills){
        var spans=ShopLockRaster.spans(tiny);
        int[][] actual=new int[mask.length+reach*2][size+reach*2];
        for(var span:spans){
            check(span.to()>span.from(),"empty span");
            for(int x=span.from();x<span.to();x++){
                check(actual[span.row()+reach][x+reach]==0,"duplicate lock pixel");
                actual[span.row()+reach][x+reach]=span.ink();
            }
        }
        int count=0;
        for(int y=-reach;y<mask.length+reach;y++)for(int x=-reach;x<size+reach;x++){
            int expected=legacyInk(tiny,mask,size,x,y);
            check(actual[y+reach][x+reach]==expected,"changed lock at "+x+","+y);
            if(expected!=0)count++;
        }
        check(count==oldFills&&spans.size()==newFills,"lock work counter: tiny="+tiny+", old="+count+", new="+spans.size());
    }

    private static void check(boolean pass,String failure){
        if(!pass)throw new AssertionError(failure);
    }
}
