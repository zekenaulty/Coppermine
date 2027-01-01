package dev.zythis.coppermine;

import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.INBTSerializable;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Player saves omit the cursor even when a workshop has already paid for it. */
final class WorkshopCursor implements INBTSerializable<Tag> {
    private static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, "coppermine");
    private static final Supplier<AttachmentType<WorkshopCursor>> CURSOR = TYPES.register("workshop_cursor",
            () -> AttachmentType.<Tag, WorkshopCursor>serializable(holder -> new WorkshopCursor((ServerPlayer) holder))
                    // A player clone (including End return) isn't a load from disk.
                    .copyHandler((old, holder, registries) -> null).build());

    static void register(IEventBus bus) {
        TYPES.register(bus);
        NeoForge.EVENT_BUS.addListener(WorkshopCursor::login);
    }

    private final ServerPlayer owner;
    private ItemStack pending = ItemStack.EMPTY;

    private WorkshopCursor(ServerPlayer owner) {
        this.owner = owner;
    }

    static void watch(ServerPlayer player) {
        player.getData(CURSOR.get());
    }

    @Override public Tag serializeNBT(HolderLookup.Provider registries) {
        if (!pending.isEmpty()) return pending.save(registries);
        // Take a fresh snapshot without touching the live stack. A later save must see
        // an empty or spent cursor, even if it changed in place between two clicks.
        // Other menus keep vanilla's rule, except while their cursor holds stock a worn belt has paid out (#955).
        var menu = owner.containerMenu;
        if (menu.getCarried().isEmpty() || !(menu instanceof StationInventoryMenu) && !BeltLoan.active(menu)) return null;
        // Vanilla saves a departing player before dropping the cursor. The arena
        // and orderly shutdown have their own return paths.
        if (!owner.isAlive() || owner.hasDisconnected() || MonsterArena.inside(owner) || MonsterArena.active(owner))
            return null;
        return menu.getCarried().save(registries);
    }

    @Override public void deserializeNBT(HolderLookup.Provider registries, Tag tag) {
        // Attachments load before the inventory. Wait for login to return this stack.
        pending = ItemStack.parse(registries, tag).orElse(ItemStack.EMPTY);
    }

    private static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) recover(player);
    }

    static void recover(ServerPlayer player) {
        var cursor = player.getExistingDataOrNull(CURSOR.get());
        if (cursor == null || cursor.pending.isEmpty()) return;
        var stack = cursor.pending;
        cursor.pending = ItemStack.EMPTY;
        player.getInventory().placeItemBackInInventory(stack);
    }
}
