package com.sss.cryptoeconomy.realty;

public final class RealtySpeedLayoutTest {
    public static void main(String[] args) {
        int cases=0,compact=0,wide=0;
        for(int w=163;w<=1000;w+=7)for(int h=153;h<=600;h+=5){
            var box=RealtySpeedLayout.of(w,h);
            check(box.x()>=8&&box.y()>=8&&box.x()+box.width()<=w-8&&box.y()+box.height()<=h-8,"modal fits actual viewport");
            check(box.innerX()-box.x()==box.x()+box.width()-(box.innerX()+box.innerWidth()),"equal exterior inset");
            check(box.backY()+RealtySpeedLayout.BACK_HEIGHT==box.y()+box.height()-RealtySpeedLayout.PADDING,"back anchored to exterior");
            check(box.backY()-box.option(4).bottom()==RealtySpeedLayout.GAP,"equal final card/back gutter even in compact fallback");
            check(box.option(0).y()==box.y()+RealtySpeedLayout.PADDING+9+RealtySpeedLayout.GAP,"heading uses same exterior top padding + normal gutter");
            for(int i=0;i<5;i++){
                var card=box.option(i);
                check(card.x()>=box.innerX()&&card.right()<=box.innerX()+box.innerWidth()&&card.y()>=box.y()+RealtySpeedLayout.HEADER&&card.bottom()<box.backY(),"card lies within frame above back");
                check(card.width()==box.option(0).width()&&card.height()==box.optionHeight(),"equal card dimensions");
                for(int j=0;j<i;j++){
                    var other=box.option(j);
                    check(card.right()<=other.x()||other.right()<=card.x()||card.bottom()<=other.y()||other.bottom()<=card.y(),"all five actual hit rectangles disjoint");
                    if(card.y()==other.y()&&j==i-1)check(card.x()-other.right()==RealtySpeedLayout.GAP,"equal horizontal gap");
                }
                for(int depth:new int[]{1,3}){
                    var preview=RealtySpeedLayout.preview(card,depth);
                    check(preview.x()>=card.x()&&preview.right()<=card.right()&&preview.y()>=card.y()&&preview.bottom()<=card.bottom()-depth,"preview stays inside face");
                    if(!box.compact()){
                        check(preview.y()-card.y()>=15&&card.bottom()-depth-preview.bottom()>=25,"title and rate/price fixed outside preview");
                        check(preview.height()>=27,"normal stone viewport remains readable");
                    }else check(card.right()-preview.right()>=20,"compact labels retain separate width");
                }
            }
            if(box.compact())compact++;if(box.columns()==5)wide++;cases++;
        }
        var reference=RealtySpeedLayout.of(1280,720);
        check(reference.columns()==5&&!reference.compact()&&reference.option(4).y()==reference.option(0).y(),"wide standard has all five cards in one row");
        System.out.println("Speed picker: "+cases+" responsive geometries; "+wide+" five-column, "+compact+" compact; distinct title, preview, rate/price, Back and hit bounds.");
    }
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
