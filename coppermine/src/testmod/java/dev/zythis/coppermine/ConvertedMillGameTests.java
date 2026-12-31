package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import dev.zythis.coppermine.BuildingSession.Action;
import dev.zythis.coppermine.BuildingSession.Door;
import dev.zythis.coppermine.BuildingSession.Kind;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConvertedMillGameTests {
    private static final VillageBlueprint MILL = VillageBlueprint.MILL_HOUSE;

    // Pre-#836 personal starter, from 1886bfb2ee93. No modern registration or player save.
    private static CompoundTag legacy(ServerPlayer p, WorkshopLot lot, UUID id) {
        var record = new CompoundTag();
        record.putUUID("BuildingId", id);
        record.putUUID("Builder", p.getUUID());
        record.putString("Dimension", p.level().dimension().location().toString());
        record.putString("Village", "");
        record.putBoolean("Commissioned", false);
        record.putString("Family", "MILL_HOUSE");
        record.putString("Branch", "manual");
        record.putInt("Stage", 1);
        record.putInt("LayoutVersion", 1);
        record.putLong("Ground", lot.ground().asLong());
        record.putString("Facing", lot.forward().getName());
        record.putLong("Entrance", lot.local(2, 0, 0).asLong());
        record.putLong("Drive", lot.local(1, 1, 2).asLong());
        record.putLong("IndustrialOrigin", lot.local(6, 0, 0).asLong());
        var bounds = lot.bounds();
        record.putLong("Min", BlockPos.asLong(bounds.minX(), bounds.minY(), bounds.minZ()));
        record.putLong("Max", BlockPos.asLong(bounds.maxX(), bounds.maxY(), bounds.maxZ()));
        var root = new CompoundTag();
        Copperline.child(root, "Workshops").put(id.toString(), record);
        return VillageCommissions.Villages.load(root, p.registryAccess()).workshop(id);
    }

    private static void build(ServerPlayer p, WorkshopLot lot, boolean floor) {
        for (var cell : MILL.cells(lot.ground().above(), lot.forward(), floor))
            p.serverLevel().setBlockAndUpdate(cell.pos(), cell.sample(false));
    }

    private record Fixture(ServerPlayer player, List<String> chat, CompletedBuilding site) {
        BlockPos lower() { return site.machine().below(); }
        String expected() { return site.machine().toShortString(); }

        void checkClick(GameTestHelper h, BlockPos clicked, boolean explain) {
            var p = player;
            var level = p.serverLevel();
            var before = site.data().copy();
            var ledger = VillageCommissions.ledger(p).copy();
            chat.clear();
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
            h.assertTrue(MillUpgrade.open(p, clicked).isEmpty(), "opened an unregistered mill");
            if (explain) h.assertTrue(chat.size() == 1 && explanation(chat.getFirst()), "wrong book hint " + chat);
            else h.assertTrue(chat.size() == 1 && chat.getFirst().contains("Use the original machine")
                && !chat.getFirst().contains(expected()), "book leaked site " + chat);

            chat.clear();
            var tool = new ItemStack(ToolmakingContent.OMNI_TOOL.get());
            p.setItemInHand(InteractionHand.MAIN_HAND, tool);
            h.assertTrue(Copperline.relevant(level, clicked, tool), "ordinary mill inspection lost");
            Copperline.inspect(p, clicked, InteractionHand.MAIN_HAND);
            h.assertTrue(chat.stream().anyMatch(s -> s.contains("gravel trial"))
                && chat.stream().anyMatch(s -> s.contains(expected()) || s.contains("Raised layout")) == explain
                && (!explain || explanation(chat.getLast())), "wrong Omni-Tool result " + chat);
            h.assertTrue(MillUpgrade.registered(level, clicked).isEmpty()
                && before.equals(site.data()) && ledger.equals(VillageCommissions.ledger(p)) && p.totalExperience == 0
                && AllBlocks.MILLSTONE.has(level.getBlockState(clicked)), "inspection changed the claim, project or mill");
        }

        boolean explanation(String message) {
            return message.contains("Raised layout") && message.contains(expected()) && message.contains("Hand Crank below");
        }
    }

    private static Fixture fixture(GameTestHelper h, Direction facing) {
        var level = h.getLevel();
        var chat = new ArrayList<String>();
        var p = VillageBoardGameTests.viewer(level, "Builder", chat::add);
        p.setGameMode(GameType.SURVIVAL);
        var lot = WorkshopLot.of(MILL, h.absolutePos(new BlockPos(11, 1, 11)), facing, false);
        p.setPos(Vec3.atBottomCenterOf(lot.local(1, 1, -1)));
        var id = UUID.randomUUID();
        VillageCommissions.Villages.in(level).establish(id, legacy(p, lot, id));
        var site = CompletedBuilding.find(level, id);
        h.assertTrue(site != null && site.machine().equals(lot.local(1, 2, 2)), "lost old anchor");
        return new Fixture(p, chat, site);
    }

    @GameTest(template = "works_lot", batch = "converted_mill")
    public static void theRaisedStarterKeepsItsClaimAcrossAConversionAndManualRestoration(GameTestHelper h) {
        var f = fixture(h, Direction.SOUTH);
        var level = h.getLevel();
        var p = f.player;
        var lot = f.site.lot();
        var original = f.site.data().copy();
        var book = new ItemStack(Items.BOOK);
        p.setItemInHand(InteractionHand.MAIN_HAND, book);
        build(p, lot, false);
        var token = MillUpgrade.open(p, f.site.machine()).getUUID("Token");
        level.setBlockAndUpdate(f.site.machine(), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(f.lower(), AllBlocks.MILLSTONE.getDefaultState());
        h.assertTrue(!MillUpgrade.choose(p, new MillUpgrade.Choice(token, -1)), "old guide started");
        f.checkClick(h, f.lower(), false);
        build(p, lot, true);
        f.checkClick(h, f.lower(), true);
        var registry = VillageCommissions.Villages.in(level);
        var copy = VillageCommissions.Villages.load(registry.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
        h.assertTrue(copy.millAt(f.lower()).isEmpty() && copy.millAt(f.site.machine()).equals(original)
            && copy.overlaps(java.util.Set.of(lot.local(6, 0, 8).asLong())), "saved anchor or expansion lot moved");
        build(p, lot, false);
        p.setItemInHand(InteractionHand.MAIN_HAND, book);
        h.assertTrue(MillUpgrade.open(p, f.site.machine()).hasUUID("Token") && original.equals(f.site.data())
            && !Blueprints.occupied(VillageCommissions.ledger(p)), "original guide did not return cleanly");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "converted_mill")
    public static void visitorsExtraStonesAndIncompleteRecordsKeepOrdinaryInspection(GameTestHelper h) {
        var f = fixture(h, Direction.WEST);
        var level = h.getLevel();
        build(f.player, f.site.lot(), true);
        var chat = new ArrayList<String>();
        var stranger = VillageBoardGameTests.viewer(level, "Visitor", chat::add);
        stranger.setGameMode(GameType.SURVIVAL);
        stranger.setPos(f.player.position());
        new Fixture(stranger, chat, f.site).checkClick(h, f.lower(), false);
        var extra = f.site.lot().local(2, 1, 2);
        level.setBlockAndUpdate(extra, AllBlocks.MILLSTONE.getDefaultState());
        f.checkClick(h, extra, false);
        level.setBlockAndUpdate(f.site.machine(), AllBlocks.MILLSTONE.getDefaultState());
        f.checkClick(h, f.lower(), false);
        level.setBlockAndUpdate(f.site.machine(), Blocks.AIR.defaultBlockState());
        var record = f.site.data();
        var saved = record.copy();
        for (var key : List.of("Builder", "BuildingId", "Dimension", "Ground", "Drive", "Entrance", "Facing",
                "Min", "Max", "IndustrialOrigin", "Branch", "Stage", "LayoutVersion")) {
            record.remove(key);
            f.checkClick(h, f.lower(), false);
            record.merge(saved);
        }
        f.checkClick(h, f.lower(), true);
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "converted_mill")
    public static void conflictingLotsAndDuplicateAnchorsCannotIdentifyTheMill(GameTestHelper h) {
        var f = fixture(h, Direction.NORTH);
        var registry = VillageCommissions.Villages.in(h.getLevel());
        var lot = f.site.lot();
        build(f.player, lot, true);
        f.checkClick(h, f.lower(), true);
        var other = UUID.randomUUID();
        var intersect = WorkshopLot.of(MILL, lot.local(1, 0, 0), lot.forward(), false);
        var second = legacy(f.player, intersect, other);
        registry.establish(other, second);
        f.checkClick(h, f.lower(), false);
        second.merge(legacy(f.player, lot, other));
        h.assertTrue(registry.millAt(f.site.machine()).isEmpty(), "ambiguous site resolved");
        f.checkClick(h, f.lower(), false);
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "converted_mill")
    public static void plaqueAndDirectoryPointToTheSameRaisedMillWithoutStartingAProject(GameTestHelper h) {
        var f = fixture(h, Direction.EAST);
        var p = f.player;
        var site = f.site;
        build(p, site.lot(), false);
        h.assertTrue(BuildingPlaque.install(p, site), "fixture plaque");
        build(p, site.lot(), true);
        var saved = site.data().copy();
        var face = BlockPos.of(saved.getLong(BuildingPlaque.KEY));
        var door = new Door(Kind.PLAQUE, face, saved.getString("Dimension"), "");
        h.assertTrue(door.valid(p, site), "unbound plaque");
        var view = BuildingSession.overview(p, door, site, 0, "");
        String hint = view.getString("Issue");
        h.assertTrue(f.explanation(hint), "wrong plaque " + hint);
        var board = site.lot().local(2, 1, -2);
        h.getLevel().setBlockAndUpdate(board, VillageBoardContent.BOARD.get().defaultBlockState());
        h.assertTrue(VillageBoardMenu.open(p, board), "missing board");
        var rows = BuildingSession.act(p, new BuildingSession.Request(Action.BOARD, UUID.randomUUID(), p.containerMenu.containerId, ""));
        var selected = BuildingSession.act(p, new BuildingSession.Request(Action.SELECT, rows.getUUID("Session"), 0, ""));
        h.assertTrue(selected.getUUID("BuildingId").equals(site.id()) && hint.equals(selected.getString("Issue"))
            && BuildingSession.act(p, new BuildingSession.Request(Action.START, selected.getUUID("Session"), 2, "water")).isEmpty()
            && saved.equals(site.data()) && !Blueprints.occupied(VillageCommissions.ledger(p)), "board bypass or different hint");
        h.succeed();
    }
}
