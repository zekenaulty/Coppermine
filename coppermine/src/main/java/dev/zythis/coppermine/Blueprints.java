package dev.zythis.coppermine;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** One physical claim check per copy. The player's persisted ledger alone decides what it can do. */
public final class Blueprints {
    static final String PERSONAL = "PersonalPlot", PAPER = "Blueprint", LEARNED = "Schematics", ISSUED = "PrintedPlans";
    private static final List<String> PROJECTS = List.of(VillageCommissions.PROJECT, VillageIndustry.ACTIVE, PERSONAL);

    private Blueprints() {}

    static void register(IEventBus bus) {
        NeoForge.EVENT_BUS.addListener(Blueprints::tick);
        NeoForge.EVENT_BUS.addListener(Blueprints::pickUp);
        bus.addListener((RegisterPayloadHandlersEvent e) -> MillUpgrade.register(e.registrar("1")));
        bus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1")
            .playToClient(View.TYPE, View.CODEC, (payload, context) -> context.enqueueWork(
                () -> dev.zythis.coppermine.client.BlueprintGuide.receive(payload.tag)))
            .playToClient(SchematicShelf.Catalog.TYPE, SchematicShelf.Catalog.CODEC, (payload, context) -> context.enqueueWork(
                () -> dev.zythis.coppermine.client.SchematicScreen.open(payload.tag()))));
    }

    static final class Sheet extends Item {
        Sheet() { super(new Properties().stacksTo(1)); }

        @Override public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
            if (holder instanceof ServerPlayer player) WorkshopCommission.returned(player, stack);
        }

        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            var guide = WorkshopCommission.guide(stack);
            if (!guide.isEmpty()) {
                lines.add(Component.literal(guide.getString("Job") + " · " + guide.getInt("Configured") + "/" + guide.getInt("Total")));
                lines.add(Component.literal("Use on one marked conduit or in air for covered connections."));
                return;
            }
            lines.add(Component.literal("Face into the site and use on the ground corner."));
            lines.add(Component.literal("Select an empty hotbar slot to read a noticeboard."));
            lines.add(Component.literal("Recover by crouch-using an empty hand near the corner."));
        }

        @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            var stack = player.getItemInHand(hand);
            if (WorkshopCommission.guide(stack).isEmpty()) return super.use(level, player, hand);
            if (player instanceof ServerPlayer owner) WorkshopCommission.use(owner, hand, null);
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        @Override public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
            if (context.getLevel().isClientSide) return InteractionResult.SUCCESS;
            if (context.getPlayer() instanceof ServerPlayer player) {
                if (WorkshopCommission.guide(stack).isEmpty()) place(player, stack, context.getClickedPos(), player.getDirection());
                else WorkshopCommission.use(player, context.getHand(), context.getClickedPos());
            }
            return InteractionResult.CONSUME;
        }
    }

    static ItemStack print(ServerPlayer player, CompoundTag ticket, String title, boolean commission) {
        ticket.putUUID("Copy", UUID.randomUUID());
        CompoundTag id = new CompoundTag();
        id.putUUID("Owner", player.getUUID());
        id.putUUID("Copy", ticket.getUUID("Copy"));
        var stack = new ItemStack(VillageBoardContent.BLUEPRINT.get());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(id));
        stack.set(DataComponents.CUSTOM_NAME, Component.literal((commission ? "Commission · " : "Blueprint · ") + title));
        return stack;
    }

    public static UUID copy(ItemStack stack, UUID owner) {
        if (!stack.is(VillageBoardContent.BLUEPRINT.get())) return null;
        var id = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return id.hasUUID("Owner") && owner.equals(id.getUUID("Owner")) && id.hasUUID("Copy") ? id.getUUID("Copy") : null;
    }

    static ItemStack find(ServerPlayer player, CompoundTag ticket) {
        if (ticket.hasUUID("Copy")) {
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                var item = player.getInventory().getItem(i);
                if (ticket.getUUID("Copy").equals(copy(item, player.getUUID()))) return item;
            }
        }
        return ItemStack.EMPTY;
    }

    static boolean issue(ServerPlayer player, CompoundTag previous, CompoundTag pending, String title) {
        WorkshopLot.keepIdentity(previous, pending);
        if (!find(player, previous).isEmpty()) {
            if (!previous.hasUUID("Requester") || !previous.getUUID("Requester").equals(pending.getUUID("Requester"))) {
                pending.putUUID("Copy", previous.getUUID("Copy"));
                return true;
            }
            CommissionSession.tell(player, "Your blueprint is already in your inventory.");
            return false;
        }
        if (player.getInventory().getFreeSlot() < 0) {
            CommissionSession.tell(player, "Make one free inventory slot for the blueprint.");
            return false;
        }
        // Replacing a lost paper rotates its serial. An old copy in a chest cannot start a second plot.
        return player.getInventory().add(print(player, pending, title, true));
    }

    static void learn(ServerPlayer player, String key, String title) {
        var library = Copperline.child(VillageCommissions.ledger(player), LEARNED);
        key = key.toLowerCase(Locale.ROOT);
        if (library.contains(key)) return;
        library.putBoolean(key, true);
        Copperline.say(player, "Schematic learned · " + title + ". Print another at a Schematic Table with paper and ink.");
    }

    static boolean occupied(CompoundTag ledger) {
        return VillageProjects.all(ledger).anyMatch(e -> !e.pending());
    }

    static boolean access(ServerPlayer player, BlockPos pos) {
        return access(player, pos, false);
    }

    static boolean access(ServerPlayer player, BlockPos pos, boolean silent) {
        var level = player.serverLevel();
        return level.hasChunkAt(pos) && !level.isOutsideBuildHeight(pos) && level.getWorldBorder().isWithinBounds(pos)
            && GolemOperator.ownerAccess(player, level, pos)
            && (silent ? IntegrationContent.mightModify(player, pos, InteractionHand.MAIN_HAND)
                : IntegrationContent.mayModify(player, pos, InteractionHand.MAIN_HAND));
    }

    static boolean place(ServerPlayer player, ItemStack sheet, BlockPos ground, Direction facing) {
        var data = VillageCommissions.ledger(player);
        UUID id = copy(sheet, player.getUUID());
        if (id == null || sheet.getCount() != 1 || !VillageCommissions.mayBuild(player)
                || !player.serverLevel().hasChunkAt(ground) || player.serverLevel().isEmptyBlock(ground)
                || !player.canInteractWithBlock(ground, 1) || !facing.getAxis().isHorizontal()) {
            Copperline.say(player, "Use your own blueprint on a nearby ground block in survival.");
            return false;
        }
        var pending = VillageProjects.byCopy(data, id, true);
        if (!pending.isEmpty()) return VillageBoard.start(player, ground, facing, sheet) == 1;
        var issued = data.getCompound(ISSUED);
        var ticket = issued.getCompound(id.toString());
        if (ticket.isEmpty()) {
            Copperline.say(player, "This copy has expired. Check your noticeboard or Schematic Table.");
            return false;
        }
        if (ticket.contains(WorkshopDesign.KEY)) {
            String lock = WorkshopDesign.lock(player, ticket);
            if (!lock.isEmpty()) {
                Copperline.say(player, lock);
                return false;
            }
        } else if (ticket.contains(WorkshopPrint.KEY)) {
            var drawing = WorkshopPrint.read(ticket);
            if (drawing == null) return false;
            String lock = drawing.lock(player);
            if (!lock.isEmpty()) {
                Copperline.say(player, lock);
                return false;
            }
        }
        var family = WorkshopLot.family(ticket);
        if (family != null && family.needsCoolerWorld(player.level())) {
            Copperline.say(player, VillageBlueprint.WATER_WARNING);
            return false;
        }
        var plan = ConstructionPlan.read(player.level(), ticket);
        if (plan == null) return false;
        var occupied = new java.util.HashSet<Long>();
        for (var cell : plan.oriented(facing)) {
            occupied.add(ground.offset(cell.offset()).asLong());
            if (!access(player, ground.offset(cell.offset()))) {
                Copperline.say(player, "Load the entire site and check building access. You still have the blueprint.");
                return false;
            }
        }
        var lot = WorkshopLot.of(family, ground, facing);
        if (lot != null) {
            var area = lot.accessible(player, false);
            if (area == null) return false;
            occupied.addAll(area);
            if (VillageCommissions.Villages.in(player.serverLevel()).overlaps(area)) {
                Copperline.say(player, "Keep the violet lot clear of completed commissions and workshops.");
                return false;
            }
        }
        if (VillageProjects.overlaps(player, occupied)) {
            Copperline.say(player, "Choose a plot clear of your other projects.");
            return false;
        }
        var plot = VillageProjects.start(data, PERSONAL);
        plot.putLong("Ground", ground.asLong());
        plot.putString("Facing", facing.getName());
        plot.putString("Dimension", player.level().dimension().location().toString());
        issued.remove(id.toString());
        anchor(player, plot, ticket, sheet);
        return true;
    }

    static void anchor(ServerPlayer player, CompoundTag project, CompoundTag ticket, ItemStack sheet) {
        WorkshopLot.identify(ticket);
        project.put(PAPER, ticket);
        project.put("OriginalSheet", sheet.save(player.registryAccess()));
        sheet.shrink(1);
        Copperline.say(player, "Plan anchored. Use paper on an idle Artisan to build. Crouch-use an empty hand within two blocks of the corner to recover it.");
    }

    static BlockPos ground(CompoundTag project) {
        if (project.contains("Origin")) return BlockPos.of(project.getLong("Origin"));
        if (project.contains("Ground")) return BlockPos.of(project.getLong("Ground"));
        return BlockPos.of(project.getLong("Anchor")).below();
    }

    static Direction facing(CompoundTag project) {
        return project.contains("Rotation") ? VillageSchematics.facing(Rotation.valueOf(project.getString("Rotation")))
            : Direction.byName(project.getString("Facing"));
    }

    static CompoundTag active(CompoundTag ledger) {
        for (String key : PROJECTS) {
            var project = ledger.getCompound(key);
            if (project.contains(PAPER)) return project;
        }
        return new CompoundTag();
    }

    private static void pickUp(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND
                || !event.getItemStack().isEmpty() || !(event.getEntity() instanceof ServerPlayer player)) return;
        if (!player.isShiftKeyDown()) {
            if (WorkshopCommission.recover(player, event.getPos())) {
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
            }
            return;
        }
        var nearby = VillageProjects.all(VillageCommissions.ledger(player)).map(VillageProjects.Entry::data)
            .filter(p -> p.contains(PAPER) && !p.getBoolean("Consumed") && sameWorld(player, p)
                && ground(p).distManhattan(event.getPos()) <= 2).limit(2).toList();
        if (nearby.isEmpty()) return;
        if (nearby.size() == 1) recover(player, nearby.getFirst());
        else VillageProjects.list(player);
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    static int recover(ServerPlayer player) {
        var choices = VillageProjects.all(VillageCommissions.ledger(player))
            .limit(2).toList();
        if (choices.size() > 1) VillageProjects.list(player);
        return choices.size() == 1 && !choices.getFirst().pending() ? recover(player, choices.getFirst().data()) : 0;
    }

    static int recover(ServerPlayer player, CompoundTag plot) {
        var ledger = VillageCommissions.ledger(player);
        var entry = VillageProjects.all(ledger).filter(e -> e.data() == plot).findFirst().orElse(null);
        if (entry == null) return 0;
        if (entry.upgrade()) return MillUpgrade.cancel(player, plot) ? 1 : 0;
        if (plot.isEmpty() || !VillageCommissions.mayBuild(player)) return 0;
        refresh(player, plot);
        if (!plot.contains(PAPER)) return 0;
        if (plot.getBoolean("Consumed")) {
            Copperline.say(player, "The blueprint has been used. "
                + (plot.getBoolean("Built") ? "" : "Finish repairs first. ")
                + VillageCommissions.inspectionHint(plot));
            return 0;
        }
        var ticket = plot.getCompound(PAPER);
        var sheet = ItemStack.parseOptional(player.registryAccess(), plot.getCompound("OriginalSheet"));
        if (sheet.isEmpty() || player.getInventory().getFreeSlot() < 0 || !player.getInventory().add(sheet)) {
            CommissionSession.tell(player, "Make one free inventory slot to recover your plan.");
            return 0;
        }
        WorkshopCommission.cancel(player, plot);
        VillageProjects.remove(ledger, plot);
        if (entry.slot().equals(PERSONAL)) {
            Copperline.child(ledger, ISSUED).put(ticket.getUUID("Copy").toString(), ticket);
        } else {
            ticket.remove("ProjectId"); // Old set-aside links must not void a newly recovered sheet.
            VillageProjects.select(ledger, VillageBoard.PENDING, ticket);
        }
        Copperline.say(player, "Recovered the blueprint. Work already built stays in place.");
        return 1;
    }

    static boolean sameWorld(ServerPlayer player, CompoundTag plot) {
        return player.level().dimension().location().toString().equals(plot.getString("Dimension"));
    }

    private static CompoundTag design(CompoundTag ticket) {
        if (!ticket.contains("Job")) return ticket;
        var design = new CompoundTag();
        design.putString("Design", ticket.getString("Job"));
        if (ticket.getInt("LayoutVersion") == 2) design.putInt("LayoutVersion", 2);
        return design;
    }

    // Cache only the immutable geometry, never matches or permissions. A server restart needs no cached state.
    private record Geometry(UUID id, Direction facing, boolean legacy, List<ConstructionPlan.Cell> cells) {}
    private static final Map<ServerPlayer, Geometry> SHAPES = new WeakHashMap<>();

    static List<ConstructionPlan.Cell> cells(ServerPlayer player, CompoundTag plot) {
        var level = player.serverLevel();
        var ticket = plot.getCompound(PAPER);
        var id = ticket.getUUID("Copy");
        var direction = facing(plot);
        boolean legacy = plot.getString("Layout").equals("legacy_v1");
        var geometry = SHAPES.get(player);
        if (geometry == null || !geometry.id.equals(id) || geometry.facing != direction || geometry.legacy != legacy) {
            var spec = design(ticket).copy();
            spec.putBoolean("Legacy", legacy);
            var plan = ConstructionPlan.read(level, spec);
            if (plan == null) return List.of();
            geometry = new Geometry(id, direction, legacy, plan.oriented(direction));
            SHAPES.put(player, geometry);
        }
        return geometry.cells;
    }

    static void refresh(ServerPlayer player, CompoundTag plot) {
        if (!plot.contains(PAPER) || !sameWorld(player, plot) || !GolemOperator.canBuild(player)) return;
        var level = player.serverLevel();
        BlockPos anchor = ground(plot);
        if (!level.hasChunkAt(anchor) || !plot.hasUUID("ConstructionAssignment")
                && !player.blockPosition().closerThan(anchor, 128)) return;
        var ticket = plot.getCompound(PAPER);
        var direction = facing(plot);
        var cells = cells(player, plot);
        if (cells.isEmpty()) return;
        for (var cell : cells) {
            var pos = anchor.offset(cell.offset());
            if (!level.hasChunkAt(pos)) return;
            if (!cell.matches(level, pos)) {
                plot.remove("Built");
                plot.remove("MillIssue");
                return;
            }
        }
        if (plot.getBoolean("Built")) return;
        for (var cell : cells) {
            var pos = anchor.offset(cell.offset());
            if (!access(player, pos, true)) return;
        }
        var ledger = VillageCommissions.ledger(player);
        var entry = VillageProjects.all(ledger).filter(e -> e.data() == plot).findFirst().orElse(null);
        if (entry == null) return;
        if (entry.slot().equals(PERSONAL)) {
            String notice = "";
            var family = WorkshopLot.family(ticket);
            var lot = WorkshopLot.of(family, anchor, direction, WorkshopLot.floorMill(ticket));
            if (lot != null) {
                // An unfinished guide never locks land. A neighbor may have finished first.
                var area = lot.accessible(player, true);
                if (area == null || VillageCommissions.Villages.in(level).overlaps(area)) {
                    if (!plot.getBoolean("Conflict"))
                        Copperline.say(player, "Workshop lot unavailable. Check access or recover your plan to relocate.");
                    plot.putBoolean("Conflict", true);
                    return;
                }
                var drawing = WorkshopPrint.read(ticket);
                if (ticket.contains(WorkshopDesign.KEY) && !WorkshopDesign.lock(player, ticket).isEmpty()) return;
                if (ticket.contains(WorkshopPrint.KEY)) {
                    if (drawing == null) return;
                    String issue = drawing.lock(player);
                    if (issue.isEmpty()) issue = WorkshopCommission.check(player, lot, drawing.target(lot.floorMill()), plot);
                    if (!issue.isEmpty()) {
                        if (!issue.equals(plot.getString("MillIssue"))) {
                            Copperline.say(player, drawing.title() + " · " + issue);
                            plot.putString("MillIssue", issue);
                        }
                        return;
                    }
                }
                Copperline.say(player, lot.record(player, family, plot, VillageCommissions.settlementAt(level, anchor), drawing));
            } else if (family != null || !ticket.contains("Palette") && VillageSchematics.get(ticket.getString("Design")) != null) {
                String key = family == null ? ticket.getString("Design") : family.name();
                String title = family == null ? VillageSchematics.get(key).title() : family.title;
                notice = CompletedBuilding.complete(player, plot, VillageCommissions.settlementAt(level, anchor), key, title) + "\n";
            }
            GolemOrders.finished(player, plot, true);
            VillageProjects.remove(ledger, plot);
            plot.remove(PAPER);
            Copperline.say(player, notice + "Personal build complete.");
        } else {
            GolemOrders.finished(player, plot, false);
            plot.putBoolean("Built", true);
            plot.putBoolean("Consumed", true);
            plot.remove("OriginalSheet");
            Copperline.say(player, "Structure complete. "
                + (plot.contains("Origin") ? "Finish any required production or deliveries. " : "")
                + VillageCommissions.inspectionHint(plot));
        }
    }

    public record View(CompoundTag tag) implements CustomPacketPayload {
        static final Type<View> TYPE = new Type<>(Copperline.id("construction_guide"));
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of(
            (buf, view) -> buf.writeNbt(view.tag), buf -> new View(buf.readNbt()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    // Keep revises the drive list in place on the same assignment, layer and copy id.
    private record Sent(UUID id, boolean anchored, String dimension, long origin, Direction facing,
                        boolean legacy, int layer, Tag drives) {}
    private static final Map<ServerPlayer, Sent> LAST = new WeakHashMap<>();

    private static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 5 != 0) return;
        var data = VillageCommissions.ledger(player);
        var plot = active(data);
        if (player.tickCount % 20 == 0) {
            if (!plot.isEmpty()) refresh(player, plot);
            VillageProjects.refreshNext(player, data);
            WorkshopCommission.upgradeTick(player, data.getCompound(MillUpgrade.KEY));
        }
        var held = copy(player.getMainHandItem(), player.getUUID());
        if (held == null) held = copy(player.getOffhandItem(), player.getUUID());
        var ticket = new CompoundTag();
        if (held != null) {
            ticket = VillageProjects.byCopy(data, held, true);
            if (ticket.isEmpty()) ticket = data.getCompound(ISSUED).getCompound(held.toString());
        }
        boolean anchored = ticket.isEmpty() && (plot.contains(PAPER) || data.contains(MillUpgrade.KEY));
        if (anchored && data.contains(MillUpgrade.KEY)) {
            plot = data.getCompound(MillUpgrade.KEY);
            if (sameWorld(player, plot)) ticket = plot;
        } else if (anchored && sameWorld(player, plot) && !plot.getBoolean("Built")) {
            ticket = plot.getCompound(PAPER);
        }
        UUID id = ticket.hasUUID("Copy") ? ticket.getUUID("Copy") : null;
        if (id == null && !LAST.containsKey(player)) return;
        var next = new Sent(id, anchored, player.level().dimension().location().toString(),
            anchored ? ground(plot).asLong() : 0, anchored ? facing(plot) : Direction.SOUTH,
            anchored && plot.getString("Layout").equals("legacy_v1"), ticket.getInt("Layer"), ticket.get(WorkshopDriveChoices.KEY));
        if (next.equals(LAST.get(player))) return;
        var tag = new CompoundTag();
        if (id != null) {
            tag = design(ticket).copy();
            tag.putUUID("Copy", id);
            tag.putString("Dimension", next.dimension);
            tag.putBoolean("Legacy", next.legacy);
            if (anchored) {
                tag.putLong("Ground", next.origin);
                tag.putString("Facing", next.facing.getName());
            }
        }
        if (player.connection == null || player.connection.getConnection().channel() == null) return;
        PacketDistributor.sendToPlayer(player, new View(tag));
        if (id == null) LAST.remove(player);
        else LAST.put(player, next);
    }
}
