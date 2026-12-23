package com.sss.cryptoeconomy;

import java.nio.file.Files;
import java.nio.file.Path;

/** Guard the render ordering against reintroducing a foreground-blurring background pass. */
public final class LaptopBackgroundOrderTest {
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    public static void main(String[] args) throws Exception {
        var root=Path.of("src/main/java/com/sss/cryptoeconomy");
        for (String file : new String[]{"LaptopScreen.java","LaptopShopScreen.java","MarketInterfaceScreen.java","MiningPayoutScreen.java"}) {
            String s=Files.readString(root.resolve(file));
            String draw=s.substring(s.indexOf("@Override public void render(GuiGraphics"));
            int blur=draw.indexOf("renderBlurredBackground(");
            int tint=draw.indexOf("EconomyStyle.worldBackdrop(");
            int foreground=draw.indexOf("super.render(");
            check(blur>=0&&blur<tint&&tint<foreground,file+" must blur before tint and foreground");
            check(draw.indexOf("renderBlurredBackground(",blur+1)<0,file+" duplicate blur");
            check(s.contains("void renderBackground(GuiGraphics g,int mx,int my,float partial) { renderBg(g,partial,mx,my); }"),file+" inherited background must draw only the normal container panel");
        }
        String editor=Files.readString(root.resolve("LaptopClientSettings.java"));
        check(editor.indexOf("super.renderBackground(g,x,y,partial)")<editor.indexOf("position.render(g)"),"editor background first");
        check(editor.contains("void renderBackground(GuiGraphics g, int x, int y, float partial) {}"),"editor suppresses second background pass");
        String guide=Files.readString(root.resolve("EcoGuideScreen.java"));
        check(!guide.contains("renderBlurredBackground(")&&!guide.contains("super.render("),"layered guide must not blur the UI underneath");
        System.out.println("PASS: four container backgrounds, single-pass position editor, unblurred layered guide");
    }
}
