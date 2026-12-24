package com.sss.cryptoexchange.client;

import java.util.List;
import com.sss.cryptoexchange.client.ExchangeSimpleLayout.Box;

public final class ExchangeSimpleLayoutTest {
    public static void main(String[] args) {
        for(int max=150;max<=420;max++){
            for(int choices=1;choices<=12;choices++){
                int rows=ExchangeSimpleLayout.pickerRows(choices,max);
                int h=Math.min(max,ExchangeSimpleLayout.TRANSFER_HEIGHT+ExchangeSimpleLayout.pickerExtra(rows));
                var transfer=ExchangeSimpleLayout.transfer(new Box(3,5,280,h),rows);
                check(transfer.available().height()==rows*16+2 && transfer.recipient().y()-transfer.available().bottom()==transfer.gap()
                        && transfer.gap()>0 && transfer.fees().height()>=16,"currency list and recipient keep a gap");
            }
        }
        for(int width=20;width<320;width++){
            var row=new Box(17,10,width,14);
            var cells=ExchangeSimpleLayout.columns(row,5,2);
            check(cells.get(0).x()==row.x()&&cells.get(4).right()==row.right(),"Futures portions fill the field");
            for(int i=1;i<5;i++)check(cells.get(i).x()-cells.get(i-1).right()==2,"equal percentage gutters");
        }
        int cases = 0;
        for (int w = 0; w <= 1110; w += 7) for (int h = 0; h <= 610; h += 5) {
            checkGeometry(new Box(13, 19, w, h));
            cases++;
        }
        for (int[] viewport : new int[][]{{256,170},{320,180},{427,240},{640,360},{854,480},{1100,600}}) {
            // Reserve the header and footer just like the embedding exchange screen.
            Box c = new Box(8, 31, viewport[0] - 16, viewport[1] - 65);
            checkGeometry(c);
            var wallet = ExchangeSimpleLayout.wallet(c);
            check(wallet.hero().height() >= 35 && wallet.hero().height() <= 56, "typical hero height");
            check(wallet.assets().height() >= wallet.rowHeight(), "one complete asset row fits");
            check(wallet.actions().get(0).height() >= 18, "buttons keep full height");
            check(wallet.actions().get(1).x() - wallet.actions().get(0).right() >= 4, "button gutters");
        }
        check(ExchangeSimpleLayout.tallWindowHeight(600,340)==425,"25 percent taller on a desktop");
        check(ExchangeSimpleLayout.tallWindowHeight(360,340)==348,"stays inside a compact viewport");
        for(int windowH:new int[]{350,380,425}){
            var desktop=ExchangeSimpleLayout.wallet(new Box(8,40,584,windowH-85));
            check((desktop.assets().height()-20)/desktop.rowHeight()>=8,"eight desktop assets at height "+windowH);
        }
        for(int h=8;h<=56;h++)for(int font=8;font<=14;font++){
            var frame=new Box(21,27,410,h);
            var zones=ExchangeSimpleLayout.walletText(frame,font);
            if(h>=8){
                inside(frame,zones.title()); inside(frame,zones.amount()); inside(frame,zones.hour());
                check(zones.title().bottom()<=zones.amount().y() && zones.amount().bottom()<=zones.hour().y(),
                        "wallet text rows do not overlap");
            }
        }
        for(int heroHeight:new int[]{15,16,17,41}){
            var hero=ExchangeSimpleLayout.walletText(new Box(0,0,180,heroHeight),9);
            check(hero.amount().height()>=10,"compact hero still renders one full-size balance line");
        }
        for(int mx:new int[]{0,12,120,308,320})for(int my:new int[]{0,8,90,186,200}){
            var win=new Box(8,6,304,188);
            var tip=ExchangeSimpleLayout.tooltip(win,320,200,mx,my,218,49);
            inside(win,tip);
        }
        for(int h=50;h<=190;h++){
            int rows=ExchangeSimpleLayout.compactActivity(h)?1:4;
            int gap=ExchangeSimpleLayout.sectionGap(h);
            int last=gap+(rows-1)*(18+gap)+18;
            check(last+7<=h,"activity buttons must not enter the bottom navigation");
        }
        for(int[] viewport:new int[][]{{256,170},{320,180},{427,240}}){
            int frame=ExchangeSimpleLayout.tallWindowHeight(viewport[1],Math.min(340,viewport[1]-12));
            int contentH=frame-38-(frame<200?39:45);
            var content=new Box(8,38,viewport[0]-28,contentH);
            var wallet=ExchangeSimpleLayout.wallet(content);
            int assetH=wallet.assets().height();
            check(assetH-ExchangeSimpleLayout.assetHeader(assetH)-ExchangeSimpleLayout.assetFooter(assetH)>=wallet.rowHeight(),
                    "compact wallet retains one complete interactive asset row");
            var nav=ExchangeSimpleLayout.navigation(content,content.bottom()+ExchangeSimpleLayout.navigationGap(frame<200),frame<200);
            check(nav.get(0).bottom()<=frame-17,"navigation clear of the footer");
        }
        for(int w=68;w<=600;w++)for(int h=28;h<=40;h++){
            var bar=new Box(21,27,w,h);
            var pin=ExchangeSimpleLayout.quotePin(bar,Math.min(105,w/3));
            inside(bar,pin);
            check(pin.y()-bar.y()==7&&bar.bottom()-pin.bottom()==7&&bar.right()-pin.right()==7,
                    "pin uses the same visible frame padding");
            var quote=ExchangeSimpleLayout.coinQuote(bar);
            inside(bar,quote.icon());inside(bar,quote.price());inside(bar,quote.change());inside(bar,quote.infoTarget());
            var hit=quote.infoTarget();
            check(hit.contains(quote.icon().x()+quote.icon().width()/2.0,quote.icon().y()+quote.icon().height()/2.0),
                    "coin icon is an info target");
            if(quote.price().width()>4)check(hit.contains(quote.price().x()+1,bar.y()+bar.height()/2.0),
                    "price text is an info target");
            check(!hit.contains(pin.x()+pin.width()/2.0,pin.y()+pin.height()/2.0)
                    &&!hit.contains(quote.change().x(),bar.y()+bar.height()/2.0)
                    &&!hit.contains(hit.x(),bar.bottom()),"pin, percent and outside keep their own behavior");
            if(w>=96){
                int oldX=bar.x()+7+Math.min(17,h-14)+7;
                int oldRoom=bar.right()-14-Math.min(105,w/3)-oldX;
                check(quote.price().x()==oldX&&quote.price().width()==oldRoom/2
                        &&quote.change().right()==oldX+oldRoom,"unchanged quote rendering coordinates");
            }
        }
        var hidden=ExchangeSimpleLayout.coinQuote(new Box(20,30,300,0)).infoTarget();
        check(!hidden.contains(20,30),"compact hidden quote has no clickable area");
        for(int width:new int[]{160,256,320,640}){
            var window=new Box(21,27,width,200);
            int badgeX=window.right()-90;
            var headerHit=ExchangeSimpleLayout.coinHeaderInfoTarget(window,badgeX,95);
            inside(window,headerHit);
            check(headerHit.contains(window.x()+18,window.y()+17),"compact header coin icon");
            check(headerHit.contains(window.x()+33,window.y()+17),"header coin name");
            check(!headerHit.contains(badgeX,window.y()+17)
                    &&!headerHit.contains(window.x()+18,window.y()+34),"balance and body are not coin targets");
        }
        for(int w=80;w<=540;w+=3)for(int h=45;h<=171;h++){
            var frame=new Box(8,38,w,h);
            var footer=ExchangeSimpleLayout.settingsFooter(frame);
            inside(frame,footer.mode()); inside(frame,footer.reset());
            var panel=ExchangeSimpleLayout.settingsPanel(frame);
            inside(frame,panel);
            var settings=ExchangeSimpleLayout.settingsSections(panel);
            inside(panel,settings.display()); inside(panel,settings.charts()); inside(panel,settings.refresh()); inside(panel,settings.market()); inside(panel,settings.compact());
            if(settings.display().height()>0){
                check(settings.compact().height()==0,"no duplicate settings control");
                check(settings.charts().height()==settings.display().height(),"equal card heights");
                check(settings.display().right()+ExchangeSimpleLayout.SETTINGS_GAP==settings.charts().x()
                        ||settings.display().bottom()+ExchangeSimpleLayout.SETTINGS_GAP==settings.charts().y(),"settings cards stay separate");
            }
            int p=ExchangeSimpleLayout.SETTINGS_GAP;
            check(panel.bottom()+p<=footer.mode().y(),"inner panel is separate from outer footer");
            check(footer.mode().right()+p<=footer.reset().x(),"footer actions do not collide");
            check(footer.mode().x()==panel.x()&&footer.reset().right()==panel.right(),"footer aligns with settings cards");
            check(frame.bottom()-footer.mode().bottom()==panel.y()-frame.y()&&footer.mode().y()==footer.reset().y(),
                    "footer and content use the same inset");
            check(footer.mode().height()==16&&footer.reset().height()==16,"footer actions keep their compact height");
            var advancedFooter=ExchangeSimpleLayout.settingsFooter(frame,false);
            check(advancedFooter.equals(footer),"advanced and simple footer share identical geometry");
            int inset=ExchangeSimpleLayout.settingsInset(frame);
            check(panel.x()-frame.x()==inset&&frame.right()-panel.right()==inset&&panel.y()-frame.y()==inset,"outer settings insets equal");
            if(settings.display().height()>0)checkSettingsControls(settings);
            check(footer.mode().width()==footer.reset().width(),"equal action widths");
            if(w>=360)check(footer.mode().width()==154,"same as advanced action width");
        }
        var recorded=ExchangeSimpleLayout.contentFrame(new Box(340,134,600,425),true);
        var recordedCards=ExchangeSimpleLayout.settingsSections(ExchangeSimpleLayout.settingsPanel(recorded));
        var recordedFooter=ExchangeSimpleLayout.settingsFooter(recorded);
        check(recordedCards.display().x()==356&&recordedCards.charts().right()==924&&recordedCards.display().width()==282&&recordedCards.charts().width()==282,"captured settings viewport uses equal responsive cards, no 540 cap");
        check(recordedFooter.mode().x()==356&&recordedFooter.reset().right()==924&&recordedFooter.mode().y()==recorded.bottom()-ExchangeSimpleLayout.SETTINGS_PAD-ExchangeSimpleLayout.SETTINGS_ACTION_HEIGHT,"captured footer aligned with both cards and outer bottom inset");
        for(int w=240;w<=1100;w+=7)for(int h=100;h<=620;h+=5){
            Box outer=new Box(21,40,w,h);
            var panel=ExchangeSimpleLayout.settingsPanel(outer);
            var cards=ExchangeSimpleLayout.settingsSections(panel,true);
            if(cards.display().height()==0)continue;
            checkSettingsControls(cards);
            for(Box card:java.util.List.of(cards.display(),cards.charts(),cards.refresh(),cards.market()))inside(panel,card);
            int gap=ExchangeSimpleLayout.SETTINGS_GAP,pad=ExchangeSimpleLayout.SETTINGS_PAD;
            check(cards.refresh().x()==panel.x()&&cards.refresh().right()==panel.right(),"refresh occupies full independent frame");
            if(cards.market().height()>0){
                check(cards.market().y()-cards.refresh().bottom()==gap&&cards.market().x()==panel.x()&&cards.market().right()==panel.right(),"market follows refresh without the removed empty Audio card");
                Box status=ExchangeSimpleLayout.settingsMarketStatus(cards);
                inside(cards.market(),status);
                check(status.x()-cards.market().x()==pad&&cards.market().right()-status.right()==pad&&cards.market().bottom()-status.bottom()==pad,"market status retains equal insets");
            }
        }
        var advancedRecorded=ExchangeSimpleLayout.settingsSections(ExchangeSimpleLayout.settingsPanel(recorded),true);
        check(advancedRecorded.market().height()>0,"standard advanced settings retain Market Data");
        check(ExchangeSimpleLayout.settingsControls(advancedRecorded).rates().stream().map(Box::y).distinct().count()==1,"nine rates in one row on ordinary viewport");
        for(int w:new int[]{196,256,320,460,600}){
            var box=new Box(20,7,w,400);
            int badge=box.right()-Math.min(w/3,151);
            var header=ExchangeSimpleLayout.centeredHeader(box,badge,20);
            check(Math.abs(header.x()*2+header.width()-(box.x()*2+box.width()))<=1,"section title centered");
            check(header.right()+6<=badge,"title does not cover balance");
        }
        check(ExchangeSimpleLayout.headerGap(180)==5&&ExchangeSimpleLayout.headerGap(425)==7,"one divider gap for all sections");
        for(int h=135;h<=660;h++)for(boolean simple:new boolean[]{false,true}){
            Box window=new Box(21,17,600,h);
            var frame=ExchangeSimpleLayout.contentFrame(window,simple);
            int headerEnd=window.y()+ExchangeSimpleLayout.HEADER_DIVIDER_Y+1;
            int footerLine=ExchangeSimpleLayout.footerDivider(window);
            int last=frame.bottom();
            if(simple)last=ExchangeSimpleLayout.navigation(frame,last+ExchangeSimpleLayout.navigationGap(h<200),h<200).get(0).bottom();
            check(frame.y()-headerEnd==footerLine-last,"equal top and bottom clear pixels");
            if(!simple){
                int quoteH=h<265?27:34, gap=ExchangeSimpleLayout.headerGap(h)-1;
                int lower=ExchangeSimpleLayout.tradingLowerHeight(101,frame.height(),quoteH,gap);
                check(quoteH+gap+36+5+lower<=frame.height(),"market and positions remain above divider");
            }
        }
        for(int w=110;w<550;w+=3)for(int h=45;h<=430;h+=3){
            var frame=new Box(21,27,w,h);
            var coin=ExchangeSimpleLayout.coin(frame,6);
            int p=ExchangeSimpleLayout.sectionGap(h);
            inside(frame,coin.quote()); inside(frame,coin.chart()); inside(coin.chart(),coin.plot());
            inside(frame,coin.info()); inside(frame,coin.pin());
            check(coin.actions().get(0).bottom()==frame.bottom(),"chart actions on shared baseline");
            columns(frame,coin.actions());
            check(coin.actions().get(1).x()-coin.actions().get(0).right()==p,"coin action gutters");
            var first=coin.ranges().get(0);
            if(first.height()>0){
                check(first.y()-coin.chart().bottom()==p,"chart/period gap");
                for(int i=1;i<coin.ranges().size();i++)
                    check(coin.ranges().get(i).x()-coin.ranges().get(i-1).right()==p,"chart period gaps");
                if(coin.info().height()>0){
                    check(coin.info().y()-first.bottom()==p,"period/info gap");
                    check(coin.actions().get(0).y()-coin.info().bottom()==p,"info/actions gap");
                }else check(coin.actions().get(0).y()-first.bottom()==p,"period/actions gap");
            }
        }
        for(int w=110;w<=420;w+=3)for(int h=112;h<=ExchangeSimpleLayout.TRANSFER_HEIGHT;h++){
            var bounds=new Box(21,27,w,h);
            var modal=ExchangeSimpleLayout.transfer(bounds);
            var blocks=List.of(modal.title(),modal.currency(),modal.available(),modal.recipient(),modal.amount(),
                    modal.fees(),modal.actions().get(0));
            int gap=modal.gap();
            check(modal.title().y()-bounds.y()==gap,"transfer header padding");
            for(int i=0;i<blocks.size();i++){
                Box block=blocks.get(i);
                inside(bounds,block);
                check(block.x()-bounds.x()==gap,"transfer rows align on the left");
                if(i<blocks.size()-1)check(bounds.right()-block.right()==gap,"transfer rows align on the right");
                if(i>0)check(block.y()-blocks.get(i-1).bottom()==gap,"transfer fields and fee panel share gaps");
            }
            var cancel=modal.actions().get(1);
            inside(bounds,cancel);
            check(cancel.x()-modal.actions().get(0).right()==gap
                    &&cancel.y()==modal.actions().get(0).y()
                    &&bounds.right()-cancel.right()==gap
                    &&bounds.bottom()-cancel.bottom()==gap,"transfer actions share the frame padding and baseline");
        }
        System.out.println("Simple layout: "+cases+" sizes, 6 scales, 8 asset rows, separately bounded title/balance/hour and tooltips.");
    }
    private static void checkSettingsControls(ExchangeSimpleLayout.SettingsSections cards) {
        var controls=ExchangeSimpleLayout.settingsControls(cards);
        Box left=cards.display(),right=cards.charts(),refresh=cards.refresh();
        int p=ExchangeSimpleLayout.SETTINGS_PAD,g=ExchangeSimpleLayout.SETTINGS_GAP;
        check(controls.displayToggles().size()==1,"only notification toggle, no audio control");
        var toggle=controls.displayToggles().get(0);var duration=controls.duration();
        inside(left,toggle);inside(left,duration);
        check(toggle.x()-left.x()==p&&left.right()-toggle.right()==p&&duration.y()-toggle.bottom()==g&&left.bottom()-duration.bottom()==p,"notification/duration aligned, no empty extra row");
        var chart=controls.chartToggles();
        for(var button:chart)inside(right,button);
        check(chart.size()==4&&chart.get(1).x()-chart.get(0).right()==g&&chart.get(3).x()-chart.get(2).right()==g,"same chart toggles and gutters");
        check(chart.get(2).y()-chart.get(0).bottom()==g&&right.bottom()-chart.get(3).bottom()==p,"equal chart row spacing");
        check(refresh.y()==Math.max(left.bottom(),right.bottom())+g,"separate refresh frame below charts and notifications");
        check(refresh.x()==Math.min(left.x(),right.x())&&refresh.right()==Math.max(left.right(),right.right()),"refresh frame aligned to outer cards");
        var title=controls.refreshLabel();inside(refresh,title);
        check(title.x()-refresh.x()==p&&refresh.right()-title.right()==p&&title.y()-refresh.y()==p,"refresh title same eight-pixel frame inset");
        check(controls.rates().size()==9,"all nine rates retained");
        check(controls.rates().get(0).y()-title.bottom()==g,"refresh title and rate gap");
        for(int i=0;i<controls.rates().size();i++){
            Box a=controls.rates().get(i);inside(refresh,a);
            check(a.height()==chart.get(0).height()&&a.height()==toggle.height(),"same button height");
            check(Math.abs(a.width()-controls.rates().get(0).width())<=1,"all rates equal width except unavoidable residual pixel");
            if(i==0||a.y()>controls.rates().get(i-1).y())check(a.x()-refresh.x()==p,"refresh leading inset");
            if(i==8||a.y()<controls.rates().get(i+1).y())check(refresh.right()-a.right()==p,"refresh trailing inset");
            if(i>0){Box b=controls.rates().get(i-1);if(a.y()==b.y())check(a.x()-b.right()==g,"same refresh button gutters");else check(a.y()-b.bottom()==g,"same refresh row gutters");}
        }
        check(refresh.bottom()-controls.rates().get(8).bottom()==p,"refresh bottom inset");
    }

