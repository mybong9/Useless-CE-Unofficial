package com.sorrowmist.useless.client;

import com.sorrowmist.useless.network.ModNetwork;
import com.sorrowmist.useless.world.dimension.DimensionGenerationConfig;
import com.sorrowmist.useless.world.dimension.PlatformType;
import java.awt.Rectangle;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumHand;
import org.lwjgl.input.Keyboard;

final class DimensionScreen extends GuiScreen {
    private static final int PANEL_W = 420, PANEL_H = 346;
    private static final int[] MATERIAL_Y = {34, 52, 70, 100, 118, 148, 165, 182, 212};
    private static final String[] MATERIAL_LABELS = {"border_block", "fill_block", "center_block",
            "boundary_alternate_1", "boundary_alternate_2", "road_surface", "road_edge", "road_center_marking", "center_marker"};
    private final PlatformType type;
    private final boolean canTeleport;
    private final Map<String, GuiTextField> numbers = new LinkedHashMap<>();
    private final Map<GuiButton, Runnable> actions = new LinkedHashMap<>();
    private NBTTagCompound values;
    private ItemStack picked = ItemStack.EMPTY;
    private GuiTextField blockId;
    private String editingBlock;
    private String status = "";
    private DimensionPreview preview;
    private NBTTagCompound pendingImport;
    private boolean submitted;
    private float scale, originX, originY;

    DimensionScreen(PlatformType type, NBTTagCompound values, boolean canTeleport) {
        this.type = type;
        this.values = values;
        this.canTeleport = canTeleport;
    }

    static String t(String key, Object... args) {
        return I18n.format("gui.useless_mod.dimension_config." + key, args);
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        scale = Math.min(1.0F, Math.min(Math.max(1, width - 8) / (float) PANEL_W,
                Math.max(1, height - 8) / (float) PANEL_H));
        originX = (width - PANEL_W * scale) / 2;
        originY = (height - PANEL_H * scale) / 2;
        layout();
    }

    private void layout() {
        buttonList.clear();
        actions.clear();
        numbers.clear();
        if (preview != null) {
            add(170, 312, 80, 18, t("preview.close"), this::closePreview);
            return;
        }
        if (pendingImport != null) {
            add(120, 178, 84, 18, t("confirm"), () -> { values = pendingImport; pendingImport = null; layout(); });
            add(216, 178, 84, 18, t("cancel_import"), () -> { pendingImport = null; layout(); });
            return;
        }
        if (editingBlock != null) {
            blockId = new GuiTextField(90, fontRenderer, 93, 151, 234, 17);
            blockId.setMaxStringLength(128);
            blockId.setText(values.getString(editingBlock));
            blockId.setFocused(true);
            add(120, 178, 84, 18, t("apply"), this::setBlockId);
            add(216, 178, 84, 18, t("cancel"), () -> { editingBlock = null; layout(); });
            return;
        }
        number("platform_layers", 106, 36, 1, 253);
        number("platform_start_y", 178, 36, 0, 251);
        add(236, 36, 84, 16, boolText("generate_bedrock", "bedrock"), () -> flip("generate_bedrock"));
        add(326, 36, 84, 16, boolText("bedrock_at_bottom", "bottom"), () -> flip("bedrock_at_bottom"));
        if (type.hasRoads()) {
            number("boundary_interval_x", 106, 82, 0, 256);
            number("boundary_interval_z", 250, 82, 0, 256);
            String mode = values.getString("mode");
            add(106, 128, 100, 16, t("mode." + mode.toLowerCase(java.util.Locale.ROOT)), () -> {
                if (!collect()) return;
                values.setString("mode", "ROAD".equals(values.getString("mode")) ? "MULTI" : "ROAD");
                layout();
            });
            if (roads()) {
                number("road_width", 250, 128, 0, 16);
                add(106, 176, 100, 16, boolText("center_marker_enabled", "center_marker"), () -> flip("center_marker_enabled"));
            }
        }
        add(106, 200, 100, 18, t("preview"), () -> {
            if (collect()) {
                preview = new DimensionPreview(mc, type, DimensionGenerationConfig.read(values));
                layout();
            }
        });
        add(224, 258, 88, 18, t("apply"), () -> submit(false));
        if (canTeleport) add(318, 258, 88, 18, t("apply_and_teleport"), () -> submit(true));
        add(224, 280, 182, 18, t("cancel"), () -> mc.displayGuiScreen(null));
        add(224, 302, 88, 18, t("export"), () -> {
            if (collect()) {
                setClipboardString(DimensionGenerationConfig.read(values).toPresetJson());
                status = t("exported");
            }
        });
        add(318, 302, 88, 18, t("import"), () -> {
            try {
                pendingImport = DimensionGenerationConfig.fromPresetJson(getClipboardString()).write();
                layout();
            } catch (IllegalArgumentException invalid) {
                status = t("error.invalid_text");
            }
        });
    }

