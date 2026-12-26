# Three Wards

[Village Studio](README.md) · [Design choices](citadel.json)

![Crown court in the Minecraft review world](crown-court.png)

The same village can have a Highland square court, a shorter River enclosure with copper lanterns, or a Crown court with inset corners and pointed roofs. Each enclosure has a north gate, a continuous wall walk and a final keep. The yards are open for later additions. These are flat-world design studies and have no biome or natural spawn registration.

## Tour

The checked-in design uses Terra's selections with the Highland and Crown frontages adjusted by hand. From the repository root with the [studio dependencies](../../scripts/underworks/requirements.txt), replay it offline in a new folder. To try a new `citadel` design, follow the [authoring guide](../content-authoring.md). Give each ward its own cap, crop and frontage.

```powershell
$env:COPPERMINE_OFFLINE = '1'
python scripts/author_content.py replay citadel --out .local/wards
```

For an isolated [native review](README.md#native-review) use Java 21 and the prepared Coppermine caches.

```powershell
.\gradlew.bat --offline -Pcoppermine -PcopperTests -Pwards -I gradle/village-pilot.gradle "-PvillagePack=.local/wards/compiled/citadel.zip" runGameTestServer
.\gradlew.bat --offline -Pcoppermine -PcopperTests -Pwards -I gradle/village-pilot.gradle "-PvillagePack=.local/wards/compiled/citadel.zip" runClient
```

Use a disposable superflat save named **Copperline Three Wards** with commands enabled. Run `/village_workshop_review display` then `/village_workshop_review view 107`. Append `back` for the reverse angle. Each visit places a plot once. Use a fresh save when changing the pack.

| Plot | Highland | River | Crown | Growth |
| --- | --- | --- | --- | --- |
| Keep | 0–4 | 36–40 | 72–76 | Great chamber, upper court, front turrets, rear towers, crowned donjon |
| Town hall | 5–9 | 41–45 | 77–81 | Council, arcade, records, bell tower, market |
| Barracks | 10–14 | 46–50 | 82–86 | Bunks, second company, quartermaster, watch post, drill yard |
| Mayor’s house | 15–19 | 51–55 | 87–91 | Town house, terrace, library, garden tower, formal grounds |
| Stables | 20–24 | 56–60 | 92–96 | Two stalls, four stalls, tack room, hay loft, paddock |
| Farm | 25–29 | 61–65 | 97–101 | House, seed beds, granary, orchard, irrigated estate |
| Defense tower | 30–34 | 66–70 | 102–106 | Lookout, wall walk, signal floor, upper gallery, beacon |
| Circuit | 35 | 71 | 107 | 24, 22 and 24 pieces around a keep |

![Highland market and town hall](highland-market.png)

## Wall kit

Each style has 14 finished 13 × 13 tiles and seven timber starters. The walk is at Y=6. All sockets face outward at edge midpoints and use `coppermine:curtain` with an aligned joint. For an open-ended run, try `/place jigsaw coppermine:citadel/river coppermine:curtain 4 ~ ~ ~` in a clear disposable plot. The command anchors a socket at the given height. Random growth can terminate at an open connection. For a closed perimeter, use the assembled circuit instead. The compiler rotates pieces and verifies both sides of every seam before adding the keep. The standalone five-stage tower occupies a larger 45 × 39 plot. Its compact network counterparts are the guard, bastion, fork, citadel and beacon tiles.

Timber starters use the same ports as plain, corner, junction, cross, end, gate and arcade. Upgrade a plain span to a buttress, gallery or guard tower. Corners become bastions, junctions become forks, crossings become citadels and ends become beacons. Gate and arcade upgrades retain their road openings. The weighted jigsaw pools use finished pieces only.

The pack contains 171 structures and three pools. Alongside it are 105 stage plans, 42 wall transitions and three circuit layouts. Digests cover decompressed NBT. The plans describe retained cells, removals, placements and block counts for future renovation work. Counts include technical blocks and both halves of beds. They are not survival recipes. A live builder would still need to reconcile player edits, inventories and terrain before applying anything. No quests or autonomous construction are active here.

## Verification notes

The Python checks trace a two-block-high route across each deck and compare upgrade sockets. The GameTest loads all plots and tiles, checks the approaches, samples the deck centers and requests vanilla jigsaw generation from each pool. These tests do not establish NPC navigation on ladders or routes for mounted horses.

During the December 15 review, the camera reached distant plots before the client had drawn all chunks. The resulting images showed missing wings even on valid templates. Allow several seconds after a teleport and inspect the frame before treating gaps as geometry defects. The captures predate the final crossbeams under Crown spires.
