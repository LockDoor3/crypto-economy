package com.sss.cryptoeconomy;

public final class ShopStudyPriceLayoutTest {
    public static void main(String[] args){
        if(ShopStudyPriceLayout.depression(null)!=0f)
            throw new AssertionError("an unpainted fresh control has no depression");
        for(int width=102;width<=354;width++){
            for(int measured=24;measured<=300;measured++){
                int chip=ShopStudyPriceLayout.paddedWidth(measured,7,width-12);
                int left=ShopStudyPriceLayout.center(0,width,chip);
                if(left<6||Math.abs(left-(width-left-chip))>1||chip>width-12)
                    throw new AssertionError("price does not fit centered between equal side margins");
            }
        }
        for(int faceHeight=39;faceHeight<=49;faceHeight++){
            int gap=ShopStudyPriceLayout.rowGap(faceHeight,9,18);
            int size=2*9+2*gap+18;
            int y=ShopStudyPriceLayout.center(0,faceHeight,size);
            if(gap<0||y<1||Math.abs(y-(faceHeight-y-size))>1)
                throw new AssertionError("the available-study title, price and status must fit evenly");
        }
        for(int room=18;room<=38;room++){
            int top=ShopStudyPriceLayout.center(50,50+room,18);
            if(top<50||top+18>50+room||Math.abs(top-50-(50+room-top-18))>1)
                throw new AssertionError("locked-study price must not touch the notice or cancel button");
        }
        for(int face=44;face<=49;face++)for(int rows=0;rows<=2;rows++){
            int top=ShopStudyPriceLayout.textTop(face,9,rows),gap=ShopStudyPriceLayout.textGap(face,9,rows);
            int bottom=face-top-(2+rows)*9-(rows==0?1:2)*gap;
            if(top<1||Math.abs(top-bottom)>1)throw new AssertionError("method label centered on button face");
        }
        for(int width=102;width<=294;width++)for(int count:new int[]{2,5}){
            int span=width-24,last=0,min=Integer.MAX_VALUE,max=0;
            for(int i=0;i<count;i++){
                int x=ShopStudyPriceLayout.cellStart(span,4,count,i);
                int right=ShopStudyPriceLayout.cellStart(span,4,count,i+1)-4;
                if((i==0&&x!=0)||(i!=0&&x-last!=4)||right<=x)throw new AssertionError("column gap");
                min=Math.min(min,right-x);max=Math.max(max,right-x);last=right;
            }
            if(last!=span||max-min>1)throw new AssertionError("shared inner edges");
        }
        for(int height=90;height<=153;height++)for(int warning:new int[]{0,9}){
            var rows=ShopStudyPriceLayout.purchaseRows(height,18);
            int presetEnd=rows.presetY()+rows.presetH(), y=rows.totalY(warning);
            int before=y-presetEnd,after=rows.actionY()-y-rows.totalH()-(warning==0?0:1+warning);
            int headerEnd=height>=137?24:height<113?14:18;
            if(rows.sliderY()<=headerEnd||rows.sliderY()+rows.sliderH()>=rows.presetY()
                    ||before<1||after<1||Math.abs(before-after)>1||rows.actionY()+rows.actionH()>=height)
                throw new AssertionError("purchase rows overlap or asymmetric; height="+height);
        }
        for(int bottom=180;bottom<=900;bottom++){
            int request=8+3+ShopInventoryFrame.BOTTOM-LaptopMenu.INVENTORY_HEIGHT;
            int frameEnd=ShopInventoryFrame.inventoryTop(bottom,request)+ShopInventoryFrame.BOTTOM;
            if(bottom-8-frameEnd!=3)throw new AssertionError("catalogue pane bottom gap");
        }
        System.out.println("Shop layout: aligned columns, compact/full totals, study rows and inventory inset passed.");
        System.out.println("Study price: balance-sized frame, centered text/rows and no overlap.");
    }
}
