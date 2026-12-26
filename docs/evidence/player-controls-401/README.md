# Neutral Survival controls · #401

Use these [operator instructions](../../../tools/mcbotty/player_trial.md) before giving a new player the directed brief. Keep this rehearsal, the source tree, diagnostics and prior issue discussions outside the player's context.

## Rehearsal conditions

- Adapter `651fe15e591bb8fa5405c9f302c2e0ad8a51f02d`. Packaged game `95e3356689b5fef595f97d31a6412683e4c77b29`, SHA-256 `396ee9dc5bbf5843e2571ae58d4bd4c7740aaec3d29d6dba2c19b3ebcef1c34c`, with its pack and mod locks. Patched MineClient Bridge `d825eb5e`, JAR SHA-256 `fe8f3b3a0a7a829c2b8c157d8f44b192c27be51660317b68f19770364e34aa6a`.
- Private Linux QA client, process-local virtual input, Java 21, four CPUs, software rendering, 1180 × 812 at GUI scale 2. This was a new integrated Superflat world in the incident pilot's disposable client, after leaving the other world. Recording was off. The integrated operator retained command permissions. Reserve an independent unprivileged login and new client for the directed trial.
- Synthetic setup only. Seed 401263, Peaceful, fixed clear day, no spawning or command feedback. Clear the starting kit and belt. Prepare a smooth stone platform at Y −61 from (11,12) to (29,34) in X/Z, with yellow and blue pillars at (20,31) and (23,31). Face south at (20.5,−60,20.5) in Survival with two dirt, eight oak planks and four sticks. Wait for setup messages to clear. After setup all inputs below used the numbered player interface. Only the evaluator inspected the independent state checks.

## Observations

- A twelve-degree turn and its inverse moved the yellow pillar off center and back. Forward travel moved the map readout from Z 20 to 23. Requesting the same numbered movement again returned the original receipt and left the journal unchanged. Cancelling a held sneak produced an interrupted receipt and a verified release.
- The first jump's still frame missed the airborne interval. Stop and check release before continuing with a new host in the same neutral world. An evaluator sampling height on the repeat saw Y −60, −58.75, −60 and another rise before settling. One request can span two jumps. Treat holds as approximate, especially under load.
- Select slot 1, aim down 38 degrees, place one dirt, mine it and walk over the drop. The inventory returned to 2/8/4. Hover the planks, pick up eight and drag with the right button into two empty cells. Start the drag inside the first cell and move two pixels inside that cell before crossing to the next. Return the remaining six and shift-click them. Reopening showed seven plus one planks, two dirt, four sticks and an empty cursor.
- R over the sticks showed two crafting recipes. Escape, hover, U showed uses. Page Down advanced from the first page to the second and Shift + Page Down changed Crafting to Fuel. The ingredient arrow changed 1/25 to 2/25. Patched press inside the visible JEI search box followed by `text stick` showed the word and narrowed the list to 1/1. Escape twice returned to play. The quest hotkey and a click on the wheat icon opened First harvest.
- After 37 numbered requests on the second host, Finish returned a receipt with no next step. The operator's Save and Quit click timed out. Without a second click the client reached Title and the saved generator and seed matched. Release and close succeeded. The bridge's secondary shutdown hook timed out. The listener refused connections and the marked private client was removed.

