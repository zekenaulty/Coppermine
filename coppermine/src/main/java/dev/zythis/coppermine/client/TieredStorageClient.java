package dev.zythis.coppermine.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.zythis.coppermine.StorageFinish;
import dev.zythis.coppermine.StorageTier;
import dev.zythis.coppermine.StorageUpgrade;
import dev.zythis.coppermine.TieredBarrelBlock;
import dev.zythis.coppermine.TieredChestBlock;
import dev.zythis.coppermine.TieredStorageContent;
import dev.zythis.coppermine.TieredStorageEntity;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/**
 * Tiered chests and barrels (#392) wear vanilla wood under a metal trim drawn for their look: the tier's own metal, or
 * the metal they were made from when it isn't the anchor (#426). Each look is its own texture, named
 * {@code <tier>} or {@code <tier>_<finish>} ({@link #look}), so a resource pack can repaint any one and the wood still
 * follows the pack's vanilla chest and barrel. The chest reuses vanilla's chest model and lid motion and lays
 * {@code entity/chest/storage/<look>} over the wood; the barrel's block model lays
 * {@code block/storage/<look>_barrel_<face>} over vanilla's barrel ({@link FinishedBarrelModel}).
 */
@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class TieredStorageClient {
    private static final Map<String, Material> CHEST_TRIMS = new java.util.concurrent.ConcurrentHashMap<>();

    private TieredStorageClient() {}

    static int opaque(StorageTier tier, StorageFinish finish) { return 0xFF000000 | StorageFinish.color(tier, finish); }

    /** A look's file name: the tier, then the finish when it has one of that tier, such as {@code iron_bronze}. */
    static String look(StorageTier tier, StorageFinish finish) {
        finish = StorageFinish.forTier(tier, finish);
        return finish == null ? tier.id() : tier.id() + "_" + finish.id();
    }

    static Material chestTrim(StorageTier tier, StorageFinish finish) {
        return CHEST_TRIMS.computeIfAbsent(look(tier, finish), look -> new Material(Sheets.CHEST_SHEET,
                ResourceLocation.fromNamespaceAndPath("coppermine", "entity/chest/storage/" + look)));
    }

    private static StorageFinish finish(ItemStack stack) { return stack.get(TieredStorageContent.FINISH.get()); }

    @SubscribeEvent static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(TieredStorageContent.CHEST_ENTITY.get(), ChestRenderer::new);
    }

    @SubscribeEvent static void screens(RegisterMenuScreensEvent event) {
        event.register(TieredStorageContent.MENU.get(), TieredStorageScreen::new);
    }

    /** Barrels with finishes draw each finish's hoops, placed and in hand. */
    @SubscribeEvent static void barrelModels(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        for (var holder : TieredStorageContent.BARRELS.values()) {
            TieredBarrelBlock barrel = holder.get();
            for (var state : barrel.getStateDefinition().getPossibleStates())
                models.computeIfPresent(BlockModelShaper.stateToModelLocation(state),
                        (key, model) -> new FinishedBarrelModel(model, barrel.tier(), event.getTextureGetter()));
            models.computeIfPresent(ModelResourceLocation.inventory(BuiltInRegistries.ITEM.getKey(barrel.asItem())),
                    (key, model) -> new FinishedBarrelModel(model, barrel.tier(), event.getTextureGetter()));
        }
    }

    @SubscribeEvent static void itemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> tint == 0 && stack.getItem() instanceof StorageUpgrade.Kit kit ? opaque(kit.tier(), finish(stack)) : -1,
                TieredStorageContent.KITS.values().stream().map(h -> h.get()).toArray(StorageUpgrade.Kit[]::new));
    }

    @SubscribeEvent static void extensions(RegisterClientExtensionsEvent event) {
        var renderer = new ChestItemRenderer();
        event.registerItem(new IClientItemExtensions() {
            @Override public BlockEntityWithoutLevelRenderer getCustomRenderer() { return renderer; }
        }, TieredStorageContent.CHESTS.values().stream().map(h -> h.get().asItem()).toArray(net.minecraft.world.item.Item[]::new));
    }

    /** Vanilla's single chest, drawn twice: plain wood, then the look's trim. */
    static final class ChestRenderer implements BlockEntityRenderer<TieredStorageEntity> {
        private final ModelPart lid, bottom, lock;

        ChestRenderer(BlockEntityRendererProvider.Context context) {
            ModelPart root = context.bakeLayer(ModelLayers.CHEST);
            bottom = root.getChild("bottom");
            lid = root.getChild("lid");
            lock = root.getChild("lock");
        }

        @Override public void render(TieredStorageEntity chest, float partialTicks, PoseStack pose, MultiBufferSource buffers,
                int light, int overlay) {
            var state = chest.getBlockState();
            if (!(state.getBlock() instanceof TieredChestBlock block)) return;
            pose.pushPose();
            pose.translate(0.5f, 0.5f, 0.5f);
            pose.mulPose(Axis.YP.rotationDegrees(-state.getValue(TieredChestBlock.FACING).toYRot()));
            pose.translate(-0.5f, -0.5f, -0.5f);
            float open = 1 - chest.getOpenNess(partialTicks);
            open = 1 - open * open * open;
            lid.xRot = -(open * ((float) Math.PI / 2));
            lock.xRot = lid.xRot;
            draw(pose, Sheets.CHEST_LOCATION.buffer(buffers, RenderType::entityCutout), light, overlay, -1);
            draw(pose, chestTrim(block.tier(), chest.finish()).buffer(buffers, RenderType::entityCutout), light, overlay, -1);
            pose.popPose();
        }

        private void draw(PoseStack pose, VertexConsumer buffer, int light, int overlay, int color) {
            lid.render(pose, buffer, light, overlay, color);
            lock.render(pose, buffer, light, overlay, color);
            bottom.render(pose, buffer, light, overlay, color);
        }
    }

    /** Chest items show a closed chest of their tier and finish, as vanilla chest items do. */
    static final class ChestItemRenderer extends BlockEntityWithoutLevelRenderer {
        private final Map<StorageTier, TieredStorageEntity> shown = new EnumMap<>(StorageTier.class);

        ChestItemRenderer() {
            super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
        }

        @Override public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers,
                int light, int overlay) {
            if (!(stack.getItem() instanceof BlockItem item) || !(item.getBlock() instanceof TieredChestBlock chest)) return;
            var entity = shown.computeIfAbsent(chest.tier(), tier -> new TieredStorageEntity(TieredStorageContent.CHEST_ENTITY.get(),
                    BlockPos.ZERO, chest.defaultBlockState().setValue(TieredChestBlock.FACING, Direction.SOUTH)));
            entity.showFinish(finish(stack));
            Minecraft.getInstance().getBlockEntityRenderDispatcher().renderItem(entity, pose, buffers, light, overlay);
        }
    }
}
