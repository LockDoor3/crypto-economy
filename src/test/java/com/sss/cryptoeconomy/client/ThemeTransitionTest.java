package com.sss.cryptoeconomy.client;

public final class ThemeTransitionTest {
    private static int count;
    private static void check(boolean value,String reason){count++;if(!value)throw new AssertionError(reason);}
    private static EconomyStyle.ThemePaint paint(int c){
        return new EconomyStyle.ThemePaint(new EconomyStyle.Palette(false,c,c,c,c,c,c,c,c,c,c,c,c,c,c,c),c,c,c);
    }
    public static void main(String[] args){
        var a=paint(0xff001020);var b=paint(0xff4080f0);var c=paint(0xff208040);
        var transition=new ThemeTransition(a,0);
        check(transition.activeFrame(100)==null,"initial state uses original painter, not override");
        transition.retarget(b,1,100);
        var start=transition.activeFrame(100);
        check(start.paint()==a&&start.selection(0)==1,"no jump at start");
        var middle=transition.activeFrame(250);
        check(middle.paint().palette().window()==0xff204888&&middle.selection(0)==.5f&&middle.selection(1)==.5f,"half blend");
        for(int i=1;i<1000;i++)check(transition.activeFrame(250)==middle,"same cached object for same frame");
        transition.retarget(c,2,270);
        check(transition.activeFrame(270)==middle,"retarget begins at actual displayed frame, even between renders");
        var retargeted=transition.activeFrame(420);
        check(retargeted.selection(0)==.25f&&retargeted.selection(1)==.25f&&retargeted.selection(2)==.5f,"retarget blends selections");
        check(transition.activeFrame(569)!=null,"animation exists until 300ms");
        check(transition.activeFrame(570)==null&&transition.activeFrame(900)==null,"exact 300ms then original painter");
        transition.retarget(b,1,900);
        check(transition.activeFrame(900).paint()==c&&transition.activeFrame(900).selection(2)==1,"next transition starts at exact stable target");
        transition.reset(a,0);
        check(transition.activeFrame(1000)==null,"reopen resets to original painter");
        for(var from:EconomyStyle.Theme.values())for(var to:EconomyStyle.Theme.values()){
            if(from==to)continue;
            var original=EconomyStyle.paint(from);var target=EconomyStyle.paint(to);
            transition.reset(original,from.ordinal());
            check(transition.activeFrame(0)==null,"all real themes stable before transition");
            transition.retarget(target,to.ordinal(),0);
            var first=transition.activeFrame(0);
            check(first.paint()==original&&first.selection(from.ordinal())==1,"actual starting paint exact");
            check(!original.palette().light()&&!target.palette().light(),"actual palettes all use raised painter");
            var last=transition.activeFrame(299);
            check(last.selection(to.ordinal())>.999f,"selection almost exactly at target before scope clears");
            check(last.paint().palette().equals(target.palette())&&last.paint().selectedDepth()==target.selectedDepth()
                    &&last.paint().selectedText()==target.selectedText()&&last.paint().panelDepth()==target.panelDepth(),
                    "final pre-clear full palette matches native stable colors to channel precision");
            check(transition.activeFrame(300)==null,"actual theme returns to original painter");
            transition.retarget(original,from.ordinal(),301);
            check(transition.activeFrame(301).paint()==target,"exact native end paint used as next start");
        }
        check(EconomyStyle.settingsFrame()==null,"normal scope has no visual override");
        var previous=EconomyStyle.swapSettingsFrame(middle);
        try{check(previous==null&&EconomyStyle.theme()==middle.paint().palette(),"scope uses blended palette");}
        finally{EconomyStyle.swapSettingsFrame(previous);}
        check(EconomyStyle.settingsFrame()==null,"scope restored");
        System.out.println("ThemeTransition PASS "+count+" checks");
    }
}
