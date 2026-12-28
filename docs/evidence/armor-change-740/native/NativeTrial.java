package dev.zythis.coppermine;

import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import static dev.zythis.coppermine.ToolmakingMenu.*;

/** Test-only overlay. One marked server, physical table, UI actions only, explicitly supplied stock. */
@EventBusSubscriber(modid = "coppermine")
public final class NativeTrial {
    static final Path LOG = Path.of("native-740");
    static final BlockPos TABLE = new BlockPos(807,102,325);
    static final AABB AREA = new AABB(800,99,320,816,106,336);
    static final List<String> STEPS = List.of("setup","single","merge","full","one","swap","remove","quick","stow","see");

    static void require(boolean ok, String reason) {
        if (!ok) throw new IllegalStateException(reason);
    }
    static void write(String key, Object value) throws Exception {
        Files.writeString(LOG.resolve(key), value.toString(), StandardOpenOption.CREATE_NEW);
    }
    static UUID id(String name) throws Exception { return UUID.fromString(Files.readString(LOG.resolve(name))); }

    @SubscribeEvent
    static void register(RegisterCommandsEvent event) {
        var root = Commands.literal("native740").requires(c -> c.hasPermission(4) && c.getEntity() == null);
        for (var step : STEPS) root.then(Commands.literal(step).executes(ctx -> {
            var source = ctx.getSource();
            try {
                var server = source.getServer();
                int i = STEPS.indexOf(step);

                var p = server.getPlayerList().getPlayerByName("QA_Quote");
                var level = server.overworld();
                require(server.isDedicatedServer() && level.getSeed() == 740750 && server.getPlayerCount() == 1
                        && Files.isRegularFile(Path.of(".mcbotty-disposable")) && Files.isDirectory(LOG)
                        && !Files.isSymbolicLink(LOG) && Files.isRegularFile(LOG.resolve("permission")), "fixture");
                require(p != null && p.serverLevel() == level && p.isAlive() && p.gameMode.getGameModeForPlayer()==net.minecraft.world.level.GameType.SURVIVAL
                        && !p.hasPermissions(2) && level.hasChunkAt(TABLE) && (p.containerMenu == p.inventoryMenu || p.containerMenu instanceof ToolmakingMenu)
                        && p.inventoryMenu.getCarried().isEmpty() && BeltContent.worn(p).isEmpty(), "actor");
                var team = FTBTeamsAPI.api().getManager().getTeamForPlayer(p).orElseThrow().getId();
                require(team.equals(p.getUUID()), "expected personal team");
                if (step.equals("setup")) write("actor",team);
                require(team.equals(id("actor")), "identity");
                if (!step.equals("see")) {
                    require(p.containerMenu==p.inventoryMenu && p.inventoryMenu.getCarried().isEmpty(),"open menu");
                    if (step.equals("setup")) setup(p);
                    else if (step.equals("stow")) stow(p);
                    else load(p,i,step);
                }
                String row = "N740 " + step + " "+level.getGameTime()+" "+inspect(p);
                source.sendSuccess(() -> Component.literal(row),false);
                return 1;
            } catch (Exception failure) {
                source.sendFailure(Component.literal("N740 refused " + step + " " + failure.getClass().getSimpleName()
                        + " " + failure.getMessage()));
                return 0;
            }
        }));
        event.getDispatcher().register(root);
    }

    static List<ItemEntity> drops(ServerLevel level) {
        return level.getEntitiesOfClass(ItemEntity.class,AREA,ItemEntity::isAlive);
    }

    static Container barrel(ServerLevel level,int i) {
        return (Container) level.getBlockEntity(new BlockPos(802+i,102,321));
    }

    static void setup(ServerPlayer p) throws Exception {
        var level=p.serverLevel();
        require(level.isEmptyBlock(TABLE) && drops(level).isEmpty(), "area");
        require(level.setBlockAndUpdate(TABLE,ProjectTableContent.BLOCK.get().defaultBlockState()), "table");
        require(((ProjectTableEntity)level.getBlockEntity(TABLE)).installModule(new ItemStack(ToolmakingContent.MODULE.get())), "module");
        for (int i=0; i<=7; i++) {
            var pos=new BlockPos(802+i,102,321);
            require(level.isEmptyBlock(pos) && level.setBlockAndUpdate(pos,Blocks.BARREL.defaultBlockState())
                    && barrel(level,i).isEmpty(), "barrel");
        }
        var inv=p.getInventory();
        int starter=0;
        for (int i=0; i<inv.getContainerSize(); i++) {
            if (inv.getItem(i).isEmpty()) continue;
            require(starter<27,"starter size");
            barrel(level,0).setItem(starter++,inv.removeItemNoUpdate(i));
        }
        inv.setChanged();
        write("starter",starter);
    }

