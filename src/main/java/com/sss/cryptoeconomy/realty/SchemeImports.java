package com.sss.cryptoeconomy.realty;

import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.BlockStateData;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;

import static com.sss.cryptoeconomy.realty.LitematicReader.compound;
import static com.sss.cryptoeconomy.realty.LitematicReader.integer;
import static com.sss.cryptoeconomy.realty.LitematicReader.Limit;
import static com.sss.cryptoeconomy.realty.LitematicReader.TooLarge;

/** Foreign schematic containers are decoded to the same immutable, inert Realty blueprint. */
final class SchemeImports {
    // Vanilla 1.20.2 uses the same structure/block-state fields; never assume compatibility for later versions.
    private static final int TESTED_NEIGHBOR_VERSION = 3578;
    private static final int FLATTENED_BLOCK_STATE_VERSION = 1451;
    private static final int LEGACY_FLOWER_POT_ID = 140;

    private SchemeImports() {}

    static LitematicReader.Blueprint read(Path file, RealtyLimits limits) throws IOException {
        return read(file, limits, true, false);
    }

    static LitematicReader.Blueprint readForCatalog(Path file, RealtyLimits limits) throws IOException {
        return read(file, limits, false, false);
    }

    /** Read in construction-local coordinates; saved export placement never becomes a world position. */
    static LitematicReader.Blueprint readAnchored(Path file, RealtyLimits limits, boolean clear) throws IOException {
        return read(file, limits, clear, true);
    }

    static class ImportIssue extends IOException {
        final String diagnosticCode;
        ImportIssue(String diagnosticCode,String message) { super(message); this.diagnosticCode=diagnosticCode; }
    }

    /** Do not expose arbitrary parser errors, file paths or third-party metadata to a user-facing overlay. */
    static String visibleProblem(Throwable error) {
        for (int i = 0; i < 12 && error != null; i++, error = error.getCause())
            if (error instanceof ImportIssue issue) return issue.getMessage();
        return null;
    }

    /** Never emit a filename, block id, invalid property value, exception message or size. */
    static String diagnosticReason(Throwable error,String fallback){
        var limit=LitematicReader.reportedLimit(error);
        if(limit!=null)return switch(limit.kind()){
            case COMPRESSED -> "compressed_limit"; case NBT -> "nbt_limit"; case CELLS -> "cell_limit";
            case REGIONS -> "region_limit"; case PALETTE -> "palette_limit"; case AXIS -> "axis_limit";
        };
        for(int i=0;i<12&&error!=null;i++,error=error.getCause()){
            if(error instanceof ImportIssue issue)return issue.diagnosticCode;
            if(error instanceof java.util.concurrent.RejectedExecutionException)return "import_busy";
        }
        return fallback;
    }

    /** Decode full (including explicit air) only when the declared volume is small enough to retain.
     * Large catalogues keep the existing solids-only memory behaviour. The proper parser still validates every field. */
    static RealtyImportCache.Parsed readCacheableSummary(Path file,RealtyLimits limits)throws IOException {
        String filename=file.getFileName().toString();int dot=filename.lastIndexOf('.');
        if(dot<1)throw new IOException("Missing schematic file extension");
        String ext=filename.substring(dot).toLowerCase(Locale.ROOT),fallback=filename.substring(0,dot);
        if(!java.util.Set.of(".litematic",".nbt",".schem",".schematic").contains(ext))
            throw new IOException("Unsupported schematic file extension");
        // Raw Litematica NBT and gzip exports use the identical file, NBT and cell budgets.
        var root=LitematicReader.readNbt(file,limits,ext.equals(".nbt")||ext.equals(".litematic"));
        boolean full=false;
        try {
            if(ext.equals(".litematic")){
                long total=0;var regions=compound(root,"Regions");
                for(String id:regions.getAllKeys()){
                    var size=compound(compound(regions,id),"Size");
                    total=Math.addExact(total,volume(new int[]{integer(size,"x"),integer(size,"y"),integer(size,"z")}));
                    if(total>RealtyImportCache.ENTRY_CELLS)break;
                }
                full=total>0&&total<=RealtyImportCache.ENTRY_CELLS;
            }else{
                var inner=root.contains("Schematic")?compound(root,"Schematic"):root;
                full=volume(ext.equals(".nbt")?listPoint(root,"size"):dimensions(inner))<=RealtyImportCache.ENTRY_CELLS;
            }
        }catch(IOException|ArithmeticException invalid){/* validation below owns the actual error */}
        var bp=switch(ext){
            case ".litematic" -> LitematicReader.readBlueprint(root,fallback,full,limits,true);
            case ".nbt" -> vanilla(root,fallback,full,limits,true);
            case ".schem" -> sponge(root,fallback,full,limits,true);
            default -> classic(root,fallback,full,limits,true);
        };
        return new RealtyImportCache.Parsed(bp,RealtyQuote.catalogMaterials(bp),full);
    }
    private static long volume(int[] dims){
        long n=1;
        for(int x:dims){long a=Math.abs((long)x);if(a==0||a>RealtyImportCache.ENTRY_CELLS)return Long.MAX_VALUE;
            n=Math.multiplyExact(n,a);if(n>RealtyImportCache.ENTRY_CELLS)return Long.MAX_VALUE;}
        return n;
    }

