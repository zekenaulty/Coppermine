package dev.zythis.coppermine.client;

import dev.zythis.coppermine.ConduitDomain;
import dev.zythis.coppermine.ConduitMenu;
import dev.zythis.coppermine.ConduitPort;
import dev.zythis.coppermine.ConduitStagePanel.*;
import dev.zythis.coppermine.client.ConduitScreen.IconButton;
import java.util.function.UnaryOperator;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** Reuses the sample palette area. All hardware, receipts and measurements come from this menu's server. */
final class ConduitStageControls {
    private static long nextRequest;
    private final ConduitMenu menu;
    private final int x, y;
    private final Runnable redraw;
    private final IconButton toggle, prev, color, next, fitted, measure, add, remove, confirm, reload;
    private final IconButton[] controls;
    private boolean open;
    private int face, tab, channel;
    private long pending;
    private Step action;
    private Reply answer;
    private Component heading = Component.empty(), info = Component.empty(), hint = Component.empty();

    ConduitStageControls(ConduitMenu menu, int x, int y, UnaryOperator<IconButton> register, Runnable redraw) {
        this.menu = menu;
        this.x = x;
        this.y = y;
        this.redraw = redraw;
        toggle = register.apply(new IconButton(x+8, y+3, 48, 18, null, b -> {
            if (open) close();
            else {
                face = menu.face;
                tab = menu.tab;
                open = true;
                select(menu.domain() == ConduitDomain.ENERGY ? -1 : menu.port().extractChannel);
            }
            redraw.run();
        }));
        prev = button(register, 8, 158, 20, () -> select((channel + 15) & 15));
        color = register.apply(new IconButton(x+30, y+158, 90, 18, ConduitIcons.Icon.ITEM,
                b -> select((channel + 1) & 15)));
        next = button(register, 122, 158, 20, () -> select((channel + 1) & 15));
        fitted = button(register, 144, 158, 65, this::nextFitted);
        measure = button(register, 211, 158, 81, () -> send(Step.MEASURE));
        add = button(register, 8, 213, 55, () -> send(Step.INSTALL));
        remove = button(register, 65, 213, 58, () -> send(Step.RECOVER));
        confirm = button(register, 125, 213, 67, () -> send(Step.CONFIRM));
        reload = button(register, 194, 213, 60, () -> send(Step.LOOK));
        controls = new IconButton[]{prev, color, next, fitted, measure, add, remove, confirm, reload};
        for (var widget : controls) widget.visible = false;
    }

    private IconButton button(UnaryOperator<IconButton> register, int dx, int dy, int width, Runnable run) {
        return register.apply(new IconButton(x+dx, y+dy, width, 18, null, b -> run.run()));
    }

    void fit(boolean compact) { toggle.setX(x + (compact ? 62 : 8)); }
    boolean open() { return open; }

    void close() {
        if (!open) return;
        open = false;
        send(Step.BACK);
    }

    private void select(int index) {
        channel = index;
        send(Step.LOOK);
    }

    private void nextFitted() {
        if (answer == null || channel < 0) return;
        for (int i = 1; i <= 16; i++) {
            int candidate = (channel + i) & 15;
            if ((answer.fittedMask() & (1 << candidate)) != 0) {
                select(candidate);
                return;
            }
        }
    }

    private void send(Step step) {
        var token = step == Step.CONFIRM && answer != null ? answer.token() : null;
        if (step == Step.CONFIRM && token == null) return;
        pending = ++nextRequest;
        action = step;
        answer = null;
        if (open) describe();
        for (var widget : controls) widget.active = false;
        PacketDistributor.sendToServer(new Request(menu.containerId, pending, face, tab, channel, step, token));
    }

    void refresh() {
        boolean allowed = menu.blockFace == -1 && menu.domain() != ConduitDomain.REDSTONE;
        if (open && (!allowed || face != menu.face || tab != menu.tab)) close();
        toggle.visible = allowed;
        toggle.state(open ? "Back" : "Stages", open ? "Back to the port map" : "Mill Gear Stages",
                open ? "Discard any preview. Installed parts stay on this arm."
                        : "Check actual delivery, preview one item upgrade or return an installed stage.", open);
        for (var widget : controls) widget.visible = open;
        if (!open) return;
        var latest = menu.panel.received();
        if (latest != null && latest != answer && latest.serial() == pending && latest.menuId() == menu.containerId) {
            answer = latest;
            describe();
        }
        boolean ready = answer != null && answer.state() != State.SAMPLING;
        // The server consumes the selection on every confirmation, including a refused one.
        boolean chosen = ready && action != Step.CONFIRM && switch (answer.state()) {
            case VIEW, MEASURED, UNKNOWN, NO_SPACE, MISSING_STAGE, UNCHANGED, UNAVAILABLE -> true;
            default -> false;
        };
        boolean item = menu.domain() == ConduitDomain.ITEM;
        boolean paid = ready && answer.state() == State.READY && answer.token() != null;
        boolean install = action == Step.INSTALL;
        prev.active = color.active = next.active = channel >= 0;
        prev.state("<", "Previous colour", "Select a different key on this arm.", false);
        next.state(">", "Next colour", "Select a different key on this arm.", false);
        color.swatch = channel;
        color.state(channel < 0 ? "FE" : ConduitPort.channelName(channel),
                channel < 0 ? "Uncoloured energy" : "Colour " + (channel + 1) + " · " + ConduitPort.channelName(channel),
                "This selects a hardware key. Route settings stay unchanged.", true);
        fitted.active = ready && channel >= 0 && answer.fittedMask() != 0;
        fitted.state("Fitted", "Next fitted colour", "Find paid stages even after deleting a rule or changing its colour.", false);
        measure.active = ready && item && answer.state() != State.DENIED && answer.state() != State.INELIGIBLE;
        measure.state("Measure", "Measure this arm", "Watch actual transfers for 20 ticks. Empty, refused and paused pulls can all move zero.", false);
        add.active = chosen && item && answer.source() == Source.MAXIMUM && answer.installed() < 4;
        remove.active = chosen && answer.installed() > 0;
        add.state("Fit +1", "Preview one installation", "Costs one plain Mill Gear Stage. Only maximum item speed can use the extra stack.", paid && install);
        remove.state("Take 1", "Preview one return", "Requires space for one plain Mill Gear Stage. Dormant stages can be returned.", paid && !install);
        confirm.active = paid;
        confirm.state("Confirm", paid ? (install ? "Spend one Mill Gear Stage" : "Return one Mill Gear Stage")
                        + " · " + heading.getString() : "Confirm preview",
                paid ? "Use this preview once. The server checks access and inventory again." : "Preview an installation or return first.", paid);
        reload.active = true;
    }

