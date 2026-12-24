package com.sss.cryptoeconomy;

import java.math.BigInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;



final class MarketInterfaceMenu extends AbstractContainerMenu {
    private static final int SAMPLE_WARNING=4, DATA_COUNT=5;
    private static final int SAMPLE_WARNING_TICKS=100;
    final boolean advanced;
    private final int laneCount, sampleMenuSlot, playerFirst;
    private final MarketInterfaceEntity market;
    private final MarketInventory items;
    private final ContainerData settings;
    private final BlockPos position;
    private BigInteger saleNotice=BigInteger.ZERO,purchaseNotice=BigInteger.ZERO;
    private int sampleWarningUntil;

    MarketInterfaceMenu(int id,Inventory inventory,MarketInterfaceEntity market){
        this(id,inventory,market,market!=null&&market.advanced,market==null?null:market.getBlockPos());
    }
    private MarketInterfaceMenu(int id,Inventory inventory,MarketInterfaceEntity market,boolean advanced,BlockPos position){
        super((advanced?CryptoEconomy.ADVANCED_MARKET_MENU:CryptoEconomy.MARKET_MENU).get(),id);
        this.market=market;
        this.position=position;
        this.advanced=advanced;
        laneCount=MarketSlotLayout.lanes(advanced);
        sampleMenuSlot=laneCount*2;
        playerFirst=sampleMenuSlot+1;
        items=market==null?clientSaleItems(advanced):market.items;
        settings=market==null?new SimpleContainerData(DATA_COUNT):new ContainerData(){
            @Override public int get(int index){
                if(index==SAMPLE_WARNING)return sampleWarningUntil!=0&&sampleWarningUntil-inventory.player.tickCount>0?1:0;
                return market.setting(index);
            }
            @Override public void set(int index,int value){}
            @Override public int getCount(){return DATA_COUNT;}
        };
        addDataSlots(settings);

        // Menu slots are grouped by direction. The backing indices also preserve the old save format.
        for(int lane=0;lane<laneCount;lane++)
            addSlot(new Slot(items,MarketSlotLayout.input(lane),
                    advanced?19+18*(lane%3):36,advanced?43+18*(lane/3):47){
                @Override public boolean mayPlace(ItemStack stack){return items.isItemValid(getContainerSlot(),stack);}
                @Override public boolean mayPickup(Player player){return items.mayExtract(getContainerSlot());}
            });
        for(int lane=0;lane<laneCount;lane++){
            addSlot(new Slot(items,MarketSlotLayout.output(lane),
                    advanced?145+18*(lane%3):164,advanced?43+18*(lane/3):47){
                @Override public boolean mayPlace(ItemStack stack){return false;}
            });
        }
        addSlot(new Slot(items,MarketSlotLayout.TEMPLATE,100,advanced?61:47){
            @Override public boolean mayPlace(ItemStack stack){return false;}
            @Override public boolean mayPickup(Player player){return false;}
        });
        int inventoryY=advanced?151:127;
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)
            addSlot(new Slot(inventory,9+row*9+col,28+col*18,inventoryY+row*18));
        for(int col=0;col<9;col++)addSlot(new Slot(inventory,col,28+col*18,advanced?209:185));
    }
    static MarketInventory clientSaleItems(boolean advanced){
        return new MarketInventory(MarketSlotLayout.size(advanced)){
            // Match the server's wear rejection when predicting drag/shift-click into a sale lane.
            // Research and live quotes remain server-authoritative; this handler never sets a price.
            @Override public boolean isItemValid(int slot,ItemStack stack){
                return MarketSlotLayout.isInput(slot,advanced)&&!MiningEquipmentTrade.blocked(stack)&&!ShopSaleEligibility.damaged(stack);
            }
        };
    }
    static MarketInterfaceMenu fromNetwork(int id,Inventory player,FriendlyByteBuf buf){
        return new MarketInterfaceMenu(id,player,null,false,buf.readBlockPos());
    }
    static MarketInterfaceMenu advancedFromNetwork(int id,Inventory player,FriendlyByteBuf buf){
        return new MarketInterfaceMenu(id,player,null,true,buf.readBlockPos());
    }
    boolean shows(MarketInterfaceEntity entity,ServerPlayer player){
        return market==entity&&stillValid(player);
    }
    void acceptTradeNotice(BlockPos source,BigInteger cents){
        if(market!=null||!source.equals(position))return;
        if(cents.signum()>0)saleNotice=saleNotice.add(cents);
        if(cents.signum()<0)purchaseNotice=purchaseNotice.subtract(cents);
    }
    BigInteger takeTradeNotice(boolean purchase){
        BigInteger cents=purchase?purchaseNotice:saleNotice;
        if(purchase)purchaseNotice=BigInteger.ZERO;
        else saleNotice=BigInteger.ZERO;
        return cents;
    }
    @Override public boolean stillValid(Player player){
        if(market==null)return true;
        var pos=market.getBlockPos();
        return player instanceof ServerPlayer server&&market.isOwner(server)&&!market.isRemoved()
                &&player.level().getBlockEntity(pos)==market
                &&player.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5)<=64;
    }
    @Override public boolean clickMenuButton(Player player,int id){
        return market!=null&&stillValid(player)&&market.control(id);
    }
    @Override public void clicked(int id,int button,ContainerInput type,Player player){
        if(id==sampleMenuSlot){
            if(market!=null&&stillValid(player)&&type==ContainerInput.PICKUP&&(button==0||button==1)&&(button==0||getCarried().isEmpty())){
                var result=market.configure(getCarried());
                sampleWarningUntil=result==MarketSampleSelection.UNRESEARCHED?player.tickCount+SAMPLE_WARNING_TICKS:0;
            }
            return;
        }
        if(market==null||stillValid(player))super.clicked(id,button,type,player);
    }
    @Override public boolean canTakeItemForPickAll(ItemStack stack,Slot slot){
        return slot!=slots.get(sampleMenuSlot)&&super.canTakeItemForPickAll(stack,slot);
    }
    private ItemStack moveToInputs(ItemStack remaining){
        // Fill existing matching stacks first, then empty sale slots. The handler enforces sale locks.
        for(int pass=0;pass<2&&!remaining.isEmpty();pass++){
            for(int lane=0;lane<laneCount&&!remaining.isEmpty();lane++){
                int input=MarketSlotLayout.input(lane);
                ItemStack existing=items.getStackInSlot(input);
                if(pass==0&&(existing.isEmpty()||!ItemStack.isSameItemSameComponents(existing,remaining)))continue;
                if(pass==1&&!existing.isEmpty())continue;
                remaining=items.insertItem(input,remaining,false);
            }
        }
        return remaining;
    }
    @Override public ItemStack quickMoveStack(Player player,int index){
        if(index<0||index>=slots.size()||index==sampleMenuSlot||!stillValid(player))return ItemStack.EMPTY;
        var slot=slots.get(index);
        if(!slot.hasItem()||!slot.mayPickup(player))return ItemStack.EMPTY;
        ItemStack before=slot.getItem().copy(),moving=before.copy();
        if(index>=playerFirst){
            if(market!=null&&!market.canSell(before))return ItemStack.EMPTY;
            moving=moveToInputs(moving);
        }else{
            moveItemStackTo(moving,playerFirst,slots.size(),true);
        }
        if(moving.getCount()==before.getCount())return ItemStack.EMPTY;
        slot.set(moving.isEmpty()?ItemStack.EMPTY:moving);
        slot.onTake(player,moving);
        return before;
    }
    int setting(int index){return settings.get(index);}
    Slot sampleSlot(){return slots.get(sampleMenuSlot);}
    boolean hasTemplate(){return sampleSlot().hasItem();}
    boolean showSampleWarning(){return setting(SAMPLE_WARNING)!=0;}
    int buyStatus(){return setting(3)&~MarketInterfaceEntity.BUY_PENDING;}
    boolean mayAdjustStock(){return hasTemplate()&&(setting(3)&MarketInterfaceEntity.BUY_PENDING)==0;}
}
