package dev.zythis.coppermine;

import static net.minecraft.world.item.Items.STONE;
import static net.minecraft.world.item.Items.STONE_BRICKS;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/**
 * One viewer, one standing order and one drawer. Compare the next four plain bricks, never
 * extrapolate a clock rate. Reading and comparing never grant a courier a turn.
 */
final class ExpeditionPreview {
    private long selected;
    private ArtisanGolemEntity builder;
    private AbstractMechanicalGolemEntity courier;
    private NextBatch offer;
    private record Choice(NextBatch request, long version, boolean cancel, boolean immediate) {}
    private Choice shown;
    private long token;

    NextBatch offer() { return offer; }

    /** Echo only the action shown in this menu. A newer snapshot cannot retarget a delayed click. */
    boolean choose(ServerPlayer player, ProjectTableEntity table, long receipt, boolean cancel) {
        if (shown == null || receipt == 0 || token != receipt || shown.cancel() != cancel
                || !shown.request().path().owner().equals(player.getUUID())
                || player.level() != table.getLevel() || table.isRemoved() || table.portable()
                || !Blueprints.access(player, table.getBlockPos()) || !table.canOpen(player)
                || player.level().getBlockEntity(table.getBlockPos()) != table) return false;
        var queue = table.coordinator();
        var expected = shown;
        shown = null;
        token = 0;
        var current = new ExpeditionPreview(selected);
        current.read(player, table, queue.orders(table));
        if (!expected.equals(current.shown) || queue.choiceVersion() != expected.version()) return false;
        if (cancel) {
            queue.prefer(null);
            return true;
        }
        var next = expected.request();
        queue.prefer(next);
        if (!expected.immediate()) return true;
        queue.prefer(null);
        return next.pickup(player, table);
    }
    private GolemMobility.Port observed;
    private long observedCount, observedTick;

    ExpeditionPreview(long selected) { this.selected = selected; }

    record Destination(ConstructionSupply.Site site, int need, boolean active, String detail) {
        static Destination blocked(String detail) { return new Destination(null, 0, false, detail); }
        ConstructionSupply.Assignment assignment() {
            return new ConstructionSupply.Assignment(site, Collections.nCopies(need, List.of(STONE_BRICKS)), Map.of());
        }
    }

    CompoundTag read(ServerPlayer viewer, ProjectTableEntity table, List<WorkshopCoordinator.OrderView> orders) {
        builder = null;
        courier = null;
        offer = null;
        var data = inspect(viewer, table, orders);
        var queue = table.coordinator();
        Choice choice = null;
        var pending = queue.preference();
        if (!data.contains("Problem") && pending != null && pending.order() == selected) {
            data.putBoolean("PreferPort", true);
            data.putBoolean("Changed", !pending.equals(offer));
            if (pending.path().owner().equals(viewer.getUUID()))
                choice = new Choice(pending, queue.choiceVersion(), true, false);
        } else if (pending == null && offer != null) {
            choice = new Choice(offer, queue.choiceVersion(), false, data.getLong("Free") >= NextBatch.SIZE);
        }
        if (!java.util.Objects.equals(shown, choice)) {
            shown = choice;
            token = choice == null ? 0 : java.util.concurrent.ThreadLocalRandom.current().nextLong(1, Long.MAX_VALUE);
        }
        if (choice != null) data.putLong("Choice", token);
        return data;
    }

