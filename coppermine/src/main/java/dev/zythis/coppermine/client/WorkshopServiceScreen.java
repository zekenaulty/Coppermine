package dev.zythis.coppermine.client;

import dev.zythis.coppermine.BuildingSession;
import dev.zythis.coppermine.BuildingSession.Action;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

/** A view of one inspection. Only the server can choose a site, plan, job, or repair. */
final class WorkshopServiceScreen extends Screen {
    private enum View {
        LINE("Status", ""), TARGETS("Connections", "Targets"), JOBS("Jobs", "Jobs"), REPAIRS("Repair", "Repairs");
        final String label, list;
        View(String label, String list) { this.label = label; this.list = list; }
    }

    private static final int W = 312, H = 232, LINES = 6;
    private final CompoundTag ticket, service;
    private final boolean confirm, overview, filed;
    private View view;
    private int left, top, row, page;
    private List<FormattedCharSequence> detail;
    private String heading;

    WorkshopServiceScreen(CompoundTag ticket) {
        super(Component.literal("Workshop service"));
        this.ticket = ticket;
        service = ticket.getCompound("Service");
        confirm = service.getBoolean("Confirm");
        overview = service.getBoolean("CanBack");
        // Filing consumes the held plan. Its access token cannot authorize another action.
        filed = !overview && service.getBoolean("Commissioned") && !service.getBoolean("CanReissue");
        view = !confirm && !service.getBoolean("Commissioned") && !rows(View.TARGETS).isEmpty()
            ? View.TARGETS : View.LINE;
        row = first(view);
    }

    private ListTag rows(View choice) {
        return service.getList(choice.list, Tag.TAG_COMPOUND);
    }

    private int first(View choice) {
        var options = rows(choice);
        for (int i = 0; i < options.size(); i++) {
            var entry = options.getCompound(i);
            if (choice == View.JOBS && entry.getString("Key").equals(service.getString("JobKey"))) return i;
            if (choice == View.TARGETS && entry.getBoolean("CanPaste")) return i;
            if (choice == View.REPAIRS && "changed".equals(entry.getString("State"))) return i;
        }
        return 0;
    }

    private void select(View choice, int index) {
        view = choice;
        row = index;
        page = 0;
        rebuildWidgets();
    }

    private Button button(String text, int x, int y, int width, Runnable click) {
        return addRenderableWidget(StationUi.button(Component.literal(text), b -> click.run())
            .bounds(left + x, top + y, width, 18).build());
    }

    private void send(Action action) {
        onClose();
        PacketDistributor.sendToServer(new BuildingSession.Request(action, ticket.getUUID("Session"), row, ""));
    }

    private void describe(String title, String... parts) {
        heading = title;
        StringBuilder body = new StringBuilder();
        for (String part : parts) {
            if (part.isBlank() || body.toString().equals(part)) continue;
            if (!body.isEmpty()) body.append('\n');
            body.append(part);
        }
        String note = ticket.getString("Note");
        if (!note.isBlank()) body.insert(0, note + "\n");
        detail = font.split(Component.literal(body.toString()), 281);
        int pages = Math.max(1, (detail.size() + LINES - 1) / LINES);
        if (pages > 1) {
            button("<", 223, 77, 20, () -> { page--; rebuildWidgets(); }).active = page > 0;
            button(">", 282, 77, 20, () -> { page++; rebuildWidgets(); }).active = page + 1 < pages;
        }
    }

    private String deliveryTitle() {
        if (!service.contains("CheckTicks"))
            return service.getBoolean("Watching") ? "No reading yet" : "Check unavailable";
        if (service.getBoolean("DeliveryBlocked"))
            return service.getBoolean("Delivering") ? "Accepted + blocked" : "Blocked during check";
        if (service.getInt("CheckTicks") == 0) return "Too early to tell";
        return service.getBoolean("Delivering") ? "Output accepted" : "No arrival in check";
    }

