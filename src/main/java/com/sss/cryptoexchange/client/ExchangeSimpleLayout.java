package com.sss.cryptoexchange.client;

import com.sss.cryptoeconomy.LaptopLayoutGrid;

import java.util.List;

/** Logical GUI pixels. Content excludes the window header and bottom navigation. */
final class ExchangeSimpleLayout {
    private static final int PANEL_MAX = 540, NAV_MAX = 360;
    private ExchangeSimpleLayout() {}

    record Box(int x, int y, int width, int height) {
        Box {
            width = Math.max(0, width);
            height = Math.max(0, height);
        }
        int right() { return x + width; }
        int bottom() { return y + height; }
        boolean contains(double mx,double my) {
            return mx>=x&&mx<right()&&my>=y&&my<bottom();
        }
    }

    record Wallet(Box hero, List<Box> actions, Box assets, int rowHeight) {}
    record WalletText(Box title, Box amount, Box hour) {}
    record SettingsFooter(Box mode,Box reset) {}
    record SettingsSections(Box display,Box charts,Box compact) {}
    record SettingsControls(List<Box> displayToggles,Box duration,List<Box> chartToggles,
                            Box refreshLabel,List<Box> rates) {}
    record Coin(Box quote,Box chart,Box plot,Box info,List<Box> ranges,Box pin,List<Box> actions) {}
    record CoinQuote(Box icon,Box price,Box change,Box infoTarget) {}
    record TradeForm(Box form,Box notice,Box title,Box price,Box available,Box quantity,
                     List<Box> portions,Box total,List<Box> actions,int gap) {}
    record SpotForm(Box balance,List<Box> sides,Box kind,Box price,Box available,Box quantity,
                    List<Box> portions,Box total,Box warning,Box preview,Box submit,int gap) {}
    record Transfer(Box title,Box currency,Box available,Box recipient,Box amount,Box fees,List<Box> actions,int gap) {}

    static final int TRANSFER_HEIGHT=185;

    static int pickerRows(int items, int maxDialogHeight) {
        return Math.max(1,Math.min(Math.min(5,items),1+Math.max(0,maxDialogHeight-TRANSFER_HEIGHT-9)/16));
    }
    static int pickerExtra(int rows) { return rows<=0 ? 0 : rows*16+2-9; }

    static Transfer transfer(Box modal) { return transfer(modal,0); }
    static Transfer transfer(Box modal,int pickerRows) {
        int extra=pickerExtra(pickerRows);
        boolean regular=modal.height()-extra>=161;
        int titleH=9,currencyH=regular?18:16,availableH=9+extra,recipientH=regular?17:14,
                amountH=regular?19:16,actionH=regular?18:16,feeTarget=regular?39:30;
        int withoutFees=titleH+currencyH+availableH+recipientH+amountH+actionH;
        int p=Math.min(FRAME_PAD,Math.max(0,(modal.height()-withoutFees-feeTarget)/8));
        int x=modal.x()+p,y=modal.y()+p,w=modal.width()-2*p;
        var title=new Box(x,y,w,titleH);
        var currency=new Box(x,title.bottom()+p,w,currencyH);
        var available=new Box(x,currency.bottom()+p,w,availableH);
        var recipient=new Box(x,available.bottom()+p,w,recipientH);
        var amount=new Box(x,recipient.bottom()+p,w,amountH);
        int actionY=modal.bottom()-p-actionH;
        var fees=new Box(x,amount.bottom()+p,w,actionY-p-(amount.bottom()+p));
        return new Transfer(title,currency,available,recipient,amount,fees,columns(new Box(x,actionY,w,actionH),2,p),p);
    }

