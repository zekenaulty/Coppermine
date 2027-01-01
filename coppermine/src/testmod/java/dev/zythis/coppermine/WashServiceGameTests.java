package dev.zythis.coppermine;

import static dev.zythis.coppermine.BuildingSession.Action.*;
import static dev.zythis.coppermine.WashHouseJobs.item;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllItems;
import dev.zythis.coppermine.WashCommissionGameTests.Site;
import dev.zythis.coppermine.WashOrderGameTests.Line;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.LockCode;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WashServiceGameTests {
    // Refresh one tick after each transfer. Service deliberately omits the current partial tick.
    private static final class Page {
        final Site site;
        CompoundTag menu;

        Page(Site site) { this.site = site; }

        CompoundTag click(BuildingSession.Action action, int index) {
            menu = BuildingSession.act(site.player, new BuildingSession.Request(action, menu.getUUID("Session"), index, ""));
            site.line.h.assertTrue(menu.contains("Service"), "missing Service response to " + action);
            return menu.getCompound("Service");
        }

        CompoundTag open() {
            var player = site.player;
            var building = CompletedBuilding.find(player.serverLevel(), site.id);
            var pos = BlockPos.of(building.data().getLong(BuildingPlaque.KEY));
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setPos(Vec3.atBottomCenterOf(pos.relative(building.facing().getOpposite())));
            var door = new BuildingSession.Door(BuildingSession.Kind.PLAQUE, pos, player.level().dimension().location().toString(), "");
            menu = BuildingSession.overview(player, door, building, 0, "");
            site.line.h.assertTrue(menu.contains("Service"), "Wash missing at plaque " + pos);
            return click(SERVICE, 0);
        }

        void watching(CompoundTag data, BlockPos pos) {
            site.line.h.assertTrue(data.getString("Receiver").endsWith(pos.toShortString())
                && data.getBoolean("Watching") && !data.contains("Accepted"), "wrong or inherited sample " + data.getString("Receiver"));
        }
    }

    @GameTest(template = "works_lot", batch = "wash_service", timeoutTicks = 1000)
    public static void reliefStockIsNotStreetDelivery(GameTestHelper h) {
        var line = new Line(h, 3, Direction.WEST);
        var site = new Site(line);
        var page = new Page(site);
        var metal = item("washed_iron_grain");
        h.startSequence().thenIdle(90).thenExecute(() -> {
            site.teach(false);
            site.job("mixed_fines");
            line.street.setItem(0, new ItemStack(metal, 5));
            page.watching(page.open(), line.street.getBlockPos());
            line.plate.setHeldItem(new ItemStack(Items.FLINT, 4));
        }).thenWaitUntil(() -> h.assertTrue(line.relief.countItem(Items.FLINT) + line.side.countItem(Items.FLINT) == 4,
            "waiting on side products")).thenExecuteAfter(1, () -> {
            var side = page.click(SERVICE, 0);
            h.assertTrue(side.contains("Accepted") && side.getInt("Accepted") == 0, "side goods or old stock counted");
            line.source.setItem(0, new ItemStack(item("iron_fines"), 2));
        }).thenWaitUntil(() -> h.assertTrue(line.street.countItem(metal) == 9, "waiting on street wash"))
          .thenExecuteAfter(1, () -> {
            var now = page.click(SERVICE, 0);
            h.assertTrue(now.getInt("Accepted") == 4 && now.getBoolean("Delivering"), "street count " + now.getInt("Accepted"));
            line.street.clearContent();
        }).thenIdle(22).thenExecute(() -> {
            var after = page.click(SERVICE, 0);
            h.assertTrue(after.contains("Accepted") && after.getInt("Accepted") == 0 && !after.getBoolean("Delivering"),
                "played back after collection");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "wash_service", timeoutTicks = 1100)
    public static void assaySwitchWatchesOnlyTheFinalReceiver(GameTestHelper h) {
        var line = new Line(h, 5, Direction.EAST);
        var chamber = WashTowerGameTests.chamber(line, 256);
        chamber.tank().fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE);
        WashTowerGameTests.rack(line, 2, 6);
        WashTowerGameTests.rack(line, 1, 7);
        var site = new Site(line);
        var page = new Page(site);
        var top = line.bin(1, 7, 6);
        var fired = line.bin(1, 1, 6);
        var wet = line.bin(1, 4, 5);
        var kiln = (IntegratedKilnEntity) h.getLevel().getBlockEntity(line.lot.local(1, 3, 6));
        h.startSequence().thenIdle(90).thenExecute(() -> {
            site.teach(false);
            site.job("wash_piles");
            for (int i = 0; i < 27; i++) fired.setItem(i, new ItemStack(Items.STONE, 64));
            var opening = page.open();
            page.watching(opening, fired.getBlockPos());
            h.assertTrue(opening.getString("Bill").contains("Iron Ingot"), "fired bill");
            top.setItem(0, new ItemStack(item("iron_fines_pile")));
            line.bin(2, 3, 5).setItem(0, new ItemStack(Items.CHARCOAL));
        }).thenWaitUntil(() -> h.assertTrue(kiln.countItem(Items.IRON_INGOT) == 3, "no paid charge"))
          .thenIdle(42).thenExecute(() -> {
            var full = page.click(SERVICE, 0);
            h.assertTrue(full.getBoolean("DeliveryBlocked") && full.getInt("Accepted") == 0
                && full.getString("Fault").contains("fired barrel"), "full outlet " + full.getString("Fault"));
            var busy = page.click(JOB, site.index("wash_dough"));
            h.assertTrue(busy.getBoolean("Busy") && !busy.getBoolean("Confirm")
                && busy.getString("JobKey").equals("wash_piles"), "switched over live charge");
            fired.removeItem(0, 64);
        }).thenWaitUntil(() -> h.assertTrue(fired.countItem(Items.IRON_INGOT) == 3, "new room unused"))
          .thenExecuteAfter(1, () -> {
            var fresh = page.click(SERVICE, 0);
            h.assertTrue(fresh.getInt("Accepted") == 3, "renewed space " + fresh.getInt("Accepted"));
            var preview = page.click(JOB, site.index("wash_dough"));
            h.assertTrue(preview.getString("Preview").contains("Wheat Flour"), "dough bill");
            var changed = page.click(CONFIRM, 0);
            page.watching(changed, wet.getBlockPos());
            h.assertFalse(changed.getString("Bill").contains("charcoal"), "dough needs no fuel");
            top.setItem(0, AllItems.WHEAT_FLOUR.asStack());
        }).thenWaitUntil(() -> h.assertTrue(wet.countItem(AllItems.DOUGH.get()) == 1, "no dough"))
          .thenExecuteAfter(1, () -> {
            var report = page.click(SERVICE, 0);
            h.assertTrue(report.getInt("Accepted") == 1 && fired.countItem(Items.IRON_INGOT) == 3,
                "wrong dough receipt " + report.getInt("Accepted"));
            var clean = wet.saveCustomOnly(h.getLevel().registryAccess());
            var locked = clean.copy();
            new LockCode("fixture").addToTag(locked);
            wet.loadCustomOnly(locked, h.getLevel().registryAccess());
            var denied = page.click(SERVICE, 0);
            h.assertTrue(denied.getBoolean("CheckAccess") && !denied.getBoolean("Watching")
                && !denied.contains("Accepted"), "locked receiver disclosure");
            wet.loadCustomOnly(clean, h.getLevel().registryAccess());
            page.watching(page.click(SERVICE, 0), wet.getBlockPos());
            LogUtils.getLogger().info("WASH_SERVICE blocked=0 resumed=3Fe switched=1dough locked=unknown");
        }).thenSucceed();
    }
}
