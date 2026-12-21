package dev.zythis.coppermine.client;

import dev.zythis.coppermine.ArmorAppearance;
import dev.zythis.coppermine.EquipmentContent;
import java.util.EnumMap;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/** Native armor rendering keeps armor visibility, player poses, held-item poses, glint and armor stands. */
@EventBusSubscriber(modid="coppermine", value=Dist.CLIENT, bus=EventBusSubscriber.Bus.MOD)
public final class ClockworkArmorClient {
    private ClockworkArmorClient() {}

    @SubscribeEvent static void extensions(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            private final EnumMap<EquipmentSlot, ClockworkArmorModel> models = new EnumMap<>(EquipmentSlot.class);

            @Override public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack,
                    EquipmentSlot slot, HumanoidModel<?> original) {
                var model = models.computeIfAbsent(slot, ignored -> new ClockworkArmorModel(ClockworkArmorModel.createLayer().bakeRoot()));
                model.configure(stack, slot);
                // IClientItemExtensions copies the complete native pose and the per-slot visibility afterward.
                return model;
            }

            @Override public void setupModelAnimations(LivingEntity entity, ItemStack stack, EquipmentSlot slot, Model model,
                    float swing, float amount, float partialTick, float age, float yaw, float pitch) {
                if (model instanceof ClockworkArmorModel armor) armor.animate(age, swing, amount);
            }
        }, EquipmentContent.HELMET.get(), EquipmentContent.CHEST.get(), EquipmentContent.LEGS.get(), EquipmentContent.BOOTS.get());
    }

    @SubscribeEvent static void itemModels(ModelEvent.RegisterGeometryLoaders event) {
        event.register(ResourceLocation.fromNamespaceAndPath("coppermine", "clockwork_armor"), ClockworkArmorItemModel.LOADER);
    }

    @SubscribeEvent static void colors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, layer) -> layer == 1 ? ArmorAppearance.coreColor(stack) : -1,
            EquipmentContent.HELMET.get(), EquipmentContent.CHEST.get(), EquipmentContent.LEGS.get(), EquipmentContent.BOOTS.get());
    }
}
