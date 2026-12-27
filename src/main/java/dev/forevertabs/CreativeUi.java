package dev.forevertabs;

import dev.forevertabs.mixin.CreativeScreenAccessor;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** Banners, collapsing, the jump bar and the tab-order button on the creative screen. */
public final class CreativeUi {
    private record Cell(int x, int y, TabBuilder.Header header) {}

    private static final int CELL = 20;
    static boolean openOrderScreen;

    // ---------------------------------------------------------------- geometry

    private static int firstRow(CreativeModeInventoryScreen screen) {
        int rows = Mth.positiveCeilDiv(screen.getMenu().items.size(), 9);
        float scroll = ((CreativeScreenAccessor) screen).forevertabs$getScrollOffs();
        return Math.max((int) ((double) (scroll * (float) (rows - 5)) + 0.5), 0);
    }

    private static int gridX(CreativeModeInventoryScreen s) {
        return s.getGuiLeft() + 8;
    }

    private static int gridY(CreativeModeInventoryScreen s) {
        return s.getGuiTop() + 17;
    }

    private static List<Cell> cells(CreativeModeInventoryScreen s, List<TabBuilder.Header> heads) {
        List<Cell> out = new ArrayList<>();
        int top = s.getGuiTop();
        int perCol = Math.max(1, TabConfig.get().jump_bar_rows);
        for (int i = 0; i < heads.size(); i++) {
            int col = i / perCol;
            int row = i % perCol;
            int x = s.getGuiLeft() - 4 - CELL - col * (CELL + 1);
            int y = top + row * CELL;
            if (x < 0) break;
            out.add(new Cell(x, y, heads.get(i)));
        }
        return out;
    }

    private static List<TabBuilder.Header> currentHeads() {
        CreativeModeTab tab = CreativeScreenAccessor.forevertabs$getSelectedTab();
        return TabBuilder.HEADERS.get(tab);
    }

    // ---------------------------------------------------------------- rendering

    public static void onRenderBackground(ContainerScreenEvent.Render.Background event) {
        if (!(event.getContainerScreen() instanceof CreativeModeInventoryScreen screen)) return;
        CreativeModeTab tab = CreativeScreenAccessor.forevertabs$getSelectedTab();
        List<TabBuilder.Header> heads = TabBuilder.HEADERS.get(tab);
        if (heads == null || heads.isEmpty()) return;
        int first = firstRow(screen);
        boolean toggle = TabConfig.get().collapsible_headers;
        GuiGraphics g = event.getGuiGraphics();
        for (TabBuilder.Header h : heads) {
            int r = h.row() - first;
            if (r < 0 || r >= 5) continue;
            boolean collapsed = TabConfig.collapsed().contains(TabBuilder.collapseKey(tab, h.data()));
            BannerRenderer.draw(g, h.data().section(), h.data().key(), gridX(screen), gridY(screen) + r * 18, collapsed, toggle);
        }
    }

