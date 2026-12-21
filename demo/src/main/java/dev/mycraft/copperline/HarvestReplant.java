package dev.mycraft.copperline;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

/** Paid, optional replanting of a single crop after a successful player break. */
final class HarvestReplant {
    private HarvestReplant() {}

    private static boolean learned(ServerPlayer player) {
        return PassiveSkillEffects.eligible(player) && SkillTrees.rank(player, "harvest_replant") > 0;
    }

    private static int toggle(ServerPlayer player, Boolean enabled) {
        if (!learned(player)) {
            Copperline.say(player, "Learn the Harvest replant talent first.");
            return 0;
        }
        var settings = SkillTrees.allocation(player, SkillTrees.Skill.HARVEST);
        if (enabled != null) settings.putBoolean("Replant", enabled);
        Copperline.say(player, "Replant " + (settings.getBoolean("Replant") ? "on" : "off")
            + " · Uses one dropped seed or vegetable per ripe field crop. Crouch to skip. /coppermine harvest replant on|off");
        return 1;
    }

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("replant").executes(ctx -> toggle(ctx.getSource().getPlayerOrException(), null))
            .then(Commands.literal("on").executes(ctx -> toggle(ctx.getSource().getPlayerOrException(), true)))
            .then(Commands.literal("off").executes(ctx -> toggle(ctx.getSource().getPlayerOrException(), false)));
    }

    static void onBreak(BlockDropsEvent event, ServerPlayer player) {
        var state = event.getState();
        if (!(state.is(Blocks.WHEAT) || state.is(Blocks.BEETROOTS) || state.is(Blocks.CARROTS) || state.is(Blocks.POTATOES))
            || !(state.getBlock() instanceof CropBlock crop) || !crop.isMaxAge(state)
            || event.isCanceled() || event.getBreaker() != player || HarvestSkill.activeRightClickHarvester() != null
            || player.isShiftKeyDown() || !learned(player)
            || !SkillTrees.readAllocation(player, SkillTrees.Skill.HARVEST).getBoolean("Replant")) return;

        var level = event.getLevel();
        var pos = event.getPos();
        var seedling = crop.getStateForAge(0);
        if (level != player.level() || !level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)
            || !player.canInteractWithBlock(pos, 0) || !level.getBlockState(pos).isAir()
            || !seedling.canSurvive(level, pos) || !IntegrationContent.mayModify(player, pos, InteractionHand.MAIN_HAND)) return;

        // A canceled placement returns the exact original drops. Never spend inventory or bonus items.
        var drops = event.getDrops().iterator();
        while (drops.hasNext()) {
            var drop = drops.next();
            var stack = drop.getItem();
            if (drop.isRemoved() || stack.isEmpty() || !(stack.getItem() instanceof BlockItem seed)
                || seed.getBlock() != crop || !stack.getComponentsPatch().isEmpty()) continue;
            var snapshot = BlockSnapshot.create(level.dimension(), level, pos);
            if (!level.setBlock(pos, seedling, Block.UPDATE_CLIENTS)) return;
            if (EventHooks.onBlockPlace(player, snapshot, Direction.UP)) {
                snapshot.restore(snapshot.getFlags() | Block.UPDATE_CLIENTS);
                return;
            }
            if (stack.getCount() == 1) drops.remove();
            else drop.setItem(stack.copyWithCount(stack.getCount() - 1));
            level.updateNeighborsAt(pos, crop);
            return;
        }
    }
}
