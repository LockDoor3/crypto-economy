package com.sss.cryptoexchange.network;

import com.google.gson.Gson;
import com.sss.cryptoexchange.economy.MarketAsset;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import java.util.Objects;

import java.math.BigDecimal;
import java.util.List;

import static com.sss.cryptoexchange.network.ExchangeWire.*;

public final class ExchangeWireTest {
    public static void main(String[] args) {
        var accountingBalance = new BigDecimal("999999999999999999999999.99999999");
        var tinyPrice = new BigDecimal("0.000000000123456789");
        var disconnected = new Quote(MarketAsset.SHIB, null, null, null, null, null, null, null, null, "UNKNOWN");
        var staleFuture = new Quote(MarketAsset.ATOM, null, BigDecimal.ONE, null, null, null,
                null, null, null, "TRADING", 0, new LastSpotDisplay(tinyPrice, 23_345L));
        var active = new Quote(MarketAsset.PEPE, tinyPrice, tinyPrice, BigDecimal.ZERO, tinyPrice, tinyPrice,
                BigDecimal.ONE, BigDecimal.TEN, BigDecimal.TEN, "TRADING");
        var account = new Account("5000", accountingBalance, accountingBalance, BigDecimal.ZERO, accountingBalance,
                true, List.of(), List.of(), List.of(), List.of(), null,
                List.of(new ValuePoint(1800000000000L, accountingBalance)), MarketAsset.PEPE,
                List.of(new TradeMarker(1800000000000L, tinyPrice, true)));
        var original = new Reply(12, Query.ACCOUNT, MarketAsset.PEPE, "1m", 1, true, List.of(disconnected, active, staleFuture),
                account, List.of(), List.of(), new Health("LIVE", "LIVE", "RETRYING"));
        var gson = new Gson();
        var restored = gson.fromJson(gson.toJson(original), Reply.class);
        var displayOnly = restored.quotes().get(2);
        if (displayOnly.price() != null || !displayOnly.lastSpot().equals(staleFuture.lastSpot()))
            throw new AssertionError("Stale futures informational price must remain separate from execution price");
        if (!original.equals(restored)) {
            throw new AssertionError("UI packet snapshot did not survive serialization exactly");
        }
        // Register using the same actual NeoForge event and codecs as the mod, not a parallel test decoder.
        ExchangeWire.register(new RegisterPayloadHandlersEvent());
        roundTrip(new Request(7, Query.CANDLES, MarketAsset.BTC, "15m", 123, false), PacketFlow.SERVERBOUND);
        roundTrip(new Action(7, "spot buy BTC 0.00012345"), PacketFlow.SERVERBOUND);
        var fundingTeam=java.util.UUID.randomUUID();
        roundTrip(new Action(7,"spot buy BTC 0.00012345",true,fundingTeam),PacketFlow.SERVERBOUND);
        roundTrip(new Action(7,"spot buy BTC 0.00012345",true,null),PacketFlow.SERVERBOUND);
        roundTrip(original, PacketFlow.CLIENTBOUND);
        var shared = new Account(account.emc(),account.free(),account.total(),account.pending(),account.equity(),
                account.partial(),account.holdings(),account.positions(),account.spotOrders(),account.futuresOrders(),
                account.stats(),account.series(),account.markerAsset(),account.markers(),account.rates(),account.allocation(),
                account.portfolio(),account.futuresCapacity(),fundingTeam);
        var sharedReply=new Reply(12, Query.ACCOUNT, MarketAsset.PEPE, "1m", 1, true, List.of(),shared,List.of(),List.of(),null);
        roundTrip(sharedReply, PacketFlow.CLIENTBOUND);
        if(!fundingTeam.equals(gson.fromJson(gson.toJson(shared),Account.class).fundingTeam()))throw new AssertionError("Shared account marker lost");
        var oldAccount=gson.toJsonTree(account).getAsJsonObject();oldAccount.remove("fundingTeam");
        if(gson.fromJson(oldAccount,Account.class).sharedBalance())throw new AssertionError("Old packet must default to personal");
        // The ComponentSerialization codec requires a running mod-loaded vanilla registry.
        // A standalone JVM checks its real registration/flow here; chat serialization is exercised at runtime.
        checkDirection(Notice.TYPE, PacketFlow.CLIENTBOUND);
        checkDirection(Activity.TYPE, PacketFlow.CLIENTBOUND);
        System.out.println("UI packet preserves exact amounts, server status and unavailable quotes; NeoForge play payloads round-trip with direction guards.");
    }

    @SuppressWarnings("unchecked")
    private static <T extends CustomPacketPayload> void roundTrip(T message, PacketFlow direction) {
        var id = message.type().id();
        var actualCodec = checkDirection(message.type(), direction);
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
        try {
            var codec = (StreamCodec<RegistryFriendlyByteBuf, T>) (Object) actualCodec;
            codec.encode(buffer, message);
            T actual = codec.decode(buffer);
            if (!Objects.equals(message, actual) || buffer.isReadable()) {
                throw new AssertionError("Payload failed exact round trip " + id + ": " + actual);
            }
        } finally { buffer.release(); }
    }

    private static StreamCodec<?, ?> checkDirection(CustomPacketPayload.Type<?> type, PacketFlow direction) {
        var id = type.id();
        var actualCodec = NetworkRegistry.getCodec(id, ConnectionProtocol.PLAY, direction);
        if (actualCodec == null) throw new AssertionError("Unregistered play payload " + id);
        PacketFlow opposite = direction == PacketFlow.CLIENTBOUND ? PacketFlow.SERVERBOUND : PacketFlow.CLIENTBOUND;
        if (NetworkRegistry.getCodec(id, ConnectionProtocol.PLAY, opposite) != null) {
            throw new AssertionError("Payload direction bypass " + id);
        }
        return actualCodec;
    }
}
