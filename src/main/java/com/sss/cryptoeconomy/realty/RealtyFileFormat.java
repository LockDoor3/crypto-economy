package com.sss.cryptoeconomy.realty;

import java.nio.file.Path;
import java.util.Locale;

enum RealtyFileFormat {
    LITEMATIC(".litematic"), NBT(".nbt"), SCHEM(".schem"), SCHEMATIC(".schematic");

    private final String extension;
    RealtyFileFormat(String extension) { this.extension = extension; }
    String extension() { return extension; }

    static RealtyFileFormat from(Path path) {
        if (path == null || path.getFileName() == null) return null;
        String filename = path.getFileName().toString().toLowerCase(Locale.ROOT);
        for (var format : values()) if (filename.endsWith(format.extension)) return format;
        return null;
    }
}
