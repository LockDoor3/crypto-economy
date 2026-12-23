package com.sss.cryptoeconomy;

public final class LaptopDividerStyleTest {
    private static java.util.Random fixture(int roll, int style) {
        return new java.util.Random(0) {
            @Override public int nextInt(int bound) { return bound==100 ? roll : style; }
        };
    }

    public static void main(String[] args) throws Exception {
        var source = java.nio.file.Path.of("src/main/java/com/sss/cryptoeconomy");
        if (!java.nio.file.Files.readString(source.resolve("LaptopBlock.java")).contains("openLauncher(user,pos,true)")
                || !java.nio.file.Files.readString(source.resolve("LaptopMenu.java")).contains("openLauncher(player,pos,false)")
                || !java.nio.file.Files.readString(source.resolve("LaptopScreen.java")).contains(".onLaptopOpen(menu.startup,"))
            throw new AssertionError("only a direct laptop interaction triggers the startup roll");
        var mode=LaptopDividerStyle.THEME;
        for(var expected:new LaptopDividerStyle[]{LaptopDividerStyle.RGB,LaptopDividerStyle.WHITE,
                LaptopDividerStyle.EMBER,LaptopDividerStyle.THEME}){
            mode=mode.next();
            if(mode!=expected)throw new AssertionError("incorrect divider cycle");
        }
        for (int roll=0; roll<100; roll++) {
            for (int style=0; style<3; style++) {
                var random = fixture(roll, style);
                var expected = roll==0 ? LaptopDividerStyle.values()[style+1] : LaptopDividerStyle.THEME;
                if (LaptopDividerStyle.THEME.onLaptopOpen(true, random)!=expected)
                    throw new AssertionError("startup uses exactly one winning roll and only non-theme styles");
            }
        }
        for (var chosen : LaptopDividerStyle.values()) {
            if (chosen.onLaptopOpen(false, fixture(0,0))!=chosen ||
                    chosen!=LaptopDividerStyle.THEME && chosen.onLaptopOpen(true,fixture(0,0))!=chosen)
                throw new AssertionError("returning from apps or using a saved style must not reroll");
        }
        for(int w=68;w<=450;w++){
            var bounds=LaptopDividerStyle.Band.of(14,w,10,26,34);
            int center=14+w/2;
            if(bounds==null||!bounds.contains(center,30)||bounds.contains(center,26)
                    ||bounds.contains(bounds.left()+bounds.span(),30)||bounds.contains(center,34))
                throw new AssertionError("divider hit area escaped the visible line or touched an app");
        }
        if(LaptopDividerStyle.Band.of(0,200,10,30,35)!=null)throw new AssertionError("hidden divider must not accept clicks");
        if(LaptopDividerStyle.edgeFade(0)!=0||LaptopDividerStyle.edgeFade(1)!=0
                ||LaptopDividerStyle.edgeFade(.5f)!=1||LaptopDividerStyle.edgeFade(.1f)<=0
                ||Math.abs(LaptopDividerStyle.edgeFade(.1f)-LaptopDividerStyle.edgeFade(.9f))>.0001f)
            throw new AssertionError("RGB fade must taper symmetrically to transparent edges");
        if(LaptopDividerStyle.highlight(100,100,24,.5f)!=1||LaptopDividerStyle.highlight(76,100,24,.5f)!=0)
            throw new AssertionError("RGB shine must have a soft localized peak");
        System.out.println("Launcher divider: four-stage cycle, exact hit box and soft RGB taper passed.");
    }
}
