package com.sorrowmist.useless.client;

import com.sorrowmist.useless.staff.StaffAcceleration;
import com.sorrowmist.useless.staff.StaffSettings;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.opengl.GL11;

import static com.sorrowmist.useless.staff.StaffSettings.Option.*;

final class StaffWorldOverlay {
    private static final int[][] EDGES = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6},
            {6, 7}, {7, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
    private static final int GOLD = 0xffffa60d;
    private static final int CYAN = 0xff33d9ff;

    private StaffWorldOverlay() {}

    static void render(Minecraft mc, NBTTagCompound snapshot, float partialTicks) {
        Entity view = mc.getRenderViewEntity();
        if (view == null) return;
        Vec3d camera = interpolated(view, partialTicks);
        Vec3d eye = camera.add(0, view.getEyeHeight(), 0);
        ItemStack staff = StaffSettings.held(mc.player);
        boolean holding = !staff.isEmpty();
        boolean accelerate = holding && StaffSettings.enabled(staff, ACCELERATE);
        long now = mc.world.getTotalWorldTime();
        GlStateManager.pushMatrix();
        GlStateManager.translate(-camera.x, -camera.y, -camera.z);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.depthMask(false);
        GlStateManager.disableCull();
        GlStateManager.disableTexture2D();
        if (accelerate) {
            boolean seeThrough = (snapshot.getInteger("flags") & 64) != 0;
            if (seeThrough) GlStateManager.disableDepth();
            if (mc.objectMouseOver != null && mc.objectMouseOver.entityHit instanceof EntityAgeable) {
                thickOutline(mc.objectMouseOver.entityHit.getEntityBoundingBox().grow(0.05), eye, now, 0xe600ff66);
            }
            for (NBTTagCompound marker : markers(snapshot, "blocks")) {
                BlockPos pos = BlockPos.fromLong(marker.getLong("pos"));
                if (!marker.getBoolean("base_mode") && mc.world.isBlockLoaded(pos) && !mc.world.isAirBlock(pos)) {
                    thickOutline(new AxisAlignedBB(pos), eye, now, marker.getBoolean("idle") ? 0xe6ffa60d : 0);
                }
            }
            if (seeThrough) GlStateManager.enableDepth();
        }
        if (holding && StaffSettings.enabled(staff, RANGE)) {
            for (NBTTagCompound marker : markers(snapshot, "areas")) {
                BlockPos center = BlockPos.fromLong(marker.getLong("center"));
                if (center.distanceSqToCenter(camera.x, camera.y, camera.z) > 128 * 128) continue;
                thickOutline(new AxisAlignedBB(center).grow(marker.getInteger("radius") + 0.005,
                        marker.getInteger("radius_y") + 0.005, marker.getInteger("radius_z") + 0.005), eye, now, 0xb347d9a8);
            }
        }
        if (holding && StaffSettings.enabled(staff, AE_CONNECT)) {
            for (NBTTagCompound marker : markers(snapshot, "ae_links")) {
                outline(BlockPos.fromLong(marker.getLong("pos")), marker.getBoolean("access") ? 0xf2ffd14d : 0xe659c7ff);
            }
        }
        if (holding && StaffSettings.enabled(staff, LOGISTICS)) {
            for (NBTTagCompound marker : markers(snapshot, "logistics_links")) {
                int flow = marker.getInteger("flow");
                outline(BlockPos.fromLong(marker.getLong("pos")), flow == 2 ? 0xf2ff8c26 : flow == 1 ? 0xf259b8ff : 0xf273737a);
            }
        }
        ChainMiningOverlay.renderPreview(mc, camera);
        GlStateManager.enableTexture2D();
        for (NBTTagCompound marker : markers(snapshot, "blocks")) {
            BlockPos pos = BlockPos.fromLong(marker.getLong("pos"));
            if (!mc.world.isBlockLoaded(pos) || mc.world.isAirBlock(pos)) continue;
            double offset = marker.getBoolean("base_mode") ? 0.506 : 0.516;
            GlStateManager.pushMatrix();
            GlStateManager.translate(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
            for (EnumFacing face : EnumFacing.values()) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(face.getXOffset() * offset, face.getYOffset() * offset, face.getZOffset() * offset);
                if (face.getAxis() == EnumFacing.Axis.Y) GlStateManager.rotate(-90 * face.getYOffset(), 1, 0, 0);
                else GlStateManager.rotate(-face.getHorizontalAngle(), 0, 1, 0);
                label(mc, marker, false);
                GlStateManager.popMatrix();
            }
            GlStateManager.popMatrix();
        }
        for (NBTTagCompound marker : markers(snapshot, "entities")) {
            Entity target = mc.world.getEntityByID(marker.getInteger("entity"));
            if (target == null) continue;
            Vec3d pos = interpolated(target, partialTicks);
            GlStateManager.pushMatrix();
            GlStateManager.translate(pos.x, pos.y + target.height + 0.28, pos.z);
            GlStateManager.rotate(-mc.getRenderManager().playerViewY, 0, 1, 0);
            GlStateManager.rotate(mc.getRenderManager().playerViewX * (mc.gameSettings.thirdPersonView == 2 ? -1 : 1), 1, 0, 0);
            label(mc, marker, true);
            GlStateManager.popMatrix();
        }
        GlStateManager.enableCull();
        GlStateManager.depthMask(true);
        GlStateManager.disableBlend();
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.popMatrix();
    }

    static void renderHud(Minecraft mc, ScaledResolution resolution, NBTTagCompound snapshot, float partialTicks) {
        int width = resolution.getScaledWidth(), height = resolution.getScaledHeight();
        ItemStack staff = StaffSettings.held(mc.player);
        if (StaffSettings.isStaff(staff) && StaffSettings.enabled(staff, RANGE_MARK)) {
            boolean sleep = StaffSettings.enabled(staff, RANGE_SLEEP_LIST);
            boolean whitelist = StaffSettings.enabled(staff, sleep ? RANGE_SLEEP_INVERT : RANGE_INVERT);
            String kind = (sleep ? "sleep_" : "acceleration_") + (whitelist ? "whitelist" : "blacklist");
            centered(mc, width / 2, Math.max(8, height - 92),
                    I18n.format("gui.useless_stretcher.range.marking_status", I18n.format("gui.useless_stretcher.range." + kind)),
                    whitelist ? 0x62e795 : 0xf06a7a);
        }
        int speed = snapshot.getInteger("sky");
        if (speed <= 0) return;
        int time = ClientProxy.remainingTicks(mc, snapshot.getInteger("sky_time"));
        double angle = mc.world.getCelestialAngleRadians(partialTicks);
        Vec3d sun = new Vec3d(-Math.sin(angle), Math.cos(angle), 0);
        Entity camera = mc.getRenderViewEntity();
        Vec3d forward = camera == null ? mc.player.getLookVec() : camera.getLook(partialTicks);
        if (mc.gameSettings.thirdPersonView == 2) forward = forward.scale(-1);
        if (sun.dotProduct(forward) <= 0.02) sun = sun.scale(-1);
        double z = sun.dotProduct(forward);
        int x = width / 2, y = 10;
        if (z > 0.02) {
            Vec3d side = forward.crossProduct(new Vec3d(0, 1, 0)).normalize();
            Vec3d up = side.crossProduct(forward).normalize();
            double scale = height * 0.5 / Math.tan(Math.toRadians(35));
            int sx = x + (int) Math.round(sun.dotProduct(side) * scale / z);
            int sy = height / 2 - (int) Math.round(sun.dotProduct(up) * scale / z);
            if (sx >= 0 && sx < width && sy >= 0 && sy < height) {
                x = MathHelper.clamp(sx, 86, Math.max(86, width - 86));
                y = Math.max(2, sy - 26);
            }
        }
        int left = x - 84;
        Gui.drawRect(left - 1, y - 1, left + 169, y + 9, 0xffffffff);
        Gui.drawRect(left, y, left + 168, y + 8, 0xcc101010);
        Gui.drawRect(left, y, left + (int) (168 * fraction(time)), y + 8, time < 0 ? 0xffffb300 : 0xff64d8ff);
        centered(mc, x, y + 10, "时间加速 x" + speed + (time < 0 ? " ∞" : " · " + time / 20 + "s"), 0xffffff);
    }

    private static void centered(Minecraft mc, int x, int y, String label, int color) {
        mc.fontRenderer.drawStringWithShadow(label, x - mc.fontRenderer.getStringWidth(label) / 2, y, color);
    }

    private static void label(Minecraft mc, NBTTagCompound marker, boolean entity) {
        int time = ClientProxy.remainingTicks(mc, marker.getInteger("time"));
        if (marker.getBoolean("base_mode")) {
            GlStateManager.scale(entity ? -0.02 : 0.02, -0.02, 0.02);
            labelLine(mc, String.format(Locale.ROOT, "x%.1f", (float) marker.getInteger("speed")), entity ? -14 : -4, 0xffffffff);
            labelLine(mc, time < 0 ? "∞" : String.format(Locale.ROOT, "%.2fs", time / 20.0F), 6, 0xffd0d0d0);
            return;
        }
        String value = "x" + marker.getInteger("speed") + (time < 0 ? " ∞" : "");
        float scale = entity ? 0.018F : 0.02F;
        GlStateManager.scale(entity ? -scale : scale, -scale, scale);
        labelLine(mc, value, 0, 0xffffffff);
        GlStateManager.disableTexture2D();
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buf = tessellator.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        float split = -18 + 36 * fraction(time);
        if (split < 18) quad(buf, split, 18, 0, 0xf22e2e2e);
        if (split > -18) quad(buf, -18, split, 0.01, time < 0 ? GOLD : CYAN);
        tessellator.draw();
        GlStateManager.enableTexture2D();
    }

    private static void labelLine(Minecraft mc, String text, int y, int color) {
        mc.fontRenderer.drawString(text, -mc.fontRenderer.getStringWidth(text) / 2, y, color);
    }

    private static float fraction(int time) {
        return time < 0 ? 1 : MathHelper.clamp(time / (float) StaffAcceleration.DURATION, 0, 1);
    }

    private static void quad(BufferBuilder buf, double left, double right, double z, int color) {
        vertex(buf, left, 11, z, color);
        vertex(buf, right, 11, z, color);
        vertex(buf, right, 14, z, color);
        vertex(buf, left, 14, z, color);
    }

    private static void outline(BlockPos pos, int color) {
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buf = tessellator.getBuffer();
        Vec3d[] points = corners(new AxisAlignedBB(pos).grow(0.0025));
        GlStateManager.glLineWidth(2.5F);
        buf.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        for (int[] edge : EDGES) {
            vertex(buf, points[edge[0]], color);
            vertex(buf, points[edge[1]], color);
        }
        tessellator.draw();
        GlStateManager.glLineWidth(1);
    }

    private static void thickOutline(AxisAlignedBB box, Vec3d eye, long tick, int color) {
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buf = tessellator.getBuffer();
        Vec3d[] points = corners(box);
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < EDGES.length; i++) {
            Vec3d from = points[EDGES[i][0]], to = points[EDGES[i][1]];
            Vec3d line = to.subtract(from);
            Vec3d side = line.crossProduct(eye.subtract(from.add(to).scale(0.5)));
            if (side.lengthSquared() < 1.0e-8) side = line.crossProduct(new Vec3d(0, 1, 0));
            if (side.lengthSquared() < 1.0e-8) side = line.crossProduct(new Vec3d(0, 0, 1));
            side = side.normalize().scale(0.0175);
            int tint = color != 0 ? color : 0xe6000000 | MathHelper.hsvToRGB(Math.floorMod(tick * 2 + i * 6, 72) / 72F, 0.9F, 1);
            vertex(buf, from.add(side), tint);
            vertex(buf, to.add(side), tint);
            vertex(buf, to.subtract(side), tint);
            vertex(buf, from.subtract(side), tint);
        }
        tessellator.draw();
    }

    static Vec3d[] corners(AxisAlignedBB box) {
        return new Vec3d[]{new Vec3d(box.minX, box.minY, box.minZ), new Vec3d(box.maxX, box.minY, box.minZ),
                new Vec3d(box.maxX, box.minY, box.maxZ), new Vec3d(box.minX, box.minY, box.maxZ),
                new Vec3d(box.minX, box.maxY, box.minZ), new Vec3d(box.maxX, box.maxY, box.minZ),
                new Vec3d(box.maxX, box.maxY, box.maxZ), new Vec3d(box.minX, box.maxY, box.maxZ)};
    }

    static void vertex(BufferBuilder buf, Vec3d point, int color) { vertex(buf, point.x, point.y, point.z, color); }

    private static void vertex(BufferBuilder buf, double x, double y, double z, int color) {
        buf.pos(x, y, z).color(color >> 16 & 255, color >> 8 & 255, color & 255, color >>> 24).endVertex();
    }

    private static Vec3d interpolated(Entity e, float delta) {
        return new Vec3d(e.lastTickPosX + (e.posX - e.lastTickPosX) * delta,
                e.lastTickPosY + (e.posY - e.lastTickPosY) * delta, e.lastTickPosZ + (e.posZ - e.lastTickPosZ) * delta);
    }

    private static Iterable<NBTTagCompound> markers(NBTTagCompound snapshot, String key) {
        NBTTagList list = snapshot.getTagList(key, 10);
        return () -> new java.util.Iterator<NBTTagCompound>() {
            private int index;
            @Override public boolean hasNext() { return index < list.tagCount(); }
            @Override public NBTTagCompound next() { return list.getCompoundTagAt(index++); }
        };
    }
}