    static TradeForm tradeForm(Box space){
        int width=Math.min(245,space.width());
        int reserve=Math.max(0,Math.min(16,space.height()-49));
        int limit=Math.max(0,Math.min(146,space.height()-reserve));
        boolean full=limit>=103, title=limit>=84, percent=limit>=70;
        int p=limit>=125?LaptopLayoutGrid.PAD:limit>=84?LaptopLayoutGrid.GAP:limit>=55?3:2,
                gap=limit>=125?LaptopLayoutGrid.GAP:limit>=55?LaptopLayoutGrid.GAP/2:1;
        if(limit<49||width<40){
            int h=Math.min(limit,29),x=space.x()+(space.width()-width)/2,y=space.y()+(space.height()-h-reserve)/2;
            Box frame=new Box(x,y,width,h),empty=new Box(x,y,0,0);
            Box back=new Box(x+p,y+p,width-2*p,Math.max(0,h-2*p));
            return new TradeForm(frame,new Box(x,frame.bottom()+Math.min(4,reserve),width,Math.max(0,reserve-4)),empty,empty,empty,empty,List.of(),empty,
                    h>=18&&width>=40?List.of(back):List.of(),gap);
        }
        int rows=4+(percent?1:0)+(full?1:0)+(title?1:0);
        int fields=rows-(title?1:0);
        int row=Math.min(16,(limit-2*p-(rows-1)*gap-(title?9:0)-2)/fields);
        int h=2*p+(rows-1)*gap+(title?9:0)+fields*row+2;
        int x=space.x()+(space.width()-width)/2,y=space.y()+(space.height()-h-reserve)/2;
        Box frame=new Box(x,y,width,h),notice=new Box(x,y+h+Math.min(4,reserve),width,Math.max(0,reserve-4));
        int left=x+p,w=width-2*p,at=y+p;
        Box empty=new Box(left,at,0,0);
        Box titleBox=title?new Box(left,at,w,9):empty;
        if(title)at+=9+gap;
        Box price=full?new Box(left,at,w,row):empty;
        if(full)at+=row+gap;
        Box available=new Box(left,at,w,row);at+=row+gap;
        Box quantity=new Box(left,at,w,row);at+=row+gap;
        List<Box> portions=percent?columns(new Box(left,at,w,row),5,gap):List.of();
        if(percent)at+=row+gap;
        Box total=new Box(left,at,w,row);at+=row+gap;
        return new TradeForm(frame,notice,titleBox,price,available,quantity,portions,total,
                columns(new Box(left,at,w,row+2),2,gap),gap);
    }

    /** The spot sidebar uses the same horizontal and vertical gutters for every input and button. */
    static SpotForm spotForm(Box frame){
        int h=frame.height(),p=h>=160?LaptopLayoutGrid.PAD:h>=104?LaptopLayoutGrid.GAP:3,
                gap=h>=160?LaptopLayoutGrid.GAP:h>=104?LaptopLayoutGrid.GAP/2:1;
        int x=frame.x()+p,y=frame.y()+p,w=frame.width()-2*p;
        Box empty=new Box(x,y,0,0);
        if(h<84||w<40)return new SpotForm(empty,List.of(),empty,empty,empty,empty,List.of(),empty,empty,empty,empty,gap);
        boolean balance=h>=145,percent=h>=104;
        int fields=5+(percent?1:0),rows=fields+2+(balance?1:0);
        int actions=h>=230?34:h>=185?25:h>=140?20:12;
        int budget=h-2*p-(rows-1)*gap-(balance?9:0);
        actions=Math.min(actions,Math.max(11,(budget-fields*10)/2));
        int row=Math.min(h>=215?18:h>=185?14:12,Math.max(1,(budget-2*actions)/fields));
        Box heading=balance?new Box(x,y,w,9):empty;
        if(balance)y+=9+gap;
        var sides=columns(new Box(x,y,w,actions),2,gap);y+=actions+gap;
        Box kind=new Box(x,y,w,row);y+=row+gap;
        Box price=new Box(x,y,w,row);y+=row+gap;
        Box available=new Box(x,y,w,row);y+=row+gap;
        Box quantity=new Box(x,y,w,row);y+=row+gap;
        List<Box> portions=percent?columns(new Box(x,y,w,row),5,gap):List.of();
        if(percent)y+=row+gap;
        Box total=new Box(x,y,w,row);y+=row+gap;
        Box submit=new Box(x,frame.bottom()-p-actions,w,actions);
        int remaining=submit.y()-gap-y;
        Box warning=remaining>=9?new Box(x,y,w,9):empty;
        if(warning.height()>0)y+=warning.height()+gap;
        int previewHeight=submit.y()-gap-y;
        Box preview=previewHeight>=20?new Box(x,submit.y()-gap-Math.min(30,previewHeight),w,Math.min(30,previewHeight)):empty;
        return new SpotForm(heading,sides,kind,price,available,quantity,portions,total,warning,preview,submit,gap);
    }

