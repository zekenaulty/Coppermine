package dev.mycraft.copperline.worldedit;

import dev.mycraft.copperline.worldedit.common.WorldEditItems;
import dev.mycraft.copperline.worldedit.common.network.WorldEditNetwork;
import dev.mycraft.copperline.worldedit.server.WorldEditServerEvents;
import dev.mycraft.copperline.worldedit.server.command.WorldEditCommandArguments;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;

/** In-game building and template authoring: selections, region edits, clipboards, shapes and structure templates. */
public final class WorldEdit {
    private WorldEdit() {
    }

    public static void register(IEventBus modBus) {
        WorldEditItems.register(modBus);
        WorldEditCommandArguments.register(modBus);
        modBus.addListener(WorldEditNetwork::onRegisterPayloads);
        WorldEditServerEvents.register(NeoForge.EVENT_BUS);
    }
}
