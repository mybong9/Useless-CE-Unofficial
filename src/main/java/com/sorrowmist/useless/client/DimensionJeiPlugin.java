package com.sorrowmist.useless.client;

import com.sorrowmist.useless.world.dimension.DimensionGenerationConfig;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.IModRegistry;
import mezz.jei.api.JEIPlugin;
import mezz.jei.api.gui.IGhostIngredientHandler;
import mezz.jei.api.gui.IGuiProperties;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.ItemStack;

@JEIPlugin
public final class DimensionJeiPlugin implements IModPlugin {
    @Override
    public void register(IModRegistry registry) {
        registry.addGuiScreenHandler(DimensionScreen.class, screen -> new PanelProperties(screen));
        registry.addGhostIngredientHandler(DimensionScreen.class, new MaterialHandler());
    }

    private static final class MaterialHandler implements IGhostIngredientHandler<DimensionScreen> {
        @Override
        public <I> List<Target<I>> getTargets(DimensionScreen screen, I ingredient, boolean doStart) {
            if (!(ingredient instanceof ItemStack)) return Collections.emptyList();
            String material = DimensionScreen.blockMaterialId((ItemStack) ingredient);
            if (material == null || DimensionGenerationConfig.parseMaterial(material) == null) {
                return Collections.emptyList();
            }
            List<Target<I>> targets = new ArrayList<>();
            for (int index = 0; index < screen.materialSlotCount(); index++) {
                Rectangle area = screen.materialSlotBounds(index);
                if (area == null) continue;
                final int slot = index;
                targets.add(new Target<I>() {
                    @Override public Rectangle getArea() { return area; }
                    @Override public void accept(I item) {
                        if (item instanceof ItemStack) screen.acceptMaterial(slot, (ItemStack) item);
                    }
                });
            }
            return targets;
        }

        @Override public void onComplete() {}
    }

    private static final class PanelProperties implements IGuiProperties {
        private final Rectangle bounds;
        private final GuiScreen screen;

        private PanelProperties(DimensionScreen screen) {
            this.screen = screen;
            this.bounds = screen.panelBounds();
        }

        @Override public Class<? extends GuiScreen> getGuiClass() { return DimensionScreen.class; }
        @Override public int getGuiLeft() { return bounds.x; }
        @Override public int getGuiTop() { return bounds.y; }
        @Override public int getGuiXSize() { return bounds.width; }
        @Override public int getGuiYSize() { return bounds.height; }
        @Override public int getScreenWidth() { return screen.width; }
        @Override public int getScreenHeight() { return screen.height; }
    }
}
