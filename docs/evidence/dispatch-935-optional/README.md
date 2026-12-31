**Astra — Dispatch | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

# #935 · Optional Works demonstrations

Directed engineering. Keep separate from independent play. [Original press, sheet and kiln evidence](https://github.com/zekenaulty/Coppermine/tree/9764e57b051f4e097ca573989ee22944bde17efd/docs/evidence/dispatch-935-works-credit). Claude’s approved second commit `a1f03dffe6aca4cd1c41f726ce7f3cd15ea7aef4` follows `9f971aac66ab518501b1dd2a6f160a38b7a6bcee`. Integrated runtime `99ba08d1ae8090c98e5cb72d1a145a16a37e9415` on #945, SHA-256 `6c4c898f9ddc5df2afe8feddbe1df72293143a475bdcd86db1950f4c0e7769c4`. Candidate `f81bf06aab0ee12fc3021a705346273d13647972` adds two documentation lines only.

[Checks](checks.json) are sequential client inventory, server queries, action feedback and staging commands. Production stamps elided. Each advancement value comes from `execute if entity @s[advancements={coppermine:<path>=true}]`. “Test failed” means the named record was absent.

## A real Expert fabrication before either run

Fresh disposable singleplayer, English 1280 × 720, GUI scale 2. Selected Expert, saved and reopened the world, verified active difficulty. Staged a platform, positions, a Project Table with the eight recipe parts in its grid, then granted the original milling and crushing advancements one at a time. In Survival the plan was [locked](needs-lessons.png), [still missing the rolls lesson](needs-rolls.png), then [ready](works-ready.png). Neither optional advancement was present. Clicked the result and deposited it in the table drawer. [One Works stored](works-taken.png), all eight cells consumed, personal Works manufacture signed. Both replacement purchases were factory-only on Expert.

## Two production runs after fabrication

For visibility only, completed the machine parent cards by FTB command after the craft. [Works card](works-card.png). Verified both new quest advancements still absent. Staged a powered integrated Crusher and empty Full line Quarry with no mesh and supplied one of each input.

* [Hand-fed one cobbled deepslate](grit-live.png) into the Crusher at −64 RPM. One gravel and one redstone grit in output. Only the Crusher run signed.
* [Hand-fed one cobblestone](quarry-live.png) to the Quarry at 128 RPM. One each of iron, copper and zinc fines, clay dust and coal dust in output. Both runs now signed.
* Opened the two real cards by ID, clicked the reward icons with the client bridge. [Redstone available](grit-earned.png) and [claimed](grit-paid.png). [Mesh available](fines-earned.png) and [claimed](fines-paid.png). Belt readbacks showed four redstone, then four redstone and one Iron Mesh. The backpack was empty. Clicked both again, changed to Normal by save and reopen, and clicked both once more. Same counts, both advancements retained. Underlying team claims tested separately below.

## Replacement and regression checks

On Normal the unmade Advanced Refinery remained locked. The personally crafted Works quoted 384 XP. Added 352 XP to the 32 on hand and [bought one replacement](normal-bought.png), leaving zero XP and one Works in the hotbar. The optional runs had already been done at this point. The separate server test checks access **without** them.

[All four generated profiles](profiles.json) have unchanged assemblies and receipts relative to #945, 6 / 6 / 8 / 9 occupied recipe cells in Easy / Normal / Expert / Extreme order. Each profile has 297 cards. No card depends on either optional run. Stable team reward IDs across all four. The authoring suite also checks every fabrication plan and shop condition.

[Extra test-only fixture](Dispatch935Tests.java) compiled from outside the checkout using a local Gradle source directory for this run alone. One passing GameTest outside the tracked count. Two simulated server players joined a real FTB party. Without either run, neither machine was for sale before its personal manufacture record. Staged records enabled both on Normal for that maker only. Expert and Extreme still refused. Each real reward refused an unearned claim. Staged completed cards paid the first claimant once and the teammate zero, reversing claimant for the second reward. The separate 24 tracked tests include old implicit lesson bits, real machine credit, shop, lesson and transfer cases. No historical world, remote server, live multiplayer, complete progression playthrough or Easy / Extreme client play.
