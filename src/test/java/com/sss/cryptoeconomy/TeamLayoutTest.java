package com.sss.cryptoeconomy;

/** Pure geometry regression for mobile-scale laptop screens and virtualized online rows. */
public final class TeamLayoutTest {
    private static int checks;
    static void check(boolean b,String label){checks++;if(!b)throw new AssertionError(label);}
    public static void main(String[] args)throws Exception{
        for(int w=210;w<=500;w+=5)for(int h=180;h<=340;h+=4)for(int count:new int[]{0,1,2,32,1024}){
            var l=new TeamLayout(w,h,0,count);
            check(l.panel.x()>=0&&l.panel.y()>=0&&l.panel.right()<=w&&l.panel.y()+l.panel.h()<=h,"panel bounds");
            check(l.fits,"compact fit "+w+"x"+h);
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
                check(a.y()>=row.y()&&a.y()+a.h()<=row.y()+24,"action above details");
                if(i>0)check(a.x()-TeamLayout.action(row,i-1,n).right()==TeamLayout.GAP,"action gap");
            }
            // Settings at the minimum supported 180 GUI height: all controls stay above footer.
            int y=l.tabs.y()+l.tabs.h()+2*TeamLayout.GAP;
            check(y+60+18+4<=l.footerY-TeamLayout.GAP,"wallet input bounds");
            int right=l.list.right()-TeamLayout.GAP,x=l.list.x()+TeamLayout.GAP;
            int bw=Math.min(70,(l.list.w()-TeamLayout.GAP*2)/3);
            check(right-x-2*(bw+TeamLayout.GAP)>0,"amount width");
        }
        // Source-level wiring regression complements the native client compile. Scope is checked on both entry and delayed action.
        var source=java.nio.file.Path.of("src/main/java/com/sss/cryptoeconomy");
        var launcher=java.nio.file.Files.readString(source.resolve("LaptopScreen.java"));
        var screen=java.nio.file.Files.readString(source.resolve("TeamScreen.java"));
        check(launcher.contains("teamButton.visible=!themesOpen&&interactive;")&&launcher.contains("teamButton.active=teamButton.visible&&multiplayer;"),"solo icon visible but disabled");
        check(launcher.contains("minecraft.isMultiplayerServer()")&&launcher.contains("menuAvailable()&&teamScope()&&!themesOpen"),"entry and delayed action use native multiplayer/LAN predicate");
        check(launcher.contains("multiplayer?\"title\":\"multiplayer_only\""),"solo tooltip");
        check(screen.contains("!sessionOpen()||!multiplayerScope()")&&screen.contains("sessionOpen()&&multiplayerScope()"),"open screen closes, packets gated");
        check(screen.contains("presented=false;active=false;")&&screen.contains("presented=full;active=full")&&screen.contains("if(command!=null&&presented&&full&&active)"),"new row needs first painted frame");
        check(screen.contains("layout.body.has(mx,my)&&isMouseOver(mx,my)")&&screen.contains("if(body.has(mx,my)&&r.has(mx,my))"),"tooltip viewport clipping");
        check(screen.contains("append(name).append(\"\\n\").append(info)")&&screen.contains("Component.literal(row.name()).append"),"full row identity tooltip");
        check(screen.contains("close.setTooltip(Tooltip.create(t(\"close\")))"),"close tooltip");
        check(TeamLayout.initialTab(false,false)==TeamLayout.Tab.ONLINE,"first-time player sees online candidates");
        check(TeamLayout.initialTab(true,false)==TeamLayout.Tab.FRIENDS,"team member sees friends");
        check(TeamLayout.initialTab(false,true)==TeamLayout.Tab.INVITES,"new player's incoming invitations");
        check(TeamLayout.initialTab(true,true)==TeamLayout.Tab.INVITES,"incoming invitations win over membership");
        check(screen.contains("if(snapshot!=null&&!initialTabChosen){initialTabChosen=true;tab=TeamLayout.initialTab"),"choose only after first snapshot");
        check(screen.contains("changeTab(Tab next){initialTabChosen=true;if(tab==next)return;"),"even deliberate click on current tab before snapshot prevents auto-switch");
        check(screen.contains("if(action==Action.SHARE_BALANCE&&!flag)askConsent(c,null)")&&screen.contains("if(command.action()==Action.ACCEPT)askConsent"),"merge opt-in and invitations use visible confirmation");
        check(screen.contains("consentYes.active=false;")&&screen.contains("consentPresented=true;consentYes.active=true;")&&screen.contains("if(!consentPresented||command==null"),"confirmation waits for full visible disclosure");
        check(screen.contains("snapshot.revision()!=consentRevision")&&screen.contains("if(changedConsent)clearConsent()"),"changed consent revision cancels confirmation");
        check(screen.contains("pendingConsent!=null&&sessionOpen()&&multiplayerScope()")&&screen.contains("clearConsent();rebuildWidgets();return;"),"close returns to current team tab only while session remains valid");
        // The launcher follows the exact trophy geometry, native press and rendering, not a bespoke button.
        check(launcher.contains("teamButton=addRenderableWidget(new Button(achievementButton.getX()-EconomyStyle.HEADER_GAP-EconomyStyle.HEADER_CLOSE_WIDTH,")&&launcher.contains("themeSettings.getY(),EconomyStyle.HEADER_CLOSE_WIDTH,EconomyStyle.HEADER_HEIGHT,teamTitle"),"same header dimensions and inter-button gap");
        check(launcher.contains("TeamScreen.glyph(g,getX()+(getWidth()-9)/2,getY()+(getHeight()-11)/2+shift,9,color)")&&launcher.contains("AchievementScreen.trophy(g,getX()+(getWidth()-9)/2,getY()+(getHeight()-11)/2+shift,9,color)"),"single centered icon same envelope and depression");
        check(screen.contains("FRIEND_GLYPH={\"...###...\",\"..#####..\",\"..#####..\",\"...###...\",\"....#....\",\"..#####..\",\".#######.\",\"#########\",\"#########\"}"),"one recognizable symmetric person glyph");
        check(TeamLayout.PAD==LaptopLayoutGrid.PAD&&TeamLayout.GAP==LaptopLayoutGrid.GAP&&screen.contains("EconomyStyle.widget(")&&screen.contains("EconomyStyle.window(")&&screen.contains("EconomyStyle.panel(")&&screen.contains("ShopHistoryWalletStyle.row(")&&screen.contains("EconomyScrollbar.draw(")&&screen.contains("new SmoothScrollPosition()"),"shared catalogue style and smooth scroll, no bespoke frame");
        System.out.println("Team layout: "+checks+" checks passed");
    }
}
