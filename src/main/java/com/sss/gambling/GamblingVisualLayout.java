package com.sss.gambling;

final class GamblingVisualLayout {
    private GamblingVisualLayout() {}

    record NumberBand(float top, float scale) {}

    static NumberBand rouletteNumber(int titleBottom, int lineTop, int glyphHeight, float preferredScale,
                                     int fontWidth, int availableWidth) {
        float height = Math.max(0, lineTop - titleBottom);
        float scale = Math.min(preferredScale, Math.min(height / glyphHeight, availableWidth / (float) Math.max(1, fontWidth)));
        return new NumberBand(titleBottom + (height - glyphHeight * scale) / 2, scale);
    }

    static float mineGlyphScale(int width, int faceHeight, int fontWidth, int glyphHeight, float pulse) {
        float target = faceHeight * (.26f + .06f * pulse);
        return Math.min(target / glyphHeight, width * .62f / Math.max(1, fontWidth));
    }

    static float caseIconSize(int width, int height, int captionHeight) {
        return Math.max(0, Math.min(Math.min(width, height) * .46f, height - captionHeight - 4));
    }

    static double dialFeather(double pixelsPerUnit) {
        return Math.min(.95, 1.05 / Math.max(.25, pixelsPerUnit));
    }

    static int dialSegments(double radiusPixels) {
        return Math.max(120, Math.min(384, (int) Math.ceil(Math.PI * Math.sqrt(radiusPixels / .16))));
    }
}