    private static LitematicReader.Blueprint read(Path file, RealtyLimits limits, boolean clear, boolean centered) throws IOException {
        String filename = file.getFileName() == null ? "" : file.getFileName().toString();
        int lastDot = filename.lastIndexOf('.');
        if (lastDot < 1) throw new IOException("Missing schematic file extension");
        String fallback = filename.substring(0, lastDot);
        return switch (filename.substring(lastDot).toLowerCase(Locale.ROOT)) {
            case ".litematic" -> LitematicReader.readBlueprint(file, clear, limits, centered);
            case ".nbt" -> vanilla(LitematicReader.readNbt(file, limits, true), fallback, clear, limits, centered);
            case ".schem" -> sponge(LitematicReader.readNbt(file, limits, false), fallback, clear, limits, centered);
            case ".schematic" -> classic(LitematicReader.readNbt(file, limits, false), fallback, clear, limits, centered);
            default -> throw new IOException("Unsupported schematic file extension");
        };
    }

    private static void dataVersion(CompoundTag root) throws IOException {
        int version = integer(root, "DataVersion");
        if (version <= 0) throw new IOException("Invalid schematic data version");
        if (version > Math.max(SharedConstants.WORLD_VERSION, TESTED_NEIGHBOR_VERSION))
            throw new ImportIssue("newer_data_version","Schematic uses newer Minecraft data: " + version + ".");
    }

    private static Grid importGrid(int[] offset, int[] size, RealtyLimits limits, boolean centered) throws IOException {
        // Positive dimensions are validated by gridVolume. Use long before subtracting for malformed input.
        if (centered) offset = new int[] { (int)(-((long)size[0] - 1) / 2), 0, (int)(-((long)size[2] - 1) / 2) };
        return new Grid(offset, size, limits);
    }

    private record Grid(int x, int y, int z, int w, int h, int d, int slots) {
        Grid(int[] origin, int[] size, RealtyLimits limits) throws IOException {
            this(origin[0], origin[1], origin[2], size[0], size[1], size[2],
                    LitematicReader.gridVolume(origin[0], origin[1], origin[2], size[0], size[1], size[2], limits));
        }
        LitematicReader.Blueprint pack(String name, boolean clear, RealtyLimits limits, BlockState[] states,
                                      LitematicReader.SlotReader reader) throws IOException {
            return LitematicReader.packSingleGrid(name, x, y, z, w, h, d, clear, limits, states, reader);
        }
        LitematicReader.Blueprint pack(String name, boolean clear, RealtyLimits limits, BlockState[] states, net.minecraft.resources.ResourceLocation[] missing,LitematicReader.SlotReader reader) throws IOException {
            return LitematicReader.packSingleGrid(name,x,y,z,w,h,d,clear,limits,states,missing,reader);
        }
    }

