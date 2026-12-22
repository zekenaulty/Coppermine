package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.LockCode;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/** Tiered chests and barrels (#392): recipes, in-place upgrades, declines, capacity, automation and the screen. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class TieredStorageGameTests {
    private static final Map<StorageTier, List<String>> METALS = Map.of(
            StorageTier.COPPER, List.of("minecraft:copper_ingot", "create:zinc_ingot", "coppermine:tin_ingot"),
            StorageTier.IRON, List.of("minecraft:iron_ingot", "coppermine:bronze_ingot", "create:brass_ingot"),
            StorageTier.GOLD, List.of("minecraft:gold_ingot", "coppermine:rose_gold_ingot", "coppermine:steel_ingot"));

    private static Item item(String id) {
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        if (item == Items.AIR) throw new IllegalStateException("missing item " + id);
        return item;
    }

    private static ItemStack[] grid(ItemStack... cells) {
        var grid = new ItemStack[9];
        for (int i = 0; i < 9; i++) grid[i] = i < cells.length && cells[i] != null ? cells[i] : ItemStack.EMPTY;
        return grid;
    }

    /** Eight cells of material round the centre, cycling through the metals given. */
    private static ItemStack[] ring(ItemStack centre, Item... metals) {
        var grid = new ItemStack[9];
        for (int i = 0, k = 0; i < 9; i++) grid[i] = i == 4 ? centre : new ItemStack(metals[k++ % metals.length]);
        return grid;
    }

    private static ItemStack[] diamondRing(ItemStack centre) {
        var g = new ItemStack(Items.GLASS);
        var d = new ItemStack(Items.DIAMOND);
        return grid(g, d, g.copy(), d.copy(), centre, d.copy(), g.copy(), d.copy(), g.copy());
    }

    /** Exactly one recipe matches the grid, and it makes this item. */
    private static void makesOnly(GameTestHelper h, Item result, String what, ItemStack[] cells) {
        var level = h.getLevel();
        var input = CraftingInput.of(3, 3, Arrays.asList(cells));
        var found = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, input, level);
        h.assertTrue(found.size() == 1 && found.get(0).value().assemble(input, level.registryAccess()).is(result),
                what + " should make only " + BuiltInRegistries.ITEM.getKey(result) + " but matched "
                        + found.stream().map(r -> r.id().toString()).toList());
    }

    /** No recipe for this grid makes any tiered chest, barrel or kit. */
    private static void makesNoStorage(GameTestHelper h, String what, ItemStack[] cells) {
        var level = h.getLevel();
        var input = CraftingInput.of(3, 3, Arrays.asList(cells));
        for (var recipe : level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, input, level)) {
            var made = recipe.value().assemble(input, level.registryAccess());
            h.assertTrue(!BuiltInRegistries.ITEM.getKey(made.getItem()).getPath().matches(".*_(chest|barrel|storage_upgrade)")
                    || !"coppermine".equals(BuiltInRegistries.ITEM.getKey(made.getItem()).getNamespace()),
                    what + " should not make storage but " + recipe.id() + " makes " + made);
        }
    }

    private static ItemStack of(Block block) { return new ItemStack(block); }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void everyStepCraftsDirectlyOrAsAKitAndNothingElseMatches(GameTestHelper h) {
        for (var tier : List.of(StorageTier.COPPER, StorageTier.IRON, StorageTier.GOLD)) {
            var metals = METALS.get(tier).stream().map(TieredStorageGameTests::item).toArray(Item[]::new);
            var chestBase = tier == StorageTier.COPPER ? new ItemStack(Items.CHEST) : of(TieredStorageContent.chest(tier.previous()));
            var barrelBase = tier == StorageTier.COPPER ? new ItemStack(Items.BARREL) : of(TieredStorageContent.barrel(tier.previous()));
            for (Item metal : metals) {
                String name = tier.id() + " step with " + BuiltInRegistries.ITEM.getKey(metal);
                makesOnly(h, TieredStorageContent.chest(tier).asItem(), name + " round a chest", ring(chestBase.copy(), metal));
                makesOnly(h, TieredStorageContent.barrel(tier).asItem(), name + " round a barrel", ring(barrelBase.copy(), metal));
                makesOnly(h, TieredStorageContent.kit(tier), name + " as a kit", ring(ItemStack.EMPTY, metal));
            }
            // Same-tier metals mix freely.
            makesOnly(h, TieredStorageContent.chest(tier).asItem(), tier.id() + " mixed metals round a chest", ring(chestBase.copy(), metals));
            makesOnly(h, TieredStorageContent.barrel(tier).asItem(), tier.id() + " mixed metals round a barrel", ring(barrelBase.copy(), metals));
            makesOnly(h, TieredStorageContent.kit(tier), tier.id() + " mixed metals as a kit", ring(ItemStack.EMPTY, metals));
        }
        makesOnly(h, TieredStorageContent.chest(StorageTier.DIAMOND).asItem(), "diamond and glass round a gold chest",
                diamondRing(of(TieredStorageContent.chest(StorageTier.GOLD))));
        makesOnly(h, TieredStorageContent.barrel(StorageTier.DIAMOND).asItem(), "diamond and glass round a gold barrel",
                diamondRing(of(TieredStorageContent.barrel(StorageTier.GOLD))));
        makesOnly(h, TieredStorageContent.kit(StorageTier.DIAMOND), "diamond and glass as a kit", diamondRing(ItemStack.EMPTY));
        var ingot = new ItemStack(Items.NETHERITE_INGOT);
        makesOnly(h, TieredStorageContent.chest(StorageTier.NETHERITE).asItem(), "netherite with a diamond chest",
                grid(null, of(TieredStorageContent.chest(StorageTier.DIAMOND)), null, null, ingot.copy()));
        makesOnly(h, TieredStorageContent.barrel(StorageTier.NETHERITE).asItem(), "netherite with a diamond barrel",
                grid(ingot.copy(), null, null, null, null, null, null, null, of(TieredStorageContent.barrel(StorageTier.DIAMOND))));
        for (int cell = 0; cell < 9; cell++) {
            var cells = new ItemStack[9];
            cells[cell] = ingot.copy();
            makesOnly(h, TieredStorageContent.kit(StorageTier.NETHERITE), "one netherite ingot in cell " + cell, grid(cells));
        }
        // Steps never skip or repeat a tier.
        makesNoStorage(h, "iron round a wooden chest", ring(new ItemStack(Items.CHEST), Items.IRON_INGOT));
        makesNoStorage(h, "copper round a copper chest", ring(of(TieredStorageContent.chest(StorageTier.COPPER)), Items.COPPER_INGOT));
        makesNoStorage(h, "gold round a trapped chest", ring(new ItemStack(Items.TRAPPED_CHEST), Items.GOLD_INGOT));
        makesNoStorage(h, "two netherite ingots", grid(ingot.copy(), ingot.copy()));
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void familiarRecipesStillMakeWhatTheyDid(GameTestHelper h) {
        var plank = new ItemStack(Items.OAK_PLANKS);
        var slab = new ItemStack(Items.OAK_SLAB);
        var iron = new ItemStack(Items.IRON_INGOT);
        makesOnly(h, Items.CHEST, "planks ring", ring(ItemStack.EMPTY, Items.OAK_PLANKS));
        makesOnly(h, Items.BARREL, "planks and slabs", grid(plank, slab, plank.copy(), plank.copy(), null, plank.copy(), plank.copy(), slab.copy(), plank.copy()));
        makesOnly(h, Items.HOPPER, "iron and a chest", grid(iron, null, iron.copy(), iron.copy(), new ItemStack(Items.CHEST), iron.copy(), null, iron.copy()));
        makesOnly(h, Items.TRAPPED_CHEST, "chest and tripwire hook", grid(new ItemStack(Items.CHEST), new ItemStack(Items.TRIPWIRE_HOOK)));
        makesOnly(h, Items.CHEST_MINECART, "chest and minecart", grid(new ItemStack(Items.CHEST), null, null, new ItemStack(Items.MINECART)));
        makesOnly(h, Items.GOLDEN_APPLE, "gold round an apple", ring(new ItemStack(Items.APPLE), Items.GOLD_INGOT));
        for (var block : List.of(Items.COPPER_INGOT, Items.IRON_INGOT, Items.GOLD_INGOT, Items.DIAMOND, Items.NETHERITE_INGOT)) {
            var nine = new ItemStack[9];
            for (int i = 0; i < 9; i++) nine[i] = new ItemStack(block);
            var level = h.getLevel();
            var input = CraftingInput.of(3, 3, Arrays.asList(nine));
            var found = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, input, level);
            h.assertTrue(!found.isEmpty() && found.stream().noneMatch(r -> "coppermine".equals(r.id().getNamespace())
                    && r.id().getPath().matches(".*_(chest|barrel|storage_upgrade)")),
                    "nine " + BuiltInRegistries.ITEM.getKey(block) + " should still pack into a block: " + found.stream().map(r -> r.id().toString()).toList());
        }
        h.succeed();
    }

    private static ServerPlayer fitter(GameTestHelper h) {
        var p = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "StorageFitter"));
        p.setShiftKeyDown(false);
        return p;
    }

    private static InteractionResult useKit(ServerPlayer p, StorageTier tier, BlockPos at, int count) {
        var kit = new ItemStack(TieredStorageContent.kit(tier), count);
        p.setItemInHand(InteractionHand.MAIN_HAND, kit);
        return kit.onItemUseFirst(new UseOnContext(p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false)));
    }

    private static long total(Container c) {
        long n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) n += c.getItem(i).getCount();
        return n;
    }

    private static void noDrops(GameTestHelper h, BlockPos at, String what) {
        h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(4)).isEmpty(), what + " dropped items");
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void aKitUpgradesAChestAndKeepsEverything(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(at, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.EAST).setValue(ChestBlock.WATERLOGGED, true));
        var chest = (ChestBlockEntity) level.getBlockEntity(at);
        var note = new CompoundTag();
        note.putString("note", "kept");
        chest.applyComponents(DataComponentMap.EMPTY, DataComponentPatch.builder()
                .set(DataComponents.CUSTOM_NAME, Component.literal("Ore Store"))
                .set(DataComponents.LOCK, new LockCode("brass key"))
                .set(DataComponents.CUSTOM_DATA, CustomData.of(note)).build());
        var sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.set(DataComponents.CUSTOM_NAME, Component.literal("Edge"));
        sword.enchant(level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.SHARPNESS), 3);
        sword.setDamageValue(17);
        var cobble = new ItemStack(Items.COBBLESTONE, 64);
        var pearls = new ItemStack(Items.ENDER_PEARL, 16);
        chest.setItem(0, cobble.copy());
        chest.setItem(5, sword.copy());
        chest.setItem(26, pearls.copy());

        var p = fitter(h);
        var result = useKit(p, StorageTier.COPPER, at, 2);
        h.assertTrue(result.consumesAction(), "the copper kit did not take: " + result);
        h.assertTrue(p.getMainHandItem().getCount() == 1, "an upgrade should use exactly one kit, left " + p.getMainHandItem());
        var state = level.getBlockState(at);
        h.assertTrue(state.is(TieredStorageContent.chest(StorageTier.COPPER)), "expected a copper chest, found " + state);
        h.assertTrue(state.getValue(TieredChestBlock.FACING) == Direction.EAST && state.getValue(TieredChestBlock.WATERLOGGED),
                "facing or water changed: " + state);
        var fresh = (TieredStorageEntity) level.getBlockEntity(at);
        h.assertTrue(fresh.getContainerSize() == 45, "a copper chest holds 45 stacks, not " + fresh.getContainerSize());
        h.assertTrue(ItemStack.matches(fresh.getItem(0), cobble) && ItemStack.matches(fresh.getItem(5), sword)
                && ItemStack.matches(fresh.getItem(26), pearls) && total(fresh) == 81, "contents moved or changed");
        h.assertTrue(fresh.getCustomName() != null && fresh.getCustomName().getString().equals("Ore Store"), "the name was lost");
        h.assertTrue(new LockCode("brass key").equals(fresh.collectComponents().get(DataComponents.LOCK)), "the lock was lost");
        h.assertTrue(fresh.components().has(DataComponents.CUSTOM_DATA), "other block components were lost");
        noDrops(h, at, "the upgrade");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void aBarrelClimbsEveryTierWithItsContents(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(at, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.DOWN));
        var barrel = (BarrelBlockEntity) level.getBlockEntity(at);
        var expected = new ArrayList<ItemStack>();
        for (int i = 0; i < 27; i++) {
            var stack = new ItemStack(i % 2 == 0 ? Items.COBBLESTONE : Items.OAK_LOG, i + 1);
            barrel.setItem(i, stack.copy());
            expected.add(stack);
        }
        for (var tier : StorageTier.UPGRADES) {
            var result = StorageUpgrade.upgrade(level, at, tier);
            h.assertTrue(result == StorageUpgrade.Result.UPGRADED, "upgrade to " + tier.id() + " gave " + result);
            var state = level.getBlockState(at);
            h.assertTrue(state.is(TieredStorageContent.barrel(tier)) && state.getValue(TieredBarrelBlock.FACING) == Direction.DOWN
                    && !state.getValue(TieredBarrelBlock.OPEN), tier.id() + " barrel state " + state);
            var storage = (TieredStorageEntity) level.getBlockEntity(at);
            h.assertTrue(storage.getContainerSize() == tier.slots(), tier.id() + " holds " + storage.getContainerSize());
            for (int i = 0; i < expected.size(); i++)
                h.assertTrue(ItemStack.matches(storage.getItem(i), expected.get(i)), tier.id() + " slot " + i + " changed");
            // Fill the first slot the new tier added, so the next step carries it too.
            var added = new ItemStack(Items.DIAMOND, tier.ordinal());
            storage.setItem(tier.previous().slots(), added.copy());
            while (expected.size() < tier.previous().slots()) expected.add(ItemStack.EMPTY);
            expected.add(added);
        }
        noDrops(h, at, "climbing the tiers");
        h.succeed();
    }

    /** A decline leaves the block, its contents and the kit as they were. */
    private static void declines(GameTestHelper h, ServerPlayer p, StorageTier kit, BlockPos at, String what) {
        var level = h.getLevel();
        var before = level.getBlockState(at);
        var result = useKit(p, kit, at, 3);
        h.assertTrue(!result.consumesAction(), what + " was accepted: " + result);
        h.assertTrue(level.getBlockState(at).equals(before), what + " changed the block to " + level.getBlockState(at));
        h.assertTrue(p.getMainHandItem().getCount() == 3, what + " used a kit");
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void refusalsChangeNothing(GameTestHelper h) {
        var level = h.getLevel();
        var p = fitter(h);
        // A double chest: neither half upgrades.
        var left = h.absolutePos(new BlockPos(1, 2, 1));
        var right = left.east();
        level.setBlock(left, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.LEFT), Block.UPDATE_CLIENTS);
        level.setBlock(right, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.RIGHT), Block.UPDATE_CLIENTS);
        ((ChestBlockEntity) level.getBlockEntity(left)).setItem(0, new ItemStack(Items.COBBLESTONE, 10));
        h.assertTrue(StorageUpgrade.upgrade(level, left, StorageTier.COPPER) == StorageUpgrade.Result.DOUBLE_CHEST, "a double chest should be refused");
        declines(h, p, StorageTier.COPPER, left, "a double chest's left half");
        declines(h, p, StorageTier.COPPER, right, "a double chest's right half");
        h.assertTrue(((ChestBlockEntity) level.getBlockEntity(left)).getItem(0).getCount() == 10, "the double chest lost items");

        // Trapped chests, ender chests and hoppers are not plain storage.
        var other = h.absolutePos(new BlockPos(1, 2, 3));
        for (var block : List.of(Blocks.TRAPPED_CHEST, Blocks.ENDER_CHEST, Blocks.HOPPER)) {
            level.setBlockAndUpdate(other, block.defaultBlockState());
            h.assertTrue(StorageUpgrade.upgrade(level, other, StorageTier.COPPER) == StorageUpgrade.Result.NOT_STORAGE, block + " should be refused");
            declines(h, p, StorageTier.COPPER, other, BuiltInRegistries.BLOCK.getKey(block).toString());
            level.removeBlock(other, false);
        }

        // An unopened loot chest keeps its loot table and stays wood.
        var loot = h.absolutePos(new BlockPos(3, 2, 3));
        level.setBlockAndUpdate(loot, Blocks.CHEST.defaultBlockState());
        ((ChestBlockEntity) level.getBlockEntity(loot)).setLootTable(BuiltInLootTables.SIMPLE_DUNGEON);
        declines(h, p, StorageTier.COPPER, loot, "an unopened loot chest");
        h.assertTrue(StorageUpgrade.upgrade(level, loot, StorageTier.COPPER) == StorageUpgrade.Result.LOOT, "a loot chest should be refused");
        h.assertTrue(((ChestBlockEntity) level.getBlockEntity(loot)).getLootTable() != null, "the refusal spent the loot table");

        // Kits work one step at a time.
        var plain = h.absolutePos(new BlockPos(3, 2, 1));
        level.setBlockAndUpdate(plain, Blocks.CHEST.defaultBlockState());
        declines(h, p, StorageTier.IRON, plain, "an iron kit on a wooden chest");
        h.assertTrue(StorageUpgrade.upgrade(level, plain, StorageTier.COPPER) == StorageUpgrade.Result.UPGRADED, "the copper step should work");
        declines(h, p, StorageTier.COPPER, plain, "a copper kit on a copper chest");
        declines(h, p, StorageTier.GOLD, plain, "a gold kit on a copper chest");

        // Nothing upgrades while a screen is open on it, ours or vanilla's.
        var ours = new TieredStorageMenu(1, p.getInventory(), (TieredStorageEntity) level.getBlockEntity(plain));
        h.assertTrue(StorageUpgrade.upgrade(level, plain, StorageTier.IRON) == StorageUpgrade.Result.IN_USE, "an open copper chest should be refused");
        ours.removed(p);
        var barrelAt = h.absolutePos(new BlockPos(4, 2, 2));
        level.setBlockAndUpdate(barrelAt, Blocks.BARREL.defaultBlockState());
        var barrelMenu = ChestMenu.threeRows(2, p.getInventory(), (BarrelBlockEntity) level.getBlockEntity(barrelAt));
        h.assertTrue(StorageUpgrade.upgrade(level, barrelAt, StorageTier.COPPER) == StorageUpgrade.Result.IN_USE, "an open barrel should be refused");
        barrelMenu.removed(p);
        var chestAt = h.absolutePos(new BlockPos(4, 2, 4));
        level.setBlockAndUpdate(chestAt, Blocks.CHEST.defaultBlockState());
        var chestMenu = ChestMenu.threeRows(3, p.getInventory(), (ChestBlockEntity) level.getBlockEntity(chestAt));
        h.assertTrue(StorageUpgrade.upgrade(level, chestAt, StorageTier.COPPER) == StorageUpgrade.Result.IN_USE, "an open chest should be refused");
        chestMenu.removed(p);
        // Once closed, they upgrade.
        h.assertTrue(StorageUpgrade.upgrade(level, plain, StorageTier.IRON) == StorageUpgrade.Result.UPGRADED, "the closed copper chest should upgrade");
        h.assertTrue(StorageUpgrade.upgrade(level, barrelAt, StorageTier.COPPER) == StorageUpgrade.Result.UPGRADED, "the closed barrel should upgrade");
        h.assertTrue(StorageUpgrade.upgrade(level, chestAt, StorageTier.COPPER) == StorageUpgrade.Result.UPGRADED, "the closed chest should upgrade");
        noDrops(h, at(h), "refusals");
        h.succeed();
    }

    private static BlockPos at(GameTestHelper h) { return h.absolutePos(new BlockPos(2, 2, 2)); }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void everyTierHoldsItsSlotsOnEverySide(GameTestHelper h) {
        var level = h.getLevel();
        var at = at(h);
        for (var tier : StorageTier.UPGRADES) {
            for (Block block : List.of(TieredStorageContent.chest(tier), TieredStorageContent.barrel(tier))) {
                level.setBlockAndUpdate(at, block.defaultBlockState());
                var storage = (TieredStorageEntity) level.getBlockEntity(at);
                String what = BuiltInRegistries.BLOCK.getKey(block).toString();
                h.assertTrue(storage.getContainerSize() == tier.slots(), what + " holds " + storage.getContainerSize());
                for (var side : new Direction[] {null, Direction.UP, Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
                    var handler = level.getCapability(Capabilities.ItemHandler.BLOCK, at, side);
                    h.assertTrue(handler != null && handler.getSlots() == tier.slots(), what + " exposes no full item handler on " + side);
                }
                var handler = level.getCapability(Capabilities.ItemHandler.BLOCK, at, Direction.UP);
                long moved = 0;
                for (int i = 0; i < tier.slots(); i++) moved += 64 - ItemHandlerHelper.insertItemStacked(handler, new ItemStack(Items.COBBLESTONE, 64), false).getCount();
                h.assertTrue(moved == 64L * tier.slots() && total(storage) == moved, what + " took " + moved);
                h.assertTrue(ItemHandlerHelper.insertItemStacked(handler, new ItemStack(Items.COBBLESTONE, 64), false).getCount() == 64,
                        what + " took more than its capacity");
                h.assertTrue(block.defaultBlockState().getAnalogOutputSignal(level, at) == 15, what + " full should read 15");
                storage.clearContent();
                h.assertTrue(level.getBlockState(at).getAnalogOutputSignal(level, at) == 0, what + " empty should read 0");
                // Unstackable items take a slot each.
                for (int i = 0; i < tier.slots(); i++)
                    h.assertTrue(ItemHandlerHelper.insertItemStacked(handler, new ItemStack(Items.IRON_SWORD), false).isEmpty(), what + " refused sword " + i);
                h.assertTrue(!ItemHandlerHelper.insertItemStacked(handler, new ItemStack(Items.IRON_SWORD), false).isEmpty(), what + " took an extra sword");
                storage.clearContent();
                level.removeBlock(at, false);
            }
        }
        noDrops(h, at, "capacity checks");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 260)
    public static void hoppersKeepFeedingThroughAnUpgrade(GameTestHelper h) {
        var level = h.getLevel();
        var barrel = h.absolutePos(new BlockPos(2, 3, 2));
        var feed = barrel.above();
        var drain = barrel.below();
        var sink = drain.east();
        level.setBlockAndUpdate(barrel, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
        level.setBlockAndUpdate(feed, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        level.setBlockAndUpdate(drain, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.EAST));
        level.setBlockAndUpdate(sink, Blocks.CHEST.defaultBlockState());
        ((HopperBlockEntity) level.getBlockEntity(feed)).setItem(0, new ItemStack(Items.COBBLESTONE, 6));
        var upgraded = new boolean[1];
        h.onEachTick(() -> {
            long seen = 0;
            for (var pos : List.of(feed, barrel, drain, sink))
                if (level.getBlockEntity(pos) instanceof Container c) seen += total(c);
            if (seen != 6) h.fail("items were lost or duplicated: " + seen);
            // Upgrade once the first cobblestone has left the feed, while both hoppers are working. The drain pulls each
            // item out in the tick it arrives, so the barrel itself is seldom seen holding anything.
            if (!upgraded[0] && total((Container) level.getBlockEntity(feed)) < 6) {
                h.assertTrue(StorageUpgrade.upgrade(level, barrel, StorageTier.COPPER) == StorageUpgrade.Result.UPGRADED, "mid-transfer upgrade refused");
                upgraded[0] = true;
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(upgraded[0], "the barrel was never upgraded");
            h.assertTrue(total((Container) level.getBlockEntity(sink)) == 6, "the hoppers have not moved everything through the upgraded barrel");
        });
    }

    /** Find searches the whole storage on the server, marks every matching row, and Enter walks through them. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void findMarksEveryRowWithAMatchAndWalksThroughThem(GameTestHelper h) {
        var level = h.getLevel();
        var at = at(h);
        level.setBlockAndUpdate(at, TieredStorageContent.chest(StorageTier.DIAMOND).defaultBlockState());
        var storage = (TieredStorageEntity) level.getBlockEntity(at);
        var p = fitter(h);
        p.setPos(at.getX() + .5, at.getY(), at.getZ() + 1.5); // in reach, as a real viewer is
        var menu = new TieredStorageMenu(1, p.getInventory(), storage);
        p.containerMenu = menu;
        storage.setItem(3, new ItemStack(Items.EMERALD));             // row 0, on screen
        storage.setItem(60, new ItemStack(Items.COBBLESTONE, 9));     // row 6
        var wand = new ItemStack(Items.STICK);
        wand.set(DataComponents.CUSTOM_NAME, Component.literal("Emerald Wand"));
        storage.setItem(80, wand);                                    // row 8: found by the name a player sees
        storage.setItem(100, new ItemStack(Items.EMERALD_BLOCK, 2));  // row 11

        menu.find(p, "  EMER ");
        h.assertTrue(menu.foundRows() == (1 | 1 << 8 | 1 << 11), "rows marked for 'emer': " + Integer.toBinaryString(menu.foundRows()));
        h.assertTrue(menu.firstRow() == 0, "a match already on screen should not scroll");
        // Enter shows the next marked rows below the screen, then wraps to the top.
        h.assertTrue(menu.clickMenuButton(p, TieredStorageMenu.NEXT_FOUND) && menu.firstRow() == 6,
                "the next match should bring rows 8 and 11 on screen: " + menu.firstRow());
        h.assertTrue(menu.clickMenuButton(p, TieredStorageMenu.NEXT_FOUND) && menu.firstRow() == 0,
                "past the last match it should wrap to the first: " + menu.firstRow());

        // A query with nothing on screen scrolls to its first match.
        menu.find(p, "cobble");
        h.assertTrue(menu.foundRows() == 1 << 6 && menu.firstRow() == 6, "cobble: " + Integer.toBinaryString(menu.foundRows()) + " at " + menu.firstRow());
        // The marks follow the contents as they change.
        storage.setItem(60, ItemStack.EMPTY);
        storage.setItem(20, new ItemStack(Items.COBBLESTONE));
        menu.broadcastChanges();
        h.assertTrue(menu.foundRows() == 1 << 2, "marks did not follow the cobblestone: " + Integer.toBinaryString(menu.foundRows()));

        // No match: no marks and nowhere to go. An empty query clears.
        menu.find(p, "netherite");
        h.assertTrue(menu.foundRows() == 0 && !menu.clickMenuButton(p, TieredStorageMenu.NEXT_FOUND), "netherite matched something");
        menu.find(p, "emer");
        menu.find(p, "");
        h.assertTrue(menu.foundRows() == 0, "an empty query left marks");
        // Only the player looking at this screen can search it.
        var stranger = fitter(h);
        stranger.setPos(at.getX() + .5, at.getY(), at.getZ() - .5);
        menu.find(stranger, "emer");
        h.assertTrue(menu.foundRows() == 0, "another player searched a screen they don't have open");
        h.assertTrue(TieredStorageMenu.matches(wand, "wand") && !TieredStorageMenu.matches(ItemStack.EMPTY, "")
                && !TieredStorageMenu.matches(new ItemStack(Items.STONE), ""), "the shared match rule");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void theScreenScrollsQuickMovesAndSortsTheWholeStorage(GameTestHelper h) {
        var level = h.getLevel();
        var at = at(h);
        level.setBlockAndUpdate(at, TieredStorageContent.chest(StorageTier.DIAMOND).defaultBlockState());
        var storage = (TieredStorageEntity) level.getBlockEntity(at);
        var p = fitter(h);
        var menu = new TieredStorageMenu(1, p.getInventory(), storage);
        h.assertTrue(menu.rows() == 12 && menu.shownRows() == 6 && menu.positions() == 7, "a diamond chest shows 6 of 12 rows");
        h.assertTrue(storage.viewers() == 1, "opening the screen should count a viewer");
        storage.setItem(100, new ItemStack(Items.EMERALD, 3));
        h.assertTrue(menu.clickMenuButton(p, TieredStorageMenu.SCROLL + 6), "scrolling to the last rows was refused");
        h.assertTrue(menu.getSlot(100 - 54).getItem().is(Items.EMERALD), "row scrolling shows the wrong storage slots");
        h.assertTrue(!menu.clickMenuButton(p, TieredStorageMenu.SCROLL + 7), "scrolled past the last row");
        menu.clickMenuButton(p, TieredStorageMenu.SCROLL);

        // Shift-clicking from the player fills the whole storage, not just the rows on screen.
        for (int i = 0; i < storage.getContainerSize() - 1; i++)
            if (i != 100) storage.setItem(i, new ItemStack(Items.STONE, 64));
        int playerSlot = menu.shownRows() * 9; // first slot of the main inventory
        menu.getSlot(playerSlot).set(new ItemStack(Items.DIRT, 20));
        menu.quickMoveStack(p, playerSlot);
        h.assertTrue(storage.getItem(107).is(Items.DIRT) && storage.getItem(107).getCount() == 20,
                "shift-click did not reach the last, unseen slot: " + storage.getItem(107));

        // Sort merges partial stacks and orders by item, keeping every item.
        storage.clearContent();
        storage.setItem(3, new ItemStack(Items.COBBLESTONE, 10));
        storage.setItem(50, new ItemStack(Items.COBBLESTONE, 60));
        storage.setItem(90, new ItemStack(Items.COBBLESTONE, 64));
        storage.setItem(7, new ItemStack(Items.DIAMOND_SWORD));
        storage.setItem(70, new ItemStack(Items.ANDESITE, 5));
        menu.clickMenuButton(p, TieredStorageMenu.SORT);
        h.assertTrue(storage.getItem(0).is(Items.ANDESITE) && storage.getItem(0).getCount() == 5
                && storage.getItem(1).is(Items.COBBLESTONE) && storage.getItem(1).getCount() == 64
                && storage.getItem(2).is(Items.COBBLESTONE) && storage.getItem(2).getCount() == 64
                && storage.getItem(3).is(Items.COBBLESTONE) && storage.getItem(3).getCount() == 6
                && storage.getItem(4).is(Items.DIAMOND_SWORD) && total(storage) == 140,
                "sorting gave " + storage.getItem(0) + ", " + storage.getItem(1) + ", " + storage.getItem(2) + ", "
                        + storage.getItem(3) + ", " + storage.getItem(4) + " (total " + total(storage) + ")");
        menu.removed(p);
        h.assertTrue(storage.viewers() == 0, "closing the screen should release the viewer");
        storage.clearContent();
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void storageSavesAndBreaksLikeVanilla(GameTestHelper h) {
        var level = h.getLevel();
        var at = at(h);
        level.setBlockAndUpdate(at, TieredStorageContent.barrel(StorageTier.GOLD).defaultBlockState());
        var storage = (TieredStorageEntity) level.getBlockEntity(at);
        storage.applyComponents(DataComponentMap.EMPTY, DataComponentPatch.builder().set(DataComponents.CUSTOM_NAME, Component.literal("Grain")).build());
        for (int i = 0; i < storage.getContainerSize(); i += 10) storage.setItem(i, new ItemStack(Items.WHEAT, i % 64 + 1));
        long held = total(storage);
        var saved = storage.saveWithFullMetadata(level.registryAccess());
        var loaded = BlockEntity.loadStatic(at, level.getBlockState(at), saved, level.registryAccess());
        h.assertTrue(loaded instanceof TieredStorageEntity copy && copy.getContainerSize() == 81 && total(copy) == held
                && copy.getItem(80).getCount() == 17 && "Grain".equals(copy.getCustomName().getString()), "saving lost contents or the name");
        level.destroyBlock(at, true);
        long dropped = 0;
        boolean namedBarrel = false;
        for (var drop : level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(3))) {
            var stack = drop.getItem();
            if (stack.is(Items.WHEAT)) dropped += stack.getCount();
            if (stack.is(TieredStorageContent.barrel(StorageTier.GOLD).asItem()) && "Grain".equals(stack.getHoverName().getString())) namedBarrel = true;
            drop.discard();
        }
        h.assertTrue(dropped == held, "breaking dropped " + dropped + " of " + held + " wheat");
        h.assertTrue(namedBarrel, "breaking should drop the named barrel");
        h.succeed();
    }

    /** The one recipe for a grid, crafted. */
    private static ItemStack crafted(GameTestHelper h, String what, ItemStack[] cells) {
        var level = h.getLevel();
        var input = CraftingInput.of(3, 3, Arrays.asList(cells));
        var found = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, input, level);
        h.assertTrue(found.size() == 1, what + " should match one recipe but matched " + found.stream().map(r -> r.id().toString()).toList());
        return found.get(0).value().assemble(input, level.registryAccess());
    }

    /**
     * #426: eight of one non-anchor metal give that metal's finish, for chests, barrels and kits alike. Anchor and
     * mixed rings record nothing, so they keep the tier's look and stack together.
     */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void aSingleMetalRingRecordsItsFinishAndOthersDoNot(GameTestHelper h) {
        var finishComponent = TieredStorageContent.FINISH.get();
        for (var tier : List.of(StorageTier.COPPER, StorageTier.IRON, StorageTier.GOLD)) {
            var metals = METALS.get(tier).stream().map(TieredStorageGameTests::item).toList();
            var finishes = Arrays.stream(StorageFinish.values()).filter(f -> f.tier() == tier).toList();
            var previous = tier.previous();
            var chestCentre = previous == StorageTier.WOOD ? of(Blocks.CHEST) : of(TieredStorageContent.chest(previous));
            var barrelCentre = previous == StorageTier.WOOD ? of(Blocks.BARREL) : of(TieredStorageContent.barrel(previous));
            for (var centre : List.of(chestCentre, barrelCentre, ItemStack.EMPTY)) {
                String what = tier.id() + " ring round " + (centre.isEmpty() ? "nothing" : centre.getItem());
                for (int m = 0; m < 3; m++) {
                    var made = crafted(h, what + " of " + metals.get(m), ring(centre.copy(), metals.get(m)));
                    var expected = m == 0 ? null : finishes.get(m - 1);
                    h.assertTrue(made.get(finishComponent) == expected, what + " of " + metals.get(m) + " gave " + made.get(finishComponent));
                }
                var mixed = crafted(h, what + " mixed", ring(centre.copy(), metals.get(1), metals.get(2)));
                var anchor = crafted(h, what + " anchor", ring(centre.copy(), metals.get(0)));
                h.assertTrue(mixed.get(finishComponent) == null && ItemStack.isSameItemSameComponents(mixed, anchor),
                        what + ": a mixed ring should look and stack like an anchor ring");
                var nearly = ring(centre.copy(), metals.get(1));
                nearly[8] = new ItemStack(metals.get(0));
                h.assertTrue(crafted(h, what + " with one odd ingot", nearly).get(finishComponent) == null, what + ": one odd ingot still gave a finish");
            }
        }
        h.assertTrue(crafted(h, "diamond chest", diamondRing(of(TieredStorageContent.chest(StorageTier.GOLD)))).get(finishComponent) == null,
                "a Diamond chest has no finish to record");
        h.succeed();
    }

    private static InteractionResult useKit(ServerPlayer p, ItemStack kit, BlockPos at) {
        p.setItemInHand(InteractionHand.MAIN_HAND, kit);
        return kit.onItemUseFirst(new UseOnContext(p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false)));
    }

    /** #426: the finish goes from item to block, survives saves, reaches clients, follows kits and comes back when broken. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void aFinishTravelsWithTheContainer(GameTestHelper h) {
        var level = h.getLevel();
        var registries = level.registryAccess();
        var finishComponent = TieredStorageContent.FINISH.get();
        var at = at(h);
        var p = fitter(h);

        var bronze = new ItemStack(TieredStorageContent.chest(StorageTier.IRON));
        bronze.set(finishComponent, StorageFinish.BRONZE);
        var lines = new ArrayList<Component>();
        bronze.getItem().appendHoverText(bronze, Item.TooltipContext.of(level), lines, net.minecraft.world.item.TooltipFlag.NORMAL);
        h.assertTrue(lines.stream().anyMatch(line -> line.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                && t.getKey().equals("tooltip.coppermine.tiered_storage.finish")), "the tooltip should name the finish: " + lines);

        // Placing applies the item's components, as BlockItem does.
        level.setBlockAndUpdate(at, TieredStorageContent.chest(StorageTier.IRON).defaultBlockState());
        var chest = (TieredStorageEntity) level.getBlockEntity(at);
        chest.applyComponentsFromItemStack(bronze);
        h.assertTrue(chest.finish() == StorageFinish.BRONZE, "placing lost the finish");
        h.assertTrue("bronze".equals(chest.getUpdateTag(registries).getString("Finish")) && !chest.getUpdateTag(registries).contains("Items"),
                "clients should get the finish and not the contents: " + chest.getUpdateTag(registries));
        var loaded = BlockEntity.loadStatic(at, level.getBlockState(at), chest.saveWithFullMetadata(registries), registries);
        h.assertTrue(loaded instanceof TieredStorageEntity copy && copy.finish() == StorageFinish.BRONZE, "saving lost the finish");

        // A steel Gold kit makes a steel Gold chest; a plain Diamond kit gives the Diamond look.
        var steelKit = new ItemStack(TieredStorageContent.kit(StorageTier.GOLD));
        steelKit.set(finishComponent, StorageFinish.STEEL);
        useKit(p, steelKit, at);
        h.assertTrue(level.getBlockState(at).is(TieredStorageContent.chest(StorageTier.GOLD))
                && ((TieredStorageEntity) level.getBlockEntity(at)).finish() == StorageFinish.STEEL, "a steel kit should give a steel finish");
        useKit(p, StorageTier.DIAMOND, at, 1);
        h.assertTrue(level.getBlockState(at).is(TieredStorageContent.chest(StorageTier.DIAMOND))
                && ((TieredStorageEntity) level.getBlockEntity(at)).finish() == null, "a plain kit should give the tier's own look");

        // Another tier's finish never sticks.
        var barrelAt = at.east(2);
        level.setBlockAndUpdate(barrelAt, TieredStorageContent.barrel(StorageTier.IRON).defaultBlockState());
        h.assertTrue(StorageUpgrade.upgrade(level, barrelAt, StorageTier.GOLD, StorageFinish.BRONZE) == StorageUpgrade.Result.UPGRADED
                && ((TieredStorageEntity) level.getBlockEntity(barrelAt)).finish() == null, "a bronze finish stuck to a Gold barrel");
        var barrel = (TieredStorageEntity) level.getBlockEntity(barrelAt);
        barrel.setFinish(StorageFinish.BRONZE);
        h.assertTrue(barrel.finish() == null, "setFinish accepted another tier's finish");

        // Breaking drops the container with its finish.
        barrel.setFinish(StorageFinish.ROSE_GOLD);
        level.destroyBlock(barrelAt, true);
        boolean roseGold = false;
        for (var drop : level.getEntitiesOfClass(ItemEntity.class, new AABB(barrelAt).inflate(3))) {
            if (drop.getItem().is(TieredStorageContent.barrel(StorageTier.GOLD).asItem()))
                roseGold = drop.getItem().get(finishComponent) == StorageFinish.ROSE_GOLD;
            drop.discard();
        }
        h.assertTrue(roseGold, "breaking a rose gold barrel should drop a rose gold barrel");
        h.succeed();
    }
}
