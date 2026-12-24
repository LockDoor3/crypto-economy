package com.sss.mining;

import java.util.Arrays;

/**
 * Client-only hum sampling policy. Each block is visited once by its normal client ticker.
 * The sampler owns fixed primitive buffers, not references to block entities or chunks.
 */
final class MiningHumMixer {
    static final int MAX_VOICES=12, NEAR_VOICES=4, OCTANTS=8;
    static final double RADIUS=16.0, RADIUS_SQUARED=RADIUS*RADIUS;
    static final float MAX_GAIN=.6f;
    static final byte INDIVIDUAL=0, GROUP=1;
    private static final double EPS=1e-12;

    private final long[] exactKeys=new long[MAX_VOICES], nearKeys=new long[NEAR_VOICES];
    private final double[] exactX=new double[MAX_VOICES],exactY=new double[MAX_VOICES],exactZ=new double[MAX_VOICES];
    private final float[] exactGain=new float[MAX_VOICES];
    private final double[] nearX=new double[NEAR_VOICES],nearY=new double[NEAR_VOICES],nearZ=new double[NEAR_VOICES];
    private final double[] nearDistance=new double[NEAR_VOICES],nearPower=new double[NEAR_VOICES];
    private final float[] nearGain=new float[NEAR_VOICES];
    private final int[] nearOctant=new int[NEAR_VOICES];
    private final double[] sumPower=new double[OCTANTS],sumX=new double[OCTANTS],sumY=new double[OCTANTS],sumZ=new double[OCTANTS];

    private final long[] keys=new long[MAX_VOICES];
    private final byte[] types=new byte[MAX_VOICES];
    private final double[] x=new double[MAX_VOICES],y=new double[MAX_VOICES],z=new double[MAX_VOICES];
    private final float[] gain=new float[MAX_VOICES];
    private double px,py,pz;
    private int count,nearCount,size,quietTicks;
    private boolean grouped;

    void begin(double px,double py,double pz){
        this.px=px;this.py=py;this.pz=pz;
        count=nearCount=size=0;
        Arrays.fill(sumPower,0);Arrays.fill(sumX,0);Arrays.fill(sumY,0);Arrays.fill(sumZ,0);
    }
    void reset(){grouped=false;quietTicks=0;begin(0,0,0);}

    // Each established position can be offered at most once per normal client tick.
    void offer(long key,double cx,double cy,double cz,int volume){
        if(volume<=0)return;
        double dx=cx-px,dy=cy-py,dz=cz-pz;
        double d2=dx*dx+dy*dy+dz*dz;
        if(!Double.isFinite(d2)||d2>=RADIUS_SQUARED)return;
        // Exact single machine volume and position remain unchanged.
        float v=Math.min(6,volume)*.1f;
        if(count<MAX_VOICES){
            exactKeys[count]=key;exactX[count]=cx;exactY[count]=cy;exactZ[count]=cz;exactGain[count]=v;
        }
        count++;

        // Preserve horizontal and vertical direction in eight disjoint spatial groups.
        int octant=(dx>=0?1:0)|(dy>=0?2:0)|(dz>=0?4:0);
        double attenuation=1.0-Math.sqrt(d2)/RADIUS;
        double power=v*v*attenuation*attenuation;
        sumPower[octant]+=power;sumX[octant]+=power*cx;sumY[octant]+=power*cy;sumZ[octant]+=power*cz;

        // Fixed four closest sources, ordered deterministically even on exact distance ties.
        int i=0;
        while(i<nearCount&&(nearDistance[i]<d2||(nearDistance[i]==d2&&Long.compareUnsigned(nearKeys[i],key)<=0)))i++;
        if(i>=NEAR_VOICES)return;
        int end=Math.min(nearCount,NEAR_VOICES-1);
        for(int j=end;j>i;j--){
            nearKeys[j]=nearKeys[j-1];nearX[j]=nearX[j-1];nearY[j]=nearY[j-1];nearZ[j]=nearZ[j-1];
            nearDistance[j]=nearDistance[j-1];nearPower[j]=nearPower[j-1];
            nearGain[j]=nearGain[j-1];nearOctant[j]=nearOctant[j-1];
        }
        nearKeys[i]=key;nearX[i]=cx;nearY[i]=cy;nearZ[i]=cz;nearDistance[i]=d2;
        nearPower[i]=power;nearGain[i]=v;nearOctant[i]=octant;
        nearCount=Math.min(NEAR_VOICES,nearCount+1);
    }

    void finish(){
        size=0;
        if(count>MAX_VOICES){grouped=true;quietTicks=0;}
        else if(count<=NEAR_VOICES){grouped=false;quietTicks=0;}
        // Debounce exact/grouped transitions when repeatedly crossing the range threshold.
        else if(grouped&&++quietTicks>=6){grouped=false;quietTicks=0;}
        if(!grouped){
            for(int i=0;i<Math.min(count,MAX_VOICES);i++)
                add(INDIVIDUAL,exactKeys[i],exactX[i],exactY[i],exactZ[i],exactGain[i]);
            return;
        }

        // Closest four remain individual and are removed from the aggregates (no double counting).
        for(int i=0;i<nearCount;i++){
            add(INDIVIDUAL,nearKeys[i],nearX[i],nearY[i],nearZ[i],nearGain[i]);
            int o=nearOctant[i];double p=nearPower[i];
            sumPower[o]-=p;sumX[o]-=p*nearX[i];sumY[o]-=p*nearY[i];sumZ[o]-=p*nearZ[i];
        }
        for(int o=0;o<OCTANTS;o++){
            double p=sumPower[o];
            if(p<=EPS)continue;
            double cx=sumX[o]/p,cy=sumY[o]/p,cz=sumZ[o]/p;
            double dx=cx-px,dy=cy-py,dz=cz-pz;
            // Weighted centroid stays within the listener's sphere; guard rounding at its edge.
            double dist=Math.sqrt(dx*dx+dy*dy+dz*dz);
            if(!Double.isFinite(dist)||dist>=RADIUS)continue;
            double attenuation=Math.max(EPS,1.0-dist/RADIUS);
            // RMS-like mix with a conservative per-voice ceiling identical to a full native rig.
            float combined=(float)Math.min(MAX_GAIN,Math.sqrt(p)/attenuation);
            add(GROUP,o,cx,cy,cz,combined);
        }
    }

