package dev.zythis.coppermine;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The Builder's Wand and what each wand remembers (#222). */
public final class BuildersWandContent {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "coppermine");
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, "coppermine");

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BuildersWand.Selection>> SELECTION =
        COMPONENTS.register("wand_block", () -> DataComponentType.<BuildersWand.Selection>builder()
            .persistent(BuildersWand.Selection.CODEC).networkSynchronized(BuildersWand.Selection.STREAM_CODEC).build());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BuildersWand.Mode>> MODE =
        COMPONENTS.register("wand_mode", () -> DataComponentType.<BuildersWand.Mode>builder()
            .persistent(BuildersWand.Mode.CODEC).networkSynchronized(BuildersWand.Mode.STREAM_CODEC).build());
    /** How many blocks this wand has placed for a survival builder: its grade grows from this (#222). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> WORK =
        COMPONENTS.register("wand_work", () -> DataComponentType.<Integer>builder()
            .persistent(ExtraCodecs.NON_NEGATIVE_INT).networkSynchronized(ByteBufCodecs.VAR_INT).build());

    public static final DeferredHolder<Item, BuildersWand> WAND = ITEMS.register("builders_wand", () -> new BuildersWand(new Item.Properties()));

    private BuildersWandContent() {}

    static void register(IEventBus bus) {
        ITEMS.register(bus);
        COMPONENTS.register(bus);
        bus.addListener(BuildersWandContent::creativeTab);
    }

    private static void creativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) event.accept(WAND.get());
    }
}
