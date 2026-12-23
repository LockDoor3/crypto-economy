package com.sss.cryptoeconomy;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.sss.cryptoexchange.ExchangeConfig;
import java.nio.file.Files;
import java.util.List;

public final class RealtyAccessSettingsTest {
    public static void main(String[] args) throws Exception {
        check(RealtyAccessSettings.feeEnabled(), "default is paid before any config is loaded");
        var fee = RealtyAccessSettings.FEE_ENABLED;
        check(fee.getPath().equals(List.of("realty", "accessFeeEnabled")), "server file key");
        verifyUiBinding();
        var defaults = RealtyAccessSettings.defaults();
        var edited = new RealtyAccessSettings.Settings(false, 652_424L, 123_456, 400_000, 4_000_000,
                4 * RealtyAccessSettings.MIB, 16 * RealtyAccessSettings.MIB, 180);
        expectInvalid(() -> new RealtyAccessSettings.Settings(true, 0, 1, 1, 1,
                RealtyAccessSettings.MIB, RealtyAccessSettings.MIB, 1));
        expectInvalid(() -> new RealtyAccessSettings.Settings(true, 650_000, RealtyAccessSettings.MAX_CHANGES + 1, 1, 1,
                RealtyAccessSettings.MIB, RealtyAccessSettings.MIB, 1));
        expectInvalid(() -> new RealtyAccessSettings.Settings(true, 650_000, 1, 1, 1,
                RealtyAccessSettings.MIB + 1, RealtyAccessSettings.MIB, 1));
        check(defaults.maxChanges() == 5_000_000 && defaults.maxScanCells() == 10_000_000,
                "distinct order and site-scan upper defaults");
        var explicit = CommentedConfig.inMemory();
        explicit.set(List.of("realty", "maxBuildChanges"), 300_000);
        explicit.set(List.of("realty", "maxSiteCells"), 1_000_000);
        var kept = RealtyAccessSettings.readTemplate(explicit);
        check(kept.appEnabled(), "legacy templates default to Realty enabled");
        check(kept.maxChanges() == 300_000 && kept.maxScanCells() == 1_000_000,
                "existing per-world restrictions must survive the update");
        expectInvalid(() -> new RealtyAccessSettings.Settings(true, 650_000, 1, RealtyAccessSettings.MAX_SCAN_CELLS+1, 1,
                RealtyAccessSettings.MIB, RealtyAccessSettings.MIB, 1));
        check(defaults.maxSchemeCells() == 5_000_000, "default import limit counts air");
        expectInvalid(() -> new RealtyAccessSettings.Settings(true, 650_000, 1, 1, RealtyAccessSettings.MAX_SCHEME_CELLS+1,
                RealtyAccessSettings.MIB, RealtyAccessSettings.MIB, 1));
        var template = CommentedConfig.inMemory();
        RealtyAccessSettings.writeTemplate(template, edited);
        check(RealtyAccessSettings.readTemplate(template).equals(edited), "new world template round-trip");
        template.set(List.of("realty", "maxSchemeCells"), 10_000_000);
        check(RealtyAccessSettings.readTemplate(template).maxSchemeCells() == 10_000_000,
                "admin may opt into 10m cells");
        template.set(List.of("realty", "maxBuildChanges"), RealtyAccessSettings.MAX_CHANGES + 1);
        check(RealtyAccessSettings.readTemplate(template).maxChanges() == defaults.maxChanges(),
                "invalid template value is not enabled");
        check(RealtyAccessSettings.readTemplate(template).priceCents() == edited.priceCents(),
                "unrelated template values are retained");

        // No Forge/game startup. Bind real Forge values to an isolated temporary world-style TOML.
        var serverSpec = UnifiedConfig.serverBuilder().build();
        var clientSpec = UnifiedConfig.clientBuilder().build();
        check(serverSpec.getSpec().contains(fee.getPath()), "fee is registered in the server spec");
        check(!clientSpec.getSpec().contains(fee.getPath()), "fee never enters the client spec");
        var app = RealtyAccessSettings.APP_ENABLED;
        check(app.getPath().equals(List.of("realty", "enabled")) && serverSpec.getSpec().contains(app.getPath())
                && !clientSpec.getSpec().contains(app.getPath()), "app availability is server-owned only");
        var field = UnifiedConfig.class.getDeclaredField("serverSpec");
        field.setAccessible(true);
        var previous = field.get(null);
        var file = Files.createTempFile("eco-realty-server-", ".toml");
        try {
            field.set(null, serverSpec);
            try (var config = CommentedFileConfig.builder(file).sync().build()) {
                config.load();
                config.set(List.of("realty", "maxSchemeCells"), 10_000_000);
                PortConfigFixture.bind(serverSpec,config,file);
                check(RealtyAccessSettings.snapshot().maxSchemeCells() == 10_000_000,
                        "Forge accepts an explicit higher cell limit");
                var upper=new RealtyAccessSettings.Settings(true,defaults.priceCents(),250_000_000,500_000_000,50_000_000,
                        1024L*RealtyAccessSettings.MIB,16384L*RealtyAccessSettings.MIB,200);
                RealtyAccessSettings.save(upper);
                check(RealtyAccessSettings.snapshot().equals(upper), "live spec handles 16 GiB without integer overflow");
                var upperTemplate=CommentedConfig.inMemory();
                RealtyAccessSettings.writeTemplate(upperTemplate,upper);
                check(RealtyAccessSettings.readTemplate(upperTemplate).equals(upper),"upper limits round-trip through template");
                expectInvalid(()->new RealtyAccessSettings.Settings(true,defaults.priceCents(),250_000_000,500_000_000,50_000_000,
                        1024L*RealtyAccessSettings.MIB,16385L*RealtyAccessSettings.MIB,200));

                check(RealtyAccessSettings.feeEnabled(), "a world without the key defaults to paid");
                RealtyAccessSettings.save(edited);
                check(RealtyAccessSettings.snapshot().equals(edited), "all settings apply together");
                check(ExchangeConfig.LIVE_CRYPTO.get(), "the neighboring live-crypto control stays on");
                RealtyAccessSettings.setAppEnabled(false);
                check(!RealtyAccessSettings.appEnabled() && RealtyAccessSettings.snapshot().equals(edited.withAppEnabled(false)),
                        "command setter only changes app availability");
            }
            serverSpec.acceptConfig(null);
            check(RealtyAccessSettings.feeEnabled(), "unloaded specs fall back to paid");
            try (var config = CommentedFileConfig.builder(file).sync().build()) {
                config.load();
                PortConfigFixture.bind(serverSpec,config,file);
                check(!RealtyAccessSettings.feeEnabled(), "free round-trips the actual Forge server TOML");
                check(Boolean.TRUE.equals(config.get(ExchangeConfig.LIVE_CRYPTO.getPath())), "market setting saved independently");
                check(!RealtyAccessSettings.appEnabled() && RealtyAccessSettings.snapshot().equals(edited.withAppEnabled(false)),
                        "disabled Realty plus unchanged fee and limits round-trip actual Forge TOML");
                RealtyAccessSettings.save(defaults);
                check(RealtyAccessSettings.snapshot().equals(defaults), "reset restores defaults");
            }
            PortConfigFixture.bind(serverSpec,CommentedConfig.inMemory());
            check(RealtyAccessSettings.feeEnabled(), "another world without the key does not inherit free access");
        } finally {
            serverSpec.acceptConfig(null);
            field.set(null, previous);
            Files.deleteIfExists(file);
        }
        System.out.println("Realty fee server-only binding, neighboring rows, TOML round-trip, defaults and reset passed.");
    }

