package dev.zythis.coppermine;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/** Real health loss trains the player once per tick, separately from each armor piece's experience. */
@EventBusSubscriber(modid="coppermine")
public final class DefenseSkill {
    public static final int MAX_HIT_PRACTICE=16;
    static final int HAZARD_ALLOWANCE=24;
    private DefenseSkill() {}

    /** One allowance for all non-hostile losses. Charge only whole points actually awarded.
     * The fully replenished tick follows the player through saves, death and dimension changes. */
    static double limitHazards(CompoundTag data, long now, int refillTicks, double practice) {
        if (refillTicks <= 0) return practice;
        long recovery = (long) HAZARD_ALLOWANCE * refillTicks;
        long debt = Math.clamp(data.getLong("HazardFullAt") - now, 0L, recovery);
        double allowed = Math.min(practice, (recovery - debt) / refillTicks);
        if (allowed >= 1) data.putLong("HazardFullAt", now + debt + (long) allowed * refillTicks);
        return allowed;
    }

    private static CompoundTag data(ServerPlayer player){return Copperline.child(Copperline.data(player),"Defense");}
    public static long marks(ServerPlayer player){return Math.max(0,data(player).getLong("Marks"));}
    public static int rank(ServerPlayer player){return MiningSkill.rank(marks(player));}

    static boolean eligible(ServerPlayer player){
        // Post is after health loss: a lethal hit still trains the player, even when they are no longer alive.
        return !(player instanceof FakePlayer)&&!player.isCreative()&&!player.isSpectator();
    }

    /** Post is after absorption; the captured health also excludes overkill and float-rounded zero-loss hits. */
    static int credit(LivingDamageEvent.Post event,float healthBefore){
        if(!(event.getEntity() instanceof ServerPlayer player)||!eligible(player)
                ||!Float.isFinite(event.getNewDamage())||event.getNewDamage()<=0
                ||!Float.isFinite(healthBefore)||!Float.isFinite(player.getHealth()))return 0;
        double damage=Math.min(event.getNewDamage(),Math.max(0,(double)healthBefore-player.getHealth()));
        if(!(damage>0))return 0;
        var data=data(player);long tick=player.server.overworld().getGameTime();
        // Reentrant callbacks within one tick must not multiply the player's or the armor's training.
        if(data.contains("LastPracticeTick")&&data.getLong("LastPracticeTick")==tick)return 0;
        double remainder=data.getDouble("PracticeRemainder");
        if(!Double.isFinite(remainder)||remainder<0||remainder>=1)remainder=0;
        // Clip this hit before adding the saved fraction: damage beyond the cap is never banked for later.
        double practice=Math.min(MAX_HIT_PRACTICE,2*damage)+remainder;
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker && CombatSkills.hostile(attacker, player))) {
            practice=limitHazards(data,tick,ProgressionConfig.defenseRefillTicks(player.server),practice);
            if(practice<=0)return 0;
        }
        data.putLong("LastPracticeTick",tick);
        int amount=(int)Math.floor(practice);
        data.putDouble("PracticeRemainder",practice-amount);
        if(amount==0)return 0;
        long before=marks(player),after=Math.min(Long.MAX_VALUE-amount,before)+amount;
        data.putLong("Marks",after);
        if(before==0)player.sendSystemMessage(Component.literal("Defense practice opened. Health damage from any source trains you and your equipped armor. Open Skills or use /coppermine skills defense to grow your defenses.")
            .withStyle(ChatFormatting.GOLD));
        if(MiningSkill.rank(after)>MiningSkill.rank(before))
            player.displayClientMessage(Component.literal("Defense rank "+rank(player)+" · "+after+" skill XP earned").withStyle(ChatFormatting.GOLD),true);
        return amount;
    }

    public static String summary(ServerPlayer player){
        int recovery = ProgressionConfig.defenseRefillTicks(player.server);
        String limit = recovery > 0 ? " Non-hostile injuries share "+HAZARD_ALLOWANCE+
            " practice, recovering one point every "+recovery+" ticks." : "";
        return "Defense rank "+rank(player)+" · "+marks(player)+" skill XP earned. Health damage from any source grants 2 XP per damage point, up to "
            +MAX_HIT_PRACTICE+" once per tick."+limit+" Fractions carry forward. Each usable Clockwork armor piece learns alongside you.";
    }

    @SubscribeEvent static void commands(RegisterCommandsEvent event){
        event.getDispatcher().register(Commands.literal(Copperline.COMMAND).then(Commands.literal("defense").executes(context->{
            Copperline.say(context.getSource().getPlayerOrException(),summary(context.getSource().getPlayerOrException()));
            return 1;
        })));
    }
}
