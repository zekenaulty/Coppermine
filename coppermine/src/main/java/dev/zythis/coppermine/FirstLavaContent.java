package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.registries.*;

public final class FirstLavaContent {
    static final String MADE_COBBLE_CRUCIBLE = "quarry/made_cobble_crucible";
    static final String FITTED_CRUCIBLE_CORE = "quarry/fitted_crucible_core";
    static final String MADE_LAVA_WELL = "quarry/made_lava_well";
    private FirstLavaContent() {}
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(Registries.BLOCK,"coppermine");
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(Registries.ITEM,"coppermine");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"coppermine");
    public static final DeferredHolder<Block,StoneCrucibleBlock> CRUCIBLE=BLOCKS.register("stone_crucible",
        ()->new StoneCrucibleBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.FURNACE).noOcclusion().lightLevel(s->switch(s.getValue(StoneCrucibleBlock.PHASE)){case 1->8; case 2->12; default->0;})));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<StoneCrucibleEntity>> ENTITY=ENTITIES.register("stone_crucible",
        ()->BlockEntityType.Builder.of(StoneCrucibleEntity::new,CRUCIBLE.get()).build(null));
    public static final DeferredHolder<Item,BlockItem> CRUCIBLE_ITEM=ITEMS.register("stone_crucible",()->new BlockItem(CRUCIBLE.get(),new Item.Properties()){
        @Override public int getMaxStackSize(ItemStack s){return s.has(DataComponents.BLOCK_ENTITY_DATA)?1:super.getMaxStackSize(s);}
    });
    public static final DeferredHolder<Block,CobbleCrucibleBlock> COBBLE_CRUCIBLE=BLOCKS.register("cobble_crucible",
        ()->new CobbleCrucibleBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.FURNACE).strength(3).noOcclusion()
                .lightLevel(s->s.getValue(CobbleCrucibleBlock.ACTIVE)?11:7)));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<CobbleCrucibleEntity>> COBBLE_CRUCIBLE_ENTITY=ENTITIES.register("cobble_crucible",
        ()->BlockEntityType.Builder.of(CobbleCrucibleEntity::new,COBBLE_CRUCIBLE.get()).build(null));
    public static final DeferredHolder<Item,BlockItem> COBBLE_CRUCIBLE_ITEM=ITEMS.register("cobble_crucible",()->new BlockItem(COBBLE_CRUCIBLE.get(),new Item.Properties()){
        @Override public int getMaxStackSize(ItemStack s){return s.has(FanModuleContent.CARGO.get())?1:super.getMaxStackSize(s);}
        @Override public void appendHoverText(ItemStack s,TooltipContext c,List<Component> lines,TooltipFlag f){
            super.appendHoverText(s,c,lines,f);
            lines.add(Component.translatable("block.coppermine.cobble_crucible.hint").withStyle(ChatFormatting.GRAY));
            if(s.has(FanModuleContent.CARGO.get())){
                var tag=s.get(FanModuleContent.CARGO.get()).copyTag();
                CrucibleCore core=CrucibleCore.fromName(tag.getString("Core"));
                if(core!=CrucibleCore.NONE){
                    lines.add(Component.literal("Fitted Core · ").append(core.coreStack().getHoverName()).withStyle(ChatFormatting.AQUA));
                }
                lines.add(Component.translatable("item.coppermine.workshop.packed").withStyle(ChatFormatting.GOLD));
            }
        }
    });
    public static final DeferredHolder<Block,LavaWellBlock> LAVA_WELL=BLOCKS.register("lava_well",
        ()->new LavaWellBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.FURNACE).strength(3.5f).noOcclusion()
                .lightLevel(s->s.getValue(LavaWellBlock.ACTIVE)?13:9)));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<LavaWellEntity>> LAVA_WELL_ENTITY=ENTITIES.register("lava_well",
        ()->BlockEntityType.Builder.of(LavaWellEntity::new,LAVA_WELL.get()).build(null));
    public static final DeferredHolder<Item,BlockItem> LAVA_WELL_ITEM=ITEMS.register("lava_well",()->new BlockItem(LAVA_WELL.get(),new Item.Properties()){
        @Override public int getMaxStackSize(ItemStack s){return s.has(FanModuleContent.CARGO.get())?1:super.getMaxStackSize(s);}
        @Override public void appendHoverText(ItemStack s,TooltipContext c,List<Component> lines,TooltipFlag f){
            super.appendHoverText(s,c,lines,f);
            lines.add(Component.translatable("block.coppermine.lava_well.hint").withStyle(ChatFormatting.GRAY));
            var tag=s.has(FanModuleContent.CARGO.get())?s.get(FanModuleContent.CARGO.get()).copyTag():new net.minecraft.nbt.CompoundTag();
            var core=CrucibleCore.fromName(tag.getString("Core"));
            String heat=LavaWellEntity.HEAT.containsKey(tag.getString("Heat"))?tag.getString("Heat"):LavaWellEntity.DEFAULT_HEAT;
            var heatItem=BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(heat));
            lines.add(Component.translatable("goggles.coppermine.lava_well.source",new ItemStack(core.product()).getHoverName(),new ItemStack(heatItem).getHoverName()).withStyle(ChatFormatting.AQUA));
            lines.add(Component.translatable("tooltip.coppermine.lava_well.rate",
                String.format(java.util.Locale.ROOT,"%.1f",LavaWellEntity.ticksPerBucket(core,heat,64)/20),
                String.format(java.util.Locale.ROOT,"%.1f",LavaWellEntity.ticksPerBucket(core,heat,256)/20)).withStyle(ChatFormatting.GOLD));
            if(tag.getInt("Lava")>0)lines.add(Component.translatable("tooltip.coppermine.lava_well.lava",tag.getInt("Lava")).withStyle(ChatFormatting.GOLD));
        }
    });
    public static final DeferredHolder<Item,CrucibleCore.CoreItem> DEEPSLATE_CORE=ITEMS.register("deepslate_crucible_core",
        ()->new CrucibleCore.CoreItem(CrucibleCore.DEEPSLATE));
    public static final DeferredHolder<Item,CrucibleCore.CoreItem> NETHER_CORE=ITEMS.register("nether_crucible_core",
        ()->new CrucibleCore.CoreItem(CrucibleCore.NETHER));
    public static final DeferredHolder<Item,CrucibleCore.CoreItem> OBSIDIAN_CORE=ITEMS.register("obsidian_crucible_core",
        ()->new CrucibleCore.CoreItem(CrucibleCore.OBSIDIAN));
    public static final DeferredHolder<Item,Item> STARTER=ITEMS.register("fire_starter",()->new Item(new Item.Properties()){
        @Override public void appendHoverText(ItemStack s,TooltipContext c,List<Component> lines,TooltipFlag f){
            lines.add(Component.translatable("item.coppermine.fire_starter.hint").withStyle(ChatFormatting.GRAY));
        }
    });
    public static void register(IEventBus bus){
        BLOCKS.register(bus);ITEMS.register(bus);ENTITIES.register(bus);
        bus.addListener(FirstLavaContent::capabilities);
        bus.addListener((BuildCreativeModeTabContentsEvent e)->{
            if(e.getTabKey()==CreativeModeTabs.FUNCTIONAL_BLOCKS){
                e.accept(CRUCIBLE_ITEM.get());
                e.accept(COBBLE_CRUCIBLE_ITEM.get());
                e.accept(LAVA_WELL_ITEM.get());
                e.accept(DEEPSLATE_CORE.get());
                e.accept(NETHER_CORE.get());
                e.accept(OBSIDIAN_CORE.get());
                e.accept(STARTER.get());
            }
        });
        NeoForge.EVENT_BUS.addListener(FirstLavaContent::crafted);
    }
    private static void capabilities(RegisterCapabilitiesEvent e){
        e.registerBlockEntity(Capabilities.ItemHandler.BLOCK,COBBLE_CRUCIBLE_ENTITY.get(),(be,side)->be.itemPort(side));
        e.registerBlockEntity(Capabilities.FluidHandler.BLOCK,LAVA_WELL_ENTITY.get(),(be,side)->be.tank());
    }
    private static void crafted(PlayerEvent.ItemCraftedEvent e){
        if(e.getEntity() instanceof ServerPlayer p && !(p instanceof FakePlayer) && !p.getAbilities().instabuild && !p.isSpectator()){
            var made=e.getCrafting();
            if(made.is(COBBLE_CRUCIBLE_ITEM.get()) && !Copperline.has(p,MADE_COBBLE_CRUCIBLE)){
                Copperline.record(p,MADE_COBBLE_CRUCIBLE);
            } else if(CrucibleCore.of(made)!=CrucibleCore.NONE && !Copperline.has(p,FITTED_CRUCIBLE_CORE)){
                Copperline.record(p,FITTED_CRUCIBLE_CORE);
            }
        }
    }
}
