package com.sorrowmist.useless.client;

import com.sorrowmist.useless.network.ModNetwork;
import com.sorrowmist.useless.staff.StaffLogistics;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.input.Keyboard;

final class LogisticsScreen extends StaffWindow {
    private final StaffUiState.Window window = new StaffUiState.Window(500, 300);
    private final NBTTagList nodes;
    private final EnumHand hand;
    private final List<Runnable> actions = new ArrayList<>();
    private final List<GuiTextField> values = new ArrayList<>();
    private int selected, route, first, rows;
    private int listX, lineY, split, inputX;
    private NBTTagCompound active;

    LogisticsScreen(NBTTagCompound data) {
        super(500, 300, 320, 190);
        hand = data.getInteger("hand") == 1 ? EnumHand.OFF_HAND : EnumHand.MAIN_HAND;
        nodes = data.getTagList("nodes", 10);
    }

    private static String t(String key, Object... args) { return I18n.format("gui.useless_mod.wireless_logistics." + key, args); }
    @Override protected StaffUiState.Window preferences() { return window; }
    @Override protected String windowTitle() { return I18n.format("tooltip.useless_mod.beef_wireless_logistics_mode"); }
    @Override protected boolean showFrameControls() { return false; }

    @Override protected void layout() {
        Keyboard.enableRepeatEvents(true);
        buttonList.clear();
        actions.clear();
        values.clear();
        active = nodes.tagCount() == 0 ? null : nodes.getCompoundTagAt(selected).getTagList("routes", 10).getCompoundTagAt(route);
        listX = left + 11;
        split = left + Math.min(180, windowWidth / 3);
        lineY = top + 58;
        rows = Math.max(1, (windowHeight - 82) / 18);
        int bar = (windowWidth - 22 - (StaffLogistics.ROUTES - 1) * 3) / StaffLogistics.ROUTES;
        for (int i = 0; i < StaffLogistics.ROUTES; i++) {
            final int line = i;
            StaffUi.Button button = button(listX + i * (bar + 3), top + 27, bar, 17, Integer.toString(i + 1), () -> {
                persist();
                route = line;
                layout();
            });
            button.selected = i == route;
        }
        button(left + windowWidth - 78, top + windowHeight - 24, 67, 18, I18n.format("gui.done"), () -> {
            persist();
            mc.displayGuiScreen(null);
        });
        button(left + windowWidth - 90, top + 5, 79, 15, StaffUi.styleLabel(), () -> {
            persist();
            StaffUiState.get().aeStyle = !StaffUiState.get().aeStyle;
            StaffUiState.get().save();
            layout();
        });
        if (active == null) return;
        int column = split + 13;
        int area = left + windowWidth - 13 - column;
        int unit = (area - 6) / 2;
        button(column, lineY, unit, 18, t("enabled_label", on(active.getBoolean("enabled"))), () -> flip("enabled"));
        button(column + unit + 6, lineY, unit, 18, t("flow_label", t(active.getBoolean("output") ? "flow.release" : "flow.absorb")),
                () -> flip("output"));
        int medium = MathHelper.clamp(active.getInteger("medium"), 0, 2);
        String[] media = {"medium.item", "medium.fluid", "medium.energy"};
        button(column, lineY + 24, area, 18, t("medium_label", t(media[medium])), () -> {
            active.setInteger("medium", (medium + 1) % media.length);
            persist();
            layout();
        });
        inputX = column + Math.min(88, area / 2);
        field("amount", active.getInteger("amount"), lineY + 51, area);
        field("interval", active.getInteger("interval"), lineY + 72, area);
        field("weight", active.getInteger("weight"), lineY + 93, area);
        field("filter", active.getString("filter"), lineY + 114, area);
    }

    private void field(String key, Object value, int y, int area) {
        int fieldWidth = area - (inputX - split - 13);
        GuiTextField field = new GuiTextField(values.size(), fontRenderer, inputX, y, fieldWidth, 16);
        field.setMaxStringLength("filter".equals(key) ? 80 : 16);
        field.setText(value.toString());
        values.add(field);
    }

    private static String on(boolean value) { return I18n.format(value ? "tooltip.useless_mod.enable" : "tooltip.useless_mod.disable"); }

    private StaffUi.Button button(int x, int y, int width, int height, String label, Runnable action) {
        StaffUi.Button button = new StaffUi.Button(actions.size(), x, y, width, height, label);
        actions.add(action);
        buttonList.add(button);
        return button;
    }

    private void flip(String key) {
        active.setBoolean(key, !active.getBoolean(key));
        persist();
        layout();
    }

