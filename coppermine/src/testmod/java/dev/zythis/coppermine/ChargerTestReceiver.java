package dev.zythis.coppermine;

import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.ComponentEnergyStorage;
import net.neoforged.neoforge.registries.RegisterEvent;

/** A component-backed tool in the test mod only. The shipping pack has no third-party FE tools. */
@EventBusSubscriber(modid = "coppermine", bus = EventBusSubscriber.Bus.MOD)
public final class ChargerTestReceiver {
    static final DataComponentType<Integer> CHARGE = DataComponentType.<Integer>builder()
            .persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT).build();
    private static Item tool;
    static ItemStack external;

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(Registries.DATA_COMPONENT_TYPE, Copperline.id("qa_charge"), () -> CHARGE);
        event.register(Registries.ITEM, Copperline.id("qa_receiver"), () -> tool = new Item(new Item.Properties().stacksTo(1)));
    }

    static ItemStack tool(int mode, int charge) {
        var stack = ProjectTableGameTests.marked(tool, "Inspection lamp", 1);
        if (mode != 0) stack.set(DataComponents.REPAIR_COST, mode);
        stack.set(CHARGE, charge);
        return stack;
    }

    @SubscribeEvent
    public static void capabilities(RegisterCapabilitiesEvent event) {
        external = new ItemStack(tool);
        event.registerItem(Capabilities.EnergyStorage.ITEM, (stack, context) -> switch (stack.getOrDefault(DataComponents.REPAIR_COST, 0)) {
            case 1 -> new ComponentEnergyStorage(external, CHARGE, 1000, 19, 0);
            case 2 -> new ComponentEnergyStorage(stack, CHARGE, 1000, 19, 0) {
                @Override public int receiveEnergy(int amount, boolean simulate) {
                    throw new AssertionError("charger invoked an unverified receiver");
                }
            };
            case 3 -> new ComponentEnergyStorage(stack, DataComponents.DAMAGE, 1000, 19, 0);
            default -> new ComponentEnergyStorage(stack, CHARGE, 1000, 19, 0);
        }, tool);
    }
}
