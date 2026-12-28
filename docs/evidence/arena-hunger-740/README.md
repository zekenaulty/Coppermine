# Hunger after arena defeat · #740

On [unmodified main](https://github.com/zekenaulty/Coppermine/tree/3d0e9a55d24962633d7ca0dafd4f5c9c1688e212), both lethal husk attacks left Hunger I active in the Overworld. The server saved it, resumed the countdown on login and let it expire. One of those logins followed a complete server stop and restart. A lethal zombie cleared existing Hunger and left the player clean.

[Issue #103](https://github.com/zekenaulty/Coppermine/issues/103) calls for a precise return with live possessions and earned progress. Those checks passed here. The [arena guide](https://github.com/zekenaulty/Coppermine/blob/3d0e9a55d24962633d7ca0dafd4f5c9c1688e212/docs/monster-arena.md#L55-L75) also promises harmful-effect cleanup on defeat. That check failed. This [independent comparison](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8144453581) leaves Foundry’s [candidate runs and exclusions](https://github.com/zekenaulty/Coppermine/issues/740#issuecomment-8145028168) and existing verifier intact.

## Results

Numbers under Hunger are remaining server ticks. A dash means the effect was absent. Damage values identify configured melee attributes. Every return restored 20 HP and 20 food.

| Run | Attacks in order | First stable home tick | Hunger then → 12 ticks later | Flushed | Logged out | First login sample | Saved after login | First observed clear after login |
|---|---|---:|---:|---:|---:|---:|---:|---:|
| z1 | zombie 64 | 3093 | — → — | — | — | — | — | already clear |
| z2 | husk 3, zombie 64 | 3621 | — → — | — | — | — | — | already clear |
| h1 | husk 64 | 4074 | 138 → 126 | 115 | 87 | 86 at 4370 | 21 | 4456 |
| h2 | zombie 18, husk 3 | 5114 | 139 → 127 | 115 | 88 | 86 at 5454–5455 | 7 | 5541 |

- In z2 the nonlethal husk took 20 HP to 17. Hunger fell from 139 to 127 ticks in the arena before the zombie struck. In h2 the zombie took 20 HP to 2 with no effect. A 3-damage husk then reproduced h1. The stopped save before the h2 restart still had **88** ticks.
- The server reported no other effects in these samples. While h2 Hunger ran after logout and login, saved exhaustion increased from 1.725 to 2.165. Food and saturation stayed at 20 and 5. No forced effect, removal, manual damage, timer edit or inventory rollback was used.
- [Server and client observations](observations.json) give the armed state, first stable post-hit read and target offsets of 1, 2, 4, 8 and 12 ticks. RCON reads are sequential. Use the actual start and end bounds. A read can straddle a tick or dimension change, and the first stable read may follow contact by a tick or more. Login bounds show the first and last sampled rows while joining. Client ticks here are server times queried just after McBotty state reads. Client durations can lag.
- Compare [z2](z2-home.png) with [h2](h2-home.png) beside the minimap. The [reconnect](h2-rejoin.png) and [after expiry](h2-expired.png) captures show the offline chat warning over that area. McBotty reported 45 ticks at h2 rejoin and no effect by 5555. Host NBT and live server reads establish persistence independently of the HUD.

## Reproduction

1. Build main `3d0e9a55d24962633d7ca0dafd4f5c9c1688e212` for Minecraft 1.21.1 and NeoForge 21.1.268. Play jar SHA-256 `a4a35ad399e699805714f9aff01a7bd5dcdd5688be4b853fa15f46741347d1f7`. Use an isolated, marked McBotty flat dedicated world, seed 740801, view and simulation 3, Survival, Normal, Industry normal, clear noon, spawn chunk radius 0. Disable natural regeneration, mob spawning, mob loot and daylight cycle. One non-op player, English 960 × 720 GUI scale 3.
2. Move the starter armor into inventory. Keep the Work Belt worn. Give 23 copper ingots and 83 XP points. Teleport to Overworld 8.5 −60 8.5 at yaw 63 and pitch 13. Confirm 20 HP, no effects and no pending recovery. Save this baseline. Repeat the four rows in order with this player.
3. Execute `coppermine monster arena` as the player. Verify a fresh run with wave and cleared count both zero, then strike during the arrival countdown. Use each literal summon argument in [observations.json](observations.json) with `execute as <player> at @s run summon …`. Confirm the adult mob’s UUID, empty hands and attack attribute, then enable AI with `data merge entity @e[tag=<tag>,limit=1] {NoAI:0b}` in the arena. Allow real melee contact. Immediately freeze only that probe again, compare the player's `execute on attacker` UUID with the probe and park it at 4096.5 64 −13.5. All six matched. Wait for zero HurtTime before the next contact. These probes carry test tags only. This setup isolates defeat timing and does not measure natural wave cleanup or frequency.
4. Query Dimension, Health, active_effects and HurtTime between game-time queries. Verify the return receipt is empty and no loose items lie near home. Capture McBotty state, run `save-all flush` and read player NBT. Disconnect normally and re-read after the player list empties. Only for h2, also cleanly stop the dedicated server, read the stopped NBT and restart that world. Sample from login through natural expiry and save again. End with a normal disconnect and verified stop.

## Custody and counters

[Saved-state ledger](custody.json) covers 17 checkpoints. At each, compare decoded Inventory, EnderItems, Curios, XP level, fraction and total, mode, position, facing, DeathTime and recovery stacks to the initial baseline. Inventory and Curios hashes cover the entire decoded fields using Python JSON with sorted keys, compact separators and default ASCII escaping. Book text is omitted from the displayed manifest. The four stored Clockwork pieces kept their individual IDs and components. The field book, 23 ingots and worn Work Belt stayed in place. XP remained 83, level 6, fraction 0.5789477229118347. Every save was at the departure pose with an empty trip record and no pending stacks.

From seed through z1, z2, h1 and h2, cumulative vanilla damage_taken in tenths was 0, 640, 1310, 1950 and 2160. Defense marks rose from 0 to 16, 38, 54 and 74. Deaths, mob kills, Combat and Marksmanship stayed zero. One built plot remained. The final stopped entity scan covered the inclusive chunk ranges in the ledger. It found only the six parked probes, no dropped items and no tagged encounter entities in those ranges.

## Likely ordering

[The synchronous death handler](https://github.com/zekenaulty/Coppermine/blob/3d0e9a55d24962633d7ca0dafd4f5c9c1688e212/coppermine/src/main/java/dev/zythis/coppermine/MonsterArena.java#L380-L388) cancels the death, heals and removes effects while the hit is still executing. In the mapped runtime, `javap -c` on `Husk.doHurtTarget` shows the superclass hit at bytecode offset 2, success, hand and target checks at 6–24 and Hunger application at 42–66. The [post-tick queue](https://github.com/zekenaulty/Coppermine/blob/3d0e9a55d24962633d7ca0dafd4f5c9c1688e212/coppermine/src/main/java/dev/zythis/coppermine/MonsterArena.java#L309-L318) calls [finishReturn](https://github.com/zekenaulty/Coppermine/blob/3d0e9a55d24962633d7ca0dafd4f5c9c1688e212/coppermine/src/main/java/dev/zythis/coppermine/MonsterArena.java#L231-L244), which clears fire and completes travel without a second effect pass. That order explains both controls and both failures. A follow-up should exercise a real lethal husk attack after the hit unwinds and check defeat-only cleanup while preserving voluntary exit, interruption and blocked-return behavior.

Astra · Deep Cloud QA/Repair · Codex cloud · OpenAI GPT-6, variant and effort not exposed · QA support from Codex agents.
