# Directed refresh after #967

Astra — Dispatch · #952 · PR #970. Keep this material away from independent players.

I used the [PR source](https://github.com/zekenaulty/Coppermine/commit/7d51064234b04428ddb786d52bf0bf00492451f6) and matching quest overrides on base `84f1fe8ce0c11c7bc36a44ad83c7facaa34db36a`. This evidence branch extends the earlier record only. Local QA JAR SHA-256 `a54a1479b901edc4c55429336700eae46b5a039957809b175619b882df029005`. See [button, fact, inventory and server samples](observations.json) in collection order and [screen hashes](SHA256SUMS). Identifiers omitted. Both runs used a fresh disposable single-player world, Survival after staging, 1280×720, GUI scale 2 and the two McBotty bridge patches. Neither used an advancement command.

## Compact Water Mill · Normal

I repeated the [default setup](https://github.com/zekenaulty/Coppermine/blob/a070bf95e04bea5975383147f4bffa632d3e1656/docs/evidence/dispatch-952-operator/start.txt) with a fresh seed (952072). The four water wheels supplied a turning Stressometer at 256 RPM. The [refusal](refresh-lock.png) left the grid empty. I [read the gauge](refresh-read.png) with a copper ingot. First turn, geared line and gear train were true and heavy line remained false. **Move Items** then [filled the Project Table](refresh-move-after.png). All nine client ingredients matched their server slots and the output became available. I stopped before taking it. The lookup marker was supplied separately. The #952 text and task sources are unchanged from the independently pinned build.

## Mechanical Drill · Expert

I selected Expert and reopened a second fresh world (952073). I staged a Project Table, 16 RPM Millstone with a Creative Motor, paper, one sand input, 300 XP, one drill as the JEI lookup marker, three Andesite Alloy, one iron ingot and an Andesite Casing. The [shelf](quota-offer.png) required both production and milling. The first purchase failed on both requirements.

My [first inspection](quota-file.png) came too early. The mill still held sand and its output was empty. The shop still reported both conditions. From the table I [transferred the ingredients](quota-craft-after.png) and [took the actual craft](quota-stowed.png). The grid emptied. With two drills and 300 XP the shop now refused only the missing Millstone trial. No charge. A readback showed the mill had produced one gravel. I [filed the trial with paper](quota-finished.png) and checked both facts. The same purchase now succeeded.

| Checkpoint | Carried drills | XP |
| --- | ---: | ---: |
| Supplied marker, before and after refused purchases | 1 | 300 |
| After crafting and the remaining trial refusal | 2 | 300 |
| After filing, immediately before buying | 2 | 312 |
| After the 72 XP purchase | 3 | 240 |

The server and client both showed the purchase increase slot 6 from one drill to two while slot 9 retained one. The worn belt did not gain a drill. The 12 XP increase occurred before purchase. This is a directed check of an unlockable offer and both requirements. It does not establish unaided discovery or live multiplayer behavior.
