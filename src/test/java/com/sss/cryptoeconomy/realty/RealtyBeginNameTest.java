package com.sss.cryptoeconomy.realty;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

public final class RealtyBeginNameTest {
    private static void roundTrip(String source, String expected) {
        byte[] raw = RealtyMultiplayer.bytes(b -> b.writeUtf(RealtyBuild.cleanName(source), 96), 1024);
        var b = RealtyMultiplayer.read(raw);
        try {
            String actual = RealtyBuild.cleanName(b.readUtf(96));
            if (!expected.equals(actual) || b.isReadable()) throw new AssertionError("BEGIN title mismatch");
        } finally { b.release(); }
    }

    public static void main(String[] args) {
        String fallback = "\u041f\u043e\u0441\u0442\u0440\u043e\u0439\u043a\u0430";
        roundTrip(null, fallback);
        roundTrip("  \t", fallback);
        roundTrip("  A house  ", "A house");
        String former = fallback;
        for (int i = 0; i < 4; i++) former = new String(former.getBytes(StandardCharsets.UTF_8), Charset.forName("windows-1251"));
        roundTrip(former, fallback);
        roundTrip(former.substring(0, 96), fallback);
        String glyph = new String(Character.toChars(0x1F3E0));
        roundTrip(glyph.repeat(80), glyph.repeat(48));
        roundTrip("a".repeat(95) + glyph, "a".repeat(95));
        roundTrip("x" + former.substring(1, 96), "x" + former.substring(1, 96));
        System.out.println("PASS: eight Realty BEGIN title cases round-trip through native 26.3 buffers.");
    }
}