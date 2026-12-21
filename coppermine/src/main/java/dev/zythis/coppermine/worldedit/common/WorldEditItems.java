package dev.zythis.coppermine.worldedit.common;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class WorldEditItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(WorldEditConstants.MODID);

    public static final DeferredItem<Item> WORLDEDIT_WAND = ITEMS.register("worldedit_wand",
            () -> new Wand(new Item.Properties().stacksTo(1)));

    private WorldEditItems() {
    }

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
        modEventBus.addListener(WorldEditItems::creativeTabs);
    }

    private static void creativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) event.accept(WORLDEDIT_WAND.get());
    }

    public static boolean isWand(ItemStack stack) {
        return stack != null && stack.is(WORLDEDIT_WAND.get());
    }

    /** Selection happens in the server's click events; the wand itself never breaks, places or uses blocks. */
    static final class Wand extends Item {
        Wand(Properties properties) {
            super(properties);
        }

        @Override
        public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player player) {
            return false;
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            return InteractionResult.sidedSuccess(context.getLevel().isClientSide());
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("item.coppermine.worldedit_wand.hint").withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("item.coppermine.worldedit_wand.commands").withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
