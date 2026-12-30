package com.sss.cryptoeconomy;

/** Pure geometry regression for mobile-scale laptop screens and virtualized online rows. */
public final class TeamLayoutTest {
    private static int checks;
    static void check(boolean b,String label){checks++;if(!b)throw new AssertionError(label);}
    static boolean inside(ShopDialogGeometry.Rect outer,ShopDialogGeometry.Rect inner){return inner.x()>=outer.x()&&inner.right()<=outer.right()&&inner.y()>=outer.y()&&inner.y()+inner.h()<=outer.y()+outer.h();}
    public static void main(String[] args)throws Exception{
        for(int w=210;w<=500;w+=5)for(int h=180;h<=340;h+=4)for(int count:new int[]{0,1,2,32,1024}){
            var l=new TeamLayout(w,h,0,count);
            check(l.panel.x()>=0&&l.panel.y()>=0&&l.panel.right()<=w&&l.panel.y()+l.panel.h()<=h,"panel bounds");
            check(l.fits,"compact fit "+w+"x"+h);
            int closeX=l.panel.right()-8-19,center=l.titleCenter(),titleRoom=l.titleRoom(closeX,6);
            check(center==l.panel.x()+l.panel.w()/2&&titleRoom>0,"centered title at every supported scale");
            check(center-titleRoom/2>=l.panel.x()+TeamLayout.PAD&&center+titleRoom/2<=closeX-6,"title symmetric width clears close button");
            for(int tabs:new int[]{3,4})for(int i=0;i<tabs;i++){
                var t=l.tab(i,tabs);check(t.w()>0&&t.x()>=l.panel.x()&&t.right()<=l.panel.right(),"tab bounds");
                if(i>0)check(t.x()-l.tab(i-1,tabs).right()==TeamLayout.GAP,"tab gap");
            }
            check(l.body.right()+TeamLayout.GAP==l.track.x(),"stable scrollbar lane");
            check(l.body.y()+l.body.h()<=l.footerY,"list above footer");
            check(l.maximum==Math.max(0,count-l.visible),"offset bound");
            var thumb=l.thumb(count,l.maximum);check(thumb.y()+thumb.h()<=l.track.y()+l.track.h()&&thumb.h()>=0,"thumb bounds");
            var row=l.row(0,0);
            for(int n:new int[]{1,2})for(int i=0;i<n;i++){
                var a=TeamLayout.action(row,i,n);check(a.x()>=row.x()+32&&a.right()<=row.right(),"avatar/text/action gap");
                check(a.y()-row.y()==row.y()+row.h()-(a.y()+a.h()),"equal action vertical padding");
                check(TeamLayout.identityText(row,n).right()+TeamLayout.GAP<=a.x(),"both identity lines clear of action");
                if(i>0)check(a.x()-TeamLayout.action(row,i-1,n).right()==TeamLayout.GAP,"action gap");
            }
            var head=TeamLayout.head(row);check(head.y()-row.y()==row.y()+row.h()-(head.y()+head.h()),"centered head");
            var id=TeamLayout.identityText(row,2);check(inside(row,id)&&id.x()-head.right()==TeamLayout.GAP&&Math.abs((id.y()-row.y())-(row.y()+row.h()-id.y()-id.h()))<=1,"centered identity block with equal horizontal gap");
            var leave=l.leaveButton();check(l.panel.right()-leave.right()==TeamLayout.PAD&&l.panel.y()+l.panel.h()-leave.y()-leave.h()==TeamLayout.PAD,"matched 8px footer inset");
            check(l.list.y()+l.list.h()+TeamLayout.PAD==leave.y(),"list gap before footer");
            var creation=l.creation();check(creation.fits(),"creation fits minimum viewport");
            check(inside(l.list,creation.researchFrame())&&inside(l.list,creation.balanceFrame()),"creation framed rows fit list");
            check(inside(creation.researchFrame(),creation.researchToggle())&&inside(creation.balanceFrame(),creation.balanceToggle()),"creation toggles framed");
            check(creation.balanceFrame().y()-creation.researchFrame().y()-creation.researchFrame().h()==TeamLayout.GAP,"creation frame gap");
            check(inside(l.panel,creation.confirm())&&inside(l.panel,creation.cancel())&&creation.cancel().x()-creation.confirm().right()==TeamLayout.GAP,"creation footer buttons");
            check(creation.confirm().y()>=l.list.y()+l.list.h()+TeamLayout.GAP&&creation.cancel().right()==l.list.right(),"creation footer doesn't overlap");
            var settings=l.settings();check(settings.fits(),"settings fit minimum viewport");
            for(var frame:java.util.List.of(settings.anonymousFrame(),settings.researchFrame(),settings.balanceFrame(),settings.walletFrame())){
                int scroll=Math.max(0,Math.min(settings.maximum(),frame.y()+frame.h()-settings.viewport().y()-settings.viewport().h()));
                check(inside(settings.viewport(),settings.displayed(frame,scroll)),"every settings section fully reachable by scrolling");
            }
            check(settings.anonymousFrame().y()+settings.anonymousFrame().h()+TeamLayout.GAP==settings.researchFrame().y(),"personal frame gap");
            var personal=l.settings(false);check(personal.maximum()==0&&inside(personal.viewport(),personal.anonymousFrame()),"teamless privacy always fits");
            check(inside(settings.anonymousFrame(),settings.anonymousToggle()),"anonymous toggle framed");
            check(settings.maximum()==0||settings.viewport().right()+TeamLayout.GAP==settings.track().x(),"settings native scroll lane");
            check(settings.researchFrame().y()+settings.researchFrame().h()+TeamLayout.GAP==settings.balanceFrame().y()&&settings.balanceFrame().y()+settings.balanceFrame().h()+TeamLayout.GAP==settings.walletFrame().y(),"uniform frames gap");
            check(inside(settings.researchFrame(),settings.researchToggle())&&inside(settings.balanceFrame(),settings.balanceToggle()),"toggles framed");
            check(settings.researchToggle().y()-settings.researchFrame().y()==settings.researchFrame().y()+settings.researchFrame().h()-settings.researchToggle().y()-settings.researchToggle().h(),"centered research toggle");
            check(settings.balanceToggle().y()-settings.balanceFrame().y()==settings.balanceFrame().y()+settings.balanceFrame().h()-settings.balanceToggle().y()-settings.balanceToggle().h(),"centered balance toggle");
            check(inside(settings.walletFrame(),settings.teamLine())&&inside(settings.walletFrame(),settings.personalLine())&&inside(settings.walletFrame(),settings.amount())&&inside(settings.walletFrame(),settings.deposit())&&inside(settings.walletFrame(),settings.withdraw()),"all wallet controls framed");
            check(settings.teamLine().y()+settings.teamLine().h()<=settings.personalLine().y()&&settings.personalLine().y()+settings.personalLine().h()<=settings.amount().y(),"wallet lines and input separated");
            check(settings.amount().w()>0&&settings.deposit().w()>0&&settings.withdraw().w()>0&&settings.amount().right()+TeamLayout.GAP==settings.deposit().x()&&settings.deposit().right()+TeamLayout.GAP==settings.withdraw().x(),"wallet controls uniform gap");
            int inset=settings.compact()?TeamLayout.GAP:TeamLayout.PAD;
            check(settings.walletFrame().y()+settings.walletFrame().h()-settings.amount().y()-settings.amount().h()==inset,"wallet bottom inset");
            check(settings.teamLine().y()-settings.walletFrame().y()==inset&&settings.teamLine().x()-settings.walletFrame().x()==inset&&settings.amount().x()==settings.teamLine().x(),"wallet uniform outer padding");
            check(settings.personalLine().y()-settings.teamLine().y()-settings.teamLine().h()==TeamLayout.GAP&&settings.amount().y()-settings.personalLine().y()-settings.personalLine().h()==TeamLayout.GAP,"wallet consistent text and controls gaps");
        }
        // Source-level wiring regression complements the native client compile. Scope is checked on both entry and delayed action.
        var source=java.nio.file.Path.of("src/main/java/com/sss/cryptoeconomy");
        var launcher=java.nio.file.Files.readString(source.resolve("LaptopScreen.java")).replace("\r\n","\n");
        var screen=java.nio.file.Files.readString(source.resolve("TeamScreen.java")).replace("\r\n","\n");
        check(launcher.contains("teamButton.visible=!themesOpen&&interactive;")&&launcher.contains("teamButton.active=teamButton.visible&&multiplayer;"),"solo icon visible but disabled");
        check(launcher.contains("minecraft.getSingleplayerServer()==null||minecraft.getSingleplayerServer().isPublished()")&&launcher.contains("menuAvailable()&&teamScope()&&!themesOpen"),"entry and delayed action use native multiplayer/LAN predicate");
        check(launcher.contains("multiplayer?\"title\":\"multiplayer_only\""),"solo tooltip");
        check(screen.contains("!sessionOpen()||!multiplayerScope()")&&screen.contains("sessionOpen()&&multiplayerScope()"),"open screen closes, packets gated");
        check(screen.contains("presented=false;active=false;")&&screen.contains("presented=full;active=full")&&screen.contains("if(command!=null&&presented&&full&&active)"),"new row needs first painted frame");
        check(screen.contains("if(body.has(mx,my)&&r.has(mx,my)&&!dragging)")&&screen.contains("action.y()>=body.y()&&action.y()+action.h()<=body.y()+body.h()"),"tooltip viewport clipping");
        check(screen.contains("identity.has(mx,my)&&clipped)rowTooltip=List.of(name,row.detail())")&&screen.contains("ShopHistoryWalletStyle.rowTooltip(font,g,rowTooltip")&&!screen.contains("setTooltipForNextFrame(font,rowTooltip"),"truncated identity uses existing themed discrete-line tooltip");
        check(screen.contains("close.setTooltip(Tooltip.create(t(\"close\")))"),"close tooltip");
        check(TeamLayout.initialTab(false,false)==TeamLayout.Tab.ONLINE,"first-time player sees online candidates");
        check(TeamLayout.initialTab(true,false)==TeamLayout.Tab.FRIENDS,"team member sees friends");
        check(TeamLayout.initialTab(false,true)==TeamLayout.Tab.INVITES,"new player's incoming invitations");
        check(TeamLayout.initialTab(true,true)==TeamLayout.Tab.INVITES,"incoming invitations win over membership");
        check(screen.contains("if(snapshot!=null&&!initialTabChosen){initialTabChosen=true;tab=TeamLayout.initialTab"),"choose only after first snapshot");
        check(screen.contains("changeTab(Tab next){initialTabChosen=true;if(tab==next)return;"),"even deliberate click on current tab before snapshot prevents auto-switch");
        check(screen.contains("if(action==Action.SHARE_BALANCE&&!flag)askConsent(c,null)")&&screen.contains("if(command.action()==Action.ACCEPT)askConsent"),"merge opt-in and invitations use visible confirmation");
        check(screen.contains("consentYes.active=false;")&&screen.contains("consentPresented=true;consentYes.active=pendingConsent.action()!=Action.SHARE_BALANCE||cooldownSeconds(Action.SHARE_BALANCE)==0;")&&screen.contains("if(!consentPresented||command==null"),"confirmation waits for full visible disclosure");
        check(screen.contains("snapshot.revision()!=consentRevision")&&screen.contains("if(changedConsent)clearConsent()"),"changed consent revision cancels confirmation");
        check(screen.contains("pendingConsent!=null&&sessionOpen()&&multiplayerScope()")&&screen.contains("clearConsent();rebuildWidgets();return;"),"close returns to current team tab only while session remains valid");
        // The launcher follows the exact trophy geometry, native press and rendering, not a bespoke button.
        check(launcher.contains("teamButton=addRenderableWidget(new Button(achievementButton.getX()-EconomyStyle.HEADER_GAP-EconomyStyle.HEADER_CLOSE_WIDTH,")&&launcher.contains("themeSettings.getY(),EconomyStyle.HEADER_CLOSE_WIDTH,EconomyStyle.HEADER_HEIGHT,teamTitle"),"same header dimensions and inter-button gap");
        check(launcher.contains("TeamScreen.glyph(g,getX()+(getWidth()-9)/2,getY()+(getHeight()-11)/2+shift,9,color)")&&launcher.contains("AchievementScreen.trophy(g,getX()+(getWidth()-9)/2,getY()+(getHeight()-11)/2+shift,9,color)"),"single centered icon same envelope and depression");
        check(screen.contains("FRIEND_GLYPH={\"...###...\",\"..#####..\",\"..#####..\",\"...###...\",\"....#....\",\"..#####..\",\".#######.\",\"#########\",\"#########\"}"),"one recognizable symmetric person glyph");
        check(TeamLayout.PAD==LaptopLayoutGrid.PAD&&TeamLayout.GAP==LaptopLayoutGrid.GAP&&screen.contains("EconomyStyle.widget(")&&screen.contains("EconomyStyle.window(")&&screen.contains("EconomyStyle.panel(")&&screen.contains("ShopHistoryWalletStyle.row(")&&screen.contains("EconomyScrollbar.draw(")&&screen.contains("new SmoothScrollPosition()"),"shared catalogue style and smooth scroll, no bespoke frame");
        check(screen.contains("BalanceAmounts.exact(cents)")&&screen.contains("shared?theme.text():theme.muted()")&&screen.contains("shared?theme.muted():theme.text()"),"exact grouped balances with active source distinction");
        check(screen.contains("if(view.has(mx,my)&&teamLine.has(mx,my))")&&screen.contains("if(!shared)balanceTooltip=clipped?List.of(team,t(\"balance_off_help\")):List.of(t(\"balance_off_help\"))"),"founder-only OFF tooltip only on team balance row");
        var style=java.nio.file.Files.readString(source.resolve("client/EconomyStyle.java")).replace("\r\n","\n");
        check(screen.contains("switchMotion.computeIfAbsent(id,k->new EconomyStyle.Motion())")&&screen.contains("switchWidget(\"tab.\"+item.name()")&&screen.contains("settingsWidget(\"setting.\"+action.name()"),"tab and setting widgets share stable motion ids across rebuilds");
        check(style.contains("private final Motion motion = retainedMotion;")&&style.contains("motion.press();\n                super.onPress();"),"retained motion uses original press callback and native painter");
        check(screen.contains("snapshot.researchCooldownMillis():snapshot.balanceCooldownMillis()")&&screen.contains("snapshotReceivedNanos=System.nanoTime()"),"each setting has server duration and monotonic display anchor");
        check(screen.contains("researchToggle.active=owner()&&research==0")&&screen.contains("balanceToggle.active=owner()&&balance==0"),"independent founder cooldown disable states");
        check(screen.contains("t(\"cooldown\",research)")&&screen.contains("t(\"cooldown\",balance)"),"localized countdown tooltip");
        check(screen.contains("for(var item:Tab.values()){")&&screen.contains("layout.tab(item.ordinal(),4)")&&screen.contains("if(tab==Tab.SETTINGS){if(settingsFits()&&snapshot!=null)settingsWidgets()"),"settings always available to multiplayer players");
        check(screen.contains("anonymousToggle=toggle(settings.anonymousToggle(),\"anonymous\",snapshot.anonymousBalance(),Action.ANONYMOUS_BALANCE)")&&screen.contains("if(inTeam()){\n            researchToggle="),"personal privacy control independent of team founder controls");
        check(screen.contains("m.online()&&m.balanceVisible()")&&screen.contains("if(!overAction&&row.balanceVisible())balanceTarget=row.id();")&&screen.contains("TeamBalanceWire.hover(menu,balanceTarget,balanceTarget!=null)"),"only actual permitted online hover requests active balance");
        check(screen.contains("t(\"balance_visible\",money(hoveredBalance)).copy().withStyle")&&screen.contains("theme.positive()&0xffffff")&&screen.contains("TeamBalanceWire.clear();"),"green wallet hover line and privacy cache invalidation");
        check(screen.contains("else if(command.action()==Action.INVITE&&!inTeam())configureInvite(command,nickname);else send(command);"),"first invitation opens configuration; existing team invites directly");
        check(screen.contains("initialBalance=false;configuringInvite=true;")&&screen.contains("pendingConsent=cmd(Action.CREATE_INVITE,command.subject(),null,true,\"invite\");"),"creation defaults research on balance off");
        check(screen.contains("Command command=pendingConsent;clearConsent();send(command);rebuildWidgets();")&&!screen.contains("if(initialBalance){configuringInvite=false;rebuildWidgets();}"),"creation confirms once, founder funds untouched");
        check(screen.contains("!inTeam()&&snapshot.revision()==consentRevision&&sessionOpen()&&multiplayerScope()")&&screen.contains("if(!creationValid()||!consentPresented)return;"),"creation revision scope and presentation verified before confirmation");
        check(screen.contains("snapshot.revision(),cmd.value(),initialBalance)")&&screen.contains("else TeamWire.action("),"creation sends both flags; normal actions retain old contract");
        check(screen.contains("Component.literal(money(cents)).withStyle(style->style.withColor(theme.positive()&0xffffff))")&&screen.contains("font.substrByWidth(message,room)")&&screen.contains("balanceText(g,team,teamLine,shared?theme.text():theme.muted())"),"only actual amount styled green, labels retain active/source style and truncation retains color");
        check(screen.contains("case IN_TEAM->\"in_team\";case FOUNDER_ONLY->\"founder_only\";case TEAM_FULL->\"team_full\""),"online status uses exact server reason, independent of hover permission");
        check(screen.contains("layout.titleCenter()-font.width(caption)/2,p.y()+EconomyStyle.HEADER_TOP+5,theme.text(),false")&&screen.contains("layout.titleRoom(close.getX(),EconomyStyle.HEADER_GAP)"),"native Realty header title baseline without balance badge");
        System.out.println("Team layout: "+checks+" checks passed");
    }
}
