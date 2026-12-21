package dev.zythis.coppermine;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.List;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/** Supplied disposable fixture only; tested edits use ordinary mouse, keyboard and production menus. */
@EventBusSubscriber(modid="coppermine")
public final class ConduitPlayReview {
    static final String WORLD="Conduit Visual Review";
    static final BlockPos SOURCE=new BlockPos(0,202,2), FIRST=new BlockPos(1,202,2), HUB=new BlockPos(4,202,2),
            DESTINATION=new BlockPos(8,202,5), SECOND=new BlockPos(5,202,5);
    static final List<BlockPos> ROUTE=List.of(FIRST,new BlockPos(2,202,2),new BlockPos(3,202,2),HUB,
            new BlockPos(5,202,2),new BlockPos(6,202,2),new BlockPos(7,202,2),new BlockPos(7,202,3),
            new BlockPos(7,202,4),new BlockPos(7,202,5),new BlockPos(4,202,3),new BlockPos(4,202,4),new BlockPos(4,202,5));
    private ConduitPlayReview() {}

    @SubscribeEvent static void register(net.neoforged.neoforge.event.RegisterCommandsEvent event) {
        if(!Boolean.getBoolean("copperline.conduitReview"))return;
        var root=Commands.literal("conduit_review").requires(source->source.hasPermission(2));
        for(var scenario:List.of("ports","flow"))
            root.then(Commands.literal(scenario).executes(c->setup(review(c.getSource().getPlayerOrException()),scenario)));
        root.then(Commands.literal("open").executes(c->{var p=review(c.getSource().getPlayerOrException());
            p.teleportTo(p.serverLevel(),1.5,201,-.5,0,0);
            ConduitMenu.open(p,(CopperlineConduitEntity)p.serverLevel().getBlockEntity(FIRST),Direction.WEST);return 1;}));
        root.then(Commands.literal("camera").executes(c->{var p=review(c.getSource().getPlayerOrException());
            p.closeContainer();p.teleportTo(p.serverLevel(),4.5,201,-1.0,0,2.3f);return 1;}));
        root.then(Commands.literal("wide").executes(c->{var p=review(c.getSource().getPlayerOrException());
            p.serverLevel().setBlockAndUpdate(new BlockPos(4,202,-6),Blocks.SMOOTH_STONE.defaultBlockState());
            p.closeContainer();p.teleportTo(p.serverLevel(),4.5,203,-5.5,0,17);return 1;}));
        root.then(Commands.literal("refill").executes(c->{var p=review(c.getSource().getPlayerOrException());
            fill(p);return 1;}));
        event.getDispatcher().register(root);
    }

    static ServerPlayer review(ServerPlayer p) throws CommandSyntaxException {
        require(Boolean.getBoolean("copperline.conduitReview")&&p.server.isSingleplayer()&&!p.server.isDedicatedServer()
                &&p.server.isSingleplayerOwner(p.getGameProfile())&&WORLD.equals(p.server.getWorldData().getLevelName())
                &&WORLD.equals(p.server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString())
                &&p.level().dimension()==Level.OVERWORLD,"Use the owning player in the exact opt-in Conduit Visual Review save.");
        return p;
    }

