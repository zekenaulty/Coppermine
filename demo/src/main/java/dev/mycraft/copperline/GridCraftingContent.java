package dev.mycraft.copperline;

import com.simibubi.create.AllBlocks;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The Mechanical Crafting Module: a crafting grid on the Advanced Refinery, as large as the Mechanical Crafters fed into
 * it allow. Players use it from its own screen; golems at the refinery plan with it like a crafting table.
 */
public final class GridCraftingContent {
    private GridCraftingContent(){}
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(Registries.ITEM,"mycraft");
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"mycraft");
    public static final DeferredHolder<Item,StationModule.ModuleItem> MODULE=ITEMS.register("mechanical_crafting_module",()->new StationModule.ModuleItem(StationModule.MECHANICAL_CRAFTING));
    public static final DeferredHolder<MenuType<?>,MenuType<GridCraftingMenu>> MENU=MENUS.register("crafting_grid",()->IMenuTypeExtension.create(GridCraftingMenu::new));
    static void register(IEventBus bus){
        ITEMS.register(bus);MENUS.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent e)->{if(e.getTabKey()==CreativeModeTabs.FUNCTIONAL_BLOCKS)e.accept(MODULE.get());});
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH,GridCraftingContent::feed);
    }
    public static void open(ServerPlayer p,AdvancedRefineryEntity e){
        p.openMenu(new SimpleMenuProvider((id,inv,user)->new GridCraftingMenu(id,inv,e),Component.translatable("gui.mycraft.crafting_grid")),e.getBlockPos());
    }
    /** Crouch-use a stack of Mechanical Crafters on a refinery with the module to feed it as many as fit. */
    private static void feed(PlayerInteractEvent.RightClickBlock event){
        var held=event.getItemStack();
        if(!event.getEntity().isShiftKeyDown()||!AllBlocks.MECHANICAL_CRAFTER.isIn(held)||event.getUseItem()==TriState.FALSE)return;
        if(!(event.getLevel().getBlockEntity(event.getPos()) instanceof AdvancedRefineryEntity refinery))return;
        if(!refinery.gridFitted()){
            // Leave ordinary placement alone; just say what the crafters are for.
            if(event.getEntity() instanceof ServerPlayer p)p.displayClientMessage(Component.translatable("message.mycraft.crafting_grid.needs_module"),true);
            return;
        }
        event.setCanceled(true);event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        if(!(event.getEntity() instanceof ServerPlayer p))return;
        if(!p.canInteractWithBlock(event.getPos(),0)||!IntegrationContent.mayModify(p,event.getPos(),event.getHand())||!refinery.table().canOpen(p)){
            p.displayClientMessage(Component.translatable("message.mycraft.station_module.denied"),true);return;
        }
        int fed=refinery.feedCrafters(held.getCount());
        if(fed<=0){p.displayClientMessage(Component.translatable("message.mycraft.crafting_grid.full",refinery.crafters()),true);return;}
        if(!p.getAbilities().instabuild)held.shrink(fed);
        event.getLevel().playSound(null,event.getPos(),net.minecraft.sounds.SoundEvents.ANVIL_USE,net.minecraft.sounds.SoundSource.BLOCKS,.4f,1.4f);
        int n=refinery.gridSize(),next=GridCrafting.crafters(n+1);
        p.displayClientMessage(n>=CopperlineConfig.gridMax()?Component.translatable("message.mycraft.crafting_grid.max",n,n,refinery.crafters())
            :Component.translatable("message.mycraft.crafting_grid.fed",n,n,refinery.crafters(),next-refinery.crafters(),n+1,n+1),true);
    }
}
