package dev.zythis.coppermine;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The same reversible chains back the crafting recipes and opt-in companion storage. */
public final class ResourceCompression {
    private ResourceCompression() {}

    private static final Map<ResourceLocation, ResourceLocation> PACK = new HashMap<>();
    private static final Map<ResourceLocation, ResourceLocation> UNPACK = new HashMap<>();
    /** Each compressed block's base and tier, and each base's tiers in order (#379). Fixed at startup. */
    private static final Map<ResourceLocation, Grade> GRADES = new HashMap<>();
    private static final Map<ResourceLocation, List<ResourceLocation>> TIERS = new HashMap<>();

    /** The base a plain compressed block holds, or null for anything else (named or otherwise changed stacks too). */
    public static Item base(ItemStack stack) {
        var grade = grade(stack);
        return grade == null ? null : BuiltInRegistries.ITEM.get(grade.base);
    }

    /** A plain compressed block's tier, 1 to 9, or 0 for anything else. */
    public static int tier(ItemStack stack) {
        var grade = grade(stack);
        return grade == null ? 0 : grade.tier;
    }

    /** How many base items one plain compressed block holds (9^tier), or 0 for anything else. */
    public static long units(ItemStack stack) {
        int tier = tier(stack);
        return tier == 0 ? 0 : power(tier);
    }

