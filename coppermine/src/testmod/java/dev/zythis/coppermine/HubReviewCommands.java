package dev.zythis.coppermine;

import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Disposable real-dimension review harness. Not part of the shipped mod. */
@EventBusSubscriber(modid="coppermine")
public final class HubReviewCommands {
    static void check(boolean okay,String why){if(!okay)throw new IllegalStateException(why);}
    @SubscribeEvent public static void commands(RegisterCommandsEvent e){
        var command=Commands.literal("hubreview").requires(s->s.hasPermission(2));
        for(String phase:List.of("travel","persistence","protection","refinery","eject"))command.then(Commands.literal(phase).executes(c->{
            var p=c.getSource().getPlayerOrException();
            check(p.server.getPort()==25579&&p.server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals("hub-review"),"requires isolated hub-review server");
            check(active==null,"another Hub review trip is in progress");
            if(phase.equals("travel")||phase.equals("persistence")){
                active=new Review(p,phase);
                c.getSource().sendSuccess(()->Component.literal("HUB_REVIEW "+phase+" PENDING. See player chat and server log."),false);
                return 1;
            }
            String result=run(p,phase);c.getSource().sendSuccess(()->Component.literal("HUB_REVIEW "+phase+" PASS "+result),false);return 1;
        }));e.getDispatcher().register(command);
    }
    static void click(ServerPlayer p,BlockPos pos){
        p.gameMode.useItemOn(p,p.serverLevel(),p.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false));
    }
    static void stand(ServerPlayer p,BlockPos pos){p.teleportTo(p.serverLevel(),pos.getX()+.5,pos.getY()+1,pos.getZ()+2.5,180f,20f);}

    private static final List<HubContent.Home> HOMES=List.of(HubContent.Home.SKY,HubContent.Home.STONE,HubContent.Home.OCEAN);
    private static Review active;

    // Wait for each real gate or return trip, including the client's dimension acknowledgement.
    private static final class Review {
        final ServerPlayer p;
        final String phase;
        final UUID team;
        final EnumMap<HubContent.Home,BlockPos> expected=new EnumMap<>(HubContent.Home.class);
        HubContent.Home waiting;
        int next,started;

        Review(ServerPlayer p,String phase){
            this.p=p;this.phase=phase;team=HubContent.owner(p);started=p.server.getTickCount();
            if(phase.equals("travel")){
                p.setGameMode(GameType.SURVIVAL);p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            }else next=HOMES.size();
            HubContent.goToHub(p);
        }

        boolean step(){
            check(p.server.getPlayerList().getPlayer(p.getUUID())==p&&p.connection.isAcceptingMessages()
                &&p.isAlive()&&team.equals(HubContent.owner(p)),"visitor or team changed");
            check(p.server.getTickCount()-started<RandomTeleport.TIMEOUT+40,"timed out waiting for "+waiting);
            if(p.isChangingDimension())return false;
            var reg=HubContent.Registry.of(p.server);
            if(waiting!=null){
                if(p.level().dimension()!=waiting.dimension)return false;
                var home=reg.get(team,waiting);
                check(home!=null&&home.pos().equals(HubContent.arrivalAt(p.position())),"wrong landing: "+waiting);
                expected.putIfAbsent(waiting,home.pos());
                check(expected.get(waiting).equals(home.pos()),"another world replaced an address");
            }else check(p.serverLevel()==p.server.overworld(),"did not reach the hub");
            if(next==2*HOMES.size()){
                HubContent.goToHub(p);
                check(p.serverLevel()==p.server.overworld(),"did not return to the hub");
                return true;
            }
            waiting=HOMES.get(next%HOMES.size());
            started=p.server.getTickCount();
            if(next<HOMES.size()){
                var at=next==0?new BlockPos(0,WorldStarts.START_Y,0).offset(HubBuilder.SKY):p.blockPosition().east(3);
                if(next!=0)p.serverLevel().setBlockAndUpdate(at,HubContent.gateFor(waiting).defaultBlockState());
                stand(p,at);click(p,at);
            }else{
                var home=reg.get(team,waiting);
                check(home!=null,"saved address missing: "+waiting);
                expected.putIfAbsent(waiting,home.pos());
                check(HomeTravel.request(p,waiting,false),"return refused: "+waiting);
            }
            next++;
            return false;
        }
    }

    @SubscribeEvent static void reviewTick(ServerTickEvent.Post event){
        var review=active;
        if(review==null||review.p.server!=event.getServer())return;
        String result;
        try{
            if(!review.step())return;
            result="PASS all three homes revisited without founding on return";
        }catch(RuntimeException failure){
            result="FAIL "+failure.getMessage();
        }
        active=null;
        var message=Component.literal("HUB_REVIEW "+review.phase+" "+result);
        com.mojang.logging.LogUtils.getLogger().info("{}",message.getString());
        if(review.p.connection.isAcceptingMessages())review.p.sendSystemMessage(message);
    }

    @SubscribeEvent static void stopping(ServerStoppingEvent event){
        if(active!=null&&active.p.server==event.getServer())active=null;
    }

    static String run(ServerPlayer p,String phase){
        if(phase.equals("protection")){
            HubContent.goToHub(p);p.setGameMode(GameType.SURVIVAL);
            var gate=new BlockPos(0,WorldStarts.START_Y,0).offset(HubBuilder.SKY);stand(p,gate);
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ToolmakingContent.OMNI_TOOL.get()));p.setShiftKeyDown(true);click(p,gate);p.setShiftKeyDown(false);
            check(p.serverLevel().getBlockState(gate).is(HubContent.SKY_GATE.get()),"hub gate was stolen");
            p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);var book=new BlockPos(0,WorldStarts.START_Y,27);stand(p,book);click(p,book);
            check(p.containerMenu instanceof net.minecraft.world.inventory.LecternMenu,"manual did not open");
            check(!p.containerMenu.clickMenuButton(p,3),"Take Book was allowed");p.closeContainer();
            var wheel=new BlockPos(0,WorldStarts.START_Y,0).offset(HubBuilder.WHEEL);stand(p,wheel);p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.COPPER_INGOT));p.setShiftKeyDown(true);click(p,wheel);p.setShiftKeyDown(false);
            check(Copperline.has(p,"hydraulics/first_turn"),"hub protection blocked copper inspection");
            HubContent.goToHub(p);return "gate pickup denied, lectern readable and immutable, actual copper inspection earned first_turn";
        }
        if(phase.equals("eject")){
            check(p.containerMenu instanceof AdvancedRefineryMenu,"open refinery controls first");
            var menu=(AdvancedRefineryMenu)p.containerMenu;int before=p.getInventory().countItem(SolarThermalContent.HEARTH.get().asItem());
            check(menu.clickMenuButton(p,AdvancedRefineryMenu.EJECT_HEARTH)&&!menu.hearthFitted(),"actual Hearth button failed");
            check(p.getInventory().countItem(SolarThermalContent.HEARTH.get().asItem())==before+1&&!menu.clickMenuButton(p,AdvancedRefineryMenu.EJECT_HEARTH),"hearth refund lost or duplicated");
            return "actual menu handler returned exactly one hearth and refuses a second refund";
        }
        check(HubContent.goHome(p,HubContent.Home.SKY,false),"found Sky before refinery review");p.setGameMode(GameType.CREATIVE);
        var at=p.blockPosition().south(5);for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z++)p.serverLevel().setBlockAndUpdate(at.offset(x,-1,z),Blocks.STONE_BRICKS.defaultBlockState());
        p.serverLevel().setBlockAndUpdate(at,AdvancedWorksContent.REFINERY.get().defaultBlockState());var plant=(AdvancedRefineryEntity)p.level().getBlockEntity(at);
        plant.installHearth(new ItemStack(SolarThermalContent.HEARTH.get()));stand(p,at);AdvancedWorksContent.openPlant(p,plant);
        return "open actual refinery controls with installed hearth";
    }
}
