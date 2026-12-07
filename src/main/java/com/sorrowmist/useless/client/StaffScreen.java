package com.sorrowmist.useless.client;

import com.sorrowmist.useless.network.ModNetwork;
import com.sorrowmist.useless.staff.StaffSettings;
import com.sorrowmist.useless.staff.StaffSettings.Option;
import com.sorrowmist.useless.staff.StaffSummoning;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.EntityList;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import org.lwjgl.input.Keyboard;

import static com.sorrowmist.useless.staff.StaffSettings.Option.*;

final class StaffScreen extends StaffWindow {
    private static final int SUMMON_ROW_HEIGHT = 17;
    private enum Tab {
        MAIN("staff_config.title"), ENTITY("entity_acceleration.title"), RANGE("range.title"),
        HISTORY("range.history"), SUMMON("staff_summon.title"), APOTHEOSIS("staff_apotheosis.title"),
        MACHINES("staff_tabs.machines"), PHASE("phase.title"), FLIGHT("flight.title");

        final String title;
        Tab(String title) { this.title = title; }
    }

    private final EnumHand hand;
    private final Map<Option, Integer> staged = new EnumMap<>(Option.class);
    private final List<Control> sidebar = new ArrayList<>();
    private final List<Control> controls = new ArrayList<>();
    private final List<Section> sections = new ArrayList<>();
    private final Set<ResourceLocation> selected = new LinkedHashSet<>();
    private final Set<String> collapsedMods = new HashSet<>();
    private final List<SummonRow> summonRows = new ArrayList<>();
    private final Map<String, SummonSearch.Name> summonNames = new HashMap<>();
    private Tab tab;
    private int bodyTop, bodyBottom, contentLeft, contentWidth, contentTop, sidebarWidth;
    private int scroll, extent, summonScroll, historyPage;
    private int summonListTop, summonVisibleRows;
    private GuiTextField search;
    private Slider movingSlider;
    private NBTTagCompound history;

    StaffScreen(EnumHand hand) {
        super(440, 280, 340, 170);
        this.hand = hand;
        try { tab = Tab.valueOf(StaffUiState.get().activeTab); }
        catch (IllegalArgumentException invalid) { tab = Tab.MAIN; }
        if (!tabs().contains(tab)) tab = Tab.MAIN;
    }

    private static String tr(String key, Object... args) {
        return I18n.format("gui.useless_stretcher." + key, args);
    }

    @Override protected StaffUiState.Window preferences() { return StaffUiState.get().staff; }
    @Override protected String windowTitle() { return tr(tab.title); }

    private List<Tab> tabs() {
        List<Tab> list = new ArrayList<>(java.util.Arrays.asList(Tab.values()));
        if (!Loader.isModLoaded("apotheosis")) list.remove(Tab.APOTHEOSIS);
        return list;
    }

    @Override
    protected void layout() {
        bodyTop = top + TITLE_HEIGHT + 3;
        bodyBottom = top + windowHeight - 5;
        sidebarWidth = StaffUiState.get().sidebarCollapsed ? 26 : 92;
        contentLeft = left + 5 + sidebarWidth;
        contentWidth = windowWidth - sidebarWidth - 15;
        contentTop = bodyTop - scroll;
        controls.clear();
        sidebar.clear();
        sections.clear();
        switch (tab) {
            case MAIN: main(); break;
            case ENTITY: entity(); break;
            case RANGE: range(); break;
            case HISTORY: history(false); break;
            case SUMMON: summoning(); break;
            case APOTHEOSIS: enchanting(); break;
            case MACHINES: history(true); break;
            case PHASE: phase(); break;
            case FLIGHT: flight(); break;
            default: break;
        }
        if (scroll > maxScroll()) {
            scroll = maxScroll();
            layout();
            return;
        }
        int x = left + 7;
        int w = sidebarWidth - 6;
        boolean collapsed = StaffUiState.get().sidebarCollapsed;
        Control fold = new Control(x, bodyTop + 2, w, 16, collapsed ? "»" : "«", () -> {
            StaffUiState.get().sidebarCollapsed = !StaffUiState.get().sidebarCollapsed;
            saveWindow();
            layout();
        });
        sidebar.add(fold);
        List<Tab> tabs = tabs();
        int row = MathHelper.clamp((bodyBottom - bodyTop - 21) / tabs.size(), 11, 23);
        for (int index = 0; index < tabs.size(); index++) {
            Tab page = tabs.get(index);
            String label = tr("staff_tabs." + page.name().toLowerCase(Locale.ROOT));
            Control button = new Control(x, bodyTop + 21 + row * index, w, row - 1,
                    collapsed ? String.valueOf(index + 1) : label, () -> open(page));
            button.selected = page == tab;
            button.help = label;
            sidebar.add(button);
        }
    }

