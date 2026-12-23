# #263 random travel and #387 Hub exhibits with two players

McBotty ran two real clients against one dedicated server to check what #414 left open: #263's `/coppermine rtp` with a second player present and inside someone else's claim, and #387's Skyfire receiver with a bystander and a teammate. The scenario is `tools/mcbotty/scenarios/two_players.py`. The build is main at `1d023f66`, staged play jar `40ee0013…52da9ec`, the same jar as `c39ec252`.

## Scene
- **Server.** A disposable `runs/qa-server-pair` server, started by `runServer` from the staged jar: offline mode, 127.0.0.1 only, Hub preset, seed 263. The scenario sets the Expert profile and restarts so it applies.
- **Players.** Two disposable clients, each with its own offline name and bridge port, joining by Direct Connection. **QA_Alpha** is the operator. **QA_Bravo** is an ordinary player. Windows are 854×480.
- **What goes through the clients.** Everything a player does: joining, the Wilds gate, `/coppermine rtp`, party commands, standing beside the receiver. The frames are theirs too.
- **What goes through RCON.** Setup, and reading positions, claims and advancements. Each RCON command and its reply is in `server-commands.jsonl`.
- **Same-tick starts.** A world datapack function starts both players' rtp in one tick. A second scheduled function then acts on Alpha (cancel, kick or a trip to the Hub), or stops the server, 21 ticks later.
- **Homes.** Each player founded a Wilds home through the Hub's Wilds gate with an empty hand. Run 2: Alpha at 7957, 1323 and Bravo at 32399, -1114, 24,563 blocks apart.
- **Landing checks.** Every landing is checked at the block the chat names: a solid floor that isn't water, and air at the feet and head.

Run 2 is a fresh world, run on the code in this PR. It is `report.json`; its restart case was rerun four times after the shutdown hang below. Run 1 is `report-run1.json`, an earlier world from the same seed, run during development. Its rows are given in brackets where they differ.

## #263: random travel
`rtp-pairs.webp`, `rtp-restart.webp`, `rtp-claims.webp`

### Beside a second player
| Case | Alpha | Bravo |
|---|---|---|
| Both request rtp in the same tick | landed 1,635 blocks out (2,014) | landed 965 blocks out (861) |
| Alpha runs `rtp cancel` 21 ticks later | "Random teleport cancelled.", did not move | landed 1,201 (1,699) |
| Alpha is kicked 21 ticks later | did not move; after rejoining, still at home | landed 2,006 (1,783) |
| Alpha is sent to the Hub 21 ticks later | "Random teleport cancelled after changing worlds." | landed 1,596 (1,430) |

- **Every landing passed.** Each one had a solid, dry floor and air at the feet and head.
- **Bravo's search is unaffected.** Alpha's cancel, logout or dimension change never stopped or delayed Bravo's search.
- **Retries.** When Alpha's trip finished inside the 21 ticks, the case was repeated. Run 2 repeated the cancel and kick cases once each. The early landings were safe too, and a cancel after landing says "No random teleport pending."

### Across a server restart
In each counted attempt, Bravo requests rtp and a function stops the server 21 ticks later, while Bravo's search is still waiting.

| Attempt | At the stop | After the restart | Next rtp |
|---|---|---|---|
| Run 2, reruns 1-3 | search started, not finished | same spot, same dimension, did not move | landed 1,133, 775 and 1,515 blocks out, within 2-9 s |
| Run 1 | search started, not finished | did not move | landed 891 blocks out in 2.5 s |

- **No stale trip.** A search pending at shutdown is dropped. The player isn't moved when they rejoin, and the next request works as usual.
- **Attempts that didn't count.**
  - Run 2's first two attempts landed before the stop. The second is the hang below. Both predate `restart_attempts` and are in the client logs.
  - One attempt, kept in `restart_attempts`, was refused with "cooling down: 4 seconds remaining". It came after the server had been ended mid-shutdown, which rolled the world clock back to the last autosave. The cooldown check already ignores a clock that went backwards, so this is a QA artefact, not a bug.

### Inside claimed land
FTB Chunks' `no_wilderness` was turned on for the Wilds only, so a player may only build, and rtp may only land, in claimed columns where they have access. Alpha then claimed:
- a 25-chunk square around Bravo's spot;
- two 4,225-chunk squares 1,150 blocks east and west. Every column in them is 638-1,739 blocks out, inside rtp's 256-2,048 ring.

