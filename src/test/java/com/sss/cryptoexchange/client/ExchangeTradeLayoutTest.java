package com.sss.cryptoexchange.client;

import java.util.ArrayList;
import java.util.List;
import static com.sss.cryptoexchange.client.ExchangeSimpleLayout.Box;

public final class ExchangeTradeLayoutTest {
    private static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
    private static void inside(Box f,Box b){
        check(b.x()>=f.x()&&b.right()<=f.right()&&b.y()>=f.y()&&b.bottom()<=f.bottom(),"control outside frame: "+f+" "+b);
    }
    private static void aligned(Box span,List<Box> row,int gap){
        if(row.isEmpty())return;
        check(row.get(0).x()==span.x()&&row.get(row.size()-1).right()==span.right(),"equal outside edges");
        int min=999,max=0;
        for(int i=0;i<row.size();i++){
            var b=row.get(i);inside(span,b);min=Math.min(min,b.width());max=Math.max(max,b.width());
            if(i>0)check(b.x()-row.get(i-1).right()==gap,"equal horizontal gaps");
            check(b.y()==row.get(0).y()&&b.height()==row.get(0).height(),"button row baseline");
        }
        check(max-min<=1,"equal button width, allowing one logical pixel");
    }
    private static void add(List<Box> out,Box b){if(b.height()>0)out.add(b);}
    private static Box whole(List<Box> r){return new Box(r.get(0).x(),r.get(0).y(),r.get(r.size()-1).right()-r.get(0).x(),r.get(0).height());}
    private static void rows(Box frame,List<Box> rows,int gap){
        for(int i=0;i<rows.size();i++){
            var b=rows.get(i);inside(frame,b);
            check(b.x()==rows.get(0).x()&&b.right()==rows.get(0).right(),"full width alignment");
            if(i>0)check(b.y()-rows.get(i-1).bottom()==gap,"equal vertical gaps "+frame+" "+rows);
        }
    }
    public static void main(String[] args){
        int count=0;
        for(int w=76;w<=420;w+=3)for(int h=48;h<=430;h+=2){
            Box area=new Box(21,27,w,h);
            var simple=ExchangeSimpleLayout.tradeForm(area);inside(area,simple.form());inside(area,simple.notice());
            if(simple.actions().size()==2){
                var r=new ArrayList<Box>();
                add(r,simple.title());add(r,simple.price());add(r,simple.available());add(r,simple.quantity());
                if(!simple.portions().isEmpty()){check(simple.portions().size()==5,"five buttons");r.add(whole(simple.portions()));}
                add(r,simple.total());r.add(whole(simple.actions()));
                rows(simple.form(),r,simple.gap());
                aligned(whole(simple.actions()),simple.actions(),simple.gap());
                if(!simple.portions().isEmpty())aligned(whole(simple.portions()),simple.portions(),simple.gap());
                check(simple.available().bottom()+simple.gap()==simple.quantity().y(),"maximum immediately above quantity");
                check(simple.form().bottom()-r.get(r.size()-1).bottom()==r.get(0).y()-simple.form().y(),"balanced top/bottom");
                if(h>=149)check(simple.price().height()>0&&simple.portions().size()==5&&simple.title().height()>0,"all controls fit normal screen");
            }
            var spot=ExchangeSimpleLayout.spotForm(area);
            if(!spot.sides().isEmpty()){
                var r=new ArrayList<Box>();
                add(r,spot.balance());r.add(whole(spot.sides()));add(r,spot.kind());add(r,spot.price());
                add(r,spot.available());add(r,spot.quantity());if(!spot.portions().isEmpty())r.add(whole(spot.portions()));
                add(r,spot.total());rows(area,r,spot.gap());
                aligned(whole(spot.sides()),spot.sides(),spot.gap());
                if(!spot.portions().isEmpty())aligned(whole(spot.portions()),spot.portions(),spot.gap());
                check(spot.available().bottom()+spot.gap()==spot.quantity().y(),"maximum above spot quantity");
                check(spot.submit().x()==spot.quantity().x()&&spot.submit().right()==spot.quantity().right(),"submit aligns with inputs");
                inside(area,spot.submit());check(spot.total().bottom()+spot.gap()<=spot.submit().y(),"total cannot overlap submit");
                if(spot.warning().height()>0){inside(area,spot.warning());check(spot.warning().y()>=spot.total().bottom()+spot.gap()&&spot.warning().bottom()+spot.gap()<=spot.submit().y(),"warning bounded");}
                if(spot.preview().height()>0){inside(area,spot.preview());check(spot.preview().y()>=spot.total().bottom()+spot.gap()&&spot.preview().bottom()+spot.gap()==spot.submit().y(),"preview bounded");if(spot.warning().height()>0)check(spot.warning().bottom()+spot.gap()<=spot.preview().y(),"preview after warning");}
                if(h>=130)check(spot.portions().size()==5&&spot.quantity().height()>=10,"all normal controls fit");
            }
            count++;
        }
        System.out.println("Simple and advanced spot: "+count+" viewport geometries; all rows, widths, presets and warning regions checked.");
    }
}
