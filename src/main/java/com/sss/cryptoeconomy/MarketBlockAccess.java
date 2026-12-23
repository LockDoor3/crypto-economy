package com.sss.cryptoeconomy;

import java.util.UUID;

final class MarketBlockAccess {
    private MarketBlockAccess() {}

    static boolean mayBreak(UUID owner, UUID player) {
        // Old and command-placed blocks with no owner can be recovered by mining.
        return player != null && (owner == null || owner.equals(player));
    }
}
