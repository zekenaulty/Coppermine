package dev.zythis.coppermine.client;

import dev.zythis.coppermine.CommissionSession;
import java.util.function.Consumer;
import dev.zythis.coppermine.VillageBoardMenu;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/** Shared notice layout and controls. The host keeps its own real container and owns all input. */
final class CommissionPanel {
    private final CommissionSession session;
    private final int menuId;
    private final Component title;
    private final Font font = Minecraft.getInstance().font;
    private final boolean merchant;
    private int leftPos, topPos;
    static final int WIDTH = 316, HEIGHT = 222;
    private static final int WOOD_DARK = 0xff3b2817, PIN = 0xffb84f3e;
    private static final int LIST_X = 8, LIST_Y = 50, LIST_W = 140, ROW_H = 15, ROWS = 10;
    private static final int NOTE_X = 156, NOTE_Y = 50, NOTE_W = 152, NOTE_H = ROWS * ROW_H;
    private static final String[] STATUS = {"Open", "Locked", "Waiting", "Accepted", "Active", "Done"};
    private static final int[] STATUS_COLOR = {0xff2f6b4f, 0xff8a3b2e, 0xff8a6a2e, 0xff2f5f7a, 0xffa35a26, 0xff6a6458};
    private static final String[] TIERS = {"", "I", "II", "III", "IV", "V", "VI", "VII"};
    /** Status filters: what each shows, as a set of status numbers. */
    private static final String[] STATUS_FILTERS = {"All", "Open", "Locked", "Active", "Done"};
    private static final int AVAILABLE = 0, LOCKED = 1, BUSY = 2, ACCEPTED = 3, ACTIVE = 4, DONE = 5;

    private record Job(int index, int offset, boolean paper, boolean ready, boolean consumed, String id, String title, String type, int tier, String requester, String contact, String placement, String inspector,
                       String objective, ItemStack icon, List<String> rewards, int status, List<String> notes, String progress) {}

    private int tierFilter, typeFilter, statusFilter, scroll, noteScroll;
    private CompoundTag parsed, drawn;
    private String lastFeedback = "";
    private List<Job> cache = List.of();
    private String selected = "";
    private boolean confirmCancel;
    private Button tierButton, typeButton, statusButton, accept, aside, plan, inspect, cancel;

    CommissionPanel(CommissionSession session, int menuId, Component title, boolean merchant) {
        this.session = session;
        this.menuId = menuId;
        this.title = title;
        this.merchant = merchant;
    }

    private void send(int button) {
        // Never apply a click drawn for a previous notice to a replacement job.
        if (drawn == session.snapshot()) session.request(menuId, button);
    }

    private void act(int button) {
        var job = current();
        if (job != null) send(job.offset() + button);
    }

