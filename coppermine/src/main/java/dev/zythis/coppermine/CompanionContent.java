package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

@EventBusSubscriber(modid = "coppermine")
public final class CompanionContent {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, "coppermine");
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("coppermine");
    private static final DeferredRegister<net.minecraft.world.inventory.MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU,"coppermine");
    public static final Supplier<net.minecraft.world.inventory.MenuType<CompanionMenu>> MENU = MENUS.register("companion",
            () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(CompanionMenu::new));
    public static final Supplier<EntityType<CompanionGolem>> TYPE = ENTITIES.register("companion_golem",
            () -> EntityType.Builder.<CompanionGolem>of(CompanionGolem::new, MobCategory.MISC)
                    .sized(.55f, .78f).clientTrackingRange(8).updateInterval(2).build("coppermine:companion_golem"));
    public static final Supplier<Item> COMPANION = ITEMS.register("companion_golem", CompanionItem::new);
    public static final Supplier<Item> RADIO = ITEMS.register("golem_radio", RadioItem::new);
    public static final Supplier<Item> RECEIVER = ITEMS.register("survey_receiver",
            () -> new StationModule.ModuleItem(StationModule.SURVEY_RECEIVER));
    public static final Supplier<Item> ROTOR = ITEMS.register("companion_rotor", RotorItem::new);
    public static final Supplier<Item> CARGO_RACK = ITEMS.register("companion_cargo_rack", () -> new Item(new Item.Properties()));

    private CompanionContent() {}

    static void register(IEventBus bus) {
        ENTITIES.register(bus);
        ITEMS.register(bus);
        MENUS.register(bus);
        bus.addListener(CompanionMenu::registerPocketGuide);
        bus.addListener((EntityAttributeCreationEvent event) -> event.put(TYPE.get(),
                MobileGolem.attributes().add(Attributes.FOLLOW_RANGE, 16).add(Attributes.ATTACK_DAMAGE, 4).build()));
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() != CreativeModeTabs.FUNCTIONAL_BLOCKS) return;
            event.accept(COMPANION.get());
            event.accept(RADIO.get());
            event.accept(RECEIVER.get());
            event.accept(ROTOR.get());
            event.accept(CARGO_RACK.get());
        });
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void assistDrops(BlockDropsEvent event) {
        if (!(event.getBreaker() instanceof ServerPlayer player) || player.isCreative() || event.getDrops().isEmpty()) return;
        var companions = event.getLevel().getEntitiesOfClass(CompanionGolem.class,
                player.getBoundingBox().inflate(10), golem -> golem.assists(player));
        if (companions.isEmpty()) return;
        for (var drop : event.getDrops()) drop.getPersistentData().putUUID(CompanionGolem.ASSIST_DROP, player.getUUID());
    }

    // Create's ItemUseOverrides turns the crank at NORMAL, before OmniTool.onItemUseFirst can assign it.
    @SubscribeEvent(priority = EventPriority.HIGH)
    static void linkHandCrank(PlayerInteractEvent.RightClickBlock event) {
        var player = event.getEntity();
        var pos = event.getPos();
        if (!player.isShiftKeyDown() || !OmniTool.is(event.getItemStack()) || player.isSpectator()
                || OmniWrench.ctrlDown(player) || !event.getLevel().isLoaded(pos)
                || !AllBlocks.HAND_CRANK.has(event.getLevel().getBlockState(pos))) return;

        // Only the server knows the selection. Suppress a predicted reverse, but let Create
        // handle an ordinary unselected turn on the server.
        if (player instanceof ServerPlayer owner && CompanionWork.selected(owner) == null) return;
        var result = InteractionResult.FAIL;
        if (event.getUseBlock() != TriState.FALSE && event.getUseItem() != TriState.FALSE) {
            if (event.getLevel().isClientSide) result = InteractionResult.SUCCESS;
            // Check interaction here as well as the separate edit permission checked by assign.
            else if (player instanceof ServerPlayer owner && owner.canInteractWithBlock(pos, 0)
                    && Copperline.canUse(owner, pos, event.getHand()))
                result = CompanionWork.assign(new UseOnContext(owner, event.getHand(), event.getHitVec()));
        }
        event.setCancellationResult(result);
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void workerRadio(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getItemStack().is(RADIO.get()) || !event.getEntity().isShiftKeyDown()
                || event.getUseItem() == TriState.FALSE || event.getUseBlock() == TriState.FALSE
                || !(event.getLevel().getBlockEntity(event.getPos()) instanceof AbstractMechanicalGolemEntity dock)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!player.canInteractWithBlock(event.getPos(), 0)
                || !IntegrationContent.mayModify(player, event.getPos(), event.getHand())
                || !dock.mobility.installRadio(player, event.getItemStack())) {
            Copperline.say(player, "Use a paired radio on a docked worker you operate.");
        }
    }

    private static final class CompanionItem extends Item {
        private CompanionItem() { super(new Item.Properties().stacksTo(1)); }

        @Override public void onDestroyed(ItemEntity entity, DamageSource source) {
            CompanionRecovery.markDestroyed(entity);
        }

        @Override public InteractionResult useOn(UseOnContext context) {
            if (context.getLevel().isClientSide()) return InteractionResult.SUCCESS;
            if (!(context.getPlayer() instanceof ServerPlayer player) || !(context.getLevel() instanceof ServerLevel level))
                return InteractionResult.PASS;
            var pos = context.getClickedPos().relative(context.getClickedFace());
            if (!level.hasChunkAt(pos) || !IntegrationContent.mayModify(player, pos, context.getHand()))
                return InteractionResult.FAIL;
            if (!CompanionRecovery.mayDeploy(player, context.getItemInHand())) {
                Copperline.say(player, "This packed companion is bound to its owner or has already been reclaimed.");
                return InteractionResult.FAIL;
            }
            var companion = TYPE.get().create(level);
            if (companion == null) return InteractionResult.FAIL;
            companion.deploy(player, context.getItemInHand());
            var at = Vec3.atBottomCenterOf(pos);
            companion.moveTo(at.x, at.y, at.z, player.getYRot(), 0);
            if (!level.noCollision(companion) || !level.addFreshEntity(companion)) return InteractionResult.FAIL;
            CompanionRecovery.deployed(level, companion);
            if (!player.getAbilities().instabuild) context.getItemInHand().shrink(1);
            return InteractionResult.CONSUME;
        }

        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("item.coppermine.companion_golem.hint"));
            lines.add(Component.translatable("item.coppermine.companion_golem.controls"));
        }
    }

    private static final class RadioItem extends Item {
        private RadioItem() { super(new Item.Properties().stacksTo(1)); }

        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("item.coppermine.golem_radio.hint"));
            var data = stack.get(DataComponents.CUSTOM_DATA);
            if (data != null && data.copyTag().hasUUID("Receiver"))
                lines.add(Component.translatable("item.coppermine.golem_radio.paired"));
        }
    }

    private static final class RotorItem extends Item {
        private RotorItem() { super(new Item.Properties().stacksTo(1)); }

        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("item.coppermine.companion_rotor.hint"));
        }
    }
}
