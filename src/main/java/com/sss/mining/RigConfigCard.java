package com.sss.mining;

import com.sss.cryptoeconomy.CryptoEconomy;
import com.sss.cryptoeconomy.MarketConfigurationCard;
import java.util.List;
import java.util.Objects;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

/** Mine-owned card containing settings only, never inventory, energy, work, or an owner. */
@net.neoforged.fml.common.EventBusSubscriber(modid=CryptoEconomy.ID)
public final class RigConfigCard extends Item {
    RigConfigCard(){super(new Item.Properties().setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM,Mining.id("configuration_card"))));}

    @Override public void appendHoverText(ItemStack card,TooltipContext context,net.minecraft.world.item.component.TooltipDisplay display,java.util.function.Consumer<Component> builder,TooltipFlag flags){
        super.appendHoverText(card,context,display,builder,flags);
        List<Component> lines=new java.util.ArrayList<>();
        var settings=read(card);
        Component market=MarketConfigurationCard.description(card);
        Component label=settings==null?market:Component.translatable(settings.kind().descriptionId());
        var line=(label==null?Mining.tr("configuration_card.empty"):Mining.tr("configuration_card.data",label))
                .copy().withStyle(ChatFormatting.GRAY);
        if(settings!=null&&settings.enabled()!=null){
            boolean on=settings.enabled();
            line.append(" (").append(Component.translatable(on?"gui.crypto_exchange.on":"gui.crypto_exchange.off")
                    .withStyle(on?ChatFormatting.GREEN:ChatFormatting.RED)).append(")");
        }
        lines.add(line);
        if(hasPayload(card))
            lines.add(Mining.tr("configuration_card.reset_hint").copy().withStyle(ChatFormatting.DARK_GRAY));
        lines.forEach(builder);
    }

    @Override public InteractionResult use(Level level,Player player,InteractionHand hand){
        ItemStack card=player.getItemInHand(hand);
        // Vanilla can call Item.use after a targeted block returns PASS.
        // Confirm a miss on both sides before changing the held card server-side.
        if(player.isSpectator()||!player.isShiftKeyDown()||!hasPayload(card)
                ||player.pick(player.blockInteractionRange(),1.0F,false).getType()!=HitResult.Type.MISS)
            return InteractionResult.PASS;
        if(player instanceof ServerPlayer serverPlayer){
            var updated=card.copyWithCount(1);
            MiningStackData.remove(updated,RigConfigData.TAG);
            MiningStackData.remove(updated,MarketConfigurationCard.TAG);
            if(writeOne(serverPlayer,card,updated))message(serverPlayer,"configuration_card.reset");
        }
        return level.isClientSide()?InteractionResult.SUCCESS:InteractionResult.SUCCESS_SERVER;
    }

    private static boolean hasPayload(ItemStack card){
        var tag=MiningStackData.tag(card);
        return tag!=null&&(tag.contains(RigConfigData.TAG)||tag.contains(MarketConfigurationCard.TAG));
    }
    static boolean configured(ItemStack card){return read(card)!=null||MarketConfigurationCard.description(card)!=null;}
    private static RigConfigData.Settings read(ItemStack card){
        return RigConfigData.read(MiningStackData.tag(card).getCompoundOrEmpty(RigConfigData.TAG),Rules.COINS.length);
    }

    @SubscribeEvent public static void interact(PlayerInteractEvent.RightClickBlock event){
        if(event.getEntity().isSpectator())return;
        var level=event.getLevel();
        BlockPos pos=event.getPos();
        BlockState state=level.getBlockState(pos);
        ItemStack card=event.getItemStack();
        boolean market=MarketConfigurationCard.isMarket(state);
        if((!market&&!(state.getBlock() instanceof Rack))||!card.is(Mining.CONFIGURATION_CARD.get()))return;
        if(state.getBlock() instanceof ServerRack&&ServerRack.upper(state))pos=pos.below();
        event.setCanceled(true);
        event.setCancellationResult(level.isClientSide()?InteractionResult.SUCCESS:InteractionResult.SUCCESS_SERVER);
        if(!(event.getEntity() instanceof ServerPlayer player))return;
        if(market){
            var candidate=player.isShiftKeyDown()?card.copyWithCount(1):card;
            if(MarketConfigurationCard.interact(player,pos,candidate)){
                MiningStackData.remove(candidate,RigConfigData.TAG);
                if(writeOne(player,card,candidate))message(player,"configuration_card.saved");
            }
            return;
        }
        if(!(level.getBlockEntity(pos) instanceof Rig rig))return;
        if(!rig.owns(player)){
            message(player,"denied");
            return;
        }
        if(player.isShiftKeyDown()){
            var settings=capture(rig);
            if(!settings.valid(Rules.COINS.length)){
                message(player,"config_invalid");
                return;
            }
            var updated=card.copyWithCount(1);
            MiningStackData.remove(updated,MarketConfigurationCard.TAG);
            MiningStackData.update(updated,t->t.put(RigConfigData.TAG,settings.encode()));
            if(writeOne(player,card,updated))message(player,"configuration_card.saved",rig.getDisplayName());
        }else apply(card,rig,player);
    }

    // Programming and clearing change one physical card, not each item in its stack.
    private static boolean writeOne(ServerPlayer player,ItemStack held,ItemStack updated){
        if(ItemStack.isSameItemSameComponents(held,updated))return true;
        var inventory=player.getInventory();
        if(held.getCount()==1){
            MiningStackData.copyCustom(updated,held);
        }else{
            int free=inventory.getFreeSlot();
            if(free<0){
                player.sendSystemMessage(Component.translatableWithFallback(
                        "crypto_mining.configuration_card.make_room","Make room for one configuration card."),true);
                return false;
            }
            inventory.setItem(free,updated);
            held.shrink(1);
        }
        inventory.setChanged();
        player.containerMenu.broadcastChanges();
        return true;
    }

    private static void apply(ItemStack card,Rig rig,ServerPlayer player){
        var settings=read(card);
        if(settings==null){
            if(MarketConfigurationCard.description(card)!=null){
                message(player,"configuration_card.incompatible",rig.getDisplayName());
                return;
            }
            message(player,!hasPayload(card)?"configuration_card.empty":"config_invalid");
            return;
        }
        if(!applySettings(rig,settings)){
            message(player,"configuration_card.incompatible",rig.getDisplayName());
            return;
        }
        message(player,"configuration_card.applied",rig.getDisplayName());
    }

    static RigConfigData.Settings capture(Rig rig){
        return new RigConfigData.Settings(kind(rig),rig.mode,rig.publicAccess,rig.coin,rig.recipient,rig.name,rig.enabled);
    }

    // Only called on the server, after the existing owner check. This copies the saved switch,
    // not the running status: the rig tick still enforces global policy and all work prerequisites.
    static boolean applySettings(Rig rig,RigConfigData.Settings settings){
        if(settings==null||!settings.valid(Rules.COINS.length)||settings.kind()!=kind(rig))return false;
        if(rig.coin!=settings.coin()||!Objects.equals(rig.recipient,settings.recipient()))
            rig.select(settings.recipient(),settings.coin());
        rig.name=settings.name();
        rig.mode=settings.mode();
        rig.publicAccess=settings.publicAccess();
        rig.enabled=settings.enabledOr(rig.enabled);
        rig.changed();
        return true;
    }

    private static RigConfigData.Kind kind(Rig rig){
        if(rig.serverRack())return RigConfigData.Kind.SERVER;
        return rig.asic()?RigConfigData.Kind.ASIC:RigConfigData.Kind.BASIC;
    }
    private static void message(ServerPlayer player,String key,Object... values){
        player.sendSystemMessage(Mining.tr(key,values),true);
    }
}
