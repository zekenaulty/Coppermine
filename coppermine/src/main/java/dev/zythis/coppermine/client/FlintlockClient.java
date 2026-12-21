package dev.zythis.coppermine.client;

import dev.zythis.coppermine.FlintlockContent;
import dev.zythis.coppermine.FlintlockPistol;
import dev.zythis.coppermine.FlintlockRound;
import dev.zythis.coppermine.PistolProgression;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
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
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Native item registration, a one-handed stance, round selection on Shift and the wheel, and a compact loading cue. */
@EventBusSubscriber(modid="coppermine",value=Dist.CLIENT)
public final class FlintlockClient {
    private FlintlockClient() {}

    /** The held pistol's next round and how many are carried, read once a tick rather than every frame. */
    private static FlintlockRound nextRound;
    private static long nextCount;

    @EventBusSubscriber(modid="coppermine",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent static void setup(FMLClientSetupEvent event) {
            FlintlockPistol.clientClock=()->{var level=Minecraft.getInstance().level;return level==null?-1:level.getGameTime();};
        }
        @SubscribeEvent static void models(ModelEvent.RegisterGeometryLoaders event) {
            event.register(ResourceLocation.fromNamespaceAndPath("coppermine","flintlock_pistol"),FlintlockItemModel.LOADER);
            event.register(ResourceLocation.fromNamespaceAndPath("coppermine","clockwork_shotgun"),FlintlockItemModel.SHOTGUN);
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
            // A long gun is held in both hands: shouldered while loaded, braced while a shell is seated.
            event.registerItem(new IClientItemExtensions() {
                @Override public HumanoidModel.ArmPose getArmPose(LivingEntity entity,InteractionHand hand,ItemStack stack) {
                    if(FlintlockPistol.broken(stack))return HumanoidModel.ArmPose.ITEM;
                    if(entity.isUsingItem()&&entity.getUsedItemHand()==hand)return HumanoidModel.ArmPose.CROSSBOW_CHARGE;
                    return FlintlockPistol.loaded(stack)?HumanoidModel.ArmPose.CROSSBOW_HOLD:HumanoidModel.ArmPose.ITEM;
                }
            },FlintlockContent.SHOTGUN.get());
        }
    }

    private static ItemStack held() {
        var player=Minecraft.getInstance().player;
        if(player==null)return ItemStack.EMPTY;
        var stack=player.getMainHandItem();
        return FlintlockPistol.is(stack)?stack:FlintlockPistol.is(player.getOffhandItem())?player.getOffhandItem():ItemStack.EMPTY;
    }

    @SubscribeEvent static void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();var stack=held();
        if(mc.player==null||stack.isEmpty()){nextRound=null;nextCount=0;return;}
        nextRound=PistolProgression.selected(stack);
        nextCount=nextRound==null?0:nextRound.laser()?PistolProgression.charge(stack)/PistolProgression.BEAM_COST
            :FlintlockPistol.count(mc.player,nextRound);
    }

    /** Shift and the wheel choose the round the held pistol loads next, instead of changing the hotbar slot. */
    @SubscribeEvent static void scroll(InputEvent.MouseScrollingEvent event) {
        var mc=Minecraft.getInstance();
        if(mc.player==null||mc.screen!=null||mc.player.isSpectator()||!(mc.options.keyShift.isDown()||Screen.hasShiftDown())||held().isEmpty())return;
        double delta=event.getScrollDeltaY();
        if(delta==0)return;
        PacketDistributor.sendToServer(new FlintlockContent.SelectRound(delta>0?-1:1));
        event.setCanceled(true);
    }

    @SubscribeEvent static void hud(RenderGuiEvent.Post event) {
        var mc=Minecraft.getInstance();
        if(mc.player==null||mc.screen!=null||mc.options.hideGui)return;
        var stack=held();
        if(stack.isEmpty())return;
        Component text;
        int color=0xffd8c59d,size=PistolProgression.chamberSize(stack);
        long now=mc.level==null?-1:mc.level.getGameTime();
        float auto=FlintlockPistol.loadingProgress(stack,now);
        var seated=FlintlockPistol.loaded(stack)?FlintlockRound.of(FlintlockPistol.chamber(stack).getFirst()):null;
        if(FlintlockPistol.broken(stack)){text=Component.translatable("hud.coppermine.flintlock.worn");color=0xffe7a38e;}
        else if(mc.player.isUsingItem()&&mc.player.getUseItem()==stack&&!FlintlockPistol.full(stack)) {
            int percent=Math.min(100,100*mc.player.getTicksUsingItem()/Math.max(1,FlintlockPistol.reloadTicks(stack)));
            text=Component.translatable(percent>=100?"hud.coppermine.flintlock.seat":"hud.coppermine.flintlock.loading",percent);
        } else if(seated!=null) {
            text=size>1?Component.translatable("hud.coppermine.flintlock.loaded_rounds",FlintlockPistol.rounds(stack),size,seated.label())
                :Component.translatable("hud.coppermine.flintlock.loaded_round",seated.label());
            color=0xffecd69b;
        } else if(auto>=0){text=Component.translatable("hud.coppermine.flintlock.autoloading",Math.round(auto*100));color=0xff9fdcf0;}
        else if(FlintlockPistol.dry(stack)){text=Component.translatable("hud.coppermine.flintlock.dry");color=0xffe7a38e;}
        else {
            text=Component.translatable(FlintlockPistol.autoLoading(stack)?"hud.coppermine.flintlock.empty_auto":"hud.coppermine.flintlock.empty");
            color=0xffb9c5c4;
        }
        var graphics=event.getGuiGraphics();
        int y=graphics.guiHeight()-88;
        graphics.drawString(mc.font,text,(graphics.guiWidth()-mc.font.width(text))/2,y,color,true);
        Component next=null;
        if(nextRound!=null)next=nextRound.laser()
            ?Component.translatable("hud.coppermine.flintlock.next_beam",nextCount,PistolProgression.charge(stack)/1000)
            :Component.translatable("hud.coppermine.flintlock.next",nextRound.label(),nextCount);
        else if(PistolProgression.laser(stack))
            next=Component.translatable("hud.coppermine.flintlock.charge",PistolProgression.charge(stack)/1000,PistolProgression.CHARGE_CAPACITY/1000);
        if(next!=null)graphics.drawString(mc.font,next,(graphics.guiWidth()-mc.font.width(next))/2,y-10,0xffa9b8b6,true);
    }
}
