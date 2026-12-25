package com.sss.gambling;

import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class BigWinParticles {
    private static final long DURATION = 3000;
    private static final int PARTICLES_PER_SIDE = 9;
    private static final int WHITE = 0xFFFFFFFF;

    private record Particle(float along, float speed, float drift, float size, float opacity, float delay) {}

    private final Particle[] particles = new Particle[4 * 36];
    private int perSide, intensity;
    private long started;
    private boolean active,themed;

    void start(long now) { start(now, 1); }

    void start(long now, int intensity) {start(now,intensity,false);}
    void startThemed(long now){start(now,1,true);}
    private void start(long now,int intensity,boolean themed){
        this.themed=themed;
        active = themed||GamblingConfig.CASES_QUALITY.get() != GamblingConfig.CasesQuality.LOW;
        if (!active) return;
        started = now;
        this.intensity = intensity;
        perSide = intensity == 3 ? 36 : intensity == 2 ? 22 : PARTICLES_PER_SIDE;
        var random = ThreadLocalRandom.current();
        for (int i = 0; i < perSide * 4; i++) {
            particles[i] = new Particle((i % perSide + .2f + .6f * random.nextFloat()) / perSide,
                    .40f + .60f * random.nextFloat(), random.nextFloat() * 2 - 1,
                    .75f + random.nextFloat() * 1.15f, .52f + .42f * random.nextFloat(), random.nextFloat() * .28f);
        }
    }

    void clear() { active = false; }

    void draw(GuiGraphicsExtractor g, long now, int x, int y, int w, int h, int screenWidth, int screenHeight, double visibility) {
        if (!active) return;
        float time = (now - started) / (float) DURATION;
        if (time >= 1) {
            clear();
            return;
        }
        var quality = GamblingConfig.CASES_QUALITY.get();
        if (!themed&&quality == GamblingConfig.CasesQuality.LOW) return;
        boolean high = themed||quality == GamblingConfig.CasesQuality.HIGH;
        GamblingMesh.draw(g, mesh -> {
            for (int i = 0; i < perSide * 4; i++) {
                if (!high && i % perSide % 2 != 0) continue;
                var p = particles[i];
                float phase = (time - p.delay) / (1 - p.delay);
                if (phase <= 0) continue;
                int side = i / perSide;
                float margin = switch (side) {
                    case 0 -> x;
                    case 1 -> screenWidth - x - w;
                    case 2 -> y;
                    default -> screenHeight - y - h;
                };
                if (margin < 2) continue;
                float size = Math.min(p.size, margin * .23f);
                float glow = Math.min((high ? 2.8f : 1.6f) * (1f + .38f * (intensity - 1)), margin * .20f);
                float distance = (size + glow) + (Math.min(30, margin) - 2 * (size + glow))
                        * p.speed * phase * (2 - phase);
                float along = .035f + .93f * p.along;
                double cx = side == 0 ? x - distance : side == 1 ? x + w + distance
                        : x + w * along + p.drift * distance * .28f;
                double cy = side == 2 ? y - distance : side == 3 ? y + h + distance
                        : y + h * along + p.drift * distance * .28f;
                int alpha = (int) (215 * visibility * p.opacity * Math.min(1, phase * 7) * (1 - phase));
                int color = themed?GamblingTheme.palette().accent:intensity < 3 ? WHITE : PlinkoView.tone(i % 4, PlinkoRules.MIN_ROWS, 0);
                if (alpha > 0) CasesEffects.particle(mesh, new GamblingMesh.Point(cx, cy), size, glow, color, alpha);
            }
        });
    }
}
