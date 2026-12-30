package dev.zythis.coppermine.client;

import dev.zythis.coppermine.StationPlayerInventory;
import dev.zythis.coppermine.StationPlayerMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** Shared player controls and panel gestures. Settings-only views reuse rail protection without a personal panel. */
public abstract class StationInventoryScreen<T extends AbstractContainerMenu> extends StationScreen<T> {
    private StationPlayerInventoryUi personalUi;
    private final StationClickTrace trace;
    private int stationMouseButton = -1;
    /** Page scrollbars beside this screen's inventory grids (#242), rebuilt with the widgets. */
    private final List<PageScrollbar> scrollbars = new ArrayList<>();
    private long quietUntil;
    /** How long item tooltips stay hidden after the grid scrolls under the pointer. */
    private static final long QUIET_MS = 600;

    protected StationInventoryScreen(T menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        trace = menu instanceof StationPlayerMenu && Boolean.getBoolean("copperline.traceInventory")
            ? new StationClickTrace(menu) : null;
    }

    @Override protected void slotClicked(Slot slot, int index, int button, ClickType type) {
        if (trace != null) trace.begin(type + " button=" + button, index);
        super.slotClicked(slot, index, button, type);
    }

    protected final void stationButton(int action) {
        if (minecraft == null || minecraft.gameMode == null) return;
        if (trace != null) trace.begin("action=" + action, -1);
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    protected final StationPlayerInventory personalInventory() {
        return menu instanceof StationPlayerMenu station ? station.playerInventory() : null;
    }

    /** Call before positioning side panels and widgets. Center the complete station footprint where possible. */
    protected final void positionStationInventory() {
        // Keep the rail and portrait anchored across belt, workbench and refinery views.
        int rail = StationNavigation.WIDTH + StationNavigation.GAP;
        int right = personalInventory() == null ? 2 : 4 + StationPlayerInventoryUi.MIN_WIDTH;
        int anchor = (width - 212 - 4 - StationPlayerInventoryUi.WIDTH + rail) / 2;
        leftPos = Math.max(rail, Math.min(anchor, width - imageWidth - right));
        int footprint = Math.max(240, imageHeight);
        int space = Math.max(0, height - footprint);
        topPos = space >= 18 ? Math.max(18, space / 2) : space / 2;
    }

    protected final void initStationInventory() {
        scrollbars.clear();
        var personal = personalInventory();
        personalUi = personal == null ? null : new StationPlayerInventoryUi(menu, personal, leftPos, topPos,
            Math.clamp(width - leftPos - imageWidth - 4, StationPlayerInventoryUi.MIN_WIDTH, StationPlayerInventoryUi.WIDTH),
            this::addRenderableWidget, this::stationButton, () -> {
                if (menu.getCarried().isEmpty() && invtweaks.config.InvTweaksConfig.isSortEnabled(true))
                    dev.zythis.coppermine.mixin.client.RefoxedSortAccess.copperline$sort(true, getClass().getName());
            });
        if (personalUi != null) scrollbars.add(personalUi.scrollbar());
        stationMouseButton = -1;
    }

    /** Adds a page scrollbar for one of this screen's grids. Call from init, after initStationInventory. */
    final PageScrollbar addScrollbar(PageScrollbar bar) { scrollbars.add(bar); return bar; }
    /** Hold item tooltips back for a moment: the grid just moved under the pointer. */
    final void quietTooltips() { quietUntil = net.minecraft.Util.getMillis() + QUIET_MS; }
    private boolean tooltipsQuiet() {
        for (var bar : scrollbars) if (bar.dragging()) return true;
        return net.minecraft.Util.getMillis() < quietUntil;
    }

    protected final void renderStationInventory(GuiGraphics graphics) {
        if (personalUi != null) personalUi.render(graphics, font);
    }

    @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // The drawer wash and Belt paper cover the bar when drawn after the inventory panel (#867).
        // Finish the whole background first, still below slots, controls and tooltips.
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        for (var bar : scrollbars) bar.render(graphics, mouseX, mouseY);
    }
    protected final boolean isStationInventorySlot(Slot slot) { return personalUi != null && personalUi.owns(slot); }
    final boolean isPersonalBeltSlot(Slot slot) {
        var personal = personalInventory();
        return personal != null && slot != null && personal.isBeltSlot(slot);
    }
    final void sortPersonalBelt() { if (personalUi != null) personalUi.sortBelt(); }

    protected final List<Rect2i> withStationInventoryArea(List<Rect2i> areas) {
        if (personalUi == null) return areas;
        var result = new ArrayList<>(areas); result.add(personalUi.area()); return List.copyOf(result);
    }

    public List<Rect2i> capabilityAreas() { return withStationInventoryArea(List.of()); }

    private boolean overExternalDecoration(double x, double y) {
        if (x >= leftPos && x < leftPos + imageWidth && y >= topPos) return false;
        boolean inside = capabilityAreas().stream().anyMatch(area -> x >= area.getX() && x < area.getX() + area.getWidth()
            && y >= area.getY() && y < area.getY() + area.getHeight());
        if (!inside) return false;
        for (var slot : menu.slots) if (slot.isActive() && x >= leftPos + slot.x - 1 && x < leftPos + slot.x + 17
                && y >= topPos + slot.y - 1 && y < topPos + slot.y + 17) return false;
        return true;
    }