    void init(int x, int y, Consumer<Button> add) {
        leftPos = x;
        topPos = y;
        tierButton = StationUi.button(Component.empty(), b -> { tierFilter = (tierFilter + 1) % (maxTier() + 1); scroll = 0; sync(); })
            .bounds(leftPos + 8, topPos + 31, 62, 14).tooltip(Tooltip.create(Component.literal("Show one tier of job, or all"))).build();
        typeButton = StationUi.button(Component.empty(), b -> { typeFilter = (typeFilter + 1) % (types().size() + 1); scroll = 0; sync(); })
            .bounds(leftPos + 72, topPos + 31, 92, 14).tooltip(Tooltip.create(Component.literal("Show one kind of job, or all"))).build();
        statusButton = StationUi.button(Component.empty(), b -> { statusFilter = (statusFilter + 1) % STATUS_FILTERS.length; scroll = 0; sync(); })
            .bounds(leftPos + 166, topPos + 31, 76, 14).tooltip(Tooltip.create(Component.literal("Open jobs, locked ones, your active commission or finished work"))).build();
        accept = StationUi.button(Component.literal("Accept"), b -> { var job = current(); if (job != null) send(VillageBoardMenu.ACCEPT + job.index()); })
            .bounds(leftPos + NOTE_X, topPos + 203, 74, 14).primary()
            .tooltip(Tooltip.create(Component.literal("Take the blueprint. Replacing a lost copy voids the old one."))).build();
        aside = StationUi.button(Component.literal("Set aside"), b -> act(VillageBoardMenu.CANCEL_ACCEPTED))
            .bounds(leftPos + NOTE_X + 78, topPos + 203, 74, 14)
            .tooltip(Tooltip.create(Component.literal("Forget the accepted job before its plot is started"))).build();
        plan = StationUi.button(Component.literal("Recover"), b -> act(VillageBoardMenu.PLAN))
            .bounds(leftPos + NOTE_X, topPos + 203, 74, 14)
            .tooltip(Tooltip.create(Component.literal("Return the unfinished blueprint. Your work stays in place."))).build();
        inspect = StationUi.button(Component.literal("Inspect and claim"), b -> act(VillageBoardMenu.INSPECT))
            .bounds(leftPos + 8, topPos + 203, 137, 14).primary()
            .tooltip(Tooltip.create(Component.literal("Check the structure and required work. Trust goes to the listed inspector."))).build();
        cancel = StationUi.button(Component.literal("Cancel job"), b -> {
                if (!confirmCancel) { confirmCancel = true; sync(); return; }
                confirmCancel = false;
                act(VillageBoardMenu.CANCEL_ACTIVE);
            }).bounds(leftPos + NOTE_X + 78, topPos + 203, 74, 14)
            .tooltip(Tooltip.create(Component.literal("Cancel your active commission. Click twice."))).build();
        for (var button : List.of(tierButton, typeButton, statusButton, accept, aside, plan, inspect, cancel)) add.accept(button);
        sync();
    }

    /** The listed jobs, read again only when the server sends a new listing. */
    private List<Job> jobs() {
        if (session.snapshot() == parsed) return cache;
        var out = new ArrayList<Job>();
        var minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return out;
        var list = session.snapshot().getList("Jobs", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag tag = list.getCompound(i);
            out.add(new Job(i, tag.getInt("Offset"), tag.getBoolean("Anchored"), tag.getBoolean("Ready"),
                tag.getBoolean("Consumed"), tag.getString("Id"), tag.getString("Title"), tag.getString("Type"), tag.getInt("Tier"),
                tag.getString("Requester"), tag.getString("Contact"), tag.getString("Placement"), tag.getString("Inspector"), tag.getString("Objective"),
                tag.contains("Icon") ? ItemStack.parseOptional(minecraft.level.registryAccess(), tag.getCompound("Icon")) : ItemStack.EMPTY,
                strings(tag.getList("Rewards", Tag.TAG_STRING)), tag.getInt("Status"), strings(tag.getList("Notes", Tag.TAG_STRING)),
                tag.getString("Progress")));
        }
        parsed = session.snapshot();
        cache = List.copyOf(out);
        return cache;
    }

    private static List<String> strings(ListTag list) {
        var out = new ArrayList<String>();
        for (int i = 0; i < list.size(); i++) out.add(list.getString(i));
        return out;
    }

    private int maxTier() { return jobs().stream().mapToInt(Job::tier).max().orElse(1); }

    private List<String> types() {
        var types = new LinkedHashSet<String>();
        for (var job : jobs()) types.add(job.type());
        return new ArrayList<>(types);
    }

    private boolean shown(Job job) {
        if (tierFilter > 0 && job.tier() != tierFilter) return false;
        var types = types();
        if (typeFilter > 0 && typeFilter <= types.size() && !job.type().equals(types.get(typeFilter - 1))) return false;
        return switch (statusFilter) {
            case 1 -> job.status() == AVAILABLE || job.status() == ACCEPTED;
            case 2 -> job.status() == LOCKED || job.status() == BUSY;
            case 3 -> job.status() == ACTIVE;
            case 4 -> job.status() == DONE;
            default -> true;
        };
    }