    // The panel clips long item names. Keep the complete reading available on focus and hover.
    private void describe() {
        String heading = ConduitScreen.FACES[face] + " · " + menu.domain().label()
                + (channel < 0 ? "" : " " + (channel + 1));
        String info = "Checking this arm…", hint = "";
        if (answer != null) {
            boolean valid = answer.state() != State.DENIED && answer.state() != State.STALE
                    && answer.state() != State.INELIGIBLE;
            if (valid) heading += "   ·   " + answer.installed() + " fitted";
            info = switch (answer.state()) {
                case VIEW -> switch (answer.source()) {
                    case NO_RULE -> "No extraction rule on this key.";
                    case IDLE -> "Paused or no usable source.";
                    case SIGNAL_UNKNOWN -> "Control signal unknown.";
                    case UNMEASURED -> "Cannot verify this source.";
                    case BASE -> tab == 0 ? "No usable rule at the 256/s setting." : "Base rate only. No upgrade offered.";
                    case MAXIMUM -> "Maximum setting. Demand unknown.";
                };
                case UNKNOWN -> "No complete reading. Check the source.";
                case SAMPLING -> "Watching the next 20 ticks…";
                case MEASURED -> {
                    var s = answer.sample();
                    yield s.ticks() + " ticks · " + s.color() + " this colour · " + s.arm() + " whole arm";
                }
                case READY -> action == Step.INSTALL ? "Spend 1 Mill Gear Stage to fit it here?"
                        : "Take 1 Mill Gear Stage into inventory?";
                case INSTALLED -> "Fitted 1 Mill Gear Stage. Measure again.";
                case RETURNED -> "Returned 1 Mill Gear Stage to inventory.";
                case NO_SPACE -> "No room. The fitted stage stays here.";
                case MISSING_STAGE -> "Need 1 plain Mill Gear Stage in inventory.";
                case STALE -> "View expired or changed. Refresh first.";
                case DENIED -> "No access. Check the arm and its source.";
                case INELIGIBLE -> "Moving conduits cannot hold stages.";
                case UNAVAILABLE -> "Source unavailable. Check the settings.";
                case UNCHANGED -> "No change available. Refresh this arm.";
            };
            if (answer.state() == State.MEASURED) {
                var s = answer.sample();
                if (s.product() != null) {
                    String product = s.product().getDescription().getString();
                    hint = s.split() ? "Try a free colour split · " + s.waiting() + " waiting " + product
                            : product + " · arm sent " + s.shipped() + " · " + s.waiting() + " in group";
                } else {
                    hint = s.full() + " full pulls · " + s.deferred() + " deferred · demand unknown";
                }
            } else if (answer.state() == State.READY)
                hint = "Inventory checked. Confirm within 200 ticks.";
            else if (answer.state() == State.VIEW && answer.source() == Source.MAXIMUM)
                hint = "Measure first. One stage adds up to 64 per pull.";
            else if (answer.state() == State.VIEW && answer.source() == Source.BASE && tab == 0)
                hint = "Check the rule, face and signal before fitting.";
            else if (action == Step.CONFIRM && valid)
                hint = "Refresh before another preview.";
            else if (valid && answer.installed() > 0)
                hint = "Take 1 previews a return, even when idle.";
        }
        this.heading = Component.literal(heading);
        this.info = Component.literal(info);
        this.hint = Component.literal(hint);
        reload.state("Refresh", "Refresh this key\n" + heading + "\n" + info + (hint.isEmpty() ? "" : "\n" + hint),
                "Discard the preview and read the installed count again.", false);
    }

    void render(GuiGraphics g, Font font) {
        if (!open) return;
        StationUi.panel(g, x+8, y+178, 284, 33);
        StationUi.line(g, font, heading, x+14, y+181, 272, StationUi.PANEL_TEXT);
        StationUi.line(g, font, info, x+14, y+191, 272, StationUi.PANEL_TEXT);
        StationUi.line(g, font, hint, x+14, y+201, 272, StationUi.PANEL_TEXT);
    }
}
