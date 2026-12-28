package dev.zythis.coppermine;

import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import java.nio.file.*;
import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import static dev.zythis.coppermine.EquipmentProgress.*;

import static dev.zythis.coppermine.ToolmakingMenu.*;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;

/** QA-only overlay. One command per boot, guarded by private files in a fresh disposable profile. */
@EventBusSubscriber(modid="coppermine")
public final class History740 {
    static final Path LOG=Path.of("history740");
    static final BlockPos TABLE=new BlockPos(807,102,325);
    static final List<String> CASES=List.of("unpaid","iron","steel","prepaid","direct","both","legacy");
    static final Item FE=Items.IRON_INGOT, DIA=Items.DIAMOND;
    static final List<String> rows=new ArrayList<>();
    static ServerPlayer actor;
    static int count;
    static void require(boolean ok,String why){if(!ok)throw new IllegalStateException(why);}
    static void row(Object... fields){rows.add(String.join(" ",Arrays.stream(fields).map(String::valueOf).toList()));}
    static Item item(String key){return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(key)).orElseThrow();}
    static String key(Item m){return BuiltInRegistries.ITEM.getKey(m).toString();}
    static ItemStack chest(){return new ItemStack(EquipmentContent.CHEST.get());}
    static UUID id(ItemStack s){
        require(s.is(EquipmentContent.CHEST.get())&&s.getCount()==1&&data(s).hasUUID("Id"),"missing identity");
        return data(s).getUUID("Id");
    }
    static int stock(Item m){
        int n=0;
        for(var stack:actor.getInventory().items)if(stack.is(m))n+=stack.getCount();
        return n;
    }
    static void clean(){
        require(actor.serverLevel().getEntitiesOfClass(ItemEntity.class,new AABB(800,99,320,816,106,336)).isEmpty(),"drop");
        require(actor.inventoryMenu.getCarried().isEmpty()&&actor.containerMenu.getCarried().isEmpty(),"cursor");
    }
    static ToolmakingMenu open(){
        var table=(ProjectTableEntity)actor.serverLevel().getBlockEntity(TABLE);
        require(table.hasModule(StationModule.TOOLMAKING),"module");
        ToolmakingContent.open(actor,table);
        var menu=(ToolmakingMenu)actor.containerMenu;
        require(menu.stillValid(actor)&&!menu.playerInventory().showingBelt(),"station");
        return menu;
    }
    static ItemStack collect(UUID uid){
        var inv=actor.getInventory();
        int found=-1;
        for(int i=0;i<36;i++){
            var s=inv.getItem(i);
            if(s.is(EquipmentContent.CHEST.get())&&id(s).equals(uid)){
                require(found<0,"duplicate");
                found=i;
            }
        }
        require(found>=0,"missing");
        return inv.removeItemNoUpdate(found);
    }

    // Exact injected offer. Single results land on cursor. Shift results land in ordinary inventory.
    static ItemStack pay(ToolmakingMenu m,String name,ItemStack s,Item material,int amount,boolean bulk){
        clean();
        UUID uid=id(s);
        var offer=new ItemStack(material,amount);
        var tender=Metalwork.payment(offer);
        var metal=tender.item();
        int before=Metalwork.paid(s,metal),balance=stock(metal);
        require(m.stillValid(actor)&&m.workpiece().isEmpty()&&m.getSlot(MATERIAL).getItem().isEmpty(),"inputs");
        m.getSlot(TOOL).set(s);
        m.getSlot(MATERIAL).set(offer);
        m.broadcastChanges();
        int cost=m.cost(bulk),action=m.action(bulk),revision=m.quoteRevision(),status=m.status();
        var expected=m.preview(bulk);
        long change=m.change(bulk);
        require(!expected.isEmpty()&&revision>0&&cost==amount&&m.changeNuggets(bulk)==0,"quote."+name+"."+key(metal)+"."+status);
        require(m.clickMenuButton(actor,action),"declined."+name);
        var result=bulk?collect(uid):m.getCarried();
        if(!bulk)m.setCarried(ItemStack.EMPTY);
        clean();
        int after=Metalwork.paid(result,metal),refund=stock(metal)-balance;
        require(after>before&&ItemStack.matches(expected,result)&&id(result).equals(uid)
                &&m.workpiece().isEmpty()&&m.getSlot(MATERIAL).getItem().isEmpty()&&refund==change,"delivery");
        long due=0;
        for(int i=before;i<after;i++)due+=Metalwork.cost(i);
        require((long)cost*tender.value()==due+refund,"change");
        var old=actor.getInventory().save(new net.minecraft.nbt.ListTag());
        require(!m.clickMenuButton(actor,action)&&actor.getInventory().save(new net.minecraft.nbt.ListTag()).equals(old)
                &&m.getCarried().isEmpty()&&m.workpiece().isEmpty(),"repeat");
        row("pay",++count,name,key(material),amount,bulk,key(metal),before,after,status,due,refund,units(result),result.getMaxDamage());
        return result;
    }
    static void build(){
        var m=open();
        for(int i=0;i<CASES.size();i++){
            String name=CASES.get(i);
            var s=chest();
            identity(s);
            boolean legacy=name.equals("legacy");
            if(legacy){
                // Only this control starts from edited accounting, as in legacyArmorKeepsItsBonusAndRepeatCurve.
                var d=data(s);
                var ledger=new CompoundTag();
                ledger.putInt(key(FE),1);
                d.putInt("Units",1);
                d.put("Investments",ledger);
                write(s,d);
                refreshDurability(s);
                require(s.getMaxDamage()==360,"synthetic legacy");
            }
            s=pay(m,name,s,item("coppermine:tin_ingot"),35,true);
            s=pay(m,name,s,item("create:zinc_ingot"),35,true);
            s=pay(m,name,s,item("create:brass_ingot"),29,true);
            s=pay(m,name,s,FE,legacy?4:5,true);
            require(units(s)==32&&Metalwork.paid(s,FE)==3&&coreTier(s)==0,"ordinary");
            if(Set.of("iron","both","legacy").contains(name))s=pay(m,name,s,Items.IRON_BLOCK,1,false);
            if(name.equals("steel"))s=pay(m,name,s,item("coppermine:steel_ingot"),8,true);
            if(name.equals("both")||name.equals("prepaid"))s=pay(m,name,s,Items.DIAMOND_BLOCK,1,true);
            require(actor.getInventory().getItem(9+i).isEmpty(),"stow");
            actor.getInventory().setItem(9+i,s);
        }
        actor.closeContainer();
    }
    static void train(int xp){
        for(int i=0;i<CASES.size();i++){
            var s=actor.getInventory().getItem(9+i);
            id(s);
            experience(s,"Travel",xp);
        }
        actor.getInventory().setChanged();
    }
    static void direct(){
        var m=open();
        int slot=9+CASES.indexOf("direct");
        var s=actor.getInventory().removeItemNoUpdate(slot);
        require(rank(s)==4&&coreTier(s)==0,"direct");
        s=pay(m,"direct",s,Items.DIAMOND,1,false);
        s=pay(m,"direct",s,Items.DIAMOND,2,false);
        s=pay(m,"direct",s,Items.DIAMOND,2,false);
        require(actor.getInventory().getItem(slot).isEmpty()&&Metalwork.core(s)==DIA,"promoted");
        actor.getInventory().setItem(slot,s);
        actor.closeContainer();
    }

    static void snapshot(String which,boolean compare) throws Exception {
        clean();
        var access=actor.serverLevel().registryAccess();
        var inv=actor.getInventory();
        var seen=new HashSet<UUID>();
        var before=inv.save(new net.minecraft.nbt.ListTag());
        for(int i=0;i<inv.getContainerSize();i++){
            if(i>=9&&i<9+CASES.size())continue;
            var extra=inv.getItem(i);
            require(extra.isEmpty()||extra.is(FE)||extra.is(DIA),"unmatched slot."+i);
        }
        row("bag",which,stock(FE),stock(DIA));
        for(int i=0;i<CASES.size();i++){
            var name=CASES.get(i);
            var s=inv.getItem(9+i);
            var raw=s.save(access);
            var file=LOG.resolve(which+"-"+name+".snbt");
            require(seen.add(id(s)),"duplicate id");
            if(compare){
                var expected=TagParser.parseTag(Files.readString(file));
                require(raw.equals(expected)&&ItemStack.matches(s,ItemStack.parse(access,expected).orElseThrow()),"changed."+name);
            }else{
                require(TagParser.parseTag(raw.toString()).equals(raw),"encoding");
                Files.writeString(file,raw+"\n",StandardOpenOption.CREATE_NEW);
            }
            var b=Metalwork.bonus(s);
            row("state",which,name,totalExperience(s),rank(s),key(Metalwork.core(s)),coreTier(s),units(s),
                    b.legacy(),b.durability(),s.getMaxDamage(),s.getEnchantmentValue(),armorBonus(s),toughnessBonus(s),
                    s.getDamageValue(),usedSlots(s));
            for(var metal:List.of(FE,item("coppermine:steel_ingot"),item("coppermine:bronze_ingot"),DIA,Items.NETHERITE_INGOT)){
                var offer=new ItemStack(metal,64);
                int paid=Metalwork.paid(s,metal);
                var q=planAtTable(s,offer,actor,false,true);
                var all=quote(s,offer,actor,false,true,true);
                row("next",which,name,key(metal),paid,Metalwork.cost(paid),Metalwork.candidate(s,metal),
                        q.status(),q.detail(),q.materialUse(),all.materialUse(),all.result().isEmpty()?0:Metalwork.paid(all.result(),metal)-paid);
            }
            require(raw.equals(s.save(access)),"read mutated."+name);
        }
        require(before.equals(inv.save(new net.minecraft.nbt.ListTag())),"inventory changed");
    }

    static void prepare(ServerPlayer p) throws Exception {
        var level=p.serverLevel();
        var inv=p.getInventory();
        var at=new BlockPos(802,102,321);
        require(level.isEmptyBlock(at),"area");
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

        var pos=TABLE;
        require(level.isEmptyBlock(pos)&&level.setBlockAndUpdate(pos,ProjectTableContent.BLOCK.get().defaultBlockState()),"table");
        var table=(ProjectTableEntity)level.getBlockEntity(pos);
        table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        require(table.hasModule(StationModule.TOOLMAKING),"module");
        build();
    }

    static void run(ServerPlayer p,String phase) throws Exception {
        var server=p.server;
        var level=server.overworld();
        var inv=p.getInventory();
        var marker=LOG.resolve("permission");
        require(server.isDedicatedServer()&&level.getSeed()==740819&&server.getPlayerCount()==1
                &&Files.isRegularFile(Path.of(".mcbotty-disposable"))&&!Files.isSymbolicLink(LOG)
                &&Files.isRegularFile(marker)&&Files.readString(marker).strip().equals(phase)
                &&actor==null&&p.serverLevel()==level&&p.isAlive()&&!p.hasPermissions(2)
                &&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&p.containerMenu==p.inventoryMenu
                &&p.inventoryMenu.getCarried().isEmpty()&&BeltContent.worn(p).isEmpty()
                &&FTBTeamsAPI.api().getManager().getTeamForPlayer(p).orElseThrow().getId().equals(p.getUUID())
                &&!MonsterArena.active(p)&&MonsterArenaInventory.pending(p)==0&&DefenseSkill.marks(p)==0
                &&server.getWorldData().getDifficulty()==net.minecraft.world.Difficulty.NORMAL,"fixture");
        require(p.distanceToSqr(807.5,102,328.5)<4&&p.getActiveEffects().isEmpty(),"arrival");
        actor=p;
        Files.createFile(LOG.resolve(phase+".started"));
        if(phase.equals("A")){
            prepare(p);
            snapshot("zero",false);
        }else{
            require(Files.readString(LOG.resolve("actor")).equals(p.getUUID().toString()),"actor");
            var table=(ProjectTableEntity)level.getBlockEntity(TABLE);
            require(table.hasModule(StationModule.TOOLMAKING),"module");
            if(phase.equals("B")){
                snapshot("zero",true);
                train(64);
                snapshot("two",false);
                train(192);
                direct();
                snapshot("four",false);
            }else snapshot("four",true);
        }
        inv.setChanged();
        p.inventoryMenu.broadcastChanges();
        Files.write(LOG.resolve(phase+".rows"),rows,StandardOpenOption.CREATE_NEW);
    }

    @SubscribeEvent
    static void commands(RegisterCommandsEvent event){
        var root=Commands.literal("history740").requires(c->c.hasPermission(4)&&c.getEntity()==null);
        for(String phase:List.of("A","B","C"))root.then(Commands.literal(phase).executes(ctx->{
            var src=ctx.getSource();
            try{
                var player=src.getServer().getPlayerList().getPlayerByName("QA_History");
                require(player!=null,"actor");
                run(player,phase);
                src.sendSuccess(()->Component.literal("H740 "+phase+" "+count),false);
                return 1;
            }catch(Exception e){
                src.sendFailure(Component.literal("H740 refused "+e.getClass().getSimpleName()+" "+e.getMessage()));
                return 0;
            }
        }));
        event.getDispatcher().register(root);
    }
}
