package com.sorrowmist.useless.client;

import com.sorrowmist.useless.client.ToolLayout.Group;
import com.sorrowmist.useless.client.ToolLayout.Module;
import com.sorrowmist.useless.client.ToolLayout.Page;
import com.sorrowmist.useless.compat.AstralConstellations;
import com.sorrowmist.useless.network.ModNetwork;
import com.sorrowmist.useless.staff.StaffSettings;
import com.sorrowmist.useless.staff.StaffSettings.Option;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.GuiYesNo;
import net.minecraft.client.resources.I18n;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.input.Keyboard;

import static com.sorrowmist.useless.staff.StaffSettings.Option.*;

final class ToolScreen extends StaffWindow {
    private static final int HEADER = 25, GAP = 8;
    private final EnumHand hand;
    private final List<Card> cards = new ArrayList<>();
    private final List<ToolButton> toolbar = new ArrayList<>();
    private final List<ToolButton> modules = new ArrayList<>();
    private final List<NameField> names = new ArrayList<>();
    private ToolLayout toolLayout;
    private boolean editing;
    private boolean constellationMenu;
    private Group dragging;
    private ToolButton moving;
    private String status = "";
    private String constellation;
    private int toolScroll;
    private int contentTop, contentBottom, scroll, maxScroll;

    ToolScreen(EnumHand hand) {
        super(480, 320, 300, 170);
        this.hand = hand;
        StaffUiState state = StaffUiState.get();
        if (state.toolLayout != null) {
            try { toolLayout = ToolLayout.load(state.toolLayout); }
            catch (IllegalArgumentException ignored) {}
        }
        if (toolLayout == null) toolLayout = ToolLayout.defaults(state.toolGroups);
    }

    private static String t(String key, Object... args) { return I18n.format("gui.useless_mod.mode_config." + key, args); }
    @Override protected StaffUiState.Window preferences() { return StaffUiState.get().tools; }
    @Override protected String windowTitle() { return t("title"); }
    @Override protected boolean showFrameControls() { return false; }

    @Override protected void layout() {
        toolbar.clear();
        modules.clear();
        cards.clear();
        names.clear();
        int right = left + windowWidth - 10;
        int y = top + 5;
        if (constellationMenu) {
            layoutConstellations(right, y);
            return;
        }
        int actionWidth = editing ? 50 : 70;
        toolbar.add(new ToolButton(right - actionWidth, y, actionWidth, 14, t(editing ? "done" : "edit"), () -> {
            editing = !editing;
            if (!editing) saveLayout();
            layout();
        }));
        Keyboard.enableRepeatEvents(editing);
        int navigation = right - actionWidth;
        if (toolLayout.pages.size() > 1) {
            ToolButton before = new ToolButton(navigation - 44, y, 18, 14, "<", () -> page(-1));
            ToolButton after = new ToolButton(navigation - 22, y, 18, 14, ">", () -> page(1));
            before.enabled = toolLayout.selectedPage > 0;
            after.enabled = toolLayout.selectedPage < toolLayout.pages.size() - 1;
            toolbar.add(before);
            toolbar.add(after);
            navigation -= 44;
        }
        styleButton(navigation - 60, y);
        Page page = toolLayout.page();
        int titleWidth = Math.min(110, fontRenderer.getStringWidth(windowTitle()) + 12);
        int pageX = left + titleWidth + 10;
        int pageWidth = navigation - 64 - pageX;
        contentTop = top + HEADER;
        if (editing && pageWidth < 50) {
            pageX = left + 10;
            pageWidth = Math.min(150, windowWidth - 20);
            y += 19;
            contentTop += 19;
        }
        if (editing) {
            names.add(new NameField(pageX, y, Math.min(150, pageWidth), page.name, value -> page.name = value, false));
        } else if (pageWidth >= 32) {
            ToolButton current = new ToolButton(pageX, y, Math.min(84, pageWidth), 14, page.name, () -> {});
            current.selected = true;
            toolbar.add(current);
        }
        contentBottom = top + windowHeight - (editing ? 25 : 8);
        int columnsStart = contentTop + 4;
        int available = windowWidth - 24;
        if (editing) {
            columnsStart += card(null, toolLayout.unassigned, left + 10, columnsStart - scroll, available) + GAP;
        }
        int cardWidth = (available - GAP) / 2;
        int[] bottoms = {columnsStart, columnsStart};
        for (Group group : page.groups) {
            if (!editing && group.modules.stream().noneMatch(id -> Module.find(id) != null)) continue;
            int col = bottoms[0] <= bottoms[1] ? 0 : 1;
            int x = left + 10 + col * (cardWidth + GAP);
            bottoms[col] += card(group, group.modules, x, bottoms[col] - scroll, cardWidth) + GAP;
        }
        maxScroll = Math.max(0, Math.max(bottoms[0], bottoms[1]) - contentBottom);
        if (scroll > maxScroll) {
            scroll = maxScroll;
            layout();
            return;
        }
        if (editing) footer();
    }

