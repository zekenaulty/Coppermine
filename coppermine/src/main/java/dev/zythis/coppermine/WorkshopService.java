package dev.zythis.coppermine;

import static dev.zythis.coppermine.BuildingSession.Action.*;

import dev.zythis.coppermine.BuildingSession.Door;
import dev.zythis.coppermine.WorkshopActions.Change;
import dev.zythis.coppermine.WorkshopActions.Result;
import dev.zythis.coppermine.WorkshopRoutes.Face;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.LockCode;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.neoforged.neoforge.network.PacketDistributor;

/** A short-lived, one-shot review, including an accessible choice for each concealed connection. */
final class WorkshopService {
    private WorkshopService() {}
    private static final int DELIVERY_TICKS = 200;
    private record Access(Door door, int page, InteractionHand hand) {}
    private record Offer(UUID token, UUID id, String dimension, long expiry, Access access,
                         CompoundTag stamp, Change proposal, ConduitObservation.Window observation) {}
    private static final Map<ServerPlayer, Offer> OPEN = new WeakHashMap<>();

    static boolean owns(ServerPlayer player, UUID token) {
        var offer = OPEN.get(player);
        return offer != null && offer.token.equals(token);
    }

    static void dismiss(ServerPlayer player) {
        var offer = OPEN.remove(player);
        if (offer != null && offer.observation != null) offer.observation.close();
    }

    static WorkshopSetup inspect(ServerPlayer player, UUID id) {
        var site = WorkshopSetup.Site.resolve(player, id);
        return site == null ? null : WorkshopSetup.read(player.serverLevel(), site, null);
    }

    static boolean accessible(ServerPlayer player, Door door, CompletedBuilding site) {
        return site != null && door.valid(player, site)
            && (door.kind() != BuildingSession.Kind.BOARD || player.canInteractWithBlock(site.machine(), 1))
            && Copperline.canUse(player, site.machine(), InteractionHand.MAIN_HAND);
    }

    static void overview(ServerPlayer player, Door door, CompletedBuilding site, CompoundTag data) {
        if ((site.family() != VillageBlueprint.PRESS_HOUSE && site.family() != VillageBlueprint.MIX_HOUSE
                && site.family() != VillageBlueprint.SAWMILL && site.family() != VillageBlueprint.WASH_HOUSE)
                || !site.owns(player) || !accessible(player, door, site)) return;
        var setup = inspect(player, site.id());
        if (setup != null) data.put("Service", view(setup));
    }

    static CompoundTag open(ServerPlayer player, WorkshopSetup setup, Door door, int page, InteractionHand hand) {
        if (!setup.trained()) {
            if (setup.ready()) setup.finish(player);
            else if (!setup.state.hasUUID(WorkshopCommission.SERIAL) && setup.structure.isEmpty())
                WorkshopCommission.supply(player, setup, false, door != null);
        }
        return send(player, setup, new Access(door, page, hand), new Result(""), null);
    }

    static void paste(ServerPlayer player, WorkshopSetup setup, InteractionHand hand, int index) {
        if (player.containerMenu != player.inventoryMenu) return;
        BuildingSession.dismiss(player);
        var result = WorkshopActions.run(player, setup, new Change(PASTE, index), false);
        if (result.preview() == null) Copperline.say(player, result.note());
        else send(player, setup, new Access(null, 0, hand), result, null);
    }

    static CompoundTag act(ServerPlayer player, BuildingSession.Request request) {
        var empty = new CompoundTag();
        if (!owns(player, request.token())) return empty;
        var offer = OPEN.remove(player);
        var level = player.serverLevel();
        var reading = offer.observation == null ? null : offer.observation.read(level);
        if (offer.observation != null) offer.observation.close();
        if (player.containerMenu != player.inventoryMenu || level.getGameTime() > offer.expiry
                || !level.dimension().location().toString().equals(offer.dimension)) return empty;
        var setup = inspect(player, offer.id);
        if (setup == null) return empty;
        var access = offer.access;
        var building = CompletedBuilding.find(level, offer.id);
        if (access.door != null) {
            if (!accessible(player, access.door, building)) return empty;
        } else if (!WorkshopCommission.near(player, setup.site)
                || !WorkshopCommission.current(player, player.getItemInHand(access.hand), setup.site)) return empty;
        if (request.action() == BACK) return access.door == null ? empty
            : BuildingSession.overview(player, access.door, building, access.page, "");
        if (!offer.stamp.equals(setup.stamp()))
            return send(player, setup, access, new Result("Settings changed. Inspect again before applying."), null);
        boolean confirm = request.action() == CONFIRM;
        var change = confirm ? offer.proposal : new Change(request.action(), request.index());
        if (change == null || !confirm && offer.proposal != null && request.action() != SERVICE) return empty;
        var result = WorkshopActions.run(player, setup, change, confirm);
        var current = inspect(player, offer.id);
        if (current == null) return empty;
        return send(player, current, access, result, change.action() == SERVICE ? reading : null);
    }

