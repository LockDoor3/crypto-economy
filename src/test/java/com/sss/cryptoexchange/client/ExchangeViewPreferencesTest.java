package com.sss.cryptoexchange.client;

import com.google.gson.Gson;
import java.nio.file.Files;
import java.nio.file.Path;

/** Runs without a world or a client config; exercises the production bounded legacy JSON reader. */
public final class ExchangeViewPreferencesTest {
    private static final Gson JSON = new Gson();
    public static void main(String[] args) throws Exception {
        if (new ExchangePreferences().advancedView) throw new AssertionError("New clients must start simple");
        Path temp = Files.createTempFile("exchange-view-test-", ".json");
        try {
            Files.writeString(temp, "{\"notifications\":false,\"interval\":\"4h\",\"soundVolume\":37}");
            ExchangePreferences old = JSON.fromJson(ExchangePreferences.legacyJson(temp), ExchangePreferences.class);
            if (old == null || old.advancedView || old.notifications || !"4h".equals(old.interval) || old.soundVolume != 37)
                throw new AssertionError("Legacy values lost or advanced mode enabled");
            old.advancedView = true;
            Files.writeString(temp, JSON.toJson(old));
            ExchangePreferences optedIn = JSON.fromJson(ExchangePreferences.legacyJson(temp), ExchangePreferences.class);
            if (optedIn == null || !optedIn.advancedView || optedIn.notifications || optedIn.soundVolume != 37)
                throw new AssertionError("Explicit advanced preference lost on round-trip");
        } finally { Files.deleteIfExists(temp); }
    }
}
