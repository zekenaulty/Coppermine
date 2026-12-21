package dev.zythis.coppermine;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import dev.architectury.networking.NetworkManager;
import dev.ftb.mods.ftbquests.net.SyncTeamDataMessage;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.util.ProgressChange;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.List;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;

/** Disposable-world fixtures and readback only. Purchases and chest acquisition require native input. */
@EventBusSubscriber(modid="coppermine")
public final class MaterialsShopPlayReview {
    private static final BlockPos CHEST=new BlockPos(40,201,1);
    private static final String READY="MaterialsShopReviewReady";
    private MaterialsShopPlayReview() {}

    @SubscribeEvent static void register(net.neoforged.neoforge.event.RegisterCommandsEvent event){
        var command=Commands.literal("materials_review").requires(source->source.hasPermission(2));
        command.then(Commands.literal("setup").executes(c->setup(review(c.getSource().getPlayerOrException()))));
        command.then(Commands.literal("chest").executes(c->openChest(review(c.getSource().getPlayerOrException()))));
        command.then(Commands.literal("preview").executes(c->preview(review(c.getSource().getPlayerOrException()))));
        command.then(Commands.literal("state").then(Commands.argument("nonce",StringArgumentType.word())
            .executes(c->state(review(c.getSource().getPlayerOrException()),StringArgumentType.getString(c,"nonce")))));
        event.getDispatcher().register(command);
    }

    private static ServerPlayer review(ServerPlayer player) throws CommandSyntaxException {
        require(Boolean.getBoolean("copperline.omniReview")&&player.server.isSingleplayer()
            &&!player.server.isDedicatedServer()&&player.server.isSingleplayerOwner(player.getGameProfile())
            &&OmniToolPlayReview.WORLD_NAME.equals(player.server.getWorldData().getLevelName())
            &&player.level().dimension()==Level.OVERWORLD,
            "Use the owning player of the exact Omni Tool Review Overworld with copperline.omniReview=true.");
        return player;
    }

    static List<MiningShop.Offer> offers(){return MiningShop.STOCK.stream().filter(o->o.shelf()==MiningShop.Shelf.MATERIALS).toList();}
    static long stable(String key){
        try{return ByteBuffer.wrap(MessageDigest.getInstance("SHA-256").digest(("mycraft.quest.v1/"+key).getBytes(StandardCharsets.UTF_8))).getLong()&Long.MAX_VALUE;}
        catch(java.security.NoSuchAlgorithmException error){throw new AssertionError(error);}
    }

    private static int setup(ServerPlayer player) throws CommandSyntaxException {
        player.getPersistentData().putBoolean(READY,false);player.closeContainer();player.getInventory().clearContent();
        if(ModList.get().isLoaded("curios")) {
            var inventory=top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElse(null);
            var handler=inventory==null?null:inventory.getStacksHandler("belt").orElse(null);
            if(handler!=null){var slots=handler.getStacks();for(int i=0;i<slots.getSlots();i++)slots.setStackInSlot(i,ItemStack.EMPTY);}
        }
        var file=ServerQuestFile.INSTANCE;require(file!=null,"The generated quest book is not loaded.");
        var team=file.getTeamData(player).orElseThrow();
        for(var offer:offers()){
            if(!offer.unlock().isEmpty()){
                revoke(player,ShopDiscovery.fact(offer.itemId()));revoke(player,MiningShop.stockFact(offer));
            }
            var quest=file.getQuest(stable("quest/supply_shelf.offer."+offer.id()));
            require(quest!=null,"The generated materials card is missing: "+offer.id());
            quest.forceProgressRaw(team,new ProgressChange(quest,player.getUUID()).setReset(true));
        }
        team.clearCachedProgress();team.markDirty();
        var open=player.server.getAdvancements().get(Copperline.id("shop/open"));
        require(open!=null,"The shelf opening advancement is missing.");
        for(var criterion:open.value().criteria().keySet())player.getAdvancements().award(open,criterion);
        NetworkManager.sendToPlayer(player,new SyncTeamDataMessage(team));
        player.setExperienceLevels(0);player.setExperiencePoints(0);player.totalExperience=0;player.giveExperiencePoints(256);
        var level=player.serverLevel();
        for(var at:BlockPos.betweenClosed(CHEST.offset(-2,-1,-3),CHEST.offset(2,-1,2)))level.setBlockAndUpdate(at,Blocks.SMOOTH_STONE.defaultBlockState());
        for(var at:BlockPos.betweenClosed(CHEST.offset(-2,0,-3),CHEST.offset(2,3,2)))level.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(CHEST,Blocks.CHEST.defaultBlockState());
        var chest=(ChestBlockEntity)level.getBlockEntity(CHEST);require(chest!=null,"Could not place the QA chest.");
        chest.setItem(0,new ItemStack(offers().stream().filter(o->o.id().equals("bronze_ingot")).findFirst().orElseThrow().item()));
        player.teleportTo(level,CHEST.getX()+.5,201,-1,0,15);
        player.getInventory().setChanged();player.inventoryMenu.broadcastChanges();
        player.getPersistentData().putString("MaterialsShopReviewStage","baseline: empty inventory, reset materials facts, 256 supplied XP, one bronze in chest");
        player.getPersistentData().putBoolean(READY,true);
        player.sendSystemMessage(Component.literal("MATERIALS REVIEW: supplied 256 XP and one bronze ingot in the QA chest; materials progress reset. No purchase or discovery was granted."));
        return 1;
    }

