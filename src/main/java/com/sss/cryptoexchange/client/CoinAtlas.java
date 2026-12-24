package com.sss.cryptoexchange.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.sss.cryptoeconomy.CryptoEconomy;
import com.sss.cryptoexchange.CryptoExchange;
import com.sss.cryptoexchange.economy.MarketAsset;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import java.util.ArrayList;
import java.util.List;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Optional;
import java.util.Map;

@EventBusSubscriber(modid = CryptoEconomy.ID, value = Dist.CLIENT)
public final class CoinAtlas {
    private static final String APP_TEXTURES = "textures/gui/laptop_apps/";
    private static final Map<String, Identifier> TEXTURES = textureIds();
    private static boolean initialized;
    private static final Map<Identifier, Optional<CoinEdgeCoverage>> COINS = new HashMap<>();
    private static final long MAX_CACHE_PIXELS = 4L * 1024 * 1024;
    private static long cachePixels, textureSerial;
    private static final List<Identifier> RETIRED = new ArrayList<>();
    private static final Map<Identifier, Optional<IconPixels>> SHAPES = new HashMap<>();
    private static final Map<CoverageKey, Identifier> COVERAGE = new LinkedHashMap<>(64, .75F, true);
    private enum Sampling { COIN, COIN_UPSCALED, CONTOUR, MENU }
    private record CoverageKey(Identifier texture, int pixels, Sampling sampling) {}
    private record IconPixels(int side, int[] pixels) {}

    private CoinAtlas() {}

    @SubscribeEvent
    public static void register(AddClientReloadListenersEvent event) {
        // Each icon is drawn from its own full texture. Stitching the same PNGs into
        // a second, never-sampled GPU atlas at every resource reload is unnecessary.
        initialized = true;
        event.addListener(id("coin_coverage_reload"), (ResourceManagerReloadListener) manager -> clearCoverage());
    }

    public static boolean hasIcon(String ticker) { return ticker != null && initialized && TEXTURES.containsKey(ticker); }

    public static void draw(GuiGraphicsExtractor graphics, String ticker, int x, int y, int size) {
        Identifier texture = ticker == null ? null : TEXTURES.get(ticker);
        if (texture != null && initialized && size > 0) {
            // Sample each texture individually so linear filtering cannot bleed in a neighboring icon.
            
            var pose = graphics.pose();
            double poseScale = Math.max(CoinEdgeCoverage.axisLength(pose.m00(),pose.m01()),CoinEdgeCoverage.axisLength(pose.m10(),pose.m11()));
            double displayed = size * Minecraft.getInstance().getWindow().getGuiScale() * poseScale;
            int physical = CoinEdgeCoverage.backingSide(displayed);
            if (physical == 0) return;
            Sampling sampling = displayed > CoinEdgeCoverage.MAX_SIDE ? Sampling.COIN_UPSCALED : Sampling.COIN;
            if (blitCoverage(graphics, coverage(texture, physical, sampling), x, y, size, physical)) return;
            // Full-image UVs are [0,1] regardless of the pack's physical dimensions.
            graphics.blit(texture, x, y, x + size, y + size, 0F, 1F, 0F, 1F);
        }
    }

    /** Alpha-aware scaling for irregular icons: no circular mask is applied. */
    public static boolean drawShape(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int size) {
        int physical = (int) Math.round(size * Minecraft.getInstance().getWindow().getGuiScale());
        if (physical < 1 || physical > 256) return false;
        
        return blitCoverage(graphics, coverage(texture, physical, Sampling.CONTOUR), x, y, size, physical);
    }

    /** Extra sampling resolution for menu art at large scales, without changing its layout size. */
    public static boolean drawMenuIcon(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int size) {
        var pose = graphics.pose();
        double guiScale = Minecraft.getInstance().getWindow().getGuiScale();
        double physical = size * guiScale * CoinEdgeCoverage.axisLength(pose.m00(),pose.m01());
        if (physical <= 52) return drawShape(graphics,texture,x,y,size);
        
        int sampled = 256;
        return blitCoverage(graphics,coverage(texture,sampled,Sampling.MENU),x,y,size,sampled);
    }

    private static boolean blitCoverage(GuiGraphicsExtractor graphics, Identifier texture, int x, int y,
                                        int size, int physical) {
        if (texture == null) return false;
        // The deferred GUI_TEXTURED pipeline owns blending; corners use absolute coordinates.
        graphics.blit(texture, x, y, x + size, y + size, 0F, 1F, 0F, 1F);
        return true;
    }

