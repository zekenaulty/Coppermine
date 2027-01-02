package dev.zythis.coppermine;

import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class BeltContent {
    static final int[] RADII = {0, 3, 6, 10};
    private static final int FORMAT = 1;
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "coppermine");
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, "coppermine");
    public static final Supplier<Item> BELT = ITEMS.register("work_belt", () -> new AccessItem(false));
    public static final Supplier<Item> TERMINAL = ITEMS.register("belt_terminal", () -> new AccessItem(true));
    public static final Supplier<Item> RECLAMATION = ITEMS.register("reclamation_module", () -> new Item(new Item.Properties()){
        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag){
            lines.add(Component.translatable("item.coppermine.reclamation_module.hint"));
        }
    });
    public static final Supplier<Item> CHARGER = ITEMS.register("belt_charger", () -> new Item(new Item.Properties()){
        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag){
            lines.add(Component.translatable("item.coppermine.belt_charger.hint"));
        }
    });
    public static final Supplier<Item> COUPLER = ITEMS.register("solar_coupler", () -> new Item(new Item.Properties()){
        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag){
            lines.add(Component.translatable("item.coppermine.solar_coupler.hint", SolarCoupler.WATTS / 1000));
            lines.add(Component.translatable("item.coppermine.solar_coupler.needs"));
        }
    });
    static final Supplier<Item> MAGNET = ITEMS.register("belt_magnet", () -> new Item(new Item.Properties()));
    static final Supplier<Item> FOCUSED = ITEMS.register("focused_belt_magnet", () -> new Item(new Item.Properties()));
    static final Supplier<Item> RESONANT = ITEMS.register("resonant_belt_magnet", () -> new Item(new Item.Properties()));
    public static final Supplier<MenuType<BeltMenu>> MENU = MENUS.register("work_belt",
        () -> IMenuTypeExtension.create(BeltMenu::new));

    private BeltContent() {}

    static void register(IEventBus bus) {
        ITEMS.register(bus);
        MENUS.register(bus);
        BeltCharger.register(bus);
        bus.addListener((net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent event) ->
            // #250 changes the belt menu data layout and requires the client to confirm rendered pages.
            event.registrar("2").playToServer(OpenBeltPayload.TYPE, OpenBeltPayload.CODEC, OpenBeltPayload::handle)
                .playToServer(BeltSwitch.Click.TYPE, BeltSwitch.Click.CODEC, BeltSwitch.Click::handle)
                .playToServer(BeltRecipeTransfer.TYPE, BeltRecipeTransfer.CODEC, BeltRecipeTransfer::handle)
                .playToServer(BeltMenu.ViewPayload.TYPE, BeltMenu.ViewPayload.CODEC, BeltMenu.ViewPayload::handle)
                .playToClient(BeltCursorInventoryPayload.TYPE, BeltCursorInventoryPayload.CODEC, BeltCursorInventoryPayload::handle));
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, BeltContent::fit);
        NeoForge.EVENT_BUS.addListener(BeltContent::collect);
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post event) -> {
            if(event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)
                    && player.isAlive() && !player.isSpectator() && !FoldGallery.inside(player)) {
                BeltWorkshop.tick(player);
                BeltCharger.tick(player);
            }
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) -> BeltWorkshop.forget(event.getEntity()));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent event) -> BeltWorkshop.clear());
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES)
                for (var item : List.of(BELT, TERMINAL, MAGNET, FOCUSED, RESONANT, RECLAMATION, CHARGER, COUPLER)) event.accept(item.get());
        });
    }

    static ItemStack equipped(Player player) {
        return EquipmentContent.accessory(player, BELT.get());
    }

    /** The belt worn in the belt or chest slot, not one held offhand for fitting. */
    public static ItemStack worn(Player player) {
        var belt = equipped(player);
        return belt.isEmpty() || belt == player.getOffhandItem() ? ItemStack.EMPTY : belt;
    }

    /** One wearable model follows the same equipped stack used by collection and the belt menu. */
    public static boolean shouldRender(Player player) {
        return !worn(player).isEmpty() && (!ModList.get().isLoaded("curios") || EquipmentCurios.beltVisible(player));
    }

    public static int fittedMagnetTier(ItemStack belt) {
        return belt.is(BELT.get()) ? tier(read(belt)) : 0;
    }

    static void openBelt(ServerPlayer player) {
        var belt = equipped(player);
        if (belt.isEmpty()) return;
        UUID id = identify(belt);
        player.openMenu(new StationMenuProvider((container, inventory, user) ->
            new BeltMenu(container, inventory, id, null, null), Component.literal("Work Belt")), buffer -> {});
    }

    /** The inventory key and station shortcut open the worn belt without first discarding the source menu. */
    static boolean openFromInventoryKey(ServerPlayer player) {
        var source = player.containerMenu;
        boolean shortcut = source == player.inventoryMenu || source instanceof ProjectTableMenu
            || source instanceof AdvancedRefineryMenu || source instanceof ToolmakingMenu
            || source instanceof CoordinatorMenu || source instanceof StationComponentsMenu || source instanceof StationFluidsMenu || source instanceof WorkshopRequestMenu;
        if (!player.isAlive() || player.isSpectator() || !shortcut || !source.stillValid(player)
                || !source.getCarried().isEmpty() || !player.inventoryMenu.getCarried().isEmpty()) return false;
        var belt = worn(player);
        if (belt.isEmpty()) return false;
        if (BeltWorkshop.hasTable(read(belt))) {
            var work = BeltWorkshop.live(player, belt);
            if (work.table() != null) {
                if (!work.table().canOpen(player)) return false;
                work.bind(() -> equipped(player) == belt, BeltContent::openBelt);
                player.openMenu(work.table(), net.minecraft.core.BlockPos.ZERO);
                return true;
            }
        }
        openBelt(player);
        return true;
    }

    static CompoundTag read(ItemStack belt) {
        return belt.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    static void write(ItemStack belt, CompoundTag data) {
        data.putInt("BeltFormat", FORMAT);
        if (BeltWorkshop.hasTable(data)) data.putBoolean(BeltWorkshop.SOCKET, true);
        belt.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        BeltWorkshop.externalChanged(belt,data);
    }

    static UUID identify(ItemStack belt) {
        var data = read(belt);
        if (data.hasUUID("BeltId")) return data.getUUID("BeltId");
        var id = UUID.randomUUID();
        data.putUUID("BeltId", id);
        write(belt, data);
        return id;
    }

    static int pages(CompoundTag data) {
        return Math.clamp(data.getInt("Pages"), 0, ProjectTableEntity.maxPages());
    }

    static int tier(CompoundTag data) {
        return Math.clamp(data.getInt("Magnet"), 0, RADII.length - 1);
    }

    static CountedTableDrawer storage(CompoundTag data, HolderLookup.Provider lookup) {
        int depth = Math.clamp(data.getInt("Depth"), 0, StorageMatrixItem.MAX_ADDED_STACKS);
        var drawer = new CountedTableDrawer(pages(data) * ProjectTableEntity.PAGE)
            .limit(stack -> (int)Math.min(Integer.MAX_VALUE,
                (ProjectTableEntity.BASE_STACKS + (long) depth) * stack.getMaxStackSize()));
        drawer.load(data.getList("Stock", 10), lookup);
        return drawer;
    }

    static void saveStorage(ItemStack belt, CompoundTag data, CountedTableDrawer drawer, HolderLookup.Provider lookup) {
        data.put("Stock", drawer.save(lookup));
        write(belt, data);
    }

    static boolean fits(ItemStack stack) {
        return StorageTransfer.transferable(stack);
    }

    /** Inspect packed golems only for player deposits. Magnets and bulk transfers still use fits. */
    static boolean canStore(Player player, ItemStack stack) {
        boolean companion = stack.is(CompanionContent.COMPANION.get());
        if (player == null || !companion && !(stack.getItem() instanceof GolemBlockItem)) return fits(stack);
        if (!companion && !stack.has(FanModuleContent.CARGO.get())) return fits(stack);
        if (stack.getCount() != 1 || !StorageTransfer.fitsContainer(stack, true)) return false;
        if (!(player instanceof ServerPlayer server)) return player.level().isClientSide;
        CompoundTag packed;
        if (companion) {
            if (!CompanionEquipment.canWork(stack, server)) return false;
            packed = read(stack).getCompound("Workshop");
        } else {
            packed = stack.getOrDefault(FanModuleContent.CARGO.get(), CustomData.EMPTY).copyTag();
            if (!StorageTransfer.ownerAllows(server, packed.getCompound("Mobility"))) return false;
        }
        var contents = new java.util.ArrayList<ItemStack>();
        PackedContents.walk(packed, server.registryAccess(), contents);
        return contents.stream().allMatch(BeltContent::fits);
    }

    static ItemStack insert(CountedTableDrawer drawer, ItemStack stack) {
        return fits(stack) ? drawer.deposit(-1, stack, false) : stack;
    }

    /** Four witnessed marks earn one more from an equipped belt. Pickup and item transfer never trigger this. */
    static int useBonus(ServerPlayer player, ItemStack tool, int marks) {
        if (!OmniTool.usable(tool)) return 0;
        var belt = equipped(player);
        if (belt.isEmpty()) return 0;
        var data = read(belt);
        if (pages(data) == 0) return 0;
        var ledger = Copperline.child(Copperline.data(player), "BeltPractice");
        int total = Math.clamp(ledger.getInt("Remainder"), 0, 3) + marks;
        ledger.putInt("Remainder", total % 4);
        return total / 4;
    }

    /** Returns whether the tool should gather to the belt before the usual inventory fallback. */
    static boolean gather(ServerPlayer player, ItemStack tool, List<ItemEntity> drops) {
        if (!OmniTool.usable(tool) || !player.isAlive() || player.isSpectator()) return false;
        var belt = equipped(player);
        if (belt.isEmpty()) return false;
        var data = read(belt);
        if (pages(data) == 0) return false;
        var drawer = storage(data, player.registryAccess());
        boolean[] changed = {false};
        drops.removeIf(entity -> {
            var left = insert(drawer, entity.getItem());
            if (left == entity.getItem()) return false;
            changed[0] = true;
            if (left.isEmpty()) return true;
            entity.setItem(left);
            return false;
        });
        if (changed[0]) {
            saveStorage(belt, data, drawer, player.registryAccess());
            ShopDiscovery.observeBelt(player, belt);
        }
        return true;
    }

    static String install(ItemStack belt, ItemStack fitting) {
        if(fitting.is(CHARGER.get()))return BeltCharger.install(belt,fitting)?"Fitted a Belt Charger to your Work Belt.":null;
        var data = read(belt);
        int drawer = ProjectTableEntity.drawerUnits(fitting);
        if (fitting.is(FoldstoneContent.FITTING.get())) {
            if (!belt.is(BELT.get()) || BeltWorkshop.hasSocket(data)) return null;
            data.putBoolean(BeltWorkshop.SOCKET, true);
        } else if (drawer > 0) {
            int next = pages(data) + drawer;
            if (next > ProjectTableEntity.maxPages()) return null;
            data.putInt("Pages", next);
        } else if (fitting.getItem() instanceof StorageMatrixItem matrix) {
            int depth = data.getInt("Depth");
            if (pages(data) == 0 || depth < StorageMatrixItem.threshold(matrix.tier)
                    || depth >= StorageMatrixItem.threshold(matrix.tier + 1)) return null;
            data.putInt("Depth", depth + matrix.stacks);
        } else if (fitting.is(COUPLER.get())) {
            if (!BeltWorkshop.hasRefinery(data) || data.getBoolean(SolarCoupler.KEY)) return null;
            data.putBoolean(SolarCoupler.KEY, true);
        } else {
            int magnet = magnetTier(fitting);
            if (pages(data) == 0 || magnet == 0 || magnet != tier(data) + 1) return null;
            data.putInt("Magnet", magnet);
            if (magnet == 1) data.putBoolean("Pickup", true);
        }
        write(belt, data);
        return "Fitted " + fitting.getHoverName().getString() + " to your Work Belt.";
    }

    static int magnetTier(ItemStack stack) {
        if (stack.is(MAGNET.get())) return 1;
        if (stack.is(FOCUSED.get())) return 2;
        return stack.is(RESONANT.get()) ? 3 : 0;
    }

    private static void fit(PlayerInteractEvent.RightClickBlock event) {
        var player = event.getEntity();
        var fitting = event.getItemStack();
        if (!player.isShiftKeyDown() || event.getHand() != InteractionHand.MAIN_HAND
                || !player.getOffhandItem().is(BELT.get()) || event.getUseItem() == TriState.FALSE
                || event.getUseBlock() == TriState.FALSE) return;
        if (!BeltWorkshop.fitting(fitting) && magnetTier(fitting) == 0 && ProjectTableEntity.drawerUnits(fitting) == 0
                && !(fitting.getItem() instanceof StorageMatrixItem)) return;
        var table = ProjectTableEntity.at(event.getLevel(), event.getPos());
        if (table == null) return;
        if (player instanceof ServerPlayer server && table.canOpen(server) && server.canInteractWithBlock(event.getPos(), 0)
                && IntegrationContent.mayModify(server, event.getPos(), event.getHand())) {
            if(BeltWorkshop.requiresModule(fitting)&&!table.hasModule(StationModule.TOOLMAKING))
                Copperline.say(server,"The station you clicked needs its own Toolmaking Module first. Empty your offhand to fit one to it.");
            else {
                var belt=player.getOffhandItem();
                int used=BeltWorkshop.fitting(fitting)||BeltWorkshop.hasTable(read(belt))
                        &&(ProjectTableEntity.drawerUnits(fitting)>0||fitting.getItem() instanceof StorageMatrixItem)
                        ?BeltWorkshop.fit(belt,fitting,server):install(belt,fitting)!=null?1:0;
                var name=fitting.getHoverName().getString(); // before consume: an emptied stack reads "Air" (#492)
                if(used>0){
                    var paid=fitting.copyWithCount(used);
                    fitting.consume(used,player);
                    BeltWorkshop.witness(server,paid);
                }
                Copperline.say(server,used>0?"Fitted "+name+" to your Work Belt."
                        :BeltWorkshop.refusal(belt,fitting,server));
            }
        }
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        event.setCanceled(true);
    }

    static boolean accepts(CompoundTag data, ItemStack stack) {
        int mode = data.getInt("FilterMode");
        if (mode == 0) return true;
        String item = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        var filters = data.getCompound("Filter");
        boolean listed = filters.getAllKeys().stream().anyMatch(key -> filters.getString(key).equals(item));
        return mode == 1 ? listed : !listed;
    }

    static void collect(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer
                || FoldGallery.inside(player) || player.isSpectator() || !player.isAlive() || player.tickCount % 10 != 0) return;
        var belt = equipped(player);
        if (belt.isEmpty()) return;
        var data = read(belt);
        int radius = RADII[tier(data)];
        if (radius == 0 || !data.getBoolean("Pickup") || pages(data) == 0) return;
        var level = player.serverLevel();
        var drops = level.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(radius),
            item -> !item.hasPickUpDelay() && (item.getTarget() == null || item.getTarget().equals(player.getUUID()))
                && item.distanceToSqr(player) <= radius * radius && fits(item.getItem()) && accepts(data, item.getItem()));
        if (drops.isEmpty()) return;
        var drawer = storage(data, level.registryAccess());
        boolean changed = false;
        int checked = 0;
        drops.sort(java.util.Comparator.comparingDouble(item -> item.distanceToSqr(player)));
        for (var item : drops) {
            if (++checked > 24) break;
            if (!Copperline.canUse(player, item.blockPosition(), InteractionHand.MAIN_HAND)
                    || level.clip(new ClipContext(player.getEyePosition(), item.position(), ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS) continue;
            if (NeoForge.EVENT_BUS.post(new ItemEntityPickupEvent.Pre(player, item)).canPickup() == TriState.FALSE) continue;
            var original = item.getItem();
            var left = insert(drawer, original);
            if (left == original) continue;
            player.take(item, original.getCount() - left.getCount());
            item.setItem(left);
            NeoForge.EVENT_BUS.post(new ItemEntityPickupEvent.Post(player, item, original));
            if (left.isEmpty()) item.discard();
            changed = true;
        }
        if (changed) saveStorage(belt, data, drawer, level.registryAccess());
    }

    /** Open the actual equipped belt; no inventory or filter state is copied into the controller. */
    static boolean openForOmni(ServerPlayer player, ItemStack tool) {
        if (player.getMainHandItem() != tool || !OmniTool.is(tool)) return false;
        var belt = equipped(player);
        if (belt.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.coppermine.omni_tool.no_belt"),true);
            return false;
        }
        UUID beltId = identify(belt), toolId = OmniTool.identify(tool);
        BeltMenu.openWorkshopOrSupplies(player,beltId,null,InteractionHand.MAIN_HAND,toolId);
        return true;
    }

    private static final class AccessItem extends Item {
        private final boolean terminal;

        AccessItem(boolean terminal) {
            super(new Properties().stacksTo(1));
            this.terminal = terminal;
        }

        @Override public net.minecraft.world.entity.EquipmentSlot getEquipmentSlot(ItemStack stack) {
            return !terminal && !ModList.get().isLoaded("curios") ? net.minecraft.world.entity.EquipmentSlot.CHEST : null;
        }

        @Override public boolean canFitInsideContainerItems() {
            return terminal;
        }

        @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            var held = player.getItemInHand(hand);
            var belt = terminal ? equipped(player) : held;
            if (player instanceof ServerPlayer server && !server.isSpectator()) {
                if (belt.isEmpty()) Copperline.say(server, "Equip the Work Belt in the belt slot or hold it offhand.");
                else {
                    UUID id = identify(belt);
                    BeltMenu.openWorkshopOrSupplies(server,id,terminal?null:hand,terminal?hand:null,null);
                }
            }
            return InteractionResultHolder.sidedSuccess(held, level.isClientSide);
        }

        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            if (terminal) {
                lines.add(Component.literal("Use to open your equipped Work Belt."));
                lines.add(Component.literal("Omni-Tools use your equipped belt automatically."));
            } else {
                var data = read(stack);
                if(BeltCharger.installed(stack))lines.add(Component.translatable("item.coppermine.belt_charger.fitted",
                        BeltCharger.energy(stack),BeltCharger.reserve(stack)));
                if(data.getBoolean(SolarCoupler.KEY))lines.add(Component.translatable("item.coppermine.solar_coupler.fitted",SolarCoupler.WATTS/1000));
                lines.add(Component.literal(pages(data) * ProjectTableEntity.PAGE + " storage groups · "
                    + (tier(data) == 0 ? "no magnet" : RADII[tier(data)] + " block magnet")));
                if (BeltWorkshop.hasSocket(data))
                    lines.add(Component.translatableWithFallback("item.coppermine.work_belt.socket","Permanent workshop socket installed."));
                lines.add(Component.literal("Hold offhand and crouch-use fittings on a Project Table or refinery."));
                lines.add(Component.translatableWithFallback("item.coppermine.work_belt.sift","Use a mesh on flowing water with four cobblestone offhand."));
            }
        }
    }
}
