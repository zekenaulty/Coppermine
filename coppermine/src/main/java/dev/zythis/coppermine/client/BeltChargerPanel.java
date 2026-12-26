package dev.zythis.coppermine.client;

import dev.zythis.coppermine.BeltCharger;
import dev.zythis.coppermine.BeltMenu;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;

/** Reuses the space above the player's inventory. No charger icon or balance is an inventory slot. */
final class BeltChargerPanel {
    private final BeltMenu menu;
    private final int left, top;
    private final Button tab, battery, down, up, power, wind;
    private final Button[] targets = new Button[6];
    private final boolean curios = ModList.get().isLoaded("curios");
    private boolean open;
    private final Tooltip wearHelp = Tooltip.create(text("wear", "Equip this belt in an active slot to use its charger."));
    private final Tooltip openHelp = Tooltip.create(text("open", "Manage battery power and charging targets."));
    private final Tooltip backHelp = Tooltip.create(text("back_help", "Return to the belt controls."));
    private final Tooltip insertHelp = Tooltip.create(text("insert_help",
            "Pick up one base Battery, then click Insert. The battery stays in the charger until you eject it."));
    private final Tooltip ejectHelp = Tooltip.create(text("eject_help",
            "Return the battery with its remaining charge to your empty cursor."));

    BeltChargerPanel(BeltMenu menu, int left, int top, Consumer<Button> add, IntConsumer send) {
        this.menu = menu;
        this.left = left;
        this.top = top;
        tab = StationUi.button(text("title", "Charger"), b -> setOpen(!open))
                .bounds(left + 116, top + 4, 60, 12).build();
        add.accept(tab);
        battery = StationUi.button(Component.empty(), b -> send.accept(menu.chargerCapacity() > 0
                ? BeltMenu.CHARGER_EJECT : BeltMenu.CHARGER_INSERT)).bounds(left + 8, top + 35, 54, 16).build();
        add.accept(battery);
        power = toggle(add, send, BeltCharger.ENABLED, 65, 35, "power", "Power",
                "Start or stop charging. All selected groups share a budget of %s FE per tick.", BeltCharger.RATE);
        wind = toggle(add, send, BeltCharger.WIND, 122, 35, "wind", "Wind",
                "Also wind Spring Cells and Rotor Harnesses in selected groups. Each drive unit costs 4 FE.");
        down = step(add, send, 8, false);
        up = step(add, send, 157, true);
        targets[0] = toggle(add, send, BeltCharger.HANDS, 8, 71, "hands", "Hands",
                "Charge the selected hotbar slot and your offhand.");
        targets[1] = toggle(add, send, BeltCharger.HOTBAR, 65, 71, "hotbar", "Hotbar",
                "Charge the other eight hotbar slots. Hands controls the selected slot.");
        targets[2] = toggle(add, send, BeltCharger.INVENTORY, 122, 71, "inventory", "Inventory",
                "Charge items in the 27 main inventory slots.");
        targets[3] = toggle(add, send, BeltCharger.BELT, 8, 89, "belt", "Belt",
                "Charge one item at a time in belt storage. Reserved items stay untouched.");
        targets[4] = toggle(add, send, BeltCharger.ARMOR, 65, 89, "armor", "Armor",
                "Charge equipment in your armor slots.");
        targets[5] = toggle(add, send, BeltCharger.CURIOS, 122, 89, "curios", "Curios",
                "Charge items in active Curios slots. Cosmetic slots are excluded.");
    }

    private static Component text(String key, String fallback, Object... args) {
        return Component.translatableWithFallback("gui.coppermine.belt.charger." + key, fallback, args);
    }

    private Button toggle(Consumer<Button> add, IntConsumer send, int flag, int x, int y,
            String key, String title, String help, Object... args) {
        var button = StationUi.button(text(key, title), b -> send.accept(BeltMenu.CHARGER_TOGGLE + flag))
                .bounds(left + x, top + y, 54, 16).tooltip(Tooltip.create(text(key + "_help", help, args))).build();
        add.accept(button);
        return button;
    }

    private Button step(Consumer<Button> add, IntConsumer send, int x, boolean raise) {
        var button = StationUi.button(Component.literal(raise ? "+" : "−"), b -> send.accept(raise
                ? BeltMenu.CHARGER_RESERVE_UP : BeltMenu.CHARGER_RESERVE_DOWN))
                .bounds(left + x, top + 53, 19, 16)
                .tooltip(Tooltip.create(text("reserve_help", "Keep this much FE in the battery. Adjust by %s FE.",
                        exact(BeltMenu.RESERVE_STEP)))).build();
        add.accept(button);
        return button;
    }

