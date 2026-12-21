package dev.zythis.coppermine;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.nio.file.Files;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/**
 * Supplied native-client fixtures only. The exact disposable world, owning player and explicit review
 * property are required. Commands never click a transfer control or place an item in its dock.
 * Use OmniEquipmentReviewCapture for unchanged framebuffer/native-input receipts.
 */
@EventBusSubscriber(modid="coppermine")
public final class TransferDockPlayReview {
    private static final BlockPos TABLE=new BlockPos(20,201,1), ADVANCED=TABLE.east(2),
        QUARRY=TABLE.east(4), ARTISAN=TABLE.east(6), COMPANION=TABLE.east(8);
    private static final String TAG="CopperlineTransferReviewCompanion";
    private TransferDockPlayReview() {}

    @SubscribeEvent static void register(net.neoforged.neoforge.event.RegisterCommandsEvent event) {
        var command=Commands.literal("transfer_review").requires(source->source.hasPermission(2));
        command.then(Commands.literal("setup").executes(c->setup(review(c.getSource().getPlayerOrException()))));
        for(String name:List.of("table","advanced","quarry","artisan","companion","belt"))
            command.then(Commands.literal(name).executes(c->open(review(c.getSource().getPlayerOrException()),name)));
        command.then(Commands.literal("state").then(Commands.argument("nonce",StringArgumentType.word())
            .executes(c->state(review(c.getSource().getPlayerOrException()),StringArgumentType.getString(c,"nonce")))));
        event.getDispatcher().register(command);
    }

    private static ServerPlayer review(ServerPlayer player) throws CommandSyntaxException {
        require(Boolean.getBoolean("copperline.omniReview")&&player.server.isSingleplayer()
            &&!player.server.isDedicatedServer()&&player.server.isSingleplayerOwner(player.getGameProfile())
            &&OmniToolPlayReview.WORLD_NAME.equals(player.server.getWorldData().getLevelName()),
            "Use the owning player of the exact Omni Tool Review world with copperline.omniReview=true.");
        require(player.level().dimension()==Level.OVERWORLD,"Use the review Overworld.");
        return player;
    }