    private static CompoundTag send(ServerPlayer player, WorkshopSetup setup, Access access, Result result,
                                    ConduitObservation.Reading reading) {
        BuildingSession.dismiss(player);
        MillUpgrade.dismiss(player);
        var data = new CompoundTag();
        var service = view(setup, true);
        // Restocking the old job would prolong a refused switch.
        boolean mixing = setup.site.plan().family() == VillageBlueprint.MIX_HOUSE;
        boolean sawing = setup.site.plan().family() == VillageBlueprint.SAWMILL;
        boolean washing = setup.site.plan().family() == VillageBlueprint.WASH_HOUSE;
        if ((sawing || mixing || washing || PressOrderGuide.applies(setup)) && !setup.order.busy.isEmpty() && setup.order.busy.equals(result.note())) {
            service.putBoolean("Busy", true);
            service.putString("Next", "Retry the change before adding more stock.");
        }
        boolean filed = access.door == null && !WorkshopCommission.current(player, player.getItemInHand(access.hand), setup.site);
        if (filed) {
            for (var key : java.util.List.of("CanPaste", "CanReissue", "CanRestore", "CanJob")) service.putBoolean(key, false);
            service.putString("Next", setup.site.installed() ? "Return to the plaque for service."
                : (sawing || mixing || washing || setup.site.plan().family() == VillageBlueprint.PRESS_HOUSE) && setup.site.record().contains(Blueprints.PAPER)
                    ? "The build is checked automatically. Once complete, open Service at the plaque to choose a job."
                    : "Finish the build at this site.");
        }
        service.putBoolean("CanBack", access.door != null);
        data.putBoolean("CanBack", access.door != null);
        var watch = filed ? null : delivery(player, setup, service, reading);
        var token = UUID.randomUUID();
        data.putUUID("Session", token);
        data.putBoolean("Servicing", true);
        data.putBoolean("Board", access.door != null && access.door.kind() == BuildingSession.Kind.BOARD);
        data.putString("Title", setup.site.plan().plan().title());
        data.putString("Note", result.preview() == null ? result.note() : "");
        service.putBoolean("Confirm", result.preview() != null);
        String preview = result.preview() != null ? result.note() : "";
        if (result.preview() != null && result.preview().action() == JOB) {
            var row = service.getList("Jobs", net.minecraft.nbt.Tag.TAG_COMPOUND).getCompound(result.preview().index());
            if (row.contains("Bill")) preview = row.getString("Bill") + "\n" + preview;
        }
        // The final paste sets the Basin recipe. Keep unrelated faults alongside that preview.
        if (mixing && !setup.order.change.isEmpty() && setup.order.change.equals(service.getString("Fault"))
                && preview.contains(setup.order.change)) service.remove("Fault");
        service.putString("Preview", preview);
        data.put("Service", service);
        if (!filed) OPEN.put(player, new Offer(token, setup.site.id(), service.getString("Dimension"), setup.level.getGameTime() + 6000,
            access, setup.stamp(), result.preview(), watch));
        if (player.connection != null && player.connection.getConnection().channel() != null)
            PacketDistributor.sendToPlayer(player, new MillUpgrade.Review(data));
        return data;
    }

