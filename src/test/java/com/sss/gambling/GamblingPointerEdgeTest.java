package com.sss.gambling;
import static com.sss.gambling.GamblingMesh.*;

public final class GamblingPointerEdgeTest {
    public static void main(String[] args) {
        for(int i=0;i<32;i++){
            double turn=i/32.0, angle=2*Math.PI*turn;
            Point tip=polar(0,0,49,turn), tail=polar(0,0,56.2,turn);
            Point left=new Point(tail.x()-2.8*Math.cos(angle),tail.y()-2.8*Math.sin(angle));
            Point right=new Point(tail.x()+2.8*Math.cos(angle),tail.y()+2.8*Math.sin(angle));
            check(tip,left,right);
        }
        check(new Point(0,5),new Point(-5,-5),new Point(5,-5));
        System.out.println("Pointer coverage remains symmetric on three edges at all 32 sampled dial angles.");
    }

    private static void check(Point a,Point b,Point c){
        for(int scale:new int[]{1,2,3,4,6}){
            double half=.60/scale;
            for(double width:new double[]{half,-half}){
                checkCorner(a,b,c,width);
                checkCorner(b,c,a,width);
                checkCorner(c,a,b,width);
            }
        }
    }

    private static void checkCorner(Point a,Point b,Point c,double width){
        Point corner=offsetCorner(a,b,c,width);
        near(distance(a,b,corner),width);
        near(distance(b,c,corner),width);
        Point other=offsetCorner(a,b,c,-width);
        near((corner.x()+other.x())/2,b.x());
        near((corner.y()+other.y())/2,b.y());
    }

    private static double distance(Point from,Point to,Point p){
        double x=to.x()-from.x(), y=to.y()-from.y();
        return (x*(p.y()-from.y())-y*(p.x()-from.x()))/Math.hypot(x,y);
    }

    private static void near(double got,double want){
        if(Math.abs(got-want)>1e-8)throw new AssertionError(got+" != "+want);
    }
}
