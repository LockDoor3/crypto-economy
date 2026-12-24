package com.sss.cryptoeconomy;

import java.nio.file.Files;
import java.nio.file.Path;

public final class ShopPayoutHomeRouteTest {
    public static void main(String[] args) throws Exception {
        var root=Path.of("src/main/java/com/sss/cryptoeconomy");
        String shop=Files.readString(root.resolve("LaptopShopScreen.java"));
        String payout=Files.readString(root.resolve("MiningPayoutScreen.java"));
        String menu=Files.readString(root.resolve("LaptopMenu.java"));
        check(shop.contains("button->queueBack(),") && shop.contains("menuNavigation.request(\"back\",()->!hasDialog()&&menu.getCarried().isEmpty()&&!backWaiting(),this::back)") &&
                shop.contains("if(key==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE){back();return true;}") &&
                shop.contains("handleInventoryButtonClick(menu.containerId,LaptopMenu.BACK)"), "shop Escape and X share back");
        check(shop.contains("if(key==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE)activateDialogAction(ShopDialogFocus.CANCEL)")
                &&shop.contains("options.keyInventory.matches(ceInput)"), "shop confirmation and E unchanged");
        check(menu.contains("buyer.containerMenu!=this||!stillValid(buyer)")&&menu.contains("super.removed(player)")
                &&menu.contains("if(index==BACK){openLauncher(buyer,laptop);return true;}"), "shop uses validated menu switch and regular cleanup");
        check(payout.contains("ignored -> menuNavigation.request(\"back\",()->request(MiningPayoutMenu.BACK))") &&
                payout.replace("\r\n","\n").contains("if(key==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE){\n            menuNavigation.request(\"back\",()->request(MiningPayoutMenu.BACK));"), "mining main and history share home route");
        System.out.println("Shop and mining payouts: common X/Escape routes and guards passed.");
    }
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
}
