package dev.zythis.coppermine;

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

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, "coppermine");
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "coppermine");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "coppermine");

    public static final DeferredHolder<Block, SolarThermalPanelBlock> SOLAR_PANEL = BLOCKS.register("solar_thermal_panel",
            () -> new SolarThermalPanelBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK)
                    .strength(2.5f).sound(SoundType.COPPER).noOcclusion()
                    .lightLevel(s -> s.getValue(SolarThermalPanelBlock.LIT) ? 4 : 0)));

    public static final DeferredHolder<Block, CopperlineConduitBlock> CONDUIT = BLOCKS.register("copperline_conduit",
            () -> new CopperlineConduitBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK)
                    .strength(2.0f).sound(SoundType.COPPER).noOcclusion()));

    public static final DeferredHolder<Block, CopperlineConduitBlock> REMOTE = BLOCKS.register("remote_conduit",
            () -> new CopperlineConduitBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK).strength(2).noOcclusion()));
    public static final DeferredHolder<Block, RemoteCogBlock> COG = BLOCKS.register("remote_cog",
            () -> new RemoteCogBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK).strength(2).noOcclusion()));
    public static final DeferredHolder<Block, RemoteCogBlock> DRIVE = BLOCKS.register("ender_drive",
            () -> new RemoteCogBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK).strength(2).noOcclusion()));
    public static final DeferredHolder<Item, BlockItem> DRIVE_ITEM = ITEMS.register("ender_drive",
            () -> hintedItem(DRIVE.get(), "block.coppermine.ender_drive.hint", false));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RemoteCogEntity>> COG_ENTITY = ENTITIES.register("remote_cog",
            () -> BlockEntityType.Builder.of(RemoteCogEntity::new, COG.get(), DRIVE.get()).build(null));
    public static final DeferredHolder<Item, BlockItem> REMOTE_ITEM = ITEMS.register("remote_conduit",
            () -> hintedItem(REMOTE.get(), "block.coppermine.remote_conduit.hint", false));
    public static final DeferredHolder<Item, BlockItem> COG_ITEM = ITEMS.register("remote_cog",
            () -> hintedItem(COG.get(), "block.coppermine.remote_cog.hint", false));
    /** Disguises conduits with ordinary building blocks (#210). */
    public static final DeferredHolder<Item, CoverToolItem> COVER_TOOL = ITEMS.register("cover_tool",
            () -> new CoverToolItem(new Item.Properties().durability(256)));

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

    // ---- Compressed tiers: each panel tier packs four of the one below, each cell tier five ----
    public static final DeferredHolder<Block, SolarThermalPanelBlock> CONCENTRATED_PANEL = panel("concentrated_solar_panel", 4),
            RADIANT_PANEL = panel("radiant_solar_panel", 16), MASTER_PANEL = panel("master_solar_panel", 64);
    public static final DeferredHolder<Block, InsulatedThermalCellBlock> REINFORCED_CELL = cell("reinforced_thermal_cell", 5),
            INDUSTRIAL_CELL = cell("industrial_thermal_cell", 25), MASTER_CELL = cell("master_thermal_cell", 125);
    public static final List<DeferredHolder<Block, SolarThermalPanelBlock>> PANELS = List.of(SOLAR_PANEL, CONCENTRATED_PANEL, RADIANT_PANEL, MASTER_PANEL);
    public static final List<DeferredHolder<Block, InsulatedThermalCellBlock>> CELLS = List.of(THERMAL_CELL, REINFORCED_CELL, INDUSTRIAL_CELL, MASTER_CELL);

    // ---- Solar Hearths: panels lit by a glowstone core, a cell and an emitter in one block. Each tier packs four. ----
    public static final DeferredHolder<Item, Item> GLOWSTONE_CORE = ITEMS.register("glowstone_core",
            () -> new Item(new Item.Properties()) {
                @Override
                public void appendHoverText(ItemStack s, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
                    lines.add(Component.translatable("item.coppermine.glowstone_core.hint").withStyle(ChatFormatting.GRAY));
                }
            });
    /**
     * A hearth's glowstone core lights its sealed panels day and night, anywhere, but more weakly than the sun:
     * the six panels in a first hearth give 10 kW steady, where six in full sun would give 6 kW for half the day.
     */
    public static final int HEARTH_KW = 10;
    public static final DeferredHolder<Block, SolarHearthBlock> HEARTH = hearth("solar_hearth", HEARTH_KW, 1),
            CONCENTRATED_HEARTH = hearth("concentrated_solar_hearth", 4 * HEARTH_KW, 4),
            RADIANT_HEARTH = hearth("radiant_solar_hearth", 16 * HEARTH_KW, 16),
            MASTER_HEARTH = hearth("master_solar_hearth", 64 * HEARTH_KW, 64);
    public static final List<DeferredHolder<Block, SolarHearthBlock>> HEARTHS = List.of(HEARTH, CONCENTRATED_HEARTH, RADIANT_HEARTH, MASTER_HEARTH);
    private static DeferredHolder<Block, SolarHearthBlock> hearth(String id, int kilowatts, int cells) {
        var block = BLOCKS.register(id, () -> new SolarHearthBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.FURNACE)
                .strength(3.0f).noOcclusion()
                .lightLevel(s -> switch (s.getValue(BlazeBurnerBlock.HEAT_LEVEL)) {
                    case SEETHING -> 15;
                    case KINDLED, FADING -> 13;
                    case SMOULDERING -> 9;
                    default -> 10; // the glowstone core always glows
                }), kilowatts, cells));
        ITEMS.register(id, () -> hintedItem(block.get(), "block.coppermine.solar_hearth.hint", true));
        return block;
    }
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SolarHearthEntity>> HEARTH_ENTITY = ENTITIES.register("solar_hearth",
            () -> BlockEntityType.Builder.of(SolarHearthEntity::new, HEARTHS.stream().map(DeferredHolder::get).toArray(Block[]::new)).build(null));

    private static DeferredHolder<Block, SolarThermalPanelBlock> panel(String id, int multiplier) {
        var block = BLOCKS.register(id, () -> new SolarThermalPanelBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK)
                .strength(2.5f).sound(SoundType.COPPER).noOcclusion()
                .lightLevel(s -> s.getValue(SolarThermalPanelBlock.LIT) ? 4 : 0), multiplier));
        ITEMS.register(id, () -> hintedItem(block.get(), "block.coppermine.solar_thermal_panel.hint", false));
        return block;
    }
    private static DeferredHolder<Block, InsulatedThermalCellBlock> cell(String id, int multiplier) {
        var block = BLOCKS.register(id, () -> new InsulatedThermalCellBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.FURNACE)
                .strength(3.0f).noOcclusion()
                .lightLevel(s -> switch (s.getValue(InsulatedThermalCellBlock.CHARGE)) {
                    case 3 -> 12;
                    case 2 -> 9;
                    case 1 -> 5;
                    default -> 0;
                }), multiplier));
        ITEMS.register(id, () -> hintedItem(block.get(), "block.coppermine.insulated_thermal_cell.hint", true));
        return block;
    }

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CopperlineConduitEntity>> CONDUIT_ENTITY = ENTITIES.register("copperline_conduit",
            () -> BlockEntityType.Builder.of(CopperlineConduitEntity::new, CONDUIT.get(), REMOTE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SolarHeatReceiverEntity>> RECEIVER_ENTITY = ENTITIES.register("solar_heat_receiver",
            () -> BlockEntityType.Builder.of(SolarHeatReceiverEntity::new, SOLAR_RECEIVER.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<InsulatedThermalCellEntity>> CELL_ENTITY = ENTITIES.register("insulated_thermal_cell",
            () -> BlockEntityType.Builder.of(InsulatedThermalCellEntity::new, CELLS.stream().map(DeferredHolder::get).toArray(Block[]::new)).build(null));

    public static final DeferredHolder<Item, BlockItem> SOLAR_PANEL_ITEM = ITEMS.register("solar_thermal_panel",
            () -> hintedItem(SOLAR_PANEL.get(), "block.coppermine.solar_thermal_panel.hint", false));

    public static final DeferredHolder<Item, BlockItem> CONDUIT_ITEM = ITEMS.register("copperline_conduit",
            () -> hintedItem(CONDUIT.get(), "block.coppermine.copperline_conduit.hint", false));

    public static final DeferredHolder<Item, BlockItem> SOLAR_RECEIVER_ITEM = ITEMS.register("solar_heat_receiver",
            () -> hintedItem(SOLAR_RECEIVER.get(), "block.coppermine.solar_heat_receiver.hint", false));

    public static final DeferredHolder<Item, BlockItem> THERMAL_CELL_ITEM = ITEMS.register("insulated_thermal_cell",
            () -> hintedItem(THERMAL_CELL.get(), "block.coppermine.insulated_thermal_cell.hint", true));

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
                if (block instanceof SolarThermalPanelBlock p && p.multiplier > 1)
                    lines.add(Component.translatable("item.coppermine.solar_tier.panel", p.multiplier, p.multiplier * SolarThermalNetwork.WATTS_PER_PANEL / 1000).withStyle(ChatFormatting.DARK_AQUA));
                int cells = block instanceof InsulatedThermalCellBlock c ? c.multiplier : block instanceof SolarHearthBlock h ? h.cells : 1;
                if (block instanceof SolarHearthBlock h)
                    lines.add(Component.translatable("item.coppermine.solar_tier.hearth", h.kilowatts,
                            cells * SolarThermalNetwork.CELL_CAPACITY_JOULES / 1000).withStyle(ChatFormatting.DARK_AQUA));
                else if (cells > 1)
                    lines.add(Component.translatable("item.coppermine.solar_tier.cell", cells, cells * SolarThermalNetwork.CELL_CAPACITY_JOULES / 1000,
                            cells * SolarThermalNetwork.CELL_MAX_DISCHARGE_WATTS / 1000).withStyle(ChatFormatting.DARK_AQUA));
                if ((block instanceof SolarHeatReceiverBlock || block instanceof SolarHearthBlock)
                        && s.has(FanModuleContent.CARGO.get())) {
                    var tag = s.get(FanModuleContent.CARGO.get()).copyTag();
                    if (tag.contains("Cap")) lines.add(Component.literal("Heat limit · "
                            + SolarThermalNetwork.heatLabel(ThermalReceiver.readCap(tag.getString("Cap"))))
                            .withStyle(ChatFormatting.DARK_AQUA));
                }
                if (packable && s.has(FanModuleContent.CARGO.get())) {
                    var tag = s.get(FanModuleContent.CARGO.get()).copyTag();
                    long kj = tag.getLong("StoredJoules") / 1000L;
                    lines.add(Component.literal("Stored Heat · " + kj + " / " + (cells * SolarThermalNetwork.CELL_CAPACITY_JOULES / 1000) + " kJ").withStyle(ChatFormatting.GOLD));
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
        BoilerHeater heater = (level, pos, state) ->
                switch (state.getValue(BlazeBurnerBlock.HEAT_LEVEL)) {
                    case SEETHING -> 2;
                    case KINDLED, FADING -> 1;
                    case SMOULDERING -> BoilerHeater.PASSIVE_HEAT;
                    default -> BoilerHeater.NO_HEAT;
                };
        event.enqueueWork(() -> {
            BoilerHeater.REGISTRY.register(SOLAR_RECEIVER.get(), heater);
            for (var hearth : HEARTHS) BoilerHeater.REGISTRY.register(hearth.get(), heater);
        });
    }

    private static void creativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            for (var panel : PANELS) event.accept(panel.get());
            event.accept(CONDUIT_ITEM.get());
            event.accept(REMOTE_ITEM.get());
            event.accept(COG_ITEM.get());
            event.accept(DRIVE_ITEM.get());
            event.accept(SOLAR_RECEIVER_ITEM.get());
            for (var cell : CELLS) event.accept(cell.get());
            event.accept(GLOWSTONE_CORE.get());
            for (var hearth : HEARTHS) event.accept(hearth.get());
        }
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) event.accept(COVER_TOOL.get());
    }

    private static void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && !(p instanceof FakePlayer)
                && !p.isCreative() && !p.isSpectator()
                && event.getCrafting().is(THERMAL_CELL_ITEM.get())
                && !Copperline.has(p, MADE_THERMAL_CELL)) {
            Copperline.record(p, MADE_THERMAL_CELL);
        }
    }

    /**
     * Who a Kindled receiver or hearth credits without being inspected (#387): its owner, wherever they are, and the
     * owner's teammates in reach. Unrelated bystanders and unowned builds credit no one passively, and nothing in the Hub
     * credits anyone. Inspecting a Kindled build by hand still teaches the lesson outside the Hub.
     */
    static boolean passiveWitness(ServerPlayer candidate,java.util.UUID owner,net.minecraft.world.level.Level level,net.minecraft.core.BlockPos source){
        if(candidate==null||owner==null||HubContent.exhibit(level,source))return false;
        return candidate.getUUID().equals(owner)||teammates(candidate.getUUID(),owner);
    }
    /** Same FTB team. Without FTB Teams loaded, only the owner counts. */
    static boolean teammates(java.util.UUID a,java.util.UUID b){
        return net.neoforged.fml.ModList.get().isLoaded("ftbteams")&&dev.ftb.mods.ftbteams.api.FTBTeamsAPI.api().isManagerLoaded()
            &&dev.ftb.mods.ftbteams.api.FTBTeamsAPI.api().getManager().arePlayersInSameTeam(a,b);
    }
}
