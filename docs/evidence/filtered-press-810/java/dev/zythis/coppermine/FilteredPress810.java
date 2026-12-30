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
import net.minecraft.world.inventory.ClickType;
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
public final class FilteredPress810 {
    @GameTest(template = "village_lot", batch = "filtered_press_810", timeoutTicks = 1550)
    public static void filteredPressToLedger(GameTestHelper h) {
        new Trial(h).start();
    }

    static final class Trial {
        final GameTestHelper h;
        final ServerLevel level;
        final ServerPlayer player;
        final Item ingot = AllItems.BRASS_INGOT.get(), sheet = AllItems.BRASS_SHEET.get();
        final Item ledger = CoordinatorContent.LEDGER.get();
        final Item[] other = {AllItems.PRECISION_MECHANISM.get(), Items.BOOK, AllItems.ELECTRON_TUBE.get()};
        final boolean raised = "raised".equals(System.getProperty("coppermine.pressTrial"));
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
            outlet = raised ? pipe.south() : pipe;
            output = raised ? Direction.UP : Direction.SOUTH;
            tablePos = outlet.relative(output);
            workerPos = pipe.above(raised ? 2 : 1);
            BlockPos gear = workerPos.above();
            mill = gear.west();
            player = VillageBoardGameTests.viewer(level, "SheetMaker");
            player.setShiftKeyDown(false);
            stand(pipe);
            var anchor = raised ? gear.above() : gear.east();
            place(gear, AllItems.VERTICAL_GEARBOX.get(), anchor, Vec3.atCenterOf(anchor));
            check(level.getBlockState(gear).getValue(BlockStateProperties.AXIS) == Direction.Axis.Z, "gear axis");
            anchor = raised ? mill.above() : mill.west();
            place(mill, WaterMillContent.ADVANCED_COMPACT.get().asItem(), anchor,
                    Vec3.atCenterOf(anchor).add(raised ? -.25 : .48, 0, 0));
            click(mill, Vec3.atCenterOf(mill));
            check(player.containerMenu instanceof CompactWaterMillMenu menu
                    && menu.clickMenuButton(player, CompactWaterMillMenu.buttonFor(64)), "set mill speed");
            player.closeContainer();

            stand(tablePos);
            if (raised) {
                place(outlet, SolarThermalContent.CONDUIT.get().asItem(), outlet.below(), floor(outlet));
                place(tablePos, ProjectTableContent.BLOCK.get().asItem(), tablePos.east(), Vec3.atCenterOf(tablePos.east()));
            } else place(tablePos, ProjectTableContent.BLOCK.get().asItem(), tablePos.below(), floor(tablePos));
            table = (ProjectTableEntity)level.getBlockEntity(tablePos);
            stand(pipe);
            place(workerPos, ArtisanGolemContent.ITEM.get(), workerPos.east(), Vec3.atCenterOf(workerPos.east()));
            artisan = (ArtisanGolemEntity)level.getBlockEntity(workerPos);
            check(table.front() == Direction.WEST && tablePos.equals(artisan.locateCandidateWorkstationPos()),
                    "connection");
            place(pipe, SolarThermalContent.CONDUIT.get().asItem(), pipe.below(), floor(pipe));
            conduit = (CopperlineConduitEntity)level.getBlockEntity(pipe);
            log("layout depot=" + depotPos.offset(-box.minX(), -box.minY(), -box.minZ()).toShortString()
                    + " raised=" + raised + " reachesDepot=" + reachesDepot() + " mill=west of gearbox");
            check(reachesDepot() != raised, "wrong reach");
        }
        boolean reachesDepot() {
            return GolemReach.around(level, workerPos, tablePos).storagePositions().contains(depotPos);
        }

        void check(boolean ok, String what) { h.assertTrue(ok, what); }
        void log(String text) { LogUtils.getLogger().info("FILTER810 {} {}", h.getTick(), text); }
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
            // Palette hotbar 0. Copy one of the two inputs without spending it.
            menu.clicked(27, 0, ClickType.PICKUP, player);
            check(menu.filter().items[0].is(ingot) && menu.clickMenuButton(player, ConduitMenu.DENY)
                    && menu.clickMenuButton(player, ConduitMenu.EXTRACT), "source");
            if (raised) {
                player.closeContainer();
                stand(outlet);
                click(outlet, Vec3.atBottomCenterOf(outlet).add(0, .36, 0));
                check(player.containerMenu instanceof ConduitMenu, "open outlet");
                menu = (ConduitMenu)player.containerMenu;
            }
            check(menu.clickMenuButton(player, output.ordinal())
                    && menu.clickMenuButton(player, ConduitMenu.INSERT), "configure");
            player.closeContainer();
            log("north From block deny Brass Ingot, " + output + " To block, both inputs retained="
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
            player.getInventory().setItem(1, new ItemStack(ingot));
            configure();
            h.runAfterDelay(60, this::ready);
        }

