package dev.zythis.coppermine.client;

import dev.zythis.coppermine.SurveyContent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** A private view over the table. The server rechecks the site, personal library and payment on each print. */
public final class SchematicScreen extends Screen {
    private final SurveyClient.SurveyScreen table;
    private final ListTag rows;
    private final String message;
    private int selection, page;
    private boolean confirm, voiding;
    private final boolean full;
    private Button print, record, next, previous, more;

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
        int x = width / 2 - 148, y = height / 2 - 107;
        previous = button("<", x + 10, y + 29, 24, () -> select(-1));
        next = button(">", x + 262, y + 29, 24, () -> select(1));
        more = button("More", x + 238, y + 54, 48, () -> page = (page + 1) % ((lines().size() + 5) / 6));
        record = button("Save survey", x + 10, y + 184, 99, () -> {
            if (!confirm) {
                confirm = true;
                record.setMessage(Component.literal("Save / replace?"));
            } else send("archive", "");
        });
        record.active = table.state.box().isPresent() && !table.state.name().isBlank();
        print = button(full ? "Void lost" : "Print copy", x + 113, y + 184, 97, () -> {
            if (!full) send("print", row().getString("Key"));
            else if (voiding) send("void_lost", "");
            else {
                voiding = true;
                record.active = false;
                print.setMessage(Component.literal("Confirm void"));
            }
        });
        button("Back", x + 214, y + 184, 72, () -> minecraft.setScreen(table));
        select(0);
    }

    private Button button(String label, int x, int y, int w, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(label), b -> action.run()).bounds(x, y, w, 19).build());
    }

    private void select(int step) {
        selection += step;
        page = 0;
        previous.active = selection > 0;
        next.active = selection + 1 < rows.size();
        more.visible = !rows.isEmpty() && lines().size() > 6;
        print.active = full || !rows.isEmpty();
    }

    private void send(String action, String key) {
        print.active = record.active = false;
        PacketDistributor.sendToServer(new SurveyContent.ActionPayload(table.state.pos(), action, key, 0, 0, false));
    }

    @Override public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float tick) {
        super.renderBackground(g, mouseX, mouseY, tick);
        int x = width / 2 - 148, y = height / 2 - 107;
        g.fill(x, y, x + 296, y + 214, 0xffb17744);
        g.fill(x + 2, y + 2, x + 294, y + 212, 0xff132938);
        g.fill(x + 10, y + 24, x + 286, y + 25, 0xff957351);
        g.drawString(font, "SCHEMATIC TABLE   /   My blueprints", x + 12, y + 10, 0xffffd597);
        if (rows.isEmpty()) {
            g.drawCenteredString(font, "No designs yet", width / 2, y + 35, 0xffc4e5f1);
            g.drawString(font, "Finish a noticeboard commission to learn it.", x + 14, y + 64, 0xffebf5fa);
            g.drawString(font, "Or frame your build with Survey Markers.", x + 14, y + 83, 0xffebf5fa);
            g.drawString(font, "Link the table, name the frame and save.", x + 14, y + 96, 0xffebf5fa);
            g.drawString(font, "Then come back here to save the survey.", x + 14, y + 109, 0xffebf5fa);
        } else {
            var row = row();
            g.drawCenteredString(font, font.plainSubstrByWidth(row.getString("Title"), 218), width / 2, y + 35, 0xffffffff);
            String label = (selection + 1) + "/" + rows.size() + (row.getBoolean("Learned") ? "  Learned" : "  Survey");
            g.drawString(font, label + "   ·   " + row.getString("Height"), x + 13, y + 59, 0xff8ae1da);
            for (int i = 0; i < 6 && page * 6 + i < lines().size(); i++)
                g.drawString(font, font.plainSubstrByWidth(lines().getString(page * 6 + i), 267), x + 14, y + 77 + i * 11, 0xffe8f3f5);
        }
        g.drawString(font, "Personal copy   ·   1 paper + 1 ink sac", x + 13, y + 146, 0xffffd597);
        String note = voiding ? "Invalidate every unplaced personal sheet outside your inventory, including those in chests?"
            : full ? "16 sheets outstanding. Finish one or void lost copies."
            : confirm ? "Save the linked survey as " + table.state.name() + "? This updates that name only."
            : message.isEmpty() ? "Your designs stay private. Copies earn no job rewards." : message;
        int i = 0;
        for (var line : font.split(Component.literal(note), 270)) {
            g.drawString(font, line, x + 13, y + 159 + 10 * i, 0xffb3cfe4);
            if (++i >= 2) break;
        }
    }
}
