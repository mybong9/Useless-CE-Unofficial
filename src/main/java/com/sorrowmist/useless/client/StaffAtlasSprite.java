package com.sorrowmist.useless.client;

import com.sorrowmist.useless.ModContent;
import com.sorrowmist.useless.UselessMod;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;

/** Provides the staff's pixel data and UVs when baking its standalone texture. */
final class StaffAtlasSprite extends TextureAtlasSprite {
    static final ResourceLocation NAME = ModContent.id("items/chronoshift_staff");
    static final ResourceLocation FILE = ModContent.id("textures/items/chronoshift_staff.png");

    StaffAtlasSprite(BufferedImage image) {
        super(NAME.toString());
        int width = image.getWidth(), height = image.getHeight();
        setIconWidth(width);
        setIconHeight(height);
        List<int[][]> frames = new ArrayList<>(1);
        frames.add(new int[][]{image.getRGB(0, 0, width, height, null, 0, width)});
        setFramesTextureData(frames);
        initSprite(width, height, 0, 0, false);
    }

    static BufferedImage readImage(IResourceManager manager) {
        try (IResource resource = manager.getResource(FILE)) {
            return TextureUtil.readBufferedImage(resource.getInputStream());
        } catch (IOException resourceUnavailable) {
            try (InputStream bundled = StaffAtlasSprite.class.getResourceAsStream("/assets/" + FILE.getNamespace()
                    + "/" + FILE.getPath())) {
                if (bundled == null) throw resourceUnavailable;
                return TextureUtil.readBufferedImage(bundled);
            } catch (IOException unavailable) {
                UselessMod.LOG.warn("Could not load staff sprite {}", FILE, unavailable);
                return null;
            }
        }
    }
}