    private void open(Tab page) {
        tab = page;
        scroll = 0;
        historyPage = 0;
        StaffUiState.get().activeTab = page.name();
        StaffUiState.get().save();
        Keyboard.enableRepeatEvents(page == Tab.SUMMON);
        layout();
    }

    private void main() {
        int y = contentTop;
        toggle(contentLeft + contentWidth - 104, y, 104, 18, ACCELERATE, "staff_config.master", allowed(1));
        int columns = MathHelper.clamp((contentWidth - 10) / 54, 2, 5);
        int speedTop = y + 28;
        int speedHeight = 25 + (StaffSettings.GEARS.length + columns - 1) / columns * 28;
        sections.add(new Section(speedTop, speedHeight, tr("staff_config.speed")));
        int cell = (contentWidth - 16 - 6 * (columns - 1)) / columns;
        for (int i = 0; i < StaffSettings.GEARS.length; i++) {
            String label = i == 0 ? tr("speed_off") : "x" + StaffSettings.GEARS[i];
            choice(contentLeft + 8 + i % columns * (cell + 6), speedTop + 22 + i / columns * 28, cell, 22,
                    label, GEAR, i, allowed(1));
        }
        int modeTop = speedTop + speedHeight + 8;
        int modeColumns = contentWidth >= 240 ? 3 : 1;
        int modeHeight = 25 + 28 * (3 / modeColumns);
        sections.add(new Section(modeTop, modeHeight, tr("staff_config.duration")));
        String[] modes = {"staff_config.normal_short", "staff_config.permanent_short", "mode_no_throttle_short"};
        cell = (contentWidth - 16 - 6 * (modeColumns - 1)) / modeColumns;
        for (int i = 0; i < modes.length; i++) {
            choice(contentLeft + 8 + i % modeColumns * (cell + 6), modeTop + 22 + i / modeColumns * 28, cell, 22,
                    tr(modes[i]), MODE, i, allowed(1));
        }
        int featuresTop = modeTop + modeHeight + 8;
        int featureColumns = contentWidth >= 270 ? 2 : 1;
        int featuresHeight = 25 + 28 * (2 / featureColumns);
        sections.add(new Section(featuresTop, featuresHeight, tr("staff_config.features")));
        int featureWidth = (contentWidth - 16 - 6 * (featureColumns - 1)) / featureColumns;
        Control loot = toggle(contentLeft + 8, featuresTop + 22, featureWidth, 22, REFRESH_LOOT, "staff_config.loot_refresh_short", allowed(32));
        if (!loot.enabled) loot.displayString = tr("staff_config.loot_refresh_disabled");
        Control dismantle = button(contentLeft + 8 + (featureColumns == 2 ? featureWidth + 6 : 0),
                featuresTop + (featureColumns == 2 ? 22 : 50), featureWidth, 22,
                tr("dismantle.toggle") + ": " + tr("staff_config.off"), () -> {});
        dismantle.enabled = false;
        dismantle.help = I18n.format("gui.useless_mod.unavailable_furnace");
        extent = featuresTop + featuresHeight - contentTop + 6;
    }

