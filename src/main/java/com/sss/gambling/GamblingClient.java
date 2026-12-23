package com.sss.gambling;

import com.sss.cryptoeconomy.CryptoEconomy;
import com.sss.cryptoeconomy.LaptopGamblingMenu;
import java.util.Locale;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraft.client.Minecraft;

@Mod.EventBusSubscriber(modid = CryptoEconomy.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class GamblingClient {
    private GamblingClient() {}

    @SubscribeEvent public static void register(FMLClientSetupEvent event) {
        event.enqueueWork(() -> MenuScreens.<LaptopGamblingMenu,AnchoredScreen>register(LaptopGamblingMenu.type(),
                (menu, inventory, title) -> new AnchoredScreen(menu)));
    }

    private static final class AnchoredScreen extends GamblingScreen implements MenuAccess<LaptopGamblingMenu> {
        private final LaptopGamblingMenu menu;
        AnchoredScreen(LaptopGamblingMenu menu) {
            super(menu.containerId, menu);
            this.menu = menu;
        }
        @Override public LaptopGamblingMenu getMenu() { return menu; }
    }

    static void receive(GamblingNetwork.State state) {
        var client=Minecraft.getInstance();
        if(state.menu() < -1 && state.status().equals("open_gui")){
            var screen=new GamblingScreen(state.menu());
            client.setScreen(screen);
            screen.acceptRemote(state);
            return;
        }
        if(client.screen instanceof GamblingScreen screen)screen.acceptRemote(state);
    }

    static Locale locale() {
        String language=Minecraft.getInstance().getLanguageManager().getSelected();
        return Locale.forLanguageTag(language.replace('_','-'));
    }
}
