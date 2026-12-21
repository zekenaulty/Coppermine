package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Red alloy wire and electric lights. A lit light reaches far outside its test room, so these run in their own
 * batch and each test switches its light off or removes it before it ends.
 */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ElectricLightGameTests {
    @GameTest(template = "test_room", batch = "electric_lights", timeoutTicks = 120)
    public static void labeledPowerTrunkSwitchesOnlyTheMatchingLampTap(GameTestHelper h) {
        var at = new BlockPos(2, 1, 3);
        h.setBlock(at.east().below(), Blocks.STONE);
        h.setBlock(at.east(2).below(), Blocks.STONE);
        h.setBlock(at.west(), PowerContent.GLOWSTONE_GENERATORS.get(0).get());
        h.setBlock(at, SolarThermalContent.CONDUIT.get());
        h.setBlock(at.east(), LightingContent.WIRE.get());
        h.setBlock(at.east(2), LightingContent.SIMPLE_LAMP.get());
        var lamp = light(h, at.east(2));
        var trunk = (CopperlineConduitEntity) h.getBlockEntity(at);
        var tap = (RedAlloyWireEntity) h.getBlockEntity(at.east());
        trunk.setCover(DyeColor.YELLOW);
        tap.setCover(DyeColor.BLUE);
        var input = trunk.port(ConduitDomain.REDSTONE, Direction.NORTH);
        input.extract = true;
        input.extractChannel = DyeColor.RED.getId();
        var output = trunk.port(ConduitDomain.REDSTONE, Direction.EAST);
        output.insert = true;
        output.insertChannel = input.extractChannel;
        trunk.portsChanged();
        h.setBlock(at.north(), Blocks.REDSTONE_BLOCK);
        h.runAfterDelay(30, () -> {
            h.assertTrue(lamp.lit() && tap.signal == 0, "red control leaked onto the blue lighting circuit");
            tap.setCover(DyeColor.RED);
        });
        h.runAfterDelay(42, () -> {
            h.assertTrue(!lamp.lit() && lamp.glowCount() == 0 && tap.signal == 15, "red tap did not switch the lamp off");
            h.setBlock(at.north(), Blocks.AIR);
        });
        h.runAfterDelay(75, () -> {
            h.assertTrue(lamp.lit() && tap.signal == 0, "the lamp failed to relight after the signal cleared");
            h.destroyBlock(at.east(2));
            h.succeed();
        });
    }

    private static ElectricLightEntity light(GameTestHelper h, BlockPos local) {
        return (ElectricLightEntity) h.getBlockEntity(local);
    }

    @GameTest(template = "test_room", batch = "electric_lights", timeoutTicks = 200)
    public static void wireCarriesPowerToALampThatLightsItsWholeRadius(GameTestHelper h) {
        h.setBlock(new BlockPos(1, 1, 3), PowerContent.GLOWSTONE_GENERATORS.get(0).get());
        h.setBlock(new BlockPos(2, 1, 3), LightingContent.WIRE.get());
        h.setBlock(new BlockPos(3, 1, 3), LightingContent.WIRE.get());
        h.setBlock(new BlockPos(4, 1, 3), LightingContent.LAMP.get());
        var lamp = light(h, new BlockPos(4, 1, 3));
        var at = h.absolutePos(new BlockPos(4, 1, 3));
        int radius = ElectricLightBlock.Kind.LAMP.radius;
        h.succeedWhen(() -> {
            var wire = h.getBlockState(new BlockPos(2, 1, 3));
            var endWire = h.getBlockState(new BlockPos(3, 1, 3));
            h.assertTrue(wire.getValue(RedAlloyWireBlock.WEST) == RedAlloyWireBlock.WireLink.NODE
                    && wire.getValue(RedAlloyWireBlock.EAST) == RedAlloyWireBlock.WireLink.WIRE,
                "the wire did not show a node at the generator and a smooth link to the next wire");
            h.assertTrue(endWire.getValue(RedAlloyWireBlock.WEST) == RedAlloyWireBlock.WireLink.WIRE
                    && endWire.getValue(RedAlloyWireBlock.EAST) == RedAlloyWireBlock.WireLink.NODE,
                "the wire did not join smoothly from wire into a lamp terminal node");
            h.assertTrue(lamp.lit() && lamp.glowCount() > 0, "the lamp did not light up");
            for (long g : lamp.glows())
                h.assertTrue(BlockPos.of(g).distSqr(at) <= radius * radius, "a glow fell outside the radius at " + BlockPos.of(g));
            // Every open spot inside the radius above the room is lit well past mob-spawning darkness.
            var l = h.getLevel();
            int top = h.absolutePos(new BlockPos(0, 7, 0)).getY();
            for (var p : BlockPos.betweenClosed(at.offset(-radius, 0, -radius), at.offset(radius, radius, radius))) {
                if (p.getY() <= top || p.distSqr(at) > radius * radius) continue;
                var s = l.getBlockState(p);
                if (!s.isAir() && !s.is(LightingContent.GLOW.get())) continue;
                int light = l.getBrightness(LightLayer.BLOCK, p);
                h.assertTrue(light >= 8, "dark spot " + light + " at " + p.immutable());
            }
            var placed = new it.unimi.dsi.fastutil.longs.LongArrayList(lamp.glows());
            h.destroyBlock(new BlockPos(4, 1, 3));
            for (long g : placed)
                h.assertTrue(!l.getBlockState(BlockPos.of(g)).is(LightingContent.GLOW.get()), "removing the lamp left a glow at " + BlockPos.of(g));
        });
    }

    @GameTest(template = "test_room", batch = "electric_lights", timeoutTicks = 120)
    public static void redstoneSwitchesALampOffAndTakesItsGlowsAway(GameTestHelper h) {
        h.setBlock(new BlockPos(3, 1, 3), PowerContent.GLOWSTONE_GENERATORS.get(0).get());
        h.setBlock(new BlockPos(3, 2, 3), LightingContent.SIMPLE_LAMP.get());
        var lamp = light(h, new BlockPos(3, 2, 3));
        h.runAfterDelay(30, () -> {
            h.assertTrue(lamp.lit() && lamp.glowCount() > 0, "a lamp on a generator did not light");
            h.setBlock(new BlockPos(4, 2, 3), Blocks.REDSTONE_BLOCK);
        });
        h.runAfterDelay(40, () -> {
            h.assertTrue(!lamp.lit() && !h.getBlockState(new BlockPos(3, 2, 3)).getValue(ElectricLightBlock.LIT), "redstone did not switch the lamp off");
            h.assertTrue(lamp.glowCount() == 0, "a switched-off lamp kept " + lamp.glowCount() + " glows");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", batch = "electric_lights", timeoutTicks = 60)
    public static void anUnpoweredLightStaysDarkAndAStrayGlowClearsItself(GameTestHelper h) {
        h.setBlock(new BlockPos(3, 1, 3), LightingContent.LAMP.get());
        h.setBlock(new BlockPos(5, 3, 5), LightingContent.GLOW.get());
        var stray = h.absolutePos(new BlockPos(5, 3, 5));
        h.getLevel().getBlockState(stray).randomTick(h.getLevel(), stray, h.getLevel().getRandom());
        h.assertTrue(h.getLevel().getBlockState(stray).isAir(), "a glow with no light stayed");
        h.runAfterDelay(30, () -> {
            var lamp = light(h, new BlockPos(3, 1, 3));
            h.assertTrue(!lamp.lit() && lamp.glowCount() == 0, "an unpowered lamp lit up");
            h.succeed();
        });
    }
}
