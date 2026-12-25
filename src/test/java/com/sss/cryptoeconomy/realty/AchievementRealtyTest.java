package com.sss.cryptoeconomy.realty;

import java.nio.file.Files;
import java.math.BigInteger;
import java.util.UUID;
import java.util.List;

public final class AchievementRealtyTest {
    private static void ok(boolean b,String why){if(!b)throw new AssertionError(why);}
    public static void main(String[] args)throws Exception{
        long[] rate={200,500,2500,6500,14000},normal={500,1500,3500,7500,15000};
        for(var mode:RealtySpeed.values()){
            ok(mode.cents(true)==rate[mode.ordinal()]&&mode.cents()==normal[mode.ordinal()],"exact rate");
            ok(mode.matchesFrozenRate(mode.cents(true)),"accepted stored perk rate");
        }
        var dir=Files.createTempDirectory("achievement-realty-");
        var a=UUID.randomUUID();var b=UUID.randomUUID();var id=UUID.randomUUID();
        try{
            var history=RealtyOrderHistory.open(dir,a);
            var order=new RealtyBuild.Order(id,"Completed","completed",1,1,100,100,0,2,100,0,0,-1,-1,0,0);
            history.record(order); history.record(order);
            ok(history.achievementTotals().completed()==1&&history.achievementTotals().spent().equals(BigInteger.valueOf(100)),"idempotent completed row");
            ok(RealtyOrderHistory.open(dir,b).achievementTotals().completed()==0,"isolated player");
            history.remove(id);history=RealtyOrderHistory.open(dir,a);
            ok(history.recent().isEmpty()&&history.achievementTotals().completed()==1&&history.achievementTotals().spent().equals(BigInteger.valueOf(100)),"deleting history does not erase earned progress");
            var bad=new RealtyBuild.Order(UUID.randomUUID(),"Cancelled","cancelled",0,1,100,0,100,3,100,0,0,-1,-1,0,0);
            history.record(bad);history=RealtyOrderHistory.open(dir,a);
            ok(history.achievementTotals().completed()==1&&history.achievementTotals().spent().equals(BigInteger.valueOf(100)),"cancelled never counted");
        }finally{try(var files=Files.list(dir)){for(var file:files.toList())Files.delete(file);}Files.delete(dir);}
        System.out.println("AchievementRealtyTest passed: 5 tariffs, frozen rates, same-owner replay, history removal and cancellation");
    }
}
