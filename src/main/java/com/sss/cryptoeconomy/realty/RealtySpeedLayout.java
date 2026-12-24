package com.sss.cryptoeconomy.realty;

/** One hit/render layout for the pre-start and live speed picker. Wide cards share an exterior grid;
 * on small screens every choice remains visible in two/three columns or the compact legacy row form. */
record RealtySpeedLayout(int x,int y,int width,int height,int columns,int optionHeight,boolean compact) {
    static final int PADDING=8,GAP=4,BACK_HEIGHT=18,HEADER=PADDING+9+GAP,MAX_CARD_HEIGHT=124;
    record Card(int x,int y,int width,int height) {int right(){return x+width;}int bottom(){return y+height;}}
    static RealtySpeedLayout of(int screenWidth,int screenHeight){
        int maxW=Math.max(1,screenWidth-16),maxH=Math.max(1,screenHeight-16);
        int width=Math.min(620,maxW),columns=0;
        int room=maxH-HEADER-PADDING-BACK_HEIGHT-GAP;
        for(int candidate:new int[]{5,3,2}){
            int rows=(5+candidate-1)/candidate;
            if(width-2*PADDING-(candidate-1)*GAP>=candidate*68&&
                    (room-(rows-1)*GAP)/rows>=70){columns=candidate;break;}
        }
        if(columns==0){
            width=Math.min(320,maxW);
            int fixed=HEADER+4*2+GAP+BACK_HEIGHT+PADDING;
            int row=Math.max(1,Math.min(22,(maxH-fixed)/5));
            int height=fixed+5*row;
            return new RealtySpeedLayout((screenWidth-width)/2,(screenHeight-height)/2,width,height,1,row,true);
        }
        int rows=(5+columns-1)/columns;
        int row=Math.min(MAX_CARD_HEIGHT,(room-(rows-1)*GAP)/rows);
        int height=HEADER+rows*row+(rows-1)*GAP+GAP+BACK_HEIGHT+PADDING;
        return new RealtySpeedLayout((screenWidth-width)/2,(screenHeight-height)/2,width,height,columns,row,false);
    }
    static int labelTop(int height,int rows,int stride,int ink){return Math.max(0,(height-(rows-1)*stride-ink)/2);}
    int innerX(){return x+PADDING;}
    int innerWidth(){return Math.max(0,width-2*PADDING);}
    Card option(int i){
        if(compact)return new Card(innerX(),y+HEADER+i*(optionHeight+2),innerWidth(),optionHeight);
        int row=i/columns,col=i%columns,count=Math.min(columns,5-row*columns);
        int gap=GAP,w=(innerWidth()-(columns-1)*gap)/columns;
        // Same width for all five; center the last partially occupied row and distribute the
        // at-most-four leftover pixels outside the row symmetrically.
        int span=count*w+(count-1)*gap;
        return new Card(innerX()+(innerWidth()-span)/2+col*(w+gap),y+HEADER+row*(optionHeight+gap),w,optionHeight);
    }
    int backY(){return y+height-PADDING-BACK_HEIGHT;}
    /** Bounds inside the painted button face, excluding the existing theme shadow/press offset. */
    static Card preview(Card card,int depth){
        int face=card.height()-Math.max(0,depth);
        if(card.height()<70){
            int w=Math.max(0,Math.min(30,card.width()/5)),h=Math.max(0,face-4);
            return new Card(card.x()+3,card.y()+2,w,h);
        }
        return new Card(card.x()+5,card.y()+15,Math.max(0,card.width()-10),Math.max(0,face-40));
    }
}
