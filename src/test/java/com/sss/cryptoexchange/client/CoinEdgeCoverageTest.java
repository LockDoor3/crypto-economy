package com.sss.cryptoexchange.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import javax.imageio.ImageIO;

public final class CoinEdgeCoverageTest {
    private static void check(boolean ok,String message) { if(!ok) throw new AssertionError(message); }

    public static void main(String[] args) throws Exception {
        Path dir=Path.of("src/main/resources/assets/crypto_exchange/textures/gui/coins");
        int count=0, rendered=0;
        // Golden collected BEFORE simplifying the distance calculation, including fully
        // transparent pixel pigments. Rebaseline only for intentional artwork changes.
        var allPixels=new java.util.zip.CRC32();
        for(float[] pair:new float[][]{{1,0},{-2,0},{0,0},{.5f,-.5f},{3,4}})
            check(CoinEdgeCoverage.axisLength(pair[0],pair[1])==Math.hypot(pair[0],pair[1]),"pose scale unchanged");
        try(var files=Files.list(dir)) {
            for(var path:files.filter(p->p.toString().endsWith(".png")).sorted().toList()) {
                var image=ImageIO.read(path.toFile());
                int n=image.getWidth();
                check(image.getHeight()==n,"square source: "+path);
                int[] in=image.getRGB(0,0,n,n,null,0,n);
                boolean special=path.endsWith("shib.png")||path.endsWith("sui.png");
                var coin=new CoinEdgeCoverage(in,n,special);
                check(coin.isRound()!=special,"keep authored silhouette: "+path);
                boolean[] exterior=exterior(in,n);
                long sourceAlpha=0; for(int p:in) sourceAlpha+=p>>>24;
                for(int physical:new int[]{8,14,28,52,53,64,66,100,136,256,257,384,512,1024}) {
                    int s=CoinEdgeCoverage.backingSide(physical);
                    check(s==Math.min(physical,512),"backing "+physical);
                    int[] out=coin.render(s); int mixed=0, verified=0; long alpha=0;
                    if(physical<=512) for(int pixel:out) {
                        allPixels.update(pixel); allPixels.update(pixel>>>8);
                        allPixels.update(pixel>>>16); allPixels.update(pixel>>>24);
                    }
                    for(int y=0;y<s;y++) for(int x=0;x<s;x++) {
                        int actual=out[y*s+x], a=actual>>>24;
                        if(a>0 && a<255) mixed++;
                        alpha+=a;
                        double sx=(x+.5)*n/s-.5, sy=(y+.5)*n/s-.5;
                        int ix=(int)Math.floor(sx+.5), iy=(int)Math.floor(sy+.5);
                        if(special) {
                            // Include the transparent holes in SUI and the multicolor opaque SHIB face.
                            boolean interior=true;
                            for(int yy=iy-1;yy<=iy+1&&interior;yy++) for(int xx=ix-1;xx<=ix+1;xx++)
                                if(xx<0||yy<0||xx>=n||yy>=n||exterior[yy*n+xx]) {interior=false;break;}
                            if(interior) {check(actual==in[iy*n+ix],"irregular interior changed: "+path+" @"+s); verified++;}
                        } else if(Math.hypot(sx-(n-1)*.5,sy-(n-1)*.5)<n*.34) {
                            int ref=linear(in,n,sx,sy);
                            check(a==255,"filled center: "+path);
                            for(int shift=0;shift<24;shift+=8)
                                check(Math.abs(((ref>>>shift)&255)-((actual>>>shift)&255))<=1,"original sampling: "+path+" @"+s);
                            if(s==n) check(actual==in[iy*n+ix],"native central texels exactly identical: "+path);
                            verified++;
                        }
                    }
                    check(verified>0 && mixed>0,"visible AA, protected interior: "+path+" @"+s);
                    double ratio=alpha/(double)(s*s)/(sourceAlpha/(double)(n*n));
                    check(Math.abs(ratio-1)<(s<16?.19:.06),"silhouette coverage: "+path+" @"+s+" ratio="+ratio);
                    rendered++;
                }
                count++;
            }
        }
        check(allPixels.getValue()==0x2a2c16e2L,"all 273 native-size rasters match before/after optimization");
        check(count==21,"expected all current assets including USDT");
        check(CoinEdgeCoverage.backingSide(.1)==1 && CoinEdgeCoverage.backingSide(0)==0,"subpixel and empty bounds");
        // A pack may carry hidden color just inside a round rim. Old premultiplied
        // filtering contributed no pigment from that empty native texel.
        int[] rimOverride=new int[128*128];
        for(int y=0;y<128;y++) for(int x=0;x<128;x++)
            if(Math.hypot(x-63.5,y-63.5)<61) rimOverride[y*128+x]=0xff778899;
        int nick=63*128+123;
        rimOverride[nick]=0x00bb7711;
        var roundOverride=new CoinEdgeCoverage(rimOverride,128,false);
        check(roundOverride.isRound() && roundOverride.render(128)[nick]==0xff000000,
                "native shortcut must not reveal hidden color near a resource-pack rim");
        int[] hole=new int[32*32];
        for(int y=0;y<32;y++)for(int x=0;x<32;x++) {
            double r=Math.hypot(x-15.5,y-15.5);
            hole[y*32+x]=r<3?0x00336699:r<15?0xff2080ff:0x00ff0000;
        }
        var override=new CoinEdgeCoverage(hole,32,false);
        check(!override.isRound(),"do not invent a filled disk behind a resource-pack cutout");
        int[] shape=override.render(96);
        check(shape[48*96+48]==hole[16*32+16],"original central transparent pixel preserved");
        for(int p:shape) if((p>>>24)>0 && (p>>>24)<255)
            check((p&0xffffff)==0x2080ff,"no color from transparent texels in the outer rim");
        boolean padded=false;
        for(int i=1;i<shape.length;i++) if(i%96!=0 && (shape[i]>>>24)==0 && (shape[i-1]>>>24)>0
                && (shape[i]&0xffffff)==0x2080ff) {padded=true; break;}
        check(padded,"linear magnification never pulls black from just outside the contour");
        System.out.println("Coin perimeter checks passed: "+count+" packaged coins, "+rendered+" renders; native artwork, holes and override silhouettes preserved.");
    }

    private static int linear(int[] src,int n,double x,double y) {
        int l=(int)Math.floor(x), t=(int)Math.floor(y);
        double u=x-l, v=y-t; int color=0;
        for(int shift=0;shift<24;shift+=8) {
            double a=((src[t*n+l]>>>shift)&255)*(1-u)+((src[t*n+l+1]>>>shift)&255)*u;
            double b=((src[(t+1)*n+l]>>>shift)&255)*(1-u)+((src[(t+1)*n+l+1]>>>shift)&255)*u;
            color|=(int)Math.round(a*(1-v)+b*v)<<shift;
        }
        return color;
    }

    private static boolean[] exterior(int[] pixels,int n) {
        var queue=new ArrayDeque<Integer>(); boolean[] seen=new boolean[n*n];
        for(int i=0;i<n;i++) {queue.add(i); queue.add((n-1)*n+i); queue.add(i*n); queue.add(i*n+n-1);}
        while(!queue.isEmpty()) {
            int p=queue.remove();
            if(seen[p]||(pixels[p]>>>24)>=128) continue;
            seen[p]=true;
            if(p%n>0) queue.add(p-1); if(p%n<n-1) queue.add(p+1);
            if(p>=n) queue.add(p-n); if(p+n<n*n) queue.add(p+n);
        }
        return seen;
    }
}
