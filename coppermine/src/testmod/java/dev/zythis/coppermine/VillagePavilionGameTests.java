package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class VillagePavilionGameTests {
    private static final String BATCH = "construction_blueprints";
    private static final VillageBlueprint CANOPY = VillageBlueprint.CANOPY;

    @GameTest(template = "works_lot", batch = BATCH)
    public static void pavilionRotatesWithTheBillAndProtectsPassages(GameTestHelper h) {
        var level = h.getLevel();
        var centre = h.absolutePos(new BlockPos(10, 1, 9));
        var spec = new CompoundTag();
        spec.putString("Design", "canopy");
        h.assertTrue(ConstructionPlan.read(level, spec).cells().size() == 91, "old personal print changed");
        spec.putInt("LayoutVersion", 2);
        for (var facing : Direction.Plane.HORIZONTAL) {
            var right = facing.getClockWise();
            var origin = centre.relative(facing, -2).relative(right, -2);
            var guide = ConstructionPlan.read(level, spec).oriented(facing);
            var actual = CANOPY.cells(origin.above(), facing, true);
            h.assertTrue(guide.size() == 145 && guide.size() == actual.size(), "wrong extent");
            for (int i = 0; i < actual.size(); i++) {
                var cell = actual.get(i);
                var ghost = guide.get(i);
                h.assertTrue(cell.pos().equals(origin.offset(ghost.offset())) && cell.symbol() == ghost.symbol()
                    && cell.sample(false).equals(ghost.sample()), "guide drift " + cell);
            }
            for (var c : actual) if (c.symbol() != '*') level.setBlock(c.pos(), c.sample(false), 3);
            for (var c : actual) if (c.symbol() == '*') level.setBlock(c.pos(), c.sample(false), 3);
            var stand = centre.above().relative(facing);
            level.setBlockAndUpdate(stand, Blocks.BELL.defaultBlockState());
            level.setBlockAndUpdate(stand.above(), VillageBoardContent.BOARD.get().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, facing.getOpposite()));
            level.setBlockAndUpdate(stand.relative(right, -1), SurveyContent.TABLE.get().defaultBlockState());
            h.assertTrue(VillagePavilion.check(level, origin, facing).furnished()
                && actual.stream().allMatch(c -> VillageBlueprint.matches(level, c)), "stack " + facing);
            level.setBlockAndUpdate(stand.above(), VillageBoardContent.BOARD.get().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, facing));
            h.assertFalse(VillagePavilion.check(level, origin, facing).board(), "backwards board counted");
            var side = centre.relative(right).above();
            var aisle = actual.stream().filter(c -> c.pos().equals(side)).findFirst().orElseThrow();
            h.assertTrue(aisle.symbol() == 'A', "reserved aisle changed");
            level.setBlockAndUpdate(side, SurveyContent.TABLE.get().defaultBlockState());
            h.assertFalse(VillageBlueprint.matches(level, aisle), "accepted a table outside its bay");
            level.setBlock(side, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(stand, Blocks.WATER.defaultBlockState(), 2);
            h.assertFalse(actual.stream().allMatch(c -> VillageBlueprint.matches(level, c)), "wet bay accepted");
            for (var c : actual) level.setBlock(c.pos(), Blocks.AIR.defaultBlockState(), 2);
        }
        h.assertFalse(VillagePavilion.check(level, centre.offset(30000, 0, 30000), Direction.NORTH).loaded(),
            "distant fittings guessed");
        h.succeed();
    }

    private static VillageBoardGameTests.Village site(GameTestHelper h, String name) {
        var v = VillageBoardGameTests.village(h, name, new BlockPos(12, 1, 6));
        var level = h.getLevel();
        level.setBlockAndUpdate(v.floor(), Blocks.DIRT.defaultBlockState());
        level.setBlockAndUpdate(v.floor().north(), Blocks.STONE.defaultBlockState());
        VillageBoardGameTests.resident(level, v.floor().north().above(), VillagerProfession.FARMER);
        return v;
    }

    private static void build(ServerLevel level, CompoundTag project) {
        for (var cell : VillageCommissions.cells(project))
            if (!cell.sample(false).isAir() && cell.symbol() != '*') level.setBlockAndUpdate(cell.pos(), cell.sample(false));
        for (var cell : VillageCommissions.cells(project))
            if (cell.symbol() == '*') level.setBlockAndUpdate(cell.pos(), cell.sample(false));
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void pavilionLegacyPaperReplacementAndPaidRoofStayTwoHigh(GameTestHelper h) {
        var v = site(h, "LegacyRoof");
        var p = v.player();
        var level = h.getLevel();
        h.runAfterDelay(3, () -> {
            h.assertTrue(VillageBoard.accept(p, v.board(), "canopy"), "missing offer");
            var ledger = VillageCommissions.ledger(p);
            var prior = ledger.getCompound(VillageBoard.PENDING);
            Blueprints.find(p, prior).copyAndClear();
            prior.remove("LayoutVersion");
            h.assertTrue(VillageBoard.accept(p, v.board(), "canopy") && VillageBoard.start(p) == 1
                && Blueprints.recover(p) == 1 && VillageBoard.start(p) == 1, "could not replace and recover old sheet");
            var project = ledger.getCompound(VillageCommissions.PROJECT);
            var id = project.getString("Village");
            h.assertTrue(VillageCommissions.cells(project).size() == 91 && Blueprints.cells(p, project).size() == 91,
                "issued sheet acquired the taller roof");
            build(level, project);
            var spot = v.floor().west(2).south(3).above();
            level.setBlockAndUpdate(spot, SurveyContent.TABLE.get().defaultBlockState());
            var inspector = VillageBoard.listing(p, v.board()).find("canopy").contact();
            h.assertTrue(VillageCommissions.inspect(p, inspector) == 0, "legacy interior rule changed");
            level.removeBlock(spot, false);
            Blueprints.refresh(p, project);
            h.assertTrue(project.getBoolean("Built") && VillageCommissions.inspect(p, inspector) == 1, "old build refused");
            var site = VillageCommissions.Villages.in(level).site(id);
            h.assertTrue(VillageCommissions.paid(ledger, id, CANOPY) && !VillagePavilion.paid(level, site, p.getUUID()).furnished()
                && !VillageBoard.accept(p, v.board(), "canopy") && p.totalExperience == 768
                && ledger.getCompound("Reputation").getInt(id) == 180, "converted, reopened or repaid a legacy plot");
            level.setBlockAndUpdate(spot, Blocks.BELL.defaultBlockState());
            level.setBlockAndUpdate(spot.above(), VillageBoardContent.BOARD.get().defaultBlockState());
            level.setBlockAndUpdate(spot.east(), SurveyContent.TABLE.get().defaultBlockState());
            h.assertTrue(VillageBoard.listing(p, v.board()).find("canopy").title().equals("Village Pavilion")
                && p.totalExperience == 768, "old paid shell did not accept a later furnishing");
            h.succeed();
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void pavilionPaperlessStartsTallAndKeepsOldActivePlots(GameTestHelper h) {
        var v = site(h, "Paperless");
        var p = v.player();
        var level = h.getLevel();
        h.runAfterDelay(3, () -> {
            var issuer = VillageBoard.listing(p, v.board()).find("canopy").contact();
            var ledger = VillageCommissions.ledger(p);
            ledger.putUUID("Contact", issuer.getUUID());
            ledger.putString("ContactDimension", level.dimension().location().toString());
            h.assertTrue(VillageCommissions.accept(p, CANOPY) == 1, "direct offer refused");
            var project = ledger.getCompound(VillageCommissions.PROJECT);
            h.assertTrue(!project.contains(Blueprints.PAPER) && VillageCommissions.cells(project).size() == 145
                && v.chat().stream().anyMatch(line -> line.contains("20 planks")), "paperless guide differs");
            project.remove("LayoutVersion"); // An active, unversioned paperless save.
            build(level, project);
            h.assertTrue(VillageCommissions.cells(project).size() == 91 && VillageCommissions.inspect(p, issuer) == 1,
                "old paperless acceptance stopped working");
            h.succeed();
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void pavilionStackBeforeInspectionPreservesBellAndPrintsOnce(GameTestHelper h) {
        var v = site(h, "Stacked");
        var p = v.player();
        var level = h.getLevel();
        var bell = v.floor().west(2).south(2).above();
        var table = bell.east();
        level.setBlockAndUpdate(bell.below(), Blocks.OAK_PLANKS.defaultBlockState());
        level.setBlockAndUpdate(bell, Blocks.BELL.defaultBlockState());
        level.setBlockAndUpdate(bell.above(), VillageBoardContent.BOARD.get().defaultBlockState());
        level.setBlockAndUpdate(table, SurveyContent.TABLE.get().defaultBlockState());
        var original = level.getBlockEntity(bell);
        var drawing = level.getBlockEntity(table);
        h.runAfterDelay(3, () -> {
            var id = VillageCommissions.settlementAt(level, bell);
            h.assertTrue(VillageBoard.accept(p, v.board(), "canopy") && VillageBoard.start(p) == 1, "start over old bell");
            var ledger = VillageCommissions.ledger(p);
            var project = ledger.getCompound(VillageCommissions.PROJECT);
            build(level, project);
            Blueprints.refresh(p, project);
            var job = VillageBoard.listing(p, bell.above()).find("canopy");
            h.assertTrue(project.getBoolean("Built") && job.objective().contains("Bell fitted")
                && VillageCommissions.inspect(p, job.contact()) == 1, "pre-furnished shell rejected");
            h.assertTrue(VillageBoard.listing(p, bell.above()).find("canopy").title().equals("Village Pavilion")
                && level.getBlockEntity(bell) == original && level.getBlockEntity(table) == drawing, "fixtures replaced");
            p.getInventory().add(new ItemStack(Items.PAPER));
            h.assertFalse(SurveyContent.act(p, table, "print", "canopy", 0, 0, false).startsWith("Personal blueprint"),
                "printed without ink");
            p.getInventory().add(new ItemStack(Items.INK_SAC));
            h.assertTrue(SurveyContent.act(p, table, "print", "canopy", 0, 0, false).startsWith("Personal blueprint")
                && p.getInventory().countItem(Items.PAPER) == 0 && p.getInventory().countItem(Items.INK_SAC) == 0
                && p.getInventory().countItem(VillageBoardContent.BLUEPRINT.get()) == 1, "wrong print price");
            level.removeBlock(bell, false);
            h.assertTrue(VillageCommissions.paid(ledger, id, CANOPY) && VillageCommissions.inspect(p, job.contact()) == 0
                && ledger.getCompound("Reputation").getInt(id) == 180 && p.totalExperience == 768
                && !VillagePavilion.check(level, v.floor(), Direction.SOUTH).furnished(), "removed bell reset progress");
            level.setBlockAndUpdate(bell, Blocks.BELL.defaultBlockState());
            h.assertTrue(VillageCommissions.settlementAt(level, bell).equals(id), "village moved");
            h.succeed();
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void pavilionBareCanopyCanBePaidBeforeFittingAndCrossed(GameTestHelper h) {
        var v = site(h, "OpenCanopy");
        var p = v.player();
        var level = h.getLevel();
        var middle = v.floor().west(2).south(2).above();
        var visitor = VillageBoardGameTests.resident(level, middle, VillagerProfession.NONE);
        h.runAfterDelay(3, () -> {
            h.assertTrue(VillageBoard.accept(p, v.board(), "canopy") && VillageBoard.start(p) == 1, "no canopy");
            var ledger = VillageCommissions.ledger(p);
            var project = ledger.getCompound(VillageCommissions.PROJECT);
            build(level, project);
            var job = VillageBoard.listing(p, v.board()).find("canopy");
            h.assertTrue(VillageCommissions.inspect(p, job.contact()) == 1, "furnishing required");
            level.setBlockAndUpdate(middle.above(2), Blocks.BELL.defaultBlockState()
                .setValue(BlockStateProperties.BELL_ATTACHMENT, BellAttachType.CEILING));
            var stand = middle.south();
            level.setBlockAndUpdate(stand, Blocks.OAK_PLANKS.defaultBlockState());
            level.setBlockAndUpdate(stand.above(), VillageBoardContent.BOARD.get().defaultBlockState());
            level.setBlockAndUpdate(stand.east(), SurveyContent.TABLE.get().defaultBlockState());
            h.assertTrue(VillageBoard.listing(p, v.board()).find("canopy").title().equals("Village Pavilion"),
                "post-payment furnishing not recognised");
            for (var entity : new Entity[]{p, visitor}) {
                cross(h, entity, middle.east(2), Direction.WEST);
                cross(h, entity, middle.west().north(2), Direction.SOUTH);
            }
            var bell = middle.above(2);
            var hit = new BlockHitResult(Vec3.atCenterOf(bell).add(0, -.15, -.3), Direction.NORTH, bell, false);
            p.setPos(Vec3.atBottomCenterOf(middle.north()));
            p.setShiftKeyDown(false);
            h.assertTrue(level.getPoiManager().getType(bell).filter(type -> type.is(PoiTypes.MEETING)).isPresent()
                && p.canInteractWithBlock(bell, 0) && level.getBlockState(bell).useWithoutItem(level, p, hit).consumesAction(),
                "cannot ring the meeting bell");
            h.runAfterDelay(4, () -> {
                h.assertTrue(visitor.getBrain().getMemory(MemoryModuleType.HEARD_BELL_TIME).isPresent(),
                    "resident did not hear the hanging bell");
                h.succeed();
            });
        });
    }

    private static void cross(GameTestHelper h, Entity entity, BlockPos start, Direction direction) {
        var from = Vec3.atBottomCenterOf(start);
        entity.setPos(from);
        for (int i = 0; i < 16; i++) entity.move(MoverType.SELF, Vec3.atLowerCornerOf(direction.getNormal()).scale(.25));
        h.assertTrue(entity.position().distanceTo(Vec3.atBottomCenterOf(start.relative(direction, 4))) < .01,
            "blocked crossing " + direction + " " + entity.position());
    }
}
