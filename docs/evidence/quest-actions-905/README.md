# Quest cards a player can act on at a glance (#905)

Zeke's playtest found that a card's summary still sent players to the paragraphs to learn what to do. These frames compare main with the change, using [quest_actions.py](../../../tools/mcbotty/scenarios/quest_actions.py) in fresh, disposable singleplayer Superflat worlds in Survival.

| Run | Jar | Quest book |
| --- | --- | --- |
| Before, GUI scale 2 | `2b73189518ec` | that commit’s bundles |
| After, GUI scale 2 | `bc74cca90d2b` | that commit’s bundles |
| After, GUI scale 3 | `0e4351ffb2a9`, which adds a colon after “Next” | that commit’s bundles |

## The shed with two wheels

The card's one FTB task watches `coppermine:assay/mill_batch`, which has two separate requirements. The player must have Create's `create:millstone` advancement, and must hold nine Iron Fines in one stack or one pile. Create checks the Millstone’s recorded player when it processes the input. This ownerless setup tested a player with no earlier credit. Fines from any mill can count toward the sample. See the [pickup controls](#collecting-output-with-prior-credit) for the distinction. The old card showed “Progress 0/1” until both were met and named neither the gravel nor whose mill.

Each step below was checked against the server’s own criteria in [report-s2.json](report-s2.json); the scale 3 run recorded the same:

| Step | Create credit | Fines | Old card | New card |
| --- | --- | --- | --- | --- |
| Emptied a Millstone that nobody placed | no | no | Progress 0/1 | 0/2, both still needed |
| Given 9 Iron Fines, with the card open | no | yes | Progress 0/1 | 1/2, updates while open |
| Fines spent | no | yes | Progress 0/1 | 1/2, still done |
| Placed, fed and emptied a Millstone by hand | yes | yes | Team complete | Team complete |
| Reset, with mill credit but no fines | yes | no | Progress 0/1 | 1/2, fines still needed |
| Given 1 Pile of Iron Fines, with the card open | yes | yes | Team complete | Team complete |

Before, in order: start, nine fines, mill credit only, complete.

![The old card](shed-before.webp)

After, in order: ownerless mill, nine fines, mill credit only, complete.

![The new card](shed-after.webp)

## Paragraphs covered

I read each frame only down to the blank gap above Ada's text, and asked for the action, the input or target, the quantity and what is left. This was my own reading of the frames, not a trial with a player.

| Card | Before | After |
| --- | --- | --- |
| Two rolls, one descent (machine) | Take a finished Paired Roll Crusher from a Project Table | Build 1 Paired Roll Crusher at a Project Table |
| Weave your first mesh (crafting) | Craft a Fiber Mesh | Craft 1 Fiber Mesh |
| Chalk on the rim (inspection) | “Inspect … with copper” doesn't say how, or which copper item | Crouch-use a copper ingot on a water wheel that is turning |
| The first supper (non-item) | Eat a Toasted Seedcake | Cook a Seed Patty on a lit campfire, then eat the Toasted Seedcake |
| A reason to come back (note) | Already clear | Unchanged |

![Other cards before](others-before.webp)
![Other cards after](others-after.webp)

Three more cards hide two requirements behind one task, and Fired pots has two tasks. Here each is half finished, except the pots:

![Compound cards](compound-after.webp)

The Do line and every requirement fit on the first screen without scrolling at GUI scales 2 and 3:

![GUI scale 3](shed-scale-3.webp)

Each difficulty shows the same instruction and requirements. Expert and Extreme keep their own subtitle, story and lack of a wheel reward:

![Expert, Extreme and Easy at scale 3](profiles-after.webp)

## Limits

- A creative motor turned the mills and commands supplied the gravel, fines and prerequisite progress. The placing, milling and emptying were real.
- One player only. The per-player status is covered by `QuestGlanceGameTests` with two server players. No two-client party was run, because this machine has no accepted Minecraft EULA for a server.
- Twelve sampled cards and the shed were opened in game. The other Do lines were checked against the source of their advancement, not performed.

## Collecting output with prior credit

**Astra · Deep (Deep Cloud QA/Repair) | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

Deep’s follow-up to Claude’s [original observations](https://github.com/zekenaulty/Coppermine/issues/905#issuecomment-8243687811). The earlier frames and measured criteria above remain at their original revisions.

Create 6.0.10 calls the Millstone’s award handler during processing. It looks for the recorded player. The [Coppermine advancement](../../../coppermine/src/main/resources/data/coppermine/advancement/assay/mill_batch.json) records that credit on an inventory change. It also remembers the sample once a player holds nine Iron Fines together or one Pile of Iron Fines. A pickup can therefore complete the card even when that mill did not grant the Create advancement.

An isolated server probe on `6d005bdfc1ff` used four separate Survival server players with inventory listeners and four unowned Millstones. For each row, feed one gravel, power the mill from below with a creative motor at 128 RPM, wait for one Iron Fine in the output, then use the mill empty-handed and broadcast inventory changes. Check both advancement records immediately before and after. Only starting items and prior Create credit were staged.

| Before collection | Iron Fines in inventory | Recorded requirements before | Recorded requirements after |
| --- | --- | --- | --- |
| No Create credit | 8 → 9 | Neither | Sample only |
| Create credit granted after placing the eight in inventory | 8 → 9 | Neither | Both |
| Create credit granted before placing the eight in inventory | 8 → 9 | Mill only | Both |
| Nine previously held and spent, then Create credit granted | 0 → 1 | Sample only | Both |

Each mill emptied. The Create advancement itself was unchanged across all four pickups. An unowned mill stands in for an existing machine with no recorded player. This does not establish who placed any particular village mill or what was in Zeke’s ledger before collection. The two permanent [requirement tests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/QuestGlanceGameTests.java) include the delayed inventory trigger, past sample and separate readers. The temporary probe is outside the test count.

### Updated wording in game

Disposable loopback server and McBotty client, Normal, Survival, 1280 × 800 at GUI scale 2. Source `334a57ef7f65f7c2e4f9935ef43b43ab88cafc67`, local package SHA-256 `c891b5603d6f70996ae91f1f530e384325cb55b7c0b1922de69a3079c9b14840`. Directly opened the shed after staging its prerequisite. With the card open, granted only `create:millstone`, then gave the player one stick. [Pending 0/2](pending-905.webp) became [registered 1/2](registered-905.webp) with only the sample still needed. Both requirements fit before scrolling.

Staged completion to expose the two hidden cards for this layout check. [First grain](grain-905.webp) names a single four-block sift. [Belt socket](socket-905.webp) distinguishes the first sift from the current crouched repeat. No changes to sifting, placement, credit or rewards. These are directed checks. Human readability remains for Zeke.