    private void styleButton(int x, int y) {
        toolbar.add(new ToolButton(x, y, 56, 14, StaffUi.styleLabel(), () -> {
            StaffUiState state = StaffUiState.get();
            state.aeStyle = !state.aeStyle;
            state.save();
            layout();
        }));
    }

    private void layoutConstellations(int right, int y) {
        toolbar.add(new ToolButton(right - 70, y, 70, 14, t("constellation_back"), this::closeConstellationMenu));
        styleButton(right - 130, y);
        contentTop = top + HEADER;
        contentBottom = top + windowHeight - 8;
        List<String> choices = AstralConstellations.choices();
        int rows = (choices.size() + 1) / 2;
        int height = 27 + rows * 20 + Math.max(0, rows - 1) * 4;
        maxScroll = Math.max(0, contentTop + 4 + height - contentBottom);
        scroll = Math.min(scroll, maxScroll);
        Card card = new Card(null, Collections.emptyList(), left + 10, contentTop + 4 - scroll, windowWidth - 24, height);
        cards.add(card);
        int cell = (card.width - 16) / 2;
        for (int i = 0; i < choices.size(); i++) {
            String choice = choices.get(i);
            ToolButton button = new ToolButton(card.x + 6 + i % 2 * (cell + 4), card.y + 21 + i / 2 * 24,
                    cell, 20, I18n.format(choice), () -> {
                        constellation = choice;
                        closeConstellationMenu();
                    });
            button.selected = choice.equals(constellation);
            modules.add(button);
        }
    }

    private int card(Group group, List<String> order, int x, int y, int width) {
        List<Module> included = new ArrayList<>();
        for (String id : order) {
            Module module = Module.find(id);
            if (module != null && module.available()) included.add(module);
        }
        int columns = width >= 153 && included.size() > 1 ? 2 : 1;
        int rows = (included.size() + columns - 1) / columns;
        int height = 23 + rows * 20 + Math.max(0, rows - 1) * 4 + 4;
        Card card = new Card(group, order, x, y, width, height);
        cards.add(card);
        if (editing && group != null) {
            names.add(new NameField(x + 7, y + 3, width - 33, group.name, value -> group.name = value, true));
            ToolButton remove = new ToolButton(x + width - 20, y + 3, 15, 14, "×", () -> {
                toolLayout.page().groups.remove(group);
                toolLayout.unassigned.addAll(group.modules);
                layout();
            });
            modules.add(remove);
        }
        int cell = (width - 12 - (columns - 1) * 4) / columns;
        for (int i = 0; i < included.size(); i++) {
            Module module = included.get(i);
            boolean astral = module == Module.ASTRAL;
            if (astral && constellation == null) constellation = AstralConstellations.current(mc.world);
            int current = astral ? 0 : value(module.option);
            String label = moduleLabel(module, current);
            int bx = x + 6 + i % columns * (cell + 4);
            int by = y + 21 + i / columns * 24;
            boolean gear = !editing && (module == Module.AOE || module == Module.CHAIN);
            boolean applyConstellation = astral && !editing;
            int secondary = applyConstellation ? 44 : gear ? 33 : 0;
            ToolButton button = new ToolButton(bx, by, cell - (secondary > 0 ? secondary + 3 : 0), 20, label, () -> {
                if (astral) {
                    constellationMenu = true;
                    toolScroll = scroll;
                    scroll = 0;
                } else cycle(module, current);
                layout();
            });
            button.selected = module.selection >= 0 && current == module.selection;
            button.order = order;
            button.module = module;
            modules.add(button);
            if (applyConstellation) {
                ToolButton apply = new ToolButton(bx + cell - secondary, by, secondary, 20, t("constellation_apply"), () -> {
                    NBTTagCompound payload = new NBTTagCompound();
                    payload.setString("constellation", constellation);
                    ModNetwork.send(ModNetwork.Action.APPLY_CONSTELLATION, hand, payload);
                });
                apply.enabled = !constellation.isEmpty();
                modules.add(apply);
            } else if (gear) {
                ToolButton settings = new ToolButton(bx + cell - 33, by, 33, 20, "⚙", () -> mc.displayGuiScreen(
                        module == Module.AOE ? UselessConfigScreen.areaDamage(this) : new ChainSettingsScreen(this, hand)));
                settings.help = I18n.format(module == Module.AOE ? "gui.useless_mod.staff_ui.area_damage_settings"
                        : "gui.useless_mod.staff_ui.chain_settings");
                modules.add(settings);
            }
        }
        return height;
    }