    private List<Job> visible() {
        return jobs().stream().filter(this::shown).sorted(Comparator.comparingInt(Job::tier).thenComparingInt(Job::index)).toList();
    }

    private Job current() {
        var shown = visible();
        return shown.stream().filter(job -> job.id().equals(selected)).findFirst().orElse(shown.isEmpty() ? null : shown.getFirst());
    }

    void sync() {
        if (parsed != session.snapshot()) confirmCancel = false;
        String feedback = session.snapshot().getString("Feedback");
        if (!feedback.isEmpty() && !lastFeedback.equals(feedback)) {
            selected = session.snapshot().getString("FeedbackJob");
            noteScroll = 0;
            if (visible().stream().noneMatch(job -> job.id().equals(selected))) {
                tierFilter = typeFilter = statusFilter = 0;
                scroll = Math.max(0, visible().indexOf(current()) - ROWS / 2);
            }
        }
        lastFeedback = feedback;
        if (selected.isEmpty()) {
            var rows = visible();
            for (int i = 0; i < rows.size(); i++) {
                var row = rows.get(i);
                if (row.status() == ACTIVE || row.status() == ACCEPTED) {
                    selected = row.id();
                    scroll = Math.max(0, i - ROWS / 2);
                    break;
                }
            }
        }
        var types = types();
        if (typeFilter > types.size()) typeFilter = 0;
        tierButton.setMessage(Component.literal("Tier: " + (tierFilter == 0 ? "All" : TIERS[Math.min(tierFilter, TIERS.length - 1)])));
        typeButton.setMessage(Component.literal(typeFilter == 0 ? "Kind: All" : types.get(typeFilter - 1)));
        statusButton.setMessage(Component.literal("Show: " + STATUS_FILTERS[statusFilter]));
        scroll = Math.clamp(scroll, 0, Math.max(0, visible().size() - ROWS));
        var job = current();
        if (job != null && !job.id().equals(selected)) { selected = job.id(); confirmCancel = false; }
        int status = job == null ? -1 : job.status();
        boolean problem = !session.snapshot().getString("Problem").isEmpty();
        accept.visible = !problem && (status == AVAILABLE || status == ACCEPTED);
        accept.active = accept.visible && session.available(VillageBoardMenu.ACCEPT + job.index());
        accept.setMessage(Component.literal(status == ACCEPTED ? "Replace lost" : "Accept"));
        aside.visible = !problem && status == ACCEPTED;
        cancel.visible = !problem && status == ACTIVE;
        boolean paper = job != null && job.paper();
        inspect.visible = cancel.visible && (!paper || job.ready());
        inspect.active = job != null && session.available(job.offset() + VillageBoardMenu.INSPECT);
        plan.visible = cancel.visible && !job.consumed();
        plan.active = job != null && session.available(job.offset() + VillageBoardMenu.PLAN);
        plan.setMessage(Component.literal(paper ? "Recover" : "Show plan"));
        plan.setTooltip(Tooltip.create(Component.literal(paper ? "Return the unfinished blueprint. Your work stays in place."
            : "Show plan details in chat.")));
        aside.active = job != null && session.available(job.offset() + VillageBoardMenu.CANCEL_ACCEPTED);
        cancel.active = job != null && session.available(job.offset() + VillageBoardMenu.CANCEL_ACTIVE);
        if (status != ACTIVE) confirmCancel = false;
        cancel.setMessage(Component.literal(confirmCancel ? "Confirm cancel" : "Cancel job").withStyle(confirmCancel ? ChatFormatting.GOLD : ChatFormatting.RESET));
        tierButton.visible = typeButton.visible = statusButton.visible = !problem;
    }

