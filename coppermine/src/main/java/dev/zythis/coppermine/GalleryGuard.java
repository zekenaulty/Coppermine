package dev.zythis.coppermine;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.PistonEvent;

/** Protection is dimension-wide, including unleased cells and visitors awaiting login recovery. */
@EventBusSubscriber(modid = "coppermine")
final class GalleryGuard {
    private GalleryGuard() {}

    private static boolean gallery(LevelAccessor level) {
        return level instanceof Level l && l.dimension() == FoldGallery.DIMENSION;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void travel(EntityTravelToDimensionEvent event) {
        if ((event.getDimension() == FoldGallery.DIMENSION || gallery(event.getEntity().level()))
                && (!(event.getEntity() instanceof ServerPlayer p) || !FoldGallery.crossing(p))) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void entity(EntityJoinLevelEvent event) {
        if (gallery(event.getLevel()) && !event.getLevel().isClientSide()
                && (!(event.getEntity() instanceof ServerPlayer) || event.getEntity() instanceof FakePlayer))
            event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void damage(LivingIncomingDamageEvent event) {
        if (gallery(event.getEntity().level())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void death(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && FoldGallery.inside(p)) {
            event.setCanceled(true);
            p.setHealth(Math.max(1, p.getHealth()));
            FoldGallery.leave(p);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void command(CommandEvent event) {
        var parsed = event.getParseResults();
        if (parsed.getContext().getSource().getEntity() instanceof ServerPlayer p && FoldGallery.inside(p)
                && !parsed.getReader().getString().strip().equals("coppermine unfold")) event.setCanceled(true);
    }

    @SubscribeEvent static void spawn(PlayerSetSpawnEvent e) {
        if (e.getSpawnLevel() == FoldGallery.DIMENSION) e.setCanceled(true);
    }
    @SubscribeEvent static void mine(BlockEvent.BreakEvent e) { if (gallery(e.getLevel())) e.setCanceled(true); }
    @SubscribeEvent static void build(BlockEvent.EntityPlaceEvent e) { if (gallery(e.getLevel())) e.setCanceled(true); }
    @SubscribeEvent static void fluid(BlockEvent.FluidPlaceBlockEvent e) { if (gallery(e.getLevel())) e.setCanceled(true); }
    @SubscribeEvent static void piston(PistonEvent.Pre e) { if (gallery(e.getLevel())) e.setCanceled(true); }
    @SubscribeEvent static void blast(ExplosionEvent.Start e) { if (gallery(e.getLevel())) e.setCanceled(true); }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void click(PlayerInteractEvent.RightClickBlock e) { if (gallery(e.getLevel())) e.setCanceled(true); }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void use(PlayerInteractEvent.RightClickItem e) { if (gallery(e.getLevel())) e.setCanceled(true); }
}
