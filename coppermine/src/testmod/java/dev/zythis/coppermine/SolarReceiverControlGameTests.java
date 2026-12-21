package dev.zythis.coppermine;

import com.simibubi.create.AllItems;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The receiver must let a player choose ordinary heat without spending a superheated reserve. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class SolarReceiverControlGameTests {
    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void cappedReceiverUsesKindledPowerEvenWithThreeFullCells(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(3, 2, 3));
        level.setBlockAndUpdate(at, SolarThermalContent.SOLAR_RECEIVER.get().defaultBlockState());
        var receiver = (SolarHeatReceiverEntity) level.getBlockEntity(at);
        var cells = new java.util.ArrayList<InsulatedThermalCellEntity>();
        for (int i = 1; i <= 3; i++) {
            level.setBlockAndUpdate(at.east(i), SolarThermalContent.THERMAL_CELL.get().defaultBlockState());
            var cell = (InsulatedThermalCellEntity) level.getBlockEntity(at.east(i));
            cell.setStoredJoules(300_000);
            cells.add(cell);
        }
        receiver.setCap(HeatLevel.KINDLED);
        var secondAt = at.south();
        long[] start = {0};
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(receiver.heatLevel() == HeatLevel.KINDLED,
                        "A capped receiver must stay Kindled even though three cells can sustain Seething"))
                .thenExecute(() -> start[0] = cells.stream().mapToLong(InsulatedThermalCellEntity::storedJoules).sum())
                .thenIdle(40)
                .thenExecute(() -> {
                    long spent = start[0] - cells.stream().mapToLong(InsulatedThermalCellEntity::storedJoules).sum();
                    h.assertTrue(spent >= 15_000 && spent <= 23_000,
                            "Two seconds at 9 kW plus standby loss should spend about 18.3 kJ, spent " + spent);
                    var summary = SolarThermalNetwork.inspect(level, at);
                    h.assertTrue(summary.deliveredLevel() == HeatLevel.KINDLED && summary.receiverWatts() == 9_000,
                            "Network inspection must describe the actual capped output and draw");
                    level.setBlockAndUpdate(secondAt, SolarThermalContent.SOLAR_RECEIVER.get().defaultBlockState());
                    var second = (SolarHeatReceiverEntity) level.getBlockEntity(secondAt);
                    second.setCap(HeatLevel.SMOULDERING);
                    var pending = SolarThermalNetwork.inspect(level, at);
                    h.assertTrue(second.heatLevel() == HeatLevel.NONE && pending.receiverWatts() == 9_000,
                            "The new receiver must wait for a paid step");
                })
                .thenWaitUntil(() -> {
                    var mixed = SolarThermalNetwork.inspect(level, at);
                    h.assertTrue(mixed.deliveredLevel() == HeatLevel.KINDLED
                                    && mixed.lowestDeliveredLevel() == HeatLevel.SMOULDERING && mixed.receiverWatts() == 12_000,
                            "Mixed limits must report their real heat range and total draw");
                    level.removeBlock(secondAt, false);
                })
                .thenExecute(() -> receiver.setCap(HeatLevel.SEETHING))
                .thenWaitUntil(() -> h.assertTrue(receiver.heatLevel() == HeatLevel.SEETHING,
                        "Changing the cap back must still permit superheated recipes"))
                .thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void unevenReserveNeverExceedsOneStepPerCell(GameTestHelper h) {
        BlockPos at = new BlockPos(2, 2, 2);
        h.setBlock(at, SolarThermalContent.SOLAR_RECEIVER.get());
        var receiver = (SolarHeatReceiverEntity)h.getBlockEntity(at);
        var cells = new InsulatedThermalCellEntity[3];
        for (int i = 0; i < cells.length; i++) {
            var pos = at.east(i + 1);
            h.setBlock(pos, SolarThermalContent.THERMAL_CELL.get());
            cells[i] = (InsulatedThermalCellEntity)h.getBlockEntity(pos);
            cells[i].setStoredJoules(i == 2 ? 1 : 20_000);
        }
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(receiver.heatLevel() == HeatLevel.SEETHING,
                        "two full-rate cells should sustain Seething heat"))
                .thenExecute(() -> {
                    h.assertTrue(cells[0].storedJoules() >= 14_000 && cells[1].storedJoules() >= 14_000,
                            "a base cell supplied more than 6 kJ in one step");
                    h.assertTrue(cells[0].storedJoules() + cells[1].storedJoules() + cells[2].storedJoules() == 28_001,
                            "the first Seething step must cost exactly 12 kJ");
                })
                .thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void wrenchLimitSurvivesSurvivalPickupAndPlacement(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(3, 2, 3));
        var movedAt = at.south(3);
        level.setBlockAndUpdate(at, SolarThermalContent.SOLAR_RECEIVER.get().defaultBlockState());
        var receiver = (SolarHeatReceiverEntity) level.getBlockEntity(at);
        var player = IntegratedKilnGameTests.actor(h, at);
        player.setItemInHand(InteractionHand.MAIN_HAND, AllItems.WRENCH.asStack());
        var hit = new BlockHitResult(Vec3.atCenterOf(at), Direction.NORTH, at, false);
        SolarThermalContent.SOLAR_RECEIVER.get().onWrenched(level.getBlockState(at),
                new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        h.assertTrue(receiver.heatCap() == HeatLevel.KINDLED, "First wrench use must select Kindled");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        h.assertTrue(player.gameMode.destroyBlock(at), "Could not mine the receiver in survival");
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(1.2));
        h.assertTrue(drops.size() == 1, "Expected one packed receiver, found " + drops.size());
        var packed = drops.getFirst().getItem().copy();
        drops.getFirst().discard();
        h.assertTrue(packed.has(FanModuleContent.CARGO.get()), "Receiver drop lost its heat limit");
        level.setBlockAndUpdate(movedAt.below(), Blocks.STONE.defaultBlockState());
        player.setPos(movedAt.getX() + .5, movedAt.getY(), movedAt.getZ() + 1.4);
        player.setItemInHand(InteractionHand.MAIN_HAND, packed);
        player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(movedAt.below()).add(0, .5, 0), Direction.UP, movedAt.below(), false));
        h.assertTrue(level.getBlockEntity(movedAt) instanceof SolarHeatReceiverEntity moved
                        && moved.heatCap() == HeatLevel.KINDLED,
                "Relocating a receiver must retain the selected heat limit");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void heatLimitRoundTripsAndOldReceiversKeepTheirOriginalMaximum(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(3, 2, 3));
        var state = SolarThermalContent.SOLAR_RECEIVER.get().defaultBlockState();
        var receiver = new SolarHeatReceiverEntity(at, state);
        h.assertTrue(receiver.heatCap() == HeatLevel.SEETHING, "Legacy default changed");
        receiver.setCap(HeatLevel.SMOULDERING);
        var saved = receiver.saveWithoutMetadata(level.registryAccess());
        var copy = new SolarHeatReceiverEntity(at, state);
        copy.loadWithComponents(saved, level.registryAccess());
        h.assertTrue(copy.heatCap() == HeatLevel.SMOULDERING, "Save/reload lost the cap");
        saved.putString("Cap", "unknown_future_setting");
        copy.loadWithComponents(saved, level.registryAccess());
        h.assertTrue(copy.heatCap() == HeatLevel.SEETHING, "Unknown saved cap must use the compatible default");
        h.assertTrue(ThermalReceiver.nextCap(HeatLevel.SMOULDERING) == HeatLevel.SEETHING,
                "The receiver and hearth must use the same wrench cycle");
        h.succeed();
    }
}
