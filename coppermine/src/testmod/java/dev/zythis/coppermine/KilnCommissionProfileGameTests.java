package dev.zythis.coppermine;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftblibrary.snbt.SNBT;
import dev.ftb.mods.ftbquests.quest.reward.ItemReward;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * #432: the second-kiln card in every installed profile bundle pays that profile's own Integrated Kiln recipe.
 * The test server loads only its own profile's book. These read the other bundles as shipped and deliver them
 * through FTB's own item reward. CommissionRewardGameTests covers the live card's once-per-team claim and the
 * kiln build, and IntegrationPlanGameTests covers a teammate without the kiln lesson being unable to fabricate.
 */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class KilnCommissionProfileGameTests {
    /** Easy's smaller kiln leaves these spare. The owner kept the surplus (#432); every other profile is exact. */
    static final Map<Item, Integer> EASY_SURPLUS = Map.of(Items.CHEST, 1, Items.HOPPER, 2);

    static CompoundTag card(IndustrialProfile profile, String id) throws Exception {
        var chapter = FMLPaths.CONFIGDIR.get().resolve(QuestBundles.folder(profile)).resolve("chapters/fieldwork.snbt");
        var quests = SNBT.readLines(Files.readAllLines(chapter, StandardCharsets.UTF_8)).getList("quests", Tag.TAG_COMPOUND);
        for (int i = 0; i < quests.size(); i++)
            if (quests.getCompound(i).getString("id").equals(id)) return quests.getCompound(i);
        return null;
    }

    /** The Integrated Kiln plan a profile loads: its own override if it ships one, the base plan otherwise. */
    static JsonObject plan(IndustrialProfile profile) throws Exception {
        String own = "/data/coppermine/industrial_profiles/" + profile.id() + "/coppermine/integration/integrated_kiln.json";
        InputStream in = KilnCommissionProfileGameTests.class.getResourceAsStream(own);
        if (in == null) in = KilnCommissionProfileGameTests.class.getResourceAsStream("/data/coppermine/recipe/integration/integrated_kiln.json");
        try (var reader = new InputStreamReader(java.util.Objects.requireNonNull(in, "no kiln plan"), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    static Map<Item, Integer> parts(JsonObject plan) {
        var assembly = plan.getAsJsonObject("assembly");
        var key = assembly.getAsJsonObject("key");
        var parts = new HashMap<Item, Integer>();
        for (var row : assembly.getAsJsonArray("pattern"))
            for (char c : row.getAsString().toCharArray())
                if (c != ' ') {
                    var id = ResourceLocation.parse(key.getAsJsonObject(String.valueOf(c)).get("item").getAsString());
                    parts.merge(BuiltInRegistries.ITEM.get(id), 1, Integer::sum);
                }
        return parts;
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void eachProfilesKilnCardDeliversItsOwnRecipe(GameTestHelper h) throws Exception {
        var l = h.getLevel();
        var lookup = l.getServer().registryAccess();
        var id = String.format("%016X", CommissionRewardGameTests.stable("quest/" + CommissionRewardGameTests.KILN));
        var parent = CommissionRewardGameTests.quest(CommissionRewardGameTests.KILN);
        for (var profile : IndustrialProfile.values()) {
            var quest = card(profile, id);
            h.assertTrue(quest != null, "the " + profile.id() + " bundle lost the second-kiln card");
            var plan = plan(profile);
            var requires = plan.getAsJsonArray("requires");
            h.assertTrue(requires.size() == 1 && requires.get(0).getAsString().equals(IntegrationPlan.Mastery.KILN.getSerializedName()),
                profile.id() + " kiln plan no longer needs only the kiln lesson: " + requires);
            var p = CopperlineGameTests.actor(l, new GameProfile(UUID.randomUUID(), "Kiln" + profile.id()));
            var paid = new HashMap<Item, Integer>();
            var rewards = quest.getList("rewards", Tag.TAG_COMPOUND);
            for (int i = 0; i < rewards.size(); i++) {
                var tag = rewards.getCompound(i);
                var reward = new ItemReward(0L, parent);
                reward.readData(tag, lookup);
                h.assertTrue(tag.getBoolean("team_reward") && !reward.getItem().isEmpty(),
                    profile.id() + " kiln reward is personal or names no real item: " + tag);
                h.assertTrue(reward.claim(p, false), profile.id() + " kiln reward refused delivery: " + tag);
                paid.merge(reward.getItem().getItem(), reward.getCount(), Integer::sum);
            }
            var expected = new HashMap<>(parts(plan));
            if (profile == IndustrialProfile.EASY) EASY_SURPLUS.forEach((item, n) -> expected.merge(item, n, Integer::sum));
            h.assertTrue(paid.equals(expected), profile.id() + " kiln card pays " + paid + ", not its recipe " + expected);
            for (var e : paid.entrySet())
                h.assertTrue(p.getInventory().countItem(e.getKey()) == e.getValue(),
                    profile.id() + " delivered " + p.getInventory().countItem(e.getKey()) + " × " + e.getKey() + ", not " + e.getValue());
        }
        // The swapped parts are new claims: Expert's frame and Extreme's bank never reuse Normal's copper claim key.
        var keys = List.of("kiln_commission_copper", "kiln_commission_frame", "kiln_commission_regulator",
            "kiln_commission_frame_bank", "kiln_commission_regulator_bank");
        var seen = new HashMap<Long, String>();
        for (var k : keys) {
            var stable = CommissionRewardGameTests.stable("reward/" + CommissionRewardGameTests.KILN + "/" + k);
            h.assertTrue(seen.put(stable, k) == null, k + " shares a claim key");
        }
        h.succeed();
    }
}
