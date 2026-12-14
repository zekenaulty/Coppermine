package dev.mycraft.copperline.client;

import dev.mycraft.copperline.SkillTreeMenu;
import dev.mycraft.copperline.SkillTrees;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** A small directed talent tree. Selecting a node explains it; only the explicit Learn action spends skill XP. */
@EventBusSubscriber(modid = "mycraft", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class SkillTreeScreen extends Screen implements MenuAccess<SkillTreeMenu> {
    private final SkillTreeMenu menu;
    private int imageWidth, imageHeight, leftPos, topPos;
    private final List<NodeButton> nodeButtons = new ArrayList<>();
    private final List<Button> tabs = new ArrayList<>();
    private SkillTrees.Node selected;
    private Button learn, refund;
    private boolean confirmingRefund;
    private int pendingTicks, pendingRank;
    private SkillTrees.Node pendingNode;
    private int treeX, treeWidth, firstRow, rowGap, detailY, buttonY, tabsBottom;

    public SkillTreeScreen(SkillTreeMenu menu, Inventory inventory, Component title) {
        super(title);
        this.menu = menu;
        selected = SkillTrees.nodes(menu.selected()).getFirst();
    }

    @SubscribeEvent public static void screens(RegisterMenuScreensEvent event) {
        event.register(SkillTreeMenu.TYPE.get(), SkillTreeScreen::new);
    }

    private static Component text(String id, String fallback, Object... args) {
        return Component.translatableWithFallback("gui.mycraft.skills." + id, fallback, args);
    }

    @Override protected void init() {
        imageWidth = Math.min(414, width - 8);
        imageHeight = Math.min(252, height - 8);
        super.init();
        leftPos = (width - imageWidth) / 2; topPos = (height - imageHeight) / 2;
        nodeButtons.clear(); tabs.clear();
        treeX = leftPos + 100;
        treeWidth = imageWidth - 110;
        firstRow = topPos + 46;
        rowGap = imageHeight < 246 ? 35 : 40;
        detailY = firstRow + 2 * rowGap + 34;
        buttonY = topPos + imageHeight - 24;
        int tabGap = Math.min(21, (imageHeight - 84) / Math.max(1, SkillTrees.Skill.values().length - 1));
        tabsBottom = topPos + 39 + (SkillTrees.Skill.values().length - 1) * tabGap + 18;

        for (var skill : SkillTrees.Skill.values()) {
            var button = StationUi.button(Component.literal(shortTitle(skill)), b -> chooseTree(skill))
                    .bounds(leftPos + 7, topPos + 39 + skill.ordinal() * tabGap, 84, 18)
                    .tooltip(Tooltip.create(Component.literal(skill.title() + "\n" + skill.description())))
                    .build();
            tabs.add(addRenderableWidget(button));
        }
        for (var node : SkillTrees.nodes(menu.selected())) {
            int cardWidth = node.mastery() ? Math.min(142, treeWidth - 12) : (treeWidth - 18) / 2;
            int x = node.column() == 0 ? treeX : node.column() == 2 ? treeX + treeWidth - cardWidth
                    : treeX + (treeWidth - cardWidth) / 2;
            nodeButtons.add(addRenderableWidget(new NodeButton(x, firstRow + node.row() * rowGap, cardWidth, node)));
        }
        int actionWidth = (treeWidth - 6) / 2;
        learn = addRenderableWidget(StationUi.button(text("learn", "Learn"), b -> purchase())
                .bounds(treeX, buttonY, actionWidth, 18).primary().build());
        refund = addRenderableWidget(StationUi.button(text("reset", "Reset tree"), b -> refund())
                .bounds(treeX + actionWidth + 6, buttonY, treeWidth - actionWidth - 6, 18).build());
        addRenderableWidget(StationUi.button(text("done", "Done"), b -> onClose())
                .bounds(leftPos + 7, buttonY, 84, 18).build());
        refresh();
    }

    private void chooseTree(SkillTrees.Skill skill) {
        if (skill == menu.selected()) return;
        menu.select(skill); selected = SkillTrees.nodes(skill).getFirst();
        confirmingRefund = false; pendingTicks = 0; pendingNode = null;
        rebuildWidgets();
    }

    private void send(int button) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    private void purchase() {
        if (selected == null || pendingTicks > 0 || !menu.canPurchase(selected)) return;
        confirmingRefund = false; pendingNode = selected; pendingRank = menu.rank(selected); pendingTicks = 12;
        send(SkillTreeMenu.purchaseButton(selected));
        refresh();
    }

    private void refund() {
        if (menu.spent(menu.selected()) <= 0 || pendingTicks > 0) return;
        if (!confirmingRefund) { confirmingRefund = true; refresh(); return; }
        send(SkillTreeMenu.resetButton(menu.selected()));
        confirmingRefund = false; pendingNode = null; pendingTicks = 8;
        refresh();
    }

    private void refresh() {
        for (int i = 0; i < tabs.size(); i++) StationUi.select(tabs.get(i), i == menu.selected().ordinal());
        for (var button : nodeButtons) button.update();
        if (selected == null) return;
        long cost = menu.nextCost(selected);
        learn.setMessage(pendingTicks > 0 ? text("pending", "Updating…")
                : text("learn_cost", "Learn %s XP", cost == SkillTrees.UNPAYABLE ? "—" : shortNumber(cost)));
        learn.active = pendingTicks == 0 && menu.canPurchase(selected);
        String lock = menu.lockReason(selected);
        learn.setTooltip(Tooltip.create(Component.literal(lock.isEmpty()
                ? "Spend " + number(cost) + " " + menu.selected().title() + " skill XP. Your earned rank stays the same."
                : lock)));
        refund.active = pendingTicks == 0 && menu.spent(menu.selected()) > 0
                && minecraft != null && minecraft.player != null && !minecraft.player.isCreative() && !minecraft.player.isSpectator();
        refund.setMessage(confirmingRefund ? text("confirm_reset", "Confirm reset") : text("reset", "Reset tree"));
        StationUi.select(refund, confirmingRefund);
        refund.setTooltip(Tooltip.create(text("reset_hint",
                "Refund all %s invested skill XP in this tree. Earned ranks and other trees stay the same. Click again to confirm.",
                number(menu.spent(menu.selected())))));
    }

    @Override public void tick() {
        super.tick();
        if (minecraft == null || minecraft.player == null || !minecraft.player.isAlive() || minecraft.player.containerMenu != menu) {
            onClose(); return;
        }
        if (pendingTicks > 0) {
            pendingTicks--;
            if (pendingNode != null && menu.rank(pendingNode) != pendingRank) pendingTicks = 0;
        }
        refresh();
    }

    @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.renderBackground(graphics, mouseX, mouseY, delta);
        StationUi.frame(graphics, leftPos, topPos, imageWidth, imageHeight);
        StationUi.panel(graphics, leftPos + 4, topPos + 4, imageWidth - 8, 19);
        StationUi.line(graphics, font, text("title", "SKILLS  /  PASSIVE TALENTS"), leftPos + 9, topPos + 10,
                imageWidth - 18, StationUi.PANEL_TEXT);
        graphics.fill(leftPos + 96, topPos + 29, leftPos + 97, topPos + imageHeight - 7, 0xffaaa58f);
        StationUi.line(graphics, font, Component.literal(menu.selected().title()), treeX, topPos + 27, treeWidth, StationUi.INK);
        StationUi.line(graphics, font, text("available", "%s skill XP available", number(menu.available(menu.selected()))),
                treeX, topPos + 37, treeWidth, 0xff356048);
        // Edges are always visible; a learned prerequisite changes their color. Labels and ranks also show state.
        for (var child : nodeButtons) for (var requirement : child.node.prerequisites()) {
            var parent = nodeButtons.stream().filter(b -> b.node.id().equals(requirement.nodeId())).findFirst().orElse(null);
            if (parent == null) continue;
            int color = menu.rank(parent.node) >= requirement.rank() ? 0xff4c866b : 0xff9a9787;
            int x1 = parent.getX() + parent.getWidth() / 2, y1 = parent.getY() + parent.getHeight();
            int x2 = child.getX() + child.getWidth() / 2, y2 = child.getY();
            int middle = y1 + (y2 - y1) / 2;
            graphics.fill(x1, y1, x1 + 1, middle + 1, color);
            graphics.fill(Math.min(x1, x2), middle, Math.max(x1, x2) + 1, middle + 1, color);
            graphics.fill(x2, middle, x2 + 1, y2, color);
            graphics.fill(x2 - 2, y2 - 4, x2 + 3, y2 - 3, color);
            graphics.fill(x2 - 1, y2 - 3, x2 + 2, y2 - 2, color);
        }
        renderDetails(graphics);
        int summaryY = tabsBottom + 5;
        if (summaryY + 10 < buttonY) {
            StationUi.line(graphics, font, text("earned_total", "Earned %s", shortNumber(menu.earned(menu.selected()))),
                    leftPos + 9, summaryY, 80, StationUi.MUTED);
        }
    }

    private void renderDetails(GuiGraphics graphics) {
        if (selected == null) return;
        int y = detailY;
        if (confirmingRefund) {
            StationUi.status(graphics, font, text("refund_question", "Reset this whole tree and return %s skill XP?",
                    number(menu.spent(menu.selected()))), treeX, y, treeWidth, 3, StationUi.INK);
            StationUi.line(graphics, font, text("refund_note", "Earned progress is kept."), treeX, buttonY - 12, treeWidth, 0xff356048);
            return;
        }
        int rank = menu.rank(selected);
        boolean maxed = !selected.mastery() && rank >= selected.maxRank();
        var benefits = selected.benefits(rank);
        if (benefits.size() > 1) {
            var next = !maxed && rank < Integer.MAX_VALUE ? selected.benefits(rank + 1) : List.<SkillTrees.Benefit>of();
            for (int i = 0; i < benefits.size(); i++) {
                var benefit = benefits.get(i);
                String preview = benefit.formatted();
                if (!next.isEmpty()) {
                    var after = next.get(i);
                    preview += benefit.formatted().equals(after.formatted())
                        ? " (next " + gain(after.value() - benefit.value(), benefit.unit()) + ")" : " → " + after.formatted();
                }
                StationUi.line(graphics, font, Component.literal(benefit.label() + ": " + preview),
                    treeX, y + i * 10, treeWidth, 0xff356048);
            }
        } else {
            int rows = Math.max(2, (buttonY - detailY - 24) / 10);
            StationUi.status(graphics, font, Component.literal(selected.description()), treeX, y, treeWidth, rows, StationUi.INK);
            String bonus = selected.formatValue(rank);
            Component preview = text("bonus", "Bonus: %s", bonus);
            if (!maxed && rank < Integer.MAX_VALUE) {
                String next = selected.formatValue(rank + 1);
                preview = bonus.equals(next) ? text("next_gain", "Next gain: %s", gain(selected, rank))
                        : text("bonus", "Bonus: %s", bonus + " → " + next);
            }
            StationUi.line(graphics, font, preview, treeX, buttonY - 23, treeWidth, 0xff356048);
        }
        String lock = menu.lockReason(selected);
        StationUi.line(graphics, font, Component.literal(lock.isEmpty() ? "Ready to learn. Select Learn below." : lock),
                treeX, buttonY - 12, treeWidth, lock.isEmpty() ? StationUi.MUTED : 0xff7c4537);
    }

    @Override public SkillTreeMenu getMenu() { return menu; }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() {
        if (minecraft != null && minecraft.player != null) minecraft.player.closeContainer();
        else super.onClose();
    }
    @Override public void removed() {
        super.removed();
        if (minecraft != null && minecraft.player != null) menu.removed(minecraft.player);
    }
    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (minecraft != null && (minecraft.options.keyInventory.matches(keyCode, scanCode)
                || SkillTreeClient.OPEN.matches(keyCode, scanCode))) { onClose(); return true; }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        if (mouseX >= treeX && mouseX < treeX + treeWidth && mouseY >= topPos + 25 && mouseY < firstRow - 1)
            graphics.renderComponentTooltip(font, List.of(Component.literal(menu.selected().description()),
                    Component.literal("Earned: " + number(menu.earned(menu.selected())) + " skill XP"),
                    Component.literal("Invested: " + number(menu.spent(menu.selected())) + " skill XP"),
                    Component.literal("Available: " + number(menu.available(menu.selected())) + " skill XP"),
                    text("separate", "Vanilla XP for shops and enchanting is separate.")), mouseX, mouseY);
        else if (selected != null && mouseX >= treeX && mouseX < treeX + treeWidth && mouseY >= detailY && mouseY < buttonY)
            graphics.renderComponentTooltip(font, details(selected), mouseX, mouseY);
    }

    private List<Component> details(SkillTrees.Node node) {
        var lines = new ArrayList<Component>();
        int rank = menu.rank(node);
        var benefits = node.benefits(rank);
        boolean multipleBenefits = benefits.size() > 1;
        lines.add(Component.literal(node.name()));
        if (!multipleBenefits) lines.add(Component.literal(node.description()));
        lines.add(Component.literal("Rank " + rank + (node.mastery() ? " / repeatable" : " / " + node.maxRank())));
        boolean hasNext = rank < Integer.MAX_VALUE && (node.mastery() || rank < node.maxRank());
        if (multipleBenefits) {
            var next = hasNext ? node.benefits(rank + 1) : List.<SkillTrees.Benefit>of();
            for (int i = 0; i < benefits.size(); i++) {
                var benefit = benefits.get(i);
                boolean sameRoundedBonus = hasNext && benefit.formatted().equals(next.get(i).formatted());
                lines.add(Component.literal(benefit.label() + ": " + benefit.formatted()
                    + (hasNext && !sameRoundedBonus ? " → " + next.get(i).formatted() : "")));
                if (sameRoundedBonus)
                    lines.add(Component.literal("  Adds " + gain(next.get(i).value() - benefit.value(), benefit.unit())));
            }
        } else {
            lines.add(Component.literal("Current bonus: " + node.formatValue(rank)));
            if (hasNext) {
                lines.add(Component.literal("Next bonus: " + node.formatValue(rank + 1)));
                lines.add(Component.literal("Next rank adds: " + gain(node, rank)));
            }
        }
        long cost = node.nextCost(rank);
        if (hasNext && cost != SkillTrees.UNPAYABLE)
            lines.add(Component.literal("Cost: " + number(cost) + (multipleBenefits ? "" : " " + node.skill().title()) + " skill XP"));
        // Compound benefits need the space for all four effects; show unmet requirements only once.
        boolean missingRequirement = false;
        if (node.requiredEarned() > 0 && (!multipleBenefits || menu.earned(node.skill()) < node.requiredEarned())) {
            lines.add(Component.literal(multipleBenefits
                ? "Lifetime XP: " + number(menu.earned(node.skill())) + " / " + number(node.requiredEarned())
                : "Lifetime skill XP required: " + number(node.requiredEarned())));
            missingRequirement = menu.earned(node.skill()) < node.requiredEarned();
        }
        for (var required : node.prerequisites()) {
            var parent = SkillTrees.node(required.nodeId()).orElse(null);
            if (parent != null && (!multipleBenefits || menu.rank(parent) < required.rank())) {
                lines.add(Component.literal("Requires " + parent.name() + " rank " + required.rank()));
                missingRequirement |= menu.rank(parent) < required.rank();
            }
        }
        String lock = menu.lockReason(node);
        boolean canAllocate = minecraft != null && minecraft.player != null && minecraft.player.isAlive()
            && !minecraft.player.isCreative() && !minecraft.player.isSpectator();
        if (!lock.isEmpty() && (!multipleBenefits || !missingRequirement || !canAllocate))
            lines.add(Component.literal(multipleBenefits && canAllocate && hasNext && cost != SkillTrees.UNPAYABLE && menu.available(node.skill()) < cost
                ? "Available: " + number(menu.available(node.skill())) + " skill XP" : lock));
        if (node.mastery()) lines.add(multipleBenefits ? Component.literal("Costs grow; gains shrink.")
            : text("mastery_note", "Repeatable ranks cost more and give smaller bonuses."));
        return lines;
    }

    private final class NodeButton extends Button {
        private final SkillTrees.Node node;
        private final ItemStack icon;
        NodeButton(int x, int y, int width, SkillTrees.Node node) {
            super(x, y, width, 28, Component.literal(node.name()), b -> {
                selected = node; confirmingRefund = false; refresh();
            }, DEFAULT_NARRATION);
            this.node = node; icon = icon(node);
            setTooltipDelay(java.time.Duration.ofMillis(250));
        }
        void update() {
            int rank = menu.rank(node);
            setMessage(Component.literal(node.name() + ", rank " + rank + (node.mastery() ? ", repeatable" : " of " + node.maxRank())));
            var lines = details(node);
            setTooltip(Tooltip.create(Component.literal(String.join("\n", lines.stream().map(Component::getString).toList()))));
        }
        @Override protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            int rank = menu.rank(node); boolean chosen = selected == node, canLearn = menu.canPurchase(node);
            int edge = chosen || isHoveredOrFocused() ? StationUi.WARNING : StationUi.EDGE;
            int fill = rank > 0 ? 0xff335f50 : canLearn ? 0xff55685a : 0xff6e7165;
            graphics.fill(x, y, x + w, y + h, edge);
            graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
            if (chosen) graphics.fill(x + 2, y + 2, x + 4, y + h - 2, StationUi.WARNING);
            graphics.renderItem(icon, x + 6, y + 6);
            StationUi.line(graphics, font, Component.literal(node.name()), x + 25, y + 5, w - 29, StationUi.PANEL_TEXT);
            String status = rank + (node.mastery() ? " / ∞" : " / " + node.maxRank());
            if (rank == 0 && !canLearn) status += "  Locked";
            StationUi.line(graphics, font, Component.literal(status), x + 25, y + 16, w - 29,
                    chosen ? StationUi.WARNING : rank > 0 ? StationUi.SUCCESS : StationUi.PANEL_TEXT);
        }
    }

    private static ItemStack icon(SkillTrees.Node node) {
        if (node.mastery()) return new ItemStack(Items.NETHER_STAR);
        return new ItemStack(switch (node.skill()) {
            case MINING -> node.column() == 0 ? Items.IRON_PICKAXE : Items.RAW_IRON;
            case HARVEST -> node.column() == 0 ? Items.IRON_AXE : Items.WHEAT;
            case BUILDING -> node.column() == 0 ? Items.CRAFTING_TABLE : Items.BRICKS;
            case EXPLORATION -> node.column() == 0 ? Items.COMPASS : Items.FEATHER;
            case COMBAT -> node.column() == 0 ? Items.IRON_SWORD : node.tier() == 0 ? Items.SHIELD : Items.GOLDEN_APPLE;
            case SWORDSMANSHIP -> node.column() == 0 ? Items.DIAMOND_SWORD : Items.IRON_SWORD;
            case MARKSMANSHIP -> node.column() == 0 ? Items.BOW : Items.CROSSBOW;
            case DEFENSE -> node.column() == 0 ? dev.mycraft.copperline.EquipmentContent.CHEST.get()
                    : node.tier() == 0 ? dev.mycraft.copperline.EquipmentContent.DAMPER.get() : dev.mycraft.copperline.EquipmentContent.LINING.get();
        });
    }

    private static String shortTitle(SkillTrees.Skill skill) {
        return switch (skill) {
            case MINING -> "Mining"; case HARVEST -> "Harvesting"; case BUILDING -> "Building";
            case EXPLORATION -> "Exploration"; case COMBAT -> "Combat"; case SWORDSMANSHIP -> "Sword";
            case MARKSMANSHIP -> "Marksman"; case DEFENSE -> "Defense";
        };
    }
    private static String number(long value) { return String.format(Locale.ROOT, "%,d", value); }
    /** Small repeatable gains must remain visible even when rounded total bonuses are identical. */
    private static String gain(SkillTrees.Node node, int rank) {
        return gain(node.value(rank + 1) - node.value(rank), node.unit());
    }
    private static String gain(double delta, SkillTrees.Unit unit) {
        if (unit == SkillTrees.Unit.PERCENT) delta *= 100;
        String suffix = switch (unit) {
            case PERCENT -> "%"; case BLOCKS -> " blocks"; case HEALTH -> " health";
            case ARMOR -> " armor"; case TOUGHNESS -> " toughness";
        };
        return "+" + String.format(Locale.ROOT, "%.5g", delta) + suffix;
    }
    private static String shortNumber(long value) {
        if (value < 1_000_000) return number(value);
        if (value < 1_000_000_000) return String.format(Locale.ROOT, "%.2fM", value / 1_000_000.0);
        if (value < 1_000_000_000_000L) return String.format(Locale.ROOT, "%.2fB", value / 1_000_000_000.0);
        return String.format(Locale.ROOT, "%.2e", (double)value);
    }
}
