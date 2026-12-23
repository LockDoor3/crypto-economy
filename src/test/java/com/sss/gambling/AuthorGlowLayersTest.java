package com.sss.gambling;

public final class AuthorGlowLayersTest {
    public static void main(String[] args){
        var stack=new AuthorGlowLayers();
        for(int i=0;i<5;i++){
            check(stack.add(i*100L)==i,"allocate another burst");
            check(stack.count(i*100L)==i+1,"active count");
        }
        check(stack.add(500)==-1&&stack.count(500)==5,"sixth click group rejected");
        check(stack.age(0,500)==500&&stack.age(4,500)==100,"older bursts are not restarted");
        check(stack.energy(1000)==5f&&stack.energy(2_999)<5f,"summed brightness rises and fades");
        check(stack.add(3_000)==0&&stack.newest(3_000)==0&&stack.count(3_000)==5,"expired slot can be reused");
        check(stack.age(1,3_000)==2_900,"expiration never resets other slots");
        check(stack.count(6_001)==0,"all effects expire");
        stack.add(7_000);
        stack.clear();
        check(stack.count(7_001)==0,"closing settings clears effects");
        System.out.println("Author glow: 5 independent bursts, visual energy, expiry and reset passed.");
    }
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
}
