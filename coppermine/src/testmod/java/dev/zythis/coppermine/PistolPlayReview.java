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
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;

/** Supplied QA scene only. Loading, release, firing and inventory selection require native input. */
@EventBusSubscriber(modid="coppermine")
public final class PistolPlayReview {
    public static final String WORLD_NAME="Flintlock Pistol Review";
    private static final BlockPos ORIGIN=new BlockPos(90,201,0),TABLE=ORIGIN.offset(4,0,-3);
    private static final String TAG="CopperlinePistolReview",READY="PistolReviewReady";
    private PistolPlayReview() {}

    @SubscribeEvent static void register(net.neoforged.neoforge.event.RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("pistol_review").requires(source->source.hasPermission(2))
            .then(Commands.literal("setup").executes(c->setup(review(c.getSource().getPlayerOrException()))))
            .then(Commands.literal("table").executes(c->table(review(c.getSource().getPlayerOrException()))))
            .then(Commands.literal("state").then(Commands.argument("nonce",StringArgumentType.word())
                .executes(c->state(review(c.getSource().getPlayerOrException()),StringArgumentType.getString(c,"nonce"))))));
    }

    static ServerPlayer review(ServerPlayer player) throws CommandSyntaxException {
        require(Boolean.getBoolean("copperline.pistolReview")&&player.server.isSingleplayer()
            &&!player.server.isDedicatedServer()&&player.server.isSingleplayerOwner(player.getGameProfile())
            &&WORLD_NAME.equals(player.server.getWorldData().getLevelName())
            &&WORLD_NAME.equals(player.server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString())
            &&player.level().dimension()==Level.OVERWORLD,
            "Use the owning player of the exact Flintlock Pistol Review save and Overworld with copperline.pistolReview=true.");
        return player;
    }

    private static int setup(ServerPlayer player) throws CommandSyntaxException {
        player.closeContainer();player.getInventory().clearContent();player.getPersistentData().putBoolean(READY,false);
        if(ModList.get().isLoaded("curios")) {
            var inventory=top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElse(null);
            var handler=inventory==null?null:inventory.getStacksHandler("belt").orElse(null);
            if(handler!=null){var slots=handler.getStacks();for(int i=0;i<slots.getSlots();i++)slots.setStackInSlot(i,ItemStack.EMPTY);}
        }
        var level=player.serverLevel();
        for(var entity:level.getEntitiesOfClass(Entity.class,bounds(),e->e.getTags().contains(TAG)))entity.discard();
        for(var at:BlockPos.betweenClosed(ORIGIN.offset(-6,-1,-6),ORIGIN.offset(6,-1,9)))level.setBlockAndUpdate(at,Blocks.SMOOTH_STONE.defaultBlockState());
        for(var at:BlockPos.betweenClosed(ORIGIN.offset(-6,0,-6),ORIGIN.offset(6,4,9)))level.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
        for(var at:BlockPos.betweenClosed(ORIGIN.offset(-5,0,8),ORIGIN.offset(5,3,8)))level.setBlockAndUpdate(at,Blocks.SMOOTH_STONE.defaultBlockState());
        level.setBlockAndUpdate(TABLE,ProjectTableContent.BLOCK.get().defaultBlockState());

        var base=new ItemStack(FlintlockContent.PISTOL.get());PistolProgression.identify(base);PistolProgression.refresh(base);
        base.set(DataComponents.CUSTOM_NAME,Component.literal("QA - Copper flintlock"));
        var full=developed();full.set(DataComponents.CUSTOM_NAME,Component.literal("QA - Developed clockwork flintlock"));
        var worn=developed();worn.setDamageValue(worn.getMaxDamage()-1);
        worn.set(DataComponents.CUSTOM_NAME,Component.literal("QA - Worn flintlock"));
        player.getInventory().setItem(0,base);player.getInventory().setItem(1,full);player.getInventory().setItem(2,worn);
        player.getInventory().setItem(9,new ItemStack(Items.COPPER_INGOT,32));
        player.getInventory().setItem(10,new ItemStack(FlintlockContent.BARREL.get()));
        player.getInventory().setItem(11,new ItemStack(FlintlockContent.ACTION.get()));
        player.getInventory().setItem(12,new ItemStack(FlintlockContent.SIGHT.get()));
        player.getInventory().setItem(13,new ItemStack(ToolmakingContent.MODULE.get()));
        var belt=new ItemStack(BeltContent.BELT.get());var data=new CompoundTag();
        data.putInt("Pages",1);data.putInt("Depth",0);data.putUUID("BeltId",java.util.UUID.randomUUID());
        var stock=BeltContent.storage(data,player.registryAccess());
        require(BeltContent.insert(stock,new ItemStack(FlintlockContent.CARTRIDGE.get(),64)).isEmpty(),"Supplied cartridges did not fit in the belt.");
        BeltContent.saveStorage(belt,data,stock,player.registryAccess());
        if(ModList.get().isLoaded("curios")) {
            var inventory=top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElse(null);
            require(inventory!=null,"The review player has no Curios inventory.");
            var handler=inventory.getStacksHandler("belt").orElse(null);
            require(handler!=null&&handler.getStacks().getSlots()>0,"The review player has no Curios belt slot.");
            handler.getStacks().setStackInSlot(0,belt);
        } else player.setItemSlot(EquipmentSlot.OFFHAND,belt);
        require(BeltContent.equipped(player)==belt,"The supplied belt is not the actual equipped belt.");
        for(int index=0;index<2;index++) {
            var frame=new ItemFrame(level,ORIGIN.offset(index==0?-3:3,1,7),Direction.NORTH);
            frame.addTag(TAG);frame.setInvulnerable(true);frame.setItem((index==0?base:full).copy(),false);
            require(level.addFreshEntity(frame),"Could not add a review frame.");
        }

        // One stationary, durable hostile target lets the native shot be observed.
        // Natural spawns are disabled in this exact disposable review world.
        player.server.setDifficulty(Difficulty.NORMAL,true);
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,player.server);
        var target=EntityType.HUSK.create(level);require(target!=null,"Could not make the review target.");
        target.addTag(TAG);target.setNoAi(true);target.setPersistenceRequired();
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(80);target.setHealth(80);
        target.moveTo(ORIGIN.getX()+.5,201,6.5,180,0);require(level.addFreshEntity(target),"Could not place the review target.");

        player.setGameMode(GameType.SURVIVAL);player.setShiftKeyDown(false);player.getInventory().selected=0;
        player.experienceLevel=0;player.experienceProgress=0;player.totalExperience=0;player.giveExperiencePoints(139);
        player.teleportTo(level,ORIGIN.getX()+.5,201,-4.5,0,4);
        player.getInventory().setChanged();player.inventoryMenu.broadcastChanges();player.getPersistentData().putBoolean(READY,true);
        player.sendSystemMessage(Component.literal("PISTOL REVIEW: supplied three QA pistols, fittings, copper, 139 player XP points and exactly 64 cartridges in the equipped Work Belt; no loose inventory ammunition. Survival is active. The stationary Husk and developed gun are supplied fixtures, not earned progression. Hold use, release to seat, then click to fire."));
        return 1;
    }

    private static ItemStack developed() {
        var stack=new ItemStack(FlintlockContent.PISTOL.get());PistolProgression.identify(stack);
        var progress=PistolProgression.data(stack);progress.putLong("Practice",PistolProgression.threshold(PistolProgression.MAX_RANK));
        progress.putInt("CopperInvestments",PistolProgression.MAX_INVESTMENTS);var fittings=new CompoundTag();
        for(var fitting:PistolProgression.Fitting.values())fittings.putBoolean(fitting.key(),true);
        progress.put("Fittings",fittings);CustomData.update(DataComponents.CUSTOM_DATA,stack,tag->tag.put("FlintlockProgress",progress));
        PistolProgression.refresh(stack);return stack;
    }

    private static int table(ServerPlayer player) throws CommandSyntaxException {
        require(player.getPersistentData().getBoolean(READY),"Run pistol_review setup first.");player.closeContainer();
        player.teleportTo(player.serverLevel(),TABLE.getX()+.5,201,TABLE.getZ()-1.6,0,20);
        require(player.serverLevel().getBlockEntity(TABLE) instanceof ProjectTableEntity,"The review table is missing.");
        player.openMenu((ProjectTableEntity)player.serverLevel().getBlockEntity(TABLE),TABLE);return 1;
    }

    private static int state(ServerPlayer player,String nonce) throws CommandSyntaxException {
        require(nonce.matches("[a-zA-Z0-9_-]{1,48}"),"Use a short receipt name.");
        try{Files.writeString(player.server.getWorldPath(LevelResource.ROOT).resolve("pistol-review-"+nonce+".json"),
            new GsonBuilder().setPrettyPrinting().create().toJson(serverState(player)));}
        catch(java.io.IOException error){throw new SimpleCommandExceptionType(Component.literal(error.toString())).create();}
        return 1;
    }

    static JsonObject stack(ItemStack stack) {
        var result=new JsonObject();result.addProperty("item",BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        result.addProperty("count",stack.getCount());result.addProperty("name",stack.getHoverName().getString());
        if(FlintlockPistol.is(stack)) {
            result.addProperty("identity",String.valueOf(PistolProgression.id(stack)));result.addProperty("loaded",FlintlockPistol.loaded(stack));
            result.addProperty("rank",PistolProgression.rank(stack));result.addProperty("practice",PistolProgression.experience(stack));
            result.addProperty("damage",stack.getDamageValue());result.addProperty("maxDamage",stack.getMaxDamage());
            result.addProperty("reloadTicks",FlintlockPistol.reloadTicks(stack));result.addProperty("lastFiredAt",FlintlockPistol.lastFiredAt(stack));
            var fittings=new JsonObject();for(var fitting:PistolProgression.Fitting.values())fittings.addProperty(fitting.key(),PistolProgression.fitting(stack,fitting));
            result.add("fittings",fittings);
        }
        return result;
    }

    static JsonObject serverState(ServerPlayer player) {
        var result=new JsonObject();result.addProperty("world",player.server.getWorldData().getLevelName());
        result.addProperty("fixtureReady",player.getPersistentData().getBoolean(READY));
        result.addProperty("fixture","Supplied pistols, developed fittings, 64 belt cartridges, XP and a stationary Husk. Native input must load and fire; this is not Survival acquisition.");
        result.addProperty("gameMode",player.gameMode.getGameModeForPlayer().getName());result.addProperty("gameTime",player.level().getGameTime());
        result.addProperty("usingItem",player.isUsingItem());result.addProperty("useTicks",player.getTicksUsingItem());
        result.addProperty("xpLevel",player.experienceLevel);result.addProperty("xpProgress",player.experienceProgress);result.addProperty("xpTotalCounter",player.totalExperience);
        result.addProperty("marksmanshipMarks",MarksmanshipSkill.marks(player));
        result.addProperty("marksmanshipRank",MarksmanshipSkill.rank(player));
        result.add("mainHand",stack(player.getMainHandItem()));result.add("offHand",stack(player.getOffhandItem()));
        int inventoryAmmo=0;for(var item:player.getInventory().items)if(item.is(FlintlockContent.CARTRIDGE.get()))inventoryAmmo+=item.getCount();
        result.addProperty("inventoryCartridges",inventoryAmmo);
        var belt=BeltContent.equipped(player);
        result.addProperty("beltCartridges",belt.isEmpty()?0:BeltContent.storage(BeltContent.read(belt),player.registryAccess()).typeCount(FlintlockContent.CARTRIDGE.get()));
        result.addProperty("beltLocation",belt.isEmpty()?"none":ModList.get().isLoaded("curios")
            &&EquipmentCurios.find(player,BeltContent.BELT.get())==belt?"curios:belt":"offhand");
        var targets=new JsonArray();for(var target:player.serverLevel().getEntitiesOfClass(Husk.class,bounds(),e->e.getTags().contains(TAG))) {
            var item=new JsonObject();item.addProperty("health",target.getHealth());item.addProperty("alive",target.isAlive());
            item.addProperty("x",target.getX());item.addProperty("y",target.getY());item.addProperty("z",target.getZ());targets.add(item);
        }
        result.add("targets",targets);return result;
    }

    private static AABB bounds(){return new AABB(Vec3.atLowerCornerOf(ORIGIN.offset(-7,-2,-7)),Vec3.atLowerCornerOf(ORIGIN.offset(8,6,11)));}
    private static void require(boolean value,String message) throws CommandSyntaxException {
        if(!value)throw new SimpleCommandExceptionType(Component.literal(message)).create();
    }
}
