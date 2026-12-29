package com.sss.cryptoeconomy;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.sss.gambling.GamblingCommands;
import com.sss.cryptoeconomy.achievement.AchievementRules.Category;
import com.sss.cryptoeconomy.achievement.AchievementRules.Tier;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.arguments.EntityArgument;
import com.sss.cryptoexchange.economy.EconomyLifecycle;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.bus.api.SubscribeEvent;

@net.neoforged.fml.common.EventBusSubscriber(modid = CryptoEconomy.ID)
public final class CryptoEconomyCommands {
    public static final String CRYPTO_BRANCH = "crypto";
    public static final String CRYPTO_PATH = CryptoEconomy.ID + " " + CRYPTO_BRANCH + " ";
    public static final String CRYPTO_CLICK_PREFIX = "/" + CRYPTO_PATH;
    private static final String LANG = "crypto_economy.command."; 

    private CryptoEconomyCommands() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal(CryptoEconomy.ID)
                .executes(context -> show(context.getSource(), "root"))
                .then(EconomyLifecycle.commandTree())
                .then(GamblingCommands.commandTree())
                .then(shopTree(event.getBuildContext()))
                .then(achievementTree())
                .then(MeMarketCommands.tree())
                .then(TeamMarketCommands.tree())
                .then(Commands.literal("gui")
                        .requires(source->source.getEntity() instanceof ServerPlayer player&&canOpenGui(player))
                        .executes(context->LaptopMenu.openCommandGui(context.getSource().getPlayerOrException())?1:0))
                .then(Commands.literal("dumpmissingusdt")
                        .requires(CryptoEconomyCommands::canManagePrices)
                        .executes(context->dumpMissingUsdt(context.getSource())))
                .then(Commands.literal("settings").executes(context -> show(context.getSource(),
                        canManagePrices(context.getSource()) ? "settings" : "settings_public"))
                    .then(Commands.literal("live_crypto").requires(source->source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))
                        .executes(context->liveCryptoStatus(context.getSource()))
                        .then(Commands.literal("on").executes(context->setLiveCrypto(context.getSource(),true)))
                        .then(Commands.literal("off").executes(context->setLiveCrypto(context.getSource(),false))))
                    .then(Commands.literal("mining").requires(source->source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))
                        .executes(ctx->miningEnabled(ctx.getSource(),null))
                        .then(Commands.literal("on").executes(ctx->miningEnabled(ctx.getSource(),true)))
                        .then(Commands.literal("off").executes(ctx->miningEnabled(ctx.getSource(),false)))
                        .then(Commands.literal("payout_multiplier")
                            .executes(ctx->miningMultiplier(ctx.getSource(),null))
                            .then(Commands.literal("reset").executes(ctx->miningMultiplier(ctx.getSource(),"1")))
                            .then(Commands.argument("value",StringArgumentType.word()).executes(ctx->
                                miningMultiplier(ctx.getSource(),StringArgumentType.getString(ctx,"value"))))))
                    .then(Commands.literal("achievements").requires(CryptoEconomyCommands::canManagePrices)
                        .executes(ctx->achievementEnabled(ctx.getSource(),null))
                        .then(Commands.literal("on").executes(ctx->achievementEnabled(ctx.getSource(),true)))
                        .then(Commands.literal("off").executes(ctx->achievementEnabled(ctx.getSource(),false))))
                    .then(Commands.literal("realty").requires(source->source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))
                        .executes(context->realtyStatus(context.getSource()))
                        .then(Commands.literal("on").executes(context->setRealty(context.getSource(),true)))
                        .then(Commands.literal("off").executes(context->setRealty(context.getSource(),false))))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> achievementTree(){
        var root=Commands.literal("achievement").requires(CryptoEconomyCommands::canManagePrices)
            .executes(ctx->{
                if(!canManagePrices(ctx.getSource()))return 0;
                ctx.getSource().sendSuccess(()->Component.translatable("crypto_economy.achievement.command.help"),false);
                return 1;
            });
        for(Category category:Category.values()){
            var branch=Commands.literal(category.name().toLowerCase(java.util.Locale.ROOT));
            for(Tier tier:Tier.values()){
                branch.then(achievementTarget(Commands.literal(tier.name().toLowerCase(java.util.Locale.ROOT)),category,tier));
            }
            root.then(branch);
        }
        // Literal tier names take precedence over a direct player argument:
        // "all iron" is self-tier iron; "all netherite iron" targets a player named iron.
        var all=achievementTarget(Commands.literal("all"),null,Tier.NETHERITE);
        for(Tier tier:Tier.values()){
            all.then(achievementTarget(Commands.literal(tier.name().toLowerCase(java.util.Locale.ROOT)),null,tier));
        }
        return root.then(all);
    }
    private static LiteralArgumentBuilder<CommandSourceStack> achievementTarget(LiteralArgumentBuilder<CommandSourceStack> node,Category category,Tier tier){
        return node.executes(ctx->grantAchievement(ctx,category,tier,false))
            .then(Commands.argument("player",EntityArgument.player()).executes(ctx->grantAchievement(ctx,category,tier,true)));
    }
    private static int grantAchievement(CommandContext<CommandSourceStack> ctx,Category category,Tier tier,boolean explicitPlayer)
            throws CommandSyntaxException{
        var source=ctx.getSource();
        // Reject direct/stale execution before any EntityArgument lookups or player resolution.
        if(!canManagePrices(source))return 0;
        var target=explicitPlayer?EntityArgument.getPlayer(ctx,"player"):source.getPlayer();
        if(target==null){
            source.sendFailure(Component.translatable("crypto_economy.achievement.command.player_required"));
            return 0;
        }
        return category==null?AchievementProgress.grantAll(source,target,tier):AchievementProgress.grant(source,target,category,tier);
    }
    private static int achievementEnabled(CommandSourceStack source,Boolean selected){
        if(!canManagePrices(source))return 0;
        if(selected!=null)AchievementSettings.setEnabled(selected);
        source.sendSuccess(()->Component.translatable("crypto_economy.achievement.setting",AchievementSettings.enabled()),true);
        return 1;
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> shopTree(CommandBuildContext build){
        return Commands.literal("shop").executes(CryptoEconomyCommands::shop)
                .then(Commands.literal("recovery").requires(CryptoEconomyCommands::canManagePrices)
                        .then(Commands.argument("player",net.minecraft.commands.arguments.EntityArgument.player())
                                .executes(context->ShopRecovery.inspect(context.getSource(),
                                        net.minecraft.commands.arguments.EntityArgument.getPlayer(context,"player")))))
                .then(Commands.literal("cursor_recovery").requires(source->source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))
                        .then(Commands.argument("player",net.minecraft.commands.arguments.EntityArgument.player())
                                .executes(context->CursorSaleWitness.inspect(context.getSource(),
                                        net.minecraft.commands.arguments.EntityArgument.getPlayer(context,"player")))
                                .then(Commands.literal("archives").executes(context->CursorSaleWitness.inspectArchives(context.getSource(),
                                        net.minecraft.commands.arguments.EntityArgument.getPlayer(context,"player"))))
                                .then(Commands.literal("inspect")
                                        .then(Commands.argument("token",net.minecraft.commands.arguments.UuidArgument.uuid())
                                                .executes(context->CursorSaleWitness.inspectToken(context.getSource(),
                                                        net.minecraft.commands.arguments.EntityArgument.getPlayer(context,"player"),
                                                        net.minecraft.commands.arguments.UuidArgument.getUuid(context,"token")))))
                                .then(Commands.literal("ack_present")
                                        .then(Commands.argument("token",net.minecraft.commands.arguments.UuidArgument.uuid())
                                                .then(Commands.literal("confirm").executes(context->CursorSaleWitness.reconcile(context.getSource(),
                                                        net.minecraft.commands.arguments.EntityArgument.getPlayer(context,"player"),
                                                        net.minecraft.commands.arguments.UuidArgument.getUuid(context,"token"),false)))))
                                .then(Commands.literal("restore_lost")
                                        .then(Commands.argument("token",net.minecraft.commands.arguments.UuidArgument.uuid())
                                                .then(Commands.literal("confirm").executes(context->CursorSaleWitness.reconcile(context.getSource(),
                                                        net.minecraft.commands.arguments.EntityArgument.getPlayer(context,"player"),
                                                        net.minecraft.commands.arguments.UuidArgument.getUuid(context,"token"),true)))))))
                .then(Commands.literal("learn")
                        .requires(CryptoEconomyCommands::canChangeOwnResearch)
                        .then(Commands.literal("*").executes(context->learnShop(context,null)))
                        .then(Commands.argument("item",ItemArgument.item(build))
                                .executes(context->learnShop(context,ItemArgument.getItem(context,"item").item().value()))))
                .then(Commands.literal("unlearn")
                        .requires(CryptoEconomyCommands::canChangeOwnResearch)
                        .then(Commands.literal("*").executes(context->unlearnShop(context,null)))
                        .then(Commands.argument("item",ItemArgument.item(build))
                                .executes(context->unlearnShop(context,ItemArgument.getItem(context,"item").item().value()))))
                .then(Commands.literal("setprice").requires(CryptoEconomyCommands::canManagePrices)
                        .then(Commands.argument("price",StringArgumentType.word()).executes(CryptoEconomyCommands::setHeldPrice))
                        .then(Commands.argument("item",ItemArgument.item(build))
                                .then(Commands.argument("price",StringArgumentType.word()).executes(context->
                                        setPrice(context,ItemArgument.getItem(context,"item").item().value())))));
    }

    static boolean canOpenGui(ServerPlayer player){
        return player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)||GamblingCommands.publicGuiEnabled();
    }

    /** The two research commands only ever change the command sender's own profile. */
    private static boolean canChangeOwnResearch(CommandSourceStack source){
        return source.getEntity() instanceof ServerPlayer player && source.source==player.commandSource() && canManagePrices(source);
    }

    private static boolean canManagePrices(CommandSourceStack source){
        // Ownership of an integrated world is not permission to use cheats.
        return source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER);
    }

    private static int learnShop(CommandContext<CommandSourceStack> context,Item item) throws CommandSyntaxException{
        var source=context.getSource();
        if(!canChangeOwnResearch(source)){
            source.sendFailure(Component.translatable("commands.generic.permission"));
            return 0;
        }
        var player=source.getPlayerOrException();
        if(MiningEquipmentTrade.blocked(item)){
            source.sendFailure(Component.translatable("crypto_economy.shop.mining_disabled"));
            return 0;
        }
        var catalogue=LaptopCatalog.snapshot(source.getServer());
        var targets=catalogue.stream().map(LaptopCatalog.Offer::stack)
                .filter(stack->(item==null||stack.is(item))&&!MiningEquipmentTrade.blocked(stack)).toList();
        if(item!=null&&targets.isEmpty()){
            source.sendFailure(Component.translatable(LANG+"shop_learn_not_listed",item.getDefaultInstance().getHoverName()));
            return 0;
        }
        int learned=ShopResearch.grant(player,targets);
        if(learned>0)ShopWire.invalidateShopSnapshot(player);
        if(item==null)source.sendSuccess(()->Component.translatable(LANG+"shop_learn_all",learned,targets.size()),false);
        else source.sendSuccess(()->Component.translatable(LANG+(learned>0?"shop_learn_one":"shop_learn_known"),item.getDefaultInstance().getHoverName()),false);
        return learned;
    }

    private static int unlearnShop(CommandContext<CommandSourceStack> context,Item item) throws CommandSyntaxException{
        var source=context.getSource();
        if(!canChangeOwnResearch(source)){
            source.sendFailure(Component.translatable("commands.generic.permission"));
            return 0;
        }
        var player=source.getPlayerOrException();
        if(item==Items.AIR){source.sendFailure(Component.translatable(LANG+"setprice_no_item"));return 0;}
        var id=item==null?null:net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
        if(item!=null&&id==null)return 0;
        int removed=ShopResearch.revoke(player,id==null?null:id.toString());
        if(removed>0)ShopWire.invalidateShopSnapshot(player);
        if(item==null)source.sendSuccess(()->Component.translatable(LANG+"shop_unlearn_all",removed),false);
        else source.sendSuccess(()->Component.translatable(LANG+(removed>0?"shop_unlearn_one":"shop_unlearn_unknown"),item.getDefaultInstance().getHoverName()),false);
        return removed;
    }

    private static int setHeldPrice(CommandContext<CommandSourceStack> context) throws CommandSyntaxException{
        var source=context.getSource();
        if(!canManagePrices(source)){source.sendFailure(Component.translatable("commands.generic.permission"));return 0;}
        return setPrice(context,context.getSource().getPlayerOrException().getMainHandItem().getItem());
    }

    private static int setPrice(CommandContext<CommandSourceStack> context,Item item){
        var source=context.getSource();
        if(!canManagePrices(source)){source.sendFailure(Component.translatable("commands.generic.permission"));return 0;}
        if(item==Items.AIR){
            source.sendFailure(Component.translatable(LANG+"setprice_no_item"));
            return 0;
        }
        if(ShopPriceEligibility.unpricedItem(item)){
            source.sendFailure(Component.translatableWithFallback(LANG+"setprice_unpriced_blocked","This item cannot be given a USDT price."));
            return 0;
        }
        var cents=ShopPriceLimits.parseUsdtCents(StringArgumentType.getString(context,"price"));
        if(cents==null){
            source.sendFailure(Component.translatable(LANG+"setprice_invalid"));
            return 0;
        }
        var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
        if(id==null)return 0;
        try{
            LaptopCatalog.setWorldUnitPrice(id,cents);
        }catch(RuntimeException error){
            com.mojang.logging.LogUtils.getLogger().warn("Could not save manual USDT shop price",error);
            source.sendFailure(Component.translatable(LANG+"setprice_failed"));
            return 0;
        }
        ShopWire.invalidatePricesAfterManualChange(source.getServer());
        source.sendSuccess(()->Component.translatable(LANG+"setprice_done",id.toString(),
                ShopPriceDisplay.dollars(new java.math.BigDecimal(cents,2)).substring(1)),false);
        return 1;
    }

    private static int dumpMissingUsdt(CommandSourceStack source){
        if(!canManagePrices(source)){source.sendFailure(Component.translatable("commands.generic.permission"));return 0;}
        var server=source.getServer();
        var registry=net.minecraft.core.registries.BuiltInRegistries.ITEM;
        var priced=new java.util.HashSet<String>();
        for(var offer:LaptopCatalog.snapshot(server)){
            var id=registry.getKey(offer.stack().getItem());
            if(id!=null)priced.add(id.toString());
        }
        var registered=registry.keySet().stream().map(Object::toString).toList();
        var missing=MissingUsdtReport.missingIds(registered,priced);
        try{
            MissingUsdtReport.write(server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT),missing);
            source.sendSuccess(()->Component.translatable(LANG+"missing_usdt_written",
                    missing.size(),MissingUsdtReport.RELATIVE_PATH),false);
            return missing.size();
        }catch(java.io.IOException error){
            com.mojang.logging.LogUtils.getLogger().warn("Could not write missing USDT price report",error);
            source.sendFailure(Component.translatable(LANG+"missing_usdt_failed"));
            return 0;
        }
    }

    private static int liveCryptoStatus(CommandSourceStack source){
        if(!canManagePrices(source)){source.sendFailure(Component.translatable("commands.generic.permission"));return 0;}
        boolean on=com.sss.cryptoexchange.ExchangeConfig.liveCryptoEnabled();
        source.sendSuccess(()->Component.translatable(LANG+(on?"live_crypto_on":"live_crypto_off")),false);
        return 1;
    }

    private static int setLiveCrypto(CommandSourceStack source,boolean on){
        if(!canManagePrices(source)){source.sendFailure(Component.translatable("commands.generic.permission"));return 0;}
        EconomyLifecycle.changeLiveCrypto(source.getServer(),on).whenComplete((unused,error)->source.getServer().execute(()->{
            if(error==null)liveCryptoStatus(source);
            else source.sendFailure(Component.translatable(LANG+"live_crypto_failed"));
        }));
        return 1;
    }

    private static int miningEnabled(CommandSourceStack source,Boolean selected){
        if(!source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)){source.sendFailure(Component.translatable("commands.generic.permission"));return 0;}
        if(selected!=null)try{
            MiningPayoutSettings.save(null,selected,()->UnifiedConfig.serverSpec().save());
        }catch(RuntimeException failure){
            com.mojang.logging.LogUtils.getLogger().warn("Could not save mining availability",failure);
            source.sendFailure(Component.translatable("gambling.config.io_error"));return 0;
        }
        source.sendSuccess(()->Component.translatable("options.generic_value",Component.translatable("gambling.config.mining"),
                Component.translatable(MiningPayoutSettings.enabled()?"options.on":"options.off")),false);
        return 1;
    }

    private static int miningMultiplier(CommandSourceStack source,String input){
        if(!source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)){source.sendFailure(Component.translatable("commands.generic.permission"));return 0;}
        if(input!=null){
            var value=MiningPayoutSettings.parse(input);
            if(value==null){source.sendFailure(Component.translatable("gambling.config.mining_multiplier_hint"));return 0;}
            try{MiningPayoutSettings.save(value,null,()->UnifiedConfig.serverSpec().save());}
            catch(RuntimeException failure){
                com.mojang.logging.LogUtils.getLogger().warn("Could not save mining payout multiplier",failure);
                source.sendFailure(Component.translatable("gambling.config.io_error"));return 0;
            }
        }
        source.sendSuccess(()->Component.translatable("options.generic_value",Component.translatable("gambling.config.mining_multiplier"),
                MiningPayoutSettings.multiplier().toPlainString()+"×"),false);
        return 1;
    }

    private static int realtyStatus(CommandSourceStack source){
        if(!canManagePrices(source)){source.sendFailure(Component.translatable("commands.generic.permission"));return 0;}
        boolean enabled=RealtyAccessSettings.appEnabled();
        source.sendSuccess(()->Component.translatable(LANG+(enabled?"realty_on":"realty_off")),false);
        return 1;
    }

    private static int setRealty(CommandSourceStack source,boolean enabled){
        if(!canManagePrices(source)){source.sendFailure(Component.translatable("commands.generic.permission"));return 0;}
        try {
            RealtyAccessSettings.setAppEnabled(enabled);
            return realtyStatus(source);
        } catch(RuntimeException failure){
            com.mojang.logging.LogUtils.getLogger().warn("Could not save Realty app availability",failure);
            source.sendFailure(Component.translatable(LANG+"realty_failed"));
            return 0;
        }
    }

    private static int show(CommandSourceStack source, String page) {
        source.sendSuccess(() -> Component.translatable(LANG + page), false);
        return 1;
    }

    private static int shop(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        HitResult hit = player.pick(player.isCreative() ? 5.0 : 4.5, 1.0F, false);
        if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK
                && LaptopMenu.openShop(player, block.getBlockPos())) {
            return 1;
        }
        source.sendFailure(Component.translatable(LANG + "look_at_laptop"));
        return 0;
    }
}
