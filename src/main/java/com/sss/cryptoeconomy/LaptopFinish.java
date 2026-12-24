package com.sss.cryptoeconomy;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Persists the leather-style base dye; render-time masks decide how it is displayed. */
final class LaptopFinish extends BlockEntity {
    static final int UNDYED=-1;
    private static final String COLOR="LidDye",RGB="KeyboardRgb",GOLD="GoldFinish";
    private volatile int color=UNDYED;
    private volatile boolean backlight,gold;
    private static final long LID_OVERLAY_SETTLE_TICKS=3;
    private long lidOverlayResumeTick=Long.MIN_VALUE;
    private final LaptopScreenCycle screenCycle=new LaptopScreenCycle();
    private long screenStageTick=Long.MIN_VALUE;
    private static final String DISPLAY_APP="DisplayApp";
    private LaptopDisplayApp displayApp=LaptopDisplayApp.DESKTOP;

    LaptopDisplayApp displayApp(){return displayApp;}
    void updateDisplayApp(LaptopDisplayApp app){
        if(displayApp==app)return;
        displayApp=app;
        updateAppearance();
    }

    LaptopScreenCycle screenCycle(){return screenCycle;}

    @Override public void onLoad(){
        super.onLoad();
        if(level instanceof net.minecraft.server.level.ServerLevel server){
            var state=getBlockState();
            if(LaptopBlock.isOpen(state)&&state.getValue(LaptopBlock.POWER)!=LaptopScreenCycle.OFF)
                server.scheduleTick(worldPosition,state.getBlock(),1);
        }else if(level!=null)screenStageTick=level.getGameTime();
    }

    float screenProgress(float partialTick){
        return level==null||screenStageTick==Long.MIN_VALUE?0:
                LaptopScreenCycle.progress(level.getGameTime()-screenStageTick+partialTick);
    }

    LaptopFinish(BlockPos pos,BlockState state){
        super(CryptoEconomy.LAPTOP_FINISH.get(),pos,state);
    }
    int color(){return color;}
    boolean rgbEnabled(){return backlight;}
    boolean goldEnabled(){return gold;}

    @Override public void setBlockState(BlockState state){
        var before=getBlockState();
        boolean changed=LaptopBlock.isOpen(before)!=LaptopBlock.isOpen(state);
        if(level!=null&&level.isClientSide()&&state.hasProperty(LaptopBlock.POWER)
                &&(!before.hasProperty(LaptopBlock.POWER)||!before.getValue(LaptopBlock.POWER).equals(state.getValue(LaptopBlock.POWER))))
            screenStageTick=level.getGameTime();
        super.setBlockState(state);
        if(changed&&level!=null&&level.isClientSide()){
            // The lid and its baked mark remain in the old chunk mesh until it is rebuilt.
            lidOverlayResumeTick=level.getGameTime()+LID_OVERLAY_SETTLE_TICKS;
        }
    }

    boolean lidOverlayReady(){
        return level!=null&&level.getGameTime()>=lidOverlayResumeTick;
    }
    boolean applyGold(){
        if(gold)return false;
        color=UNDYED;
        gold=true;
        setChanged();
        updateAppearance();
        return true;
    }
    boolean enableRgb(){
        if(backlight)return false;
        backlight=true;
        setChanged();
        updateAppearance();
        return true;
    }

    boolean resetAppearance(){
        if(color==UNDYED&&!backlight&&!gold)return false;
        color=UNDYED;
        backlight=false;
        gold=false;
        setChanged();
        updateAppearance();
        return true;
    }

    boolean applyDye(DyeItem dye){
        int next=blendDyes(UNDYED,List.of(dye));
        if(color==next&&!gold)return false;
        color=next;
        gold=false;
        setChanged();
        updateAppearance();
        return true;
    }

    private static int blendDyes(int previous,List<DyeItem> dyes){
        ItemStack sample=new ItemStack(Items.LEATHER_CHESTPLATE);
        if(previous!=UNDYED)sample.set(DataComponents.DYED_COLOR,new DyedItemColor(previous));
        return DyedItemColor.getOrDefault(DyedItemColor.applyDyes(sample,dyes.stream().map(dye->dye.getDefaultInstance().get(DataComponents.DYE)).toList()),DyedItemColor.LEATHER_COLOR)&0xffffff;
    }