    private static int setup(ServerPlayer p,String scenario) throws CommandSyntaxException {
        p.closeContainer();p.getInventory().clearContent();var level=p.serverLevel();
        // Reset only the supplied barrels before replacing the test line, so old stock cannot
        // become dropped entities and be mistaken for transit pictures on a later capture.
        for(var at:List.of(SOURCE,DESTINATION,SECOND))
            if(level.getBlockEntity(at) instanceof BarrelBlockEntity barrel)barrel.clearContent();
        for(var at:BlockPos.betweenClosed(-3,200,-7,11,200,8))level.setBlockAndUpdate(at,Blocks.SMOOTH_STONE.defaultBlockState());
        for(var at:BlockPos.betweenClosed(-3,201,-7,11,206,8))level.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
        for(var at:List.of(SOURCE,DESTINATION,SECOND))level.setBlockAndUpdate(at,Blocks.BARREL.defaultBlockState());
        for(var at:ROUTE)level.setBlockAndUpdate(at,SolarThermalContent.CONDUIT.get().defaultBlockState());
        if(scenario.equals("flow")) {
            var c=(CopperlineConduitEntity)level.getBlockEntity(FIRST);var port=c.port(ConduitDomain.ITEM,Direction.WEST);
            port.extract=true;port.control=ConduitPort.Control.ALWAYS;port.speed=3;c.portsChanged();
            for(var at:List.of(new BlockPos(7,202,5),new BlockPos(4,202,5))) {
                c=(CopperlineConduitEntity)level.getBlockEntity(at);c.port(ConduitDomain.ITEM,Direction.EAST).insert=true;c.portsChanged();
            }
            fill(p);
        }
        p.getInventory().setItem(0,OmniToolGameTests.fresh());
        p.getInventory().setItem(1,new ItemStack(com.simibubi.create.AllItems.WRENCH.get()));
        p.getInventory().setItem(2,new ItemStack(Items.IRON_INGOT,32));
        p.getInventory().setItem(3,new ItemStack(Items.COPPER_INGOT,24));
        p.getInventory().setItem(4,new ItemStack(Items.WATER_BUCKET));
        p.getInventory().setItem(5,new ItemStack(Items.REDSTONE,16));
        p.getInventory().setItem(9,new ItemStack(Items.DIAMOND,7));
        p.getInventory().setItem(10,new ItemStack(Items.OAK_LOG,12));
        p.getInventory().selected=0;p.setGameMode(GameType.SURVIVAL);p.setShiftKeyDown(false);
        p.server.setDifficulty(Difficulty.PEACEFUL,true);
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,p.server);
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,p.server);level.setDayTime(6000);
        p.teleportTo(level,4.5,201,-1.0,0,2.3f);p.getPersistentData().putString("ConduitReviewScenario",scenario);
        p.getInventory().setChanged();p.inventoryMenu.broadcastChanges();
        p.sendSystemMessage(Component.literal("CONDUIT REVIEW: supplied "+scenario+" fixture; tested controls use native input."));return 1;
    }

    private static void fill(ServerPlayer p) {
        var source=(BarrelBlockEntity)p.serverLevel().getBlockEntity(SOURCE);source.clearContent();
        for(int i=0;i<source.getContainerSize();i++)source.setItem(i,new ItemStack(i%2==0?Items.IRON_INGOT:Items.COPPER_INGOT,64));
        source.setChanged();
    }

    static JsonObject menuState(AbstractContainerMenu menu) {
        var out=new JsonObject();out.addProperty("menu",menu.getClass().getSimpleName());out.addProperty("containerId",menu.containerId);
        out.add("cursor",stack(menu.getCarried()));
        if(menu instanceof ConduitMenu m&&m.conduit!=null) {
            out.addProperty("face",m.side().getName());out.addProperty("domain",m.domain().getSerializedName());
            out.addProperty("filterSide",m.filterSide);out.addProperty("selected",m.selected);
            out.addProperty("port",m.port().save(m.conduit.getLevel().registryAccess()).toString());
            out.addProperty("blockState",m.conduit.getBlockState().toString());
        }
        var slots=new JsonArray();for(var slot:menu.slots) {
            var s=stack(slot.getItem());s.addProperty("slot",slot.index);s.addProperty("containerSlot",slot.getContainerSlot());
            s.addProperty("x",slot.x);s.addProperty("y",slot.y);slots.add(s);
        }out.add("slots",slots);return out;
    }

    static JsonObject stack(ItemStack stack) {
        var out=new JsonObject();out.addProperty("item",BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        out.addProperty("count",stack.getCount());return out;
    }

    static JsonObject state(ServerPlayer p) {
        var out=menuState(p.containerMenu);out.addProperty("world",WORLD);
        out.addProperty("scenario",p.getPersistentData().getString("ConduitReviewScenario"));
        var segments=new JsonArray();for(var at:ROUTE) {
            var s=new JsonObject();s.addProperty("position",at.toShortString());s.addProperty("state",p.level().getBlockState(at).toString());
            if(p.level().getBlockEntity(at) instanceof CopperlineConduitEntity c)s.addProperty("saved",c.saveWithoutMetadata(p.registryAccess()).toString());
            segments.add(s);
        }out.add("segments",segments);
        var stock=new JsonArray();for(var at:List.of(SOURCE,DESTINATION,SECOND)) {
            var row=new JsonObject();row.addProperty("position",at.toShortString());int iron=0,copper=0;
            if(p.level().getBlockEntity(at) instanceof BarrelBlockEntity b)for(int i=0;i<b.getContainerSize();i++) {
                var item=b.getItem(i);if(item.is(Items.IRON_INGOT))iron+=item.getCount();if(item.is(Items.COPPER_INGOT))copper+=item.getCount();
            }
            row.addProperty("iron",iron);row.addProperty("copper",copper);stock.add(row);
        }out.add("stock",stock);return out;
    }

    private static void require(boolean condition,String message) throws CommandSyntaxException {
        if(!condition)throw new SimpleCommandExceptionType(Component.literal(message)).create();
    }
}
