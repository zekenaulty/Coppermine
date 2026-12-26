package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.attachment.AttachmentHolder;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Compressed fuel in furnaces, smokers and blast furnaces (#379). */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class CompressedFuelGameTests {
    private static Item dust() {
        return BuiltInRegistries.ITEM.get(Copperline.id("coal_dust"));
    }

    private static ItemStack block(Item base, int tier) {
        return new ItemStack(ResourceCompression.tierItem(base, tier));
    }

    /** A furnace with something to cook, driven one fuel take at a time. */
    private record Kiln(GameTestHelper h, BlockPos pos, AbstractFurnaceBlockEntity furnace, AbstractContainerMenu menu) {
        static Kiln at(GameTestHelper h, BlockPos local, Block block, Item input) {
            h.setBlock(local, block);
            var pos = h.absolutePos(local);
            var furnace = (AbstractFurnaceBlockEntity) h.getLevel().getBlockEntity(pos);
            var player = h.makeMockPlayer(GameType.SURVIVAL);
            var kiln = new Kiln(h, pos, furnace, furnace.createMenu(0, player.getInventory(), player));
            furnace.setItem(0, new ItemStack(input, 64));
            return kiln;
        }

        /** Lets the flame go out and runs one furnace tick: the new burn, or 0 when the furnace stays out. */
        int draw() {
            menu.setData(0, 0);
            furnace.getItem(0).setCount(64);
            AbstractFurnaceBlockEntity.serverTick(h.getLevel(), pos, h.getLevel().getBlockState(pos), furnace);
            return furnace.saveCustomOnly(h.getLevel().registryAccess()).getInt("BurnTime");
        }

        long reserve() {
            return CompressedFuel.reserve(furnace).units();
        }

        /** What one {@code fuel} item burns for in this kind of furnace, measured in a plain furnace beside it. */
        static int plainBurn(GameTestHelper h, BlockPos local, Block block, Item input, ItemStack fuel) {
            var plain = at(h, local, block, input);
            plain.furnace.setItem(1, fuel.copy());
            int burn = plain.draw();
            h.assertTrue(burn > 0 && plain.furnace.getItem(1).getCount() == fuel.getCount() - 1,
                "the plain " + fuel + " did not light the reference " + block);
            return burn;
        }
    }

    @GameTest(template = "test_room")
    public static void aCompressedBlockBurnsOnceForEveryBaseItemItHolds(GameTestHelper h) {
        int burn = Kiln.plainBurn(h, new BlockPos(1, 2, 1), Blocks.FURNACE, Items.RAW_IRON, new ItemStack(Items.COAL_BLOCK));
        h.assertTrue(burn == 16000, "a coal block should burn 16000 ticks in a furnace, got " + burn);
        for (int tier = 1; tier <= 3; tier++) {
            var kiln = Kiln.at(h, new BlockPos(1 + 2 * tier, 2, 1), Blocks.FURNACE, Items.RAW_IRON);
            kiln.furnace.setItem(1, block(Items.COAL_BLOCK, tier));
            long units = ResourceCompression.units(kiln.furnace.getItem(1));
            h.assertTrue(units == ResourceCompression.power(tier), "tier " + tier + " holds " + units + " coal blocks");
            for (long n = 1; n <= units; n++) {
                int got = kiln.draw();
                if (got != burn || kiln.reserve() != units - n || !kiln.furnace.getItem(1).isEmpty())
                    throw new AssertionError("tier " + tier + " take " + n + ": burn " + got + ", reserve " + kiln.reserve()
                        + ", fuel slot " + kiln.furnace.getItem(1));
            }
            h.assertTrue(kiln.draw() == 0 && !CompressedFuel.hasReserve(kiln.furnace),
                "a tier " + tier + " block burned past its " + units + " coal blocks");
        }
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void smokersAndBlastFurnacesBurnEachBaseItemByTheirOwnRules(GameTestHelper h) {
        record Case(Block block, Item input, Item base) {}
        var cases = new Case[] {
            new Case(Blocks.SMOKER, Items.BEEF, Items.CHARCOAL),
            new Case(Blocks.BLAST_FURNACE, Items.RAW_IRON, dust()),
            new Case(Blocks.FURNACE, Items.RAW_IRON, dust()),
            new Case(Blocks.BLAST_FURNACE, Items.RAW_IRON, Items.COAL_BLOCK)};
        int x = 1;
        for (var c : cases) {
            int burn = Kiln.plainBurn(h, new BlockPos(x, 2, 1), c.block, c.input, new ItemStack(c.base));
            var kiln = Kiln.at(h, new BlockPos(x, 2, 3), c.block, c.input);
            kiln.furnace.setItem(1, block(c.base, 1));
            for (int n = 1; n <= 9; n++) {
                int got = kiln.draw();
                h.assertTrue(got == burn, c.block + " burned compressed " + c.base + " take " + n + " for " + got + ", not " + burn);
            }
            h.assertTrue(kiln.draw() == 0, c.block + " burned compressed " + c.base + " for more than nine " + c.base);
            x += 2;
        }
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void theReserveBurnsFirstAndAnIdleFurnaceKeepsIt(GameTestHelper h) {
        var kiln = Kiln.at(h, new BlockPos(2, 2, 2), Blocks.FURNACE, Items.RAW_IRON);
        kiln.furnace.setItem(1, block(Items.COAL_BLOCK, 1));
        h.assertTrue(kiln.draw() == 16000 && kiln.reserve() == 8, "the first take should leave eight coal blocks");

        // Nothing to cook: the furnace goes out and keeps its reserve, as vanilla keeps unburned fuel.
        kiln.furnace.setItem(0, ItemStack.EMPTY);
        kiln.menu.setData(0, 0);
        AbstractFurnaceBlockEntity.serverTick(h.getLevel(), kiln.pos, h.getLevel().getBlockState(kiln.pos), kiln.furnace);
        h.assertTrue(kiln.reserve() == 8, "an idle furnace spent its reserve");
        kiln.furnace.setItem(0, new ItemStack(Items.RAW_IRON, 64));

        // The reserve burns before the fuel slot, and a lava bucket waiting there keeps its lava until then.
        kiln.furnace.setItem(1, new ItemStack(Items.LAVA_BUCKET));
        for (int n = 1; n <= 8; n++) {
            int got = kiln.draw();
            h.assertTrue(got == 16000 && kiln.furnace.getItem(1).is(Items.LAVA_BUCKET),
                "reserve take " + n + " burned " + got + " and left " + kiln.furnace.getItem(1));
        }
        h.assertTrue(kiln.draw() == 20000 && kiln.furnace.getItem(1).is(Items.BUCKET) && !CompressedFuel.hasReserve(kiln.furnace),
            "the lava bucket should burn once the reserve is gone");

        // Two blocks in the slot burn one after the other with no gap.
        kiln.furnace.setItem(1, block(Items.COAL_BLOCK, 1).copyWithCount(2));
        for (int n = 1; n <= 18; n++) {
            int got = kiln.draw();
            int left = n < 10 ? 1 : 0;
            h.assertTrue(got == 16000 && kiln.furnace.getItem(1).getCount() == left,
                "rollover take " + n + " burned " + got + " with " + kiln.furnace.getItem(1) + " left");
        }
        h.assertTrue(kiln.draw() == 0, "two blocks burned for more than eighteen coal blocks");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void onlyFurnacesTakeCompressedFuelAndOnlyWhereTheBaseBurns(GameTestHelper h) {
        for (var item : BuiltInRegistries.ITEM) {
            var stack = item.getDefaultInstance();
            if (ResourceCompression.tier(stack) == 0) continue;
            for (var type : new RecipeType<?>[] {null, RecipeType.SMELTING, RecipeType.SMOKING, RecipeType.BLASTING})
                h.assertTrue(stack.getBurnTime(type) == 0, stack + " reports its own burn time for " + type
                    + ", so other burners would take it");
            h.assertTrue(CompressedFuel.burns(stack, RecipeType.SMELTING)
                    == new ItemStack(ResourceCompression.base(stack)).getBurnTime(RecipeType.SMELTING) > 0,
                stack + " is fuel unlike its base");
        }
        for (var base : new Item[] {Items.COAL_BLOCK, Items.CHARCOAL, dust()})
            for (int tier = 1; tier <= 9; tier++)
                h.assertTrue(CompressedFuel.burns(block(base, tier), RecipeType.SMELTING), "tier " + tier + " " + base + " is not fuel");

        var cobble = block(Items.COBBLESTONE, 1);
        var named = block(Items.COAL_BLOCK, 1);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Keepsake"));
        int x = 1;
        for (var kind : new Block[] {Blocks.FURNACE, Blocks.SMOKER, Blocks.BLAST_FURNACE}) {
            var kiln = Kiln.at(h, new BlockPos(x, 2, 1), kind, Items.RAW_IRON);
            var furnace = kiln.furnace;
            for (var fuel : new ItemStack[] {block(Items.COAL_BLOCK, 1), block(Items.COAL_BLOCK, 9), block(Items.CHARCOAL, 4), block(dust(), 2)})
                h.assertTrue(furnace.canPlaceItem(1, fuel) && kiln.menu.getSlot(1).mayPlace(fuel) && !furnace.canPlaceItem(2, fuel),
                    kind + " refuses " + fuel + " as fuel");
            for (var other : new ItemStack[] {cobble, named})
                h.assertTrue(!furnace.canPlaceItem(1, other) && !kiln.menu.getSlot(1).mayPlace(other), kind + " takes " + other + " as fuel");

            // Hoppers fill the fuel slot from the side with compressed fuel and nothing else.
            var left = HopperBlockEntity.addItem(null, furnace, cobble.copy(), Direction.NORTH);
            h.assertTrue(!left.isEmpty() && furnace.getItem(1).isEmpty(), "a hopper put compressed cobblestone in " + kind);
            left = HopperBlockEntity.addItem(null, furnace, block(Items.COAL_BLOCK, 2), Direction.NORTH);
            h.assertTrue(left.isEmpty() && furnace.getItem(1).is(ResourceCompression.tierItem(Items.COAL_BLOCK, 2)),
                "a hopper could not fuel " + kind + " with compressed coal");

            // Compressed cobblestone forced into the slot never lights the furnace.
            furnace.setItem(1, cobble.copy());
            h.assertTrue(kiln.draw() == 0 && furnace.getItem(1).getCount() == 1 && !CompressedFuel.hasReserve(furnace),
                kind + " burned compressed cobblestone");
            furnace.setItem(1, ItemStack.EMPTY);
            x += 2;
        }

        // Shift-click from the inventory sends compressed fuel to the fuel slot, and other blocks elsewhere.
        var kiln = Kiln.at(h, new BlockPos(1, 2, 4), Blocks.FURNACE, Items.RAW_IRON);
        kiln.furnace.setItem(0, ItemStack.EMPTY);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var menu = kiln.furnace.createMenu(1, player.getInventory(), player);
        player.getInventory().setItem(0, block(Items.CHARCOAL, 1).copyWithCount(5));
        menu.quickMoveStack(player, 30);
        h.assertTrue(kiln.furnace.getItem(1).is(ResourceCompression.tierItem(Items.CHARCOAL, 1)) && kiln.furnace.getItem(1).getCount() == 5,
            "shift-click left compressed charcoal out of the fuel slot: " + kiln.furnace.getItem(1));
        kiln.furnace.setItem(1, ItemStack.EMPTY);
        player.getInventory().setItem(0, cobble.copy());
        menu.quickMoveStack(player, 30);
        h.assertTrue(kiln.furnace.getItem(1).isEmpty() && kiln.furnace.getItem(0).isEmpty(),
            "shift-click put compressed cobblestone in the furnace");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void changeAddsUpExactlyForEveryFamilyAtEveryTier(GameTestHelper h) {
        var bases = new java.util.LinkedHashSet<Item>();
        for (var item : BuiltInRegistries.ITEM) {
            var base = ResourceCompression.base(item.getDefaultInstance());
            if (base != null) bases.add(base);
        }
        h.assertTrue(bases.size() >= 80, "expected every compression family, found " + bases.size());
        var amounts = new java.util.ArrayList<Long>(java.util.List.of(0L, 1L, 8L, 9L, 80L, 1000L));
        for (int tier = 1; tier <= 9; tier++) amounts.add(ResourceCompression.power(tier) - 1);
        amounts.add(64 * ResourceCompression.power(9) - 1);
        amounts.add(64 * ResourceCompression.power(9));
        for (var base : bases) {
            h.assertTrue(ResourceCompression.topTier(base) == 9, base + " has " + ResourceCompression.topTier(base) + " tiers");
            for (long amount : amounts) {
                long sum = 0;
                int lastTier = Integer.MAX_VALUE;
                var perTier = new long[10];
                for (var stack : ResourceCompression.denominations(base, amount)) {
                    int tier = stack.is(base) ? 0 : ResourceCompression.tier(stack);
                    h.assertTrue((tier > 0 ? ResourceCompression.base(stack) == base : stack.is(base))
                            && stack.getCount() >= 1 && stack.getCount() <= stack.getMaxStackSize() && tier <= lastTier,
                        "bad change stack " + stack + " for " + amount + " " + base);
                    lastTier = tier;
                    perTier[tier] += stack.getCount();
                    sum = Math.addExact(sum, Math.multiplyExact(ResourceCompression.power(tier), (long) stack.getCount()));
                }
                for (int tier = 0; tier < 9; tier++)
                    h.assertTrue(perTier[tier] < 9, amount + " " + base + " as change holds " + perTier[tier] + " of tier " + tier);
                h.assertTrue(sum == amount, amount + " " + base + " came back as " + sum);
            }
        }
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void aFurnaceSavesItsReserveAndDropsItExactlyWhenBroken(GameTestHelper h) {
        var registries = h.getLevel().registryAccess();
        var idle = Kiln.at(h, new BlockPos(5, 2, 5), Blocks.FURNACE, Items.RAW_IRON);
        h.assertTrue(!idle.furnace.saveWithFullMetadata(registries).getCompound(AttachmentHolder.ATTACHMENTS_NBT_KEY)
            .contains("coppermine:fuel_reserve"), "a furnace with no reserve saves one");

        var kiln = Kiln.at(h, new BlockPos(2, 2, 2), Blocks.FURNACE, Items.RAW_IRON);
        kiln.furnace.setItem(1, block(Items.COAL_BLOCK, 9));
        kiln.draw();
        kiln.draw();
        long held = ResourceCompression.power(9) - 2;
        h.assertTrue(kiln.reserve() == held && kiln.furnace.getItem(1).isEmpty(),
            "two takes from a tier 9 block should leave " + held + ", got " + kiln.reserve());

        var state = h.getLevel().getBlockState(kiln.pos);
        var copy = BlockEntity.loadStatic(kiln.pos, state, kiln.furnace.saveWithFullMetadata(registries), registries);
        h.assertTrue(copy instanceof AbstractFurnaceBlockEntity loaded && CompressedFuel.reserve(loaded).equals(CompressedFuel.reserve(kiln.furnace)),
            "the reserve did not survive a save and load");

        // Lighting the furnace swaps its block state; that must not count as breaking it.
        var near = new AABB(kiln.pos).inflate(1.5);
        h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, near).isEmpty(), "the furnace dropped items while lit");

        h.getLevel().destroyBlock(kiln.pos, true);
        long dropped = 0;
        int stacks = 0;
        for (var drop : h.getLevel().getEntitiesOfClass(ItemEntity.class, near)) {
            var stack = drop.getItem();
            if (stack.is(Items.COAL_BLOCK)) dropped += stack.getCount();
            else if (ResourceCompression.base(stack) == Items.COAL_BLOCK) dropped += ResourceCompression.units(stack) * stack.getCount();
            else continue;
            stacks++;
            drop.discard();
        }
        h.assertTrue(dropped == held, "breaking the furnace returned " + dropped + " coal blocks, not " + held);
        h.assertTrue(stacks == 9, "the reserve should drop as eight of each tier from 8 down and seven coal blocks, got " + stacks + " stacks");
        h.assertTrue(!CompressedFuel.hasReserve(kiln.furnace), "the broken furnace kept its reserve");
        h.succeed();
    }

    /**
     * The owner found the reserve hard to see in play (#379). Compressed fuel says how it burns on its tooltip, nothing
     * else does, and Jade's reserve lines name the count and that breaking returns it. Each matches the lang file.
     */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void compressedFuelExplainsItsReserve(GameTestHelper h) throws Exception {
        for (var base : new Item[] {Items.COAL_BLOCK, Items.CHARCOAL, Items.COBBLESTONE, Items.IRON_BLOCK}) {
            var stack = block(base, 2);
            var lines = new java.util.ArrayList<Component>();
            stack.getItem().appendHoverText(stack, Item.TooltipContext.EMPTY, lines, net.minecraft.world.item.TooltipFlag.Default.NORMAL);
            boolean shown = lines.stream().anyMatch(line -> line.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                    && t.getKey().equals(CompressedFuel.FUEL_KEY));
            h.assertTrue(shown == CompressedFuel.burns(stack, RecipeType.SMELTING), base + (shown ? " shows" : " lacks") + " the fuel line");
        }
        h.assertTrue(CompressedFuel.burns(block(Items.CHARCOAL, 1), RecipeType.SMELTING)
                && !CompressedFuel.burns(block(Items.IRON_BLOCK, 1), RecipeType.SMELTING), "charcoal should burn and iron should not");
        var reserve = CompressedFuel.reserveLines(Items.CHARCOAL, 7);
        h.assertTrue(reserve.size() == 2 && reserve.getFirst().getString().equals("Fuel reserve: 7 × " + new ItemStack(Items.CHARCOAL).getHoverName().getString()),
                "unexpected reserve lines " + reserve.stream().map(Component::getString).toList());
        h.assertTrue(CompressedFuel.reserveLines(Items.CHARCOAL, 0).isEmpty() && CompressedFuel.reserveLines(Items.AIR, 5).isEmpty(),
                "an empty reserve should show nothing");
        try (var in = CompressedFuelGameTests.class.getResourceAsStream("/assets/coppermine/lang/en_us.json")) {
            h.assertTrue(in != null, "the English lang file is not on the classpath");
            var lang = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            for (var pair : java.util.List.of(java.util.List.of(CompressedFuel.FUEL_KEY, CompressedFuel.FUEL), java.util.List.of(CompressedFuel.RESERVE_KEY, CompressedFuel.RESERVE_TEXT),
                    java.util.List.of(CompressedFuel.RESERVE_BREAK_KEY, CompressedFuel.RESERVE_BREAK)))
                h.assertTrue(lang.has(pair.get(0)) && lang.get(pair.get(0)).getAsString().equals(pair.get(1)), pair.get(0) + " differs from its fallback");
            // Jade asserts every provider has a config name; without one a development client fails to open screens.
            h.assertTrue(lang.has("config.jade.plugin_coppermine.fuel_reserve"), "the Jade fuel reserve provider has no config name");
        }
        h.succeed();
    }

    /** Stock a companion packed itself is ordinary compressed stock: it fuels a furnace and pays for gear (#379). */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void stockACompanionPackedFuelsAFurnaceAndPaysForGear(GameTestHelper h) {
        var kit = CompanionContent.TYPE.get().create(h.getLevel()).workshop();
        // 81 of each: nine storage blocks, then one compressed block.
        var loose = new Item[] {Items.COAL, Items.COPPER_INGOT};
        for (int i = 0; i < loose.length; i++) {
            kit.cargo.setStackInSlot(2 * i, new ItemStack(loose[i], 64));
            kit.cargo.setStackInSlot(2 * i + 1, new ItemStack(loose[i], 17));
        }
        int turns = 0;
        while (CompanionLogistics.compress(kit)) h.assertTrue(++turns <= 4, "the companion packed more than four batches");
        var dest = new ProjectTableGameTests.Bench(h).table;
        while (CompanionLogistics.unload(kit, dest)) h.assertTrue(++turns <= 8, "the companion never finished unloading");
        var coal = take(h, dest, block(Items.COAL_BLOCK, 1));
        var copper = take(h, dest, block(Items.COPPER_BLOCK, 1));

        // A hopper loads the coal, and it burns as nine coal blocks.
        var kiln = Kiln.at(h, new BlockPos(6, 2, 6), Blocks.FURNACE, Items.RAW_IRON);
        h.assertTrue(HopperBlockEntity.addItem(null, kiln.furnace, coal, Direction.NORTH).isEmpty(), "a hopper refused the companion's coal");
        for (int n = 1; n <= 9; n++) {
            int burn = kiln.draw();
            h.assertTrue(burn == 16000 && kiln.reserve() == 9 - n, "coal block " + n + " burned " + burn + ", reserve " + kiln.reserve());
        }
        h.assertTrue(kiln.draw() == 0, "the companion's coal burned past its nine coal blocks");

        // The bench takes the copper for what 81 ingots would buy, and quotes the rest as change.
        var gear = new ItemStack(FlintlockContent.PISTOL.get());
        PistolProgression.identify(gear);
        var byIngot = ToolmakingMenu.quote(gear, new ItemStack(Items.COPPER_INGOT, 81), null, true, true, false);
        var byBlock = ToolmakingMenu.quote(gear, copper, null, true, true, false);
        h.assertTrue(byIngot.materialUse() > 0 && ItemStack.matches(byBlock.result(), byIngot.result()) && byBlock.materialUse() == 1
                && byBlock.change() == 81 - byIngot.materialUse(),
            "the companion's copper used " + byBlock.materialUse() + " and returned " + byBlock.change() + " after " + byIngot.materialUse());
        h.succeed();
    }

    /** The one item like {@code wanted} the table holds, taken out the way automation does. */
    private static ItemStack take(GameTestHelper h, ProjectTableEntity table, ItemStack wanted) {
        h.assertTrue(table.physicalSupply(wanted) == 1, "the table holds " + table.physicalSupply(wanted) + " of " + wanted);
        for (int s = table.nextSupplySlot(ProjectTableEntity.GRID); s >= 0; s = table.nextSupplySlot(s + 1))
            if (ItemStack.isSameItemSameComponents(wanted, table.drawerPreview(s))) return table.withdrawAutomated(s, 1, false);
        throw new AssertionError("no slot shows " + wanted);
    }
}
