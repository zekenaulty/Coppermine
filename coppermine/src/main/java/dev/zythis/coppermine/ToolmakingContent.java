package dev.zythis.coppermine;

import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;

/**
 * The Omni-Tool and the Toolmaking Module it is developed at: the tool, its components, its repair recipe, the
 * {@code coppermine:omni_material} data map ({@link OmniMaterial}) and the module's screen.
 */
public final class ToolmakingContent {
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(Registries.ITEM,"coppermine");
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS=DeferredRegister.create(Registries.DATA_COMPONENT_TYPE,"coppermine");
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"coppermine");
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS=DeferredRegister.create(Registries.RECIPE_SERIALIZER,"coppermine");
    private ToolmakingContent(){}

    public static final DeferredHolder<DataComponentType<?>,DataComponentType<UUID>> OMNI_ID=COMPONENTS.register("omni_id",
        ()->DataComponentType.<UUID>builder().persistent(UUIDUtil.CODEC).networkSynchronized(UUIDUtil.STREAM_CODEC).build());
    public static final DeferredHolder<DataComponentType<?>,DataComponentType<Item>> OMNI_CORE=COMPONENTS.register("omni_core",
        ()->DataComponentType.<Item>builder().persistent(BuiltInRegistries.ITEM.byNameCodec()).networkSynchronized(ByteBufCodecs.registry(Registries.ITEM)).build());
    public static final DeferredHolder<DataComponentType<?>,DataComponentType<OmniTool.Mode>> OMNI_MODE=COMPONENTS.register("omni_mode",
        ()->DataComponentType.<OmniTool.Mode>builder().persistent(OmniTool.Mode.CODEC).networkSynchronized(ByteBufCodecs.fromCodec(OmniTool.Mode.CODEC)).build());
    public static final DeferredHolder<DataComponentType<?>,DataComponentType<OmniTool.Experience>> OMNI_XP=COMPONENTS.register("omni_xp",
        ()->DataComponentType.<OmniTool.Experience>builder().persistent(OmniTool.Experience.CODEC).networkSynchronized(ByteBufCodecs.fromCodec(OmniTool.Experience.CODEC)).build());
    public static final DeferredHolder<DataComponentType<?>,DataComponentType<OmniTool.Upgrades>> OMNI_UPGRADES=COMPONENTS.register("omni_upgrades",
        ()->DataComponentType.<OmniTool.Upgrades>builder().persistent(OmniTool.Upgrades.CODEC).networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(OmniTool.Upgrades.CODEC)).build());

    /** Conduit settings an Omni-Tool copied (#231). */
    public static final DeferredHolder<DataComponentType<?>,DataComponentType<ConduitClipboard.Clip>> CONDUIT_CLIP=COMPONENTS.register("conduit_clip",
        ()->DataComponentType.<ConduitClipboard.Clip>builder().persistent(ConduitClipboard.Clip.CODEC).networkSynchronized(ConduitClipboard.Clip.STREAM_CODEC).build());

    public static final DeferredHolder<Item,StationModule.ModuleItem> MODULE=ITEMS.register("toolmaking_module",()->new StationModule.ModuleItem(StationModule.TOOLMAKING));
    public static final DeferredHolder<Item,OmniTool> OMNI_TOOL=ITEMS.register("omni_tool",OmniTool::new);
    public static final DeferredHolder<Item,Item> IMPACT_HEAD=ITEMS.register("impact_head",ToolFitting::new);
    public static final DeferredHolder<Item,Item> COUNTERWEIGHT_GRIP=ITEMS.register("counterweight_grip",ToolFitting::new);
    public static final DeferredHolder<Item,Item> TOOL_DRIVE_BEARING=ITEMS.register("tool_drive_bearing",ToolFitting::new);
    public static final DeferredHolder<Item,Item> SAW_ARBOR=ITEMS.register("saw_arbor",ToolFitting::new);
    public static final DeferredHolder<Item,Item> CLOCKWORK_BLADE=ITEMS.register("clockwork_blade",ToolFitting::new);

    private static final class ToolFitting extends Item {
        ToolFitting(){ super(new Item.Properties()); }
        @Override public void appendHoverText(ItemStack stack, TooltipContext ctx, java.util.List<Component> lines, TooltipFlag flag){
            var entry=OmniTreatment.of(stack);
            if(entry!=null) lines.add(Component.translatable("treatment.coppermine."+entry.treatment().getSerializedName()+".hint"));
            lines.add(Component.translatable("item.coppermine.tool_fitting.install").withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }
    public static final DeferredHolder<RecipeSerializer<?>,RecipeSerializer<OmniRepairRecipe>> REPAIR=SERIALIZERS.register("omni_tool_repair",
        ()->new SimpleCraftingRecipeSerializer<>(OmniRepairRecipe::new));

    public static final DeferredHolder<MenuType<?>,MenuType<ToolmakingMenu>> MENU=MENUS.register("toolmaking",()->IMenuTypeExtension.create(ToolmakingMenu::new));

    static void register(IEventBus bus){
        ITEMS.register(bus);COMPONENTS.register(bus);MENUS.register(bus);SERIALIZERS.register(bus);
        bus.addListener((RegisterDataMapTypesEvent e)->{e.register(OmniMaterial.MAP);e.register(OmniTreatment.MAP);e.register(WorkshopRecipePolicy.MAP);});
        bus.addListener(ToolmakingContent::creative);
        NeoForge.EVENT_BUS.addListener(ToolmakingContent::wornOutStrikesBare);
        NeoForge.EVENT_BUS.addListener(ToolmakingContent::noMerging);
        // Before the skills clear their placement flags at the start of a break.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,ToolmakingContent::breaking);
    }
    /** Open the toolmaking screen of the station that owns {@code table}. */
    public static void open(ServerPlayer p,ProjectTableEntity table){
        if(table==null||table.isRemoved()||!table.stillValid(p)||!table.canOpen(p))return;
        var pos=table.getBlockPos();
        p.openMenu(new StationMenuProvider((id,inv,user)->new ToolmakingMenu(id,inv,table),Component.translatable("gui.coppermine.toolmaking")),pos);
    }
    /** A worn-out tool hits like a fist. */
    private static void wornOutStrikesBare(ItemAttributeModifierEvent e){
        if(OmniTool.broken(e.getItemStack()))e.removeModifier(Attributes.ATTACK_DAMAGE,Item.BASE_ATTACK_DAMAGE_ID);
    }
    /** Two Omni-Tools never merge at an anvil: the second one's history would be lost. */
    private static void noMerging(AnvilUpdateEvent e){
        if(OmniTool.is(e.getLeft())&&OmniTool.is(e.getRight()))e.setCanceled(true);
    }
    private static void breaking(BlockEvent.BreakEvent e){
        if(e.getLevel() instanceof ServerLevel l&&OmniTool.is(e.getPlayer().getMainHandItem()))OmniTool.breaking(l,e.getPos());
    }
    static void treatedDrops(net.neoforged.neoforge.event.level.BlockDropsEvent e){
        if(e.isCanceled()||!OmniTool.usable(e.getTool()))return;
        OmniTool.treatDrops(e.getTool(),e.getLevel(),e.getBreaker(),e.getDrops());
    }
    private static void creative(BuildCreativeModeTabContentsEvent e){
        if(e.getTabKey()==CreativeModeTabs.FUNCTIONAL_BLOCKS)e.accept(MODULE.get());
        if(e.getTabKey()==CreativeModeTabs.TOOLS_AND_UTILITIES){
            e.accept(OMNI_TOOL.get());e.accept(IMPACT_HEAD.get());e.accept(COUNTERWEIGHT_GRIP.get());e.accept(TOOL_DRIVE_BEARING.get());e.accept(SAW_ARBOR.get());e.accept(CLOCKWORK_BLADE.get());
        }
    }
}
