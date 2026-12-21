package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.stress.BlockStressValues;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class AssemblyGolemGameTests {
    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow();
    }

    private static MiningShop.Offer shopOffer() {
        return MiningShop.STOCK.stream()
                .filter(o -> o.id().equals("assembly_golem"))
                .findFirst()
                .orElseThrow();
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void recipeCraftsAtProjectTableAwardsMilestoneUnlocksShopAndChecksStress(GameTestHelper h) {
        var level = h.getLevel();
        Item brassSheet = item("create:brass_sheet");
        Item electronTube = item("create:electron_tube");
        Item cogwheel = AllBlocks.COGWHEEL.asItem();
        Item mechanicalArm = item("create:mechanical_arm");
        Item deployer = item("create:deployer");
        Item brassCasing = AllBlocks.BRASS_CASING.asItem();
        Item shaft = AllBlocks.SHAFT.asItem();

        var grid = CraftingInput.of(3, 3, List.of(
                new ItemStack(brassSheet), new ItemStack(electronTube), new ItemStack(brassSheet),
                new ItemStack(cogwheel), new ItemStack(mechanicalArm), new ItemStack(deployer),
                new ItemStack(cogwheel), new ItemStack(brassCasing), new ItemStack(shaft)
        ));
        var found = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, grid, level);
        h.assertTrue(found.size() == 1 && found.getFirst().id().equals(Copperline.id("mechanical_assembly_golem")),
                "expected unique mechanical_assembly_golem recipe, got " + found);
        var assembled = found.getFirst().value().assemble(grid, level.registryAccess());
        h.assertTrue(assembled.is(GolemContent.ASSEMBLY_GOLEM_ITEM.get()) && assembled.getCount() == 1,
                "wrong crafted output: " + assembled);

        var tablePos = h.absolutePos(new BlockPos(3, 2, 3));
        level.setBlockAndUpdate(tablePos, ProjectTableContent.BLOCK.get().defaultBlockState());
        var table = (ProjectTableEntity) level.getBlockEntity(tablePos);
        var p = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), "Clockmaker"));
        p.setShiftKeyDown(false);
        p.setPos(tablePos.getX() + 0.5, tablePos.getY(), tablePos.getZ() + 1.4);
        p.giveExperiencePoints(500);

        var offer = shopOffer();
        h.assertTrue(MiningShop.buy(p, offer) == 0, "shop sold Assembly Golem before first craft");

        Item[] parts = {
                brassSheet, electronTube, brassSheet,
                cogwheel, mechanicalArm, deployer,
                cogwheel, brassCasing, shaft
        };
        for (int i = 0; i < 9; i++) table.setItem(i, new ItemStack(parts[i]));

        long marksBefore = BuilderSkill.marks(p);
        var menu = new ProjectTableMenu(91, p.getInventory(), table);
        p.containerMenu = menu;
        menu.broadcastChanges();
        h.assertTrue(menu.getSlot(0).getItem().is(GolemContent.ASSEMBLY_GOLEM_ITEM.get()),
                "Project Table did not preview Mechanical Assembly Golem");
        menu.clicked(0, 0, ClickType.PICKUP, p);
        h.assertTrue(menu.getCarried().is(GolemContent.ASSEMBLY_GOLEM_ITEM.get()),
                "Project Table did not craft Mechanical Assembly Golem");
        menu.setCarried(ItemStack.EMPTY);

        h.assertTrue(Copperline.has(p, GolemContent.MADE_ASSEMBLY_GOLEM),
                "crafting Assembly Golem did not record quarry/made_assembly_golem");
        h.assertTrue(BuilderSkill.marks(p) >= marksBefore + 24,
                "BuilderSkill did not credit Assembly Golem craft + milestone");
        h.assertTrue(MiningShop.buy(p, offer) == 1
                        && p.getInventory().countItem(GolemContent.ASSEMBLY_GOLEM_ITEM.get()) == 1,
                "shop did not unlock repeat Assembly Golem after first craft");

        double impact = BlockStressValues.getImpact(GolemContent.ASSEMBLY_GOLEM.get());
        h.assertTrue(impact == GolemContent.ASSEMBLY_GOLEM_STRESS,
                "unexpected Assembly Golem stress impact: " + impact);
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 550)
    public static void golemExecutesPrecisionMechanismPausesOnShortagePowerLossAndFullDrawerAndPersists(GameTestHelper h) {
        var level = h.getLevel();
        Item precisionMechanism = item("create:precision_mechanism");
        Item incompletePrecision = item("create:incomplete_precision_mechanism");
        Item goldenSheet = item("create:golden_sheet");
        Item cogwheel = AllBlocks.COGWHEEL.asItem();
        Item largeCogwheel = AllBlocks.LARGE_COGWHEEL.asItem();
        Item track = item("create:track");

        // Project Table at (3, 2, 2), Assembly Golem 1 block behind at (3, 2, 3) facing NORTH, rear motor at (3, 2, 4)
        BlockPos tablePos = h.absolutePos(new BlockPos(3, 2, 2));
        BlockPos golemPos = h.absolutePos(new BlockPos(3, 2, 3));
        BlockPos motorPos = h.absolutePos(new BlockPos(3, 2, 4));

        level.setBlockAndUpdate(tablePos, ProjectTableContent.BLOCK.get().defaultBlockState());
        level.setBlockAndUpdate(golemPos, GolemContent.ASSEMBLY_GOLEM.get().defaultBlockState()
                .setValue(AbstractMechanicalGolemBlock.FACING, Direction.NORTH));
        RollCrusherGameTests.motor(level, motorPos, Direction.NORTH, 256);

        var table = (ProjectTableEntity) level.getBlockEntity(tablePos);
        var golem = (AssemblyGolemEntity) level.getBlockEntity(golemPos);
        var p = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), "PrecisionTester"));
        p.setShiftKeyDown(false);
        p.setPos(golemPos.getX() + 0.5, golemPos.getY(), golemPos.getZ() + 0.5);

        // Leave an item on the Project Table's 3x3 crafting grid to prove the golem never disturbs manual crafting!
        table.setItem(0, new ItemStack(Items.OAK_PLANKS, 3));

        // Select Precision Mechanism via JEI ghost-target handler path (player holds NO sample!)
        h.assertTrue(p.getInventory().isEmpty(), "player inventory should start empty (no sample required)");
        h.assertTrue(golem.applyPlayerTargetSelection(p, new ItemStack(precisionMechanism), null),
                "failed to select Precision Mechanism target without sample");
        h.assertTrue(ResourceLocation.parse("create:sequenced_assembly/precision_mechanism").equals(golem.selectedRecipeId()),
                "did not resolve Create's precision_mechanism sequenced assembly recipe: " + golem.selectedRecipeId());

        Set<Item> validPrecisionPool = Set.of(
                precisionMechanism,
                goldenSheet,
                item("create:andesite_alloy"),
                cogwheel,
                Items.GOLD_NUGGET,
                AllBlocks.SHAFT.asItem(),
                item("create:crushed_raw_gold"),
                Items.IRON_INGOT,
                Items.CLOCK
        );

        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(
                        Math.abs(golem.getSpeed()) == 256
                                && golem.hasLinkedWorkstation()
                                && golem.status() == AssemblyGolemEntity.Status.MISSING_BASE,
                        "expected linked powered golem waiting on base Golden Sheet, got " + golem.status()))
                .thenExecute(() -> {
                    // Supply 1 Golden Sheet + enough parts for 5 steps (missing the 2nd Iron Nugget for step 6!)
                    table.depositDrawer(-1, new ItemStack(goldenSheet, 1), false);
                    table.depositDrawer(-1, new ItemStack(cogwheel, 2), false);
                    table.depositDrawer(-1, new ItemStack(largeCogwheel, 2), false);
                    table.depositDrawer(-1, new ItemStack(Items.IRON_NUGGET, 1), false);
                })
                .thenWaitUntil(() -> h.assertTrue(
                        golem.completedSteps() == 5
                                && golem.status() == AssemblyGolemEntity.Status.MISSING_STEP
                                && golem.activeWorkpiece().is(incompletePrecision),
                        "golem did not pause cleanly at step 5/15 on missing Iron Nugget: step="
                                + golem.completedSteps() + " status=" + golem.status()))
                .thenExecute(() -> {
                    // Remove power AND test NBT save/load persistence: progress + table lease must survive!
                    UUID idBefore = golem.workerId();
                    level.removeBlock(motorPos, false);
                    var saved = golem.saveWithFullMetadata(level.registryAccess());
                    golem.loadWithComponents(saved, level.registryAccess());
                    h.assertTrue(golem.completedSteps() == 5
                                    && golem.activeWorkpiece().is(incompletePrecision)
                                    && golem.workerId().equals(idBefore)
                                    && table.holdsWorkerLease(idBefore),
                            "save/reload or power loss dropped progress or Project Table lease");
                })
                .thenWaitUntil(() -> h.assertTrue(golem.status() == AssemblyGolemEntity.Status.NO_POWER,
                        "expected NO_POWER status when motor removed"))
                .thenExecute(() -> {
                    // Restore power and deposit remaining ingredients for loops 2..5
                    RollCrusherGameTests.motor(level, motorPos, Direction.NORTH, 256);
                    table.depositDrawer(-1, new ItemStack(cogwheel, 3), false);
                    table.depositDrawer(-1, new ItemStack(largeCogwheel, 3), false);
                    table.depositDrawer(-1, new ItemStack(Items.IRON_NUGGET, 4), false);
                })
                .thenWaitUntil(() -> h.assertTrue(golem.batchesCompleted() == 1 && golem.activeWorkpiece().isEmpty(),
                        "golem did not finish 15-step Precision Mechanism assembly"))
                .thenExecute(() -> {
                    // Verify Project Table 3x3 grid was untouched and exact Create resultPool output is in drawer
                    h.assertTrue(table.getItem(0).is(Items.OAK_PLANKS) && table.getItem(0).getCount() == 3,
                            "golem disturbed Project Table 3x3 crafting grid");
                    int totalOutputs = 0;
                    for (Item candidate : validPrecisionPool) {
                        totalOutputs += table.countItem(candidate);
                    }
                    h.assertTrue(totalOutputs == 1,
                            "expected exactly 1 Precision Mechanism or Create salvage result in Project Table drawer, got " + totalOutputs);

                    // Now test OUTPUT_FULL pause + recovery via Barrel Drawer upgrade using Create's 3-step Train Track recipe!
                    table.clearContent();
                    Item[] fillers = {
                            Items.COBBLESTONE, Items.DIRT, Items.SAND, Items.GRAVEL, Items.FLINT,
                            Items.STICK, Items.COAL, Items.CHARCOAL, Items.APPLE, Items.WHEAT,
                            Items.CARROT, Items.POTATO, Items.CLAY_BALL, Items.BRICK, Items.PAPER,
                            Items.BOOK, Items.BONE, Items.STRING, Items.FEATHER, Items.LEATHER,
                            Items.GLASS, Items.TORCH, Items.LADDER, Items.OAK_LOG, Items.BIRCH_LOG
                    }; // 25 distinct filler items + Smooth Stone Slab (slot 26) + Iron Nugget (slot 27) = all 27 drawer groups full!
                    for (Item filler : fillers) {
                        h.assertTrue(table.depositDrawer(-1, new ItemStack(filler, 1), false).isEmpty(),
                                "failed to seed filler " + filler);
                    }
                    h.assertTrue(table.depositDrawer(-1, new ItemStack(Items.SMOOTH_STONE_SLAB, 2), false).isEmpty(),
                            "failed to seed slabs");
                    h.assertTrue(table.depositDrawer(-1, new ItemStack(Items.IRON_NUGGET, 5), false).isEmpty(),
                            "failed to seed iron nuggets");

                    h.assertTrue(golem.applyPlayerTargetSelection(p, new ItemStack(track), null),
                            "failed to switch target to Train Track");
                })
                .thenWaitUntil(() -> h.assertTrue(
                        golem.status() == AssemblyGolemEntity.Status.OUTPUT_FULL
                                && golem.pendingOutput().is(track),
                        "golem did not pause with OUTPUT_FULL holding finished Track: status=" + golem.status()))
                .thenExecute(() -> {
                    // Install a Barrel Drawer upgrade onto the Project Table -> expands drawer from 27 to 54 slots!
                    h.assertTrue(table.installDrawer(false), "failed to install Barrel Drawer upgrade on Project Table");
                })
                .thenWaitUntil(() -> h.assertTrue(
                        golem.pendingOutput().isEmpty()
                                && table.countItem(track) >= 1,
                        "golem did not flush pending Track into upgraded Project Table drawer"))
                .thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 550)
    public static void sharedWorkstationVerticalPedestalBottomDriveAndFluidSturdySheet(GameTestHelper h) {
        var level = h.getLevel();
        Item sturdySheet = item("create:sturdy_sheet");
        Item powderedObsidian = item("create:powdered_obsidian");

        // Project Table at (3, 2, 2).
        // Golem A on 1-block raised pedestal behind table at (3, 3, 3) facing NORTH (dy = -1!), driven from UNDERNEATH at (3, 2, 3)!
        // Golem B beside table at (4, 2, 2) facing WEST (dy = 0), driven from rear at (5, 2, 2).
        BlockPos tablePos = h.absolutePos(new BlockPos(3, 2, 2));
        BlockPos golemAPos = h.absolutePos(new BlockPos(3, 3, 3));
        BlockPos motorAPos = h.absolutePos(new BlockPos(3, 2, 3));
        BlockPos golemBPos = h.absolutePos(new BlockPos(4, 2, 2));
        BlockPos motorBPos = h.absolutePos(new BlockPos(5, 2, 2));

        level.setBlockAndUpdate(tablePos, ProjectTableContent.BLOCK.get().defaultBlockState());
        level.setBlockAndUpdate(golemAPos, GolemContent.ASSEMBLY_GOLEM.get().defaultBlockState()
                .setValue(AbstractMechanicalGolemBlock.FACING, Direction.NORTH));
        RollCrusherGameTests.motor(level, motorAPos, Direction.UP, 256);

        var table = (ProjectTableEntity) level.getBlockEntity(tablePos);
        var golemA = (AssemblyGolemEntity) level.getBlockEntity(golemAPos);
        var p = IntegratedKilnGameTests.actor(h, golemAPos);
        p.setShiftKeyDown(false);

        golemA.applyPlayerTargetSelection(p, new ItemStack(sturdySheet), null);
        golemA.configureProduction(ProductionSettings.CONTINUOUS);

        // Place second competing Golem B facing the same Project Table AFTER Golem A establishes ownership
        final AssemblyGolemEntity[] golemBRef = new AssemblyGolemEntity[1];

        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(
                        golemA.hasLinkedWorkstation()
                                && golemA.workstationVerticalOffset() == -1
                                && Math.abs(golemA.getSpeed()) == 256,
                        "Golem A on raised pedestal with bottom shaft did not link to Project Table at dy=-1"))
                .thenExecute(() -> {
                    level.setBlockAndUpdate(golemBPos, GolemContent.ASSEMBLY_GOLEM.get().defaultBlockState()
                            .setValue(AbstractMechanicalGolemBlock.FACING, Direction.WEST));
                    RollCrusherGameTests.motor(level, motorBPos, Direction.WEST, 256);
                    golemBRef[0] = (AssemblyGolemEntity) level.getBlockEntity(golemBPos);
                    golemBRef[0].applyPlayerTargetSelection(p, new ItemStack(sturdySheet), null);
                    golemBRef[0].configureProduction(ProductionSettings.CONTINUOUS);

                    // Each concurrent worker has its own basin. Give each a bucket and retain its other 500 mB.
                    table.depositDrawer(-1, new ItemStack(powderedObsidian, 2), false);
                    table.depositDrawer(-1, new ItemStack(Items.LAVA_BUCKET), false);
                    table.depositDrawer(-1, new ItemStack(Items.LAVA_BUCKET), false);
                })
                .thenWaitUntil(() -> h.assertTrue(
                        golemBRef[0].hasLinkedWorkstation()
                                && table.countItem(sturdySheet) == 2
                                && table.countItem(Items.BUCKET) == 2
                                && table.countItem(Items.LAVA_BUCKET) == 0,
                        "Shared golems did not produce 2 Sturdy Sheets + 2 Empty Buckets: "
                                + "sheets=" + table.countItem(sturdySheet)
                                + " emptyBucket=" + table.countItem(Items.BUCKET)
                                + " golemB=" + golemBRef[0].status()))
                .thenExecute(() -> {
                    // Break Golem A in survival -> packs target into CARGO and releases Project Table lease to Golem B!
                    p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    h.assertTrue(p.gameMode.destroyBlock(golemAPos), "failed to mine Golem A");
                    var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(golemAPos).inflate(1.5));
                    h.assertTrue(drops.size() == 1
                                    && drops.getFirst().getItem().is(GolemContent.ASSEMBLY_GOLEM_ITEM.get())
                                    && drops.getFirst().getItem().has(FanModuleContent.CARGO.get()),
                            "mined Golem A did not pack target recipe into CARGO: " + drops);
                    drops.getFirst().discard();

                    // B uses the remaining half-bucket already held in its own basin.
                    table.depositDrawer(-1, new ItemStack(powderedObsidian, 1), false);
                })
                .thenWaitUntil(() -> h.assertTrue(
                        golemBRef[0].hasLinkedWorkstation()
                                && table.holdsWorkerLease(golemBRef[0].workerId())
                                && table.countItem(sturdySheet) == 3,
                        "Golem B did not acquire released Project Table lease and assemble 3rd Sturdy Sheet"))
                .thenSucceed();
    }
}
