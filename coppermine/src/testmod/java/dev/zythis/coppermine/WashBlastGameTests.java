package dev.zythis.coppermine;

import static dev.zythis.coppermine.VillageBlueprint.BLAST_HOUSE;
import static dev.zythis.coppermine.VillageBlueprint.WASH_HOUSE;

import com.mojang.logging.LogUtils;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WashBlastGameTests {
    @GameTest(template = "works_lot", batch = "wash_house", timeoutTicks = 1500)
    public static void washCollectionFeedsLooseIronToGuardedBlastHouse(GameTestHelper h) {
        var line = new Line(h);
        h.startSequence().thenWaitUntil(line::ready).thenExecute(line::connect)
            .thenExecute(line::batch).thenWaitUntil(line::blasting).thenWaitUntil(() -> line.settled(0, 2))
            .thenExecute(line::toggleReceiver).thenExecute(line::batch)
            .thenIdle(60).thenExecute(() -> line.settled(2, 2))
            .thenExecute(line::toggleReceiver).thenWaitUntil(line::blasting)
            .thenWaitUntil(() -> line.settled(0, 4)).thenIdle(60).thenExecute(() -> line.settled(0, 4))
            .thenExecute(line::collect).thenExecute(line::handFeed).thenWaitUntil(line::blasting)
            .thenWaitUntil(() -> line.settled(0, 1)).thenIdle(40).thenExecute(() -> {
                line.settled(0, 1);
                h.assertTrue(line.player.getInventory().countItem(Items.IRON_NUGGET) == 4, "collected nuggets changed");
            }).thenSucceed();
    }

    static final class Line extends WorkshopLink {
        final WorkshopLot blast = destination, wash = source;
        final WorkshopPlan hot = destinationPlan, wet = sourcePlan;
        final Item iron = OreAssayMachineGameTests.grain("iron");
        final Item copper = OreAssayMachineGameTests.grain("copper");
        boolean connected;

        Line(GameTestHelper h) {
            this(h, new BlockPos(10, 1, 21), -2);
        }

        Line(GameTestHelper h, BlockPos corner, int approach) {
            super(h, corner, approach, "GrainRunner", BLAST_HOUSE, WASH_HOUSE);
            WashOrderGameTests.front(h, wash);
            filter(blast, Items.GLASS);
            h.onEachTick(() -> {
                if (!connected) return;
                h.assertTrue(barrel(9).getItem(0).is(copper) && barrel(9).countItem(copper) == 1, "unrelated grain moved");
                if (!onDepot().isEmpty()) guarded();
            });
        }

        ItemStack onDepot() { return ((DepotBlockEntity) level.getBlockEntity(blast.local(1, 1, 2))).getHeldItem(); }

        void ready() {
            h.assertTrue(WorkshopTrial.check(level, blast, hot, true).isEmpty()
                && WorkshopTrial.check(level, wash, wet, true).isEmpty(), "waiting for both Tier III lines");
            guarded();
        }

        void guarded() {
            h.assertTrue(WorkshopFanDrive.safe(level, blast, BLAST_HOUSE)
                && WorkshopFanDrive.safe(level, wash, WASH_HOUSE), "lost guarded blast or wash current");
        }

        void connect() {
            open(1, 1, ItemStack.EMPTY);
            h.assertTrue(player.containerMenu instanceof PrecisionMenu menu && menu.editable(player)
                && menu.extractor == funnel(blast, 1), "cannot reach blast outlet");
            // Supply the ghost directly, without putting an extra nugget in the player's inventory.
            filter(blast, Items.IRON_NUGGET);
            player.closeContainer();
            layConduits();
            var from = port(7, 8, Direction.NORTH);
            h.assertTrue(from.clickMenuButton(player, ConduitMenu.FILTER_SIDE)
                && from.setGhost(0, new ItemStack(iron), FluidStack.EMPTY)
                && from.clickMenuButton(player, ConduitMenu.EXTRACT), "cannot filter wash extraction");
            player.closeContainer();
            toggleReceiver();
            barrel(9).setItem(0, new ItemStack(copper));
            connected = true;
        }

        void toggleReceiver() {
            var to = port(6, 5, Direction.SOUTH);
            h.assertTrue(to.clickMenuButton(player, ConduitMenu.INSERT), "cannot switch blast supply");
            player.closeContainer();
        }

        void batch() {
            // Start at wash collection. No upstream processing or intervening hand transfer.
            h.assertTrue(barrel(9).getItem(1).isEmpty(), "previous delivery outstanding");
            barrel(9).setItem(1, new ItemStack(iron, 2));
        }

        void blasting() {
            guarded();
            h.assertTrue(onDepot().is(iron), "waiting for loose grain under hood, got " + onDepot());
            LogUtils.getLogger().info("Wash to blast at {} under hood {}", h.getTick(), onDepot());
        }

        void settled(int waiting, int nuggets) {
            guarded();
            h.assertTrue(hot.ready(level, blast) && wet.ready(level, wash), "layout changed");
            var source = barrel(9);
            h.assertTrue(source.countItem(copper) == 1 && source.countItem(iron) == waiting
                && total(source) == 1 + waiting, "wrong wash stock " + total(source));
            h.assertTrue(barrel(4).isEmpty() && funnel(blast, 3).buffered() == 0 && onDepot().isEmpty()
                && funnel(blast, 1).buffered() == 0 && barrel(0).countItem(Items.IRON_NUGGET) == nuggets
                && total(barrel(0)) == nuggets, "waiting for " + nuggets + " nuggets, got " + total(barrel(0)) + ", Depot " + onDepot());
            LogUtils.getLogger().info("Wash to blast at {} copper 1, loose iron {}, finished nuggets {}", h.getTick(), waiting, nuggets);
        }

        void collect() { collect(4); }

        void collect(int expected) {
            open(9, 9, ItemStack.EMPTY);
            h.assertTrue(player.containerMenu instanceof ChestMenu menu && menu.getContainer() == barrel(9), "wash barrel blocked");
            player.closeContainer();
            open(approach, 0, ItemStack.EMPTY);
            h.assertTrue(player.containerMenu instanceof ChestMenu menu && menu.getContainer() == barrel(0), "blast collection blocked");
            player.containerMenu.clicked(0, 0, ClickType.QUICK_MOVE, player);
            h.assertTrue(barrel(0).isEmpty() && player.getInventory().countItem(Items.IRON_NUGGET) == expected, "wrong collection");
            player.closeContainer();
        }

        // Keep the hand free for tools and leave any earned items in place.
        int stage(ItemStack stack) {
            var inventory = player.getInventory();
            for (int i = 0; i < inventory.items.size(); i++) {
                if (i == inventory.selected || !inventory.getItem(i).isEmpty()) continue;
                inventory.setItem(i, stack);
                return i;
            }
            throw new GameTestAssertException("no spare inventory slot for " + stack);
        }

        void quickMoveSample(Item item) {
            var inventory = player.getInventory();
            int slot = stage(new ItemStack(item));
            var menu = player.containerMenu;
            int index = menu.slots.stream().filter(s -> s.container == inventory && s.getContainerSlot() == slot)
                .findFirst().orElseThrow().index;
            menu.clicked(index, 0, ClickType.QUICK_MOVE, player);
            h.assertTrue(inventory.getItem(slot).isEmpty(), item + " not transferred");
        }

        void handFeed() {
            // One extra, separately staged loose grain for the manual control.
            open(5, 4, ItemStack.EMPTY);
            h.assertTrue(player.containerMenu instanceof ChestMenu menu && menu.getContainer() == barrel(4), "blast feed blocked");
            quickMoveSample(iron);
            h.assertTrue(player.getInventory().countItem(iron) == 0 && barrel(4).countItem(iron) == 1, "hand feed failed");
            player.closeContainer();
        }
    }
}
