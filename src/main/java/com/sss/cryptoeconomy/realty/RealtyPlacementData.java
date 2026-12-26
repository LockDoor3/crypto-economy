package com.sss.cryptoeconomy.realty;
import java.util.*;
import java.util.function.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
final class RealtyPlacementData {
    enum MaterialPart { STANDALONE, POT, PLANT, UNKNOWN }
    record MaterialRowKey(net.minecraft.resources.ResourceLocation block,MaterialPart part) {}

    record MaterialRow(net.minecraft.resources.ResourceLocation id,Component name,
                       net.minecraft.world.item.ItemStack icon,int total,int missing,int available,
                       Long cents,boolean hidden,boolean studyRequired,
                       List<net.minecraft.world.item.Item> unstudied,boolean fromInventory,
                       MaterialPart part,Component pairName,Long unitCents,int placementCount,int missingPlacements) {
        MaterialRow {
            unstudied=List.copyOf(unstudied);
        }
        MaterialRow(net.minecraft.resources.ResourceLocation id,Component name,net.minecraft.world.item.ItemStack icon,
                    int total,int missing,int available,Long cents,boolean hidden) {
            this(id,name,icon,total,missing,available,cents,hidden,false,List.of(),false,MaterialPart.STANDALONE,null,null,total,missing);
        }
        MaterialRowKey key(){return new MaterialRowKey(id,part);}
        MaterialRow withHidden(boolean value){return part==MaterialPart.UNKNOWN||hidden==value?this:new MaterialRow(id,name,icon,total,missing,available,
                cents,value,studyRequired,unstudied,fromInventory,part,pairName,unitCents,placementCount,missingPlacements);}
        boolean includesLabor(){return part!=MaterialPart.PLANT&&part!=MaterialPart.UNKNOWN;}
        MaterialRow withoutInventoryStock(){
            if(!fromInventory)return this;
            return new MaterialRow(id,name,icon,total,missing,available,cents,hidden,studyRequired,unstudied,
                    false,part,pairName,unitCents,placementCount,missingPlacements);
        }
        MaterialRow withAvailable(int value){
            if(value==available)return this;
            return new MaterialRow(id,name,icon,total,missing,value,cents,hidden,studyRequired,unstudied,
                    fromInventory,part,pairName,unitCents,placementCount,missingPlacements);
        }
        boolean inventoryReady(){
            return fromInventory&&cents==null&&available>=inventoryRequired(total,missing);
        }
        static int inventoryRequired(int total,int missing){return missing<0?total:missing;}
    }

    static MaterialRow materialRow(ServerPlayer player,net.minecraft.resources.ResourceLocation id,
            net.minecraft.world.level.block.state.BlockState state,int total,int missing,int placements,int missingPlacements,Long cents,boolean hidden,
            java.util.Map<net.minecraft.world.item.Item,Integer> studyCache) {
        var item=materialItem(state);
        var stockItem=cents==null?RealtyInventoryMaterials.item(state):null;
        boolean fromInventory=stockItem!=null;
        int available=fromInventory?RealtyInventoryMaterials.available(player.getInventory(),stockItem):availableMaterial(player,state,item);
        var material=RealtyBlockMaterial.of(state);
        boolean studyRequired=false;
        var unstudied=new ArrayList<net.minecraft.world.item.Item>(2);
        if(cents!=null&&material!=null&&!material.bucketContents()){
            for(var component:new net.minecraft.world.item.Item[]{material.first(),material.second()}){
                if(component==null) continue;
                int status=material.ignition()
                        ?(com.sss.cryptoeconomy.ShopResearch.knowsMaterial(player,component)?1:2)
                        :studyStatus(player,component,studyCache);
                studyRequired|=status!=0;
                if(status==2)unstudied.add(component);
            }
        }
        var groupBlock=BuiltInRegistries.BLOCK.getOptional(id).orElse(state.getBlock());
        return new MaterialRow(id,groupBlock.getName(),new net.minecraft.world.item.ItemStack(item),
                total,missing,available,cents,hidden,studyRequired,unstudied,fromInventory,MaterialPart.STANDALONE,null,null,placements,missingPlacements);
    }

