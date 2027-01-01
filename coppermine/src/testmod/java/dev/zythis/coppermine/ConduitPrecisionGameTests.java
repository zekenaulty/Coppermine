package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ConduitDomain.ITEM;
import static dev.zythis.coppermine.ConduitPrecision.Mode;
import static net.minecraft.core.Direction.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConduitPrecisionGameTests {
    private static final String BATCH = "conduit_precision";

    static void reload(ServerLevel level, BlockPos pos) {
        var tag = level.getBlockEntity(pos).saveWithFullMetadata(level.registryAccess());
        level.removeBlockEntity(pos);
        level.setBlockEntity(BlockEntity.loadStatic(pos, level.getBlockState(pos), tag, level.registryAccess()));
    }

    private static final class Line {
        final GameTestHelper h;
        final ServerLevel level;
        final BlockPos pipe, source, first, other;
        final Direction inlet, outlet;
        final Item dust = OreAssayMachineGameTests.id("coppermine:coal_dust");

        Line(GameTestHelper h, Direction inlet) {
            this.h = h;
            level = h.getLevel();
            pipe = h.absolutePos(new BlockPos(3, 3, 3));
            this.inlet = inlet;
            outlet = inlet.getOpposite();
            source = pipe.relative(inlet);
            first = pipe.relative(outlet);
            other = pipe.south();
            for (var pos : List.of(source, first, other)) level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
            level.setBlockAndUpdate(pipe, SolarThermalContent.CONDUIT.get().defaultBlockState());
            input().extract = true;
            node().port(ITEM, outlet).insert = true;
            node().portsChanged();
        }

        CopperlineConduitEntity node() { return (CopperlineConduitEntity) level.getBlockEntity(pipe); }
        Container bin(BlockPos pos) { return (Container) level.getBlockEntity(pos); }
        ConduitPort input() { return node().port(ITEM, inlet); }

        void stock(int coal, int flint) {
            bin(source).setItem(0, new ItemStack(dust, coal));
            bin(source).setItem(1, new ItemStack(Items.FLINT, flint));
        }

        void expect(BlockPos at, int coal, int flint) {
            var b = bin(at);
            h.assertTrue(b.countItem(dust) == coal && b.countItem(Items.FLINT) == flint,
                    "Expected " + coal + "/" + flint + " at " + at + ", saw " + b.countItem(dust) + "/" + b.countItem(Items.FLINT));
        }

        void recipe(boolean full, boolean pulse) {
            var p = input();
            p.extractFilter.items[0] = new ItemStack(dust);
            p.extractFilter.items[1] = new ItemStack(Items.FLINT);
            h.assertTrue(p.precision(new ConduitPrecision(Mode.RECIPE_RATIO, 1, 0, full, pulse,
                    List.of(8,1,1,1,1,1,1,1,1))), "configure");
            node().portsChanged();
        }

        void turn() { input().schedule.pull(level, node(), inlet, 0); }

        void clean() {
            h.assertTrue(!node().hasPrecisionWork() && level.getEntitiesOfClass(ItemEntity.class,
                    new AABB(pipe).inflate(3)).isEmpty(), "unexpected cargo");
        }
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 320)
    public static void oneShortOrderThenOnePerPulseWithTwoReceivers(GameTestHelper h) {
        var l = new Line(h, WEST);
        l.node().port(ITEM, SOUTH).insert = true;
        l.node().port(ITEM, l.outlet).priority = 1;
        l.recipe(true, true);
        l.stock(7, 1);
        h.startSequence().thenIdle(12).thenExecute(() ->
                l.level.setBlockAndUpdate(l.pipe.north(), Blocks.REDSTONE_BLOCK.defaultBlockState()))
            .thenIdle(31).thenExecute(() -> {
                l.expect(l.source, 7, 1);
                l.expect(l.first, 0, 0);
                l.clean();
                l.stock(8, 1);
            }).thenIdle(32).thenExecute(() -> {
                l.expect(l.first, 8, 1);
                l.expect(l.other, 0, 0);
                l.expect(l.source, 0, 0);
                l.clean();
                l.node().port(ITEM, l.outlet).priority = 0;
                l.node().portsChanged();
                l.stock(16, 2);
                reload(l.level, l.pipe);
            }).thenIdle(44).thenExecute(() -> {
                l.expect(l.source, 16, 2);
                l.level.setBlockAndUpdate(l.pipe.north(), Blocks.AIR.defaultBlockState());
            }).thenIdle(3).thenExecute(() -> l.level.setBlockAndUpdate(l.pipe.north(), Blocks.REDSTONE_BLOCK.defaultBlockState()))
            .thenIdle(3).thenExecute(() -> l.level.setBlockAndUpdate(l.pipe.north(), Blocks.AIR.defaultBlockState()))
            .thenIdle(55).thenExecute(() -> {
                l.expect(l.source, 8, 1);
                h.assertTrue(l.bin(l.first).countItem(l.dust) + l.bin(l.other).countItem(l.dust) == 16, "lost short edge");
                l.clean();
            }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 260)
    public static void paidTailWaitsThroughPauseAndReloadForSameReceiver(GameTestHelper h) {
        var l = new Line(h, UP);
        l.recipe(true, false);
        l.node().port(ITEM, SOUTH).insert = true;
        l.node().port(ITEM, DOWN).priority = 1;
        l.node().portsChanged();
        for (int i = 1; i < 27; i++) l.bin(l.first).setItem(i, new ItemStack(Items.STONE, 64));
        l.stock(8, 1);
        h.startSequence().thenIdle(32).thenExecute(() -> {
            l.expect(l.first, 8, 0);
            l.expect(l.source, 0, 0);
            l.expect(l.other, 0, 0);
            h.assertTrue(l.input().order.remaining() == 1 && l.input().order.parts.getFirst().paid == 1, "lost remainder");
            var reg = l.level.registryAccess();
            var clip = ConduitClipboard.copy(l.node(), ConduitClipboard.Scope.FACE_DOMAIN, UP, ITEM, reg);
            h.assertFalse(clip.ports().toString().contains(ConduitOrder.KEY), "clipboard copied custody");
            h.assertFalse(l.node().getUpdateTag(reg).toString().contains(ConduitOrder.KEY), "sent private order");
            var empty = ConduitClipboard.copy(l.node(), ConduitClipboard.Scope.FACE_DOMAIN, EAST, ITEM, reg);
            h.assertTrue(ConduitClipboard.paste(l.node(), empty, UP, d -> true, reg, true).skippedRules() == 1, "paste replaced order");
            l.node().setSideClosed(DOWN, true);
            l.bin(l.first).removeItem(1, 64);
            for (var b : List.of(l.source, l.pipe, l.first, l.other)) reload(l.level, b);
        }).thenIdle(50).thenExecute(() -> {
            l.expect(l.other, 0, 0);
            l.expect(l.first, 8, 0);
            h.assertTrue(l.input().precisionBusy(), "lock disappeared");
            l.level.setBlockAndUpdate(l.pipe.north(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            l.node().setSideClosed(DOWN, false);
        }).thenIdle(36).thenExecute(() -> {
            l.expect(l.first, 8, 0);
            l.level.setBlockAndUpdate(l.pipe.north(), Blocks.AIR.defaultBlockState());
        }).thenIdle(36).thenExecute(() -> {
            l.expect(l.first, 8, 1);
            l.expect(l.other, 0, 0);
            l.clean();
        }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void streamWaitsAtMissingIngredientEvenIfAnotherReceiverOpens(GameTestHelper h) {
        var l = new Line(h, WEST);
        l.recipe(false, false);
        l.stock(16, 0);
        l.turn();
        l.expect(l.first, 8, 0);
        l.expect(l.source, 8, 0);
        l.node().port(ITEM, SOUTH).insert = true;
        l.node().port(ITEM, SOUTH).priority = 10;
        l.node().portsChanged();
        reload(l.level, l.pipe);
        l.turn();
        l.expect(l.source, 8, 0);
        l.bin(l.source).setItem(1, new ItemStack(Items.FLINT, 2));
        l.turn();
        l.expect(l.first, 8, 1);
        l.expect(l.other, 0, 0);
        l.turn();
        l.turn();
        l.expect(l.other, 8, 1);
        l.clean();
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void menuBindsSampleAndCountsToRuleAndDirection(GameTestHelper h) {
        var l = new Line(h, WEST);
        var actor = ConduitWorldGameTests.actor(h, l.pipe.north(2));
        ConduitMenu.open(actor, l.node(), WEST);
        var m = (ConduitMenu) actor.containerMenu;
        var stale = ConduitGhostPayload.forMenu(m, 0, new ItemStack(Items.STICK), FluidStack.EMPTY);
        h.assertTrue(m.clickMenuButton(actor, ConduitMenu.EDIT_EXTRACT) && !stale.apply(actor), "cross-filter sample");
        h.assertTrue(m.filterSide == 1 && m.port().extract && !m.port().insert && m.port().insertFilter.emptyItems(), "flow changed");
        h.assertTrue(ConduitGhostPayload.forMenu(m, 0, new ItemStack(l.dust), FluidStack.EMPTY).apply(actor)
                && ConduitGhostPayload.forMenu(m, 1, new ItemStack(Items.FLINT), FluidStack.EMPTY).apply(actor), "sample");
        for (int i = 0; i < 4; i++) h.assertTrue(m.clickMenuButton(actor, ConduitMenu.PRECISION_MODE), "mode cycle");
        m.clickMenuButton(actor, 100);
        for (int i = 1; i < 8; i++) m.clickMenuButton(actor, ConduitMenu.RATIO_UP);
        m.clickMenuButton(actor, ConduitMenu.LIMIT);
        m.clickMenuButton(actor, ConduitMenu.MORE);
        h.assertTrue(m.port().precision().count(0) == 8 && m.port().extractFilter.level(new ItemStack(l.dust)) == 2, "reserve vs order");
        l.stock(9, 2);
        l.turn();
        l.expect(l.source, 9, 2);
        l.stock(10, 2);
        l.turn();
        l.expect(l.source, 2, 1);
        l.expect(l.first, 8, 1);
        l.clean();
        actor.closeContainer();
        h.succeed();
    }
}
