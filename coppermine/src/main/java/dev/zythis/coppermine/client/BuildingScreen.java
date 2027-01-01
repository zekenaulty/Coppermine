package dev.zythis.coppermine.client;

import dev.zythis.coppermine.BuildingSession;
import dev.zythis.coppermine.BuildingSession.Action;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** All entrances use the same inspection. Comparing plans never selects a building project. */
final class BuildingScreen extends Screen {
    private static final int W = 312, H = 232;
    private final CompoundTag data;
    private final ListTag tiers;
    private int left, top, choice;
    private boolean upgrades, editing;
    private EditBox field;

    BuildingScreen(CompoundTag data) {
        super(Component.literal(data.getBoolean("Projects") ? "My projects" : data.contains("Directory") ? "Buildings" : label(data)));
        this.data = data;
        tiers = data.getList("Tiers", Tag.TAG_COMPOUND);
        for (int i = 0; i < tiers.size(); i++) {
            var item = tiers.getCompound(i);
            int current = data.getInt("Stage");
            if (item.getInt("Tier") == Math.min(current + 1, 5)
                    && (current < 4 || data.getString("Branch").equals(item.getString("Branch")))) {
                choice = i;
                break;
            }
        }
    }

    static void directory(int menuId) {
        PacketDistributor.sendToServer(new BuildingSession.Request(Action.BOARD, new UUID(0, 0), menuId, ""));
    }

    boolean showing(UUID token) { return data.getUUID("Session").equals(token); }

    private static String label(CompoundTag item) {
        return item.getString("Name").isEmpty() ? item.getString("Type") : item.getString("Name");
    }

    private void send(Action action, int index, String text) {
        if (action != Action.PREVIEW) onClose();
        PacketDistributor.sendToServer(new BuildingSession.Request(action, data.getUUID("Session"), index, text));
    }

    private Button button(String text, int x, int y, int w, Runnable task) {
        return addRenderableWidget(StationUi.button(Component.literal(text), b -> task.run())
            .bounds(left + x, top + y, w, 18).build());
    }

