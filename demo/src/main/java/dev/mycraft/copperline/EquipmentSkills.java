package dev.mycraft.copperline;

import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.AnvilUpdateEvent;

@EventBusSubscriber(modid="mycraft")
public final class EquipmentSkills {
    @SubscribeEvent static void modifiers(ItemAttributeModifierEvent event){
        var stack=event.getItemStack();
        if(!(stack.getItem() instanceof EquipmentContent.Armor armor))return;
        if(EquipmentProgress.worn(stack)){event.clearModifiers();return;}
        double bonus=Math.min(CopperlineConfig.gearArmorCap(),Math.sqrt(EquipmentProgress.units(stack))*.18+EquipmentProgress.fitted(stack,"laminate")*.25);
        if(bonus>0)event.addModifier(Attributes.ARMOR,
                new AttributeModifier(Copperline.id("gear_armor_"+armor.getType().getName()),bonus,AttributeModifier.Operation.ADD_VALUE),
                EquipmentSlotGroup.bySlot(armor.getEquipmentSlot()));
        int tier=EquipmentProgress.data(stack).getInt("CoreTier");
        if(tier>0)event.addModifier(Attributes.ARMOR_TOUGHNESS,
                new AttributeModifier(Copperline.id("gear_toughness_"+armor.getType().getName()),Math.min(2,tier*.4),AttributeModifier.Operation.ADD_VALUE),
                EquipmentSlotGroup.bySlot(armor.getEquipmentSlot()));
    }
    @SubscribeEvent static void protection(LivingDamageEvent.Post event){
        if(!(event.getEntity() instanceof ServerPlayer p)||!(event.getSource().getEntity() instanceof Enemy)
                ||event.getNewDamage()<=0 || p.isCreative() || p.isSpectator())return;
        for(var gear:p.getArmorSlots())if(!EquipmentProgress.worn(gear))
            EquipmentProgress.experience(gear,"Protection",(int)Math.min(8,Math.ceil(event.getNewDamage())));
    }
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
