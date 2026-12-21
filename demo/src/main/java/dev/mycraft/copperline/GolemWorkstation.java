package dev.mycraft.copperline;

import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

/**
 * Shared workstation and material-repository contract between a Project Table and Mechanical Golems.
 * Tables and refineries expose their worker limits and retain leases for each attached worker.
 */
public interface GolemWorkstation {
    enum LeaseResult {
        ACQUIRED,
        OCCUPIED,
        INVALID
    }

    /** A paid finite order stays reserved even when only the station chunk is loaded.
     * paidOrder is zero for ordinary stock, or -1 for a legacy promise without an order ID. */
    record Lease(UUID workerId, BlockPos workerPos, String role, java.util.Map<net.minecraft.resources.ResourceLocation,Long> pending,
                 long paidOrder, long paidVersion) {
        public Lease(UUID workerId, BlockPos workerPos, String role, java.util.Map<net.minecraft.resources.ResourceLocation,Long> pending) {
            this(workerId,workerPos,role,pending,0,0);
        }
        public Lease(UUID workerId, BlockPos workerPos, String role) {
            this(workerId,workerPos,role,java.util.Map.of());
        }
    }

    BlockPos workstationPos();

    default ProjectTableEntity drawer(net.minecraft.world.level.Level level){
        if(this instanceof AdvancedRefineryEntity plant)return plant.table();
        if(this instanceof ProjectTableEntity table)return table;
        return ProjectTableEntity.at(level,workstationPos());
    }
    default AbstractMechanicalGolemEntity worker(net.minecraft.world.level.Level level,Lease lease){
        var table=drawer(level);
        if(table!=null&&table.docks()!=null)return table.docks().worker(lease.workerId());
        if(!level.isLoaded(lease.workerPos())||!(level.getBlockEntity(lease.workerPos()) instanceof AbstractMechanicalGolemEntity w))return null;
        return lease.workerId().equals(w.workerId())?w:null;
    }

    /** A live worker asks a heat-capable workshop to prepare missing inputs for one recipe batch.
     * Empty requirements cancel the request. Ordinary unheated tables do not implement cooking. */
    default boolean requestIngredientSmelting(UUID workerId,List<Ingredient> ingredients){return false;}

    default int maxActiveWorkers() {
        return 1;
    }

    LeaseResult acquireWorkerLease(UUID workerId, BlockPos workerPos, String role);

    void releaseWorkerLease(UUID workerId);

    boolean holdsWorkerLease(UUID workerId);

    List<Lease> activeWorkerLeases();

    /** Revision counter incremented whenever workstation contents change. */
    long supplyRevision();

    int countAvailableIngredient(Ingredient ingredient);

    int countAvailableFluidMilliBuckets(SizedFluidIngredient fluidIngredient, FluidStack internalBuffer);

    boolean hasSupplyIngredient(Ingredient ingredient);

    /** Atomically withdraws {@code count} items matching {@code filter} (including component checks). */
    ItemStack tryWithdrawMatching(Predicate<ItemStack> filter, int count);

    /**
     * Atomically withdraws {@code count} matching items from the supply drawer.
     * If the withdrawn item leaves a crafting remainder container, that container is returned to the supply drawer
     * within the same atomic transaction (or the entire withdrawal is aborted if no drawer group is free).
     */
    ItemStack tryConsumeSupplyIngredient(Ingredient ingredient, int count, boolean returnCraftingRemainder);

    /**
     * Atomically drains a fluid container in the supply drawer matching {@code fluidIngredient},
     * returning the emptied container to the supply drawer and returning the drained {@link FluidStack}.
     */
    FluidStack tryConsumeSupplyFluid(SizedFluidIngredient fluidIngredient);

    /**
     * Atomically deposits every non-empty stack in {@code outputs} into the supply drawer,
     * committing only if 100% of all stacks fit.
     */
    boolean tryDepositOutputsAtomically(List<ItemStack> outputs);
}
