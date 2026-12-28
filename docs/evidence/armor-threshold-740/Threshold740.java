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
import static dev.zythis.coppermine.EquipmentProgress.*;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.damagesource.DamageSource;
import static dev.zythis.coppermine.ToolmakingMenu.*;

/** Single-use test overlay for #740. Do not ship. See the fixture controls in README.md. */
@EventBusSubscriber(modid="coppermine")
public final class Threshold740 {
    static final Path LOG=Path.of("edge740");
    static final List<EquipmentSlot> SLOTS=List.of(EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET);
    static final Set<Integer> CASES=Set.of(0,1,2,3,4,5);
    static final Item FE=Items.IRON_INGOT, CU=Items.COPPER_INGOT, AU=Items.GOLD_INGOT;
    static final List<String> rows=new ArrayList<>();
    static ServerPlayer actor;
    static DamageSource source;
    static int staged, variant, step;
    static boolean fired;
    static void require(boolean ok,String message){if(!ok)throw new IllegalStateException(message);}
    static void row(Object... fields){
        rows.add(String.join(" ",Arrays.stream(fields).map(String::valueOf).toList()));
    }
    static int paid(ItemStack s,Item metal){return Metalwork.paid(s,metal);}
    static String symbol(Item metal){return metal==FE?"Fe":metal==CU?"Cu":"Au";}

    // Move the actual returned cursor into the next test input. Use exact injected stock per click.
    static ItemStack pay(ToolmakingMenu menu,int slot,ItemStack s,Item metal,int n){
        var id=data(s).getUUID("Id");
        for(int i=0;i<n;i++){
            int before=paid(s,metal),cost=Metalwork.cost(before),count=units(s);
            require(menu.getCarried().isEmpty()&&menu.workpiece().isEmpty()
                    &&menu.getSlot(MATERIAL).getItem().isEmpty()&&menu.stillValid(actor),"inputs");
            menu.getSlot(TOOL).set(s);
            menu.getSlot(MATERIAL).set(new ItemStack(metal,cost));
            menu.broadcastChanges();
            var preview=menu.preview(false);
            int status=menu.status();
            require(!preview.isEmpty()&&menu.cost(false)==cost&&menu.change(false)==0
                    &&menu.changeNuggets(false)==0&&menu.quoteRevision()>0,"quote."+slot+"."+before+"."+status);
            require(menu.clickMenuButton(actor,menu.action(false)),"click");
            s=menu.getCarried();
            menu.setCarried(ItemStack.EMPTY);
            require(ItemStack.matches(preview,s)&&id.equals(data(s).getUUID("Id"))
                    &&units(s)==count+1&&paid(s,metal)==before+1
                    &&menu.getSlot(MATERIAL).getItem().isEmpty()&&menu.workpiece().isEmpty(),"settled");
            row("paid",++step,slot,symbol(metal),before+1,cost,status,units(s),armorBonus(s));
        }
        return s;
    }
    static void refuse(ItemStack s,Item metal,int price,int status){
        var copy=s.copy();
        var payment=new ItemStack(metal,price);
        var q=ToolmakingMenu.planAtTable(s,payment,actor,false,true);
        require(q.result().isEmpty()&&q.status()==status&&payment.getCount()==price&&ItemStack.matches(copy,s),
                "refusal."+q.status());
        row("refuse",symbol(metal),price,status,units(s));
    }
    static long spent(){
        return Arrays.stream(SkillTrees.Skill.values()).mapToLong(skill->SkillTrees.spent(actor,skill)).sum();
    }

    static void setup(ServerPlayer p,int n) throws Exception {
        var server=p.server;
        var level=server.overworld();
        var inv=p.getInventory();
        var marker=LOG.resolve("permission");
        require(server.isDedicatedServer()&&level.getSeed()==740801&&server.getPlayerCount()==1
                &&Files.isRegularFile(Path.of(".mcbotty-disposable"))&&!Files.isSymbolicLink(LOG)
                &&Files.isRegularFile(marker)&&Files.readString(marker).strip().equals(""+n)&&CASES.contains(n)
                &&actor==null&&p.serverLevel()==level&&p.isAlive()&&!p.hasPermissions(2)
                &&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&p.containerMenu==p.inventoryMenu
                &&p.inventoryMenu.getCarried().isEmpty()&&BeltContent.worn(p).isEmpty()
                &&FTBTeamsAPI.api().getManager().getTeamForPlayer(p).orElseThrow().getId().equals(p.getUUID())
                &&!MonsterArena.active(p)&&MonsterArenaInventory.pending(p)==0&&DefenseSkill.marks(p)==0
                &&server.getWorldData().getDifficulty()==net.minecraft.world.Difficulty.NORMAL,"fixture");
        var at=new BlockPos(802,102,321);
        require(p.distanceToSqr(807.5,102,328.5)<4&&level.isEmptyBlock(at)&&p.getActiveEffects().isEmpty()
                &&p.getAbsorptionAmount()==0&&p.getHealth()==20&&p.getMaxHealth()==20,"start");
        require(!Files.exists(LOG.resolve("events.rows")),"duplicate");
        actor=p;variant=n;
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

        var pos=new BlockPos(807,102,325);
        require(level.isEmptyBlock(pos)&&level.setBlockAndUpdate(pos,ProjectTableContent.BLOCK.get().defaultBlockState()),"table");
        var table=(ProjectTableEntity)level.getBlockEntity(pos);
        table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        require(table.hasModule(StationModule.TOOLMAKING),"module");
        ToolmakingContent.open(p,table);
        var menu=(ToolmakingMenu)p.containerMenu;
        require(menu.stillValid(p)&&!menu.playerInventory().showingBelt(),"ordinary inventory");
        row("trial",variant,level.getSeed(),server.getWorldData().getDifficulty(),CopperlineConfig.gearArmorCap(),
                CopperlineConfig.investBaseCost(),CopperlineConfig.investCostGrowth(),CopperlineConfig.investFalloff(),MAX_INVESTMENTS);
        var gear=new ItemStack[]{new ItemStack(EquipmentContent.HELMET.get()),new ItemStack(EquipmentContent.CHEST.get()),
                new ItemStack(EquipmentContent.LEGS.get()),new ItemStack(EquipmentContent.BOOTS.get())};
        for(int i=0;i<4;i++){
            Files.writeString(LOG.resolve("id"+i),identity(gear[i]).toString(),StandardOpenOption.CREATE_NEW);
            experience(gear[i],"Protection",2304);
        }
        gear[0]=pay(menu,0,gear[0],CU,1);
        gear[2]=pay(menu,2,pay(menu,2,gear[2],FE,1),CU,2);
        gear[3]=pay(menu,3,pay(menu,3,gear[3],FE,4),CU,10);
        gear[1]=pay(menu,1,gear[1],FE,31);
        refuse(gear[1],FE,16,NEEDS_MORE);
        if(n==2)gear[0]=pay(menu,0,gear[0],CU,1);
        if(n==1||n==3){
            gear[1]=pay(menu,1,gear[1],FE,1);
            refuse(gear[1],CU,1,AT_MAX);
            refuse(gear[1],FE,17,AT_MAX);
        }
        if(n==3)gear[0]=pay(menu,0,gear[0],CU,1);
        if(n==4||n==5){
            gear[1]=pay(menu,1,gear[1],n==4?CU:AU,1);
            refuse(gear[1],FE,17,AT_MAX);
        }
        p.closeContainer();
        require(inv.isEmpty()&&p.inventoryMenu.getCarried().isEmpty(),"unexpected result");
        for(int i=0;i<4;i++)p.setItemSlot(SLOTS.get(i),gear[i]);
        inv.setChanged();p.inventoryMenu.broadcastChanges();
        staged=server.getTickCount();
    }