    public static void onRenderPost(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof CreativeModeInventoryScreen screen) || !TabConfig.get().jump_bar) return;
        CreativeModeTab tab = CreativeScreenAccessor.forevertabs$getSelectedTab();
        List<TabBuilder.Header> heads = TabBuilder.HEADERS.get(tab);
        if (heads == null || heads.size() < 2) return;
        GuiGraphics g = event.getGuiGraphics();
        int first = firstRow(screen);
        TabBuilder.Header active = null;
        for (TabBuilder.Header h : heads) if (h.row() <= first) active = h;
        Cell hovered = null;
        for (Cell c : cells(screen, heads)) {
            boolean hover = event.getMouseX() >= c.x() && event.getMouseX() < c.x() + CELL && event.getMouseY() >= c.y() && event.getMouseY() < c.y() + CELL;
            if (hover) hovered = c;
            g.fill(c.x(), c.y(), c.x() + CELL, c.y() + CELL, 0xFF1E1E1E);
            int inner = c.header() == active ? 0xFFB8B8B8 : hover ? 0xFFA0A0A0 : 0xFF8B8B8B;
            g.fill(c.x() + 1, c.y() + 1, c.x() + CELL - 1, c.y() + CELL - 1, inner);
            g.renderItem(TabBuilder.iconFor(tab, c.header().data()), c.x() + 2, c.y() + 2);
        }
        if (hovered != null) {
            String title = hovered.header().data().section().title;
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal(title == null ? "" : title));
            lines.add(Component.literal("Right-click holding an item: set icon").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
            lines.add(Component.literal("Right-click empty-handed: reset icon").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
            g.renderComponentTooltip(Minecraft.getInstance().font, lines, event.getMouseX(), event.getMouseY());
        }
    }

    // ---------------------------------------------------------------- input

    public static void onMouseClicked(ScreenEvent.MouseButtonPressed.Pre event) {
        if (!(event.getScreen() instanceof CreativeModeInventoryScreen screen)) return;
        CreativeModeTab tab = CreativeScreenAccessor.forevertabs$getSelectedTab();
        List<TabBuilder.Header> heads = TabBuilder.HEADERS.get(tab);
        if (heads == null || heads.isEmpty()) return;
        double mx = event.getMouseX();
        double my = event.getMouseY();

        if (TabConfig.get().jump_bar && heads.size() >= 2) {
            for (Cell c : cells(screen, heads)) {
                if (mx >= c.x() && mx < c.x() + CELL && my >= c.y() && my < c.y() + CELL) {
                    if (event.getButton() == 1) {
                        String key = TabBuilder.collapseKey(tab, c.header().data());
                        ItemStack carried = screen.getMenu().getCarried();
                        if (carried.isEmpty()) TabConfig.get().icon_overrides.remove(key);
                        else TabConfig.get().icon_overrides.put(key, net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(carried.getItem()).toString());
                        TabConfig.save();
                        TabBuilder.clearIconCache();
                        click();
                        cancel(event);
                        return;
                    }
                    jumpTo(screen, tab, c.header().data());
                    click();
                    cancel(event);
                    return;
                }
            }
        }

        int gx = gridX(screen);
        int gy = gridY(screen);
        if (mx < gx || mx >= gx + BannerRenderer.W || my < gy || my >= gy + 5 * 18) return;
        int visualRow = (int) ((my - gy) / 18);
        int row = firstRow(screen) + visualRow;
        for (TabBuilder.Header h : heads) {
            if (h.row() != row) continue;
            cancel(event);
            if (!TabConfig.get().collapsible_headers || event.getButton() != 0) return;
            String key = TabBuilder.collapseKey(tab, h.data());
            if (net.minecraft.client.gui.screens.Screen.hasShiftDown()) {
                boolean anyOpen = heads.stream().anyMatch(o -> !TabConfig.collapsed().contains(TabBuilder.collapseKey(tab, o.data())));
                for (TabBuilder.Header o : heads) {
                    String k = TabBuilder.collapseKey(tab, o.data());
                    if (anyOpen) TabConfig.collapsed().add(k);
                    else TabConfig.collapsed().remove(k);
                }
            } else if (!TabConfig.collapsed().remove(key)) {
                TabConfig.collapsed().add(key);
            }
            TabConfig.saveState();
            refresh(screen, tab, h.data(), visualRow);
            click();
            return;
        }
    }

    private static boolean swallowRelease;

    private static void cancel(ScreenEvent.MouseButtonPressed.Pre event) {
        event.setCanceled(true);
        swallowRelease = true;
    }

    /** The creative screen also acts on mouse release (that is what dropped the held item), so eat the matching release. */
    public static void onMouseReleased(ScreenEvent.MouseButtonReleased.Pre event) {
        if (swallowRelease) {
            swallowRelease = false;
            if (event.getScreen() instanceof CreativeModeInventoryScreen) event.setCanceled(true);
        }
    }

    private static void click() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    /** Re-assembles the tab and keeps the given section's header on the given visual row. */
    private static void refresh(CreativeModeInventoryScreen screen, CreativeModeTab tab, TabBuilder.SectionData keep, int visualRow) {
        List<ItemStack> items = TabBuilder.assemble(tab);
        screen.getMenu().items.clear();
        screen.getMenu().items.addAll(items);
        int newRow = 0;
        for (TabBuilder.Header h : TabBuilder.HEADERS.get(tab)) if (h.data() == keep) newRow = h.row();
        scrollToRow(screen, newRow - visualRow);
    }

    private static void jumpTo(CreativeModeInventoryScreen screen, CreativeModeTab tab, TabBuilder.SectionData data) {
        if (TabConfig.collapsed().remove(TabBuilder.collapseKey(tab, data))) TabConfig.saveState();
        refresh(screen, tab, data, 0);
    }

    private static void scrollToRow(CreativeModeInventoryScreen screen, int row) {
        int rows = Mth.positiveCeilDiv(screen.getMenu().items.size(), 9);
        int max = rows - 5;
        float scroll = max <= 0 ? 0f : Mth.clamp((float) row / (float) max, 0f, 1f);
        ((CreativeScreenAccessor) screen).forevertabs$setScrollOffs(scroll);
        screen.getMenu().scrollTo(scroll);
    }

    // ---------------------------------------------------------------- tab order

    public static void onScreenInitPre(ScreenEvent.Init.Pre event) {
        if (event.getScreen() instanceof CreativeModeInventoryScreen) TabBuilder.applyTabOrder();
    }

    public static void onScreenInitPost(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof CreativeModeInventoryScreen screen) || !TabConfig.get().order_button) return;
        OrderButton b = new OrderButton(screen.getGuiLeft() + screen.getXSize() + 3, screen.getGuiTop() + 3,
                btn -> Minecraft.getInstance().setScreen(new TabOrderScreen(screen)));
        b.setTooltip(Tooltip.create(Component.literal("Reorder creative tabs")));
        event.addListener(b);
    }

    /** Small slot-styled button with an up/down arrow icon. */
    private static final class OrderButton extends Button {
        OrderButton(int x, int y, OnPress onPress) {
            super(x, y, 16, 16, Component.literal("Reorder tabs"), onPress, DEFAULT_NARRATION);
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x = getX();
            int y = getY();
            g.fill(x, y, x + 16, y + 16, 0xFF1E1E1E);
            g.fill(x + 1, y + 1, x + 15, y + 15, isHoveredOrFocused() ? 0xFFA0A0A0 : 0xFF8B8B8B);
            int c = 0xFF2E2E2E;
            g.fill(x + 5, y + 5, x + 7, y + 12, c);
            g.fill(x + 4, y + 5, x + 8, y + 6, c);
            g.fill(x + 3, y + 6, x + 9, y + 7, c);
            g.fill(x + 5, y + 4, x + 7, y + 5, c);
            g.fill(x + 9, y + 4, x + 11, y + 11, c);
            g.fill(x + 8, y + 10, x + 12, y + 11, c);
            g.fill(x + 7, y + 9, x + 13, y + 10, c);
            g.fill(x + 9, y + 11, x + 11, y + 12, c);
        }
    }

    public static void onClientTick(ClientTickEvent.Post event) {
        if (openOrderScreen && Minecraft.getInstance().screen == null) {
            openOrderScreen = false;
            Minecraft.getInstance().setScreen(new TabOrderScreen(null));
        }
    }
}
