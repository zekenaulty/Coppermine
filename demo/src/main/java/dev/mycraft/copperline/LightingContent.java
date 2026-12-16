package dev.mycraft.copperline;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Red alloy wire and the electric lights it powers. */
public final class LightingContent {
    private LightingContent() {}

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, "mycraft");
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "mycraft");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "mycraft");

    public static final DeferredHolder<Block, RedAlloyWireBlock> WIRE = BLOCKS.register("red_alloy_wire",
            () -> new RedAlloyWireBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.REDSTONE_WIRE).noCollission().instabreak()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RedAlloyWireEntity>> WIRE_ENTITY = ENTITIES.register("red_alloy_wire",
            () -> BlockEntityType.Builder.of(RedAlloyWireEntity::new, WIRE.get()).build(null));
    public static final DeferredHolder<Item, BlockItem> WIRE_ITEM = ITEMS.register("red_alloy_wire",
            () -> hinted(WIRE.get(), "block.mycraft.red_alloy_wire.hint"));

    public static final DeferredHolder<Block, ElectricGlowBlock> GLOW = BLOCKS.register("electric_glow",
            () -> new ElectricGlowBlock(BlockBehaviour.Properties.of().replaceable().noCollission().noOcclusion().noLootTable()
                    .lightLevel(s -> 15).pushReaction(PushReaction.DESTROY)));

    public static final DeferredHolder<Block, ElectricLightBlock> LAMP = light("electric_lamp", ElectricLightBlock.Kind.LAMP, SoundType.COPPER_BULB),
            LANTERN = light("electric_lantern", ElectricLightBlock.Kind.LANTERN, SoundType.LANTERN),
            SIMPLE_LAMP = light("simple_lamp", ElectricLightBlock.Kind.SIMPLE_LAMP, SoundType.COPPER),
            TORCH = light("electric_torch", ElectricLightBlock.Kind.TORCH, SoundType.METAL);
    public static final List<DeferredHolder<Block, ElectricLightBlock>> LIGHTS = List.of(LAMP, LANTERN, SIMPLE_LAMP, TORCH);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ElectricLightEntity>> LIGHT_ENTITY = ENTITIES.register("electric_light",
            () -> BlockEntityType.Builder.of(ElectricLightEntity::new, LIGHTS.stream().map(DeferredHolder::get).toArray(Block[]::new)).build(null));

    private static DeferredHolder<Block, ElectricLightBlock> light(String id, ElectricLightBlock.Kind kind, SoundType sound) {
        var block = BLOCKS.register(id, () -> new ElectricLightBlock(BlockBehaviour.Properties.of()
                .strength(kind == ElectricLightBlock.Kind.LAMP ? 1.5f : 0.5f).sound(sound).noOcclusion()
                .pushReaction(kind == ElectricLightBlock.Kind.LAMP ? PushReaction.NORMAL : PushReaction.DESTROY)
                .lightLevel(s -> s.getValue(ElectricLightBlock.LIT) ? 15 : 0), kind));
        ITEMS.register(id, () -> new BlockItem(block.get(), new Item.Properties()) {
            @Override public void appendHoverText(ItemStack s, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
                super.appendHoverText(s, ctx, lines, flag);
                lines.add(Component.translatable("block.mycraft.electric_light.hint").withStyle(ChatFormatting.GRAY));
                lines.add(Component.translatable("item.mycraft.electric_light.stats", kind.radius, kind.fePerTick).withStyle(ChatFormatting.DARK_AQUA));
            }
        });
        return block;
    }

    private static BlockItem hinted(Block block, String hint) {
        return new BlockItem(block, new Item.Properties()) {
            @Override public void appendHoverText(ItemStack s, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
                super.appendHoverText(s, ctx, lines, flag);
                lines.add(Component.translatable(hint).withStyle(ChatFormatting.GRAY));
            }
        };
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        modBus.addListener((RegisterCapabilitiesEvent e) ->
                e.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, WIRE_ENTITY.get(), RedAlloyWireEntity::input));
        modBus.addListener((RegisterCapabilitiesEvent e) ->
                e.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, LIGHT_ENTITY.get(), (be, side) -> be.port));
        modBus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
                e.accept(WIRE_ITEM.get());
                for (var l : LIGHTS) e.accept(l.get());
            }
        });
    }
}
