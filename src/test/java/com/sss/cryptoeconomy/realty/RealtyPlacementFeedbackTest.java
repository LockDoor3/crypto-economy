package com.sss.cryptoeconomy.realty;

public final class RealtyPlacementFeedbackTest {
    public static void main(String[] args){
        var state=new RealtyPlacementFeedback();
        state.reject("busy");
        state.clearDisabled(); // a successful quote refresh may enable Build, but must not erase the refusal
        check("busy".equals(state.rejection())&&!state.showDisabled(true),"busy persists after a valid quote");
        check(!RealtyPlacementFeedback.preferCurrentSite("busy"),"busy takes priority over site status");
        check(RealtyPlacementFeedback.preferCurrentSite("blocked"),"fresh site details can refine a terrain refusal");
        state.reset();check(state.rejection()==null,"new attempt or edited blueprint clears the last refusal");
        state.clickedDisabled();check(state.showDisabled(false)&&!state.showDisabled(true),"disabled-click state");
        state.clearDisabled();check(!state.showDisabled(false),"enabled controls clear stale disabled-click state");
        state.reject("bad\nline");check("unavailable".equals(state.rejection()),"only stable reason codes may be logged");
        check("checking".equals(RealtyPlacementFeedback.disabledReason(true,true,false,true,true,false,null,true,false)),"processing");
        check("occupied".equals(RealtyPlacementFeedback.disabledReason(false,true,false,true,true,true,"occupied",false,false)),"exact site reason");
        check("quote_pending".equals(RealtyPlacementFeedback.disabledReason(false,false,false,false,false,false,null,false,true)),"pending price");
        check("unpriced".equals(RealtyPlacementFeedback.disabledReason(false,true,true,true,true,false,null,true,false)),"unpriced materials");
        check("nothing_to_do".equals(RealtyPlacementFeedback.disabledReason(false,true,false,false,true,false,null,true,false)),"no work");
        check("low_balance".equals(RealtyPlacementFeedback.disabledReason(false,true,false,true,true,false,null,false,false)),"wallet");
        check(RealtyPlacementFeedback.disabledReason(false,true,false,true,true,false,null,true,false)==null,"valid build");
        for(int sw=200;sw<=1280;sw+=3)for(int sh=190;sh<=720;sh++)for(int pitch=9;pitch<=12;pitch++){
            int budget=RealtyPlacementFeedback.panelBudget(sh,pitch);
            check(budget>=RealtyPanelLayout.MIN_GUI_HEIGHT&&budget<=sh,"valid layout budget");
            var panel=RealtyPanelLayout.forHeight(budget);
            int w=Math.min(194,Math.max(136,sw/2-12)),x=Math.max(4,sw-w-8),y=panel.panelTop(budget);
            check(y+panel.height()<sh,"control panel fits");
            var strip=RealtyPlacementFeedback.below(x,y,w,panel.height(),sh,pitch);
            if(budget<sh)check(strip!=null,"reserved strip exists");
            if(strip!=null){
                check(strip.y()>y+panel.height()&&strip.lines()>=1&&strip.lines()<=3,"separate bounded error strip");
                check(strip.x()>=0&&strip.x()+strip.width()<=sw&&strip.y()+strip.height(strip.lines())<sh,"strip inside viewport");
                check(strip.textWidth()>0&&strip.textY()>=strip.y(),"safe text inset");
                check(strip.contains(strip.x(),strip.y(),1)&&!strip.contains(strip.x()+strip.width(),strip.y(),1),"tooltip hit target");
            }else check(budget==sh,"minimum viewport uses existing compact notice instead of overlapping controls");
        }
        System.out.println("Placement rejection persistence, reason selection and bounded diagnostic strip passed.");
    }
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
