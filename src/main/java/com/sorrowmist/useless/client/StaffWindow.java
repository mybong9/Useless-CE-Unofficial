package com.sorrowmist.useless.client;

import java.io.IOException;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.input.Mouse;

abstract class StaffWindow extends GuiScreen {
    static final int TITLE_HEIGHT = 23;
    private static final int MARGIN = 4;
    private static final int LEFT = 1, RIGHT = 2, TOP = 4, BOTTOM = 8, MOVE = 16;
    private final int defaultWidth;
    private final int defaultHeight;
    private final int minWidth;
    private final int minHeight;
    protected int left, top, windowWidth, windowHeight;
    private int operation, startX, startY, startLeft, startTop, startWidth, startHeight;
    private boolean chosenSize;
    private int scrollGrab = -1;

    StaffWindow(int w, int h, int minW, int minH) {
        defaultWidth = w;
        defaultHeight = h;
        minWidth = minW;
        minHeight = minH;
    }

    protected abstract StaffUiState.Window preferences();
    protected abstract String windowTitle();
    protected abstract void layout();
    protected abstract void renderBody(int x, int y, float partialTicks);
    protected int titleHeight() { return TITLE_HEIGHT; }
    protected boolean showFrameControls() { return true; }
    protected boolean titleClicked(int x, int y, int button) { return false; }
    protected ScrollBar scrollBar() { return null; }
    protected void setScrollPosition(int position) {}

    @Override
    public final void initGui() {
        StaffUiState.Window settings = preferences();
        int maxWidth = maxWidth(), maxHeight = maxHeight();
        windowWidth = MathHelper.clamp(settings.width, Math.min(minWidth, maxWidth), maxWidth);
        windowHeight = MathHelper.clamp(settings.height, Math.min(minHeight, maxHeight), maxHeight);
        left = MARGIN + (int) Math.round(MathHelper.clamp(settings.x, 0, 1) * Math.max(0, maxWidth - windowWidth));
        top = MARGIN + (int) Math.round(MathHelper.clamp(settings.y, 0, 1) * Math.max(0, maxHeight - windowHeight));
        layout();
    }

    protected final int maxWidth() { return Math.max(1, width - MARGIN * 2); }
    protected final int maxHeight() { return Math.max(1, height - MARGIN * 2); }

    protected final void saveWindow() {
        StaffUiState.Window settings = preferences();
        settings.x = (left - MARGIN) / (double) Math.max(1, maxWidth() - windowWidth);
        settings.y = (top - MARGIN) / (double) Math.max(1, maxHeight() - windowHeight);
        if (chosenSize) {
            settings.width = windowWidth;
            settings.height = windowHeight;
        }
        StaffUiState.get().save();
    }

    @Override
    public void drawScreen(int x, int y, float partialTicks) {
        StaffUi.backdrop(width, height, true);
        StaffUi.panel(left, top, windowWidth, windowHeight);
        if (StaffUi.ae() && showFrameControls()) {
            drawRect(left + 5, top + 4, left + windowWidth - 5, top + TITLE_HEIGHT - 2, StaffUi.AE_SLOT);
        }
        fontRenderer.drawString(StaffUi.clip(fontRenderer, windowTitle(), Math.max(1, windowWidth - 117)),
                left + 9, top + 9, StaffUi.text());
        if (showFrameControls()) {
            renderTitleButton(windowWidth - 101, 58, StaffUi.styleLabel(), x, y, partialTicks);
            if (!StaffUi.ae()) {
                StaffUi.round(left + windowWidth - 38, top + 5, 14, 14, 7, 0x706b8399);
                StaffUi.round(left + windowWidth - 21, top + 5, 14, 14, 7, 0xd7d76274);
            }
            fontRenderer.drawString("▣", left + windowWidth - 35, top + 8, StaffUi.text());
            fontRenderer.drawString("×", left + windowWidth - 17, top + 8, StaffUi.text());
        }
        renderBody(operation == 0 ? x : -10000, operation == 0 ? y : -10000, partialTicks);
        ScrollBar bar = scrollBar();
        if (bar != null) bar.draw(scrollGrab >= 0);
        int right = left + windowWidth - 4;
        int bottom = top + windowHeight - 4;
        int edge = edgeAt(x, y);
        int color = edge == 0 ? StaffUi.muted() : StaffUi.ACCENT;
        for (int side = 3; side <= 9; side += 3) {
            for (int dot = 0; dot < side; dot++) drawRect(right - side + dot, bottom - dot,
                    right - side + dot + 1, bottom - dot + 1, color);
        }
    }

