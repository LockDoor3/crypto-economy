package com.sss.cryptoeconomy;

/** Pure animation curves for the achievement surface. All distances are GUI units, not screen pixels. */
final class AchievementCardMotion {
    static final int PERIOD_MS = 2500, CLICK_MS = 500;
    static final int INSET = 6;
    static final float MAX_RADIUS = 2.4f;
    static final int BADGE_PERIOD_MS = 3600, BADGE_MOTES = 18;
    static final float BADGE_RADIUS = 1.65f;
    private static final float QUARTER = (float)(Math.PI*.5);

    private AchievementCardMotion() {}

    /**
     * Per-card, analytic virtual time. A click changes velocity, never the existing
     * phase. Integrating a smoothstep pulse makes the phase continuous for sparse
     * render frames as well as fast ones; the elapsed extra time stays accumulated.
     */
    static final class ParticleClock {
        static final long BOOST_MS=2000, RISE_MS=300;
        private static final double PEAK_BOOST=1.2;
        private long pressedAt;
        private boolean pressed;
        private double accumulatedExtra,initialBoost;

        private static double ease(double u){return u*u*(3.0-2.0*u);}
        private static double area(double u){return u*u*u*(1.0-.5*u);}
        private long age(long now){
            if(now<=pressedAt)return 0;
            long delta=now-pressedAt;
            return delta<0?BOOST_MS:Math.min(delta,BOOST_MS);
        }
        private double boost(long age){
            if(age<RISE_MS)return initialBoost+(PEAK_BOOST-initialBoost)*ease(age/(double)RISE_MS);
            return PEAK_BOOST*(1.0-ease((age-RISE_MS)/(double)(BOOST_MS-RISE_MS)));
        }
        private double extra(long age){
            double rise=Math.min(age,RISE_MS)/(double)RISE_MS;
            double integrated=RISE_MS*(initialBoost*rise+(PEAK_BOOST-initialBoost)*area(rise));
            if(age>RISE_MS){
                double decay=(age-RISE_MS)/(double)(BOOST_MS-RISE_MS);
                integrated+=(BOOST_MS-RISE_MS)*PEAK_BOOST*(decay-area(decay));
            }
            return integrated;
        }
        void press(long now){
            if(pressed){
                long age=age(now);
                // Repeated clicks restart the rise from its current rate (not zero)
                // and retain every millisecond of prior integrated motion.
                accumulatedExtra+=extra(age);
                initialBoost=boost(age);
            }
            pressedAt=now;pressed=true;
        }
        double speed(long now){return pressed?1.0+boost(age(now)):1.0;}
        double offset(long now){return pressed?accumulatedExtra+extra(age(now)):0;}
        long time(long now){
            long offset=Math.round(offset(now));
            return now>Long.MAX_VALUE-offset?Long.MAX_VALUE:now+offset;
        }
    }

    static float unit(float x) { return x > 0 ? Math.min(x, 1f) : 0f; }

    private static float smooth(float t) {
        float s = unit(t);
        return s * s * (3f - 2f * s);
    }

    static float click(long age) {
        if (age <= 0 || age >= CLICK_MS) return 0f;
        return age < 160 ? smooth(age / 160f) : smooth((CLICK_MS - age) / 340f);
    }

    private static int baseBudget(int tier) { return 3 + Math.max(0, Math.min(4, tier)); }

    static int budget(int tier) {
        int base=baseBudget(tier);
        int clamped=Math.max(0,Math.min(4,tier));
        return base*(clamped==3?2:clamped==4?3:1);
    }

    /** The overview uses tier 1; the renderer never calls this for a locked card. */
    static int badgeBudget(int tier) { return tier==4?BADGE_MOTES:0; }

    // Same 2.5 s cadence and .23 staggering as CasesView.drawDropCard; each card starts differently.
    static float phase(long now, int seed, int lane) {
        int base = (int)Math.floorMod(now, PERIOD_MS);
        int offset = Math.floorMod(seed * 317 + lane * 575, PERIOD_MS);
        return ((base + offset) % PERIOD_MS) / (float)PERIOD_MS;
    }

