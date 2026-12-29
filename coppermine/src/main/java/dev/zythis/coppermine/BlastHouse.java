package dev.zythis.coppermine;

import com.simibubi.create.content.kinetics.waterwheel.WaterWheelBlockEntity;
import java.util.Collections;
import java.util.Set;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;

/** The blast line owns its safety interlock and stock preparation. Heat stays with the kiln. */
final class BlastHouse {
    private static final Set<String> GRAINS = Set.of("washed_iron_grain", "washed_gold_grain",
        "washed_copper_grain", "washed_zinc_grain", "washed_tin_grain");

    private BlastHouse() {}

    /** Check the registered IV/V socket even when a missing guard disables specialist work. */
    static boolean hold(ServerLevel level, WorkshopLot lot) {
        var kiln = lot.local(1, 3, 6);
        var wheel = lot.local(5, 2, 5);
        // Check both corners of each row before consulting Create's cached network/current.
        return !level.hasChunkAt(lot.local(0, 1, 2)) || !level.hasChunkAt(lot.local(5, 2, 2))
            || !level.hasChunkAt(lot.local(0, 1, 5)) || !level.hasChunkAt(wheel)
            || !ConduitRedstone.signalAreaLoaded(level, kiln) || level.hasNeighborSignal(kiln)
            || !(level.getBlockEntity(wheel) instanceof WaterWheelBlockEntity source)
            || !HydraulicCommission.waterDriven(source)
            || !WorkshopFanDrive.safe(level, lot, VillageBlueprint.BLAST_HOUSE);
    }

    /** Called only on a live Smeltery's drop. True reserves this transfer turn, including a
     * blocked pile. Never reach into a second stack, the player's intake or a paid furnace job. */
    static boolean pack(ServerLevel level, HopperBlockEntity hopper, IntegratedKilnEntity kiln) {
        var pos = kiln.getBlockPos();
        if (!level.hasChunkAt(pos) || level.getBlockEntity(pos) != kiln
                || level.getBlockEntity(pos.above()) != hopper || hopper.getLootTable() != null) return false;
        var state = hopper.getBlockState();
        if (!state.is(Blocks.HOPPER) || !state.getValue(HopperBlock.ENABLED)
                || state.getValue(HopperBlock.FACING) != Direction.DOWN) return false;
        for (int i = 0; i < hopper.getContainerSize(); i++) {
            var grain = hopper.getItem(i);
            if (grain.isEmpty()) continue;
            if (grain.getCount() < 9 || !grain.isComponentsPatchEmpty()) return false;
            var id = BuiltInRegistries.ITEM.getKey(grain.getItem());
            if (!id.getNamespace().equals("coppermine") || !GRAINS.contains(id.getPath())) return false;
            var pile = pile(level, grain, id.getPath() + "_pile");
            if (pile.isEmpty()) return false;
            int slot = IntegratedKilnEntity.baySlot(IntegratedKilnEntity.INTAKE, 0);
            if (!kiln.canPlaceItemThroughFace(slot, pile, Direction.UP)
                    || !WorkshopSpecialists.matchesSmelt(pile, kiln.cooked(pile))) return false;
            int made = Math.min(grain.getCount() / 9, kiln.space(IntegratedKilnEntity.INTAKE, pile));
            if (made > 0) {
                // Both stacks are native storage. Reserve exact room before notifying the kiln.
                var paid = pile.copyWithCount(made);
                grain.shrink(9 * made);
                kiln.deposit(IntegratedKilnEntity.INTAKE, paid);
                // This turn already used the drop. Do not let vanilla peel one grain off the next stack.
                if (!hopper.isOnCustomCooldown()) hopper.setCooldown(HopperBlockEntity.MOVE_ITEM_SPEED);
                hopper.setChanged();
            }
            return true;
        }
        return false;
    }

    /** A datapack may have removed or replaced the reversible packing recipe. */
    private static ItemStack pile(ServerLevel level, ItemStack grain, String name) {
        var holder = level.getRecipeManager().byKey(Copperline.id("packing/" + name)).orElse(null);
        if (holder == null || holder.value().getClass() != ShapedRecipe.class) return ItemStack.EMPTY;
        var recipe = (ShapedRecipe) holder.value();
        var grid = CraftingInput.of(3, 3, Collections.nCopies(9, grain.copyWithCount(1)));
        if (!recipe.matches(grid, level) || recipe.getRemainingItems(grid).stream().anyMatch(s -> !s.isEmpty()))
            return ItemStack.EMPTY;
        var result = recipe.assemble(grid, level.registryAccess());
        return result.getCount() == 1 && result.isComponentsPatchEmpty()
            && BuiltInRegistries.ITEM.getKey(result.getItem()).equals(Copperline.id(name)) ? result : ItemStack.EMPTY;
    }
}
