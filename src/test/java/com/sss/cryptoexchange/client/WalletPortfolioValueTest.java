package com.sss.cryptoexchange.client;

import com.sss.cryptoexchange.economy.MarketAsset;
import com.sss.cryptoexchange.network.ExchangeWire.Holding;
import com.sss.cryptoexchange.network.ExchangeWire.Position;
import java.math.BigDecimal;
import java.util.List;

public final class WalletPortfolioValueTest {
    public static void main(String[] args) {
        var coins=List.of(new Holding(MarketAsset.BTC,bd("2"),bd("1"),null,null),
                new Holding(MarketAsset.PEPE,bd("47"),bd("47"),null,null),
                new Holding(MarketAsset.ETH,BigDecimal.ZERO,BigDecimal.ZERO,null,null));
        var open=List.of(new Position("1",MarketAsset.BTC,"LONG",2,bd("20"),null,null,null,null,null,bd("-5"),null));
        var subtotal=WalletPortfolioValue.known(bd("100"),coins,open,a->a==MarketAsset.BTC?bd("10"):null);
        check(subtotal.partial()&&subtotal.amount().compareTo(bd("135"))==0,"exclude unavailable PEPE but keep BTC, cash and futures");
        var recovered=WalletPortfolioValue.known(bd("100"),coins,open,a->a==MarketAsset.BTC?bd("10"):bd("1"));
        check(!recovered.partial()&&recovered.amount().compareTo(bd("182"))==0,"PEPE automatically re-enters after fresh quote");
        var unavailable=WalletPortfolioValue.known(bd("100"),coins,List.of(
                new Position("2",MarketAsset.BTC,"LONG",2,bd("20"),null,null,null,null,null,null,null)),a->null);
        check(unavailable.partial()&&unavailable.amount().compareTo(bd("100"))==0,"all quotes missing still keeps known cash");
        var full=WalletPortfolioValue.known(bd("100"),List.of(coins.get(2)),List.of(),a->null);
        check(!full.partial(),"an unheld coin cannot make the portfolio incomplete");
        System.out.println("Wallet subtotal excludes unavailable marks and restores assets when quotes recover.");
    }
    private static BigDecimal bd(String x){return new BigDecimal(x);}
    private static void check(boolean yes,String reason){if(!yes)throw new AssertionError(reason);}
}
