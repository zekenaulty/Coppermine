package dev.zythis.coppermine;

import java.util.Comparator;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager.Occupancy;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Commissions use ordinary villagers and their meeting-place POI in any dimension. */
final class VillageCommissions {
    static final int REACH = 40;
    private static final String RESIDENT = "CopperlineSettlement";
    static final String PROJECT = "ActiveProject";

    private static final String CLAIM = "[Inspect and claim]";

    private VillageCommissions() {}

    static String inspectionHint(CompoundTag project) {
        String start = "Choose Inspect and claim at a village board or in Commissions while trading there. "
            + "With an empty main hand, crouch-use ";
        if (!project.contains("Origin"))
            return start + "any adult resident of the same village. In chat, choose " + CLAIM + ".";

        // A player can read the plan away from the job. Only inspection can decide who is available then.
        var contract = VillageIndustry.contract(project.getString("Plan"));
        String role = contract == null ? "specialist" : contract.role().title;
        return start + "the original " + role + ". If they died or aren't loaded, use another " + role
            + " in that village. In chat, choose " + VillageIndustry.CLAIM + ".";
    }

    static String parcelLabel(ItemStack parcel) {
        return (parcel.getCount() == 1 ? "" : parcel.getCount() + " × ") + parcel.getHoverName().getString();
    }