    private void entity() {
        int x = contentLeft;
        int y = contentTop;
        int w = (contentWidth - 3) / 2;
        choice(x, y, w, 19, tr("entity_acceleration.ticks"), ENTITY_TIMERS, 0, allowed(1));
        choice(x + w + 3, y, w, 19, tr("entity_acceleration.timers"), ENTITY_TIMERS, 1, allowed(1));
        sections.add(new Section(y + 27, 0, tr("entity_acceleration.speed")));
        int columns = MathHelper.clamp(contentWidth / 43, 3, 6);
        int cell = (contentWidth - 3 * (columns - 1)) / columns;
        for (int i = 1; i <= 15; i++) {
            choice(x + (i - 1) % columns * (cell + 3), y + 42 + (i - 1) / columns * 22, cell, 19,
                    "x" + (1 << i), TIMER_GEAR, i, value(ENTITY_TIMERS) != 0 && allowed(1));
        }
        int end = 42 + (15 + columns - 1) / columns * 22;
        sections.add(new Section(y + end + 3, -1, tr(value(ENTITY_TIMERS) == 0
                ? "entity_acceleration.tick_hint" : "entity_acceleration.timer_hint")));
        button(x + contentWidth - 80, y + end + 36, 80, 18, tr("back"), () -> open(Tab.MAIN));
        extent = end + 58;
    }

    private void range() {
        int x = contentLeft, y = contentTop;
        sections.add(new Section(y + 4, 0, tr("range.speed", StaffSettings.GEARS[value(GEAR)])));
        Control placement = button(x + contentWidth - 103, y, 103, 17, tr("range.placement", on(value(RANGE) != 0)), () -> {
            if (value(RANGE) == 0) commit(RANGE_MARK, 0);
            commit(RANGE, 1 - value(RANGE));
        });
        placement.selected = value(RANGE) != 0;
        placement.enabled = allowed(2);
        Control marking = button(x + contentWidth - 103, y + 20, 103, 17, tr("range.marking", on(value(RANGE_MARK) != 0)), () -> {
            if (value(RANGE_MARK) == 0) commit(RANGE, 0);
            commit(RANGE_MARK, 1 - value(RANGE_MARK));
        });
        marking.selected = value(RANGE_MARK) != 0;
        marking.enabled = allowed(2);
        sections.add(new Section(y + 40, 65, ""));
        axis("X", y + 44, RANGE_RADIUS, RANGE_X);
        axis("Y", y + 64, RANGE_SIZE_Y, RANGE_Y);
        axis("Z", y + 84, RANGE_SIZE_Z, RANGE_Z);
        sections.add(new Section(y + 109, 25, ""));
        int half = (contentWidth - 13) / 2;
        Control accel = button(x + 5, y + 112, half, 18, tr(value(RANGE_INVERT) == 0
                ? "range.acceleration_blacklist" : "range.acceleration_whitelist"), () -> {
            if (value(RANGE_SLEEP_LIST) != 0) commit(RANGE_SLEEP_LIST, 0);
            else commit(RANGE_INVERT, 1 - value(RANGE_INVERT));
        });
        accel.selected = value(RANGE_SLEEP_LIST) == 0;
        Control sleep = button(x + half + 8, y + 112, half, 18, tr(value(RANGE_SLEEP_INVERT) == 0
                ? "range.sleep_blacklist" : "range.sleep_whitelist"), () -> {
            if (value(RANGE_SLEEP_LIST) == 0) commit(RANGE_SLEEP_LIST, 1);
            else commit(RANGE_SLEEP_INVERT, 1 - value(RANGE_SLEEP_INVERT));
        });
        sleep.selected = value(RANGE_SLEEP_LIST) != 0;
        int footer = y + Math.max(143, bodyBottom - bodyTop - 21);
        button(x + 5, footer, half, 18, tr("range.history"), () -> open(Tab.HISTORY));
        button(x + half + 8, footer, half, 18, tr("back"), () -> open(Tab.MAIN));
        extent = footer - y + 21;
    }

