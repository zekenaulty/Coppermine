package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public final class CompanionGameTests {
    private static void use(ServerPlayer player, BlockPos pos, ItemStack item) {
        player.setItemInHand(InteractionHand.MAIN_HAND, item);
        player.gameMode.useItemOn(player, player.serverLevel(), item, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos).add(0, .5, 0), Direction.UP, pos, false));
    }

    @GameTest(template = "test_room")
    public static void radioUsesTheInstalledReceiverAndSurvivesAnInPlaceRefineryUpgrade(GameTestHelper h) {
        var level = h.getLevel();
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(3, 3, 3));
        var pos = table.getBlockPos();
        var operator = IntegratedKilnGameTests.actor(h, pos.south());
        operator.setShiftKeyDown(true);
        var fitting = new ItemStack(CompanionContent.RECEIVER.get());
        use(operator, pos, fitting);
        h.assertTrue(fitting.isEmpty() && table.hasModule(StationModule.SURVEY_RECEIVER), "installed receiver was not paid for");

        var radio = new ItemStack(CompanionContent.RADIO.get());
        use(operator, pos, radio);
        h.assertTrue(GolemRadio.receiver(operator, radio) == table, "native use did not pair the radio");
        var pending = new WorkshopSurvey();
        long now = WorkshopSurvey.now(level);
        var waypoint = WorkshopSurvey.landmark(level, pos.east(), WorkshopSurvey.Kind.WAYPOINT, "Copper crossing");
        var trail = WorkshopSurvey.landmark(level, pos.west(), WorkshopSurvey.Kind.TRAIL, "Trail point");
        pending.put(waypoint, WorkshopSurvey.GOLEM_LIMIT, now);
        pending.put(trail, WorkshopSurvey.GOLEM_LIMIT, now);
        var elsewhere = new BlockPos(-18_000_001, pos.getY(), 18_000_001);
        var unreachable = radio.copy();
        CustomData.update(DataComponents.CUSTOM_DATA, unreachable, tag -> tag.putLong("Pos", elsewhere.asLong()));
        h.assertTrue(!level.hasChunkAt(elsewhere) && !GolemRadio.transmit(operator, unreachable, pending)
                && !level.hasChunkAt(elsewhere) && pending.entries(now).size() == 2,
                "the radio loaded a remote chunk or removed unacknowledged readings");
        var visitor = IntegratedKilnGameTests.actor(h, pos.north());
        h.assertTrue(GolemRadio.receiver(visitor, radio) == null, "a different player used the paired radio");

        // The receiver must match the installed UUID, including when another table occupies its position.
        var receiverData = table.saveCustomOnly(level.registryAccess());
        table.survey.clear();
        h.assertTrue(!GolemRadio.transmit(operator, radio, pending) && pending.entries(now).size() == 2,
                "a different receiver accepted the pending survey");
        table.loadCustomOnly(receiverData, level.registryAccess());
        h.assertTrue(GolemRadio.transmit(operator, radio, pending) && pending.entries(now).isEmpty(), "pending readings were not acknowledged");

        use(operator, pos, new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()));
        var refinery = ProjectTableEntity.at(level, pos);
        h.assertTrue(level.getBlockEntity(pos) instanceof AdvancedRefineryEntity && GolemRadio.receiver(operator, radio) == refinery,
                "in-place upgrade lost the receiver's identity");
        h.assertTrue(refinery.survey.entries(now).containsAll(java.util.List.of(waypoint, trail)), "refinery lost valid sightings");
        var blank = new ItemStack(Items.BOOK);
        use(operator, pos, blank);
        boolean report = operator.getInventory().items.stream().filter(item -> item.is(Items.WRITTEN_BOOK))
                .map(item -> item.get(DataComponents.WRITTEN_BOOK_CONTENT)).anyMatch(book -> book != null
                        && book.pages().stream().anyMatch(page -> page.raw().getString().contains("Copper crossing")));
        h.assertTrue(blank.isEmpty() && report, "paid report did not contain the waypoint");
        h.assertTrue(refinery.survey.entries(now).size() == 2, "printing depleted the live cache");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void revisitsRefreshOneReadingWithoutLettingAnOldRetryExtendItsLife(GameTestHelper h) {
        long seen = 100;
        long revisit = seen + 1000;
        var address = new WorkshopSurvey.Address(h.getLevel().dimension().location(), h.absolutePos(BlockPos.ZERO),
                WorkshopSurvey.Kind.BLOCK);
        var ore = net.minecraft.resources.ResourceLocation.withDefaultNamespace("copper_ore");
        var original = new WorkshopSurvey.Observation(address, ore, seen, "");
        var refreshed = new WorkshopSurvey.Observation(address, ore, revisit, "");
        var cache = new WorkshopSurvey();
        cache.put(original, WorkshopSurvey.STATION_LIMIT, seen);
        cache.put(refreshed, WorkshopSurvey.STATION_LIMIT, revisit);
        h.assertTrue(!cache.put(original, WorkshopSurvey.STATION_LIMIT, revisit), "older packet replaced a newer sighting");
        var restored = new WorkshopSurvey();
        restored.load(cache.save(), WorkshopSurvey.STATION_LIMIT);
        h.assertTrue(restored.entries(seen + WorkshopSurvey.LIFETIME).equals(java.util.List.of(refreshed)),
                "a revisit did not refresh the original address after serialization");
        h.assertTrue(restored.entries(revisit + WorkshopSurvey.LIFETIME).isEmpty(), "the refreshed reading did not expire");
        h.assertTrue(!Blocks.STONE.defaultBlockState().is(net.minecraft.tags.TagKey.create(
                net.minecraft.core.registries.Registries.BLOCK, Copperline.id("companion_survey"))), "ordinary stone counts as survey material");
        h.succeed();
    }
}