    static String paidParcel(ItemStack parcel, RewardDelivery.Receipt receipt) {
        String destination = receipt.belt() == 0 ? receipt.backpack() + " to backpack"
            : receipt.backpack() == 0 ? receipt.belt() + " to Work Belt"
            : receipt.belt() + " to Work Belt, " + receipt.backpack() + " to backpack";
        return parcelLabel(parcel) + " (" + destination + ")";
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(VillageCommissions::commands);
        NeoForge.EVENT_BUS.addListener(VillageCommissions::loaded);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, VillageCommissions::interact);
    }

    // Chunk load includes old saves. Read native starts directly, never recursively
    // request a chunk during this event or mutate saved data from worldgen workers.
    private static void loaded(net.neoforged.neoforge.event.level.ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()) return;
        for (var start : event.getChunk().getAllStarts().values()) {
            if (start.isValid() && start.getStructure() instanceof SurveyStructure
                    && !start.getPieces().isEmpty() && start.getPieces().getFirst() instanceof SurveyTerrainPiece terrain
                    && terrain.villageLand(terrain.site().center()))
                Villages.in(level).link(terrain);
        }
    }

    static CompoundTag ledger(ServerPlayer player) {
        return Copperline.child(Copperline.data(player), "VillageCommissions");
    }

    private static boolean eligible(ServerPlayer player) {
        return !(player instanceof FakePlayer) && !player.isSpectator() && player.isAlive();
    }

    static boolean mayBuild(ServerPlayer player) {
        return eligible(player) && !player.isCreative() && player.gameMode.getGameModeForPlayer() != net.minecraft.world.level.GameType.ADVENTURE && !HubContent.guarded(player, player.level());
    }

    static final class Villages extends SavedData {
        private final CompoundTag villages;
        private final CompoundTag workshops = new CompoundTag();
        final CompoundTag structures = new CompoundTag();

        java.util.stream.Stream<UUID> buildingIds() {
            return java.util.stream.Stream.concat(workshops.getAllKeys().stream(), structures.getAllKeys().stream())
                .<UUID>mapMulti((key, out) -> {
                    try { out.accept(UUID.fromString(key)); }
                    catch (IllegalArgumentException invalid) { /* Ignore an unreadable entry. */ }
                });
        }
        final MillRecovery mills = new MillRecovery();
        final WorkshopSpecialists specialists = new WorkshopSpecialists();
        private final java.util.Map<Long, String> byStart = new java.util.HashMap<>();
        private final Set<String> unlinked = new java.util.HashSet<>();

        private Villages() { this(new CompoundTag()); }

        private Villages(CompoundTag saved) {
            villages = saved;
            for (var id : villages.getAllKeys()) {
                var town = site(id);
                if (town.contains("Island")) byStart.put(new ChunkPos(BlockPos.of(town.getLong("Island"))).toLong(), id);
                else unlinked.add(id);
            }
        }

        static Villages load(CompoundTag saved, HolderLookup.Provider lookup) {
            var registry = new Villages(saved.getCompound("Villages"));
            registry.workshops.merge(saved.getCompound("Workshops"));
            if (saved.contains("Structures")) registry.structures.merge(saved.getCompound("Structures"));
            else for (var id : registry.villages.getAllKeys())
                CompletedBuilding.recover(registry.structures, id, registry.site(id).getCompound("Plots"));
            for (String key : registry.workshops.getAllKeys())
                registry.index(key, registry.workshops.getCompound(key));
            return registry;
        }

        static Villages in(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(new Factory<>(Villages::new, Villages::load), "coppermine_village_commissions");
        }

        @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
            tag.put("Villages", villages.copy());
            tag.put("Workshops", workshops.copy());
            tag.put("Structures", structures.copy());
            return tag;
        }

        CompoundTag site(String id) {
            return villages.getCompound(id);
        }

        // Only real native starts count. Never predict from the seed or load distant chunks
        // to open a commission board. Dimension storage separates identical team coordinates.
        String islandAt(ServerLevel level, BlockPos pos) {
            var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null) return "";
            var structure = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE)
                .get(ExplorationSites.STRUCTURE);
            if (!(structure instanceof SurveyStructure)) return "";
            for (long ref : chunk.getReferencesForStructure(structure)) {
                var origin = level.getChunkSource().getChunkNow(ChunkPos.getX(ref), ChunkPos.getZ(ref));
                if (origin == null) {
                    // A player at the far end of a works street may have a short view distance.
                    if (byStart.containsKey(ref)) return byStart.get(ref);
                    continue;
                }
                var start = origin.getStartForStructure(structure);
                if (start != null && start.isValid() && !start.getPieces().isEmpty()
                        && start.getPieces().getFirst() instanceof SurveyTerrainPiece terrain
                        && new ChunkPos(terrain.site().center()).toLong() == ref && terrain.villageLand(pos))
                    return link(terrain);
            }
            return "";
        }

        String link(SurveyTerrainPiece terrain) {
            var anchor = terrain.site().center();
            var ref = new ChunkPos(anchor).toLong();
            var linked = byStart.get(ref);
            if (linked != null) return linked;
            // Adopt pre-update commission records on this landmass, preserving the original
            // UUID for existing reputation, project and payout keys.
            var old = unlinked.stream().filter(id -> terrain.villageLand(center(id)))
                .sorted(Comparator.<String>comparingDouble(id -> center(id).distSqr(anchor)).thenComparing(id -> id))
                .toList();
            var id = old.isEmpty() ? UUID.randomUUID().toString() : old.getFirst();
            var town = Copperline.child(villages, id);
            if (old.isEmpty()) town.putLong("Center", anchor.asLong());
            town.putLong("Island", anchor.asLong());
            if (terrain.hasTerraces()) town.putBoolean("Terraces", true);
            for (int i = 1; i < old.size(); i++) {
                // Several old bells could each have issued projects. Unify the public works
                // once. Private records follow their owner when they next use this board.
                var other = site(old.get(i));
                increment(town, "VillageXp", other.getInt("VillageXp"));
                var districts = other.getCompound("DistrictXp");
                for (var key : districts.getAllKeys())
                    increment(Copperline.child(town, "DistrictXp"), key, districts.getInt(key));
                var plots = other.getCompound("Plots");
                for (var key : plots.getAllKeys())
                    Copperline.child(town, "Plots").putLongArray(old.get(i) + "/" + key, plots.getLongArray(key));
                for (var key : structures.getAllKeys()) {
                    var site = structures.getCompound(key);
                    if (site.getString("Village").equals(old.get(i))) site.putString("Village", id);
                }
                for (var key : workshops.getAllKeys()) {
                    var lot = workshops.getCompound(key);
                    if (lot.getString("Village").equals(old.get(i))) lot.putString("Village", id);
                }
                if (!town.hasUUID("Fitter") && other.hasUUID("Fitter")) town.putUUID("Fitter", other.getUUID("Fitter"));
                Copperline.child(town, "FormerBells").putBoolean(old.get(i), true);
                villages.remove(old.get(i));
            }
            unlinked.removeAll(old);
            byStart.put(ref, id);
            setDirty();
            return id;
        }

        String register(ServerLevel level, BlockPos bell) {
            var island = islandAt(level, bell);
            if (!island.isEmpty()) return island;
            // Outside survey villages, a replacement bell still retains the original address.
            var existing = unlinked.stream().filter(id -> center(id).closerThan(bell, 24))
                .min(Comparator.comparingDouble(id -> center(id).distSqr(bell)));
            if (existing.isPresent()) return existing.get();
            var id = UUID.randomUUID().toString();
            Copperline.child(villages, id).putLong("Center", bell.asLong());
            unlinked.add(id);
            setDirty();
            return id;
        }

        BlockPos center(String id) {
            return BlockPos.of(site(id).getLong("Center"));
        }

        CompoundTag workshop(UUID id) { return workshops.getCompound(id.toString()); }

        /** Inspect the original machine only. The saved crank position stays fixed through every tier. */
        CompoundTag workshopAt(BlockPos machine, VillageBlueprint family) {
            CompoundTag found = null;
            for (var key : workshops.getAllKeys()) {
                var record = workshops.getCompound(key);
                if (!family.name().equals(record.getString("Family")) || !record.contains("Ground", 4)) continue;
                var facing = net.minecraft.core.Direction.byName(record.getString("Facing"));
                if (facing == null || !facing.getAxis().isHorizontal()) continue;
                var lot = WorkshopLot.of(family, BlockPos.of(record.getLong("Ground")), facing, WorkshopLot.floorMill(record));
                if (!WorkshopPlan.anchor(lot, family).equals(machine)) continue;
                if (found != null || !record.hasUUID("BuildingId") || !key.equals(record.getUUID("BuildingId").toString())
                        || !record.contains("Drive", 4) || record.getLong("Drive") != lot.drive(family).asLong())
                    return new CompoundTag();
                found = record;
            }
            return found == null ? new CompoundTag() : found;
        }

        CompoundTag millAt(BlockPos stone) { return workshopAt(stone, VillageBlueprint.MILL_HOUSE); }

        void establish(UUID id, CompoundTag data) {
            if (workshops.contains(id.toString())) return;
            workshops.put(id.toString(), data);
            index(id.toString(), data);
            setDirty();
        }

        private void index(String key, CompoundTag data) {
            specialists.index(key, data);
            mills.index(key, data);
        }

        boolean overlaps(Set<Long> positions) {
            return overlapsOther(positions, null, null);
        }

        /** Ordinary builds have no exception. A conversion keeps its own lot and at most one paid plot. */
        boolean overlapsOther(Set<Long> positions, UUID id, WorkshopLot lot) {
            var selected = id == null ? null : workshop(id);
            if (selected != null && (lot == null || !selected.hasUUID("BuildingId") || !id.equals(selected.getUUID("BuildingId"))
                    || ConstructionPlan.works(selected.getString("Family")) == null
                    || selected.getLong("Ground") != lot.ground().asLong()
                    || !selected.getString("Facing").equals(lot.forward().getName()))) return true;
            for (var key : workshops.getAllKeys())
                if ((id == null || !key.equals(id.toString())) && WorkshopLot.intersects(workshops.getCompound(key), positions))
                    return true;
            boolean skipped = false;
            for (var village : villages.getAllKeys()) {
                var town = site(village);
                var plots = town.getCompound("Plots");
                for (var key : plots.getAllKeys()) {
                    var cells = plots.getLongArray(key);
                    if (java.util.Arrays.stream(cells).noneMatch(positions::contains)) continue;
                    if (selected == null || skipped || !village.equals(selected.getString("Village"))
                            || !paidWorkshopPlot(town, key, cells, selected, lot)) return true;
                    skipped = true;
                }
            }
            return false;
        }

        private static boolean paidWorkshopPlot(CompoundTag town, String key, long[] cells, CompoundTag mill, WorkshopLot lot) {
            // Older saves predate Commissioned. Identity and the exact inspection footprint still have to match.
            if (!mill.hasUUID("Builder") || mill.contains("Commissioned") && !mill.getBoolean("Commissioned")) return false;
            var plan = ConstructionPlan.works(mill.getString("Family"));
            if (plan == null || !plan.workshop()) return false;
            String name = mill.getUUID("Builder") + "/" + plan.name();
            if (!key.equals(name)) {
                int split = key.indexOf('/');
                if (split < 1 || !key.substring(split + 1).equals(name)
                        || !town.getCompound("FormerBells").getBoolean(key.substring(0, split))) return false;
            }
            return java.util.Arrays.equals(cells, plan.cells(lot.ground().above(), lot.forward(), lot.floorMill()).stream()
                .mapToLong(cell -> cell.pos().asLong()).toArray());
        }
    }

    private static BlockPos bell(ServerLevel level, BlockPos around) {
        return level.getPoiManager().findClosest(type -> type.is(PoiTypes.MEETING),
            level::hasChunkAt, around, REACH, Occupancy.ANY).orElse(null);
    }

    static String settlement(ServerLevel level, Villager villager) {
        var registry = Villages.in(level);
        var resident = villager.getPersistentData();
        var island = registry.islandAt(level, villager.blockPosition());
        if (!island.isEmpty()) {
            resident.putString(RESIDENT, island);
            return island;
        }
        var existing = resident.getString(RESIDENT);
        if (registry.site(existing).contains("Center") && registry.center(existing).closerThan(villager.blockPosition(), REACH * 2))
            return existing;
        var square = bell(level, villager.blockPosition());
        if (square == null) return "";
        var id = registry.register(level, square);
        resident.putString(RESIDENT, id);
        return id;
    }

    /**
     * The settlement a place belongs to, as a resident standing there would find it: the survey village whose land it
     * is on, or else the village of the nearest meeting bell within reach. Empty without either.
     */
    static String settlementAt(ServerLevel level, BlockPos pos) {
        var registry = Villages.in(level);
        var island = registry.islandAt(level, pos);
        if (!island.isEmpty()) return island;
        var square = bell(level, pos);
        return square == null ? "" : registry.register(level, square);
    }

    private static void interact(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer player)
                || !(event.getTarget() instanceof Villager villager) || villager.isBaby() || !eligible(player)) return;
        boolean briefs = player.isShiftKeyDown() && (player.getMainHandItem().isEmpty() || player.getMainHandItem().is(Items.PAPER));
        if (!briefs) {
            if (!villager.isTrading() && !villager.isSleeping()) stock(villager);
            return;
        }
        var id = settlement(player.serverLevel(), villager);
        if (id.isEmpty()) {
            Copperline.say(player, "I need a village meeting bell nearby before I can offer commissions.");
        } else {
            var data = ledger(player);
            adoptRecords(data, Villages.in(player.serverLevel()).site(id), id);
            data.putUUID("Contact", villager.getUUID());
            data.putString("ContactDimension", player.level().dimension().location().toString());
            boards(player, villager, id);
        }
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    /** Add one town parcel to the merchant's existing offers without rerolling legacy stock. */
    static void stock(Villager villager) {
        var job = villager.getVillagerData().getProfession();
        if (job == VillagerProfession.NONE || job == VillagerProfession.NITWIT) return;
        ItemStack parcel;
        int cost;
        if (job == LineFitter.JOB.get()) {
            parcel = new ItemStack(com.simibubi.create.AllBlocks.CHUTE.get(), 4);
            cost = 2;
        } else if (job == VillagerProfession.FARMER) {
            parcel = new ItemStack(ExpeditionContent.SEEDS.get(), 4);
            cost = 2;
        } else if (job == VillagerProfession.LEATHERWORKER) {
            parcel = new ItemStack(BeltContent.BELT.get());
            cost = 5;
        } else if (job == VillagerProfession.CARTOGRAPHER) {
            parcel = new ItemStack(BeltContent.BELT.get());
            cost = 4;
        } else if (job == VillagerProfession.TOOLSMITH || job == VillagerProfession.MASON) {
            parcel = new ItemStack(ProjectTableContent.BARREL_DRAWER.get());
            cost = 6;
        } else {
            parcel = new ItemStack(ExpeditionContent.FIBRE.get(), 4);
            cost = 2;
        }
        var offers = villager.getOffers();
        // Preserve the resident's prices, demand, uses and rewards when retiring its old bag parcel.
        for (int index = 0; index < offers.size(); index++) {
            var offer = offers.get(index);
            if (!offer.getResult().is(ExpeditionContent.BAG.get())) continue;
            var replacement = LegacyFieldBag.upgrade(offer.getResult(), villager.registryAccess());
            if (replacement.isEmpty()) continue;
            // Merchant results are templates. Each purchased belt receives its own identity when used.
            var data = BeltContent.read(replacement);
            data.remove("BeltId");
            BeltContent.write(replacement, data);
            offers.set(index, replaceResult(villager, offer, replacement));
        }
        if (offers.stream().noneMatch(offer -> offer.getResult().is(parcel.getItem())))
            offers.add(new MerchantOffer(new ItemCost(Items.EMERALD, cost), parcel, 6, 2, .05f));
    }

    /** Change only the output. The trade's prices, demand, uses and reward flags belong to this resident. */
    static MerchantOffer replaceResult(Villager villager, MerchantOffer offer, ItemStack replacement) {
        var ops = villager.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var saved = MerchantOffer.CODEC.encodeStart(ops, offer).result().orElse(null);
        if (!(saved instanceof CompoundTag tag)) return offer;
        tag.put("sell", replacement.save(villager.registryAccess()));
        return MerchantOffer.CODEC.parse(ops, tag).result().orElse(offer);
    }

    static void adoptRecords(CompoundTag data, CompoundTag town, String id) {
        for (var old : town.getCompound("FormerBells").getAllKeys()) {
            var rep = data.getCompound("Reputation");
            if (rep.contains(old)) {
                increment(rep, id, rep.getInt(old));
                rep.remove(old);
            }
            for (var field : java.util.List.of("Paid", "IndustrialPaid")) {
                var paid = data.getCompound(field);
                if (paid.contains(old)) {
                    Copperline.child(paid, id).merge(paid.getCompound(old));
                    paid.remove(old);
                }
            }
            VillageProjects.all(data).filter(e -> e.commission() || e.pending()).map(VillageProjects.Entry::data)
                .filter(p -> old.equals(p.getString("Village"))).forEach(p -> p.putString("Village", id));
        }
    }

    private static void status(ServerPlayer player) {
        var level = player.serverLevel();
        var registry = Villages.in(level);
        var id = registry.islandAt(level, player.blockPosition());
        if (!id.isEmpty()) {
            var town = registry.site(id);
            var center = BlockPos.of(town.getLong("Island"));
            Copperline.say(player, "Island village at " + center.toShortString() + " · " + VillageIndustry.progress(town));
            VillageIndustry.specialties(player, town);
            if (town.getBoolean("Terraces"))
                Copperline.say(player, "Founding plots by the barn · 11 × 9 each. Face south from "
                    + center.offset(-24, 1, 26).toShortString() + " or " + center.offset(34, 1, 26).toShortString()
                    + ". Check the ground before building.");
        }
        Copperline.say(player, "Crouch-use an adult villager for commissions. Use /coppermine village recruit near a bell, bed and vise.");
    }

    private static void boards(ServerPlayer player, Villager villager, String id) {
        var data = ledger(player);
        int reputation = data.getCompound("Reputation").getInt(id);
        int trust = data.getCompound("Trust").getInt(villager.getUUID().toString());
        var town = Villages.in(player.serverLevel()).site(id);
        if (town.contains("Island")) Copperline.say(player, "Island village at "
            + BlockPos.of(town.getLong("Island")).toShortString() + " · " + VillageIndustry.progress(town));
        Copperline.say(player, "Village commissions · Village reputation " + reputation + " · " + villager.getName().getString() + " trust " + trust);
        if (VillageProjects.all(data).findAny().isPresent()) action(player, "[My projects]", "board projects");
        if (data.contains(PROJECT)) {
            var idArg = " " + new VillageProjects.Entry(PROJECT, data.getCompound(PROJECT)).id();
            action(player, "[Plan and coordinates]", "plan" + idArg);
            action(player, CLAIM, "inspect" + idArg);
            action(player, "[Cancel commission]", "cancel" + idArg);
            return;
        }
        if (VillageIndustry.active(player)) {
            VillageIndustry.offerBoard(player, villager, id);
            return;
        }
        if (data.contains(VillageBoard.PENDING)) {
            action(player, "[Set aside my blueprint]", "board cancel " + new VillageProjects.Entry(
                VillageBoard.PENDING, data.getCompound(VillageBoard.PENDING)).id());
            return;
        }
        for (var plan : VillageBlueprint.values()) {
            if (paid(data, id, plan) || plan.needsCoolerWorld(player.level())) continue;
            if (plan == VillageBlueprint.DEPOT && reputation < 180) continue;
            action(player, "[" + plan.title + " · " + plan.xp + " XP · " + plan.marks + " " + plan.skill
                + " · " + parcelLabel(plan.reward.get()) + "]", "board take " + plan.name().toLowerCase(Locale.ROOT));
        }
        Copperline.say(player, "Choose a commission for a handheld blueprint. Face into your plot and use it on the ground corner.");
        Copperline.say(player, "A village noticeboard lists every job here, with what each needs and pays.");
        if (town.getBoolean("Terraces")) action(player, "[Find the founding plots]", "");
        VillageIndustry.offerBoard(player, villager, id);
    }

    static void action(ServerPlayer player, String label, String action) {
        player.sendSystemMessage(Component.literal(label).withStyle(style -> style.withColor(ChatFormatting.AQUA)
            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/coppermine village" + (action.isEmpty() ? "" : " " + action)))));
    }

    static boolean paid(CompoundTag data, String village, VillageBlueprint plan) {
        return data.getCompound("Paid").getCompound(village).getBoolean(plan.name());
    }

    static boolean resident(ServerLevel level, Villager villager) {
        return villager != null && villager.isAlive() && !villager.isBaby() && level.getEntity(villager.getUUID()) == villager;
    }

    static Villager contact(ServerPlayer player, CompoundTag data, int range) {
        if (!data.hasUUID("Contact") || !data.getString("ContactDimension").equals(player.level().dimension().location().toString()))
            return null;
        var level = player.serverLevel();
        if (!(level.getEntity(data.getUUID("Contact")) instanceof Villager villager)
                || !villager.isAlive() || villager.isBaby()) return null;
        if (villager.distanceToSqr(player) <= range * range) return villager;
        // Only plot selection can cross the island. Inspection still requires a return visit.
        if (range < REACH) return null;
        var registry = Villages.in(level);
        var id = registry.islandAt(level, player.blockPosition());
        return !id.isEmpty() && id.equals(registry.islandAt(level, villager.blockPosition())) ? villager : null;
    }

    static int accept(ServerPlayer player, VillageBlueprint plan) {
        return acceptAt(player, plan, player.blockPosition(), player.getDirection(), new CompoundTag());
    }

    static int acceptAt(ServerPlayer player, VillageBlueprint plan, BlockPos anchor, Direction direction, CompoundTag pending) {
        var data = ledger(player);
        var villager = contact(player, data, REACH);
        if (!mayBuild(player) || villager == null) {
            Copperline.say(player, "Talk to an adult resident and choose a plot nearby or on the same village island.");
            return 0;
        }
        var level = player.serverLevel();
        var id = settlement(level, villager);
        if (id.isEmpty()) return 0;
        adoptRecords(data, Villages.in(level).site(id), id);
        if (plan.needsCoolerWorld(level)) {
            Copperline.say(player, VillageBlueprint.WATER_WARNING);
            return 0;
        }
        if (paid(data, id, plan) || !VillageProjects.job(data, id, plan.name(), false).isEmpty()
                || pending.isEmpty() && !VillageProjects.job(data, id, plan.name(), true).isEmpty()) return 0;
        if (plan == VillageBlueprint.DEPOT && data.getCompound("Reputation").getInt(id) < 180) {
            Copperline.say(player, "The receiving depot calls for 180 village reputation.");
            return 0;
        }
        // New paperless canopies use the raised roof too. Existing tickets keep their issued geometry.
        boolean layout2 = pending.isEmpty() ? plan == VillageBlueprint.CANOPY : pending.getInt("LayoutVersion") == 2;
        var cells = plan.cells(anchor, direction, layout2);
        if (!validPlot(player, cells)) return 0;
        var covered = footprint(player, plan, anchor.below(), direction, cells);
        if (covered == null) return 0;
        if (Villages.in(level).overlaps(covered) || VillageProjects.overlaps(player, covered)) {
            Copperline.say(player, "Choose a fresh plot clear of other projects and completed village works.");
            return 0;
        }
        long missing = cells.stream().filter(cell -> cell.symbol() != 'A' && !VillagePavilion.socket(cell.symbol()))
            .filter(cell -> !VillageBlueprint.matches(level, cell)).limit(4).count();
        if (missing < 4) {
            Copperline.say(player, "This plot already matches the plan. Select a plot that needs at least four new fittings or blocks.");
            return 0;
        }
        var project = VillageProjects.start(data, PROJECT);
        project.putString("Village", id);
        project.putString("Dimension", level.dimension().location().toString());
        project.putString("Plan", plan.name());
        if (layout2 && !pending.hasUUID("Copy")) project.putInt("LayoutVersion", 2);
        project.putLong("Anchor", anchor.asLong());
        project.putString("Facing", direction.getName());
        project.putInt("Marks", plan.marks + TradeRanks.commissionBonus(switch (plan.skill) {
            case "Mining" -> MiningSkill.rank(player);
            case "Harvest" -> HarvestSkill.rank(player);
            default -> BuilderSkill.rank(player);
        }, plan.marks));
        return pending.isEmpty() ? describe(player) : 1;
    }

    /** Expansion space affects competing commissions only. It is never a list of blocks to clear or build. */
    private static Set<Long> footprint(ServerPlayer player, VillageBlueprint plan, BlockPos ground, Direction forward,
                                      java.util.List<VillageBlueprint.Cell> cells) {
        var lot = WorkshopLot.of(plan, ground, forward);
        if (lot != null) return lot.accessible(player, false);
        var positions = new java.util.HashSet<Long>();
        for (var cell : cells) positions.add(cell.pos().asLong());
        return positions;
    }

    private static boolean validPlot(ServerPlayer player, java.util.List<VillageBlueprint.Cell> cells) {
        var level = player.serverLevel();
        if (cells.stream().anyMatch(cell -> !level.hasChunkAt(cell.pos()) || level.isOutsideBuildHeight(cell.pos())
                || !level.getWorldBorder().isWithinBounds(cell.pos())
                || !IntegrationContent.mayModify(player, cell.pos(), InteractionHand.MAIN_HAND))) {
            CommissionSession.tell(player, "A part of this blueprint is outside your building access or its terrain is unloaded.");
            return false;
        }
        return true;
    }

    private static VillageBlueprint plan(CompoundTag project) {
        return VillageBlueprint.valueOf(project.getString("Plan"));
    }

    static boolean layout2(CompoundTag project) {
        return project.getInt("LayoutVersion") == 2 || project.getCompound(Blueprints.PAPER).getInt("LayoutVersion") == 2;
    }

    static java.util.List<VillageBlueprint.Cell> cells(CompoundTag project) {
        return plan(project).cells(BlockPos.of(project.getLong("Anchor")), Direction.byName(project.getString("Facing")),
            layout2(project));
    }

    private static int describe(ServerPlayer player) {
        var project = ledger(player).getCompound(PROJECT);
        if (project.isEmpty()) return 0;
        var plan = plan(project);
        var anchor = Blueprints.ground(project);
        Copperline.say(player, plan.title + " · " + anchor.toShortString() + " facing " + project.getString("Facing")
            + " · " + project.getString("Dimension") + "\n" + plan.xp + " XP · " + project.getInt("Marks") + " "
            + plan.skill + " marks · +" + plan.reputation + " village rep · +" + plan.trust + " resident trust"
            + (project.getBoolean("Built") ? "\n" + inspectionHint(project)
                : project.contains(Blueprints.PAPER) ? " · Follow the guide at the marked corner."
                : plan.plan(player.level().dimensionType().ultraWarm(), layout2(project))));
        if (project.getString("Dimension").equals(player.level().dimension().location().toString())
                && player.serverLevel().hasChunkAt(anchor))
            player.serverLevel().sendParticles(player, ParticleTypes.HAPPY_VILLAGER, false,
                anchor.getX() + .5, anchor.getY() + .2, anchor.getZ() + .5, 8, .12, .1, .12, 0);
        return 1;
    }

    private static int inspect(ServerPlayer player) {
        return inspect(player, contact(player, ledger(player), 8));
    }

    /** Conversation supplies its nearby contact. A physical commission menu supplies the displayed inspector. */
    static int inspect(ServerPlayer player, Villager villager) {
        var data = ledger(player);
        var project = data.getCompound(PROJECT);
        if (!mayBuild(player) || project.isEmpty() || !project.getString("Dimension").equals(player.level().dimension().location().toString()))
            return 0;
        var level = player.serverLevel();
        var current = resident(level, villager) ? settlement(level, villager) : "";
        if (!current.isEmpty()) adoptRecords(data, Villages.in(level).site(current), current);
        var id = project.getString("Village");
        if (current.isEmpty() || !current.equals(id)) {
            CommissionSession.tell(player, inspectionHint(project) + " " + VillageBoardMenu.INSPECT_HINT);
            return 0;
        }
        var plan = plan(project);
        if (paid(data, id, plan)) return 0;
        var cells = cells(project);
        if (!validPlot(player, cells)) return 0;
        var registry = Villages.in(level);
        var plots = Copperline.child(registry.site(id), "Plots");
        var positionSet = footprint(player, plan, Blueprints.ground(project), Blueprints.facing(project), cells);
        if (positionSet == null) return 0;
        if (registry.overlaps(positionSet)) {
            CommissionSession.tell(player, "Another commission already claimed these blocks. Cancel and choose a fresh plot.");
            return 0;
        }
        var problems = cells.stream().filter(cell -> !VillageBlueprint.matches(level, cell))
            .map(cell -> GardenStep.isBed(cell.symbol()) ? GardenStep.instruction(level, cell.pos(), cell.symbol())
                : cell.pos().toShortString() + " needs " + VillageBlueprint.material(cell.symbol(), level.dimensionType().ultraWarm()))
            .distinct().limit(5).toList();
        if (!problems.isEmpty()) {
            for (var problem : problems) CommissionSession.tell(player, problem + ".");
            return 0;
        }
        // The player file owns the complete reward bundle, including vanilla XP and equipped belt/inventory.
        // Leave the commission active when the parcel cannot be delivered.
        var parcel = plan.reward.get();
        var receipt = RewardDelivery.giveWithReceipt(player, parcel);
        if (receipt.isEmpty()) {
            CommissionSession.tell(player, "Make belt or backpack room for " + parcelLabel(parcel) + " and ask me again.");
            return 0;
        }
        Copperline.child(Copperline.child(data, "Paid"), id).putBoolean(plan.name(), true);
        increment(Copperline.child(data, "Reputation"), id, plan.reputation);
        String resident = villager.getUUID().toString();
        increment(Copperline.child(data, "Trust"), resident, plan.trust);
        villager.getGossips().add(player.getUUID(), GossipType.MINOR_POSITIVE, Math.min(15, plan.trust));
        VillageIndustry.civicContribution(registry, id, villager, plan.reputation, plan.trust);
        var guidance = commissionMarks(player, plan.skill, project.getInt("Marks"));
        player.giveExperiencePoints(plan.xp);
        plots.putLongArray(player.getUUID() + "/" + plan.name(), cells.stream().mapToLong(cell -> cell.pos().asLong()).toArray());
        var lot = WorkshopLot.of(plan, Blueprints.ground(project), Blueprints.facing(project),
            WorkshopLot.floorMill(project.getCompound(Blueprints.PAPER)));
        String heading = lot == null
            ? CompletedBuilding.complete(player, project, id, plan.name(), plan.title) + "\n" + plan.title + " accepted · "
            : lot.record(player, plan, project, id) + "\n";
        registry.setDirty();
        Blueprints.learn(player, plan.name(), plan.title);
        data.remove(PROJECT);
        // The pair is already earned. This new lot has no quest or advancement of its own.
        if (plan != VillageBlueprint.WHEEL_HOUSE)
            Copperline.record(player, "village/" + plan.name().toLowerCase(Locale.ROOT));
        boards(player, villager, id);
        guidance.ifPresent(player::sendSystemMessage);
        if (plan == VillageBlueprint.GARDEN)
            CommissionSession.tell(player, "Flax seeds are in the shop. Field finds require Harvesting level 15 and Harvest Discoveries II.");
        CommissionSession.tell(player, heading + paidParcel(parcel, receipt.orElseThrow()) + " · +" + plan.xp
            + " XP · +" + project.getInt("Marks") + " " + plan.skill + " marks · +" + plan.reputation + " village rep · +" + plan.trust + " trust.");
        return 1;
    }

    /** Return the hint so the caller can show it after the resident's other offers. */
    static Optional<Component> commissionMarks(ServerPlayer player, String ledger, int marks) {
        var trade = Copperline.child(Copperline.data(player), ledger);
        long before = trade.getLong("Marks");
        long after = TradeRanks.add(trade, marks);
        int rank = SkillTrees.tradeRank(after);
        if (after <= before || (before > 0 && rank == SkillTrees.tradeRank(before))) return Optional.empty();
        for (var skill : SkillTrees.Skill.values()) {
            if (!skill.ledger().equals(ledger)) continue;
            var link = Component.literal("[Open " + skill.title() + " · level " + rank + "/" + SkillTrees.tradeMaxRank() + "]")
                .withStyle(style -> style.withColor(ChatFormatting.AQUA)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/coppermine skills " + skill.id())));
            return Optional.of(Component.empty().append(link)
                .append(" Spend marks as Practice XP here. Use Minecraft XP for General perks or shop goods."));
        }
        return Optional.empty();
    }

    static void increment(CompoundTag values, String key, int amount) {
        values.putInt(key, Math.min(Integer.MAX_VALUE - amount, values.getInt(key)) + amount);
    }

    private static int recruit(ServerPlayer player) {
        if (!mayBuild(player)) return 0;
        var level = player.serverLevel();
        var feet = player.blockPosition();
        var square = bell(level, feet);
        if (square == null || !square.closerThan(feet, 12)) {
            Copperline.say(player, "Set a meeting bell within twelve blocks of a safe room with a bed and a Fitter's Vise.");
            return 0;
        }
        var registry = Villages.in(level);
        var site = registry.site(registry.register(level, square));
        if (site.hasUUID("Fitter")) {
            Copperline.say(player, "A Line Fitter already joined this village.");
            return 0;
        }
        var poi = level.getPoiManager();
        var vise = poi.findClosest(type -> type.is(LineFitter.SITE.getKey()), level::hasChunkAt, feet, 6, Occupancy.HAS_SPACE);
        var bed = poi.findClosest(type -> type.is(PoiTypes.HOME), level::hasChunkAt, feet, 6, Occupancy.HAS_SPACE);
        var pos = feet.relative(player.getDirection());
        if (vise.isEmpty() || bed.isEmpty() || !level.hasChunkAt(pos) || !level.hasChunkAt(pos.above())
                || !level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()
                || !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                || !level.getEntitiesOfClass(Villager.class, new AABB(pos).inflate(1)).isEmpty()
                || !validRecruitSite(player, bed.get(), vise.get(), square, pos)) {
            Copperline.say(player, "Stand in a safe village room near an unclaimed bed and Fitter's Vise, with two clear blocks in front of you.");
            return 0;
        }
        var payment = player.getInventory().items.stream().filter(stack -> stack.is(Items.EMERALD) && stack.getCount() >= 4)
            .findFirst().orElse(ItemStack.EMPTY);
        if (payment.isEmpty()) {
            Copperline.say(player, "A Line Fitter needs four emeralds for the journey. Carry them in one stack.");
            return 0;
        }
        var villager = EntityType.VILLAGER.spawn(level, pos, MobSpawnType.TRIGGERED);
        if (villager == null) return 0;
        var job = poi.take(type -> type.is(LineFitter.SITE.getKey()), (type, at) -> at.equals(vise.get()), feet, 6);
        var home = poi.take(type -> type.is(PoiTypes.HOME), (type, at) -> at.equals(bed.get()), feet, 6);
        if (job.isEmpty() || home.isEmpty()) {
            job.ifPresent(poi::release);
            home.ifPresent(poi::release);
            villager.discard();
            return 0;
        }
        villager.setVillagerData(villager.getVillagerData().setProfession(LineFitter.JOB.get()));
        villager.getBrain().setMemory(MemoryModuleType.JOB_SITE, GlobalPos.of(level.dimension(), job.get()));
        villager.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), home.get()));
        villager.getPersistentData().putString(RESIDENT, registry.register(level, square));
        site.putUUID("Fitter", villager.getUUID());
        registry.setDirty();
        payment.shrink(4);
        player.getInventory().setChanged();
        Copperline.say(player, "Your Line Fitter has arrived and claimed the village bed and vise.");
        return 1;
    }

    private static boolean validRecruitSite(ServerPlayer player, BlockPos... places) {
        for (var place : places)
            if (!IntegrationContent.mayModify(player, place, InteractionHand.MAIN_HAND)) return false;
        return true;
    }

    private static void commands(RegisterCommandsEvent event) {
        var village = Commands.literal("village").executes(ctx -> {
            var p = ctx.getSource().getPlayerOrException();
            status(p);
            return 1;
        });
        for (var plan : VillageBlueprint.values())
            village.then(Commands.literal(plan.name().toLowerCase(Locale.ROOT))
                .executes(ctx -> accept(ctx.getSource().getPlayerOrException(), plan)));
        village.then(VillageBoard.selected("plan", PROJECT, VillageCommissions::describe));
        village.then(VillageBoard.selected("inspect", PROJECT, VillageCommissions::inspect));
        village.then(VillageBoard.selected("cancel", PROJECT, p -> {
            if (!ledger(p).contains(PROJECT)) return VillageProjects.list(p);
            ledger(p).remove(PROJECT);
            Copperline.say(p, "Commission canceled. You can choose another plot.");
            return 1;
        }));
        village.then(Commands.literal("recruit").executes(ctx -> recruit(ctx.getSource().getPlayerOrException())));
        village.then(VillageIndustry.commands());
        village.then(VillageBoard.commands());
        event.getDispatcher().register(Commands.literal(Copperline.COMMAND).then(village));
    }
}
