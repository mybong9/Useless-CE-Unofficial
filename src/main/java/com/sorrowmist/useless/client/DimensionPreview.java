package com.sorrowmist.useless.client;

import static com.sorrowmist.useless.client.DimensionScreen.t;

import com.sorrowmist.useless.ModContent;
import com.sorrowmist.useless.world.dimension.DimensionGenerationConfig;
import com.sorrowmist.useless.world.dimension.PlatformLayout;
import com.sorrowmist.useless.world.dimension.PlatformType;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.IResource;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

final class DimensionPreview {
    private static final int WIDTH = 384;
    private static final int TOP_HEIGHT = 144;
    private static final int SECTION_HEIGHT = 48;
    private static final int TEXTURE_HEIGHT = TOP_HEIGHT + SECTION_HEIGHT;
    private static final int EMPTY_COLOR = 0xff292b35;

    private final Minecraft mc;
    private final ResourceLocation texture;
    private final int periodX, periodZ;
    private final int topWidth, topHeight;
    private final int bottomY, topY, bedrockY;
    private final String renderMode;

    DimensionPreview(Minecraft mc, PlatformType type, DimensionGenerationConfig config) {
        this.mc = mc;
        periodX = type.periodBlocks(config, true);
        periodZ = type.periodBlocks(config, false);
        bottomY = config.platformStartY() + 1;
        topY = PlatformLayout.topY(config);
        bedrockY = config.generateBedrock() ? PlatformLayout.bedrockY(config, 0, 256) : -1;
        double fit = Math.min((double) WIDTH / periodX, (double) TOP_HEIGHT / periodZ);
        double scale = fit >= 1 ? Math.floor(fit) : fit;
        topWidth = Math.max(1, (int) Math.round(periodX * scale));
        topHeight = Math.max(1, (int) Math.round(periodZ * scale));
        int blockPixels = (int) scale;
        DynamicTexture image = new DynamicTexture(WIDTH, TEXTURE_HEIGHT);
        int[] pixels = image.getTextureData();
        Map<IBlockState, Surface> materials = new HashMap<>();
        boolean textured = drawTop(pixels, type, config, blockPixels, materials);
        drawSection(pixels, type, config, materials);
        image.updateDynamicTexture();
        texture = mc.getTextureManager().getDynamicTextureLocation("useless_dimension_preview", image);
        if (blockPixels == 0) renderMode = t("preview.blocks", (int) Math.ceil(1 / scale));
        else renderMode = t(textured ? "preview.textured" : "preview.color");
    }

    private boolean drawTop(int[] pixels, PlatformType type, DimensionGenerationConfig config, int blockPixels,
                            Map<IBlockState, Surface> materials) {
        boolean textured = false;
        for (int py = 0; py < topHeight; py++) {
            int z = py * periodZ / topHeight;
            for (int px = 0; px < topWidth; px++) {
                int x = px * periodX / topWidth;
                IBlockState state = type.surfaceAt(config, x >> 4, z >> 4, x & 15, z & 15);
                Surface material = materials.computeIfAbsent(state, this::surface);
                if (blockPixels >= 4 && material.sprite != null) {
                    pixels[py * WIDTH + px] = material.pixel(px % blockPixels, py % blockPixels, blockPixels);
                    textured = true;
                } else {
                    pixels[py * WIDTH + px] = material.color;
                }
            }
        }
        return textured;
    }

    private void drawSection(int[] pixels, PlatformType type, DimensionGenerationConfig config,
                             Map<IBlockState, Surface> materials) {
        int z = periodZ / 2;
        int minY = bedrockY < 0 ? bottomY - 1 : bedrockY;
        int height = topY - minY + 1;
        int bedrock = bedrockY < 0 ? EMPTY_COLOR
                : materials.computeIfAbsent(Blocks.BEDROCK.getDefaultState(), this::surface).color;
        for (int px = 0; px < topWidth; px++) {
            int x = px * periodX / topWidth;
            IBlockState base = type.stateAt(config, x >> 4, z >> 4, x & 15, z & 15);
            IBlockState surface = type.surfaceAt(config, x >> 4, z >> 4, x & 15, z & 15);
            int baseColor = materials.computeIfAbsent(base, this::surface).color;
            int topColor = materials.computeIfAbsent(surface, this::surface).color;
            for (int py = 0; py < SECTION_HEIGHT; py++) {
                int y = topY - py * height / SECTION_HEIGHT;
                int color = EMPTY_COLOR;
                if (y == topY) color = topColor;
                else if (y >= bottomY) color = baseColor;
                else if (y == bedrockY || py == SECTION_HEIGHT - 1 && minY == bedrockY) color = bedrock;
                pixels[(TOP_HEIGHT + py) * WIDTH + px] = color;
            }
        }
    }

