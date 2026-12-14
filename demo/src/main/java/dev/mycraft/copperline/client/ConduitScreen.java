package dev.mycraft.copperline.client;

import dev.mycraft.copperline.ConduitDomain;
import dev.mycraft.copperline.ConduitFilter;
import dev.mycraft.copperline.ConduitGhostPayload;
import dev.mycraft.copperline.ConduitMenu;
import dev.mycraft.copperline.ConduitPort;
import dev.mycraft.copperline.CopperlineConduitEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** Ender IO style port settings for one conduit face, with free filters. Opened with the Omni Tool. */
public final class ConduitScreen extends AbstractContainerScreen<ConduitMenu> {
    private static final String[] FACES = {"Down", "Up", "North", "South", "West", "East"};
    private static final String[] TABS = {"Items", "Fluids", "Energy", "Redstone"};
    public static final int GHOST_X = 8, GHOST_Y = 149, GHOST_STEP = 19;
    private final Button[] faces = new Button[6], tabs = new Button[4];
    private Button insert, insertChannel, faceOpen, extract, extractChannel, speed, control, signal, priorityDown, priorityUp,
            roundRobin, selfFeed, invert, strong, filterSide, deny, components, limit, clear, less, more;

    public ConduitScreen(ConduitMenu m, Inventory i, Component t) {
        super(m, i, t);
        imageWidth = 256;
        imageHeight = 274;
    }

    private Button button(int x, int y, int width, String text, int action, String tip) {
        var b = StationUi.button(Component.literal(text), ignored -> send(action)).bounds(leftPos + x, topPos + y, width, 16);
        if (tip != null) b.tooltip(Tooltip.create(Component.literal(tip)));
        return addRenderableWidget(b.build());
    }

