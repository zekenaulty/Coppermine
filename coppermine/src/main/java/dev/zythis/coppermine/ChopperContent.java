package dev.zythis.coppermine;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ChopperContent {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE,"coppermine");
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM,"coppermine");
    public static final Supplier<EntityType<ClockworkChopper>> TYPE = ENTITIES.register("clockwork_chopper", () ->
        EntityType.Builder.<ClockworkChopper>of(ClockworkChopper::new,MobCategory.MISC)
            .sized(1.45f,2.05f).eyeHeight(.5f).passengerAttachments(new Vec3(0,.38,.27))
            .clientTrackingRange(10).updateInterval(2).build("coppermine:clockwork_chopper"));
    public static final Supplier<Item> ITEM = ITEMS.register("clockwork_chopper", ChopperItem::new);

    static void register(IEventBus bus) {
        ENTITIES.register(bus);
        ITEMS.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey()==CreativeModeTabs.TOOLS_AND_UTILITIES) e.accept(ITEM.get());
        });
        bus.addListener((RegisterPayloadHandlersEvent e) ->
            e.registrar("1").playToServer(Controls.TYPE,Controls.CODEC,(input,context) -> {
                var player=context.player();
                if (player.getVehicle() instanceof ClockworkChopper chopper && chopper.getId()==input.vehicle)
                    chopper.acceptControls(player,input.keys);
            }));
    }

    /** Only button state is sent. The server owns movement, collision, speed limits and gear selection. */
    public record Controls(int vehicle, byte keys) implements CustomPacketPayload {
        public static final Type<Controls> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("coppermine","flight_controls"));
        public static final StreamCodec<io.netty.buffer.ByteBuf,Controls> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT,Controls::vehicle,ByteBufCodecs.BYTE,Controls::keys,Controls::new);
        @Override public Type<Controls> type(){return TYPE;}
    }

    private static final class ChopperItem extends Item {
        ChopperItem(){super(new Properties().stacksTo(1));}
        @Override public void appendHoverText(ItemStack stack,TooltipContext ctx,List<Component> lines,TooltipFlag flag){
            lines.add(Component.translatable("item.coppermine.clockwork_chopper.hint").withStyle(ChatFormatting.GRAY));
        }
        @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){
            var stack=player.getItemInHand(hand);
            var hit=getPlayerPOVHitResult(level,player,ClipContext.Fluid.SOURCE_ONLY);
            if (hit.getType()!=HitResult.Type.BLOCK) return InteractionResultHolder.pass(stack);
            var pos=hit.getBlockPos();
            if (!level.mayInteract(player,pos) || !player.mayUseItemAt(pos.relative(hit.getDirection()),hit.getDirection(),stack))
                return InteractionResultHolder.fail(stack);
            if (player instanceof net.minecraft.server.level.ServerPlayer pilot && !IntegrationContent.mayModify(pilot,pos,hand))
                return InteractionResultHolder.fail(stack);
            var chopper=TYPE.get().create(level);
            if (chopper==null) return InteractionResultHolder.fail(stack);
            var contact=hit.getLocation().relative(hit.getDirection(),.015);
            chopper.moveTo(contact.x,contact.y,contact.z,player.getYRot(),0);
            if (!level.noCollision(chopper,chopper.getBoundingBox()) || !level.isUnobstructed(chopper))
                return InteractionResultHolder.fail(stack);
            if (!level.isClientSide) {
                chopper.setCustomName(stack.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME));
                if (!level.addFreshEntity(chopper)) return InteractionResultHolder.fail(stack);
                stack.consume(1,player);
                level.gameEvent(player,net.minecraft.world.level.gameevent.GameEvent.ENTITY_PLACE,contact);
            }
            return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
        }
    }
    private ChopperContent(){}
}
