package com.sss.cryptoeconomy.realty;

import java.nio.file.Files;
import java.nio.file.Path;

/** Native 26.3 world blur is submitted once, before the GUI, only in menu views. */
public final class RealtyBackgroundOrderTest {
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        Path root=Path.of("src/main/java/com/sss/cryptoeconomy/realty");
        for(String file:new String[]{"RealtyAccessScreen","RealtyCatalogScreen","RealtyMaterialsScreen","RealtyMissingMaterialsScreen","RealtyOrdersScreen","RealtyPlacementScreen"}){
            String s=Files.readString(root.resolve(file+".java"));
            int start=s.indexOf("@Override public void extractRenderState(GuiGraphicsExtractor");
            check(start>=0,file+" extraction entry point");
            String draw=s.substring(start);
            int blur=draw.indexOf("extractBlurredBackground(g)");
            check(blur>=0&&s.indexOf("extractBlurredBackground(g)")==start+blur&&draw.indexOf("extractBlurredBackground(g)",blur+1)<0,file+" exactly one explicit blur");
            check(s.contains("void extractBackground(GuiGraphicsExtractor g,int mx,int my,float partial) {}"),file+" no implicit second backdrop");
            if(file.equals("RealtyPlacementScreen")){
                check(draw.contains("if(selectingSpeed||reviewing)extractBlurredBackground(g);"),"only full-screen speed/review menus blur, not live placement");
                check(blur<draw.indexOf("drawSpeed(g)")&&blur<draw.indexOf("drawReview(g)")&&blur<draw.indexOf("drawCameraHint(g)"),"blur before both modal windows");
            }else{
                int backdrop=draw.indexOf(file.equals("RealtyMaterialsScreen")?"g.fill(0, 0, width, height":"EconomyStyle.worldBackdrop(g");
                check(backdrop>blur&&backdrop<draw.indexOf("EconomyStyle.window(g"),file+" blur precedes tint and window");
            }
        }
        System.out.println("PASS: six Realty screen classes; background-only blur, live placement clear.");
    }
}
