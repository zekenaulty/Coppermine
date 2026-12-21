# Underworks room studio

Give one author a room and its cast. Keep the final say with the person who walks it.

**The Last Shift Bellworks** is the first recorded proposal. A plate reads *SUMP SEALED / SHIFT BELOW*. The explorer follows the work of the missing shift from a sump relay across a foundry to a bell. Foreman Brack appears at the threshold, with a lookout on the return route. There are eleven authored bays, fourteen openings, three relays and two waves. The gate and strongroom belong to the compiler.

The example came from one live `gpt-6.1-terra` request using [this brief](brief.txt). The response passed the design checks on its first try. The physical compiler and route checks were then developed against [the returned design](last-shift-bellworks.json). Keep it as a reproducible fixture. One accepted plan is evidence of feasibility. Playtesting still decides whether the encounter works.

## Try it offline

From the repository root, use Python 3.13 with the studio dependencies. These commands never contact a model.

```powershell
py -3.13 -m pip install -r scripts/underworks/requirements.txt
py -3.13 scripts/dungeon_studio.py build docs/dungeon-studio/last-shift-bellworks.json --out .local/rooms/bellworks-01
Start-Process .local/rooms/bellworks-01/preview.html
```

The output folder must be new. Open the standalone HTML in a browser. Rotate the cutaway, raise the roof slider, select a relay, compare the waves, then trace the compass and treasury routes. The preview uses compiled blocks and treats shaped blocks as cubes. An overhead plan cannot judge lighting, live collision or timing.

The folder contains the editable plan, the encounter embedded in the seal, compressed Java structure NBT, checks with paths and a structure digest, the preview, and a single review data pack ZIP. The first eight hex digits of the uncompressed structure's SHA-256 distinguish revisions. Changes to author notes alone may leave the structure identical.

## Run a native trial

On a configured Coppermine development checkout with Java 21 and the Coppermine mod cache, use the isolated test profile. Keep the ZIP's original name. The profile admits only its named structure resource and puts test data under `runs/underworks-studio`.

```powershell
$pack = (Get-Item .local/rooms/bellworks-01/*.zip).FullName
.\gradlew.bat --offline --console=plain -Pcoppermine -PcopperTests -I gradle/dungeon-studio.gradle "-PstudioPack=$pack" runGameTestServer
```

Look for the `studio_draft` batch and a successful GameTest summary. The dedicated trial resolves the enabled draft, places it in the server, checks the compass sightline, uses native levers, waits for every formation, removes the guardians through their normal death handling, and checks the gate, outlet and unclaimed cache. It moves the test player between interactions. It measures neither pathfinding nor combat balance. Native results belong to the run log. The offline bundle stays marked pending.

The December 14 pilot of `last_shift_bellworks_0c506725` passed all 54 focused GameTests and 31 offline tests. A broader run with the draft loaded had 29 failures in 987 tests, with the same 29 failing names on an independent 985-test run at `cddb0d2`. That wider suite remains red. Neither the automated trial nor the preview constitutes human approval.

## Use another model or a human author

```powershell
py -3.13 scripts/dungeon_studio.py prompt --brief docs/dungeon-studio/brief.txt --out .local/rooms/request.txt
```

Give the **contents of that one file** to the author. It contains the constraints, your brief and the full JSON Schema. Save the returned JSON object on its own, without Markdown fences. Build it through the same checks.

```powershell
py -3.13 scripts/dungeon_studio.py build .local/rooms/reply.json --out .local/rooms/second-opinion
```

A failed build prints the design error. Give that diagnostic back to the author with their proposal. A file path, a command, a raw block entity or an arbitrary monster ID has no role in the language.

## Use the API deliberately

Only `generate` calls the Responses API. Set `OPENAI_API_KEY` in the process environment. Keep the value out of prompts and files. The command sends instructions, schema, brief, and any explicitly supplied revision or correction context. It does not upload the repository or read saves. It requests no tools and sets `store: false`.

```powershell
py -3.13 scripts/dungeon_studio.py generate --model terra --brief docs/dungeon-studio/brief.txt --out .local/rooms/new-terra
```

Start with Terra. Use `--model astra` to request `gpt-6.3-astra` explicitly for a second design or a difficult revision. Compare both against the same brief and the same rehearsal criteria. The studio cannot switch subscription pools. Use the offline exchange above for other accounts or interfaces.

Each request allows 3,200 output tokens. The default is one request. `--repairs 1` permits **one more** after a completed response fails parsing or host checks. There is no automatic model switch or error retry. Each run records attempts and saves returned candidate text before validation. On a timeout, inspect the receipt before deciding whether to spend again. Rebuild a saved proposal offline whenever possible.

## Rehearse and revise

