package dev.zythis.coppermine;

import static dev.zythis.coppermine.VillageBlueprint.MILL_HOUSE;

import com.simibubi.create.AllBlocks;
import dev.zythis.coppermine.BuildingSession.Action;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class PersonalMillGameTests {
    private static final class Mill {
        final GameTestHelper h;
        final ServerLevel level;
        final ServerPlayer owner;
        final WorkshopLot source, copy;
        final BlockPos table;
        final CompletedBuilding site;
        final CompoundTag ledger;

        Mill(GameTestHelper h, int tier) {
            this(h, tier, true, Direction.SOUTH);
        }

        Mill(GameTestHelper h, int tier, boolean floor, Direction direction) {
            this.h = h;
            level = h.getLevel();
            owner = VillageBoardGameTests.viewer(level, "Designer");
            owner.setGameMode(GameType.SURVIVAL);
            ledger = VillageCommissions.ledger(owner);
            source = WorkshopLot.of(MILL_HOUSE, h.absolutePos(new BlockPos(9, 1, 8)), direction, floor);
            copy = WorkshopLot.of(MILL_HOUSE, source.ground().east(9), Direction.SOUTH, true);
            table = source.ground().north(2).above();
            level.setBlockAndUpdate(table, SurveyContent.TABLE.get().defaultBlockState());
            Blueprints.learn(owner, "MILL_HOUSE", MILL_HOUSE.title);
            owner.getInventory().add(new ItemStack(Items.PAPER, 4));
            owner.getInventory().add(new ItemStack(Items.INK_SAC, 4));
            owner.getInventory().selected = 8;
            owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ToolmakingContent.OMNI_TOOL.get()));
            owner.setPos(Vec3.atBottomCenterOf(source.local(1, 1, 0)));
            var drawing = tier == 1 ? null : new WorkshopPrint(MILL_HOUSE, tier, tier == 2 ? "water" : tier == 3 ? "automatic" : "ore");
            if (drawing == null) {
                for (var cell : ConstructionPlan.preset("mill_house", false, false, true).cells())
                    if (!cell.clearance()) level.setBlockAndUpdate(source.ground().offset(cell.offset()), cell.sample());
            } else WorkshopMillTowerGameTests.extend(h, source, drawing.target(floor));
            source.record(owner, MILL_HOUSE, new CompoundTag(), "", drawing);
            var record = VillageCommissions.Villages.in(level).millAt(WorkshopPlan.anchor(source, MILL_HOUSE));
            site = CompletedBuilding.find(level, record.getUUID("BuildingId"));
        }

        CompoundTag view(ServerPlayer p) {
            var door = new BuildingSession.Door(BuildingSession.Kind.MACHINE, site.machine(),
                level.dimension().location().toString(), "");
            return BuildingSession.overview(p, door, site, 0, "");
        }

        CompoundTag act(CompoundTag view, Action action, int mode) {
            return BuildingSession.act(owner, new BuildingSession.Request(action, view.getUUID("Session"), mode, "Walnut"));
        }

        CompoundTag preview(boolean markers) {
            owner.setPos(Vec3.atBottomCenterOf(source.local(1, 1, 0)));
            return act(view(owner), Action.DESIGN, markers ? 1 : 0);
        }

        String save(CompoundTag preview) {
            h.assertTrue(preview.contains("Drawing"), "preview refused " + preview.getString("Note"));
            var result = act(preview, Action.SAVE_DESIGN, 0);
            h.assertTrue(result.getString("Note").startsWith("Saved"), "save refused " + result.getString("Note"));
            var rows = SchematicShelf.catalog(owner).getList("Rows", 10);
            return rows.stream().map(CompoundTag.class::cast).filter(t -> t.getBoolean("PersonalMill"))
                .findFirst().orElseThrow().getString("Key");
        }

        ItemStack print(String key) {
            String reply = SchematicShelf.act(owner, table, "print", key);
            h.assertTrue(reply.startsWith("Personal blueprint"), reply);
            return owner.getInventory().items.stream().filter(s -> s.is(VillageBoardContent.BLUEPRINT.get()))
                .findFirst().orElseThrow();
        }

        CompoundTag place(ItemStack paper) {
            owner.setPos(Vec3.atBottomCenterOf(copy.local(1, 1, 0)));
            level.setBlockAndUpdate(copy.ground(), Blocks.STONE_BRICKS.defaultBlockState());
            h.assertTrue(Blueprints.place(owner, paper, copy.ground(), copy.forward()), "place");
            return Blueprints.active(ledger).getCompound(Blueprints.PAPER);
        }
    }

    @GameTest(template = "works_lot", batch = "personal_mills")
    public static void personalMillPinsPaperProjectAndShelfSeparately(GameTestHelper h) {
        var m = new Mill(h, 1);
        var roof = m.source.local(2, 4, 2);
        m.level.setBlockAndUpdate(roof, Blocks.SPRUCE_PLANKS.defaultBlockState());
        var first = m.save(m.preview(false));
        var sheet = m.print(first);
        var ticket = m.ledger.getCompound(Blueprints.ISSUED).getCompound(Blueprints.copy(sheet, m.owner.getUUID()).toString());
        var pinned = ticket.copy();
        m.level.setBlockAndUpdate(roof, Blocks.BRICKS.defaultBlockState());
        var second = m.save(m.preview(false));
        h.assertTrue(!first.equals(second) && pinned.equals(ticket), "revision changed existing paper");
        var reply = SchematicShelf.act(m.owner, m.table, "print", first);
        h.assertTrue(reply.contains("revision") && m.owner.getInventory().countItem(Items.INK_SAC) == 3
            && m.owner.getInventory().countItem(Items.PAPER) == 3, "stale print charged");
        var project = m.place(sheet);
        var active = project.copy();
        m.level.setBlockAndUpdate(roof, Blocks.BIRCH_PLANKS.defaultBlockState());
        m.save(m.preview(false));
        var plan = ConstructionPlan.read(m.level, project);
        h.assertTrue(project.equals(active) && project.getInt("Revision") == 1 && plan.cells().stream()
            .anyMatch(c -> c.sample().is(Blocks.SPRUCE_PLANKS)), "active build changed");
        h.assertTrue(SchematicShelf.catalog(m.owner).getList("Rows", 10).stream().map(CompoundTag.class::cast)
            .anyMatch(t -> t.getString("Key").equals("mill_house")), "lost standard drawing");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "personal_mills")
    public static void personalMillRejectsVisitorReplaysAndObstructedPassage(GameTestHelper h) {
        var m = new Mill(h, 1);
        var guest = VillageBoardGameTests.viewer(m.level, "Visitor");
        guest.setGameMode(GameType.SURVIVAL);
        guest.setPos(m.owner.position());
        guest.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ToolmakingContent.OMNI_TOOL.get()));
        Blueprints.learn(guest, "MILL_HOUSE", MILL_HOUSE.title);
        var source = m.site.data().copy();
        var preview = m.preview(false);
        h.assertTrue(preview.contains("Drawing") && !BuildingSession.act(guest,
            new BuildingSession.Request(Action.DESIGN, m.view(guest).getUUID("Session"), 0, "")).contains("Drawing"), "visitor capture");
        m.level.setBlockAndUpdate(m.source.local(2, 4, 1), Blocks.DARK_OAK_PLANKS.defaultBlockState());
        h.assertTrue(m.act(preview, Action.SAVE_DESIGN, 0).getString("Note").contains("changed")
            && m.act(preview, Action.SAVE_DESIGN, 0).isEmpty() && WorkshopDesign.revisions(m.owner).isEmpty(), "stale capture");
        var key = m.save(m.preview(false));
        h.assertTrue(!SchematicShelf.print(guest, m.table, key).startsWith("Personal blueprint")
            && WorkshopDesign.find(VillageCommissions.ledger(guest), key).isEmpty(), "private drawing leaked");
        var sheet = m.print(key);
        h.assertFalse(Blueprints.place(guest, sheet, m.source.ground(), Direction.SOUTH) || sheet.isEmpty(), "visitor used sheet");
        m.ledger.getCompound(Blueprints.LEARNED).remove("mill_house");
        m.level.setBlockAndUpdate(m.copy.ground(), Blocks.STONE_BRICKS.defaultBlockState());
        m.owner.setPos(Vec3.atBottomCenterOf(m.copy.local(1, 1, 0)));
        h.assertFalse(Blueprints.place(m.owner, sheet, m.copy.ground(), Direction.SOUTH) || sheet.isEmpty(), "lost unlock");
        Blueprints.learn(m.owner, "MILL_HOUSE", MILL_HOUSE.title);
        m.level.setBlockAndUpdate(m.source.local(2, 1, 0), Blocks.STONE.defaultBlockState());
        h.assertTrue(!m.preview(false).contains("Drawing") && source.equals(m.site.data()), "passage or original");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "personal_mills")
    public static void personalMillAdjustsFrameWithoutMovingClaim(GameTestHelper h) {
        var m = new Mill(h, 1);
        var ornament = m.source.local(4, 2, 2);
        m.level.setBlockAndUpdate(ornament, Blocks.RED_TERRACOTTA.defaultBlockState());
        var door = m.source.local(4, 1, 1);
        m.level.setBlockAndUpdate(door.below(), Blocks.STONE.defaultBlockState());
        var oak = Blocks.OAK_DOOR.defaultBlockState();
        m.level.setBlock(door, oak, 2);
        m.level.setBlockAndUpdate(door.above(), oak.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
        m.level.setBlockAndUpdate(ornament.above(), Blocks.CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, 3));
        var auto = m.preview(false);
        h.assertFalse(auto.getList("Bill", 8).toString().contains("Red Terracotta"), "unframed ornament");
        var box = BoundingBox.fromCorners(m.source.ground(), m.source.local(4, 5, 3));
        SurveyContent.frame(m.level, box, box.minY() + 1, "border");
        var framed = m.preview(true);
        h.assertTrue(framed.contains("Drawing") && framed.getList("Bill", 8).toString().contains("Red Terracotta"),
            "missing ornament " + framed.getString("Note"));
        String bill = framed.getList("Bill", 8).toString();
        h.assertTrue(bill.contains("1 × Oak Door") && bill.contains("3 × Candle"), "decoration bill " + bill);
        var replay = ConstructionPlan.read(m.level, framed.getCompound("Drawing"));
        h.assertTrue(replay.cells().stream().filter(c -> c.sample().is(Blocks.CANDLE)).anyMatch(c ->
            c.sample().getValue(BlockStateProperties.CANDLES) == 3 && c.properties().contains("candles")), "lost candles");
        var corner = new BlockPos(box.minX() - 1, box.minY() + 1, box.minZ() - 1);
        SurveyContent.apply(m.level, corner, "border", 1, 2, false);
        h.assertTrue(!m.preview(true).contains("Drawing") && WorkshopDesign.revisions(m.owner).isEmpty(), "cropped required roof");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "personal_mills")
    public static void personalMillBuilderPaysOnlyForDrawnParts(GameTestHelper h) {
        var m = new Mill(h, 1);
        var pipe = m.source.local(3, 0, 1);
        m.level.setBlockAndUpdate(pipe, SolarThermalContent.CONDUIT.get().defaultBlockState());
        ((CopperlineConduitEntity) m.level.getBlockEntity(pipe)).setFacade(Blocks.OAK_PLANKS.defaultBlockState());
        var preview = m.preview(false);
        var bill = preview.getList("Bill", 8).toString();
        h.assertTrue(bill.contains("1 × Oak Planks") && bill.contains("Conduit") && bill.contains("15 × Stone Bricks"),
            "covered bill " + bill);
        var ticket = m.place(m.print(m.save(preview)));
        var plan = ConstructionPlan.read(m.level, ticket);
        var utility = plan.cells().stream().filter(c -> c.cover() != null).findFirst().orElseThrow();
        var pos = m.copy.ground().offset(utility.offset());
        m.level.setBlockAndUpdate(pos, Blocks.OAK_PLANKS.defaultBlockState());
        h.assertFalse(utility.matches(m.level, pos), "cover alone counted as conduit");
        m.level.removeBlock(pos, false);
        var drawer = WorkshopPlanningGameTests.table(h, new BlockPos(17, 2, 2));
        var worker = ArtisanGolemGameTests.artisan(h, drawer, Direction.NORTH);
        var job = ConstructionJob.assign(m.owner, worker, drawer);
        h.assertTrue(job != null, "Builder permission");
        AdvancedWorksGameTests.put(drawer, "minecraft:stone_bricks", 15);
        AdvancedWorksGameTests.put(drawer, "minecraft:oak_planks", 1);
        AdvancedWorksGameTests.put(drawer, "create:millstone", 1);
        AdvancedWorksGameTests.put(drawer, "minecraft:dispenser", 1);
        for (int i = 0; i < 17; i++) job.advance(m.owner, worker, drawer);
        // The drawn stone is fitted. The cover waits for its conduit and an undrawn part is refused.
        h.assertTrue(drawer.physicalSupply(new ItemStack(Items.STONE_BRICKS)) == 1
            && drawer.physicalSupply(new ItemStack(AllBlocks.MILLSTONE.asItem())) == 0
            && drawer.physicalSupply(new ItemStack(Items.OAK_PLANKS)) == 1 && m.level.isEmptyBlock(pos)
            && drawer.physicalSupply(new ItemStack(Items.DISPENSER)) == 1, "wrong parts paid");
        m.level.setBlockAndUpdate(pos, SolarThermalContent.CONDUIT.get().defaultBlockState());
        var conduit = m.level.getBlockEntity(pos);
        h.assertFalse(utility.matches(m.level, pos), "bare utility counted as covered");
        job.advance(m.owner, worker, drawer);
        h.assertTrue(m.level.getBlockEntity(pos) == conduit && drawer.physicalSupply(new ItemStack(Items.OAK_PLANKS)) == 0,
            "cover replaced the conduit or went unpaid");
        h.assertTrue(utility.matches(m.level, pos), "cover fitting");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "personal_mills", timeoutTicks = 500)
    public static void personalMillRotatesLegacyDriveWithNoLiveControls(GameTestHelper h) {
        var m = new Mill(h, 2, false, Direction.EAST);
        var at = m.source.local(1, 2, 4);
        var shift = AllBlocks.GEARSHIFT.getDefaultState()
            .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, Direction.Axis.X);
        m.level.setBlockAndUpdate(at, shift);
        h.startSequence().thenWaitUntil(() -> {
            String problem = WorkshopTrial.check(m.level, m.source, new WorkshopPrint(MILL_HOUSE, 2, "water").target(false), false);
            h.assertTrue(problem.isEmpty(), problem);
        }).thenExecute(() -> {
            var key = m.save(m.preview(false));
            var drawing = WorkshopDesign.find(m.ledger, key);
            h.assertTrue(drawing.getInt("LayoutVersion") == 1, "raised stone lost");
            var plan = ConstructionPlan.read(m.level, drawing);
            for (var direction : Direction.Plane.HORIZONTAL) {
                var c = plan.oriented(direction).stream().filter(cell -> AllBlocks.GEARSHIFT.has(cell.sample()))
                    .findFirst().orElseThrow();
                h.assertTrue(c.offset().equals(BlockPos.ZERO.above(2).relative(direction, 4).relative(direction.getClockWise()))
                    && c.sample().getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS)
                    == direction.getAxis() && !c.properties().contains("powered"), "wrong shaft " + direction);
            }
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "personal_mills", timeoutTicks = 500)
    public static void personalMillRechecksEarnedRouteAndOmitsStoredStock(GameTestHelper h) {
        var m = new Mill(h, 4);
        var bin = (net.minecraft.world.level.block.entity.BarrelBlockEntity) m.level.getBlockEntity(m.source.local(3, 1, 2));
        bin.setItem(7, new ItemStack(Items.DIAMOND, 11));
        var tier = new WorkshopPrint(MILL_HOUSE, 4, "ore").target();
        h.startSequence().thenWaitUntil(() -> {
            String problem = WorkshopTrial.check(m.level, m.source, tier, false);
            h.assertTrue(problem.isEmpty(), problem);
        }).thenExecute(() -> {
            var key = m.save(m.preview(false));
            var paper = m.print(key);
            var saved = WorkshopDesign.find(m.ledger, key);
            h.assertTrue(!saved.toString().contains("diamond") && bin.countItem(Items.DIAMOND) == 11
                && !saved.contains("BuildingId") && !saved.contains("Builder"), "copied or spent stock or identity");
            m.site.data().putString("Branch", "crusher");
            h.assertTrue(SchematicShelf.print(m.owner, m.table, key).contains("Finish")
                && m.owner.getInventory().countItem(Items.INK_SAC) == 3, "spent on wrong route");
            m.level.setBlockAndUpdate(m.copy.ground(), Blocks.STONE_BRICKS.defaultBlockState());
            m.owner.setPos(Vec3.atBottomCenterOf(m.copy.local(1, 1, 0)));
            h.assertFalse(Blueprints.place(m.owner, paper, m.copy.ground(), Direction.SOUTH)
                || paper.isEmpty() || Blueprints.occupied(m.ledger), "placed locked paper");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "personal_mills", timeoutTicks = 500)
    public static void personalMillSecondSiteKeepsPowerButNoConfiguration(GameTestHelper h) {
        var m = new Mill(h, 2);
        var edited = m.source.local(3, 0, 2);
        m.level.setBlockAndUpdate(edited, Blocks.BRICKS.defaultBlockState());
        var original = m.site.data().copy();
        var tier = new WorkshopPrint(MILL_HOUSE, 2, "water").target();
        var ticket = new CompoundTag();
        h.startSequence().thenWaitUntil(() -> {
            String problem = WorkshopTrial.check(m.level, m.source, tier, false);
            h.assertTrue(problem.isEmpty(), problem);
        }).thenExecute(() -> {
            var key = m.save(m.preview(false));
            var sheet = m.print(key);
            ticket.merge(m.place(sheet));
            h.assertTrue(!ticket.getUUID("BuildingId").equals(m.site.id()) && !ticket.contains("Builder")
                && !ticket.contains("Ground") && !ticket.contains("Village"), "source identity leaked");
            var plan = ConstructionPlan.read(m.level, ticket);
            for (var c : plan.cells())
                if (!c.clearance() && !c.sample().is(Blocks.WATER))
                    m.level.setBlockAndUpdate(m.copy.ground().offset(c.offset()), c.sample());
            Blueprints.refresh(m.owner, Blueprints.active(m.ledger));
            h.assertTrue(Blueprints.occupied(m.ledger), "unpowered copy registered");
            for (var c : plan.cells())
                if (c.sample().is(Blocks.WATER) && c.sample().getFluidState().isSource())
                    m.level.setBlockAndUpdate(m.copy.ground().offset(c.offset()), c.sample());
        }).thenWaitUntil(() -> {
            String problem = WorkshopTrial.check(m.level, m.copy, tier, false);
            h.assertTrue(problem.isEmpty(), problem);
        }).thenExecute(() -> {
            Blueprints.refresh(m.owner, Blueprints.active(m.ledger));
            var registry = VillageCommissions.Villages.in(m.level);
            var other = registry.workshop(ticket.getUUID("BuildingId"));
            h.assertTrue(other.getInt("Stage") == 2
                && m.level.getBlockState(m.copy.local(3, 0, 2)).is(Blocks.BRICKS)
                && WorkshopTrial.check(m.level, m.copy, tier, false).isEmpty(), "incomplete copy " + Blueprints.active(m.ledger));
            var loaded = VillageCommissions.Villages.load(registry.save(new CompoundTag(), m.level.registryAccess()),
                m.level.registryAccess());
            h.assertTrue(loaded.millAt(m.site.machine()).equals(original)
                && loaded.millAt(WorkshopPlan.anchor(m.copy, MILL_HOUSE)).equals(other)
                && m.level.getBlockState(edited).is(Blocks.BRICKS), "changed original on reload");
        }).thenSucceed();
    }
}
