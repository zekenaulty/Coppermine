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
    static final List<String> NAMES = List.of("pressure_frame", "mill_bushing", "ceramic_seal", "thermal_regulator",
            "frame_bank", "regulator_bank");

    private IndustrialParts() {}

    static void register(IEventBus bus) {
        var items = DeferredRegister.create(Registries.ITEM, "coppermine");
        for (var name : NAMES) {
            items.register(name, () -> new Part(name));
        }
        items.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.INGREDIENTS)
                items.getEntries().forEach(entry -> event.accept(entry.get()));
        });
    }

    static boolean usedInMachines(String name, IndustrialProfile profile) {
        if (profile == IndustrialProfile.EXTREME) return true;
        if (profile != IndustrialProfile.EXPERT) return false;
        return !name.equals("frame_bank") && !name.equals("regulator_bank");
    }

    static String sharedFallback(String name) {
        return switch (name) {
            case "pressure_frame" -> "Expert and Extreme • Structural frame for machines and banks; saw one into eight mill bushings.";
            case "mill_bushing" -> "Fit one per gear stage on Expert or two on Extreme; also fits Mechanical Crafters and Extreme pumps.";
            case "ceramic_seal" -> "Expert and Extreme • Basin-pressed from quartz chips and clay dust for pumps, fluid lines and regulators.";
            case "thermal_regulator" -> "Expert and Extreme • Controls heat and fluid flow in solar, kiln, washing and steam assemblies.";
            case "frame_bank" -> "Extreme • Four pressure frames and two ceramic seals support a heavy assembly.";
            case "regulator_bank" -> "Extreme • Four thermal regulators share a pair of pressure frames.";
            default -> throw new IllegalArgumentException("Unknown industrial part " + name);
        };
    }

    static String modeFallback(String name, IndustrialProfile profile) {
        String id = profile.id();
        return switch (name) {
            case "pressure_frame" -> switch (profile) {
                case EASY, NORMAL -> "Active mode: " + id + " • Not required by machines; craftable into bushings and banks.";
                case EXPERT -> "Active mode: expert • Used in conduits, solar gear, kilns, crushers, Works, engines and bushings.";
                case EXTREME -> "Active mode: extreme • Sawn into bushings, used in Mechanical Crafters and built into banks.";
            };
            case "mill_bushing" -> switch (profile) {
                case EASY, NORMAL -> "Active mode: " + id + " • Craftable for stock; machine recipes use it on expert and extreme.";
                case EXPERT -> "Active mode: expert • 1 per gear stage or gearbox upgrade and 2 per Mechanical Crafter batch.";
                case EXTREME -> "Active mode: extreme • 2 per gear stage, gearbox upgrade, Mechanical Crafter batch or Mechanical Pump.";
            };
            case "ceramic_seal" -> switch (profile) {
                case EASY, NORMAL -> "Active mode: " + id + " • Not required by machines; craftable into regulators and frame banks.";
                case EXPERT -> "Active mode: expert • Seals Mechanical Pumps, conduits, washers, Steam Engines and regulators.";
                case EXTREME -> "Active mode: extreme • Seals Mechanical Pumps and builds Thermal Regulators and frame banks.";
            };
            case "thermal_regulator" -> switch (profile) {
                case EASY, NORMAL -> "Active mode: " + id + " • Not required by machines; craftable into regulator banks for stock.";
                case EXPERT -> "Active mode: expert • Used in solar panels, heat receivers, Integrated Kilns and Thermal Exchangers.";
                case EXTREME -> "Active mode: extreme • Used in conduits, solar gear, washers, Steam Engines and regulator banks.";
            };
            case "frame_bank" -> switch (profile) {
                case EASY, NORMAL, EXPERT -> "Active mode: " + id + " • Craftable for stock; machine recipes use this bank only on extreme.";
                case EXTREME -> "Active mode: extreme • Used in conduits, solar gear, kilns, exchangers, crushers, Works and engines.";
            };
            case "regulator_bank" -> switch (profile) {
                case EASY, NORMAL, EXPERT -> "Active mode: " + id + " • Craftable for stock; machine recipes use this bank only on extreme.";
                case EXTREME -> "Active mode: extreme • Used in Integrated Kilns, Thermal Exchangers and Refinery Works.";
            };
            default -> throw new IllegalArgumentException("Unknown industrial part " + name);
        };
    }

    /** How to load a basin so an unfiltered press makes seals (#399). JEI shows the same line. */
    static final String SEAL_LOADING_KEY = "item.coppermine.ceramic_seal.loading";
    static final String SEAL_LOADING = "Load 2 quartz chips per clay dust before cranking. Filter for Ceramic Seals when quantities "
            + "are uneven or feeding a running press.";

    static List<Component> hoverLines(String name, IndustrialProfile active) {
        String base = "item.coppermine." + name;
        var statusStyle = usedInMachines(name, active) ? ChatFormatting.AQUA : ChatFormatting.DARK_GRAY;
        var lines = new java.util.ArrayList<Component>(List.of(
                Component.translatableWithFallback(base + ".tooltip", sharedFallback(name)).withStyle(ChatFormatting.GRAY),
                Component.translatableWithFallback(base + ".mode." + active.id(), modeFallback(name, active)).withStyle(statusStyle)));
        if (name.equals("ceramic_seal"))
            lines.add(Component.translatableWithFallback(SEAL_LOADING_KEY, SEAL_LOADING).withStyle(ChatFormatting.GRAY));
        return List.copyOf(lines);
    }

    private static final class Part extends Item {
        private final String partName;
        private Part(String partName) {
            super(new Item.Properties());
            this.partName = partName;
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flags) {
            super.appendHoverText(stack, context, lines, flags);
            lines.addAll(hoverLines(partName, IndustrialProfile.client()));
        }
    }
}
