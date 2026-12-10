package dev.mycraft.copperline;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;

/**
 * Swappable bed cores that change what rock a Cobble Crucible forms and drills.
 * Mirrors RefineryMesh's physical swap-and-pack contract.
 */
public enum CrucibleCore implements StringRepresentable {
    NONE("none", () -> Items.COBBLESTONE, 2048),
    DEEPSLATE("deepslate", () -> Items.COBBLED_DEEPSLATE, 3072),
    NETHER("nether", () -> Items.NETHERRACK, 1024),
    OBSIDIAN("obsidian", () -> Items.OBSIDIAN, 8192);

    private final String id;
    private final Supplier<Item> product;
    private final int work;

    CrucibleCore(String id, Supplier<Item> product, int work) {
        this.id = id;
        this.product = product;
        this.work = work;
    }

    @Override
    public String getSerializedName() {
        return id;
    }

    public Item product() {
        return product.get();
    }

    public int workRequired() {
        return work;
    }

    public static boolean isValidProduct(ItemStack stack) {
        if (stack.isEmpty()) return false;
        for (CrucibleCore c : values()) {
            if (stack.is(c.product())) return true;
        }
        return false;
    }

    public static CrucibleCore of(ItemStack stack) {
        return stack.getItem() instanceof CoreItem part ? part.kind : NONE;
    }

    public ItemStack coreStack() {
        return switch (this) {
            case DEEPSLATE -> new ItemStack(FirstLavaContent.DEEPSLATE_CORE.get());
            case NETHER -> new ItemStack(FirstLavaContent.NETHER_CORE.get());
            case OBSIDIAN -> new ItemStack(FirstLavaContent.OBSIDIAN_CORE.get());
            default -> ItemStack.EMPTY;
        };
    }

    public static CrucibleCore fromName(String name) {
        for (CrucibleCore c : values()) {
            if (c.id.equals(name)) return c;
        }
        return NONE;
    }

    public static final class CoreItem extends Item {
        private final CrucibleCore kind;

        public CoreItem(CrucibleCore kind) {
            super(new Item.Properties().stacksTo(1));
            this.kind = kind;
        }

        public CrucibleCore kind() {
            return kind;
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flags) {
            super.appendHoverText(stack, context, lines, flags);
            lines.add(Component.translatable(getDescriptionId() + ".hint").withStyle(ChatFormatting.GRAY));
        }
    }
}
