package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import static net.minecraft.core.Direction.*;
import static dev.zythis.coppermine.ConduitDomain.ITEM;

/** Fixture only. Inspect one loaded source and its single extraction rule before anything can pull. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class WorkshopRecognition810 {
    private enum Setup { CHEST, FILTER_ONLY, DISCONNECTED, STOPPED, POWERED, WRONG_CHANNEL, INSERT_BLOCKED, SHARED, SAME_OTHER_INTENT }
    @GameTest(template="test_room", batch="recognition_810", timeoutTicks=80)
    public static void recognition1(GameTestHelper h) { stage(h, Setup.CHEST); }
    @GameTest(template="test_room", batch="recognition_810", timeoutTicks=80)
    public static void recognition2(GameTestHelper h) { stage(h, Setup.FILTER_ONLY); }
    @GameTest(template="test_room", batch="recognition_810", timeoutTicks=80)
    public static void recognition3(GameTestHelper h) { stage(h, Setup.DISCONNECTED); }
    @GameTest(template="test_room", batch="recognition_810", timeoutTicks=80)
    public static void recognition4(GameTestHelper h) { stage(h, Setup.STOPPED); }
    @GameTest(template="test_room", batch="recognition_810", timeoutTicks=80)
    public static void recognition5(GameTestHelper h) { stage(h, Setup.POWERED); }
    @GameTest(template="test_room", batch="recognition_810", timeoutTicks=80)
    public static void recognition6(GameTestHelper h) { stage(h, Setup.WRONG_CHANNEL); }
    @GameTest(template="test_room", batch="recognition_810", timeoutTicks=80)
    public static void recognition7(GameTestHelper h) { stage(h, Setup.INSERT_BLOCKED); }
    @GameTest(template="test_room", batch="recognition_810", timeoutTicks=80)
    public static void recognition8(GameTestHelper h) { stage(h, Setup.SHARED); }
    @GameTest(template="test_room", batch="recognition_810", timeoutTicks=80)
    public static void recognition9(GameTestHelper h) { stage(h, Setup.SAME_OTHER_INTENT); }

    private static void stage(GameTestHelper h, Setup setup) {
        var l = h.getLevel();
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(3, 2, 3));
        var target = table.getBlockPos();
        var worker = target.north();
        l.setBlockAndUpdate(worker, ArtisanGolemContent.BLOCK.get().defaultBlockState()
                .setValue(AbstractMechanicalGolemBlock.FACING, SOUTH));
        var artisan = (ArtisanGolemEntity) l.getBlockEntity(worker);
        var source = target.east();
        boolean chest = setup == Setup.CHEST;
        if (chest) l.setBlockAndUpdate(source, Blocks.CHEST.defaultBlockState());
        else l.setBlockAndUpdate(source, AllBlocks.DEPOT.getDefaultState());
        if (!chest && setup != Setup.FILTER_ONLY) {
            var head = source.above(2);
            l.setBlockAndUpdate(head, AllBlocks.MECHANICAL_PRESS.getDefaultState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, EAST));
            if (setup != Setup.STOPPED) RollCrusherGameTests.motor(l, head.east(), WEST, 8);
        }
        if (!chest && setup != Setup.DISCONNECTED) {
            var pull = conduit(l, source.south());
            var push = conduit(l, target.south());
            var from = pull.port(ITEM, NORTH);
            from.extract = true;
            from.extractFilter.deny = true;
            from.extractFilter.items[0] = AllItems.BRASS_INGOT.asStack();
            var to = push.port(ITEM, NORTH);
            to.insert = true;
            if (setup == Setup.WRONG_CHANNEL) to.insertChannel = 1;
            if (setup == Setup.INSERT_BLOCKED) to.insertFilter.items[0] = new ItemStack(Items.APPLE);
            if (setup == Setup.SHARED) {
                l.setBlockAndUpdate(target.south(2), Blocks.CHEST.defaultBlockState());
                push.port(ITEM, SOUTH).insert = true;
            }
            pull.portsChanged();
            push.portsChanged();
        }
        h.runAfterDelay(30, () -> {
            for (var item : new ItemStack[]{new ItemStack(Items.BOOK), AllItems.ELECTRON_TUBE.asStack(),
                    AllItems.PRECISION_MECHANISM.asStack()})
                h.assertTrue(table.depositDrawer(-1, item, false).isEmpty(), "staging");
            var ledger = new ItemStack(CoordinatorContent.LEDGER.get());
            artisan.selectPlayerPolicy(ledger);
            artisan.commission(VillageBoardGameTests.viewer(l, "Maker"));
            artisan.select(ledger, null);
            artisan.configureProduction(ProductionSettings.NEW_ORDER);
            if (chest) ((net.minecraft.world.Container) l.getBlockEntity(source)).setItem(0, AllItems.BRASS_INGOT.asStack());
            else ((DepotBlockEntity) l.getBlockEntity(source)).setHeldItem(AllItems.BRASS_INGOT.asStack());

            // The observer has no setup, source coordinates or intent argument.
            check(h, artisan, table);
            String result = inspect(l, artisan);
            check(h, artisan, table);
            h.assertTrue(result.equals(inspect(l, artisan)), "unstable observation");
            check(h, artisan, table);
            LogUtils.getLogger().info("OBS810 {} {}", setup, result);
            h.succeed();
        });
    }

    private static CopperlineConduitEntity conduit(ServerLevel level, BlockPos at) {
        level.setBlockAndUpdate(at, SolarThermalContent.CONDUIT.get().defaultBlockState());
        return (CopperlineConduitEntity) level.getBlockEntity(at);
    }

    private static void check(GameTestHelper h, ArtisanGolemEntity a, ProjectTableEntity t) {
        h.assertTrue(t.getBlockPos().equals(a.locateCandidateWorkstationPos())
                && a.mode() == ArtisanGolemEntity.Mode.CRAFTING && a.remainingCrafts() == 1
                && ResourceLocation.parse("coppermine:order_ledger").equals(a.selected())
                && a.workRpm() == 0 && a.fetched() == 0 && a.batches() == 0 && a.buffer().isEmpty(), "order or work");
        h.assertTrue(a.reach(t).count(s -> AllItems.BRASS_INGOT.isIn(s)) == 1
                && a.reach(t).count(s -> AllItems.BRASS_SHEET.isIn(s)) == 0
                && t.countItem(AllItems.BRASS_SHEET.get()) == 0 && t.countItem(AllItems.BRASS_INGOT.get()) == 0
                && t.countItem(CoordinatorContent.LEDGER.get()) == 0 && t.countItem(Items.BOOK) == 1
                && t.countItem(AllItems.ELECTRON_TUBE.get()) == 1 && t.countItem(AllItems.PRECISION_MECHANISM.get()) == 1,
                "stock changed");
    }

    private static String inspect(ServerLevel l, ArtisanGolemEntity artisan) {
        var table = artisan.locateCandidateWorkstationPos();
        var ports = GolemReach.around(l, artisan.getBlockPos(), table).storagePositions();
        if (ports.size() != 1) throw new AssertionError("one reached port expected " + ports);
        BlockPos at = ports.getFirst();
        if (l.getBlockEntity(at) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity) return "chest";
        var depot = (DepotBlockEntity) l.getBlockEntity(at);
        var order = l.getRecipeManager().byKey(artisan.selected()).orElseThrow();
        var sheet = AllItems.BRASS_SHEET.asStack(); // query only, never stocked
        if (WorkshopPlanner.inputsOf(order).stream().filter(i -> i.test(sheet)).count() != 2)
            throw new AssertionError("expected two sheet inputs");
        ItemStack raw = depot.getHeldItem();
        var head = l.getBlockEntity(at.above(2));
        var drive = "no-press";
        if (head instanceof MechanicalPressBlockEntity press && l.isEmptyBlock(at.above())) {
            var recipe = press.getRecipe(raw).orElseThrow();
            var output = recipe.value().getRollableResults();
            if (output.size() != 1 || output.getFirst().getChance() < 1 || output.getFirst().getStack().getCount() != 1
                    || !AllItems.BRASS_SHEET.isIn(output.getFirst().getStack())) throw new AssertionError("recipe");
            drive = "rpm=" + (int)Math.abs(press.getSpeed()) + " recipe=" + recipe.id();
        }
        // One press, one native depot, one ordinary rule and only native receivers in this fixture.
        for (Direction side : Direction.values()) {
            var pos = at.relative(side);
            if (!l.hasChunkAt(pos)) throw new AssertionError("fixture not loaded");
            if (!(l.getBlockEntity(pos) instanceof CopperlineConduitEntity node)) continue;
            var arm = side.getOpposite();
            if (!node.supportsDomain(ITEM) || node.fitted(arm) || node.isSideClosed(arm)) continue;
            var rule = node.port(ITEM, arm);
            if (!rule.extract || !node.allows(l, rule)) continue;
            var src = l.getCapability(Capabilities.ItemHandler.BLOCK, at, rule.target);
            if (src == null || rule.extractFilter.limit || rule.selfFeed) throw new AssertionError("source");
            int ingots = rule.extractFilter.spare(src, raw);
            int sheets = rule.extractFilter.spare(src, sheet);
            int tableRoutes = 0, accepts = 0, other = 0;
            long any = ConduitRoutes.receivers(l, pos, ITEM, -1, at).stream().filter(r -> r.pos().equals(table)).count();
            var receivers = ConduitRoutes.receivers(l, pos, ITEM, rule.extractChannel, at);
            for (var dest : ConduitItemRouting.targets(l, receivers)) {
                boolean mine = dest.pos().equals(table);
                if (mine) tableRoutes++;
                if (sheets > 0 && dest.room(sheet) > 0
                        && ItemHandlerHelper.insertItemStacked(dest.handler(), sheet.copy(), true).isEmpty()) {
                    if (mine) accepts++;
                    else other++;
                }
            }
            return drive + " raw=" + ingots + " sheet=" + sheets + " anyChannel=" + any + " tableRoutes=" + tableRoutes
                    + " accepts=" + accepts + " other=" + other;
        }
        return drive + " no-extractor";
    }
}
