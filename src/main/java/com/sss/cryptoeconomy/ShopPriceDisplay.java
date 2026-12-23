package com.sss.cryptoeconomy;

import java.math.BigDecimal;

final class ShopPriceDisplay {
    private ShopPriceDisplay(){}
    private static final String[] SHORT_UNITS={"","K","M","B","T","Qa","Qi","Sx","Sp"};
    static String compactDollars(BigDecimal number){
        BigDecimal magnitude=number.abs();
        int scale=magnitude.precision()-magnitude.scale()-1;
        if(scale<3)return dollars(number);
        int group=Math.min(scale/3,SHORT_UNITS.length-1);
        BigDecimal shortValue=number.movePointLeft(group*3).setScale(2,java.math.RoundingMode.HALF_UP);
        if(group<SHORT_UNITS.length-1&&shortValue.abs().compareTo(BigDecimal.valueOf(1000))>=0){
            shortValue=shortValue.movePointLeft(3).setScale(2,java.math.RoundingMode.HALF_UP);
            group++;
        }
        return "$"+shortValue.stripTrailingZeros().toPlainString()+" "+SHORT_UNITS[group];
    }

    /** Show the same whole cents as the shop balance, without changing ledger precision. */
    static String balanceDollars(BigDecimal amount){
        return dollars(amount.setScale(2,java.math.RoundingMode.DOWN));
    }

    static String dollars(BigDecimal number){
        String s=number.setScale(2,java.math.RoundingMode.HALF_UP).toPlainString();
        int start=s.startsWith("-")?1:0, point=s.indexOf('.');
        int end=point<0?s.length():point;
        var out=new StringBuilder(s.length()+8).append('$');
        if(start==1)out.append('-');
        for(int i=start;i<end;i++){
            if(i>start&&(end-i)%3==0)out.append(',');
            out.append(s.charAt(i));
        }
        return out.append('.').append(point<0?"00":s.substring(point+1))
                .append(point>=0&&point==s.length()-2?"0":"").toString();
    }
}
