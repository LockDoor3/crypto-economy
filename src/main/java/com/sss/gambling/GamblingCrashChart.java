package com.sss.gambling;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import static com.sss.gambling.GamblingNetwork.CRASH;
import static com.sss.gambling.GamblingNetwork.Result;
import static com.sss.gambling.GamblingScreenText.multiple;
import static com.sss.gambling.GamblingTheme.*;

/** Client-only Crash plot and its per-screen frame-to-frame animation state. */
final class GamblingCrashChart {
    private final GamblingCrashChartFrame frame = new GamblingCrashChartFrame();
    private long crashColorAt;
    private int crashColorFrom = palette().accentText(), crashColorTo = crashColorFrom;

    void resetFrame() { frame.reset(); }

    double lastVisualOr(double fallback) { return frame.lastVisualOr(fallback); }

    int color(long now, int target, boolean animated) {
        float progress = animated ? (float) ease((now - crashColorAt) / 260.0) : 1;
        int current = mix(crashColorFrom, crashColorTo, progress);
        if (target == crashColorTo) return current;
        crashColorFrom = current;
        crashColorTo = target;
        crashColorAt = now;
        return animated ? current : target;
    }

    void draw(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, int at, int color, Result cashout,
              long now, boolean animated, boolean active, boolean fullscreen,
              CrashPlayback crashPlayback, ResultGlowAnimation resultGlow) {
        insetPanel(g, x, y, w, h, palette().flat() ? palette().inset() : palette().background);
        boolean continued = cashout != null && cashout.finalCrash() >= cashout.detail();
        int maxMultiplier = GamblingRules.CRASH_MAX_MULTIPLIER / GamblingRules.HUNDREDTHS;
        double playbackVisual = !continued ? 0 : crashPlayback == null ? cashout.finalCrash() : crashPlayback.multiplier(now);
        frame.advance(at, continued, playbackVisual, active, now, animated, maxMultiplier);
        double multiplier = frame.multiplier(), ceiling = frame.ceiling();
        int step = frame.gridStep();
        int x0 = x + Math.max(30, font.width("x" + maxMultiplier) + 10), x1 = x + w - 8, y0 = y + h - 8;
        if (x1 <= x0 || h <= 16) return;
        int plotHeight = h - 16;
        int lastLine = step == 1 ? GamblingCrashChartFrame.INITIAL_CEILING - 1 : 4;
        for (int i = 0; i <= lastLine; i++) {
            int value = step == 1 ? 1 + i : i == 0 ? 1 : i * step;
            double height = (value - 1) / (ceiling - 1);
            if (height > 1.01) continue;
            int lineY = y0 - (int) Math.round(plotHeight * Math.min(1, height));
            g.horizontalLine(x0, x1, lineY, palette().chartGrid());
            GamblingTheme.drawText(g, font, "x" + value, x + 5, lineY - 4, palette().secondaryText());
        }
        double end = Math.log(multiplier) / Math.log(ceiling);
        float glow = continued ? 0 : resultGlow.amount(CRASH, now, animated);
        int postColor = mix(palette().secondaryText(), palette().accentText(), .25f);
        int trace = continued ? palette().accentText() : color;
        if (palette().flat()) {
            if (active || continued || cashout == null && at == 100) trace = mix(trace, palette().text, .48f);
            postColor = mix(postColor, palette().text, .45f);
        }
        double split = continued ? Math.log(cashout.detail() / 100.0) / Math.log(ceiling) : -1;
        g.enableScissor(x0 - 6, y + 2, x + w - 2, y + h - 2);
        try {
            GamblingPlots.curve(g, x0, y0, x1 - x0, plotHeight, ceiling, end, trace,
                    resultGlow.color(), glow, split, postColor);
        } finally {
            g.disableScissor();
        }

        int center = x + w / 2;
        String label = multiple(continued ? (int) Math.floor(frame.visual() + 1e-8) : at);
        float limit = fullscreen ? Math.min(4.3f, 2.4f + Math.max(0, Math.min(w - 180, h - 105)) / 165f) : 2.4f;
        float labelScale = Math.min(limit, (float) (w - 18) / font.width(label));
        double labelEdge = center + font.width(label) * labelScale / 2 + 7;
        double edgeFraction = Math.min(end, Math.max(0, (labelEdge - x0) / Math.max(1, x1 - x0)));
        int labelY = (int) Math.min(y + h / 2 - 10, GamblingPlots.curveY(y0, plotHeight, ceiling, edgeFraction)
                - labelScale * font.lineHeight - 6);
        if (continued) color = postColor;
        if (palette().flat() && (active || continued || cashout == null && at == 100))
            color = mix(color, palette().text, .70f);
        GamblingScreenText.glowingText(g, font, label, center, Math.max(y + 3, labelY), labelScale, w - 18, color,
                glow > 0 ? resultGlow.color() : color, 0.45f + glow * 0.75f);
    }
}
