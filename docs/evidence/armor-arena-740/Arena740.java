package dev.zythis.coppermine;

import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import static dev.zythis.coppermine.EquipmentProgress.*;

/** Disposable #740 observer. One setup before entry. All combat and wave transitions use the live game. */
@EventBusSubscriber(modid="coppermine")
public final class Arena740 {
    static final Path LOG=Path.of("arena740");
    static final List<EquipmentSlot> SLOTS=List.of(EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET);
    static final Set<Integer> UNITS=Set.of(0,4,10,32);
    static final int[] BASE={220,320,300,260};
    static final UUID[] IDS=new UUID[4];
    static final Map<UUID,Integer> mobs=new LinkedHashMap<>();
    static ServerPlayer actor;
    static UUID run;
    static int previous=-1, cleared, start, rows;
    static boolean done;
    static void require(boolean ok,String message){if(!ok)throw new IllegalStateException(message);}
    static int tick(){return actor.server.getTickCount()-start;}
    static void log(String tag,String fields){
        if(++rows>5000){done=true;return;}
        try {
            Files.writeString(LOG.resolve("events.rows"),rows+" "+tick()+" "+tag+" "+fields+"\n",StandardOpenOption.APPEND);
        }catch(IOException ex){throw new IllegalStateException("fixture log",ex);}
    }
    static String item(Item i){return BuiltInRegistries.ITEM.getKey(i).toString();}
    static ItemStack piece(Item type,int n,int index) throws Exception {
        var stack=new ItemStack(type);
        var id=identity(stack);
        IDS[index]=id;
        Files.writeString(LOG.resolve("id"+index),id.toString(),StandardOpenOption.CREATE_NEW);
        if(n>=10)experience(stack,"Protection",(int)experienceForRank(12));
        var payments=new LinkedHashMap<String,Integer>();
        if(n==4)payments.put("minecraft:copper_ingot",4);
        if(n>=10){
            payments.put("minecraft:iron_ingot",4);payments.put("minecraft:diamond",3);
            payments.put("coppermine:steel_ingot",2);payments.put("minecraft:netherite_ingot",1);
        }
        if(n==32){
            payments.put("minecraft:copper_ingot",4);payments.put("coppermine:tin_ingot",4);
            payments.put("create:andesite_alloy",4);payments.put("coppermine:rose_gold_ingot",4);
            payments.put("create:brass_ingot",4);payments.put("create:zinc_ingot",2);
        }
        int spend=0;
        for(var pair:payments.entrySet()){
            var metal=BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(pair.getKey())).orElseThrow();
            for(int i=0;i<pair.getValue();i++){
                var plan=EquipmentProgress.plan(stack,new ItemStack(metal,64),true);
                require(!plan.result().isEmpty()&&plan.materialUse()==Metalwork.cost(i)
                        &&units(plan.result())==units(stack)+1&&Metalwork.paid(plan.result(),metal)==i+1
                        &&id.equals(data(plan.result()).getUUID("Id")),"plan."+metal+"."+i+"."+plan.status());
                stack=plan.result();
                spend+=plan.materialUse();
            }
        }
        int extra=switch(n){case 0->0;case 4->71;case 10->674;case 32->979;default->-1;};
        require(units(stack)==n&&stack.getMaxDamage()==BASE[index]+extra&&stack.getDamageValue()==0
                &&Metalwork.bonus(stack).legacy()==0&&usedSlots(stack)==0&&!stack.isEnchanted()
                &&Metalwork.core(stack)==(n>=10?Items.NETHERITE_INGOT:Items.COPPER_INGOT),"loadout."+index+"."+stack.getMaxDamage());
        log("piece","slot="+index+" units="+n+" cost="+spend+" core="+item(Metalwork.core(stack))
                +" armorBonus="+armorBonus(stack)+" toughnessBonus="+toughnessBonus(stack)+" max="+stack.getMaxDamage()
                +" route="+payments.toString().replace(" ",""));
        return stack;
    }
    static String gear(){
        var fields=new ArrayList<String>();
        for(int i=0;i<4;i++){
            var s=actor.getItemBySlot(SLOTS.get(i));
            var d=data(s);
            if(!d.hasUUID("Id")||!IDS[i].equals(d.getUUID("Id"))){fields.add("changed");continue;}
            fields.add(s.getDamageValue()+"/"+s.getMaxDamage()+"/"+d.getInt("WearRemainder")+"/"+rank(s)
                    +"/"+defenseExperience(s)+"/"+explorationExperience(s)+"/"+coreTier(s)+"/"+units(s)
                    +"/"+usedSlots(s)+"/"+(s.isEnchanted()?1:0)+"/"+(worn(s)?1:0));
        }
        return String.join(",",fields);
    }
    static long spent(){
        return Arrays.stream(SkillTrees.Skill.values()).mapToLong(skill->SkillTrees.spent(actor,skill)).sum();
    }
    static String state(){
        var food=actor.getFoodData();
        return "hp="+actor.getHealth()+" max="+actor.getMaxHealth()+" absorption="+actor.getAbsorptionAmount()
                +" armor="+actor.getAttributeValue(Attributes.ARMOR)+" toughness="+actor.getAttributeValue(Attributes.ARMOR_TOUGHNESS)
                +" defense="+DefenseSkill.marks(actor)+" spent="+spent()+" food="+food.getFoodLevel()
                +" sat="+food.getSaturationLevel()+" effects="+actor.getActiveEffects().stream()
                    .map(e->BuiltInRegistries.MOB_EFFECT.getKey(e.getEffect().value()).toString()+"."+e.getAmplifier()).sorted().collect(Collectors.joining(","))
                +" main="+item(actor.getMainHandItem().getItem())+" wear="+actor.getMainHandItem().getDamageValue()
                +" off="+item(actor.getOffhandItem().getItem())+" gear="+gear();
    }
    static void setup(ServerPlayer p,int n) throws Exception {
        var server=p.server;
        var level=server.overworld();
        var inv=p.getInventory();
        var marker=LOG.resolve("permission");
        require(server.isDedicatedServer()&&level.getSeed()==740801&&server.getPlayerCount()==1
                &&Files.isRegularFile(Path.of(".mcbotty-disposable"))&&!Files.isSymbolicLink(LOG)
                &&Files.isRegularFile(marker)&&Files.readString(marker).strip().equals(""+n)&&UNITS.contains(n)
                &&actor==null&&p.serverLevel()==level&&p.isAlive()&&!p.hasPermissions(2)
                &&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&p.containerMenu==p.inventoryMenu
                &&p.inventoryMenu.getCarried().isEmpty()&&BeltContent.worn(p).isEmpty()
                &&FTBTeamsAPI.api().getManager().getTeamForPlayer(p).orElseThrow().getId().equals(p.getUUID())
                &&!MonsterArena.active(p)&&MonsterArenaInventory.pending(p)==0&&DefenseSkill.marks(p)==0
                &&server.getWorldData().getDifficulty()==net.minecraft.world.Difficulty.NORMAL,"fixture");
        var at=new BlockPos(802,102,321);
        require(p.distanceToSqr(807.5,102,328.5)<4&&level.isEmptyBlock(at)&&p.getActiveEffects().isEmpty()
                &&p.getAbsorptionAmount()==0&&p.getHealth()==20&&p.getMaxHealth()==20,"start");
        Files.createFile(LOG.resolve("events.rows"));
        actor=p;start=server.getTickCount();
        require(spent()==0,"purchases");
        Files.writeString(LOG.resolve("actor"),p.getUUID().toString(),StandardOpenOption.CREATE_NEW);
        require(level.setBlockAndUpdate(at,Blocks.BARREL.defaultBlockState()),"barrel");
        var box=(Container)level.getBlockEntity(at);
        int count=0;
        for(int i=0;i<inv.getContainerSize();i++){
            if(inv.getItem(i).isEmpty())continue;
            require(count<27,"starter size");
            box.setItem(count++,inv.removeItemNoUpdate(i));
        }
        box.setChanged();
        require(inv.isEmpty(),"starter");
        var types=List.of(EquipmentContent.HELMET.get(),EquipmentContent.CHEST.get(),
                EquipmentContent.LEGS.get(),EquipmentContent.BOOTS.get());
        for(int i=0;i<4;i++)p.setItemSlot(SLOTS.get(i),piece(types.get(i),n,i));
        inv.selected=0;
        p.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.NETHERITE_SWORD));
        inv.setChanged();p.inventoryMenu.broadcastChanges();
        log("stage","starter="+count+" units="+n+" "+state());
    }
    @SubscribeEvent
    static void commands(RegisterCommandsEvent event){
        var root=Commands.literal("arena740").requires(c->c.hasPermission(4)&&c.getEntity()==null);
        for(int n:UNITS)root.then(Commands.literal("set"+n).executes(ctx->{
            var src=ctx.getSource();
            try{
                var player=src.getServer().getPlayerList().getPlayerByName("QA_Arena");
                require(player!=null,"actor");
                setup(player,n);
                src.sendSuccess(()->Component.literal("A740 staged "+n),false);
                return 1;
            }catch(Exception e){
                done=true;
                src.sendFailure(Component.literal("A740 refused "+e.getClass().getSimpleName()+" "+e.getMessage()));
                return 0;
            }
        }));
        event.getDispatcher().register(root);
    }
    static final List<Attempt> events=new ArrayList<>();
    static int sequence;
    static final class Attempt {
        final LivingIncomingDamageEvent e;
        final int no=++sequence;
        final String before;
        float hp=Float.NaN,after=Float.NaN,value=Float.NaN,armor,absorb,invul,pre=Float.NaN;
        String afterGear="-";
        Attempt(LivingIncomingDamageEvent e){
            this.e=e;
            var source=e.getSource();
            var direct=source.getDirectEntity();
            var owner=source.getEntity();
            var marker=(direct==null?new net.minecraft.nbt.CompoundTag():direct.getPersistentData().getCompound(MonsterArena.MOB_DATA));
            if(!marker.hasUUID("Run")&&owner!=null)marker=owner.getPersistentData().getCompound(MonsterArena.MOB_DATA);
            boolean valid=run!=null&&marker.hasUUID("Run")&&run.equals(marker.getUUID("Run"))
                    &&marker.hasUUID("Owner")&&actor.getUUID().equals(marker.getUUID("Owner"));
            var session=MonsterArena.session(actor);
            before="n="+no+" wave="+(session==null?-1:session.wave)+" sourceWave="+marker.getInt("Wave")
                    +" run="+valid+" type="+source.getMsgId()+" direct="+kind(direct)+" owner="+kind(owner)
                    +" who="+(owner==null?0:mobs.getOrDefault(owner.getUUID(),0))
                    +" raw="+e.getOriginalAmount()+" scaled="+e.getAmount()+" cooldown="+actor.invulnerableTime+" "+state();
        }
        void emit(){
            log("hit",before+" canceled="+e.isCanceled()+" blocked="+e.getContainer().getBlockedDamage()
                    +" pre="+pre+" value="+value+" reduction="+armor+" absorbed="+absorb+" invul="+invul
                    +" beforeHealth="+hp+" afterHealth="+after+" afterGear="+afterGear);
        }
    }
    static String kind(net.minecraft.world.entity.Entity e){
        return e==null?"-":BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString();
    }
    static boolean watching(net.minecraft.world.entity.Entity e){
        return actor!=null&&!done&&e==actor&&MonsterArena.inside(actor);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST,receiveCanceled=true)
    static void incoming(LivingIncomingDamageEvent e){
        if(watching(e.getEntity()))events.add(new Attempt(e));
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    static void pre(LivingDamageEvent.Pre e){
        if(!watching(e.getEntity()))return;
        for(var hit:events.reversed())if(hit.e.getContainer()==e.getContainer()){
            hit.hp=actor.getHealth();hit.pre=e.getNewDamage();return;
        }
        log("error","cause=unpaired_pre");
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    static void post(LivingDamageEvent.Post e){
        if(actor==null||done)return;
        if(watching(e.getEntity())){
            for(var hit:events.reversed())if(hit.e.getSource()==e.getSource()&&Float.isFinite(hit.hp)&&Float.isNaN(hit.after)){
                hit.after=actor.getHealth();hit.value=e.getNewDamage();hit.afterGear=gear();
                hit.armor=e.getReduction(DamageContainer.Reduction.ARMOR);
                hit.absorb=e.getReduction(DamageContainer.Reduction.ABSORPTION);
                hit.invul=e.getReduction(DamageContainer.Reduction.INVULNERABILITY);
                return;
            }
            log("error","cause=unpaired_post");
        }else if(e.getSource().getEntity()==actor&&e.getEntity() instanceof Mob mob&&mobs.containsKey(mob.getUUID())){
            log("strike","wave="+previous+" who="+mobs.get(mob.getUUID())+" amount="+e.getNewDamage()+" hp="+mob.getHealth());
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST,receiveCanceled=true)
    static void death(LivingDeathEvent e){
        if(!watching(e.getEntity()))return;
        var saved=MonsterArena.saved(actor);
        log("death","wave="+saved.getInt("Wave")+" cleared="+saved.getInt("Cleared")+" canceled="+e.isCanceled()
                +" run="+(saved.hasUUID("Run")&&saved.getUUID("Run").equals(run))
                +" ending="+saved.getBoolean("Ending")+" reason="+saved.getString("Reason")+" restored="+actor.getHealth());
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    static void observe(ServerTickEvent.Post event){
        if(actor==null||done||event.getServer()!=actor.server)return;
        for(var hit:events)hit.emit();
        events.clear();
        if(actor.hasDisconnected()||actor.server.getPlayerCount()!=1||tick()>12000){
            log("error","cause=interrupted");done=true;return;
        }
        var s=MonsterArena.session(actor);
        if(s==null){
            if(run!=null&&!MonsterArena.inside(actor)&&!MonsterArena.active(actor)){
                var saved=MonsterArena.saved(actor);
                log("return","wave="+previous+" cleared="+cleared+" best="+saved.getInt("Best")
                        +" pending="+MonsterArenaInventory.pending(actor)+" overworld="+(actor.serverLevel()==actor.server.overworld())
                        +" distance="+actor.distanceToSqr(807.5,102,328.5)+" "+state());
                done=true;
            }
            return;
        }
        if(run==null){
            run=s.run;
            log("entered","normal="+(actor.level().getDifficulty()==net.minecraft.world.Difficulty.NORMAL)
                    +" claim="+(s.home.equals(MonsterArenaSite.plot(0)))+" "+state());
        }
        if(!run.equals(s.run)){log("error","cause=run_changed");done=true;return;}
        if(previous!=s.wave){
            previous=s.wave;
            log("wave","wave="+previous+" cleared="+s.cleared+" countdown="+s.countdown+" "+state());
        }
        for(var id:s.monsters){
            if(mobs.containsKey(id)||!(actor.serverLevel().getEntity(id) instanceof Mob mob))continue;
            int local=mobs.size()+1;
            mobs.put(id,local);
            log("spawn","wave="+s.wave+" who="+local+" mob="+kind(mob)+" max="+mob.getMaxHealth()
                    +" item="+item(mob.getMainHandItem().getItem())+" distance="+mob.distanceTo(actor));
        }
        if(s.cleared!=cleared){
            cleared=s.cleared;
            log("clear","wave="+cleared+" made="+s.spawned+" total="+mobs.size()+" "+state());
        }
        if(tick()%100==0)log("sample","wave="+s.wave+" alive="+s.monsters.size()+" "+state());
    }
}
