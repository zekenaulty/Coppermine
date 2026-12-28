package transferprobe;

import static transferprobe.FoldRoomLoading.*;
import static transferprobe.TransferProbe.*;

import dev.ftb.mods.ftbchunks.api.ClaimedChunk;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.FTBChunksProperties;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;
import dev.ftb.mods.ftbteams.api.event.TeamEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

/** Two real party members. The second owns the simulated room and grants its builder a route. */
final class PartyTrial {
    static final String SECOND = "GateSmith";
    private final TransferProbe rig;
    private Team party;
    private UUID a, b;
    private ClaimedChunk claim;
    private long claimed, loaded;
    private FoldRoomInput input;
    private FoldRoomInput.Route writer, replacement, consent;
    private FoldRoomInput.Offer held, returning, beforeKick, delayed;
    private int transfers, teamEvents;
    private final List<Change> changes = new ArrayList<>();
    private final Map<String, Integer> deliveries = new java.util.LinkedHashMap<>();

    PartyTrial(TransferProbe rig) {
        this.rig = rig;
        TeamEvent.OWNERSHIP_TRANSFERRED.register(e -> {
            if (active() && e.getTeam().getId().equals(party.getId())) {
                input.invalidate();
                transfers++;
                record("leader");
            }
        });
        TeamEvent.PLAYER_CHANGED.register(e -> {
            if (active() && (e.getPlayerId().equals(a) || e.getPlayerId().equals(b))) {
                input.invalidate();
                teamEvents++;
                record(e.getTeam().getId().equals(party.getId()) ? "in" : "out");
            }
        });
    }

    boolean active() {
        return input != null && !rig.phase.equals("done") && !rig.phase.equals("failed");
    }

    void logout() {
        if (active()) {
            input.invalidate();
            rig.phase = "failed";
        }
    }

    record Change(long tick, String event, String rankA, String rankB, boolean memberA, boolean sameClaim,
                  boolean ticket, boolean ticking) {}

    private void record(String event) {
        try {
            changes.add(new Change(rig.level.getGameTime(), event, rank(a), rank(b), member(player(a)),
                    sameClaim(), rig.tickets(party.getId()).ticket() == 1, rig.rig(24).ticking()));
        } catch (RuntimeException ex) {
            rig.fail(ex);
        }
    }

    private ServerPlayer player(UUID id) {
        return rig.level.getServer().getPlayerList().getPlayer(id);
    }

    private String rank(UUID id) {
        return party.getRankForPlayer(id).name();
    }

    private Team effective(ServerPlayer p) {
        return FTBTeamsAPI.api().getManager().getTeamForPlayerID(p.getUUID()).orElseThrow();
    }

    private boolean member(ServerPlayer p) {
        return effective(p).getId().equals(party.getId()) && party.getOnlineMembers().contains(p)
                && party.getRankForPlayer(p.getUUID()).isMemberOrBetter();
    }

    private boolean sameClaim() {
        return FTBChunksAPI.api().getManager().getChunk(SITE) == claim && party.isValid()
                && claim.getTeamData().getTeam() == party && claim.getTimeClaimed() == claimed
                && claim.isForceLoaded() && claim.getForceLoadedTime() == loaded
                && !claim.hasForceLoadExpired(System.currentTimeMillis());
    }

    private boolean present(ServerPlayer p) {
        return p != null && p.level() == rig.level && p.chunkPosition().x == 56 && p.chunkPosition().z == 24
                && !p.hasPermissions(2) && p.gameMode.getGameModeForPlayer() == net.minecraft.world.level.GameType.SURVIVAL;
    }

    private boolean service() {
        return rig.level.getServer().getPlayerCount() == 2 && present(player(a)) && present(player(b))
                && FTBTeamsAPI.api().isManagerLoaded() && FTBChunksAPI.api().isManagerLoaded() && sameClaim()
                && member(player(b)) && rig.tickets(party.getId()).equals(new Tickets(1, 0, 0))
                && rig.rig(24).ticking() && rig.rig(56).ticking()
                && rig.barrel(TO) == rig.endpoint && rig.barrel(FROM) != null
                && FTBChunksAPI.api().getManager().getChunk(new ChunkDimPos(rig.level, TO)) == null;
    }

    private FoldRoomInput.Inspection inspect() {
        if (consent == null) return null;
        check(service(), "interrupted service during inspection");
        var p = player(consent.writer());
        var data = claim.getTeamData();
        check(data.getForceLoadedChunks().size() == 1 && data.getForceLoadedChunks().contains(claim),
                "incomplete reservation census");
        // Keep the party's sponsorship independent of which writer is trying to deliver.
        var room = consent.door().binding().room();
        var root = new Exterior(ORIGIN, Optional.of(party.getId()), true, true, List.of(room));
        var budget = new Allowance(data.getMaxForceLoadChunks(), Set.of(ORIGIN), true);
        var inside = new Interior(Binding.PLACED, Optional.empty(), true, Set.of(1L), List.of());
        var plan = plan(List.of(root), Map.of(party.getId(), budget), Map.of(room, inside), 0, 16);
        check(plan.producing().contains(room), "lost independent sponsorship");
        boolean allowed = data.canPlayerUse(p, FTBChunksProperties.BLOCK_EDIT_MODE)
                && data.canPlayerUse(p, FTBChunksProperties.BLOCK_INTERACT_MODE);
        return new FoldRoomInput.Inspection(consent, effective(p).getId(), party.getId(), member(p), allowed,
                true, plan, rig.receiver);
    }

