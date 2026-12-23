package com.sss.cryptoeconomy.realty;

public final class RealtyRefundTest {
    public static void main(String[] args) throws Exception {
        checkPlacementRange();
        checkHistoryEviction();
        long[] frozen={250_000,750_000,3_000_000,1_000_000};
        long total=RealtyBuild.consumedCents(frozen,4);
        long spent=RealtyBuild.consumedCents(frozen,2);
        check(total==5_000_000,"charged amount");
        var windmill = RealtyLabor.forOriginalBlocks(806);
        check(806 * windmill.centsPerBlock(false)==80_600,"windmill ordinary labor rate");
        check(806 * windmill.centsPerBlock(true)==403_000,"windmill fast labor unchanged");
        check(spent==1_000_000,"spent on installed materials and work");
        check(total-spent==4_000_000,"partial refund");
        check(RealtyBuild.consumedCents(frozen,0)==0,"nothing placed");
        check(total-RealtyBuild.consumedCents(frozen,4)==0,"completed gets no refund");
        check(RealtyBuild.FullAction.at(true,true,false)==RealtyBuild.FullAction.NONE,"air variants skip");
        check(RealtyBuild.FullAction.at(false,false,true)==RealtyBuild.FullAction.NONE,"matching solid skips");
        check(RealtyBuild.FullAction.at(true,false,false)==RealtyBuild.FullAction.PLACE,"bare placement");
        check(RealtyBuild.FullAction.at(false,true,false).removesBlock(),"clear costs a break");
        check(RealtyBuild.FullAction.at(false,false,false).removesBlock(),"overwrite costs one break");
        check(!RealtyBuild.FullAction.at(true,false,false).removesBlock(),"placement on air is not a break");
        for (boolean fast : new boolean[]{false,true}) {
            long rate=windmill.centsPerBlock(fast);
            // 2 clear-to-air, 1 overwrite, 1 ordinary placement. Three removals, two items and two labor charges.
            var priced=new RealtyQuote.Quote(35,rate*2,2,java.util.List.of());
            var full=RealtyQuote.fullQuote(priced,2,3,java.util.List.of());
            check(full.blocks()==4 && full.cleared()==2 && full.replacement()==30,"only changed blocks billed");
            check(full.total()==35+rate*2+30 && full.labor()==rate*2,"no material/labor for clearing air");
            var airOnly=RealtyQuote.fullQuote(new RealtyQuote.Quote(0,0,0,java.util.List.of()),2,2,java.util.List.of());
            check(airOnly.blocks()==2 && airOnly.total()==20 && airOnly.labor()==0,"standalone clearing price");
        }
        check(!RealtyQuote.fullQuote(new RealtyQuote.Quote(Long.MAX_VALUE,0,1,java.util.List.of()),0,1,java.util.List.of())
                .unavailable().isEmpty(),"over-limit replacement quote rejected without wraparound");
        var tmp=java.nio.file.Files.createTempDirectory("realty-full-history-");
        var owner=java.util.UUID.randomUUID();
        try {
            var history=RealtyOrderHistory.open(tmp,owner);
            // 2 clears (10+10), one overwrite (10+50+15), one placement (50+20):
            // cancelled after both clears and overwrite: 95 cents consumed, 70 refunded.
            var order=new RealtyBuild.Order(java.util.UUID.randomUUID(),"test","cancelled",3,4,165,95,70,
                    1,50,2,2,30,30);
            history.record(order);
            history.record(order);
            var done=RealtyOrderHistory.open(tmp,owner).find(order.id());
            check(done.equals(order) && done.plannedReplacement()==30 && done.spentReplacement()==30,"stored replacement breakdown");
            check(done.plannedLabor()==100 && done.spentLabor()==50,"clears omitted from normal labor");
            var labels=new java.util.HashMap<java.util.UUID,com.sss.cryptoexchange.economy.RealtyWallet.HistoryBuilding>();
            RealtyBuild.rememberHistoryBuilding(labels,owner,done,false);
            check(labels.size()==1,"ongoing job carries no provisional refund name");
            RealtyBuild.rememberHistoryBuilding(labels,owner,done,true);
            var debit=java.util.UUID.nameUUIDFromBytes(("crypto_economy:realty:debit:"+done.id())
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            var credit=java.util.UUID.nameUUIDFromBytes(("crypto_economy:realty:refund:"+done.id())
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            var purchase=labels.get(com.sss.cryptoexchange.economy.RealtyWallet.historyId(owner,debit));
            var refundLabel=labels.get(com.sss.cryptoexchange.economy.RealtyWallet.historyId(owner,credit));
            check(labels.size()==2 && "test".equals(purchase.name()) && purchase.purchase() && purchase.cents()==165,
                    "named durable purchase matches existing game-wallet receipt");
            check("test".equals(refundLabel.name()) && !refundLabel.purchase() && refundLabel.cents()==70,
                    "named durable refund matches existing game-wallet receipt");

            var partial=new RealtyBuild.Order(java.util.UUID.randomUUID(),"test","cancelled",1,4,165,10,155,
                    2,50,2,1,30,10);
            var adjustment = new RealtyBuild.HistorySpeed(java.util.UUID.nameUUIDFromBytes(new byte[]{1,2,3}),
                    -350, RealtySpeed.FAST, RealtySpeed.NORMAL);
            history.record(partial, null, java.util.List.of(adjustment));
            var reopened=RealtyOrderHistory.open(tmp,owner);
            check(reopened.speedHistory(partial.id()).equals(java.util.List.of(adjustment)), "display-only speed refund survives terminal reload");
            check(reopened.speedHistory(order.id()).isEmpty(), "older rows never invent an adjustment");
            var partialReload=reopened.find(partial.id());
            check(partialReload.spentLabor()==0 && partialReload.plannedReplacement()-partialReload.spentReplacement()==20,
                    "unperformed removals are refunded in exact remainder");
            var only=new RealtyBuild.Order(java.util.UUID.randomUUID(),"only air","completed",2,2,20,20,0,
                    3,500,2,2,20,20);
            history.record(only);
            check(RealtyOrderHistory.open(tmp,owner).find(only.id()).spentLabor()==0,"air-only fast has no placement charge");
            var old=new RealtyBuild.Order(java.util.UUID.randomUUID(),"old","completed",1,1,123,123,0,
                    4,-1,0,0,-1,-1);
            history.record(old);
            check(RealtyOrderHistory.open(tmp,owner).find(old.id()).equals(old),"legacy history without rates or breakdown");
        } finally {
            java.nio.file.Files.deleteIfExists(tmp.resolve(owner+".dat"));
            java.nio.file.Files.deleteIfExists(tmp);
        }
        for (boolean replace : new boolean[]{false,true}) {
            for (boolean storage : new boolean[]{false,true}) {
                for (boolean protectedBlock : new boolean[]{false,true}) {
                    String reason=RealtyBuild.occupiedReason(replace,storage,protectedBlock);
                    check((reason==null)==(replace && !storage && !protectedBlock),"diagnosis must not relax protection");
                    if (storage) check("storage_or_device".equals(reason),"identify storage even with replacement off");
                    else if (protectedBlock) check("protected_block".equals(reason),"identify protected block");
                    else if (!replace) check("occupied".equals(reason),"non-protected terrain needs replacement enabled");
                }
            }
        }
        var blocked=RealtyBuild.preflight(null,null,null,java.util.List.of(),RealtySpeed.NORMAL,false,false,java.util.List.of());
        check(blocked.blocked() && "unavailable".equals(blocked.error()),"legacy preflight rejection");
        check(blocked.quote().total()==0 && blocked.blocker().pos()==null && blocked.blocker().block()==null,
                "no access means no price lookup or invented block");
        check(blocked.blocker().equals(RealtyBuild.siteBlocker(null,null,null,java.util.List.of(),false,false,java.util.List.of())),
                "fast diagnostic agrees with quoted preflight");
        var mutable=new net.minecraft.core.BlockPos.MutableBlockPos(1,2,3);
        var pin=new RealtyBuild.Blocker("unloaded",mutable,null);
        mutable.set(10,11,12);
        check(pin.pos().equals(new net.minecraft.core.BlockPos(1,2,3)) && pin.block()==null,
                "position is immutable and an unread tile has no block");
        System.out.println("Realty refunds, replacement accounting, history and blocker checks passed.");
    }
    private static void checkHistoryEviction() throws Exception {
        var tmp=java.nio.file.Files.createTempDirectory("realty-history-cache-");
        var owner=java.util.UUID.randomUUID();
        var folder=tmp.resolve("crypto_economy-realty-history");
        try {
            var type=Class.forName(RealtyBuild.class.getName()+"$Store");
            var ctor=type.getDeclaredConstructor(java.nio.file.Path.class); ctor.setAccessible(true);
            var store=ctor.newInstance(tmp.resolve("queue.dat"));
            var read=type.getDeclaredMethod("history",java.util.UUID.class); read.setAccessible(true);
            var first=(RealtyOrderHistory)read.invoke(store,owner);
            var receipt=new RealtyBuild.Order(java.util.UUID.randomUUID(),"test","completed",1,1,123,123,0,
                    4,-1,0,0,-1,-1);
            first.record(receipt);
            var active=java.util.UUID.randomUUID();
            var activeHistory=read.invoke(store,active);
            for (int i=0;i<70;i++) {
                read.invoke(store,java.util.UUID.randomUUID());
                check(read.invoke(store,active)==activeHistory,"recent owner stays in cache");
            }
            var restored=(RealtyOrderHistory)read.invoke(store,owner);
            check(restored!=first && receipt.equals(restored.find(receipt.id())),
                    "idle owner evicted and durable order restored unchanged");
        } finally {
            java.nio.file.Files.deleteIfExists(folder.resolve(owner+".dat"));
            java.nio.file.Files.deleteIfExists(folder);
            java.nio.file.Files.deleteIfExists(tmp);
        }
    }

    private static void checkPlacementRange(){
        var origin=new net.minecraft.core.BlockPos.MutableBlockPos(31,64,-100);
        var range=new RealtyPlacementRange(origin);
        var center=range.center();
        origin.set(1000,90,1000);
        check(range.center().equals(center) && !range.contains(origin),"player movement cannot move catalog origin");
        check(range.contains(center.offset(300,0,400)) && !range.contains(center.offset(301,0,400)),"3D Euclidean diagonal edge");
        check(range.contains(center.offset(0,-500,0)) && !range.contains(center.offset(0,501,0)),"vertical inclusive boundary");
        var pos=center;
        for(int i=0;i<1000;i++)pos=range.stayOrMove(pos,pos.east());
        check(pos.equals(center.east(500)) && range.stayOrMove(pos,pos.west()).equals(center.east(499)),
                "continued plus input stops at the inclusive edge and reverse movement still works");
        check(new RealtyPlacementRange(net.minecraft.core.BlockPos.of(center.asLong())).contains(pos),
                "saved origin preserves the same boundary");
        var extreme=new RealtyPlacementRange(new net.minecraft.core.BlockPos(Integer.MIN_VALUE,0,0));
        check(!extreme.contains(new net.minecraft.core.BlockPos(Integer.MAX_VALUE,0,0))&&!range.contains(null),
                "out-of-range coordinates never wrap");
    }
    private static void check(boolean pass,String what){if(!pass)throw new AssertionError(what);}
}