    private void persist() {
        if (active == null || values.size() != 4) return;
        active.setInteger("amount", number(values.get(0).getText(), active.getInteger("amount"), 1, Integer.MAX_VALUE));
        active.setInteger("interval", number(values.get(1).getText(), active.getInteger("interval"), 1, 1200));
        active.setInteger("weight", number(values.get(2).getText(), active.getInteger("weight"), -99, 99));
        active.setString("filter", values.get(3).getText().trim());
        NBTTagCompound node = nodes.getCompoundTagAt(selected);
        NBTTagCompound data = new NBTTagCompound();
        data.setLong("pos", node.getLong("pos"));
        data.setInteger("dimension", node.getInteger("dimension"));
        data.setInteger("index", route);
        data.setTag("route", active.copy());
        ModNetwork.send(ModNetwork.Action.EDIT_LOGISTICS, hand, data);
    }

    private static int number(String raw, int fallback, int min, int max) {
        try {
            String text = raw.trim().toLowerCase(java.util.Locale.ROOT);
            String suffix = text.isEmpty() ? "" : text.substring(text.length() - 1);
            int exponent = suffix.equals("k") ? 3 : suffix.equals("m") ? 6 : suffix.equals("g") ? 9 : 0;
            double parsed = Double.parseDouble(exponent == 0 ? text : text.substring(0, text.length() - 1)) * Math.pow(10, exponent);
            return Double.isFinite(parsed) ? (int) Math.max(min, Math.min(max, parsed)) : fallback;
        } catch (NumberFormatException invalid) {
            return fallback;
        }
    }

    @Override protected void renderBody(int x, int y, float partialTicks) {
        fontRenderer.drawString(t("anchors", nodes.tagCount()), listX, lineY - 9, StaffUi.text());
        if (active == null) {
            fontRenderer.drawSplitString(t("empty"), listX, lineY + 6, windowWidth - 24, StaffUi.muted());
        } else {
            for (int i = first; i < Math.min(nodes.tagCount(), first + rows); i++) {
                NBTTagCompound node = nodes.getCompoundTagAt(i);
                BlockPos pos = BlockPos.fromLong(node.getLong("pos"));
                int y0 = lineY + 5 + (i - first) * 18;
                if (i == selected) StaffUi.round(listX, y0, split - listX - 5, 17, 4, 0x70417eac);
                String title = node.getString("label") + " " + pos.getX() + "," + pos.getY() + "," + pos.getZ();
                fontRenderer.drawString(StaffUi.clip(fontRenderer, title, split - listX - 12), listX + 4, y0 + 4, StaffUi.text());
            }
            String[] labels = {"amount_label", "interval_label", "weight_label", "filter"};
            for (int i = 0; i < values.size(); i++) {
                GuiTextField field = values.get(i);
                fontRenderer.drawString(t(labels[i]), split + 13, field.y + 4, StaffUi.text());
                field.drawTextBox();
            }
        }
        for (GuiButton button : buttonList) drawWidget(button, x, y, partialTicks);
    }

    @Override protected boolean titleClicked(int x, int y, int mouse) {
        if (mouse != 0 || y >= top + TITLE_HEIGHT) return false;
        for (GuiButton button : buttonList) {
            if (button.mousePressed(mc, x, y)) {
                button.playPressSound(mc.getSoundHandler());
                actionPerformed(button);
                return true;
            }
        }
        return false;
    }

    @Override protected void bodyClicked(int x, int y, int mouse) throws IOException {
        for (GuiTextField field : values) field.mouseClicked(x, y, mouse);
        if (mouse == 0 && x >= listX && x < split && y >= lineY + 5) {
            int row = (y - lineY - 5) / 18;
            if (row < rows && row + first < nodes.tagCount()) {
                persist();
                selected = first + row;
                layout();
                return;
            }
        }
        super.bodyClicked(x, y, mouse);
    }

    @Override protected void actionPerformed(GuiButton button) { actions.get(button.id).run(); }
    @Override protected void keyTyped(char ch, int code) throws IOException {
        if (code == Keyboard.KEY_ESCAPE) {
            persist();
            mc.displayGuiScreen(null);
            return;
        }
        for (GuiTextField field : values) if (field.textboxKeyTyped(ch, code)) return;
        super.keyTyped(ch, code);
    }
    @Override protected void scroll(int x, int y, int delta) {
        if (x < split) first = MathHelper.clamp(first - Integer.signum(delta), 0, Math.max(0, nodes.tagCount() - rows));
    }
    @Override public void updateScreen() { values.forEach(GuiTextField::updateCursorCounter); }
    @Override public void onGuiClosed() { Keyboard.enableRepeatEvents(false); }
}
