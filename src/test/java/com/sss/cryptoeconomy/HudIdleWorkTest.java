package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.client.BalanceMotion;
import java.math.BigDecimal;

public final class HudIdleWorkTest {
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
    public static void main(String[] args) {
        HudWorkBudget budget=new HudWorkBudget();
        int hidden=0, shown=0;
        for(int tick=0;tick<1200;tick++) if(budget.poll(false)) hidden++;
        check(hidden==0,"hidden HUD must not poll");
        for(int tick=0;tick<1200;tick++) if(budget.poll(true)) shown++;
        check(shown==60,"visible HUD still polls once every 20 ticks");
        check(budget.poll(true),"next visible request at tick 1200");
        check(!budget.poll(false)&&!budget.poll(true),"rapid F1 toggle must not bypass normal interval");
        for(int tick=0;tick<25;tick++) check(!budget.poll(false),"nothing while hidden");
        check(budget.poll(true),"a due sample is requested on first visible tick");
        budget.reset();check(budget.poll(true),"new connection samples immediately");

        budget.received();
        for(int tick=0;tick<1200;tick++)check(!budget.poll(true),"no polls once subscribed");
        budget.reset();check(budget.poll(true),"fresh subscription after disconnect");
        HudWorkBudget.LayoutCache<Object> cache=new HudWorkBudget.LayoutCache<>();
        BalanceMotion motion=new BalanceMotion();
        var font=new Object();var language=new Object();
        motion.accept(new BigDecimal("1234.56"),0);
        BigDecimal settled=motion.amountAt(300);
        int layouts=0;
        for(int frame=0;frame<10800;frame++){
            if(frame%180==0)motion.accept(new BigDecimal("1234.56"),300+frame);
            BigDecimal amount=motion.amountAt(300+frame);
            check(amount==settled,"settled amount does not allocate per frame or identical packet");
            if(cache.get(amount,font,language,960,540,5,5,0)==null){
                layouts++;
                cache.put(new Object(),amount,font,language,960,540,5,5,0);
            }
        }
        check(layouts==1,"one layout in 10800 identical frames");
        check(cache.get(settled,font,new Object(),960,540,5,5,0)==null,"language");
        check(cache.get(settled,new Object(),language,960,540,5,5,0)==null,"font");
        check(cache.get(settled,font,language,960,540,5,5,1)==null,"style");
        check(cache.get(settled,font,language,960,540,5,5,2)==null,"Unicode font option");
        check(cache.get(settled,font,language,959,540,5,5,0)==null,"viewport");
        check(cache.get(settled,font,language,960,540,6,5,0)==null,"drag");
        motion.accept(new BigDecimal("1334.56"),12000);
        BigDecimal mid=motion.amountAt(12130);
        check(mid.compareTo(settled)>0&&mid.compareTo(new BigDecimal("1334.56"))<0,"changes continue to animate");
        check(cache.get(mid,font,language,960,540,5,5,0)==null,"invalidate on animated cents");
        check(motion.amountAt(12260).equals(new BigDecimal("1334.56")),"destination unchanged");
        cache.clear();
        check(cache.get(settled,font,language,960,540,5,5,0)==null,"resource reload");
        motion.accept(null,12500);
        check(motion.amountAt(12500)==null,"no stale value on reconnect");
        System.out.println("HUD budget: 10800 unchanged frames -> 1 layout; 1200 ticks -> 0 hidden requests / 0 steady-state requests once subscribed; invalidation and animation passed.");
    }
}
