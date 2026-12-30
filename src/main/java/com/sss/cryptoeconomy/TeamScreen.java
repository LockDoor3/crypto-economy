package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.ShopDialogGeometry.Rect;
import com.sss.cryptoeconomy.TeamWire.Action;
import com.sss.cryptoeconomy.TeamLayout.Tab;
import com.sss.cryptoeconomy.TeamWire.Snapshot;
import com.sss.cryptoeconomy.client.*;
import com.sss.cryptoexchange.client.ShopHistoryWalletStyle;
import com.mojang.blaze3d.platform.InputConstants;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;

/** A laptop-owned screen. Every membership change is a revision-checked server request. */
final class TeamScreen extends Screen implements OwnedPanelWidgets.Owner {
    private static final String PREFIX="gui.crypto_economy.teams.";
    private static final String[] FRIEND_GLYPH={"...###...","..#####..","..#####..","...###...","....#....","..#####..",".#######.","#########","#########"};
    private final LaptopScreen parent;
    private final LaptopMenu menu;
    private final OwnedPanelWidgets owned=new OwnedPanelWidgets();
    private final MenuNavigationPress closeNav=new MenuNavigationPress(()->sessionOpen()&&minecraft.gui.screen()==this,()->GuiInput.held(0));
    private final SmoothScrollPosition position=new SmoothScrollPosition(),settingsPosition=new SmoothScrollPosition();
    private final java.util.Map<AbstractWidget,Rect> settingsControls=new java.util.LinkedHashMap<>();
    private final List<Row> rows=new ArrayList<>();
    private final List<RowButton> rowButtons=new ArrayList<>();
    // Stable identifiers retain the precise existing press state across tab/state rebuilds.
    private final java.util.Map<String,EconomyStyle.Motion> switchMotion=new java.util.HashMap<>();
    private Snapshot snapshot;
    private TeamLayout layout;
    private TeamLayout.Settings settingsLayout;
    private int settingsOffset;
    private Tab tab=Tab.FRIENDS;
    private Button close,deposit,withdraw,consentYes,researchToggle,balanceToggle,anonymousToggle;
    private long snapshotReceivedNanos;
    private int researchTooltipSeconds=-1,balanceTooltipSeconds=-1;
    private EconomyEditBox amount;
    private int offset,ticks,lastRequest=-100,lastAction=-100;
    private boolean dragging,confirmLeave,initialTabChosen;
    private Command pendingConsent;
    private long consentRevision;
    private Component consentContext;
    private boolean consentPresented, configuringInvite, initialBalance;
    private double grab;
    private String amountText="";
    private record Command(Action action,UUID subject,UUID invite,boolean value,Component label){}
    private record Row(UUID id,String name,Component detail,List<Command> commands,boolean balanceVisible){}
    TeamScreen(LaptopScreen parent,LaptopMenu menu){super(t("title"));this.parent=parent;this.menu=menu;}
    static Component t(String key,Object... values){return Component.translatable(PREFIX+key,values);}
    static void glyph(GuiGraphicsExtractor g,int x,int y,int size,int color){
        for(int j=0;j<FRIEND_GLYPH.length;j++)for(int i=0;i<9;i++)if(FRIEND_GLYPH[j].charAt(i)=='#')
            g.fill(x+i*size/9,y+j*size/9,x+(i+1)*size/9,y+(j+1)*size/9,color);
    }
    @Override public OwnedPanelWidgets ownedPanelWidgets(){return owned;}
    @Override public boolean isPauseScreen(){return false;}
    private boolean multiplayerScope(){return minecraft!=null&&minecraft.isMultiplayerServer();}
    private boolean sessionOpen(){return minecraft!=null&&minecraft.player!=null&&minecraft.player.containerMenu==menu;}
    private boolean owner(){return snapshot!=null&&snapshot.team()!=null&&snapshot.owner().equals(snapshot.team().owner());}
    private void receiveSnapshot(Snapshot fresh){if(snapshot!=fresh){snapshot=fresh;snapshotReceivedNanos=System.nanoTime();}}
    private int cooldownSeconds(Action action){
        if(snapshot==null)return 0;
        long initial=action==Action.SHARE_RESEARCH?snapshot.researchCooldownMillis():snapshot.balanceCooldownMillis();
        long elapsed=Math.max(0,(System.nanoTime()-snapshotReceivedNanos)/1_000_000L);
        return (int)((Math.max(0,Math.min(60000L,initial)-elapsed)+999L)/1000L);
    }
    private boolean inTeam(){return snapshot!=null&&snapshot.team()!=null;}
    private boolean treasury(){return inTeam()&&snapshot.treasuryCents()!=null&&snapshot.personalCents()!=null;}
    private boolean canTransfer(boolean out){return treasury()&&(snapshot.team().sharedBalance()||(out&&owner()));}
    @Override public void removed(){closeNav.cancel();TeamBalanceWire.clear();super.removed();}
    @Override public void onClose(){closeNav.cancel();TeamBalanceWire.clear();if(pendingConsent!=null&&sessionOpen()&&multiplayerScope()){clearConsent();rebuildWidgets();return;}if(minecraft!=null)minecraft.gui.setScreen(sessionOpen()?parent:null);}
    private void closeNow(){closeNav.closeNow("close",this::onClose);}
    private void request(){if(sessionOpen()&&multiplayerScope()){lastRequest=ticks;TeamWire.request(menu);}}
    private void send(Command cmd){
        if(snapshot==null||!sessionOpen()||!multiplayerScope()||ticks-lastAction<5)return;
        lastAction=ticks;confirmLeave=false;
        if(cmd.action()==Action.CREATE_INVITE)TeamWire.action(menu,cmd.action(),cmd.subject(),cmd.invite(),snapshot.revision(),cmd.value(),initialBalance);
        else TeamWire.action(menu,cmd.action(),cmd.subject(),cmd.invite(),snapshot.revision(),cmd.value());
    }
    private void transfer(boolean out){
        BigInteger cents=parsedAmount();
        if(!sessionOpen()||!multiplayerScope()||!canTransfer(out)||cents==null||cents.compareTo(out?snapshot.treasuryCents():snapshot.personalCents())>0||ticks-lastAction<5)return;
        lastAction=ticks;
        TeamWire.transfer(menu,UUID.randomUUID(),cents,out,snapshot.revision());
        amountText="";if(amount!=null)amount.setValue("");
    }
    private BigInteger parsedAmount(){
        BigDecimal value=NumericInput.parse(amountText,false);
        if(value==null||value.signum()<=0)return null;
        try{return value.movePointRight(2).toBigIntegerExact();}catch(ArithmeticException ignored){return null;}
    }
    private Command cmd(Action type,UUID subject,UUID invite,boolean value,String label){return new Command(type,subject,invite,value,t(label));}
    private boolean settingsFits(){return settingsLayout!=null&&settingsLayout.fits();}
    private void populate(){
        rows.clear();if(snapshot==null)return;
        switch(tab){
            case FRIENDS -> {for(var m:snapshot.members()){
                boolean self=m.id().equals(snapshot.owner()),founder=inTeam()&&m.id().equals(snapshot.team().owner());
                Component info=founder?t("founder"):self?t("you"):t(m.online()?"online":"offline");
                rows.add(new Row(m.id(),m.name(),info,owner()&&!self?List.of(cmd(Action.KICK,m.id(),null,false,"kick")):List.of(),m.online()&&m.balanceVisible()&&!self));
            }}
            case ONLINE -> {for(var m:snapshot.players())if(!m.id().equals(snapshot.owner())){
                rows.add(new Row(m.id(),m.name(),t(switch(m.inviteStatus()){case AVAILABLE->"online";case IN_TEAM->"in_team";case FOUNDER_ONLY->"founder_only";case TEAM_FULL->"team_full";case UNAVAILABLE->"unavailable";}),m.eligible()?List.of(cmd(Action.INVITE,m.id(),null,false,"invite")):List.of(),m.online()&&m.balanceVisible()));
            }}
            case SETTINGS -> {}
            case INVITES -> {
                for(var i:snapshot.incoming())rows.add(new Row(i.inviter(),i.inviterName(),inviteInfo(i,true),List.of(cmd(Action.ACCEPT,null,i.id(),false,"accept"),cmd(Action.DECLINE,null,i.id(),false,"decline")),false));
                for(var i:snapshot.outgoing())rows.add(new Row(i.target(),i.targetName(),inviteInfo(i,false),List.of(cmd(Action.CANCEL,null,i.id(),false,"cancel")),false));
            }
        }
    }
    private Component inviteInfo(TeamWire.InviteView i,boolean incoming){
        return t(incoming?"incoming":"outgoing").copy().append(" | ").append(t("research_short")).append(": ").append(t(i.sharedResearch()?"on":"off"))
                .append(" / ").append(t("balance_short")).append(": ").append(t(i.sharedBalance()?"on":"off"));
    }
    private void changeTab(Tab next){initialTabChosen=true;if(tab==next)return;TeamBalanceWire.clear();clearConsent();tab=next;offset=0;position.snap(0);settingsOffset=0;settingsPosition.snap(0);dragging=false;confirmLeave=false;rebuildWidgets();}
    private Button widget(Rect b,Component label,boolean selected,Button.OnPress action){return addRenderableWidget(EconomyStyle.widget(b.x(),b.y(),b.w(),b.h(),label,selected,action));}
    private Button switchWidget(String id,Rect b,Component label,boolean selected,Button.OnPress action){
        return addRenderableWidget(EconomyStyle.widget(b.x(),b.y(),b.w(),b.h(),label,selected,action,
                switchMotion.computeIfAbsent(id,k->new EconomyStyle.Motion())));
    }
    private int[] settingsClip(){Rect v=settingsLayout.viewport();return new int[]{v.x(),v.y(),v.right(),v.y()+v.h()};}
    private Button settingsWidget(String id,Rect b,Component label,boolean selected,Button.OnPress action){
        Button button=addRenderableWidget(EconomyStyle.viewportWidget(b.x(),b.y(),b.w(),b.h(),label,selected,action,
                switchMotion.computeIfAbsent(id,k->new EconomyStyle.Motion()),this::settingsClip));settingsControls.put(button,b);return button;
    }
    private Button toggle(Rect b,String key,boolean flag,Action action){
        Button btn=settingsWidget("setting."+action.name(),b,t(flag?"on":"off"),flag,v->{
            Command c=cmd(action,null,null,!flag,key);
            if(action!=Action.ANONYMOUS_BALANCE&&cooldownSeconds(action)>0)return;
            if(action==Action.SHARE_BALANCE&&!flag)askConsent(c,null);else send(c);
        });
        btn.active=action==Action.ANONYMOUS_BALANCE||owner();return btn;
    }
    @Override protected void init(){
        owned.begin(children());
        try{
            closeNav.cancel();dragging=false;deposit=null;withdraw=null;amount=null;consentYes=null;consentPresented=false;researchToggle=null;balanceToggle=null;anonymousToggle=null;settingsControls.clear();researchTooltipSeconds=balanceTooltipSeconds=-1;
            receiveSnapshot(TeamWire.snapshot(menu));
            if(pendingConsent!=null&&(snapshot==null||snapshot.revision()!=consentRevision||
                    pendingConsent.action()==Action.SHARE_BALANCE&&(!owner()||snapshot.team().sharedBalance())))clearConsent();
            if(snapshot!=null&&!initialTabChosen){initialTabChosen=true;tab=TeamLayout.initialTab(inTeam(),!snapshot.incoming().isEmpty());}
            populate();layout=new TeamLayout(width,height,0,rows.size());settingsLayout=layout.settings(inTeam());settingsOffset=Math.clamp(settingsOffset,0,settingsLayout.maximum());settingsPosition.update(settingsOffset,settingsLayout.maximum(),System.nanoTime());
            var p=layout.panel;rowButtons.clear();
            close=addRenderableWidget(new Button(p.right()-EconomyStyle.HEADER_RIGHT-EconomyStyle.HEADER_CLOSE_WIDTH,
                    p.y()+EconomyStyle.HEADER_TOP,EconomyStyle.HEADER_CLOSE_WIDTH,EconomyStyle.HEADER_HEIGHT,t("close"),b->{},n->n.get()){
                private final EconomyStyle.Motion motion=new EconomyStyle.Motion();
                @Override public void onPress(InputWithModifiers input){
                    if(input instanceof MouseButtonEvent mouse){if(GuiInput.legacyButton(mouse.button())==0&&closeNav.requestClose("close",TeamScreen.this::onClose))motion.press();}
                    else if(input instanceof KeyEvent key&&key.isSelection())closeNow();
                }
                @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float partial){motion.update(active&&isHoveredOrFocused());EconomyStyle.headerClose(g,getX(),getY(),getWidth(),getHeight(),true,motion.hover(),closeNav.closeDepression("close",motion.depression()));}
            });
            close.setTooltip(Tooltip.create(t("close")));
            if(!layout.fits){if(lastRequest<0)request();return;}
            for(var item:Tab.values()){
                Component caption=t(item.name().toLowerCase(java.util.Locale.ROOT));
                switchWidget("tab."+item.name(),layout.tab(item.ordinal(),4),caption,tab==item,b->changeTab(item)).setTooltip(Tooltip.create(caption));
            }
            if(pendingConsent!=null){if(configuringInvite)createWidgets();else consentWidgets();return;}
            if(tab==Tab.SETTINGS){if(settingsFits()&&snapshot!=null)settingsWidgets();if(lastRequest<0)request();return;}
            if(tab==Tab.FRIENDS&&inTeam())leaveWidget();
            // Virtualize the native buttons: at most two per visible row plus partial edge.
            for(int i=0;i<=layout.visible;i++)for(int j=0;j<2;j++)rowButtons.add(addRenderableWidget(new RowButton(i,j)));
            offset=Math.clamp(offset,0,layout.maximum);position.update(offset,layout.maximum,System.nanoTime());placeRows();
            if(lastRequest<0)request();
        }finally{var p=layout.panel;owned.finish(children(),new OwnedPanelWidgets.Bounds(p.x(),p.y(),p.w(),p.h()));}
    }
    private void clearConsent(){pendingConsent=null;consentContext=null;consentPresented=false;configuringInvite=false;}
    private void askConsent(Command command,Component context){
        if(snapshot==null||!sessionOpen()||!multiplayerScope()||ticks-lastAction<5)return;
        pendingConsent=command;consentRevision=snapshot.revision();consentContext=context;rebuildWidgets();
    }
    private void configureInvite(Command command,String nickname){
        if(inTeam()||snapshot==null||!sessionOpen()||!multiplayerScope()||ticks-lastAction<5)return;
        initialBalance=false;configuringInvite=true;
        pendingConsent=cmd(Action.CREATE_INVITE,command.subject(),null,true,"invite");
        consentRevision=snapshot.revision();consentContext=t("invite").copy().append(": ").append(Component.literal(nickname));
        rebuildWidgets();
    }
    private boolean creationValid(){return pendingConsent!=null&&pendingConsent.action()==Action.CREATE_INVITE&&snapshot!=null&&
            !inTeam()&&snapshot.revision()==consentRevision&&sessionOpen()&&multiplayerScope();}
    private void createWidgets(){
        var boxes=layout.creation();
        if(boxes.fits()){
            switchWidget("creation.research",boxes.researchToggle(),t(pendingConsent.value()?"on":"off"),pendingConsent.value(),b->{
                if(!creationValid())return;
                pendingConsent=cmd(Action.CREATE_INVITE,pendingConsent.subject(),null,!pendingConsent.value(),"invite");rebuildWidgets();
            }).setTooltip(Tooltip.create(t("research_help")));
            switchWidget("creation.balance",boxes.balanceToggle(),t(initialBalance?"on":"off"),initialBalance,b->{
                if(!creationValid())return;initialBalance=!initialBalance;rebuildWidgets();
            }).setTooltip(Tooltip.create(t(initialBalance?"create_balance_help":"create_balance_off_help")));
        }
        consentYes=widget(boxes.confirm(),t("confirm"),false,b->{
            if(!creationValid()||!consentPresented)return;
            Command command=pendingConsent;clearConsent();send(command);rebuildWidgets();
        });
        consentYes.active=false;consentYes.setTooltip(Tooltip.create(t(initialBalance?"create_balance_help":"create_balance_off_help")));
        widget(boxes.cancel(),t("cancel"),false,b->{clearConsent();rebuildWidgets();});
    }
    private void renderCreation(GuiGraphicsExtractor g,EconomyStyle.Palette theme){
        var boxes=layout.creation();var list=layout.list;
        consentPresented=boxes.fits()&&creationValid();consentYes.active=consentPresented;
        if(!boxes.fits()){text(g,t("reduce_scale"),list.x()+TeamLayout.GAP,list.y()+TeamLayout.GAP,list.w()-2*TeamLayout.GAP,theme.muted());return;}
        text(g,consentContext,list.x()+TeamLayout.GAP,list.y()+TeamLayout.GAP,list.w()-2*TeamLayout.GAP,theme.text());
        Rect research=boxes.researchFrame(),balance=boxes.balanceFrame();
        EconomyStyle.panel(g,research.x(),research.y(),research.w(),research.h(),theme.panel(),theme.border());
        EconomyStyle.panel(g,balance.x(),balance.y(),balance.w(),balance.h(),theme.panel(),theme.border());
        int rx=research.x()+TeamLayout.PAD,bx=balance.x()+TeamLayout.PAD;
        text(g,t("research"),rx,research.y()+(research.h()-font.lineHeight)/2,boxes.researchToggle().x()-TeamLayout.GAP-rx,theme.text());
        text(g,t("balance"),bx,balance.y()+(balance.h()-font.lineHeight)/2,boxes.balanceToggle().x()-TeamLayout.GAP-bx,theme.text());
    }
    private void consentWidgets(){
        var list=layout.list;int w=(list.w()-3*TeamLayout.GAP)/2,y=list.y()+list.h()-TeamLayout.GAP-18;
        consentYes=widget(new Rect(list.x()+TeamLayout.GAP,y,w,18),t("confirm"),false,b->{
            Command command=pendingConsent;
            if(!consentPresented||command==null||snapshot==null||snapshot.revision()!=consentRevision||command.action()==Action.SHARE_BALANCE&&cooldownSeconds(Action.SHARE_BALANCE)>0)return;
            clearConsent();send(command);rebuildWidgets();
        });
        consentYes.active=false;consentYes.setTooltip(Tooltip.create(t("balance_help")));
        widget(new Rect(list.x()+2*TeamLayout.GAP+w,y,w,18),t("cancel"),false,b->{clearConsent();rebuildWidgets();});
    }
    private void renderConsent(GuiGraphicsExtractor g,EconomyStyle.Palette theme){
        var list=layout.list;
        int x=list.x()+TeamLayout.GAP,y=list.y()+TeamLayout.GAP,room=list.w()-2*TeamLayout.GAP;
        if(layout.panel.h()<164){consentPresented=false;consentYes.active=false;text(g,t("reduce_scale"),x,y,room,theme.muted());return;}
        Component message=(consentContext==null?t("balance"):consentContext).copy().append("\n").append(t(pendingConsent.action()==Action.SHARE_BALANCE?"balance_help":"balance_note"));
        int available=Math.max(1,list.h()-18-3*TeamLayout.GAP);float scale=1f;
        var lines=font.split(message,room);
        while(lines.size()*font.lineHeight*scale>available&&scale>.72f){scale-=.05f;lines=font.split(message,Math.max(1,(int)(room/scale)));}
        // If a translated disclosure still cannot fit, refuse the action rather than hiding the warning.
        if(lines.size()*font.lineHeight*scale>available){consentPresented=false;consentYes.active=false;
            text(g,t("reduce_scale"),x,y,room,theme.muted());return;}
        g.pose().pushMatrix();g.pose().translate((float)x,(float)y);g.pose().scale(scale,scale);
        try{int lineY=0;for(var line:lines){UiEditBridge.drawString(g,font,line,0,lineY,theme.text(),!theme.light());lineY+=font.lineHeight;}}
        finally{g.pose().popMatrix();}
        consentPresented=true;consentYes.active=pendingConsent.action()!=Action.SHARE_BALANCE||cooldownSeconds(Action.SHARE_BALANCE)==0;
    }
    private void settingsWidgets(){
        var settings=settingsLayout;
        anonymousToggle=toggle(settings.anonymousToggle(),"anonymous",snapshot.anonymousBalance(),Action.ANONYMOUS_BALANCE);
        anonymousToggle.setTooltip(Tooltip.create(t("anonymous_help")));
        if(inTeam()){
            researchToggle=toggle(settings.researchToggle(),"research",snapshot.team().sharedResearch(),Action.SHARE_RESEARCH);
            balanceToggle=toggle(settings.balanceToggle(),"balance",snapshot.team().sharedBalance(),Action.SHARE_BALANCE);
            if(treasury()){
                Rect input=settings.amount();amount=new EconomyEditBox(font,input.x(),input.y(),input.w(),input.h(),t("amount")){
                    @Override public void extractWidgetRenderState(GuiGraphicsExtractor g,int mx,int my,float partial){int[] clip=settingsClip();g.enableScissor(clip[0],clip[1],clip[2],clip[3]);try{super.extractWidgetRenderState(g,mx,my,partial);}finally{g.disableScissor();}}
                };
                amount.setHint(t("amount"));amount.setMaxLength(80);amount.setFilter(value->NumericInput.accepts(value,false));amount.setValue(amountText);amount.setResponder(value->amountText=value);
                addRenderableWidget(amount);settingsControls.put(amount,input);
                deposit=settingsWidget("settings.deposit",settings.deposit(),t("deposit"),false,b->transfer(false));
                withdraw=settingsWidget("settings.withdraw",settings.withdraw(),t("withdraw"),false,b->transfer(true));
                deposit.setTooltip(Tooltip.create(t("balance_help")));withdraw.setTooltip(Tooltip.create(t("balance_help")));
            }
        }
        placeSettings();
    }
    private boolean settingsFull(AbstractWidget control){
        if(control==null||settingsLayout==null)return false;
        Rect v=settingsLayout.viewport();return control.visible&&control.getX()>=v.x()&&control.getX()+control.getWidth()<=v.right()&&control.getY()>=v.y()&&control.getY()+control.getHeight()<=v.y()+v.h();
    }
    private void placeSettings(){
        int shift=(int)Math.round(settingsPosition.position());Rect view=settingsLayout.viewport();
        settingsControls.forEach((widget,base)->{Rect box=settingsLayout.displayed(base,shift);widget.setX(box.x());widget.setY(box.y());
            widget.visible=box.y()+box.h()>view.y()&&box.y()<view.y()+view.h();
            widget.active=settingsFull(widget);if(!widget.active&&getFocused()==widget)setFocused(null);
        });
        updateToggleStates();placeRows();
    }
    private void updateToggleStates(){
        if(anonymousToggle!=null)anonymousToggle.active=settingsFull(anonymousToggle)&&ticks-lastAction>=5;
        if(researchToggle==null||balanceToggle==null)return;
        int research=cooldownSeconds(Action.SHARE_RESEARCH),balance=cooldownSeconds(Action.SHARE_BALANCE);
        researchToggle.active=owner()&&research==0&&ticks-lastAction>=5&&settingsFull(researchToggle);
        balanceToggle.active=owner()&&balance==0&&ticks-lastAction>=5&&settingsFull(balanceToggle);
        if(researchTooltipSeconds!=research){researchTooltipSeconds=research;researchToggle.setTooltip(Tooltip.create(research>0?t("cooldown",research):t("research_help")));}
        if(balanceTooltipSeconds!=balance){balanceTooltipSeconds=balance;balanceToggle.setTooltip(Tooltip.create(balance>0?t("cooldown",balance):t("balance_help")));}
    }
    private void leaveWidget(){Button leave=widget(layout.leaveButton(),t(confirmLeave?"confirm":owner()?"disband":"leave"),false,b->{
            if(!confirmLeave){confirmLeave=true;b.setMessage(t("confirm"));return;}
            send(cmd(owner()?Action.DISBAND:Action.LEAVE,null,null,false,"leave"));
        });
        leave.setTooltip(Tooltip.create(t(owner()?"disband_help":"leave_help")));
    }
    private void placeRows(){
        int first=position.first(),shift=position.displacement(TeamLayout.STEP);
        for(RowButton b:rowButtons){int index=first+b.local;
            if(index>=rows.size()||b.index>=rows.get(index).commands().size()){
                b.visible=false;b.active=false;b.full=false;b.bind(null,null,null);if(getFocused()==b)setFocused(null);continue;
            }
            b.bind(rows.get(index).commands().get(b.index),rows.get(index).name(),rows.get(index).detail());
            Rect r=layout.row(b.local,shift);Rect a=TeamLayout.action(r,b.index,rows.get(index).commands().size());
            if(b.getX()!=a.x()||b.getY()!=a.y()||b.getWidth()!=a.w())b.presented=false;
            b.setX(a.x());b.setY(a.y());b.setWidth(a.w());
            b.visible=a.y()+a.h()>layout.body.y()&&a.y()<layout.body.y()+layout.body.h();
            b.full=b.visible&&a.y()>=layout.body.y()&&a.y()+a.h()<=layout.body.y()+layout.body.h();
            b.active=b.full&&b.presented&&ticks-lastAction>=5;
            if(!b.active&&getFocused()==b)setFocused(null);
        }
        if(deposit!=null&&withdraw!=null){BigInteger cents=parsedAmount();boolean allowed=cents!=null&&ticks-lastAction>=5;
            deposit.active=allowed&&canTransfer(false)&&cents.compareTo(snapshot.personalCents())<=0&&settingsFull(deposit);
            withdraw.active=allowed&&canTransfer(true)&&cents.compareTo(snapshot.treasuryCents())<=0&&settingsFull(withdraw);
            amount.active=settingsFull(amount)&&(canTransfer(false)||canTransfer(true));amount.setEditable(amount.active);
        }
    }
    private final class RowButton extends Button{
        final int local,index;private final EconomyStyle.Motion motion=new EconomyStyle.Motion();
        private Command command;private Component detail;private String nickname;
        private boolean presented,full;
        RowButton(int local,int index){super(0,0,42,18,Component.empty(),b->((RowButton)b).perform(),n->n.get());this.local=local;this.index=index;}
        void bind(Command cmd,String name,Component info){
            if(Objects.equals(command,cmd)&&Objects.equals(nickname,name)&&Objects.equals(detail,info))return;
            command=cmd;nickname=name;detail=info;presented=false;active=false;
            if(TeamScreen.this.getFocused()==this)TeamScreen.this.setFocused(null);
            setMessage(cmd==null?Component.empty():cmd.label());
            // Row hover is drawn after the clipped list through the existing wallet tooltip renderer.
            setTooltip(null);
        }
        void perform(){if(command!=null&&presented&&full&&active){
            if(command.action()==Action.ACCEPT)askConsent(command,Component.literal(nickname).append("\n").append(detail));else if(command.action()==Action.INVITE&&!inTeam())configureInvite(command,nickname);else send(command);
        }}
        @Override public void onPress(InputWithModifiers input){if(!active||!presented||!full)return;motion.press();super.onPress(input);}
        @Override protected void extractTooltipForNextRenderPass(GuiGraphicsExtractor g,int mx,int my){}
        @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float partial){
            var body=layout.body;g.enableScissor(body.x(),body.y(),body.right(),body.y()+body.h());
            try{if(!full)isHovered=false;boolean enabled=full&&ticks-lastAction>=5;motion.update(enabled&&isHoveredOrFocused());int color=EconomyStyle.button(g,getX(),getY(),getWidth(),getHeight(),false,enabled,motion);
                var label=getMessage();String cut=font.plainSubstrByWidth(label.getString(),Math.max(0,getWidth()-6));
                EconomyStyle.label(g,font,Component.literal(cut),getX()+(getWidth()-font.width(cut))/2,getY()+(getHeight()-EconomyStyle.buttonDepth(getWidth(),getHeight())-8)/2+Math.round(motion.depression()*2f),color);
            }finally{g.disableScissor();}
            // Never make an asynchronously rebound action clickable before its new row is painted.
            presented=full;active=full&&ticks-lastAction>=5;
        }
    }
    private boolean sameLayout(Snapshot a,Snapshot b){return a!=null&&b!=null&&Objects.equals(a.team(),b.team())&&a.anonymousBalance()==b.anonymousBalance()&&a.members().equals(b.members())&&a.players().equals(b.players())&&a.incoming().equals(b.incoming())&&a.outgoing().equals(b.outgoing())&&(a.personalCents()!=null)==(b.personalCents()!=null)&&(a.treasuryCents()!=null)==(b.treasuryCents()!=null);}
    @Override public void tick(){
        ticks++;if(!sessionOpen()||!multiplayerScope()){onClose();return;}
        Snapshot next=TeamWire.snapshot(menu);
        if(next!=null&&!closeNav.pending()){boolean changedConsent=pendingConsent!=null&&next.revision()!=consentRevision;
            boolean rebuild=changedConsent||!sameLayout(snapshot,next);receiveSnapshot(next);if(changedConsent)clearConsent();if(rebuild)rebuildWidgets();}
        updateToggleStates();if(ticks-lastRequest>=40)request();closeNav.tick();
    }
    private void scroll(int amount){dragging=false;if(tab==Tab.SETTINGS){settingsOffset=Math.clamp(settingsOffset+amount*26,0,settingsLayout.maximum());return;}offset=Math.clamp(offset+amount,0,layout.maximum);}
    private void dragSettings(double y){var thumb=settingsLayout.thumb(settingsPosition.position());int travel=Math.max(1,settingsLayout.track().h()-thumb.h());double ratio=Math.clamp((y-settingsLayout.track().y()-grab)/travel,0,1);double at=ratio*settingsLayout.maximum();settingsOffset=(int)Math.round(at);settingsPosition.drag(at,settingsLayout.maximum(),System.nanoTime());placeSettings();}
    private void drag(double y){var thumb=layout.thumb(rows.size(),position.position());int travel=Math.max(1,layout.track.h()-thumb.h());double ratio=Math.clamp((y-layout.track.y()-grab)/travel,0,1);double at=ratio*layout.maximum;offset=(int)Math.round(at);position.drag(at,layout.maximum,System.nanoTime());placeRows();}
    @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubled){
        if(closeNav.pending())return true;
        if(pendingConsent==null&&tab==Tab.SETTINGS&&settingsLayout.maximum()>0&&GuiInput.legacyButton(event.button())==0&&settingsLayout.track().has(event.x(),event.y())){
            var thumb=settingsLayout.thumb(settingsPosition.position());grab=thumb.has(event.x(),event.y())?event.y()-thumb.y():thumb.h()*.5;dragging=true;dragSettings(event.y());return true;
        }
        if(pendingConsent==null&&tab!=Tab.SETTINGS&&layout.fits&&layout.maximum>0&&GuiInput.legacyButton(event.button())==0&&layout.track.has(event.x(),event.y())){
            var thumb=layout.thumb(rows.size(),position.position());grab=thumb.has(event.x(),event.y())?event.y()-thumb.y():thumb.h()*.5;dragging=true;drag(event.y());return true;
        }
        return super.mouseClicked(event,doubled);
    }
    @Override public boolean mouseDragged(MouseButtonEvent event,double dx,double dy){if(dragging&&GuiInput.legacyButton(event.button())==0){if(tab==Tab.SETTINGS)dragSettings(event.y());else drag(event.y());return true;}return super.mouseDragged(event,dx,dy);}
    @Override public boolean mouseReleased(MouseButtonEvent event){
        if(GuiInput.legacyButton(event.button())==0){if(closeNav.releaseClose(close!=null&&close.isMouseOver(event.x(),event.y()))){setDragging(false);return true;}if(dragging){dragging=false;return true;}}
        return super.mouseReleased(event);
    }
    @Override public boolean mouseScrolled(double mx,double my,double horizontal,double vertical){
        if(closeNav.pending()||pendingConsent!=null)return true;double amount=vertical!=0?vertical:horizontal;
        if(layout.fits&&layout.list.has(mx,my)&&amount!=0){scroll(-(int)Math.signum(amount));return true;}return super.mouseScrolled(mx,my,horizontal,vertical);
    }
    @Override public boolean keyPressed(KeyEvent event){
        int k=event.key();if(k==InputConstants.KEY_ESCAPE||(MenuCloseKeys.inventory(minecraft,event)&&!MenuCloseKeys.textFocused(this))){if(MenuCloseKeys.accept(k))closeNow();return true;}
        if(closeNav.pending())return true;
        if(pendingConsent==null&&layout.fits&&!MenuCloseKeys.textFocused(this)&&(k==InputConstants.KEY_PAGEUP||k==InputConstants.KEY_PAGEDOWN)){scroll((k==InputConstants.KEY_PAGEUP?-1:1)*Math.max(1,tab==Tab.SETTINGS?settingsLayout.viewport().h()/26:layout.visible));return true;}
        return super.keyPressed(event);
    }
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float partial){}
    private void text(GuiGraphicsExtractor g,Component message,int x,int y,int room,int color){
        if(room<=0)return;String s=message.getString(),cut=font.plainSubstrByWidth(s,room);
        if(!cut.equals(s)&&room>font.width("..."))cut=font.plainSubstrByWidth(s,room-font.width("..."))+"...";
        EconomyStyle.label(g,font,Component.literal(cut),x,y,color);
    }
    private void head(GuiGraphicsExtractor g,UUID id,int x,int y){
        var connection=minecraft.getConnection();var info=connection==null?null:connection.getPlayerInfo(id);
        PlayerFaceExtractor.extractRenderState(g,info==null?DefaultPlayerSkin.get(id):info.getSkin(),x,y,20);
    }
    private Component balanceLine(String key,BigInteger cents,EconomyStyle.Palette theme){
        return t(key,Component.literal(money(cents)).withStyle(style->style.withColor(theme.positive()&0xffffff)));
    }
    private void balanceText(GuiGraphicsExtractor g,Component message,Rect line,int color){
        if(font.width(message)<=line.w()){EconomyStyle.label(g,font,message,line.x(),line.y(),color);return;}
        int room=Math.max(0,line.w()-font.width("..."));
        var trimmed=font.substrByWidth(message,room);
        var visual=net.minecraft.locale.Language.getInstance().getVisualOrder(trimmed);
        UiEditBridge.drawString(g,font,visual,line.x(),line.y(),color,!EconomyStyle.theme().light());
        EconomyStyle.label(g,font,Component.literal("..."),line.x()+font.width(trimmed),line.y(),color);
    }
    private String money(BigInteger cents){return cents==null?"-":BalanceAmounts.exact(cents)+" USDT";}
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float partial){
        extractBlurredBackground(g);EconomyStyle.worldBackdrop(g,width,height);var theme=EconomyStyle.theme();var p=layout.panel;EconomyStyle.window(g,p.x(),p.y(),p.w(),p.h());
        String caption=font.plainSubstrByWidth(t("title").getString(),layout.titleRoom(close.getX(),EconomyStyle.HEADER_GAP));
        if(!caption.isEmpty())UiEditBridge.drawString(g,font,caption,layout.titleCenter()-font.width(caption)/2,p.y()+EconomyStyle.HEADER_TOP+5,theme.text(),false);
        if(!layout.fits){TeamBalanceWire.clear();text(g,t("reduce_scale"),p.x()+TeamLayout.PAD,p.y()+35,p.w()-TeamLayout.PAD*2,theme.muted());super.extractRenderState(g,mx,my,partial);return;}
        var list=layout.list;var body=layout.body;
        if(tab!=Tab.SETTINGS||pendingConsent!=null)EconomyStyle.panel(g,list.x(),list.y(),list.w(),list.h(),theme.panel(),theme.border());
        if(pendingConsent!=null){TeamBalanceWire.clear();if(configuringInvite)renderCreation(g,theme);else renderConsent(g,theme);super.extractRenderState(g,mx,my,partial);closeNav.rendered();return;}
        if(tab==Tab.SETTINGS){
            TeamBalanceWire.clear();
            if(!settingsFits()||snapshot==null){text(g,t(snapshot==null?"loading":"reduce_scale"),body.x(),body.y(),body.w(),theme.muted());super.extractRenderState(g,mx,my,partial);return;}
            if(!dragging)settingsPosition.update(settingsOffset,settingsLayout.maximum(),System.nanoTime());placeSettings();
            var settings=settingsLayout;Rect view=settings.viewport();int shift=(int)Math.round(settingsPosition.position());
            int inset=settings.compact()?TeamLayout.GAP:TeamLayout.PAD;
            List<Component> balanceTooltip=null;
            g.enableScissor(view.x(),view.y(),view.right(),view.y()+view.h());
            try{
                Rect af=settings.displayed(settings.anonymousFrame(),shift),at=settings.displayed(settings.anonymousToggle(),shift);
                EconomyStyle.panel(g,af.x(),af.y(),af.w(),af.h(),theme.panel(),theme.border());
                text(g,t("anonymous"),af.x()+inset,af.y()+(af.h()-font.lineHeight)/2,at.x()-TeamLayout.GAP-af.x()-inset,theme.text());
                if(inTeam()){
                    Rect rf=settings.displayed(settings.researchFrame(),shift),bf=settings.displayed(settings.balanceFrame(),shift);
                    EconomyStyle.panel(g,rf.x(),rf.y(),rf.w(),rf.h(),theme.panel(),theme.border());EconomyStyle.panel(g,bf.x(),bf.y(),bf.w(),bf.h(),theme.panel(),theme.border());
                    int rx=rf.x()+inset,bx=bf.x()+inset;
                    text(g,t("research"),rx,rf.y()+(rf.h()-font.lineHeight)/2,settings.researchToggle().x()-TeamLayout.GAP-rx,theme.text());
                    text(g,t("balance"),bx,bf.y()+(bf.h()-font.lineHeight)/2,settings.balanceToggle().x()-TeamLayout.GAP-bx,theme.text());
                    if(treasury()){
                        Rect frame=settings.displayed(settings.walletFrame(),shift),teamLine=settings.displayed(settings.teamLine(),shift),personalLine=settings.displayed(settings.personalLine(),shift);
                        EconomyStyle.panel(g,frame.x(),frame.y(),frame.w(),frame.h(),theme.panel(),theme.border());
                        Component team=balanceLine("treasury",snapshot.treasuryCents(),theme),personal=balanceLine("personal",snapshot.personalCents(),theme);boolean shared=snapshot.team().sharedBalance();
                        balanceText(g,team,teamLine,shared?theme.text():theme.muted());balanceText(g,personal,personalLine,shared?theme.muted():theme.text());
                        if(view.has(mx,my)&&teamLine.has(mx,my)){
                            boolean clipped=font.width(team)>teamLine.w();if(!shared)balanceTooltip=clipped?List.of(team,t("balance_off_help")):List.of(t("balance_off_help"));else if(clipped)balanceTooltip=List.of(team);
                        }else if(view.has(mx,my)&&personalLine.has(mx,my)&&font.width(personal)>personalLine.w())balanceTooltip=List.of(personal);
                    }
                }
            }finally{g.disableScissor();}
            if(settings.maximum()>0){Rect track=settings.track(),thumb=settings.thumb(settingsPosition.position());EconomyScrollbar.draw(g,theme,track.x(),track.y(),track.w(),track.h(),thumb.y(),thumb.h(),dragging||thumb.has(mx,my));}
            renderResult(g,theme);super.extractRenderState(g,mx,my,partial);
            if(balanceTooltip!=null)ShopHistoryWalletStyle.rowTooltip(font,g,balanceTooltip,mx,my,width,height,p.x(),p.y(),p.w(),p.h());
            closeNav.rendered();return;
        }
        if(!dragging)position.update(offset,layout.maximum,System.nanoTime());placeRows();
        List<Component> rowTooltip=null;UUID balanceTarget=null;
        if(rows.isEmpty())text(g,t(snapshot==null?"loading":switch(tab){case FRIENDS->"empty_friends";case ONLINE->"empty_online";case INVITES->"empty_invites";case SETTINGS->"loading";}),body.x()+4,body.y()+5,body.w()-8,theme.muted());
        else{
            int first=position.first(),shift=position.displacement(TeamLayout.STEP);g.enableScissor(body.x(),body.y(),body.right(),body.y()+body.h());
            try{for(int local=0;local<layout.shown(first,shift,rows.size());local++){
                int index=first+local;Row row=rows.get(index);Rect r=layout.row(local,shift);
                ShopHistoryWalletStyle.row(g,r.x(),r.y(),r.w(),r.h(),index%2!=0,r.has(mx,my)&&body.has(mx,my));
                Rect avatar=TeamLayout.head(r),identity=TeamLayout.identityText(r,row.commands().size());
                head(g,row.id(),avatar.x(),avatar.y());
                Component name=Component.literal(row.name());
                text(g,name,identity.x(),r.y()+TeamLayout.NAME_Y,identity.w(),theme.text());
                text(g,row.detail(),identity.x(),r.y()+TeamLayout.STATUS_Y,identity.w(),theme.muted());
                boolean clipped=font.width(name)>identity.w()||font.width(row.detail())>identity.w();
                if(body.has(mx,my)&&r.has(mx,my)&&!dragging){
                    boolean overAction=false;for(int a=0;a<row.commands().size();a++)if(TeamLayout.action(r,a,row.commands().size()).has(mx,my))overAction=true;
                    if(!overAction&&row.balanceVisible())balanceTarget=row.id();
                    if(identity.has(mx,my)&&clipped)rowTooltip=List.of(name,row.detail());
                    else for(int a=0;a<row.commands().size();a++){
                        Rect action=TeamLayout.action(r,a,row.commands().size());Component label=row.commands().get(a).label();
                        // Full action rectangle only, and only if either action or identity is truncated.
                        if(action.y()>=body.y()&&action.y()+action.h()<=body.y()+body.h()&&action.has(mx,my)
                                &&(clipped||font.width(label)>action.w()-6))rowTooltip=List.of(label,name,row.detail());
                    }
                }
            }}finally{g.disableScissor();}
        }
        if(layout.maximum>0){Rect track=layout.track,thumb=layout.thumb(rows.size(),position.position());EconomyScrollbar.draw(g,theme,track.x(),track.y(),track.w(),track.h(),thumb.y(),thumb.h(),dragging||thumb.has(mx,my));}
        BigInteger hoveredBalance=TeamBalanceWire.hover(menu,balanceTarget,balanceTarget!=null);
        if(hoveredBalance!=null){var lines=new ArrayList<Component>();if(rowTooltip!=null)lines.addAll(rowTooltip);
            lines.add(t("balance_visible",money(hoveredBalance)).copy().withStyle(style->style.withColor(theme.positive()&0xffffff)));rowTooltip=lines;}
        renderResult(g,theme);super.extractRenderState(g,mx,my,partial);
        if(rowTooltip!=null)ShopHistoryWalletStyle.rowTooltip(font,g,rowTooltip,mx,my,width,height,p.x(),p.y(),p.w(),p.h());
        closeNav.rendered();
    }
    private void renderResult(GuiGraphicsExtractor g,EconomyStyle.Palette theme){
        if(snapshot!=null&&snapshot.result()!=null&&!snapshot.result().isEmpty()){
            boolean compact=false;
            text(g,t("result."+snapshot.result()),layout.list.x(),compact?layout.panel.y()+19:layout.footerY+4,
                compact?Math.max(0,close.getX()-layout.list.x()-TeamLayout.GAP):layout.list.w()-(tab==Tab.FRIENDS&&inTeam()?96:0),theme.muted());
        }
    }
}
