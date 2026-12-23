package com.sss.cryptoeconomy.realty;
import java.util.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
final class RealtyWireView{
    static void strings(FriendlyByteBuf b,Iterable<String> ls){var list=new ArrayList<String>();ls.forEach(list::add);b.writeVarInt(list.size());for(var s:list)b.writeUtf(s,256);}
    static List<String> strings(FriendlyByteBuf b){int n=RealtyMultiplayer.between(b.readVarInt(),0,65535);var list=new ArrayList<String>(n);for(int i=0;i<n;i++)list.add(b.readUtf(256));return list;}
    static void quote(FriendlyByteBuf b,RealtyQuote.Quote q){b.writeLong(q.materials());b.writeLong(q.labor());b.writeInt(q.blocks());strings(b,q.unavailable());
        b.writeLong(q.replacement());b.writeInt(q.cleared());b.writeLong(q.orderFee());strings(b,q.stockBlocks());b.writeInt(q.replacedSolids());}
    static RealtyQuote.Quote quote(FriendlyByteBuf b){return new RealtyQuote.Quote(b.readLong(),b.readLong(),b.readInt(),strings(b),
        b.readLong(),b.readInt(),List.of(),b.readLong(),Set.copyOf(strings(b)));}
    static void blocker(FriendlyByteBuf b,RealtyBuild.Blocker k){b.writeBoolean(k!=null);if(k==null)return;b.writeUtf(k.reason(),64);
        b.writeBoolean(k.pos()!=null);if(k.pos()!=null)b.writeBlockPos(k.pos());b.writeBoolean(k.block()!=null);if(k.block()!=null)b.writeResourceLocation(BuiltInRegistries.BLOCK.getKey(k.block()));
        b.writeVarInt(k.unstudiedCount());strings(b,k.unstudied().stream().map(Object::toString).toList());}
    static RealtyBuild.Blocker blocker(FriendlyByteBuf b){if(!b.readBoolean())return null;var reason=b.readUtf(64);var pos=b.readBoolean()?b.readBlockPos():null;
        var block=b.readBoolean()?BuiltInRegistries.BLOCK.get(b.readResourceLocation()):null;int n=b.readVarInt();
        return new RealtyBuild.Blocker(reason,pos,block,strings(b).stream().map(ResourceLocation::parse).toList(),n);}
}