package dev.zythis.coppermine;

import static dev.zythis.coppermine.PressingHouseJobs.samples;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Compare heated II and III with the same Press. Construction, ingredients and Craft 1 are staged.
 * Each Ledger observes two workshops. Use a separate batch from the load and neighboring-lot tests
 * to stay inside the normal observation budget. No brass or preprogrammed ports.
 */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class MixingLedgerGameTests {
    private static BarrelBlockEntity barrel(GameTestHelper h, WorkshopLot lot, int r, int d) {
        return (BarrelBlockEntity) h.getLevel().getBlockEntity(lot.local(r, 1, d));
    }

    private static CompoundTag click(ServerPlayer player, CompoundTag menu, BuildingSession.Action action, int index) {
        return BuildingSession.act(player, new BuildingSession.Request(action, menu.getUUID("Session"), index, ""));
    }

    // Completed shells and ownership are staged. The plan, individual pastes, filing and job
    // confirmation use the existing server menu with one owner for both sites.
    private static void commission(GameTestHelper h, ServerPlayer p, WorkshopLot lot, WorkshopPlan plan, String job) {
        var level = h.getLevel();
        p.setPos(Vec3.atBottomCenterOf(lot.local(2, 1, 0)));
        var project = new CompoundTag();
        var id = java.util.UUID.randomUUID();
        Copperline.child(project, Blueprints.PAPER).putUUID("BuildingId", id);
        lot.record(p, plan.family(), project, "");
        var record = VillageCommissions.Villages.in(level).workshop(id);
        record.putInt("Stage", plan.stage());
        record.putString("Branch", plan.branch());
        var setup = WorkshopService.inspect(p, id);
        h.assertTrue(setup != null && !setup.trained() && setup.unsafe().isEmpty(), "missing initial Service " + plan.family());
        WorkshopCommission.supply(p, setup, false);
        for (int i = 0; i < 9; i++) if (WorkshopCommission.current(p, p.getInventory().getItem(i), setup.site))
            p.getInventory().selected = i;
        var hand = p.getMainHandItem();
        h.assertTrue(WorkshopCommission.current(p, hand, setup.site), "missing site plan");
        var view = WorkshopService.open(p, setup, null, 0, InteractionHand.MAIN_HAND);
        int pastes = 0;
        for (int i = 0; i < setup.line.nodes.size(); i++) {
            if (setup.line.nodes.get(i).ready()) continue;
            view = click(p, view, BuildingSession.Action.PASTE, i);
            if (i == 0 && plan.family() == VillageBlueprint.MIX_HOUSE) {
                var service = view.getCompound("Service");
                String text = service.getString("Preview");
                h.assertTrue(service.getBoolean("Confirm") && text.contains("1 × Clay Ball")
                    && text.contains("Wait for all") && !text.contains("cap 0") && !text.contains("RECIPE_RATIO")
                    && text.contains("On the last paste · Set Basin recipe") && !service.getString("Fault").contains("Set Basin recipe"),
                    "cold preview " + service);
            }
            if (view.getCompound("Service").getBoolean("Confirm"))
                view = click(p, view, BuildingSession.Action.CONFIRM, 0);
            setup = WorkshopService.inspect(p, id);
            h.assertTrue(setup.line.nodes.get(i).ready(), "unlearned port " + i + " " + view.getString("Note"));
            ++pastes;
        }
        h.assertTrue(p.getMainHandItem().isEmpty() && setup.ready() && setup.trained(), "incomplete plan");
        h.assertTrue(pastes == (plan.family() == VillageBlueprint.MIX_HOUSE ? 2 : 7), "wrong connection count");
        var site = CompletedBuilding.find(level, id);
        var plaque = BlockPos.of(record.getLong(BuildingPlaque.KEY));
        p.setPos(Vec3.atBottomCenterOf(plaque.relative(lot.forward().getOpposite())));
        var door = new BuildingSession.Door(BuildingSession.Kind.PLAQUE, plaque, level.dimension().location().toString(), "");
        h.assertTrue(door.valid(p, site), "unreachable plaque " + plan.family());
        var overview = BuildingSession.overview(p, door, site, 0, "");
        h.assertTrue(overview.contains("Service"), "plaque cannot reach Service");
        view = click(p, overview, BuildingSession.Action.SERVICE, 0);
        if (plan.family() == VillageBlueprint.MIX_HOUSE) {
            var service = view.getCompound("Service");
            h.assertTrue(service.getString("Bill").contains("1 × Clay Ball")
                && service.getString("Next").contains("1 × Sand")
                && service.getString("Supply").contains("Street barrel 0"), "missing cold instructions " + service);
        }
        int index = setup.jobs.stream().map(WorkshopRoutes.Job::key).toList().indexOf(job);
        var review = click(p, view, BuildingSession.Action.JOB, index);
        h.assertTrue(review.getCompound("Service").getBoolean("Confirm"), "no job preview " + plan.family());
        if (plan.family() == VillageBlueprint.MIX_HOUSE) {
            String preview = review.getCompound("Service").getString("Preview");
            h.assertTrue(preview.contains("1 × Zinc Ingot") && preview.contains("1 × Copper Ingot")
                && preview.contains("Kindled heat") && preview.contains("Wait for all")
                && !preview.contains("RECIPE_RATIO") && !preview.contains("cap 0"), "brass preview " + preview);
            var cancelled = click(p, review, BuildingSession.Action.SERVICE, 0);
            h.assertTrue(WorkshopService.inspect(p, id).job.key().equals("dirt")
                && !cancelled.getCompound("Service").getBoolean("Confirm"), "cancel changed job");
            review = click(p, cancelled, BuildingSession.Action.JOB, index);
        }
        click(p, review, BuildingSession.Action.CONFIRM, 0);
        var installed = WorkshopService.inspect(p, id);
        h.assertTrue(installed.ready() && installed.job.key().equals(job), "job selection failed " + job);
        WorkshopService.dismiss(p);
        LogUtils.getLogger().info("MIX971 {} pastes={} job={}", plan.family(), pastes, job);
    }

    private static void connect(GameTestHelper h, ServerPlayer player, BlockPos at, boolean take, int channel, ItemStack item) {
        player.setPos(Vec3.atBottomCenterOf(at.below(2)));
        player.setItemInHand(InteractionHand.MAIN_HAND, OmniToolGameTests.fresh());
        var pipe = (CopperlineConduitEntity) h.getLevel().getBlockEntity(at);
        ConduitMenu.open(player, pipe, Direction.DOWN);
        var menu = (ConduitMenu) player.containerMenu;
        h.assertTrue(menu.clickMenuButton(player, Direction.UP.ordinal())
            && menu.clickMenuButton(player, take ? ConduitMenu.EDIT_EXTRACT : ConduitMenu.EDIT_INSERT)
            && menu.setGhost(0, item, FluidStack.EMPTY), "cannot set the upward sample");
        for (int n = 0; n < channel; n++) h.assertTrue(menu.clickMenuButton(player,
            take ? ConduitMenu.EXTRACT_CHANNEL : ConduitMenu.INSERT_CHANNEL), "channel change");
        h.assertTrue(menu.clickMenuButton(player, take ? ConduitMenu.EXTRACT : ConduitMenu.INSERT), "cannot enable port");
        player.closeContainer();
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    // Eight covered floor cells. The channel never joins the two authored faces.
    static void deliverThreeBrass(GameTestHelper h, WorkshopLot lot) {
        var level = h.getLevel();
        for (int d = -1; d <= 6; d++) {
            var at = d == -1 ? lot.local(1, 0, 0) : lot.local(0, 0, d);
            var state = level.getBlockState(at);
            h.assertTrue(state.is(Blocks.COBBLESTONE) || state.is(Blocks.STONE_BRICKS) || state.isAir(),
                "return crosses equipment " + state);
            level.setBlockAndUpdate(at, SolarThermalContent.CONDUIT.get().defaultBlockState());
            ((CopperlineConduitEntity) level.getBlockEntity(at)).setFacade(Blocks.STONE_BRICKS.defaultBlockState());
        }
        var owner = VillageBoardGameTests.viewer(level, "MixOrder");
        owner.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        connect(h, owner, lot.local(0, 0, 6), false, 6, AllItems.BRASS_INGOT.asStack());
        var from = lot.local(1, 0, 0);
        connect(h, owner, from, true, 6, AllItems.BRASS_INGOT.asStack());
        // The outlet is still empty. Wait for all three while protecting one in stock.
        owner.setItemInHand(InteractionHand.MAIN_HAND, OmniToolGameTests.fresh());
        ConduitMenu.open(owner, (CopperlineConduitEntity) level.getBlockEntity(from), Direction.DOWN);
        var menu = (ConduitMenu) owner.containerMenu;
        for (int button : new int[]{ Direction.UP.ordinal(), ConduitMenu.EDIT_EXTRACT, ConduitMenu.PRECISION_MODE,
                ConduitMenu.PRECISION_MODE, ConduitMenu.PRECISION_MODE, ConduitMenu.PRECISION_MODE,
                100, ConduitMenu.RATIO_UP, ConduitMenu.RATIO_UP, ConduitMenu.LIMIT })
            h.assertTrue(menu.clickMenuButton(owner, button), "cannot set return rule " + button);
        h.assertTrue(menu.port().precision().count(0) == 3 && menu.port().extractFilter.level(AllItems.BRASS_INGOT.asStack()) == 1,
            "wrong return portion");
        owner.closeContainer();
    }

    @GameTest(template = "works_lot", batch = "mixing_ledger", timeoutTicks = 1600)
    public static void twoMetalsPayForOneLedgerThroughTheFloor(GameTestHelper h) {
        order(h, 3);
    }

    @GameTest(template = "works_lot", batch = "mixing_ledger", timeoutTicks = 1600)
    public static void heatedSecondTierAlreadySuppliesTheSameLedger(GameTestHelper h) {
        order(h, 2);
    }

    @GameTest(template = "works_lot", batch = "mixing_ledger", timeoutTicks = 1200)
    public static void thirdTierPrintShowsHeatButKeepsAnExistingFloor(GameTestHelper h) {
        var mixer = VillageBlueprint.MIX_HOUSE;
        for (int stage = 2; stage <= 5; ++stage) {
            String branch = switch (stage) {
                case 2 -> "water";
                case 3 -> "automatic";
                default -> "brass";
            };
            var plan = WorkshopPlan.of(mixer, stage, branch);
            String steps = WorkshopInstructions.steps(plan).toString();
            h.assertTrue(steps.contains("1 Clay Ball") && steps.contains("1 Zinc Ingot") && steps.contains("Service")
                && !steps.contains("Fit 2 funnels") && !steps.contains("exit funnel"), "wrong Mixer steps " + stage);
            if (stage == 3) h.assertTrue(steps.contains("52 extra placements") && steps.contains("Solar Hearth")
                && WorkshopGuidance.benefit(mixer, stage, branch).contains("connected II"), "missing comparison");
            if (stage == 5) h.assertTrue(WorkshopInstructions.maintenance(plan).toString().contains("20 Iron Ingots"),
                "missing Whisk order");
        }
        new DirectMillGameTests.Build(h, mixer, 3).runWithDrawnHearth();
    }

    private static void order(GameTestHelper h, int tier) {
        var level = h.getLevel();
        var press = WorkshopLot.of(VillageBlueprint.PRESS_HOUSE, h.absolutePos(new BlockPos(12, 3, 4)), Direction.SOUTH);
        var mix = WorkshopLot.of(VillageBlueprint.MIX_HOUSE, press.local(0, 0, 10), press.forward());
        h.assertFalse(press.bounds().intersects(mix.bounds()), "overlapping lots");
        var pressPlan = WorkshopPlan.of(VillageBlueprint.PRESS_HOUSE, 3, "automatic");
        var mixPlan = WorkshopPlan.of(VillageBlueprint.MIX_HOUSE, tier, tier == 2 ? "water" : "automatic");
        WorkshopPortsGameTests.fit(h, press, pressPlan);
        WorkshopPortsGameTests.fit(h, mix, mixPlan);
        var heat = mix.local(1, 0, 2);
        var hearth = SolarThermalContent.HEARTH.get();
        if (tier == 2) {
            h.assertTrue(level.getBlockState(heat).is(Blocks.STONE_BRICKS), "II should start cold");
            level.setBlockAndUpdate(heat, hearth.defaultBlockState());
        }
        h.assertTrue(level.getBlockState(heat).is(hearth), "missing heat");
        var player = VillageBoardGameTests.viewer(level, "MixBuilder");
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        var mixTicket = new CompoundTag();
        var pressTicket = new CompoundTag();
        var basin = (BasinBlockEntity) level.getBlockEntity(mix.local(1, 1, 2));
        // Run along the floor directly below the Press stock barrel. Turn once under the Mix outlet.
        for (int d = 2; d <= 11; d++) {
            var at = d == 11 ? mix.local(1, 0, 0) : press.local(2, 0, d);
            h.assertTrue(level.isEmptyBlock(at) || level.getBlockState(at).is(Blocks.COBBLESTONE)
                || level.getBlockState(at).is(Blocks.STONE_BRICKS), "unexpected floor " + level.getBlockState(at));
            level.setBlockAndUpdate(at, SolarThermalContent.CONDUIT.get().defaultBlockState());
            ((CopperlineConduitEntity) level.getBlockEntity(at)).setFacade(Blocks.STONE_BRICKS.defaultBlockState());
        }
        var at = press.local(2, 1, 6);
        level.setBlockAndUpdate(at, ProjectTableContent.BLOCK.get().defaultBlockState());
        var table = (ProjectTableEntity) level.getBlockEntity(at);
        level.setBlockAndUpdate(at.west(), ArtisanGolemContent.BLOCK.get().defaultBlockState()
            .setValue(AbstractMechanicalGolemBlock.FACING, Direction.EAST));
        var worker = (ArtisanGolemEntity) level.getBlockEntity(at.west());
        level.setBlockAndUpdate(at.west(2), WaterMillContent.ADVANCED_COMPACT.get().defaultBlockState()
            .setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.X));
        h.assertTrue(((CompactWaterMillEntity) level.getBlockEntity(at.west(2))).setSelectedRpm(64), "crew speed");
        var supply = barrel(h, mix, 1, 4);
        var brass = barrel(h, mix, 1, 0);
        var shared = barrel(h, press, 2, 2);
        var depot = (DepotBlockEntity) level.getBlockEntity(press.local(1, 1, 2));
        var target = new ItemStack(CoordinatorContent.LEDGER.get());
        var parts = samples(Items.BOOK, AllItems.ELECTRON_TUBE.get(), AllItems.PRECISION_MECHANISM.get());
        var area = new AABB(press.local(-2, 0, 0)).minmax(new AABB(mix.local(6, 8, 8)));
        h.onEachTick(() -> {
            h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, area).isEmpty(), "loose goods");
            h.assertTrue(worker.fetched() == 0 && worker.subCrafts() == 0 && table.countItem(AllItems.BRASS_INGOT.get()) == 0,
                "crew bypassed pressing");
        });
        h.startSequence().thenWaitUntil(() -> {
            for (var lot : List.of(press, mix)) {
                var issue = WorkshopTrial.check(level, lot, lot == mix ? mixPlan : pressPlan, false);
                h.assertTrue(issue.isEmpty(), issue);
            }
            h.assertTrue(Math.abs(worker.getSpeed()) == 64 && worker.hasLinkedWorkstation(), "worker offline");
        }).thenExecute(() -> {
            commission(h, player, mix, mixPlan, "brass");
            commission(h, player, press, pressPlan, "brass_sheet");
            connect(h, player, mix.local(1, 0, 0), true, 6, AllItems.BRASS_INGOT.asStack());
            connect(h, player, press.local(2, 0, 2), false, 6, AllItems.BRASS_INGOT.asStack());
            connect(h, player, press.local(2, 0, 2), true, 7, AllItems.BRASS_SHEET.asStack());
            connect(h, player, press.local(2, 0, 6), false, 7, AllItems.BRASS_SHEET.asStack());
            h.assertTrue(pressPlan.ready(level, press) && mixPlan.ready(level, mix), "lost a workshop");
            for (var lot : List.of(press, mix)) {
                var plan = lot == mix ? mixPlan : pressPlan;
                var issue = WorkshopTrial.check(level, lot, plan, true);
                h.assertTrue(issue.isEmpty(), issue);
                WorkshopTrial.arm(level, lot, plan, lot == mix ? mixTicket : pressTicket);
            }
            for (var part : parts) h.assertTrue(table.depositDrawer(-1, part.copy(), false).isEmpty(), "drawer rejected part");
            player.setPos(Vec3.atBottomCenterOf(at.north()));
            worker.commission(player);
            worker.select(target, null);
            worker.configureProduction(ProductionSettings.NEW_ORDER);
            supply.setItem(0, new ItemStack(Items.COPPER_INGOT));
            supply.setItem(1, AllItems.ZINC_INGOT.asStack());
        }).thenWaitUntil(() -> h.assertTrue(table.countItem(target.getItem()) == 1, "no ledger · " + worker.status()
            + " · supply " + WorkshopLink.total(supply) + " brass " + WorkshopLink.total(brass) + " shared "
            + WorkshopLink.total(shared) + " Depot " + depot.getHeldItem() + " sheets " + table.countItem(AllItems.BRASS_SHEET.get())))
        .thenExecute(() -> LogUtils.getLogger().info("MIX971 ledger mix_tier={} tick={}", tier, h.getTick()))
        .thenIdle(120).thenExecute(() -> {
            for (var lot : List.of(press, mix)) {
                var plan = lot == mix ? mixPlan : pressPlan;
                var ticket = lot == mix ? mixTicket : pressTicket;
                var issue = WorkshopTrial.remaining(level, lot, plan, ticket);
                h.assertTrue(issue.isEmpty(), plan.family() + " trial " + issue);
                WorkshopTrial.clear(level, lot, plan, ticket);
            }
            h.assertTrue(supply.isEmpty() && brass.isEmpty() && shared.isEmpty() && basin.isEmpty() && depot.getHeldItem().isEmpty()
                && parts.stream().allMatch(p -> table.countItem(p.getItem()) == 0) && table.countItem(AllItems.BRASS_SHEET.get()) == 0
                && worker.batches() == 1 && worker.remainingCrafts() == 0 && worker.pendingUnits(target) == 0 && table.countItem(target.getItem()) == 1,
                "unbalanced paid order");
            if (tier == 2) refit(h, player, mix);
        }).thenSucceed();
    }

    // The early connection and the heater are already doing paid work. Account for exactly
    // the extra 52 parts in a real upgrade and keep the learned job and waiting stock.
    private static void refit(GameTestHelper h, ServerPlayer player, WorkshopLot lot) {
        var level = h.getLevel();
        var family = VillageBlueprint.MIX_HOUSE;
        var original = WorkshopPlan.anchor(lot, family);
        var record = VillageCommissions.Villages.in(level).workshopAt(original, family);
        var site = CompletedBuilding.idOf(record);
        var outlet = barrel(h, lot, 1, 0);
        var supply = barrel(h, lot, 1, 4);
        var heater = level.getBlockEntity(lot.local(1, 0, 2));
        var link = level.getBlockEntity(lot.local(1, 0, 0));
        supply.setItem(0, new ItemStack(Items.COPPER_INGOT));
        player.setPos(Vec3.atBottomCenterOf(lot.local(2, 1, 2)));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
        var upgrade = WorkshopPlan.of(family, 3, "automatic");
        var rows = WaterMillPlan.survey(level, lot, upgrade);
        h.assertTrue(rows.stream().map(CompoundTag.class::cast).filter(r -> r.getString("State").equals("add")).count() == 52
            && rows.stream().map(CompoundTag.class::cast).noneMatch(r -> r.getString("State").equals("blocked")), "wrong III additions");
        var menu = MillUpgrade.open(player, original, "automatic");
        h.assertTrue(menu.hasUUID("Token") && MillUpgrade.choose(player, new MillUpgrade.Choice(menu.getUUID("Token"), -1)),
            "start III with a connected II");
        WorkshopMillTowerGameTests.extend(h, lot, upgrade);
        menu = MillUpgrade.open(player, original, "automatic");
        h.assertTrue(menu.hasUUID("Token") && MillUpgrade.choose(player, new MillUpgrade.Choice(menu.getUUID("Token"), 21))
            && record.getInt("Stage") == 3, "finish III with no new connections");
        var after = WorkshopService.inspect(player, site);
        h.assertTrue(after != null && after.ready() && after.trained() && after.job.key().equals("brass")
            && player.getInventory().countItem(VillageBoardContent.BLUEPRINT.get()) == 0
            && heater != null && level.getBlockEntity(lot.local(1, 0, 2)) == heater
            && link != null && level.getBlockEntity(lot.local(1, 0, 0)) == link
            && outlet == barrel(h, lot, 1, 0) && supply == barrel(h, lot, 1, 4)
            && supply.countItem(Items.COPPER_INGOT) == 1, "refit lost plan, connection, heater or stock");
    }
}
