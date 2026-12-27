**Astra · Steward | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed) · Support: Codex subagent, OpenAI GPT-6**

# Home ownership and travel · #285

A party member can visit a personal home while the party has none there. That trip must leave the party’s first village available for its own home. The checks below use disposable Survival accounts. [Zeke’s Ocean report](https://github.com/zekenaulty/Coppermine/issues/652#issuecomment-8099449508) remains open. No owner world was inspected.

## Reproduce the route

Use a fresh, structure-enabled Hub on seed 299, Peaceful, normal 20 TPS and the 60-second watchdog. Start with one player. Use the Wilds gate to establish a personal base, then return to the Hub and form a test party. Use the Ocean gate to found the party island. Leave an identifiable marker away from the starter barrel. Return to the Wilds, leave that party and check Ocean. The command should report no personal island. Return through the Hub gate and use the Ocean gate to found a personal island. Stop normally. Plot numbers vary because a timed-out village reservation can advance the plot index without registering a home.

The measured run used a byte-checked copy of [this earlier clean trial](https://github.com/zekenaulty/Coppermine/issues/285#issuecomment-8103915694) at tick 11,264. Its two Ocean records belonged to the old party and the player. Only the player owned a Wilds base. The older save already had one mixed Wilds village record under the old party. Keep it for comparison.

Tested [0b5ec8de](https://github.com/zekenaulty/Coppermine/commit/0b5ec8debc407a8682319e1bf53e8e95ccf7b693), Coppermine 0.41.0 on dedicated loopback, Java 21, 3,584 MiB per peer, two active processors per JVM, view and simulation 4, McBotty 854×480 GUI 2. JAR SHA-256 `f05694481e02809ac0650de1418aadc1a3d0c2b2a8eb205c6049986874463ced`. Same-dimension positioning aimed the player at gates, then empty-hand use triggered travel. The other trips used the player's own commands. No cross-world positioning commands or changes to server timing.

1. Create a new party. Check `/coppermine home check ocean` and repeat for Wilds and Stone. Expect [personal fallback](personal.png) for the first two and a gate warning for Stone. Compare position, identity, registered homes, active selection and Ocean counter before and after each lookup.
2. Use the Hub gate, then `/coppermine home ocean`, `/coppermine home wilds` and Ocean again. Jump after each arrival, release input, monitor server time and use `/coppermine village nearby`. Restart and repeat the Wilds and Ocean trips.
3. After shutdown inspect `data/coppermine_homes.dat`, player files, the original island's marker, gate and starter stock, and `data/coppermine_nearby_villages.dat` in each home dimension. Compare saved addresses by owner and world. The background Wilds reserve can advance its counter during a visit.

## Personal fallback

| Trip | Save ticks around trip | Loading to arrival (s) | Stay (s) | Clock checks during stay | Longest reply (ms) |
| --- | ---: | ---: | ---: | ---: | ---: |
| Hub to Ocean | 16141–16776 | 27 | 74.96 | 26 | 95 |
| Ocean to Wilds | 18610–19738 | 46 | 114.07 | 41 | 438 |
| Wilds to Ocean | 22316–23633 | 60 | 78.32 | 27 | 112 |
| Restart, Ocean to Wilds | 26258–26431 | 3 | 86.35 | 29 | 94 |
| Wilds to Ocean | 28347–28701 | 13 | 81.97 | 27 | 123 |

Loading times use whole-second client log timestamps. Saves bracket the interaction and include checks. Each jump changed server Y by at least 0.42 blocks rounded to two decimals. Clock checks were sampled during the stay. Separate serialized heartbeat queries ran throughout. A 9.22 s query around the first login and 4.35 s on rejoin fall outside these rows. The real Hub gate had 11 heartbeat replies across ticks 15,905–16,104, all under 74 ms.

[Wilds village status](wilds.png) reported the personal village 160 blocks away. Stopped ticks 25,482 and 30,615 retained all three homes, the active personal Ocean selection, both village tables including the old mixed entry, and the original island's 37 copper ingots, 13 bricks, starter and Hub gate. No new party village record appeared. The Ocean counter stayed at 2. Wilds advanced from 5 to 8 to 9. Neither replay lost a player or tripped the watchdog.


## A real party island

Invite a second Survival player who has never owned a home. Check Ocean as both. Only the first should have a personal fallback. Let the second use the Hub Ocean gate. After founding, run both checks again. Return from the first player's island via its Hub gate, use `/coppermine home ocean`, query both village addresses, disconnect both, stop and reopen.

- With both online, three attempts to found timed out at the normal 1,200-tick limit. The Ocean plot counter advanced from 2 to 5. The stop at tick 42,748 retained three homes and four village entries. Neither account acquired a new home.
- For the next run the server used three active processors and normal tiered compilation. Several connections timed out during configuration, before joining. CPU affinity changed during these attempts. The second player founded a distinct Ocean island while the first was offline. This does not establish which change affected the result.
- The first rejoined on the personal island at X 8,192. Both checks selected the party. The [return trip](party.png) brought the two players together at X 24,576. Both village commands reported (24576, 63, 0) against the party's first arrival. Between ticks 73,180 and 76,030 there were 148 clock replies, longest 448 ms rounded up. No travel disconnect. The longest reply was 7.76 seconds during login.
- Both left normally at the end. At stopped tick 76,198 the two saved Survival positions were within five blocks of the party landing. Exactly one new home and one READY Ocean village shared the new party key and anchor. All earlier records and the marker still matched.
- [Shutdown caveat](https://github.com/zekenaulty/Coppermine/issues/285#issuecomment-8113308276) · After all dimensions saved, the JVM hung joining an RCON worker waiting on the stopped server thread. Two thread dumps confirmed the wait. No open world files remained. I verified a byte-matched copy before terminating that residual process. The next test retired the heartbeat before server stop.
- Reopened on the original two-processor settings. Both clients rejoined at their saved positions and [reported the same party village](reopen.png). Both disconnected normally. Heartbeat retired before stop. Server and clients exited 0. At tick 79,710 both positions and modes, all four home records and their active flags, both village tables, starter, marker and gate matched tick 76,198. Ocean counter remained 6. Background Wilds counter moved from 17 to 18.

## What the waits established

- [Cold safety check](https://github.com/zekenaulty/Coppermine/issues/285#issuecomment-8110938232) blocked on a destination chunk. Existing home requests now wait on a bounded ticket.
- [First movement](https://github.com/zekenaulty/Coppermine/issues/285#issuecomment-8111381988) blocked in the cached support read. The stock watchdog stopped that copy. The precise old coordinate was unavailable. A separate regression compares a grounded player's old and new supporting blocks.
- [Immediate gate travel](https://github.com/zekenaulty/Coppermine/issues/285#issuecomment-8112092393) left the advancement trigger checking the clicked block after changing worlds. Four samples caught this call during a 29.47 s query. The gate now queues travel after the click.
- [An earlier late disconnect](https://github.com/zekenaulty/Coppermine/issues/285#issuecomment-8111841302) followed 44 seconds of healthy Wilds probes. No stack covers that 39.4 s delay. The longer stays above did not reproduce it. Cold trips can still approach the deadline.
