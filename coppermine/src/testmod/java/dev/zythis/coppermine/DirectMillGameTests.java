package dev.zythis.coppermine;

import static dev.zythis.coppermine.VillageBlueprint.MILL_HOUSE;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class DirectMillGameTests {
    @GameTest(template = "works_lot", batch = "construction_workshops", timeoutTicks = 3600)
    public static void directMillOreFoundryByHand(GameTestHelper h) {
        new Build(h, MILL_HOUSE, 5, "ore").run();
    }

    @GameTest(template = "works_lot", batch = "construction_workshops", timeoutTicks = 3600)
    public static void directMillRollFoundryWithBuilder(GameTestHelper h) {
        new Build(h, MILL_HOUSE, 5, "crusher").run();
    }

    @GameTest(template = "works_lot", batch = "construction_workshops")
    public static void directMillRejectsOtherBuildersAndUnpaidPrints(GameTestHelper h) {
        var level = h.getLevel();
        var lot = WorkshopLot.of(MILL_HOUSE, h.absolutePos(new BlockPos(9, 1, 8)), Direction.SOUTH, true);
        var player = VillageBoardGameTests.viewer(level, "MillPrinter");
        var other = VillageBoardGameTests.viewer(level, "MillNeighbor");
        var at = lot.ground().north(2).above();
        player.setPos(Vec3.atBottomCenterOf(lot.ground().above()));
        level.setBlockAndUpdate(at, SurveyContent.TABLE.get().defaultBlockState());
        var inventory = player.getInventory();
        var ledger = VillageCommissions.ledger(player);
        inventory.add(new ItemStack(Items.PAPER));
        inventory.add(new ItemStack(Items.INK_SAC));
        var drawing = new WorkshopPrint(MILL_HOUSE, 5, "ore");
        var project = new CompoundTag();
        lot.record(other, MILL_HOUSE, project, "");
        var site = VillageCommissions.Villages.in(level).millAt(WorkshopPlan.anchor(lot, MILL_HOUSE));
        site.putInt("Stage", 5);
        site.putString("Branch", "ore");
        Blueprints.learn(player, "mill_house", MILL_HOUSE.title);
        String denied = SchematicShelf.act(player, at, "print", drawing.key());
        h.assertTrue(!denied.isEmpty() && !denied.startsWith("Personal blueprint")
            && inventory.countItem(Items.PAPER) == 1 && inventory.countItem(Items.INK_SAC) == 1
            && ledger.getCompound(Blueprints.ISSUED).isEmpty(), "borrowed a neighbor's tier");
        site.putUUID("Builder", player.getUUID());
        h.assertTrue(drawing.lock(player).isEmpty() && !new WorkshopPrint(MILL_HOUSE, 5, "crusher").lock(player).isEmpty(),
            "branch evidence leaked");
        var unknown = drawing.drawing();
        unknown.putString(WorkshopPrint.KEY, "mill_house@6_ore");
        h.assertTrue(ConstructionPlan.read(level, unknown) == null, "unknown tier fell back to the starter");
        site.putString("Dimension", "minecraft:the_nether");
        h.assertFalse(drawing.lock(player).isEmpty(), "foreign registration counted");
        site.putString("Dimension", level.dimension().location().toString());
        inventory.removeItemNoUpdate(inventory.findSlotMatchingItem(new ItemStack(Items.INK_SAC)));
        h.assertTrue(SchematicShelf.act(player, at, "print", drawing.key()).contains("ink")
            && inventory.countItem(Items.PAPER) == 1 && ledger.getCompound(Blueprints.ISSUED).isEmpty(),
            "partial printing debit");
        inventory.add(new ItemStack(Items.INK_SAC));
        h.assertTrue(SchematicShelf.act(player, at, "print", drawing.key()).startsWith("Personal blueprint"), "restock");
        var sheet = inventory.items.stream().filter(s -> s.is(VillageBoardContent.BLUEPRINT.get())).findFirst().orElseThrow();
        site.putString("Branch", "crusher");
        var ground = lot.ground().east(9);
        level.setBlockAndUpdate(ground, Blocks.STONE_BRICKS.defaultBlockState());
        player.setPos(Vec3.atBottomCenterOf(ground.above()));
        h.assertFalse(Blueprints.place(player, sheet, ground, Direction.SOUTH) || sheet.isEmpty(),
            "stale entitlement consumed paper or started an unearned branch");
        h.succeed();
    }

    static final class Build {
        final GameTestHelper h;
        final ServerLevel level;
        final ServerPlayer player;
        final VillageBlueprint family;
        final int end;
        final String route;
        final WorkshopLot first, other;
        final BlockPos table;
        final Map<Item, Integer> spent = new HashMap<>();
        CompoundTag record, original, ticket;

        Build(GameTestHelper h, VillageBlueprint family, int end) {
            this(h, family, end, WorkshopPlan.specialty(family));
        }

        Build(GameTestHelper h, VillageBlueprint family, int end, String route) {
            this.route = route;
            this.h = h;
            level = h.getLevel();
            this.family = family;
            this.end = end;
            first = WorkshopLot.of(family, h.absolutePos(new BlockPos(9, 1, 8)), Direction.SOUTH, mill());
            other = WorkshopLot.of(family, first.ground().east(9), Direction.SOUTH, mill());
            player = VillageBoardGameTests.viewer(level, "Dir" + family.ordinal() + end + route);
            player.setGameMode(GameType.SURVIVAL);
            player.setPos(Vec3.atBottomCenterOf(first.local(family == VillageBlueprint.PRESS_HOUSE || family == VillageBlueprint.MIX_HOUSE || family == VillageBlueprint.SAWMILL ? 2 : 1, 1, 0)));
            table = first.ground().north(2).above();
            level.setBlockAndUpdate(table, SurveyContent.TABLE.get().defaultBlockState());
            Blueprints.learn(player, family.name(), family.title);
            player.getInventory().add(new ItemStack(Items.PAPER, 2));
            player.getInventory().add(new ItemStack(Items.INK_SAC, 2));
        }

        boolean mill() { return family == VillageBlueprint.MILL_HOUSE; }

        CompoundTag ledger() { return VillageCommissions.ledger(player); }

        WorkshopPlan tier(int stage) {
            return WorkshopPlan.of(family, stage, stage == 2 ? "water" : stage == 3 ? "automatic" : route, mill());
        }

        CompoundTag anchor(WorkshopLot lot, String key) {
            String reply = SchematicShelf.act(player, table, "print", key);
            h.assertTrue(reply.startsWith("Personal blueprint"), reply);
            var sheet = player.getInventory().items.stream()
                .filter(i -> i.is(VillageBoardContent.BLUEPRINT.get())).findFirst().orElseThrow();
            if (lot == other)
                h.assertTrue(!Blueprints.place(player, sheet, first.ground(), first.forward()) && !sheet.isEmpty(),
                    "direct print overlapped its source");
            player.setPos(Vec3.atBottomCenterOf(lot.local(family == VillageBlueprint.PRESS_HOUSE || family == VillageBlueprint.MIX_HOUSE || family == VillageBlueprint.SAWMILL ? 2 : 1, 1, 0)));
            level.setBlockAndUpdate(lot.ground(), Blocks.STONE_BRICKS.defaultBlockState());
            h.assertTrue(Blueprints.place(player, sheet, lot.ground(), lot.forward()), "anchor " + key);
            return Blueprints.active(ledger()).getCompound(Blueprints.PAPER);
        }

        // Stage the hand fittings. Count physical additions, including the clicked corner, only once.
        void starter() {
            var paper = anchor(first, drawing(2).design());
            var plan = ConstructionPlan.read(level, paper);
            for (var cell : plan.cells()) {
                if (cell.clearance()) continue;
                level.setBlockAndUpdate(first.ground().offset(cell.offset()), cell.sample());
                spent.merge(cell.symbol() == 'U' ? Items.WATER_BUCKET : cell.sample().getBlock().asItem(), 1, Integer::sum);
            }
            Blueprints.refresh(player, Blueprints.active(ledger()));
            record = VillageCommissions.Villages.in(level).workshop(paper.getUUID("BuildingId"));
            h.assertTrue(record.getInt("Stage") == 1, "starter inspection");
            player.getInventory().selected = 8;
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
        }

        void choose(int action) {
            var menu = MillUpgrade.open(player, WorkshopPlan.anchor(first, family), route);
            h.assertTrue(menu.hasUUID("Token") && MillUpgrade.choose(player,
                new MillUpgrade.Choice(menu.getUUID("Token"), action)), "upgrade action " + action + " at " + record.getInt("Stage"));
        }

        void extend(int stage) {
            choose(-1);
            var plan = tier(stage);
            var survey = WaterMillPlan.survey(level, first, plan);
            var cells = plan.plan().cells();
            for (int i = 0; i < survey.size(); ++i) {
                var row = survey.getCompound(i);
                String kind = row.getString("State");
                if (kind.equals("keep")) continue;
                var cell = cells.get(i);
                if (kind.equals("swap")) {
                    var at = first.ground().offset(cell.offset());
                    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE_PICKAXE));
                    h.assertTrue(stage == 2 && player.gameMode.destroyBlock(at), "recover starter crank");
                    var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(1));
                    h.assertTrue(drops.size() == 1 && drops.getFirst().getItem().is(AllBlocks.HAND_CRANK.asItem())
                        && spent.remove(AllBlocks.HAND_CRANK.asItem()) == 1, "expected one returned crank");
                    if (family == VillageBlueprint.PRESS_HOUSE || family == VillageBlueprint.MIX_HOUSE
                            || family == VillageBlueprint.SAWMILL || family == VillageBlueprint.WASH_HOUSE) {
                        // A loose crank on the Depot or in the Basin correctly blocks the first paste.
                        var crank = drops.getFirst();
                        crank.setNoPickUpDelay();
                        crank.playerTouch(player);
                        h.assertTrue(crank.isRemoved() && player.getInventory().countItem(AllBlocks.HAND_CRANK.asItem()) == 1,
                            "pick up the returned crank before commissioning");
                    }
                    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
                } else h.assertTrue(kind.equals("add"), "unexpected obstruction " + row);
                if (cell.symbol() != 'f')
                    spent.merge(cell.symbol() == 'U' ? Items.WATER_BUCKET : cell.sample().getBlock().asItem(), 1, Integer::sum);
            }
            install(first, plan);
        }

        WorkshopPrint drawing(int stage) {
            return new WorkshopPrint(family, stage, tier(stage).branch());
        }

        void install(WorkshopLot lot, WorkshopPlan plan) {
            WorkshopMillTowerGameTests.extend(h, lot, plan);
            configure(lot, plan);
        }

        void configure(WorkshopLot lot, WorkshopPlan plan) {
            if (mill()) configureMill(lot, plan.stage());
            else for (var proof : plan.proofs()) {
                if (level.getBlockEntity(proof.at(lot)) instanceof HydraulicWashingChamberEntity washer)
                    washer.tank().fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE);
            }
        }

        void configureMill(WorkshopLot lot, int stage) {
            if (stage == 4 && route.equals("crusher"))
                ((MillingColumnEntity) level.getBlockEntity(lot.local(5, 11, 5))).setOrder(MillingColumnEntity.GRAVEL);
            if (stage != 5) return;
            var washer = (HydraulicWashingChamberEntity) level.getBlockEntity(lot.local(5, 5, 5));
            washer.tank().fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE);
            var chute = (PrecisionExtractorEntity) level.getBlockEntity(lot.local(5, 6, 5));
            String[] metals = route.equals("crusher") ? new String[]{"iron", "copper", "zinc"} : new String[]{"iron"};
            for (int i = 0; i < metals.length; ++i)
                chute.policy.ghosts[i] = new ItemStack(AdvancedWorksGameTests.item("coppermine:" + metals[i] + "_fines"));
            chute.policy.amount = 8;
            chute.changed();
        }

        void checkBill(int stage) {
            var drawing = drawing(stage);
            var rows = SchematicShelf.catalog(player).getList("Rows", 10);
            var entry = rows.stream().map(CompoundTag.class::cast)
                .filter(row -> drawing.key().equals(row.getString("Key"))).findFirst().orElseThrow();
            h.assertTrue(entry.getString("Lock").isEmpty(), "completed tier still locked");
            var earned = WorkshopPrint.earned(player);
            for (var option : WorkshopPrint.OPTIONS)
                h.assertTrue(earned.contains(option) == (option.family() == family && option.tier() <= stage
                    && (option.tier() <= 3 || option.branch().equals(route))),
                    "wrong family or tier granted at " + stage + " for " + option);
            var bill = entry.getList("Materials", 8);
            var cells = ConstructionPlan.read(level, drawing.drawing()).cells();
            checkParts(first, cells);
            int total = 0;
            for (var line : bill) {
                String label = line.getAsString();
                if (label.contains(" × ")) total += Integer.parseInt(label.split(" × ")[0]);
            }
            h.assertTrue(total == spent.values().stream().mapToInt(i -> i).sum()
                && !bill.toString().toLowerCase(java.util.Locale.ROOT).contains("crank"), "bill " + bill);
            boolean fill = family == VillageBlueprint.WASH_HOUSE && stage >= 4
                || stage == 5 && (mill() || family == VillageBlueprint.BLAST_HOUSE);
            h.assertTrue(fill == bill.toString().contains("water bucket for the washer"), "washer water");
            if (mill() && end == 5) LogUtils.getLogger().info("MILL_COPY {} tier {} net {}", route, stage, total);
            else if (stage == end) LogUtils.getLogger().info("DIRECT_WORKSHOP {} {} tier {} net {}", family, drawing.branch(), stage, total);
        }

        void checkParts(WorkshopLot lot, java.util.List<ConstructionPlan.Cell> cells) {
            var installed = new HashMap<Item, Integer>();
            for (var cell : cells) {
                if (cell.clearance() || cell.symbol() == 'f') continue;
                var block = level.getBlockState(lot.ground().offset(cell.offset())).getBlock();
                installed.merge(cell.symbol() == 'U' ? Items.WATER_BUCKET : block.asItem(), 1, Integer::sum);
            }
            h.assertTrue(installed.equals(spent), "different costs " + installed + " / " + spent);
        }

        BarrelBlockEntity outlet(WorkshopLot lot) {
            if (mill()) return barrel(lot, 3, 1);
            if (family == VillageBlueprint.PRESS_HOUSE)
                return (BarrelBlockEntity) level.getBlockEntity(lot.local(-1, 1, 0));
            int depth = family == VillageBlueprint.SAWMILL ? 5 : 0;
            return (BarrelBlockEntity) level.getBlockEntity(lot.local(1, 1, depth));
        }

        private boolean drawnHearth;

        void runWithDrawnHearth() {
            drawnHearth = true;
            run();
        }

        void direct() {
            original = record.copy();
            if (end >= 3) outlet(first).setItem(20, new ItemStack(Items.DIAMOND, 2));
            ticket = anchor(other, drawing(end).key());
            h.assertFalse(record.getUUID("BuildingId").equals(ticket.getUUID("BuildingId")), "reused registration");
            // Exercise both paths for each family. A Builder only supplies paid shell blocks.
            if (mill() ? route.equals("crusher") : end % 2 == 0) useBuilder();
            var plot = Blueprints.active(ledger());
            h.assertTrue(Blueprints.cells(player, plot).equals(tier(end).oriented(other)), "wrong direct layout");
            // Match the upgraded starter's cold floor for the equal-cost comparison.
            if (!drawnHearth && (family == VillageBlueprint.PRESS_HOUSE || family == VillageBlueprint.MIX_HOUSE) && end >= 3)
                level.setBlockAndUpdate(other.local(family == VillageBlueprint.MIX_HOUSE ? 1 : -1, 0, 2), Blocks.STONE_BRICKS.defaultBlockState());
            WorkshopMillTowerGameTests.extend(h, other, tier(end));
            if (drawnHearth) {
                // The shelf quotes a minimum floor. Compare the as-drawn copy with a real cold refit
                // after checking that refit's full bill and before counting every installed copy part.
                var heater = SolarThermalContent.HEARTH.get();
                h.assertTrue(family == VillageBlueprint.MIX_HOUSE && end == 3
                    && level.getBlockState(first.local(1, 0, 2)).is(Blocks.STONE_BRICKS)
                    && level.getBlockState(other.local(1, 0, 2)).is(heater)
                    && !spent.containsKey(heater.asItem()) && spent.values().stream().mapToInt(i -> i).sum() == 120,
                    "III must keep an old floor and illustrate one Hearth on a clear site");
                spent.merge(Items.STONE_BRICKS, -1, Integer::sum);
                spent.put(heater.asItem(), 1);
            }
            Blueprints.refresh(player, plot);
            h.assertTrue(site().isEmpty() && plot.contains(Blueprints.PAPER), "registered before live drive check");
            if (mill() && end == 5) configureMill(other, 4);
            configure(other, tier(end));
        }

        BarrelBlockEntity barrel(WorkshopLot lot, int right, int height) {
            return (BarrelBlockEntity) level.getBlockEntity(lot.local(right, height, 2));
        }

        CompoundTag site() {
            return VillageCommissions.Villages.in(level).workshop(ticket.getUUID("BuildingId"));
        }

        void useBuilder() {
            var drawer = WorkshopPlanningGameTests.table(h, new BlockPos(17, 2, 2));
            var worker = ArtisanGolemGameTests.artisan(h, drawer, Direction.NORTH);
            // Choose a cold floor where the drawing shows a heater.
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.STONE_BRICKS));
            var job = ConstructionJob.assign(player, worker, drawer);
            h.assertTrue(job != null, "construction permission");
            var stock = new ItemStack(Items.STONE_BRICKS);
            AdvancedWorksGameTests.put(drawer, "minecraft:stone_bricks", 1);
            job.advance(player, worker, drawer);
            h.assertTrue(drawer.physicalSupply(stock) == 0 && floors() == 2, "expected one paid floor");
            job.advance(player, worker, drawer);
            h.assertTrue(floors() == 2 && site().isEmpty(), "built from empty stock");
            h.assertTrue(Blueprints.recover(player) == 1 && floors() == 2 && site().isEmpty()
                && Blueprints.place(player, Blueprints.find(player, ticket), other.ground(), other.forward()), "recover and resume");
            int count = (int) tier(end).plan().cells().stream().filter(c -> "FZ".indexOf(c.symbol()) >= 0).count();
            AdvancedWorksGameTests.put(drawer, "minecraft:stone_bricks", count - 2);
            h.assertTrue(job.advance(player, worker, drawer) == null && drawer.physicalSupply(stock) == count - 2,
                "stale permission spent on recovered sheet");
            var resumed = ConstructionJob.assign(player, worker, drawer);
            var restored = ConstructionJob.read(resumed.save());
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            for (int i = 0; i < count - 2; ++i) restored.advance(player, worker, drawer);
            h.assertTrue(floors() == count && drawer.physicalSupply(stock) == 0 && site().isEmpty(), "paid twice or finished early");
            var machine = level.getBlockState(WorkshopPlan.anchor(first, family)).getBlock().asItem();
            AdvancedWorksGameTests.put(drawer, BuiltInRegistries.ITEM.getKey(machine).toString(), 1);
            // A part this drawing never names stays put. The drawn machine is placed once and paid for once.
            AdvancedWorksGameTests.put(drawer, "minecraft:dispenser", 1);
            restored.advance(player, worker, drawer);
            restored.advance(player, worker, drawer);
            h.assertTrue(drawer.physicalSupply(new ItemStack(machine)) == 0 && drawer.physicalSupply(new ItemStack(Items.DISPENSER)) == 1
                && level.getBlockState(WorkshopPlan.anchor(other, family)).is(net.minecraft.world.level.block.Block.byItem(machine))
                && site().isEmpty(), "paid machinery placement");
        }

        long floors() {
            return tier(end).plan().cells().stream().filter(c -> "FZ".indexOf(c.symbol()) >= 0
                && level.getBlockState(other.ground().offset(c.offset())).is(Blocks.STONE_BRICKS)).count();
        }

        void commission(java.util.UUID id) {
            if (family == VillageBlueprint.MIX_HOUSE) MixingOrderGameTests.commission(h, player, id);
            else if (family == VillageBlueprint.SAWMILL) SawmillServiceGameTests.commission(h, player, id);
            else if (family == VillageBlueprint.WASH_HOUSE)
                WashCommissionGameTests.commission(h, player, id, id.equals(record.getUUID("BuildingId")));
            else PressingHouseGameTests.commission(h, player, id);
        }

        void finish() {
            if (tier(end).routes() != null) {
                Blueprints.refresh(player, Blueprints.active(ledger()));
                commission(ticket.getUUID("BuildingId"));
            }
            Blueprints.refresh(player, Blueprints.active(ledger()));
            var copy = site();
            h.assertTrue(copy.getInt("Stage") == end, WorkshopTrial.check(level, other, tier(end), false));
            h.assertTrue(copy.getString("Branch").equals(tier(end).branch()) && copy.getLong("Ground") == other.ground().asLong()
                && !copy.getBoolean("Commissioned") && copy.getUUID("Builder").equals(player.getUUID())
                && !Blueprints.occupied(ledger()) && !ledger().contains("Paid") && player.totalExperience == 0
                && BuilderSkill.marks(player) == 0 && !Copperline.data(player).getCompound("Building").contains("Reserves"),
                "wrong owner, reward or registration");
            h.assertTrue(record.equals(original) && (end < 3 || outlet(first).countItem(Items.DIAMOND) == 2
                && outlet(other).isEmpty()), "changed or copied the source");
            checkParts(other, ConstructionPlan.read(level, ticket).cells());
            var saved = VillageCommissions.Villages.in(level).save(new CompoundTag(), level.registryAccess());
            var reloaded = VillageCommissions.Villages.load(saved.copy(), level.registryAccess());
            h.assertTrue(reloaded.workshopAt(WorkshopPlan.anchor(first, family), family).equals(original)
                && reloaded.workshopAt(WorkshopPlan.anchor(other, family), family).equals(copy), "lost site after reload");
            if (!mill() || end != 5) return;
            var outlet = (PrecisionExtractorEntity) level.getBlockEntity(other.local(2, 1, 2));
            outlet.policy.ghosts[0] = new ItemStack(com.simibubi.create.AllItems.WHEAT_FLOUR.get());
            outlet.changed();
            barrel(other, -1, 1).setItem(0, new ItemStack(Items.WHEAT));
            ((BarrelBlockEntity) level.getBlockEntity(other.local(6, 4, 5))).setItem(0, new ItemStack(Items.CHARCOAL, 8));
        }

        void batch() {
            var goods = (BarrelBlockEntity) level.getBlockEntity(other.local(5, 1, 5));
            h.assertTrue(goods.countItem(Items.IRON_NUGGET) > 0 && barrel(other, -1, 1).isEmpty()
                && barrel(other, 3, 1).countItem(com.simibubi.create.AllItems.WHEAT_FLOUR.get()) > 0, "iron and flour");
        }

        void run() {
            var sequence = h.startSequence().thenExecute(this::starter);
            for (int i = 2; i <= end; ++i) {
                int stage = i;
                sequence.thenExecute(() -> extend(stage)).thenWaitUntil(() -> {
                    String issue = WorkshopTrial.check(level, first, tier(stage), false);
                    h.assertTrue(issue.isEmpty(), issue);
                }).thenExecute(() -> {
                    if (tier(stage).routes() != null) {
                        var review = MillUpgrade.open(player, WorkshopPlan.anchor(first, family), route);
                        h.assertTrue(review.hasUUID("Token"), "cannot open stage " + stage);
                        commission(record.getUUID("BuildingId"));
                    }
                    choose(21);
                    h.assertTrue(record.getInt("Stage") == stage, "staged finish " + stage);
                    checkBill(stage);
                    if (tier(stage).routes() != null && stage >= 3) {
                        var view = MillUpgrade.open(player, WorkshopPlan.anchor(first, family), route);
                        h.assertTrue((view.contains("Bench") == (family == VillageBlueprint.PRESS_HOUSE)) && !view.contains("Fitting") && !view.contains("Parts"),
                            family + " wrong bench or fitting at " + stage);
                        if (stage < 5) h.assertFalse(MillUpgrade.choose(player,
                            new MillUpgrade.Choice(view.getUUID("Token"), MillUpgrade.FIT_PAIR)), "fit pair with upgrade token");
                    }
                });
            }
            sequence.thenExecute(this::direct).thenWaitUntil(() -> {
                String issue = WorkshopTrial.check(level, other, tier(end), false);
                h.assertTrue(issue.isEmpty(), issue);
            }).thenExecute(this::finish);
            if (mill() && end == 5) sequence.thenWaitUntil(this::batch);
            sequence.thenSucceed();
        }
    }
}
