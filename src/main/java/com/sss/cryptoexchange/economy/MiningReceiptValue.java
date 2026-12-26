package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;

/** Quote is part of the same durable wallet receipt: retries cannot silently revalue a payout.
 * Old receipts contain just an asset. Those remain valid but have no historical USDT valuation. */
record MiningReceiptValue(MarketAsset asset, BigDecimal quote) {
    private static final int MAX_QUOTE_CHARS=120;
    static String encode(MarketAsset asset, BigDecimal quote) {
        if(quote==null||quote.signum()<=0) return asset.name();
        BigDecimal clean=quote.stripTrailingZeros();
        if(Math.abs((long)clean.scale())>MAX_QUOTE_CHARS||clean.precision()>MAX_QUOTE_CHARS)return asset.name();
        String value=clean.toPlainString();
        return value.length()>MAX_QUOTE_CHARS?asset.name():asset.name()+":"+value;
    }
    static MiningReceiptValue parse(String details) {
        if(details==null)throw new IllegalArgumentException("Mining asset is missing");
        int sep=details.indexOf(':');
        if(sep<0)return new MiningReceiptValue(MarketAsset.valueOf(details),null);
        var asset=MarketAsset.valueOf(details.substring(0,sep));
        var value=details.substring(sep+1);
        if(value.length()>MAX_QUOTE_CHARS||!value.matches("[0-9]+(?:\\.[0-9]+)?"))throw new IllegalArgumentException("Invalid mining quote");
        var quote=new BigDecimal(value);
        if(quote.signum()<=0||!encode(asset,quote).equals(details))throw new IllegalArgumentException("Invalid mining quote");
        return new MiningReceiptValue(asset,quote);
    }
}
