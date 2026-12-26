package com.sss.cryptoeconomy.achievement;

import java.io.InputStream;
import java.util.List;
import java.util.Objects;
import javax.imageio.ImageIO;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.server.packs.resources.ResourceMetadata;

/** Exercise the same metadata codec as standalone SimpleTexture, without a window or GL context. */
public final class AchievementIconSamplingTest {
    private static InputStream resource(String name) {
        return Objects.requireNonNull(AchievementIconSamplingTest.class.getResourceAsStream(
            "/assets/crypto_economy/textures/gui/achievement_icons/" + name), "Missing icon resource: " + name);
    }

    public static void main(String[] args) throws Exception {
        var names = List.of("wallet", "realty", "shop", "mining_payouts", "exchange", "gambling");
        for (String name : names) {
            try (var stream = resource(name + ".png.mcmeta")) {
                var metadata = ResourceMetadata.fromJsonStream(stream).getSection(TextureMetadataSection.SERIALIZER).orElseThrow();
                if (!metadata.isBlur() || !metadata.isClamp()) throw new AssertionError("Expected linear/clamp for " + name);
            }
            try (var stream = resource(name + ".png")) {
                var image = ImageIO.read(stream);
                if (image == null || image.getWidth() != 256 || image.getHeight() != 256
                        || !image.getColorModel().hasAlpha()) throw new AssertionError("Invalid source image: " + name);
            }
        }
        System.out.println("AchievementIconSamplingTest: 6/6 native texture metadata sections and RGBA sources passed");
    }
}
