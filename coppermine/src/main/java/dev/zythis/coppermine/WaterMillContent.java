package dev.zythis.coppermine;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import java.util.List;

public final class WaterMillContent {
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(Registries.BLOCK,"coppermine");
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(Registries.ITEM,"coppermine");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"coppermine");
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"coppermine");
    public static final DeferredHolder<Block,CompactWaterMillBlock> STANDARD=mill(WaterMillTier.COMPACT), HEAVY=mill(WaterMillTier.HEAVY),
        ADVANCED_COMPACT=mill(WaterMillTier.ADVANCED_COMPACT), ADVANCED_HEAVY=mill(WaterMillTier.ADVANCED_HEAVY),
        INDUSTRIAL_COMPACT=mill(WaterMillTier.INDUSTRIAL_COMPACT), INDUSTRIAL_HEAVY=mill(WaterMillTier.INDUSTRIAL_HEAVY);
    public static final List<DeferredHolder<Block,CompactWaterMillBlock>> MILLS=List.of(STANDARD,HEAVY,ADVANCED_COMPACT,ADVANCED_HEAVY,INDUSTRIAL_COMPACT,INDUSTRIAL_HEAVY);
    /** The same six mills with a generator on the gear train: rotation and FE together. */
    public static final List<DeferredHolder<Block,CompactWaterMillBlock>> DYNAMOS=java.util.Arrays.stream(WaterMillTier.values()).map(t->mill(t,true)).toList();
    public static final List<DeferredHolder<Block,CompactWaterMillBlock>> ALL=java.util.stream.Stream.concat(MILLS.stream(),DYNAMOS.stream()).toList();
    public static String dynamoId(WaterMillTier tier){return tier.id.replace("water_mill","water_dynamo");}
    private static final DeferredHolder<Item,Item> STAGE=part("mill_gear_stage"), FIVE=part("five_stage_gear_train"), SIX=part("six_stage_gear_train");
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<CompactWaterMillEntity>> ENTITY=ENTITIES.register("compact_water_mill",
        ()->BlockEntityType.Builder.of(CompactWaterMillEntity::new,ALL.stream().map(DeferredHolder::get).toArray(Block[]::new)).build(null));
    public static final DeferredHolder<MenuType<?>,MenuType<CompactWaterMillMenu>> MENU=MENUS.register("water_mill_gears",
        ()->IMenuTypeExtension.create(CompactWaterMillMenu::new));
    private WaterMillContent(){}
    static Item gearStage() { return STAGE.get(); }
    private static DeferredHolder<Item,Item> part(String id){return ITEMS.register(id,()->new Item(new Item.Properties()));}
    private static DeferredHolder<Block,CompactWaterMillBlock> mill(WaterMillTier tier){return mill(tier,false);}
    private static DeferredHolder<Block,CompactWaterMillBlock> mill(WaterMillTier tier,boolean dynamo){
        String id=dynamo?dynamoId(tier):tier.id;
        var block=BLOCKS.register(id,()->new CompactWaterMillBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.BARREL).strength(3).noOcclusion(),tier,dynamo));
        ITEMS.register(id,()->new BlockItem(block.get(),new Item.Properties()){
            @Override public int getMaxStackSize(ItemStack stack){
                return CompactWaterMillEntity.carriedRpm(stack)>0||CompactWaterMillEntity.carriedReverse(stack)?1:super.getMaxStackSize(stack);
            }
            @Override public void appendHoverText(ItemStack stack,TooltipContext ctx,List<Component> lines,TooltipFlag flag){
                super.appendHoverText(stack,ctx,lines,flag);
                int rpm=CompactWaterMillEntity.carriedRpm(stack);
                if(rpm>0)lines.add(Component.translatable("item.coppermine.water_mill.set",rpm).withStyle(ChatFormatting.AQUA));
                if(CompactWaterMillEntity.carriedReverse(stack))lines.add(Component.translatable("item.coppermine.water_mill.reversed").withStyle(ChatFormatting.AQUA));
                lines.add(Component.translatable("item.coppermine.water_mill.controls").withStyle(ChatFormatting.GRAY));
                lines.add(Component.translatable("item.coppermine.water_mill."+(tier.sealed?"sealed":"flow")).withStyle(ChatFormatting.GRAY));
                lines.add(Component.translatable("item.coppermine.water_mill."+tier.key).withStyle(ChatFormatting.GRAY));
                lines.add(Component.translatable("item.coppermine.water_mill.rated",Math.round(CompactWaterMillEntity.ratedCapacity(tier))).withStyle(ChatFormatting.DARK_AQUA));
                if(dynamo)lines.add(Component.translatable("item.coppermine.water_dynamo.fe",CompactWaterMillEntity.fePerTick(tier)).withStyle(ChatFormatting.DARK_AQUA));
            }
        });
        return block;
    }
    static void register(IEventBus bus){
        BLOCKS.register(bus);ITEMS.register(bus);ENTITIES.register(bus);MENUS.register(bus);
        bus.addListener(WaterMillContent::creative);
    }
    private static void creative(BuildCreativeModeTabContentsEvent e){
        if(e.getTabKey()==CreativeModeTabs.FUNCTIONAL_BLOCKS)for(var mill:ALL)e.accept(mill.get());
        if(e.getTabKey()==CreativeModeTabs.INGREDIENTS){e.accept(STAGE.get());e.accept(FIVE.get());e.accept(SIX.get());}
    }
}
