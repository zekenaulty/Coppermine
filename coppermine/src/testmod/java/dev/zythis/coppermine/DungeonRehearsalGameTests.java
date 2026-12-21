package dev.zythis.coppermine;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class DungeonRehearsalGameTests {
    @GameTest(template="test_room", batch="world_starts", timeoutTicks=500)
    public static void rehearsalCopiesPendingEditsAndFindsWalkableEntriesForEveryRoom(GameTestHelper h) {
        var scope = new SurveyTrialGameTests.Scope(h, 819200);
        var o = scope.origin;
        scope.cover(o.offset(-2,-2,-2), o.offset(44,16,44));
        h.startSequence().thenWaitUntil(scope::ready).thenExecute(() -> {
            var box = BoundingBox.fromCorners(o, o.offset(40,13,40));
            try {
                var templates = DungeonShowcase.entries(scope.level);
                h.assertTrue(templates.size() >= 6, "Encounter pool missing authored halls");
                for (var room : templates) {
                    ProvingGroundSite.wipe(scope.level, box, o.getY()-6);
                    var draft = scope.level.getStructureManager().get(room.template()).orElseThrow();
                    var info = draft.filterBlocks(o,new StructurePlaceSettings(),ExpeditionContent.VAULT.get()).getFirst();
                    var vault = DungeonRehearsal.placeCopy(scope.level,o,info.pos(),draft);
                    h.assertTrue(vault != null, "Tryout lost the seal of " + room.template());
                    var trigger = vault.definition().trigger().at(info.pos(), vault.rotation());
                    var arrival = DungeonRehearsal.entrance(scope.level, vault);
                    h.assertTrue(arrival != null, "No standing space inside the trigger of " + room.template());
                    if (DungeonArena.steward(vault.definition().id()) != null) {
                        var steward = vault.at(DungeonArena.LECTERN);
                        h.assertTrue(Math.hypot(steward.getX()-arrival.getX(),steward.getZ()-arrival.getZ()) >= 2,
                            "Author starts inside the steward at " + room.template());
                    }
                    // Fill the entire trigger, including the original spawn. Authors should get a diagnostic.
                    for (var p : BlockPos.betweenClosed(BlockPos.containing(trigger.minX,trigger.minY,trigger.minZ),
                            BlockPos.containing(trigger.maxX-1,trigger.maxY-1,trigger.maxZ-1)))
                        scope.level.setBlock(p, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                    h.assertTrue(DungeonRehearsal.entrance(scope.level,vault) == null, "Blocked entrance admitted an author");
                }
                // Capture an actual pending edit, then damage the copy. Replacing from the captured template restores the edit.
                var original = scope.level.getStructureManager().get(Copperline.id("expedition/v1/bellfoundry_ring")).orElseThrow();
                var seal = original.filterBlocks(o,new StructurePlaceSettings(),ExpeditionContent.VAULT.get()).getFirst().pos();
                DungeonRehearsal.placeCopy(scope.level, o, seal, original);
                var mark = o.offset(5, 3, 12);
                scope.level.setBlock(mark, Blocks.EMERALD_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
                var captured = new StructureTemplate();
                captured.fillFromWorld(scope.level, o, original.getSize(), false, null);
                scope.level.setBlock(mark, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                DungeonRehearsal.placeCopy(scope.level, o, seal, captured);
                h.assertTrue(scope.level.getBlockState(mark).is(Blocks.EMERALD_BLOCK), "Restart lost the unpublished edit");
                var saved = original.filterBlocks(BlockPos.ZERO,new StructurePlaceSettings(),Blocks.EMERALD_BLOCK);
                h.assertTrue(saved.stream().noneMatch(block -> block.pos().equals(mark.subtract(o))), "Editing replaced the shipped room");
            } finally {
                ProvingGroundSite.wipe(scope.level, box, o.getY()-6);
            }
        }).thenSucceed();
    }

    @GameTest(template="test_room", timeoutTicks=60)
    public static void firstBayReservationProtectsPriorBuildsAndSurvivesReload(GameTestHelper h) {
        var level = h.getLevel();
        var a = h.absolutePos(new BlockPos(2,26,2));
        var box = BoundingBox.fromCorners(a, a.offset(2,2,2));
        var state = ProvingGroundSite.State.load(new CompoundTag(),level.registryAccess());
        var original = level.getBlockState(a);
        var stand = EntityType.ARMOR_STAND.create(level);
        try {
            level.setBlock(a, Blocks.EMERALD_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
            h.assertTrue(!DungeonRehearsal.reserve(level,state,2,box) && state.rehearsalBays == 0
                && level.getBlockState(a).is(Blocks.EMERALD_BLOCK), "Old save's built site was overwritten or marked private");
            level.setBlock(a, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            stand.moveTo(a.getX()+1.5,a.getY(),a.getZ()+1.5,0,0);
            h.assertTrue(level.addFreshEntity(stand), "Could not create existing entity fixture");
            h.assertTrue(!DungeonRehearsal.reserve(level,state,2,box) && !stand.isRemoved() && state.rehearsalBays == 0,
                "Entity-only site was claimed");
            var empty = box.moved(0,6,0);
            h.assertTrue(DungeonRehearsal.reserve(level,state,2,empty), "Verified empty site was not claimed");
            var restored = ProvingGroundSite.State.load(state.save(new CompoundTag(),level.registryAccess()),level.registryAccess());
            var tile = a.above(6);
            var prev = level.getBlockState(tile);
            try {
                level.setBlock(tile, Blocks.BRICKS.defaultBlockState(),Block.UPDATE_CLIENTS);
                h.assertTrue(DungeonRehearsal.reserve(level,restored,2,empty) && restored.rehearsalBays == (1 << 2),
                    "Interrupted authorized room could not reclaim its reserved site");
            } finally { level.setBlock(tile,prev,Block.UPDATE_CLIENTS); }
        } finally {
            stand.discard();
            level.setBlock(a,original,Block.UPDATE_CLIENTS);
        }
        h.succeed();
    }

    @GameTest(template="test_room", timeoutTicks=60)
    public static void boundaryAndRosterCleanupKeepOtherRehearsalsIntact(GameTestHelper h) {
        for (int slot = 0; slot < DungeonRehearsal.BAYS; slot++) {
            var position = DungeonRehearsal.origin(slot).offset(20,4,20);
            h.assertTrue(DungeonRehearsal.slotAt(position) == slot, "A bay overlaps another author's claim");
            h.assertTrue(DungeonRehearsal.slotAt(position.east(85)) == -1, "No gap between bays");
            h.assertTrue(!DungeonRehearsal.inBay(h.getLevel(),position), "An ordinary world was reserved for authoring");
        }
        var level = h.getLevel();
        var seal = h.absolutePos(new BlockPos(2,1,2));
        var otherSeal = seal.east(70);
        var members = List.of(SurveyVault.guardId(level, seal, 0), DungeonArena.hostId(level,seal));
        var neighbor = SurveyVault.guardId(level,otherSeal,0);
        try {
            for (var id : List.of(members.getFirst(),members.getLast(),neighbor)) {
                var mob = EntityType.ARMOR_STAND.create(level);
                mob.setUUID(id);
                // All three stand in the same place, away from either seal.
                mob.moveTo(seal.getX()+3.5,seal.getY(),seal.getZ()+.5,0,0);
                h.assertTrue(level.addFreshEntity(mob), "Could not prepare native roster entity");
            }
            DungeonRehearsal.discardRoster(level,seal);
            for (var id : members) h.assertTrue(level.getEntity(id) == null || level.getEntity(id).isRemoved(), "Escaped actor survived reset");
            h.assertTrue(level.getEntity(neighbor) != null && !level.getEntity(neighbor).isRemoved(), "Reset discarded another author's guard");
        } finally {
            DungeonRehearsal.discardRoster(level,seal);
            DungeonRehearsal.discardRoster(level,otherSeal);
        }
        h.succeed();
    }
}
