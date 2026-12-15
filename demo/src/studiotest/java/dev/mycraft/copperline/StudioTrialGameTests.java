package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Loaded only by the studio test profile. The room must arrive through the real draft catalog. */
@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public final class StudioTrialGameTests {
    @GameTest(template="test_room", batch="studio_draft", timeoutTicks=1400)
    public static void compiledRoomPlaysFromTriggerThroughAllWaves(GameTestHelper h) {
        var level = h.getLevel();
        var id = Copperline.id(System.getProperty("mycraft.studioDraft"));
        h.assertTrue(DungeonShowcase.entries(level).stream().anyMatch(e -> e.template().equals(id) && e.pools().isEmpty()),
            "Draft missing from the review wing or enlisted in a production pool: " + id);
        var template = DungeonDrafts.resolve(level, id).orElseThrow();
        var seal = template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), ExpeditionContent.VAULT.get()).getFirst();
        var scope = new SurveyTrialGameTests.Scope(h, 573440);
        var room = new SurveyTrialGameTests.Room(scope, id.toString(), scope.origin, Rotation.NONE, template, seal.pos());
        room.cover();
        var player = scope.actor("DraftExplorer", true);
        var def = room.definition();
        var seq = h.startSequence().thenWaitUntil(scope::ready).thenExecute(() -> {
            room.place();
            h.assertTrue(DungeonRehearsal.entrance(level, room.vault()) != null, "No safe rehearsal arrival");
            room.enter(player);
        }).thenWaitUntil(room::assertStarted).thenExecute(() -> {
            room.assertGateClosed();
            var feet = room.seal.offset(-2, -1, 0);
            player.setPos(feet.getX()+.5, feet.getY(), feet.getZ()+.5);
            var hit = level.clip(new ClipContext(player.getEyePosition(), Vec3.atCenterOf(room.seal),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
            h.assertTrue(level.noCollision(player, player.getBoundingBox()) && hit.getType() == HitResult.Type.BLOCK
                && hit.getBlockPos().equals(room.seal) && player.canInteractWithBlock(room.seal, 0),
                "The compass cannot reach the seal from outside the locked gate");
        });
        for (var input : def.inputs()) {
            if (def.nodes().stream().anyMatch(n -> n.op() == SurveySignals.Op.NOT && n.inputs().contains(input.id()))) continue;
            seq.thenExecute(() -> room.useInput(player, input.id())).thenIdle(10);
        }
        seq.thenWaitUntil(() -> h.assertTrue(room.flag("Solved"), "Using the real levers did not solve the room"))
            .thenExecute(() -> { room.assertGateClosed(); room.enter(player); });
        for (int wave = 0; wave < def.waves().size(); wave++) {
            int mask = def.waveMask(wave);
            seq.thenWaitUntil(() -> h.assertTrue((room.record().issued & mask) == mask, "Guard posts did not issue wave " + mask))
                .thenExecute(() -> {
                    room.assertGateClosed();
                    for (int slot = 0; slot < def.guards(); slot++) {
                        if ((mask & (1 << slot)) == 0) continue;
                        var guard = room.guard(slot);
                        h.assertTrue(guard != null, "Missing live guardian " + slot);
                        guard.kill();
                    }
                });
        }
        seq.thenWaitUntil(() -> h.assertTrue(room.flag("Won"), "Final wave never opened the vault"))
            .thenExecute(() -> {
                for (var pos : BlockPos.betweenClosed(def.gate().min(), def.gate().max()))
                    h.assertTrue(level.getBlockState(room.at(pos)).isAir(), "Gate did not open");
                h.assertTrue(level.getBlockState(room.at(def.outlet())).is(Blocks.REDSTONE_BLOCK), "Missing victory signal");
                h.assertTrue(!room.record().claimed, "Victory should leave the cache for the player");
            }).thenSucceed();
    }
}
