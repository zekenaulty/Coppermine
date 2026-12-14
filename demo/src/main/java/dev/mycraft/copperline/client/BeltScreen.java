package dev.mycraft.copperline.client;

import dev.mycraft.copperline.BeltContent;
import dev.mycraft.copperline.BeltMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** The belt uses the same station vocabulary while keeping the menu's real inventory slots intact. */
@EventBusSubscriber(modid = "mycraft", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class BeltScreen extends TransferDockScreen<BeltMenu> {
    private StationNavigation capabilities;
    private Button previous, next, sort, mode, pickup, run, fluids;
    private int railX, utilityY, shownMagnet = -1;
    private int controlMouseButton = -1;
    private double wheelRest;
    private long lastWheel;

    public BeltScreen(BeltMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 198;
        inventoryLabelY = 106;
    }

    @SubscribeEvent public static void register(RegisterMenuScreensEvent event) {
        event.register(BeltContent.MENU.get(), BeltScreen::new);
    }

    private static Component label(String key, String fallback, Object... args) {
        return Component.translatableWithFallback("gui.mycraft.belt." + key, fallback, args);
    }

    @Override protected void init() {
        super.init();
        leftPos = Math.max(StationNavigation.WIDTH + StationNavigation.GAP + 2, leftPos);
        initTransferDock();
        railX = leftPos - StationNavigation.WIDTH - StationNavigation.GAP;
        capabilities = new StationNavigation(railX, topPos, this::addRenderableWidget,
            () -> menu.getCarried().isEmpty(), StationNavigation.withPlayer(List.of(
                new StationNavigation.Entry(label("supplies", "Supplies"),
                    label("supplies_help", "Browse your belt storage. Left-click takes a stack; right-click takes one. Shift-click transfers to your inventory."),
                    () -> true, () -> !menu.editingFilters(), () -> send(2)),
                new StationNavigation.Entry(label("filters", "Filters"),
                    label("filters_help", "Choose which nearby drops the magnet may collect. Sample items are never consumed."),
                    () -> menu.radius() > 0, menu::editingFilters, () -> send(2)),
                StationNavigation.entry("workbench", "Workbench", "Craft by hand and manage this workshop's shared supplies.",
                    menu::hasWorkbench, () -> false, () -> send(BeltMenu.OPEN_WORKBENCH)),
                StationNavigation.entry("refine", "Refine", "Manage the refinery's meshes, production lanes and reservoirs.",
                    menu::hasRefinery, () -> false, () -> send(BeltMenu.OPEN_REFINERY))), () -> true));
        previous = button(Component.literal("‹"), 8, 18, 16, 0,
            label("previous_help", "Previous storage page. You can also scroll over the supplies."));
        next = button(Component.literal("›"), 51, 18, 16, 1,
            label("next_help", "Next storage page. You can also scroll over the supplies."));
        sort = addRenderableWidget(StationUi.button(label("sort", "Sort"), ignored -> {
                if (hasShiftDown()) ProjectTableScreen.cycleSortMode();
                sortBelt();
            }).bounds(leftPos + 73, topPos + 18, 32, 16).build());
        pickup = button(Component.empty(), 109, 18, 59, 4, Component.empty());
        mode = button(Component.empty(), 8, 18, 59, 3,
            label("filter_mode_help", "Cycle between collecting all items, collecting only listed items, and excluding listed items."));
        run = addRenderableWidget(StationUi.button(Component.empty(), ignored -> send(BeltMenu.TOGGLE_REFINERY))
            .bounds(railX + 3, topPos, StationNavigation.WIDTH - 6, 18)
            .tooltip(Tooltip.create(label("run_help", "Start or pause the fitted refinery. Production needs a worn belt, drive, and water and lava in its reservoirs."))).build());
        fluids = addRenderableWidget(StationUi.button(label("fluids", "Fill / drain"), ignored -> send(BeltMenu.TRANSFER_FLUID))
            .bounds(railX + 3, topPos, StationNavigation.WIDTH - 6, 18)
            .tooltip(Tooltip.create(label("fluids_help", "Pick up a water or lava bucket on your cursor, then click to fill the refinery. An empty bucket drains a reservoir."))).build());
        shownMagnet = -1;
        controlMouseButton = -1;
        sync();
    }

    private void send(int action) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    /** Pack this belt's groups from the first page in the shared Project Table order. */
    void sortBelt() {
        if (!menu.editingFilters() && menu.getCarried().isEmpty() && menu.pages() > 0)
            send(BeltMenu.SORT_BY_ID + ProjectTableScreen.sortMode());
    }

    static boolean isSupplies(Slot slot) { return slot != null && slot.index < BeltMenu.GROUPS; }

    private Button button(Component caption, int x, int y, int width, int id, Component help) {
        return addRenderableWidget(StationUi.button(caption, ignored -> send(id))
            .bounds(leftPos + x, topPos + y, width, 16).tooltip(Tooltip.create(help)).build());
    }

    private void sync() {
        capabilities.sync();
        boolean editing = menu.editingFilters();
        boolean emptyCursor = menu.getCarried().isEmpty();
        previous.visible = next.visible = sort.visible = !editing;
        sort.active = emptyCursor && menu.pages() > 0;
        sort.setTooltip(Tooltip.create(Component.empty().append(ProjectTableScreen.sortModeTooltip())
            .append("\n").append(label("sort_help", "Shift-click to change the order. R over the supplies also sorts."))));
        previous.active = emptyCursor && menu.pageIndex() > 0;
        next.active = emptyCursor && menu.pageIndex() + 1 < menu.pages();
        pickup.active = menu.radius() > 0;
        StationUi.select(pickup, pickup.active && menu.pickup());
        int magnet = menu.radius() * 2 + (menu.pickup() ? 1 : 0);
        if (shownMagnet != magnet) {
            shownMagnet = magnet;
            pickup.setMessage(menu.radius() == 0 ? label("no_magnet", "No magnet")
                : label("magnet_short", "Magnet %sm", menu.radius()));
            pickup.setTooltip(Tooltip.create(menu.radius() == 0
                ? label("install_magnet_help", "Add a Belt Magnet in the Project Table's Equipment view to collect nearby drops.")
                : Component.empty().append(menu.pickup() ? label("magnet_is_on", "Magnet on: collecting drops within %s blocks.", menu.radius())
                    : label("magnet_is_off", "Magnet off.")).append("\n")
                    .append(label("magnet_help", "Toggle nearby pickup within %s blocks. Your collection filter still applies.", menu.radius()))));
        }
        mode.visible = editing;
        mode.setMessage(switch (menu.filterMode()) {
            case 1 -> label("allow", "Allow list");
            case 2 -> label("block", "Block list");
            default -> label("all", "All items");
        });
        utilityY = capabilities.area().getY() + capabilities.area().getHeight() + 4;
        run.visible = fluids.visible = menu.hasRefinery();
        run.setY(utilityY + 16);
        fluids.setY(utilityY + 36);
        run.active = run.visible && emptyCursor;
        var carried = menu.getCarried();
        fluids.active = fluids.visible && (carried.is(Items.BUCKET) || carried.is(Items.WATER_BUCKET) || carried.is(Items.LAVA_BUCKET));
        run.setMessage(menu.running() ? label("pause", "Pause") : label("start", "Start"));
        StationUi.select(run, menu.running());
    }

    /** Keep JEI bookmarks clear of the capability rail and its refinery controls. */
    public List<Rect2i> capabilityAreas() {
        return withTransferArea(capabilities == null ? List.of() : List.of(new Rect2i(railX, topPos, StationNavigation.WIDTH,
            utilityY - topPos + (menu.hasRefinery() ? 60 : 64))));
    }

    @Override protected void containerTick() { super.containerTick(); sync(); }

    private Button controlAt(double x, double y) {
        for (var child : children()) if (child instanceof Button button && button.visible
                && x >= button.getX() && x < button.getX() + button.getWidth()
                && y >= button.getY() && y < button.getY() + button.getHeight()) return button;
        return null;
    }

    private boolean overRail(double x, double y) {
        return capabilities != null && x >= railX && x < railX + StationNavigation.WIDTH
            && y >= topPos && y < utilityY + (menu.hasRefinery() ? 60 : 64);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        var control = controlAt(x, y);
        if (control == null && !overRail(x, y)) return super.mouseClicked(x, y, button);
        // Disabled controls and the rail's empty space are still part of the UI, not an item-drop target.
        controlMouseButton = button;
        if (control != null && control.mouseClicked(x, y, button)) {
            setFocused(control);
            setDragging(button == 0);
        }
        return true;
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        if (button != controlMouseButton && controlAt(x, y) == null && !overRail(x, y))
            return super.mouseReleased(x, y, button);
        controlMouseButton = -1;
        if (getFocused() != null) getFocused().mouseReleased(x, y, button);
        setDragging(false);
        isQuickCrafting = false;
        quickCraftSlots.clear();
        clearDraggingState();
        // AbstractContainerScreen processes its own release after widget handling. Letting it run here
        // treats the external rail as slot -999 and drops the bucket returned by the server action.
        return true;
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return button == controlMouseButton || super.mouseDragged(x, y, button, dx, dy);
    }

    @Override protected boolean hasClickedOutside(double x, double y, int left, int top, int button) {
        return !overRail(x, y) && super.hasClickedOutside(x, y, left, top, button);
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        boolean over = x >= leftPos + 6 && x < leftPos + 170 && y >= topPos + 18 && y < topPos + 93;
        if (!over || menu.editingFilters() || menu.pages() < 2 || !menu.getCarried().isEmpty()
                || hasShiftDown() || hasControlDown() || hasAltDown() || dy == 0 || Math.abs(dx) > Math.abs(dy)) {
            wheelRest = 0;
            return super.mouseScrolled(x, y, dx, dy);
        }
        long now = Util.getMillis();
        if (now - lastWheel > 350 || Math.signum(wheelRest) != Math.signum(dy)) wheelRest = 0;
        lastWheel = now;
        wheelRest += Math.clamp(dy, -1.0, 1.0);
        if (Math.abs(wheelRest) >= .9999) {
            int direction = wheelRest > 0 ? 0 : 1;
            wheelRest -= Math.signum(wheelRest);
            if (direction == 0 ? previous.active : next.active) send(direction);
        }
        return true;
    }

    @Override protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        var result = new ArrayList<>(super.getTooltipFromContainerItem(stack));
        if (hoveredSlot != null && hoveredSlot.index < BeltMenu.GROUPS) {
            if (menu.editingFilters()) result.add(label("sample_help", "Filter sample · right-click to clear").copy().withStyle(ChatFormatting.GOLD));
            else result.add(label("stored", "%s stored", String.format(java.util.Locale.ROOT, "%,d", menu.count(hoveredSlot.index))).copy()
                .withStyle(ChatFormatting.AQUA));
        }
        return result;
    }

    @Override protected void renderSlotContents(GuiGraphics graphics, ItemStack stack, Slot slot, String vanillaCount) {
        if (slot.index >= BeltMenu.GROUPS || stack.isEmpty() || menu.editingFilters()) {
            super.renderSlotContents(graphics, stack, slot, vanillaCount);
            return;
        }
        int count = menu.count(slot.index);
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

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        sync();
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (isHovering(6, 94, 164, 10, mouseX, mouseY))
            graphics.renderTooltip(font, footer(), mouseX, mouseY);
        if (!menu.hasRefinery() && mouseX >= railX && mouseX < railX + StationNavigation.WIDTH
                && mouseY >= utilityY && mouseY < utilityY + 64)
            graphics.renderTooltip(font, label("upgrades_help", "Use a Project Table's Equipment view to fit drawers, matrices, magnets or a Project Table to the belt. Refinery fitting requires a Toolmaking Module."), mouseX, mouseY);
    }

    private Component footer() {
        if (menu.editingFilters()) return label("filter_hint", "Sample: set · Right-click: clear");
        if (menu.pages() == 0) return label("drawer_hint", "Fit a Barrel Drawer in Equipment.");
        return label("storage_hint", "Left: stack · Right: one");
    }

    @Override protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        StationUi.frame(graphics, leftPos, topPos, imageWidth, imageHeight);
        capabilities.render(graphics, font);
        renderTransferDock(graphics);
        StationUi.panel(graphics, leftPos + 5, topPos + 17, 166, 18);
        graphics.fill(leftPos + 5, topPos + 35, leftPos + 171, topPos + 93, 0xffc6bea6);
        graphics.fill(leftPos + 5, topPos + 171, leftPos + 171, topPos + 172, 0xffb5ac95);
        for (var slot : menu.slots) {
            if (slot.index == menu.transferDock().slotIndex()) continue;
            int x = leftPos + slot.x, y = topPos + slot.y;
            if (slot.index < BeltMenu.GROUPS && menu.editingFilters()) StationUi.ghostSlot(graphics, x, y);
            else StationUi.slot(graphics, x, y, slot.index >= BeltMenu.GROUPS || menu.pages() > 0);
        }
        StationUi.frame(graphics, railX, utilityY, StationNavigation.WIDTH, menu.hasRefinery() ? 60 : 64);
        if (menu.hasRefinery()) {
            StationUi.line(graphics, font, label("refinery", "Refinery"), railX + 5, utilityY + 5, StationNavigation.WIDTH - 10, StationUi.INK);
        } else {
            StationUi.line(graphics, font, label("upgrades", "Upgrades"), railX + 5, utilityY + 5, StationNavigation.WIDTH - 10, StationUi.INK);
            StationUi.status(graphics, font, label("upgrade_hint", "Fit parts in Equipment."),
                railX + 5, utilityY + 18, StationNavigation.WIDTH - 10, 4, StationUi.MUTED);
        }
    }

    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        StationUi.line(graphics, font, menu.editingFilters() ? label("collection_filters", "Collection filters") : title,
            8, 6, 160, StationUi.INK);
        StationUi.line(graphics, font, footer(), 8, 95, 160, StationUi.MUTED);
        StationUi.line(graphics, font, playerInventoryTitle, 8, inventoryLabelY, 160, StationUi.INK);
        if (!menu.editingFilters()) graphics.drawCenteredString(font,
            menu.pages() == 0 ? Component.literal("—") : Component.literal((menu.pageIndex() + 1) + "/" + menu.pages()),
            37, 22, StationUi.PANEL_TEXT);
    }
}
