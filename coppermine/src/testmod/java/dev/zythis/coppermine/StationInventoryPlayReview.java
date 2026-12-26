package dev.zythis.coppermine;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.List;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;

/** Disposable supplies and observation only. All tabs, item moves and equipment changes use native input. */
@EventBusSubscriber(modid="coppermine")
public final class StationInventoryPlayReview {
    static final String WORLD="Station Inventory Review";
    private static final BlockPos TABLE=new BlockPos(0,201,2),PLANT=new BlockPos(4,201,2);
    private static final String READY="StationInventoryReviewReady";
    private StationInventoryPlayReview() {}

    @SubscribeEvent static void register(net.neoforged.neoforge.event.RegisterCommandsEvent event) {
        if(!Boolean.getBoolean("copperline.stationInventoryReview"))return;
        var root=Commands.literal("station_inventory_review").requires(source->source.hasPermission(2));
        for(var scenario:List.of("bare","base","expanded","table","refinery","physical","physical_refinery","production","none"))
            root.then(Commands.literal(scenario).executes(c->setup(review(c.getSource().getPlayerOrException()),scenario)));
        for(var view:List.of("open_table","open_plant","open_belt","open_companion"))
            root.then(Commands.literal(view).executes(c->open(review(c.getSource().getPlayerOrException()),view)));
        event.getDispatcher().register(root);
    }

    static ServerPlayer review(ServerPlayer player) throws CommandSyntaxException {
        require(Boolean.getBoolean("copperline.stationInventoryReview")&&player.server.isSingleplayer()
                &&!player.server.isDedicatedServer()&&player.server.isSingleplayerOwner(player.getGameProfile())
                &&WORLD.equals(player.server.getWorldData().getLevelName())
                &&WORLD.equals(player.server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString())
                &&player.level().dimension()==Level.OVERWORLD,"Use the owning player in the exact opt-in Station Inventory Review save.");
        return player;
    }

