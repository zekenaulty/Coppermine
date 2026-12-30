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
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.network.handling.IPayloadContext;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class BarrelLedger810 {
    @GameTest(template = "works_lot", batch = "barrel_ledger_810", timeoutTicks = 1450)
    public static void twoFromTheCollectionBarrel(GameTestHelper h) {
        new Trial(h).start();
    }

    static final class Trial {
        final GameTestHelper h;
        final ServerLevel level;
        final VillageBlueprint family = VillageBlueprint.PRESS_HOUSE;
        final WorkshopPlan plan = WorkshopPlan.of(family, 3, "automatic");
        final WorkshopLot lot;
        final CompoundTag ticket = new CompoundTag();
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
            lot = WorkshopLot.of(family, h.absolutePos(new BlockPos(12, 1, 12)), Direction.NORTH);
            area = new AABB(Vec3.atLowerCornerOf(at(-3, 0, -4)), Vec3.atLowerCornerOf(at(8, 10, 9)));
            // Street and level approach. Stage the actual tier plan as in WorkshopPortsGameTests.
            for (int x = -3; x <= 3; x++) for (int d = -3; d <= 5; d++)
                if (d < 0 || x == 2) level.setBlockAndUpdate(at(x, 0, d), Blocks.STONE_BRICKS.defaultBlockState());
            var cells = plan.plan().oriented(lot.forward()).stream()
                .sorted(Comparator.comparingInt(c -> c.offset().getY())).toList();
            for (var c : cells) if (!c.sample().is(Blocks.WATER) && !c.sample().isAir())
                level.setBlockAndUpdate(lot.ground().offset(c.offset()), c.sample());
            for (var c : cells) if (c.symbol() == 'U')
                level.setBlockAndUpdate(lot.ground().offset(c.offset()), c.sample());
            depotPos = at(1, 1, 2);
            workerPos = at(0, 1, -1);
            tablePos = at(-1, 1, -1);
            depot = (DepotBlockEntity)level.getBlockEntity(depotPos);
            press = (MechanicalPressBlockEntity)level.getBlockEntity(depotPos.above(2));
            supply = (BarrelBlockEntity)level.getBlockEntity(at(1, 1, 4));
            inlet = (PrecisionExtractorEntity)level.getBlockEntity(at(1, 1, 3));
            outlet = (PrecisionExtractorEntity)level.getBlockEntity(at(1, 1, 1));
            goods = (BarrelBlockEntity)level.getBlockEntity(at(1, 1, 0));
            player = visitor("TrialBuilder");
        }

        ServerPlayer visitor(String name) {
            var p = VillageBoardGameTests.viewer(level, name);
            p.setShiftKeyDown(false);
            return p;
        }

        BlockPos at(int r, int y, int d) { return lot.local(r, y, d); }
        void check(boolean ok, String what) { h.assertTrue(ok, what); }
        void log(String text) { LogUtils.getLogger().info("BARREL810 {} {}", h.getTick(), text); }
        void stand(int right, int depth) {
            BlockPos p = at(right, 1, depth);
            check(level.isEmptyBlock(p) && level.isEmptyBlock(p.above())
                && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP),
                "blocked approach " + right + "," + depth + " " + level.getBlockState(p) + "/" + level.getBlockState(p.above()));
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

        void setFilter(Item item) {
            stand(2, 1);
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
            log("output slot 1=" + item + " from aisle (2,1,1), inlet empty, both First match x1 Always");
        }

        void barrel(BarrelBlockEntity b, int depth) {
            stand(2, depth);
            click(b.getBlockPos(), Vec3.atCenterOf(b.getBlockPos()));
            check(player.containerMenu instanceof ChestMenu m && m.getContainer() == b && m.stillValid(player),
                "barrel access " + depth);
        }

        void supplyBatch(Item what, int size) {
            check(supply.isEmpty() && player.getInventory().isEmpty(), "stock before feed");
            player.getInventory().setItem(1, new ItemStack(what, size));
            barrel(supply, 4);
            player.containerMenu.clicked(55, 0, ClickType.QUICK_MOVE, player);
            check(player.containerMenu.getCarried().isEmpty() && player.getInventory().isEmpty()
                    && supply.countItem(what) == size, "barrel feed");
            player.closeContainer();
            stand(2, -1);
            log("supply barrel received " + size + " " + what + " in one menu transfer");
        }

        void start() {
            h.runAfterDelay(60, () -> {
                setFilter(AllItems.COPPER_SHEET.get());
                armWhenTurning();
            });
        }

        void armWhenTurning() {
            String issue = WorkshopTrial.check(level, lot, plan, true);
            if (!issue.isEmpty()) {
                if (h.getTick() % 40 == 20) log("starting rpm=" + press.getSpeed() + " " + issue);
                check(h.getTick() < 300, "Tier III trial " + issue);
                h.runAfterDelay(1, this::armWhenTurning);
                return;
            }
            log("Tier III ready at " + press.getSpeed() + " RPM");
            WorkshopTrial.arm(level, lot, plan, ticket);
            check(!WorkshopTrial.remaining(level, lot, plan, ticket).isEmpty(), "stale trial");
            supplyBatch(Items.COPPER_INGOT, 1);
            h.runAfterDelay(1, this::trial);
        }

        void trial() {
            check(h.getTick() < 600, "copper trial timeout");
            if (goods.isEmpty()) {
                h.runAfterDelay(1, this::trial);
                return;
            }
            check(goods.countItem(AllItems.COPPER_SHEET.get()) == 1
                    && WorkshopTrial.remaining(level, lot, plan, ticket).isEmpty()
                    && WorkshopTrial.check(level, lot, plan, false).isEmpty(), "unverified copper delivery");
            WorkshopTrial.clear(level, lot, plan, ticket);
            barrel(goods, 0);
            player.containerMenu.clicked(0, 0, ClickType.QUICK_MOVE, player);
            player.closeContainer();
            check(goods.isEmpty() && player.getInventory().countItem(AllItems.COPPER_SHEET.get()) == 1,
                    "remove trial product");
            log("copper intake, press and delivery credited, trial cleared, builder retained trial sheet");
            // Independent inventory. The commissioning viewer is never used again.
            player = visitor("LedgerMaker");
            install();
            h.runAfterDelay(60, this::order);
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
            setFilter(sheet);
            log("table (-1,1,-1), worker (0,1,-1), mill over table, gearbox over worker, aisle and menus accessible");
        }

        void route() {
            check(plan.ready(level, lot) && WorkshopTrial.fittingIssue(level, lot, family).isEmpty(),
                "lot, water drive or funnels changed");
            check(Math.abs(press.getSpeed()) == 8 && !press.isOverStressed()
                    && Math.abs(artisan.getSpeed()) == 64 && !artisan.isOverStressed(),
                    "power " + press.getSpeed() + "/" + artisan.getSpeed());
            var reach = GolemReach.around(level, workerPos, tablePos).storagePositions();
            check(reach.equals(List.of(goods.getBlockPos())), "reach " + reach);
        }

        void order() {
            route();
            log("before staging supply=" + supply.isEmpty() + " goods=" + goods.isEmpty()
                + " buffers=" + inlet.buffered() + "/" + outlet.buffered() + " depot=" + depotUnits()
                + " viewer=" + player.getInventory().items.stream().filter(s -> !s.isEmpty()).toList()
                + " drawer=" + table.occupiedDrawerGroups() + " fetched=" + artisan.fetched());
            // Exclude all equipment, placement returns and trial materials from the ordering inventory.
            player = visitor("OrderOwner");
            stand(0, -2);
            check(supply.isEmpty() && goods.isEmpty() && inlet.buffered() == 0 && outlet.buffered() == 0
                    && depotUnits() == 0 && player.getInventory().isEmpty() && table.occupiedDrawerGroups() == 0
                    && artisan.fetched() == 0 && artisan.recentPickup() == null, "nonempty baseline");
            for (Item item : other)
                check(table.depositDrawer(-1, new ItemStack(item), false).isEmpty(), "staging " + item);
            artisan.selectPlayerPolicy(new ItemStack(ledger));
            artisan.commission(player);
            artisan.select(new ItemStack(ledger), null);
            artisan.configureProduction(ProductionSettings.NEW_ORDER);
            check(artisan.mode() == ArtisanGolemEntity.Mode.CRAFTING && artisan.remainingCrafts() == 1
                    && artisan.batches() == 0 && pending() == 0
                    && ResourceLocation.parse("coppermine:order_ledger").equals(artisan.selected()), "personal Craft 1");
            log("press rpm=" + press.getSpeed() + " wheel only, artisan rpm=" + artisan.getSpeed()
                    + ", reachable storage only collection (1,1,0), all empty except 1 mechanism + 1 book + 1 tube");
            supplyBatch(ingot, 2);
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

        void tick() {
            route();
            var raw = depotCount(ingot);
            var ready = depotCount(sheet);
            int upstream = barrelCount(supply, ingot), collected = barrelCount(goods, sheet);
            int inputs = inlet.buffered(), outputs = outlet.buffered();
            boolean running = press.pressingBehaviour.running;
            String state = "supply=" + upstream + " in=" + inputs + " depot(raw,sheet)=" + raw + "," + ready
                + " running=" + running + " out=" + outputs + " collection=" + collected + " fetched=" + artisan.fetched()
                + " drawer(sheets,mechanism,book,tube,ledger)=" + count(sheet) + "," + count(other[0]) + ","
                + count(other[1]) + "," + count(other[2]) + "," + count(ledger)
                + " pending=" + pending() + " batches=" + artisan.batches();
            if (!state.equals(previous)) log(state);
            previous = state;
            check(h.getTick() < 1300, "timed out " + state + " " + artisan.status());
            check(player.getInventory().isEmpty() && count(ingot) == 0 && count(ledger) <= 1
                && artisan.buffer().isEmpty() && table.bufferedCraft().isEmpty() && table.transfers.moving() == 0,
                "unexpected side stock");
            for (int i = 0; i < 9; i++) check(table.getItem(i).isEmpty(), "grid stock");
            check(level.getEntitiesOfClass(ItemEntity.class, area).isEmpty(), "drops");
            for (var s : inlet.buffer) check(s.is(ingot), "unexpected inlet " + s);
            for (var s : outlet.buffer) check(s.is(sheet), "unexpected outlet " + s);
            if (running && depot.getHeldItem().is(ingot)) rawPressTicks++;
            int sheets = ready + outputs + collected + count(sheet);
            if (pending() == 1 || count(ledger) == 1) sheets += 2;
            check(upstream + inputs + raw + sheets == 2, "conservation " + state);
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
                    && source.pos().equals(goods.getBlockPos()) && artisan.fetched() == fetched + 1, "pickup provenance");
                fetched++;
                log("pickup " + fetched + " " + source.item() + " from " + source.source() + " at collection (1,1,0)");
            }
            check(fetched == sheets - ready - outputs - collected, "pickup accounting");
            if (!paid && pending() == 1) {
                check(fetched == 2 && count(ledger) == 0 && artisan.batches() == 0, "early payment");
                paid = true;
            }
            for (var item : other) check(count(item) == (paid ? 0 : 1), "wrong debit " + item);
            if (!paid) check(count(ledger) == 0 && count(sheet) == fetched && pending() == 0, "prepayment");
            else if (count(ledger) == 0) check(finished < 0 && pending() == 1 && artisan.batches() == 0, "pending");
            else {
                check(count(ledger) == 1 && pending() == 0 && artisan.batches() == 1 && artisan.remainingCrafts() == 0
                        && table.occupiedDrawerGroups() == 1 && made == 2 && fetched == 2, "settlement");
                if (finished < 0) finished = h.getTick();
                if (h.getTick() == finished + 120) {
                    log("stable +120, zero drops or side stock, " + state);
                    setFilter(AllItems.COPPER_SHEET.get());
                    String issue = WorkshopTrial.check(level, lot, plan, true);
                    check(issue.isEmpty(), "restore " + issue);
                    log("Copper Sheet restored, original Tier III line ready for a new test");
                    h.succeed();
                    return;
                }
            }
            h.runAfterDelay(1, this::tick);
        }
    }
}
