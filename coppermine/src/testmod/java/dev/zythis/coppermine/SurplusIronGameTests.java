package dev.zythis.coppermine;

import static dev.zythis.coppermine.MillingGradeGameTests.count;
import static dev.zythis.coppermine.VillageBlueprint.BLAST_HOUSE;
import static dev.zythis.coppermine.VillageBlueprint.MIX_HOUSE;
import static net.minecraft.world.item.Items.ANDESITE;
import static net.minecraft.world.item.Items.IRON_NUGGET;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.mixer.MixingRecipe;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.recipe.HeatCondition;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class SurplusIronGameTests {
    @GameTest(template = "works_lot", batch = "mixing_house", timeoutTicks = 1500)
    public static void surplusIronFeedsAlloyAndRestoresOneAfterHandCollection(GameTestHelper h) {
        var line = new Line(h);
        h.startSequence().thenWaitUntil(line::ready).thenExecute(line::connect)
            .thenWaitUntil(() -> line.settled(0, 0))
            .thenExecute(line::grain).thenWaitUntil(line::blasting).thenWaitUntil(() -> line.settled(1, 0))
            .thenIdle(60).thenExecute(() -> line.settled(1, 0))
            .thenExecute(line::grain).thenWaitUntil(line::blasting).thenWaitUntil(() -> line.mixing(2))
            .thenWaitUntil(() -> line.settled(1, 1)).thenExecute(line::takeReserve)
            .thenExecute(line::grain).thenWaitUntil(line::blasting).thenWaitUntil(() -> line.settled(1, 1))
            .thenIdle(60).thenExecute(() -> line.settled(1, 1))
            .thenExecute(line::grain).thenWaitUntil(line::blasting).thenWaitUntil(() -> line.mixing(1))
            .thenWaitUntil(() -> line.settled(1, 2)).thenIdle(60).thenExecute(line::collect).thenSucceed();
    }

    private static final class Line extends WorkshopLink {
        final Item grain = OreAssayMachineGameTests.grain("iron");
        final Item zinc = AllItems.ZINC_NUGGET.get();
        final Item alloy = AllItems.ANDESITE_ALLOY.get();
        final BasinBlockEntity basin;
        final DepotBlockEntity depot;
        boolean protectedStock;

        Line(GameTestHelper h) {
            super(h, new BlockPos(10, 1, 21), -2, "AlloyRunner", MIX_HOUSE, BLAST_HOUSE);
            // A level approach just behind the supply barrel. Leave the hood and posts intact.
            var step = source.local(2, 0, 5);
            if (level.isEmptyBlock(step)) level.setBlockAndUpdate(step, Blocks.COBBLESTONE.defaultBlockState());
            var recipe = level.getRecipeManager().byKey(ResourceLocation.parse("create:mixing/andesite_alloy"))
                .orElseThrow().value();
            h.assertTrue(recipe instanceof MixingRecipe mix && mix.getRequiredHeat() == HeatCondition.NONE
                && mix.getFluidIngredients().isEmpty() && mix.getFluidResults().isEmpty()
                && mix.getIngredients().size() == 2
                && mix.getIngredients().stream().anyMatch(i -> i.test(new ItemStack(ANDESITE)))
                && mix.getIngredients().stream().anyMatch(i -> i.test(new ItemStack(IRON_NUGGET)))
                && mix.getRollableResults().size() == 1 && mix.getRollableResults().getFirst().getChance() == 1
                && ItemStack.matches(mix.getRollableResults().getFirst().getStack(), new ItemStack(alloy)), "alloy recipe changed");
            // Finished houses with new outlet samples. Neither sample supplies a real item.
            filter(source, IRON_NUGGET);
            // A custom, streamed recipe keeps the original loose andesite supply in the Basin.
            stream(3, PressingHouseJobs.samples(ANDESITE, IRON_NUGGET));
            stream(1, PressingHouseJobs.samples(alloy));
            basin = (BasinBlockEntity) level.getBlockEntity(destination.local(1, 1, 2));
            depot = (DepotBlockEntity) level.getBlockEntity(source.local(1, 1, 2));
            // Zinc would also make alloy. It must stay in the first slot through both batches.
            barrel(9).setItem(0, new ItemStack(zinc));
            h.onEachTick(() -> {
                h.assertTrue(barrel(9).getItem(0).is(zinc) && barrel(9).countItem(zinc) == 1, "zinc moved");
                if (!depot.getHeldItem().isEmpty()) {
                    h.assertTrue(WorkshopFanDrive.safe(level, source, BLAST_HOUSE), "unprotected Depot");
                }
                if (protectedStock) h.assertTrue(barrel(9).countItem(IRON_NUGGET) >= 1, "lost reserve");
            });
        }

        void stream(int depth, java.util.List<ItemStack> samples) {
            var none = java.util.List.<ItemStack>of();
            var faces = java.util.List.of(PressingHouseJobs.face(Direction.NORTH, depth, samples, 0, none),
                PressingHouseJobs.face(Direction.SOUTH, 0, none, depth, samples));
            PressingHouseGameTests.configure(level, new WorkshopRoutes.Target("custom",
                destination.local(1, 1, depth), "", "", faces));
        }

        void ready() {
            h.assertTrue(WorkshopTrial.check(level, source, sourcePlan, false).isEmpty()
                && WorkshopTrial.check(level, destination, destinationPlan, false).isEmpty()
                && WorkshopFanDrive.safe(level, source, BLAST_HOUSE), "waiting for guarded heat and mixer drive");
        }

        void connect() {
            layConduits();
            var from = port(7, 8, Direction.NORTH);
            var sample = new ItemStack(IRON_NUGGET);
            h.assertTrue(from.clickMenuButton(player, ConduitMenu.FILTER_SIDE)
                && from.setGhost(0, sample, FluidStack.EMPTY) && from.clickMenuButton(player, ConduitMenu.LIMIT)
                && from.port().extractFilter.level(sample) == 1
                && from.clickMenuButton(player, ConduitMenu.EXTRACT), "cannot leave one iron nugget");
            player.closeContainer();
            var to = port(6, 5, Direction.SOUTH);
            h.assertTrue(to.clickMenuButton(player, ConduitMenu.INSERT), "mixer supply unavailable");
            player.closeContainer();
            supply(4, 4, ANDESITE, 2);
        }

        void access(int stand, int depth) {
            open(stand, depth, ItemStack.EMPTY);
            h.assertTrue(player.containerMenu instanceof ChestMenu menu && menu.getContainer() == barrel(depth),
                "cannot reach barrel at " + depth);
        }

        void supply(int stand, int depth, Item item, int amount) {
            access(stand, depth);
            var inventory = player.getInventory();
            h.assertTrue(inventory.getItem(9).isEmpty() && barrel(depth).isEmpty(), "occupied feed");
            inventory.setItem(9, new ItemStack(item, amount));
            player.containerMenu.clicked(27, 0, ClickType.QUICK_MOVE, player);
            h.assertTrue(inventory.getItem(9).isEmpty() && barrel(depth).countItem(item) == amount, "feed failed");
            player.closeContainer();
        }

        void grain() { supply(14, 13, grain, 1); }

        void blasting() {
            h.assertTrue(depot.getHeldItem().is(grain) && WorkshopFanDrive.safe(level, source, BLAST_HOUSE),
                "waiting for grain under hood");
        }

        void mixing(int stone) {
            h.assertTrue(count((IItemHandler) basin.getInputInventory()).equals(Map.of(ANDESITE, stone, IRON_NUGGET, 1)),
                "waiting for surplus iron in Basin");
            LogUtils.getLogger().info("Surplus iron at {} Basin andesite {}, iron 1", h.getTick(), stone);
        }

        void settled(int reserve, int made) {
            ready();
            h.assertTrue(barrel(9).countItem(IRON_NUGGET) == reserve && total(barrel(9)) == 1 + reserve
                && barrel(13).isEmpty() && depot.getHeldItem().isEmpty(), "waiting for reserve of " + reserve);
            var inputs = count((IItemHandler) basin.getInputInventory());
            h.assertTrue(barrel(4).isEmpty() && inputs.equals(made == 2 ? Map.of() : Map.of(ANDESITE, 2 - made))
                && basin.getOutputInventory().isEmpty(), "unexpected Basin stock " + inputs);
            h.assertTrue(barrel(0).countItem(alloy) == made && total(barrel(0)) == made, "waiting for " + made + " alloy");
            h.assertTrue(funnel(source, 1).buffered() == 0 && funnel(source, 3).buffered() == 0
                && MixingOrderGameTests.idle(h, destination), "material in transit");
            protectedStock = reserve == 1;
            LogUtils.getLogger().info("Surplus iron at {} reserve {}, zinc 1, Basin andesite {}, alloy {}, player iron {}",
                h.getTick(), reserve, 2 - made, made, player.getInventory().countItem(IRON_NUGGET));
        }

        void takeReserve() {
            access(9, 9);
            h.assertTrue(barrel(9).getItem(1).is(IRON_NUGGET), "missing reserve");
            protectedStock = false;
            player.containerMenu.clicked(1, 0, ClickType.QUICK_MOVE, player);
            player.closeContainer();
            h.assertTrue(player.getInventory().countItem(IRON_NUGGET) == 1, "reserve not collected");
            settled(0, 1);
        }

        void collect() {
            settled(1, 2);
            access(approach, 0);
            player.containerMenu.clicked(0, 0, ClickType.QUICK_MOVE, player);
            player.closeContainer();
            h.assertTrue(barrel(0).isEmpty() && player.getInventory().countItem(alloy) == 2
                && player.getInventory().countItem(IRON_NUGGET) == 1 && barrel(9).countItem(IRON_NUGGET) == 1
                && barrel(9).countItem(zinc) == 1, "wrong hand or barrel totals");
            LogUtils.getLogger().info("Surplus iron at {} collected 2 alloy and 1 iron, left 1 iron and 1 zinc", h.getTick());
        }
    }
}
