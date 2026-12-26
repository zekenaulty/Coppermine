package dev.zythis.coppermine;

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
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Forge Energy on the solar line: solar, glowstone core and fuel generators and batteries, in the same four compressed
 * tiers as the panels, cells and hearths. Copperline Conduits carry the energy beside heat and items.
 */
public final class PowerContent {
    private PowerContent() {}

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, "coppermine");
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "coppermine");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "coppermine");

    /** Full sun on one solar generator; each tier packs four. */
    public static final int SOLAR_FE = 20;
    /** A glowstone core generator, steady day and night; each tier packs four. */
    public static final int GLOWSTONE_FE = 60;
    static final String[] TIERS = {"", "concentrated_", "radiant_", "master_"};

    public static final List<DeferredHolder<Block, PowerGeneratorBlock>> SOLAR_GENERATORS = generators("solar_generator", SOLAR_FE, false);
    public static final List<DeferredHolder<Block, PowerGeneratorBlock>> GLOWSTONE_GENERATORS = generators("glowstone_core_generator", GLOWSTONE_FE, true);
    public static final List<DeferredHolder<Block, FuelGeneratorBlock>> FUEL_GENERATORS = fuelGenerators();
    public static final List<DeferredHolder<Block, PowerBatteryBlock>> BATTERIES = batteries();
    public static final DeferredHolder<Block, ElectricKilnHeaterBlock> HEATER = BLOCKS.register("electric_kiln_heater",
            () -> new ElectricKilnHeaterBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.FURNACE).strength(3.0f)
                    .noOcclusion().lightLevel(s -> s.getValue(ElectricKilnHeaterBlock.LIT) ? 12 : 0)));
    public static final DeferredHolder<Item, BlockItem> HEATER_ITEM = ITEMS.register("electric_kiln_heater",
            () -> item(HEATER.get(), "block.coppermine.electric_kiln_heater.hint"));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PowerGeneratorEntity>> GENERATOR_ENTITY = ENTITIES.register("power_generator",
            () -> BlockEntityType.Builder.of(PowerGeneratorEntity::new, java.util.stream.Stream.concat(SOLAR_GENERATORS.stream(), GLOWSTONE_GENERATORS.stream())
                    .map(DeferredHolder::get).toArray(Block[]::new)).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FuelGeneratorEntity>> FUEL_GENERATOR_ENTITY = ENTITIES.register("fuel_generator",
            () -> BlockEntityType.Builder.of(FuelGeneratorEntity::new, FUEL_GENERATORS.stream().map(DeferredHolder::get).toArray(Block[]::new)).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PowerBatteryEntity>> BATTERY_ENTITY = ENTITIES.register("battery",
            () -> BlockEntityType.Builder.of(PowerBatteryEntity::new, BATTERIES.stream().map(DeferredHolder::get).toArray(Block[]::new)).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ElectricKilnHeaterEntity>> HEATER_ENTITY = ENTITIES.register("electric_kiln_heater",
            () -> BlockEntityType.Builder.of(ElectricKilnHeaterEntity::new, HEATER.get()).build(null));

    private static List<DeferredHolder<Block, PowerGeneratorBlock>> generators(String id, int base, boolean glowstone) {
        var list = new java.util.ArrayList<DeferredHolder<Block, PowerGeneratorBlock>>();
        for (int tier = 0; tier < 4; tier++) {
            final int t = tier, rate = base << (2 * tier);
            var props = BlockBehaviour.Properties.ofFullCopy(glowstone ? Blocks.FURNACE : Blocks.COPPER_BLOCK)
                    .strength(glowstone ? 3.0f : 2.5f).noOcclusion();
            if (!glowstone) props = props.sound(SoundType.COPPER);
            final var p = props.lightLevel(s -> s.getValue(PowerGeneratorBlock.LIT) ? (glowstone ? 12 : 4) : 0);
            var block = BLOCKS.register(TIERS[tier] + id, () -> new PowerGeneratorBlock(p, rate, glowstone, t));
            ITEMS.register(TIERS[tier] + id, () -> item(block.get(), "block.coppermine." + id + ".hint"));
            list.add(block);
        }
        return List.copyOf(list);
    }

    private static List<DeferredHolder<Block, FuelGeneratorBlock>> fuelGenerators() {
        var list = new java.util.ArrayList<DeferredHolder<Block, FuelGeneratorBlock>>();
        for (int tier = 0; tier < TIERS.length; tier++) {
            final int t = tier;
            String id = TIERS[tier] + "fuel_generator";
            var block = BLOCKS.register(id, () -> new FuelGeneratorBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.FURNACE)
                    .strength(3.0f).noOcclusion().lightLevel(s -> s.getValue(FuelGeneratorBlock.LIT) ? 12 : 0), t));
            ITEMS.register(id, () -> item(block.get(), "block.coppermine.fuel_generator.hint"));
            list.add(block);
        }
        return List.copyOf(list);
    }

    private static List<DeferredHolder<Block, PowerBatteryBlock>> batteries() {
        var list = new java.util.ArrayList<DeferredHolder<Block, PowerBatteryBlock>>();
        String[] names = {"battery", "reinforced_battery", "industrial_battery", "master_battery"};
        for (int tier = 0; tier < 4; tier++) {
            final int multiplier = (int) Math.pow(5, tier);
            var block = BLOCKS.register(names[tier], () -> new PowerBatteryBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.FURNACE)
                    .strength(3.0f).noOcclusion()
                    .lightLevel(s -> switch (s.getValue(PowerBatteryBlock.CHARGE)) { case 3 -> 12; case 2 -> 9; case 1 -> 5; default -> 0; }), multiplier));
            ITEMS.register(names[tier], () -> item(block.get(), "block.coppermine.battery.hint"));
            list.add(block);
        }
        return List.copyOf(list);
    }

    private static BlockItem item(Block block, String hintKey) {
        return new BlockItem(block, new Item.Properties()) {
            @Override public int getMaxStackSize(ItemStack s) {
                return s.has(FanModuleContent.CARGO.get()) ? 1 : super.getMaxStackSize(s);
            }
            @Override public void appendHoverText(ItemStack s, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
                super.appendHoverText(s, ctx, lines, flag);
                lines.add(Component.translatable(hintKey).withStyle(ChatFormatting.GRAY));
                if (block instanceof FuelGeneratorBlock) {
                    FuelGeneratorEntity.addDetails(lines, s, ctx.registries());
                    lines.add(Component.translatable("block.coppermine.fuel_generator.fill").withStyle(ChatFormatting.GRAY));
                }
                if (block instanceof ElectricKilnHeaterBlock) {
                    var cargo = s.get(FanModuleContent.CARGO.get());
                    int stored = cargo == null ? 0 : ElectricKilnHeaterEntity.readEnergy(cargo.copyTag());
                    lines.add(ElectricKilnHeaterEntity.charge(stored).withStyle(ChatFormatting.GOLD));
                }
                if (block instanceof PowerGeneratorBlock g)
                    lines.add(Component.translatable(g.glowstone ? "item.coppermine.power_tier.glowstone" : "item.coppermine.power_tier.solar",
                            FeNetwork.fe(g.fePerTick)).withStyle(ChatFormatting.DARK_AQUA));
                if (block instanceof PowerGeneratorBlock g)
                    lines.add(Component.translatable("item.coppermine.power_tier.rotation", FeNetwork.fe((long) g.fePerTick * PowerGeneratorEntity.SU_PER_FE)).withStyle(ChatFormatting.DARK_AQUA));
                if (block instanceof PowerBatteryBlock b) {
                    lines.add(Component.translatable("item.coppermine.power_tier.battery", FeNetwork.fe(b.capacity()), FeNetwork.fe(b.rate()))
                            .withStyle(ChatFormatting.DARK_AQUA));
                    if (s.has(FanModuleContent.CARGO.get())) {
                        int stored = s.get(FanModuleContent.CARGO.get()).copyTag().getInt("StoredEnergy");
                        lines.add(Component.literal("Stored · " + FeNetwork.fe(stored) + " / " + FeNetwork.fe(b.capacity()) + " FE").withStyle(ChatFormatting.GOLD));
                    }
                }
            }
        };
    }

    /** Whether an item is a generator the Advanced Refinery can host. */
    public static boolean isGenerator(ItemStack stack) {
        return stack.getItem() instanceof BlockItem b
                && (b.getBlock() instanceof PowerGeneratorBlock || b.getBlock() instanceof FuelGeneratorBlock);
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        modBus.addListener(PowerContent::capabilities);
        modBus.addListener(PowerContent::creativeTab);
    }

    private static void capabilities(RegisterCapabilitiesEvent e) {
        e.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, GENERATOR_ENTITY.get(), (be, side) -> be.port);
        e.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, FUEL_GENERATOR_ENTITY.get(), FuelGeneratorEntity::powerPort);
        e.registerBlockEntity(Capabilities.ItemHandler.BLOCK, FUEL_GENERATOR_ENTITY.get(), FuelGeneratorEntity::itemPort);
        e.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, BATTERY_ENTITY.get(), (be, side) -> be.port);
        e.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, HEATER_ENTITY.get(), ElectricKilnHeaterEntity::port);
        e.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, WaterMillContent.ENTITY.get(), (be, side) -> be.dynamo() ? be.port : null);
        e.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, AdvancedWorksContent.REFINERY_ENTITY.get(),
                (be, side) -> be.hasPowerPort() ? be.power : null);
    }

    private static void creativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            for (var b : SOLAR_GENERATORS) event.accept(b.get());
            for (var b : GLOWSTONE_GENERATORS) event.accept(b.get());
            for (var b : FUEL_GENERATORS) event.accept(b.get());
            for (var b : BATTERIES) event.accept(b.get());
            event.accept(HEATER_ITEM.get());
        }
    }
}
