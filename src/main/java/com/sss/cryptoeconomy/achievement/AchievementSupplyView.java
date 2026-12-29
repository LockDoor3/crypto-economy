package com.sss.cryptoeconomy.achievement;

import java.util.Objects;
import java.util.UUID;

/** Display only: basis points of the closest personally held circulating supply. */
public record AchievementSupplyView(String symbol, int basisPoints, boolean known) {
    // Legacy randomUUID requests always have UUID version 4, unlike this explicit marker.
    private static final long REQUEST_MARKER = 0x4345414348500001L;
    public AchievementSupplyView {
        Objects.requireNonNull(symbol);
        if (!symbol.matches("[A-Z0-9]{0,16}") || basisPoints < 0 || basisPoints > 10000
                || (!known && (!symbol.isEmpty() || basisPoints != 0))
                || (symbol.isEmpty() && basisPoints != 0)) throw new IllegalArgumentException("Invalid supply display");
    }
    public static AchievementSupplyView unknown() { return new AchievementSupplyView("", 0, false); }
    public static UUID requestNonce() { return new UUID(REQUEST_MARKER, UUID.randomUUID().getLeastSignificantBits()); }
    public static boolean supports(UUID nonce) { return nonce.getMostSignificantBits() == REQUEST_MARKER; }
}
