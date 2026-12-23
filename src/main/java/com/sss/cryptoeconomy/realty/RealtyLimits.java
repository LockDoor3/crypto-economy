package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.RealtyAccessSettings;

/** Immutable admission limits; fee/balance state and already accepted commitments are independent. */
record RealtyLimits(int changes, int scanCells, int schemeCells, long compressedBytes, long decodedBytes, int radius) {
    static final RealtyLimits HARD = new RealtyLimits(RealtyAccessSettings.MAX_CHANGES, RealtyAccessSettings.MAX_SCAN_CELLS,
            RealtyAccessSettings.MAX_SCHEME_CELLS, RealtyAccessSettings.MAX_COMPRESSED_BYTES,
            RealtyAccessSettings.MAX_DECODED_BYTES, RealtyAccessSettings.MAX_RADIUS);
    static final RealtyLimits DEFAULT = from(RealtyAccessSettings.defaults(),Long.MAX_VALUE);

    RealtyLimits {
        if (changes < 1 || changes > RealtyAccessSettings.MAX_CHANGES
                || scanCells < 1 || scanCells > RealtyAccessSettings.MAX_SCAN_CELLS
                || schemeCells < 1 || schemeCells > RealtyAccessSettings.MAX_SCHEME_CELLS
                || compressedBytes < RealtyAccessSettings.MIB || compressedBytes > RealtyAccessSettings.MAX_COMPRESSED_BYTES
                || decodedBytes < RealtyAccessSettings.MIB || decodedBytes > RealtyAccessSettings.MAX_DECODED_BYTES
                || compressedBytes % RealtyAccessSettings.MIB != 0 || decodedBytes % RealtyAccessSettings.MIB != 0
                || radius < 1 || radius > RealtyAccessSettings.MAX_RADIUS)
            throw new IllegalArgumentException("Invalid construction limits");
    }

    static RealtyLimits snapshot() {
        return from(RealtyAccessSettings.snapshot(),Runtime.getRuntime().maxMemory());
    }

    /** Larger opt-in jobs still need room for NBT, packed grids, sort buffers and the running world. */
    static RealtyLimits from(RealtyAccessSettings.Settings settings,long heapMax) {
        long mib=RealtyAccessSettings.MIB;
        long budget=heapMax/4;
        long decode=Math.min(settings.maxDecodedBytes(),
                Math.max(RealtyAccessSettings.DEFAULT_DECODED_MIB*mib,(budget/mib)*mib));
        int changes=(int)Math.min(settings.maxChanges(),
                Math.max(RealtyAccessSettings.DEFAULT_CHANGES,budget/64));
        int scan=(int)Math.min(settings.maxScanCells(),
                Math.max(RealtyAccessSettings.DEFAULT_SCAN_CELLS,budget/32));
        int scheme=(int)Math.min(settings.maxSchemeCells(),
                Math.max(RealtyAccessSettings.DEFAULT_SCHEME_CELLS,budget/32));
        return new RealtyLimits(changes,scan,scheme,settings.maxCompressedBytes(),decode,settings.maxRadius());
    }

    /** If an admin tightened any captured cap, ask for a new selection instead of using stale authority. */
    boolean permits(RealtyLimits captured) {
        return changes >= captured.changes && scanCells >= captured.scanCells && schemeCells >= captured.schemeCells
                && compressedBytes >= captured.compressedBytes && decodedBytes >= captured.decodedBytes && radius >= captured.radius;
    }

    boolean sameImportAs(RealtyLimits other) {
        return schemeCells == other.schemeCells && compressedBytes == other.compressedBytes && decodedBytes == other.decodedBytes;
    }
}