    /** Sparse vanilla structures store explicit entries only. Missing slots are never clearing air. */
    private static final class StructureSlots implements LitematicReader.SlotReader {
        final long[] sparse;
        final int[] dense;
        int written, cursor;
        StructureSlots(int slots, int entries) {
            // Ordered entries cost eight bytes each. Dense structures keep their original four-byte grid.
            boolean useSparse = (long) entries * 4 < slots;
            sparse = useSparse ? new long[entries] : null;
            dense = useSparse ? null : new int[slots];
        }
        void put(int slot, int id) throws IOException {
            if (dense == null) { sparse[written++] = ((long)slot << 32) | (id & 0xffffffffL); return; }
            if (dense[slot] != 0) throw new IOException("Duplicate structure block position");
            dense[slot] = id + 1;
        }
        void seal() throws IOException {
            if (sparse == null) return;
            java.util.Arrays.sort(sparse);
            for (int i=1;i<sparse.length;i++)
                if ((sparse[i] >>> 32) == (sparse[i-1] >>> 32))
                    throw new IOException("Duplicate structure block position");
        }
        public int nextIndex(int from, int end) {
            return sparse == null ? from : cursor == sparse.length ? end : (int)(sparse[cursor] >>> 32);
        }
        public int next(int slot) { return sparse == null ? dense[slot] - 1 : (int)sparse[cursor++]; }
    }

    private static LitematicReader.Blueprint vanilla(CompoundTag root, String fallback, boolean clear, RealtyLimits limits, boolean centered)
            throws IOException {
        dataVersion(root);
        var grid = importGrid(new int[3], listPoint(root, "size"), limits, centered);
        ListTag palette;
        if (root.contains("palettes")) {
            if (root.contains("palette")) throw new IOException("Ambiguous structure palette");
            var alternatives = checkedList(root, "palettes", Tag.TAG_LIST);
            if (alternatives.isEmpty()) throw new IOException("Missing structure palette");
            // Vanilla multiple palettes are selectable variants, not different grids. Use its first variant consistently.
            if (!(alternatives.get(0) instanceof ListTag first) || first.getElementType() != Tag.TAG_COMPOUND)
                throw new IOException("Invalid structure palette");
            palette = first;
        } else {
            palette = checkedList(root, "palette", Tag.TAG_COMPOUND);
        }
        paletteSize(palette.size());
        var states = new BlockState[palette.size()];
        var missing = new net.minecraft.resources.ResourceLocation[states.length];
        var blocks = checkedList(root, "blocks", Tag.TAG_COMPOUND);
        if (blocks.size() > grid.slots()) throw new IOException("Too many structure block entries");
        var cells = new StructureSlots(grid.slots(), blocks.size());
        for (int i = 0; i < blocks.size(); i++) {
            var block = blocks.getCompound(i);
            int[] p = listPoint(block, "pos");
            if (p[0] < 0 || p[0] >= grid.w() || p[1] < 0 || p[1] >= grid.h()
                    || p[2] < 0 || p[2] >= grid.d()) throw new IOException("Structure block is outside its size");
            int id = integer(block, "state");
            if (id < 0 || id >= states.length) throw new IOException("Invalid structure palette index");
            int index = (p[1] * grid.d() + p[2]) * grid.w() + p[0];
            cells.put(index, id);
            if (states[id] == null && missing[id] == null) {
                try { states[id] = LitematicReader.blockState(palette.getCompound(id)); }
                catch (LitematicReader.UnknownBlock unavailable) { missing[id] = unavailable.id; }
            }
        }
        cells.seal();
        return grid.pack(fallback, clear, limits, states, missing, cells).withAuthor(SchematicAuthor.vanilla(root));
    }

