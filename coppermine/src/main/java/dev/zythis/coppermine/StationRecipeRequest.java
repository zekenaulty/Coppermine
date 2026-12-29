package dev.zythis.coppermine;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** A single transfer, including the identities JEI normally discards after planning. */
public record StationRecipeRequest(int menuId, int ticket, ResourceLocation recipe, boolean maximum,
                                   int replyId, List<Move> moves) implements CustomPacketPayload {
    public record Move(int from, int to, int count, ItemStack key) {}

    public StationRecipeRequest { moves = List.copyOf(moves); }

    static final Type<StationRecipeRequest> TYPE = new Type<>(Copperline.id("station_recipe"));
    @Override public Type<StationRecipeRequest> type() { return TYPE; }

    private static final int MAX_MOVES = 64, MAX_BYTES = 30 * 1024;
    static final StreamCodec<RegistryFriendlyByteBuf, StationRecipeRequest> CODEC = StreamCodec.of(
            (out, request) -> {
                out.writeVarInt(request.menuId);
                out.writeInt(request.ticket);
                out.writeResourceLocation(request.recipe);
                out.writeBoolean(request.maximum);
                out.writeInt(request.replyId);
                out.writeVarInt(request.moves.size());
                for (var move : request.moves) {
                    out.writeVarInt(move.from);
                    out.writeVarInt(move.to);
                    out.writeVarInt(move.count);
                    ItemStack.STREAM_CODEC.encode(out, move.key);
                }
            }, in -> {
                if (in.readableBytes() > MAX_BYTES) throw new IllegalArgumentException("Oversized station recipe");
                int menu = in.readVarInt(), ticket = in.readInt();
                var recipe = in.readResourceLocation();
                boolean maximum = in.readBoolean();
                int reply = in.readInt(), size = in.readVarInt();
                if (size < 1 || size > MAX_MOVES) throw new IllegalArgumentException("Invalid station move count");
                var moves = new ArrayList<Move>(size);
                for (int i = 0; i < size; i++)
                    moves.add(new Move(in.readVarInt(), in.readVarInt(), in.readVarInt(), ItemStack.STREAM_CODEC.decode(in)));
                return new StationRecipeRequest(menu, ticket, recipe, maximum, reply, moves);
            });

    public boolean fits(net.minecraft.core.RegistryAccess registries) {
        if (ticket == 0 || moves.isEmpty() || moves.size() > MAX_MOVES) return false;
        var out = new RegistryFriendlyByteBuf(Unpooled.buffer(256, MAX_BYTES), registries);
        try {
            CODEC.encode(out, this);
            return true;
        } catch (IndexOutOfBoundsException tooLarge) {
            return false;
        } finally {
            out.release();
        }
    }

    static void handle(StationRecipeRequest request, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player && ModList.get().isLoaded("jei"))
                StationJeiOrders.handle(request, player, ctx);
        });
    }

    static void refresh(ProjectTableMenu menu, ServerPlayer player) {
        menu.broadcastFullState();
        player.displayClientMessage(Component.translatable("gui.coppermine.project_table.jei_changed"), false);
    }

    /** Never assemble from a submitted stack. Reconstruct the proposed input from live slots. */
    boolean matches(ServerPlayer player, ProjectTableMenu menu) {
        if (player.containerMenu != menu || menu.containerId != menuId || ticket == 0 || ticket != menu.transferPlan()
                || !player.isAlive() || player.isSpectator() || !menu.stillValid(player)
                || menu.isPinned() || menu.showingSides() || moves.isEmpty() || moves.size() > MAX_MOVES) return false;
        var inventory = menu.transferInventorySlots();
        var cells = new ArrayList<>(java.util.Collections.nCopies(9, ItemStack.EMPTY));
        for (var move : moves) {
            if (move.from < 1 || move.from >= menu.slots.size() || move.to < 1 || move.to > 9
                    || move.count <= 0 || move.key.getCount() != 1) return false;
            var source = menu.getSlot(move.from);
            if (move.from > 9 && !inventory.contains(source)) return false;
            var live = source.getItem();
            if (live.isEmpty() || !ItemStack.isSameItemSameComponents(live, move.key) || !source.mayPickup(player))
                return false;
            var cell = cells.get(move.to - 1);
            if (move.count > live.getMaxStackSize() - cell.getCount()) return false;
            if (cell.isEmpty()) cells.set(move.to - 1, live.copyWithCount(move.count));
            else if (ItemStack.isSameItemSameComponents(cell, live)) cell.grow(move.count);
            else return false;
        }
        var level = player.serverLevel();
        var input = CraftingInput.ofPositioned(3, 3, cells).input();
        var id = recipe;
        // JEI shows a separate example for each Omni core. Only the matching real repair is eligible.
        if (recipe.getNamespace().equals("coppermine") && recipe.getPath().startsWith("jei/omni_repair/")) {
            if (cells.stream().noneMatch(s -> !s.isEmpty() && !OmniTool.is(s)
                    && recipe.getPath().equals("jei/omni_repair/" + BuiltInRegistries.ITEM.getKey(s.getItem()).getPath())))
                return false;
            id = Copperline.id("omni_tool_repair");
        }
        var holder = level.getRecipeManager().byKey(id).orElse(null);
        return holder != null && holder.value() instanceof CraftingRecipe craft && craft.matches(input, level);
    }
}