    protected boolean overStationControls(double x, double y) {
        return personalUi != null && (personalUi.containsHeader(x, y)
            || personalUi.containsCard(x, y) && !personalUi.overSlot(x, y)) || overExternalDecoration(x, y);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        for (var bar : scrollbars) if (bar.click(x, y, button)) {
            stationMouseButton = button;
            quietTooltips();
            return true;
        }
        if (!overStationControls(x, y)) return super.mouseClicked(x, y, button);
        stationMouseButton = button;
        var control = personalUi == null ? null : personalUi.controlAt(x, y);
        if (control == null) for (var child : children()) if (child instanceof Button candidate && candidate.visible
                && x >= candidate.getX() && x < candidate.getX() + candidate.getWidth()
                && y >= candidate.getY() && y < candidate.getY() + candidate.getHeight()) { control = candidate; break; }
        if (control != null && control.mouseClicked(x, y, button)) {
            setFocused(control); setDragging(button == 0);
        }
        return true;
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        boolean released = false;
        for (var bar : scrollbars) released |= bar.release();
        if (released) { stationMouseButton = -1; quietTooltips(); return true; }
        if (button != stationMouseButton && !overStationControls(x, y)) return super.mouseReleased(x, y, button);
        stationMouseButton = -1;
        if (getFocused() != null) getFocused().mouseReleased(x, y, button);
        setDragging(false); isQuickCrafting = false; quickCraftSlots.clear(); clearDraggingState();
        return true;
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        for (var bar : scrollbars) if (bar.drag(x, y)) return true;
        return button == stationMouseButton || super.mouseDragged(x, y, button, dx, dy);
    }

    @Override protected boolean hasClickedOutside(double x, double y, int left, int top, int button) {
        return !(personalUi != null && personalUi.containsCard(x, y)) && !overExternalDecoration(x, y)
            && super.hasClickedOutside(x, y, left, top, button);
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        for (var bar : scrollbars) if (bar.scroll(x, y, dy)) { quietTooltips(); return true; }
        if (personalUi != null && personalUi.scroll(x, y, dx, dy)) { quietTooltips(); return true; }
        return super.mouseScrolled(x, y, dx, dy);
    }

    @Override protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        var lines = super.getTooltipFromContainerItem(stack);
        var personal = personalInventory();
        if (personal == null || hoveredSlot == null) return lines;
        if (personal.isBeltSlot(hoveredSlot)) {
            var result = new ArrayList<>(lines);
            result.add(StationPlayerInventoryUi.label("stored", "%s stored in belt",
                String.format(java.util.Locale.ROOT, "%,d", personal.beltCount(hoveredSlot))).copy().withStyle(ChatFormatting.AQUA));
            return result;
        }
        if (personal.locked(hoveredSlot)) {
            var result = new ArrayList<>(lines);
            result.add(StationPlayerInventoryUi.label("host_locked", "Close this belt's workstation before removing its host belt.")
                .copy().withStyle(ChatFormatting.GOLD));
            return result;
        }
        return lines;
    }

    @Override protected void renderSlotContents(GuiGraphics graphics, ItemStack stack, Slot slot, String vanillaCount) {
        var personal = personalInventory();
        if (personal == null || !personal.isBeltSlot(slot) || stack.isEmpty()) {
            super.renderSlotContents(graphics, stack, slot, vanillaCount); return;
        }
        renderStoredStack(graphics, stack, slot, personal.beltCount(slot));
    }

    /** Keep native item decorations while fitting a counted drawer or Belt quantity in one cell. */
    protected final void renderStoredStack(GuiGraphics graphics, ItemStack stack, Slot slot, int count) {
        String shown = count < 100_000 ? Integer.toString(count) : count < 10_000_000 ? count / 1000 + "k"
            : count < 1_000_000_000 ? count / 1_000_000 + "M" : count / 1_000_000_000 + "G";
        if (count <= 99) { super.renderSlotContents(graphics, stack, slot, count > 1 ? shown : ""); return; }
        super.renderSlotContents(graphics, stack, slot, "");
        float scale = Math.min(1f, 16f / font.width(shown));
        graphics.pose().pushPose();
        graphics.pose().translate(slot.x + 16, slot.y + 16, 220);
        graphics.pose().scale(scale, scale, 1);
        graphics.drawString(font, shown, -font.width(shown), -8, 0xffffffff, true);
        graphics.pose().popPose();
    }

    @Override protected void renderTooltip(GuiGraphics graphics, int x, int y) {
        // While a grid is scrolling or its bar is held, tooltips would cover the items being looked for.
        if (tooltipsQuiet()) return;
        super.renderTooltip(graphics, x, y);
        if (personalUi != null) personalUi.renderTooltip(graphics, font, hoveredSlot, x, y);
    }
    @Override public void removed() {
        if (trace != null) trace.report("screen closed");
        BeltInventoryKey.stationClosed(menu.containerId);
        super.removed();
    }

    // Curios and menu data can arrive on different ticks. Update existing widgets in place
    // so the rail, focus, search field and in-progress clicks survive synchronization.
    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (personalUi != null) personalUi.sync();
        super.render(graphics, mouseX, mouseY, partialTick);
        if (trace != null) trace.frame();
    }

    @EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
    public static final class NativeControls {
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void initialized(ScreenEvent.Init.Post event) {
            if (!(event.getScreen() instanceof StationInventoryScreen<?> screen) || screen.personalInventory() == null) return;
            // The automatic sorter anchors itself to the last player/Curios slot and covers worn gear.
            // This shared header supplies its inventory sort action; machine transfers keep their own controls.
            for (var child : List.copyOf(event.getListenersList()))
                if (child instanceof invtweaks.gui.InvTweaksButton) event.removeListener(child);
        }
    }
}
