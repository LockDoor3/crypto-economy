package com.sss.cryptoeconomy;

import com.sss.cryptoexchange.economy.ShopWallet;
import com.sss.cryptoexchange.economy.MarketSettlementWallet;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;


final class MarketInterfaceEntity extends BlockEntity {
    static final int SELL=0, BUY=1, LESS=2, MORE=3, MAX_STOCK=4, MIN_STOCK=5;
    static final int BUY_PENDING=1<<2;
    static final int TRADE_HELD=1<<3;
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static final int INPUT=0,TEMPLATE=MarketSlotLayout.TEMPLATE;
    final boolean advanced;
    private static final int SALE_RETRY=20;
    private static final int SALE_STARTS_PER_TICK=4,SALE_MAX_IN_FLIGHT=12;
    private static final java.util.Map<net.minecraft.server.MinecraftServer,SaleBudget> SALE_BUDGETS=new java.util.WeakHashMap<>();
    private static final class SaleBudget {
        int tick=Integer.MIN_VALUE,started;
        final java.util.concurrent.atomic.AtomicInteger inFlight=new java.util.concurrent.atomic.AtomicInteger();
        boolean available(int now){
            return (tick!=now||started<SALE_STARTS_PER_TICK)&&inFlight.get()<SALE_MAX_IN_FLIGHT;
        }
        boolean acquire(int now){
            if(!available(now))return false;
            if(tick!=now){tick=now;started=0;}
            started++;inFlight.incrementAndGet();return true;
        }
    }
    private static final java.util.Map<net.minecraft.server.MinecraftServer,SaleBudget> BUY_BUDGETS=new java.util.WeakHashMap<>();
    private record PendingPurchase(UUID machine,int sequence,ItemStack goods,int quantity,BigInteger cents,UUID fundingTeam){}
    private record PendingSale(UUID receipt,ItemStack goods,BigInteger cents,int slot,boolean restored,boolean held,UUID fundingTeam){
        PendingSale hold(){return new PendingSale(receipt,goods,cents,slot,restored,true,fundingTeam);}
        MarketSettlementWallet.Sale request(){return new MarketSettlementWallet.Sale(receipt,cents,restored,fundingTeam);}
    }
    private PendingPurchase pendingBuy;
    private CompletableFuture<ShopWallet.MarketDebit> buyResult;
    private boolean buyHeld;
    private CompletableFuture<BigInteger> buyBudgetRequest;
    private boolean checkBuyBudget;
    private long nextBuyTick;
    private PendingSale pendingSale;
    private final PendingSale[] advancedSales;
    private final long[] advancedSaleRetry;
    private CompletableFuture<List<MarketSettlementWallet.Credit>> advancedSaleResult;
    private List<PendingSale> advancedInFlight=List.of();
    private long nextSaleTick;
    private CompletableFuture<MarketSettlementWallet.Credit> saleResult;
    private UUID owner;
    private String ownerName="";
    private UUID machine=UUID.randomUUID();
    private int nextOperation=1, target=1;
    private boolean sell=true,buy=false;
    private int buyStatus,saleCursor;
    final MarketInventory items;
    private ResourceHandler<ItemResource> automation;
    MarketInterfaceEntity(BlockPos pos,BlockState state){
        super(CryptoEconomy.MARKET_ENTITY.get(),pos,state);
        advanced=state.is(CryptoEconomy.ADVANCED_MARKET_BLOCK.get());
        advancedSales=advanced?new PendingSale[MarketSlotLayout.size(true)]:null;
        advancedSaleRetry=advanced?new long[MarketSlotLayout.size(true)]:null;
        items=new MarketInventory(MarketSlotLayout.size(advanced)){
            @Override public boolean isItemValid(int slot,ItemStack stack){
                return MarketSlotLayout.isInput(slot,advanced)&&!reservedInput(slot)&&canSell(stack);
            }
            @Override boolean mayExtract(int slot){return !reservedInput(slot)&&slot!=TEMPLATE;}
            @Override public void setChanged(){MarketInterfaceEntity.this.setChanged();}
        };
        makePorts();
    }
    private int lanes(){return MarketSlotLayout.lanes(advanced);}
    private boolean reservedInput(int slot){return advanced?advancedSales[slot]!=null:pendingSale!=null&&pendingSale.slot()==slot;}
    private void makePorts(){
        automation=new Port();
    }
    private final class Port implements ResourceHandler<ItemResource> {
        // Tentative stock mutations use MarketInventory's native transaction journal;
        // only the normal server tick issues wallet operations after root commit.
        @Override public int size(){return lanes()*2;}
        private int backing(int port){
            if(port<0||port>=size())return -1;
            return port<lanes()?MarketSlotLayout.input(port):MarketSlotLayout.output(port-lanes());
        }
        @Override public ItemResource getResource(int port){int slot=backing(port);return slot<0?ItemResource.EMPTY:ItemResource.of(items.getStackInSlot(slot));}
        @Override public long getAmountAsLong(int port){int slot=backing(port);return slot<0?0:items.getStackInSlot(slot).getCount();}
        @Override public long getCapacityAsLong(int port,ItemResource resource){int slot=backing(port);return slot<0?0:resource.isEmpty()?items.getSlotLimit(slot):Math.min(items.getSlotLimit(slot),resource.toStack().getMaxStackSize());}
        @Override public boolean isValid(int port,ItemResource resource){
            int slot=backing(port);ServerLevel server=portServer();
            return slot>=0&&MarketSlotLayout.isInput(slot,advanced)&&server!=null&&sell&&owner!=null&&!resource.isEmpty()
                    &&!reservedInput(slot)&&server.getGameTime()>=(advanced?advancedSaleRetry[slot]:nextSaleTick)&&canSell(resource.toStack());
        }
        @Override public int insert(int port,ItemResource resource,int amount,TransactionContext transaction){
            if(amount<=0||!isValid(port,resource))return 0;
            int slot=backing(port);ItemStack prior=items.getStackInSlot(slot);ItemStack stack=resource.toStack();
            if(!prior.isEmpty()&&!resource.matches(prior))return 0;
            int accepted=Math.min(amount,Math.max(0,Math.min(items.getSlotLimit(slot),stack.getMaxStackSize())-prior.getCount()));
            if(accepted<=0)return 0;
            items.replaceInTransaction(slot,stack.copyWithCount(prior.getCount()+accepted),transaction);
            return accepted;
        }
        @Override public int extract(int port,ItemResource resource,int amount,TransactionContext transaction){
            int slot=backing(port);
            if(slot<0||!MarketSlotLayout.isOutput(slot,advanced)||amount<=0||portServer()==null||resource.isEmpty())return 0;
            var stock=items.getStackInSlot(slot); // only already delivered/paid stock is visible to automation.
            if(stock.isEmpty()||!resource.matches(stock))return 0;
            int pulled=Math.min(amount,stock.getCount());
            items.replaceInTransaction(slot,stock.copyWithCount(stock.getCount()-pulled),transaction);
            return pulled;
        }
    }
    private ServerLevel portServer(){
        return !isRemoved()&&level instanceof ServerLevel server&&server.getServer().isSameThread()?server:null;
    }

