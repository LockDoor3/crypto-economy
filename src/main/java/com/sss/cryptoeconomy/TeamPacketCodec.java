package com.sss.cryptoeconomy;

import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.network.FriendlyByteBuf;

/** Forge 1.20.1 equivalent of the bounded Teams payload codecs. */
record TeamPacketCodec<T>(BiConsumer<T,FriendlyByteBuf> writer,Function<FriendlyByteBuf,T> reader) {
    static <T> TeamPacketCodec<T> ofMember(BiConsumer<T,FriendlyByteBuf> writer,Function<FriendlyByteBuf,T> reader){return new TeamPacketCodec<>(writer,reader);}
    void encode(FriendlyByteBuf buffer,T value){writer.accept(value,buffer);}
    T decode(FriendlyByteBuf buffer){return reader.apply(buffer);}
}