    private boolean roads() { return type.hasRoads() && !"MULTI".equals(values.getString("mode")); }
    private boolean visible(int part) {
        if (part < 3) return true;
        if (!roads()) return false;
        if (part == 8) return values.getBoolean("center_marker_enabled");
        return numberValue("road_width") > 0
                && (numberValue("boundary_interval_x") > 0 || numberValue("boundary_interval_z") > 0);
    }

    private int numberValue(String key) {
        GuiTextField field = numbers.get(key);
        if (field != null) {
            try { return Integer.parseInt(field.getText()); }
            catch (NumberFormatException invalid) { return 0; }
        }
        return values.getInteger(key);
    }

    private boolean editingMaterials() {
        return preview == null && editingBlock == null && pendingImport == null && !submitted;
    }

    Rectangle panelBounds() {
        return screenBounds(0, 0, PANEL_W, PANEL_H);
    }

    int materialSlotCount() {
        return MATERIAL_Y.length;
    }

    Rectangle materialSlotBounds(int index) {
        return editingMaterials() && visible(index) ? screenBounds(16, MATERIAL_Y[index], 16, 16) : null;
    }

    private Rectangle screenBounds(int x, int y, int width, int height) {
        int left = (int) Math.ceil(originX + x * scale);
        int top = (int) Math.ceil(originY + y * scale);
        int right = (int) Math.ceil(originX + (x + width) * scale);
        int bottom = (int) Math.ceil(originY + (y + height) * scale);
        return new Rectangle(left, top, right - left, bottom - top);
    }

    static String blockMaterialId(ItemStack stack) {
        if (!(stack.getItem() instanceof ItemBlock)) return null;
        ItemBlock item = (ItemBlock) stack.getItem();
        Block block = item.getBlock();
        int meta = item.getMetadata(stack.getMetadata());
        return block.getRegistryName() + (meta == 0 ? "" : "@" + meta);
    }

    void acceptMaterial(int index, ItemStack stack) {
        if (editingMaterials() && visible(index) && collect()) {
            setMaterial(DimensionGenerationConfig.MATERIAL_KEYS[index], blockMaterialId(stack));
        }
    }

    private void setMaterial(String key, String candidate) {
        if (candidate == null) return;
        if (DimensionGenerationConfig.parseMaterial(candidate) == null) {
            status = I18n.format("gui.useless_mod.dimension.bad_block", candidate);
            return;
        }
        values.setString(key, candidate);
    }

    private void number(String key, int x, int y, int min, int max) {
        GuiTextField field = new GuiTextField(numbers.size(), fontRenderer, x, y, 52, 14);
        field.setEnableBackgroundDrawing(false);
        field.setMaxStringLength(4);
        field.setTextColor(StaffUi.AE_TEXT);
        field.setText(Integer.toString(values.getInteger(key)));
        field.x += 4;
        field.y += 3;
        numbers.put(key, field);
        add(x, y + 18, 24, 14, "-", () -> step(field, -1, min, max));
        add(x + 28, y + 18, 24, 14, "+", () -> step(field, 1, min, max));
    }

    private static void step(GuiTextField field, int step, int min, int max) {
        try { field.setText(Integer.toString(Math.max(min, Math.min(max, Integer.parseInt(field.getText()) + step)))); }
        catch (NumberFormatException invalid) { field.setText(Integer.toString(min)); }
    }

    private String boolText(String key, String label) {
        return t(label + (values.getBoolean(key) ? "_on" : "_off"));
    }

    private void flip(String key) {
        if (!collect()) return;
        values.setBoolean(key, !values.getBoolean(key));
        layout();
    }

    private void add(int x, int y, int w, int h, String text, Runnable action) {
        StaffUi.Button button = new StaffUi.Button(actions.size(), x, y, w, h, text, true);
        buttonList.add(button);
        actions.put(button, action);
    }

