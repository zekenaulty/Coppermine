package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;

/**
 * One conduit's ports, a face and a domain at a time. Settings live on the block entity, which updates the
 * client; the menu only remembers which face, domain, filter and sample slot are showing. The player's
 * inventory is a palette: clicking an item copies it into the selected filter slot and takes nothing.
 */
public final class ConduitMenu extends AbstractContainerMenu {
    public static final int PALETTE_X = 69, PALETTE_Y = 158;
    /** Button ids for {@link #clickMenuButton}. Faces are 0-5 and domains 10-13; slots 100-108 select, 110-118 clear. */
    public static final int INSERT = 20, EXTRACT = 21, INSERT_CHANNEL = 22, EXTRACT_CHANNEL = 23, CONTROL = 24, SIGNAL = 25,
            PRIORITY_DOWN = 26, PRIORITY_UP = 27, ROUND_ROBIN = 30, SELF_FEED = 31, SPEED = 32, INVERT = 33, STRONG = 34,
            FILTER_SIDE = 35, DENY = 36, COMPONENTS = 37, LIMIT = 38, CLEAR = 39, LESS = 40, MORE = 41, MUCH_LESS = 42,
            MUCH_MORE = 43, FACE = 44, INSERT_CHANNEL_BACK = 45, EXTRACT_CHANNEL_BACK = 46, SIGNAL_BACK = 47,
            NETWORK_VIEW = 48, CONFIGURE = 49, TARGET = 50, NEXT_RULE = 56, PREVIOUS_RULE = 57, SHAFT = 58, SHAFT_PAIR = 59,
            /** Copy with a {@link ConduitClipboard.Scope} (60-63), and paste (64) (#231). */
            COPY = 60, PASTE = 64, FIT = 65, REMOVE = 66;

    public static final int PRECISION_MODE = 67, AMOUNT_DOWN = 68, AMOUNT_UP = 69, BATCH_WAIT = 70,
            BATCH_CAP = 71, BATCH_PULSE = 72, RATIO_DOWN = 73, RATIO_UP = 74, EDIT_INSERT = 75, EDIT_EXTRACT = 76;

    public final BlockPos pos;
    public final CopperlineConduitEntity conduit;
    final ConduitStageSession stages = new ConduitStageSession(this);
    public int blockFace = -1, rule;
    public int face, tab, filterSide, selected;
    /** Client presentation only. The compact port map shares the sample palette area. */
    public boolean showPalette = true;
    private final Inventory inventory;
    private int status, message, remaining;

    public boolean precisionAvailable() {
        return conduit != null && domain() == ConduitDomain.ITEM && !conduit.fitted(side());
    }

    public boolean precisionBusy() { return precisionRemaining() > 0; }

    public int precisionRemaining() {
        if (!precisionAvailable()) return 0;
        if (inventory.player.level().isClientSide) return remaining;
        var p = port();
        return p.order == null ? 0 : p.order.remaining();
    }

    private int precisionMessage() {
        if (!precisionAvailable()) return 0;
        var p = port();
        if (p.order == null) return 0;
        if (!p.extract || conduit.isSideClosed(side())) return ConduitOrder.Status.values().length;
        return p.order.status.ordinal();
    }

    public String precisionStatus() {
        if (!precisionAvailable() || port().order == null) return "";
        int id = inventory.player.level().isClientSide ? message : precisionMessage();
        var statuses = ConduitOrder.Status.values();
        return id >= statuses.length ? "Paused" : statuses[id].text;
    }

    public String fittingStatus() {
        return ConduitWorld.Status.values()[status].message;
    }

    public ConduitMenu(int id, Inventory inv, RegistryFriendlyByteBuf b) {
        this(id, inv, b.readBlockPos(), b.readByte());
    }

