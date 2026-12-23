package com.sss.cryptoeconomy;

/** Pixel-aligned viewport motion. Uses the same 70 ms response as the exchange list. */
public final class SmoothScrollPosition {
    private double position;
    private long updated = -1;

    public void snap(int row) { position = row; }

    /** Direct pointer tracking, without discarding fractional rows or an up-to-date release time. */
    public void drag(double row, int maximum, long now) {
        position = Math.max(0, Math.min(maximum, row));
        updated = now;
    }

    public void update(int requested, int maximum, long now) {
        int target = Math.max(0, Math.min(maximum, requested));
        position = Math.max(0, Math.min(maximum, position));
        if (updated == -1) position = target;
        else position += (target - position) * Math.max(0, Math.min(1, (now - updated) / 70_000_000.0));
        if (Math.abs(position - target) < .02) position = target;
        updated = now;
    }

    public double position() { return position; }
    public int first() { return (int)position; }
    public int displacement(int rowHeight) { return (int)((position - first()) * rowHeight); }
}
