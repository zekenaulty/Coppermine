# One water mill, two hand mills

![The paid mill on the left now has a working wheel. The personal mill on the right still has its crank.](row.png)

[Build it yourself](../../village-works.md#upgrade-one-mill-to-water-power) · [Closer view of the drive](drive.png) · [Original three hand mills](../780-workshops/README.md#three-functioning-mills-and-a-low-ceiling)

## What changed in the village

McBotty reopened the Stone village from [the six starter workshops](../784-workshops/README.md). All three mills had been established before the upgrade code existed. The 9×16×9 reservations touch. The selected mill owns X 145–153, the western mill ends at 144 and the eastern mill starts at 154. All three original millstones stayed in place at Y 88, Z 15.

The table gives the cumulative number of grinding passes followed by the flour in the output inventory. Each test input was one wheat. Create can give bonus flour.

| Checkpoint | West copy 1418298a, X 141 | Paid mill a756e3f3, X 150 | East copy 0027a989, X 159 |
| --- | --- | --- | --- |
| Reopened village | 1 pass, 2 flour | 1 pass, 1 flour | 1 pass, 2 flour |
| Hand cranks exercised | 1, 2 | 2, 2 | 2, 4 |
| Saved and reopened with partial drive | 1, 2 | 2, 2 | 2, 4 |
| Water trial and adjacent hand batch | 1, 2 | 3, 4 | 3, 5 |
| Finished, repeated both batches and reopened | 1, 2 | 4, 6 | 4, 6 |

All three production stamps persisted. The entire saved village registry matched the initial snapshot mid-build. After Finish, comparing the decoded registry again required changing exactly two values on a756e3f3. Stage went from 1 to 2 and Branch from manual to water. All eight building IDs, layout versions, bounds, doors, drive positions, six paid plots, village XP (450) and the rest of the saved data matched. A second book interaction reported stage II, including after saving and reopening.

## From the book to fresh flour

1. [Initial preview](first-preview.png) showed 76 matching cells, 12 additions and one crank swap. This includes clearances and one cell for flowing water. The existing trough floor saved two blocks. Staging a barrel with three diamonds at 149, 87, 19 blocked one bank. Starting and canceling left the contents intact. We moved it to 146, 87, 19 by command and verified all three diamonds again after finishing.
2. Recovered the crank with a wrench and placed both cogwheels, the vertical gearbox and one shaft. Saved with a single-layer guide. [After reopening](resume-bill.png), only the wheel, six banks and a water bucket remained on the bill.
3. Built the six banks and poured under the axle at 150, 87, 18. Water flowed to 149, 87, 18 at level 1. Attached a regular Water Wheel to the shaft. Create reported −8 RPM at the wheel and +8 RPM at the original millstone, six network members, 32 SU used of 256 SU capacity. [Finish stayed disabled](pre-trial.png) with the two old flour inside.
4. Ran the next wheat on water while turning the crank to the east. Saved before signing. [Batch proven](proof-reload.png) survived reload and allowed Finish. Both mills then processed more wheat independently.

## Test conditions

In the disposable 1280×720 Survival client, commands supplied stock, wheat at the inputs, obstructions, positioning and state reads. Book actions, crank use and removal, all drive placements, water placement and sign-off used normal game controls. Spectator mode was used after sign-off for the photographs. No production counters or workshop records were written by commands.

The first development JAR on 10f2dd33 had SHA-256 `4e5520d6b492a25da8091373e98ce62443b3c55df6b9e242cea9ad36c0351386`. The hardware list was checked against Create 6.0.10 crafting recipes. This run did not collect or craft the ingredients from scratch. The simultaneous requests from two builders are covered separately by server GameTests.

## Follow-up on the east copy

After review, the JAR built from d45fb20e had SHA-256 `bb836b2020d5027cf3b759c3ac7ce5b243a3728a560f15fa2714d5a741cd1766`. The paid mill still reported stage II. We selected the eastern personal mill separately and staged a different barrel in its proposed bank. The [book identified the barrel](check-barrel.png) and the guide outlined it in red. Both diamonds stayed inside through cancellation. We moved the barrel by command, left the crank installed and ran both drives again. Each recorded its fifth pass. The middle mill now held seven flour and the eastern one held eight. The registry comparison still matched.

![The in-world guide checks a filled barrel and leaves it visible. Blue outlines identify missing blocks.](obstruction.png)
