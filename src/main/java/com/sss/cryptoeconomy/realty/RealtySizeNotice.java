package com.sss.cryptoeconomy.realty;

import java.util.Locale;
import net.minecraft.network.chat.Component;

final class RealtySizeNotice {
    private RealtySizeNotice() {}

    static Component title() { return text("too_large_title"); }

    static Component forImport(LitematicReader.SizeLimit limit) {
        return text("import_limit_" + limit.kind().name().toLowerCase(Locale.ROOT), amount(limit.amount()));
    }

    static Component forSite(String problem, boolean compact, RealtyLimits limits) {
        return switch (problem) {
            case "too_large" -> text(compact ? "blocker_short_too_large" : "blocker_too_large",
                    amount(limits.changes()));
            case "scan_too_large" -> text(compact ? "blocker_short_scan_too_large" : "blocker_scan_too_large",
                    amount(limits.scanCells()));
            case "checkpoint_too_large" -> text(compact ? "blocker_short_checkpoint_too_large" : "blocker_checkpoint_too_large",
                    amount(RealtyBuild.MAX_CHECKPOINT_BYTES / (1024 * 1024)));
            default -> null;
        };
    }

    private static String amount(long value) { return String.format(Locale.ROOT, "%,d", value).replace(',', ' '); }

    private static Component text(String key, Object... args) {
        return Component.translatable("crypto_economy.realty." + key, args);
    }
}
