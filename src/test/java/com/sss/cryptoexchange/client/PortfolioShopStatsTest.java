package com.sss.cryptoexchange.client;

import com.sss.cryptoexchange.network.ExchangeWire.History;
import java.math.BigDecimal;
import java.util.List;

public final class PortfolioShopStatsTest {
    public static void main(String[] args){
        var rows=List.of(row(790,"SHOP_PURCHASE","-8.00"),row(700,"SHOP_SALE","6.25"),
                row(690,"GAME_WALLET","12.00"),row(680,"BUY_USDT","4.75"),
                row(670,"SELL_USDT","-3.00"),row(500,"SHOP_SALE","100.00"));
        var all=PortfolioAnalytics.summarize(rows,PortfolioAnalytics.Market.ALL,500);
        equal("11.00",all.deposits());
        equal("11.00",all.withdrawals());
        equal("0",all.turnover());
        if(all.trades()!=0||all.fees()!=null)throw new AssertionError("Old fee and trade rules changed");
        var derivatives=PortfolioAnalytics.summarize(rows,PortfolioAnalytics.Market.FUTURES,500);
        if(derivatives.deposits()!=null||derivatives.withdrawals()!=null)
            throw new AssertionError("Shop flows appeared in the market-specific filter");
    }

    private static History row(long time,String type,String amount){
        return new History(time,type,new BigDecimal(amount),null,false,"USDT",null,null,null,null);
    }
    private static void equal(String expected,BigDecimal actual){
        if(new BigDecimal(expected).compareTo(actual)!=0)throw new AssertionError("Expected "+expected+" but got "+actual);
    }
}
