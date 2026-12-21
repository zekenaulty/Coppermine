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
        }
    }
}
