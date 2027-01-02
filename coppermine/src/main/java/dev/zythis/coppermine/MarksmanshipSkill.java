package dev.zythis.coppermine;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * The player's ranged practice follows ordinary bow/crossbow arrows and flintlock rounds. Launch snapshots own the
 * benefit; confirmed damage owns the marks. Neither operation spends vanilla XP. Lifetime practice funds the separate passive allocation ledger.
 */
public final class MarksmanshipSkill {
    public static final int MAX_RANK=10,MARKS_PER_HIT=4;
    /** Share of walking speed left while loading a gun: Minecraft's own for any used item, and what each rank adds. */
    public static final float USE_WALK=.2f,LOAD_STEP=.04f;
    private static final String PROJECTILE_DATA="CoppermineMarksmanship";
    // Vanilla Piercing IV reaches five victims. Leave room for compatible bows without unbounded saved history.
    private static final int MAX_TARGETS=16;
    private static boolean registered;
    private MarksmanshipSkill(){}

    static synchronized void register(IEventBus bus){
        // Pistol and passive-tree features may both request this shared integration point.
        if(registered)return;
        registered=true;
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,MarksmanshipSkill::launched);
        NeoForge.EVENT_BUS.addListener(MarksmanshipSkill::incoming);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,MarksmanshipSkill::damaged);
        NeoForge.EVENT_BUS.addListener(MarksmanshipSkill::commands);
    }
    private static CompoundTag data(ServerPlayer player){return Copperline.child(Copperline.data(player),"Marksmanship");}
    public static long marks(ServerPlayer player){return Math.max(0,data(player).getLong("Marks"));}
    public static long threshold(int rank){int bounded=Math.clamp(rank,0,MAX_RANK);return 32L*bounded*bounded;}
    public static int rank(long marks){
        int rank=0;while(rank<MAX_RANK&&marks>=threshold(rank+1))rank++;return rank;
    }
    public static int rank(ServerPlayer player){return rank(marks(player));}
    public static float damageMultiplier(ServerPlayer player){return multiplier(rank(player));}
    public static float loadingWalk(int rank){return USE_WALK+LOAD_STEP*Math.clamp(rank,0,MAX_RANK);}
    private static float multiplier(int rank){return 1+.01f*Math.clamp(rank,0,MAX_RANK);}
    private static boolean eligible(ServerPlayer player){
        return !(player instanceof FakePlayer)&&!player.isCreative()&&!player.isSpectator()&&player.isAlive();
    }
    private static String origin(Projectile projectile){ return CombatSkills.rangedOrigin(projectile); }
    /** A load can restore an existing snapshot, but never enroll a legacy projectile at the owner's new rank. */
    private static void launched(EntityJoinLevelEvent event){
        if(event.getLevel().isClientSide||event.loadedFromDisk()||!(event.getEntity() instanceof Projectile projectile)
                ||projectile.getPersistentData().contains(PROJECTILE_DATA)
                ||!(projectile.getOwner() instanceof ServerPlayer player)||!eligible(player))return;
        var origin=origin(projectile);if(origin.isEmpty())return;
        var data=new CompoundTag();data.putUUID("Shooter",player.getUUID());data.putString("Origin",origin);
        data.putInt("Rank",rank(player));projectile.getPersistentData().put(PROJECTILE_DATA,data);
    }
    static int shotRank(Projectile projectile){return Math.clamp(projectile.getPersistentData().getCompound(PROJECTILE_DATA).getInt("Rank"),0,MAX_RANK);}
    private static boolean hostile(LivingEntity target,ServerPlayer player){
        return target instanceof Enemy&&!(target instanceof Player)&&!player.isAlliedTo(target)
                &&!(target instanceof OwnableEntity owned&&player.getUUID().equals(owned.getOwnerUUID()));
    }
    private record Shot(Projectile projectile,ServerPlayer player,CompoundTag data){}
    private static Shot shot(DamageSource source,LivingEntity target){
        if(!(source.getDirectEntity() instanceof Projectile projectile)||projectile.level().isClientSide
                ||!(source.getEntity() instanceof ServerPlayer player)||projectile.getOwner()!=player
                ||!eligible(player)||!hostile(target,player))return null;
        var data=projectile.getPersistentData().getCompound(PROJECTILE_DATA);
        if(!data.hasUUID("Shooter")||!data.getUUID("Shooter").equals(player.getUUID()))return null;
        // The persisted source must still describe this kind of projectile, never a later weapon in either hand.
        String origin=origin(projectile);
        if(origin.isEmpty()||!origin.equals(data.getString("Origin")))return null;
        return new Shot(projectile,player,data);
    }
    /** Each creature earns a shot's marks once. */
    private static boolean credited(Shot shot,LivingEntity target){
        var targets=shot.data().getCompound("Targets");
        return targets.getBoolean(target.getUUID().toString())||targets.getAllKeys().size()>=MAX_TARGETS;
    }
    /**
     * Native cancellation, shield, armor, resistance and invulnerability remain in charge of the damage pipeline. Every hit
     * of a shot gets the bonus, as one shotgun pull can hit several parts of a dragon.
     */
    private static void incoming(LivingIncomingDamageEvent event){
        var shot=shot(event.getSource(),event.getEntity());
        float amount=event.getAmount();
        if(shot==null||amount<=0||!Float.isFinite(amount))return;
        event.setAmount(amount*multiplier(shot.data().getInt("Rank")));
    }
    /** Post runs only after real health/absorption processing; canceled or fully blocked impacts earn no marks. */
    private static void damaged(LivingDamageEvent.Post event){
        if(!(event.getNewDamage()>0||event.getReduction(DamageContainer.Reduction.ABSORPTION)>0))return;
        var shot=shot(event.getSource(),event.getEntity());if(shot==null||credited(shot,event.getEntity()))return;
        var targets=shot.data().getCompound("Targets");targets.putBoolean(event.getEntity().getUUID().toString(),true);
        shot.data().put("Targets",targets);shot.projectile().getPersistentData().put(PROJECTILE_DATA,shot.data());
        var player=shot.player();long before=marks(player),after=Math.min(Long.MAX_VALUE-MARKS_PER_HIT,before)+MARKS_PER_HIT;
        data(player).putLong("Marks",after);
        if(before==0)player.sendSystemMessage(Component.translatable("message.coppermine.marksmanship.opened").withStyle(ChatFormatting.GOLD));
        if(rank(after)>rank(before))player.displayClientMessage(Component.translatable("message.coppermine.marksmanship.rank",rank(after),MAX_RANK,rank(after),Math.round(100*loadingWalk(rank(after))))
                .withStyle(ChatFormatting.GOLD),true);
    }
    public static String summary(ServerPlayer player){
        long marks=marks(player);int rank=rank(marks);
        return "Marksmanship "+rank+"/"+MAX_RANK+" · "+marks+" marks"
                +(rank<MAX_RANK?" · "+(threshold(rank+1)-marks)+" to rank "+(rank+1):" · mastered")
                +" · +"+rank+"% bow/crossbow arrow and flintlock damage against hostiles · "+Math.round(100*loadingWalk(rank))+"% walking speed while loading a gun";
    }
    private static void commands(RegisterCommandsEvent event){
        event.getDispatcher().register(Commands.literal(Copperline.COMMAND).then(Commands.literal("marksmanship").executes(context->{
            var player=context.getSource().getPlayerOrException();
            Copperline.say(player,summary(player)+". Confirmed arrow and flintlock hits earn 4 marks. Spend its available skill XP in /coppermine skills marksmanship. Vanilla XP and a pistol's own rank remain separate.");
            return 1;
        })));
    }
}
