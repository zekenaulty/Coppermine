package dev.zythis.coppermine;

import com.google.gson.GsonBuilder;
import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllRecipeTypes;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * #398: a powered Artisan in Process mode cuts one Pressure Frame into eight Mill Bushings with either saw it can
 * hold, as Expert and Extreme ask for them. Difficulty packs can replace only crafting and integration recipes, and
 * neither ships its own frame or bushing recipe, so these runs use the recipe an Expert or Extreme world uses.
 * Each run logs one {@code COPPERMINE-MEASURE} line with its ticks, wear and practice.
 */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class ArtisanMillBushingGameTests {
    private ArtisanMillBushingGameTests() {}

    private static final String MARKER = "COPPERMINE-MEASURE ";
    private static final ResourceLocation CUT = Copperline.id("industry/mill_bushing");
    private static final ResourceLocation FRAME = Copperline.id("industry/pressure_frame");
    private static Item part(String path) { return BuiltInRegistries.ITEM.get(Copperline.id(path)); }

    @GameTest(template = "test_room", timeoutTicks = 600)
    public static void anArtisanWithAMechanicalSawCutsAPressureFrameIntoEightBushingsAt256Rpm(GameTestHelper h) {
        cut(h, AllBlocks.MECHANICAL_SAW.asStack(), "mechanical_saw", 256);
    }

    @GameTest(template = "test_room", timeoutTicks = 600)
    public static void anArtisanWithASawArborCutsAPressureFrameIntoEightBushingsAt256Rpm(GameTestHelper h) {
        cut(h, arbor(h), "saw_arbor", 256);
    }

    /** A Hand Crank's speed, so a player can compare it with cranking the saw themself. */
    @GameTest(template = "test_room", timeoutTicks = 2400)
    public static void anArtisanWithAMechanicalSawCutsAPressureFrameIntoEightBushingsAt32Rpm(GameTestHelper h) {
        cut(h, AllBlocks.MECHANICAL_SAW.asStack(), "mechanical_saw", 32);
    }

    private static ItemStack arbor(GameTestHelper h) {
        var plan = ToolmakingMenu.plan(OmniToolGameTests.fresh(), new ItemStack(ToolmakingContent.SAW_ARBOR.get()), null);
        h.assertTrue(plan.status() == ToolmakingMenu.TREAT, "the bench did not fit a Saw Arbor");
        return plan.result();
    }

    /** The recipes the hard profiles use for the frame, the bushing and the gear stage that spends it. */
    private static void sameOnExpertAndExtreme(GameTestHelper h) {
        var resources = h.getLevel().getServer().getResourceManager();
        var recipes = h.getLevel().getRecipeManager();
        var cut = recipes.byKey(CUT);
        h.assertTrue(cut.isPresent() && cut.get().value().getType() == AllRecipeTypes.CUTTING.getType(),
            "the bushing is no longer a saw cut: " + cut.map(r -> r.value().getType()).orElse(null));
        h.assertTrue(recipes.byKey(FRAME).isPresent(), "the Pressure Frame recipe is missing");
        int bushings = 1;
        for (var profile : List.of(IndustrialProfile.EXPERT, IndustrialProfile.EXTREME)) {
            for (var id : List.of(CUT, FRAME))
                h.assertTrue(resources.getResource(Copperline.id("industrial_profiles/" + profile.id() + "/"
                        + id.getNamespace() + "/" + id.getPath() + ".json")).isEmpty(),
                    profile.id() + " now ships its own " + id + "; run this check with that recipe");
            // A file the same lookup must find, so the empty results above are not a wrong path.
            var stage = resources.getResource(Copperline.id("industrial_profiles/" + profile.id() + "/coppermine/mill_gear_stage.json"));
            h.assertTrue(stage.isPresent(), profile.id() + " gear stage override not found; the profile lookup is wrong");
            try (var reader = stage.get().openAsReader()) {
                var text = reader.lines().reduce("", String::concat);
                int count = text.split("coppermine:mill_bushing", -1).length - 1;
                h.assertTrue(count == bushings, profile.id() + " gear stage takes " + count + " bushings, expected " + bushings);
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
            bushings++;
        }
    }

    private static void cut(GameTestHelper h, ItemStack tool, String option, int rpm) {
        sameOnExpertAndExtreme(h);
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(3, 2, 3));
        var golem = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        if (rpm != 256) RollCrusherGameTests.motor(h.getLevel(), golem.getBlockPos().relative(Direction.SOUTH), Direction.NORTH, rpm);
        var frame = part("pressure_frame");
        var bushing = part("mill_bushing");
        h.assertTrue(table.depositDrawer(-1, new ItemStack(frame), false).isEmpty(), "the table refused the frame");
        golem.tool.setStackInSlot(0, tool.copy());
        // Discovery from the product alone, as a JEI drop does it.
        golem.select(new ItemStack(bushing), null);
        h.assertTrue(golem.mode() == ArtisanGolemEntity.Mode.PROCESS && CUT.equals(golem.selected()),
            "the Artisan did not find the saw cut for a Mill Bushing: mode " + golem.mode() + ", recipe " + golem.selected());
        golem.configureProduction(ProductionSettings.CONTINUOUS);
        long cutting = golem.skills().experience(GolemSkills.Discipline.CUTTING);
        long start = h.getLevel().getGameTime();
        long[] done = {-1};
        h.startSequence()
            .thenWaitUntil(() -> {
                h.assertTrue(table.countItem(bushing) == 8, "waiting for bushings: " + table.countItem(bushing) + " · " + golem.status());
                if (done[0] < 0) done[0] = h.getLevel().getGameTime() - start;
            })
            .thenIdle(40)
            .thenExecute(() -> {
                var fitted = golem.fittedTool();
                h.assertTrue(table.countItem(frame) == 0 && table.countItem(bushing) == 8 && golem.batches() == 1 && golem.lastBatch() == 1,
                    "expected one frame spent for eight bushings in one batch: frames " + table.countItem(frame) + ", bushings "
                        + table.countItem(bushing) + ", batches " + golem.batches() + ", last " + golem.lastBatch());
                h.assertTrue(golem.toolChanges() == 0, "the Artisan changed tools for a cut its own saw can make: " + fitted);
                long practice = golem.skills().experience(GolemSkills.Discipline.CUTTING) - cutting;
                h.assertTrue(practice == 1, "one cut should give the Artisan one Cutting practice, got " + practice);
                int wear = 0;
                long woodcutting = 0;
                if (OmniTool.is(tool)) {
                    wear = fitted.getDamageValue() - tool.getDamageValue();
                    woodcutting = OmniTool.experience(fitted).get(OmniTool.Function.WOODCUTTING);
                    h.assertTrue(OmniTool.id(fitted).equals(OmniTool.id(tool)) && wear == 1 && woodcutting == 1,
                        "a Saw Arbor cut should wear its Omni-Tool once and teach one woodcutting: wear " + wear + ", woodcutting " + woodcutting);
                } else {
                    h.assertTrue(AllBlocks.MECHANICAL_SAW.isIn(fitted) && fitted.getCount() == 1,
                        "the Mechanical Saw was used up or swapped: " + fitted);
                }
                var report = new LinkedHashMap<String, Object>();
                report.put("scenario", "artisan_mill_bushing_" + option + "_" + rpm + "rpm");
                report.put("issue", 398);
                report.put("recipe", CUT.toString());
                report.put("tool", option);
                report.put("rpm", rpm);
                report.put("ticks_to_eight_bushings", done[0]);
                report.put("frames_spent", 1);
                report.put("bushings", table.countItem(bushing));
                report.put("tool_wear", wear);
                report.put("omni_tool_woodcutting", woodcutting);
                report.put("artisan_cutting_practice", practice);
                LogUtils.getLogger().info(MARKER + new GsonBuilder().disableHtmlEscaping().create().toJson(report));
            })
            .thenSucceed();
    }
}
