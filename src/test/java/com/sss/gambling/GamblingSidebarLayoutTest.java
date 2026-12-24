package com.sss.gambling;

public final class GamblingSidebarLayoutTest {
    public static void main(String[] args){
        int cases=0;
        for(int x=-25;x<=25;x+=5)for(int y=-21;y<=21;y+=7)for(int h=186;h<=900;h+=3)for(int w=72;w<=160;w+=11){
            var l=new GamblingSidebarLayout(x,y,w,h);
            require(l.buttonX()-x==GamblingSidebarLayout.INSET,"left inset");
            require(x+w-l.buttonX()-l.buttonWidth()==GamblingSidebarLayout.INSET,"right inset");
            require(y+h-l.utilityY(2)-l.buttonHeight()==GamblingSidebarLayout.INSET,"bottom inset");
            require(l.gameY(0)-y==GamblingSidebarLayout.INSET,"top inset");
            for(int i=1;i<3;i++)require(l.utilityY(i)-l.utilityY(i-1)-l.buttonHeight()==l.gap(),"equal utility gaps");
            for(int i=1;i<9;i++)require(l.gameY(i)-l.gameY(i-1)-l.buttonHeight()==l.gap(),"equal game gaps");
            require(l.dividerY()-l.gameY(8)-l.buttonHeight()>=l.gap(),"upper group clear of divider");
            require(l.utilityY(0)-l.dividerY()-1==l.gap(),"lower group clear of divider");
            require(l.buttonHeight()>=11,"readable compact controls");
            cases++;
        }
        System.out.println("Sidebar frame, bottom group, divider and hit rectangles: "+cases+" geometry cases.");
    }
    private static void require(boolean valid,String message){if(!valid)throw new AssertionError(message);}
}