    static final int FRAME_PAD=LaptopLayoutGrid.PAD, COMPACT_PAD=LaptopLayoutGrid.GAP;
    private static final int CONTROL_HEIGHT=18, SETTINGS_TITLE_HEIGHT=9, REFRESH_CHOICES=9;

    static int sectionGap(int height){return height<116?COMPACT_PAD:FRAME_PAD;}
    static final int SETTINGS_ACTION_WIDTH=154, SETTINGS_ACTION_HEIGHT=16;

    static final int HEADER_DIVIDER_Y=33, FOOTER_DIVIDER_INSET=16;
    static int navigationGap(boolean compact){return compact?COMPACT_PAD:FRAME_PAD-1;}
    static int headerGap(int windowHeight){return windowHeight<265?5:7;}
    static int footerDivider(Box window){return window.bottom()-FOOTER_DIVIDER_INSET;}

    // Preserve the history reference gap, excluding the divider's own pixel.
    static Box contentFrame(Box window,boolean simple){
        int gap=headerGap(window.height())-1;
        int top=window.y()+HEADER_DIVIDER_Y+1+gap;
        int bottom=footerDivider(window)-gap;
        if(simple){
            boolean compact=window.height()<200;
            bottom-=navigationHeight(compact)+navigationGap(compact);
        }
        return new Box(window.x()+8,top,window.width()-16,bottom-top);
    }

    private static int navigationHeight(boolean compact){return compact?16:21;}

    static int tradingLowerHeight(int requested,int height,int quoteHeight,int quoteGap){
        return Math.max(0,Math.min(requested,height-quoteHeight-quoteGap-36-5));
    }

    static Box centeredHeader(Box window,int badgeX,int baseline) {
        int center=window.x()+window.width()/2;
        int half=Math.max(0,Math.min(center-window.x()-FRAME_PAD,badgeX-center-6));
        return new Box(center-half,baseline,half*2,9);
    }

    static final int SETTINGS_PAD=LaptopLayoutGrid.PAD, SETTINGS_GAP=LaptopLayoutGrid.GAP;

    static int settingsInset(Box content){
        return Math.max(0,Math.min(SETTINGS_PAD,Math.min(content.width()/6,content.height()/12)));
    }

    static SettingsFooter settingsFooter(Box content) { return settingsFooter(content,true); }

    static SettingsFooter settingsFooter(Box content, boolean simple) {
        // Both views share the same actual exterior frame, including the footer.
        var span=settings(content);
        int p=settingsInset(content);
        int w=Math.max(0,Math.min(SETTINGS_ACTION_WIDTH,(span.width()-SETTINGS_GAP)/2));
        int h=Math.min(SETTINGS_ACTION_HEIGHT,Math.max(0,span.height()));
        int y=content.bottom()-p-h;
        return new SettingsFooter(new Box(span.x(),y,w,h),new Box(span.right()-w,y,w,h));
    }

    static Box settingsPanel(Box content) {
        var inside=settings(content);
        int limit=settingsFooter(content).mode().y()-SETTINGS_GAP;
        return new Box(inside.x(),inside.y(),inside.width(),Math.max(0,Math.min(inside.bottom(),limit)-inside.y()));
    }

    static boolean compactActivity(int contentHeight){return contentHeight<148;}

    private static int refreshColumns(int cardWidth){
        int width=cardWidth-2*SETTINGS_PAD;
        return width>=200?9:width>=113?5:3;
    }

    private static int settingsCardHeight(int width){
        int columns=refreshColumns(width);
        int refreshRows=(REFRESH_CHOICES+columns-1)/columns;
        return 2*SETTINGS_PAD+CONTROL_HEIGHT*(2+refreshRows)+2*SETTINGS_TITLE_HEIGHT+SETTINGS_GAP*(3+refreshRows);
    }

    static SettingsSections settingsSections(Box frame) {
        int g=SETTINGS_GAP;
        Box empty=new Box(frame.x(),frame.y(),0,0);
        int left=(frame.width()-g)/2, right=frame.width()-g-left;
        int sideHeight=settingsCardHeight(right);
        if(left>=115&&frame.height()>=sideHeight){
            return new SettingsSections(new Box(frame.x(),frame.y(),left,sideHeight),
                    new Box(frame.right()-right,frame.y(),right,sideHeight),empty);
        }
        int height=settingsCardHeight(frame.width());
        if(frame.width()>=115&&frame.height()>=2*height+g)
            return new SettingsSections(new Box(frame.x(),frame.y(),frame.width(),height),
                    new Box(frame.x(),frame.y()+height+g,frame.width(),height),empty);
        return new SettingsSections(empty,empty,new Box(frame.x(),frame.y(),frame.width(),Math.min(30,frame.height())));
    }

