package dev.zythis.coppermine;

import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class GalleryViewGameTests {
    private GalleryViewGameTests() {}

    private static TieredStorageEntity place(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(3, 3, 3));
        h.getLevel().setBlockAndUpdate(pos, TieredStorageContent.barrel(StorageTier.NETHERITE).defaultBlockState());
        return (TieredStorageEntity) h.getLevel().getBlockEntity(pos);
    }

    private static ItemStack variant(int i, int amount) {
        var stack = new ItemStack(Items.COBBLESTONE, amount);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Keep this name private " + i));
        return stack;
    }

    @GameTest(template = "test_room")
    public static void entrySampleIsFrozenAndNeverUnpacksOrReservesItems(GameTestHelper h) {
        var barrel = place(h);
        var pos = barrel.getBlockPos();
        var empty = new GalleryView(UUID.randomUUID(), pos, false, GalleryView.inspect(barrel));
        h.assertTrue(empty.pages() == 1 && empty.page(0).isEmpty(), "missing empty view");
        barrel.setItem(0, new ItemStack(Items.DIRT));
        barrel.setItem(1, variant(0, 4));
        barrel.setItem(2, new ItemStack(Items.COBBLESTONE, 62));
        barrel.setItem(3, variant(1, 2));
        barrel.setItem(4, variant(0, 7));
        var before = barrel.getItems().stream().map(ItemStack::copy).toList();
        var entry = GalleryView.inspect(barrel);
        h.assertTrue(entry.equals(List.of(new GalleryView.Bay(Items.DIRT, 0, 1),
                new GalleryView.Bay(Items.COBBLESTONE, 1, 11), new GalleryView.Bay(Items.COBBLESTONE, 0, 62),
                new GalleryView.Bay(Items.COBBLESTONE, 2, 2))), "component variants merged or slot order lost");
        for (int i = 0; i < before.size(); i++)
            h.assertTrue(ItemStack.matches(before.get(i), barrel.getItem(i)), "inspection changed slot " + i);
        var removed = barrel.removeItem(1, 3);
        h.assertTrue(ItemStack.matches(removed, variant(0, 3)) && entry.get(1).count() == 11
                && GalleryView.inspect(barrel).get(1).count() == 8, "external transfer changed old snapshot");
        barrel.clearContent();
        barrel.setLootTable(BuiltInLootTables.SIMPLE_DUNGEON);
        try {
            GalleryView.inspect(barrel);
            h.fail("pending loot was sampled");
        } catch (IllegalArgumentException expected) {
            h.assertTrue(barrel.getLootTable() != null, "inspection unpacked pending loot");
        }
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void fullGalleryHasBoundedAnonymousPagesOnTheWire(GameTestHelper h) {
        var barrel = place(h);
        h.assertTrue(barrel.getContainerSize() == 126, "maximum size changed");
        for (int i = 0; i < 126; i++) barrel.setItem(i, variant(i, 64));
        var view = new GalleryView(UUID.randomUUID(), GalleryShell.center(2), true, GalleryView.inspect(barrel));
        var wire = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess());
        try {
            GalleryView.CODEC.encode(wire, view);
            int bytes = wire.readableBytes();
            h.assertTrue(bytes <= 1024, "126 distinct keys used " + bytes + " bytes");
            h.assertTrue(view.equals(GalleryView.CODEC.decode(wire)) && !wire.isReadable(), "view did not round trip");
        } finally {
            wire.release();
        }
        h.assertTrue(view.bays().size() == 126 && view.pages() == 16 && view.page(-1).size() == 6
                && view.page(0).size() == 8 && view.page(16).equals(view.page(0))
                && view.bays().getLast().variant() == 126, "page truncation, wrap or variant count");
        for (int i = 0; i < 126; i++) barrel.setItem(i, new ItemStack(Items.COBBLESTONE, 64));
        h.assertTrue(GalleryView.inspect(barrel).equals(List.of(new GalleryView.Bay(Items.COBBLESTONE, 0, 8064))),
                "quarry did not collapse to one exact count");
        h.succeed();
    }
}
