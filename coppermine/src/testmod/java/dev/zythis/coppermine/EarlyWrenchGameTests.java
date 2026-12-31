package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.decoration.bracket.BracketedBlockEntityBehaviour;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** #891. Use the real Survival interaction chain, including block menus and claim events. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class EarlyWrenchGameTests {
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    private static ServerPlayer beginner(GameTestHelper h) {
        var p = OmniToolGameTests.smith(h);
        OmniInteractionGameTests.localConnection(p);
        p.setGameMode(GameType.SURVIVAL);
        p.setShiftKeyDown(false);
        var tool = OmniToolGameTests.fresh();
        p.setItemInHand(HAND, tool);
        h.assertTrue(BuilderSkill.rank(p) == 1 && !OmniTool.has(tool, OmniTool.Function.ENGINEERING)
            && OmniActionPayload.select(OmniTool.id(tool), OmniTool.Mode.WRENCH).apply(p), "early wrench unavailable");
        return p;
    }

    private static void click(ServerPlayer p, BlockPos at, Direction face, boolean shift, boolean ctrl) {
        var point = WrenchTurn.Basis.of(face, p.getDirection()).aim(at, WrenchTurn.Region.CENTER);
        p.setShiftKeyDown(shift);
        OmniWrench.setCtrl(p, ctrl);
        try {
            p.gameMode.useItemOn(p, p.serverLevel(), p.getMainHandItem(), HAND, new BlockHitResult(point, face, at, false));
        } finally {
            p.setShiftKeyDown(false);
            OmniWrench.setCtrl(p, false);
        }
    }

    @GameTest(template = "test_room", batch = "early_wrench", timeoutTicks = 40)
    public static void earlyWrenchSwapsEndsAndTurnsAxesWithoutUnlockingEngineering(GameTestHelper h) {
        var p = beginner(h);
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(3, 2, 3));
        var block = CompoundGearboxContent.TIERS.getFirst().get();
        var original = p.getMainHandItem().copy();
        for (var mode : new OmniTool.Mode[]{OmniTool.Mode.SMART, OmniTool.Mode.MINE, OmniTool.Mode.WRENCH}) {
            p.getMainHandItem().set(ToolmakingContent.OMNI_MODE.get(), mode);
            boolean ctrl = mode == OmniTool.Mode.MINE;
            for (var high : Direction.values()) {
                for (var face : Direction.values()) {
                    var from = block.defaultBlockState().setValue(CompoundGearboxBlock.FACING, high);
                    level.setBlockAndUpdate(at, from);
                    var old = level.getBlockEntity(at);
                    var turn = OmniWrench.preview(from, level, at, face, Vec3.atCenterOf(at), p.getDirection(), true);
                    h.assertTrue(turn != null && turn.region() == null && turn.outcome() == WrenchTurn.Outcome.TURNED,
                        "missing whole-face preview for " + high + "/" + face);
                    var next = turn.result();
                    click(p, at, face, false, ctrl);
                    var end = high.getAxis() == face.getAxis() ? high.getOpposite() : high.getClockWise(face.getAxis());
                    h.assertTrue(next != null && level.getBlockState(at) == next && level.getBlockEntity(at) == old
                        && block.highSpeedFace(next) == end && block.lowSpeedFace(next) == end.getOpposite(),
                        mode + " missed " + high + " on " + face + " " + level.getBlockState(at));
                }
            }
        }
        h.assertTrue(ItemStack.matches(original, p.getMainHandItem()), "turn awarded a fitting, XP or changed the tool");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "early_wrench", timeoutTicks = 40)
    public static void pickupRequiresWorkingEngineeringEvenWithCtrl(GameTestHelper h) {
        var p = beginner(h);
        var at = h.absolutePos(new BlockPos(3, 2, 3));
        var level = h.getLevel();
        var block = CompoundGearboxContent.TIERS.getFirst().get();
        var from = block.defaultBlockState();
        level.setBlockAndUpdate(at, from);
        var early = p.getMainHandItem();
        var engineer = OmniTool.add(early, OmniTool.Function.ENGINEERING);
        for (var tool : new ItemStack[]{early, engineer}) {
            p.setItemInHand(HAND, tool);
            for (boolean worn : new boolean[]{false, true}) {
                if (!worn && tool == engineer) continue;
                tool.setDamageValue(worn ? tool.getMaxDamage() - 1 : 0);
                for (var mode : new OmniTool.Mode[]{OmniTool.Mode.SMART, OmniTool.Mode.WRENCH}) {
                    tool.set(ToolmakingContent.OMNI_MODE.get(), mode);
                    for (boolean ctrl : new boolean[]{false, true}) {
                        if (worn) click(p, at, Direction.UP, false, ctrl);
                        click(p, at, Direction.UP, true, ctrl);
                        h.assertTrue(level.getBlockState(at) == from && p.getInventory().countItem(block.asItem()) == 0,
                            "worn or unfitted wrench altered the gearbox " + mode + "/" + ctrl);
                    }
                }
            }
        }
        engineer.setDamageValue(0);
        p.setItemInHand(HAND, engineer);
        for (boolean ctrl : new boolean[]{false, true}) {
            level.setBlockAndUpdate(at, from);
            click(p, at, Direction.UP, true, ctrl);
            h.assertTrue(level.isEmptyBlock(at) && p.getInventory().countItem(block.asItem()) == (ctrl ? 2 : 1),
                "fitted pickup lost or duplicated the machine");
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "early_wrench", timeoutTicks = 40)
    public static void earlyWrenchLeavesBracketsOnTheirShaft(GameTestHelper h) {
        var p = beginner(h);
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(3, 2, 3));
        var shaft = AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y);
        level.setBlockAndUpdate(at, shaft);
        var bracket = BlockEntityBehaviour.get(level, at, BracketedBlockEntityBehaviour.TYPE);
        var wood = AllBlocks.WOODEN_BRACKET;
        bracket.applyBracket(wood.getDefaultState());
        h.assertTrue(OmniWrench.preview(shaft, level, at, Direction.NORTH, Vec3.atCenterOf(at), p.getDirection(), true) == null,
            "bracket removal advertised as rotation");
        for (var mode : new OmniTool.Mode[]{OmniTool.Mode.SMART, OmniTool.Mode.WRENCH}) {
            p.getMainHandItem().set(ToolmakingContent.OMNI_MODE.get(), mode);
            for (boolean ctrl : new boolean[]{false, true}) for (boolean shift : new boolean[]{false, true}) {
                click(p, at, Direction.NORTH, shift, ctrl);
                h.assertTrue(bracket.isBracketPresent() && level.getBlockState(at) == shaft
                    && p.getInventory().countItem(wood.asItem()) == 0 && p.getInventory().countItem(AllBlocks.SHAFT.asItem()) == 0,
                    "early wrench took the bracket or shaft " + mode + "/" + ctrl + "/" + shift);
            }
        }
        var early = p.getMainHandItem();
        p.setItemInHand(HAND, OmniTool.add(early, OmniTool.Function.ENGINEERING));
        click(p, at, Direction.NORTH, false, true);
        h.assertTrue(!bracket.isBracketPresent() && level.getBlockState(at) == shaft
            && p.getInventory().countItem(wood.asItem()) == 1, "fitted wrench must only release the bracket");
        p.setItemInHand(HAND, early);
        click(p, at, Direction.NORTH, false, false);
        h.assertTrue(level.getBlockState(at).getValue(BlockStateProperties.AXIS) == Direction.Axis.X
            && p.getInventory().countItem(wood.asItem()) == 1, "bare shaft did not turn cleanly");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "early_wrench", timeoutTicks = 40)
    public static void ordinaryMachinesAndFittedDocksTurnButSpecialActionsStayGated(GameTestHelper h) {
        var p = beginner(h);
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(3, 2, 3));
        for (var block : new Block[]{AllBlocks.MECHANICAL_PRESS.get(),
                AllBlocks.ENCASED_FAN.get(), ArtisanGolemContent.BLOCK.get()}) {
            var from = block.defaultBlockState();
            level.setBlockAndUpdate(at, from);
            var old = level.getBlockEntity(at);
            if (old instanceof ArtisanGolemEntity dock) dock.tool.setStackInSlot(0, new ItemStack(Items.IRON_AXE));
            var point = WrenchTurn.Basis.of(Direction.UP, p.getDirection()).aim(at, WrenchTurn.Region.CENTER);
            var plan = WrenchTurn.plan(from, level, at, Direction.UP, point, p.getDirection());
            click(p, at, Direction.UP, false, false);
            h.assertTrue(plan.outcome() == WrenchTurn.Outcome.TURNED && level.getBlockState(at) == plan.result()
                && level.getBlockEntity(at) == old && p.containerMenu == p.inventoryMenu, "wrong early turn " + from);
            if (old instanceof ArtisanGolemEntity dock)
                h.assertTrue(dock.tool.getStackInSlot(0).is(Items.IRON_AXE), "dock lost its tool");
        }
        for (var from : new BlockState[]{AllBlocks.MECHANICAL_PUMP.getDefaultState(),
                AllBlocks.MECHANICAL_SAW.getDefaultState(), AllBlocks.COGWHEEL.getDefaultState()}) {
            level.setBlockAndUpdate(at, from);
            var face = from.hasProperty(BlockStateProperties.AXIS) && from.getValue(BlockStateProperties.AXIS) == Direction.Axis.Y
                ? Direction.NORTH : Direction.UP;
            var turn = OmniWrench.preview(from, level, at, face, Vec3.atCenterOf(at), p.getDirection(), true);
            click(p, at, face, false, true);
            h.assertTrue(turn != null && turn.result() != from && level.getBlockState(at) == turn.result(),
                "missing native early rotation " + from);
        }
        var pipe = AllBlocks.FLUID_PIPE.getDefaultState();
        level.setBlockAndUpdate(at, pipe);
        var before = level.getBlockState(at);
        click(p, at, Direction.UP, false, true);
        h.assertTrue(!OmniWrench.earlyRotation(before, level, at) && level.getBlockState(at) == before, "forced pipe conversion");
        level.setBlockAndUpdate(at, SolarThermalContent.SOLAR_RECEIVER.get().defaultBlockState());
        var receiver = (SolarHeatReceiverEntity) level.getBlockEntity(at);
        var cap = receiver.heatCap();
        click(p, at, Direction.UP, false, true);
        h.assertTrue(receiver.heatCap() == cap, "unfitted wrench changed heat setting");
        p.setItemInHand(HAND, OmniTool.add(p.getMainHandItem(), OmniTool.Function.ENGINEERING));
        click(p, at, Direction.UP, false, true);
        h.assertTrue(receiver.heatCap() != cap, "fitted heat setting was lost");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "early_wrench", timeoutTicks = 500)
    public static void earlyGearboxReconnectsTheWaterPressAndMakesOneSheet(GameTestHelper h) {
        var p = beginner(h);
        var level = h.getLevel();
        var family = VillageBlueprint.PRESS_HOUSE;
        var lot = WorkshopLot.of(family, h.absolutePos(new BlockPos(12, 1, 5)), Direction.SOUTH);
        var at = lot.local(4, 2, 2);
        var block = CompoundGearboxContent.TIERS.getFirst().get();
        var cells = WorkshopPlan.of(family, 2, "water").plan().oriented(lot.forward()).stream()
            .sorted(Comparator.comparingInt(c -> c.offset().getY())).toList();
        for (var cell : cells) {
            if (cell.clearance() || cell.symbol() == 'U') continue;
            var pos = lot.ground().offset(cell.offset());
            level.setBlockAndUpdate(pos, pos.equals(at)
                ? block.defaultBlockState().setValue(CompoundGearboxBlock.FACING, Direction.UP) : cell.sample());
        }
        for (var cell : cells) if (cell.symbol() == 'U') level.setBlockAndUpdate(lot.ground().offset(cell.offset()), cell.sample());
        var wheel = (KineticBlockEntity) level.getBlockEntity(lot.local(5, 2, 2));
        var machine = WorkshopPlan.anchor(lot, family);
        var press = (KineticBlockEntity) level.getBlockEntity(machine);
        var depot = (DepotBlockEntity) level.getBlockEntity(machine.below(2));
        var gear = (CompoundGearboxEntity) level.getBlockEntity(at);
        p.setPos(Vec3.atBottomCenterOf(lot.local(4, 1, 0)));
        h.startSequence().thenWaitUntil(() -> h.assertTrue(Math.abs(wheel.getSpeed()) == 8 && press.getSpeed() == 0,
            "expected live wheel and disconnected press")).thenExecute(() -> {
                var next = OmniWrench.nativeResult(level.getBlockState(at), level, at, Direction.NORTH);
                click(p, at, Direction.NORTH, false, false);
                h.assertTrue(level.getBlockState(at) == next && block.lowSpeedFace(next) == Direction.WEST
                    && block.highSpeedFace(next) == Direction.EAST, "wrong drive ends " + level.getBlockState(at));
            }).thenWaitUntil(() -> h.assertTrue(level.getBlockEntity(at) == gear && Math.abs(gear.shaftSpeed(Direction.WEST)) == 8
                && Math.abs(gear.shaftSpeed(Direction.EAST)) == 16 && Math.abs(press.getSpeed()) == 16,
                "expected 8 to 16, saw " + wheel.getSpeed() + "/" + press.getSpeed()))
            .thenExecute(() -> depot.setHeldItem(new ItemStack(Items.COPPER_INGOT)))
            .thenWaitUntil(() -> h.assertTrue(depot.getHeldItem().is(CopperlineGameTests.sheet())
                && depot.getHeldItem().getCount() == 1 && level.getBlockEntity(machine) == press, "press did not work"))
            .thenSucceed();
    }
}
