package dev.mycraft.copperline;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;

/** Server-thread notifications after workshop state changes. Persistent work records own payment and delivery. */
public final class WorkshopActivityEvent extends Event {
    public enum Kind { READY, SUPPLY_REQUESTED, ASSIGNED, PREPARING, MATERIAL_READY, STARTED, COMPLETED, WAITING }
    private final ServerLevel level;
    private final BlockPos station, worker;
    private final UUID workerId;
    private final Kind kind;
    private final ItemStack target;
    private final ResourceLocation recipe;
    private final String detail;
    WorkshopActivityEvent(ServerLevel level, BlockPos station, AbstractMechanicalGolemEntity worker,
                          Kind kind, ItemStack target, ResourceLocation recipe, String detail) {
        this.level=level;this.station=station.immutable();this.worker=worker.getBlockPos().immutable();
        this.workerId=worker.workerId();this.kind=kind;this.target=target.copy();this.recipe=recipe;this.detail=detail;
    }
    public ServerLevel level(){return level;}
    public BlockPos station(){return station;}
    public BlockPos worker(){return worker;}
    public UUID workerId(){return workerId;}
    public Kind kind(){return kind;}
    public ItemStack target(){return target.copy();}
    /** Null when the worker is ready or has not selected a concrete recipe. */
    public ResourceLocation recipe(){return recipe;}
    public String detail(){return detail;}
    static void post(AbstractMechanicalGolemEntity worker, BlockPos station, Kind kind,
                     ItemStack target, ResourceLocation recipe, String detail) {
        if(!worker.beltMounted()&&station!=null && worker.getLevel() instanceof ServerLevel level)
            NeoForge.EVENT_BUS.post(new WorkshopActivityEvent(level,station,worker,kind,target,recipe,detail));
    }
}
