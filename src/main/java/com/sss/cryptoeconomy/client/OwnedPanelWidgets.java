package com.sss.cryptoeconomy.client;

import com.sss.cryptoeconomy.CryptoEconomy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Protect only the panel of a screen that explicitly opts in.
 * Ownership is by object identity at the native init boundary, not a foreign mod's name,
 * package, widget type or render priority. This prevents visual button injection from
 * covering our UI without affecting outside overlays, slots, mouse/keyboard hooks,
 * transactions, or other screens.
 */
@Mod.EventBusSubscriber(modid=CryptoEconomy.ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.FORGE)
public final class OwnedPanelWidgets {
    /** Each opted-in screen has its own tracker; no global screen or widget retention. */
    public interface Owner { OwnedPanelWidgets ownedPanelWidgets(); }

    public record Bounds(int x,int y,int width,int height) {
        boolean valid(){return width>0&&height>0;}
        boolean overlaps(Bounds other){
            return other!=null&&valid()&&other.valid()
                    && (long)x < (long)other.x+other.width && (long)other.x < (long)x+width
                    && (long)y < (long)other.y+other.height && (long)other.y < (long)y+height;
        }
    }

    /** Testable, identity-based policy; independent of concrete widgets or Forge event classes. */
    static final class Tracker<T> {
        private Set<T> previousOwned = identitySet();
        private Set<T> before;
        private Bounds panel;

        private static <T> Set<T> identitySet(){return Collections.newSetFromMap(new IdentityHashMap<>());}
        void begin(List<? extends T> children){
            before=identitySet();
            before.addAll(children);
            panel=null; // No stale geometry while reinitializing.
        }
        void finish(List<? extends T> children,Bounds actualPanel){
            if(before==null)return;
            Set<T> own=identitySet();
            for(T child:children)
                if(!before.contains(child)||previousOwned.contains(child))own.add(child);
            previousOwned=own;
            before=null;
            panel=actualPanel!=null&&actualPanel.valid()?actualPanel:null;
        }
        List<T> takeOverlappingForeign(List<? extends T> listeners,Function<T,Bounds> visibleWidgetBounds){
            Bounds current=panel;
            panel=null; // Only the corresponding Init.Post, never a later render/tick.
            if(current==null)return List.of();
            var remove=new ArrayList<T>();
            for(T listener:listeners)
                if(!previousOwned.contains(listener)&&current.overlaps(visibleWidgetBounds.apply(listener)))remove.add(listener);
            return remove;
        }
    }

    private final Tracker<GuiEventListener> tracker=new Tracker<>();
    public void begin(List<? extends GuiEventListener> children){tracker.begin(children);}
    public void finish(List<? extends GuiEventListener> children,Bounds panel){tracker.finish(children,panel);}
    public void finish(List<? extends GuiEventListener> children,int x,int y,int w,int h){
        finish(children,new Bounds(x,y,w,h));
    }

    /** Remove registered, visible overlapping foreign widgets from rendering AND input/narration.
     * Event order is intentionally last; an independent overlay drawing in its own render event
     * is not a registered widget and remains outside this compatibility policy.
     */
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void onInitPost(ScreenEvent.Init.Post event){
        if(!(event.getScreen() instanceof Owner owner))return;
        var victims=owner.ownedPanelWidgets().tracker.takeOverlappingForeign(event.getListenersList(),listener->{
            if(listener instanceof AbstractWidget widget&&widget.visible)
                return new Bounds(widget.getX(),widget.getY(),widget.getWidth(),widget.getHeight());
            return null; // Non-widget listeners and hidden controls stay registered.
        });
        for(var victim:victims){
            if(event.getScreen().getFocused()==victim)event.getScreen().setFocused(null);
            event.removeListener(victim);
        }
    }
}
