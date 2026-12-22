package dev.zythis.coppermine;

import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.task.ItemTask;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** #430/#432: one progression card per mesh tier, each backed by recipes that every profile loads unchanged. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class MeshCardGameTests {
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void everyMeshTierHasACardAndTheSameRecipesInEveryProfile(GameTestHelper h) throws Exception {
        var recipes = h.getLevel().getRecipeManager();
        for (var mesh : RefineryMesh.values()) {
            if (mesh == RefineryMesh.NONE) continue;
            var item = mesh.sample().getItem();
            var id = BuiltInRegistries.ITEM.getKey(item);
            var card = CommissionRewardGameTests.quest("quarryworks." + id.getPath());
            h.assertTrue(card.getTasks().stream().anyMatch(t -> t instanceof ItemTask task && task.getItemStack().is(item)),
                "the " + id.getPath() + " card does not ask for the mesh");
            var keys = new java.util.ArrayList<ResourceLocation>();
            for (var feed : new String[]{"", "_from_sand", "_from_cobblestone"}) keys.add(id.withPath("sifting/" + id.getPath() + feed));
            if (mesh != RefineryMesh.FIBER) keys.add(id);
            for (var key : keys) {
                h.assertTrue(recipes.byKey(key).isPresent(), "the card's recipe " + key + " is not loaded");
                for (var mode : IndustrialProfile.values()) {
                    if (mode == IndustrialProfile.NORMAL) continue;
                    try (var pack = IndustrialRecipePack.pack(mode).open()) {
                        h.assertTrue(pack.getResource(PackType.SERVER_DATA, key.withPath("recipe/" + key.getPath() + ".json")) == null,
                            mode.id() + " replaces the card's " + key + " recipe");
                    }
                }
            }
        }
        h.assertTrue(ServerQuestFile.INSTANCE != null, "no FTB book");
        h.succeed();
    }
}
