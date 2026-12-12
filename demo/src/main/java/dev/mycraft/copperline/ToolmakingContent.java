package dev.mycraft.copperline;

import com.simibubi.create.content.processing.sequenced.SequencedAssemblyItem;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;

/**
 * The Toolmaking Module and everything it works with: tool parts, the modular pickaxe, axe and hoe, and the screen.
 *
 * <p>Parts come from Create's own machines: heads by sequenced assembly (sheet, ingots, a press, a saw), handles and
 * bindings by cutting. The module assembles them into tools, swaps parts and repairs with the head's metal. Which item
 * is a part, and its stats, is the {@code mycraft:tool_part} data map ({@link ToolPart}).
 */
public final class ToolmakingContent {
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(Registries.ITEM,"mycraft");
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS=DeferredRegister.create(Registries.DATA_COMPONENT_TYPE,"mycraft");
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"mycraft");
    private ToolmakingContent(){}

    public static final DeferredHolder<DataComponentType<?>,DataComponentType<ModularTools.Parts>> PARTS=COMPONENTS.register("tool_parts",
        ()->DataComponentType.<ModularTools.Parts>builder().persistent(ModularTools.Parts.CODEC).networkSynchronized(ModularTools.Parts.STREAM).build());

    public static final DeferredHolder<Item,StationModule.ModuleItem> MODULE=ITEMS.register("toolmaking_module",()->new StationModule.ModuleItem(StationModule.TOOLMAKING));
    public static final DeferredHolder<Item,ModularTools.Pickaxe> PICKAXE=ITEMS.register("modular_pickaxe",ModularTools.Pickaxe::new);
    public static final DeferredHolder<Item,ModularTools.Axe> AXE=ITEMS.register("modular_axe",ModularTools.Axe::new);
    public static final DeferredHolder<Item,ModularTools.Hoe> HOE=ITEMS.register("modular_hoe",ModularTools.Hoe::new);
    /** The transitional item for every head's sequenced assembly. */
    public static final DeferredHolder<Item,SequencedAssemblyItem> UNFINISHED_HEAD=ITEMS.register("unfinished_tool_head",()->new SequencedAssemblyItem(new Item.Properties().stacksTo(1)));

    public static final List<String> METALS=List.of("iron","bronze");
    public static final List<DeferredHolder<Item,ModularTools.PartItem>> HEADS=new ArrayList<>(),HANDLES=new ArrayList<>(),BINDINGS=new ArrayList<>();
    static{
        for(var metal:METALS)for(var kind:ToolPart.Kind.values())HEADS.add(part(metal+"_"+kind.getSerializedName()+"_head"));
        HANDLES.add(part("wooden_tool_handle"));
        BINDINGS.add(part("copper_binding"));BINDINGS.add(part("bronze_binding"));
    }
    private static DeferredHolder<Item,ModularTools.PartItem> part(String id){return ITEMS.register(id,ModularTools.PartItem::new);}

    public static final DeferredHolder<MenuType<?>,MenuType<ToolmakingMenu>> MENU=MENUS.register("toolmaking",()->IMenuTypeExtension.create(ToolmakingMenu::new));

    static void register(IEventBus bus){
        ITEMS.register(bus);COMPONENTS.register(bus);MENUS.register(bus);
        bus.addListener((RegisterDataMapTypesEvent e)->e.register(ToolPart.MAP));
        bus.addListener(ToolmakingContent::creative);
    }
    /** Open the toolmaking screen of the station that owns {@code table}. */
    public static void open(ServerPlayer p,ProjectTableEntity table){
        var pos=table.getBlockPos();
        p.openMenu(new SimpleMenuProvider((id,inv,user)->new ToolmakingMenu(id,inv,table),Component.translatable("gui.mycraft.toolmaking")),pos);
    }
    /** Every tool the registered parts can make, wooden handle first, one per head and binding. */
    public static List<ItemStack> catalogue(){
        var out=new ArrayList<ItemStack>();
        for(var head:HEADS)for(var binding:BINDINGS){
            var tool=ModularTools.assemble(new ItemStack(head.get()),new ItemStack(HANDLES.getFirst().get()),new ItemStack(binding.get()));
            if(!tool.isEmpty())out.add(tool);
        }
        return out;
    }
    private static void creative(BuildCreativeModeTabContentsEvent e){
        if(e.getTabKey()==CreativeModeTabs.FUNCTIONAL_BLOCKS)e.accept(MODULE.get());
        if(e.getTabKey()==CreativeModeTabs.INGREDIENTS){
            for(var l:List.of(HEADS,HANDLES,BINDINGS))for(var h:l)e.accept(h.get());
        }
        if(e.getTabKey()==CreativeModeTabs.TOOLS_AND_UTILITIES){
            var made=catalogue();
            if(made.isEmpty())for(var t:List.of(PICKAXE,AXE,HOE))e.accept(t.get());
            for(var t:made)e.accept(t);
        }
    }
}
