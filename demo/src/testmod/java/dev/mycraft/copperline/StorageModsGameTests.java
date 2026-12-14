package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The pack's storage mods load and behave as ordinary item containers for machines and pipes. */
@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public final class StorageModsGameTests {
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void ironChestsAndMetalBarrelsAcceptItemsFromMachines(GameTestHelper h) {
        int slot = 0;
        for (var id : new String[]{"upgraded_chests:iron_chest", "metalbarrels:iron_barrel", "metalbarrels:copper_barrel"}) {
            var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id));
            h.assertTrue(block != Blocks.AIR, "missing " + id);
            var local = new BlockPos(1 + slot * 2, 1, 1);
            h.setBlock(local, block);
            var at = h.absolutePos(local);
            var handler = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, at, Direction.UP);
            h.assertTrue(handler != null, id + " exposes no item handler");
            h.assertTrue(handler.getSlots() > 27, id + " is no bigger than a vanilla chest: " + handler.getSlots());
            var rest = handler.insertItem(0, new ItemStack(Items.COPPER_INGOT, 64), false);
            h.assertTrue(rest.isEmpty() && handler.getStackInSlot(0).getCount() == 64, id + " refused a stack");
            slot++;
        }
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void lootrTreasureContainersAreRegistered(GameTestHelper h) {
        for (var id : new String[]{"lootr:lootr_chest", "lootr:lootr_barrel"})
            h.assertTrue(BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)) != Blocks.AIR, "missing " + id);
        h.succeed();
    }
}
