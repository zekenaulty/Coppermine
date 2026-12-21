package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.Arrays;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Real commissions must accept the intact original building, without accepting mixtures or old production. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class VillageLegacyLayoutGameTests {
    private record Scene(ServerPlayer player, Villager resident, BlockPos origin) {}

    private static Scene scene(GameTestHelper h, VillagerProfession profession) {
        var level = h.getLevel();
        var origin = h.absolutePos(new BlockPos(0, 3, 0));
        var player = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), "LegacyWorkshop"));
        player.setPos(origin.getX() + .5, origin.getY() + 1, origin.getZ() + .5);
        player.setYRot(0);
        var bell = origin.north(3).above();
        level.setBlockAndUpdate(bell.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(bell, Blocks.BELL.defaultBlockState());
        var resident = EntityType.VILLAGER.create(level);
        resident.moveTo(origin.getX() + .5, origin.getY() + 1, origin.getZ() - 1.5, 0, 0);
        resident.setNoAi(true);
        resident.setVillagerData(resident.getVillagerData().setProfession(profession));
        level.addFreshEntity(resident);
        return new Scene(player, resident, origin);
    }

    private static void command(Scene scene, String text) {
        var player = scene.player();
        player.serverLevel().getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(),
            "coppermine village industry " + text);
    }

    private static void contact(Scene scene) {
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(scene.player(), InteractionHand.MAIN_HAND, scene.resident()));
    }

    private static void buildLegacy(GameTestHelper h, String id, BlockPos origin) {
        var plan = VillageSchematics.legacy(id);
        h.assertTrue(plan != null, "the immutable original plan is missing");
        // Set the complete snapshot without intermediate neighbor-shape updates breaking bed halves.
        for (var cell : plan.cells()) h.getLevel().setBlock(origin.offset(cell.offset()), cell.state(), 18);
        h.assertTrue(VillageSchematics.matchingPlan(h.getLevel(), id, origin, Rotation.NONE) == plan,
            "the complete original house was not recognized");
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void oldActiveCommissionKeepsItsOriginalHouseAndClaimFootprint(GameTestHelper h) {
        var scene = scene(h, VillagerProfession.MASON);
        h.runAfterDelay(3, () -> {
            contact(scene);
            command(scene, "accept watch_store");
            var ledger = VillageCommissions.ledger(scene.player());
            var project = ledger.getCompound("IndustrialProject");
            h.assertTrue(VillageIndustry.active(scene.player()) && project.getString("Layout").equals("current"),
                "a new empty plot should show the redesigned house");
            // A pre-upgrade save has Version=1 and no Layout field.
            project.remove("Layout");
            ledger.put("IndustrialProject", project.copy());
            var projectId = project.getUUID("Id");
            var village = project.getString("Village");
            command(scene, "plan");
            h.assertTrue(ledger.getCompound("IndustrialProject").getString("Layout").equals("legacy_v1"),
                "an unfinished saved v1 commission lost its original material list");
            buildLegacy(h, "watch_store", scene.origin());
            command(scene, "plan");
            h.assertTrue(ledger.getCompound("IndustrialProject").getString("Layout").equals("legacy_v1"),
                "the material list and preview did not select the recognized original layout");
            command(scene, "inspect");
            command(scene, "inspect");
            h.assertTrue(scene.player().totalExperience == 768 && Copperline.has(scene.player(), "village_industry/watch_store")
                && !VillageIndustry.active(scene.player()), "the original house did not settle exactly once");
            var claimed = VillageCommissions.Villages.in(h.getLevel()).site(village).getCompound("Plots")
                .getLongArray(projectId.toString());
            var expected = VillageSchematics.legacy("watch_store").cells().stream()
                .map(cell -> scene.origin().offset(cell.offset()).asLong()).collect(Collectors.toSet());
            h.assertTrue(Arrays.stream(claimed).boxed().collect(Collectors.toSet()).equals(expected),
                "the old commission claimed the new roof and walls instead of its own footprint");
            scene.resident().discard();
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void mixedOldAndNewShellCannotClaimEitherLayout(GameTestHelper h) {
        var scene = scene(h, VillagerProfession.MASON);
        h.runAfterDelay(3, () -> {
            buildLegacy(h, "watch_store", scene.origin());
            contact(scene);
            command(scene, "accept watch_store");
            h.assertTrue(VillageCommissions.ledger(scene.player()).getCompound("IndustrialProject").getString("Layout").equals("legacy_v1"),
                "accepting an already generated old house should retain its original plan");
            var old = VillageSchematics.legacy("watch_store");
            var current = VillageSchematics.get("watch_store");
            var replacement = current.cells().stream().filter(cell -> old.cells().stream().anyMatch(original ->
                original.offset().equals(cell.offset()) && !original.block().equals(cell.block()))).findFirst().orElseThrow();
            h.getLevel().setBlock(scene.origin().offset(replacement.offset()), replacement.state(), 18);
            h.assertTrue(VillageSchematics.matchingPlan(h.getLevel(), "watch_store", scene.origin(), Rotation.NONE) == null,
                "a mixture of the two shells was accepted as a complete building");
            command(scene, "inspect");
            h.assertTrue(scene.player().totalExperience == 0 && VillageIndustry.active(scene.player())
                && !Copperline.has(scene.player(), "village_industry/watch_store"), "a mixed layout paid a commission");
            scene.resident().discard();
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void legacyMillStillNeedsFreshProductionAfterAcceptance(GameTestHelper h) {
        var scene = scene(h, LineFitter.JOB.get());
        h.runAfterDelay(3, () -> {
            buildLegacy(h, "ore_mill", scene.origin());
            var plan = VillageSchematics.legacy("ore_mill");
            for (var stage : plan.proof())
                VillageSchematics.produced(h.getLevel().getBlockEntity(scene.origin().offset(stage.offset())), stage.stage(), 1);
            contact(scene);
            command(scene, "accept ore_mill");
            h.assertTrue(VillageIndustry.active(scene.player()), "the old mill commission was not accepted");
            command(scene, "inspect");
            h.assertTrue(scene.player().totalExperience == 0 && !Copperline.has(scene.player(), "village_industry/ore_mill"),
                "the legacy-layout fallback reused production from before acceptance");
            scene.resident().discard();
            h.succeed();
        });
    }
}
