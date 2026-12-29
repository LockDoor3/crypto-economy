package com.sss.cryptoeconomy;

import java.math.BigInteger;
import java.util.function.DoubleUnaryOperator;

/** Native-coordinate and receipt presentation regression checks; no game client or network. */
public final class ShopScreenComponentsTest {
    private static void check(boolean condition,String message){
        if(!condition)throw new AssertionError(message);
    }

    public static void main(String[] args){
        var layout=new ShopDialogGeometry(5,18);
        var buy=layout.detailBox(400,320,30,220,false);
        check(buy.equals(new ShopDialogGeometry.Rect(53,53,294,153)),"ordinary purchase bounds");
        var study=layout.detailBox(400,320,30,220,true);
        check(study.equals(new ShopDialogGeometry.Rect(23,45,354,230)),"centered study bounds");
        check(layout.studyItemBox(study).equals(new ShopDialogGeometry.Rect(97,66,206,95)),"item position");
        check(layout.studyMethodBox(study,false).equals(new ShopDialogGeometry.Rect(35,165,162,49)),"cash method");
        check(layout.studyMethodBox(study,true).equals(new ShopDialogGeometry.Rect(203,165,162,49)),"stack method");
        check(layout.videoCardPaymentBox(study).equals(new ShopDialogGeometry.Rect(35,165,330,49)),"cash-only method");
        for(int w=102;w<=354;w++)for(int h:new int[]{90,112,113,136,137,153,163,164,230}){
            var box=new ShopDialogGeometry.Rect(7,11,w,h);
            var slider=layout.sliderBox(box);
            var first=layout.presetBox(box,0);
            var last=layout.presetBox(box,4);
            var cancel=layout.cancelBox(box);
            var confirm=layout.buyBox(box);
            check(slider.x()==box.x()+12&&slider.right()==box.right()-12,"slider edges");
            check(slider.x()==first.x()&&last.right()==slider.right(),"presets span full row");
            check(cancel.x()==first.x()&&confirm.right()==last.right(),"actions aligned to presets");
            check(cancel.right()+4==confirm.x()&&cancel.y()==confirm.y(),"action gap");
            for(int i=1;i<5;i++)check(layout.presetBox(box,i-1).right()+4==layout.presetBox(box,i).x(),"preset gap");
            check(first.has(first.x(),first.y())&&first.has(first.right()-0.01,first.y()),"visible pixel is clickable");
            check(!first.has(first.right(),first.y())&&!first.has(first.x(),first.y()+first.h()),"exclusive hitbox edge");
        }

        var feedback=new ShopSaleFeedback();
        DoubleUnaryOperator linear=p->Math.max(0,Math.min(1,p));
        var huge=BigInteger.TEN.pow(35);
        check(feedback.alpha(100,linear)==0,"no spontaneous sale");
        feedback.record(BigInteger.ZERO);
        feedback.record(BigInteger.valueOf(-1));
        check(!feedback.hasPending(),"nonpositive notices ignored");
        feedback.record(huge);
        feedback.record(BigInteger.ONE);
        check(feedback.hasPending()&&feedback.amount().signum()==0,"receipts held behind modal");
        feedback.present(1500);
        check(!feedback.hasPending()&&feedback.amount().equals(huge.add(BigInteger.ONE)),"exact large receipts");
        check(feedback.alpha(2275,linear)==255,"hold duration");
        check(feedback.alpha(2562,linear)==128,"mid-fade opacity");
        check(feedback.alpha(2850,linear)==0,"expiration boundary");
        feedback.present(3000);
        check(feedback.alpha(3000,linear)==0,"empty presentation cannot restart fade");
        feedback.record(BigInteger.TEN);
        feedback.present(3000);
        check(feedback.amount().equals(BigInteger.TEN),"expired total reset");
        feedback.record(BigInteger.ONE);
        feedback.present(4349);
        check(feedback.amount().equals(BigInteger.valueOf(11))&&feedback.alpha(4349,linear)==255,"active total extended");
        feedback.record(BigInteger.TWO);
        feedback.present(5699);
        check(feedback.amount().equals(BigInteger.TWO),"next receipt at exact expiry starts a fresh total");
        System.out.println("ShopScreenComponentsTest passed");
    }
}
