package dev.zythis.coppermine;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/** Supplied earnings and readback only. Purchases, navigation and refunds require native UI input. */
@EventBusSubscriber(modid="coppermine")
public final class SkillTreePlayReview {
    static final String WORLD_NAME="Skill Tree Review", READY="SkillTreeReviewSeeded";
    private static final String GENERAL_READY="GeneralSkillReviewSeeded";
    private static final List<String> TRADES=List.of("Mining","Harvest","Building","Combat","Swordsmanship","Marksmanship");
    private SkillTreePlayReview() {}

    @SubscribeEvent static void register(net.neoforged.neoforge.event.RegisterCommandsEvent event) {
        if(!Boolean.getBoolean("copperline.skillTreeReview"))return;
        event.getDispatcher().register(Commands.literal("skill_tree_review").requires(source->source.hasPermission(2))
            .then(Commands.literal("setup").executes(c->setup(review(c.getSource().getPlayerOrException()))))
            .then(Commands.literal("general").executes(c->general(review(c.getSource().getPlayerOrException()))))
            .then(Commands.literal("workshop").executes(c->workshop(review(c.getSource().getPlayerOrException()))))
            .then(Commands.literal("state").then(Commands.argument("nonce",StringArgumentType.word())
                .executes(c->state(review(c.getSource().getPlayerOrException()),StringArgumentType.getString(c,"nonce"))))));
    }

    static ServerPlayer review(ServerPlayer player) throws CommandSyntaxException {
        require(Boolean.getBoolean("copperline.skillTreeReview")&&player.server.isSingleplayer()
            &&!player.server.isDedicatedServer()&&player.server.isSingleplayerOwner(player.getGameProfile())
            &&WORLD_NAME.equals(player.server.getWorldData().getLevelName())
            &&WORLD_NAME.equals(player.server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString())
            &&player.level().dimension()==Level.OVERWORLD,
            "Use the owning player of the exact Skill Tree Review save and Overworld with copperline.skillTreeReview=true.");
        return player;
    }

