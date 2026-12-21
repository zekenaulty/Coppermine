package dev.zythis.coppermine;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Copperline's generated structures hold loot chests that the treasure mod Lootr turns into per-player chests. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class LootrStructureGameTests {
    private static final Map<String, Integer> CHESTS = Map.of(
            "expedition/v1/tide_pump", 3, "expedition/v1/relay_archive", 3,
            "expedition/v1/lost_foundry", 3, "expedition/v1/fitters_shop", 1);

    private static boolean lootr(GameTestHelper h, BlockPos local) {
        return BuiltInRegistries.BLOCK.getKey(h.getBlockState(local).getBlock()).getNamespace().equals("lootr");
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void generatedStructuresCarryRollableLootChests(GameTestHelper h) {
        var level = h.getLevel();
        for (var entry : CHESTS.entrySet()) {
            var template = level.getStructureManager().get(Copperline.id(entry.getKey())).orElseThrow();
            var chests = template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), Blocks.CHEST).stream()
                    .filter(info -> info.nbt() != null && info.nbt().getString("LootTable").startsWith("coppermine:chests/")).toList();
            h.assertTrue(chests.size() == entry.getValue(), entry.getKey() + " has " + chests.size() + " loot chests");
            for (var info : chests) {
                h.assertTrue(!info.nbt().contains("Items"), entry.getKey() + " pre-fills a chest, which Lootr cannot share out");
                var key = ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.parse(info.nbt().getString("LootTable")));
                var table = level.getServer().reloadableRegistries().getLootTable(key);
                h.assertTrue(table != LootTable.EMPTY, "missing loot table " + key.location());
                var params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.ZERO).create(LootContextParamSets.CHEST);
                h.assertTrue(!table.getRandomItems(params, 11L).isEmpty(), key.location() + " rolled nothing");
            }
        }
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void lootrClaimsAChestGivenALootTable(GameTestHelper h) {
        if (!SurveyVault.lootr()) { h.succeed(); return; }
        var at = new BlockPos(3, 1, 3);
        h.setBlock(at, Blocks.CHEST);
        var chest = (RandomizableContainerBlockEntity) h.getBlockEntity(at);
        chest.setLootTable(ResourceKey.create(Registries.LOOT_TABLE, Copperline.id("chests/expedition/workroom")), 7L);
        h.succeedWhen(() -> h.assertTrue(lootr(h, at), "Lootr did not claim the chest: " + h.getBlockState(at)));
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void anOpenedSurveyVaultIsALootrCache(GameTestHelper h) {
        var at = new BlockPos(4, 1, 4);
        var message = SurveyVault.release(h.getLevel(), h.absolutePos(at), new SurveyVault.Encounter(0));
        if (!SurveyVault.lootr()) {
            h.assertTrue(h.getBlockEntity(at) instanceof net.minecraft.world.level.block.entity.BarrelBlockEntity barrel && !barrel.isEmpty(),
                    "without Lootr the vault should be filled at once");
            h.succeed();
            return;
        }
        h.assertTrue(message.contains("own share"), "the vault did not announce per-player shares: " + message);
        h.succeedWhen(() -> h.assertTrue(lootr(h, at), "Lootr did not claim the opened vault: " + h.getBlockState(at)));
    }
}