    private static LitematicReader.Blueprint sponge(CompoundTag container, String fallback, boolean clear, RealtyLimits limits, boolean centered)
            throws IOException {
        boolean nested = container.contains("Schematic");
        if (nested && container.contains("Version")) throw new IOException("Ambiguous Sponge schematic root");
        var root = nested ? compound(container, "Schematic") : container;
        int version = integer(root, "Version");
        if (version != 2 && version != 3) throw new ImportIssue("unsupported_sponge_version","Unsupported Sponge schematic version: " + version + ".");
        dataVersion(root);
        int[] offset = root.contains("Offset") ? intArrayPoint(root, "Offset") : new int[3];
        var grid = importGrid(offset, dimensions(root), limits, centered);
        var blockData = version == 3 ? compound(root, "Blocks") : root;
        var palette = compound(blockData, "Palette");
        int paletteSize = palette.getAllKeys().size();
        paletteSize(paletteSize);
        // A dense zero-based palette is recommended by Sponge, not required. Keep our
        // existing index ceiling; never allocate using a file-supplied PaletteMax alone.
        int limit = version == 2 && root.contains("PaletteMax")
                ? integer(root, "PaletteMax") : LitematicReader.MAX_PALETTE;
        if (limit <= 0) throw new IOException("Invalid Sponge PaletteMax");
        int span = 0;
        for (String key : palette.getAllKeys()) {
            int id = palette.contains(key, Tag.TAG_INT) ? palette.getInt(key) : -1;
            if (id < 0 || id >= limit || id >= LitematicReader.MAX_PALETTE)
                throw new IOException("Invalid Sponge schematic palette index");
            span = Math.max(span, id + 1);
        }
        String[] ids = new String[span];
        for (String key : palette.getAllKeys()) {
            int id = palette.getInt(key);
            if (ids[id] != null) throw new IOException("Invalid Sponge schematic palette");
            ids[id] = key;
        }
        var encoded = bytes(blockData, version == 3 ? "Data" : "BlockData");
        int[] offsetInData = {0};
        var states = new BlockState[ids.length];
        var missing = new net.minecraft.resources.ResourceLocation[states.length];
        var blueprint = grid.pack(name(root, fallback), clear, limits, states, missing, i -> {
            int index = varint(encoded, offsetInData);
            if (index >= ids.length || ids[index] == null) throw new IOException("Invalid Sponge schematic palette index");
            if (states[index] == null && missing[index] == null) {
                try { states[index] = LitematicReader.blockState(stateTag(ids[index])); }
                catch (LitematicReader.UnknownBlock unavailable) { missing[index] = unavailable.id; }
            }
            return index;
        });
        if (offsetInData[0] != encoded.length) throw new IOException("Unexpected Sponge block grid data");
        return blueprint.withAuthor(SchematicAuthor.metadata(root));
    }

    private static int varint(byte[] bytes, int[] offset) throws IOException {
        int value = 0;
        // The largest permitted palette ID is 65535: more than three bytes cannot be valid.
        for (int shift = 0; shift <= 14; shift += 7) {
            if (offset[0] == bytes.length) throw new IOException("Truncated Sponge block grid");
            int next = bytes[offset[0]++] & 255;
            value |= (next & 127) << shift;
            if ((next & 128) == 0) {
                if (shift != 0 && next == 0) throw new IOException("Noncanonical Sponge block index");
                return value;
            }
        }
        throw new IOException("Invalid Sponge block index encoding");
    }

    private static CompoundTag stateTag(String descriptor) throws IOException {
        if (descriptor == null || descriptor.isEmpty() || descriptor.length() > 2_048)
            throw new IOException("Invalid Sponge block state");
        var tag = new CompoundTag();
        int open = descriptor.indexOf('[');
        if (open < 0) {
            tag.putString("Name", descriptor);
            return tag;
        }
        if (open == 0 || !descriptor.endsWith("]")) throw new IOException("Invalid Sponge block state");
        tag.putString("Name", descriptor.substring(0, open));
        if (open + 2 == descriptor.length()) return tag; // Empty property list: use default state.
        var properties = new CompoundTag();
        for (String pair : descriptor.substring(open + 1, descriptor.length() - 1).split(",", -1)) {
            int equals = pair.indexOf('=');
            if (equals <= 0 || equals == pair.length() - 1 || pair.indexOf('=', equals + 1) >= 0)
                throw new IOException("Invalid Sponge block property");
            String key = pair.substring(0, equals);
            if (properties.contains(key)) throw new IOException("Duplicate Sponge block property");
            properties.putString(key, pair.substring(equals + 1));
        }
        tag.put("Properties", properties);
        return tag;
    }

