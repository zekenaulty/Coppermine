package dev.zythis.coppermine;

import static dev.zythis.coppermine.BuildingSession.Action.*;
import static dev.zythis.coppermine.ConduitDomain.ITEM;
import static dev.zythis.coppermine.VillageBlueprint.PRESS_HOUSE;

import com.simibubi.create.AllItems;
import dev.zythis.coppermine.DirectMillGameTests.Build;
import java.util.UUID;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorkshopCommissionGameTests {
    private static CompoundTag click(ServerPlayer player, CompoundTag menu, BuildingSession.Action action, int index) {
        return BuildingSession.act(player, new BuildingSession.Request(action, menu.getUUID("Session"), index, ""));
    }

    private static WorkshopSetup inspect(Build b, UUID id) {
        var setup = WorkshopService.inspect(b.player, id);
        b.h.assertTrue(setup != null, "Missing installed service");
        b.h.assertTrue(setup.unsafe().isEmpty(), setup.unsafe());
        return setup;
    }

    private static CompoundTag open(Build b, UUID id) {
        var site = CompletedBuilding.find(b.level, id);
        var pos = net.minecraft.core.BlockPos.of(site.data().getLong(BuildingPlaque.KEY));
        var p = b.player;
        p.setPos(Vec3.atBottomCenterOf(pos.relative(site.facing().getOpposite())));
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        var door = new BuildingSession.Door(BuildingSession.Kind.PLAQUE, pos, p.level().dimension().location().toString(), "");
        b.h.assertTrue(door.valid(p, site), "Entrance unavailable " + pos);
        return click(p, BuildingSession.overview(p, door, site, 0, ""), SERVICE, 0);
    }

    private static void running(Build b, WorkshopLot lot, int tier) {
        String issue = WorkshopTrial.check(b.level, lot, b.tier(tier), false);
        b.h.assertTrue(issue.isEmpty(), issue);
    }

    private static UUID register(Build b) {
        b.install(b.first, b.tier(b.end));
        b.first.record(b.player, b.family, new CompoundTag(), "", b.drawing(b.end));
        b.record = VillageCommissions.Villages.in(b.level).workshopAt(WorkshopPlan.anchor(b.first, b.family), b.family);
        b.player.getInventory().selected = 8;
        return b.record.getUUID("BuildingId");
    }

    static void teach(Build b, UUID id) {
        var p = b.player;
        p.getInventory().selected = 7;
        var setup = inspect(b, id);
        WorkshopCommission.supply(p, setup, false);
        for (int i = 0; i < 9; i++) if (!WorkshopCommission.guide(p.getInventory().getItem(i)).isEmpty())
            p.getInventory().selected = i;
        var view = WorkshopService.open(p, setup, null, 0, InteractionHand.MAIN_HAND);
        b.h.assertTrue(!WorkshopCommission.guide(p.getMainHandItem()).isEmpty(), "Missing held plan");
        for (int i = 0; i < setup.line.nodes.size(); i++) {
            if (setup.line.nodes.get(i).ready()) continue;
            view = click(p, view, PASTE, i);
            var updated = view.getCompound("Service");
            b.h.assertTrue(!updated.isEmpty() && !updated.getBoolean("Confirm"), "paste " + i + " " + view.getString("Note"));
        }
        var live = inspect(b, id);
        b.h.assertTrue(live.ready() && live.trained() && p.getMainHandItem().isEmpty(), "filing " + view.getString("Note") + " " + live.state + " " + live.line.nodes.stream().map(n -> n.state()).toList());
    }

    @GameTest(template = "works_lot", batch = "workshop_commission", timeoutTicks = 600)
    public static void pressRestoresOnlyAfterIndividualSetup(GameTestHelper h) {
        var b = new Build(h, PRESS_HOUSE, 2);
        var id = register(b);
        var p = b.player;
        var lot = b.first;
        var stock = b.barrel(lot, 2, 1);
        var target = lot.local(2, 1, 3);
        var pipe = (CopperlineConduitEntity) b.level.getBlockEntity(target);
        pipe.setFacade(Blocks.STONE_BRICKS.defaultBlockState());
        var arm = pipe.port(ITEM, Direction.NORTH);
        var other = pipe.port(ITEM, Direction.UP);
        other.priority = 13;
        var watch = new CompoundTag();
        var pad = (com.simibubi.create.content.logistics.depot.DepotBlockEntity) b.level.getBlockEntity(lot.local(1, 1, 2));
        h.startSequence().thenExecuteAfter(30, () -> {
            inspect(b, id);
            var view = open(b, id);
            var lesson = click(p, view, PASTE, 0);
            var data = lesson.getCompound("Service");
            h.assertTrue(data.getInt("Configured") == 1 && !data.getBoolean("CanRestore") && !arm.extract,
                "unexpected first paste " + data.getString("Fault") + " " + lesson.getString("Note"));
            var denied = click(p, lesson, RESTORE, 0);
            h.assertFalse(denied.getCompound("Service").getBoolean("Confirm"), "bulk first setup");
            h.assertTrue(click(p, lesson, PASTE, 1).isEmpty(), "replayed token");
            for (int i = 1; i < 4; i++) denied = click(p, denied, PASTE, i);
            h.assertTrue(inspect(b, id).trained() && arm.extract && other.priority == 13, "configuration or unrelated port");
            var second = pipe.port(ITEM, Direction.NORTH);
            second.extractChannel = 9;
            var depot = (CopperlineConduitEntity) b.level.getBlockEntity(lot.local(1, 1, 3));
            var exit = depot.port(ITEM, Direction.NORTH);
            exit.insertChannel = 8;
            var preview = click(p, open(b, id), REPAIR, 0);
            h.assertTrue(preview.getCompound("Service").getBoolean("Confirm") && second.extractChannel == 9, "repair preview");
            var repaired = click(p, preview, CONFIRM, 0);
            h.assertTrue(second.extractChannel == 0 && exit.insertChannel == 8, "one arm");
            var reset = click(p, repaired, RESTORE, 0);
            exit.priority = 12;
            var stale = click(p, reset, CONFIRM, 0);
            h.assertTrue(exit.priority == 12 && exit.insertChannel == 8, "stale reset");
            reset = click(p, stale, RESTORE, 0);
            click(p, reset, CONFIRM, 0);
            h.assertTrue(inspect(b, id).ready() && other.priority == 13 && exit.priority == 0, "scoped restore");
            stock.setItem(0, new ItemStack(Items.COPPER_INGOT, 2));
        }).thenWaitUntil(() -> h.assertTrue(stock.countItem(AllItems.COPPER_SHEET.get()) == 2, "restored route did not deliver"))
        .thenExecuteAfter(30, () -> {
            // Leave room for one of two staged sheets. The next refused pull must not hide the first arrival.
            for (int i = 0; i < stock.getContainerSize(); i++) {
                if (stock.getItem(i).isEmpty()) stock.setItem(i, new ItemStack(Items.DIRT, 64));
                else stock.getItem(i).setCount(63);
            }
            watch.merge(open(b, id));
        }).thenExecuteAfter(2, () -> pad.setHeldItem(AllItems.COPPER_SHEET.asStack(2)))
        .thenExecuteAfter(65, () -> {
            var result = click(p, watch, SERVICE, 0).getCompound("Service");
            h.assertTrue(result.getInt("Accepted") == 1 && result.getBoolean("DeliveryBlocked")
                && result.getBoolean("Delivering") && result.getBoolean("Blocked")
                && stock.countItem(AllItems.COPPER_SHEET.get()) == 64 && pad.getHeldItem().getCount() == 1,
                "arrival and blockage must survive the same refresh");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_commission", timeoutTicks = 600)
    public static void switchInstalledJob(GameTestHelper h) {
        var b = new Build(h, PRESS_HOUSE, 3);
        var id = register(b);
        var sample = new CompoundTag();
        h.startSequence().thenExecuteAfter(30, () -> {
            teach(b, id);
            var menu = open(b, id);
            var first = menu.getCompound("Service");
            h.assertTrue(first.getBoolean("Watching") && !first.contains("CheckTicks") && !first.contains("Accepted")
                && first.getString("Receiver").endsWith(b.first.local(2, 1, 2).toShortString()), "invented delivery on open");
            menu = click(b.player, menu, SERVICE, 0);
            var now = menu.getCompound("Service");
            h.assertTrue(now.contains("CheckTicks") && now.getInt("CheckTicks") == 0, "same-tick refresh");
            var table = (ProjectTableEntity) b.level.getBlockEntity(b.first.local(1, 1, 0));
            table.setItem(0, new ItemStack(Items.STICK));
            menu = click(b.player, menu, JOB, 6);
            var refusal = menu.getCompound("Service");
            h.assertTrue(refusal.getBoolean("Busy") && refusal.getString("Next").contains("Retry")
                && !refusal.getBoolean("Confirm") && table.getItem(0).is(Items.STICK)
                && inspect(b, id).job.key().equals("copper_sheet"), "busy switch encouraged refilling the old job");
            table.setItem(0, ItemStack.EMPTY);
            for (int i : new int[]{1, 2, 3, 4, 5, 6, 0}) {
                var jobs = menu.getCompound("Service").getList("Jobs", net.minecraft.nbt.Tag.TAG_COMPOUND);
                String bill = jobs.getCompound(i).getString("Bill");
                h.assertTrue(bill.isEmpty() == (i != 6), "bill on wrong job " + i);
                var preview = click(b.player, menu, JOB, i);
                h.assertTrue(preview.getCompound("Service").getBoolean("Confirm"), "proposal " + i + " " + preview.getString("Note"));
                menu = click(b.player, preview, CONFIRM, 0);
                var check = inspect(b, id);
                var service = menu.getCompound("Service");
                h.assertTrue(service.getBoolean("Watching") && !service.contains("CheckTicks") && !service.contains("Accepted")
                    && service.getString("Receiver").endsWith((i == 6 ? b.first.local(2, 3, 0)
                        : i >= 4 ? b.first.local(-1, 1, 0) : b.first.local(2, 1, 2)).toShortString()),
                    "reading or wrong receiver carried over after switch " + i);
                h.assertTrue(menu.getCompound("Service").getString("Bill").equals(bill)
                    && (i != 6 || preview.getCompound("Service").getString("Preview").contains(bill)),
                    "job, confirmation and active bill disagree");
                h.assertTrue(check.ready() && check.job.key().equals(check.jobs.get(i).key()), "switch " + i + " " + menu.getString("Note"));
            }
            sample.merge(menu);
        }).thenExecuteAfter(12, () -> {
            var next = click(b.player, sample, SERVICE, 0);
            var partial = next.getCompound("Service");
            h.assertTrue(partial.getInt("CheckTicks") == 11 && partial.getInt("CheckLimit") == 200
                && partial.getInt("Accepted") == 0, "wrong partial sample");
            sample.merge(next);
        }).thenExecuteAfter(210, () -> {
            var next = click(b.player, sample, SERVICE, 0);
            var full = next.getCompound("Service");
            h.assertTrue(full.getInt("CheckTicks") == 200 && full.getInt("Accepted") == 0 && full.getBoolean("Watching"),
                "late refresh extended the sample or stopped checking");
            var stock = b.barrel(b.first, 2, 1);
            var data = stock.saveCustomOnly(b.level.registryAccess());
            new net.minecraft.world.LockCode("private").addToTag(data);
            stock.loadCustomOnly(data, b.level.registryAccess());
            var locked = click(b.player, next, SERVICE, 0).getCompound("Service");
            h.assertTrue(locked.getBoolean("CheckAccess") && !locked.getBoolean("Watching")
                && !locked.contains("CheckTicks") && !locked.contains("Accepted"), "reported across a lock");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_commission", timeoutTicks = 600)
    public static void directBuilderPlanSurvivesInterruption(GameTestHelper h) {
        var b = new Build(h, PRESS_HOUSE, 2);
        b.starter();
        b.extend(2);
        var source = CompletedBuilding.idOf(b.record);
        var p = b.player;
        h.startSequence().thenWaitUntil(() -> running(b, b.first, 2)).thenExecute(() -> {
            WorkshopCommission.upgradeTick(p, b.ledger().getCompound(MillUpgrade.KEY));
            var menu = open(b, source);
            for (int i = 0; i < 4; i++) {
                menu = click(p, menu, PASTE, i);
                var state = menu.getCompound("Service");
                h.assertTrue(state.getInt("Configured") == i + 1, "step " + i + " · " + state.getString("Fault")
                    + " / " + menu.getString("Note") + " / " + state.getString("Preview"));
            }
            finish(b, 2);
            b.checkBill(2);
            p.getInventory().selected = 7;
            b.direct();
        }).thenWaitUntil(() -> running(b, b.other, 2)).thenExecute(() -> {
            var id = CompletedBuilding.idOf(b.ticket);
            var plot = Blueprints.active(b.ledger());
            Blueprints.refresh(p, plot);
            var setup = inspect(b, id);
            h.assertTrue(!setup.trained() && b.site().isEmpty(), "new shop borrowed setup");
            var plan = p.getMainHandItem();
            h.assertTrue(WorkshopCommission.current(p, plan, setup.site), "plan after paid shell " + plot.getString("MillIssue"));
            var player2 = VillageBoardGameTests.viewer(b.level, "OtherPress");
            player2.setGameMode(GameType.SURVIVAL);
            h.assertTrue(WorkshopService.inspect(player2, id) == null && !WorkshopCommission.current(player2, plan, setup.site),
                "foreign user could change setup");
            var target = b.other.local(2, 1, 3);
            p.setPos(Vec3.atBottomCenterOf(b.other.local(2, 1, 4)));
            WorkshopCommission.use(p, InteractionHand.MAIN_HAND, target);
            h.assertTrue(inspect(b, id).line.nodes.getFirst().ready(), "physical paste");
            var saved = plot.copy();
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            b.ledger().put(Blueprints.PERSONAL, saved);
            p.setPos(Vec3.atBottomCenterOf(b.other.ground().above()));
            h.assertTrue(WorkshopCommission.recover(p, b.other.ground()), "corner recovery");
            var resumed = inspect(b, id);
            h.assertFalse(WorkshopCommission.current(p, plan, resumed.site), "old paper remains current");
            var view = WorkshopService.open(p, resumed, null, 0, InteractionHand.MAIN_HAND);
            h.assertTrue(view.getCompound("Service").getInt("Configured") == 1, "lost partial setup");
            for (int i = 1; i < 4; i++) view = click(p, view, PASTE, i);
            h.assertTrue(view.getCompound("Service").getString("Next").contains("automatically"),
                "direct print sent to manual Finish " + view.getCompound("Service").getString("Next"));
            Blueprints.refresh(p, saved);
            h.assertTrue(p.getMainHandItem().isEmpty() && inspect(b, id).site.installed(), "carried plan survived " + p.getMainHandItem() + " " + saved.getString("MillIssue") + view.getString("Note"));
            b.finish();
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_commission", timeoutTicks = 600)
    public static void upgradeAddsOnlyThreeConnections(GameTestHelper h) {
        var b = new Build(h, PRESS_HOUSE, 3);
        b.starter();
        b.extend(2);
        var id = CompletedBuilding.idOf(b.record);
        h.startSequence().thenExecuteAfter(30, () -> {
            var ticket = b.ledger().getCompound(MillUpgrade.KEY);
            WorkshopCommission.upgradeTick(b.player, ticket);
            var menu = open(b, id);
            h.assertTrue(menu.getCompound("Service").getInt("Total") == 4, "new work without new print");
            for (int i = 0; i < 4; i++) menu = click(b.player, menu, PASTE, i);
        }).thenWaitUntil(() -> running(b, b.first, 2)).thenExecute(() -> {
            finish(b, 2);
            b.extend(3);
        }).thenExecuteAfter(30, () -> {
            var ticket = b.ledger().getCompound(MillUpgrade.KEY);
            WorkshopCommission.upgradeTick(b.player, ticket);
            var menu = open(b, id);
            var data = menu.getCompound("Service");
            h.assertTrue(data.getInt("Configured") == 4 && data.getInt("Total") == 7 && !data.getBoolean("CanRestore"),
                "wrong upgrade state " + data.getString("Fault") + " " + data.getInt("Configured"));
            menu = click(b.player, menu, RESTORE, 0);
            h.assertFalse(menu.getCompound("Service").getBoolean("Confirm"), "first setup bypassed");
            for (int i = 4; i < 7; i++) menu = click(b.player, menu, PASTE, i);
        }).thenWaitUntil(() -> running(b, b.first, 3)).thenExecute(() -> {
            finish(b, 3);
            h.assertTrue(inspect(b, id).trained(), "setup not filed on upgrade");
        }).thenSucceed();
    }

    private static void finish(Build b, int tier) {
        b.player.setPos(Vec3.atBottomCenterOf(b.first.local(2, 1, 0)));
        b.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
        var menu = MillUpgrade.open(b.player, WorkshopPlan.anchor(b.first, b.family), b.route);
        b.h.assertTrue(menu.hasUUID("Token") && menu.getBoolean("Ready"), "Finish not available " + menu.getString("Status"));
        b.h.assertTrue(MillUpgrade.choose(b.player, new MillUpgrade.Choice(menu.getUUID("Token"), 21)), "finish declined");
        b.h.assertTrue(b.record.getInt("Stage") == tier, "wrong stage");
    }

    @GameTest(template = "works_lot", batch = "workshop_commission", timeoutTicks = 600)
    public static void privateCopyRotatesWithIndependentSettings(GameTestHelper h) {
        var b = new Build(h, PRESS_HOUSE, 2);
        var id = register(b);
        var lot = WorkshopLot.of(PRESS_HOUSE, b.other.local(4, 0, 8), Direction.NORTH);
        h.startSequence().thenWaitUntil(() -> running(b, b.first, 2)).thenExecute(() -> {
            teach(b, id);
            var saved = WorkshopCapture.inspect(b.player, CompletedBuilding.find(b.level, id), false);
            h.assertTrue(saved.issue().isEmpty(), saved.issue());
            String message = WorkshopDesign.save(b.player, "Ash", saved.drawing());
            h.assertTrue(message.startsWith("Saved"), message);
            var row = SchematicShelf.catalog(b.player).getList("Rows", 10).stream().map(CompoundTag.class::cast)
                .filter(r -> r.getBoolean(WorkshopDesign.KEY)).findFirst().orElseThrow();
            b.ticket = b.anchor(lot, row.getString("Key"));
            b.install(lot, b.tier(2));
        }).thenWaitUntil(() -> running(b, lot, 2)).thenExecute(() -> {
            var plot = Blueprints.active(b.ledger());
            Blueprints.refresh(b.player, plot);
            var copy = CompletedBuilding.idOf(b.ticket);
            var setup = inspect(b, copy);
            h.assertFalse(setup.trained() || copy.equals(id), "copied old settings or identity");
            var at = lot.local(2, 1, 3);
            var pipe = (CopperlineConduitEntity) b.level.getBlockEntity(at);
            teach(b, copy);
            Blueprints.refresh(b.player, plot);
            h.assertTrue(inspect(b, copy).site.installed() && pipe.port(ITEM, Direction.SOUTH).extract
                && !pipe.port(ITEM, Direction.NORTH).extract && inspect(b, id).ready(), "private orientation");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_commission", timeoutTicks = 800)
    public static void clockmakerWithoutSamples(GameTestHelper h) {
        var b = new Build(h, PRESS_HOUSE, 2);
        var id = register(b);
        var lot = b.first;
        h.startSequence().thenExecuteAfter(30, () -> {
            teach(b, id);
            for (var cell : WorkshopClockmaker.plan().oriented(lot.forward())) {
                var at = lot.ground().offset(cell.offset());
                if (!cell.matches(b.level, at)) {
                    h.assertTrue(b.level.isEmptyBlock(at), "bench collision " + at);
                    b.level.setBlockAndUpdate(at, cell.sample());
                }
            }
        }).thenExecuteAfter(20, () -> {
            var setup = inspect(b, id);
            h.assertTrue(!setup.trained() && setup.line.nodes.size() == 12, "bench setup count");
            teach(b, id);
        }).thenWaitUntil(() -> h.assertTrue(WorkshopClockmaker.ready(b.level, lot), WorkshopClockmaker.issue(b.level, lot))).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_commission", timeoutTicks = 700)
    public static void inFlightSwitchAndChargedBasin(GameTestHelper h) {
        var b = new Build(h, PRESS_HOUSE, 3);
        var id = register(b);
        var p = b.player;
        var lot = b.first;
        var probe = new CompoundTag();
        var depot = (com.simibubi.create.content.logistics.depot.DepotBlockEntity) b.level.getBlockEntity(lot.local(1, 1, 2));
        var supply = (net.minecraft.world.level.block.entity.BarrelBlockEntity) b.level.getBlockEntity(lot.local(-1, 1, 4));
        var goods = (net.minecraft.world.level.block.entity.BarrelBlockEntity) b.level.getBlockEntity(lot.local(-1, 1, 0));
        var menu = new CompoundTag();
        h.startSequence().thenWaitUntil(() -> running(b, lot, 3)).thenExecute(() -> {
            teach(b, id);
            var proposed = click(p, open(b, id), JOB, 4);
            depot.setHeldItem(new ItemStack(Items.COPPER_INGOT));
            var wait = click(p, proposed, CONFIRM, 0);
            h.assertTrue(wait.getString("Note").contains("Depot") && depot.getHeldItem().is(Items.COPPER_INGOT)
                && inspect(b, id).job.key().equals("copper_sheet"), "reconfigured with a pending ingot " + wait.getString("Note"));
        }).thenWaitUntil(() -> h.assertTrue(b.barrel(lot, 2, 1).countItem(AllItems.COPPER_SHEET.get()) == 1,
            "paid ingot lost during transition")).thenWaitUntil(() -> {
            var busy = inspect(b, id).order.busy;
            h.assertTrue(busy.isEmpty(), busy);
        }).thenExecute(() -> {
            var review = click(p, open(b, id), JOB, 4);
            h.assertTrue(review.getCompound("Service").getBoolean("Confirm"), "no proposal " + review.getString("Note"));
            var live = click(p, review, CONFIRM, 0);
            h.assertTrue(inspect(b, id).job.key().equals("deepslate"), "switch failed " + live.getString("Note"));
            menu.merge(live);
            String error = WorkshopTrial.check(b.level, lot, b.tier(3), true);
            h.assertTrue(error.isEmpty(), error);
            WorkshopTrial.arm(b.level, lot, b.tier(3), probe);
            supply.setItem(0, new ItemStack(Items.STONE, 2));
            supply.setItem(1, new ItemStack(Items.GRAVEL));
        }).thenWaitUntil(() -> {
            h.assertTrue(goods.countItem(Items.COBBLED_DEEPSLATE) == 1, "deepslate delivery");
            var wait = WorkshopTrial.remaining(b.level, lot, b.tier(3), probe);
            h.assertTrue(wait.isEmpty(), wait);
        }).thenExecute(() -> {
            WorkshopTrial.clear(b.level, lot, b.tier(3), probe);
            var reading = click(p, menu, SERVICE, 0).getCompound("Service");
            h.assertTrue(reading.getBoolean("Delivering") && reading.getInt("Accepted") == 1
                && reading.getInt("CheckTicks") > 0 && !reading.getBoolean("Blocked"), "delivery status " + reading.getString("Fault"));
            h.assertTrue(supply.isEmpty() && b.barrel(lot, 2, 1).countItem(AllItems.COPPER_SHEET.get()) == 1, "stock accounting");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_commission", timeoutTicks = 700)
    public static void heatedReceiptAndIndividualFilterRepair(GameTestHelper h) {
        var b = new Build(h, PRESS_HOUSE, 3);
        var id = register(b);
        var p = b.player;
        var lot = b.first;
        // III shows a Hearth. Simulate an upgrade that kept the accepted II floor.
        b.level.setBlockAndUpdate(lot.local(-1, 0, 2), Blocks.STONE_BRICKS.defaultBlockState());
        var ticket = new CompoundTag();
        var at = lot.local(-1, 1, 3);
        var feed = (CopperlineConduitEntity) b.level.getBlockEntity(at);
        var take = feed.port(ITEM, Direction.SOUTH);
        var send = feed.port(ITEM, Direction.NORTH);
        var supply = (net.minecraft.world.level.block.entity.BarrelBlockEntity) b.level.getBlockEntity(lot.local(-1, 1, 4));
        var goods = (net.minecraft.world.level.block.entity.BarrelBlockEntity) b.level.getBlockEntity(lot.local(-1, 1, 0));
        h.startSequence().thenWaitUntil(() -> running(b, lot, 3)).thenExecute(() -> {
            teach(b, id);
            var chosen = click(p, click(p, open(b, id), JOB, 5), CONFIRM, 0);
            var data = chosen.getCompound("Service");
            h.assertTrue(data.getString("JobKey").equals("netherrack") && data.getString("Fault").contains("Kindled"),
                "cold hot job " + data.getString("Fault"));
            take.extractChannel = 9;
            send.priority = 41;
            var preview = click(p, open(b, id), REPAIR, 2);
            String change = preview.getCompound("Service").getString("Preview");
            h.assertTrue(change.contains("custom") && change.contains("cyan #10"), "unclear swatch " + change);
            click(p, preview, CONFIRM, 0);
            h.assertTrue(take.extractChannel == 2 && send.priority == 41, "same conduit customization lost");
            var heater = lot.local(-1, 0, 2);
            b.level.setBlockAndUpdate(heater, SolarThermalContent.HEARTH.get().defaultBlockState());
        }).thenWaitUntil(() -> {
            var setup = inspect(b, id);
            h.assertTrue(setup.order.heat.isEmpty(), setup.order.heat);
        }).thenExecute(() -> {
            WorkshopTrial.arm(b.level, lot, b.tier(3), ticket);
        }).thenExecuteAfter(220, () -> {
            h.assertFalse(WorkshopTrial.remaining(b.level, lot, b.tier(3), ticket).isEmpty(), "empty cycle passed");
            supply.setItem(0, new ItemStack(Items.COBBLESTONE, 2));
            supply.setItem(1, new ItemStack(Items.REDSTONE));
            supply.setItem(2, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(Copperline.id("coal_dust"))));
        }).thenWaitUntil(() -> {
            h.assertTrue(goods.countItem(Items.NETHERRACK) == 2, "missing heated delivery");
            var issue = WorkshopTrial.remaining(b.level, lot, b.tier(3), ticket);
            h.assertTrue(issue.isEmpty(), issue);
        }).thenExecute(() -> {
            WorkshopTrial.clear(b.level, lot, b.tier(3), ticket);
            b.level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
            var broken = open(b, id).getCompound("Service");
            h.assertTrue(broken.getBoolean("Commissioned") && !broken.getBoolean("CanRestore")
                && !broken.getString("Fault").isEmpty(), "hardware loss erased setup");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_commission", timeoutTicks = 2300)
    public static void orderTableConsumesPaidStockThroughItsTwoFaces(GameTestHelper h) {
        var b = new Build(h, PRESS_HOUSE, 3);
        var id = register(b);
        var p = b.player;
        var lot = b.first;
        var table = (ProjectTableEntity) b.level.getBlockEntity(lot.local(1, 1, 0));
        var stock = b.barrel(lot, 2, 1);
        var goods = (net.minecraft.world.level.block.entity.BarrelBlockEntity) b.level.getBlockEntity(lot.local(2, 3, 0));
        var input = MachineItemSides.Face.fromWorld(table.front(), lot.forward());
        var output = MachineItemSides.Face.TOP;
        var spare = MachineItemSides.Face.BOTTOM;
        var ticket = new CompoundTag();
        h.startSequence().thenWaitUntil(() -> running(b, lot, 3)).thenExecute(() -> {
            teach(b, id);
            table.setSideMode(spare, ProjectTableEntity.PortMode.DISABLED);
            table.setTransfer(input, StationItemTransfer.FROM_BLOCK);
            var blocked = click(p, open(b, id), JOB, 6);
            h.assertTrue(!blocked.getCompound("Service").getBoolean("Confirm") &&
                table.transferFlow(input) != 0 && !table.isPinned(), "active table transfer overwritten");
            table.setTransfer(input, 0);
            var preview = click(p, open(b, id), JOB, 6);
            var details = preview.getCompound("Service").getString("Preview");
            h.assertTrue(details.contains("crafted output") && details.contains("to input"), "table roles missing " + details);
            table.setSideMode(input, ProjectTableEntity.PortMode.DISABLED);
            var stale = click(p, preview, CONFIRM, 0);
            h.assertTrue(!table.isPinned() && table.sideMode(input) == ProjectTableEntity.PortMode.DISABLED,
                "stale proposal changed the table");
            click(p, click(p, stale, JOB, 6), CONFIRM, 0);
            h.assertTrue(table.sideMode(input) == ProjectTableEntity.PortMode.INPUT
                && table.sideMode(output) == ProjectTableEntity.PortMode.CRAFTED_OUTPUT
                && table.sideMode(spare) == ProjectTableEntity.PortMode.DISABLED && table.isPinned(), "table face selection");
            for (var sample : WorkshopOrder.installedPattern(b.level)) {
                if (sample.isEmpty() || sample.is(AllItems.COPPER_SHEET.get())) continue;
                h.assertTrue(table.depositDrawer(-1, sample.copyWithCount(2), false).isEmpty(), "stocking fixture");
            }
            WorkshopTrial.arm(b.level, lot, b.tier(3), ticket);
            stock.setItem(0, new ItemStack(Items.COPPER_INGOT, 8));
        }).thenWaitUntil(() -> {
            h.assertTrue(goods.countItem(SolarThermalContent.CONDUIT_ITEM.get()) >= 8, "first paid order");
            String issue = WorkshopTrial.remaining(b.level, lot, b.tier(3), ticket);
            h.assertTrue(issue.isEmpty(), issue);
        }).thenExecute(() -> WorkshopTrial.clear(b.level, lot, b.tier(3), ticket)).thenWaitUntil(() -> {
            h.assertTrue(goods.countItem(SolarThermalContent.CONDUIT_ITEM.get()) == 16,
                "paid orders · stock " + stock.countItem(Items.COPPER_INGOT) + " depot "
                + ((com.simibubi.create.content.logistics.depot.DepotBlockEntity) b.level.getBlockEntity(lot.local(1, 1, 2))).getHeldItem()
                + " sheets " + table.physicalSupply(AllItems.COPPER_SHEET.asStack()) + " groups " + table.occupiedDrawerGroups()
                + " craft " + ProjectAutoCraft.peek(table) + " goods " + goods.countItem(SolarThermalContent.CONDUIT_ITEM.get())
                + " elapsed " + h.getTick());
        }).thenExecute(() -> {
            h.assertTrue(stock.isEmpty() && table.bufferedCraft().isEmpty() && table.occupiedDrawerGroups() == 0, "unpaid order or lost stock");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_commission")
    public static void boardNeedsMachineReachAtOpenAndCommit(GameTestHelper h) {
        var b = new Build(h, PRESS_HOUSE, 2);
        var id = register(b);
        var site = CompletedBuilding.find(b.level, id);
        var p = b.player;
        var board = b.first.ground().north(2).above();
        b.level.setBlockAndUpdate(board, VillageBoardContent.BOARD.get().defaultBlockState());
        var door = new BuildingSession.Door(BuildingSession.Kind.BOARD, board, b.level.dimension().location().toString(),
            VillageCommissions.settlementAt(b.level, board));
        var far = Vec3.atBottomCenterOf(board.north(4));
        var near = Vec3.atBottomCenterOf(b.first.local(2, 1, 0));
        h.startSequence().thenWaitUntil(() -> running(b, b.first, 2)).thenExecute(() -> {
            p.setPos(far);
            h.assertTrue(door.valid(p, site) && !p.canInteractWithBlock(site.machine(), 1), "distant board fixture");
            var summary = BuildingSession.overview(p, door, site, 0, "");
            h.assertTrue(!summary.contains("Service") && click(p, summary, SERVICE, 0).isEmpty(), "distant service opening");
            p.setPos(near);
            var menu = click(p, BuildingSession.overview(p, door, site, 0, ""), SERVICE, 0);
            h.assertTrue(menu.getCompound("Service").getBoolean("CanBack"), "nearby board unavailable");
            p.setPos(far);
            h.assertTrue(click(p, menu, PASTE, 0).isEmpty() && !inspect(b, id).line.nodes.getFirst().ready(), "distant paste");
        }).thenSucceed();
    }
}
