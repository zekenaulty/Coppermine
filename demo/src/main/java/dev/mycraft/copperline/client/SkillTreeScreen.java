package dev.mycraft.copperline.client;

import dev.mycraft.copperline.SkillTreeMenu;
import dev.mycraft.copperline.SkillTrees;
import dev.mycraft.copperline.HeartProgress;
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

/** Selecting a node explains it; only the explicit Learn action spends its displayed practice or Minecraft XP. */
@EventBusSubscriber(modid = "mycraft", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class SkillTreeScreen extends Screen implements MenuAccess<SkillTreeMenu> {
    private final SkillTreeMenu menu;
    private int imageWidth, imageHeight, leftPos, topPos;
    private final List<NodeButton> nodeButtons = new ArrayList<>();
    private final List<Button> tabs = new ArrayList<>();
    private SkillTrees.Node selected;
    private Button learn, refund, toggle, talentsView, masteriesView, sideView;
    private int view; // 0: finite talents, 1: repeatable masteries, 2: optional side skills
    private int disciplineView;
    private int generalBranch;
    private static final String[] BRANCHES = {"Aquatics", "Footwork", "Endurance", "Field utility", "Awareness"};

    private Component branchTitle(int page) {
        return text("branch_" + page, BRANCHES[page]);
    }

    private void changeBranch(int delta) {
        generalBranch = Math.floorMod(generalBranch + delta, BRANCHES.length);
        selected = firstVisibleNode(menu.selected());
        rebuildWidgets();
    }

    private Button branchButton(int delta, int x) {
        var title = branchTitle(Math.floorMod(generalBranch + delta, BRANCHES.length));
        return StationUi.button(Component.literal(delta < 0 ? "<" : ">"), b -> changeBranch(delta))
            .bounds(x, topPos + 48, 23, 18)
            .tooltip(Tooltip.create(title)).build();
    }
    private boolean confirmingRefund;
    private boolean pendingToggle, pendingEnabled;
    private int pendingTicks, pendingRank;
    private SkillTrees.Node pendingNode;
    private int treeX, treeWidth, firstRow, rowGap, detailY, buttonY, tabsBottom, cardHeight;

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
        imageHeight = Math.min(292, height - 8);
        super.init();
        leftPos = (width - imageWidth) / 2; topPos = (height - imageHeight) / 2;
        nodeButtons.clear(); tabs.clear();
        treeX = leftPos + 100;
        treeWidth = imageWidth - 110;
        boolean general = general();
        firstRow = topPos + 70;
        cardHeight = imageHeight < 266 ? (general ? 22 : 24) : 28;
        rowGap = cardHeight + (imageHeight < 266 ? 3 : 6);
        detailY = firstRow + 2 * rowGap + cardHeight + 7;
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
        talentsView = masteriesView = sideView = null;
        if (general) {
            addRenderableWidget(branchButton(-1, treeX));
            addRenderableWidget(branchButton(1, treeX + treeWidth - 23));
        } else {
            boolean hasSide = SkillTrees.nodes(menu.selected()).stream().anyMatch(SkillTrees::sideTalent);
            int viewCount = hasSide ? 3 : 2;
            int viewWidth = (treeWidth - (viewCount - 1) * 5) / viewCount;
            talentsView = addRenderableWidget(StationUi.button(text("talents_view", "Talents"), b -> chooseView(0))
                    .bounds(treeX, topPos + 48, viewWidth, 18)
                    .tooltip(Tooltip.create(text("talents_hint", "Finite talents build the foundations of this skill."))).build());
            masteriesView = addRenderableWidget(StationUi.button(text("masteries_view", "Masteries"), b -> chooseView(1))
                    .bounds(treeX + viewWidth + 5, topPos + 48, viewWidth, 18)
                    .tooltip(Tooltip.create(text("masteries_hint", "Independent long-term investments share this skill's available XP."))).build());
            if (hasSide) sideView = addRenderableWidget(StationUi.button(
                    menu.selected() == SkillTrees.Skill.MINING ? text("discoveries_view", "Discoveries") : text("technique_view", "Technique"),
                    b -> chooseView(2)).bounds(treeX + (viewWidth + 5) * 2, topPos + 48,
                            treeWidth - (viewWidth + 5) * 2, 18)
                    .tooltip(Tooltip.create(text("side_hint", "Optional talents. Hover a card for costs and requirements."))).build());
        }
        int masteryRow = 0;
        for (var node : SkillTrees.nodes(menu.selected())) {
            if (!visibleNode(node)) continue;
            int cardWidth = general || view != 0 ? treeWidth : (treeWidth - 18) / 2;
            int x = general || view != 0 || node.column() == 0 ? treeX : treeX + treeWidth - cardWidth;
            int row = view != 0 ? masteryRow++ : node.row();
            nodeButtons.add(addRenderableWidget(new NodeButton(x, firstRow + row * rowGap, cardWidth, node)));
        }
        if (view == 0) detailY = firstRow + (general ? nodeButtons.size() - 1 : menu.selected() == SkillTrees.Skill.COMBAT ? 2 : 1) * rowGap + cardHeight + 7;
        else detailY = firstRow + Math.max(0, masteryRow - 1) * rowGap + cardHeight + 7;
        int actionWidth = (treeWidth - 6) / 2;
        learn = addRenderableWidget(StationUi.button(text("learn", "Learn"), b -> purchase())
                .bounds(treeX, buttonY, actionWidth, 18).primary().build());
        refund = toggle = null;
        if (general) toggle = addRenderableWidget(StationUi.button(text("enable", "Enable"), b -> toggle())
                .bounds(treeX + actionWidth + 6, buttonY, treeWidth - actionWidth - 6, 18).build());
        else refund = addRenderableWidget(StationUi.button(text("reset", "Reset skill"), b -> refund())
                    .bounds(treeX + actionWidth + 6, buttonY, treeWidth - actionWidth - 6, 18).build());
        addRenderableWidget(StationUi.button(text("done", "Done"), b -> onClose())
                .bounds(leftPos + 7, buttonY, 84, 18).build());
        refresh();
    }

    private void chooseTree(SkillTrees.Skill skill) {
        if (skill == menu.selected()) return;
        if (!general()) disciplineView = view;
        view = skill == SkillTrees.Skill.GENERAL ? 0 : disciplineView;
        menu.select(skill);
        if (view == 2 && SkillTrees.nodes(skill).stream().noneMatch(SkillTrees::sideTalent)) view = 1;
        selected = firstVisibleNode(skill);
        confirmingRefund = false; pendingTicks = 0; pendingNode = null;
        rebuildWidgets();
    }

    private boolean visibleNode(SkillTrees.Node node) {
        if (node.skill() == SkillTrees.Skill.GENERAL) return node.column() == generalBranch;
        return (view == 2 ? SkillTrees.sideTalent(node) : view == 1 ? node.mastery()
                : !node.mastery() && !SkillTrees.sideTalent(node));
    }

    private SkillTrees.Node firstVisibleNode(SkillTrees.Skill skill) {
        return SkillTrees.nodes(skill).stream().filter(this::visibleNode)
                .findFirst().orElse(SkillTrees.nodes(skill).getFirst());
    }

    private void chooseView(int nextView) {
        if (general() || view == nextView) return;
        disciplineView = view = nextView;
        selected = firstVisibleNode(menu.selected());
        confirmingRefund = false;
        rebuildWidgets();
    }

    private void send(int button) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    private void purchase() {
        if (selected == null || pendingTicks > 0 || !menu.canPurchase(selected)) return;
        confirmingRefund = false; pendingToggle = false; pendingNode = selected; pendingRank = menu.rank(selected); pendingTicks = 12;
        send(SkillTreeMenu.purchaseButton(selected));
        refresh();
    }

    private void refund() {
        if (general() || menu.spent(menu.selected()) <= 0 || pendingTicks > 0) return;
        if (!confirmingRefund) { confirmingRefund = true; refresh(); return; }
        send(SkillTreeMenu.resetButton(menu.selected()));
        confirmingRefund = false; pendingNode = null; pendingTicks = 8;
        refresh();
    }

    private boolean general() { return menu.selected() == SkillTrees.Skill.GENERAL; }

    private void toggle() {
        if (selected == null || pendingTicks > 0 || !menu.canToggle(selected)) return;
        pendingNode = selected; pendingRank = menu.rank(selected); pendingEnabled = menu.enabled(selected);
        pendingToggle = true; pendingTicks = 12;
        send(SkillTreeMenu.toggleButton(selected));
        refresh();
    }

    private void refresh() {
        for (int i = 0; i < tabs.size(); i++) StationUi.select(tabs.get(i), i == menu.selected().ordinal());
        if (talentsView != null) StationUi.select(talentsView, view == 0);
        if (masteriesView != null) StationUi.select(masteriesView, view == 1);
        if (sideView != null) StationUi.select(sideView, view == 2);
        for (var button : nodeButtons) button.update();
        if (selected == null) return;
        long cost = menu.nextCost(selected);
        learn.setMessage(pendingTicks > 0 ? text("pending", "Updating…")
                : !selected.mastery() && menu.rank(selected) >= selected.maxRank() ? text("complete", "Complete")
                : text("learn_cost", "Learn %s XP", cost == SkillTrees.UNPAYABLE ? "—" : shortNumber(cost)));
        learn.active = pendingTicks == 0 && menu.canPurchase(selected);
        String lock = menu.lockReason(selected);
        learn.setTooltip(Tooltip.create(Component.literal(lock.isEmpty()
                ? general() ? "Spend " + number(cost) + " Minecraft XP points. This rank is permanent and cannot be refunded."
                    : "Spend " + number(cost) + " " + menu.selected().title() + " skill XP. Your earned rank stays the same."
                : lock)));
        if (general()) {
            boolean enabled = menu.enabled(selected);
            toggle.active = pendingTicks == 0 && menu.canToggle(selected);
            toggle.setMessage(enabled ? text("disable", "Disable") : text("enable", "Enable"));
            toggle.setTooltip(Tooltip.create(Component.literal(menu.rank(selected) == 0
                    ? "Learn this ability before switching it on or off."
                    : (enabled ? "Disable" : "Enable") + " this ability for free. Purchased ranks remain yours; no XP is refunded.")));
            return;
        }
        refund.active = pendingTicks == 0 && menu.spent(menu.selected()) > 0
                && minecraft != null && minecraft.player != null && !minecraft.player.isCreative() && !minecraft.player.isSpectator();
        refund.setMessage(confirmingRefund ? text("confirm_reset", "Confirm reset") : text("reset", "Reset skill"));
        StationUi.select(refund, confirmingRefund);
        refund.setTooltip(Tooltip.create(text("reset_hint",
                "Refund all %s XP invested in this skill, including talents, masteries and optional skills. Earned ranks and other skills stay the same. Click again to confirm.",
                number(menu.spent(menu.selected())))));
    }

    @Override public void tick() {
        super.tick();
        if (minecraft == null || minecraft.player == null || !minecraft.player.isAlive() || minecraft.player.containerMenu != menu) {
            onClose(); return;
        }
        if (pendingTicks > 0) {
            pendingTicks--;
            if (pendingNode != null && (menu.rank(pendingNode) != pendingRank
                    || pendingToggle && menu.enabled(pendingNode) != pendingEnabled)) pendingTicks = 0;
        }
        refresh();
    }

    @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.renderBackground(graphics, mouseX, mouseY, delta);
        StationUi.frame(graphics, leftPos, topPos, imageWidth, imageHeight, StationArt.WATCH);
        StationUi.panel(graphics, leftPos + 4, topPos + 4, imageWidth - 8, 19);
        StationUi.line(graphics, font, general() ? text("general_title", "SKILLS  /  GENERAL ABILITIES")
                : text("title", "SKILLS  /  TALENTS & MASTERIES"), leftPos + 9, topPos + 10,
                imageWidth - 18, StationUi.PANEL_TEXT);
        graphics.fill(leftPos + 96, topPos + 29, leftPos + 97, topPos + imageHeight - 7, 0xffaaa58f);
        StationUi.line(graphics, font, Component.literal(menu.selected().title()), treeX, topPos + 27, treeWidth, StationUi.INK);
        String available = (general() ? "Minecraft XP: " : "Practice XP: ") + shortNumber(menu.available(menu.selected()));
        if (menu.selected() == SkillTrees.Skill.MINING || menu.selected() == SkillTrees.Skill.HARVEST)
            available += "  ·  Level " + SkillTrees.tradeRank(menu.earned(menu.selected())) + "/" + SkillTrees.tradeMaxRank();
        StationUi.line(graphics, font, Component.literal(available), treeX, topPos + 37, treeWidth, 0xff356048);
        if (general()) {
            var label = Component.literal((generalBranch + 1) + " / " + BRANCHES.length + "  ·  ").append(branchTitle(generalBranch));
            graphics.drawString(font, label, treeX + (treeWidth - font.width(label)) / 2, topPos + 53, StationUi.INK, false);
        }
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
        if (!general() && summaryY + 10 < buttonY) {
            StationUi.line(graphics, font, text("earned_total", "Earned %s", shortNumber(menu.earned(menu.selected()))),
                    leftPos + 9, summaryY, 80, StationUi.MUTED);
        }
    }

    private void renderDetails(GuiGraphics graphics) {
        if (selected == null) return;
        if (general()) { renderGeneralDetails(graphics); return; }
        int y = detailY;
        if (confirmingRefund) {
            StationUi.status(graphics, font, text("refund_question", "Reset all investments in this skill and return %s skill XP?",
                    number(menu.spent(menu.selected()))), treeX, y, treeWidth, 3, StationUi.INK);
            StationUi.line(graphics, font, text("refund_note", "Earned progress is kept."), treeX, buttonY - 12, treeWidth, 0xff356048);
            return;
        }
        int rank = menu.rank(selected);
        if (HeartProgress.isHeart(selected)) {
            var lines = heartDetails(selected);
            for (int i = 0; i < lines.size(); i++)
                StationUi.line(graphics, font, lines.get(i), treeX, y + 10 * i, treeWidth, i == 1 ? 0xff356048 : StationUi.INK);
            StationUi.line(graphics, font, Component.literal(menu.lockReason(selected)), treeX, buttonY - 12, treeWidth, 0xff7c4537);
            return;
        }
        if (SkillTrees.optionalDiscovery(selected)) {
            renderDiscoveries(graphics, selected, rank);
            return;
        }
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

    private void renderGeneralDetails(GuiGraphics graphics) {
        int rank = menu.rank(selected);
        boolean hasNext = rank < selected.maxRank();
        int rows = (buttonY - 47 - detailY) / 10;
        if (rows > 1 && font.split(Component.literal(selected.description()), treeWidth).size() <= rows)
            StationUi.status(graphics, font, Component.literal(selected.description()), treeX, detailY, treeWidth, rows, StationUi.INK);
        else StationUi.line(graphics, font, Component.literal(generalSummary(selected)), treeX, detailY, treeWidth, StationUi.INK);
        String preview = !hasNext && !menu.enabled(selected) ? "Off" : generalBonus(selected, rank);
        if (hasNext) preview += " → " + generalBonus(selected, rank + 1);
        StationUi.line(graphics, font, Component.literal(generalBonusLabel(selected) + ": " + preview),
                treeX, buttonY - 45, treeWidth, 0xff356048);
        long cost = menu.nextCost(selected), wallet = menu.minecraftXp();
        long total = 0;
        for (int i = 0; i < selected.maxRank(); i++) total += selected.nextCost(i);
        String price = (hasNext ? "Next " + number(cost) : "Fully learned") + " · All ranks " + number(total) + " XP";
        String after = hasNext ? cost <= wallet ? "After: " + shortNumber(wallet - cost) + " Minecraft XP"
                : "After: — · need " + number(cost - wallet) + " more XP"
                : "Toggling costs no XP.";
        StationUi.line(graphics, font, Component.literal(price), treeX, buttonY - 33, treeWidth, StationUi.INK);
        StationUi.line(graphics, font, Component.literal(after), treeX, buttonY - 23, treeWidth, StationUi.MUTED);
        String lock = menu.lockReason(selected);
        String status = !hasNext ? menu.enabled(selected) ? "Effect enabled." : "Effect off. Ranks kept."
                : lock.isEmpty() ? "Permanent purchase. No refunds." : lock;
        StationUi.line(graphics, font, Component.literal(status), treeX, buttonY - 12, treeWidth,
                !hasNext || lock.isEmpty() ? StationUi.MUTED : 0xff7c4537);
    }

    private static String generalSummary(SkillTrees.Node node) {
        return switch (node.id()) {
            case "general_breath" -> "A longer underwater air supply.";
            case "general_water_breathing" -> "Breathe underwater while enabled.";
            case "general_clear_water" -> "See farther through water fog.";
            case "general_conditioning" -> "Less hunger while moving.";
            case "general_gentle_steps" -> "Prevents farmland trampling.";
            case "general_quick_meal" -> "Finish eating food sooner.";
            case "general_step" -> "Step up one block. Sneak to pause.";
            case "general_ladder" -> "Hold Jump on a ladder.";
            case "general_mobile_meal" -> "Walk faster while eating.";
            case "general_gather" -> "/copperline gather · Recent drops";
            case "general_familiar" -> "Gather only items you carry.";
            case "general_trail" -> "/copperline trail · Last toss";
            case "general_wayback" -> "/copperline trail mark or back";
            default -> node.description();
        };
    }

    private static String generalBonusLabel(SkillTrees.Node node) {
        return switch (node.id()) {
            case "general_breath" -> "Air supply";
            case "general_water_breathing" -> "Breathing";
            case "general_clear_water" -> "Fog distance";
            case "general_conditioning" -> "Movement exhaustion";
            case "general_gentle_steps" -> "Farmland";
            case "general_quick_meal" -> "Eating time";
            case "general_gather" -> "Radius";
            case "general_mobile_meal" -> "Movement input";
            case "general_ladder" -> "Climb speed";
            case "general_trail" -> "Memory";
            default -> "Bonus";
        };
    }

    private static String generalBonus(SkillTrees.Node node, int rank) {
        if (node.id().equals("general_gather")) return rank == 0 ? "Off" : (1 + rank) + " blocks";
        if (node.id().equals("general_mobile_meal")) return rank == 0 ? "20%" : "50%";
        if (node.id().equals("general_ladder")) return rank == 0 ? "100%" : "125%";
        if (node.id().equals("general_trail")) return rank == 0 ? "Off" : "5 minutes";
        if (node.id().equals("general_water_breathing")) return rank > 0 ? "Unlimited" : "Normal";
        if (node.id().equals("general_gentle_steps")) return rank > 0 ? "Protected" : "Normal";
        if (node.id().equals("general_conditioning") || node.id().equals("general_quick_meal"))
            return rank == 0 ? "0%" : node.formatValue(rank).replace("+", "−");
        return node.formatValue(rank);
    }

    private void renderDiscoveries(GuiGraphics graphics, SkillTrees.Node node, int rank) {
        StationUi.line(graphics, font, text("rewards_short", "Optional rewards by level"),
                treeX, detailY, treeWidth, StationUi.INK);
        boolean compact = buttonY - detailY < 104;
        int y = detailY + 14;
        for (var milestone : SkillTrees.rewardMilestones(node, rank, menu.earned(node.skill()))) {
            boolean known = (menu.discoveryMask(node.skill()) & (1 << (milestone.rank() - 1))) != 0;
            String state = milestone.unlocked() ? known ? "Active" : "Awaiting discovery" : "Locked";
            int color = milestone.unlocked() && known ? 0xff356048 : StationUi.MUTED;
            StationUi.line(graphics, font, Component.literal((compact ? "L" + milestone.tradeRank() + " " : milestone.rank() + ". ") + milestone.reward() + "  ·  " + state), treeX, y, treeWidth, color);
            if (compact) { y += 12; continue; }
            String gate = "Level " + milestone.tradeRank() + " · " + milestone.requirement();
            StationUi.line(graphics, font, Component.literal(gate), treeX + 5, y + 9, treeWidth - 5, StationUi.MUTED);
            y += 19;
        }
        String lock = menu.lockReason(node);
        if (rank < node.maxRank() && !lock.isEmpty() && font.width(lock) > treeWidth) {
            var goal = SkillTrees.rewardMilestones(node, rank, menu.earned(node.skill())).get(rank);
            if (menu.earned(node.skill()) < node.requiredEarned() || SkillTrees.tradeRank(menu.earned(node.skill())) < goal.tradeRank())
                lock = "Requires level " + goal.tradeRank() + " · " + number(node.nextCost(rank)) + " XP";
        }
        StationUi.line(graphics, font, Component.literal(lock.isEmpty() ? "Learn the next reward type below." : lock),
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
        if (general() && (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_PAGE_UP || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_PAGE_DOWN)) {
            changeBranch(keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_PAGE_UP ? -1 : 1);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        var hovered = nodeButtons.stream().filter(button -> button.isMouseOver(mouseX, mouseY)).findFirst();
        if (hovered.isPresent()) showDetails(graphics, details(hovered.get().node), mouseX, mouseY);
        else if (mouseX >= treeX && mouseX < treeX + treeWidth && mouseY >= topPos + 25 && mouseY < topPos + 47)
            showDetails(graphics, general() ? List.of(Component.literal(menu.selected().description()),
                    Component.literal("Wallet: " + number(menu.minecraftXp()) + " Minecraft XP points, not levels."),
                    text("pages", "Change branches with the arrows or Page Up and Page Down."),
                    Component.literal("Uses the same XP as shops and enchanting."),
                    Component.literal("Permanent purchases. Disable an owned ability for free; its ranks stay."),
                    Component.literal("The other eight skills use their own earned practice XP."))
                : List.of(Component.literal(menu.selected().description()),
                    Component.literal("Earned: " + number(menu.earned(menu.selected())) + " skill XP"),
                    Component.literal("Invested: " + number(menu.spent(menu.selected())) + " skill XP"),
                    Component.literal("Available: " + number(menu.available(menu.selected())) + " skill XP"),
                    text("separate", "Minecraft XP for General abilities, shops and enchanting is separate.")), mouseX, mouseY);
        else if (selected != null && mouseX >= treeX && mouseX < treeX + treeWidth && mouseY >= detailY && mouseY < buttonY)
            showDetails(graphics, details(selected), mouseX, mouseY);
    }

    /** Node explanations use the available screen width instead of a narrow widget tooltip that can exceed its height. */
    private void showDetails(GuiGraphics graphics, List<Component> lines, int mouseX, int mouseY) {
        int wrapWidth = Math.min(360, width - 16);
        var wrapped = lines.stream().flatMap(line -> font.split(line, wrapWidth).stream()).toList();
        graphics.renderTooltip(font, wrapped, mouseX, mouseY);
    }

    private List<Component> heartDetails(SkillTrees.Node node) {
        int extra = menu.rank(HeartProgress.COUNT), tier = menu.rank(HeartProgress.STRENGTH);
        boolean count = node.id().equals(HeartProgress.COUNT);
        var player = minecraft.player;
        float hp = player.getMaxHealth();
        String next;
        if (count && extra == HeartProgress.EXTRA) next = "Three rows complete";
        else if (!count && extra < HeartProgress.EXTRA) next = "Unlock all 30 hearts first";
        else if (!HeartProgress.limit(player, node, extra, tier).isEmpty()) next = "Health limit reached";
        else {
            float after = (float)HeartProgress.projected(player, extra + (count ? 1 : 0), tier + (count ? 0 : 1));
            next = "Next  +" + hpText(after - hp) + " HP  →  " + hpText(after) + " HP";
        }
        return List.of(Component.literal((10 + extra) + " hearts  ·  Tier " + tier + "  ·  " + (2 + tier) + " HP/heart"),
            Component.literal(hpText(hp) + " HP  ·  " + next));
    }

    private static String hpText(float hp) {
        return hp == (int)hp ? Integer.toString((int)hp) : Float.toString(hp);
    }

    private List<Component> details(SkillTrees.Node node) {
        if (node.skill() == SkillTrees.Skill.GENERAL) return generalDetails(node);
        if (SkillTrees.optionalDiscovery(node)) return discoveryDetails(node);
        var lines = new ArrayList<Component>();
        int rank = menu.rank(node);
        var benefits = node.benefits(rank);
        boolean multipleBenefits = benefits.size() > 1;
        lines.add(Component.literal(node.name()));
        if (!multipleBenefits) lines.add(Component.literal(node.description()));
        lines.add(Component.literal("Rank " + rank + (node.mastery() ? " / repeatable" : " / " + node.maxRank())));
        boolean hasNext = rank < Integer.MAX_VALUE && (node.mastery() || rank < node.maxRank());
        if (HeartProgress.isHeart(node)) lines.addAll(heartDetails(node));
        else if (multipleBenefits) {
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
        if (node.mastery() && !HeartProgress.isHeart(node)) lines.add(multipleBenefits ? Component.literal("Costs grow; gains shrink.")
            : text("mastery_note", "Repeatable ranks cost more and give smaller bonuses."));
        return lines;
    }

    private List<Component> generalDetails(SkillTrees.Node node) {
        var lines = new ArrayList<Component>();
        int rank = menu.rank(node);
        lines.add(Component.literal(node.name()));
        lines.add(Component.literal(node.description()));
        lines.add(Component.literal("Rank " + rank + " / " + node.maxRank() + " · "
                + (rank == 0 ? "Not learned" : menu.enabled(node) ? "Enabled" : "Disabled")));
        lines.add(Component.literal("Owned " + generalBonusLabel(node).toLowerCase(Locale.ROOT) + ": " + generalBonus(node, rank)));
        long cost = menu.nextCost(node), wallet = menu.minecraftXp();
        if (rank < node.maxRank()) {
            lines.add(Component.literal("Next: " + generalBonus(node, rank + 1) + " · " + number(cost) + " Minecraft XP"));
            lines.add(Component.literal("Wallet: " + number(wallet) + " Minecraft XP points"));
            if (cost <= wallet) lines.add(Component.literal("Balance after purchase: " + number(wallet - cost) + " Minecraft XP"));
            String lock = menu.lockReason(node);
            if (!lock.isEmpty()) lines.add(Component.literal(lock));
        }
        lines.add(text("general_refund", "Permanent purchase. No Minecraft XP refunds."));
        if (rank > 0) lines.add(text("general_toggle", "Enable or disable for free; purchased ranks stay."));
        return lines;
    }

    private List<Component> discoveryDetails(SkillTrees.Node node) {
        var lines = new ArrayList<Component>();
        int rank = menu.rank(node);
        lines.add(Component.literal(node.name() + " · " + rank + " / " + node.maxRank()));
        lines.add(text("optional_rewards", "Optional reward types; no mastery requires this."));
        lines.add(text("discovery_roll", "A successful eligible find has a 25% chance of one extra unlocked reward."));
        for (var milestone : SkillTrees.rewardMilestones(node, rank, menu.earned(node.skill()))) {
            boolean known = (menu.discoveryMask(node.skill()) & (1 << (milestone.rank() - 1))) != 0;
            String state = milestone.unlocked() ? known ? "active" : "awaiting discovery" : "locked";
            lines.add(Component.literal(milestone.reward() + ": rank " + milestone.rank() + ", level " + milestone.tradeRank() + " (" + state + ")"));
            lines.add(Component.literal("  " + milestone.requirement()));
        }
        long cost = node.nextCost(rank);
        if (cost != SkillTrees.UNPAYABLE) lines.add(Component.literal("Next type: " + number(cost) + " " + shortTitle(node.skill()) + " skill XP"));
        String lock = menu.lockReason(node);
        if (!lock.isEmpty()) lines.add(Component.literal(lock));
        lines.add(text("discovery_refund", "Resetting this skill refunds the purchase and removes these reward unlocks."));
        return lines;
    }

    private final class NodeButton extends Button {
        private final SkillTrees.Node node;
        private final ItemStack icon;
        NodeButton(int x, int y, int width, SkillTrees.Node node) {
            super(x, y, width, cardHeight, Component.literal(node.name()), b -> {
                selected = node; confirmingRefund = false; refresh();
            }, DEFAULT_NARRATION);
            this.node = node; icon = icon(node);
            setTooltipDelay(java.time.Duration.ofMillis(250));
        }
        void update() {
            int rank = menu.rank(node);
            setMessage(Component.literal(node.name() + ", rank " + rank + (node.mastery() ? ", repeatable" : " of " + node.maxRank())
                    + (node.skill() == SkillTrees.Skill.GENERAL && rank > 0 ? menu.enabled(node) ? ", enabled" : ", disabled" : "")));
        }
        @Override protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            int rank = menu.rank(node); boolean chosen = selected == node, canLearn = menu.canPurchase(node);
            int edge = chosen || isHoveredOrFocused() ? StationUi.WARNING : StationUi.EDGE;
            boolean general = node.skill() == SkillTrees.Skill.GENERAL;
            int fill = rank > 0 ? general && !menu.enabled(node) ? 0xff65594b : 0xff335f50
                    : canLearn ? 0xff55685a : 0xff6e7165;
            graphics.fill(x, y, x + w, y + h, edge);
            graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
            if (chosen) graphics.fill(x + 2, y + 2, x + 4, y + h - 2, StationUi.WARNING);
            boolean compactGeneral = general && w < 118;
            int textOffset = compactGeneral ? 7 : 25;
            if (!compactGeneral) graphics.renderItem(icon, x + 6, y + (h - 16) / 2);
            StationUi.line(graphics, font, Component.literal(node.name()), x + textOffset, y + (h <= 24 ? 3 : 5), w - textOffset - 4, StationUi.PANEL_TEXT);
            String status = rank + (node.mastery() ? " / ∞" : " / " + node.maxRank());
            if (general && rank > 0) status += menu.enabled(node) ? "  · On" : "  · Off";
            if (general && rank < node.maxRank()) status += "  ·  " + number(node.nextCost(rank)) + " XP";
            if (node.id().equals(HeartProgress.STRENGTH)) status = "Tier " + rank + "  ·  " + (rank + 2) + " HP/heart";
            else if (node.mastery()) status += "  ·  " + (node.benefits(rank).size() > 1 ? "Combined benefits" : node.formatValue(rank));
            if (rank == 0 && !canLearn) status += "  Locked";
            StationUi.line(graphics, font, Component.literal(status), x + textOffset, y + h - 11, w - textOffset - 4,
                    chosen ? StationUi.WARNING : rank > 0 ? StationUi.SUCCESS : StationUi.PANEL_TEXT);
        }
    }

    private static ItemStack icon(SkillTrees.Node node) {
        if (SkillTrees.optionalDiscovery(node)) return new ItemStack(node.skill() == SkillTrees.Skill.MINING ? Items.AMETHYST_SHARD : Items.HONEYCOMB);
        if (node.id().equals(HeartProgress.COUNT)) return new ItemStack(Items.GLISTERING_MELON_SLICE);
        if (node.id().equals("combat_critical_instinct")) return new ItemStack(Items.IRON_SWORD);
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
            case GENERAL -> switch (node.id()) {
                case "general_breath" -> Items.NAUTILUS_SHELL;
                case "general_water_breathing" -> Items.TURTLE_HELMET;
                case "general_clear_water" -> Items.PRISMARINE_CRYSTALS;
                case "general_conditioning" -> Items.LEATHER_BOOTS;
                case "general_gentle_steps" -> Items.WHEAT_SEEDS;
                case "general_quick_meal" -> Items.APPLE;
                case "general_step" -> Items.OAK_STAIRS;
                case "general_ladder" -> Items.LADDER;
                case "general_mobile_meal" -> Items.BREAD;
                case "general_gather" -> Items.HOPPER;
                case "general_familiar" -> Items.CHEST;
                case "general_trail" -> Items.FEATHER;
                case "general_wayback" -> Items.COMPASS;
                default -> Items.EXPERIENCE_BOTTLE;
            };
        });
    }

    private static String shortTitle(SkillTrees.Skill skill) {
        return switch (skill) {
            case MINING -> "Mining"; case HARVEST -> "Harvesting"; case BUILDING -> "Building";
            case EXPLORATION -> "Exploration"; case COMBAT -> "Combat"; case SWORDSMANSHIP -> "Sword";
            case MARKSMANSHIP -> "Marksman"; case DEFENSE -> "Defense"; case GENERAL -> "General";
        };
    }
    private static String number(long value) { return String.format(Locale.ROOT, "%,d", value); }
    /** Small repeatable gains must remain visible even when rounded total bonuses are identical. */
    private static String gain(SkillTrees.Node node, int rank) {
        return gain(node.value(rank + 1) - node.value(rank), node.unit());
    }
    private static String gain(double delta, SkillTrees.Unit unit) {
        if (unit == SkillTrees.Unit.TOGGLE) return delta > 0 ? "Enabled" : "No change";
        if (unit == SkillTrees.Unit.PERCENT) delta *= 100;
        String suffix = switch (unit) {
            case PERCENT -> "%"; case BLOCKS -> " blocks"; case HEALTH -> " health";
            case ARMOR -> " armor"; case TOUGHNESS -> " toughness"; case REWARDS -> " reward types"; case TOGGLE -> "";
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
