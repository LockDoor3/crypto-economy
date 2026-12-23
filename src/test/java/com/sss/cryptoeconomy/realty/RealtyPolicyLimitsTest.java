package com.sss.cryptoeconomy.realty;

import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import com.sss.cryptoeconomy.RealtyAccessSettings;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.Bootstrap;

public final class RealtyPolicyLimitsTest {
    public static void main(String[] args) throws Exception {
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        var bootstrapped = Bootstrap.class.getDeclaredField("isBootstrapped");
        bootstrapped.setAccessible(true);
        bootstrapped.setBoolean(null, true);
        BuiltInRegistries.bootStrap();
        int mb = RealtyAccessSettings.MIB;
        check(RealtyLimits.DEFAULT.decodedBytes()==256L*mb && RealtyLimits.DEFAULT.compressedBytes()==16L*mb
                && RealtyLimits.DEFAULT.schemeCells()==5_000_000 && RealtyLimits.DEFAULT.changes()==5_000_000
                && RealtyLimits.DEFAULT.scanCells()==10_000_000,"new defaults preserve the five-million scheme cap");
        var upper=new RealtyAccessSettings.Settings(true,500_000,250_000_000,500_000_000,50_000_000,
                1024L*mb,16384L*mb,500);
        check(RealtyLimits.from(upper,64L*1024*mb).equals(RealtyLimits.HARD), "all opt-in caps fit a large heap");
        var guarded=RealtyLimits.from(upper,4L*1024*mb);
        check(guarded.decodedBytes()==1024L*mb && guarded.compressedBytes()==1024L*mb
                &&guarded.changes()<250_000_000&&guarded.schemeCells()<50_000_000,
                "limited memory lowers effective raised ceilings without changing the saved settings");
        check(RealtyLimits.from(RealtyAccessSettings.defaults(),2048L*mb).equals(RealtyLimits.DEFAULT),
                "raised defaults fit a realistic heap");
        var smallHeap=RealtyLimits.from(RealtyAccessSettings.defaults(),1024L*mb);
        check(smallHeap.changes()<RealtyLimits.DEFAULT.changes() && smallHeap.scanCells()<RealtyLimits.DEFAULT.scanCells(),"raised defaults still obey the low-heap guard");
        check(RealtyPackedPlan.recoveryFitsHeap(2_500_000,1024L*mb) && !RealtyPackedPlan.recoveryFitsHeap(250_000_000,4L*1024*mb),"recover legacy jobs but reject raised plan allocation on insufficient heap");
        check(RealtyGridTransfer.limit(RealtyLimits.HARD,64L*1024*mb)==32*mb && RealtyGridTransfer.cellLimit(RealtyLimits.HARD,64L*1024*mb)==16_777_216,"hard transport bytes and effective cell limit");
        check(RealtyGridTransfer.cellLimit(RealtyLimits.HARD,1024L*mb)==1_864_135 && RealtyGridTransfer.limit(RealtyLimits.HARD,512L*mb)==(512L*mb/72),"active and queued remote sessions have a conservative low-heap budget");
        byte[] wire=RealtyMultiplayer.bytes(buf->RealtyMultiplayer.limits(buf,RealtyLimits.HARD),256);
        var wireInput=RealtyMultiplayer.read(wire);try{check(RealtyMultiplayer.limits(wireInput).equals(RealtyLimits.HARD) && !wireInput.isReadable(),"new maxima round-trip over real VarInt/VarLong protocol");}finally{wireInput.release();}
        var retained = new RealtyLimits(2, 4, 3, mb, 32*mb, 8);
        check(RealtyLimits.HARD.permits(retained), "existing lower world limits remain valid");
        try {
            new RealtyLimits(2, 4, 3, mb, 16385L*mb, 8);
            throw new AssertionError("decoded NBT exceeds the hard limit");
        } catch (IllegalArgumentException expected) { }
        var strict = new RealtyLimits(2, 4, 3, mb, mb, 8);
        var relaxed = new RealtyLimits(3, 5, 4, 2 * mb, 2 * mb, 9);
        check(relaxed.permits(strict) && !strict.permits(relaxed), "new lower policy invalidates older admission");
        check(strict.permits(strict) && RealtyLimits.HARD.permits(relaxed), "identical and looser policies still allow a quote");
        check(RealtyBuild.siteSizeProblem(2, 100, false, strict) == null
                && "too_large".equals(RealtyBuild.siteSizeProblem(3, 0, false, strict)),
                "normal work cap without applying unused full replacement air");
        check(RealtyBuild.siteSizeProblem(2, 2, true, strict) == null
                && "scan_too_large".equals(RealtyBuild.siteSizeProblem(2, 3, true, strict)),
                "full inspection cap includes actual requested air slots");
        check(RealtyBuild.siteSizeProblem(3, 100, true, false, strict) == null
                && "scan_too_large".equals(RealtyBuild.siteSizeProblem(5, 0, true, false, strict)),
                "Replace Blocks scans matching candidates above the operation limit without counting unused air");
        check(RealtyBuild.skipMatchingCell(true, false, true)
                && RealtyBuild.skipMatchingCell(false, true, true)
                && !RealtyBuild.skipMatchingCell(false, false, true)
                && !RealtyBuild.skipMatchingCell(true, false, false)
                && !RealtyBuild.skipMatchingCell(true, true, false),
                "only opt-in replacement skips existing matching cells; actual work is never skipped");
        var grass = net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState();
        var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        var torch = net.minecraft.world.level.block.Blocks.WALL_TORCH.defaultBlockState();
        var water = net.minecraft.world.level.block.Blocks.WATER.defaultBlockState();
        check(RealtyBuild.placementStage(air)<RealtyBuild.placementStage(stone)
                && RealtyBuild.placementStage(stone)<RealtyBuild.placementStage(torch)
                && RealtyBuild.placementStage(torch)<RealtyBuild.placementStage(water),
                "clear, support, wall attachment and standalone fluid have separate stages");
        var first = new RealtyQuote.SiteCell(BlockPos.ZERO, grass, stone);
        var moved = new RealtyQuote.SiteCell(BlockPos.ZERO.east(), grass, stone);
        var changed = new RealtyQuote.SiteCell(BlockPos.ZERO, air, stone);
        check(RealtyBuild.sameConfirmedSite(java.util.List.of(first), java.util.List.of(first))
                && !RealtyBuild.sameConfirmedSite(java.util.List.of(first), java.util.List.of(moved))
                && !RealtyBuild.sameConfirmedSite(java.util.List.of(first), java.util.List.of(changed))
                && !RealtyBuild.sameConfirmedSite(java.util.List.of(first), java.util.List.of()),
                "confirmation rejects different cells or before-states even at the same price");
        var range = new RealtyPlacementRange(BlockPos.ZERO, strict.radius());
        check(range.contains(new BlockPos(0, 0, 8)) && !range.contains(new BlockPos(0, 0, 9)) && range.radius() == 8,
                "configured radius inclusive");
        var file = Files.createTempFile("eco-configured-import-", ".litematic");
        try {
            var tag = fixture();
            NbtIo.writeCompressed(tag, file);
            check(LitematicReader.read(file, relaxed).airPositions().size()==3, "loosened cap accepts total including air");
            reject(file, strict, LitematicReader.Limit.CELLS, 3);
            // The identical file with an earlier, more permissive cached card may not bypass a newly lowered cap.
            var type=Class.forName(RealtyCatalogScreen.class.getName()+"$Summary");
            var read=type.getDeclaredMethod("read",Path.class,type,RealtyLimits.class);
            read.setAccessible(true);
            var prior=read.invoke(null,file,null,relaxed);
            try {
                read.invoke(null,file,prior,strict);
                throw new AssertionError("card summary cached under looser limit escaped revalidation");
            } catch (InvocationTargetException rejected) {
                var cause=LitematicReader.reportedLimit(rejected);
                check(cause!=null && cause.kind()==LitematicReader.Limit.CELLS && cause.amount()==3,
                        "cached catalog enforces and reports active policy");
            }

            var larger=tag.copy();
            larger.putByteArray("MeasuredBudgetFixture",new byte[40*mb]);
            NbtIo.writeCompressed(larger,file);
            var oldNbtBudget=new RealtyLimits(2, 4, 4, mb, 32*mb, 8);
            reject(file,oldNbtBudget,LitematicReader.Limit.NBT,32);
            check(LitematicReader.read(file,RealtyLimits.DEFAULT).cells().size()==1,
                    "40 MiB decoded fixture is readable with 256 MiB but not the old 32 MiB cap");

            var extras=new byte[mb+1024];
            tag.putByteArray("Extras",extras);
            NbtIo.writeCompressed(tag, file);
            reject(file, strict, LitematicReader.Limit.NBT, 1);
            new Random(20).nextBytes(extras);
            tag.putByteArray("Extras",extras);
            NbtIo.writeCompressed(tag, file);
            reject(file, strict, LitematicReader.Limit.COMPRESSED, 1);
        } finally { Files.deleteIfExists(file); }
        System.out.println("Configured Realty import, active diagnostics, cache, site limits and radius checks passed.");
    }

