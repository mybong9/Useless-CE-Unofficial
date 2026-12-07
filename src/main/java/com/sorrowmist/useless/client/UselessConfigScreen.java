package com.sorrowmist.useless.client;

import com.google.gson.Gson;
import com.sorrowmist.useless.UselessMod;
import com.sorrowmist.useless.client.StaffWindow.ScrollBar;
import com.sorrowmist.useless.config.PortConfig;
import com.sorrowmist.useless.staff.StaffConfig;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

final class UselessConfigScreen extends GuiScreen {
    private static final int HEADER = 33, FOOTER = 29, ROW = 25;
    private static final Gson GSON = new Gson();
    private final GuiScreen parent;
    private final Session session;
    private final String group;
    private final String title;
    private final boolean direct;
    private final List<Row> rows = new ArrayList<>();
    private final Map<Integer, Runnable> callbacks = new LinkedHashMap<>();
    private final Map<String, Object> entered = new LinkedHashMap<>();
    private GuiButton done, cancel, reset;
    private String status = "";
    private int scroll;
    private int scrollGrab = -1;
    private int rowLeft, rowWidth;

    UselessConfigScreen(GuiScreen parent) {
        this(parent, null, null, I18n.format("gui.useless_mod.config.title"), false);
    }

    static GuiScreen areaDamage(GuiScreen parent) {
        boolean local = net.minecraft.client.Minecraft.getMinecraft().isIntegratedServerRunning();
        Session session = local ? new Session("beef_aoe_damage_range_", PortConfig.MOD_SERVER) : null;
        return new UselessConfigScreen(parent, session, "useless_mod-server.toml:beef_tool",
                I18n.format("gui.useless_mod.staff_ui.area_damage_settings"), true);
    }

    private UselessConfigScreen(GuiScreen parent, Session session, String group, String title, boolean direct) {
        this.parent = parent;
        this.session = session;
        this.group = group;
        this.title = title;
        this.direct = direct;
        if (session != null) {
            for (PortConfig.Spec spec : session.specs) {
                for (PortConfig.Entry entry : spec.entries()) {
                    if (inScope(spec, entry)) entered.put(ref(spec, entry), session.pending.get(ref(spec, entry)));
                }
            }
        }
    }

    private static String label(String name) { return I18n.format("gui.useless_mod.config." + name); }
    private static String ref(PortConfig.Spec spec, PortConfig.Entry entry) { return spec.file + ":" + entry.id(); }
    private boolean inScope(PortConfig.Spec spec, PortConfig.Entry entry) {
        return entry.key.startsWith(session.prefix) && (group == null || group.equals(spec.file + ":" + entry.group));
    }

    @Override public void initGui() {
        Keyboard.enableRepeatEvents(true);
        scrollGrab = -1;
        callbacks.clear();
        buttonList.clear();
        rows.clear();
        rowWidth = Math.min(310, width - 48);
        rowLeft = (width - rowWidth) / 2;
        if (session == null) initSections();
        else initRows();
        scroll = MathHelper.clamp(scroll, 0, maxScroll());
    }

    private void initSections() {
        if (direct) {
            button(0, rowLeft, height / 2 - 10, rowWidth, label("server_open"), () -> {}).enabled = false;
            done = button(1, width / 2 - 100, height - 22, 200, I18n.format("gui.done"), () -> mc.displayGuiScreen(parent));
            return;
        }
        int y = sectionTop(), step = sectionStep();
        section("common", y, true, PortConfig.COMMON);
        section("client", y + step, true, PortConfig.CLIENT);
        section("server", y + step * 2, mc.isIntegratedServerRunning(), PortConfig.MOD_SERVER, PortConfig.STAFF_SERVER);
        done = button(3, width / 2 - 100, height - 22, 200, I18n.format("gui.done"), () -> mc.displayGuiScreen(parent));
    }

    private int sectionTop() { return Math.max(height >= 220 ? 40 : 34, (height - (2 * sectionStep() + 72)) / 2); }
    private int sectionStep() { return Math.min(50, Math.max(32, (height - 80) / 3)); }

