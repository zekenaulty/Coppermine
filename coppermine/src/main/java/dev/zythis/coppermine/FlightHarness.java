package dev.zythis.coppermine;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@EventBusSubscriber(modid="coppermine")
public final class FlightHarness {
    public static final int TOGGLE=128;
    private static final int START_COST=32;
    private static final Map<UUID,Session> SESSIONS=new HashMap<>();
    private static final String GRANT="coppermine_harness_flight";
    /** Client display state, updated only by server packets. */
    public static final Map<Integer,Integer> VISUALS=new HashMap<>();
    static final class Session {
        final UUID harness;
        final boolean mayfly,flying;
        final float speed;
        final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension;
        int keys,gear;
        long inputTick;
        Session(ServerPlayer p,ItemStack stack){
            harness=EquipmentProgress.identity(stack);mayfly=p.getAbilities().mayfly;flying=p.getAbilities().flying;
            speed=p.getAbilities().getFlyingSpeed();dimension=p.level().dimension();inputTick=p.level().getGameTime();
        }
    }
    public record Controls(int keys) implements CustomPacketPayload {
        public static final Type<Controls> TYPE=new Type<>(Copperline.id("harness_controls"));
        public static final StreamCodec<ByteBuf,Controls> CODEC=StreamCodec.composite(ByteBufCodecs.VAR_INT,Controls::keys,Controls::new);
        @Override public Type<Controls> type(){return TYPE;}
    }
    public record Visual(int player,int gear) implements CustomPacketPayload {
        public static final Type<Visual> TYPE=new Type<>(Copperline.id("harness_visual"));
        public static final StreamCodec<ByteBuf,Visual> CODEC=StreamCodec.composite(
                ByteBufCodecs.VAR_INT,Visual::player,ByteBufCodecs.INT,Visual::gear,Visual::new);
        @Override public Type<Visual> type(){return TYPE;}
    }
    static void register(IEventBus bus){
        bus.addListener((RegisterPayloadHandlersEvent e)->{
            e.registrar("1").playToServer(Controls.TYPE,Controls.CODEC,(packet,ctx)->{
                if(ctx.player() instanceof ServerPlayer p)controls(p,packet.keys);
            }).playToClient(Visual.TYPE,Visual.CODEC,(packet,ctx)->{
                if(packet.gear<0)VISUALS.remove(packet.player);else VISUALS.put(packet.player,packet.gear);
            });
        });
    }
    public static ItemStack equipped(Player p){return EquipmentContent.accessory(p,EquipmentContent.HARNESS.get());}
    public static boolean active(ServerPlayer p){return SESSIONS.containsKey(p.getUUID());}
    static void controls(ServerPlayer p,int keys){
        if((keys&~255)!=0)return;
        var session=SESSIONS.get(p.getUUID());
        if((keys&TOGGLE)!=0){
            if(session!=null){stop(p,true,"Rotor disengaged");return;}
            if(!start(p))return;
            session=SESSIONS.get(p.getUUID());
        }
        if(session==null)return;
        if((keys&ClockworkChopper.SHIFT_GEAR)!=0 && (session.keys&ClockworkChopper.SHIFT_GEAR)==0){
            session.gear=(session.gear+1)%3;publish(p,session.gear);
            p.displayClientMessage(Component.literal("Harness · "+new String[]{"Survey","Cruise","Express"}[session.gear]),true);
        }
        session.keys=keys;session.inputTick=p.level().getGameTime();
    }
    /** Why this harness can't engage now, naming the player's next step, or null when it can. */
    static Component refusal(ServerPlayer p,ItemStack stack){
        if(stack.isEmpty())return Component.literal("Wear a Rotor Harness in your Back slot or an empty chest slot first.");
        if(EquipmentProgress.worn(stack))return Component.literal("Rotor Harness is worn out. Repair it at Project Table → Equipment.");
        if(DriveBattery.charge(stack)<START_COST+CopperlineConfig.flightCost())
            return Component.literal("Rotor spring is unwound. Wind it in Equipment at a powered Advanced Refinery.");
        if(p.isPassenger())return Component.literal("Dismount before engaging the Rotor Harness.");
        if(p.isInWater())return Component.literal("Leave the water before engaging the Rotor Harness.");
        if(p.isFallFlying())return Component.literal("Stop gliding before engaging the Rotor Harness.");
        if(p.getCooldowns().isOnCooldown(EquipmentContent.HARNESS.get()))return Component.literal("Rotor is resetting. Try again in a moment.");
        return null;
    }
    static boolean start(ServerPlayer p){
        if(!active(p))recoverLoadedGrant(p);
        if(active(p))return true;
        if(p.isSpectator()||!p.isAlive())return false;
        var stack=equipped(p);
        var refusal=refusal(p,stack);
        if(refusal!=null){p.displayClientMessage(refusal,true);return false;}
        if(!DriveBattery.spend(stack,START_COST))return false;
        p.getCooldowns().addCooldown(EquipmentContent.HARNESS.get(),10);
        var session=new Session(p,stack);SESSIONS.put(p.getUUID(),session);
        var receipt=new net.minecraft.nbt.CompoundTag();
        receipt.putBoolean("Mayfly",session.mayfly);receipt.putBoolean("Flying",session.flying);receipt.putFloat("Speed",session.speed);
        p.getPersistentData().put(GRANT,receipt);
        p.getAbilities().mayfly=true;p.getAbilities().flying=true;p.onUpdateAbilities();
        publish(p,0);
        p.displayClientMessage(Component.literal("Rotor engaged · ").append(Component.keybind("key.jump")).append(" up · ")
                .append(Component.keybind("key.coppermine.harness_down")).append(" down · ")
                .append(Component.keybind("key.coppermine.harness_gear")).append(" speed"),true);
        return true;
    }
    private static void publish(ServerPlayer p,int gear){
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p,new Visual(p.getId(),gear));
    }
    static void stop(ServerPlayer p,boolean landing,String message){
        var session=SESSIONS.remove(p.getUUID());if(session==null)return;
        p.getPersistentData().remove(GRANT);
        if(!p.isCreative()&&!p.isSpectator()){
            p.getAbilities().mayfly=session.mayfly;p.getAbilities().flying=session.flying;
            p.getAbilities().setFlyingSpeed(session.speed);
        }
        p.onUpdateAbilities();publish(p,-1);
        if(landing&&p.isAlive()&&!p.onGround())p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,200,0,false,true));
        if(!message.isEmpty())p.displayClientMessage(Component.literal(message),true);
    }
    public static Vec3 motion(int keys,float yaw,float pitch,int gear,int governor){
        double speed=new double[]{.16,.29,.43}[Math.clamp(gear,0,2)]*(1+.08*Math.clamp(governor,0,3))*CopperlineConfig.flightScale();
        return ClockworkFlight.course(keys,yaw,Mth.clamp(pitch,-60,60),speed,.18+gear*.035);
    }
    @SubscribeEvent static void tick(PlayerTickEvent.Post event){
        if(!(event.getEntity() instanceof ServerPlayer p))return;
        var session=SESSIONS.get(p.getUUID());if(session==null){recoverLoadedGrant(p);return;}
        var stack=equipped(p);
        if(!p.isAlive()||p.isSpectator()||p.level().dimension()!=session.dimension||stack.isEmpty()
                ||!session.harness.equals(EquipmentProgress.identity(stack))||EquipmentProgress.worn(stack)
                ||p.isPassenger()||p.isInWater()||p.isFallFlying()){
            stop(p,true,"Rotor controller released");return;
        }
        if(!DriveBattery.spend(stack,CopperlineConfig.flightCost()+session.gear*10)){
            stop(p,true,"Spring discharged · landing brake deployed");return;
        }
        int keys=p.level().getGameTime()-session.inputTick>12?0:session.keys;
        var wanted=motion(keys,p.getYRot(),p.getXRot(),session.gear,EquipmentProgress.fitted(stack,"governor"));
        if(p.getY()>=p.level().getMaxBuildHeight()-p.getBbHeight())wanted=new Vec3(wanted.x,Math.min(0,wanted.y),wanted.z);
        var next=p.getBoundingBox().move(wanted);
        if(!p.serverLevel().hasChunksAt(Mth.floor(next.minX),Mth.floor(next.minZ),Mth.floor(next.maxX),Mth.floor(next.maxZ)))wanted=Vec3.ZERO;
        p.setDeltaMovement(wanted);p.resetFallDistance();
        p.getAbilities().flying=true;
        if(p.tickCount%3==0 && p.connection!=null)p.connection.send(new ClientboundSetEntityMotionPacket(p));
    }
    @SubscribeEvent static void logout(PlayerEvent.PlayerLoggedOutEvent event){
        if(event.getEntity() instanceof ServerPlayer p)stop(p,false,"");
    }
    /** A crash can persist vanilla abilities without the in-memory controller. Reclaim only our own grant. */
    static void recoverLoadedGrant(ServerPlayer p){
        if(!p.getPersistentData().contains(GRANT))return;
        SESSIONS.remove(p.getUUID());
        var receipt=p.getPersistentData().getCompound(GRANT);p.getPersistentData().remove(GRANT);
        if(!p.isCreative()&&!p.isSpectator()){
            p.getAbilities().mayfly=receipt.getBoolean("Mayfly");p.getAbilities().flying=receipt.getBoolean("Flying");
            p.getAbilities().setFlyingSpeed(receipt.getFloat("Speed"));
        }
        p.onUpdateAbilities();publish(p,-1);
        if(p.isAlive()&&!p.onGround())p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,200,0,false,true));
    }
    @SubscribeEvent static void login(PlayerEvent.PlayerLoggedInEvent event){if(event.getEntity() instanceof ServerPlayer p)recoverLoadedGrant(p);}
    @SubscribeEvent static void tracking(PlayerEvent.StartTracking event){
        if(event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof ServerPlayer p){
            var session=SESSIONS.get(p.getUUID());
            if(session!=null)PacketDistributor.sendToPlayer(viewer,new Visual(p.getId(),session.gear));
        }
    }
    private FlightHarness(){}
}
