package com.sss.cryptoeconomy;

/** Local decoration of the launcher; never changes the selected app theme. */
enum LaptopDividerStyle {
    THEME, RGB, WHITE, EMBER;
    LaptopDividerStyle next(){
        return switch(this){
            case THEME -> RGB;
            case RGB -> WHITE;
            case WHITE -> EMBER;
            case EMBER -> THEME;
        };
    }

    LaptopDividerStyle onLaptopOpen(boolean startup, java.util.random.RandomGenerator random) {
        if (this != THEME || !startup || random.nextInt(100) != 0) return this;
        return switch (random.nextInt(3)) {
            case 0 -> RGB;
            case 1 -> WHITE;
            default -> EMBER;
        };
    }

    static float edgeFade(float fraction){
        return smooth(Math.min(fraction,1-fraction)*4.5f);
    }

    static float highlight(float pixel,int peak,int radius,float phase){
        return smooth(1-Math.abs(pixel-peak)/radius)*(float)Math.sin(Math.PI*phase);
    }

    private static float smooth(float value){
        float t=Math.max(0,Math.min(1,value));
        return t*t*(3-2*t);
    }

    record Band(int left,int y,int span,int subtitleBottom,int tilesTop){
        static Band of(int panelX,int panelWidth,int pad,int subtitleBottom,int tilesTop){
            int span=Math.min(280,panelWidth-2*pad-12);
            if(tilesTop-subtitleBottom<7||span<36)return null;
            return new Band(panelX+(panelWidth-span)/2,(subtitleBottom+tilesTop)/2,span,subtitleBottom,tilesTop);
        }

        boolean contains(double x,double y){
            return x>=left&&x<left+span&&y>=Math.max(subtitleBottom,this.y-3)
                    &&y<Math.min(tilesTop,this.y+3);
        }
    }
}