    private static void verifyUiBinding() throws Exception {
        var type = Class.forName("com.sss.gambling.GamblingConfigScreen");
        var options = type.getDeclaredMethod("serverToggles");
        options.setAccessible(true);
        List<?> choices = (List<?>) options.invoke(null);
        int pub = number(type, "PUBLIC_INDEX"), live = number(type, "LIVE_CRYPTO_INDEX");
        int fee = number(type, "REALTY_FEE_INDEX"), wager = number(type, "WAGERS_ROW");
        int app = number(type, "REALTY_APP_INDEX");
        int access = number(type, "ACCESS_ROW"), realty = number(type, "REALTY_ROW");
        check(live == pub + 1 && fee == live + 1 && app == fee + 1 && choices.size() == app + 1, "stable toggle indexes");
        check(choices.get(live) == ExchangeConfig.LIVE_CRYPTO && choices.get(fee) == RealtyAccessSettings.FEE_ENABLED
                && choices.get(app) == RealtyAccessSettings.APP_ENABLED,
                "visual toggle indexes resolve to the correct Forge options");
        var row = type.getDeclaredMethod("toggleRow", int.class);
        row.setAccessible(true);
        check((int) row.invoke(null, pub) == access + 1 && (int) row.invoke(null, live) == access + 2
                        && (int) row.invoke(null, app) == realty + 1 && (int) row.invoke(null, fee) == realty + 2
                        && wager == access + 3 && realty == wager + 4,
                "Realty fee row follows its dedicated heading, not the general access rows");
        int top = number(type, "TOP"), stride = number(type, "ROW"), gap = number(type, "SECTION_GAP");
        int content = number(type, "CONTENT_HEIGHT");
        int rowTop = top + (int) row.invoke(null, fee) * stride + 3 * gap;
        var input = Class.forName("com.sss.gambling.GamblingConfigScreen$RealtyInput");
        var fields = input.getEnumConstants();
        check(fields.length == 7, "seven numerical Realty settings including fee and radius");
        var rowMethod = input.getDeclaredMethod("row");
        rowMethod.setAccessible(true);
        var parse = input.getDeclaredMethod("parse", String.class);
        parse.setAccessible(true);
        check((long) parse.invoke(fields[0], "5000,01") == 500_001L, "fee honours exact cents");
        check((long) parse.invoke(fields[0], "5000.001") < 0, "fee rejects fractional cents");
        check((long) parse.invoke(fields[1], "300K") == 300_000, "whole build count supports suffix");
        check((long)parse.invoke(fields[1],"250M")==250_000_000 && (long)parse.invoke(fields[2],"500M")==500_000_000
                &&(long)parse.invoke(fields[3],"50M")==50_000_000&&(long)parse.invoke(fields[4],"1024")==1024
                &&(long)parse.invoke(fields[5],"16384")==16384,"server UI accepts all new maxima");
        check((long) parse.invoke(fields[1], String.valueOf(RealtyAccessSettings.MAX_CHANGES + 1)) < 0 && (long) parse.invoke(fields[1], "12.5") < 0,
                "build count rejects out of range and fractional entries");
        for (int h = 124; h <= 1080; h++) {
            int bottom = h - 58;
            int scrollMax = Math.max(0, content - (bottom - top));
            int step = Math.max(1, Math.min(stride, bottom - top - 19));
            boolean reachable = false;
            for (int scroll = 0;; scroll = Math.min(scroll + step, scrollMax)) {
                if (rowTop - scroll >= top && rowTop - scroll + 20 <= bottom) {
                    reachable = true;
                    break;
                }
                if (scroll == scrollMax) break;
            }
            check(reachable, "fee row is reachable without crossing the footer at height " + h);
            for (var field : fields) {
                int fieldTop = top + (int) rowMethod.invoke(field) * stride + 3 * gap;
                boolean fieldReachable = false;
                for (int scroll = 0;; scroll = Math.min(scroll + step, scrollMax)) {
                    if (fieldTop - scroll >= top && fieldTop - scroll + 20 <= bottom) {
                        fieldReachable = true;
                        break;
                    }
                    if (scroll == scrollMax) break;
                }
                check(fieldReachable, "Realty numeric row fits above footer at height " + h + ": " + field);
            }
        }
    }

    private static int number(Class<?> type, String field) throws ReflectiveOperationException {
        var member = type.getDeclaredField(field);
        member.setAccessible(true);
        return member.getInt(null);
    }

    private static void expectInvalid(Runnable setup) {
        try {
            setup.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Invalid Realty settings accepted");
    }

    private static void check(boolean pass, String detail) {
        if (!pass) throw new AssertionError(detail);
    }
}
