package com.sorrowmist.useless.client;

import com.sorrowmist.useless.staff.ChainMiningShape;
import com.sorrowmist.useless.staff.StaffSettings;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.opengl.GL11;

final class ChainMiningOverlay {
    private static final int[][] FACES = {{0, 1, 2, 3}, {4, 5, 6, 7}, {0, 1, 5, 4},
            {3, 2, 6, 7}, {0, 3, 7, 4}, {1, 2, 6, 5}};
    private static NBTTagCompound view;
    private static final Set<BlockPos> blocks = new LinkedHashSet<>();

    private ChainMiningOverlay() {}

    static void renderHud(Minecraft mc, NBTTagCompound snapshot) {
        if (!ClientProxy.chainActive(mc)) return;
        ItemStack staff = StaffSettings.held(mc.player);
        boolean enhanced = StaffSettings.enabled(staff, StaffSettings.Option.TREE);
        boolean forced = StaffSettings.enabled(staff, StaffSettings.Option.FORCE_MINING);
        int accent = enhanced ? 0xff4dd0e1 : 0xff66bb6a;
        int count = aimingAtOrigin(mc, snapshot) ? snapshot.getInteger("chain_count") : 0;
        int maximum = snapshot.getInteger("chain_limit");
        String status = t("chain_mining_status", t(enhanced ? "status.enhanced" : "status.normal"));
        String forceLabel = t("force_mining_label");
        String forceValue = t(forced ? "force.enabled" : "force.disabled");
        String number = maximum > 0 ? t("mining_count_limit", count, maximum) : t("mining_count", count);
        ChainMiningShape selected = ChainMiningShape.byIndex(snapshot.getInteger("chain_shape"));
        String shape = t("shape_label", I18n.format(selected.label()), I18n.format(selected.label() + ".desc"));
        String hint = t("shape_hint");

        FontRenderer font = mc.fontRenderer;
        int width = 18;
        for (String line : new String[]{status, forceLabel + forceValue, number, shape, hint}) {
            width = Math.max(width, font.getStringWidth(line) + 18);
        }
        int line = font.FONT_HEIGHT, height = 12 + 5 * line + 17;
        Gui.drawRect(2, 2, width + 2, height + 2, 0x40000000);
        Gui.drawRect(0, 0, width, height, 0xb0202020);
        Gui.drawRect(0, 0, 3, height, accent);
        font.drawStringWithShadow(status, 9, 6, accent);
        int separator = 6 + line + 4;
        Gui.drawRect(3, separator, width, separator + 1, 0x40ffffff);
        int y = separator + 5;
        font.drawStringWithShadow(forceLabel, 9, y, 0xffffffff);
        font.drawStringWithShadow(forceValue, 9 + font.getStringWidth(forceLabel), y, forced ? 0xffff7043 : 0xff9e9e9e);
        font.drawStringWithShadow(number, 9, y + line + 4, 0xffffffff);
        font.drawStringWithShadow(shape, 9, y + (line + 4) * 2, 0xffffffff);
        font.drawStringWithShadow(hint, 9, y + (line + 4) * 3, 0xff9e9e9e);
    }

    static void renderPreview(Minecraft mc, Vec3d camera) {
        NBTTagCompound snapshot = ClientProxy.snapshot;
        if (!ClientProxy.chainActive(mc) || !aimingAtOrigin(mc, snapshot)) return;
        if (view != snapshot) {
            view = snapshot;
            blocks.clear();
            int[] preview = snapshot.getIntArray("chain_preview");
            for (int i = 0; i + 2 < preview.length; i += 3) {
                blocks.add(new BlockPos(preview[i], preview[i + 1], preview[i + 2]));
            }
        }
        BlockPos origin = mc.objectMouseOver.getBlockPos();
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buf = tessellator.getBuffer();
        GlStateManager.glLineWidth(2.5F);
        buf.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        for (BlockPos pos : blocks) {
            if (pos.distanceSqToCenter(camera.x, camera.y, camera.z) > 128 * 128) continue;
            Vec3d[] corners = StaffWorldOverlay.corners(new AxisAlignedBB(pos).grow(0.0025));
            long edges = 0;
            for (EnumFacing face : EnumFacing.values()) {
                BlockPos neighbor = pos.offset(face);
                if (neighbor.equals(origin) || blocks.contains(neighbor)) continue;
                edges = drawFace(buf, corners, face.getIndex(), 0xd959d9ff, edges);
            }
        }
        Vec3d[] corners = StaffWorldOverlay.corners(new AxisAlignedBB(origin).grow(0.0025));
        long edges = 0;
        for (int face = 0; face < FACES.length; face++) edges = drawFace(buf, corners, face, 0xf2ffc740, edges);
        tessellator.draw();
        GlStateManager.glLineWidth(1);
    }

    private static long drawFace(BufferBuilder buf, Vec3d[] points, int face, int color, long drawn) {
        int[] corners = FACES[face];
        for (int i = 0; i < corners.length; i++) {
            int a = corners[i], b = corners[(i + 1) % corners.length];
            long edge = 1L << (8 * Math.min(a, b) + Math.max(a, b));
            if ((drawn & edge) != 0) continue;
            drawn |= edge;
            StaffWorldOverlay.vertex(buf, points[a], color);
            StaffWorldOverlay.vertex(buf, points[b], color);
        }
        return drawn;
    }

    private static boolean aimingAtOrigin(Minecraft mc, NBTTagCompound snapshot) {
        return snapshot.hasKey("chain_origin") && mc.objectMouseOver != null
                && mc.objectMouseOver.typeOfHit == RayTraceResult.Type.BLOCK
                && mc.objectMouseOver.getBlockPos().toLong() == snapshot.getLong("chain_origin");
    }

    private static String t(String key, Object... args) { return I18n.format("gui.useless_mod." + key, args); }
}
