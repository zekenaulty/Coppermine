package dev.zythis.coppermine.client;

import dev.zythis.coppermine.StationPlayerInventory;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

/** One personal inventory header and worn-equipment card, shared by every workshop stage. */
final class StationPlayerInventoryUi {
    static final int WIDTH = 66, MIN_WIDTH = 60, HEIGHT = 124;
    private final AbstractContainerMenu menu;
    private final StationPlayerInventory inventory;
    private final int left, top, headerX, headerY, cardX, cardY, cardWidth;
    private final IntConsumer send;
    private final Runnable sortPlayer;
    private final Button ordinary, belt, previous, next, sort, insert, move;
    private final List<Button> controls;
    private final Tooltip moveHelp = Tooltip.create(label("move_help",
        "Move inventory to your worn Work Belt. Store what fits from the 27 main slots across all pages. Hotbar, gear and leftovers stay put."));
    private final Tooltip noBelt = Tooltip.create(label("move_no_belt", "Equip a Work Belt in Curios to move your inventory."));
    private final Tooltip noStorage = Tooltip.create(label("move_no_storage", "Fit a Barrel Drawer to your worn Work Belt first."));
    private final Tooltip carrying = Tooltip.create(label("move_carrying", "Put down the carried stack before moving your inventory."));
    private final PageScrollbar scrollbar;
    private double wheelRest;
    private long lastWheel;
    private int shownSort = -1;
    private boolean shownBelt, shownBeltTab;
    private Boolean hostTarget;

    StationPlayerInventoryUi(AbstractContainerMenu menu, StationPlayerInventory inventory,
            int left, int top, int cardWidth, Consumer<Button> add, IntConsumer send, Runnable sortPlayer) {
        this.menu = menu; this.inventory = inventory; this.left = left; this.top = top;
        this.cardWidth = cardWidth; this.send = send; this.sortPlayer = sortPlayer;
        var layout = inventory.layout();
        headerX = left + layout.playerX() - 1;
        headerY = top + layout.inventoryY() - 13;
        cardX = left + layout.mainWidth() + 4;
        cardY = top + layout.equipmentY();
        ordinary = button("inventory", "Inventory", 0, 56, StationPlayerInventory.INVENTORY,
            "inventory_help", "Your carried inventory. Switch tabs without leaving this station.");
        belt = button("belt", "Belt", 57, 30, StationPlayerInventory.BELT,
            "belt_help", "Your worn Work Belt storage. Left-click takes a stack and right-click takes half. Shift-click sends a stack to this station, not to your inventory.");
        previous = button("previous", "‹", 88, 12, StationPlayerInventory.BELT_PREVIOUS,
            "previous_help", "Previous belt page. You can also scroll over the belt slots.");
        next = button("next", "›", 121, 12, StationPlayerInventory.BELT_NEXT,
            "next_help", "Next belt page. You can also scroll over the belt slots.");
        // The page controls only use this space while the source inventory is hidden.
        move = StationUi.button(label("move", "To Belt"), ignored -> send.accept(inventory.moveInventoryAction()))
            .bounds(headerX + 88, headerY, 45, 12).build();
        sort = StationUi.button(label("sort", "Sort"), ignored -> {
            if (inventory.showingBelt()) {
                if (net.minecraft.client.gui.screens.Screen.hasShiftDown()) ProjectTableScreen.cycleSortMode();
                sortBelt();
            } else sortPlayer.run();
        }).bounds(headerX + 134, headerY, 28, 12).build();
        insert = StationUi.button(label("insert", "+ Belt"), ignored -> send.accept(StationPlayerInventory.INSERT_BELT))
            .bounds(cardX + 25, cardY + 100, cardWidth - 27, 17).build();
        controls = List.of(ordinary, belt, previous, next, move, sort, insert);
        controls.forEach(add);
        // Beside the belt tab's grid, clear of its last column (#242).
        scrollbar = new PageScrollbar(left + layout.playerX() + 163, top + layout.inventoryY() - 1, 54,
            inventory::beltPages, inventory::beltPage, page -> send.accept(StationPlayerInventory.BELT_PAGE - page),
            () -> menu.getCarried().isEmpty(), inventory::showingBelt);
        // Force the initial tooltip update, including the no-belt case.
        shownBelt = !inventory.hasBelt();
        sync();
    }

    static Component label(String key, String fallback, Object... args) {
        return Component.translatableWithFallback("gui.coppermine.personal." + key, fallback, args);
    }