    private void footer() {
        int w = Math.min(58, (windowWidth - 36) / 5);
        int x = left + 10, y = top + windowHeight - 19;
        toolbar.add(new ToolButton(x, y, w, 14, t("add_page"), () -> {
            if (toolLayout.pages.size() >= ToolLayout.PAGE_LIMIT) return;
            toolLayout.pages.add(new Page("Page " + (toolLayout.pages.size() + 1)));
            toolLayout.selectedPage = toolLayout.pages.size() - 1;
            scroll = 0;
            layout();
        }));
        ToolButton delete = new ToolButton(x + w + 4, y, w, 14, t("delete_page"), () -> confirm(
                t("delete_page"), toolLayout.page().name, () -> {
                    for (Group group : toolLayout.page().groups) toolLayout.unassigned.addAll(group.modules);
                    toolLayout.pages.remove(toolLayout.selectedPage);
                    toolLayout.selectedPage = Math.min(toolLayout.selectedPage, toolLayout.pages.size() - 1);
                    scroll = 0;
                }));
        delete.enabled = toolLayout.pages.size() > 1;
        toolbar.add(delete);
        toolbar.add(new ToolButton(x + 2 * (w + 4), y, w, 14, t("add_group"), () -> {
            List<Group> groups = toolLayout.page().groups;
            if (groups.size() < ToolLayout.GROUP_LIMIT) groups.add(new Group(t("new_group", groups.size() + 1)));
            layout();
        }));
        toolbar.add(new ToolButton(x + 3 * (w + 4), y, w, 14, t("export"), () -> {
            setClipboardString(toolLayout.json());
            status = t("exported");
        }));
        toolbar.add(new ToolButton(x + 4 * (w + 4), y, w, 14, t("import"), () -> {
            try {
                ToolLayout incoming = ToolLayout.load(getClipboardString());
                confirm(t("import"), t("import_confirm"), () -> {
                    toolLayout = incoming;
                    scroll = 0;
                });
            } catch (IllegalArgumentException invalid) {
                status = t("invalid_layout");
            }
        }));
    }

    private void confirm(String title, String detail, Runnable accepted) {
        mc.displayGuiScreen(new GuiYesNo((result, id) -> {
            if (result) {
                accepted.run();
                saveLayout();
            }
            mc.displayGuiScreen(this);
        }, title, detail, 0));
    }

    private void page(int direction) {
        toolLayout.selectedPage = MathHelper.clamp(toolLayout.selectedPage + direction, 0, toolLayout.pages.size() - 1);
        scroll = 0;
        layout();
    }

    private int value(Option option) {
        if (option == AUTO_CLICK) return ClientProxy.autoClick ? 1 : 0;
        return StaffSettings.get(mc.player.getHeldItem(hand), option);
    }

