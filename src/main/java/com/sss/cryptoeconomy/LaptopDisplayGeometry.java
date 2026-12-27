package com.sss.cryptoeconomy;

/** Geometry and UVs for the emissive overlay on the inside face of the physical laptop. */
final class LaptopDisplayGeometry {
    // Match the north screen face in laptop_on.json. Its UVs cover 31×23 texels and
    // the outer one-texel ring is the bezel, which stays visible through this overlay.
    static final float CENTER_X=8f, CENTER_Y=6.23f;
    static final float EDGE_X=7.32f*(29f/31f), EDGE_Y=4.93f*(21f/23f);
    // The baked screen's north face is z=11.65. Keep the original baked
    // power artwork, with robust depth separation for overlays at grazing views.
    static final float SCREEN_Z=11.65f, DEPTH_STEP=.12f;
    static final float PANEL_Z=SCREEN_Z-DEPTH_STEP, ICON_Z=PANEL_Z-DEPTH_STEP;
    static final float BAR_Z=ICON_Z;
    static final float BAR_LEFT=4.1f, BAR_RIGHT=11.9f, BAR_TOP=3.69f, BAR_BOTTOM=3.38f;
    static final float ORIGIN_Y=1.3f, ORIGIN_Z=11.9f, TILT=22.5f;
    static final float ICON_HALF=3.35f;
    static final float U_MIN=16f/256, U_MAX=240f/256;
    private static final float V_SPAN=224f/256;

    static float barSplit(float progress,boolean shutdown) {
        float clamped=Float.isFinite(progress)?Math.max(0f,Math.min(1f,progress)):0f;
        float fill=shutdown?1f-clamped:clamped;
        if(fill<=0f)return BAR_LEFT;
        if(fill>=1f)return BAR_RIGHT;
        return BAR_LEFT+(BAR_RIGHT-BAR_LEFT)*fill;
    }


    private LaptopDisplayGeometry(){}

    static float vMin(boolean centeredArtwork){return (centeredArtwork?16f:12f)/256;}
    static float vMax(boolean centeredArtwork){return vMin(centeredArtwork)+V_SPAN;}
}
