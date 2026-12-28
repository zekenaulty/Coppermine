package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** One ordered, visitor-only message after the dimension change. No address, names, NBT or stacks. */
public record GalleryView(UUID visit, BlockPos center, boolean ada, List<Bay> bays) implements CustomPacketPayload {
    static final int LIMIT = 126;
    public static final int PAGE = 8;
    static final Type<GalleryView> TYPE = new Type<>(Copperline.id("gallery_view"));
    private static final StreamCodec<RegistryFriendlyByteBuf, Item> ITEM = ByteBufCodecs.registry(Registries.ITEM);

    public record Bay(Item item, int variant, long count) {
        public Bay {
            if (item == Items.AIR || variant < 0 || variant > LIMIT || count <= 0 || count > (long)LIMIT * Integer.MAX_VALUE)
                throw new IllegalArgumentException("Invalid gallery bay");
        }
    }

    public GalleryView {
        if (bays.size() > LIMIT) throw new IllegalArgumentException("Gallery capacity exceeded");
        bays = List.copyOf(bays);
    }

    static boolean readable(TieredStorageEntity barrel) {
        return barrel.getLootTable() == null && barrel.slots() <= LIMIT
                && (!barrel.protectedStock() || barrel.stock() != null);
    }

    // Only run on the server thread after source validation. Direct slots avoid unpacking loot or opening a menu.
    // First occupied slot determines order. Component-bearing variants get local ordinals, never custom names.
    static List<Bay> inspect(TieredStorageEntity barrel) {
        if (!readable(barrel))
            throw new IllegalArgumentException("Unsupported gallery source");
        var keys = new ArrayList<ItemStack>();
        var result = new ArrayList<Bay>();
        for (int address = 0; address < barrel.slots(); address++) {
            var slot = barrel.display(address);
            if (slot.isEmpty()) continue;
            int units = barrel.quantity(address);
            int i = 0, variant = 1;
            while (i < keys.size() && !ItemStack.isSameItemSameComponents(keys.get(i), slot)) {
                if (keys.get(i).is(slot.getItem()) && result.get(i).variant() != 0) variant++;
                i++;
            }
            if (i == keys.size()) {
                keys.add(slot);
                result.add(new Bay(slot.getItem(), slot.isComponentsPatchEmpty() ? 0 : variant, units));
            } else {
                var old = result.get(i);
                result.set(i, new Bay(old.item(), old.variant(), old.count() + units));
            }
        }
        return List.copyOf(result);
    }

    public int pages() { return Math.max(1, (bays.size() + PAGE - 1) / PAGE); }

    public List<Bay> page(int index) {
        int start = Math.floorMod(index, pages()) * PAGE;
        return bays.subList(start, Math.min(start + PAGE, bays.size()));
    }

    static final StreamCodec<RegistryFriendlyByteBuf, GalleryView> CODEC = StreamCodec.of((buf, view) -> {
        buf.writeUUID(view.visit());
        buf.writeBlockPos(view.center());
        buf.writeBoolean(view.ada());
        buf.writeByte(view.bays().size());
        for (var bay : view.bays()) {
            ITEM.encode(buf, bay.item());
            buf.writeByte(bay.variant());
            buf.writeVarLong(bay.count());
        }
    }, buf -> {
        var visit = buf.readUUID();
        var center = buf.readBlockPos();
        boolean ada = buf.readBoolean();
        int size = buf.readUnsignedByte();
        if (size > LIMIT) throw new IllegalArgumentException("Invalid gallery length");
        var bays = new ArrayList<Bay>(size);
        for (int i = 0; i < size; i++) bays.add(new Bay(ITEM.decode(buf), buf.readUnsignedByte(), buf.readVarLong()));
        return new GalleryView(visit, center, ada, bays);
    });

    @Override public Type<GalleryView> type() { return TYPE; }

    static void register(IEventBus bus) {
        bus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1").playToClient(TYPE, CODEC,
                (view, ctx) -> ctx.enqueueWork(() -> dev.zythis.coppermine.client.GalleryClient.receive(view))));
    }
}
