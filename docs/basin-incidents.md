# Mark a basin incident

This opt-in prototype is for a **private singleplayer** Mechanical Press and Create Basin. It covers the Ceramic Seal investigation in [#402](https://github.com/zekenaulty/Coppermine/issues/402). It starts off each time. Opening the world to LAN ends the watch.

1. Aim at the Basin, the Mechanical Press two blocks above it or its attached Hand Crank. Press **F10** before loading the first stack. The HUD confirms a five-minute watch. Press F10 again to stop.
2. Play normally. When something surprises you, press **F9** once. The HUD gives a six-character incident ID. Continue playing within eight blocks of the basin for five more seconds. Repeated marks share the ID and the original deadline.
3. Look for **saved locally** or **saved locally with gaps**. Recording stops automatically. Wait for this message before leaving the world, moving away or breaking the rig. Close the watch early with F10 after marking to save a shorter, partial incident.

Change either key in **Options → Controls → Key Binds → Coppermine · Local incidents**. The keys work during play with no screen open. With recording off, F9 only displays directions. Time limits use server ticks and pause with the world. An interruption before publication may leave no evidence or an incomplete folder.

## Inspect by ID

In the game directory, find `incidents/<ID>/manifest.json`. New folders and files are owner-only on POSIX filesystems. Elsewhere, check the inherited permissions on your game directory. Give an agent the ID, a sentence describing what you expected and explicit access to the local folder. A remote agent needs a copy you choose to share. Nothing is sent automatically.

- Check the ID, build digest, profile, press orientation, conversion setting, event count, gaps and SHA-256 of `events.jsonl`. Missing manifest or mismatched digest means incomplete. The manifest includes the mod JAR digest when a regular JAR is available. Record the original revision and mod lock separately for reproduction.
- Read `timeline.txt` for changes. Search `events.jsonl` for `"kind":"crank"`, `"kind":"apply"` and `"kind":"bookmark"`. Each row carries schema version 1, session, incident, sequence, server tick, actor, executor and outcome. A bookmark also reports the client's world clock. Never subtract those clocks to infer latency. Local input may have come from a player or a test driver.
- Compare the baseline, loaded state, observed successful crank interactions, each matching pre/result pair and ending state. Every state is a full replacement for the tracked counts. Compare player slots, cursor (slot −1), basin input, output, pending spout items and nearby drops. A smaller total can mean compaction. Reconcile accepted conversions and leftover inputs before attributing loss.
- Preserve original evidence, reproduce in a fresh disposable fixture, then compare exact, unfiltered bulk and filtered controls against [existing press tests](../coppermine/src/testmod/java/dev/zythis/coppermine/IndustrialRecipeGameTests.java). Before claiming a new regression, establish the expectation independently and require a failure on the affected build and success after repair. The [McBotty scenario](../tools/mcbotty/scenarios/incident_basin.py) checks the recorder on controlled inputs. Its setup supplies stock and machines.

## Limits and privacy

Only the selected rig and the eight relevant item types are recorded. These are Quartz Chips, Clay Dust, Ceramic Seals, quartz, clay balls, clay blocks, quartz blocks and quartz bricks. The prototype captures no chat, screenshots, player identifiers, text components, absolute positions, seed, unrelated inventory or passwords. Counts group by item ID. They cannot prove component equality. No belt internals, adjacent storage, fluid history or player activity elsewhere is recorded. Use a plain isolated rig without automated pickup or extraction. A gap, outside transfer or ambiguous outcome makes the accounting inconclusive.

The recorder samples inventory changes at the end of each server tick. Arrivals within one tick can be indistinguishable. It captures the recipe at actual application, including refusal. It cannot establish the earlier candidate ranking or reliably attribute two simultaneous deposits. Per-sample p50, p95, p99 and maximum nanoseconds in the manifest time only the end-of-tick observer. They exclude action hooks, background writes and rendering. Compare matched off/on trials to assess overall overhead.

Each bookmark samples the current state when the server accepts it. The first bookmark fixes the window at up to 1,200 preceding ticks and 100 aftermath ticks. The 512-record cap spans the entire window, so busy runs can evict earlier evidence. Scans stop at 33 nearby item entities and 32 overflow entries. Reports flag truncation. A single writer with one waiting slot publishes the manifest last. At 32 entries in the incidents directory the writer refuses new exports. Move old incidents elsewhere or remove them yourself after review. There is no automatic deletion or upload.

The [local paired trial](evidence/incident-basin-402/README.md) covers reconstruction, evidence size and timing limits. The measured tail latency needs further investigation before broader use.