    private String delivery() {
        String output = service.contains("Receiver") ? "Output · " + service.getString("Receiver") + "\n" : "";
        if (service.getBoolean("CheckAccess")) return output + "Check access at both ends, then Refresh.";
        if (!service.contains("CheckLimit")) return "Check setup and connections before testing delivery.";
        int limit = service.getInt("CheckLimit");
        String result = "";
        if (service.contains("CheckTicks")) {
            int ticks = service.getInt("CheckTicks");
            int accepted = service.getInt("Accepted");
            result = ticks == 0 ? "No full game tick elapsed.\n"
                : (ticks == limit ? "Full check" : "Partial check") + " · " + ticks + "/" + limit + " ticks · "
                    + accepted + " accepted\n";
        }
        return output + result + (service.getBoolean("Watching")
            ? "Wait, then Refresh. Each check covers only the first " + limit + " ticks (~" + limit / 20
                + " s) after opening or Refresh."
            : "New check unavailable. Try Refresh later.");
    }

    @Override public Component getNarrationMessage() {
        if (detail == null || confirm || filed || view != View.LINE) return super.getNarrationMessage();
        var text = new StringBuilder(getTitle().getString()).append(". ").append(service.getString("Job"))
            .append(". ").append(heading);
        int pages = (detail.size() + LINES - 1) / LINES;
        if (pages > 1) text.append(". Page ").append(page + 1).append(" of ").append(pages);
        for (int i = page * LINES; i < Math.min((page + 1) * LINES, detail.size()); i++) {
            text.append(' ');
            detail.get(i).accept((index, style, codepoint) -> { text.appendCodePoint(codepoint); return true; });
        }
        return Component.literal(text.toString());
    }

