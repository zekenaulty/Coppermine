package dev.zythis.coppermine.client;

import dev.zythis.coppermine.ItemFilters;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

/**
 * The filter panel over a drawer's rows (#243). Each category cycles Any → Only → Hide; Only shows just the chosen
 * categories, Hide removes one, and Hide wins. A mod row hides whole mods. Reset clears everything; Done closes the
 * panel and keeps the choices. Opening it changes nothing in the drawer itself.
 */
final class FilterOverlay {
    static final int WIDTH = 176, HEIGHT = 72;
    private final int x, y;
    private final ItemFilters.View view;
    private final Supplier<List<ItemStack>> stock;
    private final Runnable changed, closed;
    private final IntSupplier hiddenCount;
    private final EnumMap<ItemFilters.Category, CategoryButton> categories = new EnumMap<>(ItemFilters.Category.class);
    private final Button reset, done, previousMod, nextMod, mod;
    private final List<Button> widgets = new ArrayList<>();
    private List<String> mods = List.of();
    private int modIndex;
    private boolean open;

    FilterOverlay(int x, int y, ItemFilters.View view, Supplier<List<ItemStack>> stock, Consumer<Button> add,
            Runnable changed, IntSupplier hiddenCount, Runnable closed) {
        this.x = x; this.y = y; this.view = view; this.stock = stock; this.changed = changed; this.closed = closed;
        this.hiddenCount = hiddenCount;
        reset = StationUi.button(label("reset", "Reset"), b -> { view.reset(); sync(); changed.run(); })
            .bounds(x + 96, y + 2, 36, 12).tooltip(Tooltip.create(label("reset_help", "Clear every filter and show all items again."))).build();
        done = StationUi.button(label("done", "Done"), b -> close()).bounds(x + 136, y + 2, 36, 12).primary()
            .tooltip(Tooltip.create(label("done_help", "Close the filters. They stay on until you change or reset them."))).build();
        widgets.add(reset); widgets.add(done);
        var all = ItemFilters.Category.values();
        for (int i = 0; i < all.length; i++) {
            var category = all[i];
            var button = new CategoryButton(x + 4 + (i % 3) * 58, y + 16 + (i / 3) * 14, category);
            categories.put(category, button);
            widgets.add(button);
        }
        previousMod = StationUi.button(Component.literal("‹"), b -> stepMod(-1)).bounds(x + 4, y + 58, 12, 12).build();
        nextMod = StationUi.button(Component.literal("›"), b -> stepMod(1)).bounds(x + 160, y + 58, 12, 12).build();
        mod = StationUi.button(Component.empty(), b -> toggleMod()).bounds(x + 18, y + 58, 140, 12).build();
        widgets.add(previousMod); widgets.add(nextMod); widgets.add(mod);
        for (var widget : widgets) add.accept(widget);
        setVisible(false);
    }

    static Component label(String key, String fallback, Object... args) {
        return Component.translatableWithFallback("gui.coppermine.filters." + key, fallback, args);
    }

    boolean open() { return open; }
    void show() { open = true; refreshMods(); sync(); setVisible(true); }
    void close() {
        if (!open) return;
        open = false; setVisible(false); closed.run();
    }
    private void setVisible(boolean shown) { for (var widget : widgets) widget.visible = shown; }

    /** The mods in this drawer now, plus any already hidden, so a hidden mod can always be shown again. */
    private void refreshMods() {
        var found = new TreeSet<String>();
        for (var stack : stock.get()) if (!stack.isEmpty()) found.add(ItemFilters.mod(stack));
        for (var candidate : mods) if (view.hidden(candidate)) found.add(candidate);
        for (var known : ModList.get().getMods()) if (view.hidden(known.getModId())) found.add(known.getModId());
        String current = mods.isEmpty() ? null : mods.get(Math.clamp(modIndex, 0, mods.size() - 1));
        mods = List.copyOf(found);
        modIndex = current == null ? 0 : Math.max(0, mods.indexOf(current));
    }
    private void stepMod(int step) {
        if (mods.isEmpty()) return;
        modIndex = Math.floorMod(modIndex + step, mods.size());
        sync();
    }
    private void toggleMod() {
        if (mods.isEmpty()) return;
        var id = mods.get(modIndex);
        view.hide(id, !view.hidden(id));
        sync(); changed.run();
    }
    private static Component modName(String id) {
        return Component.literal(ModList.get().getModContainerById(id).map(c -> c.getModInfo().getDisplayName()).orElse(id));
    }

    void sync() {
        for (var button : categories.values()) button.sync();
        boolean any = !mods.isEmpty();
        previousMod.active = nextMod.active = mods.size() > 1;
        mod.active = any;
        if (!any) mod.setMessage(label("no_mods", "No items to filter by mod"));
        else {
            var id = mods.get(modIndex);
            boolean hidden = view.hidden(id);
            mod.setMessage(Component.empty().append(modName(id)).append(" · ").append(hidden
                ? label("mod_hidden", "hidden").copy().withStyle(ChatFormatting.RED) : label("mod_shown", "shown")));
            mod.setTooltip(Tooltip.create(hidden ? label("mod_show_help", "Click to show this mod's items again.")
                : label("mod_hide_help", "Click to hide every item from this mod. The arrows choose another mod.")));
        }
        StationUi.select(mod, any && view.hidden(mods.get(modIndex)));
        reset.active = view.active();
    }

