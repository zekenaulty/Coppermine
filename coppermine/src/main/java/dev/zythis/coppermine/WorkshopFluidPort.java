package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Cached pipe handles cannot mutate a packed or unloaded workshop's former reservoir. */
final class WorkshopFluidPort implements IFluidHandler {
    private final BlockEntity owner;private final IFluidHandler tank;
    WorkshopFluidPort(BlockEntity owner,IFluidHandler tank){this.owner=owner;this.tank=tank;}
    private boolean live(){var l=owner.getLevel();return !owner.isRemoved()&&l!=null&&l.hasChunkAt(owner.getBlockPos())&&l.getBlockEntity(owner.getBlockPos())==owner;}

    /** Only expanded pools can compact multiple type entries on drain. Fixed tanks need no snapshot. */
    List<FluidStack> compactingOffers() {
        if (tank instanceof RefineryFluidPool pool && live() && pool.expanded() && pool.usedDistinctTypes() > 1)
            return pool.storedFluids();
        return List.of();
    }

    public int getTanks(){return live()?tank.getTanks():0;}
    public FluidStack getFluidInTank(int i){return live()&&i>=0&&i<tank.getTanks()?tank.getFluidInTank(i).copy():FluidStack.EMPTY;}
    public int getTankCapacity(int i){return live()&&i>=0&&i<tank.getTanks()?tank.getTankCapacity(i):0;}
    public boolean isFluidValid(int i,FluidStack f){return live()&&i>=0&&i<tank.getTanks()&&tank.isFluidValid(i,f);}
    public int fill(FluidStack f,FluidAction a){return live()?tank.fill(f,a):0;}
    public FluidStack drain(FluidStack f,FluidAction a){return live()?tank.drain(f,a):FluidStack.EMPTY;}
    public FluidStack drain(int n,FluidAction a){return live()?tank.drain(n,a):FluidStack.EMPTY;}
}
