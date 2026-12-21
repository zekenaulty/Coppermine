package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import com.simibubi.create.api.stress.BlockStressValues;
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
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CompoundGearboxContent {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, "coppermine");
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "coppermine");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "coppermine");

    public static final List<DeferredHolder<Block, CompoundGearboxBlock>> TIERS = tiers();
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CompoundGearboxEntity>> ENTITY =
            ENTITIES.register("compound_gearbox", () -> BlockEntityType.Builder.of(CompoundGearboxEntity::new,
                    TIERS.stream().map(DeferredHolder::get).toArray(Block[]::new)).build(null));

    private CompoundGearboxContent() {}

    public static String id(int stages) { return stages == 1 ? "compound_gearbox" : "compound_gearbox_" + stages; }

    private static List<DeferredHolder<Block, CompoundGearboxBlock>> tiers() {
        var tiers = new ArrayList<DeferredHolder<Block, CompoundGearboxBlock>>();
        for (int stage = 1; stage <= 6; stage++) {
            final int count = stage;
            var block = BLOCKS.register(id(count), () -> new CompoundGearboxBlock(
                    BlockBehaviour.Properties.ofFullCopy(Blocks.ANDESITE).strength(2).noOcclusion(), count));
            ITEMS.register(id(count), () -> new BlockItem(block.get(), new Item.Properties()) {
                @Override
                public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
                    super.appendHoverText(stack, context, lines, flag);
                    lines.add(Component.translatable("block.coppermine.compound_gearbox.ratio", count, 1 << count)
                            .withStyle(ChatFormatting.AQUA));
                    lines.add(Component.translatable("block.coppermine.compound_gearbox.hint").withStyle(ChatFormatting.GRAY));
                    lines.add(Component.translatable("block.coppermine.compound_gearbox.ports").withStyle(ChatFormatting.GRAY));
                    lines.add(Component.translatable("block.coppermine.compound_gearbox.rotation_"
                            + ((count & 1) == 0 ? "same" : "reversed")).withStyle(ChatFormatting.GRAY));
                    lines.add(Component.translatable("block.coppermine.compound_gearbox.wrench").withStyle(ChatFormatting.DARK_GRAY));
                }
            });
            tiers.add(block);
        }
        return List.copyOf(tiers);
    }

    static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) TIERS.forEach(tier -> event.accept(tier.get()));
        });
        bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() ->
                TIERS.forEach(tier -> BlockStressValues.IMPACTS.register(tier.get(), () -> 0.0))));
    }
}
