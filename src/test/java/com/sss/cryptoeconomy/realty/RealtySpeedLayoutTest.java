package com.sss.cryptoeconomy.realty;

public final class RealtySpeedLayoutTest {
    public static void main(String[] args) {
        for(int w=200;w<=1000;w+=11)for(int h=190;h<=600;h+=11){
            var box=RealtySpeedLayout.of(w,h);
            check(box.x()>=8 && box.y()>=8 && box.x()+box.width()<=w-8 && box.y()+RealtySpeedLayout.HEIGHT<=h-8);
            check(box.innerX()-box.x()==box.x()+box.width()-(box.innerX()+box.innerWidth()));
            check(box.optionY(0)>=box.y()+20);
            for(int i=1;i<5;i++)check(box.optionY(i)>=box.optionY(i-1)+RealtySpeedLayout.OPTION_HEIGHT+2);
            check(box.backY()>=box.optionY(4)+RealtySpeedLayout.OPTION_HEIGHT+8
                    && box.backY()+RealtySpeedLayout.BACK_HEIGHT==box.y()+RealtySpeedLayout.HEIGHT-8);
        }
        for(int w=163;w<=320;w++)for(int h=153;h<=190;h++){
            var box=RealtySpeedLayout.of(w,h);
            check(box.y()>=8 && box.y()+box.height()<=h-8);
            check(box.innerWidth()>100 && box.optionHeight()>=14);
            for(int i=1;i<5;i++)check(box.optionY(i)>=box.optionY(i-1)+box.optionHeight()+2);
            check(box.backY()>=box.optionY(4)+box.optionHeight()+8);
        }
        System.out.println("Speed picker fits compact and large GUI sizes with distinct price rows.");
    }
    private static void check(boolean ok){if(!ok)throw new AssertionError("Speed picker bounds");}
}
