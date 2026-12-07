package com.sorrowmist.useless.client;

import com.sorrowmist.useless.ModContent;
import com.sorrowmist.useless.UselessMod;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

final class StaffUi {
    static final int AE_PANEL = 0xffcbccd4;
    static final int AE_HIGHLIGHT = 0xfff2f2f2;
    static final int AE_SLOT = 0xffadb0c4;
    static final int AE_SLOT_SHADOW = 0xff9a9fb4;
    static final int AE_TEXT = 0xff413f54;
    static final int AE_MUTED = 0xff878fa5;
    static final int AE_SUBTLE = 0xff6d7287;
    static final int TEXT = 0xffedf3fa;
    static final int MUTED = 0xffbbc7d3;
    static final int BORDER = 0x709caab9;
    static final int ACCENT = 0xff3299ff;
    private static final int SURFACE = 0x426f7982;
    private static final int SELECTED = 0x70417eac;
    private static final int INSET = 0x30202a33;
    private static final Map<String, Integer> UNIFORMS = new HashMap<>();
    private static int program;
    private static int scene;
    private static int sceneWidth;
    private static int sceneHeight;
    private static boolean glassReady;
    private static GuiMainMenu panorama;
    private static Method drawPanorama;

    private StaffUi() {}

    static boolean ae() { return StaffUiState.get().aeStyle; }
    static int text() { return ae() ? AE_TEXT : TEXT; }
    static int muted() { return ae() ? AE_MUTED : MUTED; }
    static String styleLabel() { return I18n.format(ae() ? "gui.useless_mod.staff_ui.glass" : "gui.useless_mod.staff_ui.ae"); }

    static void backdrop(int width, int height, boolean darkenAe) {
        glassReady = false;
        if (ae()) {
            if (darkenAe) Gui.drawRect(0, 0, width, height, 0x33000000);
            return;
        }
        captureScene();
    }

