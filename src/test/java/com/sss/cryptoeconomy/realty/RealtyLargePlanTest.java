package com.sss.cryptoeconomy.realty;

import java.lang.reflect.*;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Stress the same compact sort/price/publish input as the integrated confirmation, without touching a world. */
public final class RealtyLargePlanTest {
    private static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
    private static Field f(Class<?> c,String name)throws Exception{var v=c.getDeclaredField(name);v.setAccessible(true);return v;}
    private static Object newOne(Class<?> c,Object... args)throws Exception{var ctor=c.getDeclaredConstructors()[0];ctor.setAccessible(true);return ctor.newInstance(args);}
    public static void main(String[] args)throws Exception {
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        f(Bootstrap.class,"isBootstrapped").setBoolean(null,true); BuiltInRegistries.bootStrap();
        var stone=Blocks.STONE.defaultBlockState();var air=Blocks.AIR.defaultBlockState();var water=Blocks.WATER.defaultBlockState();
        var lava=Blocks.LAVA.defaultBlockState();
        int n=2_500_000;
        int mask=f(RealtyLargePreflight.class,"INDEX_MASK").getInt(null);
        int last=RealtyBuild.MAX_BLOCKS-1;
        long highIndexKey=(7L*(mask+1L))|last;
        check((highIndexKey&mask)==last,"packed sorting retains indexes up to the configured upper limit");
        var center=new BlockPos(-1,99,0);var range=new RealtyPlacementRange(center,200);
        var offer=(RealtyBuild.Offer)newOne(RealtyBuild.Offer.class,range,null,RealtyLimits.HARD,RealtyLabor.forOriginalBlocks(n),
                net.minecraft.world.phys.Vec3.atCenterOf(center));
        var cls=Class.forName(RealtyLargePreflight.class.getName()+"$Scan");
        var scanCtor=cls.getDeclaredConstructor(net.minecraft.server.level.ServerPlayer.class,RealtyBuild.Offer.class,
                BlockPos.class,List.class,boolean.class,boolean.class,boolean.class,List.class,
                java.util.function.BooleanSupplier.class,RealtyQuote.Quote.class);
        scanCtor.setAccessible(true);
        var legacyScan=scanCtor.newInstance(null,offer,center,List.of(),false,true,true,List.of(),
                (java.util.function.BooleanSupplier)()->true,null);
        check(f(cls,"laborRate").getLong(legacyScan)==900,"legacy rate remains separate");
        var currentCtor=cls.getDeclaredConstructor(net.minecraft.server.level.ServerPlayer.class,RealtyBuild.Offer.class,
                BlockPos.class,List.class,long.class,boolean.class,boolean.class,List.class,
                java.util.function.BooleanSupplier.class,RealtyQuote.Quote.class);
        currentCtor.setAccessible(true);
        long currentRate=RealtySpeed.VERY_FAST.cents();
        var scan=currentCtor.newInstance(null,offer,center,List.of(),currentRate,true,true,List.of(),
                (java.util.function.BooleanSupplier)()->true,null);
        var cells=(RealtyLargePreflight.Cells)f(cls,"cells").get(scan);
        var kind=cls.getDeclaredMethod("kind",BlockState.class);kind.setAccessible(true);
        var kinds=(Map<BlockState,Object>)f(cls,"kinds").get(scan);
        for(var state:List.of(stone,air,water,lava))kinds.put(state,kind.invoke(scan,state));
        var m=((Map<?,?>)f(cls,"materials").get(scan)).values().iterator().next();
        // One free water placement, one net-priced lava placement, one removal, remaining placements stone with a three-cent bundle remainder.
        int stoneCount=n-3;
        long lavaCents=RealtyQuote.lavaUnit((item,n1)->java.math.BigInteger.valueOf(item==net.minecraft.world.item.Items.LAVA_BUCKET?832:768)).longValueExact();
        f(cls,"lavaUnit").setLong(scan,lavaCents);
        f(m.getClass(),"unit").setLong(m,3);f(m.getClass(),"remainder").setLong(m,3);
        for(int i=n-1;i>=0;i--){
            BlockPos pos=center.offset(i%160-80,i/(160*140)-55,i/160%140-70);
            check(range.contains(pos),"generated test data must fit real radius");
            int key=RealtyLargePreflight.relativeKey(pos,center);
            cells.append(key,i==0?stone:air,i==0?air:i==1?water:i==2?lava:stone);
            if((i%100003)==0)check(cells.pos(key).equals(pos),"relative coordinates round trip");
        }
        var quote=new RealtyQuote.Quote(stoneCount*3L+3+lavaCents,currentRate*(n-1),n,List.of(),10,1,cells);
        check(quote.confirmedSite()==cells,"no per-cell SiteCell list copy in quote");
        var method=cls.getDeclaredMethod("makePlan",RealtyQuote.Quote.class);method.setAccessible(true);
        long now=System.nanoTime();var plan=((RealtyPackedPlan)method.invoke(scan,quote)).freeze();
        check(plan.size()==n && plan.get(0).after().isAir()&&plan.get(n-2).after()==water&&plan.get(n-1).after()==lava,"clear first, fluid last");
        check(plan.get(0).cost()==10 && plan.get(n-2).cost()==currentRate&&plan.get(n-1).cost()==currentRate+lavaCents,"per-kind costs and replacement");
        var totals=plan.aggregate(n,null,currentRate,false);
        check(totals.costs()==quote.baseTotal()&&totals.fees()==10 && totals.clears()==1,"conserved all cents");
        // Cost rounding's stable order is Y,Z,X independently from execution order crossing world coordinate zero.
        var first=center.offset(-77,-55,-70);int pricey=0;boolean firstExtra=false;
        for(int i=1;i<n-2;i++){var step=plan.get(i);check(plan.afterAt(i)==step.after(),"dictionary state matches the placement");if(step.cost()==currentRate+4){pricey++;firstExtra|=step.pos().equals(first);}else check(step.cost()==currentRate+3,"stone cents");}
        check(pricey==3&&firstExtra,"exact bundle remainder distributed deterministically");
        check(RealtyLargePreflight.large(25_000,1,true)&&!RealtyLargePreflight.large(25_000,1,false),"air scanning route");
        var ticket=Class.forName(RealtyLargePreflight.class.getName()+"$Ticket");
        var t=newOne(ticket);var close=ticket.getDeclaredMethod("close");close.setAccessible(true);close.invoke(t);
        var result=((java.util.concurrent.CompletableFuture<RealtyBuild.Result>)f(ticket,"result").get(t)).join();
        check(!result.accepted(),"cancelled in-flight completion resolves without funding");
        System.out.println("OK: 2,500,000 sorted and exactly costed operations, full signature, terrain-independent timing "
            +(System.nanoTime()-now)/1_000_000+" ms; no game world modified.");
    }
}