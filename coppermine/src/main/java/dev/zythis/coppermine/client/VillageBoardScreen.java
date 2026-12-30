package dev.zythis.coppermine.client;

import dev.zythis.coppermine.VillageBoardContent;
import dev.zythis.coppermine.VillageBoardMenu;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/**
 * The village noticeboard (#258): pinned notices on the left, the chosen notice on the right. It filters by tier, type
 * and status and draws what the server listed; every action goes back to the server.
 */
@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class VillageBoardScreen extends AbstractContainerScreen<VillageBoardMenu> {
    private static final int WOOD_DARK = 0xff3b2817, PIN = 0xffb84f3e;
    private static final int LIST_X = 8, LIST_Y = 50, LIST_W = 140, ROW_H = 15, ROWS = 10;
    private static final int NOTE_X = 156, NOTE_Y = 50, NOTE_W = 152, NOTE_H = ROWS * ROW_H;
    private static final String[] STATUS = {"Open", "Locked", "Waiting", "Accepted", "Active", "Done"};
    private static final int[] STATUS_COLOR = {0xff2f6b4f, 0xff8a3b2e, 0xff8a6a2e, 0xff2f5f7a, 0xffa35a26, 0xff6a6458};
    private static final String[] TIERS = {"", "I", "II", "III", "IV", "V", "VI", "VII"};
    /** Status filters: what each shows, as a set of status numbers. */
    private static final String[] STATUS_FILTERS = {"All", "Open", "Locked", "Active", "Done"};
    private static final int AVAILABLE = 0, LOCKED = 1, BUSY = 2, ACCEPTED = 3, ACTIVE = 4, DONE = 5;

    private record Job(int index, String id, String title, String type, int tier, String requester, String contact, String placement,
                       String objective, ItemStack icon, List<String> rewards, int status, List<String> notes, String progress) {}

    private int tierFilter, typeFilter, statusFilter, scroll, noteScroll;
    private CompoundTag parsed;
    private List<Job> cache = List.of();
    private String selected = "";
    private boolean confirmCancel;
    private Button tierButton, typeButton, statusButton, accept, aside, plan, cancel;

    public VillageBoardScreen(VillageBoardMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 316;
        imageHeight = 222;
    }

    @SubscribeEvent public static void screens(RegisterMenuScreensEvent event) {
        event.register(VillageBoardContent.MENU.get(), VillageBoardScreen::new);
    }

    private void send(int button) {
        if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    @Override protected void init() {
        super.init();
        tierButton = addRenderableWidget(StationUi.button(Component.empty(), b -> { tierFilter = (tierFilter + 1) % (maxTier() + 1); scroll = 0; sync(); })
            .bounds(leftPos + 8, topPos + 31, 62, 14).tooltip(Tooltip.create(Component.literal("Show one tier of job, or all"))).build());
        typeButton = addRenderableWidget(StationUi.button(Component.empty(), b -> { typeFilter = (typeFilter + 1) % (types().size() + 1); scroll = 0; sync(); })
            .bounds(leftPos + 72, topPos + 31, 92, 14).tooltip(Tooltip.create(Component.literal("Show one kind of job, or all"))).build());
        statusButton = addRenderableWidget(StationUi.button(Component.empty(), b -> { statusFilter = (statusFilter + 1) % STATUS_FILTERS.length; scroll = 0; sync(); })
            .bounds(leftPos + 166, topPos + 31, 76, 14).tooltip(Tooltip.create(Component.literal("Open jobs, locked ones, your active commission or finished work"))).build());
        accept = addRenderableWidget(StationUi.button(Component.literal("Accept"), b -> { var job = current(); if (job != null) send(VillageBoardMenu.ACCEPT + job.index()); })
            .bounds(leftPos + NOTE_X, topPos + 203, 74, 14).primary()
            .tooltip(Tooltip.create(Component.literal("Take the blueprint. Replacing a lost copy voids the old one."))).build());
        aside = addRenderableWidget(StationUi.button(Component.literal("Set aside"), b -> send(VillageBoardMenu.CANCEL_ACCEPTED))
            .bounds(leftPos + NOTE_X + 78, topPos + 203, 74, 14)
            .tooltip(Tooltip.create(Component.literal("Forget the accepted job before its plot is started"))).build());
        plan = addRenderableWidget(StationUi.button(Component.literal("Recover"), b -> send(VillageBoardMenu.PLAN))
            .bounds(leftPos + NOTE_X, topPos + 203, 74, 14)
            .tooltip(Tooltip.create(Component.literal("Return the unfinished blueprint. Your work stays in place."))).build());
        cancel = addRenderableWidget(StationUi.button(Component.literal("Cancel job"), b -> {
                if (!confirmCancel) { confirmCancel = true; sync(); return; }
                confirmCancel = false;
                send(VillageBoardMenu.CANCEL_ACTIVE);
            }).bounds(leftPos + NOTE_X + 78, topPos + 203, 74, 14)
            .tooltip(Tooltip.create(Component.literal("Cancel your active commission. Click twice."))).build());
        sync();
    }

    /** The listed jobs, read again only when the server sends a new listing. */
    private List<Job> jobs() {
        if (menu.snapshot == parsed) return cache;
        var out = new ArrayList<Job>();
        if (minecraft == null || minecraft.level == null) return out;
        var list = menu.snapshot.getList("Jobs", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag tag = list.getCompound(i);
            out.add(new Job(i, tag.getString("Id"), tag.getString("Title"), tag.getString("Type"), tag.getInt("Tier"),
                tag.getString("Requester"), tag.getString("Contact"), tag.getString("Placement"), tag.getString("Objective"),
                tag.contains("Icon") ? ItemStack.parseOptional(minecraft.level.registryAccess(), tag.getCompound("Icon")) : ItemStack.EMPTY,
                strings(tag.getList("Rewards", Tag.TAG_STRING)), tag.getInt("Status"), strings(tag.getList("Notes", Tag.TAG_STRING)),
                tag.getString("Progress")));
        }
        parsed = menu.snapshot;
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

    private void sync() {
        var types = types();
        if (typeFilter > types.size()) typeFilter = 0;
        tierButton.setMessage(Component.literal("Tier: " + (tierFilter == 0 ? "All" : TIERS[Math.min(tierFilter, TIERS.length - 1)])));
        typeButton.setMessage(Component.literal(typeFilter == 0 ? "Kind: All" : types.get(typeFilter - 1)));
        statusButton.setMessage(Component.literal("Show: " + STATUS_FILTERS[statusFilter]));
        scroll = Math.clamp(scroll, 0, Math.max(0, visible().size() - ROWS));
        var job = current();
        if (job != null) selected = job.id();
        int status = job == null ? -1 : job.status();
        boolean problem = !menu.snapshot.getString("Problem").isEmpty();
        accept.visible = !problem && (status == AVAILABLE || status == ACCEPTED);
        accept.setMessage(Component.literal(status == ACCEPTED ? "Replace lost" : "Accept"));
        aside.visible = !problem && status == ACCEPTED;
        plan.visible = cancel.visible = !problem && status == ACTIVE;
        boolean ready = menu.snapshot.getBoolean("Ready");
        plan.setMessage(Component.literal(ready ? "Inspect" : menu.snapshot.getBoolean("Anchored") ? "Recover" : "Show plan"));
        plan.setTooltip(Tooltip.create(Component.literal(ready ? VillageBoardMenu.INSPECT_HINT
            : "Return the unfinished blueprint. Your work stays in place.")));
        plan.active = !menu.snapshot.getBoolean("Consumed") || ready;
        if (status != ACTIVE) confirmCancel = false;
        cancel.setMessage(Component.literal(confirmCancel ? "Confirm cancel" : "Cancel job").withStyle(confirmCancel ? ChatFormatting.GOLD : ChatFormatting.RESET));
        tierButton.visible = typeButton.visible = statusButton.visible = !problem;
    }

    @Override protected void containerTick() {
        super.containerTick();
        sync();
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        renderTooltip(g, mouseX, mouseY);
        int x = mouseX - leftPos, y = mouseY - topPos;
        if (menu.snapshot.contains("Jobs") && x >= 8 && x < imageWidth - 8 && y >= 16 && y < 26)
            g.renderTooltip(font, font.split(Component.literal(menu.snapshot.getString("Village") + "\n"
                + menu.snapshot.getString("Standing")), 220), mouseX, mouseY);
        var hovered = rowAt(mouseX, mouseY);
        if (hovered != null && !hovered.notes().isEmpty()) {
            var lines = new ArrayList<Component>();
            lines.add(Component.literal(hovered.title()));
            for (var note : hovered.notes()) lines.add(Component.literal("Needs " + note).withStyle(ChatFormatting.RED));
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
        }
    }

    @Override protected void renderBg(GuiGraphics g, float delta, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        StationUi.board(g, x, y, imageWidth, imageHeight);
    }

    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, 8, 6, StationUi.PANEL_TEXT, false);
        var problem = menu.snapshot.getString("Problem");
        if (!problem.isEmpty()) {
            StationUi.paper(g, 30, 70, imageWidth - 60, 70);
            pin(g, imageWidth / 2, 72);
            int line = 0;
            for (var part : font.split(Component.literal(problem), imageWidth - 72)) g.drawString(font, part, 36, 84 + 10 * line++, StationUi.INK, false);
            g.drawString(font, "Place it near the village's bell, where its residents gather.", 36, 84 + 10 * ++line, StationUi.MUTED, false);
            return;
        }
        if (!menu.snapshot.contains("Jobs")) {
            g.drawString(font, "Reading the notices…", 8, 60, StationUi.PANEL_TEXT, false);
            return;
        }
        String reputation = "Your reputation " + menu.snapshot.getInt("Reputation");
        g.drawString(font, reputation, imageWidth - 8 - font.width(reputation), 6, StationUi.WARNING, false);
        StationUi.line(g, font, Component.literal(menu.snapshot.getString("Village") + " · " + menu.snapshot.getString("Standing")),
            8, 17, imageWidth - 16, StationUi.PAPER_LIGHT);
        var shown = visible();
        String count = shown.size() + " / " + jobs().size();
        g.drawString(font, count, imageWidth - 8 - font.width(count), 34, StationUi.PAPER_LIGHT, false);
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
        add(out, Component.literal(job.title()).withStyle(ChatFormatting.BOLD), width - 18, StationUi.INK);
        add(out, Component.literal("Tier " + TIERS[Math.min(job.tier(), TIERS.length - 1)] + " · " + job.type() + " · "
            + STATUS[Math.clamp(job.status(), 0, STATUS.length - 1)]), width - 18, STATUS_COLOR[Math.clamp(job.status(), 0, STATUS_COLOR.length - 1)]);
        if (!job.placement().isEmpty()) add(out, Component.literal(job.placement()), width, STATUS_COLOR[ACCEPTED]);
        else {
            add(out, Component.literal("Requested by: " + job.requester()), width, StationUi.MUTED);
            if (!job.contact().isEmpty()) add(out, Component.literal("Contact: " + job.contact()), width, StationUi.MUTED);
        }
        boolean ready = job.status() == ACTIVE && menu.snapshot.getBoolean("Ready");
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

    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        var job = rowAt(mouseX, mouseY);
        if (job != null && button == 0) {
            if (!job.id().equals(selected)) { selected = job.id(); noteScroll = 0; confirmCancel = false; sync(); }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int x = (int) mouseX - leftPos, y = (int) mouseY - topPos;
        if (x >= NOTE_X && x < NOTE_X + NOTE_W && y >= NOTE_Y && y < NOTE_Y + NOTE_H) {
            noteScroll = Math.max(0, noteScroll - (int) Math.signum(scrollY));
            return true;
        }
        if (x >= LIST_X && x < LIST_X + LIST_W + 6 && y >= LIST_Y && y < LIST_Y + ROWS * ROW_H) {
            scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0, Math.max(0, visible().size() - ROWS));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}