    private static int setup(ServerPlayer player) throws CommandSyntaxException {
        player.getPersistentData().putBoolean("TransferReviewReady",false);
        player.closeContainer();
        var level=player.serverLevel();
        for(var at:BlockPos.betweenClosed(TABLE.offset(-2,-1,-4),COMPANION.offset(2,-1,3)))
            level.setBlockAndUpdate(at,Blocks.SMOOTH_STONE.defaultBlockState());
        for(var at:BlockPos.betweenClosed(TABLE.offset(-2,0,-4),COMPANION.offset(2,3,3)))
            level.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
        for(var old:level.getEntitiesOfClass(CompanionGolem.class,area(),entity->entity.getTags().contains(TAG)))old.discard();
        level.setBlockAndUpdate(TABLE,ProjectTableContent.BLOCK.get().defaultBlockState());
        level.setBlockAndUpdate(ADVANCED,AdvancedWorksContent.REFINERY.get().defaultBlockState());
        level.setBlockAndUpdate(QUARRY,RefinerContent.QUARRY_REFINERY.get().defaultBlockState());
        level.setBlockAndUpdate(ARTISAN,ArtisanGolemContent.BLOCK.get().defaultBlockState());
        var table=(ProjectTableEntity)level.getBlockEntity(TABLE);
        var advanced=(AdvancedRefineryEntity)level.getBlockEntity(ADVANCED);
        var artisan=(ArtisanGolemEntity)level.getBlockEntity(ARTISAN);
        require(table!=null&&advanced!=null&&artisan!=null,"Could not place review stores.");
        for(var store:List.of(table,advanced.table(),artisan.buffer()))
            require(store.depositDrawer(-1,new ItemStack(Items.IRON_INGOT,16),false).isEmpty(),"Could not seed host supplies.");
        artisan.commission(player);
        var companion=CompanionContent.TYPE.get().create(level);
        require(companion!=null,"Could not create review companion.");
        companion.moveTo(COMPANION,0,0);companion.deploy(player,new ItemStack(CompanionContent.COMPANION.get()));
        companion.addTag(TAG);companion.setNoAi(true);companion.setCustomName(Component.literal("QA transfer companion"));
        require(companion.workshop().fit(new ItemStack(ProjectTableContent.ITEM.get()),false)==1,"Could not fit review companion table.");
        companion.workshop().table().depositDrawer(-1,new ItemStack(Items.IRON_INGOT,16),false);
        companion.workshop().cargo.setStackInSlot(0,new ItemStack(Items.BREAD,8));
        require(level.addFreshEntity(companion),"Could not deploy review companion.");CompanionRecovery.deployed(level,companion);

        var belt=new ItemStack(BeltContent.BELT.get());
        var data=new CompoundTag();data.putInt("Pages",1);data.putUUID("BeltId",UUID.randomUUID());
        var stock=BeltContent.storage(data,player.registryAccess());BeltContent.insert(stock,new ItemStack(Items.IRON_INGOT,16));
        BeltContent.saveStorage(belt,data,stock,player.registryAccess());player.setItemInHand(InteractionHand.OFF_HAND,belt);

        var donor=new ProjectTableEntity(BlockPos.ZERO,ProjectTableContent.BLOCK.get().defaultBlockState());donor.setLevel(level);
        for(int i=0;i<4;i++)donor.depositDrawer(-1,new ItemStack(Items.COBBLESTONE,64),false);
        donor.depositDrawer(-1,new ItemStack(Items.COPPER_INGOT,17),false);
        var packed=new ItemStack(ProjectTableContent.ITEM.get());donor.saveToItem(packed,player.registryAccess());
        packed.set(DataComponents.CUSTOM_NAME,Component.literal("QA donor · 256 cobble + 17 copper"));
        var spare=new ItemStack(BeltContent.BELT.get());BeltContent.install(spare,new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        for(int slot=0;slot<36;slot++)player.getInventory().setItem(slot,ItemStack.EMPTY);
        player.getInventory().setItem(9,packed);player.getInventory().setItem(10,spare);
        player.getInventory().setItem(11,new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()));
        player.getInventory().setItem(12,new ItemStack(Items.STICK,7));
        player.getInventory().selected=0;player.getInventory().setChanged();player.inventoryMenu.broadcastChanges();
        player.teleportTo(level,TABLE.getX()+.5,201,-1,0,20);
        player.getPersistentData().putBoolean("TransferReviewReady",true);
        player.sendSystemMessage(Component.literal("TRANSFER REVIEW: supplied six host interfaces, an offhand storage belt, "
            +"a packed donor table (256 cobble + 17 copper), empty spare belt/refinery, and seven cursor-test sticks. "
            +"Player inventory was replaced. These are QA fixtures, not Survival acquisition. No dock action was performed."));
        return 1;
    }

    private static int open(ServerPlayer player,String name) throws CommandSyntaxException {
        require(player.getPersistentData().getBoolean("TransferReviewReady"),"Complete transfer_review setup first.");
        player.closeContainer();
        BlockPos at=switch(name){case "advanced"->ADVANCED;case "quarry"->QUARRY;case "artisan"->ARTISAN;case "companion"->COMPANION;default->TABLE;};
        player.teleportTo(player.serverLevel(),at.getX()+.5,201,-1,0,20);
        var block=player.serverLevel().getBlockEntity(at);
        switch(name){
            case "table"->{require(block instanceof ProjectTableEntity,"Run transfer_review setup.");player.openMenu((ProjectTableEntity)block,at);}
            case "advanced"->{require(block instanceof AdvancedRefineryEntity,"Run transfer_review setup.");AdvancedWorksContent.openPlant(player,(AdvancedRefineryEntity)block);}
            case "quarry"->{require(block instanceof QuarryRefineryEntity,"Run transfer_review setup.");player.openMenu(new SimpleMenuProvider((id,inv,user)->new QuarryOrderMenu(id,inv,(QuarryRefineryEntity)block),Component.literal("Quarry Refinery · Output order")),at);}
            case "artisan"->{require(block instanceof ArtisanGolemEntity,"Run transfer_review setup.");player.openMenu(new SimpleMenuProvider((id,inv,user)->new ArtisanGolemMenu(id,inv,(ArtisanGolemEntity)block),((ArtisanGolemEntity)block).getName()),at);}
            case "companion"->{var companions=player.serverLevel().getEntitiesOfClass(CompanionGolem.class,area(),entity->entity.getTags().contains(TAG));require(companions.size()==1,"Run transfer_review setup.");companions.getFirst().openControls(player);}
            case "belt"->{var belt=player.getOffhandItem();var data=BeltContent.read(belt);require(belt.is(BeltContent.BELT.get())&&data.hasUUID("BeltId"),"Run transfer_review setup.");player.openMenu(new SimpleMenuProvider((id,inv,user)->new BeltMenu(id,inv,data.getUUID("BeltId"),InteractionHand.OFF_HAND,null),Component.literal("Work Belt")),buf->{});}
            default->throw new IllegalArgumentException(name);
        }
        return 1;
    }