    private String moduleLabel(Module module, int current) {
        String name = I18n.format("tooltip.useless_mod." + module.label);
        if (module == Module.ASTRAL) return editing || constellation.isEmpty() ? name
                : t("constellation_choice", I18n.format(constellation));
        if (module.selection >= 0) return name;
        String state = I18n.format(current == 0 ? "tooltip.useless_mod.disable" : "tooltip.useless_mod.enable");
        if (module == Module.TILL_SOIL) state = "§e" + I18n.format(current == 0
                ? "tooltip.useless_mod.beef_farmland_state.shovel" : "tooltip.useless_mod.beef_farmland_state.hoe");
        if (module == Module.CHAIN) return I18n.format("gui.useless_mod.staff_ui.chain_state", state);
        return t("state", name, state);
    }

    private void closeConstellationMenu() {
        constellationMenu = false;
        scroll = toolScroll;
        layout();
    }

    private void cycle(Module module, int current) {
        Option option = module.option;
        int next = module.selection >= 0 ? module.selection : 1 - current;
        if ((option == BUILD_CORE || option == WRENCH) && current == next) next = 0;
        if (option == AUTO_CLICK) ClientProxy.autoClick = next != 0;
        else {
            StaffSettings.changeMode(mc.player.getHeldItem(hand), option, next);
            ModNetwork.setting(hand, option, next);
        }
    }

    @Override protected void renderBody(int x, int y, float partialTicks) {
        StaffUi.scissor(left + 7, contentTop, windowWidth - 15, contentBottom - contentTop);
        try {
            for (Card card : cards) {
                StaffUi.card(card.x, card.y, card.width, card.height);
                if (!editing || card.group == null) {
                    String label = constellationMenu ? I18n.format("tooltip.useless_mod.astral_constellation_mode")
                            : card.group == null ? t("unassigned") : card.group.name;
                    fontRenderer.drawString(StaffUi.clip(fontRenderer, label, card.width - 12), card.x + 6, card.y + 6, StaffUi.text());
                }
                if (card.group != null && dragging == card.group || moving != null && card.contains(x, y)) {
                    StaffUi.round(card.x + 3, card.y + 2, card.width - 6, 15, 4, 0x30417eac);
                }
            }
            for (NameField name : names) if (name.body) name.field.drawTextBox();
            for (ToolButton button : modules) drawWidget(button, y >= contentTop && y < contentBottom ? x : -10000, y, partialTicks);
        } finally {
            StaffUi.endScissor();
        }
        for (NameField name : names) if (!name.body) name.field.drawTextBox();
        for (ToolButton button : toolbar) drawWidget(button, x, y, partialTicks);
        if (y >= contentTop && y < contentBottom) {
            for (ToolButton button : modules) {
                if (button.help != null && button.isHovered()) drawHoveringText(button.help, x, y);
            }
        }
        if (!status.isEmpty()) fontRenderer.drawString(StaffUi.clip(fontRenderer, status, windowWidth - 16),
                left + 8, contentBottom - 7, StaffUi.text());
        if (moving != null) {
            StaffUi.card(x + 8, y + 6, moving.getButtonWidth(), 20);
            fontRenderer.drawString(StaffUi.clip(fontRenderer, moving.displayString, moving.getButtonWidth() - 8),
                    x + 12, y + 12, StaffUi.text());
        }
    }

    @Override protected boolean titleClicked(int x, int y, int mouseButton) {
        if (mouseButton != 0) return false;
        status = "";
        for (NameField name : names) name.field.mouseClicked(x, y, mouseButton);
        for (NameField name : names) if (!name.body && name.field.isFocused()) return true;
        for (ToolButton button : toolbar) {
            if (button.mousePressed(mc, x, y)) {
                button.playPressSound(mc.getSoundHandler());
                button.action.run();
                return true;
            }
        }
        return false;
    }

    @Override protected void bodyClicked(int x, int y, int mouseButton) {
        if (mouseButton != 0 || y < contentTop || y >= contentBottom) return;
        for (ToolButton button : modules) {
            if (!button.mousePressed(mc, x, y)) continue;
            if (editing && button.module != null) moving = button;
            else {
                button.playPressSound(mc.getSoundHandler());
                button.action.run();
            }
            return;
        }
        if (editing) {
            for (NameField name : names) if (name.body && name.field.isFocused()) return;
            for (Card card : cards) if (card.group != null && card.contains(x, y)) { dragging = card.group; return; }
        }
    }