    private Button button(String key, String text, int offset, int width, int action, String helpKey, String help) {
        return StationUi.button(label(key, text), ignored -> send.accept(action))
            .bounds(headerX + offset, headerY, width, 12)
            .tooltip(Tooltip.create(label(helpKey, help))).build();
    }

    void sync() {
        boolean showing = inventory.showingBelt(), emptyCursor = menu.getCarried().isEmpty();
        boolean host = inventory.insertIntoHost();
        insert.visible = host || inventory.hasBelt();
        insert.active = insert.visible && !emptyCursor;
        if (hostTarget == null || hostTarget != host) {
            hostTarget = host;
            insert.setTooltip(Tooltip.create(host
                ? label("insert_host", "Insert the carried stack into the open belt across all pages.")
                : label("insert_worn", "Insert the carried stack into your worn belt across all pages.")));
        }
        ordinary.active = showing;
        belt.visible = inventory.beltTabAvailable();
        belt.active = !showing && inventory.beltTabAvailable();
        StationUi.select(ordinary, !showing); StationUi.select(belt, showing);
        previous.visible = next.visible = showing && inventory.beltPages() > 1;
        previous.active = emptyCursor && inventory.beltPage() > 0;
        next.active = emptyCursor && inventory.beltPage() + 1 < inventory.beltPages();
        move.visible = !showing;
        move.active = move.visible && inventory.hasBelt() && inventory.beltPages() > 0 && emptyCursor;
        move.setTooltip(!inventory.hasBelt() ? noBelt : inventory.beltPages() == 0 ? noStorage : !emptyCursor ? carrying : moveHelp);
        sort.active = emptyCursor && (showing ? inventory.beltPages() > 0 : invtweaks.config.InvTweaksConfig.isSortEnabled(true));
        if (shownBelt != inventory.hasBelt()) {
            shownBelt = inventory.hasBelt();
            var help = !shownBelt ? label("no_belt_help", "Wear a Work Belt to open its storage here.")
                : label("belt_help", "Your worn Work Belt storage. Left-click takes a stack and right-click takes half. Shift-click sends a stack to this station, not to your inventory.");
            belt.setTooltip(Tooltip.create(help));
        }
        if (shownSort != ProjectTableScreen.sortMode() || shownBeltTab != showing) {
            shownSort = ProjectTableScreen.sortMode();
            shownBeltTab = showing;
            sort.setTooltip(Tooltip.create(showing
                ? Component.empty().append(ProjectTableScreen.sortModeTooltip()).append("\n")
                    .append(label("sort_help", "Shift-click to change the order. Middle-click over the belt slots also sorts."))
                : label("sort_inventory_help", "Sort your carried inventory. Worn equipment stays in place.")));
        }
    }

    void sortBelt() {
        if (inventory.showingBelt() && inventory.beltPages() > 0 && menu.getCarried().isEmpty())
            send.accept(StationPlayerInventory.BELT_SORT_ID + ProjectTableScreen.sortMode());
    }

    Rect2i area() { return new Rect2i(cardX, cardY, cardWidth, HEIGHT); }
    PageScrollbar scrollbar() { return scrollbar; }
    boolean containsCard(double x, double y) {
        return x >= cardX && x < cardX + cardWidth && y >= cardY && y < cardY + HEIGHT;
    }
    boolean containsHeader(double x, double y) {
        return x >= headerX && x < headerX + 162 && y >= headerY && y < headerY + 12;
    }
    boolean owns(Slot slot) {
        return inventory.isBeltSlot(slot) || inventory.equipmentSlots().stream().anyMatch(entry -> entry.slot() == slot);
    }
    boolean overSlot(double x, double y) {
        for (var entry : inventory.equipmentSlots()) {
            var slot = entry.slot();
            if (slot.isActive() && x >= left + slot.x - 1 && x < left + slot.x + 17
                    && y >= top + slot.y - 1 && y < top + slot.y + 17) return true;
        }
        return false;
    }
    Button controlAt(double x, double y) {
        for (var button : controls) if (button.visible
                && x >= button.getX() && x < button.getX() + button.getWidth()
                && y >= button.getY() && y < button.getY() + button.getHeight()) return button;
        return null;
    }

