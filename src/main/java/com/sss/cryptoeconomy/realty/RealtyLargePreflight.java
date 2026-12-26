package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.ShopMaterialPrice;
import java.math.BigInteger;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Server-owned slices for large surveys. The background stage sees only frozen arrays, never a world or wallet. */
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid=com.sss.cryptoeconomy.CryptoEconomy.ID)
public final class RealtyLargePreflight {
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void onTick(net.minecraftforge.event.TickEvent.ServerTickEvent event){
        if(event.phase==net.minecraftforge.event.TickEvent.Phase.END)tick(event.getServer());
    }
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void onStop(net.minecraftforge.event.server.ServerStoppingEvent event){stop(event.getServer());}
    static final int SLICE_CELLS = 8192;
    static final long SLICE_NS = 3_000_000;
    private static final Map<MinecraftServer,ArrayDeque<Scan>> QUEUES = new WeakHashMap<>();
    private static final ExecutorService SORTER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "realty-plan-sort"); t.setDaemon(true); return t;
    });
    private static final int INDEX_BITS=Integer.SIZE-Integer.numberOfLeadingZeros(RealtyBuild.MAX_BLOCKS-1);
    private static final int INDEX_MASK=(1<<INDEX_BITS)-1;
    private static final int PAGE_BITS=13, PAGE=1<<PAGE_BITS, MASK=PAGE-1;
    private RealtyLargePreflight() {}
    static boolean large(int solids, int air, boolean full) {
        return (long)solids + (full?air:0) > RealtyBuild.PREVIEW_BATCH_CELLS;
    }
    static void stop(MinecraftServer server) {
        var ticket=FINISHING.remove(server);if(ticket!=null)ticket.close();
        var queue=QUEUES.remove(server);
        if(queue!=null)for(var scan:queue)scan.fail("unavailable",null,null);
    }
    static void tick(MinecraftServer server) {
        var queue=QUEUES.get(server);
        if(queue==null||queue.isEmpty())return;
        var scan=queue.removeFirst();
        try { scan.run(); }
        catch(RuntimeException e) {
            com.mojang.logging.LogUtils.getLogger().warn("Large realty survey failed",e);
            scan.fail("unavailable",null,null);
        }
        if(!scan.done.isDone())queue.addLast(scan);
    }
    static CompletableFuture<RealtyBuild.Preflight> quote(ServerPlayer player,RealtyBuild.Offer offer,BlockPos origin,
            List<LitematicReader.Cell> solids,RealtySpeed speed,boolean replace,boolean full,List<BlockPos> air,BooleanSupplier live) {
        var scan=new Scan(player,offer,origin,solids,speed.cents(player),replace,full,air,live,null);
        scan.enqueue();
        return scan.done;
    }
    static CompletableFuture<RealtyBuild.Result> start(ServerPlayer player,RealtyBuild.Offer offer,BlockPos origin,UUID request,
            List<LitematicReader.Cell> solids, RealtySpeed speed,boolean replace,boolean full,List<BlockPos> air,
            RealtyQuote.Quote expected,String name,BooleanSupplier live) {
        var prior=RealtyBuild.startGate(player,request,expected);
        if(prior!=null)return CompletableFuture.completedFuture(prior);
        var scan=new Scan(player,offer,origin,solids,speed.cents(player),replace,full,air,live,expected);
        scan.enqueue();
        return scan.done.thenCompose(result->{
            if(result.blocked()||result.quote().blocks()==0)return CompletableFuture.completedFuture(
                    "materials_unstudied".equals(result.error())?RealtyBuild.rejectResearch(result.blocker())
                            :RealtyBuild.reject(result.error()==null?"unavailable":result.error()));
            if(!result.quote().equals(expected)||!expected.unavailable().isEmpty())
                return CompletableFuture.completedFuture(RealtyBuild.reject("quote_changed"));
            var server=player.server;
            var root=com.sss.cryptoeconomy.WorldDataPaths.directory(server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT));
            if(FINISHING.containsKey(server))return CompletableFuture.completedFuture(RealtyBuild.reject("busy"));
            var ticket=new Ticket();
            FINISHING.put(server,ticket);
            CompletableFuture.runAsync(()->{
                try{
                    if(ticket.cancelled||!live.getAsBoolean())throw new CancellationException();
                    var plan=scan.makePlan(result.quote());
                    if(ticket.cancelled||!live.getAsBoolean())throw new CancellationException();
                    try{plan.freeze();if(plan.size()>=RealtyPackedPlan.THRESHOLD)plan.prepare(root,request);}catch(java.io.IOException e){discard(plan);throw e;}
                    if(!ticket.attach(plan))return;
                    server.execute(()->{
                        try{
                            if(ticket.cancelled)return;
                            var gate=RealtyBuild.startGate(player,request,expected);
                            if(gate!=null)ticket.result.complete(gate);
                            else if(!live.getAsBoolean()||!RealtyBuild.currentOffer(player,offer)||!RealtyLimits.snapshot().permits(offer.limits))
                                ticket.result.complete(RealtyBuild.reject("settings_changed"));
                            else if(scan.priceRevision!=ShopMaterialPrice.revision())ticket.result.complete(RealtyBuild.reject("quote_changed"));
                            else ticket.result.complete(RealtyBuild.commitPlan(player,offer,request,speed,full,name,expected,plan,scan.lockedCounts));
                        }catch(RuntimeException e){ticket.result.completeExceptionally(e);}
                        finally{ticket.close();FINISHING.remove(server,ticket);}
                    });
                }catch(Exception e){
                    ticket.result.completeExceptionally(e);
                    ticket.close();FINISHING.remove(server,ticket);
                }
            },SORTER);
            return ticket.result;
        }).exceptionally(ex->{com.mojang.logging.LogUtils.getLogger().warn("Large realty plan not started",ex);return RealtyBuild.reject("unavailable");});
    }
    private static final ConcurrentMap<MinecraftServer,Ticket> FINISHING=new ConcurrentHashMap<>();
    private static final class Ticket {
        final CompletableFuture<RealtyBuild.Result> result=new CompletableFuture<>();
        volatile boolean cancelled;
        private RealtyPackedPlan staging;
        synchronized boolean attach(RealtyPackedPlan plan){
            if(cancelled){discard(plan);return false;}
            staging=plan;return true;
        }
        synchronized void close(){
            cancelled=true;if(staging!=null){discard(staging);staging=null;}
            result.complete(RealtyBuild.reject("unavailable"));
        }
    }
    private static void discard(RealtyPackedPlan plan){
        try{plan.discardPrepared();}catch(java.io.IOException e){com.mojang.logging.LogUtils.getLogger().warn("Cannot remove unused realty draft",e);}
    }
    private static final RealtyQuote.Quote EMPTY=new RealtyQuote.Quote(0,0,0,List.of());
    static final class Material {
        final RealtyBlockMaterial price; final TreeSet<String> ids=new TreeSet<>();
        int count; long unit, remainder; boolean inventorySafe = true;
        private int lastExtraKey=-1, lastExtraCents;
        Material(RealtyBlockMaterial price){this.price=price;}

        // Keys are unique and visited in ascending Y/Z/X. At most one cell per material is partially covered.
        void allocateExtra(int key,int units){
            if(remainder<=0)return;
            lastExtraKey=key;
            lastExtraCents=(int)Math.min(remainder,units);
            remainder-=lastExtraCents;
        }

        int extraAt(int key,int units){
            return key<lastExtraKey?units:key==lastExtraKey?lastExtraCents:0;
        }
    }
    private record Kind(BlockState state,Material material,String id,boolean lava,boolean place,boolean loose,int stage){}
    static final class Cells extends AbstractList<RealtyQuote.SiteCell> implements RandomAccess {
        final BlockPos center;
        private final List<int[]> coordinates=new ArrayList<>(),before=new ArrayList<>(),after=new ArrayList<>();
        private final List<BlockState> palette=new ArrayList<>();
        private final IdentityHashMap<BlockState,Integer> ids=new IdentityHashMap<>();
        private int size, replacedSolids;
        Cells(BlockPos center){this.center=center;}
        int id(BlockState s){var i=ids.get(s);if(i!=null)return i;int next=palette.size();palette.add(s);ids.put(s,next);return next;}
        void append(int k,BlockState b,BlockState a){
            int page=size>>>PAGE_BITS, off=size&MASK;
            if(off==0){coordinates.add(new int[PAGE]);before.add(new int[PAGE]);after.add(new int[PAGE]);}
            coordinates.get(page)[off]=k;before.get(page)[off]=id(b);after.get(page)[off]=id(a);size++;
            if(!b.isAir()&&!a.isAir())replacedSolids++;
        }
        int replacedSolids(){return replacedSolids;}
        int key(int i){return coordinates.get(i>>>PAGE_BITS)[i&MASK];}
        BlockState old(int i){return palette.get(before.get(i>>>PAGE_BITS)[i&MASK]);}
        BlockState target(int i){return palette.get(after.get(i>>>PAGE_BITS)[i&MASK]);}
        @Override public int size(){return size;}
        BlockPos pos(int k){return RealtyPlacementRange.positionForKey(k,center);}
        @Override public RealtyQuote.SiteCell get(int i){Objects.checkIndex(i,size);return new RealtyQuote.SiteCell(pos(key(i)),old(i),target(i));}
    }
    static int relativeKey(BlockPos p,BlockPos center){
        return RealtyPlacementRange.relativeKey(p,center);
    }
    private static final class Scan {
        final ServerPlayer p; final RealtyBuild.Offer offer;final BlockPos origin;final List<LitematicReader.Cell> solids;
        final long laborRate;
        final boolean replace,full;final List<BlockPos> air;final BooleanSupplier live;final RealtyQuote.Quote expected;
        final CompletableFuture<RealtyBuild.Preflight> done=new CompletableFuture<>();
        final IdentityHashMap<BlockState,Kind> kinds=new IdentityHashMap<>();
        final Map<RealtyBlockMaterial,Material> materials=new HashMap<>();
        final Set<Item> researchItems=new HashSet<>();
        final Set<Block> researchLocked=new HashSet<>();
        final Map<Block,Integer> lockedCounts=new HashMap<>();
        final TreeSet<String> unavailable=new TreeSet<>(),stock=new TreeSet<>();
        // Coordinate keys are bounded by the anchored sphere, not world bounds; allocate pages only on demand.
        final RealtyBedFootprint bedFootprint=new RealtyBedFootprint();
        final RealtyPlacementRange.Seen seen=new RealtyPlacementRange.Seen();
        final Cells cells; final Cells previous;
        int cursor,operations,clears,replaced;
        int lavaCells;
        long lavaUnit;
        Iterator<Material> priceCursor;
        java.util.function.BiFunction<Item,Integer,BigInteger> unitPrices;
        long priceRevision;
        BigInteger subtotal;
        Scan(ServerPlayer p,RealtyBuild.Offer offer,BlockPos origin,List<LitematicReader.Cell> solids,boolean fast,boolean replace,
             boolean full,List<BlockPos> air,BooleanSupplier live,RealtyQuote.Quote expected){
            this(p,offer,origin,solids,offer.laborRate(fast),replace,full,air,live,expected);
        }
        Scan(ServerPlayer p,RealtyBuild.Offer offer,BlockPos origin,List<LitematicReader.Cell> solids,long laborRate,
             boolean replace,boolean full,List<BlockPos> air,BooleanSupplier live,RealtyQuote.Quote expected){
            this.p=p;this.offer=offer;this.origin=origin;this.solids=solids;this.laborRate=laborRate;this.replace=replace;
            this.full=full;this.air=air;this.live=live;this.expected=expected;
            cells=new Cells(offer.range.center());
            previous=expected!=null&&expected.confirmedSite() instanceof Cells c?c:null;
        }
        void enqueue(){
            if(!valid())return;
            var size=RealtyBuild.siteSizeProblem(solids.size(),air.size(),replace,full,offer.limits);
            if(size!=null){fail(size,null,null);return;}
            if(!offer.range.contains(origin)){fail("too_far",origin,null);return;}
            var level=p.serverLevel();
            if(!level.isInWorldBounds(origin)||!level.getWorldBorder().isWithinBounds(origin)){fail("outside_world",origin,null);return;}
            if(full&&!p.getAbilities().mayBuild){fail("no_permission",null,null);return;}
            var queue=QUEUES.computeIfAbsent(p.server,s->new ArrayDeque<>());
            queue.removeIf(scan->{if(scan.live.getAsBoolean())return false;scan.fail("unavailable",null,null);return true;});
            if(queue.size()>=4){fail("busy",null,null);return;}queue.addLast(this);
        }
        boolean valid(){
            if(!live.getAsBoolean()||p.server.getPlayerList().getPlayer(p.getUUID())!=p||!RealtyBuild.currentOffer(p,offer)){
                fail("unavailable",null,null);return false;}
            if(!RealtyLimits.snapshot().permits(offer.limits)){fail("settings_changed",null,null);return false;}return true;
        }
        void fail(String why,BlockPos pos,net.minecraft.world.level.block.Block block){
            done.complete(new RealtyBuild.Preflight(EMPTY,true,why,new RealtyBuild.Blocker(why,pos,block)));
        }
        void run(){
            if(!valid())return;
            long deadline=System.nanoTime()+SLICE_NS;
            var lvl=p.serverLevel();
            var chunks=expected==null?new RealtyChunkReadiness.SurveyChunks<>(pos->RealtyChunkReadiness.loadedChunk(lvl,pos)):null;
            int total=solids.size()+(full?air.size():0), n=0;
            while(cursor<total && n<SLICE_CELLS && (n==0||System.nanoTime()-deadline<0)){
                boolean placing=cursor<solids.size();
                LitematicReader.Cell cell=placing?solids.get(cursor):null;
                BlockPos pos=placing?(cell==null?null:cell.pos()):air.get(cursor-solids.size());
                BlockState target=placing?(cell==null?null:cell.state()):Blocks.AIR.defaultBlockState();
                cursor++;n++;
                if(pos==null||target==null||(placing&&target.isAir())){fail("invalid_cell",pos,null);return;}
                String unreadable=RealtyBuild.unreadableReason(p,lvl,offer.range,pos);
                if(unreadable!=null){fail(unreadable,pos,null);return;}
                int k=relativeKey(pos,offer.range.center());
                if(!seen.add(k)){fail("duplicate_cell",pos,null);return;}
                var chunk=chunks==null?RealtyChunkReadiness.loadedChunk(lvl,pos):chunks.read(pos);
                if(chunk==null){fail(RealtyChunkReadiness.missingReason(lvl,pos),pos,null);return;}
                var before=chunk.getBlockState(pos);
                if(placing&&(RealtyBuild.waterSatisfiedByPlant(target,before,false)||RealtyFirePlacement.sameType(target,before))
                        &&chunk.getBlockEntity(pos)==null)continue;
                boolean matches=RealtyBuild.placementMatches(target,before)||(!placing&&before.isAir());
                if(matches){
                    if(RealtyBuild.skipMatchingCell(replace,full,true))continue;
                    fail("already_matches",pos,before.getBlock());return;
                }
                if(placing&&RealtyTechnicalBlocks.omitImportedOutput(target)){fail("unsafe_output",pos,target.getBlock());return;}
                if(!placing&&RealtyBuild.skipTransientFlowClear(lvl,pos,before))continue;
                if(placing)before=RealtyBuild.quotedPlacementBefore(lvl,pos,before,target);
                if(RealtyBuild.intersectsPlayer(p,pos)){fail("player_in_way",pos,before.isAir()?null:before.getBlock());return;}
                String obstacle=RealtyBuild.existingBlocker(lvl,pos,before,replace||full);
                if(obstacle!=null){fail(obstacle,pos,before.getBlock());return;}
                if(!bedFootprint.accept(pos,before)){fail("bed_pair_required",pos,before.getBlock());return;}
                if(operations>=offer.limits.changes()){fail("too_large",null,null);return;}
                if(expected!=null&&(replace||full)&&(previous==null||operations>=previous.size()||previous.key(operations)!=k
                        ||!RealtyBuild.frozenBeforeMatches(previous.old(operations),before,true)||previous.target(operations)!=target)){
                    fail("quote_changed",pos,null);return;
                }
                if(expected!=null||replace||full)cells.append(k,before,target);
                operations++;if(!placing)clears++;if(full&&!before.isAir())replaced++;
                var kind=kinds.computeIfAbsent(target,this::kind);
                if(placing){if(kind.lava)lavaCells++;if(kind.material!=null){
                    int units=RealtyBlockMaterial.units(target);
                    kind.material.count=Math.addExact(kind.material.count,units);
                }else if(!kind.loose)unavailable.add(kind.id);}
            }
            if(cursor>=total)finish(deadline,n);
        }
        Kind kind(BlockState s){
            if(s.isAir())return new Kind(s,null,"",false,false,false,-1);
            boolean loose=s.is(Blocks.WATER)||s.is(Blocks.LAVA);
            var id=BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString();
            var item=RealtyBlockMaterial.of(s);var group=item==null?null:materials.computeIfAbsent(item,Material::new);
            if(item!=null)item.addResearchItems(researchItems);
            if(group!=null){group.ids.add(id);group.inventorySafe&=RealtyInventoryMaterials.item(s)==item.first();}
            return new Kind(s,group,id,RealtyQuote.lavaSource(s),true,loose,RealtyBuild.placementStage(s));
        }
        void finish(long deadline,int steps){
            var unmatchedBed=bedFootprint.missing();if(unmatchedBed!=null){fail("bed_pair_required",unmatchedBed,null);return;}
            if(operations==0){fail("nothing_to_do",null,null);return;}
            if(expected!=null&&(replace||full)&&(previous==null||previous.size()!=operations)){fail("quote_changed",null,null);return;}
            if(priceCursor==null){
                priceRevision=ShopMaterialPrice.revision();
                unitPrices=ShopMaterialPrice.realtyBatch(p.server);
                priceCursor=materials.values().iterator();
                var lava=lavaCells==0?BigInteger.ZERO:RealtyQuote.lavaUnit(unitPrices);
                if(lava==null)unavailable.add("minecraft:lava");
                subtotal=lava==null?BigInteger.ZERO:lava.multiply(BigInteger.valueOf(lavaCells));
                if(lava!=null&&lava.bitLength()<=63)lavaUnit=lava.longValueExact();
            }
            if(priceRevision!=ShopMaterialPrice.revision()){fail("quote_changed",null,null);return;}
            long labor=Math.multiplyExact((long)(operations-clears),laborRate);
            long removal=replaced*RealtyQuote.REPLACEMENT_CENTS;
            // Large palettes can contain thousands of different items: price groups fall under the same tick budget.
            while(priceCursor.hasNext()){
                if(steps>0 && (steps>=SLICE_CELLS || System.nanoTime()-deadline>=0))return;
                steps++;var m=priceCursor.next();
                var cost=m.price.price(unitPrices,m.count);
                if(cost==null){
                    if(m.inventorySafe && !m.price.special() && RealtyInventoryMaterials.accepts(m.ids,m.price.first())) stock.addAll(m.ids);
                    else unavailable.addAll(m.ids);
                    continue;
                }
                subtotal=subtotal.add(cost);
                if(cost.signum()<0||cost.bitLength()>63){unavailable.add("crypto_economy:amount_overflow");continue;}
                m.unit=cost.longValueExact()/m.count;m.remainder=cost.longValueExact()%m.count;
            }
            BigInteger total=subtotal;long known;
            if(total.signum()<0||total.compareTo(BigInteger.valueOf(Long.MAX_VALUE-labor-removal))>0){
                known=0;unavailable.add("crypto_economy:amount_overflow");
            }else known=total.longValueExact();
            var signature=(replace||full)?(expected!=null?expected.confirmedSite():cells):List.<RealtyQuote.SiteCell>of();
            var q=RealtyQuote.withOrderFee(new RealtyQuote.Quote(known,labor,operations,List.copyOf(unavailable),removal,clears,signature,0,stock));
            if(expected!=null){
                var seen=new HashSet<Block>();
                for(var kind:kinds.values()){
                    Block b=kind.state().getBlock();
                    if(seen.add(b)&&!RealtyBuild.missingResearch(p,b,stock.contains(kind.id())).isEmpty())researchLocked.add(b);
                }
            }
            done.complete(RealtyBuild.researchAdmission(p,q,researchItems));
        }
        RealtyPackedPlan makePlan(RealtyQuote.Quote q){
            int n=cells.size();long[] sorted=new long[n];
            // Assign bundled fractional cents in the very same Y/Z/X order as the small planner.
            for(int i=0;i<n;i++)sorted[i]=((long)cells.key(i)<<INDEX_BITS)|i;
            Arrays.sort(sorted);
            for(long v:sorted){int i=(int)v&INDEX_MASK;var state=cells.target(i);var m=kinds.get(state).material;
                if(m!=null&&m.remainder>0)m.allocateExtra(cells.key(i),RealtyBlockMaterial.units(state));
            }
            for(int i=0;i<n;i++){
                var kind=kinds.get(cells.target(i));int k=cells.key(i);
                int y=RealtyPlacementRange.keyY(k),x=RealtyPlacementRange.keyX(k),z=RealtyPlacementRange.keyZ(k);
                int wz=z-RealtyPlacementRange.LIMIT+cells.center.getZ();
                int bits=RealtyPlacementRange.KEY_BITS;
                // Native asLong uses signed X, then *unsigned* Z, for identical Y.
                long order=(((long)(kind.stage+1)<<(3*bits+1))|((long)y<<(2*bits+1))
                        |((long)x<<(bits+1))|((wz<0?1L:0L)<<bits)|z);
                sorted[i]=(order<<INDEX_BITS)|i;
            }
            Arrays.sort(sorted);
            // Stable bucket pass: available cells keep their normal placement order; each locked
            // block type owns a contiguous tail run so later unlocks can move runs without rewriting a plan.
            int[] visit=null;
            if(!researchLocked.isEmpty()){
                for(long entry:sorted){
                    Block b=cells.target((int)entry&INDEX_MASK).getBlock();
                    if(researchLocked.contains(b))lockedCounts.merge(b,1,Math::addExact);
                }
                var heads=new IdentityHashMap<Block,Integer>();
                int at=n-lockedCounts.values().stream().mapToInt(Integer::intValue).sum();
                for(var b:lockedCounts.keySet().stream().sorted(RealtyResearchQueue.LOCK_ORDER).toList()){
                    heads.put(b,at);at+=lockedCounts.get(b);
                }
                var byState=new IdentityHashMap<BlockState,int[]>();
                var shared=new IdentityHashMap<Block,int[]>();heads.forEach((b,h)->shared.put(b,new int[]{h}));
                int[] open={0};
                for(var state:kinds.keySet())byState.put(state,shared.getOrDefault(state.getBlock(),open));
                visit=new int[n];
                for(long entry:sorted){int i=(int)entry&INDEX_MASK;visit[byState.get(cells.target(i))[0]++]=i;}
            }
            var out=new RealtyPackedPlan(n);long sum=0;
            for(int j=0;j<n;j++){
                int i=visit==null?(int)sorted[j]&INDEX_MASK:visit[j];var before=cells.old(i);var after=cells.target(i);
                var kind=kinds.get(after);long base=kind.place?Math.addExact(laborRate,kind.lava?lavaUnit:0):0;
                long fee=full&&!before.isAir()?RealtyQuote.REPLACEMENT_CENTS:0;
                int units=RealtyBlockMaterial.units(after);
                long materialCost=kind.material==null?0:Math.addExact(Math.multiplyExact(kind.material.unit,units),
                        kind.material.extraAt(cells.key(i),units));
                long cost=Math.addExact(Math.addExact(base,fee),materialCost);
                sum=Math.addExact(sum,cost);out.setStep(j,cells.pos(cells.key(i)),before,after,cost,fee);
            }
            if(sum!=q.baseTotal())throw new IllegalStateException("Mismatch in frozen large quote");
            return (RealtyPackedPlan)RealtyDependencyOrder.orderNew(out.freeze(),RealtyResearchQueue.grouped(n,lockedCounts));
        }
    }
}