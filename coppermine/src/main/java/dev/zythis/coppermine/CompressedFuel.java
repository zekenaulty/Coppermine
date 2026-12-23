package dev.zythis.coppermine;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Containers;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Compressed fuel for furnaces, smokers and blast furnaces (#379).
 *
 * <p>A compressed block whose family base burns in a furnace burns there too, worth the base's own burn for each base
 * item it holds: 9^tier of them. Taking one lights the furnace for one base burn and puts the rest in that furnace's
 * reserve, counted in whole base items. Each later time the furnace would take new fuel, it draws one base item from
 * the reserve first. So the block is spent exactly once, nothing is prepaid, every burn stays the base's own length
 * (within what a furnace saves and its gauge can show), and a furnace with nothing to cook goes out and keeps its
 * reserve, as vanilla keeps unburned fuel.
 *
 * <p>Only the furnace family takes compressed fuel: its fuel slot, shift-click and hoppers. The compressed items report
 * no burn time of their own, so blaze burners, generators and everything else that reads burn times is unchanged. A
 * family whose base does not burn never becomes fuel. Breaking the furnace drops its reserve back as compressed blocks
 * in exact denominations; only the current flame is lost, as in vanilla.
 */
public final class CompressedFuel {
    private CompressedFuel() {}

    /** Unburned base items a furnace holds from compressed fuel it took. */
    public record Reserve(Item base, long units) {
        public static final Reserve NONE = new Reserve(Items.AIR, 0);
        static final Codec<Reserve> CODEC = RecordCodecBuilder.create(i -> i.group(
            BuiltInRegistries.ITEM.byNameCodec().fieldOf("base").forGetter(Reserve::base),
            Codec.LONG.validate(n -> n >= 0 ? DataResult.success(n) : DataResult.error(() -> "Negative fuel reserve " + n))
                .fieldOf("units").forGetter(Reserve::units)).apply(i, Reserve::new));

        public boolean empty() { return units <= 0; }
        Reserve less() { return units <= 1 ? NONE : new Reserve(base, units - 1); }
    }

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
        DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, "coppermine");
    public static final Supplier<AttachmentType<Reserve>> RESERVE = ATTACHMENTS.register("fuel_reserve",
        () -> AttachmentType.builder(() -> Reserve.NONE).serialize(Reserve.CODEC, reserve -> !reserve.empty()).build());

    static void register(IEventBus bus) { ATTACHMENTS.register(bus); }

    /** The furnace whose last fuel came from its reserve, so its fuel slot must not be spent this tick. */
    private static AbstractFurnaceBlockEntity drawn;

    public static Reserve reserve(AbstractFurnaceBlockEntity furnace) {
        return furnace.hasData(RESERVE) ? furnace.getData(RESERVE) : Reserve.NONE;
    }

    public static boolean hasReserve(AbstractFurnaceBlockEntity furnace) {
        return !reserve(furnace).empty();
    }

    private static void store(AbstractFurnaceBlockEntity furnace, Reserve reserve) {
        if (reserve.empty()) furnace.removeData(RESERVE);
        else furnace.setData(RESERVE, reserve);
        furnace.setChanged();
    }

    /** Whether a furnace of {@code type} takes {@code stack} as compressed fuel: its base burns there. */
    public static boolean burns(ItemStack stack, RecipeType<?> type) {
        var base = ResourceCompression.base(stack);
        return base != null && new ItemStack(base).getBurnTime(type) > 0;
    }

    /**
     * The furnace's next burn, in place of {@code getBurnDuration(fuel)} when it takes new fuel. {@code burnTime} is the
     * furnace's own rule for one stack. A burn from the reserve leaves the fuel slot alone; see {@link #drewReserve}.
     */
    public static int take(AbstractFurnaceBlockEntity furnace, ItemStack fuel, ToIntFunction<ItemStack> burnTime) {
        drawn = null;
        var reserve = reserve(furnace);
        if (!reserve.empty()) {
            int burn = burnTime.applyAsInt(new ItemStack(reserve.base()));
            if (burn > 0) {
                store(furnace, reserve.less());
                drawn = furnace;
                return burn;
            }
            // The base no longer burns here (the pack's fuel rules changed). Keep the reserve as it is, and take no
            // more compressed fuel on top of it, so nothing mixes or is lost.
            return ResourceCompression.base(fuel) != null ? 0 : burnTime.applyAsInt(fuel);
        }
        var base = ResourceCompression.base(fuel);
        if (base == null) return burnTime.applyAsInt(fuel);
        int burn = burnTime.applyAsInt(new ItemStack(base));
        if (burn > 0) store(furnace, new Reserve(base, ResourceCompression.units(fuel) - 1));
        return burn;
    }

    /** Whether {@code furnace}'s fuel this tick came from its reserve, so the fuel slot is not spent. */
    public static boolean drewReserve(AbstractFurnaceBlockEntity furnace) {
        return drawn == furnace;
    }

    /** The compressed block's tooltip line when its base is furnace fuel (#379). */
    static final String FUEL_KEY = "block.coppermine.compression.fuel";
    static final String FUEL = "Furnace fuel: burns one %s at a time. The furnace keeps the rest in reserve and drops it if broken.";
    /** What Jade shows for a furnace's reserve (#379): the reserve lives on the server, so players can't see it otherwise. */
    static final String RESERVE_KEY = "jade.coppermine.fuel_reserve";
    static final String RESERVE_TEXT = "Fuel reserve: %s × %s";
    static final String RESERVE_BREAK_KEY = "jade.coppermine.fuel_reserve.break";
    static final String RESERVE_BREAK = "Breaking the furnace returns the unused fuel.";

    public static Component fuelLine(ItemStack stack) {
        var base = ResourceCompression.base(stack);
        return Component.translatableWithFallback(FUEL_KEY, FUEL, new ItemStack(base).getHoverName()).withStyle(ChatFormatting.GRAY);
    }

    /** The lines Jade shows for a furnace holding {@code units} of {@code base} in reserve; none for an empty reserve. */
    public static List<Component> reserveLines(Item base, long units) {
        if (units <= 0 || base == null || base == Items.AIR) return List.of();
        return List.of(Component.translatableWithFallback(RESERVE_KEY, RESERVE_TEXT, units, new ItemStack(base).getHoverName()),
            Component.translatableWithFallback(RESERVE_BREAK_KEY, RESERVE_BREAK).withStyle(ChatFormatting.GRAY));
    }

    /** Drops a removed furnace's reserve as compressed blocks, highest tiers first, adding up to exactly what it held. */
    public static void spill(Level level, BlockPos pos, AbstractFurnaceBlockEntity furnace) {
        var reserve = reserve(furnace);
        if (reserve.empty()) return;
        store(furnace, Reserve.NONE);
        for (var stack : ResourceCompression.denominations(reserve.base(), reserve.units()))
            Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
    }
}
