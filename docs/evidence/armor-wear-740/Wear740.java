package dev.zythis.coppermine;

import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import java.nio.file.*;
import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.*;
import static dev.zythis.coppermine.EquipmentProgress.*;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.damagesource.DamageSource;
import static dev.zythis.coppermine.ToolmakingMenu.*;
import net.minecraft.nbt.TagParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Private, disposable server overlay. Never include in a pack or a normal checkout. */
@EventBusSubscriber(modid="coppermine")
public final class Wear740 {
    static final Path DIR=Path.of("wear740");
    static final BlockPos TABLE=new BlockPos(807,102,325);
    static final EquipmentSlot CHEST=EquipmentSlot.CHEST;
    static final int[] IDS={7401,426,7403};
    static final List<String> rows=new ArrayList<>();
    static ServerPlayer actor;
    static DamageSource source;
    static int phase,index,watch;
    static void require(boolean ok,String message){if(!ok)throw new IllegalStateException(message);}
    static void row(Object... fields){
        rows.add(String.join(" ",Arrays.stream(fields).map(String::valueOf).toList()));
    }
    static ItemStack gear(){return actor.getItemBySlot(CHEST);}
    static UUID id(int i){return new UUID(740,IDS[i]);}
    static ItemStack fresh(int i,int points){
        var s=new ItemStack(EquipmentContent.CHEST.get());
        var d=data(s);d.putUUID("Id",id(i));write(s,d);
        experience(s,"Protection",points);
        return s;
    }
    static ItemStack saturated(boolean newer) throws Exception {
        var s=fresh(0,2304);
        var route=Files.readAllLines(DIR.resolve("route"));
        int cost=0;
        for(int pass=0;pass<64;pass++){
            int n=0;
            for(String key:route.get(pass==0?0:1).split(" ")){
                var metal=BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(key)).orElseThrow();
                int before=Metalwork.paid(s,metal);
                var offered=new ItemStack(metal,64);
                var plan=ToolmakingMenu.planAtTable(s,offered,actor,true,true);
                if(plan.result().isEmpty()){
                    require(pass>0&&plan.status()==(newer?NOTHING_TO_DO:AT_MAX)
                        &&plan.materialUse()==0&&!plan.givesChange()&&offered.getCount()==64,"refusal "+key+" "+plan.status());
                    continue;
                }
                require(plan.materialUse()==1+(before+1)/2&&!plan.givesChange()
                    &&units(plan.result())==units(s)+1&&Metalwork.paid(plan.result(),metal)==before+1
                    &&id(0).equals(data(plan.result()).getUUID("Id")),"investment");
                n++;cost+=plan.materialUse();s=plan.result();
            }
            row("pass",pass,n,cost);
            if(n==0){
                require(units(s)==(newer?227:32)&&cost==(newer?1233:60)&&armorBonus(s)==2
                    &&toughnessBonus(s)==2&&s.getMaxDamage()==(newer?2774:1299),"limit");
                var plan=EquipmentProgress.plan(s,new ItemStack(EquipmentContent.LINING.get()),false);
                require(plan.status()==TREAT&&plan.materialUse()==1,"lining");
                return plan.result();
            }
        }
        throw new IllegalStateException("unbounded");
    }
    static ItemStack age(ItemStack s,int i){
        boolean lined=i!=2;
        int max=s.getMaxDamage();
        require(fitted(s,"lining")== (lined?1:0)&&id(i).equals(data(s).getUUID("Id")),"input");
        s.setDamageValue(max-(lined?10:2));
        if(lined)for(int j=0;j<8;j++)s.hurtAndBreak(1,actor,CHEST);
        row("aged",i,max,s.getDamageValue(),data(s).getInt("WearRemainder"),units(s),s.getEnchantmentValue());
        require(s.getDamageValue()==max-2&&data(s).getInt("WearRemainder")== (lined?8000:0),"conditioning");
        return s;
    }
    static void prepare(String build) throws Exception {
        var level=actor.serverLevel();
        var inv=actor.getInventory();
        require(DefenseSkill.marks(actor)==0&&actor.getHealth()==20&&level.isEmptyBlock(TABLE),"fresh");
        var at=new BlockPos(802,102,321);
        require(level.isEmptyBlock(at)&&level.setBlockAndUpdate(at,Blocks.BARREL.defaultBlockState()),"barrel");
        var box=(Container)level.getBlockEntity(at);
        int count=0;
        for(int i=0;i<inv.getContainerSize();i++){
            if(inv.getItem(i).isEmpty())continue;
            require(count<27,"starter");
            box.setItem(count++,inv.removeItemNoUpdate(i));
        }
        box.setChanged();
        require(inv.isEmpty()&&level.setBlockAndUpdate(TABLE,ProjectTableContent.BLOCK.get().defaultBlockState()),"table");
        var table=(ProjectTableEntity)level.getBlockEntity(TABLE);
        table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        require(table.hasModule(StationModule.TOOLMAKING),"module");
        actor.setItemSlot(CHEST,age(saturated(build.equals("candidate")),0));
        var saved=ItemStack.parse(level.registryAccess(),TagParser.parseTag(Files.readString(DIR.resolve("pair")))).orElseThrow();
        require(saved.getDamageValue()==17&&saved.getMaxDamage()==584,"archive");
        inv.setItem(9,age(saved,1));
        inv.setItem(10,age(fresh(2,15),2));
        inv.setChanged();actor.inventoryMenu.broadcastChanges();
    }
    static void swap(int next){
        var inv=actor.getInventory();
        var held=gear();
        actor.setItemSlot(CHEST,ItemStack.EMPTY);
        if(index!=0){inv.setItem(8+index,held);held=inv.removeItemNoUpdate(11);}
        if(next!=0){inv.setItem(11,held);held=inv.removeItemNoUpdate(8+next);}
        actor.setItemSlot(CHEST,held);
        index=next;
        inv.setChanged();actor.inventoryMenu.broadcastChanges();
    }
    static void state(String label){
        var p=actor;var s=gear();var d=data(s);
        require(s.is(EquipmentContent.CHEST.get())&&s.getCount()==1&&!s.isEnchanted()
                &&id(index).equals(d.getUUID("Id")),"identity");
        row(label,index,p.serverLevel().getGameTime(),p.getHealth(),p.invulnerableTime,
            p.getAttributeValue(Attributes.ARMOR),p.getArmorValue(),p.getAttributeValue(Attributes.ARMOR_TOUGHNESS),
            p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE),DefenseSkill.marks(p),
            Copperline.child(Copperline.data(p),"Defense").getDouble("PracticeRemainder"),
            s.getDamageValue(),s.getMaxDamage(),d.getInt("WearRemainder"),worn(s),rank(s),defenseExperience(s),
            units(s),armorBonus(s),toughnessBonus(s),wearReduction(s,p),MonsterArenaInventory.pending(p));
    }
    static void hit(){
        var p=actor;
        require(p.getHealth()>3&&p.invulnerableTime==0&&watch==0,"cooldown");
        state("before");
        var zombie=Objects.requireNonNull(EntityType.ZOMBIE.create(p.serverLevel()));
        zombie.setPos(807.5,102,326.5);
        require(zombie.getMainHandItem().isEmpty(),"armed");
        source=p.damageSources().mobAttack(zombie);
        var s=gear();
        require(p.hurt(source,3f)&&s==gear(),"hit");
        source=null;
        state("return");
        watch=2;
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    static void tick(PlayerTickEvent.Post event){
        if(event.getEntity()==actor&&watch>0)state(watch--==2?"tick1":"tick2");
    }
    @SubscribeEvent(priority=EventPriority.LOWEST,receiveCanceled=true)
    static void incoming(LivingIncomingDamageEvent e){
        if(e.getEntity()==actor&&e.getSource()==source)
            row("incoming",source.getMsgId(),e.getOriginalAmount(),e.getAmount(),e.isCanceled());
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    static void pre(LivingDamageEvent.Pre e){
        if(e.getEntity()==actor&&e.getSource()==source)row("pre",e.getNewDamage(),actor.getHealth());
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    static void post(LivingDamageEvent.Post e){
        if(e.getEntity()==actor&&e.getSource()==source)
            row("post",e.getNewDamage(),actor.getHealth(),e.getReduction(DamageContainer.Reduction.ARMOR),
                    e.getReduction(DamageContainer.Reduction.ABSORPTION),e.getReduction(DamageContainer.Reduction.INVULNERABILITY));
    }
    static void repair(){
        var p=actor;
        var table=(ProjectTableEntity)p.serverLevel().getBlockEntity(TABLE);
        require(table.hasModule(StationModule.TOOLMAKING)&&worn(gear()),"module or wear");
        var s=gear();
        ToolmakingContent.open(p,table);
        var m=(ToolmakingMenu)p.containerMenu;
        require(m.stillValid(p)&&!m.playerInventory().showingBelt()&&m.getSlot(MATERIAL).getItem().isEmpty()
            &&m.clickMenuButton(p,SELECT_TARGET_BASE+EquippedWorkpiece.Source.CHEST.ordinal()),"select");
        var metal=Metalwork.core(s);
        m.getSlot(MATERIAL).set(new ItemStack(metal));
        m.broadcastChanges();
        int token=m.action(false);
        var quote=m.preview(false).copy();
        row("quote",index,BuiltInRegistries.ITEM.getKey(metal),m.status(),m.cost(false),m.change(false),
            m.changeNuggets(false),quote.getDamageValue());
        require(m.status()==REPAIR&&m.cost(false)==1&&m.change(false)==0&&m.changeNuggets(false)==0
            &&m.quoteRevision()>0&&!quote.isEmpty()&&m.clickMenuButton(p,token),"repair");
        require(gear()==s&&ItemStack.matches(s,quote)&&m.getCarried().isEmpty()
            &&m.getSlot(MATERIAL).getItem().isEmpty()&&!m.clickMenuButton(p,token)
            &&gear()==s&&ItemStack.matches(s,quote),"settlement");
        p.closeContainer();
        state("repaired");
    }
    static void run(ServerPlayer p,String op) throws Exception {
        var server=p.server;
        var level=server.overworld();
        require(server.isDedicatedServer()&&level.getSeed()==740801&&server.getPlayerCount()==1
                &&Files.isRegularFile(Path.of(".mcbotty-disposable"))&&!Files.isSymbolicLink(DIR)
                &&p.serverLevel()==level&&p.isAlive()&&!p.hasPermissions(2)
                &&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&p.containerMenu==p.inventoryMenu
                &&p.inventoryMenu.getCarried().isEmpty()&&BeltContent.worn(p).isEmpty()
                &&FTBTeamsAPI.api().getManager().getTeamForPlayer(p).orElseThrow().getId().equals(p.getUUID())
                &&!MonsterArena.active(p)&&MonsterArenaInventory.pending(p)==0
                &&server.getWorldData().getDifficulty()==net.minecraft.world.Difficulty.NORMAL
                &&p.distanceToSqr(807.5,102,328.5)<16&&p.getActiveEffects().isEmpty()
                &&p.getAbsorptionAmount()==0&&p.getMaxHealth()==20&&!p.isBlocking()
                &&(op.equals("load")||p.getMainHandItem().isEmpty())&&p.getOffhandItem().isEmpty()
                &&Arrays.stream(SkillTrees.Skill.values()).allMatch(k->SkillTrees.spent(p,k)==0),"fixture");
        if(op.equals("load")){
            require(actor==null,"restart");
            actor=p;
            var key=Files.readString(DIR.resolve("permission")).strip().split(" ");
            String build=key[0];phase=Integer.parseInt(key[1]);
            require(Set.of("baseline","candidate").contains(build)&&phase>=0&&phase<=3,"permission");
            Files.createFile(DIR.resolve("started"+phase));
            row("trial",phase,build,level.getSeed(),server.getWorldData().getDifficulty(),CopperlineConfig.gearArmorCap(),
                CopperlineConfig.investBaseCost(),CopperlineConfig.investCostGrowth(),CopperlineConfig.investFalloff());
            if(phase==0)prepare(build);
            else{
                state("loaded");
                require(p.getHealth()>0,"health");
                p.setHealth(20);
            }
        }else{
            require(p==actor&&watch==0,"actor or pending tick");
            switch(op){
                case "hit"->hit();
                case "check"->state("settled");
                case "next"->swap((index+1)%3);
                case "repair"->repair();
                case "fixed"->state("fixed");
                case "seal"->{
                    require(index==0,"order");
                    state("seal");
                    Files.write(DIR.resolve(phase+".rows"),rows,StandardOpenOption.CREATE_NEW);
                    actor=null;
                }
                default->throw new IllegalStateException("command");
            }
        }
    }
    @SubscribeEvent
    static void commands(RegisterCommandsEvent event){
        var root=Commands.literal("wear740").requires(c->c.hasPermission(4)&&c.getEntity()==null);
        for(String op:List.of("load","hit","check","next","repair","fixed","seal")){
            root.then(Commands.literal(op).executes(ctx->{
                var src=ctx.getSource();
                try{
                    var p=src.getServer().getPlayerList().getPlayerByName("QA_Edge");
                    require(p!=null,"actor");
                    run(p,op);
                    src.sendSuccess(()->Component.literal("W740 "+op+" "+phase+" "+index),false);
                    return 1;
                }catch(Exception e){
                    src.sendFailure(Component.literal("W740 refused "+e.getClass().getSimpleName()+" "+e.getMessage()));
                    return 0;
                }
            }));
        }
        event.getDispatcher().register(root);
    }
}
