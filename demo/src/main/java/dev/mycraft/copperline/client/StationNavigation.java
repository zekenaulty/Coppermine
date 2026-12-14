package dev.mycraft.copperline.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;

/**
 * A capability rail, separate from inventory and machine controls. Install one entry per fitted capability;
 * availability is read from the synchronized menu, and opening it still travels through a server action.
 * Selected means "you are here", never "this feature is unavailable". No item slots or menu IDs are owned here.
 */
public final class StationNavigation {
    public static final int WIDTH = 66, GAP = 4, ROW = 20;
    public record Entry(Component label, Component help, BooleanSupplier available,
                        BooleanSupplier selected, Runnable open) {}
    private final int x, y;
    private final List<Entry> entries;
    private final List<Button> buttons = new ArrayList<>();
    private final BooleanSupplier mayNavigate;
    private int height = 18;

    public StationNavigation(int x, int y, Consumer<Button> add, BooleanSupplier mayNavigate, List<Entry> entries) {
        this.x = x; this.y = y; this.entries = List.copyOf(entries); this.mayNavigate = mayNavigate;
        for (Entry entry : entries) {
            var button = StationUi.button(entry.label(), b -> entry.open().run()).bounds(x + 2, y + 16, WIDTH - 4, 18)
                    .tooltip(Tooltip.create(entry.help())).build();
            buttons.add(button); add.accept(button);
        }
        sync();
    }

    public static Entry entry(String key, String label, String help, BooleanSupplier available,
                              BooleanSupplier selected, Runnable open) {
        return new Entry(StationUi.text(key, label), StationUi.text(key + ".help", help), available, selected, open);
    }

    /**
     * The player-side exits every station rail shares: the worn Work Belt (unless this station is that belt's own
     * workshop) and the plain player inventory for armor, curios and the 2×2 grid.
     */
    public static List<Entry> withPlayer(List<Entry> station, BooleanSupplier insideBelt) {
        var all = new ArrayList<>(station);
        all.add(entry("worn_belt", "Work Belt", "Open the Work Belt you are wearing.",
                () -> !insideBelt.getAsBoolean() && BeltInventoryKey.wearingBelt(), () -> false, BeltInventoryKey::openWornBelt));
        all.add(entry("player_inventory", "Inventory", "Open your own inventory for armor, curios and the 2×2 crafting grid.",
                () -> true, () -> false, BeltInventoryKey::openPlayerInventory));
        return all;
    }

    public void sync() {
        int row = 0;
        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i); Button button = buttons.get(i);
            button.visible = entry.available().getAsBoolean();
            boolean selected = entry.selected().getAsBoolean();
            button.active = button.visible && !selected && mayNavigate.getAsBoolean();
            StationUi.select(button, selected);
            if (button.visible) button.setY(y + 16 + ROW * row++);
        }
        height = 18 + ROW * row;
    }

    public Rect2i area() { return new Rect2i(x, y, WIDTH, height); }

    public void render(GuiGraphics g, Font font) {
        StationUi.frame(g, x, y, WIDTH, height);
        StationUi.line(g, font, StationUi.text("capabilities", "Station"), x + 6, y + 5, WIDTH - 12, StationUi.INK);
    }

    public void renderTooltip(GuiGraphics g, Font font, int mouseX, int mouseY) {
        if (mouseX >= x && mouseX < x + WIDTH && mouseY >= y && mouseY < y + 14)
            g.renderTooltip(font, StationUi.text("capabilities.help",
                    "Installed capabilities. Crouch-use a crafted module on this station to add one; its items and storage stay together."), mouseX, mouseY);
    }
}
