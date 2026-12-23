package com.sss.cryptoeconomy.realty;

import java.nio.file.Path;
import java.util.List;

public final class RealtyFileFormatTest {
    public static void main(String[] args) {
        for (var format : RealtyFileFormat.values()) {
            if (RealtyFileFormat.from(Path.of("Medieval.Guildhall"+format.extension()))!=format
                    || RealtyFileFormat.from(Path.of("Example"+format.extension().toUpperCase(java.util.Locale.ROOT)))!=format)
                throw new AssertionError("Wrong catalogue format: "+format);
        }
        for (String file : List.of("CryptoEconomy.zip","world.dat","backup.schem.zip","README"))
            if (RealtyFileFormat.from(Path.of(file))!=null)
                throw new AssertionError("A non-scheme file entered the catalogue: "+file);
        System.out.println("Catalogue routing distinguishes 4 formats, preserves suffixes and ignores ZIP.");
    }
}
