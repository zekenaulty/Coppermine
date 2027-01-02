package dev.zythis.coppermine.client;

import dev.zythis.coppermine.SurveyContent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

/** A private view over the table. The server rechecks the site, personal library and payment on each print. */
public final class SchematicScreen extends Screen {
    private static final int WIDTH = 312, HEIGHT = 232, ROWS = 6, LIST = 75, STEP = 12;
    private int left, top;
    private final SurveyClient.SurveyScreen table;
    private final ListTag rows;
    private final String message;
    private int selection, page;
    private boolean confirm, voiding, pending;
    private final boolean full;
    private Button print, record, next, previous, more, drives;

    private SchematicScreen(SurveyClient.SurveyScreen table, CompoundTag data) {
        super(Component.literal("Blueprints"));
        this.table = table;
        rows = data.getList("Rows", 10);
        message = data.getString("Message");
        full = data.getBoolean("Full");
    }

    public static void open(CompoundTag data) {
        var mc = Minecraft.getInstance();
        var previous = mc.screen instanceof SchematicScreen screen ? screen : null;
        var table = previous != null ? previous.table : mc.screen instanceof SurveyClient.SurveyScreen s ? s : null;
        if (table == null || !table.state.table() || !table.state.pos().equals(BlockPos.of(data.getLong("Table")))) return;
        var screen = new SchematicScreen(table, data);
        if (previous != null && !previous.rows.isEmpty()) {
            for (int i = 0; i < screen.rows.size(); i++)
                if (screen.rows.getCompound(i).getString("Key").equals(previous.row().getString("Key"))) screen.selection = i;
        }
        mc.setScreen(screen);
    }

    private CompoundTag row() { return rows.getCompound(selection); }
    private ListTag lines() { return row().getList("Materials", 8); }

