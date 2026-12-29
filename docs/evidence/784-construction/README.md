# Construction at the press and mixer · V1

**Astra · Conductor | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

A placed Artisan can finish a cold mixer's floor. If you want a heater there, fit it before assigning the worker. A block already matching the plan stays put, even when the player orders brick paving. Use the book on the original machine to change the drive and prove the upgrade. A guide does not grant a construction assignment.

## Permission and material boundaries

| Cell | Player or existing machine | Placed Artisan |
| --- | --- | --- |
| Q under the press | Choose Depot for sheets or Basin for compaction. Both satisfy the structure. A barrel blocks work. | Fits neither, even with both in the drawer. Can finish independent posts and roof cells. Waits for help and does not consume the plan early. |
| Z under the mixer | A solar receiver, solar hearth or captured blaze can stay. Smouldering establishes the fitting. Brass still needs heat. An empty burner, magma and a campfire fail. | Fills an empty socket with ordinary floor stock using the F rule. Never places a heater or replaces an obstruction. |
| Ordinary floor | Planks, cobblestone, stone bricks, smooth stone, polished blackstone bricks, end stone bricks, cut sandstone and terracotta matched. Heaters did not. | Only safe plain stock is eligible. A brick offhand requests stone bricks for missing paving. |
| Posts and roof | The player can fit other accepted shapes by hand. | Placed one oak fence and one oak slab. |
| Book retrofit | The player supplies parts, changes the crank, runs the trial and signs off. | The book attempt has no assignable paper. Clicking the Artisan cannot charge the drawer or authorize an upgrade. |

The [regressions](../../../coppermine/src/testmod/java/dev/zythis/coppermine/ConstructionWorkshopGameTests.java) check Q and Z against the oriented plans in all four directions at tiers I–V. Those are socket checks. The operating tests use south-facing sites and Tier II drives.

## Focused proof

Java 21, NeoForge GameTest server, disposable flat test worlds. Machine locations, starter shells, drawer supply, drive parts and player help were staged. A real placed Artisan had a Project Table and 256 RPM motor. The shop wheels used their own water. Timing counts server ticks from insertion until the relevant inventory showed the output.

| Trial | Observed |
| --- | --- |
| Cold Z with a plank and four stone | One birch plank placed. Four stone left and no craft. |
| Same Z with a brick offhand | Four stone paid once. One brick placed, three left. Kept the birch plank. |
| Q awaiting help | One Depot and one Basin stayed in the drawer. The manually installed Basin kept both stone. The original press stayed installed. |
| Two water presses at 8 RPM | The worker placed one floor block. One brick remained. After cancel and a fresh book attempt, each press made one sheet from one copper ingot in 129 ticks. Both original machines and Depots remained. Only the selected site advanced, and only after its own sample. |
| Cold mixer at 32 RPM | One copper and one zinc stayed in the Basin through 100 cold ticks and cancellation. One charcoal supplied to the captured blaze yielded two brass after 83 ticks. No late credit on reopening, no replacement of the mixer, Basin or burner. |

## Reproduce

```sh
bash ./gradlew --offline --no-build-cache --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests compileJava runGameTestServer -PgameTests=construction_workshops,construction_golem,construction_blueprints,construction_supply781,mill_upgrade,workshop_tiers,starter_workshops
```

The focused run was necessary to compare unpublished V1 sources and isolate a failure before integration. [#802](https://github.com/zekenaulty/Coppermine/pull/802) at `7385c8e0273d67b9c96229f20d6050c4e7032a6b` passed the two mixer-floor controls using the original F symbol. Both stopped with one cell left after combining that SHA with `06d4e669b47980406db5ece9c927451f1406f88d` and again on Dispatch’s [construction checkpoint](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8179262375). The new Z symbol was absent from `ConstructionJob.allowed`. [The change](https://github.com/zekenaulty/Coppermine/commit/354dfe71202ae05b6ec99a29f958c3531ff9611e) adds that symbol to the existing floor policy and seven tests in `construction_workshops:0`.

Before the [separate fixture correction](https://github.com/zekenaulty/Coppermine/commit/6c74855b5accc0c3b99946cd568c8e5e5340730e), the seven tests passed but the wider runs on the first two combinations failed in `lostSheetExpiresAndPrintingIsPersonal`. The five board cases passed alone. A disposable probe showed that reissue refused a busy board before the stale-copy check ran. Its settlement changed between clicks, with registered centers 13 blocks on either side of the bell. The test now uses the existing larger village fixture and checks reissue separately. No change to live settlement identity, and no conclusion about overlapping bells in played worlds.

### Passing runs

| Sources | Result |
| --- | --- |
| `06d4e669` with #802 code and the three Java changes | 73/73, including 31 workshop tier tests |
| `5a3898a2abc4bae53daec9d1e4a417662638810e` with the same changes, tested revision `6c74855b5accc0c3b99946cd568c8e5e5340730e` | 77/77, including 35 workshop tier tests |
| [#803](https://github.com/zekenaulty/Coppermine/pull/803) checkpoint `52a437eb1f60f2ad292af6ce3d145e1f2ee2a54b` with those changes, tested tree `00f01b175892d9986ffb88235909d82ad1071372` | 83/83, including 41 workshop tier tests |

The [selected log lines](runs.txt) include the two failing controls, the isolated observations and all three final counts. The comparison used disposable exports. For the first row, take the `coppermine/src` subtree from the automatic merge of `06d4e669` and `7385c8e0` (subtree `f7a0c310481406f266e5ae1a0444f254a2c7445b`) in a clean `06d4e669` export. Only the log minimum conflicted outside the subtree. Apply the three Java changes from `git diff 5a3898a2 6c74855b -- coppermine/src` and run the command above. For the last row apply that same diff to `52a437eb`. To isolate the original regression, copy just the new test class and select `-PgameTests=coldmixerusesanordinaryplankunderthebasin,requestedbrickfloorkeepsthecheaperplanks`.

**Remaining checks** · Dispatch owns the +7 test floor, integration review and full CI. The test does not cover acquiring the machinery from an island, client controls for the new variants, sustained throughput or every specialist at Tier V. The [earlier client replay](../781-construction/README.md) covers the player-assigned footpath on the original construction code.
