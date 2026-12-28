package dev.zythis.coppermine;

import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import java.nio.file.*;
import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import static dev.zythis.coppermine.EquipmentProgress.*;

import static dev.zythis.coppermine.ToolmakingMenu.*;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import io.netty.buffer.Unpooled;

/** Temporary observer and fixture for one isolated McBotty pair. Never ship. */
@EventBusSubscriber(modid="coppermine")
public final class Quartz740 {
    static final Path ROOT=Path.of("quartz740");
    static final BlockPos TABLE=new BlockPos(807,102,325);
    static final List<String> STEPS=List.of("load","open","seen","finish","seal");
    static final List<ItemStack> expected=new ArrayList<>();
    static int phase,index,token,revision;
    static ServerPlayer actor;
    static ToolmakingMenu menu;
    static ItemStack quoted;
    static List<String> route,keys;

    static void check(boolean ok,String message){if(!ok)throw new IllegalStateException(message);}
    static Item medium(int k){
        return switch(k){case 0->Items.QUARTZ;case 1->Items.QUARTZ_BLOCK;
            case 2->ResourceCompression.tierItem(Items.QUARTZ,1);default->Items.NETHERITE_INGOT;};
    }
    static int kind(){return index/2;}
    static int qty(){return kind()==0?8:2;}
    static int use(){return kind()==0?4:1;}
    static int change(){return kind()==2?5:0;}
    static boolean bulk(){return index%2==1;}
    static void log(String s){
        try{Files.writeString(ROOT.resolve(phase+".rows"),s+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);}
        catch(Exception e){throw new IllegalStateException("receipt",e);}
    }
    static ItemStack develop(ItemStack s,int first,int until){
        int spent=0;
        for(int i=first;i<until;i++){
            var r=route.get(i).split(" ");
            var metal=BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(keys.get(Integer.parseInt(r[2])))).orElseThrow();
            var price=Integer.parseInt(r[6]);
            var p=planAtTable(s,new ItemStack(metal,64),actor,true,true);
            check(Metalwork.paid(s,metal)==Integer.parseInt(r[3])&&p.materialUse()==price&&!p.givesChange(),"cost "+i);
            if(price==0)check(p.result().isEmpty()&&p.status()==NOTHING_TO_DO,"skip");
            else s=p.result();
            spent+=price;
            check(units(s)==Integer.parseInt(r[7])&&s.getMaxDamage()==Integer.parseInt(r[8])
                &&s.getEnchantmentValue()==Integer.parseInt(r[9])&&s.getDamageValue()==0,"progress "+i);
        }
        check(spent==(first==0?295:first==103?67:first==116?4:5),"spend "+spent);
        return s;
    }
    static UUID id(int i){return new UUID(740,7601+i);}
    static int find(int i){
        for(int j=0;j<36;j++){
            var s=actor.getInventory().getItem(j);
            if(s.is(EquipmentContent.CHEST.get())&&data(s).getUUID("Id").equals(id(i)))return j;
        }
        return -1;
    }
    static ItemStack withdraw(Item item,int count){
        var inv=actor.getInventory();
        for(int j=0;j<36;j++){
            var s=inv.getItem(j);
            if(s.is(item)&&s.getCount()>=count)return inv.removeItem(j,count);
        }
        throw new IllegalStateException("stock "+item);
    }
    static void load(ServerPlayer p) throws Exception {
        check(actor==null&&p.containerMenu==p.inventoryMenu,"server restart");
        actor=p;
        var level=p.serverLevel();
        var inv=p.getInventory();
        phase=Integer.parseInt(Files.readString(ROOT.resolve("permission")).strip());
        check(phase==0||phase==1,"phase");
        Files.createFile(ROOT.resolve("started"+phase));
        route=Files.readAllLines(ROOT.resolve("turns.rows")).stream().filter(s->s.startsWith("reverse-single ")).toList();
        keys=Files.readAllLines(ROOT.resolve("materials.txt"));
        check(route.size()==382&&keys.size()==14&&route.get(102).startsWith("reverse-single 6 13 5 0 0 0 ")
            &&route.get(116).startsWith("reverse-single 7 13 5 1 4 4 "),"recorded path");
        if(phase==0){
            var pos=new BlockPos(802,102,321);
            check(level.isEmptyBlock(pos)&&level.isEmptyBlock(TABLE)&&level.setBlockAndUpdate(pos,Blocks.BARREL.defaultBlockState()),"starter");
            var barrel=(Container)level.getBlockEntity(pos);
            int count=0;
            for(int j=0;j<inv.getContainerSize();j++)if(!inv.getItem(j).isEmpty()){
                check(count<27,"starter count");
                barrel.setItem(count++,inv.removeItemNoUpdate(j));
            }
            barrel.setChanged();
            check(inv.isEmpty()&&level.setBlockAndUpdate(TABLE,ProjectTableContent.BLOCK.get().defaultBlockState()),"table");
            ((ProjectTableEntity)level.getBlockEntity(TABLE)).installModule(new ItemStack(ToolmakingContent.MODULE.get()));
            for(int k=0;k<4;k++)inv.setItem(15+k,new ItemStack(medium(k),new int[]{16,4,4,5}[k]));
        }
        check(((ProjectTableEntity)level.getBlockEntity(TABLE)).hasModule(StationModule.TOOLMAKING),"module");
        var start=new ItemStack(EquipmentContent.CHEST.get());
        var d=data(start);d.putUUID("Id",id(0));write(start,d);experience(start,"Protection",2304);
        start=develop(start,0,102);
        for(int i=0;i<6;i++){
            var s=start.copy();d=data(s);d.putUUID("Id",id(i));write(s,d);expected.add(s);
            if(phase==0)inv.setItem(9+i,s.copy());
        }
        audit("initial");
        if(phase==1){
            for(int i=0;i<6;i++){
                int j=find(i);
                var s=develop(inv.getItem(j),103,116);
                check(data(s).getUUID("Id").equals(id(i)),"advance");
                inv.setItem(j,s);expected.set(i,s.copy());
            }
        }
        inv.setChanged();p.inventoryMenu.broadcastChanges();
        audit("ready");
    }

    static void audit(String label){
        var inv=actor.getInventory();
        List<ItemStack> stacks=new ArrayList<>();
        for(int i=0;i<inv.getContainerSize();i++)stacks.add(inv.getItem(i));
        String where="bag";
        int mat=0;
        if(menu!=null){
            check(actor.containerMenu==menu&&menu.stillValid(actor)&&!menu.playerInventory().showingBelt(),"menu");
            var input=menu.workpiece();
            var payment=menu.getSlot(MATERIAL).getItem();
            if(!input.isEmpty())where="placed";
            if(!menu.getCarried().isEmpty())where="cursor";
            stacks.addAll(List.of(input,payment,menu.getCarried()));
            mat=payment.getCount();
        }else check(actor.containerMenu==actor.inventoryMenu,"closed");
        check(actor.inventoryMenu.getCarried().isEmpty()&&MonsterArenaInventory.pending(actor)==0
            &&actor.serverLevel().getEntitiesOfClass(ItemEntity.class,new AABB(800,99,320,816,106,336)).isEmpty(),"overflow");
        var counts=new int[4];
        var seen=new boolean[6];
        for(var s:stacks){
            if(s.isEmpty())continue;
            if(s.is(EquipmentContent.CHEST.get())){
                int i=(int)data(s).getUUID("Id").getLeastSignificantBits()-7601;
                check(i>=0&&i<6&&!seen[i]&&ItemStack.matches(expected.get(i),s),"gear "+i);
                seen[i]=true;
            }else{
                int k=0;
                while(k<4&&!s.is(medium(k)))k++;
                check(k<4&&s.isComponentsPatchEmpty()&&s.getCount()<=s.getMaxStackSize(),"other");
                counts[k]+=s.getCount();
            }
        }
        for(boolean present:seen)check(present,"missing");
        int n=0;
        for(var s:expected)if(Metalwork.paid(s,Items.QUARTZ)==6)n++;
        int[] goal={16-4*Math.min(2,n)+5*Math.max(0,n-4),4-Math.clamp(n-2,0,2),4-Math.max(0,n-4),5};
        check(Arrays.equals(counts,goal),"balance "+Arrays.toString(counts));
        var piece=expected.get(Math.min(index,5));
        log(label+" "+index+" "+where+" "+mat+" "+counts[0]+" "+counts[1]+" "+counts[2]+" "+counts[3]+" "
            +n+" "+units(piece)+" "+Metalwork.paid(piece,Items.QUARTZ)+" "+piece.getEnchantmentValue()+" "+piece.getMaxDamage());
    }
    static void offer(){
        check(menu==null&&index<6&&actor.containerMenu==actor.inventoryMenu,"new case");
        var table=(ProjectTableEntity)actor.serverLevel().getBlockEntity(TABLE);
        ToolmakingContent.open(actor,table);
        menu=(ToolmakingMenu)actor.containerMenu;
        check(menu.stillValid(actor)&&!menu.equippedMode()&&menu.getSlot(MATERIAL).getItem().isEmpty()
            &&menu.getSlot(TOOL).getItem().isEmpty(),"placed");
        menu.getSlot(TOOL).set(actor.getInventory().removeItemNoUpdate(find(index)));
        menu.getSlot(MATERIAL).set(withdraw(medium(kind()),qty()));
        menu.broadcastChanges();
        revision=menu.quoteRevision();
        token=menu.action(bulk());
        quoted=menu.preview(false);
        check(revision>0,"revision");
        checkQuote();
        audit("offer");
    }
    static void checkQuote(){
        var m=menu;
        int cost=phase==1?use():0,back=phase==1?change():0;
        var payment=Metalwork.payment(m.getSlot(MATERIAL).getItem());
        check(m.quoteRevision()==revision&&m.action(bulk())==token&&m.status()==(phase==0?NOTHING_TO_DO:INVEST)
            &&m.getCarried().isEmpty()&&ItemStack.matches(m.workpiece(),expected.get(index))
            &&m.getSlot(MATERIAL).getItem().getCount()==qty()&&payment.item()==Items.QUARTZ
            &&payment.value()==new int[]{1,4,9}[kind()],"terms "+m.status());
        for(boolean b:new boolean[]{false,true}){
            check(m.cost(b)==cost&&m.change(b)==back&&m.changeNuggets(b)==0
                &&ItemStack.matches(quoted,m.preview(b))&&quoted.isEmpty()==(phase==0),"preview");
        }
        if(phase==1)check(ItemStack.matches(quoted,develop(expected.get(index),116,117)),"expected output");
    }
    static void denied(){
        check(menu.status()==NOTHING_TO_DO,"reason");
        for(boolean b:new boolean[]{false,true})check(menu.preview(b).isEmpty()&&menu.cost(b)==0
            &&menu.change(b)==0&&menu.changeNuggets(b)==0,"refusal");
    }
    static void replay(){
        check(menu.getCarried().isEmpty()&&actor.inventoryMenu.getCarried().isEmpty()&&menu.action(bulk())!=token,"stale");
        var bytes=new FriendlyByteBuf(Unpooled.buffer());
        try{
            var codec=ServerboundContainerButtonClickPacket.STREAM_CODEC;
            codec.encode(bytes,new ServerboundContainerButtonClickPacket(menu.containerId,token));
            var packet=codec.decode(bytes);
            check(packet.buttonId()==token&&packet.containerId()==menu.containerId,"packet");
            actor.connection.handleContainerButtonClick(packet);
        }finally{bytes.release();}
    }
    static void finish(){
        var m=menu;
        var pay=m.getSlot(MATERIAL);
        if(phase==0){
            denied();checkQuote();audit("refused");
        }else{
            check(m.workpiece().isEmpty()&&pay.getItem().is(medium(kind()))&&pay.getItem().getCount()==qty()-use(),"tender");
            check(bulk()?m.getCarried().isEmpty()&&find(index)>=0:ItemStack.matches(quoted,m.getCarried())&&find(index)<0,"delivery");
            expected.set(index,quoted.copy());
            audit("paid");
            var result=bulk()?actor.getInventory().removeItemNoUpdate(find(index)):m.getCarried();
            m.setCarried(ItemStack.EMPTY);
            m.getSlot(TOOL).set(result);
            m.broadcastChanges();
            denied();audit("seventh");
            int stopped=m.quoteRevision();
            replay();
            check(m.quoteRevision()==stopped,"restaged replay");
            denied();audit("repeat");
            var rest=pay.remove(pay.getItem().getCount());
            check(actor.getInventory().add(rest)&&rest.isEmpty(),"return tender");
            pay.set(withdraw(Items.NETHERITE_INGOT,5));
            m.broadcastChanges();
            int current=m.quoteRevision();
            check(current>stopped&&stopped>revision&&m.cost(bulk())==5&&m.status()==INVEST
                &&m.getSlot(RESULT).mayPickup(actor)&&m.canConfirm(current,bulk())
                &&ItemStack.matches(m.preview(bulk()),develop(expected.get(index),117,118)),"replacement");
            audit("replacement");
            replay();
            check(m.quoteRevision()==current&&m.cost(bulk())==5&&m.canConfirm(current,bulk())
                &&pay.getItem().is(Items.NETHERITE_INGOT)&&pay.getItem().getCount()==5
                &&ItemStack.matches(m.workpiece(),expected.get(index)),"old action spent new quote");
            audit("stale");
            log("tokens "+index+" "+m.containerId+" "+revision+" "+stopped+" "+current+" "+token+" "+m.action(bulk()));
        }
        actor.closeContainer();
        menu=null;
        audit("closed");
        index++;
    }
    static void run(ServerPlayer p,String step) throws Exception {
        var server=p.server;
        var level=server.overworld();
        check(server.isDedicatedServer()&&level.getSeed()==740801&&server.getPlayerCount()==1
            &&Files.isRegularFile(Path.of(".mcbotty-disposable"))&&Files.isDirectory(ROOT)&&!Files.isSymbolicLink(ROOT)
            &&p.serverLevel()==level&&p.isAlive()&&!p.hasPermissions(2)&&p.getHealth()==20
            &&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&BeltContent.worn(p).isEmpty()
            &&FTBTeamsAPI.api().getManager().getTeamForPlayer(p).orElseThrow().getId().equals(p.getUUID())
            &&!MonsterArena.active(p)&&server.getWorldData().getDifficulty()==net.minecraft.world.Difficulty.NORMAL
            &&p.distanceToSqr(807.5,102,328.5)<4&&p.getActiveEffects().isEmpty(),"fixture");
        if(step.equals("load")){load(p);return;}
        check(p==actor,"actor");
        switch(step){
            case "open"->offer();
            case "seen"->{
                checkQuote();
                log("quote "+index+" "+menu.containerId+" "+revision+" "+token+" "+bulk()+" "
                   +BuiltInRegistries.ITEM.getKey(medium(kind()))+" "+menu.status()+" "+menu.cost(false)+" "
                   +menu.cost(true)+" "+menu.change(false)+" "+menu.change(true)+" "+menu.changeNuggets(bulk())+" "
                   +(quoted.isEmpty()?0:quoted.getEnchantmentValue()));
            }
            case "finish"->finish();
            case "seal"->{check(index==6&&menu==null,"order");audit("seal");actor=null;}
            default->throw new IllegalStateException("command");
        }
    }
    @SubscribeEvent
    static void commands(RegisterCommandsEvent event){
        var root=Commands.literal("quartz740").requires(c->c.hasPermission(4)&&c.getEntity()==null);
        for(String op:STEPS)root.then(Commands.literal(op).executes(ctx->{
            var src=ctx.getSource();
            try{
                var p=src.getServer().getPlayerList().getPlayerByName("QA_Edge");
                check(p!=null,"player");
                run(p,op);
                src.sendSuccess(()->Component.literal("Q740 "+op+" "+phase+" "+index),false);
                return 1;
            }catch(Exception e){
                src.sendFailure(Component.literal("Q740 refused "+e.getClass().getSimpleName()+" "+e.getMessage()));
                return 0;
            }
        }));
        event.getDispatcher().register(root);
    }
}
