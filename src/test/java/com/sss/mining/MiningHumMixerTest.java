package com.sss.mining;

import java.util.HashSet;

public final class MiningHumMixerTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static void same(double a,double b,String m){check(Math.abs(a-b)<1e-6,m+" "+a+" != "+b);}
    private static void many(MiningHumMixer m,int count){
        m.begin(0,0,0);
        for(int i=0;i<count;i++){
            // 10000 distinct logical candidates in a deterministic sphere; all 8 octants exercised.
            double angle=i*.61803398875*2*Math.PI;
            double radius=1+(i%97)*.12;
            double x=Math.sin(angle)*radius,z=Math.cos(angle)*radius,y=((i/7)%2==0?1:-1)*.5;
            m.offer(100+i,x,y,z,1+i%6);
        }
        m.finish();
    }
    private static final class Fake {
        boolean live=true;
        double x,y,z;float gain;
    }
    private static final class Engine implements MiningHumMixer.Voices.Backend<Fake> {
        int start,stop,live,peak;boolean reject;
        final java.util.List<Fake> handles=new java.util.ArrayList<>();
        @Override public Fake start(double x,double y,double z,float v){
            start++;
            var f=new Fake();f.x=x;f.y=y;f.z=z;f.gain=v;
            if(reject){f.live=false;return f;}
            handles.add(f);peak=Math.max(peak,++live);return f;
        }
        @Override public boolean active(Fake f){return f.live;}
        @Override public void update(Fake f,double x,double y,double z,float v){
            check(f.live,"dead voice updated");f.x=x;f.y=y;f.z=z;f.gain=v;
        }
        @Override public void stop(Fake f){stop++;if(f.live){f.live=false;live--;}}
        void simulateReload(){for(Fake f:handles)f.live=false;live=0;}
    }
    public static void main(String[] args){
        var m=new MiningHumMixer();
        m.begin(10,20,30);
        m.offer(9,10.5,20.5,30.5,4);
        m.offer(11,26,20,30,6); // exactly 16 blocks: native radius test excludes it
        m.offer(12,10,20,30,0);
        m.finish();
        check(m.size()==1&&m.offered()==1&&m.type(0)==MiningHumMixer.INDIVIDUAL&&m.key(0)==9,"single rig identity");
        same(m.gain(0),.4,"single rig exact gain");same(m.x(0),10.5,"single rig position");
        m.begin(0,0,0);for(int i=0;i<12;i++)m.offer(i,i*.5,0,0,6);m.finish();
        check(m.size()==12,"12 exact individual sources");
        for(int i=0;i<12;i++)check(m.type(i)==MiningHumMixer.INDIVIDUAL&&m.key(i)==i,"exact small crowd");

        // Four nearest kept exactly. All others within cap, valid gain, unique spatial identity.
        for(int n:new int[]{100,1000,10000}){
            many(m,n);check(m.offered()==n&&m.size()<=12&&m.size()>4,"large bounded sample");
            var ids=new HashSet<String>();
            for(int i=0;i<m.size();i++){
                check(ids.add(m.type(i)+":"+m.key(i)),"duplicate target");
                check(m.gain(i)>0&&m.gain(i)<=.600001f,"volume bound");
                double x=m.x(i),y=m.y(i),z=m.z(i);
                check(x*x+y*y+z*z<256,"centroid bounded by native radius");
                if(i<4)check(m.type(i)==MiningHumMixer.INDIVIDUAL&&m.key(i)>=100,"closest source exact");
                else {
                    check(m.type(i)==MiningHumMixer.GROUP,"group target expected");
                    int sector=(x>=0?1:0)|(y>=0?2:0)|(z>=0?4:0);
                    check(sector==m.key(i),"group maintains octant direction");
                }
            }
        }
        // Direct/group test with one isolated nearest and identical far sources: no double counting.
        m.reset();m.begin(0,0,0);
        for(int i=0;i<4;i++)m.offer(i,1+i*.01,0,0,1);
        for(int i=0;i<20;i++)m.offer(100+i,10,0,0,1);
        m.finish();
        check(m.size()==5,"4 closest plus one grouped octant");
        for(int i=0;i<4;i++){check(m.key(i)==i,"correct closest order");same(m.gain(i),.1,"closest volume");}
        check(m.type(4)==MiningHumMixer.GROUP,"remaining sources grouped");
        same(m.x(4),10,"centroid excludes nearest");same(m.gain(4),Math.sqrt(20)*.1,"RMS group");
        for(int t=0;t<5;t++){m.begin(0,0,0);for(int i=0;i<10;i++)m.offer(i,i+.1,0,0,1);m.finish();check(m.size()<10,"threshold hysteresis");}
        m.begin(0,0,0);for(int i=0;i<10;i++)m.offer(i,i+.1,0,0,1);m.finish();check(m.size()==10,"small crowd exact after debounce");

        var e=new Engine();var pool=new MiningHumMixer.Voices<Fake>(e);
        many(m,1000);
        for(int i=0;i<8;i++){int old=e.start;pool.reconcile(m);check(e.start-old<=2,"bounded channel acquisitions");}
        check(pool.activeCount()==m.size()&&e.peak<=12,"bounded active channel pool");
        int prev=e.start;
        for(int i=0;i<200;i++){many(m,1000);pool.reconcile(m);}
        check(e.start==prev,"stable spatial keys avoid restarting voices");
        // Mute/logout or replacement of client level clears every live channel.
        pool.clear();check(pool.size()==0&&e.live==0,"all voices cleared");
        e.reject=true;prev=e.start;
        for(int i=0;i<100;i++){many(m,10000);pool.reconcile(m);check(pool.size()==0,"failed handle not retained");}
        check(e.start-prev==5,"retry cooldown 20 ticks");
        e.reject=false;
        for(int i=0;i<25;i++){many(m,1000);pool.reconcile(m);}
        check(pool.activeCount()==m.size(),"recovered after handle rejection");
        e.simulateReload();
        for(int i=0;i<10;i++){many(m,1000);pool.reconcile(m);}
        check(pool.activeCount()==m.size(),"engine reload recovery");
        m.begin(0,0,0);m.offer(77,2,3,4,5);m.finish();pool.reconcile(m);
        check(pool.size()==1&&e.live==1,"return to a single native voice without stale groups");
        var one=e.handles.get(e.handles.size()-1);
        same(one.gain,.5,"single voice restored");same(one.x,2,"single position restored");
        m.begin(0,0,0);m.finish();pool.reconcile(m);check(pool.size()==0&&e.live==0,"no rigs -> no retained sound objects");
        System.out.println("MiningHumMixer: exact single/small crowd, 100/1000/10000 inputs, spatial RMS groups, <=12 live voices, <=2 starts/tick, failure retry, reload and complete cleanup passed.");
    }
}
