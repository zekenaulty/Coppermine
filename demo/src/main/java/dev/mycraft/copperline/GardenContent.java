package dev.mycraft.copperline;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.*;

/** Crop Pot, Tree Pot and the Gardener Golem that tends them. */
public final class GardenContent {
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(Registries.BLOCK,"mycraft");
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(Registries.ITEM,"mycraft");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"mycraft");

    public static final DeferredHolder<Block,GardenPotBlock> CROP_POT=BLOCKS.register("crop_pot",
        ()->new GardenPotBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.TERRACOTTA).strength(1.5f).noOcclusion(),false));
    public static final DeferredHolder<Block,GardenPotBlock> TREE_POT=BLOCKS.register("tree_pot",
        ()->new GardenPotBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.MUD_BRICKS).strength(2f).noOcclusion(),true));
    public static final DeferredHolder<Block,GardenerGolemBlock> GARDENER=BLOCKS.register("gardener_golem",
        ()->new GardenerGolemBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK).strength(3).noOcclusion()));

    public static final DeferredHolder<Item,BlockItem> CROP_POT_ITEM=ITEMS.register("crop_pot",()->new BlockItem(CROP_POT.get(),new Item.Properties()));
    public static final DeferredHolder<Item,BlockItem> TREE_POT_ITEM=ITEMS.register("tree_pot",()->new BlockItem(TREE_POT.get(),new Item.Properties()));
    public static final DeferredHolder<Item,BlockItem> GARDENER_ITEM=ITEMS.register("gardener_golem",()->new BlockItem(GARDENER.get(),new Item.Properties()){
        @Override public int getMaxStackSize(ItemStack s){return s.has(FanModuleContent.CARGO.get())?1:super.getMaxStackSize(s);}
    });

    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<GardenPotEntity>> POT_ENTITY=ENTITIES.register("garden_pot",
        ()->BlockEntityType.Builder.of(GardenPotEntity::new,CROP_POT.get(),TREE_POT.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<GardenerGolemEntity>> GARDENER_ENTITY=ENTITIES.register("gardener_golem",
        ()->BlockEntityType.Builder.of(GardenerGolemEntity::new,GARDENER.get()).build(null));

    private GardenContent(){}
    public static void register(IEventBus bus){
        BLOCKS.register(bus);ITEMS.register(bus);ENTITIES.register(bus);
        bus.addListener(GardenContent::creative);
    }
    private static void creative(BuildCreativeModeTabContentsEvent e){
        if(e.getTabKey()==CreativeModeTabs.FUNCTIONAL_BLOCKS)for(var i:List.of(CROP_POT_ITEM,TREE_POT_ITEM,GARDENER_ITEM))e.accept(i.get());
    }

    /** The Gardener has no settings yet: using it reports what it is doing. */
    public static final class GardenerGolemBlock extends AbstractMechanicalGolemBlock implements com.simibubi.create.foundation.block.IBE<GardenerGolemEntity>{
        public GardenerGolemBlock(Properties p){super(p);}
        @Override public Class<GardenerGolemEntity> getBlockEntityClass(){return GardenerGolemEntity.class;}
        @Override public BlockEntityType<? extends GardenerGolemEntity> getBlockEntityType(){return GARDENER_ENTITY.get();}
        @Override protected void openGolemMenu(ServerPlayer p,BlockPos pos,AbstractMechanicalGolemEntity golem){p.displayClientMessage(golem.quickStatus(),false);}
        @Override protected List<ItemStack> getDrops(BlockState s,net.minecraft.world.level.storage.loot.LootParams.Builder ctx){
            var out=new ItemStack(this);
            if(ctx.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY) instanceof GardenerGolemEntity e)out.applyComponents(e.collectComponents());
            return List.of(out);
        }
    }
}
