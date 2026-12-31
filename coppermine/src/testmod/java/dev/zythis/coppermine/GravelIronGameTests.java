package dev.zythis.coppermine;

import static dev.zythis.coppermine.CrushingWashGameTests.Line.contents;

import com.mojang.logging.LogUtils;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class GravelIronGameTests {
    @GameTest(template = "works_lot", batch = "wash_house", timeoutTicks = 2200)
    public static void gravelToIronAcrossThreeLotsWithMiddleBarrelHoldingSecondBatch(GameTestHelper h) {
        var line = new Line(h);
        var up = line.up;
        var down = line.down;
        h.startSequence().thenWaitUntil(up::ready).thenWaitUntil(down::ready)
            .thenExecute(line::connect).thenExecute(down::connect)
            .thenExecute(line::access).thenExecute(() -> line.check(0, 0))
            .thenExecute(line::feed).thenWaitUntil(up::cutReady).thenExecute(up::recordCut)
            .thenWaitUntil(up::washing).thenWaitUntil(down::blasting).thenWaitUntil(() -> line.check(0, 2))
            .thenExecute(down::toggleReceiver).thenExecute(line::feed)
            .thenWaitUntil(up::cutReady).thenExecute(up::recordCut).thenWaitUntil(up::washing)
            .thenWaitUntil(() -> line.check(2, 2)).thenIdle(60).thenExecute(() -> line.check(2, 2))
            .thenExecute(down::toggleReceiver).thenWaitUntil(down::blasting)
            .thenWaitUntil(() -> line.check(0, 4)).thenIdle(60).thenExecute(() -> line.check(0, 4))
            .thenExecute(down::collect).thenSucceed();
    }

    private static final class Line {
        final GameTestHelper h;
        final CrushingWashGameTests.Line up;
        final WashBlastGameTests.Line down;

        Line(GameTestHelper h) {
            this.h = h;
            // One origin. The 27 rows of reserved lots plus one front step fill works_lot.
            down = new WashBlastGameTests.Line(h, new BlockPos(10, 1, 26), -1);
            up = new CrushingWashGameTests.Line(h, down.wash, down.player);
            // Level ground on the right side of the crusher, inside its lot.
            up.level.setBlockAndUpdate(up.crush.local(6, 0, 3), Blocks.COBBLESTONE.defaultBlockState());
            h.assertTrue(up.crush.ground().equals(down.blast.local(4, 0, 20))
                && !up.crush.bounds().intersects(down.blast.bounds()), "wrong combined footprint");
        }

        void connect() {
            up.connectTap();
            // Back out from under the trough before filling the rest from the right aisle.
            var pipes = new ItemStack(SolarThermalContent.CONDUIT_ITEM.get(), 8);
            for (int d = 21; d >= 14; d--) {
                var pos = down.blast.local(1, 1, d);
                if (d == 21) up.use(up.crush.local(0, 1, 3), pos.below(), pipes);
                else down.use(Math.min(19, d), pos.below(), pipes);
                h.assertTrue(up.level.getBlockState(pos).is(SolarThermalContent.CONDUIT.get())
                    && pipes.getCount() == d - 14, "cannot lay conduit at depth " + d);
            }
            up.toggleInlet();
        }

        void access() {
            // Reopen the ends with all thirteen sections in place.
            var verge = up.crush.local(6, 1, 3);
            var from = up.port(verge, 13, Direction.EAST).port();
            h.assertTrue(from.extract && from.extractFilter.items[0].is(up.iron), "crusher tap");
            up.player.closeContainer();
            h.assertTrue(down.port(15, 14, Direction.SOUTH).port().insert, "wash inlet");
            up.player.closeContainer();
            h.assertTrue(down.port(7, 8, Direction.NORTH).port().extract, "wash outlet");
            up.player.closeContainer();
            h.assertTrue(down.port(6, 5, Direction.SOUTH).port().insert, "blast inlet");
            up.player.closeContainer();

            up.use(up.crush.local(2, 1, 0), up.crush.local(2, 1, 2), ItemStack.EMPTY);
            h.assertTrue(up.player.containerMenu instanceof ChestMenu menu && menu.getContainer() == up.catchBarrel(), "crusher front");
            up.player.closeContainer();
            for (int d : new int[] {13, 9, 4}) {
                down.open(d, d, ItemStack.EMPTY);
                h.assertTrue(up.player.containerMenu instanceof ChestMenu menu && menu.getContainer() == down.barrel(d),
                    "blocked barrel at depth " + d);
                up.player.closeContainer();
            }
        }

        void feed() {
            var player = up.player;
            up.use(up.crush.local(2, 1, 0), up.crush.local(2, 4, 2), ItemStack.EMPTY);
            h.assertTrue(player.containerMenu instanceof HopperMenu && up.hopper().isEmpty(), "upper hopper blocked");
            h.assertTrue(player.getInventory().getItem(9).isEmpty(), "feed slot occupied");
            player.getInventory().setItem(9, new ItemStack(Items.GRAVEL));
            player.containerMenu.clicked(5, 0, ClickType.QUICK_MOVE, player);
            h.assertTrue(player.getInventory().countItem(Items.GRAVEL) == 0 && up.hopper().countItem(Items.GRAVEL) == 1,
                "gravel not in hopper");
            player.closeContainer();
        }

        void check(int held, int nuggets) {
            // One copper grain marks protected wash stock. Only gravel feeds the line.
            h.assertTrue(up.hopper().isEmpty() && up.inFlight().isEmpty() && contents(up.catchBarrel()).equals(up.retained),
                "crusher balance " + contents(up.catchBarrel()) + " expected " + up.retained);
            up.settled(held == 0 ? Map.of(down.copper, 1) : Map.of(down.copper, 1, down.iron, held));
            down.settled(held, nuggets);
            LogUtils.getLogger().info("Gravel to iron at {} crusher {} wash {} nuggets {}", h.getTick(),
                up.retained, contents(up.barrel(0)), nuggets);
        }
    }
}
