package com.sss.cryptoexchange.client;

import com.sss.cryptoexchange.network.ExchangeWire.Candle;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** The actual compiled screen must retain the exact chart across network freeze. */
public final class ExchangeGraphRetentionTest {
    private static final String SCREEN = "com/sss/cryptoexchange/client/ExchangeScreen";
    private static final String CHART = "com/sss/cryptoexchange/client/ExchangeChart";

    public static void main(String[] args) throws Exception {
        var screen = new ClassNode();
        try (InputStream in = ExchangeGraphRetentionTest.class.getResourceAsStream("/" + SCREEN + ".class")) {
            new ClassReader(Objects.requireNonNull(in)).accept(screen, 0);
        }
        var receive = method(screen, "receive");
        int disabledReads = 0, guardedStart = -1, guardedEnd = -1, clears = 0, switches = 0;
        for (var i : receive.instructions) {
            if (call(i, SCREEN, "disabledMarket") && ++disabledReads == 2) {
                var next = i.getNext();
                while (next != null && next.getOpcode() < 0) next = next.getNext();
                require(next instanceof JumpInsnNode jump && jump.getOpcode() == Opcodes.IF_ICMPEQ,
                        "only changed explicit STATIC state enters clearing block");
                var jump = (JumpInsnNode) next;
                guardedStart = receive.instructions.indexOf(jump);
                guardedEnd = receive.instructions.indexOf(jump.label);
            }
            if (call(i, CHART, "clear") || call(i, SCREEN, "switchTab")) {
                int index = receive.instructions.indexOf(i);
                require(guardedStart >= 0 && guardedStart < index && index < guardedEnd,
                        "FROZEN transition must not clear chart or switch market");
                if (call(i, CHART, "clear")) clears++; else switches++;
            }
        }
        require(clears == 1 && switches == 1, "explicit static reset remains, network reset absent");
        require(invokes(method(screen, "changeChart"), CHART, "clear"), "asset and interval changes reset incompatible graph");
        require(invokes(method(screen, "switchTab"), CHART, "clear"), "market changes reset incompatible graph");
        require(invokes(method(screen, "requestCandles"), SCREEN, "canLoadCandles")
                        && invokes(method(screen, "canLoadCandles"), SCREEN, "staticMarket"),
                "no historical/periodic requests during a frozen or static market");

        var chart = new ExchangeChart();
        var months = new ArrayList<Candle>();
        for (int n = 0; n < 200; n++) months.add(month(n));
        chart.merge(months, false);
        chart.pan(90, 300);
        chart.finishPan();
        require(chart.hasData() && chart.viewingHistory(), "monthly history existing and scrolled");
        var anchor = anchor(chart);
        var oldest = chart.oldest();
        chart.merge(List.of(), false);   // outage and error responses carry no fabricated candles
        chart.merge(List.of(), true);
        require(chart.hasData() && chart.viewingHistory() && chart.oldest() == oldest && anchor(chart) == anchor,
                "empty/error response preserves confirmed candles and exact historical position");
        chart.merge(List.of(month(200), month(201)), false);
        require(chart.viewingHistory() && anchor(chart) == anchor, "reconnect/live append preserves month anchor");
        chart.clear();
        require(!chart.hasData() && !chart.viewingHistory(), "explicit asset/market reset removes previous series");
        System.out.println("Wallet chart freeze retention: compiled STATIC-only reset, guarded requests, 200 real monthly points, historical scroll anchor preserved.");
    }

    private static Candle month(int n) {
        long opened = YearMonth.of(2005, 1).plusMonths(n).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        var price = BigDecimal.valueOf(100L + n);
        return new Candle(opened, price, price, price, price, BigDecimal.ONE);
    }

    @SuppressWarnings("unchecked")
    private static long anchor(ExchangeChart chart) throws Exception {
        var dataField = ExchangeChart.class.getDeclaredField("data");
        var offsetField = ExchangeChart.class.getDeclaredField("offset");
        dataField.setAccessible(true); offsetField.setAccessible(true);
        var data = (List<Candle>) dataField.get(chart);
        return data.get(data.size() - 1 - offsetField.getInt(chart)).opened();
    }

    private static MethodNode method(ClassNode node, String name) {
        return node.methods.stream().filter(m -> m.name.equals(name)).findFirst().orElseThrow();
    }

    private static boolean invokes(MethodNode method, String owner, String name) {
        for (var i : method.instructions) if (call(i, owner, name)) return true;
        return false;
    }

    private static boolean call(AbstractInsnNode node, String owner, String name) {
        return node instanceof MethodInsnNode c && c.owner.equals(owner) && c.name.equals(name);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
