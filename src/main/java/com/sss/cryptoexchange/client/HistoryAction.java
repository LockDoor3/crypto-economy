package com.sss.cryptoexchange.client;

/** The authoritative wallet operation, not the amount or currency, identifies an administrator adjustment. */
final class HistoryAction {
    private HistoryAction() {}

    static boolean isCheats(String operation) {
        return "SET".equals(operation) || "GIVE".equals(operation) || "TAKE".equals(operation);
    }
}