    boolean scroll(double x, double y, double dx, double dy) {
        boolean over = x >= headerX && x < headerX + 162 && y >= headerY && y < top + inventory.layout().inventoryY() + 54;
        if (!over || !inventory.showingBelt() || inventory.beltPages() < 2 || !menu.getCarried().isEmpty()
                || net.minecraft.client.gui.screens.Screen.hasShiftDown() || net.minecraft.client.gui.screens.Screen.hasControlDown()
                || net.minecraft.client.gui.screens.Screen.hasAltDown() || dy == 0 || Math.abs(dx) > Math.abs(dy)) {
            wheelRest = 0; return false;
        }
        long now = Util.getMillis();
        if (now - lastWheel > 350 || Math.signum(wheelRest) != Math.signum(dy)) wheelRest = 0;
        lastWheel = now; wheelRest += Math.clamp(dy, -1.0, 1.0);
        if (Math.abs(wheelRest) >= .9999) {
            boolean backwards = wheelRest > 0;
            wheelRest -= Math.signum(wheelRest);
            if (backwards ? previous.active : next.active)
                send.accept(backwards ? StationPlayerInventory.BELT_PREVIOUS : StationPlayerInventory.BELT_NEXT);
        }
        return true;
    }

    void render(GuiGraphics g, Font font) {
        StationUi.frame(g, cardX, cardY, cardWidth, HEIGHT, StationArt.TOOLING);
        StationUi.line(g, font, label("equipment", "Worn gear"), cardX + 5, cardY + 5, cardWidth - 10, StationUi.INK);
        columnLabel(g, font, label("armor", "Armor"), cardX + 15, cardY + 18);
        boolean curios = inventory.equipmentSlots().stream().anyMatch(entry -> entry.slot().isActive()
            && entry.slot().x > inventory.layout().mainWidth() + 30);
        if (curios) columnLabel(g, font, label("curios", "Curios"), cardX + 47, cardY + 18);
        if (!insert.visible) StationUi.line(g, font, label("offhand_short", "Hand"), cardX + 27, cardY + 104, cardWidth - 30, StationUi.MUTED);
        for (var entry : inventory.equipmentSlots()) if (entry.slot().isActive())
            StationUi.slot(g, left + entry.slot().x, top + entry.slot().y, !inventory.locked(entry.slot()));
        if (inventory.hostSuppliesVisible())
            columnLabel(g, font, label("belt_above", "Belt ↑"), headerX + 72, headerY + 2);
        if (inventory.showingBelt()) {
            for (var slot : menu.slots) if (inventory.isBeltSlot(slot) && slot.isActive()) StationUi.slot(g, left + slot.x, top + slot.y);
            if (inventory.beltPages() > 1) StationUi.pageLabel(g, font, inventory.beltPage(), inventory.beltPages(),
                headerX + 110, headerY + 2, 19, StationUi.INK);
            if (inventory.beltPages() == 0) {
                StationUi.panel(g, headerX, top + inventory.layout().inventoryY() - 1, 162, 54);
                StationUi.status(g, font, label("empty_belt", "Fit a Barrel Drawer in Equipment to add belt storage."),
                    headerX + 9, top + inventory.layout().inventoryY() + 14, 144, 3, StationUi.PANEL_TEXT);
            }
        }
    }

    /** Small column headings fit independently; long translations never run into the neighboring column. */
    private static void columnLabel(GuiGraphics g, Font font, Component text, int center, int y) {
        float scale = Math.min(1f, 26f / Math.max(1, font.width(text)));
        g.pose().pushPose(); g.pose().translate(center, y, 0); g.pose().scale(scale, scale, 1);
        g.drawString(font, text, -font.width(text) / 2, 0, StationUi.MUTED, false); g.pose().popPose();
    }

    void renderTooltip(GuiGraphics g, Font font, Slot hovered, int x, int y) {
        if (inventory.hostSuppliesVisible() && x >= headerX + 57 && x < move.getX()
                && y >= headerY && y < headerY + 12) {
            g.renderTooltip(font, label("belt_above_help", "Your belt supplies are already shown above. Your carried inventory stays here."), x, y);
            return;
        }
        if (hovered != null && !hovered.hasItem()) {
            for (var entry : inventory.equipmentSlots()) if (entry.slot() == hovered && hovered.isActive()) {
                g.renderTooltip(font, entry.label(), x, y); return;
            }
        }
        if (containsCard(x, y) && y < cardY + 27)
            g.renderTooltip(font, label("equipment_help", "Change worn armor, offhand items and Curios accessories without leaving this station."), x, y);
    }
}