    static int studyStatus(ServerPlayer player,net.minecraft.world.item.Item component,
            java.util.Map<net.minecraft.world.item.Item,Integer> studyCache){
        return studyCache.computeIfAbsent(component,key->{
            if(com.sss.cryptoeconomy.ShopMaterialPrice.realtyCents(player.server,key,1)==null)return 0;
            return com.sss.cryptoeconomy.ShopResearch.missingMaterials(player,java.util.Set.of(key)).count()==0?1:2;
        });
    }

    /** The item rows are informational. Both retain the original block identifier used by placement's filter. */
    static List<MaterialRow> pottedMaterialRows(net.minecraft.resources.ResourceLocation id,
            net.minecraft.world.level.block.state.BlockState state,int total,int missing,boolean hidden,
            java.util.function.BiFunction<net.minecraft.world.item.Item,Integer,java.math.BigInteger> prices,
            java.util.function.ToIntFunction<net.minecraft.world.item.Item> available,
            java.util.function.ToIntFunction<net.minecraft.world.item.Item> study){
        var material=RealtyBlockMaterial.of(state);
        if(material==null||material.second()==null)return List.of();
        return List.of(pottedMaterialRow(id,material.first(),MaterialPart.POT,material.second().getDescription(),total,missing,hidden,prices,available,study),
                pottedMaterialRow(id,material.second(),MaterialPart.PLANT,material.first().getDescription(),total,missing,hidden,prices,available,study));
    }

    static MaterialRow pottedMaterialRow(net.minecraft.resources.ResourceLocation id,
            net.minecraft.world.item.Item item,MaterialPart part,Component pairName,int total,int missing,boolean hidden,
            java.util.function.BiFunction<net.minecraft.world.item.Item,Integer,java.math.BigInteger> prices,
            java.util.function.ToIntFunction<net.minecraft.world.item.Item> available,
            java.util.function.ToIntFunction<net.minecraft.world.item.Item> study){
        Long cents=exactIngredientCents(prices.apply(item,total));
        Long unitCents=total==1?cents:exactIngredientCents(prices.apply(item,1));
        int status=cents==null?0:study.applyAsInt(item);
        return new MaterialRow(id,item.getDescription(),new net.minecraft.world.item.ItemStack(item),total,missing,
                available.applyAsInt(item),cents,hidden,status!=0,status==2?List.of(item):List.of(),false,part,pairName,unitCents,total,missing);
    }

    static Long exactIngredientCents(java.math.BigInteger amount){
        try{return amount==null?null:amount.longValueExact();}catch(ArithmeticException ignored){return null;}
    }

    static boolean appendPottedRows(List<MaterialRow> rows,ServerPlayer player,
            net.minecraft.resources.ResourceLocation id,net.minecraft.world.level.block.state.BlockState state,
            int total,int missing,boolean hidden,java.util.Map<net.minecraft.world.item.Item,Integer> studyCache){
        var server=player.serverLevel().getServer();
        var parts=pottedMaterialRows(id,state,total,missing,hidden,
                (item,count)->com.sss.cryptoeconomy.ShopMaterialPrice.realtyCents(server,item,count),
                player.getInventory()::countItem,item->studyStatus(player,item,studyCache));
        if(parts.isEmpty())return false;
        rows.addAll(parts);
        return true;
    }

    static net.minecraft.world.item.Item materialItem(net.minecraft.world.level.block.state.BlockState state){
        if(state.is(net.minecraft.world.level.block.Blocks.WATER))return net.minecraft.world.item.Items.WATER_BUCKET;
        if(state.is(net.minecraft.world.level.block.Blocks.LAVA))return net.minecraft.world.item.Items.LAVA_BUCKET;
        var material=RealtyBlockMaterial.of(state);
        return material==null||material.first()==null?net.minecraft.world.item.Items.AIR:material.first();
    }

