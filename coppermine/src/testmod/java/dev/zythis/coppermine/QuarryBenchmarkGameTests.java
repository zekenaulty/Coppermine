package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.kinetics.millstone.MillingRecipe;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import com.simibubi.create.content.processing.recipe.StandardProcessingRecipe;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.RecipeWrapper;
import org.slf4j.Logger;

import static dev.zythis.coppermine.ProductionBenchmark.*;

/**
 * One hour of a Quarry Refinery on its Full line (#395, slice 2): two mills and the gravel rolls, started empty, with
 * cobblestone always waiting at the intake and the outlet emptied every tick. Four shaft speeds run without a mesh,
 * and each mesh runs at the fastest of them. The machine's own tick does the work, so its startup ticks, recipe
 * durations and ejection stroke all count. Products every batch pays are exact; chance products are seeded.
 */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class QuarryBenchmarkGameTests {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String BATCH = "benchmark";
    private static final int MESH_RPM = 256;

    /** One refinery per seed, each with its own creative motor on the west face. */
    private static QuarryRefineryEntity[] plants(GameTestHelper h, int rpm, RefineryMesh mesh) {
        var level = h.getLevel();
        var plants = new QuarryRefineryEntity[2];
        for (int i = 0; i < 2; i++) {
            var at = h.absolutePos(new BlockPos(3, 2, 2 + 3 * i));
            level.setBlockAndUpdate(at, RefinerContent.QUARRY_REFINERY.get().defaultBlockState());
            RollCrusherGameTests.motor(level, at.west(), Direction.EAST, rpm);
            plants[i] = (QuarryRefineryEntity) level.getBlockEntity(at);
            if (mesh != RefineryMesh.NONE) fit(h, plants[i], mesh);
        }
        return plants;
    }

    /** Fit a mesh the way a player does: one mesh in the main hand, used on the machine. */
    private static void fit(GameTestHelper h, QuarryRefineryEntity plant, RefineryMesh mesh) {
        var at = plant.getBlockPos();
        var p = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.nameUUIDFromBytes(("mesh" + at).getBytes()), "Fitter"));
        p.setPos(at.getX() + .5, at.getY(), at.getZ() - 1.5);
        p.setItemInHand(InteractionHand.MAIN_HAND, mesh.sample().copyWithCount(1));
        h.assertTrue(plant.exchangeMesh(p, InteractionHand.MAIN_HAND, false) && RefineryMesh.of(plant.installedMesh()) == mesh,
                "the " + mesh.getSerializedName() + " mesh did not fit");
    }

    /** What each stage's loaded recipe can pay: items every batch pays, and how many, and items paid only by chance. */
    private record Payout(Map<String, Long> sure, Set<String> chance) {
        Set<String> all() {
            var items = new HashSet<>(sure.keySet());
            items.addAll(chance);
            return items;
        }
    }

    private static Payout payout(ServerLevel level, RefineryMesh mesh) {
        var sure = new HashMap<String, Long>();
        var chance = new HashSet<String>();
        // The mills' intermediates move on to the next stage. Anything else they pay goes to the outlet.
        var cobble = AllRecipeTypes.MILLING.<RecipeInput, MillingRecipe>find(new SingleRecipeInput(new ItemStack(Items.COBBLESTONE)), level).orElseThrow();
        var sand = AllRecipeTypes.MILLING.<RecipeInput, MillingRecipe>find(new SingleRecipeInput(new ItemStack(Items.SAND)), level).orElseThrow();
        add(sure, chance, cobble.value().getRollableResults(), Items.SAND);
        add(sure, chance, sand.value().getRollableResults(), Items.GRAVEL);
        if (mesh == RefineryMesh.NONE) {
            var slot = new ItemStackHandler(1);
            slot.setStackInSlot(0, new ItemStack(Items.GRAVEL));
            var rolls = AllRecipeTypes.CRUSHING.<RecipeWrapper, StandardProcessingRecipe<RecipeWrapper>>find(new RecipeWrapper(slot), level).orElseThrow();
            add(sure, chance, rolls.value().getRollableResults(), null);
        } else {
            var sift = SiftingRecipe.find(level, new ItemStack(Items.GRAVEL), mesh.sample());
            if (sift.isEmpty()) sure.merge("minecraft:gravel", 1L, Long::sum); // no draw for this weave: the gravel comes back
            else for (var drop : sift.get().value().results()) {
                var key = id(drop.stack());
                if (drop.chance() >= 100) sure.merge(key, (long) drop.count(), Long::sum);
                else chance.add(key);
            }
        }
        // An item that is sometimes a bonus is not a fixed yield.
        chance.forEach(sure::remove);
        return new Payout(sure, chance);
    }

    private static void add(Map<String, Long> sure, Set<String> chance, List<ProcessingOutput> outputs, net.minecraft.world.item.Item forwarded) {
        for (var out : outputs) {
            if (forwarded != null && out.getStack().is(forwarded)) continue;
            var key = id(out.getStack());
            if (out.getChance() >= 1) sure.merge(key, (long) out.getStack().getCount(), Long::sum);
            else chance.add(key);
        }
    }

    private static long count(ServerLevel level, CompoundTag stack) {
        return stack.isEmpty() ? 0 : ItemStack.parseOptional(level.registryAccess(), stack).getCount();
    }

    /** Run one hour on a refinery that is already turning. */
    private static Report hour(GameTestHelper h, String scenario, QuarryRefineryEntity plant, int rpm, RefineryMesh mesh, long seed) {
        var level = h.getLevel();
        var report = new Report(scenario);
        report.setup("profile_rules", IndustrialProfile.EXPERT.id()).setup("ticks", HOUR).setup("seed", seed)
                .setup("revision", System.getenv().getOrDefault("GITHUB_SHA", "local"))
                .setup("rules_note", "Expert progression rules; recipes as loaded by the GameTest server (Normal)")
                .setup("machine", "Quarry Refinery, Full line, fresh and empty").setup("rpm", rpm)
                .setup("mesh", mesh.getSerializedName()).setup("drive", "creative motor")
                .setup("feed", "cobblestone topped up before every tick").setup("outlet", "emptied after every tick");
        h.assertTrue(Math.abs(plant.getSpeed()) == rpm && plant.productionOrder() == QuarryRefineryEntity.FULL,
                scenario + ": the refinery turns at " + plant.getSpeed() + " RPM, not " + rpm);
        var payout = payout(level, mesh);
        var intake = plant.itemPort(Direction.UP);
        var outlet = plant.itemPort(Direction.DOWN);
        var made = new HashMap<String, Long>();
        long fed = 0, batches = 0, first = -1;
        level.getRandom().setSeed(seed);
        apply(IndustrialProfile.EXPERT);
        try {
            for (int tick = 1; tick <= HOUR; tick++) {
                fed += 64 - intake.insertItem(0, new ItemStack(Items.COBBLESTONE, 64), false).getCount();
                boolean rolling = !plant.stageInput(2).isEmpty();
                plant.tick();
                if (rolling && plant.stageInput(2).isEmpty()) {
                    batches++;
                    if (first < 0) first = tick;
                }
                for (int slot = 0; slot < outlet.getSlots(); slot++) {
                    var got = outlet.extractItem(slot, 64, false);
                    if (!got.isEmpty()) made.merge(id(got), (long) got.getCount(), Long::sum);
                }
            }
        } finally {
            clear();
        }
        h.assertTrue(Math.abs(plant.getSpeed()) == rpm, scenario + ": the drive slowed to " + plant.getSpeed() + " RPM during the hour");

        // Everything still inside the machine: unpaid feed at the intake, items between and in the stages, and the
        // last roll's products waiting for their ejection stroke.
        var tag = plant.saveWithoutMetadata(level.registryAccess()).getCompound("CopperlineRefiner");
        long intakeLeft = count(level, tag.getCompound("Stage0").getCompound("Waiting")), unfinished = 0;
        var unejected = new HashMap<String, Long>();
        for (int i = 0; i < 3; i++) {
            var stage = tag.getCompound("Stage" + i);
            if (i > 0) unfinished += count(level, stage.getCompound("Waiting"));
            unfinished += count(level, stage.getCompound("Working"));
            for (var each : stage.getList("Products", Tag.TAG_COMPOUND)) {
                var product = (CompoundTag) each;
                var stack = ItemStack.parseOptional(level.registryAccess(), product.getCompound("Stack"));
                if (product.getBoolean("Forward")) unfinished += stack.getCount();
                else unejected.merge(id(stack), (long) stack.getCount(), Long::sum);
            }
        }

        report.exact("line.batches", batches);
        report.exact("line.first_batch_tick", first);
        report.exact("feed.cobblestone", fed - intakeLeft);
        report.exact("pipeline.unfinished", unfinished);
        report.exact("pipeline.unejected", unejected.values().stream().mapToLong(Long::longValue).sum());
        report.exact("cost.stress_su", Math.round(plant.calculateStressApplied() * rpm));
        for (var entry : made.entrySet()) {
            if (payout.sure().containsKey(entry.getKey())) report.exact("output." + entry.getKey(), entry.getValue());
            else report.seeded("output." + entry.getKey(), entry.getValue());
        }
        for (var item : payout.chance()) report.seeded("output." + item, made.getOrDefault(item, 0L));

        // The hour must conserve the feed and pay exactly what the loaded recipes allow.
        h.assertTrue(fed - intakeLeft == batches + unfinished, scenario + ": " + (fed - intakeLeft) + " cobblestone entered the line but "
                + batches + " batches finished and " + unfinished + " are still inside");
        h.assertTrue(payout.all().containsAll(made.keySet()), scenario + ": the outlet paid items no stage recipe makes: " + made.keySet()
                + " against " + payout.all());
        for (var entry : payout.sure().entrySet()) {
            long paid = made.getOrDefault(entry.getKey(), 0L) + unejected.getOrDefault(entry.getKey(), 0L);
            h.assertTrue(paid == batches * entry.getValue(), scenario + ": " + batches + " batches paid " + paid + " " + entry.getKey()
                    + ", not " + entry.getValue() + " each");
        }
        return report;
    }

    private static void scenario(GameTestHelper h, int rpm, RefineryMesh mesh) {
        var plants = plants(h, rpm, mesh);
        String name = "quarry_full_line_" + rpm + "rpm" + (mesh == RefineryMesh.NONE ? "" : "_" + mesh.getSerializedName() + "_mesh");
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(Math.abs(plants[0].getSpeed()) == rpm && Math.abs(plants[1].getSpeed()) == rpm,
                        "refineries not up to speed: " + plants[0].getSpeed() + ", " + plants[1].getSpeed()))
                .thenExecute(() -> {
                    var next = new ArrayDeque<>(List.of(plants));
                    ProductionBenchmarkGameTests.benchmark(h, seed -> hour(h, name, next.pop(), rpm, mesh, seed), r -> {});
                });
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkQuarryFullLineAt32Rpm(GameTestHelper h) { scenario(h, 32, RefineryMesh.NONE); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkQuarryFullLineAt64Rpm(GameTestHelper h) { scenario(h, 64, RefineryMesh.NONE); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkQuarryFullLineAt128Rpm(GameTestHelper h) { scenario(h, 128, RefineryMesh.NONE); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkQuarryFullLineAt256Rpm(GameTestHelper h) { scenario(h, 256, RefineryMesh.NONE); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkQuarryFullLineWithFiberMesh(GameTestHelper h) { scenario(h, MESH_RPM, RefineryMesh.FIBER); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkQuarryFullLineWithIronMesh(GameTestHelper h) { scenario(h, MESH_RPM, RefineryMesh.IRON); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkQuarryFullLineWithCopperMesh(GameTestHelper h) { scenario(h, MESH_RPM, RefineryMesh.COPPER); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkQuarryFullLineWithBrassMesh(GameTestHelper h) { scenario(h, MESH_RPM, RefineryMesh.BRASS); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkQuarryFullLineWithGoldMesh(GameTestHelper h) { scenario(h, MESH_RPM, RefineryMesh.GOLD); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkQuarryFullLineWithDiamondMesh(GameTestHelper h) { scenario(h, MESH_RPM, RefineryMesh.DIAMOND); }
}