    private void section(String name, int y, boolean enabled, PortConfig.Spec... specs) {
        int w = Math.min(310, width - 30);
        GuiButton button = button(callbacks.size(), (width - w) / 2, y + 20, w, label(name + "_open"),
                () -> mc.displayGuiScreen(new UselessConfigScreen(this, new Session("", specs), null, label(name + "_title"), false)));
        button.enabled = enabled;
    }

    private void initRows() {
        int rowId = 10;
        for (PortConfig.Spec spec : session.specs) {
            List<String> seen = new ArrayList<>();
            for (PortConfig.Entry entry : spec.entries()) {
                if (!inScope(spec, entry)) continue;
                if (group == null) {
                    if (!seen.contains(entry.group)) {
                        rows.add(new Row(rowId++, spec, entry, true));
                        seen.add(entry.group);
                    }
                } else rows.add(new Row(rowId++, spec, entry, false));
            }
        }
        if (group == null) {
            done = button(0, width / 2 - 100, height - 22, 200, I18n.format("gui.done"), this::finish);
        } else {
            int w = Math.min(120, (width - 38) / 3), start = (width - (3 * w + 16)) / 2;
            cancel = button(0, start, height - 22, w, I18n.format("gui.cancel"), this::onGuiClosedAndCancel);
            reset = button(1, start + w + 8, height - 22, w, I18n.format("controls.reset"), () -> {
                for (Row row : rows) {
                    session.pending.put(row.id, row.entry.initial);
                    session.invalid.remove(row.id);
                    session.invalidText.remove(row.id);
                }
                initGui();
            });
            done = button(2, start + 2 * (w + 8), height - 22, w, I18n.format("gui.done"), this::finish);
        }
        updateButtons();
    }

    private void finish() {
        if (!session.invalid.isEmpty()) return;
        if (direct || group == null) {
            try {
                session.save();
                if (mc.isIntegratedServerRunning() && session.server()) {
                    mc.getIntegratedServer().addScheduledTask(StaffConfig::apply);
                }
            } catch (RuntimeException error) {
                UselessMod.LOG.warn("Failed to save the mod config", error);
                status = label("save_error");
                return;
            }
        }
        mc.displayGuiScreen(parent);
    }

    private void onGuiClosedAndCancel() {
        if (session != null) {
            entered.forEach((key, value) -> {
                session.pending.put(key, value);
                session.invalid.remove(key);
                session.invalidText.remove(key);
            });
        }
        mc.displayGuiScreen(parent);
    }

    private GuiButton button(int id, int x, int y, int width, String text, Runnable run) {
        GuiButton button = new GuiButton(id, x, y, width, 20, text);
        callbacks.put(id, run);
        buttonList.add(button);
        return button;
    }

    @Override protected void actionPerformed(GuiButton button) {
        Runnable run = callbacks.get(button.id);
        if (run != null) run.run();
    }

