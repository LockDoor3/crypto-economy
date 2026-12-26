package com.sss.cryptoeconomy;

import io.netty.buffer.Unpooled;
import java.math.BigInteger;
import java.util.HashSet;
import net.minecraft.SharedConstants;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;

public final class FireworkPricesTest {
    private static int cases;
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);cases++;}
    private static BigInteger n(long i){return BigInteger.valueOf(i);}
    private static ItemStack craft(int flight,boolean explosive){
        var ingredients=NonNullList.withSize(9,ItemStack.EMPTY);
        ingredients.set(0,new ItemStack(Items.PAPER));
        for(int i=1;i<=flight;i++)ingredients.set(i,new ItemStack(Items.GUNPOWDER));
        if(explosive){
            var star=new ItemStack(Items.FIREWORK_STAR);star.getOrCreateTagElement("Explosion").putIntArray("Colors",new int[]{0xff00ff});
            ingredients.set(4,star);
        }
        var grid=new TransientCraftingContainer(null,3,3,ingredients);
        var recipe=new FireworkRocketRecipe(new ResourceLocation("crypto_economy","fixture_firework"),CraftingBookCategory.MISC);
        check(recipe.matches(grid,null),"native firework recipe matches");
        return recipe.assemble(grid,RegistryAccess.EMPTY);
    }
    public static void main(String[] args)throws Exception{
        SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var keys=new HashSet<FireworkPrices.Key>();
        for(int i=1;i<=3;i++){
            var nativeResult=craft(i,false);
            var expected=FireworkPrices.rocket(i);
            check(nativeResult.getCount()==3&&FireworkPrices.flight(nativeResult)==i,"native duration "+i);
            check(ItemStack.isSameItemSameTags(nativeResult,expected),"canonical matches actual 1.20.1 recipe");
            check(ShopSaleEligibility.matches(nativeResult,expected),"sale accepts only matching rocket");
            check(MarketItemOwner.matchesCanonical(nativeResult,expected),"research sample is canonical");
            check(keys.add(FireworkPrices.key(nativeResult)),"distinct menu lookup key");
            var buffer=new FriendlyByteBuf(Unpooled.buffer());
            try{
                buffer.writeItem(expected);var decoded=buffer.readItem();
                check(ItemStack.isSameItemSameTags(decoded,expected),"standard item wire roundtrip");
                check(FireworkPrices.key(decoded).equals(FireworkPrices.key(expected)),"wire preserves key");
            }finally{buffer.release();}
            for(int j=1;j<=3;j++)check(ShopSaleEligibility.matches(nativeResult,FireworkPrices.rocket(j))==(i==j),"wrong duration not sold");
            var explosive=craft(i,true);
            check(FireworkPrices.flight(explosive)==-1&&!ShopSaleEligibility.matches(explosive,expected),"explosive rockets excluded");
            check(FireworkPrices.cents(n(32),n(192),i).equals(n(74+(i-1)*64)),"default exact floor");
        }
        check(FireworkPrices.flight(new ItemStack(Items.FIREWORK_ROCKET))==-1,"tagless excluded");
        for(Tag raw:new Tag[]{ByteTag.valueOf((byte)-1),ByteTag.valueOf((byte)0),ByteTag.valueOf((byte)4),IntTag.valueOf(1),StringTag.valueOf("1")}){
            var bad=FireworkPrices.rocket(1);bad.getOrCreateTagElement("Fireworks").put("Flight",raw);
            check(FireworkPrices.flight(bad)==-1&&!ShopSaleEligibility.matches(bad,FireworkPrices.rocket(1)),"malformed flight excluded");
        }
        var extra=FireworkPrices.rocket(1);extra.getOrCreateTagElement("Fireworks").putBoolean("Unknown",true);
        check(FireworkPrices.flight(extra)==-1&&!ShopSaleEligibility.matches(extra,FireworkPrices.rocket(1)),"extra content excluded");
        for(int paper=1;paper<=80;paper++)for(int powder=1;powder<=80;powder++){
            var base=FireworkPrices.cents(n(paper),n(powder),1);
            if(base==null)continue;
            BigInteger prev=BigInteger.ZERO;
            for(int flight=1;flight<=3;flight++){
                var quote=FireworkPrices.quoteCents(base,1,n(paper),n(powder),flight);
                check(quote!=null&&quote.compareTo(prev)>=0,"monotone unit quote");
                check(quote.multiply(n(3)).compareTo(n(paper+powder*flight))<=0,"cannot profit by crafting and selling at default source input prices");
                prev=quote;
            }
        }
        check(FireworkPrices.quoteCents(n(740),10,n(32),n(192),2).equals(n(1380)),"configured bundle adds only incremental gunpowder, unchanged base");
        System.out.println("Forge native plain firework parity: "+cases+" checks passed");
    }
}