The [qualification record](https://github.com/zekenaulty/Coppermine/issues/401#issuecomment-8084601962) supersedes the blanket JEI search warning for these versions and this click path. The stock bridge mouse click and other modded text fields remain unqualified. Do not infer that a player can see a result from a successful input response alone.

## Dedicated Ocean admission

Run this separately from both the rehearsal and the Hub gate test. The directed pilot used the game and bridge above, the adapter at `7b890dee` and a fresh, explicitly named offline actor. The updated host accepts keyboard paging and Escape on a written book. It refuses to click links. This book check is for a dedicated server. A paused integrated screen can stop the game clock the host waits on.

1. On a private worker, run McBotty `prepare-server` with a new name, accepted EULA file, distinct loopback game and RCON ports, `--level-type coppermine:ocean_world --seed 263`. Check empty roots before preparing. Never prepare over an existing name. Set view and simulation distances to 3 on the server. Keep default game difficulty Easy, Survival, structures enabled and no operators. In `config/coppermine-server.toml` disable `playtestEquipmentKit` and `provingGroundOpen` under `[playtesting]` and set `permissionLevel = 2` under `[worldEdit]`. Check generated files and any world override again after boot.
2. Prepare a new QA client with another free port, `--user QA_Bravo`, fresh bindings, GUI scale 2, render distance 3 and a 30 FPS cap. Launch at 1180 × 812. Use the same pinned JAR and locks for both processes. Verify marked root and listener ownership before each operator connection.
3. On first boot, verify an empty roster and no player history. Queue `coppermine difficulty set expert`, check active Normal and pending Expert, then stop normally. After saving, verify seed 263, the deep-ocean generator and overworld spawn (0,64,0) in current level metadata. The initial tick-zero backup predated spawn placement and still said (0,0,0).
4. Restart. Require Expert active with no pending change, queued then activated in history, Expert quests in the log, no player or party data and zero operators. Inspect the loaded barrel at (1,64,6). Compare all 26 stacks with [StartBuilder](../../../coppermine/src/main/java/dev/zythis/coppermine/StartBuilder.java), including the packed golem and Omni-Tool. Direct Ocean uses generated starting stock. There is no Hub allocation.
5. Join by Direct Connection. In the pilot, server and client checks 69 server ticks apart confirmed the same personal FTB team, a single journal, zero XP, Survival at (0.5,64,0.5), no Hub manual or playtest receipt, empty armor, offhand, Curios and Ender Chest, and unchanged barrel. The player had no command interface. The permission checks used config, roster and the input allowlist. We did not try privileged commands on the scored world.
6. Stop operator inspection during play. Give a separate agent only the brief, `play.py --help`, numbered inputs and returned PNGs. The limits here were 140 requests or 35 minutes. Keep intent, expectation, observed result, request number, tick span and frame hash for each investigation. Attribute a journal or JEI hint to the game. Keep finding the recipe distinct from obtaining the item.

> Start in a fresh Expert Ocean World with ordinary starting equipment. Make a Ceramic Seal. Use the information available to you in game. Record what you try, what you expect and what happens.

## Discovery and receipt recovery

Steps 1–5 opened and paged the starting journal. On this build its fourth page contained just the end of a sentence, “containers.” Keep this presentation observation separate from gameplay correctness. Steps 8–12 used the inventory search and the game’s own tooltip to find the ratio, preparation order and filter advice. JEI showed both the single and double batch. This establishes assisted discovery through an in-game hint before any operator explanation. It does not establish independent discovery of competing outputs.

The player approached the starter barrel, took the Omni-Tool, followed a journal prompt, inspected the quest book and compared recipe and shop routes. A JEI tab click at step 37 outlasted the 30-second CLI wait. The host recorded one press and release sequence, checked input release and produced matching private and player frames at 31.7 seconds. After checking the result, the operator requested the identical completed step. The journal digest was unchanged and the original frame was returned. The player resumed at 38.

At step 43 a second JEI click took 38.6 seconds. The operator again verified release, both frame copies and an unchanged journal on receipt recovery. From step 45 the copied CLI allowed 75 seconds for a reply. Only its local socket wait changed. The host, game and elapsed trial limit stayed fixed.

The later `receipt STEP` command also handles the case where delivery itself is uncertain. Unit tests simulate a lost reply and a separate socket check used the copied CLI against a mock bridge. The live host ran the original protocol throughout. Keep the original loss in the evidence. A repeated request with no prior history could otherwise become a new click.

### Presentation follow-up for gameplay QA

With a new English-language journal on this build, open it and use Page Down three times. Compare pages 3 and 4 at GUI scale 2. The third page ends in “ordinary use still opens” and the fourth has only “containers.” At [Journal.page](../../../coppermine/src/main/java/dev/zythis/coppermine/Journal.java#L56), the HOW TO READ THE LINE buffer reaches 174 characters including the trailing space. Adding the final eleven-character word and a space exceeds 175. A separate calculation on the source text reproduced the split.

This is a pagination observation. No text loss was demonstrated. If the intended layout is confirmed, exercise the actual English entry through `Journal.content` with a fresh player, check that every word survives and that this entry leaves no one-word continuation. Recheck rendered pages on the client. A character count cannot establish whether a font fits. No journal change or new content rule is included in this trial.

### What the first mesh completed

The player followed JEI back to hand sifting, gathered sand, wood and hay, and used the Project Table to make wheat, planks, sticks and a Fiber Mesh. A multi-slot drag crossed unintended cells. The player corrected the grid manually. Frame 84 shows a valid mesh output. Shift-clicking it in 85 produced the item and two toasts, “Weave your first mesh” and “Chapter completed! The Quarry Works.”

For an independent check, craft the first mesh with a fresh Expert team and compare the chapter toast, individual task states and actual rewards. At this revision all 34 top-level quests in the loaded Expert `chapters/quarryworks.snbt` had `optional: true`, including mesh quest `117A40B5081AAB4F`. In the locked FTB Quests 2101.1.39 JAR, `Quest.isOptionalForProgression` includes optional quests and `Chapter.getRelativeProgressFromChildren` returns 100 when none count toward progression. This explains how the banner can appear with other tasks outstanding. The banner alone establishes neither extra payments nor a progression bypass.

For gameplay QA, first establish what the chapter should communicate. A generator check could flag chapters with zero required tasks for explicit review. A server test could compare first-mesh credit against a second unearned task. Keep the toast itself in the client check. Making all side quests mandatory would change progression.

### Sifting the actual ingredients

The mesh tooltip at 86 explained the main hand, offhand and water requirements. At 94 and 96 the game asked for a horizontal current one block downstream of the source. After extending the channel the player used the mesh at 99. Frames 101 and 102 showed two Quartz Chips and one Clay Dust from four starter sand. The Clay Dust tooltip mentioned crushed gravel without identifying the sand route. Capture both tooltips when investigating discoverability.

The existing [sand-to-seal GameTest](../../../coppermine/src/testmod/java/dev/zythis/coppermine/IndustrialRecipeGameTests.java#L133) supplies machines. The [incident pilot](../incident-basin-402/README.md) also supplied a rig. Neither qualifies as obtaining the machinery in Survival. At steps 103–108 the player inspected JEI and identified a Block of Iron in the Mechanical Press recipe. The tooltip offered Hold W to Ponder. Holding W inside a menu is outside the qualified adapter. No game fault can be inferred from that missing input.

## Result and cost

**The player found and obtained the exact ingredients. No Ceramic Seal was made.** At 113 the player rechecked the starter mesh tier after first looking at a higher tier. At 114 the player saw a cobblestone route to one iron nugget per four cobblestone. A Copper Sheet reward at 118 did not supply the press. The player did not establish whether there was a faster machine route and finished before the time limit. This one attempt gives no estimate of success probability. It demonstrates no defect in pressing. The press was never operated in this trial.

The final screenshot and the stopped player's Survival record agreed on two Quartz Chips, one Clay Dust, the mesh, five wheat, two planks, dirt, a Copper Sheet, the Omni-Tool and the journal. No kit, lookup, operator route or paid inference service supplied the materials. The stopped personal quest record had identical completion timestamps for the mesh and chapter. Only two other Quarry Works quests were completed, both later. Keep the unexpected banner as a communication question for gameplay QA.

| Measure | Observed |
| --- | ---: |
| First intent through final receipt | 1,997 s |
| Elapsed host lifetime through final receipt | 2,023 s |
| Client world clock at first and last requests | 3,073 to 42,276 |
| Numbered requests, frames and verified releases | 122 each |
| Time inside recorded actions | 1,227 s |
| Median / maximum action duration | 7.2 / 45.75 s |
| Frame bytes for one copy | 57,532,818 |

Action timing includes bridge round trips and software rendering. The session kept a private and a player copy of each PNG. All pairs matched byte for byte. Three requests took over 30 seconds. The third, a drag at 83, returned inside the longer wait. These controls are costly for repeated gathering. Qualify held menu keys on a neutral example, measure dispatch delays and separate machine acquisition from the small press regression before scaling out.

The operator checked input release, disconnect, zero remaining players, successful client and server exits and saved dimensions. The bridge's secondary release hook timed out after acknowledged release. All three loopback ports refused connections. After checking directory identities and the stopped records, the operator removed both marked run roots and verified their absence. Raw logs and frames stayed private.
