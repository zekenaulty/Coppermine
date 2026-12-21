package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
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

/** Red alloy wire, the electric lights it powers and the channel switches that drive it. */
public final class LightingContent {
    private LightingContent() {}

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, "coppermine");
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "coppermine");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "coppermine");

    public static final DeferredHolder<Block, RedAlloyWireBlock> WIRE = BLOCKS.register("red_alloy_wire",
            () -> new RedAlloyWireBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.REDSTONE_WIRE).noCollission().instabreak()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RedAlloyWireEntity>> WIRE_ENTITY = ENTITIES.register("red_alloy_wire",
            () -> BlockEntityType.Builder.of(RedAlloyWireEntity::new, WIRE.get()).build(null));
    public static final DeferredHolder<Item, BlockItem> WIRE_ITEM = ITEMS.register("red_alloy_wire",
            () -> hinted(WIRE.get(), "block.coppermine.red_alloy_wire.hint"));

    private static final DeferredRegister<DataComponentType<?>> COMPONENTS = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, "coppermine");
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ChannelSwitchEntity.Panel>> SWITCH_PANEL =
            COMPONENTS.register("switch_panel", () -> DataComponentType.<ChannelSwitchEntity.Panel>builder()
                    .persistent(ChannelSwitchEntity.Panel.CODEC).networkSynchronized(ChannelSwitchEntity.Panel.STREAM_CODEC).build());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> LOGIC_SETTING =
            COMPONENTS.register("logic_setting", () -> DataComponentType.<Integer>builder()
                    .persistent(com.mojang.serialization.Codec.intRange(0, Integer.MAX_VALUE))
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());
    private static final java.util.Map<LogicCircuit.Type, DeferredHolder<Block, LogicBlock>> LOGIC =
            new java.util.EnumMap<>(LogicCircuit.Type.class);
    static {
        for (var type : LogicCircuit.Type.values()) {
            var holder = BLOCKS.register(type.key, () -> new LogicBlock(BlockBehaviour.Properties.of()
                    .strength(1f).sound(SoundType.COPPER).noOcclusion().pushReaction(PushReaction.BLOCK), type));
            LOGIC.put(type, holder);
            ITEMS.register(type.key, () -> new BlockItem(holder.get(), new Item.Properties()) {
                @Override public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
                    super.appendHoverText(stack, ctx, lines, flag);
                    var logic = new LogicCircuit(type);
                    logic.unpack(stack.getOrDefault(LOGIC_SETTING.get(), 0));
                    lines.add(Component.translatable(getDescriptionId() + ".hint").withStyle(ChatFormatting.GRAY));
                    lines.add(Component.translatable("item.coppermine.logic.setting", type.setting(logic.setting)).withStyle(ChatFormatting.GOLD));
                }
            });
        }
    }
    public static LogicBlock logic(LogicCircuit.Type type) { return LOGIC.get(type).get(); }
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LogicBlockEntity>> LOGIC_ENTITY =
            ENTITIES.register("logic_circuit", () -> BlockEntityType.Builder.of(LogicBlockEntity::new,
                    LOGIC.values().stream().map(DeferredHolder::get).toArray(Block[]::new)).build(null));

    /** Maintained switches and momentary buttons share one panel entity, renderer and item component. */
    public static final DeferredHolder<Block, ChannelSwitchBlock> SWITCH = panel("channel_switch", false),
            BUTTON = panel("channel_button", true);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ChannelSwitchEntity>> SWITCH_ENTITY = ENTITIES.register("channel_switch",
            () -> BlockEntityType.Builder.of(ChannelSwitchEntity::new, SWITCH.get(), BUTTON.get()).build(null));
    public static final DeferredHolder<Item, BlockItem> SWITCH_ITEM = panelItem("channel_switch", SWITCH),
            BUTTON_ITEM = panelItem("channel_button", BUTTON);

    private static DeferredHolder<Block, ChannelSwitchBlock> panel(String id, boolean momentary) {
        return BLOCKS.register(id, () -> new ChannelSwitchBlock(BlockBehaviour.Properties.of().noCollission().strength(0.5f)
                .sound(SoundType.COPPER).pushReaction(PushReaction.DESTROY), momentary));
    }

    private static DeferredHolder<Item, BlockItem> panelItem(String id, DeferredHolder<Block, ChannelSwitchBlock> block) {
        return ITEMS.register(id, () -> new BlockItem(block.get(), new Item.Properties()) {
            @Override public void appendHoverText(ItemStack s, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
                super.appendHoverText(s, ctx, lines, flag);
                String key = getDescriptionId();
                boolean momentary = block.get().momentary;
                var panel = s.getOrDefault(SWITCH_PANEL.get(), ChannelSwitchEntity.Panel.SINGLE);
                if (panel.count() > 1) lines.add(Component.translatable(key + ".count", panel.count()).withStyle(ChatFormatting.GOLD));
                for (int socket = 0; socket < ChannelSwitchEntity.SOCKETS; socket++) {
                    if ((panel.installed() >> socket & 1) == 0) continue;
                    var color = ChannelSwitchEntity.color(panel.channel(socket));
                    var name = Component.translatable("color.minecraft." + color.getName());
                    lines.add((momentary ? name : Component.translatable(key + ".line", name, Component.translatable(
                            (panel.on() >> socket & 1) != 0 ? "block.coppermine.channel_switch.on" : "block.coppermine.channel_switch.off")))
                            .withColor(color.getTextColor()));
                }
                lines.add(Component.translatable(key + ".hint").withStyle(ChatFormatting.GRAY));
            }
        });
    }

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
                lines.add(Component.translatable("block.coppermine.electric_light.hint").withStyle(ChatFormatting.GRAY));
                lines.add(Component.translatable("item.coppermine.electric_light.stats", kind.radius, kind.fePerTick).withStyle(ChatFormatting.DARK_AQUA));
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
        COMPONENTS.register(modBus);
        modBus.addListener((RegisterCapabilitiesEvent e) ->
                e.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, WIRE_ENTITY.get(), RedAlloyWireEntity::input));
        modBus.addListener((RegisterCapabilitiesEvent e) ->
                e.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, LIGHT_ENTITY.get(), (be, side) -> be.port));
        modBus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
                e.accept(WIRE_ITEM.get());
                for (var l : LIGHTS) e.accept(l.get());
            }
            if (e.getTabKey() == CreativeModeTabs.REDSTONE_BLOCKS) {
                e.accept(SWITCH_ITEM.get());
                e.accept(BUTTON_ITEM.get());
                for (var part : LOGIC.values()) e.accept(part.get());
            }
        });
    }
}
