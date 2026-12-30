package com.sss.cryptoeconomy;

import static com.sss.cryptoeconomy.DiagnosticProbe.reject;

import com.sss.gambling.GamblingApp;
import com.sss.cryptoexchange.economy.GameWallet;
import com.sss.cryptoexchange.economy.ShopWallet;
import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;

final class LaptopMenu extends AbstractContainerMenu {
    static final int EXCHANGE=102, GAMES=103, PAYOUT=104, SHOP=105, BACK=106, REALTY_DISPLAY=107, DESKTOP_DISPLAY=108, MAX_QUANTITY=64;
    static final int INVENTORY_WIDTH=176, INVENTORY_HEIGHT=84, INVENTORY_ITEM_X=8, INVENTORY_MAIN_Y=7, INVENTORY_HOTBAR_Y=65;
    static final int SALE_SLOT_X=80, SALE_SLOT_Y=-25;
    private static final net.minecraft.resources.Identifier BASIC_RIG_ID=net.minecraft.resources.Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"basic_mining_rig");
    private static final net.minecraft.resources.Identifier ASIC_ID=net.minecraft.resources.Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"asic_rock");
    private static final net.minecraft.resources.Identifier SERVER_RIG_ID=net.minecraft.resources.Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"server_mining_rig");
    private static final BigInteger SERVER_RIG_STUDY_CENTS=BigInteger.valueOf(500_000);
    private static final BigInteger BASIC_RIG_STUDY_CENTS=BigInteger.valueOf(50_000);
    private static final BigInteger ASIC_STUDY_CENTS=BigInteger.valueOf(500_000);
    private static final int MAIN_END=27, INVENTORY_END=36, DEPOSIT_SLOT=INVENTORY_END;
    final boolean shop,startup;
    private final BlockPos laptop;
    private final UUID session;
    private final ServerPlayer viewer;
    private final UUID shopFundingTeam;
    private final LaptopOrigin origin;
    private final DataSlot gamblingApp=DataSlot.standalone(), realtyApp=DataSlot.standalone();
    // Keep the offer IDs fixed; hide mining-only offers on clients until the server confirms the setting.
    private final DataSlot miningEquipment=DataSlot.standalone();
    private final List<LaptopCatalog.Offer> catalogue;
    private final int expectedOffers;
    private final List<LaptopCatalog.Offer> receiving=new ArrayList<>();
    private List<LaptopCatalog.Offer> displayOffers=List.of();
    private final BitSet studied=new BitSet();
    private long learnedRevision;
    private final Inventory inventory;
    private final ShopDeposit deposit;
    private final Map<FireworkPrices.Key,Integer> offerIndex=new java.util.HashMap<>();
    private final LinkedHashSet<UUID> saleReceipts=new LinkedHashSet<>();
    private final ArrayDeque<BigInteger> creditedSales=new ArrayDeque<>();
    private BigInteger balance;
    private int lastBalanceTick,balanceRefreshSequence;
    private int lastAcceptedTick=-1;
    private int lastActionSequence;
    private int lastQuickPurchaseTick=-1, quickPurchasesThisTick;
    private int nextActionSequence;
    private static final long QUICK_SWEEP_CLICK_NS=850_000_000L, QUICK_SWEEP_MAX_NS=5_000_000_000L;
    private int clientQuickSaleSlot=-1,clientQuickSaleSequence;
    private QuickSaleAnchor quickSaleAnchor;
    private final ShopQuickMoves quickInventorySales=new ShopQuickMoves();
    private CursorSaleWitness cursorWitness;
    private ItemStack publishedCursorOriginal=ItemStack.EMPTY,publishedCursorExpected=ItemStack.EMPTY;
    private ItemStack heldQueueOriginal=ItemStack.EMPTY,heldQueueExpected=ItemStack.EMPTY;
    private int heldQueueTick=-1;
    private UUID heldSaleOrigin;
    private boolean quickUpdatesSuppressed;
    private UUID quickSaleOrigin;
    private int lastBoughtOffer=-1,lastBoughtQuantity;
    private long quickReceiptAt;
    private static final String AUTO_DEPOSIT_PREF=CryptoEconomy.ID+"_shop_auto_deposit";
    private boolean autoDeposit;
    private ItemStack queuedAuto=ItemStack.EMPTY;
    private int queuedAutoTick;
    private int depositGeneration, lastSentDepositGeneration;
    private StudyQuote autoStudyPrompt;

    record StudyQuote(int offerId,boolean deposit,int observed,int generation,BigInteger fee){}
    private record SaleSlot(int index,ItemStack original,ItemStack expected){}
    private static final class QuickSaleAnchor {
        final UUID origin;
        final int index,sequence,offer;
        final long started;
        final ItemStack sample;
        final BigInteger unit;
        final List<SaleSlot> eligible;
        boolean credited,sweep;
        long changedSlots;
        QuickSaleAnchor(UUID origin,int index,int sequence,int offer,ItemStack sample,BigInteger unit,List<SaleSlot> eligible){
            this.origin=origin;
            this.index=index;
            this.sequence=sequence;
            this.offer=offer;
            this.sample=sample;
            this.unit=unit;
            this.eligible=List.copyOf(eligible);
            this.started=System.nanoTime();
        }
    }

    private LaptopMenu(int id,BlockPos laptop,UUID session,boolean shop,boolean startup,ServerPlayer viewer,
                       Inventory inventory,List<LaptopCatalog.Offer> catalogue,int expectedOffers,BigInteger balance){
        super(CryptoEconomy.LAPTOP_MENU.get(),id);
        this.laptop=laptop==null?null:laptop.immutable();
        this.session=session;
        this.shop=shop;
        this.startup=startup&&!shop;
        this.viewer=viewer;
        this.shopFundingTeam=viewer!=null&&shop?com.sss.cryptoexchange.economy.TeamWallet.activeShopTeam(viewer.level().getServer(),viewer.getUUID()):null;
        this.origin=viewer==null?null:new LaptopOrigin(viewer.level(),this.laptop);
        this.catalogue=catalogue;
        this.inventory=inventory;
        this.expectedOffers=expectedOffers;
        this.balance=balance;
        this.lastBalanceTick=viewer==null?0:viewer.tickCount;
        this.deposit=shop?new ShopDeposit(viewer):null;
        if(!shop){
            addDataSlot(gamblingApp);
            addDataSlot(realtyApp);
            updateGamblingApp();
        }else{
            addDataSlot(miningEquipment);
            updateMiningEquipment();
        }
        if(viewer!=null)indexOffers(catalogue);
        if(shop&&viewer!=null)autoDeposit=autoDepositPreference(viewer.getPersistentData().getCompoundOrEmpty(Player.PERSISTED_NBT_TAG));
        if(shop){
            for(int row=0;row<3;row++)for(int col=0;col<9;col++)
                addSlot(new Slot(inventory,9+row*9+col,INVENTORY_ITEM_X+col*18,INVENTORY_MAIN_Y+row*18));
            for(int col=0;col<9;col++)
                addSlot(new Slot(inventory,col,INVENTORY_ITEM_X+col*18,INVENTORY_HOTBAR_Y));
            addSlot(new Slot(deposit,0,SALE_SLOT_X,SALE_SLOT_Y));
        }
    }

    private boolean displayingRealty;
    boolean at(BlockPos pos){return laptop!=null&&laptop.equals(pos);}
    LaptopDisplayApp displayApp(){
        return shop?LaptopDisplayApp.SHOP:displayingRealty&&realtyAppEnabled()?LaptopDisplayApp.REALTY:LaptopDisplayApp.DESKTOP;
    }

    /** Realty can retain the origin, not the live inventory menu, while the player previews. */
    static LaptopOrigin captureRealtyOrigin(ServerPlayer player){
        if(!(player.containerMenu instanceof LaptopMenu menu)||menu.viewer!=player||menu.shop
                ||!menu.stillValid(player))return null;
        return menu.origin;
    }
    UUID achievementSession(){return session;}
    private int historyGeneration;
    private ShopHistory.Result historyResult;
    private boolean historyReceived;
    boolean activeHistory(ServerPlayer buyer,UUID token){
        return buyer==viewer&&buyer.containerMenu==this&&shop&&session.equals(token)&&stillValid(buyer);
    }
    void requestShopHistory(){
        if(viewer!=null||!shop)return;
        historyResult=null;historyReceived=false;
        ShopWire.requestHistory(containerId,session,++historyGeneration);
    }
    void acceptShopHistory(UUID token,int generation,ShopHistory.Result result){
        if(viewer!=null||!shop||!session.equals(token)||historyGeneration!=generation)return;
        historyResult=result;historyReceived=true;
    }
    ShopHistory.Result shopHistory(){return historyResult;}
    boolean shopHistoryReceived(){return historyReceived;}

    boolean gamblingAppEnabled(){return !shop&&gamblingApp.get()==1;}
    boolean realtyAppEnabled(){return !shop&&realtyApp.get()==1;}
    boolean realtyAppDisabledByServer(){return !shop&&realtyApp.get()==2;}

    private void updateGamblingApp(){
        // Clients start with the tile hidden until receiving the server's standard container data.
        if(!shop&&viewer!=null){
            gamblingApp.set(GamblingApp.laptopAppEnabled()?1:0);
            // 0: unconfirmed or unsupported; 1: available; 2: disabled in server settings.
            realtyApp.set(!RealtyAccessSettings.appEnabled()?2:
                    (com.sss.cryptoexchange.economy.RealtyAccess.supported(viewer)?1:0));
        }
    }
    boolean miningEquipmentEnabled(){
        return shop&&(viewer==null?miningEquipment.get()==1:MiningPayoutSettings.enabled());
    }
    private void updateMiningEquipment(){
        if(shop&&viewer!=null)miningEquipment.set(MiningPayoutSettings.enabled()?1:0);
    }
    BigInteger balance(){return balance;}
    List<LaptopCatalog.Offer> offers(){return displayOffers;}

    private void indexOffers(List<LaptopCatalog.Offer> rows){
        for(int i=0;i<rows.size();i++)offerIndex.put(FireworkPrices.key(rows.get(i).stack()),i);
    }

    ItemStack deposited(){return deposit==null?ItemStack.EMPTY:deposit.getItem(0);}

    private int depositOfferId(){return matchingOfferId(deposited());}

    private int matchingOfferId(ItemStack stack){return matchingOfferId(stack,true);}
    private int depositStudyId(){return matchingOfferId(deposited(),false);}
    private int matchingOfferId(ItemStack stack,boolean sale){
        if(stack.isEmpty()||MiningEquipmentTrade.blocked(stack,miningEquipmentEnabled()))return -1;
        int id=offerIndex.getOrDefault(FireworkPrices.key(stack),-1);
        if(id<0)return -1;
        var rows=viewer==null?displayOffers:catalogue;
        return (sale?ShopSaleEligibility.matches(stack,rows.get(id).stack()):
                MarketItemOwner.matchesCanonical(stack,rows.get(id).stack()))?id:-1;
    }

    boolean depositStudied(){
        int id=depositOfferId();
        return id>=0&&(viewer==null?isStudied(id):ShopResearch.knows(viewer,catalogue.get(id).stack()));
    }

    int depositStudyRequired(){
        int id=depositStudyId();
        return id<0||isCashStudyOffer(id)?0:1;
    }

    BigInteger depositUnitPrice(){return unitPrice(depositOfferId());}

    private BigInteger unitPrice(int id){
        if(id<0)return BigInteger.ZERO;
        var offer=(viewer==null?displayOffers:catalogue).get(id);
        return ShopSaleQuote.unit(offer.cents(),offer.stack().getCount());
    }

    private static boolean confirmSalePrice(ServerPlayer seller,ItemStack stack,BigInteger expected){
        // A Forge server config hot-reload can leave the open session's immutable offer untouched.
        var live=LaptopCatalog.saleOffer(seller.level().getServer(),stack);
        if(live!=null&&ShopSaleQuote.unchanged(expected,live.cents(),live.stack().getCount()))return true;
        reject("shop","sale","price_changed");
        notify(seller,"sale_price_changed");
        return false;
    }

    BigInteger depositStudyFee(){
        int id=depositStudyId();
        return isCashStudyOffer(id)?BigInteger.ZERO:studyPrice(id);
    }

    boolean depositCanStudy(){return quoteDepositStudy()!=null;}

    StudyQuote quoteDepositStudy(){
        int id=depositStudyId();
        if(isCashStudyOffer(id))return null;
        var fee=studyPrice(id);
        return id<0||isStudied(id)||fee.signum()<=0?null:
                new StudyQuote(id,true,deposited().getCount(),depositGeneration,fee);
    }

    StudyQuote quoteStudy(int id){
        var fee=studyFee(id);
        return !validDisplayOffer(id)||offerBlocked(id)||isStudied(id)||fee.signum()<=0||!missingStudyPrerequisite(id).isEmpty()?null:new StudyQuote(id,false,0,0,fee);
    }

    boolean offerBlocked(int id){
        var offers=viewer==null?displayOffers:catalogue;
        return id>=0&&id<offers.size()&&MiningEquipmentTrade.blocked(offers.get(id).stack(),miningEquipmentEnabled());
    }
    private boolean refuseDisabled(ServerPlayer player,int id){
        if(!offerBlocked(id))return false;
        notify(player,"mining_disabled");
        return true;
    }

    ShopStudyLock studyLock(int id){
        if(offerBlocked(id))return ShopStudyLock.BLOCKED;
        if(validDisplayOffer(id)&&!isStudied(id)&&!missingStudyPrerequisite(id).isEmpty())
            return ShopStudyLock.PREREQUISITE;
        var quote=quoteStudy(id);
        if(quote==null)return ShopStudyLock.BLOCKED;
        boolean cashOnly=isCashStudyOffer(id);
        boolean funded=balance.compareTo(quote.fee())>=0;
        if(cashOnly)return ShopStudyLock.choose(true,true,funded,false,false);
        int owned=ShopResearch.count(inventory,displayOffers.get(id).stack());
        int stack=studyStackSize(quote);
        return ShopStudyLock.choose(true,false,funded,owned>0,stack>1&&owned>=stack);
    }

    boolean canConfirmStudy(StudyQuote quote){
        if(quote==null||viewer!=null||!shop||balance.compareTo(quote.fee())<0)return false;
        if(quote.deposit())return quote.equals(quoteDepositStudy());
        return quote.equals(quoteStudy(quote.offerId()))
                &&(isCashStudyOffer(quote.offerId())||studyAvailable(quote.offerId())>0);
    }

    int studyStackSize(StudyQuote quote){
        return quote!=null&&validDisplayOffer(quote.offerId())&&!isCashStudyOffer(quote.offerId())
                ?ShopResearchCost.required(displayOffers.get(quote.offerId()).stack(),studyPerk()):0;
    }
    int studyStackAvailable(StudyQuote quote){
        if(quote==null||!validDisplayOffer(quote.offerId())||isCashStudyOffer(quote.offerId()))return 0;
        var sample=displayOffers.get(quote.offerId()).stack();
        return ShopResearch.count(inventory,sample)+(quote.deposit()&&depositStudyId()==quote.offerId()?deposited().getCount():0);
    }
    boolean canConfirmStackStudy(StudyQuote quote){
        if(quote==null||viewer!=null||!shop||isCashStudyOffer(quote.offerId()))return false;
        var current=quote.deposit()?quoteDepositStudy():quoteStudy(quote.offerId());
        int size=studyStackSize(quote);
        return quote.equals(current)&&size>1&&studyStackAvailable(quote)>=size;
    }
    void confirmStudy(StudyQuote quote,boolean withStack){
        if(withStack?canConfirmStackStudy(quote):canConfirmStudy(quote))
            ShopWire.study(containerId,session,++nextActionSequence,quote,withStack);
    }

    StudyQuote takeAutoStudyPrompt(){
        StudyQuote prompt=autoStudyPrompt;
        autoStudyPrompt=null;
        return prompt!=null&&prompt.equals(quoteDepositStudy())?prompt:null;
    }

    void acceptAutoStudyPrompt(UUID token,StudyQuote quote){
        if(viewer==null&&shop&&session.equals(token)&&autoDeposit&&quote.deposit()
                &&!isCashStudyOffer(quote.offerId()))autoStudyPrompt=quote;
    }

    void acceptDepositGeneration(UUID token,int generation){
        if(viewer==null&&shop&&session.equals(token))depositGeneration=generation;
    }

    static boolean autoDepositPreference(net.minecraft.nbt.CompoundTag settings){
        // No stored setting means the new default; explicit Off remains Off.
        return !com.sss.cryptoeconomy.PortNbt.contains(settings,AUTO_DEPOSIT_PREF,net.minecraft.nbt.Tag.TAG_BYTE)
                ||settings.getBooleanOr(AUTO_DEPOSIT_PREF, false);
    }

    static void writeAutoDepositPreference(net.minecraft.nbt.CompoundTag persistent,boolean enabled){
        var settings=persistent.getCompoundOrEmpty(Player.PERSISTED_NBT_TAG);
        settings.putBoolean(AUTO_DEPOSIT_PREF,enabled);
        persistent.put(Player.PERSISTED_NBT_TAG,settings);
    }

    boolean isAutoDeposit(){return autoDeposit;}

    void requestAutoDeposit(boolean enable){
        if(viewer==null&&shop&&autoDeposit!=enable)ShopWire.setAutoDeposit(containerId,session,++nextActionSequence,enable);
    }

    void syncAutoDeposit(UUID token,boolean enabled){
        if(viewer==null&&shop&&session.equals(token)){
            autoDeposit=enabled;
            if(!enabled)autoStudyPrompt=null;
        }
    }

    void setAutoDeposit(ServerPlayer buyer,UUID token,int sequence,boolean enabled){
        if(!acceptShopAction(buyer,token,sequence))return;
        autoDeposit=enabled;
        writeAutoDepositPreference(buyer.getPersistentData(),enabled);
        // Turning Auto on never processes an already-present item.
        queuedAuto=ItemStack.EMPTY;
        ShopWire.syncAutoDeposit(buyer,containerId,session,autoDeposit);
    }

    int bulkOffer(ItemStack stack){
        int id=matchingOfferId(stack);
        return id>=0&&isStudied(id)&&unitPrice(id).signum()>0?id:-1;
    }
    boolean requestQuickInventorySale(int index){
        if(viewer!=null||!shop||index<0||index>=INVENTORY_END)return false;
        ItemStack stack=slots.get(index).getItem(),carried=getCarried();
        int id=bulkOffer(stack);
        if(id<0||!carried.isEmpty()&&!ItemStack.isSameItemSameComponents(stack,carried))return false;
        // The native occupied-cursor double-click emits actual slotClicked QUICK_MOVE callbacks.
        // Never run the empty-cursor custom sweep for that gesture.
        clientQuickSaleSlot=carried.isEmpty()?index:-1;
        clientQuickSaleSequence=++nextActionSequence;
        ShopWire.quickInventorySale(containerId,session,clientQuickSaleSequence,index,id,stack.getCount(),getStateId(),carried.getCount());
        return true;
    }

    void requestQuickInventorySweep(int index){
        if(viewer!=null||!shop||index!=clientQuickSaleSlot||index<0||!getCarried().isEmpty())return;
        int firstSequence=clientQuickSaleSequence;
        clientQuickSaleSlot=-1;
        ShopWire.quickInventorySweep(containerId,session,++nextActionSequence,index,firstSequence);
    }

    void acceptQuickInventorySale(ServerPlayer buyer,UUID token,int sequence,int index,int id,int observed,int stateId){
        acceptQuickInventorySale(buyer,token,sequence,index,id,observed,stateId,0);
    }
    void acceptQuickInventorySale(ServerPlayer buyer,UUID token,int sequence,int index,int id,int observed,int stateId,int heldCount){
        if(!ShopQuickMoves.inventorySlot(index)||id<0||id>=catalogue.size()){
            reject("shop","quick_sale","invalid_slot_or_offer");return;
        }
        if(!activeShopAction(buyer,token,sequence)){
            reject("shop","quick_sale","stale_session_or_sequence");return;
        }
        lastActionSequence=sequence; // also consume invalid/repeated requests; they cannot be replayed later
        boolean held=heldCount>0;
        if(heldCount<0||heldCount>127){reject("shop","held_sale","invalid_cursor_count");return;}
        if(!held&&!transactionCursorClear(buyer))return;
        if(held&&!publishedCursorMatches(heldCount)){
            reject("shop","held_sale","stale_cursor");broadcastFullState();notify(buyer,"sell_failed");return;
        }
        if(refuseDisabled(buyer,id))return;
        if(ShopDeposit.hasPending(buyer)&&(held?heldSaleOrigin==null:quickSaleOrigin==null)||quickSaleAnchor!=null&&quickSaleAnchor.sweep){
            reject("shop","quick_sale","another_sale_pending");
            notify(buyer,"sell_pending");
            return;
        }
        long now=System.nanoTime();
        Slot slot=slots.get(index);
        ItemStack chosen=slot.getItem();
        if((stateId==getStateId()&&!quickInventorySales.publishedMatches(stateId,index,chosen))||
                !quickInventorySales.observe(stateId,getStateId(),now,this::inventoryAt,this::quickSaleEligible)){
            reject("shop","quick_sale","stale_published_state");
            broadcastFullState();
            notify(buyer,"sell_failed");
            return;
        }
        if(observed<=0||observed>ShopDeposit.MAX_BULK_COUNT||chosen.getCount()!=observed){
            reject("shop","quick_sale","quantity_mismatch");return;
        }
        if(matchingOfferId(chosen)!=id){reject("shop","quick_sale","offer_mismatch");return;}
        if(!slot.mayPickup(buyer)){reject("shop","quick_sale","pickup_denied");return;}
        if(!ShopResearch.knows(buyer,catalogue.get(id).stack())){reject("shop","quick_sale","not_studied");return;}
        BigInteger unit=unitPrice(id);
        if(unit.signum()<=0){reject("shop","quick_sale","unpriced");return;}
        if(!confirmSalePrice(buyer,chosen,unit))return;
        if(held&&(!ItemStack.isSameItemSameComponents(chosen,getCarried())||
                quickInventorySales.hasRequests()&&(heldQueueExpected.isEmpty()||!heldQueueMatches()))){
            reject("shop","held_sale","matching_cursor_required");notify(buyer,"sell_failed");return;
        }
        if(!held&&!heldQueueExpected.isEmpty()){reject("shop","quick_sale","gesture_changed");return;}
        if(!quickInventorySales.enqueue(index,sequence,id,observed,unit,chosen,now))return;
        if(held&&heldQueueExpected.isEmpty()){
            heldQueueOriginal=getCarried();heldQueueExpected=getCarried().copy();heldQueueTick=buyer.tickCount;
        }
        // An exact, session-bound intent only; no item or wallet mutation until the durable reservation.
        // The first normal quick move settles immediately; subsequent moves wait for its receipt.
        broadcastChanges();
    }

    private ItemStack inventoryAt(int index){return slots.get(index).getItem();}
    private void publishCursor(){
        ItemStack current=getCarried();
        if(current!=publishedCursorOriginal||!ItemStack.matches(current,publishedCursorExpected)){
            publishedCursorOriginal=current;publishedCursorExpected=current.copy();
        }
    }
    private boolean publishedCursorMatches(int count){
        ItemStack held=getCarried();
        return !held.isEmpty()&&held.getCount()==count&&held==publishedCursorOriginal&&ItemStack.matches(held,publishedCursorExpected);
    }
    private boolean heldQueueMatches(){
        ItemStack held=getCarried();
        return !heldQueueExpected.isEmpty()&&held==heldQueueOriginal&&ItemStack.matches(held,heldQueueExpected);
    }
    private void resetHeldQueue(){heldQueueOriginal=heldQueueExpected=ItemStack.EMPTY;heldQueueTick=-1;}
    private void clearQuickSales(){quickInventorySales.clear();resetHeldQueue();}

    private boolean quickSaleEligible(ItemStack stack){
        int id=matchingOfferId(stack);
        return id>=0&&unitPrice(id).signum()>0&&ShopResearch.knows(viewer,catalogue.get(id).stack());
    }

    private boolean runQuickInventoryQueue(){
        if(viewer==null||!shop)return false;
        if(viewer.containerMenu!=this||!stillValid(viewer)){
            if(quickInventorySales.hasRequests())reject("shop","quick_sale","session_or_cursor_changed");
            clearQuickSales();return false;
        }
        long now=System.nanoTime();
        if(!heldQueueExpected.isEmpty())return runHeldInventoryQueue(now);
        if(!getCarried().isEmpty()){
            if(quickInventorySales.hasRequests())reject("shop","quick_sale","session_or_cursor_changed");
            clearQuickSales();return false;
        }
        quickInventorySales.prune(now,this::inventoryAt);
        if(quickInventorySales.takeDiscarded())notify(viewer,"sell_failed");
        if(!quickInventorySales.hasRequests()||ShopDeposit.hasPending(viewer)||lastAcceptedTick==viewer.tickCount
                ||quickSaleAnchor!=null&&quickSaleAnchor.sweep)return false;
        var request=quickInventorySales.take(now,this::inventoryAt);
        if(request==null)return false;
        ServerPlayer buyer=viewer;
        int index=request.index(),sequence=request.sequence(),id=request.offer(),observed=request.expected().getCount();
        Slot slot=slots.get(index);
        ItemStack chosen=slot.getItem();
        BigInteger unit=request.unit();
        if(!request.unchanged(chosen)||!slot.mayPickup(buyer)||matchingOfferId(chosen)!=id||
                !ShopResearch.knows(buyer,catalogue.get(id).stack())||!unitPrice(id).equals(unit)){
            reject("shop","quick_sale","reserved_terms_changed");
            notify(buyer,"sell_failed");
            return false;
        }
        if(!confirmSalePrice(buyer,chosen,unit))return false;
        lastAcceptedTick=buyer.tickCount;

        // The first click is still served immediately. While its durable receipt settles,
        // native Shift+drag callbacks may enqueue more exact player-owned stacks.
        // Drain only the contiguous compatible prefix; mixed items and priced variants remain FIFO.
        var selected=new LinkedHashMap<Slot,ItemStack>();
        selected.put(slot,request.expected());
        int total=observed;
        int anchorIndex=index,anchorSequence=sequence;
        var maxCents=com.sss.cryptoexchange.economy.ExchangeRates.MAX_USDT.movePointRight(2).toBigIntegerExact();
        int maxCount=maxCents.divide(unit).min(BigInteger.valueOf(ShopDeposit.MAX_BULK_COUNT)).intValueExact();
        ShopQuickMoves.Request next;
        while((next=quickInventorySales.takeCompatible(request,now,this::inventoryAt,maxCount-total,candidate->{
            Slot candidateSlot=slots.get(candidate.index());
            ItemStack candidateStack=candidateSlot.getItem();
            return candidate.unchanged(candidateStack)&&candidateSlot.mayPickup(buyer)
                    &&matchingOfferId(candidateStack)==id
                    &&ShopResearch.knows(buyer,catalogue.get(id).stack())&&unitPrice(id).equals(unit);
        }))!=null){
            selected.put(slots.get(next.index()),next.expected());
            total+=next.expected().getCount();
            anchorIndex=next.index();
            anchorSequence=next.sequence();
        }

        // Capture the remaining real stacks before reserving this batch. The last explicit
        // click is the same anchor a subsequent double-click would have used after FIFO sales.
        // Already selected slots cannot become sweep candidates or be sold twice.
        var eligible=new ArrayList<SaleSlot>();
        for(int i=0;i<INVENTORY_END;i++){
            Slot other=slots.get(i);
            if(selected.containsKey(other))continue;
            ItemStack held=other.getItem();
            if(other.mayPickup(buyer)&&ItemStack.isSameItemSameComponents(chosen,held))
                eligible.add(new SaleSlot(i,held,held.copy()));
        }
        var anchor=new QuickSaleAnchor(UUID.randomUUID(),anchorIndex,anchorSequence,id,chosen.copyWithCount(1),unit,eligible);
        // Keep the receipt listener separate from the gesture deadline; a paid
        // first sale still shows its credit even after a queued sweep expires.
        quickSaleAnchor=anchor;
        quickSaleOrigin=anchor.origin;
        var sold=deposit.sellInventory(chosen.copyWithCount(total),unit.multiply(BigInteger.valueOf(total)),anchor.origin,
                selected);
        if(sold!=ShopDeposit.Sale.ACCEPTED){
            quickSaleAnchor=null;
            quickSaleOrigin=null;
            clearQuickSales();
            notify(buyer,sold==ShopDeposit.Sale.PENDING?"sell_pending":"sell_failed");
        }
        return sold==ShopDeposit.Sale.ACCEPTED;
    }

    /** One tick of batching for the actual native slot callbacks, never an inferred sweep. */
    private boolean runHeldInventoryQueue(long now){
        if(!heldQueueMatches()){
            if(quickInventorySales.hasRequests())notify(viewer,"sell_failed");
            reject("shop","held_sale","cursor_changed");clearQuickSales();return false;
        }
        quickInventorySales.prune(now,this::inventoryAt);
        if(quickInventorySales.takeDiscarded())notify(viewer,"sell_failed");
        if(!quickInventorySales.hasRequests()){resetHeldQueue();return false;}
        if(heldQueueTick==viewer.tickCount||lastAcceptedTick==viewer.tickCount||ShopDeposit.hasPending(viewer))return false;
        ItemStack carried=getCarried(),sample=ItemStack.EMPTY;
        BigInteger unit=null;
        int total=0;
        var selected=new LinkedHashMap<Slot,ItemStack>();
        ShopQuickMoves.Request request;
        while((request=quickInventorySales.take(now,this::inventoryAt))!=null){
            Slot slot=slots.get(request.index());ItemStack held=slot.getItem();int id=request.offer();
            if(!request.unchanged(held)||held==carried||held.getCount()>127||!ItemStack.isSameItemSameComponents(held,carried)
                    ||!slot.mayPickup(viewer)||matchingOfferId(held)!=id||
                    !ShopResearch.knows(viewer,catalogue.get(id).stack())||!unitPrice(id).equals(request.unit())){
                reject("shop","held_sale","selected_terms_changed");notify(viewer,"sell_failed");continue;
            }
            if(unit==null){unit=request.unit();sample=held.copyWithCount(1);}
            if(!unit.equals(request.unit())){reject("shop","held_sale","price_conflict");continue;}
            total+=held.getCount();
            if(total>ShopDeposit.MAX_BULK_COUNT){resetHeldQueue();notify(viewer,"sell_failed");return false;}
            selected.put(slot,request.expected());
        }
        resetHeldQueue();
        if(total<1||unit==null||!confirmSalePrice(viewer,sample,unit))return false;
        BigInteger cents=unit.multiply(BigInteger.valueOf(total));UUID origin=UUID.randomUUID();
        if(!deposit.readyForHeldSale(cents,origin)){
            reject("shop","held_sale","monetary_checkpoint_not_ready");notify(viewer,"sell_pending");return false;
        }
        var witness=CursorSaleWitness.arm(viewer,this,cursorWitness);
        if(witness==null){reject("shop","held_sale","cursor_evidence_refused");notify(viewer,"sell_held");return false;}
        cursorWitness=witness;
        lastAcceptedTick=viewer.tickCount;
        heldSaleOrigin=origin;
        var sold=deposit.sellInventoryHeld(sample.copyWithCount(total),cents,heldSaleOrigin,selected,witness);
        if(sold!=ShopDeposit.Sale.ACCEPTED){
            if(!ShopDeposit.hasPending(viewer)&&selected.entrySet().stream().allMatch(row->ItemStack.matches(row.getKey().getItem(),row.getValue()))
                    &&witness.retireUntouched())cursorWitness=null;
            heldSaleOrigin=null;clearQuickSales();
            notify(viewer,sold==ShopDeposit.Sale.PENDING?"sell_pending":"sell_failed");
        }
        return sold==ShopDeposit.Sale.ACCEPTED;
    }

    void acceptQuickInventorySweep(ServerPlayer buyer,UUID token,int sequence,int index,int firstSequence){
        if(!activeShopAction(buyer,token,sequence)){reject("shop","quick_sweep","stale_session_or_sequence");return;}
        var anchor=quickSaleAnchor;
        if(quickInventorySales.hasRequests()||anchor==null||anchor.sweep||anchor.index!=index||anchor.sequence!=firstSequence
                ||System.nanoTime()-anchor.started>QUICK_SWEEP_CLICK_NS||!getCarried().isEmpty()
                ||!slots.get(index).getItem().isEmpty()){
            reject("shop","quick_sweep","stale_or_busy_gesture");return;
        }
        lastActionSequence=sequence; // Capture only intent; reservation remains rate limited.
        clearQuickSales();
        anchor.sweep=true;
        broadcastChanges();
    }

    private void runQuickInventorySweep(){
        if(viewer==null||quickSaleAnchor==null&&quickSaleOrigin==null)return;
        if(viewer.containerMenu!=this||!stillValid(viewer)){
            quickSaleAnchor=null;
            quickSaleOrigin=null;
            return;
        }
        boolean pending=ShopDeposit.hasPending(viewer);
        var anchor=quickSaleAnchor;
        if(!pending)quickSaleOrigin=null;
        if(anchor==null)return;
        if((!anchor.credited&&!pending)||System.nanoTime()-anchor.started>
                (anchor.sweep?QUICK_SWEEP_MAX_NS:QUICK_SWEEP_CLICK_NS)){
            quickSaleAnchor=null;
            return;
        }
        // Once changed, a slot cannot become eligible again by returning to
        // the same visible count while the journal is settling.
        for(var candidate:anchor.eligible)
            if(!unchangedSaleSlot(slots.get(candidate.index()),candidate))
                anchor.changedSlots|=1L<<candidate.index();
        if(!anchor.sweep||!anchor.credited||pending||lastAcceptedTick==viewer.tickCount)return;
        quickSaleAnchor=null; // One attempt per gesture, even if a slot has since changed.
        if(!getCarried().isEmpty()||!slots.get(anchor.index).getItem().isEmpty()
                ||matchingOfferId(anchor.sample)!=anchor.offer||!unitPrice(anchor.offer).equals(anchor.unit)
                ||!ShopResearch.knows(viewer,catalogue.get(anchor.offer).stack()))return;

        var selected=new LinkedHashMap<Slot,ItemStack>();
        int total=0;
        for(var candidate:anchor.eligible){
            Slot slot=slots.get(candidate.index());
            if((anchor.changedSlots&(1L<<candidate.index()))!=0
                    ||!unchangedSaleSlot(slot,candidate)||!slot.mayPickup(viewer))continue;
            total+=candidate.expected().getCount();
            if(total>ShopDeposit.MAX_BULK_COUNT)return;
            selected.put(slot,candidate.expected());
        }
        if(total<=0||!confirmSalePrice(viewer,anchor.sample,anchor.unit))return;
        lastAcceptedTick=viewer.tickCount;
        var sold=deposit.sellInventory(anchor.sample.copyWithCount(total),anchor.unit.multiply(BigInteger.valueOf(total)),
                session,selected);
        if(sold!=ShopDeposit.Sale.ACCEPTED)
            notify(viewer,sold==ShopDeposit.Sale.PENDING?"sell_pending":"sell_failed");
    }

    private static boolean unchangedSaleSlot(Slot slot,SaleSlot candidate){
        ItemStack held=slot.getItem();
        return held==candidate.original()&&ItemStack.matches(held,candidate.expected());
    }

    void requestDepositAction(int quantity){
        if(viewer!=null||!shop||!offersReady())return;
        int id=depositOfferId(),offered=deposited().getCount();
        if(id<0)return;
        if(!isStudied(id)||quantity<1||quantity>offered||depositUnitPrice().signum()<=0)return;
        ShopWire.deposit(containerId,session,++nextActionSequence,id,offered,quantity,depositGeneration);
    }
    boolean offersReady(){return displayOffers.size()==expectedOffers;}

    boolean isStudied(int id){return shop&&isPriceOfferStudied(id);}

    boolean isPriceOfferStudied(int id){return offersReady()&&id>=0&&id<displayOffers.size()&&studied.get(id);}

    int learnedCount(){return studied.cardinality();}
    long learnedRevision(){return learnedRevision;}

    int studyRequired(int id){return validDisplayOffer(id)&&!isCashStudyOffer(id)?1:0;}

    private static boolean isBasicRig(ItemStack stack){
        return !stack.isEmpty()&&BASIC_RIG_ID.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    private static boolean isServerRig(ItemStack stack){
        return !stack.isEmpty()&&SERVER_RIG_ID.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    static Component studyPrerequisiteMessage(ItemStack prerequisite,boolean compact){
        var id=BuiltInRegistries.ITEM.getKey(prerequisite.getItem());
        if(id!=null&&CryptoEconomy.ID.equals(id.getNamespace())&&com.sss.mining.MiningIds.gpuPath(id.getPath()))
            return Component.translatable("crypto_economy.shop.study_gpu_requires"+(compact?"_short":""),prerequisite.getHoverName());
        String key=isBasicRig(prerequisite)?"study_server_requires_basic":"study_rig_requires_asic";
        return Component.translatable("crypto_economy.shop."+key+(compact?"_short":""));
    }

    ItemStack missingStudyPrerequisite(int id){
        var offers=viewer==null?displayOffers:catalogue;
        return id<0||id>=offers.size()?ItemStack.EMPTY:missingStudyPrerequisite(offers.get(id).stack());
    }

    static Item studyPrerequisiteItem(ItemStack sample){
        var requiredId=isBasicRig(sample)?ASIC_ID:isServerRig(sample)?BASIC_RIG_ID:null;
        if(requiredId==null&&!sample.isEmpty()){
            var id=BuiltInRegistries.ITEM.getKey(sample.getItem());
            if(id!=null&&CryptoEconomy.ID.equals(id.getNamespace())){
                String prev=com.sss.mining.MiningIds.gpuPrerequisitePath(id.getPath());
                if(prev!=null)requiredId=net.minecraft.resources.Identifier.fromNamespaceAndPath(CryptoEconomy.ID,prev);
            }
        }
        if(requiredId==null)return null;
        Item item=BuiltInRegistries.ITEM.getValue(requiredId);
        if(item==null||item==net.minecraft.world.item.Items.AIR)
            throw new IllegalStateException("Mining research prerequisite is not registered: "+requiredId);
        return item;
    }

    private ItemStack missingStudyPrerequisite(ItemStack sample){
        Item item=studyPrerequisiteItem(sample);
        if(item==null)return ItemStack.EMPTY;
        ItemStack required=new ItemStack(item);
        if(viewer!=null)return ShopResearch.knows(viewer,required)?ItemStack.EMPTY:required;
        int offer=offerIndex.getOrDefault(FireworkPrices.key(new ItemStack(item)),-1);
        return isPriceOfferStudied(offer)?ItemStack.EMPTY:required;
    }

    private static boolean cashOnlyStudy(ItemStack stack){
        return isBasicRig(stack)||isServerRig(stack)||ASIC_ID.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()))||GpuShopPolicy.researchUnits(stack)>0;
    }

    boolean isCashStudyOffer(int id){
        var offers=viewer==null?displayOffers:catalogue;
        return shop&&id>=0&&id<offers.size()&&cashOnlyStudy(offers.get(id).stack());
    }

    BigInteger studyFee(int id){return validDisplayOffer(id)?studyPrice(id):BigInteger.ZERO;}

    private BigInteger studyPrice(int id){
        var offers=viewer==null?displayOffers:catalogue;
        return id<0||id>=offers.size()?BigInteger.ZERO:studyPrice(offers.get(id));
    }

    private boolean studyPerk(){
        var category=com.sss.cryptoeconomy.achievement.AchievementRules.Category.SHOP;
        return viewer==null?AchievementClientState.hasNetherite(category):AchievementProgress.hasNetherite(viewer,category);
    }
    private BigInteger studyPrice(LaptopCatalog.Offer offer){
        int bundle=offer.stack().getCount();
        if(bundle<=0||offer.cents().signum()<=0)return BigInteger.ZERO;
        if(isBasicRig(offer.stack()))return BASIC_RIG_STUDY_CENTS;
        if(isServerRig(offer.stack()))return SERVER_RIG_STUDY_CENTS;
        if(ASIC_ID.equals(BuiltInRegistries.ITEM.getKey(offer.stack().getItem())))return ASIC_STUDY_CENTS;
        var gpuFee=GpuShopPolicy.researchFee(offer.stack(),offer.cents(),bundle);
        if(gpuFee!=null)return gpuFee;
        boolean perk=studyPerk();
        int units=ShopResearchCost.surchargeUnits(
                offer.stack().getMaxStackSize(),ShopResearchCost.required(offer.stack(),perk),perk);
        return ShopResearchCost.price(offer.cents(),bundle,units);
    }

    int studyAvailable(int id){
        if(!validDisplayOffer(id)||isCashStudyOffer(id))return 0;
        return ShopResearch.find(inventory,displayOffers.get(id).stack())<0?0:1;
    }

    private boolean validDisplayOffer(int id){return shop&&offersReady()&&id>=0&&id<displayOffers.size();}

    static boolean canUse(ServerPlayer player,BlockPos pos){
        if(!player.isAlive()||player.isSpectator())return false;
        if(pos==null)return CryptoEconomyCommands.canOpenGui(player);
        return player.level().hasChunkAt(pos)
                &&player.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5)<=64
                &&LaptopBlock.isOpen(player.level().getBlockState(pos));
    }

    static boolean openCommandGui(ServerPlayer player){
        if(!canUse(player,null))return false;
        openLauncher(player,null);
        return player.containerMenu instanceof LaptopMenu menu&&!menu.shop&&menu.laptop==null;
    }

    static void openLauncher(ServerPlayer player,BlockPos pos){
        openLauncher(player,pos,false);
    }

    static void openLauncher(ServerPlayer player,BlockPos pos,boolean startup){
        if(canUse(player,pos))open(player,pos,List.of(),false,startup);
    }

    static boolean openShop(ServerPlayer player,BlockPos pos){
        if(!canUse(player,pos))return false;
        open(player,pos,LaptopCatalog.snapshot(player.level().getServer()),true,false);
        return true;
    }

    private static void open(ServerPlayer player,BlockPos pos,List<LaptopCatalog.Offer> catalogue,boolean shop,boolean startup){
        if(!canUse(player,pos)||shop&&!com.sss.cryptoexchange.economy.TeamWallet.routingAvailable(player.level().getServer()))return;
        UUID token=UUID.randomUUID();
        var balance=shop?com.sss.cryptoexchange.economy.TeamWallet.shopBalance(player.level().getServer(),player.getUUID()):BigInteger.ZERO;
        player.openMenu(LaptopMenuProvider.forLaptop(player,true,
                (id,inventory,ignored)->new LaptopMenu(id,pos,token,shop,startup,player,inventory,catalogue,catalogue.size(),balance),
                Component.translatable(shop?"crypto_economy.shop.title":"crypto_economy.laptop.title")),
                buffer->{
                    buffer.writeBoolean(pos!=null);
                    if(pos!=null)buffer.writeBlockPos(pos);
                    buffer.writeBoolean(shop);
                    buffer.writeBoolean(startup);
                    buffer.writeUUID(token);
                    if(shop)buffer.writeUtf(balance.toString(),32);
                    buffer.writeVarInt(catalogue.size());
                });
        // The separate, bounded packets follow the menu-open packet on the same connection.
        if(player.containerMenu instanceof LaptopMenu opened&&opened.session.equals(token)){
            if(pos!=null)LaptopBlock.keepScreenOn(player.level(),pos);
            if(shop)ShopWire.syncAutoDeposit(player,opened.containerId,token,opened.autoDeposit);
            for(int start=0;start<catalogue.size();start+=ShopWire.CHUNK){
                var rows=catalogue.subList(start,Math.min(start+ShopWire.CHUNK,catalogue.size()));
                long learnedMask=0L;
                for(int i=0;i<rows.size();i++){
                    if(ShopResearch.knows(player,rows.get(i).stack()))learnedMask|=1L<<i;
                }
                ShopWire.offers(player,opened.containerId,token,start,rows,learnedMask);
            }
        }
    }

    static LaptopMenu fromNetwork(int id,Inventory inventory,FriendlyByteBuf buffer){
        BlockPos pos=buffer.readBoolean()?buffer.readBlockPos():null;
        boolean shop=buffer.readBoolean(),startup=buffer.readBoolean();
        UUID session=buffer.readUUID();
        BigInteger balance=shop?new BigInteger(buffer.readUtf(32)):BigInteger.ZERO;
        int n=buffer.readVarInt();
        if(balance.signum()<0||n<0||n>BuiltInRegistries.ITEM.stream().toList().size())
            throw new IllegalArgumentException("Invalid laptop catalogue header");
        return new LaptopMenu(id,pos,session,shop,startup,null,inventory,List.of(),n,balance);
    }

    void acceptOffers(UUID token,int start,List<LaptopCatalog.Offer> rows,long learnedMask){
        if(viewer!=null||offersReady()||!session.equals(token)||start!=receiving.size()
                ||rows.size()>expectedOffers-start)return;
        receiving.addAll(rows);
        if(applyResearchMask(studied,start,rows.size(),learnedMask))learnedRevision++;
        if(receiving.size()==expectedOffers){
            displayOffers=List.copyOf(receiving);
            indexOffers(displayOffers);
            receiving.clear();
        }
    }

    BigInteger takeCreditedSale(){return creditedSales.pollFirst();}

    private boolean rememberSale(UUID receipt){
        if(!saleReceipts.add(receipt))return false;
        if(saleReceipts.size()>128)saleReceipts.remove(saleReceipts.iterator().next());
        return true;
    }

    void acceptCreditedSale(UUID token,UUID receipt,BigInteger cents){
        if(viewer!=null||!shop||!session.equals(token)||cents.signum()<=0||!rememberSale(receipt))return;
        if(creditedSales.size()>=32)cents=cents.add(creditedSales.removeLast());
        creditedSales.addLast(cents);
    }

    void confirmedSale(UUID origin,UUID receipt,BigInteger cents){
        boolean quick=origin!=null&&origin.equals(quickSaleOrigin),held=origin!=null&&origin.equals(heldSaleOrigin);
        if(viewer==null||!shop||(!session.equals(origin)&&!quick&&!held)||viewer.containerMenu!=this||!stillValid(viewer)
                ||receipt==null||cents.signum()<=0||!rememberSale(receipt))return;
        if(quick){
            quickSaleOrigin=null;
            var anchor=quickSaleAnchor;
            if(anchor!=null&&anchor.origin.equals(origin))anchor.credited=true;
        }
        if(held)heldSaleOrigin=null;
        refreshBalanceAsync(viewer);
        ShopWire.creditedSale(viewer,containerId,session,receipt,cents);
    }

    void acceptBalance(UUID token,BigInteger cents){
        if(viewer==null&&shop&&session.equals(token)&&cents.signum()>=0)balance=cents;
    }

    void acceptStudied(UUID token,int id){
        if(viewer==null&&session.equals(token)&&validDisplayOffer(id)){
            // Research remains item-based, including all lengths of the same plain rocket.
            Item item=displayOffers.get(id).stack().getItem();
            boolean changed=false;
            for(int i=0;i<displayOffers.size();i++)if(displayOffers.get(i).stack().is(item)&&!studied.get(i)){studied.set(i);changed=true;}
            if(changed)learnedRevision++;
        }
    }

    void acceptResearchMask(UUID token,int start,int count,long mask){
        if(viewer!=null||!shop||!session.equals(token)||!offersReady()||start<0||count<1||count>ShopWire.CHUNK
                || start>displayOffers.size()-count)return;
        if(applyResearchMask(studied,start,count,mask))learnedRevision++;
    }

    /** Return true for any changed offer, even when total cardinality is unchanged. */
    static boolean applyResearchMask(BitSet target,int start,int count,long mask){
        boolean changed=false;
        for(int i=0;i<count;i++){
            boolean next=(mask&(1L<<i))!=0;
            if(target.get(start+i)!=next){target.set(start+i,next);changed=true;}
        }
        return changed;
    }

    void syncResearchMask(ServerPlayer player){
        if(viewer!=player||!shop||player.containerMenu!=this)return;
        for(int start=0;start<catalogue.size();start+=ShopWire.CHUNK){
            int count=Math.min(ShopWire.CHUNK,catalogue.size()-start);
            long mask=0;
            for(int i=0;i<count;i++)if(ShopResearch.knows(player,catalogue.get(start+i).stack()))mask|=1L<<i;
            ShopWire.researchMask(player,containerId,session,start,count,mask);
        }
    }

    void requestPurchase(int offer,int quantity){
        if(viewer==null&&!offerBlocked(offer)&&isStudied(offer)&&quantity>=1&&quantity<=MAX_QUANTITY){
            ShopWire.buy(containerId,session,++nextActionSequence,offer,quantity);
        }
    }

    BigInteger quickPurchasePrice(int id){
        return validDisplayOffer(id)?quickPrice(displayOffers.get(id),1):BigInteger.ZERO;
    }

    private static int quickInventoryQuantity(LaptopCatalog.Offer offer,Inventory inv,BigInteger balance){
        ItemStack item=offer.stack();
        return ShopPurchasePreview.maxQuickItems(balance,offer.cents(),item.getCount(),item.getMaxStackSize(),
                inventoryCapacity(inv,item));
    }

    private static BigInteger quickPrice(LaptopCatalog.Offer offer,int quantity){
        int bundle=offer.stack().getCount();
        if(bundle<=0||offer.cents().signum()<=0||quantity<=0)return BigInteger.ZERO;
        var total=offer.cents().multiply(BigInteger.valueOf(quantity));
        var exact=total.divideAndRemainder(BigInteger.valueOf(bundle));
        return exact[1].signum()==0?exact[0]:BigInteger.ZERO;
    }

    boolean canQuickPurchase(int id,boolean intoInventory){
        if(viewer!=null||offerBlocked(id)||!isStudied(id))return false;
        var offer=displayOffers.get(id);
        if(intoInventory)return quickInventoryQuantity(offer,inventory,balance)>0;
        BigInteger cents=quickPrice(offer,1);
        return cents.signum()>0&&balance.compareTo(cents)>=0&&inventoryCapacity(inventory,offer.stack())>0;
    }

    void acceptQuickPurchaseReceipt(UUID token,int id,int quantity){
        if(viewer==null&&shop&&session.equals(token)&&validDisplayOffer(id)
                &&quantity>0&&quantity<=Math.min(64,displayOffers.get(id).stack().getMaxStackSize())){
            lastBoughtOffer=id;
            lastBoughtQuantity=quantity;
            quickReceiptAt=net.minecraft.util.Util.getMillis();
        }
    }

    int justBoughtCount(int id){
        return id==lastBoughtOffer&&net.minecraft.util.Util.getMillis()-quickReceiptAt<850?lastBoughtQuantity:0;
    }

    boolean justBought(int id){return justBoughtCount(id)>0;}

    void requestQuickPurchase(int id,boolean intoInventory){
        if(canQuickPurchase(id,intoInventory))ShopWire.quickBuy(containerId,session,++nextActionSequence,id,intoInventory);
    }



    static void refreshShopAccounts(net.minecraft.server.MinecraftServer server){
        if(server==null||!server.isSameThread())return;
        for(var player:server.getPlayerList().getPlayers())
            if(player.containerMenu instanceof LaptopMenu menu&&menu.staleShopFunding(player))player.closeContainer();
    }
    boolean staleShopFunding(ServerPlayer player){
        if(!shop||player!=viewer)return false;
        var server=player.level().getServer();
        return !com.sss.cryptoexchange.economy.TeamWallet.routingAvailable(server)||
                !java.util.Objects.equals(shopFundingTeam,com.sss.cryptoexchange.economy.TeamWallet.activeShopTeam(server,player.getUUID()));
    }
    @Override public boolean stillValid(Player player){
        return player instanceof ServerPlayer server?server==viewer&&origin!=null&&origin.valid(server)&&!staleShopFunding(server)
                :viewer==null&&player.isAlive();
    }

    private boolean canQuickDeposit(ItemStack stack){
        int id=matchingOfferId(stack,false);
        if(id<0)return false;
        boolean learned=viewer==null?isStudied(id):ShopResearch.knows(viewer,catalogue.get(id).stack());
        // Studied items only use the dedicated quick sale path; vanilla quick
        // move cannot mistakenly stage one while the client is still syncing.
        if(learned||isCashStudyOffer(id)||studyPrice(id).signum()<=0)return false;
        ItemStack current=deposited();
        return current.isEmpty()||ItemStack.isSameItemSameComponents(stack,current)
                &&current.getCount()<Math.min(slots.get(DEPOSIT_SLOT).getMaxStackSize(stack),stack.getMaxStackSize());
    }

    @Override public ItemStack quickMoveStack(Player player,int index){
        if(!shop||index<0||index>DEPOSIT_SLOT)return ItemStack.EMPTY;
        Slot slot=slots.get(index);
        if(!slot.hasItem())return ItemStack.EMPTY;
        ItemStack stack=slot.getItem(),original=stack.copy();
        boolean moved=index==DEPOSIT_SLOT?moveItemStackTo(stack,0,INVENTORY_END,false):
                canQuickDeposit(stack)&&moveItemStackTo(stack,DEPOSIT_SLOT,DEPOSIT_SLOT+1,false);
        if(!moved||stack.getCount()==original.getCount())return ItemStack.EMPTY;
        if(stack.isEmpty())slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player,stack);
        return original;
    }

    @Override public void clicked(int index,int button,ContainerInput type,Player player){
        boolean observe=shop&&viewer!=null&&player==viewer&&stillValid(viewer);
        CursorSaleWitness releasing=player==viewer?cursorWitness:null;
        int localBefore=0;
        boolean internal=type!=ContainerInput.THROW&&(type!=ContainerInput.PICKUP||index>=0);
        if(releasing!=null){
            if(!releasing.exact(viewer,getCarried())){
                releasing.invalidate();cursorWitness=null;releasing=null;
            }else{
                if(!releasing.beforeRelease()){notify(viewer,"sell_held");return;}
                localBefore=releasing.localMatchingCount();
            }
        }
        // A separate vanilla inventory operation ends the gesture even if the
        // player restores identical items before the next broadcast.
        boolean noOpQuick=observe&&type==ContainerInput.QUICK_MOVE&&ShopQuickMoves.inventorySlot(index)
                &&getCarried().isEmpty()&&!canQuickDeposit(inventoryAt(index));
        if(observe&&!noOpQuick){
            quickSaleAnchor=null;
            if(quickInventorySales.hasRequests())notify(viewer,"sell_failed");
            clearQuickSales();
        }
        ItemStack before=observe?deposited().copy():ItemStack.EMPTY;
        try{super.clicked(index,button,type,player);}
        finally{
            if(releasing!=null&&!releasing.finishRelease(localBefore,internal))cursorWitness=null;
        }
        if(!observe||viewer.containerMenu!=this)return;
        ItemStack after=deposited();
        boolean same=ItemStack.isSameItemSameComponents(before,after);
        if(same&&before.getCount()==after.getCount())return;
        // Observe only deliberate vanilla slot mutations; withdrawal cancels, and research itself is not a click.
        depositGeneration++;
        boolean lockedHardware=cashOnlyStudy(after)&&!ShopResearch.knows(viewer,after);
        queuedAuto=autoDeposit&&!lockedHardware&&!after.isEmpty()&&(!same||after.getCount()>before.getCount())
                ?after.copy():ItemStack.EMPTY;
        queuedAutoTick=viewer.tickCount;
    }

    @Override public void removed(Player player){
        CursorSaleWitness releasing=player==viewer?cursorWitness:null;
        int localBefore=0;
        if(releasing!=null){
            if(releasing.beforeRelease())localBefore=releasing.localMatchingCount();
            else {releasing.mandatoryHold();releasing=null;}
        }
        cursorWitness=null;
        clearQuickSales();
        quickSaleAnchor=null;
        quickSaleOrigin=null;
        clientQuickSaleSlot=-1;
        queuedAuto=ItemStack.EMPTY;
        super.removed(player);
        if(deposit!=null&&player instanceof ServerPlayer){
            clearContainer(player,deposit);
            deposit.setChanged();
        }
        if(releasing!=null)releasing.finishRelease(localBefore,player.isAlive()&&
                player instanceof ServerPlayer server&&!server.hasDisconnected());
    }

    void cursorLogout(){
        clearQuickSales();
        if(cursorWitness!=null){cursorWitness.reserveLogout();cursorWitness=null;}
    }
    void cursorDeath(){
        clearQuickSales();
        if(cursorWitness==null)return;
        if(!cursorWitness.beforeRelease()){cursorWitness.mandatoryHold();cursorWitness=null;}
        // Death and the respawn packet may replace this player before the usual invalid-menu tick.
        // Perform the same native close while the old actual carried object is still reachable.
        if(viewer!=null&&viewer.containerMenu==this)viewer.closeContainer();
    }

    @Override public boolean clickMenuButton(Player player,int index){
        if(!(player instanceof ServerPlayer buyer)||buyer.containerMenu!=this||!stillValid(buyer))return false;
        if(!shop){
            if(index==REALTY_DISPLAY){
                if(!realtyAppEnabled())return false;
                displayingRealty=true;
                return true;
            }
            if(index==DESKTOP_DISPLAY){displayingRealty=false;return true;}
            if(index==EXCHANGE)return com.sss.cryptoexchange.economy.ExchangeMenu.open(buyer,origin);
            if(index==GAMES){
                if(!GamblingApp.laptopAppEnabled()){
                    notify(buyer,"games_unavailable");
                    return false;
                }
                return com.sss.gambling.GamblingServer.openLaptop(buyer,origin);
            }
            if(index==PAYOUT)return MiningPayoutMenu.open(buyer,laptop);
            if(index==SHOP)return openShop(buyer,laptop);
            return false;
        }
        if(index==BACK){openLauncher(buyer,laptop);return true;}
        return false;
    }

    private boolean acceptShopAction(ServerPlayer buyer,UUID token,int sequence,int id){
        return id>=0&&id<catalogue.size()&&acceptShopAction(buyer,token,sequence)&&!refuseDisabled(buyer,id);
    }

    private boolean activeShopAction(ServerPlayer buyer,UUID token,int sequence){
        return buyer==viewer&&buyer.containerMenu==this&&shop&&session.equals(token)&&stillValid(buyer)
                &&sequence>lastActionSequence;
    }

    private boolean acceptShopAction(ServerPlayer buyer,UUID token,int sequence){
        if(!activeShopAction(buyer,token,sequence)){
            reject("shop","action","stale_session_or_sequence");return false;
        }
        if(lastAcceptedTick==buyer.tickCount){reject("shop","action","same_tick_limit");return false;}
        clearQuickSales();
        lastActionSequence=sequence;
        lastAcceptedTick=buyer.tickCount;
        return true;
    }

    void acceptStudy(ServerPlayer buyer,UUID token,int sequence,StudyQuote quote,boolean withStack){
        int id=quote.offerId();
        if(!acceptShopAction(buyer,token,sequence,id))return;
        if(!transactionCursorClear(buyer))return;
        ItemStack canonical=catalogue.get(id).stack();
        if(ShopResearch.knows(buyer,canonical)){ShopWire.studied(buyer,containerId,session,id);return;}
        // An applied but unproved study must not consume/pay a second time.
        if(ShopResearch.pending(buyer,canonical)){notify(buyer,"recovery_pending");return;}
        ItemStack prerequisite=missingStudyPrerequisite(canonical);
        if(!prerequisite.isEmpty()){
            buyer.sendSystemMessage(studyPrerequisiteMessage(prerequisite,false),true);
            return;
        }
        BigInteger fee=studyPrice(id);
        if(fee.signum()<=0||!fee.equals(quote.fee()))return;
        if(isCashStudyOffer(id)){
            // Hardware research is payment-only; no old deposit or stack path can
            // claim the recipe, even if the request comes from a modified GUI.
            if(withStack||quote.deposit()||quote.generation()!=0||quote.observed()!=0)return;
            var live=LaptopCatalog.shopOffer(buyer.level().getServer(),canonical);
            if(live==null||!fee.equals(studyPrice(live))){
                notify(buyer,"study_price_unavailable");
                return;
            }
            var proof=new ShopPurchaseEvidence(buyer.registryAccess()).study(itemId(canonical));
            if(!applyPaid(buyer,sequence,canonical,1,fee,true,proof,()->ShopResearch.markPending(buyer,canonical)))return;
            // Unlocking via the catalogue must not trigger sale of a GPU left in the manual slot.
            if(ItemStack.isSameItemSameComponents(queuedAuto,canonical))queuedAuto=ItemStack.EMPTY;
            ShopResearch.publishCommitted(buyer);
            finishStudy(buyer,id,canonical,false);
            return;
        }
        Inventory inv=buyer.getInventory();
        if(withStack){
            if(ShopDeposit.hasPending(buyer)||!ShopRecovery.ready(buyer)){notify(buyer,"recovery_pending");return;}
            int required=ShopResearchCost.required(canonical,studyPerk());
            if(required<=1)return;
            int fromDeposit=0;
            if(quote.deposit()){
                var source=deposited();
                if(depositGeneration!=quote.generation()||depositStudyId()!=id||source.getCount()!=quote.observed())return;
                fromDeposit=Math.min(required,source.getCount());
            }else if(quote.generation()!=0||quote.observed()!=0)return;
            int fromInventory=required-fromDeposit;
            if(!ShopResearch.consume(inv,canonical,fromInventory)){
                notify(buyer,"study_stack_missing");return;
            }
            if(fromDeposit>0){
                var source=deposited();
                queuedAuto=ItemStack.EMPTY;
                deposit.setItem(0,source.copyWithCount(source.getCount()-fromDeposit));
                depositGeneration++;
            }
            ShopResearch.markPending(buyer,canonical);
            ShopResearch.publishStackStudy(buyer,canonical,quote.deposit()?deposited():null);
            finishStudy(buyer,id,canonical,quote.deposit());
            return;
        }
        int slot=-1;
        ItemStack source;
        if(quote.deposit()){
            source=deposited();
            if(depositGeneration!=quote.generation()||depositStudyId()!=id||source.getCount()!=quote.observed())return;
        }else{
            if(quote.generation()!=0||quote.observed()!=0)return;
            slot=ShopResearch.find(inv,canonical);
            if(slot<0){notify(buyer,"study_missing");return;}
            source=inv.getItem(slot);
        }
        if(source.isEmpty())return;
        // Paid study must reject a stale displayed fee for all items, not just unstackable equipment.
        var live=LaptopCatalog.shopOffer(buyer.level().getServer(),canonical);
        if(live==null||!fee.equals(studyPrice(live))){
            notify(buyer,"study_price_unavailable");
            return;
        }
        ItemStack remains=source.getCount()==1?ItemStack.EMPTY:source.copyWithCount(source.getCount()-1);
        int inventorySlot=slot;
        var proof=new ShopPurchaseEvidence(buyer.registryAccess()).study(itemId(canonical));
        if(quote.deposit())proof.deposit(remains);else proof.slot(inventorySlot,remains);
        if(!applyPaid(buyer,sequence,canonical,1,fee,true,proof,()->{
            if(quote.deposit()){
                queuedAuto=ItemStack.EMPTY;
                deposit.setItem(0,remains);
                depositGeneration++;
            }else{
                inv.setItem(inventorySlot,remains);
                inv.setChanged();
            }
            ShopResearch.markPending(buyer,canonical);
        }))return;
        ShopResearch.publishCommitted(buyer);
        finishStudy(buyer,id,canonical,quote.deposit());
    }

    private void finishStudy(ServerPlayer buyer,int id,ItemStack canonical,boolean fromDeposit){
        try{AchievementProgress.shopStudied(buyer);}catch(RuntimeException error){com.mojang.logging.LogUtils.getLogger().debug("Achievement update failed",error);}
        if(fromDeposit&&autoDeposit&&!deposited().isEmpty()&&depositOfferId()==id){
            queuedAuto=deposited().copy();
            queuedAutoTick=buyer.tickCount;
        }
        broadcastChanges();
        refreshBalance(buyer);
        ShopWire.studied(buyer,containerId,session,id);
        notify(buyer,"study_complete");
    }

    void acceptDeposit(ServerPlayer buyer,UUID token,int sequence,int id,int observed,int quantity,int generation){
        if(!acceptShopAction(buyer,token,sequence,id)||id!=depositOfferId()||depositGeneration!=generation)return;
        ItemStack stack=deposited(),canonical=catalogue.get(id).stack();
        if(observed<=0||stack.getCount()!=observed||!ShopResearch.knows(buyer,canonical))return;
        queuedAuto=ItemStack.EMPTY;
        sellDeposit(buyer,id,quantity);
    }

    private void runQueuedAuto(){
        if(!autoDeposit||queuedAuto.isEmpty()||viewer==null||viewer.containerMenu!=this
                ||!stillValid(viewer)||viewer.tickCount==queuedAutoTick||viewer.tickCount==lastAcceptedTick)return;
        ItemStack expected=queuedAuto;
        ItemStack stack=deposited();
        if(stack.isEmpty()||stack.getCount()!=expected.getCount()||!ItemStack.isSameItemSameComponents(stack,expected)){
            queuedAuto=ItemStack.EMPTY;
            return;
        }
        // Do not discard an otherwise valid queued auto sale, spam messages, or move the held stack.
        if(ShopDeposit.hasPending(viewer)||!ShopRecovery.cursorClear(getCarried()))return;
        queuedAuto=ItemStack.EMPTY;
        int id=depositOfferId();
        if(id<0)return;
        ItemStack canonical=catalogue.get(id).stack();
        if(!ShopResearch.knows(viewer,canonical)){
            if(isCashStudyOffer(id)||depositStudyId()!=id)return;
            BigInteger fee=studyPrice(id);
            if(fee.signum()>0)ShopWire.promptStudy(viewer,containerId,session,
                    new StudyQuote(id,true,stack.getCount(),depositGeneration,fee));
            return;
        }
        if(unitPrice(id).signum()<=0)return;
        lastAcceptedTick=viewer.tickCount;
        sellDeposit(viewer,id,stack.getCount());
    }

    private boolean transactionCursorClear(ServerPlayer buyer){
        if(ShopRecovery.cursorClear(buyer.containerMenu.getCarried()))return true;
        reject("shop","transaction","cursor_not_empty");
        notify(buyer,"empty_cursor");
        return false;
    }

    private void sellDeposit(ServerPlayer buyer,int id,int quantity){
        if(!transactionCursorClear(buyer))return;
        int observed=deposited().getCount();
        if(quantity<1||quantity>observed)return;
        BigInteger unit=unitPrice(id);
        if(unit.signum()<=0)return;
        if(!confirmSalePrice(buyer,deposited(),unit))return;
        BigInteger amount=unit.multiply(BigInteger.valueOf(quantity));
        var sold=deposit.sell(quantity,amount,session);
        if(deposited().getCount()!=observed)depositGeneration++;
        broadcastChanges();
        if(sold!=ShopDeposit.Sale.ACCEPTED)
            notify(buyer,sold==ShopDeposit.Sale.PENDING?"sell_pending":"sell_failed");
    }

    void depositRefunded(){depositGeneration++;}

    void acceptQuickPurchase(ServerPlayer buyer,UUID token,int sequence,int id,boolean intoInventory){
        if(id<0||id>=catalogue.size()||!activeShopAction(buyer,token,sequence))return;
        lastActionSequence=sequence;
        if(lastQuickPurchaseTick!=buyer.tickCount){lastQuickPurchaseTick=buyer.tickCount;quickPurchasesThisTick=0;}
        // Network batches can bring several deliberate clicks into a single tick.
        if(quickPurchasesThisTick>=8)return;
        quickPurchasesThisTick++;
        lastAcceptedTick=buyer.tickCount;
        if(refuseDisabled(buyer,id))return;
        var offer=catalogue.get(id);
        ItemStack item=offer.stack();
        if(!ShopResearch.knows(buyer,item)){notify(buyer,"study_required");return;}
        if(!currentPurchaseQuote(buyer,offer))return;
        Inventory inv=buyer.getInventory();
        int quantity=1;
        if(intoInventory){
            BigInteger available=com.sss.cryptoexchange.economy.TeamWallet.shopBalance(buyer.level().getServer(),buyer.getUUID());
            quantity=quickInventoryQuantity(offer,inv,available);
            if(quantity==0){
                BigInteger minimum=ShopPurchasePreview.quickLotPrice(offer.cents(),item.getCount());
                if(minimum.signum()>0){
                    if(available.compareTo(minimum)<0){
                        refreshBalance(buyer);
                        notify(buyer,"insufficient");
                    }else notify(buyer,"no_space");
                }
                return;
            }
        }
        BigInteger cents=quickPrice(offer,quantity);
        if(cents.signum()<=0)return; // Use the quantity modal when one item has no exact cent total.
        // A normal click still buys exactly one; only Shift chooses the affordable stack.
        var delivery=planDelivery(inv,item,quantity);
        if(delivery==null){notify(buyer,"no_space");return;}
        if(!deliverPurchase(buyer,sequence,item,quantity,cents,delivery))return;
        broadcastChanges();
        refreshBalanceAsync(buyer);
        ShopSaleHistory.recordPurchase(buyer.level().getServer(),buyer.getUUID(),ShopWallet.purchaseReceipt(buyer.getUUID(),session,sequence),item,quantity);
        ShopWire.quickPurchaseReceipt(buyer,containerId,session,id,quantity);
    }

    void acceptPurchase(ServerPlayer buyer,UUID token,int sequence,int id,int quantity){
        if(quantity<1||quantity>MAX_QUANTITY||!acceptShopAction(buyer,token,sequence,id))return;
        var offer=catalogue.get(id);
        if(!ShopResearch.knows(buyer,offer.stack())){notify(buyer,"study_required");return;}
        if(!currentPurchaseQuote(buyer,offer))return;
        var delivery=planDelivery(buyer.getInventory(),offer.stack(),offer.stack().getCount()*quantity);
        if(delivery==null){notify(buyer,"no_space");return;}
        BigInteger cents=offer.cents().multiply(BigInteger.valueOf(quantity));
        if(!deliverPurchase(buyer,sequence,offer.stack(),offer.stack().getCount()*quantity,cents,delivery))return;
        broadcastChanges();
        refreshBalanceAsync(buyer);
        ShopSaleHistory.recordPurchase(buyer.level().getServer(),buyer.getUUID(),ShopWallet.purchaseReceipt(buyer.getUUID(),session,sequence),
                offer.stack(),offer.stack().getCount()*quantity);
        notify(buyer,"purchased");
    }

    private static String itemId(ItemStack stack){
        return java.util.Objects.requireNonNull(BuiltInRegistries.ITEM.getKey(stack.getItem())).toString();
    }

    private boolean deliverPurchase(ServerPlayer buyer,int sequence,ItemStack item,int count,BigInteger cents,List<Delivery> delivery){
        var proof=new ShopPurchaseEvidence(buyer.registryAccess());
        for(var slot:delivery)proof.slot(slot.index(),slot.stack());
        return applyPaid(buyer,sequence,item,count,cents,false,proof,()->{
            for(var slot:delivery)buyer.getInventory().setItem(slot.index(),slot.stack());
            buyer.getInventory().setChanged();
        });
    }

    /** The verified debit is NEW in the same wallet worker that appends it. An old receipt
     * proves payment only, never permission to repeat delivery. An ambiguous intent remains on disk. */
    private boolean applyPaid(ServerPlayer buyer,int sequence,ItemStack item,int count,BigInteger cents,boolean study,
                              ShopPurchaseEvidence proof,Runnable apply){
        if(!transactionCursorClear(buyer))return false;
        // Whole bundles and study fees can exceed the wallet maximum even if an individual offer is valid.
        // This is an ordinary unaffordable quote, not an ambiguous recovery case.
        if(cents.compareTo(com.sss.cryptoexchange.economy.ExchangeRates.MAX_USDT.movePointRight(2).toBigIntegerExact())>0){
            notify(buyer,study?"study_fee_failed":"insufficient");return false;
        }
        var owner=buyer.getUUID();
        UUID receipt=study?ShopWallet.studyReceipt(owner,session,sequence):ShopWallet.purchaseReceipt(owner,session,sequence);
        if(ShopDeposit.hasPending(buyer)||!ShopRecovery.begin(buyer,receipt,
                study?ShopRecovery.Kind.STUDY:ShopRecovery.Kind.BUY,cents,itemId(item),count)){
            notify(buyer,"recovery_pending");return false;
        }
        try{
            var charge=ShopWallet.laptopDebitOnceAsync(buyer.level().getServer(),owner,session,sequence,cents,study).join();
            if(charge==ShopWallet.MarketDebit.REJECTED&&ShopRecovery.abortUntouched(buyer,receipt)){
                refreshBalance(buyer);
                notify(buyer,study?"study_fee_failed":balance.compareTo(cents)<0?"insufficient":"debit_failed");
                return false;
            }
            if(charge!=ShopWallet.MarketDebit.NEW){notify(buyer,"recovery_pending");return false;}
            apply.run();
            if(ShopRecovery.seal(buyer,receipt,proof)&&ShopRecovery.finish(buyer,receipt))return true;
        }catch(RuntimeException failure){
            com.mojang.logging.LogUtils.getLogger().warn("Shop operation {} is unresolved for {}",receipt,owner,failure);
        }
        notify(buyer,"recovery_pending");
        return false;
    }

    private static boolean currentPurchaseQuote(ServerPlayer buyer,LaptopCatalog.Offer displayed){
        var live=LaptopCatalog.shopOffer(buyer.level().getServer(),displayed.stack());
        if(LaptopCatalog.samePurchasedOffer(displayed,live))return true;
        notify(buyer,"purchase_price_changed");
        return false;
    }

    static int inventoryCapacity(Inventory inv,ItemStack item){
        int capacity=0,max=Math.min(inv.getMaxStackSize(),item.getMaxStackSize());
        for(int i=0;i<inv.getNonEquipmentItems().size();i++){
            ItemStack current=inv.getItem(i);
            if(current.isEmpty())capacity+=max;
            else if(ItemStack.isSameItemSameComponents(current,item))
                capacity+=Math.max(0,Math.min(max,current.getMaxStackSize())-current.getCount());
        }
        return capacity;
    }

    record Delivery(int index,ItemStack stack){}

    static List<Delivery> planDelivery(Inventory inv,ItemStack item,int count){
        var slots=new ArrayList<Delivery>();
        int max=Math.min(inv.getMaxStackSize(),item.getMaxStackSize());
        // Merge compatible stacks first; then reserve empty main-inventory slots.
        for(int pass=0;pass<2&&count>0;pass++){
            for(int i=0;i<inv.getNonEquipmentItems().size()&&count>0;i++){
                ItemStack current=inv.getItem(i);
                if(pass==0&&(current.isEmpty()||!ItemStack.isSameItemSameComponents(current,item)))continue;
                if(pass==1&&!current.isEmpty())continue;
                int cap=current.isEmpty()?max:Math.min(max,current.getMaxStackSize());
                int add=Math.min(count,cap-current.getCount());
                if(add<=0)continue;
                ItemStack next=current.isEmpty()?item.copy():current.copy();
                next.setCount(current.getCount()+add);
                slots.add(new Delivery(i,next));
                count-=add;
            }
        }
        return count==0?slots:null;
    }

    @Override public void suppressRemoteUpdates(){
        quickUpdatesSuppressed=true;
        super.suppressRemoteUpdates();
    }
    @Override public void resumeRemoteUpdates(){
        super.resumeRemoteUpdates();
        quickUpdatesSuppressed=false;
    }
    @Override public void sendAllDataToRemote(){
        super.sendAllDataToRemote();
        if(shop&&viewer!=null){quickInventorySales.publish(getStateId(),this::inventoryAt);publishCursor();}
    }
    @Override public void broadcastChanges(){
        updateGamblingApp();
        updateMiningEquipment();
        runQuickInventorySweep();
        boolean quickReserved=!quickUpdatesSuppressed&&runQuickInventoryQueue();
        super.broadcastChanges();
        if(shop&&viewer!=null&&!quickUpdatesSuppressed){
            quickInventorySales.publish(getStateId(),this::inventoryAt);
            publishCursor();
            if(quickReserved)quickInventorySales.ownReservationBroadcast(getStateId());
        }
        if(shop&&viewer!=null&&viewer.containerMenu==this&&lastSentDepositGeneration!=depositGeneration){
            lastSentDepositGeneration=depositGeneration;
            ShopWire.depositGeneration(viewer,containerId,session,depositGeneration);
        }
        runQueuedAuto();
        if(shop&&viewer!=null&&viewer.containerMenu==this&&stillValid(viewer)
                &&viewer.tickCount-lastBalanceTick>=20&&!ShopDeposit.hasPending(viewer))refreshBalanceAsync(viewer);
    }

    private void refreshBalance(ServerPlayer buyer){
        lastBalanceTick=buyer.tickCount;
        balanceRefreshSequence++;
        syncBalance(buyer,com.sss.cryptoexchange.economy.TeamWallet.shopBalance(buyer.level().getServer(),buyer.getUUID()));
    }

    private void refreshBalanceAsync(ServerPlayer buyer){
        lastBalanceTick=buyer.tickCount;
        int sequence=++balanceRefreshSequence;
        com.sss.cryptoexchange.economy.TeamWallet.shopBalanceAsync(buyer.level().getServer(),buyer.getUUID()).thenAccept(value->{
            if(value==null)return;
            BigInteger cents=value.movePointRight(2).toBigInteger();
            buyer.level().getServer().execute(()->{
                if(sequence==balanceRefreshSequence&&buyer.containerMenu==this&&stillValid(buyer))syncBalance(buyer,cents);
            });
        }).exceptionally(unavailable->null);
    }

    private void syncBalance(ServerPlayer buyer,BigInteger next){
        if(!next.equals(balance)){
            balance=next;
            ShopWire.balance(buyer,containerId,session,balance);
        }
    }

    private static void notify(ServerPlayer player,String status){
        player.sendSystemMessage(Component.translatable("crypto_economy.shop."+status),true);
    }
}
