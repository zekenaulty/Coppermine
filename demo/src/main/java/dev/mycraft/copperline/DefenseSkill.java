package dev.mycraft.copperline;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/** Player practice is earned once per confirmed hostile hit, separately from each armor piece's experience. */
@EventBusSubscriber(modid="mycraft")
public final class DefenseSkill {
    public static final int MAX_HIT_PRACTICE=8;
    private DefenseSkill() {}

    private static CompoundTag data(ServerPlayer player){return Copperline.child(Copperline.data(player),"Defense");}
    public static long marks(ServerPlayer player){return Math.max(0,data(player).getLong("Marks"));}
    public static int rank(ServerPlayer player){return MiningSkill.rank(marks(player));}

    static boolean eligible(ServerPlayer player,DamageSource source){
        return !(player instanceof FakePlayer)&&!player.isCreative()&&!player.isSpectator()
            &&source.getEntity() instanceof LivingEntity enemy&&enemy instanceof Enemy&&!player.isAlliedTo(enemy)
            &&!(enemy instanceof OwnableEntity owned&&player.getUUID().equals(owned.getOwnerUUID()));
    }

    /** Post damage contains actual health loss, so blocked/canceled attacks and environmental damage earn no practice. */
    static int credit(LivingDamageEvent.Post event){
        if(!(event.getEntity() instanceof ServerPlayer player)||!eligible(player,event.getSource())
                ||!Float.isFinite(event.getNewDamage())||event.getNewDamage()<=0)return 0;
        var data=data(player);long tick=player.server.overworld().getGameTime();
        // Reentrant callbacks within one tick must not multiply the player's or the armor's training.
        if(data.contains("LastPracticeTick")&&data.getLong("LastPracticeTick")==tick)return 0;
        data.putLong("LastPracticeTick",tick);
        int amount=(int)Math.min(MAX_HIT_PRACTICE,Math.ceil(event.getNewDamage()));
        long before=marks(player),after=Math.min(Long.MAX_VALUE-amount,before)+amount;
        data.putLong("Marks",after);
        if(before==0)player.sendSystemMessage(Component.literal("Defense practice opened. Hostile damage trains you and your equipped armor. Open Skills or use /copperline skills defense to grow your defenses.")
            .withStyle(ChatFormatting.GOLD));
        if(MiningSkill.rank(after)>MiningSkill.rank(before))
            player.displayClientMessage(Component.literal("Defense rank "+rank(player)+" · "+after+" skill XP earned").withStyle(ChatFormatting.GOLD),true);
        return amount;
    }

    public static String summary(ServerPlayer player){
        return "Defense rank "+rank(player)+" · "+marks(player)+" skill XP earned. Confirmed hostile damage awards up to "
            +MAX_HIT_PRACTICE+" per hit, once per tick. Each usable Clockwork armor piece learns alongside you.";
    }

    @SubscribeEvent static void commands(RegisterCommandsEvent event){
        event.getDispatcher().register(Commands.literal("copperline").then(Commands.literal("defense").executes(context->{
            Copperline.say(context.getSource().getPlayerOrException(),summary(context.getSource().getPlayerOrException()));
            return 1;
        })));
    }
}
