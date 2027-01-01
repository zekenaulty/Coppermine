package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.fan.EncasedFanBlockEntity;
import com.simibubi.create.content.kinetics.fan.processing.AllFanProcessingTypes;
import com.simibubi.create.content.logistics.depot.DepotBehaviour;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Exercise the actual rotated blueprint with a Survival player holding use on its only power source. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class StarterDriveGameTests {
    private static WorkshopLot build(GameTestHelper h, VillageBlueprint plan, Direction facing) {
        var lot = WorkshopLot.of(plan, h.absolutePos(new BlockPos(12, 1, 12)), facing);
        var cells = plan.cells(lot.ground().above(), facing);
        var level = h.getLevel();
        for (var cell : cells) level.setBlockAndUpdate(cell.pos(), cell.sample(false));
        for (var cell : cells) h.assertTrue(VillageBlueprint.matches(level, cell),
            plan + " rejected its own " + cell.symbol() + " at " + cell.pos());
        return lot;
    }

    @GameTest(template = "works_lot", batch = "starter_workshops")
    public static void sealedGrateReturnsOneBucketAndRejectsUnsafeSubstitutes(GameTestHelper h) {
        var level = h.getLevel();
        var stone = new ItemStack(Items.COBBLESTONE);
        var copper = new ItemStack(Items.COPPER_INGOT);
        var input = CraftingInput.of(3, 3, List.of(stone, copper, stone.copy(), copper.copy(), new ItemStack(Items.LAVA_BUCKET),
            copper.copy(), stone.copy(), copper.copy(), stone.copy()));
        var matches = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, input, level);
        h.assertTrue(matches.size() == 1 && matches.getFirst().id().equals(Copperline.id("blast_grate")), "ambiguous grate recipe");
        var recipe = matches.getFirst().value();
        var output = recipe.assemble(input, level.registryAccess());
        var rest = recipe.getRemainingItems(input);
        h.assertTrue(output.is(BlastGrate.block().asItem()) && output.getCount() == 1 && rest.get(4).is(Items.BUCKET)
            && rest.get(4).getCount() == 1 && rest.stream().filter(s -> !s.isEmpty()).count() == 1, "grate must return just one empty bucket");

        var plan = VillageBlueprint.BLAST_HOUSE;
        var lot = build(h, plan, Direction.SOUTH);
        for (var cell : plan.cells(lot.ground().above(), lot.forward())) {
            var replacement = switch (cell.symbol()) {
                case 'E' -> Blocks.LAVA.defaultBlockState();
                case 'J', 'T' -> Blocks.AIR.defaultBlockState();
                case 'N' -> cell.sample(false).rotate(net.minecraft.world.level.block.Rotation.CLOCKWISE_180);
                default -> null;
            };
            if (replacement == null) continue;
            level.setBlock(cell.pos(), replacement, 2);
            h.assertFalse(VillageBlueprint.matches(level, cell), "inspection accepted unsafe " + cell.symbol());
            level.setBlock(cell.pos(), cell.sample(false), 2);
        }
        h.succeed();
    }

    private static void turn(GameTestHelper h, ServerPlayer player, WorkshopLot lot, int right, boolean reverse) {
        var crank = lot.local(right, 1, 2);
        h.assertTrue(h.getLevel().getBlockState(crank).is(AllBlocks.HAND_CRANK.get()), "lost hand crank at " + crank);
        var hit = new BlockHitResult(Vec3.atCenterOf(crank), lot.forward().getClockWise(), crank, false);
        player.setPos(Vec3.atBottomCenterOf(lot.local(right, 1, 1)));
        player.setShiftKeyDown(reverse);
        h.onEachTick(() -> {
            if (h.getTick() % 4 == 0)
                player.gameMode.useItemOn(player, h.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
        });
    }

    private static void output(GameTestHelper h, DepotBlockEntity depot, Item item, int count) {
        var stack = depot.getHeldItem();
        h.assertTrue(stack.is(item) && stack.getCount() == count, "expected " + count + " " + item + " on depot, found " + stack);
    }

    private static void feedSaw(GameTestHelper h, BlockPos saw, ItemStack stack) {
        h.getLevel().addFreshEntity(new ItemEntity(h.getLevel(), saw.getX() + .5, saw.getY() + .9,
            saw.getZ() + .5, stack, 0, 0, 0));
    }

    @GameTest(template = "works_lot", batch = "starter_workshops", timeoutTicks = 600)
    public static void sawmillReturnsBothCutsToTheBackDepot(GameTestHelper h) {
        var lot = build(h, VillageBlueprint.SAWMILL, Direction.EAST);
        var saw = lot.local(1, 1, 2);
        var depot = (DepotBlockEntity) h.getLevel().getBlockEntity(lot.local(1, 1, 3));
        var player = IntegratedKilnGameTests.actor(h, saw);
        player.setGameMode(GameType.SURVIVAL);
        turn(h, player, lot, 2, false);
        h.startSequence()
            .thenWaitUntil(() -> h.assertTrue(Math.abs(((KineticBlockEntity) h.getLevel().getBlockEntity(saw)).getSpeed()) == 32,
                "the saw is not turning at hand speed"))
            .thenExecute(() -> feedSaw(h, saw, new ItemStack(Items.OAK_LOG)))
            .thenWaitUntil(() -> output(h, depot, Items.STRIPPED_OAK_LOG, 1))
            .thenExecute(() -> {
                var stripped = depot.getHeldItem().copy();
                depot.getBehaviour(DepotBehaviour.TYPE).removeHeldItem();
                feedSaw(h, saw, stripped);
            })
            .thenWaitUntil(() -> output(h, depot, Items.OAK_PLANKS, 6))
            .thenExecute(() -> h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(saw).inflate(3)).isEmpty(),
                "saw ejected loose items"))
            .thenSucceed();
    }

    /** The depot only accepts its UP face. Aim just inside the near lip, underneath the blast hood. */
    private static void load(GameTestHelper h, WorkshopLot lot, ServerPlayer player, Item input) {
        var pos = lot.local(1, 1, 2);
        player.setPos(Vec3.atBottomCenterOf(lot.local(1, 1, 0)));
        player.setShiftKeyDown(false);
        var target = Vec3.atBottomCenterOf(pos).relative(lot.forward().getOpposite(), .35).add(0, .8, 0);
        var hit = h.getLevel().clip(new ClipContext(player.getEyePosition(), target, ClipContext.Block.OUTLINE,
            ClipContext.Fluid.NONE, player));
        h.assertTrue(hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos) && hit.getDirection() == Direction.UP,
            "the loading slot does not reach the top of the depot: " + hit);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(input));
        player.gameMode.useItemOn(player, h.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
        h.assertTrue(player.getMainHandItem().isEmpty(), "depot refused the sample");
    }

    @GameTest(template = "works_lot", batch = "starter_workshops", timeoutTicks = 900)
    public static void washHouseTurnsFinesIntoGrainByHand(GameTestHelper h) {
        fanHouse(h, VillageBlueprint.WASH_HOUSE, Direction.NORTH);
    }

    @GameTest(template = "works_lot", batch = "starter_workshops", timeoutTicks = 1200)
    public static void blastHouseCooksGrainAndQualifiesGlassWithoutAnOpenFlame(GameTestHelper h) {
        fanHouse(h, VillageBlueprint.BLAST_HOUSE, Direction.WEST);
    }

    private static void fanHouse(GameTestHelper h, VillageBlueprint plan, Direction facing) {
        var lot = build(h, plan, facing);
        var level = h.getLevel();
        boolean blast = plan == VillageBlueprint.BLAST_HOUSE;
        var fan = (EncasedFanBlockEntity) level.getBlockEntity(lot.local(3, 1, 2));
        var depot = (DepotBlockEntity) level.getBlockEntity(lot.local(1, 1, 2));
        var grain = BuiltInRegistries.ITEM.getOptional(Copperline.id("washed_iron_grain")).orElseThrow();
        var catalyst = lot.local(2, 1, 2);
        var wood = lot.local(-1, 1, 2);
        if (blast) {
            level.setBlockAndUpdate(wood, Blocks.OAK_PLANKS.defaultBlockState());
            var grate = level.getBlockState(catalyst);
            h.assertTrue(grate.is(BlastGrate.block()) && !grate.isRandomlyTicking() && grate.getFluidState().isEmpty(),
                "the grate can tick or exposes a fluid");
        }
        var player = IntegratedKilnGameTests.actor(h, catalyst);
        player.setGameMode(GameType.SURVIVAL);
        load(h, lot, player, blast ? grain : BuiltInRegistries.ITEM.getOptional(Copperline.id("iron_fines")).orElseThrow());
        turn(h, player, lot, 4, true);
        var sequence = h.startSequence()
            .thenWaitUntil(() -> {
                var air = fan.getAirCurrent();
                h.assertTrue(Math.abs(fan.getSpeed()) == 32 && air.pushing
                        && air.getTypeAt(1) == (blast ? AllFanProcessingTypes.BLASTING : AllFanProcessingTypes.SPLASHING)
                        && air.maxDistance <= 2,
                    "fan failed to drive the depot and stop at the wall");
            })
            .thenWaitUntil(() -> output(h, depot, blast ? Items.IRON_NUGGET : grain, blast ? 1 : 2));
        if (blast) sequence
            .thenExecute(() -> {
                depot.getBehaviour(DepotBehaviour.TYPE).removeHeldItem();
                depot.setHeldItem(new ItemStack(Items.SAND));
            })
            .thenWaitUntil(() -> output(h, depot, Items.GLASS, 1))
            .thenExecute(() -> {
                h.assertTrue((depot.getPersistentData().getInt(FanCommission.KEY) & 2) != 0, "glass trial missing");
                level.removeBlock(catalyst, false);
            })
            .thenIdle(35)
            .thenExecute(() -> {
                h.assertTrue(level.isEmptyBlock(catalyst) && level.getBlockState(wood).is(Blocks.OAK_PLANKS),
                    "removing the grate released its contents or damaged neighboring timber");
                for (var pos : BlockPos.betweenClosed(lot.local(-1, 0, 0), lot.local(5, 5, 4))) {
                    h.assertTrue(!level.getBlockState(pos).is(BlockTags.FIRE) && !level.getFluidState(pos).is(FluidTags.LAVA),
                        "open fire or lava at " + pos);
                }
            });
        else sequence.thenExecute(() -> {
            h.assertTrue((depot.getPersistentData().getInt(FanCommission.KEY) & 1) != 0, "water trial missing");
            WashCommissionGameTests.firstChamber(h, lot, player);
            for (var cell : plan.cells(lot.ground().above(), facing))
                h.assertTrue(VillageBlueprint.matches(level, cell), "trough leaked or lost a block at " + cell.pos());
        });
        sequence.thenSucceed();
    }
}