    static SettingsControls settingsControls(SettingsSections sections) {
        int p=SETTINGS_PAD,g=SETTINGS_GAP,h=CONTROL_HEIGHT;
        Box left=sections.display(),right=sections.charts();
        int leftX=left.x()+p,leftW=left.width()-2*p;
        int rightX=right.x()+p,rightW=right.width()-2*p;
        int firstY=left.y()+p+SETTINGS_TITLE_HEIGHT+g;
        int chartY=right.y()+p+SETTINGS_TITLE_HEIGHT+g;
        var toggles=List.of(new Box(leftX,firstY,leftW,h),new Box(leftX,firstY+h+g,leftW,h));
        Box duration=new Box(leftX,left.bottom()-p-h-SETTINGS_TITLE_HEIGHT-g,leftW,h+SETTINGS_TITLE_HEIGHT+g);
        var chartButtons=new java.util.ArrayList<Box>(4);
        for(int i=0;i<2;i++)
            chartButtons.addAll(columns(new Box(rightX,chartY+i*(h+g),rightW,h),2,g));
        int cols=refreshColumns(right.width()), rows=(REFRESH_CHOICES+cols-1)/cols;
        int rateY=right.bottom()-p-rows*h-(rows-1)*g;
        var title=new Box(rightX,rateY-g-SETTINGS_TITLE_HEIGHT,rightW,SETTINGS_TITLE_HEIGHT);
        var rates=new java.util.ArrayList<Box>(REFRESH_CHOICES);
        for(int row=0;row<rows;row++){
            var slots=columns(new Box(rightX,rateY+row*(h+g),rightW,h),cols,g);
            rates.addAll(slots.subList(0,Math.min(cols,REFRESH_CHOICES-row*cols)));
        }
        return new SettingsControls(toggles,duration,List.copyOf(chartButtons),title,List.copyOf(rates));
    }

    // Advanced settings use the very same outer span; the longer left column has seven rows in
    // three cards (3+2+2). Reserve its internal spacing and footer before choosing row height.
    static int advancedSettingsRow(Box content){
        int available=settingsPanel(content).height()-6*SETTINGS_PAD-6*SETTINGS_GAP;
        return Math.max(0,Math.min(20,available/7));
    }
    static boolean advancedSettingsCompact(Box content){return content.width()<252||advancedSettingsRow(content)<11;}
    static Box advancedSettingsGroup(Box content,int column,int precedingRows,int precedingGroups,int rows){
        Box panel=settingsPanel(content);
        int width=(panel.width()-SETTINGS_GAP)/2;
        int x=column==0?panel.x():panel.x()+width+SETTINGS_GAP;
        int w=column==0?width:panel.right()-x;
        int row=advancedSettingsRow(content);
        int y=panel.y()+precedingRows*(row+SETTINGS_GAP)+precedingGroups*2*SETTINGS_PAD;
        int h=2*SETTINGS_PAD+rows*row+(rows-1)*SETTINGS_GAP;
        return new Box(x,y,Math.max(0,w),h);
    }
    static Box advancedSettingsCell(Box group,int row,int column,int columns,int height){
        Box line=new Box(group.x()+SETTINGS_PAD,group.y()+SETTINGS_PAD+row*(height+SETTINGS_GAP),
                group.width()-2*SETTINGS_PAD,height);
        return columns(line,columns,SETTINGS_GAP).get(column);
    }

