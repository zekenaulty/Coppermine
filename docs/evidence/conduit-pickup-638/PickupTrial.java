package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;

import static dev.zythis.coppermine.ConduitHardwareEdit.*;

/** QA overlay. One marked loopback world, sequential Survival actors, never an installation action. */
@EventBusSubscriber(modid = "coppermine")
public final class PickupTrial {
    static final Path LOG = Path.of("pickup-638");
    static final List<String> STEPS = List.of("craft", "merge", "partial", "veto", "redirect", "held",
            "receive", "limited", "full", "free", "walk", "taken", "again");
    static final BlockPos GIFT = spot(802,330), BENCH = spot(807,330), PAIR = spot(802,322),
            LIMIT = spot(808,322), VETO = spot(813,322), REDIRECT = spot(813,329), SENTINEL = spot(813,334);
    static final ConduitHardware.Key KEY = new ConduitHardware.Key(Direction.WEST, ConduitDomain.ITEM, 3);
    static final AABB AREA = new AABB(800, 99, 320, 816, 106, 336);

    static BlockPos spot(int x, int z) { return new BlockPos(x, 102, z); }
    static void require(boolean ok, String reason) {
        if (!ok) throw new IllegalStateException(reason);
    }
    static void write(String key, Object value) throws Exception {
        Files.writeString(LOG.resolve(key), value.toString(), StandardOpenOption.CREATE_NEW);
    }
    static UUID id(String name) throws Exception { return UUID.fromString(Files.readString(LOG.resolve(name))); }

    @SubscribeEvent
    static void register(RegisterCommandsEvent event) {
        var root = Commands.literal("pickup638").requires(c -> c.hasPermission(4) && c.getEntity() == null);
        for (var step : STEPS) root.then(Commands.literal(step).executes(ctx -> {
            var source = ctx.getSource();
            try {
                var server = source.getServer();
                int i = STEPS.indexOf(step);
                boolean maker = i < 6;
                var p = server.getPlayerList().getPlayerByName(maker ? "QA_Smith" : "QA_Pal");
                var level = server.overworld();
                require(server.isDedicatedServer() && level.getSeed() == 638723 && server.getPlayerCount() == 1
                        && Files.isRegularFile(Path.of(".mcbotty-disposable")) && Files.isDirectory(LOG)
                        && !Files.isSymbolicLink(LOG) && Files.isRegularFile(LOG.resolve("permission")), "fixture");
                require(p != null && p.serverLevel() == level && p.isAlive() && !p.isCreative() && !p.isSpectator()
                        && !p.hasPermissions(2) && level.hasChunkAt(PAIR) && p.containerMenu == p.inventoryMenu, "actor");
                var team = FTBTeamsAPI.api().getManager().getTeamForPlayer(p).orElseThrow().getId();
                require(team.equals(p.getUUID()), "expected personal team");
                if (!maker) require(!team.equals(id("smith")), "shared team");
                if (step.equals("craft") || step.equals("receive")) write(maker ? "smith" : "pal", team);
                require(team.equals(id(maker ? "smith" : "pal")), "actor changed");
                if (i > 0) require(Files.isRegularFile(LOG.resolve(STEPS.get(i-1) + ".ok")), "previous step");
                write(step + ".started", level.getGameTime());
                String facts = run(p, step);
                require(p.containerMenu.getCarried().isEmpty() && p.inventoryMenu.getCarried().isEmpty(), "cursor");
                int loose = drops(level).stream().mapToInt(item -> item.getItem().getCount()).sum();
                String row = "P638 " + step + " " + level.getGameTime() + " " + bag(p) + " " + loose + " " + facts;
                write(step + ".ok", row);
                source.sendSuccess(() -> Component.literal(row), false);
                return 1;
            } catch (Exception failure) {
                source.sendFailure(Component.literal("P638 refused " + step + " " + failure.getClass().getSimpleName()
                        + " " + failure.getMessage()));
                return 0;
            }
        }));
        event.getDispatcher().register(root);
    }

