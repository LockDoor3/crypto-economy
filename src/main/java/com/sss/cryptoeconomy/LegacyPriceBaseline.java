package com.sss.cryptoeconomy;

import com.google.gson.Gson;
import java.io.InputStreamReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Exact published 1.21.1 default unit cents, including the absence of an automatic offer. */
final class LegacyPriceBaseline {
    private record Data(int format, String source, String source_jar_sha256,
                        Map<String, String> aliases, Map<String, BigInteger> priced, Set<String> unpriced) {}
    private static final Data DATA = load();
    private static final Map<String, BigInteger> PRICED = canonicalPrices();
    private static final Set<String> UNPRICED = canonicalUnpriced();
    private static final Map<String, Set<String>> ALIAS_GROUPS = aliasGroups();

    private LegacyPriceBaseline() {}

    /** Verified by the vanilla ItemRenameFix at data version 4541; never infer aliases from spelling. */
    static String canonicalId(String id) { return DATA.aliases().getOrDefault(id, id); }
    static Set<String> allIds(String id) {
        String canonical = canonicalId(id);
        var group = ALIAS_GROUPS.get(canonical);
        return group != null ? group : Set.of(canonical);
    }
    static Map<String, BigInteger> prices() { return PRICED; }
    static Set<String> unpriced() { return UNPRICED; }

    private static Map<String, Set<String>> aliasGroups() {
        var groups = new HashMap<String, Set<String>>();
        DATA.aliases().forEach((oldId, canonical) -> {
            var group = groups.computeIfAbsent(canonical, key -> new HashSet<>());
            group.add(canonical);
            group.add(oldId);
        });
        var immutable = new HashMap<String, Set<String>>();
        groups.forEach((canonical, ids) -> immutable.put(canonical, Set.copyOf(ids)));
        return Map.copyOf(immutable);
    }

    private static Map<String, BigInteger> canonicalPrices() {
        var prices = new HashMap<String, BigInteger>();
        DATA.priced().forEach((id, cents) -> {
            if (!ShopPriceLimits.valid(cents) || prices.putIfAbsent(canonicalId(id), cents) != null)
                throw new IllegalStateException("Invalid or conflicting legacy shop price: " + id);
        });
        return Map.copyOf(prices);
    }

    private static Set<String> canonicalUnpriced() {
        var unpriced = new HashSet<String>();
        for (String id : DATA.unpriced()) {
            String canonical = canonicalId(id);
            if (PRICED.containsKey(canonical) || !unpriced.add(canonical))
                throw new IllegalStateException("Conflicting legacy unpriced item: " + id);
        }
        return Set.copyOf(unpriced);
    }

    private static Data load() {
        try (var stream = LegacyPriceBaseline.class.getResourceAsStream("/data/crypto_economy/shop_legacy_1211_prices.json")) {
            if (stream == null) throw new IllegalStateException("Legacy shop price baseline unavailable");
            try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                var data = new Gson().fromJson(reader, Data.class);
                if (data == null || data.format() != 1 || data.aliases() == null || data.priced() == null || data.unpriced() == null)
                    throw new IllegalStateException("Invalid legacy shop price baseline");
                return data;
            }
        } catch (IOException failure) { throw new UncheckedIOException(failure); }
    }
}
