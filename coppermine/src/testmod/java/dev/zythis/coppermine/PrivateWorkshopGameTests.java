package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import dev.zythis.coppermine.BuildingSession.Action;
import dev.zythis.coppermine.DirectMillGameTests.Build;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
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
public final class PrivateWorkshopGameTests {
    // Enumerate the same progression as the shelf. Keep the starter case independent
    // so a missing earned option still fails even if its generated test disappears.
    @GameTestGenerator
    public static List<TestFunction> privateWorkshops() {
        var tests = new ArrayList<TestFunction>();
        for (var family : VillageBlueprint.values()) {
            if (!family.workshop()) continue;
            tests.add(test(new WorkshopPrint(family, 1, "manual")));
        }
        for (var option : WorkshopPrint.OPTIONS) tests.add(test(option));
        return tests;
    }

    private static TestFunction test(WorkshopPrint option) {
        return new TestFunction("private_workshops", "private_" + option.key().replace('@', '_'),
            "coppermine:works_lot", 800, 0, true, h -> {
                var family = option.family();
                if (option.tier() == 1) {
                    for (var branch : List.of("water", "automatic", WorkshopPlan.specialty(family), "crusher"))
                        for (int tier = 2; tier <= 5; tier++)
                            h.assertTrue(WorkshopPrint.OPTIONS.contains(new WorkshopPrint(family, tier, branch))
                                == WorkshopPlan.valid(family, tier, branch), family + " " + tier + " " + branch);
                }
                var route = option.tier() < 4 ? WorkshopPlan.specialty(family) : option.branch();
                run(new Build(h, family, option.tier(), route));
            });
    }

