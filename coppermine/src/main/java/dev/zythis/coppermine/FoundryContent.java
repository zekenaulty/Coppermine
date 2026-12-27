package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class FoundryContent {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, "coppermine");
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "coppermine");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "coppermine");
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, "coppermine");

    public static final DeferredHolder<Block, FoundryBlock> FOUNDRY = BLOCKS.register("industrial_foundry",
            () -> new FoundryBlock(RefinerContent.caseProperties().pushReaction(PushReaction.BLOCK)
                    .lightLevel(s -> s.getValue(FoundryBlock.ACTIVE) ? 12 : 0)));
    public static final DeferredHolder<Block, FoundrySupportBlock> SUPPORT = BLOCKS.register("foundry_support",
            () -> new FoundrySupportBlock(RefinerContent.caseProperties().pushReaction(PushReaction.BLOCK)));
    public static final DeferredHolder<Item, Item> MOLD = ITEMS.register("bed_mold", FoundryContent::part);
    public static final DeferredHolder<Item, Item> BEDPLATE = ITEMS.register("one_piece_bedplate", FoundryContent::part);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FoundryEntity>> ENTITY = ENTITIES.register("industrial_foundry",
            () -> BlockEntityType.Builder.of(FoundryEntity::new, FOUNDRY.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FoundrySupportEntity>> END = ENTITIES.register("foundry_support",
            () -> BlockEntityType.Builder.of(FoundrySupportEntity::new, SUPPORT.get()).build(null));
    public static final DeferredHolder<MenuType<?>, MenuType<FoundryMenu>> MENU = MENUS.register("industrial_foundry",
            () -> IMenuTypeExtension.create(FoundryMenu::new));
    public static final DeferredHolder<MenuType<?>, MenuType<RefineryHallMenu>> HALL_MENU = MENUS.register("refinery_hall",
            () -> IMenuTypeExtension.create(RefineryHallMenu::new));

    private FoundryContent() {}

    private static Item part() {
        return new Item(new Item.Properties().stacksTo(1)) {
            @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
                lines.add(Component.translatable(getDescriptionId() + ".hint"));
            }
        };
    }

    private static BlockItem housing(Block block) {
        return new BlockItem(block, new Item.Properties()) {
            @Override public int getMaxStackSize(ItemStack stack) {
                return stack.has(FanModuleContent.CARGO.get()) ? 1 : super.getMaxStackSize(stack);
            }

            @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
                super.appendHoverText(stack, context, lines, flag);
                lines.add(Component.translatable(getDescriptionId() + ".hint"));
                if (stack.has(FanModuleContent.CARGO.get()))
                    lines.add(Component.translatable("item.coppermine.workshop.packed"));
            }
        };
    }

    static void register(IEventBus bus) {
        ITEMS.register("industrial_foundry", () -> housing(FOUNDRY.get()));
        ITEMS.register("foundry_support", () -> housing(SUPPORT.get()));
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        bus.addListener(FoundryContent::tab);
    }

    private static void tab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(FOUNDRY.get());
            event.accept(SUPPORT.get());
        }
        if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
            event.accept(MOLD.get());
            event.accept(BEDPLATE.get());
        }
    }
}