    /** Use the same coin icon and price bounds for painting and for opening the existing info dialog. */
    private static final int QUOTE_PAD=LaptopLayoutGrid.PAD-1; // Preserve the existing quote frame and its info hitboxes, including the border pixel.
    static CoinQuote coinQuote(Box bar) {
        Box empty=new Box(bar.x(),bar.y(),0,0);
        if(bar.height()<=14||bar.width()<=2*QUOTE_PAD)return new CoinQuote(empty,empty,empty,empty);
        int p=QUOTE_PAD;
        Box pin=quotePin(bar,Math.min(105,bar.width()/3));
        int left=bar.x()+p,right=Math.max(left,pin.x()-p);
        int iconSize=Math.max(0,Math.min(Math.min(17,bar.height()-2*p),right-left));
        Box icon=new Box(left,bar.y()+(bar.height()-iconSize)/2,iconSize,iconSize);
        int priceX=Math.min(right,icon.right()+7),room=right-priceX;
        Box price=new Box(priceX,bar.y(),room/2,bar.height());
        Box change=new Box(price.right(),bar.y(),room-room/2,bar.height());
        Box infoTarget=new Box(left,bar.y()+p,
                Math.max(icon.right(),price.width()>4?price.right():icon.right())-left,bar.height()-2*p);
        return new CoinQuote(icon,price,change,infoTarget);
    }

    /** Header identity is also reachable when a compact chart has no quote bar. */
    static Box coinHeaderInfoTarget(Box window,int badgeX,int titleWidth) {
        int left=window.x()+9,iconRight=left+18,titleX=window.x()+32;
        int available=Math.max(0,badgeX-titleX-5);
        int titleRight=titleX+Math.min(Math.max(0,titleWidth),available);
        int right=Math.min(Math.max(iconRight,available>0?titleRight:iconRight),badgeX-5);
        return new Box(left,window.y()+8,Math.max(0,right-left),18);
    }

    static Box quotePin(Box bar,int maxWidth){
        int w=Math.max(0,Math.min(maxWidth,bar.width()-2*QUOTE_PAD));
        int h=Math.max(0,bar.height()-2*QUOTE_PAD);
        return new Box(bar.right()-QUOTE_PAD-w,bar.y()+QUOTE_PAD,w,h);
    }

    static int tallWindowHeight(int viewportHeight,int standard){
        return Math.max(1,Math.min(viewportHeight-12,Math.round(standard*1.25f)));
    }

    static WalletText walletText(Box hero,int lineHeight){
        int x=hero.x()+Math.min(8,hero.width()/2), width=Math.max(0,hero.width()-16);
        int verticalPad=hero.height()<18?Math.min(2,hero.height()/2):4;
        int y=hero.y()+verticalPad, end=Math.max(y,hero.bottom()-verticalPad), room=end-y;
        int line=Math.max(1,lineHeight);
        boolean hour=room>=3*line+4, title=room>=2*line+2;
        Box header=new Box(x,y,width,title?line:0);
        Box footer=new Box(x,hour?end-line:end,width,hour?line:0);
        int amountY=title?header.bottom()+2:y;
        int amountLimit=hour?footer.y()-2:end;
        return new WalletText(header,new Box(x,amountY,width,amountLimit-amountY),footer);
    }

    static Box tooltip(Box window,int screenWidth,int screenHeight,int mouseX,int mouseY,int requestedW,int requestedH){
        int left=Math.max(0,window.x()+4), top=Math.max(0,window.y()+4);
        int right=Math.max(left,Math.min(screenWidth,window.right()-4));
        int bottom=Math.max(top,Math.min(screenHeight,window.bottom()-4));
        int w=Math.min(requestedW,right-left),h=Math.min(requestedH,bottom-top);
        int x=mouseX+10+w<=right?mouseX+10:mouseX-10-w;
        int y=mouseY-5-h>=top?mouseY-5-h:mouseY+10;
        return new Box(Math.max(left,Math.min(right-w,x)),Math.max(top,Math.min(bottom-h,y)),w,h);
    }

    static Wallet wallet(Box content) {
        Box span = centered(content,PANEL_MAX);
        int inset=Math.min(sectionGap(span.height()),span.height()/16);
        Box panel = new Box(span.x(),span.y()+inset,span.width(),span.height()-2*inset);
        int height = panel.height();
        int gap = Math.min(LaptopLayoutGrid.GAP,height/15);
        int usable = height - 2 * gap;
        int buttonHeight = Math.min(usable / 3, height < 145 ? 18 : 22);
        // Keep the list usable in short windows instead of forcing the hero to its normal minimum.
        int heroHeight = Math.min(Math.max(height>=94?41:35, Math.min(height>=294?56:42, height / 4)),
                Math.max(0, usable - buttonHeight - 24));
        Box hero = new Box(panel.x(), panel.y(), panel.width(), heroHeight);
        Box buttons = new Box(panel.x(), hero.bottom() + gap, panel.width(), buttonHeight);
        int listY = buttons.bottom() + gap;
        Box assets = new Box(panel.x(), listY, panel.width(), panel.bottom() - listY);
        return new Wallet(hero, threeColumns(buttons,LaptopLayoutGrid.GAP), assets, Math.max(19,Math.min(26,(assets.height()-20)/8)));
    }