    static String current() throws Exception {
        String current="-";
        for (var s : STEPS) {
            if (Files.isRegularFile(LOG.resolve(s+".id")) && !Files.isRegularFile(LOG.resolve(s+".stowed"))) {
                require(current.equals("-"),"ambiguous case");
                current=s;
            }
        }
        return current;
    }

    static void load(ServerPlayer p,int i,String step) throws Exception {
        var inv=p.getInventory();
        require(i>0 && i<=7 && Files.exists(LOG.resolve("starter")) && current().equals("-")
                && inv.isEmpty() && drops(p.serverLevel()).isEmpty() && barrel(p.serverLevel(),i).isEmpty(), "dirty start");
        var chest=new ItemStack(EquipmentContent.CHEST.get());
        write(step+".id",EquipmentProgress.identity(chest));
        boolean tight=List.of("merge","one","full").contains(step);
        if (tight) for(int s=0;s<36;s++) {
            if (s!=9 && s!=10 && !(s==11 && step.equals("merge"))) inv.setItem(s,new ItemStack(Items.DIRT,64));
        }
        inv.setItem(9,chest);
        inv.setItem(10,new ItemStack(Items.COPPER_BLOCK,tight ? 2 : 1));
        if(step.equals("merge")) inv.setItem(11,new ItemStack(Items.COPPER_INGOT,56));
        if(step.equals("swap") || step.equals("quick")) inv.setItem(11,new ItemStack(Items.QUARTZ_BLOCK));
        inv.setChanged();
        p.inventoryMenu.broadcastChanges();
    }

    static String show(ItemStack s,String step) throws Exception {
        if(s.isEmpty())return "-";
        if(EquipmentProgress.is(s)) {
            var data=EquipmentProgress.data(s);
            require(s.getCount()==1 && s.is(EquipmentContent.CHEST.get()) && data.hasUUID("Id")
                    && data.getUUID("Id").equals(id(step+".id")),"piece identity");
            return "gear."+EquipmentProgress.units(s)+"."+s.getMaxDamage()+"."+Metalwork.paid(s,Items.COPPER_INGOT)
                    +"."+Metalwork.paid(s,Items.QUARTZ);
        }
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).getPath()+"."+s.getCount();
    }

    static String inspect(ServerPlayer p) throws Exception {
        String step=current();
        var inv=p.getInventory();
        var stock=new ArrayList<String>();
        int free=0,dirt=0;
        for(int i=0;i<inv.getContainerSize();i++) {
            var s=inv.getItem(i);
            if(s.isEmpty()) { if(i<36) free++; continue; }
            if(i<36 && s.is(Items.DIRT)) dirt+=s.getCount();
            else stock.add(i+"."+show(s,step));
        }
        String menu="menu=closed";
        if(p.containerMenu instanceof ToolmakingMenu m) {
            require(m.stillValid(p) && !m.playerInventory().showingBelt(),"invalid");
            menu="menu="+m.containerId+" state="+m.getStateId()+" rev="+m.quoteRevision()+" status="+m.status()
                    +" tool="+show(m.getSlot(0).getItem(),step)+" mat="+show(m.getSlot(1).getItem(),step)
                    +" preview="+show(m.preview(),step)+"/"+show(m.preview(true),step)
                    +" cost="+m.cost(false)+"/"+m.cost(true)+" change="+m.change(false)+"/"+m.change(true)
                    +" hand="+show(m.getCarried(),step);
        }
        var loose=new ArrayList<String>();
        for(var drop : drops(p.serverLevel()))loose.add(show(drop.getItem(),step));
        return "case="+step+" "+menu+" other="+show(p.inventoryMenu.getCarried(),step)+" free="+free+" dirt="+dirt
                +" stock="+String.join(",",stock)+" loose="+String.join(",",loose);
    }

    // Fixture cleanup only between closed, inspected cases. Never used for settlement.
    static void stow(ServerPlayer p) throws Exception {
        String step=current();
        require(!step.equals("-"),"nothing to stow");
        var inv=p.getInventory();
        var store=barrel(p.serverLevel(),STEPS.indexOf(step));
        require(store.isEmpty(),"escrow occupied");
        String prior=inspect(p);
        require(prior.split("gear\\.",-1).length==2,"piece count");
        write(step+".before",prior);
        int n=0;
        for (int i=0; i<inv.getContainerSize(); i++) {
            var item=inv.getItem(i);
            if(item.isEmpty())continue;
            if(item.is(Items.DIRT)) inv.removeItemNoUpdate(i);
            else {
                require(n<27,"space");
                store.setItem(n++,inv.removeItemNoUpdate(i));
            }
        }
        for(var item : drops(p.serverLevel())) {
            require(n<27,"space");
            var stock=item.getItem().copy();
            item.discard();
            store.setItem(n++,stock);
        }
        inv.setChanged();
        p.inventoryMenu.broadcastChanges();
        write(step+".stowed",n);
    }
}
