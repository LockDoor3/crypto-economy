package com.sss.cryptoeconomy;

import java.util.Random;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.TranslatableContents;

/** The owner label wire format and rendering work without loading Jade or a client. */
public final class BlockOwnerTooltipTest {
    private static int checks;
    private static void check(boolean ok, String reason) {
        checks++;
        if (!ok) throw new AssertionError(reason);
    }
    private static Component nameArg(String wire) {
        var line = BlockOwnerTooltip.component(wire);
        check(line != null && line.getContents() instanceof TranslatableContents, "missing owner line");
        var data = (TranslatableContents)line.getContents();
        check(data.getKey().equals("crypto_economy.market.owner_label"), "incorrect owner label");
        check(TextColor.fromLegacyFormat(net.minecraft.ChatFormatting.GRAY).equals(line.getStyle().getColor()), "owner label color");
        check(data.getArgs().length == 1 && data.getArgs()[0] instanceof Component, "one component name argument");
        return (Component)data.getArgs()[0];
    }
    private static void known(String value) {
        check(BlockOwnerTooltip.validName(value), "rejected valid username");
        Component name = nameArg(value);
        check(value.equals(name.getString()), "changed username");
        check(TextColor.fromLegacyFormat(net.minecraft.ChatFormatting.GREEN).equals(name.getStyle().getColor()), "known owner's name must be green");
    }
    private static void state(String value, String translation) {
        check(!BlockOwnerTooltip.validName(value), "special state overlaps usernames");
        Component name = nameArg(value);
        check(name.getContents() instanceof TranslatableContents t && translation.equals(t.getKey()), "incorrect state");
    }
    public static void main(String[] args) {
        known("a"); known("_"); known("Owner_1234"); known("a".repeat(16));
        state(BlockOwnerTooltip.UNKNOWN, "crypto_economy.market.owner_unknown");
        state(BlockOwnerTooltip.UNASSIGNED, "crypto_economy.market.owner_unassigned");
        for (String value : new String[]{null, "", "a".repeat(17), "a b", "a\nb", "a\rb", "a\tb", "Owner\u00a7a", "a\u0000",
                "owner-name", "owner:name", "owner/account", "\u0410lice", "\ud83d\ude00", "00000000-0000-0000-0000-000000000000"}) {
            check(!BlockOwnerTooltip.validName(value), "invalid wire username accepted");
            check(BlockOwnerTooltip.component(value) == null, "invalid owner payload rendered");
        }
        // Every possible single UTF-16 code unit. Formatting/control characters and
        // confusable Unicode letters must not be interpreted as Minecraft usernames.
        for (int c = Character.MIN_VALUE; c <= Character.MAX_VALUE; c++) {
            boolean valid = c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_';
            check(BlockOwnerTooltip.validName(Character.toString((char)c)) == valid, "character policy changed: " + c);
        }
        var rng = new Random(0x2204);
        for (int i=0; i<1000; i++) {
            int length=rng.nextInt(22);
            StringBuilder name=new StringBuilder(length);
            for (int j=0; j<length; j++) name.append((char)('0'+rng.nextInt(80)));
            String value=name.toString();
            boolean valid=length > 0 && length <= 16 && value.chars().allMatch(c ->
                    c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_');
            check(BlockOwnerTooltip.validName(value)==valid, "random username policy changed");
        }
        System.out.println("BlockOwnerTooltipTest PASS " + checks + " checks");
    }
}