    @Override
    public void drawScreen(int x, int y, float partialTicks) {
        StaffUi.configBackground(width, height, partialTicks);
        drawRect(0, 0, width, height, 0x66000000);
        drawRect(0, 0, width, 32, 0x55000000);
        drawRect(0, height - 28, width, height, 0x55000000);
        drawRect(0, 31, width, 32, 0x88777777);
        drawRect(0, height - 29, width, height - 28, 0x88777777);
        if (session == null && direct) {
            if (x >= rowLeft && x < rowLeft + rowWidth && y >= height / 2 - 10 && y < height / 2 + 10) {
                drawHoveringText(fontRenderer.listFormattedStringToWidth(label("server_unavailable"), rowWidth), x, y);
            }
        } else if (session == null) {
            int left = (width - Math.min(310, width - 30)) / 2;
            String[] sections = {"common", "client", "server"};
            for (int i = 0; i < sections.length; i++) {
                drawString(fontRenderer, "§n" + label(sections[i] + "_options"), left, sectionTop() + i * sectionStep(), 0xffffff);
            }
        } else {
            StaffUi.scissor(0, HEADER, width, Math.max(1, height - HEADER - FOOTER));
            try {
                for (int i = 0; i < rows.size(); i++) {
                    int y0 = HEADER + i * ROW - scroll;
                    if (y0 + ROW < HEADER || y0 > height - FOOTER) continue;
                    rows.get(i).draw(x, y, y0, partialTicks);
                }
            } finally {
                StaffUi.endScissor();
            }
            ScrollBar bar = scrollBar();
            if (bar != null) bar.drawThumb(3, 0xbbaaaaaa);
            if (y >= HEADER && y < height - FOOTER && x >= rowLeft && x < rowLeft + rowWidth / 2) {
                int index = (y + scroll - HEADER) / ROW;
                if (index >= 0 && index < rows.size() && !rows.get(index).category) {
                    drawHoveringText(fontRenderer.listFormattedStringToWidth(rows.get(index).help(), Math.min(300, width - 24)), x, y);
                }
            }
        }
        String crumb = parent instanceof UselessConfigScreen
                ? label("title") + " §6> §f" + title : title;
        drawCenteredString(fontRenderer, StaffUi.clip(fontRenderer, crumb, width - 20), width / 2, 12, 0xffffff);
        super.drawScreen(x, y, partialTicks);
        if (!status.isEmpty()) drawCenteredString(fontRenderer, status, width / 2, height - 39, 0xff6666);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        ScrollBar bar = scrollBar();
        if (mouseButton == 0 && bar != null && bar.contains(mouseX, mouseY)) {
            scrollGrab = bar.grabOffset(mouseY);
            setScrollPosition(bar.at(mouseY - scrollGrab));
            return;
        }
        if (session != null && mouseY >= HEADER && mouseY < height - FOOTER) {
            for (int i = 0; i < rows.size(); i++) {
                int y = HEADER + i * ROW - scroll;
                rows.get(i).click(mouseX, mouseY, mouseButton, y);
            }
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int mouseButton, long time) {
        if (mouseButton == 0 && scrollGrab >= 0) {
            ScrollBar bar = scrollBar();
            if (bar != null) setScrollPosition(bar.at(mouseY - scrollGrab));
            return;
        }
        super.mouseClickMove(mouseX, mouseY, mouseButton, time);
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton == 0) scrollGrab = -1;
        super.mouseReleased(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void keyTyped(char typed, int key) throws IOException {
        if (key == Keyboard.KEY_ESCAPE) {
            onGuiClosedAndCancel();
            return;
        }
        for (Row row : rows) {
            if (row.field != null && row.field.textboxKeyTyped(typed, key)) {
                row.changed();
                updateButtons();
                return;
            }
        }
        super.keyTyped(typed, key);
    }

    @Override public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int delta = Mouse.getEventDWheel();
        if (session != null && scrollGrab < 0 && delta != 0) {
            setScrollPosition(scroll - Integer.signum(delta) * ROW);
        }
    }

    private ScrollBar scrollBar() {
        int view = height - HEADER - FOOTER, maximum = maxScroll();
        return session != null && maximum > 0 && view > 1
                ? new ScrollBar(rowLeft + rowWidth + 7, HEADER, view, scroll, maximum, view, 12, false) : null;
    }

    private void setScrollPosition(int position) {
        int next = MathHelper.clamp(position, 0, maxScroll());
        if (next != scroll) {
            scroll = next;
            for (Row row : rows) if (row.field != null) row.field.setFocused(false);
        }
    }

    private int maxScroll() { return Math.max(0, rows.size() * ROW - (height - HEADER - FOOTER)); }

    private void updateButtons() {
        if (done == null || session == null) return;
        done.enabled = session.invalid.isEmpty();
        if (cancel != null) cancel.enabled = entered.entrySet().stream().anyMatch(pair -> !pair.getValue().equals(session.pending.get(pair.getKey())))
                || !session.invalid.isEmpty();
        if (reset != null) reset.enabled = rows.stream().anyMatch(row -> !row.entry.initial.equals(session.pending.get(row.id)));
    }

    @Override public void updateScreen() {
        for (Row row : rows) if (row.field != null) row.field.updateCursorCounter();
    }
    @Override public void onGuiClosed() { Keyboard.enableRepeatEvents(false); }

    private final class Row {
        final PortConfig.Spec spec;
        final PortConfig.Entry entry;
        final String id;
        final boolean category;
        final GuiButton toggle;
        final GuiTextField field;

        Row(int position, PortConfig.Spec spec, PortConfig.Entry entry, boolean category) {
            this.spec = spec;
            this.entry = entry;
            this.category = category;
            id = ref(spec, entry);
            int x = rowLeft + rowWidth / 2 + 6, w = rowWidth / 2 - 6;
            if (category || entry.initial instanceof Boolean) {
                toggle = new GuiButton(position, x, 0, w, 20, category ? label("edit") : valueText());
                field = null;
            } else {
                toggle = null;
                field = new GuiTextField(position, fontRenderer, x, 0, w, 20);
                field.setMaxStringLength(entry.initial instanceof List ? 8192 : 64);
                Object value = session.pending.get(id);
                field.setText(session.invalidText.getOrDefault(id, entry.initial instanceof List ? GSON.toJson(value) : value.toString()));
            }
        }

        void draw(int x, int y, int y0, float partialTicks) {
            String text = category ? titleFor(entry.group) + "…" : translated(translationKey(), entry.key);
            drawString(fontRenderer, StaffUi.clip(fontRenderer, text, rowWidth / 2 - 12), rowLeft, y0 + 7, 0xffffff);
            if (toggle != null) {
                toggle.y = y0 + 1;
                toggle.drawButton(mc, x, y >= HEADER && y < height - FOOTER ? y : -10000, partialTicks);
            } else {
                field.y = y0 + 1;
                field.setTextColor(session.invalid.containsKey(id) ? 0xff5555 : 0xffffff);
                field.drawTextBox();
            }
        }

        void click(int x, int y, int button, int rowY) {
            if (field != null) {
                field.y = rowY + 1;
                field.mouseClicked(x, y, button);
            }
            if (toggle == null || button != 0) return;
            toggle.y = rowY + 1;
            if (!toggle.mousePressed(mc, x, y)) return;
            toggle.playPressSound(mc.getSoundHandler());
            if (category) {
                mc.displayGuiScreen(new UselessConfigScreen(UselessConfigScreen.this, session,
                        spec.file + ":" + entry.group, title + " §6> §f" + titleFor(entry.group), false));
            } else {
                session.pending.put(id, !Boolean.TRUE.equals(session.pending.get(id)));
                toggle.displayString = valueText();
                updateButtons();
            }
        }

        void changed() {
            String text = field.getText();
            try {
                session.pending.put(id, entry.parse(text));
                session.invalid.remove(id);
                session.invalidText.remove(id);
            } catch (RuntimeException invalid) {
                session.invalid.put(id, true);
                session.invalidText.put(id, text);
            }
        }

        private String valueText() {
            return I18n.format(Boolean.TRUE.equals(session.pending.get(id)) ? "gui.useless_mod.on" : "gui.useless_mod.off");
        }

        String help() { return translated(translationKey() + ".tooltip", entry.help); }

        private String translationKey() {
            if (spec == PortConfig.STAFF_SERVER) {
                return "useless_stretcher.configuration." + ("server_controls".equals(entry.group) ? "server" : entry.group)
                        + "." + entry.key;
            }
            return "useless_mod.configuration." + ("useless_dimension".equals(entry.group) ? "useless_dimension_" : "") + entry.key;
        }

        private String translated(String key, String fallback) {
            return I18n.hasKey(key) ? I18n.format(key).replace("\\n", "\n") : fallback;
        }

        private String titleFor(String group) {
            String key = "gui.useless_mod.config.group." + group;
            return I18n.hasKey(key) ? I18n.format(key) : group;
        }
    }

    private static final class Session {
        final List<PortConfig.Spec> specs;
        final String prefix;
        final Map<String, Object> pending = new LinkedHashMap<>();
        final Map<String, Boolean> invalid = new LinkedHashMap<>();
        final Map<String, String> invalidText = new LinkedHashMap<>();
        Session(String prefix, PortConfig.Spec... specs) {
            this.prefix = prefix;
            this.specs = Arrays.asList(specs);
            for (PortConfig.Spec spec : this.specs) {
                spec.values().forEach((key, value) -> pending.put(spec.file + ":" + key, value));
            }
        }
        boolean server() { return specs.contains(PortConfig.STAFF_SERVER) || specs.contains(PortConfig.MOD_SERVER); }
        void save() {
            for (PortConfig.Spec spec : specs) {
                Map<String, Object> update = new LinkedHashMap<>();
                for (PortConfig.Entry entry : spec.entries()) update.put(entry.id(), pending.get(ref(spec, entry)));
                spec.save(update);
            }
        }
    }
}
