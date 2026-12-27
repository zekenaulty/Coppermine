package dev.zythis.coppermine;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.properties.ChestType;

import static dev.zythis.coppermine.ConduitHardware.Key;
import static dev.zythis.coppermine.ConduitHardwareEdit.*;

/** Authorization and source checks for a station survey and its order. */
final class StationUpgrades {
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    private StationUpgrades() {}

    static boolean allowed(ServerPlayer actor, ProjectTableMenu menu) {
        return menu.canExplore(actor) && actor.inventoryMenu.getCarried().isEmpty()
                && ConduitWorldAccess.permitted(actor, menu.pos());
    }

    private static boolean visible(ServerPlayer actor, BlockPos position, Predicate<BlockPos> tracked) {
        return StationExplorer.access(actor.serverLevel(), position, tracked, p -> Copperline.canUse(actor, p, HAND))
                == StationExplorer.Stop.COMPLETE && ConduitWorldAccess.permitted(actor, position);
    }

    static LinkedHashSet<Key> keys(CopperlineConduitEntity conduit, Direction arm, boolean linked,
                                   List<ConduitHardware.Installation> paid) {
        // At most 33 keys per arm, even when more than 24 routes exist or several use one color.
        var keys = new LinkedHashSet<Key>();
        for (var installed : paid)
            if (installed.key().arm() == arm) keys.add(installed.key());
        if (linked) {
            for (var domain : List.of(ConduitDomain.ITEM, ConduitDomain.FLUID, ConduitDomain.ENERGY))
                for (var port : conduit.routes(domain, arm))
                    if (port.extract) keys.add(new Key(arm, domain,
                            domain == ConduitDomain.ENERGY ? -1 : port.extractChannel));
        }
        return keys;
    }

    // Double chests may extend past the tracked edge. Never ask a handler for the
    // partner's inventory to determine eligibility. Only the shared operation resolves it.
    static boolean current(ServerPlayer player, CopperlineConduitEntity pipe, Key key, Source pin,
                           Predicate<BlockPos> tracked) {
        return pin != null && visible(player, pin.near(), tracked)
                && (pin.other() == null || visible(player, pin.other(), tracked))
                && pin.current(player, pipe, key);
    }

    static Source pin(ServerPlayer player, CopperlineConduitEntity pipe, Key key, boolean linked,
                      Predicate<BlockPos> tracked) {
        var near = pipe.getBlockPos().relative(key.arm());
        if (!linked || !visible(player, near, tracked)) return null;
        // The shared lookup checks world permissions. Keep even the partner's identity
        // outside that lookup until the station viewer can track it.
        var state = player.serverLevel().getBlockState(near);
        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
                && !visible(player, near.relative(ChestBlock.getConnectedDirection(state)), tracked)) return null;
        var pin = source(player, pipe, key);
        return current(player, pipe, key, pin, tracked) ? pin : null;
    }

    static Reading read(ServerPlayer player, CopperlineConduitEntity pipe, Key key, Source pin,
                        Predicate<BlockPos> tracked) {
        // A null pin still exposes the conduit's own configuration and installed count.
        var reading = inspect(player, pipe, key, pin);
        if (pin != null && !current(player, pipe, key, pin, tracked)) return null;
        return reading;
    }
}
