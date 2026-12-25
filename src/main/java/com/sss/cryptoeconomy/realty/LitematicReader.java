package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.PortNbt;

import com.sss.cryptoeconomy.RealtyAccessSettings;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.core.registries.BuiltInRegistries;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.Channels;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.RandomAccess;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.zip.GZIPInputStream;

/**
 * Read the block grid only; Minecraft entities, tile NBT, scheduled ticks and commands
 * stored in third-party files are deliberately never transferred to the game.
 *
 * Format reference: https://github.com/maruohon/litematica/issues/53
 */
public final class LitematicReader {
    /** Technical ceilings for offline tools and old defaults. Live imports take a server policy snapshot. */
    public static final long MAX_COMPRESSED_BYTES = RealtyAccessSettings.MAX_COMPRESSED_BYTES;
    public static final long MAX_NBT_BYTES = RealtyAccessSettings.MAX_DECODED_BYTES;
    public static final int MAX_CELL_SLOTS = RealtyAccessSettings.MAX_SCHEME_CELLS;
    private static final int MAX_REGIONS = 256;
    static final int MAX_PALETTE = 65_536;
    private static final int MAX_RELATIVE_AXIS = 2048;

    enum Limit {
        COMPRESSED(MAX_COMPRESSED_BYTES / (1024 * 1024)), NBT(MAX_NBT_BYTES / (1024 * 1024)),
        CELLS(MAX_CELL_SLOTS), REGIONS(MAX_REGIONS), PALETTE(MAX_PALETTE), AXIS(MAX_RELATIVE_AXIS);

        final long amount;
        Limit(long amount) { this.amount = amount; }
    }

    record SizeLimit(Limit kind, long amount) {}

    static final class TooLarge extends IOException {
        final SizeLimit limit;
        TooLarge(Limit kind, String message) { this(kind, kind.amount, message); }
        TooLarge(Limit kind, long amount, String message) {
            super(message);
            this.limit = new SizeLimit(kind, amount);
        }
    }

    static Limit sizeLimit(Throwable failure) {
        var limit = reportedLimit(failure);
        return limit == null ? null : limit.kind();
    }

    static SizeLimit reportedLimit(Throwable failure) {
        // The asynchronous catalog and vanilla NBT decoder may each wrap the size exception.
        for (int i = 0; failure != null && i < 12; i++, failure = failure.getCause())
            if (failure instanceof TooLarge large) return large.limit;
        return null;
    }

    /** cells is still the solid/material grid; airPositions is opt-in destructive coverage only. */
    public record Blueprint(String name, List<Cell> cells, List<BlockPos> airPositions,String author, List<GridCell<Identifier>> protectedCells) {
        public Blueprint {
            author=SchematicAuthor.sanitize(author);
            protectedCells=protectedCells instanceof PackedGridCells<?> ? protectedCells : List.copyOf(protectedCells);
            cells = cells instanceof PackedCells ? cells : List.copyOf(cells);
            airPositions = airPositions instanceof PackedPositions ? airPositions
                    : airPositions.stream().map(BlockPos::immutable).toList();
        }
        public Blueprint(String name,List<Cell> cells,List<BlockPos> airPositions,String author){this(name,cells,airPositions,author,List.of());}
        public Blueprint(String name, List<Cell> cells, List<BlockPos> airPositions) { this(name,cells,airPositions,""); }
        public Blueprint(String name, List<Cell> cells) { this(name, cells, List.of(),""); }
        Blueprint withAuthor(String value){return value.isEmpty()?this:new Blueprint(name,cells,airPositions,value,protectedCells); }

        /** A filter never invents air. Work is linear in packed words, not heap objects. */
        Blueprint visibleSolids(java.util.Set<Identifier> hidden, java.util.function.BooleanSupplier current) {
            if (hidden.isEmpty()) return this;
            if (!(cells instanceof PackedCells packed)) {
                var out = new ArrayList<Cell>();
                for (int i=0;i<cells.size();i++) {
                    if ((i & 4095)==0 && !current.getAsBoolean()) throw new java.util.concurrent.CancellationException();
                    var c=cells.get(i);
                    if (!hidden.contains(RealtyMaterialIdentity.groupId(c.state()))) out.add(c);
                }
                return new Blueprint(name,out,List.of(),author,protectedCells);
            }
            var src=packed.source;
            var counts=src.counts.clone();
            int retained=0;
            for (int i=0;i<counts.length;i++) {
                if (hidden.contains(RealtyMaterialIdentity.groupId(src.states.get(i)))) counts[i]=0;
                retained+=counts[i];
            }
            if (retained==0) return new Blueprint(name,List.of(),List.of(),author,protectedCells);
            if (retained==cells.size()) return this;
            var words=new PackedWords(retained);
            for (int i=0;i<src.size();i++) {
                if ((i & 4095)==0 && !current.getAsBoolean()) throw new java.util.concurrent.CancellationException();
                long word=src.words.get(i);
                if (counts[(int)(word & STATE_MASK)]!=0) words.add(word);
            }
            return new Blueprint(name,new PackedCells(new PackedGridCells<>(words,src.states,counts)),List.of(),author,protectedCells);
        }

        void visitUnknownCounts(BiConsumer<Identifier,Integer> visit){
            if(protectedCells instanceof PackedGridCells<Identifier> packed) packed.visitCounts(visit);
            else {var counts=new HashMap<Identifier,Integer>();for(var cell:protectedCells)counts.merge(cell.state(),1,Integer::sum);counts.forEach(visit);}
        }

