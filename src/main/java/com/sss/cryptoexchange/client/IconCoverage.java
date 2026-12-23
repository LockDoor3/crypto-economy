package com.sss.cryptoexchange.client;

final class IconCoverage {
    private IconCoverage() {}

    // Use the common laptop frame opacity while keeping the Realty palette and glyph.
    static int[] alignAppFrame(int[] icon,int[] reference,int side) {
        int[] from=alphaBounds(icon,side), to=alphaBounds(reference,side);
        if(from[2]-from[0]!=to[2]-to[0]||from[3]-from[1]!=to[3]-to[1]
                ||from[2]<from[0]||to[2]<to[0])return icon;
        int dx=from[0]-to[0], dy=from[1]-to[1];
        if(Math.abs(dx)>side/8||Math.abs(dy)>side/8)return icon;
        int[] aligned=new int[icon.length];
        for(int y=0;y<side;y++)for(int x=0;x<side;x++){
            int i=y*side+x, a=reference[i]>>>24;
            if(a==0)continue;
            int pixel=sample(icon,side,x+dx,y+dy);
            // The shared outline is slightly different in the corners. Extend the
            // original rim pigment, not the reference icon's blue or its symbol.
            if((pixel>>>24)==0){
                int sx=x+dx, sy=y+dy, center=side/2;
                for(int k=0;k<side&&(pixel>>>24)==0;k++){
                    sx+=Integer.compare(center,sx);
                    sy+=Integer.compare(center,sy);
                    pixel=sample(icon,side,sx,sy);
                }
            }
            aligned[i]=a<<24|(pixel&0x00ffffff);
        }
        return aligned;
    }

    private static int[] alphaBounds(int[] source,int side) {
        int left=side, top=side, right=-1, bottom=-1;
        for(int y=0;y<side;y++)for(int x=0;x<side;x++)if((source[y*side+x]>>>24)>=128){
            left=Math.min(left,x); top=Math.min(top,y);
            right=Math.max(right,x); bottom=Math.max(bottom,y);
        }
        return new int[]{left,top,right,bottom};
    }

    // Reconstruct edge colors at subpixel positions. Identical neighboring color samples
    // are untouched; alpha-weighted colors prevent a dark rim from transparent texels.
    static int[] scaleMenu(int[] source, int sourceSide, int outputSide) {
        int[] output = new int[outputSide * outputSide];
        double step = sourceSide / (double) outputSide;
        for (int y=0;y<outputSide;y++) for (int x=0;x<outputSide;x++) {
            double xx=(x+.5)*step-.5, yy=(y+.5)*step-.5;
            int ix=(int)Math.floor(xx), iy=(int)Math.floor(yy);
            double u=ease(xx-ix), v=ease(yy-iy);
            int a=sample(source,sourceSide,ix,iy), b=sample(source,sourceSide,ix+1,iy);
            int c=sample(source,sourceSide,ix,iy+1), d=sample(source,sourceSide,ix+1,iy+1);
            if(a==b&&a==c&&a==d){output[y*outputSide+x]=a;continue;}
            double wa=(a>>>24)*(1-u)*(1-v), wb=(b>>>24)*u*(1-v);
            double wc=(c>>>24)*(1-u)*v, wd=(d>>>24)*u*v;
            double sum=wa+wb+wc+wd;
            int coverage=(int)Math.round(sum);
            if(coverage==0)continue;
            int pixel=coverage<<24;
            for(int shift=0;shift<24;shift+=8){
                double weighted=(a>>>shift&255)*wa+(b>>>shift&255)*wb+(c>>>shift&255)*wc+(d>>>shift&255)*wd;
                pixel|=(int)Math.round(weighted/sum)<<shift;
            }
            output[y*outputSide+x]=pixel;
        }
        return output;
    }

    private static double ease(double f) { return f*f*(3-2*f); }

    private static int sample(int[] source,int side,int x,int y) {
        return x<0||y<0||x>=side||y>=side?0:source[y*side+x];
    }

    // Change coverage only at transparency boundaries, keeping interior texels exact.
    // Blend in premultiplied alpha only when exposing previously transparent pixels.
    static int[] scale(int[] source, int sourceSide, int outputSide) {
        int[] output = new int[outputSide * outputSide];
        double step = sourceSide / (double) outputSide;
        double span = Math.max(1.25, step * 1.12);
        double total = span * span;
        for (int y = 0; y < outputSide; y++) for (int x = 0; x < outputSide; x++) {
            double left = (x + .5) * step - span / 2, right = left + span;
            double top = (y + .5) * step - span / 2, bottom = top + span;
            int nearest = source[Math.min(sourceSide - 1, (int) ((y + .5) * step)) * sourceSide
                    + Math.min(sourceSide - 1, (int) ((x + .5) * step))];
            boolean boundary = left < 0 || top < 0 || right > sourceSide || bottom > sourceSide;
            double alpha = 0, red = 0, green = 0, blue = 0;
            for (int sy = Math.max(0, (int) Math.floor(top)); sy < Math.min(sourceSide, (int) Math.ceil(bottom)); sy++) {
                double wy = Math.min(bottom, sy + 1) - Math.max(top, sy);
                for (int sx = Math.max(0, (int) Math.floor(left)); sx < Math.min(sourceSide, (int) Math.ceil(right)); sx++) {
                    double wx = Math.min(right, sx + 1) - Math.max(left, sx);
                    int pixel = source[sy * sourceSide + sx];
                    if ((pixel >>> 24) == 0) boundary = true;
                    double w = (pixel >>> 24) * wx * wy;
                    alpha += w;
                    red += (pixel & 255) * w;
                    green += (pixel >>> 8 & 255) * w;
                    blue += (pixel >>> 16 & 255) * w;
                }
            }
            if (!boundary) {
                output[y * outputSide + x] = nearest;
                continue;
            }
            int coverage = (int) Math.round(alpha / total);
            if (coverage == 0) continue;
            int color = (nearest >>> 24) != 0 ? nearest & 0x00ffffff
                    : (int) Math.round(blue / alpha) << 16 | (int) Math.round(green / alpha) << 8
                    | (int) Math.round(red / alpha);
            output[y * outputSide + x] = coverage << 24 | color;
        }
        return output;
    }
}
