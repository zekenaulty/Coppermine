package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The village noticeboard (#258) reads the commissions' own records and accepts through their own paths. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class VillageBoardGameTests {
    /** A bell, a noticeboard beside it and a player standing on the plot floor, facing south. */
    private record Village(ServerPlayer player, BlockPos floor, BlockPos board) {}

    /** A test player has no network channel for the open-screen payload, so its menu is built in place. */
    private static ServerPlayer viewer(ServerLevel level, String name) {
        var profile = new GameProfile(UUID.randomUUID(), name);
        var player = new ServerPlayer(level.getServer(), level, profile, ClientInformation.createDefault()) {
            @Override public OptionalInt openMenu(MenuProvider provider, Consumer<RegistryFriendlyByteBuf> extra) {
                containerMenu = provider.createMenu(1, getInventory(), this);
                return OptionalInt.of(1);
            }
        };
        player.connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), player,
                CommonListenerCookie.createInitial(profile, false));
        player.setShiftKeyDown(true);
        player.getAbilities().instabuild = false;
        return player;
    }

    private static Village village(GameTestHelper helper, String name) {
        var level = helper.getLevel();
        var floor = helper.absolutePos(new BlockPos(0, 3, 0));
        var player = viewer(level, name);
        player.setPos(floor.getX() + .5, floor.getY() + 1, floor.getZ() + .5);
        player.setYRot(0);
        var bell = floor.north(3).above();
        level.setBlock(bell.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(bell, Blocks.BELL.defaultBlockState(), 3);
        var board = floor.north(3).west(2).above();
        level.setBlock(board, VillageBoardContent.BOARD.get().defaultBlockState(), 3);
        return new Village(player, floor, board);
    }

    private static Villager resident(ServerLevel level, BlockPos at, VillagerProfession job) {
        var villager = EntityType.VILLAGER.create(level);
        villager.moveTo(at.getX() + .5, at.getY(), at.getZ() + .5, 0, 0);
        villager.setNoAi(true);
        villager.setVillagerData(villager.getVillagerData().setProfession(job));
        level.addFreshEntity(villager);
        return villager;
    }

    private static int status(CompoundTag snapshot, String id) {
        var jobs = snapshot.getList("Jobs", Tag.TAG_COMPOUND);
        for (int i = 0; i < jobs.size(); i++) if (jobs.getCompound(i).getString("Id").equals(id)) return jobs.getCompound(i).getInt("Status");
        return -1;
    }

    @GameTest(template = "test_room")
    public static void theNoticeboardListsEveryJobWithItsRequesterAndWhatLocksIt(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = village(helper, "BoardReader");
        var player = village.player();
        var farmer = resident(level, village.floor().north().above(), VillagerProfession.FARMER);
        helper.runAfterDelay(3, () -> {
            var listing = VillageBoard.listing(player, village.board());
            helper.assertTrue(listing.problem().isEmpty()
                    && listing.jobs().size() == VillageBlueprint.values().length + VillageIndustry.CONTRACTS.size(),
                "the board did not list every Works and industrial commission: " + listing.problem() + " " + listing.jobs().size());

            var walk = listing.find("walk");
            helper.assertTrue(walk.status() == VillageBoard.Status.AVAILABLE && walk.contact() == farmer && walk.tier() == 1
                    && walk.rewards().contains("+384 XP") && walk.rewards().contains("+100 village reputation"),
                "footpath lanterns should be open from the nearest resident, at the commission's own rewards: " + walk);
            var depot = listing.find("depot");
            helper.assertTrue(depot.status() == VillageBoard.Status.LOCKED && depot.tier() == 2
                    && depot.notes().contains("180 village reputation (you have 0)"), "the depot's reputation lock was not shown: " + depot.notes());
            var yard = listing.find("gardener_yard");
            helper.assertTrue(yard.status() == VillageBoard.Status.AVAILABLE && yard.contact() == farmer && yard.requester().equals("Farmer"),
                "the Farmer's open contract was not offered by the Farmer: " + yard);
            var mill = listing.find("ore_mill");
            helper.assertTrue(mill.status() == VillageBoard.Status.LOCKED && mill.contact() == null
                    && mill.notes().equals(java.util.List.of("A Line Fitter living in this village")), "a missing specialist was not named: " + mill.notes());
            var wash = listing.find("wash_mill");
            helper.assertTrue(wash.status() == VillageBoard.Status.LOCKED && wash.tier() == 3
                    && wash.notes().contains("Village level 3 (now 1)") && wash.notes().contains("An Armorer living in this village")
                    && wash.notes().contains("180 village reputation (you have 0)"), "every lock on a higher tier was not shown: " + wash.notes());

            // A locked job, or one asked for from across the village, changes nothing.
            helper.assertTrue(!VillageBoard.accept(player, village.board(), "ore_mill")
                    && !VillageCommissions.ledger(player).contains(VillageBoard.PENDING), "a locked job was accepted");
            player.setPos(village.board().getX() + 20.5, village.board().getY(), village.board().getZ() + .5);
            helper.assertTrue(!VillageBoard.accept(player, village.board(), "walk"), "a job was accepted out of reach of the board");
            player.setPos(village.floor().getX() + .5, village.floor().getY() + 1, village.floor().getZ() + .5);

            // Opening the board sends the listing and records the visit for the quest book.
            helper.assertTrue(VillageBoardMenu.open(player, village.board()) && player.containerMenu instanceof VillageBoardMenu menu
                    && menu.snapshot.getList("Jobs", Tag.TAG_COMPOUND).size() == listing.jobs().size()
                    && Copperline.has(player, "village/noticeboard"), "opening the board did not list the jobs or record the visit");
            farmer.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "test_room")
    public static void aJobAcceptedAtTheBoardRunsThroughTheSpecialistsOwnCommission(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = village(helper, "BoardMason");
        var player = village.player();
        var floor = village.floor();
        var mason = resident(level, floor.north().above(), VillagerProfession.MASON);
        var farmer = resident(level, floor.north(2).east().above(), VillagerProfession.FARMER);
        helper.runAfterDelay(3, () -> {
            var menu = new VillageBoardMenu(7, player.getInventory(), village.board());
            player.containerMenu = menu;
            var ledger = VillageCommissions.ledger(player);
            helper.assertTrue(menu.clickMenuButton(player, VillageBoardMenu.ACCEPT + VillageBoard.ids().indexOf("watch_store")),
                "the board refused the Mason's open contract");
            helper.assertTrue(ledger.getCompound(VillageBoard.PENDING).getString("Job").equals("watch_store")
                    && ledger.getUUID("Contact").equals(mason.getUUID()) && !VillageIndustry.active(player)
                    && status(menu.snapshot, "watch_store") == VillageBoard.Status.ACCEPTED.ordinal(),
                "accepting at the board should make the Mason the contact and start nothing yet");

            // Speaking to someone else in between doesn't change who issues the job.
            ledger.putUUID("Contact", farmer.getUUID());
            helper.assertTrue(VillageBoard.start(player) == 1 && VillageIndustry.active(player) && !ledger.contains(VillageBoard.PENDING),
                "starting the plot did not open the Mason's own commission");
            var listing = VillageBoard.listing(player, village.board());
            var store = listing.find("watch_store");
            helper.assertTrue(store.status() == VillageBoard.Status.ACTIVE && store.progress().startsWith("Floor corner " + floor.toShortString()),
                "the active commission's progress was not shown: " + store.progress());
            var walk = listing.find("walk");
            helper.assertTrue(walk.status() == VillageBoard.Status.BUSY && !walk.notes().isEmpty()
                    && !VillageBoard.accept(player, village.board(), "walk"), "a second commission opened beside the active one");

            VillageIndustryGameTests.place(helper, VillageSchematics.get("watch_store"), floor, Rotation.NONE);
            var commands = level.getServer().getCommands();
            commands.performPrefixedCommand(player.createCommandSourceStack(), "coppermine village industry inspect");
            commands.performPrefixedCommand(player.createCommandSourceStack(), "coppermine village industry inspect");
            helper.assertTrue(player.totalExperience == 768 && player.getInventory().countItem(Items.LANTERN) == 12
                    && Copperline.has(player, "village_industry/watch_store"), "the board's job did not pay once through the Mason's claim");
            helper.assertTrue(VillageBoard.listing(player, village.board()).find("watch_store").status() == VillageBoard.Status.DONE,
                "the finished job was not marked done");
            mason.discard();
            farmer.discard();
            helper.succeed();
        });
    }

    private static Village footpath(GameTestHelper helper, String name) {
        var v = village(helper, name);
        resident(helper.getLevel(), v.floor.north().above(), VillagerProfession.FARMER);
        return v;
    }

    @GameTest(template = "test_room", batch = "construction_blueprints")
    public static void physicalPaperCanBeRecoveredButNeverDuplicated(GameTestHelper helper) {
        var v = footpath(helper, "PlanBearer");
        var p = v.player;
        var level = helper.getLevel();
        helper.runAfterDelay(3, () -> {
            var data = VillageCommissions.ledger(p);
            var ground = v.floor;
            level.setBlock(ground, Blocks.GRASS_BLOCK.defaultBlockState(), 3);
            helper.assertTrue(VillageBoard.accept(p, v.board, "walk"), "missing board offer");
            var ticket = data.getCompound(VillageBoard.PENDING);
            var paper = Blueprints.find(p, ticket);
            var original = paper.copy();
            helper.assertTrue(!paper.isEmpty() && !VillageBoard.accept(p, v.board, "walk")
                && !Blueprints.place(p, paper, ground.east(50), Direction.EAST)
                && !paper.isEmpty(), "duplicate acceptance or failed attempt consumed the only copy");
            helper.assertTrue(Blueprints.place(p, paper, ground, Direction.NORTH) && paper.isEmpty()
                && !Blueprints.place(p, original.copy(), ground, Direction.SOUTH)
                && level.getBlockState(ground).is(Blocks.GRASS_BLOCK), "placement changed terrain or opened two plots");
            level.setBlock(ground, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(ground.east(), Blocks.BIRCH_PLANKS.defaultBlockState(), 3);
            Copperline.data(p).put("VillageCommissions", data.copy());
            var restored = VillageCommissions.ledger(p);
            helper.assertTrue(Blueprints.ground(restored.getCompound(VillageCommissions.PROJECT)).equals(ground)
                && Blueprints.recover(p) == 1 && Blueprints.recover(p) == 0
                && ItemStack.matches(original, Blueprints.find(p, ticket))
                && level.isEmptyBlock(ground) && level.getBlockState(ground.east()).is(Blocks.BIRCH_PLANKS),
                "reloading moved the datum or recovery lost work or paper");
            helper.assertTrue(VillageBoard.cancel(p) == 1 && !Blueprints.place(p, original, ground, Direction.WEST)
                && restored.getCompound(Blueprints.LEARNED).isEmpty() && p.totalExperience == 0, "canceled paper remained valid or earned credit");
            helper.succeed();
        });
    }

    @GameTest(template = "test_room", batch = "construction_blueprints")
    public static void lostSheetExpiresAndPrintingIsPersonal(GameTestHelper helper) {
        var v = footpath(helper, "PlanPrinter");
        helper.runAfterDelay(3, () -> {
            var p = v.player;
            var data = VillageCommissions.ledger(p);
            helper.getLevel().setBlock(v.floor, Blocks.GRASS_BLOCK.defaultBlockState(), 3);
            helper.assertTrue(VillageBoard.accept(p, v.board, "walk"), "missing offer");
            var original = Blueprints.find(p, data.getCompound(VillageBoard.PENDING)).copyAndClear();
            helper.assertTrue(VillageBoard.accept(p, v.board, "walk")
                && !Blueprints.place(p, original, v.floor, Direction.SOUTH), "lost copy still starts a plot");
            var fresh = Blueprints.find(p, data.getCompound(VillageBoard.PENDING));
            var other = viewer(helper.getLevel(), "OtherBuilder");
            other.setPos(p.position());
            helper.assertTrue(!Blueprints.place(other, fresh, v.floor, Direction.SOUTH)
                && !fresh.isEmpty() && !VillageCommissions.ledger(other).contains(VillageCommissions.PROJECT),
                "another builder borrowed commission authority");
            var table = v.floor.east(2).above();
            helper.getLevel().setBlock(table, SurveyContent.TABLE.get().defaultBlockState(), 3);
            other.getInventory().add(new ItemStack(Items.PAPER));
            other.getInventory().add(new ItemStack(Items.INK_SAC));
            helper.assertTrue(!SchematicShelf.act(other, table, "print", "walk").startsWith("Personal blueprint")
                && other.getInventory().countItem(Items.PAPER) == 1 && other.getInventory().countItem(Items.INK_SAC) == 1,
                "unlearned designs must not print or spend supplies");
            helper.succeed();
        });
    }

    private static void pave(ServerLevel level, BlockPos ground, Direction direction, boolean stone) {
        for (var cell : VillageBlueprint.WALK.cells(ground.above(), direction)) {
            var block = switch (cell.symbol()) {
                case 'F' -> stone ? Blocks.COBBLESTONE : Blocks.BIRCH_PLANKS;
                case 'P' -> stone ? Blocks.COBBLESTONE_WALL : Blocks.SPRUCE_FENCE;
                case 'L' -> stone ? Blocks.SOUL_LANTERN : Blocks.LANTERN;
                default -> Blocks.AIR;
            };
            level.setBlock(cell.pos(), block.defaultBlockState(), 3);
        }
    }

    @GameTest(template = "test_room", batch = "construction_blueprints")
    public static void finishedWorkTeachesOnceAndPersonalCopiesAllowAlternatives(GameTestHelper helper) {
        var v = footpath(helper, "PlanBuilder");
        var level = helper.getLevel();
        var p = v.player;
        helper.runAfterDelay(3, () -> {
            var data = VillageCommissions.ledger(p);
            helper.assertTrue(VillageBoard.accept(p, v.board, "walk") && VillageBoard.start(p) == 1, "no active plan");
            var project = data.getCompound(VillageCommissions.PROJECT);
            pave(level, v.floor, Direction.SOUTH, true);
            var passage = v.floor.west(2).above();
            level.setBlock(passage, Blocks.STONE.defaultBlockState(), 3);
            Blueprints.refresh(p, project);
            helper.assertTrue(!project.getBoolean("Built"), "blocked passage passed");
            level.setBlock(passage.below(), Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(passage, Blocks.AIR.defaultBlockState(), 3);
            Blueprints.refresh(p, project);
            helper.assertTrue(!project.getBoolean("Built"), "removed floor still counted");
            level.setBlock(passage.below(), Blocks.COBBLESTONE.defaultBlockState(), 3);
            Blueprints.refresh(p, project);
            helper.assertTrue(project.getBoolean("Built") && !project.contains("OriginalSheet") && Blueprints.recover(p) == 0
                && data.getCompound(Blueprints.LEARNED).isEmpty(), "structure check skipped inspection or refunded paper");
            level.setBlock(passage, Blocks.STONE.defaultBlockState(), 3);
            Blueprints.refresh(p, project);
            helper.assertTrue(!project.getBoolean("Built") && Blueprints.recover(p) == 0, "repair failed to resume or duplicated paper");
            level.setBlock(passage, Blocks.AIR.defaultBlockState(), 3);
            Blueprints.refresh(p, project);
            var menu = new VillageBoardMenu(8, p.getInventory(), v.board);
            p.containerMenu = menu;
            menu.clickMenuButton(p, VillageBoardMenu.PLAN);
            level.getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack(), "coppermine village inspect");
            helper.assertTrue(!data.contains(VillageCommissions.PROJECT) && p.totalExperience == 384
                && data.getCompound(Blueprints.LEARNED).getBoolean("walk"), "inspection did not grant one payout and unlock");
            Blueprints.learn(p, "WALK", "Footpath lanterns");
            Copperline.data(p).put("VillageCommissions", data.copy());
            var restored = VillageCommissions.ledger(p);
            var table = v.floor.east(2).above();
            level.setBlock(table, SurveyContent.TABLE.get().defaultBlockState(), 3);
            helper.assertTrue(SchematicShelf.catalog(p).getList("Rows", 10).size() == 1
                && SchematicShelf.catalog(viewer(level, "Unrelated")).getList("Rows", 10).isEmpty(), "shared or duplicate unlock");
            p.getInventory().add(new ItemStack(Items.PAPER, 2));
            helper.assertTrue(!SchematicShelf.act(p, table, "print", "walk").startsWith("Personal blueprint")
                && p.getInventory().countItem(Items.PAPER) == 2, "printed without ink");
            p.getInventory().add(new ItemStack(Items.INK_SAC, 2));
            var target = v.floor.east(3);
            level.setBlock(target, Blocks.GRASS_BLOCK.defaultBlockState(), 3);
            for (int i = 0; i < 2; i++) {
                helper.assertTrue(SchematicShelf.act(p, table, "print", "walk").startsWith("Personal blueprint")
                    && p.getInventory().countItem(Items.PAPER) == 1 - i && p.getInventory().countItem(Items.INK_SAC) == 1 - i,
                    "printing failed or charged incorrectly");
                if (i == 1) break;
                var sheet = p.getInventory().items.stream().filter(s -> s.is(VillageBoardContent.BLUEPRINT.get())).findFirst().orElseThrow();
                helper.assertTrue(Blueprints.place(p, sheet, target, Direction.NORTH), "personal placement failed");
                pave(level, target, Direction.NORTH, false);
                Blueprints.refresh(p, restored.getCompound(Blueprints.PERSONAL));
                helper.assertTrue(!Blueprints.occupied(restored) && restored.getCompound(Blueprints.ISSUED).isEmpty()
                    && p.totalExperience == 384 && p.getInventory().countItem(VillageBoardContent.BLUEPRINT.get()) == 0,
                    "personal build denied alternatives or granted credit");
            }
            helper.succeed();
        });
    }

    @GameTest(template = "test_room", batch = "construction_blueprints")
    public static void surveyedRoadKeepsItsBuriedBaseAndAirAboveTheClickedDatum(GameTestHelper helper) {
        var v = village(helper, "SurveyBuilder");
        var p = v.player;
        var level = helper.getLevel();
        var source = v.floor.south(4);
        var target = v.floor;
        var table = source.north(2).above();
        level.setBlock(source.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(source, Blocks.STONE_BRICKS.defaultBlockState(), 3);
        level.setBlock(source.above(), Blocks.AIR.defaultBlockState(), 3);
        SurveyContent.frame(level, BoundingBox.fromCorners(source.below(), source.above()), source.getY() + 1, "road");
        SurveyContent.table(level, table, source.north().west().above());
        var data = VillageCommissions.ledger(p);
        var message = SurveyContent.act(p, table, "archive", "", 0, 0, false);
        helper.assertTrue(message.startsWith("Survey saved"), "could not archive road: " + message);
        var design = data.getCompound(SchematicShelf.SURVEYS).getCompound("coppermine:road");
        var road = ConstructionPlan.read(level, design);
        var datum = new BlockPos(40, 64, 12);
        for (var dir : Direction.Plane.HORIZONTAL) {
            var heights = road.oriented(dir).stream().map(c -> datum.offset(c.offset()).getY()).sorted().toList();
            helper.assertTrue(heights.equals(java.util.List.of(63, 64, 65)), "rotation shifted height: " + heights);
        }
        p.getInventory().add(new ItemStack(Items.PAPER));
        p.getInventory().add(new ItemStack(Items.INK_SAC));
        helper.assertTrue(SurveyContent.act(p, table, "print", "coppermine:road", 0, 0, false).startsWith("Personal blueprint"),
            "could not print survey");
        level.setBlock(source, Blocks.GOLD_BLOCK.defaultBlockState(), 3);
        SchematicShelf.save(p, table);
        level.setBlock(target.below(), Blocks.DIRT.defaultBlockState(), 3);
        level.setBlock(target, Blocks.GRASS_BLOCK.defaultBlockState(), 3);
        level.setBlock(target.east(), Blocks.DIAMOND_BLOCK.defaultBlockState(), 3);
        var paper = p.getInventory().items.stream().filter(s -> s.is(VillageBoardContent.BLUEPRINT.get())).findFirst().orElseThrow();
        var serial = Blueprints.copy(paper, p.getUUID());
        helper.assertTrue(Blueprints.place(p, paper, target, Direction.WEST) && level.getBlockState(target).is(Blocks.GRASS_BLOCK),
            "placing a personal blueprint changed terrain");
        level.setBlock(target, Blocks.AIR.defaultBlockState(), 3);
        helper.assertTrue(Blueprints.recover(p) == 1 && !data.contains(Blueprints.PERSONAL), "survey recovery failed");
        var replacement = Blueprints.find(p, data.getCompound(Blueprints.ISSUED).getCompound(serial.toString()));
        helper.assertTrue(!Blueprints.place(p, replacement, target, Direction.EAST) && !replacement.isEmpty(),
            "air was a valid corner or cost the print");
        level.setBlock(target, Blocks.GRASS_BLOCK.defaultBlockState(), 3);
        helper.assertTrue(Blueprints.place(p, replacement, target, Direction.EAST), "lost survey on recovery");
        var plot = data.getCompound(Blueprints.PERSONAL);
        level.setBlock(target, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(target.above(), Blocks.STONE_BRICKS.defaultBlockState(), 3);
        Blueprints.refresh(p, plot);
        helper.assertTrue(Blueprints.ground(plot).equals(target) && data.contains(Blueprints.PERSONAL), "road on top passed");
        level.setBlock(target, Blocks.STONE_BRICKS.defaultBlockState(), 3);
        level.setBlock(target.below(), Blocks.STONE.defaultBlockState(), 3);
        Blueprints.refresh(p, plot);
        helper.assertTrue(data.contains(Blueprints.PERSONAL), "ignored clearance");
        level.setBlock(target.above(), Blocks.AIR.defaultBlockState(), 3);
        Blueprints.refresh(p, plot);
        helper.assertTrue(!Blueprints.occupied(data) && level.getBlockState(target.east()).is(Blocks.DIAMOND_BLOCK)
            && data.getCompound(Blueprints.LEARNED).isEmpty() && p.totalExperience == 0, "survey changed after re-edit, affected neighbors or paid");
        helper.succeed();
    }

    @GameTest(template = "test_room", batch = "construction_blueprints")
    public static void projectionsUseTheOriginalOrientedCommissionRules(GameTestHelper helper) {
        for (var dir : Direction.Plane.HORIZONTAL) {
            for (var plan : VillageBlueprint.values()) {
                var cells = ConstructionPlan.preset(plan.name(), false, false).oriented(dir);
                var actual = plan.cells(BlockPos.ZERO.above(), dir);
                helper.assertTrue(actual.size() == cells.size(), "wrong public works count");
                for (int i = 0; i < cells.size(); i++)
                    helper.assertTrue(cells.get(i).offset().equals(actual.get(i).pos()) && cells.get(i).symbol() == actual.get(i).symbol(),
                        "wrong ground or symbol for " + plan + " " + dir);
            }
            for (var contract : VillageIndustry.CONTRACTS) {
                var plan = contract.plan();
                var cells = ConstructionPlan.preset(contract.key(), false, false).oriented(dir);
                var rotation = VillageSchematics.rotation(dir);
                helper.assertTrue(cells.size() == plan.cells().size(), "wrong industrial count");
                for (int i = 0; i < cells.size(); i++) {
                    var original = plan.cells().get(i);
                    helper.assertTrue(cells.get(i).offset().equals(VillageSchematics.at(BlockPos.ZERO, original.offset(), rotation))
                        && cells.get(i).sample().equals(original.state().rotate(rotation))
                        && cells.get(i).properties().equals(original.properties().keySet()), "wrong industrial projection " + contract.key());
                }
            }
        }
        helper.succeed();
    }
}
