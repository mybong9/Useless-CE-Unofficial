package com.sorrowmist.useless.client.gui;




import com.sorrowmist.useless.init.ModNetwork;
import com.sorrowmist.uselesscore.api.component.CoreItemComponents;
import com.mojang.blaze3d.platform.InputConstants;
import com.sorrowmist.uselesscore.api.enums.tool.ConstructionWandCoreMode;
import com.sorrowmist.uselesscore.api.enums.tool.EnchantMode;
import com.sorrowmist.uselesscore.api.enums.tool.ToolTypeMode;
import com.sorrowmist.useless.client.BeefAutoClicker;
import com.sorrowmist.useless.content.menus.ChainGroupMenu;
import com.sorrowmist.useless.core.common.KeyBindings;
import com.sorrowmist.uselesscore.api.component.UselessComponents;
import com.sorrowmist.useless.core.config.BeefToolProtectionManager;
import com.sorrowmist.useless.core.config.ChainGroupManager;
import com.sorrowmist.useless.content.items.EndlessBeafItem;
import com.sorrowmist.useless.data.BeefToolLayout;
import com.sorrowmist.useless.data.BeefToolModuleRegistry;
import com.sorrowmist.useless.network.BeefToolLayoutRequestPacket;
import com.sorrowmist.useless.network.BeefToolLayoutUpdatePacket;
import com.sorrowmist.useless.network.ConstructionWandCorePacket;
import com.sorrowmist.useless.network.EnchantmentSwitchPacket;
import com.sorrowmist.useless.network.ModeTogglePacket;
import com.sorrowmist.useless.network.ToolTypeModeSwitchPacket;
import com.sorrowmist.useless.utils.UselessItemUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class ModeWheelScreen extends Screen {
    /** Dark glass tokens matching the multiblock machine interfaces. */
    private static int textColor() { return StaffGlass.textColor(); }
    private static int mutedColor() { return StaffGlass.mutedColor(); }
    private static int subtleColor() { return StaffGlass.aeStyle() ? OriginalAeStaffStyle.SUBTLE : StaffGlass.mutedColor(); }
    private static final int HIGHLIGHT_COLOR = 0xFF4A5664;
    private static final int PANEL_COLOR = 0xFF353E49;
    private static final int SLOT_COLOR = 0x99303A46;
    private static final int SLOT_SHADOW_COLOR = 0xCC202A33;
    private static final int ERROR_TEXT_COLOR = 0xFFFF9297;

    private static void drawPanel(GuiGraphics graphics, int left, int top, int width, int height) {
        StaffGlass.panel(graphics, left, top, width, height);
    }

    private static void drawInset(GuiGraphics graphics, int left, int top, int right, int bottom) {
        StaffGlass.card(graphics, left, top, right - left, bottom - top);
    }
    private static final int PANEL_MAX_WIDTH = 480;
    private static final int PANEL_MARGIN = 10;
    private static final int SCROLLBAR_SPACE = 10;
    private static final int HEADER_HEIGHT = 42;
    private static final int NORMAL_FOOTER_HEIGHT = 20;
    private static final int EDITOR_FOOTER_HEIGHT = 38;
    private static final int CONTENT_PADDING = 4;
    private static final int CARD_GAP = 8;
    private static final int CARD_HEADER_HEIGHT = 22;
    private static final int CARD_BOTTOM_PADDING = 6;
    private static final int MODULE_HEIGHT = 20;
    private static final int MODULE_GAP = 4;
    private static final int MIN_MODE_WIDTH = 50;
    private static final int SETTINGS_WIDTH = 34;
    private static final int SETTINGS_GAP = 3;
    private PressableAE2Button chainSettingsButton, areaDamageSettingsButton;
    private BeefToolLayout.Group resizingGroup;
    private int groupStartWidth,groupStartHeight;
    private boolean movingPanel;
    private double panelGrabX,panelGrabY;
    private boolean resizingPanel;
    private double resizeStartX, resizeStartY;
    private int resizeStartWidth, resizeStartHeight, resizeLeft = -1, resizeTop = -1;
    private static final int PAGE_TAB_HEIGHT = 15;
    private static final int PAGE_TAB_WIDTH = 82;
    private static final int DRAG_THRESHOLD = 4;
    private static final int DESIGN_HEIGHT = 320;

    private final List<PressableAE2Button> toolbarButtons = new ArrayList<>();
    private final List<ModeButton> modeButtons = new ArrayList<>();
    private final List<GroupNameField> groupNameFields = new ArrayList<>();
    private final List<CardLayout> cardLayouts = new ArrayList<>();
    private final List<ModuleLayout> moduleLayouts = new ArrayList<>();
    private final List<Rect> pageTabRects = new ArrayList<>();

    private ItemStack targetItem;
    private BeefToolLayout layout = BeefToolModuleRegistry.defaultLayout();
    private EditBox pageNameField;
    private DragState drag;
    private final java.util.Map<BeefToolLayout.Group,float[]> animatedGroups = new java.util.IdentityHashMap<>();
    private float[] visual(CardLayout card) {
        BeefToolLayout.Group group=groupAt(card.pageIndex(),card.groupIndex());
        if(group==null)return new float[]{card.left(),card.top()};
        float[] point=animatedGroups.computeIfAbsent(group,k->new float[]{card.left(),card.top()});
        if(!editing){point[0]=card.left();point[1]=card.top();return point;}
        point[0]+=(card.left()-point[0])*.3f;point[1]+=(card.top()-point[1])*.3f;
        return point;
    }
    private String lastAvailabilitySignature = "";
    private String statusKey;
    private int statusTicks;
    private String pendingImportText;
    private boolean confirmImport;
    private boolean editing;
    private boolean awaitingLayout = true;
    private boolean layoutRequested;
    private int pageTabOffset;
    private int scrollOffset;
    private int maxScroll;
    private boolean draggingScrollbar;
    private double scrollbarGrab;
    private int contentLeft;
    private int contentTop;
    private int contentRight;
    private int contentBottom;
    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int panelHeight;
    private int uiWidth;
    private int uiHeight;
    private float uiScale = 1.0F;
    private float uiOffsetX;
    private float uiOffsetY;

    public ModeWheelScreen(ItemStack targetItem) {
        super(Component.translatable("gui.useless_mod.mode_config.title"));
        this.targetItem = targetItem == null ? ItemStack.EMPTY : targetItem;
    }

    @Override
    protected void init() {
        super.init();
        toolbarButtons.clear();
        modeButtons.clear();
        groupNameFields.clear();
        pageNameField = null;
        chainSettingsButton = areaDamageSettingsButton = null;

        calculatePanelBounds();
        calculateGeometry();
        createToolbarWidgets();
        if (!awaitingLayout && editing) {
            createEditorNameFields();
        }
        if (!awaitingLayout && !editing) {
            createModeButtons();
        }

        if (!layoutRequested && minecraft != null && minecraft.player != null) {
            layoutRequested = true;
            ModNetwork.CHANNEL.sendToServer(new BeefToolLayoutRequestPacket());
        }
    }

    private void calculatePanelBounds() {
        calculateUiScale();
        StaffUiPreferences.load();
        int availableWidth = Math.max(1, uiWidth - PANEL_MARGIN * 2);
        int availableHeight = Math.max(1, uiHeight - PANEL_MARGIN * 2);
        int desiredWidth = desiredContentWidth() + PANEL_MARGIN * 2 + SCROLLBAR_SPACE;
        panelWidth = Mth.clamp(StaffUiPreferences.width > 0 ? StaffUiPreferences.width : Math.min(PANEL_MAX_WIDTH, desiredWidth),
                Math.min(280, availableWidth), availableWidth);
        int contentWidth = panelWidth - PANEL_MARGIN * 2 - SCROLLBAR_SPACE;
        int footerHeight = editing ? EDITOR_FOOTER_HEIGHT : NORMAL_FOOTER_HEIGHT;
        int desiredHeight = HEADER_HEIGHT + desiredContentHeight(contentWidth) + footerHeight;
        panelHeight = Mth.clamp(StaffUiPreferences.height > 0 ? StaffUiPreferences.height : Math.min(DESIGN_HEIGHT, desiredHeight),
                Math.min(170, availableHeight), availableHeight);
        panelLeft = resizeLeft < 0 ? (uiWidth - panelWidth) / 2
                : Mth.clamp(resizeLeft, PANEL_MARGIN, Math.max(PANEL_MARGIN, uiWidth - panelWidth - PANEL_MARGIN));
        panelTop = resizeTop < 0 ? Math.max(PANEL_MARGIN, (uiHeight - panelHeight) / 2)
                : Mth.clamp(resizeTop, PANEL_MARGIN, Math.max(PANEL_MARGIN, uiHeight - panelHeight - PANEL_MARGIN));

        contentLeft = panelLeft + PANEL_MARGIN;
        contentRight = contentLeft + contentWidth;
        contentTop = panelTop + HEADER_HEIGHT;
        contentBottom = Math.max(contentTop + 1, panelTop + panelHeight - footerHeight);
    }

    private void calculateUiScale() {
        float widthScale = Math.max(0.1F, (width - PANEL_MARGIN * 2.0F) / PANEL_MAX_WIDTH);
        float heightScale = Math.max(0.1F, (height - PANEL_MARGIN * 2.0F) / DESIGN_HEIGHT);
        uiScale = Math.min(1.0F, Math.min(widthScale, heightScale));
        uiWidth = Math.max(1, Math.round(width / uiScale));
        uiHeight = Math.max(1, Math.round(height / uiScale));
        uiOffsetX = (width - uiWidth * uiScale) / 2.0F;
        uiOffsetY = (height - uiHeight * uiScale) / 2.0F;
    }

    private int desiredContentWidth() {
        BeefToolLayout.Page page = currentPageObject();
        int[] groupWidths = sumGroupColumnWidths(page);
        int groupWidth = groupWidths[0] + groupWidths[1];
        if (groupWidth > 0 && groupWidths[1] > 0) groupWidth += CARD_GAP;
        if (editing) {
            groupWidth = Math.max(groupWidth, naturalModuleRowWidth(layout.unassignedModules()));
            groupWidth = Math.max(groupWidth, editorFooterWidth());
        }
        return Math.max(Math.max(140, groupWidth), minimumContentWidth());
    }

    private int editorFooterWidth() {
        return 54 + 4 + 54 + 4 + 58 + 4 + 58 + 4 + 58;
    }

    private int minimumContentWidth() {
        int titleWidth = font == null ? 100 : font.width(title);
        int actionWidth = editing ? 50 : 70;
        int minimumPanelWidth = titleWidth + actionWidth + (editing ? 138 : 64);
        return Math.max(0, minimumPanelWidth - PANEL_MARGIN * 2);
    }

    private int desiredContentHeight(int contentWidth) {
        BeefToolLayout.Page page = currentPageObject();
        int rawY = CONTENT_PADDING;
        if (editing) {
            rawY += cardHeight(contentWidth, visibleModules(layout.unassignedModules())) + CARD_GAP;
        }
        int[] widths = fitColumnWidths(sumGroupColumnWidths(page), contentWidth);
        int[] bottoms = {rawY, rawY};
        for (BeefToolLayout.Group group : page.groups()) {
            if (BeefToolModuleRegistry.isGroupHidden(group)) continue;
            int column = bottoms[0] <= bottoms[1] ? 0 : 1;
            bottoms[column] += groupHeight(group, Math.min(widths[column], naturalGroupWidth(group)),
                    visibleModules(group.modules())) + CARD_GAP;
        }
        return Math.max(rawY, Math.max(bottoms[0], bottoms[1])) + CONTENT_PADDING;
    }

    private int[] sumGroupColumnWidths(BeefToolLayout.Page page) {
        int left = 0;
        int right = 0;
        int visibleIndex = 0;
        for (BeefToolLayout.Group group : page.groups()) {
            if (BeefToolModuleRegistry.isGroupHidden(group)) continue;
            int width = naturalGroupWidth(group);
            if ((visibleIndex++ & 1) == 0) left = Math.max(left, width);
            else right = Math.max(right, width);
        }
        return new int[]{left, right};
    }

    private String groupSizeKey(BeefToolLayout.Group group){return currentPageObject().name()+"/"+group.name();}
    private int naturalGroupWidth(BeefToolLayout.Group group) {
        int[] saved=StaffUiPreferences.groups.get(groupSizeKey(group));if(saved!=null)return saved[0];
        List<String> modules = visibleModules(group.modules());
        int titleWidth = font == null ? 80 : font.width(group.name()) + 30;
        if (modules.isEmpty()) return Math.max(100, titleWidth);
        int buttonWidth = modules.size() == 1
                ? moduleButtonWidth(modules)
                : commonModuleWidth(currentPageObject());
        int contentWidth = modules.size() == 1
                ? buttonWidth
                : buttonWidth * 2 + MODULE_GAP;
        return Math.max(100, Math.max(titleWidth, contentWidth + 10));
    }

    private int naturalModuleRowWidth(List<String> moduleIds) {
        List<String> modules = visibleModules(moduleIds);
        if (modules.isEmpty()) return 140;
        int buttonWidth = modules.size() == 1
                ? moduleButtonWidth(modules)
                : commonModuleWidth(currentPageObject());
        return (modules.size() == 1 ? buttonWidth : buttonWidth * 2 + MODULE_GAP) + 10;
    }

    private int moduleButtonWidth(List<String> moduleIds) {
        int width = MIN_MODE_WIDTH;
        for (String id : moduleIds) {
            int labelWidth = font == null ? 80 : font.width(buttonMessage(id)) + DarkButton.LABEL_INSET * 2;
            width = Math.max(width, Math.max(MIN_MODE_WIDTH, labelWidth) + settingsSpace(id));
        }
        return width;
    }

    

    /** 整页统一的按钮宽度：所有含两个以上按钮的分组取齐，保证各分组外观一致。 */
    private int commonModuleWidth(BeefToolLayout.Page page) {
        int width = MIN_MODE_WIDTH;
        for (BeefToolLayout.Group group : page.groups()) {
            if (BeefToolModuleRegistry.isGroupHidden(group)) continue;
            List<String> modules = visibleModules(group.modules());
            if (modules.size() < 2) continue;
            width = Math.max(width, moduleButtonWidth(modules));
        }
        if (editing) {
            List<String> modules = visibleModules(layout.unassignedModules());
            if (modules.size() >= 2) {
                width = Math.max(width, moduleButtonWidth(modules));
            }
        }
        return width;
    }

    private int moduleColumns(int width, List<String> modules) {
        if (width < 150 || modules.size() <= 1) return 1;
        int halfRow = (width - 10 - MODULE_GAP) / 2;
        for (String id : modules) {
            if (halfRow < MIN_MODE_WIDTH + settingsSpace(id)) return 1;
        }
        return 2;
    }

    private int settingsSpace(String id) {
        return !editing && (BeefToolModuleRegistry.ENHANCED_CHAIN_MINING.equals(id)
                || BeefToolModuleRegistry.BEEF_AOE_DAMAGE.equals(id)) ? SETTINGS_WIDTH + SETTINGS_GAP : 0;
    }

    private int pageNavigationLeft() {
        int right = panelLeft + panelWidth - PANEL_MARGIN;
        int actionWidth = editing ? 50 : 70;
        return right - actionWidth - 106;
    }

    private int titleWidth() {
        int available = pageNavigationLeft() - (panelLeft + PANEL_MARGIN) - (editing ? 72 : 4);
        return Math.max(1, Math.min(font.width(title), available));
    }

    private void createToolbarWidgets() {
        int right = panelLeft + panelWidth - PANEL_MARGIN;
        int y = panelTop + 4;
        int actionWidth = editing ? 50 : 70;
        int actionX = right - actionWidth;
        int nextX = actionX - 22;
        int previousX = nextX - 22;

        addToolbarButton(new DarkButton(previousX - 60, y, 56, 14, StaffGlass.styleLabel(), ignored -> {
            if (editing && commitNameFields()) sendLayout();
            StaffGlass.toggleStyle(); rebuildWidgets();
        }));
        PressableAE2Button previous = addToolbarButton(new DarkButton(
                previousX, y, 18, 14, Component.literal("<"), ignored -> changePage(-1)));
        PressableAE2Button next = addToolbarButton(new DarkButton(
                nextX, y, 18, 14, Component.literal(">"), ignored -> changePage(1)));
        PressableAE2Button action = addToolbarButton(new DarkButton(
                actionX, y, actionWidth, 14,
                Component.translatable(editing
                        ? "gui.useless_mod.mode_config.done"
                        : "gui.useless_mod.mode_config.edit"),
                ignored -> {
                    if (editing) finishEditing();
                    else startEditing();
                }));

        boolean ready = !awaitingLayout;
        previous.visible = ready && layout.pages().size() > 1;
        next.visible = ready && layout.pages().size() > 1;
        previous.active = ready && currentPage() > 0;
        next.active = ready && currentPage() + 1 < layout.pages().size();
        action.active = ready;

        if (!editing || !ready) return;

        int footerY = panelTop + panelHeight - 18;
        int footerX = panelLeft + PANEL_MARGIN;
        int footerButtonWidth = Math.min(58, (panelWidth - PANEL_MARGIN * 2 - MODULE_GAP * 4) / 5);
        int footerStep = footerButtonWidth + MODULE_GAP;
        addToolbarButton(new DarkButton(
                footerX, footerY, footerButtonWidth, 14,
                Component.translatable("gui.useless_mod.mode_config.add_page"), ignored -> addPage()));
        footerX += footerStep;
        addToolbarButton(new DarkButton(
                footerX, footerY, footerButtonWidth, 14,
                Component.translatable("gui.useless_mod.mode_config.delete_page"), ignored -> deletePage()));
        footerX += footerStep;
        addToolbarButton(new DarkButton(
                footerX, footerY, footerButtonWidth, 14,
                Component.translatable("gui.useless_mod.mode_config.add_group"), ignored -> addGroup()));
        footerX += footerStep;
        addToolbarButton(new DarkButton(
                footerX, footerY, footerButtonWidth, 14,
                Component.translatable("gui.useless_mod.mode_config.export"), ignored -> exportLayout()));
        footerX += footerStep;
        addToolbarButton(new DarkButton(
                footerX, footerY, footerButtonWidth, 14,
                Component.translatable("gui.useless_mod.mode_config.import"), ignored -> importLayout()));
    }

    private PressableAE2Button addToolbarButton(PressableAE2Button button) {
        toolbarButtons.add(addRenderableWidget(button));
        return button;
    }

    private void createModeButtons() {
        for (ModuleLayout module : moduleLayouts) {
            PressableAE2Button button = addRenderableWidget(new DarkButton(
                    module.rect().left(), module.rect().top(), module.rect().width(), module.rect().height(),
                    buttonMessage(module.id()), ignored -> onModeSelected(module.id())));
            modeButtons.add(new ModeButton(module.id(), button));
        }
        chainSettingsButton = addRenderableWidget(new DarkButton(0, 0, SETTINGS_WIDTH, MODULE_HEIGHT,
                Component.translatable("gui.useless_mod.staff_ui.chain_settings"), ignored -> openChainSettings()));
        areaDamageSettingsButton = addRenderableWidget(new DarkButton(0, 0, SETTINGS_WIDTH, MODULE_HEIGHT,
                Component.translatable("gui.useless_mod.staff_ui.chain_settings"),
                ignored -> minecraft.setScreen(UselessConfigScreen.forAreaDamage(this))));
        positionModeButtons();
    }

    private void openChainSettings() {
        if (minecraft == null || minecraft.player == null) return;
        Inventory inventory = minecraft.player.getInventory();
        minecraft.setScreen(new ChainGroupScreen(new ChainGroupMenu(0, inventory), inventory, targetItem, layout.copy()));
    }

    private void createEditorNameFields() {
        BeefToolLayout.Page page = currentPageObject();
        int pageFieldX = panelLeft + PANEL_MARGIN + titleWidth() + 4;
        int pageFieldWidth = Math.min(150, pageNavigationLeft() - pageFieldX - 4);
        pageNameField = new EditBox(font, pageFieldX, panelTop + 4, pageFieldWidth, 14,
                Component.translatable("gui.useless_mod.mode_config.page_name"));
        configureNameField(pageNameField);
        pageNameField.setValue(page.name());
        addRenderableWidget(pageNameField);

        for (CardLayout card : cardLayouts) {
            if (card.unassigned() || card.groupIndex() < 0) continue;
            BeefToolLayout.Group group = groupAt(card.pageIndex(), card.groupIndex());
            if (group == null) continue;
            EditBox field = new EditBox(font, card.left() + 10, card.top() + 2,
                    Math.max(20, card.width() - 31), 14,
                    Component.translatable("gui.useless_mod.mode_config.group_name"));
            configureNameField(field);
            field.setValue(group.name());
            addRenderableWidget(field);
            groupNameFields.add(new GroupNameField(card.pageIndex(), card.groupIndex(), field));
        }
        updateEditorFieldPositions();
    }

    private static void configureNameField(EditBox field) {
        field.setMaxLength(BeefToolLayout.MAX_NAME_LENGTH);
        field.setFilter(value -> value.codePointCount(0, value.length()) <= BeefToolLayout.MAX_NAME_LENGTH
                && value.indexOf('\n') < 0 && value.indexOf('\r') < 0);
    }

    private void calculateGeometry() {
        cardLayouts.clear();
        moduleLayouts.clear();
        pageTabRects.clear();
        if (layout.pages().isEmpty()) {
            layout.pages().add(new BeefToolLayout.Page("Page 1"));
            layout.setSelectedPage(0);
        }

        List<RawCard> rawCards = new ArrayList<>();
        int rawY = contentTop + CONTENT_PADDING;
        if (editing) {
            List<String> unassigned = visibleModules(layout.unassignedModules());
            int height = cardHeight(contentRight - contentLeft, unassigned);
            rawCards.add(new RawCard(-1, -1, contentLeft, rawY,
                    contentRight - contentLeft, height, true, unassigned));
            rawY += height + CARD_GAP;
        }

        BeefToolLayout.Page page = currentPageObject();
        int[] columnWidths = fitColumnWidths(sumGroupColumnWidths(page), contentRight - contentLeft);
        int[] columnBottoms = {rawY, rawY};
        for (int groupIndex = 0; groupIndex < page.groups().size(); groupIndex++) {
            BeefToolLayout.Group group = page.groups().get(groupIndex);
            if (BeefToolModuleRegistry.isGroupHidden(group)) continue;
            List<String> visibleModules = visibleModules(group.modules());
            int column = columnBottoms[0] <= columnBottoms[1] ? 0 : 1;
            int left = contentLeft + (column == 0 ? 0 : columnWidths[0] + CARD_GAP);
            int cardWidth = Math.min(columnWidths[column],naturalGroupWidth(group));
            int height = groupHeight(group, cardWidth, visibleModules);
            int top = columnBottoms[column];
            rawCards.add(new RawCard(currentPage(), groupIndex, left, top,
                    cardWidth, height, false, visibleModules));
            columnBottoms[column] = top + height + CARD_GAP;
        }

        int rawBottom = rawY;
        for (int bottom : columnBottoms) rawBottom = Math.max(rawBottom, bottom);
        if (rawCards.isEmpty()) rawBottom = rawY;
        maxScroll = Math.max(0, rawBottom - contentBottom + CONTENT_PADDING);
        scrollOffset = Mth.clamp(scrollOffset, 0, maxScroll);

        for (RawCard raw : rawCards) {
            CardLayout card = new CardLayout(raw.pageIndex(), raw.groupIndex(), raw.left(),
                    raw.top() - scrollOffset, raw.width(), raw.height(), raw.unassigned(), raw.modules());
            cardLayouts.add(card);
            int columns = moduleColumns(card.width(), card.modules());
            for (int moduleIndex = 0; moduleIndex < card.modules().size(); moduleIndex++) {
                Rect rect = moduleRect(card, columns, moduleIndex);
                moduleLayouts.add(new ModuleLayout(card.pageIndex(), card.groupIndex(),
                        card.unassigned(), card.modules().get(moduleIndex), moduleIndex, rect));
            }
        }
    }

    private int[] fitColumnWidths(int[] naturalWidths, int availableWidth) {
        int left = naturalWidths[0];
        int right = naturalWidths[1];
        if (right == 0) return new int[]{Math.max(1, Math.min(left, availableWidth)), 0};
        int usable = Math.max(2, availableWidth - CARD_GAP);
        int naturalTotal = Math.max(1, left + right);
        if (naturalTotal <= usable) return new int[]{left, right};
        int minimum = Math.min(100, usable / 2);
        int fittedLeft = Mth.clamp(usable * left / naturalTotal, minimum, usable - minimum);
        return new int[]{fittedLeft, usable - fittedLeft};
    }

    private int groupHeight(BeefToolLayout.Group group, int width, List<String> modules) {
        int height = cardHeight(width, modules);
        int[] saved = StaffUiPreferences.groups.get(groupSizeKey(group));
        return saved == null ? height : Math.max(height, saved[1]);
    }

    private int cardHeight(int width, List<String> modules) {
        int columns = moduleColumns(width, modules);
        int rows = Math.max(1, (modules.size() + columns - 1) / columns);
        return CARD_HEADER_HEIGHT + rows * MODULE_HEIGHT
                + Math.max(0, rows - 1) * MODULE_GAP + CARD_BOTTOM_PADDING;
    }

    private Rect moduleRect(CardLayout card, int columns, int index) {
        int buttonWidth = Math.max(1, (card.width() - 10 - (columns - 1) * MODULE_GAP) / columns);
        int column = index % columns;
        int row = index / columns;
        return new Rect(card.left() + 5 + column * (buttonWidth + MODULE_GAP),
                card.top() + CARD_HEADER_HEIGHT + row * (MODULE_HEIGHT + MODULE_GAP),
                buttonWidth, MODULE_HEIGHT);
    }

    private List<String> visibleModules(List<String> moduleIds) {
        List<String> visible = new ArrayList<>();
        for (String id : moduleIds) {
            if (BeefToolModuleRegistry.isAvailable(id, targetItem)) visible.add(id);
        }
        return List.copyOf(visible);
    }

    private void positionModeButtons() {
        for (int i = 0; i < modeButtons.size() && i < moduleLayouts.size(); i++) {
            ModeButton modeButton = modeButtons.get(i);
            ModuleLayout module = moduleLayouts.get(i);
            modeButton.button().setX(module.rect().left());
            modeButton.button().setY(module.rect().top());
            modeButton.button().setWidth(module.rect().width() - settingsSpace(module.id()));
            modeButton.button().setHeight(module.rect().height());
            modeButton.button().visible = intersectsContent(module.rect());
            modeButton.button().active = !awaitingLayout;
            modeButton.button().setMessage(buttonMessage(modeButton.id()));
        }
        positionSettingsButton(chainSettingsButton, BeefToolModuleRegistry.ENHANCED_CHAIN_MINING);
        positionSettingsButton(areaDamageSettingsButton, BeefToolModuleRegistry.BEEF_AOE_DAMAGE);
    }

    private void positionSettingsButton(PressableAE2Button button, String id) {
        if (button == null) return;
        ModuleLayout module = findModule(id);
        button.visible = !editing && module != null && intersectsContent(module.rect());
        button.active = !awaitingLayout;
        if (module != null) {
            Rect rect = chainGroupGearRect(module);
            button.setX(rect.left());
            button.setY(rect.top());
        }
    }

    private void updateEditorFieldPositions() {
        if (pageNameField != null) {
            pageNameField.visible = editing && !awaitingLayout;
            if (!pageNameField.isFocused() && !pageNameField.getValue().equals(currentPageObject().name())) {
                pageNameField.setValue(currentPageObject().name());
            }
        }
        for (GroupNameField field : groupNameFields) {
            CardLayout card = findCard(field.pageIndex(), field.groupIndex());
            if (card == null) {
                field.field().visible = false;
                continue;
            }
            field.field().setX(card.left() + 10);
            field.field().setY(card.top() + 2);
            field.field().setWidth(Math.max(20, card.width() - 31));
            field.field().visible = intersectsContent(card.rect());
        }
    }

    private boolean intersectsContent(Rect rect) {
        return rect.right() > contentLeft && rect.left() < contentRight
                && rect.bottom() > contentTop && rect.top() < contentBottom;
    }

    private CardLayout findCard(int pageIndex, int groupIndex) {
        for (CardLayout card : cardLayouts) {
            if (!card.unassigned() && card.pageIndex() == pageIndex && card.groupIndex() == groupIndex) {
                return card;
            }
        }
        return null;
    }

    private BeefToolLayout.Page currentPageObject() {
        if (layout.pages().isEmpty()) {
            layout.pages().add(new BeefToolLayout.Page("Page 1"));
            layout.setSelectedPage(0);
        }
        int page = currentPage();
        return layout.pages().get(page);
    }

    private int currentPage() {
        if (layout.pages().isEmpty()) return 0;
        return Mth.clamp(layout.selectedPage(), 0, layout.pages().size() - 1);
    }

    private BeefToolLayout.Group groupAt(int pageIndex, int groupIndex) {
        if (pageIndex < 0 || pageIndex >= layout.pages().size()) return null;
        List<BeefToolLayout.Group> groups = layout.pages().get(pageIndex).groups();
        return groupIndex >= 0 && groupIndex < groups.size() ? groups.get(groupIndex) : null;
    }

    private Component buttonMessage(String id) {
        if (BeefToolModuleRegistry.ENHANCED_CHAIN_MINING.equals(id))
            return Component.translatable("gui.useless_mod.staff_ui.chain_state", stateMessage(id));
        Component name = BeefToolModuleRegistry.name(id);
        if (BeefToolModuleRegistry.isExclusive(id)) {
            return isActive(id)
                    ? Component.translatable("gui.useless_mod.mode_config.current", name)
                    : name;
        }
        return Component.translatable("gui.useless_mod.mode_config.state", name, stateMessage(id));
    }

    /**
     * 模块的状态文案。绝大多数模块是「开启 / 关闭」，
     * 但「右键泥土」这类模块是在两种行为之间切换，会用工具优先级的说法（锄头优先 / 铲子优先）。
     */
    private Component stateMessage(String id) {
        if (BeefToolModuleRegistry.BEEF_FARMLAND_MODE.equals(id)) {
            return EndlessBeafItem.farmlandStateText(targetItem);
        }
        return Component.translatable(isActive(id)
                ? "tooltip.useless_mod.enable"
                : "tooltip.useless_mod.disable");
    }

    private boolean isActive(String id) {
        if (targetItem == null || targetItem.isEmpty()) return false;
        return switch (id) {
            case BeefToolModuleRegistry.ENCHANT_SILK_TOUCH ->
                    CoreItemComponents.get(targetItem, UselessComponents.EnchantModeComponent) == EnchantMode.SILK_TOUCH;
            case BeefToolModuleRegistry.ENCHANT_FORTUNE ->
                    CoreItemComponents.get(targetItem, UselessComponents.EnchantModeComponent) == EnchantMode.FORTUNE;
            case BeefToolModuleRegistry.TOOL_NONE -> currentTool() == ToolTypeMode.NONE_MODE;
            case BeefToolModuleRegistry.TOOL_WRENCH -> currentTool() == ToolTypeMode.WRENCH_MODE;
            case BeefToolModuleRegistry.TOOL_SCREWDRIVER -> currentTool() == ToolTypeMode.SCREWDRIVER_MODE;
            case BeefToolModuleRegistry.TOOL_MALLET -> currentTool() == ToolTypeMode.MALLET_MODE;
            case BeefToolModuleRegistry.TOOL_CROWBAR -> currentTool() == ToolTypeMode.CROWBAR_MODE;
            case BeefToolModuleRegistry.TOOL_HAMMER -> currentTool() == ToolTypeMode.HAMMER_MODE;
            case BeefToolModuleRegistry.TOOL_OMNITOOL -> currentTool() == ToolTypeMode.OMNITOOL_MODE;
            case BeefToolModuleRegistry.CONSTRUCTION_WAND -> bool(UselessComponents.ConstructionWandEnabledComponent, false);
            case BeefToolModuleRegistry.CONSTRUCTION_WAND_ANGEL ->
                    CoreItemComponents.getOrDefault(targetItem, UselessComponents.ConstructionWandCoreComponent, ConstructionWandCoreMode.DEFAULT)
                            == ConstructionWandCoreMode.ANGEL;
            case BeefToolModuleRegistry.CONSTRUCTION_WAND_DESTRUCTION ->
                    CoreItemComponents.getOrDefault(targetItem, UselessComponents.ConstructionWandCoreComponent, ConstructionWandCoreMode.DEFAULT)
                            == ConstructionWandCoreMode.DESTRUCTION;
            case BeefToolModuleRegistry.ENHANCED_CHAIN_MINING -> bool(UselessComponents.EnhancedChainMiningComponent, false);
            case BeefToolModuleRegistry.FORCE_MINING -> bool(UselessComponents.ForceMiningComponent, false);
            case BeefToolModuleRegistry.AUTO_SMELT -> bool(UselessComponents.AutoSmeltComponent, false);
            case BeefToolModuleRegistry.EXDEORUM_CROOK -> bool(UselessComponents.ExDeorumCrookComponent, false);
            case BeefToolModuleRegistry.EXDEORUM_HAMMER -> bool(UselessComponents.ExDeorumHammerComponent, false);
            case BeefToolModuleRegistry.EXDEORUM_COMPRESSED_HAMMER ->
                    bool(UselessComponents.ExDeorumCompressedHammerComponent, false);
            case BeefToolModuleRegistry.AE_STORAGE_PRIORITY -> bool(UselessComponents.AEStoragePriorityComponent, false);
            case BeefToolModuleRegistry.AE_NETWORK_CONNECT -> bool(UselessComponents.AeNetworkConnectComponent, false);
            case BeefToolModuleRegistry.WRENCH_TAG -> bool(UselessComponents.WrenchTagEnabledComponent, true);
            case BeefToolModuleRegistry.FORCE_KILL -> bool(UselessComponents.ForceKillEnabledComponent, false);
            case BeefToolModuleRegistry.BEEF_MALUM_SPIRIT ->
                    bool(UselessComponents.BeefMalumSpiritEnabledComponent, false);
            case BeefToolModuleRegistry.BEEF_MYSTICAL_AGRICULTURE ->
                    bool(UselessComponents.BeefMysticalAgricultureEnabledComponent, false);
            case BeefToolModuleRegistry.BEEF_BEHEADING ->
                    bool(UselessComponents.BeefBeheadingEnabledComponent, false);
            case BeefToolModuleRegistry.BEEF_TIME_ACCELERATION ->
                    bool(UselessComponents.BeefTimeAccelerationEnabledComponent, false);
            case BeefToolModuleRegistry.BEEF_INVULNERABILITY ->
                    CoreItemComponents.getOrDefault(targetItem, UselessComponents.BeefInvulnerabilityEnabledComponent, targetItem.getItem() instanceof com.sorrowmist.useless.content.items.EndlessBeafItem);
            case BeefToolModuleRegistry.BEEF_ADVANCED_STEALTH ->
                    bool(UselessComponents.BeefAdvancedStealthEnabledComponent, false);
            case BeefToolModuleRegistry.BEEF_CAPTURE -> bool(UselessComponents.BeefCaptureEnabledComponent, false);
            case BeefToolModuleRegistry.BEEF_TELEPORT -> bool(UselessComponents.BeefTeleportEnabledComponent, false);
            case BeefToolModuleRegistry.BEEF_AOE_DAMAGE -> bool(UselessComponents.BeefAoeDamageEnabledComponent, false);
            case BeefToolModuleRegistry.BEEF_MAGNET -> bool(UselessComponents.BeefMagnetEnabledComponent, true);
            case BeefToolModuleRegistry.BEEF_FARMLAND_MODE -> bool(UselessComponents.BeefFarmlandModeComponent, false);
            case BeefToolModuleRegistry.BEEF_CROP_HARVEST -> bool(UselessComponents.BeefCropHarvestComponent, true);
            case BeefToolModuleRegistry.BEEF_SHEARS -> bool(UselessComponents.BeefShearsComponent, true);
            case BeefToolModuleRegistry.BEEF_FLINT_AND_STEEL ->
                    bool(UselessComponents.BeefFlintAndSteelComponent, true);
            case BeefToolModuleRegistry.BEEF_RITUAL_SATCHEL ->
                    bool(UselessComponents.BeefRitualSatchelComponent, false);
            case BeefToolModuleRegistry.BEEF_RIPEN -> bool(UselessComponents.BeefRipenComponent, false);
            case BeefToolModuleRegistry.BEEF_FORCE_GROW -> bool(UselessComponents.BeefForceGrowComponent, false);
            case BeefToolModuleRegistry.BEEF_AUTO_CLICK -> BeefAutoClicker.isEnabled();
            case BeefToolModuleRegistry.BEEF_WIRELESS_LOGISTICS ->
                    bool(UselessComponents.StaffLinkEnabledComponent, false);
            case BeefToolModuleRegistry.BEEF_KILL_AURA -> bool(UselessComponents.BeefKillAuraComponent, false);
            case BeefToolModuleRegistry.BEEF_PROTECT_MODE -> bool(UselessComponents.BeefProtectModeComponent, false);
            case BeefToolModuleRegistry.BEEF_ENTITY_TIME_ACCELERATION ->
                    bool(UselessComponents.BeefEntityTimeAccelerationComponent, false);
            default -> false;
        };
    }

    private ToolTypeMode currentTool() {
        return CoreItemComponents.getOrDefault(targetItem, UselessComponents.CurrentToolTypeComponent, ToolTypeMode.NONE_MODE);
    }

    private boolean bool(com.sorrowmist.uselesscore.api.component.CoreDataComponentType<Boolean> type, boolean fallback) {
        return CoreItemComponents.getOrDefault(targetItem, type, fallback);
    }

    private boolean bool(
            com.sorrowmist.uselesscore.api.component.CoreDataComponentHolder<Boolean> holder,
            boolean fallback) {
        return bool(holder.get(), fallback);
    }

    @Override
    public void tick() {
        super.tick();
        if (statusTicks > 0) {
            statusTicks--;
            if (statusTicks == 0) statusKey = null;
        }
        refreshTargetAndModes();
    }

    private void refreshTargetAndModes() {
        if (minecraft == null || minecraft.player == null) return;
        var target = UselessItemUtils.findTargetToolInHands(minecraft.player);
        if (target.isEmpty()) {
            onClose();
            return;
        }

        targetItem = target.get().getKey();
        String signature = availabilitySignature(targetItem);
        if (!signature.equals(lastAvailabilitySignature)) {
            lastAvailabilitySignature = signature;
            if (!awaitingLayout) rebuildWidgets();
        } else {
            for (ModeButton button : modeButtons) button.button().setMessage(buttonMessage(button.id()));
        }
    }

    private String availabilitySignature(ItemStack target) {
        StringBuilder signature = new StringBuilder();
        for (BeefToolModuleRegistry.Definition definition : BeefToolModuleRegistry.definitions()) {
            if (BeefToolModuleRegistry.isAvailable(definition.id(), target)) {
                signature.append('|').append(definition.id()).append(':').append(buttonMessage(definition.id()));
            }
        }
        return signature.toString();
    }

    public void receiveLayout(BeefToolLayout received) {
        this.layout = received.copy();
        this.layout.setSelectedPage(currentPage());
        this.awaitingLayout = false;
        this.lastAvailabilitySignature = availabilitySignature(targetItem);
        if (minecraft != null && minecraft.screen == this) rebuildWidgets();
    }

    public void receiveLayoutError(BeefToolLayout.Error error) {
        setStatus(errorKey(error));
        if (awaitingLayout) {
            awaitingLayout = false;
            layout = BeefToolModuleRegistry.defaultLayout();
            if (minecraft != null && minecraft.screen == this) rebuildWidgets();
        }
    }

    private void startEditing() {
        if (awaitingLayout) return;
        editing = true;
        scrollOffset = 0;
        rebuildWidgets();
    }

    private void finishEditing() {
        boolean changed = commitNameFields();
        editing = false;
        scrollOffset = 0;
        if (changed) sendLayout();
        rebuildWidgets();
    }

    private void changePage(int delta) {
        if (awaitingLayout || drag != null) return;
        boolean changed = editing && commitNameFields();
        int oldPage = currentPage();
        int next = Mth.clamp(oldPage + delta, 0, layout.pages().size() - 1);
        if (next == oldPage) {
            if (changed) sendLayout();
            return;
        }
        layout.setSelectedPage(next);
        scrollOffset = 0;
        sendLayout();
        rebuildWidgets();
    }

    private void selectPage(int page, boolean persist, boolean rebuild) {
        if (page < 0 || page >= layout.pages().size()) return;
        if (editing && drag == null) commitNameFields();
        layout.setSelectedPage(page);
        scrollOffset = 0;
        ensurePageTabVisible();
        if (persist) sendLayout();
        if (rebuild) rebuildWidgets();
    }

    private void addPage() {
        if (layout.pages().size() >= BeefToolLayout.MAX_PAGES) {
            setStatus("gui.useless_mod.mode_config.error.limit");
            return;
        }
        commitNameFields();
        layout.pages().add(new BeefToolLayout.Page("Page " + (layout.pages().size() + 1)));
        layout.setSelectedPage(layout.pages().size() - 1);
        scrollOffset = 0;
        sendLayout();
        rebuildWidgets();
    }

    private void deletePage() {
        commitNameFields();
        BeefToolLayout.Page page = currentPageObject();
        movePageModulesToUnassigned(page);
        if (layout.pages().size() == 1) {
            page.groups().clear();
            page.setName("Page 1");
            layout.setSelectedPage(0);
        } else {
            layout.pages().remove(page);
            layout.setSelectedPage(Math.min(currentPage(), layout.pages().size() - 1));
        }
        scrollOffset = 0;
        sendLayout();
        rebuildWidgets();
    }

    private void movePageModulesToUnassigned(BeefToolLayout.Page page) {
        for (BeefToolLayout.Group group : page.groups()) {
            layout.unassignedModules().addAll(group.modules());
        }
    }

    private void addGroup() {
        commitNameFields();
        BeefToolLayout.Page page = currentPageObject();
        if (page.groups().size() >= BeefToolLayout.MAX_GROUPS_PER_PAGE) {
            setStatus("gui.useless_mod.mode_config.error.limit");
            return;
        }
        page.groups().add(new BeefToolLayout.Group("Group " + (page.groups().size() + 1)));
        sendLayout();
        rebuildWidgets();
    }

    private void deleteGroup(CardLayout card) {
        if (card == null || card.groupIndex() < 0) return;
        commitNameFields();
        BeefToolLayout.Group group = groupAt(card.pageIndex(), card.groupIndex());
        if (group == null) return;
        layout.unassignedModules().addAll(group.modules());
        layout.pages().get(card.pageIndex()).groups().remove(group);
        sendLayout();
        rebuildWidgets();
    }

    private boolean commitNameFields() {
        boolean changed = false;
        if (pageNameField != null && !layout.pages().isEmpty()) {
            BeefToolLayout.Page page = currentPageObject();
            String name = acceptedName(pageNameField.getValue(), page.name());
            if (!name.equals(page.name())) {
                page.setName(name);
                changed = true;
            }
        }
        for (GroupNameField field : groupNameFields) {
            BeefToolLayout.Group group = groupAt(field.pageIndex(), field.groupIndex());
            if (group == null) continue;
            String name = acceptedName(field.field().getValue(), group.name());
            if (!name.equals(group.name())) {
                group.setName(name);
                changed = true;
            }
        }
        return changed;
    }

    private static String acceptedName(String value, String fallback) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty() || trimmed.codePointCount(0, trimmed.length()) > BeefToolLayout.MAX_NAME_LENGTH
                || trimmed.indexOf('\n') >= 0 || trimmed.indexOf('\r') >= 0) {
            return fallback;
        }
        return trimmed;
    }

    private void exportLayout() {
        if (commitNameFields()) sendLayout();
        String text = layout.toJson();
        if (text.getBytes(StandardCharsets.UTF_8).length > BeefToolLayout.MAX_TEXT_LENGTH) {
            setStatus("gui.useless_mod.mode_config.error.limit");
            return;
        }
        Minecraft.getInstance().keyboardHandler.setClipboard(text);
        setStatus("gui.useless_mod.mode_config.exported");
    }

    private void importLayout() {
        String text = Minecraft.getInstance().keyboardHandler.getClipboard();
        try {
            BeefToolLayout candidate = BeefToolLayout.fromJson(text);
            validateKnownModules(candidate);
            pendingImportText = text;
            confirmImport = true;
        } catch (BeefToolLayout.LayoutException exception) {
            setStatus(errorKey(exception.error()));
        }
    }

    private void confirmImport(boolean accepted) {
        if (accepted && pendingImportText != null) {
            ModNetwork.CHANNEL.sendToServer(new BeefToolLayoutUpdatePacket(pendingImportText));
            setStatus("gui.useless_mod.mode_config.importing");
        }
        pendingImportText = null;
        confirmImport = false;
    }

    private void sendLayout() {
        if (awaitingLayout) return;
        try {
            validateKnownModules(layout);
            layout.setSelectedPage(currentPage());
            ModNetwork.CHANNEL.sendToServer(new BeefToolLayoutUpdatePacket(layout.toJson()));
        } catch (BeefToolLayout.LayoutException exception) {
            setStatus(errorKey(exception.error()));
        }
    }

    private static void validateKnownModules(BeefToolLayout candidate) throws BeefToolLayout.LayoutException {
        candidate.validate();
        // 等价组与布局同进同出，导入时也要在本地先拦下非法内容，
        // 免得等服务器回一个笼统的 INVALID_STRUCTURE。
        ChainGroupManager.validateEntries(candidate.chainGroups());
        // 保护名单同样随布局导入导出，本地先拦下非法内容。
        BeefToolProtectionManager.validateEntries(candidate.protectedTypes(), candidate.protectedEntities());
        for (BeefToolLayout.Page page : candidate.pages()) {
            for (BeefToolLayout.Group group : page.groups()) {
                for (String id : group.modules()) validateKnown(id);
            }
        }
        for (String id : candidate.unassignedModules()) validateKnown(id);
    }

    private static void validateKnown(String id) throws BeefToolLayout.LayoutException {
        if (!BeefToolModuleRegistry.isKnown(id)) {
            throw new BeefToolLayout.LayoutException(BeefToolLayout.Error.UNKNOWN_MODULE);
        }
    }

    private static String errorKey(BeefToolLayout.Error error) {
        return switch (error) {
            case INVALID_TEXT -> "gui.useless_mod.mode_config.error.invalid_text";
            case UNSUPPORTED_VERSION -> "gui.useless_mod.mode_config.error.unsupported_version";
            case INVALID_STRUCTURE -> "gui.useless_mod.mode_config.error.invalid_structure";
            case INVALID_NAME -> "gui.useless_mod.mode_config.error.invalid_name";
            case DUPLICATE_MODULE -> "gui.useless_mod.mode_config.error.duplicate_module";
            case UNKNOWN_MODULE -> "gui.useless_mod.mode_config.error.unknown_module";
            case LIMIT -> "gui.useless_mod.mode_config.error.limit";
        };
    }

    private void setStatus(String key) {
        statusKey = key;
        statusTicks = 100;
    }

    private void onModeSelected(String id) {
        if (targetItem == null || targetItem.isEmpty()) return;
        switch (id) {
            case BeefToolModuleRegistry.ENCHANT_SILK_TOUCH ->
                    ModNetwork.CHANNEL.sendToServer(new EnchantmentSwitchPacket(EnchantMode.SILK_TOUCH));
            case BeefToolModuleRegistry.ENCHANT_FORTUNE ->
                    ModNetwork.CHANNEL.sendToServer(new EnchantmentSwitchPacket(EnchantMode.FORTUNE));
            case BeefToolModuleRegistry.TOOL_NONE -> sendToolType(ToolTypeMode.NONE_MODE);
            case BeefToolModuleRegistry.TOOL_WRENCH -> sendToolType(currentTool()==ToolTypeMode.WRENCH_MODE?ToolTypeMode.NONE_MODE:ToolTypeMode.WRENCH_MODE);
            case BeefToolModuleRegistry.TOOL_SCREWDRIVER -> sendToolType(ToolTypeMode.SCREWDRIVER_MODE);
            case BeefToolModuleRegistry.TOOL_MALLET -> sendToolType(ToolTypeMode.MALLET_MODE);
            case BeefToolModuleRegistry.TOOL_CROWBAR -> sendToolType(ToolTypeMode.CROWBAR_MODE);
            case BeefToolModuleRegistry.TOOL_HAMMER -> sendToolType(ToolTypeMode.HAMMER_MODE);
            case BeefToolModuleRegistry.TOOL_OMNITOOL -> sendToolType(
                    currentTool() == ToolTypeMode.OMNITOOL_MODE
                            ? ToolTypeMode.NONE_MODE
                            : ToolTypeMode.OMNITOOL_MODE);
            case BeefToolModuleRegistry.CONSTRUCTION_WAND -> toggle(ModeTogglePacket.ModeType.CONSTRUCTION_WAND,
                    UselessComponents.ConstructionWandEnabledComponent, false);
            case BeefToolModuleRegistry.CONSTRUCTION_WAND_ANGEL -> toggleCore(ConstructionWandCoreMode.ANGEL);
            case BeefToolModuleRegistry.CONSTRUCTION_WAND_DESTRUCTION -> toggleCore(ConstructionWandCoreMode.DESTRUCTION);
            case BeefToolModuleRegistry.ENHANCED_CHAIN_MINING -> toggle(ModeTogglePacket.ModeType.CHAIN_MINING,
                    UselessComponents.EnhancedChainMiningComponent, false);
            case BeefToolModuleRegistry.FORCE_MINING -> toggle(ModeTogglePacket.ModeType.FORCE_MINING,
                    UselessComponents.ForceMiningComponent, false);
            case BeefToolModuleRegistry.AUTO_SMELT -> toggle(ModeTogglePacket.ModeType.AUTO_SMELT,
                    UselessComponents.AutoSmeltComponent, false);
            case BeefToolModuleRegistry.EXDEORUM_CROOK -> toggle(ModeTogglePacket.ModeType.EXDEORUM_CROOK,
                    UselessComponents.ExDeorumCrookComponent, false);
            case BeefToolModuleRegistry.EXDEORUM_HAMMER -> toggle(ModeTogglePacket.ModeType.EXDEORUM_HAMMER,
                    UselessComponents.ExDeorumHammerComponent, false);
            case BeefToolModuleRegistry.EXDEORUM_COMPRESSED_HAMMER ->
                    toggle(ModeTogglePacket.ModeType.EXDEORUM_COMPRESSED_HAMMER,
                            UselessComponents.ExDeorumCompressedHammerComponent, false);
            case BeefToolModuleRegistry.AE_STORAGE_PRIORITY -> toggle(ModeTogglePacket.ModeType.AE_STORAGE_PRIORITY,
                    UselessComponents.AEStoragePriorityComponent, false);
            case BeefToolModuleRegistry.AE_NETWORK_CONNECT -> toggle(ModeTogglePacket.ModeType.AE_NETWORK_CONNECT,
                    UselessComponents.AeNetworkConnectComponent, false);
            case BeefToolModuleRegistry.WRENCH_TAG -> toggle(ModeTogglePacket.ModeType.WRENCH_TAG,
                    UselessComponents.WrenchTagEnabledComponent, true);
            case BeefToolModuleRegistry.FORCE_KILL -> toggle(ModeTogglePacket.ModeType.FORCE_KILL,
                    UselessComponents.ForceKillEnabledComponent, false);
            case BeefToolModuleRegistry.BEEF_MALUM_SPIRIT ->
                    toggle(ModeTogglePacket.ModeType.BEEF_MALUM_SPIRIT,
                            UselessComponents.BeefMalumSpiritEnabledComponent, false);
            case BeefToolModuleRegistry.BEEF_MYSTICAL_AGRICULTURE ->
                    toggle(ModeTogglePacket.ModeType.BEEF_MYSTICAL_AGRICULTURE,
                            UselessComponents.BeefMysticalAgricultureEnabledComponent, false);
            case BeefToolModuleRegistry.BEEF_BEHEADING ->
                    toggle(ModeTogglePacket.ModeType.BEEF_BEHEADING,
                            UselessComponents.BeefBeheadingEnabledComponent, false);
            case BeefToolModuleRegistry.BEEF_TIME_ACCELERATION -> toggle(ModeTogglePacket.ModeType.BEEF_TIME_ACCELERATION,
                    UselessComponents.BeefTimeAccelerationEnabledComponent, false);
            case BeefToolModuleRegistry.BEEF_INVULNERABILITY -> toggle(ModeTogglePacket.ModeType.BEEF_INVULNERABILITY,
                    UselessComponents.BeefInvulnerabilityEnabledComponent,
                    targetItem.getItem() instanceof com.sorrowmist.useless.content.items.EndlessBeafItem);
            case BeefToolModuleRegistry.BEEF_ADVANCED_STEALTH -> toggle(ModeTogglePacket.ModeType.BEEF_ADVANCED_STEALTH,
                    UselessComponents.BeefAdvancedStealthEnabledComponent, false);
            case BeefToolModuleRegistry.BEEF_CAPTURE -> toggle(ModeTogglePacket.ModeType.BEEF_CAPTURE,
                    UselessComponents.BeefCaptureEnabledComponent, false);
            case BeefToolModuleRegistry.BEEF_TELEPORT -> toggle(ModeTogglePacket.ModeType.BEEF_TELEPORT,
                    UselessComponents.BeefTeleportEnabledComponent, false);
            case BeefToolModuleRegistry.BEEF_AOE_DAMAGE -> toggle(ModeTogglePacket.ModeType.BEEF_AOE_DAMAGE,
                    UselessComponents.BeefAoeDamageEnabledComponent, false);
            case BeefToolModuleRegistry.BEEF_MAGNET -> toggle(ModeTogglePacket.ModeType.BEEF_MAGNET,
                    UselessComponents.BeefMagnetEnabledComponent, true);
            case BeefToolModuleRegistry.BEEF_FARMLAND_MODE -> toggle(ModeTogglePacket.ModeType.BEEF_FARMLAND_MODE,
                    UselessComponents.BeefFarmlandModeComponent, false);
            case BeefToolModuleRegistry.BEEF_CROP_HARVEST -> toggle(ModeTogglePacket.ModeType.BEEF_CROP_HARVEST,
                    UselessComponents.BeefCropHarvestComponent, true);
            case BeefToolModuleRegistry.BEEF_SHEARS -> toggle(ModeTogglePacket.ModeType.BEEF_SHEARS,
                    UselessComponents.BeefShearsComponent, true);
            case BeefToolModuleRegistry.BEEF_FLINT_AND_STEEL ->
                    toggle(ModeTogglePacket.ModeType.BEEF_FLINT_AND_STEEL,
                            UselessComponents.BeefFlintAndSteelComponent, true);
            case BeefToolModuleRegistry.BEEF_RITUAL_SATCHEL ->
                    toggle(ModeTogglePacket.ModeType.BEEF_RITUAL_SATCHEL,
                            UselessComponents.BeefRitualSatchelComponent, false);
            case BeefToolModuleRegistry.BEEF_RIPEN -> toggle(ModeTogglePacket.ModeType.BEEF_RIPEN,
                    UselessComponents.BeefRipenComponent, false);
            case BeefToolModuleRegistry.BEEF_FORCE_GROW -> toggle(ModeTogglePacket.ModeType.BEEF_FORCE_GROW,
                    UselessComponents.BeefForceGrowComponent, false);
            case BeefToolModuleRegistry.BEEF_AUTO_CLICK -> BeefAutoClicker.toggle();
            case BeefToolModuleRegistry.BEEF_WIRELESS_LOGISTICS ->
                    toggle(ModeTogglePacket.ModeType.BEEF_WIRELESS_LOGISTICS,
                            UselessComponents.StaffLinkEnabledComponent, false);
            case BeefToolModuleRegistry.BEEF_KILL_AURA ->
                    toggle(ModeTogglePacket.ModeType.BEEF_KILL_AURA,
                            UselessComponents.BeefKillAuraComponent, false);
            case BeefToolModuleRegistry.BEEF_PROTECT_MODE ->
                    toggle(ModeTogglePacket.ModeType.BEEF_PROTECT_MODE,
                            UselessComponents.BeefProtectModeComponent, false);
            case BeefToolModuleRegistry.BEEF_ENTITY_TIME_ACCELERATION ->
                    toggle(ModeTogglePacket.ModeType.BEEF_ENTITY_TIME_ACCELERATION,
                            UselessComponents.BeefEntityTimeAccelerationComponent, false);
            default -> {
            }
        }
    }

    private void sendToolType(ToolTypeMode mode) {
        ModNetwork.CHANNEL.sendToServer(new ToolTypeModeSwitchPacket(mode));
    }

    private void toggle(ModeTogglePacket.ModeType type,
                        com.sorrowmist.uselesscore.api.component.CoreDataComponentType<Boolean> component,
                        boolean fallback) {
        ModNetwork.CHANNEL.sendToServer(new ModeTogglePacket(type, !bool(component, fallback)));
    }

    private void toggle(
            ModeTogglePacket.ModeType type,
            com.sorrowmist.uselesscore.api.component.CoreDataComponentHolder<Boolean> component,
            boolean fallback) {
        toggle(type, component.get(), fallback);
    }

    private void toggleCore(ConstructionWandCoreMode requested) {
        ConstructionWandCoreMode current = CoreItemComponents.getOrDefault(targetItem, UselessComponents.ConstructionWandCoreComponent, ConstructionWandCoreMode.DEFAULT);
        ModNetwork.CHANNEL.sendToServer(new ConstructionWandCorePacket(
                current == requested ? ConstructionWandCoreMode.DEFAULT : requested));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (draggingScrollbar) {
            if (GLFW.glfwGetMouseButton(minecraft.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_RELEASE) {
                draggingScrollbar = false;
            } else {
                scrollbarTo(toUiY(mouseY));
            }
        }
        if (StaffGlass.aeStyle()) graphics.fill(0, 0, width, height, 0x66000000);
        else com.sorrowmist.uselesscore.client.ui.UiRender.captureScene(graphics);
        graphics.pose().pushPose();
        try {
        graphics.pose().translate(uiOffsetX, uiOffsetY, 0.0F);
        graphics.pose().scale(uiScale, uiScale, 1.0F);
        mouseX = (int) toUiX(mouseX);
        mouseY = (int) toUiY(mouseY);
        drawPanel(graphics, panelLeft, panelTop, panelWidth, panelHeight);
        StaffGlass.drawLabel(graphics, font, title, panelLeft + PANEL_MARGIN, panelTop + 4,
                titleWidth(), 14, textColor(), false);
        drawPageTabs(graphics);

        if (awaitingLayout) {
            StaffGlass.drawLabel(graphics, font, Component.translatable("gui.useless_mod.mode_config.loading"),
                    contentLeft, contentTop + 4, contentRight - contentLeft, 18, mutedColor(), false);
        } else {
            enableContentScissor(graphics);
            try {
                drawCards(graphics, mouseX, mouseY);
                if (editing) {
                    drawEditorModules(graphics, mouseX, mouseY);
                    for (GroupNameField field : groupNameFields) {
                        if (field.field().visible) field.field().render(graphics, mouseX, mouseY, partialTick);
                    }
                } else {
                    for (ModeButton modeButton : modeButtons) {
                        if (modeButton.button().visible) modeButton.button().render(graphics, mouseX, mouseY, partialTick);
                    }
                    drawChainGroupGear(graphics, mouseX, mouseY);
                    if (areaDamageSettingsButton != null && areaDamageSettingsButton.visible)
                        areaDamageSettingsButton.render(graphics, mouseX, mouseY, partialTick);
                }
            } finally {
                graphics.disableScissor();
            }
        }

        drawScrollbar(graphics);
        drawChainGroupGearTooltip(graphics, mouseX, mouseY);
        drawModeButtonTooltips(graphics, mouseX, mouseY);

        if (pageNameField != null && pageNameField.visible) {
            pageNameField.render(graphics, mouseX, mouseY, partialTick);
        }
        for (Renderable button : toolbarButtons) {
            if (button instanceof net.minecraft.client.gui.components.AbstractWidget widget && widget.visible) {
                widget.render(graphics, mouseX, mouseY, partialTick);
            }
        }
        drawStatus(graphics);
        drawResizeGrip(graphics, mouseX, mouseY);
        if (confirmImport) drawImportConfirmation(graphics, mouseX, mouseY);
        } finally {
            graphics.pose().popPose();
        }
    }

    private void enableContentScissor(GuiGraphics graphics) {
        double screenLeft = uiOffsetX + contentLeft * uiScale;
        double screenTop = uiOffsetY + contentTop * uiScale;
        double screenRight = uiOffsetX + contentRight * uiScale;
        double screenBottom = uiOffsetY + contentBottom * uiScale;
        graphics.enableScissor((int) Math.floor(screenLeft), (int) Math.floor(screenTop),
                (int) Math.ceil(screenRight), (int) Math.ceil(screenBottom));
    }

    private void drawCards(GuiGraphics graphics, int mouseX, int mouseY) {
        for (CardLayout card : cardLayouts) {
            if (!intersectsContent(card.rect())) continue;
            float[] point=visual(card);
            for(var field:groupNameFields)if(field.pageIndex()==card.pageIndex() && field.groupIndex()==card.groupIndex()){
                field.field().setX((int)point[0]+10);field.field().setY((int)point[1]+2);
            }
            graphics.pose().pushPose();
            graphics.pose().translate(point[0]-card.left(),point[1]-card.top(),0);
            if(editing && !card.unassigned())for(int i=0;i<3;i++)
                graphics.fill(card.right()-4-i*3,card.top()+card.height()-3,card.right()-3-i*3,card.top()+card.height()-4-i*3,mutedColor());
            drawInset(graphics, card.left(), card.top(),
                    card.left() + card.width(), card.top() + card.height());
            if (card.unassigned()) {
                StaffGlass.drawLabel(graphics, font,
                        Component.translatable("gui.useless_mod.mode_config.unassigned"),
                        card.left() + 6, card.top() + 2, card.width() - 12, 14, textColor(), false);
            } else if (!editing) {
                Component name = Component.literal(groupAt(card.pageIndex(), card.groupIndex()).name());
                StaffGlass.drawLabel(graphics, font, name, card.left() + 6, card.top() + 2,
                        card.width() - 12, 14, textColor(), false);
            } else {
                graphics.drawString(font, Component.literal("::"),
                        card.left() + 2, card.top() + 4, mutedColor(), false);
                graphics.drawString(font, Component.literal("X"),
                        card.left() + card.width() - 14, card.top() + 4,
                        ERROR_TEXT_COLOR, false);
            }
            if (card.modules().isEmpty()) {
                StaffGlass.drawLabel(graphics, font,
                        Component.translatable("gui.useless_mod.mode_config.empty"),
                        card.left() + 6, card.top() + CARD_HEADER_HEIGHT, card.width() - 12, MODULE_HEIGHT,
                        mutedColor(), false);
            }
            graphics.pose().popPose();
        }
    }

    private void drawEditorModules(GuiGraphics graphics, int mouseX, int mouseY) {
        for (ModuleLayout module : moduleLayouts) {
            if (!intersectsContent(module.rect())) continue;
            graphics.pose().pushPose();
            for(CardLayout card:cardLayouts)if(card.pageIndex()==module.pageIndex() && card.groupIndex()==module.groupIndex() && !card.unassigned()){
                var point=animatedGroups.get(groupAt(card.pageIndex(),card.groupIndex()));
                if(point!=null)graphics.pose().translate(point[0]-card.left(),point[1]-card.top(),0);
                break;
            }
            boolean hovered = module.rect().contains(mouseX, mouseY);
            StaffGlass.button(graphics, module.rect().left(), module.rect().top(),
                    module.rect().width(), module.rect().height(), true, hovered, false);
            int textColor = hovered ? textColor() : subtleColor();
            Rect bounds = module.rect();
            StaffGlass.drawLabel(graphics, font, buttonMessage(module.id()), bounds.left() + DarkButton.LABEL_INSET,
                    bounds.top() + 1, bounds.width() - DarkButton.LABEL_INSET * 2, bounds.height() - 2, textColor, true);
            graphics.pose().popPose();
        }
        if (drag != null && drag.moved) {
            if(drag.kind==DragKind.GROUP){
                int left=(int)drag.mouseX-80,top=(int)drag.mouseY-12;
                var modules=visibleModules(drag.group.modules());
                drawInset(graphics,left,top,left+170,top+26+modules.size()*24);
                StaffGlass.drawLabel(graphics, font, Component.literal(drag.group.name()),
                        left + 6, top + 2, 158, 16, textColor(), false);
                for(int i=0;i<modules.size();i++)drawManualButton(graphics,left+5,top+24+i*24,160,20,
                    buttonMessage(modules.get(i)),new Rect(left+5,top+24+i*24,160,20),mouseX,mouseY);
                return;
            }
            Component text = drag.kind == DragKind.MODULE
                    ? buttonMessage(drag.moduleId) : Component.literal(drag.page.name());
            int ghostWidth = Math.min(150, font.width(text) + 8);
            int left = Mth.clamp((int) (drag.mouseX - ghostWidth / 2), 0, Math.max(0, uiWidth - ghostWidth));
            int top = Mth.clamp((int) (drag.mouseY - 10), 0, Math.max(0, uiHeight - 20));
            graphics.fill(left, top, left + ghostWidth, top + 18, 0xEE20242C);
            StaffGlass.drawLabel(graphics, font, text, left + 3, top + 1, ghostWidth - 6, 16, 0xFFFFFFFF, false);
        }
    }

    private void drawPageTabs(GuiGraphics graphics) {
        pageTabRects.clear();
        if (layout.pages().isEmpty()) return;
        ensurePageTabVisible();
        int left = panelLeft + PANEL_MARGIN;
        int right = panelLeft + panelWidth - PANEL_MARGIN;
        int y = panelTop + 24;
        int visibleCount = Math.max(1, (right - left) / PAGE_TAB_WIDTH);
        for (int index = pageTabOffset;
             index < Math.min(layout.pages().size(), pageTabOffset + visibleCount); index++) {
            int x = left + (index - pageTabOffset) * PAGE_TAB_WIDTH;
            Rect rect = new Rect(x, y, PAGE_TAB_WIDTH - 2, PAGE_TAB_HEIGHT);
            pageTabRects.add(rect);
            boolean selected = index == currentPage();
            StaffGlass.button(graphics, rect.left(), rect.top(), rect.width(), rect.height(), true, false, selected);
            StaffGlass.drawLabel(graphics, font, Component.literal(layout.pages().get(index).name()),
                    rect.left() + 3, rect.top() + 1, rect.width() - 6, rect.height() - 2,
                    selected ? textColor() : mutedColor(), false);
        }
    }

    private void ensurePageTabVisible() {
        int visibleCount = Math.max(1, (panelWidth - PANEL_MARGIN * 2) / PAGE_TAB_WIDTH);
        int selected = currentPage();
        if (selected < pageTabOffset) pageTabOffset = selected;
        if (selected >= pageTabOffset + visibleCount) pageTabOffset = selected - visibleCount + 1;
        pageTabOffset = Mth.clamp(pageTabOffset, 0, Math.max(0, layout.pages().size() - visibleCount));
    }

    private void drawStatus(GuiGraphics graphics) {
        if (statusKey == null) return;
        int y = editing ? panelTop + panelHeight - 34 : panelTop + panelHeight - 15;
        Component status = Component.translatable(statusKey);
        StaffGlass.drawLabel(graphics, font, status, panelLeft + PANEL_MARGIN, y - 1,
                panelWidth - PANEL_MARGIN * 2, 12, mutedColor(), false);
    }

    private void drawImportConfirmation(GuiGraphics graphics, int mouseX, int mouseY) {
        int modalWidth = Math.min(320, uiWidth - 12);
        int modalHeight = 82;
        int left = (uiWidth - modalWidth) / 2;
        int top = (uiHeight - modalHeight) / 2;
        graphics.fill(0, 0, uiWidth, uiHeight, 0xBB060C16);
        drawPanel(graphics, left, top, modalWidth, modalHeight);
        StaffGlass.drawLabel(graphics, font, Component.translatable("gui.useless_mod.mode_config.import_confirm"),
                left + 8, top + 6, modalWidth - 16, 32, textColor(), false);
        drawManualButton(graphics, left + 10, top + 48, 110, 18,
                Component.translatable("gui.useless_mod.mode_config.confirm"),
                new Rect(left + 10, top + 48, 110, 18), mouseX, mouseY);
        drawManualButton(graphics, left + modalWidth - 120, top + 48, 110, 18,
                Component.translatable("gui.useless_mod.mode_config.cancel"),
                new Rect(left + modalWidth - 120, top + 48, 110, 18), mouseX, mouseY);
    }

    private void drawManualButton(GuiGraphics graphics, int x, int y, int width, int height,
                                  Component message, Rect rect, int mouseX, int mouseY) {
        StaffGlass.button(graphics, x, y, width, height, true, rect.contains(mouseX, mouseY), false);
        StaffGlass.drawLabel(graphics, font, message, x + DarkButton.LABEL_INSET, y + 1,
                width - DarkButton.LABEL_INSET * 2, height - 2, textColor(), true);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        mouseX = toUiX(mouseX);
        mouseY = toUiY(mouseY);
        if(!confirmImport&&!awaitingLayout&&button==0&&maxScroll>0
                &&mouseX>=contentRight+2&&mouseX<=contentRight+10&&mouseY>=contentTop&&mouseY<=contentBottom){
            int thumb=scrollbarHeight(),top=scrollbarTop();
            scrollbarGrab=mouseY>=top&&mouseY<=top+thumb?mouseY-top:thumb/2.;
            draggingScrollbar=true;setFocused(null);scrollbarTo(mouseY);return true;
        }
        if (confirmImport) {
            int modalWidth = Math.min(320, uiWidth - 12);
            int modalHeight = 82;
            int left = (uiWidth - modalWidth) / 2;
            int top = (uiHeight - modalHeight) / 2;
            if (new Rect(left + 10, top + 48, 110, 18).contains(mouseX, mouseY)) {
                confirmImport(true);
                return true;
            }
            if (new Rect(left + modalWidth - 120, top + 48, 110, 18).contains(mouseX, mouseY)) {
                confirmImport(false);
                return true;
            }
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && overResizeGrip(mouseX, mouseY)) {
            if (editing && commitNameFields()) sendLayout();
            resizingPanel = true;
            resizeStartX = mouseX; resizeStartY = mouseY;
            resizeStartWidth = panelWidth; resizeStartHeight = panelHeight;
            resizeLeft = panelLeft; resizeTop = panelTop;
            setFocused(null);
            return true;
        }
        if (button == 0 && mouseY >= panelTop && mouseY < panelTop + 20 && mouseX >= panelLeft && mouseX < panelLeft + Math.min(120,panelWidth/3)) {
            movingPanel=true;panelGrabX=mouseX-panelLeft;panelGrabY=mouseY-panelTop;setFocused(null);return true;
        }
        if(editing && button==0)for(var card:cardLayouts){if(!card.unassigned() && new Rect(card.right()-12,card.top()+card.height()-12,12,12).contains(mouseX,mouseY)){
            resizingGroup=groupAt(card.pageIndex(),card.groupIndex());groupStartWidth=card.width();groupStartHeight=card.height();resizeStartX=mouseX;resizeStartY=mouseY;commitNameFields();return true;
        }}
        if (awaitingLayout) return true;

        // 连锁挖掘模块右端的齿轮：进入「连锁等价组」编辑子界面。
        // 必须在 super.mouseClicked 之前拦截，否则点击会被模块按钮先吃掉。
        if (!editing && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            ModuleLayout areaModule = findModule(BeefToolModuleRegistry.BEEF_AOE_DAMAGE);
            if (areaModule != null && intersectsContent(areaModule.rect())
                    && chainGroupGearRect(areaModule).contains(mouseX, mouseY)) {
                minecraft.setScreen(UselessConfigScreen.forAreaDamage(this));
                return true;
            }
            ModuleLayout chainModule = findModule(BeefToolModuleRegistry.ENHANCED_CHAIN_MINING);
            if (chainModule != null && intersectsContent(chainModule.rect())
                    && chainGroupGearRect(chainModule).contains(mouseX, mouseY)) {
                // 菜单是空的、只在客户端本地建，不下发；界面继承容器屏是为了让 JEI/EMI 的侧栏出现。
                openChainSettings();
                return true;
            }
        }

        int pageTab = pageAt(mouseX, mouseY);
        if (pageTab >= 0 && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (editing) {
                drag = DragState.page(layout.pages().get(pageTab), mouseX, mouseY);
            } else {
                selectPage(pageTab, true, true);
            }
            return true;
        }

        if (editing && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            CardLayout deleteCard = cardDeleteAt(mouseX, mouseY);
            if (deleteCard != null) {
                deleteGroup(deleteCard);
                return true;
            }
            CardLayout handleCard = groupHandleAt(mouseX, mouseY);
            if (handleCard != null) {
                BeefToolLayout.Group group = groupAt(handleCard.pageIndex(), handleCard.groupIndex());
                if (group != null) {
                    drag = DragState.group(layout.pages().get(handleCard.pageIndex()), group,
                            mouseX, mouseY);
                    return true;
                }
            }
            ModuleLayout module = moduleAt(mouseX, mouseY);
            if (module != null) {
                drag = DragState.module(module.id(), mouseX, mouseY);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        mouseX = toUiX(mouseX);
        mouseY = toUiY(mouseY);
        if(draggingScrollbar&&button==0){scrollbarTo(mouseY);return true;}
        if(resizingGroup!=null && button==0){StaffUiPreferences.groups.put(groupSizeKey(resizingGroup),new int[]{Mth.clamp(groupStartWidth+(int)(mouseX-resizeStartX),100,Math.max(100,(contentRight-contentLeft-CARD_GAP)/2)),Mth.clamp(groupStartHeight+(int)(mouseY-resizeStartY),40,1600)});rebuildWidgets();return true;}
        dragX /= uiScale;
        dragY /= uiScale;
        if(movingPanel && button==0){resizeLeft=(int)(mouseX-panelGrabX);resizeTop=(int)(mouseY-panelGrabY);rebuildWidgets();return true;}
        if (resizingPanel && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            StaffUiPreferences.width = Mth.clamp(resizeStartWidth + (int) Math.round(mouseX - resizeStartX),
                    Math.min(280, uiWidth - PANEL_MARGIN * 2), Math.max(1, uiWidth - resizeLeft - PANEL_MARGIN));
            StaffUiPreferences.height = Mth.clamp(resizeStartHeight + (int) Math.round(mouseY - resizeStartY),
                    Math.min(170, uiHeight - PANEL_MARGIN * 2), Math.max(1, uiHeight - resizeTop - PANEL_MARGIN));
            rebuildWidgets();
            return true;
        }
        if (drag == null || button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }
        drag.mouseX = mouseX;
        drag.mouseY = mouseY;
        if (!drag.moved && Math.hypot(mouseX - drag.startX, mouseY - drag.startY) >= DRAG_THRESHOLD) {
            drag.moved = true;
        }
        if (!drag.moved) return true;

        if(drag.kind==DragKind.GROUP){
            CardLayout target=groupAt(mouseX,mouseY);
            if(target!=null && groupAt(target.pageIndex(),target.groupIndex())!=drag.group){
                DragState saved=drag;
                if(dropGroup(saved.group,mouseX,mouseY)){rebuildWidgets();drag=saved;}
            }
        }

        if (drag.kind != DragKind.PAGE) {
            int page = pageAt(mouseX, mouseY);
            if (page >= 0 && page != currentPage()) {
                DragState saved = drag;
                selectPage(page, false, true);
                drag = saved;
            }
            if (mouseY < contentTop + 12 && scrollOffset > 0) {
                scrollOffset = Math.max(0, scrollOffset - 6);
                updateGeometryAfterScroll();
            } else if (mouseY > contentBottom - 12 && scrollOffset < maxScroll) {
                scrollOffset = Math.min(maxScroll, scrollOffset + 6);
                updateGeometryAfterScroll();
            }
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if(draggingScrollbar&&button==0){draggingScrollbar=false;return true;}
        if(resizingGroup!=null && button==0){resizingGroup=null;StaffUiPreferences.save();return true;}
        mouseX = toUiX(mouseX);
        mouseY = toUiY(mouseY);
        if(movingPanel && button==0){movingPanel=false;return true;}
        if (resizingPanel && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            resizingPanel = false; StaffUiPreferences.save(); return true;
        }
        if(movingPanel && button==0){movingPanel=false;return true;}
        for (PressableAE2Button toolbarButton : toolbarButtons) toolbarButton.releaseVisualState();
        for (ModeButton modeButton : modeButtons) modeButton.button().releaseVisualState();
        if (drag != null && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            drag.mouseX = mouseX;
            drag.mouseY = mouseY;
            DragState released = drag;
            drag = null;
            if (!released.moved) {
                if (released.kind == DragKind.PAGE) {
                    selectPage(layout.pages().indexOf(released.page), true, true);
                }
                return true;
            }
            if (drop(released, mouseX, mouseY) || released.kind==DragKind.GROUP) {
                sendLayout();
                rebuildWidgets();
            }
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double deltaY) {
        mouseX = toUiX(mouseX);
        mouseY = toUiY(mouseY);
        if (confirmImport || awaitingLayout) return true;
        if (mouseX>=contentLeft&&mouseX<=contentRight+10&&mouseY >= contentTop && mouseY <= contentBottom) {
            int next = Mth.clamp(scrollOffset - (int) Math.round(deltaY * 18), 0, maxScroll);
            if (next != scrollOffset) {
                scrollOffset = next;
                updateGeometryAfterScroll();
            }
            return true;
        }
        if (mouseY >= panelTop + 22 && mouseY <= panelTop + 22 + PAGE_TAB_HEIGHT) {
            pageTabOffset = Mth.clamp(pageTabOffset - (int) Math.signum(deltaY),
                    0, Math.max(0, layout.pages().size() - 1));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, deltaY);
    }

    private boolean overResizeGrip(double x, double y) {
        return x >= panelLeft + panelWidth - 13 && x <= panelLeft + panelWidth
                && y >= panelTop + panelHeight - 13 && y <= panelTop + panelHeight;
    }
    private void drawResizeGrip(GuiGraphics graphics, int mouseX, int mouseY) {
        int right = panelLeft + panelWidth - 3, bottom = panelTop + panelHeight - 3;
        int color = overResizeGrip(mouseX, mouseY) || resizingPanel ? 0xFF3299FF : StaffGlass.mutedColor();
        for (int i = 0; i < 3; i++) {
            int length = 3 + i * 3;
            com.sorrowmist.uselesscore.client.ui.UiDraw.line(graphics, right - length, bottom,
                    right, bottom - length, .8f, color);
        }
        if (!resizingPanel && overResizeGrip(mouseX, mouseY)) graphics.renderTooltip(font,
                Component.translatable("gui.useless_mod.staff_ui.resize"), mouseX, mouseY);
    }

    private double toUiX(double mouseX) {
        return (mouseX - uiOffsetX) / uiScale;
    }

    private double toUiY(double mouseY) {
        return (mouseY - uiOffsetY) / uiScale;
    }

    private void updateGeometryAfterScroll() {
        // Scroll moves cards and their controls together; only reordering uses the group animation.
        animatedGroups.clear();
        calculateGeometry();
        positionModeButtons();
        updateEditorFieldPositions();
    }

    private int scrollbarHeight(){
        int height=contentBottom-contentTop;
        return Math.min(height,Math.max(20,(int)((long)height*height/(height+(long)maxScroll))));
    }
    private int scrollbarTop(){
        return contentTop+(maxScroll==0?0:(int)((long)scrollOffset*(contentBottom-contentTop-scrollbarHeight())/maxScroll));
    }
    private void scrollbarTo(double mouseY){
        int travel=contentBottom-contentTop-scrollbarHeight();
        int next=travel<=0?0:Mth.clamp((int)Math.round((mouseY-contentTop-scrollbarGrab)*maxScroll/travel),0,maxScroll);
        if(next!=scrollOffset){scrollOffset=next;updateGeometryAfterScroll();}
    }
    private void drawScrollbar(GuiGraphics graphics){
        if(maxScroll<=0||awaitingLayout)return;
        int left=contentRight+3,top=scrollbarTop();
        graphics.fill(left,contentTop,left+5,contentBottom,0x55303c48);
        graphics.fill(left,top,left+5,top+scrollbarHeight(),draggingScrollbar?0xff51b7eb:0xbb92a9bd);
    }

    private boolean drop(DragState released, double mouseX, double mouseY) {
        if (released.kind == DragKind.MODULE) return dropModule(released.moduleId, mouseX, mouseY);
        if (released.kind == DragKind.GROUP) return dropGroup(released.group, mouseX, mouseY);
        return dropPage(released.page, mouseX, mouseY);
    }

    private boolean dropModule(String moduleId, double mouseX, double mouseY) {
        CardLayout targetCard = groupAt(mouseX, mouseY);
        if (targetCard != null) {
            BeefToolLayout.Group targetGroup = groupAt(targetCard.pageIndex(), targetCard.groupIndex());
            if (targetGroup == null) return false;
            int insertion = insertionIndex(targetCard, mouseX, mouseY);
            removeModule(moduleId);
            insertion = Mth.clamp(insertion, 0, targetGroup.modules().size());
            targetGroup.modules().add(insertion, moduleId);
            return true;
        }
        if (unassignedCardAt(mouseX, mouseY) != null || pageAt(mouseX, mouseY) >= 0) {
            removeModule(moduleId);
            layout.unassignedModules().add(moduleId);
            return true;
        }
        return false;
    }

    private int insertionIndex(CardLayout targetCard, double mouseX, double mouseY) {
        int insertion = targetCard.modules().size();
        for (ModuleLayout module : moduleLayouts) {
            if (module.pageIndex() != targetCard.pageIndex()
                    || module.groupIndex() != targetCard.groupIndex()
                    || module.unassigned() != targetCard.unassigned()) continue;
            if (module.rect().contains(mouseX, mouseY)) {
                insertion = module.index() + (mouseY > module.rect().top() + module.rect().height() / 2 ? 1 : 0);
                break;
            }
        }
        return insertion;
    }

    private void removeModule(String moduleId) {
        layout.unassignedModules().removeIf(moduleId::equals);
        for (BeefToolLayout.Page page : layout.pages()) {
            for (BeefToolLayout.Group group : page.groups()) {
                group.modules().removeIf(moduleId::equals);
            }
        }
    }

    private boolean dropGroup(BeefToolLayout.Group group, double mouseX, double mouseY) {
        if (group == null) return false;
        CardLayout targetCard = groupAt(mouseX, mouseY);
        BeefToolLayout.Page targetPage = layout.pages().get(currentPage());
        BeefToolLayout.Group targetGroup = targetCard == null
                ? null : groupAt(targetCard.pageIndex(), targetCard.groupIndex());
        if (targetGroup == group) return false;

        if (targetCard == null && pageAt(mouseX, mouseY) < 0) return false;
        int insertion = targetGroup == null ? targetPage.groups().size()
                : targetPage.groups().indexOf(targetGroup);
        BeefToolLayout.Page sourcePage = null;
        for (BeefToolLayout.Page page : layout.pages()) {
            if (page.groups().remove(group)) {
                sourcePage = page;
                break;
            }
        }
        if (sourcePage == null) return false;
        if (sourcePage == targetPage && targetGroup != null
                && sourcePage.groups().indexOf(targetGroup) < insertion) insertion--;
        insertion = Mth.clamp(insertion, 0, targetPage.groups().size());
        targetPage.groups().add(insertion, group);
        layout.setSelectedPage(layout.pages().indexOf(targetPage));
        return true;
    }

    private boolean dropPage(BeefToolLayout.Page page, double mouseX, double mouseY) {
        int targetIndex = pageAt(mouseX, mouseY);
        if (targetIndex < 0) return false;
        BeefToolLayout.Page target = layout.pages().get(targetIndex);
        if (target == page) return false;
        int sourceIndex = layout.pages().indexOf(page);
        layout.pages().remove(page);
        int insertion = layout.pages().indexOf(target);
        if (sourceIndex < insertion) insertion--;
        layout.pages().add(insertion, page);
        layout.setSelectedPage(layout.pages().indexOf(page));
        return true;
    }

    private ModuleLayout moduleAt(double mouseX, double mouseY) {
        for (ModuleLayout module : moduleLayouts) {
            if (module.rect().contains(mouseX, mouseY) && intersectsContent(module.rect())) return module;
        }
        return null;
    }

    /** 按模块 ID 找当前页的模块布局，找不到返回 null。 */
    private ModuleLayout findModule(String id) {
        for (ModuleLayout module : moduleLayouts) {
            if (module.id().equals(id)) {
                return module;
            }
        }
        return null;
    }

    /** 连锁等价组齿轮的命中区域：贴在模块按钮右端内侧。 */
    private Rect chainGroupGearRect(ModuleLayout module) {
        Rect rect = module.rect();
        return new Rect(rect.right() - SETTINGS_WIDTH, rect.top(), SETTINGS_WIDTH, rect.height());
    }

    /**
     * 在连锁挖掘模块按钮右端画一个齿轮，提示这里可以点开连锁等价组配置。
     *
     * <p>用 {@code fill} 拼出轮廓，不新增贴图。</p>
     */
    private void drawChainGroupGear(GuiGraphics graphics, int mouseX, int mouseY) {
        ModuleLayout module = findModule(BeefToolModuleRegistry.ENHANCED_CHAIN_MINING);
        if (module == null || !intersectsContent(module.rect())) {
            return;
        }
        Rect gear = chainGroupGearRect(module);
        if (chainSettingsButton != null && chainSettingsButton.visible)
            chainSettingsButton.render(graphics, mouseX, mouseY, 0);

    }

    /** 齿轮的悬停提示画在裁剪区之外，免得提示框被内容区裁掉。 */
    private void drawChainGroupGearTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (awaitingLayout || editing) {
            return;
        }
        ModuleLayout module = findModule(BeefToolModuleRegistry.ENHANCED_CHAIN_MINING);
        if (module == null || !intersectsContent(module.rect())
                || !chainGroupGearRect(module).contains(mouseX, mouseY)) {
            return;
        }
        graphics.renderTooltip(font,
                Component.translatable("gui.useless_mod.chain_group.gear_tooltip"), mouseX, mouseY);
    }

    /** 少数「光看名字不知道该怎么用」的模式按钮，悬停时给出说明。 */
    private void drawModeButtonTooltips(GuiGraphics graphics, int mouseX, int mouseY) {
        if (awaitingLayout || editing) {
            return;
        }
        for (ModeButton modeButton : modeButtons) {
            PressableAE2Button button = modeButton.button();
            if (!button.visible || !button.isMouseOver(mouseX, mouseY)) continue;
            if (!intersectsContent(new Rect(button.getX(), button.getY(), button.getWidth(), button.getHeight()))) {
                return;
            }
            List<Component> tooltip = modeButtonTooltip(modeButton.id());
            if (tooltip != null && !tooltip.isEmpty()) {
                graphics.renderComponentTooltip(font, tooltip, mouseX, mouseY);
            }
            return;
        }
    }

    /**
     * 模式按钮的悬停说明，返回 {@code null} 表示不显示。
     *
     * <p>只有需要额外说明「怎么操作」的模块才登记，其余一律不显示，免得把轮盘糊满。</p>
     *
     * <p><b>必须「一行一个 Component」</b>：{@code GuiGraphics#renderTooltip(Font, Component, int, int)}
     * 走的是 {@code Component#getVisualOrderText()}，它把整串文字当成<b>一行</b>做 bidi 重排，
     * 翻译文本里的 {@code \n} 不会变成换行（只会渲染成一个缺字形）。
     * 只有传多行列表（{@code renderComponentTooltip}）才会逐行渲染。</p>
     */
    private List<Component> modeButtonTooltip(String id) {
        return switch (id) {
            case BeefToolModuleRegistry.BEEF_PROTECT_MODE -> List.of(
                    Component.translatable("gui.useless_mod.mode_config.beef_protect_mode.title"),
                    Component.translatable("gui.useless_mod.mode_config.beef_protect_mode.ctrl"),
                    Component.translatable("gui.useless_mod.mode_config.beef_protect_mode.shift"),
                    Component.translatable("gui.useless_mod.mode_config.beef_protect_mode.auto"));
            case BeefToolModuleRegistry.BEEF_WIRELESS_LOGISTICS -> List.of(
                    Component.translatable("gui.useless_mod.mode_config.wireless_logistics.title"),
                    Component.translatable("gui.useless_mod.mode_config.wireless_logistics.key",
                            KeyBindings.OPEN_WIRELESS_LOGISTICS_KEY.get().getTranslatedKeyMessage()));
            default -> null;
        };
    }

    private CardLayout groupAt(double mouseX, double mouseY) {
        for (CardLayout card : cardLayouts) {
            if (!card.unassigned() && card.rect().contains(mouseX, mouseY)
                    && intersectsContent(card.rect())) return card;
        }
        return null;
    }

    private CardLayout unassignedCardAt(double mouseX, double mouseY) {
        for (CardLayout card : cardLayouts) {
            if (card.unassigned() && card.rect().contains(mouseX, mouseY)
                    && intersectsContent(card.rect())) return card;
        }
        return null;
    }

    private CardLayout cardDeleteAt(double mouseX, double mouseY) {
        for (CardLayout card : cardLayouts) {
            if (!card.unassigned() && card.rect().contains(mouseX, mouseY)
                    && mouseX >= card.right() - 20 && mouseY <= card.top() + CARD_HEADER_HEIGHT) return card;
        }
        return null;
    }

    private CardLayout groupHandleAt(double mouseX, double mouseY) {
        for (CardLayout card : cardLayouts) {
            if (!card.unassigned() && card.rect().contains(mouseX, mouseY)
                    && (mouseX <= card.left() + 18 || mouseX >= card.right()-3 || mouseY >= card.top()+card.height()-4)) return card;
        }
        return null;
    }

    private int pageAt(double mouseX, double mouseY) {
        if (mouseY < panelTop + 22 || mouseY > panelTop + 22 + PAGE_TAB_HEIGHT) return -1;
        for (int index = 0; index < pageTabRects.size(); index++) {
            if (pageTabRects.get(index).contains(mouseX, mouseY)) {
                return pageTabOffset + index;
            }
        }
        return -1;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == InputConstants.KEY_ESCAPE) {
            if (confirmImport) {
                confirmImport(false);
                return true;
            }
            onClose();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER && editing
                && (pageNameField != null && pageNameField.isFocused()
                || groupNameFields.stream().anyMatch(field -> field.field().isFocused()))) {
            if (commitNameFields()) sendLayout();
            setFocused(null);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override public void removed() {
        StaffUiPreferences.save();
        com.sorrowmist.uselesscore.client.ui.UiRender.releaseScene();
        super.removed();
    }

    @Override
    public void onClose() {
        if (editing && commitNameFields()) sendLayout();
        super.onClose();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private record RawCard(int pageIndex, int groupIndex, int left, int top,
                           int width, int height, boolean unassigned, List<String> modules) {
    }

    private record CardLayout(int pageIndex, int groupIndex, int left, int top,
                              int width, int height, boolean unassigned, List<String> modules) {
        Rect rect() {
            return new Rect(left, top, width, height);
        }

        int right() {
            return left + width;
        }
    }

    private record ModuleLayout(int pageIndex, int groupIndex, boolean unassigned,
                                String id, int index, Rect rect) {
    }

    private record ModeButton(String id, PressableAE2Button button) {
    }

    private record GroupNameField(int pageIndex, int groupIndex, EditBox field) {
    }

    private enum DragKind {
        MODULE,
        GROUP,
        PAGE
    }

    private static final class DragState {
        private final DragKind kind;
        private final String moduleId;
        private final BeefToolLayout.Page page;
        private final BeefToolLayout.Group group;
        private final double startX;
        private final double startY;
        private boolean moved;
        private double mouseX;
        private double mouseY;

        private DragState(DragKind kind, String moduleId, BeefToolLayout.Page page,
                          BeefToolLayout.Group group, double startX, double startY) {
            this.kind = kind;
            this.moduleId = moduleId;
            this.page = page;
            this.group = group;
            this.startX = startX;
            this.startY = startY;
            this.mouseX = startX;
            this.mouseY = startY;
        }

        static DragState module(String moduleId, double x, double y) {
            return new DragState(DragKind.MODULE, moduleId, null, null, x, y);
        }

        static DragState group(BeefToolLayout.Page page, BeefToolLayout.Group group, double x, double y) {
            return new DragState(DragKind.GROUP, null, page, group, x, y);
        }

        static DragState page(BeefToolLayout.Page page, double x, double y) {
            return new DragState(DragKind.PAGE, null, page, null, x, y);
        }
    }

    private record Rect(int left, int top, int width, int height) {
        int right() {
            return left + width;
        }

        int bottom() {
            return top + height;
        }

        boolean contains(double x, double y) {
            return x >= left && x < right() && y >= top && y < bottom();
        }
    }
}
