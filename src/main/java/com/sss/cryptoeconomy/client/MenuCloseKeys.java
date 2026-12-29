package com.sss.cryptoeconomy.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;

/** A close key is an explicit GUI gesture, not a repeatedly held global shortcut. */
@Mod.EventBusSubscriber(modid="crypto_economy",value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.FORGE)
public final class MenuCloseKeys {
    private static final Set<Integer> HELD=new HashSet<>();
    private MenuCloseKeys(){}
    public static boolean pointerHeld(Minecraft mc){return pointerHeld(mc,org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT);}
    public static boolean pointerHeld(Minecraft mc,int button){
        return mc!=null&&mc.isWindowActive()&&button>=0&&button<=org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LAST
                &&org.lwjgl.glfw.GLFW.glfwGetMouseButton(mc.getWindow().getWindow(),button)==org.lwjgl.glfw.GLFW.GLFW_PRESS;
    }
    public static boolean inventory(Minecraft mc,int key,int scan){return mc!=null&&mc.options.keyInventory.matches(key,scan);}
    public static boolean textFocused(Screen screen){
        if(screen==null)return false;
        GuiEventListener child=screen.getFocused();
        while(child!=null){
            if(child instanceof EditBox box&&box.visible&&box.isFocused())return true;
            if(!(child instanceof ContainerEventHandler container))break;
            GuiEventListener next=container.getFocused();if(next==child)break;child=next;
        }
        for(GuiEventListener widget:screen.children())if(widget instanceof EditBox box&&box.visible&&box.isFocused())return true;
        return false;
    }
    /** Call only after identifying a legitimate close attempt. Repeats are consumed but not re-run. */
    public static boolean accept(int key){return HELD.add(key);}
    static void release(int key){HELD.remove(key);}
    @SubscribeEvent(priority=EventPriority.HIGHEST,receiveCanceled=true)
    public static void released(ScreenEvent.KeyReleased.Pre event){release(event.getKeyCode());}
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END)return;
        if(HELD.isEmpty())return;
        Minecraft mc=Minecraft.getInstance();if(mc==null||!mc.isWindowActive()){HELD.clear();return;}
        HELD.removeIf(key->key>=0&&!InputConstants.isKeyDown(mc.getWindow().getWindow(),key));
    }
}
