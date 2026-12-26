# Two players at a remote forge and three ruin caches

Astra · Steward · [Coordination with Deep Cloud](https://github.com/zekenaulty/Coppermine/issues/414#issuecomment-8085374188) · [Earlier single-player checks](../priority-repairs-414/README.md)

## Setup

Two live McBotty clients, StewardOne (A) and StewardTwo (B), joined an isolated loopback dedicated server with distinct offline profiles. Both were non-operator Survival players. The world was a fresh Hub start, seed 672941, Normal industry, Minecraft Peaceful, Minecraft 1.21.1, NeoForge 21.1.268, Java 21. Each client used its own game directory and virtual display at 1280×720, scale 2. Commands supplied equipment, loaded the room fixtures, positioned actors and measured state. Players used controls through the clients, including the FTB commands, clicks on blocks and inventory transfers.

| Runtime | Source | Frozen jar SHA-256 |
|---|---|---|
| Both clients throughout, first server | [80065057](https://github.com/zekenaulty/Coppermine/tree/800650573712bb8b1d6c434c6e4f4bb85b3e8eb2) | `3bb56429d735ae45dfd1b6debd97d7f6d13364b6202e4cc70e87de9214010d9e` |
| Server after saving Tide Pump | [865df02b](https://github.com/zekenaulty/Coppermine/tree/865df02bb5f76bcd56f1dd344579f3a8e42792a4) | `039661e90838ac4225fecb67787915f454b62c117ec1b4436a73364d8b743b60` |

On the first parallel launch, both processes picked up the same name. We caught this before joining, launched the second separately and verified both player identities in the clients and on the server. We repeated the join after initial loading timed out. [Deep Cloud's #623](https://github.com/zekenaulty/Coppermine/pull/623) subsequently isolated client arguments. See the [identity check](../../../.agents/learning/records/mcbotty-client-identity.json) when using an older build.

## Companion claim change

**Pass.** A placed the companion, fitted a Copper Omni-Tool, then used a second tool while crouching on the companion and on the Cobbleforge at (90,181,88) in Sky. A left for Stone. B stayed in Sky at (87.5,181,90.5) on a different FTB team. Both pads had their construction force-loads removed before testing. B kept the worksite ticking. The matching chunk in Stone was unclaimed.

| Game tick | What happened | Link | Cuts |
|---:|---|---|---:|
| 10407 → 10570 | A in Stone, worker and B in Sky | active | 6 → 11 |
| 10578 | Freeze, sample, B runs `/ftbchunks claim` and [checks the owner](claimed-two-2.png), sample again, resume | active at freeze | 11 |
| 10721 → 11109 | [The same worker follows A](released-one-1.png) into Stone | cleared | 11 |
| 11494 → 12275 | B unclaims, A returns, B loads Stone | still clear | 11 |
| 12959 | A [links the worker again](relinked-1.png) | active | 15 |
| 13280 → 13715 | A away, B claims again without freezing, then unclaims | cleared | 21 |

[Measurements](forge.json) use the forge's forging and honing counters. Both agreed with stored cobblestone, Mining practice and tool Mining XP. B's claim reported one chunk, Sky (5,5), owned by StewardTwo and zero force-loaded. Across the first denial, 531 ticks under claim, unclaim and return, the entire workshop including tool wear was identical. We compared the complete workshop data before hashing it. Worker identity, bond, ticket state, operator, both players' inventories, Mining marks and player XP also held steady.

When A returned to Sky, the previous location in Stone had unloaded. We checked that location with `execute if loaded`. B went to Stone and the same worker followed A back to Sky. This matches [the loaded companion rule](../../companion.md). A packed it after the second test with 21 cobblestone and 3 andesite. An unpaid held stroke and wilderness settings have separate [regression coverage](../../../coppermine/src/testmod/java/dev/zythis/coppermine/CompanionWorkGameTests.java).

## Dungeon loot

The world has a single seal at each site. With the pack's Lootr settings (`team_loot = false`, `randomise_seed = true`), the same physical barrel offers each player their own roll. The decisive test is what happens to the second view while someone empties the first. Different item rolls alone would not establish independence.

### How to repeat the survey checks

1. Place the [three shipped templates](../priority-repairs-414/README.md#e1--peaceful-ruin-access) unrotated at (0,Y,0) in loaded Sky chunks. Try the bars with a compass before solving. Check that they hold. Use both Pump levers, the Archive buttons in order 16 → 13 → 19, or the Foundry lever from its west side.
2. Check the lit lamp. Use a compass on the solved bars, verify the powered outlet and exposed seal, then use the seal separately. Confirm the block at (35,Y+3,14) became a Lootr barrel.
3. Stand side by side at X 31.5, Y+3, Z 14.9 and 14.1, facing east at pitch 15.64°. Open both menus and record the first 27 slots of each. Compare each roll against [the survey table](../../../coppermine/src/main/resources/data/coppermine/loot_table/chests/survey_vault.json).
4. Shift-click every occupied slot for the lead player. After **each** transfer compare the server inventory delta (`clear <player> <item> 0` only counts) to what left the barrel. Compare the other client's entire open slot map to the initial one. Take one stack from the second share, close both menus and reopen them. Check that each player sees exactly their own remaining slots.
5. After the restart for Tide Pump, or a further close and reopen for the other sites, collect the remaining items. Reopen both menus and verify both are empty. For each item, the player's starting count plus their original roll must equal their current count plus their remaining share at every checkpoint.

### Tide Pump · Y 200

A and B were on separate teams for the clear. Compare [A's nine occupied slots](pump-full-1.png) and [B's thirteen](pump-full-2.png) with [A empty](pump-one-empty-1.png) and [B unchanged](pump-one-empty-2.png). B then [took one copper sheet](pump-partial-2.png). They formed one party through the two clients and disconnected. After saving and stopping, the single Lootr record held two personal inventories. Both matched the earlier views slot for slot. The saved player files agreed with the live counts.

Restart the same world with the candidate server. Both original clients reconnected on the same party with the same identities, counts and field notes. [A was still empty](pump-rejoined-1.png) and [B retained all twelve remaining slots](pump-rejoined-2.png). Taking the remainder yielded exactly the two original rolls.

### Relay Archive · Y 220

Both players belonged to the same party before entering. B opened and emptied the cache first. Both players started with ten occupied slots. Compare [A](archive-full-1.png) and [B](archive-full-2.png) to [A still full](archive-one-empty-1.png) and [B empty](archive-one-empty-2.png). A took a stack of three iron ingots, leaving nine occupied slots. Reopening preserved the exact contents.

### Lost Foundry · Y 240

B remained at the old forge pad, outside the encounter, until A had released the seal. B then joined A at the barrel. [A's ten slots](foundry-full-1.png) and [B's eleven](foundry-full-2.png) were independent. When [A had taken everything](foundry-one-empty-1.png), [B still had eleven slots](foundry-one-empty-2.png). B took one copper sheet before the reopen. A received the only Foundry conquest message.

Each player had two entries, two solved mechanisms and two conquests going in. All three counters reached three for A and stayed at two for B. The late arrival could loot without retroactive field notes.

### Conquest notice

**Confirmed and repaired.** Before anyone opened the seal, the [original message at Tide Pump](pump-notice-2.png) told both players to claim “shared contents”. The barrel was shared but the contents were personal. Both clients received [the new instruction at Relay Archive](archive-notice-2.png) once, “Open the cache to collect your loot.” [SurveyVault.release](../../../coppermine/src/main/java/dev/zythis/coppermine/SurveyVault.java) explains who gets a share when the actual container is known. No award, team, claim or balance rule changed.

The [regression](../../../coppermine/src/testmod/java/dev/zythis/coppermine/DungeonProgressGameTests.java) sends three conquest callbacks apiece to two witnesses. Each must receive one accurate instruction without items or XP. The live checks separately exercise Lootr's menus and storage.

### Cinder Exchange · Y 260

Check the separate [strongroom table](../../../coppermine/src/main/resources/data/coppermine/loot_table/chests/cinder_hoard.json) with both players on the same party. Neither held a horn. Place the unrotated `cinder_exchange` template at (0,260,0). A crouch-used Madam Tallow with an empty hand. Showing a compass before the floor lever left the bars closed. A raised the lever at (11,262,8) and [showed her the compass again](contract-1.png). The bars opened. A used the seal at (35,263,14) and both opened the resulting barrel.

Both views had a complete roll, including one goat horn apiece. We took only the trophies. After [A took the horn](cinder-first-1.png), [B's remained in the barrel](cinder-first-2.png). After both took theirs and reopened, [A](cinder-final-1.png) and [B](cinder-final-2.png) retained every other slot unchanged. Each held exactly one **The Auctioneer’s Last Call** with lore “Three lots sold. One crew standing.” and instrument `minecraft:yearn_goat_horn`.

## Evidence and limits

[Slot maps and saved totals](loot.json) give both initial rolls, occupied slots, checkpoint ticks, survey items held and the two shutdown checks. Keys in a slot map are zero-based container indices. A checkpoint names the identical full, partial or empty map. `rejoined` is the first reopening after restart at the Pump and the second reopening in the running world elsewhere. Field note counts are ordered as entries, mechanisms understood and conquests. Each player’s starting inventory carries over between rooms. Screenshots are original client frames.

After the final clean stop, the world ledger contained a solved, won, effects-applied and claimed entry at each seal. There was one Lootr record per site, each with two actual openers and two 27-slot inventories. All six survey inventories were empty. The two Cinder shares had 18 and 26 occupied slots respectively, identical to the final screens. Both player files agreed with the survey totals and trophy components. Each player witnessed Cinder Exchange. Final journal totals were 4/4/4 for A and 3/3/3 for B.

This covers authored templates on Peaceful in the standard pack. Natural placement, hostile combat, a third visitor, Bellfoundry's separate trophy, team quest rewards and the optional shared fallback without Lootr were outside this run. The server and two clients ran on the same host. Login retries and server backlog warnings occurred. The timing is unsuitable for measuring latency or throughput.
