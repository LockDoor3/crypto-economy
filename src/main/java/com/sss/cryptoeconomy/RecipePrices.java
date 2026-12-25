package com.sss.cryptoeconomy;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.InputStreamReader;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;

/** Own base prices and bundled reference fallbacks. Resolve other prices from the active recipe manager. */
final class RecipePrices {
    private static final int MAX_PASSES=64;
    private record ResolvedPrices(Map<Item,BigInteger> cents,boolean hasNativeLava) {}
    private static final Map<RecipeManager,ResolvedPrices> CACHE=new WeakHashMap<>();
    private static final Map<String,BigInteger> SEEDS=readSeeds();
    private static final ReferenceData REFERENCE=readReference();
    // Historical SHOP recipe valuations, independent of the current construction material prices.
    private static final long LAVA_RECIPE_CONTENT=ReviewedBucketPrices.LAVA_CONTENT_CENTS, WATER_RECIPE_CONTENT=1;
    private RecipePrices(){}

    record Fraction(BigInteger num,BigInteger den) implements Comparable<Fraction> {
        Fraction {
            BigInteger gcd=num.gcd(den);
            num=num.divide(gcd);den=den.divide(gcd);
        }
        static Fraction whole(BigInteger n){return new Fraction(n,BigInteger.ONE);}
        Fraction add(Fraction x){return new Fraction(num.multiply(x.den).add(x.num.multiply(den)),den.multiply(x.den));}
        Fraction subtract(Fraction x){return new Fraction(num.multiply(x.den).subtract(x.num.multiply(den)),den.multiply(x.den));}
        Fraction scale(int used,int total){return new Fraction(num.multiply(BigInteger.valueOf(used)),den.multiply(BigInteger.valueOf(total)));}
        Fraction per(int count){return new Fraction(num,den.multiply(BigInteger.valueOf(count)));}
        BigInteger cents(){
            // 100 seed EMC = 1 USDT, so one whole seed unit is one USDT cent.
            // Sub-cent recipe outputs have no published unit price; keep the exact fraction in the solver.
            return num.signum() > 0 ? num.divide(den) : BigInteger.ZERO;
        }
        @Override public int compareTo(Fraction x){return num.multiply(x.den).compareTo(x.num.multiply(den));}
    }

    record Price(Fraction value,Set<Item> parents) {}
    record Formula(Item result,int count,List<List<Choice>> choices,int processingCents) {}

    /** A slot alternative and its own actual remainder; used/total is the fraction of a tool consumed. */
    record Choice(Item item,int used,int total,Item returned,int returnedCount,long fixedContentCents) {
        static Choice consumed(Item item){return new Choice(item,1,1,null,0,-1);}
        boolean dependsOnInput(){return fixedContentCents<0&&used>0;}
    }
    private static final Fraction ZERO=Fraction.whole(BigInteger.ZERO);

    static int processingCents(boolean smelting,boolean blasting){
        return smelting||blasting?2:0;
    }

    static Fraction outputPrice(Fraction inputs,int outputCount,int processingCents){
        return inputs.per(outputCount).add(Fraction.whole(BigInteger.valueOf(processingCents)));
    }
    private record ReferenceRule(String output,int count,Map<String,Integer> inputs) {}
    private record ReferenceData(Map<String,BigInteger> seeds,List<ReferenceRule> recipes) {}

    static synchronized Map<Item,BigInteger> unitPrices(MinecraftServer server){
        return resolved(server).cents();
    }

    /** Rebuild from the fully-applied server recipes and tags, then publish the complete snapshot. */
    static synchronized Map<Item,BigInteger> refresh(MinecraftServer server){
        var prices=solve(server);
        CACHE.put(server.getRecipeManager(),prices);
        ShopMaterialPrice.pricesChanged();
        return prices.cents();
    }

