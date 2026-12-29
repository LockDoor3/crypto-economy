package com.sss.cryptoeconomy;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/** Actual native NeoForge transaction, exercised through the production market stock journal. */
public final class MarketTransactionRollbackTest {
    private static void ok(boolean b,String why){if(!b)throw new AssertionError(why);}
    public static void main(String[] args)throws Exception{
        // Native item/transaction APIs in the same isolated loader used by MarketItemOwnerTest.
        com.sss.cryptoeconomy.realty.PortRealtyBootstrap.prepare();
        net.minecraft.SharedConstants.tryDetectVersion();
        var boot=net.minecraft.server.Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        net.minecraft.core.registries.BuiltInRegistries.bootStrap();
        var lookup=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
        com.sss.cryptoeconomy.realty.PortRealtyBootstrap.bindTestItems(lookup,Items.STONE,Items.DIRT);
        int[] dirty={0};
        MarketInventory stock=new MarketInventory(3){@Override public void setChanged(){dirty[0]++;}};
        stock.setItem(0,new ItemStack(Items.STONE,3));
        stock.setItem(1,new ItemStack(Items.DIRT,5));dirty[0]=0;
        try(var root=Transaction.openRoot()){
            stock.replaceInTransaction(0,new ItemStack(Items.STONE,6),root);
            try(var nested=Transaction.open(root)){
                stock.replaceInTransaction(0,new ItemStack(Items.STONE,12),nested);
                stock.replaceInTransaction(1,ItemStack.EMPTY,nested);
            }
            ok(stock.getItem(0).getCount()==6&&stock.getItem(1).getCount()==5&&dirty[0]==0,"nested abort restores exact parent state");
            try(var nested=Transaction.open(root)){
                stock.replaceInTransaction(1,new ItemStack(Items.DIRT,1),nested);nested.commit();
            }
            ok(stock.getItem(1).getCount()==1&&dirty[0]==0,"nested commit is still tentative");
        }
        ok(stock.getItem(0).getCount()==3&&stock.getItem(1).getCount()==5&&dirty[0]==0,"root rollback restores both slots; no dirty/save callback");
        try(var root=Transaction.openRoot()){
            stock.replaceInTransaction(0,new ItemStack(Items.STONE,8),root);
            stock.replaceInTransaction(1,ItemStack.EMPTY,root);
            root.commit();
        }
        ok(stock.getItem(0).getCount()==8&&stock.getItem(1).isEmpty()&&dirty[0]==1,"only committed stock survives; exactly one dirty callback");
        System.out.println("Actual NeoForge market nested/root rollback and commit verified.");
    }
}
