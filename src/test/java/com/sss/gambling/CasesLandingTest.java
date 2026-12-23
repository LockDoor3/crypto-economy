package com.sss.gambling;

import java.util.UUID;

/** Cosmetic motion test: no server, payout logic or Minecraft bootstrap required. */
public final class CasesLandingTest {
    public static void main(String[] args) {
        checkTiming();
        checkPointerLane();
        final int start=12,winner=44;
        final float pointer=190;
        int nearLeft=0,nearRight=0;
        for(int i=0;i<4096;i++){
            UUID id=new UUID(0x243f6a8885a308d3L,i);
            double offset=CasesView.LandingMotion.fraction(id);
            if(offset!=CasesView.LandingMotion.fraction(id)||Math.abs(offset)>1)
                throw new AssertionError("case offset must be stable and bounded");
            if(offset>.83)nearLeft++;
            if(offset<-.83)nearRight++;
            for(int pitch=33;pitch<=112;pitch++){
                int width=pitch*4/5-2;
                double end=CasesView.LandingMotion.position(start,winner,0,offset,width,pitch,1,SpinAnimation.NORMAL_MS);
                float settled=CasesView.LandingMotion.cardCenter(pointer,winner,end,pitch);
                if(pointer<settled-width*.5+5.999||pointer>settled+width*.5-5.999)
                    throw new AssertionError("pointer outside the safe part of the actual winner");
                if(Math.round(end)!=winner)
                    throw new AssertionError("cosmetic offset selected an adjacent reel item");
                double next=CasesView.LandingMotion.position(start,winner,offset,0,width,pitch,0,SpinAnimation.NORMAL_MS);
                float inherited=CasesView.LandingMotion.cardCenter(pointer,start,next,pitch);
                if(Math.abs(settled-inherited)>.001)
                    throw new AssertionError("next spin jumps away from the previous viewport");
            }
        }
        if(nearLeft<300||nearLeft>510||nearRight<300||nearRight>510)
            throw new AssertionError("expected occasional edge stops in both directions: "+nearLeft+", "+nearRight);
        System.out.println("Cases reel landing offsets, timing, and pointer lane passed");
    }

    private static void checkPointerLane() {
        float maxPop=0;
        for(int i=0;i<=1000;i++){
            float phase=i/1000f;
            float pulse=(float)Math.sin(Math.PI*phase);
            maxPop=Math.max(maxPop,CasesView.PointerLayout.cardScale(phase,pulse,.50f));
        }
        if(maxPop!=1.5f)throw new AssertionError("card pop envelope changed: "+maxPop);
        int trackY=7;
        for(int panelHeight=90;panelHeight<=650;panelHeight++){
            for(int maxCard=60;maxCard<=102;maxCard++){
                int cardHeight=Math.min(maxCard,Math.max(24,Math.round((panelHeight-88)*.33f)));
                var layout=CasesView.PointerLayout.at(trackY,cardHeight,panelHeight);
                float top=layout.cardCenter()-cardHeight*maxPop/2;
                float bottom=layout.cardCenter()+cardHeight*maxPop/2;
                if(top<trackY+2||bottom+2>layout.markerY()-10)
                    throw new AssertionError("largest card overlaps the track frame or marker glow");
                if(layout.markerY()+10>trackY+layout.trackHeight()-2)
                    throw new AssertionError("marker overlaps the bottom frame");
                if(layout.leaderStart(cardHeight,maxPop)<bottom+1||layout.leaderEnd()<=layout.leaderStart(cardHeight,maxPop))
                    throw new AssertionError("leader does not fit between card and pointer");
                if(trackY+layout.trackHeight()+2>=panelHeight-5)
                    throw new AssertionError("marker lane takes the whole results panel");
            }
        }
    }

    private static void checkTiming() {
        int normal=SpinAnimation.NORMAL_MS, fast=SpinAnimation.FAST_MS;
        if(normal!=5000||fast!=3000)throw new AssertionError("case spin durations changed");
        double last=-1;
        for(int i=0;i<=1000;i++){
            double t=i/1000.0;
            double current=CasesView.LandingMotion.progress(t,normal);
            if(current<last||current>1)throw new AssertionError("regular spin jumps backward or overshoots");
            double original=SpinAnimation.progress(t);
            if(Double.doubleToLongBits(CasesView.LandingMotion.progress(t,fast))!=Double.doubleToLongBits(original))
                throw new AssertionError("fast spin easing changed");
            last=current;
        }
        if(CasesView.LandingMotion.progress(0,normal)!=0||last!=1)
            throw new AssertionError("start or finish drifted");
        double early=.25/5;
        if(CasesView.LandingMotion.progress(early,normal)<1.50*SpinAnimation.progress(early))
            throw new AssertionError("regular reel is not sufficiently faster at the start");
        double tail=.999;
        double remaining=1-CasesView.LandingMotion.progress(tail,normal);
        if(remaining<=0||Math.abs(remaining/(1-SpinAnimation.progress(tail))-1)>.004)
            throw new AssertionError("regular reel must retain its smooth braking tail");
    }
}
