package com.sss.gambling;

import com.sss.cryptoeconomy.LaptopLayoutGrid;

public final class GamblingStakeGridTest {
    public static void main(String[] args){
        int tested=0;
        for(int anchor=-25;anchor<=29;anchor++)for(int height=228;height<=720;height++){
            var g=new GamblingStakeLayout(anchor,height);
            check(g.quickY()-g.fieldY()-GamblingStakeLayout.FIELD_HEIGHT==4,"field and quick row separated by grid gap");
            check(g.nextY()-g.quickY()-GamblingStakeLayout.QUICK_HEIGHT==g.gap(),"same next section after quick row");
            check(g.nextCaptionY()-g.nextY()==g.gap(),"payout and difficulty caption share next section start and text inset");
            check(g.fieldCaptionY(9)>=anchor+GamblingStakeLayout.PANEL_TOP,"stake caption in panel");
            check(g.casesDifficultyY(9)+18<=g.actionY()-21-g.gap(),"difficulty clear of drops action");
            check(g.difficultyY()+GamblingStakeLayout.DIFFICULTY_HEIGHT<=g.actionY()-29-g.gap(),"plinko arrows clear of mass action");
            check(g.minePayoutY()+18<=g.mineRandomY()-g.gap(),"compact mines has two-line bounded payout space");
            check(g.slotsPaytableY()+GamblingStakeLayout.SLOT_ROW_HEIGHT+g.gap()<=g.slotsProgressY(),"slot paytable does not overlap progress");
            check(g.lotteryPaytableY()+18+g.gap()<=g.actionY()-20,"lottery paytable clear of autoplay");
            var up=g.upgrader();
            check(up.targetTitleY()==g.nextCaptionY()&&up.targetY()>=up.targetTitleY()+up.targetTitleHeight(),"upgrader starts on common caption");
            check(up.targetY()+up.targetHeight()<=up.limitY()&&up.limitHeight()>0&&up.rowHeight()>0,"upgrader controls keep positive room");
            check(up.limitY()+up.limitHeight()<=up.chanceTitleY()&&up.chanceY()+up.rowHeight()<=up.multiplierTitleY(),"no overlapping sections");
            check(up.multiplierY()+up.rowHeight()+g.gap()<=g.actionY(),"upgrader final row clear of action");
            check(g.gap()==(height<240?2:4),"compact-only fallback");
            tested++;
        }
        System.out.println("Stake quick-row and next-section geometry: "+tested+" anchored layouts.");
    }
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
