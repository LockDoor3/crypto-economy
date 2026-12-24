package com.sss.cryptoeconomy.client;

/** A close symbol centered on the painted face, rather than on the face plus its bottom shadow. */
public final class CloseGlyphGeometry {
    private CloseGlyphGeometry() {}

    public record Point(float x,float y) {}
    public record Glyph(float centerX,float centerY,float radius) {
        public boolean visible() { return radius>0; }

        /** Twelve points form one symmetric X contour; the outer contour is the coverage feather. */
        public Point vertex(int index,boolean outer) {
            float r=outer?radius:radius-Math.min(.35f,radius*.17f);
            float t=outer?r*.42f:r*.30f;
            float dx,dy;
            switch(index) {
                case 0 -> {dx=-r;dy=-r+t;}
                case 1 -> {dx=-r+t;dy=-r;}
                case 2 -> {dx=0;dy=-t;}
                case 3 -> {dx=r-t;dy=-r;}
                case 4 -> {dx=r;dy=-r+t;}
                case 5 -> {dx=t;dy=0;}
                case 6 -> {dx=r;dy=r-t;}
                case 7 -> {dx=r-t;dy=r;}
                case 8 -> {dx=0;dy=t;}
                case 9 -> {dx=-r+t;dy=r;}
                case 10 -> {dx=-r;dy=r-t;}
                case 11 -> {dx=-t;dy=0;}
                default -> throw new IndexOutOfBoundsException(index);
            }
            return new Point(centerX+dx,centerY+dy);
        }
    }

    /** Pass the same shadow depth and vertical travel used by the actual face painter. */
    public static Glyph at(int x,int y,int width,int height,float depth,float faceOffset) {
        float faceHeight=Math.max(0,height-depth);
        float radius=Math.max(0,Math.min(3.35f,Math.min(width,faceHeight)*.5f-2f));
        return new Glyph(x+width*.5f,y+faceOffset+faceHeight*.5f,radius);
    }
}
