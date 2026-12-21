package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class NetherCrucibleGameTests {
    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow();
    }

    private static MiningShop.Offer offer(String id) {
        return MiningShop.STOCK.stream()
                .filter(o -> o.id().equals(id))
                .findFirst()
                .orElseThrow();
    }

    private static void placeKindledBurner(net.minecraft.server.level.ServerLevel level, BlockPos pos) {
        var state = AllBlocks.BLAZE_BURNER.getDefaultState()
                .setValue(BlazeBurnerBlock.HEAT_LEVEL, HeatLevel.SMOULDERING);
        level.setBlockAndUpdate(pos, state);
        BlazeBurnerBlock.tryInsert(level.getBlockState(pos), level, pos,
                new ItemStack(Items.LAVA_BUCKET), false, false, false);
    }

    private static void clearHandler(IItemHandler handler) {
        for (int i = 0; i < handler.getSlots(); i++) {
            handler.extractItem(i, 64, false);
        }
    }

    @GameTest(template = "test_room", timeoutTicks = 500)
    public static void crucibleCoresCraftCleanlyAndRefitSwapDrainRemoveAndPackOnCobbleCrucible(GameTestHelper h) {
        var level = h.getLevel();
        Item copperSheet = item("create:copper_sheet");
        Item brassSheet = item("create:brass_sheet");
        Item cinderFlour = item("create:cinder_flour");
        Item alloy = AllItems.ANDESITE_ALLOY.get();

        // 1. Verify shaped crafting recipes for all 3 Crucible Cores
        var deepslateGrid = CraftingInput.of(3, 3, List.of(
                new ItemStack(Items.COBBLED_DEEPSLATE), new ItemStack(copperSheet), new ItemStack(Items.COBBLED_DEEPSLATE),
                new ItemStack(alloy), new ItemStack(Items.IRON_INGOT), new ItemStack(alloy),
                new ItemStack(Items.COBBLED_DEEPSLATE), new ItemStack(copperSheet), new ItemStack(Items.COBBLED_DEEPSLATE)
        ));
        var netherGrid = CraftingInput.of(3, 3, List.of(
                new ItemStack(Items.NETHERRACK), new ItemStack(cinderFlour), new ItemStack(Items.NETHERRACK),
                new ItemStack(copperSheet), new ItemStack(Items.QUARTZ), new ItemStack(copperSheet),
                new ItemStack(Items.NETHERRACK), new ItemStack(cinderFlour), new ItemStack(Items.NETHERRACK)
        ));
        var obsidianGrid = CraftingInput.of(3, 3, List.of(
                new ItemStack(Items.OBSIDIAN), new ItemStack(brassSheet), new ItemStack(Items.OBSIDIAN),
                new ItemStack(alloy), new ItemStack(Items.DIAMOND), new ItemStack(alloy),
                new ItemStack(Items.OBSIDIAN), new ItemStack(brassSheet), new ItemStack(Items.OBSIDIAN)
        ));
        var dsMatch = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, deepslateGrid, level);
        var ntMatch = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, netherGrid, level);
        var obMatch = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, obsidianGrid, level);
        h.assertTrue(dsMatch.size() == 1 && dsMatch.getFirst().value().assemble(deepslateGrid, level.registryAccess()).is(FirstLavaContent.DEEPSLATE_CORE.get()),
                "deepslate_crucible_core recipe mismatch");
        h.assertTrue(ntMatch.size() == 1 && ntMatch.getFirst().value().assemble(netherGrid, level.registryAccess()).is(FirstLavaContent.NETHER_CORE.get()),
                "nether_crucible_core recipe mismatch");
        h.assertTrue(obMatch.size() == 1 && obMatch.getFirst().value().assemble(obsidianGrid, level.registryAccess()).is(FirstLavaContent.OBSIDIAN_CORE.get()),
                "obsidian_crucible_core recipe mismatch");

        // 2. Drive a Cobble Crucible at 128 RPM, fit Deepslate -> Nether -> Obsidian cores, pack/relocate, and front-crouch remove.
        var at = h.absolutePos(new BlockPos(3, 4, 3));
        var moveTarget = at.east(3);
        level.setBlockAndUpdate(at, FirstLavaContent.COBBLE_CRUCIBLE.get().defaultBlockState()
                .setValue(CobbleCrucibleBlock.FACING, Direction.NORTH));
        RollCrusherGameTests.motor(level, at.west(), Direction.EAST, 128);
        var crucible = (CobbleCrucibleEntity) level.getBlockEntity(at);

        var p = IntegratedKilnGameTests.actor(h, at);
        p.setShiftKeyDown(false);
        p.setPos(at.getX() + 0.5, at.getY(), at.getZ() - 1.2);
        p.giveExperiencePoints(600);

        h.assertTrue(!offer("netherrack").unlocked(p)
                && !offer("obsidian").unlocked(p)
                && !offer("deepslate_core").unlocked(p)
                && !offer("nether_core").unlocked(p)
                && !offer("obsidian_core").unlocked(p),
                "crucible core shop parcels unlocked prematurely");

        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(crucible.countProduct(Items.COBBLESTONE) >= 2,
                        "waiting for bare crucible to drill 2 cobblestone"))
                .thenExecute(() -> {
                    long marksBefore = BuilderSkill.marks(p);
                    p.setShiftKeyDown(false);
                    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FirstLavaContent.DEEPSLATE_CORE.get()));
                    p.gameMode.useItemOn(p, level, p.getMainHandItem(), InteractionHand.MAIN_HAND,
                            new BlockHitResult(Vec3.atCenterOf(at), Direction.NORTH, at, false));
                    h.assertTrue(p.getMainHandItem().isEmpty()
                            && crucible.installedCore() == CrucibleCore.DEEPSLATE
                            && level.getBlockState(at).getValue(CobbleCrucibleBlock.CORE) == CrucibleCore.DEEPSLATE,
                            "fitting Deepslate Crucible Core failed");
                    h.assertTrue(Copperline.has(p, FirstLavaContent.FITTED_CRUCIBLE_CORE)
                            && BuilderSkill.marks(p) >= marksBefore + 26,
                            "fitting first core did not award quarry/fitted_crucible_core + BuilderSkill marks");
                    h.assertTrue(offer("netherrack").unlocked(p)
                            && offer("obsidian").unlocked(p)
                            && offer("deepslate_core").unlocked(p)
                            && offer("nether_core").unlocked(p)
                            && !offer("obsidian_core").unlocked(p),
                            "shop unlock state wrong after fitting first Crucible Core");
                    ItemStack firedPellet = new ItemStack(item("coppermine:fired_carbon_pellet"));
                    p.getInventory().add(firedPellet.copy());
                    net.minecraft.advancements.CriteriaTriggers.INVENTORY_CHANGED.trigger(p, p.getInventory(), firedPellet);
                    h.assertTrue(offer("obsidian_core").unlocked(p),
                            "obsidian_core did not unlock after firing carbon pellet + fitting core");

                    // Attach a Barrel below -> older Cobblestone must drain first while Cobbled Deepslate drills cleanly!
                    level.setBlockAndUpdate(at.below(), Blocks.BARREL.defaultBlockState());
                })
                .thenWaitUntil(() -> {
                    var bin = (Container) level.getBlockEntity(at.below());
                    h.assertTrue(bin != null
                            && bin.countItem(Items.COBBLESTONE) >= 2
                            && bin.countItem(Items.COBBLED_DEEPSLATE) >= 1,
                            "Deepslate core did not drain older cobblestone and deliver cobbled deepslate");
                })
                .thenExecute(() -> {
                    // Swap directly to Nether Crucible Core -> Deepslate Core returns to player's hand!
                    p.setShiftKeyDown(false);
                    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FirstLavaContent.NETHER_CORE.get()));
                    p.gameMode.useItemOn(p, level, p.getMainHandItem(), InteractionHand.MAIN_HAND,
                            new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
                    h.assertTrue(p.getMainHandItem().is(FirstLavaContent.DEEPSLATE_CORE.get())
                            && crucible.installedCore() == CrucibleCore.NETHER
                            && level.getBlockState(at).getValue(CobbleCrucibleBlock.CORE) == CrucibleCore.NETHER,
                            "direct swap to Nether Crucible Core did not return Deepslate Core");
                })
                .thenWaitUntil(() -> {
                    var bin = (Container) level.getBlockEntity(at.below());
                    h.assertTrue(bin != null && bin.countItem(Items.NETHERRACK) >= 2,
                            "Nether Crucible Core did not drill Netherrack into barrel below");
                })
                .thenExecute(() -> {
                    // Remove bottom barrel, swap to Obsidian Crucible Core, wait for 1 Obsidian inside, then mine & relocate!
                    level.removeBlock(at.below(), false);
                    p.setShiftKeyDown(false);
                    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FirstLavaContent.OBSIDIAN_CORE.get()));
                    p.gameMode.useItemOn(p, level, p.getMainHandItem(), InteractionHand.MAIN_HAND,
                            new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
                    h.assertTrue(p.getMainHandItem().is(FirstLavaContent.NETHER_CORE.get())
                            && crucible.installedCore() == CrucibleCore.OBSIDIAN,
                            "direct swap to Obsidian Crucible Core failed");
                })
                .thenWaitUntil(() -> h.assertTrue(crucible.countProduct(Items.OBSIDIAN) >= 1,
                        "Obsidian Crucible Core did not drill Obsidian"))
                .thenExecute(() -> {
                    int obsidianBefore = crucible.countProduct(Items.OBSIDIAN);
                    p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                    h.assertTrue(p.gameMode.destroyBlock(at), "survival break of upgraded Cobble Crucible failed");
                    var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(1.5));
                    h.assertTrue(drops.size() == 1, "upgraded Cobble Crucible dropped multiple stacks: " + drops);
                    ItemStack packed = drops.getFirst().getItem().copy();
                    drops.getFirst().discard();

                    level.setBlockAndUpdate(moveTarget.below(), Blocks.STONE.defaultBlockState());
                    p.setShiftKeyDown(false);
                    p.setPos(moveTarget.getX() + 0.5, moveTarget.getY(), moveTarget.getZ() + 1.4);
                    p.setYRot(180f); // player faces NORTH -> placed block FACING = SOUTH
                    p.setItemInHand(InteractionHand.MAIN_HAND, packed);
                    p.gameMode.useItemOn(p, level, p.getMainHandItem(), InteractionHand.MAIN_HAND,
                            new BlockHitResult(Vec3.atCenterOf(moveTarget.below()).add(0, 0.5, 0), Direction.UP, moveTarget.below(), false));

                    var restored = (CobbleCrucibleEntity) level.getBlockEntity(moveTarget);
                    h.assertTrue(restored != null
                            && restored.installedCore() == CrucibleCore.OBSIDIAN
                            && level.getBlockState(moveTarget).getValue(CobbleCrucibleBlock.CORE) == CrucibleCore.OBSIDIAN
                            && restored.countProduct(Items.OBSIDIAN) == obsidianBefore,
                            "relocated Cobble Crucible did not preserve Obsidian Core + stored Obsidian");

                    // Crouch-use front face with empty hands to remove the Obsidian Core cleanly!
                    Direction front = level.getBlockState(moveTarget).getValue(CobbleCrucibleBlock.FACING);
                    p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                    p.setShiftKeyDown(true);
                    p.gameMode.useItemOn(p, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                            new BlockHitResult(Vec3.atCenterOf(moveTarget), front, moveTarget, false));
                    h.assertTrue(p.getMainHandItem().is(FirstLavaContent.OBSIDIAN_CORE.get())
                            && restored.installedCore() == CrucibleCore.NONE
                            && level.getBlockState(moveTarget).getValue(CobbleCrucibleBlock.CORE) == CrucibleCore.NONE,
                            "front crouch-use did not remove Obsidian Crucible Core");
                })
                .thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 550)
    public static void basinSynthesizesObsidianMagmaNetherrackAndNetherResources(GameTestHelper h) {
        var level = h.getLevel();
        Item redstoneGrit = item("coppermine:redstone_grit");
        Item coalDust = item("coppermine:coal_dust");
        Item luminousGrit = item("coppermine:luminous_grit");
        Item cinderFlour = item("create:cinder_flour");

        // Rig 1: Press Basin at (2, 2, 3) -> strictly inside 8x7x8 test_room
        BlockPos pressBasinPos = h.absolutePos(new BlockPos(2, 2, 3));
        BlockPos pressPos = pressBasinPos.above(2);
        level.setBlockAndUpdate(pressBasinPos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pressBasinPos, AllBlocks.BASIN.getDefaultState());
        level.setBlockAndUpdate(pressPos, AllBlocks.MECHANICAL_PRESS.getDefaultState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        RollCrusherGameTests.motor(level, pressPos.west(), Direction.EAST, 128);
        var pressBasin = (BasinBlockEntity) level.getBlockEntity(pressBasinPos);
        var press = (com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity) level.getBlockEntity(pressPos);
        IItemHandler pressIn = pressBasin.getInputInventory();
        IItemHandler pressOut = pressBasin.getOutputInventory();
        var pressFluids = level.getCapability(Capabilities.FluidHandler.BLOCK, pressBasinPos, Direction.UP);
        h.assertTrue(pressFluids != null, "missing Basin fluid capability");

        // Rig 2: Heated Mixer Basin at (5, 2, 3) -> cog at (6, 4, 3), motor at (6, 5, 3), strictly inside 8x7x8 test_room!
        BlockPos mixBasinPos = h.absolutePos(new BlockPos(5, 2, 3));
        BlockPos mixerPos = mixBasinPos.above(2);
        placeKindledBurner(level, mixBasinPos.below());
        level.setBlockAndUpdate(mixBasinPos, AllBlocks.BASIN.getDefaultState());
        level.setBlockAndUpdate(mixerPos, AllBlocks.MECHANICAL_MIXER.getDefaultState());
        level.setBlockAndUpdate(mixerPos.east(), AllBlocks.COGWHEEL.getDefaultState()
                .setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        RollCrusherGameTests.motor(level, mixerPos.east().above(), Direction.DOWN, 128);
        var mixBasin = (BasinBlockEntity) level.getBlockEntity(mixBasinPos);
        var mixer = (com.simibubi.create.content.kinetics.mixer.MechanicalMixerBlockEntity) level.getBlockEntity(mixerPos);
        IItemHandler mixIn = mixBasin.getInputInventory();
        IItemHandler mixOut = mixBasin.getOutputInventory();

        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(
                        Math.abs(press.getSpeed()) == 128 && Math.abs(mixer.getSpeed()) == 128,
                        "waiting for Press and Mixer kinetic drives to reach 128 RPM"))
                .thenExecute(() -> {
                    // Start batch 1 on both basins simultaneously:
                    // Press: 1000 mB Lava + 1000 mB Water -> 1 Obsidian
                    h.assertTrue(pressFluids.fill(new FluidStack(Fluids.LAVA, 1000), FluidAction.EXECUTE) == 1000
                            && pressFluids.fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE) == 1000,
                            "Basin failed to accept 1000 mB Lava + 1000 mB Water");
                    // Mixer: 2 Sand + 2 Cinder Flour + 1 Coal Dust -> 2 Soul Sand
                    ItemHandlerHelper.insertItemStacked(mixIn, new ItemStack(Items.SAND, 2), false);
                    ItemHandlerHelper.insertItemStacked(mixIn, new ItemStack(cinderFlour, 2), false);
                    ItemHandlerHelper.insertItemStacked(mixIn, new ItemStack(coalDust, 1), false);
                })
                .thenWaitUntil(() -> h.assertTrue(
                        MillingGradeGameTests.count(pressOut).getOrDefault(Items.OBSIDIAN, 0) == 1
                                && MillingGradeGameTests.count(mixOut).getOrDefault(Items.SOUL_SAND, 0) == 2,
                        "waiting for Basin Obsidian + Soul Sand: press=" + MillingGradeGameTests.count(pressOut)
                                + " mix=" + MillingGradeGameTests.count(mixOut)))
                .thenExecute(() -> {
                    clearHandler(pressOut);
                    clearHandler(mixOut);

                    // Batch 2:
                    // Press (unheated): 4 Cobblestone + 1 Redstone Grit + 250 mB Lava -> 4 Netherrack
                    ItemHandlerHelper.insertItemStacked(pressIn, new ItemStack(Items.COBBLESTONE, 4), false);
                    ItemHandlerHelper.insertItemStacked(pressIn, new ItemStack(redstoneGrit, 1), false);
                    h.assertTrue(pressFluids.fill(new FluidStack(Fluids.LAVA, 250), FluidAction.EXECUTE) == 250,
                            "Basin failed to accept 250 mB Lava for Netherrack");

                    // Mixer (heated): 2 Cinder Flour + 1 Luminous Grit + 1 Coal Dust -> 1 Blaze Powder
                    ItemHandlerHelper.insertItemStacked(mixIn, new ItemStack(cinderFlour, 2), false);
                    ItemHandlerHelper.insertItemStacked(mixIn, new ItemStack(luminousGrit, 1), false);
                    ItemHandlerHelper.insertItemStacked(mixIn, new ItemStack(coalDust, 1), false);
                })
                .thenWaitUntil(() -> h.assertTrue(
                        MillingGradeGameTests.count(pressOut).getOrDefault(Items.NETHERRACK, 0) == 4
                                && MillingGradeGameTests.count(mixOut).getOrDefault(Items.BLAZE_POWDER, 0) == 1,
                        "waiting for lava-compacted Netherrack + heated Blaze Powder"))
                .thenExecute(() -> {
                    clearHandler(pressOut);
                    clearHandler(mixOut);

                    // Heat the Press Basin with KINDLED heat for zero-lava Netherrack, Magma Block, and Blaze Rod!
                    placeKindledBurner(level, pressBasinPos.below());

                    // Batch 3:
                    // Press (heated): 2 Cobblestone + 1 Redstone Grit + 1 Coal Dust -> 2 Netherrack
                    ItemHandlerHelper.insertItemStacked(pressIn, new ItemStack(Items.COBBLESTONE, 2), false);
                    ItemHandlerHelper.insertItemStacked(pressIn, new ItemStack(redstoneGrit, 1), false);
                    ItemHandlerHelper.insertItemStacked(pressIn, new ItemStack(coalDust, 1), false);

                    // Mixer (heated): 1 Soul Sand + 2 Cinder Flour + 1 Red Mushroom -> 1 Nether Wart
                    ItemHandlerHelper.insertItemStacked(mixIn, new ItemStack(Items.SOUL_SAND, 1), false);
                    ItemHandlerHelper.insertItemStacked(mixIn, new ItemStack(cinderFlour, 2), false);
                    ItemHandlerHelper.insertItemStacked(mixIn, new ItemStack(Items.RED_MUSHROOM, 1), false);
                })
                .thenWaitUntil(() -> h.assertTrue(
                        MillingGradeGameTests.count(pressOut).getOrDefault(Items.NETHERRACK, 0) == 2
                                && MillingGradeGameTests.count(mixOut).getOrDefault(Items.NETHER_WART, 0) == 1,
                        "waiting for heated Netherrack + Nether Wart"))
                .thenExecute(() -> {
                    clearHandler(pressOut);
                    clearHandler(mixOut);

                    // Batch 4 (Press heated): 4 Cobblestone + 1 Coal Dust -> 1 Magma Block
                    ItemHandlerHelper.insertItemStacked(pressIn, new ItemStack(Items.COBBLESTONE, 4), false);
                    ItemHandlerHelper.insertItemStacked(pressIn, new ItemStack(coalDust, 1), false);
                })
                .thenWaitUntil(() -> h.assertTrue(
                        MillingGradeGameTests.count(pressOut).getOrDefault(Items.MAGMA_BLOCK, 0) == 1,
                        "waiting for heated Magma Block"))
                .thenExecute(() -> {
                    clearHandler(pressOut);

                    // Batch 5 (Press heated): 4 Blaze Powder + 1 Cinder Flour -> 1 Blaze Rod
                    ItemHandlerHelper.insertItemStacked(pressIn, new ItemStack(Items.BLAZE_POWDER, 4), false);
                    ItemHandlerHelper.insertItemStacked(pressIn, new ItemStack(cinderFlour, 1), false);
                })
                .thenWaitUntil(() -> h.assertTrue(
                        MillingGradeGameTests.count(pressOut).getOrDefault(Items.BLAZE_ROD, 0) == 1,
                        "waiting for heated Blaze Rod"))
                .thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 550)
    public static void millingAndCrushingNetherrackAndObsidianProduceQuartzCinderAndPowder(GameTestHelper h) {
        var level = h.getLevel();
        Item cinderFlour = item("create:cinder_flour");
        Item powderedObsidian = item("create:powdered_obsidian");
        Item quartzChips = item("coppermine:quartz_chips");

        // 1. Powered Create Millstone at (1, 3, 4) driven by vertical Cogwheel at 128 RPM
        BlockPos millPos = h.absolutePos(new BlockPos(1, 3, 4));
        level.setBlockAndUpdate(millPos, AllBlocks.MILLSTONE.getDefaultState());
        level.setBlockAndUpdate(millPos.east(), AllBlocks.COGWHEEL.getDefaultState()
                .setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        RollCrusherGameTests.motor(level, millPos.east().above(), Direction.DOWN, 128);
        IItemHandler millTop = level.getCapability(Capabilities.ItemHandler.BLOCK, millPos, Direction.UP);
        IItemHandler millOut = level.getCapability(Capabilities.ItemHandler.BLOCK, millPos, Direction.DOWN);
        h.assertTrue(millTop != null && millOut != null, "missing Millstone item handlers");

        // 2. Integrated Paired Roll Crusher at (5, 3, 4) driven at 128 RPM
        var crusher = RollCrusherGameTests.kit(h, h.absolutePos(new BlockPos(5, 3, 4)), Direction.NORTH);
        crusher.inward(128);

        // Feed 16 Netherrack into both Millstone and Paired Roll Crusher
        h.assertTrue(millTop.insertItem(0, new ItemStack(Items.NETHERRACK, 16), false).isEmpty(),
                "Millstone rejected Netherrack");
        h.assertTrue(crusher.in().insertItem(0, new ItemStack(Items.NETHERRACK, 16), false).isEmpty(),
                "Paired Roll Crusher rejected Netherrack");

        int[] milledCinder = {0}, milledChips = {0};
        int[] crushedCinder = {0}, crushedChips = {0};

        h.startSequence()
                .thenWaitUntil(() -> {
                    for (int i = 0; i < millOut.getSlots(); i++) {
                        ItemStack s = millOut.extractItem(i, 64, false);
                        if (s.is(cinderFlour)) milledCinder[0] += s.getCount();
                        if (s.is(quartzChips)) milledChips[0] += s.getCount();
                    }
                    for (int i = 0; i < crusher.out().getSlots(); i++) {
                        ItemStack s = crusher.out().extractItem(i, 64, false);
                        if (s.is(cinderFlour)) crushedCinder[0] += s.getCount();
                        if (s.is(quartzChips)) crushedChips[0] += s.getCount();
                    }
                    h.assertTrue(milledCinder[0] == 16
                            && crushedCinder[0] >= 16
                            && crushedChips[0] == 32,
                            "waiting for Netherrack mill/crush outputs: millCinder=" + milledCinder[0]
                                    + " crushCinder=" + crushedCinder[0] + " crushChips=" + crushedChips[0]);
                })
                .thenExecute(() -> {
                    // Also verify Millstone grinds 1 Obsidian -> Powdered Obsidian!
                    h.assertTrue(millTop.insertItem(0, new ItemStack(Items.OBSIDIAN, 1), false).isEmpty(),
                            "Millstone rejected Obsidian");
                })
                .thenWaitUntil(() -> {
                    int powder = 0;
                    for (int i = 0; i < millOut.getSlots(); i++) {
                        ItemStack s = millOut.extractItem(i, 64, false);
                        if (s.is(powderedObsidian)) powder += s.getCount();
                    }
                    h.assertTrue(powder >= 1, "Millstone did not mill Obsidian into Powdered Obsidian");
                })
                .thenSucceed();
    }
}