    private static LitematicReader.Blueprint classic(CompoundTag container, String fallback, boolean clear, RealtyLimits limits, boolean centered)
            throws IOException {
        boolean nested = container.contains("Schematic");
        if (nested && (container.contains("Materials") || container.contains("Width")))
            throw new IOException("Ambiguous MCEdit schematic root");
        var root = nested ? compound(container, "Schematic") : container;
        if (!"Alpha".equals(root.getString("Materials")))
            throw new ImportIssue("unsupported_mcedit_format","Only Java MCEdit Alpha schematic files are supported.");
        if (root.contains("DataVersion")) dataVersion(root);
        // A modded numeric remap has no portable semantics; never interpret its indexes as vanilla.
        if (root.contains("SchematicaMapping") || root.contains("BlockIDs") || root.contains("BlockIDsMap")
                || root.contains("Add")) throw new ImportIssue("unsupported_mcedit_mapping","This MCEdit schematic uses an unsupported custom block mapping.");
        int[] offset = new int[3];
        if (root.contains("WEOffsetX") || root.contains("WEOffsetY") || root.contains("WEOffsetZ"))
            offset = new int[] { integer(root, "WEOffsetX"), integer(root, "WEOffsetY"), integer(root, "WEOffsetZ") };
        var grid = importGrid(offset, dimensions(root), limits, centered);
        var blocks = bytes(root, "Blocks");
        var meta = bytes(root, "Data");
        var high = root.contains("AddBlocks") ? bytes(root, "AddBlocks") : null;
        if (blocks.length != grid.slots() || meta.length != grid.slots()
                || high != null && high.length != (grid.slots() + 1) / 2)
            throw new IOException("Invalid MCEdit schematic grid length");
        byte[] pots = legacyFlowerPots(root, grid, blocks, high);
        LegacyPlant[] plants = pots == null ? null : LegacyPlant.values();
        int numericStates = 4096 * 16; // maximum 12-bit block ID plus 4-bit data
        var states = new BlockState[numericStates + (plants == null ? 0 : plants.length)];
        int emptyPot = LEGACY_FLOWER_POT_ID << 4;
        states[emptyPot] = Blocks.FLOWER_POT.defaultBlockState();
        if (plants != null) {
            for (int i = 0; i < plants.length; i++) states[numericStates + i] = plants[i].block.defaultBlockState();
        }
        return grid.pack(fallback, clear, limits, states, i -> {
            int id = legacyId(blocks, high, i);
            int data = meta[i] & 255;
            if (data > 15) throw new IOException("Invalid MCEdit schematic metadata");
            // The generic legacy state table uses cactus as a placeholder, not pot contents.
            if (id == LEGACY_FLOWER_POT_ID)
                return pots != null && pots[i] != 0 ? numericStates + pots[i] - 1 : emptyPot;
            int key = (id << 4) | data;
            if (states[key] == null) {
                var old = BlockStateData.getTag(key).convert(NbtOps.INSTANCE);
                if (id != 0 && "minecraft:air".equals(old.get("Name").asString("")))
                    throw new ImportIssue("unknown_mcedit_block","Unknown MCEdit block ID " + id + " with data " + data + ".");
                var updated = DataFixers.getDataFixer().update(References.BLOCK_STATE, old,
                        FLATTENED_BLOCK_STATE_VERSION, SharedConstants.WORLD_VERSION).getValue();
                if (!(updated instanceof CompoundTag tag)) throw new IOException("Invalid legacy block state");
                states[key] = LitematicReader.blockState(tag);
            }
            return key;
        }).withAuthor(SchematicAuthor.classic(root));
    }


