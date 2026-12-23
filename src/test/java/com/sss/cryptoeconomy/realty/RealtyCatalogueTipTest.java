package com.sss.cryptoeconomy.realty;

import java.math.BigInteger;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

public final class RealtyCatalogueTipTest {
    public static void main(String[] args) throws Exception {
        var describe = RealtyCatalogScreen.class.getDeclaredMethod("describeEstimate", RealtyQuote.MaterialEstimate.class);
        describe.setAccessible(true);
        var exact = (RealtyTooltip.CatalogueEstimate) describe.invoke(null,
                new RealtyQuote.MaterialEstimate(BigInteger.valueOf(155380), true));
        var partial = (RealtyTooltip.CatalogueEstimate) describe.invoke(null,
                new RealtyQuote.MaterialEstimate(BigInteger.valueOf(155380), false));
        var unknown = (RealtyTooltip.CatalogueEstimate) describe.invoke(null,
                new RealtyQuote.MaterialEstimate(BigInteger.ZERO, false));
        var zero = (RealtyTooltip.CatalogueEstimate) describe.invoke(null,
                new RealtyQuote.MaterialEstimate(BigInteger.ZERO, true));
        check(exact.hasAmount() && exact.note() == null && key(exact.value()).endsWith("_amount"), "ready amount only");
        check("1,553.80".equals(((TranslatableContents)exact.value().getContents()).getArgs()[0]), "estimate digits and exchange-style separators preserved");
        check(partial.hasAmount() && key(partial.note()).endsWith("_partial_note"), "partial caveat on separate row");
        check(partial.narration().getSiblings().stream().anyMatch(c -> c == partial.note()), "screen reader gets caveat");
        check(!unknown.hasAmount() && unknown.note() == null && key(unknown.value()).endsWith("_unpriced"),
                "unknown state is not a displayed green zero");
        check(zero.hasAmount() && "0.00".equals(((TranslatableContents)zero.value().getContents()).getArgs()[0]),
                "successful true zero remains correctly formatted");
        System.out.println("Catalogue tooltip totals, partial note, narration and unknown states passed.");
    }
    private static String key(Component c) { return ((TranslatableContents)c.getContents()).getKey(); }
    private static void check(boolean ok, String detail) { if (!ok) throw new AssertionError(detail); }
}