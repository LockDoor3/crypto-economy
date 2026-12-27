package com.sss.cryptoeconomy;

import java.nio.file.Path;
import javax.imageio.ImageIO;

public final class LaptopDisplayGeometryTest {
    public static void main(String[] args) throws Exception {
        check(LaptopDisplayGeometry.EDGE_X>LaptopDisplayGeometry.ICON_HALF, "icon fits horizontally");
        check(LaptopDisplayGeometry.EDGE_Y>LaptopDisplayGeometry.ICON_HALF, "icon fits vertically");
        check(LaptopDisplayGeometry.SCREEN_Z-LaptopDisplayGeometry.PANEL_Z>=.1f
                && LaptopDisplayGeometry.PANEL_Z-LaptopDisplayGeometry.ICON_Z>=.1f
                && LaptopDisplayGeometry.BAR_Z==LaptopDisplayGeometry.ICON_Z,
                "screen, neutral fill and foreground have robust distinct depth planes");
        for(int i=0;i<=1000;i++){
            float p=i/1000f;
            float on=LaptopDisplayGeometry.barSplit(p,false),off=LaptopDisplayGeometry.barSplit(p,true);
            check(on>=LaptopDisplayGeometry.BAR_LEFT && on<=LaptopDisplayGeometry.BAR_RIGHT,"boot split bounded");
            check(off>=LaptopDisplayGeometry.BAR_LEFT && off<=LaptopDisplayGeometry.BAR_RIGHT,"shutdown split bounded");
            if(i>0){
                check(on>=LaptopDisplayGeometry.barSplit((i-1)/1000f,false),"boot monotonic");
                check(off<=LaptopDisplayGeometry.barSplit((i-1)/1000f,true),"shutdown monotonic");
            }
        }
        check(LaptopDisplayGeometry.barSplit(0,false)==LaptopDisplayGeometry.BAR_LEFT
                && LaptopDisplayGeometry.barSplit(1,false)==LaptopDisplayGeometry.BAR_RIGHT
                && LaptopDisplayGeometry.barSplit(0,true)==LaptopDisplayGeometry.BAR_RIGHT
                && LaptopDisplayGeometry.barSplit(1,true)==LaptopDisplayGeometry.BAR_LEFT,"exact non-overlapping endpoints");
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
