package com.sss.cryptoeconomy.realty;

import java.nio.file.Files;
import java.nio.file.Path;

/** Forge's native mouse press calls onClick; keyboard activation calls onPress. */
public final class RealtyCloseInputWiringTest {
    private static int checks;
    private static void check(boolean value,String reason){checks++;if(!value)throw new AssertionError(reason);}
    private static String source(String name)throws Exception {
        return Files.readString(Path.of("src/main/java/com/sss/cryptoeconomy/realty/"+name+".java"));
    }
    public static void main(String[] args)throws Exception {
        String[] header={"RealtyAccessScreen","RealtyCatalogScreen","RealtyMaterialsScreen","RealtyOrdersScreen"};
        for(String name:header){
            String s=source(name);
            check(s.contains("MenuCloseKeys.pointerHeld(minecraft)"),name+" injects physical pointer state into pure controller");
            check(s.contains("onClick(double x,double y){")&&s.contains("onPress(){menuNavigation.closeNow(\"close\""),name+" mouse and keyboard enter distinct native methods");
            check(s.contains("menuNavigation.releaseClose(")&&s.contains("isMouseOver("),name+" synchronous release checks actual widget bounds");
            check(s.contains("MenuCloseKeys.inventory(minecraft,key,scan)")&&s.contains("MenuCloseKeys.textFocused(this)"),name+" remapped key and text focus");
            int keyboard=s.indexOf("public boolean keyPressed(");int immediate=s.indexOf("menuNavigation.closeNow(\"close\"",keyboard);int blocked=s.indexOf("if(menuNavigation.pressed(\"close\"))return true;",keyboard);
            check(keyboard>=0&&immediate>keyboard&&blocked>immediate,name+" keyboard close is not blocked by held X");
        }
        String access=source("RealtyAccessScreen"),orders=source("RealtyOrdersScreen"),catalog=source("RealtyCatalogScreen");
        check(access.contains("requestClose(\"close\",()->!confirming")&&access.contains("closeNow(\"close\",()->!confirming"),"pending confirmation remains protected");
        check(orders.contains("queueOrderNavigation(\"close\",RealtyOrdersScreen.this::onClose)")&&orders.contains("closeNow(\"close\",()->!cancelling&&!changingPause"),"order selection and irreversible operations guarded");
        check(catalog.contains("headerCloseButton=addRenderableWidget(close)")&&catalog.contains("headerCloseButton=null"),"reinit registers correct current close button");
        String missing=source("RealtyMissingMaterialsScreen");
        check(missing.contains("EconomyStyle.closeNavigationWidget(")&&missing.contains("menuNavigation,\"back\",()->!applying,this::onClose"),"missing-material back uses same native shared widget and guard");
        check(missing.contains("releaseClose(back!=null&&back.isMouseOver(x,y))")&&missing.contains("closeNow(\"back\",()->!applying,this::onClose)"),"back release and keyboard immediate with applying guard");
        String placement=source("RealtyPlacementScreen");
        check(placement.contains("MenuCloseKeys.pointerHeld(minecraft)")&&placement.contains("if(lookWindow!=0)")&&placement.contains("finishLook();"),"placement camera/look route unchanged");
        String theme=Files.readString(Path.of("src/main/java/com/sss/cryptoeconomy/client/EconomyStyle.java"));
        int widget=theme.indexOf("closeNavigationWidget(");
        check(widget>=0,"shared back widget exists");
        String factory=theme.substring(widget,Math.min(theme.length(),widget+3500));
        check(factory.contains("onClick(double")&&factory.contains("requestClose(")&&factory.contains("onPress()")&&factory.contains("closeNow("),"shared back widget has real native mouse and key routing, not empty callback");
        System.out.println("RealtyCloseInputWiringTest PASS: "+checks+" checks; native mouse release, immediate keyboard, guarded dialogs and camera look.");
    }
}
