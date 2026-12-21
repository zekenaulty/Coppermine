package dev.zythis.coppermine;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.nio.file.Files;
import java.util.List;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

/** Supplied QA fixtures and readback only; route and side changes require native menu input. */
@EventBusSubscriber(modid="coppermine")
public final class RefineryLinesPlayReview {
    private static final BlockPos PLANT=new BlockPos(60,201,1),TABLE=PLANT.east(4);
    private static final String READY="RefineryLinesReviewReady";
    private RefineryLinesPlayReview() {}

    @SubscribeEvent static void register(net.neoforged.neoforge.event.RegisterCommandsEvent event){
        var command=Commands.literal("refinery_lines_review").requires(source->source.hasPermission(2));
        command.then(Commands.literal("setup").executes(c->setup(review(c.getSource().getPlayerOrException()))));
        for(String view:List.of("plant","workbench","table"))
            command.then(Commands.literal(view).executes(c->open(review(c.getSource().getPlayerOrException()),view)));
        command.then(Commands.literal("state").then(Commands.argument("nonce",StringArgumentType.word())
            .executes(c->state(review(c.getSource().getPlayerOrException()),StringArgumentType.getString(c,"nonce")))));
        event.getDispatcher().register(command);
    }
    private static ServerPlayer review(ServerPlayer player) throws CommandSyntaxException {
        require(Boolean.getBoolean("copperline.omniReview")&&player.server.isSingleplayer()
            &&!player.server.isDedicatedServer()&&player.server.isSingleplayerOwner(player.getGameProfile())
            &&OmniToolPlayReview.WORLD_NAME.equals(player.server.getWorldData().getLevelName())
            &&OmniToolPlayReview.WORLD_NAME.equals(player.server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString())
            &&player.level().dimension()==Level.OVERWORLD,
            "Use the owning player of the exact Omni Tool Review save and Overworld with copperline.omniReview=true.");
        return player;
    }
    private static int setup(ServerPlayer player) throws CommandSyntaxException {
        player.getPersistentData().putBoolean(READY,false);player.closeContainer();player.getInventory().clearContent();
        if(ModList.get().isLoaded("curios")) {
            var inventory=top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElse(null);
            var handler=inventory==null?null:inventory.getStacksHandler("belt").orElse(null);
            if(handler!=null){var slots=handler.getStacks();for(int i=0;i<slots.getSlots();i++)slots.setStackInSlot(i,ItemStack.EMPTY);}
        }
        var level=player.serverLevel();
        for(var at:BlockPos.betweenClosed(PLANT.offset(-2,-1,-3),TABLE.offset(2,-1,3)))level.setBlockAndUpdate(at,Blocks.SMOOTH_STONE.defaultBlockState());
        for(var at:BlockPos.betweenClosed(PLANT.offset(-2,0,-3),TABLE.offset(2,4,3)))level.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(PLANT,AdvancedWorksContent.REFINERY.get().defaultBlockState());
        level.setBlockAndUpdate(TABLE,ProjectTableContent.BLOCK.get().defaultBlockState());
        var plant=(AdvancedRefineryEntity)level.getBlockEntity(PLANT);
        var table=(ProjectTableEntity)level.getBlockEntity(TABLE);
        require(plant!=null&&table!=null,"Could not place the QA workstations.");
        plant.water.fill(new FluidStack(Fluids.WATER,1000),FluidAction.EXECUTE);
        plant.lava.fill(new FluidStack(Fluids.LAVA,1000),FluidAction.EXECUTE);
        level.setBlockAndUpdate(PLANT.below(),SolarThermalContent.HEARTH.get().defaultBlockState());
        var hearth=(SolarHearthEntity)level.getBlockEntity(PLANT.below());require(hearth!=null,"Could not place the QA heat source.");
        hearth.setStoredJoules(hearth.capacity());
        RollCrusherGameTests.motor(level,PLANT.west(),Direction.EAST,32);
        plant.deepslateEnabled=false;
        for(int i=0;i<RefineryMesh.SLOTS;i++)require(plant.meshes.insertItem(i,RefineryMesh.forSlot(i).sample(),false).isEmpty(),"Could not fit a QA mesh.");
        for(var stack:List.of(new ItemStack(Items.GUNPOWDER,7),new ItemStack(Items.CLAY_BALL,12),new ItemStack(Items.IRON_INGOT,16)))
            require(plant.table().depositDrawer(-1,stack,false).isEmpty(),"Could not supply the refinery drawer.");
        require(table.depositDrawer(-1,new ItemStack(Items.IRON_INGOT,16),false).isEmpty(),"Could not supply the ordinary table.");
        player.getInventory().setItem(9,new ItemStack(Items.STICK,7));player.getInventory().selected=0;
        player.setGameMode(GameType.SURVIVAL);player.setShiftKeyDown(false);
        player.teleportTo(level,PLANT.getX()+.5,201,-1,0,15);
        player.getInventory().setChanged();player.inventoryMenu.broadcastChanges();
        player.getPersistentData().putBoolean(READY,true);
        player.sendSystemMessage(Component.literal("REFINERY LINES REVIEW: supplied a 32 RPM refinery, water/lava, charged hearth, four meshes, finished drawer goods, ordinary table and seven cursor-test sticks. No route or side setting was changed."));
        return 1;
    }
    private static int open(ServerPlayer player,String view) throws CommandSyntaxException {
        require(player.getPersistentData().getBoolean(READY),"Run refinery_lines_review setup first.");player.closeContainer();
        var at=view.equals("table")?TABLE:PLANT;
        player.teleportTo(player.serverLevel(),at.getX()+.5,201,-1,0,15);
        var block=player.serverLevel().getBlockEntity(at);
        if(view.equals("table")){
            require(block instanceof ProjectTableEntity,"The ordinary QA table is missing.");player.openMenu((ProjectTableEntity)block,at);
        }else{
            require(block instanceof AdvancedRefineryEntity,"The QA refinery is missing.");var plant=(AdvancedRefineryEntity)block;
            if(view.equals("plant"))AdvancedWorksContent.openPlant(player,plant);else player.openMenu(plant.table(),at);
        }
        return 1;
    }
    private static int state(ServerPlayer player,String nonce) throws CommandSyntaxException {
        require(nonce.matches("[a-zA-Z0-9_-]{1,48}"),"Use a short receipt name.");
        var result=new JsonObject();var level=player.serverLevel();
        result.addProperty("world",player.server.getWorldData().getLevelName());result.addProperty("serverTick",player.server.getTickCount());
        result.addProperty("fixtureReady",player.getPersistentData().getBoolean(READY)
            &&level.getBlockEntity(PLANT) instanceof AdvancedRefineryEntity&&level.getBlockEntity(TABLE) instanceof ProjectTableEntity);
        result.addProperty("fixture","Supplied 32 RPM, fluids, charged hearth, meshes and stock; not Survival acquisition. Menu actions require native input.");
        result.addProperty("menu",player.containerMenu.getClass().getSimpleName());result.add("cursor",stack(player.containerMenu.getCarried()));
        if(level.getBlockEntity(PLANT) instanceof AdvancedRefineryEntity plant){
            var data=new JsonObject();data.addProperty("route",plant.cobbleRoute().key());data.addProperty("rpm",plant.operatingRpm());
            data.addProperty("heat",plant.workshopHeat().name());data.addProperty("water",plant.water.getFluidAmount());data.addProperty("lava",plant.lava.getFluidAmount());
            data.addProperty("refining",plant.refiningEnabled);data.addProperty("sourceCharges",plant.sourceCharges());
            var saved=new CompoundTag();plant.writeModule(saved,player.registryAccess());data.addProperty("serializedRoute",saved.getString("CobbleRoute"));
            data.add("faces",faces(plant.table()));data.add("drawer",drawer(plant.table()));
            result.add("plant",data);
        }
        if(level.getBlockEntity(TABLE) instanceof ProjectTableEntity table){
            var data=new JsonObject();data.addProperty("supportsProducts",table.supportsProducts());data.add("faces",faces(table));result.add("ordinaryTable",data);
        }
        try{Files.writeString(player.server.getWorldPath(LevelResource.ROOT).resolve("refinery-lines-review-"+nonce+".json"),new GsonBuilder().setPrettyPrinting().create().toJson(result));}
        catch(java.io.IOException error){throw new SimpleCommandExceptionType(Component.literal(error.getMessage())).create();}
        return 1;
    }
    private static JsonObject faces(ProjectTableEntity table){
        var result=new JsonObject();for(var face:MachineItemSides.Face.values())result.addProperty(face.key(),table.sideMode(face).key());return result;
    }
    private static JsonArray drawer(ProjectTableEntity table){
        var result=new JsonArray();for(int i=0;i<table.drawerSlots();i++){
            int slot=ProjectTableEntity.GRID+i;var sample=table.drawerPreview(slot);if(sample.isEmpty())continue;
            var entry=stack(sample);entry.addProperty("count",table.drawerCount(slot));result.add(entry);
        }return result;
    }
    private static JsonObject stack(ItemStack stack){var out=new JsonObject();out.addProperty("item",BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());out.addProperty("count",stack.getCount());return out;}
    private static void require(boolean condition,String message) throws CommandSyntaxException {if(!condition)throw new SimpleCommandExceptionType(Component.literal(message)).create();}
}
