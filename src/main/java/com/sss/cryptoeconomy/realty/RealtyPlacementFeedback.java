package com.sss.cryptoeconomy.realty;

/** A submitted rejection is independent of the asynchronously refreshed estimate. */
final class RealtyPlacementFeedback {
    private static final int MAX_LINES=3, GAP=4, PAD_Y=3, BOTTOM=3;
    static final int PAD_X=7;
    private String rejection;
    private boolean disabledClick;

    String rejection(){return rejection;}
    void reject(String reason){rejection=safeCode(reason);disabledClick=false;}
    void clickedDisabled(){disabledClick=true;}
    boolean showDisabled(boolean active){return disabledClick&&!active;}
    void clearDisabled(){disabledClick=false;}
    void reset(){rejection=null;disabledClick=false;}

    static String safeCode(String reason){
        return reason!=null&&reason.matches("[a-z_]{1,48}")?reason:"unavailable";
    }

    static boolean preferCurrentSite(String rejection){
        return "blocked".equals(rejection)||"unloaded".equals(rejection)||"not_generated".equals(rejection)
                ||"materials_unstudied".equals(rejection);
    }

    static String disabledReason(boolean processing,boolean quotePresent,boolean unpriced,boolean hasBlocks,
                                 boolean sitePresent,boolean siteBlocked,String blocker,boolean affordable,boolean pending){
        if(processing)return "checking";
        if(sitePresent&&siteBlocked)return blocker==null?"site_blocked":safeCode(blocker);
        if(!quotePresent||!sitePresent)return pending?"quote_pending":"unavailable";
        if(unpriced)return "unpriced";
        if(!hasBlocks)return "nothing_to_do";
        if(!affordable)return "low_balance";
        return null;
    }

    // Reserve room only when the existing compact panel still fits. Tiny viewports retain its in-panel notice.
    static int panelBudget(int screenHeight,int pitch){
        int room=screenHeight-RealtyPanelLayout.MIN_GUI_HEIGHT-GAP-2*PAD_Y-BOTTOM;
        int lines=Math.max(0,Math.min(MAX_LINES,room/Math.max(1,pitch)));
        return lines==0?screenHeight:screenHeight-GAP-2*PAD_Y-BOTTOM-lines*pitch;
    }

    record Strip(int x,int y,int width,int lines,int pitch){
        int textWidth(){return width-2*PAD_X;}
        int textY(){return y+PAD_Y;}
        int height(int shown){return 2*PAD_Y+shown*pitch;}
        boolean contains(int mx,int my,int shown){return mx>=x&&mx<x+width&&my>=y&&my<y+height(shown);}
    }

    static Strip below(int x,int top,int width,int height,int screenHeight,int pitch){
        int y=top+height+GAP;
        int available=screenHeight-y-BOTTOM-2*PAD_Y;
        int lines=Math.min(MAX_LINES,available/Math.max(1,pitch));
        return lines<1||width<=2*PAD_X?null:new Strip(x,y,width,lines,pitch);
    }
}
