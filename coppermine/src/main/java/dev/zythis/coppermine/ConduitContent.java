package dev.zythis.coppermine;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The conduit port screen and the packet that drops JEI samples into its filters. */
public final class ConduitContent {
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, "coppermine");
    public static final DeferredHolder<MenuType<?>, MenuType<ConduitMenu>> MENU = MENUS.register("copperline_conduit",
            () -> IMenuTypeExtension.create(ConduitMenu::new));

    private ConduitContent() {}

    static void register(IEventBus bus) {
        MENUS.register(bus);
        // Ghost v2 binds a drag to its open menu, arm, domain, rule and filter direction.
        bus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("2")
                .playToServer(ConduitGhostPayload.TYPE, ConduitGhostPayload.CODEC, ConduitGhostPayload::handle)
                .versioned("1")
                .playToClient(ConduitTransitPayload.TYPE, ConduitTransitPayload.CODEC, ConduitTransitPayload::handle));
    }
}
