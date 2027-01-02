package dev.zythis.coppermine;

import static dev.zythis.coppermine.PressingHouseJobs.face;
import static dev.zythis.coppermine.WashHouseJobs.item;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.*;

import com.simibubi.create.AllItems;
import dev.zythis.coppermine.WorkshopRoutes.Target;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Blocks;

/** Keep the water service face and ladder free. Both optional catches face up above their own conduit. */
final class WashTower {
    private WashTower() {}

    static void add(WorkshopPlan.Builder b, boolean firing) {
        var barrel = Blocks.BARREL.defaultBlockState();
        var pipe = SolarThermalContent.CONDUIT.get().defaultBlockState();
        b.part(1, 7, 6, barrel, "Bulk wash stock");
        b.part(1, 6, 6, pipe, "Feed the Chamber from above");
        b.part(1, 5, 6, FanModuleContent.WASHING_CHAMBER.get().defaultBlockState()
            .setValue(HORIZONTAL_FACING, Direction.NORTH), "Chamber facing door", "facing");
        b.part(0, 5, 6, WaterMillContent.ADVANCED_COMPACT.get().defaultBlockState()
            .setValue(HORIZONTAL_AXIS, Direction.Axis.X), "Mill axle across building", "axis");
        b.proof(1, 5, 6, "washing");
        b.part(1, 4, 6, pipe, "Separate washed metal from side products");
        b.part(1, 4, 5, barrel, "Bulk output below the Chamber face");
        b.part(1, 4, 7, pipe, "Rear catch outlet");
        b.part(2, 4, 6, pipe, "Side catch outlet");
        b.part(2, 4, 7, barrel, "Spare catch below the rear rack");
        b.part(2, 4, 5, barrel, "Spare catch below the side rack");
        if (firing) {
            b.part(2, 6, 6, pipe, "Return caught fines only on the rewash order");
            b.part(1, 3, 6, IntegrationContent.KILN.get().defaultBlockState(), "Integrated Kiln");
            b.part(2, 3, 6, pipe, "Supply charcoal from the right");
            b.part(2, 3, 5, barrel, "Charcoal barrel");
            b.part(1, 2, 6, FanModuleContent.THERMAL_EXCHANGER.get().defaultBlockState()
                .setValue(HORIZONTAL_FACING, Direction.NORTH), "Exchanger facing door · fill with lava", "facing");
            b.part(0, 2, 6, WaterMillContent.ADVANCED_COMPACT.get().defaultBlockState()
                .setValue(HORIZONTAL_AXIS, Direction.Axis.X), "Exchanger axle across building", "axis");
            b.proof(1, 3, 6, "smelting");
        }
        for (int y = 1; y <= 7; y++) {
            WorkshopArchitecture.place(b, -1, y, 7, Blocks.STONE_BRICKS, "Access pier");
            b.part(-1, y, 6, Blocks.LADDER.defaultBlockState().setValue(HORIZONTAL_FACING, Direction.NORTH),
                "Ladder on front of pier", "facing");
        }
    }

    /** The split needs an open side by the ladder. Give each optional catch a dry service approach. */
    static void access(WorkshopPlan.Builder b) {
        b.symbol(0, 4, 6, 'A', Blocks.AIR.defaultBlockState());
        b.symbol(3, 7, 6, 'A', Blocks.AIR.defaultBlockState());
        for (int y = 1; y <= 6; y++) {
            b.part(3, y, 6, Blocks.LADDER.defaultBlockState().setValue(HORIZONTAL_FACING, Direction.NORTH),
                "Climb the flue to reach the metal catch", "facing");
        }
        for (int r = -1; r <= 3; r++) b.symbol(r, 0, 8, 'b', Blocks.COBBLESTONE.defaultBlockState());
        for (int r = 2; r <= 3; r++) b.symbol(r, 0, 6, 'b', Blocks.COBBLESTONE.defaultBlockState());
        b.symbol(2, 0, 7, 'b', Blocks.COBBLESTONE.defaultBlockState());
    }

    static boolean upright(ServerLevel level, WorkshopLot lot, boolean rear) {
        var at = rear ? lot.local(1, 5, 7) : lot.local(2, 5, 6);
        if (!level.hasChunkAt(at)) return false;
        var state = level.getBlockState(at);
        return WorkshopStorage.barrel(state) && state.getValue(BarrelBlock.FACING) == Direction.UP;
    }

