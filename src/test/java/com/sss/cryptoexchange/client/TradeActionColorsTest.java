package com.sss.cryptoexchange.client;

public final class TradeActionColorsTest {
    private static int channel(int color,int shift){return color>>>shift&255;}
    private static void color(int rgb,boolean positive){
        int red=channel(rgb,16),green=channel(rgb,8),blue=channel(rgb,0);
        if(positive?green<=Math.max(red,blue):red<=Math.max(green,blue))
            throw new AssertionError("Wrong trade direction color: "+Integer.toHexString(rgb));
    }
    public static void main(String[] args){
        for(boolean positive:new boolean[]{false,true}){
            for(boolean selected:new boolean[]{false,true}){
                for(boolean enabled:new boolean[]{false,true}){
                    var palette=TradeActionColors.of(positive,selected,enabled);
                    color(palette.face(),positive);
                    color(palette.edge(),positive);
                    color(palette.hoverFace(),positive);
                    if(!enabled&&palette.face()!=palette.hoverFace())throw new AssertionError("Disabled hover");
                }
            }
        }
        System.out.println("Verified unchanged red/green direction colors in selected, hover and disabled states.");
    }
}
