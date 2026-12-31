package dev.zythis.coppermine;

import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.basin.BasinRecipe;
import com.simibubi.create.content.processing.recipe.HeatCondition;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

/** A personal, profile-specific operation. Possession, including a pocket reward, cannot sign it. */
@EventBusSubscriber(modid = "coppermine")
public final class MiningProof {
    // Keep proof separate from the shop's accounting for manufactured items, even for the same material.
    static final ResourceLocation GOLD = Copperline.id("mining_proof/gold");
    static final ResourceLocation CARBON = Copperline.id("mining_proof/carbon");
    static final ResourceLocation DIAMOND = Copperline.id("mining_proof/diamond");
    private static final ResourceLocation FIRED = Copperline.id("fired_carbon_pellet");
    private static final ResourceLocation FIRING = Copperline.id("smelting/fired_carbon_pellet");
    private static final ResourceLocation FINES = Copperline.id("gold_fines");
    private static final ResourceLocation PRESS = Copperline.id("compacting/diamond_from_carbon");

    private MiningProof() {}

    static boolean gold(ServerPlayer player) { return ProductionMastery.count(player, GOLD) > 0; }
    static boolean carbon(ServerPlayer player) { return ProductionMastery.count(player, CARBON) > 0; }
    static boolean diamond(ServerPlayer player) { return ProductionMastery.count(player, DIAMOND) > 0; }
    static boolean key(ResourceLocation id) { return GOLD.equals(id) || CARBON.equals(id) || DIAMOND.equals(id); }

    private static void earn(ServerPlayer player, ResourceLocation proof) {
        var owner = ProductionMastery.issuer(player);
        if (owner == null) return;
        var credit = new ProductionMastery.Credit(owner, IndustrialProfile.active(player.server), proof);
        if (ProductionMastery.of(player.server).prove(credit))
            Copperline.say(player, "Mining · " + (proof.equals(GOLD) ? "Gold recovered" :
                    proof.equals(CARBON) ? "Carbon pellet fired" : "Diamond recovered") + " · " + credit.profile().id());
    }

    /** Called after MiningSkill has rejected placed ore, simulated players and unsuitable tools. */
    static void ore(BlockDropsEvent event, ServerPlayer player) {
        var state = event.getState();
        if (state.is(BlockTags.GOLD_ORES) && event.getDrops().stream().anyMatch(drop -> {
            var stack = drop.getItem();
            return stack.is(Items.RAW_GOLD) || stack.is(Items.GOLD_INGOT) || stack.is(Items.GOLD_NUGGET);
        })) earn(player, GOLD);
        if (state.is(BlockTags.DIAMOND_ORES) && event.getDrops().stream().anyMatch(drop -> drop.getItem().is(Items.DIAMOND)))
            earn(player, DIAMOND);
    }

    static void sifted(ServerPlayer player, ItemStack result) {
        if (FINES.equals(BuiltInRegistries.ITEM.getKey(result.getItem()))) earn(player, GOLD);
    }

    /** Only a committed workshop charge with its actual product can pay a proof. */
    static ResourceLocation workshop(WorkshopPlanner.Producer producer, ItemStack output) {
        if (producer.kind() == WorkshopPlanner.Kind.SMELT) return firing(producer.id(), output);
        if (producer.kind() == WorkshopPlanner.Kind.PROCESS && PRESS.equals(producer.id())
                && output.is(Items.DIAMOND) && producer.holder() != null && heated(producer.holder().value()))
            return DIAMOND;
        return null;
    }

