package dev.zythis.coppermine;

import com.simibubi.create.api.stress.BlockStressValues;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registry, stress impact (12.0 SU/RPM), network payload, and crafting milestone for Mechanical Golems. */
public final class GolemContent {
    public static final String MADE_ASSEMBLY_GOLEM = "quarry/made_assembly_golem";
    public static final double ASSEMBLY_GOLEM_STRESS = 12.0;

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, "coppermine");
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "coppermine");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "coppermine");
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, "coppermine");
    public static final DeferredHolder<MenuType<?>,MenuType<WorkerProductionMenu>> PRODUCTION_MENU =
            MENUS.register("worker_production",()-> IMenuTypeExtension.create(WorkerProductionMenu::new));

    public static final DeferredHolder<Block, AssemblyGolemBlock> ASSEMBLY_GOLEM =
            BLOCKS.register("mechanical_assembly_golem", () -> new AssemblyGolemBlock(
                    BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK)
                            .strength(3.0f, 6.0f)
                            .sound(SoundType.COPPER)
                            .noOcclusion()
                            .lightLevel(s -> s.getValue(AbstractMechanicalGolemBlock.ACTIVE) ? 7 : 0)));

    public static final DeferredHolder<Item, BlockItem> ASSEMBLY_GOLEM_ITEM =
            ITEMS.register("mechanical_assembly_golem",
                    () -> new GolemBlockItem(ASSEMBLY_GOLEM.get()) {
                        @Override
                        public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flags) {
                            super.appendHoverText(stack, ctx, lines, flags);
                            lines.add(Component.translatable("block.coppermine.mechanical_assembly_golem.hint")
                                    .withStyle(ChatFormatting.GRAY));
                            var packed = stack.getOrDefault(FanModuleContent.CARGO.get(), CustomData.EMPTY);
                            if (!packed.isEmpty() && ctx.registries() != null) {
                                var tag = packed.copyTag();
                                if (tag.contains("TargetProduct", 10)) {
                                    ItemStack target = ItemStack.parseOptional(ctx.registries(), tag.getCompound("TargetProduct"));
                                    if (!target.isEmpty()) {
                                        lines.add(Component.literal("Assigned Target · ")
                                                .append(target.getHoverName())
                                                .withStyle(ChatFormatting.GOLD));
                                    }
                                }
                            }
                        }
                    });

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AssemblyGolemEntity>> ASSEMBLY_GOLEM_ENTITY =
            ENTITIES.register("mechanical_assembly_golem",
                    () -> BlockEntityType.Builder.of(AssemblyGolemEntity::new, ASSEMBLY_GOLEM.get()).build(null));

    public static final DeferredHolder<MenuType<?>, MenuType<AssemblyGolemMenu>> ASSEMBLY_GOLEM_MENU =
            MENUS.register("mechanical_assembly_golem", () -> IMenuTypeExtension.create(AssemblyGolemMenu::new));

    private GolemContent() {}

    static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        MENUS.register(modBus);
        modBus.addListener(GolemContent::commonSetup);
        modBus.addListener((net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent e)->e.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,ASSEMBLY_GOLEM_ENTITY.get(),(be,d)->be.workstationIntake()));
        modBus.addListener(GolemContent::payloads);
        modBus.addListener(GolemContent::creativeTab);
        NeoForge.EVENT_BUS.addListener(GolemContent::crafted);
    }

    private static void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> BlockStressValues.IMPACTS.register(ASSEMBLY_GOLEM.get(), () -> ASSEMBLY_GOLEM_STRESS));
    }

    private static void payloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(SetWorkerProductionPayload.TYPE,SetWorkerProductionPayload.CODEC,SetWorkerProductionPayload::handle);
        event.registrar("1").playToServer(
                SelectGolemTargetPayload.TYPE,
                SelectGolemTargetPayload.STREAM_CODEC,
                SelectGolemTargetPayload::handle);
    }

    private static void creativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(ASSEMBLY_GOLEM_ITEM.get());
        }
    }

    private static void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp
                && !sp.getAbilities().instabuild
                && !sp.isSpectator()
                && event.getCrafting().is(ASSEMBLY_GOLEM_ITEM.get())
                && !Copperline.has(sp, MADE_ASSEMBLY_GOLEM)) {
            Copperline.record(sp, MADE_ASSEMBLY_GOLEM);
        }
    }
}
