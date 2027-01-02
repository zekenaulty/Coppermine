package dev.zythis.coppermine;

import dev.zythis.coppermine.testmixin.PlayerListAccessor;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;

/** One attempt, including its deferred steps. Never infer the owner from a test name or a player's position. */
public final class TestResources {
    public interface Owner {
        void copperline$endAttempt();
    }

    private static final ThreadLocal<TestResources> CURRENT = new ThreadLocal<>();
    private final Deque<Runnable> cleanup = new ArrayDeque<>();

    public void tick(Runnable tick, GameTestInfo info) {
        var previous = CURRENT.get();
        CURRENT.set(this);
        boolean returned = false;
        try {
            tick.run();
            returned = true;
        } finally {
            if (previous == null) CURRENT.remove();
            else CURRENT.set(previous);
            // Keep the resources live through the test's own callbacks, including claim teardown.
            if (!returned || info.isDone()) close();
        }
    }

    public void finishOutsideTick() {
        if (CURRENT.get() != this) close();
    }

    /** Bind immediately after registration. The normal early release and the exit fallback share one action. */
    static Runnable listener(Object handler) {
        var scope = CURRENT.get();
        if (scope == null) throw new IllegalStateException("Listener outside GameTest tick");
        Runnable unregister = () -> NeoForge.EVENT_BUS.unregister(handler);
        scope.cleanup.push(unregister);
        return () -> {
            if (scope.cleanup.remove(unregister)) unregister.run();
        };
    }

    /** Called before vanilla looks up stats, then advancements, in the ServerPlayer constructor. */
    public static void constructing(PlayerList list, ServerPlayer player) {
        var scope = CURRENT.get();
        if (scope == null || player instanceof FakePlayer) return;
        var id = player.getUUID();
        var held = (PlayerListAccessor) list;
        boolean newStats = !held.copperline$stats().containsKey(id);
        boolean newAdvancements = !held.copperline$advancements().containsKey(id);
        scope.cleanup.push(() -> {
            if (list.getPlayer(id) != null) return;
            if (newStats) held.copperline$stats().remove(id, player.getStats());
            if (newAdvancements && held.copperline$advancements().remove(id, player.getAdvancements()))
                player.getAdvancements().stopListening();
        });
        scope.cleanup.push(() -> {
            if (list.getPlayer(id) == player || player.connection == null) return;
            var channel = player.connection.getConnection().channel();
            if (channel instanceof EmbeddedChannel embedded && embedded.isOpen())
                embedded.finishAndReleaseAll();
        });
        scope.cleanup.push(() -> {
            if (list.getPlayer(id) == player) return;
            var level = player.serverLevel();
            if (level.getPlayerByUUID(id) == player)
                level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
        });
    }

    private void close() {
        Throwable failure = null;
        while (!cleanup.isEmpty()) {
            try {
                cleanup.pop().run();
            } catch (RuntimeException | Error ex) {
                if (failure == null) failure = ex;
                else if (failure != ex) failure.addSuppressed(ex);
            }
        }
        if (failure instanceof Error error) throw error;
        if (failure instanceof RuntimeException problem) throw problem;
    }
}