    // Fixed golden-step lanes, never orbiting or jumping around a moving pointer.
    static float laneX(int seed, int lane, int width) {
        int channel = Math.floorMod(seed * 197 + lane * 382, 1000);
        return INSET + (.05f + .90f * channel / 1000f) * (width - 2 * INSET);
    }

    // Dense tiers use a coprime lattice: evenly spaced x positions and independent
    // evenly staggered y phases. Neighbouring columns are far apart vertically.
    private static int stride(int tier){return tier==3?5:8;}
    static float phase(long now,int seed,int lane,int tier){
        if(tier!=3&&tier!=4)return phase(now,seed,lane);
        int n=budget(tier),period=PERIOD_MS*n;
        long seedOffset=Math.floorMod((long)seed*317L,PERIOD_MS);
        int offset=Math.floorMod(lane*stride(tier),n)*PERIOD_MS;
        return Math.floorMod((Math.floorMod(now,PERIOD_MS)+seedOffset)*n+offset,period)/(float)period;
    }

    static float laneX(int seed,int lane,int width,int tier){
        if(tier!=3&&tier!=4)return laneX(seed,lane,width);
        int n=budget(tier);
        // Keep the 2 end lanes safely within the card and preserve all n positions.
        return INSET+(.05f+.90f*lane/(n-1f))*(width-2*INSET);
    }

    static float minimumSeparation(int width,int height,int tier){
        if(tier!=3&&tier!=4)return 2f*MAX_RADIUS;
        int n=budget(tier);
        float dx=.90f*(width-2*INSET)/(n-1f),dy=(height-2*INSET)/(float)n;
        float min2=Float.POSITIVE_INFINITY;
        for(int i=1;i<n;i++){
            int ySteps=Math.floorMod(i*stride(tier),n);
            float x=i*dx,y=Math.min(ySteps,n-ySteps)*dy;
            min2=Math.min(min2,x*x+y*y);
        }
        // Circular y distance lower-bounds the actual 2D screen-space separation.
        return (float)Math.sqrt(min2);
    }

    static float risingRadius(int width,int height,int tier){
        return tier!=3&&tier!=4?MAX_RADIUS:Math.min(MAX_RADIUS,.44f*minimumSeparation(width,height,tier));
    }

    static float laneY(float phase, int height) {
        return INSET + (1f - unit(phase)) * (height - 2 * INSET);
    }

    // Vanishing light AND slope at both wrap boundaries. No frame-by-frame random samples.
    static float fade(float phase) {
        return smooth(phase / .24f) * smooth((1f - phase) / .40f);
    }

    static float energy(float phase, float hover, float click, float visibility, int tier) {
        // Increase density, not each mote's brightness (which must never overflow ARGB).
        return fade(phase) * unit(visibility) * (61f + baseBudget(tier) * 5f + 36f * unit(hover) + 77f * unit(click));
    }

    static float badgePhase(long now,int seed,int lane) {
        int base=Math.floorMod(now,BADGE_PERIOD_MS);
        int offset=(int)Math.floorMod((long)seed*317L,BADGE_PERIOD_MS);
        // A coprime temporal ordering prevents adjacent emitters lighting up together.
        return (base+offset+Math.floorMod(lane*7,BADGE_MOTES)*(BADGE_PERIOD_MS/BADGE_MOTES))%BADGE_PERIOD_MS/(float)BADGE_PERIOD_MS;
    }

    static float badgeEnergy(float phase,float hover,float click,float visibility) {
        return fade(phase)*unit(visibility)*(40f+15f*unit(hover)+13f*unit(click));
    }

    static float badgeMoteRadius(int size,int lane){
        return Math.min(BADGE_RADIUS,size/30f)*(.82f+.09f*(lane%3));
    }

    static float badgeTravel(int size,int lane){
        return Math.min(9f,size*.16f)*(.88f+.12f*(lane%3));
    }

    /** Source pixels measured from each original PNG's alpha >=128 boundary.
     * Edges are pixel centres (+.5); never emit from the transparent 256x256 canvas. */
    record Badge(float left,float top,float right,float bottom,float radius){}
    private static final Badge WALLET=new Badge(17.5f,13.5f,238.5f,234.5f,61f);
    private static final Badge REALTY=new Badge(18.5f,18.5f,237.5f,237.5f,48f);
    private static final Badge COMMON=new Badge(18.5f,14.5f,237.5f,233.5f,52f);
    static Badge badge(int category){
        return category==0?WALLET:category==1?REALTY:COMMON;
    }

