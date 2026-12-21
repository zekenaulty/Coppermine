package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * A capability fitted to a work station. Stations compose: a Project Table holds its modules, an Advanced Refinery
 * embeds that same table, so everything fitted to a table keeps working when it is upgraded in place, and golems at
 * either station use the same abilities.
 *
 * <p>Crouch-use a module item on a Project Table or Advanced Refinery to fit it. Reset returns it.
 */
public enum StationModule {
    /** Develop an Omni-Tool at the table: mend it, invest materials, reforge its core, add tilling and shearing. Lets an Artisan Golem mend tools. */
    TOOLMAKING("toolmaking",false),
    /**
     * A crafting grid as large as the Mechanical Crafters fed into the refinery allow, for Create's mechanical crafting
     * recipes. Crafters need rotation, so it fits an Advanced Refinery only.
     */
    MECHANICAL_CRAFTING("mechanical_crafting",true),
    COORDINATOR("coordinator",false),
    TRANSIT("transit",false),
    SURVEY_RECEIVER("survey_receiver",false);

    public final String id;
    /** Needs a powered station: refused by a plain Project Table. */
    public final boolean refineryOnly;
    StationModule(String id,boolean refineryOnly){this.id=id;this.refineryOnly=refineryOnly;}
    public static StationModule of(ItemStack s){return s.getItem() instanceof ModuleItem m?m.kind:null;}

    public static final class ModuleItem extends Item {
        public final StationModule kind;
        public ModuleItem(StationModule kind){super(new Item.Properties().stacksTo(1));this.kind=kind;}
        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag){
            super.appendHoverText(stack,context,lines,flag);
            if(kind==TRANSIT){lines.add(Component.translatable("tooltip.coppermine.transit_node.summary").withStyle(ChatFormatting.GRAY));return;}
            lines.add(Component.translatable("item.coppermine.station_module.hint").withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable(getDescriptionId()+".hint").withStyle(ChatFormatting.GRAY));
        }
    }

    @EventBusSubscriber(modid="coppermine")
    public static final class Installer {
        private Installer(){}
        @SubscribeEvent(priority=EventPriority.HIGH)
        static void fit(PlayerInteractEvent.RightClickBlock event){
            var held=event.getItemStack();var kind=of(held);
            if(kind==null||kind==TRANSIT||!event.getEntity().isShiftKeyDown()||event.getUseItem()==TriState.FALSE)return;
            var table=ProjectTableEntity.at(event.getLevel(),event.getPos());if(table==null)return;
            event.setCanceled(true);event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
            if(!(event.getEntity() instanceof ServerPlayer p))return;
            if(!p.canInteractWithBlock(event.getPos(),0)||!IntegrationContent.mayModify(p,event.getPos(),event.getHand())||!table.canOpen(p)){
                p.displayClientMessage(Component.translatable("message.coppermine.station_module.denied"),true);return;
            }
            if(kind.refineryOnly&&!(event.getLevel().getBlockEntity(event.getPos()) instanceof AdvancedRefineryEntity)){
                p.displayClientMessage(Component.translatable("message.coppermine.station_module.refinery_only",held.getHoverName()),true);return;
            }
            if(!table.installModule(held)){p.displayClientMessage(Component.translatable("message.coppermine.station_module.already",held.getHoverName()),true);return;}
            if(!p.getAbilities().instabuild)held.shrink(1);
            event.getLevel().playSound(null,event.getPos(),net.minecraft.sounds.SoundEvents.SMITHING_TABLE_USE,net.minecraft.sounds.SoundSource.BLOCKS,.8f,1.1f);
            p.displayClientMessage(Component.translatable("message.coppermine.station_module.fitted",held.getHoverName()),true);
        }
    }
}