    private void axis(String axis, int y, Option size, Option offset) {
        int x = contentLeft + 5;
        int inset = contentLeft + contentWidth - 79;
        button(x, y, 18, 18, "-", () -> step(size, -1));
        slider(x + 21, y, Math.max(20, inset - x - 45), 18, size, axis);
        button(inset - 22, y, 18, 18, "+", () -> step(size, 1));
        button(inset, y, 18, 18, "-", () -> step(offset, -1));
        Control number = button(inset + 20, y, 34, 18, tr("range.offset_short", value(offset)), () -> {});
        number.enabled = false;
        button(inset + 56, y, 18, 18, "+", () -> step(offset, 1));
    }

    private void history(boolean machines) {
        history = ClientProxy.snapshot;
        NBTTagList entries = history.getTagList(machines ? "blocks" : "areas", 10);
        int rows = historyRows();
        int pages = Math.max(1, (entries.tagCount() + rows - 1) / rows);
        historyPage = Math.min(historyPage, pages - 1);
        int start = historyPage * rows;
        for (int i = start; i < entries.tagCount() && i < start + rows; i++) {
            NBTTagCompound entry = entries.getCompoundTagAt(i);
            BlockPos pos = BlockPos.fromLong(entry.getLong("pos"));
            int y = contentTop + (i - start) * 27;
            sections.add(new Section(y, 25, pos.getX() + ", " + pos.getY() + ", " + pos.getZ()));
            sections.add(new Section(y + 8, 0, "x" + entry.getInteger("speed") + "   "
                    + (entry.getInteger("time") < 0 ? "∞" : (entry.getInteger("time") + 19) / 20 + "s")));
            if (!machines) {
                button(contentLeft + contentWidth - 56, y + 3, 53, 18, I18n.format("gui.useless_mod.remove"),
                        () -> ModNetwork.send(ModNetwork.Action.REMOVE_AREA, hand, entry));
            }
        }
        if (entries.tagCount() == 0) sections.add(new Section(contentTop + 2, 0, I18n.format("gui.useless_mod.no_areas")));
        int footer = bodyBottom - 20;
        Control previous = button(contentLeft, footer, 25, 18, "<", () -> { historyPage--; layout(); });
        previous.enabled = historyPage > 0;
        Control next = button(contentLeft + 28, footer, 25, 18, ">", () -> { historyPage++; layout(); });
        next.enabled = historyPage + 1 < pages;
        sections.add(new Section(footer + 2, 0, "                " + (historyPage + 1) + "/" + pages));
        button(contentLeft + contentWidth - 72, footer, 72, 18, tr("back"), () -> open(Tab.MAIN));
        extent = bodyBottom - bodyTop;
    }

    private int historyRows() { return Math.max(1, (bodyBottom - bodyTop - 23) / 27); }

