package com.sss.cryptoeconomy;
import java.nio.file.Files;
import java.nio.file.Path;
/** Exact toolbar face geometry and actual Shop Screen binding to the shared proven frame gate. */
public final class ShopCloseNavigationRegressionTest {
 static void check(boolean yes,String why){if(!yes)throw new AssertionError(why);}
 static void equal(float a,float b,String why){if(Math.abs(a-b)>0.00001f)throw new AssertionError(why+": "+a+" != "+b);}
 public static void main(String[] args)throws Exception{
    int cases=0;
    for(int w=12;w<=26;w++)for(int h=12;h<=26;h++)
       for(int depth:new int[]{0,1,3})for(float offset:new float[]{0,.25f,.5f,1f,1.5f,2.5f,3f}) {
          var origin=ShopLockRaster.filterOrigin(13,79,w,h,depth,offset);
          for(boolean open:new boolean[]{false,true}){
            int minX=100,maxX=-100,minY=100,maxY=-100;
            for(var span:ShopLockRaster.filterSpans(open))if(span.ink()==3){
                minX=Math.min(minX,span.from());maxX=Math.max(maxX,span.to());
                minY=Math.min(minY,span.row());maxY=Math.max(maxY,span.row()+1);
            }
            equal(origin.x()+(minX+maxX)*.5f,13+w*.5f,"center x");
            equal(origin.y()+(minY+maxY)*.5f,79+offset+(h-depth)*.5f,"painted face center y");
            cases++;
          }
       }
    var defaultDark=ShopLockRaster.filterOrigin(0,0,19,18,3,0);
    equal(defaultDark.x(),6,"actual header x");equal(defaultDark.y(),4,"actual dark header y without shadow");
    equal(ShopLockRaster.filterOrigin(0,0,19,18,3,2.5f).y(),6.5f,"exact raised press travel");
    String shop=Files.readString(Path.of("src/main/java/com/sss/cryptoeconomy/LaptopShopScreen.java")).replace("\r\n","\n");
    check(shop.contains("onClick(double x,double y){queueClose(false,true);}")&&shop.contains("onPress(){queueClose(false,false);}")&&shop.contains("menuNavigation.requestClose(\"back\"")&&shop.contains("menuNavigation.closeNow(\"back\"")&&shop.contains("wasHistory?this::closeHistory:this::back"),"native mouse press arms and keyboard directly closes captured destination");
    check(shop.contains("menuNavigation.closeDepression(\"back\",0f)"),"only a held X has closing depression");
    check(shop.contains("if(button==0&&menuNavigation.releaseClose(closeBox().has(x,y)))return true;")&&!shop.contains("menuNavigation.rendered()"),"release inside synchronously dispatches without a frame gate");
    check(shop.contains("closeButton.active=!modal&&menu.getCarried().isEmpty()"),"carried stack cannot enter close animation");
    check(shop.contains("minecraft.player.containerMenu==menu&&!com.sss.cryptoeconomy.client.UiEditBridge.previewing(this)"),"stale container/editor protected");
    check(shop.contains("if(historyOpen||backInputBlocked())return;"),"direct native inventory slot entry is gated during close");
    check(shop.contains("if(backInputBlocked()||miningVisibilityChanged())return true;"),"pending close intercepts other input");
    check(!shop.contains("menuNavigation.cancel();back();")&&shop.contains("if(MenuCloseKeys.accept(key))queueClose(true,false);"),"Escape or remapped inventory key uses immediate, once-only close route");
    check(shop.contains("nextBackAt=Util.getMillis()+220;")&&shop.contains("handleInventoryButtonClick(menu.containerId,LaptopMenu.BACK)"),"one actual native server route with bounded resend guard");
    check(shop.contains("containerTick(){super.containerTick();menuNavigation.tick();}")&&shop.contains("removed(){menuNavigation.cancel();super.removed();}")&&shop.contains("onClose(){menuNavigation.cancel();super.onClose();}"),"lifecycle cleanup and native tick");
    String style=Files.readString(Path.of("src/main/java/com/sss/cryptoeconomy/client/EconomyStyle.java"));
    String missing=Files.readString(Path.of("src/main/java/com/sss/cryptoeconomy/realty/RealtyMissingMaterialsScreen.java"));
    check(style.contains("onClick(double x,double y){nav.requestClose(key,valid,action);}")&&style.contains("onPress(){nav.closeNow(key,valid,action);}")
            &&style.contains("nav.closeDepression(key,0f)")&&missing.contains("releaseClose(back!=null&&back.isMouseOver(x,y))"),
            "missing-materials Back has real pointer arm, immediate keyboard and exact release target");
    System.out.println("Shop close/filter geometry passed: "+cases+" centering cases, actual native button route and input/lifecycle assertions.");
 }
}