    /** Test fit without reserving or starting an operation. On commit the whole accepted part goes into escrow. */
    private ItemStack receive(ServerLevel server,ItemStack stack,boolean simulate){
        long now=server.getGameTime();
        if(stack.isEmpty()||owner==null||now<nextSaleTick)return stack;
        if(!simulate)finishSale(server,now);
        if((simulate?saleBlocksPreview():saleLocked())||now<nextSaleTick)return stack;
        var minecraft=server.getServer();
        int tick=minecraft.getTickCount();
        var budget=SALE_BUDGETS.get(minecraft);
        if(budget!=null&&!budget.available(tick))return stack;
        var staged=items.getStackInSlot(INPUT);
        if(!staged.isEmpty()&&!ItemStack.isSameItemSameComponents(staged,stack))return stack;
        int maximum=Math.min(items.getSlotLimit(INPUT),stack.getMaxStackSize());
        int accepted=Math.min(stack.getCount(),maximum-staged.getCount());
        if(accepted<=0)return stack;
        var unit=saleUnitCents(stack);
        if(unit.signum()<=0)return stack;
        int count=staged.getCount()+accepted;
        var cents=unit.multiply(BigInteger.valueOf(count));
        if(!simulate){
            if(budget==null)budget=SALE_BUDGETS.computeIfAbsent(minecraft,key->new SaleBudget());
            if(!budget.acquire(tick))return stack;
            if(!reserveSale(server,budget,INPUT,stack.copyWithCount(count),cents))return stack;
        }
        return accepted==stack.getCount()?ItemStack.EMPTY:stack.copyWithCount(stack.getCount()-accepted);
    }


    /** Each advanced lane can accept one full stack immediately, even while other lanes settle. */
    private ItemStack receiveAdvanced(ServerLevel server,int slot,ItemStack stack,boolean simulate){
        if(stack.isEmpty())return stack;
        long now=server.getGameTime();
        if(reservedInput(slot)||now<advancedSaleRetry[slot])return stack;
        var staged=items.getStackInSlot(slot);
        if(!staged.isEmpty()&&!ItemStack.isSameItemSameComponents(staged,stack))return stack;
        int maximum=Math.min(items.getSlotLimit(slot),stack.getMaxStackSize());
        int accepted=Math.min(stack.getCount(),maximum-staged.getCount());
        if(accepted<=0)return stack;
        var unit=saleUnitCents(stack);
        if(unit.signum()<=0)return stack;
        if(!simulate){
            int count=staged.getCount()+accepted;
            if(!reserveAdvanced(server,slot,stack.copyWithCount(count),unit.multiply(BigInteger.valueOf(count))))return stack;
        }
        return accepted==stack.getCount()?ItemStack.EMPTY:stack.copyWithCount(stack.getCount()-accepted);
    }

