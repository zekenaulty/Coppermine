package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** One grain is a personal find on a paid hand rinse. The two items themselves can change hands. */
public final class FoldstoneContent {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "coppermine");
    public static final DeferredHolder<Item, Item> GRAIN = ITEMS.register("foldstone_grain", FoldstoneContent::part);
    public static final DeferredHolder<Item, Item> FITTING = ITEMS.register("foldstone_fitting", FoldstoneContent::part);
    static final String DISCOVERY = "quarry/foldstone_grain";
    static final String RECEIPT = "FoldstoneDelivered";

    private FoldstoneContent() {}

    private static Item part() {
        return new Item(new Item.Properties()) {
            @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flags) {
                super.appendHoverText(stack, context, lines, flags);
                lines.add(Component.translatable(getDescriptionId() + ".hint"));
            }
        };
    }

    static void register(IEventBus bus) {
        ITEMS.register(bus);
        bus.addListener(FoldstoneContent::creative);
    }

    private static void creative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
            event.accept(GRAIN.get());
            event.accept(FITTING.get());
        }
    }

    /** The persisted receipt survives death, team changes and revocation of either sift advancement. */
    static boolean discovered(ServerPlayer player) {
        return Copperline.data(player).getBoolean(RECEIPT);
    }

    static void delivered(ServerPlayer player) {
        boolean first = !discovered(player);
        if (first) Copperline.data(player).putBoolean(RECEIPT, true);
        // A real repeat may restore the visible fact. Only the original receipt earns Ada's parcel.
        Copperline.record(player, DISCOVERY);
        if (!first) return;
        player.sendSystemMessage(Component.translatable("message.coppermine.foldstone.found").withStyle(ChatFormatting.AQUA));
        FoldstoneReward.earned(player);
    }
}