    static boolean plain(ItemStack stack) {
        return ItemStack.isSameItemSameComponents(stack, ConduitHardware.stage());
    }
    static int bag(ServerPlayer p) {
        int count = 0;
        for (var stack : p.getInventory().items) if (stack.is(WaterMillContent.gearStage())) {
            require(plain(stack), "modified stage");
            count += stack.getCount();
        }
        require(count == p.getInventory().countItem(WaterMillContent.gearStage()), "equipment stage");
        return count;
    }
    static List<ItemEntity> drops(ServerLevel level) {
        var found = level.getEntitiesOfClass(ItemEntity.class, AREA,
                e -> e.isAlive() && e.getItem().is(WaterMillContent.gearStage()));
        for (var item : found) require(plain(item.getItem()) && item.getTarget() == null, "changed loose item");
        return found;
    }
    static ItemEntity item(ServerLevel level, String key, int n) throws Exception {
        var entity = level.getEntity(id(key));
        require(entity instanceof ItemEntity e && e.isAlive() && plain(e.getItem())
                && e.getItem().getCount() == n && e.getTarget() == null, "missing " + key);
        return (ItemEntity)entity;
    }
    static void park(ItemEntity e, BlockPos at) {
        e.setPos(Vec3.atCenterOf(at));
        e.setDeltaMovement(Vec3.ZERO);
        e.setNoGravity(true);
        e.setPickUpDelay(30000);
    }
    static void give(ServerPlayer p, int n, BlockPos at, String label) throws Exception {
        int slot = p.getInventory().findSlotMatchingItem(ConduitHardware.stage());
        require(slot >= 0, "no gift");
        var item = p.drop(p.getInventory().removeItem(slot, n), false, true);
        require(item != null && p.serverLevel().getEntity(item.getUUID()) == item
                && item.getItem().getCount() == n && item.getTarget() == null
                && item.saveWithoutId(new CompoundTag()).getUUID("Thrower").equals(p.getUUID()), "gift join");
        park(item, at);
        write(label, item.getUUID());
    }
    static String craft(ServerPlayer p) throws Exception {
        var level = p.serverLevel();
        require(bag(p) == 0 && drops(level).isEmpty() && level.isEmptyBlock(BENCH)
                && p.canInteractWithBlock(BENCH, 4), "fresh craft");
        level.setBlockAndUpdate(BENCH, Blocks.CRAFTING_TABLE.defaultBlockState());
        var bench = new CraftingMenu(7, p.getInventory(), ContainerLevelAccess.create(level, BENCH));
        p.containerMenu = bench;
        bench.getSlot(1).set(new ItemStack(AllBlocks.COGWHEEL.get(), 64));
        bench.getSlot(2).set(new ItemStack(AllBlocks.LARGE_COGWHEEL.get(), 64));
        bench.getSlot(3).set(new ItemStack(AllBlocks.SHAFT.get(), 64));
        bench.broadcastChanges();
        bench.clicked(0, 0, ClickType.QUICK_MOVE, p);
        for (int s=0; s<=9; s++) require(!bench.getSlot(s).hasItem(), "recipe leftovers");
        p.closeContainer();
        require(bag(p) == 64 && ConduitHardware.stage().getMaxStackSize() == 64, "craft result");
        give(p, 63, GIFT, "gift");
        require(bag(p) == 1, "split");
        var sentinel = new ItemEntity(level, 813.5,102.5,334.5, new ItemStack(Items.PAPER));
        park(sentinel, SENTINEL);
        sentinel.setUnlimitedLifetime();
        require(level.addFreshEntity(sentinel), "sentinel");
        write("paper", sentinel.getUUID());
        return "craft64 gift63";
    }

