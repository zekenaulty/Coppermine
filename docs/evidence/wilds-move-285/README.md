# Wilds move and undo with two players · #285

A requester standing inside the moving base should keep their place just like a teammate. The old completion path carried them, then sent them home again. That second trip also replaced their forced respawn and view. The repair decides who will be carried immediately before each swap. An outside requester still travels to the entrance after success.

## Reproduce the control

Use disposable loopback QA with two graphical McBotty clients. This is separate from the [offline teammate cases](../home-move-285). Start from a stationary, stopped fixture, never a played save. Match one build on all three peers except for the explicitly instrumented search below.

1. Use Survival, Peaceful, a hub world with structures and seed 299, distance 3 for view and simulation, ordinary watchdog, 20 ticks per second and four logical server processors. Form an FTB party and found a Wilds home. Give only the requester operator permission. Our stopped tick 6,307 fixture had arrival and center (17393, 67, −323). Each search uses random starting points.
2. Relative to that center, put a barrel at (+6,+2,−6) with 29 copper ingots in slot 4 and 7 diamonds in slot 9. Put a stripped oak log on the Z axis just east. Stand on a solid pad at (+5.5,+2,−7.5) and (+8.5,+2,−7.5), with forced respawns on those blocks. Keep 11 and 17 bricks in slot 7. Claim the center column, its eastern neighbor and one column west and south, without force loading.
3. Record the live players, address, all intersected claim columns and stock. Ask for `/coppermine rtp home move`. Check that the prompt alone leaves players and undo unchanged. Confirm once. Poll both clients and the server. Wait for a terminal result. Verify the source before considering a retry. Keep the destination cold.
4. On success, retain an exact copy of the undo data. Compare claim offsets, translated markers, both respawns and feet. Check the registry after an acknowledged ordinary save. Disconnect, wait for a quiet server, stop normally, then compare both complete regions to the snapshot. Each spans 48 × 49 × 48 blocks. The old address should have the snapshot's destination terrain, the new address the original base. After undo each site should match its own original snapshot.
5. Reopen separate byte-checked copies of the stopped move. Match player records, claims, stock, undo and address at login. Move Alpha from the entrance to (26566.5,75,3509.5) for the inside control, or (26588.5,72,3509.5) for the outside control. Set Alpha's view to yaw 0°, pitch 28° and forced spawn to (26566,75,3509) at 37°. Use `/coppermine rtp home revert`, check the prompt and confirm once. Check live clients, saved players and both sites again. For the outside control change only Alpha's starting feet.

## Searches

[Two stock attempts](stock.json) expired after 299,961 and 311,523 ms. All 71 paired position checks per attempt found both players at the source. Address, inventory slots and counts, respawns, claims, markers and absence of undo were unchanged. The [first search](search-1.png) completed 42 clearing loads and the [second](search-2.png) completed 35. The longest independent clock response took 11.28 s on the retry. A sample during the delay was in vanilla vault chunk access. These trials do not establish a general stall rate.

For the successful timing control we used another copy, set `randomTickSpeed 0` and `doMobSpawning false` before login and observed search stages on the server. The [archive comparison](archives.json) lists the four differing class entries. Ordinary eligibility, resident checks, timeouts and ticket limits remained active. The observer and different world rules limit timing comparisons.

The [trace](trace-1.json) records eight starts, eight village phases and eight home phases. The move succeeded after 199,946 ms, from (17393,67,−323) to (26561,73,3517), beside the bell at (26685,66,3567). Both sites matched the snapshot after stop at tick 13,687, including all seven block entities. Three claims moved. The armor travel counter advanced from 1 to 2. The five loose seeds in the snapshot had only 143–148 ticks of life left. None remained at shutdown. We did not track those items individually.

Run `python3 timing.py` here to replay the village deadlines against the recorded readiness times. Four villages settled. Starting their 1,200-tick clocks as soon as terrain was ready would leave margins of −3, −138, −174 and −142 ticks. Since expiry precedes validation, the winner would need to finish at least 143 ticks earlier. Earlier tickets might change completion times. This calculation holds those times fixed. No search timing was changed.

## Undo on independent copies

[Live and saved results](undo.json) use the same moved fixture. Bravo started at (26569.5,75,3509.5) and returned to (17401.5,69,−330.5). Alpha's in-site start was (26566.5,75,3509.5). The outside control starts on sand at (26588.5,72,3509.5), beyond the site's eastern edge at x = 26584.

