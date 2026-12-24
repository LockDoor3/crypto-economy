package com.sss.cryptoeconomy;

import java.nio.file.Files;
import java.nio.file.Path;

/** Guard the render ordering against reintroducing a foreground-blurring background pass. */
public final class LaptopBackgroundOrderTest {
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    public static void main(String[] args) throws Exception {
        var root=Path.of("src/main/java/com/sss/cryptoeconomy");
        for(String file:new String[]{"LaptopScreen.java","LaptopShopScreen.java","MarketInterfaceScreen.java","MiningPayoutScreen.java"}){
            String s=Files.readString(root.resolve(file));
            String draw=s.substring(s.indexOf("@Override public void extractRenderState(GuiGraphicsExtractor"));
            int blur=draw.indexOf("extractBlurredBackground(g)"),tint=draw.indexOf("EconomyStyle.worldBackdrop("),panel=draw.indexOf("renderBg(g,"),foreground=draw.indexOf("super.extractRenderState(");
            check(blur>=0&&blur<tint&&tint<panel&&panel<foreground,file+" must submit blur before tint, panel, and foreground");
            check(draw.indexOf("extractBlurredBackground(g)",blur+1)<0,file+" duplicate blur");
            check(s.contains("void extractBackground(GuiGraphicsExtractor g,int mx,int my,float partial) {}"),file+" wrapper background must not submit an earlier panel");
        }
        String editor=Files.readString(root.resolve("LaptopClientSettings.java"));
        check(editor.indexOf("g.fill(0, 0, width, height")<editor.indexOf("position.render(g)")&&editor.indexOf("position.render(g)")<editor.indexOf("super.extractRenderState(g, x, y, partial)"),"editor background first");
        check(editor.contains("void extractBackground(GuiGraphicsExtractor g, int x, int y, float partial) {}"),"editor suppresses second background pass");
        String guide=Files.readString(root.resolve("EcoGuideScreen.java"));
        check(!guide.contains("extractBlurredBackground(")&&!guide.contains("super.extractRenderState("),"layered guide must not blur the UI underneath");
        System.out.println("PASS: four container backgrounds, single-pass position editor, unblurred layered guide");
    }
}
