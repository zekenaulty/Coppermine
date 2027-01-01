# Workshop Service delivery checks

Directed engineering for [#971](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8282222948). Keep these results separate from first encounters. No player discovery, advancement, specialist credit or downstream use is inferred.

## Reproduction

Three new disposable singleplayer worlds. Normal profile, Survival, seed 971805, GUI scale two, advancing game time. Use the locked runtime and Java 21. For the two candidate runs, put [DispatchShop971.java](DispatchShop971.java) and [DispatchVoice971.java](DispatchVoice971.java) in an isolated temporary `cue-qa` directory. Set `H` to its parent and use [cue-qa.gradle](cue-qa.gradle) with Gradle's `-I` only for the QA JAR. Neither fixture ships. The input traces retain commands, pointer events, key events and image identifiers. Selected frames are included. Server logs contain the fixture readings. Narration logs capture changes to the actual Service screen's `getNarrationMessage()` after render. These are the strings supplied to Minecraft's narrator. Audio playback was not tested.

The commands staged terrain, location, access conditions, completed south-facing Tier III sites, registration, drives at 64 RPM, materials and inventory pressure. The fixture applied individual setup actions where they needed no confirmation. The client confirmed the two Mixer connections. Job selection, Service, Refresh, and the first sheet collection used client controls. Depot staging below exercises outlet handling independently of the production rate. The two timing runs are separate. Frame times, server samples and narration capture times can differ by a few ticks.

## Reproduction on released #982

The [original fixture](https://github.com/zekenaulty/Coppermine/tree/42c60462974fe8657ffef0d97bfb706a26a39dd1/docs/evidence/dispatch-971-press-barrels-refresh) ran with its [QA digest](base/qa-jar.sha256) before edits. An ingot became [one sheet](base/beforeStore.png). At tick 1660 the server had that sheet in the player's inventory and the shared barrel was empty. [Opening](base/open.png), [early Refresh](base/early.png) and [late Refresh](base/elapsed.png) all said “No delivery observed”. [Inputs](base/inputs.jsonl) · [server](base/server.txt).

## Candidate comparisons

| View | Inputs | Server | Narration | QA JAR digest |
| --- | --- | --- | --- | --- |
| 854 × 480 | [Actions](compact/inputs.jsonl) | [Readings](compact/server.txt) | [Status](compact/narration.txt) | [Digest](compact/qa-jar.sha256) |
| 1280 × 720 | [Actions](wide/inputs.jsonl) | [Readings](wide/server.txt) | [Status](wide/narration.txt) | [Digest](wide/qa-jar.sha256) |

Tested [`a6b7a1db716408bd5e977032c4c50ad4670dfdff`](https://github.com/zekenaulty/Coppermine/commit/a6b7a1db716408bd5e977032c4c50ad4670dfdff) on [`5c1b9b7fb3330493ad0379af21f9f58bb2f55eb7`](https://github.com/zekenaulty/Coppermine/commit/5c1b9b7fb3330493ad0379af21f9f58bb2f55eb7). The client used the candidate production sources. The mixed-result assertion was added to the server test source set separately. [Focused checks](checks.txt) exercise states that cannot all be sampled through the UI, including zero whole ticks, expiry, lock revalidation and simultaneous acceptance and refusal.

| Check | Compact | Wide |
| --- | --- | --- |
| Sheet collected first | [Backpack](compact/collected.png) | [Backpack](wide/collected.png) |
| No reading on open | [Open](compact/open.png) | [Open](wide/open.png) |
| Early Refresh, no transfer | [51 ticks](compact/early.png) | [64 ticks](wide/early.png) |
| Later Refresh, no transfer | [200 ticks](compact/elapsed.png) | [200 ticks](wide/elapsed.png) |
| One accepted and a later refusal | [92 ticks](compact/mixed.png) | [102 ticks](wide/mixed.png) |
| Full barrel | [Refused](compact/blocked.png) | [Refused](wide/blocked.png) |
| Made room mid-check | [Cleared](compact/cleared.png) | [Cleared](wide/cleared.png) |
| Lock applied before reporting | [No counts](compact/locked.png) | [No counts](wide/locked.png) |
| Unlock starts a check | [Open](compact/unlocked.png) | [Open](wide/unlocked.png) |
| Golden Sheets selected | [New job](compact/goldReviewDone.png) | [New job](wide/goldReviewDone.png) |
| Copper Sheets with room | [Two accepted](compact/accepted.png) | [Two accepted](wide/accepted.png) |
| Mixer street barrel | [First](compact/mixFirst.png) and [next](compact/mixNext.png) | [First](wide/mixFirst.png) and [next](wide/mixNext.png) |
| Sawmill rear barrel | [First](compact/sawFirst.png) and [next](compact/sawNext.png) | [First](wide/sawFirst.png) and [next](wide/sawNext.png) |
| Building boards job change | [Project Table](compact/drawerReviewDone.png) | [Project Table](wide/drawerReviewDone.png) |
| Drawer stock | [Second page](compact/supply1.png) | [Second page](wide/supply1.png) |

The pressure case staged 63 sheets in the shared barrel with every other slot full. Two staged sheets on the Depot left one there after the barrel reached 64. The next check saw only refusals. Moving the 64 into player inventory let the last sheet through. An interval can include a refusal and a success in either order. It cannot establish whether a fault is still present. A fresh check with two more staged sheets showed two accepted with no further blockage. The output barrel then held three and the player held 65 including the originally collected sheet.

The Mixer received one Sand, one Gravel and one Clay Ball. The street barrel accepted two Dirt. The Sawmill received an Oak Log and the rear barrel accepted one stripped log. A second Oak Log on Building boards yielded six planks. One remained at the rear. The reading for the Project Table counted five. Drawer availability was measured separately from this transfer. An idle later check did not recount stock.

See the arrival of five [compact](compact/boards1.png) and [wide](wide/boards1.png). The world was loaded and controlled. No claim about independent play or while-away behavior.
