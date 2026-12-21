package dev.zythis.coppermine;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.common.util.FakePlayer;

import static dev.zythis.coppermine.IntegrationPlan.Mastery.*;

/** A player watches a real run at one installed machine. Only the earned lesson travels. */
@EventBusSubscriber(modid="coppermine")
final class WorksCommission {
    private static final String PREVIOUS_MAKER = "WorksBeforeCommissioning";
    private static final int WAITING = -1, IRON = 1, COPPER = 2, ZINC = 4;
    private static final int BOTH = CRUSHER_GRIT.bit | QUARRY_FINES.bit;

    // Snapshot old receipts on the first knowledge check (normally login). Persist a negative decision too.
    // A later Easy craft, a gift or the current drawing's requirements cannot sign the trials.
    static int previousMaker(ServerPlayer player) {
        var data = Copperline.data(player);
        if (!data.contains(PREVIOUS_MAKER)) {
            data.putBoolean(PREVIOUS_MAKER, Copperline.has(player, "quarry/made_refinery_works")
                    || Copperline.has(player, "quarry/made_advanced_refinery"));
        }
        return data.getBoolean(PREVIOUS_MAKER) ? BOTH : 0;
    }

    /** Read the actual drawing, including a profile change, when offering a replacement in the shop. */
    static boolean qualified(ServerPlayer player) {
        var recipe = player.serverLevel().getRecipeManager().byKey(Copperline.id("integration/refinery_works"));
        return recipe.isPresent() && recipe.get().value() instanceof IntegrationPlan plan
                && (plan.missing(earned(player)) & BOTH) == 0;
    }

    private final BlockEntity machine;
    private final IntegrationPlan.Mastery lesson;
    // Values are the metals still owed to this witness from a single unmeshed charge.
    // Transient by design. A stored kit, player reconnect or unloaded chunk requires a new observation.
    private final Map<ServerPlayer,Integer> crew = new WeakHashMap<>();

    WorksCommission(BlockEntity machine, IntegrationPlan.Mastery lesson) {
        this.machine = machine;
        this.lesson = lesson;
    }

    private boolean permitted(ServerPlayer player) {
        if (player == null || player instanceof FakePlayer || !player.isAlive() || player.isSpectator()
                || player.level() != machine.getLevel() || machine.isRemoved()) return false;
        var at = machine.getBlockPos();
        var level = player.serverLevel();
        if (!level.hasChunkAt(at) || level.getBlockEntity(at) != machine
                || !at.closerToCenterThan(player.position(), 8)) return false;
        return machine instanceof RollCrusherEntity crusher
                ? RollCrusherBlock.permitted(player, crusher, InteractionHand.MAIN_HAND)
                : IntegrationContent.mayModify(player, at, InteractionHand.MAIN_HAND);
    }

    void watch(ServerPlayer player, boolean requested) {
        if (!permitted(player)) return;
        if (lesson.in(earned(player))) {
            if (requested) Copperline.say(player, "You have already learned this Works operation.");
            return;
        }
        if (crew.putIfAbsent(player, WAITING) == null || requested)
            Copperline.say(player, lesson == CRUSHER_GRIT
                    ? "Works trial · Stay within 8 blocks while the rolls turn cobbled deepslate into redstone grit."
                    : "Works trial · Stay within 8 blocks. Run Full line without a mesh and leave room for iron, copper and zinc fines.");
    }

    /** Automated workshops and other permitted players can opt into the next charge without handling inputs. */
    @SubscribeEvent(priority=EventPriority.LOWEST)
    static void observe(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !event.getEntity().isShiftKeyDown()
                || !event.getItemStack().is(Items.PAPER) || event.getUseBlock() == TriState.FALSE
                || event.getUseItem() == TriState.FALSE) return;
        var level = event.getLevel();
        if (!level.hasChunkAt(event.getPos())) return;
        var machine = level.getBlockEntity(event.getPos());
        if (!(machine instanceof RollCrusherEntity || machine instanceof QuarryRefineryEntity)) return;
        if (event.getEntity() instanceof ServerPlayer player && player.canInteractWithBlock(event.getPos(), 0)) {
            if (machine instanceof RollCrusherEntity crusher) crusher.watch(player, true);
            else ((QuarryRefineryEntity)machine).commission.watch(player, true);
        }
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        event.setCanceled(true);
    }

    void crushed(ItemStack feed, Iterable<ItemStack> products) {
        if (crew.isEmpty() || !feed.is(Items.COBBLED_DEEPSLATE)) return;
        for (var stack : products) {
            if (BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(Copperline.id("redstone_grit"))) {
                for (var player : crew.keySet()) complete(player);
                crew.clear();
                return;
            }
        }
    }

    /** Start over on every final roll, including refunds and mesh draws. Never pool partial payouts. */
    void finalRoll(boolean ordinary) {
        crew.replaceAll((player, flags) -> ordinary ? IRON | COPPER | ZINC : WAITING);
    }

    /** Called only for metal that fits in the committed output tray, before any overflow disposal. */
    int fraction(ItemStack product) {
        if (crew.isEmpty()) return 0;
        var id = BuiltInRegistries.ITEM.getKey(product.getItem());
        if (!id.getNamespace().equals("coppermine")) return 0;
        return switch (id.getPath()) {
            case "iron_fines" -> IRON;
            case "copper_fines" -> COPPER;
            case "zinc_fines" -> ZINC;
            default -> 0;
        };
    }

    void delivered(int metals) {
        if (metals == 0) return;
        crew.replaceAll((player, owed) -> owed == WAITING ? WAITING : owed & ~metals);
        crew.entrySet().removeIf(entry -> {
            if (entry.getValue() != 0) return false;
            complete(entry.getKey());
            return true;
        });
    }

    private void complete(ServerPlayer player) {
        if (!permitted(player) || lesson.in(earned(player))
                || player.server.getAdvancements().get(Copperline.id(lesson.advancement)) == null) return;
        Copperline.record(player, lesson.advancement);
        Copperline.say(player, lesson == CRUSHER_GRIT
                ? "Works trial signed · Redstone grit from the Paired Roll Crusher."
                : "Works trial signed · Iron, copper and zinc fines from the Quarry.");
        Copperline.ring(player.serverLevel(), machine.getBlockPos(), 1.1f);
    }
}
