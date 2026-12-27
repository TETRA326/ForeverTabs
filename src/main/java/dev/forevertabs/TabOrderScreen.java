package dev.forevertabs;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.neoforge.common.CreativeModeTabRegistry;
import org.lwjgl.glfw.GLFW;

/** Simple list for reordering creative tabs. Saves into tabs.json "tab_order". */
public final class TabOrderScreen extends Screen {
    private static final int ROW = 20;
    private final Screen parent;
    private final List<CreativeModeTab> tabs = new ArrayList<>();
    private int selected = -1;
    private int scroll;
    private int listX;
    private int listW;
    private int listTop;
    private int listBottom;

    public TabOrderScreen(Screen parent) {
        super(Component.literal("Forever Tabs: tab order"));
        this.parent = parent;
        TabBuilder.applyTabOrder();
        for (CreativeModeTab t : CreativeModeTabRegistry.getSortedCreativeModeTabs()) {
            if (t.getType() == CreativeModeTab.Type.CATEGORY && t.shouldDisplay()) tabs.add(t);
        }
    }

    @Override
    protected void init() {
        listW = Math.min(260, width - 110);
        listX = (width - listW) / 2 - 38;
        listTop = 32;
        listBottom = height - 48;
        int bx = listX + listW + 10;
        int y = listTop;
        addIcon(bx, y, 0, -1, "Move up");
        addIcon(bx + 24, y, 1, -5, "Move up 5");
        addIcon(bx + 48, y, 2, -10000, "Move to top");
        addIcon(bx, y + 24, 3, 1, "Move down");
        addIcon(bx + 24, y + 24, 4, 5, "Move down 5");
        addIcon(bx + 48, y + 24, 5, 10000, "Move to bottom");
        addRenderableWidget(Button.builder(Component.literal("Save"), b -> save()).bounds(width / 2 - 104, height - 28, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> onClose()).bounds(width / 2 + 4, height - 28, 100, 20).build());
    }

    private void addIcon(int x, int y, int kind, int delta, String tip) {
        IconButton b = new IconButton(x, y, kind, btn -> move(delta), Component.literal(tip));
        b.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(tip)));
        addRenderableWidget(b);
    }

    /** 20x20 button with a drawn arrow icon. kind 0-2 = up / up 5 / top, 3-5 = down / down 5 / bottom. */
    private static final class IconButton extends Button {
        private final int kind;

        IconButton(int x, int y, int kind, OnPress press, Component name) {
            super(x, y, 20, 20, name, press, DEFAULT_NARRATION);
            this.kind = kind;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x = getX();
            int y = getY();
            g.fill(x, y, x + 20, y + 20, 0xFF000000);
            g.fill(x + 1, y + 1, x + 19, y + 19, isHoveredOrFocused() ? 0xFF5A5A5A : 0xFF3A3A3A);
            g.fill(x + 1, y + 1, x + 19, y + 2, 0xFF6A6A6A);
            int c = 0xFFFFFFFF;
            boolean up = kind < 3;
            int variant = kind % 3;
            int cx = variant == 1 ? x + 7 : x + 10;
            drawArrow(g, cx, y + 5, up, c);
            if (variant == 1) {
                net.minecraft.client.gui.Font f = net.minecraft.client.Minecraft.getInstance().font;
                g.drawString(f, "5", x + 12, y + 6, c, false);
            } else if (variant == 2) {
                if (up) g.fill(x + 5, y + 3, x + 15, y + 4, c);
                else g.fill(x + 5, y + 16, x + 15, y + 17, c);
            }
        }

        /** Arrow 9 px wide, 11 px tall; top is the y of its bounding box. */
        private static void drawArrow(GuiGraphics g, int cx, int top, boolean up, int c) {
            for (int i = 0; i < 4; i++) {
                int row = up ? top + i : top + 10 - i;
                g.fill(cx - i - 1, row, cx + i + 1, row + 1, c);
            }
            if (up) g.fill(cx - 1, top + 4, cx + 1, top + 11, c);
            else g.fill(cx - 1, top, cx + 1, top + 7, c);
        }
    }

    private int visibleRows() {
        return Math.max(1, (listBottom - listTop) / ROW);
    }

    private void move(int delta) {
        if (selected < 0 || selected >= tabs.size()) return;
        int target = Math.max(0, Math.min(tabs.size() - 1, selected + delta));
        CreativeModeTab t = tabs.remove(selected);
        tabs.add(target, t);
        selected = target;
        if (selected < scroll) scroll = selected;
        if (selected >= scroll + visibleRows()) scroll = selected - visibleRows() + 1;
    }

    private void save() {
        TabConfig.Root cfg = TabConfig.get();
        List<String> order = new ArrayList<>();
        for (CreativeModeTab t : tabs) {
            ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(t);
            if (id != null) order.add(id.toString());
        }
        for (String old : cfg.tab_order) if (!order.contains(old)) order.add(old);
        cfg.tab_order = order;
        TabConfig.save();
        TabBuilder.applyTabOrder();
        onClose();
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, 12, 0xFFFFFF);
        g.fill(listX - 1, listTop - 1, listX + listW + 1, listBottom + 1, 0xFF000000);
        g.fill(listX, listTop, listX + listW, listBottom, 0xFF2A2A2A);
        int rows = visibleRows();
        for (int i = 0; i < rows && scroll + i < tabs.size(); i++) {
            int idx = scroll + i;
            CreativeModeTab t = tabs.get(idx);
            int y = listTop + i * ROW;
            boolean hover = mouseX >= listX && mouseX < listX + listW && mouseY >= y && mouseY < y + ROW;
            if (idx == selected) g.fill(listX, y, listX + listW, y + ROW, 0xFF4A6A9A);
            else if (hover) g.fill(listX, y, listX + listW, y + ROW, 0xFF3A3A3A);
            g.drawString(font, String.valueOf(idx + 1), listX + 4, y + 6, 0xFF9A9A9A, false);
            g.renderItem(t.getIconItem(), listX + 24, y + 2);
            g.drawString(font, t.getDisplayName(), listX + 44, y + 6, 0xFFFFFFFF, false);
        }
        g.drawCenteredString(font, Component.literal("Click a tab, then move it. Arrow keys work too (Shift+arrow moves)."), width / 2, listBottom + 4, 0xFFAAAAAA);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (mx >= listX && mx < listX + listW && my >= listTop && my < listBottom) {
            int idx = scroll + (int) ((my - listTop) / ROW);
            if (idx < tabs.size()) selected = idx;
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scroll = Math.max(0, Math.min(Math.max(0, tabs.size() - visibleRows()), scroll - (int) Math.signum(sy) * 3));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        boolean shift = (mods & GLFW.GLFW_MOD_SHIFT) != 0;
        if (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN) {
            int d = key == GLFW.GLFW_KEY_UP ? -1 : 1;
            if (shift) move(d);
            else if (!tabs.isEmpty()) {
                selected = Math.max(0, Math.min(tabs.size() - 1, selected + d));
                if (selected < scroll) scroll = selected;
                if (selected >= scroll + visibleRows()) scroll = selected - visibleRows() + 1;
            }
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
