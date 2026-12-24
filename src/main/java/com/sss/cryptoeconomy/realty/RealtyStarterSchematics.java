package com.sss.cryptoeconomy.realty;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Installs the shipped starter catalog once per local game directory.
 * This is deliberately separate from schematic decoding and from world data:
 * the normal catalog/import path validates the copied files like any user file.
 */
final class RealtyStarterSchematics {
    static final String RESOURCE_ROOT = "/crypto_economy/starter_schematics/";
    static final List<String> FILES = List.of("Average house.schem", "Barn house.schem", "Hitech house.schem");
    private static final int MAX_BYTES = 8 * 1024 * 1024;
    private static final int MAX_DIRECTORY_ENTRIES = 4096;

    @FunctionalInterface interface Resources {
        InputStream open(String name) throws IOException;
    }
    private RealtyStarterSchematics() {}

    static void install(Path game) throws IOException {
        // FML 12's class resource lookup constructs a jar: URI with the raw entry name.
        // A space in a packaged .schem then triggers URISyntaxException before any stream opens.
        // Open the entry directly from the actual loaded mod contents, not through a URI.
        if(net.neoforged.fml.loading.FMLLoader.getCurrentOrNull()!=null){
            var mods=net.neoforged.fml.ModList.get();
            var file=mods==null?null:mods.getModFileById(com.sss.cryptoeconomy.CryptoEconomy.ID);
            if(file==null)throw new IOException("Starter schematic mod contents unavailable");
            install(game,file.getFile().getContents());
        }else{
            install(game, name -> RealtyStarterSchematics.class.getResourceAsStream(RESOURCE_ROOT + name));
        }
    }

    /** The loader owns its mod contents; close each entry stream, not the shared archive. */
    static void install(Path game,net.neoforged.fml.jarcontents.JarContents contents)throws IOException {
        install(game,name->contents.openFile(RESOURCE_ROOT.substring(1)+name));
    }

    /** Package-private injection point: tests exercise the very same startup installation. */
    static synchronized void install(Path game, Resources resources) throws IOException {
        Objects.requireNonNull(resources);
        Path root = game.toRealPath();
        if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Invalid game directory");
        Path catalog = directory(root, "schematics", "crypto_economy");
        Path receipts = directory(root, "config", "crypto_economy", "starter_schematics-v1");
        IOException failed = null;
        for (String name : FILES) {
            try {
                installOne(catalog, receipts, name, resources);
            } catch (IOException | SecurityException ex) {
                if (failed == null) failed = new IOException("Could not install some starter schematics");
                failed.addSuppressed(new IOException(name, ex));
            }
        }
        if (failed != null) throw failed;
    }

    private static void installOne(Path catalog, Path receipts, String name, Resources resources) throws IOException {
        checkDirectory(catalog);
        checkDirectory(receipts);
        Path target = catalog.resolve(name);
        Path receipt = receipts.resolve(name + ".installed");
        if (Files.exists(receipt, LinkOption.NOFOLLOW_LINKS)) {
            if (!Files.isRegularFile(receipt, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Invalid starter receipt");
            return;
        }
        // Never replace a same-name entry, including directories or symbolic links.
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            mark(receipts, receipt);
            return;
        }
        byte[] source;
        try (InputStream input = resources.open(name)) {
            if (input == null) throw new IOException("Starter resource is missing");
            source = input.readNBytes(MAX_BYTES + 1);
        }
        if (source.length == 0 || source.length > MAX_BYTES) throw new IOException("Invalid starter resource size");

        // A renamed byte-identical copy already fulfils the starter catalog.
        // Count and size gates bound startup costs even for a huge user catalog.
        if (alreadyPresent(catalog, name, source)) {
            mark(receipts, receipt);
            return;
        }
        checkDirectory(catalog);
        Path temporary = Files.createTempFile(catalog, ".eco-starter-", ".tmp");
        try {
            Files.write(temporary, source, StandardOpenOption.TRUNCATE_EXISTING, LinkOption.NOFOLLOW_LINKS);
            checkDirectory(catalog);
            // Creating a hard link publishes the complete file atomically, and unlike ATOMIC_MOVE
            // cannot overwrite a destination that appeared concurrently. No unsafe fallback.
            try {
                Files.createLink(target, temporary);
            } catch (FileAlreadyExistsException occupied) {
                // User or another client won the race; preserve their entry.
            } catch (UnsupportedOperationException ex) {
                throw new IOException("Atomic starter publication is not supported on this filesystem", ex);
            }
            mark(receipts, receipt);
        } finally {
            checkDirectory(catalog);
            Files.deleteIfExists(temporary);
        }
    }

    private static boolean alreadyPresent(Path catalog, String name, byte[] source) throws IOException {
        String lowercase = name.toLowerCase(Locale.ROOT);
        int candidates = 0;
        // Limit the total bytes read for comparison to 64 MiB if many same-size copies exist.
        long remaining = 64L * 1024 * 1024;
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(catalog)) {
            for (Path candidate : entries) {
                if (++candidates > MAX_DIRECTORY_ENTRIES) throw new IOException("Starter catalog is too large to safely deduplicate");
                String filename = candidate.getFileName().toString().toLowerCase(Locale.ROOT);
                if (filename.equals(lowercase)) return true;
                if (!filename.endsWith(".schem")) continue;
                var attributes = Files.readAttributes(candidate, java.nio.file.attribute.BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                if (!attributes.isRegularFile() || attributes.size() != source.length) continue;
                if (remaining < source.length) throw new IOException("Starter deduplication budget exceeded");
                remaining -= source.length;
                try (InputStream input = Files.newInputStream(candidate, LinkOption.NOFOLLOW_LINKS)) {
                    if (Arrays.equals(source, input.readNBytes(source.length + 1))) return true;
                }
            }
        }
        return false;
    }

    private static void mark(Path receipts, Path receipt) throws IOException {
        checkDirectory(receipts);
        try {
            // CREATE_NEW is atomic and refuses to follow or overwrite an existing entry.
            Files.createFile(receipt);
        } catch (FileAlreadyExistsException ex) {
            if (!Files.isRegularFile(receipt, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Invalid starter receipt", ex);
        }
    }

    private static Path directory(Path root, String... segments) throws IOException {
        Path parent = root;
        for (String segment : segments) {
            checkDirectory(parent);
            Path child = parent.resolve(segment);
            try {
                Files.createDirectory(child);
            } catch (FileAlreadyExistsException ignored) {
                // Existing links and files are refused below.
            }
            checkDirectory(child);
            parent = child;
        }
        return parent;
    }

    private static void checkDirectory(Path path) throws IOException {
        // Canonical equality also detects junctions/reparse redirections, not only POSIX symlinks.
        if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS) || !path.equals(path.toRealPath())) {
            throw new IOException("Unsafe starter catalog directory");
        }
    }
}