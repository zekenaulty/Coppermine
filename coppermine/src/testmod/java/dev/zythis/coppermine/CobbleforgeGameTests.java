package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.drill.DrillMovementBehaviour;
import dev.ftb.mods.ftbultimine.FTBUltimine;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.zythis.coppermine.CobbleforgeEntity.Track.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class CobbleforgeGameTests {
    @GameTest(template = "test_room", batch = "cobbleforge", timeoutTicks = 20)
    public static void drillFreeRecipeReturnsBothBuckets(GameTestHelper h) {
        var level = h.getLevel();
        for (var middle : List.of(Items.HOPPER, AllBlocks.CHUTE.asItem())) {
            var grid = CraftingInput.of(3, 2, List.of(
                    new ItemStack(Items.WATER_BUCKET), new ItemStack(middle), new ItemStack(Items.LAVA_BUCKET),
                    ItemStack.EMPTY, new ItemStack(Items.BARREL), ItemStack.EMPTY));
            var matches = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, grid, level);
            h.assertTrue(matches.size() == 1 && matches.getFirst().id().equals(Copperline.id("cobbleforge")),
                    "missing or ambiguous drill-free recipe for " + middle);
            var recipe = matches.getFirst().value();
            var result = recipe.assemble(grid, level.registryAccess());
            h.assertTrue(result.is(StartContent.COBBLEFORGE_ITEM.get()) && result.getCount() == 1, "wrong product");
            var left = recipe.getRemainingItems(grid);
            h.assertTrue(left.stream().filter(s -> s.is(Items.BUCKET) && s.getCount() == 1).count() == 2,
                    "missing bucket remainders " + left);
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "cobbleforge", timeoutTicks = 20)
    public static void everyStrokePaysOnceAndTheRayNeverReachesTheBackingBlock(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        var face = StartContent.COBBLEFORGE.get().defaultBlockState();
        level.setBlockAndUpdate(pos.north(), Blocks.STONE.defaultBlockState());
        var p = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), "ForgeMiner"));
        p.setPos(Vec3.atBottomCenterOf(pos.south(2)));
        p.setShiftKeyDown(false);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(StartContent.COBBLEFORGE_ITEM.get()));
        p.gameMode.useItemOn(p, level, p.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos.north()).relative(Direction.SOUTH, .5), Direction.SOUTH, pos.north(), false));
        h.assertTrue(level.getBlockState(pos) == face && !MiningSkill.isPlaced(level, pos), "placed face lost its first stroke");
        h.assertTrue(face.is(FTBUltimine.EXCLUDED_BLOCKS), "area mining can start on a renewable face");
        var ray = new ClipContext(p.getEyePosition(), Vec3.atCenterOf(pos.north()), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p);
        var box = new AABB(pos).inflate(1);
        p.setGameMode(GameType.ADVENTURE);
        h.assertTrue(!p.gameMode.destroyBlock(pos) && level.getBlockState(pos) == face
                && ((CobbleforgeEntity) level.getBlockEntity(pos)).xp(FORGING) == 0, "protected cut earned work");
        p.setGameMode(GameType.SURVIVAL);
        var pick = new ItemStack(Items.STONE_PICKAXE);
        p.setItemInHand(InteractionHand.MAIN_HAND, pick);
        for (int i = 1; i <= 31; i++) {
            h.assertTrue(level.clip(ray).getBlockPos().equals(pos) && p.gameMode.destroyBlock(pos), "lost target at " + i);
            h.assertTrue(level.getBlockState(pos) == face && level.getBlockState(pos.north()).is(Blocks.STONE)
                    && level.clip(ray).getBlockPos().equals(pos), "mined through the face at " + i);
            var drops = level.getEntitiesOfClass(ItemEntity.class, box);
            h.assertTrue(drops.size() == 1 && drops.getFirst().getItem().is(Items.COBBLESTONE)
                    && drops.getFirst().getItem().getCount() == 1 && !drops.getFirst().getBoundingBox().intersects(new AABB(pos)),
                    "wrong, duplicate or trapped drop at " + i + ": " + drops);
            drops.getFirst().discard();
            h.assertTrue(pick.getDamageValue() == i && MiningSkill.marks(p) == i, "wrong wear or mining marks at " + i);
        }
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        p.gameMode.destroyBlock(pos);
        h.assertTrue(level.getBlockState(pos) == face && level.getEntitiesOfClass(ItemEntity.class, box).isEmpty()
                && MiningSkill.marks(p) == 31, "wrong tool paid out or removed the forge");
        var tool = OmniToolGameTests.fresh();
        p.setItemInHand(InteractionHand.MAIN_HAND, tool);
        p.setShiftKeyDown(true);
        h.assertTrue(p.gameMode.destroyBlock(pos) && OmniTool.experience(tool).get(OmniTool.Function.MINING) == 1
                && level.getBlockState(pos) == face, "crouch-mining should still train the Omni-Tool");
        var forge = (CobbleforgeEntity) level.getBlockEntity(pos);
        h.assertTrue(forge.xp(FORGING) == 32 && forge.xp(HONING) == 1 && forge.xp(SCREENING) == 0
                && forge.xp(FLYWHEEL) == 0 && BuilderSkill.placementValue(face) == 0, "mixed up skill tracks");
        var earned = level.getEntitiesOfClass(ItemEntity.class, box);
        h.assertTrue(earned.size() == 2 && earned.stream().anyMatch(e -> e.getItem().is(Items.GRAVEL)),
                "level one should add gravel to the cobble");
        p.gameMode.useItemOn(p, level, tool, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.SOUTH, pos, false));
        h.assertTrue(level.isEmptyBlock(pos) && p.getInventory().countItem(StartContent.COBBLEFORGE_ITEM.get()) == 1,
                "deliberate pickup must return exactly one forge");
        int slot = -1;
        // A trained block has components, so locate the actual packed stack rather than a fresh item.
        for (int i = 0; i < p.getInventory().getContainerSize(); i++)
            if (p.getInventory().getItem(i).is(StartContent.COBBLEFORGE_ITEM.get())) slot = i;
        p.setShiftKeyDown(false);
        p.setItemInHand(InteractionHand.MAIN_HAND, p.getInventory().removeItemNoUpdate(slot));
        p.gameMode.useItemOn(p, level, p.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos.north()).relative(Direction.SOUTH, .5), Direction.SOUTH, pos.north(), false));
        var moved = (CobbleforgeEntity) level.getBlockEntity(pos);
        h.assertTrue(moved != null && moved != forge && moved.xp(FORGING) == 32 && moved.xp(HONING) == 1,
                "pickup/replacement reset the forge");
        p.setGameMode(GameType.CREATIVE);
        h.assertTrue(p.gameMode.destroyBlock(pos) && level.isEmptyBlock(pos), "creative removal failed");
        p.discard();
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "cobbleforge", timeoutTicks = 60)
    public static void instantOmniCutsAdvanceEachLedgerOnceAndPersistThroughSave(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        var face = StartContent.COBBLEFORGE.get().defaultBlockState();
        level.setBlockAndUpdate(pos, face);
        var forge = (CobbleforgeEntity) level.getBlockEntity(pos);
        var p = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), "FastMiner"));
        p.setPos(Vec3.atBottomCenterOf(pos.south(2)));
        var tool = OmniToolGameTests.withXp(OmniToolGameTests.fresh(), OmniTool.Function.MINING, OmniTool.LEVELS[20]);
        tool.enchant(level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.EFFICIENCY), 8);
        p.setItemInHand(InteractionHand.MAIN_HAND, tool);
        p.doTick();
        p.setOnGround(true);
        h.assertTrue(face.getDestroyProgress(p, level, pos) >= 1, "test tool was not instant");
        int startXp = -1;
        var box = new AABB(pos).inflate(1);
        for (int i = 1; i <= 224; i++) {
            if (i == 224) startXp = p.totalExperience;
            h.assertTrue(p.gameMode.destroyBlock(pos) && level.getBlockEntity(pos) == forge, "replaced the face at " + i);
            var drops = level.getEntitiesOfClass(ItemEntity.class, box);
            h.assertTrue(drops.stream().filter(e -> e.getItem().is(Items.COBBLESTONE)).count() == 1, "lost base cobble at " + i);
            if (i == 96) h.assertTrue(drops.stream().anyMatch(e -> e.getItem().is(Items.SAND)), "no sand at level two");
            drops.forEach(ItemEntity::discard);
        }
        h.assertTrue(p.totalExperience == startXp + 1 && MiningSkill.marks(p) == 224, "XP pulse duplicated mining skill");
        h.assertTrue(OmniTool.experience(tool).get(OmniTool.Function.MINING) >= OmniTool.LEVELS[20] + 224 + 12,
                "Honing bonus missed the held tool");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(StartContent.STONE_HAMMER.get()));
        for (int i = 1; i <= 36; i++) {
            p.gameMode.destroyBlock(pos);
            var drops = level.getEntitiesOfClass(ItemEntity.class, box);
            h.assertTrue(drops.stream().anyMatch(e -> e.getItem().is(Items.GRAVEL)), "hammer lost gravel");
            if (i == 36) h.assertTrue(drops.stream().anyMatch(e -> e.getItem().is(Items.SAND)), "no screened sand");
            drops.forEach(ItemEntity::discard);
        }
        var copy = new CobbleforgeEntity(pos, face);
        copy.loadWithComponents(forge.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
        h.assertTrue(copy.xp(FORGING) == 260 && copy.xp(HONING) == 224 && copy.xp(SCREENING) == 36
                && copy.xp(FLYWHEEL) == 0 && MiningSkill.marks(p) == 224, "wrong restored counters or extra marks");
        p.discard();
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "cobbleforge", timeoutTicks = 20)
    public static void gatheringCollectsForgeBonusesAlongsideTheBaseDrop(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        level.setBlockAndUpdate(pos, StartContent.COBBLEFORGE.get().defaultBlockState());
        var p = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), "GatherMiner"));
        p.setPos(Vec3.atBottomCenterOf(pos.south(2)));
        var tool = OmniTool.treat(OmniToolGameTests.fresh(), OmniTreatment.Treatment.GATHERING);
        p.setItemInHand(InteractionHand.MAIN_HAND, tool);
        for (int i = 0; i < 32; i++) p.gameMode.destroyBlock(pos);
        h.assertTrue(p.getInventory().countItem(Items.COBBLESTONE) == 32 && p.getInventory().countItem(Items.GRAVEL) == 1
                && level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2)).isEmpty(),
                "Gathering missed or duplicated a forge drop");
        p.discard();
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "cobbleforge", timeoutTicks = 500)
    public static void poweredDrillKeepsMiningAndRecoversFromAFullHopper(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(4, 3, 4));
        var face = StartContent.COBBLEFORGE.get().defaultBlockState();
        level.setBlockAndUpdate(pos, face);
        level.setBlockAndUpdate(pos.below(), Blocks.HOPPER.defaultBlockState());
        var hopper = (Container) level.getBlockEntity(pos.below());
        level.setBlockAndUpdate(pos.west(), AllBlocks.MECHANICAL_DRILL.getDefaultState()
                .setValue(BlockStateProperties.FACING, Direction.EAST));
        OreAssayMachineGameTests.motor(level, pos.west(2), Direction.EAST).generatedSpeed.setValue(256);
        var forge = (CobbleforgeEntity) level.getBlockEntity(pos);
        var moving = new DrillMovementBehaviour();
        h.assertTrue(!moving.canBreak(level, pos, face) && moving.canBreak(level, pos, Blocks.COBBLESTONE.defaultBlockState()),
                "a moving drill must stop only at the permanent face");
        var box = new AABB(pos).inflate(2);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(hopper.countItem(Items.COBBLESTONE) == 4, "waiting for four powered cuts"))
            .thenExecute(() -> {
                h.assertTrue(level.getBlockState(pos) == face, "drill consumed the forge");
                for (int i = 0; i < hopper.getContainerSize(); i++) hopper.setItem(i, new ItemStack(Items.STONE, 64));
            }).thenIdle(80).thenExecute(() -> {
                h.assertTrue(forge.xp(FLYWHEEL) == 4 && hopper.countItem(Items.STONE) == 320 && level.getEntitiesOfClass(ItemEntity.class, box).isEmpty(),
                        "blocked collector spilled items or replaced contents");
                hopper.removeItemNoUpdate(0);
            }).thenWaitUntil(() -> h.assertTrue(hopper.countItem(Items.COBBLESTONE) == 2, "drill failed to resume"))
            .thenExecute(() -> {
                h.assertTrue(level.getBlockState(pos) == face, "drill opened a hole");
                level.removeBlock(pos.west(2), false);
            }).thenIdle(60).thenExecute(() -> h.assertTrue(hopper.countItem(Items.COBBLESTONE) == 2, "unpowered output"))
            .thenSucceed();
    }

    @GameTest(template = "test_room", batch = "cobbleforge", timeoutTicks = 100)
    public static void aCreateChuteTakesTheCutWithoutAWorldDrop(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 4, 3));
        var face = StartContent.COBBLEFORGE.get().defaultBlockState();
        level.setBlockAndUpdate(pos.below(2), Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(pos.below(), AllBlocks.CHUTE.getDefaultState());
        level.setBlockAndUpdate(pos, face);
        var barrel = (Container) level.getBlockEntity(pos.below(2));
        h.startSequence().thenIdle(5).thenExecute(() -> CobbleforgeBlock.drill(level, pos, face))
            .thenWaitUntil(() -> h.assertTrue(barrel.countItem(Items.COBBLESTONE) == 1,
                    "Create chute did not take the cut"))
            .thenExecute(() -> h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2)).isEmpty(),
                    "chute output also spilled into the world")).thenSucceed();
    }

    @GameTest(template = "test_room", batch = "cobbleforge", timeoutTicks = 20)
    public static void uncollectedDrillOutputIsBounded(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        var face = StartContent.COBBLEFORGE.get().defaultBlockState();
        level.setBlockAndUpdate(pos, face);
        for (int i = 0; i < 128; i++) CobbleforgeBlock.drill(level, pos, face);
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2));
        var forge = (CobbleforgeEntity) level.getBlockEntity(pos);
        h.assertTrue(drops.size() == 1 && drops.getFirst().getItem().is(Items.COBBLESTONE)
                && drops.getFirst().getItem().getCount() == 64 && forge.xp(FLYWHEEL) == 62
                && forge.xp(FORGING) == 0, "wrong Flywheel progress or unbounded drill pile " + drops.size());
        h.succeed();
    }
}
