package com.sorrowmist.useless.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Dark glass button matching the multiblock machine interfaces. */
class DarkButton extends PressableAE2Button {
    static final int LABEL_INSET = 5;

    DarkButton(int x, int y, int width, int height, Component text, OnPress onPress) {
        super(x, y, width, height, text, onPress);
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        boolean aeStyle = StaffGlass.aeStyle();
        boolean pressed = isVisuallyPressed();
        StaffGlass.button(graphics, getX(), getY(), getWidth(), getHeight(), active,
                aeStyle ? pressed : isHoveredOrFocused(), false);
        int textOffset = aeStyle ? OriginalAeStaffStyle.buttonTextOffset(active, pressed) : 0;
        int color = aeStyle ? OriginalAeStaffStyle.buttonTextColor(active, pressed)
                : active ? StaffGlass.textColor() : StaffGlass.mutedColor();
        StaffGlass.drawLabel(graphics, Minecraft.getInstance().font, getMessage(),
                getX() + LABEL_INSET, getY() + 1 + textOffset,
                getWidth() - LABEL_INSET * 2, getHeight() - 2, color, true);
    }
    /** Uses the native GUI batch so buttons do not change the active shader. */
    static void rounded(GuiGraphics graphics, int x, int y, int w, int h, int radius, int color) {
        if (w <= 0 || h <= 0) return;
        int r = Math.max(0, Math.min(radius, Math.min(w, h) / 2));
        graphics.fill(x, y + r, x + w, y + h - r, color);
        for (int row = 0; row < r; row++) {
            double dy = r - row - 0.5;
            int inset = (int) Math.ceil(r - Math.sqrt(r * r - dy * dy));
            graphics.fill(x + inset, y + row, x + w - inset, y + row + 1, color);
            graphics.fill(x + inset, y + h - row - 1, x + w - inset, y + h - row, color);
        }
    }

}
