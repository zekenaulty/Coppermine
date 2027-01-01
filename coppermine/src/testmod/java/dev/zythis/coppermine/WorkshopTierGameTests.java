package dev.zythis.coppermine;

import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorkshopTierGameTests {
    @GameTest(template = "works_lot", batch = "workshop_tiers")
    public static void noTierCanMoveAPaidMachineOrCrossTheStreetLine(GameTestHelper h) {
        int routes = 0;
        for (var family : VillageBlueprint.values()) {
            if (!family.workshop()) continue;
            routes += checkGrowth(h, family, false);
            if (family == VillageBlueprint.MILL_HOUSE) routes += checkGrowth(h, family, true);
        }
        h.assertTrue(routes == 28 + 8, "missing family, drawing or branch");
        h.succeed();
    }

    private static int checkGrowth(GameTestHelper h, VillageBlueprint family, boolean floorMill) {
        int routes = 0;
        for (var face : Direction.Plane.HORIZONTAL) {
            var lot = WorkshopLot.of(family, BlockPos.ZERO, face, floorMill);
            for (var branch : family == VillageBlueprint.MILL_HOUSE ? List.of("ore", "crusher") : List.of(WorkshopPlan.specialty(family))) {
                routes++;
                var previous = ConstructionPlan.preset(family.name(), false, false, floorMill);
                for (int tier = 2; tier <= 5; tier++) {
                    var plan = WorkshopPlan.of(family, tier, tier == 2 ? "water" : tier == 3 ? "automatic" : branch, floorMill);
                    var cells = new HashMap<BlockPos, ConstructionPlan.Cell>();
                    String id = family + "/" + lot.version() + "/" + tier + "/" + branch + "/" + face;
                    for (var cell : plan.plan().oriented(face)) {
                        h.assertTrue(lot.bounds().isInside(cell.offset()) && cells.put(cell.offset(), cell) == null,
                            "duplicate or escaped cell " + id + cell.offset());
                        for (var key : cell.properties())
                            h.assertTrue(cell.sample().getBlock().getStateDefinition().getProperty(key) != null,
                                id + " unknown property " + key);
                    }
                    for (var old : previous.oriented(face)) {
                        if (old.clearance() || tier == 2 && old.offset().equals(lot.drive(family))) continue;
                        var next = cells.get(old.offset());
                        boolean retained = old.equals(next) || family == VillageBlueprint.PRESS_HOUSE
                            && PressingHouseGameTests.keepsSurface(h, lot, tier, old, next);
                        if (family == VillageBlueprint.MIX_HOUSE && tier == 3 && old.offset().equals(lot.local(1, 0, 2))) {
                            var at = h.absolutePos(new BlockPos(3, 2, 3));
                            h.getLevel().setBlockAndUpdate(at, old.sample());
                            retained = old.symbol() == 'Z' && next != null && next.symbol() == 'Z'
                                && next.sample().is(SolarThermalContent.HEARTH.get()) && next.matches(h.getLevel(), at);
                        }
                        h.assertTrue(retained, "would rebuild " + id + " at " + old.offset());
                    }
                    h.assertTrue(!plan.proofs().isEmpty() && !WorkshopInstructions.steps(plan).isEmpty(), "incomplete plan " + id);
                    for (var proof : plan.proofs())
                        h.assertTrue(cells.get(proof.at(lot)).sample().hasBlockEntity(), "no proof machine " + proof + " " + id);
                    for (int y : new int[]{1, 2}) {
                        var door = cells.get(lot.local(WorkshopLot.ENTRY, y, 0));
                        h.assertTrue(door == null || door.clearance(), "blocked entrance " + id);
                    }
                    previous = plan.plan();
                }
            }
        }
        return routes;
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers")
    public static void kilnBypassTipOnlyAtTheOccupiedMetalBarrel(GameTestHelper h) {
        var level = h.getLevel();
        var family = VillageBlueprint.BLAST_HOUSE;
        var lot = WorkshopLot.of(family, h.absolutePos(new BlockPos(5, 1, 6)), Direction.EAST);
        var kiln = WorkshopPlan.of(family, 4, "smeltery");
        var spot = lot.local(1, 1, 6);
        var conduit = SolarThermalContent.CONDUIT.get().defaultBlockState();
        level.setBlockAndUpdate(lot.local(2, 4, 6), conduit); // Fuel barrel, not the wash route.
        java.util.function.Predicate<net.minecraft.nbt.Tag> bypass =
            tag -> ((CompoundTag) tag).getString("Need").contains("wash feed");
        for (var block : List.of(Blocks.AIR, Blocks.COBBLESTONE, SolarThermalContent.REMOTE.get(), Blocks.BARREL)) {
            level.setBlockAndUpdate(spot, block.defaultBlockState());
            h.assertTrue(WaterMillPlan.survey(level, lot, kiln).stream().noneMatch(bypass), "misleading tip for " + block);
        }
        level.setBlockAndUpdate(spot, conduit);
        var tips = WaterMillPlan.survey(level, lot, kiln).stream().filter(bypass).map(CompoundTag.class::cast).toList();
        h.assertTrue(tips.size() == 1, "expected one bypass hint");
        var row = tips.getFirst();
        var text = row.getString("Need");
        h.assertTrue(row.getInt("X") == 1 && row.getInt("Y") == 1 && row.getInt("Z") == 6
            && row.getString("State").equals("blocked") && row.getString("ItemKey").equals(Blocks.BARREL.getDescriptionId())
            && text.startsWith("Metal barrel") && text.contains("To block off at depth 5") && text.contains("Keep both ends")
            && text.contains("2 extra conduits") && text.contains("right 0, depths 7 to 5"), "wrong obstruction " + row);
        h.assertTrue(WaterMillPlan.survey(level, lot, kiln.plan(), kiln, true).stream().noneMatch(bypass)
            && WaterMillPlan.survey(level, lot, WorkshopPlan.of(family, 5, "smeltery")).stream().noneMatch(bypass)
            && level.getBlockState(spot).is(conduit.getBlock()), "tip escaped the live Tier IV survey or changed the line");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers")
    public static void separateBookOffersBindTheForkAndNeverSwitchAfterSelection(GameTestHelper h) {
        var family = VillageBlueprint.MILL_HOUSE;
        var lot = WorkshopLot.of(family, h.absolutePos(new BlockPos(10, 1, 9)), Direction.SOUTH);
        var player = IntegratedKilnGameTests.actor(h, lot.local(1, 1, 0));
        player.setGameMode(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
        var anchor = WorkshopPlan.anchor(lot, family);
        h.getLevel().setBlockAndUpdate(anchor, VillageBlueprint.sample('M', false));
        UUID id = UUID.randomUUID();
        var project = new CompoundTag();
        Copperline.child(project, Blueprints.PAPER).putUUID("BuildingId", id);
        lot.record(player, family, project, "");
        var record = VillageCommissions.Villages.in(h.getLevel()).workshop(id);
        record.putInt("Stage", 3);
        record.putString("Branch", "automatic");
        var first = MillUpgrade.open(player, anchor);
        h.assertTrue(first.getInt("Stage") == 4 && first.getString("Alternative").equals("Crushing plant"),
            "automation must open both branches");
        var stale = new MillUpgrade.Choice(first.getUUID("Token"), -1);
        h.assertTrue(MillUpgrade.choose(player, new MillUpgrade.Choice(first.getUUID("Token"), 22))
            && !MillUpgrade.choose(player, stale), "stale branch selection applied");
        var second = MillUpgrade.open(player, anchor);
        h.assertTrue(MillUpgrade.choose(player, new MillUpgrade.Choice(second.getUUID("Token"), 15)), "top layer inaccessible");
        var ticket = VillageCommissions.ledger(player).getCompound(MillUpgrade.KEY);
        h.assertTrue(ticket.getInt("Layer") == 15 && WorkshopPlan.read(ticket.copy()).branch().equals("ore"), "lost selected branch");
        var active = MillUpgrade.open(player, anchor);
        h.assertTrue(active.getString("Alternative").isEmpty() && !MillUpgrade.choose(player,
            new MillUpgrade.Choice(active.getUUID("Token"), 22)), "changed branch mid-build");
        h.assertTrue(MillUpgrade.cancel(player) && record.getInt("Stage") == 3, "cancel advanced the site");
        record.putInt("Stage", 4);
        record.putString("Branch", "crusher");
        var next = MillUpgrade.open(player, anchor);
        h.assertTrue(next.getInt("Stage") == 5 && next.getString("Title").equals("Roll foundry")
            && next.getString("Alternative").isBlank(), "lost the chosen crusher route");
        var original = new CompoundTag();
        original.putBoolean(MillUpgrade.KEY, true);
        original.putString("Design", "MILL_HOUSE");
        h.assertTrue(ConstructionPlan.read(h.getLevel(), original).cells().equals(WaterMillPlan.target().cells()),
            "legacy in-progress mill guide changed");
        h.succeed();
    }
}
