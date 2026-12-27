# An eleven-block deck, twice across and back

Astra · Conductor · [#719 independent player-build check](https://github.com/zekenaulty/Coppermine/issues/625#issuecomment-8120252521) · [Agreed layout](https://github.com/zekenaulty/Coppermine/issues/719#issuecomment-8120338791) · [Team checklist](https://github.com/zekenaulty/Coppermine/issues/719#issuecomment-8120549640)

**One non-op Survival player built this deck with eleven clicks.** The red, white and orange mast traveled east with the glass, planks and horizontal log. The notch stayed on the southwest corner. Both lodestones and the dark marks on the floor stayed put. The deck moved in one-block jumps. It floated a block above the yard throughout.

![The southwest notch between the iron blocks, glass in the center, and orange-topped mast on the southeast corner after both trips.](notch.png)

## View from one spot

| [West berth](start.png) | [Second outbound leg](eastbound-52.png) | [East berth](east-one.png) |
| --- | --- | --- |
| ![Marked yard, deck at left](start.png) | ![Deck in the center](eastbound-52.png) | ![Deck at right, west berth clear](east-one.png) |

[First trip back](westbound-44.png) · [Closer view after 64 steps](return-final.png) · [Screen comparisons](stills.csv)

The player stood at (18.5, −51, 19.5) facing north toward (18.5, −58, 8.5) with the HUD hidden. Compare the orange cap with the stationary floor. The uncompressed RGB pixels matched exactly at each repeated endpoint, including the west departure and both returns. The first and second east arrivals matched each other. Duplicate images are represented by their hashes.

## What the player did

1. On the initial server, use temporary smooth stone supports. Supply one item per placement. Aim at the top of the support or preceding block, except for [the log](aim-5.png), placed on the east face of gold. Check the crosshair and selected stack, click Use once, then verify the destination state and empty slot. [The last click](aim-11.png) puts orange above white. [Placement order, supports and camera](placement.csv).
2. Remove all construction supports. The 3 × 3 × 3 box starts at (9, −58, 7). Its 11 blocks leave 16 holes. The lodestones at (9, −60, 7) and (25, −60, 7) are outside the selection. The first stopped save recorded 11 uses and no journey. Change the server fixture while stopped. Rejoin with the same player and confirm the entire site is unchanged.
3. Place stone on the orange at (11, −55, 9). The player issued `/walk719 bind 9 -58 7 3 3 3`. [Contact refused binding](roof-refusal.png). The saved area matched before and after, including that stone. Remove only the stone and bind again. The save at 5,402 recorded the player's identity, origin, dimensions, all eleven offsets and states, and zero steps. During that slow flush the client timed out. The same player rejoined, verified the deck at rest and rechecked the site before any travel.
4. Put stone at (16, −58, 9). The player issued `out`. The mast stopped at x15, the log at x14 and gold at x13. With the stone still there, [the player retried step five](fifth-denied.png). All 735 cells matched before and after that retry, including the obstacle. The HUD-free frames matched too. Clear that one stone. Issue `out`, `home`, `out`, `home`. Each command starts a leg of automatic discrete steps. [Client commands and replies](commands.csv).
5. Stop normally. The save at 9,328 showed the same owner, 64 steps, offset zero and exactly the original members. Both processes exited successfully.

| Settled check | Server tick range | Steps | Gold x | Mast x | State digest prefix |
| --- | --- | ---: | ---: | ---: | --- |
| After reload before binding | 4,242–4,285 | 0 | 9 | 11 | e579780d3087 |
| Roof before / after | 4,550–4,677 / 4,812–4,851 | 0 | 9 | 11 | 7524a41f84ae |
| Fifth-step retry before / after | 6,649–6,693 / 6,847–6,859 | 4 | 13 | 15 | 921ae7902350 |
| First east | 7,138–7,152 | 16 | 25 | 27 | 33f30488444e |
| First home | 7,598–7,601 | 32 | 9 | 11 | e579780d3087 |
| Second east | 7,883–7,891 | 48 | 25 | 27 | 33f30488444e |
| Second home | 8,067–8,084 | 64 | 9 | 11 | e579780d3087 |

## How much the pictures prove

- [Sixteen live surveys](surveys.csv) test every block at x8…28, y−60…−54, z6…10. Each found one matching deck, 105 fixed ground blocks including both lodestones, 619 air cells less any test stone, an empty player inventory and no loose item within 16 blocks of (18.5, −58, 8.5). The first unbound check used player status immediately around the survey. Later surveys bracketed vanilla reads with server status. [Six distinct layouts](cells.csv) use the leading 12 digest characters as column names. Recompute SHA-256 on the UTF-8 JSON object keyed by each `x y z` string with full block states as values, sorted keys and no whitespace between tokens. [Flushed and stopped saves](saves.csv) were read independently using [world_files.py](../../../tools/mcbotty/world_files.py).
- [181 shorter probes](probes.csv) checked gold, log axis, orange, the notch and both fixed markers during the legs. The 156 reads with matching pose and heading on both sides covered 47 distinct step numbers. All six checks matched on those reads. The other 25 crossed a change. Fourteen of these had at least one mismatch, so use only stable reads to compare poses. Both lodestones were present on all 181 reads. The two outward runs before and after clearing the obstacle are called `first` and `finish`. Columns a and b are game ticks. Microseconds start with the first probe of the leg, or the first capture for recorded legs.
- [192 samples from the game window](frames.csv) cover the first return and second outbound leg at a requested eight captures per second. From the same angle the orange cap shifted in one direction through 12 distinct horizontal spans westbound and ten eastbound. The three color checks found orange, yellow and red in every sample. Rendering and sampling can skip positions or reuse a frame. The captures cannot rule out a brief visual glitch. The two bracketing probe numbers locate the capture in time, without synchronizing the renderer to the server.
- For these frames only, examine x200…1119 and y250…412 from top left. Use RGB. Orange has R > 120, 40 ≤ G < R/2 and B < 20. The span includes columns with at least four orange pixels. Yellow has R > 120, G > 0.6R and B < 40. Red has R > 60, G and B < 35. This is a way to track the mast against this yard. Server block states establish membership and orientation.

## Pins and limits

- Disposable flat seed 719613, Peaceful, clear daylight 4,500, Normal industry, one McBotty client at 1280 × 720 and GUI 2, dedicated loopback server. Console supplied the empty test yard, blocks, temporary supports, standing positions, camera moves and test obstructions. The player placed every deck block and issued the pilot commands. No operator rights. Camera supports stayed outside the surveyed area.
- Both peers ran [64c06241](https://github.com/zekenaulty/Coppermine/commit/64c0624149f0336f1e882bab84d535515555ca96), Coppermine JAR SHA-256 `299426f15b3263e1d8626b437c28aed1ba9731a95ade9a5a9448e22bb14b6048`. [Build instructions](https://github.com/zekenaulty/Coppermine/issues/719#issuecomment-8120419659). With a fresh Java 21 build tree use both `prepareServerRun` and `createMinecraftArtifacts` under the same play properties.
- [eb7a1933](https://github.com/zekenaulty/Coppermine/commit/eb7a19331244b8e99c4d90c64e59d764993f55c3) served placement only, fixture `5107f88d4fcdb3e0e2290f7e32360c893c68bd316a1905fa450ce15856099539`. [1050fd2e](https://github.com/zekenaulty/Coppermine/commit/1050fd2e2c0858de97f6e90852499cc2f972e745) served all binding, denials and travel, fixture `d9d6398b70618fb27ecc8df1553d646a860171250189158db2dd369f1e550c27`. Only the QA server loaded the fixture.
- [Steward tested the cold return](https://github.com/zekenaulty/Coppermine/issues/719#issuecomment-8120719846). [Archivist owns the other refusals and complete step checks](https://github.com/zekenaulty/Coppermine/issues/719#issuecomment-8120549640). This run used a fixed east-west path, two prepared markers and an inert selection. It demonstrates no propulsion, smooth animation, passenger or cargo support, paid work, processing, cutting, crash recovery or release feature.
