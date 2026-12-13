# Equipment qualification, 12 December 2026

The disposable NeoForge 21.1.268 survival client loaded Create 6.0.10 and Curios 9.6.1. It used its own world, game directory, Gradle output and immutable Copperline jar. The player's live game and save were untouched.

Ordinary harness controls climbed 9.54 blocks, cruised 14.66 blocks, held altitude with zero observed drift and descended 10.75 blocks. Exhausting the spring released flight permission and applied Slow Falling. Chest armor remained equipped. Create's `GogglesItem.isWearingGoggles` returned true for goggles in the Curios Head slot.

Native transitions into `mycraft:home_sky`, `mycraft:home_ocean` and `mycraft:home_stone` released the old controller. Fresh activation climbed, cruised and hovered in a cleared test space in each world. Hover drift was zero throughout. This covers dimension lifecycle and ordinary movement, not a long expedition or multiplayer latency trial.

The images show the wearable model and real Curios inventory. The dimension-test jar SHA-256 is `706e5888bc809a7363de29db7549f4b29e82d8f895fe01f53b8e4b1242fb5003`. Subsequent changes restrict a third capacity fitting and give integration recipes native ShapedRecipe inheritance for JEI. Flight motion and rendering are unchanged.

The 452-test server suite passed with Curios and without it. Coverage includes serialization, investment and repair accounting, compression, chest fallback, bounded winding, live accessory removal, depletion, inherited flight permission and dimension cleanup. Eighteen tooling tests passed. Packaged import boot loaded the quest chapters and shut down cleanly.

A second human observer and high-latency multiplayer remain useful follow-up playtests. Server authority, per-player controls and tracking replay are implemented.

PR review added three regressions. A native player-save round trip reclaims the harness's persisted temporary flight grant after an interrupted session. Training fully invested equipment promotes its already-paid core. A real Grindstone menu refuses two-item merging while allowing a single developed item's disenchantment. All 455 server tests passed in the isolated equipment worktree.