    // The prior sample and the ability to start another are independent. Only SERVICE
    // passes a reading, after access, job and settings have been revalidated.
    private static ConduitObservation.Window delivery(ServerPlayer player, WorkshopSetup setup, CompoundTag service,
                                                       ConduitObservation.Reading reading) {
        var line = setup.line;
        if (!setup.ready() || line.sinks.isEmpty()) return null;
        var plan = setup.site.plan();
        var saw = plan.family() == VillageBlueprint.SAWMILL ? SawmillJobs.find(plan.stage(), setup.job.key()) : null;
        var end = line.sinks.stream().filter(e -> {
            if (saw != null) return e.channel() == (saw.building() ? 4 : 3);
            if (plan.family() == VillageBlueprint.WASH_HOUSE) return WashOrderGuide.receiver(setup, e);
            return !setup.job.work().contains(e.conduit().relative(e.arm()));
        }).findFirst().orElse(null);
        if (end == null) return null;
        var sources = line.sources.stream().filter(e -> e.channel() == end.channel()).toList();
        var at = end.conduit().relative(end.arm());
        service.putString("Receiver", setup.level.getBlockState(at).getBlock().getName().getString() + " at " + at.toShortString());
        if (!visible(player, end) || sources.stream().anyMatch(e -> !visible(player, e))) {
            service.putBoolean("CheckAccess", true);
            return null;
        }
        service.putInt("CheckLimit", DELIVERY_TICKS);
        if (reading != null) {
            service.putInt("CheckTicks", reading.ticks());
            int accepted = 0;
            for (var flow : reading.sources()) {
                accepted += flow.accepted();
                if (flow.signalBlocked() > 0 || flow.noRoute() > 0 || flow.refused() > 0 || flow.receiverExcluded() > 0) {
                    service.putBoolean("DeliveryBlocked", true);
                    service.putBoolean("Blocked", true);
                    if (service.getString("Fault").isEmpty()) {
                        String issue = flow.signalBlocked() > 0 ? "Check the redstone control" : "Check outlet space and filters";
                        service.putString("Fault", issue + " from " + flow.source().conduit().toShortString());
                        service.putString("Next", "Inspect the destination and refresh.");
                    }
                }
            }
            service.putInt("Accepted", accepted);
            if (accepted > 0) service.putBoolean("Delivering", true);
        }
        var watch = ConduitObservation.watch(setup.level, end, sources, DELIVERY_TICKS);
        service.putBoolean("Watching", watch != null);
        return watch;
    }

    // Check both ends at opening and reporting. Never inspect the inventories to infer a delivery.
    private static boolean visible(ServerPlayer player, ConduitObservation.Endpoint end) {
        var at = end.conduit().relative(end.arm());
        var level = player.serverLevel();
        if (!level.hasChunkAt(end.conduit()) || !level.hasChunkAt(at)
                || !Copperline.canUse(player, end.conduit(), InteractionHand.MAIN_HAND)
                || !Copperline.canUse(player, at, InteractionHand.MAIN_HAND)) return false;
        var entity = level.getBlockEntity(at);
        if (entity instanceof RandomizableContainerBlockEntity bin && bin.getLootTable() != null) return false;
        if (entity instanceof TieredStorageEntity tier && (!tier.available() || tier.protectedStock() && tier.stock() == null))
            return false;
        return !(entity instanceof BaseContainerBlockEntity container)
            || container.collectComponents().getOrDefault(DataComponents.LOCK, LockCode.NO_LOCK).equals(LockCode.NO_LOCK);
    }

    static CompoundTag view(WorkshopSetup setup) {
        return view(setup, false);
    }

