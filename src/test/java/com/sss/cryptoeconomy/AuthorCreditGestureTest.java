package com.sss.cryptoeconomy;

public final class AuthorCreditGestureTest {
    public static void main(String[] args){
        var gesture=new AuthorCreditGesture();
        check(!gesture.click(100)&&!gesture.click(420)&&gesture.click(720),"three rapid clicks");
        check(!gesture.click(860)&&!gesture.click(980)&&gesture.click(1100),"another triple click can stack immediately");
        check(!gesture.click(3730)&&!gesture.click(4750)&&!gesture.click(5000),"first click expires");
        gesture.reset();
        check(!gesture.click(5080)&&!gesture.click(5220)&&gesture.click(5430),"unrelated click resets sequence");
        System.out.println("Author celebration: triple click only, expiry, reset, and rapid consecutive groups passed.");
    }
    private static void check(boolean yes,String what){if(!yes)throw new AssertionError(what);}
}
