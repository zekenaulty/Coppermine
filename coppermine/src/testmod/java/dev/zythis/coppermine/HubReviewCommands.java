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

/** Disposable real-dimension review harness. Not part of the shipped mod. */
@EventBusSubscriber(modid="coppermine")
public final class HubReviewCommands {
    static void check(boolean okay,String why){if(!okay)throw new IllegalStateException(why);}
    @SubscribeEvent public static void commands(RegisterCommandsEvent e){
        var command=Commands.literal("hubreview").requires(s->s.hasPermission(2));
        for(String phase:List.of("travel","persistence","protection","refinery","eject"))command.then(Commands.literal(phase).executes(c->{
            var p=c.getSource().getPlayerOrException();
            check(p.server.getPort()==25579&&p.server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals("hub-review"),"requires isolated hub-review server");
            String result=run(p,phase);c.getSource().sendSuccess(()->Component.literal("HUB_REVIEW "+phase+" PASS "+result),false);return 1;
        }));e.getDispatcher().register(command);
    }
    static void click(ServerPlayer p,BlockPos pos){
        p.gameMode.useItemOn(p,p.serverLevel(),p.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false));
    }
    static void stand(ServerPlayer p,BlockPos pos){p.teleportTo(p.serverLevel(),pos.getX()+.5,pos.getY()+1,pos.getZ()+2.5,180f,20f);}
    static String run(ServerPlayer p,String phase){
        var reg=HubContent.Registry.of(p.server);var team=HubContent.owner(p);
        if(phase.equals("travel")){
            p.setGameMode(GameType.SURVIVAL);p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            var expected=new EnumMap<HubContent.Home,BlockPos>(HubContent.Home.class);
            HubContent.goToHub(p);
            var gate=new BlockPos(0,WorldStarts.START_Y,0).offset(HubBuilder.SKY);stand(p,gate);click(p,gate);
            check(p.level().dimension()==HubContent.Home.SKY.dimension,"real hub gate did not found Sky");
            expected.put(HubContent.Home.SKY,reg.get(team,HubContent.Home.SKY).pos());
            for(var home:List.of(HubContent.Home.STONE,HubContent.Home.OCEAN)){
                var at=p.blockPosition().east(3);p.serverLevel().setBlockAndUpdate(at,HubContent.gateFor(home).defaultBlockState());stand(p,at);click(p,at);
                check(p.level().dimension()==home.dimension,"crafted direct gate failed: "+home);expected.put(home,reg.get(team,home).pos());
            }
            for(var home:HubContent.Home.values()){
                check(HubContent.goHome(p,home,false)&&p.level().dimension()==home.dimension,"chat-equivalent return failed");
                check(reg.get(team,home).pos().equals(expected.get(home)),"another world replaced an address");
            }
            HubContent.goToHub(p);return "real hub -> Sky -> Stone -> Ocean; all three addresses retained for team "+team;
        }
        if(phase.equals("persistence")){
            for(var home:HubContent.Home.values())check(reg.get(team,home)!=null&&HubContent.goHome(p,home,false),"saved address missing: "+home);
            HubContent.goToHub(p);return "all three persisted homes revisited without founding";
        }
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
