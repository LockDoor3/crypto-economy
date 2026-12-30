package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.ShopDialogGeometry.Rect;

/** Shared shop grid, responsive panel and one permanent scrollbar lane. */
final class TeamLayout {
    enum Tab{ FRIENDS, ONLINE, INVITES, SETTINGS }
    static Tab initialTab(boolean inTeam,boolean incoming){return incoming?Tab.INVITES:inTeam?Tab.FRIENDS:Tab.ONLINE;}
    static final int PAD=LaptopLayoutGrid.PAD,GAP=LaptopLayoutGrid.GAP,TAB=18,STEP=36,ROW=34,HEAD=20,NAME_Y=7,STATUS_Y=19;
    final Rect panel,tabs,list,track,body;
    final int footerY,visible,maximum;
    final boolean fits;
    TeamLayout(int width,int height,int reserved,int total){
        int w=Math.max(1,Math.min(440,width-16)),h=Math.max(1,Math.min(312,height-16));
        panel=new Rect((width-w)/2,(height-h)/2,w,h);
        int x=panel.x()+PAD, y=panel.y()+30, inner=Math.max(0,w-2*PAD);
        tabs=new Rect(x,y,inner,TAB);
        int top=y+TAB+GAP+reserved;
        footerY=panel.y()+h-PAD-TAB;
        int listHeight=Math.max(0,footerY-PAD-top);
        list=new Rect(x,top,inner,listHeight);
        int px=x+GAP,py=top+GAP,available=Math.max(0,listHeight-2*GAP);
        visible=Math.max(0,(available+2)/STEP);
        int viewport=visible==0?0:visible*STEP-2;
        maximum=Math.max(0,total-Math.max(1,visible));
        int lane=LaptopShopTileGrid.SCROLLBAR_WIDTH;
        int trackX=list.right()-GAP-lane;
        body=new Rect(px,py,Math.max(0,trackX-GAP-px),viewport);
        track=new Rect(trackX,py,lane,viewport);
        fits=w>=190&&h>=124&&visible>0&&body.w()>=132;
    }
    int titleCenter(){return panel.x()+panel.w()/2;}
    int titleRoom(int closeX,int closeGap){int center=titleCenter();return 2*Math.max(0,Math.min(center-panel.x()-PAD,closeX-closeGap-center));}
    Rect tab(int i,int count){int span=tabs.w()+GAP;int x=tabs.x()+span*i/count;return new Rect(x,tabs.y(),span*(i+1)/count-span*i/count-GAP,TAB);}
    Rect row(int local,int displacement){return new Rect(body.x(),body.y()+local*STEP-displacement,body.w(),ROW);}
    int shown(int first,int displacement,int total){return Math.max(0,Math.min(visible+(displacement>2?1:0),total-first));}
    static Rect action(Rect row,int i,int count){int w=Math.min(70,Math.max(42,(row.w()-90-(count+1)*GAP)/Math.max(1,count)));return new Rect(row.right()-GAP-(count-i)*(w+GAP)+GAP,row.y()+(row.h()-TAB)/2,w,TAB);}
    static Rect head(Rect row){return new Rect(row.x()+GAP,row.y()+(row.h()-HEAD)/2,HEAD,HEAD);}
    static Rect identityText(Rect row,int actions){int left=head(row).right()+GAP,right=actions==0?row.right()-GAP:action(row,0,actions).x()-GAP;return new Rect(left,row.y()+NAME_Y,Math.max(0,right-left),STATUS_Y-NAME_Y+9);}
    Rect leaveButton(){return new Rect(panel.right()-PAD-92,footerY,92,TAB);}
    record Creation(Rect researchFrame,Rect balanceFrame,Rect researchToggle,Rect balanceToggle,Rect confirm,Rect cancel,boolean fits){}
    Creation creation(){
        int x=list.x()+GAP,w=list.w()-2*GAP,y=list.y()+GAP+12,rowH=26,toggleW=62;
        Rect research=new Rect(x,y,w,rowH),balance=new Rect(x,y+rowH+GAP,w,rowH);
        Rect rt=new Rect(research.right()-PAD-toggleW,research.y()+(rowH-TAB)/2,toggleW,TAB);
        Rect bt=new Rect(balance.right()-PAD-toggleW,balance.y()+(rowH-TAB)/2,toggleW,TAB);
        int bw=(list.w()-GAP)/2;
        Rect confirm=new Rect(list.x(),footerY,bw,TAB),cancel=new Rect(confirm.right()+GAP,footerY,list.w()-bw-GAP,TAB);
        return new Creation(research,balance,rt,bt,confirm,cancel,balance.y()+balance.h()<=list.y()+list.h()-GAP&&w>=132);
    }
    record Settings(Rect anonymousFrame,Rect researchFrame,Rect balanceFrame,Rect walletFrame,Rect anonymousToggle,Rect researchToggle,Rect balanceToggle,
                    Rect teamLine,Rect personalLine,Rect amount,Rect deposit,Rect withdraw,Rect viewport,Rect track,int maximum,boolean compact,boolean fits){
        Rect displayed(Rect box,int scroll){return new Rect(box.x(),box.y()-scroll,box.w(),box.h());}
        Rect thumb(double offset){int h=maximum==0?track.h():Math.max(7,(int)Math.round(track.h()*viewport.h()/(double)(viewport.h()+maximum)));h=Math.min(track.h(),h);
            int y=track.y()+(int)Math.round((track.h()-h)*offset/Math.max(1,maximum));return new Rect(track.x()+1,y,Math.max(0,track.w()-2),h);}
    }
    Settings settings(){return settings(true);}
    Settings settings(boolean teamMember){
        int x=panel.x()+PAD,w=panel.w()-2*PAD,y=tabs.y()+tabs.h()+GAP;
        int available=Math.max(0,footerY-PAD-y);
        boolean compact=available<140;
        int rowH=compact?22:26,inside=compact?GAP:PAD,walletH=2*inside+2*9+2*GAP+TAB;
        int content=teamMember?3*rowH+3*GAP+walletH:rowH;
        int max=Math.max(0,content-available),lane=LaptopShopTileGrid.SCROLLBAR_WIDTH;
        Rect track=new Rect(x+w-lane,y,lane,available);int fw=w-(max>0?lane+GAP:0);
        Rect viewport=new Rect(x,y,fw,available);
        Rect anon=new Rect(x,y,fw,rowH),research=new Rect(x,y+rowH+GAP,fw,rowH),balance=new Rect(x,y+2*(rowH+GAP),fw,rowH),wallet=new Rect(x,y+3*(rowH+GAP),fw,walletH);
        int toggleW=62;
        Rect at=new Rect(anon.right()-inside-toggleW,anon.y()+(rowH-TAB)/2,toggleW,TAB);
        Rect rt=new Rect(research.right()-inside-toggleW,research.y()+(rowH-TAB)/2,toggleW,TAB);
        Rect bt=new Rect(balance.right()-inside-toggleW,balance.y()+(rowH-TAB)/2,toggleW,TAB);
        int innerLeft=wallet.x()+inside,innerRight=wallet.right()-inside,span=innerRight-innerLeft;
        Rect team=new Rect(innerLeft,wallet.y()+inside,span,9),personal=new Rect(innerLeft,team.y()+team.h()+GAP,span,9);
        int by=personal.y()+personal.h()+GAP,bw=Math.min(70,(span-2*GAP)/3);
        Rect withdraw=new Rect(innerRight-bw,by,bw,TAB),deposit=new Rect(withdraw.x()-GAP-bw,by,bw,TAB);
        Rect amount=new Rect(innerLeft,by,Math.max(1,deposit.x()-GAP-innerLeft),TAB);
        boolean fit=available>=rowH&&fw>=132&&amount.w()>0;
        return new Settings(anon,research,balance,wallet,at,rt,bt,team,personal,amount,deposit,withdraw,viewport,track,max,compact,fit);
    }
    Rect thumb(int total,double position){int h=Math.max(0,Math.min(track.h(),Math.max(7,(int)Math.round(track.h()*visible/(double)Math.max(1,total)))));int off=(int)Math.round((track.h()-h)*position/Math.max(1,maximum));return new Rect(track.x()+1,track.y()+off,Math.max(0,track.w()-2),h);}
}