    // The held drawing needs only the short next step. Full bills and readings belong in the live menu.
    private static CompoundTag view(WorkshopSetup setup, boolean menu) {
        var data = new CompoundTag();
        var site = setup.site;
        var line = setup.line;
        var plan = site.plan();
        data.putString("Site", site.id().toString());
        data.putString("Family", plan.family().title);
        data.putString("Branch", plan.branch());
        data.putString("Dimension", setup.level.dimension().location().toString());
        data.putString("Facing", site.lot().forward().getName());
        data.putString("Job", setup.job.product());
        data.putString("JobKey", setup.job.key());
        data.putInt("Stage", plan.stage());
        data.putBoolean("Installed", site.installed());
        data.putBoolean("Structural", setup.structure.isEmpty());
        data.putBoolean("Commissioned", setup.trained() || setup.state.getBoolean("Bench") && !setup.bench
            && setup.state.contains("Learned"));
        data.putBoolean("Powered", setup.power.isEmpty());
        data.putBoolean("BenchFault", setup.benchFault);
        boolean pressJobs = PressOrderGuide.applies(setup);
        boolean mixing = plan.family() == VillageBlueprint.MIX_HOUSE;
        var saw = plan.family() == VillageBlueprint.SAWMILL ? SawmillOrderGuide.read(setup) : null;
        if (menu && saw != null) {
            data.putString("Bill", SawmillOrderGuide.bill(site.lot(), SawmillJobs.find(plan.stage(), setup.job.key())));
            data.putString("Supply", saw.supply());
        }
        var mixer = menu && mixing ? MixingOrderGuide.read(setup) : null;
        if (mixer != null) {
            data.putString("Bill", MixingOrderGuide.bill(site.lot(), setup.job));
            data.putString("Supply", mixer.supply());
        }
        var wash = plan.family() == VillageBlueprint.WASH_HOUSE ? WashOrderGuide.read(setup) : null;
        if (menu && wash != null) {
            data.putString("Bill", WashOrderGuide.bill(site.lot(), setup.job));
            data.putString("Supply", wash.supply() + "\n" + wash.exit());
        }
        boolean batch = pressJobs && setup.job.key().equals("conduit");
        var press = pressJobs && (menu || batch) ? PressOrderGuide.read(setup) : null;
        if (menu && batch) {
            data.putString("Bill", press.bill());
            data.putString("Supply", press.detail());
        }
        String shortage = wash != null ? wash.shortage()
            : saw != null ? saw.shortage() : batch ? press.next() : mixing ? MixingOrderGuide.shortage(setup) : line.shortage(setup.job);
        if (!batch && shortage.isEmpty()) shortage = setup.order.shortage();
        if (mixing && !shortage.isEmpty()) shortage = "Next portion · " + shortage;
        data.putBoolean("Stocked", shortage.isEmpty() && !line.nodes.isEmpty() && (!batch || !press.detail().isEmpty())
            && (saw == null || !saw.supply().isEmpty()));
        data.putInt("Configured", (int) line.nodes.stream().filter(WorkshopConnections.Node::ready).count());
        data.putInt("Total", line.nodes.size());
        var fault = setup.unsafe();
        if (fault.isEmpty()) fault = setup.power;
        if (fault.isEmpty() && wash != null) fault = wash.waitReason();
        if (fault.isEmpty() && mixer != null) fault = mixer.exit();
        if (fault.isEmpty() && saw != null) fault = saw.fault();
        if (fault.isEmpty()) fault = setup.order.heat;
        if (fault.isEmpty()) fault = setup.order.change;
        boolean pending = !line.configured();
        boolean safe = setup.unsafe().isEmpty();
        data.putBoolean("CanRestore", safe && setup.trained());
        data.putBoolean("CanJob", safe && setup.trained() && setup.jobs.size() > 1);
        data.putBoolean("CanPaste", safe && pending);
        data.putBoolean("CanReissue", !setup.trained() && !setup.ready());
        data.putBoolean("Blocked", !fault.isEmpty() || pending);
        data.putString("Fault", fault);
        String connections = (batch || mixing || saw != null || wash != null) && setup.trained() ? "Check changed connections in Repair before stocking."
            : "Apply one marked connection at a time.";
        data.putString("Next", !safe ? fault : pending ? connections
            : !fault.isEmpty() ? fault : !shortage.isEmpty() ? shortage : "Refresh to check recent delivery.");
        var targets = new ListTag();
        var repairs = new ListTag();
        for (var node : line.nodes) {
            targets.add(row(node, null, safe && !node.ready()));
            for (var face : node.target().faces()) repairs.add(row(node, face, safe && setup.trained()));
        }
        data.put("Targets", targets);
        data.put("Repairs", repairs);
        var jobs = new ListTag();
        for (var job : setup.jobs) {
            var row = new CompoundTag();
            row.putString("Key", job.key());
            row.putString("Product", job.product());
            if (menu && press != null && job.key().equals("conduit")) row.putString("Bill", press.bill());
            if (menu && saw != null) row.putString("Bill", SawmillOrderGuide.bill(site.lot(), SawmillJobs.find(plan.stage(), job.key())));
            if (mixer != null) row.putString("Bill", MixingOrderGuide.bill(site.lot(), job));
            if (menu && wash != null) row.putString("Bill", WashOrderGuide.bill(site.lot(), job));
            jobs.add(row);
        }
        data.put("Jobs", jobs);
        return data;
    }

    private static CompoundTag row(WorkshopConnections.Node node, Face face, boolean available) {
        var data = new CompoundTag();
        var target = node.target();
        data.putString("Key", target.key() + (face == null ? "" : "." + face.key()));
        data.putString("Purpose", WorkshopActions.purpose(node, face));
        data.putString("Destination", face == null ? target.destination() :
            face.arm().getName() + " arm · " + face.target().getName() + " face, rule " + (face.rule() + 1));
        data.putString("Faces", WorkshopActions.describeRoute(node, face));
        String state = node.state();
        if (face != null && !node.missing()) {
            if (WorkshopConnections.equivalent(face.read(node.pipe()), face.settings())) state = "ready";
            else if (available) state = "changed";
        }
        data.putString("State", state);
        data.putString("Fault", node.fault());
        data.putLong("Pos", target.pos().asLong());
        data.putBoolean("CanPaste", available);
        return data;
    }
}
