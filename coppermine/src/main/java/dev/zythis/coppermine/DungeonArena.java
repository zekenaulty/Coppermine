package dev.zythis.coppermine;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** The steward offers the bout. The seal remains the single authority on rounds and prizes. */
@EventBusSubscriber(modid = "coppermine")
final class DungeonArena {
    static final String HOME = "CopperlineRingSeal";
    static final BlockPos LECTERN = new BlockPos(-31, -2, 0);

    enum Steward {
        JACK("Clapper Jack", VillagerType.TAIGA, VillagerProfession.ARMORER,
            "Lost my left ear to that bell. Still taking bets with the right. Beat all comers and its purse is yours.",
            "Ring brake on the floor. Throw it to release the next card."),
        TALLOW("Madam Tallow", VillagerType.DESERT, VillagerProfession.CLERIC,
            "Lot seven, one unopened strongbox. The last bidder is still smoking. Care to raise the bid?",
            "Light the auction lamps at the floor lever to call the next lot.");

        final String name, offer, control;
        final VillagerType type;
        final VillagerProfession job;

        Steward(String name, VillagerType type, VillagerProfession job, String offer, String control) {
            this.name = name;
            this.type = type;
            this.job = job;
            this.offer = offer;
            this.control = control;
        }

        String introduction(SurveySignals.Definition definition, int wave) {
            // Read the actual roster so a pinned or revised schematic always announces its own opponents.
            var guards = definition.waves().get(wave).guards();
            var names = guards.stream().map(g -> g.name().isBlank() ? g.mob().getPath().replace('_', ' ') : g.name())
                .distinct().toList();
            return name + (this == JACK ? " rings round " : " calls lot ") + (wave + 1) + "/" + definition.waves().size()
                + " · " + String.join(", ", names) + ". Watch the marked floor.";
        }
    }

    static Steward steward(String schematicId) {
        return switch (schematicId) {
            case "coppermine:bellfoundry_ring" -> Steward.JACK;
            case "coppermine:cinder_exchange" -> Steward.TALLOW;
            default -> null;
        };
    }

    static UUID hostId(ServerLevel level, BlockPos seal) {
        return SurveyVault.guardId(level, seal, -1);
    }

    static void attend(ServerLevel level, SurveyVaultEntity vault, Steward steward) {
        BlockPos anchor = vault.at(LECTERN);
        if (!level.areEntitiesLoaded(new ChunkPos(anchor).toLong())) return;
        var id = hostId(level, vault.getBlockPos());
        var occupant = level.getEntity(id);
        float yaw = vault.rotation().rotate(Direction.EAST).toYRot();
        if (occupant instanceof Villager villager) {
            if (villager.isPassenger()) villager.stopRiding();
            if (villager.distanceToSqr(anchor.getX() + .5, anchor.getY(), anchor.getZ() + .5) > .36) {
                villager.moveTo(anchor.getX() + .5, anchor.getY(), anchor.getZ() + .5, yaw, 0);
            }
            return;
        }
        if (occupant != null) return;
        var host = EntityType.VILLAGER.create(level);
        if (host == null) return;
        host.moveTo(anchor.getX() + .5, anchor.getY(), anchor.getZ() + .5, yaw, 0);
        if (!level.noCollision(host) || !level.getBlockState(anchor.below()).isFaceSturdy(level, anchor.below(), Direction.UP)) return;
        host.setUUID(id);
        host.setVillagerData(host.getVillagerData().setType(steward.type).setProfession(steward.job));
        host.setCustomName(Component.literal(steward.name));
        host.setCustomNameVisible(true);
        host.setPersistenceRequired();
        host.setInvulnerable(true);
        host.setNoAi(true);
        host.setYHeadRot(yaw);
        host.setYBodyRot(yaw);
        host.getPersistentData().putLong(HOME, vault.getBlockPos().asLong());
        level.addFreshEntity(host);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void offer(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof Villager host) || !host.getPersistentData().contains(HOME)
            || !(event.getEntity() instanceof ServerPlayer player)) return;
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        if (event.getHand() != InteractionHand.MAIN_HAND || !player.canInteractWithEntity(host, 0)
            || !Copperline.canUse(player, host.blockPosition(), event.getHand())) return;
        var level = player.serverLevel();
        var seal = BlockPos.of(host.getPersistentData().getLong(HOME));
        if (!hostId(level, seal).equals(host.getUUID())) return;
        var record = SurveyVault.Ledger.of(level).sites.get(seal.asLong());
        String reply;
        if (record != null && record.claimed) reply = "That purse has been paid. Try another hall for a fresh card.";
        else if (level.getChunkSource().getChunkNow(seal.getX() >> 4, seal.getZ() >> 4) != null
            && level.getBlockEntity(seal) instanceof SurveyVaultEntity vault && vault.definition() != null
            && steward(vault.definition().id()) != null) reply = vault.speakToSteward(player);
        else reply = "Can't open the books until the seal is here.";
        player.displayClientMessage(Component.literal(host.getName().getString() + " · " + reply), false);
    }

    @SubscribeEvent
    static void leaveRefereeAlone(LivingChangeTargetEvent event) {
        if (event.getNewAboutToBeSetTarget() instanceof Villager villager && villager.getPersistentData().contains(HOME))
            event.setCanceled(true);
    }
}