| Build and requester | Alpha's feet after undo | Forced spawn and angle | Stopped tick |
| --- | --- | --- | ---: |
| [Stock, inside](stock-undo.png) | (17393.5,66.9375,−322.5) | (17393,67,−323) 0° | 17,321 |
| First fix, inside | (17398.5,69,−330.5) | (17398,69,−331) 37° | 19,403 |
| [Revised, inside](inside-undo.png) | (17398.5,69,−330.5) | (17398,69,−331) 37° | 19,377 |
| [Revised, outside](outside-undo.png) | (17393.5,66.9375,−322.5) | (17393,67,−323) 0° | 17,626 |

The extra “Home in the Wilds” appears in the stock and outside cases. The inside repair preserved Alpha's 0°/28° view. Each run restored the original claim pattern, left all 16 destination columns free and consumed the undo. Both saved sites had zero differing block states or block entities. Inventory slots and the shifted barrel and log matched. These results cover forced respawns and a two-player party. They do not establish behavior for a bed or an offline teammate.

## Fresh searches after the repair

All peers used the revised build and the two diagnostic world rules, without the search observer classes. On a clean copy of tick 6,307, set Alpha's forced spawn angle to 37° before requesting the move. The [first two searches](first-fixed-searches.json) timed out after 304,064 and 313,436 ms. No move was committed. Both players stayed at the source on 70/70 and 69/69 paired samples. The retry included a 10.57 s clock reply. Two samples during that delay show a vanilla vault ticking through block-entity updates into synchronous chunk access. A separate monitoring lock delay between the two runs is excluded.

At shutdown tick 23,270, all 112,896 source states and seven block entities matched the pre-launch fixture. Positions, inventory slots, marker, claims, address and absence of undo matched. Alpha still had the 37° forced spawn. The fixture's armor had no equipment IDs before login. IDs are assigned independently on each copy. Comparing each running player's complete item data against their own stopped records, including the equipped belt, found no differences.

A [separate copy](second-fixed-searches.json) timed out after 308,032 ms. All 71 paired checks showed both teammates at the source. After verifying the refusal and unchanged custody, a normal retry [moved the base](moved.png) after 165,049 ms. All 38 paired checks found both players present. The destination was not preloaded. No fixed search anchor, private server classes or altered deadlines were used in this run.

The [records for both successful moves](moves.json) include positions, respawns, inventory slots, claims and saved comparisons. In the revised run, the home moved to (24257,69,−3795), with a bell at (24110,66,−3786). Both players translated by (+6864,+2,−3472). Alpha arrived at (24262.5,71,−3802.5) with the same −30°/26° view and a forced spawn at (24262,71,−3803) at 37°. Bravo remained three blocks east. Every inventory component matched except the travel counter on each equipped armor piece, which advanced from 1 to 2. No loose items were in this snapshot. At stop tick 17,602, both complete volumes and all block entities matched. The original 16 columns were free and the translated three claims were present.

On an exact copy of that stopped world, both players rejoined with the same stock, feet, angles, spawns, claims, address and undo. Without repositioning either player, [one confirmed undo](round-trip.png) returned both to the starting positions and views. The three original claims returned and the other site was free. The undo was gone. The stopped comparison at tick 21,006 matched both complete regions again. See `sameBuildRoundTrip` in [undo.json](undo.json).

These comparisons describe the two stopped snapshots. Loading the vacated area before undo can change the terrain below its floor, as [the separate gravel investigation](https://github.com/zekenaulty/Coppermine/issues/745) shows.

Only the travel decision changed. These results do not guarantee that a new random search will find a destination before its deadline.

## Revisions

Each row gives a source commit and SHA-256 of the mod jar loaded by both clients and the server. The instrumented server exception is recorded above.

| Case | Commit | Jar |
| --- | --- | --- |
| Stock | `93dbd3df52da904ec117941215fc1353ebfea7da` | `4993122e46e77a6f6712aca9b4f22b74bbd910f2575a6b3d105452aa3c5ff341` |
| First fix | `0467af28d4abf130c68e50e0456a778f33715c86` | `149e5fa41b10004ccdecf1fd4fdcf0ff770cc35c56d1b60153d164a4573621f8` |
| Revised | `002f24ba9f1aabd0f4ae7caf2cb515a672e99687` | `c925a3544920ec6070758e97396460d9143256f2bd96f736d902fe39b80496d6` |
