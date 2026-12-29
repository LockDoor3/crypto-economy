package com.sss.cryptoeconomy;

/** Shared coordinates for painting and hit-testing both shop dialogs. */
final class ShopDialogGeometry {
    private final int presetCount;
    private final int sliderHeight;

    ShopDialogGeometry(int presetCount,int sliderHeight){
        this.presetCount=presetCount;
        this.sliderHeight=sliderHeight;
    }

    record Rect(int x,int y,int w,int h){
        boolean has(double mx,double my){return mx>=x&&mx<x+w&&my>=y&&my<y+h;}
        int right(){return x+w;}
    }

    Rect detailBox(int width,int height,int headerY,int inventoryFrameTop,boolean study){
        int dw=Math.min(294,Math.max(102,width-12));
        int safeTop=headerY+12,safeBottom=inventoryFrameTop-3;
        int available=safeBottom-safeTop;
        if(study){
            int studyWidth=Math.min(354,Math.max(102,width-12));
            int h=Math.min(230,Math.max(1,height-12));
            int y=(height-h)/2;
            return new Rect((width-studyWidth)/2,y,studyWidth,h);
        }
        int dh=Math.min(153,Math.max(90,available));
        return new Rect((width-dw)/2,safeTop+Math.max(0,(available-dh)/2),dw,dh);
    }
    static final int DETAIL_INSET=12;
    private static final int DETAIL_COLUMN_GAP=4;
    ShopStudyPriceLayout.PurchaseRows purchaseRows(Rect p){
        return ShopStudyPriceLayout.purchaseRows(p.h(), sliderHeight);
    }
    Rect sliderBox(Rect p){
        var rows=purchaseRows(p);
        return new Rect(p.x()+DETAIL_INSET,p.y()+rows.sliderY(),p.w()-2*DETAIL_INSET,rows.sliderH());
    }
    private Rect detailCell(Rect p,int count,int index,int y,int h){
        int span=p.w()-2*DETAIL_INSET;
        int left=ShopStudyPriceLayout.cellStart(span,DETAIL_COLUMN_GAP,count,index);
        int right=ShopStudyPriceLayout.cellStart(span,DETAIL_COLUMN_GAP,count,index+1)-DETAIL_COLUMN_GAP;
        return new Rect(p.x()+DETAIL_INSET+left,p.y()+y,right-left,h);
    }
    Rect presetBox(Rect p,int i){
        var rows=purchaseRows(p);
        return detailCell(p,presetCount,i,rows.presetY(),rows.presetH());
    }
    Rect cancelBox(Rect p){
        var rows=purchaseRows(p);
        return detailCell(p,2,0,rows.actionY(),rows.actionH());
    }
    boolean compactStudy(Rect p){return p.h()<164;}
    int studyItemIconSize(Rect p){
        boolean compact=compactStudy(p);
        int start=compact?17:21, labelRoom=18, method=compact?47:49, price=compact?22:24;
        int contentRoom=studyCancelBox(p).y()-p.y()-start-labelRoom-4-method-4-price;
        int min=compact?11:16;
        int preferred=Math.round(p.h()/3f);
        return Math.max(min,Math.min(preferred,Math.min(p.w()-36,contentRoom)));
    }
    Rect studyItemBox(Rect p){
        int w=Math.min(p.w()-24,206);
        return new Rect(p.x()+(p.w()-w)/2,p.y()+(compactStudy(p)?17:21),w,studyItemIconSize(p)+18);
    }
    Rect studyMethodBox(Rect p,boolean withStack){
        Rect item=studyItemBox(p);
        int width=(p.w()-29)/2;
        return new Rect(withStack?p.right()-12-width:p.x()+12,item.y()+item.h()+4,width,compactStudy(p)?47:49);
    }
    Rect studyPriceBox(Rect p){
        Rect method=studyMethodBox(p,false);
        int y=method.y()+method.h()+4;
        return new Rect(p.x()+12,y,p.w()-24,compactStudy(p)?22:24);
    }
    Rect videoCardPaymentBox(Rect p){
        Rect base=studyMethodBox(p,false);
        return new Rect(base.x(),base.y(),p.w()-24,base.h());
    }
    Rect studyCancelBox(Rect p){
        boolean compact=p.h()<113;
        return new Rect(p.x()+12,p.y()+p.h()-(compact?16:24),p.w()-24,compact?13:16);
    }
    Rect buyBox(Rect p){
        var rows=purchaseRows(p);
        return detailCell(p,2,1,rows.actionY(),rows.actionH());
    }
}
