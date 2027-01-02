package dev.zythis.coppermine.testmixin;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.players.PlayerList;
import net.minecraft.stats.ServerStatsCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PlayerList.class)
public interface PlayerListAccessor {
    @Accessor("advancements") Map<UUID, PlayerAdvancements> copperline$advancements();
    @Accessor("stats") Map<UUID, ServerStatsCounter> copperline$stats();
}
