package dev.zythis.coppermine;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The pack's treasure-chest mod is loaded. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class StorageModsGameTests {
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void lootrTreasureContainersAreRegistered(GameTestHelper h) {
        for (var id : new String[]{"lootr:lootr_chest", "lootr:lootr_barrel"})
            h.assertTrue(BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)) != Blocks.AIR, "missing " + id);
        h.succeed();
    }
}
