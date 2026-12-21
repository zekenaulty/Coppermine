package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Stable item IDs and manufacturing recipes let a factory keep parts when its profile changes. */
final class IndustrialParts {
    private IndustrialParts() {}

    static void register(IEventBus bus) {
        var items = DeferredRegister.create(Registries.ITEM, "coppermine");
        for (var name : List.of("pressure_frame", "mill_bushing", "ceramic_seal", "thermal_regulator",
                "frame_bank", "regulator_bank")) {
            items.register(name, Part::new);
        }
        items.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.INGREDIENTS)
                items.getEntries().forEach(entry -> event.accept(entry.get()));
        });
    }

    private static final class Part extends Item {
        private Part() { super(new Item.Properties()); }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flags) {
            super.appendHoverText(stack, context, lines, flags);
            lines.add(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
        }
    }
}
