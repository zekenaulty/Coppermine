# #300: how long a Wilds search takes, before and after

Gate founding against `/coppermine rtp home preview`, timed with `tools/mcbotty/scenarios/wilds_search_times.py`. "Before" is main at `7e3a569c` plus the new log line (`9796e661`). "After" is `92124508`. No placement rule was removed or loosened.

Setup: a disposable dedicated server over loopback, one client, a new world per row, 4 cores shared with a software-rendered client. Compare the columns with each other. Real play will have different absolute times.

## Same destinations

Destinations are normally random. For this comparison only, both builds got the same fixed list, so each row searches the same land. That patch isn't in the PR.

| Seed | Search | Before | After | Home |
| --- | --- | --- | --- | --- |
| 299 | Gate | 145.8 s | 57.5 s | Same |
| 299 | Preview 1 | 118.4 s | 62.8 s | Same |
| 299 | Preview 2 | Timed out at 300 s | 62.2 s | Found only after |
| 299 | Preview 3 | 112.6 s | 61.2 s | Same |
| 7 | Gate | 86.6 s | 55.6 s | Same |
| 7 | Preview 1 | 234.5 s | 196.7 s | Same |
| 7 | Preview 2 | Timed out at 300 s | 238.7 s | Found only after |
| 7 | Preview 3 | No result | Timed out at 300 s | |

- Wherever both builds found a home, it was the same village and the same clearing.
- Seed 7's third preview has no "before" result, because a zombie killed the waiting player at 161 s and that cancels a search. The scenario now protects the player.
- A preview can still time out.

## Random destinations

These ran first. The two builds searched different land, so the preview columns don't compare like with like.

| Seed | Gate before | Gate after | Previews before | Previews after |
| --- | --- | --- | --- | --- |
| 299 | 115.4 s | 71.1 s | 161.6 s, 59.6 s | 254.9 s, timed out |
| 7 | 87.5 s | 64.5 s | 134.6 s, 286.9 s | timed out, timed out |
| 2026 | 61.4 s | 46.2 s | timed out, 122.9 s | 234.1 s, no village after 226.0 s |

Here 5 of 6 previews succeeded before and 2 of 6 after. That is why the fixed-destination runs were made; they don't show the new build doing worse on the same land.

## Prepared clearings

With `reserveSize = 2`, the player waited in the Hub until one clearing was ready, then used the gate.

| Seed | Preparing in the background | Using the gate |
| --- | --- | --- |
| 299 | 25.1 s | 2.0 s |
| 7 | 50.0 s | 2.1 s |

Only gate founding uses prepared clearings. A preview always searches fresh land.

## Where the time goes

Totals over all the fresh searches above, leaving out the interrupted one. Up to four candidates load at once, so loading adds up to more than the elapsed time.

| | Gate before | Gate after | Preview before | Preview after |
| --- | --- | --- | --- | --- |
| Searches | 5 | 5 | 11 | 12 |
| Elapsed | 497 s | 295 s | 2,131 s | 2,547 s |
| Candidates per minute | 8.7 | 14.9 | 9.3 | 14.0 |
| Village starts loaded, and time | 71, 971 s | 20, 287 s | 280, 2,752 s | 126, 1,105 s |
| Villages loaded, and time | 20, 374 s | 18, 450 s | 69, 1,162 s | 124, 2,106 s |
| Clearings loaded, and time | 100, 609 s | 75, 288 s | 973, 4,179 s | 1,565, 5,757 s |
| Checking loaded land | 1.1 s | 0.9 s | 6.2 s | 9.8 s |

Generating land is nearly all of the wait. Previews take longer than the gate because they need a 48×48 clearing 49 blocks tall, against 25×25 and 18, so many more clearings are generated and refused.

Most common refusals, as totals:

| Reason | Gate before | Gate after | Preview before | Preview after |
| --- | --- | --- | --- | --- |
| No village there, found by generating it | 51 | 0 | 204 | 0 |
| No village can start there, found without generating | | 53 | | 466 |
| Overlaps another structure, after a full load | 42 | 14 | 448 | 468 |
| Overlaps another structure, from land already loaded | | 48 | | 838 |
| Predicted below sea level | 86 | 38 | 598 | 865 |
| Overlaps the village or world border | 39 | 32 | 424 | 810 |
| Land not proven untouched | 0 | 0 | 393 | 427 |
| Previously generated land | 0 | 0 | 210 | 228 |
| Changed after generation | 19 | 17 | 128 | 406 |
| Occupied | 1 | 4 | 128 | 346 |
| Too steep, wooded or wet | 28 | 33 | 28 | 60 |

[report.json](report.json) has every search with all its refusals.

## Is the village shortcut safe?

A separate build generated every candidate anyway and compared the result with the shortcut's answer. They agreed on all 151: 115 with no village and 36 with one. The check runs on the server thread. It took 15 ms at the median and 126 ms at worst, and 4 of the 151 took over 50 ms, which is one tick.

## Not covered

- Real network delay, several players searching at once, and hardware like a player's.
- Seed 2026 with fixed destinations or prepared clearings.
- **A server hang on stopping.** Once, on the "before" build, the server was stopped about two seconds after a preview finished and never exited. The server thread was still looping in Minecraft's `ChunkMap.processUnloads` 90 minutes later. While a chunk is still being generated, its unload puts itself back on the queue, and stopping empties that queue with no time limit. This PR doesn't change that. The timing runs now wait 20 seconds before stopping.