        void visitSolids(SolidVisitor visit) {
            if (cells instanceof PackedCells packed) packed.visit(visit);
            else for (var cell : cells) {
                var p = cell.pos();
                visit.accept(p.getX(), p.getY(), p.getZ(), cell.state());
            }
        }

        void visitMaterialCounts(BiConsumer<BlockState, Integer> visit) {
            if (cells instanceof PackedCells packed) packed.source.visitCounts(visit);
            else for (var cell : cells) visit.accept(cell.state(), 1);
        }
    }

    @FunctionalInterface
    interface SolidVisitor { void accept(int x, int y, int z, BlockState state); }

    public record Cell(BlockPos pos, BlockState state) {
        public Cell { pos = pos.immutable(); }
    }

    @FunctionalInterface
    interface StateReader<S> {
        S read(CompoundTag entry) throws IOException;
    }

    record GridBlueprint<S>(String name, List<GridCell<S>> cells, List<BlockPos> airPositions,List<GridCell<Identifier>> protectedCells) {}

    // 13 bits per signed relative axis, then up to 24 for the global state ID. Both fit in 63 bits.
    // Vanilla BlockPos.asLong uses only 12 Y bits and would alias the allowed +2048/-2048 extremes.
    private static final int STATE_BITS = 24;
    private static final int STATE_MASK = (1 << STATE_BITS) - 1;
    private static final int AXIS_MASK = (1 << 13) - 1;
    private static final int AIR = -1, KEEP = -2, UNRESOLVED = -3;
    private static int unknownCode(int id){return -4-id;}
    private static boolean unknown(int code){return code<=-4;}
    static final class UnknownBlock extends SchemeImports.ImportIssue {
        final Identifier id;
        UnknownBlock(Identifier id){super("unknown_block","Unknown schematic block: "+displayName(id.toString()));this.id=id;}
    }

    private static long packed(int x, int y, int z) {
        return ((long) (y + MAX_RELATIVE_AXIS) << 26) | ((long) (z + MAX_RELATIVE_AXIS) << 13)
                | (x + MAX_RELATIVE_AXIS);
    }
    private static int x(long key) { return (int) (key & AXIS_MASK) - MAX_RELATIVE_AXIS; }
    private static int y(long key) { return (int) (key >>> 26) - MAX_RELATIVE_AXIS; }
    private static int z(long key) { return (int) ((key >>> 13) & AXIS_MASK) - MAX_RELATIVE_AXIS; }
    private static BlockPos position(long key) { return new BlockPos(x(key), y(key), z(key)); }

    /** At most eight retained bytes per unique visited cell plus one partial segment per list.
     * Each backing array is allocated once, so collecting a dense grid needs no full-size copy. */
    private static final class PackedWords {
        private static final int SHIFT = 16, SEGMENT = 1 << SHIFT;
        private final long[][] parts;
        private final int maximum;
        private int size;

        PackedWords(int maximum) {
            this.maximum = maximum;
            parts = new long[(maximum + SEGMENT - 1) >>> SHIFT][];
        }
        void add(long word) {
            if (size >= maximum) throw new IllegalStateException("Exceeded validated schematic cell count");
            int part = size >>> SHIFT, offset = size & (SEGMENT - 1);
            if (offset == 0) parts[part] = new long[Math.min(SEGMENT, maximum - size)];
            parts[part][offset] = word;
            size++;
        }
        long get(int i) {
            Objects.checkIndex(i, size);
            return parts[i >>> SHIFT][i & (SEGMENT - 1)];
        }
    }

    private static final class PaletteIndex<S> {
        final Map<S, Integer> ids = new HashMap<>();
        final List<S> states = new ArrayList<>();
        private int[] counts = new int[16];
        int register(S state) {
            return ids.computeIfAbsent(state, s -> {
                int id = states.size();
                if (id > STATE_MASK) throw new IllegalStateException("Exceeded validated schematic palette index");
                if (id == counts.length) counts = Arrays.copyOf(counts, counts.length * 2);
                states.add(s);
                return id;
            });
        }
        void placed(int state) { counts[state]++; }
    }

    private static final class PackedPositions extends AbstractList<BlockPos> implements RandomAccess {
        private final PackedWords words;
        PackedPositions(PackedWords words) { this.words = words; }
        @Override public int size() { return words.size; }
        @Override public BlockPos get(int i) { return position(words.get(i)); }
    }

    private static final class PackedGridCells<S> extends AbstractList<GridCell<S>> implements RandomAccess {
        private final PackedWords words;
        private final List<S> states;
        private final int[] counts;
        PackedGridCells(PackedWords words, PaletteIndex<S> palette) {
            this.words = words;
            this.states = List.copyOf(palette.states);
            this.counts = Arrays.copyOf(palette.counts, states.size());
        }
        @Override public int size() { return words.size; }
        @Override public GridCell<S> get(int i) {
            long word = words.get(i);
            return new GridCell<>(position(word >>> STATE_BITS), state(word));
        }
        private PackedGridCells(PackedWords words,List<S> immutableStates,int[] ownedCounts) {
            this.words=words; this.states=immutableStates; this.counts=ownedCounts;
        }
        S state(long word) { return states.get((int) (word & STATE_MASK)); }
        void visitCounts(BiConsumer<S, Integer> visit) {
            for (int i = 0; i < states.size(); i++) if (counts[i] != 0) visit.accept(states.get(i), counts[i]);
        }
    }

