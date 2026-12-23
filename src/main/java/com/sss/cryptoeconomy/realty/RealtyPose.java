package com.sss.cryptoeconomy.realty;

import java.util.AbstractList;
import net.minecraft.world.phys.AABB;
import java.util.RandomAccess;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;

import com.sss.cryptoeconomy.realty.LitematicReader.Blueprint;
import com.sss.cryptoeconomy.realty.LitematicReader.Cell;

/** A single placement transform shared by the client preview and the build plan. */
public final class RealtyPose {
    private RealtyPose() {}

    /** The hologram follows the player's horizontal position, not camera offset or screen elevation. */
    static boolean insideHorizontalPreview(double blockX,double blockZ,double playerX,double playerZ){
        double dx=blockX-playerX,dz=blockZ-playerZ;
        double radius=RealtyPlacementRange.PREVIEW_TRAVEL_RADIUS;
        return dx*dx+dz*dz<=radius*radius;
    }

    /** Entire section of block centers lies within the same circular preview radius. */
    static boolean sectionInsideHorizontalPreview(AABB box,double playerX,double playerZ){
        double left=box.minX+.5,right=box.maxX-.5,near=box.minZ+.5,far=box.maxZ-.5;
        double x=Math.abs(left-playerX)>=Math.abs(right-playerX)?left:right;
        double z=Math.abs(near-playerZ)>=Math.abs(far-playerZ)?near:far;
        return insideHorizontalPreview(x,z,playerX,playerZ);
    }

    static BlockPos translationTarget(BlockPos origin,net.minecraft.core.Direction direction,boolean shift){
        return origin.relative(direction,shift?10:1);
    }

    private static Rotation rotation(int turns) {
        return switch (Math.floorMod(turns, 4)) {
            case 1 -> Rotation.CLOCKWISE_90;
            case 2 -> Rotation.CLOCKWISE_180;
            case 3 -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    private static BlockPos position(BlockPos p, BlockPos origin, Rotation rotation, boolean mirrored) {
        int x = mirrored ? Math.negateExact(p.getX()) : p.getX();
        int z = p.getZ();
        int dx = switch (rotation) {
            case NONE -> x;
            case CLOCKWISE_90 -> Math.negateExact(z);
            case CLOCKWISE_180 -> Math.negateExact(x);
            case COUNTERCLOCKWISE_90 -> z;
        };
        int dz = switch (rotation) {
            case NONE -> z;
            case CLOCKWISE_90 -> x;
            case CLOCKWISE_180 -> Math.negateExact(z);
            case COUNTERCLOCKWISE_90 -> Math.negateExact(x);
        };
        return new BlockPos(Math.addExact(origin.getX(), dx), Math.addExact(origin.getY(), p.getY()),
                Math.addExact(origin.getZ(), dz));
    }

    public static List<Cell> transform(Blueprint blueprint, BlockPos origin, int turns, boolean mirrored) {
        Rotation rotation = rotation(turns);
        var cells = blueprint.cells();
        var anchor = origin.immutable();
        class Transformed extends AbstractList<Cell> implements RandomAccess {
            @Override public int size() { return cells.size(); }
            @Override public Cell get(int i) {
                var cell = cells.get(i);
                var state = mirrored ? cell.state().mirror(Mirror.FRONT_BACK) : cell.state();
                return new Cell(position(cell.pos(), anchor, rotation, mirrored), state.rotate(rotation));
            }
        }
        return cells.isEmpty() ? List.of() : new Transformed();
    }

    /** Rotate and translate the exact occupied bounds, including the last block on each axis. */
    static AABB bounds(int[] extent, BlockPos origin, int turns, boolean mirrored) {
        var rotation = rotation(turns);
        var a = position(new BlockPos(extent[0], extent[1], extent[2]), origin, rotation, mirrored);
        var b = position(new BlockPos(extent[3], extent[4], extent[5]), origin, rotation, mirrored);
        return new AABB(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()),
                Math.max(a.getX(), b.getX()) + 1.0, Math.max(a.getY(), b.getY()) + 1.0,
                Math.max(a.getZ(), b.getZ()) + 1.0);
    }

    /** Immutable lazy view: turning/moving the preview need not allocate an object for every air slot. */
    public static List<BlockPos> transformAir(Blueprint blueprint, BlockPos origin, int turns, boolean mirrored) {
        if (blueprint.airPositions().isEmpty()) return List.of();
        var positions = blueprint.airPositions();
        var anchor = origin.immutable();
        var rotation = rotation(turns);
        class Transformed extends AbstractList<BlockPos> implements RandomAccess {
            @Override public int size() { return positions.size(); }
            @Override public BlockPos get(int i) { return position(positions.get(i), anchor, rotation, mirrored); }
        }
        return new Transformed();
    }
}