    static String mine(ServerPlayer p, BlockPos at, String mode) throws Exception {
        var level = p.serverLevel();
        require(p.canInteractWithBlock(at, 4) && level.isEmptyBlock(at) && level.isEmptyBlock(at.west()), "host site");
        level.setBlockAndUpdate(at.west(), Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(at, SolarThermalContent.CONDUIT.get().defaultBlockState());
        var node = (CopperlineConduitEntity)level.getBlockEntity(at);
        node.hardwareChanged(ConduitHardware.EMPTY.with(KEY, 2));
        ConduitMenu.open(p, node, Direction.WEST);
        var menu = p.containerMenu;
        var quote = offer(p, menu, node, KEY, Action.RECOVER, (a, m, c, k) ->
                m instanceof ConduitMenu local && local.conduit == c && local.editable(a) && KEY.equals(k));
        require(quote.verdict() == Verdict.READY, "pending return");
        ItemEntity[] seen = {null};
        int[] calls = {0};
        Consumer<EntityJoinLevelEvent> watch = e -> {
            if (e.getLevel() != level || !(e.getEntity() instanceof ItemEntity item)
                    || !item.blockPosition().equals(at) || !plain(item.getItem())) return;
            calls[0]++;
            seen[0] = item;
            if (mode.equals("redirect")) require(p.getInventory().add(item.getItem().copy()), "redirect");
            if (mode.equals("redirect") || mode.equals("veto")) e.setCanceled(true);
        };
        int before = bag(p);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, watch);
        try {
            require(p.gameMode.destroyBlock(at), "Survival removal");
        } finally {
            NeoForge.EVENT_BUS.unregister(watch);
        }
        require(calls[0] == 1 && seen[0].getItem().getCount() == 2 && level.isEmptyBlock(at)
                && node.hardware().installed().isEmpty(), "release");
        require(quote.preview().commit(p, menu) == Verdict.STALE
                && quote.preview().commit(p, menu) == Verdict.STALE, "pending replay");
        p.closeContainer();
        var drop = seen[0];
        write(mode + "-drop", drop.getUUID());
        boolean veto = mode.equals("veto") || mode.equals("redirect");
        require(veto ? level.getEntity(drop.getUUID()) == null : level.getEntity(drop.getUUID()) == drop,
                "entity admission");
        require(bag(p) == before + (mode.equals("redirect") ? 2 : 0), "unexpected bag");
        if (!veto) park(drop, at);
        if (mode.equals("merge")) {
            require(!drop.saveWithoutId(new CompoundTag()).hasUUID("Thrower"), "unexpected thrower");
            give(p, 1, at, "donor");
            require(drops(level).size() == 3, "expected separate donor before tick");
        }
        return "seed2 attempt2 " + (veto ? "veto" : "admitted") + " stale2";
    }

    static UUID watching;
    static ServerPlayer recipient;
    static int pre, post, original, remaining;

    @SubscribeEvent
    static void before(ItemEntityPickupEvent.Pre event) {
        if (event.getPlayer() == recipient && event.getItemEntity().getUUID().equals(watching)) pre++;
    }
    @SubscribeEvent
    static void after(ItemEntityPickupEvent.Post event) {
        if (event.getPlayer() != recipient || !event.getItemEntity().getUUID().equals(watching)) return;
        post++;
        original = event.getOriginalStack().getCount();
        remaining = event.getCurrentStack().getCount();
    }

    static void watch(ServerPlayer p, ItemEntity item) {
        require(watching == null, "overlapping observation");
        watching = item.getUUID();
        recipient = p;
        pre = post = 0;
        original = remaining = -1;
    }
    static String events() {
        watching = null;
        recipient = null;
        return "pre=" + pre + " post=" + post + " original=" + original + " remainder=" + remaining;
    }

    static String touch(ServerPlayer p, String name, int amount, int expected, int left) throws Exception {
        var e = item(p.serverLevel(), name, amount);
        require(p.distanceToSqr(e) < 12, "contact range");
        int before = bag(p);
        var at = e.blockPosition();
        watch(p, e);
        e.setPos(p.position());
        e.setNoPickUpDelay();
        e.playerTouch(p);
        String result = events();
        require(pre == 1 && bag(p) == expected && expected-before == amount-left, "pickup count " + result);
        if (left == 0) {
            require(e.isRemoved() && p.serverLevel().getEntity(id(name)) == null, "pickup still loose");
        } else {
            require(item(p.serverLevel(), name, left) == e, "remainder changed identity");
            park(e, at);
        }
        return result;
    }

