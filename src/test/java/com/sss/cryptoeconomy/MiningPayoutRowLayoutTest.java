package com.sss.cryptoeconomy;

import static com.sss.cryptoeconomy.MiningPayoutLayout.*;
import com.sss.cryptoeconomy.client.EconomyScrollbar;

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
        int views=0;
        ok(ROW_CORNER==4&&ROW_CORNER<ROW_HEIGHT/2,"small exterior radius");
        ok(ROW_HEIGHT>=COIN_SIZE+4,"coin has two pixels of clearance on both edges");
        ok(ROW_STEP%LaptopLayoutGrid.UNIT==0&&ROW_STEP>ROW_HEIGHT,"consistent grid pitch and distinct row gutter");
        ok(WIDTH<=320-2*GAP&&HEIGHT<=240-GAP,"fits minimum normal GUI size");
        ok(HEADING_Y+TEXT_HEIGHT<ROW_TOP&&LIST_TOP<HEADING_Y,"heading clear of rows");
        ok(ROW_TOP+SCROLL_HEIGHT+GAP==LIST_BOTTOM&&LIST_BOTTOM+GAP<=FOOTER_Y,"list and footer never collide");
        ok(FOOTER_Y+18+PAD==HEIGHT,"bottom action and original window padding remain intact");
        for(int i=0;i<ROWS;i++){
            int y=rowY(i,0);
            ok(iconY(y)-y==y+ROW_HEIGHT-iconY(y)-COIN_SIZE,"all nine icons precisely centered");
            ok(textY(y)-y==y+ROW_HEIGHT-textY(y)-TEXT_HEIGHT,"all nine texts precisely centered");
            ok(rowIndex(iconY(y))==i&&rowIndex(iconY(y)+COIN_SIZE-1)==i,"icons stay inside the row hitbox");
        }
        ok(rowCornerRadius(0,0,true)==0&&rowCornerRadius(0,0,false)==0,"empty list");
        for(int entries=0;entries<=200;entries++){
            for(int offset=0;offset<=Math.max(0,entries-ROWS);offset++){
                int count=visibleRows(entries,offset);
                ok(count>=0&&count<=ROWS&&count==Math.min(entries-offset,ROWS),"matching visible viewport");
                int topEnds=0,bottomEnds=0;
                for(int row=0;row<count;row++){
                    int top=rowCornerRadius(row,count,true), bottom=rowCornerRadius(row,count,false);
                    ok(top==(row==0?ROW_CORNER:0),"first visible row only gets top curves");
                    ok(bottom==(row==count-1?ROW_CORNER:0),"last visible row only gets bottom curves");
                    if(top>0)topEnds++;
                    if(bottom>0)bottomEnds++;
                    int y=ROW_TOP+row*ROW_STEP;
                    ok(rowIndex(y)==row&&rowIndex(y+ROW_HEIGHT-1)==row,"same row hitbox");
                    ok(rowIndex(y+ROW_HEIGHT)==-1,"same row gutter");
                }
                ok(topEnds==(count==0?0:1)&&bottomEnds==(count==0?0:1),"exactly one top/bottom cap");
                views++;
            }
        }
        ok(historyRight(true)+GAP==SCROLL_X,"scrollbar lane unchanged");
        int scrollPixels=0;
        for(int shift=0;shift<ROW_STEP;shift++){
            int count=EconomyScrollbar.visibleRows(200,20,shift,ROW_STEP,SCROLL_HEIGHT);
            ok(count>=ROWS&&count<=ROWS+1,"fractional scroll renders all intersecting rows");
            for(int y=-1;y<=SCROLL_HEIGHT;y++){
                int hit=EconomyScrollbar.rowAt(y,shift,ROW_STEP,ROW_HEIGHT,SCROLL_HEIGHT);
                int drawn=-1;
                if(y>=0&&y<SCROLL_HEIGHT){
                    for(int i=0;i<count;i++){
                        int top=rowY(i,shift)-ROW_TOP;
                        if(y>=top&&y<top+ROW_HEIGHT){drawn=i;break;}
                    }
                }
                ok(hit==drawn,"history hitbox matches the shifted/clipped row geometry");
                scrollPixels++;
            }
        }
        System.out.println("MiningPayoutRowLayoutTest PASS: "+views+" viewport cases, "+scrollPixels
                +" scrolling pixels, centered coin/text, footer and safe GUI bounds");
    }
}