    @Override protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        previous = button("<", 10, 28, 24, "Previous blueprint", () -> select(-1));
        next = button(">", 278, 28, 24, "Next blueprint", () -> select(1));
        drives = button("Drives", 190, 50, 60, "Choose a motor and gear for each working line.", () ->
            minecraft.setScreen(new WorkshopDriveControls(this, row(), codes -> send("library", row().getString("Key") + "~" + codes))));
        more = button("More", 254, 50, 48, "Next page of materials", () -> page = (page + 1) % pages());
        record = button("Save survey", 10, 205, 105, "Link the markers and save a name at the table first.", () -> {
            if (confirm) send("archive", "");
            else {
                confirm = true;
                updateActions();
            }
        });
        print = addRenderableWidget(StationUi.button(Component.empty(), b -> {
            if (!full) send("print", row().getString("Key") + (drives.visible ? "~" + row().getString("DriveCodes") : ""));
            else if (voiding) send("void_lost", "");
            else {
                voiding = true;
                confirm = false;
                updateActions();
            }
        }).bounds(left + 119, top + 205, 105, 18).primary().build());
        button("Back", 228, 205, 74, "Return to the Schematic Table", () -> minecraft.setScreen(table));
        select(0);
    }

    private Button button(String label, int x, int y, int w, String hint, Runnable action) {
        return addRenderableWidget(StationUi.button(Component.literal(label), b -> action.run())
            .bounds(left + x, top + y, w, 18).tooltip(Tooltip.create(Component.literal(hint))).build());
    }

    private int pages() { return Math.max(1, (lines().size() + ROWS - 1) / ROWS); }

    private void select(int step) {
        selection += step;
        page = 0;
        previous.active = selection > 0;
        next.active = selection + 1 < rows.size();
        more.visible = !rows.isEmpty() && pages() > 1;
        updateActions();
    }

    // Rebuild labels and enabled states together on resize. Navigation cannot re-enable a pending purchase.
    private void updateActions() {
        drives.visible = !rows.isEmpty() && row().contains("Drives");
        drives.active = drives.visible && !pending && !voiding;
        record.active = !pending && !voiding && table.state.box().isPresent() && !table.state.name().isBlank();
        boolean locked = !full && !rows.isEmpty() && !row().getString("Lock").isEmpty();
        print.active = !pending && (full || !rows.isEmpty() && !locked);
        record.setMessage(Component.literal(confirm ? "Save / replace?" : "Save survey"));
        print.setMessage(Component.literal(voiding ? "Confirm void" : full ? "Void lost" : locked ? "Locked" : "Print copy"));
        StationUi.select(record, confirm);
        StationUi.select(print, voiding);
        if (record.active) record.setTooltip(Tooltip.create(Component.literal("Save this survey privately.\n" + table.state.name())));
    }

    private void send(String action, String key) {
        pending = true;
        updateActions();
        PacketDistributor.sendToServer(new SurveyContent.ActionPayload(table.state.pos(), action, key, 0, 0, false));
    }

    private String note() {
        if (voiding) return "Invalidate every unplaced personal sheet outside your inventory, including those in chests?";
        if (confirm) return "Save the linked survey? Only this name will be updated.\n" + table.state.name();
        if (full) return "16 sheets outstanding. Finish one or void lost copies.";
        if (!rows.isEmpty() && !row().getString("Lock").isEmpty()) return row().getString("Lock");
        if (!message.isEmpty()) return message;
        if (!rows.isEmpty() && row().contains("Hint")) return row().getString("Hint");
        return "Your designs stay private. Copies earn no job rewards.";
    }

    @Override public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float tick) {
        super.renderBackground(g, mouseX, mouseY, tick);
        int x = left, y = top;
        StationUi.frame(g, x, y, WIDTH, HEIGHT, StationArt.TABLE);
        StationUi.panel(g, x + 7, y + 6, 298, 18);
        g.drawString(font, "Schematic Table", x + 13, y + 11, StationUi.WARNING, false);
        String title = "My blueprints";
        g.drawString(font, title, x + 299 - font.width(title), y + 11, StationUi.PANEL_TEXT, false);
        String design = rows.isEmpty() ? "No designs yet" : row().getString("Title");
        int offset = Math.max(38, (WIDTH - font.width(design)) / 2);
        StationUi.line(g, font, Component.literal(design), x + offset, y + 33, WIDTH - 76, StationUi.INK);
        if (rows.isEmpty()) {
            StationUi.paper(g, x + 10, y + 54, 292, 90);
            StationUi.status(g, font, Component.literal("Finish a noticeboard commission to learn it.\n\n"
                + "Or frame a build with Survey Markers. Link the table, name the frame and save. "
                + "Then come back here to save the survey."), x + 18, y + 65, 276, 7, StationUi.INK);
        } else {
            String label = (selection + 1) + "/" + rows.size() + (!row().getString("Lock").isEmpty() ? "  Locked"
                : row().getBoolean("Learned") ? "  Learned" : row().getBoolean("PersonalMill") ? "  Private" : "  Survey");
            g.drawString(font, label, x + 13, y + 55, StationUi.INK, false);
            StationUi.line(g, font, Component.literal(row().getString("Height")), x + 96, y + 55, drives.visible ? 90 : 153, StationUi.MUTED);
            StationUi.paper(g, x + 10, y + LIST - 4, 292, ROWS * STEP + 7);
            var lines = lines();
            for (int i = 0; i < ROWS && page * ROWS + i < lines.size(); i++) {
                int rowY = y + LIST + i * STEP;
                if (i % 2 == 0) StationUi.wash(g, x + 12, rowY - 1, 288, STEP);
                StationUi.line(g, font, Component.literal(lines.getString(page * ROWS + i)), x + 16, rowY + 1, 280, StationUi.INK);
            }
            if (more.visible) {
                String count = "Page " + (page + 1) + "/" + pages();
                g.drawString(font, count, x + 299 - font.width(count), y + 157, StationUi.MUTED, false);
            }
        }
        g.drawString(font, "Personal copy", x + 13, y + 157, StationUi.INK, false);
        StationUi.well(g, x + 97, y + 152, 18, 18);
        g.renderItem(Items.PAPER.getDefaultInstance(), x + 98, y + 153);
        g.drawString(font, "1 paper", x + 117, y + 157, StationUi.INK, false);
        StationUi.well(g, x + 170, y + 152, 18, 18);
        g.renderItem(Items.INK_SAC.getDefaultInstance(), x + 171, y + 153);
        g.drawString(font, "1 ink sac", x + 190, y + 157, StationUi.INK, false);
        StationUi.rule(g, x + 10, y + 172, 292, 1);
        StationUi.status(g, font, Component.literal(note()), x + 13, y + 175, 286, 3, StationUi.INK);
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float tick) {
        super.render(g, mouseX, mouseY, tick);
        int x = mouseX - left, y = mouseY - top;
        if (x < 10 || x >= 302) return;
        String tip = null;
        if (y >= 175 && y < 205 && font.split(Component.literal(note()), 286).size() > 3) tip = note();
        if (!rows.isEmpty()) {
            if (y >= 28 && y < 46 && x >= 38 && x < WIDTH - 38 && font.width(row().getString("Title")) > WIDTH - 76)
                tip = row().getString("Title");
            if (y >= 50 && y < 68 && x >= 96 && x < (drives.visible ? 186 : 249)
                    && font.width(row().getString("Height")) > (drives.visible ? 90 : 153))
                tip = row().getString("Height");
            if (y >= LIST && y < LIST + ROWS * STEP) {
                int index = page * ROWS + (y - LIST) / STEP;
                if (index < lines().size() && font.width(lines().getString(index)) > 280) tip = lines().getString(index);
            }
        }
        if (tip != null)
            g.renderTooltip(font, font.split(Component.literal(tip), Math.min(208, Math.max(mouseX, width - mouseX) - 23)),
                mouseX, mouseY);
    }
}
