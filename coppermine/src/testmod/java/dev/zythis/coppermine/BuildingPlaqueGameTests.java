package dev.zythis.coppermine;

import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import dev.zythis.coppermine.BuildingSession.Action;
import dev.zythis.coppermine.BuildingSession.Door;
import dev.zythis.coppermine.BuildingSession.Kind;
import java.util.ArrayList;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class BuildingPlaqueGameTests {
    private static ServerPlayer owner(GameTestHelper h) {
        var p = VillageBoardGameTests.viewer(h.getLevel(), "Builder");
        p.setGameMode(GameType.SURVIVAL);
        return p;
    }

    private static CompletedBuilding mill(GameTestHelper h, ServerPlayer p, boolean floor, String village) {
        var level = h.getLevel();
        var ground = h.absolutePos(new BlockPos(floor ? 19 : 8, 1, 5));
        var family = VillageBlueprint.MILL_HOUSE;
        var lot = WorkshopLot.of(family, ground, Direction.SOUTH, floor);
        p.setPos(Vec3.atBottomCenterOf(ground.above().north()));
        for (var cell : family.cells(ground.above(), lot.forward(), floor))
            level.setBlockAndUpdate(cell.pos(), cell.sample(false));
        var id = UUID.randomUUID();
        var project = new CompoundTag();
        Copperline.child(project, Blueprints.PAPER).putUUID("BuildingId", id);
        lot.record(p, family, project, village);
        var site = CompletedBuilding.find(level, id);
        h.assertTrue(site != null && site.lot().equals(lot), "lost layout");
        return site;
    }

    private static BlockPos face(CompletedBuilding site) {
        return BlockPos.of(site.data().getLong(BuildingPlaque.KEY));
    }

    private static CompoundTag inspect(ServerPlayer player, CompletedBuilding site, Kind kind) {
        var at = kind == Kind.PLAQUE ? face(site) : site.machine();
        player.setItemInHand(InteractionHand.MAIN_HAND, kind == Kind.MACHINE
            ? new ItemStack(ToolmakingContent.OMNI_TOOL.get()) : ItemStack.EMPTY);
        player.setPos(Vec3.atBottomCenterOf(site.ground().above().north()));
        var door = new Door(kind, at, player.level().dimension().location().toString(), "");
        if (!door.valid(player, site)) throw new AssertionError("invalid " + kind + " at " + at);
        return BuildingSession.overview(player, door, site, 0, "");
    }

    private static CompoundTag act(ServerPlayer p, CompoundTag view, Action action, int index, String text) {
        return BuildingSession.act(p, new BuildingSession.Request(action, view.getUUID("Session"), index, text));
    }

    @GameTest(template = "works_lot", batch = "building_plaques")
    public static void nativeVetoLeavesTheSiteIntactWithoutFittingOrBindingAPlaque(GameTestHelper h) {
        var level = h.getLevel();
        var p = owner(h);
        var denied = new ArrayList<BlockPos>();
        Consumer<BlockEvent.EntityPlaceEvent> veto = e -> {
            if (e.getEntity() == p && e.getPlacedBlock().is(VillageBoardContent.PLAQUE.get())) {
                h.assertTrue(ConstructionJob.automatic(e.getBlockSnapshot()), "free plaque counted as manual work");
                denied.add(e.getPos().immutable());
                e.setCanceled(true);
            }
        };
        CompletedBuilding site;
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, veto);
        try {
            site = mill(h, p, false, "A");
            h.assertTrue(denied.size() == 1 && !site.data().contains(BuildingPlaque.KEY),
                "automatic plaque ignored the owner placement veto");
            var before = site.data().copy();
            var refused = act(p, inspect(p, site, Kind.MACHINE), Action.PLAQUE, 0, "");
            h.assertTrue(denied.size() == 2 && !refused.getBoolean("Mounted") && before.equals(site.data()),
                "replacement ignored the owner placement veto or edited the site");
            for (var at : denied)
                h.assertTrue(level.isEmptyBlock(at) && level.getBlockEntity(at) == null, "veto left a plaque at " + at);
        } finally {
            NeoForge.EVENT_BUS.unregister(veto);
        }
        var allowed = act(p, inspect(p, site, Kind.MACHINE), Action.PLAQUE, 0, "");
        h.assertTrue(allowed.getBoolean("Mounted") && BuildingPlaque.bound(level, denied.getFirst(), site),
            "free replacement could not fit after permission returned");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "building_plaques")
    public static void renameAndReplacePreserveTwoMillsAndRejectStaleOrVisitorEdits(GameTestHelper h) {
        var level = h.getLevel();
        var p = owner(h);
        var first = mill(h, p, false, "A");
        var second = mill(h, p, true, "A");
        act(p, inspect(p, first, Kind.PLAQUE), Action.RENAME, 0, "North Mill");
        act(p, inspect(p, second, Kind.MACHINE), Action.RENAME, 0, "River Mill");
        var old = inspect(p, first, Kind.PLAQUE);
        var current = act(p, old, Action.RENAME, 0, "West Mill");
        act(p, old, Action.RENAME, 0, "Stale");
        var other = owner(h);
        var guest = inspect(other, first, Kind.PLAQUE);
        h.assertTrue(guest.getString("Issue").contains("builder"), "visitor could edit");
        act(other, guest, Action.RENAME, 0, "Visitor");
        level.removeBlock(face(first), false);
        act(p, current, Action.RENAME, 0, "Removed");
        var retrofit = inspect(p, first, Kind.MACHINE);
        h.assertTrue(!retrofit.getBoolean("Mounted"), "missing face counted as present");
        act(p, retrofit, Action.PLAQUE, 0, "");
        var rebuilt = inspect(p, first, Kind.PLAQUE);
        var saved = VillageCommissions.Villages.in(level).save(new CompoundTag(), level.registryAccess());
        var copy = VillageCommissions.Villages.load(saved, level.registryAccess());
        h.assertTrue(rebuilt.getString("Name").equals("West Mill") && rebuilt.getUUID("BuildingId").equals(first.id())
            && copy.workshop(first.id()).getString("DisplayName").equals("West Mill")
            && copy.workshop(second.id()).getString("DisplayName").equals("River Mill")
            && BuildingPlaque.bound(level, face(second), second), "lost name, identity or independent plaque");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "building_plaques")
    public static void compareBranchesDuringAnotherMillsTrialAndResumeTheSameGuide(GameTestHelper h) {
        var p = owner(h);
        var first = mill(h, p, false, "");
        var second = mill(h, p, true, "");
        var ledger = VillageCommissions.ledger(p);
        var view = inspect(p, first, Kind.PLAQUE);
        act(p, view, Action.START, 4, "ore");
        h.assertTrue(!Blueprints.occupied(ledger), "skipped required tiers");
        act(p, inspect(p, first, Kind.PLAQUE), Action.START, 2, "water");
        var ticket = ledger.getCompound(MillUpgrade.KEY);
        h.assertTrue(first.id().equals(CompletedBuilding.idOf(ticket)), "plaque start did not select first mill");
        var attempt = ticket.getUUID("Copy");
        var mill = (MillstoneBlockEntity) h.getLevel().getBlockEntity(first.machine());
        // An existing, partly advanced trial from the earlier guide format.
        MillTrial.arm(mill, first.lot(), attempt);
        var data = mill.getPersistentData();
        data.getCompound("CoppermineMillTrial").putUUID("Batch", UUID.randomUUID());
        var progress = data.copy();
        var before = ledger.copy();
        var browse = inspect(p, second, Kind.PLAQUE);
        h.assertTrue(browse.getString("Issue").isEmpty() && !browse.getBoolean("Active"), "other mill inherited the first guide");
        var tiers = browse.getList("Tiers", Tag.TAG_COMPOUND);
        h.assertTrue(tiers.size() == 7, "missing branch");
        for (int i = 0; i < tiers.size(); i++) {
            var choice = tiers.getCompound(i);
            var preview = act(p, browse, Action.PREVIEW, choice.getInt("Tier"), choice.getString("Branch"));
            h.assertTrue(preview.getBoolean("ReadOnly") && !preview.contains("Token")
                && !preview.getList("Cells", Tag.TAG_COMPOUND).isEmpty(), "missing or actionable preview " + i);
        }
        h.assertTrue(ledger.equals(before) && data.equals(progress), "preview changed guide or trial");
        act(p, browse, Action.START, 2, "water");
        var other = ledger.getCompound(MillUpgrade.KEY).copy();
        h.assertTrue(second.id().equals(CompletedBuilding.idOf(other)) && !other.getUUID("Copy").equals(attempt),
            "the second mill did not get its own attempt");
        var back = inspect(p, first, Kind.MACHINE);
        h.assertTrue(back.getBoolean("Active") && act(p, back, Action.MANAGE, 0, "").getBoolean("Active")
            && ledger.getCompound(MillUpgrade.KEY).equals(before.getCompound(MillUpgrade.KEY))
            && VillageProjects.upgrade(ledger, second.id()).equals(other)
            && MillTrial.armed(mill, first.lot(), attempt) && data.equals(progress), "resume changed guide or trial");
        var cancel = act(p, inspect(p, second, Kind.PLAQUE), Action.MANAGE, 0, "");
        h.assertTrue(MillUpgrade.choose(p, new MillUpgrade.Choice(cancel.getUUID("Token"), 20))
            && VillageProjects.upgrade(ledger, second.id()).isEmpty()
            && VillageProjects.upgrade(ledger, first.id()).equals(ticket) && data.equals(progress),
            "cancel touched the other mill");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "building_plaques")
    public static void noticeboardShowsOnlyItsOwnSitesAndFreeBrowsingLeavesTheSlotOpen(GameTestHelper h) {
        var v = VillageBoardGameTests.village(h, "Reader", new BlockPos(8, 1, 5));
        var p = v.player();
        var level = h.getLevel();
        VillageBoardGameTests.resident(level, v.floor().north().above(), VillagerProfession.FARMER);
        h.runAfterDelay(3, () -> {
            var village = VillageCommissions.settlementAt(level, v.board());
            var here = mill(h, p, false, village);
            mill(h, p, true, "Elsewhere");
            p.setPos(Vec3.atBottomCenterOf(v.floor().above()));
            h.assertTrue(!village.isEmpty() && VillageBoardMenu.open(p, v.board()), "no board");
            var token = UUID.randomUUID();
            int id = p.containerMenu.containerId;
            h.assertTrue(BuildingSession.act(p, new BuildingSession.Request(Action.BOARD, token, id + 1, "")).isEmpty(), "wrong menu");
            var list = BuildingSession.act(p, new BuildingSession.Request(Action.BOARD, token, id, ""));
            h.assertTrue(list.getList("Directory", Tag.TAG_COMPOUND).size() == 1, "settlements mixed");
            var view = act(p, list, Action.SELECT, 0, "");
            h.assertTrue(view.getUUID("BuildingId").equals(here.id()), "wrong building");
            var sites = VillageCommissions.Villages.in(level);
            var before = sites.save(new CompoundTag(), level.registryAccess());
            p.getInventory().add(new ItemStack(Items.COPPER_INGOT, 5));
            h.assertTrue(act(p, view, Action.PREVIEW, 5, "crusher").getBoolean("Preview")
                && before.equals(sites.save(new CompoundTag(), level.registryAccess()))
                && p.getInventory().countItem(Items.COPPER_INGOT) == 5
                && VillageBoard.accept(p, v.board(), "walk"), "preview occupied a slot or touched stock or lots");
            var ledger = VillageCommissions.ledger(p);
            var pending = ledger.getCompound(VillageBoard.PENDING).copy();
            act(p, view, Action.START, 2, "water");
            h.assertTrue(!VillageProjects.upgrade(ledger, here.id()).isEmpty()
                && pending.equals(VillageProjects.job(ledger, village, "walk", true))
                && !Blueprints.find(p, pending).isEmpty(), "upgrade blocked or overwrote accepted job");
            h.succeed();
        });
    }

    @GameTest(template = "works_lot", batch = "building_plaques")
    public static void onlyTheFreshExplicitBranchChoiceCanCommitAndTheDoorMustStillBeInReach(GameTestHelper h) {
        var p = owner(h);
        var site = mill(h, p, true, "");
        site.data().putInt("Stage", 3);
        site.data().putString("Branch", "automatic");
        var ledger = VillageCommissions.ledger(p);
        var first = inspect(p, site, Kind.PLAQUE);
        var guide = act(p, first, Action.MANAGE, 0, "");
        h.assertTrue(guide.hasUUID("Token") && !MillUpgrade.choose(p, new MillUpgrade.Choice(guide.getUUID("Token"), 3))
            && !Blueprints.occupied(ledger), "a layer started an upgrade");
        var stale = inspect(p, site, Kind.PLAQUE);
        var selected = inspect(p, site, Kind.MACHINE);
        act(p, stale, Action.START, 4, "ore");
        p.setPos(Vec3.atBottomCenterOf(site.ground().east(10)));
        act(p, selected, Action.START, 4, "crusher");
        h.assertTrue(!Blueprints.occupied(ledger), "stale or distant request committed");
        var valid = inspect(p, site, Kind.PLAQUE);
        act(p, valid, Action.PREVIEW, 4, "ore");
        act(p, valid, Action.PREVIEW, 4, "crusher");
        h.assertTrue(!Blueprints.occupied(ledger), "preview chose a branch");
        act(p, valid, Action.START, 4, "crusher");
        var before = ledger.getCompound(MillUpgrade.KEY).copy();
        act(p, valid, Action.START, 4, "ore");
        h.assertTrue(before.getString("Branch").equals("crusher") && before.equals(ledger.getCompound(MillUpgrade.KEY)),
            "replayed a click or selected the wrong branch");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "building_plaques")
    public static void remotePlansNeedNoChunkAndGrantNoAction(GameTestHelper h) {
        var level = h.getLevel();
        var p = owner(h);
        var site = mill(h, p, false, "A");
        var distant = site.ground().east(4096);
        site.data().putLong("Ground", distant.asLong());
        var board = site.ground().north(3).above();
        level.setBlockAndUpdate(board, VillageBoardContent.BOARD.get().defaultBlockState());
        var bell = board.east(2);
        level.setBlockAndUpdate(bell.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(bell, Blocks.BELL.defaultBlockState());
        var village = VillageCommissions.settlementAt(level, board);
        site.data().putString("Village", village);
        var remote = CompletedBuilding.find(level, site.id());
        h.assertTrue(!level.hasChunkAt(distant), "need unloaded control");
        var door = new Door(Kind.BOARD, board, level.dimension().location().toString(), village);
        var view = BuildingSession.overview(p, door, remote, 0, "");
        h.assertTrue(view.getString("Status").equals("Unknown") && !view.getString("Issue").isEmpty(), "false failure or remote edit");
        var preview = act(p, view, Action.PREVIEW, 2, "water");
        h.assertTrue(preview.getBoolean("FullBill") && !preview.getList("Cells", Tag.TAG_COMPOUND).getCompound(0).contains("Have")
            && preview.getUUID("PreviewSession").equals(view.getUUID("Session")) && !level.hasChunkAt(distant), "remote preview failed or loaded the site");
        act(p, view, Action.RENAME, 0, "Remote");
        h.assertTrue(site.name().isEmpty() && !level.hasChunkAt(distant), "edited at a distance");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "building_plaques")
    public static void furnishingAPaidPavilionChangesItsTitleWithoutChangingItsIdentity(GameTestHelper h) {
        var level = h.getLevel();
        var p = owner(h);
        var ground = h.absolutePos(new BlockPos(8, 1, 4));
        var cells = VillageBlueprint.CANOPY.cells(ground.above(), Direction.SOUTH, true);
        var saved = new CompoundTag();
        var town = Copperline.child(Copperline.child(saved, "Villages"), "A");
        Copperline.child(town, "Plots").putLongArray(p.getUUID() + "/CANOPY",
            cells.stream().mapToLong(c -> c.pos().asLong()).toArray());
        var loaded = VillageCommissions.Villages.load(saved, level.registryAccess());
        var id = loaded.buildingIds().findFirst().orElseThrow();
        VillageCommissions.Villages.in(level).structures.merge(loaded.structures);
        var site = CompletedBuilding.find(level, id);
        for (var cell : cells) if (cell.symbol() != '*') level.setBlockAndUpdate(cell.pos(), cell.sample(false));
        var rear = ground.west(2).south(3).above();
        level.setBlockAndUpdate(rear, Blocks.BELL.defaultBlockState());
        level.setBlockAndUpdate(rear.above(), VillageBoardContent.BOARD.get().defaultBlockState());
        level.setBlockAndUpdate(rear.east(), SurveyContent.TABLE.get().defaultBlockState());
        h.assertTrue(BuildingPlaque.install(p, site), "pavilion not retrofitted");
        var view = inspect(p, site, Kind.PLAQUE);
        h.assertTrue(view.getString("Type").equals("Village Pavilion") && view.getString("Detail").contains("Table fitted")
            && !view.contains("Tiers"), "furnishings not recognized");
        act(p, view, Action.RENAME, 0, "Town Square");
        level.removeBlock(rear.east(), false);
        BuildingPlaque.update(level, site);
        var face = (BuildingPlaque.Face) level.getBlockEntity(face(site));
        var now = inspect(p, site, Kind.PLAQUE);
        h.assertTrue(now.getString("Type").equals(VillageBlueprint.CANOPY.title) && now.getString("Detail").contains("Table missing")
            && face.lines().getString("Name").equals("Town Square") && now.getUUID("BuildingId").equals(id),
            "optional amenities changed the site or name");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "building_plaques")
    public static void paidPublicPlotRecoversWithoutReplacingSignsOrRequiringAWall(GameTestHelper h) {
        var p = owner(h);
        var level = h.getLevel();
        var ground = h.absolutePos(new BlockPos(8, 1, 4));
        var plot = new CompoundTag();
        var family = VillageBlueprint.GARDEN;
        plot.putLongArray(p.getUUID() + "/GARDEN", family.cells(ground.above(), Direction.SOUTH).stream()
            .mapToLong(c -> c.pos().asLong()).toArray());
        var sites = VillageCommissions.Villages.in(level);
        CompletedBuilding.recover(sites.structures, "A", plot);
        var id = sites.buildingIds().filter(key -> sites.structures.getCompound(key.toString()).hasUUID("Builder")
            && sites.structures.getCompound(key.toString()).getUUID("Builder").equals(p.getUUID())).findFirst().orElseThrow();
        var site = CompletedBuilding.find(level, id);
        var step = ground.north();
        level.setBlockAndUpdate(step, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(step.above(), Blocks.OAK_SIGN.defaultBlockState());
        h.assertTrue(!BuildingPlaque.install(p, site) && level.getBlockState(step.above()).is(Blocks.OAK_SIGN),
            "overwrote entrance or sign");
        level.setBlockAndUpdate(step.west(4), Blocks.STONE.defaultBlockState());
        h.assertTrue(BuildingPlaque.install(p, site) && face(site).equals(step.west(4).above())
            && level.getBlockState(face(site)).getValue(BuildingPlaque.STANDING), "failed to use opposite step");
        var behind = face(site).relative(level.getBlockState(face(site)).getValue(BuildingPlaque.FACING).getOpposite());
        level.setBlockAndUpdate(behind, Blocks.STONE_BRICKS.defaultBlockState());
        h.assertTrue(!level.getBlockState(face(site)).getValue(BuildingPlaque.STANDING)
            && BuildingPlaque.bound(level, face(site), site), "kept its stand against a new wall or lost its building");
        level.removeBlock(behind, false);
        h.assertTrue(level.getBlockState(face(site)).getValue(BuildingPlaque.STANDING)
            && BuildingPlaque.bound(level, face(site), site), "lost its stand or its building with the wall");
        for (var facing : Direction.Plane.HORIZONTAL) for (boolean standing : new boolean[] {false, true}) {
            var outline = VillageBoardContent.PLAQUE.get().defaultBlockState().setValue(BuildingPlaque.FACING, facing)
                .setValue(BuildingPlaque.STANDING, standing).getShape(level, BlockPos.ZERO).bounds();
            var wall = Vec3.atLowerCornerOf(facing.getOpposite().getNormal()).scale(.5).add(.5, .5, .5);
            h.assertTrue(outline.inflate(1e-6).contains(wall) && (outline.minY == 0) == standing,
                facing + " plaque floats off its wall or stand");
        }
        var view = inspect(p, site, Kind.PLAQUE);
        act(p, view, Action.RENAME, 0, "Kitchen Garden");
        var repeat = new CompoundTag();
        repeat.putLong("Ground", ground.asLong());
        repeat.putString("Facing", "south");
        int count = sites.structures.size();
        CompletedBuilding.complete(p, repeat, "A", family.name(), family.title);
        h.assertTrue(sites.structures.size() == count && site.name().equals("Kitchen Garden")
            && BuildingPlaque.bound(level, face(site), site), "a second drawing duplicated the same site");
        h.assertTrue(!view.contains("Tiers") && view.getString("Benefit").contains("crops")
            && view.getString("Issue").contains("no upgrade"), "machine-free control missing");
        h.succeed();
    }
}
