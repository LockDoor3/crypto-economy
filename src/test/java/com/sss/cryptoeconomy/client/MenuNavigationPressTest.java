package com.sss.cryptoeconomy.client;

public final class MenuNavigationPressTest {
    private static int checks;
    private static void check(boolean yes,String reason){checks++;if(!yes)throw new AssertionError(reason);}
    public static void main(String[] args){
        long[] time={0};boolean[] current={true},valid={true};int[] calls={0};
        MenuNavigationPress press=new MenuNavigationPress(()->current[0],()->time[0]);
        Runnable called=()->calls[0]++;
        check(!press.pending()&&!press.pressed("close"),"default unaffected");
        check(press.request("close",called)&&press.pending()&&press.pressed("close"),"accept and track exact key");
        check(!press.pressed("back")&&!press.request("back",called),"repeat not scheduled");
        time[0]=84_000_000;press.rendered();press.tick();
        check(calls[0]==0&&press.pressed("close"),"hold until deadline");
        time[0]=85_000_000;press.tick();press.rendered();press.tick();
        check(calls[0]==1&&!press.pending(),"exactly one transition after display");
        check(press.request("back",called),"next request allowed");
        time[0]+=500_000_000;press.tick();
        check(calls[0]==1,"slow client still must paint first frame");
        press.rendered();
        check(calls[0]==1&&press.pressed("back"),"first rendered frame visible, no same-frame transition");
        press.tick();
        check(calls[0]==2&&!press.pending(),"later tick transitions once");

        check(press.request("close",called),"new pending close");
        press.rendered();current[0]=false;time[0]+=200_000_000;press.tick();
        check(calls[0]==2&&!press.pending(),"screen replacement cancels");
        current[0]=true;press.rendered();press.tick();
        check(calls[0]==2,"stale request never runs on reopened screen");
        check(press.request("tab",()->valid[0],called),"conditional page navigation");
        press.rendered();valid[0]=false;time[0]+=200_000_000;press.rendered();
        check(calls[0]==2&&!press.pending(),"changed page/refused context cancels");
        valid[0]=true;
        check(press.request("escape",called),"keyboard navigation can be explicitly deferred");
        press.cancel();time[0]+=200_000_000;press.rendered();press.tick();
        check(calls[0]==2&&!press.pending(),"removed/init discard");
        current[0]=false;
        check(!press.request("close",called),"inactive screen cannot request");
        current[0]=true;
        check(press.request("nav",()->{
            check(!press.pending(),"consumed before callback");
            calls[0]++;
        }),"request callback");
        press.rendered();time[0]+=200_000_000;press.rendered();
        check(calls[0]==3&&!press.pending(),"render can finish after first frame");
        // Monotonic subtraction is safe even if nanoTime wraps its signed long representation.
        time[0]=Long.MAX_VALUE-10;
        check(press.request("overflow",called),"wraparound request");
        press.rendered();time[0]+=MenuNavigationPress.PRESS_NANOS;
        press.tick();check(calls[0]==4,"monotonic duration works across wrap");
        check(!press.request("invalid",()->{throw new IllegalStateException();},called),"invalid guard refuses");
        // A held pointer animates, but closing never happens from time, tick, or extraction.
        check(press.requestClose("x",called),"pointer arms close");
        time[0]+=500_000_000;press.rendered();press.tick();
        check(calls[0]==4&&press.pending()&&press.closeDepression("x",0f)==1f,"held pointer remains pressed indefinitely");
        check(press.releaseClose(true)&&calls[0]==5&&!press.pending(),"mouse release dispatches synchronously once");
        check(!press.releaseClose(true),"duplicate release ignored");
        check(press.requestClose("x",called)&&press.releaseClose(true)&&calls[0]==6,"fast click needs no visible frame or delay");
        check(press.requestClose("x",called)&&press.releaseClose(false)&&calls[0]==6,"drag outside cancels");
        check(press.closeNow("x",called)&&calls[0]==7&&!press.pending(),"keyboard closes synchronously");
        check(press.requestClose("x",()->valid[0],called),"guarded pointer");valid[0]=false;
        check(press.releaseClose(true)&&calls[0]==7,"stale guard cancels release");valid[0]=true;
        boolean[] down={true};var held=new MenuNavigationPress(()->true,()->time[0],()->down[0]);
        check(held.requestClose("x",called),"lost-release fixture");down[0]=false;held.tick();
        check(!held.pending()&&calls[0]==7,"missed physical release cancels, never dispatches");
        var nativeInjected=new MenuNavigationPress(()->true,()->false);
        check(nativeInjected.requestClose("x",called),"production constructor arms pointer with injected input state");
        nativeInjected.tick();check(!nativeInjected.pending()&&calls[0]==7,"native release state injected, missed release cancels");
        check(MenuCloseKeys.accept(69)&&!MenuCloseKeys.accept(69),"repeat never closes parent");
        check(MenuCloseKeys.accept(256)&&!MenuCloseKeys.accept(256),"escape shares close latch");
        MenuCloseKeys.release(69);check(MenuCloseKeys.accept(69),"fresh remapped/inventory key release re-arms");
        MenuCloseKeys.release(69);MenuCloseKeys.release(256);
        // 26.3 AbstractButton.onClick forwards the actual MouseButtonEvent to onPress;
        // native keyPressed forwards its KeyEvent after selection validation.
        // Exercise the real themed widget rather than only the state machine.
        int[] widgetCalls={0};
        var widgetNav=new MenuNavigationPress(()->true,()->time[0]);
        var back=EconomyStyle.closeNavigationWidget(0,0,60,20,net.minecraft.network.chat.Component.literal("Back"),
                widgetNav,"back",()->valid[0],()->widgetCalls[0]++);
        back.onClick(GuiInput.leftClick(8,8),false);
        check(widgetNav.pressed("back")&&widgetCalls[0]==0,"native mouse callback arms Back without closing");
        time[0]+=500_000_000;widgetNav.rendered();widgetNav.tick();
        check(widgetCalls[0]==0&&widgetNav.closeDepression("back",0f)==1f,"Back remains visibly held with no time-based close");
        check(widgetNav.releaseClose(back.isMouseOver(8,8))&&widgetCalls[0]==1,"Back release inside closes immediately");
        back.onClick(GuiInput.leftClick(8,8),false);
        check(widgetNav.releaseClose(back.isMouseOver(70,8))&&widgetCalls[0]==1,"Back release outside cancels");
        var enter=new net.minecraft.client.input.KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_RETURN,0,0);
        back.onPress(enter);
        check(widgetCalls[0]==2&&!widgetNav.pending(),"native Back keyboard selection closes immediately");
        valid[0]=false;back.onClick(GuiInput.leftClick(8,8),false);back.onPress(enter);
        check(widgetCalls[0]==2&&!widgetNav.pending(),"invalid Back never arms or executes");
        valid[0]=true;back.active=false;back.onClick(GuiInput.leftClick(8,8),false);back.onPress(enter);
        check(widgetCalls[0]==2&&!widgetNav.pending(),"disabled Back never arms or executes");
        System.out.println("MenuNavigationPressTest PASS: "+checks+" checks; frame guarantee, elapsed press, replay, stale context, cancellation.");
    }
}
