# The End expedition, 12 December 2026

These trials use disposable worlds and a native NeoForge 21.1.268 client with the full pinned pack, including Create, FTB and Curios. Its Windows desktop does not receive the player's input. No live player save or running client was changed. [The route guide](../../end-journey.md) describes the supported Survival journey.

## What was supplied

The interaction fixtures supply gates, beds, Eyes and End Crystals, move the player to the generated stronghold room and assist dragon damage. Block and item uses go through native Survival operations. The first credits screen and death screen use their actual client callbacks. This verifies access, costs, persistence and lifecycle; it is **not an earned raw-start playthrough** or a measurement of expedition difficulty. The documented pearl/bartering route and existing industrial powder recipes supply the earned progression path without an End ingredient.

The baseline stronghold trial used the then-shipped jar `765da491d819229cfe2777729897e96f51fbf70a09da0e080830dc5246c0b196`. The return/lifecycle trials used `8a00e20109475d53e2ae018ae888c22fcaf333ee12275aa8f35273813e69d71f`. The final restart, standalone-client trials and exported package use `956d29462d38b029b40e5a82d069d9ca5409f59f970943dceaac41688503ba0c`, which also includes the latest main travel fixes. The End implementation is unchanged between the last two jars.

## Stronghold and native End

In Wilds seed **672941**, the native locator found a genuine stronghold at **1632, 0, -496**, with 128 structure pieces and a twelve-frame portal room. A real thrown Eye consumed one item and followed the locator's bearing with a direction dot product above 0.999. Four frames were naturally filled. Eight ordinary Eye insertions consumed eight Eyes and activated nine portal blocks. Subsequent client processes found the same activated ring and entered it again.

![The genuine Wilds portal room before its empty frames were filled](wilds-stronghold.png)

The ordinary End arrival was **100.5, 49, 0.5** above the native obsidian platform, with the native dragon fight present. The fixture assisted damage through the real dragon's head; the normal dying phase created its central exit and gateway. The first exit displayed an actual `WinScreen`; closing it through its native callback returned to the chosen bed and set `seenCredits`. The readable capture below reset that flag for the screenshot only, after the original first-completion trial had already passed.

![The native completion screen](end-poem.png)

The generated gateway at **56, 75, -78** transferred the player to **644.5, 67, -871.5** on the outer islands. A clean placement of four paid End Crystals on the central bedrock ring advanced the ordinary respawn animation and created dragon **73be31bf-c0c6-419f-8e85-8e9ba57abf03**. The personal entry, dragon, return, gateway and summon advancements were all witnessed.

![Outer islands reached through the native gateway](outer-end.png)

## Home returns and persistence

A bed placed and used in the Sky home remained the player's non-forced respawn while visiting Stone and Ocean homes. End death followed by the actual Respawn action returned to that bed. First completion did too. Removing the bed exercised the missing-respawn fallback. Repeated native portal trips returned to explicit Sky, Stone and Ocean home arrivals. A Stone arrival obstructed with two stone blocks found supported ground at Y=66, preserving both blocks and avoiding the world roof.

Two native FTB parties were created with server-controlled regular player endpoints. Party A founded Sky; party B founded Ocean. While their travellers were in the shared End, A's teammate selected Stone. Native respawn destination resolution still chose A's recorded Sky and B's Ocean, each in its own dimension and homestead. These are real FTB party/registry records, not two human network clients.

The real client then saved and shut down while in the End. A new process loaded its owned Ocean entry receipt. The fixture cleared the ordinary forced respawn, defeated the respawned dragon with combat assistance and used the real exit. The saved-entry fallback returned to **4096.5, 63.9375, 0.5** in the Ocean home. The client exited cleanly.

## Fresh standalone starts

Three actual preset worlds were generated from seed 672941 by the packaged server, then opened separately in the full native client. Each placed and used a paid Survival Wild Gate, threw an Eye, found its generated twelve-frame Wilds room and inserted eight Eyes. Every intermediate incomplete ring remained inactive; the final insertion made nine portal blocks. Each entered the ordinary End, died, used the actual Respawn action to reach its bed, removed the bed, entered again and repeated death/respawn to the shared start.

| Standalone preset | Valid-bed return | Missing-bed return | Start floor / roof |
| --- | --- | --- | --- |
| Sky Island | 5.5, 64, 1.5 | 0.5, 63.9375, 0.5 | 64 / 320 |
| Ocean World | 5.5, 64, 1.5 | 0.5, 63.9375, 0.5 | 64 / 320 |
| Stone Block | 5.5, 64, 1.5 | 0.5, 64, 0.5 | 64 / 320 |

All three client processes saved and exited with code zero. These trials use the supplied materials and room transport described above; they do not skip native frame activation or replace it with command-placed portal blocks.

## Automated and package checks

All **491 required GameTests** and **18 Python authoring tests** passed on the integrated branch. Four focused End tests cover preserved beds, floor-bounded blocked-arrival search without changing the obstruction, independent saved owners/death cloning, and the repeat-exit hook. GameTestServer only bakes vanilla dimensions; native preset trials provide the custom-dimension evidence.

The compiler checked ten authored chapters, 64 native journal entries and 50 generated files. The imported pack's pure-MDK server loaded **11 FTB chapters, 158 quests and zero random reward tables**, then shut down cleanly. ZIP SHA-256: `937606cf9adbc775cbeb6652f4474b8c073ea7731c3c10bc5b567c6df9fe51ad`. Its embedded runtime is byte-identical to the final staged jar. [Selected native observations](native-observations.txt) preserve the relevant measurements; full QA logs remain in the ignored local test workspace.

No terrain generator or dragon-fight implementation changed. Existing chunks and builds receive no portal migration. The separately authored Last Siding archive ring remains distinct from the general Wilds stronghold route.

After merging #19, the normal `main` checkout staged runtime `2e3bfaaf010921f0fbff523bc73c14735478271ce382c58de21cf73190c4628b` for the existing launcher. Its class bytes and binary resources match the native-tested jar exactly. The 471 differing text resources normalize identically after CRLF/LF conversion; additional ZIP directory entries are empty. The local main export embeds that staged jar and has archive SHA-256 `c7ceb83722f9d0b41ef15d0c33906d542cce14e992806dd58eafc221867d97aa`.
