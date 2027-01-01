package dev.zythis.coppermine;

import com.simibubi.create.content.kinetics.saw.SawBlockEntity;
import dev.zythis.coppermine.BuildingSession.Action;
import dev.zythis.coppermine.SawmillStockGameTests.Yard;
import dev.zythis.coppermine.WorkshopActions.Change;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.LockCode;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class SawmillServiceGameTests {
    // The drawing or the in-place upgrade must supply this, never the test.
    static void commission(GameTestHelper h, ServerPlayer owner, java.util.UUID id) {
        var setup = WorkshopService.inspect(owner, id);
        h.assertTrue(setup != null && setup.unsafe().isEmpty(), "missing Sawmill service");
        var inventory = owner.getInventory();
        int pending = (int) setup.line.nodes.stream().filter(n -> !n.ready()).count();
        long copies = inventory.items.stream().filter(s -> WorkshopCommission.current(owner, s, setup.site)).count();
        h.assertTrue(copies == (pending == 0 ? 0 : 1), "expected one plan only for unfinished work, got " + copies);
        PressingHouseGameTests.commission(h, owner, id);
        h.assertTrue(inventory.items.stream().noneMatch(s -> !WorkshopCommission.guide(s).isEmpty()),
            "Sawmill plan still in inventory after filing");
    }

    private static CompoundTag status(Yard yard) {
        var setup = yard.inspect();
        var door = new BuildingSession.Door(BuildingSession.Kind.PLAQUE,
            BlockPos.of(setup.site.record().getLong(BuildingPlaque.KEY)), yard.level.dimension().location().toString(), "");
        var data = WorkshopService.open(yard.owner, setup, door, 0, null).getCompound("Service");
        WorkshopService.dismiss(yard.owner);
        return data;
    }

    @GameTest(template = "works_lot", batch = "sawmill_build", timeoutTicks = 900)
    public static void upgradedBinsAndReservedBoards(GameTestHelper h) {
        var yard = new Yard(h);
        yard.install(3);
        var street = WorkshopStorageGameTests.upgrade(h, yard.lot.local(1, 1, 0));
        var high = WorkshopStorageGameTests.upgrade(h, yard.lot.local(1, 3, 3));
        var rear = WorkshopStorageGameTests.upgrade(h, yard.lot.local(1, 1, 5));
        var drawer = (ProjectTableEntity) yard.at(2, 6);
        var boards = new ItemStack(Items.SPRUCE_PLANKS);
        h.startSequence().thenIdle(70).thenExecute(() -> {
            yard.commission();
            yard.choose("log_build");
            street.setLootTable(BuiltInLootTables.SIMPLE_DUNGEON);
            h.assertTrue(status(yard).getString("Fault").contains("access")
                && street.getLootTable() != null, "inspection unpacked loot");
            street.setLootTable(null);
            h.assertTrue(drawer.setReserveStacks(boards, 1), "drawer reserve");
            AdvancedWorksGameTests.put(drawer, "minecraft:spruce_planks", 64);
            rear.setItem(0, boards.copy());
            high.setItem(0, new ItemStack(Items.STRIPPED_SPRUCE_LOG));
            h.assertTrue(!WorkshopTrial.check(yard.level, yard.lot, yard.plan, true).isEmpty()
                && WorkshopActions.run(yard.owner, yard.inspect(), new Change(Action.JOB, 0), false).preview() == null,
                "adopted a waiting return");
            high.removeItem(0, 1);
            yard.arm();
            street.setItem(0, new ItemStack(Items.SPRUCE_LOG, 2));
            var data = status(yard);
            h.assertTrue(data.getString("Supply").contains("Street 2") && data.getString("Supply").contains("Rear stock 1")
                && data.getString("Supply").contains("available 0"), "inaccurate stock " + data.getString("Supply"));
        }).thenWaitUntil(() -> h.assertTrue(drawer.availableSupply(boards) == 12, "missing surplus"))
        .thenExecute(() -> {
            yard.verify();
            h.assertTrue(drawer.physicalSupply(boards) == 76 && rear.countItem(Items.SPRUCE_PLANKS) == 1, "lost stock");
            h.assertTrue(rear.fit(new ItemStack(ProjectTableContent.MATRICES.get(0).get())) == 1
                && rear.getContainerSize() == 0 && rear.stock().insert(boards.copyWithCount(64), false).isEmpty(),
                "fitted storage");
            var registry = yard.level.registryAccess();
            var before = rear.saveWithFullMetadata(registry);
            long version = rear.stock().revision();
            var guide = status(yard);
            h.assertTrue(guide.getString("Supply").contains("Rear stock 65") && guide.getString("Supply").contains("available 12")
                && before.equals(rear.saveWithFullMetadata(registry)) && rear.stock().revision() == version, "fitted count or mutation");
            rear.applyComponents(DataComponentMap.EMPTY, DataComponentPatch.builder()
                .set(DataComponents.LOCK, new LockCode("Owner only")).build());
            guide = status(yard);
            h.assertTrue(guide.getString("Supply").isEmpty() && guide.getString("Fault").contains("access")
                && !guide.getBoolean("Stocked") && rear.stock().revision() == version, "locked stock leaked");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "sawmill_build", timeoutTicks = 950)
    public static void repairOneFaceThenRestoreAndShipAgain(GameTestHelper h) {
        var yard = new Yard(h);
        yard.install(3);
        var street = (BarrelBlockEntity) yard.at(1, 0);
        var rear = (BarrelBlockEntity) yard.at(1, 5);
        var feed = (CopperlineConduitEntity) yard.at(1, 1);
        var lift = (CopperlineConduitEntity) yard.level.getBlockEntity(yard.lot.local(1, 2, 3));
        var saw = (SawBlockEntity) yard.at(1, 2);
        var other = feed.port(ConduitDomain.ITEM, Direction.EAST);
        var intake = feed.port(ConduitDomain.ITEM, Direction.NORTH);
        var over = lift.port(ConduitDomain.ITEM, Direction.UP);
        class Fault {
            void damage() {
                intake.extractChannel = 11;
                over.insertChannel = 12;
                feed.portsChanged();
                lift.portsChanged();
                h.assertTrue(!yard.inspect().ready() && yard.inspect().trained(), "lost repair history");
            }

            void confirm(Change change) {
                var result = WorkshopActions.run(yard.owner, yard.inspect(), change, false);
                h.assertTrue(change.equals(result.preview()) && !result.note().isBlank() && over.insertChannel == 12,
                    "missing preview or premature reset " + result.note());
                WorkshopActions.run(yard.owner, yard.inspect(), change, true);
                h.assertTrue(other.priority == 13, "unrelated face changed");
            }
        }
        var fault = new Fault();
        h.startSequence().thenIdle(75).thenExecute(() -> {
            yard.commission();
            yard.choose("log_boards");
            other.priority = 13;
            fault.damage();
            fault.confirm(new Change(Action.REPAIR, 0));
            h.assertTrue(intake.extractChannel == 0 && over.insertChannel == 12, "repair touched another face");
            fault.confirm(new Change(Action.REPAIR, 3));
            h.assertTrue(yard.inspect().ready(), "repair failed");
            street.setItem(0, new ItemStack(Items.OAK_LOG));
        }).thenWaitUntil(() -> h.assertTrue(!saw.inventory.isEmpty(), "blade idle"))
        .thenExecute(() -> h.assertTrue(WorkshopActions.run(yard.owner, yard.inspect(), new Change(Action.JOB, 0), false)
            .preview() == null && yard.inspect().job.key().equals("log_boards"), "switch during cut"))
        .thenWaitUntil(() -> h.assertTrue(rear.countItem(Items.OAK_PLANKS) == 6, "repair did not ship"))
        .thenExecute(() -> {
            fault.damage();
            fault.confirm(new Change(Action.RESTORE, 0));
            h.assertTrue(yard.inspect().ready() && rear.countItem(Items.OAK_PLANKS) == 6, "restore changed stock");
            street.setItem(0, new ItemStack(Items.SPRUCE_LOG));
        }).thenWaitUntil(() -> h.assertTrue(rear.countItem(Items.SPRUCE_PLANKS) == 6, "restore did not ship")).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "sawmill_exotics", timeoutTicks = 40)
    public static void paymentSpeciesSequenceAndYieldAreRequired(GameTestHelper h) {
        var proof = new SawmillShipment(SawmillJobs.find(3, "log_build"));
        var cut = Items.STRIPPED_SPRUCE_LOG;
        var product = Items.SPRUCE_PLANKS;
        proof.feed(Items.OAK_WOOD, 1);
        h.assertFalse(proof.cut(cut, 1, 1), "unpaid cut");
        proof.feed(Items.SPRUCE_LOG, 1);
        proof.feed(Items.OAK_LOG, 1);
        proof.collect(product, 6);
        proof.supply(product, 6);
        proof.cut(Items.STRIPPED_OAK_LOG, 1, 1);
        proof.lift(cut, 1);
        proof.refeed(cut, 1);
        h.assertFalse(proof.cut(product, 1, 6), "wrong species");
        proof.cut(cut, 1, 1);
        proof.refeed(cut, 1);
        h.assertFalse(proof.cut(product, 1, 6), "skipped return");
        proof.lift(cut, 1);
        proof.refeed(cut, 1);
        h.assertTrue(!proof.cut(product, 1, 5) && proof.cut(product, 1, 6), "wrong yield");
        proof.collect(product, 5);
        proof.supply(product, 4);
        proof.collect(Items.OAK_PLANKS, 1);
        h.assertFalse(proof.remaining(false).isEmpty(), "stale or mixed receipt");
        proof.collect(product, 1);
        h.assertFalse(proof.remaining(false).isEmpty(), "short drawer");
        proof.supply(product, 1);
        h.assertTrue(proof.remaining(false).isEmpty(), "missed delivery");
        h.succeed();
    }
}
