package com.sss.mining;

import net.minecraft.world.item.Item;

/** The cassette and the individual GPUs use this same non-vanilla Work counter. */
public final class MiningItemWear {
    private MiningItemWear(){}
    public static boolean tracked(Item item){return item instanceof Gpu;}
}
