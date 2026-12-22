package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.*;

public final class RefinerContent{
    private RefinerContent(){}
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(Registries.BLOCK,"coppermine");
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(Registries.ITEM,"coppermine");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"coppermine");
    static BlockBehaviour.Properties caseProperties(){return BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK).strength(3).noOcclusion();}
    public static final DeferredHolder<Block,MillingColumnBlock> MILLING_COLUMN=BLOCKS.register("milling_column",()->new MillingColumnBlock(caseProperties()));
    public static final DeferredHolder<Block,RollCrusherBlock> ROLL_CRUSHER=BLOCKS.register("paired_roll_crusher",()->new RollCrusherBlock(caseProperties()));
    public static final DeferredHolder<Block,QuarryRefineryBlock> QUARRY_REFINERY=BLOCKS.register("quarry_refinery",()->new QuarryRefineryBlock(caseProperties()));
    public static final DeferredHolder<Item,RefineryMesh.MeshItem> FIBER_MESH=ITEMS.register("fiber_mesh",()->new RefineryMesh.MeshItem(RefineryMesh.FIBER));
    public static final DeferredHolder<Item,RefineryMesh.MeshItem> COPPER_MESH=ITEMS.register("copper_mesh",()->new RefineryMesh.MeshItem(RefineryMesh.COPPER));
    public static final DeferredHolder<Item,RefineryMesh.MeshItem> BRASS_MESH=ITEMS.register("brass_mesh",()->new RefineryMesh.MeshItem(RefineryMesh.BRASS));
    public static final DeferredHolder<Item,RefineryMesh.MeshItem> IRON_MESH=ITEMS.register("iron_mesh",()->new RefineryMesh.MeshItem(RefineryMesh.IRON));
    public static final DeferredHolder<Item,RefineryMesh.MeshItem> GOLD_MESH=ITEMS.register("gold_mesh",()->new RefineryMesh.MeshItem(RefineryMesh.GOLD));
    public static final DeferredHolder<Item,RefineryMesh.MeshItem> DIAMOND_MESH=ITEMS.register("diamond_mesh",()->new RefineryMesh.MeshItem(RefineryMesh.DIAMOND));
    public static final DeferredHolder<Item,RefineryMesh.MeshItem> NETHERITE_MESH=ITEMS.register("netherite_mesh",()->new RefineryMesh.MeshItem(RefineryMesh.NETHERITE));
    /** Netherite gravel's rare find (#430): nine craft one Ancient Debris, which smelts and alloys as vanilla's does. */
    public static final DeferredHolder<Item,Item> NETHERITE_FLECK=ITEMS.register("netherite_fleck",()->new Item(new Item.Properties().fireResistant()));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<MillingColumnEntity>> COLUMN_ENTITY=ENTITIES.register("milling_column",()->BlockEntityType.Builder.of(MillingColumnEntity::new,MILLING_COLUMN.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<RollCrusherEntity>> CRUSHER_ENTITY=ENTITIES.register("paired_roll_crusher",()->BlockEntityType.Builder.of(RollCrusherEntity::new,ROLL_CRUSHER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<QuarryRefineryEntity>> REFINERY_ENTITY=ENTITIES.register("quarry_refinery",()->BlockEntityType.Builder.of(QuarryRefineryEntity::new,QUARRY_REFINERY.get()).build(null));
    static{
        ITEMS.register("paired_roll_crusher",()->new RollCrusherItem(ROLL_CRUSHER.get(),new Item.Properties()));
        ITEMS.register("milling_column",()->housingItem(MILLING_COLUMN.get(),"item.coppermine.milling_column.hint"));
        ITEMS.register("quarry_refinery",()->housingItem(QUARRY_REFINERY.get(),"item.coppermine.quarry_refinery.hint"));
    }
    private static BlockItem housingItem(Block block,String hint){
        return new BlockItem(block,new Item.Properties()){
            @Override public int getMaxStackSize(ItemStack s){return s.has(FanModuleContent.CARGO.get())?1:super.getMaxStackSize(s);}
            @Override public void appendHoverText(ItemStack s,TooltipContext ctx,List<Component> lines,TooltipFlag f){
                super.appendHoverText(s,ctx,lines,f);lines.add(Component.translatable(hint));
                if(getBlock() instanceof QuarryRefineryBlock){
                    lines.add(Component.translatable("integration.coppermine.mastery.quarry_fines"));
                    lines.add(Component.translatable("item.coppermine.works.observe"));
                }
                if(s.has(FanModuleContent.CARGO.get()))lines.add(Component.translatable("item.coppermine.workshop.packed"));
            }
        };
    }
    public static void register(IEventBus b){BLOCKS.register(b);ITEMS.register(b);ENTITIES.register(b);b.addListener(RefinerContent::ports);b.addListener(RefinerContent::tab);}
    private static void tab(BuildCreativeModeTabContentsEvent e){if(e.getTabKey()==CreativeModeTabs.FUNCTIONAL_BLOCKS){e.accept(MILLING_COLUMN.get());e.accept(ROLL_CRUSHER.get());e.accept(QUARRY_REFINERY.get());e.accept(FIBER_MESH.get());e.accept(IRON_MESH.get());e.accept(COPPER_MESH.get());e.accept(BRASS_MESH.get());e.accept(GOLD_MESH.get());e.accept(DIAMOND_MESH.get());e.accept(NETHERITE_MESH.get());}
        if(e.getTabKey()==CreativeModeTabs.INGREDIENTS)e.accept(NETHERITE_FLECK.get());}
    private static void ports(RegisterCapabilitiesEvent e){
        e.registerBlockEntity(Capabilities.ItemHandler.BLOCK,COLUMN_ENTITY.get(),(be,d)->be.itemPort(d));
        e.registerBlockEntity(Capabilities.ItemHandler.BLOCK,CRUSHER_ENTITY.get(),(be,d)->be.itemPort(d));
        e.registerBlockEntity(Capabilities.ItemHandler.BLOCK,REFINERY_ENTITY.get(),(be,d)->be.itemPort(d));
    }
}