    private static int setup(ServerPlayer player,String scenario) throws CommandSyntaxException {
        player.closeContainer();player.getInventory().clearContent();BeltWorkshop.forget(player);
        if(ModList.get().isLoaded("curios"))OptionalCurios.clear(player);
        var level=player.serverLevel();
        for(var at:BlockPos.betweenClosed(-3,200,-3,7,200,5))level.setBlockAndUpdate(at,Blocks.SMOOTH_STONE.defaultBlockState());
        for(var at:BlockPos.betweenClosed(-3,201,-3,7,205,5))level.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(TABLE,ProjectTableContent.BLOCK.get().defaultBlockState());
        level.setBlockAndUpdate(PLANT,AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var table=(ProjectTableEntity)level.getBlockEntity(TABLE);var plant=(AdvancedRefineryEntity)level.getBlockEntity(PLANT);
        require(table!=null&&plant!=null,"Could not create the review workstations.");
        table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        if(scenario.equals("production"))table.installModule(new ItemStack(CoordinatorContent.MODULE.get()));
        plant.table().installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        plant.table().installModule(new ItemStack(GridCraftingContent.MODULE.get()));plant.feedCrafters(9);
        table.setItem(0,new ItemStack(Items.OAK_LOG));table.setPinned(true);
        table.depositDrawer(-1,new ItemStack(Items.OAK_LOG,32),false);
        table.depositDrawer(-1,new ItemStack(Items.COPPER_INGOT,48),false);
        plant.table().depositDrawer(-1,new ItemStack(Items.IRON_INGOT,37),false);
        plant.cobbleEnabled=false;plant.deepslateEnabled=false;plant.refiningEnabled=false;
        plant.trayIn.setStackInSlot(0,new ItemStack(Items.KELP,12));plant.trayOut.setStackInSlot(0,new ItemStack(Items.DRIED_KELP,5));
        for(int i=0;i<RefineryMesh.SLOTS;i++)plant.meshes.setStackInSlot(i,RefineryMesh.forSlot(i).sample());
        plant.setChanged();
        player.setItemSlot(EquipmentSlot.HEAD,new ItemStack(EquipmentContent.HELMET.get()));
        player.setItemSlot(EquipmentSlot.CHEST,new ItemStack(EquipmentContent.CHEST.get()));
        player.setItemSlot(EquipmentSlot.LEGS,new ItemStack(EquipmentContent.LEGS.get()));
        player.setItemSlot(EquipmentSlot.FEET,new ItemStack(EquipmentContent.BOOTS.get()));
        player.setItemSlot(EquipmentSlot.OFFHAND,new ItemStack(Items.SHIELD));
        accessory(player,"back",new ItemStack(EquipmentContent.HARNESS.get()));
        accessory(player,"feet",new ItemStack(EquipmentContent.ANKLET.get()));
        accessory(player,"charm",new ItemStack(EquipmentContent.LENS.get()));
        if(!scenario.equals("none")) {
            var belt=new ItemStack(BeltContent.BELT.get());BeltContent.identify(belt);
            belt.set(DataComponents.CUSTOM_NAME,Component.literal("Review Work Belt"));
            if(!scenario.equals("bare"))BeltContent.install(belt,new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
            if(!scenario.equals("bare")&&!scenario.equals("base")) {
                BeltContent.install(belt,new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
                var data=BeltContent.read(belt);data.putInt("Depth",2048);data.putInt("Magnet",3);BeltContent.write(belt,data);
            }
            if(scenario.equals("table")||scenario.equals("refinery")){
                BeltWorkshopGameTests.socket(belt);
                BeltWorkshop.fit(belt,new ItemStack(ProjectTableContent.ITEM.get()),player);
            }
            if(scenario.equals("refinery")) {
                BeltWorkshop.fit(belt,new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()),player);
                BeltWorkshop.fit(belt,new ItemStack(ToolmakingContent.MODULE.get()),player);
                BeltWorkshop.fit(belt,new ItemStack(GridCraftingContent.MODULE.get()),player);
                var refinery=BeltWorkshop.live(player,belt).refinery();refinery.feedCrafters(9);
                refinery.cobbleEnabled=false;refinery.deepslateEnabled=false;refinery.refiningEnabled=false;refinery.setChanged();
            }
            var data=BeltContent.read(belt);var stock=BeltContent.storage(data,player.registryAccess());
            if(stock.size()>0) {
                putStock(stock,0,new ItemStack(Items.IRON_INGOT),scenario.equals("base")?192:75000);
                putStock(stock,1,new ItemStack(Items.OAK_PLANKS),128);
                if(stock.size()>27)putStock(stock,27,new ItemStack(Items.DIAMOND),91);
                BeltContent.saveStorage(belt,data,stock,player.registryAccess());
            }
            if(!accessory(player,"belt",belt))player.setItemSlot(EquipmentSlot.CHEST,belt);
        }
        player.getInventory().setItem(0,OmniToolGameTests.fresh());
        player.getInventory().setItem(1,new ItemStack(FlintlockContent.PISTOL.get()));
        player.getInventory().setItem(7,new ItemStack(Items.COPPER_INGOT,27));
        player.getInventory().setItem(8,new ItemStack(Items.BAKED_POTATO,62));
        player.getInventory().setItem(9,new ItemStack(Items.STICK,7));
        player.getInventory().setItem(10,new ItemStack(Items.IRON_HELMET));
        player.getInventory().setItem(11,new ItemStack(Items.IRON_INGOT,60));
        player.getInventory().setItem(12,new ItemStack(Items.DIAMOND,3));
        player.getInventory().setItem(13,new ItemStack(Items.FURNACE,6));
        player.getInventory().setItem(14,new ItemStack(ProjectTableContent.ITEM.get(),2));
        player.getInventory().selected=0;
        player.server.setDifficulty(Difficulty.PEACEFUL,true);
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,player.server);
        player.setGameMode(GameType.SURVIVAL);player.setShiftKeyDown(false);
        player.teleportTo(level,scenario.equals("physical_refinery")?4.5:.5,201,.5,0,20);
        player.getPersistentData().putString(READY,scenario);
        player.getInventory().setChanged();player.inventoryMenu.broadcastChanges();
        player.sendSystemMessage(Component.literal("STATION INVENTORY REVIEW: supplied "+scenario+" gear and storage; native controls must perform all tested edits."));
        return 1;
    }

    private static boolean accessory(ServerPlayer player,String id,ItemStack stack) {
        if(!ModList.get().isLoaded("curios"))return false;
        return OptionalCurios.set(player,id,stack);
    }

    private static void putStock(CountedTableDrawer drawer,int ordinal,ItemStack key,int amount) throws CommandSyntaxException {
        for(int remaining=amount;remaining>0;) {
            int count=Math.min(remaining,key.getMaxStackSize());
            require(drawer.deposit(ordinal,key.copyWithCount(count),false).isEmpty(),"Supplied review stock did not fit.");remaining-=count;
        }
    }

    private static int open(ServerPlayer player,String view) throws CommandSyntaxException {
        require(player.getPersistentData().contains(READY),"Choose a review scenario first.");
        require(player.containerMenu.getCarried().isEmpty(),"Finish the cursor operation first.");
        if(view.equals("open_belt")){BeltContent.openBelt(player);return 1;}
        if(view.equals("open_companion")) {
            player.teleportTo(player.serverLevel(),.5,201,.5,0,20);
            var golem=CompanionContent.TYPE.get().create(player.serverLevel());
            require(golem!=null,"Could not create the disposable companion.");
            golem.deploy(player,new ItemStack(CompanionContent.COMPANION.get()));
            golem.setCustomName(Component.literal("Station Review Companion"));
            golem.moveTo(2.5,201,.5,0,0);
            require(player.serverLevel().addFreshEntity(golem),"Could not add the disposable companion.");
            CompanionRecovery.deployed(player.serverLevel(),golem);golem.openControls(player);return 1;
        }
        var at=view.equals("open_table")?TABLE:PLANT;
        player.teleportTo(player.serverLevel(),at.getX()+.5,201,.5,0,20);
        if(view.equals("open_table"))player.openMenu((ProjectTableEntity)player.serverLevel().getBlockEntity(TABLE),TABLE);
        else AdvancedWorksContent.openPlant(player,(AdvancedRefineryEntity)player.serverLevel().getBlockEntity(PLANT));
        return 1;
    }

    static JsonObject state(ServerPlayer player) {
        var result=new JsonObject();result.addProperty("world",player.server.getWorldData().getLevelName());
        result.addProperty("scenario",player.getPersistentData().getString(READY));
        result.addProperty("fixture","Supplied QA gear and stock, not earned progression. Tested changes use production input paths.");
        result.addProperty("menu",player.containerMenu.getClass().getSimpleName());result.addProperty("containerId",player.containerMenu.containerId);
        result.add("cursor",stack(player.containerMenu.getCarried()));
        result.add("personal",personal(player.containerMenu));
        result.add("navigation",navigation(player.containerMenu));
        result.add("toolmaking",toolmaking(player.containerMenu));
        var inventory=new JsonArray();for(int i=0;i<player.getInventory().getContainerSize();i++) {
            var slot=stack(player.getInventory().getItem(i));slot.addProperty("slot",i);inventory.add(slot);
        }result.add("inventory",inventory);
        var accessories=new JsonObject();
        if(ModList.get().isLoaded("curios"))OptionalCurios.read(player,accessories);
        result.add("accessories",accessories);
        result.add("menuSlots",slots(player.containerMenu));
        var belt=BeltContent.worn(player);String beltLocation="worn";
        if(belt.isEmpty()&&player.containerMenu.getCarried().is(BeltContent.BELT.get())) {
            belt=player.containerMenu.getCarried();beltLocation="cursor";
        }
        if(belt.isEmpty())for(int i=0;i<player.getInventory().getContainerSize();i++) {
            var candidate=player.getInventory().getItem(i);
            if(candidate.is(BeltContent.BELT.get())){belt=candidate;beltLocation="inventory:"+i;break;}
        }
        if(!belt.isEmpty()) {
            var data=BeltContent.read(belt);var stock=BeltContent.storage(data,player.registryAccess());var info=new JsonObject();
            info.addProperty("location",beltLocation);info.addProperty("serializedItem",belt.save(player.registryAccess()).toString());
            info.addProperty("id",data.hasUUID("BeltId")?data.getUUID("BeltId").toString():"");info.addProperty("pages",BeltContent.pages(data));
            info.addProperty("iron",stock.typeCount(Items.IRON_INGOT));info.addProperty("diamonds",stock.typeCount(Items.DIAMOND));
            info.addProperty("planks",stock.typeCount(Items.OAK_PLANKS));info.addProperty("sticks",stock.typeCount(Items.STICK));
            info.addProperty("furnaces",stock.typeCount(Items.FURNACE));
            info.addProperty("projectTables",stock.typeCount(ProjectTableContent.ITEM.get()));
            info.addProperty("table",BeltWorkshop.hasTable(data));info.addProperty("refinery",BeltWorkshop.hasRefinery(data));result.add("belt",info);
        }
        if(player.serverLevel().getBlockEntity(TABLE) instanceof ProjectTableEntity table) {
            var info=new JsonObject();info.addProperty("pinned",table.isPinned());info.addProperty("logs",table.countItem(Items.OAK_LOG));
            info.addProperty("copper",table.countItem(Items.COPPER_INGOT));
            info.addProperty("furnaces",table.countItem(Items.FURNACE));
            info.addProperty("projectTables",table.countItem(ProjectTableContent.ITEM.get()));result.add("table",info);
        }
        var drops=new JsonArray();for(var drop:player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,player.getBoundingBox().inflate(8)))drops.add(stack(drop.getItem()));
        result.add("nearbyDrops",drops);return result;
    }

