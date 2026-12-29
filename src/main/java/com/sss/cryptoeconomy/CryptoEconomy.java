package com.sss.cryptoeconomy;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;

import net.neoforged.fml.common.Mod;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

/** Standalone suite entry point; all items and blocks have one mod owner. */
@Mod(CryptoEconomy.ID)
public final class CryptoEconomy {
    public static final String ID = "crypto_economy";
    private static final net.neoforged.neoforge.common.ModConfigSpec.Builder CLIENT = UnifiedConfig.clientBuilder();
    static final net.neoforged.neoforge.common.ModConfigSpec.BooleanValue OUTSIDE_PRICES = CLIENT.define("showPricesOutsideShop", true);
    static final net.neoforged.neoforge.common.ModConfigSpec.BooleanValue JADE_PRICES = CLIENT.define("showPricesInJade", true);
    static final net.neoforged.neoforge.common.ModConfigSpec.BooleanValue SHOW_BALANCE_HUD = CLIENT.define("showBalanceHud", true);
    enum BalanceHudStyle { MINECRAFT, CRYPTO_ECONOMY }
    static final net.neoforged.neoforge.common.ModConfigSpec.EnumValue<BalanceHudStyle> BALANCE_HUD_STYLE =
            CLIENT.defineEnum("balanceHudStyle", BalanceHudStyle.MINECRAFT);
    static final net.neoforged.neoforge.common.ModConfigSpec.EnumValue<LaptopDividerStyle> LAPTOP_DIVIDER_STYLE =
            CLIENT.comment("Local laptop launcher divider style, independent of the app theme.")
                    .defineEnum("laptopDividerStyle", LaptopDividerStyle.THEME);
    // Absolute GUI-scaled pixels; rendering clamps to the current window without rewriting this preference.
    static final int BALANCE_HUD_DEFAULT_INSET=0;
    static final net.neoforged.neoforge.common.ModConfigSpec.IntValue BALANCE_HUD_X = CLIENT.defineInRange("balanceHudX", BALANCE_HUD_DEFAULT_INSET, 0, Integer.MAX_VALUE);
    static final net.neoforged.neoforge.common.ModConfigSpec.IntValue BALANCE_HUD_Y = CLIENT.defineInRange("balanceHudY", BALANCE_HUD_DEFAULT_INSET, 0, Integer.MAX_VALUE);
    
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(Registries.ITEM,ID);
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,ID);
    private static final DeferredRegister<CreativeModeTab> TABS=DeferredRegister.create(Registries.CREATIVE_MODE_TAB,ID);
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(Registries.BLOCK,ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,ID);
    private static final DeferredRegister<net.minecraft.world.item.crafting.RecipeSerializer<?>> RECIPES=DeferredRegister.create(Registries.RECIPE_SERIALIZER,ID);
    static final DeferredHolder<net.minecraft.world.item.crafting.RecipeSerializer<?>, net.minecraft.world.item.crafting.RecipeSerializer<LaptopDyeRecipe>> LAPTOP_DYE=RECIPES.register("laptop_dye",()->new net.minecraft.world.item.crafting.RecipeSerializer<>(com.mojang.serialization.MapCodec.unit(LaptopDyeRecipe::new),net.minecraft.network.codec.StreamCodec.of((buf,recipe)->{},buf->new LaptopDyeRecipe())));
    static final DeferredHolder<Block,LaptopBlock> LAPTOP_BLOCK=BLOCKS.register("laptop",id->new LaptopBlock(BlockBehaviour.Properties.of().setId(net.minecraft.resources.ResourceKey.create(Registries.BLOCK,id))));
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<LaptopFinish>> LAPTOP_FINISH=BLOCK_ENTITIES.register("laptop",
            ()->new BlockEntityType<>(LaptopFinish::new,LAPTOP_BLOCK.get()));
    static final DeferredHolder<Item,Item> LAPTOP=ITEMS.register("laptop",id->new BlockItem(LAPTOP_BLOCK.get(),new Item.Properties().setId(net.minecraft.resources.ResourceKey.create(Registries.ITEM,id)).useBlockDescriptionPrefix()){
                @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display, java.util.function.Consumer<Component> lines, net.minecraft.world.item.TooltipFlag flag){
                    super.appendHoverText(stack,context,display,lines,flag);
                    lines.accept(Component.translatable("crypto_economy.laptop.open_hint").withStyle(net.minecraft.ChatFormatting.GRAY));
                }
            });
    static final DeferredHolder<Item,Item> LAPTOP_MONITOR=ITEMS.register("laptop_monitor",id->new Item(new Item.Properties().setId(net.minecraft.resources.ResourceKey.create(Registries.ITEM,id))));
    static final DeferredHolder<Item,Item> LAPTOP_KEYBOARD=ITEMS.register("laptop_keyboard",id->new Item(new Item.Properties().setId(net.minecraft.resources.ResourceKey.create(Registries.ITEM,id))));
    static final DeferredHolder<Item,Item> RAW_SILICON=ITEMS.register("raw_silicon",id->new Item(new Item.Properties().setId(net.minecraft.resources.ResourceKey.create(Registries.ITEM,id))));
    static final DeferredHolder<Item,Item> PROCESSED_SILICON=ITEMS.register("processed_silicon",id->new Item(new Item.Properties().setId(net.minecraft.resources.ResourceKey.create(Registries.ITEM,id))));
    static final DeferredHolder<Item,Item> LAPTOP_PROCESSOR=ITEMS.register("laptop_processor",id->new Item(new Item.Properties().setId(net.minecraft.resources.ResourceKey.create(Registries.ITEM,id))));
    static final DeferredHolder<Item,Item> LAPTOP_MOTHERBOARD=ITEMS.register("laptop_motherboard",id->new Item(new Item.Properties().setId(net.minecraft.resources.ResourceKey.create(Registries.ITEM,id))));
    static final DeferredHolder<MenuType<?>,MenuType<LaptopMenu>> LAPTOP_MENU=MENUS.register("laptop",
            ()->IMenuTypeExtension.create(LaptopMenu::fromNetwork));
    static final DeferredHolder<MenuType<?>,MenuType<LaptopGamblingMenu>> LAPTOP_GAMES_MENU=MENUS.register("laptop_gambling",
            ()->IMenuTypeExtension.create(LaptopGamblingMenu::fromNetwork));
    static final DeferredHolder<MenuType<?>,MenuType<MiningPayoutMenu>> PAYOUT_MENU=MENUS.register("mining_payout",
            ()->IMenuTypeExtension.create(MiningPayoutMenu::fromNetwork));

    static final DeferredHolder<Block,MarketInterfaceBlock> MARKET_BLOCK=BLOCKS.register("market_interface",id->new MarketInterfaceBlock(3f,BlockBehaviour.Properties.of().setId(net.minecraft.resources.ResourceKey.create(Registries.BLOCK,id))));
    static final DeferredHolder<Item,Item> MARKET_ITEM=ITEMS.register("market_interface",id->new BlockItem(MARKET_BLOCK.get(),new Item.Properties().setId(net.minecraft.resources.ResourceKey.create(Registries.ITEM,id)).useBlockDescriptionPrefix()));
    static final DeferredHolder<Block,MarketInterfaceBlock> ADVANCED_MARKET_BLOCK=BLOCKS.register("advanced_market_interface",id->new MarketInterfaceBlock(1.5f,BlockBehaviour.Properties.of().setId(net.minecraft.resources.ResourceKey.create(Registries.BLOCK,id))));
    static final DeferredHolder<Item,Item> ADVANCED_MARKET_ITEM=ITEMS.register("advanced_market_interface",id->new BlockItem(ADVANCED_MARKET_BLOCK.get(),new Item.Properties().setId(net.minecraft.resources.ResourceKey.create(Registries.ITEM,id)).useBlockDescriptionPrefix()));
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<MarketInterfaceEntity>> MARKET_ENTITY=BLOCK_ENTITIES.register("market_interface",
            ()->new BlockEntityType<>(MarketInterfaceEntity::new,MARKET_BLOCK.get(),ADVANCED_MARKET_BLOCK.get()));
    static final DeferredHolder<Block,MeMarketInterfaceBlock> ME_MARKET_BLOCK=BLOCKS.register("me_market_interface",
            id->new MeMarketInterfaceBlock(BlockBehaviour.Properties.of().setId(net.minecraft.resources.ResourceKey.create(Registries.BLOCK,id))));
    static final DeferredHolder<Item,Item> ME_MARKET_ITEM=ITEMS.register("me_market_interface",
            id->new BlockItem(ME_MARKET_BLOCK.get(),new Item.Properties().setId(net.minecraft.resources.ResourceKey.create(Registries.ITEM,id)).useBlockDescriptionPrefix()){
                @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display,
                                                      java.util.function.Consumer<Component> lines, net.minecraft.world.item.TooltipFlag flag){
                    super.appendHoverText(stack,context,display,lines,flag);
                    lines.accept(Component.translatable("crypto_economy.me_market.hint").withStyle(net.minecraft.ChatFormatting.GRAY));
                    MarketItemOwner.append(stack,lines);
                }
            });
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<MeMarketInterfaceEntity>> ME_MARKET_ENTITY=BLOCK_ENTITIES.register("me_market_interface",
            ()->new BlockEntityType<>(MeMarketInterfaceEntity::new,true,ME_MARKET_BLOCK.get()));
    static final DeferredHolder<MenuType<?>,MenuType<MarketInterfaceMenu>> MARKET_MENU=MENUS.register("market_interface",
            ()->IMenuTypeExtension.create(MarketInterfaceMenu::fromNetwork));
    static final DeferredHolder<MenuType<?>,MenuType<MarketInterfaceMenu>> ADVANCED_MARKET_MENU=MENUS.register("advanced_market_interface",
            ()->IMenuTypeExtension.create(MarketInterfaceMenu::advancedFromNetwork));
    static final DeferredHolder<CreativeModeTab,CreativeModeTab> TAB=TABS.register("economy",()->CreativeModeTab.builder()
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

    public CryptoEconomy(IEventBus bus, ModContainer container){
        BLOCKS.register(bus);
        BLOCK_ENTITIES.register(bus);
        ITEMS.register(bus);
        MENUS.register(bus);
        RECIPES.register(bus);
        ShopWire.init(bus);
        AchievementWire.init(bus);
        TeamWire.init(bus);
        ShopResearch.initTeamResearch();
        com.sss.cryptoeconomy.teams.TeamData.setBalanceChangedHook(server->{
            LaptopMenu.refreshShopAccounts(server);
            com.sss.cryptoexchange.economy.TeamExchangeBalances.refresh(server);
        });
        com.sss.cryptoeconomy.realty.RealtyMultiplayer.init(bus);
        com.sss.cryptoeconomy.realty.RealtyOrdersWire.init(bus);
        TABS.register(bus);
        // Load all modules under this Forge mod owner.
        com.sss.cryptoexchange.CryptoExchange.register(bus);
        com.sss.mining.Mining.register(bus);
        com.sss.gambling.GamblingApp.register(bus);
        UnifiedConfig.register(container);
        bus.addListener(MarketInterfaceEntity::registerCapabilities);
        bus.addListener(MeMarketInterfaceEntity::registerCapabilities);
    }
}
