package com.sss.cryptoeconomy.realty;

import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import java.nio.file.Files;
import java.nio.file.Path;

import static com.sss.cryptoeconomy.realty.RealtyListPreferences.Sort;
import static com.sss.cryptoeconomy.realty.RealtyListPreferences.Study;
import static com.sss.cryptoeconomy.realty.RealtyListPreferences.View;

/** Reopens an actual temporary TOML with fresh Forge config values, without a Minecraft world. */
public final class RealtyListPreferencesTest {
    private static final class Session implements AutoCloseable {
        final ModConfigSpec spec;
        final CommentedFileConfig file;
        final RealtyListPreferences preferences;
        int writes;

        Session(Path path) {
            var builder = new ModConfigSpec.Builder();
            preferences = new RealtyListPreferences(builder, this::save);
            spec = builder.build();
            file = CommentedFileConfig.builder(path).sync().build();
            file.load();
            spec.correct(file);
            com.sss.cryptoeconomy.PortConfigFixture.bind(spec,file,path);
        }
        void save() { spec.save(); writes++; }
        @Override public void close() { file.close(); }
    }

    public static void main(String[] args) throws Exception {
        Path path = Files.createTempFile("eco-realty-list-", ".toml");
        try {
            try (var first = new Session(path)) {
                eq(new View(Sort.NAME, true, Study.ALL), first.preferences.read(false));
                eq(new View(Sort.PRICE, false, Study.ALL), first.preferences.read(true));
                first.preferences.setSort(false, Sort.AVAILABLE, false);
                first.preferences.setStudy(Study.UNLEARNED);
                first.preferences.setSort(true, Sort.TOTAL, true);
                first.preferences.setStudy(Study.UNLEARNED);
                first.preferences.setSort(true, Sort.TOTAL, true);
                eq(3, first.writes);
            }
            try (var again = new Session(path)) {
                eq(new View(Sort.AVAILABLE, false, Study.UNLEARNED), again.preferences.read(false));
                eq(new View(Sort.TOTAL, true, Study.ALL), again.preferences.read(true));
                again.preferences.setStudy(Study.ALL);
                eq(1, again.writes);
            }
            try (var last = new Session(path)) {
                eq(new View(Sort.AVAILABLE, false, Study.ALL), last.preferences.read(false));
                eq(new View(Sort.TOTAL, true, Study.ALL), last.preferences.read(true));
            }
        } finally { Files.deleteIfExists(path); }
        System.out.println("PASS: realty material display defaults, separate contexts, durable reopens and explicit reset");
    }

    private static void eq(Object expected, Object actual) {
        if (!expected.equals(actual)) throw new AssertionError(expected + " != " + actual);
    }
}
