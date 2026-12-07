package com.sorrowmist.useless.client;

import com.sorrowmist.useless.network.ModNetwork;
import com.sorrowmist.useless.staff.StaffRules;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

final class ChainSettingsScreen extends StaffWindow {
    private final ToolScreen parent;
    private final EnumHand hand;
    private final StaffUiState.Window window = new StaffUiState.Window(410, 260);
    private final List<List<String>> groups = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private GuiTextField input;
    private int selected = -1, groupScroll, memberScroll;
    private int x0, y0, half, lines;
    private String status = "";

    ChainSettingsScreen(ToolScreen parent, EnumHand hand) {
        super(410, 260, 300, 160);
        this.parent = parent;
        this.hand = hand;
        NBTTagList entries = ClientProxy.snapshot.getTagList("chain_groups", 10);
        for (int i = 0; i < entries.tagCount(); i++) {
            NBTTagList members = entries.getCompoundTagAt(i).getTagList("members", 8);
            List<String> list = new ArrayList<>();
            for (int j = 0; j < members.tagCount(); j++) list.add(members.getStringTagAt(j));
            groups.add(list);
        }
        if (!groups.isEmpty()) selected = 0;
    }

    private static String t(String key, Object... args) { return I18n.format("gui.useless_mod.chain_group." + key, args); }
    @Override protected StaffUiState.Window preferences() { return window; }
    @Override protected String windowTitle() { return t("title"); }
    @Override protected boolean showFrameControls() { return false; }

    @Override protected void layout() {
        Keyboard.enableRepeatEvents(true);
        buttonList.clear();
        actions.clear();
        x0 = left + 10;
        y0 = top + 43;
        half = (windowWidth - 28) / 2;
        int right = x0 + half + 8;
        lines = Math.max(1, (top + windowHeight - 72 - y0) / 17);
        int lower = top + windowHeight - 48;
        GuiButton plus = button(x0, lower, half / 2 - 2, t("add_group"), () -> {
            groups.add(new ArrayList<>());
            selected = groups.size() - 1;
            groupScroll = Math.max(0, groups.size() - lines);
            memberScroll = 0;
            layout();
            save();
        });
        plus.enabled = groups.size() < StaffRules.GROUP_LIMIT;
        GuiButton minus = button(x0 + half / 2 + 2, lower, half / 2 - 2, t("remove_group"), () -> {
            groups.remove(selected);
            selected = Math.min(selected, groups.size() - 1);
            groupScroll = Math.min(groupScroll, Math.max(0, groups.size() - lines));
            memberScroll = 0;
            layout();
            save();
        });
        minus.enabled = selected >= 0;
        button(right + half - 60, lower, 60, t("add_entry"), this::add);
        button(left + windowWidth - 83, lower + 24, 73, I18n.format("gui.done"), this::close);
        String text = input == null ? "" : input.getText();
        input = new GuiTextField(0, fontRenderer, right, lower, half - 65, 17);
        input.setMaxStringLength(StaffRules.RULE_LENGTH_LIMIT);
        input.setText(text);
    }

    private GuiButton button(int x, int y, int width, String text, Runnable action) {
        GuiButton button = new StaffUi.Button(actions.size(), x, y, width, 18, text);
        actions.add(action);
        buttonList.add(button);
        return button;
    }

    private void add() {
        if (selected < 0) { status = t("error.no_group"); return; }
        String member = input.getText().trim();
        List<String> list = groups.get(selected);
        if (!StaffRules.validRule(member)) { status = t("error.invalid"); return; }
        if (list.contains(member)) { status = t("error.duplicate"); return; }
        if (list.size() >= StaffRules.MEMBERS_LIMIT || groups.stream().mapToInt(List::size).sum() >= 128) return;
        list.add(member);
        input.setText("");
        status = "";
        memberScroll = Math.max(0, list.size() - lines);
        save();
    }

    private void save() {
        NBTTagCompound payload = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        for (List<String> group : groups) {
            NBTTagCompound entry = new NBTTagCompound();
            NBTTagList members = new NBTTagList();
            group.forEach(value -> members.appendTag(new NBTTagString(value)));
            entry.setTag("members", members);
            list.appendTag(entry);
        }
        payload.setTag("groups", list);
        ModNetwork.send(ModNetwork.Action.CHAIN_GROUPS, hand, payload);
    }