    private void summoning() {
        String query = search == null ? "" : search.getText();
        boolean focused = search != null && search.isFocused();
        search = new GuiTextField(0, fontRenderer, contentLeft + 2, bodyTop + 22, contentWidth - 4, 18);
        search.setMaxStringLength(100);
        search.setText(query);
        search.setFocused(focused);
        buildSummonRows();
        toggle(contentLeft + contentWidth - 106, bodyTop, 104, 18, SUMMON, "staff_summon.mode_short", allowed(16));
        sections.add(new Section(bodyTop + 2, 0, tr("staff_summon.selected", selected.size(), 32)));
        int columns = contentWidth >= 355 ? 5 : 3;
        int footer = bodyBottom - (columns == 5 ? 22 : 44);
        summonListTop = bodyTop + 48;
        summonVisibleRows = Math.max(1, (footer - summonListTop - 3) / SUMMON_ROW_HEIGHT);
        summonScroll = MathHelper.clamp(summonScroll, 0, maxSummonScroll());
        sections.add(new Section(bodyTop + 45, 5 + summonVisibleRows * SUMMON_ROW_HEIGHT, ""));
        int rowWidth = contentWidth - (maxSummonScroll() > 0 ? 11 : 6);
        for (int n = 0; n < summonVisibleRows && n + summonScroll < summonRows.size(); n++) {
            SummonRow row = summonRows.get(n + summonScroll);
            String label = row.id == null ? (summonCollapsed(row.group) ? "+ " : "- ") + row.group
                    : (selected.contains(row.id) ? "[x]  " : "[ ]  ") + row.label;
            Control entry = button(contentLeft + 3, summonListTop + n * SUMMON_ROW_HEIGHT, rowWidth, 16, label,
                    () -> { chooseSummon(row); layout(); });
            entry.plain = true;
            entry.help = row.id == null ? row.group : row.id.toString();
            entry.selected = row.id != null && selected.contains(row.id);
        }
        String[] labels = {"staff_summon.select_visible", "staff_summon.clear", "staff_summon.summon", "staff_summon.recall", "back"};
        Runnable[] actions = {this::chooseVisible, () -> { selected.clear(); layout(); }, this::summon,
                () -> ModNetwork.send(ModNetwork.Action.RECALL, hand), () -> open(Tab.MAIN)};
        for (int i = 0; i < actions.length; i++) {
            int row = i / columns;
            int count = Math.min(columns, 5 - row * columns);
            int w = (contentWidth - (count - 1) * 4) / count;
            Control control = button(contentLeft + (i % columns) * (w + 4), footer + row * 22,
                    w, 18, tr(labels[i]), actions[i]);
            if (i == 2) control.enabled = allowed(16) && value(SUMMON) != 0 && !selected.isEmpty();
        }
        extent = bodyBottom - bodyTop;
    }

    private void chooseSummon(SummonRow row) {
        if (row.id == null) {
            if (search.getText().trim().isEmpty() && !collapsedMods.remove(row.group)) collapsedMods.add(row.group);
        } else if (!selected.remove(row.id) && selected.size() < 32) {
            selected.add(row.id);
        }
    }

    private void chooseVisible() {
        for (SummonRow row : summonRows) {
            if (row.id != null && selected.size() < 32) selected.add(row.id);
        }
        layout();
    }

    private void summon() {
        NBTTagCompound payload = new NBTTagCompound();
        List<String> ids = new ArrayList<>();
        for (ResourceLocation id : selected) ids.add(id.toString());
        payload.setString("entities", String.join("\n", ids));
        ModNetwork.send(ModNetwork.Action.SUMMON, hand, payload);
    }

    private void buildSummonRows() {
        SummonSearch.Query query = new SummonSearch.Query(search.getText());
        summonRows.clear();
        List<SummonRow> matches = new ArrayList<>();
        for (EntityEntry entry : ForgeRegistries.ENTITIES.getValuesCollection()) {
            ResourceLocation id = entry.getRegistryName();
            if (id == null || !StaffSummoning.summonable(entry)) continue;
            String label = entityName(entry);
            if (query.text.isEmpty() || query.matches(id.toString(), summonNames.computeIfAbsent(label, SummonSearch.Name::new))) {
                matches.add(new SummonRow(id.getNamespace(), id, label));
            }
        }
        matches.sort(Comparator.comparing((SummonRow row) -> row.group).thenComparing(row -> row.label));
        String group = "";
        for (SummonRow row : matches) {
            if (!group.equals(row.group)) {
                group = row.group;
                summonRows.add(new SummonRow(group, null, ""));
            }
            if (!summonCollapsed(group)) summonRows.add(row);
        }
    }

    private boolean summonCollapsed(String group) {
        return search.getText().trim().isEmpty() && collapsedMods.contains(group);
    }

    private static String entityName(EntityEntry entry) {
        String translation = EntityList.getTranslationName(entry.getRegistryName());
        String key = "entity." + (translation == null ? entry.getName() : translation) + ".name";
        return I18n.hasKey(key) ? I18n.format(key) : entry.getName();
    }

