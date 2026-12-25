package com.sss.cryptoeconomy.realty;

public final class RealtyHeaderLayoutTest {
    public static void main(String[] args) {
        int checks=0;
        for(int w=148;w<=610;w++)for(int title:new int[]{21,35,72,110,220,440})
            for(int badge:new int[]{60,72,89,116})for(int x:new int[]{0,7,100}){
                int inset=8,close=19,closeGap=6,gap=8;
                var r=RealtyHeaderLayout.of(x,w,title,badge,inset,close,closeGap,gap);
                check(r.titleX()>=x+inset&&r.titleWidth()>=0&&r.titleWidth()<=title,"title bounds");
                check(r.badgeRight()==x+w-inset-close-closeGap,"equal close gutter");
                check(r.badgeWidth()==0||r.badgeWidth()>=badge,"never render a half clipped badge");
                check(r.badgeWidth()==0||r.badgeRight()-r.badgeWidth()>=r.titleX()+r.titleWidth()+(r.titleWidth()==0?0:gap),"no overlap");
                int central=x+w/2;
                if(central-title/2>=x+inset&&central-title/2+title+gap<=r.badgeRight()-badge)
                    check(r.titleCenter()==central&&r.titleWidth()==title,"title centered whenever possible");
                check(r.titleCenter()>=r.titleX()&&r.titleCenter()<=r.titleX()+r.titleWidth(),"center in allocated zone");
                checks++;
            }
        System.out.println("Realty wallet header geometry passed on "+checks+" combinations.");
        var cents=new java.math.BigInteger("70705402373");
        for(boolean ctrl:new boolean[]{false,true})for(boolean edit:new boolean[]{false,true})
            for(boolean same:new boolean[]{false,true})for(boolean hover:new boolean[]{false,true}){
                String copy=RealtyHeaderLayout.copyValue(cents,ctrl,edit,same,hover);
                check(ctrl&&!edit&&same&&hover?"707054023.73".equals(copy):copy==null,
                        "only plain Ctrl+C hitting the drawn badge of the active screen");
            }
        check(RealtyHeaderLayout.copyValue(null,true,false,true,true)==null,"no copying stale/missing balance");
        check("0".equals(RealtyHeaderLayout.copyValue(java.math.BigInteger.ZERO,true,false,true,true)),"zero");
        check("42".equals(RealtyHeaderLayout.copyValue(java.math.BigInteger.valueOf(4200),true,false,true,true)),"no redundant zeroes");
        var huge=java.math.BigInteger.TEN.pow(300).add(java.math.BigInteger.ONE);
        check(("1"+"0".repeat(298)+".01").equals(RealtyHeaderLayout.copyValue(huge,true,false,true,true)),
                "huge exact input, not scientific or animated");
        System.out.println("Realty balance clipboard exact/guard checks: 20 passed.");
    }
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
