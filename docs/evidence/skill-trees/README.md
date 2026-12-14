# Passive skill trees — validation receipt

## Scope and source

The production implementation was tested at local commit **`ca6502fe7462e2476c2a36065d967136b8bd1ccc`**.
Its corresponding published commit is [9d47c8c](https://github.com/zekenaulty/Coppermine/commit/9d47c8c4176ae8084420602ea51e82d35f199688);
both have the identical Git tree **`8d8b5f876de0e7ee3e87ba5591e3dc0a0221a39f`**.
The connected GitHub API supplies new commit metadata; [publication.json](publication.json) maps every
local review/evidence commit to its published equivalent and verified identical tree.
It includes upstream main **`3237f6b`** (the Omni harvest pouch/credit fix), merged while this feature
was under review. Later commits in this feature add evidence and documentation only.

The player guide, exact talent values, prices, equations and primary research sources are in
[skill-trees.md](../../skill-trees.md). This receipt distinguishes the shipping feature from a
disposable compatibility build containing the parallel pistol work.

## Automated checks

The feature adds **21 GameTests**: nine transaction/persistence cases, ten gameplay cases, and two
native bow/crossbow cases. Their checks cover prerequisite gates, lifetime and available XP, refunds,
full-width menu synchronization, overflow rejection, saved/death-restored allocations, native charged
sword attacks, canceled damage/death, shields and alliances, projectile launch ownership, paid native
bow releases, block-dependent Omni speed, actual reward quantities, health save/load, and unique-site XP.

The final standalone run and authoring-check summaries are recorded in [validation.txt](validation.txt).
The [combined integration receipt](integration/pistol-integration-receipt.json) records **747 required
GameTests passed** at the final source, including the upstream twelve Omni harvest tests, fifteen
weapon tests, and one added paid-pistol/passive boundary case. Its initial 735-test run is preserved
separately as historical evidence.

Commands used, with the local wrapper supplying Java 21 and the already cached Gradle distribution:

```sh
gradle -Pdemo -PcopperTests runGameTestServer --offline --no-daemon --console=plain
python3 -m unittest discover -s scripts -p '*test.py'
python3 scripts/quests.py check
gradle -Pdemo -PcopperRelease build --offline --no-daemon --console=plain
```

The compatibility build used its own Gradle home after the first attempt encountered a journal-cache
lock held by the native client. That first attempt stopped before compilation; it was not a test failure.

## Native client review

The review used the actual Minecraft 1.21.1 / NeoForge 21.1.268 client, software OpenGL, and native
mouse and keyboard input. The opt-in helpers only create/seed the exact disposable **Skill Tree Review**
world, resize the window, observe native input, capture rendered output, and read/save state. They
never invoke a talent purchase, refund, or menu button action themselves.

The fixture supplied 2,000 lifetime Marks per discipline and 400 charted chunks, which provide 1,600
Exploration XP. One stone was subsequently supplied with a native `/give` command for the cursor
regression. These earnings and materials are QA stock, not a survival acquisition-rate measurement.

The [native receipt](native/native-review.json) contains 37 client/server state records and native
input histories. The [initial source pin](native/source-pin.json) and
[final source pin](native/final-source-pin.json) identify both review phases.

| Observed action | Verified result |
| --- | --- |
| Open with K and select a locked Combat child | Finishing Blow explains its Monster Slayer rank-2 prerequisite; selection alone spends nothing. |
| Buy the prerequisite paths | Combat investment advances to 272 XP, with both advanced talents at rank 1. |
| Buy mastery twice | Investment becomes 400, then 912 XP; rank 3 costs 1,152 and remains disabled with only 1,088 available. |
| Attempt an unaffordable purchase | Both client and server retain the same ranks and balance. |
| Buy a Sword talent, then confirm Combat reset | Combat refunds all 912 XP; the separate 24-XP Sword investment remains. |
| Buy Marksmanship and Mining talents | Each uses its own skill budget. Lifetime XP remains unchanged. |
| Reopen the saved world | The real saved player file and integrated-owner record match live allocations; a new integrated server restores earnings, investment, ranks and the ordinary stone stack. |
| Click or drag over disabled Skills while carrying an item | After the fix, left/right clicks, drag away, and inventory-origin drag/release preserve exactly one stone; client/server state agrees and no stone drop appears. |
| Resume ordinary slot use, then open Skills | Slot placement still works, and an empty-cursor Skills click opens the menu normally. |
| Resize and toggle the native recipe book | Skills hides with the compact overlay and follows the inventory's new position when the book fits alongside it. |

Actual reviewed viewport sizes were **1280×800 / 427×267 GUI** and **1024×768 / 342×256 GUI**.
The compact request of 960×720 was clamped by this native window; this receipt does not claim a
320×240 GUI run.

Screenshots:

- [Mining tree](native/tree-mining.png), [locked Combat branch](native/combat-locked.png),
  [Combat mastery](native/combat-mastery.png), [refund confirmation](native/refund-confirmation.png),
  [Marksmanship](native/marksmanship.png), and [compact tree](native/tree-compact.png).
- [Protected carried item](native/cursor-protected.png), [compact recipe book](native/recipe-compact.png),
  [wide recipe book](native/recipe-wide.png), and [saved title screen](native/saved-title.png).

### Findings corrected during review

The first tree screen inherited inventory-only mod overlays. It now uses a normal non-pausing Screen
with the same authoritative menu transport. Screenshot capture also flushes buffered GUI text before
reading the framebuffer.

Native testing reproduced a real item-drop bug in the initial external Skills control: a disabled
button declined the click and the inventory interpreted its position as outside-drop space. The
[before image](native/before-cursor-loss.png) and phase-one receipts retain that failure. The final
control claims the full press/drag/release gesture, including pointer exit and screen transitions.
It completes an inventory-origin drag at an inert inside border so vanilla clears its quick-craft state.
The seven final cursor/ordinary-slot receipts verify conservation and continued normal interaction.

Server review also corrected health loss at the native save/load boundary and delayed kill rewards
until the final uncanceled death state. A new long-range arrow fixture initially crossed its eight-block
test room into neighboring structures; its final native trajectory stays above its own footprint while
retaining an actual launch-to-target distance above twelve blocks. Both corrected paths pass the final suites.

## Parallel pistol compatibility

The pistol code was read from the other thread's staged snapshot and applied only to a disposable
checkout. Its original checkout was not edited. The [source pin](integration/pistol-staged-integration-pin.json)
and [merge resolutions](integration/pistol-integration-resolutions.json) preserve the exact inputs.

The final union tree is **`b880b5973c1db2a0aacc91de076051fae1ef1799`**. It retains one shared
Marksmanship implementation and registration, this feature's skill commands and version, and all pistol
content/recipes/tests. Seven overlap resolutions are recorded explicitly. This PR ships the shared
Marksmanship player skill; the pistol item and its other weapon-specific content remain in that workstream.

The preserved [integration-only Java fixture](integration/SkillPistolIntegrationGameTests.java) uses a
native belt-paid reload and actual pistol fire, then saves the projectile, refunds both trees, and swaps
the held weapon to a sword before impact. It verifies **13.992 damage** (`12 × 1.10 × 1.06`), exactly four
Marks each for Marksmanship and Combat, four practice on the original pistol, no Swordsmanship practice,
one cartridge and one wear, and unchanged vanilla XP. Further ticks cannot award again. This source is
evidence under `docs/`; it is not compiled into the standalone feature and requires the pistol sources.

## Production release

[release.json](release.json) records a successful production-only **0.38.0** build at the final code commit.

| Property | Result |
| --- | --- |
| Artifact | `mycraft-copperline-0.38.0.jar` |
| Size | 3,357,867 bytes |
| SHA-256 | `eb0a8bcafa76437834754ae170b40d3238b603a3971619bf9e6a53ebcdf2a1bc` |
| Production classes/resources | 908 / 1,636 |
| Native-reviewed client classes | 18/18 exact byte matches |
| Classes from changed production sources | 50/50 exact byte matches |
| Production resource parity | 1,636/1,636 exact byte matches |
| Test-only classes/resources or pistol content | None |

Overall raw class parity is 906/908. The receipt identifies two unrelated anonymous Golem constructors
whose LocalVariableTable parameter names differ between incremental and fresh compilation; their
executable disassembly is identical. No stronger all-class byte-identity claim is made.

This is local compilation, automated gameplay verification, and native client review. It is not an
installation into the user's instance, a published binary release, a long-term survival balance study,
or an extended multiplayer soak test. Initial talent prices and effect sizes remain playtest tuning choices.
