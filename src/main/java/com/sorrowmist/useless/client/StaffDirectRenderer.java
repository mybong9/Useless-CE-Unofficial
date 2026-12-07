package com.sorrowmist.useless.client;

import com.sorrowmist.useless.ModContent;
import com.sorrowmist.useless.UselessMod;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.RenderItem;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BuiltInModel;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.block.model.ItemOverrideList;
import net.minecraft.client.renderer.block.model.ModelBlock;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.tileentity.TileEntityItemStackRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.ModelBakeEvent;
import net.minecraftforge.client.model.ItemLayerModel;
import net.minecraftforge.client.model.PerspectiveMapWrapper;
import net.minecraftforge.client.model.pipeline.LightUtil;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.lwjgl.opengl.GL11;

/** Uses the ordinary generated item geometry when an optimized atlas omits the staff sprite. */
final class StaffDirectRenderer extends TileEntityItemStackRenderer {
    private static final ResourceLocation TEXTURE = ModContent.id("staff_model_texture");
    private final IBakedModel model;
    private BufferedImage image;

    private StaffDirectRenderer(IBakedModel model, BufferedImage image) {
        this.model = model;
        this.image = image;
    }

    static void installIfMissing(ModelBakeEvent event, ModelResourceLocation location) {
        IBakedModel original = event.getModelRegistry().getObject(location);
        if (original != null && original.getParticleTexture() != null
                && StaffAtlasSprite.NAME.toString().equals(original.getParticleTexture().getIconName())) return;

        Minecraft client = Minecraft.getMinecraft();
        BufferedImage pixels = StaffAtlasSprite.readImage(client.getResourceManager());
        if (pixels == null) return;
        StaffAtlasSprite sprite = new StaffAtlasSprite(pixels);
        List<BakedQuad> quads = ItemLayerModel.getQuadsForSprite(-1, sprite, DefaultVertexFormats.ITEM, Optional.empty());
        ItemCameraTransforms transforms = handheldTransforms(client.getResourceManager());
        BuiltInModel geometry = new BuiltInModel(transforms, ItemOverrideList.NONE) {
            @Override public boolean isGui3d() { return false; }

            @Override public List<BakedQuad> getQuads(IBlockState state, EnumFacing side, long seed) {
                return side == null ? quads : Collections.emptyList();
            }
        };
        IBakedModel handheld = new PerspectiveMapWrapper(geometry, PerspectiveMapWrapper.getTransforms(transforms));
        ModContent.STAFF.setTileEntityItemStackRenderer(new StaffDirectRenderer(geometry, pixels));
        event.getModelRegistry().putObject(location, handheld);
    }

    private static ItemCameraTransforms handheldTransforms(IResourceManager resources) {
        try {
            ModelBlock handheld = model(resources, "handheld");
            handheld.parent = model(resources, "generated");
            return handheld.getAllTransforms();
        } catch (IOException unavailable) {
            UselessMod.LOG.warn("Could not load the vanilla handheld model transforms", unavailable);
            return ItemCameraTransforms.DEFAULT;
        }
    }

    private static ModelBlock model(IResourceManager resources, String name) throws IOException {
        try (IResource resource = resources.getResource(new ResourceLocation("minecraft", "models/item/" + name + ".json"));
             InputStreamReader reader = new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8)) {
            return ModelBlock.deserialize(reader);
        }
    }

    @Override
    public void renderByItem(ItemStack stack, float partialTicks) {
        Minecraft client = Minecraft.getMinecraft();
        TextureManager textures = client.getTextureManager();
        if (image != null) {
            textures.deleteTexture(TEXTURE);
            textures.loadTexture(TEXTURE, new DynamicTexture(image));
            image = null;
        }
        textures.bindTexture(TEXTURE);
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.ITEM);
        for (BakedQuad quad : model.getQuads(null, null, 0)) LightUtil.renderQuadColor(buffer, quad, 0xffffffff);
        tessellator.draw();

        if (stack.hasEffect()) Glint.render(client.getRenderItem(), model);
    }

    private static final class Glint {
        private static final java.lang.reflect.Method DRAW = ReflectionHelper.findMethod(RenderItem.class,
                "renderEffect", "func_191966_a", IBakedModel.class);

        static void render(RenderItem renderer, IBakedModel model) {
            try {
                DRAW.invoke(renderer, model);
            } catch (ReflectiveOperationException exception) {
                throw new IllegalStateException("Could not draw staff enchantment glint", exception);
            }
        }
    }
}