    private void phase() {
        sections.add(new Section(contentTop, 50, tr("phase.enabled")));
        sections.add(new Section(contentTop + 58, 50, tr("phase.interaction")));
        Control flight = button(contentLeft + contentWidth - 67, contentTop + 16, 58, 18, on(value(PHASE) != 0),
                () -> commit(PHASE, 1 - value(PHASE)));
        flight.selected = value(PHASE) != 0;
        flight.enabled = allowed(8);
        Control interaction = button(contentLeft + contentWidth - 67, contentTop + 74, 58, 18, on(value(PHASE_INTERACT) != 0),
                () -> commit(PHASE_INTERACT, 1 - value(PHASE_INTERACT)));
        interaction.selected = value(PHASE_INTERACT) != 0;
        button(contentLeft + contentWidth - 75, contentTop + 124, 75, 20, tr("back"), () -> open(Tab.MAIN));
        extent = 152;
    }

    private void flight() {
        slider(contentLeft, contentTop + 3, contentWidth, 20, FLIGHT_SPEED, "");
        slider(contentLeft, contentTop + 30, contentWidth, 20, FLIGHT_INERTIA, "");
        sections.add(new Section(contentTop + 57, -1, tr("flight.hint")));
        int w = contentWidth / 2 - 2;
        button(contentLeft, contentTop + 85, w, 20, I18n.format("controls.reset"), () -> {
            commit(FLIGHT_SPEED, 100);
            commit(FLIGHT_INERTIA, 100);
        });
        button(contentLeft + w + 4, contentTop + 85, w, 20, I18n.format("gui.done"), () -> open(Tab.MAIN));
        extent = 112;
    }

    private void enchanting() {
        sections.add(new Section(contentTop + 2, 0, tr("staff_apotheosis.stats")));
        slider(contentLeft, contentTop + 19, contentWidth, 18, ENCHANT_BOOST,
                I18n.format("gui.useless_mod.option.enchant_boost"));
        toggle(contentLeft, contentTop + 46, contentWidth, 19, ENCHANT_MARK, "staff_config.master", true);
        extent = 72;
    }

    private boolean allowed(int bit) { return (ClientProxy.snapshot.getInteger("flags") & bit) != 0; }
    private static String on(boolean on) { return tr(on ? "staff_config.on" : "staff_config.off"); }
    private int value(Option option) { return staged.getOrDefault(option, StaffSettings.get(mc.player.getHeldItem(hand), option)); }
    private void step(Option option, int delta) { commit(option, MathHelper.clamp(value(option) + delta, option.min, option.max)); }

    private void commit(Option option, int next) {
        staged.put(option, next);
        ModNetwork.setting(hand, option, next);
        layout();
    }

    private Control toggle(int x, int y, int w, int h, Option option, String label, boolean enabled) {
        Control button = button(x, y, w, h, tr(label, on(value(option) != 0)), () -> commit(option, 1 - value(option)));
        button.selected = value(option) != 0;
        button.enabled = enabled;
        return button;
    }

    private void choice(int x, int y, int w, int h, String label, Option option, int next, boolean enabled) {
        Control button = button(x, y, w, h, label, () -> commit(option, next));
        button.selected = next == value(option);
        button.enabled = enabled;
    }

    private Control button(int x, int y, int w, int h, String label, Runnable action) {
        Control button = new Control(x, y, w, h, label, action);
        controls.add(button);
        return button;
    }

    private void slider(int x, int y, int w, int h, Option option, String label) {
        controls.add(new Slider(x, y, w, h, option, label));
    }

    private int maxScroll() { return Math.max(0, extent - (bodyBottom - bodyTop)); }
    private int maxSummonScroll() { return Math.max(0, summonRows.size() - summonVisibleRows); }

