package com.sss.cryptoeconomy.realty;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Read-only catalogue estimate. Never consumed by order/start or wallet. */
final class RealtyRemoteCards {
    static void encode(FriendlyByteBuf b,RealtyQuote.MaterialBill m){
        b.writeVarInt(m.items().size());m.items().forEach((i,n)->{b.writeVarInt(BuiltInRegistries.ITEM.getId(i));b.writeVarInt(n);});
        b.writeVarInt(m.lavaCells());b.writeBoolean(m.hasItemlessBlock());b.writeVarInt(m.special().size());
        m.special().forEach((s,n)->{b.writeVarInt(Block.getId(s));b.writeVarInt(n);});
    }
    static void answer(ServerPlayer p,FriendlyByteBuf b,Consumer<Consumer<FriendlyByteBuf>> reply){
        int cap=RealtyLimits.snapshot().schemeCells();var items=new HashMap<Item,Integer>();var special=new HashMap<BlockState,Integer>();
        int n=RealtyMultiplayer.between(b.readVarInt(),0,1024);for(int i=0;i<n;i++)items.put(Objects.requireNonNull(BuiltInRegistries.ITEM.byId(b.readVarInt())),RealtyMultiplayer.between(b.readVarInt(),1,Integer.MAX_VALUE));
        int lava=RealtyMultiplayer.between(b.readVarInt(),0,cap);boolean itemless=b.readBoolean();
        n=RealtyMultiplayer.between(b.readVarInt(),0,1024-items.size());for(int i=0;i<n;i++)special.put(Block.stateById(b.readVarInt()),RealtyMultiplayer.between(b.readVarInt(),1,cap));
        var v=new RealtyQuote.MaterialBill(items,lava,itemless,special).estimate(com.sss.cryptoeconomy.ShopMaterialPrice.realtyBatch(p.level().getServer()));
        reply.accept(o->{o.writeUtf(v.knownCents().toString(),96);o.writeBoolean(v.complete());});
    }
}