    static void configBackground(int width, int height, float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null) {
            try {
                if (panorama == null) {
                    drawPanorama = ReflectionHelper.findMethod(GuiMainMenu.class, "renderSkybox", "func_73971_c",
                            int.class, int.class, float.class);
                    panorama = new GuiMainMenu();
                    panorama.setWorldAndResolution(mc, width, height);
                } else if (panorama.width != width || panorama.height != height) {
                    panorama.setWorldAndResolution(mc, width, height);
                }
                drawPanorama.invoke(panorama, 0, 0, partialTicks);
                panorama.updateScreen();
            } catch (ReflectiveOperationException | RuntimeException exception) {
                Gui.drawRect(0, 0, width, height, 0xff252931);
                return;
            }
        }
        captureScene();
        if (glassReady) shape(0, 0, width, height, 0, 0x18343b49, 0x18343b49, 0, 0, 0, 0, true);
    }

    private static void captureScene() {
        glassReady = false;
        if (!available()) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.displayWidth <= 0 || mc.displayHeight <= 0) return;
        int previousTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        if (scene == 0) scene = GlStateManager.generateTexture();
        GlStateManager.bindTexture(scene);
        if (sceneWidth != mc.displayWidth || sceneHeight != mc.displayHeight) {
            sceneWidth = mc.displayWidth;
            sceneHeight = mc.displayHeight;
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, sceneWidth, sceneHeight,
                    0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (java.nio.ByteBuffer) null);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
        }
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, sceneWidth, sceneHeight);
        GlStateManager.bindTexture(previousTexture);
        glassReady = true;
    }

    static void panel(int x, int y, int width, int height) {
        if (ae()) aePanel(x, y, width, height);
        else shape(x, y, width, height, 12, 0x963a424e, 0x9c242c35, BORDER, 0.65F, 0x60060c16, 5F, true);
    }

    static void card(int x, int y, int width, int height) {
        if (ae()) aeCard(x, y, width, height);
        else shape(x, y, width, height, 8, INSET, mix(INSET, 0xff000000, 0.045F), BORDER, 0.6F, 0x18000000, 1.2F, false);
    }

    static void round(int x, int y, int width, int height, int radius, int color) {
        shape(x, y, width, height, radius, color, color, 0, 0, 0, 0, false);
    }

    static void aePanel(int x, int y, int width, int height) {
        texture("background", x, y, width, height, 256, 256, 4, true);
    }

    static void aeCard(int x, int y, int width, int height) {
        Gui.drawRect(x, y, x + width, y + height, AE_HIGHLIGHT);
        Gui.drawRect(x + 1, y + 1, x + width - 1, y + height - 1, AE_PANEL);
    }

    static void aeSlot(int x, int y) {
        Gui.drawRect(x, y, x + 16, y + 16, AE_SLOT);
        Gui.drawRect(x, y, x + 16, y + 1, AE_SLOT_SHADOW);
    }

    private static void shape(int x, int y, int width, int height, float radius, int top, int bottom,
                              int edge, float border, int shadow, float softness, boolean glass) {
        if (width <= 0 || height <= 0) return;
        if (!available()) {
            fallback(x, y, width, height, Math.round(radius), border > 0 ? edge : top);
            if (border > 0) fallback(x + 1, y + 1, width - 2, height - 2, Math.round(radius), top);
            return;
        }
        int restoreProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int restoreTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int pad = (int) Math.ceil(softness * 2 + 2);
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GL20.glUseProgram(program);
        try {
            GL20.glUniform2f(uniform("Size"), width, height);
            GL20.glUniform2f(uniform("FramebufferSize"), sceneWidth, sceneHeight);
            GL20.glUniform1f(uniform("Radius"), Math.min(radius, Math.min(width, height) / 2.0F));
            GL20.glUniform1f(uniform("Border"), border);
            GL20.glUniform1f(uniform("Softness"), softness);
            GL20.glUniform1f(uniform("Glass"), glass && glassReady ? 1 : 0);
            color("TopColor", top);
            color("BottomColor", bottom);
            color("EdgeColor", edge);
            color("ShadowColor", shadow);
            if (glass && glassReady) {
                GL20.glUniform1i(uniform("Sampler0"), 0);
                GlStateManager.bindTexture(scene);
            }
            Tessellator tessellator = Tessellator.getInstance();
            BufferBuilder buffer = tessellator.getBuffer();
            buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
            buffer.pos(x - pad, y + height + pad, 0).tex(-pad, height + pad).endVertex();
            buffer.pos(x + width + pad, y + height + pad, 0).tex(width + pad, height + pad).endVertex();
            buffer.pos(x + width + pad, y - pad, 0).tex(width + pad, -pad).endVertex();
            buffer.pos(x - pad, y - pad, 0).tex(-pad, -pad).endVertex();
            tessellator.draw();
        } finally {
            GL20.glUseProgram(restoreProgram);
            GlStateManager.bindTexture(restoreTexture);
            GlStateManager.enableAlpha();
            GlStateManager.disableBlend();
        }
    }

    private static int uniform(String name) {
        return UNIFORMS.computeIfAbsent(name, k -> GL20.glGetUniformLocation(program, k));
    }

    private static void color(String name, int color) {
        GL20.glUniform4f(uniform(name), ((color >> 16) & 255) / 255.0F, ((color >> 8) & 255) / 255.0F,
                (color & 255) / 255.0F, (color >>> 24) / 255.0F);
    }

    private static boolean available() {
        if (program == 0) {
            program = -1;
            if (OpenGlHelper.shadersSupported) {
                int vertex = 0;
                int fragment = 0;
                int compiled = 0;
                try {
                    vertex = compile(GL20.GL_VERTEX_SHADER, "ui_shape.vsh");
                    fragment = compile(GL20.GL_FRAGMENT_SHADER, "ui_shape.fsh");
                    compiled = GL20.glCreateProgram();
                    GL20.glAttachShader(compiled, vertex);
                    GL20.glAttachShader(compiled, fragment);
                    GL20.glLinkProgram(compiled);
                    if (GL20.glGetProgrami(compiled, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
                        throw new IOException(GL20.glGetProgramInfoLog(compiled, 4096));
                    }
                    program = compiled;
                } catch (IOException | RuntimeException exception) {
                    if (compiled != 0) GL20.glDeleteProgram(compiled);
                    UselessMod.LOG.warn("Could not initialize the staff glass shader", exception);
                } finally {
                    if (vertex != 0) GL20.glDeleteShader(vertex);
                    if (fragment != 0) GL20.glDeleteShader(fragment);
                }
            }
        }
        return program > 0;
    }

    private static int compile(int type, String file) throws IOException {
        ResourceLocation path = ModContent.id("shaders/" + file);
        String source;
        try (net.minecraft.client.resources.IResource resource = Minecraft.getMinecraft().getResourceManager().getResource(path);
             InputStream input = resource.getInputStream()) {
            source = org.apache.commons.io.IOUtils.toString(input, java.nio.charset.StandardCharsets.UTF_8);
        }
        int shader = GL20.glCreateShader(type);
        GL20.glShaderSource(shader, source);
        GL20.glCompileShader(shader);
        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            String error = GL20.glGetShaderInfoLog(shader, 4096);
            GL20.glDeleteShader(shader);
            throw new IOException(error);
        }
        return shader;
    }

    private static void fallback(int x, int y, int w, int h, int radius, int color) {
        if (w <= 0 || h <= 0) return;
        int r = Math.max(0, Math.min(radius, Math.min(w, h) / 2));
        Gui.drawRect(x, y + r, x + w, y + h - r, color);
        for (int row = 0; row < r; row++) {
            double dy = r - row - 0.5;
            int inset = (int) Math.ceil(r - Math.sqrt(r * r - dy * dy));
            Gui.drawRect(x + inset, y + row, x + w - inset, y + row + 1, color);
            Gui.drawRect(x + inset, y + h - row - 1, x + w - inset, y + h - row, color);
        }
    }

    static void scissor(int x, int y, int width, int height) {
        Minecraft mc = Minecraft.getMinecraft();
        int factor = new ScaledResolution(mc).getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(Math.max(0, x * factor), Math.max(0, mc.displayHeight - (y + height) * factor),
                Math.max(0, width * factor), Math.max(0, height * factor));
    }

    static void endScissor() { GL11.glDisable(GL11.GL_SCISSOR_TEST); }

    private static void texture(String name, int x, int y, int w, int h, int sourceW, int sourceH, int corner, boolean repeat) {
        if (w <= 0 || h <= 0) return;
        Minecraft.getMinecraft().getTextureManager().bindTexture(ModContent.id("textures/gui/staff_ae/" + name + ".png"));
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.enableBlend();
        int bx = Math.min(corner, w / 2), by = Math.min(corner, h / 2);
        int[] dw = {bx, w - bx * 2, bx}, dh = {by, h - by * 2, by};
        int[] sx = {0, bx, sourceW - bx}, sy = {0, by, sourceH - by};
        int[] sw = {bx, sourceW - bx * 2, bx}, sh = {by, sourceH - by * 2, by};
        for (int row = 0, dy = y; row < 3; dy += dh[row++]) {
            for (int col = 0, dx = x; col < 3; dx += dw[col++]) {
                if (dw[col] <= 0 || dh[row] <= 0) continue;
                int stepX = repeat ? sw[col] : dw[col];
                int stepY = repeat ? sh[row] : dh[row];
                for (int ty = 0; ty < dh[row]; ty += stepY) {
                    for (int tx = 0; tx < dw[col]; tx += stepX) {
                        int width = Math.min(stepX, dw[col] - tx), height = Math.min(stepY, dh[row] - ty);
                        Gui.drawScaledCustomSizeModalRect(dx + tx, dy + ty, sx[col], sy[row], repeat ? width : sw[col],
                                repeat ? height : sh[row], width, height, sourceW, sourceH);
                    }
                }
            }
        }
        GlStateManager.disableBlend();
    }

    private static int mix(int from, int to, float fraction) {
        int out = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            out |= Math.round(((from >>> shift) & 255) * (1 - fraction) + ((to >>> shift) & 255) * fraction) << shift;
        }
        return out;
    }

    private static int alpha(int color, float opacity) {
        return Math.round((color >>> 24) * opacity) << 24 | color & 0xffffff;
    }

    static String clip(FontRenderer font, String value, int maxWidth) {
        if (font.getStringWidth(value) <= maxWidth) return value;
        return font.trimStringToWidth(value, Math.max(0, maxWidth - font.getStringWidth("…"))) + "…";
    }

    static class Button extends GuiButton {
        boolean selected;
        private final boolean alwaysAe;

        Button(int id, int x, int y, int w, int h, String label) {
            this(id, x, y, w, h, label, false);
        }

        Button(int id, int x, int y, int w, int h, String label, boolean alwaysAe) {
            super(id, x, y, w, h, label);
            this.alwaysAe = alwaysAe;
        }

        boolean isHovered() { return hovered; }

        @Override
        public void drawButton(Minecraft mc, int mx, int my, float partialTicks) {
            if (!visible) return;
            hovered = mx >= x && mx < x + width && my >= y && my < y + height;
            boolean ae = alwaysAe || ae();
            boolean hot = hovered && enabled;
            if (ae) {
                texture(!enabled ? "button_disabled" : hot || selected ? "button_highlighted" : "button",
                        x, y, width, height, 200, 20, 3, false);
            } else {
                int fill = mix(SURFACE, SELECTED, (hot ? 0.3F : 0) + (selected ? 0.7F : 0));
                int edge = mix(BORDER, ACCENT, (hot ? 0.45F : 0) + (selected ? 0.55F : 0));
                if (!enabled) {
                    fill = alpha(fill, 0.45F);
                    edge = alpha(edge, 0.5F);
                }
                shape(x, y, width, height, Math.min(10, height / 2.0F), fill,
                        mix(fill, 0xff000000, 0.06F), edge, 0.65F, enabled ? 0x16000000 : 0, 1.6F, false);
            }
            FontRenderer font = mc.fontRenderer;
            String label = clip(font, displayString, width - 5);
            int color = ae ? (!enabled ? AE_TEXT : hot || selected ? 0xff517497 : AE_HIGHLIGHT) : enabled ? TEXT : MUTED;
            int lift = ae ? !enabled ? 1 : hot || selected ? 0 : -1 : 0;
            font.drawString(label, x + (width - font.getStringWidth(label)) / 2, y + (height - 8) / 2 + lift, color);
        }
    }
}