    private static final class PackedCells extends AbstractList<Cell> implements RandomAccess {
        private final PackedGridCells<BlockState> source;
        PackedCells(PackedGridCells<BlockState> source) { this.source = source; }
        @Override public int size() { return source.size(); }
        @Override public Cell get(int i) {
            long word = source.words.get(i);
            return new Cell(position(word >>> STATE_BITS), source.state(word));
        }
        void visit(SolidVisitor visitor) {
            for (int i = 0; i < size(); i++) {
                long word = source.words.get(i), key = word >>> STATE_BITS;
                visitor.accept(x(key), y(key), z(key), source.state(word));
            }
        }
    }
    record GridCell<S>(BlockPos pos, S state) {}

    private record RegionGrid(int x, int y, int z, int width, int length, int slots) {}
    private record Axis(int min, int count) {}

    private LitematicReader() {}

    public static Blueprint read(Path file) throws IOException { return read(file, RealtyLimits.DEFAULT); }

    static Blueprint read(Path file, RealtyLimits limits) throws IOException { return readBlueprint(file, true, limits, false); }

    static Blueprint readForCatalog(Path file) throws IOException { return readForCatalog(file, RealtyLimits.DEFAULT); }

    /** Catalogue summaries never clear blocks; they don't allocate explicit air positions. */
    static Blueprint readForCatalog(Path file, RealtyLimits limits) throws IOException {
        return readBlueprint(file, false, limits, false);
    }

    static Blueprint readBlueprint(Path file, boolean includeAir, RealtyLimits limits, boolean centered) throws IOException {
        String fallback = litematicName(file);
        CompoundTag root = readNbt(file, limits, true);
        return readBlueprint(root,fallback,includeAir,limits,centered);
    }

    static Blueprint readBlueprint(CompoundTag root,String fallback,boolean includeAir,RealtyLimits limits,boolean centered)throws IOException {
        int dataVersion = litematicDataVersion(root);
        GridBlueprint<BlockState> grid = decodeGrid(root, fallback, tag -> RealtyTechnicalBlocks.importState(blockState(tag, dataVersion)),
                state -> state.isAir() || RealtyTechnicalBlocks.omitImportedOutput(state),
                includeAir ? state -> state.is(Blocks.AIR) || state.is(Blocks.CAVE_AIR) || state.is(Blocks.VOID_AIR) : null, limits.schemeCells(), centered);
        // All decoded grids are the compact immutable implementation.
        return new Blueprint(grid.name(), new PackedCells((PackedGridCells<BlockState>) grid.cells()), grid.airPositions(),SchematicAuthor.metadata(root),grid.protectedCells());
    }

    static <S> GridBlueprint<S> readGrid(Path file, StateReader<S> reader, Predicate<S> skip) throws IOException {
        return readGrid(file, reader, skip, null);
    }

    static <S> GridBlueprint<S> readGrid(Path file, StateReader<S> reader, Predicate<S> skip,
                                         Predicate<S> explicitAir) throws IOException {
        return readGrid(file, reader, skip, explicitAir, RealtyLimits.DEFAULT, false);
    }

    private static <S> GridBlueprint<S> readGrid(Path file, StateReader<S> reader, Predicate<S> skip,
                                                 Predicate<S> explicitAir, RealtyLimits limits, boolean centered) throws IOException {
        return decodeGrid(readNbt(file, limits, true), litematicName(file),
                reader, skip, explicitAir, limits.schemeCells(), centered);
    }

    private static String litematicName(Path file) throws IOException {
        String filename = file.getFileName() == null ? "" : file.getFileName().toString();
        if (!filename.toLowerCase(Locale.ROOT).endsWith(".litematic")
                || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Expected a regular .litematic file");
        }
        return filename.substring(0, filename.length() - ".litematic".length());
    }

    /** File-size and decoded/in-memory NBT bounds apply uniformly to every imported format. */
    static CompoundTag readNbt(Path file, RealtyLimits limits, boolean allowRaw) throws IOException {
        return readNbt(file,limits.compressedBytes(),limits.decodedBytes(),allowRaw);
    }

