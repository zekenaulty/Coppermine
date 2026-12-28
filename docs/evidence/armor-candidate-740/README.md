# Armor after the shared investment limit

[#740](https://github.com/zekenaulty/Coppermine/issues/740) · first implementation [#764 at aec15cf1](https://github.com/zekenaulty/Coppermine/commit/aec15cf17af48ec82f23392a6a6c5c346f35622b) only. Twelve new visits compared with the [earlier twelve](../armor-arena-740/). The earlier and new material curves agree on matched first hits. **No balance adjustment recommended from these trials.** The additional purchases on this route buy a much longer service life and better enchantability. Existing caps already bind both protection bonuses. The two clean saturated visits ended in wave 5. There is no guaranteed defeat wave.

| Candidate starts | Rank / core | Loose items for suit | Armor / toughness | Capacity per piece, head to feet | First HP lost | Clean visits and defeat wave | Wear per piece at defeat |
| --- | --- | ---: | ---: | --- | ---: | --- | --- |
| Fresh | 0 / copper | 0 | 12 / 0 | 220, 320, 300, 260 | 1.74 | 3 in wave 3 | 16, 16, 16 |
| Copper 4 | 0 / copper | 32 | 12.5904 / 0 | 291, 391, 371, 331 | 1.74 | 3 in wave 3 | 15, 15, 16 |
| Mixed 32 | 12 / netherite | 240 | 20 / 8 | 1199, 1299, 1279, 1239 | 0.69 | 1 in wave 4 | 33 |
| Saturated 227 | 12 / netherite | 4932 | 20 / 8 | 2674, 2774, 2754, 2714 | 0.69 | 2 in wave 5 | 35, 33 |

Each level counts per piece. These are item quantities, not market values. Compared with Mixed 32, another 4,692 loose items for the suit bought **1,475 additional maximum durability per piece** on this route. Calculated enchantability went from 42 to 105, with no enchantments actually applied. Other routes or enchanted, fitted builds can have different outcomes. The first contact was an unobstructed three-damage zombie hit with no damage cooldown. The fresh and early copper sets have the same floored armor. Mixed 32 and saturated both resist the same first hit. Later enemy mix, pursuit, timing, healing and cooldown differ even with matching seeds and combat policy. The earlier Mixed 32 visits ended in wave 4, and one earlier Mixed 10 already reached wave 5. None came close to using all the available durability. These visits cannot assign any difference in survival to the later investments. They do not establish the remembered player's loadout.

## Nine accepted, three excluded

[Comparison table](compare.csv) · [stopped effect checks](receipts/stopped.jsonl) · [runtime and space](costs.csv). The strict control rejects all three Hunger observations. They are preserved for the [separate arena investigation](https://github.com/zekenaulty/Coppermine/issues/740#issuecomment-8144474526). No encounter was retried to replace a failed control.

* [u32](receipts/u32/events.rows#L162-L164) recorded a lethal wave 5 husk hit and a same-tick Overworld return with Hunger I. The stopped player record retained Hunger I with 67 ticks left. This is a server observation, without a reconnect claim.
* [u227](receipts/u227/events.rows#L157-L163) recorded Hunger during combat after a nonlethal wave 5 husk. The subsequent lethal zombie hit returned without an effect. [v32](receipts/v32/events.rows) also recorded in-combat Hunger. Neither save retained an effect.
* The [clean mixed control](receipts/w32/events.rows) and both clean saturated visits [v227](receipts/v227/events.rows) and [w227](receipts/w227/events.rows) provide the high-end comparison. Each of the twelve saves passed item, payment, custody and shutdown checks, independently of combat eligibility. The server profiles used 434,452 KiB combined. Total measured intervals were 1,828 seconds, including 863 from profile creation to staging and 102 from the end of combat input through stopped verification. All twelve servers and the one private QA client exited cleanly. The three loopback listeners and private display were gone at cleanup.

## Method and limits

* The twelve visits are independent. Each used a fresh flat world, seed 740801, Normal difficulty, one offline QA player and the same locked mods. Ports were loopback only. The separate client stayed open for the sequence. Auto-supplied equipment was disabled. The observer clears the starter inventory before staging. No played world, original owner inventory or production server was accessed.
* A disposable observer supplied a plain netherite sword and the four unfitted, unenchanted pieces. No starting effects, absorption, shield or purchased perks. All use the same automated movement and attack script and actual arena waves. Setup grants protection practice and calls the game plans directly. Prices are loose-item equivalents, excluding the 24 copper recipe. They measure what the purchases cost, without claiming the actor mined or paid those resources. Equipment wear, damage, healing, level changes and defeats occurred in play.
* The [previous observations](../armor-arena-740/) use [3bfac62f](https://github.com/zekenaulty/Coppermine/commit/3bfac62f2a940fc0c6dfabff18a351d97ab9fac3). Intervening #754 and #758 changed bench handling. Entry gear, combat code, difficulty, inputs, seed and starting conditions can be checked independently. This comparison does not isolate every intervening commit. Candidate [aec15cf1](https://github.com/zekenaulty/Coppermine/commit/aec15cf17af48ec82f23392a6a6c5c346f35622b) is the original #764 head. Later quote corrections are outside these observations. The production arena and original verifier are unchanged.
* Controls use zero payments, four copper payments or the same mixed 32 payments as before. The saturation route starts with Mixed 32. Each pass offers one fully funded step per material in ascending item ID order. Revisit earlier refusals because a later contribution can change rounding. Stop on the first whole pass of 14 free refusals. The test does not assume every buying order ends at the same totals. The observer asserts the independent pass counts, individual cost, per-piece spend, identity, protection and enchantability during fixture creation. Enchantability 105 is a setup assertion, separate from the receipt's flag for actual enchantments.
* [route.py](route.py) models this specific saturated route at the default price and decay. The price of n payments of one metal is `n + floor(n² / 4)`. At the start of the additional investment stage both armor and toughness bonuses already reach the piece caps. Further gains are from rounded sums of material durability or enchantability. The last pass buys nothing. Ordered per-material counts in the four stage records and all stopped pieces must match the calculation.
* The offline checker uses the [original verifier](../armor-arena-740/verify_arena.py) with a separate 227-step fixture reader. For clean visits it checks the roster, input cadence, scaled incoming damage, cooldown-adjusted hits, first contact, Pre/Post values, HP ledger, per-piece wear and rank, lethal event before restoration, recovery and stopped save. A visit failing the original no-effect rule stays excluded. The audit checks the starting loadout, terminal equipment and stopped save separately even for excluded visits. It never removes an effect from a stream to make it pass.
* Shutdown requires an observed arena return and no pending overflow. The player disconnects and the observer saves and stops its own server. The stopped reader checks the world lock, original four item identities, all paid positions against the new credited intervals, sword wear, overworld and no remaining force-load tickets. A separate locked read records only active effect IDs, levels, remaining ticks and food/health. No profile, UUID, credentials, client logs or raw save is part of the evidence.
* Before u0 entry, the initial attribute query had a misspelled local variable. It stopped before issuing that query. After verifying the single stage and no arena entry I reran only the read checks, which confirmed the expected values. No setup or fight was replayed.

## Check the receipts without launching Minecraft

Run in this directory inside a Git worktree with both pinned commits available. Python 3.10+ and Git suffice.

```sh
python3 -B route.py
python3 -B audit.py
python3 -B compare.py
python3 -B test_candidate.py
python3 -B candidate_verify.py receipts v227
```

The strict command on `u32` and `u227` should fail with `perk or effect`. Use the audit for the full list, including every rejection. [compare.csv](compare.csv) includes the prior twelve controls and the new twelve attempts. Each HP sequence ends at defeat before restoration. [costs.csv](costs.csv) records whole seconds and allocated server KiB from the original export. These timings include world creation, connection, qualifying the actor, gameplay and stopping the server. Client start affects the first observation.

## Reproduce with authorized disposable QA only

Use the [prior instructions](../armor-arena-740/README.md) for pinned offline dependencies, isolated display, McBotty, the operator's EULA material, normal play, stop and cleanup. Start with a fresh private archive of `aec15cf17af48ec82f23392a6a6c5c346f35622b`. Use the same isolated client and loopback ports only if free (25760, 25761, 38760). Before any build, from the evidence worktree set `work` to that fresh export's absolute path and run

```sh
evidence="$PWD/docs/evidence/armor-candidate-740"
python3 -B "$evidence/stage.py" "$work"
```

This replaces the previous manual copy step. It installs only the private observer and control scripts in the export. The client combat driver is byte-identical. Compile the private jar in that export, measure its actual digest and use that same jar on both sides. No publishing. Recorded SHA-256 values follow.

| File | SHA-256 |
| --- | --- |
| Private jar | `e6c2f751362021322c3eebb4bacf874bde1bd6d8d90e9019ee613ae8e60e4825` |
| Arena740.java | `823d58299cb7b5c2c8e6c4f7f4f3b7f8a392319ef80c5af6b2f34b8dc4e35e57` |
| arena_fight.py | `cafbba6f168d069a3bbc376ceb6a5366a1223839cf388b61990fae732018109f` |
| Server config | `838f987d5100f287f5a2f7f3fe1a78ad82defca9f3d9fd1405530ed67028c79d` |
| Isolated input bridge | `fe8f3b3a0a7a829c2b8c157d8f44b192c27be51660317b68f19770364e34aa6a` |

Use order `u0 u32 u227 u4 v227 v4 v0 v32 w4 w227 w32 w0`. The numeric suffix is the actual payment count per piece. In the previous attribute preflight, add `227:20` to the expected armor table and require toughness 8 for 32 and 227. Both early controls have zero toughness. Run identical combat, close and stopped checks. Copy only the three named receipt files per case including `events.rows` as in the prior instructions. Never include the sibling private directory. After all servers have exited and before disposal, from the private export run

```sh
python3 -B "$evidence/read_effects.py" u0 u32 u227 u4 v227 v4 v0 v32 w4 w227 w32 w0 > receipts/stopped.jsonl
python3 -B costs.py > costs.csv
python3 -B "$evidence/audit.py" "$PWD/receipts"
```

Preserve any new failure as observed. A new roster or effect requires separate review. Check all process exits and listeners before retiring only the marked private exports.
