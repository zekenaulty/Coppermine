package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import dev.zythis.coppermine.MachineItemSides.Face;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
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
public final class PressLedger810 {
    @GameTest(template = "village_lot", batch = "press_ledger_810", timeoutTicks = 1550)
    public static void pressToLedger(GameTestHelper h) {
        new Trial(h).start();
    }

    static final class Trial {
        final GameTestHelper h;
        final ServerLevel level;
        final ServerPlayer player;
        final boolean lever = "lever".equals(System.getProperty("coppermine.pressTrial"));
        final Item ingot = AllItems.BRASS_INGOT.get(), sheet = AllItems.BRASS_SHEET.get();
        final Item ledger = CoordinatorContent.LEDGER.get();
        final Item[] other = {AllItems.PRECISION_MECHANISM.get(), Items.BOOK, AllItems.ELECTRON_TUBE.get()};
        final BlockPos depotPos, tablePos, workerPos;
        final DepotBlockEntity depot;
        final KineticBlockEntity press;
        final ProjectTableEntity table;
        final ArtisanGolemEntity artisan;
        int fed, pressed;
        long releaseAt = -1, first = -1, done = -1;
        boolean receivedBoth, paid;

        Trial(GameTestHelper helper) {
            h = helper;
            level = h.getLevel();
            var box = VillageJobGameTests.build(h, VillageJobs.PRESSWRIGHT, WorldStarts.Kind.SKY, Rotation.NONE);
            depotPos = VillageJobGameTests.find(level, box, AllBlocks.DEPOT.get());
            var head = VillageJobGameTests.find(level, box, AllBlocks.MECHANICAL_PRESS.get());
            check(head.equals(depotPos.above(2)), "press position");
            depot = (DepotBlockEntity)level.getBlockEntity(depotPos);
            press = (KineticBlockEntity)level.getBlockEntity(head);
            tablePos = depotPos.south();
            workerPos = tablePos.south();
            player = VillageBoardGameTests.viewer(level, "SheetMaker");
            player.setYRot(-90);
            player.setShiftKeyDown(false);
            for (var p : new BlockPos[]{tablePos, workerPos, tablePos.above(), workerPos.above()})
                check(level.isEmptyBlock(p), "occupied " + p);
            place(tablePos, ProjectTableContent.BLOCK.get().asItem());
            table = (ProjectTableEntity)level.getBlockEntity(tablePos);
            place(workerPos, ArtisanGolemContent.ITEM.get());
            artisan = (ArtisanGolemEntity)level.getBlockEntity(workerPos);
            check(table.front() == Direction.WEST && tablePos.equals(artisan.locateCandidateWorkstationPos()),
                    "connection");
            RollCrusherGameTests.motor(level, workerPos.above(), Direction.DOWN, 64);
            if (lever) place(tablePos.above(), Items.LEVER);
            log("layout depot=" + depotPos.offset(-box.minX(), -box.minY(), -box.minZ()).toShortString()
                    + " table=south artisan=south+2 motor=above lever=" + lever);
        }

        void check(boolean ok, String what) { h.assertTrue(ok, what); }
        void log(String text) { LogUtils.getLogger().info("PRESS810 {} {}", h.getTick(), text); }
        void stand(BlockPos p) {
            var aisle = p.west().atY(depotPos.getY());
            check(level.isEmptyBlock(aisle) && level.isEmptyBlock(aisle.above())
                    && level.getBlockState(aisle.below()).isFaceSturdy(level, aisle.below(), Direction.UP), "aisle");
            player.setPos(Vec3.atBottomCenterOf(aisle));
        }
        void click(BlockPos p, Vec3 target) {
            var hit = level.clip(new ClipContext(player.getEyePosition(), target, ClipContext.Block.OUTLINE,
                    ClipContext.Fluid.NONE, player));
            check(hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(p) && player.canInteractWithBlock(p, 0), "reach " + p + " hit " + hit);
            var result = player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
            check(result.consumesAction(), "click " + p + " " + result);
        }
        void place(BlockPos p, Item item) {
            stand(p);
            player.setShiftKeyDown(true);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
            click(p.below(), Vec3.atBottomCenterOf(p).add(0, -.05, 0));
            player.setShiftKeyDown(false);
            check(level.getBlockState(p).getBlock().asItem() == item && player.getMainHandItem().isEmpty(),
                    "placement " + item);
        }
        void pause(boolean on) {
            stand(tablePos);
            player.getInventory().selected = 8;
            click(tablePos.above(), Vec3.atBottomCenterOf(tablePos.above()).add(0, .08, 0));
            check(level.getBlockState(tablePos.above()).getValue(BlockStateProperties.POWERED) == on
                    && level.hasNeighborSignal(tablePos) == on, "lever");
            log(on ? "pause" : "release");
        }
        void start() {
            stand(tablePos);
            var menu = new ProjectTableMenu(1, player.getInventory(), table);
            player.containerMenu = menu;
            menu.broadcastChanges();
            check(menu.clickMenuButton(player, ProjectTableMenu.SIDES)
                    && menu.clickMenuButton(player, ProjectTableMenu.sideButton(Face.RIGHT, ProjectTableEntity.PortMode.INPUT))
                    && menu.clickMenuButton(player, ProjectTableMenu.transferButton(Face.RIGHT, StationItemTransfer.FROM_BLOCK)),
                    "table controls");
            player.closeContainer();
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
            if (lever) pause(true);
            h.runAfterDelay(60, this::ready);
        }