    private static void reject(Path path,RealtyLimits limits,LitematicReader.Limit expected,long amount) throws Exception {
        try {
            LitematicReader.read(path,limits);
            throw new AssertionError("accepted oversize "+expected);
        } catch (java.io.IOException error) {
            var actual=LitematicReader.reportedLimit(error);
            check(actual!=null && actual.kind()==expected && actual.amount()==amount, "active import cap "+expected+": "+error);
        }
    }

    private static CompoundTag fixture() {
        var root = new CompoundTag();
        root.putInt("Version", 6);
        root.putInt("MinecraftDataVersion", SharedConstants.WORLD_VERSION);
        var area = new CompoundTag();
        var palette = new ListTag();
        for(String id : new String[]{"air","stone"}) {
            var state=new CompoundTag(); state.putString("Name","minecraft:"+id); palette.add(state);
        }
        area.put("Position",point(0,0,0)); area.put("Size",point(4,1,1));
        area.put("BlockStatePalette",palette); area.putLongArray("BlockStates",new long[]{1});
        var regions = new CompoundTag(); regions.put("test",area); root.put("Regions",regions);
        return root;
    }

    private static CompoundTag point(int x,int y,int z) {
        var pos=new CompoundTag();pos.putInt("x",x);pos.putInt("y",y);pos.putInt("z",z);return pos;
    }

    private static void check(boolean pass,String what){if(!pass)throw new AssertionError(what);}
}