    static boolean matches(ResourceLocation proof, ItemStack stack) {
        if (proof.equals(GOLD)) return stack.is(Items.GOLD_INGOT) || stack.is(Items.GOLD_NUGGET);
        if (proof.equals(DIAMOND)) return stack.is(Items.DIAMOND);
        return proof.equals(CARBON) && FIRED.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    private static ResourceLocation firing(ResourceLocation recipe, ItemStack output) {
        if (FIRING.equals(recipe) && matches(CARBON, output)) return CARBON;
        if (output.is(Items.GOLD_INGOT)) return GOLD;
        // Smelting an old tool down to a nugget is recycling.
        if (output.is(Items.GOLD_NUGGET) && recipe.getNamespace().equals("coppermine")
                && (recipe.getPath().equals("smelting/gold_fines") || recipe.getPath().equals("smelting/washed_gold_grain")))
            return GOLD;
        return null;
    }

    private static boolean heated(Recipe<?> recipe) {
        return recipe instanceof BasinRecipe basin && basin.getRequiredHeat() != HeatCondition.NONE
                && basin.getRollableResults().size() == 1 && basin.getRollableResults().getFirst().getChance() >= 1
                && basin.getRollableResults().getFirst().getStack().is(Items.DIAMOND);
    }

    // Transient identity on both sides. Packing a machine or reconnecting ends the watch.
    private static final Map<BlockEntity, Map<ServerPlayer, Long>> WATCHING = new WeakHashMap<>();

    private static boolean permitted(ServerPlayer player, BlockEntity machine) {
        if (player == null || ProductionMastery.issuer(player) == null || player.isRemoved()
                || machine.getLevel() != player.level() || machine.isRemoved()) return false;
        var pos = machine.getBlockPos();
        var level = player.serverLevel();
        return level.hasChunkAt(pos) && level.getBlockEntity(pos) == machine
                && pos.closerToCenterThan(player.position(), 8)
                && IntegrationContent.mayModify(player, pos, InteractionHand.MAIN_HAND)
                && (!(machine instanceof AbstractFurnaceBlockEntity furnace) || furnace.canOpen(player));
    }

    private static void watch(ServerPlayer player, BlockEntity machine, boolean explain) {
        if (!permitted(player, machine)) return;
        WATCHING.computeIfAbsent(machine, unused -> new WeakHashMap<>())
                .put(player, player.serverLevel().getGameTime() + 2400);
        if (explain) Copperline.say(player, "Mining · Watch within 8 blocks for the next two minutes. "
                + (machine instanceof BasinBlockEntity ? "Press a heated carbon diamond." : "Fire a carbon pellet or recover gold."));
    }

    /** Using one's own furnace normally is enough. Opening a menu alone never signs anything. */
    @SubscribeEvent static void open(PlayerContainerEvent.Open event) {
        var menu = event.getContainer();
        if (event.getEntity() instanceof ServerPlayer player
                && (menu instanceof AbstractFurnaceMenu || menu instanceof IntegratedKilnMenu)
                && menu.getSlot(0).container instanceof AbstractFurnaceBlockEntity furnace)
            watch(player, furnace, false);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void observe(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !event.getEntity().isShiftKeyDown()
                || !event.getItemStack().is(Items.PAPER) || event.getUseBlock() == TriState.FALSE
                || event.getUseItem() == TriState.FALSE || !event.getLevel().hasChunkAt(event.getPos())) return;
        var machine = event.getLevel().getBlockEntity(event.getPos());
        if (!(machine instanceof AbstractFurnaceBlockEntity || machine instanceof BasinBlockEntity)) return;
        if (event.getEntity() instanceof ServerPlayer player && player.canInteractWithBlock(event.getPos(), 0))
            watch(player, machine, true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        event.setCanceled(true);
    }

    public static void fired(AbstractFurnaceBlockEntity furnace, ResourceLocation recipe, ItemStack output) {
        WorksCredit.smelted(furnace, output);
        if (!(furnace.getLevel() instanceof ServerLevel) || !WATCHING.containsKey(furnace)) return;
        var proof = firing(recipe, output);
        if (proof != null) finish(furnace, proof);
    }

    public static void pressed(BasinBlockEntity basin, Recipe<?> recipe) {
        if (basin.getLevel() instanceof ServerLevel level && WATCHING.containsKey(basin) && heated(recipe)
                && level.getRecipeManager().byKey(PRESS).filter(holder -> holder.value() == recipe).isPresent())
            finish(basin, DIAMOND);
    }

    private static void finish(BlockEntity machine, ResourceLocation proof) {
        var observers = WATCHING.remove(machine);
        for (var entry : observers.entrySet()) {
            var player = entry.getKey();
            if (permitted(player, machine) && player.serverLevel().getGameTime() <= entry.getValue())
                earn(player, proof);
        }
    }
}
