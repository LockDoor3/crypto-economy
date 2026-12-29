package com.sss.cryptoexchange.client;

import com.sss.cryptoeconomy.ShopHistory;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

public final class ShopHistoryWalletStyleTest {
    private static BigInteger n(long value){return BigInteger.valueOf(value);}
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    public static void main(String[] args){
        var exact=ShopHistoryWalletStyle.averageUnitPrice(n(74752),n(64));
        check(exact.cents().equals(n(1168))&&!exact.approximate(),"Exact unit price for 64 items");
        var mix=ShopHistoryWalletStyle.averageUnitPrice(n(101),n(2));
        check(mix.cents().equals(n(51))&&mix.approximate(),"Mixed prices 50/51 weighted 50.5 cents, half-up");
        var down=ShopHistoryWalletStyle.averageUnitPrice(n(100),n(3));
        check(down.cents().equals(n(33))&&down.approximate(),"Rounded down fractional cent flagged");
        var zero=ShopHistoryWalletStyle.averageUnitPrice(n(1),n(3));
        check(zero.cents().signum()==0&&zero.approximate(),"Subcent rounding flagged even at zero");
        var huge=BigInteger.TEN.pow(35);
        var precise=ShopHistoryWalletStyle.averageUnitPrice(huge.multiply(n(77)),huge);
        check(precise.cents().equals(n(77))&&!precise.approximate(),"BigInteger quantity beyond signed long");
        var hugeMix=ShopHistoryWalletStyle.averageUnitPrice(huge.multiply(n(77)).add(huge.divide(n(2))),huge);
        check(hugeMix.cents().equals(n(78))&&hugeMix.approximate(),"Huge exact half-cent rounding");
        var buys=new ArrayList<ShopHistory.Row>();var sales=new ArrayList<ShopHistory.Row>();
        for(int i=0;i<100;i++){
            buys.add(new ShopHistory.Row(true,"stone",n(i+1),n(100),i*2L));
            sales.add(new ShopHistory.Row(false,"dirt",n(i+1),n(200),i*2L+1));
        }
        var result=new ShopHistory.Result(buys,sales,false);
        var all=ShopHistoryWalletStyle.allRows(result);
        check(all.size()==200&&result.purchases().size()==100&&result.sales().size()==100,"All tab does not evict either direction");
        for(int i=1;i<all.size();i++)check(all.get(i-1).time()>=all.get(i).time(),"All tab newest first");
        var buy=new ShopHistory.Row(true,"stone",n(1),n(1),10);
        var sale=new ShopHistory.Row(false,"dirt",n(1),n(1),10);
        check(ShopHistoryWalletStyle.allRows(new ShopHistory.Result(List.of(buy),List.of(sale),false)).get(0).purchase(),"Deterministic equal-time direction tie");
        System.out.println("Shop history weighted unit price and 200-row All-tab ordering passed.");
    }
}
