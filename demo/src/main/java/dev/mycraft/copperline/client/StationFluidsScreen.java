package dev.mycraft.copperline.client;

import dev.mycraft.copperline.RefineryFluidPool;
import dev.mycraft.copperline.StationFluidsMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.fluids.FluidStack;

/** Fluids view for a Project Table's copper tanks (#172): stored fluids, shared volume and container exchange. */
public final class StationFluidsScreen extends StationInventoryScreen<StationFluidsMenu> {
    private static final int LIST_X = 8, LIST_Y = 36, ROW_H = 16;
    private StationNavigation rail;
    @Override protected StationNavigation navigation() { return rail; }
    private Button exchange, install, eject, prevPage, nextPage;

    public StationFluidsScreen(StationFluidsMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 236;
        imageHeight = 230;
        inventoryLabelX = 38;
        inventoryLabelY = 136;
    }

    private void send(int action) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    @Override
    protected void init() {
        super.init();
        positionStationInventory();
        initStationInventory();
        rail = StationNavigation.forStation(leftPos - StationNavigation.WIDTH - StationNavigation.GAP, topPos,
            this::addRenderableWidget, () -> menu.getCarried().isEmpty(), menu.navigation(), this::send);
        exchange = addRenderableWidget(StationUi.button(Component.literal("Fill/Empty"), b -> send(StationFluidsMenu.EXCHANGE))
            .bounds(leftPos + 70, topPos + 3, 60, 14).build());
        install = addRenderableWidget(StationUi.button(Component.literal("Install"),
            b -> send(Screen.hasShiftDown() ? StationFluidsMenu.INSTALL_BULK : StationFluidsMenu.INSTALL_ONE))
            .bounds(leftPos + 132, topPos + 3, 48, 14).build());
        eject = addRenderableWidget(StationUi.button(Component.literal("Eject"), b -> send(StationFluidsMenu.EJECT_TANK))
            .bounds(leftPos + 182, topPos + 3, 48, 14).build());
        prevPage = addRenderableWidget(StationUi.button(Component.literal("<"), b -> send(StationFluidsMenu.PREVIOUS_PAGE))
            .bounds(leftPos + 194, topPos + 20, 16, 14).build());
        nextPage = addRenderableWidget(StationUi.button(Component.literal(">"), b -> send(StationFluidsMenu.NEXT_PAGE))
            .bounds(leftPos + 212, topPos + 20, 16, 14).build());
        sync();
    }

    private List<FluidStack> rows() {
        var out = new ArrayList<FluidStack>();
        if (minecraft == null || minecraft.level == null) return out;
        var list = menu.snapshot.getList("Rows", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) out.add(FluidStack.parseOptional(minecraft.level.registryAccess(), list.getCompound(i)));
        return out;
    }

    private void sync() {
        rail.sync();
        boolean holding = !menu.getCarried().isEmpty();
        exchange.active = holding && menu.snapshot.getBoolean("CanExchange");
        install.active = holding && menu.snapshot.getBoolean("CanInstall");
        eject.active = !holding && menu.snapshot.getInt("FluidTanks") > 0 && !menu.snapshot.contains("TankEjectBlock", Tag.TAG_STRING);
        prevPage.visible = nextPage.visible = menu.pages() > 1;
        prevPage.active = !holding && menu.page() > 0;
        nextPage.active = !holding && menu.page() + 1 < menu.pages();
    }

    @Override protected void containerTick() { super.containerTick(); sync(); }
    @Override public List<Rect2i> capabilityAreas() {
        return withStationInventoryArea(rail == null ? List.of() : rail.areas());
    }

