package com.sss.cryptoeconomy.achievement;
import java.util.BitSet;
public final class AchievementLayoutTest {
    public static void main(String[] args){
        long checks=0;
        for(int w=176;w<=440;w+=3)for(int h=122;h<=312;h+=3)for(int categories=3;categories<=6;categories++)for(int count:new int[]{categories,5}){
            var first=AchievementLayout.fit(w,h,categories,count,0);
            var seen=new BitSet();
            for(int scroll=0;scroll<=first.maxScrollRow();scroll++){
                var l=AchievementLayout.fit(w,h,categories,count,scroll);
                for(var a:l.cards()){
                    int xInset=l.frameInset()+l.cardInset();
                    if(a.x()<xInset||a.x()+a.width()>w-xInset||a.y()<l.bodyTop()+l.verticalInset()||a.y()+a.height()>l.bodyBottom()-l.verticalInset()||a.height()<22)throw new AssertionError("card clips inside Apps frame "+w+"x"+h);
                    var content=AchievementLayout.content(a.width(),a.height());
                    int lockEnd=content.lockY()+content.lockSize()+(content.lockSize()==7?2:1);
                    if(content.lockY()-(content.lockSize()==7?2:1)<2||lockEnd+2>content.titleY())throw new AssertionError("lock clips title");
                    if(content.iconSize()>0&&(content.iconY()<lockEnd+3||content.iconY()+content.iconSize()+3>content.titleY()))throw new AssertionError("icon clips lock/caption");
                    if(content.full()&&(content.titleY()+10>content.footerY()||content.footerY()+12>a.height()-2))throw new AssertionError("caption/progress overlaps raised face");
                    if(a.height()>=100&&a.width()>=100&&content.iconSize()<42)throw new AssertionError("full-size icon too small");
                    for(int mx:new int[]{0,w/2,w-1})for(int my:new int[]{0,h/2,h-1}){
                        var t=AchievementLayout.tooltip(w,h,mx,my,200,95);
                        if(t.x()<4||t.y()<4||t.x()+t.width()>w-4||t.y()+t.height()>h-4)throw new AssertionError("tooltip out of screen");
                    }
                    seen.set(a.index());checks++;
                    for(var b:l.cards())if(a.index()!=b.index()&&a.x()<b.x()+b.width()&&a.x()+a.width()>b.x()&&a.y()<b.y()+b.height()&&a.y()+a.height()>b.y())throw new AssertionError("cards overlap");
                }
            }
            if(seen.cardinality()!=count)throw new AssertionError("not all cards reachable");
        }
        for(int count:new int[]{5,6}){
            var wide=AchievementLayout.fit(440,312,6,count,0);
            if(wide.frameInset()!=8||wide.cardInset()!=8||wide.cards().size()!=count||wide.maxScrollRow()!=0)throw new AssertionError("full-size Apps frame");
            var first=wide.cards().get(0);var last=wide.cards().get(wide.cards().size()-1);
            if(first.y()+first.height()>=last.y()||Math.abs(wide.cards().get(3).x()+last.x()+last.width()-440)>1)throw new AssertionError("centered bottom row");
        }
        System.out.println("AchievementLayoutTest passed "+checks+" framed card, icon, caption and tooltip bounds");
    }
}
