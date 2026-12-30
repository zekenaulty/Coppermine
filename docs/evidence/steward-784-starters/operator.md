# Operator record · six unchanged Tier I shelters

## Fixture

- [Source](https://github.com/zekenaulty/Coppermine/commit/a24a4f520cbf5f30526d557dd630aa750b84b1db) at `a24a4f520cbf5f30526d557dd630aa750b84b1db`, tree `1b13aae4cc3ea31e63c8e7f9a8ea4e45f3db3893`. New private checkout and clean detached build. A sparse build tree omitted historical evidence. The gameplay sources and assets were unchanged. No candidate or prior installation.
- Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10, Coppermine 0.41.0, Java 21. Offline McBotty build, package check and byte comparison passed. SHA-256 `13d9752e3ea269e4c9b1acb4a23830e969517024dc794cfa3022296a91169c46` matched the mod JAR open in the running client. The strict scenario index reported 142 files and no omissions.
- New disposable single-player Superflat seed 784, commands for operator staging, Peaceful at noon, mob spawns and weather changes off. English, 960×600, GUI scale 2, auto-jump off, private virtual display, Bridge 1.1.8+drag1. Frames only, no sound or real-time video to the player.
- The operator staged physical builds with commands, outside a commission. These checks cover use of the completed structures. No claim about paying, inspection, registration, upgrading, economy or unlocking recipes. No server freight, chunk tickets, played save or shared installation.
- I matched the [starter drawings and states](https://github.com/zekenaulty/Coppermine/blob/a24a4f520cbf5f30526d557dd630aa750b84b1db/coppermine/src/main/java/dev/zythis/coppermine/VillageBlueprint.java) in the south orientation. [Parsed plan comparison](plans.py.txt) · [layers](plans.txt). The finished perimeter consists of the specified fence posts, access openings, dams or guards where drawn, plus the entire slab roof. I left all open bays open. Stone brick floor, oak fences, bottom spruce slabs, normal-world water and the sealed grate in its own building. No roof or wall removal.
- The sites are 240 blocks apart. The operator placed the player on the level stone apron 5.5 blocks before the front edge in a level, south-facing view, out of interaction range. Slots were cleared between buildings. I supplied two individually separated sets of the [ordinary ingredients](https://github.com/zekenaulty/Coppermine/blob/a24a4f520cbf5f30526d557dd630aa750b84b1db/coppermine/src/main/java/dev/zythis/coppermine/WorkshopInstructions.java#L125-L134). The active slot carried over. Pre-splitting avoids inventory sorting and can make the next ingredient more obvious. The player retained experience, normal interface notifications and learning across scenes.
- [Boundary states](bounds.jsonl) record the actual player locations, hotbar selection and materials. [Private checks](checks.jsonl) cover every drawn cell including required air and Survival before and after. Layer totals count specified cells only. A dot is unspecified. I waited 248 ticks for setup chat to clear. Every starting frame was taken before the player received its objective. No player positioning or inventory intervention during their turns.

## Setup exception

**Operator correction before site 5.** The first platform fill reported “That position is not loaded”. The cells passed inspection but the [unused frame](05.png) and first before05 read showed the player at y −60 on grass. No reader was active. The input bridge was locked. I filled only empty approach space at floor level outside the 20 occupied floor blocks (5,755 of 5,775 cells), checked all six approach blocks and every floor block again, and reset the view to the intended exterior start at y 80. I presented only the [corrected frame](05v.png) as the neutral file 05.png. Its digest is the one in the seal. The frame was the player's first view of this workshop. No new reader, machine input or ingredient replacement. [Staging correction](apron.py.txt). I increased terrain settling time for site 6 and added an explicit height check. The record retains both preflight reads and both images. Do not count the failed platform as a player miss.

## Player boundary

One newly created AI player with no inherited thread (`fork_turns="none"`) received only their current ordinary first-person view, a production objective, matching materials and neutral recording and basic control directions. They declared prior knowledge before each scene. There was no issue, source, logs, prior attempt, suggested action, coaching, diagnostic or solution in those directions. Initial access was only to the numbered start frame and their new prediction file. During input they could invoke the neutral pad, view the returned image and write their own account. The player’s context and access instructions were separate within a shared executor. There was no separate OS sandbox. A local socket enforced the locked input windows and limited game actions. Fourteen positive and fourteen negative translation checks passed. A locked screen request returned no frame.

The goal for each scene was “make and collect [product] here, twice in separate runs if possible.” The player was asked to stay in the local scene, on ordinary ground, without building, jumping, dismantling, commands, debug or external screens. They could stop for safety or a miss. No requirement to find a particular block or technique. The neutral directions allowed relative looks, world mouse buttons, ordinary hotbar and keyboard controls, timed key or button holds, menu pointer actions and frame requests. Only the player chose movement, look angles, items, timing and interactions. I locked input and read the blocks only after the player finished their account. Teleports and mode changes are setup between sites.

Player submissions contained up to four literal actions. The [submission map](requests.tsv) identifies which image the interface returned. Every action generated a real frame. The pad returned only the final image of each submission to the player. Intermediate frames, extra captures during long right-button holds and private crosshair and inventory reads are operator evidence. Do not attribute every recorded view to the player. Tick requests are approximate. The key-down interval includes bridge and capture overhead. The discrete controls allow precise relative angles and exact repetition while making small corrections slower. These are no measure of human speed, aim tolerance or likelihood of discovery.

## Reading the evidence

- [Sealed records](seals.tsv) give UTC file times, seal times, SHA-256 of the verbatim text and initial view. “a” records precede input. “b” records are the unedited player returns. [Control windows](windows.jsonl) bracket play separately. A seal is a local timestamp and digest, with one later evidence commit.
- [Requests](raw.jsonl) preserve the player’s grouped submissions. [Timeline](timeline.tsv) lists the individual inputs, resulting poses, targets, health and counts. The clock is UTC. [Full before and after reads](input.jsonl) include the complete date, both crosshairs and all nonempty regular inventory slots. Slot numbers in JSON are zero-based. Inventory summaries in the timeline are one-based.
- [Bridge log](events.tsv) lists staging, checks, submitted controls, waits and captures in order after world creation. Client clock times were converted from UTC−06. [Checks](checks.jsonl) are in-game replies. [Digests](SHA256SUMS) cover the report, evidence and scripts. Frames ending in “m” were taken during a hold.

## Reproduction for the operator

Keep the report, logs, earlier players, filenames and all scripts private from any unexposed player. Use the following procedure on the operator side. All source copies with a .txt suffix are inert evidence. The live audit consumed local staging paths and the Bridge log before disposal.

1. In a fresh checkout of the pinned revision use a private Gradle home with the locked offline caches. Select an isolated virtual display and an unused name and port. This run used `starters784` on 27294. Let `BRIDGE` name the approved local JAR. Use the [McBotty instructions](https://github.com/zekenaulty/Coppermine/blob/a24a4f520cbf5f30526d557dd630aa750b84b1db/tools/mcbotty/README.md) for prerequisites.
2. Export `S`, `O` and `E` in each shell. Set `S` to a new private scratch directory and `O` to a new empty pad directory, both outside the repository. Set `E` to a new empty evidence folder. Copy the operator scripts into S with the trailing .txt removed. Only pad.py goes into O at launch. Keep the script names given here and create seals.tsv in E with the same header as the supplied ledger. All commands run from the pinned repository root.
3. Compile and launch with these commands. Keep the foreground client running. Replace the name and port for a new disposable instance.

```sh
export PYTHONPATH="$PWD/tools/mcbotty"
export G="$PWD/runs/qa-client-starters784"
c=tools/mcbotty/coppermine_client.py
test ! -e "$G"
python3 "$c" build a24a4f520cbf5f30526d557dd630aa750b84b1db --offline
digest=13d9752e3ea269e4c9b1acb4a23830e969517024dc794cfa3022296a91169c46
python3 scripts/publish_builds.py check ".local/play-runtime/$digest/coppermine-0.41.0.jar"
python3 "$c" prepare starters784 --bridge-jar "$BRIDGE" --port 27294
python3 "$c" launch starters784 "$digest" --offline --window 960x600 --heap 4G --log "$S/client.log"
```

4. At Title, create a fresh world with `Session(G, G/'qa-784').create_world("784")` using Path objects. Wait 25 ticks. Submit the six setup commands recorded in [events](events.tsv) with the Bridge. Run `python3 "$S/direct.py"` separately. Leave controls locked. See [site setup](sites.py.txt), [direct controls](direct.py.txt), [player pad](pad.py.txt) and [seal procedure](seal.py.txt).
5. Run `python3 "$S/sites.py" 1`. Require a clear, ordinary view at y 80, on the ground, full health, correct materials and the unchanged blueprint. Do not proceed if the approach failed. Copy the verified first image to the neutral numbered path in O. Give the player only this fresh image, objective and recording rules. Have the player write 01a.txt and stop. Use `python3 "$S/seal.py" 01a` to preserve the original and open the socket. The player invokes the pad directly. When the player writes 01b.txt and stops, run the seal script with 01b to lock. Repeat the procedure with `python3 "$S/sites.py" -1 2` to inspect the first site and stage the next, through `-5 6`, then `-6` for the last inspection alone.
6. Stop the pad with the done marker in S. Verify the log and frame chronology before closing the QA client. The [run audit](audit.py.txt) and [timeline extraction](timeline.py.txt) include the site 5 filename exception for this specific run. For a static integrity check run `sha256sum -c SHA256SUMS` from this directory. No save is included.

## Verification notes

The local action log records whole seconds. An initial audit compared these to millisecond lock times and flagged same-second reads at sites 2, 3, 5 and 6. I checked the preceding boundary snapshots, literal commands and query response times. Each of these reads followed the lock. The audit checks the exact sequence of player inputs, disallows operator commands between the starting frame and last action, and resolves same-second entries against the timed boundary snapshot before the first post-play read.

Two world creation transitions timed out at the bridge. The title flow waited for the new screens without repeating either click. Preflight and player actions then completed. The local sound system was unavailable. Close reported success and the game saved all dimensions. The bridge warned about releasing held inputs at shutdown after the save. The client exited with status 0. [Selected lifecycle lines](lifecycle.txt) use local time, UTC−06.

The operator scripts preserved here are the final copies. The explicit height check and extra settling for site 6 followed the site 5 preflight issue. The live audit uses the actual captured files, including the discarded frame. A fresh replay with a successful platform fill on site 5 should keep the ordinary filename 05.png and omit the exception and extra setup image. Do not force that failure.
