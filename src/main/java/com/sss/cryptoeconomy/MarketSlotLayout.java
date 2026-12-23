package com.sss.cryptoeconomy;

/** Stable disk slot numbering, independent of presentation and automation ordering. */
final class MarketSlotLayout {
    static final int TEMPLATE=2;
    private static final int BASE_STACK=64;
    private MarketSlotLayout(){}

    static int lanes(boolean advanced){return advanced?9:1;}
    static int input(int lane){return lane==0?0:2+lane;}
    static int output(int lane){return lane==0?1:10+lane;}
    static int size(boolean advanced){return 1+2*lanes(advanced);}
    static boolean isInput(int slot,boolean advanced){return slot==0||(advanced&&slot>=3&&slot<=10);}
    static boolean isOutput(int slot,boolean advanced){return slot==1||(advanced&&slot>=11&&slot<=18);}
    static int limit(int maxStack,boolean advanced){
        return lanes(advanced)*Math.max(1,Math.min(BASE_STACK,maxStack));
    }
    static int orderQuantity(int missing,int room,int bundle,int maxStack,boolean advanced){
        if(bundle<=0)return 0;
        int available=Math.max(0,Math.min(Math.min(missing,room),limit(maxStack,advanced)));
        return available/bundle*bundle;
    }
    static int affordableQuantity(int desired,int bundle,java.math.BigInteger bundleCost,java.math.BigInteger balance){
        if(desired<=0||bundle<=0||bundleCost.signum()<=0||balance.signum()<=0)return 0;
        var bundles=balance.divide(bundleCost).min(java.math.BigInteger.valueOf(desired/bundle));
        return bundles.intValueExact()*bundle;
    }
    static int nextStock(int target,int bundle,int maxStack,boolean advanced,int command){
        int unit=Math.max(1,bundle), cap=limit(maxStack,advanced);
        int next=switch(command){
            case 4->!advanced?cap:target==1?BASE_STACK:target+BASE_STACK;
            case 5->advanced?target-BASE_STACK:1;
            case 3->(target/unit+1)*unit;
            case 2->((target-1)/unit)*unit;
            default->target;
        };
        return Math.max(1,Math.min(cap,next));
    }
}
