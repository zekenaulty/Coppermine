package dev.zythis.coppermine;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.trading.Merchant;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** A view tied to one live container. Neither the merchant nor the board owns a second job ledger. */
@EventBusSubscriber(modid = "coppermine")
public final class CommissionSession {
    public interface Trade {
        Merchant coppermine$trader();
        CommissionSession coppermine$commissions();
    }

    public static CommissionSession of(AbstractContainerMenu menu) {
        if (menu instanceof VillageBoardMenu board) return board.commissions;
        return menu instanceof Trade trade ? trade.coppermine$commissions() : null;
    }

    // Reuse a button's ticket while its meaning is unchanged. In particular a moving villager's
    // coordinates can change, but a different recipient, replacement copy or new job requires a new click.
    private record Target(String village, String job, VillageBoard.Status status, UUID recipient, CompoundTag record) {}
    private record Offer(Target target, UUID ticket) {}
    private final Map<Integer, Offer> offers = new HashMap<>();
    private CompoundTag snapshot = new CompoundTag();
    private String feedback = "";
    private String feedbackJob = "";
    private boolean acting;
    private long nextRefresh;

    public CompoundTag snapshot() { return snapshot; }
    void read(CompoundTag data) { snapshot = data; }

    @SubscribeEvent static void tick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.containerMenu instanceof MerchantMenu menu) {
            var session = of(menu);
            if (session != null) session.tick(player);
        }
    }

    void tick(ServerPlayer player) {
        if (!acting && player.level().getGameTime() >= nextRefresh) refresh(player);
    }

    static void tell(ServerPlayer player, String text) {
        var session = of(player.containerMenu);
        if (session != null && session.acting) session.feedback = text;
        Copperline.say(player, text);
    }

    private record Source(BlockPos position, Villager resident) {}

    private Source source(ServerPlayer player) {
        var menu = player.containerMenu;
        if (of(menu) != this || !menu.stillValid(player) || player.isSpectator() || !player.isAlive()) return null;
        if (menu instanceof VillageBoardMenu board) return new Source(board.board, null);
        if (menu instanceof Trade trade && trade.coppermine$trader() instanceof Villager resident
                && resident.getTradingPlayer() == player && VillageCommissions.resident(player.serverLevel(), resident)
                && resident.distanceToSqr(player) <= 64) return new Source(resident.blockPosition(), resident);
        return null;
    }

    void refresh(ServerPlayer player) {
        nextRefresh = player.level().getGameTime() + 20;
        var source = source(player);
        if (source == null) {
            offers.clear();
            if (!snapshot.isEmpty()) send(player, new CompoundTag());
            return;
        }
        var listing = VillageBoard.listing(player, source.position, source.resident);
        var next = VillageBoard.snapshot(player, source.position, listing);
        var buttons = new CompoundTag();
        var available = choices(player, listing);
        offers.keySet().retainAll(available.keySet());
        available.forEach((key, target) -> {
            var offer = offers.compute(key, (k, old) -> old != null && old.target.equals(target)
                ? old : new Offer(target, UUID.randomUUID()));
            buttons.putUUID(key.toString(), offer.ticket);
        });
        next.put("Buttons", buttons);
        next.putString("Feedback", feedback);
        next.putString("FeedbackJob", feedbackJob);
        if (!next.equals(snapshot)) send(player, next);
    }

    private void send(ServerPlayer player, CompoundTag next) {
        snapshot = next;
        if (player.connection != null && player.connection.getConnection().channel() != null)
            PacketDistributor.sendToPlayer(player, new CoordinatorMenu.View(player.containerMenu.containerId, next));
    }

    private static Map<Integer, Target> choices(ServerPlayer player, VillageBoard.Listing listing) {
        var choices = new HashMap<Integer, Target>();
        if (!VillageCommissions.mayBuild(player)) return choices;
        for (int i = 0; i < listing.jobs().size(); i++) {
            var job = listing.jobs().get(i);
            var status = job.status();
            if (status != VillageBoard.Status.AVAILABLE && status != VillageBoard.Status.ACCEPTED
                    && status != VillageBoard.Status.ACTIVE) continue;
            var record = job.record();
            int offset = listing.offset(job);
            if (!record.isEmpty() && !player.level().dimension().location().toString().equals(record.getString("Dimension"))) continue;
            var target = new Target(listing.village(), job.id(), status,
                job.contact() == null ? null : job.contact().getUUID(), record.copy());
            if (status == VillageBoard.Status.ACTIVE) {
                if (!record.getBoolean("Consumed")) choices.put(offset + VillageBoardMenu.PLAN, target);
                if ((record.getBoolean("Built") || !record.contains(Blueprints.PAPER)) && job.contact() != null)
                    choices.put(offset + VillageBoardMenu.INSPECT, target);
                choices.put(offset + VillageBoardMenu.CANCEL_ACTIVE, target);
            } else {
                if (job.contact() != null && job.notes().isEmpty()) choices.put(VillageBoardMenu.ACCEPT + i, target);
                if (status == VillageBoard.Status.ACCEPTED) choices.put(offset + VillageBoardMenu.CANCEL_ACCEPTED, target);
            }
        }
        return choices;
    }

    /** Only a displayed action on this menu. Re-resolve the person and recheck the job before touching anything. */
    boolean act(ServerPlayer player, int button, UUID ticket) {
        var offer = offers.get(button);
        if (acting || offer == null || !offer.ticket.equals(ticket) || !player.containerMenu.getCarried().isEmpty()) return false;
        var source = source(player);
        if (source == null) return false;
        var listing = VillageBoard.listing(player, source.position, source.resident);
        feedbackJob = offer.target.job;
        if (!offer.target.equals(choices(player, listing).get(button))) {
            feedback = "The notice changed. Check the job and who gets credit.";
            refresh(player);
            return false;
        }
        offers.remove(button);
        feedback = "";
        acting = true;
        boolean result;
        try {
            result = perform(player, source.position, listing, listing.find(offer.target.job), button);
        } finally {
            acting = false;
        }
        if (!result && feedback.isEmpty()) feedback = "Check the job requirements and chat for details.";
        if (result && player.containerMenu instanceof VillageBoardMenu) player.inventoryMenu.sendAllDataToRemote();
        refresh(player);
        return result;
    }

    private static boolean perform(ServerPlayer player, BlockPos position, VillageBoard.Listing listing,
                                   VillageBoard.Job job, int button) {
        var ledger = VillageCommissions.ledger(player);
        var record = job.record();
        boolean works = ConstructionPlan.works(job.id()) != null;
        // An accepted sheet in a payment slot is temporarily invisible to the backpack search.
        // Neither replace nor invalidate that copy while the live trade still holds it.
        if (job.status() == VillageBoard.Status.ACCEPTED && player.containerMenu instanceof MerchantMenu menu) {
            var pending = record;
            for (int i = 0; i < 2; ++i) {
                if (pending.hasUUID("Copy") && pending.getUUID("Copy").equals(
                        Blueprints.copy(menu.getSlot(i).getItem(), player.getUUID()))) {
                    tell(player, "Return your blueprint from Trades to your inventory first.");
                    return false;
                }
            }
        }
        if (job.status() == VillageBoard.Status.ACTIVE) {
            if (record.isEmpty()) return false;
            VillageProjects.select(ledger, works ? VillageCommissions.PROJECT : VillageIndustry.ACTIVE, record);
        }
        if (button == listing.offset(job) + VillageBoardMenu.CANCEL_ACCEPTED && job.status() == VillageBoard.Status.ACCEPTED)
            VillageProjects.select(ledger, VillageBoard.PENDING, record);
        int action = button % VillageBoard.ROW_STRIDE;
        return switch (action) {
            case VillageBoardMenu.INSPECT -> (works ? VillageCommissions.inspect(player, job.contact())
                : VillageIndustry.inspect(player, job.contact())) > 0;
            case VillageBoardMenu.CANCEL_ACCEPTED -> VillageBoard.cancel(player) > 0;
            case VillageBoardMenu.PLAN, VillageBoardMenu.CANCEL_ACTIVE -> {
                var project = ledger.getCompound(works ? VillageCommissions.PROJECT : VillageIndustry.ACTIVE);
                if (action == VillageBoardMenu.PLAN && project.contains(Blueprints.PAPER)) yield Blueprints.recover(player, project) > 0;
                String command = (works ? "coppermine village " : "coppermine village industry ")
                    + (action == VillageBoardMenu.PLAN ? "plan" : "cancel");
                player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), command);
                yield true;
            }
            default -> VillageBoard.accept(player, position, job.id(), listing);
        };
    }

    public boolean available(int button) { return snapshot.getCompound("Buttons").hasUUID(Integer.toString(button)); }

    public void request(int menuId, int button) {
        if (available(button)) PacketDistributor.sendToServer(new Choice(menuId, button,
            snapshot.getCompound("Buttons").getUUID(Integer.toString(button))));
    }

    record Choice(int menu, int button, UUID ticket) implements CustomPacketPayload {
        static final Type<Choice> TYPE = new Type<>(Copperline.id("commission_choice"));
        static final StreamCodec<RegistryFriendlyByteBuf, Choice> CODEC = StreamCodec.of((buf, choice) -> {
            buf.writeVarInt(choice.menu);
            buf.writeVarInt(choice.button);
            buf.writeUUID(choice.ticket);
        }, buf -> new Choice(buf.readVarInt(), buf.readVarInt(), buf.readUUID()));
        @Override public Type<Choice> type() { return TYPE; }
        static void handle(Choice choice, IPayloadContext context) {
            context.enqueueWork(() -> {
                if (!(context.player() instanceof ServerPlayer player) || player.containerMenu.containerId != choice.menu) return;
                var session = of(player.containerMenu);
                if (session != null) session.act(player, choice.button, choice.ticket);
            });
        }
    }
}