    private static CompoundTag blockEntityData(ItemStack stack){
        var data=stack.get(DataComponents.BLOCK_ENTITY_DATA);
        return data==null?null:data.copyTagWithoutId();
    }
    static ItemStack dyedCopy(ItemStack input,List<DyeItem> dyes){
        ItemStack result=input.copy();
        result.setCount(1);
        CompoundTag current=blockEntityData(result);
        CompoundTag data=current==null?new CompoundTag():current.copy();
        data.putInt(COLOR,blendDyes(readColor(data),dyes));
        data.remove(GOLD);
        result.set(DataComponents.BLOCK_ENTITY_DATA,net.minecraft.world.item.component.TypedEntityData.of(CryptoEconomy.LAPTOP_FINISH.get(),data));
        return result;
    }

    static ItemStack goldCopy(ItemStack input){
        ItemStack result=input.copy();
        result.setCount(1);
        CompoundTag current=blockEntityData(result);
        CompoundTag data=current==null?new CompoundTag():current.copy();
        data.remove(COLOR);
        data.putBoolean(GOLD,true);
        result.set(DataComponents.BLOCK_ENTITY_DATA,net.minecraft.world.item.component.TypedEntityData.of(CryptoEconomy.LAPTOP_FINISH.get(),data));
        return result;
    }

    private static int readColor(CompoundTag data){
        if(data==null||data.getBooleanOr(GOLD, false)||!com.sss.cryptoeconomy.PortNbt.contains(data,COLOR,Tag.TAG_INT))return UNDYED;
        int value=data.getIntOr(COLOR, 0);
        return (value&0xff000000)==0?value:UNDYED;
    }
    static int fromItem(ItemStack stack){return readColor(blockEntityData(stack));}
    static boolean rgbFromItem(ItemStack stack){
        CompoundTag tag=blockEntityData(stack);
        return tag!=null&&tag.getBooleanOr(RGB, false);
    }
    static boolean goldFromItem(ItemStack stack){
        CompoundTag tag=blockEntityData(stack);
        return tag!=null&&tag.getBooleanOr(GOLD, false);
    }
    void decorateItem(ItemStack stack){
        if((color==UNDYED&&!backlight&&!gold)||stack.isEmpty())return;
        CompoundTag tag=blockEntityData(stack);
        if(tag==null)tag=new CompoundTag();
        if(color!=UNDYED)tag.putInt(COLOR,color);
        if(backlight)tag.putBoolean(RGB,true);
        if(gold)tag.putBoolean(GOLD,true);
        stack.set(DataComponents.BLOCK_ENTITY_DATA,net.minecraft.world.item.component.TypedEntityData.of(CryptoEconomy.LAPTOP_FINISH.get(),tag));
    }

    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput tag){
        super.saveAdditional(tag);
        if(color!=UNDYED)tag.putInt(COLOR,color);
        if(backlight)tag.putBoolean(RGB,true);
        if(gold)tag.putBoolean(GOLD,true);
    }
    @Override protected void loadAdditional(net.minecraft.world.level.storage.ValueInput tag){
        super.loadAdditional(tag);
        int saved=tag.getIntOr(COLOR,UNDYED);
        color=tag.getBooleanOr(GOLD,false)||(saved&0xff000000)!=0?UNDYED:saved;
        backlight=tag.getBooleanOr(RGB, false);
        gold=tag.getBooleanOr(GOLD, false);
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup){
        CompoundTag tag=saveWithoutMetadata(lookup);
        // Vanilla drops empty block-entity packets; send the reset values explicitly.
        tag.putInt(COLOR,color);
        tag.putBoolean(RGB,backlight);
        tag.putBoolean(GOLD,gold);
        tag.putString(DISPLAY_APP,displayApp.name());
        return tag;
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
    @Override public void handleUpdateTag(net.minecraft.world.level.storage.ValueInput tag){
        int previous=color;
        boolean previousLight=backlight,previousGold=gold;
        loadAdditional(tag);
        displayApp=LaptopDisplayApp.read(tag.getStringOr(DISPLAY_APP, ""));
        if(color!=previous||backlight!=previousLight||gold!=previousGold)updateAppearance();
    }
    @Override public void onDataPacket(Connection connection,net.minecraft.world.level.storage.ValueInput input){
        handleUpdateTag(input);
    }
    private void updateAppearance(){
        if(level==null)return;
        BlockState state=getBlockState();
        level.sendBlockUpdated(worldPosition,state,state,Block.UPDATE_CLIENTS);
    }
}