| Who | Result |
|---|---|
| Bravo, before any claims | "No safe random destination found" after 25.6 s (23.6 s), did not move |
| Bravo, standing in Alpha's claim, no access | "No safe random destination found" after 29.7 s (23.6 s), did not move |
| Alpha, the owner | landed 1,615 blocks out in 12.6 s (1,131 in 1.0 s), in a chunk owned by QA_Alpha |
| Bravo, after joining Alpha's party | landed 1,078 blocks out in 7.1 s (1,709 in 12 s), in a chunk owned by the party, McBotty_Pair |

rtp never landed anyone where they couldn't build. A player without access got the "no safe destination" message, not a trip into someone else's land. Claim owners come from `ftbchunks info` at the landing spot, through RCON. The minimap doesn't draw claims, so the frames show only the landings.

## #387: Hub exhibits
`hub-receivers.webp`

The rig is the Hub's nine-panel Skyfire exhibit, reading Kindled at 9 kW, 9/9 panels. Its copy, cloned 100 blocks east (outside the Hub), reads the same. Alpha owns both receivers while standing in its Wilds home, another dimension. Bravo waits 30 s on the receiver's floor, 2.9 blocks from it.

| Rig | Bravo is | Alpha signs solar_kindled | Bravo signs solar_kindled |
|---|---|---|---|
| Hub receiver | a bystander | no | no |
| Copy outside the Hub | a bystander | **yes**, with "Skyfire focused" in chat | no |
| Hub receiver | Alpha's teammate | already had it | no |
| Copy outside the Hub | Alpha's teammate | already had it | **yes**, with "Skyfire focused" in chat |
| Both leave and join again | | kept | kept |

- **The Hub exhibit never gives credit.** Not to its owner, a bystander or a teammate.
- **The copy follows the normal rules.** Its owner gets credit from another dimension. A teammate within 24 blocks gets credit. A bystander who isn't on the team gets nothing.
- **Run 1 agrees.** The only difference: there the copy kept the Hub receiver's owner, so Alpha's credit came when the copy was made. The scenario now clones before setting an owner.

## Finding: a server that never finished stopping
Once, in run 2, `stop` hung.
- **When.** At the second restart attempt, the stop came about half a second after Bravo landed 2,000 blocks out in freshly generated terrain.
- **How.** The server logged "Saving worlds" and then spun for good. Its Server thread used one core in vanilla chunk unloading: `MinecraftServer.stopServer` → `ChunkMap.processUnloads` → `ChunkMap.scheduleUnload` rescheduling itself. Thread dumps showed no Coppermine, FTB or JourneyMap frame. The world workers were idle.
- **The leftover player.** QA_Alpha's client got "Server closed", but the server still listed Alpha. Kicking Alpha through RCON removed the player, and the loop went on, so the leftover player wasn't the cause.
- **The end.** The process was ended after 15 minutes.

`shutdown-hang.txt` has the log lines, both clients' last chat and the Server thread's frames.

It didn't recur:
- The attempt before it also landed about half a second before its stop, and that stop was clean.
- The scenario stopped run 2's server seven other times, all cleanly, three of them with a search pending. Run 1's stops were clean too.

So this looks like a rare race in vanilla shutdown when chunks around a just-teleported player are still settling. It's not tied to rtp's own search, but rtp is the easiest way to land a player in fresh terrain right before a stop. `two_players.py` now waits three minutes after a stop. Then it records who the server still lists and a thread dump, and ends the server process (found by holding both of the folder's loopback ports), so a run carries on.

## Files
- `report.json`: run 2, every step's chat per player, RCON replies, positions, landings and verdicts; `restart_attempts` lists every restart attempt.
- `report-run1.json`: run 1. Its `claims_teammate` row comes from a rerun after the party join was fixed to use the party's short ID.
- `server-commands.jsonl`: run 2's RCON commands and replies. The RCON password is never logged.
- `rtp-pairs.webp`, `rtp-restart.webp`, `rtp-claims.webp`, `hub-receivers.webp`: frames from the players' own clients, labelled.
- `shutdown-hang.txt`: the hang above.
