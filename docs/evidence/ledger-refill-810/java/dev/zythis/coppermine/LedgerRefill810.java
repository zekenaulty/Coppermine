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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Comparator;
import java.util.List;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import com.simibubi.create.content.kinetics.mixer.MechanicalMixerBlockEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.network.handling.IPayloadContext;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class LedgerRefill810 {
    @GameTest(template = "works_lot", batch = "ledger_refill_810", timeoutTicks = 1450)
    public static void oneWithdrawalStartsOneStationRefill(GameTestHelper h) {
        new Trial(h).start();
    }

    static final class Trial {
        final GameTestHelper h;
        final ServerLevel level;
        final VillageBlueprint family = VillageBlueprint.PRESS_HOUSE;
        final WorkshopPlan plan = WorkshopPlan.of(family, 3, "automatic");
        final WorkshopLot lot;
        final VillageBlueprint mixing = VillageBlueprint.MIX_HOUSE;
        final WorkshopPlan mixPlan = WorkshopPlan.of(mixing, 3, "automatic");
        final WorkshopLot rear;
        final BlockPos fire;
        final MechanicalMixerBlockEntity mixer;
        final BasinBlockEntity basin;
        final BarrelBlockEntity feed, brass;
        final PrecisionExtractorEntity input, output;
        final Item copper = Items.COPPER_INGOT, zinc = AllItems.ZINC_INGOT.get();
        boolean fired, mixed;
        int coldTicks, hotTicks;
        ConduitObservation.Window meter;
        int accepted, offered;
        final Item ingot = AllItems.BRASS_INGOT.get(), sheet = AllItems.BRASS_SHEET.get();
        final Item ledger = CoordinatorContent.LEDGER.get();
        final Item[] other = {AllItems.PRECISION_MECHANISM.get(), Items.BOOK, AllItems.ELECTRON_TUBE.get()};
        final BlockPos depotPos, workerPos, tablePos;
        final MechanicalPressBlockEntity press;
        final DepotBlockEntity depot;
        final PrecisionExtractorEntity inlet, outlet;
        final BarrelBlockEntity supply, goods;
        final AABB area;
        ServerPlayer player;
        ArtisanGolemEntity artisan;
        ProjectTableEntity table;
        long finished = -1, fetched;
        boolean paid;
        int made, rawPressTicks;
        String previous = "";

        Trial(GameTestHelper helper) {
            h = helper;
            level = h.getLevel();
            lot = WorkshopLot.of(family, h.absolutePos(new BlockPos(9, 4, 22)), Direction.NORTH);
            rear = WorkshopLot.of(mixing, at(0, 0, 9), lot.forward());
            check(!lot.bounds().intersects(rear.bounds()), "overlap");
            area = new AABB(Vec3.atLowerCornerOf(at(-4, -4, -4)), Vec3.atLowerCornerOf(at(8, 11, 19)));
            // Terrain and a service stair down the left side. Leave both tier plans intact.
            for (int x = -2; x <= 2; x++) for (int d = -3; d <= 14; d++) pave(x, 0, d);
            for (int d = 8; d <= 11; d++) pave(-3, 8 - d, d);
            for (int x = -2; x <= 1; x++) pave(x, -3, 11);
            build(lot, plan);
            build(rear, mixPlan);
            fire = at(1, 0, 11);
            level.setBlockAndUpdate(fire, AllBlocks.BLAZE_BURNER.getDefaultState()
                    .setValue(BlazeBurnerBlock.HEAT_LEVEL, HeatLevel.SMOULDERING));
            basin = (BasinBlockEntity)level.getBlockEntity(fire.above());
            mixer = (MechanicalMixerBlockEntity)level.getBlockEntity(fire.above(3));
            feed = (BarrelBlockEntity)level.getBlockEntity(at(1, 1, 13));
            input = (PrecisionExtractorEntity)level.getBlockEntity(at(1, 1, 12));
            output = (PrecisionExtractorEntity)level.getBlockEntity(at(1, 1, 10));
            brass = (BarrelBlockEntity)level.getBlockEntity(at(1, 1, 9));
            depotPos = at(1, 1, 2);
            workerPos = at(0, 1, -1);
            tablePos = at(-1, 1, -1);
            depot = (DepotBlockEntity)level.getBlockEntity(depotPos);
            press = (MechanicalPressBlockEntity)level.getBlockEntity(depotPos.above(2));
            supply = (BarrelBlockEntity)level.getBlockEntity(at(1, 1, 4));
            inlet = (PrecisionExtractorEntity)level.getBlockEntity(at(1, 1, 3));
            outlet = (PrecisionExtractorEntity)level.getBlockEntity(at(1, 1, 1));
            goods = (BarrelBlockEntity)level.getBlockEntity(at(1, 1, 0));
            player = visitor("Installer");
        }

        void pave(int r, int y, int d) {
            level.setBlockAndUpdate(at(r, y, d), Blocks.STONE_BRICKS.defaultBlockState());
        }

        void build(WorkshopLot lot, WorkshopPlan plan) {
            var cells = plan.plan().oriented(lot.forward()).stream()
                .sorted(Comparator.comparingInt(c -> c.offset().getY())).toList();
            for (var c : cells) if (!c.sample().is(Blocks.WATER) && !c.sample().isAir())
                level.setBlockAndUpdate(lot.ground().offset(c.offset()), c.sample());
            for (var c : cells) if (c.symbol() == 'U')
                level.setBlockAndUpdate(lot.ground().offset(c.offset()), c.sample());
        }

        ServerPlayer visitor(String name) {
            var p = VillageBoardGameTests.viewer(level, name);
            p.setShiftKeyDown(false);
            return p;
        }

        BlockPos at(int r, int y, int d) { return lot.local(r, y, d); }
        void check(boolean ok, String what) { h.assertTrue(ok, what); }
        void log(String text) { LogUtils.getLogger().info("REFILL810 {} {}", h.getTick(), text); }
        void stand(int right, int depth) {
            standAt(at(right, 1, depth));
        }
        void standAt(BlockPos p) {
            check(level.isEmptyBlock(p) && level.isEmptyBlock(p.above())
                && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP),
                "blocked approach " + p.subtract(lot.ground()) + " " + level.getBlockState(p) + "/" + level.getBlockState(p.above()));
            player.setPos(Vec3.atBottomCenterOf(p));
        }
        void click(BlockPos p, Vec3 target) {
            var delta = target.subtract(player.getEyePosition());
            player.setYRot((float)Math.toDegrees(Math.atan2(-delta.x, delta.z)));
            player.setXRot((float)-Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance())));
            var hit = level.clip(new ClipContext(player.getEyePosition(), target, ClipContext.Block.OUTLINE,
                    ClipContext.Fluid.NONE, player));
            check(hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(p)
                    && player.canInteractWithBlock(p, 0), "reach " + p.subtract(lot.ground()) + " from " + player.blockPosition().subtract(lot.ground())
                    + " hand=" + player.getMainHandItem() + " hit " + hit.getType() + " " + hit.getBlockPos().subtract(lot.ground()));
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

        void setFilter(PrecisionExtractorEntity inlet, PrecisionExtractorEntity outlet, int depth, Item item) {
            stand(2, depth);
            var p = outlet.getBlockPos();
            click(p, Vec3.atCenterOf(p));
            check(player.containerMenu instanceof PrecisionMenu m && m.editable(player), "output menu");
            // Dispatch the same server payload as PrecisionScreen.acceptJei. No client or packet transport here.
            var ctx = (IPayloadContext)java.lang.reflect.Proxy.newProxyInstance(IPayloadContext.class.getClassLoader(),
                    new Class<?>[]{IPayloadContext.class}, (proxy, method, args) -> switch (method.getName()) {
                        case "player" -> player;
                        case "enqueueWork" -> {
                            ((Runnable)args[0]).run();
                            yield java.util.concurrent.CompletableFuture.completedFuture(null);
                        }
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
            PrecisionGhostPayload.handle(new PrecisionGhostPayload(p, 0, new ItemStack(item)), ctx);
            player.closeContainer();
            for (var f : List.of(inlet, outlet)) {
                var policy = f.policy;
                check(f.output() == Direction.SOUTH && policy.mode == ExtractionPolicy.Mode.FIRST_MATCH
                        && policy.redstone == ExtractionPolicy.Redstone.ALWAYS && policy.amount == 1
                        && policy.stockLimit == 0, "nonstandard port");
                for (int i = 0; i < policy.ghosts.length; ++i)
                    check(i == 0 && f == outlet ? policy.ghosts[i].is(item) : policy.ghosts[i].isEmpty(), "filter " + i);
            }
            log("output slot 1=" + item + " from aisle at depth " + depth + ", inlet empty, both First match x1 Always");
        }

        void barrel(BarrelBlockEntity b, int depth) {
            stand(2, depth);
            click(b.getBlockPos(), Vec3.atCenterOf(b.getBlockPos()));
            check(player.containerMenu instanceof ChestMenu m && m.getContainer() == b && m.stillValid(player),
                "barrel access " + depth);
        }

        void start() {
            setFilter(inlet, outlet, 1, AllItems.COPPER_SHEET.get());
            setFilter(input, output, 10, ingot);
            h.runAfterDelay(65, this::ready);
        }

        // Finished houses staged, no standalone trial, commission, rewards or prior output.
        void ready() {
            var a = WorkshopTrial.check(level, lot, plan, true);
            var b = WorkshopTrial.check(level, rear, mixPlan, true);
            if (!a.isEmpty() || !b.isEmpty()) {
                check(h.getTick() < 280, "readiness press=" + a + " mixer=" + b);
                h.runAfterDelay(1, this::ready);
                return;
            }
            log("both Tier III automatic plans ready with original wheel drives, disjoint 9x9 lots");
            install();
            link();
            h.runAfterDelay(60, this::order);
        }

        void link() {
            for (int d = 5; d <= 8; d++) {
                stand(2, d);
                var pipe = at(1, 1, d);
                place(pipe, SolarThermalContent.CONDUIT.get().asItem(), pipe.below(), floor(pipe));
            }
            player.getInventory().selected = 8;
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ToolmakingContent.OMNI_TOOL.get()));
            configure(8, Direction.NORTH, ConduitMenu.EXTRACT);
            configure(5, Direction.SOUTH, ConduitMenu.INSERT);
            player = visitor("SiteVisitor");
            for (int d = 4; d <= 10; d++) stand(2, d);
            barrel(supply, 4);
            player.closeContainer();
            barrel(brass, 9);
            player.closeContainer();
            for (int d = -1; d <= 13; d++) stand(-2, d);
            stand(-1, 13);
            stand(0, 13);
            log("four conduits right 1 depths 5..8. At 8 From block north, 5 To block south, white. Clear side paths");
        }

        void configure(int d, Direction face, int button) {
            stand(2, d);
            var p = at(1, 1, d);
            click(p, Vec3.atBottomCenterOf(p).add(0, .36, 0));
            check(player.containerMenu instanceof ConduitMenu m && m.domain() == ConduitDomain.ITEM
                && m.clickMenuButton(player, face.ordinal()) && m.clickMenuButton(player, button), "item port " + d);
            player.closeContainer();
        }

        void fireBurner() {
            stand(-2, 8);
            for (int d = 8; d <= 11; d++) standAt(at(-3, 9 - d, d));
            for (int x = -2; x <= 1; x++) standAt(at(x, -2, 11));
            check(player.getInventory().isEmpty() && WorkshopHeat.at(level, fire) == HeatLevel.SMOULDERING,
                    "unexpected inventory or heat");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.CHARCOAL));
            click(fire, Vec3.atCenterOf(fire));
            check(player.getInventory().isEmpty() && WorkshopHeat.at(level, fire) == HeatLevel.KINDLED,
                    "charcoal did not kindle burner");
            fired = true;
            openOrders(false);
            log("from below: one charcoal consumed, heat=" + WorkshopHeat.at(level, fire));
        }

        void feedMetals() {
            stand(0, 13);
            check(player.getInventory().isEmpty(), "pre-feed inventory");
            player.getInventory().setItem(1, new ItemStack(copper));
            player.getInventory().setItem(2, new ItemStack(zinc));
            click(feed.getBlockPos(), Vec3.atCenterOf(feed.getBlockPos()));
            check(player.containerMenu instanceof ChestMenu m && m.getContainer() == feed
                && m.stillValid(player), "mixer supply access");
            player.containerMenu.clicked(55, 0, ClickType.QUICK_MOVE, player);
            player.containerMenu.clicked(56, 0, ClickType.QUICK_MOVE, player);
            check(player.containerMenu.getCarried().isEmpty() && player.getInventory().isEmpty()
                && feed.countItem(copper) == 1 && feed.countItem(zinc) == 1, "supply");
            player.closeContainer();
            log("mixer supply received one copper and one zinc from the left");
        }

        void install() {
            var mill = tablePos.above();
            var gear = workerPos.above();
            stand(-1, -2);
            place(tablePos, ProjectTableContent.BLOCK.get().asItem(), tablePos.below(), floor(tablePos));
            stand(0, -2);
            place(workerPos, ArtisanGolemContent.ITEM.get(), workerPos.below(), floor(workerPos));
            table = (ProjectTableEntity)level.getBlockEntity(tablePos);
            artisan = (ArtisanGolemEntity)level.getBlockEntity(workerPos);
            check(table.front() == Direction.SOUTH && tablePos.equals(artisan.locateCandidateWorkstationPos()), "link");
            stand(-2, -1);
            place(mill, WaterMillContent.ADVANCED_COMPACT.get().asItem(), tablePos,
                    Vec3.atBottomCenterOf(tablePos).add(0, .97, 0));
            stand(1, -1);
            place(gear, AllItems.VERTICAL_GEARBOX.get(), mill, Vec3.atCenterOf(mill));
            check(level.getBlockState(gear).getValue(BlockStateProperties.AXIS) == Direction.Axis.Z, "gear axis");
            stand(-1, -2);
            click(mill, Vec3.atCenterOf(mill));
            check(player.containerMenu instanceof CompactWaterMillMenu menu
                    && menu.clickMenuButton(player, CompactWaterMillMenu.buttonFor(64)), "mill speed");
            player.closeContainer();
            click(tablePos, Vec3.atBottomCenterOf(tablePos).add(0, .2, 0));
            check(player.containerMenu instanceof ProjectTableMenu, "table access");
            player.closeContainer();
            stand(0, -2);
            click(workerPos, Vec3.atBottomCenterOf(workerPos).add(0, .06, 0));
            check(player.containerMenu instanceof ArtisanGolemMenu, "worker access");
            player.closeContainer();
            for (int d = -2; d <= 4; d++) stand(2, d);
            barrel(goods, 0);
            player.closeContainer();
            setFilter(inlet, outlet, 1, sheet);
            log("table (-1,1,-1), worker (0,1,-1), mill over table, gearbox over worker, aisle and menus accessible");
        }

        void route() {
            mixerRoute();
            check(plan.ready(level, lot) && WorkshopTrial.fittingIssue(level, lot, family).isEmpty(),
                "lot, water drive or funnels changed");
            check(Math.abs(press.getSpeed()) == 8 && !press.isOverStressed()
                    && Math.abs(artisan.getSpeed()) == 64 && !artisan.isOverStressed(),
                    "power " + press.getSpeed() + "/" + artisan.getSpeed());
            var reach = GolemReach.around(level, workerPos, tablePos).storagePositions();
            check(reach.equals(List.of(goods.getBlockPos())), "reach " + reach);
        }

        final ResourceLocation recipe = ResourceLocation.parse("coppermine:order_ledger");
        long orderId, readySince = -1;
        boolean removed, sawWaiting, sawPaid, sawRefilled;
        String lastMenu = "";
        CoordinatorMenu production;

        Vec3 aimLow() { return Vec3.atBottomCenterOf(tablePos).add(0, .22, 0); }
        void openOrders(boolean create) {
            stand(-1, -2);
            player.getInventory().selected = 7;
            check(player.getMainHandItem().isEmpty(), "occupied hand");
            click(tablePos, aimLow());
            check(player.containerMenu instanceof ProjectTableMenu drawer &&
                drawer.clickMenuButton(player, ProjectTableMenu.OPEN_COORDINATOR), "Production entry");
            check(player.containerMenu instanceof CoordinatorMenu cm && cm.stillValid(player), "Production screen");
            production = (CoordinatorMenu)player.containerMenu;
            var item = new ItemStack(ledger);
            if (create) {
                check(table.coordinator().size() == 0 && orderId == 0, "second order");
                production.apply(player, new CoordinatorMenu.Edit(production.containerId, CoordinatorMenu.Action.INSPECT,
                        0, item, null, false, 0));
                var variants = production.snapshot.getList("Variants", 8);
                check(variants.contains(net.minecraft.nbt.StringTag.valueOf(recipe.toString())), "recipe unavailable " + variants);
                production.apply(player, new CoordinatorMenu.Edit(production.containerId, CoordinatorMenu.Action.SAVE,
                        0, item, recipe, true, 1));
                orderId = production.snapshot.getLong("SavedId");
                check(orderId > 0 && production.snapshot.getInt("Receipt") == 1, "save " + production.snapshot);
                log("one Production SAVE for Keep in stock 1, id=" + orderId + ", " + production.snapshot.getString("Notice"));
            }
            production.apply(player, new CoordinatorMenu.Edit(production.containerId, CoordinatorMenu.Action.INSPECT,
                    orderId, item, recipe, true, 1));
            check(production.clickMenuButton(player, CoordinatorMenu.TRIP), "Trip entry");
        }

        void display() {
            if (production == null) return;
            check(player.containerMenu == production && production.stillValid(player), "menu invalidated");
            production.broadcastChanges();
            var data = production.snapshot;
            var trip = data.getCompound("Trip");
            if (!trip.contains("Order")) return; // broadcast at most every ten ticks
            var order = data.getList("Orders", 10).getCompound(0);
            var worker = data.getList("Workers", 10).getCompound(0);
            long stock = order.getLong("Stock"), paidStock = order.getLong("Pending");
            check(data.getInt("Crew") == 1 && data.getInt("Queued") == 1 && order.getLong("Id") == orderId
                    && trip.getLong("Order") == orderId && trip.getInt("Target") == 1
                    && trip.getLong("OnHand") == stock && trip.getLong("Pending") == paidStock
                    && trip.getLong("Need") == 1 - stock - paidStock, "snapshot " + data);
            String view = "stock=" + stock + "/1 pending=" + paidStock + " Orders=" + order.getString("Status")
                + " | Crew=" + worker.getString("Status") + " order=" + worker.getLong("Order")
                + " | Trip onHand/free/paid/short=" + trip.getLong("OnHand") + "/" + trip.getLong("Free")
                + "/" + trip.getLong("Pending") + "/" + trip.getLong("Need");
            if (!view.equals(lastMenu)) log(view);
            lastMenu = view;
            if (stock == 1 && paidStock == 0 && order.getString("Status").equals("Stock satisfied")) {
                if (!removed) sawWaiting = true;
                else if (finished >= 0) sawRefilled = true;
            }
            if (removed && paidStock == 1) sawPaid = true;
        }

        void take() {
            check(sawWaiting && count(ledger) == 1 && player.getInventory().isEmpty(), "not ready to take");
            check(production.clickMenuButton(player, CoordinatorMenu.LEAVE_TRIP)
                    && production.clickMenuButton(player, 0), "back to drawer");
            check(player.containerMenu instanceof ProjectTableMenu pm && pm.stillValid(player), "drawer");
            var pm = (ProjectTableMenu)player.containerMenu;
            int slot = -1;
            for (int i = 0; i < pm.drawerSlots(); i++) {
                int s = ProjectTableMenu.drawerMenuSlot(i);
                if (pm.getSlot(s).getItem().is(ledger)) {slot = s; break;}
            }
            check(slot >= 0 && pm.getSlot(slot).isActive(), "ledger not on visible page");
            pm.clicked(slot, 0, ClickType.QUICK_MOVE, player);
            check(pm.getCarried().isEmpty() && pm.getSlot(slot).getItem().isEmpty()
                && count(ledger) == 0 && player.getInventory().countItem(ledger) == 1, "shift-click");
            player.closeContainer();
            removed = true;
            log("shift-clicked original ledger into player inventory. Drawer 0, pending " + pending() + ", completed " + artisan.batches());
            openOrders(false);
        }

        void station() {
            check(artisan.target().isEmpty() && !artisan.hasPersonalOrder()
                    && table.coordinator().size() == 1 && table.orderLedgers() == 0, "personal order or second job");
            var order = table.coordinator().orders(table).getFirst();
            check(order.id() == orderId && order.keepStock() && !order.once() && !order.paused()
                && order.quantity() == 1 && order.target().is(ledger) && order.recipe().equals(recipe)
                && order.stock() == count(ledger) && order.pending() == pending(), "order mismatch " + order);
            if (artisan.stationJob() != null)
                check(removed && artisan.stationJob().orderId() == orderId, "unexpected assignment");
            check(player.getInventory().countItem(ledger) == (removed ? 1 : 0)
                && player.getInventory().items.stream().allMatch(s -> s.isEmpty() || s.is(ledger)), "player stock");
            display();
        }

        void order() {
            route();
            log("before staging supply=" + supply.isEmpty() + " goods=" + goods.isEmpty()
                + " buffers=" + inlet.buffered() + "/" + outlet.buffered() + " depot=" + depotUnits()
                + " viewer=" + player.getInventory().items.stream().filter(s -> !s.isEmpty()).toList()
                + " drawer=" + table.occupiedDrawerGroups() + " fetched=" + artisan.fetched());
            // Never carry setup supplies into the order.
            player = visitor("OrderOwner");
            // Match StorageTransferGameTests. Keep menu logic and native closes without a remote client.
            var wire = player.connection.getConnection();
            new io.netty.channel.embedded.EmbeddedChannel(wire);
            player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(player.server, wire, player,
                    net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
                @Override public void send(net.minecraft.network.protocol.Packet<?> outbound) {}
            };
            stand(0, -2);
            check(basin.isEmpty() && feed.isEmpty() && brass.isEmpty() && input.buffered() == 0 && output.buffered() == 0
                    && supply.isEmpty() && goods.isEmpty() && inlet.buffered() == 0 && outlet.buffered() == 0
                    && depotUnits() == 0 && player.getInventory().isEmpty() && table.occupiedDrawerGroups() == 0
                    && artisan.fetched() == 0 && artisan.recentPickup() == null, "nonempty baseline");
            for (Item item : other)
                check(table.depositDrawer(-1, new ItemStack(item), false).isEmpty(), "staging " + item);
            check(table.depositDrawer(-1, new ItemStack(ledger), false).isEmpty() && count(ledger) == 1, "seed ledger");
            stand(-1, -2);
            player.setShiftKeyDown(true);
            player.setPose(Pose.CROUCHING);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CoordinatorContent.MODULE.get()));
            click(tablePos, aimLow());
            player.setShiftKeyDown(false);
            player.setPose(Pose.STANDING);
            check(table.hasModule(StationModule.COORDINATOR) && player.getInventory().isEmpty()
                    && artisan.batches() == 0 && pending() == 0 && !artisan.hasPersonalOrder(), "module installation");
            openOrders(true);
            player.closeContainer();
            production = null;
            log("mixer rpm=" + mixer.getSpeed() + " press rpm=" + press.getSpeed() + " wheel only, artisan rpm=" + artisan.getSpeed()
                    + ", reachable storage only collection (1,1,0), staged drawer 1 ledger + 1 mechanism + 1 book + 1 tube, empty personal target");
            watch();
            feedMetals();
            tick();
        }

        int count(Item item) { return (int)table.physicalSupplyType(item); }
        long pending() { return artisan.pendingUnits(new ItemStack(ledger)); }
        int depotCount(Item item) {
            var port = level.getCapability(Capabilities.ItemHandler.BLOCK, depotPos, Direction.SOUTH);
            int total = 0;
            for (int i = 0; i < port.getSlots(); i++) {
                var stack = port.getStackInSlot(i);
                check(stack.isEmpty() || stack.is(ingot) || stack.is(sheet), "foreign Depot stock " + stack);
                if (stack.is(item)) total += stack.getCount();
            }
            return total;
        }
        int depotUnits() { return depotCount(ingot) + depotCount(sheet); }
        int barrelCount(BarrelBlockEntity barrel, Item expected) {
            for (int i = 0; i < barrel.getContainerSize(); i++) {
                var stack = barrel.getItem(i);
                check(stack.isEmpty() || stack.is(expected), "unexpected barrel contents " + stack);
            }
            return barrel.countItem(expected);
        }

        void watch() {
            var source = new ConduitObservation.Endpoint(at(1, 1, 8), Direction.NORTH, Direction.SOUTH, 0, 0);
            var sink = new ConduitObservation.Endpoint(at(1, 1, 5), Direction.SOUTH, Direction.NORTH, 0, 0);
            meter = ConduitObservation.watch(level, sink, List.of(source), 200);
            check(meter != null, "could not observe conduit");
        }

        // The built-in probe only reports whole ticks and runs up to 200 ticks per window.
        void meter() {
            if (meter == null) return;
            var reading = meter.read(level);
            var flow = reading.sources().getFirst();
            check(flow.elsewhere() == 0 && flow.signalBlocked() == 0 && flow.noRoute() == 0, "route " + flow);
            if (reading.complete() || accepted + flow.accepted() == 2) {
                accepted += flow.accepted();
                offered += flow.offered();
                log("meter whole ticks=" + reading.ticks() + " total offered=" + offered
                    + " accepted=" + accepted + " elsewhere=" + flow.elsewhere());
                meter.close();
                meter = null;
                if (accepted < 2) watch();
            }
        }

        int basinStock(net.neoforged.neoforge.items.IItemHandler inv, Item type, boolean outputSide) {
            int total = 0;
            for (int i = 0; i < inv.getSlots(); i++) {
                var s = inv.getStackInSlot(i);
                check(s.isEmpty() || (outputSide ? s.is(ingot) : s.is(copper) || s.is(zinc)), "Basin stock " + s);
                if (s.is(type)) total += s.getCount();
            }
            return total;
        }

        int looseMetal(Item metal) {
            int total = feed.countItem(metal);
            for (var stack : input.buffer) {
                check(stack.is(copper) || stack.is(zinc), "foreign input buffer");
                if (stack.is(metal)) total += stack.getCount();
            }
            return total;
        }

        void mixerRoute() {
            check(WorkshopTrial.fittingIssue(level, rear, mixing).isEmpty()
                && Math.abs(mixer.getSpeed()) == 32 && !mixer.isOverStressed(), "mixer power or structure");
            var from = ((CopperlineConduitEntity)level.getBlockEntity(at(1, 1, 8))).port(ConduitDomain.ITEM, Direction.NORTH);
            var to = ((CopperlineConduitEntity)level.getBlockEntity(at(1, 1, 5))).port(ConduitDomain.ITEM, Direction.SOUTH);
            check(from.extract && !from.insert && to.insert && !to.extract && from.extractChannel == 0
                && to.insertChannel == 0, "port direction or channel");
        }

        String mixedStock(int downstream) {
            meter();
            int cu = basinStock(basin.getInputInventory(), copper, false);
            int zn = basinStock(basin.getInputInventory(), zinc, false);
            int alloy = basinStock(basin.getOutputInventory(), ingot, true);
            for (var s : output.buffer) check(s.is(ingot), "raw at mixer exit " + s);
            int shipped = barrelCount(brass, ingot);
            int produced = alloy + output.buffered() + shipped + downstream;
            for (int i = 0; i < feed.getContainerSize(); i++) {
                var s = feed.getItem(i);
                check(s.isEmpty() || s.is(copper) || s.is(zinc), "foreign feed");
            }
            var heat = WorkshopHeat.at(level, fire);
            String phase = "feed(Cu,Zn)=" + feed.countItem(copper) + "," + feed.countItem(zinc)
                + " mixIn=" + input.buffered() + " basin(Cu,Zn,brass)=" + cu + "," + zn + "," + alloy
                + " heat=" + heat + " mixing=" + mixer.running + " mixOut=" + output.buffered()
                + " front=" + shipped + " | ";
            check(produced == 0 || produced == 2, "partial batch " + phase + " downstream=" + downstream);
            int remaining = produced == 0 ? 1 : 0;
            check(cu + looseMetal(copper) == remaining && zn + looseMetal(zinc) == remaining,
                "missing or extra metal " + phase);
            if (!fired) {
                check(heat == HeatLevel.SMOULDERING && produced == 0, "cold bypass");
                if (cu == 1 && zn == 1 && ++coldTicks == 60) {
                    log("both metals waited in the cold Basin for 60 ticks");
                    fireBurner();
                }
            } else if (!mixed) {
                check(heat == HeatLevel.KINDLED, "lost heat");
                if (mixer.running && cu == 1 && zn == 1) hotTicks++;
                if (produced == 2) {
                    check(hotTicks > 0, "no powered mixing");
                    mixed = true;
                    log("two brass, loaded and running Kindled ticks=" + hotTicks);
                }
            }
            if (mixed) check(produced == 2, "lost alloy");
            return phase;
        }

        void tick() {
            route();
            var raw = depotCount(ingot);
            var ready = depotCount(sheet);
            int upstream = barrelCount(supply, ingot), collected = barrelCount(goods, sheet);
            int inputs = inlet.buffered(), outputs = outlet.buffered();
            boolean running = press.pressingBehaviour.running;
            int sheets = ready + outputs + collected + count(sheet);
            if (pending() == 1 || (removed && count(ledger) == 1)) sheets += 2;
            String mix = mixedStock(upstream + inputs + raw + sheets);
            String state = mix + "supply=" + upstream + " in=" + inputs + " depot(raw,sheet)=" + raw + "," + ready
                + " running=" + running + " out=" + outputs + " collection=" + collected + " fetched=" + artisan.fetched()
                + " drawer(sheets,mechanism,book,tube,ledger)=" + count(sheet) + "," + count(other[0]) + ","
                + count(other[1]) + "," + count(other[2]) + "," + count(ledger)
                + " pending=" + pending() + " batches=" + artisan.batches();
            if (!state.equals(previous)) log(state);
            previous = state;
            check(h.getTick() < 1300, "timed out " + state + " " + artisan.status());
            station();
            check(count(copper) == 0 && count(zinc) == 0
                && count(ingot) == 0 && count(ledger) <= 1
                && artisan.buffer().isEmpty() && table.bufferedCraft().isEmpty() && table.transfers.moving() == 0,
                "unexpected side stock");
            for (int i = 0; i < 9; i++) check(table.getItem(i).isEmpty(), "grid stock");
            check(level.getEntitiesOfClass(ItemEntity.class, area).isEmpty(), "drops");
            for (var s : inlet.buffer) check(s.is(ingot), "unexpected inlet " + s);
            for (var s : outlet.buffer) check(s.is(sheet), "unexpected outlet " + s);
            if (running && depot.getHeldItem().is(ingot)) rawPressTicks++;
            if (sheets > made) {
                check(rawPressTicks > 0 && sheets == made + 1, "no separate powered stroke " + state);
                log("conversion " + sheets + " running with raw for " + rawPressTicks + " ticks");
                made = sheets;
                rawPressTicks = 0;
            }
            check(sheets == made, "sheet regression");
            if (artisan.fetched() != fetched) {
                var source = artisan.recentPickup();
                check(source != null && source.item() == sheet && source.source() == Blocks.BARREL
                    && source.pos().equals(goods.getBlockPos()) && removed && artisan.fetched() > fetched && artisan.fetched() <= 2, "pickup provenance");
                long amount = artisan.fetched() - fetched;
                fetched += amount;
                log("pickup units=" + amount + " cumulative=" + fetched + " " + source.item() + " from " + source.source() + " at collection (1,1,0)");
            }
            check(fetched == sheets - ready - outputs - collected, "pickup accounting");
            if (!removed) {
                check(count(ledger) == 1 && count(sheet) == 0 && pending() == 0 && artisan.batches() == 0
                    && fetched == 0 && table.occupiedDrawerGroups() == 4 && artisan.stationJob() == null, "premature work");
                if (collected == 2) {
                    if (readySince < 0) readySince = h.getTick();
                    if (h.getTick() == readySince + 100) {
                        log("two sheets stayed in press collection for 100 ticks; " + lastMenu);
                        take();
                    }
                }
            }
            if (!paid && pending() == 1) {
                check(fetched == 2 && count(ledger) == 0 && artisan.batches() == 0, "early payment");
                paid = true;
            }
            for (var item : other) check(count(item) == (paid ? 0 : 1), "wrong debit " + item);
            if (!paid) check(count(ledger) == (removed ? 0 : 1) && count(sheet) == fetched && pending() == 0, "prepayment");
            else if (count(ledger) == 0) check(finished < 0 && pending() == 1 && artisan.batches() == 0, "pending");
            else {
                check(count(ledger) == 1 && pending() == 0 && artisan.batches() == 1 && removed
                        && table.occupiedDrawerGroups() == 1 && made == 2 && fetched == 2, "settlement");
                if (finished < 0) finished = h.getTick();
                if (h.getTick() == finished + 200) {
                    check(sawWaiting && sawPaid && sawRefilled, "missing station report " + lastMenu);
                    check(meter == null && accepted == 2 && offered == 2 && mixed && basin.isEmpty(),
                            "incomplete link " + accepted + "/" + offered);
                    log("stable +200, player ledger=1, zero drops or surplus, " + state);
                    player.closeContainer();
                    setFilter(inlet, outlet, 1, AllItems.COPPER_SHEET.get());
                    String issue = WorkshopTrial.check(level, lot, plan, true);
                    check(issue.isEmpty() && WorkshopTrial.check(level, rear, mixPlan, true).isEmpty(), "restore " + issue);
                    log("Copper Sheet restored, original Tier III line ready for a new test");
                    h.succeed();
                    return;
                }
            }
            h.runAfterDelay(1, this::tick);
        }
    }
}
