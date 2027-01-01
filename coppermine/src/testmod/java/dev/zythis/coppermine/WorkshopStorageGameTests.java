package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorkshopStorageGameTests {
    static TieredStorageEntity upgrade(GameTestHelper h, BlockPos pos) {
        var level = h.getLevel();
        h.assertTrue(StorageUpgrade.upgrade(level, pos, StorageTier.COPPER) == StorageUpgrade.Result.UPGRADED, "kit " + pos);
        return (TieredStorageEntity) level.getBlockEntity(pos);
    }

    static void reload(BlockEntity entity) {
        var access = entity.getLevel().registryAccess();
        entity.loadWithComponents(entity.saveWithFullMetadata(access), access);
    }

    @GameTest(template = "test_room", batch = "workshop_storage", timeoutTicks = 600)
    public static void mixedFunnelOverflowKeepsTheBlockedStackAcrossReload(GameTestHelper h) {
        var level = h.getLevel();
        var middle = h.absolutePos(new BlockPos(3, 2, 3));
        var copper = TieredStorageContent.barrel(StorageTier.COPPER).defaultBlockState();
        level.setBlockAndUpdate(middle.west(), copper);
        level.setBlockAndUpdate(middle.east(), copper);
        level.setBlockAndUpdate(middle, PrecisionContent.FUNNEL.get().defaultBlockState()
            .setValue(BlockStateProperties.FACING, Direction.EAST));
        var from = (TieredStorageEntity) level.getBlockEntity(middle.west());
        var dest = (TieredStorageEntity) level.getBlockEntity(middle.east());
        var funnel = (PrecisionExtractorEntity) level.getBlockEntity(middle);
        for (int i = 0; i < 30; i++) from.setItem(i, new ItemStack(i % 2 == 0 ? Items.OAK_LOG : Items.BIRCH_LOG, 64));
        from.setItem(30, new ItemStack(Items.DIAMOND));
        for (int i = 0; i < 16; i++) dest.setItem(i, new ItemStack(Items.STONE, 64));
        funnel.policy.amount = 64;
        funnel.policy.ghosts[0] = new ItemStack(Items.OAK_LOG);
        funnel.policy.ghosts[1] = new ItemStack(Items.BIRCH_LOG);
        funnel.changed();

        h.startSequence().thenWaitUntil(() -> h.assertTrue(funnel.buffered() == 64
            && dest.countItem(Items.OAK_LOG) == 15 * 64 && dest.countItem(Items.BIRCH_LOG) == 14 * 64, "29 stacks"))
          .thenExecute(() -> {
              reload(from);
              reload(dest);
              reload(funnel);
              h.assertTrue(from.countItem(Items.BIRCH_LOG) == 0 && from.countItem(Items.OAK_LOG) == 0
                  && dest.getContainerSize() == 45 && funnel.buffered() == 64, "lost reservation");
          }).thenExecuteAfter(24, () -> {
              var port = level.getCapability(Capabilities.ItemHandler.BLOCK, middle.east(), Direction.UP);
              var drained = port.extractItem(0, 64, false);
              h.assertTrue(drained.is(Items.STONE) && drained.getCount() == 64 && funnel.buffered() == 64, "drain");
          }).thenExecuteAfter(40, () -> {
              h.assertTrue(dest.countItem(Items.STONE) == 15 * 64 && dest.countItem(Items.OAK_LOG) == 15 * 64
                  && dest.countItem(Items.BIRCH_LOG) == 15 * 64 && from.countItem(Items.DIAMOND) == 1
                  && funnel.buffered() == 0 && level.getEntitiesOfClass(ItemEntity.class, new AABB(middle).inflate(2)).isEmpty(),
                  "wrong settlement");
              LogUtils.getLogger().info("SHOP907 mixed 960 oak + 960 birch, drained 64 stone, 960 stone remain, diamond held");
          }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = "workshop_storage")
    public static void onlyAuthoredCompatibleStorageFitsAndTheBillStaysOrdinary(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        var lot = WorkshopLot.of(VillageBlueprint.SAWMILL, pos, Direction.SOUTH);
        // The Noticeboard can quote a full plan without visiting or inspecting the site.
        for (var family : List.of(VillageBlueprint.PRESS_HOUSE, VillageBlueprint.MIX_HOUSE)) {
            var remote = WorkshopLot.of(family, pos.east(4096), Direction.SOUTH);
            boolean press = family == VillageBlueprint.PRESS_HOUSE;
            int basin = press ? -1 : 1;
            var seat = remote.local(basin, 0, 2);
            var line = WorkshopPlan.of(family, 3, "automatic");
            h.assertFalse(level.hasChunkAt(seat), "need an unloaded plan");
            var rows = WaterMillPlan.survey(level, remote, line.plan(), null, true);
            int ports = 0, floors = 0;
            for (int i = 0; i < rows.size(); i++) {
                var row = rows.getCompound(i);
                h.assertFalse(row.contains("Have"), "remote inspection");
                if (row.getString("ItemKey").equals(Blocks.BARREL.getDescriptionId()) && !row.contains("LocalKey"))
                    ports++;
                if (row.getInt("X") == basin && row.getInt("Y") == 0 && row.getInt("Z") == 2
                        && row.getString("Item").equals("Floor block") && row.getString("Need").contains("Basin"))
                    floors++;
            }
            h.assertTrue(ports == (press ? 4 : 2) && floors == 1 && WorkshopInstructions.basinHeat(level, remote, family).isEmpty()
                && !level.hasChunkAt(seat), "remote quote changed the price or touched the site " + family + " ports " + ports + " floors " + floors);
        }
        var sample = Blocks.CHEST.defaultBlockState();
        var chest = new ConstructionPlan.Cell(BlockPos.ZERO, (char) 0, sample, Set.of("facing"), "Chest",
            WorkshopStorage.options(sample));
        var exact = new ConstructionPlan.Cell(BlockPos.ZERO, (char) 0, Blocks.BARREL.defaultBlockState(), Set.of());
        var plan = WorkshopPlan.of(VillageBlueprint.SAWMILL, 3, "automatic");
        var barrels = plan.plan().cells().stream().filter(c -> c.sample().is(Blocks.BARREL)).toList();
        h.assertTrue(barrels.size() == 3, "saw ports and return buffer");
        var barrel = barrels.getFirst();
        var preset = ConstructionPlan.preset("wash_mill", false, false);
        var oriented = preset.cells().stream().filter(c -> c.sample().is(Blocks.BARREL)).findFirst().orElseThrow();
        var authored = VillageSchematics.get("wash_mill").cells().stream()
            .filter(c -> c.offset().equals(oriented.offset())).findFirst().orElseThrow();
        var legacy = VillageSchematics.legacy("wash_mill");
        h.assertFalse(legacy.cells().stream().anyMatch(VillageSchematics.Cell::workshopStorage), "legacy contract changed");
        h.assertFalse(VillageSchematics.get("dispatch_post").cells().stream().anyMatch(VillageSchematics.Cell::workshopStorage),
            "addressed freight port changed");
        var survey = new ConstructionPlan("Ports", List.of(barrel));
        var station = lot.ground().offset(barrel.offset());
        var empty = WaterMillPlan.survey(level, lot, survey, null).getCompound(0);
        h.assertTrue(empty.getString("ItemKey").equals(Blocks.BARREL.getDescriptionId()) && !empty.contains("LocalKey")
            && empty.getList("Alternatives", Tag.TAG_STRING).size() == 5, "missing cheap option " + empty);
        for (var tier : StorageTier.UPGRADES) {
            level.setBlockAndUpdate(pos, TieredStorageContent.chest(tier).defaultBlockState());
            h.assertTrue(chest.matches(level, pos) && !barrel.matches(level, pos), "chest type " + tier);
            level.setBlockAndUpdate(pos.above(), Blocks.STONE.defaultBlockState());
            h.assertFalse(chest.matches(level, pos), "obstructed chest");
            level.removeBlock(pos.above(), false);
            var state = TieredStorageContent.barrel(tier).defaultBlockState();
            level.setBlockAndUpdate(pos, state.setValue(TieredBarrelBlock.FACING, Direction.UP));
            h.assertTrue(barrel.matches(level, pos) && !exact.matches(level, pos) && !chest.matches(level, pos)
                && !oriented.matches(level, pos), "type, authored facing or private palette " + tier);
            level.setBlockAndUpdate(pos, state.setValue(TieredBarrelBlock.FACING,
                oriented.sample().getValue(BlockStateProperties.FACING)));
            h.assertTrue(oriented.matches(level, pos) && authored.matches(level, pos.subtract(authored.offset()),
                net.minecraft.world.level.block.Rotation.NONE), "oriented barrel");
            level.setBlockAndUpdate(station, state);
            var row = WaterMillPlan.survey(level, lot, survey, null).getCompound(0);
            h.assertTrue(row.getString("State").equals("keep") && !row.contains("Item") && !row.contains("ItemKey"),
                "billed twice " + row);
        }
        h.succeed();
    }
}
