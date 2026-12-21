package dev.zythis.coppermine;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.List;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Rotations;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;

/** Explicitly supplied, test-source-only visual samples. No natural Survival progress is claimed. */
@EventBusSubscriber(modid="coppermine")
public final class ArmorPlayReview {
    static final String WORLD_NAME="Clockwork Armor Review";
    private static final String TAG="CopperlineArmorReviewDisplay";
    private static final BlockPos ORIGIN=new BlockPos(0,200,0);
    private static final List<EquipmentSlot> SLOTS=List.of(EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET);
    private ArmorPlayReview() {}

    @SubscribeEvent static void commands(net.neoforged.neoforge.event.RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("armor_review").requires(source->source.hasPermission(2))
            .then(Commands.literal("display").executes(ctx->display(review(ctx.getSource().getPlayerOrException()))))
            .then(Commands.literal("inspect").then(Commands.argument("sample",IntegerArgumentType.integer(0,7))
                .executes(ctx->inspect(review(ctx.getSource().getPlayerOrException()),IntegerArgumentType.getInteger(ctx,"sample")))))
            .then(Commands.literal("equip").then(Commands.argument("stage",IntegerArgumentType.integer(0,4))
                .executes(ctx->equip(review(ctx.getSource().getPlayerOrException()),IntegerArgumentType.getInteger(ctx,"stage"),Items.COPPER_INGOT,false,false))))
            .then(Commands.literal("fitted").executes(ctx->equip(review(ctx.getSource().getPlayerOrException()),4,Items.COPPER_INGOT,true,false)))
            .then(Commands.literal("palette").executes(ctx->equip(review(ctx.getSource().getPlayerOrException()),4,Items.IRON_INGOT,true,false)))
            .then(Commands.literal("worn").executes(ctx->equip(review(ctx.getSource().getPlayerOrException()),4,Items.NETHERITE_INGOT,true,true)))
            .then(Commands.literal("defense").executes(ctx->SkillTreeMenu.open(review(ctx.getSource().getPlayerOrException()),SkillTrees.Skill.DEFENSE)?1:0)));
    }

    private static ServerPlayer review(ServerPlayer player) throws CommandSyntaxException {
        require(Boolean.getBoolean("copperline.armorReview"),"Start the test client with -Dcopperline.armorReview=true.");
        require(player.server.isSingleplayer()&&!player.server.isDedicatedServer()
                &&player.server.isSingleplayerOwner(player.getGameProfile())
                &&WORLD_NAME.equals(player.server.getWorldData().getLevelName()),
            "Use this helper only as the owner of the integrated world named exactly '"+WORLD_NAME+"'.");
        return player;
    }

    private static Item item(EquipmentSlot slot) {
        return switch(slot) {
            case HEAD -> EquipmentContent.HELMET.get();
            case CHEST -> EquipmentContent.CHEST.get();
            case LEGS -> EquipmentContent.LEGS.get();
            case FEET -> EquipmentContent.BOOTS.get();
            default -> throw new IllegalArgumentException("Not an armor slot");
        };
    }

    /** Uses production investments and fitting plans; XP/stock are deliberately supplied by this QA command. */
    static ItemStack sample(EquipmentSlot slot,int stage,Item material,boolean fitted,boolean worn) {
        var stack=new ItemStack(item(slot));
        EquipmentProgress.experience(stack,"Protection",(int)EquipmentProgress.experienceForRank(stage*3));
        if(material!=Items.COPPER_INGOT) {
            var core=OmniMaterial.of(material);
            int units=core==null||core.core().isEmpty()?0:core.core().get().units();
            for(int i=0;i<units;i++)stack=EquipmentProgress.plan(stack,new ItemStack(material,64),true).result();
        }
        if(fitted)for(var fitting:List.of(EquipmentContent.PLATE.get(),EquipmentContent.PLATE.get(),
                EquipmentContent.DAMPER.get(),EquipmentContent.DAMPER.get(),EquipmentContent.LINING.get()))
            stack=EquipmentProgress.plan(stack,new ItemStack(fitting),false).result();
        if(worn)stack.setDamageValue(stack.getMaxDamage()-1);
        return stack;
    }

    private static int display(ServerPlayer player) throws CommandSyntaxException {
        var level=player.server.getLevel(Level.OVERWORLD);require(level!=null,"The review Overworld is unavailable.");
        player.closeContainer();
        // One bounded, repeatable platform, in this exact disposable world. Remove only our tagged entities.
        for(var entity:level.getEntitiesOfClass(Entity.class,new AABB(-4,200,-10,26,208,8),e->e.getTags().contains(TAG)))entity.discard();
        for(var pos:BlockPos.betweenClosed(ORIGIN.offset(-3,0,-9),ORIGIN.offset(24,0,6)))level.setBlockAndUpdate(pos,Blocks.SMOOTH_STONE.defaultBlockState());
        for(var pos:BlockPos.betweenClosed(ORIGIN.offset(-3,1,-3),ORIGIN.offset(24,5,6)))level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
        level.setDayTime(6000);
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,player.server);
        level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false,player.server);
        level.setWeatherParameters(6000,0,false,false);
        for(int i=0;i<8;i++) {
            int stage=Math.min(i,4);boolean fitted=i>=5;
            Item material=i==6?Items.IRON_INGOT:i==7?Items.NETHERITE_INGOT:Items.COPPER_INGOT;
            int x=i*3;
            level.setBlockAndUpdate(ORIGIN.offset(x,1,2),Blocks.POLISHED_DEEPSLATE.defaultBlockState());
            var stand=new ArmorStand(level,x+.5,202,2.5);stand.setYRot(180);stand.setYBodyRot(180);
            stand.setShowArms(true);stand.setNoBasePlate(true);stand.setNoGravity(true);stand.setInvulnerable(true);
            stand.setLeftArmPose(new Rotations(-6,0,-9));stand.setRightArmPose(new Rotations(6,0,9));
            stand.setHeadPose(new Rotations(0,i==6?-12:0,0));stand.addTag(TAG);
            for(var slot:SLOTS)stand.setItemSlot(slot,sample(slot,stage,material,fitted,false));
            String name=i<5?"Mark "+new String[]{"I","II","III","IV","V"}[i]
                :i==5?"Mark V · fitted copper":i==6?"Mark V · fitted iron":"Mark V · fitted netherite";
            stand.setCustomName(Component.literal(name));stand.setCustomNameVisible(true);
            require(level.addFreshEntity(stand),"Could not add review mannequin "+i);
        }
        equip(player,0,Items.COPPER_INGOT,false,false);
        player.teleportTo(level,6.5,201,-6.5,0,-7);
        player.sendSystemMessage(Component.literal("ARMOR REVIEW: eight supplied mannequins at y=202; five copper Mark I–V stages, "
            +"then fitted copper, iron and netherite. Use /armor_review inspect 0–7 for a close view. These are explicit QA samples."));
        return 1;
    }

    private static int inspect(ServerPlayer player,int sample) throws CommandSyntaxException {
        var level=player.server.getLevel(Level.OVERWORLD);require(level!=null,"The review Overworld is unavailable.");
        player.closeContainer();player.teleportTo(level,sample*3+.5,201,-1.6,0,-11);return 1;
    }

    private static int equip(ServerPlayer player,int stage,Item material,boolean fitted,boolean worn) {
        player.closeContainer();
        for(var slot:SLOTS)player.setItemSlot(slot,sample(slot,stage,material,fitted,worn));
        for(int i=0;i<5;i++)player.getInventory().setItem(i,sample(EquipmentSlot.HEAD,i,Items.COPPER_INGOT,false,false));
        player.getInventory().setItem(5,sample(EquipmentSlot.CHEST,4,Items.COPPER_INGOT,true,false));
        player.getInventory().setItem(6,sample(EquipmentSlot.LEGS,4,Items.IRON_INGOT,true,false));
        player.getInventory().setItem(7,sample(EquipmentSlot.FEET,4,Items.NETHERITE_INGOT,true,true));
        player.getInventory().setItem(8,ItemStack.EMPTY);player.getInventory().selected=8;
        var belt=new ItemStack(BeltContent.BELT.get());
        BeltContent.install(belt,new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        BeltContent.install(belt,new ItemStack(BeltContent.MAGNET.get()));
        BeltContent.install(belt,new ItemStack(BeltContent.FOCUSED.get()));
        if(ModList.get().isLoaded("curios")) {
            var inventory=top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElse(null);
            var handler=inventory==null?null:inventory.getStacksHandler("belt").orElse(null);
            if(handler!=null&&handler.getStacks().getSlots()>0){handler.getStacks().setStackInSlot(0,belt);handler.getRenders().set(0,true);}
        }
        player.getInventory().setItem(9,new ItemStack(BeltContent.BELT.get()));
        player.getInventory().setItem(10,new ItemStack(BeltContent.MAGNET.get()));
        player.getInventory().setItem(11,new ItemStack(BeltContent.FOCUSED.get()));
        player.getInventory().setItem(12,new ItemStack(BeltContent.RESONANT.get()));
        player.getInventory().setItem(13,new ItemStack(EquipmentContent.LINING.get()));
        player.getInventory().setItem(14,new ItemStack(EquipmentContent.DAMPER.get()));
        player.getInventory().setItem(15,new ItemStack(EquipmentContent.PLATE.get()));
        player.getInventory().setChanged();player.inventoryMenu.broadcastChanges();
        player.sendSystemMessage(Component.literal("ARMOR REVIEW: supplied "+EquipmentProgress.stageName(player.getItemBySlot(EquipmentSlot.CHEST))
            +" suit, "+(fitted?"five fittings per piece":"plain fittings")+", and a Curios work belt. Hotbar holds stage/icon comparisons."));
        return 1;
    }

    private static void require(boolean condition,String message) throws CommandSyntaxException {
        if(!condition)throw new SimpleCommandExceptionType(Component.literal(message)).create();
    }
}
