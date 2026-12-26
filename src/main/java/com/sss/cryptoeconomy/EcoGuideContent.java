package com.sss.cryptoeconomy;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.registries.BuiltInRegistries;

/** Client-side guide index. Resolve icons and recipe outputs after the item registry is ready. */
public final class EcoGuideContent {
    public record Page(String id, Component category, ItemStack icon, Component title,
                       List<Component> paragraphs, List<ResourceLocation> recipes) {}

    private static final String MOD = "crypto_economy";
    private static final String PREFIX = "guide.crypto_economy.";
    private EcoGuideContent() {}

    public static List<Page> pages() { return Index.PAGES; }

    /** Return the guide article, rather than a namespace-wide shortcut on unrelated items. */
    public static String pageFor(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id != null && MOD.equals(id.getNamespace()) ? article(id.getPath()) : null;
    }

    private static String article(String path) {
        String p = path.toLowerCase(Locale.ROOT);
        if (p.equals("laptop")) return "laptop";
        if (p.contains("cassette") || p.startsWith("gpu_module_") || p.contains("server_blade")) return "cassette";
        if (p.equals("asic") || p.startsWith("asic_") || p.contains("_asic_") || p.endsWith("_asic")) return "asic";
        if (p.contains("server") && (p.contains("rig") || p.contains("miner") || p.contains("farm"))) return "server_miner";
        if (p.contains("basic_mining") || p.equals("mining_rig") || p.equals("mining_farm")) return "basic_miner";
        if (p.startsWith("gpu_") || p.contains("graphics_card") || p.contains("rtx_") || p.contains("cmp_")) return "gpu";
        if ((p.contains("config") || p.contains("settings")) && p.contains("card")) return "config_card";
        if (p.contains("upgrade") || p.contains("muffl") || p.contains("noise_suppress")
                || p.contains("energy_efficien") || p.equals("speed_card")) return "upgrades";
        if (p.contains("market_interface") || p.contains("market_link")) return "market";
        if (p.contains("silicon") || p.contains("processor") || p.contains("motherboard")
                || p.contains("keyboard") || p.contains("monitor") || p.equals("cpu")) return "components";
        return null;
    }

    private static final class Index {
        static final List<ResourceLocation> MOD_ITEMS = BuiltInRegistries.ITEM.keySet().stream()
                .filter(key -> MOD.equals(key.getNamespace()))
                .sorted(Comparator.comparing(ResourceLocation::getPath)).toList();
        static final List<Page> PAGES = List.of(
                page("home","start",Items.BOOK,2),
                page("laptop","laptop",Items.BOOK,5,"components","shop","exchange","payouts","games","realty","achievements"),
                page("components","laptop",Items.QUARTZ,3,"laptop"),
                page("achievements","laptop",Items.NETHERITE_INGOT,2,"laptop","realty","shop","payouts","exchange","games"),
                page("gpu","hardware",Items.REDSTONE,3,"basic_miner"),
                page("cassette","hardware",Items.IRON_INGOT,4,"server_miner"),
                page("upgrades","hardware",Items.REDSTONE_TORCH,3,"asic"),
                page("config_card","hardware",Items.PAPER,3,"market"),
                page("basic_miner","mining",Items.FURNACE,4,"gpu","payouts"),
                page("server_miner","mining",Items.IRON_BLOCK,4,"cassette","payouts"),
                page("asic","mining",Items.BLAST_FURNACE,3,"upgrades","payouts"),
                page("payouts","mining",Items.GOLD_NUGGET,4,"exchange"),
                page("shop","shop",Items.EMERALD,6,"market"),
                page("market","shop",Items.HOPPER,4,"shop","config_card"),
                page("exchange","exchange",Items.GOLD_INGOT,7,"exchange_spot","exchange_futures","exchange_portfolio","exchange_history","payouts"),
                page("exchange_spot","exchange",Items.EMERALD,5,"exchange","exchange_futures","exchange_history"),
                page("exchange_futures","exchange",Items.BLAZE_ROD,5,"exchange_spot","exchange_portfolio","exchange_history"),
                page("exchange_portfolio","exchange",Items.CHEST,5,"exchange_spot","exchange_futures","exchange_history"),
                page("exchange_history","exchange",Items.BOOK,4,"exchange_spot","exchange_futures","exchange_portfolio"),
                page("realty_import","realty",Items.PAPER,4,"realty"),
                page("realty","realty",Items.BRICKS,5,"realty_import","realty_settings","realty_prices","realty_errors","laptop","shop"),
                page("realty_settings","realty",Items.COMPASS,3,"realty"),
                page("realty_errors","realty",Items.BARRIER,6,"realty"),
                page("realty_prices","realty",Items.GOLD_INGOT,4,"realty"),
                page("games","games",Items.FIREWORK_STAR,5,"laptop","slots"),
                page("slots","games",Items.GOLD_INGOT,3,"games")
        );
    }

    private static Page page(String id, String group, Item fallbackIcon, int n, String... related) {
        List<ResourceLocation> itemIds = Index.MOD_ITEMS.stream()
                .filter(key -> id.equals(article(key.getPath())))
                .sorted(Comparator.comparingInt((ResourceLocation key) -> recipeOrder(id,key.getPath()))
                        .thenComparing(ResourceLocation::getPath)).toList();
        Item icon = itemIds.isEmpty() ? null : BuiltInRegistries.ITEM.getOptional(itemIds.get(0)).orElse(null);
        ArrayList<Component> text = new ArrayList<>();
        for (int i = 1; i <= n; i++) text.add(Component.translatable(PREFIX + id + ".p" + i));
        for (String target : related) {
            text.add(Component.translatable(PREFIX + "see", Component.translatable(PREFIX + target + ".title"))
                    .withStyle(s -> s.withColor(0x40D8E9).withClickEvent(new ClickEvent(
                            ClickEvent.Action.OPEN_URL, "guide://page/" + target))));
        }
        return new Page(id, Component.translatable(PREFIX + "category." + group),
                new ItemStack(icon == null || icon == Items.AIR ? fallbackIcon : icon),
                Component.translatable(PREFIX + id + ".title"), List.copyOf(text), itemIds);
    }

    private static int recipeOrder(String article, String item) {
        if (!"components".equals(article)) return item.startsWith("advanced_") ? 1 : 0;
        if (item.contains("silicon")) return item.contains("raw") || item.contains("unprocessed") ? 0 : 1;
        if (item.contains("processor") || item.equals("cpu")) return 2;
        if (item.contains("motherboard")) return 3;
        if (item.contains("monitor")) return 4;
        return 5;
    }
}
