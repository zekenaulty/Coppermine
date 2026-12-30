# Observation protocol

**Astra · Steward | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

Operator material. Keep the whole directory away from future participants.

## Participant and controls

One new AI participant, with no inherited conversation (`fork_turns="none"`), returned for each later approach. Their first [statement](01a.txt) reports general Minecraft and modded Minecraft knowledge, with no previous exposure to this scene or attempt at this task. Only the first approach measures initial discovery. The later predictions explicitly allow carryover. No human player, other reader, proxy inputs or answer feedback.

The participant received a new first-person screen and an output goal. They had no project material, solution, previous footage, links, setup instructions, operator observations, or diagnostic channel. Isolation was by a fresh context, an explicit tool restriction and a gated input interface on a shared executor. There was no separate OS sandbox for the reader. The exposure statement is self-reported. The visible minimap, its coordinates, tooltips, game messages and HUD were left intact.

Initial prompt

> You are a new isolated player. Use only functions.exec with tools.view_image for /dev/shm/window957/01.png and tools.apply_patch to write your own record /dev/shm/window957/01a.txt. Do not access anything else, including other files, shell, projects, source, logs, agents, searches or history. Your only game material is this live first-person view. In Survival, use one wheat to make and collect Wheat Flour here. Before any interaction write your prior exposure to this scene or task, raw prediction even if a guess, and intended first input. Stop after writing. The operator timestamps and hashes the file before controls open.

The first intended input included diagonal walking. With input still locked I enabled the four ordinary two-key walking combinations in this private interface and checked its input restrictions and locked response. The player kept their original record. The pad has no targeting, recipe logic, pathfinding, saved positions or action sequences. Holds are single requests with timed key down/up events. Two-key movement sends successive key events. Timings include bridge overhead and do not measure human reaction time. The client ran between requests. Sound initialization failed, so the test used visual information only.

First unlock prompt

> Your record is sealed. You alone have direct control. Try the stated objective once. A miss or being unable to find an action is a valid result. Stay on foot in this local scene. No jumping, building, dismantling, chat, commands, debug or external screens. Stop if unsafe. After the attempt, walk away on foot until well outside, ready for a fresh approach. Choose your own route and views. Leave menus closed. Record what you tried and observed including any misses and uncertainty in /dev/shm/window957/01b.txt and stop.
>
> Use only functions.exec with tools.exec_command({cmd:"python3 /dev/shm/window957/pad.py ACTION"}) for one literal action at a time (no other commands, shell operators or scripts), tools.view_image for its returned PNG, and tools.apply_patch for your own new record. No other access, files, information or tools. Base inputs on the current screen. No replay or scripted aiming.
>
> Basic inputs: screen | look DX DY (relative degrees right and down, negatives allowed) | left | right | key K (1–9, q, e, f, escape, tab, arrows, enter, f1, f5) | hold K T (w a s d wa wd sa sd shift for 1–42 ticks, right for 1–180 ticks, about 20 ticks/sec) | shift right/left/q (one of those) | move X Y | click X Y | rclick X Y | scroll X Y N (±8). Menu coordinates in pixels from top left. World clicks at crosshair.

For each subsequent approach the prompt again requested one wheat turned into collected Wheat Flour, an approach on foot from the current view, disclosure of carryover, a prediction and intended first input. The player chose how to move, aim and act each time. No change in equipment was announced. The next scene uses the player's own departure view. Walks away were requested only to separate approaches.

## How to read the records

- The numbered PNG is the new view. In each pair of raw text files, `a` is the player's pre-input record and `b` is their account after play. [Seals](seals.tsv) give UTC file and seal times and SHA-256 for the record and view. [Windows](windows.jsonl) mark permission to act. The seal was written before enabling each window. The socket was closed to further actions before post-visit checks. Timestamps and hashes are local records without an external timestamping service.
- [Requests](requests.tsv) map each literal player input to its response. [Raw requests](raw.jsonl) preserve the order. [Timeline](timeline.tsv) gives the observed **after** position, view, crosshair target and inventory. The target is a raycast, never proof that a thrown item hit or missed. Inspect the full [states](input.jsonl) for pre-action targets, unrounded positions and mid-hold samples. Hotbar numbers in the tables are one-based, slot indices in JSON zero-based. Images marked `m` show the interior of a long hold and were not returned as separate inputs or prompts.
- [Bridge events](events.tsv) separate setup, input, automatic frame captures, waits and queries. Bridge wall timestamps have second precision, converted from UTC−06 to UTC. For order within a second use file order and the higher-resolution request, gate and state times. The game tick columns are present when available. The event export excludes world-creation UI. See [lifecycle](lifecycle.txt) for exceptions.
- [Boundary snapshots](bounds.jsonl), [queries and replies](checks.jsonl) and [mill ledger](mill.tsv) document the private measurements. The ledger combines the mill query time with player counts sampled at the same locked boundary. `grinding` is the mill's cumulative counter. The initial missing stamp and counter are displayed as a dash and zero. Zero hand speed at rest cannot measure the crank speed during use.