    boolean open() { return open; }
    void setOpen(boolean value) {
        open = value && menu.hasCharger() && menu.chargerWorn();
        menu.coverCharger(open);
    }
    boolean contains(double x, double y) {
        return open && x >= left + 5 && x < left + 179 && y >= top + 17 && y < top + 128;
    }

    void sync(boolean filtering) {
        if (open && (!menu.chargerWorn() || filtering)) setOpen(false);
        tab.visible = menu.hasCharger() && !filtering;
        tab.active = tab.visible && menu.chargerWorn();
        tab.setMessage(open ? text("back", "Back") : text("title", "Charger"));
        tab.setTooltip(!menu.chargerWorn() ? wearHelp : open ? backHelp : openHelp);
        battery.visible = power.visible = wind.visible = down.visible = up.visible = open;
        for (var target : targets) target.visible = open;
        if (!open) return;
        var cursor = menu.getCarried();
        boolean clear = cursor.isEmpty();
        boolean loaded = menu.chargerCapacity() > 0;
        boolean running = (menu.chargerFlags() & BeltCharger.ENABLED) != 0;
        battery.setMessage(loaded ? text("eject", "Eject") : text("insert", "Insert"));
        battery.setTooltip(loaded ? ejectHelp : insertHelp);
        battery.active = loaded ? clear : BeltCharger.validBattery(cursor);
        power.active = clear && (loaded || running);
        power.setMessage(running ? text("on", "On") : text("off", "Off"));
        StationUi.select(power, running);
        wind.active = clear;
        StationUi.select(wind, (menu.chargerFlags() & BeltCharger.WIND) != 0);
        down.active = clear && loaded && menu.chargerReserve() > 0;
        up.active = clear && loaded && menu.chargerReserve() < menu.chargerCapacity();
        for (int i = 0; i < targets.length; i++) {
            int bit = BeltCharger.HANDS << i;
            targets[i].active = clear && (bit != BeltCharger.CURIOS || curios);
            StationUi.select(targets[i], (menu.chargerFlags() & bit) != 0);
        }
    }

    private static String exact(int value) { return String.format(Locale.ROOT, "%,d", value); }
    private Component status() {
        if (menu.chargerCapacity() == 0) return text("missing", "Pick up one Battery and click Insert.");
        if ((menu.chargerFlags() & BeltCharger.ENABLED) == 0) return text("off_help", "Choose targets and turn charging on.");
        if ((menu.chargerFlags() & ~(BeltCharger.ENABLED | BeltCharger.WIND)) == 0)
            return text("choose", "Choose a group to charge.");
        return switch (menu.chargerStatus()) {
            case "reserve" -> text("reserve_reached", "Reserve reached. Charging paused.");
            case "paused" -> text("paused", "Charging paused.");
            case "charging" -> {
                for (int i = 0; i < targets.length; i++)
                    if (menu.chargerTarget() == (BeltCharger.HANDS << i))
                        yield text("receiving", "Charging · %s", targets[i].getMessage());
                yield text("charging", "Charging selected items.");
            }
            case "no_target" -> text("no_target", "No eligible items need power.");
            default -> text("idle", "Waiting for an item to charge.");
        };
    }

    void render(GuiGraphics g, Font font) {
        StationUi.panel(g, left + 5, top + 17, 174, 111);
        int cap = menu.chargerCapacity();
        var supply = cap == 0 ? text("empty", "No Battery")
                : text("supply", "Battery  %s / %s FE", exact(menu.chargerEnergy()), exact(cap));
        StationUi.line(g, font, supply, left + 9, top + 19, 166, StationUi.PANEL_TEXT);
        StationUi.progress(g, left + 9, top + 29, 166, 4, cap == 0 ? 0 : (double) menu.chargerEnergy() / cap, StationUi.SUCCESS);
        if (cap > 0 && menu.chargerReserve() > 0) {
            int mark = left + 9 + Math.round(165f * menu.chargerReserve() / cap);
            g.fill(mark, top + 28, mark + 1, top + 34, StationUi.WARNING);
        }
        var reserve = text("reserve", "Reserve  %s FE", exact(menu.chargerReserve()));
        StationUi.line(g, font, reserve, left + Math.max(30, 92 - font.width(reserve) / 2), top + 57, 124, StationUi.PANEL_TEXT);
        StationUi.status(g, font, status(), left + 9, top + 107, 166, 2, StationUi.WARNING);
    }
}
