package dev.zythis.coppermine;

import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import com.simibubi.create.content.kinetics.millstone.MillingRecipe;
import dev.ftb.mods.ftblibrary.snbt.SNBT;
import dev.ftb.mods.ftbquests.quest.reward.ItemReward;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * #432, the owner's decision: Expert and Extreme replace the free first pair of Crushing Wheels with a pre-wheel grit
 * route. Their Millstones turn Cobbled Deepslate into gravel and a 25% chance of Redstone Grit, and The Shed with Two
 * Wheels pays nothing there. Easy and Normal keep the pair, once per team, and gain no Millstone recipe.
 * The test server loads only its own profile, so these read each bundle and profile recipe as shipped, the way
 * KilnCommissionProfileGameTests does. AssayQuestGameTests covers the live card's once-per-team claim.
 */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class WheelCommissionProfileGameTests {
    static final String WHEEL = "assay.wheel_commission";
    static final String GRIT_RECIPE = "/data/coppermine/industrial_profiles/%s/coppermine/milling/cobbled_deepslate.json";

    static boolean hard(IndustrialProfile profile) {
        return profile == IndustrialProfile.EXPERT || profile == IndustrialProfile.EXTREME;
    }

    static CompoundTag card(IndustrialProfile profile, String chapter, String id) throws Exception {
        var file = FMLPaths.CONFIGDIR.get().resolve(QuestBundles.folder(profile)).resolve("chapters/" + chapter + ".snbt");
        var quests = SNBT.readLines(Files.readAllLines(file, StandardCharsets.UTF_8)).getList("quests", Tag.TAG_COMPOUND);
        for (int i = 0; i < quests.size(); i++)
            if (quests.getCompound(i).getString("id").equals(id)) return quests.getCompound(i);
        return null;
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void onlyEasyAndNormalPayTheFirstWheelPair(GameTestHelper h) throws Exception {
        var l = h.getLevel();
        var lookup = l.getServer().registryAccess();
        var id = String.format("%016X", CommissionRewardGameTests.stable("quest/" + WHEEL));
        var parent = CommissionRewardGameTests.quest(WHEEL);
        for (var profile : IndustrialProfile.values()) {
            var quest = card(profile, "assay", id);
            h.assertTrue(quest != null, "the " + profile.id() + " bundle lost The Shed with Two Wheels");
            var rewards = quest.getList("rewards", Tag.TAG_COMPOUND);
            if (hard(profile)) {
                h.assertTrue(rewards.isEmpty(), profile.id() + " still pays the first wheel pair: " + rewards);
                continue;
            }
            h.assertTrue(rewards.size() == 1, profile.id() + " wheel card pays " + rewards);
            var tag = rewards.getCompound(0);
            var reward = new ItemReward(0L, parent);
            reward.readData(tag, lookup);
            h.assertTrue(tag.getBoolean("team_reward"), profile.id() + " wheel pair is no longer once per team: " + tag);
            var p = CopperlineGameTests.actor(l, new GameProfile(UUID.randomUUID(), "Wheels" + profile.id()));
            h.assertTrue(reward.claim(p, false), profile.id() + " wheel reward refused delivery: " + tag);
            int wheels = p.getInventory().countItem(BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:crushing_wheel")));
            h.assertTrue(wheels == 2, profile.id() + " delivered " + wheels + " Crushing Wheels, not 2");
        }
        h.succeed();
    }

    /** No other card in a hard profile's bundle hands out a Crushing Wheel instead. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void hardProfilesHaveNoOtherFreeWheel(GameTestHelper h) throws Exception {
        for (var profile : IndustrialProfile.values()) {
            if (!hard(profile)) continue;
            var folder = FMLPaths.CONFIGDIR.get().resolve(QuestBundles.folder(profile)).resolve("chapters");
            try (var files = Files.list(folder)) {
                for (var file : files.filter(f -> f.toString().endsWith(".snbt")).toList()) {
                    var quests = SNBT.readLines(Files.readAllLines(file, StandardCharsets.UTF_8)).getList("quests", Tag.TAG_COMPOUND);
                    for (int i = 0; i < quests.size(); i++) {
                        var rewards = quests.getCompound(i).getList("rewards", Tag.TAG_COMPOUND);
                        for (int r = 0; r < rewards.size(); r++)
                            h.assertTrue(!rewards.getCompound(r).getCompound("item").getString("id").equals("create:crushing_wheel"),
                                    profile.id() + " " + file.getFileName() + " still pays a Crushing Wheel on card "
                                            + quests.getCompound(i).getString("id"));
                    }
                }
            }
        }
        h.succeed();
    }

    /**
     * Expert and Extreme ship the recipe PreWheelRedstoneGameTests measured: one gravel and a 25% chance of one grit per
     * Cobbled Deepslate, 250 ticks. Easy ships none, and Normal's base data has none.
     */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void hardProfilesMillTheMeasuredGritRecipe(GameTestHelper h) throws Exception {
        var l = h.getLevel();
        var ops = l.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        var measured = (MillingRecipe) l.getRecipeManager().byKey(Copperline.id("test/millstone_deepslate_redstone_experiment"))
                .orElseThrow().value();
        var grit = BuiltInRegistries.ITEM.get(Copperline.id("redstone_grit"));
        h.assertTrue(l.getRecipeManager().byKey(Copperline.id("milling/cobbled_deepslate")).isEmpty(),
                "Normal's base data mills Cobbled Deepslate for grit");
        for (var profile : IndustrialProfile.values()) {
            if (profile == IndustrialProfile.NORMAL) continue;
            InputStream in = WheelCommissionProfileGameTests.class.getResourceAsStream(GRIT_RECIPE.formatted(profile.id()));
            if (!hard(profile)) {
                h.assertTrue(in == null, profile.id() + " ships the hard profiles' grit recipe");
                continue;
            }
            h.assertTrue(in != null, profile.id() + " lost its Cobbled Deepslate Millstone recipe");
            Recipe<?> parsed;
            try (var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                parsed = Recipe.CODEC.parse(ops, JsonParser.parseReader(reader)).getOrThrow();
            }
            h.assertTrue(parsed instanceof MillingRecipe, profile.id() + " grit recipe is not a Millstone recipe");
            var recipe = (MillingRecipe) parsed;
            var out = recipe.getRollableResults();
            h.assertTrue(recipe.getIngredients().size() == 1 && recipe.getIngredients().getFirst().test(new ItemStack(Items.COBBLED_DEEPSLATE)),
                    profile.id() + " grit recipe takes the wrong input");
            h.assertTrue(out.size() == 2 && out.get(0).getStack().is(Items.GRAVEL) && out.get(0).getStack().getCount() == 1
                            && out.get(0).getChance() == 1 && out.get(1).getStack().is(grit) && out.get(1).getStack().getCount() == 1
                            && out.get(1).getChance() == 0.25f,
                    profile.id() + " grit recipe pays " + out.stream().map(o -> o.getStack() + "@" + o.getChance()).toList());
            h.assertTrue(recipe.getProcessingDuration() == measured.getProcessingDuration()
                            && measured.getRollableResults().get(1).getChance() == out.get(1).getChance(),
                    profile.id() + " grit recipe no longer matches the one PreWheelRedstoneGameTests measures");
        }
        h.succeed();
    }
}
