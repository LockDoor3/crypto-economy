package com.sss.cryptoeconomy;

import java.nio.file.Files;
import java.nio.file.Path;

/** Deterministic scroll motion and production close/viewport wiring. */
public final class GuideRigMotionTest {
    private static int cases;
    private static void check(boolean yes,String message){cases++;if(!yes)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        GuideScrollMotion index=new GuideScrollMotion(),article=new GuideScrollMotion();
        long now=1_000_000_000L;
        check(index.jump(0,200)==0&&article.jump(75,200)==75,"independent positions");
        index.wheel(33,200,now);
        check(index.step(200,now)==0,"wheel only sets target; event can't alter rendered click position");
        int visible=index.step(200,now+16_000_000L);
        check(visible>0&&visible<33,"smooth first frame");
        index.wheel(33,200,now+16_000_000L);
        int previous=visible;
        for(int frame=2;frame<50;frame++){
            visible=index.step(200,now+16_000_000L*frame);
            check(previous<=visible&&visible<=66,"monotone stacked scroll");previous=visible;
        }
        check(visible==66,"stacked wheel target reached exactly");
        check(article.step(200,now+800_000_000L)==75,"article independent from index");
        index.wheel(-1000,200,now+800_000_000L);
        check(index.step(200,now+816_000_000L)<66,"smooth reverse");
        check(index.step(200,now+1_800_000_000L)==0,"clamped lower endpoint");
        index.wheel(Integer.MAX_VALUE,200,now+1_800_000_000L);
        check(index.step(200,now+2_800_000_000L)==200,"clamped upper endpoint");
        check(index.jump(123,200)==123&&index.step(200,now+3_000_000_000L)==123,"drag/keyboard jumps exactly and cancels easing");
        index.wheel(77,200,now+3_000_000_000L);
        check(index.step(20,now+3_016_000_000L)==20,"content shrink clamps target and displayed position");
        check(index.jump(-2,200)==0&&index.jump(240,200)==200,"navigation clamps");
        String g=Files.readString(Path.of("src/main/java/com/sss/cryptoeconomy/EcoGuideScreen.java"));
        String r=Files.readString(Path.of("src/main/java/com/sss/mining/RigScreen.java"));
        check(g.contains("SCROLL_BAR=EconomyScrollbar.WIDTH")&&g.contains("EconomyScrollbar.draw(g,SCROLL_PALETTE"),"same shop scrollbar painter");
        check(g.contains("indexScroll=indexMotion.step(maxIndex(),frame)")&&g.contains("articleScroll=articleMotion.step(maxArticle(),frame)"),"both views use displayed positions");
        check(g.contains("localY=(int)y-docTop()+articleScroll")&&g.contains("((int)y-indexTop+indexScroll)/ROW"),"render and click use same coordinate");
        check(g.contains("mouseY>=top+view")&&g.contains("g.enableScissor(start,indexTop,edge-SCROLL_BAR,indexTop+indexView())")&&g.contains("g.enableScissor(edge,top,end-SCROLL_BAR,top+docView())"),"scroll drag and content clips agree");
        check(g.contains("closeNavigation.requestClose(\"close\",this::onClose)")&&g.contains("closeNavigation.releaseClose(toolbarAt(x,y)==Tool.CLOSE)")&&g.contains("closeNavigation.closeNow(\"close\",this::onClose)")&&!g.contains("closeNavigation.rendered()")&&!g.contains("closeNavigation.tick()"),"guide releases synchronously and keyboard closes immediately");
        check(r.contains("upgradeCloseNavigation.requestClose(\"close\",this::upgradesOpen,this::sendUpgradeClose)")&&r.contains("upgradeCloseSent=true;movingWindow=false;request(2)")&&r.contains("!upgradesOpen()||upgradeCloseSent"),"popup request once, with existing server action");
        check(r.contains("if(closingUpgrade())return true;")&&r.contains("upgradeCloseNavigation.releaseClose(closeButton(x-leftPos-windowX,y-topPos-windowY))")&&r.contains("if(MenuCloseKeys.accept(key))closeUpgradeNow();")&&!r.contains("upgradeCloseNavigation.rendered()")&&!r.contains("upgradeCloseNavigation.tick()"),"modal press blocks input and closes synchronously on release or keyboard");
        check(g.contains("MenuCloseKeys.inventory(minecraft,")&&g.contains("inventory&&!focusedText")&&g.contains("if(searching){closeNavigation.cancel();toggleSearch();}else closeNow();")&&g.contains("MenuCloseKeys.accept(key)"),"guide remapped inventory key and Escape respect search focus and shared repeat guard");
        check(r.contains("inventory&&!focusedText")&&r.contains("if(escape&&MenuCloseKeys.accept(key))drop=false;")&&r.contains("if((escape||inventory&&!focusedText)&&!MenuCloseKeys.accept(key))return true;"),"rig dropdown and parent native close preserve priority and repeat guard");
        String p=Files.readString(Path.of("src/main/java/com/sss/mining/Profile.java"));
        check(p.contains("backNavigation.requestClose(\"back\",this::onClose)")&&p.contains("MenuCloseKeys.inventory(minecraft,")&&p.contains("if(MenuCloseKeys.accept(key))backNow();")&&p.contains("backNavigation.releaseClose(event.y()<height/2-72)")&&!p.contains("backNavigation.rendered()")&&!p.contains("backNavigation.tick()"),"profile keyboard and original header return immediately after gesture");
        System.out.println("GuideRigMotionTest PASS: "+cases+" checks");
    }
}