    private static int state(ServerPlayer player,String nonce) throws CommandSyntaxException {
        require(nonce.matches("[a-zA-Z0-9_-]{1,48}"),"Use a short receipt name.");
        var result=new JsonObject();result.addProperty("world",player.server.getWorldData().getLevelName());
        result.addProperty("fixtureReady",player.getPersistentData().getBoolean("TransferReviewReady"));
        result.addProperty("menu",player.containerMenu.getClass().getSimpleName());
        result.addProperty("fixture","Supplied QA stores and inventory; not Survival acquisition.");
        result.add("cursor",stack(player,player.containerMenu.getCarried()));
        if(player.containerMenu instanceof StorageTransferMenu storage){
            var dock=storage.transferDock();result.addProperty("available",dock.available());result.addProperty("exporting",dock.exporting());
            result.addProperty("canTransfer",dock.canTransfer());result.addProperty("status",dock.status().getString());
            result.addProperty("moved",dock.moved());result.add("dockItem",stack(player,dock.slot().getItem()));
        }
        var inventory=new JsonArray();
        for(int i=0;i<36;i++){var item=stack(player,player.getInventory().getItem(i));item.addProperty("slot",i);inventory.add(item);}
        result.add("inventory",inventory);result.add("offhand",stack(player,player.getOffhandItem()));
        var drops=new JsonArray();for(var drop:player.serverLevel().getEntitiesOfClass(ItemEntity.class,area()))drops.add(stack(player,drop.getItem()));result.add("worldDrops",drops);
        for(var at:List.of(TABLE,ADVANCED,ARTISAN)){
            var block=player.serverLevel().getBlockEntity(at);
            var table=block instanceof ProjectTableEntity pt?pt:block instanceof AdvancedRefineryEntity plant?plant.table():block instanceof ArtisanGolemEntity artisan?artisan.buffer():null;
            if(table!=null){var counts=new JsonObject();counts.addProperty("cobblestone",table.countItem(Items.COBBLESTONE));counts.addProperty("copper",table.countItem(Items.COPPER_INGOT));counts.addProperty("iron",table.countItem(Items.IRON_INGOT));result.add(at.equals(TABLE)?"table":at.equals(ADVANCED)?"advanced":"artisan",counts);}
        }
        if(player.serverLevel().getBlockEntity(QUARRY) instanceof QuarryRefineryEntity quarry){
            var items=new JsonArray();for(var item:quarry.transferStock())items.add(stack(player,item));result.add("quarryStock",items);
        }
        for(var companion:player.serverLevel().getEntitiesOfClass(CompanionGolem.class,area(),entity->entity.getTags().contains(TAG))){
            var items=new JsonArray();for(int i=0;i<companion.workshop().cargoSlots();i++)items.add(stack(player,companion.workshop().cargo.getStackInSlot(i)));
            result.add("companionCargo",items);
            var table=companion.workshop().table();
            if(table!=null){var counts=new JsonObject();counts.addProperty("cobblestone",table.countItem(Items.COBBLESTONE));counts.addProperty("copper",table.countItem(Items.COPPER_INGOT));counts.addProperty("iron",table.countItem(Items.IRON_INGOT));result.add("companionTable",counts);}
        }
        try{Files.writeString(player.server.getWorldPath(LevelResource.ROOT).resolve("transfer-review-"+nonce+".json"),new GsonBuilder().setPrettyPrinting().create().toJson(result));}
        catch(java.io.IOException error){throw new SimpleCommandExceptionType(Component.literal(error.getMessage())).create();}
        player.sendSystemMessage(Component.literal("TRANSFER REVIEW receipt: "+nonce));return 1;
    }

    private static JsonObject stack(ServerPlayer player,ItemStack stack){
        var out=new JsonObject();out.addProperty("item",BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());out.addProperty("count",stack.getCount());
        if(!stack.isEmpty())out.addProperty("data",stack.save(player.registryAccess()).toString());return out;
    }
    private static AABB area(){return AABB.encapsulatingFullBlocks(TABLE.offset(-3,-2,-5),COMPANION.offset(3,5,4));}
    private static void require(boolean condition,String message) throws CommandSyntaxException {
        if(!condition)throw new SimpleCommandExceptionType(Component.literal(message)).create();
    }
}
