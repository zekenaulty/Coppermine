# Astra islands and village revisions

New Sky and Ocean village islands use the approved [Astra plots](../astra/README.md) in ordinary play. Travel to a fresh village with the existing village bearing. Previously placed buildings stay as they are. The small, medium and large plans try to fit one, two and three estates respectively. If a parcel or path is blocked the generator skips it. Each estate faces a walkable spur to the original street system. Orchards, coppices, wells and farm beds occupy spare land.

The two worlds have six island designs. Sky has Goldstep Ridge, Cloudbow Hollow and Stormcomb. Ocean has Bluebell Head, Petalhook Bay and Gullgate Reach. Landforms grow from a nominal 38–48 block radius by nine blocks per size tier. Settlement shorelines follow the combined building footprint. The profile is stored with the terrain piece, so a later update can finish an island using its saved design. Older pieces retain the original terrain algorithm.

The three full castle towns remain available in the Creative tour. Stone, Wilds and dungeon sites retain their own generation. The island planner uses the smaller plots to stay within native structure reference and team-home clearances.

## First landfall and expeditions

With structures enabled, new Sky and Ocean starts use a compact village built around the original workshop. New standalone worlds place it during spawn creation. Hub gates reserve a plot per team and destination, wait for chunks and entities, check claims and the flat terrain, then verify the home and village before registering travel. Existing homes stay put. No login rebuilds the village.

The 69 × 69 green still sits in the same 95 × 95 terrain envelope. The world seed, the destination and the home coordinates select three distinct cottages, including one food trade and one industrial specialist. Sky adds a windmill, Ocean a shipwright's shed. One start in six also has a tower or ruin. These are saved native pieces. Keep the original `commons` for older starts.

The two 11 × 9 expansion plots south of the road are for players to build commissions. A completed project changes the island's shared village and district XP, using the existing eight-level commission rules. Leveling never replaces a player's work. The dimension and saved structure start identify the village independently of the meeting bell. When older bell records share the same village island, their public works combine once. Private reputation, paid commissions and active jobs follow the player on the next board visit. Ordinary off-island settlements retain bell-based registration.

Rebuild the green, cottages, landmarks, ten outlying structures and five loot tables with `python scripts/landfall.py` and nbtlib. The workshop clears terrain after village placement, so place buildings outside its footprint. Check the finished world as well as the component models. The original workshop clearing reached into the market awning even when the individual templates passed their collision checks. Test the approach, entire canopy, bell, expansion plots, pier and bearing after the last terrain pass. The review profile accepts `-PastraSurvey -Plandfall=ocean_world`, `sky_island` or `hub`. Views 8 and 9 exercise the hub gates, 10 and 11 inspect the start, 12–19 locate discoveries, 20 looks at the regional landmark and 21 runs the village status command.

Small and medium landforms use a deterministic sixteen-way draw. Four outcomes preserve wilderness, eight select treasure sites, two select a pirate encounter and two reuse actual Underworks rooms. Large landforms stay wild. Saved structures carry the chosen template and terrain flags. The island discovery GameTest checks the pool and both pirate circuits at every rotation.

## Repeat the second pass offline

Run these commands from the repository root with Python and nbtlib. They use committed decisions. All game resources are local and players need no provider account.

```powershell
python scripts/village_astra_revise.py --plans docs/village-studio/revision-2 --out .local/edition2
python scripts/village_astra_revision_test.py .local/edition2
.\gradlew.bat -Pcoppermine -PcopperTests "-PastraOverlay=.local/edition2" -I gradle/astra-review.gradle runGameTestServer
.\gradlew.bat -Pcoppermine -PcopperTests "-PastraOverlay=.local/edition2" -I gradle/astra-review.gradle runClient
```

The overlay is a candidate. The ordinary game uses the approved buildings. In a fresh Creative Superflat save named Astra with commands on, use `/astra crown washhouse` or `/astra highland barracks`. The revision changes entry structures, street lighting and displays. The script checks parent hashes and protects the original cell and resident data. Each future pass can replace the last pass's additions. It does not guarantee an improvement or automatically promote the candidate.

## Author another revision

Only the authoring commands make paid calls. With OPENAI_API_KEY configured, a new revision runs eight sequential GPT-6.3 Astra extra-high batches, each capped at 12,000 output tokens. Use a new plans directory. Supply the same feedback and parent to the offline builder. A receipt without a completed response must be reconciled before retrying.

```powershell
python scripts/village_astra.py revise --parent .local/edition2 --out .local/plans3 --feedback "Keep the barracks entry low and improve night visibility."
python scripts/village_astra_revise.py --parent .local/edition2 --plans .local/plans3 --out .local/edition3 --feedback "Keep the barracks entry low and improve night visibility."
python scripts/village_astra_revision_test.py --parent .local/edition2 .local/edition3
```

The model receives measurements, design data, trade links, prior decisions and review notes. Screenshots are for human comparison. The six island profiles came from one additional Astra call capped at 9,000 output tokens. The script `scripts/village_astra_islands.py` reuses the matching committed receipt and output. The lane and green templates rebuild with `python scripts/village_astra_lanes.py`.

## Native review

Run `.\gradlew.bat -Pcoppermine -PcopperTests -PastraSurvey -I gradle/astra-review.gradle runClient` for the isolated survey profile. In its disposable Creative hub world named Astra Isles with commands on, use `/village_workshop_review view 0` for Sky or `/village_workshop_review view 1` for Ocean. Indices 2–5 visit open landforms, 6–7 visit more villages. These review commands are excluded from the release jar.

The native island comparison exposed two issues a plot preview missed. Protecting a rectangular deck left broad empty corners, so the planner now places gardens only within unused ground after paths are reserved. The original birch and diorite village palette also stood out beside the workshops. Sky now retains oak plank walls and uses spruce trim and stone bricks. Allow distant chunks to load before comparing the same seed and camera position.

## In-game views

![Goldstep Ridge with two Astra plots, orchard and allotments](goldstep.png)

![An open Ocean landform at Petalhook Bay](petalhook.png)
