package dev.zythis.coppermine;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.EnumMap;
import java.util.List;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/**
 * Disposable client visual fixture, excluded from the ordinary demo jar. An explicit operator command
 * supplies XP, investments and fittings and replaces the nine hotbar slots; this is not a natural
 * Survival progression test. It operates only for the owner of the exact integrated review world.
 */
@EventBusSubscriber(modid="coppermine")
public final class OmniToolPlayReview {
    static final String WORLD_NAME="Omni Tool Review";
    private static final String DISPLAY_TAG="CopperlineOmniReviewDisplay", WORN_FRAME_TAG="CopperlineOmniReviewWorn";
    private static final BlockPos DISPLAY=new BlockPos(0,200,0);
    static final BlockPos EQUIPMENT_TABLE=DISPLAY.offset(0,1,1);
    private OmniToolPlayReview() {}

    @SubscribeEvent static void register(net.neoforged.neoforge.event.RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("omni_review").requires(source->source.hasPermission(2))
            .then(Commands.literal("loadout").executes(ctx->loadout(reviewPlayer(ctx.getSource().getPlayerOrException()))))
            .then(Commands.literal("display").executes(ctx->display(reviewPlayer(ctx.getSource().getPlayerOrException()))))
            .then(Commands.literal("repair").executes(ctx->repair(reviewPlayer(ctx.getSource().getPlayerOrException()))))
            .then(Commands.literal("equipment").executes(ctx->equipment(reviewPlayer(ctx.getSource().getPlayerOrException()))))
            .then(Commands.literal("portable").executes(ctx->portable(reviewPlayer(ctx.getSource().getPlayerOrException()))))
            .then(Commands.literal("portable_refinery").executes(ctx->portableRefinery(reviewPlayer(ctx.getSource().getPlayerOrException()))))
            .then(Commands.literal("equipment_table").executes(ctx->equipmentTable(reviewPlayer(ctx.getSource().getPlayerOrException()))))
            .then(Commands.literal("status").executes(ctx->status(reviewPlayer(ctx.getSource().getPlayerOrException())))));
    }

    private static ServerPlayer reviewPlayer(ServerPlayer player) throws CommandSyntaxException {
        require(player.server.isSingleplayer()&&!player.server.isDedicatedServer()
            &&player.server.isSingleplayerOwner(player.getGameProfile())
            &&WORLD_NAME.equals(player.server.getWorldData().getLevelName()),
            "Use this helper only as the owner of the integrated world named exactly '"+WORLD_NAME+"'.");
        return player;
    }

    /** Explicitly supplied QA stock in the same small review footprint; not a Survival award. */
    private static int equipment(ServerPlayer player) throws CommandSyntaxException {
        require(Boolean.getBoolean("copperline.omniReview"),"Start the test client with -Dcopperline.omniReview=true.");
        var level=player.server.getLevel(Level.OVERWORLD);require(level!=null,"The review Overworld is unavailable.");
        player.closeContainer();
        for(var pos:BlockPos.betweenClosed(DISPLAY.offset(-3,0,-3),DISPLAY.offset(3,0,3)))level.setBlockAndUpdate(pos,Blocks.SMOOTH_STONE.defaultBlockState());
        for(var pos:BlockPos.betweenClosed(DISPLAY.offset(-2,1,-2),DISPLAY.offset(2,3,2)))level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(EQUIPMENT_TABLE,ProjectTableContent.BLOCK.get().defaultBlockState());
        var tool=levels(0,0,0,1,1,1);
        tool.set(DataComponents.CUSTOM_NAME,Component.literal("QA - Attached copper Omni"));
        var cord=new ItemStack(FieldKitContent.SURVEY_CORD.get());
        cord.set(DataComponents.CUSTOM_NAME,Component.literal("QA - Saved survey knot"));
        var knot=new net.minecraft.nbt.CompoundTag();
        knot.putString("dimension",Level.OVERWORLD.location().toString());knot.putLong("pos",DISPLAY.asLong());
        CustomData.update(DataComponents.CUSTOM_DATA,cord,data->data.put(SurveyCordItem.MARK,knot));
        var compass=new ItemStack(ExpeditionContent.COMPASS.get());
        compass.set(DataComponents.CUSTOM_NAME,Component.literal("QA - Saved survey compass"));
        for(var attachment:List.of(new ItemStack(BeltContent.TERMINAL.get()),cord,compass))
            tool=OmniAttachments.install(tool,attachment,player.registryAccess());
        tool=OmniMaintenance.install(tool);
        tool.enchant(player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.MENDING),1);
        tool.setDamageValue(Math.min(120,tool.getMaxDamage()-1));
        var plain=levels();plain.set(DataComponents.CUSTOM_NAME,Component.literal("QA - Plain copper Omni"));
        var samples=List.of(tool,plain,new ItemStack(OmniMaintenance.FITTING.get()),new ItemStack(BeltContent.TERMINAL.get()),
            new ItemStack(FieldKitContent.SURVEY_CORD.get()),new ItemStack(ExpeditionContent.COMPASS.get()),
            new ItemStack(Items.COPPER_INGOT,16),new ItemStack(ProjectTableContent.BARREL_DRAWER.get()),new ItemStack(Items.TORCH,16));
        for(int slot=0;slot<samples.size();slot++)player.getInventory().setItem(slot,samples.get(slot));
        player.getInventory().selected=0;
        require(OmniMaintenance.configure(player,tool,OmniMaintenance.Mode.OFF,100,0,0),"Could not initialize review maintenance settings.");
        var belt=BeltContent.equipped(player);
        if(belt.isEmpty()) {belt=new ItemStack(BeltContent.BELT.get());player.setItemSlot(EquipmentSlot.OFFHAND,belt);}
        var data=new net.minecraft.nbt.CompoundTag();data.putInt("Pages",1);data.putInt("Depth",0);
        data.putUUID("BeltId",java.util.UUID.randomUUID());data.putUUID("Tool",OmniTool.id(tool));
        data.putBoolean("Pickup",true);
        var stock=BeltContent.storage(data,player.registryAccess());
        BeltContent.insert(stock,new ItemStack(Items.COPPER_INGOT,16));
        BeltContent.insert(stock,new ItemStack(Items.COBBLESTONE,64));
        BeltContent.saveStorage(belt,data,stock,player.registryAccess());
        player.experienceLevel=0;player.experienceProgress=0;player.totalExperience=0;player.giveExperiencePoints(500);
        player.teleportTo(level,.5,201,-1.6,0,25);
        player.getInventory().setChanged();player.inventoryMenu.broadcastChanges();
        player.sendSystemMessage(Component.literal("OMNI EQUIPMENT REVIEW: supplied hotbar tools/fittings, a linked belt with 16 copper ingots and 64 cobblestone, "
            +"500 XP points, and a plain Project Table at 0 201 1. Maintenance starts Off with no XP budget. "
            +"Use native Shift+middle-click to select functions, or right-click the table and choose Equipment. This is explicit QA stock, not earned progression."));
        return 1;
    }

    private static int equipmentTable(ServerPlayer player) throws CommandSyntaxException {
        require(Boolean.getBoolean("copperline.omniReview"),"Start the test client with -Dcopperline.omniReview=true.");
        require(player.level().dimension()==Level.OVERWORLD&&player.serverLevel().getBlockEntity(EQUIPMENT_TABLE) instanceof ProjectTableEntity,
            "Run /omni_review equipment first.");
        var table=(ProjectTableEntity)player.serverLevel().getBlockEntity(EQUIPMENT_TABLE);
        require(table.stillValid(player)&&table.canOpen(player),"Stand beside the review table to open it.");
        player.openMenu(table,EQUIPMENT_TABLE);
        return 1;
    }

    /** Supplied review workshop; native fitting payment and rejection are exercised by GameTests. */
    private static int portable(ServerPlayer player) throws CommandSyntaxException {
        equipment(player);
        var tool=levels(5,5,5,2,2,2);
        tool.set(DataComponents.CUSTOM_NAME,Component.literal("Copper field hammer"));
        for(var fitting:List.of(new ItemStack(FieldKitContent.SURVEY_CORD.get()),new ItemStack(ExpeditionContent.COMPASS.get())))
            tool=OmniAttachments.install(tool,fitting,player.registryAccess());
        tool=OmniMaintenance.install(tool);tool.setDamageValue(63);
        player.getInventory().setItem(0,tool);player.getInventory().selected=0;
        require(OmniMaintenance.configure(player,tool,OmniMaintenance.Mode.OFF,100,0,0),"Could not initialize portable review tool.");
        var belt=BeltContent.equipped(player);require(!belt.isEmpty(),"Review belt is missing.");
        var data=BeltContent.read(belt);data.putUUID("Tool",OmniTool.id(tool));BeltContent.write(belt,data);
        require(BeltContent.install(belt,new ItemStack(BeltContent.MAGNET.get()))!=null,"Could not fit review magnet.");
        BeltWorkshopGameTests.socket(belt);
        require(BeltWorkshop.fit(belt,new ItemStack(ProjectTableContent.ITEM.get()),player)==1,"Could not fit review table.");
        data=BeltContent.read(belt);var stock=BeltContent.storage(data,player.registryAccess());
        for(var item:List.of(new ItemStack(Items.OAK_PLANKS,64),new ItemStack(Items.IRON_INGOT,32),
                new ItemStack(Items.STRING,16),new ItemStack(Items.LEATHER,8),new ItemStack(Items.STICK,32)))
            require(BeltContent.insert(stock,item).isEmpty(),"Review supplies did not fit.");
        BeltContent.saveStorage(belt,data,stock,player.registryAccess());
        var spare=new ItemStack(BeltContent.BELT.get());BeltContent.install(spare,new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        player.getInventory().setItem(9,spare);
        player.getInventory().setItem(10,new ItemStack(ProjectTableContent.ITEM.get()));
        player.getInventory().setItem(11,new ItemStack(AdvancedWorksContent.REFINERY.get()));
        player.getInventory().setItem(12,new ItemStack(ToolmakingContent.MODULE.get()));
        player.getInventory().setItem(13,new ItemStack(Items.WATER_BUCKET));
        player.getInventory().setItem(14,new ItemStack(Items.LAVA_BUCKET));
        player.getInventory().setItem(15,new ItemStack(FoldstoneContent.FITTING.get()));
        player.getInventory().setChanged();player.inventoryMenu.broadcastChanges();
        player.sendSystemMessage(Component.literal("PORTABLE REVIEW: supplied an Omni without a Belt Terminal, a shared-stock belt workbench, "
            +"and spare belt/fitting/table/refinery/module for Equipment inspection. This is explicit QA stock, not a paid survival transaction."));
        return 1;
    }

    private static int portableRefinery(ServerPlayer player) throws CommandSyntaxException {
        require(Boolean.getBoolean("copperline.omniReview"),"Start the test client with -Dcopperline.omniReview=true.");
        player.closeContainer();
        var belt=BeltContent.equipped(player);require(!belt.isEmpty(),"Run /omni_review portable first.");
        require(BeltWorkshop.fit(belt,new ItemStack(AdvancedWorksContent.REFINERY.get()),player)==1,"Could not fit the supplied review refinery.");
        require(BeltWorkshop.fit(belt,new ItemStack(WaterMillContent.INDUSTRIAL_HEAVY.get()),player)==1,"Could not fit the supplied review engine.");
        var workshop=BeltWorkshop.live(player,belt);require(workshop!=null&&workshop.refinery()!=null,"Review refinery did not persist.");
        var refinery=workshop.refinery();
        refinery.water.fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER,1000),
            net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        refinery.lava.fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.LAVA,2000),
            net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        player.getInventory().setChanged();player.inventoryMenu.broadcastChanges();
        player.sendSystemMessage(Component.literal("PORTABLE REFINERY REVIEW: supplied one refinery, one Industrial Heavy Water Mill, "
            +"one bucket of water and two buckets of lava. Production starts paused; use the native belt controls to run it."));
        return 1;
    }

    private static int loadout(ServerPlayer player) throws CommandSyntaxException {
        var rare=OmniTool.add(levels(10,2),OmniTool.Function.ENGINEERING);
        var veryRare=fit(OmniTool.add(levels(10,10,2),OmniTool.Function.ENGINEERING),OmniTreatment.Treatment.GEARED_DRIVE,1);
        var legend=legendaryDrive();
        var honed=fit(legendaryDrive(),OmniTreatment.Treatment.HONED,1);
        var combat=fit(legendaryDrive(),OmniTreatment.Treatment.HONED,3);
        combat=fit(combat,OmniTreatment.Treatment.IMPACT,1);
        combat=fit(combat,OmniTreatment.Treatment.COUNTERBALANCE,2);
        var complete=allCapabilities(player);
        var worn=allCapabilities(player);worn.setDamageValue(worn.getMaxDamage()-1);
        var samples=List.of(levels(),levels(5),rare,veryRare,legend,honed,combat,complete,worn);
        var names=List.of("Copper","Uncommon","Rare engineer","Very Rare drive","Legendary drive",
            "Honed I","Honed III + combat","Full netherite + glint","Worn netherite");
        for(int slot=0;slot<samples.size();slot++) {
            var sample=samples.get(slot);
            sample.set(DataComponents.CUSTOM_NAME,Component.literal("QA "+(slot+1)+" - "+names.get(slot)));
            player.getInventory().setItem(slot,sample);
        }
        player.getInventory().setChanged();player.inventoryMenu.broadcastChanges();
        player.sendSystemMessage(Component.literal("OMNI REVIEW: supplied nine labeled QA tools in hotbar slots 1-9. "
            +"Slots 1-7 share the copper core; 8-9 are enchanted netherite with every capability. "
            +"XP, fittings and materials were supplied, not earned through Survival. Use /omni_review status for the held tool."));
        return samples.size();
    }

    private static int display(ServerPlayer player) throws CommandSyntaxException {
        for(int slot:new int[]{0,7,8})require(OmniTool.is(player.getInventory().getItem(slot)),"Run /omni_review loadout before building the display.");
        var level=player.server.getLevel(Level.OVERWORLD);require(level!=null,"The review Overworld is unavailable.");
        // One fixed 7x7 footprint, five air blocks high. Reruns remove only our tagged display entities.
        for(var entity:level.getEntitiesOfClass(Entity.class,displayBounds(),e->e.getTags().contains(DISPLAY_TAG)))entity.discard();
        for(var pos:BlockPos.betweenClosed(DISPLAY.offset(-3,1,-3),DISPLAY.offset(3,5,3)))level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
        for(var pos:BlockPos.betweenClosed(DISPLAY.offset(-3,0,-3),DISPLAY.offset(3,0,3)))level.setBlockAndUpdate(pos,Blocks.SMOOTH_STONE.defaultBlockState());
        for(var pos:BlockPos.betweenClosed(DISPLAY.offset(-2,1,3),DISPLAY.offset(2,3,3)))level.setBlockAndUpdate(pos,Blocks.SMOOTH_STONE.defaultBlockState());
        for(int index=0;index<3;index++) {
            int slot=new int[]{0,7,8}[index];
            var frame=new ItemFrame(level,DISPLAY.offset(-2+index*2,2,2),Direction.NORTH);
            frame.addTag(DISPLAY_TAG);if(slot==8)frame.addTag(WORN_FRAME_TAG);
            frame.setInvulnerable(true);frame.setItem(player.getInventory().getItem(slot).copyWithCount(1),false);
            require(level.addFreshEntity(frame),"Could not add the native review item frame.");
        }
        var drop=new ItemEntity(level,DISPLAY.getX()+2.3,DISPLAY.getY()+1.4,DISPLAY.getZ()-.5,
            player.getInventory().getItem(7).copyWithCount(1));
        drop.addTag(DISPLAY_TAG);drop.setNoGravity(true);drop.setDeltaMovement(Vec3.ZERO);
        drop.setNeverPickUp();drop.setUnlimitedLifetime();drop.setInvulnerable(true);
        require(level.addFreshEntity(drop),"Could not add the native dropped-item review sample.");
        player.teleportTo(level,DISPLAY.getX()+.5,DISPLAY.getY()+1,DISPLAY.getZ()-2.4,0,2);
        player.sendSystemMessage(Component.literal("OMNI REVIEW display at 0 201 0: common, full and worn tools in native item frames; "
            +"a full tool floats near the right side for the dropped-item view. This bounded QA display can be rebuilt with the same command."));
        return 1;
    }

    private static int repair(ServerPlayer player) throws CommandSyntaxException {
        var tool=player.getInventory().getItem(8);
        require(OmniTool.is(tool)&&tool.isDamaged(),"Hotbar slot 9 (index 8) must contain the worn review tool.");
        int units=OmniTool.repairUnits(tool);var repaired=OmniTool.repair(tool,units);
        player.getInventory().setItem(8,repaired);player.getInventory().setChanged();player.inventoryMenu.broadcastChanges();
        var level=player.server.getLevel(Level.OVERWORLD);
        if(level!=null)for(var frame:level.getEntitiesOfClass(ItemFrame.class,displayBounds(),e->e.getTags().contains(WORN_FRAME_TAG)))
            frame.setItem(repaired.copyWithCount(1),false);
        player.sendSystemMessage(Component.literal("OMNI REVIEW repair: supplied "+units+" core repair units through OmniTool.repair. "
            +"Hotbar slot 9 and its display frame now show the same developed tool, mended. No Survival material payment was claimed."));
        return 1;
    }

    private static AABB displayBounds() {
        return new AABB(Vec3.atLowerCornerOf(DISPLAY.offset(-4,-1,-4)),Vec3.atLowerCornerOf(DISPLAY.offset(5,7,5)));
    }

    private static int status(ServerPlayer player) throws CommandSyntaxException {
        var tool=player.getMainHandItem();require(OmniTool.is(tool),"Select an Omni-Tool in the hotbar first.");
        player.sendSystemMessage(Component.literal("OMNI REVIEW: "+tool.getHoverName().getString()+" | grade="+OmniTool.grade(tool)
            +" | core="+OmniTool.core(tool).getDescription().getString()+" | parts="+OmniToolAppearance.parts(tool)
            +" | treatment slots="+OmniTool.upgrades(tool).treated()+"/"+OmniTool.capacity(tool)
            +" | wear="+tool.getDamageValue()+"/"+tool.getMaxDamage()));
        return 1;
    }

    private static ItemStack legendaryDrive() throws CommandSyntaxException {
        // Engineering is the earned fourth function; this reaches grade 4 without showing extra garden heads.
        return fit(levels(10,10,10,0,0,5),OmniTreatment.Treatment.GEARED_DRIVE,1);
    }

    private static ItemStack allCapabilities(ServerPlayer player) throws CommandSyntaxException {
        var tool=levels(10,10,10,10,10,10);
        for(var treatment:OmniTreatment.Treatment.values()) {
            int count=switch(treatment) { case HONED->3;case COUNTERBALANCE,GEARED_DRIVE->2;default->1; };
            tool=fit(tool,treatment,count);
        }
        var material=OmniMaterial.of(Items.NETHERITE_INGOT);
        require(material!=null&&material.core().isPresent(),"The review pack has no netherite core material.");
        for(int unit=0;unit<Math.max(1,material.core().orElseThrow().units());unit++)tool=OmniTool.invest(tool,Items.NETHERITE_INGOT);
        require(OmniTool.core(tool)==Items.NETHERITE_INGOT,"The supplied mastery did not qualify for the configured netherite core.");
        var enchantments=player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        tool.enchant(enchantments.getOrThrow(Enchantments.EFFICIENCY),3);
        tool.enchant(enchantments.getOrThrow(Enchantments.UNBREAKING),2);
        return tool;
    }

    private static ItemStack fit(ItemStack tool,OmniTreatment.Treatment treatment,int count) throws CommandSyntaxException {
        require(OmniTool.treatment(tool,treatment)+count<=treatment.maxLevel&&OmniTool.room(tool)>=count,
            "The configured treatment capacity cannot support the review sample's "+treatment.getSerializedName()+" fitting.");
        for(int level=0;level<count;level++)tool=OmniTool.treat(tool,treatment);
        return tool;
    }

    private static ItemStack levels(int... levels) {
        var tool=new ItemStack(ToolmakingContent.OMNI_TOOL.get());OmniTool.identify(tool);
        var experience=new EnumMap<OmniTool.Function,Long>(OmniTool.Function.class);
        for(int i=0;i<levels.length;i++) {
            var function=OmniTool.Function.values()[i];experience.put(function,OmniTool.LEVELS[levels[i]]);
            if(levels[i]>0&&function.addOn())tool=OmniTool.add(tool,function);
        }
        tool.set(ToolmakingContent.OMNI_XP.get(),new OmniTool.Experience(experience));OmniTool.refresh(tool);
        return tool;
    }

    private static void require(boolean valid,String message) throws CommandSyntaxException {
        if(!valid)throw new SimpleCommandExceptionType(Component.literal(message)).create();
    }
}
