# Accessory investments · #954

Directed engineering checks on [the implementation](https://github.com/zekenaulty/Coppermine/commit/d8c2b06c0cd68a2c30e83eff89d27d7d6d0229f5) over [#953](https://github.com/zekenaulty/Coppermine/commit/e64d7caf16da660e5b345c990766c0584b7e7e2c). Keep these examples separate from blind play.

## Staged Survival client

Minecraft 1.21.1, NeoForge 21.1.268, 854×480 at GUI scale 2, default resources. Private client `acc954`, flat disposable world `InvestmentCheck954` (seed 954123). A local test helper supplied stacks, a Toolmaking Module and a station, then opened the server's Equipment menu. Purchases used the normal mouse controls. The Advanced Refinery was stationary. No powered winding, acquisition or multiplayer trial.

| Station and piece | What to try | Observed |
| --- | --- | --- |
| Project Table, equipped Rotor Harness | Stage 32 untyped credits at rank 0. Offer an iron block. Compare [single](harness-one.png) with [Shift](harness-batch.png), then [Shift-click Apply](harness-apply.png). | Single 526 → 556, eight ingots back. Batch 526 → 615, one back. [History](harness-history.png) shows four iron payments, next price three and a paid rank 2 core. Same identity, 57 wear, 913 charge. |
| Advanced Refinery, fresh Spring Anklet | Offer an iron block. Compare [single](anklet-one.png) with [Shift](anklet-batch.png). Take the single. | 300 → 330, eight ingots back. Batch preview 300 → 389, one back. |
| Project Table, worn Survey Lens | Stage 379 wear on a custom maximum of 380. Offer an iron block and [Shift-click the result](lens-core.png). Reinsert that lens with 20 iron ingots and try again. | Four payments, zero stat credits, one ingot back. Still worn at 379/380. [Refused](lens-refusal.png) with all 20 ingots left. The [history](lens-ledger.png) still shows the paid core. |

[Server readbacks](readbacks.txt) are selected lines from that client. The bag started with ten ingots left from the rehearsal. Iron after each purchase was 11, 19 and 20. Closing the menu returned the untouched 20. After saving and rejoining, all three stack IDs, investments, damage, charge and capacities matched. On a separate seven-metal Anklet with 14 steps per material, Ctrl and the mouse wheel moved from [page one](history-first.png) to [page two](history-last.png) without losing the pending cores.

## Automated checks

A private capture test ran the original planner at [6a6e4490](https://github.com/zekenaulty/Coppermine/commit/6a6e44907d834dcbe15477daaf091797413a1310) to produce [three unedited item records](../../../coppermine/src/testmod/resources/fixtures/coppermine/accessory-954/). Each received 12 Travel, Service Lining, Unbreaking I and 49 wear. The Harness had 917 charge. In investment mode each bought 16 copper, 16 iron and three diamond steps (80 + 80 + 5 loose items). The old planner refused bronze at 32 credits. The diamonds were core-only.

[Seven tests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/AccessoryInvestmentGameTests.java) check the following on all three pieces.

- Old saves load and inspect unchanged at 562 maximum durability. One bronze buys 622. At rank 4 the prepaid diamond core activates and the fourth diamond step costs three. It adds 41 durability after rounding, bringing capacity to 711 with rank growth. A separate synthetic case exercises untyped credits, offsets and earlier core-only payments.
- On fresh pieces copper then iron gives 16 and 18 useful steps. Iron then copper gives 17 and 17. Both reach 564 maximum durability. Rounding happens after summing, so the next useful step depends on the other metal. Each sequence stops for free. No fixed threshold controls the result.
- Equipped single and batch transactions check change, held identity, replay refusal and an ineffective gold offer. Matched controls and reloaded items exercise Harness lift with 32 startup charge plus a tick of flight, Anklet step height +0.5 and speed +0.025, and Lens first discovery 10 XP versus 8 without it, zero on revisit. The tests use chest and offhand equipment paths.

Local runs were focused to verify save migration and debit safety before the shared checks window. With Java 21 and the project test cache, run

```sh
bash gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests \
  -PgameTests=accessory_investment,armor_investment,firearm_investment,bronzequotematches,paidcoresremain,rolesandcapped,materialdetailsagree,legacyarmorkeeps,harnessauthority,acuriosbackslot,fullypaidcapped \
  runGameTestServer
```

All 38 required tests passed (7 accessory, 16 armor, 7 firearm and 8 other controls including the Omni-Tool). An initial test helper omitted its completion signal. After correcting it, the first 37 passed. The refreshed run added the original-save check. The full suite runs separately in CI.
