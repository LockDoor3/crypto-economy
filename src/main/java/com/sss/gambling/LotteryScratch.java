package com.sss.gambling;

import java.util.Arrays;

final class LotteryScratch {
    static final int SIZE = Long.SIZE;
    private static final long[] CIRCLE = shape(true);
    private static final long[] ROUNDED = shape(false);
    private final long[] rows;

    LotteryScratch() { rows = new long[SIZE]; }

    LotteryScratch(long[] rows) {
        if (rows.length != SIZE) throw new IllegalArgumentException("Invalid scratch mask size");
        this.rows = rows;
    }

    long row(int y) { return rows[y]; }
    long[] copyRows() { return rows.clone(); }
    void clear() { Arrays.fill(rows, 0); }

    static LotteryScratch read(long[] packed, long[] old, int cell) {
        int start = cell * SIZE;
        if (packed.length >= start + SIZE) return new LotteryScratch(Arrays.copyOfRange(packed, start, start + SIZE));
        LotteryScratch mask = new LotteryScratch();
        if (cell >= old.length || old[cell] == 0) return mask;
        for (int y = 0; y < 8; y++) {
            long expanded = 0;
            for (int x = 0; x < 8; x++) {
                if ((old[cell] & 1L << (8 * y + x)) != 0) expanded |= 255L << (x * 8);
            }
            Arrays.fill(mask.rows, y * 8, y * 8 + 8, expanded);
        }
        return mask;
    }

    void write(long[] packed, int cell) { System.arraycopy(rows, 0, packed, cell * SIZE, SIZE); }

    void merge(LotteryScratch other) {
        for (int row = 0; row < SIZE; row++) rows[row] |= other.rows[row];
    }

    boolean empty() {
        for (long row : rows) if (row != 0) return false;
        return true;
    }

    static LotteryScratch full(boolean round) { return new LotteryScratch((round ? CIRCLE : ROUNDED).clone()); }

    void limit(boolean round) {
        long[] shape = round ? CIRCLE : ROUNDED;
        for (int y = 0; y < SIZE; y++) rows[y] &= shape[y];
    }

    boolean revealed(boolean round) {
        long[] shape = round ? CIRCLE : ROUNDED;
        int clear = 0, total = 0;
        for (int y = 0; y < SIZE; y++) {
            clear += Long.bitCount(rows[y] & shape[y]);
            total += Long.bitCount(shape[y]);
        }
        return clear * 5 >= total * 3;
    }

    boolean stamp(double u, double v, boolean round, LotteryScratch known, LotteryScratch inFlight) {
        double radius = 1 / 6d;
        long[] shape = round ? CIRCLE : ROUNDED;
        boolean changed = false;
        for (int y = Math.max(0, (int) ((v - radius) * SIZE)); y < Math.min(SIZE, (v + radius) * SIZE); y++) {
            double dy = (y + .5) / SIZE - v;
            double extent = Math.sqrt(Math.max(0, radius * radius - dy * dy));
            int left = Math.max(0, (int) Math.ceil((u - extent) * SIZE - .5));
            int right = Math.min(SIZE, (int) Math.floor((u + extent) * SIZE + .5));
            if (right <= left) continue;
            long footprint = (-1L << left) & (-1L >>> (SIZE - right));
            long bits = footprint & shape[y] & ~(known.rows[y] | inFlight.rows[y] | rows[y]);
            rows[y] |= bits;
            changed |= bits != 0;
        }
        return changed;
    }

    void sweep(double progress, boolean round) {
        for (int y = 0; y < SIZE; y++) {
            int across = Math.max(0, Math.min(SIZE, (int) (progress * 93 + 13 - y * .55)));
            if (across > 0) rows[y] |= -1L >>> (SIZE - across);
        }
        limit(round);
    }

    boolean marked(int x, int y) {
        return x >= 0 && x < SIZE && y >= 0 && y < SIZE && (rows[y] & (1L << x)) != 0;
    }

    double opacity(double u, double v) {
        double sx = u * SIZE - .5, sy = v * SIZE - .5;
        int x = (int) Math.floor(sx), y = (int) Math.floor(sy);
        double dx = sx - x, dy = sy - y;
        double top = blend(marked(x, y), marked(x + 1, y), dx);
        double bottom = blend(marked(x, y + 1), marked(x + 1, y + 1), dx);
        double coverage = top + (bottom - top) * dy;
        return 1 - Math.max(0, Math.min(1, (coverage - .17) / .66));
    }

    private static double blend(boolean a, boolean b, double t) {
        return a == b ? a ? 1 : 0 : a ? 1 - t : t;
    }

    static double distance(double u, double v, boolean round) {
        double x = Math.abs(u - .5), y = Math.abs(v - .5);
        if (round) return Math.hypot(x, y) - .5;
        double radius = .14;
        return Math.hypot(Math.max(0, x - .5 + radius), Math.max(0, y - .5 + radius))
            + Math.min(0, Math.max(x, y) - .5 + radius) - radius;
    }

    private static long[] shape(boolean round) {
        long[] shape = new long[SIZE];
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if (distance((x + .5) / SIZE, (y + .5) / SIZE, round) <= 0) shape[y] |= 1L << x;
            }
        }
        return shape;
    }

    @Override public boolean equals(Object other) {
        return other instanceof LotteryScratch mask && Arrays.equals(rows, mask.rows);
    }

    @Override public int hashCode() { return Arrays.hashCode(rows); }
}
