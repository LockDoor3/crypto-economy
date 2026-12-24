package com.sss.cryptoeconomy.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.sss.cryptoeconomy.client.ShopIconResolution;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiItemAtlas;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.HashSet;
import java.util.Set;

/** Native 26.3 GUI first rasterizes item models into a 16*GUI scale atlas, then scales those
 * sprites. Use a second bounded atlas for enlarged Crypto Economy item cards only.
 * Never reconfigure vanilla's atlas, GUI scale, models, source textures, or other screens. */
@Mixin(GuiRenderer.class)
public abstract class ShopItemAtlasMixin {
    @Shadow @Final private GuiRenderState renderState;
    @Shadow @Final private FeatureRenderDispatcher featureRenderDispatcher;

    @Unique private final ShopIconResolution.Demand cryptoEconomy$demand=new ShopIconResolution.Demand();
    @Unique private final Set<Object> cryptoEconomy$enlarged=new HashSet<>();
    @Unique private GuiItemAtlas cryptoEconomy$detailedAtlas;
    @Unique private Screen cryptoEconomy$screen;
    @Unique private int cryptoEconomy$slot,cryptoEconomy$normal,cryptoEconomy$idle,cryptoEconomy$preferred;

    @Unique private static double cryptoEconomy$scale(GuiItemRenderState item){
        var p=item.pose();
        return ShopIconResolution.displayedScale(p.m00(),p.m01(),p.m10(),p.m11());
    }
    @Unique private void cryptoEconomy$clearAtlas(){
        if(cryptoEconomy$detailedAtlas!=null){
            cryptoEconomy$detailedAtlas.close();
            cryptoEconomy$detailedAtlas=null;
        }
        cryptoEconomy$slot=0;
    }
    @Unique private void cryptoEconomy$reset(){
        cryptoEconomy$clearAtlas();
        cryptoEconomy$demand.reset();
        cryptoEconomy$enlarged.clear();
        cryptoEconomy$normal=0;
        cryptoEconomy$idle=0;
    }

    @Inject(method="prepareItemElements",at=@At("HEAD"),require=0,remap=false)
    private void cryptoEconomy$beginItems(CallbackInfo ci){
        Screen current=Minecraft.getInstance().gui.screen();
        if(!(current instanceof ShopIconResolution))current=null;
        if(current!=cryptoEconomy$screen){
            cryptoEconomy$reset();
            cryptoEconomy$screen=current;
        }
        cryptoEconomy$enlarged.clear();
        cryptoEconomy$preferred=1;
    }

    // Invoked after the native GUI-scale invalidation and before any item blits.
    @Inject(method="prepareItemAtlas",at=@At("HEAD"),require=0,remap=false)
    private void cryptoEconomy$prepareDetailed(Set<Object> nativeIdentities,int normal,CallbackInfoReturnable<GuiItemAtlas> ci){
        if(cryptoEconomy$screen==null||normal<=0)return;
        if(cryptoEconomy$normal!=normal){
            cryptoEconomy$reset();
            cryptoEconomy$normal=normal;
        }
        renderState.forEachItem(item->{
            if(item.oversizedItemBounds()!=null||item.bounds()==null)return;
            double scale=cryptoEconomy$scale(item);
            if(scale<=ShopIconResolution.ENLARGED)return;
            cryptoEconomy$enlarged.add(item.itemStackRenderState().getModelIdentity());
            cryptoEconomy$preferred=Math.max(cryptoEconomy$preferred,ShopIconResolution.desiredMultiplier(scale));
        });
        if(cryptoEconomy$enlarged.isEmpty()){
            // Keep a short reveal/hover gap warm, but relinquish GPU memory on a static compact page.
            if(++cryptoEconomy$idle==120)cryptoEconomy$reset();
            return;
        }
        cryptoEconomy$idle=0;
        var plan=cryptoEconomy$demand.observe(normal,cryptoEconomy$enlarged.size(),cryptoEconomy$preferred,
                GuiItemAtlas::computeTextureSizeFor);
        if(!plan.improved()){
            cryptoEconomy$clearAtlas();return;
        }
        if(cryptoEconomy$detailedAtlas!=null && (cryptoEconomy$slot!=plan.slot()
                ||cryptoEconomy$detailedAtlas.textureSize()<plan.side())){
            cryptoEconomy$clearAtlas();
        }
        if(cryptoEconomy$detailedAtlas==null){
            cryptoEconomy$detailedAtlas=new GuiItemAtlas(featureRenderDispatcher,plan.side(),plan.slot());
            cryptoEconomy$slot=plan.slot();
        }
        if(!cryptoEconomy$detailedAtlas.tryPrepareFor(cryptoEconomy$enlarged)){
            // Unanticipated cache pressure: keep the native blit for this frame.
            cryptoEconomy$enlarged.clear();
        }
    }

    @Inject(method="submitBlitFromItemAtlas",at=@At("HEAD"),cancellable=true,require=0,remap=false)
    private void cryptoEconomy$blitDetailed(GuiItemRenderState item,GuiItemAtlas.SlotView vanilla,CallbackInfo ci){
        if(cryptoEconomy$detailedAtlas==null||!cryptoEconomy$enlarged.contains(item.itemStackRenderState().getModelIdentity()))return;
        double scale=cryptoEconomy$scale(item);
        if(scale<=ShopIconResolution.ENLARGED)return;
        var detailed=cryptoEconomy$detailedAtlas.getOrUpdate(item.itemStackRenderState());
        if(detailed==null)return;
        boolean smooth=ShopIconResolution.smoothModel(item.itemStackRenderState().usesBlockLight(),
                cryptoEconomy$slot,cryptoEconomy$normal,scale);
        // Texture is already the model raster, not the original block/item texture. Only
        // downsample a supersampled 3-D model; leave flat sprites and all ordinary items nearest.
        // Inset half a source texel for linear sampling so neighboring atlas slots cannot bleed.
        float inset=smooth?.5f/cryptoEconomy$detailedAtlas.textureSize():0;
        renderState.addBlitToCurrentLayer(new BlitRenderState(RenderPipelines.GUI_TEXTURED_PREMULTIPLIED_ALPHA,
                TextureSetup.singleTexture(detailed.textureView(),RenderSystem.getSamplerCache()
                        .getRepeat(smooth?FilterMode.LINEAR:FilterMode.NEAREST)),
                item.pose(),item.x(),item.y(),item.x()+16,item.y()+16,
                detailed.u0()+inset,detailed.u1()-inset,detailed.v0()-inset,detailed.v1()+inset,
                -1,item.scissorArea(),null));
        ci.cancel();
    }

    @Inject(method="endFrame",at=@At("HEAD"),require=0,remap=false)
    private void cryptoEconomy$endDetailed(CallbackInfo ci){
        if(cryptoEconomy$detailedAtlas!=null)cryptoEconomy$detailedAtlas.endFrame();
    }
    @Inject(method="invalidateItemAtlas",at=@At("HEAD"),require=0,remap=false)
    private void cryptoEconomy$invalidateDetailed(CallbackInfo ci){cryptoEconomy$reset();}
    @Inject(method="close",at=@At("HEAD"),require=0,remap=false)
    private void cryptoEconomy$closeDetailed(CallbackInfo ci){cryptoEconomy$reset();cryptoEconomy$screen=null;}
}
