package dev.zythis.coppermine;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.basin.BasinRecipe;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

import static dev.zythis.coppermine.MillingGradeGameTests.count;
import static dev.zythis.coppermine.RenewableQuarryGameTests.put;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class IndustrialRecipeGameTests {
    private static Item part(String path) {
        return BuiltInRegistries.ITEM.getOptional(Copperline.id(path)).orElseThrow();
    }

    private static CraftingInput sample(CraftingRecipe recipe) {
        var cells = new ArrayList<ItemStack>();
        for (var ingredient : recipe.getIngredients())
            cells.add(ingredient.isEmpty() ? ItemStack.EMPTY : ingredient.getItems()[0].copyWithCount(1));
        var body = recipe instanceof IntegrationPlan plan ? plan.shape() : recipe;
        if (body instanceof ShapedRecipe shape)
            return CraftingInput.of(shape.getWidth(), shape.getHeight(), cells);
        while (cells.size() < 9) cells.add(ItemStack.EMPTY);
        return CraftingInput.ofPositioned(3, 3, cells).input();
    }

    /** Check the chosen inputs against the rest of this pack, including other mods and Project Table plans. */
    private static void checkCraft(GameTestHelper h, String mode, Map<ResourceLocation, CraftingRecipe> changes,
                                   ResourceLocation id, CraftingRecipe recipe) {
        var level = h.getLevel();
        var manager = level.getRecipeManager();
        var input = sample(recipe);
        var name = mode + " " + id;
        h.assertTrue(recipe.matches(input, level) && ItemStack.matches(recipe.assemble(input, level.registryAccess()),
                recipe.getResultItem(level.registryAccess())), name + " did not produce its listed stack");
        var overlaps = new ArrayList<ResourceLocation>();
        for (var type : List.of(RecipeType.CRAFTING, IntegrationContent.PLANS.get()))
            for (var other : manager.getRecipesFor(type, input, level))
                if (!other.id().equals(id) && !changes.containsKey(other.id())) overlaps.add(other.id());
        changes.forEach((key, other) -> {
            if (!key.equals(id) && other.matches(input, level)) overlaps.add(key);
        });
        h.assertTrue(overlaps.isEmpty(), name + " inputs also make " + overlaps);
    }

    @GameTest(template = "test_room")
    public static void industrialOverlaysUseLiveSerializersTagsAndReceipts(GameTestHelper h) throws IOException {
        var level = h.getLevel();
        var resources = level.getServer().getResourceManager();
        var ops = level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        for (var mode : List.of("easy", "expert", "extreme")) {
            var changes = new HashMap<ResourceLocation, CraftingRecipe>();
            String folder = "industrial_profiles/" + mode;
            var files = resources.listResources(folder, file -> file.getNamespace().equals("coppermine")
                    && file.getPath().endsWith(".json"));
            for (var entry : files.entrySet()) {
                var path = entry.getKey().getPath();
                var id = ResourceLocation.parse(path.substring(folder.length() + 1, path.length() - 5).replaceFirst("/", ":"));
                var known = level.getRecipeManager().byKey(id);
                if (known.isEmpty()) {
                    // A profile-only addition (#432): no base recipe, a type a profile may add, and a recipe Create can read.
                    try (var reader = entry.getValue().openAsReader()) {
                        var json = JsonParser.parseReader(reader);
                        h.assertTrue(IndustrialRecipePack.ADDITIONS.contains(json.getAsJsonObject().get("type").getAsString()),
                                mode + " adds " + id + " with no base recipe to replace");
                        Recipe.CODEC.parse(ops, json).getOrThrow();
                    }
                    continue;
                }
                var base = known.get().value();
                try (var reader = entry.getValue().openAsReader()) {
                    var parsed = Recipe.CODEC.parse(ops, JsonParser.parseReader(reader)).getOrThrow();
                    h.assertTrue(parsed instanceof CraftingRecipe && parsed.getSerializer() == base.getSerializer()
                            && ItemStack.matches(parsed.getResultItem(level.registryAccess()), base.getResultItem(level.registryAccess())),
                            mode + " changed serializer, product or yield for " + id);
                    if (parsed instanceof IntegrationPlan plan) {
                        var original = (IntegrationPlan) base;
                        h.assertTrue(original.receipt().equals(plan.receipt()), mode + " changed the receipt for " + id);
                        if (!(mode.equals("easy") && id.equals(Copperline.id("integration/refinery_works"))))
                            h.assertTrue(plan.requires().equals(original.requires()), mode + " changed lessons for " + id);
                    }
                    changes.put(id, (CraftingRecipe) parsed);
                }
            }
            h.assertTrue(changes.size() >= (mode.equals("easy") ? 16 : 22), "Missing " + mode + " overlays");
            changes.forEach((id, recipe) -> checkCraft(h, mode, changes, id, recipe));
        }
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void frameRegulatorAndBushingLinesUseOrdinaryMachines(GameTestHelper h) {
        for (String name : List.of("pressure_frame", "thermal_regulator", "frame_bank", "regulator_bank")) {
            var id = Copperline.id("industry/" + name);
            var recipe = (CraftingRecipe) h.getLevel().getRecipeManager().byKey(id).orElseThrow().value();
            checkCraft(h, "common", Map.of(), id, recipe);
        }
        OreAssayMachineGameTests.route(h, AllRecipeTypes.CUTTING, part("pressure_frame"),
                "coppermine:industry/mill_bushing", 200, new OreAssayMachineGameTests.Out(part("mill_bushing"), 8, 1));
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 250)
    public static void oneFiberSiftOfSandPaysForOneColdPressedSeal(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        level.setBlockAndUpdate(pos, AllBlocks.BASIN.getDefaultState());
        var basin = (BasinBlockEntity) level.getBlockEntity(pos);
        var head = pos.above(2);
        level.setBlockAndUpdate(head, AllBlocks.MECHANICAL_PRESS.getDefaultState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        RollCrusherGameTests.motor(level, head.west(), Direction.EAST, 128);
        var recipe = level.getRecipeManager().byKey(Copperline.id("industry/ceramic_seal")).orElseThrow().value();
        var sift = (SiftingRecipe) level.getRecipeManager().byKey(Copperline.id("sifting/fiber_mesh_from_sand")).orElseThrow().value();
        IItemHandler in = basin.getInputInventory();
        IItemHandler out = basin.getOutputInventory();
        for (var stack : sift.roll(level.random)) put(h, in, stack, stack.getCount());
        h.assertTrue(BasinRecipe.match(basin, recipe), "unheated press refused the products of a Fiber sand sift");
        h.succeedWhen(() -> h.assertTrue(count(out).equals(Map.of(part("ceramic_seal"), 1)) && count(in).isEmpty(),
                "expected one seal, got " + count(out) + " with " + count(in) + " left"));
    }

    // ---------------- #399: which basin recipe a press picks ----------------
    // Create picks when the press gains speed: the recipe with the most ingredient entries that the basin can
    // complete, then repeats it while it still fits. Ingredients come from the input and output slots together,
    // so finished goods can be pressed again. A player fills the basin first and then turns a crank, so these
    // rigs are loaded while unpowered and powered afterwards.

    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();
    private static Item chips() { return part("quartz_chips"); }
    private static Item clay() { return part("clay_dust"); }
    private static Item seal() { return part("ceramic_seal"); }

    /**
     * What each press output costs per item made, ordered so an output comes before anything it can be made from.
     * Used to prove a run lost nothing, including goods pressed a second time.
     */
    private static List<Map.Entry<Item, Map<Item, Integer>>> costs() {
        return List.of(
                Map.entry(Items.QUARTZ_BRICKS, Map.of(Items.QUARTZ_BLOCK, 1)),
                Map.entry(Items.DIAMOND_BLOCK, Map.of(Items.DIAMOND, 9)),
                Map.entry(Items.DIAMOND, Map.of(part("fired_carbon_pellet"), 8, Items.QUARTZ, 1)),
                Map.entry(Items.QUARTZ_BLOCK, Map.of(Items.QUARTZ, 4)),
                Map.entry(Items.CLAY, Map.of(Items.CLAY_BALL, 4)),
                Map.entry(seal(), Map.of(chips(), 2, clay(), 1)),
                Map.entry(Items.QUARTZ, Map.of(chips(), 4)),
                Map.entry(Items.CLAY_BALL, Map.of(clay(), 4)),
                Map.entry(part("carbon_pellet"), Map.of(part("coal_dust"), 8, Items.FLINT, 1)));
    }

    private record Rig(GameTestHelper h, String name, BasinBlockEntity basin, MechanicalPressBlockEntity press, BlockPos head) {
        IItemHandler in() { return basin.getInputInventory(); }
        IItemHandler out() { return basin.getOutputInventory(); }
        void load(Item item, int n) { if (n > 0) put(h, in(), new ItemStack(item, n), n); }
        void power() { RollCrusherGameTests.motor(h.getLevel(), head.west(), Direction.EAST, 256); }
        boolean idle() { return !press.pressingBehaviour.running; }
        String state() { return name + ": made " + count(out()) + ", left " + count(in()) + (idle() ? "" : ", still pressing"); }
    }

    /** A basin under a press with no power yet. Heat comes from a Blaze Burner fed a lava bucket. */
    private static Rig rig(GameTestHelper h, String name, int x, int z, boolean heated) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(x, 2, z));
        if (heated) {
            level.setBlockAndUpdate(pos.below(), AllBlocks.BLAZE_BURNER.getDefaultState()
                    .setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.SMOULDERING));
            BlazeBurnerBlock.tryInsert(level.getBlockState(pos.below()), level, pos.below(), new ItemStack(Items.LAVA_BUCKET), false, false, false);
        }
        level.setBlockAndUpdate(pos, AllBlocks.BASIN.getDefaultState());
        var head = pos.above(2);
        level.setBlockAndUpdate(head, AllBlocks.MECHANICAL_PRESS.getDefaultState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        return new Rig(h, name, (BasinBlockEntity) level.getBlockEntity(pos), (MechanicalPressBlockEntity) level.getBlockEntity(head), head);
    }

    /** Two rigs filled in opposite orders before any power, each with the optional output filter. */
    private static List<Rig> loaded(GameTestHelper h, boolean heated, Item filter, Item a, int na, Item b, int nb) {
        var first = rig(h, name(a) + " first", 2, 2, heated);
        var second = rig(h, name(b) + " first", 5, 5, heated);
        for (var r : List.of(first, second)) if (filter != null) r.basin.getFilter().setFilter(new ItemStack(filter));
        first.load(a, na); first.load(b, nb);
        second.load(b, nb); second.load(a, na);
        return List.of(first, second);
    }

    private static String name(Item item) { return BuiltInRegistries.ITEM.getKey(item).getPath(); }

    /** Nothing is chosen while unpowered; once cranked, both orders settle on exactly these contents and stay there. */
    private static void crank(GameTestHelper h, List<Rig> rigs, Map<Item, Integer> made, Map<Item, Integer> left) {
        var loaded = count(rigs.getFirst().in());
        Runnable settled = () -> {
            for (var r : rigs) h.assertTrue(r.idle() && count(r.out()).equals(made) && count(r.in()).equals(left),
                    "expected made " + made + ", left " + left + "; " + r.state());
        };
        h.startSequence()
                .thenExecuteAfter(10, () -> {
                    for (var r : rigs) h.assertTrue(r.idle() && count(r.out()).isEmpty() && count(r.in()).equals(loaded),
                            "an unpowered press already worked the basin; " + r.state());
                    rigs.forEach(Rig::power);
                })
                .thenIdle(3)
                .thenWaitUntil(settled)
                .thenIdle(30)
                .thenExecute(settled)
                .thenSucceed();
    }

    /** Record competing conversions and verify conservation when the winner is unspecified. */
    private static void probe(GameTestHelper h, String label, List<Rig> rigs) {
        probe(h, label, rigs, null, null);
    }

    /** For settled #399 decisions, check the product and the remaining inputs separately in both orders. */
    private static void probe(GameTestHelper h, String label, List<Rig> rigs,
                              Map<Item, Integer> made, Map<Item, Integer> left) {
        var loaded = count(rigs.getFirst().in());
        h.startSequence()
                .thenExecuteAfter(10, () -> rigs.forEach(Rig::power))
                .thenIdle(120)
                .thenExecute(() -> {
                    for (var r : rigs) {
                        h.assertTrue(r.idle(), label + " never settled; " + r.state());
                        balance(h, label, loaded, r);
                        LOG.info("#399 probe {} ({}): loaded {}, made {}, left {}", label, r.name, loaded, count(r.out()), count(r.in()));
                        if (made != null)
                            h.assertTrue(count(r.out()).equals(made) && count(r.in()).equals(left),
                                    label + " expected made " + made + ", left " + left + "; " + r.state());
                    }
                })
                .thenSucceed();
    }

    /** Every item loaded is still in the basin or paid for something made, even goods made and then pressed again. */
    private static void balance(GameTestHelper h, String label, Map<Item, Integer> loaded, Rig r) {
        balance(h, label, loaded, count(r.out()), count(r.in()), r.state());
    }

    private static void balance(GameTestHelper h, String label, Map<Item, Integer> loaded, Map<Item, Integer> made,
                                Map<Item, Integer> left, String state) {
        var held = new HashMap<Item, Integer>(made);
        left.forEach((item, n) -> held.merge(item, n, Integer::sum));
        var spent = new HashMap<Item, Integer>();
        var outputs = new java.util.HashSet<Item>();
        for (var recipe : costs()) {
            var output = recipe.getKey();
            outputs.add(output);
            // All of this output ever made: what is still held or was spent later, less what was loaded as such.
            int total = held.getOrDefault(output, 0) + spent.getOrDefault(output, 0) - loaded.getOrDefault(output, 0);
            h.assertTrue(total >= 0, label + " lost " + output + "; loaded " + loaded + ", " + state);
            recipe.getValue().forEach((input, n) -> spent.merge(input, n * total, Integer::sum));
        }
        var items = new java.util.HashSet<>(loaded.keySet());
        items.addAll(held.keySet());
        items.addAll(spent.keySet());
        for (var item : items)
            if (!outputs.contains(item))
                h.assertTrue(loaded.getOrDefault(item, 0) == held.getOrDefault(item, 0) + spent.getOrDefault(item, 0),
                        label + " lost or created " + item + "; loaded " + loaded + ", " + state);
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void aCrankedPressMakesOneSealFromTwoChipsAndOneClayDustInEitherOrder(GameTestHelper h) {
        crank(h, loaded(h, false, null, chips(), 2, clay(), 1), Map.of(seal(), 1), Map.of());
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void aCrankedPressMakesTwoSealsFromFourChipsAndTwoClayDust(GameTestHelper h) {
        crank(h, loaded(h, false, null, chips(), 4, clay(), 2), Map.of(seal(), 2), Map.of());
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void eightChipsAndFourClayDustBecomeFourSeals(GameTestHelper h) {
        crank(h, loaded(h, false, null, chips(), 8, clay(), 4), Map.of(seal(), 4), Map.of());
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void sixChipsAndThreeClayDustFinishWithTheSmallSealBatch(GameTestHelper h) {
        crank(h, loaded(h, false, null, chips(), 6, clay(), 3), Map.of(seal(), 3), Map.of());
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void fiveChipsAndTwoClayDustLeaveOneChip(GameTestHelper h) {
        crank(h, loaded(h, false, null, chips(), 5, clay(), 2), Map.of(seal(), 2), Map.of(chips(), 1));
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void fourChipsAndThreeClayDustLeaveOneClayDust(GameTestHelper h) {
        crank(h, loaded(h, false, null, chips(), 4, clay(), 3), Map.of(seal(), 2), Map.of(clay(), 1));
    }

    @GameTest(template = "test_room", timeoutTicks = 400)
    public static void fullStacksOfChipsAndHalfAsMuchClayDustBecomeThirtyTwoSeals(GameTestHelper h) {
        crank(h, loaded(h, false, null, chips(), 64, clay(), 32), Map.of(seal(), 32), Map.of());
    }

    /** The surplus chips still compact, and the press packs that quartz into blocks, but only once every seal is made. */
    @GameTest(template = "test_room", timeoutTicks = 400)
    public static void surplusChipsCompactOnlyAfterEverySealIsMade(GameTestHelper h) {
        crank(h, loaded(h, false, null, chips(), 64, clay(), 16), Map.of(seal(), 16, Items.QUARTZ_BLOCK, 2), Map.of());
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void aSealFilterMakesOneSealFromFourChipsAndOneClayDust(GameTestHelper h) {
        crank(h, loaded(h, false, seal(), chips(), 4, clay(), 1), Map.of(seal(), 1), Map.of(chips(), 2));
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void aSealFilterMakesOneSealFromTwoChipsAndFourClayDust(GameTestHelper h) {
        crank(h, loaded(h, false, seal(), chips(), 2, clay(), 4), Map.of(seal(), 1), Map.of(clay(), 3));
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void chipsAloneStillCompactToQuartz(GameTestHelper h) {
        crank(h, loaded(h, false, null, chips(), 8, clay(), 0), Map.of(Items.QUARTZ, 2), Map.of());
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void clayDustAloneStillCompactsToClayBalls(GameTestHelper h) {
        crank(h, loaded(h, false, null, clay(), 4, chips(), 0), Map.of(Items.CLAY_BALL, 1), Map.of());
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void tooFewChipsAndClayDustLeaveThePressIdle(GameTestHelper h) {
        crank(h, loaded(h, false, null, chips(), 1, clay(), 1), Map.of(), Map.of(chips(), 1, clay(), 1));
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void oneSealsWorthWithExtraChipsIsRecordedAndConserved(GameTestHelper h) {
        probe(h, "4 chips + 1 clay dust", loaded(h, false, null, chips(), 4, clay(), 1),
                Map.of(Items.QUARTZ, 1), Map.of(clay(), 1));
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void oneSealsWorthWithExtraClayDustIsRecordedAndConserved(GameTestHelper h) {
        probe(h, "2 chips + 4 clay dust", loaded(h, false, null, chips(), 2, clay(), 4),
                Map.of(Items.CLAY_BALL, 1), Map.of(chips(), 2));
    }

    /** Under continuous power the press may start on whatever is eligible as each input arrives. */
    private static void arriving(GameTestHelper h, Item first, int nFirst, Item then, int nThen,
                                 Map<Item, Integer> made, Map<Item, Integer> left) {
        var r = rig(h, name(first) + " arrives first under power", 3, 3, false);
        r.power();
        Runnable settled = () -> h.assertTrue(r.idle() && count(r.out()).equals(made) && count(r.in()).equals(left),
                "expected made " + made + ", left " + left + "; " + r.state());
        h.startSequence()
                .thenExecuteAfter(10, () -> r.load(first, nFirst))
                .thenExecuteAfter(30, () -> r.load(then, nThen))
                .thenIdle(3)
                .thenWaitUntil(settled)
                .thenIdle(30)
                .thenExecute(settled)
                .thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void underPowerClayDustWaitsForTheChipsAndBothBecomeSeals(GameTestHelper h) {
        arriving(h, clay(), 2, chips(), 4, Map.of(seal(), 2), Map.of());
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void underPowerChipsArrivingAloneCompactBeforeTheClayDust(GameTestHelper h) {
        arriving(h, chips(), 4, clay(), 2, Map.of(Items.QUARTZ, 1), Map.of(clay(), 2));
    }

    @GameTest(template = "test_room", timeoutTicks = 300)
    public static void aRunningSealBatchCarriesOnWhenMoreChipsAndClayDustArrive(GameTestHelper h) {
        var r = rig(h, "topped up while pressing", 3, 3, false);
        r.load(chips(), 8);
        r.load(clay(), 4);
        r.power();
        Map<Item, Integer> made = Map.of(seal(), 6);
        Runnable settled = () -> h.assertTrue(r.idle() && count(r.out()).equals(made) && count(r.in()).isEmpty(),
                "expected made " + made + " with nothing left; " + r.state());
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(count(r.out()).getOrDefault(seal(), 0) > 0 && !r.idle(), "no seal yet; " + r.state()))
                .thenExecute(() -> { r.load(chips(), 4); r.load(clay(), 2); })
                .thenWaitUntil(settled)
                .thenIdle(30)
                .thenExecute(settled)
                .thenSucceed();
    }

    // The diamond chain, investigated stage by stage. Neither stage gets the seal's bulk recipe.

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void aCrankedPressMakesACarbonPelletFromEightCoalDustAndFlint(GameTestHelper h) {
        crank(h, loaded(h, false, null, part("coal_dust"), 8, Items.FLINT, 1), Map.of(part("carbon_pellet"), 1), Map.of());
    }

    @GameTest(template = "test_room", timeoutTicks = 300)
    public static void aFullStackOfCoalDustWithEightFlintBecomesEightCarbonPellets(GameTestHelper h) {
        crank(h, loaded(h, false, null, part("coal_dust"), 64, Items.FLINT, 8), Map.of(part("carbon_pellet"), 8), Map.of());
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void extraCoalDustWaitsInTheBasinAfterTheCarbonPellet(GameTestHelper h) {
        crank(h, loaded(h, false, null, part("coal_dust"), 64, Items.FLINT, 1), Map.of(part("carbon_pellet"), 1), Map.of(part("coal_dust"), 56));
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void aHeatedPressMakesADiamondFromEightFiredPelletsAndQuartz(GameTestHelper h) {
        crank(h, loaded(h, true, null, part("fired_carbon_pellet"), 8, Items.QUARTZ, 1), Map.of(Items.DIAMOND, 1), Map.of());
    }

    @GameTest(template = "test_room", timeoutTicks = 300)
    public static void aHeatedPressMakesEightDiamondsFromAFullStackOfFiredPellets(GameTestHelper h) {
        crank(h, loaded(h, true, null, part("fired_carbon_pellet"), 64, Items.QUARTZ, 8), Map.of(Items.DIAMOND, 8), Map.of());
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void surplusQuartzAfterADiamondIsRecordedAndConserved(GameTestHelper h) {
        probe(h, "heated 8 fired pellets + 5 quartz", loaded(h, true, null, part("fired_carbon_pellet"), 8, Items.QUARTZ, 5));
    }

    /**
     * Diamonds left in the basin count as ingredients too, so a second load takes them to nine and an unfiltered press
     * compacts them. The owner kept Create's behaviour (#399) and the pellet tells players to filter instead.
     */
    @GameTest(template = "test_room", timeoutTicks = 400)
    public static void withoutAFilterNineDiamondsCompactIntoABlock(GameTestHelper h) {
        secondDiamondLoad(h, null, Map.of(Items.DIAMOND_BLOCK, 1));
    }

    /** The same two loads with the basin filtered for Diamond: all nine stay loose (#399). */
    @GameTest(template = "test_room", timeoutTicks = 400)
    public static void aDiamondFilterKeepsNineDiamondsLoose(GameTestHelper h) {
        secondDiamondLoad(h, Items.DIAMOND, Map.of(Items.DIAMOND, 9));
    }

    private static void secondDiamondLoad(GameTestHelper h, Item filter, Map<Item, Integer> made) {
        var r = rig(h, "second load", 3, 3, true);
        if (filter != null) r.basin.getFilter().setFilter(new ItemStack(filter));
        var pellets = part("fired_carbon_pellet");
        r.load(pellets, 64);
        r.load(Items.QUARTZ, 8);
        Map<Item, Integer> loaded = Map.of(pellets, 72, Items.QUARTZ, 9);
        h.startSequence()
                .thenExecuteAfter(10, r::power)
                .thenWaitUntil(() -> h.assertTrue(r.idle() && count(r.in()).isEmpty(), "first load unfinished; " + r.state()))
                .thenExecute(() -> { r.load(pellets, 8); r.load(Items.QUARTZ, 1); })
                .thenIdle(120)
                .thenExecute(() -> {
                    h.assertTrue(r.idle(), "second load never settled; " + r.state());
                    balance(h, "diamonds through a second load", loaded, r);
                    h.assertTrue(count(r.out()).equals(made) && count(r.in()).isEmpty(),
                            "expected " + made + " from two diamond loads" + (filter == null ? "" : " with a Diamond filter") + "; " + r.state());
                })
                .thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void anUnheatedDiamondLoadIsRecordedAndConserved(GameTestHelper h) {
        probe(h, "unheated 8 fired pellets + 4 quartz", loaded(h, false, null, part("fired_carbon_pellet"), 8, Items.QUARTZ, 4));
    }
}
