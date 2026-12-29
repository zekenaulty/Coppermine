package dev.zythis.coppermine;

import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Detached saved data permits conflicting historical plots without claiming any live test land. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class MillClaimGameTests {
    private static CompoundTag mill(WorkshopLot lot, UUID id, UUID builder, String village) {
        var record = new CompoundTag();
        record.putUUID("BuildingId", id);
        record.putUUID("Builder", builder);
        record.putString("Village", village);
        record.putString("Family", VillageBlueprint.MILL_HOUSE.name());
        record.putLong("Ground", lot.ground().asLong());
        record.putString("Facing", lot.forward().getName());
        record.putLong("Drive", lot.drive(VillageBlueprint.MILL_HOUSE).asLong());
        var box = lot.bounds();
        record.putLong("Min", BlockPos.asLong(box.minX(), box.minY(), box.minZ()));
        record.putLong("Max", BlockPos.asLong(box.maxX(), box.maxY(), box.maxZ()));
        return record;
    }

    @GameTest(template = "test_room", batch = "mill_upgrade")
    public static void aMillConversionCannotExemptTheAdjacentWorkshopOrChooseAnAmbiguousDrive(GameTestHelper h) {
        var registry = VillageCommissions.Villages.load(new CompoundTag(), h.getLevel().registryAccess());
        var lot = WorkshopLot.of(VillageBlueprint.MILL_HOUSE, new BlockPos(26, 61, -4), Direction.EAST);
        var neighbor = WorkshopLot.of(VillageBlueprint.MILL_HOUSE, lot.local(9, 0, 0), lot.forward());
        var builder = UUID.randomUUID();
        var id = UUID.randomUUID();
        var other = UUID.randomUUID();
        registry.establish(id, mill(lot, id, builder, ""));
        registry.establish(other, mill(neighbor, other, builder, ""));
        var stone = lot.local(1, 2, 2);
        var edge = Set.of(lot.local(6, 15, 8).asLong());
        h.assertTrue(registry.millAt(stone) == registry.workshop(id) && registry.millAt(stone.below()).isEmpty(),
            "the mill was not identified by its exact drive");
        h.assertTrue(registry.overlaps(edge) && !registry.overlapsOther(edge, id, lot)
            && registry.overlapsOther(Set.of(lot.local(7, 15, 8).asLong()), id, lot),
            "the upgrade changed normal reservations or claimed the neighbor's first column");
        var twin = UUID.randomUUID();
        registry.establish(twin, mill(lot, twin, builder, ""));
        h.assertTrue(registry.millAt(stone).isEmpty() && registry.overlapsOther(edge, id, lot),
            "duplicate mills were ambiguous but the upgrade selected one");
        registry.workshop(twin).putString("Family", VillageBlueprint.PRESS_HOUSE.name());
        h.assertTrue(registry.millAt(stone) == registry.workshop(id) && registry.overlapsOther(edge, id, lot),
            "a different workshop was selected as a mill or lost its claim");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "mill_upgrade")
    public static void onlyTheOriginalPaidMillFootprintCanBeReusedAfterABellMerge(GameTestHelper h) {
        var id = UUID.randomUUID();
        var builder = UUID.randomUUID();
        var village = UUID.randomUUID().toString();
        var former = UUID.randomUUID().toString();
        var plan = VillageBlueprint.MILL_HOUSE;
        var lot = WorkshopLot.of(plan, new BlockPos(-6, 81, 11), Direction.NORTH);
        var data = new CompoundTag();
        Copperline.child(Copperline.child(data, "Villages"), village).putLong("Center", lot.ground().asLong());
        var registry = VillageCommissions.Villages.load(data, h.getLevel().registryAccess());
        registry.establish(id, mill(lot, id, builder, village));
        var town = registry.site(village);
        var plots = Copperline.child(town, "Plots");
        String key = builder + "/" + plan.name();
        String old = former + "/" + key;
        long[] cells = plan.cells(lot.ground().above(), lot.forward()).stream().mapToLong(c -> c.pos().asLong()).toArray();
        var probe = Set.of(cells[0], lot.local(-2, 15, 8).asLong());
        plots.putLongArray(key, cells);
        h.assertTrue(!registry.overlapsOther(probe, id, lot), "the original paid plot blocked a legacy mill");
        registry.workshop(id).putBoolean("Commissioned", false);
        h.assertTrue(registry.overlapsOther(probe, id, lot), "a personal copy borrowed a paid plot");
        registry.workshop(id).putBoolean("Commissioned", true);
        plots.remove(key);
        plots.putLongArray(old, cells);
        h.assertTrue(registry.overlapsOther(probe, id, lot), "an unknown bell prefix was trusted");
        Copperline.child(town, "FormerBells").putBoolean(former, true);
        var saved = VillageCommissions.Villages.load(registry.save(new CompoundTag(), h.getLevel().registryAccess()),
            h.getLevel().registryAccess());
        h.assertTrue(!saved.overlapsOther(probe, id, lot), "a merged bell lost the original inspection");
        plots = saved.site(village).getCompound("Plots");
        plots.putLongArray(key, cells);
        h.assertTrue(saved.overlapsOther(probe, id, lot), "two paid plots shared one exception");
        plots.putLongArray(key, new long[] {lot.local(-2, 15, 8).asLong()});
        h.assertTrue(saved.overlapsOther(probe, id, lot), "extra land under the builder's name was exempt");
        plots.remove(key);
        plots.putLongArray(old, new long[] {cells[0]});
        h.assertTrue(saved.overlapsOther(probe, id, lot), "a partial inspection was enough to ignore a claim");
        h.succeed();
    }
}
