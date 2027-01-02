package dev.zythis.coppermine;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.Rotation;

/** Settlement advancement, specialist contracts and bounded work receipts. */
final class VillageIndustry {
    enum Role {
        LINE_FITTER("Line Fitter"), ARMORER("Armorer"), TOOLSMITH("Toolsmith"),
        FARMER("Farmer"), CARTOGRAPHER("Cartographer"), MASON("Mason"), SAWYER("Sawyer"), ORE_DRESSER("Ore Dresser");
        final String title;
        Role(String title) { this.title = title; }
        boolean matches(Villager villager) {
            var job = villager.getVillagerData().getProfession();
            return switch (this) {
                case LINE_FITTER -> job == LineFitter.JOB.get();
                case ARMORER -> job == VillagerProfession.ARMORER;
                case TOOLSMITH -> job == VillagerProfession.TOOLSMITH;
                case FARMER -> job == VillagerProfession.FARMER;
                case CARTOGRAPHER -> job == VillagerProfession.CARTOGRAPHER;
                case MASON -> job == VillagerProfession.MASON;
                case SAWYER -> job == VillageJobs.SAWYER.profession().get();
                case ORE_DRESSER -> job == VillageJobs.ORE_DRESSER.profession().get();
            };
        }
    }

    record Contract(String key, Role role, String skill, int villageRank, int jobRank, int reputation,
                            int xp, int marks, String reward, int count, String cargo) {
        VillageSchematics.Plan plan() { return VillageSchematics.get(key); }
        ItemStack parcel() { return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(reward)), count); }
        String fact() { return "village_industry/" + key; }
    }

    static final String ACTIVE = "IndustrialProject";
    static final String CLAIM = "[Inspect and claim industrial work]";
    static final int[] VILLAGE_XP = {0, 120, 400, 900, 1800, 3400, 6000, 10000};
    static final int[] JOB_XP = {0, 40, 100, 220, 400, 700, 1100, 1800};
    static final int DELIVERY = 8;
    static final List<Contract> CONTRACTS = List.of(
        new Contract("ore_mill", Role.LINE_FITTER, "Mining", 1, 1, 0, 768, 768, "coppermine:fiber_mesh", 1, ""),
        new Contract("ore_crusher", Role.LINE_FITTER, "Mining", 2, 2, 100, 1536, 1536, "create:chute", 8, ""),
        new Contract("wash_mill", Role.ARMORER, "Mining", 3, 1, 180, 2048, 2048, "create:fluid_pipe", 8, ""),
        new Contract("wash_crusher", Role.ARMORER, "Mining", 5, 3, 500, 4096, 4096, "coppermine:iron_mesh", 1, ""),
        new Contract("quarry_station", Role.LINE_FITTER, "Mining", 2, 2, 100, 1536, 1536, "coppermine:copper_mesh", 1, ""),
        new Contract("refinery_crew", Role.TOOLSMITH, "Building", 4, 2, 350, 3072, 3072, "coppermine:andesite_storage_matrix", 1, ""),
        new Contract("press_shed", Role.ARMORER, "Building", 1, 1, 0, 1024, 1024, "create:iron_sheet", 8, ""),
        new Contract("mixer_shed", Role.TOOLSMITH, "Building", 1, 1, 0, 1024, 1024, "create:basin", 1, ""),
        new Contract("gardener_yard", Role.FARMER, "Harvest", 1, 1, 0, 1024, 1536, "coppermine:crop_pot", 1, ""),
        new Contract("dispatch_post", Role.CARTOGRAPHER, "Building", 1, 1, 0, 1024, 1024, "coppermine:spring_cell", 1, "create:shaft"),
        new Contract("freight_yard", Role.CARTOGRAPHER, "Building", 3, 2, 200, 2048, 2048, "coppermine:copperline_conduit", 8, "minecraft:copper_ingot"),
        new Contract("watch_store", Role.MASON, "Building", 1, 1, 0, 768, 768, "minecraft:lantern", 12, ""),
        // The works quarter. A generated works building is commissioned where it stands.
        new Contract("lumber_mill", Role.SAWYER, "Harvest", 1, 1, 0, 1024, 1024, "coppermine:tree_pot", 1, "minecraft:bone_meal"),
        new Contract("dressing_works", Role.ORE_DRESSER, "Mining", 2, 1, 100, 2048, 2048, "create:millstone", 2, "")
    );

    private VillageIndustry() {}

    static Contract contract(String key) {
        return CONTRACTS.stream().filter(entry -> entry.key.equals(key)).findFirst().orElse(null);
    }

    static boolean active(ServerPlayer player) { return VillageCommissions.ledger(player).contains(ACTIVE); }
    private static CompoundTag current(ServerPlayer player) { return VillageCommissions.ledger(player).getCompound(ACTIVE); }

    static int rank(int xp, int[] starts) {
        int rank = 1;
        while (rank < starts.length && xp >= starts[rank]) rank++;
        return rank;
    }

    private static String professionKey(Villager villager) {
        return BuiltInRegistries.VILLAGER_PROFESSION.getKey(villager.getVillagerData().getProfession()).toString();
    }

    static int jobXp(Villager villager) {
        return villager.getPersistentData().getCompound("VillageJobXp").getInt(professionKey(villager));
    }

    private static void creditJob(Villager villager, int xp) {
        VillageCommissions.increment(Copperline.child(villager.getPersistentData(), "VillageJobXp"), professionKey(villager), xp);
    }

    static void civicContribution(VillageCommissions.Villages registry, String village, Villager villager, int xp, int job) {
        var site = registry.site(village);
        VillageCommissions.increment(site, "VillageXp", xp);
        VillageCommissions.increment(Copperline.child(site, "DistrictXp"), "civic", xp);
        creditJob(villager, job);
        registry.setDirty();
    }

    private static String gate(ServerPlayer player, Villager giver, String village, Contract contract) {
        if (!contract.role.matches(giver)) return "Speak to a " + contract.role.title;
        var site = VillageCommissions.Villages.in(player.serverLevel()).site(village);
        var unmet = new java.util.ArrayList<String>();
        if (rank(site.getInt("VillageXp"), VILLAGE_XP) < contract.villageRank) unmet.add("Village level " + contract.villageRank);
        if (rank(jobXp(giver), JOB_XP) < contract.jobRank) unmet.add(contract.role.title + " level " + contract.jobRank);
        var ledger = VillageCommissions.ledger(player);
        if (ledger.getCompound("Reputation").getInt(village) < contract.reputation)
            unmet.add(contract.reputation + " village reputation");
        return String.join(" · ", unmet);
    }

    static String progress(CompoundTag site) {
        int xp = site.getInt("VillageXp");
        int level = rank(xp, VILLAGE_XP);
        return "Village level " + level + "/" + VILLAGE_XP.length + " · " + xp + " village XP"
            + (level < VILLAGE_XP.length ? " · " + (VILLAGE_XP[level] - xp) + " XP to next level" : " · max level")
            + " · Completed projects " + site.getCompound("Plots").size();
    }

    static void specialties(ServerPlayer player, CompoundTag site) {
        var districts = site.getCompound("DistrictXp");
        if (!districts.isEmpty()) {
            var summary = districts.getAllKeys().stream().sorted().map(key ->
                key + " " + rank(districts.getInt(key), JOB_XP) + " (" + districts.getInt(key) + " XP)").toList();
            Copperline.say(player, "Village specialties · " + String.join(" · ", summary));
        }
    }

    static boolean offerBoard(ServerPlayer player, Villager resident, String village) {
        if (active(player)) {
            var idArg = " " + new VillageProjects.Entry(ACTIVE, current(player)).id();
            VillageCommissions.action(player, "[Industrial plan]", "industry plan" + idArg);
            VillageCommissions.action(player, CLAIM, "industry inspect" + idArg);
            VillageCommissions.action(player, "[Cancel industrial commission]", "industry cancel" + idArg);
            return true;
        }
        var site = VillageCommissions.Villages.in(player.serverLevel()).site(village);
        if (!site.contains("Island")) Copperline.say(player, progress(site));
        Copperline.say(player, "Job level " + rank(jobXp(resident), JOB_XP) + " · " + jobXp(resident) + " job XP");
        specialties(player, site);
        for (var entry : CONTRACTS) {
            if (!entry.role.matches(resident) || paid(player, village, entry)) continue;
            var blocker = gate(player, resident, village, entry);
            if (blocker.isEmpty()) {
                VillageCommissions.action(player, "[" + entry.plan().title() + " · " + entry.xp + " XP · " + entry.marks
                    + " " + entry.skill + "]", "board take " + entry.key);
            } else Copperline.say(player, entry.plan().title() + " · Requires " + blocker);
        }
        return false;
    }

    static boolean paid(ServerPlayer player, String village, Contract entry) {
        return VillageCommissions.ledger(player).getCompound("IndustrialPaid").getCompound(village).getBoolean(entry.key);
    }

    private static BlockPos origin(CompoundTag active) { return BlockPos.of(active.getLong("Origin")); }
    private static Rotation rotation(CompoundTag active) { return Rotation.valueOf(active.getString("Rotation")); }
    private static boolean here(ServerPlayer p, CompoundTag active) {
        return p.level().dimension().location().toString().equals(active.getString("Dimension"));
    }

    /** Remember one recognized layout, including across a save/reload or a temporary missing block. */
    private static VillageSchematics.Plan selectedPlan(Contract entry, CompoundTag project) {
        var legacy = VillageSchematics.legacy(entry.key);
        // The old accept path always wrote Version=1, but predates the Layout field.
        // Preserve even an unfinished old commission's original material list.
        boolean original = project.getString("Layout").equals("legacy_v1")
            || !project.contains("Layout") && project.getInt("Version") == 1;
        return original && legacy != null ? legacy : entry.plan();
    }

    private static void selectPlan(Contract entry, CompoundTag project, VillageSchematics.Plan plan) {
        project.putString("Layout", plan == VillageSchematics.legacy(entry.key) ? "legacy_v1" : "current");
    }

    private static VillageSchematics.Plan recognizePlan(ServerPlayer player, Contract entry, CompoundTag project) {
        var plan = selectedPlan(entry, project);
        if (!project.contains(Blueprints.PAPER) && here(player, project)) {
            var complete = VillageSchematics.matchingPlan(player.serverLevel(), entry.key, origin(project), rotation(project));
            if (complete != null) plan = complete;
        }
        selectPlan(entry, project, plan);
        return plan;
    }

    private static boolean allowed(ServerPlayer p, VillageSchematics.Plan plan, BlockPos origin, Rotation rotation) {
        ServerLevel level = p.serverLevel();
        for (var cell : plan.cells()) {
            var at = VillageSchematics.at(origin, cell.offset(), rotation);
            if (level.isOutsideBuildHeight(at) || !level.hasChunkAt(at) || !level.getWorldBorder().isWithinBounds(at)
                    || !IntegrationContent.mayModify(p, at, InteractionHand.MAIN_HAND)) {
                CommissionSession.tell(p, "Load the entire plot and check building access at " + at.toShortString() + ".");
                return false;
            }
        }
        return true;
    }

    private static java.util.Set<Long> footprint(VillageSchematics.Plan plan, BlockPos origin, Rotation rotation) {
        return plan.cells().stream().map(cell -> VillageSchematics.at(origin, cell.offset(), rotation).asLong())
            .collect(java.util.stream.Collectors.toSet());
    }

    static boolean intersects(CompoundTag project, java.util.Set<Long> positions) {
        var entry = contract(project.getString("Plan"));
        return entry != null && !java.util.Collections.disjoint(positions,
            footprint(selectedPlan(entry, project), origin(project), rotation(project)));
    }

    static int accept(ServerPlayer player, Contract entry) {
        return acceptAt(player, entry, player.blockPosition().below(), player.getDirection(), new CompoundTag());
    }

    static int acceptAt(ServerPlayer player, Contract entry, BlockPos origin, net.minecraft.core.Direction facing, CompoundTag pending) {
        var ledger = VillageCommissions.ledger(player);
        Villager giver = VillageCommissions.contact(player, ledger, 48);
        if (!VillageCommissions.mayBuild(player) || giver == null) {
            Copperline.say(player, "Talk to a specialist and choose a plot in Survival.");
            return 0;
        }
        var village = VillageCommissions.settlement(player.serverLevel(), giver);
        if (village.isEmpty()) return 0;
        VillageCommissions.adoptRecords(ledger, VillageCommissions.Villages.in(player.serverLevel()).site(village), village);
        if (paid(player, village, entry) || !VillageProjects.job(ledger, village, entry.key, false).isEmpty()
                || pending.isEmpty() && !VillageProjects.job(ledger, village, entry.key, true).isEmpty()) return 0;
        var need = gate(player, giver, village, entry);
        if (!need.isEmpty()) {
            Copperline.say(player, "Requires " + need + ".");
            return 0;
        }
        Rotation rotation = VillageSchematics.rotation(facing);
        var existing = pending.hasUUID("Copy") ? null
            : VillageSchematics.matchingPlan(player.serverLevel(), entry.key, origin, rotation);
        var plan = existing == null ? entry.plan() : existing;
        if (!allowed(player, plan, origin, rotation)) return 0;
        var registry = VillageCommissions.Villages.in(player.serverLevel());
        var space = footprint(plan, origin, rotation);
        if (registry.overlaps(space) || VillageProjects.overlaps(player, space)) {
            Copperline.say(player, "This footprint overlaps another project or an accepted village building.");
            return 0;
        }
        var project = VillageProjects.start(ledger, ACTIVE);
        project.putUUID("Id", UUID.randomUUID());
        project.putUUID("Giver", giver.getUUID());
        project.putString("Village", village);
        project.putString("Dimension", player.level().dimension().location().toString());
        project.putString("Plan", entry.key);
        project.putInt("Version", VillageSchematics.version());
        project.putLong("Origin", origin.asLong());
        project.putString("Rotation", rotation.name());
        selectPlan(entry, project, plan);
        project.putInt("Marks", entry.marks + TradeRanks.commissionBonus(switch (entry.skill) {
            case "Mining" -> MiningSkill.rank(player);
            case "Harvest" -> HarvestSkill.rank(player);
            default -> BuilderSkill.rank(player);
        }, entry.marks));
        for (var stage : plan.proof()) {
            var machine = player.serverLevel().getBlockEntity(VillageSchematics.at(origin, stage.offset(), rotation));
            Copperline.child(project, "Baseline").putLong(stage.stage(), VillageSchematics.completed(machine, stage.stage()));
            Copperline.child(project, "Machines").putString(stage.stage(), VillageSchematics.machineStamp(machine));
        }
        return pending.isEmpty() ? describe(player) : 1;
    }

    private static String planInventory(VillageSchematics.Plan plan) {
        var items = new java.util.TreeMap<String, Integer>();
        for (var cell : plan.cells()) {
            if (cell.block().equals(ResourceLocation.withDefaultNamespace("air"))) continue;
            var block = BuiltInRegistries.BLOCK.get(cell.block());
            // One placed item creates both cells of a door or bed.
            if (block instanceof DoorBlock && "upper".equals(cell.properties().get("half"))
                    || block instanceof BedBlock && "head".equals(cell.properties().get("part"))) continue;
            items.merge(cell.block().toString(), 1, Integer::sum);
        }
        return String.join(" · ", items.entrySet().stream().map(entry -> entry.getKey() + " × " + entry.getValue()).toList());
    }

    private static int describe(ServerPlayer player) {
        var project = current(player);
        var entry = contract(project.getString("Plan"));
        if (entry == null) return 0;
        var anchor = origin(project);
        var plan = recognizePlan(player, entry, project);
        Copperline.say(player, plan.title() + " · Floor corner " + anchor.toShortString() + " · " + rotation(project)
            + " · " + entry.xp + " XP and " + project.getInt("Marks") + " " + entry.skill + " marks · " + entry.parcel().getHoverName().getString());
        Copperline.say(player, planInventory(plan));
        if (!entry.cargo.isEmpty())
            Copperline.say(player, "Supply " + DELIVERY + " " + entry.cargo + " from a Coordinator-equipped workshop."
                + " Stand by that workshop and use /coppermine village industry dispatch <dock x y z>."
                + " Delivered " + project.getInt("Delivered") + "/" + DELIVERY + ".");
        if (!plan.proof().isEmpty())
            Copperline.say(player, "Demonstrate fresh work in each stage · " + String.join(", ", plan.proof().stream()
                .map(VillageSchematics.Proof::stage).toList()));
        if (project.getBoolean("Built"))
            Copperline.say(player, (here(player, project) ? "" : "Return to the village in " + project.getString("Dimension") + ". ")
                + VillageCommissions.inspectionHint(project));
        if (!project.contains(Blueprints.PAPER) && here(player, project)) paint(player, plan, anchor, rotation(project));
        return 1;
    }

    private static void paint(ServerPlayer player, VillageSchematics.Plan plan, BlockPos anchor, Rotation rotation) {
        var level = player.serverLevel();
        for (var cell : plan.cells().stream().filter(c -> c.offset().getY() > 0).limit(60).toList()) {
            var at = VillageSchematics.at(anchor, cell.offset(), rotation);
            if (level.hasChunkAt(at) && !cell.matches(level, anchor, rotation))
                level.sendParticles(player, ParticleTypes.HAPPY_VILLAGER, false, at.getX() + .5, at.getY() + .5,
                    at.getZ() + .5, 1, 0, 0, 0, 0);
        }
    }

    private static VillageSchematics.Plan structureReady(ServerPlayer player, Contract entry, CompoundTag project) {
        var level = player.serverLevel();
        var anchor = origin(project);
        var rotation = rotation(project);
        var plan = recognizePlan(player, entry, project);
        if (!allowed(player, plan, anchor, rotation)) return null;
        var errors = plan.cells().stream().filter(cell -> !cell.matches(level, anchor, rotation)).limit(5).toList();
        for (var cell : errors) CommissionSession.tell(player, VillageSchematics.at(anchor, cell.offset(), rotation).toShortString()
            + " needs " + cell.block() + (cell.properties().isEmpty() ? "" : " " + cell.state().rotate(rotation)));
        return errors.isEmpty() ? plan : null;
    }

    static boolean inspector(ServerLevel level, CompoundTag project, Contract entry, Villager candidate) {
        if (!project.hasUUID("Giver") || candidate == null || !entry.role.matches(candidate)) return false;
        return !(level.getEntity(project.getUUID("Giver")) instanceof Villager original && original.isAlive())
            || candidate == original;
    }

    private static int inspect(ServerPlayer player) {
        return inspect(player, VillageCommissions.contact(player, VillageCommissions.ledger(player), 8));
    }

    static int inspect(ServerPlayer player, Villager giver) {
        var project = current(player);
        var entry = contract(project.getString("Plan"));
        if (entry == null || !VillageCommissions.mayBuild(player) || !here(player, project)) return 0;
        if (project.getInt("Version") != VillageSchematics.version()) {
            CommissionSession.tell(player, "The schematic version has changed. Cancel this job and request the current plan.");
            return 0;
        }
        var ledger = VillageCommissions.ledger(player);
        var level = player.serverLevel();
        var currentVillage = VillageCommissions.resident(level, giver) ? VillageCommissions.settlement(level, giver) : "";
        if (!currentVillage.isEmpty())
            VillageCommissions.adoptRecords(ledger, VillageCommissions.Villages.in(level).site(currentVillage), currentVillage);
        var village = project.getString("Village");
        if (currentVillage.isEmpty() || !currentVillage.equals(village) || !inspector(level, project, entry, giver)) {
            CommissionSession.tell(player, VillageCommissions.inspectionHint(project) + " " + VillageBoardMenu.INSPECT_HINT);
            return 0;
        }
        if (paid(player, village, entry)) return 0;
        var plan = structureReady(player, entry, project);
        if (plan == null) return 0;
        var registry = VillageCommissions.Villages.in(level);
        var space = footprint(plan, origin(project), rotation(project));
        if (registry.overlaps(space)) {
            CommissionSession.tell(player, "Another commission claimed these blocks. Choose another site.");
            return 0;
        }
        for (var stage : plan.proof()) {
            var at = VillageSchematics.at(origin(project), stage.offset(), rotation(project));
            var machine = level.getBlockEntity(at);
            var stamp = VillageSchematics.machineStamp(machine);
            var baseline = stamp.equals(project.getCompound("Machines").getString(stage.stage()))
                ? project.getCompound("Baseline").getLong(stage.stage()) : 0;
            if (VillageSchematics.completed(machine, stage.stage()) <= baseline) {
                CommissionSession.tell(player, "Complete a new " + stage.stage() + " operation at " + at.toShortString() + ".");
                return 0;
            }
        }
        if (!entry.cargo.isEmpty() && project.getInt("Delivered") < DELIVERY) {
            CommissionSession.tell(player, "Wait for the dispatched golem to deliver the required cargo.");
            return 0;
        }
        var parcel = entry.parcel();
        var receipt = RewardDelivery.giveWithReceipt(player, parcel);
        if (receipt.isEmpty()) {
            CommissionSession.tell(player, "Make belt or backpack space for the matching reward before claiming.");
            return 0;
        }
        int civic = Math.max(150, entry.xp / 5), job = Math.max(45, entry.xp / 16);
        Copperline.child(Copperline.child(ledger, "IndustrialPaid"), village).putBoolean(entry.key, true);
        VillageCommissions.increment(Copperline.child(ledger, "Reputation"), village, civic);
        VillageCommissions.increment(Copperline.child(ledger, "Trust"), giver.getUUID().toString(), job);
        giver.getGossips().add(player.getUUID(), GossipType.MINOR_POSITIVE, Math.min(15, job));
        var site = registry.site(village);
        VillageCommissions.increment(site, "VillageXp", civic);
        VillageCommissions.increment(Copperline.child(site, "DistrictXp"), plan.district(), civic);
        creditJob(giver, job);
        var guidance = VillageCommissions.commissionMarks(player, entry.skill, project.getInt("Marks"));
        player.giveExperiencePoints(entry.xp);
        Copperline.child(site, "Plots").putLongArray(project.getUUID("Id").toString(), space.stream().mapToLong(Long::longValue).toArray());
        registry.setDirty();
        Copperline.record(player, entry.fact());
        String completed = CompletedBuilding.complete(player, project, village, entry.key(), plan.title());
        CommissionSession.tell(player, completed + "\n" + plan.title() + " accepted · "
            + VillageCommissions.paidParcel(parcel, receipt.orElseThrow())
            + " · +" + entry.xp + " XP · +" + project.getInt("Marks")
            + " " + entry.skill + " marks · +" + civic + " village XP and reputation · +" + job + " job XP and trust.");
        Blueprints.learn(player, entry.key(), entry.plan().title());
        ledger.remove(ACTIVE);
        offerBoard(player, giver, village);
        guidance.ifPresent(player::sendSystemMessage);
        return 1;
    }

    private static int dispatch(ServerPlayer player, BlockPos dock) {
        var project = current(player);
        var entry = contract(project.getString("Plan"));
        var level = player.serverLevel();
        if (entry == null || entry.cargo.isEmpty() || project.getInt("Version") != VillageSchematics.version()
                || !here(player, project) || !level.hasChunkAt(dock)
                || !(level.getBlockEntity(dock) instanceof AbstractMechanicalGolemEntity worker)
                || project.getInt("Delivered") >= DELIVERY || !VillageCommissions.mayBuild(player)) return 0;
        var table = worker.mobility.table();
        if (table == null || !table.hasModule(StationModule.COORDINATOR) || !table.canOpen(player)
                || !player.canInteractWithBlock(table.getBlockPos(), 1)) {
            Copperline.say(player, "Stand by a Coordinator-equipped workshop coupled to that golem.");
            return 0;
        }
        var plan = structureReady(player, entry, project);
        if (plan == null) return 0;
        var target = VillageSchematics.at(origin(project), plan.dropoff(), rotation(project));
        var port = new GolemMobility.Port(target, rotation(project).rotate(Direction.NORTH));
        if (!worker.mobility.assignVillageDelivery(player, project.getUUID("Id"), port)) {
            Copperline.say(player, "The dock must be idle, in range, owned by you or unclaimed, and able to reach its receiving barrel.");
            return 0;
        }
        project.putUUID("Worker", worker.workerId());
        project.putLong("Dock", dock.asLong());
        Copperline.say(player, "Dispatched " + worker.getName().getString() + " to " + target.toShortString()
            + ". Keep the route loaded and stock " + entry.cargo + " at the workshop.");
        return 1;
    }

    record Delivery(ItemStack sample, int remaining) {}

    static ServerPlayer dispatcher(ServerLevel level, UUID owner) {
        var player = GolemOperator.at(level, owner);
        return player != null && GolemOperator.canBuild(player) ? player : null;
    }

    private static CompoundTag deliveryProject(ServerPlayer owner, UUID id) {
        return VillageProjects.all(VillageCommissions.ledger(owner)).filter(e -> e.slot().equals(ACTIVE))
            .map(VillageProjects.Entry::data).filter(p -> p.hasUUID("Id") && p.getUUID("Id").equals(id))
            .findFirst().orElseGet(CompoundTag::new);
    }

    static Delivery delivery(ServerLevel level, UUID owner, UUID projectId, UUID worker, BlockPos dock, BlockPos target) {
        var player = dispatcher(level, owner);
        if (player == null || player.level() != level) return null;
        var project = deliveryProject(player, projectId);
        var entry = contract(project.getString("Plan"));
        if (entry == null || entry.cargo.isEmpty() || project.getInt("Version") != VillageSchematics.version()
                || !here(player, project) || !project.hasUUID("Worker")
                || !projectId.equals(project.getUUID("Id")) || !worker.equals(project.getUUID("Worker"))
                || project.getLong("Dock") != dock.asLong()
                || !target.equals(VillageSchematics.at(origin(project), selectedPlan(entry, project).dropoff(), rotation(project)))) return null;
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(entry.cargo));
        return new Delivery(new ItemStack(item), Math.max(0, DELIVERY - project.getInt("Delivered")));
    }

    static void delivered(ServerLevel level, UUID owner, UUID projectId, UUID worker, BlockPos dock, BlockPos port, int amount) {
        var order = delivery(level, owner, projectId, worker, dock, port);
        if (order == null || amount <= 0) return;
        var player = dispatcher(level, owner);
        var project = deliveryProject(player, projectId);
        int total = Math.min(DELIVERY, project.getInt("Delivered") + amount);
        project.putInt("Delivered", total);
        GolemOrders.delivered(player, projectId, worker, total);
        Copperline.say(player, "Village cargo received · " + total + "/" + DELIVERY + ".");
    }

    static LiteralArgumentBuilder<CommandSourceStack> commands() {
        var industry = Commands.literal("industry").executes(ctx -> {
            var player = ctx.getSource().getPlayerOrException();
            Copperline.say(player, "Speak to a village specialist or browse /coppermine village industry dictionary.");
            return 1;
        });
        var accept = Commands.literal("accept");
        for (var contract : CONTRACTS)
            accept.then(Commands.literal(contract.key).executes(ctx -> accept(ctx.getSource().getPlayerOrException(), contract)));
        var dict = Commands.literal("dictionary").executes(ctx -> {
            var player = ctx.getSource().getPlayerOrException();
            for (var plan : VillageSchematics.plans())
                VillageCommissions.action(player, "[" + plan.district() + " · " + plan.title() + "]", "industry dictionary " + plan.id());
            return 1;
        });
        for (var plan : VillageSchematics.plans()) {
            dict.then(Commands.literal(plan.id()).executes(ctx -> {
                var player = ctx.getSource().getPlayerOrException();
                Copperline.say(player, plan.title() + " · " + plan.size().toShortString()
                    + " · " + plan.template() + "\n" + planInventory(plan));
                Copperline.say(player, "Ponder the Survey Compass for the full building in layers.");
                return 1;
            }));
        }
        return industry.then(accept).then(dict)
            .then(VillageBoard.selected("plan", ACTIVE, VillageIndustry::describe))
            .then(VillageBoard.selected("inspect", ACTIVE, VillageIndustry::inspect))
            .then(VillageBoard.selected("cancel", ACTIVE, player -> {
                if (!active(player)) return VillageProjects.list(player);
                VillageCommissions.ledger(player).remove(ACTIVE);
                Copperline.say(player, "Industrial commission canceled. A worker carrying stock returns it to the dock.");
                return 1;
            }))
            .then(Commands.literal("dispatch").then(Commands.argument("dock", BlockPosArgument.blockPos())
                .executes(ctx -> dispatch(ctx.getSource().getPlayerOrException(), BlockPosArgument.getLoadedBlockPos(ctx, "dock")))));
    }
}