    static String run(ServerPlayer p, String step) throws Exception {
        var level = p.serverLevel();
        var inv = p.getInventory();
        if (step.equals("craft")) return craft(p);
        require(level.getEntity(id("paper")) instanceof ItemEntity paper && paper.getItem().is(Items.PAPER), "lost control");
        switch (step) {
            case "merge": return mine(p, PAIR, step);
            case "partial": return mine(p, LIMIT, step);
            case "veto": return mine(p, VETO, step);
            case "redirect": return mine(p, REDIRECT, step);
            case "held":
            case "receive": {
                var merged = item(level, "merge-drop", 3);
                require(level.getEntity(id("donor")) == null && !merged.saveWithoutId(new CompoundTag()).hasUUID("Thrower")
                        && level.getEntity(id("veto-drop")) == null && level.getEntity(id("redirect-drop")) == null,
                        "unexpected survivor");
                item(level, "gift", 63);
                item(level, "partial-drop", 2);
                require(drops(level).size() == 3, "extra entities");
                if (step.equals("held")) {
                    require(bag(p) == 2, "redirect stock");
                    return "merge3 gift63 pair2";
                }
                require(bag(p) == 0 && p.getOffhandItem().isEmpty(), "nonempty recipient");
                String result = touch(p, "gift", 63, 63, 0);
                int first = inv.getFreeSlot();
                require(first >= 0, "missing filler space");
                write("filler", first);
                for (int i=0; i<36; i++) if (inv.getItem(i).isEmpty()) inv.setItem(i, new ItemStack(Items.STONE,64));
                require(inv.getFreeSlot() == -1 && inv.findSlotMatchingItem(ConduitHardware.stage()) >= 0, "bag setup");
                inv.setChanged();
                return result;
            }
            case "limited": {
                require(bag(p) == 63 && inv.getFreeSlot() == -1, "expected one space");
                return touch(p, "partial-drop", 2, 64, 1);
            }
            case "full": {
                require(bag(p) == 64 && inv.getFreeSlot() == -1, "expected no space");
                var prior = inv.save(new net.minecraft.nbt.ListTag());
                String result = touch(p, "partial-drop", 1, 64, 1);
                require(prior.equals(inv.save(new net.minecraft.nbt.ListTag())), "full inventory changed");
                return result;
            }
            case "free": {
                require(bag(p) == 64 && inv.getFreeSlot() == -1, "stock lost");
                int slot = Integer.parseInt(Files.readString(LOG.resolve("filler")));
                require(ItemStack.matches(inv.getItem(slot), new ItemStack(Items.STONE,64)), "filler replaced");
                inv.setItem(slot, ItemStack.EMPTY);
                var result = touch(p, "partial-drop", 1, 65, 0);
                require(ItemStack.matches(inv.getItem(slot), ConduitHardware.stage()), "wrong receiver slot");
                return result;
            }
            case "walk": {
                var merged = item(level, "merge-drop", 3);
                require(p.distanceToSqr(merged) < 4 && bag(p) == 65, "move to merged stack");
                watch(p, merged);
                merged.setNoPickUpDelay();
                return "armed";
            }
            case "taken":
            case "again": {
                require(bag(p) == 68 && drops(level).isEmpty(), "unsettled");
                int slot = Integer.parseInt(Files.readString(LOG.resolve("filler")));
                require(ItemStack.matches(inv.getItem(slot), ConduitHardware.stage().copyWithCount(4)), "stack identity");
                for (String key : List.of("gift", "donor", "merge-drop", "partial-drop", "veto-drop", "redirect-drop"))
                    require(level.getEntity(id(key)) == null, "retained " + key);
                if (step.equals("again")) {
                    require(watching == null && recipient == null, "expected restart");
                    return "stable";
                }
                var result = events();
                require(pre >= 1 && post == 1 && original == 3 && remaining == 0, "automatic pickup " + result);
                return result;
            }
            default: throw new IllegalStateException("unknown step");
        }
    }
}
