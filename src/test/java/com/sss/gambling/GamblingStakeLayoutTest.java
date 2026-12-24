package com.sss.gambling;

/** Tests both regular and compact real stake-column geometries without Minecraft startup. */
public final class GamblingStakeLayoutTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args){
        int count=0;
        for(int top=-20;top<=40;top++)for(int h=228;h<=600;h++){
            var s=new GamblingStakeLayout(top,h);int gap=h<240?2:4;
            check(s.fieldY()-s.fieldCaptionY(9)-9==4,"caption-to-field gap");
            check(s.quickY()-s.fieldY()-GamblingStakeLayout.FIELD_HEIGHT==4,"field-to-quick gap");
            check(s.nextY()-s.quickY()-GamblingStakeLayout.QUICK_HEIGHT==gap,"quick-to-next section gap");
            check(s.nextCaptionY()-s.nextY()==gap,"next caption matches payout inset");
            check(s.casesDifficultyY(9)-s.nextCaptionY()-9==gap,"case difficulty after caption");
            check(s.difficultyY()-s.nextY()-GamblingStakeLayout.SLIDER_HEIGHT==gap,"Plinko slider gap");
            check(s.slotsPaytableY()-s.nextY()-GamblingStakeLayout.SLOT_ROW_HEIGHT==gap,"slots row gap");
            check(s.slotsProgressY()>=s.slotsPaytableY()+GamblingStakeLayout.SLOT_ROW_HEIGHT+gap,"slots progress after paytable");
            check(s.slotsProgressY()+32+gap<=s.actionY(),"progress cannot touch action");
            check(s.minePayoutY()<s.mineRandomY()-gap,"mines payout fits before random action");
            check(s.lotteryPaytableY()+18<=s.actionY()-20,"lottery paytable doesn't touch auto");
            var u=s.upgrader();
            check(u.targetTitleY()==s.nextCaptionY(),"upgrader label matches case caption");
            check(u.rowHeight()>0&&u.limitHeight()>0&&u.multiplierY()+u.rowHeight()<=s.actionY()-gap,"upgrader controls bounded");
            check(new GamblingStakeLayout(top+1,h).fieldY()==s.fieldY()+1,"frame-relative coordinates, no global snapping");
            count++;
        }
        System.out.println("Stake layout parity: "+count+" regular/compact anchored geometries, captions, payout, controls.");
    }
}