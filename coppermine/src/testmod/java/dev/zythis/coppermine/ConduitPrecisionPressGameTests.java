package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ConduitDomain.ITEM;
import static net.minecraft.core.Direction.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConduitPrecisionPressGameTests {
    @GameTest(template = "works_lot", batch = "conduit_precision_press", timeoutTicks = 2800)
    public static void mixedBarrelWaitsForSheetsThenFeedsAnOutsideBranch(GameTestHelper h) {
        new Press(h);
    }

    private static final class Press {
        final GameTestHelper h;
        final ServerLevel level;
        final BlockPos depot, barrel, sink;
        final Item[] raw = {Items.IRON_INGOT, Items.COPPER_INGOT, Items.GOLD_INGOT};
        final Item[] sheet = {AllItems.IRON_SHEET.get(), AllItems.COPPER_SHEET.get(), AllItems.GOLDEN_SHEET.get()};

        Press(GameTestHelper h) {
            this.h = h;
            level = h.getLevel();
            depot = h.absolutePos(new BlockPos(8, 2, 7));
            barrel = depot.east();
            sink = barrel.east(2);
            var wheel = depot.above(2).west(3);
            HydraulicRigGameTests.flume(level, wheel.below().north(3), SOUTH, 1, 7);
            HydraulicRigGameTests.putWheel(level, wheel, false, false);
            for (int i = 1; i < 3; i++) level.setBlockAndUpdate(wheel.east(i),
                    AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Axis.X));
            level.setBlockAndUpdate(depot.above(2), AllBlocks.MECHANICAL_PRESS.getDefaultState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, EAST));
            var press = (MechanicalPressBlockEntity) level.getBlockEntity(depot.above(2));
            level.setBlockAndUpdate(depot, AllBlocks.DEPOT.getDefaultState());
            level.setBlockAndUpdate(barrel, Blocks.BARREL.defaultBlockState());
            var player = ConduitWorldGameTests.actor(h, depot.north(2));
            for (var station : new BlockPos[]{depot, barrel}) {
                level.setBlockAndUpdate(station.north(), SolarThermalContent.CONDUIT.get().defaultBlockState());
                ConduitMenu.open(player, pipe(station), SOUTH);
                var m = (ConduitMenu) player.containerMenu;
                for (int id : new int[]{ConduitMenu.INSERT, ConduitMenu.EXTRACT, ConduitMenu.EDIT_EXTRACT,
                        ConduitMenu.PRECISION_MODE})
                    h.assertTrue(m.clickMenuButton(player, id), "press setup " + id);
                for (int i = 0; i < 3; i++) {
                    var sample = new ItemStack((station.equals(depot) ? sheet : raw)[i]);
                    h.assertTrue(ConduitGhostPayload.forMenu(m, i, sample, FluidStack.EMPTY).apply(player), "filter");
                }
                player.closeContainer();
            }
            h.startSequence().thenWaitUntil(() -> h.assertTrue(press.getSpeed() != 0, "wheel"))
                .thenExecute(() -> {
                    for (int i = 1; i < 27; i++) bin(barrel).setItem(i, new ItemStack(Items.STONE, 64));
                    bin(barrel).setItem(0, new ItemStack(raw[0], 2));
                }).thenWaitUntil(this::held).thenIdle(60).thenExecute(() -> {
                    held();
                    for (var at : new BlockPos[]{depot, barrel, depot.north(), barrel.north()})
                        ConduitPrecisionGameTests.reload(level, at);
                }).thenIdle(60).thenExecute(() -> {
                    held();
                    for (int i = 1; i < 27; i++) bin(barrel).removeItem(i, 64);
                }).thenWaitUntil(() -> h.assertTrue(bin(barrel).countItem(sheet[0]) == 2, "recovery"))
                .thenExecute(this::load).thenWaitUntil(() -> check(1))
                .thenExecute(this::load).thenWaitUntil(() -> check(2))
                .thenExecute(() -> {
                    // Extend the network on orange. Only finished gold can leave the shared store.
                    level.setBlockAndUpdate(sink, Blocks.BARREL.defaultBlockState());
                    for (int i = 1; i <= 2; i++) level.setBlockAndUpdate(barrel.east(i).north(),
                            SolarThermalContent.CONDUIT.get().defaultBlockState());
                    var out = pipe(sink).port(ITEM, SOUTH);
                    out.insert = true;
                    out.insertChannel = 1;
                    pipe(sink).portsChanged();
                    var export = pipe(barrel).rule(ITEM, SOUTH, NORTH, 1);
                    export.extract = true;
                    export.extractFilter.items[0] = new ItemStack(sheet[2]);
                    pipe(barrel).portsChanged();
                }).thenIdle(90).thenExecute(() -> {
                    h.assertTrue(bin(sink).countItem(sheet[2]) == 2 && bin(barrel).countItem(sheet[2]) == 0
                            && bin(barrel).countItem(sheet[0]) == 4 && bin(barrel).countItem(sheet[1]) == 2,
                            "outside branch took the wrong goods");
                    h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(depot).inflate(5)).isEmpty(), "loose output");
                }).thenSucceed();
        }

        CopperlineConduitEntity pipe(BlockPos at) { return (CopperlineConduitEntity) level.getBlockEntity(at.north()); }
        Container bin(BlockPos at) { return (Container) level.getBlockEntity(at); }
        ItemStack plate() { return ((DepotBlockEntity) level.getBlockEntity(depot)).getHeldItem(); }

        void held() {
            h.assertTrue(plate().is(sheet[0]) && plate().getCount() == 1 && bin(barrel).countItem(raw[0]) == 1
                    && bin(barrel).countItem(sheet[0]) == 0 && bin(barrel).countItem(Items.STONE) == 1664, "full barrel");
        }

        void load() {
            for (int i = 0; i < 3; i++) bin(barrel).setItem(10 + i, new ItemStack(raw[i]));
        }

        void check(int rounds) {
            for (int i = 0; i < 3; i++) h.assertTrue(bin(barrel).countItem(raw[i]) == 0
                    && bin(barrel).countItem(sheet[i]) == rounds + (i == 0 ? 2 : 0), "metal " + i);
            h.assertTrue(plate().isEmpty(), "work left on Depot");
        }
    }
}
