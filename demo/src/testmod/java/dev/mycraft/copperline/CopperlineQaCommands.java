package dev.mycraft.copperline;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.task.AdvancementTask;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import java.util.*;

/** Operator fixture for the isolated QA world; never packaged into the normal game. No direct grants. */
@EventBusSubscriber(modid="mycraft")
public final class CopperlineQaCommands {
    static final BlockPos HOME=new BlockPos(800,274,800), FAR=HOME.east(112);
    static final BlockPos KILN=HOME.offset(-4,2,3), DEPOT=HOME.offset(3,0,3), PRESS=DEPOT.above(2), WHEEL=PRESS.east();
    static final List<String> FACTS=List.of("field/origin","field/survey","field/kiln","field/age_two","resonance/pressed","resonance/tuned","resonance/delivery","resonance/return_freight");
    static final InteractionHand HAND=InteractionHand.MAIN_HAND;
    static void check(boolean condition,String message){if(!condition)throw new IllegalStateException(message);}
    @SubscribeEvent public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("copperqa").requires(s->s.hasPermission(4)&&s.getEntity()==null)
                .then(Commands.argument("phase",StringArgumentType.word()).then(Commands.argument("player",EntityArgument.player()).executes(c->{
                    var p=EntityArgument.getPlayer(c,"player");var phase=StringArgumentType.getString(c,"phase");
                    var server=p.server;
                    check(server.getPort()==25568&&server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals("copperline-qa"),"wrong server/world");
                    check(p.serverLevel()==server.overworld()&&!p.getAbilities().instabuild,"requires survival in test Overworld");
                    String result=run(phase,p);
                    c.getSource().sendSuccess(()->Component.literal("COPPER_QA "+phase+" PASS "+result),false);
                    return 1;
                }))));
    }
    static void stand(ServerPlayer p,BlockPos at){
        p.teleportTo(p.serverLevel(),at.getX()+.5,at.getY()+.05,at.getZ()+2.5,180f,15f);
    }
    /** Use the normal server game mode and NeoForge RightClickBlock event with the selected real player. */
    static int click(ServerPlayer p,BlockPos at,Item item,int count,boolean sneak){
        stand(p,at);
        var previous=p.getMainHandItem().copy();
        boolean wasSneaking=p.isShiftKeyDown();
        try{
            p.setShiftKeyDown(sneak);var s=new ItemStack(item,count);p.setItemInHand(HAND,s);
            var hit=new BlockHitResult(Vec3.atCenterOf(at).add(0,0,.49),Direction.SOUTH,at,false);
            p.gameMode.useItemOn(p,p.serverLevel(),s,HAND,hit);
            return p.getMainHandItem().getCount();
        }finally{p.setItemInHand(HAND,previous);p.setShiftKeyDown(wasSneaking);p.inventoryMenu.broadcastChanges();}
    }
    static void floor(ServerLevel l,BlockPos at){
        for(int x=-5;x<=6;x++)for(int z=-3;z<=6;z++){var b=at.offset(x,-1,z);check(l.isEmptyBlock(b),"QA platform site occupied: "+b);}
        for(int x=-5;x<=6;x++)for(int z=-3;z<=6;z++)l.setBlockAndUpdate(at.offset(x,-1,z),Blocks.STONE_BRICKS.defaultBlockState());
    }
    static boolean done(ServerPlayer p,String fact){return Copperline.has(p,fact);}
    static Set<String> proof(ServerPlayer p){
        var file=ServerQuestFile.INSTANCE;
        check(file!=null,"FTB quest file unavailable");
        var team=file.getTeamData(p).orElseThrow(()->new IllegalStateException("FTB has no team for online player"));
        Set<String> matching=new LinkedHashSet<>(),present=new HashSet<>();
        for(var task:file.getAllTasks())if(task instanceof AdvancementTask){
            var tag=new CompoundTag();task.writeData(tag,p.registryAccess());String key=tag.getString("advancement");
            if(!key.startsWith("mycraft:"))continue;
            String fact=key.substring(8); if(!FACTS.contains(fact))continue;
            present.add(fact);
            boolean actual=done(p,fact),taskDone=team.isCompleted(task),questDone=team.isCompleted(task.getQuest());
            check(actual==taskDone && actual==questDone,"FTB mismatch for "+fact+" vanilla="+actual+" task="+taskDone+" quest="+questDone+" (allow time for FTB tick)");
            if(actual)matching.add(fact);
        }
        check(present.containsAll(FACTS),"authored FTB task absent: "+present);
        return matching;
    }
    static String book(ServerPlayer p){
        for(int i=0;i<p.getInventory().getContainerSize();i++){
            var s=p.getInventory().getItem(i);if(!Journal.isFolio(s))continue;
            var content=s.get(DataComponents.WRITTEN_BOOK_CONTENT);return content.getPages(false).stream().map(Component::getString).reduce("",(a,b)->a+"\n"+b);
        }
        throw new IllegalStateException("no field folio in actual player inventory");
    }
    static void ticket(ServerPlayer p,BlockPos pos,String op){
        var source=p.createCommandSourceStack().withPosition(Vec3.atCenterOf(pos));
        p.server.getCommands().performPrefixedCommand(source,"ftbchunks "+op);
    }
    static String run(String phase,ServerPlayer p){
        var l=p.serverLevel(); var data=Copperline.data(p);
        switch(phase){
            case "fresh" -> {check(proof(p).isEmpty()&&!data.contains("home"),"player already started");check(!book(p).contains("FREIGHT RECEIPT"),"premature receipt");return "zero personal/FTB facts; field folio present";}
            case "setup" ->{
                check(!data.contains("home"),"setup already applied");floor(l,HOME);floor(l,FAR);
                CopperlineGameTests.station(l,HOME);CopperlineGameTests.station(l,FAR);
                l.setBlockAndUpdate(KILN.below(2),Blocks.CHEST.defaultBlockState());
                l.setBlockAndUpdate(KILN.below(),Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING,Direction.DOWN));
                l.setBlockAndUpdate(KILN,Blocks.FURNACE.defaultBlockState());
                l.setBlockAndUpdate(DEPOT,CopperlineGameTests.createBlock("depot").defaultBlockState());
                l.setBlockAndUpdate(PRESS,CopperlineGameTests.createBlock("mechanical_press").defaultBlockState()
                        .setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.EAST));
                l.setBlockAndUpdate(WHEEL,CopperlineGameTests.createBlock("water_wheel").defaultBlockState().setValue(BlockStateProperties.FACING,Direction.WEST));
                // A falling stream wets one face of the wheel. The elevated source rests in a walled vertical channel.
                var down=WHEEL.north();
                for(int y=0;y<=2;y++)for(Direction around:List.of(Direction.NORTH,Direction.EAST,Direction.WEST)){
                    var side=down.above(y).relative(around);l.setBlockAndUpdate(side,Blocks.GLASS.defaultBlockState());}
                l.setBlockAndUpdate(down.above(2).south(),Blocks.GLASS.defaultBlockState());
                l.setBlockAndUpdate(down.above(2),Blocks.WATER.defaultBlockState());
                click(p,HOME,Items.COPPER_INGOT,1,true);check(done(p,"field/origin"),"real origin click failed");
                stand(p,HOME);ticket(p,HOME,"claim");ticket(p,HOME,"load");
                click(p,FAR,Items.COPPER_INGOT,1,true);check(done(p,"field/survey")&&!done(p,"field/age_two"),"real survey or age gate failed");
                stand(p,FAR);ticket(p,FAR,"claim");ticket(p,FAR,"load");
                stand(p,HOME);check(click(p,HOME,Items.REDSTONE,1,true)==1&&!done(p,"resonance/delivery"),"early freight consumed charge");
                return "stations 112 blocks apart; activated normal FTB tickets; age gate closed";
            }
            case "fire" ->{
                check(done(p,"field/survey")&&!done(p,"field/kiln"),"wrong firing phase");
                var f=(FurnaceBlockEntity)l.getBlockEntity(KILN);f.setItem(0,new ItemStack(Items.COBBLESTONE,4));
                click(p,KILN,Items.COPPER_INGOT,1,true);check(data.contains("batch"),"physical block-use failed to arm");
                f.setItem(1,new ItemStack(Items.COAL));stand(p,HOME);return "witness armed; live furnace ticking";
            }
            case "age" ->{
                var completed=proof(p);check(completed.size()==4&&completed.contains("field/age_two"),"incorrect field facts "+completed);
                check(book(p).contains("FIELD REGISTER")&&book(p).contains("ROUTE SKETCH")&&!book(p).contains("FREIGHT RECEIPT"),"incorrect age-two journal");
                return completed+"; actual FTB team and original player's book match";
            }
            case "press" ->{
                var m=(MechanicalPressBlockEntity)l.getBlockEntity(PRESS);
                check(m.getKineticSpeed()!=0,"water-wheel press is stopped");
                var depot=(DepotBlockEntity)l.getBlockEntity(DEPOT);check(depot.getHeldItem().isEmpty(),"depot occupied");
                var feed=DEPOT.west();
                check(l.isEmptyBlock(feed),"depot feed site occupied");
                l.setBlockAndUpdate(feed,Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING,Direction.EAST));
                ((HopperBlockEntity)l.getBlockEntity(feed)).setItem(0,new ItemStack(Items.COPPER_INGOT));
                return "water wheel powered press at "+m.getKineticSpeed()+" RPM; hopper supplied with copper";
            }
            case "tune" ->{
                var depot=(DepotBlockEntity)l.getBlockEntity(DEPOT);
                check(depot.getHeldItem().is(CopperlineGameTests.sheet()),"depot has no freshly processed copper sheet");
                click(p,DEPOT,Items.COPPER_INGOT,1,true);check(done(p,"resonance/pressed"),"press not registered");
                depot.setHeldItem(ItemStack.EMPTY); // carry the just-inspected sheet to the home barrel
                CopperlineGameTests.notes(l,HOME,3,7,9);
                check(click(p,HOME,CopperlineGameTests.sheet(),1,true)==1&&!done(p,"resonance/tuned"),"wrong pitches accepted");
                CopperlineGameTests.notes(l,HOME,3,7,10);
                check(click(p,HOME,CopperlineGameTests.sheet(),1,true)==0&&done(p,"resonance/tuned"),"correct chord rejected");
                return "actual depot sheet, mechanical registration and one-sheet tuning confirmed";
            }
            case "freight" ->{
                check(done(p,"resonance/tuned")&&!done(p,"resonance/delivery"),"wrong freight phase");
                check(l.hasChunkAt(FAR),"far destination is not loaded");
                var a=(BarrelBlockEntity)l.getBlockEntity(HOME);var b=(BarrelBlockEntity)l.getBlockEntity(FAR);
                check(a.isEmpty()&&b.isEmpty(),"QA station has unexpected cargo");
                a.setItem(0,new ItemStack(Items.TORCH,12));
                for(int i=0;i<b.getContainerSize();i++)b.setItem(i,new ItemStack(Items.STONE,64));
                check(click(p,HOME,Items.REDSTONE,1,true)==1&&!done(p,"resonance/delivery")&&a.countItem(Items.TORCH)==12,"full destination not handled");
                b.clearContent();
                check(click(p,HOME,Items.REDSTONE,1,true)==0&&a.countItem(Items.TORCH)==4&&b.countItem(Items.TORCH)==8,"cargo/dust accounting failed");
                check(done(p,"resonance/delivery"),"missing earned freight");
                return "sent eight torches, left four in home; failed full-barrel attempt free";
            }
            case "receipt" ->{
                var completed=proof(p);check(completed.size()==7,"missing personal/FTB evidence "+completed);
                String text=book(p);
                check(text.contains("FREIGHT RECEIPT")&&text.contains("8 \u00d7 Torch")&&data.getInt("trips")==1,"missing live inventory book receipt");
                check(l.hasChunkAt(HOME)&&l.hasChunkAt(FAR),"saved/reloaded FTB endpoint not loaded for player");
                check(((BarrelBlockEntity)l.getBlockEntity(FAR)).countItem(Items.TORCH)==8,"receiver contents changed");
                return completed+"; FTB tasks and quests complete; one saved receipt for eight torches; both registered endpoints loaded";
            }
            case "reverse" ->{
                var field=(BarrelBlockEntity)l.getBlockEntity(FAR);var home=(BarrelBlockEntity)l.getBlockEntity(HOME);
                check(done(p,"resonance/delivery")&&!done(p,"resonance/return_freight")&&data.getInt("trips")==1,"not at first-delivery checkpoint");
                check(field.countItem(Items.TORCH)==8&&home.countItem(Items.TORCH)==4,"first shipment no longer at expected stations");
                check(click(p,FAR,Items.REDSTONE,1,true)==0&&done(p,"resonance/return_freight"),"real reverse dispatch failed");
                check(field.countItem(Items.TORCH)==0&&home.countItem(Items.TORCH)==12&&data.getInt("trips")==2,"invalid reverse cargo or trips");
                return "eight original torches sent back; home now has twelve; optional personal return earned";
            }
            case "returnstate" ->{
                var completed=proof(p);check(completed.size()==8&&completed.contains("resonance/return_freight"),"return missing in FTB");
                check(book(p).contains("FREIGHT RECEIPT")&&book(p).contains("Successful dispatches: 2"),"second receipt missing");
                return "eight player advancements and FTB tasks/quests agree; journal receipt now records two dispatches";
            }
            case "release" ->{
                for(var pos:List.of(HOME,FAR)){ticket(p,pos,"unload");ticket(p,pos,"unclaim");}
                return "QA station claims and tickets released; isolated test fixtures retained";
            }
            case "state" -> {return "FTB/vanilla="+proof(p)+" field journal length="+book(p).length();}
            default -> throw new IllegalArgumentException("phase must be fresh/setup/fire/age/press/tune/freight/receipt/reverse/returnstate/release/state");
        }
    }
}