    private void close() { mc.displayGuiScreen(parent); }

    @Override protected void renderBody(int x, int y, float partialTicks) {
        int right = x0 + half + 8;
        StaffUi.card(x0, y0, half, lines * 17 + 6);
        StaffUi.card(right, y0, half, lines * 17 + 6);
        fontRenderer.drawString(t("group_label"), x0, y0 - 12, StaffUi.text());
        fontRenderer.drawString(t("entry_label"), right, y0 - 12, StaffUi.text());
        for (int i = groupScroll; i < Math.min(groups.size(), groupScroll + lines); i++) {
            int y1 = y0 + (i - groupScroll) * 17 + 3;
            if (i == selected) StaffUi.round(x0 + 2, y1, half - 4, 16, 4, 0x70509cdb);
            fontRenderer.drawString(I18n.format("gui.useless_mod.mode_config.new_group", i + 1), x0 + 5, y1 + 4, StaffUi.text());
        }
        if (selected >= 0) {
            List<String> members = groups.get(selected);
            for (int i = memberScroll; i < Math.min(members.size(), memberScroll + lines); i++) {
                int y1 = y0 + (i - memberScroll) * 17 + 3;
                fontRenderer.drawString(StaffUi.clip(fontRenderer, members.get(i), half - 22), right + 5, y1 + 4, StaffUi.text());
                fontRenderer.drawString("×", right + half - 13, y1 + 4, StaffUi.muted());
            }
        }
        if (!status.isEmpty()) fontRenderer.drawString(StaffUi.clip(fontRenderer, status, windowWidth - 90),
                x0, top + windowHeight - 19, 0xffff7373);
        for (GuiButton button : buttonList) drawWidget(button, x, y, partialTicks);
        input.drawTextBox();
        if (input.getText().isEmpty() && !input.isFocused()) {
            fontRenderer.drawString(StaffUi.clip(fontRenderer, t("entry_hint"), half - 71), right + 4,
                    top + windowHeight - 43, StaffUi.muted());
        }
    }

    @Override protected void bodyClicked(int x, int y, int mouseButton) throws IOException {
        input.mouseClicked(x, y, mouseButton);
        if (mouseButton == 0 && y >= y0 + 3 && y < y0 + 3 + lines * 17) {
            int row = (y - y0 - 3) / 17;
            if (x >= x0 && x < x0 + half && row + groupScroll < groups.size()) {
                selected = groupScroll + row;
                memberScroll = 0;
            } else if (selected >= 0 && x >= x0 + half * 2 - 8 && x < x0 + half * 2 + 8) {
                List<String> list = groups.get(selected);
                if (row + memberScroll < list.size()) {
                    list.remove(row + memberScroll);
                    memberScroll = Math.min(memberScroll, Math.max(0, list.size() - lines));
                    save();
                }
            }
        }
        super.bodyClicked(x, y, mouseButton);
    }

    @Override protected void actionPerformed(GuiButton button) { actions.get(button.id).run(); }
    @Override protected void keyTyped(char typed, int key) throws IOException {
        if (key == Keyboard.KEY_ESCAPE) close();
        else if (key == Keyboard.KEY_RETURN && input.isFocused()) add();
        else if (!input.textboxKeyTyped(typed, key)) super.keyTyped(typed, key);
    }
    @Override protected void scroll(int x, int y, int delta) {
        if (x < x0 + half && y >= y0) groupScroll = MathHelper.clamp(groupScroll - Integer.signum(delta), 0, Math.max(0, groups.size() - lines));
        else if (selected >= 0 && y >= y0) memberScroll = MathHelper.clamp(memberScroll - Integer.signum(delta), 0,
                Math.max(0, groups.get(selected).size() - lines));
    }
    @Override public void updateScreen() { input.updateCursorCounter(); }
    @Override public void onGuiClosed() { Keyboard.enableRepeatEvents(false); }
}
