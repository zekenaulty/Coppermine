package dev.zythis.coppermine;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CoordinatorContent {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "coppermine");
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, "coppermine");
    public static final DeferredHolder<Item, StationModule.ModuleItem> MODULE = ITEMS.register("workshop_coordinator",
        () -> new StationModule.ModuleItem(StationModule.COORDINATOR));
    /** Adds {@link WorkshopCoordinator#PER_LEDGER} orders to an Advanced Refinery's order book, up to three. */
    public static final DeferredHolder<Item, Item> LEDGER = ITEMS.register("order_ledger", () -> new Item(new Item.Properties().stacksTo(16)) {
        @Override public void appendHoverText(net.minecraft.world.item.ItemStack stack, TooltipContext context,
                                              java.util.List<Component> lines, net.minecraft.world.item.TooltipFlag flag) {
            lines.add(Component.translatable("item.coppermine.order_ledger.hint",
                WorkshopCoordinator.PER_LEDGER, WorkshopCoordinator.MAX_LEDGERS, WorkshopCoordinator.LIMIT)
                .withStyle(net.minecraft.ChatFormatting.GRAY));
            lines.add(Component.translatable("item.coppermine.order_ledger.install").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        }
    });
    public static final DeferredHolder<MenuType<?>, MenuType<CoordinatorMenu>> MENU = MENUS.register("workshop_coordinator",
        () -> IMenuTypeExtension.create(CoordinatorMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<BeltDockMenu>> DOCKS = MENUS.register("belt_golems",
        () -> IMenuTypeExtension.create(BeltDockMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<WorkshopRequestMenu>> REQUEST = MENUS.register("workshop_request",
        () -> IMenuTypeExtension.create(WorkshopRequestMenu::new));

    static void register(IEventBus bus) {
        ITEMS.register(bus);
        MENUS.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) { event.accept(MODULE.get()); event.accept(LEDGER.get()); }
        });
        bus.addListener((RegisterPayloadHandlersEvent event) -> {
            var registrar = event.registrar("1");
            registrar.playToServer(CommissionSession.Choice.TYPE, CommissionSession.Choice.CODEC, CommissionSession.Choice::handle);
            registrar.playToServer(CoordinatorMenu.Edit.TYPE, CoordinatorMenu.Edit.CODEC, CoordinatorMenu.Edit::handle);
            registrar.playToClient(CoordinatorMenu.View.TYPE, CoordinatorMenu.View.CODEC, CoordinatorMenu.View::handle);
            registrar.playToServer(WorkshopRequestMenu.Pick.TYPE, WorkshopRequestMenu.Pick.CODEC, WorkshopRequestMenu.Pick::handle);
        });
    }

    static boolean open(ServerPlayer player, ProjectTableEntity station) {
        return open(player,station,net.minecraft.world.item.ItemStack.EMPTY);
    }
    static boolean open(ServerPlayer player,ProjectTableEntity station,net.minecraft.world.item.ItemStack target){
        var pos = station.getBlockPos();
        if(station.docks()!=null){
            if(!station.docks().valid(player)||!player.containerMenu.getCarried().isEmpty())return false;
            return player.openMenu(new StationMenuProvider((id,inv,p)->new CoordinatorMenu(id,inv,pos,station,true,target),
                Component.literal("Golem orders")),buf->{buf.writeBlockPos(pos);buf.writeBoolean(true);
                net.minecraft.world.item.ItemStack.OPTIONAL_STREAM_CODEC.encode(buf,target);}).isPresent();
        }
        if(station.portable())return false;
        if (ProjectTableEntity.at(player.level(), pos) != station || !station.hasModule(StationModule.COORDINATOR)
                || !station.canOpen(player) || !player.canInteractWithBlock(pos, 0)) return false;
        return player.openMenu(new StationMenuProvider((id, inv, p) -> new CoordinatorMenu(id, inv, pos, station),
            Component.translatable("gui.coppermine.coordinator")), pos).isPresent();
    }

    private CoordinatorContent() {}
}
