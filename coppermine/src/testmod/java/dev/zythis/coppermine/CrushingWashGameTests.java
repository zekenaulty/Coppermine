package dev.zythis.coppermine;

import static dev.zythis.coppermine.AdvancedWorksGameTests.item;
import static dev.zythis.coppermine.ConduitDomain.ITEM;
import static dev.zythis.coppermine.VillageBlueprint.WASH_HOUSE;
import static dev.zythis.coppermine.VillageBlueprint.WHEEL_HOUSE;

import com.mojang.logging.LogUtils;
import com.simibubi.create.content.kinetics.crusher.CrushingWheelControllerBlockEntity;
import com.simibubi.create.content.logistics.chute.ChuteBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class CrushingWashGameTests {
    // Stage the two drawings, outlet sample, marker and hopper inputs. Let both water drives run normally.
    @GameTest(template = "works_lot", batch = "crushing_starter", timeoutTicks = 1400)
    public static void crushingHouseFeedsOnlyIronToWashHouseAfterReload(GameTestHelper h) {
        var line = new Line(h);
        h.startSequence().thenWaitUntil(line::ready).thenExecute(line::connect)
            .thenExecute(line::feed).thenWaitUntil(line::cutReady).thenExecute(line::recordCut).thenWaitUntil(line::caught)
            .thenIdle(40).thenExecute(line::stopped).thenExecute(line::reload)
            .thenIdle(40).thenExecute(line::stopped).thenExecute(line::toggleInlet)
            .thenWaitUntil(line::washing).thenWaitUntil(() -> line.delivered(2))
            .thenExecute(line::feed).thenWaitUntil(line::cutReady).thenExecute(line::recordCut)
            .thenWaitUntil(line::washing).thenWaitUntil(() -> line.delivered(4)).thenIdle(60)
            .thenExecute(() -> line.delivered(4)).thenExecute(line::collect).thenSucceed();
    }

    static final class Line {
        final GameTestHelper h;
        final ServerLevel level;
        final ServerPlayer player;
        final WorkshopLot wash, crush;
        final WorkshopPlan plan = WorkshopPlan.of(WASH_HOUSE, 3, "automatic");
        final Item iron = OreAssayMachineGameTests.fines("iron");
        final Item grain = OreAssayMachineGameTests.grain("iron");
        final Set<Item> required = Set.of(iron, OreAssayMachineGameTests.fines("copper"),
            OreAssayMachineGameTests.fines("zinc"), item("coppermine:clay_dust"));
        final Set<Item> optional = Set.of(Items.FLINT, Items.CLAY_BALL, item("coppermine:coal_dust"));
        final Map<Item, Integer> retained = new HashMap<>();
        int cobbleBeforeMarker;

        Line(GameTestHelper h) {
            this(h, WorkshopLot.of(WASH_HOUSE, h.absolutePos(new BlockPos(10, 1, 21)), Direction.NORTH),
                VillageBoardGameTests.viewer(h.getLevel(), "Gravel"));
            WorkshopPortsGameTests.fit(h, wash, plan);
            WashOrderGameTests.front(h, wash);
        }

        // The joined line supplies its own already fitted Wash House and viewer.
        Line(GameTestHelper h, WorkshopLot wash, ServerPlayer player) {
            this.h = h;
            this.wash = wash;
            this.player = player;
            level = h.getLevel();
            player.setGameMode(GameType.SURVIVAL);
            player.setShiftKeyDown(false);
            crush = WorkshopLot.of(WHEEL_HOUSE, wash.local(4, 0, 11), Direction.WEST);
            h.assertFalse(crush.bounds().intersects(wash.bounds()), "overlapping workshops");
            CrushingHouseGameTests.build(h, crush);
            // Level terrain under the path, including the street outside the wash entrance.
            for (int r = 1; r <= 2; r++) {
                for (int d = -2; d <= 10; d++) {
                    var ground = wash.local(r, 0, d);
                    if (level.isEmptyBlock(ground)) level.setBlockAndUpdate(ground, Blocks.COBBLESTONE.defaultBlockState());
                }
            }
            var area = new AABB(wash.local(-2, 0, 0)).minmax(new AABB(wash.local(6, 11, 17)));
            h.onEachTick(() -> h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, area).isEmpty(), "spilled product"));
        }

        Container barrel(int depth) { return (Container) level.getBlockEntity(wash.local(1, 1, depth)); }
        Container catchBarrel() { return (Container) level.getBlockEntity(crush.local(2, 1, 2)); }
        Container hopper() { return (Container) level.getBlockEntity(crush.local(2, 4, 2)); }
        CopperlineConduitEntity pipe(int depth) { return (CopperlineConduitEntity) level.getBlockEntity(wash.local(1, 1, depth)); }

        void ready() {
            for (var cell : WHEEL_HOUSE.cells(crush.ground().above(), crush.forward()))
                h.assertTrue(VillageBlueprint.matches(level, cell), "waiting for " + cell);
            String wait = WorkshopTrial.check(level, wash, plan, true);
            h.assertTrue(plan.ready(level, wash) && WorkshopFanDrive.safe(level, wash, WASH_HOUSE)
                && wait.isEmpty(), "waiting for wash " + wait);
        }

        void connectTap() {
            // The crusher checks clearance at inspection. Fit the rear tap afterwards, before filling the aisle.
            var feet = crush.local(0, 1, 3);
            var target = crush.local(2, 1, 2);
            player.setShiftKeyDown(true);
            use(feet, target, Vec3.atCenterOf(target).add(-0.499, 0, 0), new ItemStack(SolarThermalContent.CONDUIT_ITEM.get()));
            player.setShiftKeyDown(false);
            h.assertTrue(pipe(13) != null && player.getMainHandItem().isEmpty(), "cannot attach behind catch barrel");
            var menu = port(feet, 13, Direction.EAST);
            h.assertTrue(menu.clickMenuButton(player, ConduitMenu.FILTER_SIDE)
                && menu.setGhost(0, new ItemStack(iron), FluidStack.EMPTY)
                && menu.clickMenuButton(player, ConduitMenu.EXTRACT), "cannot select Iron Fines");
            player.closeContainer();
        }

        void connect() {
            connectTap();
            for (int d = 12; d >= 5; d--) {
                var pos = wash.local(1, 1, d);
                h.assertTrue(level.isEmptyBlock(pos), "obstructed conduit run " + d + " " + level.getBlockState(pos));
                level.setBlockAndUpdate(pos, SolarThermalContent.CONDUIT.get().defaultBlockState());
            }
            toggleInlet();
            h.assertTrue(pipe(5).port(ITEM, Direction.SOUTH).insert, "receiver never opened");
            toggleInlet();
            // Placing the tap can earn a Building dividend of four cobblestone.
            cobbleBeforeMarker = player.getInventory().countItem(Items.COBBLESTONE);
            catchBarrel().setItem(0, new ItemStack(Items.COBBLESTONE));
            retained.put(Items.COBBLESTONE, 1);
        }

        void use(BlockPos feet, BlockPos target, ItemStack held) {
            use(feet, target, Vec3.atCenterOf(target), held);
        }

        void use(BlockPos feet, BlockPos target, Vec3 aim, ItemStack held) {
            player.setPos(Vec3.atBottomCenterOf(feet));
            player.setItemInHand(InteractionHand.MAIN_HAND, held);
            var hit = level.clip(new ClipContext(player.getEyePosition(), aim,
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
            h.assertTrue(level.noCollision(player) && level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)
                && player.canInteractWithBlock(target, 0) && hit.getBlockPos().equals(target),
                "no access from " + feet + " " + level.getBlockState(feet) + " floor " + level.getBlockState(feet.below())
                    + " head " + level.getBlockState(feet.above()) + " to " + target + " hit " + hit.getBlockPos());
            player.gameMode.useItemOn(player, level, held, InteractionHand.MAIN_HAND, hit);
        }

        ConduitMenu port(BlockPos feet, int depth, Direction side) {
            use(feet, wash.local(1, 1, depth), OmniToolGameTests.fresh());
            h.assertTrue(player.containerMenu instanceof ConduitMenu menu && menu.domain() == ITEM
                && menu.clickMenuButton(player, side.ordinal()), "cannot configure " + side);
            return (ConduitMenu) player.containerMenu;
        }

        void toggleInlet() {
            var menu = port(wash.local(2, 1, 6), 5, Direction.SOUTH);
            h.assertTrue(menu.clickMenuButton(player, ConduitMenu.INSERT), "wash receiver inaccessible");
            player.closeContainer();
        }

        void collect() {
            h.assertTrue(plan.ready(level, wash) && WorkshopFanDrive.safe(level, wash, WASH_HOUSE), "wash drive disturbed");
            for (var cell : WHEEL_HOUSE.cells(crush.ground().above(), crush.forward()))
                if (cell.symbol() != 'A' || !level.getBlockState(cell.pos()).is(SolarThermalContent.CONDUIT.get()))
                    h.assertTrue(VillageBlueprint.matches(level, cell), "disturbed " + cell);
            use(crush.local(2, 1, 0), crush.local(2, 1, 2), ItemStack.EMPTY);
            h.assertTrue(player.containerMenu instanceof ChestMenu menu && menu.getContainer() == catchBarrel(), "catch blocked");
            var marker = player.containerMenu.getSlot(0).getItem();
            int before = player.getInventory().countItem(Items.COBBLESTONE);
            h.assertTrue(marker.is(Items.COBBLESTONE) && marker.getCount() == 1 && before == cobbleBeforeMarker,
                "marker moved before collection · cobblestone " + cobbleBeforeMarker + " → " + before + ", slot zero " + marker);
            player.containerMenu.clicked(0, 0, ClickType.QUICK_MOVE, player);
            retained.remove(Items.COBBLESTONE);
            int after = player.getInventory().countItem(Items.COBBLESTONE);
            var remaining = contents(catchBarrel());
            h.assertTrue(after == before + 1 && player.containerMenu.getSlot(0).getItem().isEmpty() && remaining.equals(retained),
                "cannot collect earlier stock independently · cobblestone " + cobbleBeforeMarker + " → " + after
                    + ", catch " + remaining + ", expected " + retained);
            player.closeContainer();
            use(wash.local(1, 1, -2), wash.local(1, 1, 0), ItemStack.EMPTY);
            h.assertTrue(player.containerMenu instanceof ChestMenu menu && menu.getContainer() == barrel(0), "output blocked");
            player.containerMenu.clicked(0, 0, ClickType.QUICK_MOVE, player);
            int grains = player.getInventory().countItem(grain);
            h.assertTrue(grains == 4 && barrel(0).isEmpty(), "failed to collect washed iron · held " + grains
                + ", remaining " + contents(barrel(0)));
            LogUtils.getLogger().info("Catch marker · cobblestone {} → {}, retained {}, washed grains {}", before, after, remaining, grains);
            player.closeContainer();
        }

        void feed() { hopper().setItem(0, new ItemStack(Items.GRAVEL)); }

        // Round-trip both endpoint barrels and every conduit through saved NBT with To block off.
        void reload() {
            reload(crush.local(2, 1, 2));
            for (int d = 4; d <= 13; d++) reload(wash.local(1, 1, d));
        }

        void reload(BlockPos pos) {
            var state = level.getBlockState(pos);
            var saved = level.getBlockEntity(pos).saveWithFullMetadata(level.registryAccess());
            level.removeBlockEntity(pos);
            level.setBlockEntity(BlockEntity.loadStatic(pos, state, saved, level.registryAccess()));
        }

        static void add(Map<Item, Integer> counts, ItemStack stack) {
            if (!stack.isEmpty()) counts.merge(stack.getItem(), stack.getCount(), Integer::sum);
        }

        static Map<Item, Integer> contents(Container inventory) {
            var counts = new HashMap<Item, Integer>();
            for (int i = 0; i < inventory.getContainerSize(); i++) add(counts, inventory.getItem(i));
            return counts;
        }

        Map<Item, Integer> inFlight() {
            var cut = new HashMap<Item, Integer>();
            var held = ((CrushingWheelControllerBlockEntity) level.getBlockEntity(crush.local(2, 3, 2))).inventory;
            for (int i = 0; i < held.getSlots(); i++) add(cut, held.getStackInSlot(i));
            add(cut, ((ChuteBlockEntity) level.getBlockEntity(crush.local(2, 2, 2))).getItem());
            return cut;
        }

        void cutReady() {
            h.assertTrue(inFlight().containsKey(iron), "waiting for iron in wheels or chute");
        }

        // Measure the actual rolls before the iron leaves. Compare the settled stock with this independent count.
        void recordCut() {
            var cut = inFlight();
            contents(catchBarrel()).forEach((item, n) -> cut.merge(item, n, Integer::sum));
            retained.forEach((item, n) -> cut.merge(item, -n, Integer::sum));
            cut.values().removeIf(n -> n == 0);
            h.assertTrue(cut.keySet().containsAll(required) && cut.entrySet().stream().allMatch(e ->
                e.getValue() == 1 && (required.contains(e.getKey()) || optional.contains(e.getKey()))), "bad batch " + cut);
            LogUtils.getLogger().info("Crushing House batch at {} {}", h.getTick(), cut);
            cut.remove(iron);
            cut.forEach((item, n) -> retained.merge(item, n, Integer::sum));
        }

        void caught() {
            var expected = new HashMap<>(retained);
            expected.put(iron, 1);
            h.assertTrue(hopper().isEmpty() && inFlight().isEmpty() && contents(catchBarrel()).equals(expected),
                "waiting for " + expected + " got " + contents(catchBarrel()));
        }

        void washing() {
            var depot = (DepotBlockEntity) level.getBlockEntity(wash.local(1, 1, 2));
            h.assertTrue(depot.getHeldItem().is(iron) && depot.getHeldItem().getCount() == 1, "waiting for one Iron Fines on Depot");
            LogUtils.getLogger().info("Iron Fines on wash Depot at {}", h.getTick());
        }

        void settled(Map<Item, Integer> output) {
            var depot = (DepotBlockEntity) level.getBlockEntity(wash.local(1, 1, 2));
            h.assertTrue(barrel(4).isEmpty() && WashOrderGameTests.idle(h, wash) && depot.getHeldItem().isEmpty()
                && contents(barrel(0)).equals(output),
                "wash output " + contents(barrel(0)) + " expected " + output);
        }

        void stopped() {
            caught();
            var from = pipe(13).port(ITEM, Direction.EAST);
            h.assertTrue(catchBarrel().getItem(0).is(Items.COBBLESTONE) && from.extract && from.extractFilter.items[0].is(iron)
                && !pipe(5).port(ITEM, Direction.SOUTH).insert, "wrong queue or port state");
            settled(Map.of());
            LogUtils.getLogger().info("Wash inlet off at {} {}", h.getTick(), contents(catchBarrel()));
        }

        void delivered(int grains) {
            settled(Map.of(grain, grains));
            h.assertTrue(hopper().isEmpty() && inFlight().isEmpty() && contents(catchBarrel()).equals(retained),
                "expected " + retained + " got " + contents(catchBarrel()));
            LogUtils.getLogger().info("Wash House delivered {} at {} retained {}", grains, h.getTick(), retained);
        }
    }
}