    private boolean collect() {
        for (Map.Entry<String, GuiTextField> field : numbers.entrySet()) {
            try { values.setInteger(field.getKey(), Integer.parseInt(field.getValue().getText())); }
            catch (NumberFormatException bad) {
                status = I18n.format("gui.useless_mod.dimension.bad_number", field.getValue().getText());
                return false;
            }
        }
        values = DimensionGenerationConfig.read(values).write();
        status = "";
        return true;
    }

    private void submit(boolean teleport) {
        if (!collect()) return;
        submitted = true;
        values.setBoolean("teleport", teleport);
        ModNetwork.send(ModNetwork.Action.SAVE_DIMENSION, EnumHand.MAIN_HAND, values);
        mc.displayGuiScreen(null);
    }

    private void setBlockId() {
        String candidate = blockId.getText();
        if (DimensionGenerationConfig.parseMaterial(candidate) == null) {
            status = I18n.format("gui.useless_mod.dimension.bad_block", candidate);
            return;
        }
        values.setString(editingBlock, candidate);
        editingBlock = null;
        status = "";
        layout();
    }

    private int localX(int mouseX) { return (int) Math.floor((mouseX - originX) / scale); }
    private int localY(int mouseY) { return (int) Math.floor((mouseY - originY) / scale); }

    @Override protected void actionPerformed(GuiButton button) {
        Runnable action = actions.get(button);
        if (action != null) action.run();
    }

    @Override
    protected void mouseClicked(int x, int y, int mouseButton) throws IOException {
        x = localX(x);
        y = localY(y);
        if (editingBlock != null) {
            blockId.mouseClicked(x, y, mouseButton);
        } else if (editingMaterials()) {
            for (GuiTextField field : numbers.values()) field.mouseClicked(x, y, mouseButton);
            for (int i = 0; i < MATERIAL_Y.length; i++) {
                if (visible(i) && StaffWindow.within(x, y, 16, MATERIAL_Y[i], 16, 16)) {
                    if (!collect()) return;
                    String key = DimensionGenerationConfig.MATERIAL_KEYS[i];
                    if (mouseButton == 1) {
                        values.setString(key, DimensionGenerationConfig.defaultsTag().getString(key));
                    } else if (picked.getItem() instanceof ItemBlock) {
                        setMaterial(key, blockMaterialId(picked));
                    } else {
                        editingBlock = key;
                        layout();
                    }
                    return;
                }
            }
            for (int slot = 0; slot < 36; slot++) {
                int itemX = 16 + slot % 9 * 18;
                int itemY = slot < 9 ? 312 : 254 + (slot / 9 - 1) * 18;
                if (StaffWindow.within(x, y, itemX, itemY, 16, 16)) {
                    picked = mouseButton == 0 ? mc.player.inventory.getStackInSlot(slot).copy() : ItemStack.EMPTY;
                    return;
                }
            }
        }
        super.mouseClicked(x, y, mouseButton);
    }

    @Override protected void mouseReleased(int x, int y, int button) {
        super.mouseReleased(localX(x), localY(y), button);
    }

    @Override
    protected void keyTyped(char typed, int key) throws IOException {
        if (key == Keyboard.KEY_ESCAPE && !editingMaterials()) {
            if (preview != null) {
                closePreview();
            } else {
                pendingImport = null;
                editingBlock = null;
                layout();
            }
            return;
        }
        if (key != Keyboard.KEY_ESCAPE && editingBlock != null && blockId.textboxKeyTyped(typed, key)) return;
        if (key != Keyboard.KEY_ESCAPE) {
            for (GuiTextField field : numbers.values()) if (field.textboxKeyTyped(typed, key)) return;
        }
        super.keyTyped(typed, key);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        if (preview != null) drawRect(0, 0, width, height, 0xff000000);
        int x = localX(mouseX), y = localY(mouseY);
        GlStateManager.pushMatrix();
        try {
            GlStateManager.translate(originX, originY, 0);
            GlStateManager.scale(scale, scale, 1);
            StaffUi.aePanel(0, 0, PANEL_W, PANEL_H);
            if (preview != null) preview.draw(fontRenderer);
            else if (pendingImport != null || editingBlock != null) drawDialog();
            else drawSettings(x, y);
            super.drawScreen(x, y, partialTicks);
            if (!status.isEmpty()) fontRenderer.drawString(StaffUi.clip(fontRenderer, status, 400), 9, 336, StaffUi.AE_SUBTLE);
        } finally {
            GlStateManager.popMatrix();
        }
    }