    private void send(int id) {
        if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    @Override
    protected void init() {
        super.init();
        for (int i = 0; i < 6; i++) faces[i] = button(8 + i * 40, 16, 38, FACES[i], i, null);
        for (int i = 0; i < 4; i++) tabs[i] = button(8 + i * 61, 35, 59, TABS[i], 10 + i, null);
        insert = button(8, 55, 76, "", ConduitMenu.INSERT, "Deliver into the block on this face.");
        insertChannel = button(86, 55, 76, "", ConduitMenu.INSERT_CHANNEL,
                "Channel this face receives on. Only extracting faces of the same colour feed it. Right-click to go back.");
        faceOpen = button(164, 55, 84, "", ConduitMenu.FACE, "Close the face to every domain, heat included, as a wrench does.");
        extract = button(8, 73, 76, "", ConduitMenu.EXTRACT, "Pull from the block on this face.");
        extractChannel = button(86, 73, 76, "", ConduitMenu.EXTRACT_CHANNEL,
                "Channel this face sends on. Right-click to go back.");
        speed = button(164, 73, 84, "", ConduitMenu.SPEED, "How fast this face extracts. Every rate is free.");
        control = button(8, 91, 140, "", ConduitMenu.CONTROL, "When this face may extract.");
        signal = button(150, 91, 98, "", ConduitMenu.SIGNAL,
                "Direct reads redstone on the conduit itself. A colour reads that redstone channel of the network. Right-click to go back.");
        priorityDown = button(8, 109, 16, "-", ConduitMenu.PRIORITY_DOWN, "Lower this face's priority as a receiver.");
        priorityUp = button(62, 109, 16, "+", ConduitMenu.PRIORITY_UP, "Raise this face's priority. Higher receivers are served first.");
        roundRobin = button(82, 109, 82, "", ConduitMenu.ROUND_ROBIN, "Take turns between receivers of equal priority, or always serve the nearest first.");
        selfFeed = button(166, 109, 82, "", ConduitMenu.SELF_FEED, "Let this face put things back into the block it pulls from.");
        invert = button(8, 109, 118, "", ConduitMenu.INVERT, "Output 15 while the channel is off, and nothing while it is on.");
        strong = button(130, 109, 118, "", ConduitMenu.STRONG, "Power the block on this face strongly, so it powers what touches it.");
        filterSide = button(8, 129, 70, "", ConduitMenu.FILTER_SIDE, "Switch between the filter on what this face inserts and on what it extracts.");
        deny = button(80, 129, 52, "", ConduitMenu.DENY, "Allow only the samples, or allow everything but them. An empty filter allows everything.");
        components = button(134, 129, 58, "", ConduitMenu.COMPONENTS, "Exact: samples must match damage, enchantments and other data too.");
        limit = button(194, 129, 54, "", ConduitMenu.LIMIT,
                "Stock: a sample's amount is a level. Inserting fills the target up to it; extracting leaves that much behind.");
        less = button(182, 150, 16, "-", ConduitMenu.LESS, "Lower the selected sample's amount. Shift for a larger step.");
        more = button(200, 150, 16, "+", ConduitMenu.MORE, "Raise the selected sample's amount. Shift for a larger step.");
        clear = button(218, 150, 30, "Clear", ConduitMenu.CLEAR, "Empty this filter and reset its switches.");
        refresh();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        refresh();
    }

    private static MutableComponent channel(int id) {
        if (id < 0) return Component.literal("direct");
        var dye = DyeColor.byId(id);
        return Component.literal("■").withColor(dye.getTextColor()).append(Component.literal(" " + ConduitPort.channelName(id)).withColor(0xfff0d3));
    }

    private static String on(boolean b) {
        return b ? "on" : "off";
    }

    private void refresh() {
        if (menu.conduit == null || insert == null) return;
        var domain = menu.domain();
        var p = menu.port();
        var f = menu.filter();
        boolean flow = domain == ConduitDomain.ITEM || domain == ConduitDomain.FLUID;
        boolean energy = domain == ConduitDomain.ENERGY, redstone = domain == ConduitDomain.REDSTONE;
        for (int i = 0; i < 6; i++) {
            var d = net.minecraft.core.Direction.values()[i];
            boolean busy = menu.conduit.isSideClosed(d);
            for (var dom : CopperlineConduitEntity.PORTS) busy |= CopperlineConduitEntity.describe(menu.conduit.port(dom, d)) != null;
            faces[i].setMessage(Component.literal(FACES[i] + (busy ? "•" : "")));
            StationUi.select(faces[i], i == menu.face);
        }
        for (int i = 0; i < 4; i++) StationUi.select(tabs[i], i == menu.tab);
        insert.setMessage(Component.literal((redstone ? "Output · " : "Insert · ") + on(p.insert)));
        extract.setMessage(Component.literal((redstone ? "Input · " : "Extract · ") + on(p.extract)));
        insertChannel.setMessage(channel(p.insertChannel));
        extractChannel.setMessage(channel(p.extractChannel));
        boolean closed = menu.conduit.isSideClosed(menu.side());
        faceOpen.setMessage(Component.literal("Face · " + (closed ? "closed" : "open")));
        speed.setMessage(Component.literal("Rate · " + p.rateLabel()));
        control.setMessage(Component.literal("Redstone: " + p.control.label()));
        signal.setMessage(Component.literal("Signal ").append(channel(p.signalChannel)));
        roundRobin.setMessage(Component.literal("Round robin · " + on(p.roundRobin)));
        selfFeed.setMessage(Component.literal("Self-feed · " + on(p.selfFeed)));
        invert.setMessage(Component.literal("Invert · " + on(p.invert)));
        strong.setMessage(Component.literal("Strong · " + on(p.strong)));
        filterSide.setMessage(Component.literal("Filter · " + (menu.filterSide == 0 ? "insert" : "extract")));
        deny.setMessage(Component.literal(f.deny ? "Deny" : "Allow"));
        components.setMessage(Component.literal(f.matchComponents ? "Exact" : "Any data"));
        limit.setMessage(Component.literal("Stock · " + on(f.limit)));
        insertChannel.visible = extractChannel.visible = !energy;
        speed.visible = control.visible = signal.visible = !redstone;
        priorityDown.visible = priorityUp.visible = roundRobin.visible = selfFeed.visible = flow;
        invert.visible = strong.visible = redstone;
        filterSide.visible = deny.visible = components.visible = limit.visible = less.visible = more.visible = clear.visible = flow;
    }

    /** Where filter slot {@code i} sits on screen, for clicks and JEI drops. */
    public boolean overGhost(int i, double x, double y) {
        int sx = leftPos + GHOST_X + i * GHOST_STEP, sy = topPos + GHOST_Y;
        return x >= sx && x < sx + 18 && y >= sy && y < sy + 18;
    }

    public boolean takesItems() {
        return menu.domain() == ConduitDomain.ITEM;
    }

    public boolean takesFluids() {
        return menu.domain() == ConduitDomain.FLUID;
    }

    public void acceptJei(int slot, ItemStack item, FluidStack fluid) {
        PacketDistributor.sendToServer(new ConduitGhostPayload(menu.pos, slot, item.isEmpty() ? ItemStack.EMPTY : item.copyWithCount(1),
                fluid.isEmpty() ? FluidStack.EMPTY : fluid.copyWithAmount(ConduitFilter.BUCKET)));
    }

    @Override
    public boolean mouseClicked(double x, double y, int b) {
        if (menu.conduit != null && (takesItems() || takesFluids())) {
            for (int i = 0; i < ConduitFilter.SIZE; i++) {
                if (!overGhost(i, x, y)) continue;
                send(b == 1 ? 110 + i : 100 + i);
                return true;
            }
        }
        if (b == 1) {
            if (insertChannel.visible && insertChannel.isMouseOver(x, y)) { send(ConduitMenu.INSERT_CHANNEL_BACK); return true; }
            if (extractChannel.visible && extractChannel.isMouseOver(x, y)) { send(ConduitMenu.EXTRACT_CHANNEL_BACK); return true; }
            if (signal.visible && signal.isMouseOver(x, y)) { send(ConduitMenu.SIGNAL_BACK); return true; }
        }
        if (Screen.hasShiftDown() && b == 0) {
            if (less.visible && less.isMouseOver(x, y)) { send(ConduitMenu.MUCH_LESS); return true; }
            if (more.visible && more.isMouseOver(x, y)) { send(ConduitMenu.MUCH_MORE); return true; }
        }
        return super.mouseClicked(x, y, b);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mx, int my) {
        int x = leftPos, y = topPos;
        StationUi.frame(g, x, y, imageWidth, imageHeight);
        for (var s : menu.slots) StationUi.slot(g, x + s.x, y + s.y);
        if (menu.conduit == null || !(takesItems() || takesFluids())) return;
        var f = menu.filter();
        for (int i = 0; i < ConduitFilter.SIZE; i++) {
            int sx = x + GHOST_X + i * GHOST_STEP, sy = y + GHOST_Y;
            StationUi.ghostSlot(g, sx + 1, sy + 1);
            if (i == menu.selected) g.renderOutline(sx - 1, sy - 1, 20, 20, StationUi.COPPER);
            if (takesItems() && !f.items[i].isEmpty()) {
                g.renderItem(f.items[i], sx + 1, sy + 1);
                if (f.limit) g.renderItemDecorations(font, f.items[i], sx + 1, sy + 1);
            } else if (takesFluids() && !f.fluids[i].isEmpty()) {
                fluid(g, f.fluids[i], sx + 1, sy + 1);
                if (f.limit) {
                    var amount = f.fluids[i].getAmount();
                    var text = amount % 1000 == 0 ? amount / 1000 + "B" : String.valueOf(amount);
                    g.pose().pushPose();
                    g.pose().translate(0, 0, 200);
                    g.drawString(font, text, sx + 18 - font.width(text), sy + 10, 0xffffff, true);
                    g.pose().popPose();
                }
            }
        }
    }

    private void fluid(GuiGraphics g, FluidStack fs, int x, int y) {
        var ext = IClientFluidTypeExtensions.of(fs.getFluid());
        var sprite = minecraft.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ext.getStillTexture(fs));
        int c = ext.getTintColor(fs);
        g.blit(x, y, 0, 16, 16, sprite, ((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f, 1f);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, 8, 5, 0x26333d, false);
        if (menu.conduit == null) return;
        var side = menu.side();
        var level = menu.conduit.getLevel();
        String beside = level == null ? "" : level.getBlockState(menu.pos.relative(side)).getBlock().getName().getString();
        String head = FACES[side.ordinal()] + " → " + beside;
        if (font.width(head) > 140) head = font.plainSubstrByWidth(head, 134) + "…";
        g.drawString(font, head, imageWidth - 8 - font.width(head), 5, 0x26333d, false);
        if (menu.domain() == ConduitDomain.ITEM || menu.domain() == ConduitDomain.FLUID) {
            var p = menu.port();
            String prio = "Prio " + p.priority;
            g.drawString(font, prio, 44 - font.width(prio) / 2, 113, 0x26333d, false);
        }
        String status = menu.conduit.telemetry();
        if (status.isEmpty()) status = "Use samples from your inventory or JEI. Right-click a sample to remove it.";
        if (menu.domain() == ConduitDomain.ENERGY) status = "Energy reaches machines on open faces with insert on. Extract pulls from storage.";
        if (menu.domain() == ConduitDomain.REDSTONE) status = "Input reads this block into a channel; output gives a channel to it.";
        if (font.width(status) > 240) status = font.plainSubstrByWidth(status, 234) + "…";
        g.drawString(font, status, 8, 176, 0x26333d, false);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float dt) {
        super.render(g, mx, my, dt);
        renderTooltip(g, mx, my);
        if (menu.conduit == null || !(takesItems() || takesFluids())) return;
        var f = menu.filter();
        for (int i = 0; i < ConduitFilter.SIZE; i++) {
            if (!overGhost(i, mx, my)) continue;
            if (takesItems() && !f.items[i].isEmpty()) g.renderTooltip(font, f.items[i], mx, my);
            else if (takesFluids() && !f.fluids[i].isEmpty()) {
                List<Component> lines = new ArrayList<>();
                lines.add(f.fluids[i].getHoverName());
                if (f.limit) lines.add(Component.literal(f.fluids[i].getAmount() + " mB stock level"));
                g.renderComponentTooltip(font, lines, mx, my);
            }
        }
    }

    public int guiLeft() { return leftPos; }
    public int guiTop() { return topPos; }
}