    private void add(byte t,long key,double x,double y,double z,float v){
        int i=size++;
        types[i]=t;keys[i]=key;this.x[i]=x;this.y[i]=y;this.z[i]=z;gain[i]=v;
    }
    int size(){return size;}
    int offered(){return count;}
    byte type(int i){return types[i];}
    long key(int i){return keys[i];}
    double x(int i){return x[i];}
    double y(int i){return y[i];}
    double z(int i){return z[i];}
    float gain(int i){return gain[i];}

    /**
     * Fixed playback slots. Stale/failed engine handles do not remain in the pool and do not
     * cause per-rig retries. The backend owns only a sound instance, never a Rig.
     */
    static final class Voices<V> {
        static final int STARTS_PER_TICK=2, RETRY_TICKS=20, FADE_TICKS=4;
        interface Backend<V> {
            V start(double x,double y,double z,float volume);
            boolean active(V voice);
            void update(V voice,double x,double y,double z,float volume);
            void stop(V voice);
        }
        private final Backend<V> backend;
        private final Object[] voices=new Object[MAX_VOICES];
        private final byte[] types=new byte[MAX_VOICES];
        private final long[] keys=new long[MAX_VOICES];
        private final double[] x=new double[MAX_VOICES],y=new double[MAX_VOICES],z=new double[MAX_VOICES];
        private final float[] gain=new float[MAX_VOICES];
        private final int[] fading=new int[MAX_VOICES];
        private final boolean[] matched=new boolean[MAX_VOICES];
        private long tick,retryAfter;
        Voices(Backend<V> backend){this.backend=backend;}
        @SuppressWarnings("unchecked") private V at(int i){return (V)voices[i];}

        int size(){int n=0;for(Object voice:voices)if(voice!=null)n++;return n;}
        int activeCount(){int n=0;for(int i=0;i<MAX_VOICES;i++)if(at(i)!=null&&backend.active(at(i)))n++;return n;}
        void clear(){
            for(int i=0;i<MAX_VOICES;i++)drop(i);
            tick=retryAfter=0;
        }
        private void drop(int i){
            V old=at(i);
            if(old!=null)backend.stop(old);
            voices[i]=null;fading[i]=0;gain[i]=0;
        }

        void reconcile(MiningHumMixer mix){
            tick++;
            Arrays.fill(matched,false);
            for(int i=0;i<MAX_VOICES;i++){
                V voice=at(i);
                if(voice==null)continue;
                // Sound engine reload, device loss, or an externally stopped voice.
                if(!backend.active(voice)){drop(i);continue;}
                int target=-1;
                for(int j=0;j<mix.size();j++)
                    if(!matched[j]&&types[i]==mix.type(j)&&keys[i]==mix.key(j)){target=j;break;}
                if(target<0){
                    // Individual/last sound stops exactly as before. Only disappearing aggregates fade.
                    if(types[i]==GROUP&&mix.size()>NEAR_VOICES&&++fading[i]<=FADE_TICKS){
                        gain[i]*=.5f;backend.update(voice,x[i],y[i],z[i],gain[i]);continue;
                    }
                    drop(i);continue;
                }
                matched[target]=true;fading[i]=0;
                if(types[i]==INDIVIDUAL){
                    x[i]=mix.x(target);y[i]=mix.y(target);z[i]=mix.z(target);gain[i]=mix.gain(target);
                }else{
                    // Smooth moving centroids/volume without restarting an existing channel.
                    x[i]+=(mix.x(target)-x[i])*.35;y[i]+=(mix.y(target)-y[i])*.35;z[i]+=(mix.z(target)-z[i])*.35;
                    gain[i]+=(mix.gain(target)-gain[i])*.35f;
                }
                backend.update(voice,x[i],y[i],z[i],gain[i]);
            }

            // Channel acquisition waits in the native engine, so spread new starts across ticks.
            if(tick<retryAfter)return;
            int attempts=0;
            for(int j=0;j<mix.size()&&attempts<STARTS_PER_TICK;j++){
                if(matched[j])continue;
                int empty=0;while(empty<MAX_VOICES&&voices[empty]!=null)empty++;
                if(empty==MAX_VOICES)break;
                byte type=mix.type(j);
                // New group voices gently ramp up; direct voices preserve native gain immediately.
                float initial=type==GROUP?mix.gain(j)*.35f:mix.gain(j);
                V voice=backend.start(mix.x(j),mix.y(j),mix.z(j),initial);
                attempts++;
                if(voice==null||!backend.active(voice)){
                    if(voice!=null)backend.stop(voice);
                    retryAfter=tick+RETRY_TICKS;
                    break;
                }
                voices[empty]=voice;types[empty]=type;keys[empty]=mix.key(j);
                x[empty]=mix.x(j);y[empty]=mix.y(j);z[empty]=mix.z(j);gain[empty]=initial;
                fading[empty]=0;
            }
        }
    }
}
