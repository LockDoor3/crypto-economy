package com.sss.mining;

import net.neoforged.neoforge.client.model.data.ModelProperty;

final class RackModelData {
    static final ModelProperty<Integer> CARDS = new ModelProperty<>();

    static final ModelProperty<Integer> RUNNING = new ModelProperty<>();

    private RackModelData() {}

    static int card(int packed, int slot) {
        return (packed >>> (slot * 3)) & 7;
    }
}