    static void registerCapabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event){
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.Item.BLOCK,CryptoEconomy.MARKET_ENTITY.get(),(entity,side)->entity.isRemoved()?null:entity.automation);
    }

    void setOwner(ServerPlayer player){
        if(owner==null){
            owner=player.getUUID();
            ownerName=player.getGameProfile().name();
            ShopResearch.syncMarket(player);
            setChanged();
        }
    }
    BlockOwnerTooltip.Identity ownerForTooltip(){return new BlockOwnerTooltip.Identity(owner,ownerName);}
    void rememberDroppedOwner(ItemStack stack){MarketItemOwner.remember(stack,owner,ownerName);}
    boolean isOwner(ServerPlayer player){return player.getUUID().equals(owner);}
    boolean canBreak(net.minecraft.world.entity.player.Player player){
        return MarketBlockAccess.mayBreak(owner,player.getUUID());
    }
    Component ownerDisplay(ServerPlayer viewer){
        if(owner==null)return Component.translatable("crypto_economy.market.owner_unassigned");
        var server=viewer.level().getServer();
        var online=server.getPlayerList().getPlayer(owner);
        String known=online==null?null:online.getGameProfile().name();
        if((known==null||known.isBlank())&&server.services().nameToIdCache()!=null)
            known=server.services().nameToIdCache().get(owner).map(net.minecraft.server.players.NameAndId::name).orElse(null);
        if(known!=null&&!known.isBlank()&&!known.equals(ownerName)){
            ownerName=known;
            setChanged();
        }
        return ownerName.isBlank()?Component.translatable("crypto_economy.market.owner_unknown"):Component.literal(ownerName);
    }
    private LaptopCatalog.Offer offer(ItemStack stack){
        if(!(level instanceof ServerLevel server)||owner==null||stack.isEmpty())return null;
        if(!ShopResearch.knowsMarket(server,owner,stack))return null;
        return LaptopCatalog.marketOffer(server.getServer(),stack);
    }
    private BigInteger saleUnitCents(ItemStack stack){
        // Sell the actual stack at its base quote. Purchases/templates keep their strict tag match.
        if(!(level instanceof ServerLevel server)||owner==null||stack.isEmpty()||ShopSaleEligibility.damaged(stack))
            return BigInteger.ZERO;
        var item=stack.getItem();
        if(item==CryptoEconomy.LAPTOP.get()||item==CryptoEconomy.MARKET_ITEM.get()||!ShopResearch.knowsMarket(server,owner,stack))
            return BigInteger.ZERO;
        var quote=LaptopCatalog.saleOffer(server.getServer(),stack);
        if(quote==null)return BigInteger.ZERO;
        var part=quote.cents().divideAndRemainder(BigInteger.valueOf(quote.stack().getCount()));
        return part[1].signum()==0?part[0]:BigInteger.ZERO;
    }
    boolean canSell(ItemStack stack){return saleUnitCents(stack).signum()>0;}
    int setting(int index){
        return switch(index){case 0->sell?1:0;case 1->buy?1:0;case 2->target;case 3->(hasHeldTrade()?TRADE_HELD:buyStatus)|(pendingBuy==null?0:BUY_PENDING);default->0;};
    }
    boolean control(int id){
        switch(id){
            case SELL->sell=!sell;
            case BUY->{
                if(items.getStackInSlot(TEMPLATE).isEmpty()||!buy&&MiningEquipmentTrade.blocked(items.getStackInSlot(TEMPLATE)))return false;
                buy=!buy;buyStatus=0;
                checkBuyBudget=false;buyBudgetRequest=null;
            }
            case LESS,MORE,MAX_STOCK,MIN_STOCK->{
                if(pendingBuy!=null)return false;
                var quote=offer(items.getStackInSlot(TEMPLATE));
                if(quote==null)return false;
                target=MarketSlotLayout.nextStock(target,quote.stack().getCount(),quote.stack().getMaxStackSize(),advanced,id);
            }
            default->{return false;}
        }
        setChanged();
        if(advanced&&buy&&id!=SELL&&level instanceof ServerLevel server)tickBuy(server);
        return true;
    }
    MarketSampleSelection configure(ItemStack sample){
        if(pendingBuy!=null)return MarketSampleSelection.BLOCKED;
        checkBuyBudget=false;buyBudgetRequest=null;
        if(sample.isEmpty()){
            items.setStackInSlot(TEMPLATE,ItemStack.EMPTY);
            buy=false;target=1;buyStatus=0;
        }else{
            if(!(level instanceof ServerLevel server)||owner==null)return MarketSampleSelection.BLOCKED;
            var offered=MarketItemOwner.without(sample);
            var quote=LaptopCatalog.marketOffer(server.getServer(),offered);
            var selection=MarketSampleSelection.forItem(quote!=null,()->ShopResearch.knowsMarket(server,owner,offered));
            if(selection!=MarketSampleSelection.ACCEPTED)return selection;
            var old=items.getStackInSlot(TEMPLATE);
            if(ItemStack.isSameItemSameComponents(old,offered))return selection;
            items.setStackInSlot(TEMPLATE,offered.copyWithCount(1));
            // Selecting a sample is not spending authorization.
            buy=false;target=quote.stack().getCount();buyStatus=0;
        }
        setChanged();return MarketSampleSelection.ACCEPTED;
    }

    MarketCardData cardSnapshot(){
        var template=items.getStackInSlot(TEMPLATE);
        var id=template.isEmpty()?null:net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(template.getItem());
        return new MarketCardData(advanced,id==null?"":id.toString(),target,sell,buy&&!template.isEmpty(),template.is(net.minecraft.world.item.Items.FIREWORK_ROCKET)?Math.max(0,FireworkPrices.flight(template)):0);
    }

    boolean applyCard(MarketCardData settings,ItemStack template){
        if(hasPendingTrade()||settings.buy()&&template.isEmpty())return false;
        if(!template.isEmpty()&&offer(template)==null)return false;
        items.setStackInSlot(TEMPLATE,template.isEmpty()?ItemStack.EMPTY:template.copyWithCount(1));
        target=settings.stockFor(template.isEmpty()?64:template.getMaxStackSize(),advanced);
        sell=settings.sell();
        buy=settings.buy();
        checkBuyBudget=false;
        buyBudgetRequest=null;
        buyStatus=0;
        setChanged();
        return true;
    }

    private UUID saleId(){return UUID.nameUUIDFromBytes(("crypto_economy:market:"+machine+":"+nextOperation)
            .getBytes(StandardCharsets.UTF_8));}
    private void advance(){
        if(nextOperation==Integer.MAX_VALUE){machine=UUID.randomUUID();nextOperation=1;}
        else nextOperation++;
        setChanged();
    }
    boolean saleLocked(){
        if(!advanced)return pendingSale!=null;
        for(var order:advancedSales)if(order!=null)return true;
        return false;
    }
    private boolean saleBlocksPreview(){
        // A paid sale is no longer an intake obstacle, even before its main-thread callback runs.
        var result=ready(saleResult,MarketSettlementWallet.Credit.RETRY);
        return saleLocked()&&result!=MarketSettlementWallet.Credit.SETTLED&&result!=MarketSettlementWallet.Credit.RETIRED;
    }
    private boolean hasHeldTrade(){
        if(buyHeld||pendingSale!=null&&pendingSale.held())return true;
        if(advanced)for(var order:advancedSales)if(order!=null&&order.held())return true;
        return false;
    }
    private void reportHold(ServerLevel server,UUID receipt,String side,int slot,UUID fundingTeam){
        LOG.warn("Market {} held for reconciliation: dimension={}, block={}, machine={}, slot={}, receipt={}, team={}",
                side,server.dimension().identifier(),worldPosition,machine,slot,receipt,fundingTeam);
        if(fundingTeam!=null)
            LOG.warn("A team sale pin is not proof of independently persisted item removal. Preserve evidence; inspect /crypto_economy team_market recovery team {}.",fundingTeam);
        setChanged();
    }
    boolean hasPendingTrade(){return saleLocked()||pendingBuy!=null;}
    private static <T> T ready(CompletableFuture<T> result,T retry){
        if(result==null)return null;
        try{return result.getNow(null);}
        catch(CancellationException|CompletionException unavailable){return retry;}
    }

    private void finishSale(ServerLevel server,long now){
        var result=ready(saleResult,MarketSettlementWallet.Credit.RETRY);
        if(result==null)return;
        saleResult=null;
        if(result==MarketSettlementWallet.Credit.RETRY){nextSaleTick=now+SALE_RETRY;return;}
        var order=pendingSale;
        if(result==MarketSettlementWallet.Credit.HOLD){
            pendingSale=order.hold();
            reportHold(server,ShopWallet.saleReceipt(owner,order.receipt()),"sale",order.slot(),order.fundingTeam());
            return;
        }
        pendingSale=null;
        if(result==MarketSettlementWallet.Credit.SETTLED||result==MarketSettlementWallet.Credit.RETIRED){
            setChanged();
            ShopSaleHistory.recordSale(server.getServer(),owner,ShopWallet.saleReceipt(owner,order.receipt()),
                    order.goods(),order.goods().getCount());
            // Retirement repairs display metadata by receipt; it is not another wallet credit.
            if(result==MarketSettlementWallet.Credit.SETTLED)notifyTrade(server,order.cents());
        }else{
            // The input is locked while funds are pending, so rejected goods fit without merging.
            items.setStackInSlot(order.slot(),order.goods());
            nextSaleTick=now+SALE_RETRY;
        }
    }

    private PendingSale prepareSale(ServerLevel server,int slot,ItemStack goods,BigInteger cents){
        var minecraft=server.getServer();
        UUID team;
        try{team=com.sss.cryptoexchange.economy.TeamWallet.activeShopTeam(minecraft,owner);}
        catch(RuntimeException unavailable){return null;}
        UUID receipt=saleId();
        if(team!=null){
            UUID walletReceipt=ShopWallet.saleReceipt(owner,receipt);
            var outcome=com.sss.cryptoexchange.economy.TeamWallet.pinMarketSale(minecraft,owner,team,walletReceipt,cents);
            if(outcome!=com.sss.cryptoexchange.economy.TeamWallet.Result.APPLIED){
                // A restored machine may repeat a pre-crash operation number. Never turn its
                // old ambiguous pin into a fresh sale, and never consume today's input on failure.
                if(outcome==com.sss.cryptoexchange.economy.TeamWallet.Result.UNAVAILABLE
                        ||outcome==com.sss.cryptoexchange.economy.TeamWallet.Result.CONFLICT){
                    LOG.warn("Uncertain market team sale pin; input untouched in this attempt: dimension={}, block={}, machine={}, slot={}, receipt={}, team={}, outcome={}",
                            server.dimension().identifier(),worldPosition,machine,slot,walletReceipt,team,outcome);
                    LOG.warn("Inspect /crypto_economy team_market recovery team {}. Old evidence must not be automatically released.",team);
                    advance();
                }
                return null;
            }
        }
        return new PendingSale(receipt,goods,cents,slot,false,false,team);
    }

    private boolean reserveSale(ServerLevel server,SaleBudget budget,int slot,ItemStack goods,BigInteger cents){
        pendingSale=prepareSale(server,slot,goods,cents);
        if(pendingSale==null){budget.inFlight.decrementAndGet();nextSaleTick=server.getGameTime()+SALE_RETRY;return false;}
        items.setStackInSlot(slot,ItemStack.EMPTY);
        advance();
        startSale(server,budget);
        return true;
    }

    private void startSale(ServerLevel server,SaleBudget budget){
        var minecraft=server.getServer();
        var order=pendingSale;
        var result=MarketSettlementWallet.credit(minecraft,owner,order.request());
        saleResult=result;
        result.whenComplete((outcome,failure)->{
            budget.inFlight.decrementAndGet();
            minecraft.execute(()->{
                if(!isRemoved()&&level==server&&saleResult==result)
                    finishSale(server,server.getGameTime());
            });
        });
    }

    private boolean reserveAdvanced(ServerLevel server,int slot,ItemStack goods,BigInteger cents){
        advancedSales[slot]=prepareSale(server,slot,goods,cents);
        if(advancedSales[slot]==null){advancedSaleRetry[slot]=server.getGameTime()+SALE_RETRY;return false;}
        items.setStackInSlot(slot,ItemStack.EMPTY);
        advance();
        return true;
    }

    private void finishAdvancedSale(ServerLevel server,long now){
        var result=ready(advancedSaleResult,Collections.nCopies(advancedInFlight.size(),MarketSettlementWallet.Credit.RETRY));
        if(result==null)return;
        var orders=advancedInFlight;
        advancedSaleResult=null;
        advancedInFlight=List.of();
        BigInteger credited=BigInteger.ZERO;
        for(int i=0;i<orders.size();i++){
            var order=orders.get(i);
            var outcome=result.get(i);
            if(outcome==MarketSettlementWallet.Credit.RETRY){advancedSaleRetry[order.slot()]=now+SALE_RETRY;continue;}
            if(outcome==MarketSettlementWallet.Credit.HOLD){
                advancedSales[order.slot()]=order.hold();
                reportHold(server,ShopWallet.saleReceipt(owner,order.receipt()),"sale",order.slot(),order.fundingTeam());
                continue;
            }
            advancedSales[order.slot()]=null;
            if(outcome==MarketSettlementWallet.Credit.SETTLED||outcome==MarketSettlementWallet.Credit.RETIRED){
                if(outcome==MarketSettlementWallet.Credit.SETTLED)credited=credited.add(order.cents());
                setChanged();
                ShopSaleHistory.recordSale(server.getServer(),owner,ShopWallet.saleReceipt(owner,order.receipt()),
                        order.goods(),order.goods().getCount());
            }else{
                items.setStackInSlot(order.slot(),order.goods());
                advancedSaleRetry[order.slot()]=now+SALE_RETRY;
            }
        }
        if(credited.signum()>0)notifyTrade(server,credited);
    }

    private void notifyTrade(ServerLevel server,BigInteger signedCents){
        var player=server.getServer().getPlayerList().getPlayer(owner);
        if(player!=null&&player.containerMenu instanceof MarketInterfaceMenu menu&&menu.shows(this,player))
            ShopWire.marketTrade(player,menu.containerId,getBlockPos(),signedCents);
    }

    private void tickAdvancedSale(ServerLevel server){
        long now=server.getGameTime();
        finishAdvancedSale(server,now);
        if(sell){
            for(int lane=0;lane<lanes();lane++){
                int slot=MarketSlotLayout.input(lane);
                var input=items.getStackInSlot(slot);
                if(input.isEmpty()||reservedInput(slot)||now<advancedSaleRetry[slot])continue;
                var unit=saleUnitCents(input);
                if(unit.signum()>0)reserveAdvanced(server,slot,input.copy(),unit.multiply(BigInteger.valueOf(input.getCount())));
            }
        }
        if(advancedSaleResult!=null)return;
        boolean eligible=false;
        for(var order:advancedSales){
            if(order!=null&&!order.held()&&now>=advancedSaleRetry[order.slot()]){eligible=true;break;}
        }
        if(!eligible)return;
        var minecraft=server.getServer();
        var budget=SALE_BUDGETS.computeIfAbsent(minecraft,key->new SaleBudget());
        var orders=new ArrayList<PendingSale>(lanes());
        var requests=new ArrayList<MarketSettlementWallet.Sale>(lanes());
        for(var order:advancedSales){
            if(order==null||order.held()||now<advancedSaleRetry[order.slot()])continue;
            orders.add(order);
            requests.add(order.request());
        }
        if(orders.isEmpty()||!budget.acquire(minecraft.getTickCount()))return;
        advancedInFlight=orders;
        var result=MarketSettlementWallet.creditBatch(minecraft,owner,requests);
        advancedSaleResult=result;
        result.whenComplete((outcome,failure)->{
            budget.inFlight.decrementAndGet();
            minecraft.execute(()->{
                if(!isRemoved()&&level==server&&advancedSaleResult==result)
                    finishAdvancedSale(server,server.getGameTime());
            });
        });
    }

    private void tickSale(ServerLevel server){
        if(advanced){tickAdvancedSale(server);return;}
        long now=server.getGameTime();
        finishSale(server,now);
        if(saleResult!=null||now<nextSaleTick||(!sell&&!saleLocked()))return;
        var minecraft=server.getServer();
        int tick=minecraft.getTickCount();
        if(saleLocked()){
            if(pendingSale.held())return;
            var budget=SALE_BUDGETS.computeIfAbsent(minecraft,key->new SaleBudget());
            if(budget.acquire(tick))startSale(server,budget);
            return;
        }
        boolean any=false;
        for(int offset=0;offset<lanes();offset++){
            int lane=(saleCursor+offset)%lanes(), slot=MarketSlotLayout.input(lane);
            var inputStack=items.getStackInSlot(slot);
            if(inputStack.isEmpty())continue;
            any=true;
            var budget=SALE_BUDGETS.computeIfAbsent(minecraft,key->new SaleBudget());
            if(!budget.available(tick))return;
            var unit=saleUnitCents(inputStack);
            if(unit.signum()<=0)continue;
            var amount=unit.multiply(BigInteger.valueOf(inputStack.getCount()));
            if(budget.acquire(tick)){
                saleCursor=(lane+1)%lanes();
                reserveSale(server,budget,slot,inputStack.copy(),amount);
            }
            return;
        }
        if(any)nextSaleTick=now+SALE_RETRY;
    }

    void tick(ServerLevel server){
        if(owner==null)return;
        tickSale(server);
        tickBuy(server);
    }

    private int outputRoom(int lane,ItemStack goods){
        int slot=MarketSlotLayout.output(lane);
        var stock=items.getStackInSlot(slot);
        if(!stock.isEmpty()&&!ItemStack.isSameItemSameComponents(stock,goods))return 0;
        return Math.max(0,Math.min(items.getSlotLimit(slot),goods.getMaxStackSize())-stock.getCount());
    }
    private int outputRoom(ItemStack goods){
        int room=0;
        for(int lane=0;lane<lanes();lane++)room+=outputRoom(lane,goods);
        return room;
    }
    private int stocked(ItemStack template){
        int count=0;
        for(int lane=0;lane<lanes();lane++){
            var stack=items.getStackInSlot(MarketSlotLayout.output(lane));
            if(!stack.isEmpty()&&ItemStack.isSameItemSameComponents(stack,template))count+=stack.getCount();
        }
        return count;
    }
    /** A paid order always fits: outputs are take-only. Plan before mutating; fill partial stacks first. */
    private int[] delivery(PendingPurchase order){
        var goods=order.goods();
        int left=order.quantity();
        int[] added=new int[lanes()];
        for(int pass=0;pass<2&&left>0;pass++){
            for(int lane=0;lane<lanes()&&left>0;lane++){
                var stock=items.getStackInSlot(MarketSlotLayout.output(lane));
                if(stock.isEmpty()!=(pass==1))continue;
                int take=Math.min(left,outputRoom(lane,goods));
                added[lane]=take;
                left-=take;
            }
        }
        return left==0?added:null;
    }
    private ItemStack availableOutput(int lane){
        var stock=items.getStackInSlot(MarketSlotLayout.output(lane));
        if(pendingBuy!=null&&ready(buyResult,ShopWallet.MarketDebit.RETRY)==ShopWallet.MarketDebit.NEW){
            var added=delivery(pendingBuy);
            if(added!=null&&added[lane]>0)return pendingBuy.goods().copyWithCount(stock.getCount()+added[lane]);
        }
        return stock.copy();
    }

    private void finishBuy(long now){
        var result=ready(buyResult,ShopWallet.MarketDebit.RETRY);
        if(result==null)return;
        if(result==ShopWallet.MarketDebit.RETRY){buyResult=null;nextBuyTick=now+SALE_RETRY;return;}
        var order=pendingBuy;
        if(result==ShopWallet.MarketDebit.ALREADY||result==ShopWallet.MarketDebit.CONFLICT){
            buyHeld=true;buyResult=null;
            if(level instanceof ServerLevel server)
                reportHold(server,ShopWallet.purchaseReceipt(owner,order.machine(),order.sequence()),"purchase",-1,order.fundingTeam());
            return;
        }
        if(result==ShopWallet.MarketDebit.NEW){
            var added=delivery(order);
            // Never drop or resubmit an already-paid order if another mod changed the saved output.
            if(added==null){buyStatus=2;return;}
            for(int lane=0;lane<added.length;lane++){
                if(added[lane]==0)continue;
                int slot=MarketSlotLayout.output(lane);
                items.setStackInSlot(slot,order.goods().copyWithCount(items.getStackInSlot(slot).getCount()+added[lane]));
            }
            buyStatus=0;
        }else{
            buyStatus=buy?1:0;
            checkBuyBudget=advanced&&buy;
            buyBudgetRequest=null;
            nextBuyTick=advanced?now:now+SALE_RETRY;
        }
        pendingBuy=null;buyResult=null;setChanged();
        if(result==ShopWallet.MarketDebit.NEW&&level instanceof ServerLevel server){
            ShopSaleHistory.recordPurchase(server.getServer(),owner,ShopWallet.purchaseReceipt(owner,order.machine(),order.sequence()),
                    order.goods(),order.quantity());
            notifyTrade(server,order.cents().negate());
        }
    }

    private void tickBuy(ServerLevel server){
        long now=server.getGameTime();
        finishBuy(now);
        if(buyHeld||buyResult!=null||now<nextBuyTick||(!buy&&pendingBuy==null))return;
        var minecraft=server.getServer();
        var budget=BUY_BUDGETS.computeIfAbsent(minecraft,key->new SaleBudget());
        int tick=minecraft.getTickCount();
        if(!budget.available(tick))return;
        if(pendingBuy==null){
            var template=items.getStackInSlot(TEMPLATE);
            if(template.isEmpty())return;
            int missing=Math.min(target,MarketSlotLayout.limit(template.getMaxStackSize(),advanced))-stocked(template);
            if(missing<=0){buyStatus=0;return;}
            int room=outputRoom(template);
            if(room==0){buyStatus=2;return;}
            var quote=offer(template);
            if(quote==null){buyStatus=3;nextBuyTick=now+SALE_RETRY;return;}
            int bundle=quote.stack().getCount();
            // An advanced order fills the full deficit in a single wallet receipt.
            int quantity=MarketSlotLayout.orderQuantity(missing,room,bundle,quote.stack().getMaxStackSize(),advanced);
            int bundles=quantity/bundle;
            if(bundles<=0){buyStatus=room<bundle&&missing>=bundle?2:0;return;}
            if(checkBuyBudget){
                if(buyBudgetRequest==null){
                    if(!budget.acquire(tick))return;
                    buyBudgetRequest=ShopWallet.availableCents(minecraft,owner);
                    buyBudgetRequest.whenComplete((ignored,error)->budget.inFlight.decrementAndGet());
                    return;
                }
                var funds=ready(buyBudgetRequest,BigInteger.valueOf(-1));
                if(funds==null)return;
                buyBudgetRequest=null;
                if(funds.signum()<0){nextBuyTick=now+SALE_RETRY;return;}
                quantity=MarketSlotLayout.affordableQuantity(quantity,bundle,quote.cents(),funds);
                bundles=quantity/bundle;
                if(bundles<=0){buyStatus=1;nextBuyTick=now+SALE_RETRY;return;}
            }
            var cents=quote.cents().multiply(BigInteger.valueOf(bundles));
            if(cents.signum()<=0){buyStatus=3;nextBuyTick=now+SALE_RETRY;return;}
            if(!budget.acquire(tick))return;
            UUID team;
            try{team=com.sss.cryptoexchange.economy.TeamWallet.activeShopTeam(minecraft,owner);}
            catch(RuntimeException unavailable){budget.inFlight.decrementAndGet();nextBuyTick=now+SALE_RETRY;return;}
            pendingBuy=new PendingPurchase(machine,nextOperation,quote.stack().copyWithCount(1),quantity,cents,team);
            // Reserve capacity; other paths can only extract from the output, not insert.
            advance();
        }else{
            // A saved order might already be paid. Keep its receipt and wait for room rather
            // than discarding it or issuing a replacement debit under a different operation ID.
            if(outputRoom(pendingBuy.goods())<pendingBuy.quantity()){buyStatus=2;return;}
            if(!budget.acquire(tick))return;
        }
        var order=pendingBuy;
        var result=ShopWallet.marketDebitOnceAsync(minecraft,owner,order.machine(),order.sequence(),order.cents(),order.fundingTeam());
        buyResult=result;
        result.whenComplete((outcome,failure)->{
            budget.inFlight.decrementAndGet();
            minecraft.execute(()->{
                if(!isRemoved()&&level==server&&buyResult==result)finishBuy(server.getGameTime());
            });
        });
    }

    @Override public void preRemoveSideEffects(BlockPos pos,BlockState state){
        if(level instanceof ServerLevel server)dropInventory(server);
        super.preRemoveSideEffects(pos,state);
    }
    void dropInventory(ServerLevel server){
        for(int slot=0;slot<items.getSlots();slot++){
            if(slot==TEMPLATE||reservedInput(slot))continue;
            var stack=items.getStackInSlot(slot);
            if(!stack.isEmpty()){
                net.minecraft.world.Containers.dropItemStack(server,worldPosition.getX()+.5,worldPosition.getY()+.5,
                        worldPosition.getZ()+.5,stack.copy());
                items.setStackInSlot(slot,ItemStack.EMPTY);
            }
        }
    }
    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output){
        super.saveAdditional(output);
        CompoundTag tag=new CompoundTag();
        var lookup=level==null?net.minecraft.core.RegistryAccess.EMPTY:level.registryAccess();
        if(owner!=null){
            com.sss.cryptoeconomy.PortNbt.putUuid(tag,"Owner",owner);
            if(!ownerName.isBlank())tag.putString("OwnerName",ownerName);
        }
        com.sss.cryptoeconomy.PortNbt.putUuid(tag,"Machine",machine);tag.putInt("Next",nextOperation);
        tag.putInt("Target",target);tag.putBoolean("Sell",sell);tag.putBoolean("Buy",buy);
        CompoundTag stored=items.serializeNBT(lookup);
        if(advanced){
            var sales=new ListTag();
            for(var order:advancedSales){
                if(order==null)continue;
                var saved=new CompoundTag();
                saved.putInt("Slot",order.slot());
                com.sss.cryptoeconomy.PortNbt.putUuid(saved,"Receipt",order.receipt());
                if(order.held())saved.putBoolean("RecoveryHold",true);
                if(order.fundingTeam()!=null)PortNbt.putUuid(saved,"FundingTeam",order.fundingTeam());
                saved.put("Goods",PortItemStacks.save(lookup,order.goods()));
                writeCents(saved,"Cents",order.cents());
                sales.add(saved);
            }
            if(!sales.isEmpty())tag.put("AdvancedSales",sales);
        }else if(pendingSale!=null){
            // Keep the 0.1.13 disk format for lane zero; extra lanes record the reserved input index.
            // While loaded, the reserved stack is held separately from the visible intake.
            var stack=PortItemStacks.save(lookup,pendingSale.goods());
            stack.putInt("Slot",pendingSale.slot());
            if(pendingSale.slot()!=INPUT)tag.putInt("PendingSaleSlot",pendingSale.slot());
            com.sss.cryptoeconomy.PortNbt.list(stored,"Items",Tag.TAG_COMPOUND).add(stack);
            if(pendingSale.held())tag.putBoolean("SaleRecoveryHold",true);
            if(pendingSale.fundingTeam()!=null)PortNbt.putUuid(tag,"SaleFundingTeam",pendingSale.fundingTeam());
            com.sss.cryptoeconomy.PortNbt.putUuid(tag,"PendingSale",pendingSale.receipt());writeCents(tag,"PendingCents",pendingSale.cents());
        }
        tag.put("MarketItems",stored);
        if(pendingBuy!=null){
            var order=new CompoundTag();
            if(buyHeld)order.putBoolean("RecoveryHold",true);
            if(pendingBuy.fundingTeam()!=null)PortNbt.putUuid(order,"FundingTeam",pendingBuy.fundingTeam());
            com.sss.cryptoeconomy.PortNbt.putUuid(order,"Machine",pendingBuy.machine());order.putInt("Sequence",pendingBuy.sequence());
            // Keep the extra order quantity in a separate int field for the legacy-compatible order format.
            int count=pendingBuy.quantity();
            int stackCount=Math.min(count,Math.min(64,pendingBuy.goods().getMaxStackSize()));
            if(count!=stackCount)order.putInt("Quantity",count);
            order.put("Goods",PortItemStacks.save(lookup,pendingBuy.goods().copyWithCount(stackCount)));
            writeCents(order,"Cents",pendingBuy.cents());
            tag.put("PendingPurchase",order);
        }
        output.store(tag);
    }
    private static boolean invalidFunding(CompoundTag tag,String key){return tag.contains(key)&&!PortNbt.hasUuid(tag,key);}
    private static UUID readFunding(CompoundTag tag,String key){return PortNbt.hasUuid(tag,key)?PortNbt.uuid(tag,key):null;}
    private static void writeCents(CompoundTag tag,String key,BigInteger value){
        // Keep the old format for amounts that fit, even on a world reopened in 0.1.13.
        if(value.bitLength()<=63)tag.putLong(key,value.longValueExact());
        else tag.putString(key,value.toString());
    }

    private static BigInteger readCents(CompoundTag tag,String key,int goodsCount){
        if(goodsCount<=0)return BigInteger.ZERO;
        if(com.sss.cryptoeconomy.PortNbt.contains(tag,key,Tag.TAG_LONG))return BigInteger.valueOf(Math.max(0,tag.getLongOr(key, 0L)));
        if(!com.sss.cryptoeconomy.PortNbt.contains(tag,key,Tag.TAG_STRING))return BigInteger.ZERO;
        // A cap applies to each offer, not the entire stack. Reject malformed or huge strings before parsing.
        var maximum=ShopPriceLimits.MAX_CENTS.multiply(BigInteger.valueOf(goodsCount));
        String text=tag.getStringOr(key, "");
        if(text.isEmpty()||text.length()>maximum.toString().length()||text.charAt(0)=='0')return BigInteger.ZERO;
        for(int i=0;i<text.length();i++)if(text.charAt(i)<'0'||text.charAt(i)>'9')return BigInteger.ZERO;
        var value=new BigInteger(text);
        return value.compareTo(maximum)<=0?value:BigInteger.ZERO;
    }

    @Override protected void loadAdditional(net.minecraft.world.level.storage.ValueInput input){
        super.loadAdditional(input);
        var lookup=input.lookup();
        CompoundTag tag=input.read(com.mojang.serialization.MapCodec.assumeMapUnsafe(CompoundTag.CODEC)).orElseGet(CompoundTag::new);
        saleResult=null;buyResult=null;buyBudgetRequest=null;checkBuyBudget=false;nextSaleTick=nextBuyTick=0;
        advancedSaleResult=null;advancedInFlight=List.of();
        if(advanced){
            Arrays.fill(advancedSales,null);
            Arrays.fill(advancedSaleRetry,0L);
        }
        buyStatus=0;
        owner=com.sss.cryptoeconomy.PortNbt.hasUuid(tag,"Owner")?com.sss.cryptoeconomy.PortNbt.uuid(tag,"Owner"):null;
        String savedOwnerName=tag.getStringOr("OwnerName", "");
        ownerName=owner!=null&&savedOwnerName.matches("[A-Za-z0-9_]{1,16}")?savedOwnerName:"";
        machine=com.sss.cryptoeconomy.PortNbt.hasUuid(tag,"Machine")?com.sss.cryptoeconomy.PortNbt.uuid(tag,"Machine"):UUID.randomUUID();
        nextOperation=Math.max(1,tag.getIntOr("Next", 0));
        sell=tag.getBooleanOr("Sell", false);buy=tag.getBooleanOr("Buy", false);
        // Forge's handler resizes itself from the tag. Physical layout must come from the placed block
        // (including advanced blocks saved with the previous three-slot layout).
        var stored=tag.getCompoundOrEmpty("MarketItems").copy();
        stored.putInt("Size",MarketSlotLayout.size(advanced));
        items.deserializeNBT(lookup,stored);
        var sample=items.getStackInSlot(TEMPLATE);
        target=Math.max(1,Math.min(MarketSlotLayout.limit(sample.isEmpty()?64:sample.getMaxStackSize(),advanced),tag.getIntOr("Target", 0)));
        int savedSlot=com.sss.cryptoeconomy.PortNbt.contains(tag,"PendingSaleSlot",Tag.TAG_INT)?tag.getIntOr("PendingSaleSlot", 0):INPUT;
        var reserved=MarketSlotLayout.isInput(savedSlot,advanced)?items.getStackInSlot(savedSlot):ItemStack.EMPTY;
        var pendingCents=readCents(tag,"PendingCents",reserved.getCount());
        pendingSale=owner!=null&&pendingCents.signum()>0&&!reserved.isEmpty()&&com.sss.cryptoeconomy.PortNbt.hasUuid(tag,"PendingSale")
                ?new PendingSale(com.sss.cryptoeconomy.PortNbt.uuid(tag,"PendingSale"),reserved.copy(),pendingCents,savedSlot,true,tag.getBooleanOr("SaleRecoveryHold", false)||invalidFunding(tag,"SaleFundingTeam"),readFunding(tag,"SaleFundingTeam")):null;
        if(pendingSale!=null){
            items.setStackInSlot(savedSlot,ItemStack.EMPTY);
            if(advanced){advancedSales[savedSlot]=pendingSale;pendingSale=null;}
        }
        if(advanced&&owner!=null){
            var sales=com.sss.cryptoeconomy.PortNbt.list(tag,"AdvancedSales",Tag.TAG_COMPOUND);
            var receipts=new java.util.HashSet<UUID>();
            for(var existing:advancedSales)if(existing!=null)receipts.add(existing.receipt());
            for(int i=0;i<sales.size();i++){
                var saved=sales.getCompoundOrEmpty(i);
                int slot=saved.getIntOr("Slot", 0);
                if(!com.sss.cryptoeconomy.PortNbt.contains(saved,"Slot",Tag.TAG_INT)||!MarketSlotLayout.isInput(slot,true)
                        ||reservedInput(slot)||!items.getStackInSlot(slot).isEmpty()||!com.sss.cryptoeconomy.PortNbt.hasUuid(saved,"Receipt"))continue;
                var saleGoods=PortItemStacks.load(lookup,saved.getCompoundOrEmpty("Goods"));
                var saleCents=readCents(saved,"Cents",saleGoods.getCount());
                if(saleGoods.isEmpty()||saleGoods.getCount()>saleGoods.getMaxStackSize()||saleCents.signum()<=0)continue;
                UUID receipt=com.sss.cryptoeconomy.PortNbt.uuid(saved,"Receipt");
                if(receipts.add(receipt))advancedSales[slot]=new PendingSale(receipt,saleGoods,saleCents,slot,true,saved.getBooleanOr("RecoveryHold", false)||invalidFunding(saved,"FundingTeam"),readFunding(saved,"FundingTeam"));
            }
        }
        var order=tag.getCompoundOrEmpty("PendingPurchase");
        var goods=PortItemStacks.load(lookup,order.getCompoundOrEmpty("Goods"));
        int sequence=order.getIntOr("Sequence", 0);
        int count=com.sss.cryptoeconomy.PortNbt.contains(order,"Quantity",Tag.TAG_INT)?order.getIntOr("Quantity", 0):goods.getCount();
        int max=goods.isEmpty()?0:MarketSlotLayout.limit(goods.getMaxStackSize(),advanced);
        var cents=count>0&&count<=max?readCents(order,"Cents",count):BigInteger.ZERO;
        pendingBuy=owner!=null&&com.sss.cryptoeconomy.PortNbt.hasUuid(order,"Machine")&&sequence>0&&cents.signum()>0&&!goods.isEmpty()
                &&goods.getCount()<=goods.getMaxStackSize()?
                new PendingPurchase(com.sss.cryptoeconomy.PortNbt.uuid(order,"Machine"),sequence,goods.copyWithCount(1),count,cents,readFunding(order,"FundingTeam")):null;
        buyHeld=pendingBuy!=null&&(order.getBooleanOr("RecoveryHold", false)||invalidFunding(order,"FundingTeam"));
    }
}