    @Override protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        button("Close", 248, 206, 55, this::onClose);
        if (data.contains("Directory")) {
            var rows = data.getList("Directory", Tag.TAG_COMPOUND);
            boolean projects = data.getBoolean("Projects");
            for (int i = 0; i < rows.size(); i++) {
                int row = i;
                button(projects ? "Focus" : "View", 256, 36 + i * 34, 47,
                    () -> send(projects ? Action.FOCUS : Action.SELECT, row, ""));
            }
            int page = data.getInt("Page");
            var turn = projects ? Action.PROJECTS : Action.PAGE;
            button(projects ? "Buildings" : "Projects", 169, 206, 73, () -> send(projects ? Action.PAGE : Action.PROJECTS, 0, ""));
            button("Prev", 9, 206, 48, () -> send(turn, page - 1, "")).active = page > 0;
            button("Next", 115, 206, 48, () -> send(turn, page + 1, "")).active = page + 1 < data.getInt("Pages");
            return;
        }
        if (data.getBoolean("Board")) button("Buildings", 9, 206, 75, () -> send(Action.DIRECTORY, 0, ""));
        var first = button("Overview", 9, 31, 91, () -> { upgrades = editing = false; rebuildWidgets(); });
        var second = button("Upgrades", 104, 31, 91, () -> { upgrades = true; editing = false; rebuildWidgets(); });
        StationUi.select(first, !upgrades);
        StationUi.select(second, upgrades);
        second.active = !tiers.isEmpty();
        if (data.contains("Service") && !editing && (!data.getBoolean("Board") || data.getString("EditIssue").isEmpty()))
            button("Service", 199, 31, 103, () -> send(Action.SERVICE, 0, ""));
        if (editing) {
            var draft = field == null ? data.getString("Name") : field.getValue();
            field = new EditBox(font, left + 14, top + 87, 284, 20, Component.literal("Building name"));
            field.setMaxLength(BuildingSession.NAME_LIMIT);
            field.setValue(draft);
            addRenderableWidget(field);
            setInitialFocus(field);
            button("Save name", 14, 129, 94, () -> send(Action.RENAME, 0, field.getValue()));
            button("Cancel", 113, 129, 73, () -> { editing = false; rebuildWidgets(); });
            return;
        }
        boolean editable = data.getString("EditIssue").isEmpty();
        if (data.getBoolean("CanDesign"))
            button("Save as Personal Design", 87, 206, 156, () -> send(Action.DESIGN, 0, "")).active = editable;
        if (!upgrades) {
            button("Rename", 10, 179, 67, () -> { field = null; editing = true; rebuildWidgets(); }).active = editable;
            boolean installed = data.getBoolean("Mounted");
            button(installed ? "Plaque fitted" : "Fit plaque · free", 81, 179, 102,
                () -> send(Action.PLAQUE, 0, "")).active = editable && !installed;
        } else {
            int w = 296 / tiers.size();
            for (int i = 0; i < tiers.size(); i++) {
                int index = i;
                var option = tiers.getCompound(i);
                int stage = option.getInt("Tier");
                String path = tiers.size() > 5 && stage >= 4 ? option.getString("Branch").equals("ore") ? "A" : "B" : "";
                var select = button(stage + path, 9 + i * w, 59, w - 3, () -> { choice = index; rebuildWidgets(); });
                StationUi.select(select, choice == i);
            }
            var target = tiers.getCompound(choice);
            int stage = target.getInt("Tier");
            String path = target.getString("Branch");
            button("Plan and bill", 10, 179, 88, () -> send(Action.PREVIEW, stage, path));
            button("Start upgrade", 102, 179, 97, () -> send(Action.START, stage, path)).active = lock().isEmpty();
        }
        if (!tiers.isEmpty() && (data.getBoolean("Active") || data.getInt("Stage") >= 2))
            button(data.getBoolean("Active") ? "Active guide" : "Workshop", 203, 179, 100,
                () -> send(Action.MANAGE, 0, "")).active = data.getString("Issue").isEmpty();
    }

    private String lock() {
        if (!data.getString("Issue").isEmpty()) return data.getString("Issue");
        if (data.getBoolean("Active")) return "A guide is active here. Open Active guide to resume.";
        var next = tiers.getCompound(choice);
        int stage = data.getInt("Stage"), target = next.getInt("Tier");
        if (stage >= 4 && target >= 4 && !data.getString("Branch").equals(next.getString("Branch")))
            return "This mill has committed to the other branch.";
        if (target <= stage) return "Tier already built. View the plan at any time.";
        if (target > stage + 1) return "Finish tier " + (target - 1) + " first.";
        return "";
    }

    @Override public boolean isPauseScreen() { return false; }

    private void line(GuiGraphics g, String text, int x, int y, int w, int color) {
        StationUi.line(g, font, Component.literal(text), left + x, top + y, w, color);
    }

    private void paragraph(GuiGraphics g, String text, int y, int rows) {
        StationUi.status(g, font, Component.literal(text), left + 13, top + y, 286, rows, StationUi.INK);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        line(g, title.getString(), 12, 11, data.contains("Directory") ? 216 : 159, StationUi.PANEL_TEXT);
        if (data.contains("Directory")) {
            var rows = data.getList("Directory", Tag.TAG_COMPOUND);
            boolean projects = data.getBoolean("Projects");
            line(g, "Page " + (data.getInt("Page") + 1) + " / " + data.getInt("Pages"), 232, 11, 68, StationUi.PANEL_TEXT);
            if (rows.isEmpty()) paragraph(g, projects ? "No projects in progress." : "No completed buildings here yet. Use a board in their settlement or beside your own site.", 61, 4);
            for (int i = 0; i < rows.size(); i++) {
                var row = rows.getCompound(i);
                int y = 30 + i * 34;
                line(g, label(row), 12, y + 1, 160, StationUi.INK);
                line(g, row.getString("Status"), 176, y + 1, 75, StationUi.MUTED);
                String tier = row.getInt("Stage") == 0 ? "" : " · Tier " + row.getInt("Stage");
                line(g, projects ? row.getString("At") : row.getString("At") + tier + " · " + row.getString("Type"), 12, y + 11, 240, StationUi.MUTED);
                line(g, row.getString("Next").split("\n")[0], 12, y + 21, 240, StationUi.INK);
            }
            return;
        }
        line(g, data.getUUID("BuildingId").toString().substring(0, 8), 246, 11, 53, StationUi.PANEL_TEXT);
        int stage = data.getInt("Stage");
        line(g, stage > 0 ? "Tier " + stage : "Complete", 177, 11, 63, StationUi.PANEL_TEXT);
        if (editing) {
            paragraph(g, "Display name · Leave blank to use the building type.", 61, 2);
        } else if (upgrades) {
            var opt = tiers.getCompound(choice);
            line(g, opt.getString("Title"), 13, 88, 285, StationUi.INK);
            paragraph(g, opt.getString("Benefit"), 102, 3);
            String locked = lock();
            paragraph(g, locked.isEmpty() ? "Plan and bill previews the footprint. Start upgrade takes your project slot." : locked, 138, 3);
        } else {
            line(g, data.getString("At") + " · " + data.getString("Type"), 13, 58, 285, StationUi.INK);
            String benefit = data.getString("Benefit");
            boolean longer = stage > 0 && font.split(Component.literal(benefit), 286).size() > 2;
            paragraph(g, benefit, longer ? 69 : 71, longer ? 3 : 2);
            paragraph(g, data.getString("Status") + " · " + data.getString("Detail"), longer ? 101 : 95, stage == 0 ? 3 : 2);
            if (stage == 0) paragraph(g, "No more tiers. Use the plaque empty-handed to return.", 129, 2);
            else paragraph(g, data.getString("Next"), longer ? 123 : 119, 3);
            String note = data.getString("Note");
            if (note.isEmpty()) note = data.getString(stage == 0 ? "EditIssue" : "Issue");
            if (note.isEmpty() && data.contains("Service")) {
                var service = data.getCompound("Service");
                note = "Service · " + service.getInt("Configured") + "/" + service.getInt("Total") + " set · "
                    + (service.getBoolean("BenchFault") ? "Check Clockmaker in Status. " : "")
                    + (service.getBoolean("CanReissue") ? "Resume setup or reissue a lost plan." : service.getString("Next"));
            }
            if (note.isEmpty() && stage > 0)
                note = data.getBoolean("Active") ? "Open Active guide to resume." : "Open Upgrades to compare plans and costs.";
            paragraph(g, note, longer ? 155 : 151, 2);
        }
    }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        super.renderBackground(g, mx, my, delta);
        StationUi.frame(g, left, top, W, H, StationArt.WATERMILL);
        StationUi.panel(g, left + 7, top + 6, W - 14, 18);
    }
}
