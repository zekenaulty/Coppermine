package dev.zythis.coppermine;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.AnvilUpdateEvent;

@EventBusSubscriber(modid="coppermine")
public final class EquipmentSkills {
    private record WornPiece(EquipmentSlot slot,ItemStack stack) {}
    private record ProtectionHit(DamageSource source,long tick,List<WornPiece> armor,float healthBefore) {}
    private static final Map<ServerPlayer,ProtectionHit> PROTECTION_HITS=new WeakHashMap<>();
    @SubscribeEvent static void modifiers(ItemAttributeModifierEvent event){
        var stack=event.getItemStack();
        if(!(stack.getItem() instanceof EquipmentContent.Armor armor))return;
        if(EquipmentProgress.worn(stack)){event.clearModifiers();return;}
        double bonus=EquipmentProgress.armorBonus(stack);
        if(bonus>0)event.addModifier(Attributes.ARMOR,
                new AttributeModifier(Copperline.id("gear_armor_"+armor.getType().getName()),bonus,AttributeModifier.Operation.ADD_VALUE),
                EquipmentSlotGroup.bySlot(armor.getEquipmentSlot()));
        double toughness=EquipmentProgress.toughnessBonus(stack);
        if(toughness>0)event.addModifier(Attributes.ARMOR_TOUGHNESS,
                new AttributeModifier(Copperline.id("gear_toughness_"+armor.getType().getName()),toughness,AttributeModifier.Operation.ADD_VALUE),
                EquipmentSlotGroup.bySlot(armor.getEquipmentSlot()));
        double damper=EquipmentProgress.knockbackBonus(stack);
        if(damper>0)event.addModifier(Attributes.KNOCKBACK_RESISTANCE,
                new AttributeModifier(Copperline.id("gear_damper_"+armor.getType().getName()),damper,AttributeModifier.Operation.ADD_VALUE),
                EquipmentSlotGroup.bySlot(armor.getEquipmentSlot()));
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST) static void prepareProtection(LivingIncomingDamageEvent event){
        if(!(event.getEntity() instanceof ServerPlayer player)||!DefenseSkill.eligible(player))return;
        var armor=new java.util.ArrayList<WornPiece>();
        for(var slot:List.of(EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET)){
            var stack=player.getItemBySlot(slot);
            if(stack.getItem() instanceof EquipmentContent.Armor&&!EquipmentProgress.worn(stack))armor.add(new WornPiece(slot,stack));
        }
        PROTECTION_HITS.put(player,new ProtectionHit(event.getSource(),player.server.overworld().getGameTime(),List.copyOf(armor),Float.NaN));
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) static void beforeHealthLoss(LivingDamageEvent.Pre event){
        if(!(event.getEntity() instanceof ServerPlayer player))return;
        var hit=PROTECTION_HITS.get(player);
        if(hit!=null&&hit.source()==event.getSource()&&hit.tick()==player.server.overworld().getGameTime())
            PROTECTION_HITS.put(player,new ProtectionHit(hit.source(),hit.tick(),hit.armor(),player.getHealth()));
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST) static void protection(LivingDamageEvent.Post event){
        if(!(event.getEntity() instanceof ServerPlayer player))return;
        var hit=PROTECTION_HITS.remove(player);
        if(hit==null||hit.source()!=event.getSource()||hit.tick()!=player.server.overworld().getGameTime())return;
        int amount=DefenseSkill.credit(event,hit.healthBefore());
        if(amount==0)return;
        var advances=Component.literal("Clockwork armor · ");boolean changed=false;
        for(var piece:hit.armor()){
            var gear=piece.stack();
            if(player.getItemBySlot(piece.slot())!=gear)continue;
            int before=EquipmentProgress.rank(gear);
            EquipmentProgress.experience(gear,"Protection",amount);
            if(EquipmentProgress.rank(gear)>before){
                if(changed)advances.append(", ");
                advances.append(gear.getHoverName()).append(" rank "+EquipmentProgress.rank(gear));changed=true;
            }
        }
        if(changed)player.displayClientMessage(advances.withStyle(ChatFormatting.GOLD),true);
    }
    @SubscribeEvent static void logout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event){PROTECTION_HITS.remove(event.getEntity());}
    @SubscribeEvent static void stopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event){PROTECTION_HITS.clear();}
    @SubscribeEvent static void accessoryTick(PlayerTickEvent.Post event){
        if(!(event.getEntity() instanceof ServerPlayer p) || p.tickCount%10!=0)return;
        var anklet=EquipmentContent.accessory(p,EquipmentContent.ANKLET.get());
        boolean worn=!anklet.isEmpty()&&!EquipmentProgress.worn(anklet);
        var step=p.getAttribute(Attributes.STEP_HEIGHT);var speed=p.getAttribute(Attributes.MOVEMENT_SPEED);
        if(step==null||speed==null)return;
        var id=Copperline.id("spring_anklet");
        if(worn && !step.hasModifier(id)){
            step.addTransientModifier(new AttributeModifier(id,.5,AttributeModifier.Operation.ADD_VALUE));
            speed.addTransientModifier(new AttributeModifier(id,.025,AttributeModifier.Operation.ADD_VALUE));
        }else if(!worn){step.removeModifier(id);speed.removeModifier(id);}
    }
    @SubscribeEvent static void anvil(AnvilUpdateEvent event){
        if(EquipmentProgress.is(event.getLeft())&&EquipmentProgress.is(event.getRight())
                ||FlintlockPistol.is(event.getLeft())&&FlintlockPistol.is(event.getRight()))
            event.setCanceled(true);
    }
    @SubscribeEvent static void grindstone(net.neoforged.neoforge.event.GrindstoneEvent.OnPlaceItem event){
        if(EquipmentProgress.is(event.getTopItem())&&EquipmentProgress.is(event.getBottomItem())
                ||FlintlockPistol.is(event.getTopItem())&&FlintlockPistol.is(event.getBottomItem()))event.setCanceled(true);
    }
}
