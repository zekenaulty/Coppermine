package transferprobe;

import static transferprobe.FoldRoomLoading.*;

import com.google.gson.Gson;
import dev.ftb.mods.ftbchunks.api.ChunkTeamData;
import dev.ftb.mods.ftbchunks.api.ClaimedChunk;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.FTBChunksProperties;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;
import dev.ftb.mods.ftbteams.api.event.TeamEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ForcedChunksSavedData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

/** One private server. Real FTB transitions and barrel stock, simulated installation and pickup. */
@Mod(value = "transferprobe", dist = Dist.DEDICATED_SERVER)
public final class TransferProbe {
    static final String PLAYER = "GateKeeper";
    static final ChunkDimPos SITE = new ChunkDimPos(Level.OVERWORLD, 24, 24);
    static final BlockPos FROM = new BlockPos(902, -59, 392), TO = FROM.east();
    static final UUID ORIGIN = UUID.randomUUID();
    static final Gson JSON = new Gson();
    final List<Edge> edges = new ArrayList<>();
    String phase = "idle";
    Team next;
    ServerLevel level;
    ClaimedChunk original;
    ChunkTeamData personal;
    long claimed, reserved;
    FoldRoomInput input;
    FoldRoomInput.Route consent;
    FoldRoomInput.Offer first, returning, delayed, prePickup;
    InvWrapper receiver;
    BarrelBlockEntity endpoint;
    boolean open = true;
    int moved;
    PartyTrial party;

    public TransferProbe() throws IOException {
        var here = Path.of("").toRealPath();
        if (!here.endsWith("runs/qa-server-transfer396") || !Files.isRegularFile(here.resolve(".mcbotty-disposable"))
                || !Files.readString(here.resolve(".transferprobe")).strip().equals("transfer396")
                || !Files.readAllLines(here.resolve("server.properties")).contains("server-ip=127.0.0.1")) return;
        NeoForge.EVENT_BUS.addListener(this::commands);
        NeoForge.EVENT_BUS.addListener(this::post);
        NeoForge.EVENT_BUS.addListener(this::logout);
        party = new PartyTrial(this);
        TeamEvent.PLAYER_CHANGED.register(event -> {
            if (input == null || !event.getPlayerId().equals(consent.writer())) return;
            input.invalidate();
            if (event.getPreviousTeam().isEmpty()) return;
            if (!(phase.equals("armed") && event.getTeam().isPartyTeam()
                    || phase.equals("party") && event.getTeam().isPlayerTeam())) return;
            try {
                check(next == null, "unobserved team transition");
                next = event.getTeam();
                // Ask again now, even though the *previous* claim can still tick.
                boolean fresh = preview().isPresent();
                record("change", -1, fresh);
                check(!fresh, "grant survived a team switch");
            } catch (RuntimeException ex) {
                fail(ex);
                next = null;
            }
        });
    }

    static void check(boolean value, String why) {
        if (!value) throw new IllegalStateException(why);
    }

