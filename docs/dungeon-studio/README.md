# Underworks room studio

Give one author a room and its cast. Keep the final say with the person who walks it.

**The Last Shift Bellworks** is the first recorded proposal. A plate reads *SUMP SEALED / SHIFT BELOW*. The explorer follows the work of the missing shift from a sump relay across a foundry to a bell. Foreman Brack appears at the threshold, with a lookout on the return route. There are eleven authored bays, fourteen openings, three relays and two waves. The gate and strongroom belong to the compiler.

The example came from one live `gpt-6.1-terra` request using [this brief](brief.txt). The response passed the design checks on its first try. The physical compiler and route checks were then developed against [the returned design](last-shift-bellworks.json). Keep it as a reproducible fixture. One accepted plan is evidence of feasibility. Playtesting still decides whether the encounter works.

## Try it offline

From the repository root, use Python 3.11+ with [studio dependencies](../../scripts/underworks/requirements.txt) already installed and assertions enabled. The [authoring guide](../content-authoring.md) covers the common commands. Replay the saved Bellworks draft in a new directory.

```powershell
$env:COPPERMINE_OFFLINE = '1'
python scripts/author_content.py replay room --out .local/rooms/bellworks-01
Start-Process .local/rooms/bellworks-01/preview.html
```

In the standalone HTML preview, rotate the cutaway, raise the roof slider, select a relay, compare the waves, then trace the compass and treasury routes. The preview uses compiled blocks and treats shaped blocks as cubes. An overhead plan cannot judge lighting, live collision or timing.

The directory contains `brief.json`, `proposal.json` and `provenance.json` alongside the compiled `blueprint.json`, embedded `encounter.json`, compressed `room.nbt`, `checks.json`, preview and review ZIP. A draft ID ends in the first eight hex digits of the uncompressed structure's SHA-256. Bellworks now ends in `fe45433b`. Changes to author notes alone may leave the structure identical. Published rooms keep their [original identities](#play-and-publish-the-shipped-library).

## Run a native trial

Use the isolated test profile on a provisioned Java 21 checkout. Keep the ZIP's original name. It stages only the named draft, uses the tracked quest data, compiles the full test dependencies and selects just the draft or library batches at runtime. Every launch gets a fresh world under `runs/underworks-studio`. The profile keeps its build under `runs/underworks-studio-build` to avoid adding another client JAR to the ordinary generator search path.

Provision the locked mod cache and ModDev assets first. When reusing a matching prepared headless build on the same host, copy its `build/copper-tests/moddev/minecraft_assets.properties` to `runs/underworks-studio-build/moddev/minecraft_assets.properties`, preserving the real asset root and index. Alternatively run the same profile's `downloadAssets` task during connected setup. The offline run excludes this task because it can request the Mojang index even with Gradle offline. The game itself can still attempt version checks. Verify the staged quests with `python scripts/quests.py check` before launch.

```powershell
$env:COPPERMINE_OFFLINE = '1'
$pack = (Get-Item .local/rooms/bellworks-01/*.zip).FullName
.\gradlew.bat --offline -x downloadAssets --console=plain -Pcoppermine -PcopperTests -I gradle/dungeon-studio.gradle "-PstudioPack=$pack" runGameTestServer
```

Look for the `studio_draft` batch and a successful GameTest summary. The dedicated trial resolves the enabled draft, places it in the server, checks the compass sightline, uses native levers, waits for every formation, removes the guardians through their normal death handling, and checks the gate, outlet and unclaimed cache. It moves the test player between interactions. It measures neither pathfinding nor combat balance. Native results belong to the run log. The offline bundle stays marked pending.

The December 14 pilot of `last_shift_bellworks_0c506725` used the old namespace. It passed 54 focused GameTests and 31 offline tests. A broader run with the draft loaded had 29 failures in 987 tests, with the same 29 failing names on an independent 985-test run at `cddb0d2`. Treat those as historical observations. Record today's draft digest, log and reason for the isolated harness separately from the [full PR workflow](../../.agents/skills/copperline-verify/SKILL.md).

## Use another model or a human author

Export a self-contained brief. It includes constraints, a schema, a reviewed example and the checks to expect. Have the author return one complete JSON object without Markdown fences.

