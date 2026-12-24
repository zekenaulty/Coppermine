package dev.zythis.coppermine.client;

import dev.zythis.coppermine.WorkshopRequestMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Request view (#165): choose a target and a quantity, read the server's plan of what the order would take, then
 * queue it. The tree is the server's explanation; this screen only draws it.
 */
public final class WorkshopRequestScreen extends StationInventoryScreen<WorkshopRequestMenu> {
    private static final int LIST_X = 6, LIST_Y = 48, ROW_H = 16, ROWS = 5, LIST_W = 224;
    private static final int TARGET_X = 9, TARGET_Y = 23;
    private static final String[] STATUS = {"In stock", "Make", "Missing", "Blocked"};
    private StationNavigation rail;
    @Override protected StationNavigation navigation() { return rail; }
    private Button request, one, stack, clear;
    private EditBox amount;
    private int scroll;
    private boolean typing;

    public WorkshopRequestScreen(WorkshopRequestMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 236;
        imageHeight = 240;
        inventoryLabelY = 10000;
    }

    private void send(int action) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    private void pick(ItemStack target, int quantity) {
        PacketDistributor.sendToServer(new WorkshopRequestMenu.Pick(menu.containerId,
            target == null ? ItemStack.EMPTY : target.copyWithCount(1), quantity));
    }

    @Override
    protected void init() {
        super.init();
        positionStationInventory();
        initStationInventory();
        rail = StationNavigation.forStation(leftPos - StationNavigation.WIDTH - StationNavigation.GAP, topPos,
            this::addRenderableWidget, () -> menu.getCarried().isEmpty(), menu.navigation(), this::send);
        request = addRenderableWidget(StationUi.button(Component.literal("Request"), b -> send(WorkshopRequestMenu.SUBMIT))
            .bounds(leftPos + 170, topPos + 3, 60, 14).build());
        request.setTooltip(Tooltip.create(Component.literal("Add this as an ordinary Production order. The station checks it again first.")));
        String kept = amount == null ? Integer.toString(Math.max(1, menu.snapshot.getInt("Quantity"))) : amount.getValue();
        amount = addRenderableWidget(new EditBox(font, leftPos + 31, topPos + 32, 34, 12, Component.literal("Quantity")));
        amount.setMaxLength(3);
        amount.setFilter(value -> value.chars().allMatch(c -> c >= '0' && c <= '9'));
        amount.setValue(kept.isEmpty() ? "1" : kept);
        amount.setResponder(value -> {
            if (!typing && !value.isEmpty()) pick(ItemStack.EMPTY, Integer.parseInt(value));
        });
        amount.setTooltip(Tooltip.create(Component.literal("How many to request, 1 to " + WorkshopRequestMenu.maxQuantity())));
        one = addRenderableWidget(StationUi.button(Component.literal("1"), b -> setAmount(1))
            .bounds(leftPos + 68, topPos + 31, 18, 14).build());
        one.setTooltip(Tooltip.create(Component.literal("Request one")));
        stack = addRenderableWidget(StationUi.button(Component.literal("Stack"), b -> setAmount(target().getMaxStackSize()))
            .bounds(leftPos + 88, topPos + 31, 38, 14).build());
        stack.setTooltip(Tooltip.create(Component.literal("Request a full stack")));
        clear = addRenderableWidget(StationUi.button(Component.literal("×"), b -> send(WorkshopRequestMenu.CLEAR))
            .bounds(leftPos + 128, topPos + 31, 14, 14).build());
        clear.setTooltip(Tooltip.create(Component.literal("Clear the target")));
        sync();
    }

    private void setAmount(int value) {
        typing = true;
        amount.setValue(Integer.toString(Math.clamp(value, 1, WorkshopRequestMenu.maxQuantity())));
        typing = false;
        pick(ItemStack.EMPTY, Integer.parseInt(amount.getValue()));
    }

    private ItemStack target() {
        if (minecraft == null || minecraft.level == null) return ItemStack.EMPTY;
        var data = menu.snapshot;
        if (!data.contains("Quantity")) return menu.initialTarget;
        return data.contains("Target", Tag.TAG_COMPOUND)
            ? ItemStack.parseOptional(minecraft.level.registryAccess(), data.getCompound("Target")) : ItemStack.EMPTY;
    }

    private record Line(ItemStack item, long need, long have, int status, String note, int depth) {}

    private List<Line> rows() {
        var out = new ArrayList<Line>();
        if (minecraft == null || minecraft.level == null) return out;
        var list = menu.snapshot.getList("Rows", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag row = list.getCompound(i);
            out.add(new Line(ItemStack.parseOptional(minecraft.level.registryAccess(), row.getCompound("Item")),
                row.getLong("Need"), row.getLong("Have"), row.getInt("Status"), row.getString("Note"), row.getInt("Depth")));
        }
        return out;
    }

    private void sync() {
        rail.sync();
        boolean empty = menu.getCarried().isEmpty();
        boolean chosen = !target().isEmpty();
        request.active = empty && chosen && menu.snapshot.getBoolean("Actionable");
        stack.active = chosen && target().getMaxStackSize() > 1;
        clear.active = chosen;
        scroll = Math.clamp(scroll, 0, Math.max(0, rows().size() - ROWS));
    }

    @Override protected void containerTick() { super.containerTick(); sync(); }

    @Override public List<Rect2i> capabilityAreas() {
        return withStationInventoryArea(rail == null ? List.of() : rail.areas());
    }

    /** Where a JEI drag or a sample on the cursor chooses the target. */
    public Rect2i targetArea() { return new Rect2i(leftPos + TARGET_X - 1, topPos + TARGET_Y - 1, 18, 18); }

    public void acceptTarget(ItemStack sample) {
        if (sample.isEmpty()) return;
        scroll = 0;
        pick(sample, amount.getValue().isEmpty() ? 1 : Integer.parseInt(amount.getValue()));
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (targetArea().contains((int) x, (int) y)) {
            if (!menu.getCarried().isEmpty()) { scroll = 0; send(WorkshopRequestMenu.TARGET_FROM_CARRIED); }
            else if (button == 1) send(WorkshopRequestMenu.CLEAR);
            return true;
        }
        if (amount.isFocused() && !amount.isMouseOver(x, y)) { amount.setFocused(false); setFocused(null); }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (overList(x, y) && dy != 0) {
            scroll = Math.clamp(scroll - (int) Math.signum(dy), 0, Math.max(0, rows().size() - ROWS));
            return true;
        }
        return super.mouseScrolled(x, y, dx, dy);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (amount.isFocused()) {
            if (key == GLFW.GLFW_KEY_ESCAPE) { amount.setFocused(false); setFocused(null); return true; }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                if (request.active) send(WorkshopRequestMenu.SUBMIT);
                return true;
            }
            if (amount.keyPressed(key, scan, mods) || amount.canConsumeInput()) return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    private boolean overList(double x, double y) {
        return x >= leftPos + LIST_X && x < leftPos + LIST_X + LIST_W && y >= topPos + LIST_Y && y < topPos + LIST_Y + ROWS * ROW_H;
    }

    private int rowAt(double x, double y) {
        if (!overList(x, y)) return -1;
        return scroll + (int) ((y - topPos - LIST_Y) / ROW_H);
    }

    private static int color(int status) {
        return switch (status) {
            case 0 -> StationUi.SUCCESS;
            case 2 -> StationUi.WARNING;
            case 3 -> 0xffe0806c;
            default -> StationUi.PANEL_TEXT;
        };
    }

    private static String amount(long value) {
        return value < 10000 ? Long.toString(value) : String.format(Locale.ROOT, "%.1fk", value / 1000.0);
    }

    private static String count(Line row) {
        if (row.depth == 0 && row.status == 1) return "×" + amount(row.need);
        if (row.status == 0) return amount(row.need);
        return amount(Math.min(row.have, row.need)) + "/" + amount(row.need);
    }

    @Override
    protected void renderBg(GuiGraphics g, float dt, int mx, int my) {
        sync();
        stationFrame(g, StationArt.ORDERS);
        rail.render(g, font);
        StationUi.ghostSlot(g, leftPos + TARGET_X, topPos + TARGET_Y);
        var target = target();
        if (!target.isEmpty()) g.renderFakeItem(target, leftPos + TARGET_X, topPos + TARGET_Y);
        StationUi.panel(g, leftPos + 4, topPos + 46, 228, 97);
        var rows = rows();
        for (int i = 0; i < ROWS && scroll + i < rows.size(); i++) {
            var row = rows.get(scroll + i);
            int y = topPos + LIST_Y + i * ROW_H;
            int x = leftPos + LIST_X + 4 + Math.min(row.depth, 8) * 8;
            if (overList(mx, my) && rowAt(mx, my) == scroll + i)
                g.fill(leftPos + LIST_X, y, leftPos + LIST_X + LIST_W, y + ROW_H, 0x22fff0d3);
            g.fill(leftPos + LIST_X, y + 2, leftPos + LIST_X + 2, y + ROW_H - 2, color(row.status));
            if (row.depth > 0) g.fill(x - 5, y + 7, x - 1, y + 8, 0x66fff0d3);
            g.renderFakeItem(row.item, x, y);
        }
        if (rows.size() > ROWS) {
            int track = ROWS * ROW_H, thumb = Math.max(8, track * ROWS / rows.size());
            int at = (track - thumb) * scroll / Math.max(1, rows.size() - ROWS);
            g.fill(leftPos + 228, topPos + LIST_Y, leftPos + 230, topPos + LIST_Y + track, 0x33fff0d3);
            g.fill(leftPos + 228, topPos + LIST_Y + at, leftPos + 230, topPos + LIST_Y + at + thumb, StationUi.COPPER);
        }
        g.fill(leftPos + 8, topPos + 129, leftPos + 228, topPos + 130, 0x55fff0d3);
        for (var slot : menu.slots)
            if (slot.isActive() && !isStationInventorySlot(slot)) StationUi.slot(g, leftPos + slot.x, topPos + slot.y);
        renderStationInventory(g);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        var data = menu.snapshot;
        StationUi.line(g, font, Component.literal("Request"), 7, 6, 44, StationUi.INK);
        String notice = data.getString("Notice");
        if (!notice.isEmpty())
            StationUi.line(g, font, Component.literal(notice), 52, 6, 114, data.getBoolean("NoticeOk") ? 0xff275c51 : StationUi.ERROR);
        var target = target();
        StationUi.line(g, font, target.isEmpty() ? Component.literal("Drag an item here from JEI, or click with one")
            : target.getHoverName(), 31, 21, 196, target.isEmpty() ? StationUi.MUTED : StationUi.INK);
        String orders = data.getInt("Queued") + "/" + data.getInt("Capacity") + " orders";
        g.drawString(font, orders, 230 - font.width(orders), 35, StationUi.MUTED, false);
        var rows = rows();
        for (int i = 0; i < ROWS && scroll + i < rows.size(); i++) {
            var row = rows.get(scroll + i);
            int y = LIST_Y + i * ROW_H + 4;
            int x = LIST_X + 4 + Math.min(row.depth, 8) * 8 + 18;
            String right = count(row);
            int w = font.width(right);
            String text = row.item.getHoverName().getString() + (row.note.isEmpty() ? "" : " · " + row.note);
            StationUi.line(g, font, Component.literal(text), x, y, LIST_X + LIST_W - 8 - w - x - 4, color(row.status));
            g.drawString(font, right, LIST_X + LIST_W - 8 - w, y, color(row.status), false);
        }
        String verdict = data.getString("Verdict");
        // No steps with a verdict is an answer, such as a full order book: give it the whole panel (#534).
        boolean refused = rows.isEmpty() && !target.isEmpty() && !verdict.isEmpty();
        if (refused) {
            g.drawWordWrap(font, Component.literal(verdict), LIST_X + 4, LIST_Y + 4, LIST_W - 12, 0xffe0806c);
            return;
        }
        if (rows.isEmpty() && !target.isEmpty())
            StationUi.line(g, font, Component.literal("Checking…"), LIST_X + 4, LIST_Y + 4, 200, StationUi.PANEL_TEXT);
        int tone = verdict.startsWith("Missing") || verdict.startsWith("No room") ? StationUi.WARNING
            : data.getBoolean("Actionable") ? StationUi.SUCCESS : target.isEmpty() ? StationUi.PANEL_TEXT : 0xffe0806c;
        StationUi.line(g, font, Component.literal(verdict), 9, 133, 218, tone);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float dt) {
        super.render(g, mx, my, dt);
        renderTooltip(g, mx, my);
        var lines = new ArrayList<Component>();
        int index = rowAt(mx, my);
        var rows = rows();
        if (index >= 0 && index < rows.size()) {
            var row = rows.get(index);
            lines.add(row.item.getHoverName());
            lines.add(Component.literal(STATUS[Math.clamp(row.status, 0, 3)]).withColor(color(row.status)));
            lines.add(Component.literal("Need " + row.need + " · on hand " + Math.min(row.have, row.need)));
            if (!row.note.isEmpty()) lines.add(Component.literal(row.note));
        } else if (targetArea().contains(mx, my)) {
            var target = target();
            if (!target.isEmpty()) lines.add(target.getHoverName());
            lines.add(Component.literal("Drag an item here from JEI, or click with one on the cursor."));
            lines.add(Component.literal("The sample stays on your cursor. Right-click clears."));
        } else if (my >= topPos + 131 && my < topPos + 142 && mx >= leftPos + 8 && mx < leftPos + 228) {
            String verdict = menu.snapshot.getString("Verdict");
            if (font.width(verdict) > 218) lines.add(Component.literal(verdict));
        }
        if (!lines.isEmpty()) g.renderComponentTooltip(font, lines, mx, my);
    }
}
