package dev.zythis.coppermine;

import java.io.IOException;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class DungeonRoomEditingGameTests {
    private DungeonRoomEditingGameTests() {}

    @GameTest(template="test_room", timeoutTicks=20)
    public static void bellfoundrySignAndPotKeepOnlyRealDraftChanges(GameTestHelper h) {
        var level = h.getLevel();
        var manager = level.getStructureManager();
        // Take the author's actual sign, empty pot and floor tile from the shipped NBT, in a three-block sample.
        var tag = ProvingGroundTemplates.shipped(level.getServer(), Copperline.id("expedition/v1/bellfoundry_ring")).orElseThrow().save(new CompoundTag());
        var palette = tag.getList("palette", Tag.TAG_COMPOUND);
        var originalBlocks = tag.getList("blocks", Tag.TAG_COMPOUND);
        var blocks = new ListTag();
        for (String name : List.of("minecraft:spruce_sign", "minecraft:decorated_pot", "minecraft:polished_tuff")) {
            var block = originalBlocks.stream().map(b -> (CompoundTag)b)
                .filter(b -> palette.getCompound(b.getInt("state")).getString("Name").equals(name)).findFirst().orElseThrow().copy();
            block.put("pos", vector(blocks.size(), 0, 0));
            blocks.add(block);
        }
        tag.put("blocks", blocks);
        tag.put("size", vector(3, 1, 1));
        var shipped = manager.readStructure(tag);
        var origin = h.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(origin.below(), Blocks.STONE.defaultBlockState());
        shipped.placeInWorld(level, origin, origin, new StructurePlaceSettings().setKnownShape(true), level.random, 2);
        level.setBlockAndUpdate(origin.east(2), Blocks.WAXED_COPPER_GRATE.defaultBlockState());
        var draft = ProvingGroundTemplates.capture(level, origin, shipped.getSize(), shipped, BlockPos.ZERO, origin.getY(), "Author");
        var changes = ProvingGroundTemplates.diff(level, shipped, draft, BlockPos.ZERO);
        h.assertTrue(changes.size() == 1 && changes.getFirst().contains("waxed_copper_grate"), "Expected the floor edit alone: " + changes);
        for (var block : List.of(Blocks.SPRUCE_SIGN, Blocks.DECORATED_POT)) {
            var settings = new StructurePlaceSettings();
            var source = shipped.filterBlocks(BlockPos.ZERO, settings, block).getFirst().nbt();
            var captured = draft.filterBlocks(BlockPos.ZERO, settings, block).getFirst().nbt();
            h.assertTrue(java.util.Objects.equals(source, captured), "Untouched fixture NBT changed: " + block);
        }
        var sign = (SignBlockEntity)level.getBlockEntity(origin);
        sign.setText(sign.getBackText().setMessage(0, Component.literal("Inspect the counterweight").withStyle(net.minecraft.ChatFormatting.GOLD)), false);
        var pot = (DecoratedPotBlockEntity)level.getBlockEntity(origin.east());
        pot.setTheItem(new ItemStack(Items.EMERALD, 3));
        var edited = ProvingGroundTemplates.capture(level, origin, shipped.getSize(), shipped, BlockPos.ZERO, origin.getY(), "Author");
        h.assertTrue(ProvingGroundTemplates.diff(level, shipped, edited, BlockPos.ZERO).size() == 3, "A real sign or pot edit was discarded");
        // Place the exported native file again, just as a future court does.
        edited.placeInWorld(level, origin, origin, new StructurePlaceSettings().setKnownShape(true), level.random, 2);
        var message = ((SignBlockEntity)level.getBlockEntity(origin)).getBackText().getMessage(0, false);
        var item = ((DecoratedPotBlockEntity)level.getBlockEntity(origin.east())).getTheItem();
        h.assertTrue(message.getString().equals("Inspect the counterweight") && message.getStyle().getColor().getValue() == 0xffaa00
            && item.is(Items.EMERALD) && item.getCount() == 3, "The captured edit did not survive native structure placement");
        h.succeed();
    }

    private static ListTag vector(int x, int y, int z) {
        var list = new ListTag();
        list.add(IntTag.valueOf(x)); list.add(IntTag.valueOf(y)); list.add(IntTag.valueOf(z));
        return list;
    }

    @GameTest(template="test_room", batch="world_starts", timeoutTicks=300)
    public static void roomDraftKeepsTerrainSignalsAndFreshLoot(GameTestHelper h) {
        var scope = new SurveyTrialGameTests.Scope(h, 786432);
        var room = new SurveyTrialGameTests.Room(scope, "lost_foundry", scope.origin, Rotation.NONE);
        room.cover();
        h.startSequence().thenWaitUntil(scope::ready).thenExecute(() -> {
            room.place();
            var level = scope.level;
            var originalChest = room.template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), Blocks.CHEST).getFirst();
            var chestPos = room.origin.offset(originalChest.pos());
            // Exercise a converted Lootr chest or, without Lootr, a chest someone has already opened.
            if (SurveyVault.lootr()) {
                var lootr = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("lootr:lootr_chest"));
                level.setBlockAndUpdate(chestPos, lootr.withPropertiesOf(originalChest.state()));
            }
            var chest = (RandomizableContainerBlockEntity)level.getBlockEntity(chestPos);
            chest.setLootTable(null);
            if (!SurveyVault.lootr()) chest.setItem(0, new ItemStack(Items.DIAMOND, 64));
            var edit = new BlockPos(8, 1, 8);
            level.setBlockAndUpdate(room.origin.offset(edit), Blocks.GOLD_BLOCK.defaultBlockState());
            room.vault().encounter(level).trial.putBoolean("Started", true);
            var guard = EntityType.VINDICATOR.create(level);
            guard.setPos(room.seal.getCenter());
            guard.getPersistentData().putBoolean(SurveyVault.MARK, true);
            level.addFreshEntity(guard);
            try {
                var draft = ProvingGroundTemplates.capture(level, room.origin, room.template.getSize(), room.template,
                    BlockPos.ZERO, room.origin.getY(), "DraftTester");
                DungeonRoomEdits.validate(draft, true);
                var gold = draft.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), Blocks.GOLD_BLOCK);
                h.assertTrue(gold.stream().anyMatch(block -> block.pos().equals(edit)), "The terrain edit was lost");
                var data = draft.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), ExpeditionContent.VAULT.get()).getFirst().nbt();
                h.assertTrue(data.getString("Schematic").equals(room.source) && !data.contains("Started"),
                    "The export must carry the editable seal without the encounter ledger");
                var chestData = draft.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), Blocks.CHEST).stream()
                    .filter(c -> c.pos().equals(originalChest.pos())).findFirst().orElseThrow();
                h.assertTrue(chestData.state().equals(originalChest.state()) && chestData.nbt().getString("LootTable").equals(originalChest.nbt().getString("LootTable"))
                    && !chestData.nbt().contains("Items"), "The template must contain an unopened native loot chest with its original facing");
                h.assertTrue(draft.save(new CompoundTag()).getList("entities", Tag.TAG_COMPOUND).isEmpty(), "A live guard leaked into the draft");
                var handoff = DungeonRoomEdits.describe(draft).get(0).getAsJsonObject();
                h.assertTrue(handoff.get("facing").getAsString().equals("north")
                    && handoff.getAsJsonObject("schematic").get("id").getAsString().equals("coppermine:lost_foundry"), "Missing authored encounter description");
            } catch (IOException failure) {
                throw new AssertionError(failure);
            } finally {
                guard.discard();
            }
        }).thenSucceed();
    }

    @GameTest(template="test_room", timeoutTicks=20)
    public static void liveRoomRequiresACompleteOrientedSeal(GameTestHelper h) {
        var level = h.getLevel();
        var manager = level.getStructureManager();
        var original = manager.get(Copperline.id("expedition/v1/counterweight_gallery")).orElseThrow();
        try { DungeonRoomEdits.validate(original, true); } catch (IOException e) { throw new AssertionError(e); }
        var tag = original.save(new CompoundTag());
        for (int axis = 0; axis < 3; axis++) {
            var oversized = tag.copy();
            var size = oversized.getList("size", Tag.TAG_INT);
            size.set(axis, net.minecraft.nbt.IntTag.valueOf(axis == 1 ? 15 : 42));
            expectInvalid(h, manager.readStructure(oversized), "courts fit");
        }
        for (var state : tag.getList("palette", Tag.TAG_COMPOUND))
            if (((CompoundTag)state).getString("Name").equals("coppermine:survey_vault"))
                ((CompoundTag)state).getCompound("Properties").putString("facing", Direction.EAST.getSerializedName());
        expectInvalid(h, manager.readStructure(tag), "outside");
        var crop = new StructureTemplate();
        crop.fillFromWorld(level, h.absolutePos(BlockPos.ZERO), new Vec3i(1, 1, 1), false, null);
        expectInvalid(h, crop, "exactly one");
        h.succeed();
    }

    private static void expectInvalid(GameTestHelper h, StructureTemplate template, String reason) {
        try {
            DungeonRoomEdits.validate(template, true);
            h.fail("Accepted a broken live room");
        } catch (IOException expected) {
            h.assertTrue(expected.getMessage().contains(reason), "The export should explain what to fix: " + expected.getMessage());
        }
    }
}
