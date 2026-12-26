package dev.zythis.coppermine.client;

import dev.zythis.coppermine.CopperlineConduitBlock;
import dev.zythis.coppermine.MachineItemSides.Face;
import dev.zythis.coppermine.ProjectTableEntity.PortMode;
import dev.zythis.coppermine.ProjectTableMenu;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.ToIntFunction;

/**
 * The six blocks around a Project Table or Advanced Refinery (#159). Tiles follow the face buttons' layout, so each
 * one sits above its face's button. A tile draws the neighbour as the conduit port map does, carries the face's role
 * colour, and shows the port map's gold (To block) and mint (From block) pulses for the face's direct transfer.
 * Clicking a tile selects that face; the two toggles below set its direct transfer.
 */
final class StationNeighbourView {
    private static final int W = 52, H = 19, MINT = 0xff78ffde;
    private static final int TO = ProjectTableMenu.TO_BLOCK, FROM = ProjectTableMenu.FROM_BLOCK;
    private static Component text(String key, Object... args) {
        return Component.translatable("gui.coppermine.station_neighbours." + key, args);
    }
    private final ProjectTableMenu menu;
    private final MachineItemSidePanel<PortMode> panel;
    private final ToIntFunction<PortMode> roleColour;
    private final Button toBlock, fromBlock, explore;
    private final int x, y;
    private boolean visible;
    private int shownTips = -1;

    StationNeighbourView(int x, int y, Consumer<Button> add, ProjectTableMenu menu, MachineItemSidePanel<PortMode> panel,
                         ToIntFunction<PortMode> roleColour, IntConsumer send) {
        this.x = x; this.y = y; this.menu = menu; this.panel = panel; this.roleColour = roleColour;
        // "From block" needs the wider button to show its first letter.
        toBlock = StationUi.button(text("to_block"), b -> toggle(send, TO)).bounds(x, y + 41, 46, 14).build();
        fromBlock = StationUi.button(text("from_block"), b -> toggle(send, FROM)).bounds(x + 48, y + 41, 58, 14).build();
        explore = StationUi.button(text("explore"), b -> Minecraft.getInstance()
                .pushGuiLayer(new StationExplorerScreen(menu, panel.selected().toWorld(menu.front()))))
                .bounds(x + 108, y + 41, 52, 14).tooltip(Tooltip.create(text("explore_tip"))).build();
        add.accept(explore);
        add.accept(toBlock);
        add.accept(fromBlock);
        sync(false, false);
    }

    private void toggle(IntConsumer send, int direction) {
        var face = panel.selected();
        send.accept(ProjectTableMenu.transferButton(face, menu.transferFlow(face) ^ direction));
    }

    void sync(boolean show, boolean editable) {
        visible = show;
        var face = panel.selected();
        int allowed = ProjectTableMenu.allowedFlows(menu.mode(face)), flow = menu.transferFlow(face);
        var side = face.toWorld(menu.front());
        var state = show && !menu.portable() ? neighbour(side) : null;
        explore.visible = state != null && state.getBlock() instanceof CopperlineConduitBlock;
        explore.active = explore.visible && editable && CopperlineConduitBlock.connected(state, side.getOpposite());
        toBlock.visible = fromBlock.visible = show;
        toBlock.active = show && editable && (allowed & TO) != 0;
        fromBlock.active = show && editable && (allowed & FROM) != 0;
        StationUi.select(toBlock, (flow & TO) != 0);
        StationUi.select(fromBlock, (flow & FROM) != 0);
        int key = allowed << 2 | flow;
        if (key == shownTips) return;
        shownTips = key;
        toBlock.setTooltip(Tooltip.create((allowed & TO) == 0 ? text("to_block_unavailable")
                : text("to_block_tip", text((flow & TO) != 0 ? "off" : "on"))));
        fromBlock.setTooltip(Tooltip.create((allowed & FROM) == 0 ? text("from_block_unavailable")
                : text("from_block_tip", text((flow & FROM) != 0 ? "off" : "on"))));
    }

    private int tileX(int i) { return x + i % 3 * 54; }
    private int tileY(int i) { return y + i / 3 * 20; }
    private int tileAt(double mx, double my) {
        if (!visible) return -1;
        for (int i = 0; i < 6; i++)
            if (mx >= tileX(i) && mx < tileX(i) + W && my >= tileY(i) && my < tileY(i) + H) return i;
        return -1;
    }

    boolean click(double mx, double my) {
        int i = tileAt(mx, my);
        if (i < 0) return false;
        panel.select(MachineItemSidePanel.ORDER[i]);
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
        return true;
    }