    static int availableMaterial(ServerPlayer player, net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.item.Item item){
        if(item==net.minecraft.world.item.Items.AIR)return 0;
        int available=player.getInventory().countItem(item);
        var material=RealtyBlockMaterial.of(state);
        return material==null||material.second()==null?available:
                Math.min(available,player.getInventory().countItem(material.second()));
    }

    static net.minecraft.resources.ResourceLocation materialId(LitematicReader.Cell cell){
        return RealtyMaterialIdentity.groupId(cell.state());
    }

    static List<MaterialRow> restrictStockRows(List<MaterialRow> rows,java.util.Set<String> allowed){
        // Stock permission stays bound to concrete block IDs; map them only for display.
        var groups=new HashSet<net.minecraft.resources.ResourceLocation>();
        for(String id:allowed){var key=net.minecraft.resources.ResourceLocation.tryParse(id);if(key!=null)
            BuiltInRegistries.BLOCK.getOptional(key).ifPresent(block->groups.add(RealtyMaterialIdentity.groupId(block.defaultBlockState())));}
        return rows.stream().map(row->row.fromInventory()&&!row.hidden()&&!groups.contains(row.id())
                ?row.withoutInventoryStock():row).toList();
    }

    static List<MaterialRow> calculateMaterials(ServerPlayer player,RealtyBuild.Offer offer,List<LitematicReader.Cell> all,
            java.util.Set<net.minecraft.resources.ResourceLocation> hidden){
        java.util.Map<net.minecraft.resources.ResourceLocation,List<LitematicReader.Cell>> groups=new java.util.TreeMap<>(
                java.util.Comparator.comparing(net.minecraft.resources.ResourceLocation::toString));
        var level=player.serverLevel();
        var chunks=new RealtyChunkReadiness.SurveyChunks<>(pos->RealtyChunkReadiness.loadedChunk(level,pos));
        var studyCache=new java.util.HashMap<net.minecraft.world.item.Item,Integer>();
        var stockIdsByMaterial=new java.util.HashMap<RealtyBlockMaterial,java.util.Set<String>>();
        // Group positions and derive stock candidates together; registry/material mapping is invariant per state.
        record Kind(net.minecraft.resources.ResourceLocation id,RealtyBlockMaterial material,boolean flowing){}
        var kinds=new java.util.IdentityHashMap<net.minecraft.world.level.block.state.BlockState,Kind>();
        for(var cell:all){
            var state=cell.state();
            var kind=kinds.computeIfAbsent(state,ignored->{
                var id=materialId(cell);
                var material=RealtyBlockMaterial.of(state);
                if(material!=null&&!hidden.contains(id))
                    stockIdsByMaterial.computeIfAbsent(material,key->new java.util.HashSet<>()).add(RealtyMaterialIdentity.blockId(state).toString());
                return new Kind(id,material,RealtyQuote.flowingLooseFluid(state));
            });
            if(!kind.flowing())groups.computeIfAbsent(kind.id(),ignored->new ArrayList<>()).add(cell);
        }
        var rows=new ArrayList<MaterialRow>(groups.size());
        for(var entry:groups.entrySet()){
            var cells=entry.getValue();
            var state=cells.get(0).state();
            int units=0,missing=0,missingUnits=0;
            boolean unknown=false,inventorySafe=true;
            var material=RealtyBlockMaterial.of(state);
            for(var cell:cells){
                inventorySafe&=material!=null&&RealtyInventoryMaterials.item(cell.state())==material.first();
                int cellUnits=RealtyBlockMaterial.units(cell.state());
                units=Math.addExact(units,cellUnits);
                var pos=cell.pos();
                var chunk=offer.range.contains(pos)&&level.isInWorldBounds(pos)&&level.getWorldBorder().isWithinBounds(pos)
                        ?chunks.read(pos):null;
                if(chunk==null){unknown=true;continue;}
                var existing=chunk.getBlockState(pos);
                if(!RealtyBuild.placementMatches(cell.state(),existing)
                        && !(RealtyBuild.waterSatisfiedByPlant(cell.state(),existing,false)&&chunk.getBlockEntity(pos)==null)){
                    missing++;missingUnits=Math.addExact(missingUnits,cellUnits);
                }
            }
            if(unknown){missing=-1;missingUnits=-1;}
            if(appendPottedRows(rows,player,entry.getKey(),state,cells.size(),missing,hidden.contains(entry.getKey()),studyCache))continue;
            var cost=RealtyQuote.calculate(player,cells,0); // column is the materials price, not work
            var row=materialRow(player,entry.getKey(),state,units,missingUnits,cells.size(),missing,
                    cost.unavailable().isEmpty()?cost.materials():null,hidden.contains(entry.getKey()),studyCache);
            if(!inventorySafe||material==null||!RealtyInventoryMaterials.accepts(
                    stockIdsByMaterial.getOrDefault(material,java.util.Set.of()),material.first()))
                row=row.withoutInventoryStock();
            rows.add(row);
        }
        rows.sort(java.util.Comparator.comparingInt(MaterialRow::total).reversed().thenComparing(row->row.id().toString()));
        return List.copyOf(rows);
    }

static List<MaterialRow> palette(ServerPlayer player,LitematicReader.Blueprint blueprint,Set<net.minecraft.resources.ResourceLocation> hidden,RealtyQuote.Quote currentStockQuote){
    var server=player.server;
            var counts=RealtyPaletteRows.summarize(blueprint);
            var rows=new ArrayList<MaterialRow>(counts.size());
            var studyCache=new java.util.HashMap<net.minecraft.world.item.Item,Integer>();
            var stockIdsByMaterial=new java.util.HashMap<RealtyBlockMaterial,java.util.Set<String>>();
            counts.forEach((id,group)->{
                var material=RealtyBlockMaterial.of(group.state);
                if(material!=null&&!hidden.contains(id))
                    stockIdsByMaterial.computeIfAbsent(material,key->new java.util.HashSet<>()).addAll(group.concreteBlockIds);
            });
            counts.forEach((id,group)->{
                if(appendPottedRows(rows,player,id,group.state,group.count,-1,hidden.contains(id),studyCache))return;
                var cost=group.price((i,n)->com.sss.cryptoeconomy.ShopMaterialPrice.realtyCents(server,i,n));
                var row=materialRow(player,id,group.state,group.units,-1,group.count,-1,cost,hidden.contains(id),studyCache);
                var material=RealtyBlockMaterial.of(group.state);
                if(!group.inventorySafe||material==null||!RealtyInventoryMaterials.accepts(
                        stockIdsByMaterial.getOrDefault(material,java.util.Set.of()),material.first()))
                    row=row.withoutInventoryStock();
                rows.add(row);
            });
            rows.sort(java.util.Comparator.comparingInt(MaterialRow::total).reversed().thenComparing(row->row.id().toString()));
            return withUnknownRows(currentStockQuote==null?List.copyOf(rows):restrictStockRows(rows,currentStockQuote.stockBlocks()),blueprint);
    }
    static List<MaterialRow> withUnknownRows(List<MaterialRow> rows,LitematicReader.Blueprint blueprint){
        if(blueprint.protectedCells().isEmpty())return rows;
        var out=new ArrayList<>(rows);
        blueprint.visitUnknownCounts((id,count)->out.add(new MaterialRow(id,Component.literal(id.toString()),net.minecraft.world.item.ItemStack.EMPTY,count,0,0,null,true,false,List.of(),false,MaterialPart.UNKNOWN,null,null,0,0)));
        return List.copyOf(out);
    }
    static void answer(ServerPlayer p,RealtyMultiplayer.State s,RealtyMultiplayer.Placement pose,RealtyQuote.Quote q,RealtyBuild.Preflight v,Consumer<Consumer<FriendlyByteBuf>> send){
        var bp=s.source;var hidden=pose.hidden();List<MaterialRow> rows;
        if(bp.cells().size()+(pose.full()?(long)bp.airPositions().size():0)>25000)
            rows=palette(p,bp,hidden,q);
        else {
            var all=RealtyPose.transform(bp,pose.origin(),pose.turns(),pose.mirror());
            var raw=calculateMaterials(p,s.offer,all,hidden);rows=withUnknownRows(q.blocks()>0?restrictStockRows(raw,q.stockBlocks()):raw,bp);
        }
        send.accept(b->{
            Long labor=q.blocks()>0?q.labor():null;Long fee=q.orderFee()>0?q.orderFee():null;
            Long price=q.blocks()>0&&q.unavailable().isEmpty()&&!v.blocked()?q.materials():null;
            if(v.blocker()!=null&&"nothing_to_do".equals(v.blocker().reason())){price=0L;labor=0L;}
            nullable(b,labor);nullable(b,fee);nullable(b,price);s.page=UUID.randomUUID();s.rows=rows;b.writeUUID(s.page);b.writeVarInt(rows.size());page(b,rows,0);
        });
    }
    static void page(FriendlyByteBuf b,List<MaterialRow> rows,int from){int n=Math.min(64,rows.size()-from);b.writeVarInt(n);for(int i=from;i<from+n;i++)write(b,rows.get(i));}
    static void nullable(FriendlyByteBuf b,Long v){b.writeBoolean(v!=null);if(v!=null)b.writeLong(v);}
    static Long nullable(FriendlyByteBuf b){return b.readBoolean()?b.readLong():null;}
    static void write(FriendlyByteBuf b,MaterialRow r){
        b.writeResourceLocation(r.id());net.minecraft.network.chat.ComponentSerialization.TRUSTED_CONTEXT_FREE_STREAM_CODEC.encode(b,r.name());b.writeVarInt(BuiltInRegistries.ITEM.getId(r.icon().getItem()));
        b.writeInt(r.total());b.writeInt(r.missing());b.writeInt(r.available());nullable(b,r.cents());b.writeBoolean(r.hidden());
        b.writeBoolean(r.studyRequired());b.writeVarInt(r.unstudied().size());for(var i:r.unstudied())b.writeVarInt(BuiltInRegistries.ITEM.getId(i));
        b.writeBoolean(r.fromInventory());b.writeEnum(r.part());b.writeBoolean(r.pairName()!=null);if(r.pairName()!=null)net.minecraft.network.chat.ComponentSerialization.TRUSTED_CONTEXT_FREE_STREAM_CODEC.encode(b,r.pairName());
        nullable(b,r.unitCents());b.writeInt(r.placementCount());b.writeInt(r.missingPlacements());
    }
    static MaterialRow read(FriendlyByteBuf b){var id=b.readResourceLocation();var name=net.minecraft.network.chat.ComponentSerialization.TRUSTED_CONTEXT_FREE_STREAM_CODEC.decode(b);
        var icon=new net.minecraft.world.item.ItemStack(BuiltInRegistries.ITEM.byId(b.readVarInt()));int total=b.readInt(),missing=b.readInt(),available=b.readInt();
        var cents=nullable(b);boolean hidden=b.readBoolean(),study=b.readBoolean();int n=RealtyMultiplayer.between(b.readVarInt(),0,16);
        var items=new ArrayList<net.minecraft.world.item.Item>();for(int i=0;i<n;i++)items.add(BuiltInRegistries.ITEM.byId(b.readVarInt()));
        boolean stock=b.readBoolean();var part=b.readEnum(MaterialPart.class);var pair=b.readBoolean()?net.minecraft.network.chat.ComponentSerialization.TRUSTED_CONTEXT_FREE_STREAM_CODEC.decode(b):null;
        return new MaterialRow(id,name,icon,total,missing,available,cents,hidden,study,items,stock,part,pair,nullable(b),b.readInt(),b.readInt());
    }
}
