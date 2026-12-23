package com.sss.cryptoeconomy;

public final class LaptopDisplayAppTest {
    public static void main(String[] args) throws Exception {
        var games = new LaptopDisplayApp[]{LaptopDisplayApp.GAMBLING, LaptopDisplayApp.CRASH,
                LaptopDisplayApp.ROULETTE, LaptopDisplayApp.UPGRADER, LaptopDisplayApp.MINES,
                LaptopDisplayApp.CASES, LaptopDisplayApp.SLOTS, LaptopDisplayApp.LOTTERY, LaptopDisplayApp.PLINKO};
        for(int i=0;i<games.length;i++){
            int action=LaptopDisplayApp.gameButton(i);
            check(action!=LaptopOrigin.HOME_BUTTON&&LaptopDisplayApp.forGameButton(action)==games[i],"game mapping "+i);
        }
        for(int section:new int[]{-1,9,10,11,Integer.MAX_VALUE})
            check(LaptopDisplayApp.forGameButton(LaptopDisplayApp.gameButton(section))==LaptopDisplayApp.GAMBLING,"non-game fallback");
        for(int invalid:new int[]{-1,1,63,73,107,255})
            check(LaptopDisplayApp.forGameButton(invalid)==null,"reject unrelated menu actions");
        check(LaptopDisplayApp.read(null)==LaptopDisplayApp.DESKTOP&&LaptopDisplayApp.read("future")==LaptopDisplayApp.DESKTOP,"safe old/update fallback");
        for(var app:LaptopDisplayApp.values())check(LaptopDisplayApp.read(app.name())==app,"sync key");
        System.out.println("Laptop display app and eight game routes passed.");
    }
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
}
