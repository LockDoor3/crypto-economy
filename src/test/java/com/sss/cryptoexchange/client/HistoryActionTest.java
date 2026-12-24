package com.sss.cryptoexchange.client;

public final class HistoryActionTest {
    public static void main(String[] args) {
        for (String op : new String[]{"SET", "GIVE", "TAKE"}) {
            if (!HistoryAction.isCheats(op)) throw new AssertionError(op);
        }
        for (String op : new String[]{"TRANSFER", "SPOT_TRANSFER", "MINING_CREDIT", "PAYOUT", "GAME_WALLET",
                "SPOT_BUY", "SPOT_SELL", "SPOT_ORDER", "SPOT_LIMIT", "SPOT_CANCEL", "SHOP_PURCHASE",
                "SHOP_SALE", "REALTY_PURCHASE", "REALTY_REFUND", "FUT_OPEN", "FUT_CLOSE",
                "FUT_LIQUIDATE", "BUY_USDT", "SELL_USDT", "", null}) {
            if (HistoryAction.isCheats(op)) throw new AssertionError("Incorrect cheat label: " + op);
        }
        System.out.println("HistoryAction: admin operations only; legitimate history is unchanged.");
    }
}
