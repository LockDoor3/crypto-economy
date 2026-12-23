package com.sss.cryptoeconomy;
public final class LaptopAppIconLayoutTest {
    public static void main(String[] args) {
        for(int w=54;w<=420;w++)for(int h=44;h<=150;h++){
            var a=LaptopAppIconLayout.vertical(w,h,Math.min(140,w),h,9);
            check(Math.abs(w-a.size()-2*a.x())<=1,"icon centered");
            check(a.labelY()-a.y()-a.size()==a.y(),"equal top and label gaps");
            check(h-2-a.labelY()-9>=a.y()&&h-2-a.labelY()-9<=a.y()+2,"balanced bottom gap");
        }
        var normal=LaptopAppIconLayout.vertical(136,66,136,66,9);
        check(normal.size()==33,"standard icon increased by fifty percent");
        for(int w=54;w<200;w++)for(int h=12;h<44;h++){
            int size=LaptopAppIconLayout.compact(h,w,200);
            check(size<=h-4&&w-size-(w>=86?24:14)>=20,"compact keeps a readable label");
        }
        System.out.println("Laptop icon: centered, separated from text and contained at compact and normal sizes.");
    }
    private static void check(boolean value,String what){if(!value)throw new AssertionError(what);}
}