    private static Grade grade(ItemStack stack) {
        if (stack.isEmpty() || !stack.isComponentsPatchEmpty()) return null;
        return GRADES.get(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    /** 9^tier, checked. */
    static long power(int tier) {
        long units = 1;
        for (int i = 0; i < tier; i++) units = Math.multiplyExact(units, 9L);
        return units;
    }

    /** The highest compressed tier of {@code base}, or 0 when it has none. */
    public static int topTier(Item base) {
        var tiers = TIERS.get(BuiltInRegistries.ITEM.getKey(base));
        return tiers == null ? 0 : tiers.size();
    }

    /** {@code base} itself at tier 0, or its compressed block at {@code tier}. */
    public static Item tierItem(Item base, int tier) {
        if (tier == 0) return base;
        var tiers = TIERS.get(BuiltInRegistries.ITEM.getKey(base));
        if (tiers == null || tier < 0 || tier > tiers.size()) throw new IllegalArgumentException(base + " has no tier " + tier);
        return BuiltInRegistries.ITEM.get(tiers.get(tier - 1));
    }

    /**
     * {@code units} base items as the fewest plain stacks: the highest tiers first, then the base. The stacks add up to
     * exactly {@code units}; none is larger than its item's stack size.
     */
    public static List<ItemStack> denominations(Item base, long units) {
        if (units < 0) throw new IllegalArgumentException("Negative amount " + units);
        var out = new ArrayList<ItemStack>();
        for (int tier = topTier(base); tier >= 0 && units > 0; tier--) {
            long each = power(tier), count = units / each;
            units -= count * each;
            var item = tierItem(base, tier);
            for (int max = item.getDefaultMaxStackSize(); count > 0; count -= Math.min(count, max))
                out.add(new ItemStack(item, (int) Math.min(count, max)));
        }
        return out;
    }

    /** Quote the result of packing nine. The caller counts, pays and stores the batch atomically. */
    public static ItemStack compress(ItemStack sample) {
        return result(sample, PACK, 1);
    }

    /** Quote the result of opening one, including existing reversible storage like a coal block. */
    public static ItemStack expand(ItemStack sample) {
        return result(sample, UNPACK, 9);
    }

    private static ItemStack result(ItemStack sample, Map<ResourceLocation, ResourceLocation> routes, int count) {
        if (sample.isEmpty() || !sample.isComponentsPatchEmpty()) return ItemStack.EMPTY;
        var id = routes.get(BuiltInRegistries.ITEM.getKey(sample.getItem()));
        return id == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.get(id), count);
    }

    private static void link(ResourceLocation small, ResourceLocation large) {
        if (PACK.putIfAbsent(small, large) != null || UNPACK.putIfAbsent(large, small) != null)
            throw new IllegalStateException("Ambiguous compression step " + small + " → " + large);
    }

    // Generated alongside the recipes. Registry membership is fixed at startup, never on a datapack reload.
    private record Family(List<String> base, List<String> tiers) {}

    private static Family[] families() {
        try (var in = ResourceCompression.class.getResourceAsStream("/data/coppermine/copperline/compression.json")) {
            if (in == null) throw new IllegalStateException("Missing generated compression registry");
            return new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), Family[].class);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read compression registry", e);
        }
    }

    static void register(IEventBus bus) {
        var blocks = DeferredRegister.create(Registries.BLOCK, "coppermine");
        var items = DeferredRegister.create(Registries.ITEM, "coppermine");
        var tabs = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, "coppermine");
        var display = new ArrayList<DeferredHolder<Item, ? extends Item>>();
        for (var family : families()) {
            var previous = ResourceLocation.parse(family.base.getFirst());
            for (int i = 1; i < family.base.size(); i++) {
                var next = ResourceLocation.parse(family.base.get(i));
                link(previous, next);
                previous = next;
            }
            var base = previous;
            long count = 1;
            for (int i = 0; i < family.tiers.size(); i++) {
                var name = family.tiers.get(i);
                var next = Copperline.id(name);
                link(previous, next);
                count = Math.multiplyExact(count, 9L);
                var grade = new Grade(base, previous, i + 1, NumberFormat.getIntegerInstance(Locale.US).format(count));
                GRADES.put(next, grade);
                TIERS.computeIfAbsent(base, b -> new ArrayList<>()).add(next);
                var block = blocks.register(name, () -> new CompressedBlock(grade));
                display.add(items.register(name, () -> new CompressedBlockItem(block.get(), grade)));
                previous = next;
            }
        }
        tabs.register("compressed_resources", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.coppermine.compressed_resources"))
                .withSearchBar()
                .icon(() -> display.getFirst().get().getDefaultInstance())
                .displayItems((parameters, output) -> display.forEach(item -> output.accept(item.get())))
                .build());
        blocks.register(bus);
        items.register(bus);
        tabs.register(bus);
    }

    private record Grade(ResourceLocation base, ResourceLocation previous, int tier, String units) {
        Component material() {
            return BuiltInRegistries.ITEM.get(base).getDefaultInstance().getHoverName();
        }

        MutableComponent name() {
            return Component.translatable("block.coppermine.compression.name", tier, material());
        }
    }

    private static final class CompressedBlock extends Block {
        private final Grade grade;

        CompressedBlock(Grade grade) {
            super(BlockBehaviour.Properties.of().strength(2.0F, 6.0F).sound(SoundType.METAL));
            this.grade = grade;
        }

        @Override public MutableComponent getName() { return grade.name(); }
    }

    private static final class CompressedBlockItem extends BlockItem {
        private final Grade grade;

        CompressedBlockItem(Block block, Grade grade) {
            super(block, grade.base.equals(ResourceLocation.withDefaultNamespace("netherite_block"))
                    ? new Item.Properties().fireResistant() : new Item.Properties());
            this.grade = grade;
        }

        @Override public Component getName(ItemStack stack) { return grade.name(); }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flags) {
            super.appendHoverText(stack, context, lines, flags);
            var previous = BuiltInRegistries.ITEM.get(grade.previous).getDefaultInstance().getHoverName();
            lines.add(Component.translatable("block.coppermine.compression.contents", grade.units, grade.material()).withStyle(ChatFormatting.GOLD));
            lines.add(Component.translatable("block.coppermine.compression.unpack", previous).withStyle(ChatFormatting.AQUA));
            if (PACK.containsKey(BuiltInRegistries.ITEM.getKey(this)))
                lines.add(Component.translatable("block.coppermine.compression.more").withStyle(ChatFormatting.GRAY));
            if (CompressedFuel.burns(stack, net.minecraft.world.item.crafting.RecipeType.SMELTING))
                lines.add(CompressedFuel.fuelLine(stack));
        }
    }
}
