package dev.zythis.coppermine;

import net.minecraft.core.registries.Registries;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

public final class AdvancedWorksContent {
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(Registries.BLOCK,"coppermine");
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(Registries.ITEM,"coppermine");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"coppermine");
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"coppermine");
    public static final DeferredHolder<Block,AdvancedRefineryBlock> REFINERY=BLOCKS.register("advanced_refinery",()->new AdvancedRefineryBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK).strength(4).noOcclusion()));
    public static final DeferredHolder<Item,Item> WORKS=ITEMS.register("refinery_works",()->new Item(new Item.Properties()));
    private static DeferredHolder<Item,CogCoreItem> core(String id,int credits) {
        return ITEMS.register(id,()->new CogCoreItem(credits));
    }
    public static final java.util.List<DeferredHolder<Item,CogCoreItem>> COG_CORES=java.util.List.of(
        core("drive_cog_core",1), core("compound_cog_core",2), core("precision_cog_core",4), core("industrial_cog_core",8));
    public static final DeferredHolder<Item,BlockItem> REFINERY_ITEM=ITEMS.register("advanced_refinery",()->new BlockItem(REFINERY.get(),new Item.Properties()){
        @Override public int getMaxStackSize(ItemStack s){return s.has(FanModuleContent.CARGO.get())?1:super.getMaxStackSize(s);}
        @Override public void appendHoverText(ItemStack s,TooltipContext c,java.util.List<net.minecraft.network.chat.Component> lines,TooltipFlag f){
            lines.add(net.minecraft.network.chat.Component.translatable("tooltip.coppermine.advanced_refinery.summary"));
            if(RefineryHallJob.packed(s))lines.add(net.minecraft.network.chat.Component.literal(RefineryHallJob.PLACE_FIRST)
                    .withStyle(net.minecraft.ChatFormatting.GOLD));
            if(c.registries()!=null){
                var pool=RefineryFluidPool.inspectItem(s,c.registries());
                if(pool!=null&&(pool.tanks()>0||pool.usedVolume()>0)){
                    lines.add(net.minecraft.network.chat.Component.literal(String.format(java.util.Locale.ROOT,
                        "Fluid pool: %,d / %,d mB · %d/%d types · %d/%d tanks",
                        pool.usedVolume(),pool.totalCapacity(),pool.usedTypes(),pool.maxTypes(),pool.tanks(),pool.maxTanks()))
                        .withStyle(net.minecraft.ChatFormatting.AQUA));
                }
            }
        }
    });
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<AdvancedRefineryEntity>> REFINERY_ENTITY=ENTITIES.register("advanced_refinery",()->BlockEntityType.Builder.of(AdvancedRefineryEntity::new,REFINERY.get()).build(null));
    public static final DeferredHolder<MenuType<?>,MenuType<AdvancedRefineryMenu>> PLANT_MENU=MENUS.register("advanced_refinery",()->IMenuTypeExtension.create(AdvancedRefineryMenu::new));
    public static void openPlant(ServerPlayer p,AdvancedRefineryEntity e){openPlant(p,e,AdvancedRefineryMenu.PLANT);}
    /** Open the Plant screen on one of its tabs ({@link AdvancedRefineryMenu#PLANT}, KILN or SMELT). */
    public static void openPlant(ServerPlayer p,AdvancedRefineryEntity e,int view){
        p.openMenu(new StationMenuProvider((id,inv,user)->{var m=new AdvancedRefineryMenu(id,inv,e);m.view=view;return m;},net.minecraft.network.chat.Component.translatable("block.coppermine.advanced_refinery")),
            buf->{buf.writeBlockPos(e.getBlockPos());buf.writeByte(view);});
    }
    public static void register(IEventBus bus){BLOCKS.register(bus);ITEMS.register(bus);ENTITIES.register(bus);MENUS.register(bus);bus.addListener(AdvancedWorksContent::ports);bus.addListener(AdvancedWorksContent::creative);}
    private static void ports(RegisterCapabilitiesEvent e){
        e.registerBlockEntity(Capabilities.ItemHandler.BLOCK,REFINERY_ENTITY.get(),(be,d)->be.itemPort(d));
        e.registerBlockEntity(Capabilities.FluidHandler.BLOCK,REFINERY_ENTITY.get(),(be,d)->be.fluidPort());
    }
    private static void creative(BuildCreativeModeTabContentsEvent e){if(e.getTabKey()==CreativeModeTabs.FUNCTIONAL_BLOCKS){e.accept(REFINERY_ITEM.get());e.accept(WORKS.get());for(var core:COG_CORES)e.accept(core.get());}}
}
