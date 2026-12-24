package com.sss.mining;

import java.math.BigDecimal;
import net.minecraft.nbt.CompoundTag;

/** A missing quote is visually distinct from zero or a tiny confirmed reward. */
public final class MiningQuotePortTest {
    private static void expect(String actual,String expected) {
        if(!expected.equals(actual))throw new AssertionError(expected+" != "+actual);
    }
    public static void main(String[] args)throws Exception {
        var field=Client.class.getDeclaredField("prices");
        field.setAccessible(true);
        var original=field.get(null);
        var quotes=new CompoundTag();
        try {
            field.set(null,quotes);
            expect(Client.usdForTenSeconds(0,BigDecimal.ONE),"-");
            quotes.putString(Rules.COINS[0],"0");
            expect(Client.usdForTenSeconds(0,BigDecimal.ONE),"0.00");
            quotes.putString(Rules.COINS[0],"0.0001");
            expect(Client.usdForTenSeconds(0,BigDecimal.ONE),"< 0.01");
            quotes.putString(Rules.COINS[0],"3");
            expect(Client.usdForTenSeconds(0,new BigDecimal("2.50")),"7.50");
        } finally {field.set(null,original);}
        System.out.println("PASS: missing, zero, tiny and positive GPU tooltip quotes.");
    }
}
