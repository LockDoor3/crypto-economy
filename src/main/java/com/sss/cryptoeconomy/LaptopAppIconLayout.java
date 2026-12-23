package com.sss.cryptoeconomy;

record LaptopAppIconLayout(int x,int y,int size,int labelY) {
    static LaptopAppIconLayout vertical(int width,int height,int referenceWidth,int referenceHeight,int fontHeight){
        int frameHeight=height-2;
        int previous=Math.min(38,Math.min(referenceWidth/3,referenceHeight/3));
        int wanted=Math.round(previous*1.5f);
        int size=Math.max(1,Math.min(wanted,Math.min(width-14,frameHeight-fontHeight-12)));
        int gap=Math.max(0,(frameHeight-size-fontHeight)/3);
        return new LaptopAppIconLayout((width-size)/2,gap,size,gap+size+gap);
    }

    static int compact(int height,int width,int labelWidth){
        int previous=Math.min(25,Math.max(8,height-7));
        int labelRoom=Math.min(40,Math.max(20,labelWidth));
        int horizontal=width-(width>=86?24:14)-labelRoom;
        return Math.max(8,Math.min(Math.round(previous*1.5f),Math.min(height-8,horizontal)));
    }
}
