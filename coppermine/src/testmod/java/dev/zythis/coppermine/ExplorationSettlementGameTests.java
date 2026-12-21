package dev.zythis.coppermine;

import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ExplorationSettlementGameTests {
    @GameTest(template="test_room", timeoutTicks=40)
    public static void roadGraphsRotateAndFitTheSupportedFootprint(GameTestHelper h) {
        var level = h.getLevel();
        var origin = new BlockPos(-19, 65, 29);
        var rotations = new HashSet<Rotation>();
        var socketsRandom = net.minecraft.util.RandomSource.create(49302L);
        for (int seed = 0; seed < 12; seed++) {
            int lastCount = 0;
            for (int size = 0; size < 3; size++) {
                var builder = new StructurePiecesBuilder();
                ExplorationSettlements.addPieces(level.getStructureManager(), level.registryAccess(), builder, origin,
                    WorldStarts.Kind.STONE, false, size, seed);
                var box = builder.getBoundingBox();
                var pieces = builder.build().pieces();
                rotations.add(((PoolElementStructurePiece)pieces.getFirst()).getRotation());
                h.assertTrue(pieces.size() >= lastCount + 4, "larger size needs additional frontages");
                lastCount = pieces.size();
                // Size 2 reaches about 73 blocks; the terrain margin must still fit the eight-chunk reference reach.
                h.assertTrue(box.minX() >= origin.getX()-80 && box.maxX() <= origin.getX()+80 &&
                             box.minZ() >= origin.getZ()-80 && box.maxZ() <= origin.getZ()+80, "layout outgrew island at seed " + seed + " " + box);
                h.assertTrue(box.minY() >= origin.getY()-1 && box.maxY() <= origin.getY()+16, "terrain projection shifted the street level");

                // A house, farm, or fitter doorway must stand one step away from a matching street socket.
                var entrances = new HashSet<BlockPos>();
                var frontages = new HashSet<BlockPos>();
                var industry = new HashSet<BlockPos>();
                var streetEnds = new HashSet<BlockPos>();
                var buildings = new java.util.ArrayList<PoolElementStructurePiece>();
                buildings.add((PoolElementStructurePiece)pieces.getFirst());
                for (var piece : pieces) {
                    var p = (PoolElementStructurePiece)piece;
                    boolean building = false;
                    for (var j : p.getElement().getShuffledJigsawBlocks(level.getStructureManager(), p.getPosition(), p.getRotation(), socketsRandom)) {
                        if (j.nbt() == null) continue;
                        var front = net.minecraft.world.level.block.JigsawBlock.getFrontFacing(j.state());
                        if (j.nbt().getString("name").equals("minecraft:street"))
                            streetEnds.add(j.pos().relative(front));
                        if (!j.nbt().getString("name").equals("minecraft:building_entrance")) continue;
                        if (j.nbt().getString("pool").endsWith("/houses")) {
                            frontages.add(j.pos().relative(front));
                            // A plaza street's open side mirrors its doorway across the three-wide road.
                            if (p.getElement().toString().contains("streets/straight_02"))
                                frontages.add(j.pos().relative(front.getOpposite(), 3));
                        } else if (p.getElement().toString().contains("coppermine:village/v1/")) {
                            industry.add(j.pos());
                            building = true;
                        } else {
                            entrances.add(j.pos());
                            building = true;
                        }
                    }
                    if (building || p.getElement().toString().contains("industrial_road")) buildings.add(p);
                }
                h.assertTrue(frontages.containsAll(entrances), "a rotated door misses its road");
                int fewest = new int[]{12, 22, 36}[size];
                h.assertTrue(entrances.size() >= fewest, "too few plots at size " + size + " seed " + seed + ": " + entrances.size());
                for (int a = 0; a < buildings.size(); a++) for (int b = a + 1; b < buildings.size(); b++)
                    h.assertFalse(buildings.get(a).getBoundingBox().intersects(buildings.get(b).getBoundingBox()),
                        "buildings overlap at size " + size + " seed " + seed + ": " + buildings.get(a).getElement() + " and " + buildings.get(b).getElement());
                streetEnds.addAll(frontages);
                h.assertTrue(streetEnds.containsAll(industry) && industry.size() == (size + 1) * (size + 1),
                    "industrial buildings must extend the original roads without replacing the old plots · size "
                        + size + " seed " + seed + " discovered " + industry.size());
            }
        }
        h.assertTrue(rotations.size() >= 3, "all villages faced the same way");
        h.succeed();
    }

    @GameTest(template="test_room", timeoutTicks=30)
    public static void everyDungeonHasOneDryVaultAndVillagersCanClaimTheirVise(GameTestHelper h) {
        var level = h.getLevel();
        var manager = level.getStructureManager();
        for (var name : new String[]{"tide_pump", "relay_archive", "lost_foundry"}) {
            var t = manager.get(Copperline.id("expedition/v1/" + name)).orElseThrow();
            for (Rotation rotation : Rotation.values()) {
                var settings = new StructurePlaceSettings().setRotation(rotation);
                var vaults = t.filterBlocks(BlockPos.ZERO, settings, ExpeditionContent.VAULT.get());
                h.assertTrue(vaults.size() == 1, "missing or duplicate survey vault in " + name);
                h.assertTrue(vaults.getFirst().pos().equals(new BlockPos(35,3,14).rotate(rotation)), "wrong rotated vault position");
            }
        }
        var poi = PoiTypes.forState(LineFitter.VISE.get().defaultBlockState()).orElseThrow();
        h.assertTrue(poi.is(LineFitter.SITE.getKey()) && LineFitter.JOB.get().heldJobSite().test(poi), "vise wasn't a valid native villager job site");
        h.succeed();
    }
}
