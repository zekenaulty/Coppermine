package dev.zythis.coppermine.client;

import dev.zythis.coppermine.BeltContent;
import dev.zythis.coppermine.BeltSwitch;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeUpdateListener;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The Inventory / Belt switch on every screen {@link BeltSwitch} accepts (#955). While the belt is shown, its cells
 * are drawn in place of the 27 bag slots, and {@code BeltSwitchScreenMixin} makes those slots neither drawn nor found,
 * so hovering, dragging, number keys and other mods can't reach the hidden bag.
 */
@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
public final class BeltSwitchClient {
    private static final int HEIGHT = 11, GRID = 162, ROWS = 54;
    private static final int EDGE = 0xff3b2a1c, LIT = 0xffc88a4a, DARK = 0xff2a1a0c, PALE = 0xffd8c8b0, FRAME = 0xff5a3f28, CELL = 0xffa58a68;

    private static AbstractContainerScreen<?> screen;
    private static List<Slot> bag = List.of();
    private static boolean belt;
    private static int page, swallow = -1;
    private static Rect2i tab;
    private static PageScrollbar bar;
    private static int barX, barY;
    private static final List<AbstractWidget> hidden = new ArrayList<>();
    private static ItemStack seenBelt = ItemStack.EMPTY;
    private static CustomData seenData;
    private static BeltSwitch.View view = BeltSwitch.View.NONE;

    private BeltSwitchClient() {}

    /** The switch is on this screen now. */
    static boolean available(Screen s) { return s == screen && !bag.isEmpty(); }
    /** This slot is part of the bag the belt is covering. */
    public static boolean covers(AbstractContainerScreen<?> s, Slot slot) {
        return belt && s == screen && !bag.isEmpty() && slot.index >= 0 && bag.contains(slot);
    }
    /** The belt is showing, so a click that searches every slot by itself would reach the hidden bag. */
    public static boolean searches(AbstractContainerScreen<?> s, ClickType type) {
        return belt && s == screen && !bag.isEmpty() && (type == ClickType.PICKUP_ALL || type == ClickType.QUICK_MOVE);
    }
    static int width() { var font = Minecraft.getInstance().font; return font.width(name(font, false)) + font.width(name(font, true)) + 9; }
    private static String name(Font font, boolean beltSide) {
        return font.plainSubstrByWidth((beltSide ? StationPlayerInventoryUi.label("belt", "Belt") : text("bag", "Bag")).getString(), 34);
    }
    private static Component text(String key, String fallback, Object... args) {
        return Component.translatableWithFallback("gui.coppermine.belt_switch." + key, fallback, args);
    }

    /** Areas JEI should keep clear. */
    public static List<Rect2i> areas() {
        if (screen == null || bag.isEmpty() || tab == null || Minecraft.getInstance().screen != screen) return List.of();
        return belt && view.pages() > 1 ? List.of(tab, new Rect2i(barX, barY, PageScrollbar.WIDTH, ROWS)) : List.of(tab);
    }
    /** The belt item under the pointer, for JEI. */
    public static Optional<Hover> hovered(double x, double y) {
        if (Minecraft.getInstance().screen != screen || !belt || bag.isEmpty()) return Optional.empty();
        int cell = cellAt(x, y);
        var stack = cell < 0 ? ItemStack.EMPTY : view.shown(cell);
        if (stack.isEmpty()) return Optional.empty();
        int i = cell - page * BeltSwitch.PAGE;
        return Optional.of(new Hover(stack, new Rect2i(left() + i % 9 * 18, top() + i / 9 * 18, 16, 16)));
    }
    public record Hover(ItemStack stack, Rect2i area) {}

    private static int left() { return screen.getGuiLeft() + bag.getFirst().x; }
    private static int top() { return screen.getGuiTop() + bag.getFirst().y; }

    @SubscribeEvent
    static void opened(ScreenEvent.Init.Post event) {
        hidden.clear(); // A resize rebuilds the widgets.
        bar = null;
        swallow = -1;
        if (event.getScreen() == screen || !(event.getScreen() instanceof AbstractContainerScreen<?>) && stillOpen()) return;
        // Every screen starts on the bag.
        screen = event.getScreen() instanceof AbstractContainerScreen<?> s && !(s instanceof CreativeModeInventoryScreen) ? s : null;
        bag = List.of(); belt = false; page = 0; tab = null;
    }
    /** A JEI recipe page covers the machine without closing it, so the player comes back to the side they left. */
    private static boolean stillOpen() {
        var player = Minecraft.getInstance().player;
        return screen != null && player != null && player.containerMenu == screen.getMenu();
    }
    @SubscribeEvent
    static void closed(ScreenEvent.Closing event) {
        if (event.getScreen() != screen || stillOpen()) return;
        screen = null; bag = List.of(); belt = false; tab = null; bar = null; hidden.clear();
        seenBelt = ItemStack.EMPTY; seenData = null; view = BeltSwitch.View.NONE;
    }

    /** Slots, widgets and the worn belt can all change while a screen is open. */
    private static void refresh() {
        var mc = Minecraft.getInstance();
        bag = List.of();
        if (mc.player != null && !mc.player.isSpectator()) {
            var worn = BeltContent.worn(mc.player);
            var data = worn.get(DataComponents.CUSTOM_DATA);
            if (worn != seenBelt || data != seenData) { seenBelt = worn; seenData = data; view = BeltSwitch.view(mc.player); }
            if (view.cells() > 0 && !bookCoversScreen()) bag = grid(BeltSwitch.bag(screen.getMenu(), mc.player));
        }
        if (bag.isEmpty()) belt = false;
        page = Math.clamp(page, 0, Math.max(0, view.pages() - 1));
        sorters();
        if (bag.isEmpty()) { tab = null; return; }
        tab = place();
        int x = left() + GRID, y = top() - 1;
        if (bar == null || x != barX || y != barY) {
            barX = x; barY = y;
            bar = new PageScrollbar(x, y, ROWS, () -> view.pages(), () -> page, p -> page = p, () -> true, () -> belt);
        }
    }
    /** At small widths an open recipe book replaces the whole panel. */
    private static boolean bookCoversScreen() {
        return screen.width < 379 && screen instanceof RecipeUpdateListener book && book.getRecipeBookComponent().isVisible();
    }
    private static List<Slot> grid(List<Slot> slots) {
        for (int i = 0; i < slots.size(); i++) {
            var slot = slots.get(i);
            if (slot.x != slots.getFirst().x + i % 9 * 18 || slot.y != slots.getFirst().y + i / 9 * 18) return List.of();
        }
        return slots;
    }
    /** Inventory Tweaks would sort the bag nobody can see. */
    private static void sorters() {
        if (!belt) {
            hidden.forEach(widget -> widget.visible = true);
            hidden.clear();
            return;
        }
        for (var child : screen.children())
            if (child instanceof invtweaks.gui.InvTweaksButton button && button.visible && button.getY() > top() - 20 && !hidden.contains(button)) {
                button.visible = false;
                hidden.add(button);
            }
    }

    /** The first clear place: above the bag from right to left, then beside it. */
    private static Rect2i place() {
        int w = width(), x = left() - 1, y = top() - 1;
        if (screen instanceof BeltTabHost host) {
            var own = host.beltTab(w, HEIGHT);
            if (own != null) return own;
        }
        int right = x + GRID - w;
        for (var spot : List.of(new Rect2i(right, y - HEIGHT - 1, w, HEIGHT), new Rect2i(right, y - HEIGHT + 1, w, HEIGHT - 1),
                new Rect2i(x + 60, y - HEIGHT - 1, w, HEIGHT), new Rect2i(x, y - HEIGHT - 1, w, HEIGHT)))
            if (clear(spot)) return spot;
        return new Rect2i(x + GRID + PageScrollbar.WIDTH + 2, y + 36, w, HEIGHT);
    }
    private static boolean clear(Rect2i spot) {
        for (var slot : screen.getMenu().slots)
            if (slot.isActive() && hits(spot, screen.getGuiLeft() + slot.x - 1, screen.getGuiTop() + slot.y - 1, 18, 18)) return false;
        for (var child : screen.children())
            if (child instanceof AbstractWidget widget && widget.visible
                    && hits(spot, widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight())) return false;
        return true;
    }
    private static boolean hits(Rect2i a, int x, int y, int w, int h) {
        return a.getX() < x + w && x < a.getX() + a.getWidth() && a.getY() < y + h && y < a.getY() + a.getHeight();
    }
    private static boolean in(Rect2i a, double x, double y) {
        return x >= a.getX() && x < a.getX() + a.getWidth() && y >= a.getY() && y < a.getY() + a.getHeight();
    }
    private static boolean beltHalf(double x) { return x >= tab.getX() + split(); }
    private static int split() { var font = Minecraft.getInstance().font; return font.width(name(font, false)) + 4; }

    private static boolean overGrid(double x, double y) {
        return x >= left() - 1 && x < left() - 1 + GRID && y >= top() - 1 && y < top() - 1 + ROWS;
    }
    /** The belt cell at this point, or -1. */
    private static int cellAt(double x, double y) {
        if (!overGrid(x, y)) return -1;
        int cell = page * BeltSwitch.PAGE + (int) (y - top() + 1) / 18 * 9 + (int) (x - left() + 1) / 18;
        return cell < view.cells() ? cell : -1;
    }

    @SubscribeEvent
    static void before(ScreenEvent.Render.Pre event) { if (event.getScreen() == screen && screen != null) refresh(); }

    @SubscribeEvent
    static void draw(ContainerScreenEvent.Render.Foreground event) {
        if (event.getContainerScreen() != screen || bag.isEmpty() || tab == null) return;
        var g = event.getGuiGraphics();
        var font = Minecraft.getInstance().font;
        g.pose().pushPose();
        g.pose().translate(-screen.getGuiLeft(), -screen.getGuiTop(), 0);
        int x = tab.getX(), y = tab.getY(), w = tab.getWidth(), h = tab.getHeight(), split = split();
        g.fill(x, y, x + w, y + h, EDGE);
        if (belt) g.fill(x + split, y + 1, x + w - 1, y + h - 1, LIT); else g.fill(x + 1, y + 1, x + split, y + h - 1, LIT);
        g.drawString(font, name(font, false), x + 3, y + (h - 7) / 2, belt ? PALE : DARK, false);
        g.drawString(font, name(font, true), x + split + 3, y + (h - 7) / 2, belt ? DARK : PALE, false);
        if (belt) {
            g.fill(left() - 1, top() - 1, left() - 1 + GRID, top() - 1 + ROWS, FRAME);
            for (int i = 0; i < BeltSwitch.PAGE; i++) {
                int cx = left() + i % 9 * 18, cy = top() + i / 9 * 18, cell = page * BeltSwitch.PAGE + i;
                g.fill(cx, cy, cx + 16, cy + 16, CELL);
                if (cell >= view.cells()) continue;
                var stack = view.shown(cell);
                if (!stack.isEmpty()) { g.renderItem(stack, cx, cy); count(g, font, stack, cx, cy, view.count(cell)); }
            }
            int over = cellAt(event.getMouseX(), event.getMouseY());
            if (over >= 0) {
                int i = over - page * BeltSwitch.PAGE;
                AbstractContainerScreen.renderSlotHighlight(g, left() + i % 9 * 18, top() + i / 9 * 18, 0);
            }
            bar.render(g, event.getMouseX(), event.getMouseY());
        }
        g.pose().popPose();
    }
    /** The same counts as the station belt tab. */
    private static void count(GuiGraphics g, Font font, ItemStack stack, int x, int y, int count) {
        String shown = count < 100_000 ? Integer.toString(count) : count < 10_000_000 ? count / 1000 + "k"
            : count < 1_000_000_000 ? count / 1_000_000 + "M" : count / 1_000_000_000 + "G";
        g.renderItemDecorations(font, stack, x, y, count > 1 && count <= 99 ? shown : "");
        if (count <= 99) return;
        float scale = Math.min(1f, 16f / font.width(shown));
        g.pose().pushPose();
        g.pose().translate(x + 16, y + 16, 200);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, shown, -font.width(shown), -8, 0xffffffff, true);
        g.pose().popPose();
    }

    @SubscribeEvent
    static void tooltips(ScreenEvent.Render.Post event) {
        if (event.getScreen() != screen || screen == null || bag.isEmpty() || tab == null || bar.dragging()) return;
        var mc = Minecraft.getInstance();
        int x = event.getMouseX(), y = event.getMouseY();
        var g = event.getGuiGraphics();
        if (in(tab, x, y)) {
            var help = beltHalf(x) ? text("belt_help", "Your worn Work Belt. Left-click takes a stack and right-click takes half. Shift-click sends a stack to this screen.")
                : text("bag_help", "Your carried inventory.");
            g.renderTooltip(mc.font, mc.font.split(help, 190), x, y);
            return;
        }
        int cell = belt && screen.getMenu().getCarried().isEmpty() ? cellAt(x, y) : -1;
        if (cell < 0) return;
        var stack = view.shown(cell);
        if (stack.isEmpty()) return;
        var lines = new ArrayList<>(Screen.getTooltipFromItem(mc, stack));
        lines.add(text("count", "%s in your belt", String.format(Locale.ROOT, "%,d", view.count(cell))).copy().withStyle(ChatFormatting.AQUA));
        g.renderTooltip(mc.font, lines, stack.getTooltipImage(), stack, x, y);
    }

    private static void send(BeltSwitch.Gesture gesture, int button, int target, ItemStack expected) {
        PacketDistributor.sendToServer(new BeltSwitch.Click(screen.getMenu().containerId, gesture, button, target, expected));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void press(ScreenEvent.MouseButtonPressed.Pre event) {
        if (event.getScreen() != screen || screen == null) return;
        refresh();
        if (bag.isEmpty()) return;
        double x = event.getMouseX(), y = event.getMouseY();
        int button = event.getButton();
        if (in(tab, x, y)) {
            if (button == 0 && belt != beltHalf(x)) {
                belt = !belt;
                sorters();
                Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance
                    .forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1f));
            }
            take(event, button);
            return;
        }
        if (!belt) return;
        if (bar.click(x, y, button)) { take(event, button); return; }
        boolean empty = screen.getMenu().getCarried().isEmpty();
        if (overGrid(x, y)) {
            take(event, button);
            int cell = cellAt(x, y);
            if (cell >= 0 && button <= 1)
                send(Screen.hasShiftDown() && empty ? BeltSwitch.Gesture.SEND : BeltSwitch.Gesture.PICKUP, button, cell, view.shown(cell));
            return;
        }
        // Shift-click elsewhere would fill the hidden bag.
        var slot = screen.getSlotUnderMouse();
        if (button <= 1 && empty && Screen.hasShiftDown() && slot != null && slot.hasItem()) {
            take(event, button);
            send(BeltSwitch.Gesture.FETCH, button, slot.index, ItemStack.EMPTY);
        }
    }
    private static void take(ScreenEvent.MouseButtonPressed.Pre event, int button) { swallow = button; event.setCanceled(true); }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void release(ScreenEvent.MouseButtonReleased.Pre event) {
        if (event.getScreen() != screen || swallow != event.getButton()) return;
        swallow = -1;
        if (bar != null) bar.release();
        event.setCanceled(true);
    }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void drag(ScreenEvent.MouseDragged.Pre event) {
        if (event.getScreen() != screen || swallow < 0) return;
        if (bar != null) bar.drag(event.getMouseX(), event.getMouseY());
        event.setCanceled(true);
    }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void scroll(ScreenEvent.MouseScrolled.Pre event) {
        if (event.getScreen() != screen || !belt || bag.isEmpty()) return;
        double x = event.getMouseX(), y = event.getMouseY();
        // The wheel over the cells turns pages like the wheel over the bar.
        if (bar.scroll(overGrid(x, y) ? barX : x, y, event.getScrollDeltaY()) || overGrid(x, y)) event.setCanceled(true);
    }
}