    private static void revoke(ServerPlayer player,String fact) throws CommandSyntaxException {
        var advancement=player.server.getAdvancements().get(Copperline.id(fact));require(advancement!=null,"Missing material fact: "+fact);
        for(var criterion:advancement.value().criteria().keySet())player.getAdvancements().revoke(advancement,criterion);
    }
    private static int openChest(ServerPlayer player) throws CommandSyntaxException {
        require(player.getPersistentData().getBoolean(READY),"Complete materials_review setup first.");player.closeContainer();
        var block=player.serverLevel().getBlockEntity(CHEST);require(block instanceof ChestBlockEntity,"The QA chest is missing.");
        player.openMenu((ChestBlockEntity)block);return 1;
    }
    private static int preview(ServerPlayer player) throws CommandSyntaxException {
        require(player.getPersistentData().getBoolean(READY),"Complete materials_review setup first.");player.closeContainer();
        for(var offer:offers())require(player.getInventory().add(new ItemStack(offer.item())),"Make room for the supplied model-preview items.");
        player.getInventory().setChanged();player.inventoryMenu.broadcastChanges();
        player.getPersistentData().putString("MaterialsShopReviewStage","model preview: one of every material supplied through inventory; not purchase evidence");
        player.sendSystemMessage(Component.literal("MATERIALS REVIEW: supplied one of every material for the full-shelf model preview. No Buy action was performed."));return 1;
    }

    private static int state(ServerPlayer player,String nonce) throws CommandSyntaxException {
        require(nonce.matches("[a-zA-Z0-9_-]{1,48}"),"Use a short receipt name.");
        var out=new JsonObject();out.addProperty("fixtureReady",player.getPersistentData().getBoolean(READY));
        out.addProperty("world",player.server.getWorldData().getLevelName());out.addProperty("fixture",player.getPersistentData().getString("MaterialsShopReviewStage"));
        out.addProperty("xpPoints",MiningShop.points(player));out.addProperty("xpLevel",player.experienceLevel);
        out.addProperty("menu",player.containerMenu.getClass().getSimpleName());out.addProperty("equippedBelt",!BeltContent.equipped(player).isEmpty());
        out.add("cursor",stack(player.containerMenu.getCarried()));
        var inventory=new JsonArray();for(int i=0;i<player.getInventory().getContainerSize();i++)if(!player.getInventory().getItem(i).isEmpty()){
            var entry=stack(player.getInventory().getItem(i));entry.addProperty("slot",i);inventory.add(entry);
        }out.add("inventory",inventory);
        if(player.serverLevel().getBlockEntity(CHEST) instanceof ChestBlockEntity chest)out.add("chestSlot0",stack(chest.getItem(0)));
        var stock=new JsonObject();var file=ServerQuestFile.INSTANCE;var team=file.getTeamData(player).orElseThrow();
        for(var offer:offers()){
            var item=new JsonObject();item.addProperty("item",offer.itemId().toString());item.addProperty("xp",offer.cost());item.addProperty("unlocked",offer.unlocked(player));
            if(!offer.unlock().isEmpty()){
                item.addProperty("discovered",ShopDiscovery.known(player,offer.itemId()));item.addProperty("stockFact",Copperline.has(player,MiningShop.stockFact(offer)));
            }
            var quest=file.getQuest(stable("quest/supply_shelf.offer."+offer.id()));
            if(quest!=null){item.addProperty("bookVisible",quest.isVisible(team));item.addProperty("bookComplete",team.isCompleted(quest));}
            stock.add(offer.id(),item);
        }out.add("offers",stock);
        try{Files.writeString(player.server.getWorldPath(LevelResource.ROOT).resolve("materials-review-"+nonce+".json"),new GsonBuilder().setPrettyPrinting().create().toJson(out));}
        catch(java.io.IOException error){throw new SimpleCommandExceptionType(Component.literal(error.getMessage())).create();}
        return 1;
    }
    private static JsonObject stack(ItemStack stack){var out=new JsonObject();out.addProperty("item",BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());out.addProperty("count",stack.getCount());return out;}
    private static void require(boolean condition,String message) throws CommandSyntaxException {if(!condition)throw new SimpleCommandExceptionType(Component.literal(message)).create();}
}
