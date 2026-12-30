package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.neoforge.fluids.FluidStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class SharedPress810 {
    @GameTest(template = "village_lot", batch = "shared_press_810", timeoutTicks = 1550)
    public static void sharedPressToLedger(GameTestHelper h) {
        new Trial(h).start();
    }

    static final class Trial {
        final GameTestHelper h;
        final ServerLevel level;
        final ServerPlayer player;
        final Item ingot = AllItems.BRASS_INGOT.get(), sheet = AllItems.BRASS_SHEET.get();
        final Item ledger = CoordinatorContent.LEDGER.get();
        final Item[] other = {AllItems.PRECISION_MECHANISM.get(), Items.BOOK, AllItems.ELECTRON_TUBE.get()};
        final Item iron = Items.IRON_INGOT, plate = AllItems.IRON_SHEET.get();
        boolean collected;
        long ironReady = -1;
        int ironRawExcluded;
        final BlockPos depotPos, pipe, outlet, tablePos, workerPos, mill;
        final Direction output;
        final CopperlineConduitEntity conduit;
        final DepotBlockEntity depot;
        final MechanicalPressBlockEntity press;
        final ProjectTableEntity table;
        final ArtisanGolemEntity artisan;
        int fed, pressed, rawTicks, pressingTicks, transfers;
        ConduitObservation.Window window;
        long first = -1, done = -1;
        boolean receivedBoth, paid;

        Trial(GameTestHelper helper) {
            h = helper;
            level = h.getLevel();
            var box = VillageJobGameTests.build(h, VillageJobs.PRESSWRIGHT, WorldStarts.Kind.SKY, Rotation.NONE);
            depotPos = VillageJobGameTests.find(level, box, AllBlocks.DEPOT.get());
            var head = VillageJobGameTests.find(level, box, AllBlocks.MECHANICAL_PRESS.get());
            check(head.equals(depotPos.above(2)), "press position");
            depot = (DepotBlockEntity)level.getBlockEntity(depotPos);
            press = (MechanicalPressBlockEntity)level.getBlockEntity(head);
            pipe = depotPos.south();
            outlet = pipe.south();
            output = Direction.UP;
            tablePos = outlet.relative(output);
            workerPos = pipe.above(2);
            BlockPos gear = workerPos.above();
            mill = gear.west();
            player = VillageBoardGameTests.viewer(level, "SheetMaker");
            player.setShiftKeyDown(false);
            stand(pipe);
            var anchor = gear.above();
            place(gear, AllItems.VERTICAL_GEARBOX.get(), anchor, Vec3.atCenterOf(anchor));
            check(level.getBlockState(gear).getValue(BlockStateProperties.AXIS) == Direction.Axis.Z, "gear axis");
            anchor = mill.above();
            place(mill, WaterMillContent.ADVANCED_COMPACT.get().asItem(), anchor,
                    Vec3.atCenterOf(anchor).add(-.25, 0, 0));
            click(mill, Vec3.atCenterOf(mill));
            check(player.containerMenu instanceof CompactWaterMillMenu menu
                    && menu.clickMenuButton(player, CompactWaterMillMenu.buttonFor(64)), "set mill speed");
            player.closeContainer();

            stand(tablePos);
            place(outlet, SolarThermalContent.CONDUIT.get().asItem(), outlet.below(), floor(outlet));
            place(tablePos, ProjectTableContent.BLOCK.get().asItem(), tablePos.east(), Vec3.atCenterOf(tablePos.east()));
            table = (ProjectTableEntity)level.getBlockEntity(tablePos);
            stand(pipe);
            place(workerPos, ArtisanGolemContent.ITEM.get(), workerPos.east(), Vec3.atCenterOf(workerPos.east()));
            artisan = (ArtisanGolemEntity)level.getBlockEntity(workerPos);
            check(table.front() == Direction.WEST && tablePos.equals(artisan.locateCandidateWorkstationPos()),
                    "connection");
            place(pipe, SolarThermalContent.CONDUIT.get().asItem(), pipe.below(), floor(pipe));
            conduit = (CopperlineConduitEntity)level.getBlockEntity(pipe);
            log("layout depot=" + depotPos.offset(-box.minX(), -box.minY(), -box.minZ()).toShortString()
                    + " raised reachesDepot=" + reachesDepot() + " mill=west of gearbox");
            check(!reachesDepot(), "wrong reach");
        }
        boolean reachesDepot() {
            return GolemReach.around(level, workerPos, tablePos).storagePositions().contains(depotPos);
        }

        void check(boolean ok, String what) { h.assertTrue(ok, what); }
        void log(String text) { LogUtils.getLogger().info("SHARED810 {} {}", h.getTick(), text); }
        void stand(BlockPos p) {
            var aisle = p.west().atY(depotPos.getY());
            check(level.isEmptyBlock(aisle) && level.isEmptyBlock(aisle.above())
                    && level.getBlockState(aisle.below()).isFaceSturdy(level, aisle.below(), Direction.UP), "aisle");
            player.setPos(Vec3.atBottomCenterOf(aisle));
        }
        void click(BlockPos p, Vec3 target) {
            var delta = target.subtract(player.getEyePosition());
            player.setYRot((float)Math.toDegrees(Math.atan2(-delta.x, delta.z)));
            player.setXRot((float)-Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance())));
            var hit = level.clip(new ClipContext(player.getEyePosition(), target, ClipContext.Block.OUTLINE,
                    ClipContext.Fluid.NONE, player));
            check(hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(p)
                    && player.canInteractWithBlock(p, 0), "reach " + p + " hit " + hit);
            var result = player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
            check(result.consumesAction(), "click " + player.getMainHandItem() + " at " + p + " " + hit.getDirection() + " " + result);
        }
        Vec3 floor(BlockPos p) { return Vec3.atBottomCenterOf(p).add(0, -.05, 0); }
        void place(BlockPos p, Item item, BlockPos against, Vec3 target) {
            check(level.isEmptyBlock(p) && player.getMainHandItem().isEmpty(), "occupied " + p);
            player.setShiftKeyDown(true);
            player.setPose(Pose.CROUCHING);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
            click(against, target);
            player.setShiftKeyDown(false);
            player.setPose(Pose.STANDING);
            Item expected = item == AllItems.VERTICAL_GEARBOX.get() ? AllBlocks.GEARBOX.get().asItem() : item;
            check(level.getBlockState(p).getBlock().asItem() == expected && player.getMainHandItem().isEmpty(),
                    "placement " + item + " got " + level.getBlockState(p));
        }
        void configure() {
            stand(pipe);
            player.getInventory().selected = 8;
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ToolmakingContent.OMNI_TOOL.get()));
            click(pipe, Vec3.atBottomCenterOf(pipe).add(0, .36, 0));
            check(player.containerMenu instanceof ConduitMenu, "open ports");
            ConduitMenu menu = (ConduitMenu)player.containerMenu;
            check(menu.domain() == ConduitDomain.ITEM && menu.clickMenuButton(player, Direction.NORTH.ordinal())
                    && menu.clickMenuButton(player, ConduitMenu.FILTER_SIDE) && menu.filterSide == 1, "extraction filter");
            // Apply only the server end of the JEI drop. Client drag checked separately.
            check(menu.editable(player) && !menu.filter().deny && menu.setGhost(0, new ItemStack(sheet), FluidStack.EMPTY)
                    && menu.filter().items[0].is(sheet) && menu.clickMenuButton(player, ConduitMenu.EXTRACT), "source");
            player.closeContainer();
            stand(outlet);
            click(outlet, Vec3.atBottomCenterOf(outlet).add(0, .36, 0));
            check(player.containerMenu instanceof ConduitMenu, "open outlet");
            menu = (ConduitMenu)player.containerMenu;
            check(menu.clickMenuButton(player, output.ordinal())
                    && menu.clickMenuButton(player, ConduitMenu.INSERT), "configure");
            player.closeContainer();
            log("north From block Allow Brass Sheet, " + output + " To block, brass retained="
                    + player.getInventory().countItem(ingot));
        }
        void start() {
            stand(tablePos);
            click(tablePos, Vec3.atCenterOf(tablePos));
            check(player.containerMenu instanceof ProjectTableMenu, "table access");
            player.closeContainer();
            stand(workerPos);
            click(workerPos, Vec3.atBottomCenterOf(workerPos).add(0, .06, 0));
            check(player.containerMenu instanceof ArtisanGolemMenu, "Artisan access");
            player.closeContainer();
            log("opened mill, table and Artisan from aisle");
            // Stage the three non-sheet inputs and the JEI target via the server methods.
            for (Item item : other)
                check(table.depositDrawer(-1, new ItemStack(item), false).isEmpty(), "staging " + item);
            artisan.selectPlayerPolicy(new ItemStack(ledger));
            artisan.commission(player);
            artisan.select(new ItemStack(ledger), null);
            artisan.configureProduction(ProductionSettings.NEW_ORDER);
            check(artisan.mode() == ArtisanGolemEntity.Mode.CRAFTING
                    && ResourceLocation.parse("coppermine:order_ledger").equals(artisan.selected()), "target " + artisan.selected());
            player.getInventory().setItem(0, new ItemStack(ingot));
            player.getInventory().setItem(1, new ItemStack(iron));
            player.getInventory().setItem(2, new ItemStack(ingot));
            configure();
            h.runAfterDelay(60, this::ready);
        }

        int count(Item item) { return (int)table.physicalSupplyType(item); }
        void cleanRoute() {
            check(player.getInventory().countItem(ingot) == (fed == 0 ? 2 : fed < 3 ? 1 : 0)
                    && player.getInventory().countItem(iron) == (fed < 2 ? 1 : 0)
                    && player.getInventory().countItem(plate) == (collected ? 1 : 0)
                    && count(iron) == 0 && count(plate) == 0 && player.getInventory().countItem(sheet) == 0
                    && player.getInventory().countItem(ledger) == 0 && artisan.buffer().isEmpty()
                    && table.bufferedCraft().isEmpty(), "unexpected stock outside the drawer");
            for (int i = 0; i < 9; i++) check(table.getItem(i).isEmpty(), "unexpected grid item");
        }
        void route() {
            var from = conduit.port(ConduitDomain.ITEM, Direction.NORTH);
            var to = ((CopperlineConduitEntity)level.getBlockEntity(outlet)).port(ConduitDomain.ITEM, output);
            check(from.extract && !from.insert && to.insert && !to.extract && from.extractChannel == to.insertChannel
                    && !from.extractFilter.deny && !from.extractFilter.limit && !from.extractFilter.test(new ItemStack(iron))
                    && !from.extractFilter.test(new ItemStack(plate)) && !from.extractFilter.test(new ItemStack(ingot))
                    && from.extractFilter.test(new ItemStack(sheet)) && !level.hasNeighborSignal(pipe)
                    && table.transfers.moving() == 0, "passive route changed");
        }
        long pending() { return artisan.pendingUnits(new ItemStack(ledger)); }
        void ready() {
            check(Math.abs(press.getSpeed()) == 8 && !press.isOverStressed() && Math.abs(artisan.getSpeed()) == 64
                    && !artisan.isOverStressed(), "power " + press.getSpeed() + "/" + artisan.getSpeed());
            check(depot.getHeldItem().isEmpty() && count(ingot) == 0 && count(sheet) == 0 && count(ledger) == 0
                    && artisan.buffer().isEmpty() && player.getInventory().countItem(ingot) == 2, "baseline");
            route();
            cleanRoute();
            for (Item item : other) check(count(item) == 1, "starting ingredients");
            check(pending() == 0 && artisan.batches() == 0 && artisan.remainingCrafts() == 1, "starting order");
            log("rpm press=" + press.getSpeed() + " artisan=" + artisan.getSpeed() + " " + stock());
            feed();
            h.runAfterDelay(1, this::tick);
        }
        void feed() {
            stand(depotPos);
            player.getInventory().selected = fed;
            check(depot.getHeldItem().isEmpty() && player.getMainHandItem().is(fed == 1 ? iron : ingot), "feed");
            click(depotPos, Vec3.atBottomCenterOf(depotPos).add(0, .5, 0));
            fed++;
            rawTicks = pressingTicks = 0;
            // The third feed can catch the return stroke. Observe consecutive whole-tick
            // intervals 1..60 and 61..260 without changing the normal extraction schedule.
            var early = watch(60);
            h.runAfterDelay(60, () -> window = watch(200));
            h.runAfterDelay(61, () -> {
                var reading = early.read(level);
                var flow = reading.sources().getFirst();
                check(reading.complete() && flow.excluded() > 0 && flow.offered() == 0
                        && flow.accepted() == 0 && flow.elsewhere() == 0 && flow.signalBlocked() == 0,
                        "unexpected early flow " + flow);
                log("first 60 ticks excluded=" + flow.excluded() + " offered=" + flow.offered()
                        + " accepted=" + flow.accepted());
                early.close();
            });
            check(depot.getHeldItem().is(fed == 2 ? iron : ingot) && depot.getHeldItem().getCount() == 1, "depot input");
            cleanRoute();
            log("fed " + fed + " " + stock());
        }
        ConduitObservation.Window watch(int ticks) {
            var source = new ConduitObservation.Endpoint(pipe, Direction.NORTH, Direction.SOUTH, 0, 0);
            var receiver = new ConduitObservation.Endpoint(outlet, output, output.getOpposite(), 0, 0);
            var result = ConduitObservation.watch(level, receiver, java.util.List.of(source), ticks);
            check(result != null, "observation unavailable");
            return result;
        }
        String stock() {
            return "depot=" + depot.getHeldItem() + " playerIronSheets=" + player.getInventory().countItem(plate)
                    + " drawerIngot=" + count(ingot) + " sheets=" + count(sheet)
                    + " others=" + count(other[0]) + "/" + count(other[1]) + "/" + count(other[2])
                    + " fetched=" + artisan.fetched() + " pending=" + pending() + " ledger=" + count(ledger) + " batches=" + artisan.batches() + " " + artisan.status();
        }
        void tick() {
            check(h.getTick() < 1450, "timeout " + stock());
            route();
            cleanRoute();
            check(count(ingot) == 0 && count(ledger) <= 1 && artisan.fetched() == 0, "unexpected transfer " + stock());
            if (pressed < fed) {
                ItemStack held = depot.getHeldItem();
                if (held.is(fed == 2 ? iron : ingot)) {
                    check(held.getCount() == 1 && count(sheet) == (fed == 1 ? 0 : 1), "input changed " + stock());
                    rawTicks++;
                    if (press.pressingBehaviour.running) pressingTicks++;
                } else {
                    // Pull phase depends on world position. A same-tick pull must show
                    // the new sheet in stock and still pass the independent port counters.
                    boolean onDepot = held.is(fed == 2 ? plate : sheet) && held.getCount() == 1
                            && count(sheet) == (fed == 1 ? 0 : 1);
                    boolean inDrawer = held.isEmpty() && (fed == 1 && count(sheet) == 1
                            || fed == 3 && (count(sheet) == 2 || pending() == 1));
                    check(rawTicks >= 100 && pressingTicks >= 100 && (onDepot || inDrawer), "unseen press " + stock());
                    pressed++;
                    if (fed == 2) {
                        ironReady = h.getTick();
                        ironRawExcluded = window.read(level).sources().getFirst().excluded();
                    }
                    log("pressed " + pressed + " rawTicks=" + rawTicks + " runningWithRaw=" + pressingTicks + " " + stock());
                }
            }
            if (!paid && pending() == 0) {
                for (Item item : other) check(count(item) == 1, "spent before payment " + stock());
                check(artisan.batches() == 0 && count(ledger) == 0, "early finish");
            }
            if (window != null && pressed == fed && depot.getHeldItem().isEmpty()) {
                var reading = window.read(level);
                var flow = reading.sources().getFirst();
                if (flow.accepted() > 0 || reading.complete()) {
                    check(flow.accepted() == 1 && flow.elsewhere() == 0 && flow.offered() == 1
                            && flow.excluded() > 0 && flow.signalBlocked() == 0, "unexpected flow " + flow);
                    transfers++;
                    log("transfer " + transfers + " ticks=" + reading.ticks() + " pulses=" + flow.pulses()
                            + " excluded=" + flow.excluded() + " offered=" + flow.offered() + " accepted="
                            + flow.accepted() + " elsewhere=" + flow.elsewhere());
                    window.close();
                    window = null;
                }
            }
            if (fed == 1 && (count(sheet) == 1 || first >= 0)) {
                if (first < 0) {
                    check(pressed == 1, "unseen first sheet");
                    first = h.getTick();
                    log("first sheet arrived " + stock());
                }
                check(count(sheet) == 1 && count(ledger) == 0 && artisan.batches() == 0 && artisan.remainingCrafts() == 1
                        && pending() == 0 && depot.getHeldItem().isEmpty(), stock());
                for (Item item : other) check(count(item) == 1, "spent early");
                if (h.getTick() - first == 100) {
                    check(artisan.hasLinkedWorkstation() && !artisan.isPausedByRedstone() && Math.abs(artisan.getSpeed()) == 64, stock());
                    log("wait confirmed " + stock());
                }
                if (h.getTick() - first == 120) {
                    check(transfers == 1, "first pull missing");
                    feed();
                }
            }
            if (fed == 2) {
                check(count(sheet) == 1 && artisan.remainingCrafts() == 1 && pending() == 0 && transfers == 1
                        && count(ledger) == 0 && artisan.batches() == 0, "iron interrupted order " + stock());
                if (ironReady >= 0) {
                    check(depot.getHeldItem().is(plate) && depot.getHeldItem().getCount() == 1, "iron left " + stock());
                    if (h.getTick() - ironReady == 50) {
                        var flow = window.read(level).sources().getFirst();
                        check(ironRawExcluded > 0 && flow.excluded() >= ironRawExcluded + 2 && flow.offered() == 0
                                && flow.accepted() == 0 && flow.signalBlocked() == 0 && flow.elsewhere() == 0, "iron " + flow);
                        log("iron further exclusions before sheet=" + ironRawExcluded + " sheet=" + (flow.excluded() - ironRawExcluded)
                                + " offered=" + flow.offered() + " accepted=" + flow.accepted());
                        window.close();
                        window = null;
                        stand(depotPos);
                        check(player.getMainHandItem().isEmpty(), "need empty hand");
                        click(depotPos, Vec3.atBottomCenterOf(depotPos).add(0, .5, 0));
                        check(depot.getHeldItem().isEmpty() && player.getInventory().countItem(plate) == 1, "collect " + stock());
                        collected = true;
                        cleanRoute();
                        log("iron collected with empty hand " + stock());
                        feed();
                    }
                }
            }
            if (pressed == 3 && !receivedBoth && depot.getHeldItem().isEmpty()) {
                check(count(sheet) == 2 || pending() == 1, "second transfer " + stock());
                receivedBoth = true;
                log("second sheet transferred " + stock());
            }
            if (!paid && pending() == 1) {
                check(receivedBoth && count(sheet) == 0 && count(ledger) == 0 && artisan.batches() == 0, stock());
                for (Item item : other) check(count(item) == 0, "missing debit");
                paid = true;
                log("paid " + stock());
            }
            if (paid && count(ledger) == 0) {
                check(pending() == 1 && count(sheet) == 0 && artisan.batches() == 0, "lost pending work " + stock());
                for (Item item : other) check(count(item) == 0, "ingredient reappeared");
            }
            if (done >= 0 || count(ledger) == 1) {
                if (done < 0) {
                    done = h.getTick();
                    log("finished " + stock());
                }
                check(count(ledger) == 1 && pending() == 0 && paid && collected && pressed == 3 && fed == 3 && first >= 0 && count(sheet) == 0 && artisan.batches() == 1
                        && artisan.remainingCrafts() == 0 && depot.getHeldItem().isEmpty(), stock());
                for (Item item : other) check(count(item) == 0, "unspent ingredient");
                if (h.getTick() - done == 120) {
                    check(transfers == 2 && artisan.buffer().isEmpty() && pending() == 0, stock());
                    check(level.getEntitiesOfClass(ItemEntity.class, new AABB(depotPos).inflate(4)).isEmpty(), "drops");
                    log("stable " + stock());
                    h.succeed();
                    return;
                }
            }
            h.runAfterDelay(1, this::tick);
        }
    }
}
