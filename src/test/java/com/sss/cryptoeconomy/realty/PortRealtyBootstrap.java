package com.sss.cryptoeconomy.realty;

/** Test-only empty loader for native registry tests outside a running server. A real loader is never altered. */
public final class PortRealtyBootstrap {
    private PortRealtyBootstrap() {}
    public static void prepare(){
        if(net.neoforged.fml.loading.FMLLoader.getCurrentOrNull()!=null)return;
        try{
            var type=net.neoforged.fml.loading.FMLLoader.class;
            var constructor=type.getDeclaredConstructor(ClassLoader.class,String[].class,net.neoforged.api.distmarker.Dist.class,boolean.class,java.nio.file.Path.class);
            constructor.setAccessible(true);
            var loader=constructor.newInstance(PortRealtyBootstrap.class.getClassLoader(),new String[0],net.neoforged.api.distmarker.Dist.DEDICATED_SERVER,false,java.nio.file.Path.of("build","port-realty-check"));
            var modList=type.getDeclaredField("loadingModList");modList.setAccessible(true);
            modList.set(loader,net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.Map.of()));
        }catch(ReflectiveOperationException e){throw new IllegalStateException("Cannot prepare isolated native test loader",e);}
    }
    /** Initialize only the real default component entries of explicitly used items in an isolated test registry.
     * VanillaRegistries.createWorldLookup supplies placeholder named sets for unrelated vanilla entries;
     * those are not actual datapack holders and must not be used to initialize every item. */
    public static void bindTestItems(net.minecraft.core.HolderLookup.Provider context,net.minecraft.world.item.Item... items){
        try{
            var initializers=net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_INITIALIZERS;
            var field=initializers.getClass().getDeclaredField("initializers");field.setAccessible(true);
            var entries=(java.util.List<?>)field.get(initializers);
            var wanted=new java.util.HashMap<net.minecraft.resources.ResourceKey<?>,net.minecraft.core.component.DataComponentMap.Builder>();
            for(var item:items)wanted.put(item.builtInRegistryHolder().key(),net.minecraft.core.component.DataComponentMap.builder());
            var touched=new java.util.HashSet<net.minecraft.resources.ResourceKey<?>>();
            for(var entry:entries){
                var keyMethod=entry.getClass().getDeclaredMethod("key");keyMethod.setAccessible(true);
                var key=(net.minecraft.resources.ResourceKey<?>)keyMethod.invoke(entry);
                var builder=wanted.get(key);if(builder==null)continue;
                var run=entry.getClass().getDeclaredMethod("run",net.minecraft.core.component.DataComponentMap.Builder.class,net.minecraft.core.HolderLookup.Provider.class);run.setAccessible(true);run.invoke(entry,builder,context);touched.add(key);
            }
            if(!touched.equals(wanted.keySet()))throw new IllegalStateException("Missing test item component initializers");
            for(var item:items)item.builtInRegistryHolder().bindComponents(wanted.get(item.builtInRegistryHolder().key()).build());
        }catch(ReflectiveOperationException e){throw new IllegalStateException("Cannot initialize isolated item components",e);}
    }
}