    private CompoundTag inspect(ServerPlayer viewer, ProjectTableEntity table, List<WorkshopCoordinator.OrderView> orders) {
        var data = new CompoundTag();
        if (table.portable() || table.isRemoved() || table.getLevel() != viewer.level()
                || !Blueprints.access(viewer, table.getBlockPos(), true)
                || viewer.level().getBlockEntity(table.getBlockPos()) != table
                || !table.canOpen(viewer) || !table.coordinator().enabled()) {
            data.putString("Problem", "Check access at a placed Project Table.");
            return data;
        }
        if (selected == 0) selected = orders.stream().filter(o -> o.keepStock() && o.target().is(STONE_BRICKS))
                .findFirst().or(() -> orders.stream().filter(WorkshopCoordinator.OrderView::keepStock).findFirst())
                .map(WorkshopCoordinator.OrderView::id).orElse(0L);
        var order = orders.stream().filter(o -> o.id() == selected).findFirst().orElse(null);
        if (order == null || !order.keepStock()) {
            data.putString("Problem", order == null && selected != 0 ? "Order changed. Select it again in Orders."
                    : "Select a Keep in stock order. For the path, choose Stone Bricks.");
            return data;
        }
        var sample = order.target();
        long exact = table.physicalSupply(sample);
        long available = table.availableSupply(sample);
        long deficit = Math.max(0, order.quantity() - order.stock() - order.pending());
        data.putLong("Order", order.id());
        data.putBoolean("Paused", order.paused());
        data.putString("Product", sample.getHoverName().getString());
        data.putLong("OnHand", order.stock());
        data.putLong("Other", order.stock() - exact);
        data.putLong("Protected", exact - available);
        data.putInt("Floor", table.protectedUnits(sample));
        data.putLong("Free", available);
        data.putLong("Pending", order.pending());
        data.putLong("Need", deficit);
        data.putInt("Target", order.quantity());
        data.putString("Status", order.status());
        if (!sample.is(STONE_BRICKS)) {
            data.putString("Reason", "For two jobs, select Stone Bricks.");
            return data;
        }
        var crew = table.coordinator().crew(table);
        var path = path(viewer, table, crew, data);
        var port = receiver(viewer, table, crew, data);
        data.putString("Path", path.detail());
        data.putString("Port", port.detail());
        data.putBoolean("Paving", path.active());
        data.putBoolean("Sending", port.active());
        long batch = nextBatch(data, table, order, crew, deficit);
        // Pending is counted by type. It can suppress a second craft but cannot promise a plain stack.
        long after = Math.max(0L, exact + batch - table.protectedUnits(sample));
        int pieces = (int) Math.min(4, after);
        data.putInt("Batch", pieces);
        data.putString("Where", path.site() == null ? "" : path.site().ground().toShortString());
        data.putString("Receiver", port.site() == null ? "" : port.site().ground().toShortString());
        if (path.site() != null && port.site() != null && !path.site().equals(port.site())) {
            data.put("Pave", compare(path, port, 4, true));
            data.put("Send", compare(path, port, 4, false));
            var job = table.coordinator().standing(order.id());
            if (job != null && path.active() && builderReady() && courier != null && !port.active()
                    && data.getLong("AtPort") == 0 && (available == 0 || available >= NextBatch.SIZE)
                    && sample.isComponentsPatchEmpty() && table.hasModule(StationModule.COORDINATOR)) {
                offer = new NextBatch(job.station(), job.orderId(), job.version(), table.protectedUnits(sample),
                        builder.buildOrder(), builder.getBlockPos(), courier.workerId(), courier.getBlockPos(),
                        courier.mobility.ports().getFirst());
            }
        }
        return data;
    }

    private static long nextBatch(CompoundTag data, ProjectTableEntity table, WorkshopCoordinator.OrderView order,
                                  List<AbstractMechanicalGolemEntity> crew, long deficit) {
        if (order.pending() > 0) {
            data.putString("Reason", "Paid · if plain stock arrives");
            return Math.min(4, order.pending());
        }
        if (table.availableSupply(order.target()) >= 4) {
            data.putString("Reason", "Ready · four free");
            return 0;
        }
        if (order.paused()) data.putString("Reason", "Paused · resume in Orders");
        else if (deficit == 0) data.putString("Reason", order.stock() > table.physicalSupply(order.target())
                ? "Supply plain bricks" : "Raise target for surplus");
        else {
            var recipe = WorkshopPlanner.producer((net.minecraft.server.level.ServerLevel)table.getLevel(), order.recipe());
            if (recipe == null || recipe.kind() != WorkshopPlanner.Kind.CRAFT || recipe.inputs().size() != 4
                    || recipe.inputs().stream().anyMatch(i -> !i.test(new ItemStack(STONE)))
                    || recipe.outputs().size() != 1 || !ItemStack.matches(recipe.outputs().getFirst(), new ItemStack(STONE_BRICKS, 4))) {
                data.putString("Reason", "Select the four-stone craft");
            } else if (!table.coordinator().canStart(table, order, crew)) {
                boolean building = crew.stream().anyMatch(w -> w instanceof ArtisanGolemEntity a && a.buildOrder() != null);
                data.putString("Reason", building ? "Add producer or pause order" : "Check producer · " + order.status());
            } else {
                long stone = table.availableSupply(new ItemStack(STONE));
                if (stone >= 4) {
                    data.putString("Reason", "Expected 4 stone → 4 bricks");
                    return 4;
                }
                data.putString("Reason", "Add " + (4 - stone) + " free stone");
            }
        }
        return 0;
    }

    /** Alternatives, never additive. No paid or forecast items go into the real drawer. */
    static CompoundTag compare(Destination path, Destination port, int pieces, boolean pave) {
        var needs = pave ? List.of(path.assignment(), port.assignment()) : List.of(port.assignment(), path.assignment());
        var plan = ConstructionSupply.quote(needs, Map.of(STONE_BRICKS, (long) pieces), Map.of(),
                // No route and no fuel in this pool. Fuel requires a positive per-item burn time even when empty.
                new ConstructionSupply.Fuel(net.minecraft.world.item.Items.COAL, 1, 0));
        var result = new CompoundTag();
        result.putLong("Path", plan.ready().getOrDefault(new ConstructionSupply.Order(path.site(), STONE_BRICKS), 0L));
        result.putLong("Port", plan.ready().getOrDefault(new ConstructionSupply.Order(port.site(), STONE_BRICKS), 0L));
        return result;
    }