    void tooltips(GuiGraphics g, int mouseX, int mouseY) {
        int x = mouseX - leftPos, y = mouseY - topPos;
        if (session.snapshot().contains("Jobs") && x >= 8 && x < WIDTH - 8 && y >= 16 && y < 26)
            g.renderTooltip(font, font.split(Component.literal(session.snapshot().getString("Village") + "\n"
                + session.snapshot().getString("Standing")), 220), mouseX, mouseY);
        var hovered = rowAt(mouseX, mouseY);
        if (hovered != null && !hovered.notes().isEmpty()) {
            var lines = new ArrayList<Component>();
            lines.add(Component.literal(hovered.title()));
            for (var note : hovered.notes()) lines.add(Component.literal("Needs " + note).withStyle(ChatFormatting.RED));
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
        }
    }

    void draw(GuiGraphics g, int mouseX, int mouseY) {
        if (session.snapshot() != parsed) sync();
        drawn = session.snapshot();
        g.pose().pushPose();
        g.pose().translate(leftPos, topPos, 0);
        StationUi.board(g, 0, 0, WIDTH, HEIGHT);
        labels(g, mouseX, mouseY);
        g.pose().popPose();
    }

    private void labels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, 8, 6, StationUi.PANEL_TEXT, false);
        var problem = session.snapshot().getString("Problem");
        if (!problem.isEmpty()) {
            StationUi.paper(g, 30, 70, WIDTH - 60, 70);
            pin(g, WIDTH / 2, 72);
            int line = 0;
            for (var part : font.split(Component.literal(problem), WIDTH - 72)) g.drawString(font, part, 36, 84 + 10 * line++, StationUi.INK, false);
            if (!merchant) g.drawString(font, "Place it near the village's bell, where its residents gather.", 36, 84 + 10 * ++line, StationUi.MUTED, false);
            return;
        }
        if (!session.snapshot().contains("Jobs")) {
            g.drawString(font, "Reading the notices…", 8, 60, StationUi.PANEL_TEXT, false);
            return;
        }
        String reputation = "Your reputation " + session.snapshot().getInt("Reputation");
        g.drawString(font, reputation, WIDTH - 8 - font.width(reputation), 6, StationUi.WARNING, false);
        String away = session.snapshot().getString("Away");
        StationUi.line(g, font, Component.literal(away.isEmpty()
            ? session.snapshot().getString("Village") + " · " + session.snapshot().getString("Standing") : away),
            8, 17, WIDTH - 16, StationUi.PAPER_LIGHT);
        var shown = visible();
        String count = shown.size() + " / " + jobs().size();
        g.drawString(font, count, WIDTH - 8 - font.width(count), 34, StationUi.PAPER_LIGHT, false);
        for (int row = 0; row < ROWS && scroll + row < shown.size(); row++) drawRow(g, shown.get(scroll + row), row, mouseX - leftPos, mouseY - topPos);
        if (shown.size() > ROWS) {
            int track = ROWS * ROW_H, thumb = Math.max(12, track * ROWS / shown.size());
            int top = (track - thumb) * scroll / Math.max(1, shown.size() - ROWS);
            StationUi.scrollTrack(g, LIST_X + LIST_W + 2, LIST_Y, 3, track, false);
            StationUi.scrollThumb(g, LIST_X + LIST_W + 2, LIST_Y + top, 3, thumb, true, false, false);
        }
        if (shown.isEmpty()) g.drawString(font, "No notices match.", LIST_X + 4, LIST_Y + 6, StationUi.PAPER_LIGHT, false);
        drawNote(g, current());
    }

    private void pin(GuiGraphics g, int x, int y) {
        g.fill(x - 1, y - 1, x + 2, y + 2, PIN);
        g.fill(x, y - 1, x + 1, y, 0xffeeb0a0);
    }

    private void drawRow(GuiGraphics g, Job job, int row, int mouseX, int mouseY) {
        int x = LIST_X, y = LIST_Y + row * ROW_H;
        boolean chosen = job.id().equals(selected);
        boolean hover = mouseX >= x && mouseX < x + LIST_W && mouseY >= y && mouseY < y + ROW_H - 1;
        g.fill(x, y, x + LIST_W, y + ROW_H - 1, chosen ? StationUi.PAPER_LIGHT : hover ? 0xffe4dcc4 : StationUi.PAPER);
        if (chosen) g.fill(x, y, x + 2, y + ROW_H - 1, StationUi.COPPER);
        pin(g, x + LIST_W / 2, y + 1);
        String tier = TIERS[Math.min(job.tier(), TIERS.length - 1)];
        g.drawString(font, tier, x + 4, y + 4, StationUi.MUTED, false);
        String status = STATUS[Math.clamp(job.status(), 0, STATUS.length - 1)];
        if (job.status() == ACTIVE && job.ready()) status = "Built";
        int statusWidth = font.width(status);
        StationUi.line(g, font, Component.literal(job.title()), x + 20, y + 4, LIST_W - 28 - statusWidth, job.status() == DONE ? StationUi.MUTED : StationUi.INK);
        g.drawString(font, status, x + LIST_W - 4 - statusWidth, y + 4, STATUS_COLOR[Math.clamp(job.status(), 0, STATUS_COLOR.length - 1)], false);
    }

    private void drawNote(GuiGraphics g, Job job) {
        StationUi.paper(g, NOTE_X, NOTE_Y, NOTE_W, NOTE_H);
        g.fill(NOTE_X + 2, NOTE_Y + NOTE_H, NOTE_X + NOTE_W + 2, NOTE_Y + NOTE_H + 2, WOOD_DARK);
        pin(g, NOTE_X + NOTE_W / 2, NOTE_Y + 2);
        if (job == null) return;
        var lines = noteLines(job);
        noteScroll = Math.clamp(noteScroll, 0, Math.max(0, lines.size() - noteRows()));
        g.enableScissor(leftPos + NOTE_X, topPos + NOTE_Y + 5, leftPos + NOTE_X + NOTE_W, topPos + NOTE_Y + NOTE_H - 2);
        int y = NOTE_Y + 6;
        if (!job.icon().isEmpty() && noteScroll == 0) g.renderItem(job.icon(), NOTE_X + NOTE_W - 20, NOTE_Y + 5);
        for (int i = noteScroll; i < lines.size() && y < NOTE_Y + NOTE_H - 9; i++, y += 10) {
            var line = lines.get(i);
            g.drawString(font, line.text(), NOTE_X + 5, y, line.color(), false);
        }
        g.disableScissor();
        if (lines.size() > noteRows()) g.drawString(font, "⇕", NOTE_X + NOTE_W - 9, NOTE_Y + NOTE_H - 10, StationUi.MUTED, false);
    }

    private int noteRows() { return (NOTE_H - 8) / 10; }

    private record NoteLine(FormattedCharSequence text, int color) {}

    private List<NoteLine> noteLines(Job job) {
        var out = new ArrayList<NoteLine>();
        int width = NOTE_W - 10;
        String feedback = job.id().equals(session.snapshot().getString("FeedbackJob"))
            ? session.snapshot().getString("Feedback") : "";
        // A workshop receipt already names the job and the earned tier. Give the reward those extra rows.
        int heading = feedback.indexOf('\n');
        if (job.status() == DONE && heading > 0) {
            add(out, Component.literal(feedback.substring(0, heading)).withStyle(ChatFormatting.BOLD), width - 18, StationUi.INK);
            add(out, Component.literal(feedback.substring(heading + 1)), width, STATUS_COLOR[AVAILABLE]);
            return out;
        }
        add(out, Component.literal(job.title()).withStyle(ChatFormatting.BOLD), width - 18, StationUi.INK);
        add(out, Component.literal("Tier " + TIERS[Math.min(job.tier(), TIERS.length - 1)] + " · " + job.type() + " · "
            + STATUS[Math.clamp(job.status(), 0, STATUS.length - 1)]), width - 18, STATUS_COLOR[Math.clamp(job.status(), 0, STATUS_COLOR.length - 1)]);
        if (!feedback.isEmpty()) {
            add(out, Component.literal(feedback), width, job.status() == DONE ? STATUS_COLOR[AVAILABLE] : STATUS_COLOR[LOCKED]);
            if (job.status() == DONE) return out;
        }
        if (!job.inspector().isEmpty()) {
            if (inspect.active && job.ready())
                add(out, Component.literal("Built · ready for inspection"), width, STATUS_COLOR[AVAILABLE]);
            add(out, Component.literal(job.inspector()), width, STATUS_COLOR[ACCEPTED]);
        } else if (!job.placement().isEmpty()) add(out, Component.literal(job.placement()), width, STATUS_COLOR[ACCEPTED]);
        else {
            add(out, Component.literal("Requested by: " + job.requester()), width, StationUi.MUTED);
            if (!job.contact().isEmpty()) add(out, Component.literal("Contact: " + job.contact()), width, StationUi.MUTED);
        }
        boolean ready = job.status() == ACTIVE && job.ready();
        if (ready) add(out, Component.literal(job.progress()), width, STATUS_COLOR[ACTIVE]);
        add(out, Component.literal(job.objective()), width, StationUi.INK);
        if (!job.notes().isEmpty()) {
            add(out, Component.literal(job.status() == BUSY ? "Waiting on:" : "Needs:"), width, STATUS_COLOR[job.status() == BUSY ? BUSY : LOCKED]);
            for (var note : job.notes()) add(out, Component.literal("• " + note), width, STATUS_COLOR[job.status() == BUSY ? BUSY : LOCKED]);
        }
        if (job.status() == ACCEPTED)
            add(out, Component.literal(job.placement().isEmpty()
                ? "Hold your blueprint and face into the plot. Use it on the ground corner near your contact."
                : "Face into the plot. Use your blueprint on the ground corner."), width, STATUS_COLOR[ACCEPTED]);
        if (!ready && !job.progress().isEmpty()) add(out, Component.literal(job.progress()), width, STATUS_COLOR[ACTIVE]);
        add(out, Component.literal(job.status() == DONE ? "Paid:" : "Pays:"), width, StationUi.MUTED);
        for (var reward : job.rewards()) add(out, Component.literal("• " + reward), width, StationUi.INK);
        return out;
    }

    private void add(List<NoteLine> out, Component text, int width, int color) {
        for (var part : font.split(text, width)) out.add(new NoteLine(part, color));
    }

    private Job rowAt(double mouseX, double mouseY) {
        int x = (int) mouseX - leftPos - LIST_X, y = (int) mouseY - topPos - LIST_Y;
        if (x < 0 || x >= LIST_W || y < 0 || y >= ROWS * ROW_H) return null;
        int index = scroll + y / ROW_H;
        var shown = visible();
        return index < shown.size() ? shown.get(index) : null;
    }

    boolean mouseClicked(double mouseX, double mouseY, int button) {
        var job = rowAt(mouseX, mouseY);
        if (job != null && button == 0) {
            if (!job.id().equals(selected)) { selected = job.id(); noteScroll = 0; confirmCancel = false; sync(); }
            return true;
        }
        return false;
    }

    boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int x = (int) mouseX - leftPos, y = (int) mouseY - topPos;
        if (x >= NOTE_X && x < NOTE_X + NOTE_W && y >= NOTE_Y && y < NOTE_Y + NOTE_H) {
            noteScroll = Math.max(0, noteScroll - (int) Math.signum(scrollY));
            return true;
        }
        if (x >= LIST_X && x < LIST_X + LIST_W + 6 && y >= LIST_Y && y < LIST_Y + ROWS * ROW_H) {
            scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0, Math.max(0, visible().size() - ROWS));
            return true;
        }
        return false;
    }
}
