package dev.zythis.coppermine;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class UnderworksCourtGameTests {
    @GameTest(template="test_room")
    public static void realGridSitesCanDrawEveryHallAndBothAnnexesOnOneDeck(GameTestHelper h) {
        var level = h.getLevel();
        var layout = new DungeonLayout(716492L);
        var halls = new HashSet<String>();
        var annexes = new HashSet<String>();
        var rotations = new HashSet<Rotation>();
        int sampled = 0;
        for (int x=49; x<=81; x++) for (int z=-16; z<=16; z++) {
            if (!layout.vault(x,64,z)) continue;
            var center = new BlockPos(x*64+32,64,z*64+32);
            h.assertTrue(layout.courtSeed(center,true) == (716492L ^ center.asLong()), "legacy pool seed changed");
            var pieces = new StructurePiecesBuilder();
            ExplorationSettlements.addUnderworksCourt(level.getStructureManager(), level.registryAccess(), pieces,
                center, layout.courtSeed(center,false));
            var buildings = pieces.build().pieces();
            var hall = (PoolElementStructurePiece)buildings.getFirst();
            halls.add(hall.getElement().toString());
            rotations.add(hall.getRotation());
            annexes.add(((PoolElementStructurePiece)buildings.getLast()).getElement().toString());
            if (x == 65 && z == 0) {
                h.assertTrue(hall.getElement().toString().contains("cinder_exchange")
                    && hall.getRotation() == Rotation.CLOCKWISE_90, "review route no longer reaches the north-facing Exchange");
            }
            sampled++;
        }
        h.assertTrue(sampled >= 60 && halls.size() == 6 && annexes.size() == 2 && rotations.size() == 4,
            "aligned sites lost pool choices, halls=" + halls.size() + " annexes=" + annexes.size() + " rotations=" + rotations.size());
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void underworksPlannerPlacesAllSixCourtsWithinOneDeck(GameTestHelper h) {
        var level = h.getLevel();
        var center = new BlockPos(-96, 80, 160);
        var names = Set.of("tide_pump", "relay_archive", "lost_foundry", "counterweight_gallery", "bellfoundry_ring", "cinder_exchange");
        var seen = new HashSet<String>();
        for (int sample = 0; sample < 96; sample++) {
            var pieces = new StructurePiecesBuilder();
            ExplorationSettlements.addUnderworksCourt(level.getStructureManager(), level.registryAccess(), pieces,
                center, (sample * 0x9E3779B97F4A7C15L) ^ center.asLong());
            var court = (PoolElementStructurePiece)pieces.build().pieces().getFirst();
            var box = court.getBoundingBox();
            h.assertTrue(box.minX() >= center.getX()-21 && box.maxX() <= center.getX()+21 &&
                box.minZ() >= center.getZ()-21 && box.maxZ() <= center.getZ()+21 &&
                box.minY()==center.getY() && box.maxY()<center.getY()+DungeonLayout.DECK, "court spills beyond its deck");
            for (var name : names) if (court.getElement().toString().contains("expedition/v1/" + name)) seen.add(name);
        }
        h.assertTrue(seen.equals(names), "unreachable Underworks court in worldgen: observed "+seen);
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void arenaHoardContainsItsNamedWorkingTrophyAndReleasesOnce(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 2, 2));
        var ledger = SurveyVault.Ledger.of(level);
        try {
            for (boolean bell : new boolean[]{true, false}) {
                String name = bell ? "bellfoundry_ring" : "cinder_exchange";
                var template = level.getStructureManager().get(Copperline.id("expedition/v1/"+name)).orElseThrow();
                var seal = template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), ExpeditionContent.VAULT.get()).getFirst();
                level.setBlockAndUpdate(pos, ExpeditionContent.VAULT.get().defaultBlockState());
                var vault = (SurveyVaultEntity)level.getBlockEntity(pos);
                vault.configure(seal.nbt().getString("Schematic"));
                h.assertTrue(vault.definition()!=null, "arena schema rejected: "+vault.problem());
                var record = vault.encounter(level);
                SurveyVault.release(level, pos, record);
                var chest = (BarrelBlockEntity)level.getBlockEntity(pos);
                assertHoard(h, chest, bell ? "bellfoundry_hoard" : "cinder_hoard");
                var lootKey = chest.getLootTable();
                if (lootKey == null) chest.clearContent();
                SurveyVault.release(level, pos, record);
                h.assertTrue(record.claimed && level.getBlockEntity(pos) == chest, "second release replaced the purse");
                h.assertTrue(lootKey == null ? chest.getLootTable() == null && chest.isEmpty() : lootKey.equals(chest.getLootTable()),
                    "second release changed the purse");
                chest.setLootTable(null);
                ledger.sites.remove(pos.asLong());
            }
        } finally {
            ledger.sites.remove(pos.asLong());
            ledger.setDirty();
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
        h.succeed();
    }

    static void assertHoard(GameTestHelper h, BarrelBlockEntity barrel, String loot) {
        Container rolled = barrel;
        if (SurveyVault.lootr()) {
            var key = barrel.getLootTable();
            h.assertTrue(key != null && key.location().equals(Copperline.id("chests/" + loot)), "wrong personal hoard");
            // Inspect a sample roll without unpacking the barrel that Lootr will convert.
            var level = h.getLevel();
            var params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(barrel.getBlockPos()))
                .create(LootContextParamSets.CHEST);
            rolled = new SimpleContainer(27);
            level.getServer().reloadableRegistries().getLootTable(key).fill(rolled, params, 181L);
        } else {
            h.assertTrue(barrel.getLootTable() == null, "shared hoard should already be rolled");
        }
        boolean bell = loot.equals("bellfoundry_hoard");
        int trophies = 0, diamonds = 0;
        for (int slot = 0; slot < rolled.getContainerSize(); slot++) {
            var stack = rolled.getItem(slot);
            if (stack.is(Items.DIAMOND)) diamonds += stack.getCount();
            if (stack.is(bell ? Items.BELL : Items.GOAT_HORN)) {
                h.assertTrue(stack.getHoverName().getString().equals(bell ? "Last Bell of the Brass Watch" : "The Auctioneer’s Last Call"),
                    "trophy name or component encoding was lost");
                trophies += stack.getCount();
            }
        }
        h.assertTrue(trophies == 1 && diamonds >= 2 && diamonds <= 4, "missing or inflated guaranteed hoard");
    }
}
