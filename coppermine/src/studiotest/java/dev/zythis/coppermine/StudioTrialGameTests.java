package dev.zythis.coppermine;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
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
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class StudioTrialGameTests {
    @GameTestGenerator
    public static List<TestFunction> compiledRooms() {
        String draft = System.getProperty("coppermine.studioDraft");
        if (draft != null) return List.of(new TestFunction("studio_draft", "compiled_draft", "coppermine:test_room",
            1400, 0, true, h -> exercise(h, Copperline.id(draft), false, 0)));
        String library = System.getProperty("coppermine.studioLibrary");
        var tests = new ArrayList<TestFunction>();
        if (library == null) return tests;
        List<String> names;
        try {
            names = Files.readAllLines(Path.of(library));
        } catch (IOException error) {
            throw new UncheckedIOException("Could not read the studio library trial list", error);
        }
        for (String name : names) {
            int index = tests.size();
            tests.add(new TestFunction("studio_library_" + index / 8, "library_" + name, "coppermine:test_room",
                1400, 0, true, h -> exercise(h, Copperline.id(DungeonLibrary.PREFIX + name), true, index)));
        }
        return tests;
    }

    private static void exercise(GameTestHelper h, ResourceLocation id, boolean library, int index) {
        var level = h.getLevel();
        var rotation = Rotation.NONE;
        if (library) {
            h.assertTrue(DungeonLibrary.entries(level).stream().anyMatch(e -> e.template().equals(id)),
                "Shipped room missing from the library: " + id);
            var center = new BlockPos(32, 64, 32);
            var pieces = new StructurePiecesBuilder();
            ExplorationSettlements.addUnderworksCourt(level.getStructureManager(), level.registryAccess(),
                pieces, center, 716492L ^ (index * 0x9e3779b97f4a7c15L), id);
            var hall = (PoolElementStructurePiece)pieces.build().pieces().getFirst();
            var bounds = hall.getBoundingBox();
            h.assertTrue(ProvingGroundSite.template(hall.getElement()).orElseThrow().equals(id) &&
                bounds.minY() == center.getY() && bounds.maxY() < center.getY() + DungeonLayout.DECK &&
                bounds.minX() >= 12 && bounds.maxX() <= 52 && bounds.minZ() >= 12 && bounds.maxZ() <= 52,
                "Library hall does not fit the generation court");
            rotation = hall.getRotation();
        } else {
            h.assertTrue(DungeonShowcase.entries(level).stream().anyMatch(e -> e.template().equals(id) && e.pools().isEmpty()),
                "Draft missing from the review wing or enlisted in a production pool: " + id);
        }
        var template = library ? level.getStructureManager().get(id).orElseThrow() : DungeonDrafts.resolve(level, id).orElseThrow();
        try {
            DungeonDrafts.validate(template);
        } catch (IOException error) {
            h.fail(error.getMessage());
        }
        var seal = template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), ExpeditionContent.VAULT.get()).getFirst();
        var scope = new SurveyTrialGameTests.Scope(h, 573440 + (index % 8) * 4096);
        var room = new SurveyTrialGameTests.Room(scope, id.toString(), scope.origin, rotation, template, seal.pos());
        room.cover();
        var player = scope.actor("StudioPlayer" + index, true);
        var def = room.definition();
        var seq = h.startSequence().thenWaitUntil(scope::ready).thenExecute(() -> {
            room.place();
            h.assertTrue(DungeonRehearsal.entrance(level, room.vault()) != null, "No safe rehearsal arrival");
            room.enter(player);
        }).thenWaitUntil(room::assertStarted).thenExecute(() -> {
            room.assertGateClosed();
            var feet = room.at(new BlockPos(-2, -1, 0));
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
                if (library) com.mojang.logging.LogUtils.getLogger().info("STUDIO_LIBRARY_PASS {}",
                    id.getPath().substring(DungeonLibrary.PREFIX.length()));
            }).thenSucceed();
    }
}
