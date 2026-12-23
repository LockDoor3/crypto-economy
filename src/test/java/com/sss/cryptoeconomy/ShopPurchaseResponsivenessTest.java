package com.sss.cryptoeconomy;

import java.nio.file.Files;
import java.nio.file.Path;

public final class ShopPurchaseResponsivenessTest {
    public static void main(String[] args) throws Exception {
        String source=Files.readString(Path.of("src/main/java/com/sss/cryptoeconomy/LaptopMenu.java"))
                .replace("\r\n","\n");
        assertSequence(source,"void acceptQuickPurchase(", "void acceptPurchase(");
        assertSequence(source,"void acceptPurchase(", "private static String itemId(");
        require(source.contains("int sequence=++balanceRefreshSequence")
                &&source.contains("sequence==balanceRefreshSequence&&buyer.containerMenu==this&&stillValid(buyer)"),
                "only a current-generation balance update may apply");
        System.out.println("Shop purchase routes confirm the debit and deliver before nonblocking balance synchronization.");
    }

    private static void assertSequence(String source,String start,String end){
        int from=source.indexOf(start), to=source.indexOf(end,from+1);
        require(from>=0&&to>from,"locate purchase path "+start);
        String method=source.substring(from,to);
        int debit=method.indexOf("deliverPurchase(buyer,");
        int sync=method.indexOf("broadcastChanges();");
        int refresh=method.indexOf("refreshBalanceAsync(buyer);");
        require(debit>=0&&debit<sync&&sync<refresh,"payment, delivery, then asynchronous display update");
        require(!method.substring(sync).contains("refreshBalance(buyer)"),"no second waiting point after delivery");
    }

    private static void require(boolean valid,String message){if(!valid)throw new AssertionError(message);}
}
