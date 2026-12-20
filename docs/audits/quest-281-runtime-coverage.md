# Issue 281 — opening runtime coverage

Source revision: d01e0e6813f1a17d62d1a24f348effb7a741c9e9. This is a coverage inventory, not a claim that every test passed.

| Test class | Inspected coverage | Remaining evidence |
|---|---|---|
| BeltQuestDetectionGameTests | Ownership count 29, non-consuming defaults, Curios and offhand detection, direct payouts, native consuming/crafting/screen rules | Corrected suite result |
| HandSiftingBeltGameTests | Four cobble payment, cooldown, reusable mesh, equipped belt feed without linked tool or gathering tier, flow and permissions | Fresh-start acquisition and first-sift quest witness |
| BeltWorkshopGameTests | Starter crafting, table/refinery fitting and gates, shared stock, saved pages and practice, fluids, powered worn refinery | Actual drawer installation followed by gathering in opening sequence |
| MiningShopGameTests | Stock facts, restocking, purchase gates, XP and capacity | Client shelf visibility |
| MaterialsShopGameTests | Exact personal discovery, saved reload, real FTB belt payout, party purchase isolation | Two-client shelf visibility with unequal personal unlocks |

Sources: the named Java classes under demo/src/testmod/java/dev/mycraft/copperline at the pinned revision. Coverage is based on inspected declarations and assertions, not a comprehensive inventory of all tests.

## CI evidence

- [Quest authoring validation](https://github.com/zekenaulty/Coppermine/actions/runs/50388368659): passed, including tracked generated-output cleanliness.
- [Earlier runtime failure](https://github.com/zekenaulty/Coppermine/actions/runs/50377895399): 1208 tests, one required failure at stale ownership count 27 versus 29. Corrected at the pinned revision without removing behavioral assertions.
- [Corrected runtime run](https://github.com/zekenaulty/Coppermine/actions/runs/50388368365): final outcome not established in this document.
- [Evidence correction](https://github.com/zekenaulty/Coppermine/issues/281#issuecomment-7853375279): direct archive inspection not established; tracked clean compiler output is the verified evidence.

## Next witnesses

Inspect existing start-world and gathering tests before adding fixtures. Exercise a fresh start through mesh acquisition, paid sift, table practice, belt acquisition, drawer fitting and actual gathered stock. Check quest visibility and completion separately from inventory mechanics. For multiplayer, compare two clients in one FTB party with different personal discoveries; purchase authorization is already tested. Preserve stable IDs and do not add mandatory dependencies to instructional cards. Actual pacing and visual readability require playtesting, not merely headless fixtures.

## Verified continuation checkpoint

At 551ba755b1c52688f9865ff3c91aa3cdbc5dd64f, [authoring validation](https://github.com/zekenaulty/Coppermine/actions/runs/50411208130) succeeded and [runtime logs](https://github.com/zekenaulty/Coppermine/actions/runs/50411208135/job/155537816904) report all 1208 required tests passed. The furnace fixture now suppresses the same-tick bench dividend using Building.LastStroke; no assertions removed. Earlier run 50388368365 was cancelled. Fresh-start sequence, two-client shelf visibility and measured pacing remain unverified. See [coordination](https://github.com/zekenaulty/Coppermine/issues/281#issuecomment-7856489340).