    static boolean readyPath(ServerPlayer viewer, ProjectTableEntity table, NextBatch next) {
        var check = new ExpeditionPreview(next.order());
        var path = check.path(viewer, table, table.coordinator().crew(table), new CompoundTag(), next.path());
        return path.site() != null && path.active() && check.builderReady()
                && next.builder().equals(check.builder.getBlockPos()) && next.path().equals(check.builder.buildOrder());
    }

    private boolean builderReady() {
        return builder != null && !builder.builder.active() && !builder.mobility.away() && !builder.isOverStressed();
    }

    private Destination path(ServerPlayer viewer, ProjectTableEntity table, List<AbstractMechanicalGolemEntity> crew, CompoundTag data) {
        return path(viewer, table, crew, data, null);
    }

    private Destination path(ServerPlayer viewer, ProjectTableEntity table, List<AbstractMechanicalGolemEntity> crew,
                             CompoundTag data, ConstructionJob order) {
        // Peek rather than creating a new commission ledger when the viewer has never built anything.
        var ledger = viewer.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG)
                .getCompound("CoppermineCopperline").getCompound("VillageCommissions");
        var plot = order == null ? ledger.getCompound(Blueprints.PERSONAL)
            : VillageProjects.byCopy(ledger, order.copy(), false);
        var paper = plot.getCompound(Blueprints.PAPER);
        if (!paper.hasUUID("Copy") || plot.contains("Village") || plot.getBoolean("Consumed") || paper.contains("Palette")
                || ConstructionPlan.works(paper.getString("Design")) != VillageBlueprint.WALK)
            return Destination.blocked("Anchor a personal Footpath lanterns plan");
        var level = viewer.serverLevel();
        var ground = Blueprints.ground(plot);
        if (!Blueprints.sameWorld(viewer, plot) || !level.isLoaded(ground) || !viewer.blockPosition().closerThan(ground, 128))
            return Destination.blocked("Unknown · return within 128 blocks");
        if (!VillageCommissions.mayBuild(viewer)) return Destination.blocked("Check Survival building rights");
        int need = 0;
        boolean others = false;
        for (var cell : Blueprints.cells(viewer, plot)) {
            var at = ground.offset(cell.offset());
            if (!level.hasChunksAt(at.offset(-1,0,-1), at.offset(1,0,1)) || !Blueprints.access(viewer, at, true))
                return Destination.blocked("Unknown · load path and check access");
            if (cell.matches(level, at)) continue;
            if (cell.clearance() || !level.isEmptyBlock(at)) return Destination.blocked("Clear " + at.toShortString());
            if (cell.symbol() == 'F') need++;
            else others = true;
        }
        if (need == 0) return Destination.blocked(others ? "Paved · finish fittings" : "Blocks match · check Finish");
        data.putInt("Pavers", need);
        boolean assigned = false;
        for (var worker : crew) {
            if (!(worker instanceof ArtisanGolemEntity artisan) || artisan.buildOrder() == null
                    || !artisan.buildOrder().assignedTo(viewer, table, plot)) continue;
            if (!Blueprints.access(viewer, worker.getBlockPos(), true)) return Destination.blocked("Check builder access");
            if (!artisan.buildOrder().masonry()) return Destination.blocked("Reassign with clay brick offhand");
            if (!artisan.builder.load().isEmpty()) return Destination.blocked("Builder carrying " + artisan.builder.load().getCount());
            if (artisan.isPausedByRedstone()) {
                data.putBoolean("Brake", true);
                break;
            }
            if (artisan.workRpm() == 0) return Destination.blocked("Power the builder");
            builder = artisan;
            assigned = true;
        }
        if (!assigned && !data.getBoolean("Brake") && crew.stream().noneMatch(w -> w instanceof ArtisanGolemEntity
                && w.getBlockPos().closerThan(ground, 64)))
            return Destination.blocked("Attach Artisan within 64 of path");
        // Keep the actual assignment visible as each paver lands. Only four open cells
        // participate in the comparison, so no winner is inferred from a partly built path.
        var site = need == 4 ? new ConstructionSupply.Site(viewer.getUUID(), paper.getUUID("Copy"),
                level.dimension().location(), ground, Blueprints.facing(plot)) : null;
        String remaining = need == 1 ? "1 paver left" : need + " pavers left";
        return new Destination(site, need, assigned, remaining + " · "
                + (assigned ? "assigned" : data.getBoolean("Brake") ? "braked" : "needs paper")
                + (others ? " · fittings left" : ""));
    }

    private Destination receiver(ServerPlayer viewer, ProjectTableEntity table, List<AbstractMechanicalGolemEntity> crew, CompoundTag data) {
        var couriers = crew.stream().filter(w -> w.mobility.mine(viewer) && w.mobility.mode() == GolemMobility.Mode.DELIVER
                && !w.mobility.villageAssigned() && w.mobility.sample().is(STONE_BRICKS)).toList();
        if (couriers.size() != 1) return Destination.blocked("Set one Deliver worker to plain bricks");
        var worker = couriers.getFirst();
        var drive = worker.mobility;
        if (!Blueprints.access(viewer, worker.getBlockPos(), true)) return Destination.blocked("Check courier access");
        if (worker instanceof ArtisanGolemEntity a && (a.buildOrder() != null || a.builder.active()))
            return Destination.blocked("Use a separate courier");
        if (!drive.sample().isComponentsPatchEmpty()) return Destination.blocked("Use a plain Stone Bricks sample");
        if (drive.away() || !drive.cargo().isEmpty()) {
            if (drive.sendingOnce()) {
                data.putBoolean("SingleTrip", true);
                return Destination.blocked("Once · " + drive.phase() + " · cargo " + drive.cargo().getCount());
            }
            return Destination.blocked(drive.phase() + " · cargo " + drive.cargo().getCount() + " · check dock");
        }
        if (!drive.localPorts() || drive.ports().size() != 1) return Destination.blocked("Link one local receiver");
        var port = drive.ports().getFirst();
        var level = viewer.serverLevel();
        var pos = port.pos();
        if (!level.isLoaded(pos)) return Destination.blocked(port.equals(observed)
                ? "Unknown · last seen " + observedCount + " at tick " + observedTick : "Unknown · load receiver");
        observed = null;
        if (!Blueprints.access(viewer, pos, true)) return Destination.blocked("Check receiver access");
        if (!port.current(level)) return Destination.blocked("Receiver changed · clear and relink");
        var store = StationEndpoint.storage(level, pos);
        if (store == table || store != level.getBlockEntity(pos)
                || !(store instanceof ProjectTableEntity || store instanceof BarrelBlockEntity))
            return Destination.blocked("Link another table or barrel");
        // A key in the viewer's hand does not travel with the worker. Avoid canOpen's
        // locked-container sound and message on every passive refresh.
        if (store instanceof BarrelBlockEntity b && b.getLootTable() != null)
            return Destination.blocked("Open receiver loot first");
        var lock = store.collectComponents().get(DataComponents.LOCK);
        if (lock != null && !lock.unlocksWith(ItemStack.EMPTY))
            return Destination.blocked("Unlock receiver for courier");
        if (store instanceof ProjectTableEntity other && other.getSlotsForFace(port.face()).length == 0)
            return Destination.blocked("Open the linked input face");
        var sample = new ItemStack(STONE_BRICKS);
        long held = NextBatch.plainCount(store);
        data.putLong("AtPort", held);
        observed = port;
        observedCount = held;
        observedTick = level.getGameTime();
        var handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, port.face());
        if (handler == null || handler.getSlots() == 0) return Destination.blocked("Open the linked input face");
        // All table faces and preferred slots converge on the same counted item group.
        // A stacked simulation can count its last two spaces repeatedly via empty slots.
        var offer = sample.copyWithCount(4);
        var left = store instanceof ProjectTableEntity other ? other.depositDrawer(-1, offer, true)
                : ItemHandlerHelper.insertItemStacked(handler, offer, true);
        int fits = 4 - left.getCount();
        if (fits == 0) return Destination.blocked(held + " here · make room for four");
        if (!pos.closerThan(worker.getBlockPos(), CopperlineConfig.mobileRange()))
            return Destination.blocked("Move the dock closer");
        if (drive.charge() < drive.reserve(pos)) return Destination.blocked("Charge to " + drive.reserve(pos) + " DU");
        if (worker.dispatchPaid() || worker.isPausedByRedstone())
            return Destination.blocked("Finish paid work or unpause");
        var exit = worker.getBlockPos().relative(worker.facing());
        if (!level.isLoaded(exit) || !level.getBlockState(exit).getCollisionShape(level, exit).isEmpty())
            return Destination.blocked("Clear courier exit");
        if (fits < 4) {
            // Ordinary Deliver can withdraw a whole load for a partial fit. Never allocate
            // four here or imply that an enabled courier will wait for all four spaces.
            data.putInt("Fits", fits);
            return new Destination(null, 0, drive.enabled(),
                    fits + " fit · Deliver " + (drive.enabled() ? "up to 16" : "off"));
        }
        courier = worker;
        var site = new ConstructionSupply.Site(viewer.getUUID(), port.receiver(), level.dimension().location(), pos, port.face());
        return new Destination(site, 4, drive.enabled(), held + " here · Deliver " + (drive.enabled() ? "on" : "off"));
    }
}