    /** footerTop is the absolute top of the navigation row (not the bottom of content). */
    static List<Box> navigation(Box content, int footerTop) {
        return navigation(content,footerTop,false);
    }

    static List<Box> navigation(Box content,int footerTop,boolean compact) {
        Box span=centered(content,NAV_MAX);
        return threeColumns(new Box(span.x(),footerTop,span.width(),navigationHeight(compact)),navigationGap(compact));
    }

    static int assetHeader(int height){return height<36?2:13;}
    static int assetFooter(int height){return height<36?2:FRAME_PAD;}

    static Box settings(Box content) {
        int pad=settingsInset(content);
        return new Box(content.x()+pad,content.y()+pad,content.width()-2*pad,content.height()-2*pad);
    }

    private static Box centered(Box content, int maxWidth) {
        int pad = Math.min(sectionGap(content.height()),content.width()/6);
        int width = Math.min(maxWidth, content.width() - 2 * pad);
        return new Box(content.x() + (content.width() - width) / 2, content.y(), width, content.height());
    }

    static Coin coin(Box frame,int ranges){
        int p=sectionGap(frame.height());
        boolean compact=frame.height()<132;
        int actionH=Math.min(19,frame.height());
        Box action=new Box(frame.x(),frame.bottom()-actionH,frame.width(),actionH);
        List<Box> actions=threeColumns(action,p);
        int remaining=action.y()-frame.y();
        int bottom=action.y();
        int infoH=frame.height()<90?0:compact?12:18;
        if(infoH>0)bottom-=p+infoH;
        Box info=new Box(frame.x(),bottom,frame.width(),infoH);
        int periodH=remaining>=42?(compact?14:16):0;
        if(periodH>0)bottom-=p+periodH;
        Box periods=new Box(frame.x(),bottom,frame.width(),periodH);
        var controls=columns(periods,ranges+(compact?1:0),p);
        int quoteH=compact?0:31;
        Box quote=new Box(frame.x(),frame.y(),frame.width(),quoteH);
        int chartTop=quoteH==0?frame.y():quote.bottom()+p;
        int chartBottom=periodH+infoH==0?action.y()-p:bottom-p;
        Box chart=new Box(frame.x(),chartTop,frame.width(),chartBottom-chartTop);
        int xpad=Math.min(p,chart.width()/2),ypad=Math.min(p,chart.height()/2);
        Box plot=new Box(chart.x()+xpad,chart.y()+ypad,chart.width()-2*xpad,chart.height()-2*ypad);
        Box pin=compact?controls.get(ranges):quotePin(quote,Math.min(105,quote.width()/3));
        return new Coin(quote,chart,plot,info,List.copyOf(controls.subList(0,ranges)),pin,actions);
    }

    static List<Box> columns(Box row,int count,int desiredGap){
        int gap=Math.min(desiredGap,row.width()/Math.max(1,2*(count-1)));
        int usable=row.width()-(count-1)*gap;
        var slots=new java.util.ArrayList<Box>(count);
        for(int i=0;i<count;i++){
            int left=usable*i/count;
            slots.add(new Box(row.x()+left+i*gap,row.y(),usable*(i+1)/count-left,row.height()));
        }
        return slots;
    }

    private static List<Box> threeColumns(Box row,int desiredGap) {
        int gap = Math.min(desiredGap,row.width() / 6);
        int usable = row.width() - 2 * gap;
        int width = usable / 3;
        // Put single odd pixels in the middle or equally on the outsides, keeping the group centered.
        int outer = width + (usable % 3 == 2 ? 1 : 0);
        int inner = usable - 2 * outer;
        return List.of(new Box(row.x(), row.y(), outer, row.height()),
                new Box(row.x() + outer + gap, row.y(), inner, row.height()),
                new Box(row.right() - outer, row.y(), outer, row.height()));
    }
}