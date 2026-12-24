package com.sss.mining;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.capabilities.*;
import java.util.*;

/** Mining module; the Crypto Economy mod container owns its Forge lifecycle. */
public final class Mining {
    public static final String ID=MiningIds.ID;
    static final String LEGACY_ID=MiningIds.LEGACY_ID;
    private static final Set<String> REMOVED_HOUSINGS=Set.of(
            "rtx_20_housing","rtx_30_housing","rtx_40_housing","rtx_50_housing","cmp_housing");
    static Identifier id(String key){return Identifier.fromNamespaceAndPath(ID,key);}
    static Component tr(String key,Object... values){return Component.translatable("crypto_mining."+key,values);}
    static final DeferredRegister<Item> ITEMS=DeferredRegister.create(Registries.ITEM,ID);
    static final DeferredRegister<net.minecraft.world.level.block.Block> BLOCKS=DeferredRegister.create(Registries.BLOCK,ID);
    static final DeferredRegister<BlockEntityType<?>> TYPES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,ID);
    static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,ID);
    static final DeferredRegister<net.minecraft.world.item.crafting.RecipeSerializer<?>> RECIPES=DeferredRegister.create(Registries.RECIPE_SERIALIZER,ID);
    // The recipe is stateless; every datapack decode creates a distinct object. Never use identity-checking StreamCodec.unit.
    static final DeferredHolder<net.minecraft.world.item.crafting.RecipeSerializer<?>,net.minecraft.world.item.crafting.RecipeSerializer<ModuleRecipe>> MODULE_RECIPE=
        RECIPES.register("gpu_module_170hx",()->new net.minecraft.world.item.crafting.RecipeSerializer<>(com.mojang.serialization.MapCodec.unit(ModuleRecipe::new),net.minecraft.network.codec.StreamCodec.of((buf,recipe)->{},buf->new ModuleRecipe())));
    static final DeferredRegister<SoundEvent> SOUNDS=DeferredRegister.create(Registries.SOUND_EVENT,ID);
    static final DeferredHolder<net.minecraft.world.level.block.Block,Rack> RACK=BLOCKS.register("basic_mining_rig",()->new Rack());
    static final DeferredHolder<net.minecraft.world.level.block.Block,ServerRack> SERVER_RACK=BLOCKS.register("server_mining_rig",()->new ServerRack());
    static final DeferredHolder<Item,Gpu> MODULE=ITEMS.register("gpu_module_170hx",()->new Gpu(5,3,true));
    static final DeferredHolder<Item,RigConfigCard> CONFIGURATION_CARD=ITEMS.register("configuration_card",()->new RigConfigCard());
    static final DeferredHolder<net.minecraft.world.level.block.Block,Rack> ASIC=BLOCKS.register("asic_rock",()->new Rack(true));
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Rig>> TYPE=TYPES.register("basic_mining_rig",
        ()->new BlockEntityType<>(Rig::new,RACK.get(),ASIC.get(),SERVER_RACK.get()));
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ServerRackTop>> SERVER_TOP=TYPES.register("server_miner_item_port",
        ()->new BlockEntityType<>(ServerRackTop::new,SERVER_RACK.get()));
    static final DeferredHolder<MenuType<?>,MenuType<Panel>> MENU=MENUS.register("rig",()->IMenuTypeExtension.create((id,inv,b)->new Panel(id,inv,(Rig)inv.player.level().getBlockEntity(b.readBlockPos()))));
    static final DeferredHolder<SoundEvent,SoundEvent> HUM=SOUNDS.register("hum",()->SoundEvent.createVariableRangeEvent(id("hum")));
    private static final List<DeferredHolder<Item,UpgradeCard>> UPGRADE_CARDS=registerUpgradeCards();
    private static List<DeferredHolder<Item,UpgradeCard>> registerUpgradeCards(){
        var cards=new ArrayList<DeferredHolder<Item,UpgradeCard>>();
        for(int slot=UpgradeCard.FIRST;slot<UpgradeCard.END;slot++){
            int index=slot;
            cards.add(ITEMS.register(UpgradeInventory.path(index),()->new UpgradeCard(index)));
        }
        return List.copyOf(cards);
    }
    static Item upgradeCard(int slot){return UPGRADE_CARDS.get(slot-UpgradeCard.FIRST).get();}
    private Mining(){}
    public static void contributeConfigs(){Rules.contribute();}
    public static void register(IEventBus bus){
        for(int i=0;i<Rules.GPUS.length;i++){
            int index=i;
            ITEMS.register(Rules.GPUS[i],()->new Gpu(index));
        }
        bus.addListener(Mining::registerCapabilities);
        registerLegacyAliases();
        ITEMS.register("basic_mining_rig",()->rackItem(RACK.get()));
        ITEMS.register("server_mining_rig",()->rackItem(SERVER_RACK.get()));
        ITEMS.register("asic_rock",()->rackItem(ASIC.get()));
        List.of(ITEMS,BLOCKS,TYPES,MENUS,SOUNDS,RECIPES).forEach(r->r.register(bus));
        Wire.init(bus);
    }
    private static void registerLegacyAliases(){
        for (String gpu:MiningIds.GPUS) for(String old:MiningIds.savedItemIds(ID+":"+gpu)) {
            var legacy=Identifier.parse(old);var canonical=id(gpu);
            if(!legacy.equals(canonical))ITEMS.addAlias(legacy,canonical);
        }
        for(String path:Set.of("basic_mining_rig","server_mining_rig","asic_rock","configuration_card","gpu_module_170hx","upgrade_speed","upgrade_energy","upgrade_muffling"))
            ITEMS.addAlias(Identifier.fromNamespaceAndPath(LEGACY_ID,path),id(path));
        for(String path:Set.of("basic_mining_rig","server_mining_rig","asic_rock"))
            BLOCKS.addAlias(Identifier.fromNamespaceAndPath(LEGACY_ID,path),id(path));
        TYPES.addAlias(Identifier.fromNamespaceAndPath(LEGACY_ID,"basic_mining_rig"),id("basic_mining_rig"));
        MENUS.addAlias(Identifier.fromNamespaceAndPath(LEGACY_ID,"rig"),id("rig"));
        SOUNDS.addAlias(Identifier.fromNamespaceAndPath(LEGACY_ID,"hum"),id("hum"));
        RECIPES.addAlias(Identifier.fromNamespaceAndPath(LEGACY_ID,"gpu_module_170hx"),id("gpu_module_170hx"));
    }
    private static void registerCapabilities(RegisterCapabilitiesEvent event){
        event.registerBlockEntity(Capabilities.Item.BLOCK,TYPE.get(),Rig::computePort);
        event.registerBlockEntity(Capabilities.Item.BLOCK,SERVER_TOP.get(),ServerRackTop::computePort);
        event.registerBlockEntity(Capabilities.Energy.BLOCK,TYPE.get(),Rig::energyPort);
    }

    public static void appendCreativeItems(CreativeModeTab.Output output){
        ITEMS.getEntries().forEach(item->output.accept(item.get()));
    }
    public static java.util.List<com.sss.cryptoexchange.economy.MiningWallet.Outstanding> outstandingSupply(net.minecraft.server.MinecraftServer server){
        return Claims.get(server).outstandingSupply();
    }
    public static net.minecraft.nbt.CompoundTag payoutView(net.minecraft.server.level.ServerPlayer player){
        var report=Claims.get(player.level().getServer()).view(player.getUUID(),player.level().getServer().overworld().getGameTime());
        report.put("SpotPrices",Exchange.prices(player.level().getServer()));
        return report;
    }
    private static BlockItem rackItem(Rack rack){
        return new BlockItem(rack,new Item.Properties().setId(net.minecraft.resources.ResourceKey.create(Registries.ITEM,BuiltInRegistries.BLOCK.getKey(rack)))){
            @Override public Component getName(ItemStack stack){return rack.getName();}
            @Override public void appendHoverText(ItemStack stack,TooltipContext context,net.minecraft.world.item.component.TooltipDisplay display,java.util.function.Consumer<Component> builder,TooltipFlag flags){
                super.appendHoverText(stack,context,display,builder,flags);
                var lines=new java.util.ArrayList<Component>();rack.appendHoverText(stack,context,lines,flags);lines.forEach(builder);
            }
        };
    }
}
