package com.sss.cryptoexchange.client;

import com.sss.cryptoeconomy.LaptopLayoutGrid;
import com.sss.cryptoeconomy.client.EconomyScrollbar;
import static com.sss.cryptoexchange.client.ExchangeTheme.Area;

/** Preserve the former unscrolled statistics card width; use outer margin for a permanent scroll lane. */
record StatisticsViewport(Area scrollArea,int contentWidth) {
    static final int LANE=EconomyScrollbar.WIDTH+LaptopLayoutGrid.GAP;
    static StatisticsViewport fit(Area content){
        int width=Math.min(832,content.width()-16),height=content.height()-57;
        if(width<46||height<=0)return null;
        int left=content.x()+(content.width()-width)/2;
        // On narrow layouts borrow at most three pixels from the left margin, not from cards.
        left-=Math.max(0,left+width+LANE-content.right());
        return new StatisticsViewport(new Area(left,content.y()+52,width+LANE,height),width);
    }
}
