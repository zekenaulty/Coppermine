package dev.zythis.coppermine;

import static dev.zythis.coppermine.AdvancedWorksGameTests.put;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_AXIS;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;

import com.mojang.logging.LogUtils;
import dev.zythis.coppermine.SawmillStockGameTests.Yard;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class SawmillBuildingGameTests {
    @GameTest(template = "works_lot", batch = "sawmill_build", timeoutTicks = 2100)
    public static void reserveOneAndBuildTwenty(GameTestHelper h) { build(h, false); }

    @GameTest(template = "works_lot", batch = "sawmill_build", timeoutTicks = 3400)
    public static void earlierBoardsPayForFlexibleFloor(GameTestHelper h) { build(h, true); }

    // Charge the water source once. The adjacent flow is not a second purchase.
    private static long placements(WorkshopPlan drawing) {
        return drawing.plan().cells().stream().filter(c -> !c.clearance() && c.symbol() != 'f').count();
    }

    // The order is finite. The commissioned route supplies the drawer until feed runs out.
    private static void build(GameTestHelper h, boolean boardsFirst) {
        var yard = new Yard(h);
        yard.install(3);
        var second = WorkshopPlan.of(VillageBlueprint.SAWMILL, 2, "water");
        var steps = WorkshopInstructions.steps(yard.plan);
        h.assertTrue(placements(second) == 67 && placements(yard.plan) == 121
            && steps.getString(0).contains("69") && steps.getString(1).contains("121")
            && steps.getString(2).contains("paving"), "check the pre-purchase comparison against both drawings");
        var level = yard.level;
        var drawer = (ProjectTableEntity) yard.at(2, 6);
        var feed = (BarrelBlockEntity) yard.at(1, 0);
        var stock = (BarrelBlockEntity) yard.at(1, 5);
        var ground = h.absolutePos(new BlockPos(7, 1, 10));
        var player = VillageBoardGameTests.viewer(level, boardsFirst ? "BoardsFirst" : "StoneFirst");
        CommissionRewardGameTests.login(player);
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(drawer.getBlockPos().south()));
        level.addNewPlayer(player);
        level.setBlockAndUpdate(yard.lot.local(3, 1, 6), ArtisanGolemContent.BLOCK.get().defaultBlockState()
            .setValue(HORIZONTAL_FACING, Direction.EAST));
        var worker = (ArtisanGolemEntity) yard.at(3, 6);
        level.setBlockAndUpdate(yard.lot.local(4, 1, 6), WaterMillContent.ADVANCED_COMPACT.get().defaultBlockState()
            .setValue(HORIZONTAL_AXIS, Direction.Axis.X));
        ((CompactWaterMillEntity) yard.at(4, 6)).setSelectedRpm(16);

        h.startSequence().thenIdle(90).thenExecute(() -> {
            yard.commission();
            yard.choose("log_build");
            Blueprints.learn(player, "canopy", VillageBlueprint.CANOPY.title);
            player.getInventory().add(new ItemStack(Items.PAPER));
            player.getInventory().add(new ItemStack(Items.INK_SAC));
            String result = SchematicShelf.print(player, drawer.getBlockPos(), "canopy");
            h.assertTrue(result.startsWith("Personal blueprint"), result);
            var sheet = player.getInventory().items.stream().filter(i -> i.is(VillageBoardContent.BLUEPRINT.get()))
                .findFirst().orElseThrow();
            for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++)
                level.setBlockAndUpdate(ground.offset(-x, 0, z), (x + z == 0 ? Blocks.COBBLESTONE : Blocks.AIR).defaultBlockState());
            player.setPos(Vec3.atBottomCenterOf(ground.north().above()));
            h.assertTrue(Blueprints.place(player, sheet, ground, Direction.SOUTH), "could not anchor canopy");
            feed.setItem(0, new ItemStack(Items.OAK_LOG, boardsFirst ? 8 : 4));
        }).thenWaitUntil(() -> {
            if (boardsFirst) h.assertTrue(drawer.countItem(Items.OAK_PLANKS) == 47, "planks never arrived");
        }).thenExecute(() -> {
            put(drawer, "minecraft:cobblestone", 24);
            put(drawer, "minecraft:oak_fence", 12);
            put(drawer, "minecraft:spruce_slab", 21);
            put(drawer, "minecraft:lantern", 4);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.PAPER));
            player.setPos(Vec3.atBottomCenterOf(worker.getBlockPos().south()));
            worker.assignConstruction(player);
            h.assertTrue(worker.buildOrder() != null, "assign " + worker.status());
        }).thenWaitUntil(() -> h.assertTrue(Blueprints.active(VillageCommissions.ledger(player)).isEmpty()
            && worker.buildOrder() == null && drawer.countItem(Items.OAK_PLANKS) == 3, worker.status()))
        .thenExecute(() -> {
            int beams = 0, floor = 0;
            for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) for (int y = 0; y <= 6; y++) {
                if (level.getBlockState(ground.offset(-x, y, z)).is(Blocks.OAK_PLANKS)) {
                    if (y == 0) floor++;
                    else beams++;
                }
            }
            h.assertTrue(beams == 20 && floor == (boardsFirst ? 24 : 0) && drawer.countItem(Items.COBBLESTONE) == floor,
                "building spent the wrong stock");
            h.assertTrue(stock.countItem(Items.OAK_PLANKS) == 1 && feed.isEmpty(), "lost reserve or unpaid boards");
            LogUtils.getLogger().info("Sawmill paid canopy in {} ticks, {} beams and {} floor boards", h.getTick() - 90, beams, floor);
            feed.setItem(0, new ItemStack(Items.OAK_LOG));
        }).thenWaitUntil(() -> h.assertTrue(drawer.countItem(Items.OAK_PLANKS) == 9, "finite order stopped the saw"))
        .thenExecute(() -> {
            h.assertTrue(stock.countItem(Items.OAK_PLANKS) == 1 && worker.buildOrder() == null, "unexpected second build");
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
        }).thenSucceed();
    }
}