    private Surface surface(IBlockState state) {
        Integer custom = ModContent.colors().get(state.getBlock());
        int color = 0xff797b84;
        if (custom != null) {
            color = 0xff000000 | custom;
        } else {
            try {
                MapColor map = state.getMapColor(null, BlockPos.ORIGIN);
                if (map != null && map != MapColor.AIR) color = 0xff000000 | map.colorValue;
            } catch (RuntimeException unavailableColor) {
                // World-dependent map colors have no biome or tile context in a generation preset.
            }
        }
        try {
            IBakedModel model = mc.getBlockRendererDispatcher().getBlockModelShapes().getModelForState(state);
            List<BakedQuad> top = model.getQuads(state, EnumFacing.UP, 0L);
            BakedQuad quad = top.isEmpty() ? null : top.get(0);
            TextureAtlasSprite sprite = quad == null ? model.getParticleTexture() : quad.getSprite();
            int tint = quad != null && quad.hasTintIndex()
                    ? mc.getBlockColors().colorMultiplier(state, null, null, quad.getTintIndex()) : -1;
            int width = sprite.getIconWidth();
            int height = sprite.getIconHeight();
            int[] image = spritePixels(sprite, width, height);
            if (image != null) return new Surface(color, image, width, height, tint, custom == null);
        } catch (RuntimeException | IOException unavailableTexture) {
            // Some baked mod models require a live world or generate their textures at runtime.
        }
        return new Surface(color, null, 0, 0, -1, false);
    }

    private int[] spritePixels(TextureAtlasSprite sprite, int width, int height) throws IOException {
        if (width <= 0 || height <= 0 || sprite == mc.getTextureMapBlocks().getMissingSprite()) return null;
        if (sprite.getFrameCount() > 0) {
            int[][] frame = sprite.getFrameTextureData(0);
            if (frame != null && frame.length > 0 && frame[0] != null && frame[0].length >= width * height) {
                return frame[0];
            }
        }
        // Texture optimizers can discard the CPU copy of the stitched atlas.
        ResourceLocation id = new ResourceLocation(sprite.getIconName());
        ResourceLocation file = new ResourceLocation(id.getNamespace(), "textures/" + id.getPath() + ".png");
        try (IResource resource = mc.getResourceManager().getResource(file)) {
            BufferedImage image = ImageIO.read(resource.getInputStream());
            if (image == null || image.getWidth() < width || image.getHeight() < height) return null;
            return image.getRGB(0, 0, width, height, null, 0, width);
        }
    }

    void draw(FontRenderer font) {
        font.drawString(t("preview"), 10, 9, StaffUi.AE_TEXT);
        font.drawString(t("preview.top"), 12, 26, StaffUi.AE_TEXT);
        StaffUi.aeCard(10, 38, 400, 152);
        font.drawString(t("preview.side"), 12, 195, StaffUi.AE_TEXT);
        StaffUi.aeCard(10, 207, 400, 56);
        GlStateManager.color(1, 1, 1, 1);
        mc.getTextureManager().bindTexture(texture);
        int x = (420 - topWidth) / 2;
        Gui.drawModalRectWithCustomSizedTexture(x, 42 + (TOP_HEIGHT - topHeight) / 2, 0, 0,
                topWidth, topHeight, WIDTH, TEXTURE_HEIGHT);
        Gui.drawModalRectWithCustomSizedTexture(x, 211, 0, TOP_HEIGHT,
                topWidth, SECTION_HEIGHT, WIDTH, TEXTURE_HEIGHT);
        font.drawString(t("preview.period", periodX, periodZ), 12, 271, StaffUi.AE_TEXT);
        font.drawString(renderMode, 12, 283, StaffUi.AE_TEXT);
        font.drawString(t("preview.range", bottomY, topY, topY - bottomY + 1), 220, 271, StaffUi.AE_TEXT);
        if (bedrockY >= 0) font.drawString(t("preview.bedrock", bedrockY), 220, 283, StaffUi.AE_TEXT);
    }

    void close() {
        mc.getTextureManager().deleteTexture(texture);
    }

    private static final class Surface {
        private final int color;
        private final int[] sprite;
        private final int width, height;
        private final int tint;

        private Surface(int color, int[] sprite, int width, int height, int tint, boolean sampleColor) {
            this.sprite = sprite;
            this.width = width;
            this.height = height;
            this.tint = tint;
            this.color = sampleColor ? averageColor(color) : color;
        }

        private int pixel(int x, int z, int blockPixels) {
            int argb = sprite[(z * height / blockPixels) * width + x * width / blockPixels];
            return tintedPixel(argb, color);
        }

        private int averageColor(int fallback) {
            int size = 12;
            int red = 0, green = 0, blue = 0;
            for (int z = 0; z < size; z++) {
                for (int x = 0; x < size; x++) {
                    int pixel = tintedPixel(sprite[(z * height / size) * width + x * width / size], fallback);
                    red += pixel >> 16 & 255;
                    green += pixel >> 8 & 255;
                    blue += pixel & 255;
                }
            }
            int samples = size * size;
            return 0xff000000 | (red / samples) << 16 | (green / samples) << 8 | blue / samples;
        }

        private int tintedPixel(int argb, int background) {
            int alpha = argb >>> 24;
            int red = channel(argb, background, alpha, 16);
            int green = channel(argb, background, alpha, 8);
            int blue = channel(argb, background, alpha, 0);
            return 0xff000000 | red << 16 | green << 8 | blue;
        }

        private int channel(int argb, int background, int alpha, int shift) {
            int component = (argb >> shift & 255) * (tint >> shift & 255) / 255;
            return (component * alpha + (background >> shift & 255) * (255 - alpha)) / 255;
        }
    }
}
