package com.sss.gambling;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.awt.Color;
import java.awt.Font;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.LinkedHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import com.sss.cryptoeconomy.client.GuiMesh;
import net.minecraft.client.gui.render.TextureSetup;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import static com.sss.gambling.GamblingCards.Box;

final class LotteryCanvas {
    private static final int FOIL_SIZE = 128, TEXT_LIMIT = 48;
    private static final int[][] FOIL_COLORS = new int[4][];
    private static final Identifier FONT = Identifier.fromNamespaceAndPath(GamblingApp.RESOURCE_ID, "font/nunito.ttf");
    private record Texture(Identifier id, int width, int height) {}
    private record Foil(LotteryScratch mask, Texture texture, DynamicTexture image, boolean disabled) {}
    private record TextKey(String text, int height) {}

    private final Foil[] foils = new Foil[64];
    private final LinkedHashMap<TextKey, Texture> glyphs = new LinkedHashMap<>(TEXT_LIMIT, .75f, true);
    private Font nunito;
    private boolean triedFont;
    private static final java.util.concurrent.atomic.AtomicLong NEXT_CANVAS=new java.util.concurrent.atomic.AtomicLong();
    private final long canvasId=NEXT_CANVAS.incrementAndGet();
    private long textureSerial;
    private final java.util.ArrayList<Texture> retired=new java.util.ArrayList<>();
    void beginFrame(){var manager=Minecraft.getInstance().getTextureManager();for(Texture old:retired)manager.release(old.id());retired.clear();}

    void close() {
        beginFrame();
        var manager = Minecraft.getInstance().getTextureManager();
        for (int i = 0; i < foils.length; i++) {
            Foil foil = foils[i];
            if (foil != null) manager.release(foil.texture().id());
            foils[i] = null;
        }
        glyphs.values().forEach(texture -> manager.release(texture.id()));
        glyphs.clear();
        triedFont = false;
        nunito = null;
    }

    void foil(GuiGraphicsExtractor g, Box b, boolean round, boolean disabled, int slot, LotteryScratch mask, float strength) {
        if (mask.empty()) slot = 60 + (round ? 0 : 2) + (disabled ? 1 : 0);
        Foil cached = foils[slot];
        if (cached == null || cached.disabled() != disabled || !cached.mask().equals(mask)) {
            DynamicTexture image = cached == null ? new DynamicTexture("Crypto Economy lottery foil",FOIL_SIZE,FOIL_SIZE,true) : cached.image();
            paintFoil(image.getPixels(), round, disabled, mask);
            if (cached == null) {
                Identifier id=Identifier.fromNamespaceAndPath(GamblingApp.RESOURCE_ID,"dynamic/lottery_foil_"+canvasId+"_"+slot);
                Minecraft.getInstance().getTextureManager().register(id,image);
                cached = new Foil(mask, new Texture(id, FOIL_SIZE, FOIL_SIZE), image, disabled);
            } else cached = new Foil(mask, cached.texture(), image, disabled);
            foils[slot] = cached;
            image.upload();

        }
        texture(g, cached.texture(), b.x(), b.y(), b.w(), b.h(), 0xffffff, strength);
    }

    private static void paintFoil(NativeImage image, boolean round, boolean disabled, LotteryScratch mask) {

        int index = (round ? 0 : 2) + (disabled ? 1 : 0);
        if (FOIL_COLORS[index] == null) FOIL_COLORS[index] = foilColors(round, disabled);
        int[] colors = FOIL_COLORS[index];
        for (int y = 0; y < FOIL_SIZE; y++) {
            double v = (y + .5) / FOIL_SIZE;
            for (int x = 0; x < FOIL_SIZE; x++) {
                int original = colors[y * FOIL_SIZE + x];
                double u = (x + .5) / FOIL_SIZE;
                int alpha = (int) Math.round((original >>> 24) * mask.opacity(u, v));
                image.setPixelABGR(x, y, alpha << 24 | original & 0xffffff);
            }
        }
    }

    private static int[] foilColors(boolean round, boolean disabled) {
        int[] pixels = new int[FOIL_SIZE * FOIL_SIZE];
        int upper = round ? 0xffe6f4ff : 0xffe5d4f5;
        int lower = round ? 0xff94afc8 : 0xffa38abb;
        if (disabled) {
            upper = GamblingTheme.mix(upper, 0xff202530, .34f);
            lower = GamblingTheme.mix(lower, 0xff202530, .38f);
        }
        for (int y = 0; y < FOIL_SIZE; y++) {
            double v = (y + .5) / FOIL_SIZE;
            for (int x = 0; x < FOIL_SIZE; x++) {
                double u = (x + .5) / FOIL_SIZE;
                double edge = clamp(.5 - LotteryScratch.distance(u, v, round) * FOIL_SIZE);
                double streak = Math.exp(-Math.pow((u + v - .86) * 13, 2)) * .19
                    + Math.exp(-Math.pow((u + v - 1.12) * 30, 2)) * .10;
                int rgb = GamblingTheme.mix(upper, lower, (float) clamp(v * .82 + .10 - streak));
                int alpha = (int) Math.round(255 * edge);
                pixels[y * FOIL_SIZE + x] = alpha << 24 | (rgb & 255) << 16 | rgb & 0xff00 | rgb >>> 16 & 255;
            }
        }
        return pixels;
    }