    /**
     * Pre-flattening flower pots recorded the plant as legacy block ID and metadata.
     * Decode only this vanilla appearance into a modern potted state; do not copy any block entity.
     */
    private static byte[] legacyFlowerPots(CompoundTag root, Grid grid, byte[] blocks, byte[] high) {
        if (!root.contains("TileEntities", Tag.TAG_LIST)) return null;
        var tiles = root.getList("TileEntities", Tag.TAG_COMPOUND);
        if (tiles.size() > grid.slots()) return null;
        byte[] pots = null;
        for (int i = 0; i < tiles.size(); i++) {
            var tile = tiles.getCompound(i);
            String kind = tile.getString("id");
            if (!kind.equals("FlowerPot") && !kind.equals("minecraft:flower_pot")) continue;
            if (!tile.contains("x", Tag.TAG_INT) || !tile.contains("y", Tag.TAG_INT) || !tile.contains("z", Tag.TAG_INT))
                continue;
            int x = tile.getInt("x"), y = tile.getInt("y"), z = tile.getInt("z");
            if (x < 0 || x >= grid.w() || y < 0 || y >= grid.h() || z < 0 || z >= grid.d()) continue;
            int slot = (y * grid.d() + z) * grid.w() + x;
            if (legacyId(blocks, high, slot) != LEGACY_FLOWER_POT_ID) continue;
            LegacyPlant plant = LegacyPlant.read(tile);
            if (plant == null) continue;
            if (pots == null) pots = new byte[grid.slots()];
            if (pots[slot] == 0) pots[slot] = (byte) (plant.ordinal() + 1);
        }
        return pots;
    }

    private static int legacyId(byte[] blocks, byte[] high, int slot) {
        int id = blocks[slot] & 255;
        return high == null ? id : id | (((high[slot >>> 1] >>> ((slot & 1) * 4)) & 15) << 8);
    }

    private enum LegacyPlant {
        OAK(Blocks.POTTED_OAK_SAPLING), SPRUCE(Blocks.POTTED_SPRUCE_SAPLING), BIRCH(Blocks.POTTED_BIRCH_SAPLING),
        JUNGLE(Blocks.POTTED_JUNGLE_SAPLING), ACACIA(Blocks.POTTED_ACACIA_SAPLING), DARK_OAK(Blocks.POTTED_DARK_OAK_SAPLING),
        POPPY(Blocks.POTTED_POPPY), BLUE_ORCHID(Blocks.POTTED_BLUE_ORCHID), ALLIUM(Blocks.POTTED_ALLIUM),
        AZURE_BLUET(Blocks.POTTED_AZURE_BLUET), RED_TULIP(Blocks.POTTED_RED_TULIP), ORANGE_TULIP(Blocks.POTTED_ORANGE_TULIP),
        WHITE_TULIP(Blocks.POTTED_WHITE_TULIP), PINK_TULIP(Blocks.POTTED_PINK_TULIP), OXEYE_DAISY(Blocks.POTTED_OXEYE_DAISY),
        FERN(Blocks.POTTED_FERN), DEAD_BUSH(Blocks.POTTED_DEAD_BUSH), DANDELION(Blocks.POTTED_DANDELION),
        BROWN_MUSHROOM(Blocks.POTTED_BROWN_MUSHROOM), RED_MUSHROOM(Blocks.POTTED_RED_MUSHROOM), CACTUS(Blocks.POTTED_CACTUS);

        private final Block block;
        LegacyPlant(Block block) { this.block = block; }