    private Optional<FoldRoomInput.Offer> preview(FoldRoomInput.Route route) {
        return input.preview(route, rig.barrel(FROM).getItem(0).copyWithCount(4));
    }

    private int send(String name, FoldRoomInput.Offer offer) {
        check(!deliveries.containsKey(name), "repeated step");
        int sent = rig.send(offer);
        deliveries.put(name, sent);
        return sent;
    }

    private void prime() {
        check(rig.phase.equals("idle") && rig.stock().equals(List.of(16, 0)), "fresh stock");
        var players = rig.level.getServer().getPlayerList();
        a = players.getPlayerByName(PLAYER).getUUID();
        b = players.getPlayerByName(SECOND).getUUID();
        party = effective(player(a));
        claim = FTBChunksAPI.api().getManager().getChunk(SITE);
        claimed = claim.getTimeClaimed();
        loaded = claim.getForceLoadedTime();
        rig.endpoint = rig.barrel(TO);
        rig.receiver = new InvWrapper(rig.endpoint);
        check(party.isPartyTeam() && party.getOwner().equals(a) && member(player(a)) && service(), "party setup");

        var disk = new RoomBindingStore();
        disk.simulatePlacement = true;
        var book = new FoldRoomRegistry(UUID.randomUUID(), disk);
        var blank = UUID.randomUUID();
        var op = UUID.randomUUID();
        disk.seed(b, blank);
        check(book.reserve(b, op, blank), "reserve");
        var key = book.issued(b, op).orElseThrow();
        var door = book.prepare(b, key, GlobalPos.of(Level.OVERWORLD, new BlockPos(392, -59, 392))).orElseThrow();
        check(book.recover() && book.access(b, key.room(), 0, a, Optional.of(FoldRoomRegistry.Role.BUILDER)), "builder");
        writer = new FoldRoomInput.Route(a, party.getId(), ORIGIN, door, 1, GlobalPos.of(Level.OVERWORLD, TO), Direction.WEST, 0);
        replacement = new FoldRoomInput.Route(b, party.getId(), ORIGIN, door, 1, writer.inlet(), writer.face(), writer.slot());
        input = new FoldRoomInput(book, this::inspect);
        consent = writer;
        check(preview(replacement).isEmpty(), "room ownership alone opened inlet");
        held = preview(writer).orElseThrow();
        returning = preview(writer).orElseThrow();
        rig.phase = "primed";
    }

    private void expect(String phase, int leaders, int changes, UUID owner) {
        check(rig.phase.equals(phase) && transfers == leaders && teamEvents == changes
                && party.getOwner().equals(owner) && service() && rig.stock().equals(List.of(16, 0)), phase);
    }

    void step(String action) {
        switch (action) {
            case "prime" -> prime();
            case "handover" -> {
                expect("primed", 1, 0, b);
                // The former leader remains an officer, a room builder and the approved writer.
                check(send("handover", held) == 0 && preview(writer).isPresent(), "leadership vs membership");
                rig.phase = "handed";
            }
            case "back" -> {
                expect("handed", 2, 0, a);
                check(send("back", returning) == 0 && preview(writer).isPresent(), "offer survived leadership return");
                rig.phase = "back";
            }
            case "beforekick" -> {
                expect("back", 3, 0, b);
                check(preview(replacement).isEmpty(), "party leader inherited the route");
                beforeKick = preview(writer).orElseThrow();
                delayed = preview(writer).orElseThrow();
                rig.phase = "pending";
            }
            case "lost" -> {
                expect("pending", 3, 1, b);
                // Probe the still-named writer first, with independent production and room access intact.
                check(consent == writer && !member(player(a)) && send("lost", beforeKick) == 0
                        && preview(writer).isEmpty(), "removed member");
                input.invalidate();
                consent = null;
                rig.phase = "lost";
            }
            case "restored" -> {
                expect("lost", 3, 2, b);
                check(member(player(a)) && send("restored", delayed) == 0 && preview(writer).isEmpty()
                        && preview(replacement).isEmpty(), "rejoin restored revoked consent");
                rig.phase = "restored";
            }
            case "finishparty" -> {
                expect("restored", 3, 2, b);
                input.invalidate();
                consent = replacement;
                check(preview(writer).isEmpty(), "old route selected");
                var fresh = preview(replacement).orElseThrow();
                check(send("fresh", fresh) == 4 && send("replay", fresh) == 0, "successor or replay");
                rig.phase = "done";
            }
            default -> throw new IllegalArgumentException(action);
        }
    }

    record Status(String rankA, String rankB, boolean sameClaim, boolean memberA, boolean editA, boolean interactA,
                  int teamEvents, int transfers, int transferred, int chunkB, boolean opB, List<Change> changes,
                  Map<String, Integer> deliveries) {}

    void describe(Map<String, Object> status) {
        if (input == null || player(a) == null || player(b) == null || !sameClaim()) return;
        var data = claim.getTeamData();
        status.put("party", new Status(rank(a), rank(b), sameClaim(), member(player(a)),
                data.canPlayerUse(player(a), FTBChunksProperties.BLOCK_EDIT_MODE),
                data.canPlayerUse(player(a), FTBChunksProperties.BLOCK_INTERACT_MODE),
                teamEvents, transfers, rig.moved, player(b).chunkPosition().x, player(b).hasPermissions(2),
                changes, deliveries));
    }
}