        int count(Item item) { return (int)table.physicalSupplyType(item); }
        void cleanRoute() {
            check(player.getInventory().countItem(ingot) == 2 - fed && player.getInventory().countItem(sheet) == 0
                    && player.getInventory().countItem(ledger) == 0 && artisan.buffer().isEmpty()
                    && table.bufferedCraft().isEmpty(), "unexpected stock outside the drawer");
            for (int i = 0; i < 9; i++) check(table.getItem(i).isEmpty(), "unexpected grid item");
        }
        void route() {
            var from = conduit.port(ConduitDomain.ITEM, Direction.NORTH);
            var to = ((CopperlineConduitEntity)level.getBlockEntity(outlet)).port(ConduitDomain.ITEM, output);
            check(from.extract && !from.insert && to.insert && !to.extract && from.extractChannel == to.insertChannel
                    && from.extractFilter.deny && !from.extractFilter.test(new ItemStack(ingot))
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
            check(depot.getHeldItem().isEmpty() && player.getMainHandItem().is(ingot), "feed");
            click(depotPos, Vec3.atBottomCenterOf(depotPos).add(0, .5, 0));
            fed++;
            rawTicks = pressingTicks = 0;
            // Observe ordinary scheduled pulls, without initiating any.
            var source = new ConduitObservation.Endpoint(pipe, Direction.NORTH, Direction.SOUTH, 0, 0);
            var receiver = new ConduitObservation.Endpoint(outlet, output, output.getOpposite(), 0, 0);
            window = ConduitObservation.watch(level, receiver, java.util.List.of(source), 200);
            check(window != null, "observation unavailable");
            check(depot.getHeldItem().is(ingot) && depot.getHeldItem().getCount() == 1
                    && player.getInventory().countItem(ingot) == 2-fed, "depot input");
            log("fed " + fed);
        }
        String stock() {
            return "depot=" + depot.getHeldItem() + " drawerIngot=" + count(ingot) + " sheets=" + count(sheet)
                    + " others=" + count(other[0]) + "/" + count(other[1]) + "/" + count(other[2])
                    + " fetched=" + artisan.fetched() + " pending=" + pending() + " ledger=" + count(ledger) + " batches=" + artisan.batches() + " " + artisan.status();
        }
        void tick() {
            check(h.getTick() < 1450, "timeout " + stock());
            route();
            cleanRoute();
            if (!raised && count(ingot) == 1) {
                log("reach control " + stock());
                check(fed == 1 && pressed == 0 && count(sheet) == 0 && count(ledger) == 0
                        && depot.getHeldItem().isEmpty() && reachesDepot() && artisan.fetched() == 1, "expected fetch");
                h.runAfterDelay(2, () -> {
                    var flow = window.read(level).sources().getFirst();
                    log("control accepted=" + flow.accepted() + " offered=" + flow.offered());
                    check(flow.accepted() == 0 && flow.offered() == 0, "unexpected transfer");
                    window.close();
                    h.succeed();
                });
                return;
            }
            check(raised || h.getTick() < 180, "expected reach obstruction");
            check(count(ingot) == 0 && count(ledger) <= 1 && artisan.fetched() == 0, "unexpected transfer " + stock());
            if (pressed < fed) {
                ItemStack held = depot.getHeldItem();
                if (held.is(ingot)) {
                    check(held.getCount() == 1 && count(sheet) == fed - 1, "input changed " + stock());
                    rawTicks++;
                    if (press.pressingBehaviour.running) pressingTicks++;
                } else {
                    // Pull phase depends on world position. A same-tick pull must show
                    // the new sheet in stock and still pass the independent port counters.
                    boolean onDepot = held.is(sheet) && held.getCount() == 1 && count(sheet) == fed - 1;
                    boolean inDrawer = held.isEmpty() && count(sheet) == fed;
                    check(rawTicks >= 100 && pressingTicks >= 100 && (onDepot || inDrawer), "unseen press " + stock());
                    pressed++;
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
            if (pressed == 2 && !receivedBoth && depot.getHeldItem().isEmpty()) {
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
                check(count(ledger) == 1 && pending() == 0 && paid && pressed == 2 && fed == 2 && first >= 0 && count(sheet) == 0 && artisan.batches() == 1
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
