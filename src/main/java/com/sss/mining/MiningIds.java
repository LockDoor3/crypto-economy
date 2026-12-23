package com.sss.mining;

import com.sss.cryptoeconomy.CryptoEconomy;
import java.util.Arrays;

/** Shared registry names and compatibility for IDs stored as raw strings. */
public final class MiningIds {
    private MiningIds() {}
    public static final String ID = CryptoEconomy.ID;
    static final String LEGACY_ID = "project_mining";
    static final String[] GPU_CONFIG_KEYS = {"rtx_2060_ti","rtx_3060_ti","rtx_3090_ti","rtx_4090_ti","rtx_5090_ti","cmp_170hx"};
    static final String[] GPUS = {"rtx_2060_super","rtx_3060_ti","rtx_3090_ti","rtx_4090","rtx_5090","cmp_170hx"};

    static String canonicalGpuPath(String path) {
        for(int i=0;i<GPU_CONFIG_KEYS.length;i++)
            if(GPU_CONFIG_KEYS[i].equals(path))return GPUS[i];
        return path;
    }

    /** Immediate prerequisite from the same ordering used by mining. */
    public static String gpuPrerequisitePath(String path) {
        if("gpu_module_170hx".equals(path))return "cmp_170hx";
        int i=Arrays.asList(GPUS).indexOf(canonicalGpuPath(path));
        return i>0?GPUS[i-1]:null;
    }

    public static boolean gpuPath(String path) {
        return Arrays.asList(GPUS).contains(canonicalGpuPath(path));
    }

    public static boolean miningItemPath(String path) {
        return switch (path) {
            case "basic_mining_rig", "server_mining_rig", "asic_rock", "configuration_card",
                    "gpu_module_170hx", "upgrade_energy", "upgrade_speed", "upgrade_muffling" -> true;
            default -> gpuPath(path);
        };
    }

    /** Mod-owned records may store IDs as strings outside Forge's world registry. */
    public static String canonicalSavedItemId(String key) {
        int separator=key.indexOf(':');
        if(separator<0)return key;
        String namespace=key.substring(0,separator),path=key.substring(separator+1);
        if(!ID.equals(namespace)&&!LEGACY_ID.equals(namespace)||!miningItemPath(path))return key;
        return ID+":"+canonicalGpuPath(path);
    }

    public static String legacySavedItemId(String key) {
        String canonical=canonicalSavedItemId(key),prefix=ID+":";
        if(!canonical.startsWith(prefix))return key;
        String path=canonical.substring(prefix.length());
        int tier=Arrays.asList(GPUS).indexOf(path);
        if(tier>=0)return LEGACY_ID+":"+GPU_CONFIG_KEYS[tier];
        return miningItemPath(path)?LEGACY_ID+":"+path:key;
    }

    /** At most four forms: both namespaces and both item spellings. */
    public static java.util.Set<String> savedItemIds(String key) {
        String canonical=canonicalSavedItemId(key),legacy=legacySavedItemId(canonical);
        if(canonical.equals(legacy))return java.util.Set.of(canonical);
        var ids=new java.util.LinkedHashSet<String>();
        ids.add(canonical);
        ids.add(legacy);
        ids.add(ID+legacy.substring(legacy.indexOf(':')));
        ids.add(LEGACY_ID+canonical.substring(canonical.indexOf(':')));
        return java.util.Collections.unmodifiableSet(ids);
    }
}