        static LegacyPlant read(CompoundTag tile) {
            // Vanilla wrote Item as a legacy name or a small integer and Data as an integer.
            int item;
            if (tile.contains("Item", Tag.TAG_STRING)) {
                item = switch (tile.getString("Item")) {
                    case "minecraft:sapling" -> 6;
                    case "minecraft:tallgrass" -> 31;
                    case "minecraft:deadbush" -> 32;
                    case "minecraft:yellow_flower" -> 37;
                    case "minecraft:red_flower" -> 38;
                    case "minecraft:brown_mushroom" -> 39;
                    case "minecraft:red_mushroom" -> 40;
                    case "minecraft:cactus" -> 81;
                    default -> -1;
                };
            } else if (isLegacyInt(tile, "Item")) {
                item = tile.getInt("Item");
            } else return null;
            if (item < 0 || item > 255 || (tile.contains("Data") && !isLegacyInt(tile, "Data"))) return null;
            int data = tile.getInt("Data");
            if (data < 0 || data > 15) return null;
            return switch (item) {
                case 6 -> switch (data) {
                    case 0 -> OAK;
                    case 1 -> SPRUCE;
                    case 2 -> BIRCH;
                    case 3 -> JUNGLE;
                    case 4 -> ACACIA;
                    case 5 -> DARK_OAK;
                    default -> null;
                };
                case 31 -> data == 2 ? FERN : null;
                case 32 -> data == 0 ? DEAD_BUSH : null;
                case 37 -> data == 0 ? DANDELION : null;
                case 38 -> switch (data) {
                    case 0 -> POPPY;
                    case 1 -> BLUE_ORCHID;
                    case 2 -> ALLIUM;
                    case 3 -> AZURE_BLUET;
                    case 4 -> RED_TULIP;
                    case 5 -> ORANGE_TULIP;
                    case 6 -> WHITE_TULIP;
                    case 7 -> PINK_TULIP;
                    case 8 -> OXEYE_DAISY;
                    default -> null;
                };
                case 39 -> data == 0 ? BROWN_MUSHROOM : null;
                case 40 -> data == 0 ? RED_MUSHROOM : null;
                case 81 -> data == 0 ? CACTUS : null;
                default -> null;
            };
        }

        private static boolean isLegacyInt(CompoundTag tag, String key) {
            return tag.contains(key, Tag.TAG_BYTE) || tag.contains(key, Tag.TAG_SHORT) || tag.contains(key, Tag.TAG_INT);
        }
    }

    private static int[] dimensions(CompoundTag root) throws IOException {
        return new int[] { unsignedShort(root, "Width"), unsignedShort(root, "Height"), unsignedShort(root, "Length") };
    }
    private static int unsignedShort(CompoundTag root, String key) throws IOException {
        if (!root.contains(key, Tag.TAG_SHORT)) throw new IOException("Invalid schematic dimension: " + key);
        return Short.toUnsignedInt(root.getShort(key));
    }
    private static int[] intArrayPoint(CompoundTag root, String key) throws IOException {
        if (!root.contains(key, Tag.TAG_INT_ARRAY)) throw new IOException("Invalid schematic coordinate: " + key);
        int[] point = root.getIntArray(key);
        if (point.length != 3) throw new IOException("Invalid schematic coordinate array length");
        return point;
    }
    private static int[] listPoint(CompoundTag root, String key) throws IOException {
        var list = checkedList(root, key, Tag.TAG_INT);
        if (list.size() != 3) throw new IOException("Invalid structure coordinate size: " + key);
        return new int[] { list.getInt(0), list.getInt(1), list.getInt(2) };
    }
    private static ListTag checkedList(CompoundTag root, String key, int elementType) throws IOException {
        if (!root.contains(key, Tag.TAG_LIST)) throw new IOException("Missing schematic list: " + key);
        var list = (ListTag) root.get(key);
        if (!list.isEmpty() && list.getElementType() != elementType)
            throw new IOException("Invalid schematic list: " + key);
        return list;
    }
    private static byte[] bytes(CompoundTag source, String key) throws IOException {
        if (!source.contains(key, Tag.TAG_BYTE_ARRAY)) throw new IOException("Missing schematic block grid: " + key);
        return source.getByteArray(key);
    }
    private static void paletteSize(int size) throws IOException {
        if (size <= 0) throw new IOException("Missing schematic block palette");
        if (size > LitematicReader.MAX_PALETTE) throw new TooLarge(Limit.PALETTE, "Schematic palette is too large");
    }
    private static String name(CompoundTag root, String fallback) {
        String supplied = LitematicReader.displayName(root.getCompound("Metadata").getString("Name"));
        return supplied.isBlank() || "unnamed".equalsIgnoreCase(supplied) ? fallback : supplied;
    }
}
