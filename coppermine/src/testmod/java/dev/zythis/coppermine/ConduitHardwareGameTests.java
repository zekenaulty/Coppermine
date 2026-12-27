package dev.zythis.coppermine;

import com.simibubi.create.api.contraption.BlockMovementChecks;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ConduitDomain.*;
import static dev.zythis.coppermine.ConduitHardware.Key;
import static net.minecraft.core.Direction.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConduitHardwareGameTests {
    private static final String BATCH = "conduit_hardware";

    @GameTest(template = "test_room", batch = BATCH)
    public static void bareConduitMovementControls(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 3, 3));
        for (var block : new Block[] {
                Blocks.STONE, SolarThermalContent.CONDUIT.get(), SolarThermalContent.REMOTE.get()}) {
            level.setBlockAndUpdate(pos, block.defaultBlockState());
            var state = level.getBlockState(pos);
            boolean create = BlockMovementChecks.isMovementAllowed(state, level, pos);
            boolean piston = PistonBaseBlock.isPushable(state, level, pos, Direction.EAST, true, Direction.EAST);
            h.assertTrue(create == !state.is(SolarThermalContent.CONDUIT.get()), "Create movement for " + block);
            h.assertTrue(piston == state.is(Blocks.STONE), "vanilla pushability for " + block);
        }
        h.succeed();
    }

    private static final Key WEST_ITEM = new Key(WEST, ITEM, 3);
    private static final Key WEST_FLUID = new Key(WEST, FLUID, 3);
    private static final Key EAST_POWER = new Key(EAST, ENERGY, -1);

    private static CopperlineConduitEntity node(GameTestHelper h, int x) {
        var pos = h.absolutePos(new BlockPos(x, 3, 3));
        h.getLevel().setBlockAndUpdate(pos, SolarThermalContent.CONDUIT.get().defaultBlockState());
        return (CopperlineConduitEntity) h.getLevel().getBlockEntity(pos);
    }

    private static ServerPlayer viewer(GameTestHelper h, BlockPos pos) {
        var actor = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "Installer"));
        actor.setPos(pos.getX() + .5, pos.getY(), pos.getZ() + 1.5);
        return actor;
    }

    private static int loose(GameTestHelper h, BlockPos pos) {
        int paid = 0;
        for (var entity : h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1))) {
            var stack = entity.getItem();
            if (!stack.is(WaterMillContent.gearStage())) continue;
            h.assertTrue(stack.getCount() <= stack.getMaxStackSize()
                    && ItemStack.isSameItemSameComponents(stack, ConduitHardware.stage()), "wrong refund");
            paid += stack.getCount();
        }
        return paid;
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void dormantHardwareSurvivesSaveAndTurnsWithItsOwnArm(GameTestHelper h) {
        var node = node(h, 3);
        var regs = h.getLevel().registryAccess();
        var original = ConduitHardware.EMPTY.with(WEST_ITEM, 4).with(WEST_FLUID, 1).with(EAST_POWER, 3);
        node.hardwareChanged(original);
        var saved = node.saveWithFullMetadata(regs);
        var copy = new CopperlineConduitEntity(node.getBlockPos(), node.getBlockState());
        copy.loadWithComponents(saved, regs);
        h.assertTrue(original.installed().equals(copy.hardware().installed()), "missing dormant hardware");
        copy.loadWithComponents(ConduitTurnProcessor.turn(saved, Mirror.NONE, Rotation.CLOCKWISE_90), regs);
        var turned = copy.hardware();
        h.assertTrue(turned.installed().size() == 3 && turned.count(new Key(NORTH, ITEM, 3)) == 4
                && turned.count(new Key(NORTH, FLUID, 3)) == 1 && turned.count(new Key(SOUTH, ENERGY, -1)) == 3,
                "turn remapped color, lost a transport or cloned a payment");
        copy.loadWithComponents(new CompoundTag(), regs);
        h.assertTrue(copy.hardware() == ConduitHardware.EMPTY, "legacy load retained stale hardware");
        var safe = new CompoundTag();
        node.writeSafe(safe, regs);
        h.assertTrue(ConduitHardware.read(safe) == ConduitHardware.EMPTY, "schematic would copy paid parts");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void copiedRoutesCarryNoPaymentAndNeverEraseOne(GameTestHelper h) {
        var source = node(h, 3);
        var target = node(h, 5);
        var regs = h.getLevel().registryAccess();
        source.hardwareChanged(ConduitHardware.EMPTY.with(WEST_ITEM, 4));
        target.hardwareChanged(ConduitHardware.EMPTY.with(WEST_FLUID, 2));
        var port = source.port(ITEM, WEST);
        port.extract = true;
        port.extractChannel = 3;
        source.portsChanged();
        var clip = ConduitClipboard.copy(source, ConduitClipboard.Scope.CONDUIT, WEST, ITEM, regs);
        ConduitClipboard.paste(target, clip, WEST, d -> true, regs, true);
        h.assertTrue(target.port(ITEM, WEST).extract && target.port(ITEM, WEST).extractChannel == 3, "paste failed");
        h.assertTrue(source.hardware().count(WEST_ITEM) == 4 && target.hardware().count(WEST_ITEM) == 0
                && target.hardware().count(WEST_FLUID) == 2, "clipboard transferred ownership");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void previewAndPickLeaveAllStagesForActualReplacement(GameTestHelper h) {
        var node = node(h, 3);
        var level = h.getLevel();
        var pos = node.getBlockPos();
        var hardware = ConduitHardware.EMPTY.with(EAST_POWER, 1);
        for (int color = 0; color < 16; color++) hardware = hardware.with(new Key(WEST, ITEM, color), 4);
        node.hardwareChanged(hardware);
        node.setSideClosed(WEST, true);
        var state = node.getBlockState();
        h.assertTrue(!BlockMovementChecks.isMovementAllowed(state, level, pos), "movable with hardware");
        var picked = state.getCloneItemStack(new BlockHitResult(pos.getCenter(), WEST, pos, false),
                level, pos, viewer(h, pos));
        h.assertTrue(ItemStack.matches(picked, new ItemStack(state.getBlock())), "picked a paid copy");
        for (int i = 0; i < 2; i++)
            h.assertTrue(Block.getDrops(state, level, pos, node).stream().noneMatch(s -> s.is(WaterMillContent.gearStage())),
                    "loot also returned stages");
        level.setBlockAndUpdate(pos, state.cycle(CopperlineConduitBlock.TRANSPARENT));
        h.assertTrue(node.hardware() == hardware && loose(h, pos) == 0, "redraw or preview charged a refund");
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        h.assertTrue(node.hardware() == ConduitHardware.EMPTY && loose(h, pos) == 65, "replacement lost stages");
        node.releaseHardware(level);
        h.assertTrue(loose(h, pos) == 65, "repeated teardown doubled refund");
        h.succeed();
    }

    private static void mine(GameTestHelper h, GameType mode) {
        var node = node(h, 3);
        var pos = node.getBlockPos();
        var actor = viewer(h, pos);
        actor.setGameMode(mode);
        node.hardwareChanged(ConduitHardware.EMPTY.with(WEST_ITEM, 2).with(EAST_POWER, 3));
        h.assertTrue(actor.gameMode.destroyBlock(pos) && h.getLevel().getBlockState(pos).isAir(), "break denied");
        h.assertTrue(loose(h, pos) == 5 && node.hardware() == ConduitHardware.EMPTY, "wrong refund in " + mode);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void survivalMiningReturnsStagesOnce(GameTestHelper h) { mine(h, GameType.SURVIVAL); }

    @GameTest(template = "test_room", batch = BATCH)
    public static void creativeMiningReturnsStagesOnce(GameTestHelper h) { mine(h, GameType.CREATIVE); }
}