    /** NeoForge's shared tags use c:, but some compatibility datapacks still publish forge:. */
    private static Set<Item> priceTagItems(ResourceLocation id){
        var result=new HashSet<Item>();
        BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM,id)).ifPresent(tag->tag.forEach(h->result.add(h.value())));
        if(id.getNamespace().equals("forge")||id.toString().equals("minecraft:music_discs")){
            var common=ResourceLocation.fromNamespaceAndPath("c",id.getPath());
            BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM,common)).ifPresent(tag->tag.forEach(h->result.add(h.value())));
        }
        return result;
    }

    private static ResolvedPrices resolved(MinecraftServer server){
        return CACHE.computeIfAbsent(server.getRecipeManager(),unused->solve(server));
    }

    static synchronized boolean hasNativeLavaPrice(MinecraftServer server){
        return resolved(server).hasNativeLava();
    }

    private static ResolvedPrices solve(MinecraftServer server){
        Map<Item,Price> prices=new HashMap<>();
        SEEDS.forEach((key,value)->{
            if(!key.startsWith("#"))return;
            var id=ResourceLocation.tryParse(key.substring(1));
            if(id==null)return;
            priceTagItems(id).forEach(item->
                    prices.merge(item,new Price(Fraction.whole(value),Set.of()),
                            (a,b)->a.value.compareTo(b.value)<=0?a:b));
        });
        SEEDS.forEach((key,value)->{
            if(key.startsWith("#"))return;
            var id=ResourceLocation.tryParse(key);
            if(id!=null)BuiltInRegistries.ITEM.getOptional(id).ifPresent(item->
                    prices.put(item,new Price(Fraction.whole(value),Set.of())));
        });
        // Reference prices are fallbacks; they never override our existing item or tag prices.
        Map<Item,Price> importedTags=new HashMap<>();
        REFERENCE.seeds().forEach((key,value)->{
            if(!key.startsWith("#"))return;
            var id=ResourceLocation.tryParse(key.substring(1));
            if(id==null)return;
            priceTagItems(id).forEach(item->{
                if(!"minecraft".equals(BuiltInRegistries.ITEM.getKey(item).getNamespace()))
                    importedTags.merge(item,new Price(Fraction.whole(value),Set.of()),
                            (a,b)->a.value.compareTo(b.value)<=0?a:b);
            });
        });
        REFERENCE.seeds().forEach((key,value)->{
            if(key.startsWith("#"))return;
            var id=ResourceLocation.tryParse(key);
            if(id!=null)BuiltInRegistries.ITEM.getOptional(id).ifPresent(item->
                    prices.putIfAbsent(item,new Price(Fraction.whole(value),Set.of())));
        });
        importedTags.forEach(prices::putIfAbsent);
        // Keep unpriced ores out of the solver entirely, including the prices of dependent recipes.
        prices.keySet().removeIf(ShopPriceEligibility::unpricedItem);
        Set<Item> fixed=Set.copyOf(prices.keySet());
        var formulas=new ArrayList<Formula>();
        server.getRecipeManager().getRecipes().stream().sorted(Comparator.comparing(recipe->recipe.id().toString())).forEach(holder->{
            var recipe=holder.value();
            try{
                if(recipe.isSpecial()){
                    for(var coloring:ShulkerColorPriceRecipes.forRecipe(recipe)){
                        if(!fixed.contains(coloring.output())&&!ShopPriceEligibility.unpricedItem(coloring.output())){
                            formulas.add(new Formula(coloring.output(),1,
                                    List.of(List.of(Choice.consumed(coloring.base())),List.of(Choice.consumed(coloring.dye()))),0));
                        }
                    }
                    return;
                }
                ItemStack out=recipe.getResultItem(server.registryAccess());
                if(!plainRecipeStack(out)||fixed.contains(out.getItem())||ShopPriceEligibility.unpricedItem(out.getItem()))return;
                var choices=new ArrayList<List<Choice>>();
                boolean standard=recipe.getClass()==ShapedRecipe.class||recipe.getClass()==ShapelessRecipe.class;
                boolean unambiguous=true;
                var inputs=new ArrayList<List<ItemStack>>();
                for(Ingredient ingredient:priceIngredients(recipe)){
                    if(ingredient==Ingredient.EMPTY){inputs.add(List.of());continue;}
                    var variants=ingredient.getItems();
                    var alternatives=Arrays.stream(variants).filter(RecipePrices::plainRecipeStack).toList();
                    if(alternatives.isEmpty())return;
                    unambiguous&=variants.length==1;
                    inputs.add(alternatives);
                }
                List<ItemStack> remainder=!standard&&unambiguous&&recipe instanceof CraftingRecipe craft
                        ? fixedCraftingRemainder(craft,inputs,out,server) : List.of();
                for(int slot=0;slot<inputs.size();slot++){
                    var alternatives=inputs.get(slot);
                    if(alternatives.isEmpty())continue;
                    if(standard)choices.add(alternatives.stream().map(RecipePrices::standardCraftingChoice).distinct().toList());
                    else if(slot<remainder.size())
                        choices.add(List.of(craftingChoice(alternatives.get(0).copyWithCount(1),remainder.get(slot))));
                    else choices.add(alternatives.stream().map(stack->Choice.consumed(stack.getItem())).distinct().toList());
                }
                if(!choices.isEmpty())formulas.add(new Formula(out.getItem(),out.getCount(),List.copyOf(choices),processingCents(recipe.getType()==RecipeType.SMELTING,recipe.getType()==RecipeType.BLASTING)));
            }catch(RuntimeException unsupported){
                // Dynamic or custom recipes without a static priced shape do not enter the catalogue.
            }
        });
        // Rules here are deliberate item-only, deterministic transformations, not arbitrary machine outputs.
        for(var rule:REFERENCE.recipes()){
            var outId=ResourceLocation.tryParse(rule.output());
            if(outId==null||rule.count()<1||rule.count()>64)continue;
            var result=BuiltInRegistries.ITEM.getOptional(outId).orElse(Items.AIR);
            if(result==Items.AIR||fixed.contains(result)||ShopPriceEligibility.unpricedItem(result))continue;
            List<List<Choice>> choices=new ArrayList<>();
            boolean known=true;
            for(var input:rule.inputs().entrySet()){
                var id=ResourceLocation.tryParse(input.getKey());
                var item=id==null?Items.AIR:BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR);
                if(item==Items.AIR||input.getValue()<1||input.getValue()>64){known=false;break;}
                for(int n=0;n<input.getValue();n++)choices.add(List.of(Choice.consumed(item)));
            }
            if(known&&!choices.isEmpty())formulas.add(new Formula(result,rule.count(),List.copyOf(choices),0));
        }
        resolveFormulas(formulas,prices);
        // Vanilla produces three plain rockets from one paper and one to three gunpowder.
        // This special recipe has no ordinary static result; publish the base flight-1 valuation.
        var paper=prices.get(Items.PAPER); var powder=prices.get(Items.GUNPOWDER);
        if(paper!=null&&powder!=null&&!fixed.contains(Items.FIREWORK_ROCKET))
            prices.put(Items.FIREWORK_ROCKET,new Price(paper.value().add(powder.value()).per(3),Set.of(Items.PAPER,Items.GUNPOWDER)));
        // The shop trades whole cents, not the solver's internal fractions. Preserve exact
        // fractions for other prices, but do not overvalue a wood-dependent output relative
        // to the actual published input offers after rebalancing vanilla wood.
        var woodDerived=new HashSet<Item>();
        prices.forEach((item,price)->{
            if(!fixed.contains(item)&&price.parents().stream().anyMatch(RecipePrices::woodBalanceRoot))
                woodDerived.add(item);
        });
        var published=new HashMap<>(capWoodDerivedPrices(cataloguePrices(prices),formulas,woodDerived));
        boolean nativeLava=ReviewedBucketPrices.addDefaults(published);
        return new ResolvedPrices(Map.copyOf(published),nativeLava);
    }

    private static boolean woodBalanceRoot(Item item){
        var id=BuiltInRegistries.ITEM.getKey(item);
        if(!"minecraft".equals(id.getNamespace())||!SEEDS.containsKey(id.toString()))return false;
        String path=id.getPath();
        return path.equals("stick")||!path.startsWith("bamboo_")&&!path.equals("stripped_bamboo_block")
                &&(path.endsWith("_log")||path.endsWith("_wood")||path.endsWith("_stem")
                ||path.endsWith("_hyphae")||path.endsWith("_planks"));
    }

    /**
     * Cap only the affected descendants of the selected wood prices. Whole-cent ordinary
     * recipes consume the selected input offers, so every fully purchasable recipe must
     * cost at least its output offer. A sub-cent output remains unavailable.
     * Fractional tool wear and custom remainders retain the existing exact solver.
     */
    static Map<Item,BigInteger> capWoodDerivedPrices(Map<Item,BigInteger> catalogue,List<Formula> formulas,Set<Item> affected){
        var published=new HashMap<>(catalogue);
        for(int pass=0;pass<MAX_PASSES;pass++){
            boolean changed=false;
            for(var formula:formulas){
                if(!affected.contains(formula.result()))continue;
                var current=published.get(formula.result());
                if(current==null)continue;
                BigInteger total=BigInteger.ZERO;
                boolean known=true;
                for(var alternatives:formula.choices()){
                    BigInteger best=null;
                    for(var choice:alternatives){
                        if(!choice.dependsOnInput()||choice.used()!=choice.total()||choice.returned()!=null)continue;
                        var cost=published.get(choice.item());
                        if(cost!=null&&(best==null||cost.compareTo(best)<0))best=cost;
                    }
                    if(best==null){known=false;break;}
                    total=total.add(best);
                }
                if(!known)continue;
                BigInteger cap=total.divide(BigInteger.valueOf(formula.count()))
                        .add(BigInteger.valueOf(formula.processingCents()));
                if(cap.compareTo(current)>=0)continue;
                if(ShopPriceLimits.valid(cap))published.put(formula.result(),cap);
                else published.remove(formula.result());
                changed=true;
            }
            if(!changed)break;
        }
        return Map.copyOf(published);
    }

    static Map<Item,BigInteger> cataloguePrices(Map<Item,Price> prices){
        var result=new HashMap<Item,BigInteger>();
        prices.forEach((item,price)->{
            if(item==Items.AIR)return;
            BigInteger cents=price.value.cents();
            if(ShopPriceLimits.valid(cents))result.put(item,cents);
        });
        return Map.copyOf(result);
    }

    static void resolveFormulas(List<Formula> formulas,Map<Item,Price> prices){
        Set<Item> fixed=Set.copyOf(prices.keySet());
        if(!relax(formulas,prices,fixed,Map.of()))return; // unfinished bases aren't safe for credits

        // Deducting a moving output price isn't monotone. Freeze only values that can't be affected
        // by any such credit, transitively through all possible positive ingredient choices.
        var dependants=new HashMap<Item,Set<Item>>();
        var variable=new HashSet<Item>();
        var next=new ArrayDeque<Item>();
        for(var formula:formulas){
            if(fixed.contains(formula.result()))continue;
            for(var slot:formula.choices())for(var choice:slot){
                if(choice.returned()!=null&&variable.add(formula.result()))next.add(formula.result());
                if(choice.dependsOnInput())
                    dependants.computeIfAbsent(choice.item(),unused->new HashSet<>()).add(formula.result());
            }
        }
        if(next.isEmpty())return;
        while(!next.isEmpty()){
            for(var output:dependants.getOrDefault(next.remove(),Set.of()))
                if(variable.add(output))next.add(output);
        }
        var stable=new HashMap<>(prices);
        stable.keySet().removeAll(variable);
        relax(formulas,prices,fixed,Map.copyOf(stable));
    }

    private static boolean relax(List<Formula> formulas,Map<Item,Price> prices,Set<Item> fixed,Map<Item,Price> stable){
        for(int pass=0;pass<MAX_PASSES;pass++){
            boolean changed=false;
            for(var recipe:formulas){
                if(fixed.contains(recipe.result))continue;
                Fraction total=ZERO;
                Set<Item> recipeParents=new HashSet<>();
                boolean known=true;
                for(var alternatives:recipe.choices){
                    Fraction best=null;
                    Choice used=null;
                    Price bestInput=null,bestReturned=null;
                    for(var choice:alternatives){
                        Price input=null,returned=null;
                        Fraction cost=ZERO;
                        if(choice.fixedContentCents()>=0)cost=Fraction.whole(BigInteger.valueOf(choice.fixedContentCents()));
                        else if(choice.dependsOnInput()){
                            input=prices.get(choice.item());
                            if(!usablePrice(choice.item(),input,recipe.result))continue;
                            cost=choice.used()==choice.total()?input.value():input.value().scale(choice.used(),choice.total());
                            if(choice.returned()!=null&&stable.containsKey(choice.item())){
                                var credit=stable.get(choice.returned());
                                if(usablePrice(choice.returned(),credit,recipe.result)){
                                    var net=cost.subtract(credit.value().scale(choice.returnedCount(),1));
                                    // A different returned item cannot make an otherwise consumed slot free.
                                    if(net.num().signum()>0){cost=net;returned=credit;}
                                }
                            }
                        }
                        if(best==null||cost.compareTo(best)<0){
                            best=cost;used=choice;bestInput=input;bestReturned=returned;
                        }
                    }
                    if(best==null){known=false;break;}
                    total=total.add(best);
                    if(bestInput!=null){
                        recipeParents.add(used.item());
                        recipeParents.addAll(bestInput.parents());
                    }
                    if(bestReturned!=null){
                        recipeParents.add(used.returned());
                        recipeParents.addAll(bestReturned.parents());
                    }
                }
                if(!known)continue;
                Fraction value=outputPrice(total,recipe.count,recipe.processingCents);
                if(value.num.signum()<=0||value.den.bitLength()>256||value.num.bitLength()>256)continue;
                Price existing=prices.get(recipe.result);
                if(existing==null||value.compareTo(existing.value)<0){
                    prices.put(recipe.result,new Price(value,Set.copyOf(recipeParents)));
                    changed=true;
                }
            }
            if(!changed)return true;
        }
        return false;
    }

    private static boolean usablePrice(Item item,Price price,Item result){
        return price!=null&&price.value().num().signum()>0&&item!=result&&!price.parents().contains(result);
    }

    static List<Ingredient> priceIngredients(Recipe<?> recipe){
        if(recipe.getClass()!=SmithingTransformRecipe.class)return recipe.getIngredients();
        var smithing=(SmithingTransformRecipe)recipe;
        // Resolve smithing ingredients independently of Recipe#getIngredients.
        // Match normal, untagged stacks through the recipe's three public slot predicates.
        var candidates=new ArrayList<ItemStack>();
        for(Item item:BuiltInRegistries.ITEM){
            if(item==Items.AIR)continue;
            var stack=new ItemStack(item);
            if(plainRecipeStack(stack))candidates.add(stack);
        }
        return smithingSlots(candidates,smithing::isTemplateIngredient,smithing::isBaseIngredient,
                smithing::isAdditionIngredient).stream().map(slot->Ingredient.of(slot.stream())).toList();
    }

    static <T> List<List<T>> smithingSlots(Iterable<T> candidates,java.util.function.Predicate<T> isTemplate,
                                         java.util.function.Predicate<T> isBase,java.util.function.Predicate<T> isAddition){
        var template=new ArrayList<T>();
        var base=new ArrayList<T>();
        var addition=new ArrayList<T>();
        for(T candidate:candidates){
            if(isTemplate.test(candidate))template.add(candidate);
            if(isBase.test(candidate))base.add(candidate);
            if(isAddition.test(candidate))addition.add(candidate);
        }
        if(template.isEmpty()||base.isEmpty()||addition.isEmpty())return List.of();
        return List.of(List.copyOf(template),List.copyOf(base),List.copyOf(addition));
    }

    static Choice standardCraftingChoice(ItemStack stack){
        Choice consumed=Choice.consumed(stack.getItem());
        try{
            var input=stack.copyWithCount(1);
            var probe=input.copy();
            var returned=probe.hasCraftingRemainingItem()?probe.getCraftingRemainingItem():ItemStack.EMPTY;
            return craftingChoice(input,returned);
        }catch(RuntimeException unreliable){
            return consumed;
        }
    }

    static Choice craftingChoice(ItemStack input,ItemStack remaining){
        var item=input.getItem();
        var consumed=Choice.consumed(item);
        if(input.getCount()!=1||!plainRecipeStack(input)||remaining==null||remaining.isEmpty()
                ||remaining.getCount()>remaining.getMaxStackSize())return consumed;
        if(remaining.getItem()==item&&remaining.getCount()==1){
            if(ItemStack.isSameItemSameComponents(input,remaining))return new Choice(item,0,1,null,0,-1);
            // Recognize only damage on a normal tool. An altered/ enchanted stack is not a priced tool remainder.
            var withoutDamage=remaining.copy();
            withoutDamage.setDamageValue(input.getDamageValue());
            boolean onlyDamage=ItemStack.isSameItemSameComponents(input,withoutDamage);
            int life=input.getMaxDamage();
            if(onlyDamage&&life>0&&input.isDamageableItem()&&remaining.isDamageableItem()&&remaining.getMaxDamage()==life){
                int wear=remaining.getDamageValue()-input.getDamageValue();
                if(wear>=0&&remaining.getDamageValue()<life)return new Choice(item,wear,life,null,0,-1);
            }
            return consumed;
        }
        if(remaining.getItem()==item||!plainRecipeStack(remaining))return consumed;
        // These explicit fluid rates already apply in this economy. A standard full bucket returning
        // exactly one empty bucket consumes only the fluid, even when the filled stack has no shop offer.
        if(remaining.is(Items.BUCKET)&&remaining.getCount()==1){
            if(input.is(Items.LAVA_BUCKET))return new Choice(item,0,1,null,0,LAVA_RECIPE_CONTENT);
            if(input.is(Items.WATER_BUCKET))return new Choice(item,0,1,null,0,WATER_RECIPE_CONTENT);
            if(input.is(Items.MILK_BUCKET))return new Choice(item,0,1,null,0,ReviewedBucketPrices.MILK_CONTENT_CENTS);
        }
        return new Choice(item,1,1,remaining.getItem(),remaining.getCount(),-1);
    }

    // Only probe a fixed unambiguous layout in a scratch grid. Do not execute menu callbacks,
    // use a live inventory, or guess which of several custom ingredient combinations gets a return.
    private static List<ItemStack> fixedCraftingRemainder(CraftingRecipe recipe,List<List<ItemStack>> inputs,
                                                        ItemStack expected,MinecraftServer server){
        if(inputs.isEmpty()||inputs.size()>9||inputs.stream().anyMatch(a->a.size()>1))return List.of();
        int w=recipe instanceof ShapedRecipe shaped?shaped.getWidth():3;
        int h=recipe instanceof ShapedRecipe shaped?shaped.getHeight():3;
        if(w<1||h<1||w>3||h>3||inputs.size()>w*h)return List.of();
        try{
            var first=probeRemainder(recipe,inputs,expected,server,w,h);
            if(first.isEmpty())return first;
            var second=probeRemainder(recipe,inputs,expected,server,w,h);
            if(first.size()!=second.size())return List.of();
            for(int i=0;i<first.size();i++)if(!ItemStack.matches(first.get(i),second.get(i)))return List.of();
            return first;
        }catch(RuntimeException unreliable){
            return List.of(); // the full recipe price remains the conservative fallback
        }
    }

    private static List<ItemStack> probeRemainder(CraftingRecipe recipe,List<List<ItemStack>> inputs,
                                                   ItemStack expected,MinecraftServer server,int w,int h){
        var stacks=NonNullList.withSize(w*h,ItemStack.EMPTY);
        for(int i=0;i<inputs.size();i++)if(!inputs.get(i).isEmpty())stacks.set(i,inputs.get(i).get(0).copyWithCount(1));
        var before=stacks.stream().map(ItemStack::copy).toList();
        var positioned=CraftingInput.ofPositioned(w,h,stacks);
        var grid=positioned.input();
        if(!recipe.matches(grid,server.overworld())||!ItemStack.matches(recipe.assemble(grid,server.registryAccess()),expected))return List.of();
        var remaining=recipe.getRemainingItems(grid);
        if(remaining.size()!=grid.size())return List.of();
        for(int i=0;i<before.size();i++)if(!ItemStack.matches(stacks.get(i),before.get(i)))return List.of();
        var result=NonNullList.withSize(w*h,ItemStack.EMPTY);
        for(int y=0;y<grid.height();y++)for(int x=0;x<grid.width();x++)
            result.set((y+positioned.top())*w+x+positioned.left(), remaining.get(y*grid.width()+x).copy());
        return List.copyOf(result);
    }

    // Vanilla writes Damage:0 even on brand-new tools. A stack with any other tag remains a variant.
    private static boolean plainRecipeStack(ItemStack stack){
        if(stack.isEmpty())return false;
        return ItemStack.isSameItemSameComponents(stack,new ItemStack(stack.getItem()));
    }

    private static ReferenceData readReference(){
        try(var stream=RecipePrices.class.getResourceAsStream("/data/crypto_economy/shop_reference_prices.json")){
            if(stream==null)throw new IllegalStateException("Shop reference prices unavailable");
            try(var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)){
                return new Gson().fromJson(reader,ReferenceData.class);
            }
        }catch(java.io.IOException failure){throw new java.io.UncheckedIOException(failure);}
    }

    private static Map<String,BigInteger> readSeeds(){
        try(var stream=RecipePrices.class.getResourceAsStream("/data/crypto_economy/shop_seed_prices.json")){
            if(stream==null)throw new IllegalStateException("Shop seed prices unavailable");
            try(var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)){
                var type=new TypeToken<Map<String,BigInteger>>(){}.getType();
                Map<String,BigInteger> result=new Gson().fromJson(reader,type);
                return Map.copyOf(result);
            }
        }catch(java.io.IOException failure){throw new java.io.UncheckedIOException(failure);}
    }
}
