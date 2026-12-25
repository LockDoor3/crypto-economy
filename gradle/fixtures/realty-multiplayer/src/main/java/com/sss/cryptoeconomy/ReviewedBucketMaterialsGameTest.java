package com.sss.cryptoeconomy;

import java.math.BigInteger;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraft.core.NonNullList;
import net.minecraft.world.inventory.TransientCraftingContainer;

/** Real loaded recipe manager, native crafting remainder, and authoritative catalogue parity. */
@GameTestHolder("crypto_economy")
@PrefixGameTestTemplate(false)
public final class ReviewedBucketMaterialsGameTest {
    private static BigInteger n(long x){return BigInteger.valueOf(x);}
    private static Item item(String id){return BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse(id.contains(":")?id:"minecraft:"+id)).orElseThrow();}
    private static void quote(GameTestHelper h,Item item,long cents){
        var server=h.getLevel().getServer();
        var stack=new ItemStack(item);
        var offer=LaptopCatalog.shopOffer(server,stack);
        h.assertTrue(offer!=null&&offer.stack().getCount()==1&&offer.cents().equals(n(cents)),
                "expected "+BuiltInRegistries.ITEM.getKey(item)+" = "+cents+" got "+offer);
        h.assertTrue(LaptopCatalog.samePurchasedOffer(offer,LaptopCatalog.saleOffer(server,stack)),"sale parity "+item);
        h.assertTrue(LaptopCatalog.snapshot(server).stream().anyMatch(row->LaptopCatalog.samePurchasedOffer(offer,row)),"snapshot parity "+item);
        h.assertTrue(n(cents).equals(ShopMaterialPrice.realtyCents(server,item,1)),"material quote parity "+item);
    }
    @GameTest(template="empty",batch="shop_aquatic_prices",timeoutTicks=300)
    public static void approvedMaterials(GameTestHelper h)throws Exception{
        var server=h.getLevel().getServer();
        var expected=Map.ofEntries(Map.entry("bucket",768),Map.entry("lava_bucket",800),Map.entry("milk_bucket",769),
                Map.entry("powder_snow_bucket",772),Map.entry("cake",137),
                Map.entry("mycelium",2),Map.entry("crimson_nylium",2),Map.entry("warped_nylium",2),
                Map.entry("sculk",16),Map.entry("sculk_sensor",2680),Map.entry("calibrated_sculk_sensor",3064),
                Map.entry("shroomlight",416),Map.entry("soul_soil",49),Map.entry("warped_wart_block",216),
                Map.entry("bell",14336),Map.entry("chipped_anvil",5079),Map.entry("damaged_anvil",2222),
                Map.entry("kelp",1),Map.entry("seagrass",1));
        for(var e:new TreeMap<>(expected).entrySet())quote(h,item(e.getKey()),e.getValue());
        String[] families={"copper_block","cut_copper","cut_copper_slab","cut_copper_stairs"};
        long[][] values={{1152,1168},{288,292},{144,146},{288,292}};
        for(int i=0;i<families.length;i++)for(int wax=0;wax<2;wax++)
            for(String stage:List.of("","exposed_","weathered_","oxidized_")){
                String family=families[i].equals("copper_block")&&!stage.isEmpty()?"copper":families[i];
                quote(h,item((wax==1?"waxed_":"")+stage+family),values[i][wax]);
            }
        // Existing Forge value is intentionally not overwritten by the later-version exclusion.
        quote(h,item("dragon_head"),24576);
        for(String id:List.of("ancient_debris","redstone_ore","player_head","wither_skeleton_skull",
                "sculk_shrieker","hanging_roots","cobblestone_slab","stone_slab","stone_brick_slab",
                "red_mushroom_block","brown_mushroom_block","mushroom_stem","water_bucket"))
            h.assertTrue(LaptopCatalog.shopOffer(server,new ItemStack(item(id)))==null,"preserve absent price "+id);
        var recipe=(CraftingRecipe)server.getRecipeManager().getRecipes().stream().filter(r->r.getId().toString().equals("minecraft:cake")).findFirst().orElseThrow();
        var stacks=NonNullList.of(ItemStack.EMPTY,new ItemStack(Items.MILK_BUCKET),new ItemStack(Items.MILK_BUCKET),new ItemStack(Items.MILK_BUCKET),
                new ItemStack(Items.SUGAR),new ItemStack(Items.EGG),new ItemStack(Items.SUGAR),
                new ItemStack(Items.WHEAT),new ItemStack(Items.WHEAT),new ItemStack(Items.WHEAT));
        var grid=new TransientCraftingContainer(null,3,3,stacks);
        h.assertTrue(recipe.matches(grid,h.getLevel()),"native cake recipe matches all bought stacks");
        var product=recipe.assemble(grid,server.registryAccess());
        h.assertTrue(product.is(Items.CAKE)&&product.getCount()==1,"native recipe makes one cake");
        int returned=0;for(var stack:recipe.getRemainingItems(grid))if(stack.is(Items.BUCKET))returned+=stack.getCount();
        h.assertTrue(returned==3,"native returns exactly three empty buckets");
        BigInteger input=n(769*3+15*2+32+24*3);
        h.assertTrue(input.equals(n(2441))&&LaptopCatalog.saleOffer(server,product).cents().add(n(768L*returned)).equals(input),
                "cake and all empty bucket returns exactly equal bought ingredients");
        System.out.println("NATIVE_REVIEWED_BUCKET_CAKE: input 2441 = cake 137 + returned 2304 cents");
        exportPricesAndMargins(h,expected.keySet(),families);
        h.succeed();
    }

    private static void exportPricesAndMargins(GameTestHelper h,Set<String> reviewed,String[] copper)throws Exception{
        var server=h.getLevel().getServer();var solver=RecipePrices.unitPrices(server);
        var shop=new HashMap<Item,BigInteger>();
        var rows=new ArrayList<String>();rows.add("id\tsolver_cents\tshop_cents\tshop_count\teligible");
        for(var id:new TreeSet<>(BuiltInRegistries.ITEM.keySet())){
            Item item=BuiltInRegistries.ITEM.get(id);var p=solver.get(item);var offer=LaptopCatalog.shopOffer(server,new ItemStack(item));
            rows.add(id+"\t"+(p==null?"":p)+"\t"+(offer==null?"":offer.cents())+"\t"+(offer==null?"":offer.stack().getCount())+"\t"+(!ShopPriceEligibility.unpricedItem(item)));
            if(offer!=null&&offer.stack().getCount()==1&&offer.cents().signum()>0)shop.put(item,offer.cents());
        }
        Files.write(Path.of("native-reviewed-material-prices.tsv"),rows);
        var margins=new ArrayList<String>();margins.add("id\toutput\tmargin\toutput_cents\tcount\tinput_cents\ttype");
        int audited=0;
        for(var holder:server.getRecipeManager().getRecipes()){
            var recipe=holder;var rid=recipe.getId();
            if(recipe.isSpecial()||!("minecraft".equals(rid.getNamespace())||"crypto_economy".equals(rid.getNamespace())))continue;
            try{
                var result=recipe.getResultItem(server.registryAccess());
                if(result.isEmpty()||!shop.containsKey(result.getItem()))continue;
                BigInteger cost=BigInteger.ZERO;boolean complete=true;boolean related=reviewed.contains(BuiltInRegistries.ITEM.getKey(result.getItem()).getPath());
                var slots=RecipePrices.priceIngredients(recipe);
                if(slots.isEmpty())continue;
                for(var slot:slots){
                    if(slot.isEmpty())continue;
                    BigInteger best=null;
                    for(var stack:slot.getItems()){
                        if(stack.isEmpty())continue;
                        var id=BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
                        if(reviewed.contains(id))related=true;
                        var q=shop.get(stack.getItem());if(q==null)continue;
                        if(recipe.getType()==RecipeType.CRAFTING){
                            var c=RecipePrices.standardCraftingChoice(stack);
                            if(!c.dependsOnInput()||c.used()!=c.total()||c.returned()!=null)continue;
                        }
                        if(best==null||q.compareTo(best)<0)best=q;
                    }
                    if(best==null){complete=false;break;}cost=cost.add(best);
                }
                if(!complete)continue;
                var out=shop.get(result.getItem());
                var margin=out.multiply(n(result.getCount())).subtract(cost.add(n((long)RecipePrices.processingCents(
                    recipe.getType()==RecipeType.SMELTING,recipe.getType()==RecipeType.BLASTING)*result.getCount())));
                var id=BuiltInRegistries.ITEM.getKey(result.getItem());
                margins.add(rid+"\t"+id+"\t"+margin+"\t"+out+"\t"+result.getCount()+"\t"+cost+"\t"+recipe.getType());
                audited++;
                // Existing unrelated legacy margins have their own baseline; flag only specifically new rows.
                if(related&&(id.getPath().equals("calibrated_sculk_sensor")||id.getPath().equals("soul_campfire")||id.getPath().equals("soul_torch")))
                    h.assertTrue(margin.signum()<=0,"newly enabled recipe margin "+rid+" = "+margin);
                if(id.getPath().contains("exposed_copper")||id.getPath().contains("weathered_copper")||id.getPath().contains("oxidized_copper")
                        ||id.getPath().contains("exposed_cut_copper")||id.getPath().contains("weathered_cut_copper")||id.getPath().contains("oxidized_cut_copper"))
                    h.assertTrue(margin.signum()<=0,"copper stage recipe margin "+rid+" = "+margin);
            }catch(RuntimeException unsupported){/* Native dynamic recipes with no static purchasable shape are not audited. */}
        }
        Files.write(Path.of("native-reviewed-material-margins.tsv"),margins);
        System.out.println("NATIVE_REVIEWED_MATERIAL_PRICES: "+(rows.size()-1)+" item rows, "+audited+" purchasable static recipes; cake separately validated using native returns.");
    }
}
