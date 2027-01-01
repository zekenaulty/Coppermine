package dev.zythis.coppermine;

import static dev.zythis.coppermine.ConduitDomain.ITEM;
import static dev.zythis.coppermine.WorkshopRoutes.*;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Exercise the shared connection contract independently of any one tier's drawing. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorkshopConnectionGameTests {
    private static final class Line {
        final GameTestHelper h;
        final WorkshopLot lot;
        final BlockPos a, b;
        final BarrelBlockEntity stock, output;
        final CopperlineConduitEntity source, sink;
        final ConduitPort take = new ConduitPort(ITEM), send = new ConduitPort(ITEM);
        CompoundTag state = new CompoundTag();

        Line(GameTestHelper helper) {
            h = helper;
            var level = h.getLevel();
            lot = WorkshopLot.of(VillageBlueprint.PRESS_HOUSE, h.absolutePos(new BlockPos(10, 1, 8)), Direction.SOUTH);
            a = lot.local(1, 1, 2);
            b = a.south();
            level.setBlockAndUpdate(a.north(), Blocks.BARREL.defaultBlockState());
            level.setBlockAndUpdate(b.south(), Blocks.BARREL.defaultBlockState());
            stock = (BarrelBlockEntity) level.getBlockEntity(a.north());
            output = (BarrelBlockEntity) level.getBlockEntity(b.south());
            for (var pos : List.of(a, b)) level.setBlockAndUpdate(pos, SolarThermalContent.CONDUIT.get().defaultBlockState());
            source = (CopperlineConduitEntity) level.getBlockEntity(a);
            sink = (CopperlineConduitEntity) level.getBlockEntity(b);
            take.extract = send.insert = true;
            take.extractFilter.items[0] = send.insertFilter.items[0] = new ItemStack(Items.COPPER_INGOT);
            take.extractFilter.matchComponents = send.insertFilter.matchComponents = true;
        }

        WorkshopConnections read() {
            return new WorkshopConnections(h.getLevel(), lot, List.of(
                new Target("stock", a, "Copper", "Store", List.of(new Face(Direction.NORTH, take))),
                new Target("goods", b, "Store", "Barrel", List.of(new Face(Direction.SOUTH, send)))), Map.of(), state);
        }

        void write(int index, boolean stage) {
            var live = read();
            h.assertTrue(live.fault.isEmpty(), live.fault);
            live.write(live.nodes.get(index), null, stage, false, state);
        }
    }

    @GameTest(template = "works_lot", batch = "workshop_connections")
    public static void pinTheProfilesOwnConduitRecipe(GameTestHelper h) throws Exception {
        var level = h.getLevel();
        var ops = level.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
        for (var profile : IndustrialProfile.values()) {
            String name = profile == IndustrialProfile.NORMAL ? "/data/coppermine/recipe/copperline_conduit.json"
                : "/data/coppermine/industrial_profiles/" + profile.id() + "/coppermine/copperline_conduit.json";
            try (var stream = WorkshopConnectionGameTests.class.getResourceAsStream(name);
                 var reader = new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8)) {
                var recipe = (net.minecraft.world.item.crafting.ShapedRecipe) net.minecraft.world.item.crafting.Recipe.CODEC
                    .parse(ops, com.google.gson.JsonParser.parseReader(reader)).getOrThrow();
                var ghosts = WorkshopOrder.samples(level, recipe);
                h.assertTrue(ghosts.size() == 9 && recipe.matches(net.minecraft.world.item.crafting.CraftingInput.of(3, 3, ghosts), level),
                    profile.id() + " pattern does not match");
                var parts = PressOrderGuide.parts(ghosts);
                h.assertTrue(parts.size() == (profile == IndustrialProfile.EASY || profile == IndustrialProfile.NORMAL ? 5 : 7)
                    && parts.stream().allMatch(s -> s.getCount() == ghosts.stream()
                        .filter(g -> ItemStack.isSameItemSameComponents(s, g)).count())
                    && ghosts.stream().allMatch(g -> g.isEmpty() || g.getCount() == 1),
                    profile.id() + " grouped bill changed quantities or pattern");
                h.assertTrue(ghosts.stream().filter(s -> s.is(com.simibubi.create.AllItems.COPPER_SHEET.get())).count()
                    == (profile == IndustrialProfile.NORMAL ? 4 : 2), profile.id() + " sheet bill");
            }
        }
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "workshop_connections")
    public static void incompletePasteHoldsStockAndDetectsEdits(GameTestHelper h) {
        var line = new Line(h);
        line.stock.setItem(0, new ItemStack(Items.COPPER_INGOT, 2));
        line.write(0, true);
        line.state = line.state.copy();
        h.startSequence().thenExecuteAfter(25, () -> {
            var first = line.read();
            h.assertTrue(first.nodes.getFirst().ready() && !first.configured()
                && line.stock.countItem(Items.COPPER_INGOT) == 2 && line.output.isEmpty(), "partial route");
            var port = line.source.port(ITEM, Direction.NORTH);
            h.assertFalse(port.extract, "unfinished source active");
            port.priority++;
            h.assertFalse(line.read().nodes.getFirst().ready(), "changed settings counted as staged");
            line.write(1, false);
            line.write(0, false);
            h.assertTrue(line.read().configured(), "intact line refused");
        }).thenWaitUntil(() -> h.assertTrue(line.output.countItem(Items.COPPER_INGOT) == 2
            && line.stock.isEmpty(), "copper did not arrive")).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_connections")
    public static void rejectBypassAndWrongInventory(GameTestHelper h) {
        var line = new Line(h);
        line.write(0, false);
        line.write(1, false);
        var neighbor = line.b.east();
        h.getLevel().setBlockAndUpdate(neighbor, Blocks.BARREL.defaultBlockState());
        var side = line.sink.port(ITEM, Direction.EAST);
        side.insert = true;
        line.sink.portsChanged();
        h.assertFalse(line.read().configured(), "competing receiver accepted");
        side.insertChannel = 2;
        line.sink.portsChanged();
        h.assertTrue(line.read().configured(), "unrelated receiver blocked");
        h.getLevel().setBlockAndUpdate(line.b.south(), Blocks.STONE.defaultBlockState());
        h.assertTrue(line.read().nodes.getLast().missing(), "token connection accepted");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "workshop_connections")
    public static void preserveRatesAndOtherArmsButCheckExactStock(GameTestHelper h) {
        var line = new Line(h);
        line.write(0, false);
        line.write(1, false);
        var port = line.source.port(ITEM, Direction.NORTH);
        var other = line.source.port(ITEM, Direction.UP);
        other.priority = 14;
        port.speed = 2;
        h.assertTrue(line.read().configured(), "alternative rate rejected");
        port.extractFilter.limit = true;
        h.assertFalse(line.read().configured(), "reserve ignored");
        line.write(0, false);
        h.assertTrue(other.priority == 14 && line.read().configured(), "unrelated face changed");
        port.extractFilter.items[0] = new ItemStack(Items.IRON_INGOT);
        h.assertFalse(line.read().configured(), "wrong product accepted");

        var mix = line.take.extractFilter;
        mix.items[1] = new ItemStack(Items.STONE);
        mix.limit = true;
        line.take.precision(new ConduitPrecision(ConduitPrecision.Mode.RECIPE_RATIO, 1, 0, true, false,
            List.of(2, 1, 1, 1, 1, 1, 1, 1, 1)));
        var live = line.read();
        var job = new Job("test", "paired stock", live.nodes.stream().map(WorkshopConnections.Node::target).toList(), List.of());
        line.stock.setItem(0, new ItemStack(Items.COPPER_INGOT, 3));
        line.stock.setItem(1, new ItemStack(Items.STONE));
        h.assertFalse(live.shortage(job).isEmpty(), "used the reserved stone");
        line.stock.setItem(1, new ItemStack(Items.STONE, 2));
        h.assertTrue(live.shortage(job).isEmpty() && line.stock.countItem(Items.STONE) == 2, "stock check spent a charge");
        h.succeed();
    }
}