    @Override protected void mouseReleased(int x, int y, int mouseButton) {
        if (mouseButton != 0 || moving == null && dragging == null) {
            super.mouseReleased(x, y, mouseButton);
            return;
        }
        if (y >= contentTop && y < contentBottom) {
            for (Card card : cards) {
                if (!card.contains(x, y)) continue;
                if (moving != null) {
                    if (moving.order == card.order || card.order.size() < (card.group == null ? 128 : 32)) {
                        int index = card.order.size();
                        for (ToolButton widget : modules) {
                            if (widget.module != null && widget.order == card.order && widget.mousePressed(mc, x, y)) {
                                index = card.order.indexOf(widget.module.id);
                                break;
                            }
                        }
                        int old = moving.order.indexOf(moving.module.id);
                        if (moving.order == card.order && old < index) index--;
                        moving.order.remove(old);
                        card.order.add(index, moving.module.id);
                    }
                } else if (card.group != null && card.group != dragging) {
                    List<Group> groups = toolLayout.page().groups;
                    int index = groups.indexOf(card.group);
                    groups.remove(dragging);
                    groups.add(index, dragging);
                }
                break;
            }
        }
        moving = null;
        dragging = null;
        layout();
    }

    @Override protected void scroll(int x, int y, int delta) {
        if (y >= contentTop && y < contentBottom) setScrollPosition(scroll - Integer.signum(delta) * 21);
    }

    @Override protected ScrollBar scrollBar() {
        int view = contentBottom - contentTop;
        return maxScroll > 0 && view > 1
                ? new ScrollBar(left + windowWidth - 9, contentTop, view, scroll, maxScroll, view, 20, true) : null;
    }

    @Override protected void setScrollPosition(int position) {
        int next = MathHelper.clamp(position, 0, maxScroll);
        if (scroll == next) return;
        scroll = next;
        layout();
    }

    @Override protected void keyTyped(char typed, int code) throws IOException {
        if (constellationMenu && code == Keyboard.KEY_ESCAPE) {
            closeConstellationMenu();
            return;
        }
        if (editing && code != Keyboard.KEY_ESCAPE) {
            for (NameField name : names) {
                if (name.field.textboxKeyTyped(typed, code)) {
                    if (!name.field.getText().trim().isEmpty()) name.commit.accept(name.field.getText());
                    return;
                }
            }
        }
        super.keyTyped(typed, code);
    }

    private void saveLayout() {
        StaffUiState state = StaffUiState.get();
        state.toolLayout = toolLayout.json();
        state.toolGroups = null;
        state.save();
    }

    @Override public void updateScreen() {
        if (mc.player == null || !StaffSettings.isStaff(mc.player.getHeldItem(hand))) {
            mc.displayGuiScreen(null);
            return;
        }
        for (NameField name : names) name.field.updateCursorCounter();
    }

    @Override public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        saveLayout();
        super.onGuiClosed();
    }

    private final class NameField {
        final GuiTextField field;
        final Consumer<String> commit;
        final boolean body;
        NameField(int x, int y, int width, String text, Consumer<String> commit, boolean body) {
            field = new GuiTextField(0, fontRenderer, x, y, width, 14);
            field.setMaxStringLength(ToolLayout.NAME_LIMIT);
            field.setText(text);
            this.commit = commit;
            this.body = body;
        }
    }

    private static final class Card {
        final Group group;
        final List<String> order;
        final int x, y, width, height;
        Card(Group group, List<String> order, int x, int y, int width, int height) {
            this.group = group;
            this.order = order;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }
        boolean contains(int mouseX, int mouseY) { return within(mouseX, mouseY, x, y, width, height); }
    }

    private static final class ToolButton extends StaffUi.Button {
        final Runnable action;
        Module module;
        List<String> order;
        String help;
        ToolButton(int x, int y, int w, int h, String title, Runnable action) {
            super(0, x, y, w, h, title);
            this.action = action;
        }
    }
}