    private static void run(Build b) {
        var h = b.h;
        var level = b.level;
        var first = b.first;
        if (b.end == 1) b.starter();
        else {
            b.install(first, b.tier(b.end));
            first.record(b.player, b.family, new CompoundTag(), "", b.drawing(b.end));
            b.record = VillageCommissions.Villages.in(level).workshopAt(WorkshopPlan.anchor(first, b.family), b.family);
        }
        b.original = b.record.copy();
        b.player.getInventory().selected = 8;
        b.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ToolmakingContent.OMNI_TOOL.get()));
        b.player.setPos(Vec3.atBottomCenterOf(first.local(2, 1, 0)));
        customize(b, first, true);
        SurveyContent.frame(level, first.bounds(), first.ground().getY() + 1, "border");
        h.startSequence().thenWaitUntil(() -> ready(b, first)).thenExecute(() -> saveAndPrint(b))
            .thenWaitUntil(() -> ready(b, b.other)).thenExecute(() -> finish(b)).thenSucceed();
    }

    private static void ready(Build b, WorkshopLot lot) {
        if (b.end == 1) return;
        String problem = WorkshopTrial.check(b.level, lot, b.tier(b.end), false);
        b.h.assertTrue(problem.isEmpty(), b.family + " " + b.end + " " + problem);
    }

    private static BlockPos extraPaving(Build b, WorkshopLot lot) {
        // From II the forge floor occupies depths 0–3. Keep the marker-only tile just behind it.
        return lot.local(-2, 0, b.family == VillageBlueprint.PRESS_HOUSE && b.end >= 2 ? 4 : 1);
    }

    private static void customize(Build b, WorkshopLot lot, boolean source) {
        b.level.setBlockAndUpdate(lot.local(0, 0, 1), Blocks.COPPER_BLOCK.defaultBlockState());
        b.level.setBlockAndUpdate(extraPaving(b, lot), Blocks.RED_TERRACOTTA.defaultBlockState());
        var pipe = lot.local(3, 0, 1);
        b.level.setBlockAndUpdate(pipe, SolarThermalContent.CONDUIT.get().defaultBlockState());
        if (b.mill() && b.end == 5) b.configureMill(lot, 4);
        if (!source) {
            Blueprints.refresh(b.player, Blueprints.active(b.ledger()));
            b.h.assertTrue(Blueprints.occupied(b.ledger()), "bare conduit accepted");
        }
        cover(b, lot);
    }

    private static void cover(Build b, WorkshopLot lot) {
        var pipe = (CopperlineConduitEntity) b.level.getBlockEntity(lot.local(3, 0, 1));
        pipe.setFacade(Blocks.OAK_PLANKS.defaultBlockState());
    }

    private static CompoundTag request(ServerPlayer p, CompoundTag view, Action action, int index) {
        return BuildingSession.act(p, new BuildingSession.Request(action, view.getUUID("Session"), index, "Ivy"));
    }

    private static CompoundTag overview(ServerPlayer p, CompletedBuilding site) {
        var door = new BuildingSession.Door(BuildingSession.Kind.MACHINE, site.machine(),
            p.level().dimension().location().toString(), "");
        return BuildingSession.overview(p, door, site, 0, "");
    }

    private static void saveAndPrint(Build b) {
        var h = b.h;
        var p = b.player;
        var first = CompletedBuilding.find(b.level, b.record.getUUID("BuildingId"));
        var other = VillageBoardGameTests.viewer(b.level, "OtherDesigner");
        other.setGameMode(GameType.SURVIVAL);
        other.setPos(p.position());
        other.setItemInHand(InteractionHand.MAIN_HAND, p.getMainHandItem().copy());
        var view = overview(p, first);
        h.assertTrue(view.getBoolean("CanDesign") && !request(other, overview(other, first), Action.DESIGN, 0)
            .contains("Drawing"), "capture rights");
        if (!b.mill()) {
            var pipe = (CopperlineConduitEntity) b.level.getBlockEntity(b.first.local(3, 0, 1));
            pipe.setFacade(Blocks.DIRT.defaultBlockState());
            h.assertFalse(WorkshopCapture.inspect(p, first, true).issue().isEmpty(), "wrong structural cover accepted");
            cover(b, b.first);
        }
        var auto = request(p, view, Action.DESIGN, 0);
        h.assertTrue(auto.contains("Drawing") && !auto.getList("Bill", 8).toString().contains("Red Terracotta"),
            "automatic footprint " + auto.getString("Note"));
        var paving = extraPaving(b, b.first);
        b.level.setBlockAndUpdate(paving, Blocks.BARREL.defaultBlockState());
        h.assertTrue(WorkshopCapture.inspect(p, first, true).issue().contains("Exclude"), "included extra storage");
        b.level.setBlockAndUpdate(paving, Blocks.RED_TERRACOTTA.defaultBlockState());
        var frame = request(p, auto, Action.DESIGN, 1);
        var preview = frame.getCompound("Drawing");
        var plan = ConstructionPlan.read(b.level, preview);
        var bill = frame.getList("Bill", 8).toString();
        h.assertTrue(frame.getBoolean("Markers") && plan != null && WorkshopLot.family(preview) == b.family
            && frame.getString("Type").equals(b.end == 1 ? b.family.title + " I" : b.drawing(b.end).title())
            && bill.contains("1 × Red Terracotta") && bill.contains("Block of Copper")
            && bill.contains("Conduit") && bill.contains("Oak Planks"), "wrong quote " + bill + frame.getString("Note"));
        int sources = (int) plan.cells().stream().filter(c -> c.sample().getFluidState().isSource()).count();
        if (b.family == VillageBlueprint.WASH_HOUSE && b.end >= 4
                || b.end == 5 && (b.mill() || b.family == VillageBlueprint.BLAST_HOUSE)) sources++;
        h.assertTrue(sources == 0 ? !bill.contains("Water bucket") : bill.contains(sources + " × Water bucket"), "water " + bill);
        h.assertTrue(java.util.Arrays.stream(frame.getIntArray("Manual"))
            .mapToObj(plan.cells()::get).anyMatch(c -> c.cover() == Blocks.OAK_PLANKS.defaultBlockState()), "manual utility");
        var result = request(p, frame, Action.SAVE_DESIGN, 0);
        h.assertTrue(result.getString("Note").startsWith("Saved"), result.getString("Note"));
        var row = SchematicShelf.catalog(p).getList("Rows", 10).stream().map(CompoundTag.class::cast)
            .filter(r -> r.getBoolean(WorkshopDesign.KEY) && r.getString("Title").equals("Ivy · r1")).findFirst().orElseThrow();
        String key = row.getString("Key");
        h.assertTrue(row.getString("Height").equals(frame.getString("Type")) && row.getString("Lock").isEmpty()
            && !SchematicShelf.print(other, b.table, key).startsWith("Personal blueprint"), "private shelf");
        var learned = b.ledger().getCompound(Blueprints.LEARNED);
        var design = b.drawing(2).design();
        learned.remove(design);
        h.assertFalse(SchematicShelf.print(p, b.table, key).startsWith("Personal blueprint"), "unlearned print");
        Blueprints.learn(p, b.family.name(), b.family.title);
        var inv = p.getInventory();
        int cost = b.end == 1 ? 1 : 2;
        h.assertTrue(inv.countItem(Items.PAPER) == cost && inv.countItem(Items.INK_SAC) == cost, "locked debit");
        p.setPos(Vec3.atBottomCenterOf(b.first.local(1, 1, 0)));
        b.ticket = b.anchor(b.other, key);
        h.assertTrue(inv.countItem(Items.PAPER) == cost - 1 && inv.countItem(Items.INK_SAC) == cost - 1
            && b.ticket.getInt("Revision") == 1 && WorkshopLot.family(b.ticket) == b.family
            && (b.end == 1 ? !b.ticket.contains(WorkshopPrint.KEY) : b.drawing(b.end).equals(WorkshopPrint.read(b.ticket))),
            "wrong copy or charge");
        var pinned = b.ticket.copy();
        var atCopy = p.position();
        p.setPos(Vec3.atBottomCenterOf(b.first.local(2, 1, 0)));
        var revised = request(p, overview(p, first), Action.DESIGN, 0);
        var changed = request(p, revised, Action.SAVE_DESIGN, 0);
        h.assertTrue(changed.getString("Note").contains("Ivy · r2")
            && SchematicShelf.print(p, b.table, key).contains("revision")
            && inv.countItem(Items.PAPER) == cost - 1 && inv.countItem(Items.INK_SAC) == cost - 1
            && pinned.equals(Blueprints.active(b.ledger()).getCompound(Blueprints.PAPER)), "revision changed project or cost");
        p.setPos(atCopy);
        var bad = b.ticket.copy();
        bad.putString("Design", b.mill() ? "sawmill" : "mill_house");
        h.assertTrue(ConstructionPlan.read(b.level, bad) == null, "wrong family accepted");
        var legacy = b.ticket.copy();
        legacy.getCompound(WorkshopDesign.KEY).remove("Source");
        h.assertTrue((ConstructionPlan.read(b.level, legacy) != null) == b.mill(), "legacy keys are reserved for mills");
        if (b.mill() && b.end >= 4) {
            var swapped = b.ticket.copy();
            var branch = b.drawing(b.end).branch().equals("ore") ? "crusher" : "ore";
            swapped.putString(WorkshopPrint.KEY, new WorkshopPrint(b.family, b.end, branch).key());
            h.assertTrue(ConstructionPlan.read(b.level, swapped) == null, "substituted mill branch accepted");
        }
        if (b.end == 1) {
            for (var c : ConstructionPlan.preset(design, false, false, b.mill()).cells())
                if (!c.clearance()) b.level.setBlockAndUpdate(b.other.ground().offset(c.offset()), c.sample());
        } else b.install(b.other, b.tier(b.end));
        customize(b, b.other, false);
        if (b.family == VillageBlueprint.WASH_HOUSE) {
            var water = b.other.local(2, 1, 2);
            var trough = plan.cells().stream().filter(c -> c.offset().equals(water.subtract(b.other.ground())))
                .findFirst().orElseThrow();
            b.level.setBlock(water, Blocks.WATER.defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LEVEL, 2), 2);
            h.assertFalse(trough.matches(b.level, water), "flow replaced wash source");
            b.level.setBlock(water, Blocks.WATER.defaultBlockState(), 2);
        }
    }

    private static void finish(Build b) {
        ready(b, b.first);
        var ledger = b.ledger();
        var plot = Blueprints.active(ledger);
        for (var cell : Blueprints.cells(b.player, plot)) {
            var pos = b.other.ground().offset(cell.offset());
            b.h.assertTrue(cell.matches(b.level, pos), "expected " + cell.sample() + " at " + cell.offset()
                + ", found " + b.level.getBlockState(pos));
        }
        var id = b.ticket.getUUID("BuildingId");
        if (b.family == VillageBlueprint.PRESS_HOUSE && b.end >= 2) {
            Blueprints.refresh(b.player, plot);
            b.h.assertTrue(Blueprints.occupied(ledger) && CompletedBuilding.find(b.level, id) == null,
                "registered a private press before setup");
            PressingHouseGameTests.commission(b.h, b.player, id);
        }
        Blueprints.refresh(b.player, plot);
        var copy = CompletedBuilding.find(b.level, id);
        b.h.assertTrue(copy != null && copy.family() == b.family && copy.stage() == b.end
            && copy.branch().equals(b.original.getString("Branch")) && copy.lot().equals(b.other)
            && copy.owns(b.player) && !id.equals(b.original.getUUID("BuildingId")) && !copy.data().getBoolean("Commissioned")
            && !Blueprints.occupied(ledger) && !ledger.contains("Paid") && BuilderSkill.marks(b.player) == 0,
            "wrong registration");
        var saved = VillageCommissions.Villages.in(b.level).save(new CompoundTag(), b.level.registryAccess());
        var reload = VillageCommissions.Villages.load(saved.copy(), b.level.registryAccess());
        b.h.assertTrue(reload.workshopAt(WorkshopPlan.anchor(b.first, b.family), b.family).equals(b.original)
            && reload.workshopAt(copy.machine(), b.family).equals(copy.data()), "reload");
        var board = new BuildingSession.Door(BuildingSession.Kind.BOARD, b.player.blockPosition(),
            b.level.dimension().location().toString(), "");
        var rows = BuildingSession.directory(b.player, board, 0).getList("Directory", 10);
        b.h.assertTrue(rows.stream().map(CompoundTag.class::cast).anyMatch(r -> r.getUUID("BuildingId").equals(id)
            && r.getString("At").equals(copy.machine().toShortString()) && r.getInt("Stage") == b.end
            && r.getString("Branch").equals(copy.branch())), "wrong directory item");
        LogUtils.getLogger().info("PRIVATE_WORKSHOP {} {} tier {} separate paid registration", b.family, copy.branch(), b.end);
    }
}
