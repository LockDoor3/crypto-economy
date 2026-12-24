package com.sss.gambling;

import java.util.ArrayList;
import java.util.Random;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import static com.sss.gambling.GamblingTheme.mix;
import static com.sss.gambling.GamblingTheme.palette;

final class SlotsEffects {
    private static final long FADE_MS = 1250;
    private static final int LIMIT = 96;
    private final Random random = new Random();
    private final ArrayList<Particle> particles = new ArrayList<>(LIMIT);
    private long clock = -1;
    private double emission;
    private float envelope, boost;

    private record Particle(long born, int life, float x, float y, float vx, float vy, float size,
                            float power, int shape, boolean bonus, boolean superBonus) {}

    static int intensity(long accumulated, long wager) {
        long ratio = wager > 0 ? accumulated / wager : 0;
        return ratio >= 1000 ? 10 : ratio >= 500 ? 5 : ratio >= 100 ? 3 : ratio >= 50 ? 2 : 1;
    }

    void update(long now, boolean emit, int tier, boolean bonus, boolean superBonus, int cells) {
        long previous = clock < 0 ? now : clock;
        clock = now;
        long elapsed = Math.max(0, now - previous);
        float change = Math.min(1, elapsed / (float) FADE_MS);
        float before = envelope;
        envelope = move(envelope, emit ? 1 : 0, change);
        boost = move(boost, (tier - 1) / 9f, change);
        particles.removeIf(p -> now - p.born() >= p.life());
        if (!emit) {
            emission = 0;
            return;
        }
        var quality = GamblingConfig.CASES_QUALITY.get();
        double qualityFactor = switch (quality) { case LOW -> .23; case NORMAL -> .63; case HIGH -> 1; };
        double countRate = (bonus ? 52 : 25) * (1 + 2.4 * boost) * qualityFactor;
        long interval = Math.min(elapsed, 160);
        emission += countRate * (before + envelope) * .5 * interval / 1000;
        int count = (int) emission;
        emission -= count;
        for (int i = 0; i < count && particles.size() < LIMIT; i++) {
            float x = random.nextFloat(), y = random.nextFloat();
            if (bonus) {
                switch (random.nextInt(4)) {
                    case 0 -> x = 0;
                    case 1 -> x = 1;
                    case 2 -> y = 0;
                    default -> y = 1;
                }
            } else if (cells != 0) {
                int bits = cells, chosen = random.nextInt(Integer.bitCount(bits));
                for (int j = 0; j < chosen; j++) bits &= bits - 1;
                int cell = Integer.numberOfTrailingZeros(bits);
                x = (cell / SlotsRules.ROWS + .22f + x * .56f) / SlotsRules.COLS;
                y = (cell % SlotsRules.ROWS + .22f + y * .56f) / SlotsRules.ROWS;
            }
            float vx = bonus ? (x - .5f) * 22 : (random.nextFloat() - .5f) * 38;
            float vy = bonus ? (y - .5f) * 22 : -7 - random.nextFloat() * 25;
            int life = 740 + random.nextInt(820);
            particles.add(new Particle(now - interval * i / Math.max(1, count), life, x, y, vx, vy,
                    .55f + random.nextFloat() * .65f + boost * .70f, boost, random.nextInt(3), bonus, superBonus));
        }
    }

    private static float move(float value, float target, float change) {
        return value < target ? Math.min(target, value + change) : Math.max(target, value - change);
    }

    private static float smooth(float t) { return t * t * (3 - 2 * t); }

    void frame(GuiGraphicsExtractor g, int x, int y, int w, int h, float radius, int color, long now) {
        float power = smooth(envelope);
        if (power <= 0) return;
        var quality = GamblingConfig.CASES_QUALITY.get();
        if (quality == GamblingConfig.CasesQuality.LOW) {
            GamblingShapes.softGlow(g, x, y, w, h, radius, color, 3, 1, .35f * power);
            return;
        }
        boolean high = quality == GamblingConfig.CasesQuality.HIGH;
        float wave = .88f + .12f * (float) Math.cos(now * Math.PI / 1150);
        GamblingShapes.softGlow(g, x, y, w, h, radius, color, 4 + 8 * boost,
                high ? 4 : 2, power * (.58f + 1.5f * boost) * wave);
        if (boost > .65f) {
            GamblingShapes.softGlow(g, x, y, w, h, radius, color, 8 + 7 * boost, high ? 3 : 2, power * boost * .55f);
            GamblingCards.sweep(g, new GamblingCards.Box(x, y, w, h), radius,
                    Math.floorMod(now, 2400) / 2400.0, GamblingMesh.alpha(color, 255), boost * power, high ? 16 : 12, power);
        }
    }

    void particles(GuiGraphicsExtractor g, int x, int y, int w, int h, long now) {
        if (particles.isEmpty()) return;
        var p = palette();
        GamblingMesh.draw(g, mesh -> {
            for (var particle : particles) {
                float t = (now - particle.born()) / (float) particle.life();
                if (t <= 0 || t >= 1) continue;
                float alpha = smooth(Math.min(1, t * 5)) * smooth(Math.min(1, (1 - t) * 2));
                float seconds = (now - particle.born()) / 1000f;
                double px = x + w * particle.x() + particle.vx() * seconds;
                double py = y + h * particle.y() + particle.vy() * seconds + (particle.bonus() ? 0 : 7 * seconds * seconds);
                int base = !particle.bonus() ? p.winText()
                        : particle.superBonus() ? (p.flat() ? 0xff14617a : 0xff72dbff) : (p.flat() ? 0xff84531f : 0xfff0d7b4);
                int ink = mix(base, particle.shape() == 1 ? p.accent : p.text,
                        particle.shape() == 0 ? .08f : .18f + particle.power() * .28f);
                int opacity = (int) ((115 + 118 * particle.power()) * alpha);
                var center = new GamblingMesh.Point(px, py);
                CasesEffects.particle(mesh, center, particle.size(), 1.5 + particle.power() * 2.4, ink, opacity);
                if (particle.shape() == 2 && particle.power() > .5f) {
                    double size = particle.size() * 1.8;
                    mesh.triangle(new GamblingMesh.Point(px, py - size), new GamblingMesh.Point(px + size, py),
                            new GamblingMesh.Point(px, py + size), GamblingMesh.alpha(ink, opacity / 2));
                }
            }
        });
    }
}
