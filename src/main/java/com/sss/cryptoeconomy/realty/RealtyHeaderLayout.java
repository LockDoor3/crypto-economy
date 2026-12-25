package com.sss.cryptoeconomy.realty;

import java.math.BigDecimal;
import java.math.BigInteger;

/** Geometry only; values for shared close and badge widgets are supplied by their owners. */
record RealtyHeaderLayout(int titleX,int titleWidth,int titleCenter,int badgeRight,int badgeWidth) {
    /** The same ungrouped exact USDT number as Gambling's Ctrl+C, not the animated text. */
    static String copyValue(BigInteger cents,boolean controlC,boolean editing,boolean sameHeader,boolean hovered){
        if(cents==null||!controlC||editing||!sameHeader||!hovered)return null;
        return new BigDecimal(cents,2).stripTrailingZeros().toPlainString();
    }

    static RealtyHeaderLayout of(int panelX,int panelWidth,int titlePreferred,int badgeMinimum,
                                int inset,int closeWidth,int closeGap,int gap) {
        int left=panelX+inset, center=panelX+panelWidth/2;
        int right=panelX+panelWidth-inset-closeWidth-closeGap;
        int usable=Math.max(0,right-left);
        int desired=Math.max(0,titlePreferred);
        if(usable<badgeMinimum){
            int titleWidth=Math.min(desired,usable);
            return new RealtyHeaderLayout(left,titleWidth,left+titleWidth/2,right,0);
        }
        int titleRoom=Math.max(0,usable-badgeMinimum-gap);
        int preferredLeft=center-desired/2;
        int preferredRight=preferredLeft+desired;
        if(preferredLeft>=left&&preferredRight+gap<=right-badgeMinimum)
            return new RealtyHeaderLayout(preferredLeft,desired,center,right,right-preferredRight-gap);
        int titleWidth=Math.min(desired,titleRoom);
        int badgeLeft=titleWidth==0?left:left+titleWidth+gap;
        return new RealtyHeaderLayout(left,titleWidth,left+titleWidth/2,right,right-badgeLeft);
    }
}
