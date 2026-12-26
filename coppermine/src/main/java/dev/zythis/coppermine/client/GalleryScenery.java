package dev.zythis.coppermine.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.zythis.coppermine.GalleryView;
import dev.zythis.coppermine.ResourceCompression;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Pictures only. The solid floor, travel and every item stay under server control. */
public final class GalleryScenery {
    private GalleryScenery() {}

    private static final Set<Block> SOLIDS = Set.of(
            Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.GRAVEL, Blocks.SAND, Blocks.RED_SAND, Blocks.CLAY,
            Blocks.STONE, Blocks.COBBLESTONE, Blocks.ANDESITE, Blocks.GRANITE, Blocks.DIORITE, Blocks.TUFF,
            Blocks.DEEPSLATE, Blocks.COBBLED_DEEPSLATE, Blocks.NETHERRACK, Blocks.END_STONE, Blocks.OBSIDIAN,
            Blocks.OAK_LOG, Blocks.SPRUCE_LOG, Blocks.BIRCH_LOG, Blocks.JUNGLE_LOG, Blocks.ACACIA_LOG,
            Blocks.DARK_OAK_LOG, Blocks.MANGROVE_LOG, Blocks.CHERRY_LOG, Blocks.OAK_PLANKS, Blocks.SPRUCE_PLANKS,
            Blocks.COAL_ORE, Blocks.IRON_ORE, Blocks.COPPER_ORE, Blocks.GOLD_ORE, Blocks.REDSTONE_ORE,
            Blocks.LAPIS_ORE, Blocks.DIAMOND_ORE, Blocks.EMERALD_ORE, Blocks.DEEPSLATE_COAL_ORE,
            Blocks.DEEPSLATE_IRON_ORE, Blocks.DEEPSLATE_COPPER_ORE, Blocks.DEEPSLATE_GOLD_ORE,
            Blocks.DEEPSLATE_REDSTONE_ORE, Blocks.DEEPSLATE_LAPIS_ORE, Blocks.DEEPSLATE_DIAMOND_ORE,
            Blocks.DEEPSLATE_EMERALD_ORE, Blocks.RAW_COPPER_BLOCK, Blocks.RAW_IRON_BLOCK, Blocks.RAW_GOLD_BLOCK,
            Blocks.COPPER_BLOCK, Blocks.IRON_BLOCK, Blocks.GOLD_BLOCK, Blocks.COAL_BLOCK, Blocks.REDSTONE_BLOCK,
            Blocks.LAPIS_BLOCK, Blocks.DIAMOND_BLOCK, Blocks.EMERALD_BLOCK, Blocks.NETHERITE_BLOCK);
    private static final BlockState SEALED = Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP);
    private static final BlockState COPPER = Blocks.WAXED_CUT_COPPER.defaultBlockState();
    private static final BlockState LAMP = Blocks.OCHRE_FROGLIGHT.defaultBlockState();
    private static final float FLOOR = .014f;
    private static final int[] HEIGHTS = {2, 3, 3, 4};

    private static int side(int index) { return index % 2 == 0 ? 1 : -1; }
    private static float row(int index) { return -5.7f + 4.4f * (index / 2); }

    /** The aisle-facing edge of each primary load, in walking order from the entrance. */
    public static Vec3 bayCenter(BlockPos center, int index) {
        return Vec3.atBottomCenterOf(center).add(side(index) * 2.15, .6, row(index));
    }

    private record Load(BlockState state, long size) {
        static Load of(GalleryView.Bay bay) {
            var item = bay.item();
            // Saturate before multiplying. Even a full page of ninth-tier blocks has a fixed drawing cost.
            long size = Math.min(bay.count(), 1024L);
            if (bay.variant() != 0) return new Load(SEALED, size);
            if (item instanceof BlockItem && BuiltInRegistries.ITEM.getKey(item).getNamespace().equals("coppermine")) {
                var plain = new ItemStack(item);
                var base = ResourceCompression.base(plain);
                if (base != null) {
                    item = base;
                    size *= ResourceCompression.units(plain);
                }
            }
            if (item instanceof BlockItem block && SOLIDS.contains(block.getBlock()))
                return new Load(block.getBlock().defaultBlockState(), size);
            return new Load(SEALED, size);
        }

        // The first four cubes are literal. Each further doubling adds one cube to the silhouette.
        int cubes() {
            int count = (int) Math.min(size, 4);
            for (int threshold = 4; size > threshold && count < 12; threshold *= 2) count++;
            return count;
        }
    }

    /** Called by the visit owner at AFTER_ENTITIES. There is no client cache across page or world changes. */
    public static void render(RenderLevelStageEvent event, BlockPos center, List<GalleryView.Bay> page, boolean gravel, Vec3 drop) {
        var mc = Minecraft.getInstance();
        var origin = Vec3.atBottomCenterOf(center);
        var camera = event.getCamera().getPosition();
        var pose = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        var touched = new HashSet<RenderType>();
        MultiBufferSource samples = type -> {
            touched.add(type);
            return buffers.getBuffer(type);
        };
        var scene = new Scene(pose, samples, mc.getBlockRenderer());
        var loads = new Load[GalleryView.PAGE];
        Load largest = null;
        for (int i = 0; i < Math.min(page.size(), loads.length); i++) {
            var load = Load.of(page.get(i));
            loads[i] = load;
            if (largest == null || largest.size() < load.size()) largest = load;
        }
        // Allow a quarry to recede into unused bays. Never crowd out a different kind or repeat a singleton.
        if (largest != null) for (int i = page.size(); i < loads.length && (i - page.size() + 1) * 128 < largest.size(); i++)
            loads[i] = largest;

        pose.pushPose();
        try {
            pose.translate(origin.x - camera.x, origin.y - camera.y, origin.z - camera.z);
            scene.floor(gravel, loads);
            // At most 8 × (12 stock + 3 lighting) models, plus one loose stone.
            for (int i = 0; i < loads.length; i++) {
                var near = origin.add(side(i) * 3.75, 3, row(i));
                if (event.getFrustum().isVisible(new AABB(near, near).inflate(2.2, 3.1, 1.9)))
                    scene.bay(side(i), row(i), loads[i]);
            }
            if (gravel && drop != null) {
                var at = drop.subtract(origin);
                scene.box(Blocks.GRAVEL.defaultBlockState(), (float)at.x, (float)at.y - .26f, (float)at.z,
                        .52f, .52f, .52f, 15);
            }
        } finally {
            pose.popPose();
            for (var type : touched) buffers.endBatch(type);
        }
    }

    private record Scene(PoseStack pose, MultiBufferSource buffers, BlockRenderDispatcher blocks) {
        private void bay(int side, float z, Load load) {
            // A copper canopy and a recessed amber light. The empty positions stay in shadow.
            box(COPPER, side * 3.8f, 5.78f, z, 3.16f, .22f, 1.1f, 12);
            box(COPPER, side * 2.29f, 5.53f, z, .25f, .25f, 3.46f, 14);
            box(LAMP, side * 2.29f, 5.44f, z, .17f, .09f, 3.18f, load == null ? 3 : 15);
            if (load == null) return;
            int count = load.cubes();
            if (count == 1) {
                box(load.state(), side * 2.92f, FLOOR, z, 1.15f, 1.15f, 1.15f, 15);
                return;
            }
            // Build each course from the floor up, stepping back toward the wall.
            for (int tier = 0; tier < 4; tier++) for (int column = 0; column < HEIGHTS.length; column++) {
                if (tier >= HEIGHTS[column]) continue;
                float x = side * (2.95f + 1.37f * (column / 2));
                float depth = z + (column % 2 == 0 ? -.69f : .69f);
                box(load.state(), x, FLOOR + tier * 1.32f, depth, 1.32f, 1.32f, 1.32f, 10 + tier + (column < 2 ? 2 : 0));
                if (--count == 0) return;
            }
        }

        private void box(BlockState state, float x, float y, float z, float w, float h, float d, int light) {
            pose.pushPose();
            pose.translate(x - w / 2, y, z - d / 2);
            pose.scale(w, h, d);
            blocks.renderSingleBlock(state, pose, buffers, LightTexture.pack(light, 3), OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }

        private void floor(boolean gravel, Load[] loads) {
            var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
            var tile = atlas.apply(ResourceLocation.withDefaultNamespace(gravel ? "block/gravel" : "block/cut_copper"));
            var glow = atlas.apply(ResourceLocation.withDefaultNamespace("block/ochre_froglight_top"));
            var out = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
            // Single top faces over the real collision floor. Leave the copper rails and exit lights exposed.
            if (gravel) for (int x = -1; x <= 1; x++) for (int z = -9; z <= 9; z++)
                tile(out, tile, x, z, 1, 1, 11);
            for (int i = 0; i < loads.length; i++) {
                int side = side(i);
                float z = row(i);
                // Gaps between these rafts reveal the void through the dark glass.
                for (int x = 0; x < 3; x++) for (int j = -1; j <= 1; j++)
                    tile(out, tile, side * (2.78f + x), z + j * 1.12f, 1, 1.12f, loads[i] == null ? 5 : 13 - x);
                if (loads[i] != null) {
                    tile(out, glow, side * 1.79f, z - .54f, .08f, .96f, 15);
                    tile(out, glow, side * 1.96f, z + .54f, .08f, .96f, 15);
                }
            }
        }

        private void tile(VertexConsumer out, TextureAtlasSprite sprite, float x, float z, float w, float d, int light) {
            for (int i = 0; i < 4; i++) {
                int u = i < 2 ? 0 : 1;
                int v = i == 1 || i == 2 ? 1 : 0;
                out.addVertex(pose.last(), x + (u - .5f) * w, FLOOR, z + (v - .5f) * d)
                        .setColor(0xffffffff).setUv(sprite.getU(u), sprite.getV(v)).setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(LightTexture.pack(light, 3)).setNormal(pose.last(), 0, 1, 0);
            }
        }
    }
}
