package com.sss.cryptoeconomy;

public final class LaptopFinishColorsTest {
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    public static void main(String[] args){
        for(boolean gold:new boolean[]{false,true})for(boolean open:new boolean[]{false,true})for(boolean ready:new boolean[]{false,true})
            check(LaptopFinishColors.goldLogoEmits(gold,open,ready)==(gold&&open&&ready),"gold logo light only on the open ready lid");
        int[] black={0x25282a,0x1d2123,0x2b3030,0x181b1c};
        int[] factory={0x41464a,0x343b3e,0x4c5555,0x2a2f31};
        int[] gold={0xfac450,0xf4bc53,0xffd579,0xffc75d};
        for(int i=0;i<4;i++){
            int index=2+i;
            check(LaptopFinishColors.tint(0x1d1d21,index)==black[i],"black changed at "+index);
            check(LaptopFinishColors.tint(-1,index)==factory[i],"factory color changed at "+index);
            check(LaptopFinishColors.tint(0x3ab3da,true,index)==gold[i],"gold changed at "+index);
            int white=LaptopFinishColors.tint(0xf9fffe,index);
            check((white>>16&255)==(white>>8&255)&&(white>>16&255)==(white&255)&&(white&255)>=210,
                    "white is not bright and neutral at "+index);
        }
        int blue=LaptopFinishColors.tint(0x3ab3da,3);
        check((blue&255)-(blue>>16&255)>=115,"light blue metal is still washed out");
        check(LaptopFinishColors.tint(0xf9fffe,16)==LaptopFinishColors.tint(-1,16),"key detail tint changed");
        System.out.println("Verified richer blue, neutral white and preserved black, factory, gold and key colors.");
    }
}
