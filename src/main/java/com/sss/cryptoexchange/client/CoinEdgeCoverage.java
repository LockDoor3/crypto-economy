package com.sss.cryptoexchange.client;

import java.util.Arrays;

/** Perimeter coverage only. Colors use the source's channel order (NativeImage is ABGR). */
final class CoinEdgeCoverage {
    static final int MAX_SIDE = 512;
    private static final int RGB = 0x00ffffff;
    private final int n;
    private final int[] pixels;
    private final double radius;
    private final boolean[] exteriorBand;

    CoinEdgeCoverage(int[] pixels, int n, boolean shaped) {
        this.n = n;
        this.pixels = pixels;
        this.radius = shaped ? -1 : roundRadius();
        this.exteriorBand = radius < 0 ? exteriorBand() : null;
    }

    // Above this backing resolution the GPU interpolates the generated contour; never revert to raw art.
    static int backingSide(double physical) {
        return !Double.isFinite(physical) || physical <= 0 ? 0
                : Math.max(1, (int)Math.round(Math.min(MAX_SIDE, physical)));
    }

    // Normal GUI poses translate and scale without rotating; avoid two hypot calls per icon.
    static double axisLength(float x, float y) { return y == 0 ? Math.abs((double)x) : Math.hypot(x,y); }

    boolean isRound() { return radius >= 0; }

    private double roundRadius() {
        int solid = 0;
        for (int p : pixels) if ((p >>> 24) >= 128) solid++;
        double r = Math.sqrt(solid / Math.PI), c = (n-1)*.5;
        if (r < n*.43 || r > n*.51) return -1;
        for (int y=0;y<n;y++) for (int x=0;x<n;x++) {
            double dist = Math.hypot(x-c,y-c), err = dist-r;
            int a = pixels[y*n+x] >>> 24;
            // Do not fill holes, invent a disk behind a logo, or crop an override's silhouette.
            if (err < -2 && a != 255 || Math.abs(err)>Math.max(1,n*.018) && (dist<r)!=(a>=128)) return -1;
        }
        return r;
    }

    private boolean[] exteriorBand() {
        boolean[] outside = new boolean[n*n];
        int[] queue = new int[n*n]; int end=0;
        for(int i=0;i<n;i++) {
            end=enqueue(i,queue,end,outside); end=enqueue((n-1)*n+i,queue,end,outside);
            end=enqueue(i*n,queue,end,outside); end=enqueue(i*n+n-1,queue,end,outside);
        }
        for(int k=0;k<end;k++) {
            int p=queue[k], x=p%n;
            if(x>0) end=enqueue(p-1,queue,end,outside);
            if(x+1<n) end=enqueue(p+1,queue,end,outside);
            if(p>=n) end=enqueue(p-n,queue,end,outside);
            if(p+n<n*n) end=enqueue(p+n,queue,end,outside);
        }
        boolean[] band = Arrays.copyOf(outside,outside.length);
        for(int i=0;i<end;i++) {
            int p=queue[i], x=p%n,y=p/n;
            for(int yy=Math.max(0,y-1);yy<=Math.min(n-1,y+1);yy++)
                for(int xx=Math.max(0,x-1);xx<=Math.min(n-1,x+1);xx++) band[yy*n+xx]=true;
        }
        return band;
    }

    private int enqueue(int p,int[] queue,int end,boolean[] outside) {
        if(!outside[p] && (pixels[p]>>>24)<128) { outside[p]=true; queue[end++]=p; }
        return end;
    }

