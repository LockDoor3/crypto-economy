package com.sss.cryptoeconomy;

import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.network.chat.Component;

/** Check the native NeoForge menu-provider switch and all four laptop routes. */
public final class LaptopCursorTransitionTest {
    private static void check(boolean yes, String message) {
        if (!yes) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        Component title = Component.literal("Laptop");
        int[] openedWith = {-1};
        var seamless = new LaptopMenuProvider((id, inventory, player) -> {
            openedWith[0] = id;
            return null;
        }, title, true);
        check(!seamless.shouldTriggerClientSideContainerClosingOnOpen(), "laptop transition must avoid close packet");
        check(seamless.getDisplayName() == title, "title preserved");
        seamless.createMenu(42, null, null);
        check(openedWith[0] == 42, "menu constructor still invoked with actual ID");
        var vanilla = new LaptopMenuProvider((id, inventory, player) -> null, title, false);
        check(vanilla.shouldTriggerClientSideContainerClosingOnOpen(), "non-laptop transition keeps normal close");
        var root = Path.of("src/main/java/com/sss");
        for (String file : new String[]{"cryptoeconomy/LaptopMenu.java", "cryptoeconomy/LaptopGamblingMenu.java",
                "cryptoeconomy/MiningPayoutMenu.java"})
            check(Files.readString(root.resolve(file)).contains("player.openMenu(LaptopMenuProvider.forLaptop(player,true,"),
                    file+" must use native seamless transition");
        String exchange = Files.readString(root.resolve("cryptoexchange/economy/ExchangeMenu.java"));
        check(exchange.contains("LaptopMenuProvider.forLaptop(player,origin != null,"), "standalone exchange is excluded");
        System.out.println("PASS: native close-packet policy, delegated menu constructor, all four laptop server routes");
    }
}
