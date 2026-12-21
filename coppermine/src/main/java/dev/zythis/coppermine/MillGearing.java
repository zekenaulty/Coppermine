package dev.zythis.coppermine;

import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** A mined water mill carries its selected gear and, for sealed tiers, its direction. */
final class MillGearing {
    private static final DeferredRegister<DataComponentType<?>> TYPES=DeferredRegister.create(Registries.DATA_COMPONENT_TYPE,"coppermine");
    static final DeferredHolder<DataComponentType<?>,DataComponentType<Integer>> OUTPUT_RPM=TYPES.register("mill_output_rpm",
        ()->DataComponentType.<Integer>builder().persistent(Codec.intRange(4,256)).networkSynchronized(ByteBufCodecs.VAR_INT).build());
    static final DeferredHolder<DataComponentType<?>,DataComponentType<Boolean>> REVERSED=TYPES.register("mill_reversed",
        ()->DataComponentType.<Boolean>builder().persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL).build());
    static void register(IEventBus bus){TYPES.register(bus);}
}