    static void hit(ServerPlayer p) throws Exception {
        int delay=p.server.getTickCount()-staged;
        require(!fired&&actor==p&&p.server.getPlayerCount()==1&&delay>=20&&delay<=1600
                &&p.serverLevel()==p.server.overworld()&&p.distanceToSqr(807.5,102,328.5)<4
                &&p.isAlive()&&p.getHealth()==20&&p.getMaxHealth()==20&&p.invulnerableTime==0
                &&p.getAbsorptionAmount()==0&&p.getActiveEffects().isEmpty()
                &&p.getMainHandItem().isEmpty()&&p.getOffhandItem().isEmpty()
                &&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&p.containerMenu==p.inventoryMenu
                &&!p.isBlocking()&&spent()==0&&DefenseSkill.marks(p)==0,"hit conditions");
        fired=true;
        for(int i=0;i<4;i++){
            var s=p.getItemBySlot(SLOTS.get(i));
            require(rank(s)==12&&s.getDamageValue()==0&&!worn(s)&&!s.isEnchanted()&&usedSlots(s)==0
                    &&Metalwork.bonus(s).legacy()==0&&identity(s).toString().equals(Files.readString(LOG.resolve("id"+i))),"piece");
            row("piece",i,rank(s),coreTier(s),paid(s,FE),paid(s,CU),paid(s,AU),units(s),s.getMaxDamage(),
                    s.getEnchantmentValue(),armorBonus(s),toughnessBonus(s));
        }
        row("before",delay,p.getHealth(),p.getAttributeValue(Attributes.ARMOR),p.getArmorValue(),
                p.getAttributeValue(Attributes.ARMOR_TOUGHNESS),p.getAbsorptionAmount(),p.invulnerableTime,
                DefenseSkill.marks(p),spent(),p.getActiveEffects().size());
        var zombie=Objects.requireNonNull(EntityType.ZOMBIE.create(p.serverLevel()));
        zombie.setPos(807.5,102,326.5);
        require(zombie.getMainHandItem().isEmpty(),"armed");
        source=p.damageSources().mobAttack(zombie);
        require(p.hurt(source,3f),"hit");
        row("after",p.getHealth(),p.getItemBySlot(SLOTS.get(0)).getDamageValue(),p.getItemBySlot(SLOTS.get(1)).getDamageValue(),
                p.getItemBySlot(SLOTS.get(2)).getDamageValue(),p.getItemBySlot(SLOTS.get(3)).getDamageValue());
        Files.write(LOG.resolve("events.rows"),rows,StandardOpenOption.CREATE_NEW);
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
    @SubscribeEvent
    static void commands(RegisterCommandsEvent event){
        var root=Commands.literal("edge740").requires(c->c.hasPermission(4)&&c.getEntity()==null);
        for(int n=-1;n<6;n++){
            int key=n;
            root.then(Commands.literal(n<0?"hit":"set"+n).executes(ctx->{
                var src=ctx.getSource();
                try{
                    var player=src.getServer().getPlayerList().getPlayerByName("QA_Edge");
                    require(player!=null,"actor");
                    if(key<0)hit(player);else setup(player,key);
                    src.sendSuccess(()->Component.literal(key<0?"E740 hit "+variant:"E740 staged "+key),false);
                    return 1;
                }catch(Exception e){
                    fired=true;
                    src.sendFailure(Component.literal("E740 refused "+e.getClass().getSimpleName()+" "+e.getMessage()));
                    return 0;
                }
            }));
        }
        event.getDispatcher().register(root);
    }
}
