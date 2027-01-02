package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;

/** A revocable permission to work on one anchoring. Neither a building ID nor a location is permission. */
record ConstructionJob(UUID owner, UUID copy, UUID assignment, BlockPos station, UUID installation, boolean masonry, boolean mobile,
                       Item finish) {
    private static final String TOKEN = "ConstructionAssignment", STATION = "ConstructionStation";

    // Post the real owner's event so all claim, hub, gallery and mining listeners still run.
    // Only this exact snapshot is automatic, even if another listener places something too.
    private static final ThreadLocal<BlockSnapshot> PLACEMENT = new ThreadLocal<>();

    static boolean automatic(BlockSnapshot snapshot) {
        return snapshot != null && PLACEMENT.get() == snapshot;
    }

    static boolean vetoed(ServerPlayer player, BlockSnapshot snapshot, Direction face) {
        var outer = PLACEMENT.get();
        PLACEMENT.set(snapshot);
        try {
            return EventHooks.onBlockPlace(player, snapshot, face);
        } finally {
            if (outer == null) PLACEMENT.remove();
            else PLACEMENT.set(outer);
        }
    }

    /** An anchored blueprint keeps its paper. A workshop upgrade is its own guide. */
    static CompoundTag ticket(CompoundTag plot) {
        return plot.getBoolean(MillUpgrade.KEY) ? plot : plot.getCompound(Blueprints.PAPER);
    }

    static ConstructionJob assign(ServerPlayer player, ArtisanGolemEntity worker, GolemWorkstation ws) {
        var ledger = VillageCommissions.ledger(player);
        var plot = Blueprints.active(ledger);
        if (plot.isEmpty() && ledger.contains(MillUpgrade.KEY)) {
            plot = ledger.getCompound(MillUpgrade.KEY);
            String issue = WorkshopBuilder.upgradeIssue(player, plot);
            if (!issue.isEmpty()) {
                Copperline.say(player, "Construction · " + issue + ".");
                return null;
            }
        }
        var ticket = ticket(plot);
        if (!VillageCommissions.mayBuild(player) || !ticket.hasUUID("Copy") || plot.getBoolean("Consumed")
                || !Blueprints.sameWorld(player, plot) || !worker.getBlockPos().closerThan(Blueprints.ground(plot), 64)) {
            Copperline.say(player, "Anchor your blueprint or start a workshop upgrade within 64 blocks of this Artisan in survival first.");
            return null;
        }
        if (!(ws instanceof BlockEntity host) || ws.drawer(player.level()) == null
                || !Blueprints.access(player, worker.getBlockPos()) || !Blueprints.access(player, ws.workstationPos())) {
            Copperline.say(player, "Attach the Artisan to an accessible Project Table or Advanced Refinery.");
            return null;
        }
        var data = host.getPersistentData();
        if (!data.hasUUID(STATION)) {
            data.putUUID(STATION, UUID.randomUUID());
            host.setChanged();
        }
        var token = UUID.randomUUID();
        plot.putUUID(TOKEN, token); // supersedes any unloaded worker, even on the same copy
        boolean masonry = player.getOffhandItem().is(Items.BRICK);
        var site = WorkshopBuilder.site(player, plot);
        var held = player.getOffhandItem();
        var finish = site != null && held.isComponentsPatchEmpty() && WorkshopBuilder.offers(site, held.getItem())
                ? held.getItem() : null;
        boolean mobile = !worker.mobility.fittings.getStackInSlot(0).isEmpty();
        Copperline.say(player, (mobile ? "Construction Golem departing for " : "Station construction assigned at ")
                + Blueprints.ground(plot).toShortString()
                + (masonry ? " · stone brick paving" : " · hold a brick offhand when assigning for stone brick paving")
                + ". Power the Artisan. Keep the station, route and site ticking while away. Use paper again to stop.");
        var job = new ConstructionJob(player.getUUID(), ticket.getUUID("Copy"), token, ws.workstationPos(),
                data.getUUID(STATION), masonry, mobile, finish);
        if (site != null) {
            if (finish != null) Copperline.say(player, "Using " + held.getHoverName().getString() + " where the drawing allows it.");
            var checked = job.check(player, worker, ws, plot, false);
            if (checked != null)
                Copperline.say(player, checked.site == null ? checked.issue
                    : ConstructionMaterials.preview(player, worker, ws, job, checked.site));
        }
        return job;
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.putUUID("Owner", owner);
        tag.putUUID("Copy", copy);
        tag.putUUID(TOKEN, assignment);
        tag.putLong("Position", station.asLong());
        tag.putUUID(STATION, installation);
        tag.putBoolean("Masonry", masonry);
        tag.putBoolean("Mobile", mobile);
        if (finish != null) tag.putString("Finish", BuiltInRegistries.ITEM.getKey(finish).toString());
        return tag;
    }

    static ConstructionJob read(CompoundTag tag) {
        if (!tag.hasUUID("Owner") || !tag.hasUUID("Copy") || !tag.hasUUID(TOKEN)
                || !tag.hasUUID(STATION) || !tag.contains("Position")) return null;
        var id = net.minecraft.resources.ResourceLocation.tryParse(tag.getString("Finish"));
        var finish = tag.contains("Finish") && id != null ? BuiltInRegistries.ITEM.getOptional(id).orElse(null) : null;
        return new ConstructionJob(tag.getUUID("Owner"), tag.getUUID("Copy"), tag.getUUID(TOKEN),
                BlockPos.of(tag.getLong("Position")), tag.getUUID(STATION), tag.getBoolean("Masonry"), tag.getBoolean("Mobile"), finish);
    }

    CompoundTag plot(ServerPlayer player) {
        var ledger = VillageCommissions.ledger(player);
        var plot = VillageProjects.byCopy(ledger, copy, false);
        return !plot.isEmpty() ? plot : VillageProjects.all(ledger).filter(VillageProjects.Entry::upgrade)
                .map(VillageProjects.Entry::data).filter(p -> p.hasUUID("Copy") && copy.equals(p.getUUID("Copy")))
                .findFirst().orElseGet(CompoundTag::new);
    }

    void cancel(ServerPlayer player) {
        var plot = plot(player);
        if (owner.equals(player.getUUID()) && current(plot)) plot.remove(TOKEN);
    }

    boolean current(CompoundTag plot) {
        var paper = ticket(plot);
        return !plot.getBoolean("Consumed") && plot.hasUUID(TOKEN) && assignment.equals(plot.getUUID(TOKEN))
                && paper.hasUUID("Copy") && copy.equals(paper.getUUID("Copy"));
    }

    boolean assignedTo(ServerPlayer viewer, ProjectTableEntity table, CompoundTag plot) {
        var data = table.getPersistentData();
        return owner.equals(viewer.getUUID()) && station.equals(table.getBlockPos()) && current(plot)
                && data.hasUUID(STATION) && installation.equals(data.getUUID(STATION));
    }

    private record Check(WorkshopBuilder.Site site, String issue) {}

    /** Check the assignment again before another worker or a kiln spends for it. No travel or placement here. */
    WorkshopBuilder.Site currentWorkshop(ServerPlayer player, ArtisanGolemEntity worker, GolemWorkstation ws) {
        if (!equals(worker.buildOrder()) || worker.mobility.away()) return null;
        var checked = check(player, worker, ws, plot(player), false);
        return checked == null ? null : checked.site;
    }

    private Check check(ServerPlayer player, ArtisanGolemEntity worker, GolemWorkstation ws, CompoundTag plot, boolean notify) {
        var level = player.serverLevel();
        if (!owner.equals(player.getUUID()) || !current(plot) || !Blueprints.sameWorld(player, plot)) return null;
        if (!(ws instanceof BlockEntity host) || !station.equals(ws.workstationPos())
                || !host.getPersistentData().hasUUID(STATION) || !installation.equals(host.getPersistentData().getUUID(STATION))) {
            if (notify) Copperline.say(player, "Station changed. Reassign construction with paper.");
            return null;
        }
        var ground = Blueprints.ground(plot);
        if (!GolemOperator.ticking(level, ground) || !GolemOperator.ticking(level, station)
                || !GolemOperator.ticking(level, worker.getBlockPos()))
            return new Check(null, "Construction · keep the station and site ticking");
        if (!GolemOperator.canBuild(player) || !Blueprints.access(player, worker.getBlockPos(), true)
                || !Blueprints.access(player, station, true)) return new Check(null, "Construction · check station access");
        if (level.captureBlockSnapshots) return new Check(null, "Construction · waiting for placement");
        var ticket = ticket(plot);
        if (ticket.contains(WorkshopDesign.KEY)) {
            String lock = WorkshopDesign.lock(player, ticket);
            if (!lock.isEmpty()) return new Check(null, "Construction · " + lock);
        }
        var works = WorkshopBuilder.site(player, plot);
        if (ticket == plot) {
            String issue = works == null ? "choose a workshop upgrade" : WorkshopBuilder.upgradeIssue(player, ticket);
            if (!issue.isEmpty()) return new Check(null, "Construction · " + issue);
        }
        if (works != null) {
            var box = works.lot().bounds();
            for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++)
                for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++)
                    if (!GolemOperator.ticking(level, new BlockPos(x << 4, ground.getY(), z << 4)))
                        return new Check(null, "Construction · keep the whole workshop ticking");
            var area = works.lot().accessible(player, true);
            if (area == null || (ticket == plot
                    ? VillageCommissions.Villages.in(level).overlapsOther(area, ticket.getUUID("BuildingId"), works.lot())
                    : VillageCommissions.Villages.in(level).overlaps(area)))
                return new Check(null, "Construction · check workshop boundaries and access");
        }
        return new Check(works, "");
    }

    /** One server-thread transaction. World matches, authority and inventory are always read afresh. */
    String advance(ServerPlayer player, ArtisanGolemEntity worker, GolemWorkstation ws) {
        return advance(player, worker, ws, null);
    }

    String advance(ServerPlayer player, ArtisanGolemEntity worker, GolemWorkstation ws, MobileGolem body) {
        var level = player.serverLevel();
        var trip = worker.builder;
        if (mobile && (worker.getLevel() != level || !equals(worker.buildOrder()) || worker.mobility.away() != (body != null)
                || body != null && (!worker.mobility.owns(body) || body.dock() != worker
                || worker.mobility.phase() != GolemMobility.Phase.OUTBOUND))) return null;
        var plot = plot(player);
        var check = check(player, worker, ws, plot, true);
        if (check == null) return null;
        if (!check.issue.isEmpty()) return check.issue;
        if (check.site != null) {
            try {
                return WorkshopBuilder.advance(this, player, worker, ws, body, check.site);
            } finally {
                GolemOrders.returnChange(player);
            }
        }
        var ground = Blueprints.ground(plot);
        var ticket = ticket(plot);
        var cells = Blueprints.cells(player, plot);
        if (cells.isEmpty()) return "Construction · check the plan at the site";
        var missing = new ArrayList<ConstructionPlan.Cell>();
        var covered = new HashSet<Long>();
        for (var cell : cells) {
            var pos = ground.offset(cell.offset());
            if (!GolemOperator.ticking(level, pos) || !level.hasChunksAt(pos.offset(-1, 0, -1), pos.offset(1, 0, 1)) || !Blueprints.access(player, pos, true))
                return "Construction · load and check access at " + pos.toShortString();
            covered.add(pos.asLong());
            if (cell.matches(level, pos)) continue;
            // Create represents the wheel gap as air even once its controller exists.
            // Let the Artisan finish the shell while the owner fits and powers the pair.
            if (cell.symbol() == CrushingHouse.GAP && (level.getBlockState(pos).is(Blocks.AIR)
                    || level.getBlockState(pos).is(cell.sample().getBlock()))) {
                missing.add(cell);
                continue;
            }
            if (cell.needsCover(level, pos))
                return "Construction · " + cell.guide(level, pos) + " at " + pos.toShortString();
            if (cell.clearance() || !level.isEmptyBlock(pos) || level.getBlockEntity(pos) != null) {
                if (GardenStep.isBed(cell.symbol()))
                    return "Construction · " + GardenStep.instruction(level, pos, cell.symbol());
                return "Construction · clear " + pos.toShortString() + " by hand";
            }
            missing.add(cell);
        }
        var lot = WorkshopLot.of(WorkshopLot.family(ticket), ground, Blueprints.facing(plot));
        var area = lot == null ? covered : lot.accessible(player, true);
        if (area == null || VillageCommissions.Villages.in(level).overlaps(area))
            return "Construction · check workshop boundaries and access";
        if (missing.isEmpty()) {
            Blueprints.refresh(player, plot);
            return null;
        }
        // Exact surveyed needs and masonry precede interchangeable trims at the same height.
        // The pavilion's hanging lanterns need their upper beam first.
        var order = Comparator.comparingInt((ConstructionPlan.Cell c) -> c.symbol() == '*' ? Integer.MAX_VALUE : c.offset().getY());
        if (mobile) order = order.thenComparingInt(c -> trip.priority(ground.offset(c.offset())));
        missing.sort(order.thenComparingInt(c -> c.symbol() == 0 || c.symbol() == 'T' ? 0 : 1));
        var table = ws.drawer(level);
        // A survey may have 4,096 cells. Index exact materials once, and filter the shelf only
        // once per kind of flexible fitting, never once per cell.
        var stock = new java.util.LinkedHashMap<Item, ItemStack>();
        if (table == null) return "Construction · reconnect the drawer";
        if (body == null && ws == table && masonry) table.coordinator().beforePaving(player, this);
        if (body != null) {
            var load = trip.load();
            if (!load.isEmpty() && safe(load.getItem())) stock.put(load.getItem(), load);
        } else for (var group : table.spendableGroups()) {
            var sample = group.getKey();
            if (sample.isComponentsPatchEmpty() && safe(sample.getItem())) stock.put(sample.getItem(), sample);
        }
        var fittings = new HashMap<Character, List<ItemStack>>();
        String progress = "Construction · " + missing.size() + " left · ";
        ConstructionPlan.Cell demand = null;
        for (var cell : missing) {
            if (mobile && demand != null && cell.offset().getY() > demand.offset().getY()) break;
            var pos = ground.offset(cell.offset());
            for (var stack : candidates(cell, stock, fittings)) {
                var context = context(player, pos, stack);
                var state = ((BlockItem)stack.getItem()).getBlock().getStateForPlacement(context);
                if (state == null || !state.canSurvive(level, pos) || !context.getClickedPos().equals(pos)
                        || cell.symbol() == 0 && !cell.alternatives().contains(state.getBlock())
                        && !VillageSchematics.matches(state, cell.sample(), cell.properties())) continue;
                if (!Blueprints.access(player, pos) || !current(plot) || !level.isEmptyBlock(pos))
                    return progress + "check access at " + pos.toShortString();
                if (mobile) {
                    if (!pos.closerThan(worker.getBlockPos(), CopperlineConfig.mobileRange()))
                        return progress + "move dock closer to " + pos.toShortString();
                    if (body == null) {
                        int count = (int)missing.stream().filter(c -> c.offset().getY() == cell.offset().getY()
                                && allowed(c, stack.getItem())).limit(16).count();
                        return trip.dispatch(table, pos, stack, count);
                    }
                    if (!pos.equals(trip.target())) {
                        trip.aim(pos);
                        return worker.mobility.status();
                    }
                    if (!body.buildMotion.ready(body, pos)) return "Worker out of reach";
                }
                boolean placed = place(player, table, cell, pos, stack, context, body == null ? null : trip);
                if (placed && missing.size() == 1) Blueprints.refresh(player, plot);
                if (placed) progress = "Construction · " + (missing.size() - 1) + " left · ";
                return progress + (placed ? "placed " : "cannot place ") + stack.getHoverName().getString()
                        + " at " + pos.toShortString();
            }
            if (demand == null && (allowed(cell, Items.STONE_BRICKS) || allowed(cell, Items.STONE))) demand = cell;
        }
        if (body != null) return "Returning surplus for the next course";
        if (demand != null) {
            var id = ticket.hasUUID("BuildingId") ? ticket.getUUID("BuildingId") : copy;
            var site = new ConstructionSupply.Site(owner, id, level.dimension().location(), ground, Blueprints.facing(plot));
            var target = allowed(demand, Items.STONE_BRICKS) ? Items.STONE_BRICKS : Items.STONE;
            var requested = demand;
            return progress + ConstructionMaterials.supply(player, worker, ws, site, target, item -> allowed(requested, item));
        }
        var first = missing.getFirst();
        if (GardenStep.isBed(first.symbol()))
            return progress + GardenStep.instruction(level, ground.offset(first.offset()), first.symbol());
        return progress + "supply or fit " + first.label(level.dimensionType().ultraWarm())
                + " at " + ground.offset(first.offset()).toShortString();
    }

    private List<ItemStack> candidates(ConstructionPlan.Cell cell, Map<Item, ItemStack> stock,
                                       Map<Character, List<ItemStack>> fittings) {
        if (cell.symbol() != 0 && cell.alternatives().isEmpty())
            return fittings.computeIfAbsent(cell.symbol(), key -> stock.values().stream()
                    .filter(stack -> allowed(cell, stack.getItem())).toList());
        var exact = stock.get(cell.sample().getBlock().asItem());
        if (cell.alternatives().isEmpty()) return exact == null ? List.of() : List.of(exact);
        var choices = new ArrayList<ItemStack>();
        if (exact != null) choices.add(exact);
        for (var alternative : cell.alternatives()) {
            var stack = stock.get(alternative.asItem());
            if (stack != null) choices.add(stack);
        }
        return choices;
    }

    // No machinery, multi-block items, block entities, drainage, replacement or automatic excavation.
    static boolean safe(Item item) {
        if (!(item instanceof BlockItem bi) || bi.getClass() != BlockItem.class
                || !BuiltInRegistries.ITEM.getKey(item).getNamespace().equals("minecraft")) return false;
        var type = bi.getBlock().getClass();
        return type == Block.class || type == FenceBlock.class || type == WallBlock.class
                || type == LanternBlock.class || type == SlabBlock.class;
    }

    boolean allowed(ConstructionPlan.Cell cell, Item item) {
        if (!safe(item)) return false;
        var block = ((BlockItem)item).getBlock();
        if (cell.alternatives().contains(block)) return true;
        var state = block.defaultBlockState();
        return switch (cell.symbol()) {
            case 'F', 'Z' -> block == Blocks.STONE_BRICKS || !masonry && (state.is(BlockTags.PLANKS)
                    || block == Blocks.COBBLESTONE || block == Blocks.SMOOTH_STONE
                    || block == Blocks.POLISHED_BLACKSTONE_BRICKS || block == Blocks.END_STONE_BRICKS
                    || block == Blocks.CUT_SANDSTONE || block == Blocks.TERRACOTTA);
            case 'P' -> state.is(BlockTags.FENCES) || state.is(BlockTags.WALLS);
            case '|' -> block == Blocks.COBBLESTONE || block == Blocks.STONE_BRICKS || state.is(BlockTags.PLANKS);
            case 'L' -> block == Blocks.LANTERN || block == Blocks.SOUL_LANTERN;
            case '*' -> block == Blocks.LANTERN;
            case '#' -> state.is(BlockTags.PLANKS);
            case '=' -> state.is(BlockTags.WOODEN_SLABS);
            case 'R' -> state.is(BlockTags.PLANKS) || state.is(BlockTags.SLABS);
            case 0, 'T', 'J' -> cell.sample().is(block);
            default -> false;
        };
    }

    private static BlockPlaceContext context(ServerPlayer player, BlockPos pos, ItemStack sample) {
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, pos, false);
        return new BlockPlaceContext(player.level(), player, InteractionHand.MAIN_HAND, sample.copyWithCount(1), hit);
    }

    private static boolean place(ServerPlayer player, ProjectTableEntity table, ConstructionPlan.Cell cell,
                                 BlockPos pos, ItemStack sample, BlockPlaceContext context, BuilderTrip trip) {
        var level = player.serverLevel();
        var paid = trip != null ? sample.copyWithCount(1) : table.tryWithdrawMatching(s -> ItemStack.isSameItemSameComponents(s, sample), 1);
        if (paid.isEmpty()) return false;
        var snapshot = BlockSnapshot.create(level.dimension(), level, pos);
        boolean keep = false;
        try {
            if (!((BlockItem)paid.getItem()).place(context).consumesAction()) return false;
            if (vetoed(player, snapshot, Direction.UP) || !cell.matches(level, pos)) return false;
            if (trip != null) trip.spent(pos);
            keep = true;
            level.sendParticles(ParticleTypes.WAX_ON, pos.getX() + .5, pos.getY() + 1, pos.getZ() + .5, 8, .3, .1, .3, .03);
            return true;
        } finally {
            if (!keep) {
                if (!level.isEmptyBlock(pos)) snapshot.restore(snapshot.getFlags() | Block.UPDATE_CLIENTS);
                if (trip == null) {
                    var refund = table.depositDrawer(-1, paid, false);
                    if (!refund.isEmpty()) {
                        player.getInventory().placeItemBackInInventory(refund);
                        GolemOrders.returnChange(player);
                    }
                }
            }
        }
    }
}
