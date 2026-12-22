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
- Quarry Refinery stage timing, ejection, order routing or overflow;
- the cobblestone, sand or gravel recipes the Quarry uses, sifting recipes or meshes.

Track a meaningful regression as its own issue.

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

## Not yet covered

- A worker feeding a Quarry, rank 5 operators and late-game proofs (slice 3).
- Quarry lines fed by a real cobblestone source and drained into real storage, and the cost of washing or smelting what
  they pay.
- Profiles other than Expert.