    void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (input != null) input.invalidate();
        party.logout();
    }

    record Tickets(int ticket, int foreign, int plain) {}

    Tickets tickets(UUID expected) {
        var forced = level.getDataStorage().get(ForcedChunksSavedData.factory(), ForcedChunksSavedData.FILE_ID);
        int own = 0, other = 0, plain = 0;
        if (forced != null) {
            var tag = forced.save(new CompoundTag(), level.registryAccess());
            for (var controller : tag.getList("ModForced", Tag.TAG_COMPOUND)) {
                var group = (CompoundTag) controller;
                if (!group.getString("Controller").equals("ftbchunks:default")) continue;
                for (var entry : group.getList("ModForced", Tag.TAG_COMPOUND)) {
                    var chunk = (CompoundTag) entry;
                    if (chunk.getLong("Chunk") != SITE.chunkPos().toLong()) continue;
                    for (var id : chunk.getList("TickingEntities", Tag.TAG_INT_ARRAY)) {
                        if (NbtUtils.loadUUID(id).equals(expected)) own++;
                        else other++;
                    }
                    plain += chunk.getList("Entities", Tag.TAG_INT_ARRAY).size();
                }
            }
        }
        return new Tickets(own, other, plain);
    }

    record Rig(boolean present, boolean ticking, int top, int hopper, int out) {}

    int count(Object block, boolean hopper, boolean copper) {
        if (block == null) return -1;
        if (!(block instanceof RandomizableContainerBlockEntity inv) || inv.getLootTable() != null
                || !(hopper ? inv instanceof HopperBlockEntity : inv instanceof BarrelBlockEntity)) return -2;
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            var item = inv.getItem(i);
            if (!item.isEmpty() && !item.is(copper ? Items.COPPER_INGOT : Items.COBBLESTONE)) return -2;
            n += item.getCount();
        }
        return n;
    }

    Rig rig(int x) {
        var source = level.getChunkSource();
        var chunk = source.getChunkNow(x, 24);
        var p = new BlockPos(16 * x + 8, -59, 392);
        boolean ticking = source.isPositionTicking(net.minecraft.world.level.ChunkPos.asLong(x, 24));
        if (chunk == null) return new Rig(false, ticking, -1, -1, -1);
        var blocks = chunk.getBlockEntities();
        return new Rig(true, ticking, count(blocks.get(p.above()), false, false),
                count(blocks.get(p), true, false), count(blocks.get(p.below()), false, false));
    }

    BarrelBlockEntity barrel(BlockPos pos) {
        var chunk = level.getChunkSource().getChunkNow(56, 24);
        return chunk != null && chunk.getBlockEntities().get(pos) instanceof BarrelBlockEntity b
                && b.getLootTable() == null && !b.isRemoved() ? b : null;
    }

    List<Integer> stock() {
        return List.of(count(barrel(FROM), false, true), count(barrel(TO), false, true));
    }

    static String kind(Team team) {
        return team == null ? "none" : team.isPlayerTeam() ? "personal" : team.isPartyTeam() ? "party" : "other";
    }

    record Native(Team team, ClaimedChunk claim, Team owner, boolean member, Tickets tickets) {}

    Native current() {
        var player = level.getServer().getPlayerList().getPlayerByName(PLAYER);
        var team = player == null ? null : FTBTeamsAPI.api().getManager().getTeamForPlayerID(player.getUUID()).orElse(null);
        var claim = FTBChunksAPI.api().getManager().getChunk(SITE);
        var owner = claim == null ? null : claim.getTeamData().getTeam();
        boolean member = team != null && team.isValid() && team.getOnlineMembers().contains(player)
                && team.getRankForPlayer(player.getUUID()).isMemberOrBetter();
        return new Native(team, claim, owner, member, tickets(owner == null ? null : owner.getId()));
    }

    FoldRoomInput.Inspection inspect() {
        var player = level.getServer().getPlayerList().getPlayerByName(PLAYER);
        if (player == null || level.getServer().getPlayerCount() != 1 || player.hasPermissions(2)
                || !consent.writer().equals(player.getUUID()) || player.level() != level
                || !FTBTeamsAPI.api().isManagerLoaded() || !FTBChunksAPI.api().isManagerLoaded()) return null;
        var live = current();
        if (live.team == null || live.owner == null || !live.owner.isValid() || live.claim != original
                || live.claim.getTimeClaimed() != claimed || !live.claim.isForceLoaded()
                || live.claim.getForceLoadedTime() != reserved
                || live.claim.hasForceLoadExpired(System.currentTimeMillis())) return null;
        var owner = live.owner.getId();
        var data = live.claim.getTeamData();
        if (data.getForceLoadedChunks().size() != 1 || !data.getForceLoadedChunks().contains(live.claim)) return null;
        var dest = barrel(TO);
        if (dest == null || barrel(FROM) == null) return null;
        if (endpoint != dest) {
            endpoint = dest;
            receiver = new InvWrapper(dest);
        }
        var id = consent.door().binding().room();
        var origin = new Exterior(ORIGIN, Optional.of(owner), live.member && owner.equals(live.team.getId())
                && live.tickets.equals(new Tickets(1, 0, 0)), rig(24).ticking, List.of(id));
        var allowance = new Allowance(data.getMaxForceLoadChunks(), Set.of(ORIGIN), !live.owner.getOnlineMembers().isEmpty());
        var inside = new Interior(Binding.PLACED, Optional.empty(), rig(56).ticking, Set.of(1L), List.of());
        var plan = plan(List.of(origin), Map.of(owner, allowance), Map.of(id, inside), 0, 16);
        // Conservative fixture rule. NeoForge registers separate settings for edits and interactions.
        // The destination is unclaimed. No real folded dimension or policy hook.
        boolean allowed = data.canPlayerUse(player, FTBChunksProperties.BLOCK_EDIT_MODE)
                && data.canPlayerUse(player, FTBChunksProperties.BLOCK_INTERACT_MODE)
                && FTBChunksAPI.api().getManager().getChunk(new ChunkDimPos(level, TO)) == null;
        return new FoldRoomInput.Inspection(consent, live.team.getId(), owner, live.member, allowed, open, plan, receiver);
    }

    void arm() {
        var live = current();
        check(phase.equals("idle") && live.team.isPlayerTeam() && live.member && live.team == live.owner
                && stock().equals(List.of(16, 0)), "need original stock and personal claim");
        original = live.claim;
        claimed = original.getTimeClaimed();
        reserved = original.getForceLoadedTime();
        personal = original.getTeamData();
        var writer = live.team.getId();
        var disk = new RoomBindingStore();
        disk.simulatePlacement = true;
        var book = new FoldRoomRegistry(UUID.randomUUID(), disk);
        var blank = UUID.randomUUID();
        var op = UUID.randomUUID();
        disk.seed(writer, blank);
        check(book.reserve(writer, op, blank), "reserve");
        var key = book.issued(writer, op).orElseThrow();
        var door = book.prepare(writer, key, GlobalPos.of(Level.OVERWORLD, new BlockPos(392, -59, 392))).orElseThrow();
        check(book.recover(), "book");
        consent = new FoldRoomInput.Route(writer, writer, ORIGIN, door, 0, GlobalPos.of(Level.OVERWORLD, TO), Direction.WEST, 0);
        input = new FoldRoomInput(book, this::inspect);
        first = preview().orElseThrow();
        returning = preview().orElseThrow();
        delayed = preview().orElseThrow();
        phase = "armed";
    }

    Optional<FoldRoomInput.Offer> preview() {
        return input.preview(consent, barrel(FROM).getItem(0).copyWithCount(4));
    }

    // No source subtraction before acceptance. These isolated barrels have no other copper writer.
    int send(FoldRoomInput.Offer offer) {
        var from = barrel(FROM);
        var old = from.getItem(0);
        check(old.is(Items.COPPER_INGOT) && old.getCount() >= 4, "source");
        var left = offer.commit(old.copyWithCount(4));
        int accepted = 4 - left.getCount();
        check(accepted >= 0 && accepted <= 4 && (left.isEmpty() || ItemStack.isSameItemSameComponents(old, left)), "remainder");
        if (accepted > 0) from.setItem(0, old.copyWithCount(old.getCount() - accepted));
        moved += accepted;
        check(stock().equals(List.of(16 - moved, moved)), "unbalanced transfer");
        return accepted;
    }

    record Edge(String when, long tick, String changeTo, String team, String claim, boolean effectiveChanged,
                boolean claimChanged, boolean member, boolean oldOwner, boolean oldMember, boolean sameClaim,
                boolean sameFlag, Tickets tickets, boolean ticking, int accepted, boolean preview) {}

    void record(String when, int accepted, boolean fresh) {
        var v = current();
        var id = next.getId();
        edges.add(new Edge(when, level.getGameTime(), kind(next), kind(v.team), kind(v.owner),
                v.team != null && id.equals(v.team.getId()), v.owner != null && id.equals(v.owner.getId()), v.member,
                personal.getTeam().getRankForPlayer(consent.writer()).isOwner(), personal.isTeamMember(consent.writer()),
                original == v.claim && v.claim.getTimeClaimed() == claimed,
                v.claim != null && v.claim.isForceLoaded() && v.claim.getForceLoadedTime() == reserved,
                v.tickets, rig(24).ticking, accepted, fresh));
    }

    void fail(RuntimeException ex) {
        phase = "failed";
        ex.printStackTrace();
    }

    void post(ServerTickEvent.Post event) {
        if (next == null) return;
        try {
            boolean party = next.isPartyTeam();
            int accepted = send(party ? first : returning);
            var fresh = preview();
            record("first-post", accepted, fresh.isPresent());
            check(accepted == 0 && (!party || fresh.isEmpty()), "old route admitted");
            phase = party ? "party" : "returned";
        } catch (RuntimeException ex) {
            fail(ex);
        } finally {
            next = null;
        }
    }

    void hold() {
        check(phase.equals("returned") && send(delayed) == 0, "lost custody");
        var pending = preview().orElseThrow();
        prePickup = preview().orElseThrow();
        input.invalidate();
        open = false;
        check(send(pending) == 0 && preview().isEmpty(), "pickup admitted");
        phase = "held";
    }

    void finish() {
        check(phase.equals("held") && preview().isEmpty(), "resumed without decision");
        open = true;
        check(send(prePickup) == 0, "pre-pickup offer survived reopening");
        var fresh = preview().orElseThrow();
        check(send(fresh) == 4 && send(fresh) == 0, "fresh delivery or replay");
        phase = "done";
    }

    String status() {
        var p = level.getServer().getPlayerList().getPlayerByName(PLAYER);
        var v = current();
        var claims = FTBChunksAPI.api().getManager().getAllClaimedChunks();
        var values = new TreeMap<String, Object>();
        values.put("phase", phase);
        values.put("tick", level.getGameTime());
        values.put("players", level.getServer().getPlayerCount());
        values.put("chunk", p == null ? -1 : p.chunkPosition().x);
        values.put("op", p != null && p.hasPermissions(2));
        values.put("claims", claims.size());
        values.put("flags", claims.stream().filter(ClaimedChunk::isForceLoaded).count());
        values.put("team", kind(v.team));
        values.put("claim", kind(v.owner));
        values.put("member", v.member);
        if (p != null && v.claim != null) {
            var data = v.claim.getTeamData();
            values.put("mayEdit", data.canPlayerUse(p, FTBChunksProperties.BLOCK_EDIT_MODE));
            values.put("mayInteract", data.canPlayerUse(p, FTBChunksProperties.BLOCK_INTERACT_MODE));
        }
        values.put("matched", v.team != null && v.owner != null && v.team.getId().equals(v.owner.getId()));
        values.put("offline", v.claim != null && v.claim.getTeamData().canDoOfflineForceLoading());
        values.put("max", v.claim == null ? -1 : v.claim.getTeamData().getMaxForceLoadChunks());
        values.put("ticket", v.tickets.ticket);
        values.put("foreign", v.tickets.foreign);
        values.put("plain", v.tickets.plain);
        values.put("24", rig(24));
        values.put("56", rig(56));
        values.put("stock", stock());
        values.put("edges", edges);
        party.describe(values);
        var now = input == null ? null : inspect();
        if (input != null) values.put("ready", now != null && now.member() && now.claimsAllow() && now.open()
                && consent.team().equals(now.effectiveTeam()) && consent.team().equals(now.claimTeam())
                && now.plan().producing().contains(consent.door().binding().room()));
        return JSON.toJson(values);
    }

    void commands(RegisterCommandsEvent event) {
        var root = Commands.literal("transferprobe").requires(s -> s.hasPermission(4) && s.getEntity() == null);
        for (var action : List.of("now", "arm", "hold", "finish", "prime", "handover", "back",
                "beforekick", "lost", "restored", "finishparty")) {
            root.then(Commands.literal(action).executes(ctx -> {
                level = ctx.getSource().getServer().overworld();
                try {
                    switch (action) {
                        case "arm" -> arm();
                        case "hold" -> hold();
                        case "finish" -> finish();
                        case "now" -> {}
                        default -> party.step(action);
                    }
                } catch (RuntimeException ex) {
                    fail(ex);
                }
                ctx.getSource().sendSuccess(() -> Component.literal(status()), false);
                return 1;
            }));
        }
        event.getDispatcher().register(root);
    }
}