```powershell
python scripts/author_content.py brief room --out .local/rooms/request.json
```

Save the response as `.local/rooms/reply.json`. For an agent proposal set `$author` to the actual operating agent, harness and known model details. Use `--from-brief` to verify that the example, instructions and context still match.

```powershell
python scripts/author_content.py agent room --author "$author" --design .local/rooms/reply.json --from-brief .local/rooms/request.json --out .local/rooms/second-opinion
```

For a human-authored blueprint, retain its attribution and use `python scripts/dungeon_studio.py build .local/rooms/reply.json --out .local/rooms/human-draft`. This direct compiler produces the review files without an agent record. To reproduce a reviewed candidate from `author_content.py` offline, use `replay room` with both `--saved` and the independently recorded `--receipt-sha256` from the [authoring procedure](../content-authoring.md#correct-or-replay-an-attempt).

## Use the API deliberately

A paid request requires separate owner approval for the model and number of calls. The common `provider room` command requires an explicit `--model terra` or `--model astra`, `--allow-paid`, offline mode off and a process-only `OPENAI_API_KEY`. It submits one request capped at 3,200 output tokens. It records intent before submission, requests no tools and sets `store: false`. Keep credentials out of the brief and files. A timeout, refusal or unexpected model needs reconciliation before another request. Preserve the receipt and any returned proposal.

The older room-specific `generate` commands also require explicit spending approval and `--allow-paid`. In `dungeon_studio.py`, the optional `--repairs 1` permits a second call for a rejected completed response. Include that extra call in the approval. See [batch limits](#batch-limits) for the library command.

## Rehearse and revise

1. Enable the generated ZIP as a data pack in a disposable Coppermine QA world. For an existing QA world, put the ZIP in its `datapacks` folder and reopen that world. The studio never installs anything. Only load packs you trust.
2. Run `/coppermine qa dungeons`. Wait for the installation announcement and run it again if needed. Pick the draft by name or append the `template` value from `checks.json` to `/coppermine qa goto`. Up to 16 sorted draft resources appear after the six standard courts. The directory lists installed plots too, preserving manual edits across pack removal.
3. Look at the entrance from eye level before opening the preview. Can a fresh player read the rule, spot the central landmark and decide where to go? Stand at the lookout and check whether it has a useful line of sight. See whether both sides of the loop offer cover.
4. Use **Try room** at the Schematic Table. Walk the wrong order, reset the levers, then solve it. Verify the warning gives time to reposition, the second wave has room to arrive, the bars open only at victory, and the return is obvious. On Peaceful, test the survey compass through the slit. Creative rehearsal does not measure survival difficulty. Use the chat links to restart or return.
5. Save a ledger note with a bay, observation and desired change. For example, *C2. From the west aisle the bell is above my view. Lower it while preserving the warden's path.* Export any hand edits before resetting that plot. A bulk dungeon rebuild skips installed drafts. A new compiled structure gets a separate plot.

To revise a candidate from `author_content.py`, put feedback in a text file. Pass the prior candidate directory to `--revise`. Repeat the revision and instruction arguments with `agent` and supply the new brief via `--from-brief`. A rejected design with a recorded proposal can supply compiler feedback too. Keep each attempt in a new directory and compare the previews side by side. Hand-edited blocks do not automatically round-trip to a blueprint.

```powershell
python scripts/author_content.py brief room --instructions .local/rooms/notes.txt --revise .local/rooms/bellworks-01 --out .local/rooms/revision.json
```

## Play and publish the shipped library

The library ships the eight Terra rooms from Mara's Dark Seed through Borrowedday Exchange. Open `/coppermine qa library` to browse them by page. Click a name to build its plot on demand. Once chat announces that the plot is ready, click the announcement to visit and use **Try room** at its Schematic Table.

Fresh Underworks cells draw a library room at about half of their court sites. Earlier cells, including partially generated ones, keep access to their original catalog version. The list is append-only. The [source blueprints](../../coppermine/content/underworks) stay in the repository. The game ships the compressed structures and [manifest](../../coppermine/src/main/resources/data/coppermine/underworks_library/v1/rooms.json).

### Check the library offline

```powershell
python scripts/dungeon_library.py check
python scripts/author_content.py replay room --room maras_dark_seed_363c60eb --out .local/rooms/mara
```

The checker rebuilds every blueprint and compares the decompressed NBT with the shipped payload. The [migration record](../../scripts/underworks/library_migration.json) preserves the original eight rooms' order, names, titles, historical hashes and blueprint fingerprints alongside the current payload hashes. For example, Mara's Dark Seed keeps `363c60eb` in its name and manifest. Its current payload digest starts with `b1ec2ec9`, which becomes the replayed draft's suffix. New entries derive their suffix and manifest digest from the compiled payload. Preserve the existing IDs and investigate any unexplained difference.

For a PR, also pass `--base` with the locally available target revision. This protects later additions and their source designs against removal, edits and reordering. The checker does not fetch missing history.

### Batch limits

Use existing drafts for offline review. For a separately approved paid batch, `dungeon_library.py generate` accepts `--count` from 1 to 500 and uses one Terra request per draft. The spending approval must cover the selected count. Supply `--allow-paid`, a new output directory and a brief file or directory of text briefs. Each brief must contain 1–1,360 characters. Rejected designs and receipts stay in their own folders. A transport failure stops the batch. Reconcile the receipts before considering another request. Generation leaves admission and publication pending.

### Admit a reviewed batch

In an isolated branch, put each independently reviewed draft under a separate child directory of a fresh batch folder. The admission input is `BATCH/NAME/blueprint.json`. Include only the approved candidates. Set `$base` to the target commit already available locally. **Admission writes to this checkout.** Run these commands only when adding rooms.

```powershell
python scripts/dungeon_library.py admit .local/rooms/reviewed --base "$base"
python scripts/dungeon_library.py check --base "$base"
```

Admission validates the existing catalog and compiles the batch before writing new files. It skips duplicate IDs, titles, slugs and matching doorway layouts. Use `--keep-repeat-layouts` only for deliberate layout variants. Review the complete diff, including the append order and any skipped rooms.

### Trial and publication

Run a focused native trial only when the isolated harness is needed. Select exact manifest names and a new log path. For a new batch, supply the admitted names. This example exercises one existing room.

```powershell
python scripts/dungeon_library.py trial maras_dark_seed_363c60eb --log .local/rooms/mara-trial.log
```

The helper saves the selection beside the log, runs Gradle offline and requires exactly one `STUDIO_LIBRARY_PASS` marker per room and a passing summary with the selected count. Keep the log as focused evidence. Publication follows the [normal issue and PR procedure](../../.agents/skills/copperline-issue-flow/SKILL.md), including full CI and review on the final revision. The studio has no publish or merge command.

## What the compiler owns

This adapts Maze Quest's semantic blueprint v0.1.1 and cast blueprint v0.1 ideas. A space has a job, adjacency needs an explicit opening, and an actor has a named post in a particular space. A bay graph replaces polygon authoring for this first dungeon kit. The old folders are reference material only.

- **Author** chooses 6–12 bays, links, heights, props, palette, inscriptions, control order, guard roles, posts and warnings. Require a loop, a clear west foyer, a variable skyline and a deliberate cutout. Two or three guard waves can use up to four actors each. Wardens arrive in the last wave.
- **Host** constructs a 41 × 13 × 31 frame, lights, signs, lever pedestals, sequence or boolean wiring, a sealed goal, compass window and finite encounter. There are three puzzle families. A label like *Drain sump* describes a relay. It does not run a fluid simulation.
- **Checks** first verify the graph and cast, then flood the actual dry floor with the bars closed and open. They require walkable approaches, three-wide opening centers and dry 3 × 3 × 3 guard pads. They test both sides of the gate because a model can draw a perfectly connected diagram that strands the Peaceful player outside. The proof excludes jumping, breaking blocks and mob AI.
- **Human review** owns pacing, landmark readability, art, pressure and fairness. The compiler checks structure and the native trial exercises encounter mechanics. Add new mechanisms as tested host pieces before exposing them to an author.

See the [authoring checks](../content-authoring.md#verify-a-rebuild) and the [Proving Ground guide](../proving-ground.md).
