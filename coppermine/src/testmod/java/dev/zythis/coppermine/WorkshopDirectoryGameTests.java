package dev.zythis.coppermine;

import dev.zythis.coppermine.BuildingSession.Action;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorkshopDirectoryGameTests {
    private static ServerPlayer builder(GameTestHelper h) {
        var player = VillageBoardGameTests.viewer(h.getLevel(), "Builder");
        player.setGameMode(GameType.SURVIVAL);
        var board = h.absolutePos(new BlockPos(8, 2, 6));
        h.getLevel().setBlockAndUpdate(board, VillageBoardContent.BOARD.get().defaultBlockState());
        player.setPos(Vec3.atBottomCenterOf(board.north()));
        return player;
    }

    // Register the saved directory fields without placing anything in distant chunks.
    private static CompletedBuilding site(ServerPlayer p, VillageBlueprint family, int stage, String branch, BlockPos ground) {
        var id = UUID.randomUUID();
        var data = new CompoundTag();
        data.putUUID("BuildingId", id);
        data.putUUID("Builder", p.getUUID());
        data.putString("Dimension", p.level().dimension().location().toString());
        data.putString("Family", family.name());
        data.putString("DisplayName", "The Works");
        data.putInt("Stage", stage);
        data.putString("Branch", branch);
        data.putInt("LayoutVersion", 1);
        data.putLong("Ground", ground.asLong());
        data.putString("Facing", "south");
        var registry = VillageCommissions.Villages.in(p.serverLevel());
        if (family.reservesLot()) registry.establish(id, data);
        else registry.structures.put(id.toString(), data);
        return CompletedBuilding.find(p.serverLevel(), id);
    }

    private static CompoundTag open(ServerPlayer p) {
        p.containerMenu = new VillageBoardMenu(7, p.getInventory(), p.blockPosition().south());
        return BuildingSession.act(p, new BuildingSession.Request(Action.BOARD, UUID.randomUUID(), 7, ""));
    }

    private static CompoundTag act(ServerPlayer p, CompoundTag from, Action action, int index, String text) {
        return BuildingSession.act(p, new BuildingSession.Request(action, from.getUUID("Session"), index, text));
    }

    @GameTest(template = "works_lot", batch = "workshop_directory")
    public static void everyPersonalTierKeepsItsIdentityAcrossSameNamePages(GameTestHelper h) {
        var p = builder(h);
        var expected = new HashMap<UUID, CompletedBuilding>();
        for (var family : VillageBlueprint.values()) {
            if (!family.workshop()) continue;
            for (int tier = 1; tier <= 5; tier++) {
                for (var branch : List.of("manual", "water", "automatic", WorkshopPlan.specialty(family), "crusher")) {
                    if (!WorkshopPlan.valid(family, tier, branch)) continue;
                    var building = site(p, family, tier, branch, p.blockPosition().east(100 + 16 * expected.size()));
                    expected.put(building.id(), building);
                }
            }
        }
        h.assertTrue(expected.size() == 32, "expected six families and both late mill branches");
        var page = open(p);
        h.assertTrue(page.getInt("Pages") == 7, "personal workshops missing from the directory");
        for (int i = 0; i < 7; i++) {
            if (i > 0) page = act(p, page, Action.PAGE, i, "");
            var rows = page.getList("Directory", Tag.TAG_COMPOUND);
            for (int j = 0; j < rows.size(); j++) {
                var row = rows.getCompound(j);
                var building = expected.remove(row.getUUID("BuildingId"));
                h.assertTrue(building != null && row.getString("Name").equals("The Works")
                    && row.getString("At").equals(building.machine().toShortString())
                    && row.getInt("Stage") == building.stage() && row.getString("Branch").equals(building.branch()),
                    "duplicate or mismatched workshop " + row);
            }
            var view = act(p, page, Action.SELECT, 0, "");
            h.assertTrue(view.getUUID("BuildingId").equals(rows.getCompound(0).getUUID("BuildingId")),
                "selected another workshop on page " + i);
            page = act(p, view, Action.DIRECTORY, 0, "");
        }
        h.assertTrue(expected.isEmpty(), "missing sites " + expected.keySet());
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "workshop_directory")
    public static void distanceExceptionNeverCrossesOwnerVillageDimensionOrSiteKind(GameTestHelper h) {
        var p = builder(h);
        var other = VillageBoardGameTests.viewer(h.getLevel(), "Other");
        other.setPos(p.position());
        for (int distance : List.of(47, 48, 100)) {
            var at = p.blockPosition().east(distance);
            var press = site(p, VillageBlueprint.PRESS_HOUSE, 1, "manual", at);
            h.assertTrue(press.listed(p, "A") && !press.listed(other, "A"), "personal press at " + distance);
            press.data().putString("Village", "A");
            h.assertTrue(press.listed(other, "A") && !press.listed(p, "B") && !press.listed(p, ""),
                "commission crossed settlements");
            press.data().putString("Dimension", "minecraft:the_nether");
            h.assertTrue(CompletedBuilding.find(h.getLevel(), press.id()) == null, "foreign dimension");
            var wheels = site(p, VillageBlueprint.WHEEL_HOUSE, 1, "water", p.blockPosition().north(distance));
            var path = site(p, VillageBlueprint.WALK, 0, "", p.blockPosition().south(distance));
            h.assertTrue(wheels.listed(p, "") == (distance < 48), "standalone wheels at " + distance);
            h.assertTrue(path.listed(p, "") == (distance < 48), "personal path at " + distance);
        }
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "workshop_directory")
    public static void sleepingPressOffersOnlyAFullBillAndRejectsStaleSelection(GameTestHelper h) {
        var p = builder(h);
        var press = site(p, VillageBlueprint.PRESS_HOUSE, 1, "manual", p.blockPosition().east(8192));
        var saved = press.data().copy();
        h.assertFalse(h.getLevel().hasChunkAt(press.machine()), "fixture awake");
        var page = open(p);
        var view = act(p, page, Action.SELECT, 0, "");
        h.assertTrue(view.getString("Status").equals("Unknown") && !view.getString("Issue").isEmpty()
            && !view.getString("EditIssue").isEmpty(), "missing site or claimed live access");
        var bill = act(p, view, Action.PREVIEW, 2, "water");
        h.assertTrue(bill.getBoolean("ReadOnly") && bill.getBoolean("FullBill") && bill.contains("Cells")
            && saved.equals(press.data()) && !h.getLevel().hasChunkAt(press.machine()), "preview touched sleeping site");
        h.assertTrue(act(p, page, Action.SELECT, 0, "").isEmpty(), "stale page reopened the site");
        var other = VillageBoardGameTests.viewer(h.getLevel(), "Visitor");
        other.setPos(p.position());
        h.assertTrue(act(other, view, Action.PREVIEW, 2, "water").isEmpty(), "borrowed another player's session");
        press.data().putUUID("Builder", other.getUUID());
        h.assertTrue(act(p, view, Action.PREVIEW, 2, "water").isEmpty(), "kept access after ownership changed");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "workshop_directory")
    public static void remoteViewCannotEditUpgradeOrCaptureAStarterMill(GameTestHelper h) {
        var p = builder(h);
        var mill = site(p, VillageBlueprint.MILL_HOUSE, 1, "manual", p.blockPosition().east(8192));
        var saved = mill.data().copy();
        var ledger = VillageCommissions.ledger(p).copy();
        for (var action : List.of(Action.RENAME, Action.PLAQUE, Action.START, Action.MANAGE, Action.DESIGN, Action.SAVE_DESIGN)) {
            var view = act(p, open(p), Action.SELECT, 0, "");
            h.assertTrue(view.hasUUID("BuildingId") && view.getUUID("BuildingId").equals(mill.id()), "starter mill missing");
            var result = act(p, view, action, 2, "water");
            h.assertTrue((action == Action.DESIGN ? !result.contains("Drawing") && !result.getString("Note").isEmpty()
                    : result.isEmpty()) && saved.equals(mill.data()) && ledger.equals(VillageCommissions.ledger(p))
                && !h.getLevel().hasChunkAt(mill.machine()), "remote action " + action);
        }
        h.succeed();
    }
}
