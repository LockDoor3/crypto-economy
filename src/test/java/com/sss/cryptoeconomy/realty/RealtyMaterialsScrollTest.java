package com.sss.cryptoeconomy.realty;

public final class RealtyMaterialsScrollTest {
    public static void main(String[] args) {
        RealtyMaterialsScroll a=new RealtyMaterialsScroll(), b=new RealtyMaterialsScroll();
        long t=1000000000L;
        a.move(100,t,220); b.move(100,t,220);
        for(int i=1;i<100;i++) b.sample(t+i*1000000,220);
        int v=a.sample(t+100000000,220);
        check(v==b.sample(t+100000000,220) && v>0 && v<100);
        a.move(150,t+100000000,220);
        check(a.sample(t+2000000000,220)==220);
        check(a.limit(20)==20 && a.limit(0)==0);
        a.jump(37,80);
        check(a.sample(t+3000000000L,80)==37);
        check(RealtyMaterialsScroll.count(9999,false).equals("9999"));
        check(RealtyMaterialsScroll.count(10000,false).equals("10K"));
        check(RealtyMaterialsScroll.count(12345,true).equals("12,35K"));
        check(RealtyMaterialsScroll.count(999999,false).equals("1M"));
        check(RealtyMaterialsScroll.price(999999,false,"9999.99 USDT").equals("9999.99 USDT"));
        check(RealtyMaterialsScroll.price(1234500L,true,"").equals("12.35K USDT"));
        check(RealtyMaterialsScroll.price(100000000000000L,false,"").equals("1T USDT"));
        System.out.println("Materials smooth scroll and compact values passed.");
    }
    private static void check(boolean c) { if(!c)throw new AssertionError(); }
}