    void render(GuiGraphics g, Font font) {
        if (!open) return;
        g.fill(x, y, x + WIDTH, y + HEIGHT, 0xff22403e);
        g.fill(x, y, x + WIDTH, y + 1, 0xff607c6d);
        g.fill(x, y + HEIGHT - 1, x + WIDTH, y + HEIGHT, 0xff607c6d);
        int hidden = hiddenCount.getAsInt();
        Component title = hidden > 0 ? label("title_hidden", "Filters · %s hidden", hidden) : label("title", "Filters");
        StationUi.line(g, font, title, x + 4, y + 4, 90, hidden > 0 ? StationUi.WARNING : StationUi.PANEL_TEXT);
    }

    /** The toolbar's funnel button. It turns green with a brass dot while any filter is on, so a narrowed drawer is never a surprise. */
    static final class Toggle extends Button {
        private final ItemFilters.View view;
        private boolean shownActive;
        Toggle(int x, int y, ItemFilters.View view, OnPress press) { this(x, y, 14, view, press); }
        Toggle(int x, int y, int height, ItemFilters.View view, OnPress press) {
            super(x, y, 12, height, label("button", "Filters"), press, DEFAULT_NARRATION);
            this.view = view;
            setTooltipDelay(java.time.Duration.ofMillis(550));
            tip();
        }
        private void tip() {
            shownActive = view.active();
            setTooltip(Tooltip.create(Component.empty().append(label("button", "Filters")).append("\n").append(shownActive
                ? label("button_on", "On: some items are hidden from this drawer view. Nothing is moved or locked.").copy().withStyle(ChatFormatting.GOLD)
                : label("button_help", "Show or hide items by type or mod. Only changes what you see; your choices are remembered.").copy().withStyle(ChatFormatting.GRAY))));
        }
        @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
            boolean on = view.active();
            if (on != shownActive) tip();
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean focus = active && isHoveredOrFocused();
            g.fill(x, y, x + w, y + h, focus ? StationUi.WARNING : StationUi.EDGE);
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, on ? 0xff166357 : active ? 0xff304e4d : 0xffb6ae98);
            if (active) g.fill(x + 1, y + 1, x + w - 1, y + 2, focus ? StationUi.PAPER_LIGHT : 0xffb98657);
            int ink = active ? StationUi.PANEL_TEXT : StationUi.MUTED;
            y += (h - 14) / 2; // the funnel stays centred on taller toolbars
            g.fill(x + 2, y + 4, x + 10, y + 5, ink);
            g.fill(x + 3, y + 5, x + 9, y + 6, ink);
            g.fill(x + 4, y + 6, x + 8, y + 7, ink);
            g.fill(x + 5, y + 7, x + 7, y + 11, ink);
            if (on) g.fill(x + 8, y + 8, x + 11, y + 11, StationUi.WARNING);
        }
    }

    /** One category: Any, Only (green, ticked) or Hide (red, crossed). Each click moves to the next. */
    private final class CategoryButton extends Button {
        private final ItemFilters.Category category;
        CategoryButton(int x, int y, ItemFilters.Category category) {
            super(x, y, 56, 13, category.label(), b -> {}, DEFAULT_NARRATION);
            this.category = category;
        }
        @Override public void onPress() {
            view.set(category, view.mode(category).next());
            FilterOverlay.this.sync();
            changed.run();
        }
        void sync() {
            var mode = view.mode(category);
            setMessage(switch (mode) {
                case ANY -> category.label();
                case ONLY -> Component.literal("✔ ").append(category.label());
                case HIDE -> Component.literal("✖ ").append(category.label());
            });
            setTooltip(Tooltip.create(Component.empty().append(category.help()).append("\n").append(switch (mode) {
                case ANY -> label("any_help", "Not filtering. Click to show only these items.");
                case ONLY -> label("only_help", "Showing only these (and any other Only choice). Click to hide them instead.");
                case HIDE -> label("hide_help", "Hidden. Click to stop filtering by this.");
            }).withStyle(ChatFormatting.GRAY)));
        }
        @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
            var mode = view.mode(category);
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean focus = isHoveredOrFocused();
            int fill = switch (mode) { case ANY -> 0xff304e4d; case ONLY -> 0xff166357; case HIDE -> 0xff6b2f2a; };
            g.fill(x, y, x + w, y + h, focus ? StationUi.WARNING : StationUi.EDGE);
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
            g.fill(x + 1, y + 1, x + w - 1, y + 2, focus ? StationUi.PAPER_LIGHT : mode == ItemFilters.Mode.HIDE ? 0xffc0736a : 0xffb98657);
            renderString(g, Minecraft.getInstance().font, mode == ItemFilters.Mode.ANY ? StationUi.PANEL_TEXT : 0xffffffff);
        }
    }
}