    private void drawSettings(int mouseX, int mouseY) {
        StaffUi.aeCard(4, 18, 90, 212);
        StaffUi.aeCard(98, 18, PANEL_W - 102, 212);
        StaffUi.aeCard(4, 236, 194, 98);
        StaffUi.aeCard(220, 236, PANEL_W - 224, 98);
        String title = I18n.format("tile.useless_mod." + type.blockId + ".name");
        fontRenderer.drawString(StaffUi.clip(fontRenderer, title, 84), 8, 7, StaffUi.AE_TEXT);
        fontRenderer.drawString(StaffUi.clip(fontRenderer, "useless_mod:" + type.dimensionName, 86), 8, 19, StaffUi.AE_MUTED);
        fontRenderer.drawString(I18n.format("container.inventory"), 16, 242, StaffUi.AE_TEXT);
        RenderHelper.enableGUIStandardItemLighting();
        for (int i = 0; i < MATERIAL_Y.length; i++) {
            if (!visible(i)) continue;
            int y = MATERIAL_Y[i];
            StaffUi.aeSlot(16, y);
            ItemStack item = material(i);
            mc.getRenderItem().renderItemAndEffectIntoGUI(item, 16, y);
            fontRenderer.drawString(StaffUi.clip(fontRenderer, t(MATERIAL_LABELS[i]), 57), 34, y + 2, StaffUi.AE_MUTED);
        }
        for (int slot = 0; slot < 36; slot++) {
            int x = 16 + slot % 9 * 18;
            int y = slot < 9 ? 312 : 254 + (slot / 9 - 1) * 18;
            StaffUi.aeSlot(x, y);
            ItemStack item = mc.player.inventory.getStackInSlot(slot);
            mc.getRenderItem().renderItemAndEffectIntoGUI(item, x, y);
            mc.getRenderItem().renderItemOverlayIntoGUI(fontRenderer, item, x, y, null);
        }
        if (!picked.isEmpty()) mc.getRenderItem().renderItemAndEffectIntoGUI(picked, mouseX + 6, mouseY + 5);
        RenderHelper.disableStandardItemLighting();
        for (Map.Entry<String, GuiTextField> entry : numbers.entrySet()) {
            GuiTextField field = entry.getValue();
            drawRect(field.x - 4, field.y - 3, field.x + 48, field.y + 11, 0xff8b8fa3);
            drawRect(field.x - 3, field.y - 2, field.x + 47, field.y + 10, 0xffe4e5ea);
            String key = "platform_layers".equals(entry.getKey()) ? "layers"
                    : "platform_start_y".equals(entry.getKey()) ? "start_y" : entry.getKey();
            fontRenderer.drawString(StaffUi.clip(fontRenderer, t(key), 140), field.x - 4, field.y - 13, StaffUi.AE_MUTED);
            field.drawTextBox();
        }
        if (type.hasRoads()) fontRenderer.drawString(t("mode"), 106, 118, StaffUi.AE_MUTED);
    }

    private ItemStack material(int index) {
        IBlockState state = DimensionGenerationConfig.parseMaterial(values.getString(DimensionGenerationConfig.MATERIAL_KEYS[index]));
        return state == null ? ItemStack.EMPTY : new ItemStack(state.getBlock(), 1, state.getBlock().getMetaFromState(state));
    }

    private void drawDialog() {
        StaffUi.aeCard(82, 127, 256, 77);
        if (editingBlock != null) {
            fontRenderer.drawString(I18n.format("gui.useless_mod.dimension.material_id"), 94, 136, StaffUi.AE_TEXT);
            blockId.drawTextBox();
        } else {
            fontRenderer.drawSplitString(t("import_confirm"), 94, 141, 232, StaffUi.AE_TEXT);
        }
    }

    private void closePreview() {
        preview.close();
        preview = null;
        layout();
    }

    @Override public boolean doesGuiPauseGame() { return false; }
    @Override public void updateScreen() {
        for (GuiTextField field : numbers.values()) field.updateCursorCounter();
        if (editingBlock != null && blockId != null) blockId.updateCursorCounter();
    }

    @Override
    public void onGuiClosed() {
        if (preview != null) {
            preview.close();
            preview = null;
        }
        Keyboard.enableRepeatEvents(false);
        if (!submitted && mc.player != null) ModNetwork.send(ModNetwork.Action.CLOSE_DIMENSION, EnumHand.MAIN_HAND);
    }
}