    private void renderTitleButton(int x, int width, String label, int mx, int my, float partialTicks) {
        StaffUi.Button button = new StaffUi.Button(-1, left + x, top + 5, width, 14, label);
        button.drawButton(mc, mx, my, partialTicks);
    }

    @Override
    protected void mouseClicked(int x, int y, int button) throws IOException {
        ScrollBar bar = scrollBar();
        if (button == 0 && bar != null && bar.contains(x, y)) {
            scrollGrab = bar.grabOffset(y);
            setScrollPosition(bar.at(y - scrollGrab));
            return;
        }
        if (titleClicked(x, y, button)) return;
        if (button == 0 && within(x, y, left + 4, top + 4, windowWidth - 8, TITLE_HEIGHT - 4)) {
            if (showFrameControls() && within(x, y, left + windowWidth - 21, top + 5, 14, 14)) {
                mc.displayGuiScreen(null);
                return;
            }
            if (showFrameControls() && within(x, y, left + windowWidth - 38, top + 5, 14, 14)) {
                windowWidth = Math.min(defaultWidth, maxWidth());
                windowHeight = Math.min(defaultHeight, maxHeight());
                left = MARGIN + (maxWidth() - windowWidth) / 2;
                top = MARGIN + (maxHeight() - windowHeight) / 2;
                chosenSize = true;
                saveWindow();
                layout();
                return;
            }
            if (showFrameControls() && within(x, y, left + windowWidth - 101, top + 5, 58, 14)) {
                StaffUiState state = StaffUiState.get();
                state.aeStyle = !state.aeStyle;
                state.save();
                return;
            }
            startOperation(MOVE, x, y);
            return;
        }
        int edge = edgeAt(x, y);
        if (button == 0 && edge != 0) {
            startOperation(edge, x, y);
        } else if (within(x, y, left, top + titleHeight(), windowWidth, windowHeight - titleHeight())) {
            bodyClicked(x, y, button);
        }
    }

    protected void bodyClicked(int x, int y, int button) throws IOException {
        super.mouseClicked(x, y, button);
    }

    private void startOperation(int type, int x, int y) {
        operation = type;
        startX = x;
        startY = y;
        startLeft = left;
        startTop = top;
        startWidth = windowWidth;
        startHeight = windowHeight;
    }

    @Override
    protected void mouseClickMove(int x, int y, int button, long time) {
        if (scrollGrab >= 0 && button == 0) {
            ScrollBar bar = scrollBar();
            if (bar != null) setScrollPosition(bar.at(y - scrollGrab));
            return;
        }
        if (operation == 0 || button != 0) {
            super.mouseClickMove(x, y, button, time);
            return;
        }
        int dx = x - startX, dy = y - startY;
        if (operation == MOVE) {
            left = MathHelper.clamp(startLeft + dx, MARGIN, width - MARGIN - windowWidth);
            top = MathHelper.clamp(startTop + dy, MARGIN, height - MARGIN - windowHeight);
        } else {
            int endX = startLeft + startWidth, endY = startTop + startHeight;
            if ((operation & LEFT) != 0) left = MathHelper.clamp(startLeft + dx, MARGIN, endX - Math.min(minWidth, maxWidth()));
            if ((operation & TOP) != 0) top = MathHelper.clamp(startTop + dy, MARGIN, endY - Math.min(minHeight, maxHeight()));
            if ((operation & RIGHT) != 0) endX = MathHelper.clamp(endX + dx, left + Math.min(minWidth, maxWidth()), width - MARGIN);
            if ((operation & BOTTOM) != 0) endY = MathHelper.clamp(endY + dy, top + Math.min(minHeight, maxHeight()), height - MARGIN);
            windowWidth = endX - left;
            windowHeight = endY - top;
            chosenSize = true;
        }
        layout();
    }

