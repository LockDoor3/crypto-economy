package com.sss.cryptoeconomy.realty;

/** Initializes the empty development mod list required by NeoForge's feature-flag loader for
 * standalone JVM tests. A running ModLauncher already supplied its own list, which is not changed. */
final class PortRealtyBootstrap {
    private PortRealtyBootstrap() {}
    static void prepare(){
        if(net.neoforged.fml.loading.LoadingModList.get()==null)
            net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.Map.of());
    }
}
