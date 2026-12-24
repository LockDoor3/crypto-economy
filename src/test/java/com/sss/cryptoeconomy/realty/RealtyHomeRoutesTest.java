package com.sss.cryptoeconomy.realty;

import java.nio.file.Files;
import java.nio.file.Path;

/** Checks both close targets without depending on the Minecraft client or changing a saved world. */
public final class RealtyHomeRoutesTest {
    public static void main(String[] args) throws Exception {
        String catalog=source("RealtyCatalogScreen"), access=source("RealtyAccessScreen"),
                orders=source("RealtyOrdersScreen"), materials=source("RealtyMaterialsScreen"),
                placement=source("RealtyPlacementScreen"), missing=source("RealtyMissingMaterialsScreen"),
                home=source("RealtyHome");
        check(catalog,"@Override public void onClose() {", "menuNavigation.cancel(); returnHome();", "menuNavigation.request(\"close\",this::returnHome)","RealtyHome.attached(client,back)",
                "detached.reopenAfterRealty(player)");
        check(access,"if(!confirming)RealtyHome.attached(minecraft,laptop)","b->menuNavigation.request(\"close\",()->!confirming,this::onClose)");
        check(orders,"if (speedDialog) dismissSpeedDialog()","else if (deleteDialog) dismissDeleteDialog()",
                "else if (confirm) leaveDetails()","else returnHome()","if (cancelling || changingPause",
                "button -> queueOrderNavigation(\"close\",this::onClose)", "menuNavigation.cancel();");
        check(materials,"b -> menuNavigation.request(\"back\",this::backToMaterialsParent)","b -> menuNavigation.request(\"close\",this::onClose)","menuNavigation.cancel();",
                "if (back instanceof RealtyPlacementScreen) { minecraft.setScreen(back); }","orders.returnHome()");
        if(materials.contains("placement.returnHome()"))
            throw new AssertionError("Placement materials must return to the same parent, not end the offer");
        if(placement.contains("EconomyStyle.headerClose")||placement.contains("b->onClose()"))
            throw new AssertionError("Placement should not have a duplicate header close button");
        check(placement,"this::backToCatalog","this::openMaterials","this::requestBuild","if(reviewing){leaveReview();return;}",
                "if(selectingSpeed){chooseSpeed(speed);return;}",
                "boolean canReturn=!movedDuringLook&&insidePreviewTravel()","if(canReturn&&catalog instanceof RealtyCatalogScreen browser)browser.returnHome()");
        check(missing,"if(!applying&&minecraft!=null){++generation;loading=false;minecraft.setScreen(parent);}");
        check(home,"viewer.containerMenu.containerId==menuId","LaptopOrigin.captureRealty(viewer)!=null","player.containerMenu==access.getMenu()","client.screen!=leaving");
        System.out.println("Realty close routes, modal cancellation and detached-origin safeguards passed.");
    }
    private static String source(String name) throws Exception {
        return Files.readString(Path.of("src/main/java/com/sss/cryptoeconomy/realty/"+name+".java"));
    }
    private static void check(String file,String... anchors) {
        for(var anchor:anchors)if(!file.contains(anchor))throw new AssertionError("Missing route: "+anchor);
    }
}
