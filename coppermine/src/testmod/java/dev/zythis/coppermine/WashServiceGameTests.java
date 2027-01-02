package dev.zythis.coppermine;

import static dev.zythis.coppermine.BuildingSession.Action.*;
import static dev.zythis.coppermine.WashHouseJobs.item;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllItems;
import dev.zythis.coppermine.WashCommissionGameTests.Site;
import dev.zythis.coppermine.WashOrderGameTests.Line;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.LockCode;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WashServiceGameTests {
    // Refresh one tick after each transfer. Service deliberately omits the current partial tick.
    private static final class Page {
        final Site site;
        CompoundTag menu;

        Page(Site site) { this.site = site; }

        CompoundTag click(BuildingSession.Action action, int index) {
            menu = BuildingSession.act(site.player, new BuildingSession.Request(action, menu.getUUID("Session"), index, ""));
            site.line.h.assertTrue(menu.contains("Service"), "missing Service response to " + action);
            return menu.getCompound("Service");
        }

        CompoundTag open() {
            var player = site.player;
            var building = CompletedBuilding.find(player.serverLevel(), site.id);
            var pos = BlockPos.of(building.data().getLong(BuildingPlaque.KEY));
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setPos(Vec3.atBottomCenterOf(pos.relative(building.facing().getOpposite())));
            var door = new BuildingSession.Door(BuildingSession.Kind.PLAQUE, pos, player.level().dimension().location().toString(), "");
            menu = BuildingSession.overview(player, door, building, 0, "");
            site.line.h.assertTrue(menu.contains("Service"), "Wash missing at plaque " + pos);
            return click(SERVICE, 0);
        }

        void watching(CompoundTag data, BlockPos pos) {
            site.line.h.assertTrue(data.getString("Receiver").endsWith(pos.toShortString())
                && data.getBoolean("Watching") && !data.contains("Accepted"), "wrong or inherited sample " + data.getString("Receiver"));
        }
    }

    @GameTest(template = "works_lot", batch = "wash_service", timeoutTicks = 1000)
    public static void reliefStockIsNotStreetDelivery(GameTestHelper h) {
        var line = new Line(h, 3, Direction.WEST);
        var site = new Site(line);
        var page = new Page(site);
        var metal = item("washed_iron_grain");
        h.startSequence().thenIdle(90).thenExecute(() -> {
            site.teach(false);
            site.job("mixed_fines");
            line.street.setItem(0, new ItemStack(metal, 5));
            page.watching(page.open(), line.street.getBlockPos());
            line.plate.setHeldItem(new ItemStack(Items.FLINT, 4));
        }).thenWaitUntil(() -> h.assertTrue(line.relief.countItem(Items.FLINT) + line.side.countItem(Items.FLINT) == 4,
            "waiting on side products")).thenExecuteAfter(1, () -> {
            var side = page.click(SERVICE, 0);
            h.assertTrue(side.contains("Accepted") && side.getInt("Accepted") == 0, "side goods or old stock counted");
            line.source.setItem(0, new ItemStack(item("iron_fines"), 2));
        }).thenWaitUntil(() -> h.assertTrue(line.street.countItem(metal) == 9, "waiting on street wash"))
          .thenExecuteAfter(1, () -> {
            var now = page.click(SERVICE, 0);
            h.assertTrue(now.getInt("Accepted") == 4 && now.getBoolean("Delivering"), "street count " + now.getInt("Accepted"));
            line.street.clearContent();
        }).thenIdle(22).thenExecute(() -> {
            var after = page.click(SERVICE, 0);
            h.assertTrue(after.contains("Accepted") && after.getInt("Accepted") == 0 && !after.getBoolean("Delivering"),
                "played back after collection");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "wash_service", timeoutTicks = 1100)
    public static void assaySwitchWatchesOnlyTheFinalReceiver(GameTestHelper h) {
        var line = new Line(h, 5, Direction.EAST);
        var chamber = WashTowerGameTests.chamber(line, 256);
        chamber.tank().fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE);
        WashTowerGameTests.rack(line, 2, 6);
        WashTowerGameTests.rack(line, 1, 7);
        var site = new Site(line);
        var page = new Page(site);
        var top = line.bin(1, 7, 6);
        var fired = line.bin(1, 4, 5);
        var wet = fired;
        var kiln = (IntegratedKilnEntity) h.getLevel().getBlockEntity(line.lot.local(1, 3, 6));
        h.startSequence().thenIdle(90).thenExecute(() -> {
            site.teach(false);
            site.job("wash_piles");
            for (int i = 0; i < 27; i++) fired.setItem(i, new ItemStack(Items.STONE, 64));
            var opening = page.open();
            page.watching(opening, fired.getBlockPos());
            h.assertTrue(opening.getString("Bill").contains("Iron Ingot"), "fired bill");
            top.setItem(0, new ItemStack(item("iron_fines_pile")));
            line.bin(2, 3, 5).setItem(0, new ItemStack(Items.CHARCOAL));
        }).thenWaitUntil(() -> h.assertTrue(kiln.countItem(Items.IRON_INGOT) == 3, "no paid charge"))
          .thenIdle(42).thenExecute(() -> {
            var full = page.click(SERVICE, 0);
            h.assertTrue(full.getBoolean("DeliveryBlocked") && full.getInt("Accepted") == 0
                && full.getString("Fault").contains("fired barrel"), "full outlet " + full.getString("Fault"));
            var busy = page.click(JOB, site.index("wash_dough"));
            h.assertTrue(busy.getBoolean("Busy") && !busy.getBoolean("Confirm")
                && busy.getString("JobKey").equals("wash_piles"), "switched over live charge");
            fired.removeItem(0, 64);
        }).thenWaitUntil(() -> h.assertTrue(fired.countItem(Items.IRON_INGOT) == 3, "new room unused"))
          .thenExecuteAfter(1, () -> {
            var fresh = page.click(SERVICE, 0);
            h.assertTrue(fresh.getInt("Accepted") == 3, "renewed space " + fresh.getInt("Accepted"));
            fired.removeItem(1, 64);
            var preview = page.click(JOB, site.index("wash_dough"));
            h.assertTrue(preview.getString("Preview").contains("Wheat Flour"), "dough bill");
            var changed = page.click(CONFIRM, 0);
            page.watching(changed, wet.getBlockPos());
            h.assertFalse(changed.getString("Bill").contains("charcoal"), "dough needs no fuel");
            top.setItem(0, AllItems.WHEAT_FLOUR.asStack());
        }).thenWaitUntil(() -> h.assertTrue(wet.countItem(AllItems.DOUGH.get()) == 1, "no dough"))
          .thenExecuteAfter(1, () -> {
            var report = page.click(SERVICE, 0);
            h.assertTrue(report.getInt("Accepted") == 1 && fired.countItem(Items.IRON_INGOT) == 3,
                "wrong dough receipt " + report.getInt("Accepted"));
            var clean = wet.saveCustomOnly(h.getLevel().registryAccess());
            var locked = clean.copy();
            new LockCode("fixture").addToTag(locked);
            wet.loadCustomOnly(locked, h.getLevel().registryAccess());
            var denied = page.click(SERVICE, 0);
            h.assertTrue(denied.getBoolean("CheckAccess") && !denied.getBoolean("Watching")
                && !denied.contains("Accepted"), "locked receiver disclosure");
            wet.loadCustomOnly(clean, h.getLevel().registryAccess());
            page.watching(page.click(SERVICE, 0), wet.getBlockPos());
            LogUtils.getLogger().info("WASH_SERVICE blocked=0 resumed=3Fe switched=1dough locked=unknown");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "wash_service", timeoutTicks = 520)
    public static void kilnArmKeepsBothPlannedFacesAndRefusesExtraRules(GameTestHelper h) {
        var line = new Line(h, 5, Direction.SOUTH);
        var chamber = WashTowerGameTests.chamber(line, 64);
        chamber.tank().fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE);
        var site = new Site(line);
        var level = h.getLevel();
        var arm = Direction.DOWN;
        var split = (CopperlineConduitEntity) level.getBlockEntity(line.lot.local(1, 4, 6));
        var at = split.getBlockPos().relative(arm);
        var item = ConduitDomain.ITEM;
        var wet = split.port(item, arm);
        h.startSequence().thenIdle(90).thenExecute(() -> {
            site.teach(false);
            site.job("wash_piles");
            h.assertTrue(wet.target == Direction.UP && wet.insert && wet.insertChannel == 5,
                "missing primary charge arm");
            var collection = WashTowerGameTests.collection(split);
            h.assertTrue(collection.target == Direction.DOWN && collection.extract && collection.extractChannel == 6,
                "missing fired take");
            var learned = collection.save(level.registryAccess());
            wet.priority = 7; // A local choice, outside the recipe.
            var saved = wet.save(level.registryAccess());
            var extra = split.rule(item, arm, Direction.DOWN, 1);
            extra.extract = true;
            extra.extractChannel = 6;
            extra.extractFilter.items[0] = new ItemStack(Items.IRON_INGOT);
            split.portsChanged();
            var second = extra.save(level.registryAccess());
            var handler = net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK;
            h.assertTrue(level.getCapability(handler, at, wet.target) != null
                && level.getCapability(handler, at, extra.target) != null, "kiln must expose both faces");
            var setup = site.view();
            int face = 0;
            for (var node : setup.line.nodes) {
                if (node.pipe() == split) {
                    face += node.target().faces().size() - 1; // last face on this arm collects
                    h.assertTrue(node.target().faces().getLast().arm() == arm, "lost collection arm");
                    break;
                }
                face += node.target().faces().size();
            }
            h.assertTrue(!setup.ready() && setup.trained() && setup.unsafe().contains("other rules"),
                "unowned rule accepted " + setup.unsafe());
            var guidance = new Page(site).open();
            h.assertFalse(guidance.getBoolean("Watching") || guidance.getBoolean("CanRestore")
                || guidance.getBoolean("CanJob"), "unsupported route offered");
            for (var action : java.util.List.of(REPAIR, RESTORE, JOB)) {
                var change = new WorkshopActions.Change(action, action == JOB ? site.index("wash_dough") : face);
                var reply = WorkshopActions.run(site.player, setup, change, true);
                h.assertTrue(reply.note().equals(setup.unsafe()) && wet.save(level.registryAccess()).equals(saved)
                    && collection.save(level.registryAccess()).equals(learned)
                    && extra.save(level.registryAccess()).equals(second), "changed another rule on " + action);
            }
            extra.extract = false;
            split.portsChanged();
            h.assertTrue(site.view().ready() && site.view().trained(), "lost commissioned settings");
            collection.extractChannel = 9;
            split.portsChanged();
            h.assertFalse(site.view().ready(), "missed changed take");
            site.change(REPAIR, face);
            h.assertTrue(site.view().ready() && wet.save(level.registryAccess()).equals(saved)
                && WashTowerGameTests.collection(split).save(level.registryAccess()).equals(learned),
                "repair changed its sibling or missed the fired take");
            line.bin(2, 3, 5).setItem(0, new ItemStack(Items.CHARCOAL));
            line.bin(1, 7, 6).setItem(0, new ItemStack(item("iron_fines_pile")));
        }).thenWaitUntil(() -> h.assertTrue(line.bin(1, 4, 5).countItem(Items.IRON_INGOT) == 3,
            "no single-pile Assay delivery after repair without catches")).thenSucceed();
    }

    // Probe the kiln directly only for the three negative controls. Service can see only real receipts.
    @GameTest(template = "works_lot", batch = "wash_service", timeoutTicks = 840)
    public static void exchangerFiresOnTheSharedArmAndSignsOnlyForItsOperator(GameTestHelper h) {
        var line = new Line(h, 5, Direction.NORTH);
        var level = h.getLevel();
        var lot = line.lot;
        var chamber = WashTowerGameTests.chamber(line, 256);
        var heat = (ThermalExchangeEntity) level.getBlockEntity(lot.local(1, 2, 6));
        var drive = (CompactWaterMillEntity) level.getBlockEntity(lot.local(0, 2, 6));
        var kiln = (IntegratedKilnEntity) level.getBlockEntity(lot.local(1, 3, 6));
        var split = (CopperlineConduitEntity) level.getBlockEntity(lot.local(1, 4, 6));
        var front = lot.forward().getOpposite();
        h.assertTrue(chamber.fluidPort(front).fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE) == 1000
            && heat.fluidPort(front).fill(new FluidStack(Fluids.LAVA, 1000), FluidAction.EXECUTE) == 1000
            && drive.setSelectedRpm(64), "check water, lava and lower drive");
        WashTowerGameTests.rack(line, 2, 6);
        WashTowerGameTests.rack(line, 1, 7);
        var site = new Site(line);
        var page = new Page(site);
        var operator = IntegratedKilnGameTests.actor(h, kiln.getBlockPos());
        var visitor = IntegratedKilnGameTests.actor(h, kiln.getBlockPos());
        var proof = WorksCredit.KILN_RUN;
        var top = line.bin(1, 7, 6);
        var bin = line.bin(1, 4, 5);
        var iron = Items.IRON_INGOT;
        var raw = item("iron_fines_pile");
        var wet = item("washed_iron_grain_pile");
        var slot = IntegratedKilnEntity.baySlot(IntegratedKilnEntity.OUTPUT, 0);
        class Run {
            long charge, fired, due;
            void uncredited() {
                h.assertTrue(!kiln.getPersistentData().getBoolean(WorksCredit.RAN)
                    && ProductionMastery.count(operator, proof) == 0 && ProductionMastery.count(visitor, proof) == 0,
                    "credited before extraction");
            }
            long turn(BlockPos at) {
                return 20 - Math.floorMod(level.getGameTime() + at.asLong(), 20);
            }
        }
        var run = new Run();
        h.startSequence().thenIdle(90).thenExecute(() -> {
            site.teach(true);
            site.job("wash_piles");
            h.assertTrue(heat.suppliesHeat() && drive.networkDemand() == 128
                && WorkshopSpecialists.active(chamber), "no powered Assay or Exchanger");
            for (var player : java.util.List.of(operator, visitor)) {
                player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                // As in WorksCreditGameTests, these stand-ins have no network channel for menu packets.
                WorksCredit.opened(new net.neoforged.neoforge.event.entity.player.PlayerContainerEvent.Open(player,
                    new IntegratedKilnMenu(1, player.getInventory(), kiln)));
            }
            h.assertTrue(kiln.getPersistentData().getUUID(WorksCredit.OPERATOR).equals(operator.getUUID()), "operator stolen");
            for (int i = 0; i < 27; ++i) bin.setItem(i, new ItemStack(i == 0 ? iron : Items.STONE, 64));
            var opening = page.open();
            page.watching(opening, bin.getBlockPos());
            h.assertTrue(opening.getString("Bill").contains("lava") && opening.getString("Bill").contains("128 SU")
                && opening.getString("Bill").contains(heat.getBlockPos().toShortString()), "missing heat alternative");
            run.uncredited();
            run.charge = h.getTick() + run.turn(lot.local(1, 6, 6)) + 2;
            run.fired = run.charge + KilnFanHeat.ticks();
            top.setItem(0, new ItemStack(raw, 3));
        }).thenWaitUntil(() -> h.assertTrue(kiln.countItem(wet) == 9, "no thermal charge"))
          .thenExecute(() -> h.assertTrue(h.getTick() == run.charge && top.isEmpty(), "wrong charge turn"))
          .thenExecuteAfter(3, () -> h.assertTrue(kiln.fanProgress() == 3
                && WashOrderGuide.read(site.view()).waitReason().isEmpty(), "false heat warning or wrong start"))
          .thenWaitUntil(() -> h.assertTrue(kiln.countItem(iron) == 9, "no thermal result"))
          .thenExecute(() -> {
            h.assertTrue(h.getTick() == run.fired && VillageSchematics.completed(kiln, "smelting") == 9
                && kiln.countItem(wet) == 0, "unexpected firing at " + h.getTick() + " due " + run.fired);
            var port = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                kiln.getBlockPos(), Direction.DOWN);
            boolean offered = false;
            for (int i = 0; i < port.getSlots(); ++i)
                if (port.extractItem(i, 1, true).is(iron)) offered = true;
            h.assertTrue(offered && kiln.countItem(iron) == 9, "simulation changed the kiln");
            var back = kiln.removeItem(slot, 1);
            h.assertTrue(back.is(iron) && kiln.countItem(iron) == 8, "failed take");
            var rest = kiln.getItem(slot).copy();
            rest.grow(back.getCount());
            kiln.setItem(slot, rest);
        }).thenExecuteAfter(22, () -> {
            run.uncredited();
            var blocked = page.click(SERVICE, 0);
            h.assertTrue(kiln.countItem(iron) == 9 && bin.countItem(iron) == 64
                && blocked.getBoolean("DeliveryBlocked") && blocked.getInt("Accepted") == 0, "false receipt");
            bin.removeItem(1, 64);
            run.due = h.getTick() + run.turn(split.getBlockPos());
        }).thenWaitUntil(() -> h.assertTrue(bin.countItem(iron) == 73, "no outlet recovery"))
          .thenExecute(() -> h.assertTrue(run.due == h.getTick(), "missed outlet turn"))
          .thenExecuteAfter(1, () -> {
            WorksCredit.sync(operator);
            h.assertTrue(page.click(SERVICE, 0).getInt("Accepted") == 9 && kiln.countItem(iron) == 0
                && ProductionMastery.count(operator, proof) == 1 && Copperline.has(operator, Copperline.KILN)
                && ProductionMastery.count(visitor, proof) == 0, "wrong delivery or operator");
            top.setItem(0, new ItemStack(raw, 3));
        }).thenWaitUntil(() -> h.assertTrue(bin.countItem(iron) == 82, "no second receipt"))
          .thenExecuteAfter(22, () -> {
            h.assertTrue(top.isEmpty() && !WashOrderGuide.occupied(kiln) && !chamber.washPending()
                && bin.countItem(iron) == 82
                && VillageSchematics.completed(kiln, "smelting") == 18 && heat.tank().getFluidAmount() == 1000
                && kiln.furnaceData(0) == 0 && ProductionMastery.count(operator, proof) == 1
                && ProductionMastery.count(visitor, proof) == 0 && ProductionMastery.count(site.player, proof) == 0,
                "wrong repeat balance or credit");
            LogUtils.getLogger().info("WASH_THERMAL charge={} fired={} recovered={} 6 piles, 18 received,"
                + " operator=1 visitor=0 builder=0 lava=1000 charcoal=0 heatRPM={} heatSU={}",
                run.charge, run.fired, run.due, heat.getSpeed(), drive.networkDemand());
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "wash_permission", timeoutTicks = 520)
    public static void anotherTeamsClaimRevokesPendingWashConfirmation(GameTestHelper h) {
        var line = new Line(h, 3, Direction.WEST);
        var site = new Site(line, ConduitWorldGameTests.actor(h, line.lot.local(2, 1, 0)));
        var level = h.getLevel();
        var at = line.lot.local(1, 1, 1);
        var owner = ConduitWorldGameTests.actor(h, at);
        var page = new Page(site);
        h.startSequence().thenIdle(90).thenExecute(() -> {
            site.teach(false);
            page.open();
            var proposal = page.click(JOB, site.index("wash_dough"));
            h.assertTrue(proposal.getBoolean("Confirm"), "expected a pending switch");
            var original = site.view().stamp();
            var manager = dev.ftb.mods.ftbchunks.api.FTBChunksAPI.api().getManager();
            var source = level.getServer().createCommandSourceStack().withLevel(level).withSuppressedOutput();
            var chunk = new dev.ftb.mods.ftblibrary.math.ChunkDimPos(level, at);
            h.assertTrue(manager.getChunk(chunk) == null
                && manager.getOrCreateData(owner).claim(source, chunk, false).isSuccess(), "claim failed");
            try {
                var refused = BuildingSession.act(site.player, new BuildingSession.Request(
                    CONFIRM, page.menu.getUUID("Session"), 0, ""));
                h.assertTrue(refused.isEmpty() && WorkshopService.inspect(site.player, site.id) == null,
                    "stale access let another team switch jobs");
            } finally {
                manager.getChunk(chunk).unclaim(source, true);
            }
            h.assertTrue(original.equals(site.view().stamp()), "claim loss changed settings");
            site.job("wash_dough");
        }).thenSucceed();
    }
}
