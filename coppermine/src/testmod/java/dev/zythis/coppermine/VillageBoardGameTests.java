package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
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
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The village noticeboard (#258) reads the commissions' own records and accepts through their own paths. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class VillageBoardGameTests {
    /** A bell, a noticeboard beside it and a player standing on the plot floor, facing south. */
    record Village(ServerPlayer player, BlockPos floor, BlockPos board, List<String> chat) {}

    /** A test player has no network channel for the open-screen payload, so its menu is built in place. */
    static ServerPlayer viewer(ServerLevel level, String name) {
        return viewer(level, name, ignored -> {});
    }

    static ServerPlayer viewer(ServerLevel level, String name, Consumer<String> chat) {
        var profile = new GameProfile(UUID.randomUUID(), name);
        var player = new ServerPlayer(level.getServer(), level, profile, ClientInformation.createDefault()) {
            @Override public void sendSystemMessage(Component message) {
                chat.accept(message.getString());
                super.sendSystemMessage(message);
            }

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
        return village(helper, name, new BlockPos(0, 3, 0));
    }

    static Village village(GameTestHelper helper, String name, BlockPos at) {
        var level = helper.getLevel();
        var floor = helper.absolutePos(at);
        var chat = new ArrayList<String>();
        var player = viewer(level, name, chat::add);
        player.setPos(floor.getX() + .5, floor.getY() + 1, floor.getZ() + .5);
        player.setYRot(0);
        var bell = floor.north(3).above();
        level.setBlock(bell.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(bell, Blocks.BELL.defaultBlockState(), 3);
        var board = floor.north(3).west(2).above();
        level.setBlock(board, VillageBoardContent.BOARD.get().defaultBlockState(), 3);
        return new Village(player, floor, board, chat);
    }

    static Villager resident(ServerLevel level, BlockPos at, VillagerProfession job) {
        var villager = EntityType.VILLAGER.create(level);
        villager.moveTo(at.getX() + .5, at.getY(), at.getZ() + .5, 0, 0);
        villager.setNoAi(true);
        villager.setVillagerData(villager.getVillagerData().setProfession(job));
        level.addFreshEntity(villager);
        return villager;
    }

    static boolean press(VillageBoardMenu menu, ServerPlayer player, int button) {
        var session = menu.commissions;
        session.refresh(player);
        return session.available(button) && session.act(player, button,
            session.snapshot().getCompound("Buttons").getUUID(Integer.toString(button)));
    }

    private static CompoundTag notice(CompoundTag snapshot, String id) {
        var jobs = snapshot.getList("Jobs", Tag.TAG_COMPOUND);
        for (int i = 0; i < jobs.size(); i++) if (jobs.getCompound(i).getString("Id").equals(id)) return jobs.getCompound(i);
        throw new AssertionError("Missing notice " + id);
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
                    && menu.commissions.snapshot().getList("Jobs", Tag.TAG_COMPOUND).size() == listing.jobs().size()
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
            helper.assertTrue(press(menu, player, VillageBoardMenu.ACCEPT + VillageBoard.ids().indexOf("watch_store")),
                "the board refused the Mason's open contract");
            helper.assertTrue(ledger.getCompound(VillageBoard.PENDING).getString("Job").equals("watch_store")
                    && ledger.getUUID("Contact").equals(mason.getUUID()) && !VillageIndustry.active(player)
                    && notice(menu.commissions.snapshot(), "watch_store").getInt("Status") == VillageBoard.Status.ACCEPTED.ordinal()
                    && notice(menu.commissions.snapshot(), "watch_store").getString("Placement").contains("Mason"),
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
            helper.assertTrue(walk.status() == VillageBoard.Status.AVAILABLE && walk.notes().isEmpty()
                    && !VillageBoard.accept(player, village.board(), "watch_store"), "wrong job blocked or duplicate store issued");

            VillageIndustryGameTests.place(helper, VillageSchematics.get("watch_store"), floor, Rotation.NONE);
            var project = ledger.getCompound(VillageIndustry.ACTIVE);
            Blueprints.refresh(player, project);
            String claim = "[Inspect and claim industrial work]";
            String progress = VillageBoard.listing(player, village.board()).find("watch_store").progress();
            helper.assertTrue(village.chat.stream().anyMatch(s -> s.contains("Structure complete") && s.contains(claim)
                    && s.contains("empty main hand") && s.contains("crouch-use the original Mason"))
                    && progress.contains(claim) && progress.contains("Commissions") && !progress.contains("any adult resident"),
                "specialist completion lost the original inspector or board condition: " + progress);
            // The Mason is still here when the builder checks the plan from another dimension.
            player.setServerLevel(level.getServer().getLevel(Level.NETHER));
            level.getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(), "coppermine village industry plan");
            player.setServerLevel(level);
            String away = village.chat.getLast();
            helper.assertTrue(level.getEntity(mason.getUUID()) == mason && away.contains("Return to the village in minecraft:overworld")
                    && away.contains("original Mason") && away.contains("If they died or aren't loaded, use another Mason")
                    && away.contains(claim), "remote plan guessed who is present at the village: " + away);
            ledger.putUUID("Contact", farmer.getUUID());
            var commands = level.getServer().getCommands();
            commands.performPrefixedCommand(player.createCommandSourceStack(), "coppermine village industry inspect");
            helper.assertTrue(player.totalExperience == 0 && village.chat.getLast().contains("Mason")
                    && village.chat.getLast().contains("noticeboard"), "wrong specialist did not explain how to return");
            helper.assertTrue(press(menu, player, VillageBoardMenu.INSPECT) && ledger.getUUID("Contact").equals(farmer.getUUID())
                    && ledger.getCompound("Trust").getInt(mason.getStringUUID()) == 48,
                "the board must inspect through the original Mason without switching conversation contacts");
            ledger.putUUID("Contact", mason.getUUID());
            commands.performPrefixedCommand(player.createCommandSourceStack(), "coppermine village industry inspect");
            commands.performPrefixedCommand(player.createCommandSourceStack(), "coppermine village industry inspect");
            helper.assertTrue(player.totalExperience == 768 && player.getInventory().countItem(Items.LANTERN) == 12
                    && Copperline.has(player, "village_industry/watch_store"), "the board's job did not pay once through the Mason's claim");
            helper.assertTrue(VillageBoard.listing(player, village.board()).find("watch_store").status() == VillageBoard.Status.DONE,
                "the finished job was not marked done");
            mason.discard();
            helper.assertTrue(VillageCommissions.inspectionHint(project).contains("another Mason in that village"),
                "missing specialist still sent the player to the original giver");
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
            helper.assertTrue(Blueprints.ground(restored.getCompound(VillageCommissions.PROJECT)).equals(ground),
                "reloading moved the datum");

            var menu = new VillageBoardMenu(7, p.getInventory(), v.board);
            p.containerMenu = menu;
            var inventory = p.getInventory();
            for (int i = 0; i < inventory.items.size(); i++) inventory.setItem(i, new ItemStack(Items.STICK));
            var wire = new InventorySyncGameTests.Wire();
            p.inventoryMenu.setSynchronizer(wire);
            wire.reset();
            helper.assertTrue(!press(menu, p, VillageBoardMenu.PLAN) && wire.total() == 0
                && restored.getCompound(VillageCommissions.PROJECT).contains("OriginalSheet")
                && inventory.countItem(original.getItem()) == 0, "full inventory lost or returned the anchored sheet");

            inventory.setItem(9, ItemStack.EMPTY); // Only a backpack slot is free.
            helper.assertTrue(press(menu, p, VillageBoardMenu.PLAN) && p.containerMenu == menu
                && wire.contents == 1 && wire.total() == 1 && ItemStack.matches(original, inventory.getItem(9))
                && notice(menu.commissions.snapshot(), "walk").getInt("Status") == VillageBoard.Status.ACCEPTED.ordinal(),
                "Recover did not refresh the inventory and accepted notice together");
            inventory.setItem(10, ItemStack.EMPTY); // Leave room so a stale request cannot hide behind the full check.
            wire.reset();
            helper.assertTrue(!press(menu, p, VillageBoardMenu.PLAN) && wire.total() == 0
                && Blueprints.recover(p) == 0 && inventory.countItem(original.getItem()) == 1
                && level.getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(3),
                    drop -> ItemStack.matches(original, drop.getItem())).isEmpty()
                && ItemStack.matches(original, Blueprints.find(p, ticket))
                && level.isEmptyBlock(ground) && level.getBlockState(ground.east()).is(Blocks.BIRCH_PLANKS),
                "stale recovery changed the paper or work");
            helper.assertTrue(VillageBoard.cancel(p) == 1 && !Blueprints.place(p, original, ground, Direction.WEST)
                && restored.getCompound(Blueprints.LEARNED).isEmpty() && p.totalExperience == 0, "canceled paper remained valid or earned credit");
            helper.succeed();
        });
    }

    // Adjacent small rooms can put this bell exactly between two registered village centers.
    @GameTest(template = "works_lot", batch = "construction_blueprints")
    public static void lostSheetExpiresAndPrintingIsPersonal(GameTestHelper helper) {
        var v = workshopVillage(helper, "PlanPrinter");
        helper.runAfterDelay(3, () -> {
            var p = v.player;
            var data = VillageCommissions.ledger(p);
            helper.getLevel().setBlock(v.floor, Blocks.GRASS_BLOCK.defaultBlockState(), 3);
            helper.assertTrue(VillageBoard.accept(p, v.board, "walk"), "missing offer");
            var pending = data.getCompound(VillageBoard.PENDING);
            var requester = pending.getUUID("Requester");
            var farmer = (Villager) helper.getLevel().getEntity(requester);
            var mason = resident(helper.getLevel(), v.board.east(), VillagerProfession.MASON);
            data.putUUID("Contact", mason.getUUID()); // Spoke to a nearer resident after accepting.
            var accepted = notice(VillageBoard.snapshot(p, v.board), "walk");
            helper.assertTrue(accepted.getString("Placement").contains(farmer.getName().getString()) && !accepted.contains("Contact")
                    && data.getUUID("Contact").equals(mason.getUUID()) && pending.getUUID("Requester").equals(requester),
                "the notice must distinguish placement from the current contact without switching either");

            pending.putUUID("Requester", UUID.randomUUID()); // Not among the board's residents.
            var unavailable = notice(VillageBoard.snapshot(p, v.board), "walk");
            helper.assertTrue(unavailable.getString("Placement").contains("unavailable") && !unavailable.contains("Contact"),
                "an unavailable requester must not send the builder to a replacement issuer");
            pending.remove("Requester");
            helper.assertTrue(unavailable.equals(notice(VillageBoard.snapshot(p, v.board), "walk")),
                "a missing requester id needs the same fallback");
            pending.putUUID("Requester", requester);
            var original = Blueprints.find(p, pending).copyAndClear();
            helper.assertTrue(VillageBoard.accept(p, v.board, "walk"), "board refused to replace the lost sheet");
            var reissued = notice(VillageBoard.snapshot(p, v.board), "walk").getString("Placement");
            helper.assertTrue(data.getCompound(VillageBoard.PENDING).getUUID("Requester").equals(mason.getUUID())
                    && reissued.contains(mason.getName().getString()) && reissued.contains("1 block from this board"),
                "Replace lost must still use the nearer issuer and show the new sheet's requester");
            helper.assertFalse(Blueprints.place(p, original, v.floor, Direction.SOUTH), "lost copy still starts a plot");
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

    static void pave(ServerLevel level, BlockPos ground, Direction direction, boolean stone) {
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
            String route = "crouch-use any adult resident of the same village";
            String claim = "[Inspect and claim]";
            helper.assertTrue(v.chat.stream().anyMatch(s -> s.contains("Structure complete") && s.contains(route)
                    && s.contains("empty main hand") && s.contains(claim)), "public completion sent player to the requester");
            level.getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack(), "coppermine village plan");
            String progress = VillageBoard.listing(p, v.board).find("walk").progress();
            helper.assertTrue(v.chat.getLast().contains(route) && !v.chat.getLast().contains("Follow the guide")
                    && progress.contains(route) && progress.contains(claim) && progress.contains("Commissions")
                    && !progress.contains("8 blocks"), "built commission lost its return route: " + progress);
            level.setBlock(passage, Blocks.STONE.defaultBlockState(), 3);
            Blueprints.refresh(p, project);
            helper.assertTrue(!project.getBoolean("Built") && Blueprints.recover(p) == 0, "repair failed to resume or duplicated paper");
            level.setBlock(passage, Blocks.AIR.defaultBlockState(), 3);
            Blueprints.refresh(p, project);
            var menu = new VillageBoardMenu(8, p.getInventory(), v.board);
            p.containerMenu = menu;
            press(menu, p, VillageBoardMenu.INSPECT);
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
                v.chat.clear();
                Blueprints.refresh(p, restored.getCompound(Blueprints.PERSONAL));
                helper.assertTrue(v.chat.size() == 1 && v.chat.getFirst().endsWith("Personal build complete."),
                    "personal build advertised a village claim");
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

    @GameTest(template = "test_room", batch = "starter_workshops")
    public static void starterWorkshopsTurnWithTheirDrivesAndReserveOnlyTheirLots(GameTestHelper helper) {
        var level = helper.getLevel();
        var ground = helper.absolutePos(new BlockPos(4, 3, 4));
        for (var plan : VillageBlueprint.values()) {
            if (!plan.workshop()) continue;
            for (var facing : Direction.Plane.HORIZONTAL) {
                var cells = plan.cells(ground.above(), facing);
                var guide = ConstructionPlan.preset(plan.name(), false, false).oriented(facing);
                var lot = WorkshopLot.of(plan, ground, facing);
                var area = lot.bounds();
                int width = plan == VillageBlueprint.WASH_HOUSE || plan == VillageBlueprint.BLAST_HOUSE ? 5 : 4;
                var shelter = net.minecraft.world.level.levelgen.structure.BoundingBox.fromCorners(ground, lot.local(width - 1, 4, 3));
                helper.assertTrue(area.getXSpan() == 9 && area.getZSpan() == 9
                    && area.getYSpan() == (plan == VillageBlueprint.MILL_HOUSE ? 16 : 9)
                    && area.isInside(lot.local(-2, 0, 0)) && area.isInside(lot.local(6, lot.height() - 1, 8))
                    && !area.isInside(lot.local(7, 0, 0)) && !area.isInside(lot.local(0, 0, 9))
                    && VillageSchematics.at(lot.industrialOrigin(), new BlockPos(4, 0, 0), VillageSchematics.rotation(facing))
                        .equals(lot.local(2, 0, 0)), "reservation or street entrance drifted for " + plan);
                var right = facing.getClockWise();
                helper.assertTrue(area.intersects(WorkshopLot.of(plan, ground.relative(right, 8), facing).bounds())
                    && !area.intersects(WorkshopLot.of(plan, ground.relative(right, 9), facing).bounds()),
                    "side-by-side placement boundary changed for " + plan + " " + facing);
                var targets = switch (plan) {
                    case MILL_HOUSE -> java.util.List.of("ore_mill", "wash_mill", "ore_crusher", "wash_crusher");
                    case PRESS_HOUSE -> java.util.List.of("press_shed");
                    case MIX_HOUSE -> java.util.List.of("mixer_shed");
                    case SAWMILL, WASH_HOUSE, BLAST_HOUSE -> java.util.List.<String>of();
                    default -> throw new AssertionError(plan);
                };
                for (String target : targets) {
                    var size = VillageSchematics.get(target).size();
                    var far = VillageSchematics.at(lot.industrialOrigin(), size.offset(-1, -1, -1), VillageSchematics.rotation(facing));
                    helper.assertTrue(area.isInside(lot.industrialOrigin()) && area.isInside(far)
                        && size.getX() / 2 == 4, target + " no longer fits the starter lot or entrance on " + facing);
                }
                for (int i = 0; i < cells.size(); i++) {
                    var cell = cells.get(i);
                    var state = cell.sample(false);
                    helper.assertTrue(ground.offset(guide.get(i).offset()).equals(cell.pos()) && guide.get(i).sample().equals(state)
                        && area.isInside(cell.pos()) && shelter.isInside(cell.pos()), "incorrect workshop guide for " + plan);
                    if (cell.symbol() == 'X' || cell.symbol() == 'K') {
                        var face = state.getValue(BlockStateProperties.FACING);
                        var shaft = cell.pos().relative(face.getOpposite());
                        helper.assertTrue(lot.drive(plan).equals(cell.pos()), "wrong recorded coupling");
                        char expected = switch (plan) {
                            case MILL_HOUSE -> 'M';
                            case PRESS_HOUSE -> 'H';
                            case MIX_HOUSE -> 'G';
                            case SAWMILL -> 'S';
                            case WASH_HOUSE, BLAST_HOUSE -> 'N';
                            default -> throw new AssertionError(plan);
                        };
                        helper.assertTrue(cells.stream().anyMatch(c -> c.pos().equals(shaft) && c.symbol() == expected),
                            "crank does not reach the drive for " + plan + " " + facing);
                    }
                }
            }
        }
        helper.succeed();
    }

    /** Keep the lots, bell, overlap probes and both builders inside the 24×18×28 works_lot. */
    private static Village workshopVillage(GameTestHelper helper, String name) {
        var v = village(helper, name, new BlockPos(12, 1, 6));
        var level = helper.getLevel();
        level.setBlock(v.floor.north(), Blocks.STONE.defaultBlockState(), 3);
        resident(level, v.floor.north().above(), VillagerProfession.FARMER);
        return v;
    }

    @GameTest(template = "works_lot", batch = "starter_workshops")
    public static void aDrivablePressLeavesTheExpansionSpaceUntouchedAndBlocksOtherCommissions(GameTestHelper helper) {
        var v = workshopVillage(helper, "FirstPress");
        var p = v.player;
        var level = helper.getLevel();
        helper.runAfterDelay(3, () -> {
            var offer = VillageBoard.listing(p, v.board);
            for (String id : java.util.List.of("mill_house", "press_house", "mix_house", "sawmill", "wash_house", "blast_house"))
                helper.assertTrue(offer.find(id).status() == VillageBoard.Status.AVAILABLE && offer.find(id).tier() == 1,
                    "a starter workshop needed specialist progression");
            var future = v.floor.west(6).south(6).above();
            level.setBlock(future, Blocks.GOLD_BLOCK.defaultBlockState(), 3);
            level.setBlock(v.floor, Blocks.DIRT.defaultBlockState(), 3);
            helper.assertTrue(VillageBoard.accept(p, v.board, "press_house") && VillageBoard.start(p) == 1, "could not anchor press");
            var ledger = VillageCommissions.ledger(p);
            var project = ledger.getCompound(VillageCommissions.PROJECT);
            var cells = VillageBlueprint.PRESS_HOUSE.cells(v.floor.above(), Direction.SOUTH);
            var press = v.floor.west().south(2).above(3);
            for (var c : cells) if (c.symbol() != 'X') level.setBlock(c.pos(), c.sample(false), 3);
            for (var c : cells) if (c.symbol() == 'X') level.setBlock(c.pos(), c.sample(false), 3);
            var correct = level.getBlockState(press);
            level.setBlock(press, correct.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH), 3);
            Blueprints.refresh(p, project);
            helper.assertTrue(!project.getBoolean("Built"), "a disconnected crank passed");
            level.setBlock(press, correct, 3);
            for (var c : cells) if (c.symbol() == 'X') level.setBlock(c.pos(), c.sample(false), 3);
            Blueprints.refresh(p, project);
            helper.assertTrue(project.getBoolean("Built"), "complete workshop still missing " + cells.stream()
                .filter(c -> !VillageBlueprint.matches(level, c)).toList());
            level.getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack(), "coppermine village inspect");
            var registry = VillageCommissions.Villages.in(level);
            var lot = registry.workshop(project.getCompound(Blueprints.PAPER).getUUID("BuildingId"));
            helper.assertTrue(!ledger.contains(VillageCommissions.PROJECT) && p.totalExperience == 512
                && ledger.getCompound(Blueprints.LEARNED).getBoolean("press_house"), "failed press payment or learning " + ledger);
            helper.assertTrue(v.chat.stream().anyMatch(line -> line.contains("Tier I complete") && line.contains("Tier II")
                && line.contains("Water power") && line.contains("Mechanical Press") && line.contains("Omni-Tool")
                && line.contains("512 XP")), "missing upgrade instructions or reward receipt " + v.chat);
            helper.assertTrue(lot.getInt("Stage") == 1 && lot.getLong("Ground") == v.floor.asLong()
                && lot.getString("Facing").equals("south") && lot.getUUID("Builder").equals(p.getUUID()),
                "lost press identity or stage " + lot + " at " + v.floor);
            helper.assertTrue(registry.overlaps(java.util.Set.of(future.asLong())), "future wing unreserved " + lot);
            helper.assertTrue(!registry.overlaps(java.util.Set.of(v.floor.west(7).asLong()))
                && !registry.overlaps(java.util.Set.of(v.floor.west(9).asLong())), "unexpected claim west " + lot);
            helper.assertTrue(level.getBlockState(future).is(Blocks.GOLD_BLOCK), "future wing was edited");
            helper.assertTrue(VillageBoard.accept(p, v.board, "mill_house"), "second workshop missing");
            p.setPos(v.floor.getX() - 5.5, v.floor.getY() + 1, v.floor.getZ() + .5);
            helper.assertTrue(VillageBoard.start(p) == 0 && !Blueprints.find(p, ledger.getCompound(VillageBoard.PENDING)).isEmpty(),
                "a second workshop occupied the future wings");
            helper.succeed();
        });
    }

    @GameTest(template = "test_room", batch = "starter_workshops")
    public static void meetingBoardNeedsABellAndAnAccessibleSafeSiteInsideTheGenerationClip(GameTestHelper helper) {
        var level = helper.getLevel();
        var base = helper.absolutePos(new BlockPos(2, 3, 2));
        var square = BoundingBox.fromCorners(base, base.offset(7, 4, 7));
        var bell = base.offset(3, 1, 3);
        for (var pos : BlockPos.betweenClosed(base, base.offset(7, 4, 7)))
            level.setBlock(pos, (pos.getY() == base.getY() ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 3);
        helper.assertTrue(!VillageBoards.furnishSquare(level, square, square), "furnished a bell-less structure");
        level.setBlock(bell, Blocks.BELL.defaultBlockState(), 3);
        var small = BoundingBox.fromCorners(bell.below(), bell.above());
        helper.assertTrue(!VillageBoards.furnishSquare(level, square, small), "crossed the generation clip");
        var chest = base.offset(1, 1, 1);
        level.setBlock(chest, Blocks.CHEST.defaultBlockState(), 3);
        helper.assertTrue(VillageBoards.furnishSquare(level, square, square)
            && !VillageBoards.furnishSquare(level, square, square) && level.getBlockState(chest).is(Blocks.CHEST)
            && level.getBlockState(bell).is(Blocks.BELL), "overwrote the square or issued duplicate boards");
        var board = BlockPos.betweenClosedStream(base, base.offset(7, 4, 7))
            .filter(at -> level.getBlockState(at).is(VillageBoardContent.BOARD.get())).findFirst().orElseThrow().immutable();
        var front = board.relative(level.getBlockState(board).getValue(BlockStateProperties.HORIZONTAL_FACING));
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(level.isEmptyBlock(front) && level.isEmptyBlock(front.above())
                && !VillageCommissions.settlementAt(level, board).isEmpty(), "board is inaccessible or has no village");
            helper.succeed();
        });
    }

    @GameTest(template = "works_lot", batch = "starter_workshops")
    public static void adjacentPersonalMillsKeepTheirOwnRecoveryIdentityAndBothIndustrialBranchesFit(GameTestHelper helper) {
        var v = workshopVillage(helper, "TwoMills");
        var p = v.player;
        var level = helper.getLevel();
        var table = v.floor.north(2).east(2).above();
        level.setBlock(table, SurveyContent.TABLE.get().defaultBlockState(), 3);
        var registry = VillageCommissions.Villages.in(level);
        var ledger = VillageCommissions.ledger(p);
        var neighbor = viewer(level, "AnotherMiller");
        neighbor.setPos(p.getX(), p.getY(), p.getZ());
        Blueprints.learn(neighbor, "MILL_HOUSE", "Milling House");
        neighbor.getInventory().add(new ItemStack(Items.PAPER));
        neighbor.getInventory().add(new ItemStack(Items.INK_SAC));
        Blueprints.learn(p, "MILL_HOUSE", "Milling House");
        p.getInventory().add(new ItemStack(Items.PAPER, 2));
        p.getInventory().add(new ItemStack(Items.INK_SAC, 2));
        helper.runAfterDelay(3, () -> {
            var ids = new UUID[2];
            var family = VillageBlueprint.MILL_HOUSE;
            level.setBlock(v.floor, Blocks.DIRT.defaultBlockState(), 3);
            level.setBlock(v.floor.above(12), Blocks.STONE.defaultBlockState(), 3);
            helper.assertTrue(SchematicShelf.act(neighbor, table, "print", "mill_house").startsWith("Personal blueprint"),
                "neighbor could not print");
            var otherSheet = neighbor.getInventory().items.stream().filter(s -> s.is(VillageBoardContent.BLUEPRINT.get())).findFirst().orElseThrow();
            helper.assertTrue(Blueprints.place(neighbor, otherSheet, v.floor, Direction.SOUTH), "neighbor could not anchor");
            var other = VillageCommissions.ledger(neighbor).getCompound(Blueprints.PERSONAL);
            var competing = other.getCompound(Blueprints.PAPER);
            for (int i = 0; i < 2; i++) {
                p.setPos(v.floor.getX() + .5, v.floor.getY() + 1, v.floor.getZ() + .5);
                helper.assertTrue(SchematicShelf.act(p, table, "print", "mill_house").startsWith("Personal blueprint"),
                    "could not print another mill");
                var sheet = p.getInventory().items.stream().filter(s -> s.is(VillageBoardContent.BLUEPRINT.get())).findFirst().orElseThrow();
                var ground = v.floor.east(i * 9);
                level.setBlock(ground, Blocks.DIRT.defaultBlockState(), 3);
                if (i == 1) helper.assertTrue(!Blueprints.place(p, sheet, v.floor, Direction.SOUTH) && !sheet.isEmpty(),
                    "a duplicate personal copy could claim the first building");
                p.setPos(ground.getX() + .5, ground.getY() + 1, ground.getZ() + .5);
                helper.assertTrue(Blueprints.place(p, sheet, ground, Direction.SOUTH), "adjacent footprint blocked");
                var ticket = ledger.getCompound(Blueprints.PERSONAL).getCompound(Blueprints.PAPER);
                ids[i] = ticket.getUUID("BuildingId");
                helper.assertTrue(Blueprints.recover(p) == 1 && registry.workshop(ids[i]).isEmpty()
                    && Blueprints.place(p, Blueprints.find(p, ticket), ground, Direction.SOUTH), "recovery left a claim");
                var project = ledger.getCompound(Blueprints.PERSONAL);
                helper.assertTrue(WorkshopLot.floorMill(ticket), "personal copy lost its floor drawing");
                var cells = family.cells(ground.above(), Direction.SOUTH, true);
                for (var c : cells) if (c.symbol() != 'Y') level.setBlock(c.pos(), c.sample(false), 3);
                for (var c : cells) if (c.symbol() == 'Y') level.setBlock(c.pos(), c.sample(false), 3);
                Blueprints.refresh(p, project);
                helper.assertTrue(!Blueprints.occupied(ledger) && registry.workshop(ids[i]).getLong("Ground") == ground.asLong()
                    && p.totalExperience == 0 && !ledger.contains("Paid"), "identity or personal reward boundary changed");
            }
            Blueprints.refresh(neighbor, other);
            helper.assertTrue(other.getBoolean("Conflict") && Blueprints.recover(neighbor) == 1
                && !Blueprints.find(neighbor, competing).isEmpty() && registry.workshop(competing.getUUID("BuildingId")).isEmpty(),
                "competing completion stole a claim or consumed the losing sheet");
            helper.assertTrue(level.getBlockState(v.floor.above(12)).is(Blocks.STONE)
                && registry.overlaps(java.util.Set.of(v.floor.above(15).asLong()))
                && !registry.overlaps(java.util.Set.of(v.floor.above(16).asLong())), "ceiling removed or reserved height changed");
            var saved = VillageCommissions.Villages.load(registry.save(new CompoundTag(), level.registryAccess()),
                level.registryAccess());
            var first = saved.workshop(ids[0]);
            var second = saved.workshop(ids[1]);
            helper.assertTrue(!ids[0].equals(ids[1]) && !first.getString("Village").isEmpty()
                && first.getString("Village").equals(second.getString("Village"))
                && WorkshopLot.floorMill(first) && WorkshopLot.floorMill(second)
                && second.getLong("Drive") == v.floor.east(8).south(3).above(2).asLong(), "lost mill records across reload");
            var origin = BlockPos.of(first.getLong("IndustrialOrigin"));
            for (var name : java.util.List.of("ore_mill", "wash_mill", "ore_crusher", "wash_crusher")) {
                for (var cell : VillageSchematics.get(name).cells()) {
                    var pos = java.util.Set.of(VillageSchematics.at(origin, cell.offset(), Rotation.NONE).asLong());
                    helper.assertTrue(WorkshopLot.intersects(first, pos) && !WorkshopLot.intersects(second, pos),
                        name + " spills into a neighboring lot");
                }
            }
            // Model a branch choice only on the detached save. No in-game upgrade or production credit.
            first.putString("Branch", "crushing");
            first.putInt("Stage", 4);
            helper.assertTrue(second.getInt("Stage") == 1 && second.getString("Branch").equals("manual")
                && registry.workshop(ids[0]).getInt("Stage") == 1, "branch leaked into a sibling or live world");
            helper.succeed();
        });
    }

    @GameTest(template = "works_lot", batch = "mill_upgrade")
    public static void replacingAnOldMillPaperKeepsTheRaisedDrawing(GameTestHelper h) {
        var v = workshopVillage(h, "OldMill");
        var player = v.player;
        var level = h.getLevel();
        h.runAfterDelay(3, () -> {
            level.setBlock(v.floor, Blocks.DIRT.defaultBlockState(), 3);
            h.assertTrue(VillageBoard.accept(player, v.board, "mill_house"), "first paper missing");
            var ledger = VillageCommissions.ledger(player);
            var ticket = ledger.getCompound(VillageBoard.PENDING);
            // Model an unstarted, pre-floor job whose paper was lost.
            Blueprints.find(player, ticket).copyAndClear();
            ticket.remove("LayoutVersion");
            h.assertTrue(VillageBoard.accept(player, v.board, "mill_house") && VillageBoard.start(player) == 1,
                "old job could not replace its sheet");
            var id = ledger.getCompound(VillageCommissions.PROJECT).getCompound(Blueprints.PAPER).getUUID("BuildingId");
            h.assertTrue(Blueprints.recover(player) == 1, "could not recover the old plot");
            Blueprints.find(player, ledger.getCompound(VillageBoard.PENDING)).copyAndClear();
            h.assertTrue(VillageBoard.accept(player, v.board, "mill_house") && VillageBoard.start(player) == 1,
                "recovered job failed to replace its sheet");
            var project = ledger.getCompound(VillageCommissions.PROJECT);
            var paper = project.getCompound(Blueprints.PAPER);
            h.assertTrue(!WorkshopLot.floorMill(paper) && id.equals(paper.getUUID("BuildingId")), "lost old job identity");
            var cells = VillageBlueprint.MILL_HOUSE.cells(v.floor.above(), Direction.SOUTH);
            for (var c : cells) if (c.symbol() != 'K') level.setBlock(c.pos(), c.sample(false), 3);
            for (var c : cells) if (c.symbol() == 'K') level.setBlock(c.pos(), c.sample(false), 3);
            Blueprints.refresh(player, project);
            h.assertTrue(project.getBoolean("Built"), "old guide silently switched drawings");
            level.getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(), "coppermine village inspect");
            var record = VillageCommissions.Villages.in(level).workshop(id);
            h.assertTrue(record.getInt("LayoutVersion") == 1 && record.getLong("Drive") == v.floor.west().south(2).above().asLong()
                && player.totalExperience == 448, "old plot failed inspection or moved");
            h.succeed();
        });
    }

    @GameTest(template = "works_lot", batch = "mill_upgrade")
    public static void residentInspectsTheIssuedMillAndPaysOnce(GameTestHelper h) {
        var v = workshopVillage(h, "FloorMill");
        var player = v.player;
        var level = h.getLevel();
        h.runAfterDelay(3, () -> {
            level.setBlock(v.floor, Blocks.DIRT.defaultBlockState(), 3);
            h.assertTrue(VillageBoard.accept(player, v.board, "mill_house") && VillageBoard.start(player) == 1,
                "could not start the Milling House");
            var ledger = VillageCommissions.ledger(player);
            var project = ledger.getCompound(VillageCommissions.PROJECT);
            var paper = project.getCompound(Blueprints.PAPER);
            h.assertTrue(WorkshopLot.floorMill(paper), "new job issued a raised drawing");
            var cells = VillageCommissions.cells(project);
            for (var c : cells) if (c.symbol() != 'Y') level.setBlock(c.pos(), c.sample(false), 3);
            var cog = v.floor.west().south(3).above();
            var crank = cog.above();
            level.setBlock(crank, VillageBlueprint.sample('Y', false), 3);
            level.setBlock(cog, VillageBlueprint.sample('G', false).setValue(BlockStateProperties.AXIS, Direction.Axis.X), 3);
            Blueprints.refresh(player, project);
            h.assertFalse(project.getBoolean("Built"), "sideways cog passed");
            level.setBlock(cog, VillageBlueprint.sample('G', false), 3);
            level.setBlock(crank, VillageBlueprint.sample('Y', false), 3);
            var hatch = v.floor.west().south(2).above(2);
            level.setBlock(hatch, Blocks.STONE.defaultBlockState(), 3);
            Blueprints.refresh(player, project);
            h.assertFalse(project.getBoolean("Built"), "blocked inlet passed");
            level.removeBlock(hatch, false);
            Blueprints.refresh(player, project);
            h.assertTrue(project.getBoolean("Built"), "valid floor mill rejected");
            for (int i = 0; i < 2; i++) level.getServer().getCommands()
                .performPrefixedCommand(player.createCommandSourceStack(), "coppermine village inspect");
            var record = VillageCommissions.Villages.in(level).workshop(paper.getUUID("BuildingId"));
            h.assertTrue(WorkshopLot.floorMill(record) && record.getLong("Drive") == crank.asLong()
                && !ledger.contains(VillageCommissions.PROJECT) && player.totalExperience == 448
                && ledger.getCompound(Blueprints.LEARNED).getBoolean("mill_house"), "inspection or reward changed");
            h.succeed();
        });
    }
}
