package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.saw.SawBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ConduitDomain.ITEM;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class DualCasingGameTests {
    private static final ResourceLocation RECIPE = ResourceLocation.parse("create:item_application/brass_casing_from_log");

    /** Completed Tier III lines, configured outlets and a personal order. Only raw materials enter the two lines. */
    private static final class Yard {
        final GameTestHelper h;
        final ServerLevel level;
        final WorkshopStreetGameTests.Line wood;
        final MixingHouseGameTests.Line metal;
        final BarrelBlockEntity mixSupply, mixGoods;
        final SawBlockEntity saw;
        final DepotBlockEntity depot;
        final BasinBlockEntity basin;
        final KineticBlockEntity mixer;
        final BlockPos burner;
        final CopperlineConduitEntity brassRoute;
        final ArtisanGolemEntity worker;
        final ProjectTableEntity table;
        final ServerPlayer player;
        final ItemStack log = new ItemStack(Items.STRIPPED_OAK_LOG);
        final ItemStack brass = AllItems.BRASS_INGOT.asStack();
        final ItemStack casing = AllBlocks.BRASS_CASING.asStack();
        int kept;

        Yard(GameTestHelper h) {
            this.h = h;
            level = h.getLevel();
            var front = WorkshopLot.of(VillageBlueprint.SAWMILL, h.absolutePos(new BlockPos(11, 4, 5)), SOUTH);
            var back = WorkshopLot.of(VillageBlueprint.MIX_HOUSE, front.local(0, 0, 9), SOUTH);
            h.assertFalse(front.bounds().intersects(back.bounds()), "overlapping lots");
            wood = WorkshopStreetGameTests.manualSaw(h, front, log.getItem());
            metal = new MixingHouseGameTests.Line(h, back);
            metal.grow(3);
            metal.filter();
            mixSupply = metal.barrel(true);
            mixGoods = metal.barrel(false);
            saw = (SawBlockEntity) level.getBlockEntity(front.local(1, 1, 2));
            depot = (DepotBlockEntity) level.getBlockEntity(front.local(1, 1, 3));
            burner = back.local(1, 0, 2);
            basin = (BasinBlockEntity) level.getBlockEntity(burner.above());
            mixer = (KineticBlockEntity) level.getBlockEntity(burner.above(3));
            level.setBlockAndUpdate(burner, AllBlocks.BLAZE_BURNER.getDefaultState()
                .setValue(BlazeBurnerBlock.HEAT_LEVEL, HeatLevel.SMOULDERING));

            var at = front.local(1, 1, 7);
            for (var pos : new BlockPos[]{at, at.north(), at.south(), at.east(), at.east(2)})
                h.assertTrue(level.isEmptyBlock(pos), "would replace workshop at " + pos);
            player = VillageBoardGameTests.viewer(level, "Builder");
            player.setGameMode(GameType.SURVIVAL);
            player.setShiftKeyDown(false);
            // Put the Artisan down first so its rear shaft remains free for the mill.
            if (level.isEmptyBlock(at.east().below()))
                level.setBlockAndUpdate(at.east().below(), Blocks.STONE_BRICKS.defaultBlockState());
            player.setPos(Vec3.atBottomCenterOf(at));
            player.setYRot(EAST.toYRot());
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ArtisanGolemContent.ITEM.get()));
            click(at.east().below(), Vec3.atBottomCenterOf(at.east()).add(0, -.05, 0));
            worker = (ArtisanGolemEntity) level.getBlockEntity(at.east());
            h.assertTrue(worker != null && worker.facing() == WEST && player.getMainHandItem().isEmpty(), "Artisan orientation");
            player.setPos(Vec3.atBottomCenterOf(at.west()));
            level.setBlockAndUpdate(at, ProjectTableContent.BLOCK.get().defaultBlockState());
            table = (ProjectTableEntity) level.getBlockEntity(at);
            route(NORTH, wood.goods());
            brassRoute = route(SOUTH, mixGoods);
            level.setBlockAndUpdate(at.east(2), WaterMillContent.ADVANCED_COMPACT.get().defaultBlockState()
                .setValue(CompactWaterMillBlock.HORIZONTAL_AXIS, Direction.Axis.X));
            player.setPos(Vec3.atBottomCenterOf(at.east(2).north()));
            click(at.east(2), Vec3.atCenterOf(at.east(2)));
            h.assertTrue(player.containerMenu instanceof CompactWaterMillMenu menu
                && menu.clickMenuButton(player, CompactWaterMillMenu.buttonFor(64)), "mill speed");
            player.closeContainer();
        }

        void click(BlockPos pos, Vec3 target) {
            var hit = level.clip(new ClipContext(player.getEyePosition(), target,
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
            h.assertTrue(hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos)
                && player.canInteractWithBlock(pos, 0), "unreachable " + pos + " hit " + hit.getType() + " " + hit.getBlockPos());
            var result = player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
            h.assertTrue(result.consumesAction(), "use " + pos + " " + result);
        }

        CopperlineConduitEntity route(Direction from, BarrelBlockEntity goods) {
            var pipe = table.getBlockPos().relative(from);
            h.assertTrue(pipe.relative(from).equals(goods.getBlockPos()), "wrong barrel " + from + " expected " + pipe.relative(from) + " got " + goods.getBlockPos());
            level.setBlockAndUpdate(pipe, SolarThermalContent.CONDUIT.get().defaultBlockState());
            var conduit = (CopperlineConduitEntity) level.getBlockEntity(pipe);
            player.setPos(Vec3.atBottomCenterOf(pipe.west()));
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ToolmakingContent.OMNI_TOOL.get()));
            click(pipe, Vec3.atBottomCenterOf(pipe).add(0, .36, 0));
            h.assertTrue(player.containerMenu instanceof ConduitMenu menu && menu.domain() == ITEM
                && menu.clickMenuButton(player, from.ordinal()) && menu.clickMenuButton(player, ConduitMenu.EXTRACT)
                && menu.clickMenuButton(player, from.getOpposite().ordinal()) && menu.clickMenuButton(player, ConduitMenu.INSERT),
                "item route " + from);
            player.closeContainer();
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            return conduit;
        }

        // A storage kit replaces the block entity. Never read the detached barrel.
        Container current(BarrelBlockEntity original) {
            return (Container) level.getBlockEntity(original.getBlockPos());
        }

        void upgradePorts() {
            for (var barrel : new BarrelBlockEntity[]{wood.supply(), wood.goods(), mixSupply, mixGoods}) {
                var pos = barrel.getBlockPos();
                var facing = barrel.getBlockState().getValue(BarrelBlock.FACING);
                h.assertTrue(StorageUpgrade.upgrade(level, pos, StorageTier.COPPER) == StorageUpgrade.Result.UPGRADED
                    && current(barrel).getContainerSize() == 45
                    && level.getBlockState(pos).getValue(TieredBarrelBlock.FACING) == facing, "storage swap " + pos);
            }
        }

        void coldBatch() {
            var in = basin.getInputInventory();
            int copper = 0, zinc = 0;
            for (int i = 0; i < in.getSlots(); i++) {
                var stack = in.getStackInSlot(i);
                if (stack.is(Items.COPPER_INGOT)) copper += stack.getCount();
                if (stack.is(AllItems.ZINC_INGOT.get())) zinc += stack.getCount();
            }
            h.assertTrue(WorkshopHeat.at(level, burner) == HeatLevel.SMOULDERING
                && copper == 1 && zinc == 1 && current(mixSupply).isEmpty() && MixingOrderGameTests.idle(h, metal.lot), trace());
        }

        void ready() {
            var issue = WorkshopDrive.issue(level, wood.lot(), VillageBlueprint.SAWMILL);
            h.assertTrue(issue.isEmpty() && wood.out().policy.matches(log)
                && level.getBlockEntity(wood.in().getBlockPos()) == wood.in()
                && level.getBlockEntity(wood.out().getBlockPos()) == wood.out()
                && wood.in().buffered() == 0 && wood.out().buffered() == 0 && saw.inventory.isEmpty(),
                "waiting for saw " + issue);
            metal.ready();
            h.assertTrue(Math.abs(worker.getSpeed()) == 64 && Math.abs(saw.getSpeed()) == 8 && Math.abs(mixer.getSpeed()) == 32
                && table.getBlockPos().equals(worker.locateCandidateWorkstationPos()), trace());
        }

        void start(boolean reserve) {
            if (reserve) {
                worker.tool.setStackInSlot(0, new ItemStack(Items.IRON_AXE));
                h.assertTrue(table.depositDrawer(-1, new ItemStack(Items.OAK_LOG), false).isEmpty(), "spare log");
                kept = 64;
                for (var s : new ItemStack[]{log, brass}) {
                    h.assertTrue(table.depositDrawer(-1, s.copyWithCount(kept), false).isEmpty()
                        && table.setReserveStacks(s, 1), "reserve one stack");
                }
            }
            check(0, 0, 0);
            // Stage the same unpinned target as a JEI drop. No sample item enters stock.
            worker.selectPlayerPolicy(casing);
            worker.commission(player);
            worker.select(casing, null);
            order();
            current(mixSupply).setItem(0, new ItemStack(Items.COPPER_INGOT));
            current(mixSupply).setItem(1, AllItems.ZINC_INGOT.asStack());
            wood.in().policy.redstone = ExtractionPolicy.Redstone.WITH_SIGNAL;
            wood.supply().setItem(0, new ItemStack(Items.OAK_LOG));
        }

        void order() {
            var pos = worker.getBlockPos();
            h.assertTrue(level.isEmptyBlock(pos.north()) && level.isEmptyBlock(pos.north().above()), "worker access");
            player.setPos(Vec3.atBottomCenterOf(pos.north()));
            click(pos, Vec3.atBottomCenterOf(pos).add(0, .06, 0)); // aim into the solid base
            h.assertTrue(player.containerMenu instanceof ArtisanGolemMenu menu
                && menu.clickMenuButton(player, WorkerProductionMenu.OPEN)
                && player.containerMenu instanceof WorkerProductionMenu, "open personal order");
            var editor = (WorkerProductionMenu) player.containerMenu;
            h.assertTrue(editor.target.is(casing.getItem()), "wrong target");
            editor.apply(player, ProductionSettings.NEW_ORDER);
            h.assertTrue(player.containerMenu instanceof ArtisanGolemMenu, "Apply did not return to the Artisan");
            player.closeContainer();
            h.assertTrue(worker.mode() == ArtisanGolemEntity.Mode.PROCESS && RECIPE.equals(worker.selected())
                && worker.remainingCrafts() == 1, "wrong personal Craft 1 " + worker.selected());
        }

        void kindle() {
            player.setPos(Vec3.atBottomCenterOf(burner.below(2)));
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.CHARCOAL));
            click(burner, Vec3.atCenterOf(burner));
            h.assertTrue(player.getMainHandItem().isEmpty() && WorkshopHeat.at(level, burner) == HeatLevel.KINDLED,
                "charcoal did not kindle the burner");
        }

        void extraction(ConduitPort.Control control) {
            brassRoute.port(ITEM, SOUTH).control = control;
            brassRoute.portsChanged();
        }

        void paid(int done) {
            h.assertTrue(worker.pendingUnits(casing) == 1 && worker.lastBatch() == 1 && worker.batches() == done
                && table.countItem(casing.getItem()) == done && table.availableSupply(log) == 0
                && table.availableSupply(brass) + current(mixGoods).countItem(brass.getItem()) == 1 - done, trace());
            LogUtils.getLogger().info("Dual casing paid {}", trace());
        }

        String trace() {
            return "tick=" + h.getTick() + " rpm=" + saw.getSpeed() + "/" + mixer.getSpeed() + "/" + worker.getSpeed()
                + " outlets=" + current(wood.goods()).countItem(log.getItem()) + "/" + current(mixGoods).countItem(brass.getItem())
                + " drawer=" + table.physicalSupply(log) + "/" + table.physicalSupply(brass)
                + " available=" + table.availableSupply(log) + "/" + table.availableSupply(brass)
                + " casings=" + table.countItem(casing.getItem()) + " pending=" + worker.pendingUnits(casing)
                + " batches=" + worker.batches() + " fetched=" + worker.fetched() + " prepared=" + worker.subCrafts()
                + " " + worker.status();
        }

        void check(int logs, int ingots, int made) {
            h.assertTrue(table.physicalSupply(log) == kept + logs && table.availableSupply(log) == logs
                && table.physicalSupply(brass) == kept + ingots && table.availableSupply(brass) == ingots
                && table.countItem(casing.getItem()) == made && worker.batches() == made && worker.pendingUnits(casing) == 0
                && worker.fetched() == 0 && worker.subCrafts() == 0 && worker.buffer().isEmpty()
                && (kept == 0 ? worker.fittedTool().isEmpty() : worker.fittedTool().is(Items.IRON_AXE)
                    && worker.fittedTool().getDamageValue() == 0 && table.countItem(Items.OAK_LOG) == 1), trace());
            LogUtils.getLogger().info("Dual casing {}", trace());
        }

        void settled(int made) {
            check(0, 2 - made, made);
            h.assertTrue(current(wood.supply()).isEmpty() && current(wood.goods()).isEmpty() && wood.in().buffered() == 0
                && wood.out().buffered() == 0 && current(mixSupply).isEmpty() && current(mixGoods).isEmpty()
                && MixingOrderGameTests.idle(h, metal.lot), trace());
            var area = new AABB(wood.supply().getBlockPos()).minmax(new AABB(mixSupply.getBlockPos())).inflate(4);
            // Only casings, the leftover ingot (if any), and deliberately staged spares remain.
            int groups = kept > 0 ? 4 : made == 1 ? 2 : 1;
            h.assertTrue(table.occupiedDrawerGroups() == groups && worker.remainingCrafts() == 0
                && saw.inventory.isEmpty() && depot.getHeldItem().isEmpty()
                && basin.isEmpty() && level.getEntitiesOfClass(ItemEntity.class, area).isEmpty(), trace());
        }
    }

    @GameTest(template = "works_lot", batch = "dual_casing", timeoutTicks = 1100)
    public static void logWaitsForColdMixThenAnotherOrderUsesTheSecondIngot(GameTestHelper h) {
        var y = new Yard(h);
        h.startSequence().thenWaitUntil(y::ready).thenExecute(() -> {
            y.start(false);
            y.wood.in().policy.redstone = ExtractionPolicy.Redstone.ALWAYS;
        }).thenWaitUntil(() -> h.assertTrue(y.table.availableSupply(y.log) == 1, y.trace()))
          .thenExecuteAfter(60, () -> {
              y.check(1, 0, 0);
              y.coldBatch();
              h.assertTrue(y.worker.status().contains("Brass Ingot"), y.trace());
              y.extraction(ConduitPort.Control.NEVER);
              y.kindle();
          }).thenWaitUntil(() -> h.assertTrue(y.current(y.mixGoods).countItem(y.brass.getItem()) == 2, y.trace()))
          .thenExecuteAfter(40, () -> {
              y.check(1, 0, 0); // finished brass outside the drawer cannot pay
              y.extraction(ConduitPort.Control.WITHOUT_SIGNAL);
          }).thenWaitUntil(() -> y.paid(0))
          .thenWaitUntil(() -> h.assertTrue(y.table.countItem(y.casing.getItem()) == 1, y.trace()))
          .thenExecuteAfter(70, () -> {
              y.settled(1);
              y.order();
              y.wood.supply().setItem(0, new ItemStack(Items.OAK_LOG));
          }).thenWaitUntil(() -> y.paid(1))
          .thenWaitUntil(() -> h.assertTrue(y.table.countItem(y.casing.getItem()) == 2, y.trace()))
          .thenExecuteAfter(90, () -> y.settled(2)).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "dual_casing", timeoutTicks = 1100)
    public static void mixedBrassWaitsForPausedSawWithoutTouchingReserves(GameTestHelper h) {
        pausedSaw(h, false);
    }

    @GameTest(template = "works_lot", batch = "workshop_storage", timeoutTicks = 1100)
    public static void workingLinesKeepTheirInputsAndDeliverAfterStorageKits(GameTestHelper h) {
        pausedSaw(h, true);
    }

    private static void pausedSaw(GameTestHelper h, boolean upgrade) {
        var y = new Yard(h);
        h.startSequence().thenWaitUntil(y::ready).thenExecute(() -> {
            y.start(true);
            if (upgrade) y.upgradePorts();
            h.assertTrue(WorkshopSupplier.protectedInput(y.level, y.wood.supply().getBlockPos()), "saw input unprotected");
            y.ready();
            y.kindle();
        }).thenWaitUntil(() -> h.assertTrue(y.table.availableSupply(y.brass) == 2, y.trace()))
          .thenExecuteAfter(60, () -> {
              y.check(0, 2, 0);
              h.assertTrue(y.worker.status().contains("Feed funnel paused") && y.current(y.wood.supply()).countItem(Items.OAK_LOG) == 1,
                  y.trace());
              y.wood.in().policy.redstone = ExtractionPolicy.Redstone.ALWAYS;
          }).thenWaitUntil(() -> y.paid(0))
          .thenWaitUntil(() -> h.assertTrue(y.table.countItem(y.casing.getItem()) == 1, y.trace()))
          .thenExecuteAfter(90, () -> y.settled(1)).thenSucceed();
    }

    @GameTest(template = "test_room", batch = "dual_casing", timeoutTicks = 400)
    public static void brassCasingAlsoAcceptsManualStockAndIndependentStripping(GameTestHelper h) {
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(3, 2, 3));
        var worker = ArtisanGolemGameTests.artisan(h, table, NORTH);
        var casing = AllBlocks.BRASS_CASING.asStack();
        var brass = AllItems.BRASS_INGOT.asStack();
        worker.tool.setStackInSlot(0, new ItemStack(Items.IRON_AXE));
        for (var stack : new ItemStack[]{brass.copyWithCount(2), new ItemStack(Items.STRIPPED_OAK_LOG), new ItemStack(Items.OAK_LOG)})
            h.assertTrue(table.depositDrawer(-1, stack, false).isEmpty(), "stage manual stock");
        worker.select(casing, RECIPE);
        worker.configureProduction(ProductionSettings.NEW_ORDER);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(table.countItem(casing.getItem()) == 1, worker.status()))
            .thenExecuteAfter(30, () -> {
                h.assertTrue(table.availableSupply(brass) == 1 && table.countItem(Items.STRIPPED_OAK_LOG) == 0
                    && table.countItem(Items.OAK_LOG) == 1 && worker.subCrafts() == 0 && worker.fittedTool().getDamageValue() == 0,
                    "ignored the ready log");
                worker.configureProduction(ProductionSettings.NEW_ORDER);
            }).thenWaitUntil(() -> h.assertTrue(table.countItem(casing.getItem()) == 2, worker.status()))
            .thenExecuteAfter(50, () -> h.assertTrue(table.physicalSupply(brass) == 0 && table.countItem(Items.OAK_LOG) == 0
                && table.countItem(Items.STRIPPED_OAK_LOG) == 0 && worker.batches() == 2 && worker.subCrafts() == 1
                && worker.fittedTool().getDamageValue() == 1 && worker.pendingUnits(casing) == 0 && worker.fetched() == 0,
                "expected just one independent strip")).thenSucceed();
    }
}
