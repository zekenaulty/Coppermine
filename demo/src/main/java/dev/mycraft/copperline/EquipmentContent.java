package dev.mycraft.copperline;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class EquipmentContent {
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(Registries.ITEM,"mycraft");
    private static final DeferredRegister<ArmorMaterial> MATERIALS=DeferredRegister.create(Registries.ARMOR_MATERIAL,"mycraft");
    private static final DeferredRegister<net.minecraft.world.item.crafting.RecipeSerializer<?>> SERIALIZERS=DeferredRegister.create(Registries.RECIPE_SERIALIZER,"mycraft");
    public static final Supplier<net.minecraft.world.item.crafting.RecipeSerializer<EquipmentAssemblyRecipe>> ASSEMBLY=
            SERIALIZERS.register("equipment_assembly",EquipmentAssemblyRecipe.Serializer::new);
    public static final Holder<ArmorMaterial> COPPER=MATERIALS.register("clockwork",()->new ArmorMaterial(
            Map.of(ArmorItem.Type.HELMET,2,ArmorItem.Type.CHESTPLATE,5,ArmorItem.Type.LEGGINGS,4,ArmorItem.Type.BOOTS,1,ArmorItem.Type.BODY,5),
            12,SoundEvents.ARMOR_EQUIP_IRON,()->Ingredient.of(Items.COPPER_INGOT),
            List.of(new ArmorMaterial.Layer(ResourceLocation.withDefaultNamespace("iron"))),0,0));
    public static final Supplier<Item> HELMET=armor("clockwork_helmet",ArmorItem.Type.HELMET,220);
    public static final Supplier<Item> CHEST=armor("clockwork_chestplate",ArmorItem.Type.CHESTPLATE,320);
    public static final Supplier<Item> LEGS=armor("clockwork_leggings",ArmorItem.Type.LEGGINGS,300);
    public static final Supplier<Item> BOOTS=armor("clockwork_boots",ArmorItem.Type.BOOTS,260);
    public static final Supplier<Item> HARNESS=ITEMS.register("rotor_harness",()->new GearItem(true));
    public static final Supplier<Item> ANKLET=ITEMS.register("spring_anklet",()->new GearItem(false));
    public static final Supplier<Item> LENS=ITEMS.register("survey_lens",()->new GearItem(false));
    public static final Supplier<Item> CELL=ITEMS.register("spring_cell",()->new BatteryItem(1));
    public static final Supplier<Item> CELL_MATRIX=ITEMS.register("spring_cell_matrix",()->new BatteryItem(2));
    public static final Supplier<Item> CELL_CORE=ITEMS.register("spring_cell_core",()->new BatteryItem(3));
    public static final Supplier<Item> PLATE=ITEMS.register("armor_laminate",()->new Fitting("laminate"));
    public static final Supplier<Item> GOVERNOR=ITEMS.register("flight_governor",()->new Fitting("governor"));
    public static final Supplier<Item> CAPACITOR=ITEMS.register("spring_expander",()->new Fitting("capacity"));
    private static Supplier<Item> armor(String name,ArmorItem.Type type,int durability){
        return ITEMS.register(name,()->new Armor(type,durability));
    }
    static void register(IEventBus bus){
        ITEMS.register(bus);MATERIALS.register(bus);SERIALIZERS.register(bus);
        FlightHarness.register(bus);
        bus.addListener((FMLCommonSetupEvent e)->{
            if(ModList.get().isLoaded("curios"))e.enqueueWork(()->EquipmentCurios.register());
        });
        bus.addListener((BuildCreativeModeTabContentsEvent e)->{
            if(e.getTabKey()==CreativeModeTabs.COMBAT || e.getTabKey()==CreativeModeTabs.TOOLS_AND_UTILITIES)
                for(var item:List.of(HELMET,CHEST,LEGS,BOOTS,HARNESS,ANKLET,LENS,CELL,CELL_MATRIX,CELL_CORE,PLATE,GOVERNOR,CAPACITOR))e.accept(item.get());
        });
    }
    public static ItemStack accessory(LivingEntity wearer,Item item){
        if(ModList.get().isLoaded("curios")){
            var stack=EquipmentCurios.find(wearer,item);if(!stack.isEmpty())return stack;
        }
        for(var slot:List.of(EquipmentSlot.CHEST,EquipmentSlot.OFFHAND)){
            var stack=wearer.getItemBySlot(slot);if(stack.is(item))return stack;
        }
        return ItemStack.EMPTY;
    }
    public static boolean renderHarness(LivingEntity wearer){
        return !ModList.get().isLoaded("curios") || EquipmentCurios.visible(wearer);
    }
    public static final class Armor extends ArmorItem {
        Armor(Type type,int durability){super(COPPER,type,new Properties().durability(durability));}
        @Override public <T extends LivingEntity> int damageItem(ItemStack stack,int damage,T wearer,Consumer<Item> broken){
            return Math.min(damage,Math.max(0,stack.getMaxDamage()-1-stack.getDamageValue()));
        }
        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag){
            EquipmentProgress.tooltip(stack,lines);
        }
    }
    public static class GearItem extends Item {
        private final boolean harness;
        GearItem(boolean harness){super(new Properties().stacksTo(1).durability(300));this.harness=harness;}
        @Override public boolean isValidRepairItem(ItemStack stack,ItemStack material){return material.is(Items.COPPER_INGOT);}
        @Override public EquipmentSlot getEquipmentSlot(ItemStack stack){return harness?EquipmentSlot.CHEST:null;}
        @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){
            var stack=player.getItemInHand(hand);
            if(!harness || !player.getItemBySlot(EquipmentSlot.CHEST).isEmpty())return InteractionResultHolder.pass(stack);
            if(!level.isClientSide){player.setItemSlot(EquipmentSlot.CHEST,stack.copyWithCount(1));stack.consume(1,player);}
            return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
        }
        @Override public <T extends LivingEntity> int damageItem(ItemStack stack,int damage,T wearer,Consumer<Item> broken){
            return Math.min(damage,Math.max(0,stack.getMaxDamage()-1-stack.getDamageValue()));
        }
        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag){
            EquipmentProgress.tooltip(stack,lines);
            if(harness)lines.add(Component.literal("Equip in Back or an empty chest slot. G engages; V changes speed; X descends.").withStyle(ChatFormatting.GRAY));
        }
    }
    public static final class BatteryItem extends Item {
        final int tier;
        BatteryItem(int tier){super(new Properties().stacksTo(1));this.tier=tier;}
        @Override public boolean isBarVisible(ItemStack stack){return true;}
        @Override public int getBarWidth(ItemStack stack){return Math.round(13f*DriveBattery.charge(stack)/DriveBattery.capacity(stack));}
        @Override public int getBarColor(ItemStack stack){return 0xdca64b;}
        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag){
            lines.add(Component.literal("Tier "+tier+" · "+DriveBattery.charge(stack)+"/"+DriveBattery.capacity(stack)+" drive units"));
            lines.add(Component.literal("Wind at a powered refinery's Toolmaking bench."));
        }
    }
    public static final class Fitting extends Item {
        final String kind;
        Fitting(String kind){super(new Properties());this.kind=kind;}
    }
    private EquipmentContent(){}
}