    /** Matches GamblingTheme.economyPanel's 9px / 6px rounded corner radius. */
    static float panelRadius(int width,int height) {
        return Math.min(Math.min(width,height)*.5f,Math.min(width,height)>=30?9f:6f);
    }

    static float cardMargin(float x,float y,int width,int height){
        float r=panelRadius(width,height),qx=Math.abs(x-width*.5f)-(width*.5f-r);
        float qy=Math.abs(y-height*.5f)-(height*.5f-r);
        float ox=Math.max(0,qx),oy=Math.max(0,qy);
        return r-(float)Math.sqrt(ox*ox+oy*oy)-Math.min(Math.max(qx,qy),0f);
    }

    static float clipFade(float x,float y,int width,int height,float radius){
        return smooth((cardMargin(x,y,width,height)-radius-.15f)/1.8f);
    }

    private static long point(float x,float y) {
        return ((long)Float.floatToRawIntBits(x)<<32)|(Float.floatToRawIntBits(y)&0xffffffffL);
    }
    static float pointX(long p) { return Float.intBitsToFloat((int)(p>>>32)); }
    static float pointY(long p) { return Float.intBitsToFloat((int)p); }

    /**
     * Each mote is emitted from a fixed, distributed point on the small badge's
     * actual rounded outline. Its entire life drifts outward along that point's
     * normal; it never orbits or slides around the outer achievement card.
     */
    static long badgePoint(int category,int iconX,int iconY,int size,int seed,int lane,float phase){
        Badge b=badge(category);
        float scale=size/256f,l=iconX+b.left*scale,t=iconY+b.top*scale;
        float right=iconX+b.right*scale,bottom=iconY+b.bottom*scale,r=b.radius*scale;
        float horizontal=right-l-2*r,vertical=bottom-t-2*r,arc=r*QUARTER;
        // An evenly spaced (rotated by category seed) perimeter anchor, independent
        // of age. Even very dense emitters originate from different locations.
        float anchor=(Math.floorMod(seed*17,256)/256f+lane/(float)BADGE_MOTES)%1f;
        float distance=anchor*(2f*(horizontal+vertical)+4*arc);
        float out=unit(phase)*badgeTravel(size,lane);
        if(distance<=horizontal)return point(l+r+distance,t-out);
        distance-=horizontal;
        if(distance<=arc)return arcPoint(right-r,t+r,r+out,-QUARTER+distance/r);
        distance-=arc;
        if(distance<=vertical)return point(right+out,t+r+distance);
        distance-=vertical;
        if(distance<=arc)return arcPoint(right-r,bottom-r,r+out,distance/r);
        distance-=arc;
        if(distance<=horizontal)return point(right-r-distance,bottom+out);
        distance-=horizontal;
        if(distance<=arc)return arcPoint(l+r,bottom-r,r+out,QUARTER+distance/r);
        distance-=arc;
        if(distance<=vertical)return point(l-out,bottom-r-distance);
        distance-=vertical;
        return arcPoint(l+r,t+r,r+out,2f*QUARTER+Math.max(0f,Math.min(QUARTER,distance/r)));
    }

    private static long arcPoint(float cx,float cy,float radius,float angle) {
        return point(cx+radius*(float)Math.cos(angle),cy+radius*(float)Math.sin(angle));
    }

    static float overlapFade(float x,float y,float radius,int width,int height,int seed,long now,int tier,float risingRadius){
        float result=1f;
        // As badge motes cross the rising layer, fade rather than drawing a pair.
        // No pair is removed abruptly; faint rising tails do not suppress a badge mote.
        for(int i=0;i<budget(tier);i++){
            float p=phase(now,seed,i,tier),weight=fade(p);
            if(weight<=0f)continue;
            float dx=x-laneX(seed,i,width,tier),dy=y-laneY(p,height);
            float reach=radius+risingRadius,clear=reach+1.5f;
            float separation=1f-smooth((dx*dx+dy*dy-reach*reach)/(clear*clear-reach*reach));
            result=Math.min(result,1f-smooth(weight/.20f)*separation);
            if(result<=0f)return 0f;
        }
        return result;
    }
}
