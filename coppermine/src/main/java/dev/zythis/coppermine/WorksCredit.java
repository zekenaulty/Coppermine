package dev.zythis.coppermine;

import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.foundation.advancement.AdvancementBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.zythis.coppermine.mixin.PressOwnerAccess;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * Credits a working furnace or press when it does its job, in whatever layout the player built (#935).
 * Evidence comes only from committed work. Two records stay apart: an installation runs, and its owner's press
 * manufactured something. Inspecting a machine can sign the first, never the second.
 */
@EventBusSubscriber(modid = "coppermine")
public final class WorksCredit {
    /** Ledger keys. ProductionMastery keeps them by player, so work done while the owner is away still counts. */
    static final ResourceLocation KILN_RUN = Copperline.id("works/kiln_run"), PRESS_RUN = Copperline.id("works/press_run"),
        PRESSED = Copperline.id("works/pressing");
    /** Personal and permanent once earned, including through a teammate's press. */
    static final String PRESSING = "works/pressing";
    static final String OPERATOR = "CopperlineOperator", FIRED = "CopperlineFired", RAN = "CopperlineRan";
    private static final ResourceLocation CREATE_PRESS = ResourceLocation.parse("create:mechanical_press");
    /** Container clicks run on the server thread. Items a player lifts out are not automated extraction. */
    private static int hands;

    private WorksCredit() {}

    static boolean key(ResourceLocation id) { return KILN_RUN.equals(id) || PRESS_RUN.equals(id) || PRESSED.equals(id); }

    // ---- Whose machine is it? ----

    private static boolean machine(BlockEntity be) {
        return be instanceof AbstractFurnaceBlockEntity || be instanceof MechanicalPressBlockEntity;
    }

    private static UUID operator(BlockEntity be) {
        var data = be.getPersistentData();
        return data.hasUUID(OPERATOR) ? data.getUUID(OPERATOR) : null;
    }

    private static void assign(BlockEntity be, UUID owner) {
        be.getPersistentData().putUUID(OPERATOR, owner);
        be.setChanged();
    }

    /** A placed machine starts with a clean record, even if its item carried an older one. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void placed(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var be = level.getBlockEntity(event.getPos());
        if (!machine(be)) return;
        forget(be.getPersistentData());
        if (event.getEntity() instanceof ServerPlayer player && (!(player instanceof FakePlayer)
                || player instanceof GolemOperator && ConstructionJob.automatic(event.getBlockSnapshot())))
            assign(be, player.getUUID());
        be.setChanged();
    }

    static void forget(CompoundTag data) {
        for (var tag : new String[] {OPERATOR, FIRED, RAN}) data.remove(tag);
    }

    /** A packed machine keeps its cargo and settings, not its former operator. */
    static void forget(ItemStack packed) {
        if (packed.has(DataComponents.BLOCK_ENTITY_DATA)) CustomData.update(DataComponents.BLOCK_ENTITY_DATA, packed, saved -> {
            var attached = saved.getCompound("NeoForgeData");
            forget(attached);
            if (attached.isEmpty()) saved.remove("NeoForgeData");
        });
    }

    /** Using an unclaimed furnace is enough. This is how an installation from an older save finds its owner. */
    @SubscribeEvent static void opened(PlayerContainerEvent.Open event) {
        var menu = event.getContainer();
        if (event.getEntity() instanceof ServerPlayer player
                && (menu instanceof AbstractFurnaceMenu || menu instanceof IntegratedKilnMenu)
                && menu.getSlot(0).container instanceof AbstractFurnaceBlockEntity furnace && mayRun(player, furnace)
                && (operator(furnace) == null || player.getUUID().equals(operator(furnace)))) claim(player, furnace, KILN_RUN);
    }

    private static boolean mayRun(ServerPlayer player, BlockEntity be) {
        return !(player instanceof FakePlayer) && be.getLevel() == player.level() && !be.isRemoved()
            && Copperline.canUse(player, be.getBlockPos(), InteractionHand.MAIN_HAND)
            && (!(be instanceof AbstractFurnaceBlockEntity furnace) || furnace.canOpen(player));
    }

    /** Take an unclaimed machine, and sign for work it has already done. */
    private static void claim(ServerPlayer player, BlockEntity be, ResourceLocation run) {
        if (operator(be) == null) assign(be, player.getUUID());
        if (be.getPersistentData().getBoolean(RAN)) sign(player, run);
    }

    private static UUID pressOwner(ServerLevel level, MechanicalPressBlockEntity press) {
        var owner = operator(press);
        if (owner != null) return owner;
        // Create has always saved who placed a press. A workshop built from a blueprint records its builder instead.
        var behaviour = BlockEntityBehaviour.get(press, AdvancementBehaviour.TYPE);
        if (behaviour != null) owner = ((PressOwnerAccess) behaviour).coppermine$owner();
        if (owner == null) {
            var lot = MillUpgrade.registered(level, press.getBlockPos());
            if (lot.hasUUID("Builder")) owner = lot.getUUID("Builder");
        }
        if (owner != null) assign(press, owner);
        return owner;
    }

    // ---- Furnaces: a real smelt, then a real automated removal ----

    /** Run a container click, so its removals are recognized as handwork. */
    public static void byHand(Runnable click) {
        hands++;
        try { click.run(); }
        finally { hands--; }
    }

    private static String name(ItemStack stack) { return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(); }

    static void smelted(AbstractFurnaceBlockEntity furnace, ItemStack product) {
        if (!(furnace.getLevel() instanceof ServerLevel) || product.isEmpty()) return;
        var data = furnace.getPersistentData();
        if (data.getBoolean(RAN) || data.getString(FIRED).equals(name(product))) return;
        data.putString(FIRED, name(product));
        furnace.setChanged();
    }

    private static boolean output(AbstractFurnaceBlockEntity furnace, int slot) {
        return slot == 2 || furnace instanceof IntegratedKilnEntity && slot >= IntegratedKilnEntity.baySlot(IntegratedKilnEntity.OUTPUT, 0)
            && slot <= IntegratedKilnEntity.baySlot(IntegratedKilnEntity.OUTPUT, IntegratedKilnEntity.LINED - 1);
    }

    private static int stored(AbstractFurnaceBlockEntity furnace, String product) {
        int count = 0;
        for (int slot = 2; slot < furnace.getContainerSize(); slot++) {
            var stack = furnace.getItem(slot);
            if (output(furnace, slot) && !stack.isEmpty() && name(stack).equals(product)) count += stack.getCount();
        }
        return count;
    }

    /**
     * Every hopper, chute, funnel, conduit and golem pulls through Container.removeItem. Some callers put the item
     * straight back when their target is full, so look again after this tick before believing it.
     */
    public static void removed(AbstractFurnaceBlockEntity furnace, int slot, ItemStack taken) {
        if (hands > 0 || taken.isEmpty() || !(furnace.getLevel() instanceof ServerLevel level) || !output(furnace, slot)) return;
        var data = furnace.getPersistentData();
        var product = name(taken);
        if (data.getBoolean(RAN) || !data.getString(FIRED).equals(product)) return;
        int left = stored(furnace, product);
        var server = level.getServer();
        server.tell(new TickTask(server.getTickCount(), () -> {
            if (!furnace.isRemoved() && level.getBlockEntity(furnace.getBlockPos()) == furnace && stored(furnace, product) <= left)
                delivered(level, furnace);
        }));
    }

    /** The blast tower moves its own output without a container call. It reports only finished transfers. */
    static void delivered(ServerLevel level, AbstractFurnaceBlockEntity furnace) {
        var data = furnace.getPersistentData();
        if (data.getBoolean(RAN) || !data.contains(FIRED)) return;
        data.putBoolean(RAN, true);
        data.remove(FIRED);
        furnace.setChanged();
        var owner = operator(furnace);
        if (owner != null) credit(level.getServer(), owner, KILN_RUN);
    }

    /** Crouch-use copper. Any furnace, before or after it runs. */
    static void inspect(ServerPlayer player, AbstractFurnaceBlockEntity furnace) {
        if (Copperline.has(player, Copperline.KILN)) {
            Copperline.say(player, "Your folio already records a working kiln.");
            return;
        }
        if (!mayRun(player, furnace)) {
            Copperline.say(player, "You need access to this furnace.");
            return;
        }
        claim(player, furnace, KILN_RUN);
        if (Copperline.has(player, Copperline.KILN)) return;
        Copperline.say(player, player.getUUID().equals(operator(furnace))
            ? "This furnace is yours to record. Smelt anything and let a hopper, chute, funnel or conduit take the output. It signs itself when the first item leaves."
            : "Another player runs this furnace. Inspect it again once something has carried a smelted item out.");
    }

    /** Finish an older save's witnessed batch under the new rule. Keep waiting while its chunk is unloaded. */
    static void adoptBatch(ServerPlayer player) {
        var data = Copperline.data(player);
        var batch = data.getCompound("batch");
        var level = player.server.getLevel(Copperline.siteDimension(batch, ""));
        var pos = BlockPos.of(batch.getLong("pos"));
        if (level != null && !level.hasChunkAt(pos)) return;
        data.remove("batch");
        if (level == null || !(level.getBlockEntity(pos) instanceof AbstractFurnaceBlockEntity furnace)) return;
        if (operator(furnace) == null) assign(furnace, player.getUUID());
        smelted(furnace, furnace.getItem(2));
    }

    // ---- Presses ----

    /** Create calls this once for each finished belt, depot or dropped-item pressing, before anything can take the result. */
    public static void pressed(MechanicalPressBlockEntity press, ItemStack result) {
        if (!result.isEmpty()) worked(press, true);
    }

    /** Basin compaction shows a working press. It is not a pressing recipe, so it opens no sheets. */
    public static void compacted(BlockEntity basin) {
        if (basin.getLevel() instanceof ServerLevel level
                && level.getBlockEntity(basin.getBlockPos().above(2)) instanceof MechanicalPressBlockEntity press) worked(press, false);
    }

    private static void worked(MechanicalPressBlockEntity press, boolean manufactured) {
        if (!(press.getLevel() instanceof ServerLevel level)) return;
        var data = press.getPersistentData();
        if (!data.getBoolean(RAN)) {
            data.putBoolean(RAN, true);
            press.setChanged();
        }
        var owner = pressOwner(level, press);
        if (owner == null) return;
        credit(level.getServer(), owner, PRESS_RUN);
        var online = level.getServer().getPlayerList().getPlayer(owner);
        if (manufactured && (online == null || ProductionMastery.issuer(online) != null)) credit(level.getServer(), owner, PRESSED);
    }

    /** A press that has worked, or one turning over a copper sheet as before. Neither claims the player made that sheet. */
    static void inspect(ServerPlayer player, MechanicalPressBlockEntity press, boolean sheet) {
        if (!mayRun(player, press)) {
            Copperline.say(player, "You need access to this press.");
            return;
        }
        if (pressOwner(player.serverLevel(), press) == null) assign(press, player.getUUID());
        if (press.getPersistentData().getBoolean(RAN) || sheet && press.getKineticSpeed() != 0) {
            if (Copperline.has(player, Copperline.PRESS)) Copperline.say(player, "Your folio already records a working press.");
            sign(player, PRESS_RUN);
        } else Copperline.say(player, "Turn this press and let it press one item. It signs itself, even if a funnel or belt takes the result away.");
    }

    /** Certain golem and workshop orders press without a Create press block. */
    static ResourceLocation workshop(WorkshopPlanner.Producer producer) {
        return producer.kind() == WorkshopPlanner.Kind.PROCESS && producer.holder() != null
            && producer.holder().value().getType() == AllRecipeTypes.PRESSING.getType() ? PRESSED : null;
    }

    // ---- Records ----

    private static void credit(MinecraftServer server, UUID owner, ResourceLocation run) {
        if (ProductionMastery.of(server).prove(new ProductionMastery.Credit(owner, IndustrialProfile.active(server), run)))
            announce(server, owner);
    }

    private static void sign(ServerPlayer player, ResourceLocation run) {
        credit(player.server, player.getUUID(), run);
        sync(player);
    }

    static void announce(MinecraftServer server, UUID owner) {
        var player = server.getPlayerList().getPlayer(owner);
        if (player != null) sync(player);
    }

    private static Set<UUID> crew(ServerPlayer player) {
        var crew = new HashSet<UUID>();
        crew.add(player.getUUID());
        if (ModList.get().isLoaded("ftbteams")) try {
            FTBTeamsAPI.api().getManager().getTeamForPlayerID(player.getUUID()).ifPresent(team -> crew.addAll(team.getMembers()));
        } catch (RuntimeException | LinkageError notReady) {
            // The next stock check asks again once FTB Teams has loaded.
        }
        return crew;
    }

    /** Turn ledger entries into this player's facts. Runs at login, on new credit and with the shop's stock check. */
    static void sync(ServerPlayer player) {
        if (player instanceof FakePlayer || Copperline.has(player, PRESSING) && Copperline.has(player, Copperline.KILN)
                && Copperline.has(player, Copperline.PRESS)) return;
        var ledger = ProductionMastery.of(player.server);
        // Create's "Bonk!" is already the record of a real pressing in a press this player placed.
        var bonk = player.server.getAdvancements().get(CREATE_PRESS);
        if (bonk != null && player.getAdvancements().getOrStartProgress(bonk).isDone())
            for (var run : new ResourceLocation[] {PRESS_RUN, PRESSED})
                ledger.prove(new ProductionMastery.Credit(player.getUUID(), IndustrialProfile.active(player.server), run));
        if (!Copperline.has(player, Copperline.KILN) && ledger.proven(player.getUUID(), KILN_RUN)) {
            Copperline.record(player, Copperline.KILN);
            Copperline.say(player, "Your kiln empties itself. Claim your workshop parts in Fieldwork.");
            Copperline.ring(player.serverLevel(), player.blockPosition(), .8f);
            Copperline.age(player);
        }
        if (!Copperline.has(player, Copperline.PRESS) && ledger.proven(player.getUUID(), PRESS_RUN)) {
            Copperline.record(player, Copperline.PRESS);
            Copperline.say(player, "Your press works. " + (Copperline.has(player, Copperline.AGE)
                ? "Take a copper sheet to your home station to open the line."
                : "Freight still needs a self-emptying kiln and two signed stations."));
            Copperline.ring(player.serverLevel(), player.blockPosition(), 1.2f);
        }
        if (!Copperline.has(player, PRESSING) && crew(player).stream().anyMatch(member -> ledger.proven(member, PRESSED))) {
            Copperline.record(player, PRESSING);
            Copperline.say(player, "Pressing learned. Ada stocks each kind of sheet once you have held one.");
        }
    }

    /** What a sheet still needs, when only half of it is done. */
    static String missing(ServerPlayer player, java.util.List<String> conditions) {
        if (!conditions.contains("fact:" + PRESSING)) return null;
        boolean pressing = Copperline.has(player, PRESSING);
        boolean held = conditions.stream().filter(c -> c.startsWith("obtained:")).allMatch(c -> MiningShop.holds(player, c));
        return held && !pressing ? "Press one item in your or a teammate's press, or order it from a golem."
            : pressing && !held ? "Hold one of these sheets first. You already know pressing." : null;
    }
}
