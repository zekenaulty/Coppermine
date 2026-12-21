package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.stress.BlockStressValues;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class CobbleCrucibleGameTests {
    private static MiningShop.Offer shopOffer() {
        return MiningShop.STOCK.stream()
                .filter(o -> o.id().equals("cobble_crucible"))
                .findFirst()
                .orElseThrow();
    }

    @GameTest(template = "test_room", timeoutTicks = 120)
    public static void recipeAcceptsHopperOrChuteReturnsEmptyBucketsAndSignsMilestone(GameTestHelper h) {
        var level = h.getLevel();
        var hopperGrid = CraftingInput.of(3, 3, List.of(
                ItemStack.EMPTY, new ItemStack(AllBlocks.MECHANICAL_DRILL.asItem()), ItemStack.EMPTY,
                new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.HOPPER), new ItemStack(Items.LAVA_BUCKET),
                ItemStack.EMPTY, new ItemStack(Items.BARREL), ItemStack.EMPTY
        ));
        var chuteMirroredGrid = CraftingInput.of(3, 3, List.of(
                ItemStack.EMPTY, new ItemStack(AllBlocks.MECHANICAL_DRILL.asItem()), ItemStack.EMPTY,
                new ItemStack(Items.LAVA_BUCKET), new ItemStack(AllBlocks.CHUTE.asItem()), new ItemStack(Items.WATER_BUCKET),
                ItemStack.EMPTY, new ItemStack(Items.BARREL), ItemStack.EMPTY
        ));
        for (var grid : List.of(hopperGrid, chuteMirroredGrid)) {
            var found = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, grid, level);
            h.assertTrue(found.size() == 1 && found.getFirst().id().equals(Copperline.id("cobble_crucible")),
                    "expected unique cobble_crucible recipe match, got " + found.stream().map(r -> r.id().toString()).toList());
            var out = found.getFirst().value().assemble(grid, level.registryAccess());
            h.assertTrue(out.is(FirstLavaContent.COBBLE_CRUCIBLE_ITEM.get()) && out.getCount() == 1,
                    "wrong crafted output " + out);
            var remainders = found.getFirst().value().getRemainingItems(grid);
            long buckets = remainders.stream().filter(s -> s.is(Items.BUCKET) && s.getCount() == 1).count();
            h.assertTrue(buckets == 2, "expected 2 empty iron buckets returned, got " + remainders);
        }

        var tablePos = h.absolutePos(new BlockPos(3, 3, 3));
        level.setBlockAndUpdate(tablePos, ProjectTableContent.BLOCK.get().defaultBlockState());
        var table = (ProjectTableEntity) level.getBlockEntity(tablePos);
        var p = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), "CrucibleMaker"));
        p.setPos(tablePos.getX() + 0.5, tablePos.getY(), tablePos.getZ() + 1.4);
        p.giveExperiencePoints(200);

        var offer = shopOffer();
        h.assertTrue(MiningShop.buy(p, offer) == 0, "shop sold Cobble Crucible before first craft");

        table.setItem(1, new ItemStack(AllBlocks.MECHANICAL_DRILL.asItem()));
        table.setItem(3, new ItemStack(Items.WATER_BUCKET));
        table.setItem(4, new ItemStack(AllBlocks.CHUTE.asItem()));
        table.setItem(5, new ItemStack(Items.LAVA_BUCKET));
        table.setItem(7, new ItemStack(Items.BARREL));

        long marksBefore = BuilderSkill.marks(p);
        var menu = new ProjectTableMenu(61, p.getInventory(), table);
        p.containerMenu = menu;
        menu.broadcastChanges();
        h.assertTrue(menu.getSlot(0).getItem().is(FirstLavaContent.COBBLE_CRUCIBLE_ITEM.get()),
                "Project Table did not preview Cobble Crucible");
        menu.clicked(0, 0, ClickType.PICKUP, p);
        h.assertTrue(menu.getCarried().is(FirstLavaContent.COBBLE_CRUCIBLE_ITEM.get()),
                "Project Table did not craft Cobble Crucible");
        menu.setCarried(ItemStack.EMPTY);

        int emptyBuckets = table.countItem(Items.BUCKET) + p.getInventory().countItem(Items.BUCKET);
        h.assertTrue(emptyBuckets == 2, "Project Table craft did not preserve 2 empty buckets: " + emptyBuckets);
        h.assertTrue(Copperline.has(p, FirstLavaContent.MADE_COBBLE_CRUCIBLE),
                "crafting Cobble Crucible did not record quarry/made_cobble_crucible");
        h.assertTrue(BuilderSkill.marks(p) >= marksBefore + 16,
                "BuilderSkill did not credit Cobble Crucible craft + milestone");
        h.assertTrue(MiningShop.buy(p, offer) == 1 && p.getInventory().countItem(FirstLavaContent.COBBLE_CRUCIBLE_ITEM.get()) == 1,
                "shop did not unlock repeat Cobble Crucible after first craft");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 450)
    public static void crucibleDrillsAtDrillStressFeedsBelowPausesOnRedstoneAndPacksStock(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(4, 5, 4));
        var moveTarget = at.east(3);
        level.setBlockAndUpdate(at, FirstLavaContent.COBBLE_CRUCIBLE.get().defaultBlockState()
                .setValue(CobbleCrucibleBlock.FACING, Direction.NORTH));
        RollCrusherGameTests.motor(level, at.west(), Direction.EAST, 64);

        var crucible = (CobbleCrucibleEntity) level.getBlockEntity(at);
        double expectedImpact = BlockStressValues.getImpact(AllBlocks.MECHANICAL_DRILL.get());
        h.assertTrue(crucible.calculateStressApplied() == (float) expectedImpact,
                "Cobble Crucible stress diverged from Mechanical Drill");

        // Shaft bearings must stay clear of item ports; bottom/front/rear/top expose output-only slots.
        h.assertTrue(level.getCapability(Capabilities.ItemHandler.BLOCK, at, Direction.WEST) == null
                && level.getCapability(Capabilities.ItemHandler.BLOCK, at, Direction.EAST) == null,
                "side shaft faces should not expose item handlers");
        var downPort = level.getCapability(Capabilities.ItemHandler.BLOCK, at, Direction.DOWN);
        var frontPort = level.getCapability(Capabilities.ItemHandler.BLOCK, at, Direction.NORTH);
        h.assertTrue(downPort != null && frontPort != null
                && downPort.insertItem(0, new ItemStack(Items.DIRT), false).getCount() == 1,
                "output ports missing or accepted foreign input");

        var p = IntegratedKilnGameTests.actor(h, at);
        p.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 1.4);
        int[] frozenProgress = {0};
        int[] frozenCount = {0};

        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(
                        Math.abs(crucible.getSpeed()) == 64
                                && crucible.getBlockState().getValue(CobbleCrucibleBlock.ACTIVE)
                                && crucible.totalCobble() >= 4,
                        "waiting for 64 RPM Cobble Crucible to drill 4 cobble"))
                .thenExecute(() -> {
                    h.assertTrue(crucible.analogSignal() >= 1, "comparator signal did not reflect stored cobble");

                    // Verify 27-slot barrel menu supports Shift-Click withdrawal and rejects foreign deposits.
                    var menu = new CobbleCrucibleMenu(77, p.getInventory(), crucible.barrelContainer());
                    p.containerMenu = menu;
                    h.assertTrue(!menu.getSlot(0).mayPlace(new ItemStack(Items.DIRT)),
                            "barrel menu allowed placing foreign items");
                    p.getInventory().setItem(0, new ItemStack(Items.DIRT, 5));
                    h.assertTrue(menu.quickMoveStack(p, 54).isEmpty() && p.getInventory().countItem(Items.DIRT) == 5,
                            "shift-clicking player dirt moved dirt into crucible");
                    var pulled = menu.quickMoveStack(p, 0);
                    h.assertTrue(pulled.is(Items.COBBLESTONE) && p.getInventory().countItem(Items.COBBLESTONE) >= 1,
                            "shift-clicking crucible slot did not withdraw cobblestone");
                    menu.removed(p);
                    p.getInventory().clearContent();

                    // Redstone signal must pause both drilling and automatic downward discharge into a barrel below.
                    level.setBlockAndUpdate(at.south(), Blocks.REDSTONE_BLOCK.defaultBlockState());
                    level.setBlockAndUpdate(at.below(), Blocks.BARREL.defaultBlockState());
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    h.assertTrue(crucible.isPaused() && !crucible.getBlockState().getValue(CobbleCrucibleBlock.ACTIVE),
                            "redstone did not pause crucible");
                    frozenProgress[0] = crucible.drillProgress();
                    frozenCount[0] = crucible.totalCobble();
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    var belowBin = (Container) level.getBlockEntity(at.below());
                    h.assertTrue(crucible.drillProgress() == frozenProgress[0]
                            && crucible.totalCobble() == frozenCount[0]
                            && belowBin.isEmpty(),
                            "paused crucible drilled or discharged cobble under redstone");
                    level.removeBlock(at.south(), false);
                })
                .thenWaitUntil(() -> {
                    var belowBin = (Container) level.getBlockEntity(at.below());
                    h.assertTrue(belowBin.countItem(Items.COBBLESTONE) >= 3,
                            "unpaused crucible did not gravity-feed barrel below");
                })
                .thenExecute(() -> {
                    // Remove bottom barrel so stock stays inside, then mine and relocate with cargo intact.
                    level.removeBlock(at.below(), false);
                })
                .thenWaitUntil(() -> h.assertTrue(crucible.totalCobble() >= 3, "waiting for 3 stored cobble before moving"))
                .thenExecute(() -> {
                    int expectedStored = crucible.totalCobble();
                    p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    h.assertTrue(p.gameMode.destroyBlock(at), "survival break of Cobble Crucible failed");
                    var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(1.5));
                    h.assertTrue(drops.size() == 1, "Cobble Crucible spilled contents or duplicated drop: " + drops);
                    ItemStack packed = drops.getFirst().getItem().copy();
                    drops.getFirst().discard();
                    h.assertTrue(packed.is(FirstLavaContent.COBBLE_CRUCIBLE_ITEM.get())
                            && packed.getMaxStackSize() == 1
                            && packed.has(FanModuleContent.CARGO.get()),
                            "mined Cobble Crucible missing packed cargo component");

                    level.setBlockAndUpdate(moveTarget.below(), Blocks.STONE.defaultBlockState());
                    p.setPos(moveTarget.getX() + 0.5, moveTarget.getY(), moveTarget.getZ() + 1.4);
                    p.setItemInHand(InteractionHand.MAIN_HAND, packed);
                    p.gameMode.useItemOn(p, level, p.getMainHandItem(), InteractionHand.MAIN_HAND,
                            new BlockHitResult(Vec3.atCenterOf(moveTarget.below()).add(0, 0.5, 0), Direction.UP, moveTarget.below(), false));
                    var restored = (CobbleCrucibleEntity) level.getBlockEntity(moveTarget);
                    h.assertTrue(restored != null && restored.totalCobble() == expectedStored,
                            "placed Cobble Crucible did not restore exact stored cobble");
                })
                .thenSucceed();
    }
}