    private static double clamp(double value) { return Math.max(0, Math.min(1, value)); }

    void text(GuiGraphicsExtractor g, net.minecraft.client.gui.Font fallback, Component text, float center,
              float top, float room, float height, int color) {
        String value = text.getString();
        if (value.isEmpty() || room <= 0 || height <= 0) return;
        Font font = font(value);
        if (font == null) {
            float scale = Math.min(height / 8, room / Math.max(1, fallback.width(text)));
            g.pose().pushMatrix();
            try {
                g.pose().translate(center-fallback.width(text)*scale/2f,top);
                g.pose().scale(scale, scale);
                g.text(fallback,text,0,0,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(color),false);
            } finally { g.pose().popMatrix(); }
            return;
        }
        // Render at actual framebuffer scale with two samples per pixel and no bitmap shadow.
        double guiScale = Minecraft.getInstance().getWindow().getGuiScale() * g.pose().m00();
        int pixels = Math.max(24, Math.min(280, (int) Math.ceil(height * guiScale * 2 / 8) * 8));
        TextKey key = new TextKey(value, pixels);
        Texture texture = glyphs.get(key);
        if (texture == null) {
            texture = rasterize(font.deriveFont((float) pixels), value);
            if (glyphs.size() >= TEXT_LIMIT) {
                var old = glyphs.entrySet().iterator();
                retired.add(old.next().getValue());
                old.remove();
            }
            glyphs.put(key, texture);
        }
        float scale = Math.min(height / texture.height(), room / texture.width());
        float w = texture.width() * scale, h = texture.height() * scale;
        texture(g, texture, center - w / 2, top, w, h, color, 1);
    }

    private Font font(String value) {
        if (!triedFont) {
            triedFont = true;
            try (var in = Minecraft.getInstance().getResourceManager().open(FONT)) {
                nunito = Font.createFont(Font.TRUETYPE_FONT, in);
            } catch (IOException | java.awt.FontFormatException ignored) {
                return null;
            }
        }
        if (nunito != null && nunito.canDisplayUpTo(value) < 0) return nunito;
        Font fallback = new Font(Font.SANS_SERIF, Font.BOLD, 24);
        return fallback.canDisplayUpTo(value) < 0 ? fallback : null;
    }

    private Texture rasterize(Font font, String text) {
        var context = new java.awt.font.FontRenderContext(null, true, true);
        var layout = new java.awt.font.TextLayout(text, font, context);
        var bounds = layout.getPixelBounds(context, 0, 0);
        int w = Math.max(1, bounds.width) + 4, h = Math.max(1, bounds.height) + 4;
        BufferedImage glyph = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        var graphics = glyph.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            graphics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            graphics.setColor(Color.WHITE);
            layout.draw(graphics, 2 - bounds.x, 2 - bounds.y);
        } finally { graphics.dispose(); }
        NativeImage pixels = new NativeImage(w, h, true);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) pixels.setPixelABGR(x, y, glyph.getRGB(x, y) | 0xffffff);
        }
        var image = new DynamicTexture(()->"Crypto Economy lottery text",pixels);
        var id=Identifier.fromNamespaceAndPath(GamblingApp.RESOURCE_ID,"dynamic/lottery_text_"+canvasId+"_"+(textureSerial++));
        Minecraft.getInstance().getTextureManager().register(id,image);
        return new Texture(id, w, h);
    }

    private static void texture(GuiGraphicsExtractor g, Texture texture, float x, float y, float w, float h, int color, float alpha) {
        if(w<=0||h<=0||alpha<=0)return;
        var nativeTexture=Minecraft.getInstance().getTextureManager().getTexture(texture.id());
        var sampler=RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        var mesh=GuiMesh.textured(g,TextureSetup.singleTexture(nativeTexture.getTextureView(),sampler),4);
        int ink=(color&0xffffff)|(Math.min(255,Math.round(alpha*255))<<24);
        mesh.vertex(x,y,0,0,ink);mesh.vertex(x,y+h,0,1,ink);
        mesh.vertex(x+w,y+h,1,1,ink);mesh.vertex(x+w,y,1,0,ink);
        mesh.draw();
    }
}
