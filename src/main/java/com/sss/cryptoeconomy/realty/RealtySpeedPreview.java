package com.sss.cryptoeconomy.realty;

/** Pure cached isometric guide animation. No Minecraft state, block entities, packets, or quote
 * work. 512 logical preview-block placements, rate from the actual RealtySpeed enum, local monotonic time. */
final class RealtySpeedPreview {
    static final int SIDE=8,COUNT=SIDE*SIDE*SIDE,MAX_FALLING=40;
    static final long SECOND=1_000_000_000L,FALL=180_000_000L,HOLD=2*SECOND;
    private static final float DROP=3.0f;
    // One static face per visible orientation, shared by every stage and speed card.
    record Face(float ax,float ay,float bx,float by,float cx,float cy,float dx,float dy,int shade,boolean floor){}
    interface FaceSink {void face(Face face,float drop);}
    private static final Face[] FACES=new Face[COUNT*3];
    private static final int[] BUILD_ORDER=new int[COUNT],RANK=new int[COUNT],PAINTER_ORDER=new int[COUNT];
    private static final int[][] STAGES=new int[COUNT+1][];
    private static final Face FLOOR=quad(-.5f,-.5f,-.18f,8.5f,-.5f,-.18f,8.5f,8.5f,-.18f,-.5f,8.5f,-.18f,146,true);
    static {
        int at=0;
        // Each lower layer is completed before the next, diagonally back-to-front.
        for(int y=0;y<SIDE;y++)for(int depth=0;depth<=2*(SIDE-1);depth++)for(int x=0;x<SIDE;x++){
            int z=depth-x;if(z<0||z>=SIDE)continue;int id=id(x,y,z);BUILD_ORDER[at]=id;RANK[id]=at++;
        }
        at=0;
        for(int depth=0;depth<=3*(SIDE-1);depth++)for(int y=0;y<SIDE;y++)for(int x=0;x<SIDE;x++){
            int z=depth-x-y;if(z<0||z>=SIDE)continue;PAINTER_ORDER[at++]=id(x,y,z);
        }
        for(int y=0;y<SIDE;y++)for(int z=0;z<SIDE;z++)for(int x=0;x<SIDE;x++){
            int id=id(x,y,z),k=3*id,variation=(x*13+y*7+z*3)%7;
            FACES[k]=quad(x+1,z,y+1,x+1,z+1,y+1,x+1,z+1,y,x+1,z,y,190-variation,false);
            FACES[k+1]=quad(x,z+1,y+1,x+1,z+1,y+1,x+1,z+1,y,x,z+1,y,155-variation,false);
            FACES[k+2]=quad(x,z,y+1,x+1,z,y+1,x+1,z+1,y+1,x,z+1,y+1,254-variation,false);
        }
        // Compact integer references to immutable faces (no per-frame neighbor scans or new blocks).
        for(int n=0;n<=COUNT;n++){
            int[] tmp=new int[COUNT*3];int count=0;
            for(int id:PAINTER_ORDER){
                if(RANK[id]>=n)continue;
                int x=id%SIDE,z=(id/SIDE)%SIDE,y=id/(SIDE*SIDE),k=id*3;
                if(x==SIDE-1||RANK[id(x+1,y,z)]>=n)tmp[count++]=k;
                if(z==SIDE-1||RANK[id(x,y,z+1)]>=n)tmp[count++]=k+1;
                if(y==SIDE-1||RANK[id(x,y+1,z)]>=n)tmp[count++]=k+2;
            }
            STAGES[n]=java.util.Arrays.copyOf(tmp,count);
        }
    }
    private RealtySpeedPreview(){}
    /** Runtime vanilla block atlas keys. No bundled textures or per-frame ResourceLocations. */
    static String themeSpritePath(String theme){
        return switch(theme){
            case "BLUE" -> "minecraft:block/blue_terracotta";
            case "PURPLE" -> "minecraft:block/purple_terracotta";
            case "GREEN" -> "minecraft:block/green_terracotta";
            default -> "minecraft:block/gray_terracotta";
        };
    }
    /** Keep sampling within the sprite instead of exactly on atlas/mipmap boundaries.
     * 1/8 of an edge is a two-texel guard for the native 16px texture. */
    static float insetUv(float edge,float opposite){return edge+(opposite-edge)*.125f;}

    private static int id(int x,int y,int z){return y*SIDE*SIDE+z*SIDE+x;}
    private static float px(float x,float z){return x-z;}
    private static float py(float x,float z,float y){return (x+z)*.5f-y;}
    private static Face quad(float ax,float az,float ah,float bx,float bz,float bh,float cx,float cz,float ch,
                             float dx,float dz,float dh,int shade,boolean floor){
        return new Face(px(ax,az),py(ax,az,ah),px(bx,bz),py(bx,bz,bh),px(cx,cz),py(cx,cz,ch),px(dx,dz),py(dx,dz,dh),shade,floor);
    }
    static long buildNanos(int rate){return rate<=0?0:(COUNT*SECOND+rate-1)/rate;}
    static long phase(int rate,long elapsed){return rate<=0?0:Math.max(0,elapsed)%(buildNanos(rate)+HOLD);}
    static int placed(int rate,long elapsed){
        if(rate<=0)return COUNT;
        return (int)Math.min(COUNT,phase(rate,elapsed)*rate/SECOND);
    }
    static int stageFaces(int count){return STAGES[Math.max(0,Math.min(COUNT,count))].length;}
    static int cachedFaceReferences(){int n=0;for(int[] stage:STAGES)n+=stage.length;return n;}
    static int flying(int rate,long elapsed){
        if(rate<=0)return 0;
        long time=phase(rate,elapsed);int done=placed(rate,elapsed);
        int upcoming=(int)Math.min(COUNT,((time+FALL)*rate)/SECOND);
        return Math.max(0,Math.min(MAX_FALLING,upcoming-done));
    }
    /** One floor quad and cached visible faces; only bounded moving blocks are emitted separately. */
    static int visit(int rate,long elapsed,FaceSink sink){
        int done=placed(rate,elapsed),flying=flying(rate,elapsed),faces=1;
        long time=phase(rate,elapsed);
        sink.face(FLOOR,0);
        for(int face:STAGES[done]){sink.face(FACES[face],0);faces++;}
        for(int i=done;i<done+flying;i++){
            long arrival=((i+1L)*SECOND+rate-1)/rate;
            float p=Math.max(0,Math.min(1,1f-(arrival-time)/(float)FALL));
            float drop=DROP*(1-p*p);
            int k=BUILD_ORDER[i]*3;
            sink.face(FACES[k],drop);sink.face(FACES[k+1],drop);sink.face(FACES[k+2],drop);faces+=3;
        }
        return faces;
    }
    // Preview rectangle has a fixed normalized world-space envelope, incl. falling block headroom.
    static float scale(int width,int height){return Math.max(0,Math.min((width-2)/18f,(height-2)/21f));}
}