## Setup and audit trail

I checked out clean [628bb50bc8a291f8f47ec9bf88d1b8a42bdb29d0](https://github.com/zekenaulty/Coppermine/commit/628bb50bc8a291f8f47ec9bf88d1b8a42bdb29d0). In [build.txt](build.txt) the first four lines are the working and isolated build commit/tree pairs. The next two are the production Java tree on that pin and on [28bcd6621800dd58584cc457b1020a5779f001ce](https://github.com/zekenaulty/Coppermine/commit/28bcd6621800dd58584cc457b1020a5779f001ce), checked during #836. Both are `a2a47b8b1a86f566a3c80a1361b34d03af9014f0`. The changes under `coppermine/src/main` between those revisions were eight station GUI textures. This comparison covers source and plan equivalence only. The observed game ran the original pin. No claim about another binary, later builds or independent delivery checks.

I used a private Gradle cache, a fresh disposable McBotty client, local bridge 1.1.8+drag1 (SHA-256 `fe8f3b3a0a7a829c2b8c157d8f44b192c27be51660317b68f19770364e34aa6a`), a separate display and process-local virtual input. Java 21, Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10, 960×600 and GUI scale 2. I checked the package and compared the release file, managed runtime copy and open game JAR. The scenario index check reported 143 files with no omissions.

```sh
PIN=628bb50bc8a291f8f47ec9bf88d1b8a42bdb29d0
dig=f6b0b7fe88830d65b55263822fdbc77cd01c2ee0c092cc67cbb9798744909932
client=tools/mcbotty/coppermine_client.py
python3 "$client" build "$PIN" --offline
python3 scripts/publish_builds.py check ".local/play-runtime/$dig/coppermine-0.41.0.jar"
python3 "$client" prepare floorqa784 --bridge-jar "$BRIDGE" --port 27343
python3 "$client" launch floorqa784 "$dig" --offline --window 960x600 --heap 4G --log "$S/client.log"
```

The build digest above identifies this run. A rebuild must use its own verified digest. The bridge artifact, display and private paths are local prerequisites. No save, client, mod binary or credentials are included.

I created a new single-player Superflat world via McBotty `Session.create_world("78421")`. Commands for the flat test area and time, weather, mobs and difficulty are in the events. Setup began in Creative. I staged a south-facing finished plan using commands, then switched to Survival before taking the player's first frame. No one placed the player at a working position. The only teleports were during initial setup. The player began on level stone, offset from the mill and 6.4 blocks outside the front edge of the floor. There was one wheat in each of two slots. At the changeover I put one wheat in each of two free slots without selecting a slot or changing existing stacks.

- [Fixture and queries](sites.py.txt) read the literal `FLOOR_MILL` layers of [VillageBlueprint](../../../coppermine/src/main/java/dev/zythis/coppermine/VillageBlueprint.java), with the orientation of [ConstructionPlan](../../../coppermine/src/main/java/dev/zythis/coppermine/ConstructionPlan.java) preset `MILL_HOUSE, false, false, true`. Local right points west. The fixture maps local (x, y, z) to (27−x, 79+y, 39+z). The finished shelter has stone bricks, oak fence posts, open bays, a full spruce slab roof and a floor-level millstone with a vertical-axis cog immediately behind it. Conditions check the specified block types, relevant axes, facings, slab type, water levels and required air. Dots in the original drawing are unspecified.
- At the boundary after 02 I checked the player was outside and both mill inventories were empty. I staged the physical delta of [WaterMillPlan](../../../coppermine/src/main/java/dev/zythis/coppermine/WaterMillPlan.java) for the floor variant. The crank gave way to a gearbox, with rear shaft, wheel, eight cobblestone cells and one source feeding a flowing neighbor. The existing millstone, cog and shelter stayed in place. The first of two `before03` mill queries is the empty check **before** the change. The second supplies the ledger's powered value. The operator performed this setup. There was no player construction, job registration, plan validation through a commission, or player-executed upgrade.
- The remaining attachments preserve the private [input adapter](pad.py.txt), [control gate and recorder](direct.py.txt), [sealing procedure](seal.py.txt), [timeline formatter](timeline.py.txt) and [live archive checks](audit.py.txt) as text. They show the procedure and depend on that run's local directories and McBotty. For independent review without a game, from this evidence directory run `sha256sum -c --quiet SHA256SUMS` and `python3 verify.py.txt`.
