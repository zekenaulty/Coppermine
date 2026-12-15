# Mastery rewards, Defense practice, and table return

December 14, 2026. Branch based on `af8fa4c5ac8d5dcce900c16437052cbceac2431b`.
Work tracked in [#78](https://github.com/zekenaulty/Coppermine/issues/78),
[#79](https://github.com/zekenaulty/Coppermine/issues/79), and
[#80](https://github.com/zekenaulty/Coppermine/issues/80).

## Delivered behavior

- Quarry Mastery improves materials from mining pockets, guaranteed mesh-sifting minerals, and stream flecks. Its ceiling is 50%; Rich Seams adds only to pockets, before one fractional-item roll per stack.
- Woodland Mastery improves timber, crop, forage, and shearing finds. Its 40% ceiling adds to the existing finite yield talent without losing later ranks to the shared 100% yield cap.
- Wayfarer's Mastery combines movement, safe fall distance, swimming, and new-site vanilla XP. Its screen shows all four current and next benefits. Survey bonuses share one saved fractional remainder.
- Actual health loss from any damage source gives 2 Defense XP per damage point, capped at 16 from the first qualifying event each tick. Saved fractions avoid rounding every tiny injury up. Absorption, prevented damage, and lethal overkill do not count. Exact usable armor worn for the injury receives the same whole award.
- Opening Inventory from a Project Table offers Back and Backspace for that same table and inventory visit. Server validation checks the original table, ticket, reach, access, dimension, and cursor before returning. Search fields keep Backspace as an editing key.

Stable skill IDs, purchase prices, prerequisites, existing ranks, refund accounting, and the other five mastery effects are preserved. Gathering Rhythm talents still provide speed. The player-facing guides contain the curves and examples: [skill trees](../../skill-trees.md), [mining](../../mining.md), and [belt/table navigation](../../belt-workshop.md).

## Verification

[native-tests.json](native-tests.json) records **58 selected native GameTests**, all passing in an integrated Minecraft 1.21.1 / NeoForge 21.1.268 client. Each test ran through its real `/test run` command and required the native completion and success messages before the next test began. This is a focused regression selection, not a full repository-suite run.

Coverage includes seeded pocket/sift/fleck and harvest payouts; zero-mastery baselines; additive rather than repeated yield scaling; belt capacity and full-inventory overflow; payment, cooldown, tool, permission and one-tick guards; purchase, save, native death restore, and refunds; all four exploration effects and discovery fractions; environmental/allied/self damage; absorption, lethal damage, fractional saves, caps, and armor identity; and stale table, distance, replaced table, wrong ticket, cancellation, one-use return, and cursor safety.

The native UI checks and screenshots are recorded in [client-receipt.json](client-receipt.json):

- Real Learn clicks purchased Mining and Exploration mastery. A save and client restart retained them.
- Exploration's four benefit rows were inspected at normal and compact window sizes. The compact tooltip fits after removing already-satisfied requirements and shortening repeated wording.
- A placed Project Table completed Inventory → Back and Inventory → Backspace through the real network/menu path.
- Clicking, dragging, or pressing Backspace while carrying a book kept the book on the cursor, the inventory open, and the world free of dropped items.
- JEI and the native recipe book each changed `abc` to `ab` with Backspace while remaining in Inventory.
- A later ordinary inventory visit did not retain the old table's Back control.

Final `-Pdemo -PcopperRelease build` passed. The release JAR was checked to exclude test fixtures and to contain the corrected Back translation. Quest generation/checking reported 14 chapters, 96 native journal entries, and 115 generated files. Translation keys are unique, and `git diff --check` passed.

## Evidence boundaries

The disposable **Skill Tree Review** world used supplied earnings, armor, a belt, and a table. These checks establish behavior and persistence, not an earned survival playthrough or measured progression time. The Defense arithmetic halves the cumulative damage needed for ordinary 1–8-point injuries; fractional injuries no longer receive the old per-hit round-up. Real pacing still depends on damage taken and recovery.

The client review caught two display defects before publication: a new Back label reused an existing Drawer translation key, and a compound mastery tooltip exceeded the compact viewport. The final label has its own key; the tooltip retains unmet requirements and precise tiny gains while omitting satisfied requirements.