    private BlockState neighbour(Direction side) {
        var level = Minecraft.getInstance().level;
        var at = menu.pos().relative(side);
        return level != null && level.isLoaded(at) ? level.getBlockState(at) : null;
    }
    private static Component name(BlockState state) {
        return state == null ? text("unloaded") : state.isAir() ? text("empty") : state.getBlock().getName();
    }

    void render(GuiGraphics g, Font font, int mouseX, int mouseY) {
        if (!visible) return;
        var front = menu.front();
        var selected = panel.selected();
        int hover = tileAt(mouseX, mouseY);
        long now = Util.getMillis();
        for (int i = 0; i < 6; i++) {
            Face face = MachineItemSidePanel.ORDER[i];
            Direction side = face.toWorld(front);
            int tx = tileX(i), ty = tileY(i);
            boolean items = menu.neighbourHasItems(side);
            g.fill(tx, ty, tx + W, ty + H, face == selected ? 0xff226559 : 0xff142d2b);
            g.renderOutline(tx, ty, W, H, i == hover ? StationUi.PAPER_LIGHT : 0xff52776c);
            g.fill(tx + 1, ty + H - 3, tx + W - 1, ty + H - 1, roleColour.applyAsInt(menu.mode(face)));
            var state = neighbour(side);
            if (state != null && !state.isAir() && state.getRenderShape() != RenderShape.INVISIBLE) {
                ConduitScene.miniature(g, state, tx + 9, ty + 8, 9f);
            } else {
                g.renderOutline(tx + 3, ty + 2, 12, 12, 0xff587b72);
                g.drawCenteredString(font, Component.translatable("gui.coppermine.machine_sides.short." + side.getName()),
                        tx + 9, ty + 4, StationUi.SUCCESS);
            }
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            if (!items) g.fill(tx + 1, ty + 1, tx + 18, ty + H - 3, 0xa0142d2b);
            StationUi.line(g, font, name(state), tx + 19, ty + 2, W - 21, items ? StationUi.PANEL_TEXT : 0xff8fa39a);
            int flow = menu.transferFlow(face);
            // Gold travels toward the neighbour (left), mint away from it, as on the conduit port map.
            if ((flow & TO) != 0) lane(g, tx + 19, ty + 12, W - 22, now, true, StationUi.WARNING);
            if ((flow & FROM) != 0) lane(g, tx + 19, ty + 14, W - 22, now, false, MINT);
            if (face == selected) brackets(g, tx, ty, StationUi.WARNING);
            g.pose().popPose();
        }
        if (explore.visible) return;
        var face = selected;
        int flow = menu.transferFlow(face);
        boolean items = menu.neighbourHasItems(face.toWorld(front));
        Component status = flow == 0 ? text("status.passive") : !items ? text("status.none")
                : menu.transferMoving(face) ? text("status.moving") : text("status.waiting");
        int colour = flow != 0 && !items ? StationUi.WARNING : menu.transferMoving(face) ? StationUi.SUCCESS : StationUi.PANEL_TEXT;
        StationUi.line(g, font, status, x + 110, y + 44, 52, colour);
    }

    private static void lane(GuiGraphics g, int x, int y, int w, long now, boolean towardNeighbour, int colour) {
        for (int i = 0; i < w; i += 4) g.fill(x + i, y, x + i + 1, y + 1, 0xff52776c);
        int step = (int)(now % 1100 * w / 1100);
        for (int k = 0; k < w; k += w / 2) {
            int at = (step + k) % w;
            int px = towardNeighbour ? x + w - 2 - at : x + at;
            g.fill(px, y - 1, px + 2, y + 1, colour);
        }
    }

    private static void brackets(GuiGraphics g, int x, int y, int colour) {
        int r = x + W - 1, b = y + H - 1;
        g.hLine(x, x + 4, y, colour); g.vLine(x, y, y + 4, colour);
        g.hLine(r - 4, r, y, colour); g.vLine(r, y, y + 4, colour);
        g.hLine(x, x + 4, b, colour); g.vLine(x, b - 4, b, colour);
        g.hLine(r - 4, r, b, colour); g.vLine(r, b - 4, b, colour);
    }

    List<Component> tooltip(int mouseX, int mouseY) {
        int i = tileAt(mouseX, mouseY);
        if (i < 0) return null;
        Face face = MachineItemSidePanel.ORDER[i];
        Direction side = face.toWorld(menu.front());
        int flow = menu.transferFlow(face);
        var lines = new java.util.ArrayList<Component>();
        lines.add(text("tile", MachineItemSidePanel.faceName(face), MachineItemSidePanel.direction(side), name(neighbour(side))));
        lines.add(text(menu.neighbourHasItems(side) ? "items" : "no_items"));
        lines.add(text("flow", text("flow." + flow)));
        if (menu.transferMoving(face)) lines.add(text("moved"));
        lines.add(text("select"));
        return lines;
    }
}
