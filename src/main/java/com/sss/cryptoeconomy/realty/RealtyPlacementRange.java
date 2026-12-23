package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.RealtyAccessSettings;
import net.minecraft.core.BlockPos;

/** Fixed three-dimensional radius around the server-side block position at catalog selection. */
record RealtyPlacementRange(BlockPos center, int radius) {
    static final int LIMIT = RealtyAccessSettings.MAX_RADIUS;
    static final int LEGACY_RADIUS=200;
    static final int KEY_BITS=Integer.SIZE-Integer.numberOfLeadingZeros(2*LIMIT);
    private static final int KEY_MASK=(1<<KEY_BITS)-1;

    static int relativeKey(BlockPos pos,BlockPos center){
        int x=pos.getX()-center.getX()+LIMIT,y=pos.getY()-center.getY()+LIMIT,z=pos.getZ()-center.getZ()+LIMIT;
        return (y<<(2*KEY_BITS)) | (z<<KEY_BITS) | x;
    }

    static int keyX(int key){return key&KEY_MASK;}
    static int keyY(int key){return key>>>(2*KEY_BITS);}
    static int keyZ(int key){return (key>>>KEY_BITS)&KEY_MASK;}

    static BlockPos positionForKey(int key,BlockPos center){
        return center.offset(keyX(key)-LIMIT,keyY(key)-LIMIT,keyZ(key)-LIMIT);
    }

    /** Lazily paged because even a few far-apart blocks may span a 1001^3 bounding volume. */
    static final class Seen {
        private static final int PAGE_BITS=13, PAGE_MASK=(1<<PAGE_BITS)-1;
        private final it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<long[]> pages=
                new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>();
        boolean add(int key){
            long[] page=pages.computeIfAbsent(key>>>PAGE_BITS,k->new long[(1<<PAGE_BITS)/64]);
            int bit=key&PAGE_MASK, word=bit>>>6;
            long flag=1L<<(bit&63);
            if((page[word]&flag)!=0)return false;
            page[word]|=flag;
            return true;
        }
    }

    RealtyPlacementRange(BlockPos center) { this(center, LIMIT); }

    RealtyPlacementRange {
        if (radius < 1 || radius > LIMIT) throw new IllegalArgumentException("Invalid placement radius");
        center = center.immutable();
    }

    boolean contains(BlockPos pos) {
        if (pos == null) return false;
        long dx = (long)pos.getX() - center.getX();
        long dy = (long)pos.getY() - center.getY();
        long dz = (long)pos.getZ() - center.getZ();
        // Reject first, then square: safe even for opposite ends of the integer range.
        return Math.abs(dx) <= radius && Math.abs(dy) <= radius && Math.abs(dz) <= radius
                && dx * dx + dy * dy + dz * dz <= (long) radius * radius;
    }

    static final int PREVIEW_TRAVEL_RADIUS=LIMIT;

    static boolean withinPreviewTravel(net.minecraft.world.phys.Vec3 anchor,net.minecraft.world.phys.Vec3 position){
        return anchor.distanceToSqr(position)<=(double)PREVIEW_TRAVEL_RADIUS*PREVIEW_TRAVEL_RADIUS;
    }

    BlockPos stayOrMove(BlockPos current, BlockPos next) {
        return contains(next) ? next.immutable() : current;
    }
}
