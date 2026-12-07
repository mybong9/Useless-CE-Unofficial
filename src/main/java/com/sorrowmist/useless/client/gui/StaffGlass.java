package com.sorrowmist.useless.client.gui;

import com.sorrowmist.uselesscore.client.font.CoreFontSettings;
import com.sorrowmist.uselesscore.client.ui.UiDraw;
import com.sorrowmist.uselesscore.client.ui.UiTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/** Uses the exact glass renderer and palette of the wireless logistics interface. */
public final class StaffGlass {
    private StaffGlass() {}
    public static boolean aeStyle() { StaffUiPreferences.load(); return StaffUiPreferences.aeStyle; }
    public static void toggleStyle() {
        StaffUiPreferences.load(); StaffUiPreferences.aeStyle = !StaffUiPreferences.aeStyle; StaffUiPreferences.save();
    }
    public static Component styleLabel() {
        return Component.translatable(aeStyle() ? "gui.useless_mod.staff_ui.glass" : "gui.useless_mod.staff_ui.ae");
    }
    public static int textColor() { return aeStyle() ? OriginalAeStaffStyle.TEXT : UiTheme.DARK.text(); }
    public static int mutedColor() { return aeStyle() ? OriginalAeStaffStyle.MUTED : UiTheme.DARK.muted(); }
    public static void rounded(GuiGraphics g, int x, int y, int w, int h, int radius, int color) {
        UiDraw.rounded(g, x, y, w, h, aeStyle() ? 0 : radius, color);
    }
    public static void panel(GuiGraphics g, int x, int y, int w, int h) {
        if (aeStyle()) {
            OriginalAeStaffStyle.panel(g, x, y, w, h);
        } else UiDraw.glass(g, x, y, w, h, 12, UiTheme.DARK);
    }
    public static void card(GuiGraphics g, int x, int y, int w, int h) {
        if (aeStyle()) {
            OriginalAeStaffStyle.card(g, x, y, w, h);
        } else UiDraw.panel(g, x, y, w, h, 8, UiTheme.DARK.inset(), UiTheme.DARK.border());
    }

    static void drawLabel(GuiGraphics graphics, Font font, Component text,
                          int left, int top, int width, int height, int color, boolean centered) {
        if (width <= 0 || height <= 0) return;
        FormattedCharSequence line = text.getVisualOrderText();
        int textWidth = font.width(line);
        int lineHeight = (int) Math.ceil(font.lineHeight * Math.max(1.0F, CoreFontSettings.scale()));
        float scale = Math.min(1.0F, Math.min(width / (float) Math.max(1, textWidth), height / (float) lineHeight));
        if (scale == 1.0F) {
            int x = left + (centered ? (width - textWidth) / 2 : 0);
            graphics.drawString(font, line, x, top + (height - lineHeight + 1) / 2, color, false);
            return;
        }

        List<FormattedCharSequence> lines = List.of(line);
        int textHeight = lineHeight;
        if (textWidth > width && height >= font.lineHeight * 2) {
            // Split at a wider virtual width when the label is more than twice as wide as the button.
            List<FormattedCharSequence> wrapped = font.split(text, Math.max(width, (textWidth + 1) / 2));
            int longest = 1;
            for (FormattedCharSequence part : wrapped) longest = Math.max(longest, font.width(part));
            int wrappedHeight = wrapped.size() * (lineHeight + 1) - 1;
            float wrappedScale = Math.min(1.0F, Math.min(width / (float) longest, height / (float) wrappedHeight));
            if (wrapped.size() > 1 && wrappedScale > scale) {
                lines = wrapped;
                textHeight = wrappedHeight;
                scale = wrappedScale;
            }
        }

        graphics.pose().pushPose();
        graphics.pose().translate(left + (centered ? width / 2.0F : 0),
                top + (height - textHeight * scale) / 2.0F, 0);
        graphics.pose().scale(scale, scale, 1.0F);
        int y = 0;
        for (FormattedCharSequence part : lines) {
            graphics.drawString(font, part, centered ? -(font.width(part) + 1) / 2 : 0, y, color, false);
            y += lineHeight + 1;
        }
        graphics.pose().popPose();
    }

    public static void button(GuiGraphics g, int x, int y, int w, int h, boolean active, boolean hovered, boolean selected) {
        if (aeStyle()) {
            OriginalAeStaffStyle.button(g, x, y, w, h, active, hovered || selected);
            return;
        }
        var theme = UiTheme.DARK;
        float over = hovered && active ? 1 : 0, chosen = selected ? 1 : 0;
        int fill = UiDraw.mix(theme.surface(), theme.selected(), over * .3f + chosen * .7f);
        int edge = UiDraw.mix(theme.border(), theme.accent(), over * .45f + chosen * .55f);
        int bottom = UiDraw.mix(fill, 0xff000000, .06f);
        if (!active) { fill = UiDraw.alpha(fill, .45f); bottom = UiDraw.alpha(bottom, .45f); edge = UiDraw.alpha(edge, .5f); }
        UiDraw.gradient(g, x, y, w, h, Math.min(10, h * .5f), fill, bottom, edge, .65f,
                active ? 0x16000000 : 0, 1.6f);
    }
}