1. Enable the generated ZIP as a data pack in a disposable Coppermine QA world. For an existing QA world, put the ZIP in its `datapacks` folder and reopen that world. The studio never installs anything. Only load packs you trust.
2. Run `/coppermine qa dungeons`. Wait for the installation announcement and run it again if needed. Pick the draft by name or use the exact `/coppermine qa goto` command printed by the builder. Up to 16 sorted draft resources appear after the six standard courts. The directory lists installed plots too, preserving manual edits across pack removal.
3. Look at the entrance from eye level before opening the preview. Can a fresh player read the rule, spot the central landmark and decide where to go? Stand at the lookout and check whether it has a useful line of sight. See whether both sides of the loop offer cover.
4. Use **Try room** at the Schematic Table. Walk the wrong order, reset the levers, then solve it. Verify the warning gives time to reposition, the second wave has room to arrive, the bars open only at victory, and the return is obvious. On Peaceful, test the survey compass through the slit. Creative rehearsal does not measure survival difficulty. Use the chat links to restart or return.
5. Save a ledger note with a bay, observation and desired change. For example, *C2. From the west aisle the bell is above my view. Lower it while preserving the warden's path.* Export any hand edits before resetting that plot. A bulk dungeon rebuild skips installed drafts. A new compiled structure gets a separate plot.

To revise, put feedback in a text file. Use the original plan with `--revise` on either `prompt` or `generate`. Compare the new HTML and the old one side by side. Hand-edited blocks do not automatically round-trip to a blueprint.

```powershell
py -3.13 scripts/dungeon_studio.py prompt --brief .local/rooms/notes.txt --revise .local/rooms/bellworks-01/blueprint.json --out .local/rooms/revision.txt
```

## Play and publish the shipped library

The library ships the eight Terra rooms from Mara's Dark Seed through Borrowedday Exchange. Open `/coppermine qa library` to browse them by page. Click a name to build its plot on demand. Once chat announces that the plot is ready, click the announcement to visit and use **Try room** at its Schematic Table.

Fresh Underworks cells draw a library room at about half of their court sites. Earlier cells, including partially generated ones, keep access to the catalog version they started with. The list is append-only. The authoring JSON lives under `coppermine/content/underworks` and the game ships only the compressed structures and manifest. Run `py -3.13 scripts/dungeon_library.py check` to verify that rebuilding the blueprints reproduces the shipped structures.

From a synced checkout, install the studio Python dependencies and use the usual Java 21 setup. Authenticate Git and GitHub CLI for Coppermine, then set `OPENAI_API_KEY` in the process environment. This makes eight paid Terra requests, compiles the results, runs the native trials in a new worktree and creates and merges a PR on success.

```powershell
py -3.13 scripts/dungeon_library.py generate --count 8 --brief docs/dungeon-studio/brief.txt --out .local/rooms/next-01 --publish
```

Give `--brief` a directory of text files to cycle through different briefs. Remove `--publish` to generate for review first. The default publication skips duplicate titles, slugs and exact doorway layouts. Use `--keep-repeat-layouts` to preserve deliberate variants. Drafts that fail compilation stay in the batch folder for repair. A transport failure stops the batch with prior drafts and request receipts available on disk. To publish existing, reviewed drafts without API calls, run:

```powershell
py -3.13 scripts/dungeon_library.py publish .local/rooms/next-01
```

If the native tests fail, inspect the worktree and log printed by the command. If main advances or GitHub blocks the merge, the PR stays open. Sync main locally and use **Play Coppermine.cmd** to launch with merged rooms. Screenshots, HTML previews and API receipts stay in the local batch folder.

## What the compiler owns

This adapts Maze Quest's semantic blueprint v0.1.1 and cast blueprint v0.1 ideas. A space has a job, adjacency needs an explicit opening, and an actor has a named post in a particular space. A bay graph replaces polygon authoring for this first dungeon kit. The old folders are reference material only.

- **Author** chooses 6–12 bays, links, heights, props, palette, inscriptions, control order, guard roles, posts and warnings. Require a loop, a clear west foyer, a variable skyline and a deliberate cutout. Two or three guard waves can use up to four actors each. Wardens arrive in the last wave.
- **Host** constructs a 41 × 13 × 31 frame, lights, signs, lever pedestals, sequence or boolean wiring, a sealed goal, compass window and finite encounter. There are three puzzle families. A label like *Drain sump* describes a relay. It does not run a fluid simulation.
- **Checks** first verify the graph and cast, then flood the actual dry floor with the bars closed and open. They require walkable approaches, three-wide opening centers and dry 3 × 3 × 3 guard pads. They test both sides of the gate because a model can draw a perfectly connected diagram that strands the Peaceful player outside. The proof excludes jumping, breaking blocks and mob AI.
- **Human review** owns pacing, landmark readability, art, pressure and fairness. The library publication checks structure and encounter mechanics. Add new mechanisms as tested host pieces before exposing them to an author.

Run the offline regressions with `py -3.13 scripts/dungeon_studio_test.py`. See also the [Proving Ground guide](../proving-ground.md).
