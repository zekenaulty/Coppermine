package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class IndependentProjectGameTests {
    private static BlockPos house(GameTestHelper h, ServerPlayer owner, VillageBlueprint family, int x, int z) {
        var lot = WorkshopLot.of(family, h.absolutePos(new BlockPos(x, 1, z)), Direction.SOUTH);
        for (var cell : family.cells(lot.ground().above(), lot.forward()))
            h.getLevel().setBlockAndUpdate(cell.pos(), cell.sample(false));
        var project = new CompoundTag();
        Copperline.child(project, Blueprints.PAPER).putUUID("BuildingId", UUID.randomUUID());
        lot.record(owner, family, project, "");
        return WorkshopPlan.anchor(lot, family);
    }

    private static boolean guide(ServerPlayer player, BlockPos machine, int action) {
        player.setPos(Vec3.atBottomCenterOf(machine.north(2)));
        var view = MillUpgrade.open(player, machine);
        return view.hasUUID("Token") && MillUpgrade.choose(player, new MillUpgrade.Choice(view.getUUID("Token"), action));
    }

    private static CompoundTag reload(ServerPlayer p) {
        var ledger = VillageCommissions.ledger(p);
        Copperline.data(p).put("VillageCommissions", ledger.copy());
        return VillageCommissions.ledger(p);
    }

    private static ItemStack print(ServerPlayer p, CompoundTag ticket) {
        var sheet = Blueprints.print(p, ticket, "Test", false);
        Copperline.child(VillageCommissions.ledger(p), Blueprints.ISSUED).put(ticket.getUUID("Copy").toString(), ticket);
        return sheet;
    }

    private static void power(GameTestHelper h, BlockPos machine) {
        var site = CompletedBuilding.find(h.getLevel(), MillUpgrade.registered(h.getLevel(), machine).getUUID("BuildingId"));
        var lot = site.lot();
        for (var cell : WorkshopPlan.of(site.family(), 2, "water").plan().oriented(lot.forward())) {
            var at = lot.ground().offset(cell.offset());
            if (!cell.matches(h.getLevel(), at) && !cell.clearance() && !cell.sample().is(Blocks.WATER))
                h.getLevel().setBlockAndUpdate(at, cell.sample());
        }
        int x = site.family() == VillageBlueprint.MILL_HOUSE ? 1 : 5;
        h.getLevel().setBlockAndUpdate(lot.local(x, 1, 5), Blocks.WATER.defaultBlockState());
    }

    @GameTest(template = "works_lot", batch = "independent_projects", timeoutTicks = 450)
    public static void washAndMillCanBothBeInProgress(GameTestHelper h) {
        var chat = new ArrayList<String>();
        var p = VillageBoardGameTests.viewer(h.getLevel(), "Builder", chat::add);
        p.setGameMode(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
        var wash = house(h, p, VillageBlueprint.WASH_HOUSE, 8, 2);
        var mill = house(h, p, VillageBlueprint.MILL_HOUSE, 19, 2);
        h.assertTrue(guide(p, wash, -1), "wash did not start " + chat);
        var original = VillageCommissions.ledger(p).getCompound(MillUpgrade.KEY);
        original.remove("ProjectId"); // The single-upgrade format before #902.
        var saved = original.copy();
        reload(p);
        chat.clear();
        h.assertTrue(guide(p, mill, -1), "mill refused after wash " + chat);
        h.assertTrue(guide(p, wash, 1), "cannot resume wash " + chat);
        var level = h.getLevel();
        var ground = h.absolutePos(new BlockPos(8, 1, 14));
        level.setBlockAndUpdate(ground, Blocks.STONE.defaultBlockState());
        p.setPos(Vec3.atBottomCenterOf(ground.above()));
        var path = new CompoundTag();
        path.putString("Design", "walk");
        h.assertTrue(Blueprints.place(p, print(p, path), ground, Direction.SOUTH), "could not anchor path");
        var ledger = reload(p);
        var old = VillageProjects.upgrade(ledger, saved.getUUID("BuildingId"));
        h.assertTrue(old.getUUID("Copy").equals(saved.getUUID("Copy")) && old.getInt("Layer") == 1
            && VillageProjects.all(ledger).count() == 3, "legacy upgrade lost across switch and reload");
        h.assertTrue(Blueprints.recover(p) == 0 && VillageProjects.all(ledger).count() == 3, "ambiguous recovery acted");
        h.assertTrue(guide(p, wash, 2), "cannot switch back");
        VillageBoardGameTests.pave(level, ground, Direction.SOUTH, false);
        Blueprints.refresh(p, VillageProjects.byCopy(ledger, path.getUUID("Copy"), false));
        h.assertTrue(VillageProjects.all(ledger).count() == 2
            && VillageProjects.byCopy(ledger, path.getUUID("Copy"), false).isEmpty(), "background path did not finish");
        var fan = level.getBlockEntity(wash);
        var stone = level.getBlockEntity(mill);
        power(h, mill);
        power(h, wash);
        h.startSequence().thenWaitUntil(() -> {
            for (var machine : new BlockPos[]{mill, wash}) {
                var site = CompletedBuilding.find(level, MillUpgrade.registered(level, machine).getUUID("BuildingId"));
                var issue = WorkshopTrial.check(level, site.lot(), WorkshopPlan.of(site.family(), 2, "water"), false);
                h.assertTrue(issue.isEmpty(), site.family() + " " + issue);
            }
        }).thenExecute(() -> {
            h.assertTrue(guide(p, mill, 21) && VillageProjects.upgrade(ledger, saved.getUUID("BuildingId")) == old
                && old.getInt("Layer") == 2 && MillUpgrade.registered(level, wash).getInt("Stage") == 1,
                "finishing mill also finished wash " + chat);
            var id = saved.getUUID("BuildingId");
            h.assertTrue(!guide(p, wash, 21) && chat.getLast().contains("commissioning plan")
                && VillageProjects.upgrade(ledger, id) == old && MillUpgrade.registered(level, wash).getInt("Stage") == 1,
                "powered Wash II should still need its own connections");
            var setup = WorkshopService.inspect(p, id);
            h.assertTrue(setup != null && !setup.ready(), "missing unfinished Wash setup");
            var inventory = p.getInventory();
            int previous = inventory.selected;
            for (int slot = 0; slot < 9; slot++) {
                if (WorkshopCommission.current(p, inventory.getItem(slot), setup.site)) {
                    inventory.selected = slot;
                    break;
                }
            }
            h.assertTrue(WorkshopCommission.current(p, p.getMainHandItem(), setup.site), "missing Wash plan");
            var menu = WorkshopService.open(p, setup, null, 0, InteractionHand.MAIN_HAND);
            for (int i = 0; i < setup.line.nodes.size(); i++) {
                if (setup.line.nodes.get(i).ready()) continue;
                menu = BuildingSession.act(p, new BuildingSession.Request(BuildingSession.Action.PASTE,
                    menu.getUUID("Session"), i, ""));
                h.assertTrue(WorkshopService.inspect(p, id).line.nodes.get(i).ready(), "Wash connection " + i);
            }
            inventory.selected = previous;
            h.assertTrue(guide(p, wash, 21) && !Blueprints.occupied(ledger) && p.totalExperience == 0
                && MillUpgrade.registered(level, wash).getInt("Stage") == 2 && MillUpgrade.registered(level, mill).getInt("Stage") == 2
                && level.getBlockEntity(wash) == fan && level.getBlockEntity(mill) == stone, "missing original machine or stage " + chat);
        }).thenSucceed();
    }

    private static void anchor(GameTestHelper h, ServerPlayer p, ItemStack paper, BlockPos pos) {
        p.setPos(Vec3.atBottomCenterOf(pos.above()));
        h.getLevel().setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        h.assertTrue(Blueprints.place(p, paper, pos, Direction.SOUTH) && paper.isEmpty(), "could not anchor at " + pos);
    }

    private static UUID ticket(VillageBoardMenu menu, int button) {
        return menu.commissions.snapshot().getCompound("Buttons").getUUID(Integer.toString(button));
    }

    @GameTest(template = "works_lot", batch = "independent_projects")
    public static void twoNoticesAndBothPaymentsStayWithTheSelectedRow(GameTestHelper h) {
        var v = VillageBoardGameTests.village(h, "TwoNotices", new BlockPos(7, 1, 6));
        var p = v.player();
        p.setGameMode(GameType.SURVIVAL);
        var level = h.getLevel();
        var mason = VillageBoardGameTests.resident(level, v.floor().north().above(), VillagerProfession.MASON);
        h.runAfterDelay(3, () -> {
            var board = v.board();
            var village = VillageCommissions.settlementAt(level, board);
            var menu = new VillageBoardMenu(3, p.getInventory(), board);
            p.containerMenu = menu;
            for (String job : new String[]{"walk", "watch_store"})
                h.assertTrue(VillageBoardGameTests.press(menu, p, VillageBoardMenu.ACCEPT + VillageBoard.ids().indexOf(job)),
                    "missing job " + job + v.chat());
            var data = reload(p);
            var walk = VillageProjects.job(data, village, "walk", true);
            var store = VillageProjects.job(data, village, "watch_store", true);
            h.assertTrue(!walk.isEmpty() && !store.isEmpty() && !walk.getUUID("Copy").equals(store.getUUID("Copy")),
                "two accepted jobs shared a copy");
            var spare = Blueprints.find(p, walk).copy();
            anchor(h, p, Blueprints.find(p, walk), v.floor());
            var storeSheet = Blueprints.find(p, store);
            h.assertTrue(!Blueprints.place(p, spare, v.floor(), Direction.SOUTH)
                && !Blueprints.place(p, storeSheet, v.floor(), Direction.SOUTH) && storeSheet.getCount() == 1
                && !VillageBoard.accept(p, board, "walk"), "duplicate, overlapping plot or second ticket accepted");
            var second = v.floor().east(11);
            anchor(h, p, storeSheet, second);
            p.setPos(Vec3.atBottomCenterOf(v.floor().above()));
            var ledger = reload(p);
            var path = VillageProjects.job(ledger, village, "walk", false);
            var building = VillageProjects.job(ledger, village, "watch_store", false);
            VillageBoardGameTests.pave(level, v.floor(), Direction.SOUTH, true);
            VillageIndustryGameTests.place(h, VillageSchematics.get("watch_store"), second, Rotation.NONE);
            Blueprints.refresh(p, path);
            Blueprints.refresh(p, building);
            h.assertTrue(path.getBoolean("Built") && building.getBoolean("Built"), "both builds should await inspection");
            menu.commissions.refresh(p);
            var listing = VillageBoard.listing(p, board);
            int first = listing.offset(listing.find("walk")) + VillageBoardMenu.INSPECT;
            int last = listing.offset(listing.find("watch_store")) + VillageBoardMenu.INSPECT;
            var pathTicket = ticket(menu, first);
            var storeTicket = ticket(menu, last);
            var snapshot = path.copy();
            h.assertTrue(first != last && !menu.commissions.act(p, first, storeTicket)
                && menu.commissions.act(p, last, storeTicket) && !menu.commissions.act(p, last, storeTicket)
                && p.totalExperience == 768 && p.getInventory().countItem(Items.LANTERN) == 12
                && snapshot.equals(path) && VillageProjects.job(ledger, village, "watch_store", false).isEmpty(),
                "wrong job, duplicate or lost industrial parcel " + v.chat());
            h.assertTrue(menu.commissions.act(p, first, pathTicket) && !menu.commissions.act(p, first, pathTicket)
                && p.totalExperience == 1152 && p.getInventory().countItem(FieldKitContent.SURVEY_CORD.get()) == 1
                && p.getInventory().countItem(Items.LANTERN) == 12 && VillageProjects.all(ledger).findAny().isEmpty()
                && VillageCommissions.paid(ledger, village, VillageBlueprint.WALK)
                && VillageIndustry.paid(p, village, VillageIndustry.contract("watch_store"))
                && !VillageBoard.accept(p, board, "walk") && !VillageBoard.accept(p, board, "watch_store"),
                "public claim lost or duplicated " + v.chat());
            mason.discard();
            h.succeed();
        });
    }

    private static CompoundTag survey() {
        var design = new CompoundTag();
        var palette = new ListTag();
        palette.add(NbtUtils.writeBlockState(Blocks.STONE_BRICKS.defaultBlockState()));
        design.put("Palette", palette);
        design.putString("Title", "Road");
        design.putIntArray("Cells", new int[]{0, 0, 0, 0});
        return design;
    }

    @GameTest(template = "works_lot", batch = "independent_projects")
    public static void aWorkerFinishesItsOwnPaidCellAfterFocusAndRecovery(GameTestHelper h) {
        var p = VillageBoardGameTests.viewer(h.getLevel(), "TwoRoads");
        p.setGameMode(GameType.SURVIVAL);
        var level = h.getLevel();
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(5, 3, 3));
        var artisan = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        var bricks = new ItemStack(Items.STONE_BRICKS);
        AdvancedWorksGameTests.put(table, "minecraft:stone_bricks", 1);
        var first = h.absolutePos(new BlockPos(10, 3, 8));
        var second = first.east(6);
        var road = survey();
        anchor(h, p, print(p, road), first);
        level.removeBlock(first, false);
        var job = ConstructionJob.assign(p, artisan, table);
        h.assertTrue(job != null, "no builder");
        var next = survey();
        anchor(h, p, print(p, next), second);
        var ledger = reload(p);
        var restored = ConstructionJob.read(job.save());
        var other = Blueprints.active(ledger);
        var saved = restored.plot(p).copy();
        var id = other.getUUID("ProjectId");
        var commands = level.getServer().getCommands();
        String recover = "coppermine village board recover " + id;
        commands.performPrefixedCommand(p.createCommandSourceStack(), recover);
        h.assertTrue(!Blueprints.find(p, next).isEmpty() && Blueprints.find(p, road).isEmpty()
            && saved.equals(restored.plot(p)) && restored.current(restored.plot(p)) && table.physicalSupply(bricks) == 1,
            "recovery retired the wrong worker or duplicated stock");
        anchor(h, p, Blueprints.find(p, next), second);
        commands.performPrefixedCommand(p.createCommandSourceStack(), recover);
        h.assertTrue(Blueprints.active(ledger).contains(Blueprints.PAPER) && Blueprints.find(p, next).isEmpty(),
            "old recovery link acted on a later placement");
        level.removeBlock(second, false);
        restored.advance(p, artisan, table);
        h.assertTrue(level.getBlockState(first).is(Blocks.STONE_BRICKS) && level.isEmptyBlock(second)
            && table.physicalSupply(bricks) == 0 && VillageProjects.byCopy(ledger, road.getUUID("Copy"), false).isEmpty()
            && VillageProjects.all(ledger).count() == 1 && restored.advance(p, artisan, table) == null,
            "worker spent at the focused copy, spent twice or never finished");
        h.succeed();
    }

    private static CompoundTag directory(ServerPlayer p, BlockPos board) {
        var menu = new VillageBoardMenu(7, p.getInventory(), board);
        p.containerMenu = menu;
        var list = BuildingSession.act(p, new BuildingSession.Request(BuildingSession.Action.BOARD, UUID.randomUUID(), 7, ""));
        return BuildingSession.act(p, new BuildingSession.Request(BuildingSession.Action.PROJECTS, list.getUUID("Session"), 0, ""));
    }

    @GameTest(template = "works_lot", batch = "independent_projects")
    public static void directorySelectsTwoMillsByIdentityEvenIfTheirOrderChanges(GameTestHelper h) {
        var level = h.getLevel();
        var p = VillageBoardGameTests.viewer(level, "Twins");
        p.setGameMode(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
        var west = house(h, p, VillageBlueprint.MILL_HOUSE, 8, 5);
        var east = house(h, p, VillageBlueprint.MILL_HOUSE, 19, 5);
        var first = MillUpgrade.registered(level, west);
        var second = MillUpgrade.registered(level, east);
        first.putString("DisplayName", "West Mill");
        second.putString("DisplayName", "East Mill");
        h.assertTrue(guide(p, west, 1) && guide(p, east, 2), "could not start both mills");
        var ledger = reload(p);
        var board = h.absolutePos(new BlockPos(12, 2, 2));
        level.setBlockAndUpdate(board, VillageBoardContent.BOARD.get().defaultBlockState());
        p.setPos(Vec3.atBottomCenterOf(board.north()));
        var list = directory(p, board);
        var rows = list.getList("Directory", 10);
        h.assertTrue(rows.size() == 2 && rows.getCompound(0).getString("Name").equals("East Mill")
            && rows.getCompound(1).getString("Name").equals("West Mill")
            && rows.getCompound(1).getString("At").startsWith(BlockPos.of(first.getLong("Ground")).toShortString()),
            "indistinguishable projects " + rows);
        var select = new BuildingSession.Request(BuildingSession.Action.FOCUS, list.getUUID("Session"), 1, "");
        var old = ledger.getCompound(MillUpgrade.KEY).copy();
        h.assertTrue(MillUpgrade.cancel(p), "could not remove displayed neighbor");
        BuildingSession.act(p, select);
        var selected = ledger.getCompound(MillUpgrade.KEY);
        h.assertTrue(CompletedBuilding.idOf(first).equals(CompletedBuilding.idOf(selected)) && selected.getInt("Layer") == 1
            && VillageProjects.all(ledger).count() == 1 && !VillageProjects.focus(p, old.getUUID("ProjectId")),
            "row moved or selection abandoned the wrong guide");
        h.assertTrue(guide(p, east, -1), "reopen failed");
        var replacement = ledger.getCompound(MillUpgrade.KEY).copy();
        BuildingSession.act(p, select);
        h.assertTrue(!replacement.getUUID("Copy").equals(old.getUUID("Copy"))
            && replacement.equals(ledger.getCompound(MillUpgrade.KEY)) && VillageProjects.all(ledger).count() == 2,
            "replayed selection or duplicated upgrade");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "independent_projects")
    public static void cancelOneNoticeWhileAnotherKeepsItsOriginalPaperAndPaysOnce(GameTestHelper h) {
        var v = VillageBoardGameTests.village(h, "TwoJobs", new BlockPos(8, 1, 6));
        var p = v.player();
        p.setGameMode(GameType.SURVIVAL);
        var farmer = VillageBoardGameTests.resident(h.getLevel(), v.floor().north().above(), VillagerProfession.FARMER);
        h.runAfterDelay(3, () -> {
            var ledger = VillageCommissions.ledger(p);
            var board = v.board();
            var village = VillageCommissions.settlementAt(h.getLevel(), board);
            h.assertTrue(VillageBoard.accept(p, board, "walk") && VillageBoard.start(p) == 1, "no walk");
            var original = ledger.getCompound(VillageCommissions.PROJECT).copy();
            h.assertTrue(VillageBoard.accept(p, board, "mill_house"), "second commission blocked");
            anchor(h, p, Blueprints.find(p, ledger.getCompound(VillageBoard.PENDING)), v.floor().east(11));
            p.setPos(Vec3.atBottomCenterOf(v.floor().above()));
            var list = VillageBoard.listing(p, board);
            var menu = new VillageBoardMenu(7, p.getInventory(), board);
            p.containerMenu = menu;
            p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack(),
                "coppermine village cancel " + original.getUUID("ProjectId"));
            h.assertTrue(ledger.getCompound(VillageCommissions.PROJECT).getString("Plan").equals("MILL_HOUSE"),
                "a chat link for the walk canceled the newly selected mill");
            int cancel = list.offset(list.find("mill_house")) + VillageBoardMenu.CANCEL_ACTIVE;
            menu.commissions.refresh(p);
            var stale = ticket(menu, cancel);
            h.assertTrue(menu.commissions.act(p, cancel, stale) && !menu.commissions.act(p, cancel, stale)
                && p.totalExperience == 0 && !VillageCommissions.paid(ledger, village, VillageBlueprint.MILL_HOUSE)
                && VillageProjects.job(ledger, village, "mill_house", false).isEmpty()
                && original.equals(VillageProjects.job(ledger, village, "walk", false)),
                "cancel changed the first job or paid the second");
            var restored = reload(p);
            VillageBoardGameTests.pave(h.getLevel(), v.floor(), Direction.SOUTH, true);
            VillageProjects.refreshNext(p, restored);
            h.assertTrue(VillageBoardGameTests.press(menu, p, VillageBoardMenu.INSPECT)
                && !VillageBoardGameTests.press(menu, p, VillageBoardMenu.INSPECT)
                && p.totalExperience == 384 && p.getInventory().countItem(FieldKitContent.SURVEY_CORD.get()) == 1,
                "unfocused walk failed inspection or paid twice " + v.chat());
            farmer.discard();
            h.succeed();
        });
    }
}
