package dev.zythis.coppermine;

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

/** Crop Pot, Tree Pot and the Gardener Golem that tends them, with their screens, ports and ghost-slot packet. */
public final class GardenContent {
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(Registries.BLOCK,"coppermine");
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(Registries.ITEM,"coppermine");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"coppermine");
    private static final DeferredRegister<net.minecraft.world.inventory.MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"coppermine");
    public static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>,net.minecraft.world.inventory.MenuType<GardenPotMenu>> POT_MENU=
        MENUS.register("garden_pot",()->net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(GardenPotMenu::new));
    public static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>,net.minecraft.world.inventory.MenuType<GardenerGolemMenu>> GARDENER_MENU=
        MENUS.register("gardener_golem",()->net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(GardenerGolemMenu::new));

    public static final DeferredHolder<Block,GardenPotBlock> CROP_POT=BLOCKS.register("crop_pot",
        ()->new GardenPotBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.TERRACOTTA).strength(1.5f).noOcclusion(),false));
    public static final DeferredHolder<Block,GardenPotBlock> TREE_POT=BLOCKS.register("tree_pot",
        ()->new GardenPotBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.MUD_BRICKS).strength(2f).noOcclusion(),true));
    public static final DeferredHolder<Block,GardenerGolemBlock> GARDENER=BLOCKS.register("gardener_golem",
        ()->new GardenerGolemBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK).strength(3).noOcclusion()));

    public static final DeferredHolder<Item,BlockItem> CROP_POT_ITEM=ITEMS.register("crop_pot",()->new BlockItem(CROP_POT.get(),new Item.Properties()));
    public static final DeferredHolder<Item,BlockItem> TREE_POT_ITEM=ITEMS.register("tree_pot",()->new BlockItem(TREE_POT.get(),new Item.Properties()));
    public static final DeferredHolder<Item,BlockItem> GARDENER_ITEM=ITEMS.register("gardener_golem",()->new GolemBlockItem(GARDENER.get()));

    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<GardenPotEntity>> POT_ENTITY=ENTITIES.register("garden_pot",
        ()->BlockEntityType.Builder.of(GardenPotEntity::new,CROP_POT.get(),TREE_POT.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<GardenerGolemEntity>> GARDENER_ENTITY=ENTITIES.register("gardener_golem",
        ()->BlockEntityType.Builder.of(GardenerGolemEntity::new,GARDENER.get()).build(null));

    private GardenContent(){}
    public static void register(IEventBus bus){
        BLOCKS.register(bus);ITEMS.register(bus);ENTITIES.register(bus);MENUS.register(bus);
        bus.addListener(GardenContent::creative);
        bus.addListener((net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent e)->{
            e.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,POT_ENTITY.get(),(pot,side)->pot.automation);
            e.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK,POT_ENTITY.get(),(pot,side)->pot.waterPort);
            e.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,GARDENER_ENTITY.get(),(g,side)->g.workstationIntake());
        });
        bus.addListener((net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent e)->
            e.registrar("1").playToServer(GardenGhostPayload.TYPE,GardenGhostPayload.CODEC,GardenGhostPayload::handle));
    }
    private static void creative(BuildCreativeModeTabContentsEvent e){
        if(e.getTabKey()==CreativeModeTabs.FUNCTIONAL_BLOCKS)for(var i:List.of(CROP_POT_ITEM,TREE_POT_ITEM,GARDENER_ITEM))e.accept(i.get());
    }

    /** The gardener screen shows its tools and work. Each pot holds its own planting request. */
    public static final class GardenerGolemBlock extends AbstractMechanicalGolemBlock implements com.simibubi.create.foundation.block.IBE<GardenerGolemEntity>{
        public GardenerGolemBlock(Properties p){super(p);}
        @Override public Class<GardenerGolemEntity> getBlockEntityClass(){return GardenerGolemEntity.class;}
        @Override public BlockEntityType<? extends GardenerGolemEntity> getBlockEntityType(){return GARDENER_ENTITY.get();}
        @Override public void setPlacedBy(net.minecraft.world.level.Level level,BlockPos pos,BlockState state,net.minecraft.world.entity.LivingEntity placer,ItemStack stack){
            super.setPlacedBy(level,pos,state,placer,stack);
            if(placer instanceof ServerPlayer p&&level.getBlockEntity(pos) instanceof GardenerGolemEntity gardener)gardener.learnFittings(p);
        }
        @Override protected void openGolemMenu(ServerPlayer p,BlockPos pos,AbstractMechanicalGolemEntity golem){
            var g=(GardenerGolemEntity)golem;g.learnFittings(p);p.openMenu(new net.minecraft.world.SimpleMenuProvider((id,inv,who)->new GardenerGolemMenu(id,inv,g),g.getName()),pos);
        }
        @Override protected List<ItemStack> getDrops(BlockState s,net.minecraft.world.level.storage.loot.LootParams.Builder ctx){
            var out=new ItemStack(this);
            if(ctx.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY) instanceof GardenerGolemEntity e)out.applyComponents(e.collectComponents());
            return List.of(out);
        }
    }
}
