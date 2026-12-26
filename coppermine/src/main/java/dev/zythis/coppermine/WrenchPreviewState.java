package dev.zythis.coppermine;

import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** One local aim, one outstanding request. All times use the same monotonic millisecond clock. */
public final class WrenchPreviewState {
    public enum Access { UNKNOWN, ALLOWED, DENIED }
    static final int INTERVAL_MS = 250, LIFETIME_MS = 650;

    // Include object identity for same-dimension reconnects and tools without an assigned ID.
    // Snapshot mutable values too: a mode change can edit the very same stack.
    public record Target(Level level, Player player, ItemStack stack, int slot, UUID tool, OmniTool.Mode mode,
                         boolean ctrl, boolean engineering, int damage, BlockPos pos, BlockState state,
                         WrenchTurn.Basis basis, WrenchTurn.Region region, BlockState result) {
        public static Target capture(Player player, BlockPos pos, WrenchTurn.Basis basis, WrenchTurn.Region region,
                                     BlockState result) {
            var stack = player.getMainHandItem();
            return new Target(player.level(), player, stack, player.getInventory().selected, OmniTool.id(stack),
                OmniTool.mode(stack), OmniWrench.ctrlDown(player), OmniTool.has(stack, OmniTool.Function.ENGINEERING),
                stack.getDamageValue(), pos, player.level().getBlockState(pos), basis, region, result);
        }
    }

    private Target current;
    private long serial, sentAt, expiresAt;
    private boolean pending;
    private Access access = Access.UNKNOWN;

    public void clear() {
        current = null;
        access = Access.UNKNOWN;
        pending = false;
        // Keep both the request counter and rate limit across every invalidation, including A -> B -> A.
    }

    /** Called during rendering as well as ticking. Never sends a packet. */
    public Access observe(Target target, long now) {
        if (!Objects.equals(current, target)) {
            clear();
            current = target;
        }
        if (now >= expiresAt) access = Access.UNKNOWN;
        return access;
    }

    public WrenchPermission.Ask poll(Target target, long now) {
        observe(target, now);
        if (target == null || serial != 0 && now - sentAt < (pending ? LIFETIME_MS : INTERVAL_MS)) return null;
        pending = true;
        sentAt = now;
        return new WrenchPermission.Ask(++serial, target.level.dimension().location(), target.pos,
            target.basis.normal(), target.slot, target.tool, target.mode, target.ctrl);
    }

    public void receive(WrenchPermission.Reply reply, long now) {
        if (!pending || reply.serial() != serial) return;
        pending = false;
        expiresAt = sentAt + LIFETIME_MS;
        access = now >= expiresAt ? Access.UNKNOWN : reply.allowed() ? Access.ALLOWED : Access.DENIED;
    }
}
