package com.sss.cryptoexchange.client;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class WalletAssetOrderTest {
    private enum Coin { ZERO, UNKNOWN, LOW, HIGH, PIN_SMALL, PIN_LARGE }

    public static void main(String[] args) throws Exception {
        var input = List.of(entry(Coin.ZERO,0,0,false),entry(Coin.UNKNOWN,20,-1,false),
                entry(Coin.LOW,100000,500,false),entry(Coin.PIN_SMALL,100,2,true),
                entry(Coin.HIGH,1,1000,false),entry(Coin.PIN_LARGE,9,7,true));
        var layout = WalletAssetOrder.layout(input,24,9,7,true);
        require(layout.items().stream().filter(i->i.entry()!=null).map(i->i.entry().asset()).toList()
                .equals(List.of(Coin.PIN_LARGE,Coin.PIN_SMALL,Coin.HIGH,Coin.LOW,Coin.UNKNOWN,Coin.ZERO)), "precise value order, no duplicates");
        require(layout.items().get(0).pinnedHeader() && layout.items().get(3).entry()==null
                && !layout.items().get(3).pinnedHeader(), "both section headings");
        require(layout.items().get(3).start()-layout.items().get(2).start()-24==7, "section spacing");
        require(layout.items().get(7).start()+24==layout.height(), "scroll extent");
        var compact = WalletAssetOrder.layout(input,16,9,7,false);
        require(compact.items().size()==6 && compact.items().get(0).start()==0, "compact row remains visible");
        require(WalletAssetOrder.layout(List.of(input.get(0)),24,9,7,true).items().size()==2,"no empty pinned section");
        var sellList=List.of(entry(Coin.ZERO,0,0,false),entry(Coin.HIGH,1,1000,false),
                entry(Coin.PIN_SMALL,0,0,true),entry(Coin.PIN_LARGE,9,7,true)).stream()
                .filter(e->WalletAssetOrder.visible(true,e.pinned(),e.quantity())).toList();
        var sellLayout=WalletAssetOrder.layout(sellList,24,9,7,true);
        require(sellLayout.items().stream().filter(i->i.entry()!=null).map(i->i.entry().asset()).toList()
                .equals(List.of(Coin.PIN_LARGE,Coin.HIGH)), "sell keeps positive free balances and still groups pinned assets");
        require(!WalletAssetOrder.selectable(true,BigDecimal.ZERO)&&!WalletAssetOrder.selectable(true,null)
                &&WalletAssetOrder.selectable(true,BigDecimal.ONE)
                &&WalletAssetOrder.visible(false,false,null)&&WalletAssetOrder.selectable(false,BigDecimal.ZERO),
                "only sell requires a free balance; buy and wallet stay available");
        require(CompactAmounts.portfolioMoney(new BigDecimal("4930000")).equals("4,930,000.00"),
                "portfolio no longer compacts at a million");
        for(String amount:List.of("999999999999999.99","1000000000000000","49999999872269949.66",
                "10000000000000000000000000","99999999999999999999999999999999999999999999999.99")){
            String full=CompactAmounts.portfolioMoney(new BigDecimal(amount));
            require(full.replace(",","").equals(new BigDecimal(amount).setScale(2).toPlainString()),"portfolio never compacts "+amount);
        }
        var source=Files.readString(Path.of("src/main/java/com/sss/cryptoexchange/client/ExchangeScreen.java"));
        require(source.contains("simpleTradeFromChart=action!=0&&tab==Tab.SPOT&&!simpleTradeForm")
                && source.contains("simpleTradeForm&&trading()&&simpleTradeFromChart")
                && source.contains("switchTab(Tab.PORTFOLIO);"), "wallet and chart go back to their own origin");
        System.out.println("Wallet asset ordering, spacing, compact view and navigation checks passed");
    }

    private static WalletAssetOrder.Entry<Coin,Void> entry(Coin coin, int qty, int value, boolean pin){
        return new WalletAssetOrder.Entry<>(coin,BigDecimal.valueOf(qty),value<0?null:BigDecimal.valueOf(value),null,pin);
    }
    private static void require(boolean condition,String message) {
        if(!condition)throw new AssertionError(message);
    }
}
