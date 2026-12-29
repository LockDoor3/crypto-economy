package com.sss.cryptoexchange.client;

import com.sss.cryptoexchange.economy.MarketAsset;
import com.sss.cryptoexchange.network.ExchangeWire;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/** One instance per visible wallet. Only derived display data: execution and input validation remain live. */
final class WalletFrameCache {
    record View(WalletPortfolioValue value, ExchangeWalletHour.Change hour,
                WalletAssetOrder.Layout<MarketAsset,ExchangeWire.Quote> rows) {}
    private static final MarketAsset[] ASSETS=MarketAsset.values();
    private final EnumSet<MarketAsset> pins=EnumSet.noneOf(MarketAsset.class);
    private ExchangeWire.Account account;
    private long quoteStamp, minute, throughElapsed;
    private int picker,row,line,gap;
    private boolean headers;
    private View cached;

    void invalidate(){cached=null;}

    View resolve(ExchangeWire.Account next, Map<MarketAsset,ExchangeWire.Quote> spot, long received,long ttl,
                 Set<MarketAsset> favorites,int mode,int h,int text,int pad,boolean showHeaders,long now,long wallMillis){
        long elapsed=now-received, currentMinute=wallMillis/60_000L;
        if(cached!=null && next==account && received==quoteStamp && elapsed<=throughElapsed
                && (mode!=0 || currentMinute==minute) && mode==picker && h==row && text==line && pad==gap
                && showHeaders==headers && pins.equals(favorites))return cached;
        throughElapsed=Long.MAX_VALUE;
        var fresh=new EnumMap<MarketAsset,ExchangeWire.Quote>(MarketAsset.class);
        if(received!=0)for(var q:spot.values()){
            if(q.price()==null)continue;
            long validThrough=ttl-q.ageMillis()*1_000_000L;
            if(elapsed<=validThrough){
                fresh.put(q.asset(),q);
                throughElapsed=Math.min(throughElapsed,validThrough);
            }
        }
        var owned=new EnumMap<MarketAsset,ExchangeWire.Holding>(MarketAsset.class);
        if(next!=null)for(var holding:next.holdings())owned.put(holding.asset(),holding);
        var assets=new ArrayList<WalletAssetOrder.Entry<MarketAsset,ExchangeWire.Quote>>(ASSETS.length);
        for(var asset:ASSETS){
            var held=owned.get(asset);
            boolean pinned=favorites.contains(asset);
            if(!WalletAssetOrder.visible(mode<0,pinned,held==null?null:held.free()))continue;
            var shown=held==null?(next==null?null:BigDecimal.ZERO):(mode<0?held.free():held.total());
            var quote=fresh.get(asset);
            var valuation=shown==null?null:shown.signum()==0?BigDecimal.ZERO
                    :quote==null?null:quote.price().multiply(shown);
            assets.add(new WalletAssetOrder.Entry<>(asset,shown,valuation,quote,pinned));
        }
        var value=mode==0 && next!=null?WalletPortfolioValue.known(next.total(),next.holdings(),next.positions(),
                asset->{var q=fresh.get(asset);return q==null?null:q.price();}):new WalletPortfolioValue(null,false);
        var change=mode==0 && next!=null && !next.sharedBalance() && !value.partial()?ExchangeWalletHour.change(value.amount(),next.series(),wallMillis):null;
        var layout=WalletAssetOrder.layout(assets,h,text,pad,showHeaders);
        account=next;quoteStamp=received;minute=currentMinute;picker=mode;row=h;line=text;gap=pad;headers=showHeaders;
        pins.clear();pins.addAll(favorites);
        return cached=new View(value,change,layout);
    }
}