    private static void checkGeometry(Box c) {
        Box panel = ExchangeSimpleLayout.settings(c);
        inside(c, panel);
        check(panel.x()-c.x()==ExchangeSimpleLayout.settingsInset(c)&&c.right()-panel.right()==ExchangeSimpleLayout.settingsInset(c),"settings aligned to actual exterior frame");
        var wallet = ExchangeSimpleLayout.wallet(c);
        inside(c, wallet.hero());
        inside(c, wallet.assets());
        check(wallet.hero().y()-c.y() == c.bottom()-wallet.assets().bottom(), "symmetric wallet margins");
        check(wallet.assets().x() == wallet.hero().x() && wallet.assets().width() == wallet.hero().width(), "aligned edges");
        columns(c, wallet.actions());
        for (Box button : wallet.actions()) {
            check(wallet.hero().bottom() <= button.y() && button.bottom() <= wallet.assets().y(), "no vertical overlap");
            check(button.y()-wallet.hero().bottom() == wallet.assets().y()-button.bottom(), "equal vertical gaps");
        }
        int top = c.bottom() + 4;
        List<Box> nav = ExchangeSimpleLayout.navigation(c, top);
        Box footer = new Box(c.x(), top, c.width(), 21);
        columns(footer, nav);
        int left = nav.get(0).x(), right = nav.get(2).right();
        check(right-left <= 360 && Math.abs((left-c.x())-(c.right()-right)) <= 1, "centered nav");
        check(nav.get(0).y() == top && nav.get(0).height() == 21, "footer row");
        if (c.width() >= 64) check(nav.get(1).x()-nav.get(0).right() >= 4, "navigation gutters");
    }
    private static void columns(Box outer, List<Box> boxes) {
        check(boxes.size() == 3, "three columns");
        Box a = boxes.get(0), b = boxes.get(1), c = boxes.get(2);
        for (Box box : boxes) {
            inside(outer, box);
            check(box.y() == a.y() && box.height() == a.height(), "one row");
        }
        int gap = b.x() - a.right();
        check(gap >= 0 && gap == c.x() - b.right(), "equal nonoverlapping gutters");
        check(a.width() == c.width() && Math.abs(a.width()-b.width()) <= 1, "equal widths");
    }
    private static void inside(Box outer, Box inner) {
        check(inner.width() >= 0 && inner.height() >= 0 && inner.x() >= outer.x()
                && inner.y() >= outer.y() && inner.right() <= outer.right()
                && inner.bottom() <= outer.bottom(), "child outside parent: " + inner + " in " + outer);
    }
    private static void check(boolean ok, String detail) { if (!ok) throw new AssertionError(detail); }
}