    /** Fill/Empty and Install act on the carried stack; keep its whole click, release included, on the button. */
    @Override protected boolean overStationControls(double x, double y) {
        for (var button : List.of(exchange, install, eject))
            if (button != null && button.visible && button.isMouseOver(x, y)) return true;
        return super.overStationControls(x, y);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button == 0 && menu.getCarried().isEmpty()) {
            int row = rowAt(x, y);
            if (row >= 0 && row < rows().size()) {
                send(StationFluidsMenu.SELECT_ROW_BASE + row);
                return true;
            }
        }
        return super.mouseClicked(x, y, button);
    }

    private int rowAt(double x, double y) {
        if (x < leftPos + LIST_X || x >= leftPos + LIST_X + 220 || y < topPos + LIST_Y) return -1;
        int row = (int) ((y - topPos - LIST_Y) / ROW_H);
        return row < StationFluidsMenu.ROWS ? row : -1;
    }

    private static ItemStack icon(FluidStack fluid) {
        var bucket = fluid.getFluid().getBucket();
        return bucket == Items.AIR ? new ItemStack(Items.BUCKET) : new ItemStack(bucket);
    }

    @Override
    protected void renderBg(GuiGraphics g, float dt, int mx, int my) {
        sync();
        stationFrame(g, StationArt.PORTS);
        rail.render(g, font);
        StationUi.panel(g, leftPos + 5, topPos + 19, 226, 100);
        var data = menu.snapshot;
        int used = data.getInt("PoolUsed"), capacity = data.getInt("PoolCapacity");
        StationUi.progress(g, leftPos + 10, topPos + 31, 180, 3, capacity <= 0 ? 0 : Math.min(1.0, used / (double) capacity), 0xff68b9ef);
        var rows = rows();
        for (int i = 0; i < rows.size(); i++) {
            int y = topPos + LIST_Y + i * ROW_H;
            boolean chosen = menu.page() * StationFluidsMenu.ROWS + i == menu.selected();
            if (chosen) g.fill(leftPos + LIST_X, y, leftPos + LIST_X + 220, y + ROW_H - 1, 0x3368b9ef);
            g.renderItem(icon(rows.get(i)), leftPos + LIST_X + 2, y);
        }
        for (var slot : menu.slots) {
            if (slot.isActive() && !isStationInventorySlot(slot)) StationUi.slot(g, leftPos + slot.x, topPos + slot.y);
        }
        renderStationInventory(g);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        StationUi.line(g, font, Component.literal("Fluids"), 7, 6, 60, StationUi.INK);
        var data = menu.snapshot;
        StationUi.line(g, font, Component.literal(String.format(Locale.ROOT, "Tanks %d/%d · %,d/%,d mB · %d/%d types",
            data.getInt("FluidTanks"), RefineryFluidPool.MAX_TANKS, data.getInt("PoolUsed"), data.getInt("PoolCapacity"),
            data.getInt("TypesUsed"), data.getInt("MaxTypes"))), 10, 22, 182, StationUi.PANEL_TEXT);
        var rows = rows();
        if (rows.isEmpty())
            StationUi.line(g, font, Component.literal("Empty · pour in a bucket or connect a fluid conduit"), 10, LIST_Y + 4, 216, StationUi.MUTED);
        for (int i = 0; i < rows.size(); i++) {
            var fluid = rows.get(i);
            int y = LIST_Y + i * ROW_H + 4;
            String amount = String.format(Locale.ROOT, "%,d mB", fluid.getAmount());
            int w = font.width(amount);
            StationUi.line(g, font, fluid.getHoverName(), LIST_X + 22, y, 190 - w - 26, StationUi.PANEL_TEXT);
            g.drawString(font, amount, LIST_X + 216 - w, y, StationUi.SUCCESS, false);
        }
        String hint = !menu.getCarried().isEmpty() ? data.getString("Hint")
            : data.contains("TankEjectBlock", Tag.TAG_STRING) ? data.getString("TankEjectBlock")
            : "Click a fluid to choose what containers draw";
        boolean warn = !menu.getCarried().isEmpty() && !data.getBoolean("CanInstall") && !data.getBoolean("CanExchange");
        StationUi.line(g, font, Component.literal(hint), 8, 123, 220, warn ? StationUi.WARNING : StationUi.MUTED);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float dt) {
        super.render(g, mx, my, dt);
        renderTooltip(g, mx, my);
        var lines = new ArrayList<Component>();
        if (exchange.isMouseOver(mx, my)) {
            lines.add(Component.literal("Empty the carried container into the pool,"));
            lines.add(Component.literal("or fill an empty one with the selected fluid."));
        } else if (install.isMouseOver(mx, my)) {
            lines.add(Component.literal("Fit the carried empty Copper Fluid Tank: +8,000 mB and +1 fluid type."));
            lines.add(Component.literal("Hold Shift to fit the whole stack."));
        } else if (eject.isMouseOver(mx, my)) {
            lines.add(Component.literal("Return one Copper Fluid Tank to your inventory."));
            if (menu.snapshot.contains("TankEjectBlock", Tag.TAG_STRING))
                lines.add(Component.literal("Cannot eject: " + menu.snapshot.getString("TankEjectBlock")));
        }
        if (!lines.isEmpty()) g.renderComponentTooltip(font, lines, mx, my);
    }
}