    int[] render(int side) {
        if(side<=0 || side>MAX_SIDE) throw new IllegalArgumentException("Invalid coin backing size");
        int[] out = new int[side*side];
        double step=n/(double)side, c=(n-1)*.5;
        // Most pixels are clearly inside or outside. Evaluate the original precise
        // distance only in the narrow transition/rim; no edge or pigment change.
        double rim=Math.max(0,radius-Math.max(1.25,step*.8));
        double inner=Math.max(0,Math.min(rim,radius-step*.75));
        double outer=radius+step*.75;
        // Conservative bounds: ambiguous floating-point boundary cases use the old path.
        double inner2=Math.nextDown(inner*inner), outer2=Math.nextUp(outer*outer);
        for(int y=0;y<side;y++) for(int x=0;x<side;x++) {
            double sx=(x+.5)*step-.5, sy=(y+.5)*step-.5;
            if(radius>=0) {
                double dx=sx-c,dy=sy-c,squared=dx*dx+dy*dy;
                if(squared>outer2) continue;
                if(squared<inner2) {
                    int nativePixel=side==n ? pixels[y*n+x] : 0;
                    int color=side==n ? ((nativePixel>>>24)==0 ? 0 : nativePixel) : filtered(sx,sy,1);
                    out[y*side+x]=0xff000000|(color&RGB);
                    continue;
                }
                double d=Math.hypot(dx,dy);
                double t=Math.min(1,Math.max(0,.5+(radius-d)/(step*1.5)));
                if(t<=0) continue;
                int a=(int)Math.round(255*t*t*(3-2*t));
                if(d>rim) {sx=c+dx*rim/d; sy=c+dy*rim/d;}
                // Original round art used linear pigment sampling; only the silhouette is reconstructed.
                out[y*side+x]=(a<<24)|(filtered(sx,sy,1)&RGB);
            } else {
                int i=clamp((int)Math.floor(sy+.5))*n+clamp((int)Math.floor(sx+.5));
                int original=pixels[i];
                if(!exteriorBand[i]) { out[y*side+x]=original; continue; }
                int edge=filtered(sx,sy,Math.max(1,step));
                // Keep the original colored artwork; take a neighbor's pigment only when uncovering clear pixels.
                out[y*side+x]=(edge>>>24)==0 ? 0 :
                        (edge&~RGB)|(((original>>>24)!=0?original:edge)&RGB);
            }
        }
        // Bilinear magnification samples transparent RGB too. Extend one texel of rim
        // pigment without changing alpha or touching transparent holes inside the art.
        for(int y=0;y<side;y++) for(int x=0;x<side;x++) {
            int i=y*side+x;
            if((out[i]>>>24)!=0) continue;
            if(exteriorBand!=null && !exteriorBand[clamp((int)((y+.5)*step))*n+clamp((int)((x+.5)*step))]) continue;
            int edge=0;
            for(int yy=Math.max(0,y-1);yy<=Math.min(side-1,y+1);yy++)
                for(int xx=Math.max(0,x-1);xx<=Math.min(side-1,x+1);xx++) {
                    int next=out[yy*side+xx];
                    if((next>>>24)>(edge>>>24)) edge=next;
                }
            if((edge>>>24)!=0) out[i]=edge&RGB;
        }
        return out;
    }

    private int clamp(int x) { return Math.min(n-1, Math.max(0,x)); }

    // Area integration at reduction; a one-source-pixel footprint is linear interpolation at enlargement.
    // Premultiplied weights ensure invisible/black texels never tint the visible rim.
    private int filtered(double x,double y,double width) {
        double left=x+.5-width*.5, top=y+.5-width*.5, right=left+width, bottom=top+width;
        double alpha=0,lo=0,mid=0,hi=0;
        for(int j=Math.max(0,(int)Math.floor(top));j<Math.min(n,(int)Math.ceil(bottom));j++) {
            double h=Math.min(bottom,j+1)-Math.max(top,j);
            for(int i=Math.max(0,(int)Math.floor(left));i<Math.min(n,(int)Math.ceil(right));i++) {
                int p=pixels[j*n+i]; double w=(Math.min(right,i+1)-Math.max(left,i))*h*(p>>>24);
                alpha+=w; lo+=(p&255)*w; mid+=((p>>>8)&255)*w; hi+=((p>>>16)&255)*w;
            }
        }
        int a=(int)Math.round(alpha/(width*width));
        if(a<=0) return 0;
        return (a<<24)|((int)Math.round(hi/alpha)<<16)|((int)Math.round(mid/alpha)<<8)|(int)Math.round(lo/alpha);
    }
}
