package com.sss.cryptoeconomy;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.enchantment.Enchantments;

/** Uses the real client-side market inventory for both tiers, without starting a world. */
public final class MarketSalePredictionTest {
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        var guard=Bootstrap.class.getDeclaredField("isBootstrapped");guard.setAccessible(true);guard.setBoolean(null,true);
        PortVanillaFixtures.prepareOfflineLoader();
        BuiltInRegistries.bootStrap();
        var original=new ItemStack(Items.DIAMOND_SWORD);
        original.enchant(PortVanillaFixtures.enchant(Enchantments.SHARPNESS),2);
        original.set(DataComponents.REPAIR_COST,1);
        var pristine=original.copy();
        var worn=original.copy();worn.setDamageValue(1);
        for(boolean advanced:new boolean[]{false,true}){
            var inventory=MarketInterfaceMenu.clientSaleItems(advanced);
            for(int lane=0;lane<MarketSlotLayout.lanes(advanced);lane++){
                int input=MarketSlotLayout.input(lane);
                check(inventory.isItemValid(input,original),"allow intact enchanted sword in sale input");
                check(inventory.insertItem(input,worn,false).getCount()==1,"reject actual insert of slightly worn enchanted sword");
                check(inventory.getStackInSlot(input).isEmpty(),"denied prediction leaves slot empty");
                check(inventory.insertItem(input,original,true).isEmpty(),"simulate intact sale intake");
                check(inventory.getStackInSlot(input).isEmpty(),"simulation has no side effects");
                check(inventory.insertItem(input,original.copy(),false).isEmpty(),"predict intact sale intake");
                check(ItemStack.isSameItemSameComponents(inventory.getStackInSlot(input),pristine),"retain all actual NBT");
                check(!inventory.isItemValid(MarketSlotLayout.output(lane),original),"output remains take-only");
            }
            check(!inventory.isItemValid(MarketSlotLayout.TEMPLATE,original),"sample slot not a sale lane");
        }
        check(ItemStack.isSameItemSameComponents(original,pristine),"original sword untouched");
        System.out.println("Market prediction: basic and nine advanced lanes, damaged vs intact enchanted stack passed.");
    }
}