    static List<ItemStack> fired(WashHouseJobs.Order order) {
        if (order.dough()) return List.of();
        if (order.rewash()) return PressingHouseJobs.samples(item("tin_nugget"), Items.GOLD_NUGGET);
        var result = new ArrayList<>(order.piles()
            ? PressingHouseJobs.samples(Items.IRON_INGOT, Items.COPPER_INGOT, AllItems.ZINC_INGOT.get())
            : PressingHouseJobs.samples(Items.IRON_NUGGET, AllItems.COPPER_NUGGET.get(), AllItems.ZINC_NUGGET.get()));
        if (!order.mixed()) {
            result.add(new ItemStack(item(order.piles() ? "tin_ingot" : "tin_nugget")));
            result.add(new ItemStack(order.piles() ? Items.GOLD_INGOT : Items.GOLD_NUGGET));
        }
        return result;
    }

    static void targets(ServerLevel level, WorkshopLot lot, int stage, WashHouseJobs.Order order, List<Target> targets) {
        var back = lot.forward();
        var right = back.getClockWise();
        var front = back.getOpposite();
        var none = List.<ItemStack>of();
        var fire = stage == 5 && !order.dough();
        var coal = fire ? List.of(new ItemStack(Items.CHARCOAL)) : none;
        var metal = fire ? order.goods() : none;
        if (stage == 5) {
            targets.add(new Target("wash.fuel", lot.local(2, 3, 6), "Supply charcoal", "Kiln fuel",
                List.of(face(front, 7, coal, 0, none), face(right.getOpposite(), 0, none, 7, coal))));
        }
        // The Chamber reserves the five sortable products when either upright catch is present.
        // Gunpowder always needs the ordinary outlet, even with a complete sorting rack.
        boolean rear = stage == 5 && upright(level, lot, true);
        boolean side = stage == 5 && upright(level, lot, false);
        var spare = rear || side ? order.sides().stream().filter(s -> s.is(Items.GUNPOWDER)).toList() : order.sides();
        var tails = rear ? order.sides().stream().filter(s -> s.is(Items.FLINT) || s.is(Items.CLAY_BALL)).toList() : none;
        var fines = side ? order.sides().stream().filter(s -> s.is(Items.IRON_NUGGET)
            || s.is(item("tin_fines")) || s.is(item("gold_fines"))).toList() : none;
        targets.add(new Target("wash.tails", lot.local(1, 4, 7), "Rear catch and spare", "Flint and clay behind Chamber",
            List.of(face(Direction.UP, 0, none, 5, tails), face(right, 0, none, 5, spare))));
        targets.add(new Target("wash.metals", lot.local(2, 4, 6), "Side catch and spare", "Nuggets and fines by Chamber",
            List.of(face(Direction.UP, 0, none, 5, fines), face(front, 0, none, 5, spare))));
        var split = new ArrayList<WorkshopRoutes.Face>();
        split.add(face(Direction.UP, 5, order.discharge(), 0, none));
        var output = fired(order);
        split.add(face(front, 0, none, fire ? 6 : 5, fire ? output : order.goods()));
        if (stage == 5) {
            // Same neighbor, distinct machine faces. Park both rules for dough.
            split.add(face(Direction.DOWN, 0, none, 5, metal));
            split.add(new WorkshopRoutes.Face(Direction.DOWN, Direction.DOWN, 0,
                face(Direction.DOWN, 6, output, 0, none).settings()));
        }
        targets.add(new Target("wash.charge", lot.local(1, 4, 6), "Separate Chamber output",
            fire ? "Kiln → barrel below Chamber face" : "Bulk wet goods barrel", split));
        targets.add(new Target("wash.bulk", lot.local(1, 6, 6), "Feed top stock", "Chamber intake",
            List.of(stockFace(order), inletFace(order))));
        if (stage == 5) targets.add(new Target("wash.return", lot.local(2, 6, 6),
            order.rewash() ? "Return only Tin and Gold Fines" : "Park the return", "Chamber intake",
            List.of(face(Direction.DOWN, 4, order.rewash() ? order.feed() : none, 0, none))));
    }

    static WorkshopRoutes.Face stockFace(WashHouseJobs.Order order) {
        return face(Direction.UP, 4, order.rewash() ? List.of() : order.feed(), 0, List.of());
    }

    static WorkshopRoutes.Face inletFace(WashHouseJobs.Order order) {
        return face(Direction.DOWN, 0, List.of(), 4, order.feed());
    }

    record Outlet(ConduitPort pull, ConduitPort insert) {}

    static Outlet outletFaces(ServerLevel level, WorkshopLot lot, WashHouseJobs.Order order, String key) {
        var targets = new ArrayList<Target>();
        targets(level, lot, 5, order, targets);
        return new Outlet(up(targets, "wash.charge"), up(targets, key));
    }

    private static ConduitPort up(List<Target> targets, String key) {
        return targets.stream().filter(target -> target.key().equals(key)).findFirst().orElseThrow()
            .faces().stream().filter(f -> f.arm() == Direction.UP).findFirst().orElseThrow().settings();
    }
}