        int count(Item item) { return (int)table.physicalSupplyType(item); }
        void cleanRoute() {
            check(player.getInventory().countItem(ingot) == 2 - fed && player.getInventory().countItem(sheet) == 0
                    && player.getInventory().countItem(ledger) == 0 && artisan.buffer().isEmpty()
                    && table.bufferedCraft().isEmpty(), "unexpected stock outside the drawer");
            for (int i = 0; i < 9; i++) check(table.getItem(i).isEmpty(), "unexpected grid item");
        }
        boolean pulled() { return (table.transfers.moving() & (1 << Face.RIGHT.ordinal())) != 0; }
        long pending() { return artisan.pendingUnits(new ItemStack(ledger)); }
        void ready() {
            check(press.getSpeed() != 0 && !press.isOverStressed() && artisan.getSpeed() != 0
                    && !artisan.isOverStressed(), "power " + press.getSpeed() + "/" + artisan.getSpeed());
            check(depot.getHeldItem().isEmpty() && count(ingot) == 0 && count(sheet) == 0 && count(ledger) == 0
                    && artisan.buffer().isEmpty() && player.getInventory().countItem(ingot) == 2, "baseline");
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
            check(depot.getHeldItem().is(ingot) && depot.getHeldItem().getCount() == 1
                    && player.getInventory().countItem(ingot) == 2-fed, "depot input");
            log("fed " + fed);
        }
        String stock() {
            return "depot=" + depot.getHeldItem() + " drawerIngot=" + count(ingot) + " sheets=" + count(sheet)
                    + " others=" + count(other[0]) + "/" + count(other[1]) + "/" + count(other[2])
                    + " pending=" + pending() + " ledger=" + count(ledger) + " batches=" + artisan.batches() + " " + artisan.status();
        }
        void tick() {
            check(h.getTick() < 1450, "timeout " + stock());
            if (!lever && count(ingot) > 0) {
                log("raw ingot extracted " + stock());
                check(pulled() && fed == 1 && pressed == 0 && count(ingot) == 1 && count(sheet) == 0 && count(ledger) == 0
                        && depot.getHeldItem().isEmpty(), "direct control");
                h.succeed();
                return;
            }
            check(count(ingot) == 0 && count(ledger) <= 1,
                    "unexpected transfer " + stock());
            if (pressed < fed && depot.getHeldItem().is(sheet)) {
                check(depot.getHeldItem().getCount() == 1, "sheet count");
                pressed++;
                log("pressed " + pressed + " " + stock());
                check(lever, "direct control no longer took raw input");
                releaseAt = h.getTick() + 40;
            }
            if (releaseAt >= 0) {
                check(depot.getHeldItem().is(sheet) && depot.getHeldItem().getCount() == 1
                        && count(sheet) == fed - 1 && level.hasNeighborSignal(tablePos), "pause failed " + stock());
                if (h.getTick() == releaseAt) {
                    pause(false);
                    releaseAt = -1;
                }
            }
            if (lever) cleanRoute();
            if (fed == 1 && (count(sheet) == 1 || first >= 0)) {
                if (first < 0) {
                    check(pulled(), "no transfer on configured face");
                    first = h.getTick();
                    log("first sheet arrived " + stock());
                }
                check(count(sheet) == 1 && count(ledger) == 0 && artisan.batches() == 0 && artisan.remainingCrafts() == 1
                        && pending() == 0 && depot.getHeldItem().isEmpty(), stock());
                for (Item item : other) check(count(item) == 1, "spent early");
                if (h.getTick() - first == 100) {
                    check(artisan.hasLinkedWorkstation() && !artisan.isPausedByRedstone() && artisan.getSpeed() != 0, stock());
                    log("wait confirmed " + stock());
                    pause(true);
                }
                if (h.getTick() - first == 120) feed();
            }
            if (pressed == 2 && !receivedBoth && depot.getHeldItem().isEmpty()) {
                check(pulled() && (count(sheet) == 2 || pending() == 1), "second transfer " + stock());
                receivedBoth = true;
                log("second sheet transferred " + stock());
            }
            if (!paid && pending() == 1) {
                check(receivedBoth && count(sheet) == 0 && count(ledger) == 0 && artisan.batches() == 0, stock());
                for (Item item : other) check(count(item) == 0, "missing debit");
                paid = true;
                log("paid " + stock());
            }
            if (done >= 0 || count(ledger) == 1) {
                if (done < 0) {
                    done = h.getTick();
                    log("finished " + stock());
                }
                check(count(ledger) == 1 && paid && pressed == 2 && fed == 2 && first >= 0 && count(sheet) == 0 && artisan.batches() == 1
                        && artisan.remainingCrafts() == 0 && depot.getHeldItem().isEmpty(), stock());
                for (Item item : other) check(count(item) == 0, "unspent ingredient");
                if (h.getTick() - done == 120) {
                    check(artisan.buffer().isEmpty() && pending() == 0, stock());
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
