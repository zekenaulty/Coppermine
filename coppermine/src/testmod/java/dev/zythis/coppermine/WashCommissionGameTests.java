package dev.zythis.coppermine;

import static dev.zythis.coppermine.BuildingSession.Action.*;
import static dev.zythis.coppermine.WashHouseJobs.item;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import dev.zythis.coppermine.WashOrderGameTests.Line;
import dev.zythis.coppermine.WorkshopActions.Change;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WashCommissionGameTests {
    /** The starter fixture already ran the crank. Collect, sign and pay the actual table drawing. */
    static void firstChamber(GameTestHelper h, WorkshopLot lot, ServerPlayer player) {
        var level = h.getLevel();
        var plate = lot.local(1, 1, 2);
        player.setPos(Vec3.atBottomCenterOf(lot.local(1, 1, 0)));
        player.setShiftKeyDown(false);
        var lip = Vec3.atBottomCenterOf(plate).relative(lot.forward().getOpposite(), .35).add(0, .8, 0);
        var hit = level.clip(new ClipContext(player.getEyePosition(), lip,
            ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        h.assertTrue(plate.equals(hit.getBlockPos()) && player.getMainHandItem().isEmpty(), "cannot collect wash");
        player.gameMode.useItemOn(player, level, player.getMainHandItem(), MAIN_HAND, hit);
        h.assertTrue(player.getInventory().countItem(item("washed_iron_grain")) == 2
            && !Copperline.has(player, FanCommission.WET), "collection should leave a readable plate");
        var at = lot.local(1, 1, -2);
        level.setBlockAndUpdate(at, ProjectTableContent.BLOCK.get().defaultBlockState());
        var table = (ProjectTableEntity) level.getBlockEntity(at);
        // Build the expected grid independently. Easy intentionally leaves the top left empty.
        var profile = IndustrialProfile.active(level.getServer());
        var corner = switch (profile) {
            case EASY -> ItemStack.EMPTY;
            case NORMAL -> new ItemStack(Items.GLASS);
            case EXPERT -> new ItemStack(item("ceramic_seal"));
            case EXTREME -> new ItemStack(item("thermal_regulator"));
        };
        table.setItem(0, corner.copy());
        for (int slot : new int[]{1, 3, 5, 7}) table.setItem(slot, AllBlocks.ENCASED_FAN.asStack());
        table.setItem(2, AllBlocks.FLUID_TANK.asStack());
        table.setItem(4, AllBlocks.DEPOT.asStack());
        table.setItem(6, AllBlocks.FLUID_PIPE.asStack());
        table.setItem(8, AllBlocks.FLUID_PIPE.asStack());
        h.assertTrue(new ProjectTableMenu(45, player.getInventory(), table).getSlot(0).getItem().isEmpty(),
            "machine available before reading the plate");
        player.getInventory().selected = 8;
        player.setItemInHand(MAIN_HAND, new ItemStack(Items.PAPER));
        player.setShiftKeyDown(true);
        player.gameMode.useItemOn(player, level, player.getMainHandItem(), MAIN_HAND, hit);
        player.setShiftKeyDown(false);
        h.assertTrue(Copperline.has(player, FanCommission.WET) && player.getMainHandItem().is(Items.PAPER),
            "first wash did not sign the Chamber drawing");
        var fourth = table.removeItemNoUpdate(7);
        h.assertTrue(fourth.is(AllBlocks.ENCASED_FAN.asItem()) && fourth.getCount() == 1
            && new ProjectTableMenu(46, player.getInventory(), table).getSlot(0).getItem().isEmpty(),
            "Chamber with only three fans on " + profile.id());
        table.setItem(7, fourth);
        var menu = new ProjectTableMenu(47, player.getInventory(), table);
        player.containerMenu = menu;
        menu.clicked(0, 0, ClickType.PICKUP, player);
        h.assertTrue(menu.getCarried().is(FanModuleContent.WASHING_CHAMBER.get().asItem())
            && menu.getCarried().getCount() == 1 && Copperline.has(player, "fanworks/made_chamber"), "missing paid Chamber");
        for (int i = 0; i < 9; ++i) h.assertTrue(table.getItem(i).isEmpty(), "unspent part " + i);
        LogUtils.getLogger().info("WASH971 Chamber profile={} corner={} fans=4 grain=2 paid=1", profile.id(), corner);
        player.closeContainer();
    }

    static void commission(GameTestHelper h, ServerPlayer player, UUID id, boolean upgrade) {
        var setup = WorkshopService.inspect(player, id);
        h.assertTrue(setup != null && setup.unsafe().isEmpty(), "missing or unsafe Wash site");
        boolean redirect = upgrade && setup.site.plan().stage() == 5;
        int confirmations = 0;
        for (int i = 0; i < setup.line.nodes.size(); i++) {
            var node = setup.line.nodes.get(i);
            if (node.ready()) continue;
            var paste = new Change(PASTE, i);
            var reply = WorkshopActions.run(player, setup, paste, false);
            if (redirect && node.target().key().equals("wash.charge")) {
                h.assertTrue(paste.equals(reply.preview()) && reply.note().contains("up face, rule 1 · send")
                    && reply.note().contains("down face, rule 1 · take") && !WorkshopService.inspect(player, id).line.nodes.get(i).ready(),
                    "IV wet outlet changed without a kiln preview " + reply.note());
                confirmations++;
                reply = WorkshopActions.run(player, setup, paste, true);
            }
            setup = WorkshopService.inspect(player, id);
            h.assertTrue(reply.preview() == null && setup != null && setup.line.nodes.get(i).ready(),
                node.target().key() + " " + reply.note());
        }
        h.assertTrue(setup.ready() && setup.trained() && confirmations == (redirect ? 1 : 0),
            "missing Wash connection or unexpected redirection");
    }

    static final class Site {
        final Line line;
        final UUID id = UUID.randomUUID();
        final ServerPlayer player;
        final CompoundTag record;

        Site(Line line) {
            this(line, IntegratedKilnGameTests.actor(line.h, line.lot.local(2, 1, 0)));
        }

        Site(Line line, ServerPlayer owner) {
            this.line = line;
            player = owner;
            player.setGameMode(GameType.SURVIVAL);
            var ticket = new CompoundTag();
            Copperline.child(ticket, Blueprints.PAPER).putUUID("BuildingId", id);
            line.lot.record(player, line.plan.family(), ticket, "");
            record = VillageCommissions.Villages.in(line.h.getLevel()).workshop(id);
            record.putString("Branch", line.plan.branch());
            record.putInt("Stage", line.plan.stage());
        }

        WorkshopSetup view() {
            var setup = WorkshopService.inspect(player, id);
            line.h.assertTrue(setup != null, "missing registered Wash House");
            return setup;
        }

        void change(BuildingSession.Action action, int index) {
            var choice = new Change(action, index);
            var review = WorkshopActions.run(player, view(), choice, false);
            line.h.assertTrue(choice.equals(review.preview()), "no preview " + review.note());
            var result = WorkshopActions.run(player, view(), choice, true);
            line.h.assertTrue(result.preview() == null && view().trained(), result.note());
        }

        int index(String job) {
            var choices = view().jobs;
            for (int i = 0; i < choices.size(); i++) if (choices.get(i).key().equals(job)) return i;
            throw new AssertionError("missing order " + job);
        }

        void job(String key) {
            change(JOB, index(key));
            line.h.assertTrue(view().job.key().equals(key) && view().ready(), "job did not take " + key);
        }

        void selectPlan() {
            for (int slot = 0; slot < 9; slot++) {
                if (WorkshopCommission.current(player, player.getInventory().getItem(slot), view().site)) {
                    player.getInventory().selected = slot;
                    return;
                }
            }
            line.h.fail("No current plan in the hotbar");
        }

        void teach(boolean lose) {
            var h = line.h;
            var setup = view();
            h.assertTrue(setup.unsafe().isEmpty() && !setup.trained(), "unsafe " + setup.unsafe());
            WorkshopCommission.supply(player, setup, false);
            selectPlan();
            var menu = WorkshopService.open(player, view(), null, 0, MAIN_HAND);
            for (int i = 0; i < setup.line.nodes.size(); i++) {
                var target = view().line.nodes.get(i);
                if (target.ready()) continue;
                menu = BuildingSession.act(player, new BuildingSession.Request(PASTE, menu.getUUID("Session"), i, ""));
                h.assertTrue(menu.contains("Service") && view().line.nodes.get(i).ready(),
                    "paste " + target.target().key() + " " + menu.getString("Note"));
                if (i == 0 && lose) {
                    h.assertFalse(view().trained(), "bulk setup");
                    var lost = player.getInventory().removeItemNoUpdate(player.getInventory().selected);
                    WorkshopActions.run(player, view(), new Change(REISSUE, 0), false);
                    selectPlan();
                    menu = WorkshopService.open(player, view(), null, 0, MAIN_HAND);
                    h.assertTrue(!WorkshopCommission.current(player, lost, view().site)
                        && WorkshopCommission.current(player, player.getMainHandItem(), view().site)
                        && view().line.nodes.getFirst().ready(), "wrong serial or lost work");
                }
            }
            h.assertTrue(view().ready() && view().trained() && player.getInventory().countItem(
                VillageBoardContent.BLUEPRINT.get()) == 0, "unfinished or unfiled plan " + view().unsafe());
        }
    }

    @GameTest(template = "works_lot", batch = "wash_setup", timeoutTicks = 1500)
    public static void interruptionSwitchIndividualRepairAndRestore(GameTestHelper h) {
        var line = new Line(h, 3, Direction.WEST);
        var site = new Site(line);
        var level = h.getLevel();
        var face = line.lot.forward();
        var split = (CopperlineConduitEntity) level.getBlockEntity(line.lot.local(1, 1, 1));
        var feed = (CopperlineConduitEntity) level.getBlockEntity(line.lot.local(1, 1, 3));
        var delivery = split.port(ConduitDomain.ITEM, face.getOpposite());
        var source = feed.port(ConduitDomain.ITEM, face);
        var grain = item("washed_iron_grain_pile");
        var iron = item("iron_fines_pile");
        h.startSequence().thenIdle(90).thenExecute(() -> {
            line.safe();
            site.teach(true);
            site.job("mixed_piles");
            line.source.setItem(0, new ItemStack(iron, 2));
            line.source.setItem(1, new ItemStack(Items.STICK));
        }).thenWaitUntil(() -> h.assertTrue(line.plate.getHeldItem().is(iron), "no stock at plate"))
            .thenExecute(() -> {
                var switchJob = new Change(JOB, site.index("wash_dough"));
                WorkshopActions.run(site.player, site.view(), switchJob, true);
                h.assertTrue(site.view().job.key().equals("mixed_piles") && !site.view().order.busy.isEmpty(),
                    "changed a working recipe");
            }).thenWaitUntil(() -> h.assertTrue(line.street.countItem(grain) == 4, "first wash"))
            .thenExecute(() -> {
                delivery.insertChannel = 10;
                source.speed = 6;
                split.portsChanged();
                feed.portsChanged();
                h.assertTrue(site.view().trained() && !site.view().ready(), "forgot commissioning");
                // One relief face then the split's back and street faces.
                site.change(REPAIR, 2);
                h.assertTrue(source.speed == 6 && delivery.insertChannel == 3, "repair reset the other customization");
                line.source.setItem(0, new ItemStack(iron));
            }).thenWaitUntil(() -> h.assertTrue(line.street.countItem(grain) == 6, "repaired outlet"))
            .thenExecute(() -> {
                delivery.insertChannel = 11;
                split.portsChanged();
                var restore = new Change(RESTORE, 0);
                h.assertTrue(restore.equals(WorkshopActions.run(site.player, site.view(), restore, false).preview())
                    && delivery.insertChannel == 11, "restore ran without confirmation");
                WorkshopActions.run(site.player, site.view(), restore, true);
                h.assertTrue(site.view().ready() && delivery.insertChannel == 3, "defaults missing");
                line.source.setItem(0, new ItemStack(iron));
            }).thenWaitUntil(() -> h.assertTrue(line.street.countItem(grain) == 8, "restored outlet"))
            .thenIdle(40).thenExecute(() -> {
                line.safe();
                h.assertTrue(line.source.countItem(Items.STICK) == 1 && line.source.countItem(iron) == 0
                    && WorkshopLink.total(line.street) == 8, "restore changed stock");
            }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "wash_setup", timeoutTicks = 960)
    public static void coveredSplitUsesOnlyItsOwnPlanAndRemovesTheOldEdition(GameTestHelper h) {
        var level = h.getLevel();
        var first = new Line(h, 3, Direction.NORTH, new BlockPos(5, 1, 12));
        var next = new Line(h, 3, Direction.NORTH, new BlockPos(14, 1, 12));
        var shop = new Site(first);
        var p = shop.player;
        var neighbor = new Site(next, p);
        var other = IntegratedKilnGameTests.actor(h, first.lot.local(2, 1, 0));
        other.setGameMode(GameType.SURVIVAL);
        var at = first.lot.local(1, 1, 1);
        var panel = Blocks.STONE_BRICKS.defaultBlockState();
        var conduit = (CopperlineConduitEntity) level.getBlockEntity(at);
        conduit.setFacade(panel);
        var stock = item("iron_fines");
        var result = item("washed_iron_grain");
        h.startSequence().thenIdle(90).thenExecute(() -> {
            first.safe();
            next.safe();
            h.assertFalse(first.lot.bounds().intersects(next.lot.bounds()), "overlap");
            p.setPos(Vec3.atBottomCenterOf(first.lot.local(2, 1, 0)));
            var initial = shop.view();
            h.assertTrue(initial.unsafe().isEmpty(), "covered outlet " + initial.unsafe());
            WorkshopCommission.supply(p, initial, false);
            shop.selectPlan();
            var paper = p.getMainHandItem();
            var targets = WorkshopCommission.guide(paper).getList("Targets", 10);
            h.assertTrue(targets.size() == 3 && targets.getCompound(1).getLong("Pos") == at.asLong()
                && targets.getCompound(1).getBoolean("CanPaste"), "covered outlet missing from plan");
            h.assertTrue(WorkshopService.inspect(other, shop.id) == null
                && !WorkshopCommission.current(other, paper, initial.site), "visitor access");
            p.setPos(Vec3.atBottomCenterOf(next.lot.local(2, 1, 0)));
            var wrong = next.lot.local(1, 2, 1);
            h.assertTrue(p.canInteractWithBlock(wrong, 1) && WorkshopCommission.near(p, initial.site), "vacuous refusal");
            WorkshopCommission.use(p, MAIN_HAND, wrong);
            h.assertTrue(!WorkshopCommission.current(p, paper, neighbor.view().site)
                && neighbor.view().line.nodes.stream().noneMatch(WorkshopConnections.Node::ready)
                && shop.view().line.nodes.stream().noneMatch(WorkshopConnections.Node::ready), "crossed sites");
            p.setPos(Vec3.atBottomCenterOf(first.lot.local(2, 1, 0)));
            // A returned starter crank can land on the Depot. Refuse setup until it is collected.
            first.plate.setHeldItem(AllBlocks.HAND_CRANK.asStack());
            var refused = WorkshopActions.run(p, shop.view(), new Change(PASTE, 0), false);
            h.assertTrue(refused.preview() == null && refused.note().contains("Depot")
                && shop.view().line.nodes.stream().noneMatch(WorkshopConnections.Node::ready)
                && first.plate.getHeldItem().is(AllBlocks.HAND_CRANK.asItem()), "occupied plate accepted setup");
            var plate = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                first.plate.getBlockPos(), Direction.SOUTH);
            h.assertTrue(plate != null && p.getInventory().add(plate.extractItem(0, 1, false))
                && p.getInventory().countItem(AllBlocks.HAND_CRANK.asItem()) == 1 && first.plate.getHeldItem().isEmpty(),
                "returned crank missing after collection");
            var menu = WorkshopService.open(p, shop.view(), null, 0, MAIN_HAND);
            BuildingSession.act(p, new BuildingSession.Request(PASTE, menu.getUUID("Session"), 0, ""));
            h.assertTrue(shop.view().line.nodes.getFirst().ready() && !shop.view().trained(), "first paste");
            var old = p.getInventory().removeItemNoUpdate(p.getInventory().selected);
            WorkshopActions.run(p, shop.view(), new Change(REISSUE, 0), false);
            shop.selectPlan();
            var active = p.getMainHandItem();
            p.setItemInHand(OFF_HAND, old);
            p.getInventory().tick();
            h.assertTrue(p.getOffhandItem().isEmpty() && !WorkshopCommission.current(p, old, shop.view().site)
                && WorkshopCommission.current(p, active, shop.view().site), "lost plan did not retire");
            menu = WorkshopService.open(p, shop.view(), null, 0, MAIN_HAND);
            var rows = menu.getCompound("Service").getList("Targets", 10);
            h.assertTrue(rows.size() == 3 && !rows.getCompound(0).getBoolean("CanPaste")
                && rows.getCompound(1).getBoolean("CanPaste")
                && rows.getCompound(2).getBoolean("CanPaste"), "ready route offered again");
            menu = BuildingSession.act(p, new BuildingSession.Request(PASTE, menu.getUUID("Session"), 1, ""));
            h.assertTrue(shop.view().line.nodes.get(1).ready() && !shop.view().line.nodes.get(2).ready()
                && conduit.facade() == panel && !shop.view().trained(), "covered paste");
            BuildingSession.act(p, new BuildingSession.Request(PASTE, menu.getUUID("Session"), 2, ""));
            h.assertTrue(shop.view().trained() && shop.view().ready()
                && p.getInventory().countItem(VillageBoardContent.BLUEPRINT.get()) == 0, "automatic filing");
            next.source.setItem(0, new ItemStack(stock, 2));
            first.source.setItem(0, new ItemStack(stock, 1));
        }).thenWaitUntil(() -> h.assertTrue(first.street.countItem(result) == 2, "covered outlet")).thenIdle(60).thenExecute(() -> {
            first.safe();
            next.safe();
            h.assertTrue(first.source.isEmpty() && first.street.countItem(result) == 2 && conduit.facade() == panel
                && p.getInventory().countItem(AllBlocks.HAND_CRANK.asItem()) == 1
                && neighbor.view().line.nodes.stream().noneMatch(WorkshopConnections.Node::ready)
                && next.source.countItem(stock) == 2 && next.street.isEmpty(), "wrong lot or duplication");
            LogUtils.getLogger().info(
                "WASH971 covered split targets=3 staleRemoved=1 readySkipped=1 source=0 delivered=2 neighbor=2/0");
        }).thenSucceed();
    }
}
