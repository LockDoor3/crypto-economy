package com.sss.cryptoeconomy;

import static com.sss.cryptoeconomy.MiningPayoutLayout.*;

public final class MiningPayoutRowLayoutTest {
    private static void ok(boolean value,String why){if(!value)throw new AssertionError(why);}
    private static void wiring() throws Exception {
        String screen="com/sss/cryptoeconomy/MiningPayoutScreen";
        try(var in=MiningPayoutRowLayoutTest.class.getResourceAsStream("/"+screen+".class")){
            var cls=new org.objectweb.asm.tree.ClassNode();
            new org.objectweb.asm.ClassReader(java.util.Objects.requireNonNull(in)).accept(cls,0);
            int caps=0,radii=0,flat=0;
            for(var method:cls.methods)for(var ins:method.instructions){
                if(!(ins instanceof org.objectweb.asm.tree.MethodInsnNode c))continue;
                if(method.name.equals("renderBg")&&c.owner.equals(screen)&&c.name.equals("payoutRow"))caps++;
                if(method.name.equals("payoutRow")&&c.name.equals("rowCornerRadius"))radii++;
                if(method.name.equals("drawPayoutRow")&&c.name.equals("fill"))flat++;
            }
            ok(caps==3&&radii==2&&flat==1,"native summary/history entrypoints, independent top/bottom and square middle");
        }
    }
    public static void main(String[] args) throws Exception {
        wiring();
        ok(HEIGHT==236&&ROW_STEP==16&&ROW_FACE_HEIGHT==15,"nine roomy rows");
        for(int i=0;i<ROWS;i++){
            int y=rowY(i,0);
            ok(iconY(y)-y==2&&y+ROW_FACE_HEIGHT-iconY(y)-COIN_SIZE==2,"coin centered with two-pixel margins");
            ok(textY(y)-y==3&&y+ROW_FACE_HEIGHT-textY(y)-TEXT_HEIGHT==3,"label centered with three-pixel margins");
        }
        ok(rowY(ROWS-1,0)+ROW_FACE_HEIGHT+GAP==LIST_BOTTOM&&LIST_BOTTOM+GAP<=FOOTER_Y,"rows and footer do not overlap");
        int views=0;
        ok(ROW_CORNER==4&&ROW_CORNER<12/2,"small exterior radius");
        ok(rowCornerRadius(0,0,true)==0&&rowCornerRadius(0,0,false)==0,"empty list");
        for(int entries=0;entries<=200;entries++){
            for(int offset=0;offset<=Math.max(0,entries-9);offset++){
                int count=visibleRows(entries,offset);
                ok(count>=0&&count<=9&&count==Math.min(entries-offset,9),"matching visible viewport");
                int topEnds=0,bottomEnds=0;
                for(int row=0;row<count;row++){
                    int top=rowCornerRadius(row,count,true), bottom=rowCornerRadius(row,count,false);
                    ok(top==(row==0?ROW_CORNER:0),"first visible row only gets top curves");
                    ok(bottom==(row==count-1?ROW_CORNER:0),"last visible row only gets bottom curves");
                    if(top>0)topEnds++;
                    if(bottom>0)bottomEnds++;

                }
                ok(topEnds==(count==0?0:1)&&bottomEnds==(count==0?0:1),"exactly one top/bottom cap");
                views++;
            }
        }
        System.out.println("MiningPayoutRowLayoutTest PASS: "+views+" viewport cases, outer-only caps and native render entrypoints");
    }
}
