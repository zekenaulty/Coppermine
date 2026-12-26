package dev.zythis.coppermine.client;

import dev.zythis.coppermine.BeltContent;
import dev.zythis.coppermine.BeltMenu;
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
@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class BeltScreen extends TransferDockScreen<BeltMenu> {
    private StationNavigation capabilities;
    @Override protected StationNavigation navigation() { return capabilities; }
    private Button previous, next, sort, mode, pickup, run, fluids;
    private int railX, shownMagnet = -1;
    private double wheelRest;
    private long lastWheel;
    /** Display filters (#243), shared with the belt workbench's drawer since both show the belt's own storage. */
    private dev.zythis.coppermine.ItemFilters.View filters;
    private dev.zythis.coppermine.ItemFilters.Rules sentRules;
    private FilterOverlay filterPanel;
    private Button filterButton;
    private BeltChargerPanel charger;

    public BeltScreen(BeltMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = BeltMenu.LAYOUT.mainWidth();
        imageHeight = 224;
        inventoryLabelY = 130;
    }

    @SubscribeEvent public static void register(RegisterMenuScreensEvent event) {
        event.register(BeltContent.MENU.get(), BeltScreen::new);
    }

    private static Component label(String key, String fallback, Object... args) {
        return Component.translatableWithFallback("gui.coppermine.belt." + key, fallback, args);
    }

    @Override protected void init() {
        super.init();
        positionStationInventory();
        initTransferDock();
        railX = leftPos - StationNavigation.WIDTH - StationNavigation.GAP;
        capabilities=StationNavigation.forStation(railX,topPos,this::addRenderableWidget,
            ()->menu.getCarried().isEmpty(),menu.navigation(), action -> {
                charger.setOpen(false);
                send(action);
            });
        previous = button(Component.literal("‹"), 8, 18, 16, 0,
            label("previous_help", "Previous storage page. You can also scroll over the supplies."));
        next = button(Component.literal("›"), 51, 18, 16, 1,
            label("next_help", "Next storage page. You can also scroll over the supplies."));
        sort = addRenderableWidget(StationUi.button(label("sort", "Sort"), ignored -> {
                if (hasShiftDown()) ProjectTableScreen.cycleSortMode();
                sortBelt();
            }).bounds(leftPos + 73, topPos + 18, 30, 16).build());
        pickup = button(Component.empty(), 117, 18, 59, 4, Component.empty());
        mode = button(Component.empty(), 8, 18, 59, 3,
            label("filter_mode_help", "Cycle between collecting all items, collecting only listed items, and excluding listed items."));
        run = addRenderableWidget(StationUi.button(Component.empty(), ignored -> send(BeltMenu.TOGGLE_REFINERY))
            .bounds(leftPos + 8, topPos + 108, 62, 16)
            .tooltip(Tooltip.create(label("run_help", "Start or pause the fitted refinery. Production needs a worn belt, drive, and water and lava in its reservoirs."))).build());
        fluids = addRenderableWidget(StationUi.button(label("fluids", "Fill / drain"), ignored -> send(BeltMenu.TRANSFER_FLUID))
            .bounds(leftPos + 74, topPos + 108, 102, 16)
            .tooltip(Tooltip.create(label("fluids_help", "Pick up a water or lava bucket on your cursor, then click to fill the refinery. An empty bucket drains a reservoir."))).build());
        shownMagnet = -1;
        boolean reopen = filterPanel != null && filterPanel.open();
        filters = InventoryFilters.view("belt_drawer");
        filterButton = addRenderableWidget(new FilterOverlay.Toggle(leftPos + 105, topPos + 18, 16, filters, ignored -> openFilters()));
        filterPanel = new FilterOverlay(leftPos + 4, topPos + 20, filters, this::pageStock, this::addRenderableWidget,
            this::sendRules, menu::hiddenByFilters, () -> menu.coverSupplies(false));
        menu.coverSupplies(false);
        boolean charging = charger != null && charger.open();
        charger = new BeltChargerPanel(menu, leftPos, topPos, this::addRenderableWidget, this::send);
        charger.setOpen(charging);
        sentRules = dev.zythis.coppermine.ItemFilters.Rules.NONE; // what a fresh menu starts with
        sendRules();
        if (reopen) openFilters();
        addScrollbar(new PageScrollbar(leftPos + 171, topPos + 37, 54, menu::pages, menu::pageIndex,
            page -> send(BeltMenu.SELECT_PAGE + page), () -> menu.getCarried().isEmpty(),
            () -> menu.showingSupplies() && !filterPanel.open() && !charger.open()));
        sync();
    }

    /** The server lays out filtered supplies, because only one page of the belt is synced here. */
    private void sendRules() {
        var rules = filters.rules();
        if (rules.equals(sentRules)) return;
        if (rules.active()) InventoryFilters.classifier(); // built and shared before an integrated server needs it
        sentRules = rules;
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(new BeltMenu.ViewPayload(menu.containerId, rules));
    }
    private void openFilters() {
        if (!menu.showingSupplies() || filterPanel.open() || charger.open()) return;
        menu.coverSupplies(true);
        filterPanel.show();
    }
    private List<ItemStack> pageStock() {
        var stock = new ArrayList<ItemStack>();
        for (int i = 0; i < BeltMenu.GROUPS; i++) stock.add(menu.getSlot(i).getItem());
        return stock;
    }
    @Override public void removed() {
        menu.coverSupplies(false);
        menu.coverCharger(false);
        super.removed();
    }
    @Override public boolean mouseClicked(double x, double y, int button) {
        // Cursor and overlay changes can arrive between two presses in the same frame.
        sync();
        return super.mouseClicked(x, y, button);
    }
    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (charger.open() && key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) { charger.setOpen(false); return true; }
        if (filterPanel.open() && key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) { filterPanel.close(); return true; }
        return super.keyPressed(key, scan, mods);
    }

    private void send(int action) {
        stationButton(action);
    }

    /** Pack this belt's groups from the first page in the shared Project Table order. */
    void sortBelt() {
        if (!charger.open() && menu.showingSupplies() && menu.getCarried().isEmpty() && menu.pages() > 0)
            send(BeltMenu.SORT_BY_ID + ProjectTableScreen.sortMode());
    }

    static boolean isSupplies(Slot slot) { return slot != null && slot.index < BeltMenu.GROUPS; }

    private Button button(Component caption, int x, int y, int width, int id, Component help) {
        return addRenderableWidget(StationUi.button(caption, ignored -> send(id))
            .bounds(leftPos + x, topPos + y, width, 16).tooltip(Tooltip.create(help)).build());
    }

    private void sync() {
        capabilities.sync();
        boolean editing = !menu.showingSupplies();
        boolean emptyCursor = menu.getCarried().isEmpty();
        if (editing) filterPanel.close();
        charger.sync(filterPanel.open());
        boolean covered = filterPanel.open() || charger.open();
        previous.visible = next.visible = sort.visible = !editing && !covered;
        filterButton.visible = !editing && !covered;
        filterButton.active = emptyCursor && menu.pages() > 0;
        sort.active = emptyCursor && menu.pages() > 0;
        sort.setTooltip(Tooltip.create(Component.empty().append(ProjectTableScreen.sortModeTooltip())
            .append("\n").append(label("sort_help", "Shift-click to change the order. Middle-click over the supplies also sorts."))));
        previous.active = emptyCursor && menu.pageIndex() > 0;
        next.active = emptyCursor && menu.pageIndex() + 1 < menu.pages();
        pickup.visible=(menu.showingSupplies()||menu.radius()>0)&&!covered;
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
                    : label("magnet_is_off", "Magnet off.")).append(" ")
                    .append(menu.pickup() ? label("magnet_stop", "Click to turn it off.") : label("magnet_start", "Click to turn it on.")).append("\n")
                    .append(label("magnet_help", "Toggle nearby pickup within %s blocks. Your collection filter still applies.", menu.radius()))));
        }
        mode.visible = editing && menu.radius()>0 && !covered;
        mode.setMessage(switch (menu.filterMode()) {
            case 1 -> label("allow", "Allow list");
            case 2 -> label("block", "Block list");
            default -> label("all", "All items");
        });
        run.visible = fluids.visible = menu.hasRefinery() && !covered;
        run.active = run.visible && emptyCursor;
        var carried = menu.getCarried();
        fluids.active = fluids.visible && (carried.is(Items.BUCKET) || carried.is(Items.WATER_BUCKET) || carried.is(Items.LAVA_BUCKET));
        run.setMessage(menu.running() ? label("pause", "Pause") : label("start", "Start"));
        StationUi.select(run, menu.running());
    }

    /** Keep JEI bookmarks clear of the shared capability rail. */
    public List<Rect2i> capabilityAreas() {
        return withTransferArea(capabilities == null ? List.of() : capabilities.areas());
    }

    @Override protected void containerTick() { super.containerTick(); sync(); }

    private Button controlAt(double x, double y) {
        for (var child : children()) if (child instanceof Button button && button.visible
                && x >= button.getX() && x < button.getX() + button.getWidth()
                && y >= button.getY() && y < button.getY() + button.getHeight()) return button;
        return null;
    }

    private boolean overRail(double x, double y) {
        return capabilities != null && capabilities.area().contains((int)x,(int)y);
    }

    @Override protected boolean overStationControls(double x, double y) {
        // Disabled choices, returned buckets and the personal section share one complete gesture.
        return super.overStationControls(x, y) || controlAt(x, y) != null || overRail(x, y)
                || charger != null && charger.contains(x, y);
    }

    @Override protected boolean hasClickedOutside(double x, double y, int left, int top, int button) {
        return !overRail(x, y) && super.hasClickedOutside(x, y, left, top, button);
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        boolean over = x >= leftPos + 6 && x < leftPos + 170 && y >= topPos + 18 && y < topPos + 93;
        if (!over || filterPanel.open() || charger.open() || !menu.showingSupplies() || menu.pages() < 2 || !menu.getCarried().isEmpty()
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
        quietTooltips();
        return true;
    }

    @Override protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        var result = new ArrayList<>(super.getTooltipFromContainerItem(stack));
        if (hoveredSlot != null && hoveredSlot.index < BeltMenu.GROUPS) {
            if (menu.editingFilters()) result.add(label("sample_help", "Filter sample · right-click to clear").copy().withStyle(ChatFormatting.GOLD));
            else result.add(label("stored", "%s stored", String.format(java.util.Locale.ROOT, "%,d", menu.count(hoveredSlot.index))).copy()
                .withStyle(ChatFormatting.AQUA));
        } else if (hoveredSlot != null && menu.beltPlayerSlot(hoveredSlot.index)) {
            if (hasShiftDown()) result.addAll(storeHints());
            else result.add(Component.translatableWithFallback("gui.coppermine.project_table.hint.more", "Hold Shift for shortcuts")
                .withStyle(ChatFormatting.DARK_GRAY));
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
        if (!charger.open() && isHovering(menu.hasWorkbench()?6:86, 94, menu.hasWorkbench()?164:82, 10, mouseX, mouseY))
            graphics.renderTooltip(font, footer(), mouseX, mouseY);

    }

    private Component footer() {
        if(menu.hasRefinery())return label("reservoirs","Water %s / Lava %s mB",menu.water(),menu.lava());
        if(menu.editingFilters())return label("filter_hint", "Sample: set · Right-click: clear");
        if(menu.pages()==0)return label("drawer_hint", "Fit a Barrel Drawer.");
        return label("storage_hint", "Left: stack · Right: half");
    }

    @Override protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        stationFrame(graphics, StationArt.DRAWER);
        capabilities.render(graphics, font);
        renderTransferDock(graphics);
        if (!charger.open()) {
            StationUi.panel(graphics, leftPos + 5, topPos + 17, 174, 18);
            graphics.fill(leftPos + 5, topPos + 35, leftPos + 179, topPos + 93, 0xffc6bea6);
        }
        graphics.fill(leftPos + 5, topPos + 197, leftPos + 179, topPos + 198, 0xffb5ac95);
        for (var slot : menu.slots) {
            if (!slot.isActive() || isStationInventorySlot(slot) || slot.index == menu.transferDock().slotIndex()) continue;
            int x = leftPos + slot.x, y = topPos + slot.y;
            if (slot.index < BeltMenu.GROUPS && menu.editingFilters()) StationUi.ghostSlot(graphics, x, y);
            else StationUi.slot(graphics, x, y, slot.index >= BeltMenu.GROUPS || menu.pages() > 0);
        }
        if (charger.open()) {
            charger.render(graphics, font);
            return;
        }
        if(!menu.showingSupplies()&&menu.radius()==0){
            StationUi.line(graphics,font,label("no_magnet","No magnet"),leftPos+12,topPos+44,152,StationUi.INK);
            StationUi.status(graphics,font,label("magnet_hint","Fit a Belt Magnet in Equipment to collect nearby drops."),
                leftPos+12,topPos+59,152,3,StationUi.MUTED);
        }
        if (menu.showingSupplies()) filterPanel.render(graphics, font);
    }

    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        if (charger.open()) {
            StationUi.line(graphics, font, label("charger.heading", "Belt charger"), 8, 6, 106, StationUi.INK);
            return;
        }
        StationUi.line(graphics, font, menu.hasWorkbench()?label("controls","Belt controls"):menu.editingFilters()?label("collection_filters", "Collection filters"):title,
            8, 6, menu.hasCharger() ? 106 : 160, StationUi.INK);
        if(menu.hasWorkbench())StationUi.line(graphics,font,footer(),8,94,160,StationUi.MUTED);
        else {
            graphics.drawString(font,"→",49,107,StationUi.INK,false);
            StationUi.line(graphics,font,Component.translatable("container.crafting"),86,95,82,StationUi.INK);
            StationUi.status(graphics,font,footer(),86,106,82,2,StationUi.MUTED);
        }
        if(!menu.showingSupplies()&&menu.radius()==0)
            StationUi.line(graphics,font,label("power_fluids","Power and fluids"),10,22,156,StationUi.PANEL_TEXT);
        if (menu.showingSupplies() && !filterPanel.open()) StationUi.pageLabel(graphics, font, menu.pageIndex(), menu.pages(), 37, 22, 25, StationUi.PANEL_TEXT);
    }
}
