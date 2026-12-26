package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.base.DirectionalAxisKineticBlock;
import com.simibubi.create.content.kinetics.base.IRotate;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.crank.HandCrankBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A companion turning a Create Hand Crank (#398), measured against a player turning the same crank. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class CompanionCrankGameTests {
    private static Item part(String name) {
        return BuiltInRegistries.ITEM.get(Copperline.id(name));
    }

    /** {@code state} with whichever axis flag makes it turn about X, so it shares the crank's shaft line. */
    private static BlockState alongX(BlockState state) {
        for (boolean first : new boolean[] {true, false}) {
            var turned = state.setValue(DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE, first);
            if (((IRotate) turned.getBlock()).getRotationAxis(turned) == Direction.Axis.X) return turned;
        }
        throw new IllegalStateException("no X axis for " + state);
    }

    /** An upward saw at (3,2,3) on an X shaft line, a Hand Crank on its east face and, if asked, a press on its west face. */
    private record Rig(BlockPos saw, BlockPos crank, BlockPos press, ServerPlayer owner) {
        static Rig build(GameTestHelper h, boolean press) {
            var level = h.getLevel();
            for (int x = 0; x <= 7; x++) for (int z = 0; z <= 7; z++) {
                level.setBlockAndUpdate(h.absolutePos(new BlockPos(x, 1, z)), Blocks.STONE.defaultBlockState());
                for (int y = 2; y <= 4; y++) level.setBlockAndUpdate(h.absolutePos(new BlockPos(x, y, z)), Blocks.AIR.defaultBlockState());
            }
            var saw = h.absolutePos(new BlockPos(3, 2, 3));
            level.setBlockAndUpdate(saw, alongX(AllBlocks.MECHANICAL_SAW.getDefaultState().setValue(BlockStateProperties.FACING, Direction.UP)));
            var crank = saw.east();
            level.setBlockAndUpdate(crank, AllBlocks.HAND_CRANK.getDefaultState().setValue(BlockStateProperties.FACING, Direction.EAST));
            BlockPos pressPos = null;
            if (press) {
                pressPos = saw.west();
                level.setBlockAndUpdate(pressPos, AllBlocks.MECHANICAL_PRESS.getDefaultState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
            }
            var owner = IntegratedKilnGameTests.actor(h, saw.south(2));
            owner.setGameMode(GameType.SURVIVAL);
            return new Rig(saw, crank, pressPos, owner);
        }

        KineticBlockEntity kinetic(GameTestHelper h, BlockPos pos) {
            return (KineticBlockEntity) h.getLevel().getBlockEntity(pos);
        }

        HandCrankBlockEntity handle(GameTestHelper h) {
            return (HandCrankBlockEntity) h.getLevel().getBlockEntity(crank);
        }

        BlockHitResult hit() {
            return new BlockHitResult(Vec3.atCenterOf(crank), Direction.EAST, crank, false);
        }

        void useHandle() {
            owner.gameMode.useItemOn(owner, owner.serverLevel(), owner.getMainHandItem(), InteractionHand.MAIN_HAND, hit());
        }

        void select(GameTestHelper h, CompanionGolem golem) {
            owner.setItemInHand(InteractionHand.MAIN_HAND, OmniToolGameTests.fresh());
            owner.setShiftKeyDown(true);
            golem.mobInteract(owner, InteractionHand.MAIN_HAND);
            h.assertTrue(CompanionWork.selected(owner) == golem, "Shift-use did not select the fitted companion");
        }

        void drop(GameTestHelper h, Item item) {
            var entity = new ItemEntity(h.getLevel(), saw.getX() + .5, saw.getY() + .9, saw.getZ() + .5, new ItemStack(item));
            entity.setDeltaMovement(Vec3.ZERO);
            h.getLevel().addFreshEntity(entity);
        }

        int loose(GameTestHelper h, Item item) {
            int total = 0;
            for (var entity : h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(saw).inflate(3)))
                if (entity.getItem().is(item)) total += entity.getItem().getCount();
            return total;
        }
    }

    private static CompanionGolem companion(GameTestHelper h, ServerPlayer owner, BlockPos at) {
        var level = h.getLevel();
        var golem = CompanionContent.TYPE.get().create(level);
        golem.moveTo(at, 0, 0);
        golem.deploy(owner, new ItemStack(CompanionContent.COMPANION.get()));
        h.assertTrue(golem.workshop().fit(OmniToolGameTests.fresh(), false) == 1, "fixture could not fit the Omni-Tool");
        h.assertTrue(level.addFreshEntity(golem), "fixture could not deploy the companion");
        CompanionRecovery.deployed(level, golem);
        return golem;
    }

    @GameTest(template = "test_room", timeoutTicks = 300)
    public static void aPlayerTurningTheCrankCutsAPressureFrameIntoEightBushings(GameTestHelper h) {
        // The manual baseline: the same saw, turned by hand as a player holds use on the crank.
        var rig = Rig.build(h, false);
        int[] tick = {0};
        h.onEachTick(() -> {
            if (tick[0]++ % 4 == 0) rig.owner.gameMode.useItemOn(rig.owner, h.getLevel(), ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(rig.crank), Direction.EAST, rig.crank, false));
            if (tick[0] == 20) {
                var saw = rig.kinetic(h, rig.saw);
                h.assertTrue(Math.abs(saw.getSpeed()) == 32 && !saw.isOverStressed(), "a hand-turned crank ran the saw at " + saw.getSpeed());
                rig.drop(h, part("pressure_frame"));
            }
        });
        h.succeedWhen(() -> h.assertTrue(tick[0] > 20 && rig.loose(h, part("mill_bushing")) == 8 && rig.loose(h, part("pressure_frame")) == 0,
            "hand cranking cut " + rig.loose(h, part("mill_bushing")) + " bushings so far"));
    }

    @GameTest(template = "test_room", timeoutTicks = 300)
    public static void aCompanionTurningTheCrankCutsTheSameFrame(GameTestHelper h) {
        var rig = Rig.build(h, false);
        var level = h.getLevel();
        var golem = companion(h, rig.owner, rig.crank.south());
        rig.select(h, golem);
        float exhaustion = rig.owner.getFoodData().getExhaustionLevel();
        rig.useHandle();
        var job = golem.work();
        h.assertTrue(job != null && job.site == CompanionWork.CRANK && job.pos.equals(rig.crank)
                && golem.links().size() == 1 && CompanionWork.selected(rig.owner) == null,
            "the selected Omni-Tool click did not link the Hand Crank");
        h.assertTrue(rig.handle(h).inUse == 0 && !rig.handle(h).backwards && BuilderSkill.marks(rig.owner) == 0
                && rig.owner.getFoodData().getExhaustionLevel() == exhaustion, "linking also turned the crank by hand");
        int[] tick = {0};
        h.onEachTick(() -> {
            golem.tickCount++;
            golem.workStep(level, rig.owner);
            if (++tick[0] == 20) {
                var saw = rig.kinetic(h, rig.saw);
                h.assertTrue(golem.work() != null && golem.work().status == CompanionWork.Status.CRANKING,
                    "the companion is not turning the crank: " + (golem.work() == null ? "no work" : golem.work().status));
                h.assertTrue(Math.abs(saw.getSpeed()) == 32 && !saw.isOverStressed() && rig.handle(h).inUse > 0,
                    "a companion-turned crank ran the saw at " + saw.getSpeed());
                h.assertTrue(BuilderSkill.marks(rig.owner) == 0, "the owner earned Builder practice for the companion's cranking");
                rig.drop(h, part("pressure_frame"));
            }
        });
        h.succeedWhen(() -> h.assertTrue(tick[0] > 20 && rig.loose(h, part("mill_bushing")) == 8 && rig.loose(h, part("pressure_frame")) == 0,
            "the companion's crank cut " + rig.loose(h, part("mill_bushing")) + " bushings so far"));
    }

    @GameTest(template = "test_room")
    public static void deniedCrankUseKeepsTheSelectionWithoutLinkingOrTurning(GameTestHelper h) {
        var rig = Rig.build(h, false);
        var golem = companion(h, rig.owner, rig.crank.south());
        rig.select(h, golem);
        float exhaustion = rig.owner.getFoodData().getExhaustionLevel();
        for (boolean denyBlock : new boolean[] {true, false}) {
            var denied = new PlayerInteractEvent.RightClickBlock(rig.owner, InteractionHand.MAIN_HAND, rig.crank, rig.hit());
            if (denyBlock) denied.setUseBlock(TriState.FALSE);
            else denied.setUseItem(TriState.FALSE);
            NeoForge.EVENT_BUS.post(denied);
            h.assertTrue(denied.isCanceled() && denied.getCancellationResult() == InteractionResult.FAIL,
                "a prior " + (denyBlock ? "block" : "item") + " denial reached Create");
        }
        boolean mayBuild = rig.owner.getAbilities().mayBuild;
        rig.owner.getAbilities().mayBuild = false;
        try {
            rig.useHandle();
        } finally {
            rig.owner.getAbilities().mayBuild = mayBuild;
        }
        h.assertTrue(golem.links().isEmpty() && CompanionWork.selected(rig.owner) == golem
                && rig.handle(h).inUse == 0 && BuilderSkill.marks(rig.owner) == 0
                && rig.owner.getFoodData().getExhaustionLevel() == exhaustion, "denied crank use assigned, turned or lost selection");
        rig.useHandle();
        h.assertTrue(golem.work() != null && golem.work().site == CompanionWork.CRANK, "allowed retry lost the assignment");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void anUnselectedOmniToolStillTurnsTheCrankByHand(GameTestHelper h) {
        var rig = Rig.build(h, false);
        rig.owner.setItemInHand(InteractionHand.MAIN_HAND, OmniToolGameTests.fresh());
        rig.owner.setShiftKeyDown(true);
        rig.useHandle();
        h.assertTrue(rig.handle(h).inUse > 0 && rig.handle(h).backwards && BuilderSkill.marks(rig.owner) == 1,
            "ordinary crouch-use lost the manual reverse or its Building practice");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void twoCompanionsTurnOneCrankAtCreateSpeedAndStressAndStopWhenRecalled(GameTestHelper h) {
        var rig = Rig.build(h, true);
        var level = h.getLevel();
        var first = companion(h, rig.owner, rig.crank.south());
        var second = companion(h, rig.owner, rig.crank.north());
        for (var golem : new CompanionGolem[] {first, second})
            golem.assign(new CompanionWork(CompanionWork.CRANK, level.dimension(), rig.crank));
        // Create's own figures for this line: the crank's capacity against the saw and press at the same speed.
        double capacity = BlockStressValues.getCapacity(AllBlocks.HAND_CRANK.get());
        double load = BlockStressValues.getImpact(AllBlocks.MECHANICAL_SAW.get()) + BlockStressValues.getImpact(AllBlocks.MECHANICAL_PRESS.get());
        boolean overloaded = load > capacity;
        int[] tick = {0};
        boolean[] recalled = {false};
        h.onEachTick(() -> {
            tick[0]++;
            if (!recalled[0]) for (var golem : new CompanionGolem[] {first, second}) {
                golem.tickCount++;
                golem.workStep(level, rig.owner);
            }
            if (tick[0] == 20) {
                var saw = rig.kinetic(h, rig.saw);
                var press = rig.kinetic(h, rig.press);
                h.assertTrue(Math.abs(saw.getTheoreticalSpeed()) == 32 && Math.abs(press.getTheoreticalSpeed()) == 32,
                    "two companions should turn the crank at its own 32 RPM, not faster: saw " + saw.getTheoreticalSpeed()
                        + ", press " + press.getTheoreticalSpeed());
                h.assertTrue(saw.isOverStressed() == overloaded && press.isOverStressed() == overloaded,
                    "the line should be " + (overloaded ? "" : "not ") + "overstressed: capacity " + capacity + " su/RPM, load " + load
                        + " su/RPM, saw " + saw.isOverStressed() + ", press " + press.isOverStressed());
                first.release(level);
                second.release(level);
                recalled[0] = true;
            }
            if (tick[0] == 40) {
                var saw = rig.kinetic(h, rig.saw);
                h.assertTrue(rig.handle(h).inUse == 0 && saw.getTheoreticalSpeed() == 0,
                    "the crank kept turning after both companions were recalled: inUse " + rig.handle(h).inUse
                        + ", saw " + saw.getTheoreticalSpeed());
                h.assertTrue(first.links().isEmpty() && second.links().isEmpty(), "recall left a crank link");
                h.succeed();
            }
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aLoneCrankTurnsWithoutPausesAndTwoCranksTakeTurns(GameTestHelper h) {
        // Two cranks on their own stone blocks, two apart, with the companion between them in clear view of both.
        var level = h.getLevel();
        var rig = Rig.build(h, false);
        level.setBlockAndUpdate(rig.saw, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(rig.saw.south(2), Blocks.STONE.defaultBlockState());
        var first = rig.crank;
        var second = rig.crank.south(2);
        level.setBlockAndUpdate(second, AllBlocks.HAND_CRANK.getDefaultState().setValue(BlockStateProperties.FACING, Direction.EAST));
        var golem = companion(h, rig.owner, rig.crank.south());
        golem.assign(new CompanionWork(CompanionWork.CRANK, level.dimension(), first));
        var cranks = new HandCrankBlockEntity[] {
            (HandCrankBlockEntity) level.getBlockEntity(first), (HandCrankBlockEntity) level.getBlockEntity(second)};
        // Clear each crank's use timer before a step, so a timer set again shows which crank that step turned.
        int[] turned = new int[2];
        int[] switches = {0};
        int[] last = {-1};
        Runnable step = () -> {
            for (var crank : cranks) crank.inUse = 0;
            golem.tickCount++;
            golem.workStep(level, rig.owner);
            int which = -1;
            for (int i = 0; i < 2; i++) if (cranks[i].inUse > 0) {
                h.assertTrue(which < 0, "one companion turned two cranks in the same tick");
                which = i;
                turned[i]++;
            }
            if (which >= 0 && last[0] >= 0 && which != last[0]) switches[0]++;
            if (which >= 0) last[0] = which;
        };
        for (int tick = 0; tick < 5; tick++) step.run();
        h.assertTrue(turned[0] > 0, "the companion did not start turning its only crank: " + golem.work().status);
        int before = turned[0];
        for (int tick = 0; tick < 200; tick++) step.run();
        h.assertTrue(turned[0] - before == 200 && turned[1] == 0,
            "a lone crank should turn every tick, but turned " + (turned[0] - before) + " of 200");

        golem.assign(new CompanionWork(CompanionWork.CRANK, level.dimension(), second));
        int[] split = {turned[0], turned[1]};
        for (int tick = 0; tick < 400; tick++) step.run();
        int firstTurns = turned[0] - split[0], secondTurns = turned[1] - split[1];
        h.assertTrue(firstTurns >= 100 && secondTurns >= 100 && switches[0] >= 3,
            "two linked cranks should take turns: first " + firstTurns + ", second " + secondTurns + ", switches " + switches[0]);
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void aRemovedCrankEndsTheJobAndValveHandlesAreNotWork(GameTestHelper h) {
        var rig = Rig.build(h, false);
        var level = h.getLevel();
        var golem = companion(h, rig.owner, rig.crank.south());
        golem.assign(new CompanionWork(CompanionWork.CRANK, level.dimension(), rig.crank));
        for (int tick = 0; tick < 5; tick++) { golem.tickCount++; golem.workStep(level, rig.owner); }
        h.assertTrue(golem.work() != null && golem.work().status == CompanionWork.Status.CRANKING, "the companion did not start cranking");
        level.removeBlock(rig.crank, false);
        for (int tick = 0; tick < 40 && !golem.links().isEmpty(); tick++) { golem.tickCount++; golem.workStep(level, rig.owner); }
        h.assertTrue(golem.links().isEmpty(), "a removed crank stayed on the companion's round");

        level.setBlockAndUpdate(rig.crank, AllBlocks.COPPER_VALVE_HANDLE.getDefaultState().setValue(BlockStateProperties.FACING, Direction.EAST));
        h.assertTrue(CompanionWork.site(level, rig.crank) == null, "a valve handle was accepted as crank work");
        rig.select(h, golem);
        rig.useHandle();
        h.assertTrue(golem.links().isEmpty() && CompanionWork.selected(rig.owner) == golem,
            "a valve handle took the crank assignment or dropped the selection");
        CompanionWork.cancelSelection(golem);
        h.succeed();
    }
}
