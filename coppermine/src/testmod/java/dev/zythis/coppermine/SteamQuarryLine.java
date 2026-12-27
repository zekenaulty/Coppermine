package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

/** #681. Four integrated roll pairs share one Z axle. At 256 RPM each consumes 4,096 SU. */
final class SteamQuarryLine {
    private static final int SPAN = 14;
    private enum Link { SHAFT, REMOTE, LOCAL, MILL }

    private final ServerLevel level;
    private final BlockPos source;
    private final Link link;
    private final RollCrusherEntity[] rolls = new RollCrusherEntity[4];
    private final CompoundTag[] held = new CompoundTag[4];

    static SteamQuarryLine driven(ServerLevel level, BlockPos source, boolean remote) {
        return new SteamQuarryLine(level, source, remote ? Link.REMOTE : Link.SHAFT);
    }

    static SteamQuarryLine local(ServerLevel level, BlockPos source) {
        return new SteamQuarryLine(level, source, Link.LOCAL);
    }

    static SteamQuarryLine sealed(ServerLevel level, BlockPos source) {
        return new SteamQuarryLine(level, source, Link.MILL);
    }

    private SteamQuarryLine(ServerLevel level, BlockPos source, Link link) {
        this.level = level;
        this.source = source.immutable();
        this.link = link;
        int offset = 0;
        if (link == Link.MILL) {
            level.setBlockAndUpdate(source, WaterMillContent.INDUSTRIAL_COMPACT.get().defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.Z));
        } else {
            if (link == Link.SHAFT) {
                for (int i = 1; i <= SPAN; i++) shaft(i);
                offset = SPAN;
            } else if (link == Link.REMOTE) {
                level.setBlockAndUpdate(source.south(), SolarThermalContent.COG.get().defaultBlockState()
                        .setValue(RemoteCogBlock.FACING, Direction.SOUTH));
                level.setBlockAndUpdate(source.south(SPAN), SolarThermalContent.DRIVE.get().defaultBlockState()
                        .setValue(RemoteCogBlock.FACING, Direction.SOUTH));
                pair(true);
                offset = SPAN;
            }
            level.setBlockAndUpdate(source.south(++offset), CompoundGearboxContent.TIERS.get(1).get().defaultBlockState()
                    .setValue(CompoundGearboxBlock.FACING, Direction.SOUTH));
        }
        var housing = RefinerContent.ROLL_CRUSHER.get().defaultBlockState()
                .setValue(RollCrusherBlock.INTEGRATED, true).setValue(RollCrusherBlock.FACING, Direction.EAST);
        for (int i = 0; i < rolls.length; i++) {
            var pos = source.south(offset + 1 + i);
            level.setBlockAndUpdate(pos, housing);
            rolls[i] = (RollCrusherEntity) level.getBlockEntity(pos);
        }
    }

    private void shaft(int distance) {
        level.setBlockAndUpdate(source.south(distance), AllBlocks.SHAFT.getDefaultState()
                .setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
    }

    private void pair(boolean connected) {
        RemotePair.connect(level, level.getBlockEntity(source.south()), level.getBlockEntity(source.south(SPAN)), connected);
    }

    void interrupt() {
        if (link == Link.REMOTE) pair(false);
        else if (link == Link.SHAFT) level.removeBlock(source.south(SPAN / 2), false);
        else throw new IllegalStateException("No distant connection to cut");
    }

    void restore() {
        if (link == Link.REMOTE) pair(true);
        else if (link == Link.SHAFT) shaft(SPAN / 2);
        else throw new IllegalStateException("No distant connection to restore");
    }

    void verifyRunning(GameTestHelper h) {
        var motor = (KineticBlockEntity) level.getBlockEntity(source);
        h.assertTrue(motor != null && motor.hasNetwork() && Math.abs(motor.getSpeed()) == (link == Link.MILL ? 256 : 64),
                link + " drive not up to speed");
        var network = motor.getOrCreateNetwork();
        h.assertTrue(network.sources.size() == 1 && network.sources.containsKey(motor)
                && network.getActualCapacityOf(motor) == 16_384 && network.calculateCapacity() == 16_384
                && network.calculateStress() == 16_384, link + " expected one fully loaded 16,384 SU source");
        for (var roll : rolls)
            h.assertTrue(roll.drive().equals("inward") && motor.network.equals(roll.network)
                    && Math.abs(roll.getSpeed()) == 256 && network.members.containsKey(roll)
                    && network.getActualStressOf(roll) == 4_096,
                    link + " wrong speed, network or impact at " + roll.getBlockPos() + " " + roll.readout().getString());
    }

    void verifyStopped(GameTestHelper h) {
        for (var roll : rolls)
            h.assertTrue(roll.getSpeed() == 0 && !roll.isOverStressed(), link + " expected loss of drive at " + roll.getBlockPos());
    }

    private IItemHandler port(RollCrusherEntity roll, Direction side) {
        return level.getCapability(Capabilities.ItemHandler.BLOCK, roll.getBlockPos(), side);
    }

    private CompoundTag stock(RollCrusherEntity roll) {
        return roll.saveWithoutMetadata(level.registryAccess()).getCompound("RollStock");
    }

    void load(GameTestHelper h) {
        verifyRunning(h);
        for (var roll : rolls)
            h.assertTrue(port(roll, Direction.UP).insertItem(0, new ItemStack(Items.COBBLED_DEEPSLATE, 64), false).isEmpty(),
                    link + " feed refused at " + roll.getBlockPos());
    }

    private boolean rolled() {
        for (var roll : rolls) if (!stock(roll).getBoolean("Rolled")) return false;
        return true;
    }

    // Each independent order rolls chance products. Compare it only to its own committed inventory.
    void snapshot(GameTestHelper h) {
        h.assertTrue(rolled() && held[0] == null, link + " expected one snapshot before release");
        for (int i = 0; i < rolls.length; i++) held[i] = stock(rolls[i]);
        verifyHeld(h);
    }

    void verifyHeld(GameTestHelper h) {
        for (int i = 0; i < rolls.length; i++) {
            var roll = rolls[i];
            var saved = stock(roll);
            h.assertTrue(saved.equals(held[i]) && saved.getBoolean("Rolled") && saved.contains("Products")
                    && port(roll, Direction.DOWN).extractItem(0, 64, true).isEmpty()
                    && port(roll, Direction.DOWN).extractItem(0, 64, false).isEmpty(),
                    link + " rolled stock changed or escaped at " + roll.getBlockPos());
        }
    }

    void verifyDelivered(GameTestHelper h) {
        for (int i = 0; i < rolls.length; i++) {
            var roll = rolls[i];
            var saved = stock(roll);
            h.assertTrue(held[i] != null, link + " missing pre-release snapshot");
            var expected = held[i].getList("Products", Tag.TAG_COMPOUND);
            h.assertTrue(!saved.getBoolean("Rolled") && !expected.isEmpty() && expected.equals(saved.get("Products")),
                    link + " missing or rerolled lot at " + roll.getBlockPos());
            var out = port(roll, Direction.DOWN);
            int gravel = 0, grit = 0, meal = 0;
            for (var tag : expected) {
                var stack = ItemStack.parseOptional(level.registryAccess(), (CompoundTag) tag);
                var taken = out.extractItem(0, 64, false);
                h.assertTrue(!taken.isEmpty() && ItemStack.matches(stack, taken), link + " wrong delivery " + taken);
                if (taken.is(Items.GRAVEL)) gravel += taken.getCount();
                else if (taken.is(Items.BONE_MEAL)) meal += taken.getCount();
                else if (BuiltInRegistries.ITEM.getKey(taken.getItem()).equals(Copperline.id("redstone_grit"))) grit += taken.getCount();
                else h.fail(link + " unexpected quarry product " + taken);
            }
            h.assertTrue(gravel == 64 && grit >= 64 && grit <= 128 && meal <= 64,
                    link + " wrong gravel, grit or meal count at " + roll.getBlockPos());
        }
        verifyEmpty(h);
    }

    void verifyEmpty(GameTestHelper h) {
        for (var roll : rolls)
            h.assertTrue(stock(roll).isEmpty() && port(roll, Direction.DOWN).extractItem(0, 64, false).isEmpty(),
                    link + " repeated or unfinished lot at " + roll.getBlockPos());
    }
}