    @Override
    protected void mouseReleased(int x, int y, int button) {
        if (scrollGrab >= 0 && button == 0) {
            scrollGrab = -1;
        } else if (operation != 0 && button == 0) {
            operation = 0;
            saveWindow();
        } else {
            super.mouseReleased(x, y, button);
        }
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int delta = Mouse.getEventDWheel();
        if (delta == 0 || operation != 0 || scrollGrab >= 0) return;
        int x = Mouse.getEventX() * width / mc.displayWidth;
        int y = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        if (within(x, y, left, top + TITLE_HEIGHT, windowWidth, windowHeight - TITLE_HEIGHT)) scroll(x, y, delta);
    }

    protected void scroll(int x, int y, int delta) {}

    private int edgeAt(int x, int y) {
        if (!within(x, y, left - 1, top - 1, windowWidth + 2, windowHeight + 2)) return 0;
        int edge = 0;
        if (x < left + 4) edge |= LEFT;
        else if (x >= left + windowWidth - 4) edge |= RIGHT;
        if (y < top + 4) edge |= TOP;
        else if (y >= top + windowHeight - 4) edge |= BOTTOM;
        return edge;
    }

    protected static boolean within(int x, int y, int bx, int by, int w, int h) {
        return x >= bx && x < bx + w && y >= by && y < by + h;
    }

    protected final void drawWidget(GuiButton button, int mouseX, int mouseY, float partialTicks) {
        button.drawButton(mc, mouseX, mouseY, partialTicks);
    }

    protected static final class ScrollBar {
        private final int x, y, height, position, maximum, thumbHeight;
        private final boolean toolStyle;

        ScrollBar(int x, int y, int height, int position, int maximum, int visible, int minimumThumb, boolean toolStyle) {
            this.x = x;
            this.y = y;
            this.height = height;
            this.position = position;
            this.maximum = maximum;
            this.toolStyle = toolStyle;
            thumbHeight = Math.min(height - 1, Math.max(minimumThumb, height * visible / (visible + maximum)));
        }

        private int thumbTop() { return y + Math.round((height - thumbHeight) * (float) position / maximum); }

        int grabOffset(int mouseY) {
            int offset = mouseY - thumbTop();
            return offset >= 0 && offset < thumbHeight ? offset : thumbHeight / 2;
        }

        int at(int top) {
            return MathHelper.clamp(Math.round((top - y) * (float) maximum / (height - thumbHeight)), 0, maximum);
        }

        boolean contains(int mx, int my) { return within(mx, my, x - 2, y, 8, height); }

        void drawThumb(int width, int color) {
            int thumbY = thumbTop();
            drawRect(x, thumbY, x + width, thumbY + thumbHeight, color);
        }

        private void draw(boolean active) {
            int width = toolStyle ? 5 : 4;
            int trackColor = toolStyle ? 0x55303c48 : StaffUi.ae() ? 0xff9a9fb4 : 0x55303a46;
            int thumbColor = toolStyle ? (active ? 0xff51b7eb : 0xbb92a9bd) : StaffUi.ae() ? 0xff517497 : 0xff3299ff;
            drawRect(x, y, x + width, y + height, trackColor);
            drawThumb(width, thumbColor);
        }
    }

    @Override public void onGuiClosed() { saveWindow(); }
    @Override public boolean doesGuiPauseGame() { return false; }
}