    @Override protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        if (confirm) {
            describe("Review changes", service.getString("Preview"), service.getString("Fault"));
            button("Cancel", 9, 204, 92, () -> send(Action.SERVICE));
            button("Confirm changes", 168, 204, 134, () -> send(Action.CONFIRM))
                .active = !service.getString("Preview").isBlank() && (page + 1) * LINES >= detail.size();
            return;
        }
        if (filed) {
            describe("Next step", service.getBoolean("Installed")
                ? "Use the plaque empty-handed. Open Service to choose a job or repair a connection."
                : service.getString("Next"));
            button("Close", 246, 204, 56, this::onClose);
            return;
        }
        for (var choice : View.values()) {
            var tab = button(choice.label, 9 + choice.ordinal() * 74, 54, 72, () -> select(choice, first(choice)));
            tab.active = choice == View.LINE || !rows(choice).isEmpty()
                && (choice != View.REPAIRS || service.getBoolean("Commissioned"));
            StationUi.select(tab, choice == view);
        }
        if (view == View.LINE) {
            String physical = service.getBoolean("Structural") ? "Built" : "Check structure";
            String next = service.getString("Next");
            describe(physical + " · " + deliveryTitle(), service.getString("Fault"), delivery(),
                next.equals("Refresh to check recent delivery.") ? "" : next,
                service.getString("Supply"), service.getString("Bill"),
                service.getBoolean("Commissioned") ? "Setup recorded. Inspect connections or repair one rule."
                    : "Open Connections to reach covered conduits.",
                "Facing " + service.getString("Facing") + " · " + (service.getBoolean("Installed") ? "Installed" : "Project"));
            if (service.getBoolean("CanReissue"))
                button("Reissue plan", 10, 177, 105, () -> send(Action.REISSUE));
            if (service.getBoolean("Commissioned") && service.getBoolean("CanRestore"))
                button("Restore workshop defaults…", 120, 177, 182, () -> send(Action.RESTORE));
        } else {
            var options = rows(view);
            var entry = options.getCompound(row);
            button("Prev", 9, 177, 44, () -> select(view, row - 1)).active = row > 0;
            button("Next", 110, 177, 44, () -> select(view, row + 1)).active = row + 1 < options.size();
            if (view == View.JOBS) {
                boolean selected = entry.getString("Key").equals(service.getString("JobKey"));
                String action = !service.getBoolean("Commissioned")
                    ? "Set each pending connection before choosing a job."
                    : selected || !service.getBoolean("CanJob") ? service.getString("Next")
                    : "Review the route and settings before switching.";
                describe(selected ? "Current job" : "Proposed job", entry.getString("Product"),
                    service.getString("Fault"), action, selected ? service.getString("Supply") : "", entry.getString("Bill"));
                button(selected ? "Selected" : "Choose job", 161, 177, 141, () -> send(Action.JOB))
                    .active = !selected && service.getBoolean("CanJob");
            } else {
                boolean repair = view == View.REPAIRS;
                String at = BlockPos.of(entry.getLong("Pos")).toShortString();
                String fault = entry.getString("Fault");
                String state = fault.isEmpty() ? WorkshopPlanGuide.state(entry) : "! Check";
                describe(state + " · " + at, fault, entry.getString("Faces"),
                    fault.isEmpty() ? service.getString("Next") : "",
                    "Wrong target? Use the Omni Tool on the conduit. Pick the neighbor on the Port map, then Configure block "
                        + "(Faces on small screens). Check the machine face, Items and rule. Locate marks covered conduits.");
                button("Locate", 184, 204, 57, () -> {
                    WorkshopPlanGuide.locate(minecraft, service, entry);
                    onClose();
                });
                button(repair ? "Repair rule…" : "Paste connection", 161, 177, 141,
                    () -> send(repair ? Action.REPAIR : Action.PASTE)).active = entry.getBoolean("CanPaste");
            }
        }
        if (overview)
            button("Overview", 9, 204, 88, () -> send(Action.BACK));
        button("Refresh", 104, 204, 75, () -> send(Action.SERVICE));
        button("Close", 246, 204, 56, this::onClose);
    }

    @Override public boolean isPauseScreen() { return false; }

    private void line(GuiGraphics g, String text, int x, int y, int width, int color) {
        StationUi.line(g, font, Component.literal(text), left+x, top+y, width, color);
    }

    @Override public void renderBackground(GuiGraphics g, int x, int y, float delta) {
        super.renderBackground(g, x, y, delta);
        StationUi.frame(g, left, top, W, H, StationArt.WATERMILL);
        StationUi.panel(g, left + 7, top + 6, 298, 18);
        StationUi.panel(g, left + 8, top + 98, 296, 74);
    }

    @Override public void render(GuiGraphics g, int x, int y, float delta) {
        super.render(g, x, y, delta);
        line(g, service.getString("Family") + " · Tier " + service.getInt("Stage"), 12, 11, 209, StationUi.PANEL_TEXT);
        line(g, service.getInt("Configured") + "/" + service.getInt("Total") + " set", 229, 11, 72, StationUi.WARNING);
        line(g, (service.getBoolean("Commissioned") ? "Active job · " : "Setup · ") + service.getString("Job"), 12, 29, 286, StationUi.INK);
        String power = !service.getBoolean("Structural") ? "Check structure"
            : service.getBoolean("BenchFault") ? "Press running · Check Clockmaker"
            : service.getBoolean("Powered") ? "Line powered" : "Check main drive";
        String stock = service.getBoolean("Stocked") ? "Stock detected" : "Check stock";
        if (service.contains("Bill"))
            stock = service.getBoolean("Blocked") ? "Check Status"
                : !service.getBoolean("Stocked") ? "Check next batch"
                : service.getString("JobKey").equals("conduit") ? "Next 8 supplied" : "Next portion stocked";
        if (service.getBoolean("Busy")) stock = "Check current work";
        line(g, power + " · " + stock, 12, 41, 286, StationUi.MUTED);
        if (filed) line(g, "Commissioning complete", 12, 59, 286, StationUi.INK);
        if (confirm) line(g, detail.size() > LINES ? "Read every page to enable confirmation." : "Check the affected settings before confirming.", 12, 59, 286, StationUi.INK);
        line(g, heading, 12, 82, detail.size() > LINES ? 205 : 287, StationUi.INK);
        if (detail.size() > LINES)
            g.drawCenteredString(font, (page + 1) + "/" + ((detail.size() + LINES - 1) / LINES), left + 262, top + 82, StationUi.MUTED);
        for (int i = 0; i < LINES && i + page * LINES < detail.size(); i++)
            g.drawString(font, detail.get(i + page * LINES), left + 15, top + 104 + 11 * i, StationUi.PANEL_TEXT, false);
        if (view != View.LINE)
            line(g, (row + 1) + " / " + rows(view).size(), 60, 182, 47, StationUi.INK);
    }
}
