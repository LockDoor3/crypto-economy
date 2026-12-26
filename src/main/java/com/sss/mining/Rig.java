package com.sss.mining;

import com.sss.cryptoeconomy.PortNbt;

import java.math.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import com.mojang.serialization.MapCodec;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;

final class Rig extends BlockEntity implements MenuProvider {
    Ports io=new Ports(this);
    UUID owner,recipient,serial=UUID.randomUUID();
    String ownerName="",name="";
    boolean enabled,dirty=true,publicAccess;
    boolean asic(){return getBlockState().is(Mining.ASIC.get());}
    boolean canAccess(Player p){return publicAccess||owns(p);}
    int coin,mode,progress,status=-1,power,count,speed,volume;
    final ItemStack[] display=new ItemStack[6];
    long hash,sequence;
    private boolean identityVerified;
    BigDecimal work=BigDecimal.ZERO;
    private final ExactMiningTick.Product tickProduct=new ExactMiningTick.Product();
    final Map<String,BigDecimal> fractions=new HashMap<>();
    final CompoundTag paused=new CompoundTag();
    Rig(BlockPos pos,BlockState state){super(Mining.TYPE.get(),pos,state);}
    public Component getDisplayName(){return getBlockState().getBlock().getName();}
    public Panel createMenu(int id,Inventory inv,Player player){return canAccess(player)?new Panel(id,inv,this):null;}
    boolean owns(Player p){return p.getUUID().equals(owner);}
    void changed(){
        dirty=true;
        if(level!=null&&!level.isClientSide()){
            setChanged();
            level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);
        }
    }
    // Serialised progress/energy must dirty the chunk every tick. No analog output exists on these rigs;
    // the full vanilla notification is still used for inventory, visible state and settlement changes.
    void markProgressDirty(){
        if(level!=null&&!level.isClientSide()&&!getBlockState().hasAnalogOutputSignal())
            level.blockEntityChanged(worldPosition);
        else setChanged();
    }
    // The energy port remains directional; the six compute bays are the same from every side.
    ResourceHandler<ItemResource> computePort(Direction side){return asic()?null:io.compute;}
    EnergyHandler energyPort(Direction side){return side==getBlockState().getValue(Rack.FACE).getOpposite()?io.power:null;}
    @Override public void setRemoved(){super.setRemoved();io.invalidate();}
    @Override public void preRemoveSideEffects(BlockPos pos,BlockState state){
        releaseIdentity();
        // Contents are already encoded by Rack's drop whitelist; never spill or duplicate.
        super.preRemoveSideEffects(pos,state);
    }
    @Override public void clearRemoved(){super.clearRemoved();resetPorts();}
    void resetPorts(){
        Ports old=io;
        old.invalidate();
        io=new Ports(this);
        io.energy=old.energy;
        for(int i=0;i<old.slots.getSlots();i++)io.slots.setStackInSlot(i,old.slots.getStackInSlot(i));
        if(level!=null&&!level.isClientSide())level.invalidateCapabilities(worldPosition);
        dirty=true;
    }
    @Override public void setBlockState(BlockState state){
        boolean rotate=io!=null&&getBlockState().getValue(Rack.FACE)!=state.getValue(Rack.FACE);
        super.setBlockState(state);
        if(rotate)resetPorts();
    }
    private int remoteSpeedLimit=-1,remoteCapacity=-1;
    void acceptAchievementLimits(int limit,int capacity){remoteSpeedLimit=limit;remoteCapacity=capacity;}
    private boolean speedPerk(){return owner!=null&&level!=null&&!level.isClientSide()&&com.sss.cryptoeconomy.AchievementProgress.hasNetherite(level.getServer(),owner,com.sss.cryptoeconomy.achievement.AchievementRules.Category.MINING);}
    int capacity(){return level!=null&&level.isClientSide()&&remoteCapacity>=0?remoteCapacity:capacity(asic(),serverRack());}
    static int capacity(boolean asic,boolean serverRack){
        // Battery size is explicit in the server config; neither the owner nor the speed
        // or power configuration changes it. Client menus receive the server's real limit.
        return asic?Rules.asicBuffer.get():serverRack?Rules.serverBufferBase.get():Rules.buffer.get();
    }
    boolean serverRack(){return getBlockState().is(Mining.SERVER_RACK.get());}
    boolean accepts(ItemStack stack){return !asic()&&stack.getItem() instanceof Gpu gpu&&gpu.module==serverRack();}
    ItemStack slot(int i){return io.slots.getStackInSlot(i);}
    int upgradeLimit(int slot){
        int base=Rules.limit(slot,serverRack());
        if(slot!=UpgradeCard.FIRST)return base;
        if(level!=null&&level.isClientSide())return remoteSpeedLimit>=0?remoteSpeedLimit:base;
        return base+(speedPerk()?32:0);
    }
    int upgrades(int i){
        ItemStack installed=slot(i);
        return UpgradeCard.slotOf(installed)==i?Math.min(upgradeLimit(i),installed.getCount()):0;
    }
    private int speedPercent(){return 100+upgrades(6)*Rules.speed.get();}
    void calculate(){
        if(asic()){
            speed=speedPercent();
            count=1;hash=(long)speed*Rules.asicHash();
            power=Yield.power(Rules.ASIC_FE,MiningSpeedTiers.powerPercent(upgrades(UpgradeCard.FIRST),Rules.speed.get()),upgrades(7)*Rules.saving.get());
            dirty=false;return;
        }
        count=0; hash=0;
        int watts=Rules.base.get();
        speed=speedPercent();
        for(int i=0;i<6;i++){
            ItemStack s=slot(i);
            if(accepts(s)&&s.getItem() instanceof Gpu g&&g.good(s)){
                count++;
                watts+=g.energyRate();
                hash+=(long)g.hashRate()*speed;
            }
        }
        int powerPercent=MiningSpeedTiers.powerPercent(upgrades(UpgradeCard.FIRST),Rules.speed.get());
        power=count==0?0:Yield.power(watts,powerPercent,upgrades(7)*Rules.saving.get());
        dirty=false;
    }
    // Machine-owned slots keep their contents and install timer when the UI is closed.
    final SimpleContainer staging=new SimpleContainer(2){
        @Override public void setChanged(){super.setChanged();Rig.this.setChanged();}
    };
    int installTicks,installTarget=-1;
    int upgradeType(ItemStack stack){return UpgradeCard.slotOf(stack);}
    boolean canChangeUpgrades(){return !enabled;}
    void installTick(){
        if(!canChangeUpgrades()){
            if(installTicks!=0){installTicks=0;setChanged();}
            return;
        }
        var in=staging.getItem(0);
        if(in.isEmpty()&&installTicks==0)return;
        int target=upgradeType(in);
        if(target!=installTarget){installTicks=0;installTarget=target;}
        if(target<6||slot(target).getCount()>=upgradeLimit(target)
                ||!slot(target).isEmpty()&&!ItemStack.isSameItemSameComponents(slot(target),in)){
            installTicks=0;return;
        }
        if(++installTicks>=20){
            staging.setItem(0,io.slots.insertItem(target,in,false));
            installTicks=0;
        }
        setChanged();
    }
    private String identitySite(){
        return level.dimension().identifier()+"|"+worldPosition.asLong()+"|"+(asic()?"asic":serverRack()?"server":"basic");
    }
    private CompoundTag pendingIdentity(){
        var t=new CompoundTag();t.putLong("Seq",sequence);t.putInt("Ticks",progress);
        t.putString("Work",work.toPlainString());t.putInt("Coin",coin);
        t.putString("Kind",asic()?"asic":serverRack()?"server":"basic");
        if(owner!=null)PortNbt.putUuid(t,"Owner",owner);
        if(recipient!=null)PortNbt.putUuid(t,"To",recipient);
        var f=new CompoundTag();fractions.forEach((k,v)->f.putString(k,v.toPlainString()));
        t.put("Remainders",f);t.put("Paused",paused.copy());return t;
    }
    void bindIdentity(boolean placed){
        if(level==null||level.isClientSide())return;
        var binding=Claims.get(level.getServer()).bindIdentity(serial,identitySite(),sequence,pendingIdentity(),placed);
        boolean changed=!serial.equals(binding.id())||sequence!=binding.sequence()||binding.reset();
        serial=binding.id();sequence=binding.sequence();
        if(binding.reset()){
            // Copying NBT is not evidence that these previous ticks were newly mined.
            work=BigDecimal.ZERO;progress=0;fractions.clear();for(String key:List.copyOf(paused.keySet()))paused.remove(key);
        }
        identityVerified=true;
        if(changed||binding.changed())setChanged();
    }
    void releaseIdentity(){
        if(level!=null&&!level.isClientSide())
            Claims.get(level.getServer()).releaseIdentity(serial,identitySite(),pendingIdentity());
        identityVerified=false;
    }
    // Detached NBT loading is safe now: the same configured capacity applies before and
    // after ownership/achievement resolution. Preserve all valid charge and clamp only
    // if an administrator explicitly lowered the battery's configured capacity.
    void readStoredEnergy(int saved){io.energy=Math.max(0,Math.min(capacity(),saved));}
    int visibleStoredEnergy(){return Math.min(io.energy,capacity());}
    void resolveStoredEnergy(int actualCapacity){
        if(io.energy>actualCapacity){io.energy=actualCapacity;setChanged();}
    }
    void tick(){
        int cap=capacity();
        if(io.energy>cap)resolveStoredEnergy(cap);
        if(!identityVerified)bindIdentity(false);
        installTick();
        if(dirty||(level.getGameTime()+worldPosition.asLong())%20==0||(slot(UpgradeCard.FIRST).getCount()>Rules.speedLimit(serverRack())&&speed!=speedPercent()))calculate();
        int next=idleState(enabled,com.sss.cryptoeconomy.MiningPayoutSettings.enabled());
        if(next<0)next=recipient==null?1:count==0?2:
            mode!=0&&level.hasNeighborSignal(worldPosition)!=(mode==1)?3:io.energy<power?4:5;
        if(next==5){
            int supply=com.sss.cryptoexchange.economy.MiningWallet.supplyStatus(level.getServer(),Rules.COINS[coin]);
            if(supply!=0)next=supply;
        }
        int sound=next==5&&upgrades(8)==0?count:0;
        boolean visualChanged=next!=status||sound!=volume;
        if(visualChanged){
            volume=sound;status=next;
            int led=status==5?2:status==4?1:0;
            if(getBlockState().getValue(Rack.LED)!=led)level.setBlock(worldPosition,getBlockState().setValue(Rack.LED,led),2);
            level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);
        }
        if(status!=5)return;
        io.energy-=power;
        long actual=asic()?hash:0;
        if(!asic())for(int i=0;i<6;i++){
            ItemStack s=slot(i);
            if(accepts(s)&&s.getItem() instanceof Gpu g){
                long worn=Gpu.wear(s), limit=g.max();
                if(worn>=limit)continue;
                long delta=Math.min(speed,limit-worn);
                actual+=g.hashRate()*delta;
                MiningStackData.update(s,tag->tag.putLong("Work",worn+delta));
                if(worn+delta>=limit)changed();
            }
        }
        MiningStatistics.observe(level.getServer(),this,actual);
        work=work.add(tickProduct.get(Rules.rate(coin),actual));
        if(++progress>=Rules.seconds.get()*20)settle();
        if(visualChanged)setChanged();
        else markProgressDirty();
    }
    // Each payee and coin retain their own unfinished period.
    void select(UUID target,int asset){
        if(recipient!=null&&progress>0){
            var old=new CompoundTag();
            old.putInt("Ticks",progress);old.putString("Work",work.toPlainString());
            paused.put(recipient+"_"+coin,old);
        }
        recipient=target;coin=asset;
        String key=target+"_"+asset;
        var saved=paused.getCompoundOrEmpty(key);
        progress=Math.max(0,Math.min(72000,saved.getIntOr("Ticks",0)));
        work=decimal(saved.getStringOr("Work",""));paused.remove(key);
        setChanged();
    }
    /** The user's switch is persistent; policy suspension is a separate, transient state. */
    static int idleState(boolean switchedOn,boolean allowed){return !switchedOn?0:allowed?-1:8;}
    void settle(){
        if(!com.sss.cryptoeconomy.MiningPayoutSettings.enabled())return;
        bindIdentity(false);
        if(work.signum()>0&&recipient!=null){
            int d=Rules.spread.get()*100;
            String key=recipient+"_"+coin;
            var payment=Yield.split(work.multiply(BigDecimal.valueOf(10000+level.getRandom().nextInt(2*d+1)-d))
                .add(fractions.getOrDefault(key,BigDecimal.ZERO)));
            if(payment.amount().signum()>0)Claims.get(level.getServer()).record(level.getServer(),serial,identitySite(),++sequence,recipient,coin,payment.amount(),level.getServer().overworld().getGameTime());
            fractions.put(key,payment.remainder());
            work=BigDecimal.ZERO;progress=0;
        }
        setChanged();
    }
    private ListTag dormantUpgrades=new ListTag();

    private static final MapCodec<CompoundTag> FLAT_NBT=MapCodec.assumeMapUnsafe(CompoundTag.CODEC);
    @Override protected void saveAdditional(ValueOutput output){
        super.saveAdditional(output);
        output.store("UpgradeInput",ItemStack.OPTIONAL_CODEC,staging.getItem(0));
        output.store("UpgradeOutput",ItemStack.OPTIONAL_CODEC,staging.getItem(1));
        var t=new CompoundTag();
        t.putInt("Install",installTicks);
        t.putBoolean("Public",publicAccess);PortNbt.putUuid(t,"Serial",serial);t.putLong("Seq",sequence);
        if(owner!=null)PortNbt.putUuid(t,"Owner",owner);
        if(recipient!=null)PortNbt.putUuid(t,"To",recipient);
        t.putString("OwnerName",ownerName);t.putString("Name",name);
        // Preserve the exact old inventory envelope, including unavailable upgrade items.
        io.slots.writeLegacy(output.child("Items"),dormantUpgrades);
        t.putInt("Energy",io.energy);
        t.putInt("Coin",coin);t.putInt("Mode",mode);t.putBoolean("On",enabled);
        t.putInt("Ticks",progress);t.putString("Work",work.toPlainString());
        CompoundTag f=new CompoundTag();
        fractions.forEach((k,v)->f.putString(k,v.toPlainString()));t.put("Remainders",f);t.put("Paused",paused.copy());
        output.store(FLAT_NBT,t);
    }
    static BigDecimal decimal(String s){return s.matches("[0-9]{1,40}([.][0-9]{1,24})?")?new BigDecimal(s):BigDecimal.ZERO;}
    @Override protected void loadAdditional(ValueInput input){
        super.loadAdditional(input);
        CompoundTag t=input.read(FLAT_NBT).orElseGet(CompoundTag::new);
        HolderLookup.Provider lookup=input.lookup();
        identityVerified=false;
        var load=UpgradeInventory.load(t,stack->!MiningStackData.parse(lookup,stack).isEmpty());
        dormantUpgrades=load.dormant();
        staging.setItem(0,MiningStackData.parse(lookup,load.input()));
        staging.setItem(1,MiningStackData.parse(lookup,load.output()));
        installTarget=upgradeType(staging.getItem(0));
        installTicks=Math.min(19,Math.max(0,t.getIntOr("Install",0)));
        publicAccess=t.getBooleanOr("Public",false);
        if(PortNbt.hasUuid(t,"Serial"))serial=PortNbt.uuid(t,"Serial");
        sequence=Math.max(0,t.getLongOr("Seq",0L));
        owner=PortNbt.hasUuid(t,"Owner")?PortNbt.uuid(t,"Owner"):null;
        recipient=PortNbt.hasUuid(t,"To")?PortNbt.uuid(t,"To"):null;
        ownerName=t.getStringOr("OwnerName","");name=t.getStringOr("Name","");
        if(load.installed().getIntOr("Size",0)==9){
            io.slots.readLegacy(lookup,MiningStackData.inventory(load.installed()));
            if(asic())for(int i=0;i<6;i++)io.slots.setStackInSlot(i,ItemStack.EMPTY);
        }
        readStoredEnergy(t.getIntOr("Energy",0));
        coin=Math.floorMod(t.getIntOr("Coin",0),9);mode=Math.floorMod(t.getIntOr("Mode",0),3);enabled=t.getBooleanOr("On",false);
        progress=Math.max(0,Math.min(72000,t.getIntOr("Ticks",0)));work=decimal(t.getStringOr("Work",""));
        for(String key:List.copyOf(paused.keySet()))paused.remove(key);paused.merge(t.getCompoundOrEmpty("Paused"));
        fractions.clear();CompoundTag f=t.getCompoundOrEmpty("Remainders");
        for(String k:f.keySet())fractions.put(k,decimal(f.getStringOr(k,"")));
        dirty=true;
    }
    public CompoundTag getUpdateTag(HolderLookup.Provider lookup){
        var t=new CompoundTag();t.putInt("Volume",volume);
        t.putInt("FanSpeedPct",speedPercent());
        for(int i=0;i<6;i++)if(slot(i).getItem() instanceof Gpu g){t.putInt("G"+i,g.module?7:g.index+1);t.putBoolean("Run"+i,status==5&&g.good(slot(i)));}
        return t;
    }
    public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
    int renderedCards, runningFans;
    final float[] fanAngles=new float[6];
    double fanClock=-1;
    float fanSpeedMultiplier=1;
    private volatile net.neoforged.neoforge.model.data.ModelData rackModelData = net.neoforged.neoforge.model.data.ModelData.EMPTY;

    @Override public net.neoforged.neoforge.model.data.ModelData getModelData(){
        return rackModelData;
    }

    @Override public void handleUpdateTag(ValueInput input){
        CompoundTag t=input.read(FLAT_NBT).orElseGet(CompoundTag::new);
        handleUpdateTag(t,input.lookup());
    }
    void handleUpdateTag(CompoundTag t,HolderLookup.Provider lookup){
        volume=t.getIntOr("Volume",0);
        fanSpeedMultiplier=t.contains("FanSpeedPct")?Math.max(100,t.getIntOr("FanSpeedPct",0))/100f:1;
        int packed=0;
        int previousFans=runningFans;
        runningFans=0;
        for(int i=0;i<6;i++){
            int card=t.getIntOr("G"+i,0);
            if(card>0&&(card<=Rules.GPUS.length||serverRack()&&card==7)){
                packed|=card<<(i*3);
                if(t.getBooleanOr("Run"+i,false))runningFans|=1<<i;
            }
        }
        if(packed!=renderedCards || (serverRack() && previousFans!=runningFans)){
            renderedCards=packed;
            rackModelData=net.neoforged.neoforge.model.data.ModelData.builder()
                .with(RackModelData.CARDS,packed).with(RackModelData.RUNNING,runningFans).build();
            if(level!=null&&level.isClientSide()){
                requestModelDataUpdate();
                var state=getBlockState();
                level.sendBlockUpdated(worldPosition,state,state,2);
                if(serverRack()){
                    var top=worldPosition.above();var other=level.getBlockState(top);
                    if(other.getBlock() instanceof ServerRack && ServerRack.upper(other))
                        level.sendBlockUpdated(top,other,other,2);
                }
            }
        }
        // Detached preview rigs have no chunk model.
        if(level!=null)return;
        for(int i=0;i<6;i++){
            int n=t.getIntOr("G"+i,0);
            display[i]=n==7?new ItemStack(Mining.MODULE.get()):n>0&&n<=6?new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(Mining.id(Rules.GPUS[n-1]))):ItemStack.EMPTY;
            if(!display[i].isEmpty()&&n!=7){
                MiningStackData.update(display[i],tag->tag.putBoolean("Mounted",true));
                boolean spinning=t.getBooleanOr("Run"+i,false);
                MiningStackData.update(display[i],tag->tag.putBoolean("Spinning",spinning));
            }
        }
    }
    @Override public void onDataPacket(net.minecraft.network.Connection c,ValueInput input){handleUpdateTag(input);}
}