package com.sss.cryptoexchange.economy;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Objects;
import java.util.UUID;

/** Read-only recovery of historical EMC transaction markers. */
final class EmcCheckpoint {
    private static final String MARKER = "projecte_crypto_emc_transaction";

    private EmcCheckpoint() {}

    /** Resolve the same marker the player's next save will carry, including the integrated host. */
    static UUID restore(ServerPlayer player, Path directory, UUID committed, UUID pending) throws IOException {
        UUID loaded = liveMarker(player);
        if (Objects.equals(loaded, pending) && pending != null) {
            return loaded;
        }
        if (pending != null || !Objects.equals(loaded, committed)) {
            Path primary = directory.resolve(player.getUUID() + ".dat");
            CompoundTag checkpoint = read(primary);
            boolean backup = checkpoint == null;
            if (checkpoint == null) {
                checkpoint = read(directory.resolve(player.getUUID() + ".dat_old"));
            }
            if (checkpoint != null) {
                UUID stored = diskMarker(checkpoint);
                boolean nativeSaveInterrupted = backup && !player.level().getServer().isSingleplayerOwner(new net.minecraft.server.players.NameAndId(player.getGameProfile()))
                        && Objects.equals(stored, committed);
                if ((pending != null && pending.equals(stored))
                        || (!Objects.equals(loaded, committed) && Objects.equals(stored, committed))
                        || nativeSaveInterrupted) {
                    if (!com.sss.cryptoeconomy.PortNbt.hasUuid(checkpoint,"UUID") || !player.getUUID().equals(com.sss.cryptoeconomy.PortNbt.uuid(checkpoint,"UUID"))) {
                        throw new IOException("EMC checkpoint belongs to another player");
                    }
                    // Recover using the same native player data fixer as Minecraft before applying older NBT.
                    int version = net.minecraft.nbt.NbtUtils.getDataVersion(checkpoint, -1);
                    if (version > net.minecraft.SharedConstants.getCurrentVersion().dataVersion().version())
                        throw new IOException("Checkpoint is from a newer Minecraft version");
                    CompoundTag fixed = net.minecraft.util.datafix.DataFixTypes.PLAYER.updateToCurrentVersion(
                            player.level().getServer().getFixerUpper(), checkpoint, version);
                    if (!player.getUUID().equals(com.sss.cryptoeconomy.PortNbt.uuid(fixed, "UUID")))
                        throw new IOException("Player identity changed during checkpoint migration");
                    if (!Objects.equals(stored, diskMarker(fixed)))
                        throw new IOException("Transaction marker changed during checkpoint migration");
                    var reporter = new net.minecraft.util.ProblemReporter.Collector();
                    player.load(net.minecraft.world.level.storage.TagValueInput.create(reporter, player.registryAccess(), fixed));
                    if (!reporter.isEmpty() || !Objects.equals(stored, liveMarker(player)))
                        throw new IOException("Cannot safely restore the complete player checkpoint");
                    return stored;
                }
                if (stored != null && !stored.equals(committed) && !stored.equals(pending)) {
                    throw new IOException("Unexpected EMC marker in player checkpoint");
                }
            }
        }
        if (!Objects.equals(loaded, committed)) {
            throw new IOException("EMC checkpoint missing or from another journal");
        }
        return loaded;
    }

    static void preserveMarker(Player original, Player replacement) {
        UUID marker = liveMarker(original);
        if (marker != null) {
            setMarker(replacement, marker);
        }
    }

    private static CompoundTag read(Path file) throws IOException {
        try (var input = Files.newInputStream(file)) {
            return NbtIo.readCompressed(input, NbtAccounter.unlimitedHeap());
        } catch (NoSuchFileException missing) {
            return null;
        }
    }

    private static UUID liveMarker(Player player) {
        return marker(player.getPersistentData().getCompoundOrEmpty(Player.PERSISTED_NBT_TAG));
    }

    static UUID diskMarker(CompoundTag player) {
        return marker(player.getCompoundOrEmpty("NeoForgeData").getCompoundOrEmpty(Player.PERSISTED_NBT_TAG));
    }

    private static UUID marker(CompoundTag tag) {
        return com.sss.cryptoeconomy.PortNbt.hasUuid(tag,MARKER) ? com.sss.cryptoeconomy.PortNbt.uuid(tag,MARKER) : null;
    }

    private static void setMarker(Player player, UUID transaction) {
        CompoundTag forgeData = player.getPersistentData();
        CompoundTag persistent = forgeData.getCompoundOrEmpty(Player.PERSISTED_NBT_TAG);
        if (transaction == null) {
            persistent.remove(MARKER);
        } else {
            com.sss.cryptoeconomy.PortNbt.putUuid(persistent,MARKER, transaction);
        }
        forgeData.put(Player.PERSISTED_NBT_TAG, persistent);
    }
}
