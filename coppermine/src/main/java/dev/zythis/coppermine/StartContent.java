package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.registries.*;

/**
 * Early tools for the Copperline starts: the Stone Hammer, which breaks stone and cobble down to gravel and gravel
 * down to sand (the first step towards dirt), and the Spring, an infinite water source for worlds without one.
 */
@EventBusSubscriber(modid="coppermine")
public final class StartContent {
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(Registries.BLOCK,"coppermine");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"coppermine");
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(Registries.ITEM,"coppermine");
    public static final TagKey<Block> HAMMER_MINEABLE=TagKey.create(Registries.BLOCK,Copperline.id("mineable/hammer"));

    public static final DeferredHolder<Item,DiggerItem> STONE_HAMMER=ITEMS.register("stone_hammer",
        ()->new DiggerItem(Tiers.STONE,HAMMER_MINEABLE,new Item.Properties().attributes(DiggerItem.createAttributes(Tiers.STONE,2f,-3.2f))));
    public static final DeferredHolder<Block,SpringBlock> SPRING=BLOCKS.register("spring",
        ()->new SpringBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.MOSSY_STONE_BRICKS).strength(2f,6f)));
    public static final DeferredHolder<Item,BlockItem> SPRING_ITEM=ITEMS.register("spring",()->new BlockItem(SPRING.get(),new Item.Properties()));

    public static final DeferredHolder<Block,CobbleforgeBlock> COBBLEFORGE=BLOCKS.register("cobbleforge",CobbleforgeBlock::new);
    public static final DeferredHolder<Item,BlockItem> COBBLEFORGE_ITEM=ITEMS.register("cobbleforge",()->new BlockItem(COBBLEFORGE.get(),new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<CobbleforgeEntity>> COBBLEFORGE_ENTITY=ENTITIES.register("cobbleforge",
        ()->BlockEntityType.Builder.of(CobbleforgeEntity::new,COBBLEFORGE.get()).build(null));

    private StartContent(){}
    public static void register(IEventBus bus){
        BLOCKS.register(bus);ITEMS.register(bus);ENTITIES.register(bus);SurveyStructure.register(bus);
        bus.addListener(StartContent::capabilities);
        bus.addListener((BuildCreativeModeTabContentsEvent e)->{
            if(e.getTabKey()==CreativeModeTabs.TOOLS_AND_UTILITIES)e.accept(STONE_HAMMER.get());
            if(e.getTabKey()==CreativeModeTabs.FUNCTIONAL_BLOCKS){
                e.accept(SPRING_ITEM.get());
                e.accept(COBBLEFORGE_ITEM.get());
            }
        });
    }

    /** What a hammer turns a block's drop into: one step down the stone, gravel, sand chain. */
    static Item hammered(BlockState state){
        if(state.is(Blocks.STONE)||state.is(Blocks.COBBLESTONE)||state.is(COBBLEFORGE.get())||state.is(Blocks.DEEPSLATE)||state.is(Blocks.COBBLED_DEEPSLATE))return Items.GRAVEL;
        if(state.is(Blocks.GRAVEL))return Items.SAND;
        return null;
    }
    @SubscribeEvent
    static void hammer(BlockDropsEvent event){
        if(!event.getTool().is(STONE_HAMMER.get()))return;
        var into=hammered(event.getState());if(into==null)return;
        for(var drop:event.getDrops())drop.setItem(new ItemStack(into,drop.getItem().getCount()));
    }

    // ---------------- the Spring ----------------
    /** Endless water: fills buckets and bottles, and Create pipes can draw from any side. */
    public static final class SpringBlock extends Block {
        public SpringBlock(Properties p){super(p);}
        @Override protected ItemInteractionResult useItemOn(ItemStack s,BlockState state,Level l,BlockPos pos,Player p,InteractionHand hand,BlockHitResult hit){
            ItemStack filled=s.is(Items.BUCKET)?new ItemStack(Items.WATER_BUCKET):s.is(Items.GLASS_BOTTLE)?PotionContents.createItemStack(Items.POTION,Potions.WATER):ItemStack.EMPTY;
            if(filled.isEmpty())return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if(!l.isClientSide){
                p.setItemInHand(hand,ItemUtils.createFilledResult(s,p,filled));
                l.playSound(null,pos,s.is(Items.BUCKET)?SoundEvents.BUCKET_FILL:SoundEvents.BOTTLE_FILL,SoundSource.BLOCKS,1f,1f);
            }
            return ItemInteractionResult.sidedSuccess(l.isClientSide);
        }
    }
    /** Hands out water forever and accepts nothing. */
    static final IFluidHandler ENDLESS_WATER=new IFluidHandler(){
        public int getTanks(){return 1;}
        public FluidStack getFluidInTank(int tank){return new FluidStack(Fluids.WATER,Integer.MAX_VALUE);}
        public int getTankCapacity(int tank){return Integer.MAX_VALUE;}
        public boolean isFluidValid(int tank,FluidStack s){return false;}
        public int fill(FluidStack s,FluidAction a){return 0;}
        public FluidStack drain(FluidStack s,FluidAction a){return s.getFluid()==Fluids.WATER?new FluidStack(Fluids.WATER,s.getAmount()):FluidStack.EMPTY;}
        public FluidStack drain(int n,FluidAction a){return n<=0?FluidStack.EMPTY:new FluidStack(Fluids.WATER,n);}
    };
    private static void capabilities(RegisterCapabilitiesEvent e){
        e.registerBlock(Capabilities.FluidHandler.BLOCK,(level,pos,state,be,side)->ENDLESS_WATER,SPRING.get());
    }
}