    static JsonArray slots(AbstractContainerMenu menu) {
        var array=new JsonArray();for(var slot:menu.slots)if(slot.isActive()) {
            var value=stack(slot.getItem());value.addProperty("slot",slot.index);value.addProperty("containerSlot",slot.getContainerSlot());
            value.addProperty("x",slot.x);value.addProperty("y",slot.y);array.add(value);
        }return array;
    }
    static JsonObject personal(AbstractContainerMenu menu) {
        var result=new JsonObject();
        if(menu instanceof StationPlayerMenu station) {
            var personal=station.playerInventory();result.addProperty("belt",personal.showingBelt());result.addProperty("hasBelt",personal.hasBelt());
            result.addProperty("pages",personal.beltPages());result.addProperty("page",personal.beltPage());result.addProperty("sameAsHost",personal.sameAsHost());
            result.addProperty("hostSuppliesVisible",personal.hostSuppliesVisible());
            result.addProperty("beltTabAvailable",personal.beltTabAvailable());
            var gear=new JsonArray();for(var entry:personal.equipmentSlots()) {
                var slot=entry.slot();var value=stack(slot.getItem());value.addProperty("key",entry.key());value.addProperty("slot",slot.index);
                value.addProperty("active",slot.isActive());value.addProperty("locked",personal.locked(slot));gear.add(value);
            }result.add("equipment",gear);
            var stock=new JsonArray();for(int i=0;i<personal.beltPages()*ProjectTableEntity.PAGE;i++) {
                var slot=personal.beltSlot(i);if(!slot.isActive())continue;
                var value=stack(slot.getItem());value.addProperty("ordinal",i);value.addProperty("slot",slot.index);value.addProperty("stored",personal.beltCount(slot));stock.add(value);
            }result.add("storage",stock);
        }return result;
    }
    static JsonObject navigation(AbstractContainerMenu menu) {
        var result=new JsonObject();
        if(menu instanceof StationNavigationMenu station) {
            var navigation=station.navigation();
            result.addProperty("current",navigation.current().name());
            result.addProperty("availableMask",navigation.availableMask());
            var destinations=new JsonArray();
            for(var destination:StationNavigationState.Destination.values())if(navigation.available(destination)) {
                var entry=new JsonObject();entry.addProperty("name",destination.name());
                entry.addProperty("action",destination.action());destinations.add(entry);
            }
            result.add("destinations",destinations);
        }
        if(menu instanceof BeltMenu belt) {
            result.addProperty("showingSupplies",belt.showingSupplies());
            result.addProperty("editingFilters",belt.editingFilters());
            result.addProperty("hasWorkbench",belt.hasWorkbench());
            result.addProperty("hasRefinery",belt.hasRefinery());
        }
        return result;
    }
    static JsonObject stack(ItemStack stack) {
        var result=new JsonObject();result.addProperty("item",BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        result.addProperty("count",stack.getCount());result.addProperty("name",stack.getHoverName().getString());
        if(stack.is(BeltContent.BELT.get()))result.addProperty("beltData",BeltContent.read(stack).toString());
        if(stack.isDamageableItem()){result.addProperty("damage",stack.getDamageValue());result.addProperty("maxDamage",stack.getMaxDamage());}
        return result;
    }
    static JsonObject toolmaking(AbstractContainerMenu menu) {
        var result=new JsonObject();
        if(menu instanceof ToolmakingMenu bench) {
            result.addProperty("target",bench.selectedTarget().name());result.addProperty("equipped",bench.equippedMode());
            result.addProperty("canApply",bench.canApply());result.addProperty("materialCost",bench.materialCost());
            result.addProperty("quoteRevision",bench.quoteRevision());result.addProperty("applyAction",bench.applyAction());
            result.add("workpiece",stack(bench.workpiece()));result.add("preview",stack(bench.preview()));
            result.add("material",stack(bench.getSlot(ToolmakingMenu.MATERIAL).getItem()));
        }
        return result;
    }
    /** Event-subscriber reflection must not resolve optional API types from synthetic lambda signatures. */
    private static final class OptionalCurios {
        static void clear(ServerPlayer player) {
            top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).ifPresent(inventory->
                inventory.getCurios().values().forEach(handler->{for(int i=0;i<handler.getStacks().getSlots();i++)handler.getStacks().setStackInSlot(i,ItemStack.EMPTY);}));
        }
        static boolean set(ServerPlayer player,String id,ItemStack stack) {
            var inventory=top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElse(null);
            if(inventory==null)return false;
            var handler=inventory.getStacksHandler(id).orElse(null);
            if(handler==null||handler.getStacks().getSlots()==0)return false;
            handler.getStacks().setStackInSlot(0,stack);return true;
        }
        static void read(ServerPlayer player,JsonObject accessories) {
            top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).ifPresent(inv->
                inv.getCurios().forEach((id,handler)->{var entries=new JsonArray();for(int i=0;i<handler.getStacks().getSlots();i++)entries.add(stack(handler.getStacks().getStackInSlot(i)));accessories.add(id,entries);}));
        }
    }
    private static void require(boolean value,String message) throws CommandSyntaxException {
        if(!value)throw new SimpleCommandExceptionType(Component.literal(message)).create();
    }
}
