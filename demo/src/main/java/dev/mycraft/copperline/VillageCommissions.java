package dev.mycraft.copperline;

import java.util.Comparator;
import java.util.Locale;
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
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Commissions use ordinary villagers and their meeting-place POI in any dimension. */
final class VillageCommissions {
    private static final int REACH = 40;
    private static final String RESIDENT = "CopperlineSettlement";
    private static final String PROJECT = "ActiveProject";

    private VillageCommissions() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(VillageCommissions::commands);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, VillageCommissions::interact);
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
        private Villages() { this(new CompoundTag()); }
        private Villages(CompoundTag saved) { villages = saved; }

        static Villages in(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(new Factory<>(Villages::new,
                (saved, lookup) -> new Villages(saved.getCompound("Villages"))), "mycraft_village_commissions");
        }

        @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
            tag.put("Villages", villages.copy());
            return tag;
        }

        CompoundTag site(String id) {
            return villages.getCompound(id);
        }

        String register(BlockPos bell) {
            // A replacement bell near the original square retains the village's address and reputation.
            var existing = villages.getAllKeys().stream().filter(id -> center(id).closerThan(bell, 24))
                .min(Comparator.comparingDouble(id -> center(id).distSqr(bell)));
            if (existing.isPresent()) return existing.get();
            var id = UUID.randomUUID().toString();
            Copperline.child(villages, id).putLong("Center", bell.asLong());
            setDirty();
            return id;
        }

        BlockPos center(String id) {
            return BlockPos.of(site(id).getLong("Center"));
        }

        boolean overlaps(Set<Long> positions) {
            for (var id : villages.getAllKeys()) {
                var plots = site(id).getCompound("Plots");
                for (var key : plots.getAllKeys())
                    if (java.util.Arrays.stream(plots.getLongArray(key)).anyMatch(positions::contains)) return true;
            }
            return false;
        }
    }

    private static BlockPos bell(ServerLevel level, BlockPos around) {
        return level.getPoiManager().findClosest(type -> type.is(PoiTypes.MEETING),
            level::hasChunkAt, around, REACH, Occupancy.ANY).orElse(null);
    }

    static String settlement(ServerLevel level, Villager villager) {
        var registry = Villages.in(level);
        var resident = villager.getPersistentData();
        var existing = resident.getString(RESIDENT);
        if (registry.site(existing).contains("Center") && registry.center(existing).closerThan(villager.blockPosition(), REACH * 2))
            return existing;
        var square = bell(level, villager.blockPosition());
        if (square == null) return "";
        var id = registry.register(square);
        resident.putString(RESIDENT, id);
        return id;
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
        var ops = villager.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        for (int index = 0; index < offers.size(); index++) {
            var offer = offers.get(index);
            if (!offer.getResult().is(ExpeditionContent.BAG.get())) continue;
            var replacement = LegacyFieldBag.upgrade(offer.getResult(), villager.registryAccess());
            if (replacement.isEmpty()) continue;
            // Merchant results are templates. Each purchased belt receives its own identity when used.
            var data = BeltContent.read(replacement);
            data.remove("BeltId");
            BeltContent.write(replacement, data);
            var saved = MerchantOffer.CODEC.encodeStart(ops, offer).result().orElse(null);
            if (!(saved instanceof CompoundTag tag)) continue;
            tag.put("sell", replacement.save(villager.registryAccess()));
            var migrated = MerchantOffer.CODEC.parse(ops, tag).result().orElse(null);
            if (migrated != null) offers.set(index, migrated);
        }
        if (offers.stream().noneMatch(offer -> offer.getResult().is(parcel.getItem())))
            offers.add(new MerchantOffer(new ItemCost(Items.EMERALD, cost), parcel, 6, 2, .05f));
    }

    private static void boards(ServerPlayer player, Villager villager, String id) {
        var data = ledger(player);
        int reputation = data.getCompound("Reputation").getInt(id);
        int trust = data.getCompound("Trust").getInt(villager.getUUID().toString());
        Copperline.say(player, "Village commissions · Village reputation " + reputation + " · " + villager.getName().getString() + " trust " + trust);
        if (data.contains(PROJECT)) {
            action(player, "[Plan and coordinates]", "plan");
            action(player, "[Inspect and claim]", "inspect");
            action(player, "[Cancel commission]", "cancel");
            return;
        }
        if (VillageIndustry.active(player)) {
            VillageIndustry.offerBoard(player, villager, id);
            return;
        }
        for (var plan : VillageBlueprint.values()) {
            if (paid(data, id, plan)) continue;
            if (plan == VillageBlueprint.DEPOT && reputation < 180) continue;
            action(player, "[" + plan.title + " · " + plan.xp + " XP · " + plan.marks + " " + plan.skill
                + " · " + plan.reward.get().getHoverName().getString() + "]", plan.name().toLowerCase(Locale.ROOT));
        }
        Copperline.say(player, "Before selecting a commission, stand at the near left corner of a plot and face into it.");
        VillageIndustry.offerBoard(player, villager, id);
    }

    static void action(ServerPlayer player, String label, String action) {
        player.sendSystemMessage(Component.literal(label).withStyle(style -> style.withColor(ChatFormatting.AQUA)
            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/copperline village " + action))));
    }

    private static boolean paid(CompoundTag data, String village, VillageBlueprint plan) {
        return data.getCompound("Paid").getCompound(village).getBoolean(plan.name());
    }

    static Villager contact(ServerPlayer player, CompoundTag data, int range) {
        if (!data.hasUUID("Contact") || !data.getString("ContactDimension").equals(player.level().dimension().location().toString()))
            return null;
        return player.serverLevel().getEntity(data.getUUID("Contact")) instanceof Villager villager
            && villager.isAlive() && !villager.isBaby() && villager.distanceToSqr(player) <= range * range ? villager : null;
    }

    private static int accept(ServerPlayer player, VillageBlueprint plan) {
        var data = ledger(player);
        var villager = contact(player, data, REACH);
        if (!mayBuild(player) || villager == null || data.contains(PROJECT) || VillageIndustry.active(player)) {
            Copperline.say(player, "Talk to an adult resident and choose a plot within forty blocks.");
            return 0;
        }
        var level = player.serverLevel();
        var id = settlement(level, villager);
        if (id.isEmpty() || paid(data, id, plan)) return 0;
        if (plan == VillageBlueprint.DEPOT && data.getCompound("Reputation").getInt(id) < 180) {
            Copperline.say(player, "The receiving depot calls for 180 village reputation.");
            return 0;
        }
        var anchor = player.blockPosition();
        var direction = player.getDirection();
        var cells = plan.cells(anchor, direction);
        if (!validPlot(player, cells)) return 0;
        var covered = new java.util.HashSet<Long>();
        for (var cell : cells) covered.add(cell.pos().asLong());
        if (Villages.in(level).overlaps(covered)) {
            Copperline.say(player, "Choose a fresh plot outside the other completed village works.");
            return 0;
        }
        var missing = cells.stream().filter(cell -> cell.symbol() != 'A' && !VillageBlueprint.matches(level, cell))
            .mapToLong(cell -> cell.pos().asLong()).toArray();
        if (missing.length < 4) {
            Copperline.say(player, "This plot already matches the plan. Select a plot that needs at least four new fittings or blocks.");
            return 0;
        }
        var project = Copperline.child(data, PROJECT);
        project.putString("Village", id);
        project.putString("Dimension", level.dimension().location().toString());
        project.putString("Plan", plan.name());
        project.putLong("Anchor", anchor.asLong());
        project.putString("Facing", direction.getName());
        project.putInt("Marks", plan.marks + TradeRanks.commissionBonus(switch (plan.skill) {
            case "Mining" -> MiningSkill.rank(player);
            case "Harvest" -> HarvestSkill.rank(player);
            default -> BuilderSkill.rank(player);
        }, plan.marks));
        return describe(player);
    }

    private static boolean validPlot(ServerPlayer player, java.util.List<VillageBlueprint.Cell> cells) {
        var level = player.serverLevel();
        if (cells.stream().anyMatch(cell -> !level.hasChunkAt(cell.pos()) || level.isOutsideBuildHeight(cell.pos())
                || !level.getWorldBorder().isWithinBounds(cell.pos())
                || !IntegrationContent.mayModify(player, cell.pos(), InteractionHand.MAIN_HAND))) {
            Copperline.say(player, "A part of this blueprint is outside your building access or its terrain is unloaded.");
            return false;
        }
        return true;
    }

    private static VillageBlueprint plan(CompoundTag project) {
        return VillageBlueprint.valueOf(project.getString("Plan"));
    }

    private static java.util.List<VillageBlueprint.Cell> cells(CompoundTag project) {
        return plan(project).cells(BlockPos.of(project.getLong("Anchor")), Direction.byName(project.getString("Facing")));
    }

    private static int describe(ServerPlayer player) {
        var project = ledger(player).getCompound(PROJECT);
        if (project.isEmpty()) return 0;
        var plan = plan(project);
        var anchor = BlockPos.of(project.getLong("Anchor"));
        Copperline.say(player, plan.title + " · " + anchor.toShortString() + " facing " + project.getString("Facing")
            + " · " + project.getString("Dimension") + "\n" + plan.xp + " XP · " + project.getInt("Marks") + " "
            + plan.skill + " marks · +" + plan.reputation + " village rep · +" + plan.trust + " resident trust"
            + plan.plan(player.level().dimensionType().ultraWarm()));
        if (project.getString("Dimension").equals(player.level().dimension().location().toString())
                && player.serverLevel().hasChunkAt(anchor))
            player.serverLevel().sendParticles(player, ParticleTypes.HAPPY_VILLAGER, false,
                anchor.getX() + .5, anchor.getY() + .2, anchor.getZ() + .5, 8, .12, .1, .12, 0);
        return 1;
    }

    private static int inspect(ServerPlayer player) {
        var data = ledger(player);
        var project = data.getCompound(PROJECT);
        if (!mayBuild(player) || project.isEmpty() || !project.getString("Dimension").equals(player.level().dimension().location().toString()))
            return 0;
        var level = player.serverLevel();
        var villager = contact(player, data, 8);
        var id = project.getString("Village");
        if (villager == null || !settlement(level, villager).equals(id)) {
            Copperline.say(player, "Return to a resident of this village and show the finished plan.");
            return 0;
        }
        var plan = plan(project);
        if (paid(data, id, plan)) return 0;
        var cells = cells(project);
        if (!validPlot(player, cells)) return 0;
        var registry = Villages.in(level);
        var plots = Copperline.child(registry.site(id), "Plots");
        var positions = cells.stream().map(VillageBlueprint.Cell::pos).mapToLong(BlockPos::asLong).toArray();
        var positionSet = java.util.Arrays.stream(positions).boxed().collect(java.util.stream.Collectors.toSet());
        if (registry.overlaps(positionSet)) {
            Copperline.say(player, "Another commission already claimed these blocks. Cancel and choose a fresh plot.");
            return 0;
        }
        var problems = cells.stream().filter(cell -> !VillageBlueprint.matches(level, cell)).limit(5).toList();
        if (!problems.isEmpty()) {
            for (var cell : problems)
                Copperline.say(player, cell.pos().toShortString() + " needs " + VillageBlueprint.material(cell.symbol(), level.dimensionType().ultraWarm()) + ".");
            return 0;
        }
        // The player file owns the complete reward bundle, including vanilla XP and equipped belt/inventory.
        // Leave the commission active when the parcel cannot be delivered.
        var parcel = plan.reward.get();
        if (!RewardDelivery.giveToBackpack(player, parcel)) {
            Copperline.say(player, "Make belt or backpack room for " + parcel.getHoverName().getString() + " and ask me again.");
            return 0;
        }
        Copperline.child(Copperline.child(data, "Paid"), id).putBoolean(plan.name(), true);
        increment(Copperline.child(data, "Reputation"), id, plan.reputation);
        String resident = villager.getUUID().toString();
        increment(Copperline.child(data, "Trust"), resident, plan.trust);
        villager.getGossips().add(player.getUUID(), GossipType.MINOR_POSITIVE, Math.min(15, plan.trust));
        VillageIndustry.civicContribution(registry, id, villager, plan.reputation, plan.trust);
        TradeRanks.add(Copperline.child(Copperline.data(player), plan.skill), project.getInt("Marks"));
        player.giveExperiencePoints(plan.xp);
        plots.putLongArray(player.getUUID() + "/" + plan.name(), positions);
        registry.setDirty();
        Copperline.say(player, plan.title + " accepted · " + parcel.getHoverName().getString() + " · +" + plan.xp
            + " XP · +" + project.getInt("Marks") + " " + plan.skill + " marks · +" + plan.reputation + " village rep · +" + plan.trust + " trust.");
        data.remove(PROJECT);
        Copperline.record(player, "village/" + plan.name().toLowerCase(Locale.ROOT));
        boards(player, villager, id);
        return 1;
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
        var site = registry.site(registry.register(square));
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
        villager.getPersistentData().putString(RESIDENT, registry.register(square));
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
            Copperline.say(p, "Crouch-use an adult villager near a bell for commissions. Use /copperline village recruit near a bell, bed and vise.");
            return 1;
        });
        for (var plan : VillageBlueprint.values())
            village.then(Commands.literal(plan.name().toLowerCase(Locale.ROOT))
                .executes(ctx -> accept(ctx.getSource().getPlayerOrException(), plan)));
        village.then(Commands.literal("plan").executes(ctx -> describe(ctx.getSource().getPlayerOrException())));
        village.then(Commands.literal("inspect").executes(ctx -> inspect(ctx.getSource().getPlayerOrException())));
        village.then(Commands.literal("cancel").executes(ctx -> {
            var p = ctx.getSource().getPlayerOrException();
            ledger(p).remove(PROJECT);
            Copperline.say(p, "Commission canceled. You can choose another plot.");
            return 1;
        }));
        village.then(Commands.literal("recruit").executes(ctx -> recruit(ctx.getSource().getPlayerOrException())));
        village.then(VillageIndustry.commands());
        event.getDispatcher().register(Commands.literal("copperline").then(village));
    }
}
