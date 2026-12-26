package com.sss.cryptoeconomy.achievement;
import java.util.BitSet;
public final class AchievementLayoutTest {
    private static void require(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static boolean inside(AchievementLayout.Rect a,AchievementLayout.Rect b){
        return b.x()>=a.x()&&b.y()>=a.y()&&b.right()<=a.right()&&b.bottom()<=a.bottom();
    }
    private static void verifyFace(AchievementLayout.Card c,boolean tier){
        var f=AchievementLayout.face(c.width(),c.height(),tier);
        int end=0;
        if(f.lockSize()>0){
            int halo=f.lockSize()==7?2:1;
            require(f.lockY()-halo>=1,"bad centered status slot");
            end=f.lockY()+f.lockSize()+halo;
        }
        if(f.iconSize()>0){
            require(f.iconSize()<=c.width()-4&&f.iconY()>=end+2,"icon width/lock");
            end=f.iconY()+f.iconSize();
        }
        int[] lines={f.tierY(),f.titleY(),f.footerY(),f.barY()};
        for(int i=0;i<lines.length;i++)if(lines[i]>=0){
            require(lines[i]>=end,"face overlaps ["+c+", "+f+"]");
            end=lines[i]+(i==3?4:9);
        }
        require(end<=c.height()-2,"face clipped by raised edge");
        if(c.height()>=100&&c.width()>=52)require(f.iconSize()>=26,"no readable icon");
        if(c.height()>=116&&tier){
            var wrapped=AchievementLayout.face(c.width(),c.height(),true,true);
            require(wrapped.titleY()+19<=wrapped.footerY()&&wrapped.tierY()+9<=wrapped.titleY(),"two-line caption has no clearance");
            require(wrapped.iconY()+wrapped.iconSize()<=wrapped.tierY()&&wrapped.iconSize()>=26,"wrapped title crowds the tier icon");
            require(wrapped.lockY()==f.lockY()&&wrapped.barY()==f.barY(),"wrapping shifted status or progress");
        }
        if(c.height()>=110&&tier)require(f.tierY()>=0&&f.footerY()>=0&&f.barY()>=0,"missing tier detail");
    }
    private static long modalChecks(){
        long count=0;
        int[] widths={176,191,216,239,254,272,287,296,303,312,319,320,321,344,360,384,420,439,440,441,456,488,508,523,524,525,576,640,854,1024,1920,3840};
        int[] heights={122,128,136,144,157,175,180,187,190,199,200,201,216,224,239,240,241,266,280,292,304,308,319,320,321,360,392,480,1080,2160};
        for(int w:widths)for(int h:heights)for(int mode=-1;mode<=6;mode++){
            boolean tier=mode<0;
            int n=tier?5:mode;
            var bounds=new AchievementLayout.Rect(0,0,w,h);
            var zero=tier?AchievementLayout.category(w,h,-3):AchievementLayout.overview(w,h,n,-3);
            var last=tier?AchievementLayout.category(w,h,Integer.MAX_VALUE):AchievementLayout.overview(w,h,n,Integer.MAX_VALUE);
            require(zero.first()==0&&last.first()==zero.maxFirst(),"scroll clamp");
            require(inside(bounds,zero.panel())&&inside(zero.panel(),zero.body()),"out-of-window modal or grid");
            require(Math.abs(zero.panel().x()*2+zero.panel().width()-w)<=1&&Math.abs(zero.panel().y()*2+zero.panel().height()-h)<=1,"modal not centered");
            require(zero.body().y()-zero.panel().y()==32,"unexpected tabs or unsafe header");
            if(tier){
                require(inside(zero.panel(),zero.details())&&zero.details().height()>0,"detail clips panel");
                require(zero.body().bottom()<=zero.details().y()-4,"pointer clips cards frame");
                require(Math.abs(2*zero.details().x()+zero.details().width()-2*zero.panel().x()-zero.panel().width())<=1,"detail not center anchored");
                require(zero.panel().width()>AchievementLayout.overview(w,h,6,0).panel().width(),"category must open a wider window at every GUI scale");
                if(w>=320)require(zero.columns()==5&&zero.maxFirst()==0,"vanilla GUI should show all five");
            }else require(zero.details().height()==0,"unexpected overview detail");
            var seen=new BitSet();
            for(int i=0;i<=zero.maxFirst();i++){
                var m=tier?AchievementLayout.category(w,h,i):AchievementLayout.overview(w,h,n,i);
                require(m.panel().equals(zero.panel())&&m.body().equals(zero.body())&&m.details().equals(zero.details()),"overlay moved on selection");
                for(int j=0;j<m.cards().size();j++){
                    var a=m.cards().get(j);seen.set(a.index());count++;
                    var cr=new AchievementLayout.Rect(a.x(),a.y(),a.width(),a.height());
                    require(inside(m.body(),cr)&&cr.x()>=m.body().x()+4&&cr.right()<=m.body().right()-4&&cr.y()>=m.body().y()+4&&cr.bottom()<=m.body().bottom()-4,"bad grid inset");
                    require(a.width()>0&&a.height()>=22,"unreadable card");
                    verifyFace(a,tier);
                    if(tier){
                        int center=a.x()+a.width()/2;
                        require(center>=m.details().x()+15&&center<=m.details().right()-15,"pointer collides with inspector corner");
                        require(a.index()==i+j&&a.y()==m.cards().get(0).y(),"tier order / wrapped tier");
                        if(h>=180)require(a.height()>a.width(),"tier card not portrait");
                    }
                    if(j>0){
                        var prev=m.cards().get(j-1);
                        if(prev.y()==a.y())require(a.x()==prev.x()+prev.width()+4,"uneven column gap");
                        else require(!tier&&a.y()==prev.y()+prev.height()+4,"uneven row gap");
                    }
                    if(j==0||m.cards().get(j-1).y()!=a.y()){
                        int end=j;while(end+1<m.cards().size()&&m.cards().get(end+1).y()==a.y())end++;
                        var edge=m.cards().get(end);
                        require(Math.abs((a.x()-m.body().x())-(m.body().right()-edge.x()-edge.width()))<=1,"row not centered");
                    }
                }
            }
            require(seen.cardinality()==n,"unreachable card in compact GUI");
        }
        var a=AchievementLayout.overview(854,480,6,0);var b=AchievementLayout.category(854,480,0);
        require(a.cards().size()==6&&a.columns()==3&&a.maxFirst()==0,"desktop overview not a 3x2 launcher");
        require(b.panel().width()>a.panel().width()&&b.panel().width()-a.panel().width()<=96,"desktop category should be slightly wider");
        int c0=b.cards().get(0).x()+b.cards().get(0).width()/2, c4=b.cards().get(4).x()+b.cards().get(4).width()/2;
        require(b.details().height()>=80&&b.details().width()==c4-c0+32,"detail follows actual tier centers");
        require(Math.abs(c0-b.details().x()-16)<=1&&Math.abs(b.details().right()-c4-16)<=1,"symmetric end shoulders");
        require(a.cards().get(0).y()-a.body().y()>=8&&b.cards().get(0).y()-b.body().y()>=8,"Apps inner frame padding");
        return count;
    }

    public static void main(String[] args){
        System.out.println("AchievementLayoutTest passed "+modalChecks()+" modal card placements");
    }
}