    private static void clearCoverage() {
        var manager = Minecraft.getInstance().getTextureManager();
        RETIRED.addAll(COVERAGE.values());
        COVERAGE.clear();
        cachePixels = 0;
        COINS.clear();
        SHAPES.clear();
    }

    @SubscribeEvent
    public static void afterFrame(RenderFrameEvent.Post event) {
        // Submitted GUI states keep texture views until the frame is fully drawn.
        // Eviction cannot destroy a sampled texture during extraction.
        if (RETIRED.isEmpty()) return;
        var manager = Minecraft.getInstance().getTextureManager();
        RETIRED.forEach(manager::release);
        RETIRED.clear();
    }

    private static final class CoverageTexture extends DynamicTexture {
        CoverageTexture(NativeImage image, boolean linear) {
            super(() -> "Crypto Economy icon coverage", image);
            sampler = RenderSystem.getSamplerCache().getClampToEdge(linear ? FilterMode.LINEAR : FilterMode.NEAREST);
        }
    }

    private static Identifier coverage(Identifier texture, int side, Sampling sampling) {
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
            RETIRED.add(oldest.getValue());
            cachePixels -= (long)oldest.getKey().pixels * oldest.getKey().pixels;
            entries.remove();
        }
        var image = new NativeImage(side, side, false);
        int[] pixels = source != null ? source.render(side) : sampling == Sampling.MENU
                ? (icon.side == side ? icon.pixels : IconCoverage.scaleMenu(icon.pixels,icon.side,side))
                : IconCoverage.scale(icon.pixels,icon.side,side);
        for (int y = 0; y < side; y++) for (int x = 0; x < side; x++) {
            image.setPixelABGR(x, y, pixels[y * side + x]);
        }
        // Native-scale irregular art keeps the original point sampling, even at fractional GUI positions.
        var dynamic = new CoverageTexture(image, sampling == Sampling.MENU || sampling == Sampling.COIN_UPSCALED
                || (source != null && source.isRound()));
        var id = id("generated/coin_coverage/" + texture.getNamespace() + "/" + texture.getPath() + "_" + side + "_" + sampling.name().toLowerCase(Locale.ROOT) + "_" + textureSerial++);
        manager.register(id, dynamic);
        COVERAGE.put(key, id);
        cachePixels += (long)side*side;
        return id;
    }

    private static Optional<CoinEdgeCoverage> readCoin(Identifier texture) {
        boolean shaped = texture.getPath().endsWith("/shib.png") || texture.getPath().endsWith("/sui.png");
        return readPixels(texture, 1024).map(p -> new CoinEdgeCoverage(p.pixels, p.side, shaped));
    }

    private static Optional<IconPixels> readShape(Identifier texture) {
        var pixels = readPixels(texture);
        if (!CryptoEconomy.ID.equals(texture.getNamespace()) || !(APP_TEXTURES+"realty.png").equals(texture.getPath())
                || pixels.isEmpty()) return pixels;
        var frame = readPixels(Identifier.fromNamespaceAndPath(CryptoEconomy.ID,APP_TEXTURES+"exchange.png"));
        if (frame.isEmpty() || frame.get().side != pixels.get().side) return pixels;
        var original = pixels.get();
        return Optional.of(new IconPixels(original.side,
                IconCoverage.alignAppFrame(original.pixels,frame.get().pixels,original.side)));
    }

    private static Optional<IconPixels> readPixels(Identifier texture) {
        return readPixels(texture, 256);
    }

    private static Optional<IconPixels> readPixels(Identifier texture, int maxSide) {
        var resource = Minecraft.getInstance().getResourceManager().getResource(texture);
        if (resource.isEmpty()) return Optional.empty();
        try (var stream = resource.get().open(); var image = NativeImage.read(stream)) {
            int side = image.getWidth();
            if (side != image.getHeight() || side < 1 || side > maxSide) return Optional.empty();
            return Optional.of(new IconPixels(side, image.getPixelsABGR()));
        } catch (java.io.IOException | RuntimeException ignored) {
            return Optional.empty();
        }
    }

    private static Map<String, Identifier> textureIds() {
        Map<String, Identifier> sprites = new HashMap<>();
        for (MarketAsset asset : MarketAsset.values()) {
            sprites.put(asset.name(), id("textures/gui/coins/" + asset.name().toLowerCase(Locale.ROOT) + ".png"));
        }
        sprites.put("USDT", id("textures/gui/coins/usdt.png"));
        return Map.copyOf(sprites);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(CryptoExchange.RESOURCE_ID, path);
    }
}
