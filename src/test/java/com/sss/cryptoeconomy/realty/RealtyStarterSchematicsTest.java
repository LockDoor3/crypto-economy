package com.sss.cryptoeconomy.realty;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.*;
import java.util.Arrays;
import java.util.Comparator;

/** Standalone fixture: no Minecraft installation, registry, world, or shipped files are required. */
public final class RealtyStarterSchematicsTest {
    private static final String A = "Average house.schem", B = "Barn house.schem", C = "Hitech house.schem";
    private static byte[] data(String name) { return ("test starter " + name).getBytes(java.nio.charset.StandardCharsets.UTF_8); }
    private static final RealtyStarterSchematics.Resources FIXTURE = name -> new ByteArrayInputStream(data(name));
    private static Path catalog(Path game) { return game.resolve("schematics/crypto_economy"); }
    private static void equal(Path p, byte[] bytes) throws IOException {
        check(Arrays.equals(Files.readAllBytes(p), bytes), "unexpected content for " + p);
    }
    private static void check(boolean yes, String why) { if (!yes) throw new AssertionError(why); }
    private static void install(Path p) throws IOException { RealtyStarterSchematics.install(p, FIXTURE); }

    public static void main(String[] args) throws Exception {
        Path temp = Files.createTempDirectory("eco-starter-test-").toRealPath();
        try {
            // Exercise the same native FML archive API used in production, including spaces in archive and entry paths.
            Path archive=temp.resolve("packaged starter resources.jar");
            try(var zip=new java.util.zip.ZipOutputStream(Files.newOutputStream(archive))){
                for(String name:RealtyStarterSchematics.FILES){zip.putNextEntry(new java.util.zip.ZipEntry(RealtyStarterSchematics.RESOURCE_ROOT.substring(1)+name));zip.write(data(name));zip.closeEntry();}
            }
            Path packaged=Files.createDirectory(temp.resolve("packaged game with spaces"));
            try(var contents=net.neoforged.fml.jarcontents.JarContents.ofPath(archive)){
                RealtyStarterSchematics.install(packaged,contents);
                for(String name:RealtyStarterSchematics.FILES)equal(catalog(packaged).resolve(name),data(name));
                RealtyStarterSchematics.install(packaged,contents);
                check(fileCount(catalog(packaged))==3,"packaged starter duplication");
            }
            if(args.length>0){
                Path actual=Path.of(args[0]);Path actualGame=Files.createDirectory(temp.resolve("actual packaged game"));
                try(var contents=net.neoforged.fml.jarcontents.JarContents.ofPath(actual);var zip=new java.util.zip.ZipFile(actual.toFile())){
                    RealtyStarterSchematics.install(actualGame,contents);
                    for(String name:RealtyStarterSchematics.FILES)try(var input=zip.getInputStream(zip.getEntry(RealtyStarterSchematics.RESOURCE_ROOT.substring(1)+name))){equal(catalog(actualGame).resolve(name),input.readAllBytes());}
                    check(fileCount(catalog(actualGame))==3,"actual archive must seed all three resources");
                }
            }
            Path clean = Files.createDirectory(temp.resolve("clean"));
            install(clean);
            for (String name : RealtyStarterSchematics.FILES) equal(catalog(clean).resolve(name), data(name));
            install(clean);
            check(fileCount(catalog(clean)) == 3, "repeat duplicated starters");
            Files.delete(catalog(clean).resolve(B));
            Files.write(catalog(clean).resolve(A), new byte[]{42});
            install(clean);
            check(!Files.exists(catalog(clean).resolve(B)), "deleted starter respawned");
            equal(catalog(clean).resolve(A), new byte[]{42});
            Files.delete(catalog(clean).resolve(A));
            Files.delete(catalog(clean).resolve(C));
            Files.delete(catalog(clean));
            install(clean);
            check(fileCount(catalog(clean)) == 0, "deleted catalog respawned starters");

            Path upgraded = Files.createDirectory(temp.resolve("upgrade"));
            Files.createDirectories(catalog(upgraded));
            Files.write(catalog(upgraded).resolve(A), new byte[]{7});
            Files.write(catalog(upgraded).resolve("Renamed house.schem"), data(B));
            Files.write(catalog(upgraded).resolve("Personal build.schem"), new byte[]{8});
            install(upgraded);
            equal(catalog(upgraded).resolve(A), new byte[]{7});
            equal(catalog(upgraded).resolve("Renamed house.schem"), data(B));
            equal(catalog(upgraded).resolve("Personal build.schem"), new byte[]{8});
            equal(catalog(upgraded).resolve(C), data(C));
            check(!Files.exists(catalog(upgraded).resolve(B)), "renamed starter duplicated");
            Files.delete(catalog(upgraded).resolve("Renamed house.schem"));
            Files.delete(catalog(upgraded).resolve(A));
            install(upgraded);
            check(!Files.exists(catalog(upgraded).resolve(B)) && !Files.exists(catalog(upgraded).resolve(A)),
                    "a handled existing/renamed starter respawned");

            Path variant = Files.createDirectory(temp.resolve("case"));
            Files.createDirectories(catalog(variant));
            Files.write(catalog(variant).resolve(A.toLowerCase(java.util.Locale.ROOT)), new byte[]{5});
            install(variant);
            equal(catalog(variant).resolve(A.toLowerCase(java.util.Locale.ROOT)), new byte[]{5});
            check(fileCount(catalog(variant)) == 3, "case-variant duplicate created");

            Path missing = Files.createDirectory(temp.resolve("missing"));
            try {
                RealtyStarterSchematics.install(missing, name -> name.equals(B) ? null : FIXTURE.open(name));
                throw new AssertionError("missing resource not reported");
            } catch (IOException expected) {}
            check(!Files.exists(catalog(missing).resolve(B)), "missing resource produced a bogus file");
            install(missing);
            equal(catalog(missing).resolve(B), data(B));
            check(fileCount(catalog(missing)) == 3, "missing resource did not recover cleanly");

            Path blocked = Files.createDirectory(temp.resolve("blocked"));
            Files.write(blocked.resolve("schematics"), new byte[]{99});
            try { install(blocked); throw new AssertionError("ordinary parent file accepted"); }
            catch (IOException expected) {}
            equal(blocked.resolve("schematics"), new byte[]{99});

            Path outsider = Files.createDirectory(temp.resolve("outside"));
            Path redirected = Files.createDirectory(temp.resolve("redirected"));
            boolean symlinkAvailable=true;
            try { Files.createSymbolicLink(redirected.resolve("schematics"), outsider); }
            catch (IOException | UnsupportedOperationException | SecurityException unsupported) { symlinkAvailable=false; }
            if (symlinkAvailable) {
                try { install(redirected); throw new AssertionError("redirected catalog accepted"); }
                catch (IOException expected) {}
                check(fileCount(outsider) == 0, "starter escaped catalog through symlink");
                Path receiptRedirect = Files.createDirectory(temp.resolve("receipt-redirect"));
                Files.createSymbolicLink(receiptRedirect.resolve("config"), outsider);
                try { install(receiptRedirect); throw new AssertionError("redirected receipt accepted"); }
                catch (IOException expected) {}
                check(fileCount(outsider) == 0, "receipt escaped through symlink");
                Path symlinkTarget=Files.createDirectory(temp.resolve("target-link"));
                Files.createDirectories(catalog(symlinkTarget));
                Path protectedFile=outsider.resolve("protected.txt"); Files.write(protectedFile,new byte[]{77});
                Files.createSymbolicLink(catalog(symlinkTarget).resolve(A),protectedFile);
                install(symlinkTarget);
                equal(protectedFile,new byte[]{77});
                check(Files.isSymbolicLink(catalog(symlinkTarget).resolve(A)),"same-name symbolic link was replaced");
            }
            System.out.println("Starter catalog checks passed (symlinks tested: " + symlinkAvailable + ")");
        } finally {
            try (var all = Files.walk(temp)) {
                for (Path path : all.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }
    private static long fileCount(Path p) throws IOException {
        try (var files = Files.list(p)) { return files.count(); }
    }
}