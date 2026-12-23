package com.sss.cryptoeconomy;

import java.nio.file.Path;
import javax.imageio.ImageIO;

public final class LaptopDisplayGeometryTest {
    public static void main(String[] args) throws Exception {
        check(LaptopDisplayGeometry.EDGE_X>LaptopDisplayGeometry.ICON_HALF, "icon fits horizontally");
        check(LaptopDisplayGeometry.EDGE_Y>LaptopDisplayGeometry.ICON_HALF, "icon fits vertically");
        check(LaptopDisplayGeometry.PANEL_Z<11.65f && LaptopDisplayGeometry.ICON_Z<LaptopDisplayGeometry.PANEL_Z,
                "screen, neutral fill and image occupy distinct depth planes");
        var root=Path.of("src/main/resources/assets");
        var apps=root.resolve("crypto_economy/textures/gui/laptop_apps");
        var games=root.resolve("gambling/textures/gui/game_cards");
        for(var name:new String[]{"exchange","gambling","mining_payouts","realty","shop"})
            artwork(apps.resolve(name+".png"),name.equals("realty"));
        for(var name:new String[]{"crash","roulette","upgrader","mines","cases","slots","lottery","plinko"})
            artwork(games.resolve(name+".png"),false);
        System.out.println("Physical laptop overlay: square, centered, bezel-safe artwork for all thirteen screens.");
    }

    private static void artwork(Path path,boolean centered) throws Exception {
        var image=ImageIO.read(path.toFile());
        check(image.getWidth()==256 && image.getHeight()==256, "icon texture is square: "+path);
        int left=256,top=256,right=-1,bottom=-1;
        for(int y=0;y<256;y++)for(int x=0;x<256;x++)if((image.getRGB(x,y)>>>24)>0){
            left=Math.min(left,x); top=Math.min(top,y); right=Math.max(right,x); bottom=Math.max(bottom,y);
        }
        check(right-left==bottom-top, "visible art is square: "+path);
        float startU=LaptopDisplayGeometry.U_MIN*256;
        float endU=LaptopDisplayGeometry.U_MAX*256;
        float startV=LaptopDisplayGeometry.vMin(centered)*256;
        float endV=LaptopDisplayGeometry.vMax(centered)*256;
        check(endU-startU==endV-startV, "no UV stretch: "+path);
        check(left-startU==endU-right-1 && top-startV==endV-bottom-1 && left-startU==top-startV,
                "equal padding in the square artwork crop: "+path);
    }

    private static void check(boolean condition,String message){
        if(!condition)throw new AssertionError(message);
    }
}