    @Override protected ScrollBar scrollBar() {
        if (tab == Tab.SUMMON) {
            int maximum = maxSummonScroll();
            return maximum > 0 ? new ScrollBar(contentLeft + contentWidth - 6, summonListTop,
                    summonVisibleRows * SUMMON_ROW_HEIGHT, summonScroll, maximum, summonVisibleRows, 8, false) : null;
        }
        int view = bodyBottom - bodyTop;
        int maximum = maxScroll();
        return maximum > 0 && view > 1
                ? new ScrollBar(contentLeft + contentWidth + 2, bodyTop, view, scroll, maximum, view, 12, false) : null;
    }

    @Override
    protected void renderBody(int x, int y, float partialTicks) {
        drawRect(contentLeft - 3, bodyTop + 2, contentLeft - 2, bodyBottom - 2, 0x66203044);
        StaffUi.scissor(contentLeft, bodyTop, contentWidth + 5, bodyBottom - bodyTop);
        try {
            for (Section section : sections) {
                if (section.height > 0) StaffUi.card(contentLeft, section.y, contentWidth, section.height);
                if (section.label.isEmpty()) continue;
                if (section.height == -1) fontRenderer.drawSplitString(section.label, contentLeft, section.y, contentWidth, StaffUi.muted());
                else fontRenderer.drawString(StaffUi.clip(fontRenderer, section.label, contentWidth - 10),
                        contentLeft + 5, section.y + 5, StaffUi.text());
            }
            if (tab == Tab.SUMMON) {
                search.drawTextBox();
                if (search.getText().isEmpty() && !search.isFocused()) {
                    fontRenderer.drawString(tr("staff_summon.search"), contentLeft + 6, bodyTop + 27, StaffUi.muted());
                }
            }
            boolean inside = within(x, y, contentLeft, bodyTop, contentWidth, bodyBottom - bodyTop);
            for (Control control : controls) drawWidget(control, inside ? x : -10000, inside ? y : -10000, partialTicks);
        } finally {
            StaffUi.endScissor();
        }
        for (Control control : sidebar) drawWidget(control, x, y, partialTicks);
        for (Control control : sidebar) if (control.isHovered() && control.help != null) drawHoveringText(control.help, x, y);
        if (y >= bodyTop && y < bodyBottom) {
            for (Control control : controls) if (control.isHovered() && control.help != null) drawHoveringText(control.help, x, y);
        }
    }

    @Override
    protected void bodyClicked(int x, int y, int button) throws IOException {
        if (button != 0 || y < bodyTop || y >= bodyBottom) return;
        if (tab == Tab.SUMMON) search.mouseClicked(x, y, button);
        for (Control control : x < contentLeft ? sidebar : controls) {
            if (!control.mousePressed(mc, x, y)) continue;
            control.playPressSound(mc.getSoundHandler());
            if (control instanceof Slider) {
                movingSlider = (Slider) control;
                movingSlider.choose(x);
            } else {
                control.action.run();
            }
            break;
        }
    }

    @Override
    protected void mouseClickMove(int x, int y, int button, long time) {
        if (movingSlider != null && button == 0) movingSlider.choose(x);
        else super.mouseClickMove(x, y, button, time);
    }

    @Override
    protected void mouseReleased(int x, int y, int button) {
        if (movingSlider != null && button == 0) {
            Slider done = movingSlider;
            movingSlider = null;
            commit(done.option, value(done.option));
        } else super.mouseReleased(x, y, button);
    }

    @Override
    protected void scroll(int x, int y, int delta) {
        if (tab == Tab.SUMMON) {
            if (within(x, y, contentLeft, summonListTop, contentWidth, summonVisibleRows * SUMMON_ROW_HEIGHT)) {
                setScrollPosition(summonScroll - Integer.signum(delta));
            }
        } else if (x >= contentLeft) {
            setScrollPosition(scroll - Integer.signum(delta) * 20);
        }
    }

    @Override protected void setScrollPosition(int position) {
        if (tab == Tab.SUMMON) {
            int next = MathHelper.clamp(position, 0, maxSummonScroll());
            if (summonScroll == next) return;
            summonScroll = next;
        } else {
            int next = MathHelper.clamp(position, 0, maxScroll());
            if (scroll == next) return;
            scroll = next;
        }
        layout();
    }

