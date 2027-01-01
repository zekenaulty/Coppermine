package dev.zythis.coppermine;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToIntFunction;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The village noticeboard (#258): every Village Works and Village on the Clock commission of one settlement, read
 * from the records those systems already keep. The board keeps no quest state of its own. Accepting a job here picks
 * its requester as crouch-using that resident would, and remembers which job you chose until you start its plot,
 * where the commission's own accept, inspection, claim and payout run unchanged.
 */
final class VillageBoard {
    /** The ledger key of a job accepted at a board whose plot isn't started yet. */
    static final String PENDING = "BoardJob";
    /** How close a player stands to use a board. */
    static final int USE_RANGE = 8;

    /** A job's standing for this player, in the order the client reads them. */
    enum Status { AVAILABLE, LOCKED, BUSY, ACCEPTED, ACTIVE, DONE }

    /** Contact is the proposed issuer or, for active work, the inspector. Placement follows the saved requester. */
    record Job(String id, String title, String type, int tier, String requester, Villager contact, String objective,
               ItemStack parcel, List<String> rewards, Status status, List<String> notes, String progress, String placement,
               CompoundTag record) {}

    static final int ROW_STRIDE = 1000; // Above ACCEPT + the last job index.

    /** A board's whole view: its settlement, or why it has none, and the jobs. */
    record Listing(String village, String label, String standing, int reputation, List<Job> jobs, String problem) {
        // Keep the single-job buttons stable. Additional rows need distinct server tickets.
        int offset(Job job) {
            if (job.status != Status.ACTIVE && job.status != Status.ACCEPTED) return 0;
            for (var row : jobs) {
                if (row == job) return 0;
                if (row.status == job.status) return (jobs.indexOf(job) + 1) * ROW_STRIDE;
            }
            return 0;
        }
        Job find(String id) { return jobs.stream().filter(job -> job.id.equals(id)).findFirst().orElse(null); }
    }

    private static final Map<String, String> OBJECTIVES = Map.ofEntries(
        Map.entry("walk", "Build a lit footpath from the plan on a fresh plot."),
        Map.entry("mill_house", "Build a 4×4 mill in a 9×9 lot. Walk up and drop wheat into the top. Hold use on the crank. Use the mill empty-handed to collect."),
        Map.entry("press_house", "Crank copper into sheets. At II add a Clockmaker for Precision Mechanisms. Build 4×4 in a 9×9 lot. Leave one gap over the Depot."),
        Map.entry("mix_house", "Build a 4×4 mixer. Crank beneath the small upright cog. Mix sand, gravel and a clay ball in the basin for two dirt. Allow a 9×9 plot."),
        Map.entry("sawmill", "Build a 4×4 sawmill. Face the blade up with the crank on its right. Drop an oak log onto the saw, crank and feed the stripped log back for planks."),
        Map.entry("wash_house", "Build a 5×4 wash house. Close the trough before adding water. Set iron fines on the depot and crouch-use the crank for washed grain."),
        Map.entry("blast_house", "Build a 5×4 blast house. Fit the stop, hood and Sealed Blast Grate before the crank. Never pour lava. Crouch-use the crank to fire sand into glass on the depot."),
        Map.entry("wheel_house", "Bring two Crushing Wheels from The shed with two wheels. Build 5×6 on a fresh 9×9 lot. Fill under the Water Wheel. Feed gravel above. The Chute fills a barrel of any tier below."),
        Map.entry("canopy", "Follow the original two-high plan. Add furnishings after inspection."),
        Map.entry("garden", "Pave three blocks at each end. Grow eight crops around the centre."),
        Map.entry("depot", "Build the covered public receiving depot from the plan."),
        Map.entry("ore_mill", "Build the ore mill. A powered Cobble Crucible must supply all three milling passes."),
        Map.entry("ore_crusher", "Build the crushing plant. The two-pass gravel column must supply the paired rolls."),
        Map.entry("wash_mill", "Build the wash and kiln mill. Iron fines must reach the washer, and the kiln must make metal."),
        Map.entry("wash_crusher", "Build the wash and kiln crushing plant. Mixed fines must be filtered, washed and turned into metal."),
        Map.entry("quarry_station", "Build the quarry refinery station and finish a real roll batch."),
        Map.entry("refinery_crew", "Build the crew hall. A coupled Artisan must finish and deposit its ordered batch."),
        Map.entry("press_shed", "Build the press crew shed. A powered Press Golem must deliver its requested batch."),
        Map.entry("mixer_shed", "Build the mixer crew shed. A powered Mixer Golem must deliver its requested batch."),
        Map.entry("gardener_yard", "Build the crew yard. A Gardener must keep a crop or tree harvest from a local or registered pot."),
        Map.entry("dispatch_post", "Build the dispatch post. A mobile golem must deliver eight shafts to it."),
        Map.entry("freight_yard", "Build the receiving yard. A mobile golem must deliver eight copper ingots to it."),
        Map.entry("watch_store", "Build the watch store so it matches the inspected blueprint."),
        Map.entry("lumber_mill", "Commission the works quarter's lumber mill: its saw cuts planks, and a mobile golem delivers eight bone meal to the pot's barrel."),
        Map.entry("dressing_works", "Commission the works quarter's ore dressing works: its last millstone grinds, and its wash depot washes iron fines."));

    private VillageBoard() {}

    /** Every job id in board order: the Village Works, then the specialists' contracts. */
    static List<String> ids() {
        var out = new ArrayList<String>();
        for (var plan : VillageBlueprint.values()) out.add(id(plan));
        for (var contract : VillageIndustry.CONTRACTS) out.add(contract.key());
        return out;
    }

    private static String id(VillageBlueprint plan) { return plan.name().toLowerCase(Locale.ROOT); }

    private static VillageBlueprint works(String id) {
        for (var plan : VillageBlueprint.values()) if (id(plan).equals(id)) return plan;
        return null;
    }

    /** The adult residents of {@code village} near the board. */
    static List<Villager> residents(ServerLevel level, BlockPos board, String village) {
        var box = new AABB(board).inflate(VillageCommissions.REACH * 2);
        return level.getEntitiesOfClass(Villager.class, box, villager -> villager.isAlive() && !villager.isBaby()
            && village.equals(VillageCommissions.settlement(level, villager)));
    }

    private static double distance(Villager villager, BlockPos board) {
        return villager.distanceToSqr(Vec3.atCenterOf(board));
    }

    private static String where(Villager villager, BlockPos board) {
        long blocks = Math.round(Math.sqrt(distance(villager, board)));
        return villager.getName().getString() + ", " + blocks + (blocks == 1 ? " block" : " blocks") + " away";
    }

    private static String placementHint(Villager requester, BlockPos board, boolean merchant) {
        if (requester == null) return "Blueprint contact unavailable here.";
        long blocks = Math.round(Math.sqrt(distance(requester, board)));
        return "Place near " + requester.getName().getString() + " (" + blocks
            + (blocks == 1 ? " block" : " blocks") + (merchant ? " from here)." : " from this board).");
    }

    private static int marks(ServerPlayer player, String skill, int base) {
        return base + TradeRanks.commissionBonus(switch (skill) {
            case "Mining" -> MiningSkill.rank(player);
            case "Harvest" -> HarvestSkill.rank(player);
            default -> BuilderSkill.rank(player);
        }, base);
    }

    private static String article(String noun) {
        return ("AEIOU".indexOf(Character.toUpperCase(noun.charAt(0))) >= 0 ? "An " : "A ") + noun;
    }

    private static String title(String district) {
        return district.isEmpty() ? "Industry" : district.substring(0, 1).toUpperCase(Locale.ROOT) + district.substring(1);
    }

    /** Resolve only in this level. Nobody is summoned or made the player's conversation contact. */
    private static Villager local(ServerLevel level, String village, CompoundTag record, String key) {
        if (record.hasUUID(key) && level.getEntity(record.getUUID(key)) instanceof Villager v
                && VillageCommissions.resident(level, v) && village.equals(VillageCommissions.settlement(level, v))) return v;
        return null;
    }

    /** What the board at {@code board} shows {@code player}. */
    static Listing listing(ServerPlayer player, BlockPos board) {
        return listing(player, board, null);
    }

    static Listing listing(ServerPlayer player, BlockPos board, Villager issuer) {
        var level = player.serverLevel();
        var village = issuer == null ? VillageCommissions.settlementAt(level, board) : VillageCommissions.settlement(level, issuer);
        if (village.isEmpty())
            return new Listing("", "", "", 0, List.of(), issuer == null
                ? "This noticeboard needs a village meeting bell within " + VillageCommissions.REACH + " blocks."
                : "This resident needs a village meeting bell nearby to offer commissions.");
        var registry = VillageCommissions.Villages.in(level);
        var site = registry.site(village);
        var ledger = VillageCommissions.ledger(player);
        VillageCommissions.adoptRecords(ledger, site, village);
        int reputation = ledger.getCompound("Reputation").getInt(village);
        var center = BlockPos.of(site.contains("Island") ? site.getLong("Island") : site.getLong("Center"));
        String label = (site.contains("Island") ? "Island village at " : "Village at ") + center.getX() + ", " + center.getZ();
        String standing = VillageIndustry.progress(site);

        var residents = issuer == null ? residents(level, board, village) : List.of(issuer);
        String dimension = level.dimension().location().toString();
        Villager anyone = null;
        double nearest = Double.POSITIVE_INFINITY;
        for (var resident : residents) {
            double d = distance(resident, board);
            if (anyone == null || Double.compare(d, nearest) < 0) {
                anyone = resident;
                nearest = d;
            }
        }
        boolean canBuild = VillageCommissions.mayBuild(player);

        var projects = new HashMap<String, CompoundTag>();
        var papers = new HashMap<String, CompoundTag>();
        VillageProjects.all(ledger).forEach(entry -> {
            var data = entry.data();
            if (!village.equals(data.getString("Village"))) return;
            if (entry.pending()) papers.putIfAbsent(data.getString("Job"), data);
            if (entry.commission()) projects.putIfAbsent(data.getString("Plan").toLowerCase(Locale.ROOT), data);
        });
        var empty = new CompoundTag();
        var jobs = new ArrayList<Job>();
        for (var plan : VillageBlueprint.values()) {
            String id = id(plan);
            var worksProject = projects.getOrDefault(id, empty);
            var pending = papers.getOrDefault(id, empty);
            var notes = new ArrayList<String>();
            String progress = "";
            Status status;
            if (VillageCommissions.paid(ledger, village, plan)) status = Status.DONE;
            else if (!worksProject.isEmpty() && worksProject.getString("Plan").equals(plan.name())
                    && worksProject.getString("Village").equals(village)) {
                status = Status.ACTIVE;
                progress = worksProgress(level, worksProject) + inspectionProgress(worksProject);
            } else {
                if (plan.needsCoolerWorld(level)) notes.add(VillageBlueprint.WATER_WARNING);
                if (plan == VillageBlueprint.DEPOT && reputation < 180)
                    notes.add("180 village reputation (you have " + reputation + ")");
                if (anyone == null) notes.add("An adult resident near this board");
                status = accepted(pending, id, village, dimension) ? Status.ACCEPTED : !notes.isEmpty() ? Status.LOCKED
                    : !canBuild ? Status.BUSY : Status.AVAILABLE;
                if (status == Status.BUSY) notes.add("Commissions are built in survival");
            }
            var parcel = plan.reward.get();
            var rewards = List.of(parcel.getCount() + " × " + parcel.getHoverName().getString(), "+" + plan.xp + " XP",
                "+" + marks(player, plan.skill, plan.marks) + " " + plan.skill + " marks",
                "+" + plan.reputation + " village reputation", "+" + plan.trust + " trust with the inspector");
            // ACCEPTED already matches this job, village and dimension. Never substitute a nearer issuer.
            String hint = status == Status.ACCEPTED ? placementHint(requester(level, village, pending, residents, issuer), board, issuer != null) : "";
            var contact = status == Status.DONE ? null : anyone;
            if (status == Status.ACTIVE && issuer == null) {
                var saved = dimension.equals(ledger.getString("ContactDimension")) ? local(level, village, ledger, "Contact") : null;
                if (saved == null) saved = local(level, village, worksProject.getCompound(Blueprints.PAPER), "Requester");
                if (saved != null) contact = saved;
            }
            String title = plan.title;
            String objective = OBJECTIVES.get(id);
            if (plan == VillageBlueprint.CANOPY) {
                if (status == Status.DONE) {
                    var fittings = VillagePavilion.paid(level, site, player.getUUID());
                    if (fittings != null) {
                        title = fittings.title();
                        objective = fittings.checklist() + "." + (fittings.furnished() ? "" : " " + VillagePavilion.GUIDE);
                    }
                } else if (status == Status.ACTIVE) {
                    if (VillageCommissions.layout2(worksProject)) {
                        String check = Blueprints.sameWorld(player, worksProject)
                            ? VillagePavilion.check(level, Blueprints.ground(worksProject), Blueprints.facing(worksProject)).checklist() + ". "
                            : "";
                        objective = check + VillagePavilion.BILL + VillagePavilion.GUIDE;
                    }
                } else if (status != Status.ACCEPTED || pending.getInt("LayoutVersion") == 2) {
                    objective = VillagePavilion.BILL + VillagePavilion.GUIDE;
                }
            }
            jobs.add(new Job(id, title, "Public works", plan == VillageBlueprint.DEPOT ? 2 : 1, "Any resident",
                contact, objective, parcel, rewards,
                status, notes, progress, hint, status == Status.ACCEPTED ? pending : worksProject));
        }
        var villageXp = site.getInt("VillageXp");
        int villageLevel = VillageIndustry.rank(villageXp, VillageIndustry.VILLAGE_XP);
        for (var contract : VillageIndustry.CONTRACTS) {
            String id = contract.key();
            var industryProject = projects.getOrDefault(id, empty);
            var pending = papers.getOrDefault(id, empty);
            var notes = new ArrayList<String>();
            String progress = "";
            var giver = residents.stream().filter(contract.role()::matches)
                .max(Comparator.comparingInt(VillageIndustry::jobXp)
                    .thenComparing(Comparator.comparingDouble((Villager villager) -> distance(villager, board)).reversed()))
                .orElse(null);
            Status status;
            if (VillageIndustry.paid(player, village, contract)) status = Status.DONE;
            else if (!industryProject.isEmpty() && industryProject.getString("Plan").equals(id)
                    && industryProject.getString("Village").equals(village)) {
                status = Status.ACTIVE;
                progress = industryProgress(contract, industryProject) + inspectionProgress(industryProject);
                var original = local(level, village, industryProject, "Giver");
                if (original != null) giver = original;
                if (!VillageIndustry.inspector(level, industryProject, contract, giver)) {
                    // A different trader can take the request. Only an eligible specialist can receive credit.
                    giver = issuer == null ? null : residents(level, board, village).stream()
                        .filter(v -> VillageIndustry.inspector(level, industryProject, contract, v))
                        .min(Comparator.comparingDouble(v -> distance(v, board))).orElse(null);
                }
            } else {
                if (villageLevel < contract.villageRank())
                    notes.add("Village level " + contract.villageRank() + " (now " + villageLevel + ")");
                if (giver == null) notes.add(article(contract.role().title)
                    + (issuer == null ? " living in this village" : " to issue this job. Try a village board"));
                else {
                    int job = VillageIndustry.rank(VillageIndustry.jobXp(giver), VillageIndustry.JOB_XP);
                    if (job < contract.jobRank())
                        notes.add(contract.role().title + " level " + contract.jobRank() + " (best here: " + job + ")");
                }
                if (reputation < contract.reputation())
                    notes.add(contract.reputation() + " village reputation (you have " + reputation + ")");
                status = accepted(pending, id, village, dimension) ? Status.ACCEPTED : !notes.isEmpty() ? Status.LOCKED
                    : !canBuild ? Status.BUSY : Status.AVAILABLE;
                if (status == Status.BUSY) notes.add("Commissions are built in survival");
            }
            var parcel = contract.parcel();
            int civic = Math.max(150, contract.xp() / 5), job = Math.max(45, contract.xp() / 16);
            var rewards = new ArrayList<>(List.of(parcel.getCount() + " × " + parcel.getHoverName().getString(),
                "+" + contract.xp() + " XP", "+" + marks(player, contract.skill(), contract.marks()) + " " + contract.skill() + " marks",
                "+" + civic + " village XP and reputation", "+" + job + " job XP and trust for the " + contract.role().title));
            var plan = contract.plan();
            String hint = status == Status.ACCEPTED ? placementHint(requester(level, village, pending, residents, issuer), board, issuer != null) : "";
            jobs.add(new Job(id, plan == null ? id : plan.title(), title(plan == null ? "" : plan.district()),
                contract.villageRank(), contract.role().title,
                status == Status.DONE ? null : giver, OBJECTIVES.getOrDefault(id, ""), parcel,
                rewards, status, notes, progress, hint, status == Status.ACCEPTED ? pending : industryProject));
        }
        return new Listing(village, label, standing, reputation, jobs, "");
    }

    private static Villager requester(ServerLevel level, String village, CompoundTag pending, List<Villager> residents, Villager issuer) {
        if (issuer != null) return local(level, village, pending, "Requester");
        if (!pending.hasUUID("Requester")) return null;
        return residents.stream().filter(v -> v.getUUID().equals(pending.getUUID("Requester"))).findFirst().orElse(null);
    }

    private static boolean accepted(CompoundTag pending, String id, String village, String dimension) {
        return pending.getString("Job").equals(id) && pending.getString("Village").equals(village)
            && pending.getString("Dimension").equals(dimension);
    }

    private static String inspectionProgress(CompoundTag project) {
        return project.getBoolean("Built") || !project.contains(Blueprints.PAPER)
            ? " " + VillageCommissions.inspectionHint(project) : "";
    }

    private static String worksProgress(ServerLevel level, CompoundTag project) {
        String place = "Plot at " + Blueprints.ground(project).toShortString() + " facing " + project.getString("Facing");
        if (!project.getString("Dimension").equals(level.dimension().location().toString())) return place + " · in another world";
        var cells = VillageCommissions.cells(project);
        if (cells.stream().anyMatch(cell -> !level.hasChunkAt(cell.pos()))) return place;
        long done = cells.stream().filter(cell -> cell.symbol() == 'O'
            ? GardenStep.prepared(level, cell.pos()) : VillageBlueprint.matches(level, cell)).count();
        return place + " · " + done + " of " + cells.size() + " blocks match.";
    }

    private static String industryProgress(VillageIndustry.Contract contract, CompoundTag project) {
        var corner = BlockPos.of(project.getLong("Origin"));
        String text = "Floor corner " + corner.toShortString() + " · " + project.getString("Rotation").toLowerCase(Locale.ROOT).replace('_', ' ');
        if (!contract.cargo().isEmpty())
            text += " · Delivered " + project.getInt("Delivered") + "/" + VillageIndustry.DELIVERY;
        return text + ".";
    }

    /** The listing as the client reads it. */
    static CompoundTag snapshot(ServerPlayer player, BlockPos board) {
        return snapshot(player, board, listing(player, board));
    }

    static CompoundTag snapshot(ServerPlayer player, BlockPos board, Listing listing) {
        var tag = new CompoundTag();
        tag.putString("Problem", listing.problem());
        tag.putString("Village", listing.label());
        tag.putString("Standing", listing.standing());
        tag.putInt("Reputation", listing.reputation());
        var ledger = VillageCommissions.ledger(player);
        if (!VillageCommissions.mayBuild(player)) tag.putString("Away", "Use Survival with building access for commissions.");
        else if (listing.jobs().stream().noneMatch(j -> j.status == Status.ACTIVE || j.status == Status.ACCEPTED)
                && VillageProjects.all(ledger).anyMatch(e -> e.commission() || e.pending()))
            tag.putString("Away", "Return to the village where you took the job.");
        var jobs = new ListTag();
        for (var job : listing.jobs()) {
            var entry = new CompoundTag();
            entry.putInt("Offset", listing.offset(job));
            entry.putString("Id", job.id());
            entry.putString("Title", job.title());
            entry.putString("Type", job.type());
            entry.putInt("Tier", job.tier());
            entry.putString("Requester", job.requester());
            if (job.status() == Status.ACTIVE) {
                var project = job.record();
                entry.putBoolean("Anchored", project.contains(Blueprints.PAPER));
                entry.putBoolean("Ready", project.getBoolean("Built"));
                entry.putBoolean("Consumed", project.getBoolean("Consumed"));
                var inspector = job.contact();
                if (inspector != null) entry.putString("Inspector", "Trust goes to " + inspector.getName().getString()
                    + " at " + inspector.blockPosition().toShortString() + ".");
                else if (project.contains("Origin")) entry.putString("Inspector", "Check that the original " + job.requester()
                    + " still works here. If absent, try another " + job.requester() + " in this village.");
                else entry.putString("Inspector", "No adult inspector here. Try a board near residents or visit an adult in this village.");
            } else if (!job.placement().isEmpty()) entry.putString("Placement", job.placement());
            else entry.putString("Contact", job.contact() == null ? "" : where(job.contact(), board));
            entry.putString("Objective", job.objective());
            if (!job.parcel().isEmpty()) entry.put("Icon", job.parcel().save(player.registryAccess()));
            entry.put("Rewards", strings(job.rewards()));
            entry.putInt("Status", job.status().ordinal());
            entry.put("Notes", strings(job.notes()));
            entry.putString("Progress", job.progress());
            jobs.add(entry);
        }
        tag.put("Jobs", jobs);
        return tag;
    }

    private static ListTag strings(List<String> lines) {
        var list = new ListTag();
        for (var line : lines) list.add(StringTag.valueOf(line));
        return list;
    }

    static boolean near(ServerPlayer player, BlockPos board) {
        return player.distanceToSqr(Vec3.atCenterOf(board)) <= USE_RANGE * USE_RANGE
            && player.level().hasChunkAt(board) && player.level().getBlockState(board).is(VillageBoardContent.BOARD.get());
    }

    /**
     * Accept a job at the board: its requester becomes your contact, as crouch-using that resident would make it, and
     * the board remembers the job until you start its plot. Nothing is claimed or built yet.
     */
    static boolean accept(ServerPlayer player, BlockPos board, String id) {
        if (!near(player, board)) return false;
        return accept(player, board, id, listing(player, board));
    }

    private static int request(ServerPlayer player, String id) {
        var issuer = VillageCommissions.contact(player, VillageCommissions.ledger(player), 8);
        if (issuer == null) {
            Copperline.say(player, "Return to the resident who offered this job.");
            return 0;
        }
        var pos = issuer.blockPosition();
        return accept(player, pos, id, listing(player, pos, issuer)) ? 1 : 0;
    }

    static boolean accept(ServerPlayer player, BlockPos board, String id, Listing listing) {
        var job = listing.find(id);
        if (job == null) return false;
        if (job.status() != Status.AVAILABLE && job.status() != Status.ACCEPTED || job.contact() == null || !job.notes().isEmpty()) {
            Copperline.say(player, job.title() + (job.notes().isEmpty() ? " isn't open to you." : " needs " + String.join(" · ", job.notes()) + "."));
            return false;
        }
        var ledger = VillageCommissions.ledger(player);
        String dimension = player.level().dimension().location().toString();
        if (!VillageCommissions.mayBuild(player) || !VillageProjects.job(ledger, listing.village(), id, false).isEmpty()) return false;
        var pending = new CompoundTag();
        pending.putString("Job", id);
        // Only an equivalent job at this settlement can replace this paper.
        var prior = VillageProjects.job(ledger, listing.village(), id, true);
        var plan = works(id);
        if (plan != null && plan.secondLayout()
                && (!id.equals(prior.getString("Job")) || prior.getInt("LayoutVersion") == 2))
            pending.putInt("LayoutVersion", 2);
        pending.putString("Village", listing.village());
        pending.putString("Dimension", dimension);
        pending.putUUID("Requester", job.contact().getUUID());
        pending.putLong("Board", board.asLong());
        if (!Blueprints.issue(player, prior, pending, job.title())) return false;
        if (!prior.isEmpty()) VillageProjects.remove(ledger, prior);
        ledger.putUUID("Contact", job.contact().getUUID());
        ledger.putString("ContactDimension", dimension);
        VillageProjects.select(ledger, PENDING, pending);
        Copperline.say(player, job.title() + " · Take the blueprint near " + where(job.contact(), board)
            + ". Face into your plot and use it on the ground corner.");
        return true;
    }

    /** Start the plot of the job accepted at a board, through the commission's own accept. */
    static int start(ServerPlayer player) {
        var ticket = VillageCommissions.ledger(player).getCompound(PENDING);
        return start(player, player.blockPosition().below(), player.getDirection(), Blueprints.find(player, ticket));
    }

    static int start(ServerPlayer player, BlockPos ground, Direction direction, ItemStack sheet) {
        var ledger = VillageCommissions.ledger(player);
        var copy = Blueprints.copy(sheet, player.getUUID());
        var pending = copy == null ? ledger.getCompound(PENDING) : VillageProjects.byCopy(ledger, copy, true);
        if (pending.isEmpty()) {
            Copperline.say(player, "Accept a job at a village noticeboard first.");
            return 0;
        }
        if (!pending.hasUUID("Requester") || !pending.getString("Dimension").equals(player.level().dimension().location().toString())
                || !(player.serverLevel().getEntity(pending.getUUID("Requester")) instanceof Villager contact) || !contact.isAlive()) {
            Copperline.say(player, "Your contact for this job isn't nearby. Go back to the village, or accept the job again at its noticeboard.");
            return 0;
        }
        boolean paper = pending.hasUUID("Copy");
        if (paper && (!pending.getUUID("Copy").equals(Blueprints.copy(sheet, player.getUUID())) || sheet.getCount() != 1)) {
            Copperline.say(player, "Find your blueprint or replace the lost copy at the board.");
            return 0;
        }
        var village = VillageCommissions.settlement(player.serverLevel(), contact);
        var site = VillageCommissions.Villages.in(player.serverLevel()).site(village);
        if (village.isEmpty() || !village.equals(pending.getString("Village"))
                && !site.getCompound("FormerBells").contains(pending.getString("Village"))) {
            Copperline.say(player, "That resident has moved. Return to your board for a new contact.");
            return 0;
        }
        // Your contact is the job's requester again, even if you have spoken to someone else since.
        ledger.putUUID("Contact", contact.getUUID());
        ledger.putString("ContactDimension", pending.getString("Dimension"));
        String id = pending.getString("Job");
        var plan = works(id);
        var contract = plan == null ? VillageIndustry.contract(id) : null;
        if (plan == null && contract == null) {
            VillageProjects.remove(ledger, pending);
            return 0;
        }
        int range = plan == null ? 48 : VillageCommissions.REACH;
        if (contact.distanceToSqr(Vec3.atCenterOf(ground)) > range * range) {
            var towns = VillageCommissions.Villages.in(player.serverLevel());
            if (!village.equals(towns.islandAt(player.serverLevel(), ground))) {
                Copperline.say(player, "Place the corner within " + range + " blocks of your requester or on their village island.");
                return 0;
            }
        }
        int started = plan != null ? VillageCommissions.acceptAt(player, plan, ground.above(), direction, pending)
            : VillageIndustry.acceptAt(player, contract, ground, direction, pending);
        if (started > 0) {
            VillageProjects.remove(ledger, pending);
            if (paper) Blueprints.anchor(player, ledger.getCompound(plan != null ? VillageCommissions.PROJECT : VillageIndustry.ACTIVE), pending, sheet);
        }
        return started;
    }

    static int cancel(ServerPlayer player) {
        var ledger = VillageCommissions.ledger(player);
        if (ledger.getCompound(PENDING).isEmpty()) {
            VillageProjects.list(player);
            return 0;
        }
        var sheet = Blueprints.find(player, ledger.getCompound(PENDING));
        if (!sheet.isEmpty()) sheet.shrink(1);
        ledger.remove(PENDING);
        Copperline.say(player, "The noticeboard job is set aside. Its notice stays on the board.");
        return 1;
    }

    // A chat link can outlive the guide that printed it. Typed commands still use the current selection.
    static LiteralArgumentBuilder<CommandSourceStack> selected(String name, String slot, ToIntFunction<ServerPlayer> action) {
        return Commands.literal(name).executes(ctx -> action.applyAsInt(ctx.getSource().getPlayerOrException()))
            .then(Commands.argument("project", UuidArgument.uuid()).executes(ctx -> {
                var player = ctx.getSource().getPlayerOrException();
                var record = VillageCommissions.ledger(player).getCompound(slot);
                if (record.hasUUID("ProjectId") && record.getUUID("ProjectId").equals(UuidArgument.getUuid(ctx, "project")))
                    return action.applyAsInt(player);
                Copperline.say(player, "The selection changed. Choose the project again.");
                VillageProjects.list(player);
                return 0;
            }));
    }

    static LiteralArgumentBuilder<CommandSourceStack> commands() {
        var take = Commands.literal("take");
        for (var id : ids()) take.then(Commands.literal(id).executes(ctx -> request(ctx.getSource().getPlayerOrException(), id)));
        return Commands.literal("board").then(take)
            .then(Commands.literal("projects").executes(ctx -> VillageProjects.list(ctx.getSource().getPlayerOrException()))
                .then(Commands.argument("page", IntegerArgumentType.integer(1))
                    .executes(ctx -> VillageProjects.list(ctx.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(ctx, "page")))))
            .then(Commands.literal("focus").then(Commands.argument("project", UuidArgument.uuid())
                .executes(ctx -> VillageProjects.focus(ctx.getSource().getPlayerOrException(), UuidArgument.getUuid(ctx, "project")) ? 1 : 0)))
            .then(Commands.literal("recover").executes(ctx -> Blueprints.recover(ctx.getSource().getPlayerOrException()))
                .then(Commands.argument("project", UuidArgument.uuid()).executes(ctx -> {
                    var player = ctx.getSource().getPlayerOrException();
                    var entry = VillageProjects.find(VillageCommissions.ledger(player), UuidArgument.getUuid(ctx, "project"));
                    return entry == null ? 0 : Blueprints.recover(player, entry.data());
                })))
            .then(Commands.literal("start").executes(ctx -> start(ctx.getSource().getPlayerOrException())))
            .then(selected("cancel", PENDING, VillageBoard::cancel));
    }
}
