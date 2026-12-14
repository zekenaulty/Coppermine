package dev.mycraft.copperline.client;

import dev.mycraft.copperline.FlintlockContent;
import dev.mycraft.copperline.FlintlockPistol;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/** Native item registration, a one-handed stance, and a compact loading cue. */
@EventBusSubscriber(modid="mycraft",value=Dist.CLIENT)
public final class FlintlockClient {
    private FlintlockClient() {}

    @EventBusSubscriber(modid="mycraft",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent static void models(ModelEvent.RegisterGeometryLoaders event) {
            event.register(ResourceLocation.fromNamespaceAndPath("mycraft","flintlock_pistol"),FlintlockItemModel.LOADER);
        }
        @SubscribeEvent static void entities(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(FlintlockContent.SHOT.get(),context->new ThrownItemRenderer<>(context,.4f,false));
        }
        @SubscribeEvent static void extensions(RegisterClientExtensionsEvent event) {
            event.registerItem(new IClientItemExtensions() {
                @Override public HumanoidModel.ArmPose getArmPose(LivingEntity entity,InteractionHand hand,ItemStack stack) {
                    if(!FlintlockPistol.broken(stack)&&(FlintlockPistol.loaded(stack)
                        ||entity.isUsingItem()&&entity.getUsedItemHand()==hand))return FlintlockArmPose.AIM.getValue();
                    return HumanoidModel.ArmPose.ITEM;
                }
            },FlintlockContent.PISTOL.get());
        }
    }

    @SubscribeEvent static void hud(RenderGuiEvent.Post event) {
        var mc=Minecraft.getInstance();
        if(mc.player==null||mc.screen!=null||mc.options.hideGui)return;
        var stack=mc.player.getMainHandItem();
        if(!FlintlockPistol.is(stack))stack=mc.player.getOffhandItem();
        if(!FlintlockPistol.is(stack))return;
        Component text;
        int color=0xffd8c59d;
        if(FlintlockPistol.broken(stack)){text=Component.translatable("hud.mycraft.flintlock.worn");color=0xffe7a38e;}
        else if(FlintlockPistol.loaded(stack)){text=Component.translatable("hud.mycraft.flintlock.loaded");color=0xffecd69b;}
        else if(mc.player.isUsingItem()&&mc.player.getUseItem()==stack) {
            int percent=Math.min(100,100*mc.player.getTicksUsingItem()/Math.max(1,FlintlockPistol.reloadTicks(stack)));
            text=Component.translatable(percent>=100?"hud.mycraft.flintlock.seat":"hud.mycraft.flintlock.loading",percent);
        } else {text=Component.translatable("hud.mycraft.flintlock.empty");color=0xffb9c5c4;}
        var graphics=event.getGuiGraphics();
        graphics.drawString(mc.font,text,(graphics.guiWidth()-mc.font.width(text))/2,graphics.guiHeight()-88,color,true);
    }
}
