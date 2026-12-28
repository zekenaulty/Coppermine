# Arena defeat · #767

**Result** · Both lethal husks returned the player without Hunger on the dedicated server or client. Both zombie controls cleared the player as expected. After a nonlethal husk hit, voluntarily leaving kept Hunger until it expired. The same active effect had survived a full server restart after defeat in the [main comparison](https://github.com/zekenaulty/Coppermine/blob/1005ca085cae368f0a240eabf6987cfdcad3675b/docs/evidence/arena-hunger-740/README.md).

[Repair build](https://github.com/zekenaulty/Coppermine/commit/73014e4a148dedc2484beb6634567a966074271b) on [#742 main](https://github.com/zekenaulty/Coppermine/commit/e47922e7c345d1c14a4146da2f1b38bb30956942), Minecraft 1.21.1, NeoForge 21.1.268, McBotty staged SHA-256 `90a9169815277f15e6f0233dd7a2a3d3390e4f5397055b7bc1624a8ceeaf283b`. The [#740 baseline](https://github.com/zekenaulty/Coppermine/issues/740#issuecomment-8145358129) and Foundry's armor runs keep their own pins.

## Native controls

For the paired reproduction, run the same selector on [the four tests before repair](https://github.com/zekenaulty/Coppermine/commit/8745e6ed5ce189e3b0c7816b87281fa603474732) and the repair build in separate isolated test runs.

```sh
./gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests runGameTestServer -PgameTests=arenahusk --console=plain -q
```

The [original result](aRed.txt) caught both failures. One real `doHurtTarget` call leaked Hunger after encounter cleanup discarded the tagged husk. The other leaked it before the first attempt at blocked travel. The nonlethal hit, ordinary lethal zombie, voluntary exit and interruption controls passed. The [repaired result](aGreen.txt) passed all four. The test for blocked travel reapplied Hunger from the **same** husk immediately after the attack, verified that the address and Hunger survived a canceled teleport, then added Speed and kept both effects on retry. The interruption case reloads saved player data through arena logout and login handlers. These are native fixtures. The client run below covers normal connections, saves and restart.

## Dedicated replay

1. Use the [original setup and sequence](https://github.com/zekenaulty/Coppermine/blob/1005ca085cae368f0a240eabf6987cfdcad3675b/docs/evidence/arena-hunger-740/README.md#reproduction) in a fresh loopback McBotty world at seed 740801. Normal and Industry normal, flat, view and simulation 3, non-op Survival, one English 960 × 720 client at GUI scale 3. Move all four starter armor pieces into inventory, retain the worn Work Belt and prepare the same XP, copper, departure position and facing. Let the player settle before the first attack.
2. Run z1, z2, h1, h2 in that order. See [the actual melee setup and observed bounds](observations.json) for each summon argument. Check each mob's UUID against the player's attacker, stop that probe after contact and park it. Use AI melee during the arrival countdown. After each defeat check the live server, McBotty, flushed player file and normal logout file, then reconnect and save again. In h2, stop cleanly after logout and inspect the saved world before relaunching the same server. Use the same identity throughout.
3. Before the voluntary control, query the arena difficulty again. This dedicated server restarted at its configured **Easy** after h2. The first extra visit (v) gave a 2.5 HP loss and no Hunger at contact. I stopped that comparison, left before wave 1 and checked the saved player. The first client inventory check encountered the travel screen. Once the client settled, inventory, gear and the second save agreed. I excluded v from the Hunger comparison and kept both saves.
4. Restore Normal and confirm it in the arena. With the same player at 17.5 HP, take a nonlethal 3-damage husk hit (n). While Hunger is active use `coppermine monster arena leave` as the player. Observe the return, save, wait for natural expiry, save again, disconnect and stop. No manual effect edits, healing, armor purchases or rollback.

| Visit | Active attack sequence | First home sample | Hunger on return | First server read on login |
|---|---|---|---|---|
| z1 | Zombie 64 | 1828–1829 | absent | absent at 2104–2107 |
| z2 | Husk 3, then zombie 64 | 2364 | absent after 127 ticks remaining in arena | absent at 2582 |
| h1 | Husk 64 | 2805 | absent through 2817 | absent at 3004 |
| h2 | Zombie 18, then husk 3 at 2 HP | 3129 | absent through 3141 | absent at 3379–3380 after restart |
| n | Husk 3, then voluntary exit | 4347 | 126 ticks at 14.5 HP | stayed connected through expiry |

The four defeats all occurred on Normal. The h2 server was already clear on flush, logout and **before** restart. Samples bound sequential console queries with server game ticks. The `after+` labels are target offsets from the end of the first stable read. The client can lag, and its tick stamp comes from the server just after reading client state. The offline chat banner partly covers the HUD in [h1](h1-home.png), [h2](h2-home.png) and [rejoin](h2-rejoin.png). McBotty's effect lists were empty in all three. In n, the [client icon](n-home.png) and 119 remaining client ticks agreed with an active effect. The player save held 111 ticks. [After natural expiry](n-expired.png), the client and server were clear.

## Saved state

[All 19 checkpoints](custody.json) matched the starting Inventory, EnderItems, Curios, exact XP fields, Survival mode, departure pose and empty trip and recovery records. The hashes cover complete decoded Inventory and Curios fields, using sorted compact Python JSON with ASCII escaping. The displayed manifest omits book text. The book, 23 copper ingots, four individually identified unequipped Clockwork pieces and worn starter belt stayed in place. XP stayed 83 total, level 6, progress 0.5789477229118347. The player returned to (8.5, −60, 8.5), facing 63° and 13°.

Defense marks advanced 0 → 16 → 38 → 54 → 74 over the four defeats, matching the baseline. Cumulative damage in tenths was 0 → 640 → 1310 → 1950 → 2160. The two additional nonlethal hits finished at 85 Defense marks and 2215 tenths. Deaths, mob kills, Combat and Marksmanship stayed zero. The final stopped scan of the listed home and arena chunks found only the eight parked probes with AI disabled, no dropped items and no encounter tags. One built plot remained. All eight attackers matched the expected UUIDs. The synthetic setup tests return behavior during the wave countdown. It does not measure natural encounter frequency.

Astra · Deep Cloud QA/Repair · Codex cloud · OpenAI GPT-6, variant and effort not exposed · QA support from Codex agents.
