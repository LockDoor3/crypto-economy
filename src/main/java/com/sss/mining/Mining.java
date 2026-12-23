package com.sss.mining;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.*;
import net.minecraft.core.registries.Registries;
import java.util.*;

/** Mining module; the Crypto Economy mod container owns its Forge lifecycle. */
public final class Mining {
    public static final String ID=MiningIds.ID;
    static final String LEGACY_ID=MiningIds.LEGACY_ID;
    private static final Set<String> REMOVED_HOUSINGS=Set.of(
            "rtx_20_housing","rtx_30_housing","rtx_40_housing","rtx_50_housing","cmp_housing");
    static ResourceLocation id(String key){return new ResourceLocation(ID,key);}
    static Component tr(String key,Object... values){return Component.translatable("crypto_mining."+key,values);}
    static final DeferredRegister<Item> ITEMS=DeferredRegister.create(ForgeRegistries.ITEMS,ID);
    static final DeferredRegister<net.minecraft.world.level.block.Block> BLOCKS=DeferredRegister.create(ForgeRegistries.BLOCKS,ID);
    static final DeferredRegister<BlockEntityType<?>> TYPES=DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES,ID);
    static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(ForgeRegistries.MENU_TYPES,ID);
    static final DeferredRegister<net.minecraft.world.item.crafting.RecipeSerializer<?>> RECIPES=DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS,ID);
    static final RegistryObject<net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer<ModuleRecipe>> MODULE_RECIPE=
        RECIPES.register("gpu_module_170hx",()->new net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer<>(ModuleRecipe::new));
    static final DeferredRegister<SoundEvent> SOUNDS=DeferredRegister.create(ForgeRegistries.SOUND_EVENTS,ID);
    static final RegistryObject<Rack> RACK=BLOCKS.register("basic_mining_rig",Rack::new);
    static final RegistryObject<ServerRack> SERVER_RACK=BLOCKS.register("server_mining_rig",ServerRack::new);
    static final RegistryObject<Gpu> MODULE=ITEMS.register("gpu_module_170hx",()->new Gpu(5,3,true));
    static final RegistryObject<RigConfigCard> CONFIGURATION_CARD=ITEMS.register("configuration_card",RigConfigCard::new);
    static final RegistryObject<Rack> ASIC=BLOCKS.register("asic_rock",()->new Rack(true));
    static final RegistryObject<BlockEntityType<Rig>> TYPE=TYPES.register("basic_mining_rig",
        ()->BlockEntityType.Builder.of(Rig::new,RACK.get(),ASIC.get(),SERVER_RACK.get()).build(null));
    static final RegistryObject<BlockEntityType<ServerRackTop>> SERVER_TOP=TYPES.register("server_miner_item_port",
        ()->BlockEntityType.Builder.of(ServerRackTop::new,SERVER_RACK.get()).build(null));
    static final RegistryObject<MenuType<Panel>> MENU=MENUS.register("rig",()->IForgeMenuType.create((id,inv,b)->new Panel(id,inv,(Rig)inv.player.level().getBlockEntity(b.readBlockPos()))));
    static final RegistryObject<SoundEvent> HUM=SOUNDS.register("hum",()->SoundEvent.createVariableRangeEvent(id("hum")));
    private static final List<RegistryObject<UpgradeCard>> UPGRADE_CARDS=registerUpgradeCards();
    private static List<RegistryObject<UpgradeCard>> registerUpgradeCards(){
        var cards=new ArrayList<RegistryObject<UpgradeCard>>();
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
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(Mining::remapLegacyRegistries);
        ITEMS.register("basic_mining_rig",()->rackItem(RACK.get()));
        ITEMS.register("server_mining_rig",()->rackItem(SERVER_RACK.get()));
        ITEMS.register("asic_rock",()->rackItem(ASIC.get()));
        List.of(ITEMS,BLOCKS,TYPES,MENUS,SOUNDS,RECIPES).forEach(r->r.register(bus));
        Wire.init();
    }
    private static void remapLegacyRegistries(MissingMappingsEvent event) {
        for (var mapping : event.getMappings(Registries.ITEM, ID))
            if(!mapping.getKey().getPath().equals(MiningIds.canonicalGpuPath(mapping.getKey().getPath())))
                remap(ForgeRegistries.ITEMS,mapping);
        for (var mapping : event.getMappings(Registries.ITEM, LEGACY_ID)) {
            String path = mapping.getKey().getPath();
            if (REMOVED_HOUSINGS.contains(path)) mapping.ignore();
            else if (MiningIds.miningItemPath(path)) remap(ForgeRegistries.ITEMS, mapping);
        }
        for (var mapping : event.getMappings(Registries.BLOCK, LEGACY_ID))
            if (Set.of("basic_mining_rig", "server_mining_rig", "asic_rock").contains(mapping.getKey().getPath()))
                remap(ForgeRegistries.BLOCKS, mapping);
        for (var mapping : event.getMappings(Registries.BLOCK_ENTITY_TYPE, LEGACY_ID))
            if ("basic_mining_rig".equals(mapping.getKey().getPath())) remap(ForgeRegistries.BLOCK_ENTITY_TYPES, mapping);
        for (var mapping : event.getMappings(Registries.MENU, LEGACY_ID))
            if ("rig".equals(mapping.getKey().getPath())) remap(ForgeRegistries.MENU_TYPES, mapping);
        for (var mapping : event.getMappings(Registries.SOUND_EVENT, LEGACY_ID))
            if ("hum".equals(mapping.getKey().getPath())) remap(ForgeRegistries.SOUND_EVENTS, mapping);
        for (var mapping : event.getMappings(Registries.RECIPE_SERIALIZER, LEGACY_ID))
            if ("gpu_module_170hx".equals(mapping.getKey().getPath())) remap(ForgeRegistries.RECIPE_SERIALIZERS, mapping);
    }

    private static <T> void remap(IForgeRegistry<T> registry, MissingMappingsEvent.Mapping<T> mapping) {
        var key = id(MiningIds.canonicalGpuPath(mapping.getKey().getPath()));
        if (registry.containsKey(key)) mapping.remap(Objects.requireNonNull(registry.getValue(key)));
    }

    public static void appendCreativeItems(CreativeModeTab.Output output){
        ITEMS.getEntries().forEach(item->output.accept(item.get()));
    }
    public static java.util.List<com.sss.cryptoexchange.economy.MiningWallet.Outstanding> outstandingSupply(net.minecraft.server.MinecraftServer server){
        return Claims.get(server).outstandingSupply();
    }
    public static net.minecraft.nbt.CompoundTag payoutView(net.minecraft.server.level.ServerPlayer player){
        var report=Claims.get(player.server).view(player.getUUID(),player.server.overworld().getGameTime());
        report.put("SpotPrices",Exchange.prices(player.server));
        return report;
    }
    private static BlockItem rackItem(Rack rack){
        return new BlockItem(rack,new Item.Properties()){
            @Override public Component getName(ItemStack stack){return rack.getName();}
        };
    }
}
