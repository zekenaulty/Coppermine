package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import dev.zythis.coppermine.palette.BiomePaletteProcessor;
import dev.zythis.coppermine.palette.BlockPalette;
import dev.zythis.coppermine.palette.IncludeProcessor;
import dev.zythis.coppermine.palette.Palettes;
import dev.zythis.coppermine.worldedit.common.WorldEditItems;
import dev.zythis.coppermine.worldedit.server.WorldEditServerState;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Village styles: family repaints, the shipped world styles, styled generation and WorldEdit's palette apply. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class PaletteGameTests {
    @GameTest(template = "test_room")
    public static void biomeStyleDoesNotReadAnUnavailablePieceOrigin(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(1, 1, 1));
        var center = level.getChunkAt(at);
        var chunk = center.getPos();
        // Only the decorating chunk is present. A structure can extend into it from another chunk.
        var region = new WorldGenRegion(level, StaticCache2D.create(chunk.x, chunk.z, 0, (x, z) -> null),
            ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.FEATURES), center);
        var origin = at.offset(-64, 0, 0);
        var biome = level.getBiomeManager().withDifferentSource(level::getUncachedNoiseBiome).getBiome(origin);
        var palette = new BlockPalette(Map.of(), Map.of(Blocks.OAK_PLANKS, Blocks.BIRCH_PLANKS));
        var processor = new BiomePaletteProcessor(List.of(
            new BiomePaletteProcessor.Case("origin", HolderSet.direct(biome), palette)));
        var include = new IncludeProcessor(Holder.direct(new StructureProcessorList(List.of(processor))));
        var block = new StructureBlockInfo(at, Blocks.OAK_PLANKS.defaultBlockState(), null);
        var painted = include.processBlock(region, origin, at, block, block, new StructurePlaceSettings());
        h.assertTrue(painted != null && painted.state().is(Blocks.BIRCH_PLANKS),
            "the included style must still paint using the distant origin's biome");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void familiesRepaintWholeBlockSetsAndKeepTheirShape(GameTestHelper h) {
        var palette = new BlockPalette(Map.of("oak", "birch", "stone_brick", "deepslate_brick", "yellow", "light_blue", "cobblestone", "diorite"),
            Map.of(Blocks.OAK_DOOR, Blocks.SPRUCE_DOOR));
        var stair = Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST)
            .setValue(StairBlock.HALF, Half.TOP).setValue(StairBlock.SHAPE, StairsShape.OUTER_LEFT);
        var turned = palette.apply(stair);
        h.assertTrue(turned.is(Blocks.BIRCH_STAIRS) && turned.getValue(StairBlock.FACING) == Direction.EAST
            && turned.getValue(StairBlock.HALF) == Half.TOP && turned.getValue(StairBlock.SHAPE) == StairsShape.OUTER_LEFT, "stairs lost their shape: " + turned);
        var log = palette.apply(Blocks.STRIPPED_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
        h.assertTrue(log.is(Blocks.STRIPPED_BIRCH_LOG) && log.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.X, "stripped log: " + log);
        h.assertTrue(palette.apply(Blocks.DARK_OAK_PLANKS.defaultBlockState()).is(Blocks.DARK_OAK_PLANKS), "dark oak was read as oak");
        h.assertTrue(palette.apply(Blocks.STONE_BRICKS.defaultBlockState()).is(Blocks.DEEPSLATE_BRICKS), "plural base block");
        h.assertTrue(palette.apply(Blocks.STONE_BRICK_WALL.defaultBlockState()).is(Blocks.DEEPSLATE_BRICK_WALL), "brick wall");
        h.assertTrue(palette.apply(Blocks.COBBLESTONE_WALL.defaultBlockState()).is(Blocks.DIORITE_WALL), "cobblestone wall");
        var bed = palette.apply(Blocks.YELLOW_BED.defaultBlockState().setValue(BedBlock.PART, BedPart.HEAD));
        h.assertTrue(bed.is(Blocks.LIGHT_BLUE_BED) && bed.getValue(BedBlock.PART) == BedPart.HEAD, "colour family: " + bed);
        h.assertTrue(palette.apply(Blocks.OAK_DOOR.defaultBlockState()).is(Blocks.SPRUCE_DOOR), "an explicit block must beat its family");
        var mangrove = new BlockPalette(Map.of("oak", "mangrove"), Map.of());
        h.assertTrue(mangrove.apply(Blocks.OAK_SAPLING.defaultBlockState()).is(Blocks.OAK_SAPLING), "a missing counterpart must keep the original");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void everyHomeWorldHasALoadedVillageStyle(GameTestHelper h) {
        for (var kind : new WorldStarts.Kind[] {WorldStarts.Kind.SKY, WorldStarts.Kind.OCEAN, WorldStarts.Kind.STONE}) {
            var style = Palettes.style(h.getLevel().registryAccess(), ExplorationSettlements.villageStyle(kind));
            h.assertTrue(style.isPresent() && !Palettes.palettes(style.get().value()).isEmpty(), kind + " has no village palette");
            var palette = Palettes.palettes(style.get().value()).getFirst();
            if (kind == WorldStarts.Kind.SKY) {
                h.assertTrue(palette.resolve(Blocks.OAK_PLANKS)==Blocks.OAK_PLANKS &&
                    palette.resolve(Blocks.OAK_STAIRS)==Blocks.SPRUCE_STAIRS &&
                    palette.resolve(Blocks.COBBLESTONE)==Blocks.STONE_BRICKS, "Sky oak walls, spruce trim and masonry");
                continue;
            }
            h.assertTrue(palette.resolve(Blocks.OAK_PLANKS) != Blocks.OAK_PLANKS && palette.resolve(Blocks.COBBLESTONE) != Blocks.COBBLESTONE,
                kind + " style leaves the plains oak and cobblestone unchanged");
        }
        h.succeed();
    }

    /** A Sky Island village uses oak walls and spruce roofing, while the commissioned industrial buildings keep their exact blocks. */
    @GameTest(template = "test_room", timeoutTicks = 400)
    public static void aGeneratedVillageWearsItsWorldStyle(GameTestHelper h) {
        var level = h.getLevel();
        var floor = new BlockPos(-640000, 200, -640000);
        var site = new ExplorationSites.Site(ExplorationSites.Type.VILLAGE, floor, 0, 672941L, WorldStarts.Kind.SKY,
            new SurveyTerrainProfile(SurveyTerrainProfile.Form.RIDGE, 14, 2));
        var builder = new StructurePiecesBuilder();
        SurveyStructure.compose(level.getStructureManager(), level.registryAccess(), builder, site);
        var pieces = builder.build().pieces();
        // Pieces are saved into chunk data mid-generation: the style must survive a save and reload by name.
        var context = net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext.fromLevel(level);
        int styledSaves = 0;
        for (var piece : pieces) {
            if (!(piece instanceof PoolElementStructurePiece p)) continue;
            var tag = p.createTag(context);
            var reloaded = new PoolElementStructurePiece(context, tag);
            h.assertTrue(reloaded.getElement().toString().equals(p.getElement().toString()), "a styled piece did not reload: " + p.getElement());
            if (tag.toString().contains("coppermine:village_style/sky")) styledSaves++;
        }
        h.assertTrue(styledSaves > 0, "no saved piece names the Sky Island style");
        var bounds = BoundingBox.encapsulatingBoxes(pieces.stream().map(p -> p.getBoundingBox()).toList()).orElseThrow();
        for (int cx = bounds.minX() >> 4; cx <= bounds.maxX() >> 4; cx++)
            for (int cz = bounds.minZ() >> 4; cz <= bounds.maxZ() >> 4; cz++) {
                level.getChunk(cx, cz);
                var pos = new ChunkPos(cx, cz);
                var clip = new BoundingBox(pos.getMinBlockX(), bounds.minY(), pos.getMinBlockZ(), pos.getMaxBlockX(), bounds.maxY(), pos.getMaxBlockZ());
                for (var piece : pieces)
                    if (piece.getBoundingBox().intersects(clip))
                        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), RandomSource.create(pos.toLong()), clip, pos, BlockPos.ZERO);
            }
        int spruce = 0, pale = 0, industryRepainted = 0;
        for (var piece : pieces) {
            if (!(piece instanceof PoolElementStructurePiece p)) continue;
            String element = p.getElement().toString();
            if (element.contains("/villagers/") || element.contains("coppermine:astra")) continue;
            // Industry and the works quarter keep their commissioned palettes, so they still match their plans.
            boolean industry = element.contains("coppermine:village/v1/") || element.contains("coppermine:village/works/");
            var box = p.getBoundingBox();
            for (var at : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
                String path = BuiltInRegistries.BLOCK.getKey(level.getBlockState(at).getBlock()).getPath();

                boolean birchFamily = path.startsWith("birch_") || path.startsWith("stripped_birch_");
                if (industry) { if (birchFamily || path.startsWith("polished_diorite")) industryRepainted++; }
                else if (path.equals("spruce_stairs") || path.equals("spruce_log")) spruce++;
                else if (path.equals("birch_planks") || path.equals("polished_diorite")) pale++;
            }
        }
        for (var at : BlockPos.betweenClosed(bounds.minX(), bounds.minY(), bounds.minZ(), bounds.maxX(), bounds.maxY(), bounds.maxZ()))
            if (!level.getBlockState(at).isAir()) level.setBlock(at, Blocks.AIR.defaultBlockState(), 2 | 16);
        h.assertTrue(pale == 0, "the old Sky palette leaked into ordinary houses");
        h.assertTrue(spruce > 0, "the Sky Island village has no spruce trim");
        h.assertTrue(industryRepainted == 0, "the style repainted " + industryRepainted + " commissioned industrial blocks");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void paletteApplyRepaintsInPlaceAndUndoes(GameTestHelper h) throws Exception {
        var p = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "Painter"));
        p.getInventory().add(new ItemStack(WorldEditItems.WORLDEDIT_WAND.get()));
        var stairRel = new BlockPos(2, 2, 2);
        var signRel = new BlockPos(3, 2, 2);
        var chestRel = new BlockPos(4, 2, 2);
        h.setBlock(stairRel, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
        h.setBlock(signRel, Blocks.OAK_SIGN);
        h.setBlock(chestRel, Blocks.CHEST);
        var sign = (SignBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(signRel));
        sign.setText(sign.getFrontText().setMessage(0, Component.literal("Inn")), true);
        ((ChestBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(chestRel))).setItem(0, new ItemStack(Items.EMERALD, 5));
        var selection = WorldEditServerState.getSelections().getOrCreate(p.getUUID());
        selection.clear();
        selection.getCuboid().setPos1(h.absolutePos(new BlockPos(2, 2, 2)));
        selection.getCuboid().setPos2(h.absolutePos(new BlockPos(4, 3, 2)));
        var dispatcher = p.server.getCommands().getDispatcher();
        h.assertTrue(dispatcher.execute("worldedit palette apply village_style/sky", p.createCommandSourceStack().withPermission(0)) == 1, "apply failed");

        var stair = h.getLevel().getBlockState(h.absolutePos(stairRel));
        h.assertTrue(stair.is(Blocks.SPRUCE_STAIRS) && stair.getValue(StairBlock.FACING) == Direction.WEST, "stair: " + stair);
        h.assertTrue(h.getLevel().getBlockState(h.absolutePos(signRel)).is(Blocks.SPRUCE_SIGN)
            && h.getLevel().getBlockEntity(h.absolutePos(signRel)) instanceof SignBlockEntity painted
            && painted.getFrontText().getMessage(0, false).getString().equals("Inn"), "the repainted sign lost its text");
        h.assertTrue(h.getLevel().getBlockEntity(h.absolutePos(chestRel)) instanceof ChestBlockEntity chest
            && chest.getItem(0).is(Items.EMERALD) && chest.getItem(0).getCount() == 5, "the chest was disturbed");

        h.assertTrue(dispatcher.execute("worldedit undo", p.createCommandSourceStack().withPermission(0)) == 1, "undo failed");
        h.assertTrue(h.getLevel().getBlockState(h.absolutePos(stairRel)).is(Blocks.OAK_STAIRS)
            && h.getLevel().getBlockState(h.absolutePos(signRel)).is(Blocks.OAK_SIGN), "undo did not restore oak");
        h.succeed();
    }

    private static net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome(GameTestHelper h, String id) {
        return h.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME)
            .getHolderOrThrow(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME, net.minecraft.resources.ResourceLocation.parse(id)));
    }

    private static net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList list(GameTestHelper h, String id) {
        return Palettes.style(h.getLevel().registryAccess(), net.minecraft.resources.ResourceLocation.parse(id)).orElseThrow().value();
    }

    private static net.minecraft.world.level.block.state.BlockState paint(GameTestHelper h, String style, String biome, net.minecraft.world.level.block.state.BlockState state) {
        var at = h.absolutePos(BlockPos.ZERO);
        var result = Palettes.repaint(h.getLevel(), list(h, style), at, at, state, null, biome(h, biome));
        return result == null ? state : result.state();
    }

    @GameTest(template = "test_room")
    public static void biomeCasesPickTheFirstMatchingBiome(GameTestHelper h) {
        h.assertTrue(paint(h, "coppermine:biome_style", "minecraft:cherry_grove", Blocks.OAK_PLANKS.defaultBlockState()).is(Blocks.CHERRY_PLANKS), "cherry grove");
        h.assertTrue(paint(h, "coppermine:biome_style", "minecraft:snowy_taiga", Blocks.YELLOW_WOOL.defaultBlockState()).is(Blocks.BLUE_WOOL), "snowy must come before taiga");
        h.assertTrue(paint(h, "coppermine:biome_style", "minecraft:taiga", Blocks.YELLOW_WOOL.defaultBlockState()).is(Blocks.BROWN_WOOL), "taiga");
        h.assertTrue(paint(h, "coppermine:biome_style", "minecraft:crimson_forest", Blocks.OAK_LOG.defaultBlockState()).is(Blocks.CRIMSON_STEM), "nether logs are stems");
        h.assertTrue(paint(h, "coppermine:biome_style", "minecraft:mangrove_swamp", Blocks.COBBLESTONE.defaultBlockState()).is(Blocks.MUD_BRICKS), "plural counterpart");
        h.assertTrue(paint(h, "coppermine:biome_style", "minecraft:plains", Blocks.OAK_PLANKS.defaultBlockState()).is(Blocks.OAK_PLANKS), "plains has no biome case");
        h.assertTrue(paint(h, "coppermine:biome_style", "minecraft:plains", Blocks.FURNACE.defaultBlockState()).is(Blocks.FURNACE), "unmapped blocks never change");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void theBiomeLayerWinsAndTheWorldStyleFillsTheRest(GameTestHelper h) {
        var sky = "coppermine:village_style/sky";
        h.assertTrue(paint(h, sky, "minecraft:jungle", Blocks.COBBLESTONE.defaultBlockState()).is(Blocks.MOSSY_COBBLESTONE),
            "the world style repainted the jungle's mossy cobblestone");
        h.assertTrue(paint(h, sky, "minecraft:jungle", Blocks.OAK_PLANKS.defaultBlockState()).is(Blocks.JUNGLE_PLANKS), "jungle wood");
        h.assertTrue(paint(h, sky, "minecraft:jungle", Blocks.WHITE_TERRACOTTA.defaultBlockState()).is(Blocks.WHITE_TERRACOTTA), "retain plaster");
        h.assertTrue(paint(h, sky, "minecraft:plains", Blocks.OAK_PLANKS.defaultBlockState()).is(Blocks.OAK_PLANKS), "retain oak walls");

        // The same rule during generation: a palette never repaints a block an earlier processor changed.
        var world = Palettes.palettes(list(h, sky)).getFirst();
        var processor = new dev.zythis.coppermine.palette.PaletteProcessor(world);
        var at = h.absolutePos(BlockPos.ZERO);
        var original = new net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo(at, Blocks.COBBLESTONE.defaultBlockState(), null);
        var biomePainted = new net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo(at, Blocks.MOSSY_COBBLESTONE.defaultBlockState(), null);
        var settings = new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings();
        h.assertTrue(processor.processBlock(h.getLevel(), at, at, original, biomePainted, settings).state().is(Blocks.MOSSY_COBBLESTONE), "generation chained the layers");
        h.assertTrue(processor.processBlock(h.getLevel(), at, at, original, original, settings).state().is(Blocks.STONE_BRICKS), "an untouched block takes the world style");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void paletteApplyCanPreviewAnyBiome(GameTestHelper h) throws Exception {
        var p = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "BiomePainter"));
        p.getInventory().add(new ItemStack(WorldEditItems.WORLDEDIT_WAND.get()));
        var rel = new BlockPos(2, 2, 2);
        h.setBlock(rel, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
        var selection = WorldEditServerState.getSelections().getOrCreate(p.getUUID());
        selection.clear();
        selection.getCuboid().setPos1(h.absolutePos(rel));
        selection.getCuboid().setPos2(h.absolutePos(rel));
        h.assertTrue(p.server.getCommands().getDispatcher().execute("worldedit palette apply village_style/sky --biome minecraft:cherry_grove",
            p.createCommandSourceStack().withPermission(0)) == 1, "apply --biome failed");
        var state = h.getLevel().getBlockState(h.absolutePos(rel));
        h.assertTrue(state.is(Blocks.CHERRY_STAIRS) && state.getValue(StairBlock.FACING) == Direction.SOUTH, "cherry preview: " + state);
        h.succeed();
    }
}