    private ConduitMenu(int id, Inventory inv, BlockPos p, int face) {
        super(ConduitContent.MENU.get(), id);
        pos = p;
        inventory = inv;
        this.face = Math.floorMod(face, 6);
        conduit = inv.player.level().getBlockEntity(p) instanceof CopperlineConduitEntity c ? c : null;
        selectFittingFilter();
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++) palette(inv, 9 + row * 9 + col, PALETTE_X + col * 18, PALETTE_Y + row * 18);
        for (int col = 0; col < 9; col++) palette(inv, col, PALETTE_X + col * 18, PALETTE_Y + 58);
        addDataSlot(new DataSlot() { public int get() { return ConduitMenu.this.face; } public void set(int n) { ConduitMenu.this.face = n; } });
        addDataSlot(new DataSlot() { public int get() { return tab; } public void set(int n) { tab = n; } });
        addDataSlot(new DataSlot() { public int get() { return filterSide; } public void set(int n) { filterSide = n; } });
        addDataSlot(new DataSlot() { public int get() { return blockFace; } public void set(int n) { blockFace = n; } });
        addDataSlot(new DataSlot() { public int get() { return rule; } public void set(int n) { rule = n; } });
        addDataSlot(new DataSlot() {
            public int get() {
                var fitting = conduit == null ? null : conduit.fittings.get(side());
                return fitting == null ? 0 : fitting.status.ordinal();
            }
            public void set(int n) { status = n; }
        });
        addDataSlot(new DataSlot() { public int get() { return selected; } public void set(int n) { selected = n; } });
        addDataSlot(new DataSlot() { public int get() { return precisionMessage(); } public void set(int n) { message = n; } });
        addDataSlot(new DataSlot() { public int get() { return precisionRemaining(); } public void set(int n) { remaining = n; } });
    }

    public static void open(ServerPlayer sp, CopperlineConduitEntity ce, Direction side) {
        var at = ce.getBlockPos();
        sp.openMenu(new SimpleMenuProvider((id, inv, p) -> new ConduitMenu(id, inv, at, side.ordinal()),
                Component.translatable("block.coppermine.copperline_conduit")), b -> {
            b.writeBlockPos(at);
            b.writeByte(side.ordinal());
        });
    }

    private void palette(Inventory inv, int i, int x, int y) {
        addSlot(new Slot(inv, i, x, y) {
            @Override public boolean isActive() { return showPalette; }
            @Override public boolean mayPickup(Player p) { return false; }
            @Override public boolean mayPlace(ItemStack s) { return false; }
        });
    }

    public Direction side() {
        return Direction.values()[Math.floorMod(face, 6)];
    }

    public ConduitDomain domain() {
        return CopperlineConduitEntity.PORTS[Math.floorMod(tab, CopperlineConduitEntity.PORTS.length)];
    }

    public ConduitPort port() {
        return blockFace < 0 ? conduit.port(domain(), side()) :
                conduit.rule(domain(), side(), Direction.values()[blockFace], rule);
    }

    public boolean hasTarget() {
        if (domain() == ConduitDomain.ITEM && conduit.fitted(side())) return false;
        var level = inventory.player.level();
        var at = pos.relative(side());
        return level.hasChunkAt(at) && !level.isEmptyBlock(at) && !(level.getBlockState(at).getBlock() instanceof CopperlineConduitBlock);
    }

    private boolean canConfigure(ServerPlayer player) {
        return hasTarget() && Copperline.canUse(player, pos.relative(side()), InteractionHand.MAIN_HAND);
    }

    private void selectFittingFilter() {
        if (conduit != null && domain() == ConduitDomain.ITEM && conduit.fitted(side()))
            filterSide = conduit.nozzle(side()) ? 0 : 1;
    }

    private void selectRule() {
        rule = selected = 0;
        if (blockFace < 0) return;
        for (var p : conduit.routes(domain(), side())) {
            if (p.target.ordinal() == blockFace && p.active()) {
                rule = p.rule;
                return;
            }
        }
    }

    public ConduitFilter filter() {
        var p = port();
        return filterSide == 0 ? p.insertFilter : p.extractFilter;
    }

    /**
     * Copies this conduit's settings onto the held Omni-Tool, or pastes the tool's onto this conduit (#231). Anyone
     * who may use the conduit may do either. A face's block-face rules paste only where the player may use the block
     * beside it, as in this screen.
     */
    private boolean clipboard(Player p, int id) {
        if (p != inventory.player || p.containerMenu != this || !stillValid(p) || !(p instanceof ServerPlayer sp)
                || !Copperline.canUse(sp, pos, InteractionHand.MAIN_HAND)) return false;
        var tool = ConduitClipboard.tool(sp);
        if (tool.isEmpty()) {
            sp.displayClientMessage(Component.literal("Hold an Omni-Tool to copy or paste conduit settings."), true);
            return false;
        }
        var registries = sp.registryAccess();
        if (id < PASTE) {
            var clip = ConduitClipboard.copy(conduit, ConduitClipboard.Scope.values()[id - COPY], side(), domain(), registries);
            tool.set(ToolmakingContent.CONDUIT_CLIP.get(), clip);
            sp.displayClientMessage(Component.literal("Copied " + ConduitClipboard.describe(clip) + " onto your Omni-Tool."), true);
            return true;
        }
        var clip = ConduitClipboard.clip(tool);
        if (clip == null) {
            sp.displayClientMessage(Component.literal("This Omni-Tool has no conduit settings. Copy some first."), true);
            return false;
        }
        var level = sp.level();
        var result = ConduitClipboard.paste(conduit, clip, side(), face -> {
            var at = pos.relative(face);
            return level.hasChunkAt(at) && !level.isEmptyBlock(at) && !(level.getBlockState(at).getBlock() instanceof CopperlineConduitBlock)
                && Copperline.canUse(sp, at, InteractionHand.MAIN_HAND);
        }, registries, true);
        String where = ConduitClipboard.target(clip, side());
        String skipped = result.skippedRules() == 0 ? "" : " Left out " + result.skippedRules()
            + " block-face rule" + (result.skippedRules() == 1 ? "" : "s") + ": no block beside it you may use.";
        sp.displayClientMessage(Component.literal(result.changed() == 0
            ? "Nothing to change: " + where + " already matches." + skipped
            : "Pasted " + ConduitClipboard.describe(clip) + " onto " + where + "." + skipped), true);
        return result.changed() > 0;
    }

    private boolean mayEditArm(ServerPlayer sp) {
        return mayEditArm(sp, conduit, side(), domain());
    }

    static boolean mayEditArm(ServerPlayer sp, CopperlineConduitEntity conduit, Direction side, ConduitDomain domain) {
        if (domain != ConduitDomain.ITEM) return true;
        var arm = conduit.fittings.get(side);
        var opposite = conduit.fittings.get(side.getOpposite());
        return (arm == null || arm.ownedBy(sp)) && (opposite == null || !opposite.eject || opposite.ownedBy(sp));
    }

    static void setChannel(ConduitPort port, boolean extracting, int channel) {
        if (extracting) port.extractChannel = channel & 15;
        else port.insertChannel = channel & 15;
    }

    public boolean editable(Player p) {
        return usable(p) && mayEditArm((ServerPlayer)p);
    }

    private boolean usable(Player p) {
        return p == inventory.player && p.containerMenu == this && stillValid(p) && p instanceof ServerPlayer sp
                && Copperline.canUse(sp, pos, InteractionHand.MAIN_HAND)
                && (blockFace < 0 || canConfigure(sp));
    }

    @Override
    public boolean stillValid(Player p) {
        return conduit != null && !conduit.isRemoved() && p.canInteractWithBlock(pos, 4) && p.level().getBlockEntity(pos) == conduit
                && (blockFace < 0 || hasTarget());
    }

    /** Puts a sample in a filter slot: the item itself on the item tab, the fluid it holds on the fluid tab. */
    boolean setGhost(int slot, ItemStack item, FluidStack fluid) {
        if (slot < 0 || slot >= ConduitFilter.SIZE || filterSide == 1 && port().precisionBusy()) return false;
        var f = filter();
        switch (domain()) {
            case ITEM -> f.items[slot] = item.isEmpty() ? ItemStack.EMPTY : item.copyWithCount(1);
            case FLUID -> {
                var fs = !fluid.isEmpty() ? fluid : item.isEmpty() ? FluidStack.EMPTY : FluidUtil.getFluidContained(item).orElse(FluidStack.EMPTY);
                if (fs.isEmpty() && !item.isEmpty()) return false;
                f.fluids[slot] = fs.isEmpty() ? FluidStack.EMPTY : fs.copyWithAmount(ConduitFilter.BUCKET);
            }
            default -> { return false; }
        }
        // Direct ingredient drops can bypass clicked().
        stages.clear();
        conduit.portsChanged();
        return true;
    }

    @Override
    public void clicked(int id, int button, ClickType type, Player p) {
        stages.clear();
        if (id < 0 || id >= slots.size() || !editable(p)) return;
        var s = slots.get(id).getItem();
        if (!s.isEmpty() && setGhost(selected, s, FluidStack.EMPTY)) selected = (selected + 1) % ConduitFilter.SIZE;
    }

    @Override
    public ItemStack quickMoveStack(Player p, int i) {
        return ItemStack.EMPTY;
    }

    @Override
    public void removed(Player player) {
        stages.clear();
        super.removed(player);
    }

    @Override
    public boolean clickMenuButton(Player p, int id) {
        stages.clear();
        if (id >= COPY && id <= PASTE) return clipboard(p, id);
        if (!usable(p)) return false;
        if (id >= 0 && id < 6) { face = id; blockFace = -1; rule = selected = 0; selectFittingFilter(); return true; }
        if (id == CONFIGURE) {
            if (blockFace < 0 && !canConfigure((ServerPlayer)p)) return false;
            blockFace = blockFace < 0 ? side().getOpposite().ordinal() : -1;
            selectRule();
            return true;
        }
        if (blockFace >= 0 && id >= TARGET && id < TARGET + 6) {
            blockFace = id - TARGET;
            selectRule();
            return true;
        }
        if (blockFace >= 0 && (domain() == ConduitDomain.ITEM || domain() == ConduitDomain.FLUID)
                && (id == NEXT_RULE || id == PREVIOUS_RULE)) {
            rule = (rule + (id == NEXT_RULE ? 1 : 15)) & 15;
            selected = 0;
            return true;
        }
        if (id >= 10 && id < 10 + CopperlineConduitEntity.PORTS.length) { tab = id - 10; filterSide = 0; selectRule(); selectFittingFilter(); return true; }
        if (!mayEditArm((ServerPlayer)p)) return false;
        if (id == FIT || id == REMOVE) {
            if (blockFace >= 0 || domain() != ConduitDomain.ITEM
                    || !ConduitWorld.change((ServerPlayer)p, conduit, side(), id == REMOVE)) return false;
            filterSide = conduit.fitted(side()) && !conduit.nozzle(side()) ? 1 : 0;
            return true;
        }
        if (id >= 100 && id < 100 + ConduitFilter.SIZE) { selected = id - 100; return true; }
        if (id >= 110 && id < 110 + ConduitFilter.SIZE) return setGhost(id - 110, ItemStack.EMPTY, FluidStack.EMPTY);
        if (id == FILTER_SIDE || id == EDIT_INSERT || id == EDIT_EXTRACT) {
            filterSide = id == FILTER_SIDE ? 1 - filterSide : id - EDIT_INSERT;
            selectFittingFilter();
            return true;
        }
        if (id == NETWORK_VIEW) return ConduitVisualization.toggle((ServerPlayer)p, pos);
        if (id == SHAFT || id == SHAFT_PAIR)
            return blockFace < 0 && conduit.toggleShaft(side(), id == SHAFT_PAIR);
        if (id == FACE) {
            CopperlineConduitBlock.toggleFace(p.level(), pos, side());
            return true;
        }
        if (domain() == ConduitDomain.ITEM && conduit.fitted(side())
                && (id == INSERT && !conduit.nozzle(side()) || id == EXTRACT && conduit.nozzle(side()))) return false;
        var port = port();
        if (id >= PRECISION_MODE && id <= RATIO_UP) {
            if (!precisionAvailable() || filterSide != 1 || port.precisionBusy()) return false;
            if ((id == RATIO_DOWN || id == RATIO_UP) && port.extractFilter.items[selected].isEmpty()) return false;
            var next = port.precision().edit(id, selected);
            if (port.precision().equals(next) || !port.precision(next)) return false;
            conduit.portsChanged();
            return true;
        }
        if (port.precisionBusy() && (id == EXTRACT_CHANNEL || id == EXTRACT_CHANNEL_BACK
                || id == SELF_FEED || filterSide == 1 && id >= DENY && id <= MUCH_MORE)) return false;
        var f = filter();
        boolean fluid = domain() == ConduitDomain.FLUID;
        switch (id) {
            case INSERT -> port.insert = !port.insert;
            case EXTRACT -> port.extract = !port.extract;
            case INSERT_CHANNEL -> setChannel(port, false, port.insertChannel + 1);
            case INSERT_CHANNEL_BACK -> setChannel(port, false, port.insertChannel - 1);
            case EXTRACT_CHANNEL -> setChannel(port, true, port.extractChannel + 1);
            case EXTRACT_CHANNEL_BACK -> setChannel(port, true, port.extractChannel - 1);
            case CONTROL -> port.control = ConduitPort.Control.values()[(port.control.ordinal() + 1) % ConduitPort.Control.values().length];
            case SIGNAL -> port.signalChannel = port.signalChannel >= 15 ? -1 : port.signalChannel + 1;
            case SIGNAL_BACK -> port.signalChannel = port.signalChannel < 0 ? 15 : port.signalChannel - 1;
            case PRIORITY_DOWN -> port.priority = Math.max(ConduitPort.MIN_PRIORITY, port.priority - 1);
            case PRIORITY_UP -> port.priority = Math.min(ConduitPort.MAX_PRIORITY, port.priority + 1);
            case ROUND_ROBIN -> port.roundRobin = !port.roundRobin;
            case SELF_FEED -> port.selfFeed = !port.selfFeed;
            case SPEED -> port.speed = domain() == ConduitDomain.ITEM && conduit.fitted(side())
                    ? (port.speed >= 2 ? 0 : port.speed + 1) : (port.speed + 1) % ConduitPort.speeds(port.domain);
            case INVERT -> port.invert = !port.invert;
            case STRONG -> port.strong = !port.strong;
            case DENY -> f.deny = !f.deny;
            case COMPONENTS -> f.matchComponents = !f.matchComponents;
            case LIMIT -> f.limit = !f.limit;
            case CLEAR -> f.clear();
            case LESS, MORE, MUCH_LESS, MUCH_MORE -> {
                int step = switch (id) {
                    case LESS -> fluid ? -100 : -1;
                    case MORE -> fluid ? 100 : 1;
                    case MUCH_LESS -> fluid ? -1000 : -8;
                    default -> fluid ? 1000 : 8;
                };
                if (fluid) {
                    var s = f.fluids[selected];
                    if (s.isEmpty()) return false;
                    s.setAmount(Math.clamp(s.getAmount() + step, 100, 64_000));
                } else {
                    var s = f.items[selected];
                    if (s.isEmpty()) return false;
                    s.setCount(Math.clamp(s.getCount() + step, 1, 64));
                }
            }
            default -> { return false; }
        }
        conduit.portsChanged();
        return true;
    }
}