    /** Also used for local job metadata, which must not allocate beyond its decoded budget. */
    static CompoundTag readNbt(Path file,long compressed,long decoded,boolean allowRaw) throws IOException {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Expected a regular NBT file");
        try (var channel = Files.newByteChannel(file, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) {
            if (channel.size() > compressed)
                throw byteLimit(Limit.COMPRESSED, compressed, "Schematic file exceeds its compressed size limit");
            var source = new BufferedInputStream(new BoundedInput(Channels.newInputStream(channel), compressed,
                    Limit.COMPRESSED));
            source.mark(2);
            boolean gzip = source.read() == 0x1f && source.read() == 0x8b;
            source.reset();
            if (!gzip && !allowRaw) throw new IOException("Expected a gzip-compressed schematic");
            try (var input = new DataInputStream(new BufferedInputStream(new BoundedInput(
                    gzip ? new GZIPInputStream(source) : source, decoded, Limit.NBT)))) {
                CompoundTag data;
                var quota = NbtAccounter.create(decoded);
                try {
                    data = NbtIo.read(input, quota);
                } catch (RuntimeException badNbt) {
                    // 1.21 checks the proposed allocation BEFORE increasing usage; the old
                    // quota.getUsage() > decoded test can never detect its rejected allocation.
                    for(Throwable cause=badNbt;cause!=null;cause=cause.getCause()) {
                        if(cause instanceof net.minecraft.nbt.NbtAccounterException)
                            throw byteLimit(Limit.NBT, decoded, "Schematic exceeds its NBT size limit");
                        if(cause.getCause()==cause)break;
                    }
                    throw new IOException("Invalid schematic NBT", badNbt);
                }
                // Validate trailing gzip metadata and don't allow another NBT payload.
                if (input.read() != -1) throw new IOException("Unexpected data after the schematic");
                return data;
            }
        }
    }

    @FunctionalInterface
    interface SlotReader {
        int next(int index) throws IOException;
        // Streaming Sponge and classic files visit every cell. Sparse structures may jump over absent ones.
        default int nextIndex(int from, int end) { return from; }
    }

    static int gridVolume(int x, int y, int z, int width, int height, int length, RealtyLimits limits)
            throws IOException {
        if (width <= 0 || height <= 0 || length <= 0) throw new IOException("Invalid schematic dimensions");
        axis(x, width);
        axis(y, height);
        axis(z, length);
        long slots = (long) width * height * length;
        if (slots > limits.schemeCells())
            throw new TooLarge(Limit.CELLS, limits.schemeCells(), "Schematic exceeds its block volume limit");
        return (int) slots;
    }

    /** A single rectangular grid; missing entries are distinct from explicit air. */
    /** Decode sorted inert cells (no tile NBT/entities/paths); called on the bounded import worker. */
    static Blueprint fromWire(java.io.DataInputStream in,String name,BlockState[] states,int cells) throws IOException { return fromWire(in,name,states,new Identifier[states.length],cells); }
    static Blueprint fromWire(java.io.DataInputStream in,String name,BlockState[] states,Identifier[] missing,int cells) throws IOException {
        var solids=new PackedWords(cells); var air=new PackedWords(cells); var indices=new PaletteIndex<BlockState>();
        var protectedWords=new PackedWords(cells);var unknowns=new PaletteIndex<Identifier>();
        int[] paletteIds=new int[states.length];
        for(int i=0;i<states.length;i++){
            var s=states[i];
            if(missing[i]!=null){paletteIds[i]=unknownCode(unknowns.register(missing[i]));continue;}
            if(s==null||s.isAir()||RealtyTechnicalBlocks.unsupportedOutput(s))throw new IOException("Unsupported schematic block");
            // Older/malformed upload clients cannot purchase moving liquid or turn it into a clear.
            paletteIds[i]=RealtyQuote.flowingLooseFluid(s)?KEEP:indices.register(s);
        }
        long prior=-1;
        for(int i=0;i<cells;i++){
            long row=in.readLong(), key=row>>>16; int type=(int)(row&65535);
            if(key<=prior||(key>>>39)!=0||Math.abs(x(key))>MAX_RELATIVE_AXIS||Math.abs(y(key))>MAX_RELATIVE_AXIS
                    || Math.abs(z(key))>MAX_RELATIVE_AXIS||type>states.length)throw new IOException("Invalid schematic cell");
            retain(key,type==0?AIR:paletteIds[type-1],solids,air,indices,protectedWords,unknowns); prior=key;
        }
        if(solids.size==0||in.read()!=-1)throw new IOException("Invalid schematic body");
        return new Blueprint(name,new PackedCells(new PackedGridCells<>(solids,indices)),new PackedPositions(air),"",new PackedGridCells<>(protectedWords,unknowns));
    }
    static long wirePosition(BlockPos p){return packed(p.getX(),p.getY(),p.getZ());}

    static Blueprint packSingleGrid(String name, int originX, int originY, int originZ,
                                    int width, int height, int length, boolean includeAir, RealtyLimits limits,
                                    BlockState[] states, SlotReader reader) throws IOException {
        return packSingleGrid(name,originX,originY,originZ,width,height,length,includeAir,limits,states,new Identifier[states.length],reader);
    }
    static Blueprint packSingleGrid(String name,int originX,int originY,int originZ,int width,int height,int length,boolean includeAir,RealtyLimits limits,BlockState[] states,Identifier[] missing,SlotReader reader) throws IOException {
        int slots = gridVolume(originX, originY, originZ, width, height, length, limits);
        var solids = new PackedWords(slots);
        var air = includeAir ? new PackedWords(slots) : null;
        var palette = new PaletteIndex<BlockState>();
        var unknowns=new PaletteIndex<Identifier>();var protectedWords=new PackedWords(slots);
        int[] codes = new int[states.length];
        Arrays.fill(codes, UNRESOLVED);
        int x = 0, y = 0, z = 0;
        for (int i = 0; i < slots; i++) {
            int at = reader.nextIndex(i, slots);
            if (at != i) {
                if (at == slots) break;
                if (at < i || at > slots) throw new IOException("Invalid schematic slot order");
                i = at;
                x = i % width; z = (i / width) % length; y = (i / width) / length;
            }
            int id = reader.next(i);
            if (id < -1 || id >= states.length) throw new IOException("Invalid schematic palette index");
            if (id >= 0) {
                int code = codes[id];
                if (code == UNRESOLVED) {
                    BlockState state = states[id];
                    if(missing[id]!=null) code=unknownCode(unknowns.register(missing[id]));
                    else {
                        if (state == null) throw new IOException("Missing schematic palette index: " + id);
                        state = RealtyTechnicalBlocks.importState(state);
                        code = state.isAir() ? AIR : RealtyTechnicalBlocks.omitImportedOutput(state) ? KEEP : palette.register(state);
                    }
                    codes[id] = code;
                }
                retain(packed(originX + x, originY + y, originZ + z), code, solids, air, palette,protectedWords,unknowns);
            }
            if (++x == width) {
                x = 0;
                if (++z == length) {
                    z = 0;
                    y++;
                }
            }
        }
        if (solids.size == 0) throw new IOException("Schematic has no placeable blocks");
        String title = displayName(name);
        return new Blueprint(title.isBlank() ? "Schematic" : title, new PackedCells(new PackedGridCells<>(solids, palette)),
                air == null || air.size == 0 ? List.of() : new PackedPositions(air),"",new PackedGridCells<>(protectedWords,unknowns));
    }

    static <S> GridBlueprint<S> decodeGrid(CompoundTag root, String fallbackName,
                                                StateReader<S> reader, Predicate<S> skip) throws IOException {
        return decodeGrid(root, fallbackName, reader, skip, null);
    }

    static <S> GridBlueprint<S> decodeGrid(CompoundTag root, String fallbackName, StateReader<S> reader,
                                           Predicate<S> skip, Predicate<S> explicitAir) throws IOException {
        return decodeGrid(root, fallbackName, reader, skip, explicitAir, RealtyLimits.DEFAULT.schemeCells(), false);
    }

    private static <S> GridBlueprint<S> decodeGrid(CompoundTag root, String fallbackName, StateReader<S> reader,
                                                   Predicate<S> skip, Predicate<S> explicitAir, int maxCells, boolean centered)
            throws IOException {
        litematicDataVersion(root);

        CompoundTag regions = compound(root, "Regions");
        if (regions.keySet().isEmpty()) throw new IOException("Invalid schematic region count");
        if (regions.keySet().size() > MAX_REGIONS)
            throw new TooLarge(Limit.REGIONS, "Schematic exceeds the region count limit");

        // Apply one translation to all declared regions, not one per region: gaps and overlap stay intact.
        long[] anchor = centered ? placementAnchor(regions) : new long[3];
        record Source(CompoundTag region, RegionGrid grid) {}
        var sources = new ArrayList<Source>(regions.keySet().size());
        int remaining = maxCells;
        for (String key : regions.keySet().stream().sorted().toList()) {
            CompoundTag region = compound(regions, key);
            RegionGrid grid = grid(compound(region, "Position"), compound(region, "Size"), maxCells, anchor);
            if (grid.slots() > remaining)
                throw new TooLarge(Limit.CELLS, maxCells, "Schematic exceeds the block volume limit");
            remaining -= grid.slots();
            sources.add(new Source(region, grid));
        }

        int slots = maxCells - remaining;
        var blocks = new PackedWords(slots);
        var air = explicitAir == null ? null : new PackedWords(slots);
        var palette = new PaletteIndex<S>();
        var unknowns=new PaletteIndex<Identifier>();var protectedWords=new PackedWords(slots);
        if (sources.size() == 1) {
            var only = sources.get(0);
            var cursor = new RegionCursor(only.region(), only.grid());
            do {
                int code = cursor.resolve(reader, skip, explicitAir, palette,unknowns);
                retain(cursor.key, code, blocks, air, palette,protectedWords,unknowns);
            } while (cursor.advance());
        } else {
            // Each cursor is already in natural Y, Z, X order, so only current cells
            // from at most MAX_REGIONS regions need to be held to deduplicate overlaps.
            var queue = new PriorityQueue<RegionCursor>(sources.size(), Comparator.comparingLong(c -> c.key));
            for (var source : sources) queue.add(new RegionCursor(source.region(), source.grid()));
            while (!queue.isEmpty()) {
                long key = queue.peek().key;
                int merged = AIR;
                do {
                    var cursor = queue.remove();
                    int code = cursor.resolve(reader, skip, explicitAir, palette,unknowns);
                    if (unknown(code) && unknown(merged) && code!=merged)
                        throw new IOException("Conflicting unavailable schematic blocks at "+position(key).toShortString());
                    if (code >= 0 && merged >= 0 && code != merged)
                        throw new IOException("Schematic regions conflict at " + position(key).toShortString());
                    // Solids beat gaps; a structure-void from any overlap vetoes clearing air.
                    if (unknown(code) || !unknown(merged) && (code >= 0 || (code == KEEP && merged == AIR))) merged = code;
                    if (cursor.advance()) queue.add(cursor);
                } while (!queue.isEmpty() && queue.peek().key == key);
                retain(key, merged, blocks, air, palette,protectedWords,unknowns);
            }
        }
        if (blocks.size == 0) throw new IOException("Schematic has no placeable blocks");

        String name = displayName(root.getCompoundOrEmpty("Metadata").getStringOr("Name",""));
        if (name.isBlank() || "unnamed".equalsIgnoreCase(name)) name = displayName(fallbackName);
        if (name.isBlank()) name = "Schematic";
        return new GridBlueprint<>(name, new PackedGridCells<>(blocks, palette),
                air == null || air.size == 0 ? List.of() : new PackedPositions(air),new PackedGridCells<>(protectedWords,unknowns));
    }

    private static int litematicDataVersion(CompoundTag root) throws IOException {
        int version = integer(root, "Version");
        // Litematica 1.21.1 writes format 7/subversion 1. Its grid packing is unchanged;
        // changed entity/tile/tick payloads are intentionally never read into a Realty blueprint.
        if (version < 4 || version > 7) throw new SchemeImports.ImportIssue("unsupported_litematic_version","Unsupported .litematic version: " + version);
        if (version == 7 && root.contains("SubVersion")) {
            int subVersion = integer(root, "SubVersion");
            if (subVersion < 0 || subVersion > 1)
                throw new SchemeImports.ImportIssue("unsupported_litematic_subversion","Unsupported .litematic subversion: " + subVersion);
        }
        if (!root.contains("MinecraftDataVersion")) {
            if (version == 7) throw new IOException("Missing Minecraft data version");
            return SharedConstants.WORLD_VERSION; // No trustworthy version for legacy files; retain strict decoding.
        }
        int dataVersion = integer(root, "MinecraftDataVersion");
        if (dataVersion <= 0) throw new IOException("Invalid schematic data version");
        if (dataVersion > SharedConstants.WORLD_VERSION)
            throw new SchemeImports.ImportIssue("newer_data_version","Schematic uses newer Minecraft data: " + dataVersion + ".");
        return dataVersion;
    }

    private static <S> void retain(long key, int code, PackedWords blocks, PackedWords air, PaletteIndex<S> palette,PackedWords protectedWords,PaletteIndex<Identifier> unknowns) {
        if(unknown(code)){int id=-4-code;protectedWords.add((key<<STATE_BITS)|id);unknowns.placed(id);return;}
        if (code >= 0) {
            blocks.add((key << STATE_BITS) | code);
            palette.placed(code);
        } else if (code == AIR && air != null) {
            air.add(key);
        }
    }

    private static long[] placementAnchor(CompoundTag regions) throws IOException {
        long[] min = { Long.MAX_VALUE, Long.MAX_VALUE, Long.MAX_VALUE };
        long[] max = { Long.MIN_VALUE, Long.MIN_VALUE, Long.MIN_VALUE };
        String[] axes = {"x", "y", "z"};
        for (String key : regions.keySet()) {
            CompoundTag region = compound(regions, key);
            CompoundTag position = compound(region, "Position"), size = compound(region, "Size");
            for (int i = 0; i < axes.length; i++) {
                long first = integer(position, axes[i]);
                int span = integer(size, axes[i]);
                long last = opposite(first, span);
                min[i] = Math.min(min[i], Math.min(first, last));
                max[i] = Math.max(max[i], Math.max(first, last));
            }
        }
        // Floor toward the smaller coordinate for even widths, and use the minimum Y.
        return new long[] { min[0] + (max[0] - min[0]) / 2, min[1], min[2] + (max[2] - min[2]) / 2 };
    }

    private static RegionGrid grid(CompoundTag position, CompoundTag size, int maxCells, long[] anchor) throws IOException {
        Axis x = axis(integer(position, "x") - anchor[0], integer(size, "x"));
        Axis y = axis(integer(position, "y") - anchor[1], integer(size, "y"));
        Axis z = axis(integer(position, "z") - anchor[2], integer(size, "z"));
        long slots = (long) x.count() * y.count() * z.count();
        if (slots > maxCells)
            throw new TooLarge(Limit.CELLS, maxCells, "Schematic region exceeds the block volume limit");
        return new RegionGrid(x.min(), y.min(), z.min(), x.count(), z.count(), (int) slots);
    }

    private static long opposite(long corner, int span) throws IOException {
        if (span == 0) throw new IOException("Schematic region has a zero dimension");
        return corner + span - Integer.signum(span);
    }

    private static Axis axis(long corner, int signedSpan) throws IOException {
        long opposite = opposite(corner, signedSpan);
        long min = Math.min(corner, opposite);
        long max = Math.max(corner, opposite);
        if (min < -MAX_RELATIVE_AXIS || max > MAX_RELATIVE_AXIS) {
            throw new TooLarge(Limit.AXIS, "Schematic extends too far from its origin");
        }
        return new Axis((int) min, (int) (max - min + 1));
    }

    private static final class RegionCursor {
        private final RegionGrid grid;
        private final ListTag palette;
        private final int bits, mask;
        private final long[] words;
        private final int[] resolved;
        private int slot, x, y, z;
        long key;

        RegionCursor(CompoundTag region, RegionGrid grid) throws IOException {
            this.grid = grid;
            if (!PortNbt.contains(region,"BlockStatePalette", Tag.TAG_LIST) || !PortNbt.contains(region,"BlockStates", Tag.TAG_LONG_ARRAY))
                throw new IOException("Schematic is missing its block palette or grid");
            palette = PortNbt.list(region,"BlockStatePalette", Tag.TAG_COMPOUND);
            if (palette.isEmpty()) throw new IOException("Invalid schematic palette size");
            if (palette.size() > MAX_PALETTE)
                throw new TooLarge(Limit.PALETTE, "Schematic exceeds the block palette size limit");
            bits = Math.max(2, Integer.SIZE - Integer.numberOfLeadingZeros(palette.size() - 1));
            mask = (1 << bits) - 1;
            words = PortNbt.longArray(region,"BlockStates");
            if (words.length != ((long) grid.slots() * bits + 63) / 64)
                throw new IOException("Invalid packed schematic block grid length");
            resolved = new int[palette.size()];
            Arrays.fill(resolved, UNRESOLVED);
            key = packed(grid.x(), grid.y(), grid.z());
        }

        boolean advance() {
            if (++slot >= grid.slots()) return false;
            if (++x == grid.width()) {
                x = 0;
                if (++z == grid.length()) {
                    z = 0;
                    y++;
                }
            }
            key = packed(grid.x() + x, grid.y() + y, grid.z() + z);
            return true;
        }

        <S> int resolve(StateReader<S> reader, Predicate<S> skip, Predicate<S> explicitAir, PaletteIndex<S> states,PaletteIndex<Identifier> unknowns)
                throws IOException {
            long bit = (long) slot * bits;
            int word = (int) (bit >>> 6), shift = (int) (bit & 63);
            long raw = words[word] >>> shift;
            if (shift + bits > 64) raw |= words[word + 1] << (64 - shift);
            int index = (int) (raw & mask);
            if (index >= resolved.length) throw new IOException("Invalid schematic palette index");
            int code = resolved[index];
            if (code == UNRESOLVED) {
                try {
                    S state = reader.read(palette.getCompoundOrEmpty(index));
                    code = skip.test(state) ? explicitAir != null && explicitAir.test(state) ? AIR : KEEP : states.register(state);
                } catch(UnknownBlock missing){code=unknownCode(unknowns.register(missing.id));}
                resolved[index] = code;
            }
            return code;
        }
    }

    private static String stateName(CompoundTag tag)throws IOException {
        if(tag.contains("Name")&&tag.contains("id"))throw new IOException("Ambiguous schematic block identity");
        if(tag.contains("Properties")&&tag.contains("properties"))throw new IOException("Ambiguous schematic block properties");
        String key=tag.contains("id")?"id":"Name";
        if(!PortNbt.contains(tag,key,Tag.TAG_STRING))throw new IOException("Missing schematic block identity");
        String name=tag.getStringOr(key,"");if(name.isEmpty())throw new IOException("Empty schematic block identity");return name;
    }
    private static CompoundTag stateProperties(CompoundTag tag)throws IOException {
        return compound(tag,tag.contains("properties")?"properties":"Properties");
    }
    /** Frozen paid plans must preserve exact states, and must never turn missing IDs into air. */
    static BlockState frozenBlockState(CompoundTag tag)throws IOException {
        var canonical=new CompoundTag();canonical.putString("id",stateName(tag));
        if(tag.contains("properties")||tag.contains("Properties"))canonical.put("properties",stateProperties(tag));
        if(canonical.size()!=tag.size())throw new IOException("Unexpected saved realty block data");
        var state=net.minecraft.nbt.NbtUtils.readBlockState(BuiltInRegistries.BLOCK,canonical);
        if(!net.minecraft.nbt.NbtUtils.writeBlockState(state).equals(canonical))throw new IOException("Unavailable realty block state");
        return state;
    }
    static BlockState blockState(CompoundTag tag, int sourceDataVersion) throws IOException {
        // DataFixer operates on the isolated vanilla palette entry, never block/entity NBT or inventories.
        // Unknown modded ids retain the exact normal validation rather than being silently reinterpreted.
        String name = stateName(tag);
        if (sourceDataVersion >= 1451 && sourceDataVersion < SharedConstants.WORLD_VERSION
                && name.startsWith("minecraft:") && tag.contains("Name")) {
            try {
                var fixed = net.minecraft.util.datafix.DataFixers.getDataFixer().update(
                        net.minecraft.util.datafix.fixes.References.BLOCK_STATE,
                        new com.mojang.serialization.Dynamic<>(net.minecraft.nbt.NbtOps.INSTANCE, tag),
                        sourceDataVersion, SharedConstants.WORLD_VERSION).getValue();
                if (!(fixed instanceof CompoundTag state)) throw new IOException("Invalid upgraded schematic block state");
                return blockState(state);
            } catch (RuntimeException invalid) {
                throw new SchemeImports.ImportIssue("block_upgrade_failed","Cannot upgrade schematic block: " + displayName(name));
            }
        }
        return blockState(tag);
    }

    static BlockState blockState(CompoundTag tag) throws IOException {
        String name = stateName(tag);
        Identifier id = name.length() <= 256 ? Identifier.tryParse(name) : null;
        if (id == null || id.getPath().isEmpty()) throw new SchemeImports.ImportIssue("invalid_block_id","Invalid schematic block: " + displayName(name));
        if(!BuiltInRegistries.BLOCK.containsKey(id))throw new UnknownBlock(id);
        Block block = BuiltInRegistries.BLOCK.getValue(id);
        if (block == null) throw new UnknownBlock(id);
        BlockState state = block.defaultBlockState();
        if (!tag.contains("Properties")&&!tag.contains("properties")) return state;

        CompoundTag properties = stateProperties(tag);
        for (String key : properties.keySet()) {
            Property<?> property = block.getStateDefinition().getProperty(key);
            if (property == null || !PortNbt.contains(properties,key, Tag.TAG_STRING)) {
                throw new SchemeImports.ImportIssue("invalid_block_property","Invalid block property " + displayName(key) + " on " + displayName(id.toString()) + ".");
            }
            state = value(state, property, properties.getStringOr(key,""));
        }
        return inactiveRedstoneState(emptyContainerState(state));
    }

    /**
     * Restore only derived vanilla signal/animation fields to their idle values.
     * Keep circuit geometry, player configuration and the selected block itself.
     */
    static BlockState inactiveRedstoneState(BlockState state) {
        Block block = state.getBlock();
        // HopperBlock.onPlace derives ENABLED from !hasNeighborSignal, including older imported/frozen states.
        // Never use a property-name wildcard: levers, doors, container contents and modded state have other semantics.
        if (state.is(Blocks.HOPPER))
            return state.setValue(net.minecraft.world.level.block.HopperBlock.ENABLED, true);
        if (state.is(Blocks.DISPENSER) || state.is(Blocks.DROPPER))
            return state.setValue(net.minecraft.world.level.block.DispenserBlock.TRIGGERED, false);
        if (state.is(Blocks.SCULK_SENSOR) || state.is(Blocks.CALIBRATED_SCULK_SENSOR))
            return state.setValue(net.minecraft.world.level.block.SculkSensorBlock.PHASE,
                    net.minecraft.world.level.block.state.properties.SculkSensorPhase.INACTIVE)
                    .setValue(net.minecraft.world.level.block.SculkSensorBlock.POWER,0);
        if (state.is(Blocks.REDSTONE_WIRE) || state.is(Blocks.DAYLIGHT_DETECTOR) || state.is(Blocks.TARGET))
            return state.setValue(BlockStateProperties.POWER, 0);
        if (state.is(Blocks.REPEATER))
            return state.setValue(BlockStateProperties.POWERED, false).setValue(BlockStateProperties.LOCKED, false);
        if (state.is(Blocks.COMPARATOR) || state.is(Blocks.OBSERVER) || state.is(Blocks.TRIPWIRE)
                || (block instanceof net.minecraft.world.level.block.LightningRodBlock
                && "minecraft".equals(BuiltInRegistries.BLOCK.getKey(block).getNamespace())) || state.is(Blocks.NOTE_BLOCK)
                || state.is(Blocks.BELL) || state.is(Blocks.LECTERN)
                || state.is(Blocks.TRIPWIRE_HOOK) || state.is(Blocks.DETECTOR_RAIL)
                || state.is(Blocks.POWERED_RAIL) || state.is(Blocks.ACTIVATOR_RAIL))
            return state.setValue(BlockStateProperties.POWERED, false);
        if (state.is(Blocks.REDSTONE_LAMP))
            return state.setValue(BlockStateProperties.LIT, false);
        if (state.is(Blocks.REDSTONE_TORCH) || state.is(Blocks.REDSTONE_WALL_TORCH))
            return state.setValue(BlockStateProperties.LIT, true);
        if (state.is(Blocks.PISTON) || state.is(Blocks.STICKY_PISTON))
            return state.setValue(BlockStateProperties.EXTENDED, false);

        if ((block instanceof ButtonBlock || block instanceof BasePressurePlateBlock)
                && "minecraft".equals(BuiltInRegistries.BLOCK.getKey(block).getNamespace())) {
            if (state.hasProperty(BlockStateProperties.POWERED))
                return state.setValue(BlockStateProperties.POWERED, false);
            if (state.hasProperty(BlockStateProperties.POWER))
                return state.setValue(BlockStateProperties.POWER, 0);
        }
        return state;
    }

    /** Block-entity data is not imported. Keep the matching vanilla states honest without changing facing or structure. */
    static BlockState emptyContainerState(BlockState state) {
        if (state.is(Blocks.CHISELED_BOOKSHELF)) {
            for (var slot : ChiseledBookShelfBlock.SLOT_OCCUPIED_PROPERTIES) state = state.setValue(slot, false);
        } else if (state.is(Blocks.JUKEBOX)) {
            state = state.setValue(JukeboxBlock.HAS_RECORD, false);
        } else if (state.is(Blocks.LECTERN)) {
            state = state.setValue(LecternBlock.HAS_BOOK, false).setValue(LecternBlock.POWERED, false);
        } else if (state.is(Blocks.BARREL)) {
            state = state.setValue(BarrelBlock.OPEN, false);
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState value(BlockState state, Property<T> property, String raw)
            throws IOException {
        T parsed = property.getValue(raw)
                .orElseThrow(() -> new SchemeImports.ImportIssue("unsupported_block_state","Unsupported block state " + displayName(raw) + " for " + displayName(property.getName()) + "."));
        return state.setValue(property, parsed);
    }

    static CompoundTag compound(CompoundTag tag, String key) throws IOException {
        if (!PortNbt.contains(tag,key, Tag.TAG_COMPOUND)) throw new IOException("Missing schematic field: " + displayName(key));
        return tag.getCompoundOrEmpty(key);
    }

    static int integer(CompoundTag tag, String key) throws IOException {
        if (!PortNbt.contains(tag,key, Tag.TAG_INT)) throw new IOException("Invalid schematic integer: " + key);
        return tag.getIntOr(key,0);
    }

    static String displayName(String raw) {
        var safe = new StringBuilder();
        raw.codePoints().filter(c -> !Character.isISOControl(c) && Character.getType(c) != Character.FORMAT && c != 0xa7)
                .limit(96).forEach(safe::appendCodePoint);
        return safe.toString().strip();
    }

    private static TooLarge byteLimit(Limit kind, long bytes, String message) {
        return new TooLarge(kind, bytes / RealtyAccessSettings.MIB, message);
    }

    private static final class BoundedInput extends FilterInputStream {
        private long remaining;
        private final long maximum;
        private final Limit kind;

        BoundedInput(InputStream input, long limit, Limit kind) {
            super(input);
            remaining = maximum = limit;
            this.kind = kind;
        }

        @Override public int read() throws IOException {
            int result = in.read();
            if (result != -1) charge(1);
            return result;
        }

        @Override public int read(byte[] out, int start, int count) throws IOException {
            if (count == 0) return 0;
            int actual = in.read(out, start, (int) Math.min(count, remaining + 1));
            if (actual > 0) charge(actual);
            return actual;
        }

        @Override public long skip(long count) throws IOException {
            if (count <= 0) return 0;
            long actual = in.skip(Math.min(count, remaining + 1));
            charge(actual);
            return actual;
        }

        private void charge(long count) throws IOException {
            remaining -= count;
            if (remaining < 0) throw byteLimit(kind, maximum, "Schematic exceeds its input size limit");
        }
    }
}
