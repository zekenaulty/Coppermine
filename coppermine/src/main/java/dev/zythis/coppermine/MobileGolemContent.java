package dev.zythis.coppermine;

import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.*;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class MobileGolemContent {
    private static final DeferredRegister<EntityType<?>> ENTITIES=DeferredRegister.create(Registries.ENTITY_TYPE,"coppermine");
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"coppermine");
    public static final Supplier<EntityType<MobileGolem>> TYPE=ENTITIES.register("mobile_golem",()->EntityType.Builder.<MobileGolem>of(MobileGolem::new,MobCategory.MISC)
            .sized(.55f,.85f).clientTrackingRange(8).updateInterval(2).build("coppermine:mobile_golem"));
    public static final Supplier<MenuType<GolemMobilityMenu>> MENU=MENUS.register("golem_mobility",()->IMenuTypeExtension.create(GolemMobilityMenu::new));
    static void register(IEventBus bus){ENTITIES.register(bus);MENUS.register(bus);bus.addListener((EntityAttributeCreationEvent e)->e.put(TYPE.get(),MobileGolem.attributes().build()));}
    private MobileGolemContent(){}
}
