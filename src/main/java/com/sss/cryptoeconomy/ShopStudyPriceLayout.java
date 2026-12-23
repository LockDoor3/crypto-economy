package com.sss.cryptoeconomy;

final class ShopStudyPriceLayout {
    private ShopStudyPriceLayout(){}
    static int center(int start,int end,int extent){return start+(end-start-extent)/2;}
    // A newly opened modal may render its layout before any button has been painted.
    static float depression(com.sss.cryptoeconomy.client.EconomyStyle.Motion motion){
        return motion==null?0f:motion.depression();
    }
    // All columns stay on one pair of edges, including when their widths don't divide evenly.
    static int cellStart(int span,int gap,int count,int index){
        return index*gap+index*(span-gap*(count-1))/count;
    }
    static int textGap(int face,int line,int statusRows){
        int interRowGaps=statusRows==0?1:2;
        return Math.max(0,Math.min(2,(face-(2+statusRows)*line-2)/interRowGaps));
    }
    static int textTop(int face,int line,int statusRows){
        int height=(2+statusRows)*line+(statusRows==0?1:2)*textGap(face,line,statusRows);
        return center(0,face,height);
    }
    record PurchaseRows(int sliderY,int sliderH,int presetY,int presetH,int totalH,int actionY,int actionH){
        int totalY(int warningHeight){
            return center(presetY+presetH,actionY,totalH+(warningHeight>0?1+warningHeight:0));
        }
    }
    static PurchaseRows purchaseRows(int height,int sliderH){
        boolean compact=height<113;
        int headerEnd=height>=137?24:compact?14:18;
        int button=compact?13:16,total=compact?11:14,actionY=height-(compact?3:8)-button;
        int free=actionY-headerEnd-sliderH-button-total;
        // Reserve room for a one-line warning even in the 90-unit compact modal.
        // Toggling a warning does not move a single interactive control.
        int gap=Math.max(0,Math.min(free/4,(free-12)/2));
        int sliderY=headerEnd+gap,presetY=sliderY+sliderH+gap;
        return new PurchaseRows(sliderY,sliderH,presetY,button,total,actionY,button);
    }
    static int paddedWidth(int measured,int padding,int maximum){return Math.min(maximum,measured+padding*2);}
    static int rowGap(int height,int line,int chip){
        return Math.min(3,Math.floorDiv(height-line*2-chip-2,2));
    }
}
