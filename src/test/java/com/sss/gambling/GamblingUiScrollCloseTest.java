package com.sss.gambling;

import com.sss.cryptoeconomy.SmoothScrollPosition;
import java.nio.file.Files;
import java.nio.file.Path;

/** Native source wiring and deterministic model regression; no graphical client is needed. */
public final class GamblingUiScrollCloseTest {
    private static int cases;
    private static void require(boolean condition,String name){if(!condition)throw new AssertionError(name);cases++;}
    private static String source(String name)throws Exception{
        return Files.readString(Path.of("src/main/java/com/sss/gambling",name+".java"));
    }
    public static void main(String[] args)throws Exception{
        var motion=new SmoothScrollPosition();
        motion.update(0,100,1_000_000L);
        motion.update(100,100,36_000_000L);
        require(Math.abs(motion.position()-50)<.00001,"70ms smoothing midpoint");
        motion.update(100,100,106_000_000L);
        require(motion.position()==100,"70ms response reaches exact destination");
        motion.update(100,30,176_000_000L);
        require(motion.position()==30,"viewport changes clamp displayed and requested target");
        motion.drag(12.5,30,177_000_000L);
        require(motion.position()==12.5,"existing pointer drag follows directly");
        motion.snap(0);
        require(motion.position()==0,"tab reset");
        var screen=source("GamblingScreen");
        require(screen.contains("settingsMotion.update(settingsScroll,settingsMaxScroll()")
                &&screen.contains("control.getY() - displayedSettingsScroll"),"settings visual and widget hit geometry share the displayed offset");
        require(screen.contains("historyMotion.snap(scroll)")&&screen.contains("historyMotion.displacement(HISTORY_ROW)")
                &&screen.contains("historyMotion.first()+rowOffset/HISTORY_ROW"),"history drag direct and click offset aligned");
        require(screen.contains("top - displayedDetailsScroll")&&screen.contains("displayedDetailsScroll / detailsStatsMaxScroll"),
                "stats content and thumb align");
        for(String name:new String[]{"GamblingScreen","GamblingConfigPicker","GamblingConfigScreen","SlotsView","SlotsStatsView","LotteryPanels","LotteryPaytable"})
            require(source(name).contains("EconomyScrollbar.draw("),name+" uses canonical rail");
        require(source("GamblingConfigPicker").contains("updateScrollPosition();")
                &&source("GamblingConfigPicker").contains("widget.setY(rowY(row))")
                &&!source("GamblingConfigPicker").contains("scroll=next;rebuild();"),"client config scroll repositions existing widgets without rebuilds");
        require(source("GamblingConfigScreen").contains("scrollPosition.snap(scroll)"),"existing draggable config rail remains direct");
        require(source("SlotsView").contains("y -= displayedDialogScroll")&&source("SlotsView").contains("top - displayedDialogScroll"),"both slots dialog layouts use rendered pixels");
        require(source("LotteryPaytable").contains("body.y() - displayedScroll")&&source("LotteryPanels").contains("b.y() - displayedScroll"),"lottery panels align displayed rows");
        for(String key:new String[]{"modal-cases-close","modal-slots-close","modal-lottery-close","modal-home-close","modal-plinko-close"})
            require(screen.contains("modalClose(\""+key+"\"")&&screen.contains("menuNavigation.closeDepression(\""+key+"\",0)"),key+" queues and paints its actual pressed state");
        require(screen.contains("if(pointer)menuNavigation.requestClose(key,guard,action)")
                &&screen.contains("else menuNavigation.closeNow(key,guard,action)")
                &&screen.contains("menuNavigation.releaseClose(closeReleaseInside(x,y))"),
                "mouse arms only, release resolves synchronously; keyboard is instant");
        require(screen.contains("()->requestMainClose(false)")&&screen.contains("menuNavigation.requestClose(\"close\",valid,this::onClose)")
                &&screen.contains("menuNavigation.closeNow(\"close\",valid,this::onClose)")
                &&screen.contains("requestMainClose(true))closeButton.playDownSound"),
                "main mouse and native keyboard preserve one click sound and close target");
        require(screen.contains("if(escape||inventory&&!textFocused)")
                &&screen.contains("MenuCloseKeys.accept(key))requestCurrentClose(false)")
                &&screen.contains("MenuCloseKeys.inventory(minecraft")
                &&screen.contains(":!modal&&com.sss.cryptoeconomy.client.MenuCloseKeys.textFocused(this)"),
                "configured inventory binding and Escape close immediately, but actual visible text retains input");
        require(screen.contains("if(lottery.closeHit(width,height,x,y))requestCurrentClose(true);")
                &&screen.contains("if(slotsView.closeHit(font,x,y,width,height,number(wager)))requestCurrentClose(true);")
                &&screen.contains("casesView.clickDrops(x, y, width, height)) requestCurrentClose(true);")
                &&screen.contains("caseDrops&&casesView.dropCloseHit(mx,my,width,height)"),
                "modal mouse arms exact close target without invoking an unrelated tab action on release");
        require(screen.contains("if(closePressPending())return true;")&&screen.contains("!pointer&&slotsView.closeToken()==null)cancelSlotsDialog()"),
                "repeat guarded only during physical hold; summary without X retains old Escape action");
        for(String cfg:new String[]{"GamblingConfigPicker","GamblingConfigScreen"}){
            String config=source(cfg);
            require(config.contains("MenuCloseKeys.inventory(minecraft")&&config.contains("MenuCloseKeys.textFocused(this)")
                    &&config.contains("MenuCloseKeys.accept(")&&config.contains("))onClose();"),cfg+" preserves text Back destination and typing");
        }
        require(source("SlotsView").contains("dialog!=null&&!submitting")&&source("LotteryView").contains("dialog!=null&&!repeatPending"),
                "transaction dialogs cannot dismiss while submitting");
        var cards=source("GamblingCards");
        require(cards.contains("static void closeButton(")&&cards.contains("if(close){closeButton(g,box,enabled,hover?1:0,0);return;}"),"close uses canonical button painter before polling non-close pointer state");
        require(source("GamblingButton").contains("GamblingCards.closeButton(g,new GamblingCards.Box("),"main close uses same painter");
        System.out.println("Gambling scrollbar and close wiring: "+cases+" checks passed.");
    }
}
