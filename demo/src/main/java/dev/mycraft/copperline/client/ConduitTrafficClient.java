package dev.mycraft.copperline.client;

import com.mojang.math.Axis;
import dev.mycraft.copperline.ConduitTransitPayload;
import dev.mycraft.copperline.CopperlineConduitEntity;
import dev.mycraft.copperline.CopperlineConduitBlock;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Small, short-lived pictures of committed item moves; they own no items and never tick a conduit. */
@EventBusSubscriber(modid = "mycraft", value = Dist.CLIENT)
public final class ConduitTrafficClient {
    private static final int MAX_TRACES = 64, MAX_TICKS = 160;
    private static final double RANGE_SQUARED = 64 * 64;
    private static final ArrayDeque<Trace> TRACES = new ArrayDeque<>();
    private static ClientLevel activeLevel;

    private ConduitTrafficClient() {}

    /** The payload deliberately contains only the item type, never its inventory or other large components. */
    public static void accept(ConduitTransitPayload payload) {
        var level = syncLevel();
        if (level == null || !level.dimension().location().equals(payload.dimension())) return;
        var item = new ItemStack(payload.item());
        if (item.isEmpty()) return;
        var route = payload.route(); // The payload constructor has already bounded and frozen this list.
        while (TRACES.size() >= MAX_TRACES) TRACES.removeFirst();
        TRACES.addLast(new Trace(item, route, payload.entry(), payload.exit(), level.getGameTime(),
                Mth.clamp(route.size() * 4, 10, MAX_TICKS)));
    }

    private static ClientLevel syncLevel() {
        var level = Minecraft.getInstance().level;
        if (level != activeLevel) {
            TRACES.clear();
            activeLevel = level;
        }
        return level;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var level = syncLevel();
        if (level == null || TRACES.isEmpty()) return;
        long now = level.getGameTime();
        TRACES.removeIf(trace -> {
            long age = now - trace.started();
            if (age < 0 || age >= trace.duration() || trace.broken(level, age)) return true;
            // Long routes can cross multiple blocks per tick. Visit only this tick's span.
            int count = trace.route().size();
            int first = (int) (age * count / trace.duration());
            int end = Mth.ceil((age + 1) * (double) count / trace.duration());
            for (int i = first; i < end; i++) {
                var pos = trace.route().get(i);
                if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof CopperlineConduitEntity conduit)
                    conduit.turnItemGears(now);
            }
            return false;
        });
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        TRACES.clear();
        activeLevel = null;
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        // Draw committed cargo before block entities. The junction's translucent
        // shell writes depth, so drawing an item after that pass hides it inside
        // the sphere. Opaque housings, socket rims and gears still occlude it.
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || TRACES.isEmpty()) return;
        var level = syncLevel();
        if (level == null || TRACES.isEmpty()) return;
        var mc = Minecraft.getInstance();
        var camera = event.getCamera().getPosition();
        // Adding the partial tick as a float would quantize motion on a long-running server.
        double now = (double) level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var pose = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        // End only batches written here, leaving unrelated render types to their normal owner.
        var touched = new HashSet<RenderType>();
        MultiBufferSource samples = type -> {
            touched.add(type);
            return buffers.getBuffer(type);
        };
        var items = mc.getItemRenderer();

        for (var iterator = TRACES.iterator(); iterator.hasNext();) {
            var trace = iterator.next();
            double age = now - trace.started();
            if (age < 0 || age >= trace.duration()) continue;
            if (trace.broken(level, age)) {
                iterator.remove();
                continue;
            }
            var point = trace.point(age);
            if (point.distanceToSqr(camera) > RANGE_SQUARED) continue;
            float scale = trace.item().getItem() instanceof BlockItem ? .40f : .20f;
            var pos = BlockPos.containing(point);
            if (!transparent(level, pos)
                    || !event.getFrustum().isVisible(new AABB(point, point).inflate(scale))) continue;
            var model = items.getModel(trace.item(), level, null, 0);
            pose.pushPose();
            // Keep the sub-block offset precise at distant team plots before converting to matrix floats.
            pose.translate(point.x - camera.x, point.y - camera.y, point.z - camera.z);
            // A flat ore/nugget icon stays readable from any direction. Block items keep their volume.
            if (model.isGui3d()) {
                pose.mulPose(Axis.YP.rotationDegrees(35));
                pose.mulPose(Axis.XP.rotationDegrees(15));
            } else pose.mulPose(event.getCamera().rotation());
            // Large machine items rely on their native display transform to fit inside a normal item space.
            pose.scale(scale, scale, scale);
            items.render(trace.item(), ItemDisplayContext.FIXED, false, pose, samples,
                    LevelRenderer.getLightColor(level, pos), OverlayTexture.NO_OVERLAY, model);
            pose.popPose();
        }
        for (var type : touched) buffers.endBatch(type);
    }

    private static boolean transparent(ClientLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return false;
        var state = level.getBlockState(pos);
        // A Cover Tool cover hides the segment, so it draws no pictures however its casing is set.
        return state.getBlock() instanceof CopperlineConduitBlock && state.getValue(CopperlineConduitBlock.TRANSPARENT)
                && dev.mycraft.copperline.ConduitFacade.at(level, pos) == null;
    }

    /** One icon follows the actual route; a stack transfer is not expanded into one render per item. */
    private record Trace(ItemStack item, List<BlockPos> route, Direction entry, Direction exit,
                         long started, int duration) {
        /** Check only the current edge, never walk the route or fetch an unloaded client chunk. */
        private boolean broken(ClientLevel level, double age) {
            double distance = Mth.clamp(age / duration, 0, 1) * route.size();
            if (distance < .5) return closed(level, route.getFirst(), entry);
            if (distance >= route.size() - .5) return closed(level, route.getLast(), exit);
            int index = (int) (distance - .5);
            var from = route.get(index);
            var to = route.get(index + 1);
            var side = Direction.fromDelta(to.getX() - from.getX(), to.getY() - from.getY(), to.getZ() - from.getZ());
            return closed(level, from, side) || closed(level, to, side.getOpposite());
        }

        private static boolean closed(ClientLevel level, BlockPos pos, Direction side) {
            if (!level.hasChunkAt(pos)) return false; // An unknown chunk is not evidence of a broken connection.
            var state = level.getBlockState(pos);
            return !(state.getBlock() instanceof CopperlineConduitBlock) || !CopperlineConduitBlock.connected(state, side);
        }

        private Vec3 point(double age) {
            // Each conduit contributes a block of travel: half a block at either endpoint, full links between centers.
            double distance = Mth.clamp(age / duration, 0, 1) * route.size();
            if (distance < .5) return Vec3.atCenterOf(route.getFirst()).add(
                    entry.getStepX() * (.5 - distance), entry.getStepY() * (.5 - distance), entry.getStepZ() * (.5 - distance));
            if (distance >= route.size() - .5) {
                double last = distance - (route.size() - .5);
                return Vec3.atCenterOf(route.getLast()).add(exit.getStepX() * last, exit.getStepY() * last, exit.getStepZ() * last);
            }
            double along = distance - .5;
            int index = (int) along;
            return Vec3.atCenterOf(route.get(index)).lerp(Vec3.atCenterOf(route.get(index + 1)), along - index);
        }
    }
}
