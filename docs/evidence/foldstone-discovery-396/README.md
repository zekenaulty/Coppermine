# Can I find the grain I just caught? (#396)

## What failed on Normal

After a first paid hand sift the player knew the item's name, **Foldstone Grain**. In the ordinary quest book, Ctrl+F still showed [no matches for Foldstone](base-06-found.webp). Searching for [Two threads](base-07-original.webp) found the completed card. Opening it gave the fitting recipe but no lead to the barrel. This isolated a search and directions problem. The same player could [click a fresh invitation](base-12-chat.webp), [enter](base-14-gallery.webp) and walk back out. An earlier click after the offer expired left the player outside.

The baseline used `d26db8d9cd397a9b1d5ad2dfae433710d78f82af`, release JAR SHA-256 `8829905c774ba7c6008c6cc13881da068840d498b1e89ee37a475235b1fc1091`.

## Same query, one rinse apart

The candidate used `49ac0223cb88355a8017d4b3d8d62ff74452babe`, release JAR SHA-256 `e500e864c71dd289e7f5c69251c9aa79b49034584c7c75624ac0ef00f2a97651`.

| Before the find | After the find |
| --- | --- |
| ![The Foldstone query returns an empty list](normal-01-hidden.webp) | ![The same query finds Two threads, one Foldstone Grain](normal-03-result.webp) |

[Ada's message](normal-02-sift.webp) gave the search term. Clicking the result opened [the completed card](normal-04-card.webp). The fitting recipe comes first. The optional lead, both hands, crouch-use, aim, chat, 15-second limit and return directions fit in the first view. The four copper nuggets arrived automatically. The card has no claimable reward.

With both hands empty, the player faced the stocked barrel, crouched and used it, opened chat and clicked [Step inside](normal-06-invitation.webp). The client changed to `coppermine:fold_gallery`. [The entry reading](normal-07-inside.webp) showed 23 gravel. Walking backward to the near light [returned to the Overworld](normal-08-return.webp). The server still reported 23 gravel in slot 0. The visit preserved every carried count.

## Four separate worlds

| Book selected by FTB Quests | Before sift | Clickable result | Walked out | Copper nuggets | Barrel gravel |
| --- | --- | --- | --- | ---: | ---: |
| Normal · `quests` | Hidden | [Found](normal-03-result.webp) | Yes | 4 | 23 |
| Easy · `quests-easy` | Hidden | [Found](easy-03-result.webp) | Yes | 4 | 23 |
| Expert · `quests-expert` | Hidden | [Found](expert-03-result.webp) | Yes | 4 | 23 |
| Extreme · `quests-extreme` | Hidden | [Found](extreme-03-result.webp) | Yes | 8 | 23 |

Every player began with a Fiber Mesh and 12 cobblestone. Each kept the mesh and eight cobblestone and gained one grain, one andesite and one iron nugget. **Why eight copper on Extreme?** [This rinse](extreme-02-sift.webp) also rolled a mining pocket. The receipt lists four extra copper nuggets separately from Ada's single payment. The bonus is random. The final payment check accepted all four saved receipts and rejected an extra four nuggets added to each in memory.

The three other runs matched Normal pixel for pixel in the result title area (380 × 30 at 450,274) and the card body through the lead (435 × 369 at 420,187). [Selected frames and game ticks](frames.json) and [profile selections, input events, chat and inventories](reports.json) accompany the lossless captures.

## A reason to come back

A second fresh Normal run saved and quit after the first visit. The [earned result](replay-again-03-result.webp) remained searchable after rejoining. This time the player opened the same barrel normally and shift-clicked in [the eight remaining cobblestone](replay-deposit.webp). The next invitation led to [a second bay and a new reading](replay-again-07-inside.webp). The 23 gravel stayed on the left. The eight cobblestone appeared on the right. After walking out, both stacks were still in the barrel and the player had spent nothing else.

[Stopped-save readbacks](saves.json) compare each player's saved inventory in `level.dat` and the matching player data file with the final carried totals. The source block in chunk (0, 0) retained the expected items. All five worlds had the same quest ID in the team's completed set. World time and the chunk's last write can differ even after clean shutdown. These are clean saves only.

## Repeat the check

Start at the title screen with a fresh disposable McBotty client. These runs used English, 1280 × 720, GUI scale 2, default key bindings, NeoForge 21.1.268, FTB Quests 2101.1.39 and the patched MineClient Bridge 1.1.8+drag1 with isolated input. The [scenario](../../../tools/mcbotty/scenarios/foldstone_discovery.py) creates a new Superflat world with seed 396. Commands set the profile and fixture, position the player and read stock. Changing industry profile requires a save and rejoin. The query comes from unsent chat through the virtual clipboard. Inspect the frames for text and the entry reading.

```sh
python3 tools/mcbotty/scenarios/foldstone_discovery.py --game-dir runs/qa-client-NAME --evidence .local/discovery/normal --profile normal --revisit
```

Use separate evidence directories for `easy`, `expert` and `extreme`. Omit `--revisit` for a single visit. The four first runs preceded the optional second visit and stricter receipt checks. No quest ID, advancement grant or entry command was used. This covers single-player discovery and the read-only gallery. Multiplayer, migration from older books and writable rooms require separate checks.
