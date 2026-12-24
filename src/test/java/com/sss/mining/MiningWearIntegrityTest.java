package com.sss.mining;
import java.math.BigInteger;
import java.util.*;
import java.lang.reflect.Proxy;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.registries.*;
/** Offline test of the actual item predicates and crafting recipe; registry fixtures live in this JVM only. */
public class MiningWearIntegrityTest {
 static HolderLookup.Provider lookup;
 static int saleChecks, recipes, malformedChecks; static final java.lang.reflect.Method sale;
 static {try{sale=Class.forName("com.sss.cryptoeconomy.ShopSaleEligibility").getDeclaredMethod("matches",ItemStack.class,ItemStack.class);sale.setAccessible(true);}catch(Exception e){throw new RuntimeException(e);}}
 static void expect(boolean v,String s){if(!v)throw new AssertionError(s);}
 static void sale(ItemStack s,ItemStack canon,boolean yes)throws Exception{
    var n=encode(s);expect(((Boolean)sale.invoke(null,s,canon))==yes,"sale "+MiningStackData.tag(s)); expect(n.equals(encode(s)),"item mutated");saleChecks++;
 }
 static CraftingInput grid(ItemStack... items){return CraftingInput.of(items.length,1,Arrays.asList(items));}
 static net.minecraft.nbt.Tag[] invalidWork(){return new net.minecraft.nbt.Tag[]{
   net.minecraft.nbt.LongTag.valueOf(-1),net.minecraft.nbt.LongTag.valueOf(Long.MIN_VALUE),
   net.minecraft.nbt.IntTag.valueOf(0),net.minecraft.nbt.IntTag.valueOf(8),
   net.minecraft.nbt.StringTag.valueOf("not a number"), net.minecraft.nbt.DoubleTag.valueOf(0.0),
   net.minecraft.nbt.DoubleTag.valueOf(0.5), new CompoundTag()};}
 static ItemStack card(Gpu item,long w){var s=new ItemStack(item);if(w!=0)MiningStackData.update(s,t->t.putLong("Work",w));return s;}
 static void recipe(ModuleRecipe recipe,Gpu gpu,Gpu module,long x,long y,long z)throws Exception{
   var grid=grid(card(gpu,x),card(gpu,y),card(gpu,z),ItemStack.EMPTY);
   expect(recipe.matches(grid,null),"recipe declined normal inputs");
   var output=recipe.assemble(grid);
   var expect=BigInteger.valueOf(x).add(BigInteger.valueOf(y)).add(BigInteger.valueOf(z)).add(BigInteger.TWO).divide(BigInteger.valueOf(3)).longValueExact();
   expect(output.getItem()==module&&Gpu.wear(output)==expect,"wrong cassette wear");
   sale(output,new ItemStack(module),expect==0);recipes++;
 }
 private static net.minecraft.nbt.Tag encode(ItemStack stack){return ItemStack.OPTIONAL_CODEC.encodeStart(lookup.createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE),stack).getOrThrow();}
 public static void main(String[] args)throws Exception{
   com.sss.cryptoeconomy.realty.PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
   var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);BuiltInRegistries.bootStrap();
   var registry=(MappedRegistry<Item>)BuiltInRegistries.ITEM;
   registry.unfreeze(false);
   var gpu=new Gpu(5);var cassette=new Gpu(5,3,true);Registry.register(registry,Mining.id("cmp_170hx"),gpu);Registry.register(registry,Mining.id("gpu_module_170hx"),cassette);
   lookup=VanillaRegistries.createWorldLookup();
   com.sss.cryptoeconomy.realty.PortRealtyBootstrap.bindTestItems(lookup,gpu,cassette,Items.STONE,Items.DIAMOND);
   runChecks(gpu,cassette);
 }
 public static void nativeRun(net.minecraft.server.MinecraftServer server)throws Exception{
   lookup=server.registryAccess();
   var gpu=(Gpu)BuiltInRegistries.ITEM.getValue(Mining.id("cmp_170hx"));var cassette=Mining.MODULE.get();
   if(!(gpu instanceof Gpu)||cassette==null)throw new AssertionError("Missing native registered mining parts");
   runChecks(gpu,cassette);
 }
 private static void runChecks(Gpu gpu,Gpu cassette)throws Exception{
   var mending=lookup.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.MENDING);
   var unbreaking=lookup.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.UNBREAKING);
   for(var item:new Gpu[]{gpu,cassette}){
     var canon=new ItemStack(item);
     expect(!canon.isEnchantable()&&!item.supportsEnchantment(canon,mending),"enchanting disabled");
     expect(!canon.isDamageableItem()&&!canon.has(net.minecraft.core.component.DataComponents.REPAIRABLE),"no vanilla repair");
     for(long work:new long[]{0,1,2,2000,604_800_000L,1_209_600_000L-1,1_209_600_000L,1_209_600_001L,Long.MAX_VALUE}){
       for(int ench=0;ench<3;ench++){var stack=card(item,work);if(ench>0)stack.enchant(unbreaking,3);if(ench>1)stack.enchant(mending,1);
          sale(stack,canon,work==0);expect(item.isBarVisible(stack)==(work!=0),"wear bar");
       }
     }
     var zero=canon.copy();MiningStackData.update(zero,t->t.putLong("Work",0));sale(zero,canon,true);
     for(var v:invalidWork()){var bad=canon.copy();MiningStackData.update(bad,t->t.put("Work",v));sale(bad,canon,false);
        var before=encode(bad);
        expect(Gpu.wear(bad)==Long.MAX_VALUE&&!Gpu.validWear(bad),"invalid wear not spendable");
        expect(before.equals(encode(bad)),"wear query mutated invalid custom data");malformedChecks++;}
     var extra=card(item,123);MiningStackData.update(extra,t->{var nested=new CompoundTag();nested.putString("Marker","preserve");t.put("Unrelated",nested);});
     var before=encode(extra);
     for(int i=0;i<1000;i++)expect(Gpu.wear(extra)==123&&Gpu.validWear(extra),"wear query changed");
     expect(before.equals(encode(extra)),"wear query mutated unrelated custom data");
   }
   var recipe=new ModuleRecipe();
   for(long x:new long[]{0,1,2,3,2000,1_209_600_000L,Long.MAX_VALUE-1,Long.MAX_VALUE})for(long y:new long[]{0,1,2,Long.MAX_VALUE})for(long z:new long[]{0,1,2,Long.MAX_VALUE})recipe(recipe,gpu,cassette,x,y,z);
   for(var tag:invalidWork())for(int pos=0;pos<3;pos++){
      ItemStack[] parts={card(gpu,0),card(gpu,123),card(gpu,5)};
      var bad=parts[pos];MiningStackData.update(bad,t->t.put("Work",tag));var original=encode(bad);var grid=grid(parts);
      expect(!recipe.matches(grid,null),"no recipe for invalid wear: "+tag.getClass());
      expect(recipe.assemble(grid).isEmpty(),"no cassette for invalid wear");
      expect(original.equals(encode(bad)),"recipe mutated input");malformedChecks++;
   }
   var r=new Random(613);
   for(int i=0;i<200;i++)recipe(recipe,gpu,cassette,r.nextLong()&Long.MAX_VALUE,r.nextLong()&Long.MAX_VALUE,r.nextLong()&Long.MAX_VALUE);
   expect(!recipe.matches(grid(card(gpu,0),ItemStack.EMPTY,card(gpu,0)),null),"two cards");
   expect(!recipe.matches(grid(card(gpu,0),new ItemStack(Items.DIAMOND),card(gpu,0)),null),"different item");
   System.out.println("PASS: "+saleChecks+" actual sale decisions; "+recipes+" actual valid ModuleRecipe assemblies against BigInteger; "+malformedChecks+" fail-closed checks; no vanilla GPU/cassette repair/enchant; no changed sale input NBT");
 }
}
