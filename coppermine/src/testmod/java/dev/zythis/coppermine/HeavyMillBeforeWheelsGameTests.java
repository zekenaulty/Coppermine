package dev.zythis.coppermine;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.base.DirectionalAxisKineticBlock;
import com.simibubi.create.content.kinetics.base.HorizontalAxisKineticBlock;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.saw.SawBlockEntity;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * #432: an Industrial Heavy Water Mill built from nothing on Expert and on Extreme, before any Crushing Wheels.
 *
 * <p>A fresh player starts with only gathered materials: logs, andesite, iron and copper ingots, and water buckets.
 * Every part is made through the profile's own recipe when the profile ships one, and otherwise through the live
 * recipe, checked against what a crafting grid would really make. The player earns the heavy plans on a rig of their
 * own (four large water wheels and six doubling stages read on a gauge), and the Project Table refuses those plans
 * before that lesson. Then the table fabricates 16 Heavy, 4 Advanced and 1 Industrial Heavy Water Mill, and the
 * fabricated mill drives a load. Fixtures that are not part of the build are reported separately.
 */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class HeavyMillBeforeWheelsGameTests {
    private static final String MARKER = "COPPERMINE-MEASURE ";
    private static final int RPM = 256, HEAVY = 16, ADVANCED = 4;

    private static Item item(String id) {
        var found = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        if (found == Items.AIR) throw new IllegalStateException("no item " + id);
        return found;
    }

    private static String name(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    private static void log(Map<String, Object> report) {
        LogUtils.getLogger().info(MARKER + new GsonBuilder().disableHtmlEscaping().create().toJson(report));
    }

    // ---------------- the workshop: a stock of items, made only through recipes ----------------

    /** Picked up in the world, not crafted: every other item in the build comes from a recipe or a bucket filled with water. */
    private static final Set<Item> GATHERED = Set.of(Items.OAK_LOG, Items.ANDESITE, Items.IRON_INGOT, Items.COPPER_INGOT);

    /** How each part is made. A profile file with the same id replaces the live recipe. */
    private static Map<Item, String> routes() {
        var r = new LinkedHashMap<Item, String>();
        r.put(Items.OAK_PLANKS, "minecraft:oak_planks");
        r.put(Items.OAK_SLAB, "minecraft:oak_slab");
        r.put(Items.IRON_NUGGET, "minecraft:iron_nugget");
        r.put(Items.IRON_BLOCK, "minecraft:iron_block");
        r.put(Items.CRAFTING_TABLE, "minecraft:crafting_table");
        r.put(Items.BARREL, "minecraft:barrel");
        r.put(Items.BUCKET, "minecraft:bucket");
        r.put(AllItems.ANDESITE_ALLOY.get(), "create:crafting/materials/andesite_alloy");
        r.put(AllBlocks.SHAFT.asItem(), "create:crafting/kinetics/shaft");
        r.put(AllBlocks.COGWHEEL.asItem(), "create:crafting/kinetics/cogwheel");
        r.put(AllBlocks.LARGE_COGWHEEL.asItem(), "create:crafting/kinetics/large_cogwheel");
        r.put(AllBlocks.WATER_WHEEL.asItem(), "create:crafting/kinetics/water_wheel");
        r.put(AllBlocks.LARGE_WATER_WHEEL.asItem(), "create:crafting/kinetics/large_water_wheel");
        r.put(AllBlocks.ANDESITE_CASING.asItem(), "create:item_application/andesite_casing_from_log");
        r.put(AllBlocks.GEARBOX.asItem(), "create:crafting/kinetics/gearbox");
        r.put(AllBlocks.MECHANICAL_PRESS.asItem(), "create:crafting/kinetics/mechanical_press");
        r.put(AllBlocks.MECHANICAL_SAW.asItem(), "create:crafting/kinetics/mechanical_saw");
        r.put(AllItems.IRON_SHEET.get(), "create:pressing/iron_ingot");
        r.put(AllItems.COPPER_SHEET.get(), "create:pressing/copper_ingot");
        r.put(item("coppermine:pressure_frame"), "coppermine:industry/pressure_frame");
        r.put(item("coppermine:mill_bushing"), "coppermine:industry/mill_bushing");
        r.put(item("coppermine:mill_gear_stage"), "coppermine:mill_gear_stage");
        r.put(item("coppermine:five_stage_gear_train"), "coppermine:five_stage_gear_train");
        r.put(item("coppermine:six_stage_gear_train"), "coppermine:six_stage_gear_train");
        r.put(item("coppermine:project_table"), "coppermine:project_table");
        return r;
    }

    /** The member of a tag every profile uses, so profiles compare like for like. */
    private static List<Item> preferred() {
        return List.of(Items.OAK_PLANKS, Items.OAK_SLAB, Items.STRIPPED_OAK_LOG, Items.OAK_LOG, Items.IRON_NUGGET,
                Items.IRON_INGOT, Items.COPPER_INGOT, Items.ANDESITE, AllItems.IRON_SHEET.get(), AllItems.COPPER_SHEET.get());
    }

    static final class Workshop {
        final GameTestHelper h;
        final ServerLevel level;
        final IndustrialProfile profile;
        final Map<Item, String> routes = routes();
        final Map<Item, Integer> stock = new HashMap<>();
        /** Workshop tools in use. They never go back into the stock, so no recipe can consume them. */
        final Set<Item> bench = new java.util.HashSet<>();
        final Map<String, Recipe<?>> recipes = new HashMap<>();
        final Set<String> overrides = new TreeSet<>(), live = new TreeSet<>();
        final Map<String, Integer> gathered = new TreeMap<>(), crafted = new TreeMap<>(), work = new TreeMap<>();

        Workshop(GameTestHelper h, IndustrialProfile profile) {
            this.h = h;
            this.level = h.getLevel();
            this.profile = profile;
        }

        int has(Item item) {
            return stock.getOrDefault(item, 0);
        }

        void add(Item item, int count) {
            stock.merge(item, count, Integer::sum);
        }

        void use(Item item, int count) {
            while (has(item) < count) make(item);
            stock.merge(item, -count, Integer::sum);
        }

        private void make(Item item) {
            h.assertTrue(item != AllBlocks.CRUSHING_WHEEL.asItem(), "the build reached for a Crushing Wheel");
            if (GATHERED.contains(item)) {
                add(item, 1);
                gathered.merge(name(item), 1, Integer::sum);
                return;
            }
            if (item == Items.WATER_BUCKET) {
                use(Items.BUCKET, 1);
                add(item, 1);
                work.merge("bucket_filling", 1, Integer::sum);
                return;
            }
            if (item == Items.STRIPPED_OAK_LOG) {
                use(Items.OAK_LOG, 1);
                add(item, 1);
                work.merge("axe_stripping", 1, Integer::sum);
                return;
            }
            var id = routes.get(item);
            h.assertTrue(id != null, "no route to " + name(item));
            var recipe = recipe(id);
            if (recipe instanceof CraftingRecipe crafting) craft(id, crafting);
            else if (recipe instanceof ProcessingRecipe<?, ?> processing) process(id, processing);
            else h.fail(id + " is neither a crafting nor a processing recipe");
        }

        /** The profile's own recipe if it ships one, otherwise the live recipe. */
        Recipe<?> recipe(String id) {
            var known = recipes.get(id);
            if (known != null) return known;
            var key = ResourceLocation.parse(id);
            var file = Copperline.id("industrial_profiles/" + profile.id() + "/" + key.getNamespace() + "/" + key.getPath() + ".json");
            var resource = level.getServer().getResourceManager().getResource(file);
            Recipe<?> recipe;
            if (resource.isPresent()) {
                try (var reader = resource.get().openAsReader()) {
                    var ops = level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
                    recipe = Recipe.CODEC.parse(ops, JsonParser.parseReader(reader)).getOrThrow();
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
                overrides.add(id);
            } else {
                var holder = level.getRecipeManager().byKey(key);
                h.assertTrue(holder.isPresent(), "no live recipe " + id);
                recipe = holder.get().value();
                live.add(id);
            }
            recipes.put(id, recipe);
            return recipe;
        }

        private Item pick(Ingredient ingredient) {
            for (var item : preferred()) if (ingredient.test(new ItemStack(item))) return item;
            for (var item : routes.keySet()) if (ingredient.test(new ItemStack(item))) return item;
            for (var item : GATHERED) if (ingredient.test(new ItemStack(item))) return item;
            h.fail("no known way to supply " + Arrays.toString(ingredient.getItems()));
            return Items.AIR;
        }

        private void craft(String id, CraftingRecipe recipe) {
            var ingredients = recipe.getIngredients();
            int width, height;
            if (recipe instanceof ShapedRecipe shaped) {
                width = shaped.getWidth();
                height = shaped.getHeight();
            } else {
                width = Math.min(3, ingredients.size());
                height = (ingredients.size() + 2) / 3;
            }
            var grid = new ArrayList<ItemStack>();
            for (int i = 0; i < width * height; i++) {
                var ingredient = i < ingredients.size() ? ingredients.get(i) : Ingredient.EMPTY;
                if (ingredient.isEmpty()) {
                    grid.add(ItemStack.EMPTY);
                    continue;
                }
                var item = pick(ingredient);
                use(item, 1);
                grid.add(new ItemStack(item));
            }
            var input = CraftingInput.of(width, height, grid);
            h.assertTrue(recipe.matches(input, level), id + " refused the ingredients it lists");
            if (!overrides.contains(id)) {
                var found = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).map(r -> r.id().toString()).orElse("nothing");
                h.assertTrue(found.equals(id), "a grid laid out for " + id + " makes " + found);
            }
            var made = recipe.assemble(input, level.registryAccess());
            h.assertTrue(!made.isEmpty(), id + " made nothing");
            add(made.getItem(), made.getCount());
            for (var left : recipe.getRemainingItems(input)) if (!left.isEmpty()) add(left.getItem(), left.getCount());
            crafted.merge(id, 1, Integer::sum);
        }

        private void process(String id, ProcessingRecipe<?, ?> recipe) {
            var type = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType()).getPath();
            // The machine has to exist before its first job.
            if (type.equals("pressing")) h.assertTrue(bench.contains(AllBlocks.MECHANICAL_PRESS.asItem()), "pressed a sheet before making a press");
            if (type.equals("cutting")) h.assertTrue(bench.contains(AllBlocks.MECHANICAL_SAW.asItem()), "cut before making a saw");
            for (var ingredient : recipe.getIngredients()) use(pick(ingredient), 1);
            for (var out : recipe.getRollableResults()) {
                h.assertTrue(out.getChance() == 1f, id + " has a chance output; this build counts only certain ones");
                add(out.getStack().getItem(), out.getStack().getCount());
            }
            work.merge(type, 1, Integer::sum);
            crafted.merge(id, 1, Integer::sum);
        }
    }

    private static Map<String, Map<String, Integer>> bill(Workshop shop) {
        var out = new LinkedHashMap<String, Map<String, Integer>>();
        out.put("gathered", new TreeMap<>(shop.gathered));
        out.put("crafted", new TreeMap<>(shop.crafted));
        out.put("machine_work", new TreeMap<>(shop.work));
        return out;
    }

    private static Map<String, Integer> minus(Map<String, Integer> total, Map<String, Integer> before) {
        var out = new TreeMap<String, Integer>();
        total.forEach((k, v) -> {
            int left = v - before.getOrDefault(k, 0);
            if (left != 0) out.put(k, left);
        });
        return out;
    }

    // ---------------- the Project Table ----------------

    private record Table(ProjectTableEntity entity, ProjectTableMenu menu, ServerPlayer player) {}

    private static List<Item> heavyPattern() {
        var shaft = AllBlocks.SHAFT.asItem();
        var wheel = AllBlocks.LARGE_WATER_WHEEL.asItem();
        return List.of(shaft, wheel, shaft, wheel, item("coppermine:six_stage_gear_train"), wheel,
                AllBlocks.ANDESITE_CASING.asItem(), wheel, AllBlocks.GEARBOX.asItem());
    }

    private static List<Item> upgradePattern(Item mill) {
        var gearbox = AllBlocks.GEARBOX.asItem();
        var water = Items.WATER_BUCKET;
        return List.of(mill, water, mill, gearbox, water, gearbox, mill, water, mill);
    }

    private static void lay(Workshop shop, Table table, List<Item> pattern) {
        for (int i = 0; i < 9; i++) {
            shop.use(pattern.get(i), 1);
            table.entity().setItem(i, new ItemStack(pattern.get(i)));
        }
    }

    private static int buckets(ServerPlayer player) {
        int n = 0;
        for (var stack : player.getInventory().items) if (stack.is(Items.BUCKET)) n += stack.getCount();
        return n;
    }

    /** One click on the table's result slot. Remainders come back to the stock; anything else left over fails. */
    private static void fabricate(GameTestHelper h, Workshop shop, Table table, List<Item> pattern, Item expected, Map<String, Integer> fabricated) {
        lay(shop, table, pattern);
        int before = buckets(table.player());
        table.menu().broadcastChanges();
        table.menu().clicked(0, 0, ClickType.PICKUP, table.player());
        var carried = table.menu().getCarried();
        h.assertTrue(carried.is(expected) && carried.getCount() == 1,
                "the table made " + carried + " instead of " + name(expected) + "; missing mastery " + table.menu().missingMastery());
        shop.add(expected, 1);
        table.menu().setCarried(ItemStack.EMPTY);
        int returned = 0;
        for (int i = 0; i < 9; i++) {
            var left = table.entity().getItem(i);
            if (left.isEmpty()) continue;
            h.assertTrue(left.is(Items.BUCKET), "the table left " + left + " after making " + name(expected));
            returned += left.getCount();
            table.entity().setItem(i, ItemStack.EMPTY);
        }
        int handed = buckets(table.player()) - before;
        if (handed > 0) table.player().getInventory().clearOrCountMatchingItems(s -> s.is(Items.BUCKET), handed, table.player().inventoryMenu.getCraftSlots());
        shop.add(Items.BUCKET, returned + handed);
        fabricated.merge(name(expected), 1, Integer::sum);
        fabricated.merge("empty_buckets_returned", returned + handed, Integer::sum);
    }

    // ---------------- the build ----------------

    @GameTest(template = "test_room", timeoutTicks = 900)
    public static void expertBuildsAnIndustrialHeavyWaterMillBeforeAnyCrushingWheels(GameTestHelper h) {
        build(h, IndustrialProfile.EXPERT);
    }

    @GameTest(template = "test_room", timeoutTicks = 900)
    public static void extremeBuildsAnIndustrialHeavyWaterMillBeforeAnyCrushingWheels(GameTestHelper h) {
        build(h, IndustrialProfile.EXTREME);
    }

    private static void build(GameTestHelper h, IndustrialProfile profile) {
        var level = h.getLevel();
        var shop = new Workshop(h, profile);
        var resources = level.getServer().getResourceManager();
        for (var plan : List.of("heavy_water_mill", "advanced_heavy_water_mill", "industrial_heavy_water_mill"))
            h.assertTrue(resources.getResource(Copperline.id("industrial_profiles/" + profile.id() + "/coppermine/integration/" + plan + ".json")).isEmpty(),
                    profile.id() + " now ships its own " + plan + " plan; this test fabricates with the live one");

        var player = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), "Millwright"));
        int wheelKnowledge = IntegrationPlan.Mastery.ROLLS.bit | IntegrationPlan.Mastery.CRUSHER_GRIT.bit;
        h.assertTrue(!Copperline.has(player, "hydraulics/first_turn") && !Copperline.has(player, "hydraulics/heavy_line")
                && (IntegrationPlan.Mastery.earned(player) & wheelKnowledge) == 0, "the player did not start fresh");

        // The workshop: a Project Table, a press, a saw and a small water wheel to turn them. These stay in use.
        var workshop = List.of(item("coppermine:project_table"), AllBlocks.MECHANICAL_PRESS.asItem(), AllBlocks.MECHANICAL_SAW.asItem(),
                AllBlocks.WATER_WHEEL.asItem());
        // Made once and kept on the bench: the press must exist before the saw's sheets, and the saw before any bushing.
        for (var tool : workshop) {
            shop.use(tool, 1);
            shop.bench.add(tool);
        }
        var workshopBill = bill(shop);

        var tableAt = h.absolutePos(new BlockPos(6, 1, 1));
        level.setBlockAndUpdate(tableAt, ProjectTableContent.BLOCK.get().defaultBlockState());
        player.setPos(tableAt.getX() + .5, tableAt.getY(), tableAt.getZ() + 1.5);
        var menu = new ProjectTableMenu(4, player.getInventory(), (ProjectTableEntity) level.getBlockEntity(tableAt));
        player.containerMenu = menu;
        var table = new Table((ProjectTableEntity) level.getBlockEntity(tableAt), menu, player);

        // The lesson rig: four large water wheels and six doubling stages, as in HydraulicRigGameTests.
        var first = h.absolutePos(new BlockPos(1, 18, 4));
        var gear = new ArrayList<BlockPos>();
        var out = new BlockPos[1];
        var facts = new LinkedHashMap<String, Object>();
        var fabricated = new TreeMap<String, Integer>();
        var timing = new LinkedHashMap<String, Object>();
        var load = new ArrayList<BlockPos>();
        var gauge = new BlockPos[1];
        long[] at = {0};
        var steps = h.startSequence();
        steps.thenExecute(() -> {
            // The table refuses the heavy plan before the lesson.
            lay(shop, table, heavyPattern());
            menu.broadcastChanges();
            menu.clicked(0, 0, ClickType.PICKUP, player);
            h.assertTrue(menu.getCarried().isEmpty() && menu.missingMastery() != 0
                    && table.entity().countItem(AllBlocks.LARGE_WATER_WHEEL.asItem()) == 4, "the heavy plan worked before its lesson");
            facts.put("project_table_before_lesson", "refused; missing mastery bits " + menu.missingMastery());
            for (int i = 0; i < 9; i++) {
                var back = table.entity().getItem(i);
                shop.add(back.getItem(), back.getCount());
                table.entity().setItem(i, ItemStack.EMPTY);
            }
            // Build the rig from the stock.
            HydraulicRigGameTests.flume(level, first.below(2).north(3), Direction.SOUTH, 4, 7);
            for (int i = 0; i < 4; i++) {
                shop.use(AllBlocks.LARGE_WATER_WHEEL.asItem(), 1);
                HydraulicRigGameTests.putWheel(level, first.east(i), true, false);
            }
            var cog = first.east(4);
            for (int i = 0; i < 6; i++) {
                shop.use(AllBlocks.LARGE_COGWHEEL.asItem(), 1);
                level.setBlockAndUpdate(cog, AllBlocks.LARGE_COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
                gear.add(cog);
                var small = cog.above().relative(i % 2 == 0 ? Direction.SOUTH : Direction.NORTH);
                shop.use(AllBlocks.COGWHEEL.asItem(), 1);
                level.setBlockAndUpdate(small, AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
                gear.add(small);
                cog = small.east();
            }
            out[0] = cog;
            at[0] = h.getTick();
            shop.use(Items.COPPER_INGOT, 1);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COPPER_INGOT));
        }).thenWaitUntil(() -> {
            for (int i = 0; i < 4; i++) {
                var wheel = HydraulicRigGameTests.wheel(level, first.east(i));
                h.assertTrue(wheel != null && Math.abs(wheel.getGeneratedSpeed()) == 4, "waiting for large wheel " + i);
            }
        }).thenExecute(() -> {
            player.setPos(first.getX() + .5, first.getY() + 1, first.getZ() + 1.5);
            HydraulicCommission.inspect(player, first);
            h.assertTrue(Copperline.has(player, "hydraulics/first_turn"), "inspecting a water-driven wheel did not sign the first reading");
            // The first reading pays two gauges (The Millwright's speed and load dials). Quest claims don't run in
            // GameTests, so the test places the load dial; it is a reward, not part of the build.
            HydraulicRigGameTests.gauge(level, out[0]);
        }).thenWaitUntil(() -> {
            var meter = HydraulicRigGameTests.meter(level, out[0]);
            h.assertTrue(meter != null && Math.abs(meter.getSpeed()) == CompactWaterMillEntity.outputRpm(false), "waiting for the rig's gauge");
        }).thenExecute(() -> {
            var meter = HydraulicRigGameTests.meter(level, out[0]);
            facts.put("lesson_reading", Map.of("rpm", Math.abs(meter.getSpeed()), "capacity_su", meter.getNetworkCapacity(),
                    "large_wheels", 4, "doubling_stages", 6));
            player.setPos(out[0].getX() + .5, out[0].getY() + 1, out[0].getZ() + 1.5);
            HydraulicCommission.inspect(player, out[0]);
            h.assertTrue(Copperline.has(player, "hydraulics/geared_line") && Copperline.has(player, "hydraulics/heavy_line"),
                    "reading 256 RPM from four large wheels did not open the heavy plans");
            h.assertTrue((IntegrationPlan.Mastery.earned(player) & wheelKnowledge) == 0, "the lesson taught Crushing Wheel knowledge");
            facts.put("earned", List.of("hydraulics/first_turn", "hydraulics/geared_line", "hydraulics/heavy_line"));
            timing.put("rig_built_to_heavy_plans_ticks", h.getTick() - at[0]);
            // Take the rig apart: its wheels and cogs go back into the stock and on into the mills.
            for (int i = 0; i < 4; i++) level.setBlockAndUpdate(first.east(i), Blocks.AIR.defaultBlockState());
            for (var cogAt : gear) {
                var large = AllBlocks.LARGE_COGWHEEL.has(level.getBlockState(cogAt));
                level.setBlockAndUpdate(cogAt, Blocks.AIR.defaultBlockState());
                shop.add(large ? AllBlocks.LARGE_COGWHEEL.asItem() : AllBlocks.COGWHEEL.asItem(), 1);
            }
            shop.add(AllBlocks.LARGE_WATER_WHEEL.asItem(), 4);
            shop.add(Items.COPPER_INGOT, 1);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setPos(tableAt.getX() + .5, tableAt.getY(), tableAt.getZ() + 1.5);
        }).thenIdle(1); // An open table relearns its viewer's knowledge once per tick.
        var heavy = item("coppermine:heavy_water_mill");
        var advanced = item("coppermine:advanced_heavy_water_mill");
        var industrial = item("coppermine:industrial_heavy_water_mill");
        for (int i = 0; i < HEAVY; i++) steps.thenExecute(() -> fabricate(h, shop, table, heavyPattern(), heavy, fabricated)).thenIdle(1);
        for (int i = 0; i < ADVANCED; i++) steps.thenExecute(() -> fabricate(h, shop, table, upgradePattern(heavy), advanced, fabricated)).thenIdle(1);
        steps.thenExecute(() -> fabricate(h, shop, table, upgradePattern(advanced), industrial, fabricated)).thenExecute(() -> {
            h.assertTrue(shop.has(industrial) == 1 && shop.has(heavy) == 0 && shop.has(advanced) == 0, "the chain left mills over");
            // Place the fabricated mill and gear it to 256 RPM.
            shop.use(industrial, 1);
            h.assertTrue(industrial instanceof BlockItem block && block.getBlock() == WaterMillContent.INDUSTRIAL_HEAVY.get(),
                    "the fabricated item does not place an Industrial Heavy Water Mill");
            var millAt = h.absolutePos(new BlockPos(1, 4, 4));
            level.setBlockAndUpdate(millAt, ((BlockItem) industrial).getBlock().defaultBlockState()
                    .setValue(HorizontalAxisKineticBlock.HORIZONTAL_AXIS, Direction.Axis.X));
            var mill = (CompactWaterMillEntity) level.getBlockEntity(millAt);
            h.assertTrue(mill != null && mill.setSelectedRpm(RPM), "the fabricated mill cannot be geared to " + RPM + " RPM");
            HydraulicRigGameTests.gauge(level, millAt.east());
            gauge[0] = millAt.east();
            load.add(PreWheelRedstoneGameTests.millstone(h, 3));
            load.add(PreWheelRedstoneGameTests.millstone(h, 4));
            load.addAll(PreWheelRedstoneGameTests.crucibleBank(h, 2));
        }).thenWaitUntil(() -> PreWheelRedstoneGameTests.settled(h, gauge[0], load, RPM)).thenExecute(() -> {
            var about = PreWheelRedstoneGameTests.experiment(h);
            var power = PreWheelRedstoneGameTests.settled(h, gauge[0], load, RPM);
            var mills = load.subList(0, 2);
            var crucibles = load.subList(2, 4);
            for (var c : crucibles) PreWheelRedstoneGameTests.drain(((CobbleCrucibleEntity) level.getBlockEntity(c)).itemPort(Direction.DOWN));
            PreWheelRedstoneGameTests.Run run;
            try {
                run = PreWheelRedstoneGameTests.run(h, PreWheelRedstoneGameTests.SEEDS[0], mills, crucibles);
            } finally {
                PreWheelRedstoneGameTests.restoreRandom(h);
            }
            h.assertTrue(shop.has(AllBlocks.CRUSHING_WHEEL.asItem()) == 0, "a Crushing Wheel turned up in the stock");
            h.assertTrue(shop.work.keySet().stream().allMatch(k -> Set.of("pressing", "cutting", "item_application", "axe_stripping", "bucket_filling").contains(k)),
                    "the build used machine work other than pressing, cutting and applying: " + shop.work.keySet());
            var gearStage = (CraftingRecipe) shop.recipe("coppermine:mill_gear_stage");
            var bushing = item("coppermine:mill_bushing");
            long perStage = gearStage.getIngredients().stream().filter(i -> i.test(new ItemStack(bushing))).count();
            int stages = shop.crafted.getOrDefault("coppermine:mill_gear_stage", 0);
            h.assertTrue(stages == 6 * HEAVY, "made " + stages + " gear stages for " + HEAVY + " six-stage trains");

            var report = new LinkedHashMap<String, Object>();
            report.put("scenario", "industrial_heavy_mill_before_wheels_" + profile.id());
            report.put("issue", 432);
            report.put("profile", profile.id());
            report.put("facts", facts);
            report.put("profile_recipes_used", shop.overrides);
            report.put("live_recipes_used", shop.live.size());
            report.put("bushings_per_gear_stage", perStage);
            report.put("gear_stages", stages);
            report.put("workshop_bill", workshopBill);
            var total = bill(shop);
            var millBill = new LinkedHashMap<String, Object>();
            for (var part : total.keySet()) millBill.put(part, minus(total.get(part), workshopBill.get(part)));
            report.put("mill_bill", millBill);
            report.put("total_bill", total);
            report.put("project_table", fabricated);
            report.put("left_in_stock", shop.stock.entrySet().stream().filter(e -> e.getValue() != 0)
                    .collect(java.util.stream.Collectors.toMap(e -> name(e.getKey()), Map.Entry::getValue, (a, b) -> a, TreeMap::new)));
            report.put("fixtures", List.of(
                    "flume: stone and four water sources for the lesson rig",
                    "stressometers: the first reading's reward dial on the rig, and one on the finished mill",
                    "copper ingot held for the inspections, returned to stock",
                    "load: two Millstones, two Deepslate Core crucibles and their gearboxes, not part of the mill's bill"));
            var underLoad = new LinkedHashMap<String, Object>(power);
            underLoad.put("source", "the fabricated Industrial Heavy Water Mill geared to " + RPM + " RPM");
            underLoad.put("recipe", about.get("recipe"));
            underLoad.put("run", run.json());
            report.put("under_load", underLoad);
            report.put("project_table_clicks", 1 + HEAVY + ADVANCED + 1);
            report.put("timing", timing);
            log(report);
        }).thenSucceed();
    }

    // ---------------- per-job machine time for the setup bill ----------------

    @GameTest(template = "test_room", timeoutTicks = 600)
    public static void measureAPressStrokeAt8Rpm(GameTestHelper h) {
        pressStroke(h, 8, 1);
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void measureAPressStrokeAt256Rpm(GameTestHelper h) {
        pressStroke(h, 256, 1);
    }

    /** A depot stack is pressed one item at a time, so eight ingots are enough to time it at 8 RPM. */
    @GameTest(template = "test_room", timeoutTicks = 3600)
    public static void measureEightIngotsOnADepotAt8Rpm(GameTestHelper h) {
        pressStroke(h, 8, 8);
    }

    @GameTest(template = "test_room", timeoutTicks = 1600)
    public static void measureAStackOnADepotAt256Rpm(GameTestHelper h) {
        pressStroke(h, 256, 64);
    }

    @GameTest(template = "test_room", timeoutTicks = 600)
    public static void measureASawCutAt8Rpm(GameTestHelper h) {
        sawCut(h, 8, 1);
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void measureASawCutAt256Rpm(GameTestHelper h) {
        sawCut(h, 256, 1);
    }

    /** Expert's twelve frames, offered whenever the saw's input is empty. */
    @GameTest(template = "test_room", timeoutTicks = 3200)
    public static void measureTwelveFramesOnASawAt8Rpm(GameTestHelper h) {
        sawCut(h, 8, 12);
    }

    /** Extreme's twenty-four frames, offered whenever the saw's input is empty. */
    @GameTest(template = "test_room", timeoutTicks = 900)
    public static void measureTwentyFourFramesOnASawAt256Rpm(GameTestHelper h) {
        sawCut(h, 256, 24);
    }

    /** {@code count} iron ingots on a depot under a Mechanical Press turning at {@code rpm}, until all are sheets. */
    private static void pressStroke(GameTestHelper h, int rpm, int count) {
        var level = h.getLevel();
        var depot = h.absolutePos(new BlockPos(3, 1, 3));
        var press = depot.above(2);
        level.setBlockAndUpdate(depot, AllBlocks.DEPOT.getDefaultState());
        level.setBlockAndUpdate(press, AllBlocks.MECHANICAL_PRESS.getDefaultState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        OreAssayMachineGameTests.motor(level, press.west(), Direction.EAST).generatedSpeed.setValue(rpm);
        long[] at = {0};
        h.startSequence().thenWaitUntil(() -> h.assertTrue(Math.abs(((KineticBlockEntity) level.getBlockEntity(press)).getSpeed()) == rpm,
                "waiting for the press to turn at " + rpm + " RPM")).thenExecute(() -> {
            var port = level.getCapability(Capabilities.ItemHandler.BLOCK, depot, Direction.UP);
            h.assertTrue(port != null && port.insertItem(0, new ItemStack(Items.IRON_INGOT, count), false).isEmpty(), "the depot refused " + count + " ingots");
            at[0] = h.getTick();
        }).thenWaitUntil(() -> {
            var port = level.getCapability(Capabilities.ItemHandler.BLOCK, depot, Direction.UP);
            int sheets = 0;
            for (int slot = 0; port != null && slot < port.getSlots(); slot++)
                if (port.getStackInSlot(slot).is(AllItems.IRON_SHEET.get())) sheets += port.getStackInSlot(slot).getCount();
            h.assertTrue(sheets >= count, "pressed " + sheets + " of " + count);
        }).thenExecute(() -> {
            var report = new LinkedHashMap<String, Object>();
            report.put("scenario", "workshop_press_" + count + "_on_a_depot_" + rpm + "rpm");
            report.put("issue", 432);
            report.put("rpm", rpm);
            report.put("su", rpm * BlockStressValues.getImpact(AllBlocks.MECHANICAL_PRESS.get()));
            report.put("job", count + " iron ingots on a depot to iron sheets");
            report.put("ticks", h.getTick() - at[0]);
            report.put("ticks_per_sheet", (double) (h.getTick() - at[0]) / count);
            log(report);
        }).thenSucceed();
    }

    /**
     * {@code count} Pressure Frames through an upward Mechanical Saw turning at {@code rpm}, until every bushing is out.
     * The test offers the frames still to cut whenever the saw's input is empty, as a funnel would.
     */
    private static void sawCut(GameTestHelper h, int rpm, int count) {
        var level = h.getLevel();
        var saw = h.absolutePos(new BlockPos(3, 2, 3));
        level.setBlockAndUpdate(saw, AllBlocks.MECHANICAL_SAW.getDefaultState().setValue(BlockStateProperties.FACING, Direction.UP)
                .setValue(DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE, true));
        OreAssayMachineGameTests.motor(level, saw.west(), Direction.EAST).generatedSpeed.setValue(rpm);
        var bushing = item("coppermine:mill_bushing");
        var frame = item("coppermine:pressure_frame");
        long[] at = {0, 0, 0};
        h.startSequence().thenWaitUntil(() -> h.assertTrue(Math.abs(((KineticBlockEntity) level.getBlockEntity(saw)).getSpeed()) == rpm,
                "waiting for the saw to turn at " + rpm + " RPM")).thenExecute(() -> at[0] = h.getTick()).thenWaitUntil(() -> {
            var inventory = ((SawBlockEntity) level.getBlockEntity(saw)).inventory;
            if (at[1] < count && inventory.getStackInSlot(0).isEmpty()) {
                var port = level.getCapability(Capabilities.ItemHandler.BLOCK, saw, Direction.UP);
                int offer = (int) (count - at[1]);
                int taken = port == null ? 0 : offer - port.insertItem(0, new ItemStack(frame, offer), false).getCount();
                at[1] += taken;
                at[2] = Math.max(at[2], taken);
            }
            int n = 0;
            for (int slot = 0; slot < inventory.getSlots(); slot++)
                if (inventory.getStackInSlot(slot).is(bushing)) n += inventory.getStackInSlot(slot).getCount();
            for (var entity : level.getEntitiesOfClass(ItemEntity.class, new AABB(saw).inflate(6)))
                if (entity.getItem().is(bushing)) n += entity.getItem().getCount();
            h.assertTrue(n >= 8 * count, "cut " + n + " of " + 8 * count + " bushings");
        }).thenExecute(() -> {
            var report = new LinkedHashMap<String, Object>();
            report.put("scenario", "workshop_saw_" + count + "_frames_" + rpm + "rpm");
            report.put("issue", 432);
            report.put("rpm", rpm);
            report.put("su", rpm * BlockStressValues.getImpact(AllBlocks.MECHANICAL_SAW.get()));
            report.put("job", count + " Pressure Frames to " + 8 * count + " Mill Bushings");
            report.put("most_frames_taken_at_once", at[2]);
            report.put("ticks", h.getTick() - at[0]);
            report.put("ticks_per_frame", (double) (h.getTick() - at[0]) / count);
            log(report);
        }).thenSucceed();
    }
}
