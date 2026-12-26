package com.sss.cryptoeconomy;

/** Plain-Java regression for the live renderer's deterministic paths and fades. */
public final class AchievementCardMotionTest {
    private static int checks;
    private static void check(boolean yes) {
        if (!yes) throw new AssertionError("case " + checks);
        checks++;
    }

    public static void main(String[] args) throws Exception {
        check(AchievementCardMotion.click(-1) == 0 && AchievementCardMotion.click(Long.MAX_VALUE) == 0);
        float prev = 0;
        for (int age = 0; age <= 500; age++) {
            float c = AchievementCardMotion.click(age);
            check(c >= 0 && c <= 1);
            check(age <= 160 ? c >= prev : c <= prev);
            check(Math.abs(c - prev) < .01f);
            prev = c;
        }
        check(prev == 0 && AchievementCardMotion.click(160) == 1);
        check(AchievementCardMotion.fade(0) == 0 && AchievementCardMotion.fade(1) == 0);
        check(AchievementCardMotion.budget(-1) == 3 && AchievementCardMotion.budget(25) == 21);
        int[] expected={3,4,5,12,21};
        for(int tier=0;tier<expected.length;tier++){
            check(AchievementCardMotion.budget(tier)==expected[tier]);
            check(AchievementCardMotion.badgeBudget(tier)==(tier==4?18:0));
        }
        check(AchievementCardMotion.badgeBudget(-1)==0&&AchievementCardMotion.badgeBudget(25)==0);
        check(AchievementCardMotion.unit(Float.NaN) == 0);
        int[] seeds = {0, 1, 21, 264, -9, Integer.MIN_VALUE, Integer.MAX_VALUE};
        for (int seed : seeds) for (int lane = 0; lane < 21; lane++) {
            float x = AchievementCardMotion.laneX(seed, lane, 51);
            check(x - AchievementCardMotion.MAX_RADIUS > 0 && x + AchievementCardMotion.MAX_RADIUS < 51);
            float lastY = 0, lastPhase = 0, lastFade = 0;
            for (int ms = 0; ms <= 2500; ms++) {
                float p = AchievementCardMotion.phase(ms, seed, lane);
                float y = AchievementCardMotion.laneY(p, 43), f = AchievementCardMotion.fade(p);
                check(p >= 0 && p < 1 && p == AchievementCardMotion.phase(ms - 2500, seed, lane));
                check(y >= AchievementCardMotion.INSET && y <= 43 - AchievementCardMotion.INSET);
                check(f >= 0 && f <= 1);
                if (ms > 0) {
                    if (p >= lastPhase) check(y <= lastY);
                    else check(f < .0001f && lastFade < .0001f);
                    check(Math.abs(f - lastFade) < .003f);
                }
                check(AchievementCardMotion.energy(p,1,1,0,4) == 0);
                check(AchievementCardMotion.energy(p,1,1,1,4) >= 0
                        && AchievementCardMotion.energy(p,1,1,1,4) <= 210);
                lastPhase = p;
                lastY = y;
                lastFade = f;
            }
        }
        int[][] dimensions={{13,13},{28,56},{51,43},{50,140},{91,147},{108,168},{136,116}};
        for(int[] dim:dimensions)for(int tier:new int[]{3,4}){
            int w=dim[0],h=dim[1],n=AchievementCardMotion.budget(tier);
            float min=AchievementCardMotion.minimumSeparation(w,h,tier);
            float radius=AchievementCardMotion.risingRadius(w,h,tier);
            if(w>=50&&h>=140)check(radius==AchievementCardMotion.MAX_RADIUS);
            check(radius*2<min);
            for(int seed:seeds)for(int ms=0;ms<2500;ms+=37)
                for(int i=0;i<n;i++){
                    float a=AchievementCardMotion.phase(ms,seed,i,tier);
                    check(a==AchievementCardMotion.phase(ms-2500,seed,i,tier));
                    float x=AchievementCardMotion.laneX(seed,i,w,tier),y=AchievementCardMotion.laneY(a,h);
                    check(AchievementCardMotion.cardMargin(x,y,w,h)>radius);
                    for(int j=i+1;j<n;j++){
                        float b=AchievementCardMotion.phase(ms,seed,j,tier);
                        float dx=x-AchievementCardMotion.laneX(seed,j,w,tier);
                        float dy=y-AchievementCardMotion.laneY(b,h);
                        check(Math.hypot(dx,dy)+.0001>=min);
                    }
                }
        }
        // Verify the exact measured visible boundary of all six stock badge PNGs, not the transparent canvas.
        String[] names={"wallet","realty","shop","mining_payouts","exchange","gambling"};
        for(int category=0;category<names.length;category++){
            java.awt.image.BufferedImage image;
            try(var stream=AchievementCardMotionTest.class.getResourceAsStream(
                    "/assets/crypto_economy/textures/gui/achievement_icons/"+names[category]+".png")){
                check(stream!=null);image=javax.imageio.ImageIO.read(stream);
            }
            int l=256,t=256,r=-1,b=-1;
            for(int y=0;y<256;y++)for(int x=0;x<256;x++)if(image.getRGB(x,y)>>>24>=128){
                l=Math.min(l,x);r=Math.max(r,x);t=Math.min(t,y);b=Math.max(b,y);
            }
            int flatStart=l;while(image.getRGB(flatStart,t)>>>24<128)flatStart++;
            var badge=AchievementCardMotion.badge(category);
            check(badge.left()==l+.5f&&badge.top()==t+.5f&&badge.right()==r+.5f&&badge.bottom()==b+.5f);
            check(badge.radius()==flatStart-l);
            for(int seed:new int[]{0,11,category*7+16,-9}){
                int directions=0;
                for(int lane=0;lane<18;lane++){
                    long origin=AchievementCardMotion.badgePoint(category,0,0,256,seed,lane,0);
                    long end=AchievementCardMotion.badgePoint(category,0,0,256,seed,lane,1);
                    float ox=AchievementCardMotion.pointX(origin),oy=AchievementCardMotion.pointY(origin);
                    float dx=AchievementCardMotion.pointX(end)-ox,dy=AchievementCardMotion.pointY(end)-oy;
                    float dist=(float)Math.hypot(dx,dy);
                    check(Math.abs(dist-AchievementCardMotion.badgeTravel(256,lane))<.001f);
                    float nx=dx/dist,ny=dy/dist;
                    if(ny<-.3f)directions|=1;
                    if(nx>.3f)directions|=2;
                    if(ny>.3f)directions|=4;
                    if(nx<-.3f)directions|=8;
                    // Sample inwards/outwards from the actual graphical edge. Small anti-aliased
                    // differences at a rounded corner are allowed; the origin remains on the badge.
                    int insideX=Math.max(0,Math.min(255,Math.round(ox-nx*6))),insideY=Math.max(0,Math.min(255,Math.round(oy-ny*6)));
                    int outsideX=Math.max(0,Math.min(255,Math.round(ox+nx*6))),outsideY=Math.max(0,Math.min(255,Math.round(oy+ny*6)));
                    check(image.getRGB(insideX,insideY)>>>24>=128);
                    check(image.getRGB(outsideX,outsideY)>>>24<128);
                    for(int time=0;time<=100;time++){
                        float phase=time/100f;
                        long point=AchievementCardMotion.badgePoint(category,17,13,57,seed,lane,phase);
                        long start=AchievementCardMotion.badgePoint(category,17,13,57,seed,lane,0);
                        float x=AchievementCardMotion.pointX(point),y=AchievementCardMotion.pointY(point);
                        float fx=x-AchievementCardMotion.pointX(start),fy=y-AchievementCardMotion.pointY(start);
                        check(Math.abs(fx*nx+fy*ny-AchievementCardMotion.badgeTravel(57,lane)*phase)<.0001);
                        check(Math.abs(fx*ny-fy*nx)<.0001);
                        float radius=AchievementCardMotion.badgeMoteRadius(57,lane);
                        float clip=AchievementCardMotion.clipFade(x,y,91,147,radius);
                        check(clip>=0&&clip<=1&&(clip==0||AchievementCardMotion.cardMargin(x,y,91,147)>radius));
                        for(int other=lane+1;other<18;other++){
                            long op=AchievementCardMotion.badgePoint(category,17,13,57,seed,other,phase);
                            float min=radius+AchievementCardMotion.badgeMoteRadius(57,other);
                            check(Math.hypot(x-AchievementCardMotion.pointX(op),y-AchievementCardMotion.pointY(op))>min);
                        }
                    }
                }
                check(directions==15);
                for(int time=0;time<AchievementCardMotion.BADGE_PERIOD_MS;time+=79)
                    for(int i=0;i<18;i++){
                        float phase=AchievementCardMotion.badgePhase(time,seed,i);
                        check(phase==AchievementCardMotion.badgePhase(time-AchievementCardMotion.BADGE_PERIOD_MS,seed,i));
                        long point=AchievementCardMotion.badgePoint(category,17,13,57,seed,i,phase);
                        float x=AchievementCardMotion.pointX(point),y=AchievementCardMotion.pointY(point);
                        float radius=AchievementCardMotion.badgeMoteRadius(57,i);
                        float rising=AchievementCardMotion.risingRadius(91,147,4);
                        float overlap=AchievementCardMotion.overlapFade(x,y,radius,91,147,seed,time,4,rising);
                        check(overlap>=0&&overlap<=1);
                        for(int j=0;j<21;j++){
                            float p2=AchievementCardMotion.phase(time,seed,j,4);
                            if(AchievementCardMotion.fade(p2)<.20f)continue;
                            float dx=x-AchievementCardMotion.laneX(seed,j,91,4);
                            float dy=y-AchievementCardMotion.laneY(p2,147);
                            if(Math.hypot(dx,dy)<=radius+rising)check(overlap<.00001f);
                        }
                    }
            }
        }
        for(int seed:seeds)for(int lane=0;lane<18;lane++){
            float prevEnergy=-1;
            for(int ms=0;ms<=AchievementCardMotion.BADGE_PERIOD_MS;ms++){
                float phase=AchievementCardMotion.badgePhase(ms,seed,lane);
                check(phase>=0&&phase<1&&phase==AchievementCardMotion.badgePhase(ms-AchievementCardMotion.BADGE_PERIOD_MS,seed,lane));
                float energy=AchievementCardMotion.badgeEnergy(phase,1,1,1);
                check(energy>=0&&energy<=68&&AchievementCardMotion.badgeEnergy(phase,1,1,0)==0);
                if(ms>0)check(Math.abs(energy-prevEnergy)<.15f);
                prevEnergy=energy;
            }
        }
        // The rendered rising layer uses this same analytic virtual clock.
        var clock=new AchievementCardMotion.ParticleClock();
        long start=12345678;
        check(clock.speed(start)==1.0&&clock.time(start)==start);
        clock.press(start);
        check(clock.time(start)==start&&clock.speed(start)==1.0);
        check(Math.abs(clock.speed(start+300)-2.2)<1e-12);
        check(clock.speed(start+2000)==1.0&&clock.speed(start+3000)==1.0);
        check(Math.abs(clock.offset(start+2000)-1200)<1e-9);
        check(clock.time(start+2000)==start+3200&&clock.time(start+3000)==start+4200);
        double previousSpeed=1.0,previousOffset=0.0;
        long last=start;
        for(int age=0;age<=2400;age++){
            long now=start+age,virtual=clock.time(now);
            double speed=clock.speed(now),offset=clock.offset(now);
            check(speed>=1&&speed<=2.2+1e-12);
            check(Math.abs(speed-previousSpeed)<.008);
            check(age==0||virtual-last>=1&&virtual-last<=3);
            // Integral over each millisecond must match the instantaneous eased velocity.
            if(age>0)check(Math.abs(offset-previousOffset-(speed+previousSpeed)/2+1)<.00001);
            previousSpeed=speed;previousOffset=offset;last=virtual;
        }
        // Retrigger without resetting accumulated phase or instantaneous velocity.
        long now=start+2500;
        clock.press(now);
        for(int gap:new int[]{0,17,100,300,450,970,1800,2200,4000}){
            now+=gap;
            long time=clock.time(now);
            double offset=clock.offset(now),speed=clock.speed(now);
            clock.press(now);
            check(clock.time(now)==time&&Math.abs(clock.offset(now)-offset)<1e-8);
            check(Math.abs(clock.speed(now)-speed)<1e-10);
            for(int tier=0;tier<5;tier++)for(int lane=0;lane<AchievementCardMotion.budget(tier);lane++)
                check(AchievementCardMotion.phase(time,11,lane,tier)
                        ==AchievementCardMotion.phase(clock.time(now),11,lane,tier));
            check(clock.time(now+1)-time>=1&&clock.time(now+1)-time<=3);
            check(Math.abs(clock.speed(now+300)-2.2)<1e-10);
            check(clock.speed(now+2000)==1.0&&clock.time(now+2100)-clock.time(now+2000)==100);
        }
        // No dependence on frame rate: skipping queries doesn't change motion.
        var sparse=new AchievementCardMotion.ParticleClock();
        var dense=new AchievementCardMotion.ParticleClock();
        sparse.press(start);dense.press(start);
        for(int i=1;i<=1800;i++)dense.time(start+i);
        check(sparse.time(start+1800)==dense.time(start+1800));
        check(Math.abs(sparse.offset(start+1800)-dense.offset(start+1800))<1e-12);
        System.out.println("Achievement card motion, separated 2x/3x density, six badge emitters and continuous 2s click acceleration: " + checks + " checks passed");
    }
}
