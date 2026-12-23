package com.sss.cryptoexchange.client;

import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

public final class IconMenuScaleTest {
    public static void main(String[] args) throws Exception {
        int green=0xff00ff00, clearRed=0x00ff0000;
        int[] source={green,green,green,green, green,green,green,green, clearRed,clearRed,clearRed,clearRed, clearRed,clearRed,clearRed,clearRed};
        int[] scaled=IconCoverage.scaleMenu(source,4,256);
        require(scaled[95*256+128]==green,"flat interior is unchanged");
        int edge=scaled[128*256+128];
        require((edge>>>24)>0&&(edge>>>24)<255&&(edge&0xffffff)==0xff00,"edge has coverage without a dark/red halo");
        int count=0;
        for(String dir:new String[]{"gambling/textures/gui/game_cards","crypto_economy/textures/gui/laptop_apps"}){
            try(var paths=Files.list(Path.of("src/main/resources/assets",dir))){
                for(var file:paths.filter(path->path.toString().endsWith(".png")).toList()){
                    var image=ImageIO.read(file.toFile());
                    int n=image.getWidth();
                    require(n==256&&n==image.getHeight(),"packaged 256x256 source "+file);
                    int[] in=image.getRGB(0,0,n,n,null,0,n);
                    int[] out=IconCoverage.scaleMenu(in,n,256);
                    long sourceCoverage=0, scaledCoverage=0;
                    for(int i:in) sourceCoverage+=i>>>24;
                    for(int i:out) scaledCoverage+=i>>>24;
                    double ratio=(scaledCoverage/(256d*256))/(sourceCoverage/(double)(n*n));
                    require(Math.abs(ratio-1)<.03,"same icon coverage "+file);
                    require(out.length==256*256,"new texture resolution");
                    count++;
                }
            }
        }
        var app=Path.of("src/main/resources/assets/crypto_economy/textures/gui/laptop_apps");
        int[] home=ImageIO.read(app.resolve("realty.png").toFile()).getRGB(0,0,256,256,null,0,256);
        int[] exchange=ImageIO.read(app.resolve("exchange.png").toFile()).getRGB(0,0,256,256,null,0,256);
        int[] aligned=IconCoverage.alignAppFrame(home,exchange,256);
        for(int i=0;i<aligned.length;i++)require((aligned[i]>>>24)==(exchange[i]>>>24),"shared rounded frame");
        for(int y=62;y<192;y++)for(int x=62;x<192;x++)
            require((aligned[y*256+x]&0xffffff)==(home[(y+4)*256+x]&0xffffff),"house art preserved and centered");
        require(count==13,"eight modes and five apps");
        System.out.println("13 icons at 256x256: coverage, color and silhouette checks passed.");
    }
    private static void require(boolean value,String what){
        if(!value)throw new AssertionError(what);
    }
}

