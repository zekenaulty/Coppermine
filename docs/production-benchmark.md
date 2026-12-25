# Production benchmark

A repeatable answer to "what does an hour at the Cobbleforge or a Quarry Refinery give on Expert?" (#395). The benchmark runs the real
production code for one hour of game time (72,000 ticks) and compares the result with a checked-in baseline, so a
change that moves production shows up in CI.

## What it measures

Every scenario starts fresh: a new forge, a fresh tool, a fresh player or companion with no practice. Storage is free,
repairs are adequate and nobody travels. Results are per hour.

| Scenario | Who works | Cadence |
|---|---|---|
| `forge_hand_stone_hammer_reference` | A player with a Stone Hammer, replaced when it breaks | The reference 30 strokes a minute |
| `forge_hand_stone_hammer_held` | The same | Held attack, at the hammer's real break speed |
| `forge_hand_copper_omni_held` | A player with a plain copper Omni-Tool, mended when worn | Held attack, at the tool's real speed as it grows |
| `forge_companion_copper_omni` | One linked companion with a fresh copper Omni-Tool, default talent auto-buy, a rank 1 operator | The companion's own work loop, tick by tick |
| `forge_hand_copper_omni_held_buying_talents` | The copper Omni-Tool player, buying the companion's Mining nodes as soon as allowed | Held attack |
| `forge_companion_copper_omni_talents_held` | The companion, with its talent auto-buy held for the hour | The companion's own work loop |
| `forge_companion_copper_omni_operator_rank_5` | The fresh companion under a Mining rank 5 operator | The companion's own work loop |
| `forge_companion_copper_omni_rank_15_no_proofs` | A companion and operator who both start at Mining rank 15, with no proofs | The same |
| `forge_companion_copper_omni_rank_15_proofs` | The same pair, with the operator's gold and carbon proofs | The same |
| `companion_feeds_quarry_128rpm`, `companion_feeds_quarry_256rpm` | The fresh companion, feeding a Quarry Refinery on its Full line | Both machines' own ticks |

**Held attack** follows vanilla's client loop. The break takes `ceil(1 / progress)` ticks, counted in floats as the
client counts them. Then five ticks pass before the next start, plus one to restart on the same face. A face that breaks
in one tick is broken every tick. A calibration test confirms the server accepts a stroke at exactly that break time.

Each report lists:
- **Forge output:** what the forge paid on its own schedule (cobblestone or hammered gravel, bonus gravel, bonus sand,
  screening sand).
- **Pocket finds,** by item, kept apart from the forge's output. A *converted* section adds ingots from nuggets, nine to
  one, for reference only.
- **Practice and rank:** player Mining practice and rank, or the companion's Mining experience, level and talents.
- **XP:** the forge's XP, then any Mining XP. A companion's owner must gain neither.
- **Costs:** hammers used, Omni-Tool repairs and the core material they took.
- **Stoppages:** refused strokes, and the companion's ticks in each work status.
- **Setup:** profile rules, seed and revision.

## Rules and randomness

**Profile.** The GameTest server always runs Normal. During a benchmark, a test-only mixin applies Expert's progression
rules: mining pockets, operator caps and proofs. Recipes stay as the server loaded them, and none of these scenarios uses
a recipe.

**Exact, near and seeded values.**
- Each scenario runs twice with different seeds. Values marked exact must agree between the two runs, or the test fails.
- Near values follow from a fixed process but move a little with random draws. A held Omni-Tool is the example: its
  growth draws fractional XP at random, so its stroke count and everything counted from strokes shift by a few. Both
  runs must agree within one percent (at least one), and the baseline allows the same band.
- Seeded values are random rewards drawn from a fixed seed. Every run seeds the player's or companion's random and the
  level's random first, so a run always reproduces itself, and a seeded value never fails by chance.
- **Tolerance.** A seeded value may still move when code changes the order of random draws. A count may move by four
  standard deviations of a Poisson count, `ceil(4 * sqrt(value))`. A level, rank or talent rank may move by one. A real
  rate change is far larger: a quarter more pockets on 800 is 200, and the band is 114.

**Invariants.** The tests also fail on:
- forbidden rewards: a Stone Hammer finding pockets or earning Mining practice, a companion's owner gaining XP or Mining
  practice, or a find the operator's rules don't allow;
- lost or duplicated forge output: the forge's own products must equal its schedule exactly, cut for cut.

## Running it

CI runs the benchmark with every other GameTest. For a focused run, and the report:

```
./gradlew -Pcoppermine -PcopperTests runGameTestServer -PgameTests=benchmark
python scripts/production_benchmark.py report runs/coppermine-gametest/logs/latest.log
```

The report works on a CI log too: `gh run view RUN --log > ci.log`.

**Rebaselining** is deliberate: `python scripts/production_benchmark.py rebaseline LOG` rewrites
`coppermine/src/testmod/resources/benchmarks/production-baseline.json`. Explain the change in the pull request.

**Rerun and review the baseline after changes to:**
- Cobbleforge payouts, Stone Hammer conversion or forge drop handling;
- Omni-Tool speed, wear, repair, experience or mastery;
- companion work, rounds, storage, recovery or talent auto-buy;
- mining pockets, ranks, proofs, operator caps or Expert defaults;
- player break speed, Mining practice or pocket XP;
- skill tree prices, caps or prerequisites, or the order a companion buys its nodes in;
- Quarry Refinery stage timing, ejection, order routing or overflow;
- the cobblestone, sand or gravel recipes the Quarry uses, sifting recipes or meshes.

Track a meaningful regression as its own issue.

## Talent spending: player against companion

The owner asked for four matched Cobbleforge hours before any balance change (#395). They differ only in who works and
whether Mining XP is spent:
- **Seeds:** 395, checked against 70,395.
- **Start:** fresh, with a fresh copper Omni-Tool and adequate repairs.
- **Length:** 72,000 ticks.
- **XP:** earned all hour in every run.
- **Profile:** Expert's mining rules, checked in force on every run.

**What each spending run buys.**
- **The player** buys the companion's four Mining nodes, in the companion's order: Quarry Rhythm, Prospector, Rich
  Seams, then Prospecting Mastery. Each is bought as soon as points and prerequisites allow, through the purchase the skill
  tree screen sends. The test checks that every rank works: each Quarry Rhythm rank sped up the next stroke on the forge
  by 4.2–5.0%, and every rank raised the bonus the find roll or the yield reads.
- **The held companion** keeps earning XP and buys nothing. The game has no switch for this, so the benchmark uses a
  test-only hold.

**Results, CI run 51184894953:**

| Run | Cuts | Pockets | Per 1,000 cuts | XP spent / unspent | Repairs (copper) |
|---|---:|---:|---:|---|---:|
| Player, no purchases | 4,715 | 597 | 127 | 0 / 4,715 | 72 |
| Companion, auto-buy held | 4,024 | 364 | 90 | 0 / 4,024 | 65 |
| Player, buying the companion's nodes | 5,327 | 1,189 | 223 | 4,944 / 383 | 80 |
| Companion, normal auto-buy | 4,515 | 818 | 181 | 2,896 / 1,619 | 72 |

- **Spending's effect:** about 13% more cuts for the player and 12% for the companion. Pockets roughly double:
  2.0 times for the player and 2.25 times for the companion.
- **At the end of the hour:** both had Rhythm 5 (+25% speed), Prospector 5 and Rich Seams 3 (+30% pocket yield).
  - The player had earned more XP, so it also bought a fourth Prospecting Mastery rank: +13.3 chance points against the
    companion's +12.6.
  - The companion's next mastery rank costs 2,048.
- **Ranks:** the player reached Mining rank 7. The companion's Mining reached level 7 in both runs.
- **Earlier reading:** the old 818 against 597 compared a companion that spends with a player that doesn't. Matched, the
  player finds more in both pairs.

**Purchase timing (minutes into the hour).**

| Node | Player | Companion |
|---|---|---|
| Quarry Rhythm 1–5 | 0.4, 1.5, 4.0, 6.2, 8.9 | 0.6, 2.3, 5.7, 8.6, 11.9 |
| Prospector 1–5 | 0.8, 2.2, 5.0, 7.4, 10.3 | 1.2, 3.2, 6.9, 10.1, 13.7 |
| Rich Seams 1–3 | 3.0, 11.8, 14.1 | 4.4, 15.6, 18.1 |
| Prospecting Mastery | 15.6, 21.2, 33.7, 55.8 | 19.9, 26.6, 41.0 |

**Yield.** Pocket finds for the hour:

| Run | Copper nuggets | Zinc nuggets | Iron nuggets | Raw copper / iron / zinc | Coal | Flint | Andesite | Redstone / lapis / quartz |
|---|---:|---:|---:|---|---:|---:|---:|---|
| Player, no purchases | 874 | 420 | 396 | 200 / 94 / 102 | 204 | 190 | 512 | 8 / 0 / 2 |
| Companion, auto-buy held | 344 | 160 | 112 | none | 186 | 183 | 261 | none |
| Player, buying | 2,178 | 985 | 1,073 | 426 / 252 / 208 | 678 | 558 | 1,224 | 53 / 51 / 14 |
| Companion, normal auto-buy | 1,041 | 586 | 445 | none | 443 | 371 | 708 | none |

**Not matched, or not available to both:**
1. **The companion finds at its operator's rank.** Expert caps a companion's pocket rank at its operator's Mining rank.
   The operator here is a fresh player at rank 1, so the companion rolls at rank 1 all hour: base odds of 1 in 16, and
   no raw ore or minerals. The player climbs to rank 7: 1 in 8, raw ore from rank 5 and minerals from rank 7. This is
   the largest difference between the runs.
2. **Speed comes from different places.** The companion's own Mining level adds 28% speed at level 7, which a player
   has no equivalent of. Its tool's golem bonus adds 35%. The player's tool grows to Mining level 8, and its stroke falls
   from 20 ticks to 14 without talents, or 13 with them.
3. **Player-only nodes aren't bought.** Deep Work only helps underwater. Quarry Mastery needs Deep Work and would add
   pocket yield. Mineral Discoveries is also player-only. A companion can use none of the three.
4. **Only the player earns Minecraft XP:** 13,734 without talents and 24,115 with them, plus the forge's own. A
   companion's owner earns none from its cuts.

## Quarry Refinery

The Quarry scenarios run a fresh, empty Quarry Refinery on its **Full line**: the cobble mill, the sand mill and the
gravel rolls. Cobblestone is topped up before every tick and the outlet is emptied after every tick, so nothing waits
for feed or room. The machine's own tick does all the work. Startup ticks, recipe durations and the rolls' ejection
stroke count exactly as in play. A creative motor turns it, so the stress figure is what a real drive must supply.

| Scenario | Speed | Mesh |
|---|---|---|
| `quarry_full_line_32rpm` to `quarry_full_line_256rpm` | 32, 64, 128 and 256 RPM | None |
| `quarry_full_line_256rpm_<weave>_mesh` | 256 RPM | Each weave: fiber, iron, copper, brass, gold, diamond |

Each report lists:
- **Batches:** gravel charges the rolls finished, and the tick the first one finished.
- **Feed:** cobblestone the line took in. The stack still waiting at the intake isn't counted.
- **Unfinished work:** items between or inside the stages at the end, and products still waiting for the last ejection
  stroke.
- **Stress:** the refinery's stress at that speed, in SU.
- **Products,** by item. Products every batch pays come from the loaded recipes and are exact. Chance products are
  seeded, as for pocket finds.

Every hour must conserve its feed: cobblestone taken in equals finished batches plus unfinished work. The outlet may
pay only items a stage recipe makes, and each guaranteed product must be paid exactly once per batch.

Chance products must also land within five standard deviations of their expected count from the loaded recipe.

### Quarry results

The baseline, from seed 395 on Expert rules with the recipes the GameTest server loads:

| Speed | Batches | First batch | Stress | Iron, copper and zinc fines, clay dust | Coal dust | Flint | Clay ball |
|---|---:|---:|---:|---:|---:|---:|---:|
| 32 RPM | 570 | tick 264 | 768 SU | 570 each | 384 | 47 | 30 |
| 64 RPM | 1,123 | tick 140 | 1,536 SU | 1,123 each | 788 | 103 | 60 |
| 128 RPM | 2,180 | tick 78 | 3,072 SU | 2,180 each | 1,533 | 200 | 117 |
| 256 RPM | 4,233 | tick 46 | 6,144 SU | 4,233 each | 2,946 | 406 | 229 |

The batch counts match the issue's estimates exactly. The two mills set the pace: each takes `ceil(250 / (RPM / 16))`
ticks per item plus one startup tick, so 126 ticks at 32 RPM and 17 at 256 RPM. The rolls take 13 ticks, including
the ejection stroke. Every speed leaves two or three items unfinished in the line at the end of the hour.

A mesh changes what the rolls pay, not how fast they work. At 256 RPM every mesh finishes 4,233 batches:

| Mesh | Every batch pays | Chance products in the hour |
|---|---|---|
| Fiber | 1 quartz chips | 1,032 flint |
| Iron | 1 quartz chips, 1 tin fines | 1,084 coal dust, 1,026 flint |
| Copper | 1 quartz chips, 1 tin fines, 1 luminous grit | 1,268 gold fines, 1,079 coal dust, 1,032 flint |
| Brass | The same as copper | 5,125 lapis concentrate, 1,192 gold fines, 1,104 flint, 1,045 coal dust, 1,033 amethyst shards |
| Gold | The same as copper | 5,425 gold fines, 5,125 lapis concentrate, 1,104 flint, 1,045 coal dust, 1,033 amethyst shards |
| Diamond | The same as copper | 5,499 gold fines, 5,276 amethyst shards, 5,091 lapis concentrate, 1,103 coal dust, 1,005 flint, 78 uranium flecks |

A fitted mesh replaces the ordinary roll payout, so a mesh line pays no iron, copper or zinc fines and no clay dust.
The Quarry benchmark doesn't yet price the feed or the processing after the outlet. See the gaps below.

## Operator ranks and proofs

The same companion hour, with a fresh copper Omni-Tool each time. Expert caps a companion's pocket rank at its operator's
Mining rank, opens raw metals at rank 5, minerals at 7, gold fines at 9 and coal dust at 15. Gold and coal dust also need
the operator's own proof.

| Run | Cuts | Pockets | New finds in the hour | Repairs (copper) |
|---|---:|---:|---|---:|
| Fresh companion, rank 1 operator | 4,515 | 818 | None: nuggets, coal, flint and andesite only | 72 |
| Fresh companion, rank 5 operator | 4,515 | 965 | 281 raw copper, 214 raw iron, 149 raw zinc | 72 |
| Both at rank 15, no proofs | 5,043 | 1,849 | 877 raw copper, 586 raw iron, 540 raw zinc; 958 lapis, 795 redstone, 548 quartz | 80 |
| Both at rank 15, both proofs | 5,043 | 1,848 | As above, plus 115 coal dust and 61 gold fines | 80 |

- **The operator's rank changes the finds, not the cuts.** A fresh companion passes rank 5 within the hour, so a rank 5
  operator holds it at 5.
- **A veteran cuts about 12% more** in the hour. It starts with its talents bought and its Mining level high, but with a
  new tool.
- **Proofs add rare finds without adding pockets.** The one-pocket difference and the small shifts in other finds are
  random draws.
- Rank 15 starts from the least Mining practice that reaches it. Its talents are the ones the companion's auto-buy picks.

## A companion feeding a Quarry

Every cobblestone the fresh companion stores goes to the refinery's intake on the same tick, and the outlet is emptied
every tick. This is the best case: a real line loses time to delivery and full storage. The forge's own gravel and sand
(322 and 208) don't enter the line.

| Line, no mesh | Batches | Same line, always supplied | Cobblestone left over | Ticks with no feed |
|---|---:|---:|---:|---:|
| 128 RPM, 3,072 SU | 2,179 | 2,180 | 2,270, plus a full intake | 2,208 |
| 256 RPM, 6,144 SU | 4,044 | 4,233 | 405, plus a full intake | 7,269 |

- **One fresh companion nearly fills a 256 RPM line:** 96% of its supplied rate. The shortfall comes early, before the
  companion's speed grows. By the end of the hour it cuts faster than the line mills.
- **At 128 RPM one companion is about twice what the line needs.**
- **By hand, for comparison:** a held copper Omni-Tool cuts 4,715 an hour and a held Stone Hammer 3,428, which already
  leaves the forge as gravel. The Full line starts from cobblestone.

## Not yet covered

- Quarry lines with real delivery between the companion and the intake, or drained into real storage, and the cost of
  washing or smelting what they pay.
- Profiles other than Expert.
