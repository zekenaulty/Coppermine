package dev.mycraft.copperline;

import com.simibubi.create.api.boiler.BoilerHeater;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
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
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class SolarThermalContent {
    public static final String SOLAR_KINDLED = "quarry/solar_kindled";
    public static final String MADE_THERMAL_CELL = "quarry/made_thermal_cell";

    private SolarThermalContent() {}

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, "mycraft");
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "mycraft");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "mycraft");

    public static final DeferredHolder<Block, SolarThermalPanelBlock> SOLAR_PANEL = BLOCKS.register("solar_thermal_panel",
            () -> new SolarThermalPanelBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK)
                    .strength(2.5f).sound(SoundType.COPPER).noOcclusion()
                    .lightLevel(s -> s.getValue(SolarThermalPanelBlock.LIT) ? 4 : 0)));

    public static final DeferredHolder<Block, CopperlineConduitBlock> CONDUIT = BLOCKS.register("copperline_conduit",
            () -> new CopperlineConduitBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK)
                    .strength(2.0f).sound(SoundType.COPPER).noOcclusion()));

    public static final DeferredHolder<Block, SolarHeatReceiverBlock> SOLAR_RECEIVER = BLOCKS.register("solar_heat_receiver",
            () -> new SolarHeatReceiverBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.FURNACE)
                    .strength(3.0f).noOcclusion()
                    .lightLevel(s -> switch (s.getValue(BlazeBurnerBlock.HEAT_LEVEL)) {
                        case SEETHING -> 15;
                        case KINDLED -> 13;
                        case FADING -> 10;
                        case SMOULDERING -> 7;
                        default -> 0;
                    })));

    public static final DeferredHolder<Block, InsulatedThermalCellBlock> THERMAL_CELL = BLOCKS.register("insulated_thermal_cell",
            () -> new InsulatedThermalCellBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.FURNACE)
                    .strength(3.0f).noOcclusion()
                    .lightLevel(s -> switch (s.getValue(InsulatedThermalCellBlock.CHARGE)) {
                        case 3 -> 12;
                        case 2 -> 9;
                        case 1 -> 5;
                        default -> 0;
                    })));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CopperlineConduitEntity>> CONDUIT_ENTITY = ENTITIES.register("copperline_conduit",
            () -> BlockEntityType.Builder.of(CopperlineConduitEntity::new, CONDUIT.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SolarHeatReceiverEntity>> RECEIVER_ENTITY = ENTITIES.register("solar_heat_receiver",
            () -> BlockEntityType.Builder.of(SolarHeatReceiverEntity::new, SOLAR_RECEIVER.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<InsulatedThermalCellEntity>> CELL_ENTITY = ENTITIES.register("insulated_thermal_cell",
            () -> BlockEntityType.Builder.of(InsulatedThermalCellEntity::new, THERMAL_CELL.get()).build(null));

    public static final DeferredHolder<Item, BlockItem> SOLAR_PANEL_ITEM = ITEMS.register("solar_thermal_panel",
            () -> hintedItem(SOLAR_PANEL.get(), "block.mycraft.solar_thermal_panel.hint", false));

    public static final DeferredHolder<Item, BlockItem> CONDUIT_ITEM = ITEMS.register("copperline_conduit",
            () -> hintedItem(CONDUIT.get(), "block.mycraft.copperline_conduit.hint", false));

    public static final DeferredHolder<Item, BlockItem> SOLAR_RECEIVER_ITEM = ITEMS.register("solar_heat_receiver",
            () -> hintedItem(SOLAR_RECEIVER.get(), "block.mycraft.solar_heat_receiver.hint", false));

    public static final DeferredHolder<Item, BlockItem> THERMAL_CELL_ITEM = ITEMS.register("insulated_thermal_cell",
            () -> hintedItem(THERMAL_CELL.get(), "block.mycraft.insulated_thermal_cell.hint", true));

    private static BlockItem hintedItem(Block block, String hintKey, boolean packable) {
        return new BlockItem(block, new Item.Properties()) {
            @Override
            public int getMaxStackSize(ItemStack s) {
                return packable && s.has(FanModuleContent.CARGO.get()) ? 1 : super.getMaxStackSize(s);
            }

            @Override
            public void appendHoverText(ItemStack s, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
                super.appendHoverText(s, ctx, lines, flag);
                lines.add(Component.translatable(hintKey).withStyle(ChatFormatting.GRAY));
                if (packable && s.has(FanModuleContent.CARGO.get())) {
                    var tag = s.get(FanModuleContent.CARGO.get()).copyTag();
                    long kj = tag.getLong("StoredJoules") / 1000L;
                    lines.add(Component.literal("Stored Heat · " + kj + " / 1800 kJ").withStyle(ChatFormatting.GOLD));
                }
            }
        };
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        modBus.addListener(SolarThermalContent::commonSetup);
        modBus.addListener(SolarThermalContent::creativeTab);
        NeoForge.EVENT_BUS.addListener(SolarThermalContent::crafted);
    }

    private static void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> BoilerHeater.REGISTRY.register(SOLAR_RECEIVER.get(), (level, pos, state) ->
                switch (state.getValue(BlazeBurnerBlock.HEAT_LEVEL)) {
                    case SEETHING -> 2;
                    case KINDLED, FADING -> 1;
                    case SMOULDERING -> BoilerHeater.PASSIVE_HEAT;
                    default -> BoilerHeater.NO_HEAT;
                }));
    }

    private static void creativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(SOLAR_PANEL_ITEM.get());
            event.accept(CONDUIT_ITEM.get());
            event.accept(SOLAR_RECEIVER_ITEM.get());
            event.accept(THERMAL_CELL_ITEM.get());
        }
    }

    private static void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && !(p instanceof FakePlayer)
                && !p.isCreative() && !p.isSpectator()
                && event.getCrafting().is(THERMAL_CELL_ITEM.get())
                && !Copperline.has(p, MADE_THERMAL_CELL)) {
            Copperline.record(p, MADE_THERMAL_CELL);
        }
    }
}
