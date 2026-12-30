package com.sss.cryptoeconomy;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.network.chat.Component;
import net.minecraftforge.common.extensions.IForgeMenuType;

import net.minecraftforge.fml.common.Mod;

import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Standalone suite entry point; all items and blocks have one mod owner. */
@Mod(CryptoEconomy.ID)
public final class CryptoEconomy {
    public static final String ID = "crypto_economy";
    private static final net.minecraftforge.common.ForgeConfigSpec.Builder CLIENT = UnifiedConfig.clientBuilder();
    static final net.minecraftforge.common.ForgeConfigSpec.BooleanValue OUTSIDE_PRICES = CLIENT.define("showPricesOutsideShop", true);
    static final net.minecraftforge.common.ForgeConfigSpec.BooleanValue JADE_PRICES = CLIENT.define("showPricesInJade", true);
    static final net.minecraftforge.common.ForgeConfigSpec.BooleanValue SHOW_BALANCE_HUD = CLIENT.define("showBalanceHud", true);
    enum BalanceHudStyle { MINECRAFT, CRYPTO_ECONOMY }
    static final net.minecraftforge.common.ForgeConfigSpec.EnumValue<BalanceHudStyle> BALANCE_HUD_STYLE =
            CLIENT.defineEnum("balanceHudStyle", BalanceHudStyle.MINECRAFT);
    static final net.minecraftforge.common.ForgeConfigSpec.EnumValue<LaptopDividerStyle> LAPTOP_DIVIDER_STYLE =
            CLIENT.comment("Local laptop launcher divider style, independent of the app theme.")
                    .defineEnum("laptopDividerStyle", LaptopDividerStyle.THEME);
    // Absolute GUI-scaled pixels; rendering clamps to the current window without rewriting this preference.
    static final int BALANCE_HUD_DEFAULT_INSET=0;
    static final net.minecraftforge.common.ForgeConfigSpec.IntValue BALANCE_HUD_X = CLIENT.defineInRange("balanceHudX", BALANCE_HUD_DEFAULT_INSET, 0, Integer.MAX_VALUE);
    static final net.minecraftforge.common.ForgeConfigSpec.IntValue BALANCE_HUD_Y = CLIENT.defineInRange("balanceHudY", BALANCE_HUD_DEFAULT_INSET, 0, Integer.MAX_VALUE);
    
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(ForgeRegistries.ITEMS,ID);
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(ForgeRegistries.MENU_TYPES,ID);
    private static final DeferredRegister<CreativeModeTab> TABS=DeferredRegister.create(Registries.CREATIVE_MODE_TAB,ID);
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(ForgeRegistries.BLOCKS,ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES=DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES,ID);
    private static final DeferredRegister<net.minecraft.world.item.crafting.RecipeSerializer<?>> RECIPES=DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS,ID);
    static final RegistryObject<net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer<LaptopDyeRecipe>> LAPTOP_DYE=RECIPES.register("laptop_dye",()->new net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer<>(LaptopDyeRecipe::new));
    static final RegistryObject<LaptopBlock> LAPTOP_BLOCK=BLOCKS.register("laptop",LaptopBlock::new);
    static final RegistryObject<BlockEntityType<LaptopFinish>> LAPTOP_FINISH=BLOCK_ENTITIES.register("laptop",
            ()->BlockEntityType.Builder.of(LaptopFinish::new,LAPTOP_BLOCK.get()).build(null));
    static final RegistryObject<Item> LAPTOP=ITEMS.register("laptop",
            ()->new BlockItem(LAPTOP_BLOCK.get(),new Item.Properties()));
    static final RegistryObject<Item> LAPTOP_MONITOR=ITEMS.register("laptop_monitor",()->new Item(new Item.Properties()));
    static final RegistryObject<Item> LAPTOP_KEYBOARD=ITEMS.register("laptop_keyboard",()->new Item(new Item.Properties()));
    static final RegistryObject<Item> RAW_SILICON=ITEMS.register("raw_silicon",()->new Item(new Item.Properties()));
    static final RegistryObject<Item> PROCESSED_SILICON=ITEMS.register("processed_silicon",()->new Item(new Item.Properties()));
    static final RegistryObject<Item> LAPTOP_PROCESSOR=ITEMS.register("laptop_processor",()->new Item(new Item.Properties()));
    static final RegistryObject<Item> LAPTOP_MOTHERBOARD=ITEMS.register("laptop_motherboard",()->new Item(new Item.Properties()));
    static final RegistryObject<MenuType<LaptopMenu>> LAPTOP_MENU=MENUS.register("laptop",
            ()->IForgeMenuType.create(LaptopMenu::fromNetwork));
    static final RegistryObject<MenuType<LaptopGamblingMenu>> LAPTOP_GAMES_MENU=MENUS.register("laptop_gambling",
            ()->IForgeMenuType.create(LaptopGamblingMenu::fromNetwork));
    static final RegistryObject<MenuType<MiningPayoutMenu>> PAYOUT_MENU=MENUS.register("mining_payout",
            ()->IForgeMenuType.create(MiningPayoutMenu::fromNetwork));

    static final RegistryObject<MarketInterfaceBlock> MARKET_BLOCK=BLOCKS.register("market_interface",MarketInterfaceBlock::new);
    static final RegistryObject<Item> MARKET_ITEM=ITEMS.register("market_interface",
            ()->new BlockItem(MARKET_BLOCK.get(),new Item.Properties()));
    static final RegistryObject<MarketInterfaceBlock> ADVANCED_MARKET_BLOCK=BLOCKS.register("advanced_market_interface",()->new MarketInterfaceBlock(1.5f));
    static final RegistryObject<Item> ADVANCED_MARKET_ITEM=ITEMS.register("advanced_market_interface",
            ()->new BlockItem(ADVANCED_MARKET_BLOCK.get(),new Item.Properties()));
    static final RegistryObject<BlockEntityType<MarketInterfaceEntity>> MARKET_ENTITY=BLOCK_ENTITIES.register("market_interface",
            ()->BlockEntityType.Builder.of(MarketInterfaceEntity::new,MARKET_BLOCK.get(),ADVANCED_MARKET_BLOCK.get()).build(null));
    static final RegistryObject<MeMarketInterfaceBlock> ME_MARKET_BLOCK=BLOCKS.register("me_market_interface",MeMarketInterfaceBlock::new);
    static final RegistryObject<Item> ME_MARKET_ITEM=ITEMS.register("me_market_interface",
            ()->new BlockItem(ME_MARKET_BLOCK.get(),new Item.Properties()){
                @Override public void appendHoverText(net.minecraft.world.item.ItemStack stack, net.minecraft.world.level.Level level,
                                                       java.util.List<Component> lines, net.minecraft.world.item.TooltipFlag flag){
                    super.appendHoverText(stack,level,lines,flag);
                    lines.add(Component.translatable("crypto_economy.me_market.hint").withStyle(net.minecraft.ChatFormatting.GRAY));
                    MarketItemOwner.append(stack,lines::add);
                }
            });
    static final RegistryObject<BlockEntityType<MeMarketInterfaceEntity>> ME_MARKET_ENTITY=BLOCK_ENTITIES.register("me_market_interface",
            ()->BlockEntityType.Builder.of(MeMarketInterfaceEntity::new,ME_MARKET_BLOCK.get()).build(null));
    static final RegistryObject<MenuType<MarketInterfaceMenu>> MARKET_MENU=MENUS.register("market_interface",
            ()->IForgeMenuType.create(MarketInterfaceMenu::fromNetwork));
    static final RegistryObject<MenuType<MarketInterfaceMenu>> ADVANCED_MARKET_MENU=MENUS.register("advanced_market_interface",
            ()->IForgeMenuType.create(MarketInterfaceMenu::advancedFromNetwork));
    static final RegistryObject<CreativeModeTab> TAB=TABS.register("economy",()->CreativeModeTab.builder()
            .title(Component.translatable("crypto_economy.tab")).icon(()->LAPTOP.get().getDefaultInstance())
            .displayItems((params,out)->{
                out.accept(LAPTOP.get());
                out.accept(LAPTOP_MONITOR.get());
                out.accept(LAPTOP_KEYBOARD.get());
                out.accept(RAW_SILICON.get());
                out.accept(PROCESSED_SILICON.get());
                out.accept(LAPTOP_PROCESSOR.get());
                out.accept(LAPTOP_MOTHERBOARD.get());
                out.accept(MARKET_ITEM.get());
                out.accept(ADVANCED_MARKET_ITEM.get());
                out.accept(ME_MARKET_ITEM.get());
                com.sss.mining.Mining.appendCreativeItems(out);
            }).build());

    /** Sends the final construction acknowledgement only to the order owner. */
    public static void realtyCompleted(net.minecraft.server.level.ServerPlayer player, java.util.UUID request,
                                       String name, long cents){
        ShopWire.realtyCompleted(player,request,name,cents);
    }

    public CryptoEconomy(){
        var bus=FMLJavaModLoadingContext.get().getModEventBus();
        BLOCKS.register(bus);
        BLOCK_ENTITIES.register(bus);
        ITEMS.register(bus);
        MENUS.register(bus);
        RECIPES.register(bus);
        ShopWire.init();
        AchievementWire.init();
        TeamWire.init();
        ShopResearch.initTeamResearch();
        com.sss.cryptoeconomy.teams.TeamData.setBalanceChangedHook(server->{
            LaptopMenu.refreshShopAccounts(server);
            com.sss.cryptoexchange.economy.TeamExchangeBalances.refresh(server);
        });
        com.sss.cryptoeconomy.realty.RealtyMultiplayer.init();
        com.sss.cryptoeconomy.realty.RealtyOrdersWire.init();
        TABS.register(bus);
        // Load all modules under this Forge mod owner.
        com.sss.cryptoexchange.CryptoExchange.register(bus);
        com.sss.mining.Mining.register(bus);
        com.sss.gambling.GamblingApp.register(bus);
        UnifiedConfig.register();
    }
}
