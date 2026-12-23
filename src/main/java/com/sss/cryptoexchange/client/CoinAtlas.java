package com.sss.cryptoexchange.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.sss.cryptoeconomy.CryptoEconomy;
import com.sss.cryptoexchange.CryptoExchange;
import com.sss.cryptoexchange.economy.MarketAsset;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Optional;
import java.util.Map;

@EventBusSubscriber(modid = CryptoEconomy.ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class CoinAtlas {
    private static final String APP_TEXTURES = "textures/gui/laptop_apps/";
    private static final Map<String, ResourceLocation> TEXTURES = textureIds();
    private static boolean initialized;
    private static final Map<ResourceLocation, Optional<CoinEdgeCoverage>> COINS = new HashMap<>();
    private static final long MAX_CACHE_PIXELS = 4L * 1024 * 1024;
    private static long cachePixels;
    private static final Map<ResourceLocation, Optional<IconPixels>> SHAPES = new HashMap<>();
    private static final Map<CoverageKey, ResourceLocation> COVERAGE = new LinkedHashMap<>(64, .75F, true);
    private enum Sampling { COIN, COIN_UPSCALED, CONTOUR, MENU }
    private record CoverageKey(ResourceLocation texture, int pixels, Sampling sampling) {}
    private record IconPixels(int side, int[] pixels) {}

    private CoinAtlas() {}

    @SubscribeEvent
    public static void register(RegisterClientReloadListenersEvent event) {
        // Each icon is drawn from its own full texture. Stitching the same PNGs into
        // a second, never-sampled GPU atlas at every resource reload is unnecessary.
        initialized = true;
        event.registerReloadListener((ResourceManagerReloadListener) manager -> clearCoverage());
    }

    public static boolean hasIcon(String ticker) { return ticker != null && initialized && TEXTURES.containsKey(ticker); }

    public static void draw(GuiGraphics graphics, String ticker, int x, int y, int size) {
        ResourceLocation texture = ticker == null ? null : TEXTURES.get(ticker);
        if (texture != null && initialized && size > 0) {
            // Sample each texture individually so linear filtering cannot bleed in a neighboring icon.
            graphics.flush();
            var pose = graphics.pose().last().pose();
            double poseScale = Math.max(CoinEdgeCoverage.axisLength(pose.m00(),pose.m01()),CoinEdgeCoverage.axisLength(pose.m10(),pose.m11()));
            double displayed = size * Minecraft.getInstance().getWindow().getGuiScale() * poseScale;
            int physical = CoinEdgeCoverage.backingSide(displayed);
            if (physical == 0) return;
            Sampling sampling = displayed > CoinEdgeCoverage.MAX_SIDE ? Sampling.COIN_UPSCALED : Sampling.COIN;
            if (blitCoverage(graphics, coverage(texture, physical, sampling), x, y, size, physical)) return;
            // Full-image UVs are [0,1] regardless of the pack's physical dimensions.
            graphics.blit(texture, x, y, size, size, 0F, 0F, 1, 1, 1, 1);
        }
    }

    /** Alpha-aware scaling for irregular icons: no circular mask is applied. */
    public static boolean drawShape(GuiGraphics graphics, ResourceLocation texture, int x, int y, int size) {
        int physical = (int) Math.round(size * Minecraft.getInstance().getWindow().getGuiScale());
        if (physical < 1 || physical > 256) return false;
        graphics.flush();
        return blitCoverage(graphics, coverage(texture, physical, Sampling.CONTOUR), x, y, size, physical);
    }

    /** Extra sampling resolution for menu art at large scales, without changing its layout size. */
    public static boolean drawMenuIcon(GuiGraphics graphics, ResourceLocation texture, int x, int y, int size) {
        var pose = graphics.pose().last().pose();
        double guiScale = Minecraft.getInstance().getWindow().getGuiScale();
        double physical = size * guiScale * CoinEdgeCoverage.axisLength(pose.m00(),pose.m01());
        if (physical <= 52) return drawShape(graphics,texture,x,y,size);
        graphics.flush();
        int sampled = 256;
        return blitCoverage(graphics,coverage(texture,sampled,Sampling.MENU),x,y,size,sampled);
    }

    private static boolean blitCoverage(GuiGraphics graphics, ResourceLocation texture, int x, int y,
                                        int size, int physical) {
        if (texture == null) return false;
        // The uncolored GuiGraphics blit does not enable alpha blending.
        boolean wasBlending = GL11.glIsEnabled(GL11.GL_BLEND);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            graphics.blit(texture, x, y, size, size, 0F, 0F, physical, physical, physical, physical);
        } finally {
            if (!wasBlending) RenderSystem.disableBlend();
        }
        return true;
    }

    private static void clearCoverage() {
        var manager = Minecraft.getInstance().getTextureManager();
        COVERAGE.values().forEach(manager::release);
        COVERAGE.clear();
        cachePixels = 0;
        COINS.clear();
        SHAPES.clear();
    }

    private static ResourceLocation coverage(ResourceLocation texture, int side, Sampling sampling) {
        var key = new CoverageKey(texture, side, sampling);
        boolean shape = sampling == Sampling.CONTOUR || sampling == Sampling.MENU;
        var existing = COVERAGE.get(key);
        if (existing != null) return existing;
        var source = shape ? null : COINS.computeIfAbsent(texture, CoinAtlas::readCoin).orElse(null);
        var icon = shape ? SHAPES.computeIfAbsent(texture, CoinAtlas::readShape).orElse(null) : null;
        if (source == null && icon == null) return null;
        var manager = Minecraft.getInstance().getTextureManager();
        while (!COVERAGE.isEmpty() && (COVERAGE.size() >= 96 || cachePixels + (long)side*side > MAX_CACHE_PIXELS)) {
            var entries = COVERAGE.entrySet().iterator();
            var oldest = entries.next();
            manager.release(oldest.getValue());
            cachePixels -= (long)oldest.getKey().pixels * oldest.getKey().pixels;
            entries.remove();
        }
        var image = new NativeImage(side, side, false);
        int[] pixels = source != null ? source.render(side) : sampling == Sampling.MENU
                ? (icon.side == side ? icon.pixels : IconCoverage.scaleMenu(icon.pixels,icon.side,side))
                : IconCoverage.scale(icon.pixels,icon.side,side);
        for (int y = 0; y < side; y++) for (int x = 0; x < side; x++) {
            image.setPixelRGBA(x, y, pixels[y * side + x]);
        }
        var dynamic = new DynamicTexture(image);
        // Native-scale irregular art keeps the original point sampling, even at fractional GUI positions.
        dynamic.setFilter(sampling == Sampling.MENU || sampling == Sampling.COIN_UPSCALED
                || (source != null && source.isRound()), false);
        var id = id("generated/coin_coverage/" + texture.getNamespace() + "/" + texture.getPath() + "_" + side + "_" + sampling.name().toLowerCase(Locale.ROOT));
        manager.register(id, dynamic);
        COVERAGE.put(key, id);
        cachePixels += (long)side*side;
        return id;
    }

    private static Optional<CoinEdgeCoverage> readCoin(ResourceLocation texture) {
        boolean shaped = texture.getPath().endsWith("/shib.png") || texture.getPath().endsWith("/sui.png");
        return readPixels(texture, 1024).map(p -> new CoinEdgeCoverage(p.pixels, p.side, shaped));
    }

    private static Optional<IconPixels> readShape(ResourceLocation texture) {
        var pixels = readPixels(texture);
        if (!CryptoEconomy.ID.equals(texture.getNamespace()) || !(APP_TEXTURES+"realty.png").equals(texture.getPath())
                || pixels.isEmpty()) return pixels;
        var frame = readPixels(ResourceLocation.fromNamespaceAndPath(CryptoEconomy.ID,APP_TEXTURES+"exchange.png"));
        if (frame.isEmpty() || frame.get().side != pixels.get().side) return pixels;
        var original = pixels.get();
        return Optional.of(new IconPixels(original.side,
                IconCoverage.alignAppFrame(original.pixels,frame.get().pixels,original.side)));
    }

    private static Optional<IconPixels> readPixels(ResourceLocation texture) {
        return readPixels(texture, 256);
    }

    private static Optional<IconPixels> readPixels(ResourceLocation texture, int maxSide) {
        var resource = Minecraft.getInstance().getResourceManager().getResource(texture);
        if (resource.isEmpty()) return Optional.empty();
        try (var stream = resource.get().open(); var image = NativeImage.read(stream)) {
            int side = image.getWidth();
            if (side != image.getHeight() || side < 1 || side > maxSide) return Optional.empty();
            return Optional.of(new IconPixels(side, image.getPixelsRGBA()));
        } catch (java.io.IOException | RuntimeException ignored) {
            return Optional.empty();
        }
    }

    private static Map<String, ResourceLocation> textureIds() {
        Map<String, ResourceLocation> sprites = new HashMap<>();
        for (MarketAsset asset : MarketAsset.values()) {
            sprites.put(asset.name(), id("textures/gui/coins/" + asset.name().toLowerCase(Locale.ROOT) + ".png"));
        }
        sprites.put("USDT", id("textures/gui/coins/usdt.png"));
        return Map.copyOf(sprites);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(CryptoExchange.RESOURCE_ID, path);
    }
}
