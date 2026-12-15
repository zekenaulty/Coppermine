package dev.mycraft.copperline.client;

import dev.mycraft.copperline.BeltContent;
import dev.mycraft.copperline.StationPlayerInventory;
import dev.mycraft.copperline.StationPlayerMenu;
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
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** Native slot interaction and presentation for the personal section shared by station screens. */
public abstract class StationInventoryScreen<T extends AbstractContainerMenu> extends AbstractContainerScreen<T> {
    private StationPlayerInventoryUi personalUi;
    private int stationMouseButton = -1;
    private boolean displayedBelt, displayedWornBelt;

    protected StationInventoryScreen(T menu, Inventory inventory, Component title) { super(menu, inventory, title); }

    protected final StationPlayerInventory personalInventory() {
        return menu instanceof StationPlayerMenu station ? station.playerInventory() : null;
    }

    /** Call before positioning side panels and widgets. Center the complete station footprint where possible. */
    protected final void positionStationInventory() {
        positionStationInventory(StationNavigation.WIDTH + StationNavigation.GAP);
    }

    protected final void positionStationInventory(int rail) {
        var personal = personalInventory();
        if (personal == null) return;
        int right = 4 + StationPlayerInventoryUi.MIN_WIDTH;
        int maximumLeft = width - imageWidth - right;
        int centered = rail + (width - rail - imageWidth - 4 - StationPlayerInventoryUi.WIDTH) / 2;
        leftPos = Math.max(rail, Math.min(centered, maximumLeft));
        int completeHeight = Math.max(imageHeight, personal.layout().equipmentY() + StationPlayerInventoryUi.HEIGHT);
        topPos = Math.max(0, (height - completeHeight) / 2);
    }

    protected final void initStationInventory() {
        var personal = personalInventory();
        personalUi = personal == null ? null : new StationPlayerInventoryUi(menu, personal, leftPos, topPos,
            Math.clamp(width - leftPos - imageWidth - 4, StationPlayerInventoryUi.MIN_WIDTH, StationPlayerInventoryUi.WIDTH),
            this::addRenderableWidget, action -> {
                if (minecraft != null && minecraft.gameMode != null)
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
            }, () -> {
                if (menu.getCarried().isEmpty() && invtweaks.config.InvTweaksConfig.isSortEnabled(true))
                    dev.mycraft.copperline.mixin.client.RefoxedSortAccess.copperline$sort(true, getClass().getName());
            });
        stationMouseButton = -1;
        displayedBelt = personal != null && personal.hasBelt();
        displayedWornBelt = minecraft != null && minecraft.player != null && !BeltContent.worn(minecraft.player).isEmpty();
    }

    protected final void renderStationInventory(GuiGraphics graphics) {
        if (personalUi != null) personalUi.render(graphics, font);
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
        if (personalUi == null || x >= leftPos && x < leftPos + imageWidth) return false;
        boolean inside = capabilityAreas().stream().anyMatch(area -> x >= area.getX() && x < area.getX() + area.getWidth()
            && y >= area.getY() && y < area.getY() + area.getHeight());
        if (!inside) return false;
        for (var slot : menu.slots) if (slot.isActive() && x >= leftPos + slot.x - 1 && x < leftPos + slot.x + 17
                && y >= topPos + slot.y - 1 && y < topPos + slot.y + 17) return false;
        return true;
    }

    protected boolean overStationControls(double x, double y) {
        return personalUi != null && (personalUi.containsHeader(x, y)
            || personalUi.containsCard(x, y) && !personalUi.overSlot(x, y) || overExternalDecoration(x, y));
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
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
        if (button != stationMouseButton && !overStationControls(x, y)) return super.mouseReleased(x, y, button);
        stationMouseButton = -1;
        if (getFocused() != null) getFocused().mouseReleased(x, y, button);
        setDragging(false); isQuickCrafting = false; quickCraftSlots.clear(); clearDraggingState();
        return true;
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return button == stationMouseButton || super.mouseDragged(x, y, button, dx, dy);
    }

    @Override protected boolean hasClickedOutside(double x, double y, int left, int top, int button) {
        return !(personalUi != null && personalUi.containsCard(x, y)) && !overExternalDecoration(x, y)
            && super.hasClickedOutside(x, y, left, top, button);
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        return personalUi != null && personalUi.scroll(x, y, dx, dy) || super.mouseScrolled(x, y, dx, dy);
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
        int count = personal.beltCount(slot);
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
        super.renderTooltip(graphics, x, y);
        if (personalUi != null) personalUi.renderTooltip(graphics, font, hoveredSlot, x, y);
    }
    @Override public void removed() {
        BeltInventoryKey.stationClosed(menu.containerId);
        super.removed();
    }

    @Override protected void containerTick() {
        super.containerTick();
        var personal = personalInventory();
        if (personal == null || minecraft == null || minecraft.player == null || minecraft.screen != this) return;
        boolean worn = !BeltContent.worn(minecraft.player).isEmpty();
        if (displayedBelt != personal.hasBelt() || displayedWornBelt != worn) {
            // Recreate the entire control layout, without closing the placed station or touching its cursor.
            // The Curios update and menu data may arrive separately; either change refreshes the same view.
            setDragging(false); isQuickCrafting = false; quickCraftSlots.clear(); clearDraggingState();
            rebuildWidgets();
        }
        if (personalUi != null) personalUi.sync();
    }
    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (personalUi != null) personalUi.sync();
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @EventBusSubscriber(modid = "mycraft", value = Dist.CLIENT)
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
