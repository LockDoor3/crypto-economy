package com.sss.cryptoeconomy;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.InputStreamReader;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Optional;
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
import net.minecraft.resources.Identifier;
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
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;

/** Own base prices and bundled reference fallbacks. Resolve other prices from the active recipe manager. */
final class RecipePrices {
    private static final int MAX_PASSES=64;
    private static final Map<RecipeManager,Map<Item,BigInteger>> CACHE=new WeakHashMap<>();
    private static final Map<String,BigInteger> SEEDS=readPriceMap("shop_seed_prices.json");
    private static final Map<String,BigInteger> APPROVED_26_3=readPriceMap("shop_26_3_prices.json");
    private static final ReferenceData REFERENCE=readReference();
    private static final Map<String,Fraction> LEGACY_RECIPE_COSTS=readLegacyRecipeCosts();
    // Commodity roots retain the established units; reverse compression must not revalue them.
    private static final Set<String> BASE_COMMODITIES=Set.of("diamond","emerald","iron_ingot","gold_ingot","copper_ingot",
            "netherite_ingot","netherite_scrap","coal","redstone","lapis_lazuli","quartz","wheat","slime_ball",
            "cobblestone","cobbled_deepslate","stone","amethyst_shard","nether_star");
    // Historical SHOP recipe valuations, independent of the current construction material prices.
    private static final long LAVA_RECIPE_CONTENT=ReviewedShopPrices.LAVA_CONTENT_CENTS, WATER_RECIPE_CONTENT=1;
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
        return CACHE.computeIfAbsent(server.getRecipeManager(),unused->solve(server));
    }

    /** Rebuild from the fully-applied server recipes and tags, then publish the complete snapshot. */
    static synchronized Map<Item,BigInteger> refresh(MinecraftServer server){
        var prices=solve(server);
        CACHE.put(server.getRecipeManager(),prices);
        ShopMaterialPrice.pricesChanged();
        return prices;
    }

    /** NeoForge's shared tags use c:, but some compatibility datapacks still publish forge:. */
    private static Set<Item> priceTagItems(Identifier id){
        var result=new HashSet<Item>();
        BuiltInRegistries.ITEM.get(TagKey.create(Registries.ITEM,id)).ifPresent(tag->tag.forEach(h->result.add(h.value())));
        if(id.getNamespace().equals("forge")||id.toString().equals("minecraft:music_discs")){
            var common=Identifier.fromNamespaceAndPath("c",id.getPath());
            BuiltInRegistries.ITEM.get(TagKey.create(Registries.ITEM,common)).ifPresent(tag->tag.forEach(h->result.add(h.value())));
        }
        return result;
    }

    private static Map<Item,BigInteger> solve(MinecraftServer server){
        Map<Item,Price> prices=new HashMap<>();
        SEEDS.forEach((key,value)->{
            if(!key.startsWith("#"))return;
            var id=Identifier.tryParse(key.substring(1));
            if(id==null)return;
            priceTagItems(id).forEach(item->
                    prices.merge(item,new Price(Fraction.whole(value),Set.of()),
                            (a,b)->a.value.compareTo(b.value)<=0?a:b));
        });
        SEEDS.forEach((key,value)->{
            if(key.startsWith("#"))return;
            var id=Identifier.tryParse(LegacyPriceBaseline.canonicalId(key));
            if(id!=null)BuiltInRegistries.ITEM.getOptional(id).ifPresent(item->
                    prices.put(item,new Price(Fraction.whole(value),Set.of())));
        });
        // Reference prices are fallbacks; they never override our existing item or tag prices.
        Map<Item,Price> importedTags=new HashMap<>();
        REFERENCE.seeds().forEach((key,value)->{
            if(!key.startsWith("#"))return;
            var id=Identifier.tryParse(key.substring(1));
            if(id==null)return;
            priceTagItems(id).forEach(item->{
                if(!"minecraft".equals(BuiltInRegistries.ITEM.getKey(item).getNamespace()))
                    importedTags.merge(item,new Price(Fraction.whole(value),Set.of()),
                            (a,b)->a.value.compareTo(b.value)<=0?a:b);
            });
        });
        REFERENCE.seeds().forEach((key,value)->{
            if(key.startsWith("#"))return;
            var id=Identifier.tryParse(LegacyPriceBaseline.canonicalId(key));
            if(id!=null)BuiltInRegistries.ITEM.getOptional(id).ifPresent(item->
                    prices.putIfAbsent(item,new Price(Fraction.whole(value),Set.of())));
        });
        importedTags.forEach(prices::putIfAbsent);
        // Keep unpriced ores out of the solver entirely, including the prices of dependent recipes.
        prices.keySet().removeIf(ShopPriceEligibility::unpricedItem);
        // Previous unpriced items cannot receive a tag fallback just because the vanilla tag set changed.
        // A genuine newly priced recipe can now value eligible craftable items; explicit exclusions stay in force.
        for(String id:LegacyPriceBaseline.unpriced())
            BuiltInRegistries.ITEM.getOptional(Identifier.tryParse(id)).ifPresent(prices::remove);
        // Reviewed 26.3-only commodity and crafted caps. The legacy catalogue cannot be changed here.
        APPROVED_26_3.forEach((key,value)->{
            if(LegacyPriceBaseline.prices().containsKey(key)||LegacyPriceBaseline.unpriced().contains(key))
                throw new IllegalStateException("26.3 price entry overlaps legacy catalogue: "+key);
            var id=Identifier.tryParse(key);
            if(id==null||!"minecraft".equals(id.getNamespace())||!ShopPriceLimits.valid(value))
                throw new IllegalStateException("Invalid 26.3 price entry: "+key);
            BuiltInRegistries.ITEM.getOptional(id).ifPresent(item->{
                if(item!=Items.AIR&&!ShopPriceEligibility.unpricedItem(item))
                    prices.put(item,new Price(Fraction.whole(value),Set.of()));
            });
        });
        var explicitSeeds=Set.copyOf(prices.keySet());
        // Old public values are the baseline. Noncraftable/base resources are fixed later; crafted outputs
        // are conservative caps, corrected by the current recipe graph instead of arbitrary new seeds.
        LegacyPriceBaseline.prices().forEach((id,cents)->
                BuiltInRegistries.ITEM.getOptional(Identifier.tryParse(id)).ifPresent(item->{
                    if(item!=Items.AIR&&!ShopPriceEligibility.unpricedItem(item))
                        prices.put(item,new Price(Fraction.whole(cents),Set.of()));
                }));
        ReviewedShopPrices.applyWoodDefaults(prices);
        ReviewedShopPrices.restoreReviewedMaterials(prices);
        var formulas=new ArrayList<Formula>();
        server.getRecipeManager().getRecipes().stream().sorted(Comparator.comparing(recipe->recipe.id().identifier().toString())).forEach(holder->{
            var recipe=holder.value();
            try{
                var colorings=ShulkerColorPriceRecipes.forRecipe(recipe);
                if(!colorings.isEmpty()){
                    for(var coloring:colorings){
                        if(!ShopPriceEligibility.unpricedItem(coloring.output())){
                            formulas.add(new Formula(coloring.output(),1,
                                    List.of(List.of(Choice.consumed(coloring.base())),List.of(Choice.consumed(coloring.dye()))),0));
                        }
                    }
                    return;
                }
                if(recipe.isSpecial())return;
                ItemStack out=staticResult(recipe);
                if(!plainRecipeStack(out)||ShopPriceEligibility.unpricedItem(out.getItem()))return;
                var choices=new ArrayList<List<Choice>>();
                boolean standard=recipe.getClass()==ShapedRecipe.class||recipe.getClass()==ShapelessRecipe.class;
                boolean unambiguous=true;
                var inputs=new ArrayList<List<ItemStack>>();
                for(var slot:priceIngredients(recipe)){
                    if(slot.isEmpty()){inputs.add(List.of());continue;}
                    var ingredient=slot.get();
                    var variants=ingredient.items().map(h->new ItemStack(h.value())).toList();
                    // A custom ingredient may require components not represented by its advertised holders.
                    var alternatives=variants.stream().filter(RecipePrices::plainRecipeStack).filter(ingredient::test).toList();
                    if(alternatives.isEmpty())return;
                    unambiguous&=variants.size()==1;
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
            var outId=Identifier.tryParse(LegacyPriceBaseline.canonicalId(rule.output()));
            if(outId==null||rule.count()<1||rule.count()>64)continue;
            var result=BuiltInRegistries.ITEM.getOptional(outId).orElse(Items.AIR);
            if(result==Items.AIR||ShopPriceEligibility.unpricedItem(result))continue;
            List<List<Choice>> choices=new ArrayList<>();
            boolean known=true;
            for(var input:rule.inputs().entrySet()){
                var id=Identifier.tryParse(LegacyPriceBaseline.canonicalId(input.getKey()));
                var item=id==null?Items.AIR:BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR);
                if(item==Items.AIR||input.getValue()<1||input.getValue()>64){known=false;break;}
                for(int n=0;n<input.getValue();n++)choices.add(List.of(Choice.consumed(item)));
            }
            if(known&&!choices.isEmpty())formulas.add(new Formula(result,rule.count(),List.copyOf(choices),0));
        }
        var outputs=new HashSet<Item>();
        for(var f:formulas)if(independentlyCraftable(f))outputs.add(f.result());
        var fixed=new HashSet<Item>();
        for(Item item:prices.keySet()){
            var id=BuiltInRegistries.ITEM.getKey(item);
            boolean vanillaOrOwn=id!=null&&(id.getNamespace().equals("minecraft")||id.getNamespace().equals(CryptoEconomy.ID));
            if(!outputs.contains(item)||primaryCommodity(item)||(!vanillaOrOwn&&explicitSeeds.contains(item)))fixed.add(item);
        }
        // Keep exact fractions when a verified reversible conversion cannot be given two compatible
        // positive whole-cent public unit prices. Remove ONLY the derived side's public offer.
        var nonPublic=indivisibleReversibleOffers(formulas,prices,fixed);
        resolveFormulas(formulas,prices,fixed,nonPublic,true);
        raiseChangedDerivedCosts(formulas,prices,fixed,nonPublic);
        // Approved weathering prices must remain equal even when a native recipe in
        // one stage is cheaper. Re-settle only existing and explicitly approved rows.
        nonPublic=new HashSet<>(nonPublic);
        settleReviewedCopper(formulas,prices,fixed,nonPublic);
        var bucket=prices.get(Items.BUCKET);
        if(bucket!=null)for(var filled:ReviewedShopPrices.filledBuckets()){
            var cents=ReviewedShopPrices.filledBucketCents(filled,bucket.value().cents(),1);
            if(cents!=null)prices.put(filled,new Price(Fraction.whole(cents),Set.of(Items.BUCKET)));
        }
        // Vanilla produces three plain rockets from one paper and one to three gunpowder.
        // It has no ordinary static result; recompute the flight-1 valuation from actual current inputs.
        var paper=prices.get(Items.PAPER); var powder=prices.get(Items.GUNPOWDER);
        if(paper!=null&&powder!=null)
            prices.put(Items.FIREWORK_ROCKET,new Price(publicCost(Items.PAPER,paper,nonPublic,true)
                    .add(publicCost(Items.GUNPOWDER,powder,nonPublic,true)).per(3),Set.of(Items.PAPER,Items.GUNPOWDER)));
        prices.keySet().removeAll(nonPublic);
        return cataloguePrices(prices);
    }

    static void settleReviewedCopper(List<Formula> formulas,Map<Item,Price> prices,Set<Item> fixed,Set<Item> nonPublic){
        var copper=ReviewedShopPrices.copperItems();
        if(!ReviewedShopPrices.normalizeCopper(prices,nonPublic))return;
        // Never introduce new offers for unrelated legacy-unpriced recipe outputs.
        var known=Set.copyOf(prices.keySet());
        var affected=new HashSet<>(copper);
        for(int pass=0;pass<MAX_PASSES;pass++){
            boolean changed=false;
            for(var formula:formulas){
                if(!known.contains(formula.result()))continue;
                if(formula.choices().stream().flatMap(List::stream).anyMatch(choice->
                        affected.contains(choice.item())||affected.contains(choice.returned())))
                    changed|=affected.add(formula.result());
            }
            if(!changed)break;
        }
        var scoped=formulas.stream().filter(f->known.contains(f.result())&&affected.contains(f.result())).toList();
        var anchors=new HashSet<>(fixed);anchors.removeAll(copper);
        for(int pass=0;pass<MAX_PASSES;pass++){
            resolveFormulas(scoped,prices,anchors,nonPublic,true);
            if(!ReviewedShopPrices.normalizeCopper(prices,nonPublic))return;
        }
        // A pathological datapack that never settles cannot publish unsafe staged prices.
        nonPublic.addAll(copper);
    }

    static boolean primaryCommodity(Item item){
        var id=BuiltInRegistries.ITEM.getKey(item);
        if(id==null||!id.getNamespace().equals("minecraft"))return false;
        String path=id.getPath();
        // Logs/stems are source wood units; crafted all-bark wood, planks and sticks are NOT anchors.
        return BASE_COMMODITIES.contains(path)||ReviewedShopPrices.woodRoot(item)||path.endsWith("_log")||path.endsWith("_stem");
    }

    private static boolean independentlyCraftable(Formula recipe){
        // A smithing-template duplication, for example, needs itself as an unavoidable input.
        return recipe.choices().stream().allMatch(slot->slot.stream().anyMatch(choice->
                choice.item()!=recipe.result()||!choice.dependsOnInput()));
    }

    record Conversion(Item input,Item output,int inputs,int outputs){}
    static List<Conversion> directConversions(List<Formula> formulas){
        var result=new ArrayList<Conversion>();
        for(var formula:formulas){
            if(formula.processingCents()!=0||formula.choices().isEmpty())continue;
            Item input=null;boolean valid=true;
            for(var slot:formula.choices()){
                if(slot.size()!=1){valid=false;break;}
                var choice=slot.getFirst();
                if(!choice.dependsOnInput()||choice.used()!=choice.total()||choice.returned()!=null||
                        (input!=null&&input!=choice.item())){valid=false;break;}
                input=choice.item();
            }
            if(valid&&input!=null&&input!=formula.result())result.add(new Conversion(input,formula.result(),formula.choices().size(),formula.count()));
        }
        return List.copyOf(result);
    }

    static Set<Item> indivisibleReversibleOffers(List<Formula> formulas,Map<Item,Price> prices,Set<Item> fixed){
        var conversions=directConversions(formulas);
        var blocked=new HashSet<Item>();
        for(var c:conversions){
            if(!primaryCommodity(c.input())||primaryCommodity(c.output()))continue;
            var source=prices.get(c.input());if(source==null)continue;
            boolean reversible=conversions.stream().anyMatch(r->r.input()==c.output()&&r.output()==c.input()
                    &&(long)c.inputs()*r.inputs()==(long)c.outputs()*r.outputs());
            if(!reversible)continue;
            var exact=source.value().scale(c.inputs(),c.outputs());
            if(!exact.den().equals(BigInteger.ONE)){
                blocked.add(c.output());fixed.remove(c.output());
                // Published floors are not the real cost of these now-unoffered inputs.
                prices.put(c.output(),new Price(exact,Set.of(c.input())));
            }
        }
        return Set.copyOf(blocked);
    }

    private static void raiseChangedDerivedCosts(List<Formula> formulas,Map<Item,Price> prices,Set<Item> fixed,Set<Item> nonPublic){
        var already=new HashSet<Item>();
        for(int pass=0;pass<MAX_PASSES;pass++){
            var cheapest=new HashMap<Item,Price>();
            // All price estimates here refer to settled current native inputs; the candidate is only
            // eligible to rise when its old value matched the historical direct recipe cost.
            for(var f:formulas){
                if(fixed.contains(f.result())||already.contains(f.result())||nonPublic.contains(f.result()))continue;
                var candidate=evaluate(f,prices,prices,nonPublic,true);
                if(candidate!=null)cheapest.merge(f.result(),candidate,(a,b)->a.value().compareTo(b.value())<=0?a:b);
            }
            var raised=new HashSet<Item>();
            for(var entry:cheapest.entrySet()){
                Item item=entry.getKey();var id=BuiltInRegistries.ITEM.getKey(item);if(id==null)continue;
                var previous=LegacyPriceBaseline.prices().get(id.toString());
                var reference=LEGACY_RECIPE_COSTS.get(id.toString());var current=prices.get(item);
                if(previous==null||reference==null||current==null||!previous.equals(reference.cents())||
                        !previous.equals(current.value().cents()))continue;
                if(entry.getValue().value().cents().compareTo(previous)>0){
                    raised.add(item);
                }
            }
            if(raised.isEmpty())return;
            already.addAll(raised);
            // Remove stale parent-derived values, then rederive the dependency chain using native formulas.
            prices.entrySet().removeIf(e->!fixed.contains(e.getKey())&&(raised.contains(e.getKey())||
                    e.getValue().parents().stream().anyMatch(raised::contains)));
            resolveFormulas(formulas,prices,fixed,nonPublic,true);
        }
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
        // Pure arithmetic tests retain the original exact-fraction solver semantics.
        resolveFormulas(formulas,prices,Set.copyOf(prices.keySet()),Set.of(),false);
    }

    private static void resolveFormulas(List<Formula> formulas,Map<Item,Price> prices,Set<Item> fixed,Set<Item> nonPublic,boolean publicCosts){
        if(!relax(formulas,prices,fixed,Map.of(),nonPublic,publicCosts))return;
        // Deducting moving output prices is not monotone. Freeze only stable return credits.
        var dependants=new HashMap<Item,Set<Item>>();
        var variable=new HashSet<Item>();
        var next=new ArrayDeque<Item>();
        for(var formula:formulas){
            if(fixed.contains(formula.result()))continue;
            for(var slot:formula.choices())for(var choice:slot){
                if(choice.returned()!=null&&variable.add(formula.result()))next.add(formula.result());
                if(choice.dependsOnInput())dependants.computeIfAbsent(choice.item(),unused->new HashSet<>()).add(formula.result());
            }
        }
        if(next.isEmpty())return;
        while(!next.isEmpty())for(var output:dependants.getOrDefault(next.remove(),Set.of()))
            if(variable.add(output))next.add(output);
        var stable=new HashMap<>(prices);stable.keySet().removeAll(variable);
        relax(formulas,prices,fixed,Map.copyOf(stable),nonPublic,publicCosts);
    }

    /** Priced ingredients can be bought at their actual published floor, not their hidden fraction. */
    static Fraction publicCost(Item item,Price price,Set<Item> nonPublic,boolean publicCosts){
        if(publicCosts&&!nonPublic.contains(item)&&ShopPriceLimits.valid(price.value().cents()))
            return Fraction.whole(price.value().cents());
        return price.value();
    }

    private static Price evaluate(Formula recipe,Map<Item,Price> prices,Map<Item,Price> stable,Set<Item> nonPublic,boolean publicCosts){
        Fraction total=ZERO;
        Set<Item> recipeParents=new HashSet<>();
        for(var alternatives:recipe.choices){
            Fraction best=null;Choice used=null;Price bestInput=null,bestReturned=null;
            for(var choice:alternatives){
                Price input=null,returned=null;Fraction cost=ZERO;
                if(choice.fixedContentCents()>=0)cost=Fraction.whole(BigInteger.valueOf(choice.fixedContentCents()));
                else if(choice.dependsOnInput()){
                    input=prices.get(choice.item());
                    if(!usablePrice(choice.item(),input,recipe.result))continue;
                    var basis=publicCost(choice.item(),input,nonPublic,publicCosts);
                    cost=choice.used()==choice.total()?basis:basis.scale(choice.used(),choice.total());
                    if(choice.returned()!=null&&stable.containsKey(choice.item())){
                        var credit=stable.get(choice.returned());
                        if(usablePrice(choice.returned(),credit,recipe.result)){
                            var net=cost.subtract(publicCost(choice.returned(),credit,nonPublic,publicCosts).scale(choice.returnedCount(),1));
                            if(net.num().signum()>0){cost=net;returned=credit;}
                        }
                    }
                }
                if(best==null||cost.compareTo(best)<0){best=cost;used=choice;bestInput=input;bestReturned=returned;}
            }
            if(best==null)return null;
            total=total.add(best);
            if(bestInput!=null){recipeParents.add(used.item());recipeParents.addAll(bestInput.parents());}
            if(bestReturned!=null){recipeParents.add(used.returned());recipeParents.addAll(bestReturned.parents());}
        }
        var value=outputPrice(total,recipe.count,recipe.processingCents);
        if(value.num.signum()<=0||value.den.bitLength()>256||value.num.bitLength()>256)return null;
        return new Price(value,Set.copyOf(recipeParents));
    }

    private static boolean relax(List<Formula> formulas,Map<Item,Price> prices,Set<Item> fixed,Map<Item,Price> stable,Set<Item> nonPublic,boolean publicCosts){
        for(int pass=0;pass<MAX_PASSES;pass++){
            boolean changed=false;
            for(var recipe:formulas){
                if(fixed.contains(recipe.result))continue;
                Price candidate=evaluate(recipe,prices,stable,nonPublic,publicCosts);
                if(candidate==null)continue;
                Price current=prices.get(recipe.result);
                if(current==null||candidate.value.compareTo(current.value)<0){prices.put(recipe.result,candidate);changed=true;}
            }
            if(!changed)return true;
        }
        return false;
    }

    private static boolean usablePrice(Item item,Price price,Item result){
        return price!=null&&price.value().num().signum()>0&&item!=result&&!price.parents().contains(result);
    }

    /** Only static advertised outputs; dynamic/variant displays never create offers. */
    static ItemStack staticResult(Recipe<?> recipe){
        var displays=recipe.display();
        if(displays.size()!=1)return ItemStack.EMPTY;
        return switch(displays.getFirst().result()){
            case SlotDisplay.ItemStackSlotDisplay stack -> stack.stack().create();
            case SlotDisplay.ItemSlotDisplay item -> new ItemStack(item.item().value());
            default -> ItemStack.EMPTY;
        };
    }

    static List<Optional<Ingredient>> priceIngredients(Recipe<?> recipe){
        // Native placement information retains shaped empty slots and the actual smithing inputs.
        // No guessed positions, and dynamic recipes with no placeable recipe are left unpriced.
        var info=recipe.placementInfo();
        if(info.isImpossibleToPlace())return List.of();
        return info.slotsToIngredientIndex().intStream().mapToObj(index->index<0
                ? Optional.<Ingredient>empty() : Optional.of(info.ingredients().get(index))).toList();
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
            var template=probe.getCraftingRemainder();
            var returned=template==null?ItemStack.EMPTY:template.create();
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
            if(input.is(Items.MILK_BUCKET))return new Choice(item,0,1,null,0,ReviewedShopPrices.MILK_CONTENT_CENTS);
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
        if(!recipe.matches(grid,server.overworld())||!ItemStack.matches(recipe.assemble(grid),expected))return List.of();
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

    private record HistoricalRecipeCosts(Map<String,String> costs){}
    private static Map<String,Fraction> readLegacyRecipeCosts(){
        try(var stream=RecipePrices.class.getResourceAsStream("/data/crypto_economy/shop_legacy_1211_recipe_costs.json")){
            if(stream==null)throw new IllegalStateException("Legacy recipe cost comparison unavailable");
            try(var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)){
                var data=new Gson().fromJson(reader,HistoricalRecipeCosts.class);
                var result=new HashMap<String,Fraction>();
                data.costs().forEach((id,cost)->{
                    String[] pieces=cost.split("/",-1);
                    result.put(id,new Fraction(new BigInteger(pieces[0]),pieces.length==2?new BigInteger(pieces[1]):BigInteger.ONE));
                });return Map.copyOf(result);
            }
        }catch(java.io.IOException failure){throw new java.io.UncheckedIOException(failure);}
    }

    private static ReferenceData readReference(){
        try(var stream=RecipePrices.class.getResourceAsStream("/data/crypto_economy/shop_reference_prices.json")){
            if(stream==null)throw new IllegalStateException("Shop reference prices unavailable");
            try(var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)){
                return new Gson().fromJson(reader,ReferenceData.class);
            }
        }catch(java.io.IOException failure){throw new java.io.UncheckedIOException(failure);}
    }

    static Map<String,BigInteger> approved263Prices(){return APPROVED_26_3;}

    private static Map<String,BigInteger> readPriceMap(String file){
        try(var stream=RecipePrices.class.getResourceAsStream("/data/crypto_economy/"+file)){
            if(stream==null)throw new IllegalStateException("Shop price data unavailable: "+file);
            try(var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)){
                var type=new TypeToken<Map<String,BigInteger>>(){}.getType();
                Map<String,BigInteger> result=new Gson().fromJson(reader,type);
                return Map.copyOf(result);
            }
        }catch(java.io.IOException failure){throw new java.io.UncheckedIOException(failure);}
    }
}
