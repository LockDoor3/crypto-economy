package com.sss.cryptoexchange.client;

import com.sss.cryptoexchange.economy.MarketAsset;
import com.sss.cryptoexchange.network.ExchangeWire.Holding;
import com.sss.cryptoexchange.network.ExchangeWire.Position;
import java.math.BigDecimal;
import java.util.List;
import java.util.function.Function;

/** Like the server equity snapshot, except unavailable positions are excluded from the displayed subtotal. */
record WalletPortfolioValue(BigDecimal amount, boolean partial) {
    static WalletPortfolioValue known(BigDecimal usdt, List<Holding> holdings, List<Position> positions,
                                      Function<MarketAsset,BigDecimal> spotPrice) {
        if (usdt == null) return new WalletPortfolioValue(null,false);
        // Wallet total already includes reserved USDT. Do not separately add free cash or pending mining payouts.
        BigDecimal value=usdt;
        boolean partial=false;
        for(var coin:holdings){
            if(coin.total().signum()==0)continue;
            BigDecimal price=spotPrice.apply(coin.asset());
            if(price==null||price.signum()<=0) partial=true;
            else value=value.add(coin.total().multiply(price));
        }
        for(var position:positions){
            if(position.unrealized()==null) partial=true;
            else value=value.add(position.margin().add(position.unrealized()).max(BigDecimal.ZERO));
        }
        return new WalletPortfolioValue(value,partial);
    }
}
