package com.sss.cryptoeconomy.realty;

import java.lang.management.ManagementFactory;
import java.util.Arrays;

/** Actual pure animation/geometry checks and bounded five-card CPU microbenchmark (no GPU/client). */
public final class RealtySpeedPreviewTest {
    private static int checks;
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    private static final int[] RATES={4,10,50,200,0};
    private static final class Sink implements RealtySpeedPreview.FaceSink {
        long checksum;
        int faces;
        boolean bounded=true;
        @Override public void face(RealtySpeedPreview.Face f,float drop){
            faces++;
            // Same projection arithmetic/vertex emission work as renderer but without GL.
            float sx=3.0f,ox=50,oy=35-drop*sx;
            float a=ox+f.ax()*sx,b=oy+f.ay()*sx,c=ox+f.bx()*sx,d=oy+f.by()*sx;
            float e=ox+f.cx()*sx,g=oy+f.cy()*sx,h=ox+f.dx()*sx,i=oy+f.dy()*sx;
            checksum+=Float.floatToIntBits(a+b+c+d+e+g+h+i)+f.shade();
            if(Math.abs(f.ax())>9||Math.abs(f.bx())>9||Math.abs(f.cx())>9||Math.abs(f.dx())>9||
               f.ay()-drop<-11.01f||f.by()-drop<-11.01f||f.cy()-drop<-11.01f||f.dy()-drop<-11.01f||
               f.ay()>9.2f||f.by()>9.2f||f.cy()>9.2f||f.dy()>9.2f)bounded=false;
        }
    }
    public static void main(String[] args){
        check(RealtySpeedPreview.themeSpritePath("BLUE").equals("minecraft:block/blue_terracotta"),"blue theme uses vanilla blue terracotta");
        check(RealtySpeedPreview.themeSpritePath("GRAY").equals("minecraft:block/gray_terracotta"),"gray theme uses vanilla gray terracotta");
        check(RealtySpeedPreview.themeSpritePath("PURPLE").equals("minecraft:block/purple_terracotta"),"purple theme uses vanilla purple terracotta");
        check(RealtySpeedPreview.themeSpritePath("GREEN").equals("minecraft:block/green_terracotta"),"green theme uses vanilla green terracotta");
        for(int atlasSize:new int[]{256,1024,2048,8192}){
            float min=16f/atlasSize,max=32f/atlasSize;
            float low=RealtySpeedPreview.insetUv(min,max),high=RealtySpeedPreview.insetUv(max,min);
            check(Math.abs((low-min)*atlasSize-2)<.0001f,"UV inset leaves two native texels on low boundary");
            check(Math.abs((max-high)*atlasSize-2)<.0001f&&low<high,"UV inset leaves two native texels on high boundary without flipping");
        }
        check(RealtySpeedPreview.COUNT==512,"8³ exact logical cube");
        check(RealtySpeedPreview.stageFaces(0)==0&&RealtySpeedPreview.stageFaces(512)==192,"no interior faces drawn; 3 × 64 full exposed faces");
        int maxStage=0;
        for(int n=0;n<=512;n++)maxStage=Math.max(maxStage,RealtySpeedPreview.stageFaces(n));
        check(maxStage<=256,"bounded exposed geometry");
        var sink=new Sink();
        for(RealtySpeed speed:RealtySpeed.values()){
            int rate=speed.blocksPerSecond();
            if(rate==0){check(RealtySpeedPreview.placed(rate,0)==512&&RealtySpeedPreview.flying(rate,0)==0,"instant full at first frame");continue;}
            long duration=RealtySpeedPreview.buildNanos(rate);
            check(duration==(512L*RealtySpeedPreview.SECOND+rate-1)/rate,"true rate duration");
            for(int n=1;n<=512;n++){
                long time=(n*RealtySpeedPreview.SECOND+rate-1)/rate;
                check(RealtySpeedPreview.placed(rate,time)==n&&RealtySpeedPreview.placed(rate,time-1)==n-1,"exact nth block arrival, no acceleration");
                for(long tick:new long[]{time-1,time}){
                    int count=RealtySpeedPreview.flying(rate,tick);
                    check(count<=RealtySpeedPreview.MAX_FALLING,"bounded simultaneous drops");
                    int faces=RealtySpeedPreview.visit(rate,tick,sink);
                    check(faces==1+RealtySpeedPreview.stageFaces(RealtySpeedPreview.placed(rate,tick))+3*count,"floor/exposed/flying only");
                }
            }
            check(RealtySpeedPreview.placed(rate,duration+RealtySpeedPreview.HOLD-1)==512,"complete cube holds two seconds");
            check(RealtySpeedPreview.placed(rate,duration+RealtySpeedPreview.HOLD)==0,"loop restarts after hold");
        }
        check(sink.bounded,"all landing and falling coordinates fit fixed projected envelope");
        final int samples=12_000;
        for(int frame=0;frame<3000;frame++)frame(sink,frame);
        long[] times=new long[samples];
        var mx=ManagementFactory.getThreadMXBean();
        com.sun.management.ThreadMXBean memory=mx instanceof com.sun.management.ThreadMXBean m&&m.isThreadAllocatedMemorySupported()?m:null;
        if(memory!=null&&!memory.isThreadAllocatedMemoryEnabled())memory.setThreadAllocatedMemoryEnabled(true);
        long thread=Thread.currentThread().getId();
        long before=memory==null?-1:memory.getThreadAllocatedBytes(thread),sum=0;int maxFaces=0;
        for(int i=0;i<samples;i++){
            long t=System.nanoTime();int faces=frame(sink,i);long elapsed=System.nanoTime()-t;
            times[i]=elapsed;sum+=elapsed;if(faces>maxFaces)maxFaces=faces;
        }
        long allocated=memory==null?-1:memory.getThreadAllocatedBytes(thread)-before;
        Arrays.sort(times);
        System.out.printf(java.util.Locale.ROOT,"Preview PASS: %d cadence/face checks; max exposed/card=%d; cache %d int references (%d bytes); 5-card frames=%d mean=%.3f ms p95=%.3f ms max faces/frame=%d (%d vertices), allocation/frame=%.2f B; checksum=%d%n",checks,maxStage,RealtySpeedPreview.cachedFaceReferences(),RealtySpeedPreview.cachedFaceReferences()*4,samples,sum/(double)samples/1e6,times[(int)(samples*.95)]/1e6,maxFaces,maxFaces*6,allocated<0?-1:allocated/(double)samples,sink.checksum);
    }
    private static int frame(Sink sink,int frame){
        int faces=0;long time=frame*16_666_667L;
        for(int rate:RATES)faces+=RealtySpeedPreview.visit(rate,time,sink);
        // Bounded hover interpolation on one focused card; actual GL border is two outlines.
        sink.checksum+=(int)((frame%60)/60f*52)+(int)((frame%60)/60f*20);
        return faces;
    }
}
