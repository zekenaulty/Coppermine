package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.deployer.DeployerBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.LockCode;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Isolated hardware tests. Stage the authored settings, never transport a stack or advance a workpiece. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class PressingHouseGameTests {
    // The original Depot becomes permanent. The second bay gains a hot example at III.
    // At these three cells check actual acceptance of the earlier block, including orientation.
    static boolean keepsSurface(GameTestHelper h, WorkshopLot lot, int tier,
                                ConstructionPlan.Cell old, ConstructionPlan.Cell next) {
        if (next == null) return false;
        boolean floor = tier == 2 && old.offset().equals(lot.local(1, 0, 2))
            && old.symbol() == 'Z' && next.symbol() == 'F' && next.sample().equals(old.sample());
        boolean depot = tier == 2 && old.offset().equals(lot.local(1, 1, 2))
            && old.symbol() == 'Q' && next.symbol() == 'D' && next.sample().equals(old.sample());
        boolean heat = tier == 3 && old.offset().equals(lot.local(-1, 0, 2))
            && old.symbol() == 'Z' && next.symbol() == 'Z' && next.sample().is(SolarThermalContent.HEARTH.get());
        if (!(floor || depot || heat)) return false;
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        h.getLevel().setBlockAndUpdate(pos, old.sample());
        return next.matches(h.getLevel(), pos);
    }

    // Use the site's per-connection action with a fresh review for each paste. No batch setup.
    static void commission(GameTestHelper h, ServerPlayer player, UUID id) {
        var setup = WorkshopService.inspect(player, id);
        h.assertTrue(setup != null, "could not inspect the installed drawing");
        h.assertTrue(setup.unsafe().isEmpty(), "tier " + setup.site.plan().stage() + " " + setup.unsafe());
        for (int i = 0; i < setup.line.nodes.size(); ++i) {
            var node = setup.line.nodes.get(i);
            if (node.ready()) continue;
            var change = new WorkshopActions.Change(BuildingSession.Action.PASTE, i);
            var reply = WorkshopActions.run(player, setup, change, false);
            h.assertTrue(reply.preview() == null, "unexpected customization " + reply.note());
            setup = WorkshopService.inspect(player, id);
            h.assertTrue(setup != null && setup.line.nodes.get(i).ready(), node.target().key() + " " + reply.note());
        }
        h.assertTrue(setup.ready() && setup.trained(), "commissioning incomplete " + setup.unsafe());
    }

    private record Site(ServerPlayer owner, UUID id) {
        WorkshopSetup inspect() {
            return WorkshopService.inspect(owner, id);
        }

        void choose(GameTestHelper h, String key) {
            var view = inspect();
            int index = view.jobs.stream().map(WorkshopRoutes.Job::key).toList().indexOf(key);
            var change = new WorkshopActions.Change(BuildingSession.Action.JOB, index);
            var prompt = WorkshopActions.run(owner, view, change, false);
            h.assertTrue(change.equals(prompt.preview()), prompt.note());
            var result = WorkshopActions.run(owner, inspect(), change, true);
            var after = inspect();
            h.assertTrue(after.ready() && after.job.key().equals(key), result.note());
        }
    }

    // Only ownership and the hardware are staged. Start with blank, uncoupled conduits.
    private static Site register(PressClockworksGameTests.Shop shop) {
        var actor = IntegratedKilnGameTests.actor(shop.h, shop.lot.local(2, 1, 0));
        actor.setGameMode(GameType.SURVIVAL);
        var project = new CompoundTag();
        var id = UUID.randomUUID();
        Copperline.child(project, Blueprints.PAPER).putUUID("BuildingId", id);
        shop.lot.record(actor, VillageBlueprint.PRESS_HOUSE, project, "");
        var record = VillageCommissions.Villages.in(shop.level).workshop(id);
        record.putString("Branch", shop.plan.branch());
        record.putInt("Stage", shop.plan.stage());
        return new Site(actor, id);
    }

    static void configure(ServerLevel level, WorkshopRoutes.Target target) {
        var c = (CopperlineConduitEntity) level.getBlockEntity(target.pos());
        for (var face : target.faces()) {
            var settings = face.settings().save(level.registryAccess());
            c.rule(ConduitDomain.ITEM, face.arm(), face.target(), face.rule()).load(settings, level.registryAccess());
        }
        c.portsChanged();
    }

    static WorkshopRoutes.Job job(ServerLevel level, WorkshopLot lot, int stage, String key) {
        return PressingHouseJobs.jobs(level, lot, stage).stream()
            .filter(job -> job.key().equals(key)).findFirst().orElseThrow();
    }

    @GameTest(template = "works_lot", batch = "workshop_basin", timeoutTicks = 1400)
    public static void bothInstalledPressesDeliverAndWaitForACompleteBatch(GameTestHelper h) {
        var level = h.getLevel();
        var shop = new PressClockworksGameTests.Shop(h, new BlockPos(12, 2, 12), Direction.WEST);
        shop.grow(2);
        var lot = shop.lot;
        var depot = (BarrelBlockEntity) shop.at(2, 1, 2);
        var feed = (BarrelBlockEntity) shop.at(-1, 1, 4);
        var catchBox = (BarrelBlockEntity) shop.at(-1, 1, 0);
        var basin = (BasinBlockEntity) shop.at(-1, 1, 2);
        // Overlay only independent active arms to stress both lines together.
        job(level, lot, 2, "copper_sheet").targets().forEach(t -> configure(level, t));
        var cold = job(level, lot, 2, "deepslate");
        var hot = job(level, lot, 2, "netherrack");
        basin.getFilter().setFilter(PressingHouseJobs.basinProduct(cold.key()));
        cold.targets().stream().filter(t -> t.key().startsWith("basin.")).forEach(t -> configure(level, t));
        var coal = BuiltInRegistries.ITEM.get(Copperline.id("coal_dust"));
        h.startSequence().thenWaitUntil(shop::ready).thenExecute(() -> {
            depot.setItem(0, new ItemStack(Items.COPPER_INGOT, 2));
            depot.setItem(1, new ItemStack(Items.GOLD_INGOT));
            feed.setItem(0, new ItemStack(Items.STONE, 4));
        }).thenIdle(80).thenExecute(() -> {
            h.assertTrue(feed.countItem(Items.STONE) == 4 && basin.getInputInventory().isEmpty(),
                "spent a partial batch before gravel");
            feed.setItem(1, new ItemStack(Items.GRAVEL, 2));
        }).thenWaitUntil(() -> h.assertTrue(catchBox.countItem(Items.COBBLED_DEEPSLATE) == 2
            && depot.countItem(AllItems.COPPER_SHEET.get()) == 2, "both cold orders"))
          .thenExecute(() -> {
              h.assertTrue(feed.isEmpty() && depot.countItem(Items.GOLD_INGOT) == 1
                  && depot.countItem(Items.COPPER_INGOT) == 0, "wrong stock or mistaken return");
              basin.getFilter().setFilter(PressingHouseJobs.basinProduct(hot.key()));
              hot.targets().forEach(t -> configure(level, t));
              feed.setItem(0, new ItemStack(Items.COBBLESTONE, 4));
              feed.setItem(1, new ItemStack(Items.REDSTONE, 2));
              feed.setItem(2, new ItemStack(coal, 2));
          }).thenWaitUntil(() -> h.assertTrue(feed.isEmpty(), "missing metered charge"))
          .thenIdle(150).thenExecute(() -> {
              h.assertTrue(basin.getOutputInventory().isEmpty() && catchBox.countItem(Items.NETHERRACK) == 0,
                  "made a hot order without heat");
              level.setBlockAndUpdate(lot.local(-1, 0, 2), SolarThermalContent.HEARTH.get().defaultBlockState());
          }).thenWaitUntil(() -> h.assertTrue(catchBox.countItem(Items.NETHERRACK) == 4
              && catchBox.countItem(Items.COBBLED_DEEPSLATE) == 2 && basin.getInputInventory().isEmpty()
              && basin.getOutputInventory().isEmpty(), "lost output or made magma"))
          .thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 2700)
    public static void pressingOrderCraftsTwoPaidBatchesAndReturnsToSharedSheets(GameTestHelper h) {
        var shop = new PressClockworksGameTests.Shop(h, new BlockPos(12, 2, 12), Direction.SOUTH);
        shop.grow(3);
        var site = register(shop);
        var stock = (BarrelBlockEntity) shop.at(2, 1, 2);
        var output = (BarrelBlockEntity) shop.at(2, 3, 0);
        var table = (ProjectTableEntity) shop.at(1, 1, 0);
        var conduit = SolarThermalContent.CONDUIT_ITEM.get();
        var charge = List.of(AllItems.ANDESITE_ALLOY.asStack().copyWithCount(4),
            new ItemStack(Items.REDSTONE, 2), AllBlocks.SHAFT.asStack().copyWithCount(2),
            AllBlocks.FLUID_PIPE.asStack().copyWithCount(2));
        h.startSequence().thenWaitUntil(shop::ready).thenExecute(() -> {
            commission(h, site.owner(), site.id());
            site.choose(h, "conduit");
            h.assertTrue(table.isPinned(), "pattern missing");
            h.assertTrue(table.sideMode(shop.lot.forward()) == ProjectTableEntity.PortMode.INPUT
                && table.sideMode(Direction.UP) == ProjectTableEntity.PortMode.CRAFTED_OUTPUT, "check table input and crafted output");
            stock.setItem(0, AllItems.COPPER_SHEET.asStack().copyWithCount(4));
            var both = PressOrderGuide.read(site.inspect());
            h.assertTrue(both.next().contains("4 Copper Ingots") && both.next().contains("table")
                && both.detail().contains("Missing") && stock.countItem(AllItems.COPPER_SHEET.get()) == 4,
                "returned sheets must stay put and cannot hide either shortage " + both);
            stock.setItem(0, new ItemStack(Items.COPPER_INGOT, 4));
            var drawer = PressOrderGuide.read(site.inspect());
            h.assertTrue(drawer.next().contains("table") && !drawer.next().contains("Ingot"), "drawer only " + drawer);
            stock.setItem(0, ItemStack.EMPTY);
            for (var stack : charge)
                h.assertTrue(table.depositDrawer(-1, stack.copy(), false).isEmpty(), "drawer refused payment");
            var feed = PressOrderGuide.read(site.inspect());
            h.assertTrue(feed.next().contains("4 Copper Ingots") && !feed.detail().contains("Missing"), "feed only " + feed);
            for (int slot = 0; slot < output.getContainerSize(); ++slot)
                output.setItem(slot, new ItemStack(Items.DIRT, 64));
            stock.setItem(0, new ItemStack(Items.COPPER_INGOT, 8));
        }).thenWaitUntil(() -> {
            // An empty feed can mean all eight ingots are still waiting on the Depot.
            h.assertTrue(PressOrderGuide.read(site.inspect()).next().isEmpty(), "asked for more during a paid batch");
            h.assertTrue(ProjectAutoCraft.peek(table).is(conduit), "waiting for a payable order behind the full receiver");
        }).thenIdle(160).thenExecute(() -> {
              h.assertTrue(output.countItem(conduit) == 0 && output.countItem(Items.DIRT) == 27 * 64,
                  "displaced receiver stock");
              output.setItem(0, ItemStack.EMPTY);
          }).thenWaitUntil(() -> h.assertTrue(output.countItem(conduit) == 16, "two paid orders, delivered " + output.countItem(conduit)
              + " buffered " + table.bufferedCraft() + " sheets " + table.physicalSupply(AllItems.COPPER_SHEET.asStack())
              + " depot " + ((DepotBlockEntity) shop.at(1, 1, 2)).getHeldItem()
              + " drawer groups " + table.occupiedDrawerGroups() + " craft " + ProjectAutoCraft.peek(table)))
          .thenExecute(() -> {
              h.assertTrue(output.countItem(Items.DIRT) == 26 * 64, "disturbed unrelated stock");
              for (var stack : charge) h.assertTrue(table.countItem(stack.getItem()) == 0, "unspent input");
              h.assertTrue(table.countItem(AllItems.COPPER_SHEET.get()) == 0, "unused sheets");
          }).thenWaitUntil(() -> {
              // The last sheets can be spent while the press head is still returning.
              var busy = site.inspect().order.busy;
              h.assertTrue(busy.isEmpty(), busy);
          }).thenExecute(() -> {
              site.choose(h, "iron_sheet");
              stock.setItem(0, new ItemStack(Items.IRON_INGOT));
          }).thenWaitUntil(() -> h.assertTrue(stock.countItem(AllItems.IRON_SHEET.get()) == 1
              && output.countItem(conduit) == 16, "sheet did not return to the same barrel"))
          .thenWaitUntil(() -> h.assertTrue(site.inspect().order.busy.isEmpty(), "press still returning"))
          .thenExecute(() -> checkBarrelUpgrades(shop, site, stock, table))
          .thenSucceed();
    }

    // Compare the same paid line in one tick, before any staged input can move.
    private static void checkBarrelUpgrades(PressClockworksGameTests.Shop shop, Site site,
                                            BarrelBlockEntity stock, ProjectTableEntity table) {
        var h = shop.h;
        site.choose(h, "conduit");
        var pos = stock.getBlockPos();
        var sheet = AllItems.COPPER_SHEET.asStack();
        var depot = (DepotBlockEntity) shop.at(1, 1, 2);
        stock.setItem(1, sheet.copyWithCount(4));
        stock.setItem(2, new ItemStack(Items.COPPER_INGOT));
        depot.setHeldItem(new ItemStack(Items.COPPER_INGOT));
        h.assertTrue(table.depositDrawer(-1, sheet.copy(), false).isEmpty() && table.setReserveStacks(sheet, 1),
            "could not stage a reserved sheet");
        var expected = PressOrderGuide.read(site.inspect());
        h.assertTrue(expected.next().contains("2 Copper Ingots") && expected.detail().contains("1 on Depot")
            && expected.detail().contains("4 × Copper Sheet left") && expected.detail().contains("Missing from Supplies"),
            "counted reserved or retained sheets, or missed Depot work " + expected);
        for (var tier : StorageTier.UPGRADES) {
            h.assertTrue(StorageUpgrade.upgrade(shop.level, pos, tier) == StorageUpgrade.Result.UPGRADED, "upgrade " + tier);
            var bin = (TieredStorageEntity) shop.at(2, 1, 2);
            var before = bin.saveWithFullMetadata(shop.level.registryAccess());
            var actual = PressOrderGuide.read(site.inspect());
            h.assertTrue(actual.equals(expected) && bin.saveWithFullMetadata(shop.level.registryAccess()).equals(before),
                tier + " changed stock or feedback " + actual);
        }
        var bin = (TieredStorageEntity) shop.at(2, 1, 2);
        bin.setLootTable(BuiltInLootTables.SIMPLE_DUNGEON);
        var unopened = PressOrderGuide.read(site.inspect());
        h.assertTrue(unopened.next().contains("access") && unopened.detail().isEmpty() && bin.getLootTable() != null,
            "inspected unopened loot");
        bin.setLootTable(null);
        h.assertTrue(bin.fit(new ItemStack(ProjectTableContent.MATRICES.get(0).get())) == 1
            && bin.stock().insert(sheet.copyWithCount(64), false).isEmpty(), "fit counted barrel");
        long revision = bin.stock().revision();
        var fitted = PressOrderGuide.read(site.inspect());
        h.assertTrue(fitted.next().equals(expected.next()) && fitted.detail().contains("68 × Copper Sheet left")
            && bin.stock().revision() == revision, "counted barrel " + fitted);
        var lock = DataComponentPatch.builder().set(DataComponents.LOCK, new LockCode("Service key")).build();
        table.applyComponents(DataComponentMap.EMPTY, lock);
        var before = table.saveWithFullMetadata(shop.level.registryAccess());
        var privateTable = PressOrderGuide.read(site.inspect());
        h.assertTrue(privateTable.bill().equals(fitted.bill()) && privateTable.next().equals("Check access to the front Project Table.")
            && privateTable.detail().isEmpty() && table.saveWithFullMetadata(shop.level.registryAccess()).equals(before),
            "disclosed a shortage or changed a locked table " + privateTable);
        table.applyComponents(DataComponentMap.EMPTY, DataComponentPatch.EMPTY);
        h.assertTrue(PressOrderGuide.read(site.inspect()).equals(fitted), "feedback did not recover after unlocking the table");
        bin.applyComponents(DataComponentMap.EMPTY, lock);
        var locked = PressOrderGuide.read(site.inspect());
        h.assertTrue(locked.next().contains("access") && locked.detail().isEmpty() && bin.stock().revision() == revision
            && table.physicalSupply(sheet) == 1 && table.availableSupply(sheet) == 0
            && depot.getHeldItem().is(Items.COPPER_INGOT), "inspection exposed or changed protected stock");
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 2600)
    public static void twoClockmakerRollsFromStockKeepTheirOwnSalvage(GameTestHelper h) {
        var level = h.getLevel();
        var shop = new PressClockworksGameTests.Shop(h, new BlockPos(12, 2, 12), Direction.EAST);
        shop.grow(2);
        var lot = shop.lot;
        shop.fit(WorkshopClockmaker.plan());
        h.assertTrue(WorkshopClockmaker.installed(level, lot), "setup incorrectly requires a live drive");
        var site = register(shop);
        var stock = (BarrelBlockEntity) shop.at(6, 2, 5);
        var results = (BarrelBlockEntity) shop.at(6, 1, 7);
        var recipe = SequencedAssemblyHelper.findRecipesForProduct(level, AllItems.PRECISION_MECHANISM.get()).getFirst();
        h.startSequence().thenWaitUntil(shop::ready).thenExecute(() -> {
            var first = site.inspect();
            h.assertTrue(first != null && first.bench && first.line.nodes.size() == 12, "missing bench targets");
            h.assertTrue(first.unsafe().isEmpty(), first.unsafe());
            WorkshopCommission.supply(site.owner(), first, true);
            for (int i = 0; i < 6; i++) {
                var change = new WorkshopActions.Change(BuildingSession.Action.PASTE, i);
                var result = WorkshopActions.run(site.owner(), site.inspect(), change, false);
                h.assertTrue(site.inspect().line.nodes.get(i).ready(), result.note());
            }
            var restore = new WorkshopActions.Change(BuildingSession.Action.RESTORE, 0);
            h.assertTrue(WorkshopActions.run(site.owner(), site.inspect(), restore, false).preview() == null
                && !site.inspect().trained(), "early restore bypassed the lesson");
            var reissue = new WorkshopActions.Change(BuildingSession.Action.REISSUE, 0);
            WorkshopActions.run(site.owner(), site.inspect(), reissue, false);
            h.assertTrue(site.inspect().line.nodes.stream().filter(WorkshopConnections.Node::ready).count() == 6,
                "reissue forgot progress");
            commission(h, site.owner(), site.id());
            h.assertTrue(site.owner().getInventory().items.stream().noneMatch(s -> !WorkshopCommission.guide(s).isEmpty()),
                "plans still carried after commissioning");
            for (int d : List.of(4, 6)) {
                var pipe = (CopperlineConduitEntity) shop.at(6, 3, d);
                pipe.port(ConduitDomain.ITEM, lot.forward().getCounterClockWise()).insertChannel = 8;
                pipe.portsChanged();
            }
            var damaged = site.inspect();
            h.assertTrue(damaged.trained() && !damaged.ready()
                && restore.equals(WorkshopActions.run(site.owner(), damaged, restore, false).preview()),
                "damaged connections lost recovery");
            WorkshopActions.run(site.owner(), site.inspect(), restore, true);
            h.assertTrue(site.inspect().ready(), "restore left a wrong channel");
        }).thenWaitUntil(() -> h.assertTrue(WorkshopClockmaker.ready(level, lot),
            WorkshopClockmaker.issue(level, lot))).thenExecute(() -> {
                stock.setItem(0, AllItems.GOLDEN_SHEET.asStack().copyWithCount(2));
                stock.setItem(1, AllBlocks.COGWHEEL.asStack().copyWithCount(10));
                stock.setItem(2, AllBlocks.LARGE_COGWHEEL.asStack().copyWithCount(10));
                stock.setItem(3, new ItemStack(Items.IRON_NUGGET, 10));
                for (int i = 0; i < results.getContainerSize(); i++) results.setItem(i, new ItemStack(Items.DIRT, 64));
            }).thenWaitUntil(() -> {
                var work = ((DepotBlockEntity) shop.at(5, 1, 6)).getHeldItem();
                h.assertTrue(recipe.value().resultPool.stream().anyMatch(r -> ItemStack.matches(r.getStack(), work)),
                    "first roll missing from the blocked last Depot");
            }).thenIdle(60).thenExecute(() -> results.setItem(0, ItemStack.EMPTY))
            .thenWaitUntil(() -> h.assertTrue(!results.getItem(0).isEmpty(), "blocked output did not drain"))
            .thenExecute(() -> results.setItem(1, ItemStack.EMPTY))
            .thenWaitUntil(() -> {
                int delivered = 0;
                for (int i : List.of(0, 1)) {
                    var item = results.getItem(i);
                    if (item.isEmpty()) continue;
                    h.assertTrue(recipe.value().resultPool.stream().anyMatch(r ->
                        ItemStack.isSameItemSameComponents(item, r.getStack())), "unfinished work in results");
                    delivered += item.getCount();
                }
                h.assertTrue(delivered == 2 && stock.isEmpty(), "waiting for both paid rolls");
                for (int d = 4; d <= 6; d++) {
                    var hand = (DeployerBlockEntity) shop.at(5, 3, d);
                    var depot = (DepotBlockEntity) shop.at(5, 1, d);
                    h.assertTrue(hand.getPlayer().getMainHandItem().isEmpty() && depot.getHeldItem().isEmpty(),
                        "unspent kit at depth " + d);
                }
            }).thenSucceed();
    }
}