    private static int setup(ServerPlayer player) {
        var data=Copperline.data(player);
        if(data.getBoolean(READY)) {
            player.sendSystemMessage(Component.literal("SKILL TREE REVIEW: existing supplied earnings and purchases preserved; setup only seeds once."));
            return 1;
        }
        player.closeContainer();
        var level=player.serverLevel();
        for(var pos:BlockPos.betweenClosed(-3,200,-3,3,200,3))level.setBlockAndUpdate(pos,Blocks.SMOOTH_STONE.defaultBlockState());
        for(var pos:BlockPos.betweenClosed(-3,201,-3,3,204,3))level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
        player.server.setDifficulty(Difficulty.PEACEFUL,true);
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,player.server);
        player.setGameMode(GameType.SURVIVAL);player.setShiftKeyDown(false);
        player.teleportTo(level,.5,201,.5,0,15);
        for(var trade:TRADES)Copperline.child(data,trade).putLong("Marks",2000);
        var atlas=Copperline.child(data,"TravelAtlas");
        ExplorationSkill.visit(atlas,Level.OVERWORLD.location().toString(),0,0);
        atlas.putLong("Charted",400);
        data.putBoolean(READY,true);
        player.sendSystemMessage(Component.literal("SKILL TREE REVIEW: supplied 2,000 Marks per trade and 400 charted chunks once. "
            +"Survival is active; these are QA earnings, not natural acquisition. Open /coppermine skills and use the normal controls."));
        return 1;
    }

    /** Supply normal XP once in this exact disposable world; all purchases and toggles still require native UI. */
    private static int general(ServerPlayer player) {
        setup(player);
        var data=Copperline.data(player);
        if(data.getBoolean(GENERAL_READY)) {
            player.sendSystemMessage(Component.literal("GENERAL REVIEW: existing Minecraft XP and purchased abilities preserved; supplied XP is seeded once."));
            return 1;
        }
        player.closeContainer();player.setGameMode(GameType.SURVIVAL);
        player.giveExperiencePoints(4096);
        data.putBoolean(GENERAL_READY,true);
        player.sendSystemMessage(Component.literal("GENERAL REVIEW: supplied 4,096 Minecraft XP once. "
            +"Open Skills, select General, then use native Learn and Enable/Disable controls. The eight practice wallets are separate."));
        return 1;
    }

    /** Supplied late-game earnings and equipment in the disposable save; all new purchases use native input. */
    private static int workshop(ServerPlayer player) {
        var data=Copperline.data(player);
        if(data.getBoolean("EquippedMasteryReviewSeeded2"))return 1;
        setup(player);player.closeContainer();BeltWorkshop.forget(player);
        player.getInventory().clearContent();
        for(var slot:net.minecraft.world.entity.EquipmentSlot.values())player.setItemSlot(slot,net.minecraft.world.item.ItemStack.EMPTY);
        if(net.neoforged.fml.ModList.get().isLoaded("curios")) {
            var inventory=top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElse(null);
            if(inventory!=null)for(var handler:inventory.getCurios().values())
                for(int i=0;i<handler.getStacks().getSlots();i++)handler.getStacks().setStackInSlot(i,net.minecraft.world.item.ItemStack.EMPTY);
        }
        data.remove("SkillTrees");
        for(var trade:TRADES)Copperline.child(data,trade).putLong("Marks",700000);
        Copperline.child(data,"TravelAtlas").putLong("Charted",175000);
        for(var fact:List.of("assay/first_quartz_chips","assay/first_luminous_grit","assay/first_lapis_concentrate","shop/discovered/coppermine/tin_ingot")) {
            var advancement=player.server.getAdvancements().get(Copperline.id(fact));
            for(var criterion:advancement.value().criteria().keySet())player.getAdvancements().award(advancement,criterion);
        }
        // Leave village/garden undiscovered: the Harvest screen must explain the remaining flax gate.
        var belt=new net.minecraft.world.item.ItemStack(BeltContent.BELT.get());BeltContent.identify(belt);
        belt.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,Component.literal("Equipped workshop review"));
        BeltContent.install(belt,new net.minecraft.world.item.ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        var beltData=BeltContent.read(belt);var stock=BeltContent.storage(beltData,player.registryAccess());
        BeltContent.insert(stock,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT,37));
        BeltContent.insert(stock,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND,3));
        BeltContent.saveStorage(belt,beltData,stock,player.registryAccess());
        BeltWorkshopGameTests.socket(belt);
        BeltWorkshop.fit(belt,new net.minecraft.world.item.ItemStack(ProjectTableContent.ITEM.get()),player);
        top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("belt")
            .orElseThrow().getStacks().setStackInSlot(0,belt);
        player.getInventory().setItem(0,new net.minecraft.world.item.ItemStack(ToolmakingContent.OMNI_TOOL.get()));
        player.getInventory().setItem(1,new net.minecraft.world.item.ItemStack(ToolmakingContent.MODULE.get()));
        player.getInventory().setItem(2,new net.minecraft.world.item.ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()));
        player.getInventory().setItem(3,new net.minecraft.world.item.ItemStack(ProjectTableContent.BARREL_DRAWER.get(),2));
        player.getInventory().setItem(4,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COPPER_INGOT,64));
        var placed=new net.minecraft.world.item.ItemStack(ToolmakingContent.OMNI_TOOL.get());placed.setDamageValue(200);
        player.getInventory().setItem(5,placed);
        player.getInventory().setItem(6,new net.minecraft.world.item.ItemStack(EquipmentContent.LINING.get(),2));
        player.getInventory().setItem(7,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
        player.getInventory().setItem(8,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BOOK));
        var helmet=new net.minecraft.world.item.ItemStack(EquipmentContent.HELMET.get());helmet.setDamageValue(180);
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD,helmet);
        player.getInventory().selected=0;player.teleportTo(player.serverLevel(),.5,201,.5,0,15);
        player.serverLevel().setBlockAndUpdate(new BlockPos(0,201,2),ProjectTableContent.BLOCK.get().defaultBlockState());
        player.inventoryMenu.broadcastChanges();data.putBoolean("EquippedMasteryReviewSeeded2",true);
        player.sendSystemMessage(Component.literal("WORKSHOP REVIEW: supplied equipment and 700,000 skill XP; purchases and upgrades require native controls."));
        return 1;
    }

    private static int state(ServerPlayer player,String nonce) throws CommandSyntaxException {
        require(nonce.matches("[a-zA-Z0-9_-]{1,40}"),"Use a short receipt name.");
        try {
            Files.writeString(player.server.getWorldPath(LevelResource.ROOT).resolve("skill-tree-review-"+nonce+".json"),
                new GsonBuilder().setPrettyPrinting().create().toJson(serverState(player)));
        } catch(IOException error){throw new SimpleCommandExceptionType(Component.literal(error.toString())).create();}
        return 1;
    }

    static JsonObject serverState(ServerPlayer player) {
        var result=new JsonObject();
        result.addProperty("world",player.server.getWorldData().getLevelName());
        result.addProperty("fixtureReady",Copperline.data(player).getBoolean(READY));
        result.addProperty("generalFixtureReady",Copperline.data(player).getBoolean(GENERAL_READY));
        result.addProperty("fixture","Supplied earnings once; native input must open the ordinary skill menu, purchase, navigate and refund.");
        result.addProperty("serverTick",player.server.getTickCount());
        result.addProperty("gameMode",player.gameMode.getGameModeForPlayer().getName());
        result.addProperty("menu",player.containerMenu.getClass().getSimpleName());
        result.addProperty("minecraftXp",MiningShop.points(player));
        result.add("nativeXp",nativeXp(player));
        result.add("inventory",inventoryState(player));
        if(player.containerMenu instanceof ToolmakingMenu menu) {
            var bench=new JsonObject();bench.addProperty("source",menu.selectedTarget().name());
            bench.addProperty("status",menu.status());bench.addProperty("detail",menu.detail());
            bench.addProperty("materialCost",menu.materialCost());bench.addProperty("canApply",menu.canApply());
            bench.addProperty("quoteRevision",menu.quoteRevision());
            bench.add("workpiece",stackState(menu.workpiece()));bench.add("preview",stackState(menu.preview()));
            bench.add("material",stackState(menu.getSlot(ToolmakingMenu.MATERIAL).getItem()));result.add("equipmentBench",bench);
        }
        var drops=new com.google.gson.JsonArray();
        for(var item:player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,player.getBoundingBox().inflate(8)))
            drops.add(stackState(item.getItem()));
        result.add("nearbyDrops",drops);
        var budgets=new JsonObject();
        for(var skill:SkillTrees.Skill.values()) {
            var budget=new JsonObject();
            budget.addProperty("earned",SkillTrees.earned(player,skill));
            budget.addProperty("spent",SkillTrees.spent(player,skill));
            budget.addProperty("available",SkillTrees.available(player,skill));
            budgets.add(skill.id(),budget);
        }
        result.add("budgets",budgets);
        var ranks=new JsonObject();for(var node:SkillTrees.nodes())ranks.addProperty(node.id(),SkillTrees.rank(player,node.id()));
        result.add("ranks",ranks);
        var enabled=new JsonObject();for(var node:SkillTrees.nodes(SkillTrees.Skill.GENERAL))
            enabled.addProperty(node.id(),GeneralSkills.enabled(player,node.id()));
        result.add("generalEnabled",enabled);result.addProperty("waterClarity",GeneralSkills.clarity(player));
        result.add("persistent",persistent(Copperline.data(player)));
        return result;
    }

    static JsonObject nativeXp(Player player) {
        var result=new JsonObject();result.addProperty("level",player.experienceLevel);
        result.addProperty("progress",player.experienceProgress);result.addProperty("total",player.totalExperience);return result;
    }

    private static JsonObject savedXp(CompoundTag player) {
        var result=new JsonObject();result.addProperty("level",player.getInt("XpLevel"));
        result.addProperty("progress",player.getFloat("XpP"));result.addProperty("total",player.getInt("XpTotal"));return result;
    }

    static JsonObject inventoryState(Player player) {
        var result=new JsonObject();result.add("carried",stackState(player.containerMenu.getCarried()));
        var slots=new com.google.gson.JsonArray();
        for(int i=0;i<player.getInventory().items.size();i++) {
            var stack=player.getInventory().items.get(i);if(stack.isEmpty())continue;
            var item=stackState(stack);item.addProperty("slot",i);slots.add(item);
        }
        result.add("items",slots);
        var equipment=new JsonObject();
        for(var source:EquippedWorkpiece.Source.values()) {
            var stack=source.stack(player);if(stack.isEmpty())continue;
            var item=stackState(stack);
            item.addProperty("savedStack",stack.save(player.registryAccess()).toString());
            equipment.add(source.name(),item);
        }
        result.add("equipment",equipment);return result;
    }

    private static JsonObject stackState(net.minecraft.world.item.ItemStack stack) {
        var result=new JsonObject();result.addProperty("item",net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        result.addProperty("count",stack.getCount());result.addProperty("damage",stack.getDamageValue());
        result.addProperty("components",stack.getComponentsPatch().toString());return result;
    }

    /** Flush the actual integrated save and read the player file, rather than simulating serialization. */
    static JsonObject saveReceipt(ServerPlayer player) throws IOException,CommandSyntaxException {
        review(player);player.server.saveEverything(true,true,true);
        var root=player.server.getWorldPath(LevelResource.ROOT);
        var file=root.resolve("playerdata").resolve(player.getUUID()+".dat");
        var saved=NbtIo.readCompressed(file,NbtAccounter.create(16*1024*1024));
        var disk=saved.getCompound("NeoForgeData").getCompound(Player.PERSISTED_NBT_TAG).getCompound("CoppermineCopperline");
        var owner=NbtIo.readCompressed(root.resolve("level.dat"),NbtAccounter.create(16*1024*1024)).getCompound("Data").getCompound("Player");
        var ownerData=owner.getCompound("NeoForgeData").getCompound(Player.PERSISTED_NBT_TAG).getCompound("CoppermineCopperline");
        var result=new JsonObject();var snapshot=persistent(disk);var ownerSnapshot=persistent(ownerData);var live=persistent(Copperline.data(player));
        result.addProperty("file","playerdata/"+player.getUUID()+".dat");
        result.addProperty("bytes",Files.size(file));result.addProperty("playerFileMatchesLive",snapshot.equals(live));
        result.addProperty("ownerRecordMatchesLive",ownerSnapshot.equals(live));
        var liveXp=nativeXp(player);var diskXp=savedXp(saved);var ownerXp=savedXp(owner);
        result.addProperty("playerFileXpMatchesLive",diskXp.equals(liveXp));result.addProperty("ownerXpMatchesLive",ownerXp.equals(liveXp));
        result.addProperty("matchesLive",snapshot.equals(live)&&ownerSnapshot.equals(live)&&diskXp.equals(liveXp)&&ownerXp.equals(liveXp));
        result.add("nativeXp",diskXp);result.add("integratedOwnerXp",ownerXp);
        result.add("persisted",snapshot);result.add("integratedOwner",ownerSnapshot);return result;
    }

    private static JsonObject persistent(CompoundTag data) {
        var result=new JsonObject();result.addProperty("fixtureReady",data.getBoolean(READY));
        result.addProperty("generalFixtureReady",data.getBoolean(GENERAL_READY));
        var earnings=new JsonObject();for(var trade:TRADES)earnings.addProperty(trade,data.getCompound(trade).getLong("Marks"));
        earnings.addProperty("Charted",data.getCompound("TravelAtlas").getLong("Charted"));
        earnings.addProperty("Discoveries",data.getCompound("TravelAtlas").getLong("Discoveries"));
        result.add("earnings",earnings);result.addProperty("allocationsNbt",data.getCompound("SkillTrees").toString());
        return result;
    }
    private static void require(boolean value,String message) throws CommandSyntaxException {
        if(!value)throw new SimpleCommandExceptionType(Component.literal(message)).create();
    }
}