    @Override
    protected void keyTyped(char typed, int key) throws IOException {
        if (key == Keyboard.KEY_TAB && isCtrlKeyDown()) {
            List<Tab> tabs = tabs();
            open(tabs.get(Math.floorMod(tabs.indexOf(tab) + (isShiftKeyDown() ? -1 : 1), tabs.size())));
        } else if (key != Keyboard.KEY_ESCAPE && tab == Tab.SUMMON && search.textboxKeyTyped(typed, key)) {
            summonScroll = 0;
            layout();
        } else super.keyTyped(typed, key);
    }

    @Override public void updateScreen() {
        if (!StaffSettings.isStaff(mc.player.getHeldItem(hand))) mc.displayGuiScreen(null);
        else if ((tab == Tab.HISTORY || tab == Tab.MACHINES) && history != ClientProxy.snapshot) layout();
        else if (tab == Tab.SUMMON && search != null) search.updateCursorCounter();
    }

    @Override public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        super.onGuiClosed();
    }

    private static final class Section {
        final int y, height;
        final String label;
        Section(int y, int height, String label) { this.y = y; this.height = height; this.label = label; }
    }

    private static class Control extends StaffUi.Button {
        final Runnable action;
        String help;
        boolean plain;
        Control(int x, int y, int w, int h, String label, Runnable action) {
            super(0, x, y, w, h, label);
            this.action = action;
        }
        @Override public void drawButton(net.minecraft.client.Minecraft mc, int x, int y, float partialTicks) {
            if (!plain) {
                super.drawButton(mc, x, y, partialTicks);
                return;
            }
            hovered = within(x, y, this.x, this.y, width, height);
            if (hovered || selected) StaffUi.round(this.x, this.y, width, height, StaffUi.ae() ? 0 : 4,
                    selected ? 0x70417eac : 0x306f7982);
            mc.fontRenderer.drawString(StaffUi.clip(mc.fontRenderer, displayString, width - 8),
                    this.x + 4, this.y + 4, StaffUi.text());
        }
    }

    private final class Slider extends Control {
        final Option option;
        final String label;
        Slider(int x, int y, int w, int h, Option option, String label) {
            super(x, y, w, h, "", () -> {});
            this.option = option;
            this.label = label;
        }
        void choose(int mouseX) {
            double fraction = MathHelper.clamp((mouseX - x - 4.0) / Math.max(1, width - 8), 0, 1);
            int next = option == FLIGHT_SPEED ? (int) Math.round(Math.pow(10, fraction * 2 - 1) * 100)
                    : option.min + (int) Math.round(fraction * (option.max - option.min));
            staged.put(option, next);
        }
        @Override public void drawButton(net.minecraft.client.Minecraft mc, int mx, int my, float partialTicks) {
            int current = value(option);
            if (option == FLIGHT_SPEED) displayString = tr("flight.speed", String.format(Locale.ROOT, "%.2f", current / 100.0));
            else if (option == FLIGHT_INERTIA) displayString = tr("flight.inertia", current);
            else displayString = label + "  " + current;
            super.drawButton(mc, mx, my, partialTicks);
            double fraction = option == FLIGHT_SPEED ? (Math.log10(current / 100.0) + 1) / 2
                    : (current - option.min) / (double) (option.max - option.min);
            int knob = x + 4 + (int) Math.round(fraction * (width - 11));
            StaffUi.round(knob, y + height - 5, 4, 3, 1, StaffUi.ae() ? StaffUi.AE_HIGHLIGHT : StaffUi.ACCENT);
        }
    }

    private static final class SummonRow {
        final String group;
        final ResourceLocation id;
        final String label;
        SummonRow(String group, ResourceLocation id, String label) { this.group = group; this.id = id; this.label = label; }
    }
}
